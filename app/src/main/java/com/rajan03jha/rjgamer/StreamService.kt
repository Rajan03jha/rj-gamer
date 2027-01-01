package com.rajan03jha.rjgamer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.display.DisplayManager
import android.media.AudioManager
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.PowerManager
import android.util.DisplayMetrics
import android.util.Log
import android.view.Display
import livekit.org.webrtc.*
import livekit.org.webrtc.audio.AudioDeviceModule
import livekit.org.webrtc.audio.JavaAudioDeviceModule
import org.json.JSONObject
import java.nio.ByteBuffer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

class StreamService : Service() {

    companion object {
        const val PORT = 8787
        const val START = "start"
        const val STOP = "stop"
        const val TOGGLE_SCREEN = "screen"
        const val TOGGLE_MIC = "mic"
        const val LAYOUT = "layout"
        const val CAMERA_RETRY = "camera"
        @Volatile var running = false
        /** मेन्यू के switch के लिए */
        @Volatile var screenHidden = true
        @Volatile var micMutedByUser = false
        @Volatile var cameraStatus = ""
        @Volatile var cameraFrames = 0L
    }

    private lateinit var thread: HandlerThread
    private lateinit var handler: Handler
    private lateinit var prefs: Prefs
    private val mixer = AudioMixer()
    private lateinit var extras: Extras
    // काउंटर / वेटिंग बदले तो लाइव पर भी बदले
    private val extrasListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        handler.post { apply() }
    }

    // बड़ा कैमरा चालू / बंद / बदला
    private val bigListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (running && (key == "cameraLocked" || key?.startsWith("big") == true)) {
            showBubble()
            handler.post {
                if (key == "big") {
                    val (w, h) = cameraFormat()
                    cameraCapturer?.changeCaptureFormat(w, h, 30)
                    closePeer() // लैपटॉप दोबारा जुड़कर नई quality लेगा
                } else sendState()
            }
        }
    }

    private fun cameraFormat() = if (prefs.big) 1280 to 720 else 640 to 480

    private var egl: EglBase? = null
    private var adm: AudioDeviceModule? = null
    private var factory: PeerConnectionFactory? = null
    private var screenCapturer: ScreenCapturerAndroid? = null
    private var screenHelper: SurfaceTextureHelper? = null
    private var screenSource: VideoSource? = null
    private var screenTrack: VideoTrack? = null
    private var cameraCapturer: CameraVideoCapturer? = null
    private var cameraHelper: SurfaceTextureHelper? = null
    private var cameraSource: VideoSource? = null
    private var cameraTrack: VideoTrack? = null
    @Volatile private var bubble: CameraBubble? = null
    private val main = Handler(android.os.Looper.getMainLooper())
    private var audioSource: AudioSource? = null
    private var audioTrack: AudioTrack? = null

    private var peer: PeerConnection? = null
    private var channel: DataChannel? = null
    private var peerSince = 0L
    private var server: WebServer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var modeListener: AudioManager.OnModeChangedListener? = null

    // Privacy state
    private var manualHidden = true   // शुरू में स्क्रीन छुपी रहती है
    private var inCall = false
    private var micOff = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        thread = HandlerThread("rj-rtc").apply { start() }
        handler = Handler(thread.looper)
        extras = Extras(this)
        extras.store.registerOnSharedPreferenceChangeListener(extrasListener)
        getSharedPreferences("rj", MODE_PRIVATE).registerOnSharedPreferenceChangeListener(bigListener)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            START -> {
                @Suppress("DEPRECATION")
                val data = intent.getParcelableExtra<Intent>("data")
                if (running || data == null) return START_NOT_STICKY
                running = true
                goForeground()
                handler.post {
                    try {
                        startStreaming(data)
                    } catch (e: Exception) {
                        Log.e("RJGamer", "start failed", e)
                        stopSelf()
                    }
                }
            }
            STOP -> stopSelf()
            TOGGLE_SCREEN -> handler.post { manualHidden = !manualHidden; apply() }
            TOGGLE_MIC -> handler.post { micOff = !micOff; apply() }
            LAYOUT -> {
                showBubble()
                handler.post { sendState() }
            }
            CAMERA_RETRY -> if (running) {
                // ऐप सामने है, इसलिए कैमरे की अनुमति दोबारा ली जा सकती है
                runCatching { goForeground() }.onFailure { cameraStatus = "Error: ${it.message}" }
                handler.post { retryCamera() }
            }
        }
        if (!running) stopSelf()
        return START_NOT_STICKY
    }

    private fun has(permission: String) = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    private fun goForeground() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel("live", "RJ Gamer Live", NotificationManager.IMPORTANCE_LOW)
        )
        var types = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        if (has(android.Manifest.permission.RECORD_AUDIO)) types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        if (prefs.camera && has(android.Manifest.permission.CAMERA)) types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
        startForeground(1, notification(), types)
    }

    private fun action(label: String, name: String, code: Int): Notification.Action {
        val pi = PendingIntent.getService(
            this, code, Intent(this, StreamService::class.java).setAction(name),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return Notification.Action.Builder(null, label, pi).build()
    }

    private fun notification(): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val text = when {
            manualHidden -> "स्क्रीन छुपी है। गेम खोलकर 'दिखाओ' दबाएँ"
            inCall -> "LIVE चालू है, कॉल के दौरान माइक म्यूट"
            else -> "LIVE: गेम दिख रहा है"
        }
        return Notification.Builder(this, "live")
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("RJ Gamer")
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(action(if (manualHidden) "▶ दिखाओ" else "⏸ छुपाओ", TOGGLE_SCREEN, 1))
            .addAction(action(if (micOff) "माइक चालू" else "माइक बंद", TOGGLE_MIC, 2))
            .addAction(action("✖ बंद", STOP, 3))
            .build()
    }

    /** लंबी भुजा को quality पर लाता है, दोनों माप 16 के गुणज */
    private fun scaled(w: Int, h: Int, longSide: Int): Pair<Int, Int> {
        val f = minOf(1f, longSide.toFloat() / maxOf(w, h))
        fun round(v: Int) = maxOf(16, (v * f / 16f).roundToInt() * 16)
        return round(w) to round(h)
    }

    private fun startStreaming(data: Intent) {
        val quality = QUALITIES[prefs.quality.coerceIn(0, QUALITIES.lastIndex)]

        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(applicationContext).createInitializationOptions()
        )
        val eglBase = EglBase.create().also { egl = it }
        val audioModule = JavaAudioDeviceModule.builder(applicationContext)
            .setAudioSource(MediaRecorder.AudioSource.MIC)
            .setUseHardwareAcousticEchoCanceler(false)
            .setUseHardwareNoiseSuppressor(false)
            .setAudioBufferCallback(mixer)
            .createAudioDeviceModule()
        adm = audioModule
        val options = PeerConnectionFactory.Options().apply {
            disableNetworkMonitor = true // फ़ोन का अपना hotspot और USB tethering भी चले
        }
        val f = PeerConnectionFactory.builder()
            .setOptions(options)
            .setAudioDeviceModule(audioModule)
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(eglBase.eglBaseContext, true, true))
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(eglBase.eglBaseContext))
            .createPeerConnectionFactory()
        factory = f

        // 1) Screen
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY).getRealMetrics(metrics)
        val (w, h) = scaled(metrics.widthPixels, metrics.heightPixels, quality.longSide)

        val capturer = ScreenCapturerAndroid(data, object : MediaProjection.Callback() {
            override fun onStop() {
                stopSelf()
            }

            override fun onCapturedContentResize(width: Int, height: Int) {
                handler.post {
                    val (nw, nh) = scaled(width, height, quality.longSide)
                    screenCapturer?.changeCaptureFormat(nw, nh, quality.fps)
                }
            }
        })
        screenCapturer = capturer
        screenHelper = SurfaceTextureHelper.create("rj-screen", eglBase.eglBaseContext)
        val vs = f.createVideoSource(true).also { screenSource = it }
        capturer.initialize(screenHelper, applicationContext, vs.capturerObserver)
        capturer.startCapture(w, h, quality.fps)
        screenTrack = f.createVideoTrack("screen", vs)

        // 2) Mic + game audio. कोई filter नहीं, ताकि गेम की आवाज़ साफ़ रहे
        if (has(android.Manifest.permission.RECORD_AUDIO)) {
            val constraints = MediaConstraints()
            listOf("googEchoCancellation", "googNoiseSuppression", "googAutoGainControl", "googHighpassFilter")
                .forEach { constraints.mandatory.add(MediaConstraints.KeyValuePair(it, "false")) }
            audioSource = f.createAudioSource(constraints)
            audioTrack = f.createAudioTrack("audio", audioSource)
            if (prefs.gameAudio) mixer.projection = capturer.mediaProjection
        }

        // 3) Face cam
        when {
            !prefs.camera -> cameraStatus = "बंद है: 'फेस कैम' switch चालू करके लाइव दोबारा शुरू करें"
            !has(android.Manifest.permission.CAMERA) ->
                cameraStatus = "अनुमति नहीं है: Settings → Apps → RJ Gamer → Permissions → Camera"
            else -> runCatching { startCamera(f, eglBase) }
                .onFailure { cameraStatus = "Error: ${it.message}" }
        }

        watchCalls()
        keepAwake()

        server = WebServer(
            PORT,
            assets.open("viewer.html").readBytes(),
            assets.open("logo.svg").readBytes(),
            { prefs.key },
            { name ->
                val file = when (name) {
                    "frame" -> FRAME_FILE
                    "back" -> BIG_BACK_FILE
                    "logoimg" -> BIG_LOGO_FILE
                    else -> null
                }
                file?.let { java.io.File(filesDir, it) }?.takeIf { it.isFile }?.readBytes()
            },
            ::answerOffer,
        ).also { it.start() }
        apply()
    }

    private fun startCamera(f: PeerConnectionFactory, eglBase: EglBase) {
        val cameras = Camera2Enumerator(this)
        val name = cameras.deviceNames.firstOrNull { cameras.isFrontFacing(it) }
            ?: cameras.deviceNames.firstOrNull()
        if (name == null) {
            cameraStatus = "फ़ोन में कोई कैमरा नहीं मिला"
            return
        }
        cameraStatus = "खुल रहा है…"
        cameraFrames = 0
        val capturer = cameras.createCapturer(name, object : CameraVideoCapturer.CameraEventsHandler {
            override fun onCameraError(error: String) { cameraStatus = "Error: $error" }
            override fun onCameraDisconnected() { cameraStatus = "दूसरे ऐप या सिस्टम ने कैमरा ले लिया" }
            override fun onCameraFreezed(error: String) { cameraStatus = "अटक गया: $error" }
            override fun onCameraOpening(camera: String) {}
            override fun onFirstFrameAvailable() { cameraStatus = "चालू" }
            override fun onCameraClosed() {}
        })
        cameraHelper = SurfaceTextureHelper.create("rj-camera", eglBase.eglBaseContext)
        val source = f.createVideoSource(false).also { cameraSource = it }
        // फ़्रेम लाइव के साथ फ़ोन वाले छोटे कैमरे को भी
        val observer = object : CapturerObserver {
            override fun onCapturerStarted(success: Boolean) {
                source.capturerObserver.onCapturerStarted(success)
                if (!success) cameraStatus = "कैमरा शुरू नहीं हुआ"
            }
            override fun onCapturerStopped() = source.capturerObserver.onCapturerStopped()
            override fun onFrameCaptured(frame: VideoFrame) {
                cameraFrames++
                bubble?.onFrame(frame)
                source.capturerObserver.onFrameCaptured(frame)
            }
        }
        capturer.initialize(cameraHelper, applicationContext, observer)
        val (cw, ch) = cameraFormat() // गेम के समय छोटा, ताकि बोझ न पड़े
        capturer.startCapture(cw, ch, 30)
        cameraCapturer = capturer
        cameraTrack = f.createVideoTrack("cam", source)
        bubble = CameraBubble(this, eglBase.eglBaseContext)
        showBubble()
    }

    private fun showBubble() {
        main.post {
            if (running) runCatching { bubble?.show(prefs.layout) }
                .onFailure { Log.w("RJGamer", "bubble", it) }
        }
    }

    private fun retryCamera() {
        val capturer = cameraCapturer
        runCatching {
            if (capturer == null) {
                val f = factory ?: return
                val eglBase = egl ?: return
                if (!has(android.Manifest.permission.CAMERA)) {
                    cameraStatus = "अनुमति नहीं है"
                    return
                }
                startCamera(f, eglBase)
                closePeer() // लैपटॉप दोबारा जुड़ेगा और कैमरा भी लेगा
            } else {
                capturer.stopCapture()
                cameraStatus = "खुल रहा है…"
                val (cw, ch) = cameraFormat()
                capturer.startCapture(cw, ch, 30)
                showBubble()
            }
        }.onFailure { cameraStatus = "Error: ${it.message}" }
        apply()
    }

    /**
     * कॉल आने पर लाइव, गेम और कैमरा चलते रहते हैं; सिर्फ़ माइक म्यूट होता है।
     * कॉल की स्क्रीन single-app sharing की वजह से वैसे भी नहीं जाती।
     */
    private fun watchCalls() {
        val audio = getSystemService(AudioManager::class.java)
        fun update(mode: Int) {
            inCall = when (mode) {
                AudioManager.MODE_RINGTONE, AudioManager.MODE_IN_CALL, AudioManager.MODE_CALL_SCREENING -> true
                // WhatsApp जैसी कॉल उठाने पर; गेम की voice chat पर यह लागू नहीं होता
                AudioManager.MODE_IN_COMMUNICATION -> inCall
                else -> false
            }
            apply()
        }
        val listener = AudioManager.OnModeChangedListener { update(it) }
        audio.addOnModeChangedListener({ handler.post(it) }, listener)
        modeListener = listener
        update(audio.mode)
    }

    private fun keepAwake() {
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "rjgamer:live").apply { acquire(6 * 60 * 60 * 1000L) }
        wifiLock = applicationContext.getSystemService(WifiManager::class.java)
            .createWifiLock(WifiManager.WIFI_MODE_FULL_LOW_LATENCY, "rjgamer:live").apply { acquire() }
    }

    /** Privacy फ़ोन पर ही लागू होती है: छुपा हुआ वीडियो लैपटॉप तक जाता ही नहीं। */
    private fun apply() {
        if (!running) return
        val waiting = ExtrasService.running && extras.waiting
        screenTrack?.setEnabled(!manualHidden && !waiting)
        cameraTrack?.setEnabled(!manualHidden && !waiting)
        audioTrack?.setEnabled(!(waiting && extras.muteOnWait))
        screenHidden = manualHidden
        micMutedByUser = micOff
        mixer.micMuted = micOff || inCall
        getSystemService(NotificationManager::class.java).notify(1, notification())
        sendState()
    }

    private fun sendState() {
        val dc = channel ?: return
        if (dc.state() != DataChannel.State.OPEN) return
        val reason = if (manualHidden) "manual" else ""
        val json = JSONObject()
            .put("layout", prefs.layout.toJson())
            .put("reason", reason)
            .put("camera", cameraTrack != null)
        val screen = getSystemService(android.view.WindowManager::class.java).maximumWindowMetrics.bounds
        if (prefs.big) json.put("big", prefs.bigViewer())
        json.put("extras", extras.viewerState(ExtrasService.running, screen.width(), screen.height()))
        dc.send(DataChannel.Buffer(ByteBuffer.wrap(json.toString().toByteArray()), false))
    }

    private fun closePeer() {
        val dc = channel
        val pc = peer
        channel = null
        peer = null
        dc?.unregisterObserver()
        dc?.dispose()
        pc?.dispose()
    }

    /** Server thread से बुलाया जाता है; WebRTC का काम handler thread पर। */
    private fun answerOffer(offer: String): String? {
        val gathered = CountDownLatch(1)
        val ready = CountDownLatch(1)
        var pc: PeerConnection? = null
        var failed = false

        handler.post {
            val f = factory
            val current = peer
            // एक समय में एक ही स्क्रीन देख सकती है
            val busy = current != null && (
                current.connectionState() == PeerConnection.PeerConnectionState.CONNECTED ||
                    System.currentTimeMillis() - peerSince < 8000)
            if (f == null || busy) {
                failed = true
                ready.countDown()
                return@post
            }
            closePeer()
            val config = PeerConnection.RTCConfiguration(emptyList()).apply {
                sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
                // कोई STUN/TURN सर्वर नहीं: डेटा इंटरनेट पर नहीं जाता
            }
            val created = f.createPeerConnection(config, object : PeerConnection.Observer {
                override fun onIceGatheringChange(state: PeerConnection.IceGatheringState) {
                    if (state == PeerConnection.IceGatheringState.COMPLETE) gathered.countDown()
                }

                override fun onDataChannel(dc: DataChannel) {
                    handler.post { adopt(dc) }
                }

                override fun onSignalingChange(state: PeerConnection.SignalingState) {}
                override fun onIceConnectionChange(state: PeerConnection.IceConnectionState) {}
                override fun onIceConnectionReceivingChange(receiving: Boolean) {}
                override fun onIceCandidate(candidate: IceCandidate) {}
                override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>) {}
                override fun onAddStream(stream: MediaStream) {}
                override fun onRemoveStream(stream: MediaStream) {}
                override fun onRenegotiationNeeded() {}
            })
            if (created == null) {
                failed = true
                ready.countDown()
                return@post
            }
            pc = created
            peer = created
            peerSince = System.currentTimeMillis()

            created.setRemoteDescription(object : SimpleSdp() {
                override fun onSetSuccess() {
                    handler.post {
                        if (peer !== created) return@post
                        attachTracks(f, created)
                        created.createAnswer(object : SimpleSdp() {
                            override fun onCreateSuccess(sdp: SessionDescription) {
                                handler.post {
                                    if (peer !== created) return@post
                                    created.setLocalDescription(object : SimpleSdp() {
                                        override fun onSetSuccess() = ready.countDown()
                                    }, sdp)
                                }
                            }
                        }, MediaConstraints())
                    }
                }

                override fun onSetFailure(error: String) {
                    failed = true
                    ready.countDown()
                }
            }, SessionDescription(SessionDescription.Type.OFFER, offer))
        }

        if (!ready.await(4, TimeUnit.SECONDS) || failed) return null
        gathered.await(2, TimeUnit.SECONDS)

        var result: String? = null
        val done = CountDownLatch(1)
        handler.post {
            if (peer === pc) result = pc?.localDescription?.description
            done.countDown()
        }
        done.await(2, TimeUnit.SECONDS)
        return result
    }

    /** Offer का क्रम: video (screen), video (camera), audio */
    private fun attachTracks(f: PeerConnectionFactory, pc: PeerConnection) {
        val quality = QUALITIES[prefs.quality.coerceIn(0, QUALITIES.lastIndex)]
        // H.264 पहले: फ़ोन का hardware encoder, कम गर्मी, कम अटकना
        val codecs = f.getRtpSenderCapabilities(MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO)
            .codecs.sortedByDescending { it.name.equals("H264", ignoreCase = true) }
        var videoIndex = 0
        for (t in pc.transceivers) {
            val isVideo = t.mediaType == MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO
            val track: MediaStreamTrack? = if (isVideo) {
                if (videoIndex++ == 0) screenTrack else cameraTrack
            } else audioTrack
            if (track == null) continue
            t.sender.setTrack(track, false)
            t.direction = RtpTransceiver.RtpTransceiverDirection.SEND_ONLY
            if (!isVideo) continue
            t.setCodecPreferences(codecs)
            val params = t.sender.parameters
            val screen = track === screenTrack
            params.degradationPreference = RtpParameters.DegradationPreference.MAINTAIN_FRAMERATE
            params.encodings.forEach {
                it.maxBitrateBps = if (screen) quality.bitrate else if (prefs.big) 4_000_000 else 1_000_000
                it.maxFramerate = if (screen) quality.fps else 30
            }
            t.sender.parameters = params
        }
    }

    private fun adopt(dc: DataChannel) {
        channel = dc
        dc.registerObserver(object : DataChannel.Observer {
            override fun onBufferedAmountChange(previous: Long) {}
            override fun onStateChange() {
                handler.post {
                    if (channel !== dc) return@post
                    when (dc.state()) {
                        DataChannel.State.OPEN -> sendState()
                        DataChannel.State.CLOSED -> closePeer()
                        else -> {}
                    }
                }
            }

            /** लैपटॉप से फेस कैम खिसकाने पर */
            override fun onMessage(buffer: DataChannel.Buffer) {
                if (buffer.data.remaining() > 2000) return
                val bytes = ByteArray(buffer.data.remaining()).also { buffer.data.get(it) }
                handler.post {
                    runCatching {
                        val json = JSONObject(String(bytes))
                        val large = json.optJSONObject("big")
                        if (large != null) prefs.saveBigViewer(large)
                        else prefs.layout = FaceLayout.fromJson(json)
                    }
                    showBubble()
                }
            }
        })
        sendState()
    }

    override fun onDestroy() {
        running = false
        extras.store.unregisterOnSharedPreferenceChangeListener(extrasListener)
        getSharedPreferences("rj", MODE_PRIVATE).unregisterOnSharedPreferenceChangeListener(bigListener)
        server?.stop()
        modeListener?.let { getSystemService(AudioManager::class.java).removeOnModeChangedListener(it) }
        val oldBubble = bubble
        bubble = null
        oldBubble?.release() // main thread पर, EGL छोड़ने से पहले
        handler.post {
            runCatching {
                closePeer()
                mixer.release()
                cameraCapturer?.stopCapture()
                cameraCapturer?.dispose()
                screenCapturer?.stopCapture()
                screenCapturer?.dispose()
                screenTrack?.dispose()
                cameraTrack?.dispose()
                audioTrack?.dispose()
                screenSource?.dispose()
                cameraSource?.dispose()
                audioSource?.dispose()
                factory?.dispose()
                adm?.release()
                screenHelper?.dispose()
                cameraHelper?.dispose()
                egl?.release()
            }.onFailure { Log.w("RJGamer", "cleanup", it) }
            factory = null
            thread.quitSafely()
        }
        wakeLock?.takeIf { it.isHeld }?.release()
        wifiLock?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }
}

private open class SimpleSdp : SdpObserver {
    override fun onCreateSuccess(sdp: SessionDescription) {}
    override fun onSetSuccess() {}
    override fun onCreateFailure(error: String) {
        Log.e("RJGamer", "sdp create: $error")
    }
    override fun onSetFailure(error: String) {
        Log.e("RJGamer", "sdp set: $error")
    }
}
