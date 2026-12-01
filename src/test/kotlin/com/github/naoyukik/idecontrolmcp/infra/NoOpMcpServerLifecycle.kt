package com.github.naoyukik.idecontrolmcp.infra

import com.github.naoyukik.idecontrolmcp.domain.McpServerLifecycle

/**
 * テスト環境で postStartupActivity が実際のサーバーを起動しないための実装。
 *
 * 固定ポートの競合を避けるため、Infra の実テストとは別に ServiceContainer の差し替えで使用する。
 */
class NoOpMcpServerLifecycle : McpServerLifecycle {

    override val isRunning: Boolean
        get() = false

    override fun start(port: Int) = Unit

    override fun stop() = Unit
}
