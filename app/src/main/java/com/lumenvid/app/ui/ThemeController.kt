package com.lumenvid.app.ui

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * ARCH-06: single owner of the app-wide dark-theme flag so the theme is applied
 * exactly once (in MainActivity) instead of nested LumenvidTheme wrappers per
 * screen (duplicate wrappers caused a visible theme flash on profile switch).
 *
 * @Singleton makes MainActivity / ViewModels share one instance. ViewModels set
 * it BEFORE navigation (activation / load), which minimizes the initial flash.
 */
@Singleton
class ThemeController @Inject constructor() {

    private val _darkTheme = MutableStateFlow(false)
    val darkTheme: StateFlow<Boolean> = _darkTheme.asStateFlow()

    fun setDarkTheme(enabled: Boolean) {
        _darkTheme.value = enabled
    }
}
