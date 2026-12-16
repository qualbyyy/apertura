package dev.qualbyy.drdlauncher.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class NoteEntry(
    val id: String = UUID.randomUUID().toString().take(8),
    val title: String,
    val body: String,
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("body", body)
        put("updatedAtMs", updatedAtMs)
    }

    companion object {
        fun fromJson(obj: JSONObject): NoteEntry = NoteEntry(
            id = obj.optString("id", UUID.randomUUID().toString().take(8)),
            title = obj.optString("title", ""),
            body = obj.optString("body", ""),
            updatedAtMs = obj.optLong("updatedAtMs", System.currentTimeMillis())
        )
    }
}

/**
 * Local JSON store for Apertura's built-in Notes module (`filesDir/notes.json`).
 */
class NotesStore(context: Context) {
    private val file = File(context.applicationContext.filesDir, "notes.json")

    fun loadAll(): List<NoteEntry> {
        if (!file.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(file.readText())
            List(arr.length()) { i -> NoteEntry.fromJson(arr.getJSONObject(i)) }
                .sortedByDescending { it.updatedAtMs }
        }.getOrDefault(emptyList())
    }

    fun saveAll(notes: List<NoteEntry>) {
        val arr = JSONArray().apply { notes.forEach { put(it.toJson()) } }
        runCatching { file.writeText(arr.toString(2)) }
    }

    fun upsert(note: NoteEntry): List<NoteEntry> {
        val current = loadAll().toMutableList()
        val idx = current.indexOfFirst { it.id == note.id }
        val updated = note.copy(updatedAtMs = System.currentTimeMillis())
        if (idx >= 0) current[idx] = updated else current.add(0, updated)
        val sorted = current.sortedByDescending { it.updatedAtMs }
        saveAll(sorted)
        return sorted
    }

    fun delete(id: String): List<NoteEntry> {
        val next = loadAll().filterNot { it.id == id }
        saveAll(next)
        return next
    }
}
