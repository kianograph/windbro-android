// GPL-3.0-or-later. Ported from windscribe_api.py (logic from acylicide/access).
package app.windbro
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.Proxy
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Base64

private const val CLIENT_AUTH_SALT = "952b4412f002315aa50751032fcaab03"
private const val SECURE_TOKEN_SALT = "if_you_copy_this_you_might_die_a_painful_death"
private const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

class ApiError(message: String, val code: String? = null) : Exception(message)

data class Captcha(val top: Int, val background: String, val slider: String)
data class AuthToken(val token: String?, val captcha: Captcha?)
data class Session(val authHash: String, val premium: Boolean, val locHash: String, val alc: List<String>)
data class ProxyCreds(val username: String, val password: String)
data class DataCenter(val name: String, val proOnly: Boolean, val hosts: List<String>, val country: String)

private fun hex(algorithm: String, s: String) =
    MessageDigest.getInstance(algorithm).digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

/** All calls block: on Android, run them on Dispatchers.IO. */
class WindscribeApi {
    private var domain = "windscribe.com"

    fun requestAuthToken(username: String, password: String): AuthToken {
        val d = call("POST", { signed("AuthToken/login", it, false) },
            JSONObject().put("username", username).put("password", password)) as JSONObject
        val c = d.optJSONObject("captcha")
        return AuthToken(
            if (d.isNull("token")) null else d.get("token").toString(),
            c?.let { Captcha(it.optInt("top"), it.getString("background"), it.getString("slider")) })
    }

    /** The captcha values must come from the user dragging the piece in your UI. */
    fun createSession(
        username: String, password: String, token: String?,
        solution: Int? = null, trailX: List<Int>? = null, trailY: List<Int>? = null,
        twoFactor: String? = null,
    ): Session {
        val body = JSONObject().put("username", username).put("password", password).put("session_type_id", 2)
        token?.let { body.put("secure_token", it).put("secure_token_sig", hex("SHA-256", it + SECURE_TOKEN_SALT)) }
        solution?.let { body.put("captcha_solution", it) }
        if (trailX != null && trailY != null)
            body.put("captcha_trail", JSONObject().put("x", JSONArray(trailX)).put("y", JSONArray(trailY)))
        twoFactor?.let { body.put("2fa_code", it) }
        return session(call("POST", { signed("Session", it, false) }, body) as JSONObject, "")
    }

    fun getSession(authHash: String) =
        session(call("GET", { signed("Session", it, true) }, bearer = authHash) as JSONObject, authHash)

    fun deleteSessionQuietly(authHash: String) {
        runCatching { call("DELETE", { signed("Session", it, true) }, JSONObject().put("session_type_id", 2), authHash) }
    }

    fun getCredentials(authHash: String): ProxyCreds {
        val d = call("GET", { signed("ServerCredentials", it, true) }, bearer = authHash) as JSONObject
        fun dec(key: String) = String(Base64.getDecoder().decode(d.getString(key)))
        return ProxyCreds(dec("username"), dec("password"))
    }

    fun getServers(s: Session): List<DataCenter> {
        var path = "serverlist/chrome/${if (s.premium) 1 else 0}/${s.locHash}"
        if (s.alc.isNotEmpty()) path += "?alc=" + s.alc.joinToString(",")
        val locations = call("GET", { path }, assets = true) as JSONArray
        return locations.objects().flatMap { loc ->
            (loc.optJSONArray("groups") ?: JSONArray()).objects().mapNotNull { g ->
                val hosts = (g.optJSONArray("hosts") ?: JSONArray()).objects()
                    .sortedByDescending { it.optInt("weight", 1) }
                    .map { it.optString("hostname").trim() }.filter { it.isNotEmpty() }.take(4)
                if (hosts.isEmpty()) null else DataCenter(
                    "${loc.optString("name")}: ${g.optString("city")} ${g.optString("nick")}",
                    g.optInt("pro") != 0, hosts, loc.optString("country_code"))
            }
        }
    }

    private fun JSONArray.objects() = (0 until length()).mapNotNull { optJSONObject(it) }

    private fun session(d: JSONObject, fallbackHash: String): Session {
        val alc = d.optJSONArray("alc")
        return Session(
            d.optString("session_auth_hash").ifEmpty { fallbackHash },
            d.optInt("is_premium") != 0,
            d.optString("loc_hash"),
            if (alc == null) emptyList() else (0 until alc.length()).map { alc.getString(it) })
    }

    private fun signed(path: String, time: Long, authenticated: Boolean): String {
        var s = "$path?platform=chrome&time=$time"
        if (!authenticated) s += "&client_auth_hash=" + hex("MD5", CLIENT_AUTH_SALT + time)
        return s
    }

    private fun call(
        method: String, path: (Long) -> String, body: JSONObject? = null,
        bearer: String? = null, assets: Boolean = false,
    ): Any {
        var last: Exception? = null
        for (candidate in listOf(domain, "windscribe.com", "totallyacdn.com").distinct()) {
            try {
                val host = (if (assets) "assets." else "api.") + candidate
                val url = URL("https://$host/${path(System.currentTimeMillis() / 1000)}")
                val c = url.openConnection(Proxy.NO_PROXY) as HttpURLConnection
                c.requestMethod = method
                c.connectTimeout = 15_000
                c.readTimeout = 15_000
                c.setRequestProperty("User-Agent", USER_AGENT)
                bearer?.let { c.setRequestProperty("Authorization", "Bearer $it") }
                if (body != null) {
                    c.doOutput = true
                    c.setRequestProperty("Content-Type", "text/plain;charset=UTF-8")
                    c.outputStream.use { it.write(body.toString().toByteArray()) }
                }
                val status = c.responseCode
                val text = (if (status < 400) c.inputStream else c.errorStream)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                val json: Any = when {
                    text.trimStart().startsWith("{") -> JSONObject(text)
                    text.trimStart().startsWith("[") -> JSONArray(text)
                    else -> throw IOException("HTTP $status from $host")
                }
                if (json is JSONObject && json.has("errorCode"))
                    throw ApiError(json.optString("errorMessage"), json.get("errorCode").toString())
                if (status >= 400) throw ApiError("HTTP $status from $host")
                domain = candidate
                return if (json is JSONObject && json.has("data")) json.get("data") else json
            } catch (e: ApiError) {
                throw e
            } catch (e: Exception) {
                last = e
            }
        }
        throw ApiError("Can't reach the Windscribe API: $last")
    }
}
