package app.pocketactions.net

import app.pocketactions.Fmt
import app.pocketactions.httpOnce

/** Einfaches HTTP-GET (Plattform-Transport, folgt Weiterleitungen, gzip, Grössenlimit). */
object Http {
    const val UA = "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    private const val ACCEPT_LANGUAGE = "de-CH,de;q=0.9,en;q=0.6"

    class Response(val code: Int, val body: ByteArray, val contentType: String?) {
        fun text(): String = body.decodeToString().removePrefix("﻿")
    }

    /** Nur Web-Links (keine file:, intent:, javascript: …). */
    fun isWebUrl(url: String?): Boolean =
        url != null && url.length < 4096 && (url.startsWith("https://", true) || url.startsWith("http://", true)) && url.none { it.isWhitespace() }

    fun get(url: String, timeoutMs: Int = 20_000, maxBytes: Int = 6_000_000): Response {
        var u = url
        repeat(6) {
            require(isWebUrl(u)) { "Kein Web-Link" }
            val r = httpOnce(u, timeoutMs, maxBytes, UA, ACCEPT_LANGUAGE)
            if (r.code in 300..399) {
                val loc = r.location ?: return Response(r.code, ByteArray(0), null)
                u = Fmt.resolve(u, loc)
                return@repeat
            }
            return Response(r.code, r.body, r.contentType)
        }
        throw okio.IOException("Zu viele Weiterleitungen")
    }
}
