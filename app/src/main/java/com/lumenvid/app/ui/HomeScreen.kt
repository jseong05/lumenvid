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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lumenvid.app.R
import com.lumenvid.domain.model.Profile

private data class HomeTab(val labelRes: Int, val statusRes: Int, val icon: androidx.compose.ui.graphics.vector.ImageVector)

private val homeTabs = listOf(
    HomeTab(R.string.tab_home, R.string.phase_status_home, Icons.Filled.Home),
    HomeTab(R.string.tab_search, R.string.phase_status_search, Icons.Filled.Search),
    HomeTab(R.string.tab_library, R.string.phase_status_library, Icons.Filled.Star),
    HomeTab(R.string.tab_local, R.string.phase_status_local, Icons.Filled.PlayArrow),
    HomeTab(R.string.tab_settings, R.string.phase_status_settings, Icons.Filled.Settings)
)

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onSwitchProfile: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val selectedTab by viewModel.selectedTab.collectAsState()

    when (val s = state) {
        // UI-03
        HomeUiState.Loading -> LoadingState()

        // ARCH-05 / UI-04: deleted or invalid profileId -> recoverable error UI.
        HomeUiState.ProfileNotFound -> ProfileNotFoundState(onBack = onSwitchProfile)

        // ARCH-04: DB/DataStore failure -> user-facing message + retry.
        is HomeUiState.Error -> ErrorState(messageRes = s.messageRes, onRetry = viewModel::load)

        is HomeUiState.Success -> HomeContent(
            profile = s.profile,
            isDark = s.isDark,
            selectedTab = selectedTab,
            onSelectTab = viewModel::selectTab,
            onToggleDark = viewModel::setDarkTheme,
            onSwitchProfile = onSwitchProfile
        )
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
    onSwitchProfile: () -> Unit
) {
    val accent = ProfileUiPresets.colorFor(profile.colorKey)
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
                    text = stringResource(homeTabs[selectedTab.coerceIn(homeTabs.indices)].statusRes),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(16.dp)
                )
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
}
