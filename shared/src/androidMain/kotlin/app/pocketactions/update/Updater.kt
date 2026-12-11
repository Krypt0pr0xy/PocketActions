package app.pocketactions.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Update-Hinweis aus dem Branch "apk" (scripts/publish-apk.sh). Installiert wird über den Browser:
 * eine App, die selbst APKs installiert, stuft Google Play Protect als schädlich ein (2026-12-11).
 */
object Updater {
    private const val VERSION_URL = "https://raw.githubusercontent.com/Krypt0pr0xy/PocketActions/apk/version.json"

    data class Release(val versionCode: Long, val buildId: Long, val versionName: String, val commit: String, val sha256: String, val url: String)

    fun installedCode(ctx: Context): Long = runCatching {
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).longVersionCode
    }.getOrDefault(0L)

    /** Zeitpunkt dieses Builds (Sekunden, von scripts/publish-apk.sh), 0 wenn unbekannt. */
    fun installedBuildId(ctx: Context): Long = runCatching {
        @Suppress("DEPRECATION")
        val ai = ctx.packageManager.getApplicationInfo(ctx.packageName, PackageManager.GET_META_DATA)
        ai.metaData?.get("pocketactions.buildId")?.toString()?.toLong() ?: 0L
    }.getOrDefault(0L)

    /** Release on the server if it is newer than the installed one, else null. Throws on network errors. */
    suspend fun check(ctx: Context): Release? = withContext(Dispatchers.IO) {
        val c = URL("$VERSION_URL?t=${System.currentTimeMillis()}").openConnection() as HttpURLConnection
        c.connectTimeout = 10_000; c.readTimeout = 10_000; c.useCaches = false
        try {
            if (c.responseCode != 200) error("HTTP ${c.responseCode}")
            val j = JSONObject(c.inputStream.bufferedReader().readText())
            val r = Release(j.getLong("versionCode"), j.optLong("buildId"), j.getString("versionName"), j.optString("commit"), j.optString("sha256"), j.getString("url"))
            if (!r.url.startsWith("https://")) error("bad url")
            val code = installedCode(ctx)
            if (r.versionCode > code || (r.versionCode == code && r.buildId > installedBuildId(ctx))) r else null
        } finally { c.disconnect() }
    }

    /** Opens the APK link in the browser: no install permission in the app (Play Protect). */
    fun open(ctx: Context, r: Release) {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(r.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
