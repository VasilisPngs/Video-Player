package com.vasilispngs.videoplayer.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vasilispngs.videoplayer.data.Entry
import com.vasilispngs.videoplayer.data.ErrorCode
import com.vasilispngs.videoplayer.data.Library
import com.vasilispngs.videoplayer.data.Playback
import com.vasilispngs.videoplayer.data.PlaybackDao
import com.vasilispngs.videoplayer.data.errorCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val STOP_TIMEOUT_MILLIS = 5_000L

sealed interface Listing {
    data object Loading : Listing
    data class Loaded(val entries: List<Entry>) : Listing
    data class Failed(val code: ErrorCode) : Listing
}

class FolderViewModel(
    private val folder: Uri,
    private val library: Library,
    playback: PlaybackDao
) : ViewModel() {
    private val state = MutableStateFlow<Listing>(Listing.Loading)

    val listing: StateFlow<Listing> = state.asStateFlow()

    val progress: StateFlow<Map<Pair<String, Long>, Playback>> = playback.all()
        .map { rows -> rows.associateBy { it.uri to it.size } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyMap())

    init {
        viewModelScope.launch {
            library.volumes.collectLatest { load() }
        }
    }

    private suspend fun load() {
        state.value = try {
            Listing.Loaded(library.list(folder))
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Listing.Failed(exception.errorCode())
        }
    }
}
