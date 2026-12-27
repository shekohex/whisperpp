package com.github.shekohex.whisperpp.asr

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream

enum class SpeechFailure { NETWORK, DAMAGED, SPACE, SERVER }

sealed interface SpeechDownload {
    data class Running(val done: Long, val total: Long) : SpeechDownload
    /** Asked for, waiting: for a network ([wifi]: an unmetered one), or to try again after a dropped one. */
    data class Waiting(val wifi: Boolean, val retrying: Boolean, val done: Long, val total: Long) : SpeechDownload
    data class Failed(val reason: SpeechFailure) : SpeechDownload
}

/**
 * One model file on this phone. [usable]: it can recognize now. [update]: the app pins a newer version than the one
 * here, which keeps working until the new one is in. [bytes]: what a download would fetch, shared files included.
 */
data class SpeechPackState(val usable: Boolean, val update: Boolean, val bytes: Long, val download: SpeechDownload?)

data class SpeechState(val packs: Map<String, SpeechPackState>, val diskBytes: Long) {
    val ready: Boolean get() = packs.values.any { it.usable }
    val downloading: Boolean get() = packs.values.any { it.download is SpeechDownload.Running || it.download is SpeechDownload.Waiting }
}

/**
 * The speech model files: downloaded from Hugging Face when asked, checked against the sizes and hashes in
 * [SpeechCatalog], and kept in the app's private no-backup storage (not a cache: they survive updates, stay off
 * backups). A file is at its final name only once it is complete and checked; that name carries its hash, so a newer
 * version sits next to the old one until it is ready. Speech detection, language detection and paragraphs are shared:
 * they come with the first pack and go with the last.
 */
class SpeechModels(private val context: Context, scope: CoroutineScope) {
    private val dir = File(context.noBackupFilesDir, "speech")
    private val work by lazy { WorkManager.getInstance(context) }
    private val changed = MutableStateFlow(0)
    private val client by lazy {
        // plain: no app headers, keys or identifiers go to Hugging Face
        OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).build()
    }
    private val fileLocks = ConcurrentHashMap<String, Mutex>()
    private val installLock = Any()
    /** Bumped by cancel and delete: a download that started before them must not put a file back. */
    private val epochs = ConcurrentHashMap<String, Int>()
    private val damaged = ConcurrentHashMap.newKeySet<String>()

    val state: StateFlow<SpeechState> = combine(changed, work.getWorkInfosByTagFlow(TAG)) { _, infos -> snapshot(infos) }
        .flowOn(Dispatchers.IO)
        .stateIn(scope, SharingStarted.Eagerly, snapshot(emptyList()))

    private fun local(file: SpeechFile) = "${file.name.substringBeforeLast('.')}.${file.diskSha256}.${file.name.substringAfterLast('.')}"
    private fun pinned(file: SpeechFile) = File(dir, local(file))
    private fun part(file: SpeechFile) = File(dir, local(file) + ".gz.part")

    private fun versions(file: SpeechFile): List<File> {
        val name = Regex(Regex.escape(file.name.substringBeforeLast('.')) + """\.[0-9a-f]{64}\.""" + Regex.escape(file.name.substringAfterLast('.')))
        return dir.listFiles { f -> name.matches(f.name) }?.toList().orEmpty()
    }

    /** The file to use: the pinned version, or an older one still here while the new one isn't. */
    internal fun installed(file: SpeechFile): File? = pinned(file).takeIf { it.isFile } ?: versions(file).firstOrNull()

    private fun files(pack: SpeechPack) = listOf(pack.file) + SpeechCatalog.SHARED

    private fun missing(pack: SpeechPack) = files(pack).filterNot { pinned(it).isFile }

    internal fun usable(pack: SpeechPack) =
        installed(pack.file) != null && installed(SpeechCatalog.VAD) != null && installed(SpeechCatalog.LID) != null

    private fun snapshot(infos: List<WorkInfo>): SpeechState {
        val byPack = infos.mapNotNull { info -> info.tags.firstOrNull { it.startsWith(PACK_TAG) }?.removePrefix(PACK_TAG)?.let { it to info } }
            .groupBy({ it.first }, { it.second })
        val packs = SpeechCatalog.PACKS.associate { pack ->
            val missing = missing(pack)
            val usable = usable(pack)
            val info = byPack[pack.id]?.let { all -> all.firstOrNull { !it.state.isFinished } ?: all.firstOrNull { it.state == WorkInfo.State.FAILED } }
            val done = info?.progress?.getLong("done", 0) ?: 0
            val total = info?.progress?.getLong("total", 0)?.takeIf { it > 0 } ?: missing.sumOf { it.size }
            val download = when (info?.state) {
                WorkInfo.State.RUNNING -> SpeechDownload.Running(done, total)
                WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> SpeechDownload.Waiting(
                    info.constraints.requiredNetworkType == NetworkType.UNMETERED, info.runAttemptCount > 0,
                    missing.sumOf { part(it).length() }, missing.sumOf { it.size },
                )
                WorkInfo.State.FAILED -> SpeechDownload.Failed(
                    runCatching { SpeechFailure.valueOf(info.outputData.getString("reason").orEmpty()) }.getOrDefault(SpeechFailure.NETWORK),
                ).takeIf { missing.isNotEmpty() }
                else -> null
            } ?: SpeechDownload.Failed(SpeechFailure.DAMAGED).takeIf { pack.id in damaged && !usable }
            pack.id to SpeechPackState(usable, usable && missing.isNotEmpty(), missing.sumOf { it.size }, download)
        }
        return SpeechState(packs, dir.listFiles()?.sumOf { it.length() } ?: 0)
    }

    private fun bump() = changed.update { it + 1 }

    /** [overMobile]: asked for knowing the network is metered; otherwise the download waits for an unmetered one. */
    fun download(pack: String, overMobile: Boolean) {
        damaged.remove(pack)
        val request = OneTimeWorkRequestBuilder<SpeechDownloadWorker>()
            .setInputData(workDataOf("pack" to pack))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(if (overMobile) NetworkType.CONNECTED else NetworkType.UNMETERED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
            .addTag(TAG).addTag(PACK_TAG + pack)
            .build()
        work.enqueueUniqueWork(PACK_TAG + pack, ExistingWorkPolicy.REPLACE, request)
        bump()
    }

    fun cancel(pack: String) {
        synchronized(installLock) {
            epochs.merge(pack, 1, Int::plus)
            work.cancelUniqueWork(PACK_TAG + pack)
            part(SpeechCatalog.pack(pack).file).delete()
            dropSharedIfUnused(except = pack)
        }
        bump()
    }

    fun delete(pack: String) {
        synchronized(installLock) {
            epochs.merge(pack, 1, Int::plus)
            damaged.remove(pack)
            work.cancelUniqueWork(PACK_TAG + pack)
            val file = SpeechCatalog.pack(pack).file
            versions(file).forEach { it.delete() }
            part(file).delete()
            dropSharedIfUnused(except = pack)
        }
        work.pruneWork()
        bump()
    }

    fun deleteAll() {
        synchronized(installLock) {
            SpeechCatalog.PACKS.forEach { epochs.merge(it.id, 1, Int::plus) }
            damaged.clear()
            work.cancelAllWorkByTag(TAG)
            dir.listFiles()?.forEach { it.delete() }
        }
        work.pruneWork()
        bump()
    }

    /** The shared files stay while any pack is here or on its way. */
    private fun dropSharedIfUnused(except: String) {
        val others = SpeechCatalog.PACKS.any { it.id != except && versions(it.file).isNotEmpty() }
        val coming = state.value.packs.any { (id, s) -> id != except && (s.download is SpeechDownload.Running || s.download is SpeechDownload.Waiting) }
        if (others || coming) return
        SpeechCatalog.SHARED.forEach { file -> versions(file).forEach { it.delete() }; part(file).delete() }
    }

    /** A file on disk no longer is what was downloaded: it goes, and the packs that need it ask to be downloaded again. */
    internal fun damaged(file: File) {
        Log.w(TAG_LOG, "damaged file removed: ${file.name.substringBefore('.')}")
        synchronized(installLock) {
            SpeechCatalog.PACKS.filter { p -> files(p).any { file.name.startsWith(it.name.substringBeforeLast('.') + ".") } && usable(p) }
                .forEach { damaged.add(it.id) }
            file.delete()
        }
        bump()
    }

    /** The whole download of [pack], resumed where an earlier try stopped. Called by [SpeechDownloadWorker]. */
    internal suspend fun fetch(pack: SpeechPack, attempt: Int, progress: suspend (Long, Long) -> Unit): ListenableWorker.Result =
        withContext(Dispatchers.IO) {
            val epoch = epochs[pack.id] ?: 0
            val wanted = missing(pack)
            val total = wanted.sumOf { it.size }
            var before = 0L
            try {
                dir.mkdirs()
                dir.listFiles { f -> f.name.endsWith(".tmp") }?.forEach { it.delete() }
                val space = wanted.sumOf { it.size - part(it).length() + it.diskSize } + 32L * 1024 * 1024
                if (dir.usableSpace < space) return@withContext failure(SpeechFailure.SPACE)
                for (file in wanted) {
                    fileLocks.getOrPut(file.name) { Mutex() }.withLock {
                        if (!pinned(file).isFile) download(file, pack.id, epoch) { progress(before + it, total) }
                    }
                    before += file.size
                }
                synchronized(installLock) {
                    files(pack).forEach { file -> if (pinned(file).isFile) versions(file).filter { it != pinned(file) }.forEach { it.delete() } }
                }
                Log.i(TAG_LOG, "${pack.id} installed")
                ListenableWorker.Result.success()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Damaged) {
                Log.w(TAG_LOG, "download of ${pack.id}: ${e.message}")
                failure(SpeechFailure.DAMAGED)
            } catch (e: Refused) {
                Log.w(TAG_LOG, "download of ${pack.id}: ${e.message}")
                failure(SpeechFailure.SERVER)
            } catch (e: IOException) {
                Log.w(TAG_LOG, "download of ${pack.id} interrupted: ${e.javaClass.simpleName}")
                if (attempt < 5) ListenableWorker.Result.retry() else failure(SpeechFailure.NETWORK)
            } finally {
                bump()
            }
        }

    private fun failure(reason: SpeechFailure) = ListenableWorker.Result.failure(workDataOf("reason" to reason.name))

    private class Damaged(message: String) : IOException(message)
    private class Refused(message: String) : IOException(message)

    private suspend fun download(file: SpeechFile, pack: String, epoch: Int, progress: suspend (Long) -> Unit) {
        val part = part(file)
        if (part.length() > file.size) part.delete()
        var have = part.length()
        if (have < file.size) {
            val request = Request.Builder().url(SpeechCatalog.BASE_URL + file.name + ".gz")
                .header("Accept-Encoding", "identity")
                .apply { if (have > 0) header("Range", "bytes=$have-") }
                .build()
            client.newCall(request).execute().use { response ->
                val resumed = response.code == 206 && response.header("Content-Range")?.startsWith("bytes $have-") == true
                when {
                    resumed -> Log.i(TAG_LOG, "${file.name}: resumed at $have")
                    response.code == 200 -> have = 0
                    response.code == 416 -> { part.delete(); throw IOException("range refused") }
                    response.code in 400..499 && response.code != 408 && response.code != 429 -> throw Refused("HTTP ${response.code}")
                    else -> throw IOException("HTTP ${response.code}")
                }
                val input = response.body.byteStream()
                FileOutputStream(part, resumed).use { out ->
                    val buffer = ByteArray(1 shl 16)
                    var shown = 0L
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        have += n
                        if (have > file.size) { part.delete(); throw Damaged("${file.name} is longer than expected") }
                        val now = System.nanoTime()
                        if (now - shown > 250_000_000L) { shown = now; progress(have) }
                    }
                }
            }
        }
        progress(have)
        if (part.length() < file.size) throw IOException("${file.name} stopped at ${part.length()}")
        if (sha256(part) != file.sha256) { part.delete(); throw Damaged("${file.name} does not match its hash") }
        val temp = File(dir, local(file) + ".tmp")
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            var size = 0L
            GZIPInputStream(FileInputStream(part), 1 shl 16).use { input ->
                FileOutputStream(temp).use { out ->
                    val buffer = ByteArray(1 shl 16)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(buffer)
                        if (n < 0) break
                        size += n
                        if (size > file.diskSize) break
                        digest.update(buffer, 0, n)
                        out.write(buffer, 0, n)
                    }
                    out.fd.sync()
                }
            }
            if (size != file.diskSize || digest.hex() != file.diskSha256) { part.delete(); throw Damaged("${file.name} unpacks to something else") }
            synchronized(installLock) {
                if ((epochs[pack] ?: 0) != epoch) throw CancellationException("cancelled")
                if (!temp.renameTo(pinned(file))) throw IOException("cannot store ${file.name}")
                part.delete()
            }
        } finally {
            temp.delete()
        }
    }

    /** Whether [file] still is what was checked when it was installed (its name carries the hash). */
    internal fun intact(file: File): Boolean =
        runCatching { file.name.split('.').getOrNull(file.name.split('.').size - 2) == sha256(file) }.getOrDefault(false)

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(1 shl 16)
            while (true) { val n = input.read(buffer); if (n < 0) break; digest.update(buffer, 0, n) }
        }
        return digest.hex()
    }

    private fun MessageDigest.hex() = digest().joinToString("") { "%02x".format(it) }

    private companion object {
        const val TAG = "speech-model"
        const val PACK_TAG = "speech-pack:"
        const val TAG_LOG = "Speech"
    }
}
