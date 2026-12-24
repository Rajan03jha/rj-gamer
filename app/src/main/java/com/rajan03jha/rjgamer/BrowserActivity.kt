package com.rajan03jha.rjgamer

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebView
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView

/** Browser source का पेज खोलें: tap / login करें, फिर चारों तरफ़ से crop करें */
class BrowserActivity : Activity() {
    private lateinit var prefs: Extras
    private lateinit var web: WebView
    private lateinit var column: LinearLayout

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Extras(this)
        val size = pageSize(this)

        web = sourceWebView(this, prefs)
        // पेज के अंदर scroll करते समय बाहर वाला scroll न चले
        web.setOnTouchListener { v, e ->
            if (e.actionMasked == MotionEvent.ACTION_DOWN) v.parent.requestDisallowInterceptTouchEvent(true)
            false
        }
        val page = FrameLayout(this).apply { addView(web, FrameLayout.LayoutParams(-1, -1)) }
        val mask = CropMask(this, prefs)
        val stage = FrameLayout(this).apply {
            setBackgroundColor(0xFF444444.toInt())
            addView(page, FrameLayout.LayoutParams(size, size))
            addView(mask, FrameLayout.LayoutParams(size, size))
        }
        fun paintWhite() = removeWhite(page, prefs.bool("removeWhite", false), prefs.int("whiteStrength", 40))
        paintWhite()

        column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        column.addView(stage, LinearLayout.LayoutParams(size, size))
        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            addView(column)
        })

        text("पेज पर tap करके ज़रूरत का काम करें। फिर नीचे से काटें: रोशन हिस्सा ही दिखेगा।")
        text("⚠️ Google अकाउंट का login ऐप के अंदर वाले browser में Google खुद रोकता है। इसलिए YouTube Studio यहाँ नहीं खुलेगा।")
        fun crop(title: String, key: String, fallback: Int) {
            text(title)
            seek(0, 95, key, fallback) { mask.invalidate() }
        }
        crop("⬅ बाएँ से काटें", "cropL", 0)
        crop("➡ दाएँ से काटें", "cropR", 0)
        crop("⬆ ऊपर से काटें", "cropT", 0)
        crop("⬇ नीचे से काटें", "cropB", 50)
        text("तैरती खिड़की का साइज़")
        seek(20, 200, "webScale", 60) {}
        add(Switch(this).apply {
            text = "सफ़ेद रंग हटाएँ (पारदर्शी)"
            isChecked = prefs.bool("removeWhite", false)
            setOnCheckedChangeListener { _, checked ->
                prefs.set("removeWhite", checked)
                paintWhite()
            }
        })
        text("कितना हल्का रंग हटे")
        seek(5, 250, "whiteStrength", 40) { paintWhite() }
        button("🔄 पेज दोबारा खोलें") {
            prefs.set("webScrollX", 0)
            prefs.set("webScrollY", 0)
            web.loadUrl(prefs.str("url").trim())
        }
        button("✅ हो गया") { finish() }

        web.loadUrl(prefs.str("url").trim())
    }

    override fun onPause() {
        prefs.set("webScrollX", web.scrollX)
        prefs.set("webScrollY", web.scrollY)
        CookieManager.getInstance().flush()
        // तैरती खिड़की पेज दोबारा खोले
        prefs.set("webReload", prefs.int("webReload", 0) + 1)
        super.onPause()
    }

    override fun onDestroy() {
        column.removeAllViews()
        web.destroy()
        super.onDestroy()
    }

    private fun <T : View> add(view: T): T {
        column.addView(view, LinearLayout.LayoutParams(-1, -2).apply { setMargins(32, 16, 32, 0) })
        return view
    }

    private fun text(value: String) = add(TextView(this).apply { text = value })

    private fun button(value: String, click: () -> Unit) =
        add(Button(this).apply { text = value; isAllCaps = false; setOnClickListener { click() } })

    private fun seek(low: Int, high: Int, key: String, fallback: Int, changed: () -> Unit) =
        add(SeekBar(this).apply {
            min = low
            max = high
            progress = prefs.int(key, fallback)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    prefs.set(key, value)
                    changed()
                }
                override fun onStartTrackingTouch(bar: SeekBar) {}
                override fun onStopTrackingTouch(bar: SeekBar) {}
            })
        })
}

/** कटने वाला हिस्सा धुंधला दिखाता है; touch नीचे पेज को जाता है */
private class CropMask(context: Context, private val prefs: Extras) : View(context) {
    private val shade = Paint().apply { color = 0xB0000000.toInt() }
    private val border = Paint().apply { color = Color.YELLOW; style = Paint.Style.STROKE; strokeWidth = 4f }

    override fun onDraw(canvas: Canvas) {
        val c = prefs.crop()
        val w = width.toFloat()
        val h = height.toFloat()
        val l = w * c.left / 100
        val t = h * c.top / 100
        val r = w - w * c.right / 100
        val b = h - h * c.bottom / 100
        canvas.drawRect(0f, 0f, w, t, shade)
        canvas.drawRect(0f, b, w, h, shade)
        canvas.drawRect(0f, t, l, b, shade)
        canvas.drawRect(r, t, w, b, shade)
        canvas.drawRect(l, t, r, b, border)
    }
}
