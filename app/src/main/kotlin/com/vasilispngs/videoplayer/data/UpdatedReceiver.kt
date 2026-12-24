package com.vasilispngs.videoplayer.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class UpdatedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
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
