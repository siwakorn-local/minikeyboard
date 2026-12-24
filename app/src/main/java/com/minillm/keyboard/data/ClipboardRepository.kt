package com.minillm.keyboard.data

import android.content.Context
import org.json.JSONArray

/**
 * Persistent clipboard history (newest first) kept in private SharedPreferences.
 * Bounded in size so it never grows without limit. Users can disable history
 * collection in settings; the current clipboard item is always pasteable while
 * the keyboard is open.
 */
class ClipboardRepository(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val items = ArrayList<String>(MAX_ITEMS)

    init {
        load()
    }

    @Synchronized
    fun add(text: String) {
        val cleaned = text.replace("\u0000", "").trim()
        if (cleaned.isEmpty()) return
        val stored = if (cleaned.length > MAX_ITEM_LENGTH) cleaned.substring(0, MAX_ITEM_LENGTH) else cleaned
        items.remove(stored)
        items.add(0, stored)
        while (items.size > MAX_ITEMS) items.removeAt(items.size - 1)
        save()
    }

    @Synchronized
    fun snapshot(): List<String> = ArrayList(items)

    @Synchronized
    fun clear() {
        if (items.isEmpty()) return
        items.clear()
        save()
    }

    private fun load() {
        val raw = prefs.getString(KEY_ITEMS, null) ?: return
        try {
            val array = JSONArray(raw)
            for (i in 0 until array.length()) {
                val value = array.optString(i, "")
                if (value.isNotEmpty() && !items.contains(value)) items.add(value)
                if (items.size >= MAX_ITEMS) break
            }
        } catch (_: Throwable) {
            // Corrupt history is discarded silently.
        }
    }

    private fun save() {
        val array = JSONArray()
        for (item in items) array.put(item)
        prefs.edit().putString(KEY_ITEMS, array.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "minikeyboard_clipboard"
        private const val KEY_ITEMS = "items"
        const val MAX_ITEMS = 12
        const val MAX_ITEM_LENGTH = 8000
    }
}
