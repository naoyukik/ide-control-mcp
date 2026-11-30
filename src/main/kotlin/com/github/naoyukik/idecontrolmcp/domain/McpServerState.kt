package com.github.naoyukik.idecontrolmcp.domain

/**
 * MCP サーバーのライフサイクル状態。
 *
 * IDE やトランスポートの実装に依存させないため、状態の表現だけを Domain に置く。
 */
enum class McpServerState {
    NOT_STARTED,
    STARTING,
    RUNNING,
    FAILED,
}
