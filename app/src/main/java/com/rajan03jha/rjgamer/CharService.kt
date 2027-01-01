package com.rajan03jha.rjgamer

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Outline
import android.graphics.PixelFormat
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread

/** तैरता कैरेक्टर; नए subscriber पर थैंक यू वाला कैरेक्टर, नाम और आवाज़ */
class CharService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private lateinit var store: SharedPreferences
    private lateinit var extras: Extras
    private lateinit var windows: WindowManager

    private var root: LinearLayout? = null
    private var holder: FrameLayout? = null
    /** कोने का ⤡: खींचकर बड़ा-छोटा */
    private var handle: TextView? = null
    private var label: TextView? = null
    private var params: WindowManager.LayoutParams? = null
    private var animator: ObjectAnimator? = null
    private var signature = ""
    private var aspect = 1f
    private var currentWidth = 0
    private var fetching = false
    private var checked = ""
    private val queue = ArrayDeque<String>()
    /** अभी alert में दिख रहा नाम */
    private var alert: String? = null
    private var speech: TextToSpeech? = null
    private var speechReady = false
    /** आवाज़ तैयार होने से पहले आया नाम */
    private var unsaid: String? = null

    private val endAlert = Runnable {
        alert = null
        nextAlert()
    }

    private val poll = object : Runnable {
        override fun run() {
            main.removeCallbacks(this)
            if (!running) return
            main.postDelayed(this, 30_000)
            if (fetching || !YouTubeLogin.loggedIn(this@CharService)) return
            fetching = true
            thread {
                val result = YouTubeLogin.recent(applicationContext)
                main.post {
                    fetching = false
                    if (!running || !YouTubeLogin.loggedIn(this@CharService)) return@post
                    result.onSuccess { found(it) }.onFailure { status = "⚠️ ${it.message}" }
                    checked = SimpleDateFormat("HH:mm", Locale.US).format(Date())
                    getSystemService(NotificationManager::class.java).notify(6, notification())
                }
            }
        }
    }

    private fun found(list: List<Subscriber>) {
        status = if (list.isEmpty()) "✅ जुड़ा है, अभी कोई public subscriber नहीं मिला" else "✅ नए subscriber पर नज़र है"
        val seen = store.getString("seen2", null)?.split(",")?.filter { it.isNotEmpty() }
        val known = seen.orEmpty().toSet()
        val fresh = list.filter { it.id !in known }
        val edit = store.edit()
        edit.putString("seen2", (fresh.map { it.id } + seen.orEmpty()).take(500).joinToString(","))
        list.firstOrNull()?.let { edit.putString("lastName", it.name) }
        edit.apply()
        // पहली बार में पुराने नामों का alert नहीं
        if (seen != null) {
            fresh.asReversed().forEach { queue.add(it.name); announce(it.name) }
            if (alert == null) nextAlert()
        }
    }

    /** फ़ोन की notification में भी नया नाम */
    private fun announce(name: String) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel("newsub", "RJ Gamer नया subscriber", NotificationManager.IMPORTANCE_DEFAULT)
                .apply { setSound(null, null) }
        )
        val note = Notification.Builder(this, "newsub")
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("🎉 नया subscriber")
            .setContentText(name)
            .setAutoCancel(true)
            .build()
        // Android 13+ पर notification permission न हो तो service crash न हो।
        if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED ||
            !manager.areNotificationsEnabled()) {
            status = "⚠️ नए subscriber के notification के लिए Notifications permission चालू करें"
            return
        }
        runCatching { manager.notify(100 + (name.hashCode() and 0xFFF), note) }
            .onFailure { status = "⚠️ Notification नहीं दिखा: ${it.message}" }
    }

    private fun nextAlert() {
        main.removeCallbacks(endAlert)
        // वेटिंग के समय नाम रुके रहें, बाद में दिखें
        if (extras.waiting && ExtrasService.running) {
            main.postDelayed(endAlert, 3000)
            refresh()
            return
        }
        alert = queue.removeFirstOrNull()
        alert?.let {
            main.postDelayed(endAlert, store.getInt("seconds", 8) * 1000L)
            say(it)
        }
        refresh()
    }

    private fun say(name: String) {
        if (!store.getBoolean("speak", true)) return
        if (!speechReady) {
            unsaid = name
            return
        }
        val line = store.getString("speakText", "Thank you {name}, subscribe करने के लिए धन्यवाद").orEmpty()
        // कई नए subscribers जल्दी आएँ तो हर Thank You क्रम से पूरा बोले।
        val result = speech?.speak(
            line.replace("{name}", name), TextToSpeech.QUEUE_ADD, null, "thanks-${System.nanoTime()}"
        )
        if (result == TextToSpeech.ERROR) status = "⚠️ आवाज़ नहीं चली: फ़ोन की Text-to-speech सेटिंग जाँचें"
    }

    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "refresh") {
            queue.clear()
            status = ""
            main.post(poll)
        }
        if (key != "seen" && key != "seen2" && key?.startsWith("pos") != true) refresh()
    }

    private val waitListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "waiting") {
            refresh()
            // Waiting screen हटते ही रुके हुए subscriber alerts फिर शुरू करें।
            if (!extras.waiting && alert == null && queue.isNotEmpty()) nextAlert()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        store = charStore(this)
        extras = Extras(this)
        windows = getSystemService(WindowManager::class.java)
        speech = TextToSpeech(this) { result ->
            main.post {
                if (result != TextToSpeech.SUCCESS) {
                    status = "⚠️ फ़ोन की बोलने वाली आवाज़ (Text-to-speech) चालू नहीं है"
                    return@post
                }
                // हिंदी आवाज़ फ़ोन में न हो तो English / फ़ोन की अपनी भाषा, वरना चुप रह जाता है
                val engine = speech ?: return@post
                val found = listOf(Locale("hi", "IN"), Locale("en", "IN"), Locale.getDefault())
                    .any { engine.setLanguage(it) >= TextToSpeech.LANG_AVAILABLE }
                if (!found) status = "⚠️ फ़ोन में बोलने की आवाज़ डाउनलोड नहीं है (Settings → Text-to-speech)"
                speechReady = true
                unsaid?.let { say(it) }
                unsaid = null
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null || intent.action == STOP || !Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("character", "RJ Gamer कैरेक्टर", NotificationManager.IMPORTANCE_LOW)
        )
        startForeground(6, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        val first = !running
        if (first) {
            running = true
            status = ""
            store.registerOnSharedPreferenceChangeListener(listener)
            extras.store.registerOnSharedPreferenceChangeListener(waitListener)
        }
        if (intent.action == LOCK) store.edit().putBoolean("locked", !store.getBoolean("locked", false)).apply()
        if (intent.action == TEST) {
            queue.add("Test Subscriber")
            if (alert == null) nextAlert()
        }
        refresh()
        if (first) poll.run()
        return START_NOT_STICKY
    }

    private fun action(text: String, name: String, code: Int): Notification.Action {
        val intent = PendingIntent.getService(
            this, code, Intent(this, CharService::class.java).setAction(name), PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Action.Builder(null, text, intent).build()
    }

    private fun notification(): Notification {
        val open = PendingIntent.getActivity(
            this, 60, Intent(this, CharActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, "character")
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("RJ Gamer कैरेक्टर चालू है")
            .setContentText(
                when {
                    !YouTubeLogin.loggedIn(this) -> "⚠️ YouTube login नहीं है: नए नाम नहीं आएँगे"
                    status.isEmpty() -> "बदलने के लिए दबाएँ"
                    else -> "$status ($checked)"
                }
            )
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(action("🔔 Test", TEST, 61))
            .addAction(action(if (store.getBoolean("locked", false)) "🔓 खोलें" else "🔒 लॉक", LOCK, 62))
            .addAction(action("✖ बंद", STOP, 63))
            .build()
    }

    private fun screen() = windows.maximumWindowMetrics.bounds

    private fun orientationKey() = if (screen().width() > screen().height()) "Land" else "Port"

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun create() {
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, dp(8), 0, dp(8))
            clipToPadding = false
            clipChildren = false
        }
        val media = FrameLayout(this)
        val name = TextView(this).apply {
            gravity = Gravity.CENTER
            maxLines = 2
            setPadding(dp(8), dp(3), dp(8), dp(3))
        }
        val grip = TextView(this).apply {
            text = "⤡"
            textSize = 18f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xAA000000.toInt())
            }
        }
        val stack = FrameLayout(this).apply {
            clipChildren = false
            addView(media, FrameLayout.LayoutParams(-2, -2))
            addView(grip, FrameLayout.LayoutParams(dp(34), dp(34), Gravity.BOTTOM or Gravity.END))
        }
        column.clipChildren = false
        column.addView(stack, LinearLayout.LayoutParams(-2, -2))
        column.addView(name, LinearLayout.LayoutParams(-2, -2))
        val p = WindowManager.LayoutParams(
            -2, -2, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, BASE_FLAGS, PixelFormat.TRANSLUCENT,
        ).apply {
            flags = BASE_FLAGS or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
            gravity = Gravity.TOP or Gravity.START
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        drag(column, p)
        resize(grip, p)
        handle = grip
        root = column
        holder = media
        label = name
        params = p
        signature = ""
    }

    private fun remove() {
        animator?.cancel()
        animator = null
        holder?.removeAllViews()
        root?.let { runCatching { windows.removeViewImmediate(it) } }
        root = null
        holder = null
        handle = null
        label = null
        params = null
    }

    private fun refresh() {
        if (!running) return
        getSystemService(NotificationManager::class.java).notify(6, notification())
        val always = store.getInt("mode", 0) == 0
        val hidden = extras.waiting && ExtrasService.running
        if (hidden || (!always && alert == null)) return remove()
        if (root == null) create()
        val column = root ?: return
        val media = holder ?: return
        val name = label ?: return
        val p = params ?: return

        val short = minOf(screen().width(), screen().height())
        val width = short * store.getInt("size", 28) / 100
        buildMedia(media, width, if (alert != null) THANKS else "")
        applySize(width)

        val current = alert
        val last = if (store.getBoolean("showLast", false)) store.getString("lastName", "").orEmpty() else ""
        val line = if (current != null) {
            store.getString("alertText", "🙏 Thank you").orEmpty() + "\n" + current
        } else {
            listOf(store.getString("emptyText", "🔔 SUBSCRIBE").orEmpty(), last)
                .filter { it.isNotEmpty() }.joinToString("\n")
        }
        name.text = line
        name.visibility = if (line.isEmpty()) View.GONE else View.VISIBLE
        name.textSize = store.getInt("textSize", 15).toFloat()
        name.setTextColor(COLORS[store.getInt("textColor", 0).coerceIn(0, COLORS.lastIndex)])
        name.maxWidth = maxOf(width, short * 60 / 100)
        name.setShadowLayer(4f, 1f, 1f, Color.BLACK)
        name.background = if (store.getBoolean("textBox", true)) GradientDrawable().apply {
            cornerRadius = dp(12).toFloat()
            // इंतज़ार के समय लाल subscribe बटन जैसा
            setColor(if (current == null) 0xEECC0000.toInt() else 0xCC000000.toInt())
        } else null

        bob(media)
        val locked = store.getBoolean("locked", false)
        handle?.visibility = if (locked) View.GONE else View.VISIBLE
        var flags = BASE_FLAGS or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        if (locked) flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        p.flags = flags
        p.alpha = if (locked) 0.8f else 1f // Android 12+ में touch पार जाने की सीमा
        column.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        place(p, column.measuredWidth, column.measuredHeight)
        if (column.parent == null) windows.addView(column, p) else windows.updateViewLayout(column, p)
    }

    /** कैरेक्टर बदलने पर ही दोबारा बनता है, ताकि वीडियो बीच में न रुके */
    private fun buildMedia(media: FrameLayout, width: Int, slot: String) {
        val file = charFile(this, slot)
        var type = store.getInt("type$slot", CHAR_EMOJI)
        if (type != CHAR_EMOJI && !file.exists()) type = CHAR_EMOJI
        val shape = store.getInt("shape", 0)
        val green = store.getBoolean("green$slot", false)
        val sound = slot == THANKS && store.getBoolean("videoSound", false)
        val fallback = if (slot == THANKS) "🙏" else "🤖"
        val emoji = store.getString("emoji$slot", fallback).orEmpty().ifBlank { fallback }
        val wanted = "$slot/$type/$shape/$green/$sound/$emoji/${store.getLong("media$slot", 0)}"
        if (wanted == signature) return
        signature = wanted
        media.removeAllViews()
        aspect = 1f
        when (type) {
            CHAR_VIDEO -> {
                lateinit var video: KeyVideoView
                video = KeyVideoView(this, file, green, shape, sound, { w, h ->
                    if (video.parent === media) {
                        aspect = w.toFloat() / h
                        main.post {
                            applySize(currentWidth)
                            relayout()
                        }
                    }
                }, { status = "⚠️ यह वीडियो नहीं चला, दूसरा चुनें" })
                media.addView(video, FrameLayout.LayoutParams(width, width))
            }
            CHAR_IMAGE -> {
                val picture = runCatching {
                    ImageDecoder.decodeDrawable(ImageDecoder.createSource(file)) { decoder, info, _ ->
                        val f = minOf(1f, 720f / maxOf(info.size.width, info.size.height))
                        decoder.setTargetSize(
                            maxOf(1, (info.size.width * f).toInt()), maxOf(1, (info.size.height * f).toInt())
                        )
                    }
                }.getOrNull()
                if (picture == null) {
                    status = "⚠️ यह तस्वीर नहीं खुली, दूसरी चुनें"
                    return
                }
                aspect = picture.intrinsicWidth.toFloat() / maxOf(1, picture.intrinsicHeight)
                val view = ImageView(this).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    setImageDrawable(picture)
                    if (shape != 0) {
                        clipToOutline = true
                        outlineProvider = object : ViewOutlineProvider() {
                            override fun getOutline(view: View, outline: Outline) {
                                val radius = if (shape == 1) view.width / 2f else view.width * 0.18f
                                outline.setRoundRect(0, 0, view.width, view.height, radius)
                            }
                        }
                    }
                }
                media.addView(view, FrameLayout.LayoutParams(width, width))
                (picture as? AnimatedImageDrawable)?.apply {
                    repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                    start()
                }
            }
            else -> media.addView(TextView(this).apply {
                text = emoji
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
            }, FrameLayout.LayoutParams(width, width))
        }
    }

    /** कैरेक्टर को दोबारा बनाए बिना नया साइज़, ताकि वीडियो न रुके */
    private fun applySize(width: Int) {
        currentWidth = width
        val child = holder?.getChildAt(0) ?: return
        val height = if (store.getInt("shape", 0) == 1) width else (width / aspect).toInt()
        if (child is TextView) child.setTextSize(TypedValue.COMPLEX_UNIT_PX, width * 0.7f)
        val old = child.layoutParams
        if (old.width != width || old.height != height) child.layoutParams = FrameLayout.LayoutParams(width, height)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun resize(grip: View, p: WindowManager.LayoutParams) {
        var touchX = 0f
        var touchY = 0f
        var startWidth = 0
        var percent = 0
        grip.setOnTouchListener { _, e ->
            val short = minOf(screen().width(), screen().height())
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    touchX = e.rawX; touchY = e.rawY; startWidth = currentWidth
                    percent = store.getInt("size", 28)
                }
                MotionEvent.ACTION_MOVE -> {
                    val grow = ((e.rawX - touchX) + (e.rawY - touchY)) / 2
                    percent = ((startWidth + grow) * 100 / short).toInt().coerceIn(12, 70)
                    applySize(short * percent / 100)
                    val column = root ?: return@setOnTouchListener true
                    windows.updateViewLayout(column, p) // ऊपर-बायाँ कोना वहीं रहे
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    savePlace(p)
                    store.edit().putInt("size", percent).apply()
                }
            }
            true
        }
    }

    private fun savePlace(p: WindowManager.LayoutParams) {
        val key = orientationKey()
        store.edit().putFloat("posX$key", p.x.toFloat() / screen().width())
            .putFloat("posY$key", p.y.toFloat() / screen().height()).apply()
    }

    private fun relayout() {
        val column = root ?: return
        val p = params ?: return
        if (column.parent == null) return
        column.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        place(p, column.measuredWidth, column.measuredHeight)
        windows.updateViewLayout(column, p)
    }

    private fun bob(media: View) {
        if (!store.getBoolean("bob", true)) {
            animator?.cancel()
            animator = null
            media.translationY = 0f
        } else if (animator == null) {
            animator = ObjectAnimator.ofFloat(media, View.TRANSLATION_Y, -dp(6).toFloat(), dp(6).toFloat()).apply {
                duration = 1200
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.REVERSE
                start()
            }
        }
    }

    /** ऊपर-बायाँ कोना स्क्रीन के अनुपात में, सीधे और आड़े का अलग */
    private fun place(p: WindowManager.LayoutParams, width: Int, height: Int) {
        val key = orientationKey()
        p.x = (screen().width() * store.getFloat("posX$key", 0.03f)).toInt()
            .coerceIn(0, (screen().width() - width).coerceAtLeast(0))
        p.y = (screen().height() * store.getFloat("posY$key", 0.25f)).toInt()
            .coerceIn(0, (screen().height() - height).coerceAtLeast(0))
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun drag(view: View, p: WindowManager.LayoutParams) {
        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        view.setOnTouchListener { v, e ->
            val maxX = (screen().width() - v.width).coerceAtLeast(1)
            val maxY = (screen().height() - v.height).coerceAtLeast(1)
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = p.x; startY = p.y; touchX = e.rawX; touchY = e.rawY
                }
                MotionEvent.ACTION_MOVE -> {
                    p.x = (startX + e.rawX - touchX).toInt().coerceIn(0, maxX)
                    p.y = (startY + e.rawY - touchY).toInt().coerceIn(0, maxY)
                    windows.updateViewLayout(v, p)
                }
                MotionEvent.ACTION_UP -> savePlace(p)
            }
            true
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        main.postDelayed({ refresh() }, 300)
    }

    override fun onDestroy() {
        if (running) {
            running = false
            store.unregisterOnSharedPreferenceChangeListener(listener)
            extras.store.unregisterOnSharedPreferenceChangeListener(waitListener)
        }
        main.removeCallbacksAndMessages(null)
        remove()
        speech?.shutdown()
        speech = null
        super.onDestroy()
    }

    companion object {
        @Volatile var running = false
        @Volatile var status = ""
        const val START = "start"
        const val STOP = "stop"
        const val TEST = "test"
        const val LOCK = "lock"
        val COLORS = intArrayOf(
            Color.WHITE, 0xFFFFD60A.toInt(), 0xFFFF2D55.toInt(), 0xFF34E07A.toInt(), 0xFF3FD0FF.toInt(),
        )
        private const val BASE_FLAGS = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
    }
}
