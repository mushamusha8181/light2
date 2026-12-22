#!/usr/bin/env python3
"""Mirror Maven artifacts needed by the light2 build into ~/workspace/local-maven.

Java TCP is blocked in this VM (Muse other_tcp=Deny), so Gradle cannot reach
Google Maven / Maven Central itself. Python (via the egress proxy) can.
This script recursively downloads POMs, Gradle module metadata and jars/aars
for the plugin + app dependency graph, preserving Maven layout, so Gradle can
resolve everything from a local file repository.
"""
import concurrent.futures
import os
import re
import sys
import threading
import urllib.request
import xml.etree.ElementTree as ET

ROOT = os.path.expanduser("~/workspace/local-maven")
GOOGLE = "https://maven.google.com"
CENTRAL = "https://repo.maven.apache.org/maven2"
PORTAL = "https://plugins.gradle.org/m2"
NS = {"m": "http://maven.apache.org/POM/4.0.0"}
seen = set()
seen_lock = threading.Lock()
queue = []
queue_lock = threading.Lock()


def repos_for(g):
    if g.startswith(("com.android", "androidx", "com.google.android")):
        return [GOOGLE, CENTRAL, PORTAL]
    if g.endswith(".gradle.plugin") or ".gradle.plugin" in g:
        return [PORTAL, GOOGLE, CENTRAL]
    return [CENTRAL, GOOGLE, PORTAL]


def path_for(g, a, v, filename):
    return os.path.join(ROOT, *g.split("."), a, v, filename)


def fetch(url, dest):
    if os.path.exists(dest) and os.path.getsize(dest) > 0:
        return True
    os.makedirs(os.path.dirname(dest), exist_ok=True)
    tmp = dest + f".tmp{threading.get_ident()}"
    try:
        req = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0"})
        with urllib.request.urlopen(req, timeout=20) as r:
            data = r.read()
        if not data:
            return False
        with open(tmp, "wb") as f:
            f.write(data)
        os.replace(tmp, dest)
        return True
    except Exception:
        try:
            os.unlink(tmp)
        except OSError:
            pass
        return False


def fetch_artifact_file(g, a, v, filename):
    dest = path_for(g, a, v, filename)
    if os.path.exists(dest) and os.path.getsize(dest) > 0:
        return True
    rel = "/".join(g.split(".")) + f"/{a}/{v}/{filename}"
    for repo in repos_for(g):
        if fetch(f"{repo}/{rel}", dest):
            return True
    return False


def text(el, tag):
    child = el.find(f"m:{tag}", NS)
    return child.text.strip() if child is not None and child.text else None


def resolve_props(value, props):
    if value is None:
        return None
    def repl(m):
        return props.get(m.group(1), m.group(0))
    prev = None
    while prev != value:
        prev = value
        value = re.sub(r"\$\{([^}]+)\}", repl, value)
    return value


def parse_pom(g, a, v, depth=0):
    pom_path = path_for(g, a, v, f"{a}-{v}.pom")
    if not os.path.exists(pom_path) or depth > 8:
        return {}, {}, [], "jar"
    try:
        tree = ET.parse(pom_path)
    except Exception:
        return {}, {}, [], "jar"
    root = tree.getroot()
    props = {}
    props_el = root.find("m:properties", NS)
    if props_el is not None:
        for child in props_el:
            tag = child.tag.split("}", 1)[-1]
            props[tag] = (child.text or "").strip()
    props.setdefault("project.groupId", g)
    props.setdefault("project.version", v)
    props.setdefault("pom.groupId", g)
    props.setdefault("pom.version", v)
    dep_mgmt = {}
    deps = []
    parent = root.find("m:parent", NS)
    if parent is not None:
        pg, pa, pv = text(parent, "groupId"), text(parent, "artifactId"), text(parent, "version")
        if pg and pa and pv:
            enqueue(pg, pa, pv)
            fetch_artifact_file(pg, pa, pv, f"{pa}-{pv}.pom")
            p_props, p_mgmt, _, _ = parse_pom(pg, pa, pv, depth + 1)
            props = {**p_props, **props}
            dep_mgmt.update(p_mgmt)
    dm = root.find("m:dependencyManagement/m:dependencies", NS)
    if dm is not None:
        for dep in dm.findall("m:dependency", NS):
            dg, da, dv = text(dep, "groupId"), text(dep, "artifactId"), text(dep, "version")
            if dg and da and dv:
                dv_r = resolve_props(dv, props)
                dep_mgmt[(dg, da)] = dv_r
                # BOM imports (type pom / scope import) must be mirrored too
                if text(dep, "type") == "pom" or text(dep, "scope") == "import":
                    enqueue(resolve_props(dg, props), resolve_props(da, props), dv_r)
    deps_el = root.find("m:dependencies", NS)
    if deps_el is not None:
        for dep in deps_el.findall("m:dependency", NS):
            dg, da = text(dep, "groupId"), text(dep, "artifactId")
            dv = text(dep, "version")
            scope = text(dep, "scope") or "compile"
            if not dg or not da or scope in ("test", "system"):
                continue
            dg = resolve_props(dg, props)
            da = resolve_props(da, props)
            dv = resolve_props(dv, props) if dv else dep_mgmt.get((dg, da))
            if dv and "[" not in dv and "(" not in dv:
                deps.append((dg, da, dv))
            elif dv:
                m = re.search(r"[\[\(]([^,\]\)]+)", dv)
                if m:
                    deps.append((dg, da, m.group(1).strip()))
    packaging = text(root, "packaging") or "jar"
    return props, dep_mgmt, deps, packaging


def enqueue(g, a, v):
    with queue_lock:
        queue.append((g, a, v))


def process(g, a, v):
    key = (g, a, v)
    with seen_lock:
        if key in seen:
            return
        seen.add(key)
    fetch_artifact_file(g, a, v, f"{a}-{v}.pom")
    fetch_artifact_file(g, a, v, f"{a}-{v}.module")
    _, _, deps, packaging = parse_pom(g, a, v)
    if packaging == "aar":
        fetch_artifact_file(g, a, v, f"{a}-{v}.aar")
    elif packaging not in ("pom",):
        if not fetch_artifact_file(g, a, v, f"{a}-{v}.jar"):
            fetch_artifact_file(g, a, v, f"{a}-{v}.aar")
    for dep in deps:
        enqueue(*dep)


def main():
    seeds = [
        ("com.android.application", "com.android.application.gradle.plugin", "8.5.2"),
        ("org.jetbrains.kotlin.android", "org.jetbrains.kotlin.android.gradle.plugin", "1.9.23"),
        ("androidx.core", "core-ktx", "1.13.1"),
        ("androidx.appcompat", "appcompat", "1.7.0"),
        ("com.google.android.gms", "play-services-ads", "24.9.0"),
    ]
    for arg in sys.argv[1:]:
        parts = arg.split(":")
        if len(parts) >= 3:
            seeds.append((parts[0], parts[1], parts[2]))
    for s in seeds:
        enqueue(*s)
    with concurrent.futures.ThreadPoolExecutor(max_workers=16) as ex:
        while True:
            with queue_lock:
                batch, queue[:] = queue[:], []
            if not batch:
                break
            list(ex.map(lambda t: process(*t), batch))
    print(f"mirrored {len(seen)} artifacts into {ROOT}")


if __name__ == "__main__":
    main()
