# Technology Stack

## 言語と実行環境

| 要素 | バージョン | 根拠 |
| --- | --- | --- |
| Kotlin | 2.4.21 | `settings.gradle.kts` の `org.jetbrains.kotlin.jvm` |
| Java | 21 | GitHub Actions の `actions/setup-java@v6` |
| IntelliJ IDEA | 2026.3 | `build.gradle.kts` の `intellijIdea(...)` |

## ビルド

| 要素 | バージョン | 根拠 |
| --- | --- | --- |
| Gradle Wrapper | 9.9.2 | `gradle/wrapper/gradle-wrapper.properties` |
| IntelliJ Platform Gradle Plugin | 2.20.1 | `settings.gradle.kts` の `org.jetbrains.intellij.platform.settings` |
| Gradle Changelog Plugin | 2.5.0 | `settings.gradle.kts` の `org.jetbrains.changelog` |
| ktfmt-gradle | 0.28.0 | Gradle Plugin Portal。内部で ktfmt 0.65 を使用し、Kotlin 2.4.21 に対応する |
| Foojay Resolver Convention | 1.0.0 | `settings.gradle.kts` の `org.gradle.toolchains.foojay-resolver-convention` |

有効な設定。

- Gradle Configuration Cache（`org.gradle.configuration-cache = true`）
- Gradle Build Cache（`org.gradle.caching = true`）
- Kotlin 標準ライブラリのバンドル無効化（`kotlin.stdlib.default.dependency = false`）

## テスト

- JUnit 4.13.2（`build.gradle.kts` の `testImplementation`）
- JUnit Jupiter 6.1.3 と JUnit Vintage Engine 6.1.3（2026-12-31 追記。IDE 2026.3 の `test-framework-junit5` が要求する JUnit 6 API に合わせ、`tasks.test { useJUnitPlatform() }` で既存 JUnit 4 テストと併走させる。JUnit 5.14.5 では `@TestApplication` が `NoSuchMethodError: ExtensionContext$Store.computeIfAbsent` で失敗した）
- IntelliJ Platform Test Framework（`TestFrameworkType.Platform`）
- 統合テスト向けバンドルプラグイン: `com.intellij.modules.ultimate`

## MCP サーバー依存

MCP サーバー起動機能のために追加する依存。実装より先に本節を記録する (2026-11-28 追加)。

公式 `mcp-server` プラグインへのバンドル依存を 2026-12-31 に追加する（実装より先に記録）。対象 IDE 2026.3 同梱を `CI=true ./gradlew printBundledPlugins -q` で確認済み。本 track では `McpToolset` 拡張ポイント経由の 4 ツール公開のみを行い、自前サーバーは存置する。下記 SDK / Ktor / kotlinx 系依存、kotlin-logging、slf4j-api、および coroutines 除外設定は、本 track の実機検証完了後に Issue #57 で削除する見込みである。

| 要素 | バージョン | 根拠 |
| --- | --- | --- |
| 公式 MCP サーバー (`com.intellij.mcpServer`) | IDE 2026.3 バンドル版 | `McpToolset` 拡張ポイント経由で 4 ツールを公開する。2026-12-30 に `printBundledPlugins` で同梱を確認 |
| MCP Kotlin SDK (`io.modelcontextprotocol:kotlin-sdk-server`) | 0.16.0 | 公式 SDK の安定版。Kotlin 2.4.21 と同一のコンパイラを使用する。根拠: https://repo1.maven.org/maven2/io/modelcontextprotocol/kotlin-sdk-server/maven-metadata.xml |
| Ktor Server (`io.ktor:ktor-server-core` / `ktor-server-cio` / `ktor-server-sse`) | 3.6.1 | SDK がサーバーエンジンを推移依存に含めないため明示的に宣言する。CIO は埋め込みサーバー、SSE は Streamable HTTP の構成で使用する。根拠: https://github.com/modelcontextprotocol/kotlin-sdk |
| kotlinx-serialization-json (`org.jetbrains.kotlinx`) | 1.12.0 | MCP メッセージの JSON シリアライズに使用する。根拠: https://raw.githubusercontent.com/modelcontextprotocol/kotlin-sdk/main/gradle/libs.versions.toml |
| kotlinx-io-core (`org.jetbrains.kotlinx`) | 0.9.2 | SDK の I/O 基盤。根拠: 同上 |
| kotlin-logging (`io.github.oshai`) | 8.0.7 | SDK のロギング。根拠: 同上 |
| slf4j-api (`org.slf4j`) | 2.0.20 | kotlin-logging のバックエンド。根拠: https://repo1.maven.org/maven2/org/slf4j/slf4j-api/maven-metadata.xml |
| kotlinx-coroutines-core-jvm | IDE バンドル版 (1.11.0-intellij-1) | SDK の `Server.close()` が suspend 関数のため停止処理から呼び出す。プラグインは対象 IDE がバンドルする coroutines を使用し、独自バージョンを宣言しない。IDE 2026.3 は 1.11.0-intellij-1 をバンドルする。独自にフォーク版を追加すると IDE 側 `IntellijCoroutines` とコア側 `BuildersKt` のバージョンが混在し、EDT が `runBlockingWithParallelismCompensation` の完了待ちでデッドロックしたため削除した。根拠: https://plugins.jetbrains.com/docs/intellij/using-kotlin.html#coroutinesLibraries , https://github.com/JetBrains/intellij-platform-gradle-plugin/issues/1807 (2026-11-29 追記) |

SDK 0.16.0 の公開 POM は Ktor 3.5.2 と kotlin-logging 8.0.4 を要求するが、上記は調査時点の SDK ビルド構成に合わせた上位互換バージョンを明示的に宣言する。解決されるバージョンはビルド時に確認する。

## CI/CD

- GitHub Actions（`.github/workflows/build.yml`）
  - `buildPlugin`: プラグイン ZIP の作成
  - `check`: テストの実行
  - `verifyPlugin`: プラグイン構造と Plugin Verifier による検証
  - `releaseDraft`: 手動確認用のドラフトリリース作成
- `main` への push と pull request をトリガーとする。

## 品質ツール方針

- `check` と `verifyPlugin` を CI のゲートとして扱う。
- ktfmt-gradle の `kotlinLangStyle()` を採用し、4 スペースインデントの Kotlin 公式コーディング規約に統一する。
- `ktfmtCheck` を `check` 経由で実行し、ローカルと CI で同じ書式検証を行う。
- カバレッジ計測ツールと ktfmt 以外の静的解析ツールは未導入である。導入時は本ファイルに追記する。

## 変更手順

技術スタックを変更する場合は、実装より先に本ファイルを更新し、変更理由を記載する。
