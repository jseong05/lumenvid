package com.lumenvid.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.lumenvid.app.R
import com.lumenvid.domain.model.Profile
import com.lumenvid.domain.model.ProfileMode
import com.lumenvid.domain.model.ProfileNameValidator
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfilePickerScreen(
    viewModel: ProfilePickerViewModel,
    onProfileActivated: (String) -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val pinGate by viewModel.pinGate.collectAsState()
    var editingProfile by remember { mutableStateOf<Profile?>(null) }
    var deletingProfile by remember { mutableStateOf<Profile?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    // Delete-dialog "export first" option: the SAF picker fires after the dialog
    // closes, so the pending deletion target must survive in state.
    var pendingDeleteAfterExport by remember { mutableStateOf<Profile?>(null) }

    val createBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val target = pendingDeleteAfterExport
        pendingDeleteAfterExport = null
        if (uri != null && target != null) {
            viewModel.exportThenDelete(target.id, uri)
        }
        // uri == null -> the user cancelled the SAF picker -> deletion aborted.
    }

    Scaffold(
        topBar = {
            Column(
                // STATUS BAR FIX: this is a CUSTOM topBar, so Material 3 Scaffold
                // does NOT pad it (unlike TopAppBar, which applies status-bar
                // insets itself). With enableEdgeToEdge() the window draws behind
                // the system bars, so without this padding the "lumenvid" title
                // sat under the clock/icons. statusBarsPadding() pushes the
                // header below the status bar; innerPadding then keeps the list
                // clear of it too, on both screens.
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(top = 16.dp, start = 16.dp, end = 16.dp)
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.displayLarge
                )
                Text(
                    text = stringResource(R.string.title_profiles),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showCreateDialog = true }) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.create_profile))
            }
        }
    ) { innerPadding ->
        Surface(modifier = Modifier.fillMaxSize()) {
            when (val s = state) {
                ProfilePickerUiState.Loading ->
                    LoadingState(modifier = Modifier.padding(innerPadding))

                is ProfilePickerUiState.Error ->
                    ErrorState(
                        messageRes = s.messageRes,
                        onRetry = viewModel::load,
                        modifier = Modifier.padding(innerPadding)
                    )

                is ProfilePickerUiState.Success -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (s.profiles.isEmpty()) {
                            item {
                                // Phase 8 polish: friendly, icon-led empty state.
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 32.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Person,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(56.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.profile_none),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                        modifier = Modifier.padding(top = 12.dp)
                                    )
                                }
                            }
                        }
                        items(s.profiles, key = { it.id }) { profile ->
                            ProfileCard(
                                profile = profile,
                                onSelect = {
                                    viewModel.onProfileSelected(profile.id) {
                                        onProfileActivated(profile.id)
                                    }
                                },
                                onEdit = { editingProfile = profile },
                                onDelete = { deletingProfile = profile }
                            )
                        }
                        item { Spacer(modifier = Modifier.height(72.dp)) }
                    }
                }
            }
        }
    }

    if (showCreateDialog || editingProfile != null) {
        val existing = (state as? ProfilePickerUiState.Success)?.profiles.orEmpty()
        ProfileEditDialog(
            initial = editingProfile,
            viewModel = viewModel,
            // PROFILE-02: duplicate-name check excludes the profile being edited.
            existingNames = existing.filter { it.id != editingProfile?.id }.map { it.name },
            onDismiss = {
                showCreateDialog = false
                editingProfile = null
            },
            onSave = { profile, mode ->
                viewModel.saveProfileWithMode(profile, mode) {
                    showCreateDialog = false
                    editingProfile = null
                }
            }
        )
    }

    deletingProfile?.let { target ->
        var exportFirst by remember(target.id) { mutableStateOf(false) }
        // Computed in composable context — stringResource is not callable inside
        // the confirm button's non-composable onClick lambda.
        val backupFileName = stringResource(
            R.string.backup_file_name,
            target.name.replace(Regex("[/\\\\:]"), "-")
        )
        AlertDialog(
            onDismissRequest = { deletingProfile = null },
            title = { Text(stringResource(R.string.delete_profile_title)) },
            text = {
                Column {
                    Text(stringResource(R.string.delete_profile_message, target.name))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 8.dp)
                    ) {
                        Checkbox(
                            checked = exportFirst,
                            onCheckedChange = { exportFirst = it }
                        )
                        Text(
                            text = stringResource(R.string.delete_export_first),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    deletingProfile = null
                    if (exportFirst) {
                        pendingDeleteAfterExport = target
                        createBackupLauncher.launch(backupFileName)
                    } else {
                        viewModel.deleteProfile(target.id)
                    }
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = { deletingProfile = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    pinGate?.let { gate ->
        PinGateDialog(
            gate = gate,
            onSubmit = { pin -> viewModel.submitPin(pin) { onProfileActivated(gate.profileId) } },
            onDismiss = viewModel::dismissPinGate
        )
    }
}

/**
 * PROFILE-04: gate dialog shown when entering a PIN-protected profile. Shows
 * attempts left after wrong tries and a live countdown during the brute-force
 * cooldown (submit disabled while counting down).
 */
@Composable
private fun PinGateDialog(
    gate: PinGateUi,
    onSubmit: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var pin by remember(gate.profileId) { mutableStateOf("") }
    var cooldownSec by remember(gate.cooldownToken) {
        mutableIntStateOf(gate.cooldownRemainingSec)
    }

    LaunchedEffect(gate.cooldownToken) {
        while (cooldownSec > 0) {
            delay(1000)
            cooldownSec -= 1
        }
    }

    val errorMessage = gate.errorRes?.let { res ->
        gate.errorArg?.let { arg -> stringResource(res, arg) } ?: stringResource(res)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(R.string.pin_gate_title, gate.profileName))
        },
        text = {
            Column {
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it },
                    label = { Text(stringResource(R.string.pin_enter)) },
                    singleLine = true,
                    isError = errorMessage != null,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    supportingText = if (errorMessage != null) {
                        { Text(errorMessage) }
                    } else {
                        null
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = pin.isNotEmpty() && cooldownSec <= 0,
                onClick = { onSubmit(pin) }
            ) {
                Text(
                    if (cooldownSec > 0) {
                        stringResource(R.string.pin_locked_out, cooldownSec)
                    } else {
                        stringResource(R.string.pin_unlock)
                    }
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

@Composable
private fun ProfileCard(
    profile: Profile,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val accent = ProfileUiPresets.colorFor(profile.colorKey)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(accent, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = ProfileUiPresets.iconFor(profile.iconKey),
                    contentDescription = profile.name,
                    tint = Color.White
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 16.dp)
            ) {
                Text(text = profile.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = if (profile.isActive) {
                        stringResource(R.string.active_profile)
                    } else {
                        stringResource(R.string.tap_to_enter)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (profile.isActive) accent else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onEdit) {
                Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.edit))
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.delete))
            }
        }
    }
}

@Composable
private fun ProfileEditDialog(
    initial: Profile?,
    viewModel: ProfilePickerViewModel,
    existingNames: List<String>,
    onDismiss: () -> Unit,
    onSave: (Profile, ProfileMode) -> Unit
) {
    // PROFILE-03: key dialog state by the edited profile's id so opening the dialog
    // for a different profile can never show stale values from a previous one.
    var name by remember(initial?.id) { mutableStateOf(initial?.name.orEmpty()) }
    var colorKey by remember(initial?.id) { mutableStateOf(initial?.colorKey ?: "violet") }
    var iconKey by remember(initial?.id) { mutableStateOf(initial?.iconKey ?: "person") }
    var mode by remember(initial?.id) { mutableStateOf(ProfileMode.GENERAL) }
    var submitted by remember(initial?.id) { mutableStateOf(false) }

    // Phase 8: editing an existing profile loads its CURRENT mode.
    LaunchedEffect(initial?.id) {
        initial?.let { viewModel.loadProfileMode(it.id) { loaded -> mode = loaded } }
    }

    // PROFILE-01/02: inline validation; errors surface after a Save attempt (or once
    // submitted, live as the user keeps typing).
    val validationError = ProfileNameValidator.validate(name, existingNames)
    val errorMessage = if (submitted) {
        when (validationError) {
            ProfileNameValidator.Error.BLANK ->
                stringResource(R.string.profile_name_error_blank)
            ProfileNameValidator.Error.TOO_LONG ->
                stringResource(
                    R.string.profile_name_error_too_long,
                    ProfileNameValidator.MAX_LENGTH
                )
            ProfileNameValidator.Error.DUPLICATE ->
                stringResource(R.string.profile_name_error_duplicate)
            null -> null
        }
    } else {
        null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (initial == null) {
                    stringResource(R.string.create_profile)
                } else {
                    stringResource(R.string.edit_profile)
                }
            )
        },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.profile_name)) },
                    singleLine = true,
                    isError = errorMessage != null,
                    supportingText = if (errorMessage != null) {
                        { Text(errorMessage) }
                    } else {
                        null
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = stringResource(R.string.color_label),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(top = 16.dp, bottom = 8.dp)
                )
                // Phase 7 polish: LazyRow so narrow screens scroll instead of
                // squishing/clipping; uniform 36 dp swatches + selected ring.
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ProfileUiPresets.colorPresets, key = { it.key }) { preset ->
                        val selected = colorKey == preset.key
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .background(preset.color, CircleShape)
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.outline
                                    },
                                    shape = CircleShape
                                )
                                .clickable { colorKey = preset.key }
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.icon_label),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(top = 16.dp, bottom = 8.dp)
                )
                // Phase 7 polish: was a single Row — 7 uniform-size icon buttons
                // overflowed the dialog width, squishing icon 6 and clipping icon
                // 7 on narrow phones. LazyRow scrolls; every hit target is a fixed
                // 48 dp circle with a crisp selected-state highlight.
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ProfileUiPresets.iconPresets, key = { it.key }) { preset ->
                        val selected = iconKey == preset.key
                        val accent = ProfileUiPresets.colorFor(colorKey)
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .background(
                                    color = if (selected) {
                                        accent.copy(alpha = 0.18f)
                                    } else {
                                        Color.Transparent
                                    },
                                    shape = CircleShape
                                )
                                .border(
                                    width = if (selected) 2.dp else 0.dp,
                                    color = if (selected) {
                                        accent
                                    } else {
                                        Color.Transparent
                                    },
                                    shape = CircleShape
                                )
                                .clickable { iconKey = preset.key },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = preset.icon,
                                contentDescription = preset.key,
                                tint = if (selected) {
                                    accent
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }

                // Phase 8: per-profile mode, chosen right at creation/edit.
                Text(
                    text = stringResource(R.string.profile_mode_section_title),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(top = 16.dp, bottom = 8.dp)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProfileMode.entries.forEach { candidate ->
                        FilterChip(
                            selected = mode == candidate,
                            onClick = { mode = candidate },
                            label = {
                                Text(
                                    stringResource(
                                        when (candidate) {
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
        },
        confirmButton = {
            TextButton(
                onClick = {
                    submitted = true
                    val trimmed = name.trim()
                    if (ProfileNameValidator.validate(trimmed, existingNames) == null) {
                        onSave(
                            (initial ?: Profile(name = trimmed)).copy(
                                name = trimmed,
                                colorKey = colorKey,
                                iconKey = iconKey
                            ),
                            mode
                        )
                    }
                }
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}
