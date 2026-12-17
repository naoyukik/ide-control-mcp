# 実装計画: 設定ファイル名を ideControlMcpSettings.xml へ変更

Issue #42 および [spec.md](./spec.md) に基づく実装計画である。各タスクは `conductor/workflow.md` の Standard Task Workflow（red / green / refactor の TDD）に従う。

レビュー反映（2026-12-16）: 旧 XML からの移行は不要と判断され、spec から削除した。利用者は開発者のみのため、互換性は扱わない。

未確定事項: トラック ID は HQ の承認待ちである。承認前に実装を開始しない。

コミット、`git notes` の付与、`plan.md` へのコミットハッシュの記録は本セッションでは行わない。ワークフロー完了後の手順は HQ に委譲する。

## アーキテクチャ設計

変更は App 層の `services` パッケージに閉じる。`Domain`、`UI`、`Infra` への変更はない。

- `McpServerSettingsService`（変更、1 箇所）:
  - `@Storage` の値を `Storage("ideControlMcpSettings.xml")` へ変更する。旧ファイル名の宣言は追加しない。
  - `@State(name = ...)` と `State` クラスは変更しない。
- テスト（変更 1 件）:
  - `McpServerSettingsServiceTest` にアノテーション契約のテストを追加する。IntelliJ Platform を起動しない既存方式を維持する。
- ドキュメント: 変更なし。`conductor/archive/` の記録は履歴として保持する（spec の FR-5）。

## Phase 1: ストレージ契約のテストと @Storage の変更 [checkpoint: fe793b2]

担当レイヤーは App（`services`）。FR-1 から FR-4 を実装する。

- [x] Task: ストレージ契約のテストを red で追加する `fe793b2`
  - [x] `McpServerSettingsServiceTest` に、`@State` の `storages` が `ideControlMcpSettings.xml` のみであることを検証するテストを追加する
  - [x] `CI=true ./gradlew test --tests "com.github.naoyukik.idecontrolmcp.services.McpServerSettingsServiceTest"` を実行し、テストが失敗することを確認する
- [x] Task: `@Storage` を変更する（green） `fe793b2`
  - [x] `McpServerSettingsService` の `storages` を `[Storage("ideControlMcpSettings.xml")]` に変更する
  - [x] `CI=true ./gradlew test --tests "com.github.naoyukik.idecontrolmcp.services.McpServerSettingsServiceTest"` を実行し、テストが通ることを確認する
- [x] Task: リファクタリングと契約確認を行う `fe793b2`
  - [x] 本番コードに旧ファイル名への参照が残っていないことを grep で確認する
  - [x] `CI=true ./gradlew check` を実行して全体の回帰を確認する
- [x] Task: コミット前の書式検証を行う `fe793b2`
  - [x] `CI=true ./gradlew ktfmtCheck` を実行する
  - [x] 未整形が検出された場合は `CI=true ./gradlew ktfmtFormat` を実行し、あらためて `CI=true ./gradlew ktfmtCheck` が通ることを確認する
- [x] Task: Phase Verification & Checkpoint（workflow.md に従う） `fe793b2`
  - [x] 変更ファイルへ対応するテストが存在することを確認する
  - [x] `CI=true ./gradlew check` と `CI=true ./gradlew verifyPlugin` を実行して自動テストの通過を確認する
  - [x] 手動検証の計画を提示する。実機 IDE での新ファイル名の確認は HQ へ委譲する

## Phase: Review Fixes

- [x] Task: Apply review suggestions `a38cb19`
