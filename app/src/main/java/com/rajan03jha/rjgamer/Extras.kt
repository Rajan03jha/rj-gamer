package com.rajan03jha.rjgamer

import android.content.Context
import android.graphics.Color
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.NumberFormat
import java.util.Locale

/** वेटिंग स्क्रीन का एक टेम्पलेट */
class WaitTemplate(
    val name: String, val emoji: String, val title: String, val subtitle: String,
    val from: Int, val to: Int,
)

val WAIT_TEMPLATES = listOf(
    WaitTemplate("🎮 गेमिंग ब्रेक", "🎮", "PLEASE WAIT", "अगला मैच जल्द शुरू होगा • Next match soon", 0xFF1A0B3B.toInt(), 0xFF6A1B9A.toInt()),
    WaitTemplate("💬 बातचीत चल रही है", "💬", "बातचीत चल रही है", "Discussion in progress • थोड़ा इंतज़ार करें", 0xFF062A3F.toInt(), 0xFF0F7C90.toInt()),
    WaitTemplate("📞 फ़ोन कॉल", "📞", "ON A CALL", "फ़ोन पर हूँ, अभी वापस आता हूँ • Be right back", 0xFF3B0A14.toInt(), 0xFFC2334D.toInt()),
    WaitTemplate("☕ छोटा ब्रेक", "☕", "SHORT BREAK", "थोड़ी देर में वापस • Back in a few minutes", 0xFF2B1605.toInt(), 0xFFB5651D.toInt()),
    WaitTemplate("⏳ लाइव शुरू होने वाला है", "⏳", "STARTING SOON", "जुड़े रहिए • Stay tuned", 0xFF07210F.toInt(), 0xFF1F9D55.toInt()),
)

val COUNTER_STYLES = listOf("सादा", "नियॉन चमक", "दो रंग ग्रेडिएंट", "आउटलाइन", "3D")
val COUNTER_FONTS = listOf("मोटा", "Serif", "Digital (monospace)", "पतला लंबा (condensed)")
val COUNTER_BACKGROUNDS = listOf("काला डिब्बा", "सफ़ेद डिब्बा", "बिना डिब्बा")
val COUNTER_FORMATS = listOf("1,23,456 (भारतीय)", "123,456", "123K (छोटा)")
val COUNTER_SOURCES = listOf("YouTube से लाइव (API key)", "Browser source लिंक (widget)", "हाथ से नंबर लिखें")

/** टाइम के ऊपर की लिखावट; पहला खाली (सिर्फ़ टाइम), आखिरी आपकी अपनी */
val TIMER_HEADINGS = listOf(
    "", "LOADING… COMING SOON", "COMING SOON", "LOADING…", "PROCESSING…",
    "LIVE STARTING SOON", "REACTION STARTING IN", "STAY TUNED",
)
val TIMER_STYLES = listOf("सिर्फ़ टाइम") + TIMER_HEADINGS.drop(1) + "अपनी लिखावट (नीचे लिखें)"

val TIMER_COLOR_NAMES = listOf("सफ़ेद", "पीला", "लाल", "आसमानी", "गुलाबी")
val TIMER_COLORS = listOf(0xFFFFFFFF, 0xFFFFD60A, 0xFFFF2D55, 0xFF35D0FF, 0xFFFF5CD6).map { it.toInt() }
val TIMER_BACKGROUNDS = listOf("काला डिब्बा", "हरा (green screen)", "बिना डिब्बा")

const val SOURCE_YOUTUBE = 0
const val SOURCE_BROWSER = 1
const val SOURCE_MANUAL = 2

/** काउंटर और वेटिंग स्क्रीन की सेटिंग, सिर्फ़ फ़ोन में */
class Extras(context: Context) {
    val store = context.getSharedPreferences("extras", Context.MODE_PRIVATE)

    fun int(key: String, default: Int) = store.getInt(key, default)
    fun bool(key: String, default: Boolean) = store.getBoolean(key, default)
    fun str(key: String, default: String = "") = store.getString(key, default) ?: default
    fun float(key: String, default: Float) = store.getFloat(key, default)
    fun set(key: String, value: Int) = store.edit().putInt(key, value).apply()
    fun set(key: String, value: Boolean) = store.edit().putBoolean(key, value).apply()
    fun set(key: String, value: String) = store.edit().putString(key, value).apply()
    fun set(key: String, value: Float) = store.edit().putFloat(key, value).apply()

    val counterOn get() = bool("counterOn", true)
    val source get() = int("source", SOURCE_YOUTUBE)
    val label get() = str("label", "SUBSCRIBERS")
    val style get() = int("style", 1)
    val font get() = int("font", 0)
    val background get() = int("background", 0)
    val color1 get() = int("color1", 0xFFFF2D55.toInt())
    val color2 get() = int("color2", 0xFFFFD60A.toInt())
    /** नंबर की ऊँचाई, स्क्रीन की छोटी भुजा का प्रतिशत */
    val size get() = int("size", 9)
    val waiting get() = bool("waiting", false)
    val template get() = int("template", 0).coerceIn(0, WAIT_TEMPLATES.lastIndex)
    val muteOnWait get() = bool("muteOnWait", true)

    val timerOn get() = bool("timerOn", false)
    val timerStyle get() = int("timerStyle", 1).coerceIn(0, TIMER_STYLES.lastIndex)
    val timerHeading get() = TIMER_HEADINGS.getOrNull(timerStyle) ?: str("timerCustom").trim()
    val timerColor get() = TIMER_COLORS.getOrElse(int("timerColor", 0)) { Color.WHITE }
    val timerBack get() = int("timerBack", 0)
    val timerGlow get() = bool("timerGlow", false)
    /** टाइमर और ब्राउज़र का बॉक्स, स्क्रीन का हिस्सा (0..1); सीधे और आड़े का अलग */
    fun boxWidth(key: String) = float("timerW$key", if (key == "Land") 0.45f else 0.8f)
    fun boxHeight(key: String) = float("timerH$key", if (key == "Land") 0.4f else 0.22f)
    /** लाइव आने का समय (epoch millis) */
    val timerEnd get() = str("timerEnd").toLongOrNull() ?: 0L
    fun timerLeft() = (timerEnd - System.currentTimeMillis()).coerceAtLeast(0L)

    fun timerText(): String {
        val s = (timerLeft() + 999) / 1000
        return if (s >= 3600) String.format(Locale.US, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
        else String.format(Locale.US, "%02d:%02d", s / 60, s % 60)
    }

    fun waitTitle(i: Int) = str("title$i", WAIT_TEMPLATES[i].title)
    fun waitSubtitle(i: Int) = str("sub$i", WAIT_TEMPLATES[i].subtitle)

    /** स्क्रीन पर दिखने वाला नंबर; पता न हो तो — */
    fun countText(): String {
        val raw = if (source == SOURCE_MANUAL) str("manual") else str("count")
        val n = raw.filter { it.isDigit() }.toLongOrNull() ?: return "—"
        return when (int("format", 0)) {
            2 -> when {
                n >= 1_000_000 -> short(n / 1_000_000.0) + "M"
                n >= 1_000 -> short(n / 1_000.0) + "K"
                else -> n.toString()
            }
            1 -> NumberFormat.getIntegerInstance(Locale.US).format(n)
            else -> indian(n)
        }
    }

    private fun short(v: Double) = String.format(Locale.US, "%.2f", v).trimEnd('0').trimEnd('.')

    private fun indian(n: Long): String {
        val s = n.toString()
        if (s.length <= 3) return s
        val head = s.dropLast(3).reversed().chunked(2).joinToString(",").reversed()
        return "$head,${s.takeLast(3)}"
    }

    /** OBS वाली स्क्रीन को भेजने के लिए */
    fun viewerState(running: Boolean, screenWidth: Int, screenHeight: Int): JSONObject {
        val json = JSONObject()
        val landscape = screenWidth > screenHeight
        val key = if (landscape) "Land" else "Port"
        if (running && counterOn && source != SOURCE_BROWSER) {
            json.put("counter", JSONObject()
                .put("text", countText()).put("label", label).put("style", style).put("font", font)
                .put("background", background).put("c1", hex(color1)).put("c2", hex(color2)).put("size", size)
                .put("x", float("counterX$key", 0.5f).toDouble()).put("y", float("counterY$key", 0.12f).toDouble()))
        }
        if (running && timerOn) {
            // बचा हुआ समय भेजते हैं, ताकि लैपटॉप की घड़ी अलग हो तो भी सही चले
            json.put("timer", JSONObject()
                .put("left", timerLeft()).put("head", timerHeading).put("w", boxWidth(key).toDouble()).put("h", boxHeight(key).toDouble())
                .put("color", hex(timerColor)).put("bg", timerBack).put("glow", timerGlow)
                .put("x", float("timerX$key", 0.5f).toDouble()).put("y", float("timerY$key", 0.3f).toDouble()))
        }
        if (running && waiting) {
            val t = WAIT_TEMPLATES[template]
            json.put("wait", JSONObject()
                .put("emoji", t.emoji).put("title", waitTitle(template)).put("sub", waitSubtitle(template))
                .put("from", hex(t.from)).put("to", hex(t.to)))
        }
        return json
    }

    private fun hex(color: Int) = String.format("#%06X", color and 0xFFFFFF)
}

/** YouTube Data API से subscriber count। key header में जाती है, लिंक में नहीं। */
object YouTube {
    fun fetch(channel: String, key: String): Result<String> = runCatching {
        var name = channel.trim().substringBefore('?').trimEnd('/')
        if (name.contains("youtube.com/")) name = name.substringAfter("youtube.com/").removePrefix("channel/").substringBefore('/')
        require(name.isNotEmpty() && key.isNotBlank()) { "चैनल और API key दोनों भरें" }
        val query = if (name.startsWith("UC") && name.length == 24) "id=$name"
        else "forHandle=" + URLEncoder.encode(if (name.startsWith("@")) name else "@$name", "UTF-8")
        val link = URL("https://www.googleapis.com/youtube/v3/channels?part=statistics&$query")
        val c = link.openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10_000
            c.readTimeout = 10_000
            c.setRequestProperty("X-goog-api-key", key.trim())
            if (c.responseCode != 200) {
                val body = c.errorStream?.bufferedReader()?.readText().orEmpty()
                val reason = runCatching { JSONObject(body).getJSONObject("error").getString("message") }
                    .getOrDefault("HTTP ${c.responseCode}")
                error(reason)
            }
            val items = JSONObject(c.inputStream.bufferedReader().readText()).optJSONArray("items")
            require(items != null && items.length() > 0) { "चैनल नहीं मिला। @handle जाँचें" }
            val stats = items.getJSONObject(0).getJSONObject("statistics")
            require(!stats.optBoolean("hiddenSubscriberCount")) { "इस चैनल ने subscriber count छुपा रखा है" }
            stats.getString("subscriberCount")
        } finally {
            c.disconnect()
        }
    }
}

class ChatLine(val name: String, val text: String)
class ChatPage(val lines: List<ChatLine>, val next: String, val waitMillis: Long, val ended: Boolean)

/** लाइव के comments, सिर्फ़ पढ़ने के लिए। public लाइव के लिए API key काफ़ी है। */
object LiveChat {
    fun videoId(link: String): String? {
        val value = link.trim()
        if (value.matches(Regex("[A-Za-z0-9_-]{11}"))) return value
        return Regex("(?:[?&]v=|youtu\\.be/|/live/|/video/|/shorts/)([A-Za-z0-9_-]{11})").find(value)?.groupValues?.get(1)
    }

    private fun get(path: String, key: String): JSONObject {
        val c = URL("https://www.googleapis.com/youtube/v3/$path").openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10_000
            c.readTimeout = 10_000
            c.setRequestProperty("X-goog-api-key", key.trim())
            if (c.responseCode != 200) {
                val body = c.errorStream?.bufferedReader()?.readText().orEmpty()
                error(runCatching { JSONObject(body).getJSONObject("error").getString("message") }
                    .getOrDefault("HTTP ${c.responseCode}"))
            }
            return JSONObject(c.inputStream.bufferedReader().readText())
        } finally {
            c.disconnect()
        }
    }

    fun chatId(video: String, key: String): Result<String> = runCatching {
        val items = get("videos?part=liveStreamingDetails&id=$video", key).optJSONArray("items")
        require(items != null && items.length() > 0) { "वीडियो नहीं मिला" }
        val id = items.getJSONObject(0).optJSONObject("liveStreamingDetails")?.optString("activeLiveChatId").orEmpty()
        require(id.isNotEmpty()) { "यह लाइव अभी चालू नहीं है, या chat बंद है" }
        id
    }

    fun messages(chat: String, page: String, key: String): Result<ChatPage> = runCatching {
        var path = "liveChat/messages?part=snippet,authorDetails&maxResults=200&liveChatId=" +
            URLEncoder.encode(chat, "UTF-8")
        if (page.isNotEmpty()) path += "&pageToken=" + URLEncoder.encode(page, "UTF-8")
        val json = get(path, key)
        val items = json.optJSONArray("items")
        val lines = (0 until (items?.length() ?: 0)).mapNotNull { i ->
            val item = items!!.getJSONObject(i)
            val text = item.optJSONObject("snippet")?.optString("displayMessage").orEmpty()
            val name = item.optJSONObject("authorDetails")?.optString("displayName").orEmpty()
            if (text.isEmpty()) null else ChatLine(name, text)
        }
        ChatPage(lines, json.optString("nextPageToken"), json.optLong("pollingIntervalMillis"), json.has("offlineAt"))
    }
}
