package com.lumenvid.app.ui

import androidx.compose.runtime.Composable
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController

@Composable
fun AppNavHost() {
    val navController = rememberNavController()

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
        composable("home/{profileId}") {
            val viewModel: HomeViewModel = hiltViewModel()
            HomeScreen(
                viewModel = viewModel,
                onSwitchProfile = {
                    navController.navigate("profiles") {
                        // Inclusive pop keeps the back stack clean: back from the
                        // picker exits the app instead of returning to a dead home.
                        popUpTo("profiles") { inclusive = true }
                    }
                }
            )
        }
    }
}
