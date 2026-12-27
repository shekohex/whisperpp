package com.github.shekohex.whisperpp.ui.ondevice

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.viewModelScope
import com.github.shekohex.whisperpp.asr.SpeechState
import com.github.shekohex.whisperpp.data.OnDevice
import com.github.shekohex.whisperpp.data.PreferenceKeys
import com.github.shekohex.whisperpp.data.ServiceProvider
import com.github.shekohex.whisperpp.data.modes.readModes
import com.github.shekohex.whisperpp.di.AppContainer
import com.github.shekohex.whisperpp.ui.settings.common.PreferencesViewModel
import com.google.gson.Gson
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** The downloads screen: what is here, what is picked, and whether dictation happens on the phone. */
class OnDeviceViewModel(private val container: AppContainer, context: Context) :
    PreferencesViewModel(container.settingsDataStore) {

    data class UiState(
        val supported: Boolean,
        val downloads: SpeechState,
        val network: NetworkStatus,
        /** Dictation (the global selection) is on this phone. */
        val onPhone: Boolean,
        /** Language key picked for on-device dictation; null is Auto-Detect. */
        val language: String?,
        val paragraphs: Boolean,
        /** The default mode's name when it has a provider of its own that overrides the choice here. */
        val overridingMode: String?,
    )

    private val models = container.speechModels
    private val engine = container.speechEngine
    private val gson = Gson()

    val state: StateFlow<UiState?> = combine(
        container.settingsDataStore.data,
        models.state,
        networkStatus(context),
    ) { prefs, downloads, network -> uiState(prefs, downloads, network) }.stateInScreen(null)

    private fun uiState(prefs: Preferences, downloads: SpeechState, network: NetworkStatus): UiState {
        val onPhone = prefs[PreferenceKeys.ACTIVE_STT_PROVIDER_ID] == OnDevice.PROVIDER_ID
        val default = readModes(prefs, gson).firstOrNull { it.isDefault }
        val override = default?.sttSelection?.providerId?.ifBlank { null }
        return UiState(
            supported = engine.supported,
            downloads = downloads,
            network = network,
            onPhone = onPhone,
            language = prefs[PreferenceKeys.ON_DEVICE_LANGUAGE],
            paragraphs = prefs[PreferenceKeys.ON_DEVICE_PARAGRAPHS] ?: true,
            overridingMode = default?.name?.takeIf { override != null && (override == OnDevice.PROVIDER_ID) != onPhone },
        )
    }

    fun dictateOnPhone() = edit { prefs -> selectOnPhone(prefs) }

    private fun selectOnPhone(prefs: MutablePreferences) {
        val provider = prefs[PreferenceKeys.ACTIVE_STT_PROVIDER_ID]
        if (provider == OnDevice.PROVIDER_ID) return
        if (!provider.isNullOrBlank()) {
            prefs[PreferenceKeys.ON_DEVICE_PREVIOUS_STT_PROVIDER_ID] = provider
            prefs[PreferenceKeys.ON_DEVICE_PREVIOUS_STT_MODEL_ID] = prefs[PreferenceKeys.ACTIVE_STT_MODEL_ID].orEmpty()
        }
        prefs[PreferenceKeys.ACTIVE_STT_PROVIDER_ID] = OnDevice.PROVIDER_ID
        prefs[PreferenceKeys.ACTIVE_STT_MODEL_ID] = OnDevice.MODEL_ID
    }

    /** Back to the provider "On this phone" replaced, else the first that can transcribe; else [onNone]. */
    fun dictateWithProvider(onNone: () -> Unit) {
        viewModelScope.launch {
            val providers = container.settingsRepository.providers.first()
            var found = false
            container.settingsDataStore.edit { prefs ->
                val previous = providers.usable(
                    prefs[PreferenceKeys.ON_DEVICE_PREVIOUS_STT_PROVIDER_ID],
                    prefs[PreferenceKeys.ON_DEVICE_PREVIOUS_STT_MODEL_ID],
                ) ?: providers.firstNotNullOfOrNull { provider ->
                    provider.models.firstOrNull { it.capabilities.stt }?.let { provider.id to it.id }
                }
                found = previous != null
                if (previous == null) return@edit
                prefs[PreferenceKeys.ACTIVE_STT_PROVIDER_ID] = previous.first
                prefs[PreferenceKeys.ACTIVE_STT_MODEL_ID] = previous.second
            }
            if (!found) onNone()
        }
    }

    private fun List<ServiceProvider>.usable(providerId: String?, modelId: String?): Pair<String, String>? {
        val provider = firstOrNull { it.id == providerId } ?: return null
        val model = provider.models.firstOrNull { it.id == modelId && it.capabilities.stt } ?: return null
        return provider.id to model.id
    }

    /** With no provider to dictate with, asking for a language is asking to dictate on the phone. */
    fun download(pack: String, overMobile: Boolean) {
        viewModelScope.launch {
            val providers = container.settingsRepository.providers.first()
            container.settingsDataStore.edit { prefs ->
                val provider = prefs[PreferenceKeys.ACTIVE_STT_PROVIDER_ID]
                if (providers.usable(provider, prefs[PreferenceKeys.ACTIVE_STT_MODEL_ID]) == null) selectOnPhone(prefs)
            }
            models.download(pack, overMobile)
        }
    }

    fun cancel(pack: String) = models.cancel(pack)

    fun select(language: String?) = edit { prefs ->
        if (language == null) {
            prefs.remove(PreferenceKeys.ON_DEVICE_LANGUAGE)
        } else {
            prefs[PreferenceKeys.ON_DEVICE_LANGUAGE] = language
        }
    }

    fun setParagraphs(enabled: Boolean) = set(PreferenceKeys.ON_DEVICE_PARAGRAPHS, enabled)

    /** [stillHere] are the languages other downloaded files cover. */
    fun delete(pack: String, stillHere: Set<String>) {
        engine.trim()
        models.delete(pack)
        edit { prefs ->
            if (prefs[PreferenceKeys.ON_DEVICE_LANGUAGE] !in stillHere) prefs.remove(PreferenceKeys.ON_DEVICE_LANGUAGE)
        }
    }

    fun deleteAll() {
        engine.trim()
        models.deleteAll()
        select(null)
    }
}
