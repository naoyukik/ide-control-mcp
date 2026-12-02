package com.github.naoyukik.idecontrolmcp.domain

/**
 * ポートがローカルで利用可能かどうかを判定する境界。
 *
 * ソケット操作を Infra に隔離するため、設定画面はこのインターフェースだけを利用する。
 */
interface McpServerPortAvailability {

    /** 指定したポートが利用可能かどうかを返す。 */
    fun isAvailable(port: Int): Boolean
}
