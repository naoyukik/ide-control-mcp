# Evidence Report: タブをピン留めする（実装前調査）

トラック `18-pin-tab_20261221`（Issue #18）に対する `autonomous-researcher` Step 1-4 の実施記録だ。本レポートは [spec.md](./spec.md) と [plan.md](./plan.md) の裏付けとして作成した。

調査日: 2026-12-21。2026-12-23 に U1 の再決定 (ツール構成の分離)、2026-12-24 に U3 の再決定 (実装経路 B への差し替え)、2026-12-25 に経路 B 実装後の `verifyPlugin` 実測結果を反映して改訂した。

## 実施上の前提

- `conductor-new-track` スキルと `autonomous-researcher` スキルは読み込めた。`conductor/workflow.md:118-133` の New Track Workflow に従い、本レポートを Step 4 完了後に作成した。
- Context7 (`personal_context7`) は呼べた。`/jetbrains/intellij-sdk-docs` へピン留め API を問い合わせたが、`FileEditorManager` の選択中エディタ取得の断片しか返らず、ピン留めの一次情報は得られなかった。
- JetBrains Platform API の調査は、Gradle キャッシュ内の IDE 2026.3 の sources.jar（`idea-2026.3-sources.jar`、`com.jetbrains.intellij.idea:idea:2026.3`、ビルド 263.7307.200）を `mise x java@graalvm-community-21.0.2 -- jar xf` で展開して直接読むことで行った。2026-12-24 の U3 再決定に向けた検証では、verifier 用 IDE ディストリビューション（`idea:idea:263.9005.22` の `idea-263.9005.22-win.zip`）から該当クラスのバイトコードを取り出し、`javap -v` で注釈を確認した。
- JetBrains 組み込み MCP のツール一覧は、公式ドキュメント https://www.jetbrains.com/help/idea/mcp-server.html （2026-12-21 取得）で確認した。
- `sequential-thinking` のツールは呼び出していない。各チェックポイントで確定した要点だけを「Sequential Thinking Checkpoints Summary」にまとめた。
- `assets/evidence_report_template.md` と過去トラック `conductor/archive/project-open_20261213/evidence_report.md` の章立てに合わせた。

## 1. Discovery Summary (Step 1)

- 課題: エージェント操作で開いたエディタのタブをピン留めし、作業対象を安定して参照できるようにする。MCP サーバーに `pin_tab` ツールを追加する。
- 要求（Issue #18）:
  - JetBrains MCP に倣い `ProjectPath` を引数に取り、対象プロジェクトを指定する。
  - ピン留めするタブはファイルパスで特定する。
  - ピン留め状態を呼び出し元が確認できるようにする。
  - 対象タブが見つからない場合のエラー応答を定義する。
- 成功条件: `ProjectPath` とファイルパスを指定して対象タブをピン留めできること。対象が存在しない場合に理由が呼び出し元へ伝わること。
- 制約:
  - 4 層 `UI -> App -> Domain <- Infra` を守り、`Domain` は IntelliJ Platform に依存しない（`conductor/code_styleguides/architecture_rules.md:11,27`）。
  - UI スレッドをブロックする処理を実行しない（`architecture_rules.md:35`）。
  - 既存の MCP サーバーの起動・停止の構造を壊さない。
  - 依存の追加や技術スタックの変更はしない。
  - コードは ktfmt `kotlinlang-style` に従う。
- 非スコープ（Issue に書かれていないもの）: タブを閉じる処理、ファイルを開く処理、プロジェクトの開閉、IDE の終了、参照専用ツール（ピン留め状態の一覧取得）。

## 2. Codebase Findings (Step 2)

調査は worktree の実ファイルの読込と grep で行った。

### 類似機能の実装経路（入口から終端まで）

- `src/main/kotlin/com/github/naoyukik/idecontrolmcp/infra/McpServerLifecycleImpl.kt:46-64`: サーバー生成時に `CloseProjectTool(service<IdeProjectCloser>())` と `OpenProjectTool(service<IdeProjectOpener>())` を作り、`server.addTool(name, description, inputSchema, toolAnnotations) { request -> tool.handle(request) }` で登録する。`pin_tab` / `unpin_tab` も同じ箇所へ `addTool` を追加する。
- `src/main/kotlin/com/github/naoyukik/idecontrolmcp/infra/CloseProjectTool.kt:22-58`: 引数 `projectPath` のパース、境界インターフェースの呼び出し、outcome から `CallToolResult` への変換、`errorResult`。ツール名、説明文、`INPUT_SCHEMA`、`TOOL_ANNOTATIONS` は companion object に置く（`:63-98`）。`PinTabTool` / `UnpinTabTool` も同じ構成にする。`OpenProjectTool` も同じ構成だ。
- `src/main/kotlin/com/github/naoyukik/idecontrolmcp/infra/IntelliJProjectOpener.kt:28-46`: バックグラウンドスレッド前提の表明（`ThreadingAssertions.assertBackgroundThread()`、`:29`）、`ProjectManager.getInstance().openProjects` の走査と破棄済み除外（`:40-44`）、`service<ProjectPathMatcher>()` による一致判定（`:45`）。`IntelliJTabPinner` のプロジェクト特定も同じ方法を使う。
- `src/main/resources/META-INF/plugin.xml`: `IdeProjectCloser` と `IdeProjectOpener` の `applicationService` 登録。`testServiceImplementation` にテスト用 Fake を指定する形にならい、`IdeTabPinner` を登録する。

### 再利用できる構成要素

- `src/main/kotlin/com/github/naoyukik/idecontrolmcp/domain/ProjectPath.kt:12-30`: パスの値オブジェクト。空欄を拒否し、`normalized` を持つ。両ツールの `projectPath` 引数でもそのまま使う。
- `src/main/kotlin/com/github/naoyukik/idecontrolmcp/domain/ProjectPathMatcher.kt:8-11` と `infra/ProjectPathMatcherImpl.kt:13-27`: ファイルシステム上の実体による一致判定。開いているプロジェクトの特定に再利用する。
- `src/main/kotlin/com/github/naoyukik/idecontrolmcp/domain/ProjectCloseOutcome.kt:8-22`: 結果を sealed class で表現する型。`ProjectNotFound` が開いているプロジェクト一覧を持つ形をしており、`TabPinOutcome` も同じ形にする。
- `src/test/kotlin/com/github/naoyukik/idecontrolmcp/infra/FakeIdeProjectOpener.kt:13-23`: outcome を固定値で返し、要求を記録するテスト用実装。`FakeIdeTabPinner` も同じ形にする。
- `src/test/kotlin/com/github/naoyukik/idecontrolmcp/infra/OpenProjectToolTest.kt:15-123` と `CloseProjectToolTest.kt:15-123`: 引数の受け渡し、outcome ごとの変換、引数異常、スキーマ宣言を検証するテストの型。`PinTabToolTest` / `UnpinTabToolTest` も同じ形にする。
- `src/test/kotlin/com/github/naoyukik/idecontrolmcp/infra/IntelliJProjectCloserTest.kt:204-240`: `executeOnPooledThread` でバックグラウンドスレッドから呼び出す方法と、`newProject` + `TestProjectManager.openProject` で追加プロジェクトを開く方法。
- `src/test/kotlin/com/github/naoyukik/idecontrolmcp/infra/McpServerLifecycleImplTest.kt:75-98`: 起動したサーバーへ実 HTTP の `tools/list` を投げてツール登録を検証するテスト。`pin_tab` / `unpin_tab` の登録検証を追加する。

### レイヤーと依存方向

- `src/main/kotlin/com/github/naoyukik/idecontrolmcp/domain/` に `com.intellij` の import はない（grep で一致なし）。
- `conductor/code_styleguides/architecture_rules.md:49-54` のパッケージ表にある `domain` と `infra` へ新規ファイルを置く。表の更新は不要だ。
- 既存コードに EDT へ遷移する処理はない（`invokeAndWait` / `invokeLater` / `runInEdt` で grep して本番側は一致なし）。ピン留め操作は EDT を要求するため、本トラックで初めて EDT への遷移を伴う。バックグラウンドスレッドから `ApplicationManager.getApplication().invokeAndWait { ... }` を呼ぶ形にする。

### 影響範囲

- 新規: `domain/IdeTabPinner.kt`、`domain/TabPinOutcome.kt`、`domain/TabFilePath.kt`、`infra/IntelliJTabPinner.kt`、`infra/PinTabTool.kt`、`infra/UnpinTabTool.kt`、テスト用の `FakeIdeTabPinner.kt`、`IntelliJTabPinnerTest.kt`、`PinTabToolTest.kt`、`UnpinTabToolTest.kt`。
- 変更: `infra/McpServerLifecycleImpl.kt`（`addTool` を 2 件追加）、`src/main/resources/META-INF/plugin.xml`（`applicationService` の追加）、`src/test/.../infra/McpServerLifecycleImplTest.kt`（2 ツールの登録検証を追加）。
- ドキュメント: `conductor/product.md` の現状記述。README は更新しない（project-open トラックの U5 と同じ扱い。Issue が README に触れていないため）。
- 影響なし: `services/`、`startup/`、`settings/`、`MyBundle.properties`。ツールの説明文はエージェント向けの英語で、既存ツールと同じくコード内に置く。

## 3. Platform 一次情報の調査結果

出典は `idea-2026.3-sources.jar`（ビルド 263.7307.200）と、2026-12-24 に検証した verifier 用ディストリビューション 263.9005.22 のバイトコードだ。

### ピン留めの API（経路 B、採用）

U3 再決定 (2026-12-24) により、ピン留めと状態確認は `FileEditorManagerEx` と `EditorWindow` の组合せで行う。

- `com/intellij/openapi/fileEditor/ex/FileEditorManagerEx.kt:120`（263.7307.200 sources）: `abstract val windows: Array<EditorWindow>`。すべてのエディタタブグループ (分割エディタの各ウィンドウ) を含む。263.9005.22 のバイトコードでは `public abstract EditorWindow[] getWindows()` で `@NotNull` のみが付く（Internal なし、後述の検証を参照）。
- `com/intellij/openapi/fileEditor/impl/EditorWindow.kt:962-970`（263.7307.200 sources）: `isFileOpen(file): Boolean`、`isFilePinned(file): Boolean`、`setFilePinned(file, pinned)`。いずれも public で `@ApiStatus.Internal` は付かない。**`setFilePinned` は `requireNotNull(getComposite(file)) { "file is not open: $file" }` を持つため、未オープンのファイルで例外となる。`window.isFileOpen(file)` によるガードが必須だ**。ピン状態は `EditorComposite.isPinned`（`EditorComposite.kt:665`）に保持される。
- `windows` 配列がすべてのタブグループを含むため、`windows.filter { it.isFileOpen(file) }.forEach { it.setFilePinned(file, pinned) }` とすれば、開いているすべてのタブグループでピン留めされる (U6 の既定挙動と一致)。操作後の状態は `windows.any { it.isFileOpen(file) && it.isFilePinned(file) }` で実測する。
- 事前判定 (TabNotOpen) には `FileEditorManager.kt:219` の `abstract fun isFileOpen(file: VirtualFile): Boolean` を使う。公開 API で `@ApiStatus.Internal` が付かず、EDT の要求もない。

### ピン留めの API（経路 A、不採用の記録）

- `com/intellij/openapi/fileEditor/FileEditorManager.kt:461-471`: `open fun hasPinnedEditorTab(file: VirtualFile): Boolean`。`com/intellij/openapi/fileEditor/FileEditorManager.kt:473-482`: `open fun setPinnedEditorTab(file: VirtualFile, pinned: Boolean) { }`。両方とも `@ApiStatus.Internal` と `@RequiresEdt(generateAssertion = false /* IJPL-115548 */)` が付く。263.9005.22 のバイトコードでも `RuntimeInvisibleAnnotations` に `ApiStatus$Internal` と `RequiresEdt` が残る (後述)。U3 当初決定 (2026-12-21) はこの 2 メソッドの使用を許容するものだったが、verifyPlugin の失敗環境 (IU-263.9005.x) で Internal API 使用として報告されるため、再決定で不採用とした。
- 参考として、`FileEditorManagerImpl.setPinnedEditorTab`（`FileEditorManagerImpl.kt:741-747`）は内部で `windows.forEach { if (window.isFileOpen(file)) window.setFilePinned(file, pinned) }` を呼ぶ。経路 A の内部実装そのものが経路 B と同じ処理であり、経路 B は Internal アノテーションの付かない同一処理を直接呼ぶ形に相当する。

### 263.9005.22 (verifier ビルド) でのバイトコード検証 (2026-12-24)

verifyPlugin が使用する IDE 2026.3 ディストリビューション `idea-263.9005.22-win.zip`（Gradle キャッシュ `idea:idea:263.9005.22`）を展開し、次のクラスを取り出して `javap -v` でアノテーションを確認した。

- `FileEditorManager.class` は `lib/intellij.platform.analysis.jar`、`EditorWindow.class` と `FileEditorManagerEx.class` は `lib/intellij.platform.ide.impl.jar` に格納されている。

| API | パッケージ | javap の結果 | @ApiStatus.Internal |
| --- | --- | --- | --- |
| `FileEditorManager.setPinnedEditorTab` | openapi | `RuntimeInvisibleAnnotations: ApiStatus$Internal` + `RequiresEdt(generateAssertion=false)` | **あり** |
| `FileEditorManager.hasPinnedEditorTab` | openapi | 同上 | **あり** |
| `FileEditorManagerEx.windows` (`getWindows()`) | ex | `public abstract`、`@NotNull` のみ | **なし** |
| `EditorWindow.setFilePinned` / `isFilePinned` / `isFileOpen` | impl | `public final`、`@NotNull` (パラメータ) のみ | **なし** |

- `EditorWindow` の Kotlin メタデータで `@ApiStatus.Internal` が付くのは `tabbedPane` フィールド等であり、ピン留め 3 メソッドには付かない。
- この差が経路 A 不採用・経路 B 採用の決定的根拠だ。経路 B は 263.9005.22 で Internal API を一切使わない。
- 注意: バイトコード検証に使ったローカルキャッシュの verifier ディストリビューションは 263.9005.22 だが、実装後の `CI=true ./gradlew verifyPlugin` は共有情報どおり IU-263.9005.84 に対して実行し、Internal API 使用がないことを実測した (後節「実装後の verifyPlugin 再実行」)。

### 対象の解決に使う API

- `com/intellij/openapi/vfs/LocalFileSystem.java:72`: `public @Nullable VirtualFile findFileByNioFile(@NotNull Path file)`。公開 API で、`Path` から `VirtualFile` を解決する。ファイルが存在しない場合は `null` を返す。
- プロジェクトの特定は既存の `ProjectPathMatcher` と `ProjectManager.getInstance().openProjects` の組み合わせで行う。`IntelliJProjectOpener.kt:40-45` と同じ方法だ。
- `filePath` の絶対・相対の判定は `java.nio.file.Path.isAbsolute` で行い、相対パスは `projectPath` のルートで `resolve` する。追加の依存は不要だ。

### スレッドの制約

- ピン留め操作 (`EditorWindow.setFilePinned`) は UI 操作 (`EditorWindow.kt:979-983` のタブレイアウト更新と `filePinStateChanged` イベント発火) を伴うため、EDT で実行する。MCP ツールハンドラーはバックグラウンドスレッドで動作するため、`ApplicationManager.getApplication().invokeAndWait { ... }` の 1 つの EDT ブロックで `windows` の走査・`setFilePinned` の実行・状態の実測をまとめて行う。`invokeAndWait` はバックグラウンドスレッドからは正当な呼び出しだ。操作後の状態の実測も同じ EDT ブロック内で行い、状態の読み取りと書き込みの間に UI 操作が入らないようにする。

### テスト環境での実証の手掛かり

- `IntelliJProjectCloserTest.kt:204-212` の `executeOnPooledThread` でバックグラウンドスレッドから境界インターフェースを呼ぶ方法はそのまま使える。
- テストでエディタを開くには `FileEditorManager.getInstance(project).openFile(file, ...)` を EDT 上で呼ぶ。テストフレームワークの `EdtTestUtil.runInEdtAndWait { ... }` を使う想定だ。Phase 2 の red で確認する。
- **テスト環境の `TestEditorManagerImpl` は `windows` が空配列を返す**。経路 B では `windows` の走査が空振りし、操作後の状態の実測 (`windows.any { ... }`) は `false` のままになる。つまり、ピン留めが実際に行われたこと (実測 `pinned = true`) は自動テストでは検証できず、実機 IDE での手動確認が必要だ。Phase 2 のテストはこの制約を前提に組み、Phase 4 の手動検証でピン表示を目視確認する。

### 実装後の verifyPlugin 再実行 (2026-12-25)

経路 B の実装に対して `CI=true ./gradlew verifyPlugin` を再実行した。検証対象は `com.github.naoyukik.idecontrolmcp:0.1.0`  against `IU-263.9005.84` だ。

- 判定: `Compatible. 1 usage of deprecated API. 1 usage of experimental API`。**`INTERNAL_API_USAGES` は 0 件**、`Internal API usage` の報告なし。
- 残る 2 件は本トラックとは無関係の既存使用だ。Deprecated は `com.intellij.DynamicBundle.<init>(String)` (`com.github.naoyukik.idecontrolmcp.MyBundle.<init>`)、Experimental は `com.intellij.openapi.application.CoroutinesKt.writeIntentReadAction` (`IntelliJProjectCloser.close.closed$1.invokeSuspend`) によるもの。
- `build.gradle.kts` の `failureLevel` 変更と `ignoredProblemsFile` による除外は行っていない。判定は既定設定のまま得た。
- レポート: `build/reports/pluginVerifier/IU-263.9005.84/plugins/com.github.naoyukik.idecontrolmcp/0.1.0/verification-verdict.txt`。

### 未確認の点

- `BasePlatformTestCase` のバックグラウンドスレッドから `invokeAndWait` を呼んだとき、テスト環境の EDT が正しく応答するかは Phase 2 のテストで確認済みだ。
- IU-263.9005.84 のバイトコードそのものは未確認 (ローカルには 263.9005.22 のみ) だが、同 IDE に対する `verifyPlugin` で Internal API 使用が消えたことを実測した。
- テスト環境で `FileEditorManager.openFile` を呼んだときの `TestEditorManagerImpl.isFileOpen` の戻り値は Phase 2 のテストで true を確認済みだ。

## 4. 参照実装の調査

Issue は「JetBrains MCP の実装を参考に」「JetBrains MCP に倣い `ProjectPath` を引数に取る」と書いている。

- IntelliJ 同梱の MCP サーバー（MCP Server プラグイン、2025.2 以降バンドル）にタブをピン留めするツールはない。公式ドキュメント https://www.jetbrains.com/help/idea/mcp-server.html （2026-12-21 取得）の全ツール一覧に pin に相当するツールはなく、`intellij-community` の `plugins/mcp-server` 配下を `gh api search/code` で検索しても一致しなかった。Issue の「JetBrains MCP の実装を参考に」は、`ProjectPath` 引数の慣習とファイルパスによる対象特定を指すと解釈する。
- 同梱 MCP サーバーの `projectPath` の規約: 公式ドキュメントの各ツールの説明は「The project path. Always provide this value if known to reduce ambiguous calls.」という文言だ。JetBrains 製 DevKit にも `plugins/devkit/intellij.devkit.mcp.inspections/src/com/intellij/devkit/mcp/inspections/McpToolProjectPathParameterInspection.kt` があり、MCP ツールの `projectPath` 引数を検査している。既存の `close_project` と `open_project` がこの規約に倣っているため、両ツールとも引数名 `projectPath` を使う。
- 同梱 MCP サーバーの `filePath` 系引数の規約: `open_file_in_editor` 等は「filePath: Path relative to the project root. The file path can be absolute or relative to the project root.」を宣言する。U2 の決定（絶対パスとプロジェクト相対の両方を許容）はこの慣習と一致する。
- **経路 B の参照実装 (2026-12-24 追記)**: 同一開発者によるローカルリポジトリ `Z:/projects/intellij-plugin-tab-manager-ex` の `TabPinningService.kt`（`com.github.naoyukik.ijtabmanagerex.application`）が経路 B と同じ構成 (`FileEditorManagerEx.getInstanceEx(project).windows` + `EditorWindow.fileList` + `EditorWindow.setFilePinned`) を使う。`@Service(Service.Level.PROJECT)` で `@RequiresEdt` の `pinAllOpenFiles` / `unpinAll` を持ち、ピン状態は自前で保持せず `EditorComposite.isPinned` に委ねる。このリポジトリはコード全体で `@ApiStatus.Internal` / `@Deprecated` / `@Experimental` の使用がなく、`build.gradle.kts` に `failureLevel` の変更も `ignoredProblemsFile` も設定せず、`verifierVersionSince=2024.3.6` / `verifierVersionUntil=2026.2.3` の範囲で IU-243.26574.91 と IU-262.10968.63 の pluginVerifier 判定がともに Compatible だ。ただしこの検証範囲は 263.x を含まない。本トラックの採用判断は 263.9005.22 のバイトコード検証 (第 3 節) に基づくものであり、この実績は補助根拠だ。
- `open_file_in_editor` 相当のツールが本プラグインにはまだないため、「ファイルが存在するがタブが開いていない」エラーの応答文は、ファイルを開く手段として IDE UI または将来的なツールを示す文言にする。

## 5. Clarifying Questions (Step 3) と未解決事項

`conductor/workflow.md:129-133` は未解決の質問が残っている間は Step 4 へ進まないよう求めている。2026-12-21 に 6 件を HQ へ質問し回答を得た。2026-12-23 に U1 を、2026-12-24 に U3 を再質問し、再決定を得た。

### Unresolved（未解決事項）

状態: 解決済み。未解決事項なし。

1. **U1 ツールの操作範囲**。
   - 当初決定 (2026-12-21): `pinned` 引数（boolean、省略時 `true`）でピン留めと解除の両方に対応する 1 ツール `pin_tab` とする。選択肢として「ピン留め専用 (解除は別トラック)」と「トグル方式」も提示した。トグルはエージェントが現在状態を知らないと結果を予測できないため不採用とした。統合の利点は、1 ツールでピン留めと解除を完結でき、解除を別トラックへ先送りしないこと、呼び出し元が `pinned` で意図を明示できること、参照ツールを増やさない U4 の方針と一致することだった。
   - 再決定 (2026-12-23): `pin_tab`（ピン留め専用、`pinned` 引数なし）と `unpin_tab`（ピン留め解除専用）の 2 つの独立したツールへ分離する。HQ が設計レビューで統合案のデメリットを指摘し、分離を決定した。
   - 分離の理由:
     - 一ツール一義: 1 つのツールが 1 つの操作だけを担うことで、責務が明確になる。
     - ツール名の探索性: ツール名だけで操作範囲が伝わる。統合案では `pin_tab` という名前で解除も行うため、名前と操作範囲が不一致だった。説明文で補えるが、エージェントがツール一覧から操作を選ぶ場面では名前の自己説明性が効く。
     - ツール単位での権限制御: 将来、ピン留めだけを許可し解除を禁止する運用 (またはその逆) をツール単位でかけられる。
     - 監査性: 呼び出しログ上で `pin_tab` と `unpin_tab` が別のツールとして記録され、操作の意図がログから直接読める。
   - 統合案で挙げていたデメリット (再決定の背景として記録する):
     - ツール名 `pin_tab` のまま解除も行うため、名前だけでは操作範囲が伝わらない。
     - スキーマに boolean が 1 つ増え、真偽値以外を渡した場合の引数検証が必要になる。
   - 分離案のデメリット (受容する):
     - ツール定義、ハンドラー、テスト、登録検証が 2 組必要になる。引数パースと outcome 変換はほぼ同一のため、Phase 3 のリファクタリングで共通化する。
     - ツール一覧が 1 件増える。ただし本プラグインはツール数が少なく、説明文の重複による負荷は小さい。
   - Domain への影響: `IdeTabPinner` の境界は 1 組のまま `pin(projectPath, filePath, pinned: Boolean)` を保つ。ピン留めと解除は対称の同一処理であり、Domain 境界を 2 組に分ける重複に価値がないためだ。「一ツール一義」は MCP ツール層 (`PinTabTool` が true 固定、`UnpinTabTool` が false 固定) で実現する。
2. **U2 ファイルパスの形式**。決定 (2026-12-21、維持): `filePath` は絶対パスとプロジェクトルート相対パスの両方を許容する。相対パスは `projectPath` と連結して解決する。引数の説明文に両形式を明記する。
3. **U3 Internal API の使用**。
   - 当初決定 (2026-12-21): `FileEditorManager.setPinnedEditorTab` / `hasPinnedEditorTab` (経路 A) の使用を許容する。`@ApiStatus.Internal` 付きだが、JetBrains 自身の UI 実装も同じ内部構造を使っており、`verifyPlugin` の警告有無は実装時に確認する前提だった。
   - 再決定 (2026-12-24): **経路 B (`FileEditorManagerEx.getInstanceEx(project).windows` + `EditorWindow.setFilePinned` / `isFilePinned`) へ差し替えて確定した**。
   - 差し替えの経緯: 当初 Internal API 許容 (2026-12-21) → IntelliJ Platform SDK の `@ApiStatus.Internal` 使用禁止規約と、`verifyPlugin` が IU-263.9005.x でこれを `INTERNAL_API_USAGES` として報告する失敗の確認 (2026-12-24) → 参照実装 `intellij-plugin-tab-manager-ex` と同じ経路 B へ変更。
   - 差し替えの理由:
     - IntelliJ Platform SDK の規約は `@ApiStatus.Internal` 付き API のプラグインからの使用を認めず、Plugin Verifier はこれを `INTERNAL_API_USAGES` として報告する。263.9005.22 (verifier ビルド) のバイトコード検証で、経路 A の 2 メソッドは `@ApiStatus.Internal` が付いたままであり、経路 B を構成する `FileEditorManagerEx.windows` と `EditorWindow` の 3 メソッドはいずれも Internal が付かない (第 3 節の比較表)。
     - 経路 A の内部実装 (`FileEditorManagerImpl.setPinnedEditorTab`) は経路 B と同じ処理 (`windows` の走査と `setFilePinned`) を行うため、経路 B は機能を変えずに Internal アノテーションを回避できる。
     - 参照実装 `intellij-plugin-tab-manager-ex` が同じ構成で IU-243 / IU-262 で Compatible 判定を得ている。
     - `failureLevel` の変更や `ignoredProblemsFile` による除外は行わず、API 差し替えで根本解消した。経路 B 実装後の `CI=true ./gradlew verifyPlugin` (IU-263.9005.84) で `INTERNAL_API_USAGES` が消え `Compatible` となることを確認した。
   - 維持される要件: `FileEditorManager.isFileOpen` による事前判定 (TabNotOpen)、単一の EDT ブロック、U6 の全タブグループ対象、U4 の応答に操作後の状態を含める運用は、経路 B でもそのまま成立する。
4. **U4 ピン留め状態の確認手段**。決定 (2026-12-21、維持): 両ツールの応答に操作後の状態と対象パスを含める。参照専用ツールは追加しない。
5. **U5 エラー応答の分類**。決定 (2026-12-21、維持): プロジェクト未発見 / ファイルが存在しない / ファイルは存在するがエディタで開いていない、の 3 種を区別する。呼び出し元の次の行動が変わるためだ。
6. **U6 分割エディタの扱い**。決定 (2026-12-21、維持): Platform API の既定挙動に従い、開いているすべてのタブグループを対象とする。独自の選択ロジックを入れない。

## 6. Architecture Options (Step 4)

評価軸は、規約（`architecture_rules.md`）への適合、テストで検証できる範囲、変更ファイル数の 3 つだ。

### Option A: Minimal Changes

- 変更対象: `infra/McpServerLifecycleImpl.kt` のみ。ツールハンドラーのクロージャが `ProjectManager`、`LocalFileSystem`、`FileEditorManagerEx` を直接呼ぶ。
- 長所: 変更ファイルが最少。
- 短所とリスク: SDK の型と IntelliJ Platform API の呼び出しがライフサイクル管理のクラスに混ざる。結果が文字列だけで、失敗の種類ごとのテストが実 IDE 環境に依存する。`architecture_rules.md:23`（Infra は Domain のインターフェースを実現する）に反する。
- 検証: 実 HTTP での呼び出しのみ。

### Option B: Clean Architecture（`close_project` / `open_project` と同じ構成）

- 変更対象: Domain に `IdeTabPinner`（インターフェース）、`TabPinOutcome`（sealed class）、`TabFilePath`（値オブジェクト）。Infra に `IntelliJTabPinner`（Platform API の呼び出し、経路 B）、`PinTabTool`（ピン留め専用ハンドラー）、`UnpinTabTool`（解除専用ハンドラー）。`McpServerLifecycleImpl` へ `addTool` を 2 件追加。`plugin.xml` へ `applicationService` を追加。テスト用に `FakeIdeTabPinner`。
- 長所: 既存の 2 ツールと同じ構成で、依存方向と差し替えのパターンに合う。`PinTabTool` / `UnpinTabTool` の変換を Fake ですべての outcome について検証できる。Domain 境界と結果モデルは 1 組で済み、2 ツールが共用する。
- 短所とリスク: ファイル数が最多。`plugin.xml` への登録忘れのリスクがある。両ハンドラーの引数パースと変換が重複しやすく、リファクタリングでの共通化が必要だ。
- 検証: `PinTabToolTest` と `UnpinTabToolTest` で変換を全網羅。`IntelliJTabPinnerTest` でピン留め、解除、各エラーを検証。`McpServerLifecycleImplTest` で 2 ツールの `tools/list` を確認。

### Option C: Pragmatic Balance

- 変更対象: Domain に `TabPinOutcome` だけを置く。`PinTabTool` / `UnpinTabTool` が Platform API を直接呼ぶ。`IdeTabPinner` は作らない。
- 長所: B より 2 ファイル少ない。
- 短所とリスク: 差し替えの境界がないため、3 種のエラーの変換を Fake で再現できない。ツールの変換クラスが Platform API に直接結合する。
- 検証: 正常系だけを自動検証し、3 種のエラーは実 IDE での手動検証になる。

### 採用案

Option B を採用する。既存の 2 ツールと同じ構成のため規約への適合が確認済みで、Issue のタスク「対象タブが見つからない場合のエラー応答を定義する」を Fake による変換テストで検証できる。A と C はこの検証ができない。2026-12-21 の HQ 承認で B の方針と U1〜U6 を確定し、2026-12-23 の U1 再決定で `PinTabTool` / `UnpinTabTool` の 2 ハンドラー構成へ、2026-12-24 の U3 再決定で `IntelliJTabPinner` の Platform API 経路を経路 B へ改訂した。

## 7. 期待される挙動 (Expected Behavior)

- 引数異常: `projectPath` または `filePath` が欠けている、空欄、文字列以外の場合、何もせず `isError = true` の応答を返す。`IdeTabPinner` を呼ばない。両ツールに `pinned` 引数はない。
- プロジェクト未発見: `projectPath` が開いているプロジェクトと一致しない場合、`isError = true` の応答を返す。応答には対象パスと開いているプロジェクトの一覧を含める。
- ファイル不在: 解決した `filePath` がファイルシステム上に存在しない場合（またはディレクトリの場合）、`isError = true` の応答を返す。応答には解決後のパスを含める。
- タブ未オープン: ファイルは存在するがエディタで開いていない場合、`isError = true` の応答を返す。応答にはファイルを開いてから再度呼ぶ旨の次の行動を含める。
- 正常系 (pin_tab): 対象タブをピン留めし、`isError = false` の応答を返す。応答には対象ファイルパスと pinned 状態を含める。状態は操作後の `windows` の実測 (`any { isFileOpen && isFilePinned }`) とする。
- 正常系 (unpin_tab): 対象タブのピン留めを解除し、`isError = false` の応答を返す。応答には対象ファイルパスと unpinned 状態を含める。状態は同じく実測値とする。
- 分割エディタ: 同じファイルが複数のタブグループで開いている場合、すべてのタブグループを対象とする。
- 登録: `pin_tab` と `unpin_tab` はサーバー起動時に登録され、`tools/list` に表示される。両ツールの `readOnlyHint` は `false` だ。

## 8. Sequential Thinking Checkpoints Summary

1. Step 1 完了時: Issue の 4 つのタスクを、引数の指定 (`ProjectPath` とファイルパス)、ピン留め処理、状態の確認手段、対象不在時のエラー応答として言い換えた。ツールの操作範囲（ピン専用か解除込みか）とパス形式は人間の決定が必要な事項とした。
2. Step 2 開始前: 既存の 2 ツールの経路、Domain の依存方向、Platform のピン留め API の 3 視点で調べることを決めた。Context7 で一次情報が得られなかったため、sources.jar を直接読む方法に切り替えた。
3. Step 2 中間: 経路 A の `setPinnedEditorTab` が開いていないファイルを黙って無視することを確認し、エラー応答のための `isFileOpen` 事前判定が必要だと特定した。EDT 要求から EDT への遷移 (invokeAndWait) が必要だと特定した。
4. Step 3 開始前: コードと Platform ソースを読めば確定できる事項 (API の選択、VirtualFile の解決、EDT 処理) は調査で解消した。人間にしか決められない事項を U1 から U6 の 6 件に絞った。
5. Step 4 開始前: 3 案を規約への適合、テストで検証できる範囲、変更ファイル数で比較し、Option B を推奨した。U1 から U6 の回答により仕様が確定したため、Phase 構成を `close_project` / `open_project` と同じ 4 Phase (Domain → Infra 実装 → ツール登録 → 文書更新) に決めた。
6. U1 再決定 (2026-12-23): 設計レビューで統合案の「ツール名と操作範囲の不一致」「ツール単位の権限制御と監査性」が指摘され、`pin_tab` / `unpin_tab` の分離へ改訂した。Domain 境界は対称の同一処理のため 1 組を維持し、分離は MCP ツール層に閉じた。Phase 1 と Phase 2 は影響を受けず、Phase 3 を 2 ハンドラー構成へ書き換えた。
7. U3 再決定 (2026-12-24): 参照実装 `intellij-plugin-tab-manager-ex` の調査と verifier ビルド 263.9005.22 のバイトコード検証により、経路 A (Internal 付き) と経路 B (Internal なし) の決定的差を確認し、経路 B へ差し替えた。Domain 境界・`TabPinOutcome`・エラー分類は不変で、`IntelliJTabPinner` の EDT ブロックの実装だけが変わる。テスト環境では `windows` が空配列のためピン状態の実測が自動検証できず、実機手動検証へ移す点を Phase 2 と Phase 4 へ反映した。

## 9. Evidence and Alignment

### Source URLs

- https://www.jetbrains.com/help/idea/mcp-server.html （2026-12-21 取得。組み込み MCP サーバーの全ツール一覧、`projectPath` と `filePath` 引数の慣習）
- https://github.com/JetBrains/intellij-community の `plugins/devkit/intellij.devkit.mcp.inspections/.../McpToolProjectPathParameterInspection.kt` （`gh api search/code` の一致。MCP ツールの `projectPath` 引数パターンが公式に検査対象である裏付け）
- https://github.com/JetBrains/mcp-jetbrains （2026-12-21 取得。非推奨公告。本体機能は 2025.2 以降 IDE に組み込み）

### ローカルの一次情報

- `idea-2026.3-sources.jar`（ビルド 263.7307.200）内 `com/intellij/openapi/fileEditor/FileEditorManager.kt`、`com/intellij/openapi/fileEditor/ex/FileEditorManagerEx.kt`、`com/intellij/openapi/fileEditor/impl/FileEditorManagerImpl.kt`、`com/intellij/openapi/fileEditor/impl/EditorWindow.kt`、`com/intellij/openapi/fileEditor/impl/EditorComposite.kt`、`com/intellij/openapi/fileEditor/impl/tabActions/CloseTab.kt`、`com/intellij/openapi/vfs/LocalFileSystem.java`
- verifier 用 IDE ディストリビューション `idea-263.9005.22-win.zip`（Gradle キャッシュ `idea:idea:263.9005.22`）。`lib/intellij.platform.analysis.jar` 内 `FileEditorManager.class`、`lib/intellij.platform.ide.impl.jar` 内 `EditorWindow.class` / `FileEditorManagerEx.class` を `javap -v` で検証した (2026-12-24)。
- 参照実装リポジトリ `Z:/projects/intellij-plugin-tab-manager-ex` の `src/main/kotlin/com/github/naoyukik/ijtabmanagerex/application/TabPinningService.kt`、`build.gradle.kts`、`gradle.properties` (2026-12-24 読取)。
- 展開に使ったコマンド: `mise x java@graalvm-community-21.0.2 -- jar xf` (jar は Gradle キャッシュ `Z:/.gradle/caches/modules-2/files-2.1/com.jetbrains.intellij.idea/idea/2026.3/868edcc08f0abc4cfae0f6b300d8ca3d6bf79c4a/idea-2026.3-sources.jar` から一時ディレクトリへコピーのうえ展開)

### Key Findings

- 経路 B の構成要素: `FileEditorManagerEx.getInstanceEx(project).windows` ですべてのタブグループを取得し、各 `EditorWindow` で `isFileOpen(file)` をガードに `setFilePinned(file, pinned)` を呼ぶ。状態は `EditorComposite.isPinned` に保持され、`windows.any { isFileOpen && isFilePinned }` で実測する。
- 263.9005.22 のバイトコード検証で、経路 B を構成する API には `@ApiStatus.Internal` が付かないこと、経路 A の `FileEditorManager.setPinnedEditorTab` / `hasPinnedEditorTab` には付いたままであることを確認した。この差が API 選択の決定的根拠だ。
- `EditorWindow.setFilePinned` は `requireNotNull(getComposite(file))` を持つため、未オープンファイルで例外となる。`window.isFileOpen` ガードが必須だ。
- `windows` 配列がすべてのタブグループを含むため、経路 B は U6 の全グループ対象を自然に実現する。
- パスから `VirtualFile` への解決は公開 API の `LocalFileSystem.findFileByNioFile(Path)` で行える。
- 組み込み MCP に pin/unpin 系のツールは存在しない。`projectPath` 引数の慣習と `filePath` (絶対またはプロジェクト相対) の慣習に倣って本プラグイン独自のツールとして設計する。`pin_tab` / `unpin_tab` の 2 ツール構成も本プラグイン独自の設計であり、公式 MCP に対応する先例はない。

### Local Constraint Alignment

- `architecture_rules.md`: 新規ファイルは `domain` と `infra` に置く。`Domain` は `com.intellij.*` を import しない。`IntelliJTabPinner` はバックグラウンドスレッドから呼び、ピン留め操作の箇所だけで EDT へ遷移する (`invokeAndWait`)。UI スレッドを長時間ブロックする処理は書かない。
- `conductor/tech-stack.md`: 依存の追加と変更はない。更新は不要だ。
- `conductor/product-guidelines.md`: ツールの説明文と応答文は英語で、エラーメッセージには事象と利用者が取れる次の行動を書く。

### Potential Regressions

- `McpServerLifecycleImpl.start()` に `addTool` を 2 件 (`pin_tab`、`unpin_tab`) 追加する。既存ツールの登録と起動・停止の処理は変えない。
- `plugin.xml` に `applicationService` を 1 件追加する。既存のサービスの解決には影響しない。
- `McpServerLifecycleImplTest` の `tools/list` 検証は、既存ツールの `readOnlyHint = false` の正規表現検証と同じ方法を両ツールにも適用する。既存の検証は影響を受けない。

### Residual Risks / Unknowns

- `FileEditorManagerEx` (ex パッケージ) と `EditorWindow` (impl パッケージ) は、アノテーション上は公開でもパッケージ配置上は内部層に属する。JetBrains が将来のバージョンでこれらへ `@ApiStatus.Internal` を付与する、またはシグネチャを変更する可能性は経路 A と同様に残る。経路 A との実質的な差は「現行 verifier (263.9005.x) が Internal API 使用として報告するか否か」だ。U3 再決定によりこの方針を受諾した。
- IU-263.9005.84 そのもののバイトコードは未確認 (ローカルの verifier ディストリビューションは 263.9005.22) だが、同 IDE に対する `CI=true ./gradlew verifyPlugin` で `INTERNAL_API_USAGES` が出ず `Compatible` となることを確認済みだ。将来バージョンで経路 B の API へ `@ApiStatus.Internal` が付くリスクは残る。
- テスト環境の `TestEditorManagerImpl` は `windows` が空配列を返す。経路 B では `windows` の走査が空振りし、操作後の状態の実測は `false` のままになる。ピン留めが実際に行われたこと (実測 `pinned = true`) とタブへのピン表示は、実機 IDE での手動目視確認が必要だ (Phase 4)。
- `BasePlatformTestCase` のバックグラウンドスレッドから `invokeAndWait` を呼んだときの挙動は未確認。Phase 2 の red で確認する。動作しない場合は、テストは `EdtTestUtil.runInEdtAndWait` で囲んだ呼び出しに読み替え、実装側の `invokeAndWait` は実機手動検証で確認する。
- 分割エディタでの複数グループ同時ピン留めは、`BasePlatformTestCase` で分割を作成する手間を考慮し、自動テストでは単一グループの検証とし、複数グループは実機手動検証で確認する。
- macOS (APFS) での動作は、`conductor/product.md:9` が示す既存の未検証項目と同じく、本トラックでも検証しない。
- 2 ツール構成によりハンドラーとテストが 2 組になる。引数パースと outcome 変換の重複は Phase 3 のリファクタリングで共通化する。共通化の形 (共通関数かハンドラー基盤か) は実装時に既存 2 ツールとのバランスを見て判断する。

## 10. 完了後の conductor の手順

本トラックでは `conductor/workflow.md` の標準手順（Standard Task Workflow と Phase Completion Verification and Checkpointing Protocol）に従い、Phase ごとのコミット、`git notes` による検証レポートの付与、`plan.md` への `[checkpoint: <sha>]` 記録を行う。

1. `git status` で変更を確認し、`plan.md` の各タスクの内容と照合する。
2. `plan.md` のタスクを `[x]` に更新する。Phase ごとにコミットを作成し、`plan.md` のタスクへコミットハッシュの先頭 7 文字を記録する。コミットメッセージの案は `plan.md` の各 Phase に記した。
3. Phase ごとに `conductor/workflow.md` の「Phase Completion Verification and Checkpointing Protocol」に従い、検証レポートを `git notes` で対象コミットへ付与し、`plan.md` の Phase 見出しに `[checkpoint: <sha>]` を記録する。手動検証の項目は `plan.md` の「手動検証計画」を参照する。
4. `metadata.json` の `status` を更新する。
5. トラック完了後は `conductor/workflow.md` の「Track Archival」に従い `conductor/archive/` へ移動する。

実施状況 (2026-12-25): 本トラックの実装と自動検証は完了し、Phase ごとのコミット、`git notes` による検証レポートの付与、`plan.md` への `[checkpoint: <sha>]` 記録、`metadata.json` の `status: completed` と `updatedAt` 更新を実施した。ブランチ `18-pin-tab` は push 済みで Draft PR #53 を作成済みだ。**実機 IDE による手動検証はユーザーが実施し、`pin_tab` と `unpin_tab` の成功を確認した (第 12 節)。計画の他の手動検証項目は未確認・保留中だ**。PR #53 の Ready 化・merge、トラックのアーカイブは行わない。

2026-12-27: Issue #52 による標準手順への統一に合わせ、本節と `plan.md` の記述を `conductor/workflow.md` 準拠へ整えた。

## 11. 未実施チェック項目の扱い

`plan.md` のうち次 2 項目は `[ ]` のままとし、虚偽の完了記録を避ける。

- Phase 1: `CI=true ./gradlew test --tests "com.github.naoyukik.idecontrolmcp.domain.*"` を実行し、テストが失敗することを確認する
  - 本 worktree ではドメインモデルとテストが中断前セッションで作成済みであり、本セッションで red の失敗出力を再現しなかった。green (`check` 通過) と `Domain` の依存方向確認は実施済みだ。
- Phase 2: `CI=true ./gradlew test --tests "com.github.naoyukik.idecontrolmcp.infra.IntelliJTabPinnerTest"` を実行し、テストが失敗することを確認する
  - 経路 B と経路 A は `TestEditorManagerImpl` の `windows` 空配列制約により単体テストの結果が同一 (`pinned = false`) となり、API 差し替えを単体テストの red で観測できない。red の根拠は経路 A の `@ApiStatus.Internal` 使用を `verifyPlugin` が `INTERNAL_API_USAGES` として報告する失敗 (第 5 節 U3、2026-12-24) であり、経路 B で同警告が消え `Compatible` となることを 2026-12-25 に実測した。

## 12. Manual Verification Record

- 日付: 2026-12-25
- 実施者: ユーザー (エージェントによる実行ではない)
- 結果: `pin_tab` と `unpin_tab` の実機操作が成功。ユーザー報告の原文は「pinもunpinもできた」。
- 対象 Issue: Issue #18「feat: タブをピン留めする」および Issue #19「feat: タブのピン留めを解除する」。`unpin_tab` により Issue #19 の要件も満たす。
- 確認済みの範囲: 実機 IDE での `pin_tab` によるピン留めと `unpin_tab` によるピン留め解除。テスト環境の `TestEditorManagerImpl` が `windows` 空配列のため自動テストで検証できなかった `pinned = true` の実測に相当する事項が、実機で確認された。
- 未確認の項目: 提示した 8 項目のうち、ユーザーから明示的に確認されたのは上記の pin / unpin 成功のみだ。次は未確認として扱い、確認済みとは記録しない。
  - `tools/list` における 2 ツールの登録宣言 (`projectPath` / `filePath` 必須、`readOnlyHint=false`、`pinned` 引数なし)
  - `filePath` をプロジェクト相対パスで指定した場合の動作
  - `ProjectNotFound` / `FileNotFound` / `TabNotOpen` の 3 種のエラー応答
  - 分割エディタの複数タブグループを同時にピン留めする挙動 (U6)
  - 操作中の IDE UI 応答性
  - 応答テキストに含まれる解決後パスと実測状態の文言
- 記録の扱い: 未確認項目は完了とせず、`plan.md` の手動検証項目は確認できた範囲を注記したうえで未チェックのままとする。本記録の追記では、既存の Phase コミットに対する `git notes` の付与と Phase 見出しへの checkpoint 追記は行わず、単一の `docs` コミットとした。
