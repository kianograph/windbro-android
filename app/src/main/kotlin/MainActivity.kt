package app.windbro

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.Executors
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

private val BG = Color.parseColor("#0B1020")
private val CARD = Color.parseColor("#171E33")
private val ACCENT = Color.parseColor("#4F7CFF")
private val GREEN = Color.parseColor("#22C55E")
private val AMBER = Color.parseColor("#F59E0B")
private val RED = Color.parseColor("#EF4444")
private val MUTED = Color.parseColor("#8B95B0")

private fun flag(code: String): String {
    val c = code.uppercase().let { if (it == "UK") "GB" else it }
    if (c.length != 2 || c.any { it !in 'A'..'Z' }) return "🌐"
    return c.map { String(Character.toChars(0x1F1E6 + (it - 'A'))) }.joinToString("")
}

/** Time for a verified TLS handshake in ms, or null. Our app is outside the VPN, so this is direct. */
private fun ping(host: String): Int? = runCatching {
    val start = System.nanoTime()
    Socket().use { raw ->
        raw.connect(InetSocketAddress(host, 443), 3000)
        raw.soTimeout = 3000
        val tls = (SSLSocketFactory.getDefault() as SSLSocketFactory).createSocket(raw, host, 443, true) as SSLSocket
        tls.startHandshake()
        check(HttpsURLConnection.getDefaultHostnameVerifier().verify(host, tls.session))
    }
    ((System.nanoTime() - start) / 1_000_000).toInt()
}.getOrNull()

class MainActivity : Activity() {
    private val api = WindscribeApi()
    private val io = Executors.newSingleThreadExecutor()
    private val pinger = Executors.newFixedThreadPool(12)
    private lateinit var store: Store
    private lateinit var root: LinearLayout
    private var statusText: TextView? = null
    private var statusSub: TextView? = null
    private var power: Button? = null
    private var pending: DataCenter? = null
    private var servers = listOf<DataCenter>()
    private var shown = listOf<DataCenter>()
    private val pings = HashMap<DataCenter, Int>() // -1 = no answer
    private var query = ""
    private val adapter = ServerAdapter()

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun rounded(color: Int, radius: Int = 16) =
        GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }
    private fun highlighted(color: Int) = android.graphics.drawable.StateListDrawable().apply {
        for (state in intArrayOf(android.R.attr.state_focused, android.R.attr.state_selected)) {
            addState(intArrayOf(state), rounded(color).apply { setStroke(dp(3), Color.CYAN) })
        }
        addState(intArrayOf(), rounded(color))
    }
    private fun params(top: Int = 12) = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(top) }
    private fun label(text: String, size: Float, color: Int = Color.WHITE, bold: Boolean = false) =
        TextView(this).apply {
            this.text = text; textSize = size; setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }
    private fun button(text: String, color: Int = ACCENT, onClick: () -> Unit) = Button(this).apply {
        this.text = text; isAllCaps = false; textSize = 16f; setTextColor(Color.WHITE)
        background = highlighted(color); stateListAnimator = null; setOnClickListener { onClick() }
    }
    private fun field(hintText: String, type: Int = InputType.TYPE_CLASS_TEXT) = EditText(this).apply {
        hint = hintText; inputType = type; setTextColor(Color.WHITE); setHintTextColor(MUTED)
        background = highlighted(CARD); setPadding(dp(16), dp(14), dp(16), dp(14))
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        store = Store(this)
        window.statusBarColor = BG
        window.navigationBarColor = BG
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(16), dp(20), dp(8)) }
        setContentView(FrameLayout(this).apply { setBackgroundColor(BG); fitsSystemWindows = true; addView(root) })
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 2)
        if (store.session == null) showLogin() else showServers()
    }
    override fun onResume() {
        super.onResume()
        TunnelService.listener = { s -> runOnUiThread { renderStatus(s) } }
        renderStatus(TunnelService.status)
    }
    override fun onPause() { TunnelService.listener = null; super.onPause() }
    override fun onDestroy() { pinger.shutdownNow(); io.shutdown(); super.onDestroy() }

    private fun <T> background(work: () -> T, done: (T) -> Unit) = io.execute {
        try { val r = work(); runOnUiThread { done(r) } }
        catch (e: Exception) { runOnUiThread { Toast.makeText(this, e.message, Toast.LENGTH_LONG).show() } }
    }

    private fun showLogin() {
        root.removeAllViews()
        statusText = null; statusSub = null; power = null
        val form = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(ScrollView(this).apply {
            addView(form, FrameLayout.LayoutParams(minOf(dp(460), resources.displayMetrics.widthPixels - dp(40)), -2, Gravity.CENTER_HORIZONTAL))
        }, params(0))
        form.addView(label("🌬️ WindBro TV", 34f, bold = true), params(8))
        form.addView(label("Sign in with your Windscribe account", 15f, MUTED), params(4))
        val user = field("Username")
        val pass = field("Password", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        val code = field("2FA code (if you use it)", InputType.TYPE_CLASS_NUMBER)
        form.addView(user, params(32)); form.addView(pass, params()); form.addView(code, params())
        form.addView(button("Sign in") {
            val u = user.text.toString().trim()
            val p = pass.text.toString()
            val two = code.text.toString().ifEmpty { null }
            background({ api.requestAuthToken(u, p) }) { auth ->
                fun finish(view: CaptchaView?) = background({
                    api.createSession(u, p, auth.token, view?.solution, view?.trailX?.toList(), view?.trailY?.toList(), two)
                }) { store.session = it.authHash; showServers() }
                val c = auth.captcha
                if (c == null) finish(null) else {
                    val view = CaptchaView(this, c)
                    AlertDialog.Builder(this).setTitle("Slide the piece into place").setView(FrameLayout(this).apply {
                        addView(view, FrameLayout.LayoutParams(dp(260), -2, Gravity.CENTER))
                    })
                        .setPositiveButton("OK") { _, _ -> finish(view) }.setNegativeButton("Cancel", null).show()
                    view.requestFocus()
                }
            }
        }, params(24))
    }

    private fun showServers() {
        root.removeAllViews()
        query = ""
        val header = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        header.addView(label("🌬️ WindBro", 24f, bold = true), LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(label("Sign out", 14f, MUTED).apply { setPadding(dp(8), dp(8), 0, dp(8)); isFocusable = true; background = highlighted(CARD); setOnClickListener { signOut() } })
        val columns = LinearLayout(this)
        root.addView(columns, LinearLayout.LayoutParams(-1, -1))
        val controls = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        columns.addView(ScrollView(this).apply { addView(controls) },
            LinearLayout.LayoutParams(0, -1, 0.44f).apply { marginEnd = dp(20) })
        val results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        columns.addView(results, LinearLayout.LayoutParams(0, -1, 0.56f))
        controls.addView(header)

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = rounded(CARD, 24); setPadding(dp(20), dp(18), dp(20), dp(18))
        }
        statusText = label("", 22f, bold = true).also { card.addView(it) }
        statusSub = label("", 14f, MUTED).also { card.addView(it, params(4)) }
        power = button("") {
            if (TunnelService.status == "Connected" || TunnelService.status == "Connecting…")
                startService(Intent(this, TunnelService::class.java))
            else (pending ?: fastest() ?: servers.firstOrNull())?.let { select(it) }
        }.also { card.addView(it, params(14)) }
        controls.addView(card, params())

        val search = field("🔍  Search country or city")
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) { query = s.toString().trim(); refresh() }
            override fun afterTextChanged(s: Editable?) {}
        })
        results.addView(search, params())
        controls.addView(button("⚡ Ping all and sort by fastest", CARD) { pingAll() }, params(8))
        val list = ListView(this).apply {
            divider = null; dividerHeight = dp(8); adapter = this@MainActivity.adapter
            setOnItemClickListener { _, _, i, _ -> select(shown[i]) }
        }
        results.addView(list, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(10) })
        power?.requestFocus()
        renderStatus(TunnelService.status)
        background({
            val s = api.getSession(store.session!!)
            api.getServers(s).filter { s.premium || !it.proOnly }
        }) { servers = it; refresh() }
    }

    private fun signOut() {
        val hash = store.session
        startService(Intent(this, TunnelService::class.java))
        store.session = null; pending = null; servers = listOf(); pings.clear(); showLogin()
        if (hash != null) background({ api.deleteSessionQuietly(hash) }) {}
    }

    private fun renderStatus(s: String) {
        val on = s == "Connected"
        val busy = s == "Connecting…"
        statusText?.text = (if (on) "🟢 " else if (busy) "🟡 " else "🔴 ") + s
        statusText?.setTextColor(if (on) GREEN else if (busy) AMBER else Color.WHITE)
        statusSub?.text = pending?.let { "${flag(it.country)}  ${it.name}" } ?: "Pick a server, or press Connect"
        power?.text = if (on || busy) "Disconnect" else "Connect"
        power?.background = highlighted(if (on || busy) RED else ACCENT)
    }

    private fun fastest() = pings.filterValues { it >= 0 }.minByOrNull { it.value }?.key

    private fun refresh() {
        shown = servers.filter { it.name.contains(query, true) || it.country.equals(query, true) }
            .sortedBy { pings[it]?.let { p -> if (p < 0) Int.MAX_VALUE else p } ?: (Int.MAX_VALUE - 1) }
        adapter.notifyDataSetChanged()
    }

    private fun pingAll() {
        if (servers.isEmpty()) return
        pings.clear(); refresh()
        Toast.makeText(this, "Pinging ${servers.size} servers…", Toast.LENGTH_SHORT).show()
        for (dc in servers) pinger.execute {
            val ms = dc.hosts.take(2).mapNotNull { ping(it) }.minOrNull() ?: -1
            runOnUiThread { pings[dc] = ms; refresh() }
        }
    }

    private fun select(dc: DataCenter) {
        pending = dc
        renderStatus(TunnelService.status)
        val ask = VpnService.prepare(this)
        if (ask != null) startActivityForResult(ask, 1) else connect()
    }
    override fun onActivityResult(request: Int, result: Int, data: Intent?) {
        if (request == 1 && result == RESULT_OK) connect()
    }
    private fun connect() {
        val dc = pending ?: return
        val hash = store.session ?: return
        background({ api.getCredentials(hash) }) { c ->
            startForegroundService(Intent(this, TunnelService::class.java)
                .putExtra("hosts", dc.hosts.toTypedArray()).putExtra("user", c.username).putExtra("pass", c.password))
        }
    }

    private inner class ServerAdapter : BaseAdapter() {
        override fun getCount() = shown.size
        override fun getItem(i: Int) = shown[i]
        override fun getItemId(i: Int) = i.toLong()
        override fun getView(i: Int, old: View?, parent: ViewGroup): View {
            val row = old as? LinearLayout ?: LinearLayout(this@MainActivity).apply {
                gravity = Gravity.CENTER_VERTICAL; background = highlighted(CARD); setPadding(dp(14), dp(14), dp(14), dp(14))
                addView(label("", 26f))
                addView(label("", 15f).apply { setPadding(dp(12), 0, dp(8), 0) }, LinearLayout.LayoutParams(0, -2, 1f))
                addView(label("", 13f, bold = true))
            }
            val dc = shown[i]
            val ms = pings[dc]
            (row.getChildAt(0) as TextView).text = flag(dc.country)
            (row.getChildAt(1) as TextView).text = (if (dc == fastest()) "⭐ " else "") + dc.name
            (row.getChildAt(2) as TextView).apply {
                text = if (ms == null) "" else if (ms < 0) "no reply" else "$ms ms"
                setTextColor(if (ms == null || ms < 0) MUTED else if (ms < 150) GREEN else if (ms < 350) AMBER else RED)
            }
            return row
        }
    }
}
