package com.vasilispngs.videoplayer.ui

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.vasilispngs.videoplayer.VideoPlayerApplication
import com.vasilispngs.videoplayer.data.AppPreferences
import com.vasilispngs.videoplayer.data.Library
import com.vasilispngs.videoplayer.data.Playback
import com.vasilispngs.videoplayer.data.PlaybackDao
import com.vasilispngs.videoplayer.data.SelfUpdate
import com.vasilispngs.videoplayer.data.SelfUpdater
import com.vasilispngs.videoplayer.data.ThemeMode
import com.vasilispngs.videoplayer.data.Volume
import com.vasilispngs.videoplayer.data.partitionMountedExisting
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val STOP_TIMEOUT_MILLIS = 5_000L

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(
    private val preferences: AppPreferences,
    library: Library,
    private val playback: PlaybackDao,
    private val selfUpdater: SelfUpdater
) : ViewModel() {
    val volumes: StateFlow<List<Volume>?> = library.volumes.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    val inProgress: StateFlow<List<Playback>?> =
        combine(playback.inProgress(), volumes.filterNotNull()) { rows, mounted -> rows to mounted }
            .mapLatest { (rows, mounted) ->
                val (existing, missing) = rows.partitionMountedExisting(mounted)
                missing.forEach { playback.forget(it.uri) }
                existing
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    val themeMode: StateFlow<ThemeMode?> = preferences.themeMode
        .onStart { preferences.restoreThemeMode() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    val selfUpdate: StateFlow<SelfUpdate> = selfUpdater.status

    val updateConfirmation: StateFlow<Intent?> = selfUpdater.confirmation

    fun forgetPlayback(uri: String) {
        viewModelScope.launch { playback.forget(uri) }
    }

    fun setThemeMode(mode: ThemeMode) {
        if (themeMode.value == mode) return
        viewModelScope.launch { preferences.setThemeMode(mode) }
    }

    fun checkSelfUpdate() = selfUpdater.check()

    fun updateApp() = selfUpdater.update()

    fun updateConfirmationShown(intent: Intent) = selfUpdater.confirmationShown(intent)

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as VideoPlayerApplication).container
                HomeViewModel(container.preferences, container.library, container.playback, container.selfUpdater)
            }
        }
    }
}
