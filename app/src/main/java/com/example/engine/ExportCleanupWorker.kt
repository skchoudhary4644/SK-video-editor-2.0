package com.example.engine

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.io.File

/**
 * Reliable WorkManager background worker that prunes stale render/reverse temporary files
 * older than 24 hours so low-end & mid-range phones never run out of cache storage.
 */
class CacheMaintenanceWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            val cutoff = System.currentTimeMillis() - 24L * 60L * 60L * 1000L
            val dirs = listOf(
                File(applicationContext.cacheDir, "renders"),
                File(applicationContext.cacheDir, "reversed"),
                File(applicationContext.cacheDir, "proxies")
            )
            dirs.forEach { dir ->
                if (dir.exists()) {
                    dir.listFiles()?.forEach { file ->
                        if (file.isFile && file.lastModified() < cutoff) {
                            file.delete()
                        }
                    }
                }
            }
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    companion object {
        private const val WORK_NAME = "sk_studio_cache_maintenance"

        fun schedule(context: Context) {
            val request = OneTimeWorkRequestBuilder<CacheMaintenanceWorker>().build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                WORK_NAME,
                ExistingWorkPolicy.KEEP,
                request
            )
        }
    }
}
