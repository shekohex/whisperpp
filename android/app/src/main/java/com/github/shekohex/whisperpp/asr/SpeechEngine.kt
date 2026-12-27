package com.github.shekohex.whisperpp.asr

import android.app.ActivityManager
import android.content.Context
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import java.io.File
import java.util.concurrent.Callable
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * On-device speech to text (tinyasr, with tinylid choosing the language) from the files [SpeechModels] downloaded.
 * Nothing leaves the phone, and nothing here touches the microphone: a take is fed the audio the dictation records.
 *
 * One thread recognizes and another detects the language. The model in use stays loaded between takes, so that a take
 * starts at once ([warm] loads it before the first one); it is let go only under memory pressure ([trim]) or when its
 * files are deleted. Live detection and the switch of language follow Telegram for Android's DictationRecognizer
 * (GPL-2.0-or-later); see AutoDetect.kt.
 *
 * Only one model is held: it takes hundreds of megabytes.
 */
class SpeechEngine(
    context: Context,
    private val models: SpeechModels,
    /** Blocking read, called on the engine's own thread. */
    private val settings: () -> SpeechSettings,
    private val rememberSpoken: (String) -> Unit,
) {
    private val context = context.applicationContext
    private val thread = executor("speech")
    private val detector = executor("speech-detect")
    private val scope = CoroutineScope(SupervisorJob() + thread.asCoroutineDispatcher())
    private val highPerformance by lazy { AutoDetect.highPerformance(this.context) }

    // speech thread only
    private class Loaded(val handle: Long) {
        var users = 0
    }

    private val loaded = HashMap<String, Loaded>()

    // detection thread only
    private var lid = 0L
    private var lidCodes = emptyArray<String>()

    val supported: Boolean get() = TinyAsr.available

    private fun usablePacks(): Map<String, List<String>> =
        SpeechCatalog.PACKS.filter { models.usable(it) }.associate { it.id to it.languages }

    /** What keeps a take in [requested] (null or "auto": no particular language) from starting; null when nothing does. */
    fun blocker(requested: String?): SpeechError? {
        if (!supported) return SpeechError.UNSUPPORTED
        val languages = usablePacks().values.flatten()
        return when {
            languages.isEmpty() -> SpeechError.NO_MODEL
            explicit(requested) != null && match(requested, languages) == null -> SpeechError.LANGUAGE_MISSING
            else -> null
        }
    }

    private fun explicit(requested: String?): String? =
        requested?.trim()?.takeIf { it.isNotEmpty() && !it.equals("auto", ignoreCase = true) }

    /** The downloaded language [requested] names: itself, else one with the same base ("ar-SA" is "ar"). */
    private fun match(requested: String?, available: List<String>): String? {
        val code = explicit(requested) ?: return null
        val base = code.substringBefore('-')
        return available.firstOrNull { it.equals(code, ignoreCase = true) }
            ?: available.firstOrNull { it.substringBefore('-').equals(base, ignoreCase = true) }
    }

    /** What a take recognizes in, fixed when it starts. */
    private class Plan(val routes: Routes, val manual: String?, val paragraphs: Boolean, val lastSure: String?) {
        val auto = manual == null && routes.languages.size > 1
    }

    private fun plan(requested: String?): Plan {
        if (!supported) throw SpeechException(SpeechError.UNSUPPORTED)
        val packs = usablePacks()
        if (packs.isEmpty()) throw SpeechException(SpeechError.NO_MODEL)
        val routes = Routes(packs, AutoDetect.keyboardLanguages(context))
        val chosen = settings()
        val manual = if (explicit(requested) != null) {
            match(requested, routes.languages) ?: throw SpeechException(SpeechError.LANGUAGE_MISSING)
        } else {
            chosen.language?.takeIf { it in routes.languages }
        }
        return Plan(routes, manual, chosen.paragraphs, chosen.lastSpoken)
    }

    private fun initialRoute(plan: Plan): Route = when {
        plan.manual != null -> Route(requireNotNull(plan.routes.packFor(plan.manual)), plan.manual)
        plan.auto -> plan.routes.initial(plan.lastSure, highPerformance)
        else -> plan.routes.languages.single().let { Route(requireNotNull(plan.routes.packFor(it)), it) }
    }

    /** Loads what a take in [requested] would start with, so that it doesn't have to wait. */
    fun warm(requested: String?) = thread.execute {
        // a take in progress has its model already; a second one is not loaded next to it
        if (loaded.values.any { it.users > 0 }) return@execute
        runCatching {
            val t0 = SystemClock.elapsedRealtime()
            val plan = plan(requested)
            val before = loaded.keys.toSet()
            release(acquire(initialRoute(plan).pack, plan.paragraphs))
            if (plan.auto) detector.execute { runCatching { loadLid() }.onFailure { Log.w(TAG, "no detection", it) } }
            if (loaded.keys != before) Log.i(TAG, "ready in ${SystemClock.elapsedRealtime() - t0} ms")
        }.onFailure { Log.w(TAG, "not loaded ahead: ${it.message}") }
    }

    /** Lets go of every model no take is using: the phone is short of memory, or the files are being deleted. */
    fun trim() = thread.execute {
        if (loaded.isNotEmpty()) Log.i(TAG, "releasing models")
        drop()
        detector.execute {
            if (lid != 0L) TinyAsr.nativeLidFree(lid)
            lid = 0L
        }
    }

    /** A new take, fed through the buffer [pcm] as the recorder delivers it. */
    fun take(pcm: PcmBuffer, requested: String?): Take = Take(pcm, requested).also { it.open() }

    /** The whole recording at once. */
    suspend fun transcribe(pcm: PcmBuffer, requested: String?): String = Take(pcm, requested).finish()

    /** Memory to spare before Android starts ending things; none while it says it is low. */
    private fun room(): Long {
        val info = ActivityManager.MemoryInfo()
        context.getSystemService(ActivityManager::class.java).getMemoryInfo(info)
        return if (info.lowMemory) 0 else info.availMem - info.threshold
    }

    private fun executor(name: String): ExecutorService = Executors.newSingleThreadExecutor { Thread(it, name) }

    private fun acquire(pack: String, paragraphs: Boolean): String {
        val model = models.installed(SpeechCatalog.pack(pack).file) ?: throw SpeechException(SpeechError.NO_MODEL)
        val vad = models.installed(SpeechCatalog.VAD) ?: throw SpeechException(SpeechError.NO_MODEL)
        var para = if (paragraphs) models.installed(SpeechCatalog.PARAGRAPHS) else null
        val key = "${model.name}|${para?.name}"
        loaded[key]?.let {
            it.users++
            return key
        }
        drop()
        if (room() < ROOM_TO_LOAD) throw SpeechException(SpeechError.LOW_MEMORY)
        verify(model)
        verify(vad)
        para = para?.takeIf { runCatching { verify(it) }.isSuccess }
        val t0 = SystemClock.elapsedRealtime()
        val handle = TinyAsr.nativeLoad(model.absolutePath, vad.absolutePath, para?.absolutePath)
        Log.i(TAG, "$pack loaded in ${SystemClock.elapsedRealtime() - t0} ms")
        loaded[key] = Loaded(handle).apply { users = 1 }
        return key
    }

    private fun release(key: String) {
        loaded[key]?.let { it.users-- }
    }

    private fun drop() {
        val entries = loaded.entries.iterator()
        while (entries.hasNext()) {
            val model = entries.next().value
            if (model.users <= 0) {
                TinyAsr.nativeFree(model.handle)
                entries.remove()
            }
        }
    }

    private fun verify(file: File) {
        if (models.intact(file)) return
        models.damaged(file)
        throw SpeechException(SpeechError.FAILED)
    }

    /** Detection thread. */
    private fun loadLid() {
        if (lid != 0L) return
        val file = models.installed(SpeechCatalog.LID) ?: throw SpeechException(SpeechError.NO_MODEL)
        verify(file)
        lid = TinyAsr.nativeLidLoad(file.absolutePath)
        lidCodes = TinyAsr.nativeLidLanguages(lid)
    }

    /** Detection thread: the probability of each downloaded language in [speech]. Null: no usable detection model. */
    private fun predict(routes: Routes, speech: ShortArray): FloatArray? = runCatching {
        loadLid()
        val probs = FloatArray(lidCodes.size)
        probs.takeIf { TinyAsr.nativeLidPredict(lid, speech, speech.size, routes.lidCodes, probs) }
    }.onFailure { Log.e(TAG, "language detection failed", it) }.getOrNull()

    inner class Take internal constructor(private val pcm: PcmBuffer, private val requested: String?) {
        private val heard = MutableStateFlow(SpeechText())
        val text: StateFlow<SpeechText> = heard.asStateFlow()

        @Volatile
        private var closed = false

        @Volatile
        private var cancelled = false

        // speech thread only
        private var plan: Plan? = null
        private var route = Route("", "")
        private var session = 0L
        private var model: String? = null
        private var read = 0
        private var settled = ""
        private var open = ""

        /** Detection has been sure of a language. */
        private var confirmed = false
        private var detecting = false
        private var detectedAt = 0
        private var checkedAt = 0
        private var busyMs = 0L
        private val queued = AtomicBoolean()

        // detection thread only
        private var step = 0
        private var speechSeenMs = 0
        private var answeredMs = 0

        internal fun open() = thread.execute {
            if (closed) return@execute
            guard("open") {
                prepare()
                start()
                pump()
            }
        }

        private fun prepare(): Plan = plan ?: plan(requested).also {
            plan = it
            route = initialRoute(it)
        }

        /** The one language the recognizer is held to. */
        private fun code() = requireNotNull(SpeechCatalog.language(route.language)).code

        private fun beam() = if (highPerformance) 4 else 2

        /** A session on [route] that hears the recording from its beginning. */
        private fun start() {
            val key = acquire(route.pack, requireNotNull(plan).paragraphs)
            model = key
            // low_cpu: half the work live, the same words; the pass over the whole recording doesn't use it
            session = TinyAsr.nativeSessionNew(loaded.getValue(key).handle, code(), code(), beam(), true)
            read = 0
            Log.i(TAG, "live: ${route.pack} in ${route.language}")
        }

        private fun end() {
            if (session != 0L) TinyAsr.nativeSessionFree(session)
            session = 0L
            model?.let(::release)
            model = null
        }

        /** More audio is in the buffer (any thread). */
        fun feed() {
            if (!closed && queued.compareAndSet(false, true)) thread.execute(::pump)
        }

        /** Pushes what the buffer has that the session hasn't heard, a piece at a time, so the end can cut in. */
        private fun pump() {
            queued.set(false)
            if (closed || session == 0L || heard.value.error != null) return
            guard("live") {
                if (read - checkedAt >= BYTES_PER_SECOND * 2 || read < checkedAt) {
                    checkedAt = read
                    if (room() < ROOM_TO_GO_ON) {
                        Log.w(TAG, "low on memory: no live text")
                        end()
                        drop()
                        throw SpeechException(SpeechError.LOW_MEMORY)
                    }
                }
                val piece = pcm.samples(read, PIECE)
                if (piece.isNotEmpty()) {
                    val t0 = SystemClock.elapsedRealtime()
                    TinyAsr.nativeSessionPush(session, piece, piece.size)?.let(::events)
                    busyMs += SystemClock.elapsedRealtime() - t0
                    read += piece.size * 2
                }
                detect()
                if (pcm.size() - read >= 2) feed()
            }
        }

        /** Every half second of new audio: is it a step (1, 2, 5, 10 s of speech) or a pause worth a new verdict? */
        private fun detect() {
            val plan = plan ?: return
            if (!plan.auto || detecting) return
            val size = pcm.size()
            if (size - detectedAt < BYTES_PER_SECOND / 2) return
            detectedAt = size
            detecting = true
            detector.execute {
                var verdict: Pair<Int, FloatArray>? = null
                // detection looks at the first half minute of speech; once it has that, it has all it will get
                if (!closed && speechSeenMs < AutoDetect.MAX_SPEECH / 16) {
                    val speech = AutoDetect.speechOnly(pcm.samples(0, BYTES_PER_SECOND * 60))
                        .let { it.copyOf(minOf(it.size, AutoDetect.MAX_SPEECH)) }
                    val ms = speech.size / 16
                    val atStep = step < AutoDetect.STEPS.size && ms >= AutoDetect.STEPS[step]
                    val atPause = ms >= AutoDetect.STEPS[0] && ms - speechSeenMs < 100 && ms - answeredMs >= 100
                    speechSeenMs = ms
                    if (atStep || atPause) {
                        predict(plan.routes, speech)?.let {
                            answeredMs = ms
                            while (step < AutoDetect.STEPS.size && AutoDetect.STEPS[step] <= ms) step++
                            verdict = ms to it
                        }
                    }
                }
                thread.execute {
                    detecting = false
                    verdict?.let { (ms, probs) -> guard("switch") { detected(plan, ms, probs) } }
                }
            }
        }

        private fun detected(plan: Plan, speechMs: Int, probs: FloatArray) {
            if (closed || session == 0L) return
            val verdict = AutoDetect.verdict(lidCodes, probs, AutoDetect.minConfidence(speechMs))
            Log.i(TAG, "heard ${verdict.lid} ${"%.2f".format(verdict.p)} after $speechMs ms of speech, sure ${verdict.sure}")
            if (!verdict.sure) return
            val language = plan.routes.languageOf(verdict.lid, route.language) ?: return
            val next = plan.routes.routeFor(language, route) ?: return
            val same = next == route
            if (!same && confirmed && verdict.p < AutoDetect.SWITCH_CONFIRMED) return
            confirmed = true
            rememberSpoken(language)
            route = next
            if (same) return
            end()
            // the words on screen stay until the new session has some
            settled = ""
            open = ""
            start()
            feed()
        }

        /** The language tinylid wasn't sure of while recording: one verdict on all of it. */
        private fun lastVerdict(plan: Plan, audio: ShortArray) {
            val speech = AutoDetect.speechOnly(audio).let { it.copyOf(minOf(it.size, AutoDetect.MAX_SPEECH)) }
            val ms = speech.size / 16
            if (ms < 500) return
            val probs = detector.submit(Callable { predict(plan.routes, speech) }).get() ?: return
            val verdict = AutoDetect.verdict(lidCodes, probs, minOf(.6f, AutoDetect.minConfidence(ms)))
            Log.i(TAG, "on all of it: ${verdict.lid} ${"%.2f".format(verdict.p)}, sure ${verdict.sure}")
            if (verdict.sure) {
                val language = plan.routes.languageOf(verdict.lid, route.language) ?: return
                route = plan.routes.routeFor(language, route) ?: return
                rememberSpoken(language)
            } else if (!(verdict.lid == "other" && verdict.p >= .6f)) {
                val shares = HashMap<String, Float>()
                lidCodes.forEachIndexed { i, code ->
                    plan.routes.languageOf(code, route.language)?.let { shares.merge(it, probs[i], Float::plus) }
                }
                route = plan.routes.tieWithArabic(shares, AutoDetect.interfaceLanguages(context), route)
                    ?: plan.routes.among(shares, route) ?: return
            }
        }

        /**
         * The recording is over: the more accurate full-context pass over all of it. Empty when there are no words;
         * throws [SpeechException] when the engine could not tell.
         */
        suspend fun finish(): String {
            closed = true
            val seconds = pcm.size() / BYTES_PER_SECOND
            val result = scope.async {
                runCatching {
                    if (session != 0L) Log.i(TAG, "live: ${read * 1000L / BYTES_PER_SECOND} ms of audio, $busyMs ms busy")
                    end()
                    val audio = pcm.samples(0)
                    if (audio.isEmpty()) return@runCatching ""
                    val plan = prepare()
                    if (plan.auto && !confirmed) lastVerdict(plan, audio)
                    fullPass(plan, audio).trim()
                }.onFailure { Log.e(TAG, "second pass failed", it) }
            }
            val outcome = withTimeoutOrNull((60L + seconds * 2) * 1000) { result.await() }
                ?: throw SpeechException(SpeechError.FAILED)
            return outcome.getOrElse { throw it as? SpeechException ?: SpeechException(SpeechError.FAILED, it) }
        }

        /** The take is thrown away. */
        fun cancel() {
            closed = true
            cancelled = true
            thread.execute { end() }
        }

        /** The whole recording in the one language settled on. */
        private fun fullPass(plan: Plan, audio: ShortArray): String {
            val t0 = SystemClock.elapsedRealtime()
            val key = acquire(route.pack, plan.paragraphs)
            try {
                val file = TinyAsr.nativeFileNew(loaded.getValue(key).handle, audio, audio.size, code(), beam())
                var text = ""
                try {
                    while (!cancelled) {
                        val piece = TinyAsr.nativeFileNext(file) ?: break
                        text = join(text, words(JSONArray(piece.decodeToString())))
                    }
                } finally {
                    TinyAsr.nativeFileFree(file)
                }
                Log.i(
                    TAG,
                    "second pass: ${audio.size * 1000L / 16_000} ms of audio in ${SystemClock.elapsedRealtime() - t0} ms, " +
                        "${route.pack} in ${route.language}, ${text.length} chars",
                )
                return text
            } finally {
                release(key)
            }
        }

        private fun events(bytes: ByteArray) {
            var changed = false
            val events = JSONArray(bytes.decodeToString())
            for (i in 0 until events.length()) {
                val event = events.getJSONObject(i)
                when (event.optString("type")) {
                    "commit" -> event.optJSONArray("words")?.let {
                        settled = join(settled, words(it))
                        changed = true
                    }
                    "partial" -> {
                        open = join(
                            event.optJSONArray("open")?.let(::words).orEmpty(),
                            event.optJSONArray("tail")?.let(::words).orEmpty(),
                        )
                        changed = true
                    }
                }
            }
            if (changed && (settled.isNotEmpty() || open.isNotEmpty())) {
                heard.update { it.copy(settled = settled, open = open) }
            }
        }

        private fun words(array: JSONArray): String {
            val out = StringBuilder()
            for (i in 0 until array.length()) {
                val word = array.getJSONObject(i)
                if (!word.has("text")) continue
                if (out.isNotEmpty() && !word.optBoolean("join") && !out.endsWith('\n')) out.append(' ')
                out.append(word.getString("text"))
            }
            return out.toString()
        }

        private inline fun guard(step: String, block: () -> Unit) {
            runCatching(block).onFailure { failure ->
                Log.e(TAG, "$step failed", failure)
                val error = (failure as? SpeechException)?.error ?: SpeechError.FAILED
                heard.update { now -> now.copy(error = error) }
            }
        }
    }

    private companion object {
        const val TAG = "Speech"
        const val BYTES_PER_SECOND = 32_000
        const val PIECE = BYTES_PER_SECOND * 320 / 1000
        const val ROOM_TO_LOAD = 400L * 1024 * 1024
        const val ROOM_TO_GO_ON = 128L * 1024 * 1024
    }
}
