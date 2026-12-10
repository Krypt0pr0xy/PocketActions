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
        assertEquals(26, Shops.builtin.size)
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

    @Test fun tilePrices() {
        assertEquals(listOf(159.95, 219.95), Scraper.pricesInText("-27% 159.95 statt 219.95 Kopfhörer Sony"))
        assertEquals(listOf(429.95, 449.95), Scraper.pricesInText("-20.– 429.95 statt 449.95 Switch 2"))
        assertEquals(listOf(1299.0), Scraper.pricesInText("CHF 1'299.– inkl. MwSt, gültig bis 8.12."))
        assertEquals(emptyList<Double>(), Scraper.pricesInText("Akku 18 V, 2.5 Ah, 30 cm, 4.5 kg"))
        val hits = Scraper.parseListingPage(page("fust_deals.html"), Shops.byId("fust")!!, 30)
        val sony = hits.first { "10839426" in it.url }
        assertEquals(159.95, sony.price!!, 0.001)
        assertEquals(219.95, sony.regularPrice!!, 0.001)
        assertEquals(27.0, sony.discountPercent!!, 0.5)
    }

    @Test fun facets() {
        assertEquals("Akkuschrauber", app.pocketactions.data.Facets.category("https://www.obi.ch/akkuschrauber/lux-tools-20-v/p/6184683"))
        assertEquals("Over ear kopfhoerer on ear kopfhoerer", app.pocketactions.data.Facets.category("https://www.fust.ch/tv-audio-gaming/kopfhoerer-headset/over-ear-kopfhoerer-on-ear-kopfhoerer/sony-wh-1000xm4c/p/10839426"))
        assertNull(app.pocketactions.data.Facets.category("https://www.manor.ch/de/p/10003284464"))
        assertEquals("Sony", app.pocketactions.data.Facets.brand("SONY WH-1000X M5, Over-ear"))
        assertEquals("LUX", app.pocketactions.data.Facets.brand("LUX Akkuschrauber Mobile Werkstatt"))
        assertEquals("Einhell", app.pocketactions.data.Facets.brand("Einhell Akku-Bohrschrauber TE-CD 18/40"))
        assertNull(app.pocketactions.data.Facets.brand("Set Schraubendreher"))
        val hits = listOf(
            app.pocketactions.data.SearchHit("obi", "https://www.obi.ch/akkuschrauber/a/p/1", "Einhell A", price = 50.0, regularPrice = 100.0),
            app.pocketactions.data.SearchHit("obi", "https://www.obi.ch/akkuschrauber/b/p/2", "Einhell B", price = 20.0),
            app.pocketactions.data.SearchHit("obi", "https://www.obi.ch/saegen/c/p/3", "Bosch C", price = 80.0, regularPrice = 90.0),
        )
        assertEquals(listOf("Einhell" to 2), app.pocketactions.data.Facets.top(hits, { app.pocketactions.data.Facets.brand(it.name) }))
        assertEquals(listOf("2", "1", "3"), hits.sortedBy(app.pocketactions.data.SortMode.CHEAPEST).map { it.url.takeLast(1) })
        assertEquals(listOf("1", "3", "2"), hits.sortedBy(app.pocketactions.data.SortMode.DISCOUNT).map { it.url.takeLast(1) })
        assertTrue(app.pocketactions.data.Facets.matches(hits[0], "einhell", "Akkuschrauber"))
        assertTrue(!app.pocketactions.data.Facets.matches(hits[2], "Einhell", null))
    }

    @Test fun customShops() {
        assertEquals("https://www.shop.ch/suche?q={q}&x=1", Shops.searchTemplate("https://www.shop.ch/suche?q=pocket&x=1"))
        assertNull(Shops.searchTemplate("https://www.shop.ch/suche?q=test"))
        val c = Shops.customFromUrl("https://www.velo-mueller.ch/produkte/velo-xy-12345", searchUrl = "https://www.velo-mueller.ch/s/POCKET")!!
        assertEquals("Velo Mueller", c.name)
        assertEquals("https://www.velo-mueller.ch/s/{q}", c.searchUrl)
        val dir = kotlin.io.path.createTempDirectory().toFile()
        val store = app.pocketactions.data.Store(dir)
        store.saveSettings(app.pocketactions.data.Settings(customShops = listOf(c), enabledShops = setOf("brack", c.id)))
        Shops.custom = emptyList()
        val st = app.pocketactions.data.Store(dir).loadSettings()
        assertEquals(listOf(c), st.customShops)
        val shop = Shops.forUrl("https://velo-mueller.ch/produkte/velo-xy-12345")!!
        assertEquals(c.id, shop.id)
        assertEquals("https://www.velo-mueller.ch/s/akku+lampe", shop.searchUrl("akku lampe"))
        assertTrue(shop.productLink.matches("/produkte/velo-xy-12345"))
        assertTrue(!shop.productLink.matches("/kontakt"))
        assertTrue(c.id in st.enabledShops && "digitec" !in st.enabledShops)
        Shops.custom = emptyList()
    }

    @Test fun similarity() {
        assertTrue(PriceMonitor.nameSimilarity("Sony WH-1000XM5 Kopfhörer Schwarz", "SONY WH-1000XM5, Over-ear Kopfhörer Bluetooth Schwarz") > 0.55)
        assertTrue(PriceMonitor.nameSimilarity("Sony WH-1000XM5", "Apple AirPods Pro") < 0.2)
    }

    @Test fun toppreise() {
        val url = "https://www.toppreise.ch/preisvergleich/Nintendo-Switch-2-Konsolen/NINTENDO-Switch-2-p803738"
        assertTrue(app.pocketactions.net.Toppreise.isProductUrl(url))
        val page = app.pocketactions.net.Toppreise.parse(page("toppreise_product.html"), url)
        assertEquals("NINTENDO Switch 2", page.product.name)
        assertTrue(page.offers.size >= 5)
        assertEquals(405.0, page.known["galaxus"]!!.price, 0.001)
        assertNotNull(page.known["digitec"])
        assertEquals("interdiscount", app.pocketactions.net.Toppreise.shopIdFor("Interdiscount"))
        assertEquals("microspot", app.pocketactions.net.Toppreise.shopIdFor("microspot.ch"))
        println(page.offers)
    }

    @Test fun genericListing() {
        val html = """<html><body><nav><a href="/de/warenkorb">Warenkorb</a><a href="/de/hilfe/kontakt">Hilfe</a></nav>
            <div class="grid">
              <div class="tile"><a href="/de/produkte/filament-pla-schwarz-123"><img src="/i/1.jpg" alt="Filament PLA Schwarz 1 kg"></a><span>CHF 19.90</span><s>CHF 24.90</s></div>
              <div class="tile"><a href="/de/produkte/filament-petg-weiss-456"><img src="/i/2.jpg" alt="Filament PETG Weiss 1 kg"></a><span>CHF 22.50</span></div>
            </div></body></html>"""
        val hits = Scraper.parseListingGeneric(html, Shops.byId("interdiscount")!!)
        assertEquals(2, hits.size)
        assertEquals("Filament PLA Schwarz 1 kg", hits[0].name)
        assertEquals(19.9, hits[0].price!!, 0.001)
        assertEquals(24.9, hits[0].regularPrice!!, 0.001)
        assertEquals("https://www.interdiscount.ch/i/2.jpg", hits[1].imageUrl)
    }

    @Test fun lazyImages() {
        val html = """<html><body>
            <div class="tile"><a href="/de/product/sony-kopfhoerer-111"><picture><source srcset="/i/s1-200.webp 200w, /i/s1-400.webp 400w, /i/s1-800.webp 800w"><img src="data:image/gif;base64,R0l" alt="Sony Kopfhörer WH-1000"></picture></a><span>CHF 199.00</span></div>
            <div class="tile"><img data-src="/i/b2.jpg" src="/static/placeholder.svg"><a href="/de/product/bose-kopfhoerer-222">Bose Kopfhörer QC</a><span>CHF 249.00</span></div>
            </body></html>"""
        val hits = Scraper.parseListingPage(html, Shops.byId("interdiscount")!!)
        assertEquals(2, hits.size)
        assertEquals("https://www.interdiscount.ch/i/s1-400.webp", hits[0].imageUrl)
        assertEquals("https://www.interdiscount.ch/i/b2.jpg", hits[1].imageUrl)
    }

    @Test fun groceries() {
        val denner = Shops.byId("denner")!!
        val dd = Scraper.parseListingAny(page("denner_deals.html"), denner, 60)
        assertTrue(dd.size >= 20)
        assertTrue(dd.all { denner.productLink.matches(Fmt.path(it.url)) })
        assertTrue(dd.count { it.isOnSale } >= 5)
        val dp = Scraper.parseProductPage(page("denner_product.html"), "https://www.denner.ch/de/aktionen/ip-suisse-butterzopf~p1100428")
        assertEquals(1.95, dp.price!!, 0.001)

        val lidl = Shops.byId("lidl")!!
        val ld = Scraper.parseListingAny(page("lidl_deals.html"), lidl, 200)
        assertTrue(ld.size >= 50)
        val orangen = ld.first { it.name == "Bio Orangen" }
        assertEquals("https://www.lidl.ch/p/de-CH/bio-orangen/p10063222", orangen.url)
        assertNotNull(orangen.price); assertNotNull(orangen.imageUrl)
        assertTrue(Scraper.parseListingAny(page("lidl_home.html"), lidl, 60).size >= 5)
        val lp = Scraper.parseProductPage(page("lidl_product.html"), "https://www.lidl.ch/p/de-CH/bio-orangen/p10063222")
        assertEquals(1.69, lp.price!!, 0.001)
        assertEquals("Bio Orangen", lp.name)
        println("GROC denner ${dd.take(2)}; lidl ${ld.take(2)}; orangen $orangen")
    }
}
