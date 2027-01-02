package com.lumenvid.app.ui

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.lumenvid.app.R
import com.lumenvid.domain.model.Profile
import com.lumenvid.domain.model.ProfileNameValidator
import com.lumenvid.domain.repository.ProfileRepository
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfilePickerScreen(
    profileRepository: ProfileRepository,
    onProfileActivated: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var profiles by remember { mutableStateOf<List<Profile>>(emptyList()) }
    var editingProfile by remember { mutableStateOf<Profile?>(null) }
    var deletingProfile by remember { mutableStateOf<Profile?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }

    suspend fun reload() {
        profiles = profileRepository.getAllProfiles()
    }

    LaunchedEffect(Unit) { reload() }

    Scaffold(
        topBar = {
            Column(modifier = Modifier.padding(top = 16.dp, start = 16.dp, end = 16.dp)) {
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
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (profiles.isEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.profile_none),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(vertical = 24.dp)
                        )
                    }
                }
                items(profiles, key = { it.id }) { profile ->
                    ProfileCard(
                        profile = profile,
                        onSelect = {
                            scope.launch {
                                // DATA-06: only navigate when activation actually succeeded.
                                profileRepository.setActiveProfile(profile.id)
                                    .onSuccess { onProfileActivated(profile.id) }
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

    if (showCreateDialog || editingProfile != null) {
        ProfileEditDialog(
            initial = editingProfile,
            // PROFILE-02: duplicate-name check excludes the profile being edited.
            existingNames = profiles.filter { it.id != editingProfile?.id }.map { it.name },
            onDismiss = {
                showCreateDialog = false
                editingProfile = null
            },
            onSave = { profile ->
                scope.launch {
                    profileRepository.saveProfile(profile)
                    reload()
                    showCreateDialog = false
                    editingProfile = null
                }
            }
        )
    }

    deletingProfile?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingProfile = null },
            title = { Text(stringResource(R.string.delete_profile_title)) },
            text = { Text(stringResource(R.string.delete_profile_message, target.name)) },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        profileRepository.deleteProfile(target.id)
                        reload()
                        deletingProfile = null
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
    existingNames: List<String>,
    onDismiss: () -> Unit,
    onSave: (Profile) -> Unit
) {
    // PROFILE-03: key dialog state by the edited profile's id so opening the dialog
    // for a different profile can never show stale values from a previous one.
    var name by remember(initial?.id) { mutableStateOf(initial?.name.orEmpty()) }
    var colorKey by remember(initial?.id) { mutableStateOf(initial?.colorKey ?: "violet") }
    var iconKey by remember(initial?.id) { mutableStateOf(initial?.iconKey ?: "person") }
    var submitted by remember(initial?.id) { mutableStateOf(false) }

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
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProfileUiPresets.colorPresets.forEach { preset ->
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .background(preset.color, CircleShape)
                                .border(
                                    width = if (colorKey == preset.key) 3.dp else 1.dp,
                                    color = if (colorKey == preset.key) {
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
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    ProfileUiPresets.iconPresets.forEach { preset ->
                        IconButton(onClick = { iconKey = preset.key }) {
                            Icon(
                                imageVector = preset.icon,
                                contentDescription = preset.key,
                                tint = if (iconKey == preset.key) {
                                    ProfileUiPresets.colorFor(colorKey)
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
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
                            )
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
