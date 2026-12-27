package com.github.shekohex.whisperpp.data

import com.github.shekohex.whisperpp.domain.modes.Mode

/**
 * Dictation on the phone itself, offered to modes and selections like any provider. It is built in: it has no
 * endpoint or key and is never stored with the configured providers, edited or backed up.
 */
object OnDevice {
    const val PROVIDER_ID = "on-device"
    const val MODEL_ID = "tinyasr"

    /** [name] is the localized label. */
    fun provider(name: String): ServiceProvider = ServiceProvider(
        id = PROVIDER_ID,
        name = name,
        type = ProviderType.ON_DEVICE,
        endpoint = "",
        authMode = ProviderAuthMode.NO_AUTH,
        models = listOf(ModelConfig(MODEL_ID, "TinyASR", ModelCapabilities(stt = true, realtime = true))),
    )

    val selection = Mode.Selection(PROVIDER_ID, MODEL_ID)
}
