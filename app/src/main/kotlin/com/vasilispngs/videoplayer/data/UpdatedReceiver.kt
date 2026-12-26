package com.vasilispngs.videoplayer.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.vasilispngs.videoplayer.VideoPlayerApplication
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class UpdatedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val pending = goAsync()
        (context.applicationContext as VideoPlayerApplication).scope.launch(Dispatchers.IO) {
            try {
                if (context.consumeSelfUpdate()) context.notifyUpdated()
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
            } finally {
                pending.finish()
            }
        }
    }
}
