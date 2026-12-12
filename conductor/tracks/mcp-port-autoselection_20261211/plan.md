# Plan: Issue #37

## Phase 1: 既定値の変更 [checkpoint: 9416268]

- [x] Task: `McpServerPort.DEFAULT` を 3000 から 65501 へ変更する (Red / Green) (ef649b1)
- [x] Task: 関連テストの期待値を 65501 へ更新する (9416268)
- [x] Task: `CI=true ./gradlew ktfmtCheck` を実行し、未整形なら `CI=true ./gradlew ktfmtFormat` で整形して再チェックする (9416268)
- [x] Task: Phase Verification & Checkpoint (Refer to workflow.md) (9416268)

## Phase 2: 起動時のポート選択ロジック [checkpoint: 8e4bac9]

- [x] Task: 保存値と空き判定から選択結果を導く Domain ロジックを TDD で追加する (a21d258)
- [x] Task: HQ 決定（保存値優先・使用中はエラー・全候補使用中はエラー）を Domain テストで固定する (c6db361)
- [x] Task: `McpServerService` の起動時に選択ロジックを組み込み、失敗時はエラーを出力して起動しない (8e4bac9)
- [x] Task: `CI=true ./gradlew ktfmtCheck` を実行し、未整形なら整形して再チェックする (8e4bac9)
- [x] Task: Phase Verification & Checkpoint (Refer to workflow.md) (8e4bac9)

## Phase 3: 永続化と検証 [checkpoint: 09efacc]

- [x] Task: 設定サービスの保存値有無を追跡し、選択ポートを永続化する (41f8233)
- [x] Task: 再起動後も保存値が優先されることをテストで確認する (09efacc)
- [x] Task: `CI=true ./gradlew test` / `check` / `verifyPlugin` を実行する (09efacc)
- [x] Task: コミット前に再度 `CI=true ./gradlew ktfmtCheck` が成功することを確認する (09efacc)
- [x] Task: Phase Verification & Checkpoint (Refer to workflow.md) (09efacc)

## Phase: Review Fixes (conductor-review)

- [x] Task: ポート選択を起動コルーチンの停止完了後へ移し、停止未完了時の再起動で自己ポートを誤判定しないことをテストで固定する (0023696)
- [x] Task: 全候補使用中テストの「保存しない」アサーションを強める (0023696)
- [x] Task: `CI=true ./gradlew test` / `check` / `verifyPlugin` を実行する (0023696)
