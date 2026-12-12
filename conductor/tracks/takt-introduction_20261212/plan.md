# Plan: Issue #46

## Phase 1: 調査 [checkpoint: 9dbe2fb]

- [x] Task: TAKT の README と `docs/workflows.md`、`docs/cli-reference.md`、`docs/configuration.md` を読む [9dbe2fb]
- [x] Task: Node.js と Git のバージョン要件を確認する [9dbe2fb]
- [x] Task: Phase Verification & Checkpoint (Refer to workflow.md) [9dbe2fb]

## Phase 2: 判断と PoC [checkpoint: 4b6c519]

- [x] Task: conductor トラック運用との置き換え／併用を判断する [4b6c519]
- [x] Task: 設定方針を定義する（`.takt/workflows/`、provider `opencode`） [4b6c519]
- [x] Task: 小規模 PoC を分離 worktree 上で実行する [4b6c519]
- [x] Task: Phase Verification & Checkpoint (Refer to workflow.md) [4b6c519]

## Phase 3: 結論 [checkpoint: 80bbc63]

- [x] Task: 導入／見送りの判断と根拠を記録する [80bbc63]
- [x] Task: `CI=true ./gradlew ktfmtCheck` を実行し、未整形なら整形して再チェックする [80bbc63]
- [x] Task: Phase Verification & Checkpoint (Refer to workflow.md) [80bbc63]

## Phase 4: conductor-development ワークフローの作成 [checkpoint: d6c3d80]

- [x] Task: TAKT の条件式で回数を数える方法と persona／モデル対応の可否を確認する [d6c3d80]
- [x] Task: `.takt/workflows/conductor-development.yaml` を作成し、`poc.yaml` を置き換えて削除する [d6c3d80]
- [x] Task: persona とモデルの対応を設定し、`.takt/config.yaml` の既定ポリシーを維持する [d6c3d80]
- [x] Task: `takt workflow doctor conductor-development` を隔離環境で実行して成功を確認する [d6c3d80]
- [x] Task: Phase Verification & Checkpoint (Refer to workflow.md) [d6c3d80]

## Phase 5: conductor-development へのスキル使用指示の追加 [checkpoint: 0d0e184]

- [x] Task: plan、implement、review、fix の instruction へスキル使用指示を追加する [0d0e184]
- [x] Task: スキル読み込みに必要な設定を確認し、制約と判断を evidence_report.md へ記録する [0d0e184]
- [x] Task: `takt workflow doctor conductor-development` と inspect を隔離環境で実行する [0d0e184]
- [x] Task: Phase Verification & Checkpoint (Refer to workflow.md) [0d0e184]
