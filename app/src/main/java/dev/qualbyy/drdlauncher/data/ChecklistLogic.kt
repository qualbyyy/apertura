package dev.qualbyy.drdlauncher.data

/**
 * Pure-Kotlin checklist parser/serializer stored inside WidgetItem.body.
 * Format: one task per line, prefixed with "[ ] " (pending) or "[x] " (done).
 */
data class ChecklistItem(
    val text: String,
    val done: Boolean = false
)

object ChecklistLogic {
    fun parse(body: String): List<ChecklistItem> {
        if (body.isBlank()) return emptyList()
        return body.lines().mapNotNull { raw ->
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return@mapNotNull null
            when {
                trimmed.startsWith("[x] ", ignoreCase = true) ->
                    ChecklistItem(trimmed.substring(4).trim(), done = true)
                trimmed.startsWith("[x]", ignoreCase = true) ->
                    ChecklistItem(trimmed.substring(3).trim(), done = true)
                trimmed.startsWith("[ ] ") ->
                    ChecklistItem(trimmed.substring(4).trim(), done = false)
                trimmed.startsWith("[] ") ->
                    ChecklistItem(trimmed.substring(3).trim(), done = false)
                trimmed.startsWith("- [x] ", ignoreCase = true) ->
                    ChecklistItem(trimmed.substring(6).trim(), done = true)
                trimmed.startsWith("- [ ] ") ->
                    ChecklistItem(trimmed.substring(6).trim(), done = false)
                else -> ChecklistItem(trimmed, done = false)
            }.takeIf { it.text.isNotEmpty() }
        }
    }

    fun serialize(items: List<ChecklistItem>): String =
        items.filter { it.text.isNotBlank() }
            .joinToString("\n") { item ->
                val mark = if (item.done) "[x]" else "[ ]"
                "$mark ${item.text.trim()}"
            }

    fun toggleAt(body: String, index: Int): String {
        val items = parse(body).toMutableList()
        if (index !in items.indices) return body
        val cur = items[index]
        items[index] = cur.copy(done = !cur.done)
        return serialize(items)
    }

    fun addItem(body: String, text: String): String {
        val clean = text.trim()
        if (clean.isEmpty()) return body
        val items = parse(body).toMutableList()
        items.add(ChecklistItem(clean, done = false))
        return serialize(items)
    }

    fun removeAt(body: String, index: Int): String {
        val items = parse(body).toMutableList()
        if (index !in items.indices) return body
        items.removeAt(index)
        return serialize(items)
    }

    fun clearCompleted(body: String): String {
        val remaining = parse(body).filterNot { it.done }
        return serialize(remaining)
    }
}
