package com.stillpoint.wuwei

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.stillpoint.wuwei.model.StillpointConfig
import com.stillpoint.wuwei.model.StillpointPrefs
import com.stillpoint.wuwei.schedule.ChimeScheduler
import com.stillpoint.wuwei.ui.StillpointScreen
import com.stillpoint.wuwei.ui.theme.StillpointTheme

class MainActivity : ComponentActivity() {

    private var configState by mutableStateOf(StillpointConfig())

    private val requestNotifPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* User responded to notification permission prompt */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Ask for notification permission on Android 13+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                requestNotifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        val loaded = StillpointPrefs.load(this)
        configState = ChimeScheduler.scheduleNext(this, loaded, forceRecompute = false)

        setContent {
            StillpointTheme(darkTheme = configState.darkMode) {
                StillpointScreen(
                    config = configState,
                    onUpdateConfig = { updated, reschedule ->
                        configState = if (reschedule) {
                            ChimeScheduler.scheduleNext(this, updated, forceRecompute = true)
                        } else {
                            StillpointPrefs.save(this, updated)
                            updated
                        }
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Refresh state in case a background chime fired while app was closed
        configState = StillpointPrefs.load(this)
    }
}
