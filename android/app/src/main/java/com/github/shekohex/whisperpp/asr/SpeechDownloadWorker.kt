package com.github.shekohex.whisperpp.asr

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.github.shekohex.whisperpp.app.appContainer

/** Keeps a download going when the app is in the background, and picks it up when a lost network returns. */
class SpeechDownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val pack = SpeechCatalog.PACKS.firstOrNull { it.id == inputData.getString("pack") } ?: return Result.failure()
        val models = applicationContext.appContainer.speechModels
        return models.fetch(pack, runAttemptCount) { done, total -> setProgress(workDataOf("done" to done, "total" to total)) }
    }
}
