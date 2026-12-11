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
                OperationLogStore.record(
                    context,
                    context.getString(R.string.activity_story_scan),
                    context.getString(R.string.activity_skipped),
                    context.getString(R.string.activity_no_enabled_accounts),
                )
                return@withContext Result.success(Data.Builder().putInt("collected_count", 0).build())
            }

            OperationLogStore.record(
                context,
                context.getString(R.string.activity_story_scan),
                context.getString(R.string.activity_started),
                context.getString(R.string.activity_accounts_count, accounts.size),
            )

            val downloadRepository = AppModule.downloadRepository(context)
            val sessionRepository = AppModule.sessionRepository(context)
            val session = sessionRepository.currentSession(downloadRepository.sessionDirectory().absolutePath)
            if (session == null) {
                val message = context.getString(R.string.activity_login_required)
                OperationLogStore.record(
                    context,
                    context.getString(R.string.activity_story_scan),
                    context.getString(R.string.activity_failed),
                    message,
                )
                return@withContext Result.failure(Data.Builder().putString("error", message).build())
            }

            val ledger = StoryLedger(context)
            val python = PythonBridge()
            val stagingDirectory = File(context.cacheDir, "story-staging").absolutePath
            var collectedCount = 0
            var errorCount = 0
            var rateLimited = false
            val errors = mutableListOf<String>()

            for (account in accounts) {
                try {
                    val collected = python.collectStories(
                        accounts = listOf(account),
                        knownMediaIds = ledger.knownStoryKeys(),
                        baseDirectory = stagingDirectory,
                        session = session,
                    )
                    watchlist.updateUserIds(collected.resolvedAccountIds)
                    ledger.save(collected.stories)
                    collectedCount += collected.stories.size

                    val accountError = collected.errors.joinToString("; ").takeIf { it.isNotBlank() }
                    watchlist.updateScanResult(account.username, collected.stories.size, accountError)

                    if (accountError == null) {
                        OperationLogStore.record(
                            context,
                            context.getString(R.string.activity_story_scan),
                            context.getString(R.string.activity_completed),
                            context.getString(
                                R.string.activity_account_scan_summary,
                                account.username,
                                collected.stories.size,
                            ),
                        )
                    } else {
                        errorCount += 1
                        errors += "@${account.username}: $accountError"
                        OperationLogStore.record(
                            context,
                            context.getString(R.string.activity_story_scan),
                            context.getString(R.string.activity_partial),
                            "@${account.username}: $accountError",
                        )
                    }

                    if (collected.rateLimited) {
                        rateLimited = true
                        break
                    }
                } catch (error: Exception) {
                    val detail = error.message ?: error.javaClass.simpleName
                    watchlist.updateScanResult(account.username, 0, detail)
                    errorCount += 1
                    errors += "@${account.username}: $detail"
                    OperationLogStore.record(
                        context,
                        context.getString(R.string.activity_story_scan),
                        context.getString(R.string.activity_failed),
                        "@${account.username}: $detail",
                    )
                    val limited = detail.contains("429") ||
                        detail.contains("Too Many Requests", true) ||
                        detail.contains("rate limit", true) ||
                        detail.contains("temporarily limited", true)
                    if (limited) {
                        rateLimited = true
                        break
                    }
                }
            }

            val details = context.getString(
                R.string.activity_scan_summary,
                accounts.size,
                collectedCount,
                errorCount,
                ledger.count(),
            ) + if (errors.isEmpty()) "" else "\n" + errors.joinToString("\n").take(1200)

            OperationLogStore.record(
                context,
                context.getString(R.string.activity_story_scan),
                when {
                    rateLimited -> context.getString(R.string.activity_failed)
                    errorCount > 0 -> context.getString(R.string.activity_partial)
                    else -> context.getString(R.string.activity_completed)
                },
                details,
            )

            val resultData = Data.Builder()
                .putInt("collected_count", collectedCount)
                .putInt("ledger_count", ledger.count())
                .putInt("error_count", errorCount)
                .putBoolean("rate_limited", rateLimited)
                .putStringArray("account_errors", errors.toTypedArray())
                .build()

            if (rateLimited) Result.failure(resultData) else Result.success(resultData)
        }
    }
}

internal object StoryScanGuard {
    val mutex = Mutex()
}
