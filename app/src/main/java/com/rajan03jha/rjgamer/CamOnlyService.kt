package com.rajan03jha.rjgamer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import android.widget.Toast
import livekit.org.webrtc.Camera2Enumerator
import livekit.org.webrtc.CameraVideoCapturer
import livekit.org.webrtc.CapturerObserver
import livekit.org.webrtc.EglBase
import livekit.org.webrtc.PeerConnectionFactory
import livekit.org.webrtc.SurfaceTextureHelper
import livekit.org.webrtc.VideoFrame

/** सिर्फ़ तैरता कैमरा: न screen capture, न web server, न OBS */
class CamOnlyService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private var egl: EglBase? = null
    private var helper: SurfaceTextureHelper? = null
    private var capturer: CameraVideoCapturer? = null
    @Volatile private var bubble: CameraBubble? = null
    @Volatile private var lost = false
    private lateinit var prefs: Prefs
    private var prefsListener: SharedPreferences.OnSharedPreferenceChangeListener? = null
    private var availability: CameraManager.AvailabilityCallback? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null || intent.action == STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent.action == TOGGLE_LOCK) {
            Prefs(this).let { it.cameraLocked = !it.cameraLocked }
            if (capturer != null) goForeground() // notification का बटन बदलें
        }
        running = true
        if (capturer != null) return START_NOT_STICKY
        try {
            goForeground()
            open()
        } catch (e: Exception) {
            Log.e("RJGamer", "camera only", e)
            Toast.makeText(this, "कैमरा चालू नहीं हुआ: ${e.message}", Toast.LENGTH_LONG).show()
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun goForeground() {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("camonly", "RJ Gamer Camera", NotificationManager.IMPORTANCE_LOW)
        )
        val app = PendingIntent.getActivity(this, 10, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(
            this, 11, Intent(this, CamOnlyService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE
        )
        val notification = Notification.Builder(this, "camonly")
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("RJ Gamer कैमरा चालू है")
            .setContentText("कैमरे को उँगली से कहीं भी खिसकाएँ")
            .setContentIntent(app)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(
                Notification.Action.Builder(
                    null,
                    if (Prefs(this).cameraLocked) "🔓 खोलें" else "🔒 लॉक करें",
                    PendingIntent.getService(
                        this, 12, Intent(this, CamOnlyService::class.java).setAction(TOGGLE_LOCK),
                        PendingIntent.FLAG_IMMUTABLE,
                    ),
                ).build()
            )
            .addAction(Notification.Action.Builder(null, "✖ बंद करें", stop).build())
            .build()
        startForeground(2, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA)
    }

    private fun open() {
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(applicationContext).createInitializationOptions()
        )
        prefs = Prefs(this)
        val base = EglBase.create().also { egl = it }

        val cameras = Camera2Enumerator(this)
        val front = cameras.deviceNames.firstOrNull { cameras.isFrontFacing(it) } ?: cameras.deviceNames.first()
        val camera = cameras.createCapturer(front, object : CameraVideoCapturer.CameraEventsHandler {
            override fun onCameraError(error: String) { lost = true }
            override fun onCameraDisconnected() { lost = true }
            override fun onCameraFreezed(error: String) {}
            override fun onCameraOpening(name: String) {}
            override fun onFirstFrameAvailable() { lost = false }
            override fun onCameraClosed() {}
        })
        capturer = camera
        val textures = SurfaceTextureHelper.create("rj-camonly", base.eglBaseContext).also { helper = it }
        bubble = CameraBubble(this, base.eglBaseContext).also { it.show(prefs.layout) }
        camera.initialize(textures, this, object : CapturerObserver {
            override fun onCapturerStarted(success: Boolean) {}
            override fun onCapturerStopped() {}
            override fun onFrameCaptured(frame: VideoFrame) {
                bubble?.onFrame(frame)
            }
        })
        startCapture(camera)

        // ऐप में आकार / साइज़ / डिज़ाइन बदलते ही लागू
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == "cameraLocked") goForeground() // ऐप से लॉक बदला: notification भी बदले
            else if (key == "layout") bubble?.show(prefs.layout)
            else if (key?.startsWith("big") == true) {
                bubble?.show(prefs.layout)
                if (key == "big") restartCapture()
            }
        }
        prefsListener = listener
        getSharedPreferences("rj", MODE_PRIVATE).registerOnSharedPreferenceChangeListener(listener)

        // दूसरा ऐप कैमरा ले ले, तो खाली होने पर वापस लें
        val callback = object : CameraManager.AvailabilityCallback() {
            override fun onCameraAvailable(cameraId: String) {
                if (!lost || cameraId != front) return
                lost = false
                main.postDelayed({ restartCapture() }, 500)
            }
        }
        availability = callback
        getSystemService(CameraManager::class.java).registerAvailabilityCallback(callback, main)
    }

    /** बड़े कैमरे के लिए साफ़ तस्वीर */
    private fun startCapture(camera: CameraVideoCapturer) {
        if (prefs.big) camera.startCapture(1280, 720, 30) else camera.startCapture(640, 480, 30)
    }

    private fun restartCapture() {
        val camera = capturer ?: return
        runCatching {
            camera.stopCapture()
            startCapture(camera)
        }.onFailure { Log.w("RJGamer", "camera restart", it) }
    }

    override fun onDestroy() {
        running = false
        main.removeCallbacksAndMessages(null)
        availability?.let { getSystemService(CameraManager::class.java).unregisterAvailabilityCallback(it) }
        prefsListener?.let { getSharedPreferences("rj", MODE_PRIVATE).unregisterOnSharedPreferenceChangeListener(it) }
        val old = bubble
        bubble = null
        capturer?.let {
            runCatching { it.stopCapture() }
            it.dispose()
        }
        capturer = null
        old?.release()
        helper?.dispose()
        egl?.release()
        super.onDestroy()
    }

    companion object {
        const val STOP = "stop"
        const val TOGGLE_LOCK = "lock"
        @Volatile var running = false
    }
}
