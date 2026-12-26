package app.windbro

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.widget.*
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val api = WindscribeApi()
    private val io = Executors.newSingleThreadExecutor()
    private lateinit var store: Store
    private lateinit var root: LinearLayout
    private lateinit var status: TextView
    private var pending: DataCenter? = null

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        store = Store(this)
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(40, 40, 40, 40); fitsSystemWindows = true }
        setContentView(root)
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 2)
        if (store.session == null) showLogin() else showServers()
    }
    override fun onResume() {
        super.onResume()
        TunnelService.listener = { s -> runOnUiThread { if (::status.isInitialized) status.text = s } }
        if (::status.isInitialized) status.text = TunnelService.status
    }
    override fun onPause() { TunnelService.listener = null; super.onPause() }

    private fun <T> background(work: () -> T, done: (T) -> Unit) = io.execute {
        try { val r = work(); runOnUiThread { done(r) } }
        catch (e: Exception) { runOnUiThread { Toast.makeText(this, e.message, Toast.LENGTH_LONG).show() } }
    }
    private fun button(label: String, onClick: () -> Unit) =
        Button(this).apply { text = label; setOnClickListener { onClick() }; root.addView(this) }
    private fun field(label: String, type: Int = InputType.TYPE_CLASS_TEXT) =
        EditText(this).apply { hint = label; inputType = type; root.addView(this) }

    private fun showLogin() {
        root.removeAllViews()
        val user = field("Windscribe username")
        val pass = field("Password", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        val code = field("2FA code (if you use it)", InputType.TYPE_CLASS_NUMBER)
        button("Sign in") {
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
                    AlertDialog.Builder(this).setTitle("Slide the piece into place").setView(view)
                        .setPositiveButton("OK") { _, _ -> finish(view) }.setNegativeButton("Cancel", null).show()
                }
            }
        }
    }

    private fun showServers() {
        root.removeAllViews()
        status = TextView(this).apply { textSize = 22f; text = TunnelService.status; root.addView(this) }
        button("Disconnect") { startService(Intent(this, TunnelService::class.java)) }
        button("Sign out") {
            val hash = store.session
            startService(Intent(this, TunnelService::class.java))
            store.session = null; showLogin()
            if (hash != null) background({ api.deleteSessionQuietly(hash) }) {}
        }
        val list = ListView(this)
        root.addView(list)
        fun load() = background({
            val s = api.getSession(store.session!!)
            api.getServers(s).filter { s.premium || !it.proOnly }
        }) { servers ->
            list.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, servers.map { it.name })
            list.setOnItemClickListener { _, _, i, _ ->
                pending = servers[i]
                val ask = VpnService.prepare(this)
                if (ask != null) startActivityForResult(ask, 1) else connect()
            }
        }
        button("Refresh servers") { load() }
        load()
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
}
