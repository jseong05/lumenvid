package com.lumenvid.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lumenvid.app.R
import com.lumenvid.domain.model.Profile
import kotlinx.coroutines.delay

private data class HomeTab(val labelRes: Int, val statusRes: Int, val icon: androidx.compose.ui.graphics.vector.ImageVector)

private val homeTabs = listOf(
    HomeTab(R.string.tab_home, R.string.phase_status_home, Icons.Filled.Home),
    HomeTab(R.string.tab_search, R.string.phase_status_search, Icons.Filled.Search),
    HomeTab(R.string.tab_library, R.string.phase_status_library, Icons.Filled.Star),
    HomeTab(R.string.tab_local, R.string.phase_status_local, Icons.Filled.PlayArrow),
    HomeTab(R.string.tab_settings, R.string.phase_status_settings, Icons.Filled.Settings)
)

private const val SETTINGS_TAB_INDEX = 4

private enum class PinDialogMode { SET, CHANGE, REMOVE }

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onSwitchProfile: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val selectedTab by viewModel.selectedTab.collectAsState()
    val actionMessage by viewModel.actionMessage.collectAsState()

    // Phase 3 Part 2: SAF launchers — zero storage permissions needed.
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> uri?.let(viewModel::exportBackup) }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(viewModel::importBackup) }

    when (val s = state) {
        // UI-03
        HomeUiState.Loading -> LoadingState()

        // ARCH-05 / UI-04: deleted or invalid profileId -> recoverable error UI.
        HomeUiState.ProfileNotFound -> ProfileNotFoundState(onBack = onSwitchProfile)

        // ARCH-04: DB/DataStore failure -> user-facing message + retry.
        is HomeUiState.Error -> ErrorState(messageRes = s.messageRes, onRetry = viewModel::load)

        is HomeUiState.Success -> {
            // Computed in composable context — stringResource is not callable
            // inside the non-composable SAF callback below.
            val exportFileName = stringResource(
                R.string.backup_file_name,
                s.profile.name.replace(Regex("[/\\\\:]"), "-")
            )
            HomeContent(
                profile = s.profile,
                isDark = s.isDark,
                selectedTab = selectedTab,
                onSelectTab = viewModel::selectTab,
                onToggleDark = viewModel::setDarkTheme,
                onSwitchProfile = onSwitchProfile,
                hasPin = !s.profile.pinHash.isNullOrBlank(),
                actionMessage = actionMessage,
                onExportBackup = { exportLauncher.launch(exportFileName) },
                onImportBackup = { importLauncher.launch(arrayOf("application/json")) },
                onSetPin = viewModel::setPin,
                onChangePin = viewModel::changePin,
                onRemovePin = viewModel::removePin,
                onClearMessage = viewModel::clearActionMessage
            )
        }
    }
}

@Composable
private fun ProfileNotFoundState(onBack: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.Filled.Person,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(48.dp)
            )
            Text(
                text = stringResource(R.string.profile_not_found),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 16.dp)
            )
            Button(onClick = onBack, modifier = Modifier.padding(top = 16.dp)) {
                Text(stringResource(R.string.back_to_profiles))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeContent(
    profile: Profile,
    isDark: Boolean,
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    onToggleDark: (Boolean) -> Unit,
    onSwitchProfile: () -> Unit,
    hasPin: Boolean,
    actionMessage: UiMessage?,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onSetPin: (String, String) -> Unit,
    onChangePin: (String, String, String) -> Unit,
    onRemovePin: (String) -> Unit,
    onClearMessage: () -> Unit
) {
    val accent = ProfileUiPresets.colorFor(profile.colorKey)
    var pinDialogMode by remember { mutableStateOf<PinDialogMode?>(null) }
    // ARCH-06: no LumenvidTheme wrapper here — the global theme is applied once in
    // MainActivity from ThemeController, so there is no nested/duplicate theme and
    // no flash when the dark preference flips during profile switch.
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .background(accent, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = ProfileUiPresets.iconFor(profile.iconKey),
                                contentDescription = profile.name,
                                tint = Color.White
                            )
                        }
                        Text(
                            text = stringResource(R.string.welcome_profile, profile.name),
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.padding(start = 12.dp)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.dark_mode),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = isDark,
                    onCheckedChange = onToggleDark
                )
            }
            Button(
                onClick = onSwitchProfile,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Text(stringResource(R.string.switch_profile))
            }
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Text(
                    // coerceIn guards against a stale restored tab index (state
                    // restoration or future tab-count changes must never crash).
                    text = stringResource(
                        homeTabs[selectedTab.coerceIn(homeTabs.indices)].statusRes
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(16.dp)
                )
            }
            if (selectedTab == SETTINGS_TAB_INDEX) {
                PinSettingsCard(
                    hasPin = hasPin,
                    actionMessage = actionMessage,
                    onOpenDialog = { pinDialogMode = it }
                )
                BackupCard(
                    actionMessage = actionMessage,
                    onExport = onExportBackup,
                    onImport = onImportBackup
                )
                // Transient feedback auto-clears so it cannot go stale.
                LaunchedEffect(actionMessage) {
                    if (actionMessage != null) {
                        delay(4000)
                        onClearMessage()
                    }
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            NavigationBar {
                homeTabs.forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = { onSelectTab(index) },
                        icon = {
                            Icon(
                                tab.icon,
                                contentDescription = null,
                                tint = if (selectedTab == index) {
                                    accent
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        },
                        label = { Text(stringResource(tab.labelRes)) }
                    )
                }
            }
        }
    }

    pinDialogMode?.let { mode ->
        PinDialog(
            mode = mode,
            onDismiss = { pinDialogMode = null },
            onSubmit = { current, new, confirm ->
                when (mode) {
                    PinDialogMode.SET -> onSetPin(new, confirm)
                    PinDialogMode.CHANGE -> onChangePin(current, new, confirm)
                    PinDialogMode.REMOVE -> onRemovePin(current)
                }
                pinDialogMode = null
            }
        )
    }
}

/** PROFILE-04: PIN setup / change / remove controls for the current profile. */
@Composable
private fun PinSettingsCard(
    hasPin: Boolean,
    actionMessage: UiMessage?,
    onOpenDialog: (PinDialogMode) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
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

/** Phase 3 Part 2: local-first export/import via SAF. */
@Composable
private fun BackupCard(
    actionMessage: UiMessage?,
    onExport: () -> Unit,
    onImport: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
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
private fun ActionMessageText(message: UiMessage?) {
    message?.let { msg ->
        val text = msg.formatArg?.let { arg -> stringResource(msg.res, arg) }
            ?: stringResource(msg.res)
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 8.dp)
        )
    }
}

/**
 * PROFILE-04 dialog: SET (new + confirm), CHANGE (current + new + confirm) and
 * REMOVE (current only). Fields use a numeric-password keyboard; validation of
 * format/mismatch happens in the ViewModel.
 */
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
