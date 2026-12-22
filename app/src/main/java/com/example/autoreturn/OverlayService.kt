package com.example.autoreturn

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import androidx.core.app.NotificationCompat

class OverlayService : Service() {

    private enum class FlowState {
        SCAN_REVIVE,
        WAIT_REVIVE_SETTLE,
        SELECT_LOW_POP_ZONE,
        ENABLE_AUTO_COMBAT
    }

    private var windowManager: WindowManager? = null
    private var overlayView: View? = null

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null

    private var scanThread: HandlerThread? = null
    private var scanHandler: Handler? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    private var tplTrongThuong: Bitmap? = null
    private var tplVeMieu: Bitmap? = null

    private var missCount = 0
    private var isScanning = false
    private var flowState = FlowState.SCAN_REVIVE
    private var screenWidth = 1080
    private var screenHeight = 2400

    private val scanRunnable = object : Runnable {
        override fun run() {
            if (AutoReturnService.isAutoEnabled && flowState == FlowState.SCAN_REVIVE) {
                scanOnce()
            }
            scanHandler?.postDelayed(this, GameConfig.SCAN_INTERVAL_MS)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startAsForeground()
        tplTrongThuong = TemplateMatcher.loadAssetBitmap(this, GameConfig.ASSET_TRONG_THUONG)
        tplVeMieu = TemplateMatcher.loadAssetBitmap(this, GameConfig.ASSET_VE_MIEU)

        scanThread = HandlerThread("AutoReturnScanThread").apply { start() }
        scanHandler = Handler(scanThread!!.looper)
        scanHandler?.postDelayed(scanRunnable, GameConfig.SCAN_INTERVAL_MS)

        showOverlay()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val resultCode = intent?.getIntExtra(GameConfig.EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
            ?: Activity.RESULT_CANCELED
        val resultData: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent?.getParcelableExtra(GameConfig.EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent?.getParcelableExtra(GameConfig.EXTRA_RESULT_DATA)
        }

        if (resultCode == Activity.RESULT_OK && resultData != null && mediaProjection == null) {
            setupMediaProjection(resultCode, resultData)
        }
        return START_STICKY
    }

    private fun setupMediaProjection(resultCode: Int, data: Intent) {
        val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val projection = manager.getMediaProjection(resultCode, data) ?: return
        mediaProjection = projection

        val metrics = DisplayMetrics()
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getRealMetrics(metrics)

        screenWidth = metrics.widthPixels
        screenHeight = metrics.heightPixels
        val density = metrics.densityDpi

        val reader = ImageReader.newInstance(screenWidth, screenHeight, PixelFormat.RGBA_8888, 2)
        imageReader = reader

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            projection.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    mainHandler.post { stopSelf() }
                }
            }, mainHandler)
        }

        virtualDisplay = projection.createVirtualDisplay(
            "AutoReturnCapture",
            screenWidth,
            screenHeight,
            density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            scanHandler
        )
    }

    private fun scanOnce() {
        if (isScanning || flowState != FlowState.SCAN_REVIVE) return
        val service = AutoReturnService.instance ?: return
        val reader = imageReader ?: return

        isScanning = true
        try {
            val image = reader.acquireLatestImage() ?: run {
                handleMiss()
                return
            }

            val screenBitmap = try {
                TemplateMatcher.imageToBitmap(image)
            } finally {
                image.close()
            } ?: run {
                handleMiss()
                return
            }

            try {
                val target = matchPriorityTemplate(screenBitmap)
                if (target != null) {
                    missCount = 0
                    flowState = FlowState.WAIT_REVIVE_SETTLE
                    service.tapAt(target.centerX, target.centerY) { tapped ->
                        if (tapped) {
                            schedulePostReviveSequence()
                        } else {
                            resetFlowToScan()
                        }
                    }
                } else {
                    handleMiss()
                }
            } finally {
                screenBitmap.recycle()
            }
        } finally {
            isScanning = false
        }
    }

    private fun matchPriorityTemplate(screen: Bitmap): MatchResult? {
        val candidates = listOfNotNull(tplTrongThuong, tplVeMieu)
        for (tpl in candidates) {
            val res = TemplateMatcher.findBestMatch(screen, tpl)
            if (res != null && res.score >= GameConfig.MATCH_THRESHOLD) {
                return res
            }
        }
        return null
    }

    private fun schedulePostReviveSequence() {
        mainHandler.removeCallbacksAndMessages(null)

        // Bước 1: Chờ tải lại bản đồ rồi kéo joystick chạy về bãi quái
        mainHandler.postDelayed({
            val service = AutoReturnService.instance
            if (!AutoReturnService.isAutoEnabled || service == null) {
                resetFlowToScan()
                return@postDelayed
            }
            service.swipe(
                startX = screenWidth * GameConfig.JOYSTICK_CENTER_X_RATIO,
                startY = screenHeight * GameConfig.JOYSTICK_CENTER_Y_RATIO,
                endX = screenWidth * GameConfig.JOYSTICK_DRAG_X_RATIO,
                endY = screenHeight * GameConfig.JOYSTICK_DRAG_Y_RATIO
            )
        }, GameConfig.POST_REVIVE_DELAY_MS)

        // Bước 2: Mở bảng chọn khu & ưu tiên khu vắng người
        val zoneOpenAt = GameConfig.POST_REVIVE_DELAY_MS + GameConfig.ZONE_OPEN_DELAY_MS
        mainHandler.postDelayed({
            val service = AutoReturnService.instance
            if (!AutoReturnService.isAutoEnabled || service == null) {
                resetFlowToScan()
                return@postDelayed
            }
            flowState = FlowState.SELECT_LOW_POP_ZONE

            service.tapAt(
                screenWidth * GameConfig.ZONE_BUTTON_X_RATIO,
                screenHeight * GameConfig.ZONE_BUTTON_Y_RATIO
            ) {
                mainHandler.postDelayed({
                    AutoReturnService.instance?.tapAt(
                        screenWidth * GameConfig.LOW_POP_ZONE_SLOT_X_RATIO,
                        screenHeight * GameConfig.LOW_POP_ZONE_SLOT_Y_RATIO
                    ) {
                        mainHandler.postDelayed({
                            AutoReturnService.instance?.tapAt(
                                screenWidth * GameConfig.CONFIRM_ZONE_X_RATIO,
                                screenHeight * GameConfig.CONFIRM_ZONE_Y_RATIO
                            )
                        }, GameConfig.CONFIRM_ZONE_DELAY_MS)
                    }
                }, GameConfig.ZONE_SELECT_DELAY_MS)
            }
        }, zoneOpenAt)

        // Bước 3: Bật Auto đánh & quay lại quét
        val autoAt = zoneOpenAt + GameConfig.ZONE_SELECT_DELAY_MS + GameConfig.AUTO_COMBAT_DELAY_MS
        mainHandler.postDelayed({
            val service = AutoReturnService.instance
            if (AutoReturnService.isAutoEnabled && service != null) {
                flowState = FlowState.ENABLE_AUTO_COMBAT
                service.tapAt(
                    screenWidth * GameConfig.AUTO_COMBAT_X_RATIO,
                    screenHeight * GameConfig.AUTO_COMBAT_Y_RATIO
                ) {
                    resetFlowToScan()
                }
            } else {
                resetFlowToScan()
            }
        }, autoAt)
    }

    private fun handleMiss() {
        missCount++
        if (missCount >= GameConfig.MAX_MISS_BEFORE_RESET) {
            resetFlowToScan()
        }
    }

    private fun resetFlowToScan() {
        missCount = 0
        flowState = FlowState.SCAN_REVIVE
    }

    private fun startAsForeground() {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                GameConfig.OVERLAY_CHANNEL_ID,
                "AutoReturn Overlay",
                NotificationManager.IMPORTANCE_LOW
            )
            manager.createNotificationChannel(channel)
        }
        val notification: Notification = NotificationCompat.Builder(this, GameConfig.OVERLAY_CHANNEL_ID)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.overlay_status_running))
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setOngoing(true)
            .build()
        startForeground(GameConfig.OVERLAY_NOTIFICATION_ID, notification)
    }

    private fun showOverlay() {
        if (overlayView != null) return
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        windowManager = wm

        val view = LayoutInflater.from(this).inflate(R.layout.overlay_controls, null)
        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 40
            y = 220
        }

        val tvStatus = view.findViewById<TextView>(R.id.tvOverlayStatus)
        val btnToggle = view.findViewById<Button>(R.id.btnToggleRun)
        val btnClose = view.findViewById<Button>(R.id.btnCloseOverlay)

        fun refreshUi() {
            val running = AutoReturnService.isAutoEnabled
            tvStatus.text = getString(
                if (running) R.string.overlay_status_running else R.string.overlay_status_idle
            )
            btnToggle.text = if (running) "Stop" else "Start"
        }
        refreshUi()

        btnToggle.setOnClickListener {
            AutoReturnService.isAutoEnabled = !AutoReturnService.isAutoEnabled
            resetFlowToScan()
            refreshUi()
        }

        btnClose.setOnClickListener {
            AutoReturnService.isAutoEnabled = false
            stopSelf()
        }

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        view.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = initialX + (event.rawX - initialTouchX).toInt()
                    params.y = initialY + (event.rawY - initialTouchY).toInt()
                    wm.updateViewLayout(view, params)
                    true
                }
                else -> false
            }
        }

        wm.addView(view, params)
        overlayView = view
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        scanHandler?.removeCallbacks(scanRunnable)
        scanThread?.quitSafely()
        scanThread = null
        scanHandler = null

        virtualDisplay?.release()
        virtualDisplay = null
        imageReader?.close()
        imageReader = null
        mediaProjection?.stop()
        mediaProjection = null

        tplTrongThuong?.recycle()
        tplTrongThuong = null
        tplVeMieu?.recycle()
        tplVeMieu = null

        overlayView?.let { windowManager?.removeView(it) }
        overlayView = null
        super.onDestroy()
    }
}
