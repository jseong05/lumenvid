package com.lumenvid.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.lumenvid.app.ui.player.LocalPlayerScreen
import com.lumenvid.app.ui.player.LocalPlayerViewModel
import com.lumenvid.app.ui.player.YouTubePlayerScreen
import com.lumenvid.app.ui.player.YouTubePlayerViewModel

@Composable
fun AppNavHost(
    pendingRoute: String? = null,
    onPendingRouteConsumed: () -> Unit = {}
) {
    val navController = rememberNavController()

    // Phase 8: share-to-lumenvid — MainActivity resolved the active profile and
    // the shared video id; navigate as soon as the graph is up.
    LaunchedEffect(pendingRoute) {
        pendingRoute?.let { route ->
            navController.navigate(route)
            onPendingRouteConsumed()
        }
    }

    NavHost(
        navController = navController,
        startDestination = "profiles"
    ) {
        composable("profiles") {
            val viewModel: ProfilePickerViewModel = hiltViewModel()
            ProfilePickerScreen(
                viewModel = viewModel,
                onProfileActivated = { profileId ->
                    navController.navigate("home/$profileId") {
                        popUpTo("profiles") { inclusive = false }
                    }
                }
            )
        }
        // ARCH-05: profileId is delivered to HomeViewModel via SavedStateHandle.
        // A missing/blank/deleted id resolves to the ProfileNotFound state UI with
        // a way back, instead of crashing, hanging on Loading, or showing garbage.
        composable("home/{profileId}") { backStackEntry ->
            val profileId = backStackEntry.arguments?.getString("profileId").orEmpty()
            val viewModel: HomeViewModel = hiltViewModel()
            HomeScreen(
                viewModel = viewModel,
                onSwitchProfile = {
                    navController.navigate("profiles") {
                        // Inclusive pop keeps the back stack clean: back from the
                        // picker exits the app instead of returning to a dead home.
                        popUpTo("profiles") { inclusive = true }
                    }
                },
                onOpenYouTubePlayer = { videoId ->
                    navController.navigate("player/youtube/$profileId/$videoId")
                },
                onOpenLocalPlayer = {
                    navController.navigate("player/local/$profileId")
                }
            )
        }
        // Phase 5: official YouTube IFrame WebView player (profileId preserved
        // as a route arg so watch positions stay per-profile).
        composable(
            route = "player/youtube/{profileId}/{videoId}",
            arguments = listOf(
                navArgument("profileId") { type = NavType.StringType },
                navArgument("videoId") { type = NavType.StringType }
            )
        ) {
            val viewModel: YouTubePlayerViewModel = hiltViewModel()
            YouTubePlayerScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() }
            )
        }
        // Phase 5: local media player (Media3 + LocalMediaService background).
        composable(
            route = "player/local/{profileId}",
            arguments = listOf(
                navArgument("profileId") { type = NavType.StringType }
            )
        ) {
            val viewModel: LocalPlayerViewModel = hiltViewModel()
            LocalPlayerScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() }
            )
        }
    }
}
