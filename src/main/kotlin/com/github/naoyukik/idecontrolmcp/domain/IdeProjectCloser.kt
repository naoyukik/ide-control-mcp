package com.github.naoyukik.idecontrolmcp.domain

/**
 * プロジェクト終了の境界。
 *
 * IntelliJ Platform API への依存を Infra に隔離するため、利用側はこのインターフェースだけを参照する。
 */
interface IdeProjectCloser {

    /** 指定したパスの起動中プロジェクトを終了し、その結果を返す。 */
    fun close(projectPath: ProjectPath): ProjectCloseOutcome
}
