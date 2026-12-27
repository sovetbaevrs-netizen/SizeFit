package com.interhost.sizefit.util

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.interhost.sizefit.model.RecentHistoryItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.sizeFitStore by preferencesDataStore(name = "sizefit_prefs")

class HistoryStore(private val context: Context) {

    private val keyTotalSaved = longPreferencesKey("total_saved_bytes")
    private val keyHistoryJson = stringPreferencesKey("history_json")
    private val keyLanguageCode = stringPreferencesKey("language_code")
    private val keyAdFreeUntilMs = longPreferencesKey("ad_free_until_ms")
    private val keyCompletedCount = intPreferencesKey("completed_tasks_count")
    private val keyReviewPrompted = booleanPreferencesKey("review_prompted")

    val totalSavedBytes: Flow<Long> = context.sizeFitStore.data.map { prefs ->
        prefs[keyTotalSaved] ?: 0L
    }

    val historyItems: Flow<List<RecentHistoryItem>> = context.sizeFitStore.data
        .map { prefs -> prefs[keyHistoryJson] ?: "[]" }
        .distinctUntilChanged()
        .map(::parseHistory)
        .flowOn(Dispatchers.Default)

    val languageCode: Flow<String> = context.sizeFitStore.data.map { prefs ->
        prefs[keyLanguageCode] ?: ""
    }

    val adFreeUntilMs: Flow<Long> = context.sizeFitStore.data.map { prefs ->
        prefs[keyAdFreeUntilMs] ?: 0L
    }

    val completedTasksCount: Flow<Int> = context.sizeFitStore.data.map { prefs ->
        prefs[keyCompletedCount] ?: 0
    }

    val reviewPrompted: Flow<Boolean> = context.sizeFitStore.data.map { prefs ->
        prefs[keyReviewPrompted] ?: false
    }

    suspend fun setLanguage(code: String) {
        context.sizeFitStore.edit { it[keyLanguageCode] = code }
    }

    suspend fun enableAdFreeFor24Hours() {
        val until = System.currentTimeMillis() + 24L * 60L * 60L * 1000L
        context.sizeFitStore.edit { it[keyAdFreeUntilMs] = until }
    }

    suspend fun markReviewPrompted() {
        context.sizeFitStore.edit { it[keyReviewPrompted] = true }
    }

    suspend fun recordResult(item: RecentHistoryItem) {
        val saved = (item.originalSizeBytes - item.finalSizeBytes).coerceAtLeast(0L)
        context.sizeFitStore.edit { prefs ->
            val currentTotal = prefs[keyTotalSaved] ?: 0L
            prefs[keyTotalSaved] = currentTotal + saved
            prefs[keyCompletedCount] = (prefs[keyCompletedCount] ?: 0) + 1

            val list = parseHistory(prefs[keyHistoryJson] ?: "[]").toMutableList()
            list.add(0, item)
            val trimmed = list.take(15)
            val array = JSONArray()
            trimmed.forEach {
                array.put(
                    JSONObject().apply {
                        put("fileName", it.fileName)
                        put("tool", it.tool)
                        put("originalSizeBytes", it.originalSizeBytes)
                        put("finalSizeBytes", it.finalSizeBytes)
                        put("timestampMs", it.timestampMs)
                    }
                )
            }
            prefs[keyHistoryJson] = array.toString()
        }
    }

    suspend fun clearHistory() {
        context.sizeFitStore.edit { prefs ->
            prefs[keyHistoryJson] = "[]"
        }
    }

    private fun parseHistory(json: String): List<RecentHistoryItem> {
        return try {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        RecentHistoryItem(
                            fileName = obj.optString("fileName"),
                            tool = obj.optString("tool"),
                            originalSizeBytes = obj.optLong("originalSizeBytes"),
                            finalSizeBytes = obj.optLong("finalSizeBytes"),
                            timestampMs = obj.optLong("timestampMs")
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}

