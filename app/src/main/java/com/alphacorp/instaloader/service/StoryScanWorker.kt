package com.alphacorp.instaloader.service

import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.WorkerParameters
import com.alphacorp.instaloader.R
import com.alphacorp.instaloader.data.local.OperationLogStore
import com.alphacorp.instaloader.data.local.StoryLedger
import com.alphacorp.instaloader.data.local.WatchlistStore
import com.alphacorp.instaloader.data.python.PythonBridge
import com.alphacorp.instaloader.di.AppModule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

class StoryScanWorker(
    appContext: android.content.Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = StoryScanGuard.mutex.withLock {
        withContext(Dispatchers.IO) {
            val context = applicationContext
            val watchlist = WatchlistStore(context)
            val accounts = watchlist.getAll().filter { it.enabled }
            if (accounts.isEmpty()) {
                OperationLogStore.record(context, context.getString(R.string.activity_story_scan),
                    context.getString(R.string.activity_skipped), context.getString(R.string.activity_no_enabled_accounts))
                return@withContext Result.success(Data.Builder().putInt("collected_count", 0).build())
            }
            OperationLogStore.record(context, context.getString(R.string.activity_story_scan),
                context.getString(R.string.activity_started),
                context.getString(R.string.activity_accounts_count, accounts.size))

            val downloadRepository = AppModule.downloadRepository(context)
            val sessionRepository = AppModule.sessionRepository(context)
            val session = sessionRepository.currentSession(downloadRepository.sessionDirectory().absolutePath)
            if (session == null) {
                val message = context.getString(R.string.activity_login_required)
                OperationLogStore.record(context, context.getString(R.string.activity_story_scan),
                    context.getString(R.string.activity_failed), message)
                return@withContext Result.failure(Data.Builder().putString("error", message).build())
            }

            val ledger = StoryLedger(context)
            try {
                val collected = PythonBridge().collectStories(
                    accounts = accounts,
                    knownMediaIds = ledger.knownStoryKeys(),
                    baseDirectory = File(context.cacheDir, "story-staging").absolutePath,
                    session = session,
                )
                watchlist.updateUserIds(collected.resolvedAccountIds)
                ledger.save(collected.stories)
                collected.errors.forEach { error ->
                    OperationLogStore.record(context, context.getString(R.string.activity_story_scan),
                        context.getString(R.string.activity_partial), error)
                }
                if (collected.rateLimited) {
                    val detail = collected.errors.joinToString("; ").ifBlank {
                        "Instagram temporarily limited story requests."
                    }
                    OperationLogStore.record(
                        context,
                        context.getString(R.string.activity_story_scan),
                        context.getString(R.string.activity_failed),
                        detail,
                    )
                    return@withContext Result.failure(
                        Data.Builder().putString("error", detail).build(),
                    )
                }
                val details = context.getString(
                    R.string.activity_scan_summary,
                    accounts.size, collected.stories.size, collected.errors.size, ledger.count(),
                )
                OperationLogStore.record(
                    context,
                    context.getString(R.string.activity_story_scan),
                    if (collected.errors.isEmpty()) context.getString(R.string.activity_completed)
                    else context.getString(R.string.activity_partial),
                    details,
                )
                Result.success(
                    Data.Builder()
                        .putInt("collected_count", collected.stories.size)
                        .putInt("ledger_count", ledger.count())
                        .putStringArray("account_errors", collected.errors.toTypedArray())
                        .build(),
                )
            } catch (error: Exception) {
                val detail = error.message ?: error.javaClass.simpleName
                val limited = detail.contains("429") ||
                    detail.contains("Too Many Requests", true) ||
                    detail.contains("rate limit", true)
                OperationLogStore.record(context, context.getString(R.string.activity_story_scan),
                    context.getString(R.string.activity_failed), detail)
                if (!limited && runAttemptCount < 3) Result.retry()
                else Result.failure(Data.Builder().putString("error", detail).build())
            }
        }
    }
}

internal object StoryScanGuard {
    val mutex = Mutex()
}
