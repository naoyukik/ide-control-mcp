# 実装計画: JetBrains Marketplace へのプラグイン公開

Issue #50 および [spec.md](./spec.md) に基づく。各タスクは `conductor/workflow.md` の Standard Task Workflow に従う。

本トラックは設定・リソース・文書の変更が中心であり、新しい単体テストは追加しない。red / green の判定には Gradle の検証タスクと生成物の確認を使う。

コミット、`git notes` の付与、`plan.md` へのコミットハッシュの記録は本セッションでは行わない。ワークフロー完了後の手順は HQ に委譲する。

## アーキテクチャ設計

Kotlin の本番コードは変更しない。UI / App / Domain / Infra の層に変更はない。

- `src/main/resources/META-INF/plugin.xml`（変更）: description、vendor url。アイコンはファイル名で自動検出されるため plugin.xml には書かない。change-notes は changelog plugin に任せる。
- `src/main/resources/META-INF/pluginIcon.svg` / `pluginIcon_dark.svg`（新規）: 40x40、余白 2px 以上。
- `build.gradle.kts`（変更）: `intellijPlatform { pluginConfiguration { ideaVersion { ... } } signing { ... } publishing { ... } }` を追加する。
- `.github/workflows/release.yml`（変更）: Publish ステップに `PUBLISH_CHANNEL` を追加する。
- `gradle.properties`（変更）: version 0.1.0。
- `CHANGELOG.md`（変更）: Unreleased を更新する。
- `conductor/marketplace-release.md`（新規）/ `conductor/index.md`（変更）: 手順書とリンク。
- `README.md` / `README.ja.md` / `conductor/product.md`（HQ 委任、MARKETPLACE_ID 判明後）: バッジと公開状況を更新する。

## Phase 1: plugin.xml のメタデータとプラグインアイコン

- [x] Task: 現状を red として確認する
  - [x] `CI=true ./gradlew buildPlugin` を実行する
  - [x] 生成 ZIP 内の `META-INF/plugin.xml` にテンプレートの description と vendor url がないことを確認する（`unzip -p build/distributions/*.zip META-INF/plugin.xml`。unzip が使えない場合は jar で展開する）
  - [x] 生成 ZIP に `META-INF/pluginIcon.svg` が含まれないことを確認する（`unzip -l build/distributions/*.zip`）
- [x] Task: plugin.xml のメタデータを更新する
  - [x] description を ide-control-mcp の実態に合わせる（FR-1）
  - [x] vendor に url を追加し、email は設定しない（FR-2）
- [x] Task: プラグインアイコンを作成する
  - [x] `META-INF/pluginIcon.svg` を作成する（40x40、余白 2px 以上）
  - [x] `META-INF/pluginIcon_dark.svg` を作成する（40x40、余白 2px 以上）
- [x] Task: green を確認する
  - [x] `CI=true ./gradlew buildPlugin` を実行する
  - [x] 生成 ZIP の plugin.xml に description と vendor url が反映され、アイコン 2 点が含まれることを確認する
  - [x] `CI=true ./gradlew verifyPlugin` を実行する
- [x] Task: コミット前の書式検証を行う
  - [x] `CI=true ./gradlew ktfmtCheck` を実行する
  - [x] 未整形が検出された場合は `CI=true ./gradlew ktfmtFormat` を実行し、`ktfmtCheck` が通ることを確認する
- [x] Task: Phase Verification & Checkpoint（workflow.md に従う）
  - [x] `CI=true ./gradlew check` と `CI=true ./gradlew verifyPlugin` を実行する
  - [x] 手動検証の計画を提示し、HQ の確認を得る

## Phase 2: Gradle の pluginConfiguration / signing / publishing

- [x] Task: ideaVersion を red として確認する
  - [x] `CI=true ./gradlew buildPlugin` を実行する
  - [x] 生成 XML の `until-build` を確認する（実測: IntelliJ Platform Gradle Plugin 2.20.1 は既定で `until-build` を出力しない。plan 作成時の想定 `263.*` とは異なるため、明示設定を追加して挙動を固定する）
- [x] Task: pluginConfiguration を追加する（green）
  - [x] `ideaVersion { sinceBuild = "263"; untilBuild = provider { null } }` を追加する（FR-5）
  - [x] `CI=true ./gradlew buildPlugin` で since-build=263、until-build なしを確認する
- [x] Task: signing を追加する
  - [x] `certificateChain`、`privateKey`、`password` を環境変数から設定する（FR-6）
- [x] Task: publishing を追加する
  - [x] `token`、`host`、`channels` を設定する（FR-7）
  - [x] `./gradlew tasks --all` で signPlugin、verifyPluginSignature、publishPlugin が表示されることを確認する
- [x] Task: release.yml のチャンネルを設定する
  - [x] Publish ステップに `PUBLISH_CHANNEL` を追加する（prereleased: eap、released: default）（FR-8）
- [ ] Task: ローカル署名を検証する（HQ の証明書提供後）
  - [ ] 証明書と秘密鍵の環境変数を設定して `./gradlew signPlugin verifyPluginSignature` を実行する（実測: この環境では `CERTIFICATE_CHAIN` / `PRIVATE_KEY` が未設定。HQ の証明書提供待ち）
- [x] Task: コミット前の書式検証を行う
  - [x] `CI=true ./gradlew ktfmtCheck` を実行する
  - [x] 未整形が検出された場合は `CI=true ./gradlew ktfmtFormat` を実行し、`ktfmtCheck` が通ることを確認する（未整形なしのため format 不要）
- [x] Task: Phase Verification & Checkpoint（workflow.md に従う）
  - [x] `CI=true ./gradlew check` と `CI=true ./gradlew verifyPlugin` を実行する
  - [x] 手動検証の計画を提示し、HQ の確認を得る

## Phase 3: バージョンと CHANGELOG

- [x] Task: バージョンを更新する
  - [x] `gradle.properties` の version を 0.1.0 にする（FR-9）
  - [x] `CI=true ./gradlew buildPlugin` で生成 ZIP の名前が 0.1.0 を含むことを確認する（`Ide Control MCP-0.1.0.zip`）
- [x] Task: CHANGELOG を更新する
  - [x] `[Unreleased]` に Marketplace 公開設定とメタデータ整備の内容を追記する（FR-10）
  - [x] changelog plugin が解釈できる形式であることを `CI=true ./gradlew getChangelog --unreleased` で確認する
- [x] Task: コミット前の書式検証を行う
  - [x] `CI=true ./gradlew ktfmtCheck` を実行する
- [x] Task: Phase Verification & Checkpoint（workflow.md に従う）
  - [x] `CI=true ./gradlew check` と `CI=true ./gradlew verifyPlugin` を実行する（verifyPlugin: 0.1.0 は IU-263.9005.84 に対し Compatible）
  - [x] 手動検証の計画を提示し、HQ の確認を得る

## Phase 4: リリース手順書

- [x] Task: `conductor/marketplace-release.md` を作成する（FR-11）
  - [x] vendor 登録とプロフィール整備の手順を書く
  - [x] 署名証明書の生成・保管と環境変数の設定手順を書く
  - [x] Marketplace トークン発行と GitHub Secrets 登録の手順を書く
  - [x] default / eap チャンネルの作成手順を書く
  - [x] 初回アップロード（Web UI と publishPlugin）の手順を書く
  - [x] MARKETPLACE_ID の取得と README バッジ更新の手順を書く
  - [x] 次バージョンのリリース手順（version、CHANGELOG、releaseDraft、publish）を書く
  - [x] トラブルシューティング（署名失敗、トークン失効、チャンネル未作成）を書く
- [x] Task: `conductor/index.md` に手順書へのリンクを追加する
- [x] Task: 手順書を HQ がレビューできる状態にする
  - [x] HQ のレビューを受ける
- [x] Task: Phase Verification & Checkpoint（workflow.md に従う）
  - [x] `CI=true ./gradlew check` を実行する
  - [x] 手順書の再現性を確認し、HQ の確認を得る

## Phase 5: HQ 委任タスク（手動公開）

以下は HQ の認証情報が必要であり、エージェントでは実行できない。plan 上で追跡する。

- [ ] Task: JetBrains Account で vendor（naoyukik）を登録し、プロフィールを整備する
- [ ] Task: 署名証明書を生成し、安全に保管する
- [ ] Task: Marketplace トークンを発行し、GitHub Secrets に `PUBLISH_TOKEN`、`CERTIFICATE_CHAIN`、`PRIVATE_KEY`、`PRIVATE_KEY_PASSWORD` を登録する
- [ ] Task: Marketplace のプラグイン設定で default / eap チャンネルを確認・作成する
- [ ] Task: 掲載情報（説明、アイコン、スクリーンショット、対応 IDE バージョン、ライセンス、問い合わせ先）を整備する
- [ ] Task: 初回アップロードを実行する（Web UI または `publishPlugin`）
- [ ] Task: 公開後に MARKETPLACE_ID を取得し、`README.md` と `README.ja.md` のバッジを更新する（FR-12）
- [ ] Task: `conductor/product.md` の Marketplace 公開の記載を更新する（FR-13）
- [ ] Task: 次バージョンを release ワークフローで公開できることを確認する
- [ ] Task: Phase Verification & Checkpoint（workflow.md に従う）
  - [ ] Marketplace の公開ページとバッジの表示を確認する
  - [ ] HQ の確認を得る
