package com.alphacorp.instaloader.data.python

import com.alphacorp.instaloader.data.model.CollectedStory
import com.alphacorp.instaloader.data.model.WatchedAccount
import com.alphacorp.instaloader.data.model.StoryCollectionResult
import com.alphacorp.instaloader.data.model.FolloweeFetchResult
import com.alphacorp.instaloader.data.model.DownloadOptions
import com.alphacorp.instaloader.data.model.DownloadProgress
import com.alphacorp.instaloader.data.model.DownloadTargetType
import com.alphacorp.instaloader.data.model.InstagramSession
import com.chaquo.python.PyObject
import com.chaquo.python.Python
import org.json.JSONArray
import org.json.JSONObject

class PythonBridge {

    private val python by lazy { Python.getInstance() }
    private val module by lazy { python.getModule("bridge") }
    private val builtins by lazy { python.getModule("builtins") }

    fun downloadWithOptions(
        targetType: DownloadTargetType,
        targetValue: String,
        options: DownloadOptions,
        baseDir: String,
        session: InstagramSession?,
        onProgress: (DownloadProgress) -> Unit,
    ) {
        val callback = onProgress.toPythonCallback()
        module.callAttr(
            "download_with_options",
            targetType.pythonValue,
            targetValue,
            options.toPyDict(baseDir, session),
            callback,
        )
    }


    fun collectStories(
        accounts: List<WatchedAccount>,
        knownMediaIds: Set<String>,
        baseDirectory: String,
        session: InstagramSession,
    ): StoryCollectionResult {
        val entries = arrayOf(
            arrayOf<Any>("quiet", true),
            arrayOf<Any>("download_pictures", true),
            arrayOf<Any>("download_videos", true),
            arrayOf<Any>("download_video_thumbnails", false),
            arrayOf<Any>("session_username", session.username),
            arrayOf<Any>("session_cookies_json", session.cookiesJson),
            arrayOf<Any>("session_user_agent", session.userAgent),
        )
        val options = builtins.callAttr("dict", entries)
        val accountPayload = JSONArray().apply {
            accounts.forEach { account ->
                put(
                    JSONObject()
                        .put("username", account.username)
                        .put("user_id", account.userId ?: JSONObject.NULL),
                )
            }
        }
        val response = module.callAttr(
            "collect_stories",
            accountPayload.toString(),
            JSONArray(knownMediaIds.toList()).toString(),
            baseDirectory,
            options,
        ).toString()
        val payload = JSONObject(response)
        val items = payload.optJSONArray("items") ?: JSONArray()
        val stories = buildList {
            for (index in 0 until items.length()) {
                val item = items.optJSONObject(index) ?: continue
                add(
                    CollectedStory(
                        mediaId = item.getString("media_id"),
                        username = item.getString("username"),
                        ownerId = item.getString("owner_id"),
                        publishedAt = item.getLong("published_at"),
                        mediaType = item.getString("media_type"),
                        localPath = item.getString("local_path"),
                        sha256 = item.getString("sha256"),
                    ),
                )
            }
        }
        val errors = buildList {
            val array = payload.optJSONArray("errors") ?: JSONArray()
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                add("@${item.optString("username", "unknown")}: ${item.optString("error", "unknown error")}")
            }
        }
        val resolvedIds = buildMap {
            val resolved = payload.optJSONObject("resolved_accounts") ?: JSONObject()
            val keys = resolved.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val value = resolved.optString(key)
                if (key.isNotBlank() && value.isNotBlank()) put(key, value)
            }
        }
        return StoryCollectionResult(
            stories = stories,
            errors = errors,
            resolvedAccountIds = resolvedIds,
            rateLimited = payload.optBoolean("rate_limited", false),
        )
    }

    fun fetchFollowees(session: InstagramSession, limit: Int = 300): FolloweeFetchResult {
        val options = builtins.callAttr(
            "dict",
            arrayOf(
                arrayOf<Any>("quiet", true),
                arrayOf<Any>("session_username", session.username),
                arrayOf<Any>("session_cookies_json", session.cookiesJson),
                arrayOf<Any>("session_user_agent", session.userAgent),
            ),
        )
        val response = module.callAttr(
            "fetch_followees",
            session.username,
            options,
            limit.coerceIn(1, 1000),
        ).toString()
        val payload = JSONObject(response)
        val rows = payload.optJSONArray("accounts") ?: JSONArray()
        val accounts = buildList {
            for (index in 0 until rows.length()) {
                val item = rows.optJSONObject(index) ?: continue
                val username = item.optString("username").trim()
                if (username.isBlank()) continue
                add(
                    WatchedAccount(
                        username = username,
                        userId = item.optString("user_id").takeIf { it.isNotBlank() && it != "null" },
                        fullName = item.optString("full_name").takeIf { it.isNotBlank() && it != "null" },
                        profilePictureUrl = item.optString("profile_picture_url").takeIf { it.isNotBlank() && it != "null" },
                        isPrivate = if (item.has("is_private")) item.optBoolean("is_private") else null,
                    ),
                )
            }
        }
        return FolloweeFetchResult(accounts, payload.optBoolean("truncated", false))
    }

    fun getPostCount(username: String, options: DownloadOptions, session: InstagramSession?): Int {
        return module.callAttr("get_post_count", username, options.toPyDict("", session))
            .toInt()
    }

    fun verifyBrowserSession(cookieHeader: String, userAgent: String): InstagramSession {
        val response = module.callAttr("verify_browser_session", cookieHeader, userAgent).toString()
        return parseSessionResponse(response, userAgent)
    }

    fun legacySessionJson(username: String, sessionFile: String): InstagramSession {
        val response = module.callAttr("legacy_session_json", username, sessionFile).toString()
        return parseSessionResponse(response, userAgent = "")
    }

    fun cancelDownload() {
        module.callAttr("cancel_download")
    }

    private fun ((DownloadProgress) -> Unit).toPythonCallback(): ProgressCallback =
        ProgressCallback { phase, total, completed, failed, skipped, remaining, current, message,
                           transferFile, transferCompletedBytes, transferTotalBytes, downloadedFilePath ->
            this(
                DownloadProgress(
                    phase = phase,
                    total = total.toIntOrNull(),
                    completed = completed.toIntOrNull() ?: 0,
                    failed = failed.toIntOrNull() ?: 0,
                    skipped = skipped.toIntOrNull() ?: 0,
                    remaining = remaining.toIntOrNull(),
                    current = current,
                    message = message,
                    transferFile = transferFile,
                    transferCompletedBytes = transferCompletedBytes.toLongOrNull(),
                    transferTotalBytes = transferTotalBytes.toLongOrNull(),
                    downloadedFilePath = downloadedFilePath,
                ),
            )
        }

    private fun DownloadOptions.toPyDict(
        baseDir: String,
        session: InstagramSession?,
    ): PyObject {
        val entries = buildList<Pair<String, Any>> {
            add("quiet" to quiet)
            add("download_pictures" to downloadPictures)
            add("download_videos" to downloadVideos)
            add("download_video_thumbnails" to downloadVideoThumbnails)
            add("download_geotags" to downloadGeotags)
            add("download_comments" to downloadComments)
            add("save_metadata" to saveMetadata)
            add("compress_json" to compressJson)
            add("save_captions" to saveCaptions)
            add("post_metadata_txt_pattern" to postMetadataTxtPattern)
            add("storyitem_metadata_txt_pattern" to storyitemMetadataTxtPattern)
            add("profile_pic" to profilePic)
            add("posts" to posts)
            add("tagged" to tagged)
            add("igtv" to igtv)
            add("highlights" to highlights)
            add("stories" to stories)
            add("reels" to reels)
            add("fast_update" to fastUpdate)
            maxCount?.let { add("max_count" to it) }
            if (postFilter.isNotBlank()) add("post_filter" to postFilter)
            if (storyitemFilter.isNotBlank()) add("storyitem_filter" to storyitemFilter)
            if (dirnamePattern.isNotBlank()) add("dirname_pattern" to dirnamePattern)
            if (filenamePattern.isNotBlank()) add("filename_pattern" to filenamePattern)
            if (titlePattern.isNotBlank()) add("title_pattern" to titlePattern)
            add("sanitize_paths" to sanitizePaths)
            if (userAgent.isNotBlank()) add("user_agent" to userAgent)
            add("max_connection_attempts" to maxConnectionAttempts)
            add("request_timeout" to requestTimeout.toFloat())
            add("iphone_support" to iphoneSupport)
            add("enable_resume" to enableResume)
            add("resume_prefix" to resumePrefix)
            add("check_resume_bbd" to checkResumeBbd)
            if (slide.isNotBlank()) add("slide" to slide)
            add("base_dir" to baseDir)
            session?.let {
                add("session_username" to it.username)
                add("session_cookies_json" to it.cookiesJson)
                add("session_user_agent" to it.userAgent)
            }
        }
        val pairs: Array<Array<Any>> = entries
            .map { (key, value) -> arrayOf<Any>(key, value) }
            .toTypedArray()

        return builtins.callAttr("dict", pairs)
    }

    private fun parseSessionResponse(response: String, userAgent: String): InstagramSession = try {
        val envelope = JSONObject(response)
        val cookies = envelope.getJSONObject("cookies")
        val username = envelope.getString("username")
        if (username.isBlank() || cookies.optString("sessionid").isBlank()) {
            throw IllegalArgumentException("Incomplete session response")
        }
        InstagramSession(
            username = username,
            cookiesJson = cookies.toString(),
            userAgent = userAgent,
        )
    } catch (_: Exception) {
        throw IllegalStateException("Instagram returned an incomplete session response. Try signing in again.")
    }
}
