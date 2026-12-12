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

## Phase 2: 棲み分け判断と設定方針

### 判断: 併用（conductor を正とし、TAKT は任意の実行エンジン）

- conductor は本リポジトリのトラック統治である。`spec.md`、`plan.md`、`evidence_report.md`、`tracks.md` の状態遷移、完了、アーカイブ、Git note による checkpoint、ktfmt ゲートは conductor 側に残す。
- TAKT は置き換え対象ではない。TAKT は YAML ワークフローでステップ遷移、権限、コンテキストを機械的に強制する実行エンジンであり、conductor のトラック登録簿や完了条件を知らない。
- 併用時は conductor のタスクを TAKT タスクとして実行し、TAKT のレポートとログ（`.takt/runs/`）を証拠の一部として参照する。完了判定は conductor の `plan.md` と Git 履歴で行う。
- TAKT は Kotlin / Gradle のビルド依存にはしない。`build.gradle.kts` と `settings.gradle.kts` に TAKT を追加しないことを維持する。
- 自動 PR、自動マージ、push は初期運用では有効化しない。TAKT 実行は conductor トラックの作業であり、コミットと push の最終確認は人間と conductor の手順に残す。

### 設定方針

- プロジェクト設定は `.takt/config.yaml` とし、provider は `opencode`、初期モデルは PoC で検証した `opencode-go/muse-ember-1.1-free`、言語は `ja`、`auto_pr: false` とする。
- ワークフローは `.takt/workflows/poc.yaml` に置く。`plan` → `implement` → `review` →（`Needs fix` の場合）`fix` → `review` の最小ループであり、利用しながらプロジェクト向けに一般化する。
- `.takt/.gitignore` は TAKT の既定に従い、実行生成物（`runs`、`tasks` 等）を無視し、`config.yaml` と `workflows/` だけを追跡対象とする。
- SDK は `takt install opencode` で管理ディレクトリに入れる。グローバル環境への常駐導入は本トラックでは行わず、利用者は必要時に TAKT の指示で導入する。
- カスタムスクリプトの実行権限（command gates / machine checks）と MCP ポリシーは既定の拒否を維持する。必要になった時点で別途判断する。

### PoC の方法と結果

- 隔離方法: メインの worktree 内 `.takt-poc/` に TAKT `0.80.0` をローカルインストールし（`npm install --prefix .takt-poc takt@0.80.0`、グローバルインストールなし）、`TAKT_CONFIG_DIR` を `.takt-poc/config` に向けて `takt install opencode` を実行した（SDK は `.takt-poc/config` 内に約 64M で導入され、`opencode SDK/runtime is ready.` と表示された）。
- PoC リポジトリ: `HEAD` が `ee8bf4b` のクローンを `.takt-poc/poc-repo` に作成し、その中で `.takt/config.yaml` と `.takt/workflows/poc.yaml` を定義した。`takt workflow doctor poc` は、当初 `reviewer` ペルソナが存在せず失敗したため、組み込みカタログの `coding-reviewer` へ修正して成功した。
- 実行: `takt --pipeline --skip-git --workflow poc --provider opencode --model opencode-go/muse-ember-1.1-free` で、小さな課題「リポジトリ直下に `TAKT_POC.md` を作成し、内容は 1 行 `takt poc ok` のみとし、他のファイルを変更しない」を実行した。
- 結果: ワークフローは `Workflow completed (3 iterations, 58.8s)` で成功した。run は `20261212-103359-create-a-file-named-takt-poc-m`、開始 `2026-12-12T10:33:59.135Z`、終了 `2026-12-12T10:34:57.969Z`、状態 `completed` である。
- 遷移: `plan`（編集禁止）→ `implement`（編集許可）→ `review`（編集禁止、`Approved`）→ `COMPLETE` で、3 イテレーションだった。`fix` ステップは未実行である。レビューが初回で承認したためであり、`fix` の遷移と編集権限は doctor の検証範囲に留まる。
- 成果物: PoC リポジトリ直下の `TAKT_POC.md` は 12 バイト（`takt poc ok\n`）で 1 行のみだった。レビューは「追跡済みファイルへの差分はなく、他のファイルを改変した形跡はない」と判定した。
- 影響範囲: メインの worktree 直下には `TAKT_POC.md` は作成されなかった。PoC の変更は `.takt-poc/poc-repo` 内に限定された。実行後に `.takt-poc/` は削除し、再現に必要なワークフローと設定は本リポジトリの `.takt/` へ最小形で残す。
- 観測事項: TAKT は実行時にステップごとの編集可否を適用し、レビュー判定を構造化出力で処理した。`--skip-git` によりブランチ作成、コミット、push は行われなかった。

## Phase 3: 結論

### 結論: 併用による条件付き導入

TAKT は conductor と併用する形で条件付き導入する。conductor をトラック統治の正とし、TAKT は conductor タスクの任意実行エンジンとして試行する。

根拠は次のとおりである。

- 環境要件を満たす。Node.js `v24.22.1`、Git `2.56.1.windows.2`、OpenCode `v2.5.1` で、TAKT `0.80.0` の要件と `opencode` provider の前提を満たした。
- 実 PoC で `plan` → `implement` → `review` → `COMPLETE` の遷移、ステップ別編集権限、構造化判定が Windows 環境で動作した。所要は 3 イテレーション、58.8 秒だった。
- 既定の `.takt/.gitignore` により、実行生成物を追跡対象外にし、設定とワークフローだけを版管理できる。
- TAKT のライセンスは MIT で、ビルド依存にしない運用（`.takt/` の設定ファイルのみ）であればプラグインのビルドと配布へ影響しない。

条件と制限は次のとおりである。

- `conductor/tracks.md`、`plan.md` の完了状態、コミット、checkpoint が統治の正である。TAKT の完了表示だけを根拠にタスクを完了扱いにしない。
- `fix` ステップは doctor で検証したが未実行である。初回の実利用では `Needs fix` からの修正ループを必ず確認する。
- 初期運用では `auto_pr: false` を維持し、TAKT から push と PR 作成を行わない。自動 PR の有効化は別途判断する。
- `poc.yaml` は最小の試行用ワークフローである。実タスクへ使う前にプロジェクト向け（Kotlin / IntelliJ、ktfmt ゲート、テスト実行）へ一般化する。
- カスタムスクリプト、command gate、machine check、MCP の許可ポリシーは既定の拒否を維持する。一つずつ必要性を判断して有効化する。
- TAKT と SDK の導入は利用者環境ごとの作業である。本トラックではグローバルインストールを行わず、導入手順は `takt install opencode` を正とする。
- モデル `opencode-go/muse-ember-1.1-free` は PoC 検証時の選択である。費用、速度、品質の観点で別モデルへ変更する場合は設定変更として記録する。

### ビルド依存を確認した結果

- `build.gradle.kts` と `settings.gradle.kts` は変更していない。TAKT への依存追加はない。

### テストと書式ゲートの結果

- `CI=true ./gradlew ktfmtCheck` は成功した。未整形ファイルはなく、`ktfmtFormat` は不要だった。
- `CI=true ./gradlew test` は成功した（`BUILD SUCCESSFUL in 31s`）。
- `CI=true ./gradlew check` は成功した。
- 本トラックで Kotlin コードは変更していないため、TDD の Red / Green と新規テスト作成は適用しない。
