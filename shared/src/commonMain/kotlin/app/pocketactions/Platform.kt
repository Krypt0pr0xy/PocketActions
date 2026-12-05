package app.pocketactions

import kotlinx.coroutines.CoroutineDispatcher

/** Aktuelle Zeit in Millisekunden. */
expect fun nowMillis(): Long

/** Abstand der lokalen Zeitzone zu UTC zum Zeitpunkt [t] (ms). */
expect fun localOffsetMillis(t: Long): Int

expect val ioDispatcher: CoroutineDispatcher

class RawResponse(val code: Int, val body: ByteArray, val contentType: String?, val location: String? = null)

/** Ein einzelner GET ohne automatische Weiterleitung (gzip, Grössenlimit). */
expect fun httpOnce(url: String, timeoutMs: Int, maxBytes: Int, userAgent: String, acceptLanguage: String): RawResponse
