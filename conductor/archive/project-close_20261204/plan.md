# 実装計画: 起動中の IntelliJ プロジェクトの終了

Issue #16 および [spec.md](./spec.md) に基づく実装計画である。各タスクは `conductor/workflow.md` の Standard Task Workflow（red / green / refactor の TDD）に従う。

## アーキテクチャ設計

既存の 4 層（`UI -> App -> Domain <- Infra`）を維持し、レイヤーごとの変更点は次のとおり。

- `Domain`（新規ファイル 3 件）:
  - `ProjectPath`: プロジェクトパスの値オブジェクト。生の文字列を受け取り、空文字列を拒否する。比較は `java.nio.file.Path` の正規化に基づく（`java.nio` は IntelliJ Platform 依存ではないため許容する）。
  - `ProjectCloseOutcome`: 終了結果の sealed model。`Closed`、`ProjectNotFound`（開いているプロジェクトのパス一覧を保持）、`Rejected` の 3 状態とする。
  - `IdeProjectCloser`: プロジェクト終了の境界インターフェース。`close(projectPath: ProjectPath): ProjectCloseOutcome` を定義する。IntelliJ Platform への依存は `Infra` 実装に隔離する。
- `Infra`（新規ファイル 2 件、変更 2 件）:
  - `IntelliJProjectCloser`: `IdeProjectCloser` の実装。`ProjectManager.getInstance().openProjects` から `basePath` の正規化比較で対象を解決する。一致なしは `ProjectNotFound` を返す。終了は EDT へディスパッチして `ProjectManager.closeAndDispose(project)` を呼び、戻り値の `true` / `false` を `Closed` / `Rejected` へ変換する。`closeAndDispose` は保存を伴うため、未保存の変更は自動保存される（spec FR-5）。
  - `CloseProjectTool`: MCP ツールハンドラーのロジック。引数 `projectPath` のパース、`IdeProjectCloser` の呼び出し、`ProjectCloseOutcome` から `CallToolResult` への変換を担う。変換は outcome ごとに成功テキスト / `isError = true` のエラーテキスト（`ProjectNotFound` は開いているプロジェクト一覧を含む）とする。SDK 型の入出力をこのクラスに閉じ、テスト可能にする。
  - `McpServerLifecycleImpl`（変更）: `ServerCapabilities` に `tools = ServerCapabilities.Tools(listChanged = false)` を宣言し、サーバー生成時に `addTool` で `close_project` を登録する。ハンドラーは `CloseProjectTool` へ委譲する。既存の起動・停止・冪等構造は変更しない。
  - `plugin.xml`（変更）: `IdeProjectCloser` を `applicationService` として登録する。`serviceImplementation` に `IntelliJProjectCloser`、`testServiceImplementation` にテスト用の Fake を指定し、既存の `McpServerLifecycle` と同じ差し替えパターンに乗せる。
- `App`: 変更なし。ツールの調整は `Infra` と `Domain` で完結する。
- リソース: UI 文言の追加はなし。ツールの説明文はハンドラー内に英語で直接記述する（`product-guidelines.md` の UI 文言規約の対象外、JetBrains MCP と同じくエージェント向けの英語とする）。

## Phase 1: プロジェクト終了のドメインモデル [checkpoint: ef99f6b]

担当レイヤーは `Domain`。FR-2 のパス検証と FR-7 / FR-8 の結果モデルの基盤を実装する。

実行メモ: `check` タスクは `--tests` オプションを受け付けないため、個別テストの実行は `test --tests` に読み替える（先行トラックと同じ）。

- [x] Task: ProjectPath のテストを red で追加する (ef99f6b)
  - [x] `ProjectPathTest` に、空文字列と空白文字列の拒否（例外）を検証するテストを追加する
  - [x] 同一パス（区切り・末尾スラッシュ・大文字小文字の差を含む）が等価と判定されるテストを追加する
  - [x] 異なるパスが非等価と判定されるテストを追加する
  - [x] `CI=true ./gradlew test --tests "com.github.naoyukik.idecontrolmcp.domain.ProjectPathTest"` を実行し、テストが失敗することを確認する（UNRESOLVED_REFERENCE による red を確認）
- [x] Task: ドメインモデルを実装する（green） (ef99f6b)
  - [x] `ProjectPath` を実装する。生文字列を保持し、`normalize()` 済みパスでの等価比較を提供する
  - [x] `ProjectCloseOutcome`（`Closed` / `ProjectNotFound` / `Rejected`）を実装する
  - [x] `IdeProjectCloser` インターフェースを定義する
  - [x] `CI=true ./gradlew test --tests "com.github.naoyukik.idecontrolmcp.domain.ProjectPathTest"` を実行し、テストが通ることを確認する
- [x] Task: リファクタリングを行う (ef99f6b)
  - [x] 既存の `McpServerPort` 等の値オブジェクトと構造が一貫しているか確認し、必要なら整理する
  - [x] `CI=true ./gradlew check` を実行して全体の回帰を確認する
- [x] Task: コミット前の書式検証を行う (ef99f6b)
  - [x] `CI=true ./gradlew ktfmtCheck` を実行する
  - [x] 未整形が検出された場合は `CI=true ./gradlew ktfmtFormat` を実行し、あらためて `CI=true ./gradlew ktfmtCheck` が通ることを確認する（ProjectPath.kt / ProjectPathTest.kt を整形後に通過）
- [x] Task: 変更をコミットする (ef99f6b)
  - [x] ステージして `feat(domain): Add project close request model` をコミットする
  - [x] `git notes add` でタスクの要約をコミットへ付与する
  - [x] `plan.md` の該当タスクを `[x]` に更新し、コミットハッシュを記録してコミットする
- [x] Task: Phase Verification & Checkpoint（workflow.md に従う） (ef99f6b)
  - [x] 変更ファイルへ対応するテストが存在することを確認する
  - [x] `CI=true ./gradlew check` と `CI=true ./gradlew verifyPlugin` を実行して自動テストの通過を確認する
  - [x] 手動検証の計画を提示する。実機 IDE の確認は HQ へ委譲する
  - [x] 検証レポートを `git notes` で対象コミットへ付与し、`plan.md` に `[checkpoint: ef99f6b]` を記録する

## Phase 2: IntelliJ によるプロジェクト終了の実装 [checkpoint: 75b0282]

担当レイヤーは `Infra`（IntelliJ Platform API）。FR-3、FR-4、FR-5、FR-8 を実装する。

- [x] Task: IntelliJProjectCloser のテストを red で追加する (75b0282)
  - [x] 既存の `infra` 層テスト（`McpServerLifecycleImplTest` など）で使用している IntelliJ Platform Test Framework の構成を確認し、同じ方式で `IntelliJProjectCloserTest` を作成する
  - [x] 開いているプロジェクトの `basePath` を指定して `close` を呼ぶと `Closed` が返るテストを追加する。閉じた結果は `ProjectManager.openProjects` から当該プロジェクトが消えることで検証する
  - [x] 一致しないパスを指定すると `ProjectNotFound` が返り、開いているプロジェクトのパス一覧を保持するテストを追加する
  - [x] 終了が拒否された場合に `Rejected` が返るテストを追加する。拒否は `ProjectManager.getInstance().addProjectManagerListener(...)` へ `canClose` が `false` を返す `VetoableProjectManagerListener` を登録してシミュレートする。同リスナーは message bus では登録できないため専用 API を使う（Javadoc による）。`tearDown` で `removeProjectManagerListener` を呼んで後続テストへの影響を防ぐ
  - [x] `CI=true ./gradlew test --tests "com.github.naoyukik.idecontrolmcp.infra.IntelliJProjectCloserTest"` を実行し、テストが失敗することを確認する（未実装シンボルによる red を確認）
- [x] Task: IntelliJProjectCloser を実装する（green） (75b0282)
  - [x] `ProjectManager.getInstance().openProjects` を `basePath` の正規化比較で走査し、対象を解決する。`getOpenProjects()` の Javadoc が各プロジェクトの `isDisposed` 確認を求めるため、走査時は `project.isDisposed` を除外条件へ含める
  - [x] 一致なしの場合 `ProjectNotFound`（開いているパス一覧付き）を返す
  - [x] `writeIntentReadAction` で `ProjectManager.closeAndDispose(project)` を呼び、`true` / `false` を `Closed` / `Rejected` へ変換する。EDT 上では直接実行し、非 EDT では同ヘルパーが `withContext(Dispatchers.EDT)` でディスパッチするため、MCP ハンドラーとテストのどちらからも呼べる。当初の `withContext(Dispatchers.EDT)` 入れ子は EDT からの呼び出しで自己デッドロックしたため削除した（スレッドダンプで確認）
  - [x] `plugin.xml` へ `IdeProjectCloser` の `applicationService` 登録とテスト用実装の登録を追加する
  - [x] `CI=true ./gradlew test --tests "com.github.naoyukik.idecontrolmcp.infra.IntelliJProjectCloserTest"` を実行し、テストが通ることを確認する
- [x] Task: リファクタリングを行う (75b0282)
  - [x] パス解決と EDT ディスパッチが重複なく整理されているか確認する
  - [x] `CI=true ./gradlew check` を実行して全体の回帰を確認する
- [x] Task: コミット前の書式検証を行う (75b0282)
  - [x] `CI=true ./gradlew ktfmtCheck` を実行する
  - [x] 未整形が検出された場合は `CI=true ./gradlew ktfmtFormat` を実行し、あらためて `CI=true ./gradlew ktfmtCheck` が通ることを確認する（IntelliJProjectCloser.kt / FakeIdeProjectCloser.kt / IntelliJProjectCloserTest.kt を整形後に通過）
- [x] Task: 変更をコミットする (75b0282)
  - [x] ステージして `feat(infra): Close IntelliJ project by path` をコミットする
  - [x] `git notes add` でタスクの要約をコミットへ付与する
  - [x] `plan.md` の該当タスクを `[x]` に更新し、コミットハッシュを記録してコミットする
- [x] Task: Phase Verification & Checkpoint（workflow.md に従う） (75b0282)
  - [x] 変更ファイルへ対応するテストが存在することを確認する
  - [x] `CI=true ./gradlew check` と `CI=true ./gradlew verifyPlugin` を実行して自動テストの通過を確認する
  - [x] 手動検証の計画を提示する。実機 IDE の確認は HQ へ委譲する
  - [x] 検証レポートを `git notes` で対象コミットへ付与し、`plan.md` に `[checkpoint: 75b0282]` を記録する

## Phase 3: close_project ツールの登録 [checkpoint: c6b9457]

担当レイヤーは `Infra`（MCP SDK）。FR-1、FR-6、FR-7 の応答形式とツール公開を実装する。

- [x] Task: CloseProjectTool のテストを red で追加する (c6b9457)
  - [x] テスト用の `FakeIdeProjectCloser`（`ProjectCloseOutcome` を固定値で返す）を `src/test` に作成する（Phase 2 で作成済み）
  - [x] `CloseProjectToolTest` に、`projectPath` 引数から `IdeProjectCloser` へ要求が渡るテストを追加する
  - [x] `Closed` の outcome が成功テキスト（対象パスを含む）の `CallToolResult` に変換されるテストを追加する
  - [x] `ProjectNotFound` の outcome が `isError = true` で開いているプロジェクト一覧を含む応答に変換されるテストを追加する
  - [x] `Rejected` の outcome が `isError = true` の応答に変換されるテストを追加する
  - [x] `projectPath` 引数の欠落・空文字列が `isError = true` の応答に変換されるテストを追加する
  - [x] `CI=true ./gradlew test --tests "com.github.naoyukik.idecontrolmcp.infra.CloseProjectToolTest"` を実行し、テストが失敗することを確認する（未実装シンボルによる red を確認）
- [x] Task: CloseProjectTool を実装する（green） (c6b9457)
  - [x] ツール名 `close_project`、説明文（操作内容、`projectPath` の意味、未保存の変更は保存される旨の副作用）を定義する
  - [x] `ToolSchema(properties = buildJsonObject { ... }, required = listOf("projectPath"))` で `projectPath`（string、必須）を宣言する
  - [x] 引数のパース、`IdeProjectCloser` の呼び出し、outcome から `CallToolResult` への変換を実装する。ハンドラーの引数型は `CallToolRequest` であり、`request.arguments`（`params.arguments` へのデリゲート）から値を取得する
  - [x] `CI=true ./gradlew test --tests "com.github.naoyukik.idecontrolmcp.infra.CloseProjectToolTest"` を実行し、テストが通ることを確認する
- [x] Task: MCP サーバーへツールを登録する (c6b9457)
  - [x] `McpServerLifecycleImpl` の `ServerCapabilities` に `tools = ServerCapabilities.Tools(listChanged = false)` を宣言する。SDK の `addTool` は `capabilities.tools` が null だと `IllegalStateException` を投げるため、宣言は登録に先行させる
  - [x] サーバー生成時に `addTool` で `close_project` を登録し、ハンドラーを `CloseProjectTool` へ委譲する
  - [x] `McpServerLifecycleImplTest` へ、起動時にツールが登録されることを検証するテストを追加する。検証はマウント済みエンドポイントへの実 HTTP `tools/list` リクエストを基本とし、Streamable HTTP セッション管理が不安定な場合は `Server.tools`（public な `Map<String, RegisteredTool>`）を参照する internal なシームへ切り替える → 実 HTTP 方式で成功したためフォールバックは不要
  - [x] `CI=true ./gradlew test --tests "com.github.naoyukik.idecontrolmcp.infra.McpServerLifecycleImplTest"` を実行し、テストが通ることを確認する
- [x] Task: リファクタリングを行う (c6b9457)
  - [x] ハンドラーの変換ロジックに SDK 型の漏れがないか、`CloseProjectTool` への集約を確認する
  - [x] `CI=true ./gradlew check` を実行して全体の回帰を確認する
- [x] Task: コミット前の書式検証を行う (c6b9457)
  - [x] `CI=true ./gradlew ktfmtCheck` を実行する
  - [x] 未整形が検出された場合は `CI=true ./gradlew ktfmtFormat` を実行し、あらためて `CI=true ./gradlew ktfmtCheck` が通ることを確認する（CloseProjectTool.kt / CloseProjectToolTest.kt / McpServerLifecycleImpl.kt / McpServerLifecycleImplTest.kt を整形後に通過）
- [x] Task: 変更をコミットする (c6b9457)
  - [x] ステージして `feat(server): Expose close_project MCP tool` をコミットする
  - [x] `git notes add` でタスクの要約をコミットへ付与する
  - [x] `plan.md` の該当タスクを `[x]` に更新し、コミットハッシュを記録してコミットする
- [x] Task: Phase Verification & Checkpoint（workflow.md に従う） (c6b9457)
  - [x] 変更ファイルへ対応するテストが存在することを確認する
  - [x] `CI=true ./gradlew check` と `CI=true ./gradlew verifyPlugin` を実行して自動テストの通過を確認する
  - [x] 手動検証の計画を提示する。MCP クライアントからの実呼び出しと実機 IDE の確認は HQ へ委譲する
  - [x] 検証レポートを `git notes` で対象コミットへ付与し、`plan.md` に `[checkpoint: c6b9457]` を記録する

## Phase 4: Conductor ドキュメントの更新 [checkpoint: 08cf57b]

担当は `conductor/product.md`。spec の変更をコア文書へ反映する（`product-guidelines.md` のドキュメント規約に従う）。

- [x] Task: Conductor ドキュメントを更新する (08cf57b)
  - [x] `conductor/product.md` の現状記述へ `close_project` ツールの公開を反映する
  - [x] `conductor/tech-stack.md` は依存変更がないため更新しない旨を確認する（SDK・Ktor のバージョン変更なし）
- [x] Task: コミット前の書式検証を行う (08cf57b)
- [x] Task: 変更をコミットする (08cf57b)
  - [x] ステージして `docs(conductor): Record close_project tool availability` をコミットする
  - [x] `git notes add` でタスクの要約をコミットへ付与する
  - [x] `plan.md` の該当タスクを `[x]` に更新し、コミットハッシュを記録してコミットする
- [x] Task: Phase Verification & Checkpoint（workflow.md に従う） (08cf57b)
  - [x] `conductor/product.md` の記述が実装と一致することを確認する
  - [x] `CI=true ./gradlew check` と `CI=true ./gradlew verifyPlugin` を実行して自動テストの通過を確認する
  - [x] 手動検証の計画を提示する。実機 IDE の確認は HQ へ委譲する
  - [x] 検証レポートを `git notes` で対象コミットへ付与し、`plan.md` に `[checkpoint: 08cf57b]` を記録する

## Phase: Review Fixes
- [x] Task: Apply review suggestions a2f8d56
  - [x] [Medium] `ProjectPath` の大文字小文字無視を Windows のみに限定し、`hashCode` も同じ分岐にした。`equals` は大小文字区別 OS で厳密比較する
  - [x] [Medium] `ProjectPathTest` の大文字小文字テストを OS 条件で切り替え、`os.name` を切り替えて両方の分岐を検証するテストを追加した
  - [x] [Low] `CloseProjectTool` で `JsonPrimitive.isString` を確認し、数値・真偽値の `projectPath` を引数異常として扱うテストを追加した
  - [x] [Low] `IntelliJProjectCloserTest` の一時ディレクトリをフィールドで保持し、`tearDown` で `NioFiles.deleteRecursively` により削除するテストを追加した
  - [x] red 確認（3 件の新規テストが失敗）→ green → `CI=true ./gradlew ktfmtCheck` / `test --rerun-tasks` / `check` / `verifyPlugin` がすべて成功（15 suites / 86 tests / 0 failures / 0 errors）

## Phase: README への MCP 接続設定の記載
- [x] Task: README へ MCP 接続設定を記載する (16fbb5f)
  - [x] `README.md` と `README.ja.md` へ MCP 接続設定（エンドポイント、OpenCode / Junie の設定例、確認手順、注意点）を記載した
  - [x] 根拠は HQ の明示指示（「MCP の設定方法を README.md に記載しよう」「README.md は英語で記載して」「README.ja.md を作って」）である
  - [x] 対応コミット `1365cb2`（日本語での初回記載）と `b66b014`（英語化と README.ja.md の追加）、および読みやすさ修正 `16fbb5f`（README.md の英語統一と Development 構造の追加）
