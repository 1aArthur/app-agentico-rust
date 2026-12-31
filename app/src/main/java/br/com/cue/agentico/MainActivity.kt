package br.com.cue.agentico

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import br.com.cue.agentico.ui.AgenteApp
import br.com.cue.agentico.ui.model.AgentViewModel
import br.com.cue.agentico.ui.theme.AgenteTheme

/**
 * Activity principal nativa em Kotlin + Jetpack Compose.
 * Hospeda as 3 zonas da especificação com borda periférica de luz branca
 * e se comunica com OverlayService e AgentAccessibilityService sem JNI.
 */
class MainActivity : ComponentActivity() {
    private val viewModel: AgentViewModel by viewModels()

    private val suspensionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AgentAccessibilityService.ACTION_OBSERVATION_SUSPENDED) {
                val reason = intent.getStringExtra(AgentAccessibilityService.EXTRA_SUSPENSION_REASON)
                    ?: "sensitive_surface"
                viewModel.onObservationSuspended(reason)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AgentObservationSession.end()

        val filter = IntentFilter(AgentAccessibilityService.ACTION_OBSERVATION_SUSPENDED)
        ContextCompat.registerReceiver(
            this,
            suspensionReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )

        setContent {
            AgenteTheme {
                AgenteApp(viewModel = viewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshSystemState()
    }

    override fun onDestroy() {
        try {
            unregisterReceiver(suspensionReceiver)
        } catch (_: IllegalArgumentException) {
        }
        super.onDestroy()
    }
}
