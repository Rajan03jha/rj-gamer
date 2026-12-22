package com.rajan03jha.rjgamer

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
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

/** बैनर बनाने और बदलने की स्क्रीन */
class BannerActivity : Activity() {
    private lateinit var prefs: BannerPrefs
    private lateinit var column: LinearLayout
    private lateinit var lock: Switch
    // notification से लॉक बदले तो switch भी बदले
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "locked") lock.isChecked = prefs.locked
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = BannerPrefs(this)
        column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = (16 * resources.displayMetrics.density).toInt()
            setPadding(p, p, p, p)
        }
        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            addView(column)
        })

        text("🏷️ बैनर", 26f)
        text("1) बैनर चालू करें  2) उँगली से मनचाही जगह रखें  3) लॉक करें। सीधे और आड़े फ़ोन की जगह अलग-अलग याद रहती है।", 14f)
        button("▶ बैनर चालू करें") { startBanner() }
        button("✖ बैनर बंद करें") { stopService(Intent(this, BannerService::class.java)) }
        lock = toggle("🔒 लॉक (बैनर न हिले, touch गेम को जाए)", prefs.locked) { prefs.locked = it }
        button("↺ जगह पहले जैसी करें") {
            prefs.resetPositions()
            toast("ऊपर वाला ऊपर, नीचे वाला नीचे")
        }

        for (slot in 0..1) section(slot)
    }

    private fun section(slot: Int) {
        text(if (slot == 0) "⬆ ऊपर वाला बैनर" else "⬇ नीचे वाला बैनर", 20f)
        toggle("दिखाएँ", prefs.on(slot)) { prefs.set("on$slot", it) }
        text("बैनर का मोड", 14f)
        val textMode = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val photoMode = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun showMode(mode: Int) {
            textMode.visibility = if (mode == 0) View.VISIBLE else View.GONE
            photoMode.visibility = if (mode == 1) View.VISIBLE else View.GONE
        }
        spinner(listOf("✏️ लिखावट (Text)", "🖼 फ़ोटो अपलोड (Upload)"), prefs.mode(slot)) {
            prefs.set("mode$slot", it)
            showMode(it)
        }
        text("बैनर की चौड़ाई", 14f)
        seek(20, 100, prefs.width(slot)) { prefs.set("width$slot", it) }
        add(textMode)
        add(photoMode)
        showMode(prefs.mode(slot))

        into(textMode) {
            add(EditText(this).apply {
                hint = "बैनर पर क्या लिखना है"
                setText(prefs.text(slot))
                maxLines = 3
                addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                    override fun afterTextChanged(s: Editable?) = prefs.set("text$slot", s.toString())
                })
            })
            lateinit var back: Spinner
            lateinit var front: Spinner
            button("⚫ काला बैकग्राउंड, सफ़ेद लिखावट") {
                back.setSelection(BannerPrefs.BLACK)
                front.setSelection(0)
            }
            button("⚪ सफ़ेद बैकग्राउंड, काली लिखावट") {
                back.setSelection(BannerPrefs.WHITE)
                front.setSelection(1)
            }
            text("पीछे का रंग", 14f)
            back = spinner(BannerPrefs.BACKGROUND_NAMES, prefs.background(slot)) { prefs.set("bg$slot", it) }
            text("लिखावट का रंग", 14f)
            front = spinner(BannerPrefs.TEXT_NAMES, prefs.textColor(slot)) { prefs.set("fg$slot", it) }
            text("लिखावट का साइज़", 14f)
            seek(10, 40, prefs.textSize(slot)) { prefs.set("size$slot", it) }
        }
        into(photoMode) {
            button("🖼 फ़ोटो चुनें") {
                val pick = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*")
                @Suppress("DEPRECATION")
                startActivityForResult(pick, slot)
            }
            button("फ़ोटो हटाएँ") {
                prefs.imageFile(slot).delete()
                prefs.set("image$slot", 0L)
            }
            text("फ़ोटो न चुनी हो तो लिखावट वाला बैनर ही दिखेगा।", 13f)
        }
    }

    /** इस बीच बने सारे view दिए हुए डिब्बे में जाएँ */
    private fun into(box: LinearLayout, build: () -> Unit) {
        val outer = column
        column = box
        build()
        column = outer
    }

    override fun onResume() {
        super.onResume()
        lock.isChecked = prefs.locked
        prefs.store.registerOnSharedPreferenceChangeListener(listener)
    }

    override fun onPause() {
        prefs.store.unregisterOnSharedPreferenceChangeListener(listener)
        super.onPause()
    }

    private fun startBanner() {
        if (!Settings.canDrawOverlays(this)) {
            toast("'Display over other apps' चालू करें, फिर यही बटन दोबारा दबाएँ")
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            return
        }
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            // notification से लॉक/बंद करने के लिए; मना करने पर भी बैनर चलेगा
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
            return
        }
        launch()
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, permissions, results)
        if (results.isNotEmpty()) launch()
    }

    private fun launch() {
        startForegroundService(Intent(this, BannerService::class.java).setAction(BannerService.START))
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data ?: return
        if (resultCode != RESULT_OK || requestCode !in 0..1) return
        try {
            val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, uri)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val f = minOf(1f, 1280f / maxOf(info.size.width, info.size.height))
                decoder.setTargetSize(
                    maxOf(1, (info.size.width * f).toInt()), maxOf(1, (info.size.height * f).toInt())
                )
            }
            prefs.imageFile(requestCode).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            prefs.set("image$requestCode", System.currentTimeMillis())
            toast("फ़ोटो लग गई")
        } catch (e: Exception) {
            toast("यह तस्वीर नहीं खुली, दूसरी चुनें")
        }
    }

    private fun <T : View> add(view: T): T {
        column.addView(view, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 12 })
        return view
    }

    private fun text(value: String, size: Float) = add(TextView(this).apply { text = value; textSize = size })

    private fun button(value: String, click: () -> Unit) =
        add(Button(this).apply { text = value; isAllCaps = false; setOnClickListener { click() } })

    private fun toggle(value: String, on: Boolean, changed: (Boolean) -> Unit) = add(Switch(this).apply {
        text = value
        isChecked = on
        setOnCheckedChangeListener { _, checked -> changed(checked) }
    })

    private fun seek(low: Int, high: Int, value: Int, changed: (Int) -> Unit) = add(SeekBar(this).apply {
        min = low
        max = high
        progress = value
        setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                if (fromUser) changed(value)
            }
            override fun onStartTrackingTouch(bar: SeekBar) {}
            override fun onStopTrackingTouch(bar: SeekBar) {}
        })
    })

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
