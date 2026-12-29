package br.com.cue.agentico

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView

/**
 * Indicador periférico do agente. Borda e rótulo são janelas não tocáveis;
 * somente botões claramente identificados recebem toque. Não captura tela.
 */
class OverlayService : Service() {
    private var windowManager: WindowManager? = null
    private val attachedViews = mutableListOf<View>()
    private var statusLabel: TextView? = null
    private var borderTop: View? = null
    private var borderBottom: View? = null
    private var borderLeft: View? = null
    private var borderRight: View? = null
    private var activeSession = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_SESSION -> {
                if (!Settings.canDrawOverlays(this)) return stopWithoutRestart(startId)
                if (!enterForeground()) return stopWithoutRestart(startId)
                activeSession = true
                return try {
                    createOverlay()
                    applyState(intent.getStringExtra(EXTRA_STATE) ?: STATE_ANALYZING)
                    START_NOT_STICKY
                } catch (_: SecurityException) {
                    stopWithoutRestart(startId)
                } catch (_: WindowManager.BadTokenException) {
                    stopWithoutRestart(startId)
                }
            }

            ACTION_UPDATE_STATE -> {
                if (!activeSession || !Settings.canDrawOverlays(this)) {
                    return stopWithoutRestart(startId)
                }
                applyState(intent.getStringExtra(EXTRA_STATE) ?: STATE_ANALYZING)
                return START_NOT_STICKY
            }

            ACTION_STOP_SESSION, ACTION_SUSPEND_SENSITIVE -> {
                stopSelfResult(startId)
                return START_NOT_STICKY
            }

            else -> return stopWithoutRestart(startId)
        }
    }

    private fun stopWithoutRestart(startId: Int): Int {
        stopSelfResult(startId)
        return START_NOT_STICKY
    }

    private fun enterForeground(): Boolean = try {
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.overlay_notification_channel),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = getString(R.string.overlay_notification_channel_description)
                    setShowBadge(false)
                },
            )
        }

        val stopIntent = PendingIntent.getService(
            this,
            REQUEST_STOP,
            Intent(this, OverlayService::class.java).setAction(ACTION_STOP_SESSION),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        val notification = builder
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(getString(R.string.overlay_notification_title))
            .setContentText(getString(R.string.overlay_notification_text))
            .setCategory(Notification.CATEGORY_SERVICE)
            .setOngoing(true)
            .addAction(
                Notification.Action.Builder(
                    null,
                    getString(R.string.overlay_notification_stop),
                    stopIntent,
                ).build(),
            )
            .build()

        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        true
    } catch (_: SecurityException) {
        false
    }

    private fun createOverlay() {
        if (attachedViews.isNotEmpty()) return
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        windowManager = wm
        try {
            borderTop = addPassiveBorder(wm, Gravity.TOP or Gravity.START, MATCH_PARENT, dp(6))
            borderBottom = addPassiveBorder(wm, Gravity.BOTTOM or Gravity.START, MATCH_PARENT, dp(6))
            borderLeft = addPassiveBorder(wm, Gravity.TOP or Gravity.START, dp(6), MATCH_PARENT)
            borderRight = addPassiveBorder(wm, Gravity.TOP or Gravity.END, dp(6), MATCH_PARENT)
            addStatusLabel(wm)
            addControl(wm, R.string.overlay_control_pause, R.string.overlay_control_pause_description, ACTION_PAUSE, 2)
            addControl(wm, R.string.overlay_control_stop, R.string.overlay_control_stop_description, ACTION_STOP_TAP, 1)
            addControl(wm, R.string.overlay_control_cancel, R.string.overlay_control_cancel_description, ACTION_CANCEL, 0)
        } catch (error: RuntimeException) {
            removeAllWindows()
            throw error
        }
    }

    private fun addPassiveBorder(
        wm: WindowManager,
        gravity: Int,
        width: Int,
        height: Int,
    ): View {
        val edge = View(this).apply {
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            isClickable = false
            isFocusable = false
            alpha = 0.68f
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = dp(3).toFloat()
            }
        }
        val params = WindowManager.LayoutParams(
            width,
            height,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply { this.gravity = gravity }
        wm.addView(edge, params)
        attachedViews += edge
        return edge
    }

    private fun addStatusLabel(wm: WindowManager) {
        val label = TextView(this).apply {
            text = getString(R.string.overlay_state_analyzing)
            textSize = 14f
            setTextColor(Color.WHITE)
            setPadding(dp(8), dp(3), dp(8), dp(3))
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            isClickable = false
            background = GradientDrawable().apply {
                setColor(0xCC151820.toInt())
                cornerRadius = dp(10).toFloat()
                setStroke(dp(1), 0xCCFFFFFF.toInt())
            }
        }
        val params = WindowManager.LayoutParams(
            dp(190),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(8)
            y = dp(8)
        }
        wm.addView(label, params)
        statusLabel = label
        attachedViews += label
    }

    private fun addControl(
        wm: WindowManager,
        labelRes: Int,
        descriptionRes: Int,
        action: String,
        positionFromEnd: Int,
    ) {
        val button = Button(this).apply {
            text = getString(labelRes)
            textSize = 13f
            minWidth = dp(56)
            minHeight = dp(56)
            contentDescription = getString(descriptionRes)
            setOnClickListener { sendControl(action) }
        }
        val params = WindowManager.LayoutParams(
            dp(64),
            dp(60),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(8 + positionFromEnd * 66)
            y = dp(35)
        }
        wm.addView(button, params)
        attachedViews += button
    }

    /** Estado visual apenas; a tarefa permanece sob controle do executor. */
    private fun applyState(state: String) {
        val (thicknessDp, labelRes, alpha) = when (state) {
            STATE_EXECUTING -> Triple(6, R.string.overlay_state_executing, 0.72f)
            STATE_AWAITING -> Triple(8, R.string.overlay_state_awaiting, 0.78f)
            STATE_PAUSED -> Triple(4, R.string.overlay_state_paused, 0.45f)
            STATE_CANCELLED -> Triple(4, R.string.overlay_state_cancelled, 0.30f)
            STATE_DONE -> Triple(6, R.string.overlay_state_done, 0.62f)
            STATE_REEVALUATION -> Triple(8, R.string.overlay_state_reevaluation, 0.72f)
            else -> Triple(6, R.string.overlay_state_analyzing, 0.68f)
        }
        statusLabel?.text = getString(labelRes)
        updateBorder(borderTop, thicknessDp, horizontal = true, alpha = alpha)
        updateBorder(borderBottom, thicknessDp, horizontal = true, alpha = alpha)
        updateBorder(borderLeft, thicknessDp, horizontal = false, alpha = alpha)
        updateBorder(borderRight, thicknessDp, horizontal = false, alpha = alpha)
    }

    private fun updateBorder(edge: View?, thicknessDp: Int, horizontal: Boolean, alpha: Float) {
        edge ?: return
        edge.alpha = alpha
        val params = edge.layoutParams as? WindowManager.LayoutParams ?: return
        if (horizontal) params.height = dp(thicknessDp) else params.width = dp(thicknessDp)
        try {
            windowManager?.updateViewLayout(edge, params)
        } catch (_: IllegalArgumentException) {
            stopSelf()
        } catch (_: WindowManager.BadTokenException) {
            stopSelf()
        }
    }

    private fun sendControl(action: String) {
        if (!activeSession) return
        val delivered = MainActivity.dispatchNativeControl(action)
        if (!delivered) {
            statusLabel?.text = getString(R.string.overlay_control_unavailable)
        }
    }

    private fun removeAllWindows() {
        val wm = windowManager
        attachedViews.asReversed().forEach { view ->
            try {
                if (view.isAttachedToWindow) wm?.removeViewImmediate(view)
            } catch (_: IllegalArgumentException) {
                // A janela já foi removida pelo sistema.
            } catch (_: WindowManager.BadTokenException) {
                // A permissão de overlay foi revogada durante a sessão.
            }
        }
        attachedViews.clear()
        statusLabel = null
        borderTop = null
        borderBottom = null
        borderLeft = null
        borderRight = null
        windowManager = null
    }

    override fun onDestroy() {
        activeSession = false
        removeAllWindows()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        super.onDestroy()
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt().coerceAtLeast(1)

    companion object {
        const val EXTRA_STATE = "overlay_state"
        const val ACTION_START_SESSION = "br.com.cue.agentico.START_AGENT_SESSION"
        const val ACTION_UPDATE_STATE = "br.com.cue.agentico.UPDATE_AGENT_STATE"
        const val ACTION_STOP_SESSION = "br.com.cue.agentico.STOP_AGENT_SESSION"
        const val ACTION_SUSPEND_SENSITIVE = "br.com.cue.agentico.SUSPEND_SENSITIVE_SCREEN"

        const val STATE_ANALYZING = "analyzing"
        const val STATE_EXECUTING = "executing"
        const val STATE_AWAITING = "awaiting_confirmation"
        const val STATE_PAUSED = "paused"
        const val STATE_CANCELLED = "cancelled"
        const val STATE_DONE = "done"
        const val STATE_REEVALUATION = "reevaluation"

        const val ACTION_PAUSE = "task.pause"
        const val ACTION_STOP_TAP = "task.stop_tap"
        const val ACTION_CANCEL = "task.cancel"

        private const val CHANNEL_ID = "agent-session"
        private const val NOTIFICATION_ID = 4102
        private const val REQUEST_STOP = 4103
        private const val MATCH_PARENT = WindowManager.LayoutParams.MATCH_PARENT

        fun startSession(context: Context, state: String = STATE_ANALYZING): Boolean {
            if (!Settings.canDrawOverlays(context)) return false
            val intent = Intent(context, OverlayService::class.java)
                .setAction(ACTION_START_SESSION)
                .putExtra(EXTRA_STATE, state)
            return try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
                true
            } catch (_: SecurityException) {
                false
            }
        }

        fun updateState(context: Context, state: String) {
            context.startService(
                Intent(context, OverlayService::class.java)
                    .setAction(ACTION_UPDATE_STATE)
                    .putExtra(EXTRA_STATE, state),
            )
        }

        fun stopSession(context: Context) {
            context.stopService(Intent(context, OverlayService::class.java))
        }
    }
}
