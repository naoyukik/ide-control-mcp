package com.github.naoyukik.idecontrolmcp.domain

/**
 * 要求されたパスとプロジェクトの basePath が同じファイルシステム上の実体を指すかを判定する。
 *
 * 比較はファイル I/O を伴うため、バックグラウンドスレッドから呼び出す。
 */
interface ProjectPathMatcher {
    /** [basePath] が null、空文字列、または空白文字列の場合は不一致とする。 */
    fun matches(requested: ProjectPath, basePath: String?): Boolean
}
