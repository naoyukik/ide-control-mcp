package com.github.naoyukik.idecontrolmcp.settings

import com.github.naoyukik.idecontrolmcp.domain.McpServerPort
import com.github.naoyukik.idecontrolmcp.domain.McpServerPortAvailability

/**
 * 設定画面のポート検証をプラットフォーム非依存の純粋関数として切り出したもの。
 *
 * 範囲ルールは Domain に委譲し、ソケットの利用可否は Domain の境界を通して判定する。
 */
object McpServerPortValidation {

    /** 入力文字列が有効なポート番号かどうかを返す。 */
    fun isValidInput(text: String): Boolean =
        text.toIntOrNull()?.let(McpServerPort::isValid) ?: false

    /**
     * 適用時にポートを使用できるかどうかを返す。
     *
     * 実行中の自サーバーが使用中のポートは、再保存を妨げないため重複判定から除外する。
     */
    fun canApply(
        port: Int,
        currentPort: Int,
        serverIsRunning: Boolean,
        availability: McpServerPortAvailability,
    ): Boolean {
        if (!McpServerPort.isValid(port)) return false
        if (serverIsRunning && port == currentPort) return true
        return availability.isAvailable(port)
    }
}
