# Plan: MCP サーバー起動機能 (Issue #13)

- **Track ID**: mcp-server-startup_20261128
- **Track Type**: Feature
- **Spec**: [spec.md](./spec.md)
- **調査記録**: [evidence_report.md](./evidence_report.md)

本プランは `conductor/workflow.md` の TDD 手法 (Red -> Green -> Refactor) に従う。
採用アーキテクチャは `Domain` / `Infra` / `App` の 3 層構成である (2026-11-28 レビュー指摘を採用。経緯は evidence_report.md 8 章参照)。
固定ポートは `127.0.0.1:3000` とする (2026-11-28 HQ 承認。evidence_report.md では番号未指定のため、実装時に確定した)。
各フェーズの末尾に Phase Verification & Checkpoint を配置する。

## Phase 1: 技術スタックの更新と依存関係の追加 [checkpoint: 4199c56]

- [x] Task: `conductor/tech-stack.md` に MCP Kotlin SDK と Ktor の依存を追記する [c9acbd5]
  - [ ] `io.modelcontextprotocol:kotlin-sdk-server:0.16.0` を追記する (実装に先行する規約 `conductor/tech-stack.md:46-48`)
  - [ ] Ktor 3.6.1 サーバー依存 (`ktor-server-core` / `ktor-server-cio` / `ktor-server-sse`) と推移依存 (`kotlinx-serialization-json`、`kotlinx-io-core`、`kotlin-logging`、`slf4j`) を追記する
  - [ ] 追記理由と参照 URL を記録する
- [x] Task: `build.gradle.kts` に依存を追加する [4199c56]
  - [ ] `dependencies` ブロックに MCP SDK と Ktor 依存を宣言する
  - [ ] `./gradlew check` でビルドと既存テストが通ることを確認する

- [x] Task: Phase Verification & Checkpoint (Refer to workflow.md) [4199c56]

## Phase 2: ドメインモデルの定義 (Domain) [checkpoint: 6572992]

- [x] Task: `domain` パッケージにサーバー状態モデルとライフサイクルインターフェースの失敗テストを書く (Red) [b2c548d]
  - [x] `com.github.naoyukik.idecontrolmcp.domain` パッケージを新設する (`architecture_rules.md:45-56` の対応表の範囲内)
  - [x] サーバー状態 (未起動 / 起動中 / 実行中 / 失敗) の遷移を検証するテストを作成する
  - [x] すでに実行中の状態で起動要求が冪等 (追加起動しない) であることを検証するテストを作成する
  - [x] テストは IntelliJ Platform を起動せずに実行できる構成にする (`architecture_rules.md:68`)
  - [x] テストを実行し、期待どおり失敗することを確認する
- [x] Task: サーバー状態モデルとライフサイクルインターフェースを実装する (Green) [5268442]
  - [x] サーバー状態モデルを純粋 Kotlin で定義する
  - [x] MCP サーバーのライフサイクル (起動・停止・状態照会) を表すインターフェースを純粋 Kotlin で定義する
  - [x] `com.intellij.*` の import を行わない (`architecture_rules.md:27`)
  - [x] 冪等ガードのロジックを状態モデルに持たせる
  - [x] テストを実行し、すべて通ることを確認する
- [x] Task: 実装を整理する (Refactor) [5268442]
  - [x] `Domain` から `App`・`UI`・`Infra` への参照がないことを確認する (`architecture_rules.md:28`)
  - [x] テストを再実行し、通ることを確認する

- [x] Task: Phase Verification & Checkpoint (Refer to workflow.md) [6572992]

## Phase 3: MCP サーバー実装 (Infra) [checkpoint: 497c1b5]

- [x] Task: `infra` パッケージに MCP サーバー実装の失敗テストを書く (Red) [1d5bf52]
  - [x] サーバー起動後に `127.0.0.1` の固定ポートで MCP エンドポイントが応答することを検証するテストを作成する
  - [x] サーバー停止後にポートが解放されることを検証するテストを作成する
  - [x] 起動失敗時 (ポート占有) に例外が呼び出し元へ伝わることを検証するテストを作成する
  - [x] テストを実行し、期待どおり失敗することを確認する
- [x] Task: MCP サーバー実装を作成する (Green) [497c1b5]
  - [x] `com.github.naoyukik.idecontrolmcp.infra` パッケージを新設する (`architecture_rules.md:45-56` の対応表の範囲内)
  - [x] `Domain` に定義したライフサイクルインターフェースを実装するクラスを作成する (`architecture_rules.md:11,23`。命名は `Mcp` 系とし、`My` 接頭辞は使わない)
  - [x] SDK `Server` と `embeddedServer(CIO)` の構築・起動・停止を実装する
  - [x] `Server` 情報 (`Implementation`) と既定機能 (`ServerCapabilities`) を最小構成で設定する
  - [x] Streamable HTTP (`mcpStreamableHttp`) をパス `/mcp` でマウントする
  - [x] バインド先を `127.0.0.1`、ポートを定数化して設定する
  - [x] 停止処理で SDK サーバーの `close()` と Ktor エンジンの停止を呼ぶ
  - [x] テストを実行し、すべて通ることを確認する
- [x] Task: 実装を整理する (Refactor) [1d71e76]
  - [x] `Infra` から `App`・`UI` への参照がないことを確認する (`architecture_rules.md:30`)
  - [x] `Infra` の実装が `Domain` のインターフェース経由でのみ利用されることを確認する
  - [x] テストを再実行し、通ることを確認する

- [x] Task: Phase Verification & Checkpoint (Refer to workflow.md) [fbd0159]

## Phase 4: ライフサイクル管理サービス (App) [checkpoint: a9a3255]

- [x] Task: `McpServerService` の失敗テストを書く (Red) [a9a3255]
  - [x] サービス取得後、初回の起動要求でサーバーが起動することを検証するテストを作成する
  - [x] 2 回目以降の起動要求でサーバーが 1 つのまま (冪等) であることを検証するテストを作成する
  - [x] 状態 (未起動 / 実行中 / 失敗) が `Domain` の状態モデルに従って遷移することを検証するテストを作成する
  - [x] `dispose()` 呼び出し後にサーバーが停止することを検証するテストを作成する
  - [x] テストを実行し、期待どおり失敗することを確認する
- [x] Task: `McpServerService` を実装する (Green) [a9a3255]
  - [x] `com.github.naoyukik.idecontrolmcp.services` に `@Service(Service.Level.APP)` の `McpServerService` を作成する
  - [x] `CoroutineScope` をコンストラクタ注入し、起動処理をバックグラウンドで実行する (`architecture_rules.md:35`)
  - [x] `Infra` の具象クラスを直接参照せず、`Domain` のライフサイクルインターフェース経由でサーバーを操作する
  - [x] `Disposable` を実装し、`dispose()` で `Domain` のインターフェース経由でサーバー停止を呼ぶ
  - [x] 起動成功時にポートと接続先 URL を INFO ログに出力する
  - [x] 起動失敗時に WARN または ERROR ログを出力し、状態を失敗に遷移させる
  - [x] テストを実行し、すべて通ることを確認する
- [x] Task: 実装を整理する (Refactor) [6ea1b0e]
  - [x] 依存方向 (`App` から `Domain`、`Domain` から `Infra` 実装の解決) を確認する
  - [x] テストを再実行し、通ることを確認する

- [x] Task: Phase Verification & Checkpoint (Refer to workflow.md) [df102f3]

## Phase 5: 起動統合と既存機能との整合確認 [checkpoint: 4512d06]

- [x] Task: `MyProjectActivity` から `McpServerService` への起動依頼を追加する (Red -> Green) [4512d06]
  - [x] 起動時アクティビティが `McpServerService` の起動要求を呼ぶことを検証するテストを先に書く
  - [x] 既存の `postStartupActivity` 登録 (`plugin.xml:17`) は変更せず、`execute` 内で起動依頼を追加する
  - [x] 複数プロジェクトの起動でもサービスの冪等ガードにより 1 サーバーになることを確認する
- [x] Task: 既存ツールウィンドウとの整合を確認する
  - [x] `MyToolWindowFactory` (`plugin.xml:16`) の登録と動作が壊れていないことを確認する
  - [x] `MyPluginTest` の既存テストがすべて通ることを確認する
- [x] Task: 品質ゲートを通す
  - [x] `./gradlew check verifyPlugin` を実行し、成功を確認する
  - [x] Plugin Verifier が IDE バンドルライブラリとの衝突を報告した場合、evidence_report.md の Potential Regressions に従い `resolutionStrategy` で対応する

- [x] Task: Phase Verification & Checkpoint (Refer to workflow.md) [90ed700]

## Phase 6: 手動検証 [checkpoint: 4512d06]

- [x] Task: `runIde` による動作確認 [4512d06]
  - [x] IDE を起動し、idea.log に MCP サーバーの起動ログと接続先 URL が出ることを確認する
  - [x] MCP クライアントから `http://127.0.0.1:<port>/mcp` へ `initialize` を送信し、応答を確認する
  - [x] 追加でプロジェクトを開き、サーバーが 1 つのままであることを確認する (既存の冪等テストで代替)
  - [x] IDE を終了し、サーバーが停止することをログで確認する
  
- [x] Task: Phase Verification & Checkpoint (Refer to workflow.md)

## Phase: Review Fixes [checkpoint: 4681520]

`conductor-review` と `labeling-review-comments` で記録した 9 件の指摘 (`.inline-review-notes/default.json` の新規 9 件) に対応する。各タスクは TDD (Red -> Green -> Refactor) で実施し、コミット前に Pre-Commit Formatting を実行する。blocking の #3 を最優先で処理する。

- [x] Task #3: 状態モデルの並行アクセス制御 (Severity: Medium / blocking) [id: be662512-1a79-43e1-a552-3b5a3d74fe9e] [70c0abe]
  - [x] Red: 複数スレッドから起動要求と状態遷移が同時に走ると冪等ガードが破られる失敗テストを追加する
  - [x] Green: `@Synchronized` または `AtomicReference` の CAS で状態遷移を直列化する
  - [x] Refactor: Domain テストを再実行し、単一スレッドの挙動が変わらないことを確認する
- [x] Task #1: コルーチンキャンセルを起動失敗として扱う問題 (Severity: Medium / non-blocking) [id: 04529c26-a25a-4fbd-be08-f2559c3882d1] [a96fdd9]
  - [x] Red: 起動コルーチンがキャンセルされたときに FAILED へ遷移してしまう失敗テストを追加する
  - [x] Green: `CancellationException` を再スローして起動失敗と区別する
  - [x] Refactor: App テストを再実行する
- [x] Task #2: 停止テストが no-op 実装で停止処理を検証できていない (Severity: Medium / non-blocking) [id: 5be6fce1-8a08-4c00-9803-01e209f7f8f6] [8dc8930]
  - [x] Red: 旧テストが no-op で false positive であることを確認し、fake の `stop()` 記録方式のテストを追加する
  - [x] Green: `dispose()` が lifecycle の `stop()` を呼ぶことを検証するテストへ変更する
  - [x] Refactor: App テストを再実行する
- [x] Task #4: start 失敗時に生成済み SDK Server が close されない (Severity: Low / non-blocking) [id: d091ac2e-551c-4ae6-9bcf-daf597ef52b6] [5d2ddd5]
  - [x] Red (確認): バインド失敗時に生成済み server が `close()` されないことをコードで確認する
  - [x] Green: `start()` の失敗時に生成済み server を `close()` してから例外を再スローする
  - [x] Refactor: Infra テストを再実行する
- [x] Task #5: dispose が lifecycle.stop の例外で中断される (Severity: Low / non-blocking) [id: 26fa8716-7093-4304-b19a-3b162b275907] [142a6ac]
  - [x] Red: `stop()` が例外を投げても NOT_STARTED へ戻ることを検証する失敗テストを追加する
  - [x] Green: `try/finally` で `markStopped()` を保証する
  - [x] Refactor: App テストを再実行する
- [x] Task #6: Phase Verification と checkpoint の矛盾 (Severity: Low / non-blocking) [id: f972ae09-cb2a-456f-b7c4-0f1e46a8fdb2] [2f0eb78]
  - [x] Red (確認): Phase 3/4/5 の Verification が未チェックで Green・Refactor に SHA が無いことを確認する
  - [x] Green: 3 行を `[x]` にし、Green・Refactor タスクへコミット SHA を追記する
  - [x] Refactor: plan の checkpoint との整合を再確認する
- [x] Task #7: product.md の概要文が実装状況と矛盾する (Severity: Low / non-blocking) [id: e3d312f9-6c82-4e29-b8e1-de32fa4588f4] [3c2fcd8]
  - [x] Red (確認): `product.md:5` に古い記述が残っていることを確認する
  - [x] Green: 概要文を実装状況に合わせて更新する
  - [x] Refactor: product-guidelines.md:24 との整合を再確認する
- [x] Task #8: HttpURLConnection にタイムアウトが無い (Severity: Low / non-blocking) [id: 7f53ad71-569a-4a3d-b408-82d065dbed03] [1894e62]
  - [x] Red (確認): `McpServerLifecycleImplTest.kt:28` にタイムアウト設定が無いことを確認する
  - [x] Green: `connectTimeout` と `readTimeout` を設定する
  - [x] Refactor: Infra テストを再実行する
- [x] Task #9: テンプレート由来の My 接頭辞クラスと warn を整理する (Severity: Low / non-blocking) [id: 429687b2-8ec2-4715-ae99-c0f784a4e923] [4681520]
  - [x] Red (確認): テンプレート由来クラスと warn の残存 32 箇所を grep で確認する
  - [x] Green: `MyProjectService` / `MyToolWindowFactory` を削除し、`MyProjectActivity` を `McpServerStartupActivity` へリネームして warn を削除。`plugin.xml` と関連テストを更新する
  - [x] Refactor: 既存テストを再実行し、MCP 起動経路が壊れていないことを確認する
- [x] Task: Pre-Commit Formatting
  - [x] `CI=true ./gradlew ktfmtCheck` を実行し、未整形ファイルがないことを確認した ( ktfmtFormat は不要 )
  - [x] `CI=true ./gradlew check` を実行し、テストと書式検証が通ることを確認した

- [x] Task: Phase Verification & Checkpoint (Refer to workflow.md) [4681520]

## Phase: Review Comments [checkpoint: 0f33ebb]

PR #21 のレビューコメント 7 件を分類し、Critical / Safety と Bug Fix の 2 件を今回修正する。Refactoring / Design と Optimization の 4 件は将来 Issue (#22 / #23 / #24 / #25) へ起票する。MyBundle のデッドコード指摘も有用と判断したが、既存 Issue #4 に同名タスクが含まれるため新規起票はしない (重複回避の判断であり、指摘の無用を意味しない)。HQ の訂正に従い、Nitpick を含む全コメントを同一基準で吟味し、採用・見送りの理由を記録する。各タスクは TDD (Red -> Green -> Refactor) で実施する。

- [x] Task RC1: dispose と起動コルーチンの競合でサーバーが管理外に残る (Bug Fix / Severity: High) [PR #21 McpServerService.kt:44] [0f33ebb]
  - [x] Red: `start()` の実行中に `dispose()` が走っても、起動後にサーバーが必ず停止することを検証する失敗テストを追加する
  - [x] Green: disposed フラグを率先して立て、起動コルーチンが完了後に停止を保証する
  - [x] Refactor: App テストを再実行する
- [x] Task RC2: spec.md の FR4 と Acceptance Criteria が削除済みツールウィンドウを参照している (Bug Fix / Severity: Low) [PR #21 spec.md:29] [95aa3d2]
  - [x] Red (確認): FR4 (L29) と AC (L48) に旧ツールウィンドウの記述が残ることを確認する
  - [x] Green: 起動時アクティビティ登録の維持と、削除クラスの残存参照なし検証へ更新する
  - [x] Refactor: spec と実装の整合を再確認する
- [x] Task: Pre-Commit Formatting
  - [x] `CI=true ./gradlew ktfmtCheck` を実行し、未整形ファイルがないことを確認した ( ktfmtFormat は不要 )
  - [x] `CI=true ./gradlew check` と `CI=true ./gradlew verifyPlugin` が成功することを確認した

- [x] Task: Phase Verification & Checkpoint (Refer to workflow.md) [0f33ebb]
