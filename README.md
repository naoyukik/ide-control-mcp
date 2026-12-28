# ide-control-mcp

![Build](https://github.com/naoyukik/ide-control-mcp/workflows/Build/badge.svg)
[![Version](https://img.shields.io/jetbrains/plugin/v/MARKETPLACE_ID.svg)](https://plugins.jetbrains.com/plugin/MARKETPLACE_ID)
[![Downloads](https://img.shields.io/jetbrains/plugin/d/MARKETPLACE_ID.svg)](https://plugins.jetbrains.com/plugin/MARKETPLACE_ID)

## Development

### Code formatting

Kotlin uses ktfmt `kotlinlang-style` with 4-space indentation.

```bash
# Format Kotlin sources and Gradle scripts
./gradlew ktfmtFormat

# Verify formatting differences
./gradlew ktfmtCheck
```

`./gradlew check` and the Build workflow in CI also run `ktfmtCheck`. Enabling the ktfmt plugin in IntelliJ IDEA applies the shared `.idea/ktfmt.xml` settings.

## MCP connection setup

The plugin starts an MCP Streamable HTTP server and exposes the `open_project`, `close_project`, `pin_tab`, and `unpin_tab` tools. `pin_tab` and `unpin_tab` require `projectPath` and `filePath` to pin or unpin an editor tab. Clients connect to the following endpoint.

- URL: `http://127.0.0.1:65501/mcp`
- Listening address: `127.0.0.1` only (loopback)
- Transport: MCP Streamable HTTP (the SDK's `mcpStreamableHttp` mounted on Ktor CIO)
- Authentication: none. No `Authorization` checks or API key validation are implemented.
- Session: the client sends the `mcp-session-id` from the `initialize` response with subsequent requests. The SDK handles this automatically, so no configuration entry is needed.

The port can be changed in <kbd>Settings</kbd> > <kbd>AI</kbd> > <kbd>IDE Control MCP</kbd>. The default is `65501`; update the URL above if you change it. If 65501 is in use at startup, an available port is selected automatically and saved to the settings file.

### OpenCode

Place the configuration in `~/.config/opencode/opencode.json(c)`, or in a project's `opencode.json(c)` / `.opencode/opencode.json(c)`.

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

Use `remote` for `type`; `local` is for stdio servers. `oauth: false` and `protocol: "legacy"` are optional but recommended: this server has no authentication and uses a `2025-06-18` handshake, so skipping the protocol probe avoids extra discovery. With Code Mode, the tools appear as `tools.ide_control_mcp.close_project`, `tools.ide_control_mcp.pin_tab`, and `tools.ide_control_mcp.unpin_tab`; without it, the names are `ide_control_mcp_close_project`, `ide_control_mcp_pin_tab`, and `ide_control_mcp_unpin_tab`. Configuration reloads on save, so no restart is needed.

To add the server from the CLI, run the command below. Set `oauth` and `protocol` manually afterward.

```bash
opencode mcp add ide-control-mcp --global --url http://127.0.0.1:65501/mcp
```

### Junie

Place the configuration in `.junie/mcp/mcp.json` or `~/.junie/mcp/mcp.json`.

```json
{
  "mcpServers": {
    "ide-control-mcp": {
      "url": "http://127.0.0.1:65501/mcp"
    }
  }
}
```

The official Junie CLI format defines a remote server with `url` only; no `type` is needed. The server has no authentication, so `headers` are not needed either. A separate JetBrains page also shows an example with `"type": "streamable-http"` and `"headers": {}`. Try that form only if the connection fails.

### Verifying the connection

1. In <kbd>Settings</kbd> > <kbd>AI</kbd> > <kbd>IDE Control MCP</kbd>, confirm that the server is enabled and that the port matches the configuration.
2. For OpenCode, run `opencode mcp list` and check for `connected`. For Junie, run `/mcp` and check for `Active`.
3. Confirm that `tools/list` includes `open_project`, `close_project`, `pin_tab`, and `unpin_tab`, and that each tool's `inputSchema` contains `projectPath` (string, required). For `pin_tab` and `unpin_tab`, confirm that `filePath` (string, required) is also present.
4. Use a separate test project for any live call. `close_project` actually closes the target project, and `pin_tab` / `unpin_tab` change the pinned state of editor tabs.

The server listens on `127.0.0.1` only and cannot be reached from another machine. It uses unauthenticated plain HTTP, so use it only in a trusted local environment.

References: [OpenCode MCP](https://opencode.ai/docs/mcp-servers), [OpenCode Config](https://opencode.ai/docs/config), [Junie MCP Configuration](https://junie.jetbrains.com/docs/junie-cli-mcp-configuration.html), [JetBrains AI Assistant MCP](https://www.jetbrains.com/help/ai-assistant/mcp.html), [Junie Agent](https://www.jetbrains.com/help/ai-assistant/junie-agent.html)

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
