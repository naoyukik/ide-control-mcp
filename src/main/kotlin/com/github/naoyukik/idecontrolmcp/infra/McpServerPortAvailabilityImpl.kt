package com.github.naoyukik.idecontrolmcp.infra

import com.github.naoyukik.idecontrolmcp.domain.McpServerEndpoint
import com.github.naoyukik.idecontrolmcp.domain.McpServerPortAvailability
import java.io.IOException
import java.net.InetSocketAddress
import java.net.ServerSocket

/** localhost への一時的な bind 試行でポートの利用可否を判定する実装。 */
class McpServerPortAvailabilityImpl : McpServerPortAvailability {

    override fun isAvailable(port: Int): Boolean =
        try {
            ServerSocket().use { socket ->
                socket.bind(InetSocketAddress(McpServerEndpoint.HOST, port))
                true
            }
        } catch (_: IOException) {
            false
        }
}
