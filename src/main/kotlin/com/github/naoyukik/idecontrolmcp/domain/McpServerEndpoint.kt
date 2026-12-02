package com.github.naoyukik.idecontrolmcp.domain

/**
 * MCP サーバーの待ち受け先。
 *
 * Infra のバインド先と App のログ出力で同じ値を使うため、Domain に共通定義を置く。
 */
object McpServerEndpoint {

    const val HOST = "127.0.0.1"

    /** 既定ポートの定義源は `McpServerPort.DEFAULT` に置く。 */
    val DEFAULT_PORT: Int = McpServerPort.DEFAULT.value
    const val PATH = "/mcp"

    /** 指定したポートの MCP エンドポイント URL を合成する。 */
    fun url(port: Int): String = "http://$HOST:$port$PATH"
}
