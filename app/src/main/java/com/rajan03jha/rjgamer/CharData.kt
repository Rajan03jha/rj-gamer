package com.rajan03jha.rjgamer

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.concurrent.thread

const val CHAR_EMOJI = 0
const val CHAR_IMAGE = 1
const val CHAR_VIDEO = 2

/** कैरेक्टर की सेटिंग और Google login, सिर्फ़ फ़ोन में */
fun charStore(context: Context) = context.getSharedPreferences("character", Context.MODE_PRIVATE)

/**
 * दो कैरेक्टर: slot "" हमेशा घूमने वाला, THANKS नए subscriber पर थैंक यू वाला।
 * चुनी हुई फ़ोटो / GIF / वीडियो की कॉपी ऐप के अंदर रहती है।
 */
const val THANKS = "2"

fun charFile(context: Context, slot: String = "") = File(context.filesDir, "character_media$slot")

/** id = channel + subscribe करने का समय, ताकि दोबारा subscribe करने वाला भी नया गिना जाए */
class Subscriber(val id: String, val name: String, val at: String = "")

/**
 * YouTube login ("TVs and Limited Input devices" OAuth client) और नए subscribers।
 * सिर्फ़ पढ़ने की अनुमति ली जाती है। YouTube केवल public subscription वाले नाम देता है।
 */
object YouTubeLogin {
    @Volatile var status = ""
    /** login के समय दिखाने वाला कोड */
    @Volatile var code = ""
    @Volatile var link = "https://www.google.com/device"
    private val main = Handler(Looper.getMainLooper())
    private var round = 0
    private var access = ""
    private var accessUntil = 0L

    fun loggedIn(context: Context) = !charStore(context).getString("refresh", "").isNullOrEmpty()

    fun logout(context: Context) {
        round++
        code = ""
        status = ""
        synchronized(this) { access = "" }
        charStore(context).edit().remove("refresh").remove("seen").remove("seen2").remove("lastName").apply()
    }

    private fun post(url: String, form: Map<String, String>): Pair<Int, JSONObject> {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10_000
            c.readTimeout = 10_000
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            val body = form.entries.joinToString("&") { "${it.key}=${URLEncoder.encode(it.value, "UTF-8")}" }
            c.outputStream.use { it.write(body.toByteArray()) }
            val status = c.responseCode
            val stream = if (status < 400) c.inputStream else c.errorStream
            val text = stream?.bufferedReader()?.readText().orEmpty()
            return status to runCatching { JSONObject(text) }.getOrDefault(JSONObject())
        } finally {
            c.disconnect()
        }
    }

    fun start(context: Context) {
        val app = context.applicationContext
        val store = charStore(app)
        val id = store.getString("clientId", "").orEmpty().trim()
        val secret = store.getString("clientSecret", "").orEmpty().trim()
        if (id.isEmpty() || secret.isEmpty()) {
            status = "पहले Client ID और Client secret भरें"
            return
        }
        val mine = ++round
        code = ""
        status = "कोड मँगाया जा रहा है…"
        thread {
            try {
                val (http, json) = post(
                    "https://oauth2.googleapis.com/device/code",
                    mapOf("client_id" to id, "scope" to "https://www.googleapis.com/auth/youtube.readonly"),
                )
                if (http != 200) error(json.optString("error_description", json.optString("error", "HTTP $http")))
                val device = json.getString("device_code")
                val show = json.getString("user_code")
                val address = json.optString("verification_url", link)
                val wait = json.optLong("interval", 5) * 1000
                val until = System.currentTimeMillis() + json.optLong("expires_in", 1800) * 1000
                main.post {
                    if (mine != round) return@post
                    code = show
                    link = address
                    status = "यह कोड Google वाले पेज पर डालें"
                    poll(app, mine, id, secret, device, wait, until)
                }
            } catch (e: Exception) {
                main.post { if (mine == round) status = "⚠️ ${e.message}" }
            }
        }
    }

    private fun poll(
        app: Context, mine: Int, id: String, secret: String, device: String, wait: Long, until: Long,
    ) {
        main.postDelayed({
            if (mine != round) return@postDelayed
            if (System.currentTimeMillis() > until) {
                code = ""
                status = "कोड का समय खत्म, दोबारा login दबाएँ"
                return@postDelayed
            }
            thread {
                val answer = runCatching {
                    post(
                        "https://oauth2.googleapis.com/token",
                        mapOf(
                            "client_id" to id, "client_secret" to secret, "device_code" to device,
                            "grant_type" to "urn:ietf:params:oauth:grant-type:device_code",
                        ),
                    )
                }.getOrNull()
                main.post {
                    if (mine != round) return@post
                    val json = answer?.second
                    val refresh = json?.optString("refresh_token").orEmpty()
                    val problem = json?.optString("error").orEmpty()
                    when {
                        refresh.isNotEmpty() -> {
                            charStore(app).edit().putString("refresh", refresh).remove("seen").remove("seen2").apply()
                            code = ""
                            status = "✅ Login हो गया"
                        }
                        // नेटवर्क की दिक्कत या अभी मंज़ूरी नहीं: फिर पूछें
                        answer == null || problem == "authorization_pending" ->
                            poll(app, mine, id, secret, device, wait, until)
                        problem == "slow_down" -> poll(app, mine, id, secret, device, wait + 5000, until)
                        else -> {
                            code = ""
                            status = "⚠️ login नहीं हुआ: $problem"
                        }
                    }
                }
            }
        }, wait)
    }

    @Synchronized
    private fun token(context: Context): String {
        if (access.isNotEmpty() && System.currentTimeMillis() < accessUntil) return access
        val store = charStore(context)
        val (http, json) = post(
            "https://oauth2.googleapis.com/token",
            mapOf(
                "client_id" to store.getString("clientId", "").orEmpty().trim(),
                "client_secret" to store.getString("clientSecret", "").orEmpty().trim(),
                "refresh_token" to store.getString("refresh", "").orEmpty(),
                "grant_type" to "refresh_token",
            ),
        )
        if (http != 200) {
            if (json.optString("error") == "invalid_grant") error("Login पुराना हो गया, दोबारा login करें")
            error(json.optString("error_description", "HTTP $http"))
        }
        access = json.getString("access_token")
        accessUntil = System.currentTimeMillis() + (json.optLong("expires_in", 3600) - 60) * 1000
        return access
    }

    /** सबसे नया सबसे पहले। नेटवर्क वाला काम: background thread से बुलाएँ। */
    fun recent(context: Context): Result<List<Subscriber>> = runCatching {
        val c = URL(
            "https://www.googleapis.com/youtube/v3/subscriptions" +
                "?part=snippet,subscriberSnippet&myRecentSubscribers=true&maxResults=50"
        ).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10_000
            c.readTimeout = 10_000
            c.setRequestProperty("Authorization", "Bearer ${token(context)}")
            if (c.responseCode != 200) {
                if (c.responseCode == 401) synchronized(this) { access = "" }
                val body = c.errorStream?.bufferedReader()?.readText().orEmpty()
                error(runCatching { JSONObject(body).getJSONObject("error").getString("message") }
                    .getOrDefault("HTTP ${c.responseCode}"))
            }
            val items = JSONObject(c.inputStream.bufferedReader().readText()).optJSONArray("items")
            (0 until (items?.length() ?: 0)).mapNotNull { i ->
                val item = items!!.getJSONObject(i)
                val s = item.optJSONObject("subscriberSnippet") ?: return@mapNotNull null
                val at = item.optJSONObject("snippet")?.optString("publishedAt").orEmpty()
                val id = s.optString("channelId")
                val name = s.optString("title")
                if (id.isEmpty() || name.isEmpty()) null else Subscriber("$id@$at", name, at)
            }.sortedByDescending { it.at }
        } finally {
            c.disconnect()
        }
    }
}
