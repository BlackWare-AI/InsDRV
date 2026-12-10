package com.alphacorp.instaloader.service

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.WorkerParameters
import com.alphacorp.instaloader.data.local.StoryLedger
import com.alphacorp.instaloader.data.local.WatchlistStore
import com.alphacorp.instaloader.data.python.PythonBridge
import com.alphacorp.instaloader.di.AppModule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

class StoryScanWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = StoryScanGuard.mutex.withLock {
        withContext(Dispatchers.IO) {
        val accounts = WatchlistStore(applicationContext)
            .getAll()
            .filter { it.enabled }
            .map { it.username }

        if (accounts.isEmpty()) {
            return@withContext Result.success(
                Data.Builder().putInt("collected_count", 0).build(),
            )
        }

        val downloadRepository = AppModule.downloadRepository(applicationContext)
        val sessionRepository = AppModule.sessionRepository(applicationContext)
        val sessionDirectory = downloadRepository.sessionDirectory().absolutePath
        val session = sessionRepository.currentSession(sessionDirectory)
            ?: return@withContext Result.failure(
                Data.Builder()
                    .putString("error", "Instagram login is required. Open Login and verify your session.")
                    .build(),
            )

        val ledger = StoryLedger(applicationContext)
        val stagingDirectory = File(applicationContext.cacheDir, "story-staging")
        val bridge = PythonBridge()

        try {
            val collected = bridge.collectStories(
                usernames = accounts,
                knownMediaIds = ledger.knownStoryKeys(),
                baseDirectory = stagingDirectory.absolutePath,
                session = session,
            )
            ledger.save(collected.stories)
            Result.success(
                Data.Builder()
                    .putInt("collected_count", collected.stories.size)
                    .putInt("ledger_count", ledger.count())
                    .putStringArray("account_errors", collected.errors.toTypedArray())
                    .build(),
            )
        } catch (error: Exception) {
            if (runAttemptCount < 3) {
                Result.retry()
            } else {
                Result.failure(
                    Data.Builder()
                        .putString("error", error.message ?: "Story collection failed.")
                        .build(),
                )
            }
        }
        }
    }
}

internal object StoryScanGuard {
    val mutex = Mutex()
}
