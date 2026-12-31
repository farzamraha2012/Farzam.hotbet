package com.example.hotbetanalyzer

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.content.pm.ServiceInfo

class CaptureService : Service() {

    companion object {
        const val ACTION_START =
            "com.example.hotbetanalyzer.START"

        const val ACTION_STOP =
            "com.example.hotbetanalyzer.STOP"

        private const val CHANNEL_ID = "aim_sens_capture"
        private const val NOTIFICATION_ID = 71
        private const val PREFS_NAME = "aim_sens_analysis"
        private const val FRAME_INTERVAL = 350L
    }

    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var reader: ImageReader? = null

    private var worker: HandlerThread? = null
    private var captureHandler: Handler? = null

    private var previousFrame: Bitmap? = null

    private var lastFrameAt = 0L

    private val analyzer = RecoilAnalyzer()

    private val mainHandler =
        Handler(Looper.getMainLooper())

    private val preferences by lazy {
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
    }

    private val projectionCallback =
        object : MediaProjection.Callback() {

            override fun onStop() {
                mainHandler.post {
                    stopSelf()
                }
            }
        }

    override fun onBind(intent: Intent?): IBinder? {
        return null
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int
    ): Int {

        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (intent?.action != ACTION_START) {
            return START_NOT_STICKY
        }

        if (projection != null) {
            stopCaptureResources()
        }

        try {

            val notification = buildNotification()

            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                )
            } else {
                startForeground(
                    NOTIFICATION_ID,
                    notification
                )
            }

            val resultCode = intent.getIntExtra(
                "resultCode",
                Activity.RESULT_CANCELED
            )

            @Suppress("DEPRECATION")
            val data: Intent? =
                if (Build.VERSION.SDK_INT >= 33) {
                    intent.getParcelableExtra(
                        "data",
                        Intent::class.java
                    )
                } else {
                    intent.getParcelableExtra("data")
                }

            if (
                resultCode != Activity.RESULT_OK ||
                data == null
            ) {
                updateStatus("Screen capture permission missing")
                stopSelf()
                return START_NOT_STICKY
            }

            startCapture(resultCode, data)

        } catch (e: Exception) {

            updateStatus(
                "Capture error: ${e.message ?: "Unknown error"}"
            )

            stopSelf()
        }

        return START_NOT_STICKY
    }

    private fun createNotificationChannel() {

        if (Build.VERSION.SDK_INT >= 26) {

            val channel = NotificationChannel(
                CHANNEL_ID,
                "AIM SENS Screen Analysis",
                NotificationManager.IMPORTANCE_LOW
            )

            val manager =
                getSystemService(
                    NotificationManager::class.java
                )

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
            .setContentTitle("AIM SENS is analyzing")
            .setContentText("Screen motion analysis is active")
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()
    }

    private fun startCapture(
        resultCode: Int,
        data: Intent
    ) {

        val manager =
            getSystemService(
                MEDIA_PROJECTION_SERVICE
            ) as MediaProjectionManager

        val mediaProjection =
            manager.getMediaProjection(resultCode, data)

        projection = mediaProjection

        mediaProjection.registerCallback(
            projectionCallback,
            mainHandler
        )

        val metrics = resources.displayMetrics

        val width = metrics.widthPixels
        val height = metrics.heightPixels
        val density = metrics.densityDpi

        worker = HandlerThread(
            "AIM-SENS-Frame-Analyzer"
        ).also {
            it.start()
        }

        captureHandler = Handler(worker!!.looper)

        reader = ImageReader.newInstance(
            width,
            height,
            PixelFormat.RGBA_8888,
            2
        )

        reader!!.setOnImageAvailableListener(
            { imageReader ->
                processAvailableFrame(imageReader)
            },
            captureHandler
        )

        display = mediaProjection.createVirtualDisplay(
            "AIM-SENS-Screen",
            width,
            height,
            density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader!!.surface,
            null,
            captureHandler
        )

        lastFrameAt = 0L

        updateStatus(
            "Capture active - waiting for frames"
        )
    }

    private fun processAvailableFrame(
        imageReader: ImageReader
    ) {

        val image = try {
            imageReader.acquireLatestImage()
        } catch (_: Exception) {
            null
        } ?: return

        val now = SystemClock.elapsedRealtime()

        if (now - lastFrameAt < FRAME_INTERVAL) {
            image.close()
            return
        }

        lastFrameAt = now

        val currentFrame = try {
            imageToBitmap(image)
        } catch (_: Exception) {
            null
        } finally {
            image.close()
        } ?: return

        val oldFrame = previousFrame

        previousFrame = currentFrame

        if (oldFrame == null) {

            updateStatus(
                "Baseline captured - analyzing movement"
            )

            return
        }

        val result = try {

            analyzer.analyze(
                oldFrame,
                currentFrame
            )

        } catch (_: Exception) {

            null

        } finally {

            if (!oldFrame.isRecycled) {
                oldFrame.recycle()
            }
        }

        if (result == null) {

            updateStatus(
                "Low confidence - waiting for clearer frames"
            )

            return
        }

        saveAnalysis(
            result.sceneDxPx,
            result.sceneDyPx,
            result.confidence,
            result.trackedBlocks
        )
    }

    private fun imageToBitmap(
        image: Image
    ): Bitmap? {

        val plane = image.planes.firstOrNull()
            ?: return null

        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride

        if (pixelStride <= 0) return null

        val paddedWidth =
            rowStride / pixelStride

        if (paddedWidth < image.width) {
            return null
        }

        val paddedBitmap = Bitmap.createBitmap(
            paddedWidth,
            image.height,
            Bitmap.Config.ARGB_8888
        )

        try {

            val buffer = plane.buffer
            buffer.rewind()

            paddedBitmap.copyPixelsFromBuffer(
                buffer
            )

            if (paddedWidth == image.width) {
                return paddedBitmap
            }

            val cropped = Bitmap.createBitmap(
                paddedBitmap,
                0,
                0,
                image.width,
                image.height
            )

            if (cropped !== paddedBitmap) {
                paddedBitmap.recycle()
            }

            return cropped

        } catch (e: Exception) {

            if (!paddedBitmap.isRecycled) {
                paddedBitmap.recycle()
            }

            throw e
        }
    }

    private fun saveAnalysis(
        dx: Float,
        dy: Float,
        confidence: Float,
        trackedBlocks: Int
    ) {

        preferences.edit()
            .putFloat("scene_dx_px", dx)
            .putFloat("scene_dy_px", dy)
            .putFloat("confidence", confidence)
            .putInt("tracked_blocks", trackedBlocks)
            .putLong(
                "updated_at",
                System.currentTimeMillis()
            )
            .putString(
                "analysis_status",
                "Scene motion measured"
            )
            .apply()

        updateStatus(
            "Motion measured - confidence: " +
                "${(confidence * 100).toInt()}%"
        )
    }

    private fun updateStatus(message: String) {

        preferences.edit()
            .putString("analysis_status", message)
            .putLong(
                "updated_at",
                System.currentTimeMillis()
            )
            .apply()
    }

    private fun stopCaptureResources() {

        try {
            reader?.setOnImageAvailableListener(
                null,
                null
            )
        } catch (_: Exception) {}

        try {
            display?.release()
        } catch (_: Exception) {}

        display = null

        try {
            reader?.close()
        } catch (_: Exception) {}

        reader = null

        try {
            projection?.unregisterCallback(
                projectionCallback
            )
        } catch (_: Exception) {}

        try {
            projection?.stop()
        } catch (_: Exception) {}

        projection = null

        try {
            worker?.quitSafely()
        } catch (_: Exception) {}

        worker = null
        captureHandler = null

        previousFrame?.let {
            if (!it.isRecycled) {
                it.recycle()
            }
        }

        previousFrame = null
        lastFrameAt = 0L
    }

    override fun onDestroy() {

        stopCaptureResources()

        updateStatus("Screen analysis stopped")

        super.onDestroy()
    }
}
