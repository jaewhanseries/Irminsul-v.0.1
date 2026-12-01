package app.irminsul.companion

import android.content.Intent
import android.net.Uri
import com.getcapacitor.*
import com.getcapacitor.annotation.CapacitorPlugin
import java.io.InputStreamReader

@CapacitorPlugin(name = "IrminsulShare")
class IrminsulSharePlugin : Plugin() {
    private val wishPattern = Regex("https?://(?:public-operation-hk4e-sg\\.hoyoverse\\.com|webstatic-sea\\.hoyoverse\\.com)[^\\s\"'<>]+", RegexOption.IGNORE_CASE)

    @PluginMethod
    fun getSharedContent(call: PluginCall) {
        val intent = activity.intent
        val payload = readPayload(intent)
        if (intent.action == Intent.ACTION_SEND || intent.action == Intent.ACTION_VIEW) {
            intent.removeExtra(Intent.EXTRA_TEXT)
            intent.removeExtra(Intent.EXTRA_STREAM)
            intent.data = null
            intent.action = Intent.ACTION_MAIN
            activity.intent = intent
        }
        call.resolve(payload)
    }

    override fun handleOnNewIntent(intent: Intent) {
        if (intent.action == Intent.ACTION_SEND || intent.action == Intent.ACTION_VIEW) {
            notifyListeners("wishUrlDetected", readPayload(intent))
        }
    }

    private fun readPayload(intent: Intent?): JSObject {
        val result = JSObject()
        if (intent == null) {
            result.put("text", "")
            result.put("wishUrl", "")
            return result
        }
        val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty()
        val uri: Uri? = when {
            intent.action == Intent.ACTION_VIEW -> intent.data
            android.os.Build.VERSION.SDK_INT >= 33 -> intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            else -> {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
        }
        val content = if (uri != null && text.isBlank()) readBounded(uri) else ""
        // Android traces sometimes serialize escaped slashes (https:\\/\\/); normalize before matching.
        val combined = (text + "\n" + content).replace("\\/", "/")
        val match = wishPattern.find(combined)?.value.orEmpty().trimEnd(',', ';', ')', ']', '}')
        result.put("text", combined.take(2_000_000))
        result.put("uri", uri?.toString().orEmpty())
        result.put("wishUrl", match)
        return result
    }

    private fun readBounded(uri: Uri): String {
        return try {
            val input = activity.contentResolver.openInputStream(uri) ?: return ""
            input.use { stream ->
                val reader = InputStreamReader(stream, Charsets.UTF_8)
                val buffer = CharArray(8192)
                val out = StringBuilder()
                while (out.length < 2_000_000) {
                    val count = reader.read(buffer)
                    if (count <= 0) break
                    val remaining = 2_000_000 - out.length
                    out.append(buffer, 0, minOf(count, remaining))
                }
                out.toString()
            }
        } catch (_: Exception) {
            ""
        }
    }
}
