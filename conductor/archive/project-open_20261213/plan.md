# 実装計画: IntelliJ プロジェクトを開く

Issue #17 および [spec.md](./spec.md) に基づく実装計画である。各タスクは `conductor/workflow.md` の Standard Task Workflow（red / green / refactor の TDD）に従う。U1 から U6 は人間の承認により確定した。確定内容は [evidence_report.md](./evidence_report.md) に記録する。未解決事項は残っていない。

コミット、`git notes` の付与、`plan.md` へのコミットハッシュの記録は TAKT の implement と fix のステップでは行わない。ワークフロー完了後の手順は `evidence_report.md` の「TAKT 完了後の conductor の手順」に従う。

## アーキテクチャ設計

既存の 4 層（`UI -> App -> Domain <- Infra`）を維持し、レイヤーごとの変更点は次のとおり。構成は既存の `close_project` と一致させる。

- `Domain`（新規ファイル 2 件）:
  - `IdeProjectOpener`: プロジェクトを開く処理の境界インターフェース。`open(projectPath: ProjectPath): ProjectOpenOutcome` を定義する。IntelliJ Platform への依存は `Infra` 実装に隔離する。
  - `ProjectOpenOutcome`: 開く結果の sealed model。`Opened`、`AlreadyOpened`、`InvalidPath`、`Cancelled`、`Failed(detail)` の 5 状態とする。
- `Infra`（新規ファイル 2 件、変更 2 件）:
  - `IntelliJProjectOpener`: `IdeProjectOpener` の実装。バックグラウンドスレッド前提とする。絶対パスでない、存在しない、ディレクトリでないパスは `InvalidPath` とする。開いているプロジェクトを走査し、`ProjectPathMatcher` で一致すれば `AlreadyOpened` とする。一致しなければ `runBlocking` で `ProjectUtil.openOrImportAsync(path, OpenProjectTask { forceOpenInNewFrame = true })` を呼び、戻り値が非 null なら `Opened`、null なら `Failed`、`CancellationException` は `Cancelled`、その他の例外は `Failed`（例外のメッセージを保持）へ変換する。
  - `OpenProjectTool`: MCP ツールハンドラー。`projectPath` のパース、`IdeProjectOpener` の呼び出し、outcome から `CallToolResult` への変換を担う。ツール名、説明文、`INPUT_SCHEMA`、`TOOL_ANNOTATIONS` は companion object に置く。引数異常は呼び出さずにエラーを返す。SDK 型の入出力をこのクラスに閉じる。
  - `McpServerLifecycleImpl`（変更）: サーバー生成時に `addTool` で `open_project` を登録する。ハンドラーは `OpenProjectTool` へ委譲する。既存の起動・停止・冪等構造は変更しない。
  - `plugin.xml`（変更）: `IdeProjectOpener` を `applicationService` として登録する。`serviceImplementation` に `IntelliJProjectOpener`、`testServiceImplementation` にテスト用の Fake を指定する。
- `App`: 変更なし。
- テスト（新規ファイル 3 件）: `FakeIdeProjectOpener`、`IntelliJProjectOpenerTest`、`OpenProjectToolTest`。`McpServerLifecycleImplTest` へ登録検証を追加する。
- ドキュメント: `conductor/product.md` の現状記述へ `open_project` の公開を反映する。README は変更しない（U5）。

## Phase 1: プロジェクトを開く処理のドメインモデル [checkpoint: b1232a2]

担当レイヤーは `Domain`。FR-5 と FR-8 から FR-10 の結果モデルの基盤を実装する。

実行メモ: `check` タスクは `--tests` オプションを受け付けないため、個別テストの実行は `test --tests` に読み替える（先行トラックと同じ）。

- [x] Task: ドメインモデルのテストを red で追加する [b1232a2]
  - [x] `ProjectOpenOutcome` の各状態が区別できることを検証するテストを追加する
  - [x] `CI=true ./gradlew test --tests "com.github.naoyukik.idecontrolmcp.domain.*"` を実行し、テストが失敗することを確認する
- [x] Task: ドメインモデルを実装する（green） [b1232a2]
  - [x] `IdeProjectOpener` インターフェースを定義する
  - [x] `ProjectOpenOutcome`（`Opened` / `AlreadyOpened` / `InvalidPath` / `Cancelled` / `Failed`）を実装する
  - [x] `CI=true ./gradlew test --tests "com.github.naoyukik.idecontrolmcp.domain.*"` を実行し、テストが通ることを確認する
- [x] Task: リファクタリングを行う [b1232a2]
  - [x] `domain` 配下に `com.intellij` の import がないことを grep で確認する
  - [x] `CI=true ./gradlew check` を実行して全体の回帰を確認する
- [x] Task: コミット前の書式検証を行う [b1232a2]
  - [x] `CI=true ./gradlew ktfmtCheck` を実行する
  - [x] 未整形が検出された場合は `CI=true ./gradlew ktfmtFormat` を実行し、あらためて `CI=true ./gradlew ktfmtCheck` が通ることを確認する
- [x] Task: Phase Verification & Checkpoint（workflow.md に従う） [b1232a2]
  - [x] 変更ファイルへ対応するテストが存在することを確認する
  - [x] `CI=true ./gradlew check` と `CI=true ./gradlew verifyPlugin` を実行して自動テストの通過を確認する
  - [x] 手動検証の計画を提示する。実機 IDE の確認は HQ へ委譲する

## Phase 2: IntelliJ によるプロジェクトオープンの実装 [checkpoint: 480b34c]

担当レイヤーは `Infra`（IntelliJ Platform API）。FR-2、FR-3、FR-4、FR-5、FR-8、FR-9、FR-10 を実装する。

- [x] Task: IntelliJProjectOpener のテストを red で追加する [480b34c]
  - [x] テスト用の `FakeIdeProjectOpener`（`ProjectOpenOutcome` を固定値で返し、要求パスを記録する）を `src/test` に作成する
  - [x] `IntelliJProjectCloserTest` と同じ方式（`BasePlatformTestCase`、`executeOnPooledThread`、`newProject` + `TestProjectManager.openProject`）で `IntelliJProjectOpenerTest` を作成する。テスト用の追加プロジェクトは `tearDown` で閉じて一時ディレクトリを削除する
  - [x] 既に開いているプロジェクトのパスを指定すると `AlreadyOpened` が返り、重複して開かないことを検証するテストを追加する
  - [x] 存在しないパスとファイルのパスを指定すると `InvalidPath` が返ることを検証するテストを追加する
  - [x] 相対パスを指定すると `InvalidPath` が返ることを検証するテストを追加する
  - [x] EDT から呼ぶと例外となりプロジェクトが開かないことを検証するテストを追加する
  - [x] 未確認事項として、実際にプロジェクトを開く検証を 1 件追加する。`BasePlatformTestCase` で `ProjectUtil.openOrImportAsync` が動作しない場合は、このテストの結果を証拠に自動検証の対象から外し、手動検証へ移す判断を記録する
  - [x] `CI=true ./gradlew test --tests "com.github.naoyukik.idecontrolmcp.infra.IntelliJProjectOpenerTest"` を実行し、テストが失敗することを確認する
- [x] Task: IntelliJProjectOpener を実装する（green） [480b34c]
  - [x] バックグラウンドスレッド前提の表明を追加する
  - [x] パスの検証を行う。絶対パスでない、存在しない、ディレクトリでない場合は `InvalidPath` を返す
  - [x] `ProjectManager.getInstance().openProjects` を走査し、破棄済みを除外して `ProjectPathMatcher` で一致判定を行う。一致すれば `AlreadyOpened` を返す
  - [x] `runBlocking` で `ProjectUtil.openOrImportAsync` を呼ぶ。`OpenProjectTask { forceOpenInNewFrame = true }` を渡す。戻り値が非 null なら `Opened`、null なら `Failed` とする
  - [x] `CancellationException` を捕捉して `Cancelled` へ変換する。その他の例外は `Failed` へ変換し、例外のメッセージを保持する。戻り値 `null` は取りやめではなく `Failed` へ変換する
  - [x] 明示タスクの扱い（U6）を確認する。実際に開く検証または手動検証で、`.idea` もビルドファイルも持たないディレクトリが最小タスクでは開けない場合は、`@Internal` の補助メソッドは使わず、`runConfigurators = true` と `projectRootDir = 対象パス` を明示タスクに設定して同じ挙動を再現する
  - [x] `plugin.xml` へ `IdeProjectOpener` の `applicationService` 登録とテスト用実装の登録を追加する
  - [x] `CI=true ./gradlew test --tests "com.github.naoyukik.idecontrolmcp.infra.IntelliJProjectOpenerTest"` を実行し、テストが通ることを確認する
- [x] Task: リファクタリングを行う [480b34c]
  - [x] パス解決と Platform API 呼び出しが重複なく整理されているか、`IntelliJProjectCloser` と同じ粒度に収まっているか確認する
  - [x] `CI=true ./gradlew check` を実行して全体の回帰を確認する
- [x] Task: コミット前の書式検証を行う [480b34c]
  - [x] `CI=true ./gradlew ktfmtCheck` を実行する
  - [x] 未整形が検出された場合は `CI=true ./gradlew ktfmtFormat` を実行し、あらためて `CI=true ./gradlew ktfmtCheck` が通ることを確認する
- [x] Task: Phase Verification & Checkpoint（workflow.md に従う） [480b34c]
  - [x] 変更ファイルへ対応するテストが存在することを確認する
  - [x] `CI=true ./gradlew check` と `CI=true ./gradlew verifyPlugin` を実行して自動テストの通過を確認する
  - [x] 手動検証の計画を提示する。実機 IDE の確認は HQ へ委譲する

## Phase 3: open_project ツールの登録 [checkpoint: 85b0fb6]

担当レイヤーは `Infra`（MCP SDK）。FR-1、FR-6、FR-7、FR-12 を実装する。

- [x] Task: OpenProjectTool のテストを red で追加する [85b0fb6]
  - [x] `OpenProjectToolTest` に、`projectPath` 引数から `IdeProjectOpener` へ要求が渡るテストを追加する
  - [x] `Opened` の outcome が対象パスを含む成功応答に変換されるテストを追加する
  - [x] `AlreadyOpened` の outcome が成功応答に変換され、対象パスと既に開いている旨を含むテストを追加する
  - [x] `InvalidPath`、`Cancelled`、`Failed` の outcome が `isError = true` の応答に変換され、`Failed` は詳細を含むテストを追加する
  - [x] `projectPath` の欠落、空文字列、文字列以外が `isError = true` の応答に変換され、`IdeProjectOpener` が呼ばれないテストを追加する
  - [x] ツール定義が `open_project` と必須の `projectPath` 文字列を宣言することを検証するテストを追加する
  - [x] `CI=true ./gradlew test --tests "com.github.naoyukik.idecontrolmcp.infra.OpenProjectToolTest"` を実行し、テストが失敗することを確認する
- [x] Task: OpenProjectTool を実装する（green） [85b0fb6]
  - [x] ツール名 `open_project`、説明文（新規ウィンドウで開く、既存プロジェクトは閉じない、信頼ダイアログが出る場合がある）、`ToolAnnotations(readOnlyHint = false)` を定義する
  - [x] `INPUT_SCHEMA` で `projectPath`（string、必須、絶対パスの説明付き）を宣言する
  - [x] 引数のパース、`IdeProjectOpener` の呼び出し、outcome から `CallToolResult` への変換を実装する。変換は outcome ごとに成功テキストまたは `isError = true` のエラーテキストとし、エラーには対象パスと次の行動を含める
  - [x] `CI=true ./gradlew test --tests "com.github.naoyukik.idecontrolmcp.infra.OpenProjectToolTest"` を実行し、テストが通ることを確認する
- [x] Task: MCP サーバーへツールを登録する [85b0fb6]
  - [x] `McpServerLifecycleImpl` のサーバー生成時に `addTool` で `open_project` を登録し、ハンドラーを `OpenProjectTool` へ委譲する
  - [x] `McpServerLifecycleImplTest` へ、起動したサーバーが `tools/list` で `open_project` を返し、`projectPath` と `readOnlyHint=false` を宣言することを検証するテストを追加する
  - [x] `CI=true ./gradlew test --tests "com.github.naoyukik.idecontrolmcp.infra.McpServerLifecycleImplTest"` を実行し、テストが通ることを確認する
- [x] Task: リファクタリングを行う [85b0fb6]
  - [x] ハンドラーの変換ロジックに SDK 型の漏れがないか、`CloseProjectTool` と同じ集約になっているか確認する
  - [x] `CI=true ./gradlew check` を実行して全体の回帰を確認する
- [x] Task: コミット前の書式検証を行う [85b0fb6]
  - [x] `CI=true ./gradlew ktfmtCheck` を実行する
  - [x] 未整形が検出された場合は `CI=true ./gradlew ktfmtFormat` を実行し、あらためて `CI=true ./gradlew ktfmtCheck` が通ることを確認する
- [x] Task: Phase Verification & Checkpoint（workflow.md に従う） [85b0fb6]
  - [x] 変更ファイルへ対応するテストが存在することを確認する
  - [x] `CI=true ./gradlew check` と `CI=true ./gradlew verifyPlugin` を実行して自動テストの通過を確認する
  - [x] 手動検証の計画を提示する。MCP クライアントからの実呼び出しと実機 IDE の確認は HQ へ委譲する

## Phase 4: Conductor ドキュメントの更新と手動検証 [checkpoint: 26c70f3]

担当は `conductor/product.md` と手動検証。spec の変更をコア文書へ反映する。

- [x] Task: Conductor ドキュメントを更新する [26c70f3]
  - [x] `conductor/product.md` の現状記述へ `open_project` ツールの公開を反映する。常に新規ウィンドウで開くこと、既に開いている場合は成功応答を返すことを含める
  - [x] `conductor/tech-stack.md` は依存変更がないため更新しない旨を確認する
- [x] Task: 手動検証の計画を提示する [26c70f3]
  - [x] 実機 IDE で、既存プロジェクトを開いた状態を保ちながら別のプロジェクトを `open_project` で開き、新規ウィンドウで開くことと既存プロジェクトが閉じられないことを確認する手順を提示する
  - [x] 実機 IDE で、既に開いているプロジェクトのパスを指定し、成功応答が返ることを確認する手順を提示する
  - [x] 実機 IDE で、未信頼プロジェクトの信頼ダイアログをキャンセルし、エラー応答が返ることを確認する手順を提示する
  - [x] 実機 IDE で、`.idea` を持つプロジェクト、ビルドファイルを持つプロジェクト、どちらも持たないディレクトリの 3 種で開けることを確認する手順を提示する
- [x] Task: コミット前の書式検証を行う [26c70f3]
  - [x] `CI=true ./gradlew ktfmtCheck` を実行する
- [x] Task: Phase Verification & Checkpoint（workflow.md に従う） [26c70f3]
  - [x] `conductor/product.md` の記述が実装と一致することを確認する
  - [x] `CI=true ./gradlew check` と `CI=true ./gradlew verifyPlugin` を実行して自動テストの通過を確認する
  - [x] 手動検証の計画を提示する。実機 IDE の確認は HQ へ委譲する
