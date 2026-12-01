package app.irminsul.companion

import android.content.Context
import android.os.Build
import android.util.Base64
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import io.github.muntashirakon.adb.AdbStream
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.Extension
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.cert.jcajce.JcaX509ExtensionUtils
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.math.BigInteger
import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.cert.Certificate
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPublicKey
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Date
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern

/** Narrow ADB helper: only pairs the user's selected device and runs a bounded logcat read. */
object WirelessAdbManager {
    private const val PREFS = "irminsul_wireless_adb"
    private const val PAIRED_KEY = "paired"
    private const val MAX_LOG_BYTES = 4 * 1024 * 1024
    private val lock = Any()
    @Volatile private var connection: IrminsulAdbConnection? = null
    private val urlPattern = Pattern.compile(
        "https?://[^\\s\\\"'<>]*(?:hoyoverse\\.com|mihoyo\\.com)/gacha_info/api/getGachaLog\\?[^\\s\\\"'<>]*authkey=[^\\s\\\"'<>]+",
        Pattern.CASE_INSENSITIVE
    )

    private fun manager(context: Context): IrminsulAdbConnection = synchronized(lock) {
        connection ?: IrminsulAdbConnection(context.applicationContext).also { connection = it }
    }

    fun hasKeys(context: Context): Boolean = File(context.filesDir, "adbkey").exists() &&
        File(context.filesDir, "adbkey-cert.der").exists() && File(context.filesDir, "adbkey.pub").exists()

    fun isPaired(context: Context): Boolean = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getBoolean(PAIRED_KEY, false)

    fun pair(context: Context, host: String, port: Int, code: String): Boolean {
        require(port in 1..65535) { "Pairing port is invalid" }
        require(code.matches(Regex("\\d{6}"))) { "Pairing code must be exactly six digits" }
        val adb = manager(context)
        val success = adb.pair(host.ifBlank { "127.0.0.1" }, port, code)
        if (success) context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(PAIRED_KEY, true).apply()
        return success
    }

    fun scanLogcat(context: Context, host: String?, port: Int?): JSONObjectResult {
        val adb = manager(context)
        val connected = if ((port ?: 0) > 0) {
            adb.connect(host?.ifBlank { "127.0.0.1" } ?: "127.0.0.1", port!!)
        } else {
            adb.connectTls(context.applicationContext, 12_000L)
        }
        if (!connected && !adb.isConnected) throw IllegalStateException("Wireless ADB did not connect. Check Wireless debugging and the connect port.")
        var stream: AdbStream? = null
        return try {
            // No arbitrary shell command is accepted from JavaScript; this is the only shell action.
            stream = adb.openStream("shell:logcat -d -t 4000")
            val log = readBounded(stream.openInputStream(), MAX_LOG_BYTES).replace("\\/", "/")
            val matcher = urlPattern.matcher(log)
            var mostRecent: String? = null
            while (matcher.find()) mostRecent = matcher.group().trimEnd(',', ';', ')', ']', '}')
            val lines = log.lineSequence().count()
            if (mostRecent == null) throw NoSuchElementException("No wish URL found in recent logcat. Open Genshin Impact → Wish History, then try again.")
            JSONObjectResult(mostRecent, host ?: "127.0.0.1", port ?: -1, lines)
        } finally {
            try { stream?.close() } catch (_: Exception) {}
            try { adb.disconnect() } catch (_: Exception) {}
        }
    }

    fun disconnect(context: Context) {
        try { connection?.disconnect() } catch (_: Exception) {}
    }

    fun resetKeys(context: Context) = synchronized(lock) {
        try { connection?.disconnect() } catch (_: Exception) {}
        connection = null
        listOf("adbkey", "adbkey.pub", "adbkey-cert.der").forEach { File(context.filesDir, it).delete() }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(PAIRED_KEY, false).apply()
    }

    data class JSONObjectResult(val wishUrl: String, val host: String, val port: Int, val linesScanned: Int)

    private class IrminsulAdbConnection(context: Context) : AbsAdbConnectionManager() {
        private val privateKey: PrivateKey
        private val certificate: X509Certificate

        init {
            setApi(Build.VERSION.SDK_INT)
            setTimeout(15, TimeUnit.SECONDS)
            val files = context.filesDir
            val keyFile = File(files, "adbkey")
            val certFile = File(files, "adbkey-cert.der")
            val publicFile = File(files, "adbkey.pub")
            val existing = try {
                if (!keyFile.exists() || !certFile.exists() || !publicFile.exists()) null else {
                    val key = KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(keyFile.readBytes()))
                    val cert = CertificateFactory.getInstance("X.509").generateCertificate(certFile.inputStream()) as X509Certificate
                    key to cert
                }
            } catch (_: Exception) { null }
            val pair = existing ?: generateAndPersist(files)
            privateKey = pair.first
            certificate = pair.second
        }

        override fun getPrivateKey(): PrivateKey = privateKey
        override fun getCertificate(): Certificate = certificate
        override fun getDeviceName(): String = "Irminsul-${Build.MODEL.take(32)}"

        private fun generateAndPersist(filesDir: File): Pair<PrivateKey, X509Certificate> {
            val generator = KeyPairGenerator.getInstance("RSA")
            generator.initialize(2048, SecureRandom())
            val keyPair = generator.generateKeyPair()
            val provider = BouncyCastleProvider()
            val now = System.currentTimeMillis()
            val subject = X500Name("CN=Irminsul Wireless ADB")
            val builder = JcaX509v3CertificateBuilder(
                subject, BigInteger(160, SecureRandom()).abs().max(BigInteger.ONE),
                Date(now - 86_400_000L), Date(now + 10L * 365 * 86_400_000L), subject, keyPair.public
            )
            builder.addExtension(Extension.subjectKeyIdentifier, false, JcaX509ExtensionUtils().createSubjectKeyIdentifier(keyPair.public))
            val signer = JcaContentSignerBuilder("SHA256withRSA").setProvider(provider).build(keyPair.private)
            val cert = JcaX509CertificateConverter().setProvider(provider).getCertificate(builder.build(signer))
            cert.verify(keyPair.public)
            writePrivate(filesDir, "adbkey", keyPair)
            writeBytes(filesDir, "adbkey-cert.der", cert.encoded)
            writeBytes(filesDir, "adbkey.pub", adbPublicKey(keyPair))
            return keyPair.private to cert
        }
    }

    private fun writePrivate(directory: File, name: String, pair: KeyPair) = writeBytes(directory, name, pair.private.encoded)
    private fun writeBytes(directory: File, name: String, bytes: ByteArray) {
        val target = File(directory, name)
        val temp = File(directory, "$name.tmp")
        temp.writeBytes(bytes)
        if (!temp.renameTo(target)) {
            temp.copyTo(target, overwrite = true)
            temp.delete()
        }
        target.setReadable(false, false)
        target.setWritable(false, false)
        target.setReadable(true, true)
        target.setWritable(true, true)
    }

    /** Serialize the ADB RSA public-key struct (2048-bit modulus) for adbkey.pub. */
    private fun adbPublicKey(pair: KeyPair): ByteArray {
        val rsa = pair.public as RSAPublicKey
        val modulus = rsa.modulus
        val wordBytes = 256
        val n0inv = BigInteger.ONE.shiftLeft(32).subtract(modulus.mod(BigInteger.ONE.shiftLeft(32)).modInverse(BigInteger.ONE.shiftLeft(32)))
            .mod(BigInteger.ONE.shiftLeft(32)).toLong()
        val rr = BigInteger.ONE.shiftLeft(4096).mod(modulus)
        val out = ByteArrayOutputStream(524)
        writeLeInt(out, 64)
        writeLeInt(out, n0inv)
        out.write(toLittleEndian(modulus, wordBytes))
        out.write(toLittleEndian(rr, wordBytes))
        writeLeInt(out, rsa.publicExponent.toLong())
        val base64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        return "$base64 Irminsul@${Build.MODEL.replace(' ', '_')}\n".toByteArray(StandardCharsets.UTF_8)
    }

    private fun toLittleEndian(number: BigInteger, length: Int): ByteArray {
        val big = number.toByteArray().let { if (it.size > 1 && it[0] == 0.toByte()) it.copyOfRange(1, it.size) else it }
        val out = ByteArray(length)
        for (i in 0 until minOf(big.size, length)) out[i] = big[big.size - 1 - i]
        return out
    }

    private fun writeLeInt(out: ByteArrayOutputStream, value: Long) {
        for (shift in 0..24 step 8) out.write(((value ushr shift) and 0xff).toInt())
    }

    private fun readBounded(input: InputStream, maxBytes: Int): String {
        input.use { stream ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (out.size() < maxBytes) {
                val count = stream.read(buffer, 0, minOf(buffer.size, maxBytes - out.size()))
                if (count <= 0) break
                out.write(buffer, 0, count)
            }
            return out.toString(Charsets.UTF_8.name())
        }
    }
}
