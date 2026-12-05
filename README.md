# ide-control-mcp

![Build](https://github.com/naoyukik/ide-control-mcp/workflows/Build/badge.svg)
[![Version](https://img.shields.io/jetbrains/plugin/v/MARKETPLACE_ID.svg)](https://plugins.jetbrains.com/plugin/MARKETPLACE_ID)
[![Downloads](https://img.shields.io/jetbrains/plugin/d/MARKETPLACE_ID.svg)](https://plugins.jetbrains.com/plugin/MARKETPLACE_ID)

## コードフォーマット

Kotlin は ktfmt の `kotlinlang-style`（4 スペースインデント）で統一する。

```bash
# Kotlin ソースと Gradle スクリプトを整形する
./gradlew ktfmtFormat

# 整形差分を検証する
./gradlew ktfmtCheck
```

`./gradlew check` と CI の Build ワークフローでも `ktfmtCheck` が実行される。IntelliJ IDEA で ktfmt プラグインを有効にすると、共有された `.idea/ktfmt.xml` の設定が適用される。

## MCP 接続設定

プラグインは MCP Streamable HTTP サーバーを起動し、`close_project` ツールを公開する。クライアントからは次のエンドポイントへ接続する。

- URL: `http://127.0.0.1:3000/mcp`
- 待ち受け先: `127.0.0.1` のみ（ループバック）
- トランスポート: MCP Streamable HTTP（Ktor CIO 上に SDK の `mcpStreamableHttp` をマウント）
- 認証: なし。`Authorization` 検査や API キー検証は実装していない
- セッション: `initialize` 応答の `mcp-session-id` をクライアントが以降の要求へ付与する。SDK が自動処理するため、設定ファイルへの記載は不要

ポートは IDE の <kbd>Settings</kbd> > <kbd>AI</kbd> > <kbd>IDE Control MCP</kbd> で変更できる。既定値は `3000` で、変更した場合は下記の URL のポートを合わせる。

### OpenCode

設定ファイルは `~/.config/opencode/opencode.json(c)`、またはプロジェクトの `opencode.json(c)` / `.opencode/opencode.json(c)` に置く。

```json
{
  "$schema": "https://opencode.ai/config.json",
  "mcp": {
    "servers": {
      "ide-control-mcp": {
        "type": "remote",
        "url": "http://127.0.0.1:3000/mcp",
        "oauth": false,
        "protocol": "legacy"
      }
    }
  }
}
```

`type` は `remote` が該当する。`local` は stdio 用だ。`oauth: false` と `protocol: "legacy"` は任意だが、本サーバーは認証を持たず、ハンドシェイクが `2025-06-18` 系なので probe を省く目的で推奨する。Code Mode ではツールは `tools.ide_control_mcp.close_project` として現れ、Code Mode を外すと `ide_control_mcp_close_project` になる。設定は保存時に自動リロードされ、再起動は不要だ。

CLI で追加する場合は次のコマンドを使う。`oauth` と `protocol` は手動で追記する必要がある。

```bash
opencode mcp add ide-control-mcp --global --url http://127.0.0.1:3000/mcp
```

### Junie

設定ファイルは `.junie/mcp/mcp.json`、または `~/.junie/mcp/mcp.json` に置く。

```json
{
  "mcpServers": {
    "ide-control-mcp": {
      "url": "http://127.0.0.1:3000/mcp"
    }
  }
}
```

Junie CLI の公式形式ではリモートサーバーは `url` のみで定義し、`type` は不要だ。認証がないため `headers` も不要。別の JetBrains 公式ページでは `"type": "streamable-http"` と `"headers": {}` を伴う例もある。接続できない場合にのみ試すとよい。

### 接続の確認手順

1. IDE の <kbd>Settings</kbd> > <kbd>AI</kbd> > <kbd>IDE Control MCP</kbd> でサーバーが有効で、ポートが設定どおりであることを確認する。
2. OpenCode は `opencode mcp list` で `connected`、Junie は `/mcp` で `Active` を確認する。
3. `tools/list` に `close_project` が現れ、`inputSchema` に `projectPath`（string、必須）が含まれることを確認する。
4. 実呼び出しの検証では必ずテスト用の別プロジェクトを使う。`close_project` は対象のプロジェクトを実際に閉じる。

リスン先は `127.0.0.1` のみなので、別マシンからは接続できない。認証なしの平文 HTTP のため、信頼できるローカル環境だけで使うこと。

参考: [OpenCode MCP](https://opencode.ai/docs/mcp-servers)、[OpenCode Config](https://opencode.ai/docs/config)、[Junie MCP Configuration](https://junie.jetbrains.com/docs/junie-cli-mcp-configuration.html)、[JetBrains AI Assistant MCP](https://www.jetbrains.com/help/ai-assistant/mcp.html)、[Junie Agent](https://www.jetbrains.com/help/ai-assistant/junie-agent.html)

## Template ToDo list
- [x] Create a new [IntelliJ Platform Plugin Template][template] project.
- [ ] Get familiar with the [template documentation][template].
- [ ] Adjust the [group](./gradle.properties), as well as the [id](./src/main/resources/META-INF/plugin.xml), [name](./src/main/resources/META-INF/plugin.xml), and [sources package](./src/main/kotlin).
- [ ] Adjust the plugin [description](./src/main/resources/META-INF/plugin.xml) (see [Tips][docs:plugin-description]) and this README to describe what your plugin does.
- [ ] Review the [Legal Agreements](https://plugins.jetbrains.com/docs/marketplace/legal-agreements.html?from=IJPluginTemplate).
- [ ] [Publish a plugin manually](https://plugins.jetbrains.com/docs/intellij/publishing-plugin.html?from=IJPluginTemplate) for the first time.
- [ ] Set the `MARKETPLACE_ID` in the above README badges. You can obtain it once the plugin is published to JetBrains Marketplace.
- [ ] Set the [Plugin Signing](https://plugins.jetbrains.com/docs/intellij/plugin-signing.html?from=IJPluginTemplate) related [secrets](https://github.com/JetBrains/intellij-platform-plugin-template#environment-variables).
- [ ] Set the [Deployment Token](https://plugins.jetbrains.com/docs/marketplace/plugin-upload.html?from=IJPluginTemplate).
- [ ] Click the <kbd>Watch</kbd> button on the top of the [IntelliJ Platform Plugin Template][template] to be notified about releases containing new features and fixes.

This Fancy IntelliJ Platform Plugin is going to be your implementation of the brilliant ideas that you have.

## Installation

- Using the IDE built-in plugin system:

  <kbd>Settings/Preferences</kbd> > <kbd>Plugins</kbd> > <kbd>Marketplace</kbd> > <kbd>Search for "ide-control-mcp"</kbd> >
  <kbd>Install</kbd>

- Using JetBrains Marketplace:

  Go to [JetBrains Marketplace](https://plugins.jetbrains.com/plugin/MARKETPLACE_ID) and install it by clicking the <kbd>Install to ...</kbd> button in case your IDE is running.

  You can also download the [latest release](https://plugins.jetbrains.com/plugin/MARKETPLACE_ID/versions) from JetBrains Marketplace and install it manually using
  <kbd>Settings/Preferences</kbd> > <kbd>Plugins</kbd> > <kbd>⚙️</kbd> > <kbd>Install plugin from disk...</kbd>

- Manually:

  Download the [latest release](https://github.com/naoyukik/ide-control-mcp/releases/latest) and install it manually using
  <kbd>Settings/Preferences</kbd> > <kbd>Plugins</kbd> > <kbd>⚙️</kbd> > <kbd>Install plugin from disk...</kbd>


---
Plugin based on the [IntelliJ Platform Plugin Template][template].

[template]: https://github.com/JetBrains/intellij-platform-plugin-template
[docs:plugin-description]: https://plugins.jetbrains.com/docs/intellij/plugin-user-experience.html#plugin-description-and-presentation
