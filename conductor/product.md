# Product Definition: ide-control-mcp

## 概要

`ide-control-mcp` は、IntelliJ IDEA 上で Model Context Protocol（MCP）経由の IDE 制御を提供するプラグインを目指すリポジトリである。MCP サーバーの起動とライフサイクル管理、Settings | AI からの待ち受けポート設定、および `close_project` ツールによる起動中プロジェクトの終了は実装済みだが、IDE 操作ツールのすべては公開していない。

テンプレート由来のサンプル実装は整理済みである。有効な場合に起動時アクティビティ（`McpServerStartupActivity`）が MCP サーバーの起動を依頼する。

MCP サーバーの起動・停止とライフサイクル管理は実装済みである。待ち受けポートと有効・無効は Settings | AI の `IDE Control MCP` ページで設定し、アプリケーションレベルで永続化される。有効・無効の既定値は有効で、OFF にするとサーバーが停止し、無効のまま IDE を再起動してもサーバーは起動しない。ポート変更は次回のサーバー起動時に反映される。`close_project` ツールはサーバー起動時に登録され、`projectPath` で指定した起動中プロジェクトを IntelliJ 標準の保存処理を伴って終了する。他の IDE 操作ツールの公開とクライアント通信手順の詳細は未実装である。プラグインの説明文はテンプレートのままだが、README と README.ja.md には本プラグインの MCP 接続設定を記載済みである。

## ターゲットユーザー

- IntelliJ IDEA で開発する開発者
- エージェントから IDE の操作を自動化したいユーザー

上記はリポジトリ名と Issue #5 の文脈から推測した想定である。ユーザーインタビューによる検証は未実施である。

## 中核機能（構想）

- MCP クライアントから IDE の操作を呼び出すためのサーバー機能
- プロジェクトコンテキストをエージェントへ提供する手段
- 操作結果を IDE のツールウィンドウで確認する手段

MCP クライアントから IDE の操作を呼び出すためのサーバー機能は `close_project` ツールとして実装済みだが、それ以外は構想であり、既存コードには対応する実装がない。

## 現在のスコープ外

- JetBrains Marketplace への公開（README の ToDo が未完了）
- プラグイン署名とデプロイトークンの設定
- カバレッジ計測と静的解析ツールの導入

## 参考

- Issue #5: docs: Conductor ドキュメントをセットアップ
- テンプレート: https://github.com/JetBrains/intellij-platform-plugin-template
