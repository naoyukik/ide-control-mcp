# Plan: MCP ポート設定 UI (Issue #14)

- **Track ID**: mcp-port-settings-ui_20261130
- **Track Type**: Feature
- **Spec**: [spec.md](./spec.md)
- **調査記録**: [evidence_report.md](./evidence_report.md)

本プランは `conductor/workflow.md` の TDD 手法 (Red -> Green -> Refactor) に従う。
採用アーキテクチャは Option C (evidence_report.md 第 5 節) で、依存方向は
UI -> App -> Domain <- Infra を遵守する (`architecture_rules.md:11`)。
有効ポート範囲は `1..65535`、既定値は `3000` とする (evidence_report.md 3 節の委任判断)。
各フェーズのコミット直前に Pre-Commit Formatting を必須手順として実行する (`workflow.md:14-18`)。
各フェーズの末尾に Phase Verification & Checkpoint を配置する。

## Phase 1: 規約更新とドメインモデル (Domain) [checkpoint: aef2efe]

- [x] Task: `conductor/code_styleguides/architecture_rules.md` の層とパッケージ対応表へ UI `settings` を追記する [aef2efe]
  - [x] UI 層のパッケージ列に「`settings` (設定画面。追加時に新設)」を追記する (`architecture_rules.md:45-56` の規則により表の先行更新が必須)
- [x] Task: ポート値オブジェクトの失敗テストを書く (Red) [aef2efe]
  - [x] `com.github.naoyukik.idecontrolmcp.domain` に `McpServerPortTest` を作成する
  - [x] `1` と `65535` が有効であることを検証する
  - [x] `0`、`65536`、負数が無効であることを検証する
  - [x] 既定値が `3000` であることを検証する
  - [x] テストは IntelliJ Platform を起動せずに実行する (`architecture_rules.md:68`)
  - [x] テストを実行し、期待どおり失敗することを確認する
- [x] Task: `McpServerPort` を実装する (Green) [aef2efe]
  - [x] 範囲 `1..65535` と既定値 `3000` を持つ値オブジェクトを純粋 Kotlin で定義する
  - [x] `com.intellij.*` を import しない (`architecture_rules.md:27`)
  - [x] テストを実行し、すべて通ることを確認する
- [x] Task: `McpServerEndpoint` の URL 合成をポート引数化する (Red -> Green) [aef2efe]
  - [x] `url(port)` が host・port・path を正しく合成する失敗テストを先に追加する
  - [x] `url` を `val` からポート引数の関数へ変更し、`PORT` 定数を `DEFAULT_PORT = 3000` へ改称する
  - [x] 呼び出し側 (`McpServerLifecycleImpl`、`McpServerService`) は既定値を渡す最小変更にとどめる
  - [x] 関連テストを再実行する
- [x] Task: 実装を整理する (Refactor) [aef2efe]
  - [x] `Domain` から `com.intellij.*`、`App`、`UI`、`Infra` への参照がないことを確認する
  - [x] テストを再実行し、通ることを確認する
- [x] Task: Pre-Commit Formatting [aef2efe]
  - [x] `CI=true ./gradlew ktfmtCheck` を実行する
  - [x] 未整形ファイルがある場合は `CI=true ./gradlew ktfmtFormat` を実行し、再度 `CI=true ./gradlew ktfmtCheck` が成功することを確認する
- [x] Task: Phase Verification & Checkpoint (Refer to workflow.md) [aef2efe]

## Phase 2: ライフサイクルのポート引数化 (Domain / Infra) [checkpoint: aa97918]

- [x] Task: カスタムポートでの起動・停止・占有失敗の失敗テストを書く (Red) [aa97918]
  - [x] `McpServerLifecycleImplTest` を引数ポートへ更新する。空きポートは `ServerSocket(0)` で探索する
  - [x] カスタムポートで起動後に `initialize` に応答することを検証する
  - [x] 停止後にポートが解放されることを検証する
  - [x] 占有ポートで起動が例外を伝えることを検証する
  - [x] テストを実行し、期待どおり失敗 (コンパイルエラーを含む) することを確認する
- [x] Task: `McpServerLifecycle.start(port)` へ変更する (Green) [aa97918]
  - [x] `McpServerLifecycle.start` にポート引数を追加する (`McpServerLifecycle.kt:13`)
  - [x] `McpServerLifecycleImpl` が引数ポートへバインドする (`McpServerLifecycleImpl.kt:42-43`)
  - [x] `NoOpMcpServerLifecycle` とテスト内 Fake を新シグネチャへ更新する
  - [x] `McpServerService` の呼び出しは `McpServerEndpoint.DEFAULT_PORT` を渡す最小変更にとどめる
  - [x] テストを実行し、すべて通ることを確認する
- [x] Task: 実装を整理する (Refactor) [aa97918]
  - [x] `Infra` から `App`・`UI` への参照がないことを確認する (`architecture_rules.md:30`)
  - [x] テストを再実行し、通ることを確認する
- [x] Task: Pre-Commit Formatting [aa97918]
  - [x] `CI=true ./gradlew ktfmtCheck` を実行する
  - [x] 未整形ファイルがある場合は `CI=true ./gradlew ktfmtFormat` を実行し、再度 `CI=true ./gradlew ktfmtCheck` が成功することを確認する
- [x] Task: Phase Verification & Checkpoint (Refer to workflow.md) [aa97918]

## Phase 3: 設定の永続化と起動への反映 (App) [checkpoint: b2d5e59]

- [x] Task: `McpServerSettingsService` の失敗テストを書く (Red) [b2d5e59]
  - [x] 未設定時のポートが既定値 `3000` であることを検証する
  - [x] 変更したポートが `getState()` へ反映されることを検証する
  - [x] `loadState()` で保存済みポートが復元されることを検証する
  - [x] `loadState()` が範囲外の値を受け取った場合に既定値へ戻ることを検証する (防御的処理)
  - [x] テストを実行し、期待どおり失敗することを確認する
- [x] Task: `McpServerSettingsService` を実装する (Green) [b2d5e59]
  - [x] `services` パッケージに `@Service(Service.Level.APP)` の永続化サービスを作成する
  - [x] `PersistentStateComponent<State>` を実装し、`@State` と `@Storage("mcpServerSettings.xml")` を付与する (App レベルはカスタム xml 推奨、`other.xml` 非推奨の一次情報に基づく)
  - [x] 内部 `State` クラスのポートは `var port: Int = 3000` とし、`loadState` で範囲外値を既定値へ戻す
  - [x] テストを実行し、すべて通ることを確認する
- [x] Task: `McpServerService` が保存ポートを起動時に読み込む (Red -> Green) [b2d5e59]
  - [x] 保存済みポートが `lifecycle.start` へ渡ることを `replaceService` 差し替えで検証する失敗テストを `McpServerServiceTest` に追加する (`McpServerServiceTest.kt:54-67` のパターン)
  - [x] `requestStart()` のタイミングで `McpServerSettingsService` からポートを読み、`start(port)` へ渡す
  - [x] 起動に使用したポートを `currentPort` として公開する (重複検証での自ポート除外に使用)
  - [x] 起動ログが `url(port)` を出力するよう更新する (`McpServerService.kt:47,55`)
  - [x] テストを実行し、すべて通ることを確認する
- [x] Task: 実装を整理する (Refactor) [b2d5e59]
  - [x] 依存方向 (`App` -> `Domain`、`App` -> `App`) を確認し、`Infra` から `App` (設定サービス) への参照が生じていないことを確認する
  - [x] テストを再実行し、通ることを確認する
- [x] Task: Pre-Commit Formatting [b2d5e59]
  - [x] `CI=true ./gradlew ktfmtCheck` を実行する
  - [x] 未整形ファイルがある場合は `CI=true ./gradlew ktfmtFormat` を実行し、再度 `CI=true ./gradlew ktfmtCheck` が成功することを確認する
- [x] Task: Phase Verification & Checkpoint (Refer to workflow.md) [b2d5e59]

## Phase 4: ポート利用可否の判定 (Domain / Infra) [checkpoint: 55b092e]

- [x] Task: `McpServerPortAvailabilityImpl` の失敗テストを書く (Red) [55b092e]
  - [x] 空きポートが「利用可能」と判定されることを検証する
  - [x] `ServerSocket` で占有したポートが「利用不可」と判定されることを検証する
  - [x] テストを実行し、期待どおり失敗することを確認する
- [x] Task: 可否判定の境界と実装を作成する (Green) [55b092e]
  - [x] `Domain` に `McpServerPortAvailability` インターフェースを定義する
  - [x] `Infra` に `McpServerPortAvailabilityImpl` を作成し、localhost の `ServerSocket` bind 試行 (try-with-resources) で判定する
  - [x] `plugin.xml` へ `applicationService` として登録し、テスト差し替え用の Fake を `testServiceImplementation` に指定する (`plugin.xml:17-20` の既存パターン)
  - [x] テストを実行し、すべて通ることを確認する
- [x] Task: 実装を整理する (Refactor) [55b092e]
  - [x] `Infra` が `Domain` の境界のみを実装していることを確認する
  - [x] テストを再実行し、通ることを確認する
- [x] Task: Pre-Commit Formatting [55b092e]
  - [x] `CI=true ./gradlew ktfmtCheck` を実行する
  - [x] 未整形ファイルがある場合は `CI=true ./gradlew ktfmtFormat` を実行し、再度 `CI=true ./gradlew ktfmtCheck` が成功することを確認する
- [x] Task: Phase Verification & Checkpoint (Refer to workflow.md) [55b092e]

## Phase 5: 設定画面 (UI) [checkpoint: 33d1fe3]

- [x] Task: 設定画面の検証ロジックの失敗テストを書く (Red) [33d1fe3]
  - [x] 検証判定 (範囲チェックは Domain ルール、重複チェックは Fake `McpServerPortAvailability`) を純粋関数として切り出し、単体テストする
  - [x] 実行中の自サーバーのポートが重複判定から除外されることを検証する
  - [x] テストを実行し、期待どおり失敗することを確認する
- [x] Task: `McpServerSettingsConfigurable` を実装する (Green) [33d1fe3]
  - [x] `settings` パッケージ (UI 層) に Kotlin UI DSL v2 の `BoundConfigurable` を作成する
  - [x] ポート入力欄 (`intTextField`。提供 API の範囲指定が不確かな場合は `textField` で代替) を配置し、保存値へバインドする
  - [x] `validationOnInput` で範囲外・非数値をインラインエラー表示する (公式サンプルのポート検証パターンに準拠)
  - [x] `validationOnApply` で重複ポートを判定する。判定は Domain ルールと `McpServerPortAvailability` を使い、UI から直接ソケット通信を行わない (`architecture_rules.md:29`)
  - [x] 「変更は次回のサーバー起動時に反映される」旨のコメント行を表示する (FR6)
  - [x] `messages/MyBundle.properties` へ文言キーを追加する (英語、`product-guidelines.md:5`)
  - [x] `plugin.xml` へ `applicationConfigurable` を登録する (`parentId="ai"`、id / instance 指定)
  - [x] テストを実行し、すべて通ることを確認する
- [x] Task: パネルの動作テストを書く (Red -> Green) [33d1fe3]
  - [x] 初期表示が保存値であること、`isModified` が変更検知すること、`apply` が設定サービスへ保存することを検証する (`BasePlatformTestCase`)
  - [x] 範囲外値で適用がブロックされることを検証する
  - [x] テストを実行し、すべて通ることを確認する
- [x] Task: 実装を整理する (Refactor) [33d1fe3]
  - [x] `UI` から `Domain`・`App` への参照のみであり、`Infra` 参照と直接の外部通信がないことを確認する
  - [x] テストを再実行し、通ることを確認する
- [x] Task: Pre-Commit Formatting [33d1fe3]
  - [x] `CI=true ./gradlew ktfmtCheck` を実行する
  - [x] 未整形ファイルがある場合は `CI=true ./gradlew ktfmtFormat` を実行し、再度 `CI=true ./gradlew ktfmtCheck` が成功することを確認する
- [x] Task: Phase Verification & Checkpoint (Refer to workflow.md) [33d1fe3]

## Phase 6: 統合検証と手動確認 [checkpoint: 754c6c5]

- [x] Task: 品質ゲートを通す
  - [x] `CI=true ./gradlew check verifyPlugin` を実行し、成功を確認する
  - [x] 依存方向の最終確認 (`architecture_rules.md:74`)。`Domain` への `com.intellij.*` import なし、`Infra` から `App`・`UI` 参照なし、`UI` から `Infra` 参照なし
- [x] Task: `runIde` による手動検証
  - [x] Settings | AI に設定ページが表示され、既定値 3000 が入力欄にあることを確認する (HQ 目視確認済み。表示名は `754c6c5` で `IDE Control MCP` へ変更)
  - [x] ポートを有効値へ変更し OK を押すと、実行中のサーバーが再起動しないことを確認する (HQ およびユーザーが確認済み)
  - [x] IDE を再起動し、idea.log の起動ログが保存ポートの URL を出力することを確認する (`http://127.0.0.1:4321/mcp`)
  - [x] MCP クライアントから保存ポートの URL へ `initialize` を送信し、応答を確認する (HTTP 200 とプロトコルバージョンを確認)
  - [x] 範囲外の値 (`0`、`65536`) を入力し、インラインエラーが表示されて適用できないことを確認する (HQ およびユーザーが確認済み)
  - [x] 他プロセスが占有するポートへ変更しようとし、インラインエラーが表示されることを確認する (HQ およびユーザーが確認済み)
  - [x] IDE を再起動し、永続化ファイル (`mcpServerSettings.xml`) に保存値が維持されていることを確認する (`config_runIde` に 4321 を設定し再起動で反映)
- [x] Task: Pre-Commit Formatting
  - [x] `CI=true ./gradlew ktfmtCheck` を実行する
  - [x] 未整形ファイルがある場合は `CI=true ./gradlew ktfmtFormat` を実行し、再度 `CI=true ./gradlew ktfmtCheck` が成功することを確認する
- [x] Task: Phase Verification & Checkpoint (Refer to workflow.md) [754c6c5]

## Phase: Review Fixes
- [x] Task: Apply review suggestions b0edebf
