package app.pocketactions

import kotlin.math.abs
import kotlin.math.roundToLong

/** Formatierung (Schweizer Schreibweise) und kleine URL-Helfer – plattformunabhängig. */
object Fmt {
    /** 1299.9 -> "CHF 1'299.90" */
    fun chf(v: Double): String = "CHF " + num(v)

    /** 1299.9 -> "1'299.90" */
    fun num(v: Double): String {
        val cents = (abs(v) * 100).roundToLong()
        val whole = (cents / 100).toString().reversed().chunked(3).joinToString("'").reversed()
        val frac = (cents % 100).toString().padStart(2, '0')
        return (if (v < 0) "-" else "") + "$whole.$frac"
    }

    fun percent(v: Double, digits: Int = 1): String {
        val f = if (digits == 0) v.roundToLong().toString() else ((v * 10).roundToLong() / 10.0).toString()
        return f.removeSuffix(".0").let { if (digits > 0 && !it.contains('.')) "$it.0" else it }
    }

    private const val DAY = 86_400_000L

    /** Lokale Datumsbestandteile (Jahr, Monat, Tag, Stunde, Minute) zu einem Zeitstempel. */
    fun parts(t: Long): IntArray {
        val local = t + localOffsetMillis(t)
        val days = local.floorDiv(DAY)
        val msOfDay = local - days * DAY
        // Civil-from-days (Howard Hinnant)
        val z = days + 719468
        val era = z.floorDiv(146097L)
        val doe = z - era * 146097
        val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
        val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        val mp = (5 * doy + 2) / 153
        val d = (doy - (153 * mp + 2) / 5 + 1).toInt()
        val m = (if (mp < 10) mp + 3 else mp - 9).toInt()
        val y = (yoe + era * 400 + if (m <= 2) 1 else 0).toInt()
        return intArrayOf(y, m, d, (msOfDay / 3_600_000).toInt(), ((msOfDay / 60_000) % 60).toInt())
    }

    private val MONTHS = listOf("Jan", "Feb", "März", "Apr", "Mai", "Juni", "Juli", "Aug", "Sept", "Okt", "Nov", "Dez")

    private fun two(i: Int) = i.toString().padStart(2, '0')

    /** "4.12." */
    fun dayMonth(t: Long): String = parts(t).let { "${it[2]}.${it[1]}." }

    /** "4.12. 19:41" */
    fun dateTime(t: Long): String = parts(t).let { "${it[2]}.${it[1]}. ${two(it[3])}:${two(it[4])}" }

    /** "19:41" */
    fun time(t: Long): String = parts(t).let { "${two(it[3])}:${two(it[4])}" }

    /** "4. Dez 2026" */
    fun longDate(t: Long): String = parts(t).let { "${it[2]}. ${MONTHS[it[1] - 1]} ${it[0]}" }

    /** "Dez 26" */
    fun monthYear(t: Long): String = parts(t).let { "${MONTHS[it[1] - 1]} ${it[0] % 100}" }

    /** Query-Parameter kodieren (UTF-8, Leerzeichen als +). */
    fun encode(s: String): String = buildString {
        for (b in s.encodeToByteArray()) {
            val c = b.toInt() and 0xff
            when {
                c.toChar().isLetterOrDigit() && c < 128 || c.toChar() in "-_.~" -> append(c.toChar())
                c == ' '.code -> append('+')
                else -> append('%').append(c.toString(16).uppercase().padStart(2, '0'))
            }
        }
    }

    /** Host einer URL in Kleinbuchstaben (oder null). */
    fun host(url: String): String? {
        val m = Regex("^https?://([^/?#:]+)", RegexOption.IGNORE_CASE).find(url.trim()) ?: return null
        return m.groupValues[1].lowercase()
    }

    /** Pfad einer URL ohne Query/Fragment. */
    fun path(url: String): String {
        val rest = url.trim().replace(Regex("^https?://[^/?#]+", RegexOption.IGNORE_CASE), "")
        val p = rest.substringBefore('?').substringBefore('#')
        return p.ifEmpty { "/" }
    }

    /** Relative Links auflösen ("/x", "//host/x", "x", "https://..."). */
    fun resolve(base: String, href: String): String {
        val h = href.trim()
        if (h.startsWith("http://", true) || h.startsWith("https://", true)) return h
        val scheme = base.substringBefore("://", "https")
        if (h.startsWith("//")) return "$scheme:$h"
        val origin = Regex("^(https?://[^/?#]+)", RegexOption.IGNORE_CASE).find(base)?.groupValues?.get(1) ?: return h
        if (h.startsWith("/")) return origin + h
        val dir = path(base).substringBeforeLast('/', "")
        return "$origin$dir/$h"
    }

    /** Erste URL aus einem geteilten Text ("Schau mal: https://..."). */
    fun extractUrl(text: String): String? = Regex("""https?://[^\s<>"]+""").find(text)?.value
}
