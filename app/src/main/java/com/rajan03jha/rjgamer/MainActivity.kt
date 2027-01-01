package com.rajan03jha.rjgamer

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import java.io.File
import android.graphics.Color
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import com.google.firebase.analytics.FirebaseAnalytics
import java.net.Inet4Address
import java.net.NetworkInterface

private const val CAMERA_ONLY_REQUEST = 77

class MainActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var link: TextView
    private lateinit var pad: LayoutPad
    private lateinit var column: LinearLayout
    private lateinit var camInfo: TextView
    private lateinit var camLock: Switch
    private val ticker = android.os.Handler(android.os.Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            camInfo.text = if (!StreamService.running) "कैमरा status: लाइव बंद है"
            else "कैमरा status: ${StreamService.cameraStatus} (frames: ${StreamService.cameraFrames})"
            ticker.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = (16 * resources.displayMetrics.density).toInt()
            setPadding(p, p, p, p)
        }
        val scroll = ScrollView(this).apply {
            fitsSystemWindows = true
            addView(column)
        }
        setContentView(scroll)

        add(ImageView(this).apply {
            setImageResource(R.drawable.ic_logo)
            adjustViewBounds = true
            maxHeight = (110 * resources.displayMetrics.density).toInt()
        })
        text("RJ Gamer", 28f).gravity = Gravity.CENTER
        text("Made by gamer RAJAN03JHA", 14f).gravity = Gravity.CENTER

        link = text("", 16f).apply {
            setTextColor(Color.rgb(255, 160, 60))
            setTextIsSelectable(true)
        }
        button("📋 लिंक कॉपी करें") {
            val first = links().firstOrNull() ?: return@button
            getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("RJ Gamer", first))
            toast("कॉपी हो गया")
        }
        button("☰ गेम मेन्यू चालू करें (सब कुछ एक जगह)") {
            if (!android.provider.Settings.canDrawOverlays(this)) {
                toast("'Display over other apps' चालू करें, फिर यही बटन दोबारा दबाएँ")
                askOverlay()
            } else {
                Extras(this).set("floatButton", true)
                startForegroundService(Intent(this, ExtrasService::class.java).setAction(ExtrasService.START))
                toast("स्क्रीन पर ☰ बटन दबाएँ")
            }
        }
        button("▶ लाइव शुरू करें") { start() }
        button("✖ बंद करें") { stopService(Intent(this, StreamService::class.java)) }
        button("🤳 सिर्फ़ कैमरा चालू करें (बिना OBS)") { startCameraOnly() }
        button("सिर्फ़ कैमरा बंद करें") { stopCameraOnly() }
        button("📺 बड़ा कैमरा (बात करने के लिए, पूरी स्क्रीन तक)") {
            startActivity(Intent(this, BigCamActivity::class.java))
        }
        button("🏷️ बैनर (ऊपर / नीचे, लॉक के साथ)") { startActivity(Intent(this, BannerActivity::class.java)) }
        camLock = toggle("🔒 कैमरा लॉक (उँगली लगने पर न हिले)", prefs.cameraLocked) { prefs.cameraLocked = it }
        button("🔢 काउंटर, 💬 comments और ⏸ वेटिंग") { startActivity(Intent(this, ExtrasActivity::class.java)) }
        button("🧸 कैरेक्टर + subscriber नाम") { startActivity(Intent(this, CharActivity::class.java)) }
        button("🔳 QR / पेमेंट बॉक्स") { startActivity(Intent(this, BoxActivity::class.java)) }
        camInfo = text("", 16f)
        button("📷 गेम के ऊपर कैमरा दिखाने की अनुमति दें") { askOverlay() }
        button("🔄 कैमरा दोबारा चालू करें") {
            if (StreamService.running) command(StreamService.CAMERA_RETRY) else toast("पहले लाइव शुरू करें")
        }

        text("क्वालिटी (अगली बार शुरू करने पर लागू)", 16f)
        spinner(QUALITIES.map { it.label }, prefs.quality) { prefs.quality = it }
        toggle("फेस कैम", prefs.camera) { prefs.camera = it }
        toggle("गेम की आवाज़", prefs.gameAudio) { prefs.gameAudio = it }

        text("फेस कैम का आकार", 16f)
        val names = listOf("गोल", "चौकोर", "गोल कोने", "लंबा डिब्बा", "त्रिकोण", "षट्कोण")
        spinner(names, FaceLayout.SHAPES.indexOf(prefs.layout.shape)) {
            change(prefs.layout.copy(shape = FaceLayout.SHAPES[it]))
        }
        text("छोटा ↔ बड़ा", 14f)
        add(SeekBar(this).apply {
            min = 10
            max = 90
            progress = (prefs.layout.size * 100).toInt()
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                    if (fromUser) change(prefs.layout.copy(size = value / 100f))
                }
                override fun onStartTrackingTouch(bar: SeekBar) {}
                override fun onStopTrackingTouch(bar: SeekBar) {}
            })
        })
        pad = LayoutPad(this) { change(it) }
        add(pad)
        toggle("कैमरा लाइव पर दिखाएँ", prefs.layout.visible) { change(prefs.layout.copy(visible = it)) }
        toggle("आईने जैसा (mirror)", prefs.layout.mirror) { change(prefs.layout.copy(mirror = it)) }

        text("कैमरे का डिज़ाइन / थीम", 16f)
        text("बीच से पारदर्शी PNG सबसे अच्छा दिखेगा। साधारण फ़ोटो लगाएँगे तो वह कैमरे के चारों ओर बॉर्डर बनेगी।", 13f)
        button("🎨 अपना डिज़ाइन अपलोड करें") {
            val pick = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*")
            @Suppress("DEPRECATION")
            startActivityForResult(pick, 3)
        }
        button("डिज़ाइन हटाएँ") {
            File(filesDir, FRAME_FILE).delete()
            change(prefs.layout.copy(frame = 0))
        }
        text("डिज़ाइन का साइज़", 14f)
        add(SeekBar(this).apply {
            min = 100
            max = 180
            progress = (prefs.layout.frameScale * 100).toInt()
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                    if (fromUser) change(prefs.layout.copy(frameScale = value / 100f))
                }
                override fun onStartTrackingTouch(bar: SeekBar) {}
                override fun onStopTrackingTouch(bar: SeekBar) {}
            })
        })

        button("🔑 नई गुप्त चाबी बनाएँ (पुराना लिंक बंद)") {
            prefs.newKey()
            showLinks()
        }
        button("📊 इस्तेमाल की गिनती (चालू / बंद)") { askStats() }
        button("ℹ️ About / Licenses") { showAbout() }
        if (!getSharedPreferences("stats", MODE_PRIVATE).contains("allowed")) askStats()
    }

    private fun askStats() {
        val store = getSharedPreferences("stats", MODE_PRIVATE)
        fun choose(allowed: Boolean) {
            store.edit().putBoolean("allowed", allowed).apply()
            FirebaseAnalytics.getInstance(this).setAnalyticsCollectionEnabled(allowed)
            toast(if (allowed) "गिनती चालू" else "गिनती बंद")
        }
        AlertDialog.Builder(this)
            .setTitle("📊 इस्तेमाल की गिनती / Usage statistics")
            .setMessage(
                "क्या RJ Gamer यह गिन सकता है कि ऐप किस देश और इलाके में इस्तेमाल हो रहा है? " +
                    "Google Firebase Analytics को ऐप के इस्तेमाल और फ़ोन के मॉडल जैसी जानकारी जाएगी। " +
                    "नाम, नंबर, GPS लोकेशन, स्क्रीन या आवाज़ नहीं।\n\n" +
                    "Allow anonymous usage statistics (country/region, device model, app usage) via Google Firebase?"
            )
            .setPositiveButton("हाँ / Allow") { _, _ -> choose(true) }
            .setNegativeButton("नहीं / No") { _, _ -> choose(false) }
            .show()
    }

    override fun onResume() {
        super.onResume()
        camLock.isChecked = prefs.cameraLocked // notification से बदला हो तो
        pad.layout = prefs.layout // लैपटॉप से बदला हो तो
        showLinks()
        ticker.post(tick)
    }

    override fun onPause() {
        ticker.removeCallbacks(tick)
        super.onPause()
    }

    private fun change(layout: FaceLayout) {
        prefs.layout = layout
        pad.layout = layout
        if (StreamService.running) command(StreamService.LAYOUT)
    }

    private fun command(action: String) = startService(Intent(this, StreamService::class.java).setAction(action))

    private fun links(): List<String> = NetworkInterface.getNetworkInterfaces().toList()
        .filter { it.isUp && !it.isLoopback && !Regex("^(rmnet|ccmni|tun|ppp|dummy|clat|v4-).*").matches(it.name) }
        .flatMap { it.inetAddresses.toList() }
        .filter { it is Inet4Address && it.isSiteLocalAddress }
        .map { "http://${it.hostAddress}:${StreamService.PORT}/?k=${prefs.key}" }

    private fun showLinks() {
        val all = links()
        link.text = if (all.isEmpty()) "पहले Wi-Fi या Hotspot से जोड़ें, फिर ऐप दोबारा खोलें"
        else "OBS Browser Source में यह लिंक डालें:\n" + all.joinToString("\n")
    }

    private fun askOverlay() {
        if (android.provider.Settings.canDrawOverlays(this)) return toast("अनुमति पहले से मिली है")
        startActivity(
            Intent(
                android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                android.net.Uri.parse("package:$packageName"),
            )
        )
    }

    private fun startCameraOnly() {
        if (StreamService.running) return toast("पहले लाइव को '✖ बंद करें' से बंद करें")
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            toast("कैमरे की अनुमति दें, फिर यही बटन दोबारा दबाएँ")
            return requestPermissions(
                arrayOf(Manifest.permission.CAMERA, Manifest.permission.POST_NOTIFICATIONS), CAMERA_ONLY_REQUEST
            )
        }
        if (!android.provider.Settings.canDrawOverlays(this)) {
            toast("'Display over other apps' चालू करें, फिर यही बटन दोबारा दबाएँ")
            return askOverlay()
        }
        // दोबारा दबाने पर अटका कैमरा भी ठीक हो जाए, इसलिए पहले बंद करें
        stopCameraOnly()
        ticker.postDelayed({ startForegroundService(Intent(this, CamOnlyService::class.java)) }, 400)
    }

    private fun stopCameraOnly() {
        stopService(Intent(this, CamOnlyService::class.java))
    }

    private fun start() {
        if (StreamService.running) return toast("लाइव पहले से चालू है")
        stopCameraOnly() // कैमरा लाइव को दे दें
        val wanted = mutableListOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS)
        if (prefs.camera) wanted += Manifest.permission.CAMERA
        val missing = wanted.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) requestPermissions(missing.toTypedArray(), 1) else explain()
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, permissions, results)
        if (code == CAMERA_ONLY_REQUEST) return
        explain() // मना की गई चीज़ के बिना चलेगा
    }

    private fun explain() {
        if (prefs.camera && !android.provider.Settings.canDrawOverlays(this)) {
            toast("पहले RJ Gamer को 'Display over other apps' की अनुमति दें, फिर दोबारा शुरू करें")
            return askOverlay()
        }
        AlertDialog.Builder(this)
            .setTitle("⚠ ज़रूरी: सिर्फ़ गेम चुनें")
            .setMessage(
                "अगली स्क्रीन पर \"एक ऐप शेयर करें\" (Share one app / A single app) चुनें, फिर अपना गेम।\n\n" +
                    "\"पूरी स्क्रीन\" कभी न चुनें, वरना कॉल और नोटिफ़िकेशन भी दिखेंगे।\n\n" +
                    "स्क्रीन शुरू में छुपी रहेगी। गेम खुलने पर नोटिफ़िकेशन में \"▶ दिखाओ\" दबाएँ।"
            )
            .setPositiveButton("समझ गया") { _, _ ->
                val manager = getSystemService(MediaProjectionManager::class.java)
                @Suppress("DEPRECATION")
                startActivityForResult(manager.createScreenCaptureIntent(), 2)
            }
            .setNegativeButton("रद्द", null)
            .show()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 3 && resultCode == RESULT_OK) data?.data?.let(::saveFrame)
        if (requestCode != 2 || resultCode != RESULT_OK || data == null) return
        startForegroundService(
            Intent(this, StreamService::class.java).setAction(StreamService.START).putExtra("data", data)
        )
    }

    /** चुनी हुई तस्वीर को छोटा करके ऐप के अंदर रखता है */
    private fun saveFrame(uri: Uri) {
        try {
            val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, uri)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val f = minOf(1f, 720f / maxOf(info.size.width, info.size.height))
                decoder.setTargetSize(
                    maxOf(1, (info.size.width * f).toInt()), maxOf(1, (info.size.height * f).toInt())
                )
            }
            File(filesDir, FRAME_FILE).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val onTop = Color.alpha(bitmap.getPixel(bitmap.width / 2, bitmap.height / 2)) < 128
            change(prefs.layout.copy(frame = System.currentTimeMillis(), frameOnTop = onTop))
            toast("डिज़ाइन लग गया")
        } catch (e: Exception) {
            toast("यह तस्वीर नहीं खुली, दूसरी चुनें")
        }
    }

    private fun showAbout() {
        val web = android.webkit.WebView(this)
        web.loadUrl("file:///android_asset/licenses.html")
        AlertDialog.Builder(this)
            .setView(web)
            .setPositiveButton("बंद करें", null)
            .setOnDismissListener { web.destroy() }
            .show()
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
