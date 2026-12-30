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
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class SensitivityOverlayService : Service() {

    private var windowManager: WindowManager? = null
    private var panel: LinearLayout? = null
    private var content: LinearLayout? = null

    private lateinit var profileTitle: TextView
    private lateinit var valuesText: TextView

    private var selectedProfile = "BALANCED"

    private var initialX = 0
    private var initialY = 0
    private var initialTouchX = 0f
    private var initialTouchY = 0f

    data class Profile(
        val camera: Int,
        val ads: Int,
        val firing: Int,
        val gyro: Int
    )

    private val profiles = linkedMapOf(
        "PRECISE" to Profile(90, 80, 75, 200),
        "BALANCED" to Profile(110, 95, 90, 250),
        "FAST" to Profile(130, 110, 105, 300)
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
            stopSelf()
            return START_NOT_STICKY
        }

        try {
            createNotificationChannel()

            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(
                    NOTIFICATION_ID,
                    buildNotification(),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(
                    NOTIFICATION_ID,
                    buildNotification()
                )
            }

            showPanel()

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
                "AIM SENS Overlay",
                NotificationManager.IMPORTANCE_LOW
            )

            val manager =
                getSystemService(NOTIFICATION_SERVICE)
                    as NotificationManager

            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {

        val intent = Intent(this, MainActivity::class.java)

        val pending = PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                PendingIntent.FLAG_IMMUTABLE
        )

        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("AIM SENS is running")
            .setContentText("Sensitivity overlay is active")
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentIntent(pending)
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
        borderColor: Int = Color.TRANSPARENT
    ): GradientDrawable {

        return GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(10).toFloat()

            if (borderColor != Color.TRANSPARENT) {
                setStroke(dp(2), borderColor)
            }
        }
    }

    private fun makeText(
        value: String,
        size: Float,
        color: Int
    ): TextView {

        return TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            gravity = Gravity.CENTER
            setPadding(dp(6), dp(8), dp(6), dp(8))
        }
    }

    private fun makeButton(
        value: String,
        selected: Boolean = false,
        action: () -> Unit
    ): Button {

        return Button(this).apply {
            text = value
            textSize = 11f
            isAllCaps = true
            setTextColor(Color.WHITE)

            background = makeBackground(
                if (selected)
                    Color.rgb(20, 125, 92)
                else
                    Color.rgb(38, 55, 80),
                if (selected)
                    Color.rgb(53, 230, 173)
                else
                    Color.rgb(65, 80, 100)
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
            setPadding(dp(9), dp(9), dp(9), dp(9))
            background = makeBackground(
                Color.rgb(16, 25, 40),
                Color.rgb(53, 230, 173)
            )
            elevation = dp(10).toFloat()
        }

        // HEADER

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = makeBackground(
                Color.rgb(29, 48, 69)
            )
        }

        val title = makeText(
            "AIM SENS | BR",
            15f,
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
                dp(45),
                dp(42)
            )
        )

        val close = makeButton("X") {
            stopSelf()
        }

        header.addView(
            close,
            LinearLayout.LayoutParams(
                dp(45),
                dp(42)
            )
        )

        root.addView(header)

        // CONTENT

        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(8), dp(4), dp(4))
        }

        content = body

        profileTitle = makeText(
            "PROFILE: BALANCED",
            14f,
            Color.rgb(53, 230, 173)
        )

        body.addView(profileTitle)

        valuesText = makeText(
            "",
            14f,
            Color.WHITE
        )

        body.addView(valuesText)

        // PROFILE BUTTONS

        val buttonsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        profiles.keys.forEach { name ->

            val button = makeButton(
                name,
                name == selectedProfile
            ) {
                selectProfile(name)
            }

            buttonsRow.addView(
                button,
                LinearLayout.LayoutParams(
                    0,
                    dp(48),
                    1f
                ).apply {
                    setMargins(
                        dp(2),
                        dp(4),
                        dp(2),
                        dp(4)
                    )
                }
            )
        }

        body.addView(buttonsRow)

        body.addView(
            makeText(
                "MANUAL SETTINGS ONLY",
                10f,
                Color.LTGRAY
            )
        )

        root.addView(body)

        // WINDOW SETTINGS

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

        panel = root

        enableDrag(title)

        wm.addView(root, params)

        selectProfile(selectedProfile)
    }

    // UPDATE PROFILE VALUES

    private fun selectProfile(name: String) {

        val profile = profiles[name] ?: return

        selectedProfile = name

        profileTitle.text = "PROFILE: $name"

        valuesText.text =
            "CAMERA SENSITIVITY: ${profile.camera}\n\n" +
            "ADS SENSITIVITY: ${profile.ads}\n\n" +
            "FIRING SENSITIVITY: ${profile.firing}\n\n" +
            "GYROSCOPE: ${profile.gyro}"

        // Update button appearance

        val buttonsRow = content?.getChildAt(2)
            as? LinearLayout ?: return

        for (i in 0 until buttonsRow.childCount) {

            val button = buttonsRow.getChildAt(i)
                as? Button ?: continue

            val nameAtIndex =
                profiles.keys.elementAt(i)

            button.background = makeBackground(
                if (nameAtIndex == selectedProfile)
                    Color.rgb(20, 125, 92)
                else
                    Color.rgb(38, 55, 80),
                if (nameAtIndex == selectedProfile)
                    Color.rgb(53, 230, 173)
                else
                    Color.rgb(65, 80, 100)
            )
        }
    }

    // DRAG WINDOW

    private fun enableDrag(view: View) {

        view.setOnTouchListener { _, event ->

            val params = panel?.layoutParams
                as? WindowManager.LayoutParams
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

        try {
            panel?.let {
                windowManager?.removeView(it)
            }
        } catch (_: Exception) {}

        panel = null
        content = null
        windowManager = null

        stopForeground(STOP_FOREGROUND_REMOVE)

        super.onDestroy()
    }
}
