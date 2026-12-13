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
- [x] Task (追記): muse モデルへ variant max を設定する [f6ab82f] — Phase 4 完了後の設定変更。グローバルなフォールバックと coder persona の両方へ `provider_options.opencode.variant: max` を追加した (PR レビュー指摘8への対応として記録を追記)

## Phase 5: conductor-development へのスキル使用指示の追加 [checkpoint: 0d0e184]

- [x] Task: plan、implement、review、fix の instruction へスキル使用指示を追加する [0d0e184]
- [x] Task: スキル読み込みに必要な設定を確認し、制約と判断を evidence_report.md へ記録する [0d0e184]
- [x] Task: `takt workflow doctor conductor-development` と inspect を隔離環境で実行する [0d0e184]
- [x] Task: Phase Verification & Checkpoint (Refer to workflow.md) [0d0e184]

## Phase 6: PR #47 レビュー対応とワークフロー指示の追加 [checkpoint: de667c1]

- [x] Task: review への PR コメント投稿と fix への PR コメント取得・返信の指示を追加する [de667c1]
- [x] Task: 指摘1: human-checkpoint を専用 condition ラベルによる入力ルールへ修正する [de667c1]
- [x] Task: 指摘2: 後回し指摘の verdict 除外と重複 Issue 防止を追加する [de667c1]
- [x] Task: 指摘3: plan 差し戻しの上限を決め max_steps を再計算する [de667c1]
- [x] Task: 指摘4: severity と frequency の語彙を labeling-review-comments スキル参照へ変更し、スキーマを整合させる [de667c1]
- [x] Task: 指摘5: review と fix の共通指示を部品へまとめる [de667c1]
- [x] Task: 指摘6: スキル追従の例外を指示へ明記し、TAKT 完了後の conductor 手順を記録する [de667c1]
- [x] Task: 指摘7: question のみの残存指摘を完了後に人間が確認する手順を追加する [de667c1]
- [x] Task: 指摘8: variant 変更コミット f6ab82f の記録を plan.md と evidence_report.md へ追記する [de667c1]
- [x] Task: 指摘9: evidence_report.md の誤記と完了形でない文言を修正する [de667c1]
- [x] Task: doctor と inspect を隔離環境で実行する [de667c1]
- [x] Task: Phase Verification & Checkpoint (Refer to workflow.md) [de667c1]
