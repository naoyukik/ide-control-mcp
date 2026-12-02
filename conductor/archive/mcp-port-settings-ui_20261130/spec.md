# Specification: MCP ポート設定 UI (Issue #14)

- **Track ID**: mcp-port-settings-ui_20261130
- **Track Type**: Feature
- **Issue**: https://github.com/naoyukik/ide-control-mcp/issues/14
- **Branch**: 14-mcp-port-settings-ui

## Overview

MCP サーバーの待ち受けポートは現在 `McpServerEndpoint.PORT = 3000` の定数固定であり、
利用者が変更する手段がない。そのため既存サービスとのポート衝突を回避できない。

本トラックは、プラグインの設定画面にポート番号の入力欄を追加し、検証して永続化する。
保存したポートは次回の MCP サーバー起動時に読み込まれる。
Issue #13 が実装した起動・停止処理の構造 (冪等ガード、FAILED 状態、dispose 停止) を変更せず、
ポートの受け渡しのみを追加する。

## Functional Requirements

- **FR1: 設定画面の提供**
  Settings (Preferences) | AI 配下にプラグインの設定ページを置き、MCP サーバーのポート番号を
  入力できる。初期表示値は保存済みのポート (未設定時は既定値 3000) とする。
- **FR2: 有効範囲の検証**
  ポート番号は `1..65535` を有効とする。範囲外 (0、65536 以上、負数) と非数値は
  入力時点でインラインエラーを表示し、OK / Apply をブロックする。
  (port 0 は OS の一時ポート割当を意味し、固定エンドポイントの保存値として無意味なため除外する)
- **FR3: 重複ポートの検証**
  適用時点で、対象ポートがローカルで既に占有されている場合はインラインエラーを表示し、
  適用をブロックする。ただし実行中の本プラグインのサーバーが使用中のポートは除外する。
  判定は localhost の `ServerSocket` bind 試行とし、プラグイン自身のサーバー起動処理は行わない。
- **FR4: 永続化**
  適用したポートは `PersistentStateComponent` によりアプリケーションレベルで永続化され、
  IDE 再起動後も維持される。永続化ファイルが範囲外の値を含む場合は既定値 3000 へ戻す。
- **FR5: 次回起動時への反映**
  `McpServerService.requestStart()` は起動要求のタイミングで保存済みポートを読み込み、
  そのポートでサーバーを起動する。起動ログは実際のバインド先 URL を出力する。
- **FR6: 実行中サーバーへの非介入**
  設定の適用は実行中のサーバーを停止・再起動しない。変更は保存のみ行い、
  次回のサーバー起動 (次回 IDE 起動時) に反映される。設定画面にその旨を表示する。
- **FR7: 起動失敗時の通知維持**
  保存済みポートでのバインド失敗 (他プロセスの起動後占有など) は、Issue #13 と同じ経路で
  FAILED 状態への遷移と WARN ログにより通知する。自動再試行とポート変更に伴う自動再起動は行わない。

## Non-Functional Requirements

- 4 層アーキテクチャ (UI / App / Domain / Infra) の依存方向を遵守する
  (`architecture_rules.md`)。検証ルール (範囲) は Domain に置きプラットフォーム非依存で
  単体テスト可能とする。UI 層 `settings` パッケージの新設に先立ち対応表を更新する
- UI 文言は英語とする (`product-guidelines.md:5`)。文言キーは `MyBundle.properties` に集約する
- 重複検証の bind 試行は localhost の一時ソケットのみに限定し、EDT を長時間ブロックしない
- 新規コードのカバレッジ目標は 80% 超とする (`workflow.md:10-12`)
- 各 Phase のコミット直前に `CI=true ./gradlew ktfmtCheck` (失敗時 `ktfmtFormat` + 再 check) を
  実行する (`workflow.md:14-18`)

## Acceptance Criteria

- 設定画面でポート番号を変更し OK を押すと保存される
- IDE 再起動後、設定画面に保存値が表示され、idea.log の起動ログが保存ポートの URL を出力する
- MCP クライアントが保存ポートの URL で `initialize` に成功する
- 範囲外・非数値の入力で設定画面にインラインエラーが表示され、適用できない
- 占有ポート (自サーバーのポートを除く) で適用するとインラインエラーが表示され、適用できない
- 実行中の IDE で設定を変更してもサーバーは再起動しない
- `CI=true ./gradlew check verifyPlugin` が成功する

## Out of Scope

- 実行中サーバーの動的再起動とポートのホットリロード
- 手動の起動・停止 UI
- ホストとパス (`/mcp`) の設定化
- プロジェクトごとの個別ポート設定
- Marketplace 公開、署名、デプロイトークン
