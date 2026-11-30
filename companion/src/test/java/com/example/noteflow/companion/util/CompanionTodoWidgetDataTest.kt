package com.example.noteflow.companion.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CompanionTodoWidgetDataTest {

    private fun todo(
        id: Long,
        createdAt: Long,
        completed: Boolean = false,
    ) = CompanionTodo(
        id = id,
        title = "Todo $id",
        content = "",
        createdAt = createdAt,
        isCompleted = completed,
        priority = "MEDIUM",
    )

    @Test
    fun emptyDay_hasZeroCountsAndProgress() {
        val data = CompanionTodoWidgetData.from(emptyList(), todayStart = 1_000, todayEnd = 2_000)

        assertEquals(0, data.totalToday)
        assertEquals(0, data.completedToday)
        assertEquals(0, data.progressPercent)
        assertTrue(data.visible.isEmpty())
    }

    @Test
    fun countsAllTodayButOnlyExposesFiveRows() {
        val todos = (1L..7L).map { id ->
            todo(id = id, createdAt = 1_500, completed = id <= 3)
        }

        val data = CompanionTodoWidgetData.from(todos, todayStart = 1_000, todayEnd = 2_000)

        assertEquals(7, data.totalToday)
        assertEquals(3, data.completedToday)
        assertEquals(42, data.progressPercent)
        assertEquals(5, data.visible.size)
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L), data.visible.map { it.id })
    }

    @Test
    fun ignoresTodosOutsideTodayAndRoundsProgressDown() {
        val todos = listOf(
            todo(1, createdAt = 500, completed = true),
            todo(2, createdAt = 1_000, completed = true),
            todo(3, createdAt = 1_999, completed = false),
            todo(4, createdAt = 2_000, completed = true),
        )

        val data = CompanionTodoWidgetData.from(todos, todayStart = 1_000, todayEnd = 2_000)

        assertEquals(2, data.totalToday)
        assertEquals(1, data.completedToday)
        assertEquals(50, data.progressPercent)
        assertEquals(listOf(2L, 3L), data.visible.map { it.id })
    }

    @Test
    fun allCompleted_reportsFullProgress() {
        val todos = (1L..3L).map { id ->
            todo(id = id, createdAt = 1_500, completed = true)
        }

        val data = CompanionTodoWidgetData.from(todos, todayStart = 1_000, todayEnd = 2_000)

        assertEquals(3, data.totalToday)
        assertEquals(3, data.completedToday)
        assertEquals(100, data.progressPercent)
    }
}
