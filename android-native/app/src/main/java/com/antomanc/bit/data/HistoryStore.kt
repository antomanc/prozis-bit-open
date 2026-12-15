package com.antomanc.bit.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.historyDataStore by preferencesDataStore(name = "bit_history")

class HistoryStore(private val context: Context) {
    private val key = stringPreferencesKey("entries_v1")

    val entries: Flow<List<HistoryEntry>> = context.historyDataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { preferences -> decode(preferences[key]) }

    suspend fun add(entry: HistoryEntry) {
        context.historyDataStore.edit { preferences ->
            val current = decode(preferences[key])
            val next = (listOf(entry) + current.filterNot { it.id == entry.id })
                .sortedByDescending { it.timestamp }
                .take(MAX_ENTRIES)
            preferences[key] = encode(next)
        }
    }

    suspend fun remove(id: Long) {
        context.historyDataStore.edit { preferences ->
            val next = decode(preferences[key]).filterNot { it.id == id }
            preferences[key] = encode(next)
        }
    }

    suspend fun clear() {
        context.historyDataStore.edit { preferences -> preferences.remove(key) }
    }

    private fun decode(raw: String?): List<HistoryEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val source = runCatching {
                        SaveSource.valueOf(item.optString("source"))
                    }.getOrDefault(SaveSource.Manual)
                    add(
                        HistoryEntry(
                            id = item.optLong("id"),
                            grams = item.optInt("grams"),
                            timestamp = item.optLong("timestamp"),
                            source = source,
                        ),
                    )
                }
            }.sortedByDescending { it.timestamp }
        }.getOrDefault(emptyList())
    }

    private fun encode(entries: List<HistoryEntry>): String {
        val array = JSONArray()
        entries.forEach { entry ->
            array.put(
                JSONObject()
                    .put("id", entry.id)
                    .put("grams", entry.grams)
                    .put("timestamp", entry.timestamp)
                    .put("source", entry.source.name),
            )
        }
        return array.toString()
    }

    private companion object {
        const val MAX_ENTRIES = 500
    }
}
