package app.pocketactions.data

import app.pocketactions.Fmt
import app.pocketactions.net.Scraper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ParserTest {
    private fun page(name: String) = javaClass.classLoader!!.getResource("pages/$name")!!.readText()

    @Test fun prices() {
        assertEquals(749.0, Scraper.parsePrice("749")!!, 0.001)
        assertEquals(1299.9, Scraper.parsePrice("1'299.90")!!, 0.001)
        assertEquals(1299.0, Scraper.parsePrice("CHF 1 299.–")!!, 0.001)
        assertEquals(12.5, Scraper.parsePrice("12,50")!!, 0.001)
        assertEquals(1299.9, Scraper.parsePrice("1.299,90")!!, 0.001)
        assertNull(Scraper.parsePrice(""))
        assertNull(Scraper.parsePrice("0"))
    }

    @Test fun format() {
        assertEquals("CHF 1'299.90", Fmt.chf(1299.9))
        assertEquals("CHF 199.00", Fmt.chf(199.0))
        assertEquals("CHF 0.05", Fmt.chf(0.05))
        assertEquals("https://www.brack.ch/x-1", Fmt.resolve("https://www.brack.ch/search?q=1", "/x-1"))
        assertEquals("https://cdn.x.ch/a.jpg", Fmt.resolve("https://www.brack.ch/a", "//cdn.x.ch/a.jpg"))
        assertEquals("Sony+WH-1000XM5", Fmt.encode("Sony WH-1000XM5"))
        assertEquals("%C3%A4", Fmt.encode("ä"))
        assertEquals("https://www.galaxus.ch/de/s1/product/x-123", Fmt.extractUrl("Schau mal: https://www.galaxus.ch/de/s1/product/x-123 toll"))
    }

    @Test fun shops() {
        assertEquals("brack", Shops.forUrl("https://www.brack.ch/apple-ipad-2080526")?.id)
        assertEquals("galaxus", Shops.forUrl("https://galaxus.ch/de/s1/product/x-1")?.id)
        assertNull(Shops.forUrl("https://www.amazon.de/x"))
        assertTrue(Shops.byId("brack")!!.productLink.matches("/apple-ipad-air-11-m4-wifi-2026-256-gb-blau-2080526"))
        assertTrue(Shops.byId("mediamarkt")!!.productLink.matches("/de/product/_sony-wh-1000xm5-2129517.html"))
        assertTrue(Shops.byId("galaxus")!!.productLink.matches("/de/s1/product/sony-wh-1000xm5-kopfhoerer-12345678"))
    }

    @Test fun productPage() {
        val p = Scraper.parseProductPage(page("mediamarkt_product.html"), "https://www.mediamarkt.ch/de/product/_sony-wh-1000xm5-2129517.html")
        println(p)
        assertNotNull(p.price)
        assertNotNull(p.name)
        assertTrue(p.name!!.contains("SONY", true))
        assertEquals(13, p.gtin?.length)
        assertTrue(p.imageUrl!!.startsWith("https://"))
    }

    @Test fun jsonLdProduct() {
        val html = """<html><head><script type="application/ld+json">{"@context":"https://schema.org","@graph":[{"@type":"BreadcrumbList"},
            {"@type":"Product","name":"Testartikel | Galaxus","gtin13":"0123456789012","image":["https://img/x.jpg"],
            "offers":{"@type":"Offer","price":"1'099.00","availability":"https://schema.org/InStock",
            "priceSpecification":[{"@type":"UnitPriceSpecification","priceType":"https://schema.org/StrikethroughPrice","price":1299}]}}]}</script></head></html>"""
        val p = Scraper.parseProductPage(html, "https://www.galaxus.ch/de/s1/product/x-1")
        assertEquals("Testartikel", p.name)
        assertEquals(1099.0, p.price!!, 0.001)
        assertEquals(1299.0, p.regularPrice!!, 0.001)
        assertEquals("0123456789012", p.gtin)
        assertTrue(p.available)
    }

    @Test fun listing() {
        val hits = Scraper.parseListingPage(page("mediamarkt_search.html"), Shops.byId("mediamarkt")!!, 10)
        hits.forEach(::println)
        assertTrue(hits.size >= 3)
        assertTrue(hits.all { it.url.startsWith("https://www.mediamarkt.ch/de/product/_") })
        assertTrue(hits.count { it.price != null } >= 3)
        assertTrue(hits.count { !it.name.isNullOrEmpty() } >= 3)
    }

    @Test fun fust() {
        val shop = Shops.byId("fust")!!
        assertEquals("fust", Shops.forUrl("https://www.fust.ch/haushalt/x/bosch-wan282f4ch-/p/10817140")?.id)
        assertTrue(shop.productLink.matches("/handy-pc-tablet/pc-zubehoer-computer-zubehoer/computer-maus-presenter/logitech-mx-anywhere-3s-graphite-/p/10772302"))
        val p = Scraper.parseProductPage(page("fust_product.html"), "https://www.fust.ch/handy-pc-tablet/pc-zubehoer-computer-zubehoer/computer-maus-presenter/logitech-mx-anywhere-3s-graphite-/p/10772302")
        println(p)
        assertEquals("Logitech MX Anywhere 3S Graphite", p.name)
        assertEquals(54.95, p.price!!, 0.001)
        assertEquals("5099206111721", p.gtin)
        assertTrue(p.available)
        assertTrue(p.imageUrl!!.startsWith("https://www.fust.ch/"))
        val hits = Scraper.parseListingPage(page("fust_deals.html"), shop, 30)
        hits.forEach(::println)
        assertTrue(hits.size >= 5)
        assertTrue(hits.all { it.url.startsWith("https://www.fust.ch/") && "/p/" in it.url && !it.name.isNullOrEmpty() })
    }

    @Test fun shopFilter() {
        assertEquals(23, Shops.all.size)
        assertEquals(Shops.all.size, Shops.all.map { it.id }.toSet().size)
        assertTrue(app.pocketactions.data.ShopFilter.STORE.accepts(Shops.byId("jumbo")!!))
        assertTrue(!app.pocketactions.data.ShopFilter.STORE.accepts(Shops.byId("brack")!!))
        assertTrue(app.pocketactions.data.ShopFilter.ONLINE.accepts(Shops.byId("brack")!!))
        assertEquals("obi", Shops.forUrl("https://www.obi.ch/akkuschrauber/x/p/6184683")?.id)
        assertTrue(Shops.byId("obi")!!.productLink.matches("/akkuschrauber/lux-tools-20-v-akku-bohrschrauber/p/6184683"))
        assertTrue(Shops.byId("ochsner")!!.productLink.matches("/de-ch/p/giro-tremor-kinder-velohelm-pink-51878"))
        assertTrue(Shops.byId("ikea")!!.productLink.matches("/ch/de/p/uppdatera-box-weiss-20546467/"))
        assertTrue(Shops.byId("manor")!!.productLink.matches("/de/p/10003284464"))
        assertEquals("https://www.obi.ch/search/akku%20schrauber/", Shops.byId("obi")!!.searchUrl("akku schrauber"))
    }

    @Test fun settingsEnableNewShops() {
        val dir = kotlin.io.path.createTempDirectory().toFile()
        java.io.File(dir, "settings.json").writeText("""{"shops":["brack","galaxus"],"interval":6}""")
        val st = app.pocketactions.data.Store(dir).loadSettings()
        assertTrue("brack" in st.enabledShops && "jumbo" in st.enabledShops && "obi" in st.enabledShops)
        assertTrue("digitec" !in st.enabledShops)   // alter Shop, damals ausgeschaltet
    }

    @Test fun similarity() {
        assertTrue(PriceMonitor.nameSimilarity("Sony WH-1000XM5 Kopfhörer Schwarz", "SONY WH-1000XM5, Over-ear Kopfhörer Bluetooth Schwarz") > 0.55)
        assertTrue(PriceMonitor.nameSimilarity("Sony WH-1000XM5", "Apple AirPods Pro") < 0.2)
    }
}
