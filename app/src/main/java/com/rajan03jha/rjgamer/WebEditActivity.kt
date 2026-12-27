package com.rajan03jha.rjgamer

import android.annotation.SuppressLint
import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.PixelCopy
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

/** browser source का एडिटर: क्रॉप, क्रोमा की, स्टाइल */
class WebEditActivity : Activity() {
    private lateinit var prefs: Extras
    private lateinit var look: WebLook
    private lateinit var column: LinearLayout
    private lateinit var page: WebSourceView
    private lateinit var pageHolder: FrameLayout
    private lateinit var crop: CropBox
    private lateinit var keySwitch: Switch
    private lateinit var keySwatch: TextView
    private val main = Handler(Looper.getMainLooper())
    private var picking = false
    private var mode = CROP
    private lateinit var modes: List<Button>
    private var ready = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Extras(this)
        look = WebLook(prefs, intent.getStringExtra(SOURCE) ?: WEB_COUNTER)
        column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = dp(16)
            setPadding(p, p, p, p)
        }
        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            addView(column)
        })
        if (!look.url.startsWith("https://")) {
            text("पहले पिछली स्क्रीन पर https:// वाला लिंक डालें, फिर एडिट खोलें।", 18f)
            return
        }

        val row = add(LinearLayout(this))
        modes = listOf("✋ पेज चलाएँ", "✂️ क्रॉप", "👁 नतीजा").mapIndexed { i, name ->
            Button(this).apply {
                text = name
                isAllCaps = false
                setOnClickListener { picking = false; switchTo(i) }
                row.addView(this, LinearLayout.LayoutParams(0, -2, 1f))
            }
        }
        text("✋ में पेज खिसकाएँ, टैप करें, दो उंगली से ज़ूम करें। ✂️ में उंगली खींचकर डिब्बा बनाएँ, तीर पकड़कर घटाएँ-बढ़ाएँ, फिर ✅ दबाएँ। 👁 में वही दिखेगा जो तैरते डिब्बे में आएगा।", 13f)
        page = WebSourceView(this, look.id)
        page.browse = false
        crop = CropBox(this, look) { render() }
        pageHolder = add(FrameLayout(this).apply { setBackgroundColor(0xFF3A3F55.toInt()) })
        pageHolder.addView(page)
        pageHolder.addView(crop)
        button("✅ सिर्फ़ यही हिस्सा दिखाओ") {
            picking = false
            switchTo(PREVIEW)
            toast("सेव हो गया। तैरते डिब्बे में सिर्फ़ यही हिस्सा आएगा")
        }

        button("↺ पूरा पेज (क्रॉप हटाएँ)") { crop.reset() }
        button("⟳ पेज दोबारा खोलें") { page.reload() }
        button("🏠 शुरू वाले लिंक पर लौटें") {
            look.forgetPlace()
            page.openAgain()
            render()
        }
        text("पेज की चौड़ाई", 14f)
        seek(20, 200, "Width", look.widthPercent)
        text("पेज की लंबाई", 14f)
        seek(10, 200, "Height", look.heightPercent)
        text("स्क्रीन पर आकार (छोटा ↔ बड़ा)", 14f)
        seek(30, 300, "Zoom", look.zoom)

        text("🟩 क्रोमा की: चुना रंग गायब", 18f)
        keySwitch = add(Switch(this).apply {
            text = "क्रोमा की चालू"
            isChecked = look.keyOn
            setOnCheckedChangeListener { _, on -> set("Key", on) }
        })
        button("🎯 पेज पर टैप करके रंग चुनें") {
            switchTo(CROP)
            picking = true
            crop.visibility = View.INVISIBLE
            toast("ऊपर पेज में उस रंग पर टैप करें जिसे हटाना है")
        }
        keySwatch = text("", 14f)
        paintSwatch()
        val presets = add(LinearLayout(this))
        listOf(
            "हरा" to Color.GREEN, "नीला" to Color.BLUE, "गुलाबी" to Color.MAGENTA,
            "काला" to Color.BLACK, "सफ़ेद" to Color.WHITE,
        ).forEach { (name, value) ->
            presets.addView(Button(this).apply {
                text = name
                setOnClickListener { useKey(value) }
            }, LinearLayout.LayoutParams(0, -2, 1f))
        }
        text("कितना रंग हटे (ताक़त)", 14f)
        seek(1, 80, "Tol", look.tolerance)
        text("किनारे की नरमी", 14f)
        seek(0, 40, "Soft", look.soft)

        text("✨ अक्षरों का स्टाइल", 18f)
        text("स्टाइल तभी साफ़ दिखेगा जब पीछे का रंग हट चुका हो (या पेज पहले से पारदर्शी हो)।", 13f)
        add(Spinner(this).apply {
            adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, WEB_STYLES)
            setSelection(look.style.coerceIn(0, WEB_STYLES.lastIndex))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    if (position != look.style) set("Style", position)
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        })
        color("पहला रंग", "C1", look.color1)
        color("दूसरा रंग (ग्रेडिएंट / आउटलाइन)", "C2", look.color2)
        text("आउटलाइन / चमक की मोटाई", 14f)
        seek(1, 12, "Thick", look.thickness)
        button("✅ हो गया") { finish() }

        watchTaps()
        ready = true
    }

    private fun switchTo(next: Int) {
        if (page.browse && next != BROWSE) page.keepPlace(look)
        mode = next
        page.browse = next == BROWSE
        crop.visibility = if (next == CROP) View.VISIBLE else View.INVISIBLE
        render()
    }

    /** तैरता डिब्बा हटे, पेज एडिटर में आए */
    override fun onResume() {
        super.onResume()
        if (!ready) return
        WebPage.editing = look.id
        prefs.set("editTick", prefs.int("editTick", 0) + 1)
        page.release()
        pageHolder.removeView(page)
        page = WebSourceView(this, look.id)
        pageHolder.addView(page, 0)
        watchTaps()
        column.post { switchTo(mode) }
    }

    /** सेटिंग तुरंत सेव होती है, तैरता डिब्बा भी साथ बदलता है */
    private fun set(name: String, value: Int) {
        prefs.set("${look.id}$name", value)
        if (name in listOf("Width", "Height", "Zoom")) render() else switchTo(PREVIEW)
    }

    private fun set(name: String, value: Boolean) {
        prefs.set("${look.id}$name", value)
        switchTo(PREVIEW)
    }

    private fun render() {
        val room = (column.width - column.paddingLeft - column.paddingRight).takeIf { it > 0 } ?: return
        val metrics = resources.displayMetrics
        val short = minOf(metrics.widthPixels, metrics.heightPixels)

        val pageWidth = short * look.widthPercent / 100
        val preview = mode == PREVIEW
        val shown = if (preview) pageWidth * (look.right - look.left) else pageWidth.toFloat()
        val most = room / shown.coerceAtLeast(1f)
        val scale = minOf(if (preview) look.zoom / 100f else 1f, most)
        val (w, h) = page.show(look, short, scale, full = !preview)
        size(page, w, h)
        size(crop, w, h)
    }

    private fun size(view: View, width: Int, height: Int) {
        view.layoutParams = FrameLayout.LayoutParams(width, height, Gravity.CENTER_HORIZONTAL)
    }

    /** टैप वाली जगह का असली रंग स्क्रीन से पढ़ें */
    @SuppressLint("ClickableViewAccessibility")
    private fun watchTaps() {
        page.setOnTouchListener { _, e ->
            if (picking && e.actionMasked == MotionEvent.ACTION_UP) {
                picking = false
                val x = e.rawX.toInt()
                val y = e.rawY.toInt()
                main.postDelayed({
                    val origin = IntArray(2)
                    window.decorView.getLocationOnScreen(origin)
                    val dot = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
                    val spot = Rect(x - origin[0], y - origin[1], x - origin[0] + 1, y - origin[1] + 1)
                    runCatching {
                        PixelCopy.request(window, spot, dot, { code ->
                            if (code == PixelCopy.SUCCESS) useKey(dot.getPixel(0, 0) or (0xFF shl 24))
                            else toast("रंग नहीं पढ़ पाया, दोबारा कोशिश करें")
                            crop.visibility = View.VISIBLE
                        }, main)
                    }.onFailure { crop.visibility = View.VISIBLE }
                }, 120)
            }
            picking || e.actionMasked == MotionEvent.ACTION_UP
        }
    }

    private fun useKey(value: Int) {
        prefs.set("${look.id}KeyColor", value)
        paintSwatch()
        if (keySwitch.isChecked) switchTo(PREVIEW) else keySwitch.isChecked = true
    }

    private fun paintSwatch() = paint(keySwatch, "हटने वाला रंग", look.keyColor)

    private fun paint(view: TextView, title: String, value: Int) {
        view.text = "$title  ${String.format("#%06X", value and 0xFFFFFF)}"
        view.setBackgroundColor(value)
        view.setTextColor(if (Color.luminance(value) > 0.4f) Color.BLACK else Color.WHITE)
        view.setPadding(16, 16, 16, 16)
    }

    private fun color(title: String, name: String, start: Int) {
        var value = start
        val swatch = text("", 14f)
        paint(swatch, title, value)
        listOf("लाल" to 16, "हरा" to 8, "नीला" to 0).forEach { (label, shift) ->
            text(label, 12f)
            add(bar(0, 255, value shr shift and 0xFF) {
                value = value and (0xFF shl shift).inv() or (it shl shift)
                paint(swatch, title, value)
                set(name, value)
            })
        }
    }

    private fun seek(low: Int, high: Int, name: String, start: Int) = add(bar(low, high, start) { set(name, it) })

    private fun bar(low: Int, high: Int, start: Int, changed: (Int) -> Unit) = SeekBar(this).apply {
        min = low
        max = high
        progress = start
        setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                if (fromUser) changed(value)
            }
            override fun onStartTrackingTouch(bar: SeekBar) {}
            override fun onStopTrackingTouch(bar: SeekBar) {}
        })
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun <T : View> add(view: T): T {
        column.addView(view, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 12 })
        return view
    }

    private fun text(value: String, size: Float) = add(TextView(this).apply { text = value; textSize = size })

    private fun button(value: String, click: () -> Unit) =
        add(Button(this).apply { text = value; isAllCaps = false; setOnClickListener { click() } })

    private fun toast(value: String) = Toast.makeText(this, value, Toast.LENGTH_SHORT).show()

    /** पेज वापस तैरते डिब्बे को दें */
    override fun onPause() {
        if (ready) {
            main.removeCallbacksAndMessages(null)
            picking = false
            if (page.browse) page.keepPlace(look)
            page.browse = false
            page.release()
            WebPage.editing = null
            prefs.set("editTick", prefs.int("editTick", 0) + 1)
        }
        super.onPause()
    }

    companion object {
        const val SOURCE = "source"
        private const val BROWSE = 0
        private const val CROP = 1
        private const val PREVIEW = 2
    }
}
