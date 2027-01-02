# Spec: JetBrains MCP ツールとして 4 機能を追加

Track: `56-jetbrains-mcp-toolset_20261230` / Issue: #56 / 種別: Feature

## Overview

本プラグインの 4 ツール（`open_project` / `close_project` / `pin_tab` / `unpin_tab`）を、JetBrains 公式 `mcp-server` プラグイン（ID `com.intellij.mcpServer`）が提供する `McpToolset` 拡張ポイント経由で公開する。JSON スキーマ生成、引数デコード、ディスパッチ、エラーラップ、キャンセル処理を公式フレームワークへ委譲する。プロジェクトの特定も公式の `projectPath` 解決（strict / chaining 両モード）に任せる。

移行は段階的に行う。本 track では公式経路で 4 ツールを利用可能にして実機検証までを完了する。自前の Ktor サーバー一式（サーバー本体、起動アクティビティ、設定サービス、ポート選択、設定 UI）の削除は Issue #57 が担い、本 track の実機検証完了後に実行する。次序は「#56 の実機検証完了 → #57 の撤去」とし、併存期間中は公式サーバーと自前サーバーの両経路が並存する。調査根拠は `evidence_report.md` を参照すること。

本 track はブートストラップ問題を抱える。LLM は接続先 IDE で開いているプロジェクトを事前に知らないため、公式フレームワークの strict mode が `projectPath` を先に解決する構造では、最初のプロジェクトを開く際に渡すべき `projectPath` を決定できない。HQ は 2026-12-31 に方針 1 を採択した。JetBrains MCP の「最低 1 つの既存オープンプロジェクトが必要」という制限を受け入れ、既存オープンプロジェクトの発見経路は公式 `noSuitableProjectError` がエラー本文と `structuredContent` へ列挙する一覧とする。Issue #43（`list_projects`）は本 track の前提から外す。`open_project` の説明文へ、`projectPath` が拒否された場合にエラー列挙から既存オープンプロジェクトを選んで再呼び出す旨の案内を含める。

## 用語

- **公式サーバー**: IDE がバンドルする `com.intellij.mcpServer` プラグインの MCP サーバー。設定は Settings | AI の IDE as MCP Server で管理する。
- **自前サーバー**: 本プラグインが MCP Kotlin SDK 0.16.0 と Ktor 3.6.1 で動かしている Streamable HTTP サーバー。Issue #57 が本 track の実機検証完了後に削除する（本 track では存置する）。
- **暗黙 `projectPath`**: 公式フレームワークがすべてのツールへ自動注入するパラメータ。ツール側で宣言してはならない。

## 前提課題と依存関係

- 自前 Ktor サーバー一式の削除と設定画面の撤去は **Issue #57**（https://github.com/naoyukik/ide-control-mcp/issues/57）が担う。本 track の実機検証完了後に実行する。次序は「#56 の実機検証完了 → #57 の撤去」とする（HQ 決定 2026-12-31）。
- Issue #43「feat: 接続先IDEで開いているプロジェクト一覧を返すMCPツールを追加」（https://github.com/naoyukik/ide-control-mcp/issues/43）は本 track の前提から外す（HQ 決定 2026-12-31）。既存オープンプロジェクトの発見経路は公式 `noSuitableProjectError` のエラー列挙とする。Issue #43 はクローズせず別 Issue のまま扱う。
- 公式フレームワークの制限として、全ツールは「既に 1 つ以上のプロジェクトが開いている状態」でしか呼び出せない（2026-12-30 の実機実験 A・B で確認、`evidence_report.md` 第 8 節）。本 track はこの制限を受け入れる（方針 1）。

## 機能要件

### FR-1 依存とツールセットの登録

- `build.gradle.kts` の `intellijPlatform` ブロックへ `bundledPlugin("com.intellij.mcpServer")` を追加する。
- `plugin.xml` へ `<depends>com.intellij.mcpServer</depends>` を追加する。
- `plugin.xml` の `<extensions defaultExtensionNs="com.intellij">` へ `<mcpServer.mcpToolset implementation="com.github.naoyukik.idecontrolmcp.infra.IdeControlMcpToolset"/>` を登録する。
- ツールセットクラスは `infra` パッケージに配置する。依存方向は `Infra -> Domain` の許可方向に従う。
- `McpToolset` のライフサイクルフックは次のとおりとする。
  - `isEnabled()`: 既定（true）のまま。自前サーバーのような独自 ON/OFF 設定は持たない。公開の制御は公式サーバーの設定に集約する。
  - `isExperimental()`: `false` を返す。説明文は自前実装で運用済みの本文を引き継ぐため、公式 README の「実 LLM セッションでの評価後に安定化する」条件を満たすと判断する。評価後に再検討する。
- UI 向け表示名と説明を `MyBundle.properties` 経由で英語で提供する。キーは公式の規約に従う。
  - `toolset.display.name.ideControlMcp` — ツールセット全体の表示名
  - `tool.description.<wire ツール名>` — ツールごとの UI 説明（`displayDescription(toolName)` が動的解決するため、キーの接尾辞は wire 名と完全一致させる）

### FR-2 ツールの wire 仕様

各ツールは `@McpTool` 付き `suspend fun` として宣言する。関数名を snake_case のまま wire 名とし、ファイル頭に `@file:Suppress("FunctionName", "unused")` を付ける。全パラメータへ `@McpDescription` を付与する。既定値はスキーマへ出力されないため、説明文に「(default: X)」の形式で明記する。

#### close_project

- 宣言するパラメータ: なし（暗黙 `projectPath` のみ）。
- 挙動: フレームワークが解決した `Project` を IntelliJ 標準の保存処理を伴って終了する。
- 成功応答: 閉じたプロジェクトのパスを含む本文。
- 失敗応答: プロジェクト解決の失敗は公式の `noSuitableProjectError` が返すため自前では扱わない。保存拒否などの IDE 側失敗は `mcpFail` で返す。

#### open_project

- 宣言するパラメータ: `path_to_open`（必須、string）。開く対象のプロジェクトルートディレクトリの絶対パス。引数名は暗黙 `projectPath` と混同しない snake_case の名詞句とする（HQ 決定 2026-12-31）。
- 説明文（`@McpDescription`）で次を明示する:
  - 常に新規ウィンドウで開くこと、既に開いているプロジェクトを閉じないこと、指定パスが既に開いていれば新規ウィンドウを開かず成功応答を返すこと、信頼判定は IDE 標準の Trust project ダイアログに委ねて応答はユーザーの回答を待つこと。
  - `projectPath` は呼び出し対象の既存オープンプロジェクト、`path_to_open` は開きたいプロジェクトの絶対パスであること（明確な区別）。
  - `projectPath` だけではプロジェクトを開けないため、開きたいプロジェクトの絶対パスを必ず `path_to_open` パラメータへ渡すこと。
  - `projectPath` が拒否された場合（公式 `noSuitableProjectError`）は、エラー本文と `structuredContent` に列挙される既存オープンプロジェクトのいずれかを `projectPath` に指定して再呼び出すこと。
  - 全プロジェクトが閉じている状態ではどのツールも呼び出せないため、本ツールは既に 1 つ以上のプロジェクトが開いている状態で使うこと（方針 1 で受け入れた制限）。
- フレームワーク側の制約として、strict mode はツール本体より先に `projectPath` を既存オープンプロジェクトへ解決する。このため `projectPath` には現在開いているプロジェクトのいずれかを指定する必要があり、全プロジェクトが閉じている状態では `path_to_open` を渡してもツール本体へ到達しない（2026-12-29 の `open_file_in_editor` 実験、および 2026-12-30 の実機実験 B で `doesn't correspond to any open project` を実測済み。`evidence_report.md` 第 8 節）。この制約も説明文へ明記する。
- 挙動は現行 `open_project` と同じ `IdeProjectOpener` の契約に従う（`ProjectOpenOutcome` の全分岐を維持）。
- 長時間化し得る処理のため、公式規約に沿った `timeout` パラメータ（ミリ秒、既定 60000）を設け、タイムアウト時は応答本文にその旨を含める。

#### pin_tab / unpin_tab

- 宣言するパラメータ: `file_path`（必須、string）。絶対パスまたはプロジェクトルート相対パス。既存 `filePath` から snake_case へ改める。
- 挙動: フレームワークが解決した `Project` の開いているすべてのタブグループを対象に、ピン留め / ピン留め解除を行う。応答には解決後の対象パスと操作後のピン状態を含める。この契約は現行 `TabPinOutcome` の全分岐（Pinned / FileNotFound / TabNotOpen）を維持する。
- プロジェクト未一致は公式のプロジェクト解決へ一本化するため、自前の `ProjectNotFound` 分岐は不要になる。
- パラメータ名は新規ツールの規約（snake_case 推奨）に従い `file_path` とする。

#### 共通

- 期待される失敗はすべて `mcpFail` で送出する。エラー文言は現行の「発生した事実と利用者が取れる次の行動」形式を引き継ぐ。
- `CancellationException` は捕捉しない。広域 catch を使う場合のみ再送する。
- `@McpToolHints` は現行 `ToolAnnotations` の意図を移植する。4 ツールとも状態を変更するため `readOnlyHint = FALSE` とし、`pin_tab` / `unpin_tab` は可逆操作として `destructiveHint = FALSE` を併記する。
- PSI / VFS / プロジェクトモデルの読み取りは `readAction` を、ドキュメントの変更は `writeCommandAction` を使う。既存 `IntelliJ*Impl` のスレッド処理を維持し、toolset は suspend 関数から呼び出す。

### FR-3 Domain 境界の調整

- プロジェクトの特定をパス比較（`ProjectPathMatcher`）からフレームワーク解決済み `Project` の注入へ移行する。これに伴い `IdeProjectCloser` / `IdeTabPinner` の契約は、対象プロジェクトを引数で受け取らない形へ調整する（プロジェクトスコープサービス化または実装クラスへのコンストラクタ注入）。`ProjectPath` / `TabFilePath` などの値オブジェクトと Outcome 型は再利用する。
- Domain から `com.intellij.*` の import を行わない規約は維持する。
- `open_project` が使う `IdeProjectOpener` は開く対象をパスで受け取るため契約変更不要。`ProjectPathMatcher` は `IntelliJProjectOpener` の既開判定（`AlreadyOpened`）が使用するため残置する。

### FR-4 テスト

- 公式テスト基盤（`intellij.mcpserver.testFramework` モジュール、JUnit 5 ベース）を用い、`testMcpTool` により 4 ツールの成功系・失敗系を検証する。
- 下流プラグインのテストから公式テスト基盤が参照できない場合は、`withRegisteredTestTools` 相当の自前ハーネスを用意し、同等の検証を行う。採用した方式を plan の作業記録に残す。
- 既存の Domain テストと `*ToolTest`、自前サーバー関連テストは本 track を通じて存置する（削除は Issue #57 が行う）。JUnit 4 テストと JUnit 5 テストが並存する期間は、Gradle が両エンジンを実行できることを確認する。

### FR-5 自前サーバーとの併存と Issue #57 への引き継ぎ

- 本 track では自前サーバー（`McpServerLifecycleImpl`、`McpServerStartupActivity`、`McpServerSettingsService`、`McpServerPort*` 群、`McpServerEndpoint`、`settings` パッケージの設定 UI、`ideControlMcpSettings.xml`）とその依存（MCP Kotlin SDK、Ktor 3 種、kotlinx-serialization-json、kotlinx-io-core、kotlin-logging、slf4j-api、coroutines 除外設定）を変更せず存置する。
- 併存期間中、4 ツールは公式サーバーと自前サーバーの両経路で公開される。公式内蔵ツールとの同名重複は Phase 2 で実機確認する。自前ポート（65501-65535）へ接続する既存クライアントへの影響はない。
- 自前サーバー一式の削除は Issue #57 が本 track の実機検証完了後に実行する。削除対象の棚卸しは次のとおりで、Issue #57 へ引き継ぐ。
  - 本体: `McpServerLifecycleImpl`、Domain の `McpServerLifecycle` / `McpServerState` / `McpServerStateModel` / `McpServerPort` / `McpServerPortSelection` / `McpServerPortSelector` / `McpServerPortAvailability` / `McpServerEndpoint`、Infra の `McpServerPortAvailabilityImpl`
  - 起動: `startup` パッケージの `McpServerStartupActivity`
  - 設定: `McpServerSettingsService`、`settings` パッケージの `McpServerSettingsConfigurable` / `McpServerPortValidation`、`ideControlMcpSettings.xml`
  - 依存: `build.gradle.kts` の MCP Kotlin SDK、Ktor 3 種、kotlinx-serialization-json、kotlinx-io-core、kotlin-logging、slf4j-api、および coroutines 除外設定
  - `plugin.xml` の対応する `applicationService` / `postStartupActivity` / `applicationConfigurable` 登録
  - 自前サーバー用ツールと併存適合層: `infra/CloseProjectTool.kt`、`infra/OpenProjectTool.kt`、`infra/PinTabTool.kt`、`infra/UnpinTabTool.kt`、`infra/TabPinToolSupport.kt`、`infra/LegacyProjectCloser.kt`、`infra/LegacyTabPinner.kt`、および対応するテスト群と `FakeIde*` / `CloseProjectToolset` 等は #57 で撤去対象となる。
- `tech-stack.md` から SDK / Ktor 系の行を削除する作業も Issue #57 側で行う。本 track では公式 `mcp-server` プラグインへのバンドル依存追加だけを記録する。

## 非機能要件

- **レイヤー規約**: `architecture_rules.md` の 4 層と依存方向を遵守する。ツールセットの `infra` 配置は既存パッケージ表の範囲内で、表の改訂は不要。
- **セキュリティ**: 認証なしの自前ポートを廃止し、認証・同意ゲートを持つ公式サーバーへ集約する。これによりローカル任意プロセスからの無認証ツール呼び出し面を取り除く。
- **UI 文言**: 英語で `MyBundle.properties` に集約する（`product-guidelines.md` 準拠）。
- **書式**: `CI=true ./gradlew ktfmtCheck` を各コミット前に実行する。

## 受け入れ基準

1. 公式 MCP サーバー経由で 4 ツールが tools 一覧に現れ、MCP クライアントから呼び出せる。手動確認手順を Phase の checkpoint に記録する。
2. 4 ツールの成功系・失敗系が公式テスト基盤（または代替ハーネス）によるテストで `CI=true ./gradlew check` を通る。自前サーバー関連の既存テストも併せて通る。
3. `open_project` の説明文が `projectPath`（呼び出し対象の既存オープンプロジェクト）と `path_to_open`（開きたいプロジェクトの絶対パス）の意味分離を明記している。既存オープンプロジェクトを `projectPath` に、開きたい絶対パスを `path_to_open` に渡すケースがテストで検証されている。
4. `projectPath` が拒否された場合（`noSuitableProjectError`）、エラー本文と `structuredContent` に列挙される既存オープンプロジェクトから選択して再呼び出す手順が検証されている。あわせて `open_project` の説明文がこの再呼び出し案内を含む。
5. 実機検証が完了し、自前サーバーの削除が Issue #57 で実施される次序（#56 実機検証完了 → #57 撤去）がドキュメントへ明記されている。自前サーバーは本 track では存置する。
6. `README.md` / `README.ja.md` / `plugin.xml` の説明文 / `conductor/product.md` / `conductor/tech-stack.md` / `conductor/code_styleguides/architecture_rules.md` が公式接続方式の追加と併存期間の説明へ更新されている。
7. 依存方向の違反がないことを確認する（`architecture-validator` の実施）。

## スコープ外

- 4 ツール以外の新規 MCP ツールの追加（Issue #43 の `list_projects` を含む。本 track の前提から外した）。
- Issue #43 の実装・クローズ・完了判定（別 Issue のまま扱い、発見経路は公式 `noSuitableProjectError` のエラー列挙とする）。
- 自前 Ktor サーバー一式の削除と設定画面の撤去、SDK / Ktor 依存の削除（Issue #57 が本 track の実機検証完了後に実施する）。
- macOS (APFS) でのパス一致の実機検証（`product.md` の既知の未検証事項。動作仕様は現行から変更しないため影響なしと判断）。
- JetBrains Marketplace への公開手続き（Track #50）。
- 公式 `mcp-server` プラグイン自体の改変やコントリビュート。
- 自前ポート（65501-65535）からの移行案内のうち、README 記載以外の自動移行機能。

## 意思決定の記録

- **自前サーバーの去決（方針 1、HQ 決定 2026-12-31）**: JetBrains MCP の「最低 1 つの既存オープンプロジェクトが必要」という制限を受け入れ、`open_project` を含む 4 ツールを公式 `McpToolset` へ移行する。自前 Ktor サーバーの削除は Issue #57 で本 track の実機検証完了後に実行する。当初の Option C（本 track 内で削除まで実施）から、削除を #57 へ分離する構成へ変更した。比較は `evidence_report.md` の Architecture Options を参照。
- **`open_project` の引数名 `path_to_open`（HQ 決定 2026-12-31）**: 暗黙 `projectPath` と混同しない snake_case の名詞句。`path`（2026-12-30 案）から変更した。説明文では「`projectPath` は呼び出し対象の既存オープンプロジェクト、`path_to_open` は開きたいプロジェクトの絶対パス」と明確に区別する。
- **既存オープンプロジェクトの発見経路（HQ 決定 2026-12-31）**: Issue #43（`list_projects`）を本 track の前提から外す。発見経路は公式 `noSuitableProjectError` がエラー本文と `structuredContent` へ列挙する既存オープンプロジェクト一覧とし、`open_project` の説明文へ拒否時に再呼び出す旨の案内を含める。Issue #43 はクローズせず別 Issue のまま扱う。
- **`isExperimental() = false`**: 説明文は自前実装で運用済みの本文を引き継ぐため、公式 README の安定化条件を満たすと判断する。評価後に再検討する。
