package app.pocketactions.data

import app.pocketactions.Fmt
import app.pocketactions.ioDispatcher
import app.pocketactions.net.Scraper
import app.pocketactions.net.Toppreise
import app.pocketactions.nowMillis
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlin.math.abs

/** Benachrichtigung, die die Plattform anzeigt (Preissenkung / Wunschpreis erreicht). */
data class Note(val id: Int, val title: String, val text: String, val productId: Long)

class RefreshResult(var checked: Int = 0, var failed: Int = 0, var drops: Int = 0, val notes: MutableList<Note> = ArrayList())

/**
 * Kernlogik: Artikel hinzufügen, denselben Artikel in anderen Shops finden, Preise prüfen und die
 * Preishistorie fortschreiben.
 */
class PriceMonitor(val store: Store, val scraper: Scraper = Scraper(), private val clock: () -> Long = ::nowMillis) {

    /** Fügt einen Artikel anhand eines Shop-Links (oder geteilten Texts) hinzu; liefert die Artikel-ID. */
    suspend fun addFromUrl(raw: String): Long = withContext(ioDispatcher) {
        val url = Fmt.extractUrl(raw) ?: throw ScrapeException("Kein gültiger Link gefunden")
        val shop = Shops.forUrl(url) ?: throw UnknownShopException(url)
        storeScraped(shop, scraper.scrapeProduct(url))
    }

    /** Fügt einen Artikel aus einem Such- oder Aktionstreffer hinzu. */
    suspend fun addFromHit(hit: SearchHit): Long = withContext(ioDispatcher) {
        storeScraped(Shops.byId(hit.shopId)!!, scrapedFromHit(hit))
    }

    /** Treffer als weiteres Angebot an einen bestehenden Artikel hängen (Zusammenführen). */
    suspend fun addOfferFromHit(productId: Long, hit: SearchHit) = withContext(ioDispatcher) {
        saveOffer(productId, hit.shopId, scrapedFromHit(hit))
    }

    private fun scrapedFromHit(hit: SearchHit): ScrapedProduct = try {
        // Produktseite ohne lesbaren Preis (z. B. nur Aktionspreis in der Liste): Werte des Treffers
        scraper.scrapeProduct(hit.url).let { sp ->
            if (sp.price != null) sp else sp.copy(name = sp.name ?: hit.name, imageUrl = sp.imageUrl ?: hit.imageUrl, price = hit.price, regularPrice = hit.regularPrice)
        }
    } catch (e: ScrapeException) {
        if (hit.name == null) throw e
        ScrapedProduct(hit.url, hit.name, hit.imageUrl, price = hit.price, regularPrice = hit.regularPrice)
    }

    /** Fügt einen Artikel aus dem HTML einer Seite hinzu, die der Benutzer im In-App-Browser geöffnet hat. */
    suspend fun addFromPage(shop: Shop, url: String, html: String): Long = withContext(ioDispatcher) {
        val sp = Scraper.parseProductPage(html, url)
        if (sp.price == null && sp.name == null) throw ScrapeException("Keine Produktdaten gefunden")
        storeScraped(shop, sp)
    }

    /**
     * Toppreise-Produktseite (im Browser der App geöffnet): Artikel mit den Preisen aller bekannten
     * Shops anlegen. Diese Angebote werden später über die Toppreise-Seite aktualisiert.
     */
    suspend fun addFromToppreise(url: String, html: String): Long = withContext(ioDispatcher) {
        val page = Toppreise.parse(html, url)
        val known = page.known
        if (known.isEmpty()) throw ScrapeException("Keiner der Shops auf dieser Seite ist in der App bekannt")
        val sp = page.product
        val existing = sp.gtin?.let { store.productByGtin(it) }
        val id = existing?.id ?: store.insertProduct(Product(0, sp.name ?: "Unbekannter Artikel", sp.imageUrl, sp.gtin, createdAt = clock()))
        for ((shopId, o) in known) saveOffer(id, shopId, ScrapedProduct(url, sp.name, sp.imageUrl, sp.gtin, o.price))
        id
    }

    private suspend fun storeScraped(shop: Shop, sp: ScrapedProduct): Long {
        val existing = sp.gtin?.let { store.productByGtin(it) }
        val id = existing?.id ?: store.insertProduct(
            Product(0, sp.name ?: "Unbekannter Artikel", sp.imageUrl, sp.gtin, createdAt = clock()),
        )
        saveOffer(id, shop.id, sp)
        return id
    }

    private suspend fun saveOffer(productId: Long, shopId: String, sp: ScrapedProduct) {
        val now = clock()
        store.upsertOffer(Offer(productId, shopId, sp.url, sp.price, sp.regularPrice, sp.available, now))
        if (sp.price != null) store.addPricePoint(PricePoint(productId, shopId, sp.price, now))
    }

    /** Sucht den Artikel in allen aktivierten Shops ohne Angebot (zuerst über EAN, sonst Name). */
    suspend fun discoverOffers(product: Product, enabled: Set<String>): Int = withContext(ioDispatcher) {
        val have = store.offers(product.id).map { it.shopId }.toSet()
        val todo = Shops.all.filter { it.id in enabled && it.id !in have }
        coroutineScope {
            todo.map { shop ->
                async {
                    runCatching { findInShop(shop, product)?.let { saveOffer(product.id, shop.id, it); 1 } ?: 0 }.getOrDefault(0)
                }
            }.awaitAll().sum()
        }
    }

    private fun findInShop(shop: Shop, product: Product): ScrapedProduct? {
        val gtin = product.gtin
        if (gtin != null) {
            val hits = runCatching { scraper.search(shop, gtin, 3) }.getOrDefault(emptyList())
            for (h in hits.take(2)) {
                val sp = runCatching { scraper.scrapeProduct(h.url) }.getOrNull() ?: continue
                if (sp.gtin != null && sameGtin(sp.gtin, gtin)) return sp
                // Viele Shops leiten bei exakter EAN-Suche direkt auf das Produkt um
                if (sp.gtin == null && hits.size == 1 && nameSimilarity(sp.name ?: "", product.name) > 0.5) return sp
            }
        }
        val hits = scraper.search(shop, product.name, 6).sortedByDescending { nameSimilarity(it.name ?: "", product.name) }
        for (h in hits.take(2)) {
            if (h.name != null && nameSimilarity(h.name, product.name) < 0.55) continue
            val sp = runCatching { scraper.scrapeProduct(h.url) }.getOrNull() ?: continue
            if (gtin != null && sp.gtin != null) {
                if (sameGtin(sp.gtin, gtin)) return sp
                continue
            }
            if (nameSimilarity(sp.name ?: "", product.name) >= 0.6) return sp
        }
        return null
    }

    private fun sameGtin(a: String, b: String) = a.trimStart('0') == b.trimStart('0')

    /** Prüft alle Angebote eines Artikels. */
    suspend fun refreshProduct(product: Product, s: Settings): RefreshResult = withContext(ioDispatcher) {
        val result = RefreshResult()
        val offers = store.offers(product.id)
        val before = best(offers)
        // Toppreise-Seiten nur einmal je Artikel laden
        val tp = HashMap<String, Toppreise.Page>()
        for (o in offers) {
            if (o.shopId !in s.enabledShops) continue
            result.checked++
            try {
                val sp = if (Toppreise.isProductUrl(o.url)) {
                    val page = tp.getOrPut(o.url) { Toppreise.parse(scraper.fetch(o.url), o.url) }
                    val offer = page.known[o.shopId] ?: throw ScrapeException("Bei Toppreise nicht mehr gelistet")
                    ScrapedProduct(o.url, price = offer.price)
                } else scraper.scrapeProduct(o.url)
                val last = store.lastPricePoint(product.id, o.shopId)
                val now = clock()
                store.upsertOffer(Offer(product.id, o.shopId, o.url, sp.price ?: o.price, sp.regularPrice, sp.available, now))
                val p = sp.price
                if (p != null && (last == null || abs(last.price - p) > 0.004 || now - last.time > 20 * 3_600_000L)) {
                    store.addPricePoint(PricePoint(product.id, o.shopId, p, now))
                }
                if (p != null && last != null && p < last.price * (1 - s.dropPercent / 100.0)) {
                    result.drops++
                    result.notes += Note(
                        (product.id * 100 + Shops.index(o.shopId)).toInt(),
                        "Preissenkung: ${product.name}",
                        "${Shops.name(o.shopId)}: ${Fmt.chf(p)} (vorher ${Fmt.chf(last.price)})",
                        product.id,
                    )
                }
            } catch (e: ScrapeException) {
                result.failed++
                store.upsertOffer(o.copy(error = e.message))
            }
        }
        val after = best(store.offers(product.id))
        val target = product.targetPrice
        if (target != null && after?.price != null && after.price <= target && (before?.price == null || before.price > target)) {
            result.notes += Note(
                (product.id * 100 + 99).toInt(),
                "Wunschpreis erreicht: ${product.name}",
                "${Shops.name(after.shopId)}: ${Fmt.chf(after.price)} (Ziel ${Fmt.chf(target)})",
                product.id,
            )
        }
        result
    }

    /** Prüft den ganzen Warenkorb samt beobachteten Kategorien (Vordergrund oder Hintergrund). */
    suspend fun refreshAll(s: Settings): RefreshResult {
        val total = RefreshResult()
        for (p in store.products()) {
            val r = refreshProduct(p, s)
            total.checked += r.checked; total.failed += r.failed; total.drops += r.drops; total.notes += r.notes
        }
        for (w in store.watches()) {
            total.checked++
            val (nw, note) = refreshWatch(w, s)
            if (nw.error != null && nw.hits.isEmpty()) total.failed++
            note?.let { total.notes += it }
        }
        return total
    }

    /** Treffer einer beobachteten Kategorie/Suche neu laden; neue Treffer -> Meldung. */
    suspend fun refreshWatch(w: Watch, s: Settings): Pair<Watch, Note?> = withContext(ioDispatcher) {
        val shops = Shops.all.filter { it.id in s.enabledShops }
        val errors = ArrayList<String>()
        val raw: List<SearchHit> = coroutineScope {
            val jobs = when {
                w.query != null -> shops.filter { !it.browserSearchOnly }.map { sh -> async { runCatching { scraper.search(sh, w.query, 20) } } }
                w.url != null -> listOf(async { runCatching { scraper.listing(Shops.forUrl(w.url) ?: throw UnknownShopException(w.url), w.url) } })
                w.shopId == Watch.ALL_SHOPS -> shops.map { sh -> async { runCatching { scraper.deals(sh) } } }
                w.shopId != null -> listOfNotNull(Shops.byId(w.shopId)).map { sh -> async { runCatching { scraper.deals(sh) } } }
                else -> emptyList()
            }
            jobs.awaitAll().flatMap { r -> r.getOrElse { e -> errors += (e.message ?: e.toString()); emptyList() } }
        }
        val hits = raw.distinctBy { it.url }.filter { Facets.matches(it, w.brand, w.category) && (!w.onlyReduced || it.isOnSale) }
        val fresh = if (w.lastChecked == null) emptyList() else hits.filter { it.url !in w.seen }
        val nw = w.copy(
            hits = if (hits.isEmpty() && errors.isNotEmpty()) w.hits else hits,
            seen = (w.seen + hits.map { it.url }).toList().takeLast(800).toSet(),
            newCount = w.newCount + fresh.size,
            lastChecked = clock(),
            error = if (hits.isEmpty()) errors.firstOrNull() ?: "Keine Treffer" else null,
        )
        store.updateWatch(nw)
        val note = if (fresh.isEmpty()) null else Note(
            (1_000_000 + w.id).toInt(), "${fresh.size} neue Treffer: ${w.title}",
            fresh.take(3).joinToString(" · ") { (it.name ?: "Artikel").take(40) + (it.price?.let { p -> " " + Fmt.chf(p) } ?: "") }, 0,
        )
        nw to note
    }

    companion object {
        fun best(offers: List<Offer>): Offer? = offers.filter { it.price != null && it.available }.minByOrNull { it.price!! }

        /** Ähnlichkeit zweier Produktnamen (Wort-Überlappung, 0..1). */
        fun nameSimilarity(a: String, b: String): Double {
            fun tokens(s: String) = s.lowercase().replace(Regex("[^a-z0-9äöüéèà]+"), " ").split(' ').filter { it.length > 1 }.toSet()
            val ta = tokens(a); val tb = tokens(b)
            if (ta.isEmpty() || tb.isEmpty()) return 0.0
            val inter = (ta intersect tb).size.toDouble()
            val jaccard = inter / (ta union tb).size
            val overlap = inter / minOf(ta.size, tb.size)
            return (jaccard + overlap) / 2
        }
    }
}
