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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.lumenvid.app.R
import com.lumenvid.app.ui.library.LibraryTab
import com.lumenvid.app.ui.search.SearchTab
import com.lumenvid.app.ui.settings.SettingsTab
import com.lumenvid.app.ui.study.StudySection
import com.lumenvid.app.ui.study.StudyViewModel
import com.lumenvid.domain.model.Profile

private data class HomeTab(val labelRes: Int, val statusRes: Int, val icon: androidx.compose.ui.graphics.vector.ImageVector)

private val homeTabs = listOf(
    HomeTab(R.string.tab_home, R.string.phase_status_home, Icons.Filled.Home),
    HomeTab(R.string.tab_search, R.string.phase_status_search, Icons.Filled.Search),
    HomeTab(R.string.tab_library, R.string.phase_status_library, Icons.Filled.Star),
    HomeTab(R.string.tab_local, R.string.phase_status_local, Icons.Filled.PlayArrow),
    HomeTab(R.string.tab_settings, R.string.phase_status_settings, Icons.Filled.Settings)
)

private const val TAB_HOME = 0
private const val TAB_SEARCH = 1
private const val TAB_LIBRARY = 2
private const val TAB_LOCAL = 3
private const val TAB_SETTINGS = 4

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onSwitchProfile: () -> Unit,
    onOpenYouTubePlayer: (String) -> Unit,
    onOpenLocalPlayer: () -> Unit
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

        is HomeUiState.Success -> HomeScreenContent(
            profile = s.profile,
            isDark = s.isDark,
            selectedTab = selectedTab,
            onSelectTab = viewModel::selectTab,
            onToggleDark = viewModel::setDarkTheme,
            onSwitchProfile = onSwitchProfile,
            onOpenYouTubePlayer = onOpenYouTubePlayer,
            onOpenLocalPlayer = onOpenLocalPlayer
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeScreenContent(
    profile: Profile,
    isDark: Boolean,
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    onToggleDark: (Boolean) -> Unit,
    onSwitchProfile: () -> Unit,
    onOpenYouTubePlayer: (String) -> Unit,
    onOpenLocalPlayer: () -> Unit
) {
    val accent = ProfileUiPresets.colorFor(profile.colorKey)
    val tab = selectedTab.coerceIn(homeTabs.indices)
    // ARCH-06: no LumenvidTheme wrapper here — the global theme is applied once in
    // MainActivity from ThemeController.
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
            // Tab content — hiltViewModel() is scoped to this nav entry, so tab
            // state survives tab switches (UI-01 extension).
            Box(modifier = Modifier.weight(1f)) {
                when (tab) {
                    TAB_HOME -> HomeTabContent(
                        profile = profile,
                        isDark = isDark,
                        onToggleDark = onToggleDark,
                        onSwitchProfile = onSwitchProfile,
                        statusRes = homeTabs[tab].statusRes
                    )
                    TAB_SEARCH -> SearchTab(
                        viewModel = hiltViewModel(),
                        onOpenPlayer = onOpenYouTubePlayer
                    )
                    TAB_LIBRARY -> LibraryTab(
                        viewModel = hiltViewModel(),
                        onOpenPlayer = onOpenYouTubePlayer
                    )
                    TAB_LOCAL -> LocalTabContent(
                        statusRes = homeTabs[tab].statusRes,
                        onOpenLocalPlayer = onOpenLocalPlayer
                    )
                    TAB_SETTINGS -> SettingsTab(homeViewModel = hiltViewModel())
                }
            }
            NavigationBar {
                homeTabs.forEachIndexed { index, tabItem ->
                    NavigationBarItem(
                        selected = tab == index,
                        onClick = { onSelectTab(index) },
                        icon = {
                            Icon(
                                tabItem.icon,
                                contentDescription = null,
                                tint = if (tab == index) {
                                    accent
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        },
                        label = { Text(stringResource(tabItem.labelRes)) }
                    )
                }
            }
        }
    }
}

/** Home tab: dark-mode toggle, switch profile, phase status + Phase 6 study tools. */
@Composable
private fun HomeTabContent(
    profile: Profile,
    isDark: Boolean,
    onToggleDark: (Boolean) -> Unit,
    onSwitchProfile: () -> Unit,
    statusRes: Int
) {
    // Scoped to the home nav entry's SavedStateHandle (profileId), same as HomeViewModel.
    val studyViewModel: StudyViewModel = hiltViewModel()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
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
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.switch_profile))
        }
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp)
        ) {
            Text(
                text = stringResource(statusRes),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(16.dp)
            )
        }
        // Phase 6: Pomodoro study timer + gentle daily watch limit.
        StudySection(
            viewModel = studyViewModel,
            modifier = Modifier.padding(top = 16.dp, bottom = 24.dp)
        )
    }
}

@Composable
private fun LocalTabContent(statusRes: Int, onOpenLocalPlayer: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
        ) {
            Text(
                text = stringResource(statusRes),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(16.dp)
            )
        }
        Button(
            onClick = onOpenLocalPlayer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.open_local_player))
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
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.padding(top = 16.dp)
            )
            Button(onClick = onBack, modifier = Modifier.padding(top = 16.dp)) {
                Text(stringResource(R.string.back_to_profiles))
            }
        }
    }
}
