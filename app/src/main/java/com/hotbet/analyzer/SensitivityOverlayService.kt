package com.example.hotbetanalyzer

import android.app.Service
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import android.content.pm.ServiceInfo

class SensitivityOverlayService : Service() {

    private var windowManager: WindowManager? = null
    private var panel: LinearLayout? = null
    private var body: LinearLayout? = null
    private var valuesText: TextView? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    private var currentProfile = "متعادل"

    data class Profile(
        val camera: Int,
        val ads: Int,
        val firing: Int,
        val gyro: Int
    )

    private val profiles = mapOf(
        "دقیق" to Profile(90, 80, 75, 200),
        "متعادل" to Profile(110, 95, 90, 250),
        "سریع" to Profile(130, 110, 105, 300)
    )

    companion object {
        const val ACTION_START = "START_SENSITIVITY_OVERLAY"
        const val ACTION_STOP = "STOP_SENSITIVITY_OVERLAY"

        private const val CHANNEL_ID = "sensitivity_overlay"
        private const val NOTIFICATION_ID = 501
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
            Toast.makeText(
                this,
                "مجوز پنجره شناور فعال نیست",
                Toast.LENGTH_LONG
            ).show()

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

            showPanel()

        } catch (e: Exception) {
            Toast.makeText(
                this,
                "خطای اجرای پنجره: ${e.message}",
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
                "پنجره شناور تنظیم سنس",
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

        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                PendingIntent.FLAG_IMMUTABLE
        )

        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("AIM SENSITIVITY فعال است")
            .setContentText("پنجره شناور تنظیم سنس فعال است")
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()
    }

    private fun dp(value: Int): Int {
        return (
            value * resources.displayMetrics.density
        ).toInt()
    }

    private fun makeBackground(
        color: Int,
        stroke: Int = Color.TRANSPARENT
    ): GradientDrawable {

        return GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(12).toFloat()

            if (stroke != Color.TRANSPARENT) {
                setStroke(dp(1), stroke)
            }
        }
    }

    private fun makeLabel(
        textValue: String,
        size: Float = 14f,
        color: Int = Color.WHITE
    ): TextView {

        return TextView(this).apply {
            text = textValue
            textSize = size
            setTextColor(color)
            gravity = Gravity.CENTER
            setPadding(dp(6), dp(7), dp(6), dp(7))
        }
    }

    private fun makeButton(
        textValue: String,
        action: () -> Unit
    ): TextView {

        return TextView(this).apply {
            text = textValue
            textSize = 12f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setPadding(dp(9), dp(10), dp(9), dp(10))

            setBackground(
                makeBackground(
                    Color.rgb(38, 55, 80),
                    Color.rgb(53, 230, 173)
                )
            )

            setOnClickListener {
                action()
            }
        }
    }

    private fun showPanel() {

        if (panel != null) return

        val wm = getSystemService(WINDOW_SERVICE)
            as WindowManager

        windowManager = wm

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL

            setBackground(
                makeBackground(
                    Color.rgb(16, 25, 40),
                    Color.rgb(53, 230, 173)
                )
            )

            setPadding(dp(8), dp(8), dp(8), dp(8))
            elevation = dp(10).toFloat()
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL

            setBackground(
                makeBackground(
                    Color.rgb(29, 48, 69)
                )
            )
        }

        val title = makeLabel(
            "🎯 AIM SENS",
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
            val content = body

            content?.visibility =
                if (content.visibility == View.VISIBLE)
                    View.GONE
                else
                    View.VISIBLE
        }

        header.addView(
            minimize,
            LinearLayout.LayoutParams(
                dp(42),
                dp(40)
            )
        )

        val close = makeButton("×") {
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

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(8), dp(4), dp(4))
        }

        body = content

        content.addView(
            makeLabel(
                "پروفایل پیشنهادی",
                14f,
                Color.rgb(53, 230, 173)
            )
        )

        valuesText = makeLabel(
            "",
            13f,
            Color.WHITE
        )

        content.addView(valuesText)

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        listOf("دقیق", "متعادل", "سریع").forEach { name ->

            val button = makeButton(name) {
                selectProfile(name)
            }

            row.addView(
                button,
                LinearLayout.LayoutParams(
                    0,
                    dp(42),
                    1f
                ).apply {
                    setMargins(
                        dp(2),
                        dp(5),
                        dp(2),
                        dp(5)
                    )
                }
            )
        }

        content.addView(row)

        content.addView(
            makeLabel(
                "اعداد نمونه هستند؛ برای شروع دستی در بازی وارد کن.",
                10f,
                Color.LTGRAY
            )
        )

        root.addView(content)

        val params = WindowManager.LayoutParams(
            dp(285),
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

        layoutParams = params

        enableDrag(title)

        try {
            wm.addView(root, params)
            panel = root
            selectProfile(currentProfile)

        } catch (e: Exception) {
            panel = null
            Toast.makeText(
                this,
                "نمایش پنجره شناور ناموفق بود",
                Toast.LENGTH_LONG
            ).show()

            stopSelf()
        }
    }

    private fun selectProfile(name: String) {

        val profile = profiles[name] ?: return

        currentProfile = name

        valuesText?.text =
            "دوربین: ${profile.camera}\n" +
            "ADS: ${profile.ads}\n" +
            "حساسیت شلیک: ${profile.firing}\n" +
            "ژیروسکوپ: ${profile.gyro}"
    }

    private fun enableDrag(view: View) {

        view.setOnTouchListener { _, event ->

            val params = layoutParams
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

                    val activePanel = panel
                    val wm = windowManager

                    if (activePanel != null && wm != null) {
                        try {
                            wm.updateViewLayout(
                                activePanel,
                                params
                            )
                        } catch (_: Exception) {}
                    }

                    true
                }

                MotionEvent.ACTION_UP,
                MotionEvent.ACTION_CANCEL -> true

                else -> false
            }
        }
    }

    private var initialX = 0
    private var initialY = 0
    private var initialTouchX = 0f
    private var initialTouchY = 0f

    override fun onDestroy() {

        try {
            val activePanel = panel

            if (activePanel != null) {
                windowManager?.removeView(activePanel)
            }
        } catch (_: Exception) {}

        panel = null
        body = null
        valuesText = null
        layoutParams = null

        stopForeground(STOP_FOREGROUND_REMOVE)

        super.onDestroy()
    }
}
