package com.lumenvid.app.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.lumenvid.app.R
import com.lumenvid.app.ui.HomeUiState
import com.lumenvid.app.ui.HomeViewModel
import com.lumenvid.app.ui.UiMessage
import com.lumenvid.domain.model.ProfileMode

/**
 * Phase 4/7: Settings tab — profile mode selector (GENERAL/STUDY/MUSIC, stored
 * per-profile in DataStore), YouTube API key entry (masked, never logged),
 * study filter toggles, and the existing PIN lock + backup controls. All
 * actions run through the shared HomeViewModel.
 */
@Composable
fun SettingsTab(homeViewModel: HomeViewModel) {
    val uiState by homeViewModel.uiState.collectAsState()
    val apiKeyPresent by homeViewModel.apiKeyPresent.collectAsState()
    val recommendations by homeViewModel.recommendationsEnabled.collectAsState()
    val shortsFilter by homeViewModel.shortsFilterEnabled.collectAsState()
    val profileMode by homeViewModel.profileMode.collectAsState()
    val actionMessage by homeViewModel.actionMessage.collectAsState()

    var pinDialogMode by remember { mutableStateOf<PinDialogMode?>(null) }

    val hasPin = (uiState as? HomeUiState.Success)?.let { !it.profile.pinHash.isNullOrBlank() } == true

    // SAF launchers (Phase 3 Part 2 backup flow, zero storage permissions).
    val success = uiState as? HomeUiState.Success
    val exportFileName = success?.let { s ->
        stringResource(
            R.string.backup_file_name,
            s.profile.name.replace(Regex("[/\\\\:]"), "-")
        )
    } ?: "lumenvid-profile.json"
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> uri?.let(homeViewModel::exportBackup) }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(homeViewModel::importBackup) }

    LaunchedEffect(Unit) {
        if (apiKeyPresent == null) homeViewModel.loadApiKeyState()
        homeViewModel.loadStudyPreferences()
    }

    LaunchedEffect(actionMessage) {
        if (actionMessage != null) {
            kotlinx.coroutines.delay(4000)
            homeViewModel.clearActionMessage()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ProfileModeCard(profileMode, homeViewModel)
        ApiKeyCard(apiKeyPresent, actionMessage, homeViewModel)
        StudyFiltersCard(recommendations, shortsFilter, homeViewModel)
        PinSettingsCard(
            hasPin = hasPin,
            actionMessage = actionMessage,
            onOpenDialog = { pinDialogMode = it }
        )
        BackupCard(
            actionMessage = actionMessage,
            onExport = { exportLauncher.launch(exportFileName) },
            onImport = { importLauncher.launch(arrayOf("application/json")) }
        )
    }

    pinDialogMode?.let { mode ->
        PinDialog(
            mode = mode,
            onDismiss = { pinDialogMode = null },
            onSubmit = { current, new, confirm ->
                when (mode) {
                    PinDialogMode.SET -> homeViewModel.setPin(new, confirm)
                    PinDialogMode.CHANGE -> homeViewModel.changePin(current, new, confirm)
                    PinDialogMode.REMOVE -> homeViewModel.removePin(current)
                }
                pinDialogMode = null
            }
        )
    }
}

private enum class PinDialogMode { SET, CHANGE, REMOVE }

// ---- Profile mode (Phase 7) ----

@Composable
private fun ProfileModeCard(
    selected: ProfileMode,
    homeViewModel: HomeViewModel
) {
    Card {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(R.string.profile_mode_section_title),
                style = MaterialTheme.typography.titleSmall
            )
            Text(
                text = stringResource(R.string.profile_mode_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 8.dp)
            ) {
                ProfileMode.entries.forEach { mode ->
                    FilterChip(
                        selected = selected == mode,
                        onClick = { homeViewModel.setProfileMode(mode) },
                        label = {
                            Text(
                                stringResource(
                                    when (mode) {
                                        ProfileMode.GENERAL -> R.string.profile_mode_general
                                        ProfileMode.STUDY -> R.string.profile_mode_study
                                        ProfileMode.MUSIC -> R.string.profile_mode_music
                                    }
                                )
                            )
                        }
                    )
                }
            }
        }
    }
}

// ---- API key ----

@Composable
private fun ApiKeyCard(
    apiKeyPresent: Boolean?,
    actionMessage: UiMessage?,
    homeViewModel: HomeViewModel
) {
    var input by remember { mutableStateOf("") }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(R.string.api_key_section_title),
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = stringResource(
                    if (apiKeyPresent == true) R.string.api_key_present else R.string.api_key_missing
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                label = { Text(stringResource(R.string.api_key_input_label)) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 12.dp)
            ) {
                Button(
                    onClick = {
                        homeViewModel.saveApiKey(input)
                        input = ""
                    },
                    enabled = input.isNotBlank()
                ) { Text(stringResource(R.string.api_key_save)) }
                OutlinedButton(
                    onClick = {
                        homeViewModel.clearApiKey()
                        input = ""
                    },
                    enabled = apiKeyPresent == true
                ) { Text(stringResource(R.string.api_key_clear)) }
            }
            ActionMessageText(actionMessage)
        }
    }
}

// ---- study filters ----

@Composable
private fun StudyFiltersCard(
    recommendations: Boolean,
    shortsFilter: Boolean,
    homeViewModel: HomeViewModel
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(R.string.study_filters_section_title),
                style = MaterialTheme.typography.titleMedium
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.study_recommendations_toggle))
                    Text(
                        text = stringResource(R.string.study_recommendations_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = recommendations,
                    onCheckedChange = homeViewModel::setRecommendationsEnabled
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.study_shorts_filter_toggle))
                    Text(
                        text = stringResource(R.string.study_shorts_filter_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = shortsFilter,
                    onCheckedChange = homeViewModel::setShortsFilterEnabled
                )
            }
        }
    }
}

// ---- PIN lock (moved from HomeScreen) ----

@Composable
private fun PinSettingsCard(
    hasPin: Boolean,
    actionMessage: UiMessage?,
    onOpenDialog: (PinDialogMode) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(R.string.pin_section_title),
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = stringResource(
                    if (hasPin) R.string.pin_protected_note else R.string.backup_note
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 12.dp)
            ) {
                if (hasPin) {
                    OutlinedButton(onClick = { onOpenDialog(PinDialogMode.CHANGE) }) {
                        Text(stringResource(R.string.pin_change))
                    }
                    OutlinedButton(onClick = { onOpenDialog(PinDialogMode.REMOVE) }) {
                        Text(stringResource(R.string.pin_remove))
                    }
                } else {
                    Button(onClick = { onOpenDialog(PinDialogMode.SET) }) {
                        Text(stringResource(R.string.pin_set))
                    }
                }
            }
            ActionMessageText(actionMessage)
        }
    }
}

@Composable
private fun PinDialog(
    mode: PinDialogMode,
    onDismiss: () -> Unit,
    onSubmit: (current: String, new: String, confirm: String) -> Unit
) {
    var current by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }

    val titleRes = when (mode) {
        PinDialogMode.SET -> R.string.pin_dialog_set
        PinDialogMode.CHANGE -> R.string.pin_dialog_change
        PinDialogMode.REMOVE -> R.string.pin_dialog_remove
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(titleRes)) },
        text = {
            Column {
                if (mode != PinDialogMode.SET) {
                    OutlinedTextField(
                        value = current,
                        onValueChange = { current = it },
                        label = { Text(stringResource(R.string.pin_current)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (mode != PinDialogMode.REMOVE) {
                    OutlinedTextField(
                        value = new,
                        onValueChange = { new = it },
                        label = { Text(stringResource(R.string.pin_new)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                    )
                    OutlinedTextField(
                        value = confirm,
                        onValueChange = { confirm = it },
                        label = { Text(stringResource(R.string.pin_confirm)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                    )
                } else {
                    Text(
                        text = stringResource(R.string.pin_dialog_remove_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = when (mode) {
                    PinDialogMode.SET -> new.isNotEmpty() && confirm.isNotEmpty()
                    PinDialogMode.CHANGE ->
                        current.isNotEmpty() && new.isNotEmpty() && confirm.isNotEmpty()
                    PinDialogMode.REMOVE -> current.isNotEmpty()
                },
                onClick = { onSubmit(current, new, confirm) }
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

// ---- backup (moved from HomeScreen) ----

@Composable
private fun BackupCard(
    actionMessage: UiMessage?,
    onExport: () -> Unit,
    onImport: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(R.string.backup_section_title),
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = stringResource(R.string.backup_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 12.dp)
            ) {
                OutlinedButton(onClick = onExport) {
                    Text(stringResource(R.string.backup_export))
                }
                OutlinedButton(onClick = onImport) {
                    Text(stringResource(R.string.backup_import))
                }
            }
            ActionMessageText(actionMessage)
        }
    }
}

@Composable
internal fun ActionMessageText(message: UiMessage?) {
    message?.let { msg ->
        val text = when (val arg = msg.formatArg) {
            null -> stringResource(msg.res)
            is Int -> stringResource(msg.res, arg)
            else -> stringResource(msg.res, arg)
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 8.dp)
        )
    }
}
