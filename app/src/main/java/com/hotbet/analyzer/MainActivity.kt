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

    private lateinit var captureStatus: TextView
    private lateinit var overlayStatus: TextView

    private val captureRequestCode = 404
    private val notificationRequestCode = 505

    private var pendingOverlayStart = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(30, 40, 30, 30)
        }

        layout.addView(TextView(this).apply {
            text = "AIM SENS V5"
            textSize = 29f
            gravity = Gravity.CENTER
        })

        layout.addView(TextView(this).apply {
            text = "UNIVERSAL SCREEN MOTION ANALYZER"
            textSize = 13f
            gravity = Gravity.CENTER
        })

        layout.addView(TextView(this).apply {
            text = "\nOVERLAY CONTROL"
            textSize = 19f
        })

        overlayStatus = TextView(this).apply {
            text = "Overlay permission: Checking..."
            textSize = 14f
            setPadding(0, 12, 0, 12)
        }

        layout.addView(overlayStatus)

        layout.addView(Button(this).apply {
            text = "1. ENABLE OVERLAY PERMISSION"

            setOnClickListener {
                openOverlaySettings()
            }
        })

        layout.addView(Button(this).apply {
            text = "2. START FLOATING PANEL"

            setOnClickListener {
                startOverlay()
            }
        })

        layout.addView(Button(this).apply {
            text = "3. STOP FLOATING PANEL"

            setOnClickListener {
                stopService(
                    Intent(
                        this@MainActivity,
                        SensitivityOverlayService::class.java
                    )
                )

                overlayStatus.text = "Overlay stopped."
            }
        })

        layout.addView(TextView(this).apply {
            text = "\nSCREEN ANALYSIS"
            textSize = 19f
        })

        captureStatus = TextView(this).apply {
            text = "Screen capture: Not started"
            textSize = 14f
            setPadding(0, 12, 0, 12)
        }

        layout.addView(captureStatus)

        layout.addView(Button(this).apply {
            text = "4. START SCREEN ANALYSIS"

            setOnClickListener {
                requestScreenCapture()
            }
        })

        layout.addView(Button(this).apply {
            text = "5. STOP SCREEN ANALYSIS"

            setOnClickListener {
                stopService(
                    Intent(
                        this@MainActivity,
                        CaptureService::class.java
                    )
                )

                captureStatus.text = "Screen analysis stopped."
            }
        })

        layout.addView(TextView(this).apply {
            text = """
                
                ABOUT AIM SENS V5

                • Screen movement analysis
                • Live motion measurements
                • Confidence reporting
                • Manual sensitivity calibration

                IMPORTANT:
                Motion measurements are not direct recoil measurements.
                Sensitivity recommendations require additional testing.

                This application does not control weapons or modify
                Call of Duty Mobile settings automatically.
            """.trimIndent()

            textSize = 13f
            setPadding(0, 20, 0, 10)
        })

        setContentView(
            ScrollView(this).apply {
                addView(layout)
            }
        )
    }

    private fun openOverlaySettings() {

        if (!Settings.canDrawOverlays(this)) {

            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )

            startActivity(intent)

        } else {

            overlayStatus.text =
                "Overlay permission is enabled."
        }
    }

    private fun startOverlay() {

        if (!Settings.canDrawOverlays(this)) {

            overlayStatus.text =
                "Please enable overlay permission first."

            openOverlaySettings()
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
                arrayOf(
                    Manifest.permission.POST_NOTIFICATIONS
                ),
                notificationRequestCode
            )

            return
        }

        launchOverlayService()
    }

    private fun launchOverlayService() {

        if (!Settings.canDrawOverlays(this)) {
            overlayStatus.text =
                "Overlay permission is not enabled."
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
                "Overlay start requested."

        } catch (e: Exception) {

            overlayStatus.text =
                "Overlay error: ${e.message}"
        }
    }

    private fun requestScreenCapture() {

        try {

            val manager =
                getSystemService(
                    MEDIA_PROJECTION_SERVICE
                ) as MediaProjectionManager

            startActivityForResult(
                manager.createScreenCaptureIntent(),
                captureRequestCode
            )

        } catch (e: Exception) {

            captureStatus.text =
                "Capture request error: ${e.message}"
        }
    }

    private fun launchCaptureService(
        resultCode: Int,
        data: Intent
    ) {

        val serviceIntent = Intent(
            this,
            CaptureService::class.java
        ).apply {

            action = CaptureService.ACTION_START

            putExtra("resultCode", resultCode)
            putExtra("data", data)
        }

        try {

            ContextCompat.startForegroundService(
                this,
                serviceIntent
            )

            captureStatus.text =
                "Screen analysis started."

        } catch (e: Exception) {

            captureStatus.text =
                "Capture service error: ${e.message}"
        }
    }

    override fun onResume() {
        super.onResume()

        if (::overlayStatus.isInitialized) {

            overlayStatus.text =
                if (Settings.canDrawOverlays(this)) {
                    "Overlay permission: ENABLED"
                } else {
                    "Overlay permission: NOT ENABLED"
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

        if (
            requestCode == notificationRequestCode &&
            pendingOverlayStart
        ) {

            pendingOverlayStart = false

            // Continue even if notification permission
            // was denied. Android still controls FGS rules.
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
            requestCode == captureRequestCode &&
            resultCode == RESULT_OK &&
            data != null
        ) {

            launchCaptureService(
                resultCode,
                data
            )

        } else if (requestCode == captureRequestCode) {

            captureStatus.text =
                "Screen capture permission was cancelled."
        }
    }
}
