# Spec: MCP サーバー起動機能 (Issue #13)

- **Track ID**: mcp-server-startup_20261128
- **Track Type**: Feature
- **参照 Issue**: #13 (feat: MCP サーバーを立ち上げる)
- **調査記録**: [evidence_report.md](./evidence_report.md)

## Overview

IntelliJ IDEA プラグイン `ide-control-mcp` に MCP サーバーの起動とライフサイクル管理を実装する。プラグインを有効にした IDE で MCP サーバーが起動し、クライアントが接続できる状態を作る。本トラックはサーバーの起動と停止までを対象とし、IDE 操作ツールの公開は対象外である。

## Background

本プロジェクトは MCP 経由の IDE 制御を提供するプラグインを目指すが、MCP サーバー機能は未実装である (`conductor/product.md:13`)。エージェントから IDE 操作を呼び出すには、プラグイン内で MCP サーバーを起動し、クライアントが接続できる状態が必要である。

実装前調査の結果、以下を採用する。根拠と詳細な挙動は [evidence_report.md](./evidence_report.md) に集約する。

- MCP 実装ライブラリ: 公式 MCP Kotlin SDK (`io.modelcontextprotocol:kotlin-sdk-server` 0.16.0)
- トランスポート: Streamable HTTP (エンドポイントパス `/mcp`)
- ライフサイクル単位: App レベル (IDE ごとに 1 サーバー)
- 待ち受け: `127.0.0.1` の固定ポート
- アーキテクチャ: `Domain` / `Infra` / `App` の 3 層構成。`Domain` にサーバー状態モデルとライフサイクルインターフェースを純粋 Kotlin で定義し、`Infra` が MCP Kotlin SDK と Ktor による実装を `Domain` のインターフェースとして提供し、`App` の `McpServerService` は `Domain` のインターフェース経由で `Infra` を利用する。UI への状態表示は本 Issue のスコープ外とする (2026-11-28 のレビュー指摘を採用した方針。経緯は evidence_report.md 8 章参照)

## Functional Requirements

1. プラグイン起動時に MCP サーバーを起動する処理を追加する
2. サーバーの起動・停止を管理するライフサイクルを実装する
3. 起動結果と接続先をログで確認できるようにする
4. 起動時アクティビティの登録を維持し、削除したテンプレートクラスの残存参照がないことを確認する

## Non-Functional Requirements

- アーキテクチャ規約 (`conductor/code_styleguides/architecture_rules.md`) に準拠する。依存方向は `UI -> App -> Domain <- Infra` とし、`Infra` は `Domain` に定義したインターフェースを実装する (`architecture_rules.md:11,23`)。`Infra` から `App`・`UI` への参照と、`Domain` からの `com.intellij.*` import を持たない (`architecture_rules.md:27,30`)
- UI スレッドをブロックしない。サーバー起動はバックグラウンドで実行する
- IDE のシャットダウンおよびプラグイン無効化時にサーバーを停止し、リソースを解放する
- 技術スタックの変更は `conductor/tech-stack.md` を実装に先行して更新する (`conductor/tech-stack.md:46-48`)
- テストは `conductor/workflow.md` の TDD 手法 (Red -> Green -> Refactor) に従う。`Domain` のテストは IntelliJ Platform を起動せずに実行できる状態を保つ (`architecture_rules.md:68`)

## Acceptance Criteria

- プラグインを有効にした IDE で MCP サーバーが `127.0.0.1` の固定ポートで起動する
- MCP クライアントが Streamable HTTP エンドポイントへ `initialize` 要求を送信し、標準応答を受信できる
- 起動成功時、ポートと接続先 URL がログに出力される
- 起動失敗時、エラーログが出力され、IDE の動作は妨げられない
- 複数プロジェクトを開いてもサーバーは 1 つだけ起動する
- IDE 終了時にサーバーが停止する
- `./gradlew check verifyPlugin` が成功する
- 起動時アクティビティの登録が維持され、削除したテンプレートクラスの残存参照がない

## Out of Scope

- MCP ツール (IDE 操作 API) の公開
- プロジェクトコンテキストの提供
- ポート等のユーザー設定 UI、ツールウィンドウからの手動制御
- サンプル由来 `My` 接頭辞クラスの削除・置換は Review Fixes #9 で対応済み (2026-11-30)。`McpServerStartupActivity` が起動を依頼する
- Marketplace 公開、署名、デプロイ
- IDE バンドルライブラリとの衝突が `verifyPlugin` で検出された場合の `resolutionStrategy` 調整は、検出を前提に本トラック内で対応する。ただし調整方針は evidence_report.md の Potential Regressions に従う
