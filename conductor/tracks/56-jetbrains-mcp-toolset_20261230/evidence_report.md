# Evidence Report — 56-jetbrains-mcp-toolset_20261230

Issue #56「feat: JetBrains MCP ツールとして 4 機能を追加」に対応する実装前調査の記録である。`autonomous-researcher` Step 1-4 を 2026-12-30 に実施した。

## 1. Discovery Summary (Step 1)

- **Problem Statement**: 自前の Ktor CIO + MCP Kotlin SDK 0.16.0 サーバーで公開している 4 ツール（`open_project` / `close_project` / `pin_tab` / `unpin_tab`）を、JetBrains 公式 `mcp-server` プラグインの `McpToolset` 拡張ポイント方式へ移行する。JSON スキーマ生成、引数検証、ディスパッチ、エラー処理をフレームワークへ委譲し、公式 README の規約に沿って保守できる状態にする。
- **Scope**: `build.gradle.kts` と `plugin.xml` の依存確定、`McpToolset` 実装（infra）、4 ツールの `@McpTool` suspend fun 化、暗黙 `projectPath` への移行、`mcpFail` によるエラー応答への移行、公式テスト基盤による検証、自前サーバーの段階的削除、ドキュメント更新。
- **Non-Goals**: 4 ツール以外の新規ツール追加。macOS (APFS) での実機検証。Marketplace 公開手続き（Track #50）。公式 `mcp-server` プラグイン自体への直接改変。
- **Constraints**:
  - `sinceBuild = 263` のため、公式プラグインへの依存追加が配布範囲を狭めることはない（対象は既に 2026.3 以降のみ）。
  - `conductor/code_styleguides/architecture_rules.md` の 4 層規約（UI / App / Domain / Infra）と依存方向。
  - TDD（red / green / refactor）、コミット前 `CI=true ./gradlew ktfmtCheck`。
  - 技術スタック変更は `conductor/tech-stack.md` を実装より先に更新する。
- **Success Criteria**:
  1. 公式 MCP サーバー経由で 4 ツールが一覧され、呼び出せる。
  2. 公式テスト基盤による成功系・失敗系テストが `./gradlew check` で通る。
  3. 自前 Ktor サーバーとの関係がコードとドキュメントで確定している。
  4. `check` と `verifyPlugin` が CI で通る。

## 2. Codebase Findings (Step 2)

- **Similar Implementations**:
  - `src/main/kotlin/com/github/naoyukik/idecontrolmcp/infra/McpServerLifecycleImpl.kt:33-104`: Ktor CIO + SDK `Server` への 4 ツール登録。`addTool` に名前・説明・手組みスキーマ・annotations を渡す現行方式。
  - `src/main/kotlin/com/github/naoyukik/idecontrolmcp/infra/OpenProjectTool.kt:22-79`: `CallToolRequest` の引数パースと `ProjectOpenOutcome` から `CallToolResult` への変換。エラー文言は事象と次の行動を含む。
  - `src/main/kotlin/com/github/naoyukik/idecontrolmcp/infra/TabPinToolSupport.kt:50-125`: `pin_tab` / `unpin_tab` の共通引数パースと outcome 変換。プロジェクト未一致・ファイル不在・タブ未オープンを理由別のエラーにする。
  - `src/main/kotlin/com/github/naoyukik/idecontrolmcp/infra/IntelliJProjectOpener.kt:28-69`: バックグラウンドスレッド前提。`OpenProjectTask { forceOpenInNewFrame = true }` で常に新規ウィンドウ。`CancellationException` を信頼ダイアログの取りやめとして扱う。
  - `src/main/resources/META-INF/plugin.xml:15-46`: `applicationService` により Domain インターフェースと Infra 実装を接続。`IdeProjectCloser` / `IdeProjectOpener` / `IdeTabPinner` / `ProjectPathMatcher` を登録。
  - `build.gradle.kts:12-49`: MCP Kotlin SDK 0.16.0 と Ktor 3.6.1 への依存。coroutines は IDE バンドル版へ合わせて除外。
- **Architecture and Dependency Notes**: 4 層規約に従い Domain は純粋 Kotlin で、`ProjectPath` / `TabFilePath` などの値オブジェクトと Outcome 型が置かれている。`OpenProjectTool` / `CloseProjectTool` / `PinTabTool` / `UnpinTabTool` / `TabPinToolSupport` は SDK 型（`CallToolRequest` / `CallToolResult` / `ToolSchema` / `ToolAnnotations`）へ直接依存しており、公式方式ではツールセット クラスへ置き換わる。プロジェクトの特定は現在 `ProjectPathMatcher` によるパス比較（ファイルシステム実体一致）だが、公式方式ではフレームワークが解決済み `Project` を coroutine context へ注入するため、パス比較の責務の多くがフレームワークへ移る。
- **Reusable Components**: Domain の値オブジェクトと Outcome 型（`ProjectPath` / `TabFilePath` / `ProjectOpenOutcome` / `ProjectCloseOutcome` / `TabPinOutcome`）、`IntelliJProjectOpener` / `IntelliJProjectCloser` / `IntelliJTabPinner` の IntelliJ API 実装、`MyBundle` による UI 文言の枠組み。
- **Estimated Impact Area**: `infra` 全域、`services`、`startup`、`settings`、`domain` の `McpServerPort*` / `McpServerState*` 群、`plugin.xml`、`build.gradle.kts`、`README.md` / `README.ja.md`、`conductor/` の `product.md` / `tech-stack.md` / `architecture_rules.md`。テストは `src/test/kotlin` の対応構造一式。

## 3. Clarifying Questions (Step 3)

- **Open Questions**:
  1. 自前 Ktor サーバーの去決（併存継続 / 即時完全置換 / 段階的移行）。
  2. `open_project` のパラメータ設計。フレームワーク暗黙の `projectPath`（既存オープンプロジェクトの指定）と、本ツール固有の「これから開くパス」が衝突する。
  3. JUnit 4 から 5 へのの扱い。公式テスト基盤は JUnit 5 ベース。
  4. フレームワーク解決済み `Project` の Domain インターフェースへの渡し方（パスベースのままか、プロジェクト注入へ再設計するか）。
- **User Answers / Delegations**:
  1. HQ が 2026-12-30 に「配置と登録まで自動で完了し、未解決事項を報告せよ」と一括委任した。以下の仮決定で spec / plan を起草し、レビュー時に確定する。
  2. HQ が 2026-12-30 に `open_project` のブートストラップ問題へ対策を決定した。Issue #43（`list_projects`）を前提課題として Phase 2 で先行実装する。あわせて公式 `noSuitableProjectError` の `structuredContent` 列挙を使ったエラー時リトライ案内を `open_project` の説明文へ含める。
  3. HQ が 2026-12-31 に最終決定した（方針 1）。JetBrains MCP の「最低 1 つの既存オープンプロジェクトが必要」という制限を受け入れ、`open_project` を含む 4 ツールを公式 `McpToolset` へ移行する。自前 Ktor サーバーの削除は Issue #57 で本 track の実機検証完了後に実行する。`open_project` の対象パス引数名は `path_to_open` とする。Issue #43 は本 track の前提から外し、発見経路は公式 `noSuitableProjectError` のエラー列挙とする。項 2 の 2026-12-30 案（`list_projects` 前提課題化と `path` 引数名）は本決定で置き換えた。
- **Unresolved Items**:
  1. 公式テスト基盤（`intellij.mcpserver.testFramework` モジュールの `McpToolsetTestBase` / `testMcpTool`）が下流プラグインのテストから参照可能か。Phase 1 で検証し、不可の場合は自前ハーネスへ切り替える。
  2. 公式内蔵ツールセットとの同名重複の有無。Phase 2 で実機のツール一覧で確認する。

## 4. 将来の修正で期待される挙動 (Expected Behavior)

- 公式 MCP サーバーのツール一覧に本プラグインの 4 ツールが現れ、MCP クライアントから呼び出せる。
- `close_project` / `pin_tab` / `unpin_tab` は明示 `projectPath` 引数を廃止し、フレームワーク暗黙の `projectPath` と `currentCoroutineContext().project` で対象プロジェクトを得る。クライアントが `projectPath` を指定した場合は公式の strict モード解決が働き、未指定ならセッション連鎖（ヘッダー、セッション値、MCP セッションルーツ）で解決される。複数プロジェクトが開いていて解決できない場合は公式の `noSuitableProjectError` が構造化エラーとして返る。
- 全ツールが公式フレームワーク上で「既に 1 つ以上のプロジェクトが開いている状態」を前提として動作する（方針 1、HQ 決定 2026-12-31）。既存オープンプロジェクトの発見経路は公式 `noSuitableProjectError` がエラー本文と `structuredContent` へ列挙する一覧である。Issue #43 の `list_projects` は本 track の前提から外れた。
- `open_project` は開く対象を固有パラメータ `path_to_open` で指定する。既存の挙動（常に新規ウィンドウ、既に開いていれば新規ウィンドウを開かず成功応答、信頼判定は IDE 標準ダイアログに委譲）を維持する。暗黙 `projectPath`（呼び出し対象の既存オープンプロジェクト）と `path_to_open`（開きたいプロジェクトの絶対パス）の意味分離を説明文へ明記する。あわせて、`projectPath` が拒否された場合は `noSuitableProjectError` のエラー本文と `structuredContent` に列挙される既存オープンプロジェクトを指定して再呼び出す旨の案内を説明文へ含める（HQ 決定 2026-12-31）。
- 期待される失敗（パス不正、ファイル不在、タブ未オープン、保存拒否、信頼ダイアログのキャンセル）は `mcpFail` で LLM 向けエラーとして返る。`CancellationException` は捕捉しない。
- 既定値は JSON スキーマへ出力されないため、`@McpDescription` 本文に明記する。
- 自前サーバー（`McpServerLifecycleImpl` / `McpServerStartupActivity` / `McpServerSettingsService` / `McpServerPort*` 群 / `McpServerEndpoint` / 設定 UI）は公式経路の検証後に削除され、待ち受けポートと ON/OFF 設定は公式サーバーの設定へ集約される。

## 5. Architecture Options (Step 4)

### Option A: Minimal Changes — 公式 toolset 追加のみ、自前サーバー存置

- **Change Targets**: `build.gradle.kts`、`plugin.xml`、新規 toolset 1 クラス。自前サーバー関連は無変更。
- **Pros**: 差分最小。既存利用者（自前ポートへ接続するクライアント）への影響がない。
- **Cons/Risks**: SDK / Ktor 依存と coroutines 除外の運用負担が残る。認証なしポートのまま（セキュリティ面で公式に劣る）。二重の公開経路が恒久化し、保守対象が倍増する。Issue のゴール「公式規約に沿って保守できる状態」から外れる。
- **Validation Plan**: toolset 登録と 4 ツールのテスト。

### Option B: Clean Architecture — toolset を新規レイヤー構成へ再編

- **Change Targets**: ツールセット専用の新しいパッケージ構成と Domain 再編。すべてのインターフェースを Project 注入型へ再設計。
- **Pros**: フレームワーク方式への理想的な適合。
- **Cons/Risks**: `architecture_rules.md` のパッケージ表改訂と大規模 Domain 再編が必要で、Issue のスコープを超える。既存の well-tested な Domain 実装（ポート選択を除く）を作り直す価値がない。
- **Validation Plan**: 全 Domain テストの書き直し。

### Option C: Pragmatic Balance — infra への toolset 追加と段階的削除（推奨）

- **Change Targets**: `IdeControlMcpToolset` を `infra` へ追加し、既存 Domain サービス（`IdeProjectOpener` / `IdeProjectCloser` / `IdeTabPinner`）と Outcome 型を再利用する。プロジェクト特定のみフレームワーク解決へ移行する。公式経路の検証後に自前サーバー一式を削除する。
- **Pros**: レイヤー規約を維持したまま（Infra から Domain への依存は許可済み）、既存の動作確認済みロジックを最大限再利用できる。SDK / Ktor 依存と coroutines 除外が消え、`settings` UI とポート管理という自前実装の保守負担がなくなる。セキュリティ（認証・同意ゲート）を公式サーバーへ任せられる。
- **Cons/Risks**: 削除フェーズで既存テストの大量削除が必要。公式テスト基盤の下流参照可否が未確定（代替ハーネスで吸収）。公式内蔵ツールとの同名重複があればフィルタ調整が要る。
- **Validation Plan**: Phase 1 で依存と雛形を検証、Phase 2 で 4 ツールを公式テスト基盤で TDD、Phase 3 で自前サーバー削除、Phase 4 でドキュメント更新。各 Phase の終端に checkpoint。（2026-12-31 HQ 決定により、自前サーバー削除は本計画から Issue #57 へ分離された。§5 以降の決定が本行に優先する。）

- **Recommended Option**: Option C
- **Reason**: Issue のゴールが「公式規約に沿った保守」である以上、自前サーバーの存置はゴール達成後も負担として残る。Domain の資産は再利用しつつ、公開経路を一本化する段階的移行が、規約違反なし・リスク管理可能・工程妥当の三拍子で揃う。
- **2026-12-31 追記（HQ 最終決定）**: Option C の削除フェーズを Issue #57 へ分離した。本 track は公式 `McpToolset` への移行と実機検証までを完了し、自前サーバーの削除は #57 が本 track の実機検証完了後に実行する。

## 6. 推奨される実装方針 (Implementation Strategy)

- **Architecture Alignment**: ツールセットクラス `IdeControlMcpToolset` は `com.github.naoyukik.idecontrolmcp.infra` に配置する（Issue の指示どおり Infra から Domain への依存は許可方向）。`plugin.xml` の `<extensions defaultExtensionNs="com.intellij">` へ `<mcpServer.mcpToolset implementation="..."/>` を登録する。Domain インターフェースのプロジェクト特定は、フレームワークが注入した `Project` を `IntelliJ*Impl` 側で受け取る形へ調整する（例: プロジェクトスコープサービス化またはコンストラクタ注入）。Domain の純粋性（`com.intellij.*` の import 禁止）は維持する。
- **Logic Changes**:
  - `open_project`: 固有パラメータ `path_to_open`（絶対パス必須）を宣言し、説明文でフレームワーク暗黙の `projectPath` との違いを明示する。outcome 変換は `OpenProjectTool` の既存文言を `@McpDescription` と `mcpFail` へ移植する。説明文にはエラー時リトライ案内（`noSuitableProjectError` のエラー本文と `structuredContent` 列挙から `projectPath` を再指定）も含める。既存オープンプロジェクトの発見経路も同エラー列挙とし、`list_projects`（Issue #43）は実装しない。
  - `close_project` / `pin_tab` / `unpin_tab`: `projectPath` 引数を宣言しない。`currentCoroutineContext().project` で得た `Project` を実装へ渡す。プロジェクト未一致エラーはフレームワークの `noSuitableProjectError` へ一本化する。
  - エラー文言は既存の「事実と次の行動」形式を引き継ぎ、`mcpFail` で送出する。
  - `@McpToolHints` は既存 `ToolAnnotations` の意図を移植する（`readOnlyHint = FALSE` 系）。
  - UI 文言は `MyBundle.properties` に `toolset.display.name.*` と `tool.description.<wire名>` のキーを追加し、英語で記述する。
- **Validation Plan**: Phase 2 でツールごとに `testMcpTool` による成功系・失敗系テストを TDD で整備する。Phase 3 の削除後は `CI=true ./gradlew check verifyPlugin` で全体検証する。最終的に実機 IDE で公式 MCP サーバー経由の 4 ツール呼び出しを手動確認する。

## 7. Evidence and Alignment

- **Source URLs**:
  - https://github.com/JetBrains/intellij-community/blob/master/plugins/mcp-server/README.md — Writing MCP Tools（公式一次情報。`@McpTool` / `@McpDescription` / `@McpToolHints`、拡張ポイント `com.intellij.mcpServer.mcpToolset`、暗黙 `projectPath`、`mcpFail`、`isExperimental` 既定 true、`displayName()` / `displayDescription()`、`@EncodeDefault`、テスト基盤、§17.5 プロジェクト解決の strict / chaining 両モード）
  - https://raw.githubusercontent.com/JetBrains/intellij-community/master/plugins/mcp-server/mcpserver.plugin/resources/META-INF/plugin.xml — 公式プラグイン ID `com.intellij.mcpServer`
  - https://github.com/JetBrains/intellij-community/tree/master/plugins/mcp-server/mcpserver.testFramework — テスト基盤モジュール `intellij.mcpserver.testFramework`（`McpToolsetTestBase` / `McpTestTools` / `McpToolCalls`、JUnit 5 / `@TestApplication`）
  - https://plugins.jetbrains.com/docs/intellij/plugin-dependencies.html（Context7 経由）— `bundledPlugin(id)` と `<depends>` の宣言方法
  - https://plugins.jetbrains.com/docs/intellij/tools-intellij-platform-gradle-plugin-dependencies-extension.html（Context7 経由）— 同上
- **Research Date**: 2026-12-30
- **Key Findings**:
  - 対象 IDE 2026.3 に `com.intellij.mcpServer (MCP Server)` がバンドルされていることを `CI=true ./gradlew printBundledPlugins -q` で物理確認した。
  - フレームワークは `projectPath` を自前宣言してはならず、自動注入する。既定値はスキーマへ出力されないため説明文へ書く。
  - 公式テスト基盤は JUnit 5 ベースで、`testMcpTool(toolName, input, output)` と `withConnection` を提供する。
  - 公式サーバーには同意ゲート（`McpServerConsentGate`）とトークン検証があり、自前の認証なしポートより安全である。
- **Local Constraint Alignment**:
  - `conductor/code_styleguides/architecture_rules.md` との整合: ツールセットの `infra` 配置は「`Infra` から `Domain` への依存は許可」に適合する。`domain` パッケージの純粋性維持、`plugin.xml` 登録と実装の同期、層パッケージ表の範囲内（`infra` は既存）で収まる。パッケージ表の改訂は不要。
  - `conductor/tech-stack.md` との整合: SDK / Ktor / kotlinx 系依存の削除と `com.intellij.mcpServer` バンドル依存の追加を、実装より先に本ファイルへ反映する。
- **Potential Regressions**:
  - 自前ポート（65501-65535）へ接続している既存クライアントは、削除後に公式サーバー（Settings | AI の IDE as MCP Server）へ再接続が必要になる。README の移行案内で対応する。
  - coroutines 混在問題（tech-stack.md 2026-11-29 追記）は SDK 削除で根本解消するが、削除前の併存期間中も現状の除外設定が効いているため影響はない。
  - JUnit 4 テストと JUnit 5 テストの混在が必要になる期間がある。Gradle 側で双方のエンジンが動くことを Phase 1 で確認する。
- **Residual Risks / Unknowns**:
  - 公式テスト基盤モジュールの下流参照可否（Phase 1 で検証、不可なら `McpTestTools` 相当の自前ハーネスへ切替）。
  - 公式内蔵ツールセットとの同名重複（Phase 2 で実機確認、重複時は `McpToolFilterProvider` またはツール名調整）。
  - `open_project` のブートストラップ問題と暗黙 `projectPath` による LLM の混乱。LLM は接続先 IDE で開いているプロジェクトを事前に知らないため、公式フレームワークの strict mode が `projectPath` を先に解決する構造では、最初のプロジェクトを開く際に渡すべき `projectPath` を決定できない。HQ は 2026-12-31 に方針 1 を採択した: 「最低 1 つの既存オープンプロジェクトが必要」という制限を受け入れ、既存オープンプロジェクトの発見経路は公式 `noSuitableProjectError` がエラー本文と `structuredContent` へ列挙する一覧とする。あわせて `open_project` の `@McpDescription` へ、`projectPath` が拒否された場合にエラー列挙から既存オープンプロジェクトを選んで再呼び出す旨の案内と、`projectPath`（呼び出し対象の既存オープンプロジェクト）と `path_to_open`（開きたいプロジェクトの絶対パス）の意味分離を明記する。全プロジェクトが閉じている状態では `path_to_open` を渡してもツール本体へ到達しない制約も明記する（2026-12-29 の `open_file_in_editor` 実験、2026-12-30 の実機実験 A・B で実測。第 8 節）。Issue #43（`list_projects`）は本 track の前提から外れた（2026-12-30 案から変更）。残るリスクとして、説明文を読んだ LLM が実際に混乱せず `projectPath` / `path_to_open` を使い分け、拒否時にエラー列挙から再選択できるかは実運用での観察が必要であり、実機検証項目として残す。

## 8. 実機実験記録 (2026-12-30)

本節の実験結果に基づき、HQ は 2026-12-31 に設計判断を確定した（方針 1: 「最低 1 つの既存オープンプロジェクトが必要」という制限を受け入れ、`open_project` を含む 4 ツールを公式 `McpToolset` へ移行する。自前 Ktor サーバーの削除は Issue #57 で本 track の実機検証完了後に実行する。`open_project` の対象パス引数名は `path_to_open` とする。Issue #43 は本 track の前提から外す）。以下の実験記録はこの決定の根拠である。

### 実験 A: chaining mode（`projectPath` なし）

- **コマンド**: `tools.jetbrains.execute_tool` で `get_all_open_file_paths` を呼び出した。`projectPath` は指定していない。
- **結果**: 失敗。
- **エラー原文**:

  ```text
  Error: Unable to determine the target project for the current MCP tool call.
  You may specify the project path via projectPath parameter when calling a tool.
  Currently open projects: {"projects":[{"path":"Z:/projects/sns-cross-post-tool-worktree/136-fix-ogp-image-url-panic"},{"path":"Z:/projects/sns-cross-post-tool"},{"path":"Z:/projects/ide-control-mcp"},{"path":"Z:/projects/agent-skills"}]}
  ```

- **観測**: OpenCode からは `IJ_MCP_SERVER_PROJECT_PATH` ヘッダー／MCP session roots が届かず、chaining mode は機能しなかった。ヘッダーの直接観測は未実施である。

### 実験 B: 未オープンの `projectPath`（strict mode）

- **コマンド**: `get_all_open_file_paths` を `projectPath`=`Z:/projects/hq`（未オープン）で呼び出した。
- **結果**: 失敗。
- **エラー原文**:

  ```text
  `projectPath`=`Z:/projects/hq` doesn't correspond to any open project.
  Currently open projects: {"projects":[{"path":"Z:/projects/sns-cross-post-tool-worktree/136-fix-ogp-image-url-panic"},{"path":"Z:/projects/sns-cross-post-tool"},{"path":"Z:/projects/ide-control-mcp"},{"path":"Z:/projects/agent-skills"}]}
  ```

- **対照結果**: `projectPath`=`Z:/projects/ide-control-mcp`（オープン済み）では成功し、`openFiles` が返った。
- **観測**: strict mode はプロジェクト解決の段階で未オープンパスを即座に拒否し、ツール本体へ到達させない。自動オープンやフォールバックはしない。

### 観測範囲

- `IJ_MCP_SERVER_PROJECT_PATH` ヘッダーの直接観測は未実施である（クライアント側から届いていないことの推定はエラー応答に基づく）。
- 実験は読み取り専用ツール（`get_all_open_file_paths`）のみで実施した。書き込み系・プロジェクト操作系ツールでは検証していない。

### 設計上の含意（2026-12-31 HQ 決定により解決済み）

1. **JetBrains MCP のプロジェクト横断の扱い**
   - 事実: 実験 A・B とも、呼び出しは単一の既存オープンプロジェクトへの解決を要求し、解決できない場合はツール本体を実行しなかった。複数プロジェクトの列挙はエラー本文の `Currently open projects` として返るのみである。
   - 決定: この挙動を制限として受け入れる（方針 1）。既存オープンプロジェクトの発見経路は `noSuitableProjectError` のエラー列挙とする。
2. **Issue #43 の循環性**
   - 事実: `list_projects` 自体もフレームワークの `projectPath` 解決を通過する必要がある。全プロジェクトが閉じている状態では `list_projects` を含む公式ツールは呼び出せない。
   - 決定: Issue #43 を本 track の前提から外す。`list_projects` では循環を解消できないため、発見経路は `noSuitableProjectError` のエラー列挙とする。Issue #43 はクローズせず別 Issue のまま残す。
3. **`open_project` の制約**
   - 事実: strict mode・chaining mode ともプロジェクト解決に成功しない限りツール本体へ到達しないため、公式フレームワーク上では `open_project` は既に 1 つ以上のプロジェクトが開いている状態でしか機能し得ない。
   - 決定: この制限を受け入れ、`open_project` は公式 `McpToolset` へ移行する（対象パス引数名は `path_to_open`）。全プロジェクト閉状態で最初のプロジェクトを開く手段は本 track では提供しない。
4. **Issue #57 への影響**
   - 事実: Issue #57 は自前サーバーと設定画面の撤去、および `open_project` の扱いの明示的决定を課題とする。Issue #57 本文は 2026-12-29 の `open_file_in_editor` 実験（`doesn't correspond to any open project`）を「公式ツールだけでは閉じたプロジェクトを開く手段がない」根拠として挙げており、実験 B は同一の拒絶挙動を `get_all_open_file_paths` でも確認した。
   - 決定: `open_project` は公式ツールセットへ移行して存続させる。自前サーバー撤去は Issue #57 が本 track の実機検証完了後に実行する（次序: #56 実機検証完了 → #57 撤去）。

### 決定の根拠（2026-12-31、HQ）

- **方針 1 の根拠**: 実験 A・B および公式 README §17.5 の解決機構から、公式フレームワークのプロジェクト解決を回避・拡張する手段は下流プラグインから提供されない。制限の受容が実装可能な現実解である。あわせて `noSuitableProjectError` がエラー本文と `structuredContent` の両方で一覧を返すため、LLM は 1 回の失敗で発見経路を得られる。
- **`path_to_open` 採用の根拠**: 暗黙 `projectPath` と 1 文字差の `path` は LLM が両者を混同する恐れがある。`path_to_open` は用途を名詞句として表現し、説明文の意味分離と合わせて誤用を防ぐ。

## 9. 実機検証結果と Issue #57 への引き継ぎ (2026-12-31)

- **実施者**: ユーザー（HQ）。エージェントは実機 IDE の操作を実施していない。
- **ユーザー報告の原文**: 「手動検証問題なし。」
- **検証範囲**: Phase 2 の手動検証計画 8 項目すべて OK。公式サーバー経由の `tools/list`、4 ツールの同名重複なし、`open_project` の `projectPath` と `path_to_open` の使い分け、`noSuitableProjectError` のエラー本文と `structuredContent` 列挙からの再選択、`pin_tab` / `unpin_tab` の絶対・相対パスと実測ピン状態、`close_project` の保存を伴う終了と拒否時残存、自前サーバー保存済みポートによる併存、全プロジェクト閉時の到達不可制限の前提。
- **次序の確定**: 「#56 の実機検証完了 → #57 の撤去」。本報告をもって #56 の実機検証は完了し、Issue #57 の開始条件を満たす。Issue #57 はクローズせず、自前サーバーと設定 UI の削除は行わない。
- **削除対象の棚卸し（spec FR-5 と実ファイルの照合）**:
  - 本体: `domain/McpServerLifecycle.kt`、`domain/McpServerState.kt`、`domain/McpServerStateModel.kt`、`domain/McpServerPort.kt`、`domain/McpServerPortSelection.kt`、`domain/McpServerPortSelector.kt`、`domain/McpServerPortAvailability.kt`、`domain/McpServerEndpoint.kt`、`infra/McpServerLifecycleImpl.kt`、`infra/McpServerPortAvailabilityImpl.kt`
  - 起動: `startup/McpServerStartupActivity.kt`
  - 設定: `services/McpServerSettingsService.kt`、`settings/McpServerSettingsConfigurable.kt`、`settings/McpServerPortValidation.kt`。`ideControlMcpSettings.xml` はリソースファイルではなく `McpServerSettingsService` の `@Storage("ideControlMcpSettings.xml")` で宣言するランタイム設定ファイル名である。
  - 自前サーバー用ツールと併存適合層: `infra/CloseProjectTool.kt`、`infra/OpenProjectTool.kt`、`infra/PinTabTool.kt`、`infra/UnpinTabTool.kt`、`infra/TabPinToolSupport.kt`、`infra/LegacyProjectCloser.kt`、`infra/LegacyTabPinner.kt`、および対応するテスト群と `FakeIde*` / `CloseProjectToolset` 等は #57 で撤去対象となる。
  - 依存: `build.gradle.kts` の MCP Kotlin SDK、Ktor 3 種、kotlinx-serialization-json、kotlinx-io-core、kotlin-logging、slf4j-api、coroutines 除外設定、および `tech-stack.md` の当該節。
  - `plugin.xml` の `applicationService` / `postStartupActivity` / `applicationConfigurable` 登録。
