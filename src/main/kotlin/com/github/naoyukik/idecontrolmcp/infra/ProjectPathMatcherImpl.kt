package com.github.naoyukik.idecontrolmcp.infra

import com.github.naoyukik.idecontrolmcp.domain.ProjectPath
import com.github.naoyukik.idecontrolmcp.domain.ProjectPathMatcher
import java.io.IOException
import java.nio.file.Files

/**
 * ファイルシステムの実体に基づいてパスの一致を判定する `ProjectPathMatcher` の実装。
 *
 * `Files.isSameFile` が `IOException` を投げた場合は不一致として扱う。ツールの応答形式を変えないため、例外を呼び出し側へ伝えない。
 */
class ProjectPathMatcherImpl : ProjectPathMatcher {
    override fun matches(requested: ProjectPath, basePath: String?): Boolean {
        if (basePath.isNullOrBlank()) return false
        val candidate = ProjectPath(basePath).normalized
        // WindowsPath.equals は大小文字を無視するため、文字列表現が異なる場合は
        // Files.isSameFile の短絡を避けるために実体の存在を先に確認する。
        if (requested.normalized.toString() == candidate.toString()) return true
        if (!Files.exists(requested.normalized) || !Files.exists(candidate)) return false
        return try {
            Files.isSameFile(requested.normalized, candidate)
        } catch (_: IOException) {
            false
        }
    }
}
