# 仕様: TAKT の導入を取り除き conductor ワークフローへ統一する

## 概要

TAKT は今後使用しない。Issue #46 の調査を経て導入した `.takt/` の設定とワークフローをリポジトリから解消し、`conductor/workflow.md` による標準の conductor ワークフローへ戻す。対象 Issue は #52「chore: TAKT の導入を取り除き conductor ワークフローへ統一する」。

本トラックの変更対象は `.takt/` 配下の削除と `.gitignore` の整理、および残存確認である。アーカイブ済み履歴は過去の実行記録として保持し、一切書き換えない。

## 機能要件

- FR-1: `.takt/` 配下の 4 ファイル (`.takt/.gitignore`、`.takt/config.yaml`、`.takt/schemas/conductor-review.json`、`.takt/workflows/conductor-development.yaml`) を `git rm` で削除する。
- FR-2: `.gitignore` から `/.takt-poc/` の行 (現在の 109 行目) を削除する。
- FR-3: 削除後、`git ls-files` と作業ツリーの検索で TAKT の残存が `conductor/archive/` 配下のみになることを確認する。
- FR-4: `conductor/workflow.md` が正本のまま変更されていないこと、TAKT の直接言及を含まないことを確認する (現状確認のみ、編集はしない)。
- FR-5: `build.gradle.kts` / `settings.gradle.kts` に TAKT 依存が無いことを確認する (現状確認のみ、編集はしない)。
- FR-6: `conductor/archive/` 配下 (takt-introduction_20261212、project-open_20261213 等の TAKT 言及を含む) は一切変更しない。
- FR-7: 本トラック以降のタスク実行は `conductor/workflow.md` の Standard Task Workflow (Phase ごとのコミット、`git notes` による検証レポート付与、`plan.md` への `[checkpoint: <sha>]` 記録) に従う。本トラックの `plan.md` に TAKT 前提の保留手順は記述しない。

## 非機能要件

- 本番コードは変更しない。Kotlin ソース、`plugin.xml`、Gradle スクリプトに変更はなく、UI / App / Domain / Infra の依存方向に影響しない (`conductor/code_styleguides/architecture_rules.md`)。
- 削除は `git rm` で行い、作業ツリーに `.takt/` の残骸を残さない。
- 書式: Kotlin ファイルを変更しないため ktfmt の整形対象は発生しない。各 Phase のコミット前に `CI=true ./gradlew ktfmtCheck` を実行し、現状維持を確認する。

## 受け入れ基準

- `git ls-files | grep -i takt` の結果が `conductor/archive/` 配下のみになる。
- 作業ツリー全体の検索 (`.git` と `conductor/archive/` を除く) で TAKT 記述が 0 件になる。
- `.gitignore` に `/.takt-poc/` が存在しない。
- `git diff` で `conductor/workflow.md`、`build.gradle.kts`、`settings.gradle.kts` が変更されていない。
- `git status` で `conductor/archive/` 配下に変更が無い。
- `CI=true ./gradlew check` が成功する。
- 本トラックの `plan.md` に TAKT 前提の保留手順が記述されていない。

## スコープ外 (2026-12-25 の HQ 決定)

- Issue #52 タスク 3: `conductor/tracks/18-pin-tab_20261221/plan.md:5` と `evidence_report.md:277-287` の TAKT 記述の除去。対象ファイルは未マージの `18-pin-tab` ブランチ (別 worktree) にのみ存在するため、Issue 側の残課題として本トラックでは扱わない。
- 「TAKT は不使用」の現行方針の 1 行追記。アーカイブと現行の区別は既存の構造 (アーカイブ済みトラックと `conductor/tracks/` の分離) で十分とする。
- `conductor/archive/` 配下の TAKT 言及の除去・書き換え。過去の判断と実行記録として保持する。

## 未解決事項

- なし。スコープ確定に必要な決定は 2026-12-25 に HQ が行い、本仕様へ反映済みである。
