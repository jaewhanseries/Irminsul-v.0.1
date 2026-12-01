package app.irminsul.companion

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.app.NotificationManager
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput

class IrminsulPairingReplyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_PAIR) return
        val pending = goAsync()
        val reply = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(KEY_REPLY)?.toString().orEmpty().trim()
        Thread {
            try {
                val match = Regex("^(\\d{1,5})\\s+(\\d{6})$").matchEntire(reply)
                    ?: throw IllegalArgumentException("Reply with the pairing port, a space, and the six-digit code (example: 37412 482910).")
                val port = match.groupValues[1].toInt()
                val code = match.groupValues[2]
                val prefs = context.getSharedPreferences("irminsul_wireless_adb", Context.MODE_PRIVATE)
                val host = prefs.getString("last_pairing_host", null) ?: "127.0.0.1"
                val success = WirelessAdbManager.pair(context, host, port, code)
                if (!success) throw IllegalStateException("Android rejected that code. Generate a fresh pairing code and try again.")
                showResult(context, "Paired successfully", "Irminsul's ADB key is now trusted on this device.", true)
            } catch (e: Exception) {
                showResult(context, "Pairing failed", e.message ?: "Check the port and fresh six-digit code.", false)
            } finally {
                pending.finish()
            }
        }.start()
    }

    private fun showResult(context: Context, title: String, message: String, success: Boolean) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle("Irminsul · $title")
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setAutoCancel(true)
            .setOngoing(false)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        manager.notify(NOTIFICATION_ID, notification)
    }

    companion object {
        const val ACTION_PAIR = "app.irminsul.companion.action.PAIR_ADB"
        const val KEY_REPLY = "adb_pair_reply"
        const val CHANNEL_ID = "irminsul-adb-pairing"
        const val NOTIFICATION_ID = 31872
    }
}
