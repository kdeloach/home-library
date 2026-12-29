package com.kdeloach.homelibrary.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kdeloach.homelibrary.debug.SampleSet
import com.kdeloach.homelibrary.settings.MetadataSettings
import kotlinx.coroutines.flow.drop
import com.kdeloach.homelibrary.ui.theme.HomeLibraryTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsContent(
    settings: MetadataSettings,
    keyCheck: KeyCheck?,
    onLookupOnChange: (Boolean) -> Unit,
    onTmdbKeyChange: (String) -> Unit,
    onCheckKey: () -> Unit,
    onDebugLogChange: (Boolean) -> Unit,
    onShareDebugLog: () -> Unit,
    onClearDebugLog: () -> Unit,
    onBack: () -> Unit,
    showDeveloperOptions: Boolean = false,
    onAddSamples: (SampleSet) -> Unit = {},
    onRemoveSamples: () -> Unit = {},
    modifier: Modifier = Modifier,
    anthropicKeyCheck: KeyCheck? = null,
    onAnthropicKeyChange: (String) -> Unit = {},
    onCheckAnthropicKey: () -> Unit = {},
    onOpenFoodFactsChange: (Boolean) -> Unit = {},
    onOpenProductsFactsChange: (Boolean) -> Unit = {},
    rawgKeyCheck: KeyCheck? = null,
    onRawgKeyChange: (String) -> Unit = {},
    onCheckRawgKey: () -> Unit = {},
) {
    var showKey by rememberSaveable { mutableStateOf(false) }
    val keyState = rememberTextFieldState(initialText = settings.tmdbKey)
    val currentOnTmdbKeyChange by rememberUpdatedState(onTmdbKeyChange)
    LaunchedEffect(keyState) {
        snapshotFlow { keyState.text.toString() }
            .drop(1) // Skip the initial value; only react to edits.
            .collect { currentOnTmdbKeyChange(it) }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Settings", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = onBack) { Text("Done") }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Look up title and cover art", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Fills in the title and a picture after a scan. Movies also need a TMDB key.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Spacer(Modifier.width(12.dp))
            Switch(checked = settings.lookupOn, onCheckedChange = onLookupOnChange)
        }

        OutlinedSecureTextField(
            state = keyState,
            label = { Text("TMDB API key or read access token") },
            textObfuscationMode = if (showKey) TextObfuscationMode.Visible else TextObfuscationMode.RevealLastTyped,
            trailingIcon = {
                TextButton(onClick = { showKey = !showKey }) { Text(if (showKey) "Hide" else "Show") }
            },
            modifier = Modifier.fillMaxWidth(),
        )

        if (settings.lookupOn && settings.tmdbKey.isBlank()) {
            Text(
                "Add a TMDB key to look up movies. Books, music and other items work without one.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = onCheckKey, enabled = settings.tmdbKey.isNotBlank() && keyCheck != KeyCheck.Checking) {
                Text("Test key")
            }
            Spacer(Modifier.width(12.dp))
            when (keyCheck) {
                null -> Unit
                KeyCheck.Checking -> Text("Checking…", style = MaterialTheme.typography.bodyMedium)
                KeyCheck.Valid -> Text("Key works", style = MaterialTheme.typography.bodyMedium)
                is KeyCheck.Invalid -> Text(
                    keyCheck.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }

        Text("How to get a key", style = MaterialTheme.typography.titleSmall)
        Text(
            "1. Create a free account at themoviedb.org.\n" +
                "2. Open your account Settings, then API, and request a developer key.\n" +
                "3. Copy the \"API Read Access Token\" (or the shorter \"API Key\") and paste it above.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            "The key is stored only on this phone.",
            style = MaterialTheme.typography.bodySmall,
        )

        HorizontalDivider()

        Text("More barcode databases", style = MaterialTheme.typography.titleMedium)
        Text(
            "Tried when UPCitemdb doesn't know a barcode. Free, no key needed.",
            style = MaterialTheme.typography.bodyMedium,
        )
        SettingSwitch(
            title = "Open Food Facts",
            detail = "Food and drink",
            checked = settings.openFoodFacts,
            onCheckedChange = onOpenFoodFactsChange,
        )
        SettingSwitch(
            title = "Open Products Facts",
            detail = "Toys, household and other products",
            checked = settings.openProductsFacts,
            onCheckedChange = onOpenProductsFactsChange,
        )

        HorizontalDivider()

        Text("How lookups work", style = MaterialTheme.typography.titleSmall)
        Text(
            "Movies: the barcode is sent to UPCitemdb to find the product name (free, about 100 lookups " +
                "a day), then the name is searched on TMDB for the title, year and poster.\n" +
                "Books: the ISBN is looked up on Open Library for the title, author and cover, falling back " +
                "to UPCitemdb.\n" +
                "Music: the barcode is looked up on MusicBrainz for the album, artist and year, with the cover " +
                "from the Cover Art Archive.\n" +
                "Games: the product name is searched on RAWG (needs a key, below) for the title, year, platforms " +
                "and a picture.\n" +
                "Other: UPCitemdb's product name and photo.",
            style = MaterialTheme.typography.bodyMedium,
        )
        HorizontalDivider()

        Text("Video games", style = MaterialTheme.typography.titleSmall)
        Text(
            "Games are looked up on RAWG, which needs a free key.",
            style = MaterialTheme.typography.bodyMedium,
        )
        SecretKeyField(
            initial = settings.rawgKey,
            label = "RAWG API key",
            onChange = onRawgKeyChange,
        )
        KeyTestRow(enabled = settings.rawgKey.isNotBlank(), check = rawgKeyCheck, onCheck = onCheckRawgKey)
        Text("Get a key at rawg.io/apidocs. Stored only on this phone.", style = MaterialTheme.typography.bodySmall)
        HorizontalDivider()

        Text("Identify from photos", style = MaterialTheme.typography.titleSmall)
        Text(
            "Suggests a name for items you photograph instead of scanning.",
            style = MaterialTheme.typography.bodyMedium,
        )
        SecretKeyField(
            initial = settings.anthropicKey,
            label = "Anthropic API key",
            onChange = onAnthropicKeyChange,
        )
        KeyTestRow(enabled = settings.anthropicKey.isNotBlank(), check = anthropicKeyCheck, onCheck = onCheckAnthropicKey)
        Text("Get a key at console.anthropic.com. Stored only on this phone.", style = MaterialTheme.typography.bodySmall)
        HorizontalDivider()

        Text("Troubleshooting", style = MaterialTheme.typography.titleSmall)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Debug log", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Records scans and lookups (keys are hidden) so you can share them when reporting a bug. " +
                        "Crash reports are always saved.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Spacer(Modifier.width(12.dp))
            Switch(checked = settings.debugLog, onCheckedChange = onDebugLogChange)
        }
        Row {
            OutlinedButton(onClick = onShareDebugLog) { Text("Share debug log") }
            Spacer(Modifier.width(12.dp))
            TextButton(onClick = onClearDebugLog) { Text("Clear") }
        }

        if (showDeveloperOptions) {
            HorizontalDivider()

            Text("Developer", style = MaterialTheme.typography.titleSmall)
            Text(
                "Fill the library with sample items for testing. Movie and book covers are found " +
                    "as they scroll into view, so online lookup needs to be on (with a TMDB key for movies). " +
                    "Household objects and computer parts are tagged by room or kind.",
                style = MaterialTheme.typography.bodyMedium,
            )
            for (pair in SampleSet.entries.chunked(2)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    for (set in pair) {
                        OutlinedButton(onClick = { onAddSamples(set) }, modifier = Modifier.weight(1f)) {
                            Text(set.label.replaceFirstChar { it.uppercase() }, maxLines = 1)
                        }
                    }
                }
            }
            TextButton(onClick = onRemoveSamples) { Text("Remove all samples") }
        }

        HorizontalDivider()

        Text(
            "This product uses the TMDB API but is not endorsed or certified by TMDB. " +
                "Barcode data from UPCitemdb, Open Food Facts and Open Products Facts (ODbL).",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun SettingsPreview() {
    HomeLibraryTheme {
        SettingsContent(
            settings = MetadataSettings(lookupOn = true, tmdbKey = ""),
            keyCheck = null,
            onLookupOnChange = {},
            onTmdbKeyChange = {},
            onCheckKey = {},
            onDebugLogChange = {},
            onShareDebugLog = {},
            onClearDebugLog = {},
            onBack = {},
        )
    }
}

/** A titled row with a switch on the right. */
@Composable
private fun SettingSwitch(title: String, detail: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(detail, style = MaterialTheme.typography.bodyMedium)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/** A masked key field that reports edits (not its initial text). */
@Composable
private fun SecretKeyField(initial: String, label: String, onChange: (String) -> Unit) {
    var show by rememberSaveable { mutableStateOf(false) }
    val state = rememberTextFieldState(initialText = initial)
    SaveWhenEdited(state, onChange)
    OutlinedSecureTextField(
        state = state,
        label = { Text(label) },
        textObfuscationMode = if (show) TextObfuscationMode.Visible else TextObfuscationMode.RevealLastTyped,
        trailingIcon = { TextButton(onClick = { show = !show }) { Text(if (show) "Hide" else "Show") } },
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun KeyTestRow(enabled: Boolean, check: KeyCheck?, onCheck: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(onClick = onCheck, enabled = enabled && check != KeyCheck.Checking) { Text("Test key") }
        Spacer(Modifier.width(12.dp))
        when (check) {
            null -> Unit
            KeyCheck.Checking -> Text("Checking\u2026", style = MaterialTheme.typography.bodyMedium)
            KeyCheck.Valid -> Text("Key works", style = MaterialTheme.typography.bodyMedium)
            is KeyCheck.Invalid -> Text(check.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        }
    }
}
