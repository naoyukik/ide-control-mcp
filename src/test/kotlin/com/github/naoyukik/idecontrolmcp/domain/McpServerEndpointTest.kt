package com.github.naoyukik.idecontrolmcp.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class McpServerEndpointTest {

    @Test
    fun `url はホスト ポート パスを合成する`() {
        assertEquals("http://127.0.0.1:12345/mcp", McpServerEndpoint.url(12345))
    }

    @Test
    fun `url は既定ポートでも合成できる`() {
        assertEquals(
            "http://127.0.0.1:65501/mcp",
            McpServerEndpoint.url(McpServerPort.DEFAULT.value),
        )
    }

    @Test
    fun `既定ポートはポート値オブジェクトの既定値と一致する`() {
        assertEquals(McpServerPort.DEFAULT.value, McpServerEndpoint.DEFAULT_PORT)
    }
}
