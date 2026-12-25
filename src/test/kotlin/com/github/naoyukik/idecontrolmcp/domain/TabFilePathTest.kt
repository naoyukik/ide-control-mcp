package com.github.naoyukik.idecontrolmcp.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class TabFilePathTest {

    @Test
    fun `空文字列と空白文字列は拒否する`() {
        assertThrows(IllegalArgumentException::class.java) { TabFilePath("") }
        assertThrows(IllegalArgumentException::class.java) { TabFilePath("   ") }
    }

    @Test
    fun `受け取った文字列をそのまま保持する`() {
        assertEquals("/a/b.txt", TabFilePath("/a/b.txt").rawValue)
        assertEquals("src/main/kotlin/Foo.kt", TabFilePath("src/main/kotlin/Foo.kt").rawValue)
    }

    @Test
    fun `同じ文字列なら等価である`() {
        assertEquals(TabFilePath("/a/b.txt"), TabFilePath("/a/b.txt"))
        assertEquals(
            TabFilePath("/a/b.txt").hashCode().toLong(),
            TabFilePath("/a/b.txt").hashCode().toLong(),
        )
    }

    @Test
    fun `異なる文字列は非等価である`() {
        assertFalse(TabFilePath("/a/b.txt") == TabFilePath("/a/c.txt"))
    }
}
