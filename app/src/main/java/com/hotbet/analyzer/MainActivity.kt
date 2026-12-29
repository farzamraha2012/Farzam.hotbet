package com.example.hotbetanalyzer

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.Manifest
import android.content.pm.PackageManager
import android.view.Gravity
import android.widget.*
import androidx.core.content.ContextCompat

class MainActivity : Activity() {

    private lateinit var status: TextView
    private lateinit var overlayStatus: TextView

    private val requestCode = 404
    private val notificationRequestCode = 505

    private var pendingOverlayStart = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(30, 40, 30, 30)
        }

        layout.addView(TextView(this).apply {
            text = "🎯 AIM SENSITIVITY"
            textSize = 27f
            gravity = Gravity.CENTER
        })

        layout.addView(TextView(this).apply {
            text = "ابزار پیشنهاد تنظیمات کالاف دیوتی موبایل"
            textSize = 15f
            gravity = Gravity.CENTER
        })

        layout.addView(TextView(this).apply {
            text = "\nبخش پنجره شناور"
            textSize = 20f
        })

        overlayStatus = TextView(this).apply {
            text = "وضعیت: در انتظار مجوز"
            textSize = 15f
            setPadding(0, 15, 0, 15)
        }

        layout.addView(overlayStatus)

        layout.addView(Button(this).apply {
            text = "۱. فعال کردن مجوز پنجره شناور"

            setOnClickListener {
                if (!Settings.canDrawOverlays(this@MainActivity)) {
                    val intent = Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )

                    startActivity(intent)
                } else {
                    overlayStatus.text =
                        "مجوز پنجره شناور فعال است."
                }
            }
        })

        layout.addView(Button(this).apply {
            text = "۲. اجرای پنجره شناور سنس"

            setOnClickListener {
                startOverlay()
            }
        })

        layout.addView(Button(this).apply {
            text = "۳. بستن پنجره شناور"

            setOnClickListener {
                stopService(
                    Intent(
                        this@MainActivity,
                        SensitivityOverlayService::class.java
                    )
                )

                overlayStatus.text = "پنجره شناور بسته شد."
            }
        })

        layout.addView(TextView(this).apply {
            text = "\nبخش قدیمی Capture"
            textSize = 19f
        })

        status = TextView(this).apply {
            text = "سرویس خواندن صفحه متوقف است."
            textSize = 14f
            setPadding(0, 10, 0, 10)
        }

        layout.addView(status)

        layout.addView(Button(this).apply {
            text = "فعال کردن مجوز ضبط صفحه"

            setOnClickListener {
                if (!Settings.canDrawOverlays(this@MainActivity)) {
                    startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:$packageName")
                        )
                    )
                } else {
                    val manager =
                        getSystemService(
                            MEDIA_PROJECTION_SERVICE
                        ) as MediaProjectionManager

                    startActivityForResult(
                        manager.createScreenCaptureIntent(),
                        requestCode
                    )
                }
            }
        })

        layout.addView(Button(this).apply {
            text = "توقف سرویس Capture"

            setOnClickListener {
                stopService(
                    Intent(
                        this@MainActivity,
                        CaptureService::class.java
                    )
                )

                status.text = "سرویس Capture متوقف شد."
            }
        })

        layout.addView(TextView(this).apply {
            text = "\nتنظیمات پیشنهادی فقط برای کمک به انتخاب دستی حساسیت هستند. این برنامه تنظیمات داخلی بازی را مستقیماً تغییر نمی‌دهد."
            textSize = 13f
        })

        setContentView(
            ScrollView(this).apply {
                addView(layout)
            }
        )
    }

    private fun startOverlay() {

        if (!Settings.canDrawOverlays(this)) {

            overlayStatus.text =
                "ابتدا مجوز پنجره شناور را فعال کن."

            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
            )

            return
        }

        if (
            Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {

            pendingOverlayStart = true

            requestPermissions(
                arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                notificationRequestCode
            )

            return
        }

        launchOverlayService()
    }

    private fun launchOverlayService() {

        if (!Settings.canDrawOverlays(this)) {
            overlayStatus.text = "مجوز پنجره شناور فعال نیست."
            return
        }

        val intent = Intent(
            this,
            SensitivityOverlayService::class.java
        ).apply {
            action =
                SensitivityOverlayService.ACTION_START
        }

        try {

            ContextCompat.startForegroundService(
                this,
                intent
            )

            overlayStatus.text =
                "درخواست اجرای پنجره شناور ارسال شد."

        } catch (e: Exception) {

            overlayStatus.text =
                "خطا در اجرای سرویس: ${e.message}"

        }
    }

    override fun onResume() {
        super.onResume()

        if (::overlayStatus.isInitialized) {
            overlayStatus.text =
                if (Settings.canDrawOverlays(this)) {
                    "مجوز پنجره شناور فعال است."
                } else {
                    "مجوز پنجره شناور هنوز فعال نشده است."
                }
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(
            requestCode,
            permissions,
            grantResults
        )

        if (requestCode == notificationRequestCode &&
            pendingOverlayStart
        ) {

            pendingOverlayStart = false

            // مجوز اعلان برای نمایش بهتر وضعیت سرویس است.
            // شروع سرویس به این مجوز وابسته نیست.
            launchOverlayService()
        }
    }

    @Deprecated("Compatibility")
    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?
    ) {
        super.onActivityResult(
            requestCode,
            resultCode,
            data
        )

        if (
            requestCode == this.requestCode &&
            resultCode == RESULT_OK &&
            data != null
        ) {

            val service = Intent(
                this,
                CaptureService::class.java
            ).apply {
                action = CaptureService.ACTION_START
                putExtra("resultCode", resultCode)
                putExtra("data", data)
            }

            ContextCompat.startForegroundService(
                this,
                service
            )

            status.text =
                "سرویس Capture در حال اجراست."
        }
    }
}
