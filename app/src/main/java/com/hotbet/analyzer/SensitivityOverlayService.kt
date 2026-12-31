package com.example.hotbetanalyzer

import android.app.Service
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.util.Locale

class SensitivityOverlayService : Service() {

    companion object {
        const val ACTION_START = "START_SENSITIVITY_OVERLAY"
        const val ACTION_STOP = "STOP_SENSITIVITY_OVERLAY"

        private const val CHANNEL_ID = "aim_sens_overlay"
        private const val NOTIFICATION_ID = 501
        private const val PREFS_NAME = "aim_sens_analysis"
    }

    private var windowManager: WindowManager? = null
    private var panel: LinearLayout? = null
    private var content: LinearLayout? = null
    private var windowParams: WindowManager.LayoutParams? = null

    private lateinit var statusText: TextView
    private lateinit var xText: TextView
    private lateinit var yText: TextView
    private lateinit var confidenceText: TextView
    private lateinit var blocksText: TextView
    private lateinit var updateText: TextView

    private val handler = Handler(Looper.getMainLooper())

    private val preferences by lazy {
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
    }

    private var initialX = 0
    private var initialY = 0
    private var initialTouchX = 0f
    private var initialTouchY = 0f

    private val refreshTask = object : Runnable {
        override fun run() {
            updateLiveData()
            handler.postDelayed(this, 500)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int
    ): Int {

        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }

        try {
            createNotificationChannel()

            val notification = buildNotification()

            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(
                    NOTIFICATION_ID,
                    notification
                )
            }

            if (panel == null) {
                showPanel()
            }

            handler.removeCallbacks(refreshTask)
            handler.post(refreshTask)

        } catch (e: Exception) {
            Toast.makeText(
                this,
                "Overlay error: ${e.message}",
                Toast.LENGTH_LONG
            ).show()

            stopSelf()
        }

        return START_NOT_STICKY
    }

    private fun createNotificationChannel() {

        if (Build.VERSION.SDK_INT >= 26) {

            val channel = NotificationChannel(
                CHANNEL_ID,
                "AIM SENS Live Analysis",
                NotificationManager.IMPORTANCE_LOW
            )

            val manager =
                getSystemService(NOTIFICATION_SERVICE)
                    as NotificationManager

            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {

        val openIntent = Intent(
            this,
            MainActivity::class.java
        )

        val pending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                PendingIntent.FLAG_IMMUTABLE
        )

        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("AIM SENS V5")
            .setContentText("Live screen analysis")
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentIntent(pending)
            .setOngoing(true)
            .build()
    }

    private fun dp(value: Int): Int {
        return (
            value * resources.displayMetrics.density
        ).toInt()
    }

    private fun background(
        color: Int,
        borderColor: Int = Color.TRANSPARENT
    ): GradientDrawable {

        return GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(12).toFloat()

            if (borderColor != Color.TRANSPARENT) {
                setStroke(dp(1), borderColor)
            }
        }
    }

    private fun makeText(
        value: String,
        size: Float,
        color: Int,
        alignment: Int = Gravity.CENTER
    ): TextView {

        return TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            gravity = alignment
            setPadding(dp(7), dp(7), dp(7), dp(7))
        }
    }

    private fun makeButton(
        value: String,
        action: () -> Unit
    ): TextView {

        return makeText(
            value,
            15f,
            Color.WHITE
        ).apply {

            background = background(
                Color.rgb(38, 55, 80),
                Color.rgb(53, 230, 173)
            )

            setOnClickListener {
                action()
            }
        }
    }

    private fun metricRow(
        label: String,
        value: TextView
    ): LinearLayout {

        return LinearLayout(this).apply {

            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL

            addView(
                makeText(
                    label,
                    12f,
                    Color.LTGRAY,
                    Gravity.START
                ),
                LinearLayout.LayoutParams(
                    0,
                    dp(38),
                    1f
                )
            )

            addView(
                value,
                LinearLayout.LayoutParams(
                    dp(125),
                    dp(38)
                )
            )
        }
    }

    private fun showPanel() {

        val wm = getSystemService(WINDOW_SERVICE)
            as WindowManager

        windowManager = wm

        val root = LinearLayout(this).apply {

            orientation = LinearLayout.VERTICAL

            setPadding(
                dp(9),
                dp(9),
                dp(9),
                dp(9)
            )

            background = background(
                Color.rgb(15, 25, 40),
                Color.rgb(53, 230, 173)
            )

            elevation = dp(10).toFloat()
        }

        // HEADER

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL

            background = background(
                Color.rgb(29, 48, 69)
            )
        }

        val title = makeText(
            "AIM SENS V5",
            16f,
            Color.rgb(53, 230, 173)
        )

        header.addView(
            title,
            LinearLayout.LayoutParams(
                0,
                dp(45),
                1f
            )
        )

        val minimize = makeButton("−") {

            content?.let {
                it.visibility =
                    if (it.visibility == View.VISIBLE)
                        View.GONE
                    else
                        View.VISIBLE
            }
        }

        header.addView(
            minimize,
            LinearLayout.LayoutParams(
                dp(42),
                dp(40)
            )
        )

        val close = makeButton("X") {
            stopSelf()
        }

        header.addView(
            close,
            LinearLayout.LayoutParams(
                dp(42),
                dp(40)
            )
        )

        root.addView(header)

        // LIVE ANALYSIS CONTENT

        val body = LinearLayout(this).apply {

            orientation = LinearLayout.VERTICAL

            setPadding(
                dp(5),
                dp(9),
                dp(5),
                dp(5)
            )
        }

        content = body

        body.addView(
            makeText(
                "LIVE SCREEN ANALYSIS",
                13f,
                Color.rgb(53, 230, 173)
            )
        )

        statusText = makeText(
            "WAITING FOR CAPTURE",
            12f,
            Color.YELLOW
        )

        body.addView(statusText)

        body.addView(
            metricRow(
                "SCENE MOVEMENT X",
                makeText("-- px", 13f, Color.WHITE).also {
                    xText = it
                }
            )
        )

        body.addView(
            metricRow(
                "SCENE MOVEMENT Y",
                makeText("-- px", 13f, Color.WHITE).also {
                    yText = it
                }
            )
        )

        body.addView(
            metricRow(
                "CONFIDENCE",
                makeText("--", 13f, Color.WHITE).also {
                    confidenceText = it
                }
            )
        )

        body.addView(
            metricRow(
                "TRACKED BLOCKS",
                makeText("--", 13f, Color.WHITE).also {
                    blocksText = it
                }
            )
        )

        updateText = makeText(
            "NO DATA",
            10f,
            Color.LTGRAY
        )

        body.addView(updateText)

        body.addView(
            makeText(
                "Motion data only - not a sensitivity recommendation.",
                10f,
                Color.LTGRAY
            )
        )

        root.addView(body)

        val params = WindowManager.LayoutParams(
            dp(295),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {

            gravity = Gravity.TOP or Gravity.START
            x = dp(16)
            y = dp(140)
        }

        windowParams = params
        panel = root

        enableDrag(title)

        wm.addView(root, params)

        updateLiveData()
    }

    // READ ANALYSIS RESULTS

    private fun updateLiveData() {

        if (!::statusText.isInitialized) return

        val status = preferences.getString(
            "analysis_status",
            "Waiting for capture"
        ) ?: "Waiting for capture"

        val dx = preferences.getFloat(
            "scene_dx_px",
            0f
        )

        val dy = preferences.getFloat(
            "scene_dy_px",
            0f
        )

        val confidence = preferences.getFloat(
            "confidence",
            0f
        )

        val blocks = preferences.getInt(
            "tracked_blocks",
            0
        )

        val updatedAt = preferences.getLong(
            "updated_at",
            0L
        )

        val age = if (updatedAt > 0L) {
            System.currentTimeMillis() - updatedAt
        } else {
            Long.MAX_VALUE
        }

        val isFresh = age <= 2500L

        statusText.text = when {

            updatedAt == 0L ->
                "WAITING FOR CAPTURE"

            status.contains(
                "stopped",
                ignoreCase = true
            ) ->
                "CAPTURE STOPPED"

            !isFresh ->
                "NO LIVE DATA"

            else ->
                status.uppercase(Locale.US)
        }

        statusText.setTextColor(
            if (isFresh)
                Color.rgb(53, 230, 173)
            else
                Color.YELLOW
        )

        if (updatedAt > 0L) {

            xText.text = String.format(
                Locale.US,
                "%+.1f px",
                dx
            )

            yText.text = String.format(
                Locale.US,
                "%+.1f px",
                dy
            )

            confidenceText.text = String.format(
                Locale.US,
                "%.0f%%",
                confidence * 100f
            )

            blocksText.text = blocks.toString()

            updateText.text =
                if (isFresh) {
                    "UPDATED ${age / 1000.0}s AGO"
                } else {
                    "LAST DATA: ${age / 1000}s AGO"
                }

        } else {

            xText.text = "-- px"
            yText.text = "-- px"
            confidenceText.text = "--"
            blocksText.text = "--"
            updateText.text = "NO DATA RECEIVED"
        }
    }

    // DRAG WINDOW

    private fun enableDrag(view: View) {

        view.setOnTouchListener { _, event ->

            val params = windowParams
                ?: return@setOnTouchListener false

            when (event.action) {

                MotionEvent.ACTION_DOWN -> {

                    initialX = params.x
                    initialY = params.y

                    initialTouchX = event.rawX
                    initialTouchY = event.rawY

                    true
                }

                MotionEvent.ACTION_MOVE -> {

                    params.x = initialX +
                        (event.rawX - initialTouchX).toInt()

                    params.y = initialY +
                        (event.rawY - initialTouchY).toInt()

                    try {

                        panel?.let {
                            windowManager?.updateViewLayout(
                                it,
                                params
                            )
                        }

                    } catch (_: Exception) {}

                    true
                }

                else -> true
            }
        }
    }

    override fun onDestroy() {

        handler.removeCallbacks(refreshTask)

        try {
            panel?.let {
                windowManager?.removeView(it)
            }
        } catch (_: Exception) {}

        panel = null
        content = null
        windowParams = null
        windowManager = null

        stopForeground(STOP_FOREGROUND_REMOVE)

        super.onDestroy()
    }
}
