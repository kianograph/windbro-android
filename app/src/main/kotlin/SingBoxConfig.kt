// GPL-3.0-or-later. Android version of config_builder.py.
package app.windbro
import org.json.JSONArray
import org.json.JSONObject
import java.net.Inet4Address
import java.net.InetAddress

private fun obj(vararg p: Pair<String, Any>) = JSONObject().apply { p.forEach { put(it.first, it.second) } }
private fun arr(vararg items: Any) = JSONArray(items.toList())

fun buildConfig(hosts: List<String>, creds: ProxyCreds): JSONObject {
    // Resolve before the tunnel is up
    val resolved = hosts.mapNotNull { h ->
        runCatching { InetAddress.getAllByName(h).first { it is Inet4Address }.hostAddress }
            .getOrNull()?.let { h to it }
    }
    require(resolved.isNotEmpty()) { "Could not look up any server for this location." }

    val outbounds = JSONArray()
    val tags = resolved.indices.map { if (resolved.size == 1) "proxy" else "ws-${it + 1}" }
    resolved.forEachIndexed { i, (host, ip) ->
        outbounds.put(obj("type" to "http", "tag" to tags[i], "server" to ip, "server_port" to 443,
            "username" to creds.username, "password" to creds.password,
            "tls" to obj("enabled" to true, "server_name" to host), "connect_timeout" to "8s"))
    }
    if (resolved.size > 1) outbounds.put(obj("type" to "urltest", "tag" to "proxy",
        "outbounds" to JSONArray(tags), "url" to "https://www.gstatic.com/generate_204",
        "interval" to "1m", "tolerance" to 150, "interrupt_exist_connections" to true))
    outbounds.put(obj("type" to "direct", "tag" to "direct"))

    val domains = resolved.map { it.first.split(".").takeLast(2).joinToString(".") }.distinct()

    return obj(
        "log" to obj("level" to "info", "output" to "box.log"),
        "dns" to obj(
            "servers" to arr(
                obj("type" to "https", "tag" to "dns-remote", "server" to "1.1.1.1", "detour" to "proxy"),
                obj("type" to "fakeip", "tag" to "dns-fake", "inet4_range" to "198.18.0.0/15")),
            "rules" to arr(
                obj("query_type" to arr("AAAA"), "action" to "predefined", "rcode" to "NOERROR"),
                obj("domain_suffix" to JSONArray(domains), "action" to "route", "server" to "dns-remote"),
                obj("query_type" to arr("A"), "action" to "route", "server" to "dns-fake", "rewrite_ttl" to 60)),
            "final" to "dns-remote", "strategy" to "ipv4_only"),
        "inbounds" to arr(obj("type" to "tun", "tag" to "tun-in",
            "address" to arr("172.19.0.1/30", "fdfe:dcba:9876::1/126"),
            "mtu" to 9000, "auto_route" to true, "strict_route" to true, "stack" to "gvisor")),
        "outbounds" to outbounds,
        "route" to obj(
            "rules" to arr(
                obj("action" to "sniff"),
                obj("protocol" to "dns", "action" to "hijack-dns"),
                obj("port" to 53, "action" to "hijack-dns"),
                obj("ip_is_private" to true, "action" to "route", "outbound" to "direct"),
                obj("network" to "udp", "action" to "reject")),
            "final" to "proxy", "auto_detect_interface" to false,
            "default_domain_resolver" to "dns-remote"),
        "experimental" to obj("cache_file" to obj("enabled" to true, "store_fakeip" to true)),
    )
}
