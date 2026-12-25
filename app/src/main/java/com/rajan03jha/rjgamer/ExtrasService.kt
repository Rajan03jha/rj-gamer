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
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.Button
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
    private var loadedUrl = ""
    private var loadedReload = 0
    private var button: TextView? = null
    private var timer: FrameLayout? = null
    private var browser: BrowserBox? = null
    private val timerDone = Runnable {
        if (running && prefs.timerOn && prefs.timerLeft() == 0L) {
            prefs.set("timerOn", false)
            openBrowser()
        }
    }
    private var cover: View? = null
    private lateinit var menu: FloatMenu
    private var fetching = false
    private var chat: ScrollView? = null
    private var webChat: CroppedSource? = null
    private var chatLoaded = ""
    private val chatLines = ArrayDeque<ChatLine>()
    private var chatId = ""
    private var chatPage = ""
    private var chatNote = ""
    /** लिंक या key बदलने पर पुराने जवाब फेंकने के लिए */
    private var chatRound = 0

    private val pollChat = object : Runnable {
        override fun run() {
            main.removeCallbacks(this)
            if (!running || !prefs.bool("chatOn", false) || prefs.chatWeb) return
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

    /** बिना API key: YouTube का chat पेज, crop / रंग हटाने के साथ */
    private fun showWebChat() {
        val url = prefs.chatUrl()
        if (url == null) {
            status = "💬 comments के लिए लाइव का लिंक भरें"
            return removeWebChat()
        }
        val view = webChat ?: CroppedSource(this, prefs, CHAT).also {
            val p = params(1, 1)
            drag(it, p, "chat", 0.02f, 0.6f, null, "chatLocked")
            it.layoutParams = p
            chatLoaded = ""
            webChat = it
        }
        val load = "$url ${prefs.int("cc_webReload", 0)}"
        if (chatLoaded != load) {
            chatLoaded = load
            view.web.loadUrl(url)
        }
        val (width, height) = view.update()
        val p = view.layoutParams as WindowManager.LayoutParams
        p.width = width
        p.height = height
        val locked = prefs.bool("chatLocked", false)
        p.flags = if (locked) BASE_FLAGS or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE else BASE_FLAGS
        p.alpha = if (locked) 0.8f else 1f
        place(p, "chat", 0.02f, 0.6f)
        if (view.parent == null) windows.addView(view, p) else windows.updateViewLayout(view, p)
    }

    private fun removeWebChat() {
        webChat?.let {
            runCatching { windows.removeViewImmediate(it) }
            it.web.destroy()
        }
        webChat = null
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
        val on = running && prefs.bool("chatOn", false)
        if (!on || !prefs.chatWeb) removeWebChat()
        if (!on || prefs.chatWeb) {
            chat?.let { runCatching { windows.removeViewImmediate(it) } }
            chat = null
            if (on) showWebChat()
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
        if (key == "video" || key == "apiKey" || key == "chatOn" || key == "chatWeb") restartChat(1500)
        val moving = key?.startsWith("counterX") == true || key?.startsWith("button") == true ||
            key?.startsWith("timerX") == true || key?.startsWith("timerY") == true ||
            key?.startsWith("chatX") == true || key?.startsWith("chatY") == true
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
        menu = FloatMenu(this, prefs, ::shortcuts)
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
                if (prefs.bool("chatOn", false)) {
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
        // OBS वाले लाइव में फ़ोन ढकना ज़रूरी नहीं: वेटिंग स्क्रीन OBS पर दिखती है और फ़ोन खाली रहता है
        showCover(prefs.waiting && !StreamService.running)
        showButton()
        showTimer()
        browser?.visibility = if (cover != null) View.GONE else View.VISIBLE
        getSystemService(NotificationManager::class.java).notify(4, notification())
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun showCounter() {
        val source = prefs.source
        val url = prefs.str("url").trim()
        val browser = source == SOURCE_BROWSER
        if (!prefs.counterOn || (browser && !url.startsWith("https://"))) return removeCounter()
        if (counter != null && (counterSource == SOURCE_BROWSER) != browser) removeCounter()
        counterSource = source

        var view = counter
        if (view == null) {
            view = if (browser) CroppedSource(this, prefs).also { loadedUrl = "" } else CounterView(this)
            val p = params(1, 1)
            drag(view, p, "counter", 0.5f, 0.12f, null)
            view.layoutParams = p
            counter = view
        }
        val p = view.layoutParams as WindowManager.LayoutParams
        val short = minOf(screen().width(), screen().height())
        if (view is CroppedSource) {
            val reload = prefs.int("webReload", 0)
            if (loadedUrl != url || loadedReload != reload) {
                loadedUrl = url
                loadedReload = reload
                view.web.loadUrl(url)
            }
            val (width, height) = view.update()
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

    private fun showButton() {
        if (!prefs.bool("floatButton", true)) {
            menu.close()
            return removeButton()
        }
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
        view.text = if (prefs.waiting) "▶" else "☰"
        view.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(if (prefs.waiting) 0xEE1F9D55.toInt() else 0xCCFF7A18.toInt())
        }
        val p = view.layoutParams as WindowManager.LayoutParams
        // पूरी स्क्रीन शेयर में बटन भी लाइव पर जाता है, इसलिए वेटिंग के समय हल्का
        p.alpha = if (prefs.waiting) 0.35f else 1f
        place(p, "button", 0.98f, 0.45f)
        if (view.parent == null) windows.addView(view, p) else windows.updateViewLayout(view, p)
    }

    private fun editChat() {
        // एडिट बिना API वाले chat का होता है
        prefs.set("chatWeb", true)
        prefs.set("chatOn", true)
        startActivity(
            Intent(this, BrowserActivity::class.java).putExtra("chat", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    /** गोल बटन वाले menu में टाइमर और ब्राउज़र के बटन */
    private fun shortcuts(): List<Pair<String, () -> Unit>> = buildList {
        // समय निकल चुका हो तो नया समय चुनना होगा
        if (prefs.timerOn || prefs.timerLeft() > 0) {
            add("⏲ टाइमर ${if (prefs.timerOn) "बंद करें" else "चालू करें"}" to { prefs.set("timerOn", !prefs.timerOn) })
        }
        if (prefs.timerOn) {
            add("➕ 1 मिनट" to { addTime(60_000L) })
            add("➖ 1 मिनट" to { addTime(-60_000L) })
            add("🔤 लिखावट बदलें" to {
                // खाली "अपनी लिखावट" को छोड़ देते हैं
                val count = if (prefs.str("timerCustom").isBlank()) TIMER_HEADINGS.size else TIMER_STYLES.size
                prefs.set("timerStyle", (prefs.timerStyle + 1) % count)
            })
        }
        add("🕘 समय और स्टाइल बदलें" to { openSettings() })
        add("💬 comments एडिट करें (crop / रंग)" to { editChat() })
        add("🌐 ब्राउज़र ${if (browser == null) "खोलें" else "बंद करें"}" to {
            if (browser == null) openBrowser() else closeBrowser()
        })
    }



    private fun addTime(millis: Long) =
        prefs.set("timerEnd", (System.currentTimeMillis() + maxOf(1000L, prefs.timerLeft() + millis)).toString())

    private fun openSettings() = startActivity(
        Intent(this, ExtrasActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )

    private fun showTimer() {
        // टाइम खत्म होते ही ब्राउज़र (अगर चुना हो)
        if (!prefs.timerOn || !prefs.bool("autoBrowser", false)) main.removeCallbacks(timerDone)
        else if (prefs.timerLeft() > 0) {
            main.removeCallbacks(timerDone)
            main.postDelayed(timerDone, prefs.timerLeft())
        }
        if (!prefs.timerOn || browser != null) return removeTimer()
        var view = timer
        if (view == null) {
            val handle = TextView(this).apply {
                text = "◢"
                textSize = 22f
                gravity = Gravity.END or Gravity.BOTTOM
                setTextColor(Color.WHITE)
                setShadowLayer(6f, 0f, 0f, Color.BLACK)
            }
            val corner = (40 * resources.displayMetrics.density).toInt()
            view = FrameLayout(this).apply {
                addView(TimerView(context))
                addView(handle, FrameLayout.LayoutParams(corner, corner, Gravity.BOTTOM or Gravity.END))
            }
            val p = params(1, 1)
            view.layoutParams = p
            drag(view, p, "timer", 0.5f, 0.3f, null)
            resizable(handle, view, p)
            timer = view
        }
        // वेटिंग स्क्रीन पर टाइम पहले से बना है
        view.visibility = if (cover != null) View.GONE else View.VISIBLE
        val p = view.layoutParams as WindowManager.LayoutParams
        sizeBox(p)
        val locked = prefs.bool("locked", false)
        view.getChildAt(1).visibility = if (locked) View.GONE else View.VISIBLE
        p.flags = if (locked) BASE_FLAGS or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE else BASE_FLAGS
        p.alpha = if (locked) 0.8f else 1f
        place(p, "timer", 0.5f, 0.3f)
        if (view.parent == null) windows.addView(view, p) else windows.updateViewLayout(view, p)
    }

    private fun sizeBox(p: WindowManager.LayoutParams) {
        val key = orientationKey()
        p.width = (screen().width() * prefs.boxWidth(key)).toInt()
        p.height = (screen().height() * prefs.boxHeight(key)).toInt()
    }

    /** कोना खींचकर बॉक्स का साइज़ (crop जैसा) */
    @SuppressLint("ClickableViewAccessibility")
    private fun resizable(handle: View, window: View, p: WindowManager.LayoutParams) {
        var width = 0
        var height = 0
        var touchX = 0f
        var touchY = 0f
        handle.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    width = p.width; height = p.height; touchX = e.rawX; touchY = e.rawY
                }
                MotionEvent.ACTION_MOVE -> {
                    p.width = (width + (e.rawX - touchX).toInt()).coerceIn(screen().width() / 5, screen().width())
                    p.height = (height + (e.rawY - touchY).toInt()).coerceIn(screen().height() / 12, screen().height())
                    windows.updateViewLayout(window, p)
                }
                MotionEvent.ACTION_UP -> {
                    val key = orientationKey()
                    val maxX = (screen().width() - p.width).coerceAtLeast(0)
                    val maxY = (screen().height() - p.height).coerceAtLeast(0)
                    // ऊपर-बायाँ कोना अपनी जगह रहे
                    prefs.set("timerX$key", if (maxX == 0) 0f else (p.x.toFloat() / maxX).coerceIn(0f, 1f))
                    prefs.set("timerY$key", if (maxY == 0) 0f else (p.y.toFloat() / maxY).coerceIn(0f, 1f))
                    prefs.set("timerW$key", p.width.toFloat() / screen().width())
                    prefs.set("timerH$key", p.height.toFloat() / screen().height())
                    prefs.set("moved", prefs.int("moved", 0) + 1)
                }
            }
            true
        }
    }

    private fun removeTimer() {
        timer?.let { runCatching { windows.removeViewImmediate(it) } }
        timer = null
    }

    /** टाइमर वाली जगह पर ही ब्राउज़र; यह सिर्फ़ फ़ोन पर दिखता है */
    private fun openBrowser() {
        if (browser != null) return
        val view = BrowserBox(this) { closeBrowser() }
        val p = params(1, 1)
        // लिखने के लिए keyboard चाहिए, और बाहर का touch गेम को जाए
        p.flags = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        p.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN
        view.layoutParams = p
        sizeBox(p)
        // इससे छोटा ब्राउज़र इस्तेमाल नहीं हो पाता
        val dp = resources.displayMetrics.density
        p.width = maxOf(p.width, minOf((260 * dp).toInt(), screen().width()))
        p.height = maxOf(p.height, minOf((300 * dp).toInt(), screen().height()))
        place(p, "timer", 0.5f, 0.3f)
        drag(view.move, p, "timer", 0.5f, 0.3f, null, "browserLock", view)
        resizable(view.resize, view, p)
        windows.addView(view, p)
        browser = view
        refresh()
    }

    private fun closeBrowser() {
        removeBrowser()
        refresh()
    }

    private fun removeBrowser() {
        browser?.let {
            runCatching { windows.removeViewImmediate(it) }
            it.destroy()
        }
        browser = null
    }

    private fun showCover(show: Boolean) {
        if (!show) {
            cover?.let { runCatching { windows.removeViewImmediate(it) } }
            cover = null
            return
        }
        var view = cover
        val p = view?.layoutParams as? WindowManager.LayoutParams ?: params(1, 1)
        p.width = screen().width() * prefs.int("waitW", 100).coerceIn(20, 100) / 100
        p.height = screen().height() * prefs.int("waitH", 45).coerceIn(10, 100) / 100
        p.format = PixelFormat.OPAQUE
        if (view == null) {
            val frame = FrameLayout(this)
            frame.addView(WaitView(this))
            // कोना खींचकर साइज़; लॉक होने पर छुपा रहता है ताकि लाइव में न दिखे
            val handle = TextView(this).apply {
                text = "◢"
                textSize = 24f
                setTextColor(0x99FFFFFF.toInt())
                setPadding(24, 24, 8, 0)
            }
            frame.addView(handle, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.END))
            // menu बटन बंद हो तो वापसी का रास्ता डिब्बे में ही रहे
            if (!prefs.bool("floatButton", true)) {
                frame.addView(
                    Button(this).apply {
                        text = "▶ LIVE"
                        setOnClickListener { prefs.set("waiting", false) }
                    },
                    FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END),
                )
            }
            resizeCover(handle, frame, p)
            drag(frame, p, "wait", 0.5f, 0.15f, null)
            frame.layoutParams = p
            view = frame
        }
        (view as FrameLayout).getChildAt(1).visibility = if (prefs.bool("locked", false)) View.GONE else View.VISIBLE
        place(p, "wait", 0.5f, 0.15f)
        if (view.parent == null) {
            windows.addView(view, p)
            cover = view
            removeButton() // गोल बटन डिब्बे के ऊपर दोबारा लगे
        } else {
            windows.updateViewLayout(view, p)
            view.getChildAt(0).invalidate()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun resizeCover(handle: View, window: View, p: WindowManager.LayoutParams) {
        var width = 0
        var height = 0
        var touchX = 0f
        var touchY = 0f
        handle.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    width = p.width; height = p.height; touchX = e.rawX; touchY = e.rawY
                }
                MotionEvent.ACTION_MOVE -> {
                    p.width = (width + (e.rawX - touchX).toInt()).coerceIn(screen().width() / 5, screen().width())
                    p.height = (height + (e.rawY - touchY).toInt()).coerceIn(screen().height() / 10, screen().height())
                    windows.updateViewLayout(window, p)
                }
                MotionEvent.ACTION_UP -> {
                    val key = orientationKey()
                    val maxX = (screen().width() - p.width).coerceAtLeast(0)
                    val maxY = (screen().height() - p.height).coerceAtLeast(0)
                    // ऊपर-बायाँ कोना अपनी जगह रहे
                    prefs.set("waitX$key", if (maxX == 0) 0f else (p.x.toFloat() / maxX).coerceIn(0f, 1f))
                    prefs.set("waitY$key", if (maxY == 0) 0f else (p.y.toFloat() / maxY).coerceIn(0f, 1f))
                    prefs.set("waitW", p.width * 100 / screen().width())
                    prefs.set("waitH", p.height * 100 / screen().height())
                }
            }
            true
        }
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
        lockKey: String = "locked", window: View? = null,
    ) {
        val slop = ViewConfiguration.get(this).scaledTouchSlop
        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false
        view.setOnTouchListener { v, e ->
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
                        windows.updateViewLayout(window ?: v, p)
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
            (it as? CroppedSource)?.web?.destroy()
        }
        counter = null
    }

    private fun removeButton() {
        button?.let { runCatching { windows.removeViewImmediate(it) } }
        button = null
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        menu.close()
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
        removeButton()
        removeTimer()
        removeBrowser()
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
