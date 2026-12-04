# Evidence Report: 起動中の IntelliJ プロジェクトの終了（実装前調査）

トラック `project-close_20261204`（Issue #16）に対する `autonomous-researcher` Step 1-4 の実施記録である。本レポートは `conductor/tracks/project-close_20261204/spec.md` と `plan.md` の裏付けとして作成した。

## 1. Discovery Summary (Step 1)

- **Problem Statement**: エージェントから IDE 操作を自動化するには、起動中の IntelliJ プロジェクトを MCP 経由で終了する操作が必要である。MCP サーバーに `close_project` ツールを公開し、`projectPath` 引数で対象プロジェクトを指定して安全に終了できるようにする。
- **Scope**: `close_project` ツール 1 件（引数 `projectPath` 必須）。起動中プロジェクトの特定（パス一致）。`ProjectManager.closeAndDispose(project)` による終了。終了結果と失敗時のエラーの呼び出し元への返却。
- **Non-Goals**: プロジェクトを開く（open）ツール、IDE 全体の終了（exit）ツール、未保存変更の破棄オプション、複数プロジェクトの一括終了、ツール実行の確認ダイアログ設定、README / `plugin.xml` 説明文の更新。
- **Constraints**:
  - 4 層 `UI -> App -> Domain <- Infra` を遵守し、`Domain` は IntelliJ Platform に依存しない（`conductor/code_styleguides/architecture_rules.md:11,27`）。
  - `closeAndDispose` は EDT 上の write intent read action が前提（後述の一次情報参照）。
  - 既存の MCP ライフサイクル（`McpServerStateModel`、ON/OFF 切り替え、`dispose` 停止）を壊さない。
  - coroutines は IDE バンドル版を使用する方針（`conductor/tech-stack.md:45`）。
  - コードは ktfmt `kotlinlang-style` に従う。
- **Success Criteria**: `conductor/tracks/project-close_20261204/spec.md` の受け入れ基準に集約済み（ツール一覧への表示、有効パスでの終了、未保存変更の保存、 NotFound エラーに開いているプロジェクト一覧、拒否時の失敗応答とプロジェクト残存、`check` + `verifyPlugin` 成功）。

## 2. Codebase Findings (Step 2)

調査手段の記録: JetBrains MCP / IDE Index MCP を第一歩として活用を試みたが、当該 worktree（`Z:\projects\ide-control-mcp-worktree\16-close-intellij-project`）は IntelliJ で開かれておらず（IDE 側の `ide_project_status` はメインリポジトリ `Z:/projects/ide-control-mcp` のみを検出）、worktree を IDE で開く操作は禁止事項「他ワーカーへの操作」に抵触しかねないため、シンボル調査は worktree の実ファイル実読（read / grep / glob）で実施した。Context7 は SDK 調査で使用した（後述）。

- **[Similar Implementations]**（実装経路: 入口から終端まで）:
  - `src/main/kotlin/com/github/naoyukik/idecontrolmcp/startup/McpServerStartupActivity.kt:12-16`: IDE 起動時の入口。`service<McpServerSettingsService>().enabled` を確認し `service<McpServerService>().requestStart()` へ依頼する。
  - `src/main/kotlin/com/github/naoyukik/idecontrolmcp/services/McpServerService.kt:49-95`: `requestStart()` は状態モデルの冪等ガードを通した後、`coroutineScope.launch` 内で `lifecycle.start(port)` を呼ぶ。EDT をブロックしない既存パターン。
  - `src/main/kotlin/com/github/naoyukik/idecontrolmcp/infra/McpServerLifecycleImpl.kt:32-36`: SDK の `Server(Implementation, ServerOptions(capabilities = ServerCapabilities()))` を生成しており、**capabilities は空**（ツール未登録）。ツール登録の挿入点はここ。
  - `src/main/kotlin/com/github/naoyukik/idecontrolmcp/infra/McpServerLifecycleImpl.kt:38-51`: Ktor CIO + `mcpStreamableHttp(path = McpServerEndpoint.PATH)` でマウント。起動失敗時は `server.close()` して例外を再送。
- **[Architecture and Dependency Notes]**:
  - `src/main/resources/META-INF/plugin.xml:23-30`: Domain インターフェースを `serviceInterface`、Infra 実装を `serviceImplementation`、テスト用実装を `testServiceImplementation` として登録する `applicationService` パターンが確立している（`McpServerLifecycle` / `McpServerPortAvailability` の 2 件）。
  - `src/main/kotlin/com/github/naoyukik/idecontrolmcp/domain/` 配下: `com.intellij` の import が 0 件であることを grep で検証した。`architecture_rules.md:27-28` の禁止事項に適合。
  - `src/main/kotlin/com/github/naoyukik/idecontrolmcp/domain/McpServerStateModel.kt:8-62`: 状態遷移と冪等ガードを `Domain` に集約する設計思想。新規の終了要求モデルもこの思想に倣う。
- **[Reusable Components]**:
  - `src/main/kotlin/com/github/naoyukik/idecontrolmcp/domain/McpServerPort.kt:10-26`: `@JvmInline value class` + `init` の `require` + `companion` の定数という値オブジェクトの型。`ProjectPath` のテンプレートとして再利用する。
  - `src/main/kotlin/com/github/naoyukik/idecontrolmcp/domain/McpServerEndpoint.kt:8-18`: Domain に共通定数と合成関数を置く型。
  - `src/test/kotlin/com/github/naoyukik/idecontrolmcp/infra/NoOpMcpServerLifecycle.kt:10-18`: `testServiceImplementation` 用テストダブルの型。`FakeIdeProjectCloser` はこの形式に従う。
  - `src/test/kotlin/com/github/naoyukik/idecontrolmcp/services/McpServerServiceTest.kt:33-34,491-498`: `ApplicationManager.getApplication().replaceService(...)` によるテスト実行中の差し替えパターン（`com.intellij.testFramework.replaceService`）。`IdeProjectCloser` の Fake 差し替えに再利用可能。
  - `src/test/kotlin/com/github/naoyukik/idecontrolmcp/infra/McpServerLifecycleImplTest.kt:23-47`: マウント済みエンドポイントへ実 HTTP で `initialize` リクエストを投げて検証する型。ツール登録検証（`tools/list`）に同じ方式を適用できる見込み。
- **[Estimated Impact Area]**:
  - 新規: `domain/ProjectPath.kt`、`domain/ProjectCloseOutcome.kt`、`domain/IdeProjectCloser.kt`、`infra/IntelliJProjectCloser.kt`、`infra/CloseProjectTool.kt`。
  - 変更: `infra/McpServerLifecycleImpl.kt`（capabilities 宣言と `addTool` 配線）、`plugin.xml`（`IdeProjectCloser` の `applicationService` 登録）。
  - 影響なし: `services/`、`startup/`、`settings/`、`MyBundle.properties`（エージェント向けツール説明文はコード内英語とし、UI 文言キーを追加しない）。

## 3. Clarifying Questions (Step 3)

ユーザーは「プランなどは推奨案で良い」と明示しており、以下は判断を委任されたものとして仮採用値を記録する。

- **[Open Questions]**:
  1. **Q1 EDT ディスパッチ手段**: `closeAndDispose` を MCP ハンドラー（バックグラウンドスレッド）から呼ぶ際の正しいディスパッチ方法は何か。
  2. **Q2 終了拒否のテスト再現**: `closeAndDispose` が `false` を返す経路（`canClose` の veto）を headless テストでどうシミュレートするか。
  3. **Q3 ツール登録の検証手段**: private な `sdkServer` フィールドを公開せずに `close_project` が登録されたことをどう検証するか。
  4. **Q4 パス正規化の規則**: Windows の大文字小文字・末尾スラッシュ・区切り文字の差をどう扱うか。
  5. **Q5 SDK ハンドラー引数の表記**: SDK 公式サンプルに `request.params.arguments` と `request.arguments` の 2 表記がある。どちらが 0.16.0 の正か。
  6. **Q6 `ToolSchema` の required 指定**: `projectPath` を必須と宣言する `required` フィールドが `ToolSchema` に存在するか。
- **[User Answers / Delegations]**:
  1. Q1: 委任につき仮採用。IntelliJ 自身の `ProjectManagerImpl.forceCloseProjectAsync` が `withContext(Dispatchers.EDT)` + `writeIntentReadAction` を使用していること、本プロジェクトが IDE バンドル coroutines 方針（`tech-stack.md:45`）であることから、**`withContext(Dispatchers.EDT)` + `writeIntentReadAction` を採用**する。Phase 2 の red で headless 環境の EDT 挙動を確認する。
  2. Q2: 委任につき仮採用。`ProjectManagerImpl.canClose` が `CLOSE_HANDLER_EP` と `VetoableProjectManagerListener.canClose` を問い合わせる実装（一次情報参照）から、**テストで `VetoableProjectManagerListener` を拒否側で購読する**。購読 API の詳細は Phase 2 red で一次情報により確定する。headless で不可の場合は NotFound/正常系のみ自動検証とし、拒否系は HQ 手動検証に切り替える（残余リスクとして記録）。
  3. Q3: 委任につき仮採用。`McpServerLifecycleImplTest.kt:23-47` の実 HTTP パターンを延長し、**同じエンドポイントで `tools/list` を検証**する。Streamable HTTP セッション管理が不安定な場合はテスト用のシーム（登録ツール名の参照など）へ段階的に切り替える。Phase 3 red で最終判断する。
  4. Q4: 委任につき仮採用。`java.nio.file.Path.normalize()` による正規化比較を基本とし、**Windows の大文字小文字差は正規化後に `equals(ignoreCase = true)` で許容**する。末尾スラッシュは正規化で吸収する。確定規則は Phase 1 red の単体テストで固定する。
  5. Q5: 委任につき仮採用。README より詳細な `kotlin-sdk-server/Module.md` / `docs/moduledoc.md` が **`request.params.arguments`** を使用しているため Module.md 側を正とし、Phase 3 green でコンパイルにより確定する。
  6. Q6: 未確認。Phase 3 で SDK の `ToolSchema` 定義を直接確認する。存在しない場合、ツール説明文で必須である旨を明記する方式へ切り替える。
- **[Unresolved Items]**: Q2 の headless 再現可否、Q3 のセッション安定性、Q6 の `required` フィールド有無。いずれも実装フェーズの red で一次情報により確定し、推測では実装しない。

## 4. 将来の修正で期待される挙動 (Expected Behavior)

本調査結果に基づき、実装トラック（`plan.md` Phase 1-4）において実現すべき挙動を定義する。

- 正常系: `projectPath` が開いているプロジェクトの `basePath` と一致した場合、当該プロジェクトが保存されてから閉じ、成功応答（対象パスを含む）を返す。
- 未保存の変更: 終了処理に IntelliJ 標準の保存が含まれるため、未保存のドキュメントは失われず保存される。保存できないファイルがある場合は IDE が終了を拒否し、プロジェクトは閉じられないまま残る。
- 異常系 1（NotFound）: 一致するプロジェクトがない場合、開いているプロジェクトのパス一覧を含む `isError = true` の応答を返し、呼び出し元が正しいパスを再指定できる。
- 異常系 2（Rejected）: IDE が終了を拒否した場合、`isError = true` の応答を返し、プロジェクトは閉じられないまま残る。
- 引数異常: `projectPath` の欠落・空文字列は `isError = true` の応答を返す。
- MCP プロトコル上の可視性: `close_project` はサーバー起動時に登録され、クライアントのツール一覧に表示される（`listChanged = false`）。

## 5. Architecture Options (Step 4)

### Option A: Minimal Changes
- **[Change Targets]**: `infra/McpServerLifecycleImpl.kt` のみ。`start()` 内のツールハンドラークロージャが `ProjectManager` を直接呼ぶ。Domain への新規ファイルなし。
- **[Pros]**: 変更ファイルが最小。既存構造への追加分が 1 クラス。
- **[Cons/Risks]**: SDK 型と IntelliJ Platform API 呼び出しがライフサイクル管理クラスに混在し、単一責務が崩れる。終了結果が文字列のみで表現され、outcome ごとのテストが実 HTTP + 実 EDT に依存する。`applicationService` パターン（`plugin.xml:23-30`）を使わないためテスト差し替えも不能。
- **[Validation Plan]**: 実 HTTP による `tools/list` と実呼び出しの検証のみ。NotFound / Rejected の再現に手間がかかる。

### Option B: Clean Architecture
- **[Change Targets]**: Domain 新規 3 件（`ProjectPath`、`ProjectCloseOutcome`、`IdeProjectCloser`）+ Infra 新規 2 件（`IntelliJProjectCloser`、`CloseProjectTool`）+ Infra 変更 1 件（`McpServerLifecycleImpl`：capabilities 宣言と `addTool` 配線）+ `plugin.xml` へ `applicationService` 登録 + テスト用 Fake 1 件。
- **[Pros]**: `architecture_rules.md` の依存方向と `plugin.xml:23-30` の既存差し替えパターンに完全適合。`CloseProjectTool` の outcome→`CallToolResult` 変換を Fake により IDE なしで全網羅テストできる。終了要求の意味（`Closed` / `ProjectNotFound` / `Rejected`）が型として表現される。
- **[Cons/Risks]**: ファイル数が最多。`plugin.xml` 登記ミスのリスク（既存 2 件と同じ形式のため低い）。
- **[Validation Plan]**: Phase 1 は Domain 単体テスト（`ProjectPath` 正規化）。Phase 2 は `BasePlatformTestCase` による `IntelliJProjectCloser` 検証。Phase 3 は Fake 差し替えによる `CloseProjectTool` 全 outcome 検証と実 HTTP `tools/list` 検証。

### Option C: Pragmatic Balance
- **[Change Targets]**: Domain 新規 2 件（`ProjectPath`、`ProjectCloseOutcome`）+ Infra 新規 1 件（`CloseProjectTool` が `ProjectManager` を直接呼ぶ）。`IdeProjectCloser` インターフェースは作らない。
- **[Pros]**: B から 2 ファイル減。ドメイン意味の一部は型として残る。
- **[Cons/Risks]**: 差し替え境界がないため NotFound / Rejected を Fake で再現できず、拒否系は手動検証に頼る。ツール変換クラスが Platform API に直結し、`architecture_rules.md:23`（Infra は Domain のインターフェースを実装）から外れる。
- **[Validation Plan]**: 正常系のみ自動検証。Rejected は HQ 手動検証。

- **[Recommended Option]**: **Option B（Clean Architecture）**
- **[Reason]**: 評価軸（実装コスト / 保守性・分離性 / 規約適合性 / リスクと検証可能性）のうち後 3 軸で A・C を明確に上回る。コスト差は値オブジェクトとインターフェースの 2 ファイルに過ぎず、その対価として `NoOpMcpServerLifecycle` と `McpServerServiceTest` の `replaceService` で実証済みの差し替え可能性をそのまま得られる。`plan.md` の Phase 1-3 は本案と同一構成であり、spec / plan / evidence の整合も保たれる。

## 6. 推奨される実装方針 (Implementation Strategy)

- **[Architecture Alignment]**: `Domain` に `ProjectPath`（`McpServerPort.kt:10-26` と同じ `@JvmInline value class` 型は採用せず、`java.nio.file.Path` を保持する通常クラスとする。パスは文字列表現も持つためインライン値クラスに不向きなため）、`ProjectCloseOutcome`（sealed class）、`IdeProjectCloser`（interface）を置く。`Infra` に `IntelliJProjectCloser`（`IdeProjectCloser` 実装・EDT ディスパッチ込み）と `CloseProjectTool`（SDK 型の入出力を集約）を置く。`plugin.xml` は既存の `applicationService` 3 件目として登録する。
- **[Logic Changes]**: `McpServerLifecycleImpl.start()` の `Server` 生成時に `ServerCapabilities(tools = ServerCapabilities.Tools(listChanged = false))` を宣言し、`addTool` で `close_project` を登録する。ハンドラーは引数パース→`service<IdeProjectCloser>()` の `close`→outcome の `CallToolResult` 変換を `CloseProjectTool` へ委譲する。終了自体は `ProjectManager.closeAndDispose(project)` に委ね、保存と拒否判定は Platform 標準動作をそのまま利用する。
- **[Validation Plan]**: `plan.md` 各 Phase の検証タスクに従う。自動検証は `CI=true ./gradlew test --tests ...`、回帰は `CI=true ./gradlew check` と `CI=true ./gradlew verifyPlugin`。実機 IDE での手動検証（MCP クライアントからの実呼び出し、未保存変更の保存確認、拒否時の残存確認）は HQ へ委譲する。

## 7. Sequential Thinking Checkpoints Summary

`sequential-thinking` の各チェックポイントで確定した要点（思考ログ全文ではない）。

1. **Step 1 完了時**: 要求（`close_project` ツールと `projectPath` による安全な終了）、非スコープ、制約（4 層・EDT・バンドル coroutines・ktfmt）、成功条件（spec.md の受け入れ基準）を再記述し、未確定 5 件（EDT ディスパッチ、拒否再現、登録検証、パス正規化、SDK 表記）を Step 3 回収前提として確定した。
2. **Step 2 開始前**: 3 視点（実装経路・レイヤー構造・結合点）の探索計画を確定し、IDE Index の可用性確認と `file:line` 根拠の方針を定めた。
3. **Step 2 中間**: ローカル発見（capabilities 空・applicationService パターン・domain 純粋性検証済み・実 HTTP テスト型）を統合し、残る外部調査論点 (a)-(e)（ハンドラー引数型・ToolSchema・isError・EDT・拒否再現）を特定して Context7 / 一次情報へ向けた。
4. **Step 3 開始前**: Q1〜Q6 を仮採用値つきで棚卸しした。委任の適用条件（仮採用値と残余リスクの記録）を確認した。
5. **Step 4 開始前**: 評価軸 4 つで A / B / C を比較し、Option B を推奨と確定した。spec / plan との整合（plan.md は Option B 構成）を確認した。

## 8. Evidence and Alignment

- **[Source URLs]**:
  - URL: https://github.com/modelcontextprotocol/kotlin-sdk/blob/0.16.0/kotlin-sdk-server/Module.md （Context7 経由。`addTool` のハンドラー引数 `request.params.arguments`、`CallToolResult(content, isError)`、`ServerCapabilities.Tools(listChanged)`、Feature registration details）
  - URL: https://github.com/modelcontextprotocol/kotlin-sdk/blob/0.16.0/README.md （Context7 経由。`ToolSchema(properties = buildJsonObject {...})` の宣言型、`mcpStreamableHttp` マウント例）
  - URL: https://github.com/modelcontextprotocol/kotlin-sdk/blob/0.16.0/docs/moduledoc.md （Context7 経由。Streamable HTTP でのツール公開例、`request.params.arguments` 表記）
  - URL: https://github.com/JetBrains/intellij-community/blob/master/platform/projectModel-api/src/com/intellij/openapi/project/ProjectManager.java （`closeAndDispose` の Javadoc「Save, close and dispose project... @return true on success」、`closeProject` の `@Deprecated`）
  - URL: https://github.com/JetBrains/intellij-community/blob/master/platform/platform-impl/src/com/intellij/openapi/project/impl/ProjectManagerImpl.kt （`closeAndDispose` = `closeProject(checkCanClose = true)` の実装、`canClose` による veto、`saveAllDocuments` + `saveSettingsUnderModalProgress` による保存、`ensureCouldCloseIfUnableToSave`、`forceCloseProjectAsync` の `withContext(Dispatchers.EDT)` + `writeIntentReadAction`、write action 内からの呼び出し禁止 `check`）
  - URL: https://www.jetbrains.com/help/idea/mcp-server.html （JetBrains MCP の全ツール共通 `projectPath` 引数の規約と説明文の書式）
  - URL: https://github.com/JetBrains/intellij-community/tree/master/plugins/mcp-server （JetBrains 製 MCP ツールフレームワーク。エージェント向け説明文の規約、`McpExpectedError` による構造化エラーの設計。本プラグインはこのフレームワークを使わないが、規約の参考として参照）
  - URL: https://github.com/JetBrains/mcp-jetbrains （非推奨の NPM プロキシであり、ツール実装は IDE 内蔵側にあることの確認）
- **[Research Date]**: 2026-12-04
- **[Key Findings]**:
  - `ProjectManager.closeProject` は非推奨で、`closeAndDispose(project)` が正規 API である。同 API は保存（`saveAllDocuments` + `saveSettingsUnderModalProgress`）を伴い、CloseHandler / `VetoableProjectManagerListener` が拒否すれば `false` を返す。この挙動が Issue の「未保存の変更がある場合の扱い」の答えであり、破棄オプションなしでもデータ保護が成立する。
  - `closeAndDispose` は EDT 上の write intent read action が前提で、write action の内側から呼んではならない。Platform 自身の async 実装は `withContext(Dispatchers.EDT)` + `writeIntentReadAction` を使用する。
  - MCP Kotlin SDK 0.16.0 は `Server.addTool(name, description, inputSchema)` と suspend ハンドラーを提供し、`ServerCapabilities(tools = ServerCapabilities.Tools(listChanged = false))` の宣言でツール機能を公開する。エラー応答は `CallToolResult(content, isError = true)` で表現する。
  - JetBrains MCP の規約では全ツールが `projectPath` を取り、パスが不明な呼び出し元に向けてエラーへ開いているプロジェクト一覧を含める。spec.md FR-7 はこれに倣っている。
- **[Local Constraint Alignment]**:
  - `conductor/code_styleguides/architecture_rules.md` との整合: 依存方向（`Infra` → `Domain` のみ）、`Domain` の IntelliJ 非依存（grep 検証済み）、`plugin.xml` の `applicationService` パターン（`architecture_rules.md:49-56` のパッケージ表において新規ファイルは既存の `domain` / `infra` パッケージへ収まるため表の更新不要）、命名（`IdeProjectCloser` は境界インターフェースとして `〜Closer` を採用。サービスではなく境界であるため `〜Service` 規約の対象外）。
  - `conductor/tech-stack.md:45` との整合: EDT ディスパッチに IDE バンドル coroutines を使用するため、依存の追加・変更なし。`tech-stack.md` の更新は不要。
  - `conductor/product-guidelines.md` との整合: ツール説明文はエージェント向けの英語（JetBrains MCP と同じ方針）。UI 文言（`MyBundle.properties`）を追加しないため、UI 文言規約の対象外。
- **[Potential Regressions]**:
  - `McpServerLifecycleImpl` の `ServerCapabilities()` 空 → `Tools(listChanged = false)` への変更は `initialize` 応答の capabilities に影響するが、既存テスト `McpServerLifecycleImplTest.testStartedServerRespondsToInitializeOnCustomPort`（`:23-47`）は `protocolVersion` の含有のみ検証しており破綻しない見込み。Phase 3 の回帰確認で `check` を通す。
  - `plugin.xml` への `applicationService` 追加は新規キーであり、既存の `McpServerLifecycle` / `McpServerPortAvailability` 解決に影響しない。
  - ハンドラーは suspend コンテキストで動作し、EDT へのディスパッチは短時間の同期処理（保存と終了処理は Platform 既定の動作）であるため、既存の起動・停止直列化（`McpServerService` のトークンと `CompletableDeferred`）に干渉しない。
- **[Residual Risks / Unknowns]**:
  - Q2: headless テストで `VetoableProjectManagerListener` による拒否を再現できるかは Phase 2 red で確認するまで未確定。不可の場合は拒否系の自動検証を諦め、手動検証（HQ）へ移す。この場合 `Rejected` 変換の単体検証は Fake 経由（Phase 3）で担保する。
  - Q3: Streamable HTTP セッションでの `tools/list` 検証は、`initialize` と同一 POST ストリームでの継続が必要な場合があり、`McpServerLifecycleImplTest` の単発 POST 方式では不十分な可能性がある。Phase 3 red で方式を確定する。
  - Q5: SDK ドキュメント間の表記ゆれ（`request.params.arguments` vs `request.arguments`）。Module.md 優先で進め、コンパイル時に確定する。
  - Q6: `ToolSchema` の `required` フィールドの有無は未確認。Phase 3 で SDK 定義を直接読む。
  - `ProjectManagerImpl` の内部構造（`ensureCouldCloseIfUnableToSave` が表示する確認ダイアログ等）は IDE の標準動作に委ねるため、実機での手動検証（HQ）なしには全容を保証できない。
