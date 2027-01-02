# Product Definition: ide-control-mcp

## 概要

`ide-control-mcp` は、IntelliJ IDEA 上で Model Context Protocol（MCP）経由の IDE 制御を提供するプラグインである。JetBrains 公式 `mcp-server` プラグイン（`com.intellij.mcpServer`）の `McpToolset` 拡張ポイント経由で `open_project` / `close_project` / `pin_tab` / `unpin_tab` の 4 ツールを公開する。JSON スキーマ生成、引数デコード、ディスパッチ、エラー処理、プロジェクト解決は公式フレームワークへ委譲する。2026-12-31 の実機検証で 4 ツールの公式経路での動作を確認済みだ。

公式フレームワークは全ツールへ `projectPath` を自動注入し、最低 1 つの既存オープンプロジェクトを要求する（方針 1）。既存オープンプロジェクトの発見経路は `noSuitableProjectError` のエラー本文と `structuredContent` の列挙である。`open_project` は呼び出し対象の既存オープンプロジェクトを暗黙 `projectPath` に、開きたいプロジェクトルートの絶対パスを `path_to_open` に指定する。常に新規ウィンドウで開き、既開なら新規ウィンドウを開かず成功応答を返し、信頼判定は IDE 標準のダイアログへ委ねる。`pin_tab` / `unpin_tab` は `file_path`（絶対パスまたはプロジェクトルート相対パス）を引き、開いているすべてのタブグループを対象として解決後パスと実測ピン状態を応答に含める。`close_project` はフレームワークが解決したプロジェクトを IntelliJ 標準の保存処理を伴って終了する。

自前の Ktor CIO + MCP Kotlin SDK による Streamable HTTP サーバーと Settings | AI の `IDE Control MCP` 設定画面は、既存クライアントとの互換性を保つため当面併存する。待ち受けポートと有効・無効は同ページで設定し、アプリケーションレベルで永続化する。有効・無効の既定値は有効で、OFF にするとサーバーが停止し、無効のまま IDE を再起動しても起動しない。ポートは保存値を優先し、使用中でも別ポートへ逃がさずエラーを出力して起動しない。保存値がない場合は 65501 から 65535 までの空きポートを昇順に探索し、選択した値を永続化する。すべて使用中の場合はエラーを返して保存しない。自前サーバーは認証なしのため、同意ゲートを持つ公式サーバーへの移行を推奨する。次序「#56 の実機検証完了 → #57 の撤去」に従い、自前サーバー一式・設定 UI・関連依存の削除は Issue #57 が担う。本プラグインは公式サーバー経由の 4 ツール以外の IDE 操作を公開していない。README と README.ja.md、plugin.xml の説明文には公式接続方式と移行案内を記載済みである。macOS (APFS) でのパス一致の実機検証は未実施だが、動作仕様は現行から変更していない。

## ターゲットユーザー

- IntelliJ IDEA で開発する開発者
- エージェントから IDE の操作を自動化したいユーザー

上記はリポジトリ名と Issue #5 の文脈から推測した想定である。ユーザーインタビューによる検証は未実施である。

## 中核機能（構想）

- MCP クライアントから IDE の操作を呼び出すためのサーバー機能
- プロジェクトコンテキストをエージェントへ提供する手段
- 操作結果を IDE のツールウィンドウで確認する手段

MCP クライアントから IDE の操作を呼び出すためのサーバー機能は `close_project` ツール、`open_project` ツール、`pin_tab` ツール、`unpin_tab` ツールとして実装済みだが、それ以外の IDE 操作は構想であり、既存コードには対応する実装がない。

## 現在のスコープ外

- JetBrains Marketplace への公開（README の ToDo が未完了）
- プラグイン署名とデプロイトークンの設定
- カバレッジ計測と静的解析ツールの導入

## 参考

- Issue #5: docs: Conductor ドキュメントをセットアップ
- テンプレート: https://github.com/JetBrains/intellij-platform-plugin-template
