package com.rajan03jha.rjgamer

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.view.MotionEvent
import android.view.View
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import kotlin.math.roundToInt

/** दो browser source: नाम से ही सेटिंग की key बनती है */
const val WEB_COUNTER = "web"
const val WEB_CHAT = "cw"

val WEB_STYLES = listOf("असली रंग", "एक रंग", "दो रंग ग्रेडिएंट", "आउटलाइन", "नियॉन चमक")

/** क्रोमा की + अक्षरों का स्टाइल (GPU पर) */
private const val LOOK_SHADER = """
uniform shader content;
uniform float keyOn;
uniform float3 keyColor;
uniform float tolerance;
uniform float soft;
uniform float style;
uniform float3 c1;
uniform float3 c2;
uniform float height;
uniform float radius;

half4 keyed(float2 p) {
    half4 c = content.eval(p);
    if (keyOn > 0.5 && c.a > 0.001) {
        float3 rgb = float3(c.rgb) / float(c.a);
        float d = distance(rgb, keyColor) / 1.732;
        c *= half(smoothstep(tolerance, tolerance + soft, d));
    }
    return c;
}

half4 main(float2 p) {
    half4 c = keyed(p);
    if (style < 0.5) return c;
    float3 tint = c1;
    if (style > 1.5 && style < 2.5) tint = mix(c1, c2, clamp(p.y / height, 0.0, 1.0));
    half4 fill = half4(half3(tint) * c.a, c.a);
    if (style < 2.5) return fill;
    float edge = 0.0;
    for (int i = 0; i < 12; i++) {
        float a = float(i) * 0.5236;
        float2 dir = float2(cos(a), sin(a)) * radius;
        float near = float(keyed(p + dir).a);
        if (style < 3.5) {
            edge = max(edge, near);
        } else {
            edge += (near + float(keyed(p + dir * 2.0).a) * 0.6) / 10.0;
        }
    }
    edge = clamp(edge, 0.0, 1.0);
    float3 around = style < 3.5 ? c2 : c1;
    return fill + half4(half3(around * edge), half(edge)) * (1.0 - fill.a);
}
"""

/** एक browser source की सेटिंग */
class WebLook(private val prefs: Extras, val id: String) {
    private val counter = id == WEB_COUNTER

    val rawUrl get() = prefs.str(if (counter) "url" else "chatUrl").trim()

    /** comments में YouTube लाइव का आम लिंक डालें तो chat वाला पेज खुले */
    val url: String
        get() = if (moved) prefs.str("${id}Open").ifEmpty { linkUrl } else linkUrl

    /** उंगली से पेज पर आगे गए या खिसकाया, वह इसी लिंक के लिए याद रहता है */
    private val moved get() = prefs.str("${id}OpenFor") == rawUrl
    val scrollX get() = if (moved) prefs.int("${id}Sx", 0) else 0
    val scrollY get() = if (moved) prefs.int("${id}Sy", 0) else 0

    fun savePlace(open: String, x: Int, y: Int) {
        prefs.set("${id}Open", open)
        prefs.set("${id}OpenFor", rawUrl)
        prefs.set("${id}Sx", x)
        prefs.set("${id}Sy", y)
    }

    fun forgetPlace() = prefs.set("${id}OpenFor", "")

    private val linkUrl: String
        get() {
            val value = rawUrl
            if (counter || !(value.contains("youtube.com") || value.contains("youtu.be")) ||
                value.contains("live_chat")
            ) return value
            val video = LiveChat.videoId(value) ?: return value
            return "https://www.youtube.com/live_chat?is_popout=1&v=$video"
        }

    val widthPercent get() = prefs.int("${id}Width", if (counter) 60 else 80)
    val heightPercent get() = prefs.int("${id}Height", if (counter) 30 else 60)
    val zoom get() = prefs.int("${id}Zoom", 100)
    val left get() = prefs.float("${id}L", 0f)
    val top get() = prefs.float("${id}T", 0f)
    val right get() = prefs.float("${id}R", 1f)
    val bottom get() = prefs.float("${id}B", 1f)
    val keyOn get() = prefs.bool("${id}Key", false)
    val keyColor get() = prefs.int("${id}KeyColor", Color.GREEN)
    val tolerance get() = prefs.int("${id}Tol", 25)
    val soft get() = prefs.int("${id}Soft", 8)
    val style get() = prefs.int("${id}Style", 0)
    val color1 get() = prefs.int("${id}C1", 0xFFFF2D55.toInt())
    val color2 get() = prefs.int("${id}C2", 0xFFFFD60A.toInt())
    val thickness get() = prefs.int("${id}Thick", 4)

    fun saveCrop(l: Float, t: Float, r: Float, b: Float) {
        prefs.set("${id}L", l)
        prefs.set("${id}T", t)
        prefs.set("${id}R", r)
        prefs.set("${id}B", b)
    }
}

/** वेब पेज का चुना हुआ हिस्सा, क्रोमा की और स्टाइल के साथ */
@SuppressLint("SetJavaScriptEnabled", "ViewConstructor")
class WebSourceView(context: Context) : FrameLayout(context) {
    private val web = WebView(context).apply {
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.mediaPlaybackRequiresUserGesture = false
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        webViewClient = object : WebViewClient() {
            // ऐप खोलने वाले लिंक (intent:, market:) पर पेज न बिगड़े
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) =
                request.url.scheme != "https" && request.url.scheme != "http"

            override fun onPageFinished(view: WebView, url: String) = restoreScroll()
        }
        setBackgroundColor(Color.TRANSPARENT)
        isVerticalScrollBarEnabled = false
        isHorizontalScrollBarEnabled = false
        pivotX = 0f
        pivotY = 0f
    }
    private val mobileAgent = web.settings.userAgentString
    private val shader by lazy { RuntimeShader(LOOK_SHADER) }
    private var loaded = ""
    private var wantX = 0
    private var wantY = 0

    /** true: उंगली सीधे पेज पर (खिसकाना, टैप करना) */
    var browse = false

    /** पेज की चीज़ें देर से आती हैं, इसलिए कुछ बार */
    private fun restoreScroll() {
        for (wait in longArrayOf(100, 800, 2500)) {
            web.postDelayed({ if (!browse) web.scrollTo(wantX, wantY) }, wait)
        }
    }

    /** अभी जो पेज और जगह दिख रही है उसे याद रखें */
    fun keepPlace(look: WebLook) {
        val open = web.url?.takeIf { it.startsWith("https://") } ?: return
        look.savePlace(open, web.scrollX, web.scrollY)
        loaded = open
        wantX = web.scrollX
        wantY = web.scrollY
    }

    fun openAgain() {
        loaded = ""
    }

    init {
        addView(web, LayoutParams(1, 1))
    }

    /** touch पेज को नहीं, खिसकाने वाले को मिले */
    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (!browse) return true
        // बाहर वाली स्क्रीन scroll न हो, उंगली पेज को मिले
        parent?.requestDisallowInterceptTouchEvent(true)
        return false
    }

    /**
     * full = true: पूरा पेज बिना क्रॉप और बिना असर (एडिटर के लिए)।
     * लौटाता है दिखने वाले हिस्से की चौड़ाई और ऊँचाई।
     */
    fun show(look: WebLook, shortSide: Int, scale: Float, full: Boolean = false): Pair<Int, Int> {
        val pageWidth = shortSide * look.widthPercent / 100
        val pageHeight = shortSide * look.heightPercent / 100
        val l = if (full) 0f else look.left
        val t = if (full) 0f else look.top
        val r = if (full) 1f else look.right
        val b = if (full) 1f else look.bottom

        val url = look.url
        val scrolled = wantX != look.scrollX || wantY != look.scrollY
        wantX = look.scrollX
        wantY = look.scrollY
        if (scrolled && url == loaded) restoreScroll()
        if (url != loaded && url.startsWith("https://")) {
            loaded = url
            // YouTube chat का पेज कंप्यूटर वाले ब्राउज़र को ही ठीक खुलता है
            web.settings.userAgentString = if (url.contains("youtube.com/live_chat")) DESKTOP_AGENT else mobileAgent
            web.loadUrl(url)
        }

        val size = web.layoutParams
        if (size.width != pageWidth || size.height != pageHeight) {
            size.width = pageWidth
            size.height = pageHeight
            web.layoutParams = size
        }
        web.scaleX = scale
        web.scaleY = scale
        web.translationX = -l * pageWidth * scale
        web.translationY = -t * pageHeight * scale

        val width = (pageWidth * (r - l) * scale).roundToInt().coerceAtLeast(1)
        val height = (pageHeight * (b - t) * scale).roundToInt().coerceAtLeast(1)
        if (full || (!look.keyOn && look.style == 0)) {
            setRenderEffect(null)
        } else {
            shader.setFloatUniform("keyOn", if (look.keyOn) 1f else 0f)
            color("keyColor", look.keyColor)
            shader.setFloatUniform("tolerance", look.tolerance / 100f)
            shader.setFloatUniform("soft", look.soft / 100f + 0.001f)
            shader.setFloatUniform("style", look.style.toFloat())
            color("c1", look.color1)
            color("c2", look.color2)
            shader.setFloatUniform("height", height.toFloat())
            shader.setFloatUniform("radius", look.thickness * resources.displayMetrics.density * 0.6f)
            setRenderEffect(RenderEffect.createRuntimeShaderEffect(shader, "content"))
        }
        return width to height
    }

    private fun color(name: String, value: Int) = shader.setFloatUniform(
        name, Color.red(value) / 255f, Color.green(value) / 255f, Color.blue(value) / 255f,
    )

    fun reload() = web.reload()

    fun destroy() {
        (web.parent as? android.view.ViewGroup)?.removeView(web)
        web.destroy()
    }

    private companion object {
        const val DESKTOP_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36"
    }
}
