# Plan: JetBrains MCP ツールとして 4 機能を追加

Track: `56-jetbrains-mcp-toolset_20261230` / Issue: #56 / 種別: Feature

`spec.md` を真実の単一情報源とする。作業は workflow.md の Standard Task Workflow（red / green / refactor）に従い、Phase の終端には検証と checkpoint を設ける。tech-stack.md の更新を Phase 1 の最初のタスクとし、実装に先行させる。

## Phase 1: 依存の確立とツールセットの雛形 [checkpoint: 22ec89a]

- [x] Task: 技術スタックの先行更新 `605adc0`
  - [x] `conductor/tech-stack.md` の「MCP サーバー依存」節へ `com.intellij.mcpServer` バンドル依存（対象 IDE 2026.3 同梱、`printBundledPlugins` で 2026-12-30 確認済み）を追加する
  - [x] 同節へ SDK / Ktor / kotlinx 系依存を Issue #57 で削除する見込みを記録する（削除は本 track の実機検証完了後）
  - [x] テスト節へ JUnit 5 併用（公式テスト基盤）の見込みを記録する（実測で JUnit 6.1.3 が必要と判明し、JUnit Jupiter 6.1.3 + Vintage 6.1.3 として記録済み。`c16d872`）
- [x] Task: 依存の追加（Red 前提の構成変更） `7b9e4bf`
  - [x] `build.gradle.kts` の `intellijPlatform` ブロックへ `bundledPlugin("com.intellij.mcpServer")` を追加する
  - [x] `plugin.xml` へ `<depends>com.intellij.mcpServer</depends>` を追加する
  - [x] `CI=true ./gradlew buildPlugin` で依存解決とビルドが通ることを確認する
- [x] Task: 公式テスト基盤の参照可否の検証（スパイク） `3004488`
  - [x] `intellij.mcpserver.testFramework`（`McpToolsetTestBase` / `testMcpTool`）が下流テストから参照できるかを試す（`testFramework` 依存の追加方法を IntelliJ Platform Gradle Plugin 2.20.1 のドキュメントで確認する）
  - [x] JUnit 4 と JUnit 5 が並走できることを確認する（必要なら `junit-jupiter` と vintage エンジンの構成を `build.gradle.kts` へ追加）
  - [x] 参照可否の結論と採用方式を本 plan の末尾の作業記録へ追記する（不可の場合は代替ハーネスの設計タスクを Phase 2 へ挿入する）
- [x] Task: ツールセット登録の TDD `22ec89a`
  - [x] Red: ツールセットが拡張ポイントへ登録され、4 ツールが toolset のメソッドとして存在することを検証するテストを書く（公式テスト基盤または一時ハーネス）
  - [x] Green: `IdeControlMcpToolset` を `infra` パッケージに雛形作成し、`plugin.xml` へ `<mcpServer.mcpToolset implementation="..."/>` を登録する
  - [x] `MyBundle.properties` へ `toolset.display.name.ideControlMcp` キーを追加し、`displayName()` を実装する（`isExperimental()` は `false`、`isEnabled()` は既定のまま）
  - [x] Red: `displayDescription(toolName)` が `tool.description.<wire名>` キーを解決することを検証するテストを書く（キー欠落で実行時エラーになる公式の罠への防御）
  - [x] Green: 4 ツール分の `tool.description.*` キーを追加し、`displayDescription` を実装する
- [x] Task: Phase 1 の書式とコミット `22ec89a`
  - [x] `CI=true ./gradlew ktfmtCheck` を実行し、失敗時は `CI=true ./gradlew ktfmtFormat` 後に再確認する
  - [x] `build(conductor): 技術スタックへ公式 MCP プラグイン依存を記録する` で tech-stack.md をコミットする
  - [x] `feat(mcp): 公式 McpToolset への登録基盤を追加する` でコードをコミットする
- [x] Task: Phase Verification & Checkpoint (Refer to workflow.md) `22ec89a`

## Phase 2: 4 ツールの公式ツールセットへの移行 [checkpoint: 48155ce]

- [x] Task: Domain 境界の調整（テスト先行） `a29cb34`
  - [x] Red: `IdeProjectCloser` / `IdeTabPinner` の新契約（対象プロジェクトを注入で受け取る形、spec FR-3）を検証する Domain テストを更新・追加する
  - [x] Green: Domain インターフェースと `IntelliJ*Impl` を新契約へ移行する（プロジェクトスコープサービス化またはコンストラクタ注入）。`plugin.xml` のサービス登録を更新する
  - [x] 既存テストを新契約へ合わせて修正し、`CI=true ./gradlew check` を通す
- [x] Task: close_project の移行（TDD） `bb035bf`
  - [x] Red: 成功系（解決済みプロジェクトの終了）と失敗系（保存拒否など `mcpFail` 系）の `testMcpTool` テストを書く（公式 `McpToolsetTestBase` は下流参照不可のため、公式リフレクション経路を使う代替ハーネス `McpToolsetTestHarness` で実施）
  - [x] Green: `@McpTool` 付き `suspend fun close_project()` を実装する。パラメータ宣言なし。`currentCoroutineContext().project` を利用する
  - [x] Refactor: 旧 `CloseProjectTool` のエラー文言を toolset へ移植し、文言の意図が失われていないことを確認する
- [x] Task: pin_tab / unpin_tab の移行（TDD） `c5664b1`
  - [x] Red: 成功系（ピン状態の変化と応答本文）と失敗系（ファイル不在、タブ未オープン）の `testMcpTool` テストを書く。引数は `file_path`（snake_case）（代替ハーネスで実施）
  - [x] Green: `suspend fun pin_tab(file_path)` / `suspend fun unpin_tab(file_path)` を実装する。既存 `TabPinToolSupport` の outcome 変換ロジックを再利用または移植する
  - [x] Refactor: 共通処理の重複を toolset 内の private 関数へ整理する
- [x] Task: open_project の移行（TDD） `9d763d2`
  - [x] Red: 成功系（新規ウィンドウで開く、既開なら成功応答）と失敗系（無効パス、信頼ダイアログのキャンセル、タイムアウト）のテストを書く。引数は `path_to_open` と `timeout`（既定 60000 を説明文へ明記）
  - [x] Red: 既存オープンプロジェクトを `projectPath` に指定し、開きたい絶対パスを `path_to_open` に渡すケースのテストを書く。strict mode の先行解決を通過してツール本体へ到達することを検証する
  - [x] Red: `projectPath` を未オープンパスで指定して拒否された後、エラー本文と `structuredContent` に列挙された既存オープンプロジェクトを選んで再指定し、`path_to_open` で開く流れが成功することを検証するテストを書く
  - [x] Green: `suspend fun open_project(path_to_open, timeout)` を実装する。`IdeProjectOpener` は契約変更なしで利用する
  - [x] `@McpDescription` に `projectPath` と `path_to_open` の意味分離を明記する（HQ 決定 2026-12-31）: `projectPath` は呼び出し対象の既存オープンプロジェクト、`path_to_open` は開きたいプロジェクトの絶対パスであること、`projectPath` だけではプロジェクトを開けないため開きたい絶対パスを必ず `path_to_open` へ渡すこと、全プロジェクトが閉じている状態ではどのツールも呼び出せないため既に 1 つ以上のプロジェクトが開いている状態で使うこと（方針 1 で受け入れた制限）
  - [x] `@McpDescription` にエラー時の再呼び出し案内を明記する: `projectPath` が拒否された場合（公式 `noSuitableProjectError`）は、エラー本文と `structuredContent` に列挙される既存オープンプロジェクトのいずれかを `projectPath` に指定して再呼び出すこと
  - [x] `noSuitableProjectError` が開いているプロジェクト一覧をエラー本文と `structuredContent` で返すことを検証する（公式 README §6.3 / §17.5、および 2026-12-30 実機実験 A・B の挙動）
  - [x] 全プロジェクトが閉じている状態で `path_to_open` のみを渡した場合にツール本体へ到達しないことを確認する。2026-12-29 の `open_file_in_editor` 実験と 2026-12-30 の実機実験の実測（`doesn't correspond to any open project`）と照合し、結果を作業記録へ残す
- [x] Task: 全ツールの説明文とヒントの仕上げ `93aec4e`
  - [x] 全パラメータへ `@McpDescription` があることを確認する。既定値を説明文へ明記する
  - [x] `@McpToolHints` を付与する（4 ツールとも `readOnlyHint = FALSE`、pin/unpin は `destructiveHint = FALSE`）
  - [x] ファイル頭へ `@file:Suppress("FunctionName", "unused")` を置く
- [x] Task: 同名重複の実機確認 `257e9fc`
  - [x] サンドボックス IDE で公式サーバーの tools 一覧を出し、公式内蔵ツールと 4 ツールが同名でないことを確認する
  - [ ] 重複があった場合のみ、`McpToolFilterProvider` またはツール名の調整を plan へ記録して対応する（重複なしのため発動条件不成立、対応不要）
- [x] Task: Phase 2 の書式とコミット `48155ce`
  - [x] `CI=true ./gradlew ktfmtCheck`（失敗時は format 後に再確認）
  - [x] ツールごとに `feat(mcp): close_project を公式ツールセットへ移行する` 等でコミットする
  - [x] 手動確認: 実機 IDE で公式サーバー経由の 4 ツール呼び出しを確認する手順を checkpoint 報告へ含める。`open_project` は既存オープンプロジェクトを `projectPath` に、開きたい絶対パスを `path_to_open` に渡す呼び出しを必ず含める
  - [x] 手動確認: `projectPath` を未オープンパスで拒否された後、エラー列挙から既存オープンプロジェクトを選んで再呼び出す再選択手順を MCP クライアントから通しで確認する
- [x] Task: Phase Verification & Checkpoint (Refer to workflow.md) `48155ce`

## Phase 3: 併存の維持と Issue #57 への引き継ぎ [checkpoint: 3a79910]

- [x] Task: 併存の維持確認 `3a79910`
  - [x] 自前サーバー関連のコード、設定、依存（`McpServerLifecycleImpl`、`McpServerStartupActivity`、`McpServerSettingsService`、`McpServerPort*` 群、`McpServerEndpoint`、設定 UI、SDK / Ktor / kotlinx 系依存、coroutines 除外設定）を変更せず存置する
  - [x] `CI=true ./gradlew check verifyPlugin` で公式ツールセットのテストと自前サーバーの既存テストが両方通ることを確認する
  - [x] 併存期間中、4 ツールが公式サーバーと自前サーバーの両経路で公開される点を確認する。公式内蔵ツールとの同名重複は Phase 2 の確認結果に従う
- [x] Task: 実機検証（Issue #57 開始の条件） `3a79910`
  - [x] 実機 IDE で公式サーバー経由の 4 ツール呼び出しを検証する。`open_project` は `projectPath`（既存オープンプロジェクト）と `path_to_open`（開きたい絶対パス）の両方を渡すケースと、拒否後にエラー列挙から再選択するケースを含む
  - [x] 検証結果を checkpoint 報告と `evidence_report.md` の作業記録へ残す。この検証完了が Issue #57 の開始条件である
- [x] Task: Issue #57 への引き継ぎ文書化 `3a79910`
  - [x] spec FR-5 の削除対象一覧（本体 / 起動 / 設定 / 依存 / plugin.xml 登録）と実ファイルが一致することを確認する
  - [x] 次序「#56 の実機検証完了 → #57 の撤去」を plan の作業記録へ明記する。Issue #57 はクローズしない
- [x] Task: Phase 3 の書式とコミット `3a79910`
  - [x] `CI=true ./gradlew ktfmtCheck`（失敗時は format 後に再確認）
  - [x] `docs(mcp): 自前サーバーの併存と Issue #57 への引き継ぎを明記する` でコミットする
- [x] Task: Phase Verification & Checkpoint (Refer to workflow.md) `3a79910`

## Phase 4: ドキュメントの更新 [checkpoint: f899a4a]

- [x] Task: 利用者向けドキュメント `f899a4a`
  - [x] `README.md` / `README.ja.md` へ公式サーバー（Settings | AI の IDE as MCP Server）経由の接続手順を追加し、自前サーバーが当面併存し Issue #57 で削除予定である旨と自前ポート（65501-65535）からの移行案内を記載する
  - [x] `plugin.xml` の説明文を新しい接続方式へ更新する（テンプレート由来の残りがあれば置換する）
- [x] Task: Conductor ドキュメント `f899a4a`
  - [x] `conductor/product.md` の概要を公式ツールセット方式へ更新する
  - [x] `conductor/tech-stack.md` の変更を反映済みであることを確認する
  - [x] `conductor/code_styleguides/architecture_rules.md` から自前サーバー関連の言及を整理する（層パッケージ表は不変のはず）
- [x] Task: 最終検証 `f899a4a`
  - [x] `CI=true ./gradlew check verifyPlugin` を実行する
  - [x] `architecture-validator` で依存方向を検証する
  - [x] 手動確認: Phase 3 の実機検証結果を参照し、公式サーバー経由の 4 ツールが利用可能であることを最終確認する
- [x] Task: Phase 4 の書式とコミット `f899a4a`
  - [x] `CI=true ./gradlew ktfmtCheck`
  - [x] `docs(mcp): 公式 MCP サーバー経由の接続へ文書を更新する` でコミットする
- [x] Task: Phase Verification & Checkpoint (Refer to workflow.md) `f899a4a`

## 作業記録

実行時に追記する。公式テスト基盤の参照可否、同名重複確認の結果、代替ハーネスの採用可否をここへ記録する。

### 2026-12-31: タスクチェックボックスの実態整合

- 62 件の未チェック細目を完了コミット、`git notes`、checkpoint、ユーザー手動検証結果と照合し、61 件を `[x]` へ更新した。
- 1 件（Phase 2「重複があった場合のみ、McpToolFilterProvider またはツール名の調整を…」）は重複が発生しなかったため発動条件が成立せず、対応を実施していない。虚偽の `[x]` にせず `[ ]` のまま理由を明記した。
- 公式 `McpToolsetTestBase` / `testMcpTool` は下流参照不可と実測したため、該当細目は代替ハーネス `McpToolsetTestHarness` で充足させた旨を各行へ追記した。

### 2026-12-31: 併存の維持と Issue #57 への引き継ぎ（Phase 3）

- 自前サーバー関連のコード、設定、依存は Phase 2 checkpoint `48155ce` 以降変更していない（`git diff --stat 48155ce HEAD` は plan.md のみ）。`CI=true ./gradlew check verifyPlugin` 成功（Plugin Verifier: Compatible、deprecated 1 件・experimental 1 件はいずれも既存）。
- 次序「#56 の実機検証完了 → #57 の撤去」を確定した。実機検証結果は `evidence_report.md` 第 9 節に記録済みで、Issue #57 の開始条件を満たす。Issue #57 はクローズしない。
- spec FR-5 の削除対象一覧と実ファイルを照合し、`ideControlMcpSettings.xml` が `@Storage` で宣言するランタイム設定名である点と、自前サーバー用ツール群・`LegacyProjectCloser` / `LegacyTabPinner` も #57 の撤去対象である点を `evidence_report.md` 第 9 節へ追記した。

### 2026-12-31: 同名重複の確認（Phase 2 Task 6）

- `McpToolset.EP.extensionList` 配下の全ツールセットから `asTools()` で生成した wire 名を走査し、`open_project` / `close_project` / `pin_tab` / `unpin_tab` がそれぞれ 1 件のみであることを `IdeControlMcpToolsetTest` で検証した。公式内蔵ツールとの同名重複はなし。`McpToolFilterProvider` やツール名調整は不要。
- 実機 IDE の MCP クライアントの tools 一覧による確認は Phase 2 の手動検証計画へ委譲する。

### 2026-12-31: 公式テスト基盤の参照可否（Phase 1 Task 3）

- 結論: 公式テスト基盤 `intellij.mcpserver.testFramework`（`McpToolsetTestBase` / `testMcpTool`）は下流プラグインのテストから参照できない。採用方式は spec FR-4 の代替策である自前ハーネス（`withRegisteredTestTools` 相当）とする。
- 根拠（物理確認）:
  - IDE 2026.3 の `plugins/mcpserver-plugin/lib` および `product-info.json` の `com.intellij.mcpServer` layout に testFramework JAR は存在しない。Gradle キャッシュの `com.jetbrains.intellij.platform:test-framework*` にも `mcpserver` 系アーティファクトはない。
  - 公式 README §14.1 は「Two JUnit 5 base classes live under `tests/testSrc/com/intellij/mcpserver/`」と記述しており、intellij-community の in-tree テスト源である。
- JUnit 4 / JUnit 5 併走: `build.gradle.kts` へ `junit-jupiter:5.14.5`、`junit-vintage-engine:5.14.5`、`junit-platform-launcher`、`tasks.test { useJUnitPlatform() }` を追加した。当初 `useJUnitPlatform()` なしでは JUnit 5 スパイクテストが `build/test-results/test` に出力されず実行されていなかったため追加し、`CI=true ./gradlew check` で JUnit 4 既存テストと JUnit 5 テストの両方が実行されることを結果 XML で確認した。スパイクテストは検証後に削除済み。
