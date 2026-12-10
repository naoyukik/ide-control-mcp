# Plan: Issue #37

## Phase 1: 既定値の変更

- [ ] Task: `McpServerPort.DEFAULT` を 3000 から 65501 へ変更する (Red / Green)
- [ ] Task: 関連テストの期待値を更新する
- [ ] Task: `CI=true ./gradlew ktfmtCheck` を実行し、未整形なら `CI=true ./gradlew ktfmtFormat` で整形して再チェックする
- [ ] Task: Phase Verification & Checkpoint (Refer to workflow.md)

## Phase 2: 空きポートの自動選択

- [ ] Task: 65501 から順に空きポートを探索するロジックを追加する
- [ ] Task: 「登録時」のタイミングと全候補使用中時の挙動を実装フェーズで確定する
- [ ] Task: `McpServerPortAvailability` を利用したテストを追加する
- [ ] Task: `CI=true ./gradlew ktfmtCheck` を実行し、未整形なら整形して再チェックする
- [ ] Task: Phase Verification & Checkpoint (Refer to workflow.md)

## Phase 3: 永続化と検証

- [ ] Task: 選択したポートを設定へ保存し、再起動後も維持されることを確認する
- [ ] Task: `CI=true ./gradlew test` / `check` / `verifyPlugin` を実行する
- [ ] Task: コミット前に再度 `CI=true ./gradlew ktfmtCheck` が成功することを確認する
- [ ] Task: Phase Verification & Checkpoint (Refer to workflow.md)
