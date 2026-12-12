package com.aira.assistant.memory

import com.aira.assistant.security.SecureStore
import org.json.JSONArray
import org.json.JSONObject

data class MemoryItem(val id: Long, val text: String)
data class StoredMessage(val text: String, val fromUser: Boolean)

/**
 * Local persistent memory (encrypted): things the user asked AIRA to remember,
 * plus recent conversation history. Everything here can be viewed, edited and
 * deleted from Settings.
 */
class MemoryStore(private val store: SecureStore) {

    fun memories(): List<MemoryItem> {
        val arr = parse(store.getString(KEY_MEMORIES))
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            MemoryItem(o.getLong("id"), o.getString("text"))
        }
    }

    fun add(text: String): MemoryItem {
        val item = MemoryItem(System.currentTimeMillis(), text.trim())
        saveMemories(memories() + item)
        return item
    }

    fun update(id: Long, text: String) {
        saveMemories(memories().map { if (it.id == id) it.copy(text = text.trim()) else it })
    }

    fun delete(id: Long) {
        saveMemories(memories().filterNot { it.id == id })
    }

    fun history(): List<StoredMessage> {
        val arr = parse(store.getString(KEY_HISTORY))
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            StoredMessage(o.getString("t"), o.getBoolean("u"))
        }
    }

    fun saveHistory(messages: List<StoredMessage>) {
        val arr = JSONArray()
        messages.takeLast(MAX_HISTORY).forEach {
            arr.put(JSONObject().put("t", it.text).put("u", it.fromUser))
        }
        store.putString(KEY_HISTORY, arr.toString())
    }

    fun clearHistory() = store.remove(KEY_HISTORY)

    private fun saveMemories(items: List<MemoryItem>) {
        val arr = JSONArray()
        items.forEach { arr.put(JSONObject().put("id", it.id).put("text", it.text)) }
        store.putString(KEY_MEMORIES, arr.toString())
    }

    private fun parse(s: String): JSONArray = try {
        if (s.isBlank()) JSONArray() else JSONArray(s)
    } catch (e: Exception) {
        JSONArray()
    }

    private companion object {
        const val KEY_MEMORIES = "memories"
        const val KEY_HISTORY = "history"
        const val MAX_HISTORY = 50
    }
}
