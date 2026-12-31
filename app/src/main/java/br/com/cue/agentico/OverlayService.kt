package br.com.cue.agentico

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs

/**
 * Serviço de overlay flutuante sobre outros aplicativos (`TYPE_APPLICATION_OVERLAY`).
 * - Borda periférica de luz branca não tocável (4–10dp, borda dupla 8dp em Aguardando/Reavaliação).
 * - Bolha flutuante arrastável com logo preto/carmesim (modo Compacto).
 * - Painel expansível com campo de digitação compatível com teclado Android (toggling
 *   `FLAG_NOT_FOCUSABLE` apenas durante digitação), envio, microfone e encerrar.
 * - `START_NOT_STICKY`: nunca reinicia sozinho após encerramento.
 */
class OverlayService : Service() {
    private var windowManager: WindowManager? = null
    private val attachedViews = mutableListOf<View>()
    private var borderTop: View? = null
    private var borderBottom: View? = null
    private var borderLeft: View? = null
    private var borderRight: View? = null
    private var statusLabel: TextView? = null
    private var floatingBubble: View? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var expandedPanel: LinearLayout? = null
    private var panelParams: WindowManager.LayoutParams? = null
    private var inputField: EditText? = null
    private var activeSession = false
    private var isExpanded = false
    private var currentBorderDp = 6
    private var currentAlpha = 0.94f

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_SESSION -> {
                if (!Settings.canDrawOverlays(this)) return stopWithoutRestart(startId)
                if (!enterForeground()) return stopWithoutRestart(startId)
                activeSession = true
                currentBorderDp = intent.getIntExtra(EXTRA_BORDER_DP, 6).coerceIn(4, 10)
                currentAlpha = intent.getFloatExtra(EXTRA_OPACITY, 0.94f).coerceIn(0.45f, 1.0f)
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
                if (intent.hasExtra(EXTRA_BORDER_DP)) {
                    currentBorderDp = intent.getIntExtra(EXTRA_BORDER_DP, currentBorderDp).coerceIn(4, 10)
                }
                if (intent.hasExtra(EXTRA_OPACITY)) {
                    currentAlpha = intent.getFloatExtra(EXTRA_OPACITY, currentAlpha).coerceIn(0.45f, 1.0f)
                    floatingBubble?.alpha = currentAlpha
                    expandedPanel?.alpha = currentAlpha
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

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        clampFloatingViewsToScreen()
    }

    private fun stopWithoutRestart(startId: Int): Int {
        stopSelfResult(startId)
        return START_NOT_STICKY
    }

    private fun enterForeground(): Boolean = try {
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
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
        val stopIntent = PendingIntent.getService(
            this,
            REQUEST_STOP,
            Intent(this, OverlayService::class.java).setAction(ACTION_STOP_SESSION),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val openIntent = PendingIntent.getActivity(
            this,
            REQUEST_OPEN,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(getString(R.string.overlay_notification_title))
            .setContentText(getString(R.string.overlay_notification_text))
            .setContentIntent(openIntent)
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
        if (android.os.Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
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
            borderTop = addPassiveBorder(wm, Gravity.TOP or Gravity.START, MATCH_PARENT, dp(currentBorderDp))
            borderBottom = addPassiveBorder(wm, Gravity.BOTTOM or Gravity.START, MATCH_PARENT, dp(currentBorderDp))
            borderLeft = addPassiveBorder(wm, Gravity.TOP or Gravity.START, dp(currentBorderDp), MATCH_PARENT)
            borderRight = addPassiveBorder(wm, Gravity.TOP or Gravity.END, dp(currentBorderDp), MATCH_PARENT)
            addStatusLabel(wm)
            addControl(wm, R.string.overlay_control_pause, R.string.overlay_control_pause_description, ACTION_PAUSE, 2)
            addControl(wm, R.string.overlay_control_stop, R.string.overlay_control_stop_description, ACTION_STOP_TAP, 1)
            addControl(wm, R.string.overlay_control_cancel, R.string.overlay_control_cancel_description, ACTION_CANCEL, 0)
            addFloatingCursorBubble(wm)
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
            alpha = 0.7f
            background = GradientDrawable().apply {
                setColor(0xFFFF2442.toInt())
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
            setPadding(dp(10), dp(4), dp(10), dp(4))
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            isClickable = false
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0xEB260910.toInt(), 0xEB0E0306.toInt()),
            ).apply {
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), 0xCCFF4D67.toInt())
            }
        }
        val params = WindowManager.LayoutParams(
            dp(220),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(10)
            y = dp(42)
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
        val isCancel = action == ACTION_CANCEL
        val button = Button(this).apply {
            text = getString(labelRes)
            textSize = 12f
            setTextColor(Color.WHITE)
            minWidth = dp(56)
            minHeight = dp(50)
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                if (isCancel) intArrayOf(0xEB8E1125.toInt(), 0xEB480611.toInt())
                else intArrayOf(0xEB3D0F1A.toInt(), 0xEB1A050A.toInt()),
            ).apply {
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), if (isCancel) 0xFFFF8FA3.toInt() else 0xAAFF4D67.toInt())
            }
            contentDescription = getString(descriptionRes)
            setOnClickListener { sendControl(action) }
        }
        val params = WindowManager.LayoutParams(
            dp(72),
            dp(50),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(10 + positionFromEnd * 76)
            y = dp(82)
        }
        wm.addView(button, params)
        attachedViews += button
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun addFloatingCursorBubble(wm: WindowManager) {
        val bubble = TextView(this).apply {
            text = "➤"
            textSize = 22f
            gravity = Gravity.CENTER
            setTextColor(0xFFFF4D67.toInt())
            alpha = currentAlpha
            contentDescription = "Assistente flutuante — toque para expandir ou arraste para mover"
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xF5340B15.toInt(), 0xF50B0204.toInt()),
            ).apply {
                shape = GradientDrawable.OVAL
                setStroke(dp(2), 0xFFDC143C.toInt())
            }
        }
        val params = WindowManager.LayoutParams(
            dp(56),
            dp(56),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(16)
            y = dp(240)
        }

        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        bubble.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > dp(6) || abs(dy) > dp(6)) moved = true
                    params.x = (initialX + dx).coerceAtLeast(0)
                    params.y = (initialY + dy).coerceAtLeast(dp(32))
                    runCatching { wm.updateViewLayout(bubble, params) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) toggleExpandedPanel(wm)
                    true
                }
                else -> false
            }
        }

        wm.addView(bubble, params)
        floatingBubble = bubble
        bubbleParams = params
        attachedViews += bubble
    }

    private fun toggleExpandedPanel(wm: WindowManager) {
        if (isExpanded) {
            removeExpandedPanel(wm)
        } else {
            showExpandedPanel(wm)
        }
    }

    private fun showExpandedPanel(wm: WindowManager) {
        if (expandedPanel != null) return
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            alpha = currentAlpha
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0xF52A0912.toInt(), 0xF50F0306.toInt()),
            ).apply {
                cornerRadius = dp(18).toFloat()
                setStroke(dp(2), 0xFFDC143C.toInt())
            }
        }

        val header = TextView(this).apply {
            text = "AnyClick Agent · Assistente Flutuante"
            textSize = 14f
            setTextColor(Color.WHITE)
            setPadding(0, 0, 0, dp(8))
        }
        panel.addView(header)

        val field = EditText(this).apply {
            hint = "Digite sua pergunta..."
            setHintTextColor(0xFFB88A94.toInt())
            setTextColor(0xFFFFF3F5.toInt())
            textSize = 14f
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(0xFF0B0204.toInt())
                setStroke(dp(1), 0xFF6B1C2B.toInt())
            }
            setOnClickListener {
                setPanelFocusable(wm, true)
                requestFocus()
                val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
                imm.showSoftInput(this, InputMethodManager.SHOW_IMPLICIT)
            }
        }
        inputField = field
        panel.addView(field, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        val actionsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(8), 0, 0)
        }

        val sendBtn = makeMiniButton("Enviar", 0xFF8E1125.toInt()) {
            val text = field.text?.toString()?.trim().orEmpty()
            if (text.isNotEmpty()) {
                val queued = AgentControlBridge.submitOverlayPrompt(text)
                field.setText("")
                hideKeyboard(field)
                setPanelFocusable(wm, false)
                header.text = if (queued) "Enviado ao AnyClick Agent" else "Fila cheia — aguarde"
            }
        }
        val minBtn = makeMiniButton("Minimizar", 0xFF2D0A12.toInt()) {
            hideKeyboard(field)
            removeExpandedPanel(wm)
        }
        val closeBtn = makeMiniButton("Fechar", 0xFF5C0A16.toInt()) {
            hideKeyboard(field)
            stopSelf()
        }

        actionsRow.addView(sendBtn, LinearLayout.LayoutParams(0, dp(48), 1f))
        actionsRow.addView(minBtn, LinearLayout.LayoutParams(0, dp(48), 1f))
        actionsRow.addView(closeBtn, LinearLayout.LayoutParams(0, dp(48), 1f))
        panel.addView(actionsRow)

        val params = WindowManager.LayoutParams(
            dp(296),
            WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.CENTER_HORIZONTAL or Gravity.TOP
            y = dp(160)
        }
        wm.addView(panel, params)
        expandedPanel = panel
        panelParams = params
        attachedViews += panel
        isExpanded = true
    }

    private fun makeMiniButton(label: String, bgColor: Int, onClick: () -> Unit): Button =
        Button(this).apply {
            text = label
            textSize = 11f
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(bgColor)
                setStroke(dp(1), 0x88FF4D67.toInt())
            }
            setOnClickListener { onClick() }
        }

    private fun setPanelFocusable(wm: WindowManager, focusable: Boolean) {
        val panel = expandedPanel ?: return
        val params = panelParams ?: return
        params.flags = if (focusable) {
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        } else {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        }
        runCatching { wm.updateViewLayout(panel, params) }
    }

    private fun removeExpandedPanel(wm: WindowManager) {
        val panel = expandedPanel ?: return
        runCatching {
            if (panel.isAttachedToWindow) wm.removeViewImmediate(panel)
        }
        attachedViews.remove(panel)
        expandedPanel = null
        panelParams = null
        inputField = null
        isExpanded = false
    }

    private fun hideKeyboard(view: View) {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager ?: return
        imm.hideSoftInputFromWindow(view.windowToken, 0)
    }

    private fun clampFloatingViewsToScreen() {
        val wm = windowManager ?: return
        val maxW = resources.displayMetrics.widthPixels - dp(56)
        val maxH = resources.displayMetrics.heightPixels - dp(96)
        val bubble = floatingBubble
        val bParams = bubbleParams
        if (bubble != null && bParams != null) {
            bParams.x = bParams.x.coerceIn(0, maxW.coerceAtLeast(0))
            bParams.y = bParams.y.coerceIn(dp(32), maxH.coerceAtLeast(dp(32)))
            runCatching { wm.updateViewLayout(bubble, bParams) }
        }
        val panel = expandedPanel
        val pParams = panelParams
        if (panel != null && pParams != null) {
            val maxPanelH = (resources.displayMetrics.heightPixels - dp(200)).coerceAtLeast(dp(48))
            pParams.y = pParams.y.coerceIn(dp(48), maxPanelH)
            runCatching { wm.updateViewLayout(panel, pParams) }
        }
    }

    private fun applyState(state: String) {
        val (thicknessDp, labelRes, alpha) = when (state) {
            STATE_EXECUTING -> Triple(currentBorderDp, R.string.overlay_state_executing, 0.78f)
            STATE_AWAITING -> Triple(8, R.string.overlay_state_awaiting, 0.85f)
            STATE_PAUSED -> Triple(4, R.string.overlay_state_paused, 0.30f)
            STATE_CANCELLED -> Triple(4, R.string.overlay_state_cancelled, 0.25f)
            STATE_DONE -> Triple(currentBorderDp, R.string.overlay_state_done, 0.65f)
            STATE_REEVALUATION -> Triple(8, R.string.overlay_state_reevaluation, 0.82f)
            else -> Triple(currentBorderDp, R.string.overlay_state_analyzing, 0.72f)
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
        val delivered = AgentControlBridge.dispatch(action)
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
            } catch (_: WindowManager.BadTokenException) {
            }
        }
        attachedViews.clear()
        statusLabel = null
        borderTop = null
        borderBottom = null
        borderLeft = null
        borderRight = null
        floatingBubble = null
        bubbleParams = null
        expandedPanel = null
        panelParams = null
        inputField = null
        isExpanded = false
        windowManager = null
    }

    override fun onDestroy() {
        activeSession = false
        removeAllWindows()
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt().coerceAtLeast(1)

    companion object {
        const val EXTRA_STATE = "overlay_state"
        const val EXTRA_BORDER_DP = "border_dp"
        const val EXTRA_OPACITY = "overlay_opacity"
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
        private const val REQUEST_OPEN = 4104
        private const val MATCH_PARENT = WindowManager.LayoutParams.MATCH_PARENT
        private const val WRAP_CONTENT = WindowManager.LayoutParams.WRAP_CONTENT

        fun startSession(
            context: Context,
            state: String = STATE_ANALYZING,
            borderDp: Int = 6,
            opacity: Float = 0.94f,
        ): Boolean {
            if (!Settings.canDrawOverlays(context)) return false
            val intent = Intent(context, OverlayService::class.java)
                .setAction(ACTION_START_SESSION)
                .putExtra(EXTRA_STATE, state)
                .putExtra(EXTRA_BORDER_DP, borderDp)
                .putExtra(EXTRA_OPACITY, opacity)
            return try {
                context.startForegroundService(intent)
                true
            } catch (_: SecurityException) {
                false
            } catch (_: IllegalStateException) {
                false
            }
        }

        fun updateState(
            context: Context,
            state: String,
            borderDp: Int = 6,
            opacity: Float = 0.94f,
        ) {
            if (!Settings.canDrawOverlays(context)) return
            try {
                context.startService(
                    Intent(context, OverlayService::class.java)
                        .setAction(ACTION_UPDATE_STATE)
                        .putExtra(EXTRA_STATE, state)
                        .putExtra(EXTRA_BORDER_DP, borderDp)
                        .putExtra(EXTRA_OPACITY, opacity),
                )
            } catch (_: SecurityException) {
            } catch (_: IllegalStateException) {
            }
        }

        fun stopSession(context: Context) {
            context.stopService(Intent(context, OverlayService::class.java))
        }
    }
}
