package app.pocketactions.net

import app.pocketactions.Fmt
import app.pocketactions.data.ScrapedProduct
import app.pocketactions.data.Shop
import app.pocketactions.data.ShopKind
import app.pocketactions.data.Shops
import com.fleeksoft.ksoup.Ksoup

/**
 * Toppreise.ch als Quelle: Die Suche dort hat eine Bot-Prüfung (darum nur im Browser der App), die
 * Produktseiten listen aber die Preise aller Shops. Angebote aus Toppreise verweisen auf die
 * Toppreise-Seite und werden beim Aktualisieren von dort gelesen – auch für Shops, die die App
 * sonst blockieren (Interdiscount, Microspot).
 */
object Toppreise {
    private val PRODUCT = Regex("""^/(preisvergleich|comparaison-prix|price-comparison)/[^?#]+-p\d+$""")

    /** Pseudo-Shop für den Browser der App (nicht in [Shops.all]). */
    val shop = Shop(
        "toppreise", "Toppreise", 0xFF0B5FA5, listOf("www.toppreise.ch", "toppreise.ch"),
        { "https://www.toppreise.ch/produktsuche?q=$it" }, "https://www.toppreise.ch/",
        PRODUCT, stores = false, kind = ShopKind.EIGENE,
    )

    fun isProductUrl(url: String) = shop.matches(url) && PRODUCT.matches(Fmt.path(url))

    /** Angebot eines Shops auf Toppreise; [shopId] null = Shop kennt die App nicht. */
    data class Offer(val shopName: String, val shopId: String?, val price: Double)

    class Page(val product: ScrapedProduct, val offers: List<Offer>) {
        /** Günstigstes Angebot je bekanntem Shop. */
        val known: Map<String, Offer> get() = offers.filter { it.shopId != null }.groupBy { it.shopId!! }.mapValues { (_, l) -> l.minBy { it.price } }
    }

    private fun norm(s: String) = s.lowercase().removeSuffix(".ch").replace(Regex("[^a-z0-9]"), "")

    /** Shop-Name auf Toppreise -> Shop der App (Name oder Host). */
    fun shopIdFor(name: String): String? {
        val n = norm(name)
        if (n.isEmpty()) return null
        return Shops.all.firstOrNull { s -> norm(s.name) == n || s.hosts.any { h -> norm(h.removePrefix("www.").substringBeforeLast('.')) == n } }?.id
    }

    fun parse(html: String, url: String): Page {
        val product = Scraper.parseProductPage(html, url).let { p -> p.copy(name = p.name?.replace(Regex("""\s+ab CHF.*$|\s+bei Toppreise.*$"""), "")?.trim()) }
        val doc = Ksoup.parse(html = html, baseUri = url)
        val offers = doc.select(".Plugin_Offer").mapNotNull { o ->
            val img = o.selectFirst(".Plugin_ShopLogo img")
            val name = (img?.attr("alt")?.ifEmpty { null } ?: img?.attr("title")?.ifEmpty { null } ?: o.selectFirst(".Plugin_ShopLogo a")?.text())?.trim()
                ?: return@mapNotNull null
            val price = Scraper.parsePrice((o.selectFirst(".productPrice .Plugin_Price") ?: o.selectFirst(".Plugin_Price"))?.text()) ?: return@mapNotNull null
            Offer(name, shopIdFor(name), price)
        }
        return Page(product.copy(price = offers.minOfOrNull { it.price } ?: product.price), offers)
    }
}
