# Evidence Report: MCP サーバーの ON/OFF 切り替え (Issue #15)

`autonomous-researcher` の Step 1-4 に従った実装前調査の記録である。本レポートをインプットとして実装を進める。

## 1. Discovery Summary (Step 1)

- **[Problem Statement]**: MCP サーバーの ON/OFF を IDE 内で切り替えられない。サーバーは IDE 起動時に無条件で起動するため、利用者がサーバーを止めたい場合に手段がない。
- **[Scope]**: 設定ページへの ON/OFF トグル UI 追加、有効・無効状態の App スコープでの永続化、OFF 適用時のサーバー停止と ON 適用時の起動、状態変更のログ記録。
- **[Non-Goals]**: ツールウィンドウや通知バルーンからの切替、`FAILED` 状態からの自動再試行、MCP ツールの公開、README と `plugin.xml` 説明文の更新。
- **[Constraints]**:
    - 依存方向は `UI -> App -> Domain <- Infra`。`Domain` は IntelliJ Platform 非依存の純粋 Kotlin（`conductor/code_styleguides/architecture_rules.md`）。
    - Issue #13 の起動の冪等ガイド・`FAILED` 状態・`dispose` 停止の構造を壊さない。
    - Issue #14 のポート設定 UI と `PersistentStateComponent` による永続化の仕組みを再利用する。
    - EDT をブロックしない（`McpServerLifecycleImpl.stop()` は `runBlocking` を含むため、設定ページからの適用では非同期に呼ぶ）。
    - UI 文言は英語、Conductor 成果物は日本語（`conductor/product-guidelines.md`）。
- **[Success Criteria]**:
    1. 設定ページで ON/OFF を切り替えられる。
    2. 有効・無効が IDE 再起動後も維持され、無効のまま再起動するとサーバーが起動しない。
    3. OFF 時にサーバーが停止している。

## 2. Codebase Findings (Step 2)

- **[Similar Implementations]**:
    - `src/main/kotlin/com/github/naoyukik/idecontrolmcp/settings/McpServerSettingsConfigurable.kt:23-65`:
      `BoundConfigurable` + Kotlin UI DSL の `panel` でポート設定 UI を構築する既存パターン。`intTextField().bindIntText(settings::port)` と `validationOnApply` が本件のチェックボックス追加の直接の参照先。
    - `src/main/kotlin/com/github/naoyukik/idecontrolmcp/services/McpServerSettingsService.kt:15-43`:
      `PersistentStateComponent<McpServerSettingsService.State>` による App スコープ永続化の既存パターン。`mcpServerSettings.xml` へ保存し、範囲外の値は既定値へ戻す。`enabled` もこの構造へ乗せる。
    - `src/main/kotlin/com/github/naoyukik/idecontrolmcp/services/McpServerService.kt:40-74`:
      `requestStart()` の冪等ガイドと `disposed` フラグ（`AtomicBoolean`）による起動中 `dispose` の競合制御。OFF 要求の競合制御はこのパターンを拡張する。
    - `src/main/kotlin/com/github/naoyukik/idecontrolmcp/domain/McpServerStateModel.kt:21-45`:
      起動の重複判定を `Domain` に集約する既存構造。`markStopped()` は状態を無条件に `NOT_STARTED` へ戻すため、`FAILED` での OFF でもそのまま再利用できる。
    - `src/main/kotlin/com/github/naoyukik/idecontrolmcp/startup/McpServerStartupActivity.kt:9-13`:
      IDE 起動時に `requestStart()` を呼ぶ唯一の呼び出し元。`enabled` ガイドはここへ置く。
    - `src/test/kotlin/com/github/naoyukik/idecontrolmcp/services/McpServerServiceTest.kt:210-256`:
      `testDisposeDuringStartupStopsServerAfterStartCompletes` の `CountDownLatch` 方式。起動中の停止要求のテストも同じ方式で書ける。
- **[Architecture and Dependency Notes]**:
  - `McpServerService`（App）は `service<McpServerLifecycle>()` と `service<McpServerSettingsService>()` を App 内で解決しており、`Infra` の具象を参照しない。本件もこの構造を踏襲する。
  - `plugin.xml:23-30` が `applicationService` として `McpServerLifecycle` と `McpServerPortAvailability` を `testServiceImplementation` 付きで登録しており、テストでの差し替え（`replaceService`）が確立している。
- **[Reusable Components]**:
  - `PersistentStateComponent` の State クラス（`McpServerSettingsService.State`）へフィールド追加するだけで boolean の永続化が完成する。
  - `bindSelected` 拡張（Kotlin UI DSL 標準）が `isModified()` / `reset()` を自動サポートするため、UI 側の追加コードは最小で済む。
  - `McpServerStateModel` の `@Synchronized` な状態遷移と、`disposed` と同じ `AtomicBoolean` 方式のフラグ管理。
- **[Estimated Impact Area]**:
  - 変更: `McpServerSettingsService`、`McpServerService`、`McpServerStartupActivity`、`McpServerStateModel`、`McpServerSettingsConfigurable`、`MyBundle.properties`、対応する各テスト。
  - 変更しない: `McpServerLifecycle`、`McpServerLifecycleImpl`（`Infra`）、`plugin.xml`（サービス登録に追加なし）、`NoOpMcpServerLifecycle`。

## 3. Clarifying Questions (Step 3)

- **[Open Questions]**（Step 1 時点）:
    1. トグル UI を既存の `IDE Control MCP` ページに置くか、別ページを新設するか。
    2. `enabled` の既定値はどちらにするか。
    3. ON/OFF の適用は設定の OK / Apply 経由か、チェックボックス操作の即時反映か。
    4. IDE 起動時の自動起動ガイドを `McpServerStartupActivity` 側に置くか、`requestStart()` 内に置くか。
    5. `STARTING` 中に OFF が要求された場合の競合処理。
    6. `FAILED` 状態で OFF を適用した場合の挙動。
    7. 状態変更の通知（通知バルーン）の要否。
- **[User Answers / Delegations]**:
  1. 既存ページに配置する（委任に基づく判断）。同一関心事の設定を 1 ページへ集約する UX 原則、および Issue #14 が既にそのページを新設している事実から、別ページ新設の利益はない。
  2. 既定値は `true`（委任に基づく判断）。既存ユーザーは ON 相当で利用しているため、`false` にすると既存動作（起動時の自動起動）を破壊する。
  3. OK / Apply 経由（委任に基づく判断）。IntelliJ の設定 UI 標準の対話モデルであり、ポート設定も同じ Apply ベースのため一貫する。
  4. `McpServerStartupActivity` 側（委任に基づく判断）。`requestStart()` の呼び出し元は現時点で `McpServerStartupActivity` だけであるため、ガイドを 1 箇所に置く方が差分最小でテスト影響も小さい。
  5. 既存の `disposed` フラグと同じ `AtomicBoolean` の停止要求フラグで制御する（委任に基づく判断）。`requestStart()` のコルーチン内で `disposed` と同じ位置にチェックを加え、起動完了後に停止する。`testDisposeDuringStartupStopsServerAfterStartCompletes` と同じ方式で検証する。
  6. `markStopped()` の無条件遷移で `NOT_STARTED` へ戻す（委任に基づく判断）。`FAILED` は解除され、次の ON で再試行できる。`lifecycle.stop()` はエンジン未起動なら何もしないため安全。
  7. 不要（委任に基づく判断）。Issue #15 はログ記録のみを要求している。設定ページのチェックボックス自身が状態を示すため、通知はスコープ外とする。
- **[Unresolved Items]**: なし。設計判断はすべて既存実装と一次情報で確定した。

## 4. 将来の修正で期待される挙動 (Expected Behavior)

- 設定ページ（Settings | AI | IDE Control MCP）に ON/OFF のチェックボックスが表示され、初期値は保存済みの `enabled` を反映する。
- OK / Apply で `enabled` が `mcpServerSettings.xml` へ永続化される。`true` ならサーバーが起動し、`false` ならサーバーが停止する。
- OFF 適用時、サーバーは停止しクライアントは接続できなくなる。ON 適用時、設定ポートで起動する。
- IDE 起動時、`enabled = false` なら `McpServerStartupActivity` は起動要求を出さない。
- `STARTING` 中に OFF が要求された場合、起動処理の完了後に停止が反映され、管理外のサーバーが残らない。
- `FAILED` 中に OFF が要求された場合、状態は `NOT_STARTED` へ戻り、次の ON で起動を再試行できる。
- ON と OFF の切替が INFO レベルのログへ記録される。
- 停止処理は EDT をブロックしない。

## 5. Architecture Options (Step 4)

### Option A: Minimal Changes

- **[Change Targets]**: `McpServerSettingsService`（`enabled` 追加）、`McpServerSettingsConfigurable`（チェックボックス追加、UI から `requestStart` / 停止を直接呼ぶ）、`McpServerStartupActivity`（ガード）。
- **[Pros]**: 変更ファイルが最少。既存テストへの影響が最小。
- **[Cons/Risks]**: 起動・停止の分岐とログが UI 層へ散らばる。`STARTING` 中の競合制御が `disposed` の処理と重複実装になり、`McpServerService` 内部のレースに UI が結合する。
- **[Validation Plan]**: `McpServerSettingsServiceTest`、`McpServerSettingsConfigurableTest` への追加。

### Option B: Clean Architecture

- **[Change Targets]**: `McpServerStateModel`（`requestStop()` 追加）、`McpServerService`（`requestStop()` と `applyEnabled()` 追加）、`McpServerStartupActivity`（`enabled` ガード）、`McpServerSettingsService`（`enabled` 追加）、`McpServerSettingsConfigurable`（`bindSelected` と `onApply`）。
- **[Pros]**: 停止ガードが起動ガイドと同じ `Domain` / `App` 構造に乗る。切替の分岐とログが `applyEnabled()` の 1 箇所へ集約される。UI は表示と入力の変換だけを担う。既存の冪等ガイド、`FAILED` 状態、`dispose` 停止をすべて温存する。
- **[Cons/Risks]**: 変更ファイルが最多。`requestStart()` のコルーチンへ停止要求チェックを加えるため、既存テストの回帰確認が必要。
- **[Validation Plan]**: `McpServerStateModelTest`、`McpServerServiceTest`、`McpServerStartupActivityTest`、`McpServerSettingsConfigurableTest`、`McpServerSettingsServiceTest` への追加。`STARTING` 中の競合は既存のラッチ方式で検証する。

### Option C: Pragmatic Balance

- **[Change Targets]**: `McpServerStateModel`（`requestStop()` 追加）、`McpServerService`（`requestStop()` 追加）、UI が `enabled` 保存後に `requestStart` / `requestStop` を個別に呼ぶ。
- **[Pros]**: `applyEnabled()` の新設が不要で App 層の追加を 1 メソッドに抑えられる。
- **[Cons/Risks]**: 切替ログの記録場所が UI 側へ残り、分岐とログの集約点が失われる。UI と App の責務境界が曖昧になる。
- **[Validation Plan]**: `McpServerServiceTest` と `McpServerSettingsConfigurableTest` への追加。

- **[Recommended Option]**: **Option B (Clean Architecture)**
- **[Reason]**: 評価軸（既存構造の非破壊性、依存方向規約、競合安全性、テスト容易性）のすべてで優位だからである。本プロジェクトのアーキテクチャ規則は `UI` を「表示と入力の変換だけ」に限定しており、起動・停止のユースケース調整は `App` の責務である。Option B だけがこの責務分離を満たす。主リスクである `STARTING` 中の OFF のレースも、既存 `disposed` と同じ `AtomicBoolean` パターンで制御でき、既存テストと同じラッチ方式で検証できる。

## 6. 推奨される実装方針 (Implementation Strategy)

- **[Architecture Alignment]**: `Domain`（`McpServerStateModel.requestStop()`）→ `App`（`McpServerService.requestStop()` / `applyEnabled()`、`McpServerSettingsService.enabled`、`McpServerStartupActivity` のガード）→ `UI`（`McpServerSettingsConfigurable` の `bindSelected` + `onApply`）→ リソース（`MyBundle.properties`）。`Infra` は変更しない。
- **[Logic Changes]**:
    1. `McpServerSettingsService` へ `enabled: Boolean = true` を追加し、`State` へ保存・復元する。
    2. `McpServerStateModel` へ `requestStop()` を追加する。`NOT_STARTED` では `false` を返し、それ以外は `NOT_STARTED` へ戻すことを許可する。
    3. `McpServerService` へ停止要求フラグを追加し、`requestStart()` のコルーチン内で `disposed` チェックと同じ位置に検出を加える。`requestStop()` は `coroutineScope.launch` で `lifecycle.stop()` と `stateModel.markStopped()` を実行する。`applyEnabled(enabled)` は分岐と INFO ログを担う。
    4. `McpServerStartupActivity` は `enabled` が `true` のときのみ `requestStart()` を呼ぶ。
    5. `McpServerSettingsConfigurable` は `checkBox(...).bindSelected(settings::enabled)` をポート行より前に追加し、`onApply` で `applyEnabled(settings.enabled)` を呼ぶ。
- **[Validation Plan]**: TDD で各レイヤーのテストを先に red で追加する。Phase 1 は永続化、Phase 2 はライフサイクル制御とログ、Phase 3 はトグル UI とドキュメント整備。各 Phase のコミット前に `CI=true ./gradlew ktfmtCheck` を通す。手動検証は IDE 実機で ON/OFF の切替、再起動後の状態維持、OFF 時の接続不可を確認する。

## 7. Evidence and Alignment

- **[Source URLs]**:
    - URL: https://github.com/jetbrains/intellij-sdk-docs/blob/main/topics/basics/persisting_state_of_components.md （Context7 経由、調査日 2026-12-02）
    - URL: https://github.com/jetbrains/intellij-sdk-docs/blob/main/topics/user_interface_components/kotlin_ui_dsl.md （Context7 経由、調査日 2026-12-02）
- **[Research Date]**: 2026-12-02
- **[Key Findings]**:
    - `PersistentStateComponent` が永続化できる型に boolean が含まれる。State クラスはデフォルトコンストラクタ必須で、既定の状態を返す必要がある。既存の `McpServerSettingsService.State` パターンをそのままフィールド追加で拡張できる。
    - Kotlin UI DSL の `checkBox(...).bindSelected(property)` は `DialogPanel.apply()` が呼ばれたときにのみプロパティへ反映され、`isModified()` / `reset()` は自動サポートされる。`Panel.onApply` / `Cell.onApply` コールバックで Apply 時の追加処理（サーバーの起動・停止）を登録できる。
    - 上記 2 点から、ON/OFF の適用を OK / Apply ベースにする設計は SDK 標準の動作と一致する。
- **[Local Constraint Alignment]**:
    - `conductor/code_styleguides/architecture_rules.md` との整合: `Domain` へは IntelliJ Platform の import を追加しない（`McpServerStateModel` の変更は純粋 Kotlin のまま）。サービスの命名規約（`〜Service`）、パッケージ構造（`services` / `startup` / `settings` / `domain`）から層への対応も維持する。新規パッケージは新設しないため、層とパッケージの対応表の更新は不要。
    - `conductor/product-guidelines.md` との整合: UI 文言は英語で `MyBundle.properties` へ追加する。エラー文言ではなくラベルのため、既存キーの命名（`mcp.settings.*`）に合わせる。
- **[Potential Regressions]**:
    - `requestStart()` のコルーチンへチェックを加えるため、既存の起動・`dispose` 系テスト（`McpServerServiceTest`）の回帰確認が必須。
    - `McpServerStartupActivityTest` は App サービスの実インスタンスを使うため、`enabled` の初期値（`true`）が既存テストの前提と一致することを確認する。
    - `PersistentStateComponent` の既存 XML（`mcpServerSettings.xml`）へ `enabled` が 1 フィールド増えるだけのため、既存ユーザーの保存ファイルとの互換性は保たれる。
- **[Residual Risks / Unknowns]**:
    - `bindSelected` の反映と `onApply` コールバックの実行順序は SDK 実装に依存する。Phase 3 の実装時に `panel.apply()` 後の `settings.enabled` の値で `applyEnabled` を呼ぶ順序をテストで検証する。順序が保証できない場合は `BoundConfigurable.apply()` のオーバーライドへ切り替える。
    - `STARTING` 中の OFF 要求で、`requestStop()` のコルーチンと `requestStart()` のコルーチンが `lifecycle` の `@Synchronized` を跨ぐ順序。既存の `dispose` 競合テストと同じ方式で起動完了後の停止を検証し、管理外のサーバーが残らないことを確認する。

## Sequential Thinking Checkpoints Summary

- **Step 1 完了時**: 要求、成功条件、制約、8 項目の未確定事項を整理した。未確定事項はすべて既存実装と一次情報で解決可能と判断した。
- **Step 3 開始前**: 8 項目の未確定事項について、既存コードの構造（`disposed` パターン、`markStopped` の冪等性、`bindSelected` の標準動作）に基づく回答案を確定した。通知バルーンはスコープ外と判断した。
- **Step 4 開始前**: 3 類型の比較軸（非破壊性、依存方向、競合安全、テスト容易性）を確定し、Option B を推奨と判断した。主リスク（`STARTING` 中の OFF のレース）の検証方針を確定した。
