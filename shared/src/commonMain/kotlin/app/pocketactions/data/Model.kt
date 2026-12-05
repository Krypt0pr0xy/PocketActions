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
)

class ScrapeException(message: String, val blocked: Boolean = false) : Exception(message)
