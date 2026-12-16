package com.github.naoyukik.idecontrolmcp.services

import com.github.naoyukik.idecontrolmcp.domain.McpServerEndpoint
import com.github.naoyukik.idecontrolmcp.domain.McpServerPort
import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage

/**
 * MCP サーバーの設定をアプリケーションレベルで永続化するサービス。
 *
 * IntelliJ Platform の推奨に従い、App レベルの状態は専用 XML ファイルへ保存する。
 */
@Service(Service.Level.APP)
@State(
    name = "com.github.naoyukik.idecontrolmcp.services.McpServerSettingsService",
    storages = [Storage("ideControlMcpSettings.xml")],
)
class McpServerSettingsService : PersistentStateComponent<McpServerSettingsService.State> {

    /** 設定ファイルから読み込んだ、または明示的に設定されたポートが存在するかどうか。 */
    var hasSavedPort: Boolean = false
        private set

    /** MCP サーバーが次回起動時に使用するポート。 */
    var port: Int = McpServerEndpoint.DEFAULT_PORT
        set(value) {
            require(McpServerPort.isValid(value)) {
                "Port must be between ${McpServerPort.MIN} and ${McpServerPort.MAX} but was $value"
            }
            // 同値の書き戻しでは保存値として扱わない。未編集のまま設定画面を適用した場合に自動選択の機会を失わないため。
            if (value != field) {
                hasSavedPort = true
            }
            field = value
        }

    /** MCP サーバーを有効にするかどうか。既定値は有効で、既存ユーザーの起動動作を変えない。 */
    var enabled: Boolean = true

    /** 現在の設定値を永続化用の状態へ変換する。 */
    override fun getState(): State =
        State().apply {
            port = this@McpServerSettingsService.port
            enabled = this@McpServerSettingsService.enabled
        }

    /** 保存済みの状態を復元する。範囲外の値は既定値へ戻す。 */
    override fun loadState(state: State) {
        port = if (McpServerPort.isValid(state.port)) state.port else McpServerEndpoint.DEFAULT_PORT
        // 設定ファイルが存在すること自体を保存値として扱う。同値の正規化でも自動選択へ逃がさない。
        hasSavedPort = true
        enabled = state.enabled
    }

    /** 保存済みポートを値オブジェクトとして返す。未設定の場合は null。 */
    fun savedPortOrNull(): McpServerPort? = if (hasSavedPort) McpServerPort(port) else null

    /** 起動時に選択したポートを保存する。 */
    fun saveSelectedPort(port: McpServerPort) {
        this.port = port.value
        // 選択したポートは値が既定値と同じでも保存値として扱う。
        hasSavedPort = true
    }

    /** XML に記録される状態。既定値は新規インストール時と古い XML の両方に適用される。 */
    class State {
        var port: Int = McpServerEndpoint.DEFAULT_PORT
        var enabled: Boolean = true
    }
}
