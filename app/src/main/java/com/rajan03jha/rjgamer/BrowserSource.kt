package com.rajan03jha.rjgamer

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.TextView

/** पेज इतने ही चौकोर आकार में खुलता है, ताकि सेटिंग और तैरती खिड़की में crop एक जैसा बैठे */
fun pageSize(context: Context): Int {
    val m = context.resources.displayMetrics
    return minOf(m.widthPixels, m.heightPixels)
}

/** चारों तरफ़ से कटाई (प्रतिशत)। कम से कम 5% हिस्सा हमेशा बचता है। */
class Crop(val left: Int, val top: Int, val right: Int, val bottom: Int)

const val CHAT = "cc_"

/** बिना API वाला comments पेज; API key न हो तो यही चलता है */
val Extras.chatWeb get() = bool("chatWeb", str("apiKey").isBlank())

/** YouTube का अपना popout chat पेज; लिंक सही न हो तो null */
fun Extras.chatUrl(): String? =
    LiveChat.videoId(str("video"))?.let { "https://www.youtube.com/live_chat?is_popout=1&v=$it" }

fun Extras.sourceUrl(pre: String) = if (pre == CHAT) chatUrl().orEmpty() else str("url").trim()

fun Extras.crop(pre: String = ""): Crop {
    val left = int("${pre}cropL", 0).coerceIn(0, 95)
    val top = int("${pre}cropT", 0).coerceIn(0, 95)
    return Crop(
        left, top,
        int("${pre}cropR", 0).coerceIn(0, 95 - left),
        int("${pre}cropB", if (pre == CHAT) 0 else 50).coerceIn(0, 95 - top),
    )
}

@SuppressLint("SetJavaScriptEnabled")
fun sourceWebView(context: Context, prefs: Extras, pre: String = "") = WebView(context).apply {
    settings.javaScriptEnabled = true
    settings.domStorageEnabled = true
    settings.mediaPlaybackRequiresUserGesture = false
    settings.allowFileAccess = false
    settings.allowContentAccess = false
    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
    if (pre == CHAT) {
        // popout chat कंप्यूटर वाले पेज पर ही खुलता है, जैसा OBS में
        settings.userAgentString =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0 Safari/537.36"
    }
    webViewClient = object : WebViewClient() {
        override fun onPageFinished(view: WebView, url: String) {
            applyFont(view, prefs, pre)
            view.postDelayed({ view.scrollTo(prefs.int("${pre}webScrollX", 0), prefs.int("${pre}webScrollY", 0)) }, 800)
        }
    }
    setBackgroundColor(Color.TRANSPARENT)
}

/** एक साथ इतने रंग हटाए जा सकते हैं */
const val MAX_KEYS = 4

/** हटाने वाले रंग (RGB)। पुराना "सफ़ेद हटाएँ" switch चालू था तो सफ़ेद। */
fun Extras.keyColors(pre: String = ""): List<Int> {
    val saved = str("${pre}keyColors", if (pre.isEmpty() && bool("removeWhite", false)) "FFFFFF" else "")
    return saved.split(',').mapNotNull { it.toIntOrNull(16) }.take(MAX_KEYS)
}

fun Extras.setKeyColors(colors: List<Int>, pre: String = "") =
    set("${pre}keyColors", colors.takeLast(MAX_KEYS).joinToString(",") { String.format("%06X", it and 0xFFFFFF) })

/** चुने हुए रंग के पास वाले pixel पारदर्शी; चाहें तो बचे अक्षर नए रंग में */
private const val KEY_SHADER = """
uniform shader content;
uniform float3 k0;
uniform float3 k1;
uniform float3 k2;
uniform float3 k3;
uniform float3 ink;
uniform float useInk;
uniform float tolerance;

half4 main(float2 p) {
    half4 c = content.eval(p);
    if (c.a <= 0.0) { return c; }
    float3 rgb = float3(c.rgb) / float(c.a);
    float d = min(min(distance(rgb, k0), distance(rgb, k1)), min(distance(rgb, k2), distance(rgb, k3)));
    float a = smoothstep(tolerance, tolerance + 0.08, d) * float(c.a);
    float3 o = mix(rgb, ink, useInk);
    return half4(half3(o * a), half(a));
}
"""

fun applyKey(view: View, prefs: Extras, pre: String = "") {
    val colors = prefs.keyColors(pre)
    if (colors.isEmpty()) {
        view.setRenderEffect(null)
        return
    }
    val shader = RuntimeShader(KEY_SHADER)
    for (i in 0 until MAX_KEYS) {
        val c = colors.getOrNull(i)
        // खाली जगह पर ऐसा "रंग" जो किसी pixel से मेल न खाए
        if (c == null) shader.setFloatUniform("k$i", 10f, 10f, 10f)
        else shader.setFloatUniform("k$i", Color.red(c) / 255f, Color.green(c) / 255f, Color.blue(c) / 255f)
    }
    val ink = INK_COLORS[prefs.int("${pre}inkColor", 0).coerceIn(0, INK_COLORS.lastIndex)]
    val color = ink ?: Color.BLACK
    shader.setFloatUniform("ink", Color.red(color) / 255f, Color.green(color) / 255f, Color.blue(color) / 255f)
    shader.setFloatUniform("useInk", if (ink == null) 0f else 1f)
    shader.setFloatUniform("tolerance", prefs.int("${pre}keyStrength", 30) / 100f)
    view.setRenderEffect(RenderEffect.createRuntimeShaderEffect(shader, "content"))
}

/** हटाने के बाद बचे अक्षरों का रंग; null = जैसा पेज पर है */
val INK_NAMES = listOf("असली रंग", "सफ़ेद", "पीला", "लाल", "हरा", "आसमानी", "गुलाबी", "काला")
val INK_COLORS: List<Int?> = listOf(
    null, Color.WHITE, 0xFFFFD60A.toInt(), 0xFFFF2D55.toInt(), 0xFF39E75F.toInt(),
    0xFF35D0FF.toInt(), 0xFFFF5CD6.toInt(), Color.BLACK,
)

val PAGE_FONT_NAMES = listOf("असली font", "मोटा", "Serif", "Digital", "पतला लंबा", "हाथ की लिखावट", "Casual")
private val PAGE_FONTS = listOf("", "sans-serif-black", "serif", "monospace", "sans-serif-condensed", "cursive", "casual")

/** पेज की लिखावट का font बदलें (तस्वीर में बने अंक नहीं बदलते) */
fun applyFont(web: WebView, prefs: Extras, pre: String = "") {
    val font = PAGE_FONTS[prefs.int("${pre}pageFont", 0).coerceIn(0, PAGE_FONTS.lastIndex)]
    val css = if (font.isEmpty()) "" else "*{font-family:$font !important;font-weight:900 !important}"
    web.evaluateJavascript(
        "(function(){var s=document.getElementById('rj-font');" +
            "if(!s){s=document.createElement('style');s.id='rj-font';document.documentElement.appendChild(s)}" +
            "s.textContent='$css'})()",
        null,
    )
}

/** तैरती खिड़की: पेज का सिर्फ़ चुना हुआ हिस्सा। touch खिड़की को खिसकाने के लिए है, पेज को नहीं जाता। */
class CroppedSource(context: Context, private val prefs: Extras, private val pre: String = "") : FrameLayout(context) {
    val web = sourceWebView(context, prefs, pre)
    private val page = FrameLayout(context).apply { addView(web, LayoutParams(-1, -1)) }

    /** कोना खींचकर साइज़; लॉक होने पर छुपा रहता है */
    private val handle = TextView(context).apply {
        text = "◢"
        textSize = 20f
        setTextColor(0xFFFF7A18.toInt())
        setShadowLayer(6f, 0f, 0f, Color.BLACK)
        setPadding(20, 20, 4, 0)
    }

    init {
        addView(page)
        addView(handle, LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.END))
        resizeByHand()
    }

    /** कोने वाली जगह का touch साइज़ के लिए, बाकी खिसकाने के लिए */
    override fun onInterceptTouchEvent(event: MotionEvent) =
        !(handle.visibility == View.VISIBLE && event.x >= handle.left && event.y >= handle.top)

    @SuppressLint("ClickableViewAccessibility")
    private fun resizeByHand() {
        var startX = 0f
        var startScale = 0
        var startWidth = 1
        handle.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = e.rawX
                    startScale = prefs.int("${pre}webScale", 60)
                    startWidth = maxOf(1, width)
                }
                MotionEvent.ACTION_MOVE -> {
                    val scale = (startScale * (startWidth + e.rawX - startX) / startWidth).toInt().coerceIn(20, 200)
                    if (scale != prefs.int("${pre}webScale", 60)) prefs.set("${pre}webScale", scale)
                }
            }
            true
        }
    }

    /** सेटिंग लगाता है और खिड़की की चौड़ाई, ऊँचाई लौटाता है */
    fun update(): Pair<Int, Int> {
        val lock = if (pre == CHAT) "chatLocked" else "locked"
        handle.visibility = if (prefs.bool(lock, false)) View.GONE else View.VISIBLE
        val size = pageSize(context)
        val crop = prefs.crop(pre)
        val scale = prefs.int("${pre}webScale", 60) / 100f
        page.layoutParams = LayoutParams(size, size)
        page.pivotX = 0f
        page.pivotY = 0f
        page.scaleX = scale
        page.scaleY = scale
        page.translationX = -size * crop.left / 100f * scale
        page.translationY = -size * crop.top / 100f * scale
        applyKey(page, prefs, pre)
        val width = (size * (100 - crop.left - crop.right) / 100f * scale).toInt()
        val height = (size * (100 - crop.top - crop.bottom) / 100f * scale).toInt()
        return maxOf(1, width) to maxOf(1, height)
    }
}
