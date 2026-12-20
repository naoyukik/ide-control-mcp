# JetBrains Marketplace リリース手順

対象: ide-control-mcp（plugin ID `com.github.naoyukik.idecontrolmcp`、vendor `naoyukik`）

この手順書は、初回公開と、以降のバージョンリリースを第三者が再現できるようにまとめる。HQ（人間）が実行する手順と、エージェントが実行できる手順を区別する。

## 前提

- リポジトリ: https://github.com/naoyukik/ide-control-mcp
- プラグイン ZIP は `./gradlew buildPlugin`（署名する場合は `signPlugin`）で `build/distributions/Ide Control MCP-<version>.zip` に生成される。
- バージョンは `gradle.properties` の `version` が唯一の情報源である。
- 認証情報は環境変数または GitHub Secrets だけで扱う。リポジトリ、`gradle.properties`、ログに保存しない。
- 使用する環境変数名は次のとおり。

| 環境変数 | 内容 |
| --- | --- |
| `CERTIFICATE_CHAIN` | 署名証明書チェーン（X509、PEM または Base64） |
| `PRIVATE_KEY` | 署名用秘密鍵（PEM または Base64） |
| `PRIVATE_KEY_PASSWORD` | 秘密鍵のパスフレーズ |
| `PUBLISH_TOKEN` | Marketplace のパーソナルアクセストークン |
| `PUBLISH_CHANNEL` | 公開先チャンネル（`default` または `eap`） |

## 1. vendor 登録とプロフィール整備（HQ）

1. https://account.jetbrains.com で JetBrains Account を作成、またはログインする。
2. https://plugins.jetbrains.com にログインし、Vendor profile を作成する。vendor 名は `plugin.xml` の `naoyukik` に合わせる。
3. プロフィールに連絡先とウェブサイト（https://github.com/naoyukik）を設定する。
4. JetBrains Marketplace Developer Agreement に同意する。

初回アップロード時に vendor profile の選択が必須になる。参考: https://plugins.jetbrains.com/docs/marketplace/organizations.html

## 2. 署名証明書の生成と保管（HQ）

Marketplace はプラグインの署名を検証し、改ざんされていないことを確認する。証明書と秘密鍵は HQ が生成し、安全に保管する。

```bash
# パスフレーズ付きの RSA 秘密鍵を生成する（パスフレーズの入力を求められる）
openssl genpkey -aes-256-cbc -algorithm RSA -out private_encrypted.pem -pkeyopt rsa_keygen_bits:4096

# 署名タスクが読める形式に変換する
openssl rsa -in private_encrypted.pem -out private.pem

# 自己署名の証明書チェーンを生成する
openssl req -key private.pem -new -x509 -days 365 -out chain.crt
```

- `private.pem`、`private_encrypted.pem`、`chain.crt` はリポジトリに置かない。
- パスフレーズは `PRIVATE_KEY_PASSWORD` として秘密管理し、忘れないように保管する。
- `chain.crt` には有効期限がある。期限切れ前に再生成し、Marketplace と Secrets を更新する。

ローカルでの署名検証:

```bash
export CERTIFICATE_CHAIN="$(cat chain.crt)"
export PRIVATE_KEY="$(cat private.pem)"
export PRIVATE_KEY_PASSWORD='<パスフレーズ>'

./gradlew signPlugin verifyPluginSignature
```

複数行の値は Base64 にエンコードして渡してもよい。Gradle 側が形式を判別して自動でデコードする。参考: https://plugins.jetbrains.com/docs/intellij/plugin-signing.html

## 3. Marketplace トークンの発行（HQ）

1. https://plugins.jetbrains.com/author/me/tokens を開く。
2. トークン名を入力し、Generate Token を押す。
3. 表示されたトークンは一度しか表示されない。その場で控え、安全に保管する。

## 4. GitHub Secrets の登録（HQ）

リポジトリの Settings > Secrets and variables > Actions に次の Secret を登録する。

| Secret | 内容 |
| --- | --- |
| `PUBLISH_TOKEN` | Marketplace のトークン |
| `CERTIFICATE_CHAIN` | `chain.crt` の内容 |
| `PRIVATE_KEY` | `private.pem` の内容 |
| `PRIVATE_KEY_PASSWORD` | 秘密鍵のパスフレーズ |

複数行の証明書と鍵は、必要に応じて Base64 に変換してから登録する。

## 5. リリースチャンネル（HQ）

- `default` チャンネルは全ユーザー向けの安定版である。
- `eap` チャンネルは事前版（EAP）向けである。インストールにはカスタムリポジトリ https://plugins.jetbrains.com/plugins/eap/list を使う。
- プラグイン管理ページの Channels 設定で `eap` を作成する。未作成のまま prerelease を公開すると `publishPlugin` が失敗する。
- `release.yml` は `prereleased` イベントで `PUBLISH_CHANNEL=eap`、`released` イベントで `default` を設定する。

参考: https://plugins.jetbrains.com/docs/marketplace/custom-release-channels.html

## 6. 初回アップロード（HQ）

公式ドキュメントのとおり、初回公開は必ず手動でアップロードする。

1. `./gradlew signPlugin`（証明書がある場合）または `./gradlew buildPlugin` で ZIP を作成する。
2. Marketplace のアカウントメニューから Upload plugin を選ぶ。
3. vendor profile を選択し、プラグインの詳細（説明、アイコン、スクリーンショット、タグ、ライセンス、問い合わせ先）を入力してアップロードする。
4. 審査の完了を待つ。

初回はバージョン `0.1.0` の ZIP を使う。`publishPlugin` はプラグインが Marketplace に存在してから有効になるため、初回は Web UI からのアップロードを推奨する。参考: https://plugins.jetbrains.com/docs/marketplace/uploading-a-new-plugin.html

## 7. MARKETPLACE_ID の取得とバッジ更新（HQ）

1. 公開ページの URL（`https://plugins.jetbrains.com/plugin/<MARKETPLACE_ID>`）から `MARKETPLACE_ID` を取得する。
2. `README.md` と `README.ja.md` の `MARKETPLACE_ID` プレースホルダを置換する（バッジとインストール手順のリンク）。
3. `conductor/product.md` の「現在のスコープ外」から Marketplace 公開の記載を外し、公開済みの事実を反映する。

## 8. 次バージョンのリリース

1. `gradle.properties` の `version` を上げる。
2. `CHANGELOG.md` の `[Unreleased]` に変更内容を書く。
3. `main` にマージする。Build ワークフローの `releaseDraft` が、`version` と `[Unreleased]` から draft release を作成する。
4. draft release の内容を確認し、必要なら本文を編集して公開する。タグはバージョン番号になる。
5. `released` イベントで Release ワークフローが実行され、次を行う。
   - `patchChangelog` で `CHANGELOG.md` を確定する。
   - `publishPlugin` で Marketplace にアップロードする（`default` チャンネル）。
   - プラグイン ZIP をリリースアセットに添付する。
   - `CHANGELOG.md` 更新用の pull request を作成する。
6. prerelease として公開した場合は `eap` チャンネルへ配信される。

ローカルから直接公開する場合:

```bash
export PUBLISH_TOKEN='<トークン>'
export PUBLISH_CHANNEL=default   # eap へ出す場合は eap

./gradlew signPlugin publishPlugin
```

## 9. 公開後の確認

- `https://plugins.jetbrains.com/plugin/<MARKETPLACE_ID>` で掲載情報とバージョンを確認する。
- IDE の Settings | Plugins | Marketplace で `ide-control-mcp` を検索し、インストールできることを確認する。
- README のバッジ（Version、Downloads）が表示されることを確認する。

## トラブルシューティング

| 症状 | 原因 | 対処 |
| --- | --- | --- |
| `signPlugin` が失敗する | `CERTIFICATE_CHAIN` / `PRIVATE_KEY` が未設定、形式不正、またはパスフレーズ誤り | PEM か Base64 かを確認し、`PRIVATE_KEY_PASSWORD` を見直す |
| `verifyPluginSignature` が失敗する | 証明書チェーンと署名の不一致 | `chain.crt` と `private.pem` が同じ鍵対由来か確認する |
| `publishPlugin` が認証エラーになる | トークンの失効、または Secret 未更新 | トークンを再発行し、GitHub Secrets を更新する |
| `publishPlugin` がチャンネル不在で失敗する | `eap` チャンネル未作成 | Marketplace の Channels 設定で作成する |
| 同一バージョンが拒否される | Marketplace は同じバージョンを受理しない | `gradle.properties` の `version` を上げる |
| `verifyPlugin` が `NoSuchFileException` で落ちる | Plugin Verifier の展開キャッシュを並行実行が競合した | 他の Gradle 実行を止め、`./gradlew verifyPlugin` を単独で再実行する |

## 参考リンク

- Publishing a Plugin: https://plugins.jetbrains.com/docs/intellij/publishing-plugin.html
- Plugin Signing: https://plugins.jetbrains.com/docs/intellij/plugin-signing.html
- IntelliJ Platform Gradle Plugin Extension: https://plugins.jetbrains.com/docs/intellij/tools-intellij-platform-gradle-plugin-extension.html
- Uploading a new plugin: https://plugins.jetbrains.com/docs/marketplace/uploading-a-new-plugin.html
- Plugin updates: https://plugins.jetbrains.com/docs/marketplace/plugin-updates.html
- Custom release channels: https://plugins.jetbrains.com/docs/marketplace/custom-release-channels.html
- Vendor profile: https://plugins.jetbrains.com/docs/marketplace/organizations.html
