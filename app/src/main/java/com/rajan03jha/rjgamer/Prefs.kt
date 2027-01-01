package com.rajan03jha.rjgamer

import android.content.Context
import org.json.JSONObject
import java.security.SecureRandom

/** सारी सेटिंग सिर्फ़ इसी फ़ोन में रहती है। All settings stay on this phone. */
class Prefs(context: Context) {
    private val p = context.getSharedPreferences("rj", Context.MODE_PRIVATE)

    /** लिंक की गुप्त चाबी / secret key in the viewer link */
    val key: String
        get() = p.getString("key", null) ?: newKey()

    fun newKey(): String {
        val chars = "abcdefghjkmnpqrstuvwxyz23456789"
        val r = SecureRandom()
        val k = (1..8).map { chars[r.nextInt(chars.length)] }.joinToString("")
        p.edit().putString("key", k).apply()
        return k
    }

    var quality: Int
        get() = p.getInt("quality", 0)
        set(v) = p.edit().putInt("quality", v).apply()

    var camera: Boolean
        get() = p.getBoolean("camera", true)
        set(v) = p.edit().putBoolean("camera", v).apply()

    var cameraLocked: Boolean
        get() = p.getBoolean("cameraLocked", false)
        set(v) = p.edit().putBoolean("cameraLocked", v).apply()

    /** तैरते कैमरे की जगह (0..1), सीधे और आड़े की अलग-अलग */
    fun bubblePosition(landscape: Boolean): Pair<Float, Float> {
        val key = if (landscape) "Land" else "Port"
        return p.getFloat("bubbleX$key", 0.05f) to p.getFloat("bubbleY$key", 0.08f)
    }

    fun saveBubblePosition(landscape: Boolean, x: Float, y: Float) {
        val key = if (landscape) "Land" else "Port"
        p.edit().putFloat("bubbleX$key", x).putFloat("bubbleY$key", y).apply()
    }

    // ---- बड़ा कैमरा ----
    var big: Boolean
        get() = p.getBoolean("big", false)
        set(v) = p.edit().putBoolean("big", v).apply()

    var bigFit: Boolean
        get() = p.getBoolean("bigFit", true)
        set(v) = p.edit().putBoolean("bigFit", v).apply()

    var bigShape: String
        get() = p.getString("bigShape", "rectangle")!!
        set(v) = p.edit().putString("bigShape", v).apply()

    var bigBack: Long
        get() = p.getLong("bigBack", 0L)
        set(v) = p.edit().putLong("bigBack", v).apply()

    var bigLogo: Long
        get() = p.getLong("bigLogo", 0L)
        set(v) = p.edit().putLong("bigLogo", v).apply()

    var bigLogoCorner: Int
        get() = p.getInt("bigLogoCorner", 1)
        set(v) = p.edit().putInt("bigLogoCorner", v).apply()

    var bigLogoSize: Int
        get() = p.getInt("bigLogoSize", 25)
        set(v) = p.edit().putInt("bigLogoSize", v).apply()

    private fun side(landscape: Boolean) = if (landscape) "Land" else "Port"

    /** चौड़ाई, ऊँचाई: स्क्रीन का हिस्सा (1 = पूरी) */
    fun bigSize(landscape: Boolean): Pair<Float, Float> {
        val key = side(landscape)
        return p.getFloat("bigW$key", if (landscape) 0.5f else 0.9f) to
            p.getFloat("bigH$key", if (landscape) 0.9f else 0.6f)
    }

    fun saveBigSize(landscape: Boolean, w: Float, h: Float) {
        val key = side(landscape)
        p.edit().putFloat("bigW$key", w).putFloat("bigH$key", h).apply()
    }

    fun resetBigSize(landscape: Boolean) {
        val key = side(landscape)
        p.edit().remove("bigW$key").remove("bigH$key").apply()
    }

    fun bigPosition(landscape: Boolean): Pair<Float, Float> {
        val key = side(landscape)
        return p.getFloat("bigX$key", 0.5f) to p.getFloat("bigY$key", 0.5f)
    }

    fun saveBigPosition(landscape: Boolean, x: Float, y: Float) {
        val key = side(landscape)
        p.edit().putFloat("bigX$key", x).putFloat("bigY$key", y).apply()
    }

    /** OBS वाली स्क्रीन पर बड़े कैमरे की जगह और साइज़ */
    fun bigViewer(): JSONObject = JSONObject()
        .put("shape", bigShape)
        .put("x", p.getFloat("bigObsX", 0.5f).toDouble()).put("y", p.getFloat("bigObsY", 0.5f).toDouble())
        .put("size", p.getFloat("bigObsSize", 1f).toDouble())
        .put("back", bigBack).put("logo", bigLogo).put("corner", bigLogoCorner).put("logoSize", bigLogoSize)

    /** लैपटॉप से खिसकाने / साइज़ बदलने पर */
    fun saveBigViewer(o: JSONObject) {
        fun num(name: String, def: Float, min: Float) =
            o.optDouble(name, def.toDouble()).toFloat().let { if (it.isNaN()) def else it.coerceIn(min, 1f) }
        val edit = p.edit()
            .putFloat("bigObsX", num("x", 0.5f, 0f)).putFloat("bigObsY", num("y", 0.5f, 0f))
            .putFloat("bigObsSize", num("size", 1f, 0.2f))
        o.optString("shape").takeIf { it in FaceLayout.SHAPES }?.let { edit.putString("bigShape", it) }
        edit.apply()
    }

    var gameAudio: Boolean
        get() = p.getBoolean("gameAudio", true)
        set(v) = p.edit().putBoolean("gameAudio", v).apply()

    var layout: FaceLayout
        get() = FaceLayout.fromJson(JSONObject(p.getString("layout", "{}")!!))
        set(v) = p.edit().putString("layout", v.toJson().toString()).apply()
}

/** फेस कैम का डिब्बा। x, y = बीच का बिंदु (0..1), size = स्क्रीन की ऊँचाई का हिस्सा */
data class FaceLayout(
    val shape: String = "circle",
    val x: Float = 0.86f,
    val y: Float = 0.76f,
    val size: Float = 0.32f,
    val mirror: Boolean = true,
    val visible: Boolean = true,
    val frame: Long = 0,            // अपलोड किए डिज़ाइन का version, 0 = कोई नहीं
    val frameScale: Float = 1.2f,   // डिज़ाइन कैमरे से कितना बड़ा
    val frameOnTop: Boolean = true, // बीच पारदर्शी हो तो ऊपर, वरना पीछे
) {
    fun toJson(): JSONObject = JSONObject()
        .put("shape", shape).put("x", x.toDouble()).put("y", y.toDouble())
        .put("size", size.toDouble()).put("mirror", mirror).put("visible", visible)
        .put("frame", frame).put("frameScale", frameScale.toDouble()).put("frameOnTop", frameOnTop)

    companion object {
        val SHAPES = listOf("circle", "square", "rounded", "rectangle", "triangle", "hexagon")

        fun fromJson(o: JSONObject): FaceLayout {
            val d = FaceLayout()
            fun num(name: String, def: Float, min: Float, max: Float): Float {
                val v = o.optDouble(name, def.toDouble()).toFloat()
                return if (v.isNaN()) def else v.coerceIn(min, max)
            }
            return FaceLayout(
                shape = o.optString("shape", d.shape).takeIf { it in SHAPES } ?: d.shape,
                x = num("x", d.x, 0f, 1f),
                y = num("y", d.y, 0f, 1f),
                size = num("size", d.size, 0.1f, 0.9f),
                mirror = o.optBoolean("mirror", d.mirror),
                visible = o.optBoolean("visible", d.visible),
                frame = o.optLong("frame", 0),
                frameScale = num("frameScale", d.frameScale, 1f, 1.8f),
                frameOnTop = o.optBoolean("frameOnTop", d.frameOnTop),
            )
        }
    }
}

/** long side, fps, video bitrate (bps) */
data class Quality(val label: String, val longSide: Int, val fps: Int, val bitrate: Int)

val QUALITIES = listOf(
    Quality("720p 30fps (सबसे स्मूथ, कम गर्म)", 1280, 30, 5_000_000),
    Quality("720p 60fps", 1280, 60, 8_000_000),
    Quality("1080p 30fps", 1920, 30, 9_000_000),
    Quality("1080p 60fps (तेज़ फ़ोन के लिए)", 1920, 60, 14_000_000),
)
