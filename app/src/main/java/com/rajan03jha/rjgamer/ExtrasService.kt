package com.rajan03jha.rjgamer

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.widget.ScrollView
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import kotlin.concurrent.thread
import kotlin.math.abs

/** तैरता subscriber counter, वेट बटन और वेटिंग स्क्रीन */
class ExtrasService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private lateinit var prefs: Extras
    private lateinit var windows: WindowManager
    private var counter: View? = null
    private var counterSource = -1
    private var webChat: WebSourceView? = null
    private var button: TextView? = null
    private var cover: View? = null
    private var fetching = false
    private val menu by lazy { GameMenu(this) }
    private var chat: ScrollView? = null
    private val chatLines = ArrayDeque<ChatLine>()
    private var chatId = ""
    private var chatPage = ""
    private var chatNote = ""
    /** लिंक या key बदलने पर पुराने जवाब फेंकने के लिए */
    private var chatRound = 0

    private val pollChat = object : Runnable {
        override fun run() {
            main.removeCallbacks(this)
            if (!running || !prefs.bool("chatOn", false)) return
            val round = chatRound
            val key = prefs.str("apiKey")
            val video = LiveChat.videoId(prefs.str("video"))
            if (video == null || key.isBlank()) {
                note("💬 लाइव का लिंक और API key भरें")
                return
            }
            val id = chatId
            val page = chatPage
            thread {
                if (id.isEmpty()) {
                    val found = LiveChat.chatId(video, key)
                    main.post {
                        if (!running || round != chatRound) return@post
                        found.onSuccess {
                            chatId = it
                            note("💬 comments का इंतज़ार…")
                            main.post(this)
                        }.onFailure {
                            note("⚠️ ${it.message}")
                            main.postDelayed(this, 60_000)
                        }
                    }
                    return@thread
                }
                val result = LiveChat.messages(id, page, key)
                main.post {
                    if (!running || round != chatRound) return@post
                    result.onSuccess {
                        chatPage = it.next
                        chatLines.addAll(it.lines)
                        while (chatLines.size > 30) chatLines.removeFirst()
                        chatNote = if (it.ended) "लाइव खत्म हो गया" else ""
                        showChat()
                        if (!it.ended) {
                            main.postDelayed(this, maxOf(it.waitMillis, prefs.int("chatEvery", 10) * 1000L))
                        }
                    }.onFailure {
                        note("⚠️ ${it.message}")
                        main.postDelayed(this, 60_000)
                    }
                }
            }
        }
    }

    private fun note(value: String) {
        chatNote = value
        showChat()
    }

    /** लिंक, key या switch बदलने पर शुरू से */
    private fun restartChat(delay: Long) {
        chatRound++
        chatId = ""
        chatPage = ""
        chatNote = ""
        chatLines.clear()
        main.removeCallbacks(pollChat)
        main.postDelayed(pollChat, delay)
    }

    /** comments सिर्फ़ इस फ़ोन पर; OBS वाली स्क्रीन पर नहीं भेजे जाते */
    private fun showChat() {
        if (!running || !prefs.bool("chatOn", false)) {
            chat?.let { runCatching { windows.removeViewImmediate(it) } }
            chat = null
            return
        }
        var view = chat
        if (view == null) {
            val pad = (8 * resources.displayMetrics.density).toInt()
            view = ScrollView(this).apply {
                setPadding(pad, pad, pad, pad)
                isVerticalScrollBarEnabled = false
                addView(TextView(context).apply { setTextColor(Color.WHITE) })
            }
            val p = params(1, 1)
            view.layoutParams = p
            drag(view, p, "chat", 0.02f, 0.6f, null, "chatLocked")
            chat = view
        }
        val mode = prefs.int("chatMode", 0) // 0 सिर्फ़ comments, 1 काला डिब्बा, 2 हरा (green screen)
        val locked = prefs.bool("chatLocked", false)
        view.background = GradientDrawable().apply {
            cornerRadius = 24f
            setColor(
                when (mode) {
                    1 -> Color.argb(prefs.int("chatDark", 60) * 255 / 100, 0, 0, 0)
                    2 -> Color.GREEN
                    else -> Color.TRANSPARENT
                }
            )
        }
        val text = SpannableStringBuilder()
        for (line in chatLines) {
            if (text.isNotEmpty()) text.append('\n')
            val from = text.length
            text.append(line.name)
            text.setSpan(ForegroundColorSpan(0xFFFFC14D.toInt()), from, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            text.append("  ").append(line.text)
        }
        if (chatNote.isNotEmpty()) {
            if (text.isNotEmpty()) text.append('\n')
            text.append(chatNote)
        }
        val label = view.getChildAt(0) as TextView
        label.textSize = prefs.int("chatSize", 14).toFloat()
        // बिना डिब्बे के भी पढ़ा जा सके
        label.setShadowLayer(if (mode == 1) 0f else 6f, 2f, 2f, Color.BLACK)
        // जगह तय करते समय ही मदद वाली लाइन; लॉक के बाद खाली
        label.text = text.ifEmpty { if (locked) "" else "💬 comments यहाँ दिखेंगे" }
        val p = view.layoutParams as WindowManager.LayoutParams
        val short = minOf(screen().width(), screen().height())
        p.width = short * prefs.int("chatWidth", 65) / 100
        p.height = short * prefs.int("chatHeight", 40) / 100
        p.flags = if (locked) BASE_FLAGS or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE else BASE_FLAGS
        p.alpha = if (locked) 0.8f else 1f
        place(p, "chat", 0.02f, 0.6f)
        if (view.parent == null) windows.addView(view, p) else windows.updateViewLayout(view, p)
        val shown = view
        shown.post { shown.scrollTo(0, label.height) } // सबसे नया comment नीचे दिखे
    }

    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "apiKey" || key == "channel") {
            prefs.set("count", "")
            main.removeCallbacks(poll)
            main.postDelayed(poll, 1500) // लिखना पूरा होने दें
        }
        if (key == "source") {
            main.removeCallbacks(poll)
            main.post(poll)
        }
        if (key == "video" || key == "apiKey" || key == "chatOn") restartChat(1500)
        val moving = key?.startsWith("counterX") == true || key?.startsWith("button") == true ||
            key?.startsWith("chatX") == true || key?.startsWith("chatY") == true ||
            key?.startsWith("webchatX") == true || key?.startsWith("webchatY") == true ||
            key?.startsWith("waitBox") == true
        if (!moving) refresh()
    }

    private val poll = object : Runnable {
        override fun run() {
            main.removeCallbacks(this)
            if (!running) return
            // हर 30 सेकंड; दिन का free quota इससे बहुत ज़्यादा है
            main.postDelayed(this, 30_000)
            if (!prefs.counterOn || prefs.source != SOURCE_YOUTUBE || fetching) return
            val channel = prefs.str("channel")
            val key = prefs.str("apiKey")
            fetching = true
            thread {
                val result = YouTube.fetch(channel, key)
                main.post {
                    fetching = false
                    if (!running || channel != prefs.str("channel") || key != prefs.str("apiKey")) return@post
                    result.onSuccess {
                        status = "✅ लाइव काउंट चल रहा है"
                        prefs.set("count", it)
                    }.onFailure { status = "⚠️ ${it.message}" }
                }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        prefs = Extras(this)
        windows = getSystemService(WindowManager::class.java)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null || intent.action == STOP || !Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        goForeground()
        val first = !running
        if (first) {
            running = true
            prefs.set("waiting", false)
            prefs.store.registerOnSharedPreferenceChangeListener(listener)
        }
        if (intent.action == WAIT) prefs.set("waiting", !prefs.waiting)
        if (intent.action == CHAT_LOCK) prefs.set("chatLocked", !prefs.bool("chatLocked", false))
        refresh()
        if (first) {
            poll.run()
            restartChat(0)
        }
        return START_NOT_STICKY
    }

    private fun goForeground() {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("extras", "RJ Gamer Counter / Wait", NotificationManager.IMPORTANCE_LOW)
        )
        startForeground(4, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
    }

    private fun action(label: String, name: String, code: Int): Notification.Action {
        val intent = PendingIntent.getService(
            this, code, Intent(this, ExtrasService::class.java).setAction(name), PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Action.Builder(null, label, intent).build()
    }

    private fun notification(): Notification {
        val open = PendingIntent.getActivity(
            this, 30, Intent(this, ExtrasActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, "extras")
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("RJ Gamer काउंटर / वेटिंग")
            .setContentText(if (prefs.waiting) "⏸ दर्शकों को वेटिंग स्क्रीन दिख रही है" else "काउंटर चालू है")
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(action(if (prefs.waiting) "▶ LIVE पर वापस" else "⏸ वेटिंग", WAIT, 31))
            .apply {
                if (prefs.bool("chatOn", false) || prefs.bool("chatWebOn", false)) {
                    val label = if (prefs.bool("chatLocked", false)) "🔓 comments" else "🔒 comments"
                    addAction(action(label, CHAT_LOCK, 33))
                }
            }
            .addAction(action("✖ बंद करें", STOP, 32))
            .build()
    }

    private fun screen() = windows.maximumWindowMetrics.bounds

    private fun orientationKey() = if (screen().width() > screen().height()) "Land" else "Port"

    private fun params(width: Int, height: Int) = WindowManager.LayoutParams(
        width, height, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, BASE_FLAGS, PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
    }

    private fun refresh() {
        if (!running) return
        showCounter()
        showChat()
        showWebChat()
        // OBS वाले लाइव में फ़ोन ढकना ज़रूरी नहीं: वेटिंग स्क्रीन OBS पर दिखती है और फ़ोन खाली रहता है
        showCover(prefs.waiting && !StreamService.running)
        showButton()
        getSystemService(NotificationManager::class.java).notify(4, notification())
    }

    private fun showCounter() {
        val source = prefs.source
        val browser = source == SOURCE_BROWSER
        val look = WebLook(prefs, WEB_COUNTER)
        if (!prefs.counterOn || (browser && (!look.url.startsWith("https://") || WebPage.editing == WEB_COUNTER))) {
            return removeCounter()
        }
        if (counter != null && (counterSource == SOURCE_BROWSER) != browser) removeCounter()
        counterSource = source

        var view = counter
        if (view == null) {
            view = if (browser) WebSourceView(this, WEB_COUNTER) else CounterView(this)
            val p = params(1, 1)
            drag(view, p, "counter", 0.5f, 0.12f, null)
            view.layoutParams = p
            counter = view
        }
        val p = view.layoutParams as WindowManager.LayoutParams
        if (view is WebSourceView) {
            val (width, height) = view.show(look, shortSide(), look.zoom / 100f)
            p.width = width
            p.height = height
        } else if (view is CounterView) {
            view.update()
            view.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
            p.width = view.measuredWidth
            p.height = view.measuredHeight
        }
        val locked = prefs.bool("locked", false)
        p.flags = if (locked) BASE_FLAGS or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE else BASE_FLAGS
        p.alpha = if (locked) 0.8f else 1f // Android 12+ में touch पार जाने की सीमा
        place(p, "counter", 0.5f, 0.12f)
        if (view.parent == null) windows.addView(view, p) else windows.updateViewLayout(view, p)
    }

    /** browser source लिंक वाले comments */
    private fun showWebChat() {
        val look = WebLook(prefs, WEB_CHAT)
        if (!running || !prefs.bool("chatWebOn", false) || !look.url.startsWith("https://") ||
            WebPage.editing == WEB_CHAT
        ) return removeWebChat()
        var view = webChat
        if (view == null) {
            view = WebSourceView(this, WEB_CHAT)
            val p = params(1, 1)
            view.layoutParams = p
            drag(view, p, "webchat", 0.98f, 0.6f, null, "chatLocked")
            webChat = view
        }
        val p = view.layoutParams as WindowManager.LayoutParams
        val (width, height) = view.show(look, shortSide(), look.zoom / 100f)
        p.width = width
        p.height = height
        val locked = prefs.bool("chatLocked", false)
        p.flags = if (locked) BASE_FLAGS or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE else BASE_FLAGS
        p.alpha = if (locked) 0.8f else 1f
        place(p, "webchat", 0.98f, 0.6f)
        if (view.parent == null) windows.addView(view, p) else windows.updateViewLayout(view, p)
    }

    private fun removeWebChat() {
        webChat?.let {
            runCatching { windows.removeViewImmediate(it) }
            it.release()
        }
        webChat = null
    }

    private fun shortSide() = minOf(screen().width(), screen().height())

    private fun showButton() {
        if (!prefs.bool("floatButton", true)) return removeButton()
        var view = button
        if (view == null) {
            view = TextView(this).apply {
                gravity = Gravity.CENTER
                textSize = 20f
                setTextColor(Color.WHITE)
            }
            val size = (52 * resources.displayMetrics.density).toInt()
            val p = params(size, size)
            view.layoutParams = p
            drag(view, p, "button", 0.98f, 0.45f, { menu.toggle() })
            button = view
        }
        view.text = "☰"
        view.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(if (prefs.waiting) 0xEE1F9D55.toInt() else 0xCCFF7A18.toInt())
        }
        val p = view.layoutParams as WindowManager.LayoutParams
        place(p, "button", 0.98f, 0.45f)
        if (view.parent == null) windows.addView(view, p) else windows.updateViewLayout(view, p)
    }

    /** वेटिंग का छोटा डिब्बा: उंगली से खिसकाएँ, ⤡ या दो उंगली से छोटा-बड़ा */
    private fun showCover(show: Boolean) {
        if (!show) {
            cover?.let { runCatching { windows.removeViewImmediate(it) } }
            cover = null
            return
        }
        val view = cover ?: createWaitBox()
        val p = view.layoutParams as WindowManager.LayoutParams
        val key = orientationKey()
        val land = key == "Land"
        p.width = (screen().width() * prefs.float("waitBoxW$key", if (land) 0.4f else 0.65f)).toInt()
        p.height = (screen().height() * prefs.float("waitBoxH$key", if (land) 0.4f else 0.22f)).toInt()
        place(p, "waitBox", 0.5f, 0.4f)
        if (view.parent == null) {
            windows.addView(view, p)
            cover = view
        } else {
            windows.updateViewLayout(view, p)
            (view as FrameLayout).getChildAt(0).invalidate()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createWaitBox(): View {
        val density = resources.displayMetrics.density
        val box = FrameLayout(this)
        val p = params(1, 1)
        box.layoutParams = p
        val art = WaitView(this)
        box.addView(art)
        fun corner(label: String, gravity: Int) = TextView(this).apply {
            text = label
            textSize = 16f
            this.gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setBackgroundColor(0x99000000.toInt())
            val size = (34 * density).toInt()
            box.addView(this, FrameLayout.LayoutParams(size, size, gravity))
        }
        corner("✖", Gravity.TOP or Gravity.END).setOnClickListener { prefs.set("waiting", false) }
        val grip = corner("⤡", Gravity.BOTTOM or Gravity.END)

        var startX = 0
        var startY = 0
        var startW = 0
        var startH = 0
        var touchX = 0f
        var touchY = 0f
        var pinched = false
        fun resize(width: Int, height: Int) {
            val least = (90 * density).toInt()
            p.width = width.coerceIn(least, screen().width())
            p.height = height.coerceIn(least * 2 / 3, screen().height())
            p.x = p.x.coerceIn(0, (screen().width() - p.width).coerceAtLeast(0))
            p.y = p.y.coerceIn(0, (screen().height() - p.height).coerceAtLeast(0))
            windows.updateViewLayout(box, p)
        }
        fun save() {
            val key = orientationKey()
            val maxX = (screen().width() - p.width).coerceAtLeast(1)
            val maxY = (screen().height() - p.height).coerceAtLeast(1)
            prefs.set("waitBoxW$key", p.width.toFloat() / screen().width())
            prefs.set("waitBoxH$key", p.height.toFloat() / screen().height())
            prefs.set("waitBoxX$key", p.x.toFloat() / maxX)
            prefs.set("waitBoxY$key", p.y.toFloat() / maxY)
        }
        fun start(e: MotionEvent) {
            startX = p.x; startY = p.y; startW = p.width; startH = p.height
            touchX = e.rawX; touchY = e.rawY
        }
        val pinch = ScaleGestureDetector(this, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                resize((p.width * detector.scaleFactor).toInt(), (p.height * detector.scaleFactor).toInt())
                return true
            }
        })
        art.setOnTouchListener { _, e ->
            pinch.onTouchEvent(e)
            if (e.pointerCount > 1) pinched = true
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    pinched = false
                    start(e)
                }
                MotionEvent.ACTION_MOVE -> if (!pinched) {
                    p.x = (startX + (e.rawX - touchX).toInt()).coerceIn(0, (screen().width() - p.width).coerceAtLeast(0))
                    p.y = (startY + (e.rawY - touchY).toInt()).coerceIn(0, (screen().height() - p.height).coerceAtLeast(0))
                    windows.updateViewLayout(box, p)
                }
                MotionEvent.ACTION_UP -> save()
            }
            true
        }
        grip.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> start(e)
                MotionEvent.ACTION_MOVE ->
                    resize(startW + (e.rawX - touchX).toInt(), startH + (e.rawY - touchY).toInt())
                MotionEvent.ACTION_UP -> save()
            }
            true
        }
        return box
    }

    /** जगह 0..1 में, सीधे और आड़े की अलग */
    private fun place(p: WindowManager.LayoutParams, name: String, x: Float, y: Float) {
        val key = orientationKey()
        p.x = ((screen().width() - p.width).coerceAtLeast(0) * prefs.float("${name}X$key", x)).toInt()
        p.y = ((screen().height() - p.height).coerceAtLeast(0) * prefs.float("${name}Y$key", y)).toInt()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun drag(
        view: View, p: WindowManager.LayoutParams, name: String, x: Float, y: Float, click: (() -> Unit)?,
        lockKey: String = "locked",
    ) {
        val slop = ViewConfiguration.get(this).scaledTouchSlop
        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false
        var pinched = false
        val zoomKey = when (name) {
            "counter" -> "${WEB_COUNTER}Zoom"
            "webchat" -> "${WEB_CHAT}Zoom"
            else -> null
        }
        var zoom = 100f
        val pinch = ScaleGestureDetector(this, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                zoom = prefs.int(zoomKey!!, 100).toFloat()
                return true
            }

            override fun onScale(detector: ScaleGestureDetector): Boolean {
                zoom = (zoom * detector.scaleFactor).coerceIn(30f, 300f)
                prefs.set(zoomKey!!, zoom.toInt())
                return true
            }
        })
        view.setOnTouchListener { v, e ->
            if (v is WebSourceView && zoomKey != null && !prefs.bool(lockKey, false)) {
                pinch.onTouchEvent(e)
                if (e.actionMasked == MotionEvent.ACTION_DOWN) pinched = false
                if (e.pointerCount > 1) pinched = true
                // ज़ूम के बाद उंगली उठाने तक डिब्बा न खिसके
                if (pinched) return@setOnTouchListener true
            }
            val maxX = (screen().width() - p.width).coerceAtLeast(0)
            val maxY = (screen().height() - p.height).coerceAtLeast(0)
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = p.x; startY = p.y; touchX = e.rawX; touchY = e.rawY; moved = false
                }
                MotionEvent.ACTION_MOVE -> {
                    if (abs(e.rawX - touchX) > slop || abs(e.rawY - touchY) > slop) moved = true
                    if (moved && !prefs.bool(lockKey, false)) {
                        p.x = (startX + (e.rawX - touchX).toInt()).coerceIn(0, maxX)
                        p.y = (startY + (e.rawY - touchY).toInt()).coerceIn(0, maxY)
                        windows.updateViewLayout(v, p)
                    }
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) click?.invoke()
                    else if (!prefs.bool(lockKey, false)) {
                        val key = orientationKey()
                        prefs.set("${name}X$key", if (maxX == 0) x else p.x.toFloat() / maxX)
                        prefs.set("${name}Y$key", if (maxY == 0) y else p.y.toFloat() / maxY)
                        // OBS वाली स्क्रीन पर भी नई जगह जाए
                        prefs.set("moved", prefs.int("moved", 0) + 1)
                    }
                }
            }
            true
        }
    }

    private fun removeCounter() {
        counter?.let {
            runCatching { windows.removeViewImmediate(it) }
            (it as? WebSourceView)?.release()
        }
        counter = null
    }

    private fun removeButton() {
        button?.let { runCatching { windows.removeViewImmediate(it) } }
        button = null
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        main.post {
            refresh()
            if (running) prefs.set("moved", prefs.int("moved", 0) + 1)
        }
    }

    override fun onDestroy() {
        val was = running
        running = false
        status = ""
        main.removeCallbacksAndMessages(null)
        if (was) prefs.store.unregisterOnSharedPreferenceChangeListener(listener)
        removeCounter()
        removeWebChat()
        removeButton()
        menu.close()
        showChat()
        showCover(false)
        // StreamService इसे सुनकर लाइव को सामान्य कर देता है
        prefs.set("waiting", false)
        prefs.set("moved", prefs.int("moved", 0) + 1)
        super.onDestroy()
    }

    companion object {
        const val START = "start"
        const val STOP = "stop"
        const val WAIT = "wait"
        const val CHAT_LOCK = "chatlock"
        private const val BASE_FLAGS = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS

        @Volatile var running = false
            private set
        @Volatile var status = ""
            private set
    }
}
