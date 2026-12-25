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
import android.widget.TextView
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Spinner
import android.widget.Toast

/** Browser source का पेज खोलें: tap / login करें, फिर चारों तरफ़ से crop करें */
class BrowserActivity : Activity() {
    private lateinit var prefs: Extras
    private lateinit var web: WebView
    private lateinit var column: LinearLayout
    private var pre = ""

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Extras(this)
        if (intent.getBooleanExtra("chat", false)) pre = CHAT
        if (prefs.sourceUrl(pre).isEmpty()) {
            Toast.makeText(this, "पहले लिंक डालें", Toast.LENGTH_LONG).show()
        }
        val size = pageSize(this)

        web = sourceWebView(this, prefs, pre)
        // पेज के अंदर scroll करते समय बाहर वाला scroll न चले
        web.setOnTouchListener { v, e ->
            if (e.actionMasked == MotionEvent.ACTION_DOWN) v.parent.requestDisallowInterceptTouchEvent(true)
            false
        }
        val page = FrameLayout(this).apply { addView(web, FrameLayout.LayoutParams(-1, -1)) }
        val mask = CropMask(this, prefs, pre)
        val stage = FrameLayout(this).apply {
            setBackgroundColor(0xFF444444.toInt())
            addView(page, FrameLayout.LayoutParams(size, size))
            addView(mask, FrameLayout.LayoutParams(size, size))
        }
        column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        column.addView(stage, LinearLayout.LayoutParams(size, size))
        val scroll = ScrollView(this).apply {
            fitsSystemWindows = true
            addView(column)
        }
        setContentView(scroll)

        text("पेज पर tap करके ज़रूरत का काम करें। फिर नीचे से काटें: रोशन हिस्सा ही दिखेगा।")
        text("⚠️ Google अकाउंट का login ऐप के अंदर वाले browser में Google खुद रोकता है। इसलिए YouTube Studio यहाँ नहीं खुलेगा।")
        fun crop(title: String, key: String, fallback: Int) {
            text(title)
            seek(0, 95, key, fallback) { mask.invalidate() }
        }
        crop("⬅ बाएँ से काटें", "${pre}cropL", 0)
        crop("➡ दाएँ से काटें", "${pre}cropR", 0)
        crop("⬆ ऊपर से काटें", "${pre}cropT", 0)
        crop("⬇ नीचे से काटें", "${pre}cropB", if (pre == CHAT) 0 else 50)
        text("तैरती खिड़की का साइज़")
        seek(20, 200, "${pre}webScale", 60) {}
        text("🎨 कौन सा रंग हटाना है (एक साथ 4 तक)")
        val chosen = text("")
        fun showKeys() {
            applyKey(page, prefs, pre)
            val keys = prefs.keyColors(pre)
            chosen.text = if (keys.isEmpty()) "अभी कोई रंग नहीं हट रहा"
            else "हट रहे रंग: " + keys.joinToString("  ") { String.format("#%06X", it and 0xFFFFFF) }
        }
        fun addKey(color: Int) {
            val rgb = color and 0xFFFFFF
            prefs.setKeyColors(prefs.keyColors(pre).filter { it != rgb } + rgb, pre)
            showKeys()
        }

        /** रंग पढ़ते समय कटाई की परछाईं और असर हटाकर असली पेज देखें */
        fun readPage(area: Rect, width: Int, height: Int, use: (Bitmap) -> Unit) {
            mask.visibility = View.INVISIBLE
            page.setRenderEffect(null)
            scroll.scrollTo(0, 0)
            page.postDelayed({
                val at = IntArray(2)
                page.getLocationInWindow(at)
                area.offset(at[0], at[1])
                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                PixelCopy.request(window, area, bitmap, { result ->
                    mask.visibility = View.VISIBLE
                    if (result == PixelCopy.SUCCESS) use(bitmap)
                    else Toast.makeText(this, "रंग नहीं पढ़ पाया, दोबारा करें", Toast.LENGTH_SHORT).show()
                    showKeys()
                }, Handler(Looper.getMainLooper()))
            }, 250)
        }

        button("👆 पेज पर tap करके रंग चुनें") {
            scroll.scrollTo(0, 0)
            Toast.makeText(this, "ऊपर पेज में उस रंग पर tap करें जिसे हटाना है", Toast.LENGTH_LONG).show()
            mask.setOnTouchListener { _, e ->
                if (e.actionMasked == MotionEvent.ACTION_UP) {
                    mask.setOnTouchListener(null)
                    val x = e.x.toInt().coerceIn(0, size - 1)
                    val y = e.y.toInt().coerceIn(0, size - 1)
                    readPage(Rect(x, y, x + 1, y + 1), 1, 1) { addKey(it.getPixel(0, 0)) }
                }
                true
            }
        }
        button("✨ कटे हिस्से का सबसे ज़्यादा वाला रंग हटाएँ") {
            val c = prefs.crop(pre)
            val area = Rect(
                size * c.left / 100, size * c.top / 100,
                size - size * c.right / 100, size - size * c.bottom / 100,
            )
            readPage(area, 100, 100) { addKey(commonColor(it)) }
        }
        for (row in listOf(
            listOf("सफ़ेद" to 0xFFFFFF, "काला" to 0x000000, "लाल" to 0xFF0000),
            listOf("हरा" to 0x00FF00, "नीला" to 0x0000FF, "पीला" to 0xFFFF00),
        )) {
            val line = add(LinearLayout(this))
            for ((name, color) in row) {
                line.addView(
                    Button(this).apply { text = name; setOnClickListener { addKey(color) } },
                    LinearLayout.LayoutParams(0, -2, 1f),
                )
            }
        }
        button("↩ सारे रंग वापस लाएँ") {
            prefs.setKeyColors(emptyList(), pre)
            showKeys()
        }
        text("मिलते-जुलते रंग कितने हटें")
        seek(1, 90, "${pre}keyStrength", 30) { showKeys() }
        text("बचे अक्षरों का रंग (कोई रंग हटाने पर लगता है)")
        choice(INK_NAMES, "${pre}inkColor") { showKeys() }
        text("अक्षर का style (font)")
        choice(PAGE_FONT_NAMES, "${pre}pageFont") { applyFont(web, prefs, pre) }
        showKeys()
        button("🔄 पेज दोबारा खोलें") {
            prefs.set("${pre}webScrollX", 0)
            prefs.set("${pre}webScrollY", 0)
            web.loadUrl(prefs.sourceUrl(pre))
        }
        button("✅ हो गया") { finish() }

        web.loadUrl(prefs.sourceUrl(pre))
    }

    override fun onPause() {
        prefs.set("${pre}webScrollX", web.scrollX)
        prefs.set("${pre}webScrollY", web.scrollY)
        CookieManager.getInstance().flush()
        // तैरती खिड़की पेज दोबारा खोले
        prefs.set("${pre}webReload", prefs.int("${pre}webReload", 0) + 1)
        super.onPause()
    }

    override fun onDestroy() {
        column.removeAllViews()
        web.destroy()
        super.onDestroy()
    }

    private fun choice(items: List<String>, key: String, changed: () -> Unit) = add(Spinner(this).apply {
        adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, items)
        setSelection(prefs.int(key, 0).coerceIn(0, items.lastIndex))
        onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (position == prefs.int(key, 0)) return
                prefs.set(key, position)
                changed()
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
    })

    /** तस्वीर में सबसे ज़्यादा दिखने वाला रंग; पास के रंग एक गिने जाते हैं */
    private fun commonColor(bitmap: Bitmap): Int {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        val group = pixels.asList().groupBy { it and 0xF0F0F0 }.values.maxBy { it.size }
        return Color.rgb(
            group.sumOf { Color.red(it) } / group.size,
            group.sumOf { Color.green(it) } / group.size,
            group.sumOf { Color.blue(it) } / group.size,
        )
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
private class CropMask(context: Context, private val prefs: Extras, private val pre: String) : View(context) {
    private val shade = Paint().apply { color = 0xB0000000.toInt() }
    private val border = Paint().apply { color = Color.YELLOW; style = Paint.Style.STROKE; strokeWidth = 4f }

    override fun onDraw(canvas: Canvas) {
        val c = prefs.crop(pre)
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
