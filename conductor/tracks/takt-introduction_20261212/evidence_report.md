# Evidence Report: Issue #46

## Discovery Summary

- 課題: TAKT の導入可否を判断し、conductor のトラック運用との共存方針を決める。
- 制約: Kotlin 製 IntelliJ プラグインのビルド依存は変更しない。
- 成功条件: 調査、環境確認、棲み分け判断、PoC 検証、導入／見送りの記録が揃うこと。
- 未確定事項: 仕様詳細は今回は詰めない（ユーザー指示）。

## Codebase Findings

- `conductor/workflow.md` — SDD の規約。TDD、Phase checkpoint、コミット前 ktfmt ゲート、autonomous-researcher を定義する。
- `conductor/tracks.md` — トラック登録簿。
- `build.gradle.kts` — Kotlin / Gradle のビルド定義。TAKT はここへ追加しない。

## Clarifying Questions

- ユーザーが「仕様の詳細は詰めず、トラックと worktree の展開を優先」と明示したため、詳細は実装フェーズへ委譲する。

## Architecture Options

- 実装フェーズで比較する。今回は選定しない。

## Evidence

- https://github.com/nrslib/takt/tree/main — README。MIT ライセンス、Node.js `>=22.22.0`、Git `>=2.38`。TypeScript 製 CLI で npm 配布。
- 調査日: 2026-12-12

## Phase 1: TAKT 調査結果

一次情報として `README.md`、`docs/workflows.md`、`docs/cli-reference.md`、`docs/configuration.md`、`LICENSE`、`package.json` を 2026-12-12 に取得した。

### TAKT の目的と機能

- TAKT は AI コーディングエージェントを反復可能な開発ワークフローへ変えるオープンソース CLI である。計画、実装、レビュー、修正のループを YAML で定義し、ステップごとに persona、権限、policy、knowledge、instruction、出力契約を与える。
- ルール評価で `COMPLETE`、`ABORT` または次ステップへ遷移させる。レビューを省略できず、指摘があれば修正ステップへ戻す構造をワークフロー側で強制できる。
- キュー済みタスクを分離 worktree で実行し、ログとレポートを残す。タスクから PR までの経路を追跡できる。
- provider は `claude-sdk`（既定）、`codex`、`opencode`、`pi`、`deepseek-harness`、`claude-headless`、`cursor`、`copilot`、`kiro`、`devin`、`mock` 等である。SDK 系は `takt install <provider>` で管理下に SDK を導入する。`opencode` は OpenCode v2 CLI と `takt install opencode` の両方を要求する。
- 組み込みワークフローに `default`、`maintenance`、`simple`、`pure`、`review`、`review-fix` 等がある。解決順序はプロジェクト `.takt/workflows/`、グローバル `~/.takt/workflows/`、組み込みの順である。
- CLI の要点は `takt run`（キュー実行）、`takt workflow doctor`（検証）、`takt workflow init`（雛形作成）、`takt eject`（組み込みコピー）、`--pipeline`（非対話）、`--provider`、`TAKT_CONFIG_DIR`（グローバル設定ディレクトリの変更）である。
- ライセンスは MIT である。npm の `takt` 最新版は `0.80.0`（調査時点）で、`engines.node` は `>=22.22.0` である。
- 設定はグローバル `~/.takt/config.yaml` とプロジェクト `.takt/config.yaml`、または `runtime.yaml` に書く。カスタムスクリプト実行、MCP サーバー、コマンドゲート等のポリシーは既定で拒否される。

### 実行環境の確認結果

| 要素 | 要件 | 実測 | 判定 |
| --- | --- | --- | --- |
| Node.js | `>=22.22.0` | `v24.22.1` | 満たす |
| npm | SDK 管理インストールに必要 | `11.19.1` | 使用可能 |
| Git | `>=2.38`（`git merge-tree --write-tree` のため） | `2.56.1.windows.2` | 満たす |
| OpenCode CLI | v2（`opencode` provider） | `opencode v2.5.1` | 満たす |
| GitHub CLI | 任意（Issue / PR 連携） | `gh 2.106.1` | 使用可能 |

### Phase 1 の検証範囲と委任解釈

- 変更ファイルは本レポートと `plan.md` のみであり、コードファイルはない。TDD の Red / Green とカバレッジ測定は対象コードがないため適用しない。
- `conductor/workflow.md` の Phase checkpoint はユーザー確認を要求するが、ユーザーが「判断委任として進め、質問で止めず、解釈と根拠を報告に書く」と明示したため、確認待ちを自己検証で代替した。
- Gradle による `ktfmtCheck`、`test`、`check` は Phase 3 で実行する。
