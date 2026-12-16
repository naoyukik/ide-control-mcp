# Evidence Report: IntelliJ プロジェクトを開く（実装前調査）

トラック `project-open_20261213`（Issue #17）に対する `autonomous-researcher` Step 1-4 の実施記録だ。本レポートは [spec.md](./spec.md) と [plan.md](./plan.md) の裏付けとして作成した。

調査日: 2026-12-13

## 実施上の前提

- `conductor-new-track` スキルと `autonomous-researcher` スキルは読み込めた。スキルの手順のうち、`conductor/tracks.md` の更新、コミット、`.agents/skills/` へのスキル導入は、このステップの制約（`conductor/tracks/` 以外を作成・変更しない、コミットしない）により実施していない。
- Context7 と JetBrains IDE Index MCP は、このランタイムに `execute` ツールがなく呼び出せなかった。JetBrains Platform API の調査は、Gradle キャッシュ内の IDE 2026.3 の sources.jar（`idea-2026.3-sources.jar`）と test-framework の sources.jar を展開して直接読むことで代替した。参照したファイルを「Platform 一次情報」の節に記す。
- `sequential-thinking` のツールは呼び出していない。各チェックポイントで確定した要点だけを「Sequential Thinking Checkpoints Summary」にまとめた。
- `autonomous-researcher` のテンプレート `assets/evidence_report_template.md` はワークスペース外のため読み込めなかった。過去トラック `conductor/archive/project-close_20261204/evidence_report.md` の章立てに合わせた。

## 1. Discovery Summary (Step 1)

- 課題: エージェントから MCP 経由で IntelliJ プロジェクトを開けるようにする。ツール名は既存の `close_project` に合わせて `open_project` とする。
- 要求（Issue #17）:
  - `ProjectPath` 引数で開くプロジェクトを指定する。
  - 既存ウィンドウを再利用するか新規ウィンドウで開くかの方針を決める。
  - プロジェクトを開く処理を実装し、完了を待つ。
  - 失敗時のエラー応答を呼び出し元へ返す。
- 成功条件: `ProjectPath` を指定して対象プロジェクトを開けること。既存ウィンドウの扱いが方針どおり動作すること。失敗時に理由が呼び出し元へ伝わること。
- 制約:
  - 4 層 `UI -> App -> Domain <- Infra` を守り、`Domain` は IntelliJ Platform に依存しない（`conductor/code_styleguides/architecture_rules.md:11,27`）。
  - UI スレッドをブロックしない（`architecture_rules.md:35`）。
  - 既存の MCP サーバーの起動・停止の構造を壊さない。
  - 依存の追加や技術スタックの変更はしない。
  - コードは ktfmt `kotlinlang-style` に従う。
- 非スコープ（Issue に書かれていないもの）: プロジェクトを閉じる処理、IDE の終了、IDE 自体の起動、インデックス完了の待機。

## 2. Codebase Findings (Step 2)

調査は worktree の実ファイルの読込と grep で行った。

### 類似機能の実装経路（入口から終端まで）

- `src/main/kotlin/com/github/naoyukik/idecontrolmcp/infra/McpServerLifecycleImpl.kt:45-53`: サーバー生成時に `CloseProjectTool(service<IdeProjectCloser>())` を作り、`server.addTool(name, description, inputSchema, toolAnnotations) { request -> closeProjectTool.handle(request) }` で登録する。ツールを増やす場合は同じ箇所へ `addTool` を追加する。
- `src/main/kotlin/com/github/naoyukik/idecontrolmcp/infra/CloseProjectTool.kt:22-58`: 引数 `projectPath` のパース（`CloseProjectTool.kt:23-39`）、境界インターフェースの呼び出し（`:41`）、outcome から `CallToolResult` への変換（`:41-57`）、`errorResult`（`:60-61`）。ツール名、説明文、`INPUT_SCHEMA` は companion object に置く（`:63-98`）。
- `src/main/kotlin/com/github/naoyukik/idecontrolmcp/infra/IntelliJProjectCloser.kt:27-45`: バックグラウンドスレッド前提（`:28`）、`ProjectManager.getInstance().openProjects.filter { !it.isDisposed }` の走査（`:32`）、`service<ProjectPathMatcher>()` による一致（`:33-39`）、`runBlocking` による同期待機（`:41-43`）。
- `src/main/resources/META-INF/plugin.xml:31-37`: `IdeProjectCloser` と `ProjectPathMatcher` の `applicationService` 登録。`IdeProjectCloser` は `testServiceImplementation` に `FakeIdeProjectCloser` を指定する。

### 再利用できる構成要素

- `src/main/kotlin/com/github/naoyukik/idecontrolmcp/domain/ProjectPath.kt:12-30`: パスの値オブジェクト。空欄を拒否し、`normalized` を持つ。開く処理でもそのまま使う。
- `src/main/kotlin/com/github/naoyukik/idecontrolmcp/domain/ProjectPathMatcher.kt:8-11` と `infra/ProjectPathMatcherImpl.kt:13-27`: ファイルシステム上の実体による一致判定。「開いているかどうか」の判定に再利用する。
- `src/main/kotlin/com/github/naoyukik/idecontrolmcp/domain/ProjectCloseOutcome.kt:8-22`: 結果を sealed class で表現する型。開く結果も同じ形にする。
- `src/test/kotlin/com/github/naoyukik/idecontrolmcp/infra/FakeIdeProjectCloser.kt:13-23`: outcome を固定値で返すテスト用実装。
- `src/test/kotlin/com/github/naoyukik/idecontrolmcp/infra/CloseProjectToolTest.kt:15-123`: 引数の受け渡し、outcome ごとの変換、引数異常、スキーマ宣言を検証するテストの型。
- `src/test/kotlin/com/github/naoyukik/idecontrolmcp/infra/IntelliJProjectCloserTest.kt:204-240`: `executeOnPooledThread` でバックグラウンドスレッドから呼び出す方法（`:204-212`）と、`newProject` + `TestProjectManager.openProject` で light 以外の追加プロジェクトを開く方法（`:228-239`）。
- `src/test/kotlin/com/github/naoyukik/idecontrolmcp/infra/McpServerLifecycleImplTest.kt:75-98`: 起動したサーバーへ実 HTTP の `tools/list` を投げてツール登録を検証するテスト。

### レイヤーと依存方向

- `src/main/kotlin/com/github/naoyukik/idecontrolmcp/domain/` に `com.intellij` の import はない（grep で一致なし）。
- `conductor/code_styleguides/architecture_rules.md:49-54` のパッケージ表にある `domain` と `infra` へ新規ファイルを置く。表の更新は不要だ。

### 影響範囲

- 新規: `domain/IdeProjectOpener.kt`、`domain/ProjectOpenOutcome.kt`、`infra/IntelliJProjectOpener.kt`、`infra/OpenProjectTool.kt`、テスト用の `FakeIdeProjectOpener.kt`、`IntelliJProjectOpenerTest.kt`、`OpenProjectToolTest.kt`。
- 変更: `infra/McpServerLifecycleImpl.kt`（`addTool` の追加）、`src/main/resources/META-INF/plugin.xml`（`applicationService` の追加）、`src/test/.../infra/McpServerLifecycleImplTest.kt`（登録検証の追加）。
- ドキュメント: `conductor/product.md` の現状記述。
- 影響なし: `services/`、`startup/`、`settings/`、`MyBundle.properties`。ツールの説明文はエージェント向けの英語で、既存の `close_project` と同じくコード内に置く。

## 3. Platform 一次情報の調査結果

出典はいずれも `idea-2026.3-sources.jar`（`com.jetbrains.intellij.idea:idea:2026.3`）および `test-framework-263.7307.200-sources.jar` だ。

### プロジェクトを開く API

- `com/intellij/ide/impl/ProjectUtil.kt:190-192, 211-221`: `ProjectUtil.openOrImport(file: Path, options: OpenProjectTask?)` と `suspend fun openOrImportAsync(file: Path, options: OpenProjectTask? = null): Project?`。ビルドファイル、`.ipr`、`.idea` を持つディレクトリ、どれも持たないディレクトリを扱い、適切な `ProjectOpenProcessor` を選ぶ。`ProjectUtil` クラスは `object` で、`openOrImportAsync` に `@Internal` や非推奨の付与はない（`ProjectUtil.kt:102, 211`）。
- `ProjectUtil.kt:216-222`: `options.forceOpenInNewFrame` が `false` のときは、既に開いているプロジェクトへフォーカスを移してそれを返す。`true` のときはこの再利用を行わない。
- `ProjectUtil.kt:837-843`: `runUnderModalProgressIfIsEdt` は `@Deprecated` かつ `@ScheduledForRemoval`。同期版 `openOrImport` はこの関数を使う。非推奨の警告を避けるには、`openOrImportAsync` を `runBlocking` で呼ぶ。
- `com/intellij/openapi/project/ex/ProjectManagerEx.kt:78-80`: 下位 API の `openProject(projectStoreBaseDir: Path, options: OpenProjectTask): Project?` と `suspend openProjectAsync(projectIdentityFile: Path, options)` もある。こちらは_processor の選択を持たないため、本件では `ProjectUtil.openOrImportAsync` を使う。
- `com/intellij/ide/impl/OpenProjectTask.kt:175-247`: `OpenProjectTask { ... }` のビルダー。`forceOpenInNewFrame`（`:193` 付近）と `forceReuseFrame`（`:194` 付近）を指定できる。

### 既存ウィンドウの扱い

- `com/intellij/openapi/project/impl/ProjectManagerImpl.kt:723-741`: `forceOpenInNewFrame` が `false` で開いているプロジェクトがある場合、`attachToExistingOrOpenInTheSameFrame` に進む。`true` の場合はそこへ進まず、信頼判定だけを行う。
- `ProjectManagerImpl.kt:1217-1222`: `forceReuseFrame` が `true` だと確認なしで `closeAndDisposeKeepingFrame(projectToClose, ...)` を呼び、既存プロジェクトを閉じる。
- `ProjectManagerImpl.kt:1224` と `ProjectUtil.kt:470-498`: 既定の場合は `ProjectUtil.confirmOpenOrAttachProject` の結果で分岐する。設定が「確認する」のときは「このウィンドウ / 新規ウィンドウ / キャンセル」のダイアログを表示する（`ProjectUtil.kt:474-490`）。ユニットテストモードではダイアログを出さず `OPEN_PROJECT_NEW_WINDOW` を返す（`ProjectUtil.kt:473`）。
- `ProjectManagerImpl.kt:764-779`: `projectToClose` の既定値は最後にフォーカスしたフレームのプロジェクト、なければ最後のプロジェクト。

### 既に開いているプロジェクトを開こうとした場合

- `ProjectManagerImpl.kt:846-853`: `addToOpened(project)` が `false` だと `CancellationException("... is already opened")` を投げる。
- `ProjectManagerImpl.kt:873-887`: この `CancellationException` は `ProjectLoadingCancelled` ではないため、呼び出し元へ再送される。戻り値 `null` にはならない。

### 信頼判定（Trust project）

- `ProjectManagerImpl.kt:744-760`: `confirmTrustedStateOrCancel` は `checkTrustedState` が `false` を返すと `ProcessCanceledException()` を投げる。
- `com/intellij/ide/trustedProjects/TrustedProjectsDialog.kt:43-100`: `confirmOpeningOrLinkingUntrustedProject` は信頼状態が未確定のとき「Trust project」ダイアログを表示する。利用者がキャンセルすると `false` を返す。
- `com/intellij/ide/trustedProjects/TrustedProjects.kt:141-147`: ユニットテストモードと headless 環境では信頼判定を無効化し、すべてのプロジェクトを信頼済みとして扱う（システムプロパティ `idea.trust.headless.disabled` の既定は `true`）。

### 完了待ちの範囲

- `ProjectManagerImpl.kt:783-929`: `doOpenAsync` はプロジェクトの準備、起動時アクティビティの実行、`runPostStartupActivities()`（`:920-923`）を終えてから `Project` を返す。インデックスの完了を待つ処理はこの範囲にない。
- `ProjectManagerImpl.kt:903-908`: ユニットテストモード以外では、開いたプロジェクトを最近使ったプロジェクトへ登録する処理を起動する。

### テスト環境での実証の手掛かり

- `test-framework-263.7307.200-sources.jar` 内 `com/intellij/project/TestProjectManager.kt:56-66`: `TestProjectManager.loadAndOpenProject` は `getInstanceEx().openProjectAsync(path, OpenProjectTask {})` をバックグラウンドスレッドから呼び、プロジェクトを開く。テスト環境で `openProjectAsync` が動作する例だ。
- 未確認: `BasePlatformTestCase` で `ProjectUtil.openOrImportAsync` を呼べるかどうか。とくに `src/test/testData/` に開けるプロジェクトの材料がない点（`rename/` だけだ）。Phase 1 の red で確認する。

### 未確認の点

- `TrustedProjectStartupDialog.showAndGet`（`TrustedProjectsDialog.kt:61`）をバックグラウンドスレッドから呼んだ場合のスレッド処理の詳細は読んでいない。
- `ProjectUtil.openOrImportAsync` が各分岐で `null` を返す条件のうち、パスが存在しない場合を除くものは、実行して確かめていない。

## 4. 参照実装の調査

Issue は「JetBrains MCP の実装を参考に」と「JetBrains MCP に倣い `ProjectPath` を引数に取る」と書いている。

- IntelliJ 同梱の MCP サーバー（`idea-2026.3-sources.jar` 内 `com/intellij/mcpserver/`）にプロジェクトを開くツールはない。`com/intellij/mcpserver` 配下を `open_?project` と `fun .*[oO]penProject` で grep したところ、ツール定義には一致しなかった。
- 同梱 MCP サーバーの `projectPath` の規約: `com/intellij/mcpserver/McpCallInfo.kt:91-121` は、全ツール共通の暗黙引数 `projectPath` で対象プロジェクトを特定し、複数のプロジェクトが開いている場合は開いているプロジェクトの一覧を含むエラーを返す。公開ドキュメント（https://www.jetbrains.com/help/idea/mcp-server.html ）の各ツールの説明も「The project path. Always provide this value if known to reduce ambiguous calls.」という文言だ。既存の `close_project` がこの規約に倣っているため、`open_project` も引数名 `projectPath` を使う。
- JetBrains 公式組織のリポジトリ https://github.com/JetBrains/mcp-steroid は `steroid_open_project`（Open Project）を提供する。`gh search code` で見つけた `release/notes/0.94.0.md` によれば、`project_path` と `trust_project`（既定 `true`）を引数に取り、`force_new_frame` 引数は存在しない（`release/notes/0.93.0.md`）。開く前に `TrustedPaths.setProjectPathTrusted(true)` を呼んで信頼ダイアログを出さないようにしている。ツール本体のソースは読んでいない。
- サードパーティの https://github.com/hechtcarmel/jetbrains-index-mcp-plugin は `ide_open_project`（`path`、`timeoutSeconds`、`project_path`）を提供する。Web 検索で見つけた `USAGE.md` の記載によれば、インデックス完了まで待ち、未知のプロジェクトでは「Trust project?」のモーダルダイアログが出て、タイムアウトすると失敗する。

## 5. Clarifying Questions (Step 3) と未解決事項

`conductor/workflow.md:129-133` は未解決の質問が残っている間は Step 4 へ進まないよう求めている。TAKT の plan ステップでは、未解決事項をここに記録し、推奨案を仮の値として Step 4 と spec / plan に反映したうえで、人間の承認を求める。以下は私にだけは決められない事項だった。

2026-12-14 の人間の承認により U1 から U6 は全件解決した。各項目の「推奨」は承認済みの決定として確定した。未解決事項は残っていない。第 13 節に承認の記録を示す。

### Unresolved（未解決事項）

状態: 解決済み。未解決事項なし。

1. **U1 参照する実装と `projectPath` 以外の引数**。Issue の「JetBrains MCP の実装」がどれを指すかは特定できていない。同梱 MCP サーバーにはプロジェクトを開くツールがないためだ。「必要なファイルパスなども引数で設定する」の意図も不明だ。推奨: 引数は `projectPath`（プロジェクトルートディレクトリの絶対パス）だけとし、他の引数を設けない。`projectPath` にビルドファイルや `.idea` ディレクトリを渡す運用は対象外とする。
2. **U2 ウィンドウの方針**。Issue は「既存ウィンドウを再利用するか新規ウィンドウで開くかの方針を決める」としている。推奨: 常に新規ウィンドウで開く（`forceOpenInNewFrame = true`）。理由は 3 つだ。既存のプロジェクトを閉じない。ウィンドウを尋ねるダイアログで呼び出しが止まらない。`close_project` と組み合わせれば利用者が同じウィンドウで開き直せる。既存ウィンドウの再利用は既存プロジェクトを閉じる操作を伴う（`ProjectManagerImpl.kt:1218-1220`）。
3. **U3 信頼判定の扱い**。推奨: 信頼を指定する引数を設けず、IDE 標準の「Trust project」ダイアログに委ねる。未信頼のプロジェクトではダイアログが表示され、利用者が応答するまで呼び出しは待機する。利用者がキャンセルすればツールはエラーを返す。エージェントが信頼を自動で付与する設計（`mcp-steroid` の `trust_project`）は、ビルドスクリプトの実行につながるため採用しない。
4. **U4 「完了を待つ」の定義**。推奨: `ProjectUtil.openOrImportAsync` が戻るまで待つ。この時点でプロジェクトはロードされ起動時処理が終わっている（`ProjectManagerImpl.kt:783-929`）。インデックスの完了は待たない。
5. **U5 README の更新**。`README.md:25` は「exposes the `close_project` tool」と書いている。推奨: 本トラックでは `conductor/product.md` だけを更新し、README の更新は含めない。Issue が README に触れていないためだ。含める場合は指示してほしい。
6. **U6 明示タスクを渡す場合の扱い**。`ProjectUtil.openOrImportAsync` の KDoc（`ProjectUtil.kt:199-210`）は、明示した `OpenProjectTask` を呼び出し元の正確な意図として扱い、未設定の `runConfigurators` や `projectRootDir` はプロセッサ側で変更され得ると明記する。推奨案どおり `OpenProjectTask { forceOpenInNewFrame = true }` の最小タスクを渡すと、`.idea` を持つプロジェクトとビルドファイルを持つプロジェクトは `doOpenOrImportAsync` の分岐で処理される（`ProjectUtil.kt:246-296`）が、どちらも持たないディレクトリでは推測経路（`guessTheBestOpenProjectTaskForPath`、`ProjectUtil.kt:152-157`）が設定する `runConfigurators = true`、`useDefaultProjectAsTemplate = true`、`projectRootDir` が欠ける。推測経路と同じ設定を作る補助メソッド `createOptionsToOpenDotIdeaOrCreateNewIfNotExists` は `@Internal`（`PlatformProjectOpenProcessor.kt:392-394`）のため採用しない。決定（U6）: 最小タスクとし、実機手動検証で 3 種を確認する。どちらも持たないディレクトリが開けない場合は、`@Internal` メソッドを使わず、`runConfigurators = true` と `projectRootDir` を明示設定して推測経路の挙動を再現する。

## 6. Architecture Options (Step 4)

評価軸は、規約（`architecture_rules.md`）への適合、テストで検証できる範囲、変更ファイル数の 3 つだ。

### Option A: Minimal Changes

- 変更対象: `infra/McpServerLifecycleImpl.kt` のみ。ツールハンドラーのクロージャが `ProjectManager` と `ProjectUtil` を直接呼ぶ。
- 長所: 変更ファイルが最少。
- 短所とリスク: SDK の型と IntelliJ Platform API の呼び出しがライフサイクル管理のクラスに混ざる。結果が文字列だけで、失敗の種類ごとのテストが実 IDE 環境に依存する。`architecture_rules.md:23`（Infra は Domain のインターフェースを実装する）に反する。
- 検証: 実 HTTP での呼び出しのみ。

### Option B: Clean Architecture（`close_project` と同じ構成）

- 変更対象: Domain に `IdeProjectOpener`（インターフェース）と `ProjectOpenOutcome`（sealed class）。Infra に `IntelliJProjectOpener`（Platform API の呼び出し）と `OpenProjectTool`（引数のパースと outcome の変換）。`McpServerLifecycleImpl` へ `addTool` を追加。`plugin.xml` へ `applicationService` を追加。テスト用に `FakeIdeProjectOpener`。
- 長所: 既存の `close_project` と同じ構成で、依存方向と差し替えのパターン（`plugin.xml:31-37`）に合う。`OpenProjectTool` の変換を Fake ですべての outcome について検証できる。
- 短所とリスク: ファイル数が最多。`plugin.xml` への登録忘れのリスクがある。
- 検証: `OpenProjectToolTest` で変換を全網羅。`IntelliJProjectOpenerTest` で既に開いている場合、パスの不正、実際に開く場合を検証。`McpServerLifecycleImplTest` で `tools/list` を確認。

### Option C: Pragmatic Balance

- 変更対象: Domain に `ProjectOpenOutcome` だけを置く。`OpenProjectTool` が `ProjectUtil` を直接呼ぶ。`IdeProjectOpener` は作らない。
- 長所: B より 2 ファイル少ない。
- 短所とリスク: 差し替えの境界がないため、取りやめと失敗の変換を Fake で再現できない。ツールの変換クラスが Platform API に直接結合する。
- 検証: 正常系だけを自動検証し、取りやめと失敗は手動検証になる。

### 推奨案

Option B を推奨する。既存の `close_project` と同じ構成のため、規約への適合が確認済みで、失敗時のエラー応答（Issue のタスク）を Fake で検証できる。A と C はこの検証ができない。

## 7. 期待される挙動 (Expected Behavior)

- 引数異常: `projectPath` が欠けている、空欄、文字列以外のいずれかなら、何も開かず `isError = true` の応答を返す。
- パスの不正: `projectPath` にディレクトリが存在しない、またはディレクトリではない場合、何も開かず `isError = true` の応答を返す。
- 既に開いている: `projectPath` が開いているプロジェクトと一致する場合、何も開かず `isError = false` の応答を返す。応答には既に開いている旨と対象パスを含める。
- 正常系: プロジェクトを新規ウィンドウで開き、開く処理が終わってから `isError = false` の応答を返す。応答には対象パスを含める。既に開いている他のプロジェクトは閉じない。
- 取りやめ: IDE または利用者が開くのを取りやめた場合、`isError = true` の応答を返す。信頼ダイアログでキャンセルした場合はその旨と次の行動を含める。
- 失敗: IDE がプロジェクトを開けなかった場合、`isError = true` の応答を返す。
- 登録: `open_project` はサーバー起動時に登録され、`tools/list` に表示される。`readOnlyHint` は `false` だ。

## 8. Sequential Thinking Checkpoints Summary

1. Step 1 完了時: Issue の 4 つのタスクを、引数の指定、ウィンドウの方針、完了待ちのある開く処理、失敗時の応答として言い換えた。ウィンドウの方針は私が決める対象ではなく、人間の決定が必要な事項とした。
2. Step 2 開始前: 既存の `close_project` の経路、Domain の依存方向、Platform API の 3 視点で調べることを決めた。Context7 と IDE Index MCP が使えないため、sources.jar を直接読む方法に切り替えた。
3. Step 2 中間: 既定の `OpenProjectTask` では既存プロジェクトを閉じるかダイアログで止まることを確認し、`forceOpenInNewFrame = true` と開いているかどうかの事前判定が必要だと特定した。
4. Step 3 開始前: コードを読めば確定できる事項（API の選択、スレッド、既に開いている場合の挙動、テスト環境での信頼判定）は調査で解消した。人間にしか決められない事項を U1 から U5 の 5 件に絞った。
5. Step 4 開始前: 3 案を規約への適合、テストで検証できる範囲、変更ファイル数で比較し、Option B を推奨した。

## 9. Evidence and Alignment

### Source URLs

- https://www.jetbrains.com/help/idea/mcp-server.html （2026-12-13 取得。同梱 MCP サーバーの設定と、各ツール共通の `projectPath` 引数の説明）
- https://github.com/JetBrains/mcp-steroid （2026-12-13 取得。`steroid_open_project` の存在とツール一覧）
- https://github.com/JetBrains/mcp-steroid の `release/notes/0.94.0.md` と `release/notes/0.93.0.md`（`gh search code` の一致断片。`trust_project` と `force_new_frame` の記載）
- https://raw.githubusercontent.com/hechtcarmel/jetbrains-index-mcp-plugin/master/USAGE.md （Web 検索結果の一致断片。`ide_open_project` の説明）

### ローカルの一次情報

- `idea-2026.3-sources.jar` 内 `com/intellij/ide/impl/ProjectUtil.kt`、`com/intellij/ide/impl/OpenProjectTask.kt`、`com/intellij/openapi/project/ex/ProjectManagerEx.kt`、`com/intellij/openapi/project/impl/ProjectManagerImpl.kt`、`com/intellij/ide/trustedProjects/TrustedProjects.kt`、`com/intellij/ide/trustedProjects/TrustedProjectsDialog.kt`、`com/intellij/mcpserver/McpCallInfo.kt`
- `test-framework-263.7307.200-sources.jar` 内 `com/intellij/project/TestProjectManager.kt`

### Key Findings

- IntelliJ 標準の「開く」の経路は `ProjectUtil.openOrImportAsync` だ。`OpenProjectTask { forceOpenInNewFrame = true }` を渡すと、既存のプロジェクトを閉じず、ウィンドウを尋ねるダイアログも出さずに新規ウィンドウで開く。
- 既に開いているプロジェクトを `forceOpenInNewFrame = true` で開こうとすると `CancellationException` が再送される。呼び出し前に開いているかどうかを判定する必要がある。
- 未信頼のプロジェクトでは信頼ダイアログが表示される。利用者がキャンセルすると `ProcessCanceledException` になる。ユニットテストモードでは信頼判定は無効で、この経路は自動テストで再現できない。
- `openOrImportAsync` はインデックスの完了を待たずに戻る。

### Local Constraint Alignment

- `architecture_rules.md`: 新規ファイルは `domain` と `infra` に置く。`Domain` は `com.intellij.*` を import しない。`IntelliJProjectOpener` はバックグラウンドスレッドから呼ぶ。UI スレッドをブロックする処理は書かない。ダイアログの表示は Platform 側の処理に任せる。
- `conductor/tech-stack.md`: 依存の追加と変更はない。更新は不要だ。
- `conductor/product-guidelines.md`: ツールの説明文と応答文は英語で、エラーメッセージには事象と次の行動を書く。

### Potential Regressions

- `McpServerLifecycleImpl.start()` に `addTool` を 1 件追加する。既存の `close_project` の登録と起動・停止の処理は変えない。
- `plugin.xml` に `applicationService` を 1 件追加する。既存のサービスの解決には影響しない。
- `McpServerLifecycleImplTest.testStartedServerListsCloseProjectTool`（`:75-98`）は `readOnlyHint` が `false` のことを正規表現で検証している。`open_project` も同じ値を宣言するため、この検証は影響を受けない。

### Residual Risks / Unknowns

- `BasePlatformTestCase` で `ProjectUtil.openOrImportAsync` により実際にプロジェクトを開けるかは未確認。Phase 1 の red で確認する。開けない場合は、実際に開く検証を手動検証へ移し、自動テストは既に開いている場合とパスの不正に限定する。
- 取りやせ（信頼ダイアログのキャンセル）と失敗を `IntelliJProjectOpener` の単体テストで再現できるかは未確認。ユニットテストモードでは信頼判定が無効なため、取りやせの変換は `OpenProjectToolTest` の Fake で検証する。実 IDE での挙動は手動検証で確認する。
- バックグラウンドスレッドから `runBlocking` で `openOrImportAsync` を呼んだときに、信頼ダイアログが EDT 上で正しく表示されるかは未確認。実 IDE での手動検証で確認する。
- macOS (APFS) での動作は、`conductor/product.md:9` が示す既存の未検証項目と同じく、本トラックでも検証しない。

## 10. TAKT 完了後の conductor の手順

TAKT の implement と fix のステップはコミット、`git notes` の付与、`plan.md` へのコミットハッシュの記録を行わない。TAKT の実行が終わった後で、人間が次を行う。

1. `git status` で変更を確認し、`plan.md` の各タスクの内容と照合する。
2. `plan.md` のタスクを `[x]` に更新する。Phase ごとにコミットを作成し、`plan.md` のタスクへコミットハッシュの先頭 7 文字を記録する。コミットメッセージの案は `plan.md` の各 Phase に記した。
3. Phase ごとに `conductor/workflow.md` の「Phase Completion Verification and Checkpointing Protocol」に従い、検証レポートを `git notes` で対象コミットへ付与し、`plan.md` の Phase 見出しに `[checkpoint: <sha>]` を記録する。手動検証の項目は `plan.md` の「手動検証計画」を参照する。
4. `conductor/tracks.md` の末尾へ本トラックの行を追加する。形式は `conductor/tracks.md` の既存の記述に従い、リンク先は `tracks/project-open_20261213/index.md` とする。
5. `metadata.json` の `status` を更新する。

## 11. Phase 1（plan ステップ）での再検証（2026-12-14）

本節は 2026-12-14 の plan ステップで現行コードを再読して確認した事項だ。第 2 節と第 3 節の主張は、行番号を含めて現行ファイルと一致した。第 3 節の Platform API は `Z:/.gradle/caches/modules-2/files-2.1/com.jetbrains.intellij.idea/idea/2026.3/.../idea-2026.3-sources.jar` から `com/intellij/ide/impl/ProjectUtil.kt` と `OpenProjectTask.kt` を取り出して再確認した。`openOrImportAsync` は `ProjectUtil.kt:211`、`forceOpenInNewFrame` の分岐は `:217`、タスクビルダーの `forceOpenInNewFrame` は `OpenProjectTask.kt:208` にある。

再確認で得た追加の留意点は 2 件だ。

- `openOrImportAsync` の KDoc（`ProjectUtil.kt:199-210`）は、明示した `OpenProjectTask` を呼び出し元の正確な意図として扱い、未設定の `runConfigurators` や `projectRootDir` はプロセッサ側で変更され得ると明記する。推奨の補助メソッド `createOptionsToOpenDotIdeaOrCreateNewIfNotExists` は `@Internal` のため採用しない（`PlatformProjectOpenProcessor.kt:392-394`）。計画では最小の明示タスクを渡し、`.idea` を持つプロジェクト、ビルドファイルを持つプロジェクト、どちらも持たないディレクトリの 3 種を手動検証の対象とする。
- `openOrImportAsync` が `null` を返す経路には、プロセッサが見つからない場合とファイルの取得に失敗した場合が含まれる（`ProjectUtil.kt:282-296`）。計画では `null` を取りやめではなく `Failed` へ変換する。`CancellationException` だけを `Cancelled` へ変換する。

このステップでは [spec.md](./spec.md) と [plan.md](./plan.md) を作成した。未解決事項は第 5 節の U1 から U5 のままであり、spec の暫定値として採用した。人間の承認で確定させる。

## 12. Phase 1 再検証（2026-12-14、TAKT run 20261214-132326）

本節は 2026-12-14 の plan ステップ（Step Iteration 1）で、既存トラック `project-open_20261213` の 3 文書を現行コードに対して再検証した記録だ。第 11 節の再検証とは別の実行である。

再読して一致を確認した現行ファイルと行:

- `infra/McpServerLifecycleImpl.kt:45-53`: `CloseProjectTool` の生成と `addTool` 登録。
- `infra/CloseProjectTool.kt:22-61`（引数パースと変換）、`:63-98`（companion のツール定義）。
- `infra/IntelliJProjectCloser.kt:27-44`: バックグラウンドスレッド前提、開いているプロジェクトの走査、`ProjectPathMatcher` による一致、`runBlocking` による同期待機。
- `domain/ProjectPath.kt:12-29`、`domain/ProjectPathMatcher.kt:8-11` と `infra/ProjectPathMatcherImpl.kt:13-27`、`domain/IdeProjectCloser.kt:8-12`、`domain/ProjectCloseOutcome.kt:8-22`: 再利用する構成要素。
- `src/main/resources/META-INF/plugin.xml:31-37`: `applicationService` の登録形。
- テスト側: `IntelliJProjectCloserTest.kt:204-239`（プールスレッドからの呼び出しと追加プロジェクトの開き方）、`CloseProjectToolTest.kt:15-123`、`FakeIdeProjectCloser.kt:13-23`、`McpServerLifecycleImplTest.kt:75-98`（`tools/list` 検証）。`src` 配下に `open_project` の実装は存在しないことを grep で確認した。

`idea-2026.3-sources.jar` から `ProjectUtil.kt`、`OpenProjectTask.kt`、`ProjectManagerImpl.kt`、`PlatformProjectOpenProcessor.kt` を取り出して再確認した事項:

- `openOrImportAsync` は `ProjectUtil.kt:211`、`forceOpenInNewFrame` の分岐は `:217`、タスクビルダーの `forceOpenInNewFrame` は `OpenProjectTask.kt:208`。
- 既に開いているプロジェクトを `addToOpened` で登録できない場合は `CancellationException` が再送される（`ProjectManagerImpl.kt:846-853`、捕捉側 `:873-887`）。事前判定で `AlreadyOpened` を返す設計はこのため必須だ。
- 信頼判定は `confirmTrustedStateOrCancel`（`ProjectManagerImpl.kt:744-760`）。キャンセル時は `ProcessCanceledException` が投げられる。
- 第 11 節の留意点 2 件（明示タスクの扱い、`null` を `Failed` へ変換する方針）は現行ソースでも成立する。明示タスクの扱いを第 5 節の U6 として切り出し、[spec.md](./spec.md) の受け入れ基準と [plan.md](./plan.md) Phase 2 の実装タスクへ反映した。

この再検証で [spec.md](./spec.md)・[plan.md](./plan.md)・本レポートを更新した。未解決事項は U1 から U6 で、spec の暫定値として採用している。人間の承認で確定させる。

## 13. Human approval の適用（2026-12-14、TAKT run 20261214-141338）

本節は 2026-12-14 の plan ステップ再実行で、人間の承認決定を 3 文書へ適用した記録だ。第 11 節と第 12 節の「暫定値」「人間の承認で確定させる」は当時の記録として残す。本節がそれらに優先する。

承認内容:

- U1: 引数は `projectPath` のみとし、プロジェクトルートの絶対パスを指定する。ビルドファイルや `.idea` ディレクトリは対象外とする。
- U2: 常に新規ウィンドウで開く。`forceOpenInNewFrame = true` とし、既存ウィンドウの再利用も既存プロジェクトの終了もしない。
- U3: 信頼判定は IDE 標準の Trust project ダイアログに委ねる。信頼を自動付与する引数は設けない。
- U4: 完了の定義は `ProjectUtil.openOrImportAsync` の戻りとする。インデックス完了は待たない。
- U5: README は更新しない。`conductor/product.md` の現状記述だけを更新する。
- U6: 明示タスクの扱いは最小タスクを暫定値とし、実機手動検証で 3 種のディレクトリを確認する。`.idea` もビルドファイルも持たないディレクトリが開けない場合は、`runConfigurators = true` と `projectRootDir` を明示設定して推測経路の挙動を再現する。`@Internal` の補助メソッドは使わない。

現在の [spec.md](./spec.md) と [plan.md](./plan.md) の内容も承認された。

適用時の再確認:

- `conductor-new-track` スキルは読み込めた。例外として `conductor/tracks.md` の更新とコミットは行っていない。
- `McpServerLifecycleImpl.kt:45-53`、`CloseProjectTool.kt:22-61` と `:63-98`、`IntelliJProjectCloser.kt:27-44`、`plugin.xml:31-37` を現行ファイルで再読し、第 12 節の引用と一致することを確認した。
- `src` 配下に `open_project`、`IdeProjectOpener`、`ProjectOpenOutcome`、`OpenProjectTool` の実装がないことを grep で確認した（一致なし）。

### Unresolved（未解決事項）

未解決事項はない。

## 14. 実機手動検証の実施記録（2026-12-15）

実機 IDE での手動検証は、ユーザーが実施し、結果は OK であった。実施者はユーザーであり、エージェントではない。

確認項目:

- 既存プロジェクトを開いた状態を保ちながら別のプロジェクトを `open_project` で開き、新規ウィンドウで開くことと既存プロジェクトが閉じられないことを確認した。
- 既に開いているプロジェクトのパスを指定し、成功応答が返ることを確認した。
- 未信頼プロジェクトの信頼ダイアログをキャンセルし、エラー応答が返ることを確認した。
- `.idea` を持つプロジェクト、ビルドファイルを持つプロジェクト、どちらも持たないディレクトリの3種で開けることを確認した。
- MCP クライアントから `tools/list` で `open_project`、`projectPath`、`readOnlyHint=false` の宣言を確認した。

これにより、plan.md の手動検証サブタスクは実際の完了状態と一致する。トラック状態を完了へ更新する。
