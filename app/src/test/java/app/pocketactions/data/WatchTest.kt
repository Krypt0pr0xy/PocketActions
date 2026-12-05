package app.pocketactions.data

import app.pocketactions.net.Http
import app.pocketactions.net.Scraper
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Beobachtete Kategorien: laden, filtern, neue Treffer melden, speichern. */
class WatchTest {
    private fun tile(id: Int, name: String, price: String, regular: String? = null) =
        """<div><a href="/werkzeug/akkuschrauber/x-$id/p/$id"><img alt="$name" src="/i/$id.jpg"></a><span>$name</span><span>$price</span>${regular?.let { "<s>statt $it</s>" } ?: ""}</div>"""

    private var page = ""
    private val scraper = Scraper { _ -> Http.Response(200, ("<html><body>$page</body></html>").encodeToByteArray(), "text/html") }

    @Test fun refreshFilterAndNotify() = runBlocking {
        val store = Store(kotlin.io.path.createTempDirectory().toFile())
        val monitor = PriceMonitor(store, scraper, clock = { 1000L })
        val s = Settings(enabledShops = setOf("obi"))
        page = tile(100001, "Einhell Akkuschrauber TE", "49.95", "79.95") + tile(100002, "Bosch IXO", "59.95") + tile(100003, "Einhell Bohrer", "19.95", "29.95")
        val id = store.insertWatch(Watch(0, "Einhell OBI", shopId = "obi", url = "https://www.obi.ch/werkzeug/", brand = "Einhell"))
        val (w1, n1) = monitor.refreshWatch(store.watch(id)!!, s)
        assertEquals(2, w1.hits.size)
        assertEquals(49.95, w1.hits.first().price!!, 0.001)
        assertEquals(79.95, w1.hits.first().regularPrice!!, 0.001)
        assertNull(n1)                      // erste Prüfung meldet nichts
        assertEquals(0, w1.newCount)

        page += tile(100004, "Einhell Säge", "99.95")
        val (w2, n2) = monitor.refreshWatch(store.watch(id)!!, s)
        assertEquals(3, w2.hits.size)
        assertEquals(1, w2.newCount)
        assertNotNull(n2)
        assertTrue(n2!!.title.startsWith("1 neue Treffer"))

        // gespeichert und wieder geladen
        val reloaded = Store(store.let { kotlin.io.path.createTempDirectory().toFile() })
        val again = store.watch(id)!!
        assertEquals(3, again.hits.size)
        assertEquals(setOf("Einhell"), again.hits.mapNotNull { Facets.brand(it.name) }.toSet())

        // nur reduzierte
        val (w3, _) = monitor.refreshWatch(again.copy(onlyReduced = true), s)
        assertEquals(2, w3.hits.size)
        assertTrue(reloaded.watches().isEmpty())
    }

    @Test fun searchWatchSkipsBrowserOnlyShops() = runBlocking {
        val store = Store(kotlin.io.path.createTempDirectory().toFile())
        val monitor = PriceMonitor(store, scraper)
        page = tile(200001, "Einhell Akkuschrauber", "49.95")
        val id = store.insertWatch(Watch(0, "Akkuschrauber", query = "Akkuschrauber"))
        val (w, _) = monitor.refreshWatch(store.watch(id)!!, Settings(enabledShops = setOf("obi", "fust")))
        assertEquals(listOf("obi"), w.hits.map { it.shopId }.distinct())
    }
}
