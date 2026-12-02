# Evidence Report: MCP ポート設定 UI (Issue #14)

`autonomous-researcher` の Step 1-4 に基づく実装前調査の記録である。
Step 3 の質問は HQ から「推奨の提案でプランを作成して良い」と委任を受けているため、
本レポート記載の推奨判断を採用した。

## 1. Discovery Summary (Step 1)

- **Problem Statement**:
  MCP サーバーの待ち受けポートは `McpServerEndpoint.PORT = 3000` の定数固定である
  (`src/main/kotlin/com/github/naoyukik/idecontrolmcp/domain/McpServerEndpoint.kt:11`)。
  利用者がポートを設定・保存する手段がなく、既存サービスとのポート衝突を回避できない
  (Issue #14 背景)。
- **Scope**:
  - プラグイン設定画面 (Settings | AI) へのポート番号入力欄の追加
  - 入力値の検証 (有効範囲、重複ポート)
  - 設定値の永続化と IDE 再起動後の維持
  - 保存したポートを次回の MCP サーバー起動時に読み込む反映処理
  - Issue #13 実装 (起動・停止処理) との整合
  - 不正な値が入力された場合の利用者への通知
- **Non-Goals**:
  - 実行中サーバーの動的再起動・ホットリロード (Issue は「次回の MCP サーバー起動時に読み込まれる」と明記)
  - 手動の起動・停止 UI (Issue #13 のスコープ外方針を維持)
  - ホストとパスの設定化
  - プロジェクトごとの個別ポート (サーバーは App スコープで 1 つのみ)
  - Marketplace 公開、署名
- **Constraints**:
  - Kotlin 2.4.21 / Java 21 / IntelliJ Platform 2026.3 (`conductor/tech-stack.md:7-9`)
  - 4 層アーキテクチャ (UI / App / Domain / Infra) と依存方向
    (`conductor/code_styleguides/architecture_rules.md:11-23`)
  - UI 文言は英語 (`conductor/product-guidelines.md:5`)
  - UI スレッドをブロックしない (`architecture_rules.md:35`)
  - TDD (Red -> Green -> Refactor) と Pre-Commit Formatting (`conductor/workflow.md:3,14-18`)
  - CI ゲートは `check` と `verifyPlugin` (`conductor/tech-stack.md:60`)
- **Success Criteria**:
  - 設定画面で MCP サーバーのポートを変更・保存できる
  - 保存した値が IDE 再起動後も維持され、次回のサーバー起動時に反映される
  - 範囲外の値は入力時点で、重複ポートは適用時点で通知され、保存できない
  - 設定変更が実行中のサーバーを再起動させない

## 2. Codebase Findings (Step 2)

- **Similar Implementations** (既存ライフサイクル実装):
  - `src/main/kotlin/com/github/naoyukik/idecontrolmcp/domain/McpServerEndpoint.kt:8-15`:
    `HOST = 127.0.0.1`、`PORT = 3000`、`PATH = /mcp` の定数と `url` 合成
  - `src/main/kotlin/com/github/naoyukik/idecontrolmcp/domain/McpServerLifecycle.kt:8-17`:
    `start()` / `stop()` / `isRunning` の境界インターフェース。ポートは引数を持たない
  - `src/main/kotlin/com/github/naoyukik/idecontrolmcp/infra/McpServerLifecycleImpl.kt:38-55`:
    `embeddedServer(CIO, host, port)` のバインド。port 参照は `McpServerEndpoint.kt:11` のみ
  - `src/main/kotlin/com/github/naoyukik/idecontrolmcp/services/McpServerService.kt:34-58`:
    `requestStart()` が冪等ガード付きで起動し、成功時に `McpServerEndpoint.url` をログ出力
  - `src/main/kotlin/com/github/naoyukik/idecontrolmcp/startup/McpServerStartupActivity.kt:9-13`:
    IDE 起動時に `requestStart()` を呼ぶ唯一の入口
  - `src/main/resources/META-INF/plugin.xml:15-21`:
    `postStartupActivity` と `applicationService` (Domain インターフェース + Infra 実装 +
    テスト差し替え実装) の登録例
- **Architecture and Dependency Notes**:
  - UI パッケージは `toolWindow`、`actions` のみ登録済み。設定画面用 `settings` パッケージは
    対応表 (`architecture_rules.md:45-56`) に未掲載のため、新設前に同表の更新が必要
  - `McpServerService` は `@Service(Service.Level.APP)` のアノテーション登録方式
    (plugin.xml への登録なし)。永続化サービスも同方式に従う
  - 現状の依存方向実測: `startup` -> `services`、`services` -> `domain`、`infra` -> `domain`。
    逆方向の参照なし
  - `McpServerServiceTest` (`services/McpServerServiceTest.kt:54-67`) は
    `replaceService` による `McpServerLifecycle` 差し替えパターンを持つ。ポート可否判定も
    同パターンで差し替え検証できる
- **Reusable Components**:
  - `MyBundle` (`com.github.naoyukik.idecontrolmcp.MyBundle`): 文言キー解決は UI 層で行う
    (`architecture_rules.md:58-63`)
  - `thisLogger()` パターン: ログ出力の標準手法
  - `BasePlatformTestCase`: App / Infra / UI テストの基盤 (`McpServerServiceTest.kt:17`)
  - `NoOpMcpServerLifecycle` (`infra/NoOpMcpServerLifecycle.kt:10`): テスト差し替え実装の登録様式
- **Estimated Impact Area**:
  - `src/main/kotlin/.../domain/`: `McpServerEndpoint` の引数化、`McpServerPort` と
    `McpServerPortAvailability` の新設、`McpServerLifecycle.start(port)` のシグネチャ変更
  - `src/main/kotlin/.../infra/`: `McpServerLifecycleImpl` のポート引数化、
    `McpServerPortAvailabilityImpl` の新設
  - `src/main/kotlin/.../services/`: `McpServerSettingsService` の新設、`McpServerService` の
    保存ポート読み込みと `currentPort` 公開
  - `src/main/kotlin/.../settings/`: `McpServerSettingsConfigurable` の新設 (UI 層)
  - `src/main/resources/META-INF/plugin.xml`: `applicationConfigurable` と `applicationService`
    (ポート可否判定) の登録
  - `src/main/resources/messages/MyBundle.properties`: 文言キー追加
  - `src/test/kotlin/...`: 上記各層のテスト追加・更新
  - `conductor/code_styleguides/architecture_rules.md`: 層とパッケージ対応表へ `settings` 追加

## 3. Clarifying Questions (Step 3)

- **Open Questions**:
  1. 有効ポート範囲の定義 (公式サンプルは 0-65535)
  2. 「重複ポート」検証の実装手段とタイミング
  3. ポート変更時の実行中サーバーへの影響 (即時反映か次回起動時か)
  4. 設定のスコープ (App レベルか Project レベルか)
  5. 設定値のレイヤー配置と永続化方式
  6. 不正値の通知手段 (インライン検証かバルーン通知か)
- **User Answers / Delegations** (委任を受けたため推奨判断を記載):
  1. **委任**。`1..65535` とする。公式サンプル (`validation_errors.md`) は 0-65535 を許容するが、
     port 0 は OS による一時ポート割当を意味し、固定エンドポイントの保存値として無意味なため除外する。
     1023 以下の特権ポートは Unix 系でバインド失敗の可能性があるが、失敗時は既存の起動失敗経路
     (FAILED 状態 + WARN ログ) で通知されるため検証では排除しない
  2. **委任**。適用時 (`validationOnApply`) に `ServerSocket` の bind 試行で判定する。
     入力のたびの実施は EDT 上の I/O 頻度が高いため行わない。bind 試行は localhost の
     一時ソケットのみに限定し、ミリ秒秩序で完了する
  3. **委任**。次回起動時に反映する。Issue 本文が「次回の MCP サーバー起動時に読み込まれる」と明記し、
     ゴールも「意図しない再起動が発生しないこと」と定めるため、実行中サーバーの再起動は行わない。
     設定画面に「次回サーバー起動時に反映される」旨のコメントを表示する
  4. **委任**。App レベルとする。サーバーが App スコープで 1 つであるため (Issue #13 の設計)、
     設定も App レベルで一元化する
  5. **委任**。App 層 `services` へ `PersistentStateComponent` 実装サービスを置く。
     既存の `McpServerService` と同じ `@Service(Service.Level.APP)` 方式に従う
  6. **委任**。設定画面のインライン検証エラー (`ValidationInfo`) とする。
     現行 IntelliJ Platform の設定 UI 標準 UX であり、OK / Apply をブロックして誤保存を防ぐ
- **Unresolved Items**:
  なし。ただし `BoundConfigurable` とパネル検証 (`validationOnApply`) の接続詳細は
  実装時の動作確認事項として残す (第 7 節 Residual Risks 参照)

## 4. 将来の修正で期待される挙動 (Expected Behavior)

- 正常系:
  - 設定画面 (Settings | AI) のポート欄に保存値が表示される
  - 有効なポートへ変更し OK / Apply を押すと保存され、`isModified` / `reset` が正しく動作する
  - IDE を再起動すると保存値が維持され、`McpServerService.requestStart()` がそのポートで
    サーバーを起動する。起動ログは `url(port)` を出力する
- 異常系:
  - 範囲外 (0、65536 以上、負数、非数値) の入力は入力時点でインラインエラーを表示し、
    適用できない
  - 他プロセスや実行中サーバー (自ポート以外) が占有するポートは適用時点でインラインエラーを
    表示し、適用できない
  - 実行中の自サーバーのポートは「重複」と判定しない (再保存を妨げない)
  - 永続化ファイルが範囲外の値を含む場合は既定値 3000 へ戻す (防御的処理)
  - 起動時のバインド失敗は Issue #13 と同じ経路 (FAILED 状態 + WARN ログ) で処理し、
    自動再試行やポート変更後の自動再起動は行わない

## 5. Architecture Options (Step 4)

### Option A: Minimal Changes

- **Change Targets**:
  `McpServerEndpoint` のみを可変化し、設定画面が同オブジェクトへ直接読み書き。
  検証・永続化ロジックも Configurable 内に実装
- **Pros**:
  変更ファイルが最少。既存呼び出し側の変更がほぼ不要
- **Cons/Risks**:
  `Domain` の定数オブジェクトが可変状態を持つため純粋性が崩れる。
  永続化 (`PersistentStateComponent`) と検証ルールが UI に集中し、依存方向 (UI -> Domain) は
  保たれるが責務境界が不明瞭。検証ロジックがプラットフォームテストに依存し単体テスト困難
- **Validation Plan**:
  プラットフォームテストのみで担保。カバレッジ目標の達成が困難

### Option B: Clean Architecture

- **Change Targets**:
  `Domain` に `McpServerPort` 値オブジェクトと `McpServerPortAvailability` 境界を定義。
  永続化も `Domain` の設定インターフェースとして定義し `Infra` で実装。
  `App` は仲介のみ。UI は薄く保つ
- **Pros**:
  全レイヤーの責務が最も明確。永続化も差し替え可能
- **Cons/Risks**:
  `PersistentStateComponent` は IntelliJ サービスとして振る舞うため、`Infra` 実装にすると
  既存の `McpServerService` (App サービス) との様式が不一致になる。
  実装量が Issue の規模に対して過大
- **Validation Plan**:
  Domain 純粋単体テスト + Infra プラットフォームテスト

### Option C: Pragmatic Balance (推奨)

- **Change Targets**:
  - `Domain`: `McpServerPort` (範囲ルール)、`McpServerPortAvailability` (可否判定の境界)、
    `McpServerLifecycle.start(port)` の引数化、`McpServerEndpoint.url(port)` の引数化
  - `App`: `McpServerSettingsService` (`PersistentStateComponent` の永続化サービス)、
    `McpServerService` が保存ポートを起動時に読み込む
  - `Infra`: `McpServerLifecycleImpl` のポート引数化、`McpServerPortAvailabilityImpl`
    (ServerSocket bind 試行)
  - `UI`: `McpServerSettingsConfigurable` (Kotlin UI DSL v2、検証は Domain ルールを利用)
- **Pros**:
  検証ルールが `Domain` に集約されプラットフォーム非依存の単体テストが可能。
  永続化は既存 App サービス様式と整合する。`Infra` は `Domain` 境界の実装のみに徹し、
  依存方向 (UI -> App -> Domain <- Infra) を完全に遵守する。
  Issue #13 実装への変更は `start(port)` の引数化と保存値の読み込みに最小化される
- **Cons/Risks**:
  `McpServerLifecycle.start` のシグネチャ変更が `NoOpMcpServerLifecycle`、テスト内 Fake、
  `McpServerService` に波及する。同一フェーズで一括更新し全テスト再実行で吸収する
- **Validation Plan**:
  Red -> Green -> Refactor を各フェーズで実施。
  Domain は純粋 JUnit、App / Infra / UI は `BasePlatformTestCase`、UI の検証判定は
  純粋関数として切り出して単体テストする

- **Recommended Option**: Option C
- **Reason**:
  Issue の規模に対する工数と品質の均衡が最も良い。特に (1) ポート範囲ルールの Domain 配置が
  「入力値の検証」要件をプラットフォーム非依存でテスト可能にする、(2) 永続化の App サービス配置が
  既存 `McpServerService` の様式と一致する、(3) `start(port)` 引数化により `Infra` から
  設定サービスへの逆依存 (Infra -> App) を構造的に排除できる、の 3 点による

## 6. 推奨される実装方針 (Implementation Strategy)

- **Architecture Alignment**:
  - UI: `settings` パッケージを新設 (対応表の事前更新が必須、`architecture_rules.md:56`)。
    `McpServerSettingsConfigurable` は表示と入力変換のみ。検証は Domain ルールと
    `McpServerPortAvailability` 境界を利用し、UI から直接ソケット通信を行わない
  - App: `McpServerSettingsService` (`@Service(Service.Level.APP)` +
    `PersistentStateComponent<State>` + `@State(storages = [Storage("mcpServerSettings.xml")])`)。
    `McpServerService` は `requestStart()` 実行時に保存ポートを読み、起動に使用したポートを
    `currentPort` として公開する
  - Domain: `McpServerPort` (MIN=1、MAX=65535、DEFAULT=3000)、`McpServerPortAvailability`、
    `McpServerLifecycle.start(port)`、`McpServerEndpoint.url(port)`
  - Infra: `McpServerLifecycleImpl` は引数ポートへバインド。`McpServerPortAvailabilityImpl` は
    ServerSocket の bind 試行 (try-with-resources) で判定
- **Logic Changes**:
  - ポートは起動要求のタイミング (`requestStart()`) で設定サービスから読み込む。
    これにより「次回の MCP サーバー起動時に読み込まれる」が構造的に保証される
  - 設定適用時に実行中サーバーへ介入しない。変更は保存のみ行い、次回起動時に反映する
  - 永続化ファイルの範囲外値は `loadState` で既定値へ戻す
- **Validation Plan**:
  - Domain: 純粋 JUnit (範囲境界 1 / 65535 / 0 / 65536 / 負数、url 合成)
  - Infra: `BasePlatformTestCase` (空きポートでの起動・停止・占有失敗、可否判定)
  - App: `BasePlatformTestCase` (`replaceService` 差し替えで保存ポートが `start` へ渡ること、
    永続化の既定値・復元・防御的処理)
  - UI: 検証判定関数の単体テスト + パネルの `isModified` / `apply` / `reset` の平台テスト
  - 手動: `runIde` で設定変更 -> IDE 再起動 -> 新ポートでの起動とクライアント `initialize` を確認

## 7. Evidence and Alignment

- **Source URLs**:
  - URL: https://github.com/jetbrains/intellij-sdk-docs/blob/main/topics/reference_guide/settings_guide.md
    (applicationConfigurable の登録: parentId / instance / id / displayName)
  - URL: https://github.com/jetbrains/intellij-sdk-docs/blob/main/topics/tutorials/settings_tutorial.md
    (applicationConfigurable + applicationService の併用登録、PersistentStateComponent 実装例)
  - URL: https://github.com/jetbrains/intellij-sdk-docs/blob/main/topics/basics/persisting_state_of_components.md
    (@State / @Storage、App レベルはカスタム xml 推奨、other.xml は非推奨、RoamingType)
  - URL: https://github.com/jetbrains/intellij-sdk-docs/blob/main/topics/user_interface_components/kotlin_ui_dsl_version_2.md
    (Kotlin UI DSL v2: bindText / bindIntText / onApply / onReset / onIsModified)
  - URL: https://github.com/jetbrains/intellij-sdk-docs/blob/main/topics/ui/principles/validation_errors.md
    (validationOnInput / validationOnApply によるポート番号検証の公式サンプル)
  - URL: https://github.com/JetBrains/intellij-community/blob/master/platform/platform-impl/resources/intellij.platform.ide.impl.xml
    (AI グループの定義元: platform-impl の `groupConfigurable id="ai"`)
  - URL: https://github.com/JetBrains/intellij-community/blob/master/plugins/mcp-server/mcpserver.configurables/resources/intellij.mcpserver.configurables.xml
    (JetBrains 公式 MCP Server プラグインの `parentId="ai"` 実使用例)
- **Research Date**: 2026-11-30
- **Key Findings**:
  - 設定画面は `applicationConfigurable` 拡張点で登録する。`parentId="ai"` で Settings | AI 配下に置く。
    `ai` グループはプラットフォームコア (platform-impl の `intellij.platform.ide.impl.xml` にある
    `groupConfigurable id="ai"`) で定義される公式ルートグループであり、JetBrains 公式の bundled
    MCP Server プラグインと同じ置き場所である
  - App レベルの状態永続化は `PersistentStateComponent` + `@State` + カスタム xml。
    `other.xml` は非推奨のため専用ファイル (`mcpServerSettings.xml`) を使用する
  - Kotlin UI DSL v2 は `intTextField` + `bind` で `isModified` / `apply` / `reset` を自動化し、
    `validationOnInput` / `validationOnApply` でインライン検証を行う公式パターンがある
  - 公式サンプルのポート検証は `NumberFormatException` と範囲判定を `ValidationInfo` で返す
  - `ConfigurableProvider` は条件付き表示用であり、本機能は無条件表示のため不要。
    `BoundConfigurable` (または素の `Configurable`) を使う
- **Local Constraint Alignment**:
  - `conductor/code_styleguides/architecture_rules.md` との整合:
    - 依存方向: UI -> App -> Domain、Infra -> Domain のみ。`Infra` から `App` (設定サービス) への
      参照を避けるため、ポートは `start(port)` の引数で渡す (`architecture_rules.md:9-11`)
    - `settings` パッケージ新設に対応表の先行更新が必要 (`architecture_rules.md:45-56`)
    - UI 文言は英語。文言キーは `MyBundle` 経由で UI 層で解決 (`architecture_rules.md:58-63`,
      `product-guidelines.md:5`)
    - EDT ブロック禁止 (`architecture_rules.md:35`): 重複検証の bind 試行は localhost の
      一時ソケットのみに限定する
  - `conductor/workflow.md` との整合:
    - 全 Phase に Pre-Commit Formatting タスクをコミット直前に配置 (`workflow.md:14-18`)
    - 各 Phase 末尾に Phase Verification & Checkpoint を配置
- **Potential Regressions**:
  - `McpServerLifecycle.start` のシグネチャ変更が既存実装・テストの Fake に波及する。
    コンパイル破損を残さないよう同一フェーズで一括更新する
  - `McpServerLifecycleImplTest` は固定ポート 3000 を前提としている (`McpServerLifecycleImplTest.kt:28,53,57`)。
    `ServerSocket(0)` による空きポート探索へ更新しないとテスト間競合が生じる
  - 実行中サーバーのポートは bind 試行でも「占有」と判定される (同一プロセスでもバインド失敗)。
    検証で自サーバーのポートを除外しないと実質的に設定変更ができなくなる
- **Residual Risks / Unknowns**:
  - `BoundConfigurable` のパネル検証 (`validationOnApply`) と Settings ダイアログの OK / Apply
    ブロックの接続は、実装時に `runIde` での動作確認が必要な推定である。
    不整合が出た場合は素の `Configurable` + `validate()` 実装へ切り替える
  - `intTextField` の実提供 API 範囲 (2026.3 でのレンジ指定可否) は実装時に確認する。
    不足時は `textField` + `validationOnInput` で代替する
