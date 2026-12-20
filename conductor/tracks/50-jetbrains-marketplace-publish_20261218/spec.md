# 仕様: JetBrains Marketplace へのプラグイン登録・公開

## 概要

ide-control-mcp を JetBrains Marketplace へ公開し、以降のバージョンを継続的にリリースできる体制を整える。対象 Issue は #50「chore: JetBrains マーケットプレイスへプラグインを登録・公開する」。

IntelliJ Platform Plugin Template 由来の設定が残っているため、`plugin.xml` のメタデータ、Gradle の署名・公開設定、バージョン、リリース手順を本トラックで整備する。初回アップロードと Secrets 登録などの手動作業は HQ が実行し、本トラックの plan で追跡する。

## 機能要件

- FR-1: `plugin.xml` の `<description>` を ide-control-mcp の実態に合わせる。MCP サーバーを起動し、`open_project` と `close_project` を公開すること、待ち受け先が `127.0.0.1` 限定であること、設定が Settings | AI | IDE Control MCP にあり、認証がないことを英語で記載する。
- FR-2: `<vendor>` は `naoyukik` を維持し、`url="https://github.com/naoyukik"` を追加する。`email` 属性は設定しない。
- FR-3: `src/main/resources/META-INF/pluginIcon.svg`（ライトテーマ）と `pluginIcon_dark.svg`（ダークテーマ）を追加する。いずれも 40x40 の viewBox を持ち、余白 2px 以上を確保する。外部フォントとラスター画像に依存しない。
- FR-4: `<change-notes>` は `plugin.xml` に静的に書かない。changelog plugin と `patchPluginXml` によって `CHANGELOG.md` から注入する。
- FR-5: `build.gradle.kts` の `intellijPlatform.pluginConfiguration.ideaVersion` に `sinceBuild = "263"` と `untilBuild = provider { null }` を設定する。
- FR-6: `signing` を環境変数から構成する。`certificateChain` は `CERTIFICATE_CHAIN`、`privateKey` は `PRIVATE_KEY`、`password` は `PRIVATE_KEY_PASSWORD` を読む。
- FR-7: `publishing` を構成する。`token` は `PUBLISH_TOKEN`、`host` は `https://plugins.jetbrains.com`、`channels` は `PUBLISH_CHANNEL`（既定 `default`）とする。
- FR-8: `.github/workflows/release.yml` の Publish ステップに `PUBLISH_CHANNEL` を追加する。`prereleased` は `eap`、`released` は `default` を設定する。
- FR-9: `gradle.properties` の `version` を `0.1.0` に変更する。
- FR-10: `CHANGELOG.md` の `[Unreleased]` を 0.1.0 の内容（Marketplace 公開設定、メタデータ整備）に更新する。リリース時のバージョン確定は release ワークフローの `patchChangelog` に任せる。
- FR-11: `conductor/marketplace-release.md` に公開手順書を作成し、`conductor/index.md` からリンクする。手順書は vendor 登録、署名証明書、Marketplace トークン、GitHub Secrets、チャンネル、初回アップロード、`MARKETPLACE_ID`、バッジ更新、次バージョンのリリースを含む。
- FR-12: 公開後に `MARKETPLACE_ID` を取得し、`README.md` と `README.ja.md` のバッジを更新する。HQ 委任タスクとして扱う。
- FR-13: 公開後に `conductor/product.md` の「現在のスコープ外」から Marketplace 公開の記載を外し、公開済みの事実を反映する。`MARKETPLACE_ID` 判明後に行う。
- FR-14: `./gradlew buildPlugin` の生成物に FR-1 から FR-5 の設定と FR-3 のアイコンが含まれることを確認する。

## 非機能要件

- レイヤー規約: 本トラックは Kotlin の本番コードを変更しない。UI / App / Domain / Infra に新しい依存を作らない（`conductor/code_styleguides/architecture_rules.md`）。
- ビルド互換性: Kotlin 2.4.21、IntelliJ IDEA 2026.3、Gradle Wrapper 9.9.2、IntelliJ Platform Gradle Plugin 2.20.1 でビルドできる。
- 書式: ktfmt `kotlinLangStyle`。`CI=true ./gradlew ktfmtCheck` を各 Phase で実行する。
- セキュリティ: 証明書、秘密鍵、トークンをリポジトリや `gradle.properties` に保存しない。環境変数または GitHub Secrets のみを使う。
- 再現性: ローカル検証と CI で同じ環境変数名（`CERTIFICATE_CHAIN`、`PRIVATE_KEY`、`PRIVATE_KEY_PASSWORD`、`PUBLISH_TOKEN`、`PUBLISH_CHANNEL`）を使う。
- 互換性: `release.yml` の既存 Secret 名とステップ構成を壊さない。

## 受け入れ基準

- `CI=true ./gradlew buildPlugin` が成功し、生成された `plugin.xml` が `since-build="263"` を持ち、`until-build` を持たない。
- 生成された `plugin.xml` の description がテンプレート文言を含まず、vendor に `https://github.com/naoyukik` が設定されている。
- プラグイン ZIP に `META-INF/pluginIcon.svg` と `META-INF/pluginIcon_dark.svg` が含まれる。
- `CI=true ./gradlew check verifyPlugin` が成功する。
- `CI=true ./gradlew ktfmtCheck` が成功する。
- 証明書と秘密鍵の環境変数を設定した環境で `./gradlew signPlugin verifyPluginSignature` が成功する（HQ の証明書提供後）。
- `conductor/marketplace-release.md` に、第三者または未来の自分が初回公開と次バージョンのリリースを再現できる手順が記載されている。
- HQ 委任タスク（Secrets 登録、初回アップロード、`MARKETPLACE_ID` 取得、バッジ更新）が plan 上で追跡されている。

## 未解決事項

- `eap` チャンネルを Marketplace 上で作成するタイミングと担当。作成されていない場合、prerelease の公開は失敗する。
- 署名証明書の生成・保管の担当と、ローカル検証用の証明書をいつ提供できるか。
- 初回公開を `publishPlugin` で行うか、Marketplace の Web UI から手動で行うか。手順書では両方を扱うが、推奨は手動アップロードとする。
- Marketplace の審査に要する時間と、公開日をいつにするか。

## スコープ外

- Issue #4 が扱うテンプレート由来の残存項目の整理。
- 新しい MCP ツールの実装。
- README の MCP 接続説明の更新。現在の README は `close_project` のみに言及しているが、これは既存の不整合であり、本 Issue の対象外とする。
- カバレッジ計測と静的解析ツールの導入。
- MCP サーバーの認証機能。
