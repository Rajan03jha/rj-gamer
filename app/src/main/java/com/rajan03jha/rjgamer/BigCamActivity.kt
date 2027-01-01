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
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.io.File

private const val PICK_BACK = 1
private const val PICK_LOGO = 2

/** बड़े कैमरे की सेटिंग */
class BigCamActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var column: LinearLayout
    private lateinit var on: Switch
    private val store by lazy { getSharedPreferences("rj", MODE_PRIVATE) }
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "big") on.isChecked = prefs.big
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = (16 * resources.displayMetrics.density).toInt()
            setPadding(p, p, p, p)
        }
        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            addView(column)
        })

        text("📺 बड़ा कैमरा", 24f)
        text("लोगों से बात करने के लिए। खिसकाएँ, ⤡ खींचकर साइज़ बदलें, ⛶ से पूरी स्क्रीन, ✖ से वापस छोटा कैमरा।", 14f)
        on = add(Switch(this).apply {
            text = "बड़ा कैमरा (बंद = गेम वाला छोटा कैमरा)"
            isChecked = prefs.big
            setOnCheckedChangeListener { _, checked -> prefs.big = checked }
        })
        button("▶ अभी चालू करें") { start() }
        button("⛶ पूरी स्क्रीन") {
            prefs.saveBigSize(false, 1f, 1f)
            prefs.saveBigSize(true, 1f, 1f)
            start()
        }
        add(Switch(this).apply {
            text = "पूरा दिखाओ (कैमरा कटे नहीं)"
            isChecked = prefs.bigFit
            setOnCheckedChangeListener { _, checked -> prefs.bigFit = checked }
        })
        text("आकार", 14f)
        val names = listOf("गोल", "चौकोर", "गोल कोने", "लंबा डिब्बा", "त्रिकोण", "षट्कोण")
        spinner(names, FaceLayout.SHAPES.indexOf(prefs.bigShape)) { prefs.bigShape = FaceLayout.SHAPES[it] }

        text("बैकग्राउंड और लोगो", 18f)
        text("बैकग्राउंड फ़ोटो कैमरे के आसपास की खाली जगह में दिखती है। आपके पीछे का असली कमरा नहीं हटता।", 13f)
        button("🖼 बैकग्राउंड फ़ोटो चुनें") { pick(PICK_BACK) }
        button("बैकग्राउंड हटाएँ") { prefs.bigBack = 0L }
        button("🏷️ लोगो चुनें") { pick(PICK_LOGO) }
        button("लोगो हटाएँ") { prefs.bigLogo = 0L }
        text("लोगो किस कोने में", 14f)
        spinner(listOf("ऊपर बाएँ", "ऊपर दाएँ", "नीचे बाएँ", "नीचे दाएँ"), prefs.bigLogoCorner) { prefs.bigLogoCorner = it }
        text("लोगो का साइज़", 14f)
        add(SeekBar(this).apply {
            min = 10
            max = 60
            progress = prefs.bigLogoSize
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                    if (fromUser) prefs.bigLogoSize = value
                }
                override fun onStartTrackingTouch(bar: SeekBar) {}
                override fun onStopTrackingTouch(bar: SeekBar) {}
            })
        })
        text("OBS में: बड़ा कैमरा पहले पूरी स्क्रीन पर आता है। माउस से खिसकाएँ, पहिए से साइज़, double click से आकार।", 13f)
    }

    override fun onResume() {
        super.onResume()
        on.isChecked = prefs.big
        store.registerOnSharedPreferenceChangeListener(listener)
    }

    override fun onPause() {
        store.unregisterOnSharedPreferenceChangeListener(listener)
        super.onPause()
    }

    private fun start() {
        if (!Settings.canDrawOverlays(this)) {
            toast("'Display over other apps' चालू करें, फिर यही बटन दोबारा दबाएँ")
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            return
        }
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.CAMERA, Manifest.permission.POST_NOTIFICATIONS), 1)
            return
        }
        prefs.big = true
        // लाइव चल रहा हो तो कैमरा पहले से खुला है
        if (!StreamService.running && !CamOnlyService.running) {
            startForegroundService(Intent(this, CamOnlyService::class.java))
        }
    }

    private fun pick(request: Int) {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*")
        @Suppress("DEPRECATION")
        startActivityForResult(intent, request)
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
            val name = if (requestCode == PICK_BACK) BIG_BACK_FILE else BIG_LOGO_FILE
            File(filesDir, name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            if (requestCode == PICK_BACK) prefs.bigBack = System.currentTimeMillis()
            else prefs.bigLogo = System.currentTimeMillis()
            toast("लग गया")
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
