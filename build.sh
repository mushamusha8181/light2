#!/usr/bin/env bash
# light2 build script
# Works around two VM quirks (same approach as the navi project):
#  1. Gradle daemon client<->daemon socket fails in this VM.
#     Fix: launch GradleMain in-process with JVM opts matching the daemon's required opts.
#  2. Java TCP is blocked, so Gradle cannot reach Google Maven / Maven Central.
#     Fix: dependencies are mirrored into ~/workspace/local-maven by fetch_deps.py
#     (Python via egress proxy) and the build runs --offline against that local repository.
#     If a new dependency is added: run `python3 fetch_deps.py group:artifact:version` first.
set -euo pipefail
source "$HOME/workspace/tools/android-env.sh"
cd "$HOME/workspace/light2"
GH="$HOME/workspace/.gradle-home"
mkdir -p "$GH"
java --add-opens=java.base/java.util=ALL-UNNAMED --add-opens=java.base/java.lang=ALL-UNNAMED \
  --add-opens=java.base/java.lang.invoke=ALL-UNNAMED --add-opens=java.prefs/java.util.prefs=ALL-UNNAMED \
  --add-opens=java.base/java.nio.charset=ALL-UNNAMED --add-opens=java.base/java.net=ALL-UNNAMED \
  --add-opens=java.base/java.util.concurrent.atomic=ALL-UNNAMED \
  -Xmx2048m -Dfile.encoding=UTF-8 -Duser.country=US -Duser.language=en -Duser.variant \
  -Dorg.gradle.daemon=false \
  -javaagent:"$HOME/workspace/tools/gradle-8.7/lib/agents/gradle-instrumentation-agent-8.7.jar" \
  -cp "$HOME/workspace/tools/gradle-8.7/lib/gradle-launcher-8.7.jar" \
  org.gradle.launcher.GradleMain -g "$GH" assembleDebug --offline --console=plain "$@"
