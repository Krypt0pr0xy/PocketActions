package app.pocketactions.net

import app.pocketactions.Fmt
import app.pocketactions.data.ScrapeException
import app.pocketactions.data.ScrapedProduct
import app.pocketactions.data.SearchHit
import app.pocketactions.data.Shop
import com.fleeksoft.ksoup.Ksoup
import com.fleeksoft.ksoup.nodes.Document
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull

/**
 * Liest öffentlich sichtbare Preise direkt aus den Shop-Seiten: schema.org JSON-LD,
 * Meta-Tags als Fallback. Netzwerk austauschbar für Tests ([fetcher]).
 */
class Scraper(private val fetcher: (String) -> Http.Response = { Http.get(it) }) {

    fun fetch(url: String): String {
        val r = try {
            fetcher(url)
        } catch (e: Exception) {
            val msg = e.message ?: e::class.simpleName ?: "Fehler"
            throw ScrapeException(if (msg.contains("timed out", true) || msg.contains("timeout", true)) "Zeitüberschreitung" else "Netzwerkfehler: $msg")
        }
        if (r.code == 403 || r.code == 429 || r.code == 503) throw ScrapeException(BLOCKED, blocked = true)
        if (r.code >= 400) throw ScrapeException("HTTP ${r.code}")
        return r.text()
    }

    fun scrapeProduct(url: String): ScrapedProduct {
        val p = parseProductPage(fetch(url), url)
        if (p.price == null && p.name == null) throw ScrapeException("Keine Produktdaten gefunden")
        return p
    }

    fun search(shop: Shop, query: String, limit: Int = 8): List<SearchHit> {
        if (shop.browserSearchOnly) throw ScrapeException("Suche im Browser")
        return parseListingAny(fetch(shop.searchUrl(query)), shop, limit)
    }


    fun deals(shop: Shop, limit: Int = 60): List<SearchHit> = parseListingAny(fetch(shop.dealsUrl), shop, limit)

    /** Beliebige Listen-Seite eines Shops (Kategorie, Marke, Aktionen) – für beobachtete Kategorien. */
    fun listing(shop: Shop, url: String, limit: Int = 60): List<SearchHit> = parseListingAny(fetch(url), shop, limit)

    companion object {
        /** Meldung bei Bot-Schutz (HTTP 403/429/503). */
        const val BLOCKED = "Bot-Schutz"

        private val json = Json { isLenient = true; ignoreUnknownKeys = true }

        /** "749", "1'299.90", "CHF 1 299.–", "12,50" -> Zahl. */
        fun parsePrice(v: Any?): Double? {
            when (v) {
                null -> return null
                is Number -> return v.toDouble().takeIf { it > 0 }
                is JsonPrimitive -> return if (v is JsonNull) null else parsePrice(v.doubleOrNull ?: v.content)
            }
            var s = v.toString().trim()
            if (s.isEmpty()) return null
            s = s.replace(Regex("[A-Za-z\\s   ]"), "")
                .replace("'", "").replace("’", "")
                .replace(Regex("[.,][-–—]+$"), "")
                .replace(Regex("[-–—]+$"), "")
            if (s.contains(',') && s.contains('.')) {
                s = if (s.lastIndexOf(',') > s.lastIndexOf('.')) s.replace(".", "").replace(',', '.') else s.replace(",", "")
            } else if (s.contains(',')) {
                s = s.replace(',', '.')
            }
            val m = Regex("""\d+(\.\d+)?""").find(s) ?: return null
            return m.value.toDoubleOrNull()?.takeIf { it > 0 }
        }

        private fun jsonLd(doc: Document): List<JsonElement> =
            doc.select("script[type=application/ld+json]").mapNotNull { runCatching { json.parseToJsonElement(it.data().trim()) }.getOrNull() }

        private fun hasType(o: JsonObject, types: Set<String>): Boolean = when (val t = o["@type"]) {
            is JsonPrimitive -> t.content in types
            is JsonArray -> t.any { it is JsonPrimitive && it.content in types }
            else -> false
        }

        /** Erster Product-Knoten (Breitensuche, auch in @graph, mainEntity …). */
        fun findProductNode(root: JsonElement): JsonObject? {
            val queue = ArrayDeque<JsonElement>().apply { add(root) }
            var guard = 0
            while (queue.isNotEmpty() && guard++ < 5000) {
                when (val n = queue.removeFirst()) {
                    is JsonObject -> {
                        if (hasType(n, setOf("Product", "ProductGroup", "IndividualProduct"))) return n
                        for ((k, v) in n) if (k != "review" && k != "addOn" && (v is JsonObject || v is JsonArray)) queue.add(v)
                    }
                    is JsonArray -> queue.addAll(n)
                    else -> {}
                }
            }
            return null
        }

        private fun str(v: JsonElement?): String? = when (v) {
            null, is JsonNull -> null
            is JsonPrimitive -> v.content.trim().ifEmpty { null }
            is JsonArray -> v.firstOrNull()?.let(::str)
            is JsonObject -> str(v["url"] ?: v["contentUrl"] ?: v["name"] ?: v["@id"])
        }

        private class OfferInfo(var price: Double? = null, var regular: Double? = null, var available: Boolean = true)

        private fun readOffers(offers: JsonElement?): OfferInfo {
            val info = OfferInfo()
            val o: JsonObject = when (offers) {
                is JsonArray -> offers.filterIsInstance<JsonObject>().minByOrNull { parsePrice(it["price"]) ?: 1e12 }
                is JsonObject -> offers
                else -> null
            } ?: return info
            info.price = parsePrice(o["price"]) ?: parsePrice(o["lowPrice"])
            val specs = when (val s = o["priceSpecification"]) { is JsonArray -> s.filterIsInstance<JsonObject>(); is JsonObject -> listOf(s); else -> emptyList() }
            for (s in specs) {
                val type = str(s["priceType"]) ?: ""
                val p = parsePrice(s["price"]) ?: continue
                if (type.contains("Strikethrough") || type.contains("ListPrice") || type.contains("MSRP")) info.regular = p
                else if (info.price == null) info.price = p
            }
            val avail = str(o["availability"]) ?: ""
            if (avail.contains("OutOfStock") || avail.contains("Discontinued") || avail.contains("SoldOut")) info.available = false
            if (info.regular != null && info.price != null && info.regular!! <= info.price!!) info.regular = null
            return info
        }

        private fun meta(doc: Document, keys: List<String>): String? {
            for (k in keys) {
                val el = doc.selectFirst("meta[property=\"$k\"]") ?: doc.selectFirst("meta[name=\"$k\"]") ?: doc.selectFirst("meta[itemprop=\"$k\"]")
                val c = el?.attr("content")?.trim()
                if (!c.isNullOrEmpty()) return c
            }
            return null
        }

        private val TITLE_SUFFIX = Regex("""\s*[|–-]\s*(MediaMarkt|Brack\.ch|BRACK\.CH|Galaxus|Digitec|Interdiscount|microspot\.ch|Microspot|Fust).*$""", RegexOption.IGNORE_CASE)

        fun parseProductPage(body: String, url: String): ScrapedProduct {
            val doc = Ksoup.parse(html = body, baseUri = url)
            var name: String? = null; var image: String? = null; var gtin: String? = null
            var price: Double? = null; var regular: Double? = null; var available = true
            for (block in jsonLd(doc)) {
                val p = findProductNode(block) ?: continue
                name = name ?: str(p["name"])
                image = image ?: str(p["image"])
                gtin = gtin ?: str(p["gtin13"] ?: p["gtin"] ?: p["gtin14"] ?: p["gtin12"] ?: p["gtin8"] ?: p["ean"])
                var info = readOffers(p["offers"])
                val variants = (p["hasVariant"] as? JsonArray)?.filterIsInstance<JsonObject>()
                if (info.price == null && !variants.isNullOrEmpty()) {
                    // ProductGroup ohne eigenen Preis: Variante mit passender URL oder erste
                    val match = variants.firstOrNull { str(it["url"]) == url } ?: variants.first()
                    info = readOffers(match["offers"])
                    gtin = gtin ?: str(match["gtin13"] ?: match["gtin"])
                }
                price = price ?: info.price
                regular = regular ?: info.regular
                if (!info.available) available = false
                if (price != null) break
            }
            name = name ?: meta(doc, listOf("og:title", "twitter:title")) ?: doc.selectFirst("h1")?.text()?.trim()
            image = image ?: meta(doc, listOf("og:image", "twitter:image"))
            price = price ?: parsePrice(meta(doc, listOf("product:price:amount", "og:price:amount", "price")))
            if (price == null) {
                val el = doc.selectFirst("[itemprop=price]")
                price = parsePrice(el?.attr("content")?.ifEmpty { null } ?: el?.text())
            }
            gtin = gtin?.replace(Regex("\\D"), "")?.ifEmpty { null }
            return ScrapedProduct(
                url = url,
                name = name?.replace(TITLE_SUFFIX, "")?.trim(),
                imageUrl = image?.let { Fmt.resolve(url, it) },
                gtin = gtin, price = price, regularPrice = regular, available = available,
            )
        }

        private fun key(url: String) = ((Fmt.host(url) ?: "") + Fmt.path(url)).lowercase()

        /** Link-Muster des Shops; findet es kaum etwas, die allgemeine Kachel-Erkennung. */
        fun parseListingAny(body: String, shop: Shop, limit: Int = 30): List<SearchHit> {
            val strict = parseListingPage(body, shop, limit)
            if (strict.size >= 3) return strict
            val generic = parseListingGeneric(body, shop, limit)
            if (generic.size >= 3) return generic
            return parseEmbeddedProducts(body, shop, limit).ifEmpty { generic.ifEmpty { strict } }
        }

        private val EMB_URL = Regex(""""canonicalUrl":"(/[^"]+)"""")
        private val EMB_TITLE = Regex(""""fullTitle":"([^"]+)"""")
        private val EMB_IMAGE = Regex(""""image":"(https?://[^"]+)"""")
        private val EMB_PRICE = Regex(""""price":(\d+(?:\.\d+)?)""")
        private val EMB_OLD = Regex(""""oldPrice":(\d+(?:\.\d+)?)""")

        /**
         * Produkte, die nur als JSON in der Seite stehen (z. B. Lidl): je "canonicalUrl" eines
         * Produkt-Links Titel, Bild und Preis aus den Feldern davor (bis zum vorherigen Produkt).
         */
        fun parseEmbeddedProducts(body: String, shop: Shop, limit: Int = 60): List<SearchHit> {
            val s = body.replace("&quot;", "\"").replace("\\u002F", "/")
            val hits = LinkedHashMap<String, SearchHit>()
            var from = 0
            for (m in EMB_URL.findAll(s)) {
                if (hits.size >= limit) break
                val path = m.groupValues[1]
                val start = maxOf(from, m.range.first - 6000)
                from = m.range.last
                if (!shop.productLink.matches(path)) continue
                val w = s.substring(start, m.range.first)
                val title = EMB_TITLE.findAll(w).lastOrNull()?.groupValues?.get(1) ?: continue
                val price = EMB_PRICE.findAll(w).lastOrNull()?.groupValues?.get(1)?.toDoubleOrNull()
                val old = EMB_OLD.findAll(w).lastOrNull()?.groupValues?.get(1)?.toDoubleOrNull()?.takeIf { price != null && it > price * 1.001 }
                val img = EMB_IMAGE.findAll(w).lastOrNull()?.groupValues?.get(1)
                val url = Fmt.resolve(shop.baseUrl, path)
                hits.putIfAbsent(key(url), SearchHit(shop.id, url, title, img, price, old))
            }
            return hits.values.toList()
        }

        /** Such-/Aktionsseiten: zuerst JSON-LD ItemList, danach Links, die wie Produkt-Links aussehen. */
        fun parseListingPage(body: String, shop: Shop, limit: Int = 30): List<SearchHit> {
            val doc = Ksoup.parse(html = body, baseUri = shop.baseUrl)
            val hits = LinkedHashMap<String, SearchHit>()

            for (block in jsonLd(doc)) {
                val lists = ArrayList<JsonObject>()
                fun collect(n: JsonElement) {
                    when (n) {
                        is JsonObject -> { if (hasType(n, setOf("ItemList"))) lists += n; n.values.forEach(::collect) }
                        is JsonArray -> n.forEach(::collect)
                        else -> {}
                    }
                }
                collect(block)
                for (l in lists) {
                    val items = l["itemListElement"] as? JsonArray ?: continue
                    for (it in items.filterIsInstance<JsonObject>()) {
                        val item = it["item"] as? JsonObject ?: it
                        val url = str(item["url"] ?: it["url"]) ?: continue
                        val abs = Fmt.resolve(shop.baseUrl, url)
                        val info = readOffers(item["offers"])
                        hits[key(abs)] = SearchHit(shop.id, abs, str(item["name"]), str(item["image"])?.let { u -> Fmt.resolve(shop.baseUrl, u) }, info.price, info.regular)
                    }
                }
            }

            for (a in doc.select("a[href]")) {
                if (hits.size >= limit) break
                val abs = Fmt.resolve(shop.baseUrl, a.attr("href"))
                if (!shop.matches(abs) || !shop.productLink.matches(Fmt.path(abs))) continue
                val k = key(abs)
                val img = a.selectFirst("img")
                val imgSrc = pickImage(a, shop.baseUrl)
                val title = (a.attr("title").ifEmpty { null } ?: a.attr("aria-label").ifEmpty { null } ?: img?.attr("alt")?.ifEmpty { null } ?: a.text())
                    .replace(Regex("\\s+"), " ").trim()
                val existing = hits[k]
                if (existing != null) {
                    if (existing.name.isNullOrEmpty() && title.isNotEmpty()) hits[k] = existing.copy(name = title)
                    if (hits[k]!!.imageUrl == null) hits[k] = hits[k]!!.copy(imageUrl = imgSrc ?: pickImage(tileOf(a, shop), shop.baseUrl))
                    continue
                }
                val clean = abs.substringBefore('?').substringBefore('#')
                val tile = tileOf(a, shop)
                val (price, regular) = tilePrices(tile)
                hits[k] = SearchHit(shop.id, clean, title.ifEmpty { null }, imgSrc ?: pickImage(tile, shop.baseUrl), price, regular)
            }
            return hits.values.take(limit)
        }

        private val PLACEHOLDER = Regex("""(?i)(placeholder|blank|spacer|transparent|1x1|pixel|loading|lazy)[^/]*\.(gif|png|svg)|\.svg(\?|$)""")

        /** Kleine Zusatzbilder in Kacheln (Labels, Siegel, Logos) sind kein Produktbild. */
        private val NOT_PRODUCT_IMAGE = Regex("""(?i)(eco-labels?|/labels?/|siegel|badge|logo|icon|flag)""")

        private fun okImage(u: String?): Boolean = !u.isNullOrBlank() && !u.startsWith("data:") && !PLACEHOLDER.containsMatchIn(u) && !NOT_PRODUCT_IMAGE.containsMatchIn(u)

        /** Erster Eintrag eines srcset ("a.jpg 320w, b.jpg 640w" -> a.jpg; bevorzugt eine mittlere Grösse). */
        private fun fromSrcset(v: String?): String? {
            val parts = v?.split(Regex(""",\s+"""))?.map { it.trim().substringBefore(' ') }?.filter { okImage(it) } ?: return null
            return parts.getOrNull(parts.size / 2) ?: parts.firstOrNull()
        }

        /** Bild einer Kachel: auch nachgeladene Bilder (data-src, srcset, <picture>), ohne Platzhalter. */
        fun pickImage(tile: com.fleeksoft.ksoup.nodes.Element, base: String): String? {
            val imgs = if (tile.tagName() == "img") listOf(tile) else tile.select("img")
            for (img in imgs) {
                val c = listOf("data-src", "data-original", "data-lazy-src", "data-lazy", "src").map { img.attr(it) }.firstOrNull { okImage(it) }
                    ?: fromSrcset(img.attr("data-srcset")) ?: fromSrcset(img.attr("srcset"))
                    ?: img.parent()?.takeIf { it.tagName() == "picture" }?.select("source")?.firstNotNullOfOrNull { fromSrcset(it.attr("srcset")) ?: fromSrcset(it.attr("data-srcset")) }
                if (c != null) return Fmt.resolve(base, c)
            }
            return null
        }

        private val NOT_PRODUCT = Regex("""(?i)/(search|suche|cart|warenkorb|basket|login|account|konto|help|hilfe|service|filialen|stores?|brand|marken?|category|kategorie|c/|page/|blog|magazin|newsletter|checkout|wishlist|merkliste)(/|$)""")

        /**
         * Allgemeine Erkennung für Seiten aus dem Browser der App, wenn das Link-Muster des Shops
         * nichts findet: Links des Shops in einer eigenen Kachel mit Namen und CHF-Preis.
         */
        fun parseListingGeneric(body: String, shop: Shop, limit: Int = 60): List<SearchHit> {
            val doc = Ksoup.parse(html = body, baseUri = shop.baseUrl)
            val links = doc.select("a[href]").filter { a ->
                val u = Fmt.resolve(shop.baseUrl, a.attr("href"))
                val p = Fmt.path(u)
                shop.matches(u) && p.length > 8 && p.count { it == '/' } >= 1 && !NOT_PRODUCT.containsMatchIn(p)
            }
            val keys = links.map { key(Fmt.resolve(shop.baseUrl, it.attr("href"))) }
            val hits = LinkedHashMap<String, SearchHit>()
            for ((i, a) in links.withIndex()) {
                if (hits.size >= limit) break
                val k = keys[i]
                // Kachel: vom Link aufwärts, solange kein anderer Kandidat darin liegt
                var tile = a
                for (depth in 0 until 8) {
                    val parent = tile.parent() ?: break
                    val others = parent.select("a[href]").any { o ->
                        val u = Fmt.resolve(shop.baseUrl, o.attr("href"))
                        shop.matches(u) && !NOT_PRODUCT.containsMatchIn(Fmt.path(u)) && Fmt.path(u).length > 8 && key(u) != k
                    }
                    if (others) break
                    tile = parent
                }
                val prices = pricesInText(tile.text()).distinct()
                if (prices.isEmpty()) continue
                val img = tile.selectFirst("img")
                val title = listOf(a.attr("title"), a.attr("aria-label"), img?.attr("alt") ?: "", a.text(), tile.selectFirst("h2,h3,h4,[class*=name],[class*=title]")?.text() ?: "")
                    .map { it.replace(Regex("\\s+"), " ").trim() }.firstOrNull { it.length >= 8 && pricesInText(it).isEmpty() } ?: continue
                val price = prices.min()
                val regular = prices.max().takeIf { prices.size >= 2 && it > price * 1.01 && it < price * 10 }
                val imgSrc = pickImage(tile, shop.baseUrl)
                val existing = hits[k]
                if (existing == null) hits[k] = SearchHit(shop.id, Fmt.resolve(shop.baseUrl, a.attr("href")).substringBefore('#'), title, imgSrc, price, regular)
                else if (existing.imageUrl == null && imgSrc != null) hits[k] = existing.copy(imageUrl = imgSrc)
            }
            return hits.values.take(limit)
        }

        private val PRICE_IN_TEXT = Regex(
            """(?<![-−–\d.,'’])(?:(?:CHF|Fr\.)\s*(\d{1,3}(?:['’\u00a0\u202f ]\d{3})+|\d+)(?:[.,](\d{2}|[-–—]{1,2}))?|(\d{1,3}(?:['’]\d{3})+|\d+)[.,](\d{2}|[-–—]{1,2}))(?![\d%]|\.\d)(?!\s*(?:/|%|cm|mm|kg|W\b|V\b|GB|TB|Ah|l\b|m\b))""",
        )

        /** Preise im Text einer Produktkachel ("CHF 54.95 statt 79.95", "1'299.–"). */
        fun pricesInText(text: String): List<Double> = PRICE_IN_TEXT.findAll(text).mapNotNull { m ->
            // Datum ("bis 8.12.", "8.12.2026") ist kein Preis
            if (text.getOrNull(m.range.last + 1) == '.' && text.getOrNull(m.range.last + 2)?.isLetter() != true && !m.value.startsWith("CHF")) return@mapNotNull null
            val int = (m.groupValues[1].ifEmpty { m.groupValues[3] }).replace(Regex("['’\u00a0\u202f ]"), "")
            val dec = m.groupValues[2].ifEmpty { m.groupValues[4] }
            val v = int.toDoubleOrNull() ?: return@mapNotNull null
            val cents = dec.toIntOrNull()
            (if (cents != null) v + cents / 100.0 else v).takeIf { it in 0.5..200_000.0 }
        }.toList()

        /**
         * Preis und Streichpreis aus der Kachel um einen Produkt-Link: vom Link aufwärts bis zum grössten
         * Element, das nur diesen einen Artikel enthält.
         */
        private fun tileOf(a: com.fleeksoft.ksoup.nodes.Element, shop: Shop): com.fleeksoft.ksoup.nodes.Element {
            val own = key(Fmt.resolve(shop.baseUrl, a.attr("href")))
            var tile = a
            for (depth in 0 until 7) {
                val parent = tile.parent() ?: break
                val others = parent.select("a[href]").any { o ->
                    val u = Fmt.resolve(shop.baseUrl, o.attr("href"))
                    shop.productLink.matches(Fmt.path(u)) && key(u) != own
                }
                if (others) break
                tile = parent
            }
            return tile
        }

        private fun tilePrices(tile: com.fleeksoft.ksoup.nodes.Element): Pair<Double?, Double?> {
            val prices = pricesInText(tile.text()).distinct()
            if (prices.isEmpty()) return null to null
            val price = prices.min()
            val regular = prices.max().takeIf { prices.size >= 2 && it > price * 1.01 && it < price * 10 }
            return price to regular
        }
    }
}
