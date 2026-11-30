package com.example.noteflow.companion.util

/**
 * Pure aggregation for the 4x2 companion widget. Kept separate from RemoteViews
 * so today filtering, the 5-row cap and progress math can be unit-tested.
 */
data class CompanionTodoWidgetData(
    val visible: List<CompanionTodo>,
    val totalToday: Int,
    val completedToday: Int,
) {
    val progressPercent: Int
        get() = if (totalToday == 0) 0 else (completedToday * 100 / totalToday).coerceIn(0, 100)

    companion object {
        fun from(
            todos: List<CompanionTodo>,
            todayStart: Long,
            todayEnd: Long,
            limit: Int = 5,
        ): CompanionTodoWidgetData {
            val today = todos.filter { it.createdAt in todayStart until todayEnd }
            return CompanionTodoWidgetData(
                visible = today.take(limit),
                totalToday = today.size,
                completedToday = today.count { it.isCompleted },
            )
        }
    }
}
