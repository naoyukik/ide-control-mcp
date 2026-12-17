# Evidence Report: 42-settings-file-name_20261216

Issue #42「refactor: 設定ファイル名を ideControlMcpSettings.xml に変更」の実装前調査である。`autonomous-researcher` の Step 1-4 を記録する。

> **レビュー反映 (2026-12-16)**: HQ のレビューにより旧 XML からの移行要件は削除された。利用者は開発者のみのため互換性を扱わない。本レポートの移行関連の記述は調査時点の記録として残す。最終仕様は [spec.md](./spec.md) を正とする。

## 1. Discovery Summary (Step 1)

- **Problem Statement**: App レベルの設定保存先である `mcpServerSettings.xml` は汎用的な名前で、本プラグインの設定であることが分からない。`ideControlMcpSettings.xml` へ改名しつつ、既存ユーザーの保存値（ポート、有効・無効）を失わない必要がある。
- **Scope**:
  - `McpServerSettingsService` の `@Storage` 宣言の変更
  - 既存設定の移行方式の決定
  - ストレージ宣言を固定するテストの追加
  - 参照箇所の棚卸しと、ドキュメントの扱いの判断
- **Non-Goals**:
  - `@State` の `name` の変更
  - `State`（`port` / `enabled`）のスキーマ変更
  - `conductor/archive/` の履歴文書の書き換え
  - README と `conductor/product.md` の更新（設定ファイル名の記載がない）
- **Constraints**:
  - Kotlin 2.4.21 / IntelliJ IDEA 2026.3 / Gradle Wrapper 9.9.2
  - 層構成 `UI -> App -> Domain <- Infra` を維持する。変更は App 層の `services` パッケージに閉じる
  - ktfmt `kotlinLangStyle`
- **Success Criteria**:
  - 新規保存が `ideControlMcpSettings.xml` へ行われる
  - 旧 `mcpServerSettings.xml` の保存値が初回起動時に引き継がれる
  - `CI=true ./gradlew test`、`check`、`verifyPlugin`、`ktfmtCheck` が成功する

## 2. Codebase Findings (Step 2)

- **Similar Implementations**:
  - `src/main/kotlin/com/github/naoyukik/idecontrolmcp/services/McpServerSettingsService.kt:16-19`:
    ```kotlin
    @State(
        name = "com.github.naoyukik.idecontrolmcp.services.McpServerSettingsService",
        storages = [Storage("mcpServerSettings.xml")],
    )
    ```
    設定ファイル名の定義はリポジトリ内でこの 1 箇所だけである。
- **Architecture and Dependency Notes**:
  - `McpServerSettingsService` は `@Service(Service.Level.APP)` の App 層サービスである（`McpServerSettingsService.kt:15`）。`@Storage` は IntelliJ Platform の永続化宣言であり、層の境界を越える新規依存ではない。
  - 利用側はサービス API のみに依存し、ファイル名を参照しない。
    - `src/main/kotlin/com/github/naoyukik/idecontrolmcp/services/McpServerService.kt:33`
    - `src/main/kotlin/com/github/naoyukik/idecontrolmcp/settings/McpServerSettingsConfigurable.kt:21`
    - `src/main/kotlin/com/github/naoyukik/idecontrolmcp/startup/McpServerStartupActivity.kt:14`
  - `src/main/resources/META-INF/plugin.xml` に設定サービスの登録はない（`@Service` アノテーションによる登録）。
- **Reusable Components**:
  - `src/test/kotlin/com/github/naoyukik/idecontrolmcp/services/McpServerSettingsServiceTest.kt:11` は IntelliJ Platform を起動しない純粋な JUnit 4 テストである。アノテーションの契約テストも同じ方式で追加できる。
  - `src/test/kotlin/com/github/naoyukik/idecontrolmcp/services/McpServerServiceTest.kt:30-36` はサービスをテスト用インスタンスへ差し替える。ストレージ名には依存しない。
- **Estimated Impact Area**:
  - 本番コード: 1 ファイル 1 箇所（`McpServerSettingsService.kt:18`）
  - テスト: 1 ファイル（`McpServerSettingsServiceTest.kt`）
  - ドキュメント: 0 件（`conductor/archive/` の履歴を除く）

  設定ファイル名の参照箇所（すべて `conductor/archive/` 配下の履歴文書）:
  - `conductor/archive/mcp-port-settings-ui_20261130/plan.md:75`、`:150`
  - `conductor/archive/mcp-port-settings-ui_20261130/evidence_report.md:202`、`:246`
  - `conductor/archive/mcp-on-off-toggle_20261202/spec.md:12`
  - `conductor/archive/mcp-on-off-toggle_20261202/evidence_report.md:27`、`:70`、`:131`

## 3. Clarifying Questions (Step 3)

- **Open Questions**:
  1. 移行方式: 旧ストレージを `deprecated = true` で残すか（推奨）、単純改名か、独自の移行コードを書くか。
  2. `conductor/archive/` の記録: 履歴として残すか（推奨）、旧名の注記を追記するか。
  3. トラック ID: `42-settings-file-name_20261216`（Issue 番号 + 日付サフィックス、推奨）か、`settings-file-name_20261216`（既存アーカイブの命名のみ）か、`42-settings-file-name`（依頼の例そのまま）か。
- **User Answers / Delegations**:
  1. (未回答) HQ へ確認する。推奨案を暫定採用として spec と plan に反映した。
  2. Issue 本文が「アーカイブの記録は履歴として残す場合はその旨を判断して記録する」と判断を委任している。履歴として残す判断を spec の FR-6 に記録した。
  3. (未回答) 推奨案を採用した。既存アーカイブは `shortname_YYYYMMDD` 形式で、Issue 番号は `metadata.json` に記録する運用だが、依頼が Issue 番号を含む例を示したため両方を満たす ID とした。
- **Unresolved Items**:
  - 移行方式の最終承認（推奨: 旧ストレージを deprecated で残す）
  - トラック ID の最終承認

## 4. 将来の修正で期待される挙動 (Expected Behavior)

- 既存ユーザーがアップグレードすると、旧 `mcpServerSettings.xml` の値が読み込まれる。
- 次回の設定保存で `ideControlMcpSettings.xml` が生成され、以後の読み書きは新ファイルで行われる。
- 新ファイルが存在する場合、旧ファイルの内容は読み込まれない（IntelliJ の仕様）。
- 旧ファイルは IntelliJ Platform によって削除されることが保証されていない。実機確認で残存を観察し記録する。
- 新規ユーザーには新ファイルのみが生成される。
- `@State(name = ...)` は変わらないため、旧ファイルのルートタグはそのまま解釈される。

## 5. Architecture Options (Step 4)

### Option A: Minimal Changes
- **Change Targets**: `McpServerSettingsService.kt:18` の文字列のみを `ideControlMcpSettings.xml` へ変更する。
- **Pros**: 差分が最小で、テストへの影響もない。
- **Cons/Risks**: 既存ユーザーの `port` と `enabled` が既定値へ戻り、Issue のゴール「既存機能が壊れないこと」に反する。旧ファイルが設定ディレクトリに孤立して残る。
- **Validation Plan**: 既存テストのみ（ストレージ名を検証しないため、この退行を検出できない）。

### Option B: Clean Architecture
- **Change Targets**:
  - `McpServerSettingsService` の `@Storage` を複数宣言へ変更する（新ストレージを先頭、旧ストレージを `deprecated = true` で 2 番目）。
  - `McpServerSettingsServiceTest` に `@State` アノテーションの契約テストを追加する（リフレクションで `storages` を検証）。
- **Pros**:
  - 移行は IntelliJ Platform が行うため、本番コードの追加ロジックがない。
  - 契約がテストで固定され、将来 `deprecated` 宣言が誤って削除されると red になる。
  - 1 次情報（`Storage.deprecated()` の javadoc）に基づく。
- **Cons/Risks**:
  - 旧ファイルが残る（プラットフォームは削除を保証しない）。
  - 新ファイルが空でも存在すれば旧値は無視される。
  - ダウングレード時は旧ファイルの古い値が読まれる。
- **Validation Plan**:
  - `CI=true ./gradlew test --tests "com.github.naoyukik.idecontrolmcp.services.McpServerSettingsServiceTest"`
  - `CI=true ./gradlew check`、`verifyPlugin`、`ktfmtCheck`
  - 実機: 旧 XML を配置した状態で起動し、新ファイルへの移行を確認する。

### Option C: Pragmatic Balance
- **Change Targets**: Option B のうち、`@Storage` の複数宣言のみ（テスト追加なし）。
- **Pros**: 移行は確保できる。
- **Cons/Risks**: 契約がテストで固定されず、将来の変更で移行が壊れても気づけない。
- **Validation Plan**: 実機確認のみ。

- **Recommended Option**: Option B
- **Reason**: 本番コードの増加なしで移行を実現でき、小さいテストで契約を固定できる。Option A は既存ユーザーの設定を失い、Option C は回帰検出が弱い。

## 6. 推奨される実装方針 (Implementation Strategy)

- **Architecture Alignment**:
  - 変更は App 層の `services` パッケージに閉じる。テストは本番と同じパッケージ構造の `src/test/kotlin/com/github/naoyukik/idecontrolmcp/services/` へ置く。
  - `Domain` / `UI` / `Infra` への変更はない。
- **Logic Changes**:
  ```kotlin
  @State(
      name = "com.github.naoyukik.idecontrolmcp.services.McpServerSettingsService",
      storages = [
          Storage("ideControlMcpSettings.xml"),
          Storage("mcpServerSettings.xml", deprecated = true),
      ],
  )
  ```
  - `@State(name = ...)`、`State` クラス、`loadState` / `getState` は変更しない。
- **Validation Plan**:
  - red / green: 契約テストを先に追加して失敗を確認する。
  - 全体: `CI=true ./gradlew check verifyPlugin` と `CI=true ./gradlew ktfmtCheck`。
  - 実機: 旧 XML を構成ディレクトリへ配置し、起動・保存・再起動で移行を確認する。

## 7. Evidence and Alignment

- **Source URLs**:
  - https://github.com/naoyukik/ide-control-mcp/issues/42
  - https://plugins.jetbrains.com/docs/intellij/persisting-state-of-components.html
  - https://github.com/JetBrains/intellij-community/blob/master/platform/projectModel-api/src/com/intellij/openapi/components/Storage.java
- **Research Date**: 2026-12-16
- **Key Findings**:
  - `Storage.deprecated()` の javadoc 原文: "If deprecated, data won't be written. And ignored on read - but only if a new storage exists."
  - 公式ドキュメント: App レベルの状態は専用のカスタムファイルへ保存することが強く推奨され、`other.xml` は非推奨である。
  - 公式ドキュメント: 永続化モデルや保存形式が変わった場合の移行手段として `ConverterProvider` が案内されているが、これはプロジェクトレベルの変換であり、App レベルのストレージ名変更には `@Storage` の複数宣言で足りる。
- **Local Constraint Alignment**:
  - `conductor/code_styleguides/architecture_rules.md`: 層をまたぐ依存を追加しない。`services` は App 層として表に定義済み。
  - `conductor/workflow.md`: red / green / refactor の TDD と、Phase ごとの書式検証・チェックポイントを plan に組み込む。
  - `conductor/tech-stack.md`: 依存やバージョンの変更なし。
- **Potential Regressions**:
  - 旧 XML が設定ディレクトリに残る。
  - 新 XML が空でも存在する場合、旧値が読まれない。
  - ダウングレード後に旧値（移行前の値）が読まれる。
- **Residual Risks / Unknowns**:
  - 実際の移行と旧ファイルの扱いはプラットフォーム実装に依存する。実機確認の結果を記録する。
  - `@Storage` の順序（新が先頭）を誤ると書き込み先が旧ファイルのままになる。契約テストで順序も固定する。

## 8. Manual Verification Record

- **Date**: 2026-12-17
- **Executor**: ユーザー（エージェントではない。ユーザーが実機 IDE で実施した）
- **Environment**: プラグインのデバッグ実行（`runIde`）のサンドボックス。設定は `build/idea-sandbox` 配下の `config/options/ideControlMcpSettings.xml` に保存される
- **Result**: OK
- **Confirmed Items**（ユーザーの報告による）:
  - 新ファイル名 `ideControlMcpSettings.xml` で設定が保存される
  - 旧 `mcpServerSettings.xml` が読み込まれない
  - 設定の保存と復元が従来どおり動作する
