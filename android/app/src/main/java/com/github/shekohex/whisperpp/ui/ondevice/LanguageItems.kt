package com.github.shekohex.whisperpp.ui.ondevice

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.github.shekohex.whisperpp.R
import com.github.shekohex.whisperpp.asr.SpeechDownload
import com.github.shekohex.whisperpp.asr.SpeechFailure

internal class LanguageActions(
    val select: () -> Unit,
    val download: () -> Unit,
    val useMobile: () -> Unit,
    val cancel: () -> Unit,
    val delete: () -> Unit,
)

@Composable
internal fun AutoRow(selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .semantics { this.selected = selected }
            .heightIn(min = 64.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.on_device_language_auto),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                stringResource(R.string.on_device_language_auto_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (selected) Selected()
    }
}

@Composable
private fun Selected() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(Icons.Outlined.CheckCircle, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
        Text(
            stringResource(R.string.on_device_language_selected),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
internal fun LanguageItem(
    row: LanguageRow,
    selected: Boolean,
    bytes: String,
    size: (Long) -> String,
    online: Boolean,
    actions: LanguageActions,
) {
    val state = row.state
    val download = state.download
    val context = LocalContext.current
    // with large text the buttons go under the name instead of squeezing it
    val stacked = LocalDensity.current.fontScale >= 1.3f
    val notes = buildList {
        if (row.key == "ar") add(stringResource(R.string.on_device_language_arabic_note))
        if (row.also.isNotEmpty()) add(stringResource(R.string.on_device_language_shared, shortList(context, row.also)))
    }
    Column(
        Modifier
            .fillMaxWidth()
            .then(if (state.usable) Modifier.clickable(onClick = actions.select) else Modifier)
            .semantics { if (state.usable) this.selected = selected }
            .heightIn(min = 64.dp)
            .padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text(row.name, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                notes.forEach {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Status(row, bytes, size, online)
            }
            if (!stacked) RowButtons(row, selected, online, actions)
        }
        if (stacked) Box(Modifier.align(Alignment.End)) { RowButtons(row, selected, online, actions) }
        when (download) {
            is SpeechDownload.Running -> Progress(download.done, download.total, waiting = false)
            is SpeechDownload.Waiting -> Progress(download.done, download.total, waiting = true)
            else -> Unit
        }
    }
}

@Composable
private fun Progress(done: Long, total: Long, waiting: Boolean) {
    LinearProgressIndicator(
        progress = { (done.toFloat() / total.coerceAtLeast(1)).coerceIn(0f, 1f) },
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        color = if (waiting) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun Status(row: LanguageRow, bytes: String, size: (Long) -> String, online: Boolean) {
    val state = row.state
    val download = state.download
    val (status, error) = when {
        download is SpeechDownload.Running ->
            stringResource(R.string.on_device_language_progress, size(download.done), size(download.total)) to false
        download is SpeechDownload.Waiting -> stringResource(
            when {
                !online -> R.string.on_device_language_waiting_network
                download.wifi -> R.string.on_device_language_waiting_wifi
                download.retrying -> R.string.on_device_language_retrying
                else -> R.string.on_device_language_waiting_network
            },
        ) to false
        download is SpeechDownload.Failed -> stringResource(
            when (download.reason) {
                SpeechFailure.NETWORK -> R.string.on_device_language_failed_network
                SpeechFailure.DAMAGED -> R.string.on_device_language_failed_damaged
                SpeechFailure.SPACE -> R.string.on_device_language_failed_space
                SpeechFailure.SERVER -> R.string.on_device_language_failed_server
            },
        ) to true
        state.update -> stringResource(R.string.on_device_language_update_ready, bytes) to false
        state.usable -> stringResource(R.string.on_device_language_downloaded) to false
        else -> bytes to false
    }
    Text(
        status,
        style = MaterialTheme.typography.bodySmall,
        color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun RowButtons(row: LanguageRow, selected: Boolean, online: Boolean, actions: LanguageActions) {
    val state = row.state
    val download = state.download
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        when {
            download.going -> {
                if (download is SpeechDownload.Waiting && download.wifi && online) {
                    TextButton(actions.useMobile) { Text(stringResource(R.string.on_device_language_use_mobile)) }
                }
                IconButton(actions.cancel) {
                    Icon(Icons.Outlined.Close, stringResource(R.string.on_device_language_cancel))
                }
            }
            state.usable -> {
                if (state.update) {
                    TextButton(actions.download) { Text(stringResource(R.string.on_device_language_update)) }
                }
                if (selected) {
                    Selected()
                } else {
                    OutlinedButton(actions.select, border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)) {
                        Text(stringResource(R.string.on_device_language_select))
                    }
                }
                IconButton(actions.delete) {
                    Icon(
                        Icons.Outlined.Delete,
                        stringResource(R.string.on_device_language_delete, row.name),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            download is SpeechDownload.Failed ->
                FilledTonalButton(actions.download) { Text(stringResource(R.string.on_device_language_retry)) }
            else -> FilledTonalButton(actions.download) { Text(stringResource(R.string.on_device_language_download)) }
        }
    }
}

/** A few names, then how many more: a file can hold seven languages. */
private fun shortList(context: Context, names: List<String>): String {
    val locale = context.resources.configuration.locales[0]
    val shown = names.take(3).joinToString(listSeparator(locale))
    return if (names.size > 3) "$shown +${names.size - 3}" else shown
}
