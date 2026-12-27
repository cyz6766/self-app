package com.oyd.hisensehub

import android.content.Context
import android.net.wifi.WifiManager
import com.google.gson.JsonParser
import fi.iki.elonen.NanoHTTPD
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder

data class MediaItem(
    val title: String,
    val source: String,
    val posterUrl: String,
    val streamUrl: String,
    val overview: String = ""
)

class ConfigManager(context: Context) {
    private val prefs = context.getSharedPreferences("hisense_hub_cfg", Context.MODE_PRIVATE)

    var embyUrl: String
        get() = prefs.getString("emby_url", "") ?: ""
        set(v) = prefs.edit().putString("emby_url", v.trimEnd('/')).apply()

    var embyUser: String
        get() = prefs.getString("emby_user", "") ?: ""
        set(v) = prefs.edit().putString("emby_user", v).apply()

    var embyPass: String
        get() = prefs.getString("emby_pass", "") ?: ""
        set(v) = prefs.edit().putString("emby_pass", v).apply()

    var alistUrl: String
        get() = prefs.getString("alist_url", "") ?: ""
        set(v) = prefs.edit().putString("alist_url", v.trimEnd('/')).apply()

    var alistPath: String
        get() = prefs.getString("alist_path", "/") ?: "/"
        set(v) = prefs.edit().putString("alist_path", v).apply()

    var liveUrl: String
        get() = prefs.getString("live_url", "https://tv.oyd530.de5.net/diyp.txt") ?: "https://tv.oyd530.de5.net/diyp.txt"
        set(v) = prefs.edit().putString("live_url", v.trim()).apply()

    var tmdbKey: String
        get() = prefs.getString("tmdb_key", "") ?: ""
        set(v) = prefs.edit().putString("tmdb_key", v).apply()
}

class WebConfigServer(port: Int, private val cfg: ConfigManager, private val onSaved: () -> Unit) : NanoHTTPD(port) {
    override fun serve(session: IHTTPSession): Response {
        if (session.method == Method.POST) {
            val map = HashMap<String, String>()
            session.parseBody(map)
            val params = session.parms
            cfg.embyUrl = params["emby_url"] ?: ""
            cfg.embyUser = params["emby_user"] ?: ""
            cfg.embyPass = params["emby_pass"] ?: ""
            cfg.alistUrl = params["alist_url"] ?: ""
            cfg.alistPath = params["alist_path"] ?: "/"
            cfg.tmdbKey = params["tmdb_key"] ?: ""
            cfg.liveUrl = params["live_url"]?.ifEmpty { "https://tv.oyd530.de5.net/diyp.txt" } ?: cfg.liveUrl
            onSaved()
            return newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8",
                "<h2 style='font-family:sans-serif;text-align:center;margin-top:50px;'>✅ 配置已同步到海信电视！请看电视屏幕。</h2>")
        }

        val html = """
            <!DOCTYPE html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
            <title>HisenseHub 电视配置</title>
            <style>body{font-family:sans-serif;padding:20px;background:#121212;color:#fff;}
            input{width:100%;padding:10px;margin:8px 0 16px;border-radius:6px;border:none;box-sizing:border-box;}
            button{width:100%;padding:12px;background:#00a8ff;color:#fff;border:none;border-radius:6px;font-size:16px;}</style></head>
            <body><h2>📺 海信电视片源配置</h2>
            <form method="POST">
            <label>柴柴 Emby 地址 (含端口):</label><input name="emby_url" value="${cfg.embyUrl}" placeholder="http://xxx:8096">
            <label>Emby 用户名:</label><input name="emby_user" value="${cfg.embyUser}">
            <label>Emby 密码:</label><input type="password" name="emby_pass" value="${cfg.embyPass}">
            <hr style="border-color:#333;margin:20px 0;">
            <label>Alist 地址 (局域网IP或域名):</label><input name="alist_url" value="${cfg.alistUrl}" placeholder="http://192.168.1.x:5244">
            <label>Alist 影视目录路径:</label><input name="alist_path" value="${cfg.alistPath}" placeholder="/阿里云盘/电影">
            <label>TMDB API Key (可选，用于Alist刮削海报):</label><input name="tmdb_key" value="${cfg.tmdbKey}">
            <hr style="border-color:#333;margin:20px 0;">
            <label>直播源地址 (txt/m3u):</label><input name="live_url" value="${cfg.liveUrl}">
            <button type="submit">保存并同步到电视</button>
            </form></body></html>
        """.trimIndent()
        return newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8", html)
    }
}

object MediaRepository {
    private val client = NetworkHelper.getClient()
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    fun fetchAllMedia(cfg: ConfigManager): List<MediaItem> {
        val list = mutableListOf<MediaItem>()
        if (cfg.embyUrl.isNotEmpty() && cfg.embyUser.isNotEmpty()) {
            list.addAll(fetchEmbyItems(cfg))
        }
        if (cfg.alistUrl.isNotEmpty()) {
            list.addAll(fetchAlistItems(cfg))
        }
        return list
    }

    private fun fetchEmbyItems(cfg: ConfigManager): List<MediaItem> {
        val result = mutableListOf<MediaItem>()
        try {
            val authJson = """{"Username":"${cfg.embyUser}","Pw":"${cfg.embyPass}"}"""
            val authReq = Request.Builder()
                .url("${cfg.embyUrl}/emby/Users/AuthenticateByName")
                .addHeader("X-Emby-Authorization", "MediaBrowser Client=\"HisenseHub\", Device=\"HisenseTV\", DeviceId=\"hisense-01\", Version=\"1.0\"")
                .post(authJson.toRequestBody(jsonMediaType))
                .build()
            val authResp = client.newCall(authReq).execute().body?.string() ?: return emptyList()
            val authObj = JsonParser.parseString(authResp).asJsonObject
            val token = authObj.get("AccessToken").asString
            val userId = authObj.getAsJsonObject("User").get("Id").asString

            val itemsReq = Request.Builder()
                .url("${cfg.embyUrl}/emby/Users/$userId/Items?Recursive=true&IncludeItemTypes=Movie,Episode&SortBy=DateCreated&SortOrder=Descending&Limit=30&api_key=$token")
                .build()
            val itemsResp = client.newCall(itemsReq).execute().body?.string() ?: return emptyList()
            val itemsArray = JsonParser.parseString(itemsResp).asJsonObject.getAsJsonArray("Items")

            for (el in itemsArray) {
                val obj = el.asJsonObject
                val id = obj.get("Id").asString
                val name = obj.get("Name").asString
                val poster = "${cfg.embyUrl}/emby/Items/$id/Images/Primary?maxWidth=400&api_key=$token"
                val stream = "${cfg.embyUrl}/emby/Videos/$id/stream?Static=true&api_key=$token"
                result.add(MediaItem(name, "Emby", poster, stream))
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return result
    }

    private fun fetchAlistItems(cfg: ConfigManager): List<MediaItem> {
        val result = mutableListOf<MediaItem>()
        try {
            val bodyJson = """{"path":"${cfg.alistPath}","password":"","page":1,"per_page":40,"refresh":false}"""
            val req = Request.Builder()
                .url("${cfg.alistUrl}/api/fs/list")
                .post(bodyJson.toRequestBody(jsonMediaType))
                .build()
            val resp = client.newCall(req).execute().body?.string() ?: return emptyList()
            val content = JsonParser.parseString(resp).asJsonObject
                .getAsJsonObject("data").getAsJsonArray("content")

            val videoExts = listOf(".mp4", ".mkv", ".avi", ".ts", ".mov")
            for (el in content) {
                val obj = el.asJsonObject
                val isDir = obj.get("is_dir").asBoolean
                val name = obj.get("name").asString
                if (!isDir && videoExts.any { name.lowercase().endsWith(it) }) {
                    val cleanTitle = name.substringBeforeLast(".").replace(".", " ")
                    val rawUrl = "${cfg.alistUrl}/d${cfg.alistPath.trimEnd('/')}/${URLEncoder.encode(name, "UTF-8")}"
                    val poster = scrapeTmdbPoster(cleanTitle, cfg.tmdbKey)
                    result.add(MediaItem(cleanTitle, "Alist", poster, rawUrl))
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return result
    }

    private fun scrapeTmdbPoster(title: String, apiKey: String): String {
        if (apiKey.isEmpty()) return ""
        return try {
            val query = URLEncoder.encode(title.take(15), "UTF-8")
            val req = Request.Builder()
                .url("https://api.themoviedb.org/3/search/multi?api_key=$apiKey&language=zh-CN&query=$query")
                .build()
            val resp = client.newCall(req).execute().body?.string() ?: return ""
            val results = JsonParser.parseString(resp).asJsonObject.getAsJsonArray("results")
            if (results.size() > 0) {
                val posterPath = results[0].asJsonObject.get("poster_path")?.asString ?: ""
                if (posterPath.isNotEmpty()) "https://image.tmdb.org/t/p/w342$posterPath" else ""
            } else ""
        } catch (e: Exception) { "" }
    }

    fun getLocalIpAddress(context: Context): String {
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val ip = wm.connectionInfo.ipAddress
        return String.format("%d.%d.%d.%d", ip and 0xff, ip shr 8 and 0xff, ip shr 16 and 0xff, ip shr 24 and 0xff)
    }
}
