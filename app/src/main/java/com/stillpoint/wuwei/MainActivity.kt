package com.stillpoint.wuwei

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.stillpoint.wuwei.audio.ChimeSynthesizer
import com.stillpoint.wuwei.model.StillpointConfig
import com.stillpoint.wuwei.model.StillpointPrefs
import com.stillpoint.wuwei.schedule.ChimeScheduler
import com.stillpoint.wuwei.ui.StillpointScreen
import com.stillpoint.wuwei.ui.theme.StillpointTheme

class MainActivity : ComponentActivity() {

    companion object {
        const val EXTRA_FROM_CHIME = "extra_from_chime"
        const val EXTRA_PROMPT_TEXT = "extra_prompt_text"
    }

    private var configState by mutableStateOf(StillpointConfig())
    private var incomingPrompt by mutableStateOf<String?>(null)
    private var openPacerSignal by mutableIntStateOf(0)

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

        val handledFromNotification = handleLaunchIntent(intent)
        if (!handledFromNotification && loaded.autoOpenPacer) {
            openPacerSignal++
        }

        setContent {
            StillpointTheme(darkTheme = configState.darkMode) {
                StillpointScreen(
                    config = configState,
                    incomingPrompt = incomingPrompt,
                    openPacerSignal = openPacerSignal,
                    onConsumeIncomingPrompt = { incomingPrompt = null },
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

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchIntent(intent)
    }

    private fun handleLaunchIntent(intent: Intent?): Boolean {
        if (intent == null) return false
        val fromChime = intent.getBooleanExtra(EXTRA_FROM_CHIME, false)
        val prompt = intent.getStringExtra(EXTRA_PROMPT_TEXT)
        if (fromChime) {
            intent.removeExtra(EXTRA_FROM_CHIME)
            intent.removeExtra(EXTRA_PROMPT_TEXT)
            if (!prompt.isNullOrBlank()) {
                incomingPrompt = prompt
            }
            openPacerSignal++
            return true
        }
        return false
    }

    override fun onResume() {
        super.onResume()
        // Refresh state in case a background chime fired while app was closed
        configState = StillpointPrefs.load(this)
    }

    override fun onStop() {
        super.onStop()
        ChimeSynthesizer.stopBreathCue()
    }
}
