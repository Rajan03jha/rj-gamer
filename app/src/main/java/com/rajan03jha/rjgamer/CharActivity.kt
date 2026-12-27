package com.rajan03jha.rjgamer

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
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
import java.io.File
import kotlin.concurrent.thread

/** कैरेक्टर और subscriber नाम की सेटिंग */
class CharActivity : Activity() {
    private lateinit var store: SharedPreferences
    private lateinit var column: LinearLayout
    private lateinit var status: TextView
    private lateinit var lock: Switch
    private lateinit var typeSpinner: Spinner
    private lateinit var thanksSpinner: Spinner
    private val ticker = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            val login = if (YouTubeLogin.loggedIn(this@CharActivity)) "✅ YouTube login है" else "YouTube login नहीं है"
            val code = YouTubeLogin.code.let { if (it.isEmpty()) "" else "\nकोड: $it" }
            status.text = listOf(login, YouTubeLogin.status, CharService.status)
                .filter { it.isNotEmpty() }.joinToString("\n") + code
            lock.isChecked = store.getBoolean("locked", false)
            ticker.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = charStore(this)
        column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = (16 * resources.displayMetrics.density).toInt()
            setPadding(p, p, p, p)
        }
        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            addView(column)
        })

        text("🧸 कैरेक्टर + subscriber नाम", 22f)
        button("▶ चालू करें") { launch(CharService.START) }
        button("✖ बंद करें") { stopService(Intent(this, CharService::class.java)) }
        button("🔔 Test (नमूना नाम दिखाएँ)") { launch(CharService.TEST) }
        lock = toggle("🔒 लॉक (न हिले, touch गेम को जाए)", "locked", false)

        typeSpinner = character("1️⃣ घूमने वाला कैरेक्टर (subscribe का इंतज़ार)", "", "🤖", PICK_IMAGE, PICK_VIDEO)
        thanksSpinner = character("2️⃣ थैंक यू वाला कैरेक्टर (नया subscriber आने पर)", THANKS, "🙏", PICK_IMAGE2, PICK_VIDEO2)
        toggle("थैंक यू बोले (फ़ोन की आवाज़)", "speak", true)
        input("क्या बोले ({name} की जगह नाम आएगा)", "speakText", "Thank you {name}, subscribe करने के लिए धन्यवाद")
        toggle("थैंक यू वीडियो की अपनी आवाज़ भी चलाएँ", "videoSound", false)

        text("दोनों कैरेक्टर का रूप", 20f)
        text("आकार", 14f)
        spinner(listOf("जैसा है", "गोल", "गोल कोने"), "shape", 0)
        text("साइज़ (स्क्रीन पर कोने का ⤡ खींचकर भी बदल सकते हैं)", 14f)
        seek(12, 70, "size", 28)
        toggle("हल्के से ऊपर-नीचे तैरे", "bob", true)
        text("कब दिखे", 14f)
        spinner(listOf("हर समय", "सिर्फ़ नए subscriber पर"), "mode", 0)
        text("थैंक यू कितने सेकंड दिखे", 14f)
        seek(3, 30, "seconds", 8)

        text("नाम की लिखावट", 20f)
        input("नए subscriber के नाम के ऊपर", "alertText", "🙏 Thank you")
        input("इंतज़ार के समय (subscribe बटन)", "emptyText", "🔔 SUBSCRIBE")
        toggle("इंतज़ार के समय आख़िरी subscriber का नाम भी दिखाएँ", "showLast", false)
        text("रंग", 14f)
        spinner(listOf("सफ़ेद", "पीला", "लाल", "हरा", "नीला"), "textColor", 0)
        text("अक्षर का साइज़", 14f)
        seek(10, 30, "textSize", 15)
        toggle("लिखावट के पीछे डिब्बा", "textBox", true)

        text("🔑 YouTube login (नाम लाने के लिए, एक बार)", 20f)
        status = text("", 16f)
        text(
            "1. Google Cloud Console में अपना प्रोजेक्ट खोलें और 'YouTube Data API v3' Enable करें।\n" +
                "2. OAuth consent screen में User type 'External' रखें, फिर 'Publish app' करें " +
                "(Testing में रहने पर login हर 7 दिन में खत्म हो जाता है)।\n" +
                "3. Clients → Create client → 'TVs and Limited Input devices'।\n" +
                "4. Client ID और secret नीचे डालें, 'Login करें' दबाएँ, कोड कॉपी करके Google के पेज पर डालें और " +
                "अपना चैनल वाला account चुनें। 'unverified app' दिखे तो Advanced से आगे बढ़ें (यह आपका अपना app है)।\n\n" +
                "यह कोड और secret लाइव स्क्रीन पर न दिखाएँ। सिर्फ़ public subscription वालों का नाम आता है।",
            13f,
        )
        input("Client ID", "clientId", "")
        input("Client secret", "clientSecret", "", InputType.TYPE_TEXT_VARIATION_PASSWORD)
        button("Login करें") { YouTubeLogin.start(this) }
        button("📋 कोड कॉपी करें और Google का पेज खोलें") {
            val code = YouTubeLogin.code
            if (code.isEmpty()) return@button toast("पहले 'Login करें' दबाएँ")
            getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("code", code))
            runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(YouTubeLogin.link))) }
        }
        button("Logout") { YouTubeLogin.logout(this) }
    }

    override fun onResume() {
        super.onResume()
        ticker.post(tick)
    }

    override fun onPause() {
        ticker.removeCallbacks(tick)
        super.onPause()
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
        startForegroundService(Intent(this, CharService::class.java).setAction(action))
    }

    private fun pick(type: String, request: Int) {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(type)
        @Suppress("DEPRECATION")
        startActivityForResult(intent, request)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data ?: return
        if (resultCode != RESULT_OK) return
        val slot = if (requestCode >= PICK_IMAGE2) THANKS else ""
        val type = if (requestCode == PICK_VIDEO || requestCode == PICK_VIDEO2) CHAR_VIDEO else CHAR_IMAGE
        toast("लग रहा है…")
        thread {
            val ok = runCatching {
                val temp = File(filesDir, "character_new$slot")
                contentResolver.openInputStream(uri)!!.use { from -> temp.outputStream().use { from.copyTo(it) } }
                check(temp.renameTo(charFile(this, slot)))
            }.isSuccess
            runOnUiThread {
                if (!ok) return@runOnUiThread toast("फ़ाइल नहीं खुली, दूसरी चुनें")
                store.edit().putInt("type$slot", type).putLong("media$slot", System.currentTimeMillis()).apply()
                (if (slot == THANKS) thanksSpinner else typeSpinner).setSelection(type)
                toast("कैरेक्टर लग गया")
            }
        }
    }

    /** एक कैरेक्टर की पसंद: इमोजी, फ़ोटो/GIF या वीडियो */
    private fun character(
        title: String, slot: String, emoji: String, imageRequest: Int, videoRequest: Int,
    ): Spinner {
        text(title, 20f)
        val kind = spinner(listOf("इमोजी", "फ़ोटो / GIF", "वीडियो (लगातार घूमता)"), "type$slot", 0)
        input("इमोजी (ऊपर 'इमोजी' चुनने पर)", "emoji$slot", emoji)
        button("🖼 फ़ोटो या GIF चुनें") { pick("image/*", imageRequest) }
        button("🎬 वीडियो चुनें") { pick("video/*", videoRequest) }
        toggle("वीडियो का हरा (green screen) पीछे वाला हिस्सा हटाएँ", "green$slot", false)
        return kind
    }

    private fun <T : View> add(view: T): T {
        column.addView(view, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 12 })
        return view
    }

    private fun text(value: String, size: Float) = add(TextView(this).apply { text = value; textSize = size })

    private fun button(value: String, click: () -> Unit) =
        add(Button(this).apply { text = value; isAllCaps = false; setOnClickListener { click() } })

    private fun toggle(value: String, key: String, default: Boolean) = add(Switch(this).apply {
        text = value
        isChecked = store.getBoolean(key, default)
        setOnCheckedChangeListener { _, checked -> store.edit().putBoolean(key, checked).apply() }
    })

    private fun input(title: String, key: String, default: String, variation: Int = 0) {
        text(title, 14f)
        val field = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or variation
            setText(store.getString(key, default))
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) = store.edit().putString(key, s.toString()).apply()
            })
        }
        add(if (variation == InputType.TYPE_TEXT_VARIATION_PASSWORD) withEye(field) else field)
    }

    private fun seek(low: Int, high: Int, key: String, default: Int) = add(SeekBar(this).apply {
        min = low
        max = high
        progress = store.getInt(key, default)
        setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                if (fromUser) store.edit().putInt(key, value).apply()
            }
            override fun onStartTrackingTouch(bar: SeekBar) {}
            override fun onStopTrackingTouch(bar: SeekBar) {}
        })
    })

    private fun spinner(items: List<String>, key: String, default: Int) = add(Spinner(this).apply {
        adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, items)
        setSelection(store.getInt(key, default).coerceIn(0, items.lastIndex))
        onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (position != store.getInt(key, default)) store.edit().putInt(key, position).apply()
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
    })

    private fun toast(value: String) = Toast.makeText(this, value, Toast.LENGTH_SHORT).show()

    private companion object {
        const val PICK_IMAGE = 1
        const val PICK_VIDEO = 2
        const val PICK_IMAGE2 = 3
        const val PICK_VIDEO2 = 4
    }
}
