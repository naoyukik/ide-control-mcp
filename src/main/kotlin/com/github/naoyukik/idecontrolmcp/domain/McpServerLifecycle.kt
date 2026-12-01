package com.github.naoyukik.idecontrolmcp.domain

/**
 * MCP サーバーの起動と停止を表す境界。
 *
 * SDK と Ktor への依存を Infra に隔離するため、 App はこのインターフェースだけを利用する。
 */
interface McpServerLifecycle {

    val isRunning: Boolean

    /** 指定したポートでサーバーを起動する。ポート占有などの失敗は例外として呼び出し元へ伝える。 */
    fun start(port: Int)

    /** サーバーを停止し、保持しているリソースを解放する。 */
    fun stop()
}
