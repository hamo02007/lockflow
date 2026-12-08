package com.m7md.wallrotator.scheduler

import android.content.Context
import android.content.Intent
import com.m7md.wallrotator.data.rotation.WallpaperRotator
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class RotationAlarmReceiver : HiltBroadcastReceiver() {

    @Inject lateinit var rotator: WallpaperRotator
    @Inject lateinit var scheduler: RotationScheduler
    @Inject lateinit var work: ReceiverWork

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action != ACTION_ROTATE) return
        val pending = goAsync()
        work.launch(pending) {
            rotator.advance()
            scheduler.reschedule(resetTimer = false)
        }
    }

    companion object {
        const val ACTION_ROTATE: String = "com.m7md.wallrotator.action.ROTATE"
    }
}
