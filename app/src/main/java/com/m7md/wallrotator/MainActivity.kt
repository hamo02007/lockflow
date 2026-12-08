package com.m7md.wallrotator

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import com.m7md.wallrotator.notifications.NotificationAccess
import com.m7md.wallrotator.ui.navigation.LockFlowApp
import com.m7md.wallrotator.ui.theme.LockFlowTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Android 15 enforces edge-to-edge; Scaffold insets handle the system bars.
        enableEdgeToEdge()
        NotificationAccess.requestRebindIfGranted(this)
        setContent {
            LockFlowTheme {
                LockFlowApp(modifier = Modifier.fillMaxSize())
            }
        }
    }
}
