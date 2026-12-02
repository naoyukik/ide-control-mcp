package com.github.naoyukik.idecontrolmcp.infra

import com.github.naoyukik.idecontrolmcp.domain.McpServerPortAvailability

/** テスト環境で実際のソケット操作を行わない差し替え用実装。 */
class FakeMcpServerPortAvailability : McpServerPortAvailability {

    var available: Boolean = true
    var lastCheckedPort: Int? = null
        private set

    override fun isAvailable(port: Int): Boolean {
        lastCheckedPort = port
        return available
    }
}
