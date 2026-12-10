package com.alphacorp.instaloader.data.local

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class OperationEvent(
    val timestamp: Long,
    val operation: String,
    val status: String,
    val details: String,
)

object OperationLogStore {
    private const val PREFS_NAME = "insdrv_operation_log"
    private const val KEY_EVENTS = "events"
    private const val MAX_EVENTS = 160
    private val lock = Any()

    fun record(context: Context, operation: String, status: String, details: String = "") {
        synchronized(lock) {
            val preferences = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val previous = runCatching { JSONArray(preferences.getString(KEY_EVENTS, "[]")) }
                .getOrDefault(JSONArray())
            val updated = JSONArray().put(
                JSONObject()
                    .put("timestamp", System.currentTimeMillis())
                    .put("operation", operation.take(80))
                    .put("status", status.take(80))
                    .put("details", details.take(1400)),
            )
            for (index in 0 until minOf(previous.length(), MAX_EVENTS - 1)) {
                previous.optJSONObject(index)?.let(updated::put)
            }
            preferences.edit().putString(KEY_EVENTS, updated.toString()).commit()
        }
    }

    fun getAll(context: Context, retentionDays: Int = 30): List<OperationEvent> = synchronized(lock) {
        val raw = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_EVENTS, "[]")
        val cutoff = System.currentTimeMillis() - retentionDays.coerceIn(7, 30) * 24L * 60L * 60L * 1000L
        runCatching {
            val json = JSONArray(raw)
            buildList {
                for (index in 0 until json.length()) {
                    val item = json.optJSONObject(index) ?: continue
                    val timestamp = item.optLong("timestamp")
                    if (timestamp < cutoff) continue
                    add(
                        OperationEvent(
                            timestamp = timestamp,
                            operation = item.optString("operation"),
                            status = item.optString("status"),
                            details = item.optString("details"),
                        ),
                    )
                }
            }.sortedByDescending(OperationEvent::timestamp)
        }.getOrDefault(emptyList())
    }
}
