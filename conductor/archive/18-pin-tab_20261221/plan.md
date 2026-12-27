# 実装計画: タブをピン留めする

Issue #18 および [spec.md](./spec.md) に基づく実装計画である。各タスクは `conductor/workflow.md` の Standard Task Workflow（red / green / refactor の TDD）に従う。U2 から U6 は 2026-12-21 の人間の承認により確定した。U1 は 2026-12-23 の人間の再決定により `pin_tab` / `unpin_tab` の 2 ツール構成へ、U3 は 2026-12-24 の人間の再決定により経路 B (`FileEditorManagerEx.getInstanceEx(project).windows` + `EditorWindow.setFilePinned` / `isFilePinned`) へ変更した。確定内容と根拠は [evidence_report.md](./evidence_report.md) に記録する。未解決事項は残っていない。

コミット、`git notes` の付与、`plan.md` へのコミットハッシュと `[checkpoint: <sha>]` の記録は `conductor/workflow.md` の標準手順に従う。完了後の手順の詳細は `evidence_report.md` の「完了後の conductor の手順」に記す。

## アーキテクチャ設計

既存の 4 層（`UI -> App -> Domain <- Infra`）を維持し、レイヤーごとの変更点は次のとおり。構成は既存の `close_project` と `open_project` と一致させる。

- `Domain`（新規ファイル 3 件）:
  - `TabFilePath`: ピン留め対象ファイルパスの値オブジェクト。空欄を拒否する。絶対・相対の判定と解決は `Infra` 側で行うため、本クラスは文字列の保持と空欄検証のみとする。
  - `IdeTabPinner`: ピン留め処理の境界インターフェース。`pin(projectPath: ProjectPath, filePath: TabFilePath, pinned: Boolean): TabPinOutcome` を定義する。IntelliJ Platform への依存は `Infra` 実装に隔離する。ピン留めと解除は対称の同一処理のため、境界は 1 組とし `pin` / `unpin` の 2 インターフェースへ分けない。「一ツール一義」は MCP ツール層 (`PinTabTool` / `UnpinTabTool`) で実現する。
  - `TabPinOutcome`: ピン留め結果の sealed model。`Pinned(filePath, pinned)`、`ProjectNotFound(projectPath, openProjectPaths)`、`FileNotFound(filePath)`、`TabNotOpen(filePath)` の 4 状態とする。両ツールで共用する。
- `Infra`（新規ファイル 3 件、変更 2 件）:
  - `IntelliJTabPinner`: `IdeTabPinner` の実装。バックグラウンドスレッド前提とする。`ProjectPathMatcher` で開いているプロジェクトを特定する（一致しなければ `ProjectNotFound`）。`filePath` を `projectPath` のルートで解決し（絶対パスはそのまま）、`LocalFileSystem.findFileByNioFile` で `VirtualFile` を得る（得られなければ `FileNotFound`）。`FileEditorManager.isFileOpen` でタブの有無を判定し（開いていなければ `TabNotOpen`）、`ApplicationManager.getApplication().invokeAndWait` の 1 つの EDT ブロックで `FileEditorManagerEx.getInstanceEx(project).windows` を走査し、`window.isFileOpen(virtualFile)` をガードに `window.setFilePinned(virtualFile, pinned)` を実行し、操作後の状態を `windows.any { it.isFileOpen(virtualFile) && it.isFilePinned(virtualFile) }` で実測して `Pinned` として返す（U3 再決定により経路 B、経路 A の `FileEditorManager.setPinnedEditorTab` / `hasPinnedEditorTab` は `@ApiStatus.Internal` 付きのため使用しない）。
  - `PinTabTool`: MCP ツールハンドラー（ピン留め専用）。`projectPath` と `filePath` のパース、`IdeTabPinner` への `pinned = true` 固定での呼び出し、outcome から `CallToolResult` への変換を担う。ツール名、説明文、`INPUT_SCHEMA`、`TOOL_ANNOTATIONS` は companion object に置く。SDK 型の入出力をこのクラスに閉じる。
  - `UnpinTabTool`: MCP ツールハンドラー（ピン留め解除専用）。`PinTabTool` と同じ構成で、`IdeTabPinner` へ `pinned = false` 固定で呼び出す。ツール名は `unpin_tab` とする。
  - `McpServerLifecycleImpl`（変更）: サーバー生成時に `addTool` で `pin_tab` と `unpin_tab` を登録する。ハンドラーはそれぞれ `PinTabTool` / `UnpinTabTool` へ委譲する。既存の起動・停止・冪等構造は変更しない。
  - `plugin.xml`（変更）: `IdeTabPinner` を `applicationService` として登録する。`serviceImplementation` に `IntelliJTabPinner`、`testServiceImplementation` にテスト用 Fake を指定する。
- `App`: 変更なし。
- テスト（新規ファイル 4 件、変更 1 件）: `FakeIdeTabPinner`、`IntelliJTabPinnerTest`、`PinTabToolTest`、`UnpinTabToolTest`。`McpServerLifecycleImplTest` へ 2 ツールの登録検証を追加する。
- ドキュメント: `conductor/product.md` の現状記述へ 2 ツールの公開を反映する。README は変更しない。

## Phase 1: ピン留め処理のドメインモデル [checkpoint: cb19c38]

担当レイヤーは `Domain`。FR-5 の結果モデルの基盤と FR-10 の引数検証の基盤を実装する。本 Phase は 2 ツール構成と経路 B のどちらの影響も受けない（境界と結果モデルは両ツールで共用し、Platform API には依存しない）。

実行メモ: `check` タスクは `--tests` オプションを受け付けないため、個別テストの実行は `test --tests` に読み替える（先行トラックと同じ）。

- [x] Task: ドメインモデルのテストを red で追加する [cb19c38]
  - [x] `TabPinOutcome` の各状態（`Pinned` / `ProjectNotFound` / `FileNotFound` / `TabNotOpen`）が区別できることを検証するテストを追加する
  - [x] `TabFilePath` が空欄を拒否することを検証するテストを追加する
  - [ ] `CI=true ./gradlew test --tests "com.github.naoyukik.idecontrolmcp.domain.*"` を実行し、テストが失敗することを確認する（未実施、理由は evidence_report.md 第 11 節）
- [x] Task: ドメインモデルを実装する（green） [cb19c38]
  - [x] `TabFilePath`（値オブジェクト）を実装する
  - [x] `IdeTabPinner` インターフェースを定義する
  - [x] `TabPinOutcome`（`Pinned` / `ProjectNotFound` / `FileNotFound` / `TabNotOpen`）を実装する
  - [x] `CI=true ./gradlew test --tests "com.github.naoyukik.idecontrolmcp.domain.*"` を実行し、テストが通ることを確認する
- [x] Task: リファクタリングを行う [cb19c38]
  - [x] `domain` 配下に `com.intellij` の import がないことを grep で確認する
  - [x] `CI=true ./gradlew check` を実行して全体の回帰を確認する
- [x] Task: コミット前の書式検証を行う [cb19c38]
  - [x] `CI=true ./gradlew ktfmtCheck` を実行する
  - [x] 未整形が検出された場合は `CI=true ./gradlew ktfmtFormat` を実行し、あらためて `CI=true ./gradlew ktfmtCheck` が通ることを確認する
- [x] Task: Phase Verification & Checkpoint（workflow.md に従う） [cb19c38]
  - [x] 変更ファイルへ対応するテストが存在することを確認する
  - [x] `CI=true ./gradlew check` と `CI=true ./gradlew verifyPlugin` を実行して自動テストの通過を確認する
  - [x] 本 Phase はドメインモデルのみのため、手動検証はなしとする

## Phase 2: IntelliJ によるピン留めの実現（経路 B 確定済み） [checkpoint: 9ffe200]

担当レイヤーは `Infra`（IntelliJ Platform API）。FR-2、FR-3、FR-5、FR-7、FR-8、FR-9 を実装する。U3 は 2026-12-24 の再決定により経路 B (`FileEditorManagerEx.getInstanceEx(project).windows` + `EditorWindow.setFilePinned` / `isFilePinned`) で確定済みのため、実装の判断分岐はない。

経路 B の実装上の必須事項は次の 3 つだ。`EditorWindow.setFilePinned` は `requireNotNull(getComposite(file))` を持つため未オープンファイルで例外となり、**`window.isFileOpen(virtualFile)` のガードが必須**である。ピン留め操作は 1 つの EDT ブロックで実行する。操作後の状態は `windows.any { it.isFileOpen && it.isFilePinned }` の実測値とする。テスト環境の `TestEditorManagerImpl` は `windows` が空配列を返すため、ピン留めの実効 (実測 `pinned = true`) は自動テストで検証できず、Phase 4 の実機手動検証で確認する。

- [x] Task: IntelliJTabPinner のテストを red で追加する [9ffe200]
  - [x] テスト用の `FakeIdeTabPinner`（`TabPinOutcome` を固定値で返し、要求を記録する）を `src/test` に作成する
  - [x] `IntelliJProjectCloserTest` と同じ方式（`BasePlatformTestCase`、`executeOnPooledThread`）で `IntelliJTabPinnerTest` を作成する
  - [x] 開いていないプロジェクトのパスを指定すると `ProjectNotFound` が返ることを検証するテストを追加する
  - [x] 存在しないファイルのパスを指定すると `FileNotFound` が返ることを検証するテストを追加する
  - [x] 存在するがエディタで開いていないファイルを指定すると `TabNotOpen` が返ることを検証するテストを追加する
  - [x] 相対パスの `filePath` が `projectPath` のルートで解決されることを検証するテストを追加する（解決結果は `FileNotFound` / `TabNotOpen` の応答パスで検証できる）
  - [x] エディタで開いたファイル（`EdtTestUtil.runInEdtAndWait` と `FileEditorManager.openFile` で開く）へ `pinned = true` / `pinned = false` を指定すると、例外とならず `Pinned` が返ることを検証するテストを追加する。テスト環境の `windows` が空配列の場合は実測値が `false` になることを確認し、この制約を記録する。ピン留めの実効 (実測 `pinned = true`) は Phase 4 の実機手動検証で確認する
  - [x] EDT から呼ぶと例外となりピン留めが行われないことを検証するテストを追加する
  - [x] 未確認事項として、`BasePlatformTestCase` のバックグラウンドスレッドから `invokeAndWait` が動作するか、`TestEditorManagerImpl.isFileOpen` が `openFile` 後に true を返すかをこの red で確認する。動作しない場合はテストの呼び出しを `EdtTestUtil.runInEdtAndWait` で囲む形に読み替え、実装側の `invokeAndWait` は実機手動検証で確認する判断を記録する
  - [ ] `CI=true ./gradlew test --tests "com.github.naoyukik.idecontrolmcp.infra.IntelliJTabPinnerTest"` を実行し、テストが失敗することを確認する（未実施、理由は evidence_report.md 第 11 節）
- [x] Task: IntelliJTabPinner を経路 B で実装する（green） [9ffe200]
  - [x] バックグラウンドスレッド前提の表明（`ThreadingAssertions.assertBackgroundThread`）を追加する
  - [x] `ProjectManager.getInstance().openProjects` を走査し、破棄済みを除外して `ProjectPathMatcher` で一致判定を行う。一致しなければ `ProjectNotFound`（開いているプロジェクトの basePath 一覧を含める）を返す
  - [x] `filePath` が相対パスなら `projectPath` のルートで `resolve` し、絶対パスならそのまま使う
  - [x] `LocalFileSystem.getInstance().findFileByNioFile` で `VirtualFile` を解決する。null またはディレクトリなら `FileNotFound` を返す
  - [x] `FileEditorManager.getInstance(project).isFileOpen(file)`（公開 API）を判定し、false なら `TabNotOpen` を返す
  - [x] `ApplicationManager.getApplication().invokeAndWait` の 1 つの EDT ブロックで次を実装する: `FileEditorManagerEx.getInstanceEx(project).windows` を走査し、`window.isFileOpen(virtualFile)` のガードを満たすウィンドウだけで `window.setFilePinned(virtualFile, pinned)` を呼ぶ（ガードを省略すると未オープンウィンドウで例外となるため必須）。続けて `windows.any { it.isFileOpen(virtualFile) && it.isFilePinned(virtualFile) }` で操作後の状態を実測する
  - [x] 実測の状態を `Pinned`（filePath、実測値）として返す
  - [x] `FileEditorManager.setPinnedEditorTab` / `hasPinnedEditorTab`（`@ApiStatus.Internal` 付き）を使用していないことを確認する
  - [x] `plugin.xml` へ `IdeTabPinner` の `applicationService` 登録とテスト用実装の登録を追加する
  - [x] `CI=true ./gradlew test --tests "com.github.naoyukik.idecontrolmcp.infra.IntelliJTabPinnerTest"` を実行し、テストが通ることを確認する
- [x] Task: verifyPlugin を再実行する（263.9005.x 環境での確認） [9ffe200]
  - [x] `CI=true ./gradlew verifyPlugin` を実行し、IU-263.9005.x 環境で Internal API 使用の警告が出ないことを確認する。バイトコード検証は 263.9005.22 で実施済みだが、.84 を含む実環境での最終確認として必ず実行する
  - [x] 警告が出た場合は実装を修正し、再実行する。修正で解消できない場合は `failureLevel` / `ignoredProblemsFile` による除外は行わず、内容を記録して HQ へ報告する
- [x] Task: リファクタリングを行う [9ffe200]
  - [x] パス解決と Platform API 呼び出しが重複なく整理されているか、`IntelliJProjectCloser` と `IntelliJProjectOpener` と同じ粒度に収まっているか確認する
  - [x] `CI=true ./gradlew check` を実行して全体の回帰を確認する
- [x] Task: コミット前の書式検証を行う [9ffe200]
  - [x] `CI=true ./gradlew ktfmtCheck` を実行する
  - [x] 未整形が検出された場合は `CI=true ./gradlew ktfmtFormat` を実行し、あらためて `CI=true ./gradlew ktfmtCheck` が通ることを確認する
- [x] Task: Phase Verification & Checkpoint（workflow.md に従う） [9ffe200]
  - [x] 変更ファイルへ対応するテストが存在することを確認する
  - [x] `CI=true ./gradlew check` と `CI=true ./gradlew verifyPlugin` を実行して自動テストの通過を確認する
  - [x] 手動検証の計画を提示する。実機 IDE の確認は HQ へ委譲する

## Phase 3: pin_tab / unpin_tab ツールの登録 [checkpoint: d307cdb]

担当レイヤーは `Infra`（MCP SDK）。FR-1、FR-4、FR-6、FR-10、FR-11 を実装する。`PinTabTool`（ピン留め専用）と `UnpinTabTool`（解除専用）の 2 ハンドラーを作る。

- [x] Task: PinTabTool と UnpinTabTool のテストを red で追加する [d307cdb]
  - [x] `PinTabToolTest` に、`projectPath` と `filePath` 引数が `IdeTabPinner` へ渡るテストを追加する
  - [x] `PinTabToolTest` に、`IdeTabPinner` が `pinned = true` 固定で呼ばれるテストを追加する
  - [x] `UnpinTabToolTest` に、`projectPath` と `filePath` 引数が `IdeTabPinner` へ渡るテストを追加する
  - [x] `UnpinTabToolTest` に、`IdeTabPinner` が `pinned = false` 固定で呼ばれるテストを追加する
  - [x] `PinTabToolTest` に、`Pinned`（pinned=true）の outcome が対象パスと "pinned" 文言を含む成功応答に変換されるテストを追加する
  - [x] `UnpinTabToolTest` に、`Pinned`（pinned=false）の outcome が対象パスと "unpinned" 文言を含む成功応答に変換されるテストを追加する
  - [x] 両テストに、`ProjectNotFound`、`FileNotFound`、`TabNotOpen` の outcome が `isError = true` の応答に変換されるテストを追加する。`ProjectNotFound` は開いているプロジェクト一覧を含み、`TabNotOpen` はファイルを開く次の行動を含む
  - [x] 両テストに、`projectPath` / `filePath` の欠落、空文字列、文字列以外が `isError = true` の応答に変換され、`IdeTabPinner` が呼ばれないテストを追加する
  - [x] 両テストに、ツール定義が必須の `projectPath` と `filePath` のみを宣言し `pinned` を宣言しないことを検証するテストを追加する
  - [x] `CI=true ./gradlew test --tests "com.github.naoyukik.idecontrolmcp.infra.PinTabToolTest" --tests "com.github.naoyukik.idecontrolmcp.infra.UnpinTabToolTest"` を実行し、テストが失敗することを確認する
- [x] Task: PinTabTool と UnpinTabTool を実装する（green） [d307cdb]
  - [x] `PinTabTool` のツール名 `pin_tab`、説明文（ピン留め専用、タブはファイルパスで特定、操作後の状態を応答に含む）、`ToolAnnotations(readOnlyHint = false)` を定義する
  - [x] `UnpinTabTool` のツール名 `unpin_tab`、説明文（ピン留め解除専用、タブはファイルパスで特定、操作後の状態を応答に含む）、`ToolAnnotations(readOnlyHint = false)` を定義する
  - [x] 両ツールの `INPUT_SCHEMA` で `projectPath`（string、必須、絶対パスの説明付き）と `filePath`（string、必須、絶対またはプロジェクト相対の説明付き）を宣言する。`pinned` は宣言しない
  - [x] 両ツールの引数のパース、`IdeTabPinner` の呼び出し（`PinTabTool` は true 固定、`UnpinTabTool` は false 固定）、outcome から `CallToolResult` への変換を実装する。変換は outcome ごとに成功テキストまたは `isError = true` のエラーテキストとし、エラーには対象パスと次の行動を含める
  - [x] `CI=true ./gradlew test --tests "com.github.naoyukik.idecontrolmcp.infra.PinTabToolTest" --tests "com.github.naoyukik.idecontrolmcp.infra.UnpinTabToolTest"` を実行し、テストが通ることを確認する
- [x] Task: MCP サーバーへツールを登録する [d307cdb]
  - [x] `McpServerLifecycleImpl` のサーバー生成時に `addTool` で `pin_tab` と `unpin_tab` を登録し、ハンドラーをそれぞれ `PinTabTool` / `UnpinTabTool` へ委譲する
  - [x] `McpServerLifecycleImplTest` へ、起動したサーバーが `tools/list` で `pin_tab` と `unpin_tab` を返し、`projectPath` と `filePath` と `readOnlyHint=false` を宣言することを検証するテストを追加する
  - [x] `CI=true ./gradlew test --tests "com.github.naoyukik.idecontrolmcp.infra.McpServerLifecycleImplTest"` を実行し、テストが通ることを確認する
- [x] Task: リファクタリングを行う [d307cdb]
  - [x] 両ツールの引数パースと変換ロジックが重複している場合、共通の構成 (共通ハンドラー基盤または共通関数) へ整理する。`CloseProjectTool` と `OpenProjectTool` と同じ集約になっているか確認する
  - [x] ハンドラーの変換ロジックに SDK 型の漏れがないか確認する
  - [x] `CI=true ./gradlew check` を実行して全体の回帰を確認する
- [x] Task: コミット前の書式検証を行う [d307cdb]
  - [x] `CI=true ./gradlew ktfmtCheck` を実行する
  - [x] 未整形が検出された場合は `CI=true ./gradlew ktfmtFormat` を実行し、あらためて `CI=true ./gradlew ktfmtCheck` が通ることを確認する
- [x] Task: Phase Verification & Checkpoint（workflow.md に従う） [d307cdb]
  - [x] 変更ファイルへ対応するテストが存在することを確認する
  - [x] `CI=true ./gradlew check` と `CI=true ./gradlew verifyPlugin` を実行して自動テストの通過を確認する
  - [x] 手動検証の計画を提示する。MCP クライアントからの実呼び出しと実機 IDE の確認は HQ へ委譲する

## Phase 4: Conductor ドキュメントの更新と手動検証 [checkpoint: 4a93104]

担当は `conductor/product.md` と手動検証。spec の変更をコア文書へ反映する。

- [x] Task: Conductor ドキュメントを更新する [4a93104]
  - [x] `conductor/product.md` の現状記述へ `pin_tab` と `unpin_tab` の 2 ツールの公開を反映する。`pin_tab` はピン留め専用、`unpin_tab` は解除専用であること、`filePath` は絶対またはプロジェクト相対であること、応答に操作後の状態を含めることを含める
  - [x] `conductor/tech-stack.md` は依存変更がないため更新しない旨を確認する
- [x] Task: 手動検証の計画を提示する [4a93104]
  - [x] 実機 IDE でファイルをエディタで開いた状態で `pin_tab` を `projectPath` と絶対 `filePath` で呼び、**タブにピン留めの表示が出ることを目視確認し**、応答に pinned 状態が含まれることを確認する手順を提示する（テスト環境では `windows` が空配列のため実測できない項目だ）
  - [x] ピン留めされた状態で `unpin_tab` を同じ引数で呼び、ピン留めが解除され、応答に unpinned 状態が含まれることを確認する手順を提示する
  - [x] `filePath` をプロジェクト相対パスで指定して同じファイルが対象になることを `pin_tab` と `unpin_tab` の両方で確認する手順を提示する
  - [x] 存在しないプロジェクト、存在しないファイル、開いていないファイルで、理由の異なる 3 種のエラー応答が `pin_tab` と `unpin_tab` の両方で返ることを確認する手順を提示する
  - [x] 分割エディタで同じファイルを 2 つのタブグループへ開いた状態で `pin_tab` を呼び、両方のグループでピン留めされることを確認する手順を提示する
- [x] Task: コミット前の書式検証を行う [4a93104]
  - [x] `CI=true ./gradlew ktfmtCheck` を実行する
- [x] Task: Phase Verification & Checkpoint（workflow.md に従う） [4a93104]
  - [x] `conductor/product.md` の記述が実現と一致することを確認する
  - [x] `CI=true ./gradlew check` と `CI=true ./gradlew verifyPlugin` を実行して自動テストの通過を確認する
  - [ ] 手動検証の計画を提示する。実機 IDE の確認は HQ へ委譲する（計画承認済み、2026-12-25 にユーザーが `pin_tab` / `unpin_tab` の成功を確認、その他の項目は未確認。evidence_report.md 第 12 節）
