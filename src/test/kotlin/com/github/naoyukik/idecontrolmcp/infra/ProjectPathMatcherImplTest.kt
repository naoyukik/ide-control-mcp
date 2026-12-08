package com.github.naoyukik.idecontrolmcp.infra

import com.github.naoyukik.idecontrolmcp.domain.ProjectPath
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class ProjectPathMatcherImplTest {

    private val matcher = ProjectPathMatcherImpl()
    private var tempDir: Path? = null

    @After
    fun tearDown() {
        tempDir?.let { dir ->
            if (Files.exists(dir)) {
                Files.walk(dir).use { paths ->
                    paths.sorted(Comparator.reverseOrder<Path>()).forEach {
                        Files.deleteIfExists(it)
                    }
                }
            }
        }
        tempDir = null
    }

    @Test
    fun `同じディレクトリを指すパスは一致する`() {
        val dir = createTempDir()

        assertTrue(matcher.matches(ProjectPath(dir.toString()), dir.toString()))
    }

    @Test
    fun `末尾スラッシュとドットの表記差は一致する`() {
        val dir = createTempDir()
        val child = Files.createDirectory(dir.resolve("child"))
        val alternate = child.resolve("..").resolve("child").resolve("").toString()

        assertTrue(matcher.matches(ProjectPath(alternate), child.toString()))
    }

    @Test
    fun `異なるディレクトリは一致しない`() {
        val dir = createTempDir()
        val first = Files.createDirectory(dir.resolve("first"))
        val second = Files.createDirectory(dir.resolve("second"))

        assertFalse(matcher.matches(ProjectPath(first.toString()), second.toString()))
    }

    @Test
    fun `要求パスが存在しない場合は一致しない`() {
        val dir = createTempDir()
        val missing = dir.resolve("missing").toString()

        assertFalse(matcher.matches(ProjectPath(missing), dir.toString()))
    }

    @Test
    fun `basePath が存在しない場合は一致しない`() {
        val dir = createTempDir()

        assertFalse(
            matcher.matches(ProjectPath(dir.toString()), dir.resolve("missing").toString()),
        )
    }

    @Test
    fun `basePath が null または空白の場合は一致しない`() {
        val dir = createTempDir()
        val requested = ProjectPath(dir.toString())

        assertFalse(matcher.matches(requested, null))
        assertFalse(matcher.matches(requested, ""))
        assertFalse(matcher.matches(requested, "   "))
    }

    @Test
    fun `大小文字の差はファイルシステムの実測結果に従う`() {
        val dir = createTempDir()
        val name = "CaseProbe"
        val child = Files.createDirectory(dir.resolve(name))
        val alternate = child.resolveSibling(name.lowercase()).toString()
        val sameEntity =
            try {
                Files.isSameFile(child, Path.of(alternate))
            } catch (_: IOException) {
                false
            }

        assertEquals(sameEntity, matcher.matches(ProjectPath(alternate), child.toString()))
    }

    @Test
    fun `大小文字が異なる存在しないパスは一致しない`() {
        val dir = createTempDir()
        val name = "DeletedCaseProbe"
        val child = Files.createDirectory(dir.resolve(name))
        val alternate = child.resolveSibling(name.lowercase()).toString()
        val caseInsensitivePaths =
            try {
                Files.isSameFile(child, Path.of(alternate))
            } catch (_: IOException) {
                false
            }
        assumeTrue(
            "大小文字を区別するファイルシステムのためスキップする",
            caseInsensitivePaths,
        )

        Files.delete(child)

        assertFalse(matcher.matches(ProjectPath(alternate), child.toString()))
    }

    @Test
    fun `シンボリックリンクを経由したパスは一致する`() {
        val dir = createTempDir()
        val target = Files.createDirectory(dir.resolve("target"))
        val link = dir.resolve("link")
        val created =
            try {
                Files.createSymbolicLink(link, target)
                true
            } catch (_: IOException) {
                false
            } catch (_: UnsupportedOperationException) {
                false
            } catch (_: SecurityException) {
                false
            }
        assumeTrue("シンボリックリンクを作成できない環境のためスキップする", created)

        assertTrue(matcher.matches(ProjectPath(link.toString()), target.toString()))
    }

    private fun createTempDir(): Path {
        val dir = Files.createTempDirectory("ide-control-mcp-matcher-test")
        tempDir = dir
        return dir
    }
}
