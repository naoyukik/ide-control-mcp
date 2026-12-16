# 仕様: 設定ファイル名を ideControlMcpSettings.xml へ変更

## 概要

`McpServerSettingsService` が App レベルの設定を永続化する XML ファイル名を `mcpServerSettings.xml` から `ideControlMcpSettings.xml` へ変更する。プラグイン固有の名前へ変更することで、IDE の構成ディレクトリ内で設定の所属が明確になる。利用者はまだ開発者のみのため、旧ファイルからの設定の移行と互換性は扱わない。

対象 Issue: #42「refactor: 設定ファイル名を ideControlMcpSettings.xml に変更」

## 機能要件

- FR-1: 設定の書き込み先を `ideControlMcpSettings.xml` にする。`@Storage` にこの名前だけを宣言する。
- FR-2: `@State(name = ...)` は変更しない。これは設定ファイル名ではなくコンポーネントの識別子であり、本 Issue の対象外である。
- FR-3: `State`（`port`、`enabled`）のスキーマと既定値を変更しない。
- FR-4: ストレージ宣言の契約をテストで固定する。`@State` アノテーションをリフレクションで読み、ストレージが `ideControlMcpSettings.xml` のみであることを検証する。
- FR-5: `conductor/archive/` 配下の過去トラック文書は履歴として変更しない。設定ファイル名への言及は当時の記録として扱う。

## 非機能要件

- レイヤー規約: 変更は App 層の `services` パッケージに閉じる。`Domain`、`UI`、`Infra` へ新しい依存を作らない（`conductor/code_styleguides/architecture_rules.md`）。
- ビルド互換性: Kotlin 2.4.21、IntelliJ IDEA 2026.3、Gradle Wrapper 9.9.2 でビルドできる。
- 書式: ktfmt `kotlinLangStyle`（`CI=true ./gradlew ktfmtCheck`）に従う。
- 回帰防止: 既存の `McpServerSettingsServiceTest` が引き続き成功する。

## 受け入れ基準

- 新規保存が `ideControlMcpSettings.xml` へ行われる。
- 旧 `mcpServerSettings.xml` が存在しても読み込まれない。
- `CI=true ./gradlew test`、`CI=true ./gradlew check`、`CI=true ./gradlew verifyPlugin`、`CI=true ./gradlew ktfmtCheck` が成功する。

## 未解決事項

- トラック ID `42-settings-file-name_20261216` の最終承認。既存アーカイブは `shortname_YYYYMMDD` 形式であり、依頼の例 `42-settings-file-name` と組み合わせた。

## スコープ外

- 旧 XML からの設定の移行と互換性の維持。利用者は開発者のみであり、旧 `mcpServerSettings.xml` の値は引き継がない。旧ファイルは削除も変更もしない。
- `@State` の `name` や `State` スキーマの変更。
- README、`conductor/product.md`、`plugin.xml` の変更。設定ファイル名の記載がない。
- 設定のエクスポート・インポート機能の追加。
