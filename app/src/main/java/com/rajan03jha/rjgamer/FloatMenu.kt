package com.rajan03jha.rjgamer

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** तैरते गोल बटन का menu: क्या दिखाना है, यहीं से चुनें */
class FloatMenu(private val context: Context, private val prefs: Extras) {
    private val windows = context.getSystemService(WindowManager::class.java)
    private var view: ScrollView? = null

    val open get() = view != null

    fun toggle() = if (open) close() else show()

    fun close() {
        view?.let { runCatching { windows.removeViewImmediate(it) } }
        view = null
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun show() {
        close()
        val screen = windows.maximumWindowMetrics.bounds
        val density = context.resources.displayMetrics.density
        val pad = (12 * density).toInt()
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        fill(column)
        val menu = ScrollView(context).apply {
            background = GradientDrawable().apply {
                cornerRadius = 16 * density
                setColor(0xF2101426.toInt())
            }
            addView(column)
            // menu के बाहर कहीं भी छूने पर बंद
            setOnTouchListener { _, e ->
                if (e.actionMasked == MotionEvent.ACTION_OUTSIDE) close()
                false
            }
        }
        val p = WindowManager.LayoutParams(
            minOf(screen.width(), screen.height()) * 80 / 100,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT,
        )
        p.gravity = Gravity.CENTER
        windows.addView(menu, p)
        view = menu
    }

    private fun fill(column: LinearLayout) {
        fun add(child: View) = column.addView(child, LinearLayout.LayoutParams(-1, -2))
        fun title(value: String) = add(TextView(context).apply {
            text = value
            textSize = 15f
            setTextColor(0xFFFF9D4D.toInt())
        })
        fun button(value: String, click: () -> Unit) = add(Button(context).apply {
            text = value
            isAllCaps = false
            setOnClickListener { click() }
        })
        /** ✅ = अभी दिख रहा है; tap करने पर बदलता है */
        fun item(name: String, shown: Boolean, change: (Boolean) -> Unit) =
            button("${if (shown) "✅" else "⬜"} $name") {
                change(!shown)
                // service चालू / बंद होने में ज़रा समय लगता है
                view?.postDelayed({ if (open) { column.removeAllViews(); fill(column) } }, 400)
            }

        title("⏸ वेटिंग स्क्रीन (जो दिखानी है उसे दबाएँ)")
        if (prefs.waiting) button("▶ LIVE पर वापस") {
            close()
            prefs.set("waiting", false)
        }
        WAIT_TEMPLATES.forEachIndexed { i, template ->
            val active = prefs.waiting && prefs.template == i
            button((if (active) "✅ " else "") + template.name) {
                close()
                prefs.set("template", i)
                prefs.set("waiting", true)
            }
        }

        title("👁 स्क्रीन पर दिखाएँ / छुपाएँ")
        val face = Prefs(context).layout
        val cameraOn = StreamService.running || CamOnlyService.running
        item("🎥 फेस कैम", cameraOn && face.visible) { show ->
            if (!cameraOn) toast("पहले ऐप से लाइव या 'सिर्फ़ कैमरा' चालू करें")
            else {
                Prefs(context).layout = face.copy(visible = show)
                if (StreamService.running) {
                    context.startService(Intent(context, StreamService::class.java).setAction(StreamService.LAYOUT))
                }
            }
        }
        item("🔝 ऊपर वाला बैनर", bannerShown(0)) { banner(0, it) }
        item("🔻 नीचे वाला बैनर", bannerShown(1)) { banner(1, it) }
        item("🔳 QR / पेमेंट बॉक्स", BoxService.running) { show ->
            val intent = Intent(context, BoxService::class.java)
            if (show) context.startForegroundService(intent.setAction(BoxService.START))
            else context.stopService(intent)
        }
        item("🔢 Subscriber काउंटर", prefs.counterOn) { prefs.set("counterOn", it) }
        item("💬 Comments", prefs.bool("chatOn", false)) { prefs.set("chatOn", it) }
        item("🔍 Google सर्च", SearchService.visible) {
            // पहली बार चालू होती है, बाद में सिर्फ़ छुपती / दिखती है, पेज वही रहता है
            context.startForegroundService(
                Intent(context, SearchService::class.java).setAction(SearchService.TOGGLE)
            )
        }

        button("✖ menu बंद करें") { close() }
    }

    private fun bannerShown(slot: Int) = BannerService.running && BannerPrefs(context).on(slot)

    private fun banner(slot: Int, show: Boolean) {
        val banners = BannerPrefs(context)
        // service बंद थी तो दूसरा बैनर दिख नहीं रहा था; वह अपने आप न आए
        if (show && !BannerService.running) banners.set("on${1 - slot}", false)
        banners.set("on$slot", show)
        val intent = Intent(context, BannerService::class.java)
        if (show) context.startForegroundService(intent.setAction(BannerService.START))
        else if (!banners.on(1 - slot)) context.stopService(intent)
    }

    private fun toast(value: String) = Toast.makeText(context, value, Toast.LENGTH_LONG).show()
}
