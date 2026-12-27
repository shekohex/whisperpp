package com.github.shekohex.whisperpp.ui.about

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import com.github.shekohex.whisperpp.R
import com.github.shekohex.whisperpp.ui.components.PreviewSurface
import com.github.shekohex.whisperpp.ui.components.ThemePreviews
import com.github.shekohex.whisperpp.ui.theme.Spacing

/** Third-party libraries bundled in the app; names and license identifiers are not translated. */
internal data class OpenSourceLibrary(val name: String, val license: String)

private const val APACHE_2 = "Apache License 2.0"

internal val OPEN_SOURCE_LIBRARIES = listOf(
    OpenSourceLibrary("Android Jetpack (AndroidX, Compose, Room, WorkManager, DataStore)", APACHE_2),
    OpenSourceLibrary("Material Components for Android", APACHE_2),
    OpenSourceLibrary("Kotlin standard library & kotlinx.coroutines", APACHE_2),
    OpenSourceLibrary("Ktor", APACHE_2),
    OpenSourceLibrary("OkHttp", APACHE_2),
    OpenSourceLibrary("Gson", APACHE_2),
    OpenSourceLibrary("compose-markdown", "MIT License"),
    OpenSourceLibrary("quick-transfer", APACHE_2),
    OpenSourceLibrary("TinyASR & TinyLID speech engine", "GPL-3.0"),
    OpenSourceLibrary("Telegram for Android (language Auto-Detect)", "GPL-2.0 or later"),
    OpenSourceLibrary("Silero VAD", "MIT License"),
)

private val SPEECH_LICENSE_FILES = listOf("licenses/NOTICE.txt", "licenses/GPL-3.0.txt")

@Composable
internal fun OpenSourceLicensesDialog(onDismiss: () -> Unit) {
    var showSpeechLicense by rememberSaveable { mutableStateOf(false) }
    if (showSpeechLicense) {
        SpeechLicenseDialog(onDismiss = { showSpeechLicense = false })
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.about_licenses_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                Text(stringResource(R.string.about_licenses_intro), style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = { showSpeechLicense = true }) {
                    Text(stringResource(R.string.about_licenses_speech))
                }
                OPEN_SOURCE_LIBRARIES.forEach { library ->
                    Column {
                        Text(library.name, style = MaterialTheme.typography.titleSmall)
                        Text(
                            library.license,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.about_licenses_close)) }
        },
    )
}

/** The speech engine's notices and the GPL text it ships under, which have to travel with the app. */
@Composable
private fun SpeechLicenseDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val paragraphs = remember {
        SPEECH_LICENSE_FILES.flatMap { path ->
            context.assets.open(path).bufferedReader().use { it.readText() }.split("\n\n")
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.about_licenses_speech)) },
        text = {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    items(paragraphs) { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.about_licenses_close)) }
        },
    )
}

@ThemePreviews
@Composable
private fun OpenSourceLicensesDialogPreview() {
    PreviewSurface { OpenSourceLicensesDialog(onDismiss = {}) }
}
