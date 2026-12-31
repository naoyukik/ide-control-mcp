# ide-control-mcp

![Build](https://github.com/naoyukik/ide-control-mcp/workflows/Build/badge.svg)
[![Version](https://img.shields.io/jetbrains/plugin/v/MARKETPLACE_ID.svg)](https://plugins.jetbrains.com/plugin/MARKETPLACE_ID)
[![Downloads](https://img.shields.io/jetbrains/plugin/d/MARKETPLACE_ID.svg)](https://plugins.jetbrains.com/plugin/MARKETPLACE_ID)

## 開発

### コードフォーマット

Kotlin は ktfmt の `kotlinlang-style`（4 スペースインデント）で統一する。

```bash
# Kotlin ソースと Gradle スクリプトを整形する
./gradlew ktfmtFormat

# 整形差分を検証する
./gradlew ktfmtCheck
```

`./gradlew check` と CI の Build ワークフローでも `ktfmtCheck` が実行される。IntelliJ IDEA で ktfmt プラグインを有効にすると、共有された `.idea/ktfmt.xml` の設定が適用される。

## MCP 接続設定

### 推奨: JetBrains 公式 MCP サーバー（IDE as MCP Server）

本プラグインは公式 `mcp-server` プラグイン（`com.intellij.mcpServer`）の `McpToolset` 拡張ポイント経由で `open_project`、`close_project`、`pin_tab`、`unpin_tab` を公開する。<kbd>Settings</kbd> > <kbd>AI</kbd> > <kbd>IDE as MCP Server</kbd> で有効にし、そこに表示される公式サーバーへ MCP クライアントを接続する。ツール呼び出しには IDE の同意ゲートとトークン検証が働く。

- フレームワークが全ツールへ `projectPath` を自動注入するため、呼び出し時点で少なくとも 1 つのプロジェクトが IDE で開いている必要がある。`projectPath` が拒否されると `noSuitableProjectError` がエラー本文と `structuredContent` の両方で既存オープンプロジェクトを列挙する。列挙されたパスのいずれかを `projectPath` に指定して再呼び出すこと。全プロジェクトが閉じている状態では `open_project` を含むいずれのツールも呼び出せない。
- `open_project` は `path_to_open`（開きたいプロジェクトルートの絶対パス）と `timeout`（ミリ秒、既定 `60000`）を取る。暗黙の `projectPath` は呼び出し対象となる既存オープンプロジェクトであり、開く対象ではない。常に新規ウィンドウで開き、既存プロジェクトは閉じず、信頼判定は IDE の Trust project ダイアログへ委ねてユーザーの回答を待つ。
- `pin_tab` と `unpin_tab` は `file_path`（絶対パスまたはプロジェクトルート相対パス）を取る。

### 自前サーバー（当面併存、Issue #57 で削除予定）

既存クライアントへの影響を避けるため、下記の自前サーバーは当面稼働を続ける。ただし認証を持たず、本トラックの実機検証は 2026-12-31 に完了しており、Issue #57 で削除する予定である。上記の公式サーバーへ移行すること。自前ポートからの自動移行機能はない。

プラグインは MCP Streamable HTTP サーバーを起動し、`open_project`、`close_project`、`pin_tab`、`unpin_tab` ツールを公開する。`pin_tab` と `unpin_tab` は `projectPath` と `filePath` を必須とし、エディタタブのピン留めと解除を行う。クライアントからは次のエンドポイントへ接続する。

- URL: `http://127.0.0.1:65501/mcp`
- 待ち受け先: `127.0.0.1` のみ（ループバック）
- トランスポート: MCP Streamable HTTP（Ktor CIO 上に SDK の `mcpStreamableHttp` をマウント）
- 認証: なし。`Authorization` 検査や API キー検証は実装していない
- セッション: `initialize` 応答の `mcp-session-id` をクライアントが以降の要求へ付与する。SDK が自動処理するため、設定ファイルへの記載は不要

ポートは IDE の <kbd>Settings</kbd> > <kbd>AI</kbd> > <kbd>IDE Control MCP</kbd> で変更できる。既定値は `65501` で、変更した場合は上記の URL のポートを合わせる。起動時に 65501 が使用中の場合は、空きポートが自動で選ばれて設定ファイルへ保存されます。

### OpenCode

設定ファイルは `~/.config/opencode/opencode.json(c)`、またはプロジェクトの `opencode.json(c)` / `.opencode/opencode.json(c)` に置く。

```json
{
  "$schema": "https://opencode.ai/config.json",
  "mcp": {
    "servers": {
      "ide-control-mcp": {
        "type": "remote",
        "url": "http://127.0.0.1:65501/mcp",
        "oauth": false,
        "protocol": "legacy"
      }
    }
  }
}
```

`type` には `remote` を指定する。`oauth: false` と `protocol: "legacy"` は任意だが、本サーバーは認証を持たず、ハンドシェイクが `2025-06-18` 系なので、probe を省く目的で推奨する。Code Mode ではツールは `tools.ide_control_mcp.close_project`、`tools.ide_control_mcp.pin_tab`、`tools.ide_control_mcp.unpin_tab` として現れ、Code Mode を外すと `ide_control_mcp_close_project`、`ide_control_mcp_pin_tab`、`ide_control_mcp_unpin_tab` になる。設定は保存時に自動リロードされ、再起動は不要だ。

CLI で追加する場合は次のコマンドを実行し、その後に `oauth` と `protocol` を手動で設定する。

```bash
opencode mcp add ide-control-mcp --global --url http://127.0.0.1:65501/mcp
```

### Junie

設定ファイルは `.junie/mcp/mcp.json`、または `~/.junie/mcp/mcp.json` に置く。

```json
{
  "mcpServers": {
    "ide-control-mcp": {
      "url": "http://127.0.0.1:65501/mcp"
    }
  }
}
```

Junie CLI の公式形式ではリモートサーバーは `url` のみで定義し、`type` は不要だ。認証がないため `headers` も不要。別の JetBrains 公式ページでは `"type": "streamable-http"` と `"headers": {}` を伴う例もある。接続できない場合にのみ試すとよい。

### 接続の確認

1. IDE の <kbd>Settings</kbd> > <kbd>AI</kbd> > <kbd>IDE Control MCP</kbd> で、サーバーが有効で、ポートが設定どおりであることを確認する。
2. OpenCode は `opencode mcp list` で `connected`、Junie は `/mcp` で `Active` を確認する。
3. `tools/list` に `open_project`、`close_project`、`pin_tab`、`unpin_tab` が現れることを確認する。公式サーバーでは `projectPath` が自動注入され、`open_project` には `path_to_open`、`pin_tab` / `unpin_tab` には `file_path` が必須となる。自前サーバーでは `projectPath` が必須で、`pin_tab` / `unpin_tab` には `filePath` が必須となる。
4. 実呼び出しの検証では必ずテスト用の別プロジェクトを使う。`close_project` は対象のプロジェクトを実際に閉じ、`pin_tab` / `unpin_tab` はエディタタブのピン状態を変更する。

自前サーバーは `127.0.0.1` のみで待ち受けるため、別マシンからは接続できない。認証なしの平文 HTTP を使うため、信頼できるローカル環境だけで使うこと。

参考: [OpenCode MCP](https://opencode.ai/docs/mcp-servers)、[OpenCode Config](https://opencode.ai/docs/config)、[Junie MCP Configuration](https://junie.jetbrains.com/docs/junie-cli-mcp-configuration.html)、[JetBrains AI Assistant MCP](https://www.jetbrains.com/help/ai-assistant/mcp.html)、[Junie Agent](https://www.jetbrains.com/help/ai-assistant/junie-agent.html)

## テンプレートの ToDo リスト

- [x] 新しい [IntelliJ Platform Plugin Template][template] プロジェクトを作成する。
- [ ] [テンプレートのドキュメント][template]を読む。
- [ ] [group](./gradle.properties)、[id](./src/main/resources/META-INF/plugin.xml)、[name](./src/main/resources/META-INF/plugin.xml)、[sources package](./src/main/kotlin) を調整する。
- [ ] プラグインの[説明文](./src/main/resources/META-INF/plugin.xml)（[Tips][docs:plugin-description] を参照）とこの README を、プラグインの内容に合わせて書き換える。
- [ ] [法的契約](https://plugins.jetbrains.com/docs/marketplace/legal-agreements.html?from=IJPluginTemplate)を確認する。
- [ ] 初回公開として[プラグインを手動で公開](https://plugins.jetbrains.com/docs/intellij/publishing-plugin.html?from=IJPluginTemplate)する。
- [ ] README 上部のバッジにある `MARKETPLACE_ID` を設定する。プラグインが JetBrains Marketplace へ公開されると取得できる。
- [ ] [Plugin Signing](https://plugins.jetbrains.com/docs/intellij/plugin-signing.html?from=IJPluginTemplate) に関連する[シークレット](https://github.com/JetBrains/intellij-platform-plugin-template#environment-variables)を設定する。
- [ ] [Deployment Token](https://plugins.jetbrains.com/docs/marketplace/plugin-upload.html?from=IJPluginTemplate) を設定する。
- [ ] [IntelliJ Platform Plugin Template][template] の <kbd>Watch</kbd> ボタンをクリックし、新機能と修正のリリース通知を受け取る。

この IntelliJ Platform プラグインを、あなたのアイデアを実装するための出発点として使ってください。

## インストール

- IDE のプラグインシステムを使う場合:

  <kbd>Settings/Preferences</kbd> > <kbd>Plugins</kbd> > <kbd>Marketplace</kbd> > <kbd>Search for "ide-control-mcp"</kbd> >
  <kbd>Install</kbd>

- JetBrains Marketplace を使う場合:

  IDE が起動している場合は、[JetBrains Marketplace](https://plugins.jetbrains.com/plugin/MARKETPLACE_ID) を開き、<kbd>Install to ...</kbd> ボタンをクリックしてインストールする。

  [最新版](https://plugins.jetbrains.com/plugin/MARKETPLACE_ID/versions)を JetBrains Marketplace からダウンロードし、
  <kbd>Settings/Preferences</kbd> > <kbd>Plugins</kbd> > <kbd>⚙️</kbd> > <kbd>Install plugin from disk...</kbd>
  を使って手動でインストールすることもできる。

- 手動の場合:

  [最新版](https://github.com/naoyukik/ide-control-mcp/releases/latest)をダウンロードし、
  <kbd>Settings/Preferences</kbd> > <kbd>Plugins</kbd> > <kbd>⚙️</kbd> > <kbd>Install plugin from disk...</kbd>
  を使って手動でインストールする。


---
このプラグインは [IntelliJ Platform Plugin Template][template] をベースにしている。

[template]: https://github.com/JetBrains/intellij-platform-plugin-template
[docs:plugin-description]: https://plugins.jetbrains.com/docs/intellij/plugin-user-experience.html#plugin-description-and-presentation
