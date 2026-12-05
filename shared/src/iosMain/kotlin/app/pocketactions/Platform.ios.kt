package app.pocketactions

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import platform.Foundation.NSData
import platform.Foundation.NSDate
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSTimeZone
import platform.Foundation.NSURL
import platform.Foundation.NSURLSession
import platform.Foundation.NSURLSessionConfiguration
import platform.Foundation.dataTaskWithRequest
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.Foundation.localTimeZone
import platform.Foundation.setValue
import platform.Foundation.timeIntervalSince1970
import platform.darwin.DISPATCH_TIME_FOREVER
import platform.darwin.dispatch_semaphore_create
import platform.darwin.dispatch_semaphore_signal
import platform.darwin.dispatch_semaphore_wait
import platform.posix.memcpy

actual fun nowMillis(): Long = (NSDate().timeIntervalSince1970 * 1000.0).toLong()

actual fun localOffsetMillis(t: Long): Int =
    NSTimeZone.localTimeZone.secondsFromGMTForDate(NSDate.dateWithTimeIntervalSince1970(t / 1000.0)).toInt() * 1000

actual val ioDispatcher: CoroutineDispatcher = Dispatchers.IO

/**
 * NSURLSession, called from a background thread and waited for with a semaphore (the callers run on [ioDispatcher]).
 * NSURLSession follows redirects itself and only to http(s); App Transport Security allows only https.
 */
@OptIn(ExperimentalForeignApi::class)
/** No cookies, cache or credentials kept between requests (privacy, like the Android transport). */
private val session: NSURLSession by lazy { NSURLSession.sessionWithConfiguration(NSURLSessionConfiguration.ephemeralSessionConfiguration) }

actual fun httpOnce(url: String, timeoutMs: Int, maxBytes: Int, userAgent: String, acceptLanguage: String): RawResponse {
    val nsUrl = NSURL.URLWithString(url) ?: throw okio.IOException("bad URL")
    val req = NSMutableURLRequest(uRL = nsUrl)
    req.setTimeoutInterval(timeoutMs / 1000.0)
    req.setValue(userAgent, forHTTPHeaderField = "User-Agent")
    req.setValue(acceptLanguage, forHTTPHeaderField = "Accept-Language")
    val sem = dispatch_semaphore_create(0)
    var result: RawResponse? = null
    var error: String? = null
    val task = session.dataTaskWithRequest(req) { data, response, err ->
        val http = response as? NSHTTPURLResponse
        if (http == null) {
            error = err?.localizedDescription ?: "no response"
        } else {
            val type = http.allHeaderFields.entries.firstOrNull { (it.key as? String).equals("Content-Type", true) }?.value as? String
            result = RawResponse(http.statusCode.toInt(), data?.toByteArray(maxBytes) ?: ByteArray(0), type)
        }
        dispatch_semaphore_signal(sem)
    }
    task.resume()
    dispatch_semaphore_wait(sem, DISPATCH_TIME_FOREVER)
    return result ?: throw okio.IOException(error ?: "network error")
}

@OptIn(ExperimentalForeignApi::class)
internal fun NSData.toByteArray(max: Int = Int.MAX_VALUE): ByteArray {
    val n = minOf(length.toLong(), max.toLong()).toInt()
    if (n == 0) return ByteArray(0)
    val out = ByteArray(n)
    out.usePinned { memcpy(it.addressOf(0), bytes, n.toULong()) }
    return out
}
