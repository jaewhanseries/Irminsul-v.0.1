package app.irminsul.companion

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import com.getcapacitor.*
import com.getcapacitor.annotation.CapacitorPlugin
import com.getcapacitor.annotation.Permission
import com.getcapacitor.annotation.PermissionCallback
import java.util.concurrent.Executors

@CapacitorPlugin(
    name = "WirelessAdb",
    permissions = [
        Permission(alias = "notifications", strings = [Manifest.permission.POST_NOTIFICATIONS]),
        Permission(alias = "nearbyWifi", strings = [Manifest.permission.NEARBY_WIFI_DEVICES])
    ]
)
class WirelessAdbPlugin : Plugin() {
    private val executor = Executors.newSingleThreadExecutor()
    private val discoveries = mutableMapOf<String, NsdManager.DiscoveryListener>()
    private val pairType = "_adb-tls-pairing._tcp."
    private val connectType = "_adb-tls-connect._tcp."

    @PluginMethod
    fun getAdbStatus(call: PluginCall) {
        val ret = JSObject()
        ret.put("paired", WirelessAdbManager.isPaired(context))
        ret.put("hasKeys", WirelessAdbManager.hasKeys(context))
        ret.put("connected", false)
        call.resolve(ret)
    }

    @PluginMethod
    fun startDiscovery(call: PluginCall) {
        if (Build.VERSION.SDK_INT >= 33 && getPermissionState("nearbyWifi") != PermissionState.GRANTED) {
            requestPermissionForAlias("nearbyWifi", call, "nearbyWifiPermissionResult")
            return
        }
        beginDiscovery(call)
    }

    @PermissionCallback
    private fun nearbyWifiPermissionResult(call: PluginCall) {
        if (Build.VERSION.SDK_INT < 33 || getPermissionState("nearbyWifi") == PermissionState.GRANTED) beginDiscovery(call)
        else call.reject("Allow Nearby devices access for local Wireless Debugging mDNS discovery, or enter ports manually.")
    }

    private fun beginDiscovery(call: PluginCall) {
        try {
            val manager = context.getSystemService(Context.NSD_SERVICE) as NsdManager
            listOf(pairType, connectType).forEach { type ->
                if (discoveries.containsKey(type)) return@forEach
                val listener = object : NsdManager.DiscoveryListener {
                    override fun onDiscoveryStarted(serviceType: String) = Unit
                    override fun onServiceFound(service: NsdServiceInfo) {
                        if (service.serviceType.contains("_adb-tls-pairing") || service.serviceType.contains("_adb-tls-connect")) {
                            try {
                                manager.resolveService(service, object : NsdManager.ResolveListener {
                                    override fun onResolveFailed(si: NsdServiceInfo, errorCode: Int) = Unit
                                    override fun onServiceResolved(si: NsdServiceInfo) {
                                        val serviceKind = if (si.serviceType.contains("_adb-tls-pairing")) "pairing" else "connect"
                                        val host = si.host?.hostAddress ?: si.host?.hostName ?: "127.0.0.1"
                                        val prefs = context.getSharedPreferences("irminsul_wireless_adb", Context.MODE_PRIVATE)
                                        prefs.edit().putString("last_${serviceKind}_host", host).putInt("last_${serviceKind}_port", si.port).apply()
                                        val event = JSObject()
                                        event.put("kind", serviceKind)
                                        event.put("serviceType", si.serviceType)
                                        event.put("name", si.serviceName)
                                        event.put("host", host)
                                        event.put("port", si.port)
                                        notifyListeners("adbServiceDiscovered", event)
                                    }
                                })
                            } catch (_: Exception) { }
                        }
                    }
                    override fun onServiceLost(service: NsdServiceInfo) = Unit
                    override fun onDiscoveryStopped(serviceType: String) { discoveries.remove(serviceType) }
                    override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                        discoveries.remove(serviceType)
                        val event = JSObject(); event.put("error", "mDNS discovery failed ($errorCode)")
                        notifyListeners("adbDiscoveryError", event)
                    }
                    override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) { discoveries.remove(serviceType) }
                }
                discoveries[type] = listener
                manager.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, listener)
            }
            call.resolve()
        } catch (e: Exception) {
            call.reject("Could not start Wireless Debugging discovery: ${e.message}")
        }
    }

    @PluginMethod
    fun openDeveloperOptions(call: PluginCall) {
        try {
            val intent = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            activity.startActivity(intent)
            call.resolve()
        } catch (_: Exception) {
            try { activity.startActivity(Intent(Settings.ACTION_SETTINGS)); call.resolve() }
            catch (e: Exception) { call.reject("Could not open Android Developer Options: ${e.message}") }
        }
    }

    @PluginMethod
    fun startNotificationPairing(call: PluginCall) {
        if (Build.VERSION.SDK_INT >= 33 && getPermissionState("notifications") != PermissionState.GRANTED) {
            requestPermissionForAlias("notifications", call, "notificationPermissionResult")
            return
        }
        postPairingNotification(call)
    }

    @PermissionCallback
    private fun notificationPermissionResult(call: PluginCall) {
        if (Build.VERSION.SDK_INT < 33 || getPermissionState("notifications") == PermissionState.GRANTED) postPairingNotification(call)
        else call.reject("Allow notifications for Irminsul so the pairing reply can be entered while Android Settings stays open.")
    }

    private fun postPairingNotification(call: PluginCall) {
        try {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channelId = "irminsul-adb-pairing"
            if (Build.VERSION.SDK_INT >= 26 && manager.getNotificationChannel(channelId) == null) {
                manager.createNotificationChannel(NotificationChannel(channelId, "Wireless ADB pairing", NotificationManager.IMPORTANCE_HIGH))
            }
            val reply = RemoteInput.Builder(IrminsulPairingReplyReceiver.KEY_REPLY)
                .setLabel("Pairing port and 6-digit code")
                .build()
            val intent = Intent(context, IrminsulPairingReplyReceiver::class.java).setAction(IrminsulPairingReplyReceiver.ACTION_PAIR)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
            val pending = PendingIntent.getBroadcast(context, 31872, intent, flags)
            val action = NotificationCompat.Action.Builder(android.R.drawable.ic_menu_send, "Pair", pending)
                .addRemoteInput(reply)
                .setAllowGeneratedReplies(false)
                .build()
            val notification = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
                .setContentTitle("Irminsul · Wireless Debugging")
                .setContentText("Keep Android's pairing dialog open, then reply: port space 6-digit code")
                .setStyle(NotificationCompat.BigTextStyle().bigText("Open Developer Options → Wireless debugging → Pair device with pairing code. Keep that dialog open, pull down notifications, and reply with the pairing port and 6-digit code, for example: 37412 482910."))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setOngoing(false)
                .addAction(action)
                .build()
            manager.notify(IrminsulPairingReplyReceiver.NOTIFICATION_ID, notification)
            val ret = JSObject(); ret.put("started", true)
            call.resolve(ret)
        } catch (e: Exception) {
            call.reject("Could not post pairing notification: ${e.message}")
        }
    }

    @PluginMethod
    fun pairWirelessAdb(call: PluginCall) {
        val port = call.getInt("port") ?: return call.reject("Enter the pairing port shown by Android")
        val code = call.getString("pairingCode") ?: return call.reject("Enter the six-digit pairing code")
        val prefs = context.getSharedPreferences("irminsul_wireless_adb", Context.MODE_PRIVATE)
        val host = call.getString("host")?.takeIf { it.isNotBlank() }
            ?: prefs.getString("last_pairing_host", null) ?: "127.0.0.1"
        executor.execute {
            try {
                val ok = WirelessAdbManager.pair(context, host, port, code)
                if (!ok) throw IllegalStateException("Android did not accept the pairing code. It may have expired; create a fresh code and retry.")
                val event = JSObject(); event.put("paired", true); event.put("host", host); event.put("port", port)
                notifyListeners("adbPairingStatus", event)
                call.resolve(event)
            } catch (e: Exception) {
                val event = JSObject(); event.put("paired", false); event.put("message", e.message ?: "Pairing failed")
                notifyListeners("adbPairingStatus", event)
                call.reject(e.message ?: "Wireless ADB pairing failed")
            }
        }
    }

    @PluginMethod
    fun connectAndExtractWishUrl(call: PluginCall) {
        val suppliedPort = call.getInt("connectPort") ?: 0
        val prefs = context.getSharedPreferences("irminsul_wireless_adb", Context.MODE_PRIVATE)
        val port = if (suppliedPort > 0) suppliedPort else prefs.getInt("last_connect_port", 0)
        val host = call.getString("host")?.takeIf { it.isNotBlank() }
            ?: prefs.getString("last_connect_host", null)
        executor.execute {
            try {
                val result = WirelessAdbManager.scanLogcat(context, host, port.takeIf { it > 0 })
                val event = JSObject()
                event.put("wishUrl", result.wishUrl)
                event.put("host", result.host)
                event.put("port", result.port)
                event.put("linesScanned", result.linesScanned)
                notifyListeners("wishUrlExtracted", event)
                call.resolve(event)
            } catch (e: Exception) {
                val event = JSObject(); event.put("message", e.message ?: "No wish URL found")
                notifyListeners("adbConnectError", event)
                call.reject(e.message ?: "Could not connect to Wireless ADB")
            }
        }
    }

    @PluginMethod
    fun resetAdbKeys(call: PluginCall) {
        executor.execute { WirelessAdbManager.resetKeys(context); call.resolve() }
    }

    @PluginMethod
    fun disconnect(call: PluginCall) {
        WirelessAdbManager.disconnect(context)
        call.resolve()
    }
}
