package com.github.naoyukik.idecontrolmcp.settings

import com.github.naoyukik.idecontrolmcp.MyBundle
import com.github.naoyukik.idecontrolmcp.domain.McpServerPort
import com.github.naoyukik.idecontrolmcp.domain.McpServerPortAvailability
import com.github.naoyukik.idecontrolmcp.domain.McpServerState
import com.github.naoyukik.idecontrolmcp.services.McpServerService
import com.github.naoyukik.idecontrolmcp.services.McpServerSettingsService
import com.intellij.openapi.components.service
import com.intellij.openapi.options.BoundConfigurable
import com.intellij.openapi.ui.DialogPanel
import com.intellij.ui.dsl.builder.bindIntText
import com.intellij.ui.dsl.builder.bindSelected
import com.intellij.ui.dsl.builder.panel

/** Settings | AI に表示する MCP サーバーのポート設定画面。 */
class McpServerSettingsConfigurable :
    BoundConfigurable(MyBundle.message("mcp.settings.displayName")) {

    private val settings: McpServerSettingsService = service()
    private val server: McpServerService = service()
    private val availability: McpServerPortAvailability = service()

    override fun createPanel(): DialogPanel = panel {
        row {
            checkBox(MyBundle.message("mcp.settings.enabled.label")).bindSelected(settings::enabled)
        }
        onApply { server.applyEnabled(settings.enabled) }
        row(MyBundle.message("mcp.settings.port.label")) {
            intTextField(McpServerPort.MIN..McpServerPort.MAX)
                .bindIntText(settings::port)
                .validationOnInput { field ->
                    if (McpServerPortValidation.isValidInput(field.text)) {
                        null
                    } else {
                        error(
                            MyBundle.message(
                                "mcp.settings.port.error.range",
                                McpServerPort.MIN,
                                McpServerPort.MAX,
                            ),
                        )
                    }
                }
                .validationOnApply { field ->
                    val port = field.text.toIntOrNull()
                    if (port == null) {
                        error(
                            MyBundle.message(
                                "mcp.settings.port.error.range",
                                McpServerPort.MIN,
                                McpServerPort.MAX,
                            ),
                        )
                    } else if (
                        McpServerPortValidation.canApply(
                            port,
                            server.currentPort,
                            server.serverState == McpServerState.RUNNING,
                            availability,
                        )
                    ) {
                        null
                    } else {
                        error(MyBundle.message("mcp.settings.port.error.inUse"))
                    }
                }
        }
        row { comment(MyBundle.message("mcp.settings.restart.note")) }
    }
}
