package br.com.cue.agentico

import android.os.Bundle
import android.util.Log
import com.google.androidgamesdk.GameActivity

/**
 * Host Activity do ciclo de vida Android/Bevy. O renderer e winit/GameActivity
 * cuidam da superfície; a Activity não simula ciclo JNI próprio com SurfaceView.
 */
class MainActivity : GameActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Nenhuma permissão é solicitada nem sessão iniciada implicitamente.
        AgentObservationSession.end()
    }

    companion object {
        private const val TAG = "AgentControlBridge"

        private val permittedControls = setOf(
            OverlayService.ACTION_PAUSE,
            OverlayService.ACTION_STOP_TAP,
            OverlayService.ACTION_CANCEL,
        )

        init {
            System.loadLibrary("agent_3d")
        }

        /**
         * Chamada pelo OverlayService ativo. Valida a allowlist de IDs antes da
         * JNI; true confirma apenas que o runtime aceitou a entrada, não que a
         * tarefa já parou/cancelou.
         */
        @JvmStatic
        fun dispatchNativeControl(action: String): Boolean {
            if (action !in permittedControls) return false
            return try {
                nativeControl(action)
            } catch (error: UnsatisfiedLinkError) {
                Log.e(TAG, "Native control bridge unavailable")
                false
            } catch (error: RuntimeException) {
                Log.e(TAG, "Native control dispatch failed")
                false
            }
        }

        /** Nexus implementa este símbolo no crate Android do Bevy. */
        @JvmStatic
        external fun nativeControl(action: String): Boolean
    }
}
