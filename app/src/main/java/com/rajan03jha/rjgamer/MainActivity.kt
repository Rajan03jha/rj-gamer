package com.rajan03jha.rjgamer

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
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
import java.net.Inet4Address
import java.net.NetworkInterface

class MainActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var link: TextView
    private lateinit var pad: LayoutPad
    private lateinit var column: LinearLayout
    private lateinit var camInfo: TextView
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
        button("▶ लाइव शुरू करें") { start() }
        button("✖ बंद करें") { stopService(Intent(this, StreamService::class.java)) }
        camInfo = text("", 16f)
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

        button("🔑 नई गुप्त चाबी बनाएँ (पुराना लिंक बंद)") {
            prefs.newKey()
            showLinks()
        }
    }

    override fun onResume() {
        super.onResume()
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

    private fun start() {
        if (StreamService.running) return toast("लाइव पहले से चालू है")
        val wanted = mutableListOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS)
        if (prefs.camera) wanted += Manifest.permission.CAMERA
        val missing = wanted.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) requestPermissions(missing.toTypedArray(), 1) else explain()
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, permissions, results)
        explain() // मना की गई चीज़ के बिना चलेगा
    }

    private fun explain() {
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
        if (requestCode != 2 || resultCode != RESULT_OK || data == null) return
        startForegroundService(
            Intent(this, StreamService::class.java).setAction(StreamService.START).putExtra("data", data)
        )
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
