package com.example.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.example.EqraliApplication
import com.example.MainActivity
import com.example.R
import com.example.data.model.SupportedReadingLanguages
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs

class FloatingOverlayService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var windowManager: WindowManager
    private var rootContainer: LinearLayout? = null
    private var bubbleView: ImageView? = null
    private var expandedPanel: LinearLayout? = null
    private var playPauseBtn: TextView? = null
    private var langChipBtn: TextView? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var isExpanded = false

    companion object {
        const val ACTION_START = "com.example.floating.START"
        const val ACTION_STOP = "com.example.floating.STOP"
        private const val NOTIFICATION_ID = 1002

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelfCleanly()
            return START_NOT_STICKY
        }

        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "يرجى تفعيل إذن الظهور فوق التطبيقات أولاً", Toast.LENGTH_SHORT).show()
            stopSelfCleanly()
            return START_NOT_STICKY
        }

        startForeground(NOTIFICATION_ID, buildNotification())
        if (rootContainer == null) {
            attachFloatingView()
        }
        _isRunning.value = true

        serviceScope.launch {
            val app = application as EqraliApplication
            app.container.ttsManager.state.collect { ttsState ->
                updateFloatingControlsUi(ttsState)
            }
        }
        return START_STICKY
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachFloatingView() {
        val density = resources.displayMetrics.density
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val bubbleSizePx = (58 * density).toInt()
        val bubble = ImageView(this).apply {
            setImageResource(android.R.drawable.ic_btn_speak_now)
            setColorFilter(Color.parseColor("#FBF8F1"))
            val pad = (14 * density).toInt()
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#0E5A4E"))
                setStroke((2.5f * density).toInt(), Color.parseColor("#E8A838"))
            }
            elevation = 10 * density
            contentDescription = getString(R.string.read_current_screen)
        }

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            val hPad = (10 * density).toInt()
            val vPad = (6 * density).toInt()
            setPadding(hPad, vPad, hPad, vPad)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 28 * density
                setColor(Color.parseColor("#F50E5A4E"))
                setStroke((1.5f * density).toInt(), Color.parseColor("#E8A838"))
            }
            elevation = 10 * density
        }

        val readBtn = createPillButton("اقرأ الشاشة", "#E8A838", "#18201E") {
            triggerReadWholeScreen()
        }
        val pauseBtn = createPillButton("إيقاف", "#237A6B", "#FFFFFF") {
            val tts = (application as EqraliApplication).container.ttsManager
            if (tts.state.value.isSpeaking) {
                tts.pause()
            } else if (tts.state.value.isPaused) {
                tts.resume()
            } else {
                triggerReadWholeScreen()
            }
        }
        val langBtn = createPillButton("تلقائي", "#18463E", "#FBF8F1") {
            cycleFloatingLanguage()
        }
        val closeBtn = createPillButton("✕", "#3B2626", "#FFDAD6") {
            stopSelfCleanly()
        }

        playPauseBtn = pauseBtn
        langChipBtn = langBtn

        panel.addView(readBtn)
        panel.addView(pauseBtn)
        panel.addView(langBtn)
        panel.addView(closeBtn)

        val bubbleParams = LinearLayout.LayoutParams(bubbleSizePx, bubbleSizePx)
        val panelParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            marginStart = (8 * density).toInt()
        }

        container.addView(bubble, bubbleParams)
        container.addView(panel, panelParams)

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (16 * density).toInt()
            y = (220 * density).toInt()
        }

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var moved = false

        bubble.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - initialTouchX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) {
                        moved = true
                    }
                    params.x = initialX + dx
                    params.y = initialY + dy
                    runCatching { windowManager.updateViewLayout(container, params) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        toggleExpanded()
                    } else {
                        snapToNearestEdge(container, params)
                    }
                    true
                }
                else -> false
            }
        }

        bubbleView = bubble
        expandedPanel = panel
        rootContainer = container
        layoutParams = params

        serviceScope.launch {
            val prefs = (application as EqraliApplication).container.preferences.settingsFlow.first()
            container.alpha = prefs.floatingBubbleOpacity
            container.scaleX = prefs.floatingBubbleScale
            container.scaleY = prefs.floatingBubbleScale
            val langOpt = SupportedReadingLanguages.findByCode(prefs.floatingLanguageCode)
            langBtn.text = if (langOpt.code == "auto") "تلقائي" else langOpt.code.uppercase()
        }

        windowManager.addView(container, params)
    }

    private fun createPillButton(
        label: String,
        bgHex: String,
        textHex: String,
        onClick: () -> Unit
    ): TextView {
        val density = resources.displayMetrics.density
        return TextView(this).apply {
            text = label
            setTextColor(Color.parseColor(textHex))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            val hPad = (10 * density).toInt()
            val vPad = (7 * density).toInt()
            setPadding(hPad, vPad, hPad, vPad)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 18 * density
                setColor(Color.parseColor(bgHex))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = (6 * density).toInt()
            }
            setOnClickListener { onClick() }
        }
    }

    private fun toggleExpanded() {
        isExpanded = !isExpanded
        expandedPanel?.visibility = if (isExpanded) View.VISIBLE else View.GONE
        val container = rootContainer ?: return
        val params = layoutParams ?: return
        runCatching { windowManager.updateViewLayout(container, params) }
    }

    private fun snapToNearestEdge(container: View, params: WindowManager.LayoutParams) {
        val screenWidth = resources.displayMetrics.widthPixels
        val margin = (12 * resources.displayMetrics.density).toInt()
        params.x = if (params.x + container.width / 2 < screenWidth / 2) {
            margin
        } else {
            (screenWidth - container.width - margin).coerceAtLeast(margin)
        }
        runCatching { windowManager.updateViewLayout(container, params) }
    }

    private fun triggerReadWholeScreen() {
        val accService = ScreenReaderAccessibilityService.getInstance()
        if (accService == null) {
            Toast.makeText(
                this,
                "يرجى تفعيل خدمة إمكانية الوصول (اقرألي) لقراءة محتوى الشاشة",
                Toast.LENGTH_LONG
            ).show()
            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            startActivity(intent)
            return
        }

        val chunks = accService.captureFullScreenText()
        if (chunks.isEmpty()) {
            Toast.makeText(this, "لم يتم العثور على نصوص واضحة على الشاشة", Toast.LENGTH_SHORT).show()
            return
        }

        serviceScope.launch {
            val app = application as EqraliApplication
            val settings = app.container.preferences.settingsFlow.first()
            app.container.ttsManager.readWholeScreenText(
                chunks = chunks,
                title = "قراءة الشاشة الكاملة",
                languageCode = settings.floatingLanguageCode,
                rate = settings.speechRate,
                pitch = settings.speechPitch
            )
            isExpanded = false
            expandedPanel?.visibility = View.GONE
        }
    }

    private fun cycleFloatingLanguage() {
        val cycleOrder = listOf("auto", "ar", "en", "fr", "es", "de", "tr")
        serviceScope.launch {
            val app = application as EqraliApplication
            val current = app.container.preferences.settingsFlow.first().floatingLanguageCode
            val nextIdx = (cycleOrder.indexOf(current) + 1) % cycleOrder.size
            val nextCode = cycleOrder[nextIdx]
            app.container.preferences.setFloatingLanguage(nextCode)
            app.container.ttsManager.updateLanguage(nextCode)
            langChipBtn?.text = if (nextCode == "auto") "تلقائي" else nextCode.uppercase()
        }
    }

    private fun updateFloatingControlsUi(ttsState: TtsPlaybackState) {
        playPauseBtn?.text = when {
            ttsState.isSpeaking -> "إيقاف مؤقت"
            ttsState.isPaused -> "استئناف"
            else -> "تشغيل"
        }
        val bg = bubbleView?.background as? GradientDrawable ?: return
        val density = resources.displayMetrics.density
        if (ttsState.isSpeaking) {
            bg.setColor(Color.parseColor("#D98A2B"))
            bg.setStroke((3f * density).toInt(), Color.parseColor("#FFFFFF"))
        } else {
            bg.setColor(Color.parseColor("#0E5A4E"))
            bg.setStroke((2.5f * density).toInt(), Color.parseColor("#E8A838"))
        }
    }

    private fun stopSelfCleanly() {
        _isRunning.value = false
        serviceScope.launch {
            (application as EqraliApplication).container.preferences.setFloatingEnabled(false)
        }
        rootContainer?.let { view ->
            runCatching { windowManager.removeView(view) }
        }
        rootContainer = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        super.onDestroy()
        _isRunning.value = false
        rootContainer?.let { view ->
            runCatching { windowManager.removeView(view) }
        }
        rootContainer = null
        serviceScope.cancel()
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            10,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, FloatingOverlayService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            11,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, EqraliApplication.CHANNEL_FLOATING)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.notif_floating_active))
            .setContentIntent(openPending)
            .setOngoing(true)
            .setSilent(true)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "إخفاء الزر", stopPending)
            .build()
    }
}
