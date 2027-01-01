package com.lumenvid.app.ui

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.lumenvid.domain.repository.ProfileRepository

@Composable
fun AppNavHost(profileRepository: ProfileRepository) {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = "profiles"
    ) {
        composable("profiles") {
            ProfilePickerScreen(
                profileRepository = profileRepository,
                onProfileActivated = { profileId ->
                    navController.navigate("home/$profileId") {
                        popUpTo("profiles") { inclusive = false }
                    }
                }
            )
        }
        composable("home/{profileId}") { backStackEntry ->
            val profileId = backStackEntry.arguments?.getString("profileId").orEmpty()
            HomeScreen(
                profileRepository = profileRepository,
                profileId = profileId,
                onSwitchProfile = {
                    navController.navigate("profiles") {
                        popUpTo("profiles") { inclusive = true }
                    }
                }
            )
        }
    }
}
