# Evidence Report: JetBrains Marketplace へのプラグイン公開

対象 Issue: #50「chore: JetBrains マーケットプレイスへプラグインを登録・公開する」
調査日: 2026-12-18

## 1. Discovery Summary (Step 1)

- **Problem Statement**: IntelliJ Platform Plugin Template 由来の Marketplace 公開設定が未整備である。`plugin.xml` のメタデータはテンプレートのままで、署名・公開設定もない。初回公開と継続リリースの手順を確立する必要がある。
- **Scope**: `plugin.xml` メタデータ、プラグインアイコン、`build.gradle.kts` の `pluginConfiguration` / `signing` / `publishing`、バージョン 0.1.0、CHANGELOG、リリース手順書、Marketplace 公開の手動タスクの追跡。
- **Non-Goals**: Issue #4 のテンプレート残存整理、新しい MCP ツールの追加、カバレッジ・静的解析の導入、MCP 接続設定の変更。
- **Constraints**: ビルド・検証済みの IDE は 2026.3 のみ。署名証明書、Marketplace トークン、GitHub Secrets は HQ が管理する。`release.yml` は `publishPlugin` と 4 つの Secret を前提に配線済み。
- **Success Criteria**: プラグイン XML に実態に合うメタデータと `since-build=263`（上限なし）が反映され、署名・公開タスクが設定され、手順書に従って初回公開と次バージョンのリリースができる。

## 2. Codebase Findings (Step 2)

- **Similar Implementations**:
  - `.github/workflows/release.yml:59-66`: `publishPlugin` が `PUBLISH_TOKEN`、`CERTIFICATE_CHAIN`、`PRIVATE_KEY`、`PRIVATE_KEY_PASSWORD` を供給する。
  - `.github/workflows/build.yml:152-201`: `releaseDraft` が changelog からドラフトリリースを作成する。
  - `conductor/workflow.md:415-433`: Deployment Workflow の既存記述。
  - `conductor/archive/42-settings-file-name_20261216/`: track 文書の構成例（`index` / `metadata` / `spec` / `plan` / `evidence_report`）。
- **Architecture and Dependency Notes**: 本トラックは Kotlin の本番コードを変更しない。UI / App / Domain / Infra の依存関係に影響しない。変更はビルド設定、リソース、文書に閉じる。
- **Reusable Components**: changelog plugin（change-notes の注入）、既存の `verifyPlugin`、`release.yml` の公開配線。
- **Estimated Impact Area**: `src/main/resources/META-INF/plugin.xml`、`build.gradle.kts`、`gradle.properties`、`CHANGELOG.md`、`README.md`、`README.ja.md`、`src/main/resources/META-INF/pluginIcon*.svg`、`conductor/` 配下の文書。

## 3. Clarifying Questions (Step 3)

- **Open Questions**:
  1. `since-build` / `until-build` の値
  2. vendor の URL とメールアドレス
  3. プラグインアイコンの扱い
  4. 初回公開バージョン
  5. トラックのスコープ（手動公開タスクを含めるか）
  6. リリース手順書の置き場所
- **User Answers / Delegations**:
  1. `since-build=263`、`until-build` は `provider { null }` で上限なし
  2. `url` のみ `https://github.com/naoyukik` を設定し、`email` 属性は省略する
  3. 40x40、余白 2px 以上の `pluginIcon.svg` と `pluginIcon_dark.svg` を新規作成する
  4. 0.1.0
  5. リポジトリ変更と手順書を作成し、Secrets 登録・初回アップロード・`MARKETPLACE_ID` バッジ更新は HQ 委任タスクとして plan に含める
  6. `conductor/` 配下
- **Unresolved Items**:
  1. prerelease を `eap` チャンネルへ分離するか。本設計では `PUBLISH_CHANNEL` 環境変数で切替可能とし、`release.yml` でイベントに応じて設定する案を採用する。
  2. `eap` チャンネルの Marketplace 上の作成は HQ が行う必要がある。
  3. 署名証明書を HQ がいつ用意できるか。`signPlugin` / `verifyPluginSignature` のローカル検証は証明書に依存する。

## 4. 将来の修正で期待される挙動 (Expected Behavior)

- `./gradlew buildPlugin` の生成物で、`idea-version` が `since-build="263"` を持ち、`until-build` を持たない。
- `plugin.xml` の description が ide-control-mcp の実態（MCP サーバーと `open_project` / `close_project`）を説明し、vendor に GitHub URL がある。
- ライト・ダーク両テーマのアイコンがプラグイン ZIP に含まれる。
- 証明書とトークンが環境変数で与えられたとき、`signPlugin`、`verifyPluginSignature`、`publishPlugin` が実行できる。
- 初回公開後、README のバッジが実際の `MARKETPLACE_ID` を指し、`product.md` のスコープ外記載が更新される。

## 5. Architecture Options (Step 4)

### Option A: Minimal Changes
- **Change Targets**: `plugin.xml` の description / vendor / アイコン、`build.gradle.kts` の `ideaVersion` と `signing` / `publishing`、`gradle.properties` の version。
- **Pros**: 差分が最小で、既存構成をそのまま使える。
- **Cons/Risks**: 手動公開タスクが Issue にしか残らず追跡できない。手順書がないため再現できない。メタデータの重複管理に弱い。
- **Validation Plan**: `buildPlugin` と `verifyPlugin` のみ。

### Option B: Clean Architecture
- **Change Targets**: リポジトリ変更のトラックと公開作業のトラックを分割し、`pluginConfiguration` にメタデータを集約する。`plugin.xml` のメタデータを検証するテストを追加する。
- **Pros**: 自動化可能な作業と手動作業の関心が分離される。メタデータの単一情報源ができる。
- **Cons/Risks**: 1 つの Issue に対してトラックが 2 つになり管理コストが高い。公開トラックは HQ の認証情報待ちで停滞する。テスト追加のためだけに層規約にないパッケージが必要になる。
- **Validation Plan**: 各トラックで `buildPlugin` / `verifyPlugin` / `signPlugin`。

### Option C: Pragmatic Balance
- **Change Targets**: 1 トラックで `plugin.xml`（静的メタデータ）、`pluginConfiguration`（`ideaVersion` のみ）、`signing` / `publishing`、version 0.1.0、CHANGELOG、手順書、HQ 委任タスクを扱う。
- **Pros**: テンプレート本来の役割分担（静的は `plugin.xml`、動的は Gradle）に従う。手動作業も plan で追跡できる。差分は中規模で、検証は既存 Gradle タスクに集約できる。
- **Cons/Risks**: plan が長くなる。公開完了が HQ の作業に依存する。チャンネル分離は `eap` チャンネルの作成に依存する。
- **Validation Plan**: `buildPlugin`（ZIP 内 `plugin.xml` とアイコンを確認）、`check`、`verifyPlugin`、`ktfmtCheck`、証明書がある環境での `signPlugin` / `verifyPluginSignature`。

- **Recommended Option**: Option C
- **Reason**: HQ の回答（1 トラック + 手順書 + 委任タスク）に一致し、設定の重複を避けつつ手動作業を追跡できる。

## 6. 推奨される実装方針 (Implementation Strategy)

- **Architecture Alignment**: コード層は変更しない。`plugin.xml` は静的メタデータ、`build.gradle.kts` の `pluginConfiguration` は `ideaVersion` のみを担当する。秘密情報は環境変数のみで扱う。
- **Logic Changes**: `plugin.xml` の description / vendor url / アイコン、`build.gradle.kts` の `signing` / `publishing`、`release.yml` のチャンネルマッピング、`gradle.properties` の 0.1.0、CHANGELOG の Unreleased 更新。
- **Validation Plan**: 各 Phase で `buildPlugin`、`check`、`verifyPlugin`、`ktfmtCheck` を実行する。署名検証は証明書が提供された時点で行う。

## 7. Evidence and Alignment

- **Source URLs**:
  - https://plugins.jetbrains.com/docs/intellij/publishing-plugin.html
  - https://plugins.jetbrains.com/docs/intellij/plugin-signing.html
  - https://plugins.jetbrains.com/docs/intellij/plugin-configuration-file.html
  - https://plugins.jetbrains.com/docs/intellij/plugin-icon-file.html
  - https://plugins.jetbrains.com/docs/marketplace/plugin-upload.html
  - Context7: `/jetbrains/intellij-platform-gradle-plugin`, `/jetbrains/intellij-sdk-docs`
- **Research Date**: 2026-12-18
- **Key Findings**:
  - `pluginConfiguration.ideaVersion` が since/until build の公式な設定場所である。`untilBuild` は `provider { null }` で外せる。
  - `signing` と `publishing` は環境変数を既定で読む。`release.yml` の Secret 名と一致する。
  - Marketplace 要件のアイコンは META-INF 配下の SVG、40x40、2px 以上の余白である。
  - change-notes は changelog plugin + `patchPluginXml` に任せられる。
- **Local Constraint Alignment**:
  - `conductor/code_styleguides/architecture_rules.md`: コード層への変更なし。違反しない。
  - `conductor/workflow.md`: New Track Workflow の evidence report を本ファイルとして作成し、TDD 相当の検証を plan に含める。`ktfmtCheck` を各 Phase に入れる。
  - `conductor/product-guidelines.md`: UI 文言（plugin description）は英語、開発者向け文書は日本語。
- **Potential Regressions**:
  - `patchPluginXml` による `plugin.xml` の上書き。`pluginConfiguration` に設定した値だけが上書きされることを確認する。
  - `publishPlugin` が署名済み ZIP を対象にするか。`signPlugin` 後の生成物を確認する。
  - configuration cache と環境変数読み取りの互換性。
- **Residual Risks / Unknowns**:
  - Marketplace の審査と初回公開の可否は外部要因である。
  - 証明書とトークンは HQ の管理下にあり、未提供の間は署名検証を完了できない。
  - `eap` チャンネルの作成状況が不明である。
