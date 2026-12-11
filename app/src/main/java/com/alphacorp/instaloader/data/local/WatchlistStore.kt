package com.alphacorp.instaloader.data.local

import android.content.Context
import com.alphacorp.instaloader.data.model.WatchedAccount
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

class WatchlistStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val lock = Any()

    fun getAll(): List<WatchedAccount> = synchronized(lock) {
        decode(preferences.getString(KEY_ACCOUNTS, "[]").orEmpty())
    }

    fun add(usernameInput: String): List<WatchedAccount> = synchronized(lock) {
        val username = normalizeUsername(usernameInput)
        require(USERNAME_PATTERN.matches(username)) {
            "Enter a valid Instagram username (letters, numbers, periods, underscores; max 30 characters)."
        }
        val current = getAll()
        require(current.none { it.username.equals(username, ignoreCase = true) }) {
            "This account is already in the list."
        }
        (current + WatchedAccount(username)).also(::save)
    }

    fun addAccounts(imported: List<WatchedAccount>): List<WatchedAccount> = synchronized(lock) {
        val merged = LinkedHashMap<String, WatchedAccount>()
        getAll().forEach { merged[it.username] = it }
        imported.forEach { incoming ->
            val username = normalizeUsername(incoming.username)
            if (!USERNAME_PATTERN.matches(username)) return@forEach
            val previous = merged[username]
            merged[username] = if (previous == null) {
                incoming.copy(username = username, enabled = true)
            } else {
                previous.copy(
                    userId = previous.userId ?: incoming.userId,
                    fullName = incoming.fullName?.takeIf { it.isNotBlank() } ?: previous.fullName,
                    profilePictureUrl = incoming.profilePictureUrl?.takeIf { it.isNotBlank() } ?: previous.profilePictureUrl,
                    isPrivate = incoming.isPrivate ?: previous.isPrivate,
                )
            }
        }
        merged.values.toList().also(::save)
    }

    fun setEnabled(username: String, enabled: Boolean): List<WatchedAccount> =
        synchronized(lock) {
            getAll().map { account ->
                if (account.username == username) account.copy(enabled = enabled) else account
            }.also(::save)
        }

    fun remove(username: String): List<WatchedAccount> = synchronized(lock) {
        getAll().filterNot { it.username == username }.also(::save)
    }

    fun updateUserIds(ids: Map<String, String>): List<WatchedAccount> = synchronized(lock) {
        if (ids.isEmpty()) return@synchronized getAll()
        val normalized = ids.mapKeys { normalizeUsername(it.key) }
        getAll().map { account ->
            val userId = normalized[account.username]
            if (userId.isNullOrBlank() || account.userId == userId) account
            else account.copy(userId = userId)
        }.also(::save)
    }

    fun updateScanResult(username: String, newStories: Int, error: String?): List<WatchedAccount> =
        synchronized(lock) {
            val now = System.currentTimeMillis()
            val safeError = error?.takeIf { it.isNotBlank() }?.take(800)
            getAll().map { account ->
                if (account.username != normalizeUsername(username)) account
                else account.copy(
                    lastScanAt = now,
                    lastSuccessAt = if (safeError == null) now else account.lastSuccessAt,
                    storyCount = account.storyCount + newStories.coerceAtLeast(0),
                    lastError = safeError,
                )
            }.also(::save)
        }

    private fun save(accounts: List<WatchedAccount>) {
        val json = JSONArray()
        accounts.forEach { account ->
            json.put(
                JSONObject()
                    .put("username", account.username)
                    .put("enabled", account.enabled)
                    .put("user_id", account.userId ?: JSONObject.NULL)
                    .put("full_name", account.fullName ?: JSONObject.NULL)
                    .put("profile_picture_url", account.profilePictureUrl ?: JSONObject.NULL)
                    .put("is_private", account.isPrivate ?: JSONObject.NULL)
                    .put("last_scan_at", account.lastScanAt ?: JSONObject.NULL)
                    .put("last_success_at", account.lastSuccessAt ?: JSONObject.NULL)
                    .put("story_count", account.storyCount)
                    .put("last_error", account.lastError ?: JSONObject.NULL),
            )
        }
        check(preferences.edit().putString(KEY_ACCOUNTS, json.toString()).commit()) {
            "Could not save the account list."
        }
    }

    private fun decode(raw: String): List<WatchedAccount> = runCatching {
        val json = JSONArray(raw)
        buildList<WatchedAccount> {
            for (index in 0 until json.length()) {
                val item = json.optJSONObject(index) ?: continue
                val username = normalizeUsername(item.optString("username"))
                if (USERNAME_PATTERN.matches(username) && none { it.username == username }) {
                    add(
                        WatchedAccount(
                            username = username,
                            enabled = item.optBoolean("enabled", true),
                            userId = item.optString("user_id").takeIf { it.isNotBlank() && it != "null" },
                            fullName = item.optString("full_name").takeIf { it.isNotBlank() && it != "null" },
                            profilePictureUrl = item.optString("profile_picture_url").takeIf { it.isNotBlank() && it != "null" },
                            isPrivate = if (item.has("is_private") && !item.isNull("is_private")) item.optBoolean("is_private") else null,
                            lastScanAt = item.optLong("last_scan_at").takeIf { it > 0 },
                            lastSuccessAt = item.optLong("last_success_at").takeIf { it > 0 },
                            storyCount = item.optInt("story_count", 0).coerceAtLeast(0),
                            lastError = item.optString("last_error").takeIf { it.isNotBlank() && it != "null" },
                        ),
                    )
                }
            }
        }
    }.getOrDefault(emptyList())

    private fun normalizeUsername(value: String): String =
        value.trim().removePrefix("@").lowercase(Locale.ROOT)

    private companion object {
        const val PREFS_NAME = "insdrv_watchlist"
        const val KEY_ACCOUNTS = "accounts"
        val USERNAME_PATTERN = Regex("^[a-z0-9._]{1,30}$")
    }
}
