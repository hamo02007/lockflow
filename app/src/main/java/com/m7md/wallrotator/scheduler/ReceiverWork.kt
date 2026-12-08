package com.m7md.wallrotator.scheduler

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.annotation.CallSuper
import com.m7md.wallrotator.core.di.ApplicationScope
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Concrete base so Hilt receivers can call super.onReceive (BroadcastReceiver's is abstract). */
abstract class HiltBroadcastReceiver : BroadcastReceiver() {
    @CallSuper
    override fun onReceive(context: Context, intent: Intent) = Unit
}

/** Runs suspend work from a receiver with goAsync(), always calling finish(). */
@Singleton
class ReceiverWork @Inject constructor(
    @ApplicationScope private val scope: CoroutineScope,
) {
    fun launch(pending: BroadcastReceiver.PendingResult, block: suspend () -> Unit) {
        scope.launch {
            try {
                block()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                Log.w(TAG, "Receiver work failed", error)
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        const val TAG = "ReceiverWork"
    }
}
