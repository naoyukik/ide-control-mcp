# Evidence Report: MCP サーバー起動機能 (Issue #13)

`autonomous-researcher` の Step 1-4 に基づく実装前調査の記録である。
Step 3 の質問と Step 4 の承認は HQ から委任を受けているため、未確定事項は本レポート記載の判断を採用した。

## 1. Discovery Summary (Step 1)

- **Problem Statement**:
  IntelliJ IDEA プラグイン `ide-control-mcp` は MCP 経由の IDE 制御を指向するが、MCP サーバーを起動する機能が未実装である。エージェントが IDE 操作を呼び出すための接続点が存在しない (Issue #13 本文、`conductor/product.md:13`)。
- **Scope**:
  - プラグイン起動時の MCP サーバー起動処理
  - サーバーの起動・停止のライフサイクル管理
  - 起動結果と接続先のログによる確認
  - 既存ツールウィンドウおよび起動時アクティビティとの整合確認
- **Non-Goals**:
  - MCP ツール (IDE 操作 API) の公開。Issue 本文は「まずはサーバーの起動とライフサイクル管理」と明記
  - プロジェクトコンテキストの提供
  - ポート等のユーザー設定 UI
  - Marketplace 公開、署名、デプロイ
- **Constraints**:
  - Kotlin 2.4.21 / Java 21 / IntelliJ Platform 2026.2.3 (`conductor/tech-stack.md:7-9`)
  - Gradle 9.9.2 + IntelliJ Platform Gradle Plugin 2.20.1 (`conductor/tech-stack.md:16`)
  - `kotlin.stdlib.default.dependency = false` (`conductor/tech-stack.md:24`)
  - CI ゲートは `check` と `verifyPlugin` (`conductor/tech-stack.md:43`)
  - アーキテクチャ規約: 4 層 (UI / App / Domain / Infra) と依存方向 (`conductor/code_styleguides/architecture_rules.md:11-23`)
  - UI スレッドをブロックしない (`conductor/code_styleguides/architecture_rules.md:35`)
- **Success Criteria**:
  - プラグインを有効にした IDE で MCP サーバーが起動する
  - 外部クライアントがローカルの HTTP エンドポイント経由で MCP 接続できる
  - サーバーの起動・停止が安全に制御できる (IDE シャットダウン、プラグイン無効化を含む)
  - 起動結果と接続先をログで確認できる

## 2. Codebase Findings (Step 2)

- **Similar Implementations** (既存プラグイン起動経路):
  - `src/main/resources/META-INF/plugin.xml:15-18`:
    `toolWindow` と `postStartupActivity` の 2 拡張のみ登録。MCP 関連の登録はない
  - `src/main/kotlin/com/github/naoyukik/idecontrolmcp/startup/MyProjectActivity.kt:7-12`:
    `ProjectActivity`。ログ出力のみでサービスを参照しない。起動フックの入口として再利用する
  - `src/main/kotlin/com/github/naoyukik/idecontrolmcp/services/MyProjectService.kt:8-16`:
    `@Service(Service.Level.PROJECT)` の既存サンプル。App レベルサービスの記述例になる
  - `src/main/kotlin/com/github/naoyukik/idecontrolmcp/toolWindow/MyToolWindowFactory.kt:16-44`:
    ツールウィンドウのサンプル。`MyToolWindowFactory.kt:32` で `service<MyProjectService>()` を参照 (UI から App への依存、規約適合の実例)
- **Architecture and Dependency Notes**:
  - 4 層規約は `conductor/code_styleguides/architecture_rules.md:13-18` の図、パッケージ対応表は `architecture_rules.md:45-56`
  - `Domain` と `Infra` パッケージはまだ存在しない (表では「新設時に作成する」)
  - `com.intellij.*` import は既存 Kotlin ファイルすべてに存在するため、`Domain` を新設する場合は IDE 非依存を保つ必要がある
  - 依存方向の実測: `toolWindow` から `services` への参照のみで、逆方向の参照はない (ide-index `ide_find_references` で確認)
- **Reusable Components**:
  - `src/main/kotlin/com/github/naoyukik/idecontrolmcp/MyBundle.kt:10-13`:
    文言解決は `UI` / `App` / `Infra` で行う (`architecture_rules.md:58-63`)
  - `thisLogger()` パターン (`MyProjectActivity.kt:3` など): ログ出力の標準手法
  - `src/test/kotlin/com/github/naoyukik/idecontrolmcp/MyPluginTest.kt:12`:
    `BasePlatformTestCase` によるテストの既存形式
- **Estimated Impact Area**:
  - `build.gradle.kts` / `settings.gradle.kts`: MCP SDK と Ktor の依存追加
  - `conductor/tech-stack.md`: 依存追加に先行した更新 (規約 `conductor/tech-stack.md:46-48`)
  - `src/main/kotlin/.../domain/`: 新設パッケージ、サーバー状態モデルとライフサイクルインターフェース (純粋 Kotlin)
  - `src/main/kotlin/.../infra/`: 新設パッケージ、MCP サーバー実装
  - `src/main/kotlin/.../services/`: App レベルのライフサイクル管理サービス
  - `src/main/kotlin/.../startup/MyProjectActivity.kt`: サーバー起動呼び出しの追加
  - `src/main/resources/META-INF/plugin.xml`: 拡張登録の整合確認 (既存 `postStartupActivity` を維持)
  - `src/main/resources/messages/MyBundle.properties`: 追加文言が発生する場合

## 3. Clarifying Questions (Step 3)

- **Open Questions** (設計判断に必要だった未確定事項):
  1. MCP のトランスポート方式 (stdio / SSE / Streamable HTTP)
  2. MCP サーバー実装ライブラリの選定
  3. ライフサイクルの管理単位 (App レベルか Project レベルか)
  4. 待ち受けポートとバインド先
  5. 停止のトリガ (IDE シャットダウンのみか、UI 操作も必要か)
  6. 起動結果の表示手段 (ログかツールウィンドウか)
- **User Answers / Delegations**:
  1. **委任**。Streamable HTTP を採用する。理由は 7 章の SDK 一次情報に基づく推奨
  2. **委任**。公式 MCP Kotlin SDK (`io.modelcontextprotocol:kotlin-sdk-server` 0.16.0) を採用する
  3. **委任**。App レベルで 1 サーバーとする。プロジェクトを複数開いてもポートを消費しない
  4. **委任**。`127.0.0.1` の固定ポート (定数化) とする。設定 UI はスコープ外
  5. **委任**。App サービスの `Disposable` 実装による IDE シャットダウン時の停止とする。UI からの手動停止はスコープ外
  6. **委任**。ログを主手段とする。Issue 本文は「ログまたはツールウィンドウ」を許容しており、ツールウィンドウは既存サンプルとの整合確認にとどめる
- **Unresolved Items**:
  なし。ただし 7 章の Residual Risks に Plugin Verifier での実装時確認事項を残す

## 4. 将来の修正で期待される挙動 (Expected Behavior)

本調査結果に基づき、実装トラックで実現すべき挙動を定義する。

- プラグイン有効化後の最初の `postStartupActivity` 実行時、App レベルサービスが `Domain` のライフサイクルインターフェース経由で MCP サーバーを起動する
- 起動処理はサービススコープのコルーチンでバックグラウンド実行し、UI スレッドをブロックしない
- 複数プロジェクトを開いた場合でもサーバーは 1 つだけ起動する (冪等ガード)
- サーバーは `127.0.0.1` の固定ポートで MCP Streamable HTTP エンドポイント (パス `/mcp`) を公開する
- MCP クライアントが同エンドポイントへ `initialize` 要求を送ると、SDK の標準応答を返す
- 起動成功時はポートと接続先 URL を INFO ログに出力する
- 起動失敗時 (ポート占有等) は WARN または ERROR ログに出力し、IDE の動作を妨げない。再試行は次回 IDE 起動時まで行わない
- IDE シャットダウンまたはプラグイン無効化の際、サービスの `Disposable` 実装がサーバーを停止し、リソースを解放する
- 既存のツールウィンドウと `postStartupActivity` 登録は破壊しない。サンプル由来の `My` 接頭辞クラスは本トラックでは削除しない

## 5. Architecture Options (Step 4)

### Option A: Minimal Changes

- **Change Targets**:
  `services/McpServerService` 1 クラスに SDK と Ktor の呼び出しを集約。`MyProjectActivity` から起動。`Domain` / `Infra` パッケージは新設しない
- **Pros**:
  差分最小。既存パターンへの追加だけで完結する
- **Cons/Risks**:
  Ktor・kotlinx-serialization・IntelliJ API が 1 クラスに混在し、`architecture_rules.md` の層分離が形骸化する。将来 MCP ツールを追加する際、サーバー実装が App 層から剥がせなくなる
- **Validation Plan**:
  `./gradlew check verifyPlugin` と `runIde` での手動接続確認

### Option B: Clean Architecture

- **Change Targets**:
  `Domain` にサーバー状態モデルとライフサイクルインターフェースを純粋 Kotlin で定義。`Infra` に SDK/Ktor 実装、`App` にユースケース、`UI` に状態表示を配置。4 層をフルに構築する
- **Pros**:
  将来のツール公開・リソース公開拡張に対する最も高い保守性。`Domain` テストが IDE 非依存で書ける
- **Cons/Risks**:
  本 Issue のスコープ (起動と停止のみ) に対して抽象化が先行し、YAGNI に反する。未使用のインターフェース層が保守負債になる (※この懸念は 2026-11-28 のレビュー指摘により撤回した。経緯は 8 章に記録する)
- **Validation Plan**:
  `Domain` の純粋単体テスト + `Infra` の Platform テスト + `runIde` 手動確認

### Option C: Pragmatic Balance

- **Change Targets**:
  - `Infra` パッケージを新設し、Kotlin SDK と Ktor に依存するサーバー実装を隔離する
  - `App` に `@Service(Service.Level.APP)` のライフサイクル管理サービス (`McpServerService`) を置く。起動・停止・状態保持のみを担う
  - `Domain` は本 Issue では新設しない。MCP ツール公開など IDE 非依存のドメインロジックが生じる次トラックで新設する
  - `startup/MyProjectActivity` から App サービスへ起動を依頼する
- **Pros**:
  実在する機能に対してのみ構造を与える。`UI -> App -> Infra` の依存方向を規約どおり守る。SDK 依存が `Infra` に隔離され、将来のツール追加でも `App` は SDK を知らなくてよい
- **Cons/Risks**:
  `Infra` から `App` への依存を誤って書きやすい (規約 `architecture_rules.md:30` 違反)。テストで Platform 起動が必要な範囲が `Infra` に残る
- **Validation Plan**:
  `Infra` のサーバー応答テスト (ローカル HTTP)、`App` サービスの冪等性テスト (`BasePlatformTestCase`)、`./gradlew check verifyPlugin`、`runIde` での MCP クライアント手動接続

- **Recommended Option**: **Option B (Clean Architecture) — Domain 導入、UI 状態表示を除く 3 層構成** (2026-11-28 レビュー指摘を採用し Option C から変更)
- **Reason**:
  レビュー指摘 (8 章に回答と経緯を記録) を採用し、当初推奨の Option C から変更した。根拠は次の 3 点である。
  1. `conductor/code_styleguides/architecture_rules.md:11` は依存方向を `UI -> App -> Domain <- Infra` と定め、`Infra` は `Domain` に定義したインターフェースを実装すると明記している。`Domain` を新設しない Option C では `Infra` が実装すべきインターフェースが存在せず、`App` が `Infra` の具象を直接参照する形になり、規約の想定から外れる。
  2. 起動・停止の管理自体が、サーバー状態の保持と冪等ガードというドメインロジックを持つ。`Domain` に置く対象は本 Issue の時点で実在する。
  3. Issue #14 (設定永続化) と Issue #15 (ON/OFF 制御) が同じライフサイクルインターフェースと状態モデルを利用できる。単一 Issue で廃棄される抽象ではなく、継続使用が前提である。
  ただし UI への状態表示は Issue #13 のスコープ外のため、本トラックの採用構成は `Domain` / `Infra` / `App` の 3 層とする。`UI` 層への接続は状態表示の要件が生じるトラックで行う。

## 6. 推奨される実装方針 (Implementation Strategy)

- **Architecture Alignment**:
  - `Domain` パッケージを `conductor/code_styleguides/architecture_rules.md:45-56` の対応表どおり新設する。`Domain` は IDE に依存しない純粋 Kotlin とし、`com.intellij.*` の import を禁止する (`architecture_rules.md:27`)
  - `Infra` パッケージを同じく対応表どおり新設する。`Infra` は `Domain` に定義したライフサイクルインターフェースを実装する (`architecture_rules.md:11,23`)
  - App サービスは `@Service(Service.Level.APP)`、命名は `McpServerService` (規約 `architecture_rules.md:41`)。`App` は `Domain` のインターフェース経由で `Infra` を利用し、`Infra` の具象クラスを直接参照しない
  - `MyProjectActivity` は既存の `postStartupActivity` 登録を維持したまま、起動依頼のみを追加する
  - 依存追加に先立ち `conductor/tech-stack.md` を更新する (規約 `conductor/tech-stack.md:46-48`)
- **Logic Changes**:
  - `build.gradle.kts` に `io.modelcontextprotocol:kotlin-sdk-server:0.16.0` と Ktor サーバー系依存 (CIO エンジン) を追加する
  - `Domain`: サーバー状態モデル (未起動 / 起動中 / 実行中 / 失敗) と MCP サーバーライフサイクルのインターフェースを純粋 Kotlin で定義する
  - `Infra`: `Domain` のライフサイクルインターフェースを実装する MCP Kotlin SDK + Ktor のサーバー実装。SDK `Server` の構築と `embeddedServer(CIO)` の起動・停止を担う
  - `App`: `CoroutineScope` を注入された `McpServerService`。起動の冪等ガードと状態保持を `Domain` のモデル・インターフェース経由で行う
- **Validation Plan**:
  - 自動: `Domain` の純粋単体テスト (IntelliJ Platform を起動せず実行、`architecture_rules.md:68`)、`Infra` のサーバー応答テスト、`./gradlew check verifyPlugin`
  - 手動: `runIde` で IDE を起動し、idea.log で起動ログを確認。MCP クライアントから `http://127.0.0.1:<port>/mcp` へ `initialize` を送信し応答を確認する
  - IDE 終了時にサーバーが停止することをログで確認する

## 7. Evidence and Alignment

- **Source URLs**:
  - URL: https://repo1.maven.org/maven2/io/modelcontextprotocol/kotlin-sdk-server/maven-metadata.xml
    (最新版 0.16.0、最終更新 2026-10-27 を確認)
  - URL: https://raw.githubusercontent.com/modelcontextprotocol/kotlin-sdk/main/gradle/libs.versions.toml
    (SDK の依存構成: Kotlin 2.4.21、kotlinx-coroutines 1.11.0、kotlinx-serialization 1.12.0、Ktor 3.6.1、kotlinx-io 0.9.2、kotlin-logging 8.0.7)
  - URL: https://github.com/modelcontextprotocol/kotlin-sdk/blob/main/README.md
    (Context7 経由で取得。Streamable HTTP は「recommended choice for remote deployments」、`mcpStreamableHttp` はデフォルトパス `/mcp`、Ktor エンジンは SDK が推移依存に含めないため別途宣言が必要、SDK のサーバーは `close()` で停止)
  - URL: https://github.com/jetbrains/intellij-sdk-docs/blob/main/topics/basics/architectural_overview/threading/coroutines/coroutine_scopes.md
    (Context7 経由で取得。サービスは `CoroutineScope` をコンストラクタ注入でき、アプリケーション終了時やプラグインアンロード時に自動キャンセルされる)
  - URL: https://github.com/jetbrains/intellij-sdk-docs/blob/main/topics/basics/plugin_structure/plugin_class_loaders.md
    (Context7 経由で取得。IDE バンドルライブラリとプラグイン依存が衝突する場合の `resolutionStrategy` 対応)
  - URL: https://github.com/jetbrains/intellij-sdk-docs/blob/main/topics/basics/plugin_structure/plugin_content.md
    (サードパーティ JAR は `lib/` 配下に配置し、plugin JAR への再パッケージを行わない。Plugin Verifier の誤検知回避)
- **Research Date**: 2026-11-28
- **Key Findings**:
  - MCP Kotlin SDK の最新安定版は 0.16.0 である。SDK のビルド Kotlin は 2.4.21 で、本プロジェクト (`conductor/tech-stack.md:7`) と同一である
  - SDK は Ktor を利用するが、サーバーエンジン (CIO / Netty 等) を推移依存に含めない。プラグイン側で明示的に依存宣言が必要である
  - トランスポートは Streamable HTTP が SDK の推奨であり、SSE は旧クライアント向けの互換手段である。stdio はクライアントがサーバープロセスを起動する型であり、IDE 内蔵サーバーには適合しない
  - IntelliJ Platform の App サービスは `CoroutineScope` 注入と `Disposable` 実装でライフサイクルを扱う。スコープはシャットダウン時に自動キャンセルされるため、`Disposable` での確実なサーバー停止と併用する
  - サードパーティ JAR は `lib/` に独立 JAR としてバンドルする。IntelliJ Platform Gradle Plugin がこの配置を自動生成する
- **Local Constraint Alignment**:
  - `conductor/code_styleguides/architecture_rules.md` との整合:
    - 依存方向 `UI -> App -> Domain <- Infra` を維持する。`Infra` は `Domain` に定義したインターフェースを実装する (`architecture_rules.md:11,23`)。`Infra` から `App`・`UI` への参照は禁止する (`architecture_rules.md:30`)。`Domain` から `com.intellij.*` の import は禁止する (`architecture_rules.md:27`)
    - `My` 接頭辞の新規クラスは作らない。命名は `McpServerService` 等の意味のある名前とする (`architecture_rules.md:43`)
    - UI スレッドをブロックしない (`architecture_rules.md:35`)
    - パッケージは対応表 (`architecture_rules.md:45-56`) の `domain`・`infra`・`services`・`startup` のみを使う
  - `conductor/tech-stack.md` との整合: 依存追加に先行して tech-stack.md を更新する (`tech-stack.md:46-48`)
  - `conductor/workflow.md` との整合: TDD (失敗テスト -> 実装) に従う (`workflow.md:27-39`)
- **Potential Regressions**:
  - IDE バンドルの kotlinx-serialization / kotlinx-coroutines と、プラグインがバンドルする SDK 要求バージョンの衝突。Plugin Verifier (`verifyPlugin`) が検出する。検出時は `resolutionStrategy` でプラグイン依存を優先するか、バンドル版に合わせる調整が必要
  - Ktor サーバー依存の追加によるプラグイン配布サイズの増加
- **Residual Risks / Unknowns**:
  - 固定ポートが他プロセスに占有されるケース。起動失敗としてログ出力し、IDE は正常動作を維持する設計で吸収する
  - IntelliJ Platform 2026.2.3 がバンドルする Ktor (クライアント側) とプラグインの Ktor サーバー依存の共存可否は、実装フェーズで `verifyPlugin` の結果をもって確定する。本調査では IDE 側バンドルバージョンの一覧取得まで至っておらず、未確認事項として明示する

## 8. レビュー指摘への回答と方針変更の記録 (2026-11-28)

- **レビューコメント** (本レポート 5 章 Option B への ask、2026-11-28):
  「Option B が採用されなかった理由を知りたい。個人的には Domain 層をちゃんと通した方が、今後の統一性としては必要な気がしてる」
- **質問への回答 — 当時 YAGNI に反すると判断した理由**:
  当時の不採用理由は「本 Issue のスコープ (起動と停止のみ) に対して抽象化が先行する」という判断であった。すなわち、起動と停止には IDE 非依存のドメインロジックが存在せず、`Domain` に定義するインターフェースは本 Issue では未使用の抽象になると想定していた。SDK・Ktor の隔離だけで目的を達せられると考え、実在する構造だけを築く Option C を推奨した。
- **判断の撤回 — 想定の誤り**:
  レビュー指摘の採用により、上記の想定が誤りであると認めた。誤りの根拠は次の 3 点である。
  1. `conductor/code_styleguides/architecture_rules.md:11` の依存方向定義は `UI -> App -> Domain <- Infra` であり、`Infra` は `Domain` に定義したインターフェースを実装すると明記されている。`Domain` を新設しない構成では `Infra` が実装すべきインターフェースが存在せず、`App` が `Infra` の具象を直接参照する形となり、規約の想定から外れる
  2. 起動・停止の管理そのものが、サーバー状態の保持と冪等ガードというドメインロジックを持つ。`Domain` に置く対象は本 Issue の時点で実在し、未使用にはならない
  3. Issue #14 (設定永続化) と Issue #15 (ON/OFF 制御) が同じライフサイクルインターフェースと状態モデルを利用できる。単一 Issue で廃棄される抽象ではなく、複数 Issue で継続使用される前提である
  以上より、YAGNI 違反の判断を撤回する。「今後の統一性のためにも Domain 層を通すべき」というレビュー意見を全面的に採用した。
- **採用にあたっての調整**:
  UI への状態表示は Issue #13 のスコープ外であるため、採用構成は `Domain` / `Infra` / `App` の 3 層とする。`UI` 層への接続は、状態表示の要件が生じるトラックで行う。5 章の推奨案と 6 章の実装方針は本変更に合わせて更新済みである。
