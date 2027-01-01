package com.lumenvid.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.lumenvid.app.ui.AppNavHost
import com.lumenvid.core.theme.LumenvidTheme
import com.lumenvid.domain.repository.ProfileRepository
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var profileRepository: ProfileRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LumenvidTheme(darkTheme = false) {
                AppNavHost(profileRepository = profileRepository)
            }
        }
    }
}
