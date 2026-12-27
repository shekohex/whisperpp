package com.github.shekohex.whisperpp.ime

import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.github.shekohex.whisperpp.asr.SpeechEngine
import com.github.shekohex.whisperpp.asr.SpeechState
import com.github.shekohex.whisperpp.data.ProviderType
import com.github.shekohex.whisperpp.data.RuntimeConfigLoader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Has the on-device model loaded before it is asked for: when the keyboard starts or shows in an app whose mode
 * transcribes on the phone, and when settings or downloads change that. Loading doesn't touch the microphone.
 */
class OnDeviceWarmup(
    private val scope: CoroutineScope,
    private val engine: SpeechEngine,
    private val config: RuntimeConfigLoader,
    private val dataStore: DataStore<Preferences>,
    private val downloads: Flow<SpeechState>,
) {
    private val packageName = MutableStateFlow<String?>(null)

    fun start() {
        val usable = downloads.map { state -> state.packs.filterValues { it.usable }.keys }.distinctUntilChanged()
        scope.launch {
            combine(dataStore.data, packageName, usable) { _, pkg, _ -> pkg }.collectLatest(::warm)
        }
    }

    /** The keyboard is coming up for [pkg]; a model let go under memory pressure is loaded again. */
    fun onKeyboardShown(pkg: String?) {
        packageName.value = pkg
        scope.launch { warm(pkg) }
    }

    private suspend fun warm(pkg: String?) {
        try {
            val snapshot = config.load(pkg)
            val provider = snapshot.provider(snapshot.effective.sttProviderId)
            if (provider?.type == ProviderType.ON_DEVICE && engine.blocker(snapshot.languageCode) == null) {
                engine.warm(snapshot.languageCode)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Loading ahead failed: ${e.javaClass.simpleName}")
        }
    }

    private companion object {
        const val TAG = "OnDeviceWarmup"
    }
}
