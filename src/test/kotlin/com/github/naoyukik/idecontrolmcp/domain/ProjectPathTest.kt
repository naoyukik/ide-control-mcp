package com.github.naoyukik.idecontrolmcp.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assume.assumeTrue
import org.junit.Test

class ProjectPathTest {

    @Test
    fun `空文字列と空白文字列は拒否する`() {
        assertThrows(IllegalArgumentException::class.java) { ProjectPath("") }
        assertThrows(IllegalArgumentException::class.java) { ProjectPath("   ") }
    }

    @Test
    fun `末尾スラッシュの差は等価と判定する`() {
        assertEquals(ProjectPath("/a/b"), ProjectPath("/a/b/"))
    }

    @Test
    fun `大文字小文字の差だけでは等価と判定しない`() {
        assertNotEquals(ProjectPath("/a/b"), ProjectPath("/A/B"))
    }

    @Test
    fun `等価なパスの hashCode は一致する`() {
        assertEquals(
            ProjectPath("/a/b").hashCode().toLong(),
            ProjectPath("/a/b/").hashCode().toLong(),
        )
    }

    @Test
    fun `区切り文字の差は等価と判定する`() {
        assumeTrue(isWindows())
        assertEquals(ProjectPath("/a/b"), ProjectPath("""\a\b"""))
    }

    @Test
    fun `異なるパスは非等価である`() {
        assertNotEquals(ProjectPath("/a/b"), ProjectPath("/a/c"))
        assertNotEquals(ProjectPath("/a/b"), ProjectPath("/a/b/c"))
    }

    private fun isWindows(): Boolean = System.getProperty("os.name").lowercase().contains("windows")
}
