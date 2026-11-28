# Plan: MCP サーバー起動機能 (Issue #13)

- **Track ID**: mcp-server-startup_20261128
- **Track Type**: Feature
- **Spec**: [spec.md](./spec.md)
- **調査記録**: [evidence_report.md](./evidence_report.md)

本プランは `conductor/workflow.md` の TDD 手法 (Red -> Green -> Refactor) に従う。
各フェーズの末尾に Phase Verification & Checkpoint を配置する。

## Phase 1: 技術スタックの更新と依存関係の追加

- [ ] Task: `conductor/tech-stack.md` に MCP Kotlin SDK と Ktor の依存を追記する
  - [ ] `io.modelcontextprotocol:kotlin-sdk-server:0.16.0` を追記する (実装に先行する規約 `conductor/tech-stack.md:46-48`)
  - [ ] Ktor 3.6.1 サーバー依存 (`ktor-server-core` / `ktor-server-cio` / `ktor-server-sse`) と推移依存 (`kotlinx-serialization-json`、`kotlinx-io-core`、`kotlin-logging`、`slf4j`) を追記する
  - [ ] 追記理由と参照 URL を記録する
- [ ] Task: `build.gradle.kts` に依存を追加する
  - [ ] `dependencies` ブロックに MCP SDK と Ktor 依存を宣言する
  - [ ] `./gradlew check` でビルドと既存テストが通ることを確認する

- [ ] Task: Phase Verification & Checkpoint (Refer to workflow.md)

## Phase 2: MCP サーバー実装 (Infra)

- [ ] Task: `infra` パッケージに MCP サーバー実装の失敗テストを書く (Red)
  - [ ] サーバー起動後に `127.0.0.1` の固定ポートで MCP エンドポイントが応答することを検証するテストを作成する
  - [ ] サーバー停止後にポートが解放されることを検証するテストを作成する
  - [ ] 起動失敗時 (ポート占有) に例外が呼び出し元へ伝わることを検証するテストを作成する
  - [ ] テストを実行し、期待どおり失敗することを確認する
- [ ] Task: MCP サーバー実装を作成する (Green)
  - [ ] `com.github.naoyukik.idecontrolmcp.infra` パッケージを新設する (`architecture_rules.md:45-56` の対応表の範囲内)
  - [ ] SDK `Server` と `embeddedServer(CIO)` の構築・起動・停止を担うクラスを作成する (命名は `McpServer` 系とし、`My` 接頭辞は使わない)
  - [ ] `Server` 情報 (`Implementation`) と既定機能 (`ServerCapabilities`) を最小構成で設定する
  - [ ] Streamable HTTP (`mcpStreamableHttp`) をパス `/mcp` でマウントする
  - [ ] バインド先を `127.0.0.1`、ポートを定数化して設定する
  - [ ] 停止処理で SDK サーバーの `close()` と Ktor エンジンの停止を呼ぶ
  - [ ] テストを実行し、すべて通ることを確認する
- [ ] Task: 実装を整理する (Refactor)
  - [ ] `Infra` から `App`・`UI` への参照がないことを確認する (`architecture_rules.md:30`)
  - [ ] テストを再実行し、通ることを確認する

- [ ] Task: Phase Verification & Checkpoint (Refer to workflow.md)

## Phase 3: ライフサイクル管理サービス (App)

- [ ] Task: `McpServerService` の失敗テストを書く (Red)
  - [ ] サービス取得後、初回の起動要求でサーバーが起動することを検証するテストを作成する
  - [ ] 2 回目以降の起動要求でサーバーが 1 つのまま (冪等) であることを検証するテストを作成する
  - [ ] 状態 (未起動 / 実行中 / 失敗) が遷移することを検証するテストを作成する
  - [ ] `dispose()` 呼び出し後にサーバーが停止することを検証するテストを作成する
  - [ ] テストを実行し、期待どおり失敗することを確認する
- [ ] Task: `McpServerService` を実装する (Green)
  - [ ] `com.github.naoyukik.idecontrolmcp.services` に `@Service(Service.Level.APP)` の `McpServerService` を作成する
  - [ ] `CoroutineScope` をコンストラクタ注入し、起動処理をバックグラウンドで実行する (`architecture_rules.md:35`)
  - [ ] `Disposable` を実装し、`dispose()` で `Infra` のサーバー停止を呼ぶ
  - [ ] 起動成功時にポートと接続先 URL を INFO ログに出力する
  - [ ] 起動失敗時に WARN または ERROR ログを出力し、状態を失敗に遷移させる
  - [ ] テストを実行し、すべて通ることを確認する
- [ ] Task: 実装を整理する (Refactor)
  - [ ] 依存方向 (`App` から `Infra` への一方向) を確認する
  - [ ] テストを再実行し、通ることを確認する

- [ ] Task: Phase Verification & Checkpoint (Refer to workflow.md)

## Phase 4: 起動統合と既存機能との整合確認

- [ ] Task: `MyProjectActivity` から `McpServerService` への起動依頼を追加する (Red -> Green)
  - [ ] 起動時アクティビティが `McpServerService` の起動要求を呼ぶことを検証するテストを先に書く
  - [ ] 既存の `postStartupActivity` 登録 (`plugin.xml:17`) は変更せず、`execute` 内で起動依頼を追加する
  - [ ] 複数プロジェクトの起動でもサービスの冪等ガードにより 1 サーバーになることを確認する
- [ ] Task: 既存ツールウィンドウとの整合を確認する
  - [ ] `MyToolWindowFactory` (`plugin.xml:16`) の登録と動作が壊れていないことを確認する
  - [ ] `MyPluginTest` の既存テストがすべて通ることを確認する
- [ ] Task: 品質ゲートを通す
  - [ ] `./gradlew check verifyPlugin` を実行し、成功を確認する
  - [ ] Plugin Verifier が IDE バンドルライブラリとの衝突を報告した場合、evidence_report.md の Potential Regressions に従い `resolutionStrategy` で対応する

- [ ] Task: Phase Verification & Checkpoint (Refer to workflow.md)

## Phase 5: 手動検証

- [ ] Task: `runIde` による動作確認
  - [ ] IDE を起動し、idea.log に MCP サーバーの起動ログと接続先 URL が出ることを確認する
  - [ ] MCP クライアントから `http://127.0.0.1:<port>/mcp` へ `initialize` を送信し、応答を確認する
  - [ ] 追加でプロジェクトを開き、サーバーが 1 つのままであることを確認する
  - [ ] IDE を終了し、サーバーが停止することをログで確認する

- [ ] Task: Phase Verification & Checkpoint (Refer to workflow.md)
