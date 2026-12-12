package com.github.naoyukik.idecontrolmcp.domain

/**
 * 起動時に選択したポート、または選択失敗の結果。
 *
 * 保存値が使用中のときは別ポートへ退避せず失敗として扱う。
 */
sealed interface McpServerPortSelection {

    /** 使用するポートが確定したこと。 */
    data class Selected(val port: McpServerPort) : McpServerPortSelection

    /**
     * 使用できるポートが見つからなかったこと。
     *
     * [savedPort] が null の場合は自動選択の候補がすべて使用中であることを示す。
     */
    data class Failed(
        val savedPort: McpServerPort?,
        val checkedPorts: List<McpServerPort>,
    ) : McpServerPortSelection
}
