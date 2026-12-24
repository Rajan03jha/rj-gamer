package com.rajan03jha.rjgamer

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout

/** पेज इतने ही चौकोर आकार में खुलता है, ताकि सेटिंग और तैरती खिड़की में crop एक जैसा बैठे */
fun pageSize(context: Context): Int {
    val m = context.resources.displayMetrics
    return minOf(m.widthPixels, m.heightPixels)
}

/** चारों तरफ़ से कटाई (प्रतिशत)। कम से कम 5% हिस्सा हमेशा बचता है। */
class Crop(val left: Int, val top: Int, val right: Int, val bottom: Int)

fun Extras.crop(): Crop {
    val left = int("cropL", 0).coerceIn(0, 95)
    val top = int("cropT", 0).coerceIn(0, 95)
    return Crop(
        left, top,
        int("cropR", 0).coerceIn(0, 95 - left),
        int("cropB", 50).coerceIn(0, 95 - top),
    )
}

@SuppressLint("SetJavaScriptEnabled")
fun sourceWebView(context: Context, prefs: Extras) = WebView(context).apply {
    settings.javaScriptEnabled = true
    settings.domStorageEnabled = true
    settings.mediaPlaybackRequiresUserGesture = false
    settings.allowFileAccess = false
    settings.allowContentAccess = false
    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
    webViewClient = object : WebViewClient() {
        override fun onPageFinished(view: WebView, url: String) {
            view.postDelayed({ view.scrollTo(prefs.int("webScrollX", 0), prefs.int("webScrollY", 0)) }, 800)
        }
    }
    setBackgroundColor(Color.TRANSPARENT)
}

/** सफ़ेद रंग को पारदर्शी करता है; strength ज़्यादा = हल्के रंग भी हटेंगे */
fun removeWhite(view: View, on: Boolean, strength: Int) {
    if (!on) {
        view.setBackgroundColor(Color.TRANSPARENT)
        view.setLayerType(View.LAYER_TYPE_NONE, null)
        return
    }
    val k = 8f
    val matrix = ColorMatrix(
        floatArrayOf(
            1f, 0f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f, 0f,
            0f, 0f, 1f, 0f, 0f,
            -k, -k, -k, 0f, k * (765 - strength),
        )
    )
    view.setBackgroundColor(Color.WHITE)
    view.setLayerType(View.LAYER_TYPE_HARDWARE, Paint().apply { colorFilter = ColorMatrixColorFilter(matrix) })
}

/** तैरती खिड़की: पेज का सिर्फ़ चुना हुआ हिस्सा। touch खिड़की को खिसकाने के लिए है, पेज को नहीं जाता। */
class CroppedSource(context: Context, private val prefs: Extras) : FrameLayout(context) {
    val web = sourceWebView(context, prefs)
    private val page = FrameLayout(context).apply { addView(web, LayoutParams(-1, -1)) }

    init {
        addView(page)
    }

    override fun onInterceptTouchEvent(event: MotionEvent) = true

    /** सेटिंग लगाता है और खिड़की की चौड़ाई, ऊँचाई लौटाता है */
    fun update(): Pair<Int, Int> {
        val size = pageSize(context)
        val crop = prefs.crop()
        val scale = prefs.int("webScale", 60) / 100f
        page.layoutParams = LayoutParams(size, size)
        page.pivotX = 0f
        page.pivotY = 0f
        page.scaleX = scale
        page.scaleY = scale
        page.translationX = -size * crop.left / 100f * scale
        page.translationY = -size * crop.top / 100f * scale
        removeWhite(page, prefs.bool("removeWhite", false), prefs.int("whiteStrength", 40))
        val width = (size * (100 - crop.left - crop.right) / 100f * scale).toInt()
        val height = (size * (100 - crop.top - crop.bottom) / 100f * scale).toInt()
        return maxOf(1, width) to maxOf(1, height)
    }
}
