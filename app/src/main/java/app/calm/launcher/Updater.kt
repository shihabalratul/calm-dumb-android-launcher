package app.calm.launcher

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.Executors

data class Release(val version: String, val url: String, val sha256: String?)

/**
 * Updates from this project's GitHub releases. A downloaded file is used only if it is this app, newer,
 * and signed with the same key as the copy already installed. Android then checks the key again and asks the user.
 */
object Updater {
    private const val LATEST = "https://api.github.com/repos/shihabalratul/calm-dumb-android-launcher/releases/latest"
    private val API = setOf("api.github.com")
    private val FILES = setOf("github.com", "objects.githubusercontent.com", "release-assets.githubusercontent.com")
    private const val MAX_BYTES = 50L * 1024 * 1024
    private const val DAY_MS = 24 * 60 * 60_000L
    private val net = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    @Volatile var available: Release? = null; private set
    var busy = false; private set

    fun version(ctx: Context): String = ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "0"

    fun checkDaily(ctx: Context, done: () -> Unit) {
        val now = System.currentTimeMillis()
        if (!Store.autoUpdate || now - Store.updateCheckedAt in 0 until DAY_MS) return
        check(ctx) { if (available != null) done() }
    }

    /** [done] gets a short line to show. */
    fun check(ctx: Context, done: (String) -> Unit) {
        val mine = version(ctx)
        net.execute {
            val message = try {
                val found = parse(Net.text(LATEST, API))
                available = found?.takeIf { isNewer(it.version, mine) }
                available?.let { "${it.version} available" } ?: "Up to date"
            } catch (_: Net.NotFound) { available = null; "Up to date" // nothing released yet
            } catch (_: IOException) { "Couldn't check"
            } catch (_: JSONException) { "Couldn't check" }
            main.post { if (message != "Couldn't check") Store.updateCheckedAt = System.currentTimeMillis(); done(message) }
        }
    }

    private fun parse(json: String): Release? {
        val r = JSONObject(json)
        val files = r.getJSONArray("assets")
        for (i in 0 until files.length()) {
            val f = files.getJSONObject(i)
            if (!f.getString("name").endsWith(".apk")) continue
            val digest = f.optString("digest").takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:")
            return Release(r.getString("tag_name").removePrefix("v").take(20), f.getString("browser_download_url"), digest)
        }
        return null
    }

    fun downloadAndInstall(ctx: Context, release: Release, say: (String) -> Unit) {
        if (busy) return
        busy = true
        val app = ctx.applicationContext
        net.execute {
            val file = File(app.cacheDir, "update.apk")
            val message = try {
                val sum = MessageDigest.getInstance("SHA-256")
                var shown = -1L
                file.outputStream().use { out ->
                    val both = object : java.io.OutputStream() {
                        override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)
                        override fun write(b: ByteArray, off: Int, len: Int) { sum.update(b, off, len); out.write(b, off, len) }
                    }
                    Net.fetch(release.url, FILES, MAX_BYTES, both) { n ->
                        val kb = n / 100_000
                        if (kb != shown) { shown = kb; main.post { say("Downloading, ${kb / 10}.${kb % 10} MB") } }
                    }
                }
                val got = sum.digest().joinToString("") { "%02x".format(it) }
                if (release.sha256 != null && !got.equals(release.sha256, ignoreCase = true)) "The download was damaged. Try again."
                else problemWith(app, file) ?: run { install(app, file); "Waiting for your OK" }
            } catch (_: IOException) { "Couldn't download the update" } finally { file.delete() }
            main.post { busy = false; say(message) }
        }
    }

    /** Null if [file] is a newer copy of this app from the same author. */
    private fun problemWith(ctx: Context, file: File): String? {
        val pm = ctx.packageManager
        val theirs = pm.getPackageArchiveInfo(file.path, PackageManager.GET_SIGNING_CERTIFICATES) ?: return "That file isn't an app"
        val mine = pm.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        return when {
            theirs.packageName != mine.packageName -> "That file is a different app"
            signers(theirs).isEmpty() || signers(theirs) != signers(mine) -> "Refused: it isn't signed by the author of this app"
            theirs.longVersionCode <= mine.longVersionCode -> "Up to date"
            else -> null
        }
    }

    private fun signers(p: PackageInfo): Set<String> =
        p.signingInfo?.apkContentsSigners.orEmpty().map { it.toCharsString() }.toSet()

    private fun install(ctx: Context, file: File) {
        val installer = ctx.packageManager.packageInstaller
        installer.mySessions.forEach { try { installer.abandonSession(it.sessionId) } catch (_: SecurityException) { } }
        val how = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        how.setAppPackageName(ctx.packageName)
        how.setSize(file.length())
        val id = installer.createSession(how)
        installer.openSession(id).use { s ->
            s.openWrite("app", 0, file.length()).use { out -> file.inputStream().use { it.copyTo(out) }; s.fsync(out) }
            // Has to be mutable so Android can add the result. It can only reach our own private receiver.
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (android.os.Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
            s.commit(PendingIntent.getBroadcast(ctx, 0, Intent(ctx, UpdateReceiver::class.java), flags).intentSender)
        }
    }
}

class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        when (i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> @Suppress("DEPRECATION")
                i.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)?.let { ctx.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            PackageInstaller.STATUS_SUCCESS, PackageInstaller.STATUS_FAILURE_ABORTED -> {}
            else -> Toast.makeText(ctx, "The update couldn't be installed", Toast.LENGTH_LONG).show()
        }
    }
}
