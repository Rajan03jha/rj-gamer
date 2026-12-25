package com.rajan03jha.rjgamer

import android.Manifest
import android.app.Activity
import android.app.TimePickerDialog
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.util.Calendar

/** काउंटर और वेटिंग स्क्रीन की सेटिंग */
class ExtrasActivity : Activity() {
    private lateinit var prefs: Extras
    private lateinit var column: LinearLayout
    private lateinit var preview: CounterView
    private lateinit var status: TextView
    private val ticker = Handler(Looper.getMainLooper())
    private var chatLock: Switch? = null
    private lateinit var timerStatus: TextView
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        preview.update()
        if (key == "chatLocked") chatLock?.isChecked = prefs.bool("chatLocked", false)
    }
    private val tick = object : Runnable {
        override fun run() {
            status.text = ExtrasService.status
            timerStatus.text = if (prefs.timerOn) "बचा हुआ समय: ${prefs.timerText()}" else "टाइमर बंद है"
            ticker.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Extras(this)
        column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = (16 * resources.displayMetrics.density).toInt()
            setPadding(p, p, p, p)
        }
        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            addView(column)
        })

        text("🔢 काउंटर, 💬 comments, ⏸ वेटिंग", 22f)
        button("▶ चालू करें") { launch(ExtrasService.START) }
        button("✖ बंद करें") { stopService(Intent(this, ExtrasService::class.java)) }
        button("⏸ / ▶ वेटिंग स्क्रीन अभी बदलें") { launch(ExtrasService.WAIT) }
        toggle("तैरता ☰ menu बटन दिखाएँ", "floatButton", true)
        toggle("🔒 काउंटर, टाइमर और ☰ बटन की जगह लॉक करें", "locked", false)

        text("🔢 Subscriber counter", 20f)
        preview = add(CounterView(this), -2)
        preview.update()
        status = text("", 14f)
        toggle("काउंटर दिखाएँ", "counterOn", true)

        val youtube = box()
        val browser = box()
        val manual = box()
        val styled = box()
        fun showSource(s: Int) {
            youtube.visibility = if (s == SOURCE_YOUTUBE) View.VISIBLE else View.GONE
            browser.visibility = if (s == SOURCE_BROWSER) View.VISIBLE else View.GONE
            manual.visibility = if (s == SOURCE_MANUAL) View.VISIBLE else View.GONE
            styled.visibility = if (s == SOURCE_BROWSER) View.GONE else View.VISIBLE
        }
        text("नंबर कहाँ से आए", 14f)
        spinner(COUNTER_SOURCES, prefs.source) {
            prefs.set("source", it)
            showSource(it)
        }
        for (b in listOf(youtube, browser, manual, styled)) add(b)
        showSource(prefs.source)

        into(youtube) {
            input("चैनल का @handle या लिंक", "channel")
            input("YouTube Data API key", "apiKey", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
            text("API key Google Cloud Console से free मिलती है: प्रोजेक्ट बनाएँ → YouTube Data API v3 Enable करें → Credentials → API key। यह सिर्फ़ आपके फ़ोन में रहती है; किसी को न दिखाएँ। 1000 से ऊपर YouTube गोल किया हुआ नंबर देता है (जैसे 12,345 की जगह 12,300)।", 13f)
        }
        into(browser) {
            input("Browser source लिंक (https://…)", "url", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI)
            text("किसी भी subscriber widget का लिंक। उसका रंग और डिज़ाइन उसी वेबसाइट पर बदलें। OBS वाले लाइव में यह लिंक सीधे OBS में Browser source बनाकर जोड़ें।", 13f)
            button("👆 पेज खोलें: tap / crop / रंग हटाएँ / font") {
                if (prefs.str("url").trim().startsWith("https://")) {
                    startActivity(Intent(this, BrowserActivity::class.java))
                } else toast("पहले https:// वाला लिंक डालें")
            }
        }
        into(manual) {
            input("Subscriber की संख्या", "manual", InputType.TYPE_CLASS_NUMBER)
        }
        into(styled) {
            input("नंबर के नीचे क्या लिखें", "label", hintValue = "SUBSCRIBERS")
            text("स्टाइल", 14f)
            spinner(COUNTER_STYLES, prefs.style) { prefs.set("style", it) }
            text("अक्षर (font)", 14f)
            spinner(COUNTER_FONTS, prefs.font) { prefs.set("font", it) }
            text("पीछे", 14f)
            spinner(COUNTER_BACKGROUNDS, prefs.background) { prefs.set("background", it) }
            text("नंबर का तरीका", 14f)
            spinner(COUNTER_FORMATS, prefs.int("format", 0)) { prefs.set("format", it) }
            text("साइज़", 14f)
            seek(4, 22, "size", 9)
            color("पहला रंग", "color1", prefs.color1)
            color("दूसरा रंग (ग्रेडिएंट / आउटलाइन / 3D)", "color2", prefs.color2)
        }

        text("⏲ काउंटडाउन टाइमर", 20f)
        timerStatus = text("", 16f)
        text("टाइम के साथ क्या दिखे", 14f)
        spinner(TIMER_STYLES, prefs.timerStyle) { prefs.set("timerStyle", it) }
        input("अपनी लिखावट", "timerCustom")
        button("🕘 कितने बजे लाइव आना है? (समय चुनें)") { pickTime() }
        input("या इतने मिनट बाद", "timerMinutes", InputType.TYPE_CLASS_NUMBER)
        button("▶ मिनट वाला टाइमर शुरू करें") {
            val minutes = prefs.str("timerMinutes").toIntOrNull()
            if (minutes == null || minutes !in 1..1440) toast("1 से 1440 के बीच मिनट लिखें")
            else startTimer(System.currentTimeMillis() + minutes * 60_000L)
        }
        button("✖ टाइमर बंद करें") { prefs.set("timerOn", false) }
        button("➕ 1 मिनट") { addTime(60_000L) }
        button("➖ 1 मिनट") { addTime(-60_000L) }
        text("नंबर का रंग", 14f)
        spinner(TIMER_COLOR_NAMES, prefs.int("timerColor", 0)) { prefs.set("timerColor", it) }
        text("टाइमर के पीछे", 14f)
        spinner(TIMER_BACKGROUNDS, prefs.timerBack) { prefs.set("timerBack", it) }
        toggle("नियॉन चमक", "timerGlow", false)
        text("बॉक्स की चौड़ाई (स्क्रीन पर कोना ◢ खींचकर भी बदलें)", 14f)
        seek(20, 100, "boxW", (prefs.boxWidth("Port") * 100).toInt()) {
            for (k in listOf("Port", "Land")) prefs.set("timerW$k", it / 100f)
        }
        text("बॉक्स की ऊँचाई", 14f)
        seek(8, 90, "boxH", (prefs.boxHeight("Port") * 100).toInt()) {
            for (k in listOf("Port", "Land")) prefs.set("timerH$k", it / 100f)
        }
        toggle("टाइम खत्म होते ही ब्राउज़र खुले", "autoBrowser", false)

        text("💬 Live comments", 20f)
        toggle("comments फ़ोन की स्क्रीन पर दिखाएँ", "chatOn", false)
        toggle("बिना API key वाला तरीक़ा (YouTube का chat पेज)", "chatWeb", prefs.chatWeb)
        button("✂ comments एडिट करें: crop / रंग हटाएँ / font") {
            if (prefs.chatUrl() == null) toast("पहले नीचे लाइव का लिंक डालें")
            else {
                prefs.set("chatWeb", true)
                startActivity(Intent(this, BrowserActivity::class.java).putExtra("chat", true))
            }
        }
        input("आपके लाइव का लिंक", "video", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI)
        input("YouTube Data API key (सिर्फ़ पुराने तरीक़े के लिए)", "apiKey", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        text("हर नए लाइव का लिंक यहाँ डालें, फिर ऊपर '▶ चालू करें' दबाएँ। public या unlisted लाइव चाहिए। OBS के 'एक ऐप' तरीक़े में ये सिर्फ़ आपको दिखेंगे; 'पूरी स्क्रीन' शेयर करने पर दर्शकों को भी दिखेंगे।", 13f)
        text("नीचे की सेटिंग (समय, अक्षर, डिब्बा) सिर्फ़ API key वाले तरीक़े की है।", 13f)
        text("कितने सेकंड में नए comments (कम = ज़्यादा quota; 10 सेकंड पर लगभग 5 घंटे रोज़)", 13f)
        seek(5, 30, "chatEvery", 10)
        text("अक्षर का साइज़", 14f)
        seek(10, 24, "chatSize", 14)
        text("डिब्बे की चौड़ाई", 14f)
        seek(30, 100, "chatWidth", 65)
        text("डिब्बे की ऊँचाई", 14f)
        seek(15, 90, "chatHeight", 40)
        chatLock = toggle("🔒 comments लॉक (न हिलें, touch गेम को जाए)", "chatLocked", false)
        text("comments के पीछे", 14f)
        spinner(listOf("कुछ नहीं (सिर्फ़ comments)", "काला डिब्बा", "हरा (green screen)"), prefs.int("chatMode", 0)) {
            prefs.set("chatMode", it)
        }
        text("काले डिब्बे का गहरापन", 14f)
        seek(0, 90, "chatDark", 60)

        text("⏸ वेटिंग स्क्रीन", 20f)
        toggle("वेटिंग के समय माइक और आवाज़ बंद (सिर्फ़ OBS लाइव)", "muteOnWait", true)
        text("⚠️ फ़ोन से YouTube लाइव करते समय यह ऐप YouTube का माइक बंद नहीं कर सकता। कॉल से पहले YouTube में माइक खुद बंद करें।", 13f)
        text("फ़ोन पर ढकने वाले डिब्बे की चौड़ाई", 14f)
        seek(20, 100, "waitW", 100)
        text("डिब्बे की ऊँचाई (स्क्रीन पर उँगली से खिसकाएँ, ◢ कोने से भी साइज़ बदलें)", 14f)
        seek(10, 100, "waitH", 45)
        text("टेम्पलेट", 14f)
        val editors = WAIT_TEMPLATES.indices.map { box() }
        fun showTemplate(i: Int) = editors.forEachIndexed { n, b -> b.visibility = if (n == i) View.VISIBLE else View.GONE }
        spinner(WAIT_TEMPLATES.map { it.name }, prefs.template) {
            prefs.set("template", it)
            showTemplate(it)
        }
        editors.forEachIndexed { i, b ->
            add(b)
            into(b) {
                input("बड़ी लिखावट", "title$i", hintValue = WAIT_TEMPLATES[i].title)
                input("छोटी लिखावट", "sub$i", hintValue = WAIT_TEMPLATES[i].subtitle)
            }
        }
        showTemplate(prefs.template)
    }

    override fun onResume() {
        super.onResume()
        chatLock?.isChecked = prefs.bool("chatLocked", false)
        prefs.store.registerOnSharedPreferenceChangeListener(listener)
        preview.update()
        ticker.post(tick)
    }

    override fun onPause() {
        prefs.store.unregisterOnSharedPreferenceChangeListener(listener)
        ticker.removeCallbacks(tick)
        super.onPause()
    }

    /** चुना हुआ समय निकल चुका हो तो अगले दिन का माना जाता है */
    private fun pickTime() {
        val now = Calendar.getInstance()
        TimePickerDialog(this, { _, hour, minute ->
            val end = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_MONTH, 1)
            }
            startTimer(end.timeInMillis)
        }, now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE), false).show()
    }

    private fun addTime(millis: Long) {
        if (!prefs.timerOn) return toast("पहले टाइमर चालू करें")
        prefs.set("timerEnd", (System.currentTimeMillis() + maxOf(1000L, prefs.timerLeft() + millis)).toString())
    }

    private fun startTimer(end: Long) {
        prefs.set("timerEnd", end.toString())
        prefs.set("timerOn", true)
        launch(ExtrasService.START)
    }

    private fun launch(action: String) {
        if (!Settings.canDrawOverlays(this)) {
            toast("'Display over other apps' चालू करें, फिर यही बटन दोबारा दबाएँ")
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            return
        }
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        startForegroundService(Intent(this, ExtrasService::class.java).setAction(action))
    }

    private fun box() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

    private fun into(target: LinearLayout, build: () -> Unit) {
        val outer = column
        column = target
        build()
        column = outer
    }

    private fun <T : View> add(view: T, width: Int = -1): T {
        column.addView(view, LinearLayout.LayoutParams(width, -2).apply {
            topMargin = 12
            if (width != -1) gravity = Gravity.CENTER_HORIZONTAL
        })
        return view
    }

    private fun text(value: String, size: Float) = add(TextView(this).apply { text = value; textSize = size })

    private fun button(value: String, click: () -> Unit) =
        add(Button(this).apply { text = value; isAllCaps = false; setOnClickListener { click() } })

    private fun toggle(value: String, key: String, default: Boolean) = add(Switch(this).apply {
        text = value
        isChecked = prefs.bool(key, default)
        setOnCheckedChangeListener { _, checked -> prefs.set(key, checked) }
    })

    private fun input(
        title: String, key: String, type: Int = InputType.TYPE_CLASS_TEXT, hintValue: String = "",
    ) {
        text(title, 14f)
        add(EditText(this).apply {
            inputType = type
            hint = hintValue.ifEmpty { title }
            setText(prefs.str(key, hintValue))
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) = prefs.set(key, s.toString())
            })
        })
    }

    private fun seek(
        low: Int, high: Int, key: String, default: Int,
        changed: (Int) -> Unit = { prefs.set(key, it) },
    ) = add(SeekBar(this).apply {
        min = low
        max = high
        progress = prefs.int(key, default)
        setOnSeekBarChangeListener(onChange(changed))
    })

    private fun onChange(changed: (Int) -> Unit) = object : SeekBar.OnSeekBarChangeListener {
        override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
            if (fromUser) changed(value)
        }
        override fun onStartTrackingTouch(bar: SeekBar) {}
        override fun onStopTrackingTouch(bar: SeekBar) {}
    }

    /** कोई भी रंग: लाल, हरा, नीला मिलाकर */
    private fun color(title: String, key: String, start: Int) {
        var value = start
        val swatch = text("", 14f)
        fun paint() {
            swatch.text = "$title  ${String.format("#%06X", value and 0xFFFFFF)}"
            swatch.setBackgroundColor(value)
            swatch.setTextColor(if (Color.luminance(value) > 0.4f) Color.BLACK else Color.WHITE)
            swatch.setPadding(16, 16, 16, 16)
        }
        paint()
        listOf("लाल" to 16, "हरा" to 8, "नीला" to 0).forEach { (name, shift) ->
            text(name, 12f)
            add(SeekBar(this).apply {
                max = 255
                progress = value shr shift and 0xFF
                setOnSeekBarChangeListener(onChange {
                    value = value and (0xFF shl shift).inv() or (it shl shift)
                    paint()
                    prefs.set(key, value)
                })
            })
        }
    }

    private fun spinner(items: List<String>, selected: Int, picked: (Int) -> Unit) = add(Spinner(this).apply {
        adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, items)
        setSelection(selected.coerceIn(0, items.lastIndex))
        onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            private var current = selected
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (position == current) return
                current = position
                picked(position)
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
    })

    private fun toast(value: String) = Toast.makeText(this, value, Toast.LENGTH_SHORT).show()
}
