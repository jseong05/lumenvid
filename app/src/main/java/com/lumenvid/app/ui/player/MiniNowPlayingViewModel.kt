package com.lumenvid.app.ui.player

import androidx.lifecycle.ViewModel
import com.lumenvid.app.player.LocalPlaybackMonitor
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow

/**
 * Phase 8: backs the Mini Now-Playing bar shown above the bottom navigation on
 * Home/Search/Library/Settings. Connects the app-scoped
 * [LocalPlaybackMonitor]; tap on the bar reopens the local player screen.
 */
@HiltViewModel
class MiniNowPlayingViewModel @Inject constructor(
    private val monitor: LocalPlaybackMonitor
) : ViewModel() {

    init {
        monitor.connect()
    }

    val state = monitor.state

    fun playPause() = monitor.playPause()

    fun next() = monitor.next()
}
