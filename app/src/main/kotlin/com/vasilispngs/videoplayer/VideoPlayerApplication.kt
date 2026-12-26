package com.vasilispngs.videoplayer

import android.app.Application
import android.content.Context
import android.net.http.HttpEngine
import androidx.compose.foundation.ComposeFoundationFlags
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.material3.ComposeMaterial3Flags
import androidx.compose.material3.ExperimentalMaterial3Api
import com.vasilispngs.videoplayer.data.AppDatabase
import com.vasilispngs.videoplayer.data.AppPreferences
import com.vasilispngs.videoplayer.data.Library
import com.vasilispngs.videoplayer.data.Playback
import com.vasilispngs.videoplayer.data.SelfUpdater
import com.vasilispngs.videoplayer.data.Thumbnails
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

private const val STOP_TIMEOUT_MILLIS = 5_000L

class VideoPlayerApplication : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val containerLazy = lazy { AppContainer(this, scope) }
    val container: AppContainer
        get() = containerLazy.value

    @OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
    override fun onCreate() {
        super.onCreate()
        ComposeFoundationFlags.isLazyLayoutBringIntoViewContentPaddingEnabled = true
        ComposeMaterial3Flags.isSnackbarStylingFixEnabled = true
        ComposeMaterial3Flags.isPrecisionPointerComponentSizingEnabled = true
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_UI_HIDDEN && containerLazy.isInitialized()) {
            container.thumbnails.trimMemory()
        }
    }
}

class AppContainer(
    context: Context,
    val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
) {
    private val database = AppDatabase.create(context)
    private val http by lazy { HttpEngine.Builder(context).build() }

    val preferences = AppPreferences(context)
    val playback = database.playback()
    val progress: StateFlow<Map<Pair<String, Long>, Playback>> = playback.all()
        .map { rows -> rows.associateBy { it.uri to it.size } }
        .stateIn(scope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyMap())
    val library = Library(context)
    val thumbnails = Thumbnails(context)
    val selfUpdater = SelfUpdater(context, scope, { http.openConnection(it) })
}

val Context.appContainer: AppContainer
    get() = (applicationContext as VideoPlayerApplication).container
