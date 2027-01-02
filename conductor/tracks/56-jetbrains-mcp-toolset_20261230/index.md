# Track: 56-jetbrains-mcp-toolset_20261230

Issue #56「feat: JetBrains MCP ツールとして 4 機能を追加」に対応するトラック。

## 成果物

- [Evidence Report](./evidence_report.md) — 実装前調査の記録（autonomous-researcher Step 1-4）
- [Spec](./spec.md) — 仕様（真実の単一情報源）
- [Plan](./plan.md) — 実装計画（Phase 構成、検証タスク）
- [Metadata](./metadata.json) — トラックの状態管理

## 概要

`open_project` / `close_project` / `pin_tab` / `unpin_tab` の 4 ツールを、JetBrains 公式 `mcp-server` プラグインの `McpToolset` 拡張ポイント経由で公開する。スキーマ生成、ディスパッチ、エラー処理、プロジェクト解決を公式フレームワークへ委譲する。本 track では公式経路で 4 ツールを利用可能にして実機検証までを完了する。自前の Ktor サーバー一式の削除は Issue #57 が本 track の実機検証完了後に実行する（次序: #56 実機検証完了 → #57 撤去）。

## 主要な意思決定

- 方針 1（HQ 決定 2026-12-31）: JetBrains MCP の「最低 1 つの既存オープンプロジェクトが必要」という制限を受け入れる。既存オープンプロジェクトの発見経路は公式 `noSuitableProjectError` のエラー列挙とする。Issue #43（`list_projects`）は前提から外し、別 Issue のまま扱う。
- `close_project` / `pin_tab` / `unpin_tab` は明示 `projectPath` を廃止し、フレームワーク暗黙の `projectPath` と `currentCoroutineContext().project` へ移行する。
- `open_project` は固有パラメータ `path_to_open` で開く対象を指定する。既存の挙動（常に新規ウィンドウ、既開なら成功応答、信頼ダイアログ委譲）は維持する。`projectPath` が拒否されたら公式 `noSuitableProjectError` のエラー列挙から再選択する。
- `isExperimental()` は `false`。説明文は自前実装で運用済みの本文を引き継ぐ。
