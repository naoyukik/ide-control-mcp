# 実装計画: TAKT の導入を取り除き conductor ワークフローへ統一する

Issue #52 および [spec.md](./spec.md) に基づく。各タスクは `conductor/workflow.md` の Standard Task Workflow (red / green / refactor の TDD) に従う。

本トラックは設定ファイルと `.gitignore` の削除が中心であり、新しい単体テストは追加しない。red / green の判定には git 管理状態の実測と検索結果を使う。

本トラックは Issue #52 の趣旨どおり、タスク内のコミット、`git notes` の付与、`plan.md` へのコミットハッシュの記録を `conductor/workflow.md` の標準手順どおり Phase 内で行う。

## アーキテクチャ設計

本番コードは変更しない。UI / App / Domain / Infra の層に変更はない。

- `.takt/.gitignore` / `.takt/config.yaml` / `.takt/schemas/conductor-review.json` / `.takt/workflows/conductor-development.yaml` (削除): `git rm` で削除する。`.takt/` ディレクトリごと消える。
- `.gitignore` (変更): `/.takt-poc/` の 1 行を削除する。
- `conductor/archive/` 配下 (変更しない): TAKT 言及を含む履歴をそのまま保持する。
- `conductor/workflow.md` / `build.gradle.kts` / `settings.gradle.kts` (変更しない): TAKT 言及が無い現状を確認のみ行う。

## Phase 1: .takt/ の削除と .gitignore の整理 [checkpoint: 4adf358]

- [x] Task: 現状を red として確認する
  - [x] `git ls-files | grep -i "^\.takt/"` で 4 ファイルの追跡を確認する
  - [x] `grep -n "takt-poc" .gitignore` で該当行 (109 行目) を確認する
- [x] Task: .takt/ 配下と .gitignore のエントリを削除する (green) `4adf358`
  - [x] `git rm .takt/.gitignore .takt/config.yaml .takt/schemas/conductor-review.json .takt/workflows/conductor-development.yaml` を実行する (FR-1)
  - [x] `.gitignore` から `/.takt-poc/` の行を削除する (FR-2)
  - [x] `git status` で削除 4 件と `.gitignore` の変更のみがステージされていることを確認する
- [x] Task: green を確認する
  - [x] `git ls-files | grep -i takt` の結果が `conductor/archive/` 配下のみになることを確認する (FR-3)
  - [x] 作業ツリーの検索 (`grep -rni takt`、`.git` と `conductor/archive/` を除く) で TAKT 記述が 0 件になることを確認する (FR-3)
  - [x] `.gitignore` に `/.takt-poc/` が存在しないことを確認する (FR-2)
- [x] Task: コミット前の書式検証を行う
  - [x] `CI=true ./gradlew ktfmtCheck` を実行する (Kotlin ファイルの変更は無いため通過するはず)
  - [x] 未整形が検出された場合は `CI=true ./gradlew ktfmtFormat` を実行し、`ktfmtCheck` が通ることを確認する
- [x] Task: Phase Verification & Checkpoint (workflow.md に従う)
  - [x] `CI=true ./gradlew check` を実行する
  - [x] アーカイブ配下が無変更であることを `git status` で確認する (FR-6)
  - [x] 手動検証の計画を提示し、HQ の確認を得る
  - [x] 検証レポートを `git notes` で対象コミットへ付与し、`plan.md` の Phase 見出しに `[checkpoint: 4adf358]` を記録する

## Phase 2: 残存確認と運用手順の検証 [checkpoint: 4adf358]

- [x] Task: 現行設定と正本の状態を確認する
  - [x] `git diff` で `conductor/workflow.md` が変更されていないことを確認する (FR-4)
  - [x] `grep -ni takt conductor/workflow.md` で TAKT 記述が 0 件であることを確認する (FR-4)
  - [x] `grep -ni takt build.gradle.kts settings.gradle.kts` が 0 件であることを確認する (FR-5)
  - [x] `conductor/index.md`、`conductor/tracks.md`、`conductor/tracks/` 配下 (本トラックを除く) に TAKT 記述が無いことを確認する
- [x] Task: アーカイブの無変更を確認する
  - [x] `git status` と `git diff --stat` で `conductor/archive/` 配下に変更が無いことを確認する (FR-6)
- [x] Task: ビルド健全性の最終確認
  - [x] `CI=true ./gradlew check` を実行する
- [x] Task: コミット前の書式検証を行う
  - [x] `CI=true ./gradlew ktfmtCheck` を実行する (Phase 2 でコード変更が無ければコミット対象は発生しない)
- [x] Task: Phase Verification & Checkpoint (workflow.md に従う)
  - [x] 手動検証の計画を提示し、HQ の確認を得る
  - [x] Phase 2 で変更が無い場合は Phase 1 の最終機能コミットを checkpoint 対象とする (空コミットは作らない)。`plan.md` の Phase 見出しに `[checkpoint: 4adf358]` を記録する

## 手動検証計画 (HQ 用)

自動検証の通過後、次を確認する。

1. リポジトリルートに `.takt/` ディレクトリが存在しないこと。
2. `.gitignore` を開き `takt` で検索して 0 件であること。
3. GitHub 上のブランチで `.takt/` 配下の 4 ファイルが削除されていること (push 後)。
4. 使用中のエージェント実行環境で TAKT 関連のコマンドやワークフロー参照が消えても平常に動作すること。

## 完了後の作業

- トラック完了後は `conductor/workflow.md` の「Track Archival」に従い `conductor/archive/` へ移動する。
- Issue #52 の残課題 (タスク 3: `conductor/tracks/18-pin-tab_20261221` の TAKT 記述除去) は本トラックのスコープ外である。Issue 側で管理する。
