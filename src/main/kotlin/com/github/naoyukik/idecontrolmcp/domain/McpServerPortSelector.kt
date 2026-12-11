package com.github.naoyukik.idecontrolmcp.domain

/**
 * 起動時に使用するポートを選択する純粋なドメインロジック。
 *
 * 保存値がある場合はその値だけを判定し、使用中でも別ポートへ逃がさない。 保存値がない場合は [FIRST_CANDIDATE] から昇順に探索する。
 */
object McpServerPortSelector {

    /** 自動選択を開始するポート。既定値と同じ番号。 */
    val FIRST_CANDIDATE: McpServerPort = McpServerPort.DEFAULT

    /** 自動選択の最終候補。 */
    val LAST_CANDIDATE: McpServerPort = McpServerPort(McpServerPort.MAX)

    /**
     * 使用するポートを選択する。
     *
     * @param savedPort 設定ファイルから読み込んだ保存値。未設定の場合は null。
     * @param availability ポートの空き判定境界。
     */
    fun select(
        savedPort: McpServerPort?,
        availability: McpServerPortAvailability,
    ): McpServerPortSelection {
        if (savedPort != null) {
            return if (availability.isAvailable(savedPort.value)) {
                McpServerPortSelection.Selected(savedPort)
            } else {
                McpServerPortSelection.Failed(savedPort, listOf(savedPort))
            }
        }

        val checkedPorts = mutableListOf<McpServerPort>()
        for (value in FIRST_CANDIDATE.value..LAST_CANDIDATE.value) {
            val candidate = McpServerPort(value)
            checkedPorts.add(candidate)
            if (availability.isAvailable(value)) {
                return McpServerPortSelection.Selected(candidate)
            }
        }
        return McpServerPortSelection.Failed(null, checkedPorts)
    }
}
