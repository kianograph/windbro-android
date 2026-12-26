package app.windbro

import android.app.*
import android.app.Notification
import android.content.Intent
import android.net.*
import android.os.ParcelFileDescriptor
import io.nekohasekai.libbox.*
import java.net.NetworkInterface as JNetworkInterface

class TunnelService : VpnService(), PlatformInterface, CommandServerHandler {
    companion object {
        var status = "Disconnected"
            private set
        var listener: ((String) -> Unit)? = null
        private fun report(s: String) { status = s; listener?.invoke(s) }
    }
    private var server: CommandServer? = null
    private var tun: ParcelFileDescriptor? = null
    private var callback: ConnectivityManager.NetworkCallback? = null
    private val cm get() = getSystemService(ConnectivityManager::class.java)
    private val worker = java.util.concurrent.Executors.newSingleThreadExecutor()

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val hosts = intent?.getStringArrayExtra("hosts")
        if (hosts == null) { worker.execute { shutdown() }; return START_NOT_STICKY }
        val creds = ProxyCreds(intent.getStringExtra("user")!!, intent.getStringExtra("pass")!!)
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("vpn", "VPN", NotificationManager.IMPORTANCE_LOW))
        startForeground(1, Notification.Builder(this, "vpn").setContentTitle("WindBro is running")
            .setSmallIcon(android.R.drawable.ic_lock_lock).build())
        worker.execute {
            try {
                report("Connecting…")
                if (server == null) {
                    Libbox.setup(SetupOptions().also {
                        it.basePath = filesDir.path; it.workingPath = filesDir.path; it.tempPath = cacheDir.path
                    })
                    server = Libbox.newCommandServer(this, this).also { it.start() }
                }
                server!!.startOrReloadService(buildConfig(hosts.toList(), creds).toString(), OverrideOptions())
                report("Connected")
            } catch (e: Exception) { shutdown(); report("Failed: ${e.message}") }
        }
        return START_NOT_STICKY
    }

    private fun shutdown() {
        runCatching { server?.closeService() }
        runCatching { server?.close() }
        server = null
        tun?.close(); tun = null
        report("Disconnected")
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onRevoke() { worker.execute { shutdown() } }

    override fun openTun(options: TunOptions): Int {
        val b = Builder().setSession("WindBro").setMtu(options.getMTU())
        for (list in listOf(options.getInet4Address(), options.getInet6Address()))
            while (list.hasNext()) list.next().let { b.addAddress(it.address(), it.prefix()) }
        val dns = options.getDNSServerAddress()
        while (dns.hasNext()) b.addDnsServer(dns.next())
        b.addRoute("0.0.0.0", 0).addRoute("::", 0)
        b.addDisallowedApplication(packageName) // our API calls go direct
        tun = b.establish() ?: error("VPN permission missing")
        return tun!!.fd
    }

    override fun usePlatformAutoDetectInterfaceControl() = true
    override fun autoDetectInterfaceControl(fd: Int) { check(protect(fd)) { "protect failed" } }

    override fun startDefaultInterfaceMonitor(listener: InterfaceUpdateListener) {
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onLinkPropertiesChanged(n: Network, lp: LinkProperties) {
                val name = lp.interfaceName ?: return
                val index = JNetworkInterface.getByName(name)?.index ?: return
                listener.updateDefaultInterface(name, index, false, false)
            }
            override fun onLost(n: Network) = listener.updateDefaultInterface("", -1, false, false)
        }
        cm.registerDefaultNetworkCallback(cb) // our app is outside the VPN, so this is the real network
        callback = cb
    }
    override fun closeDefaultInterfaceMonitor(listener: InterfaceUpdateListener) {
        callback?.let { cm.unregisterNetworkCallback(it) }; callback = null
    }

    override fun getInterfaces(): NetworkInterfaceIterator {
        val items = JNetworkInterface.getNetworkInterfaces().toList().map { j ->
            io.nekohasekai.libbox.NetworkInterface().also {
                it.index = j.index; it.name = j.name; it.mtu = runCatching { j.mtu }.getOrDefault(1500)
                it.addresses = strings(j.interfaceAddresses.map { a ->
                    "${a.address.hostAddress!!.substringBefore('%')}/${a.networkPrefixLength}" })
                it.flags = if (j.isUp) 1 or 64 else 0 // IFF_UP | IFF_RUNNING
                it.type = Libbox.InterfaceTypeOther
                it.dnsServer = strings(emptyList()); it.gateway = strings(emptyList())
            }
        }.iterator()
        return object : NetworkInterfaceIterator {
            override fun hasNext() = items.hasNext()
            override fun next() = items.next()
        }
    }
    private fun strings(list: List<String>) = object : StringIterator {
        var i = 0
        override fun len() = list.size
        override fun hasNext() = i < list.size
        override fun next() = list[i++]
    }

    // Features this app doesn't use
    private fun no(): Nothing = throw UnsupportedOperationException()
    override fun localDNSTransport(): LocalDNSTransport? = null
    override fun findConnectionOwner(p: Int, sa: String?, sp: Int, da: String?, dp: Int): ConnectionOwner = no()
    override fun underNetworkExtension() = false
    override fun includeAllNetworks() = false
    override fun readWIFIState(): WIFIState? = null
    override fun clearDNSCache() {}
    override fun sendNotification(n: io.nekohasekai.libbox.Notification?) {}
    override fun cancelNotification(identifier: String?, typeID: Int) {}
    override fun startNeighborMonitor(l: NeighborUpdateListener?) {}
    override fun closeNeighborMonitor(l: NeighborUpdateListener?) {}
    override fun registerMyInterface(name: String?) {}
    override fun usePlatformShell() = false
    override fun checkPlatformShell() = no()
    override fun openShellSession(u: PlatformUser?, c: String?, e: StringIterator?, t: String?, r: Int, col: Int): ShellSession = no()
    override fun lookupUser(username: String?): PlatformUser = no()
    override fun lookupSFTPServer(): String = no()
    override fun readSystemSSHHostKey(): String = no()
    override fun tailscaleHostname() = ""
    override fun usePlatformBridge() = false
    override fun createBridge(o: BridgeOptions?): BridgeSession = no()
    override fun serviceStop() { worker.execute { shutdown() } }
    override fun serviceReload() {}
    override fun getSystemProxyStatus() = SystemProxyStatus()
    override fun setSystemProxyEnabled(enabled: Boolean) {}
    override fun triggerNativeCrash() {}
    override fun writeDebugMessage(message: String?) { android.util.Log.d("WindBro", message ?: "") }
    override fun connectSSHAgent(): Int = no()
}
