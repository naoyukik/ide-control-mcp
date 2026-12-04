# 仕様: MCP サーバーの ON/OFF 切り替え

## 概要

Settings | AI の `IDE Control MCP` ページに MCP サーバーの ON/OFF を切り替えるトグル UI を追加する。切り替えた有効・無効の状態はアプリケーションレベルで永続化し、IDE の再起動後も維持する。OFF に切り替えた場合はサーバーを即座に停止し、ON に切り替えた場合は起動する。状態変更の履歴は既存のロギング方針に従ってログへ記録する。

対象 Issue: #15「feat: MCP の ON/OFF を切り替える」

## 機能要件

- FR-1: 設定ページに ON/OFF のトグル UI（チェックボックス）を表示する。既存の Settings | AI の `IDE Control MCP` ページに配置する。
- FR-2: 有効・無効の状態を App スコープで永続化する。既存の `McpServerSettingsService`（`mcpServerSettings.xml`）へ `enabled` として保存する。既定値は有効（`true`）とし、既存ユーザーの動作を変えない。
- FR-3: OFF への切替適用時にサーバーを停止する。ON への切替適用時にサーバーを起動する。適用は設定ページの OK / Apply（`DialogPanel.apply()`）を起点とする。
- FR-4: IDE 起動時に無効状態ならサーバーを自動起動しない。有効状態なら従来どおり `McpServerStartupActivity` が起動する。
- FR-5: ON と OFF の状態変更を INFO レベルのログへ記録する。既存の `thisLogger().info(...)` 方式に合わせる。

## 非機能要件

- 依存方向は `UI -> App -> Domain <- Infra` を遵守する。`Domain` は IntelliJ Platform に依存しない純粋な Kotlin のまま保つ。
- Issue #13 の実装した起動の冪等ガード（`McpServerStateModel.requestStart`）、`FAILED` 状態、`dispose` 停止の構造を壊さない。OFF 要求は既存の `disposed` フラグと同じ AtomicBoolean ベースのガードで停止要求を表現し、起動中（`STARTING`）への停止要求は起動処理の完了後に停止を反映する。
- 起動失敗（`FAILED`）状態で OFF を適用した場合、状態は `NOT_STARTED` へ戻す。`McpServerLifecycleImpl.stop()` は未起動なら何もしないため安全であり、次の ON で起動を再試行できる。
- 停止処理は UI スレッド（EDT）をブロックしない。`McpServerLifecycle.stop()` は `runBlocking` を含むため、設定ページの適用からはコルーチンスコープ経由で呼び出す。
- UI 文言は英語で `MyBundle.properties` に追加する（`product-guidelines.md` の言語方針に従う）。

## 受け入れ基準

- IDE 内の設定ページで ON/OFF を切り替えられる。
- OFF にすると MCP サーバーが停止し、クライアントから接続できなくなる。
- ON にすると MCP サーバーが設定ポートで起動する。
- 有効・無効の状態が IDE の再起動後も維持される。無効のまま再起動した場合、サーバーは起動しない。
- ON と OFF の切替がログに記録される。

## スコープ外

- ツールウィンドウや通知バルーンからの ON/OFF 切り替え。切替 UI は設定ページに限定する。
- 起動失敗（`FAILED` 状態）からの自動再試行。既存のとおり次回の起動要求時に再試行する。
- MCP サーバーが公開する IDE 操作ツールの実装。
- プラグイン説明文（`plugin.xml` の `description`）と README の本件に伴う更新。
