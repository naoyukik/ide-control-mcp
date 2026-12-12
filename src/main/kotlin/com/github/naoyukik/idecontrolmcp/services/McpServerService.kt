package com.github.naoyukik.idecontrolmcp.services

import com.github.naoyukik.idecontrolmcp.domain.McpServerEndpoint
import com.github.naoyukik.idecontrolmcp.domain.McpServerLifecycle
import com.github.naoyukik.idecontrolmcp.domain.McpServerPort
import com.github.naoyukik.idecontrolmcp.domain.McpServerPortAvailability
import com.github.naoyukik.idecontrolmcp.domain.McpServerPortSelection
import com.github.naoyukik.idecontrolmcp.domain.McpServerPortSelector
import com.github.naoyukik.idecontrolmcp.domain.McpServerState
import com.github.naoyukik.idecontrolmcp.domain.McpServerStateModel
import com.intellij.openapi.Disposable
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.service
import com.intellij.openapi.diagnostic.thisLogger
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * MCP サーバーの起動と停止を管理する App レベルのサービス。
 *
 * Infra の具象を参照せず、Domain のインターフェース経由でライフサイクルを操作する。
 */
@Service(Service.Level.APP)
class McpServerService(
    private val coroutineScope: CoroutineScope,
) : Disposable {

    private val stateModel = McpServerStateModel()
    private val lifecycle: McpServerLifecycle = service()
    private val settings: McpServerSettingsService = service()
    private val availability: McpServerPortAvailability = service()
    private val disposed = AtomicBoolean(false)
    private val lock = Any()

    // 起動と停止を同じ要求キューへ載せるため、進行中の処理をトークンと Deferred で追跡する。
    @Volatile private var activeToken = Any()

    @Volatile private var activeStartDone: CompletableDeferred<Unit>? = null

    @Volatile private var activeStopDone: CompletableDeferred<Unit>? = null

    val serverState: McpServerState
        get() = stateModel.state

    /** 直近の起動要求で使用したポート。実行中サーバーのポートとして設定画面の検証に使う。 */
    @Volatile
    var currentPort: Int = McpServerEndpoint.DEFAULT_PORT
        private set

    /**
     * 起動を要求する。要求を受け付けた場合のみ true を返す。
     *
     * ポート選択は起動コルーチン内で直前の停止完了後に行う。停止完了前の空き判定では自サーバーが使用中のポートを 占有中と誤判定するためである。選択に失敗した場合はエラーを出力して
     * FAILED へ遷移する。
     */
    fun requestStart(): Boolean {
        if (disposed.get()) return false
        val token = Any()
        val startDone = CompletableDeferred<Unit>()
        val waitForStop: CompletableDeferred<Unit>?
        synchronized(lock) {
            if (!stateModel.requestStart()) return false
            activeToken = token
            activeStartDone = startDone
            waitForStop = activeStopDone
        }

        coroutineScope.launch {
            // 直前の停止が完了するまで待ち、起動と停止の順序を保証する。ポート選択も停止完了後に行う。
            waitForStop?.await()
            var port: Int? = null
            try {
                if (disposed.get()) return@launch
                val selection =
                    McpServerPortSelector.select(settings.savedPortOrNull(), availability)
                val selectedPort =
                    when (selection) {
                        is McpServerPortSelection.Selected -> selection.port.value
                        is McpServerPortSelection.Failed -> {
                            if (disposed.get() || isSuperseded(token)) return@launch
                            thisLogger().error(portSelectionFailureMessage(selection))
                            stateModel.markFailed()
                            return@launch
                        }
                    }
                if (isSuperseded(token)) return@launch
                settings.saveSelectedPort(McpServerPort(selectedPort))
                currentPort = selectedPort
                port = selectedPort
                lifecycle.start(selectedPort)
                // dispose は起動コルーチン自身が停止を完了させる。停止要求は別コルーチンが処理する。
                if (disposed.get()) {
                    lifecycle.stop()
                    return@launch
                }
                if (isSuperseded(token)) return@launch
                stateModel.markRunning()
                thisLogger()
                    .info("MCP server started at ${McpServerEndpoint.url(port ?: currentPort)}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (disposed.get()) {
                    lifecycle.stop()
                    return@launch
                }
                if (isSuperseded(token)) return@launch
                stateModel.markFailed()
                thisLogger()
                    .warn(
                        "Failed to start MCP server at ${McpServerEndpoint.url(port ?: currentPort)}",
                        e,
                    )
            } finally {
                startDone.complete(Unit)
            }
        }
        return true
    }

    /**
     * 停止を要求する。未起動なら何もしない。状態を実際に変更した場合のみ true を返す。
     *
     * 起動中に要求された場合は、その起動が完了するのを待ってから停止する。
     */
    fun requestStop(): Boolean {
        val stopDone = CompletableDeferred<Unit>()
        val waitForStart: CompletableDeferred<Unit>?
        // 古い起動コルーチンを無効化した印としても使い、新しい起動が来たか判定する。
        val invalidationToken = Any()
        synchronized(lock) {
            if (disposed.get()) return false
            if (!stateModel.requestStop()) return false
            activeToken = invalidationToken
            waitForStart = activeStartDone
            activeStopDone = stopDone
        }

        coroutineScope.launch {
            waitForStart?.await()
            try {
                if (disposed.get()) return@launch
                lifecycle.stop()
            } finally {
                synchronized(lock) {
                    // 新しい起動が来ていたら、その状態を markStopped で上書きしない。
                    if (activeToken === invalidationToken) stateModel.markStopped()
                    if (activeStopDone === stopDone) activeStopDone = null
                }
                stopDone.complete(Unit)
            }
        }
        return true
    }

    /** 有効・無効の切替をサーバーの起動・停止へ反映し、実際に状態が変わった場合のみログへ記録する。 */
    fun applyEnabled(enabled: Boolean) {
        if (disposed.get()) return
        if (enabled) {
            if (requestStart()) {
                thisLogger().info("MCP server enabled at ${McpServerEndpoint.url(currentPort)}")
            }
        } else {
            val port = currentPort
            if (requestStop()) {
                thisLogger().info("MCP server disabled at ${McpServerEndpoint.url(port)}")
            }
        }
    }

    /** 選択失敗の理由をログへ出力する文言を組み立てる。 */
    private fun portSelectionFailureMessage(failure: McpServerPortSelection.Failed): String {
        val savedPort = failure.savedPort
        return if (savedPort != null) {
            "Configured MCP server port ${savedPort.value} is in use. " +
                "Startup aborted without changing the saved port."
        } else {
            val first = McpServerPortSelector.FIRST_CANDIDATE.value
            val last = McpServerPortSelector.LAST_CANDIDATE.value
            val tried = failure.checkedPorts.joinToString { it.value.toString() }
            "No available MCP server port between $first and $last. Tried $tried. " +
                "Startup aborted without saving a port."
        }
    }

    private fun isSuperseded(token: Any): Boolean = activeToken !== token

    override fun dispose() {
        if (!disposed.compareAndSet(false, true)) return
        try {
            lifecycle.stop()
        } finally {
            stateModel.markStopped()
        }
    }
}
