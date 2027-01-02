package com.github.naoyukik.idecontrolmcp.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class ProjectBoundBoundaryContractTest {

    @Test
    fun `IdeProjectCloser は対象プロジェクトを引数で受け取らない`() {
        var closed = false
        val closer =
            object : IdeProjectCloser {
                override fun close(): ProjectCloseOutcome {
                    closed = true
                    return ProjectCloseOutcome.Closed
                }
            }

        assertEquals(ProjectCloseOutcome.Closed, closer.close())
        assertEquals(true, closed)
    }

    @Test
    fun `IdeTabPinner は対象プロジェクトを引数で受け取らない`() {
        var requested: TabFilePath? = null
        var requestedPin: Boolean? = null
        val pinner =
            object : IdeTabPinner {
                override fun pin(
                    filePath: TabFilePath,
                    pinned: Boolean,
                ): TabPinOutcome {
                    requested = filePath
                    requestedPin = pinned
                    return TabPinOutcome.Pinned(filePath.toString(), pinned)
                }
            }

        val outcome = pinner.pin(TabFilePath("src/Main.kt"), true)

        assertEquals(TabFilePath("src/Main.kt"), requested)
        assertEquals(true, requestedPin)
        assertEquals(TabPinOutcome.Pinned("src/Main.kt", true), outcome)
    }
}
