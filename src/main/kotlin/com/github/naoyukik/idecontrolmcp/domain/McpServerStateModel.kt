package com.github.naoyukik.idecontrolmcp.domain

/**
 * サーバーの状態保持と起動の冪等ガードを担うモデル。
 *
 * 起動の重複判定を App 層へ分散させないため、 Domain に集約する。
 */
class McpServerStateModel {

    @get:Synchronized
    var state: McpServerState = McpServerState.NOT_STARTED
        private set

    /**
     * 起動を開始してよい場合のみ状態を起動中へ進め、 true を返す。
     *
     * 既に起動中、実行中、または失敗済みの場合は追加起動しない。 起動失敗後の再試行は次回の IDE 起動時に行う方針のため、失敗状態からは再起動しない。
     * 起動要求と状態遷移は異なるスレッドから呼ばれるため、メソッド全体を同期して冪等ガードを原子的にする。
     */
    @Synchronized
    fun requestStart(): Boolean {
        if (state != McpServerState.NOT_STARTED) return false
        state = McpServerState.STARTING
        return true
    }

    /** 起動処理の成功を受けて実行中へ遷移させる。 */
    @Synchronized
    fun markRunning() {
        requireState(McpServerState.STARTING, "markRunning")
        state = McpServerState.RUNNING
    }

    /** 起動処理の失敗を受けて失敗へ遷移させる。 */
    @Synchronized
    fun markFailed() {
        requireState(McpServerState.STARTING, "markFailed")
        state = McpServerState.FAILED
    }

    /**
     * 停止要求を受け入れて未起動へ戻す。既に未起動なら何もしない。
     *
     * 起動の冪等ガードと同じ場所へ停止の冪等ガードを集約し、 App 層へ状態判定を分散させない。 起動中と失敗からの停止も受け入れる。実際のサーバー停止は App 層が非同期で行う。
     */
    @Synchronized
    fun requestStop(): Boolean {
        if (state == McpServerState.NOT_STARTED) return false
        state = McpServerState.NOT_STARTED
        return true
    }

    /** 停止処理の完了を受けて未起動へ戻す。 */
    @Synchronized
    fun markStopped() {
        state = McpServerState.NOT_STARTED
    }

    private fun requireState(expected: McpServerState, operation: String) {
        check(state == expected) { "$operation requires $expected but was $state" }
    }
}
