package com.rajan03jha.rjgamer

import android.content.Context
import android.graphics.Color
import java.io.File

/** बैनर की सेटिंग। slot 0 = ऊपर वाला, slot 1 = नीचे वाला */
class BannerPrefs(private val context: Context) {
    val store = context.getSharedPreferences("banner", Context.MODE_PRIVATE)

    var locked: Boolean
        get() = store.getBoolean("locked", false)
        set(v) = store.edit().putBoolean("locked", v).apply()

    fun on(slot: Int) = store.getBoolean("on$slot", slot == 0)
    fun text(slot: Int) = store.getString("text$slot", null) ?: DEFAULT_TEXT[slot]
    fun background(slot: Int) = store.getInt("bg$slot", 0)
    fun textColor(slot: Int) = store.getInt("fg$slot", 0)
    fun textSize(slot: Int) = store.getInt("size$slot", 18)
    /** फ़ोन की छोटी भुजा का कितना प्रतिशत चौड़ा */
    fun width(slot: Int) = store.getInt("width$slot", 90)
    /** 0 = लिखावट, 1 = अपलोड की हुई फ़ोटो / GIF / वीडियो */
    fun mode(slot: Int) = store.getInt("mode$slot", 0)
    fun image(slot: Int) = store.getLong("image$slot", 0L)
    fun imageFile(slot: Int) = File(context.filesDir, "banner$slot.png")
    fun video(slot: Int) = store.getBoolean("video$slot", false)

    fun set(key: String, value: Boolean) = store.edit().putBoolean(key, value).apply()
    fun set(key: String, value: Int) = store.edit().putInt(key, value).apply()
    fun set(key: String, value: Long) = store.edit().putLong(key, value).apply()
    fun set(key: String, value: String) = store.edit().putString(key, value).apply()

    /**
     * जगह 0..1 में, सीधे (port) और आड़े (land) की अलग-अलग।
     * 0 = बाएँ/ऊपर किनारा, 1 = दाएँ/नीचे किनारा, इसलिए बैनर कभी स्क्रीन से बाहर नहीं जाता।
     */
    fun position(slot: Int, landscape: Boolean): Pair<Float, Float> {
        val key = key(slot, landscape)
        return store.getFloat("x$key", 0.5f) to store.getFloat("y$key", if (slot == 0) 0.04f else 0.96f)
    }

    fun savePosition(slot: Int, landscape: Boolean, x: Float, y: Float) {
        val key = key(slot, landscape)
        store.edit().putFloat("x$key", x).putFloat("y$key", y).apply()
    }

    fun resetPositions() {
        val edit = store.edit()
        for (slot in 0..1) for (landscape in listOf(false, true)) {
            edit.remove("x${key(slot, landscape)}").remove("y${key(slot, landscape)}")
        }
        edit.apply()
    }

    private fun key(slot: Int, landscape: Boolean) = "$slot${if (landscape) "land" else "port"}"

    companion object {
        const val BLACK = 0
        const val WHITE = 6
        val DEFAULT_TEXT = listOf("🔴 LIVE • RJ Gamer", "👍 Like • Share • Subscribe")
        val BACKGROUND_NAMES = listOf("काला", "लाल", "नारंगी", "हरा", "नीला", "बैंगनी", "सफ़ेद", "बिना रंग (पारदर्शी)")
        val BACKGROUNDS = listOf(
            0xE6101426.toInt(), 0xFFD32F2F.toInt(), 0xFFFF7A18.toInt(), 0xFF1F9D55.toInt(),
            0xFF1565C0.toInt(), 0xFF6A1B9A.toInt(), Color.WHITE, Color.TRANSPARENT,
        )
        val TEXT_NAMES = listOf("सफ़ेद", "काला", "पीला", "लाल", "हरा", "आसमानी")
        val TEXT_COLORS = listOf(
            Color.WHITE, Color.BLACK, 0xFFFFEB3B.toInt(), 0xFFFF3D3D.toInt(), 0xFF4CE07A.toInt(), 0xFF4FD8FF.toInt(),
        )
    }
}
