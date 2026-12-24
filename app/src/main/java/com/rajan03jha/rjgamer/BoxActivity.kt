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

/** QR / पेमेंट बॉक्स की सेटिंग */
class BoxActivity : Activity() {
    private lateinit var prefs: SharedPreferences
    private lateinit var column: LinearLayout
    private lateinit var lock: Switch
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { p, key ->
        if (key == "locked") lock.isChecked = p.getBoolean("locked", false)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = boxStore(this)
        column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = (16 * resources.displayMetrics.density).toInt()
            setPadding(p, p, p, p)
        }
        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            addView(column)
        })

        add(TextView(this).apply { text = "🔳 QR / पेमेंट बॉक्स"; textSize = 24f })
        add(TextView(this).apply {
            text = "फ़ोटो चुनें → बॉक्स चालू करें → जगह पर रखें → लॉक करें। लाइव से पहले दूसरे फ़ोन से QR scan करके नाम जाँच लें।"
        })
        button("🖼 QR या कोई भी फ़ोटो चुनें") {
            val pick = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*")
            @Suppress("DEPRECATION")
            startActivityForResult(pick, 1)
        }
        button("फ़ोटो हटाएँ") {
            boxImage(this).delete()
            prefs.edit().putLong("image", 0L).apply()
        }
        button("▶ बॉक्स चालू करें") { startBox() }
        button("✖ बॉक्स बंद करें") { stopService(Intent(this, BoxService::class.java)) }
        lock = toggle("🔒 लॉक (बॉक्स अपनी जगह से न हिले)", "locked")
        toggle("लॉक में touch आर-पार जाए (बॉक्स हल्का पारदर्शी होगा)", "through")
        input("ऊपर की लिखावट", "top", "SUPPORT • SCAN करें")
        input("नीचे की लिखावट (जैसे नाम)", "bottom", "")
        add(TextView(this).apply { text = "बॉक्स का रंग" })
        spinner(listOf("सफ़ेद (QR के लिए सबसे अच्छा)", "काला", "बिना डिब्बा"), "background")
        add(TextView(this).apply { text = "बॉक्स का साइज़" })
        add(SeekBar(this).apply {
            min = 20
            max = 100
            progress = prefs.getInt("width", 40)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                    if (fromUser) prefs.edit().putInt("width", value).apply()
                }
                override fun onStartTrackingTouch(bar: SeekBar) {}
                override fun onStopTrackingTouch(bar: SeekBar) {}
            })
        })
    }

    override fun onResume() {
        super.onResume()
        lock.isChecked = prefs.getBoolean("locked", false)
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    override fun onPause() {
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
        super.onPause()
    }

    private fun startBox() {
        if (!Settings.canDrawOverlays(this)) {
            toast("'Display over other apps' चालू करें, फिर यही बटन दोबारा दबाएँ")
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            return
        }
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        startForegroundService(Intent(this, BoxService::class.java).setAction(BoxService.START))
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data ?: return
        if (resultCode != RESULT_OK) return
        try {
            val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, uri)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val f = minOf(1f, 1600f / maxOf(info.size.width, info.size.height))
                decoder.setTargetSize(
                    maxOf(1, (info.size.width * f).toInt()), maxOf(1, (info.size.height * f).toInt())
                )
            }
            boxImage(this).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            prefs.edit().putLong("image", System.currentTimeMillis()).apply()
            toast("फ़ोटो लग गई")
        } catch (e: Exception) {
            toast("यह तस्वीर नहीं खुली, दूसरी चुनें")
        }
    }

    private fun <T : View> add(view: T): T {
        column.addView(view, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 14 })
        return view
    }

    private fun button(value: String, click: () -> Unit) =
        add(Button(this).apply { text = value; isAllCaps = false; setOnClickListener { click() } })

    private fun toggle(value: String, key: String) = add(Switch(this).apply {
        text = value
        isChecked = prefs.getBoolean(key, false)
        setOnCheckedChangeListener { _, checked -> prefs.edit().putBoolean(key, checked).apply() }
    })

    private fun input(title: String, key: String, fallback: String) {
        add(TextView(this).apply { text = title })
        add(EditText(this).apply {
            setText(prefs.getString(key, fallback))
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) = prefs.edit().putString(key, s.toString()).apply()
            })
        })
    }

    private fun spinner(items: List<String>, key: String) = add(Spinner(this).apply {
        adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, items)
        setSelection(prefs.getInt(key, 0))
        onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (position != prefs.getInt(key, 0)) prefs.edit().putInt(key, position).apply()
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
    })

    private fun toast(value: String) = Toast.makeText(this, value, Toast.LENGTH_SHORT).show()
}
