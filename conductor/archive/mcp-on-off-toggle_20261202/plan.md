# 実装計画: MCP サーバーの ON/OFF 切り替え

Issue #15 および [spec.md](./spec.md) に基づく実装計画である。各タスクは `conductor/workflow.md` の Standard Task Workflow（red / green / refactor の TDD）に従う。

## アーキテクチャ設計

既存の 4 層（`UI -> App -> Domain <- Infra`）を維持し、レイヤーごとの変更点は次のとおり。

- `Domain`（変更のみ、新規ファイルなし）: `McpServerStateModel` に停止要求の判定 `requestStop()` を追加する。起動の冪等ガードと同じ場所へ停止の冪等ガードも集約し、`App` 層へ状態遷移の重複判定を分散させない。`NOT_STARTED` での停止要求は何もしない（冪等）。`STARTING` / `RUNNING` / `FAILED` の停止要求は `NOT_STARTED` へ戻すことを許可する。
- `App`（`services`、`startup`）:
  - `McpServerSettingsService` に `enabled: Boolean`（既定 `true`）を追加し、`State` へ保存して永続化する。
  - `McpServerService` に `requestStop()` と `applyEnabled(enabled)` を追加する。`requestStop()` は既存の `disposed` フラグと同じ AtomicBoolean ベースの停止要求フラグで制御し、`coroutineScope.launch` で `lifecycle.stop()` と `stateModel.markStopped()` を実行して EDT をブロックしない。`STARTING` 中の停止要求は既存の `dispose` 競合処理と同じ位置でフラグを検出し、起動完了後に停止する。`applyEnabled(enabled)` は `requestStart()` / `requestStop()` への分岐と切替ログの記録を担うユースケースである。
  - `McpServerStartupActivity` は `McpServerSettingsService.enabled` が `true` のときのみ `requestStart()` を呼ぶ。
- `UI`（`settings`）: `McpServerSettingsConfigurable` にチェックボックスを追加し、`bindSelected(settings::enabled)` で永続化へ束縛する。適用（OK / Apply）時に `applyEnabled` へサーバーの起動・停止を依頼する。チェックボックスの初期値と `isModified()` / `reset()` は `bindSelected` の標準動作に任せる。
- `Infra`: 変更なし。`McpServerLifecycleImpl` の `@Synchronized` な `start` / `stop` をそのまま利用する。
- リソース: `MyBundle.properties` に ON/OFF のラベル文言を英語で追加する。

## Phase 1: 有効状態の永続化 [checkpoint: 9e92b38]

担当レイヤーは `App`（`McpServerSettingsService`）。FR-2 を実装する。

実行メモ: `check` タスクは `--tests` オプションを受け付けないため、個別テストの実行は `test --tests` に読み替えた。

- [x] Task: 有効状態のテストを red で追加する (9e92b38)
  - [x] `McpServerSettingsServiceTest` に `enabled` の初期値が `true` であるテストを追加する
  - [x] `getState()` が `enabled` を状態へ書き出すテストを追加する
  - [x] `loadState()` が保存済みの `enabled` を復元するテストを追加する
  - [x] `CI=true ./gradlew test --tests "com.github.naoyukik.idecontrolmcp.services.McpServerSettingsServiceTest"` を実行し、テストが失敗することを確認する
- [x] Task: 有効状態の永続化を実装する（green） (9e92b38)
  - [x] `McpServerSettingsService` に `enabled: Boolean = true` を追加する
  - [x] `State` クラスに `enabled` フィールドを追加し、`getState()` / `loadState()` を更新する
  - [x] `CI=true ./gradlew test --tests "com.github.naoyukik.idecontrolmcp.services.McpServerSettingsServiceTest"` を実行し、テストが通ることを確認する
- [x] Task: リファクタリングを行う (9e92b38)
  - [x] 永続化の処理がポートの既存処理と重複なく整えられているか確認し、必要なら整理する
  - [x] `CI=true ./gradlew check` を実行して全体の回帰を確認する
- [x] Task: コミット前の書式検証を行う (9e92b38)
  - [x] `CI=true ./gradlew ktfmtCheck` を実行する
  - [x] 未整形が検出された場合は `CI=true ./gradlew ktfmtFormat` を実行し、あらためて `CI=true ./gradlew ktfmtCheck` が通ることを確認する（未整形なし）
- [x] Task: 変更をコミットする (9e92b38)
  - [x] ステージして `feat(settings): Persist MCP server enabled state` をコミットする
  - [x] `git notes add` でタスクの要約をコミットへ付与する
  - [x] `plan.md` の該当タスクを `[x]` に更新し、コミットハッシュを記録してコミットする
- [x] Task: Phase Verification & Checkpoint（workflow.md に従う） (9e92b38)
  - [x] 変更ファイルへ対応するテストが存在することを確認する
  - [x] `CI=true ./gradlew check` と `CI=true ./gradlew verifyPlugin` を実行して自動テストの通過を確認する
  - [x] 手動検証の計画を提示する。実機 IDE の確認は HQ へ委譲する
  - [x] 検証レポートを `git notes` で対象コミットへ付与し、`plan.md` に `[checkpoint: 9e92b38]` を記録する

## Phase 2: ON/OFF によるライフサイクル制御とログ [checkpoint: 4a24461]

担当レイヤーは `Domain`（`McpServerStateModel`）と `App`（`McpServerService`、`McpServerStartupActivity`）。FR-3、FR-4、FR-5 を実装する。

- [x] Task: 停止要求のドメインテストを red で追加する (4a24461)
  - [x] `McpServerStateModelTest` に `requestStop()` のテストを追加する。`NOT_STARTED` では停止せず `false` を返すこと、`RUNNING` / `FAILED` では停止を受け入れ `NOT_STARTED` へ戻すことを検証する
  - [x] `CI=true ./gradlew test --tests "com.github.naoyukik.idecontrolmcp.domain.McpServerStateModelTest"` を実行し、テストが失敗することを確認する
- [x] Task: 停止要求のドメインモデルを実装する（green） (4a24461)
  - [x] `McpServerStateModel` に `requestStop()` を追加する
  - [x] `CI=true ./gradlew test --tests "com.github.naoyukik.idecontrolmcp.domain.McpServerStateModelTest"` を実行し、テストが通ることを確認する
- [x] Task: サービスの停止・切替テストを red で追加する (4a24461)
  - [x] `McpServerServiceTest` に `requestStop()` のテストを追加する。`RUNNING` で停止すると `lifecycle.stop()` が呼ばれ `NOT_STARTED` へ戻ることを検証する
  - [x] `NOT_STARTED` での `requestStop()` が停止処理を呼ばないテストを追加する
  - [x] `FAILED` で `requestStop()` を呼ぶと `NOT_STARTED` へ戻るテストを追加する
  - [x] `STARTING` 中の `requestStop()` が起動完了後に停止することを検証するテストを、既存の `testDisposeDuringStartupStopsServerAfterStartCompletes` と同じラッチ方式で追加する
  - [x] `applyEnabled(true)` が起動し、`applyEnabled(false)` が停止することを検証するテストを追加する
  - [x] `CI=true ./gradlew test --tests "com.github.naoyukik.idecontrolmcp.services.McpServerServiceTest"` を実行し、テストが失敗することを確認する
- [x] Task: サービスの停止・切替を実装する（green） (4a24461)
  - [x] `McpServerService` に停止要求フラグを追加し、`requestStart()` のコルーチン内で既存の `disposed` チェックと同じ位置に停止要求の判定を加える
  - [x] `requestStop()` を実装する。停止は `coroutineScope.launch` で `lifecycle.stop()` と `stateModel.markStopped()` を実行し、EDT をブロックしない
  - [x] `applyEnabled(enabled)` を実装する。`true` で `requestStart()`、`false` で `requestStop()` へ分岐し、切替を INFO ログへ記録する
  - [x] `CI=true ./gradlew test --tests "com.github.naoyukik.idecontrolmcp.services.McpServerServiceTest"` を実行し、テストが通ることを確認する
- [x] Task: 起動ガードのテストを red で追加する (4a24461)
  - [x] `McpServerStartupActivityTest` に、`enabled = false` で `execute` を呼んでもサーバーが起動しない（`NOT_STARTED` のまま）テストを追加する
  - [x] `CI=true ./gradlew test --tests "com.github.naoyukik.idecontrolmcp.startup.McpServerStartupActivityTest"` を実行し、テストが失敗することを確認する
- [x] Task: 起動ガードを実装する（green） (4a24461)
  - [x] `McpServerStartupActivity` で `McpServerSettingsService.enabled` を確認してから `requestStart()` を呼ぶ
  - [x] `CI=true ./gradlew test --tests "com.github.naoyukik.idecontrolmcp.startup.McpServerStartupActivityTest"` を実行し、テストが通ることを確認する
- [x] Task: リファクタリングを行う (4a24461)
  - [x] 停止要求フラグと `disposed` の判定が重複なく整理されているか確認し、必要なら共通化する（`shouldAbortStart()` に集約）
  - [x] ログメッセージが既存の `MCP server started at ...` と同じ書式に揃っているか確認する
  - [x] `CI=true ./gradlew check` を実行して全体の回帰を確認する
- [x] Task: コミット前の書式検証を行う (4a24461)
  - [x] `CI=true ./gradlew ktfmtCheck` を実行する
  - [x] 未整形が検出されたため `CI=true ./gradlew ktfmtFormat` を実行し、あらためて `CI=true ./gradlew ktfmtCheck` が通ることを確認する
- [x] Task: 変更をコミットする (4a24461)
  - [x] ステージして `feat(server): Stop and start MCP server on enabled toggle` をコミットする
  - [x] `git notes add` でタスクの要約をコミットへ付与する
  - [x] `plan.md` の該当タスクを `[x]` に更新し、コミットハッシュを記録してコミットする
- [x] Task: Phase Verification & Checkpoint（workflow.md に従う） (4a24461)
  - [x] 変更ファイルへ対応するテストが存在することを確認する
  - [x] `CI=true ./gradlew check` と `CI=true ./gradlew verifyPlugin` を実行して自動テストの通過を確認する
  - [x] 手動検証の計画を提示する。実機 IDE の確認は HQ へ委譲する
  - [x] 検証レポートを `git notes` で対象コミットへ付与し、`plan.md` に `[checkpoint: 4a24461]` を記録する

## Phase 3: トグル UI とドキュメント整備 [checkpoint: 6096756]

担当レイヤーは `UI`（`settings`）。FR-1 を実装し、仕様変更を Conductor ドキュメントへ反映する。

- [x] Task: トグル UI のテストを red で追加する (6096756)
  - [x] `McpServerSettingsConfigurableTest` に、保存済みの `enabled = false` でチェックボックスが未選択として表示されるテストを追加する
  - [x] チェックボックスの切替で `isModified()` が `true` を返すテストを追加する
  - [x] `panel.apply()` で `enabled` が設定へ保存され、`applyEnabled` へ切替が依頼されるテストを追加する
  - [x] `CI=true ./gradlew test --tests "com.github.naoyukik.idecontrolmcp.settings.McpServerSettingsConfigurableTest"` を実行し、テストが失敗することを確認する
- [x] Task: トグル UI を実装する（green） (6096756)
  - [x] `McpServerSettingsConfigurable` に `checkBox(...).bindSelected(settings::enabled)` の行をポート行より前に追加する
  - [x] 適用時に `McpServerService.applyEnabled(settings.enabled)` を呼ぶ。パネル生成時に `onApply` コールバックで登録する。テストで `bindSelected` の反映が `onApply` より先であることを確認できたため、`BoundConfigurable.apply()` のオーバーライドは不要と判断する
  - [x] `MyBundle.properties` に ON/OFF のラベル文言を英語で追加する
  - [x] `CI=true ./gradlew test --tests "com.github.naoyukik.idecontrolmcp.settings.McpServerSettingsConfigurableTest"` を実行し、テストが通ることを確認する
- [x] Task: Conductor ドキュメントを更新する (6096756)
  - [x] `conductor/product.md` の現状記述へ ON/OFF 切替と永続化を反映する
- [x] Task: リファクタリングを行う (6096756)
  - [x] 既存のポート行と新しいチェックボックス行で文言キーと検証の構造が一貫しているか確認する
  - [x] `CI=true ./gradlew check` を実行して全体の回帰を確認する
- [x] Task: コミット前の書式検証を行う (6096756)
  - [x] `CI=true ./gradlew ktfmtCheck` を実行する
  - [x] 未整形が検出されたため `CI=true ./gradlew ktfmtFormat` を実行し、あらためて `CI=true ./gradlew ktfmtCheck` が通ることを確認する
- [x] Task: 変更をコミットする (6096756)
  - [x] ステージして `feat(settings): Add MCP server on/off toggle to settings page` をコミットする
  - [x] `git notes add` でタスクの要約をコミットへ付与する
  - [x] `plan.md` の該当タスクを `[x]` に更新し、コミットハッシュを記録してコミットする
- [x] Task: Phase Verification & Checkpoint（workflow.md に従う） (6096756)
  - [x] 変更ファイルへ対応するテストが存在することを確認する
  - [x] `CI=true ./gradlew check` と `CI=true ./gradlew verifyPlugin` を実行して自動テストの通過を確認する
  - [x] 手動検証の計画を提示する。実機 IDE の確認は HQ へ委譲する
  - [x] 検証レポートを `git notes` で対象コミットへ付与し、`plan.md` に `[checkpoint: 6096756]` を記録する

## Phase: Review Fixes

- [x] Task: Apply review suggestions a3365dc
  - High: ポート検証失敗時に `onApply` が発火してサーバーが起動する問題を修正。`BoundConfigurable.apply()` オーバーライドへ移し、検証成功時のみ設定とサーバー状態を変更する
  - Medium: 起動中の OFF 直後に ON すると停止要求が失われる問題を修正。トークンと `CompletableDeferred` で起動・停止を直列化し、古い停止が新しい起動の状態を上書きしないようにした
  - Low: 状態変更が実際に起きた場合のみ切替ログを記録し、有効化ログへ実際の設定ポートを使用する
  - 回帰テスト: `testApplyDoesNotToggleServerWhenPortValidationFails`、`testStopThenStartDuringStartupKeepsNewServerRunning`
  - 検証: `CI=true ./gradlew check` と `CI=true ./gradlew verifyPlugin` が成功。ktfmtFormat 後に ktfmtCheck 成功

## Phase: PR Review Fixes (独立レビュー / PR #33)

PR #33 に投稿された 3 件の non-blocking 所見を吟味した。全体レビュー（REST ID 6182705730）は Critical / High なし、マージ阻害要件なしという結論だった。

- [x] Task: todo (Medium) FR-5 の切替ログを検証する自動テストを追加する
  - `Logger.Factory` を差し替えて INFO ログを捕捉する `RecordingLogger` をテストへ追加した
  - `testApplyEnabledLogsStateChanges` で `MCP server started at ...`、`MCP server enabled at ...`、`MCP server disabled at ...` を検証する
  - 既存実装でログは出力されており、本テストは回帰防止のための検証追加である（追加前に red は生じない）
- [x] Task: suggestion (Low) 検証失敗時に `ConfigurationException` を投げる
  - `BoundConfigurable.apply()` で `validateAll()` の最初のエラーメッセージを付けて例外を投げるよう変更した
  - IDE がエラーを表示しダイアログを維持するため、無言で変更が破棄される問題を解消する
  - `testApplyReportsValidationErrorAndDoesNotToggleServer` で例外メッセージとサーバー状態の未変更を検証する
- [x] Task: note (範囲外) テストフィクスチャの `postStartupActivity` 依存は将来課題として記録する
  - 先行トラック由来のテスト基盤で本 PR の差分ではないため、今回は対応しない
  - 並列ビルド時のポート衝突リスクは、将来のテスト基盤整理時に検討する
- [x] Task: 検証とコミット
  - `CI=true ./gradlew ktfmtCheck`、`CI=true ./gradlew check`、`CI=true ./gradlew verifyPlugin` を実行して成功を確認する
  - 差分を監査してから `fix:` コミットを作成し、push する
