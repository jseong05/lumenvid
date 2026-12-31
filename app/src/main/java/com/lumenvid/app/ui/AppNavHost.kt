package com.lumenvid.app.ui

import androidx.compose.material3.Surface
import androidx.compose.navigation.NavHost
import androidx.compose.navigation.composable
import androidx.compose.navigation.rememberNavController
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.lumenvid.domain.repository.ProfileRepository

@Composable
fun AppNavHost(profileRepository: ProfileRepository) {
    val navController = rememberNavController()

    Surface(modifier = Modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = "main"
        ) {
            composable("main") {
                MainScreen(profileRepository = profileRepository)
            }
        }
    }
}
