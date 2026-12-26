# Evidence Report: TAKT の導入を取り除き conductor ワークフローへ統一する

Issue #52 の実装前調査 (autonomous-researcher Step 1-4) の記録。調査日は 2026-12-25、作業ブランチは `52-remove-takt` (origin/main の eba60ee 相当)。

## 1. Discovery (Step 1)

対象 Issue は #52「chore: TAKT の導入を取り除き conductor ワークフローへ統一する」。`gh issue view 52` で全文を確認した。要点は次のとおり。

- TAKT は今後使用しない。Issue #46 の調査を経て `.takt/` を導入し conductor と併用したが、Issue 18 の仕上げで「TAKT 完了後に人間がコミット・`git notes`・`plan.md` 記録を行う」保留手順がトラック文書へ持ち込まれた。
- `conductor/workflow.md` 本来の手順と TAKT 前提の保留手順が併存している状態を解消し、conductor 標準へ戻す。
- アーカイブ済み履歴は書き換えない方針を維持する。

## 2. Codebase Exploration (Step 2)

### 2.1 TAKT 設定の実在

`git ls-files` と作業ディレクトリの確認により、Issue の記述どおり次の 4 ファイルが git 管理されている。

- `.takt/.gitignore`
- `.takt/config.yaml`
- `.takt/schemas/conductor-review.json`
- `.takt/workflows/conductor-development.yaml`

### 2.2 .gitignore

`.gitignore` の 109 行目に `/.takt-poc/` がある。PoC の一時ディレクトリ本体は既に存在せず、設定のみ残存している。`.gitignore` 内の TAKT 関連記述はこの 1 行のみ。

### 2.3 Gradle と workflow.md の現状

- `build.gradle.kts` / `settings.gradle.kts` に TAKT 依存は無い (`grep -ni takt` で 0 件)。Issue の「維持する」条件を現時点で満たしている。
- `conductor/workflow.md` に TAKT の直接言及は無い。正本は `workflow.md` のままであり、本トラックで編集する必要はない。

### 2.4 TAKT 記述の所在 (本ブランチ)

作業ツリーの全ファイル検索 (`grep -rni takt`、`.git` を除く) により、TAKT 記述は次の 2 箇所に限られる。

- `.gitignore:109` (`/.takt-poc/`)
- `conductor/archive/` 配下 (takt-introduction_20261212 の全ファイル、project-open_20261213 の plan.md:5 と evidence_report.md:120, 222, 243, 265)

つまり `.takt/` の 4 ファイルと `.gitignore` の 1 行を削除すれば、現行設定から TAKT は消える。アーカイブ配下は方針どおり無変更とする。

### 2.5 18-pin-tab トラック文書の所在 (重要)

Issue タスク 3 の編集対象 `conductor/tracks/18-pin-tab_20261221/` は本ブランチに存在しない。`git worktree list` と `git grep 18-pin-tab ブランチ` により、次を確認した。

- 同トラックは未マージの `18-pin-tab` ブランチ (worktree `Z:/projects/ide-control-mcp-worktree/18-pin-tab`、merge-base は現在の main と同一の eba60ee) にのみ存在する。
- TAKT 記述は 3 箇所: `plan.md:5` (TAKT 前提の保留手順の段落)、`evidence_report.md:277` と 279 (第 10 節「TAKT 完了後の conductor の手順」。Issue の指す 277-287 に相当)。
- 同ブランチの実装と自動検証は完了しているが、実機手動検証は HQ 委任で保留中、push / PR / merge / アーカイブは未実施である。

### 2.6 慣習の確認

- トラック文書の構成は 50 トラック (`conductor/tracks/50-jetbrains-marketplace-publish_20261218/`) に倣う: `index.md`、`metadata.json` (trackId / type / issue / status / createdAt / updatedAt / description / documents 形式)、`spec.md`、`plan.md`、`evidence_report.md`。
- `conductor/tracks.md` の登録形式は `- [ ] **Track: <説明>** *Link: [<ID>](./tracks/<ID>/index.md)*`。
- `conductor/workflow.md` の「New Track Workflow」は evidence_report.md の保存と未解決事項の解消を要求しており、本レポートがそれに対応する。

## 3. Clarifying Questions (Step 3)

2026-12-25 に HQ へ 4 点を質問し、全て回答を得た。未解決事項は残っていない。

1. 18-pin-tab トラック文書の扱い → 本トラックのスコープ外とする。Issue 側の残課題として残す。
2. 「TAKT は不使用」の現行方針の記載先 → 追記しない。既存の構造で十分とする。
3. トラック文書生成後のコミット → コミットせず、ファイル生成と報告のみ。初期コミットは後続の実装フェーズへ引き継ぐ。
4. トラック種別 → chore で確定。

## 4. Architecture Design (Step 4)

### 4.1 スコープ設計

本番コード (Kotlin / `plugin.xml` / Gradle スクリプト) は変更しない。変更対象は `.takt/` 4 ファイルの削除と `.gitignore` の 1 行削除に限定する。Phase 構成は「削除 (Phase 1)」と「残存確認 (Phase 2)」の 2 Phase とする。

### 4.2 検証方式

単体テストを追加しない代わりに、git 管理状態の実測を red / green の判定に使う。

- red: `git ls-files` と `grep` で TAKT 記述の現状を確認する。
- green: 削除後に `git ls-files | grep -i takt` が `conductor/archive/` 配下のみになり、作業ツリー検索で 0 件になる。
- 健全性: `CI=true ./gradlew check` と `CI=true ./gradlew ktfmtCheck` を各 Phase で実行する。

### 4.3 運用手順の復帰

本トラックの `plan.md` には TAKT 前提の保留手順を記述しない。Phase ごとのコミット、`git notes`、`[checkpoint: <sha>]` 記録は `conductor/workflow.md` の「Attach Task Summary with Git Notes」と「Phase Completion Verification and Checkpointing Protocol」に従い Phase 内で実施する。これにより Issue タスク 4 (運用の復帰) は本トラック自身の実行方法で示す。

### 4.4 外部調査

本トラックはライブラリや外部 API を扱わないため、Context7 等の一次情報調査は不要と判断した。Kotlin / JetBrains Plugin SDK の API 変更も本件には関与しない。

## 5. 残る制約

- `18-pin-tab` ブランチのマージ順序によっては、main へ TAKT 記述が流入する可能性がある (Issue 側残課題として HQ が管理する)。
- アーカイブ済みトラック内の TAKT 言及は履歴として残る。`git ls-files | grep -i takt` の結果が `conductor/archive/` 配下のみになることが本トラックの完了条件であり、0 件になることではない。
