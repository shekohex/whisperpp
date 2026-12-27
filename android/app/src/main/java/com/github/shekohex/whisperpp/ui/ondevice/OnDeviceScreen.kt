package com.github.shekohex.whisperpp.ui.ondevice

import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.shekohex.whisperpp.R
import com.github.shekohex.whisperpp.asr.SpeechCatalog
import com.github.shekohex.whisperpp.asr.SpeechPack
import com.github.shekohex.whisperpp.ui.components.PageScaffold
import com.github.shekohex.whisperpp.ui.navigation.Destination
import com.github.shekohex.whisperpp.ui.settings.common.containerViewModel
import kotlinx.coroutines.launch

private sealed interface Ask {
    data class Mobile(val pack: String, val bytes: Long) : Ask

    data class Delete(val row: String) : Ask

    data object DeleteAll : Ask
}

/** Where speech becomes text on this phone, and the languages downloaded for it. */
@Composable
fun OnDeviceScreen(onBack: () -> Unit, onNavigate: (Destination) -> Unit) {
    val context = LocalContext.current.applicationContext
    val viewModel = containerViewModel { container, _ -> OnDeviceViewModel(container, context) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    PageScaffold(title = stringResource(R.string.on_device_title), onBack = onBack) {
        Box(Modifier.fillMaxSize().background(cardColors().background)) {
            state?.let { OnDeviceContent(it, viewModel) { onNavigate(Destination.ProviderList) } }
        }
    }
}

@Composable
private fun OnDeviceContent(state: OnDeviceViewModel.UiState, viewModel: OnDeviceViewModel, addProvider: () -> Unit) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val downloads = state.downloads
    val rows = remember(downloads, locale) { languageRows(downloads, locale) }
    val scroll = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var ask by remember { mutableStateOf<Ask?>(null) }
    var shown by rememberSaveable { mutableStateOf(false) }
    val downloaded = rows.filter { it.state.usable }
    // a picked language that is gone leaves Auto-Detect in charge
    val selected = state.language?.takeIf { key -> downloaded.any { it.key == key } }
    // the item the Languages card starts at
    val languagesAt = 2

    LaunchedEffect(Unit) {
        // arriving with dictation on this phone and nothing to do it with: straight to the list
        if (!shown && state.supported && state.onPhone && !downloads.ready) scroll.scrollToItem(languagesAt)
        shown = true
    }

    fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes)
    fun start(pack: SpeechPack, bytes: Long) {
        if (state.network.metered && state.network.online) {
            ask = Ask.Mobile(pack.id, bytes)
        } else {
            viewModel.download(pack.id, false)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = scroll,
        contentPadding = PaddingValues(
            bottom = 32.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
        ),
    ) {
        item("intro") {
            CardSection("") {
                if (state.supported) {
                    IntroRow(
                        Icons.Outlined.Mic,
                        stringResource(R.string.on_device_intro_title),
                        stringResource(R.string.on_device_intro_body),
                    )
                    CardDivider()
                    IntroRow(
                        Icons.Outlined.Lock,
                        stringResource(R.string.on_device_private_title),
                        stringResource(R.string.on_device_private_body),
                    )
                } else {
                    IntroRow(
                        Icons.Outlined.Info,
                        stringResource(R.string.on_device_unavailable_title),
                        stringResource(R.string.on_device_error_unsupported),
                    )
                }
            }
        }
        item("mode") {
            CardSection(stringResource(R.string.on_device_mode_section)) {
                if (state.supported) {
                    RadioRow(
                        stringResource(R.string.on_device_phone),
                        state.onPhone,
                        {
                            viewModel.dictateOnPhone()
                            if (!downloads.ready) scope.launch { scroll.animateScrollToItem(languagesAt) }
                        },
                        stringResource(R.string.on_device_phone_hint),
                    )
                    CardDivider()
                }
                RadioRow(
                    stringResource(R.string.on_device_cloud),
                    !state.onPhone,
                    { viewModel.dictateWithProvider(addProvider) },
                    stringResource(R.string.on_device_cloud_hint),
                )
            }
            state.overridingMode?.let { Note(stringResource(R.string.on_device_mode_override, it)) }
        }
        if (!state.supported) return@LazyColumn
        item("languages") {
            Column(Modifier.padding(top = 26.dp)) {
                SectionTitle(stringResource(R.string.on_device_languages_section))
                if (state.onPhone && !downloads.ready) {
                    Text(
                        stringResource(R.string.on_device_languages_need_one),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 22.dp, end = 22.dp, bottom = 10.dp),
                    )
                }
                Box(Modifier.cardSlice(first = true, last = false)) {
                    AutoRow(selected == null && downloads.ready) { viewModel.select(null) }
                }
            }
        }
        items(rows, key = { it.key }) { row ->
            Column(Modifier.cardSlice(first = false, last = row.key == rows.last().key)) {
                CardDivider()
                LanguageItem(
                    row = row,
                    selected = row.key == selected,
                    bytes = size(row.state.bytes),
                    size = ::size,
                    online = state.network.online,
                    actions = LanguageActions(
                        select = { viewModel.select(row.key) },
                        download = { start(row.pack, row.state.bytes) },
                        useMobile = { ask = Ask.Mobile(row.pack.id, row.state.bytes) },
                        cancel = { viewModel.cancel(row.pack.id) },
                        delete = { ask = Ask.Delete(row.key) },
                    ),
                )
            }
        }
        item("arabic-note") { Note(stringResource(R.string.on_device_language_arabic_english)) }
        if (downloaded.isNotEmpty() || downloads.downloading) {
            item("delete-all") {
                CardSection("") {
                    ActionRow(
                        Icons.Outlined.Delete,
                        stringResource(R.string.on_device_delete_all),
                        MaterialTheme.colorScheme.error,
                    ) { ask = Ask.DeleteAll }
                }
            }
        }
        item("paragraphs") {
            CardSection("") {
                ToggleRow(
                    stringResource(R.string.on_device_paragraphs_title),
                    state.paragraphs,
                    viewModel::setParagraphs,
                    stringResource(R.string.on_device_paragraphs_hint),
                )
            }
            if (downloaded.isEmpty()) {
                Note(stringResource(R.string.on_device_shared_note, size(SpeechCatalog.SHARED.sumOf { it.size })))
            }
        }
    }

    when (val asked = ask) {
        is Ask.Mobile -> Confirm(
            title = stringResource(R.string.on_device_mobile_title),
            body = stringResource(R.string.on_device_mobile_body, size(asked.bytes)),
            action = stringResource(R.string.on_device_language_download),
            dismiss = { ask = null },
        ) { viewModel.download(asked.pack, true) }
        is Ask.Delete -> {
            val row = rows.firstOrNull { it.key == asked.row }
            if (row == null || !row.state.usable) {
                ask = null
            } else {
                val others = downloaded.filter { it.pack.id != row.pack.id }.map { it.pack }.distinct()
                val kept = others.flatMapTo(HashSet()) { it.languages }
                val lost = row.pack.languages.filter { it !in kept }.map { languageName(it, locale) }
                val shared = if (others.isEmpty() && !downloads.downloading) {
                    SpeechCatalog.SHARED.sumOf { it.diskSize }
                } else {
                    0
                }
                val body = listOfNotNull(
                    lost.takeIf { it.isNotEmpty() }?.let {
                        stringResource(R.string.on_device_delete_lost, it.joinToString(listSeparator(locale)))
                    },
                    row.name.takeIf { row.key in kept }?.let { stringResource(R.string.on_device_delete_stays, it) },
                    stringResource(R.string.on_device_delete_frees, size(row.pack.file.diskSize + shared)),
                ).joinToString("\n\n")
                Confirm(
                    title = stringResource(R.string.on_device_delete_title, row.name),
                    body = body,
                    action = stringResource(R.string.on_device_delete),
                    dismiss = { ask = null },
                    danger = true,
                ) { viewModel.delete(row.pack.id, kept) }
            }
        }
        Ask.DeleteAll -> Confirm(
            title = stringResource(R.string.on_device_delete_all_title),
            body = stringResource(R.string.on_device_delete_all_body, size(downloads.diskBytes)),
            action = stringResource(R.string.on_device_delete),
            dismiss = { ask = null },
            danger = true,
        ) { viewModel.deleteAll() }
        null -> Unit
    }
}

@Composable
private fun Note(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 22.dp, vertical = 10.dp),
    )
}

@Composable
private fun Confirm(
    title: String,
    body: String,
    action: String,
    dismiss: () -> Unit,
    danger: Boolean = false,
    run: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = {
            TextButton({
                dismiss()
                run()
            }) {
                Text(action, color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            }
        },
        dismissButton = { TextButton(dismiss) { Text(stringResource(android.R.string.cancel)) } },
    )
}
