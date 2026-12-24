package com.rajan03jha.rjgamer

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.net.Uri
import android.text.InputType
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/** तैरता छोटा ब्राउज़र: खोज बार, पीछे, ज़ूम; कोने से साइज़ */
@SuppressLint("SetJavaScriptEnabled", "ViewConstructor")
class BrowserBox(context: Context, onClose: () -> Unit) : LinearLayout(context) {
    private val prefs = Extras(context)
    private var zoom = prefs.int("zoom", 100)
    private val address = EditText(context)
    val move = key("✥")
    val resize = key("◢")
    private val web = WebView(context)
    private val frame = object : FrameLayout(context) {
        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            post { applyZoom() }
        }
    }

    init {
        orientation = VERTICAL
        setBackgroundColor(0xFF0B0E1A.toInt())

        address.apply {
            isSingleLine = true
            hint = "खोजें या लिंक लिखें"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
            textSize = 14f
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            imeOptions = EditorInfo.IME_ACTION_GO
            setSelectAllOnFocus(true)
            setOnEditorActionListener { _, _, _ ->
                open(text.toString())
                context.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(windowToken, 0)
                clearFocus()
                true
            }
        }
        addView(address, LayoutParams(-1, -2))

        val bar = LinearLayout(context)
        val back = key("◀").apply { setOnClickListener { if (web.canGoBack()) web.goBack() } }
        val out = key("➖").apply { setOnClickListener { zoomBy(-10) } }
        val into = key("➕").apply { setOnClickListener { zoomBy(10) } }
        val close = key("✖").apply { setOnClickListener { onClose() } }
        for (b in listOf(move, back, out, into, close, resize)) bar.addView(b, LayoutParams(0, -2, 1f))
        addView(bar, LayoutParams(-1, -2))

        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            useWideViewPort = true
            loadWithOverviewMode = true
            setSupportZoom(true)
            builtInZoomControls = true // दो उँगलियों से भी
            displayZoomControls = false
        }
        web.webViewClient = object : WebViewClient() {
            // सिर्फ़ वेब लिंक; दूसरे ऐप खोलने वाले लिंक रोकें
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) =
                request.url.scheme != "https" && request.url.scheme != "http"

            override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                if (!address.hasFocus()) address.setText(url)
                prefs.set("browserUrl", url)
            }
        }
        frame.addView(web)
        addView(frame, LayoutParams(-1, 0, 1f))
        open(prefs.str("browserUrl", "https://m.youtube.com"))
    }

    private fun key(label: String) = TextView(context).apply {
        text = label
        textSize = 18f
        gravity = Gravity.CENTER
        setTextColor(Color.WHITE)
        val pad = (8 * resources.displayMetrics.density).toInt()
        setPadding(0, pad, 0, pad)
    }

    private fun open(value: String) {
        val v = value.trim()
        if (v.isEmpty()) return
        val url = when {
            v.startsWith("https://") || v.startsWith("http://") -> v
            !v.contains(' ') && v.contains('.') -> "https://$v"
            else -> "https://www.google.com/search?q=" + Uri.encode(v)
        }
        web.loadUrl(url)
    }

    private fun zoomBy(step: Int) {
        zoom = (zoom + step).coerceIn(40, 250)
        prefs.set("zoom", zoom)
        applyZoom()
    }

    /** पूरा पेज बड़ा-छोटा, चाहे वेबसाइट ज़ूम रोके */
    private fun applyZoom() {
        if (frame.width == 0) return
        val scale = zoom / 100f
        web.layoutParams = FrameLayout.LayoutParams((frame.width / scale).toInt(), (frame.height / scale).toInt())
        web.pivotX = 0f
        web.pivotY = 0f
        web.scaleX = scale
        web.scaleY = scale
    }

    fun destroy() {
        web.destroy()
    }
}
