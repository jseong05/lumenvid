package com.lumenvid.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.lumenvid.app.R
import com.lumenvid.core.theme.LumenvidTheme
import com.lumenvid.domain.model.Profile
import com.lumenvid.domain.repository.ProfileRepository
import kotlinx.coroutines.launch

@Composable
fun MainScreen(profileRepository: ProfileRepository) {
    val context = LocalContext.current
    var isDark by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    var profile by remember { mutableStateOf<Profile?>(null) }
    var profileLoaded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val active = profileRepository.getActiveProfile()
        profile = active
        profileLoaded = true
    }

    val currentProfile = profile
    val profileText = when {
        !profileLoaded -> stringResource(R.string.profile_loading)
        currentProfile == null -> stringResource(R.string.profile_none)
        else -> stringResource(R.string.profile_state_label, currentProfile.name)
    }

    LumenvidTheme(darkTheme = isDark) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.displayLarge,
                    modifier = Modifier.padding(bottom = 24.dp)
                )

                Text(
                    text = stringResource(R.string.title_phase2),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(bottom = 16.dp)
                )

                Text(text = profileText)

                TextButton(
                    onClick = { isDark = !isDark }
                ) {
                    Text(
                        text = stringResource(R.string.toggle_theme)
                    )
                }

                Button(
                    onClick = {
                        scope.launch {
                            val newProfile = Profile(name = "Default Profile")
                            profileRepository.saveProfile(newProfile)
                            profile = newProfile
                            profileLoaded = true
                        }
                    }
                ) {
                    Text(text = "Create Default Profile")
                }
            }
        }
    }
}
