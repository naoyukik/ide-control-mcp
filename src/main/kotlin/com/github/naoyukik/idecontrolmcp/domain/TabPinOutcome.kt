package com.github.naoyukik.idecontrolmcp.domain

/**
 * タブのピン留め要求の結果。
 *
 * 成功と失敗を outcome として型で表現し、Infra のツール変換が分岐で網羅できるようにする。
 */
sealed class TabPinOutcome {

    /**
     * ピン留めまたは解除が成功したことを表す。
     *
     * [filePath] は解決後のパス、[pinned] は操作後の実測のピン状態とする。
     */
    data class Pinned(val filePath: String, val pinned: Boolean) : TabPinOutcome()

    /**
     * 一致する起動中プロジェクトが存在しないことを表す。
     *
     * 呼び出し元が正しいパスを再指定できるよう、開いているプロジェクトのパス一覧を保持する。
     */
    data class ProjectNotFound(val projectPath: String, val openProjectPaths: List<String>) :
        TabPinOutcome()

    /** 解決後のファイルパスが存在しない、またはディレクトリであることを表す。 */
    data class FileNotFound(val filePath: String) : TabPinOutcome()

    /** ファイルは存在するが、エディタで開かれていないことを表す。 */
    data class TabNotOpen(val filePath: String) : TabPinOutcome()
}
