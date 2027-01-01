package com.rajan03jha.rjgamer

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView

/** गेम के ऊपर खुलने वाला मेन्यू: हर फ़ीचर का अलग सेक्शन */
class GameMenu(private val service: Context) {
    private val context = ContextThemeWrapper(service, android.R.style.Theme_Material)
    private val windows = service.getSystemService(WindowManager::class.java)
    private val prefs = Extras(service)
    private val main = Handler(Looper.getMainLooper())
    private var view: ScrollView? = null
    private lateinit var column: LinearLayout
    private val redraw = Runnable { build() }

    fun toggle() = if (view == null) open() else close()

    fun close() {
        main.removeCallbacks(redraw)
        view?.let { runCatching { windows.removeViewImmediate(it) } }
        view = null
    }

    private fun dp(value: Int) = (value * service.resources.displayMetrics.density).toInt()

    private fun open() {
        column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(14))
        }
        val scroll = object : ScrollView(context) {
            override fun onTouchEvent(e: MotionEvent): Boolean {
                // मेन्यू के बाहर छूने पर बंद
                if (e.actionMasked == MotionEvent.ACTION_OUTSIDE) {
                    close()
                    return true
                }
                return super.onTouchEvent(e)
            }
        }
        scroll.background = GradientDrawable().apply {
            cornerRadius = dp(16).toFloat()
            setColor(0xF2141828.toInt())
        }
        scroll.addView(column)
        view = scroll
        build()
        val screen = windows.maximumWindowMetrics.bounds
        val width = minOf(dp(340), screen.width() * 9 / 10)
        val params = WindowManager.LayoutParams(
            width, screen.height() * 8 / 10, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.CENTER }
        windows.addView(scroll, params)
    }

    private fun build() {
        if (view == null) return
        column.removeAllViews()
        button("✖ मेन्यू बंद करें") { close() }

        section("🌐 सर्च ब्राउज़र")
        row("ब्राउज़र दिखाएँ (Google सर्च)", BrowserService.running) { service(BrowserService::class.java, it) }

        section("🔢 Subscriber काउंटर")
        row("काउंटर दिखाएँ", prefs.counterOn) { prefs.set("counterOn", it) }
        row("🔒 जगह लॉक", prefs.bool("locked", false)) { prefs.set("locked", it) }
        if (prefs.source == SOURCE_BROWSER) {
            button("✏️ browser source एडिट करें") { edit(WEB_COUNTER) }
        }

        section("💬 Comments")
        row("YouTube comments", prefs.bool("chatOn", false)) { prefs.set("chatOn", it) }
        row("Browser source comments", prefs.bool("chatWebOn", false)) { prefs.set("chatWebOn", it) }
        row("🔒 comments लॉक", prefs.bool("chatLocked", false)) { prefs.set("chatLocked", it) }
        button("✏️ browser source एडिट करें") { edit(WEB_CHAT) }

        section("⏸ वेटिंग / ब्रेक")
        WAIT_TEMPLATES.forEachIndexed { i, template ->
            val active = prefs.waiting && prefs.template == i
            button(if (active) "✅ ${template.name} (चालू)" else template.name) {
                prefs.set("template", i)
                prefs.set("waiting", true)
                close()
            }
        }
        if (prefs.waiting) button("▶ वेटिंग हटाएँ") {
            prefs.set("waiting", false)
            close()
        }

        if (StreamService.running) {
            section("📡 OBS लाइव")
            row("गेम स्क्रीन दिखाएँ", !StreamService.screenHidden) { live(StreamService.TOGGLE_SCREEN) }
            row("माइक चालू", !StreamService.micMutedByUser) { live(StreamService.TOGGLE_MIC) }
            val camera = Prefs(service)
            row("लाइव में फेस कैम", camera.layout.visible) {
                camera.layout = camera.layout.copy(visible = it)
                live(StreamService.LAYOUT)
            }
        }

        section("🤳 कैमरा")
        if (!StreamService.running) {
            row("तैरता कैमरा", CamOnlyService.running) { start(CamToggleActivity::class.java) }
        }
        row("📺 बड़ा कैमरा", Prefs(service).big) {
            Prefs(service).big = it
            if (it && !StreamService.running && !CamOnlyService.running) start(CamToggleActivity::class.java)
        }
        button("⚙️ बड़े कैमरे की सेटिंग") { start(BigCamActivity::class.java) }
        row("🔒 कैमरा लॉक", Prefs(service).cameraLocked) { Prefs(service).cameraLocked = it }

        section("🏷️ बैनर")
        row("बैनर दिखाएँ", BannerService.running) { service(BannerService::class.java, it) }
        row("🔒 बैनर लॉक", BannerPrefs(service).locked) {
            if (BannerService.running) send(BannerService::class.java, BannerService.TOGGLE_LOCK)
            else BannerPrefs(service).locked = it
        }
        button("⚙️ बैनर सेटिंग") { start(BannerActivity::class.java) }

        section("🔳 QR / पेमेंट बॉक्स")
        row("बॉक्स दिखाएँ", BoxService.running) { service(BoxService::class.java, it) }
        row("🔒 बॉक्स लॉक", boxStore(service).getBoolean("locked", false)) {
            if (BoxService.running) send(BoxService::class.java, BoxService.LOCK)
            else boxStore(service).edit().putBoolean("locked", it).apply()
        }
        button("⚙️ बॉक्स सेटिंग") { start(BoxActivity::class.java) }

        section("🧸 कैरेक्टर + subscriber नाम")
        row("कैरेक्टर दिखाएँ", CharService.running) { service(CharService::class.java, it) }
        if (CharService.running) button("🔔 Test") { send(CharService::class.java, CharService.TEST) }
        button("⚙️ कैरेक्टर सेटिंग") { start(CharActivity::class.java) }

        section("⚙️ बाकी सेटिंग")
        button("काउंटर, comments, वेटिंग") { start(ExtrasActivity::class.java) }
        button("RJ Gamer खोलें") { start(MainActivity::class.java) }
    }

    private fun section(name: String) = add(TextView(context).apply {
        text = name
        textSize = 16f
        setTextColor(0xFFFFC14D.toInt())
        setPadding(0, dp(12), 0, dp(2))
    })

    private fun row(name: String, on: Boolean, changed: (Boolean) -> Unit) = add(Switch(context).apply {
        text = name
        textSize = 15f
        setTextColor(Color.WHITE)
        minHeight = dp(40)
        isChecked = on
        setOnCheckedChangeListener { _, checked ->
            changed(checked)
            later()
        }
    })

    private fun button(name: String, click: () -> Unit) = add(Button(context).apply {
        text = name
        isAllCaps = false
        setOnClickListener { click() }
    })

    private fun add(child: View) = column.addView(child, LinearLayout.LayoutParams(-1, -2))

    /** service चालू / बंद होने में थोड़ा समय लगता है */
    private fun later() {
        main.removeCallbacks(redraw)
        main.postDelayed(redraw, 700)
    }

    private fun service(target: Class<*>, on: Boolean) {
        val intent = Intent(service, target).setAction("start")
        runCatching { if (on) service.startForegroundService(intent) else service.stopService(intent) }
    }

    private fun send(target: Class<*>, action: String) {
        runCatching { service.startService(Intent(service, target).setAction(action)) }
        later()
    }

    private fun live(action: String) = send(StreamService::class.java, action)

    private fun start(target: Class<*>) {
        close()
        service.startActivity(Intent(service, target).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun edit(source: String) {
        close()
        service.startActivity(
            Intent(service, WebEditActivity::class.java)
                .putExtra(WebEditActivity.SOURCE, source).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
