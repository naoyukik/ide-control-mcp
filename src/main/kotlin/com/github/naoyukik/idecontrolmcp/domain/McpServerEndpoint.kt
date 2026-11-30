package com.github.naoyukik.idecontrolmcp.domain

/**
 * MCP サーバーの待ち受け先。
 *
 * Infra のバインド先と App のログ出力で同じ値を使うため、Domain に共通定義を置く。
 */
object McpServerEndpoint {

    const val HOST = "127.0.0.1"
    const val PORT = 3000
    const val PATH = "/mcp"

    val url: String
        get() = "http://$HOST:$PORT$PATH"
}
