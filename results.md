# Light2（ライトアプリ）作成結果

懐中電灯アプリ「Light2」を新規作成し、デバッグビルド成功まで完了しました。
ユーザーの要件（「もうそれだけでいい」＝余分な機能は付けない）に合わせ、
当初入っていたストロボ／SOS／自動オフタイマー／画面ライト（7色）は**削除済み**です。

- プロジェクト: `~/workspace/light2`
- パッケージ: `com.mushamusha8181.light2`
- minSdk 26 / targetSdk 36 / compileSdk 36
- APK: `~/workspace/light2/app/build/outputs/apk/debug/app-debug.apk`（約8.1MB / 8,415,859バイト）
- GitHub へはプッシュしていません（ローカルのみ。リポジトリ `light2` の作成は 403 で不可だったため未実施）

## 実装した機能（これだけ）

### トーチ（カメラフラッシュ）
- 大きな電源ボタンで ON/OFF。点灯中はボタンの発光グラデーション＋グロー（光晕）の鼓動アニメーションで状態が一目で分かる
- **強度調整（必須機能として実装）**: 統一 **5段階（弱→強）**
  - Android 13（API 33）以降で端末が複数段階のトーチ強度に対応している場合、`CameraManager.turnOnTorchWithStrengthLevel`（Torch Strength API）を使い、端末の対応範囲（`FLASH_INFO_STRENGTH_MAXIMUM_LEVEL`）の最小〜最大へ5段階を均等に割り当てて切り替える（レベル1＝端末最小、レベル5＝端末最大）。点灯中に段階を変えると即反映、消灯中は次回点灯時に反映
  - 非対応端末では ON/OFF のみ（その旨の注記を表示）
- 点灯中は画面スリープ防止、操作時の触覚フィードバック
- `CameraManager.TorchCallback` で実機のトーチ状態とUIを同期（他アプリがカメラを取った／システムが消灯した場合もUIが追従）。点灯要求が失敗した場合は ON 表示にせず「今はフラッシュを使えません」を表示
- 画面再生成（言語変更等）では強度と点灯状態を復元。アプリ終了時は必ず消灯
- 権限は最小限: トーチ制御にランタイム権限は不要。宣言は広告用の INTERNET / ACCESS_NETWORK_STATE のみ（不要だった FLASHLIGHT / VIBRATE は削除）

### デザイン
- ダーク基調（深紺グラデーション）＋琥珀色ネオンの発光UI、放射状グロー、パルスアニメーション、押下バウンス
- チップ式の5段階選択

## 多言語対応（19言語）

UI文字列は全て `strings.xml` にリソース化し、以下19ロケールの翻訳を用意しました（Google Play 主要国カバー）:
日本語、英語（デフォルト）、スペイン語、ポルトガル語、ドイツ語、フランス語、イタリア語、ロシア語、韓国語、簡体字中国語、繁体字中国語、ヒンディー語、インドネシア語、タイ語、ベトナム語、アラビア語、トルコ語、ポーランド語、オランダ語。
アラビア語は `supportsRtl=true` で RTL 対応（レイアウトは start/end 指定で反転対応）。APK 内に全ロケールのリソースが含まれ、削除した機能の文字列が残っていないことを aapt2 で確認済み。

## フォント選定と根拠

- 見出し・ブランド表示用に **Rajdhani**（Google Fonts、OFL ライセンス）を同梱。角張ったテクノ系デザインがネオン計器風UIに合い、ラテン文字＋デーヴァナーガリー（ヒンディー語）をカバーする
- Rajdhani に無い文字（漢字・かな・ハングル・アラビア・タイ・キリル等）は、Android のグリフ単位フォールバックで端末標準の **Noto 系フォントチェーン**が自動適用されるため、どの言語でも豆腐（□）にならない。本文は最初からプラットフォーム標準 sans-serif（Noto）を使用し、カバー率を優先した
- フォントは `res/font/rajdhani.xml` のフォントファミリとして 400/500/600/700 を定義

## 文字コード

- ソース・リソースは全て UTF-8 で統一。`gradle.properties` に `-Dfile.encoding=UTF-8`、全 XML に `encoding="utf-8"` 宣言
- フランス語のアポストロフィは AAPT 仕様に合わせてエスケープ済み

## AdMob 組み込み状況

- Google Mobile Ads SDK `play-services-ads:24.9.0` を組み込み、画面下部にバナーを表示（初期化・pause/resume/destroy 対応）
- **現在は Google 公式のテスト用IDを使用**（ユーザーの実ID未提供のため）
  - アプリID: `ca-app-pub-3940256099942544~3347511713`（AndroidManifest.xml の meta-data にも設定済み、APK 内で確認済み）
  - バナーユニットID: `ca-app-pub-3940256099942544/6300978111`
- **差し替え箇所は1か所に集約**: `app/src/main/java/com/mushamusha8181/light2/AdConfig.kt` の `APP_ID` / `BANNER_UNIT_ID` 定数（実IDへ変える際は AndroidManifest.xml の meta-data 値も `APP_ID` と一致させること）

## ビルド結果

- 成功コマンド: `./build.sh`（内部で Gradle 8.7 を `--offline` 実行し `assembleDebug`）
  - この VM は Java の直接通信が塞がれているため、依存は `~/workspace/local-maven` にミラーして使用（`fetch_deps.py` に AdMob と Kotlin 2.1.0 のシード追加済み）
- 結果: **BUILD SUCCESSFUL**、APK 生成確認済み（削除・修正後の再ビルドでも成功）
- 途中の調整: AdMob 24.9.0 が Kotlin 2.1.0 メタデータを要求するため Kotlin プラグインを 1.9.23 → **2.1.0** に更新。navi と同様に `checkDebugAarMetadata` タスクは VM の Gradle NPE 回避のため無効化

## 残課題

- 実機未検証（この VM では端末接続なし）。トーチ強度の段階数は実機依存（対応機種でのみ有効、非対応機は ON/OFF 動作）
- 本番公開時は: AdConfig と Manifest の実ID差し替え、EEA 向け UMP 同意フローの追加、リリース署名（keystore）設定、プライバシーポリシー用意が必要
- アイコンはベクターのアダプティブアイコンのみ（旧来 PNG は未作成、minSdk 26 のため実用上問題なし）

## 追加修正（2026-12-22）: 診断表示の削除と非対応端末での強度UI非表示

ユーザー指摘により、以下の2点を修正した。

### 1. MAX / NOW 数字表示（開発用診断表示）を削除

- チップ下に常時表示していた「MAX <端末最大> / NOW <読み戻し値>」の診断行を廃止。使い手には意味が伝わらない開発側の切り分け用表示だったため、製品表示から除去した
- あわせて診断専用だった仕組みも一掃:
  - `MainActivity.refreshStrengthNote()` / `scheduleStrengthReread()` / 遅延再読み Runnable / 関連定数を削除
  - `TorchController.currentStrengthLevel()`（読み戻し専用API）を削除
  - レイアウト `activity_main.xml` の `strengthNote` TextView を削除

### 2. 強度非対応端末では強度セクション自体を非表示に

- 当初案の「注記を平易な文言で残す」は取り消し。非対応端末向けの注記自体を出さない方針に変更した
- 強度ラベル＋5段階チップを含むセクション全体（`intensitySection`）を、`TorchController.strengthSupported` が false の端末では `View.GONE` にする。非対応端末の画面は電源ボタンと状態表示だけになり、効かない操作要素も説明文も出ない
- 注記文字列 `strength_unsupported` は未使用になったため、デフォルト＋18ロケールの全19ファイルから削除した

### 維持したもの

- カメラID選択の修正はそのまま維持: 背面フラッシュ付きカメラを全て走査し、`FLASH_INFO_STRENGTH_MAXIMUM_LEVEL` が最大のIDを選ぶ（最初に見つけた背面カメラで決め打ちしない）
- 強度5段階チップ、対応端末での Torch Strength 制御、点灯失敗時にON表示にしない処理、他アプリにカメラを取られた際のUI同期は変更なし

### ビルド結果

- `./build.sh`（`assembleDebug`）で **BUILD SUCCESSFUL** を再確認
- APK: `app/build/outputs/apk/debug/app-debug.apk`（約8.4MB）
- GitHub へのプッシュはしていない（指示通り）。実機検証は未実施

## 追加機能（2026-12-22）: 広告を消す買い切り課金（Google Play Billing）

ユーザー指示により、AdMob 広告を消せる有料の買切りプランを追加した。

### 実装内容

- **課金ライブラリ**: Google Play Billing Library `com.android.billingclient:billing:7.0.0` を追加（依存は `fetch_deps.py` で `~/workspace/local-maven` にミラー済み）。AndroidManifest に `com.android.vending.BILLING` 権限を追加
- **商品**: 非消費型（買い切り）のアプリ内商品1つ。商品IDは `AdConfig.kt` の `REMOVE_ADS_PRODUCT_ID` 定数に集約（現在は仮ID `light2_remove_ads`）
  - **Play Console での商品登録（ID・価格の設定）はユーザー側作業**。このIDと一致する商品を Play Console の「アプリ内商品」で作成しないと、購入フローは起動しない
- **処理クラス**: `RemoveAdsBilling.kt` を新設
  - 起動時に Play へ接続し `queryPurchasesAsync` で購入状態を照会。他端末での購入・再インストール後の復元に対応し、照会成功時にローカル状態と突き合わせて補正する（返金・取り消し時は広告表示に戻る）
  - 購入状態は SharedPreferences に保持し、起動直後はキャッシュで広告の有無を決める（購入済みユーザーの画面に広告が一瞬出ることを防ぐ）。Play 照会が失敗した場合はキャッシュを維持し、広告を誤って戻さない
  - 未承認の購入には `acknowledgePurchase` を実行（非消費型の必須処理。未承認だと3日後に自動返金される）
  - 商品詳細から現地通貨の価格を取得し、購入ボタンに表示する
- **導線（UI）**: 強度セクションの下・バナーの上に「広告を消す（買い切り）」ボタンを配置。価格取得後は「広告を消す（¥◯◯・買い切り）」のように価格込み表示。購入済みの場合はボタンが「購入済み（広告は表示されません）」の無効状態になり、再購入できない
- **広告の出し分け**: 購入済みなら AdMob バナーを生成せず、既に表示中なら破棄して広告コンテナを `GONE` にする。未購入時は従来通りバナーを表示
- **文言**: `remove_ads` / `remove_ads_with_price` / `remove_ads_purchased` の3文字列を全19ロケールに追加

### ビルド結果

- `./build.sh`（`assembleDebug`）で **BUILD SUCCESSFUL** を確認
- 実機・Play 環境での購入フロー検証は未実施（Play Console の商品登録とライセンステストが必要）
