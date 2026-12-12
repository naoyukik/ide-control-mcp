package com.github.naoyukik.idecontrolmcp.domain

/**
 * MCP サーバーの待ち受けポートを表す値オブジェクト。
 *
 * 有効範囲は 1..65535 とする。
 *
 * port 0 は OS の一時ポート割当を意味するため、固定エンドポイントの保存値から除外する。
 */
@JvmInline
value class McpServerPort(val value: Int) {

    init {
        require(isValid(value)) { "Port must be between $MIN and $MAX but was $value" }
    }

    companion object {

        const val MIN = 1
        const val MAX = 65535
        val DEFAULT = McpServerPort(65501)

        /** ポート番号が有効範囲内かどうかを判定する。 */
        fun isValid(value: Int): Boolean = value in MIN..MAX
    }
}
