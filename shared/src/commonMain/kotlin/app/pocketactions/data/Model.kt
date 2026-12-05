package app.pocketactions.data

/** Ein Artikel im (imaginären) Warenkorb. */
data class Product(
    val id: Long,
    val name: String,
    val imageUrl: String? = null,
    /** EAN – für den Shop-übergreifenden Vergleich. */
    val gtin: String? = null,
    /** Wunschpreis -> Benachrichtigung. */
    val targetPrice: Double? = null,
    val quantity: Int = 1,
    val createdAt: Long,
)

/** Das aktuelle Angebot eines Shops für einen Artikel. */
data class Offer(
    val productId: Long,
    val shopId: String,
    val url: String,
    val price: Double? = null,
    /** Streichpreis, wenn der Shop eine Aktion ausweist. */
    val regularPrice: Double? = null,
    val available: Boolean = true,
    val lastChecked: Long? = null,
    val error: String? = null,
) {
    val isOnSale get() = price != null && regularPrice != null && regularPrice > price + 0.009
    val discountPercent get() = if (isOnSale) (1 - price!! / regularPrice!!) * 100 else null
}

/** Ein Messpunkt der Preishistorie. */
data class PricePoint(val productId: Long, val shopId: String, val price: Double, val time: Long)

/** Ergebnis beim Auslesen einer Produktseite. */
data class ScrapedProduct(
    val url: String,
    val name: String? = null,
    val imageUrl: String? = null,
    val gtin: String? = null,
    val price: Double? = null,
    val regularPrice: Double? = null,
    val available: Boolean = true,
)

/** Treffer einer Shop-Suche oder Aktionsseite. */
data class SearchHit(
    val shopId: String,
    val url: String,
    val name: String? = null,
    val imageUrl: String? = null,
    val price: Double? = null,
    val regularPrice: Double? = null,
) {
    val isOnSale get() = price != null && regularPrice != null && regularPrice > price + 0.009
    /** Rabatt in % gegenüber dem Streichpreis. */
    val discountPercent get() = if (isOnSale) (1 - price!! / regularPrice!!) * 100 else null
}

/** Reihenfolge von Treffern (Aktionen, Suche, beobachtete Kategorien). */
enum class SortMode(val label: String) { RECOMMENDED("Empfohlen"), CHEAPEST("Günstigste"), DISCOUNT("Grösster Rabatt") }

fun List<SearchHit>.sortedBy(mode: SortMode): List<SearchHit> = when (mode) {
    SortMode.RECOMMENDED -> this
    SortMode.CHEAPEST -> sortedWith(compareBy<SearchHit> { it.price == null }.thenBy { it.price ?: 0.0 })
    SortMode.DISCOUNT -> sortedWith(compareByDescending<SearchHit> { it.discountPercent ?: -1.0 }.thenBy { it.price ?: Double.MAX_VALUE })
}

/**
 * Beobachtete Kategorie / Suche im Warenkorb: statt eines Artikels eine ganze Liste, z. B. alle
 * Einhell-Aktionen bei Jumbo oder die Suche "Akkuschrauber" in allen Shops.
 */
data class Watch(
    val id: Long,
    val title: String,
    /** Suchbegriff, gesucht in allen aktivierten Shops mit App-Suche. */
    val query: String? = null,
    /** Shop der Liste; [ALL_SHOPS] = Aktionen aller aktivierten Shops. */
    val shopId: String? = null,
    /** Listen-Seite (Kategorie, Marke); null = Aktionsseite von [shopId]. */
    val url: String? = null,
    val brand: String? = null,
    val category: String? = null,
    val onlyReduced: Boolean = false,
    val hits: List<SearchHit> = emptyList(),
    /** Bereits gemeldete Treffer (URLs): neue Treffer erhöhen [newCount] und lösen eine Meldung aus. */
    val seen: Set<String> = emptySet(),
    val newCount: Int = 0,
    val lastChecked: Long? = null,
    val error: String? = null,
    val createdAt: Long = 0,
) {
    companion object { const val ALL_SHOPS = "*" }
}

/** Vom Benutzer hinzugefügter Shop (per Link). */
data class CustomShop(
    val id: String,
    val name: String,
    val host: String,
    /** Such-URL mit {q} als Platzhalter, null = nur im Browser suchen. */
    val searchUrl: String? = null,
    val dealsUrl: String? = null,
    val stores: Boolean = false,
)

enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Hell"), DARK("Dunkel") }

enum class ThemeStyle(val label: String) { KONTRAST("Kontrast"), FEUILLETON("Feuilleton"), MAGAZIN("Magazin"), TERMINAL("Terminal") }

data class Settings(
    val enabledShops: Set<String> = Shops.all.map { it.id }.toSet(),
    /** Prüfintervall im Hintergrund (Stunden). */
    val intervalHours: Int = 6,
    val notifications: Boolean = true,
    /** Melden ab Preissenkung von X %. */
    val dropPercent: Int = 3,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val style: ThemeStyle = ThemeStyle.KONTRAST,
    /** Suche und Preisvergleich: alle Shops, nur solche mit Filiale (abholen/vor Ort) oder nur Online-Shops. */
    val filter: ShopFilter = ShopFilter.ALL,
    val customShops: List<CustomShop> = emptyList(),
)

open class ScrapeException(message: String, val blocked: Boolean = false) : Exception(message)

/** Link eines Shops, den die App noch nicht kennt: kann als eigener Shop übernommen werden. */
class UnknownShopException(val url: String) : ScrapeException("Dieser Shop ist noch nicht in PocketActions.")
