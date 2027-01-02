package com.lumenvid.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.lumenvid.core.theme.LumenvidTheme
import com.lumenvid.domain.model.Profile
import com.lumenvid.domain.repository.ProfileRepository
import kotlinx.coroutines.launch

private data class HomeTab(val labelRes: Int, val statusRes: Int, val icon: androidx.compose.ui.graphics.vector.ImageVector)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    profileRepository: ProfileRepository,
    profileId: String,
    onSwitchProfile: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var profile by remember { mutableStateOf<Profile?>(null) }
    var isDark by remember { mutableStateOf(false) }
    var selectedTab by remember { mutableIntStateOf(0) }

    val tabs = listOf(
        HomeTab(R.string.tab_home, R.string.phase_status_home, Icons.Filled.Home),
        HomeTab(R.string.tab_search, R.string.phase_status_search, Icons.Filled.Search),
        HomeTab(R.string.tab_library, R.string.phase_status_library, Icons.Filled.Star),
        HomeTab(R.string.tab_local, R.string.phase_status_local, Icons.Filled.PlayArrow),
        HomeTab(R.string.tab_settings, R.string.phase_status_settings, Icons.Filled.Settings)
    )

    LaunchedEffect(profileId) {
        profile = profileRepository.getProfile(profileId)
        isDark = profileRepository.readPreference(profileId, "dark_mode", "") == "true"
    }

    val accent = ProfileUiPresets.colorFor(profile?.colorKey ?: "violet")

    LumenvidTheme(darkTheme = isDark) {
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
                                imageVector = ProfileUiPresets.iconFor(profile?.iconKey ?: "person"),
                                contentDescription = profile?.name,
                                tint = Color.White
                            )
                        }
                        Text(
                            text = stringResource(R.string.welcome_profile, profile?.name ?: "..."),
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
                    onCheckedChange = { enabled ->
                        isDark = enabled
                        scope.launch {
                            profileRepository.savePreference(
                                profileId, "dark_mode", enabled.toString()
                            )
                        }
                    }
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
                    text = stringResource(tabs[selectedTab].statusRes),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(16.dp)
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            NavigationBar {
                tabs.forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        icon = { Icon(tab.icon, contentDescription = null, tint = if (selectedTab == index) accent else MaterialTheme.colorScheme.onSurfaceVariant) },
                        label = { Text(stringResource(tab.labelRes)) }
                    )
                }
            }
        }
    }
    }
}
