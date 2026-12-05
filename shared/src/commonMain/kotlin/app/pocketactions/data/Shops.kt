package app.pocketactions.data

import app.pocketactions.Fmt

/**
 * Ein Distributor / Online-Shop. Neue Shops: hier einen Eintrag ergänzen (Host, Such-URL,
 * Aktionsseite und ein Regex, der Produkt-Links auf Such-/Aktionsseiten erkennt).
 */
class Shop(
    val id: String,
    val name: String,
    /** Markenfarbe (ARGB) für das Shop-Etikett. */
    val color: Long,
    val hosts: List<String>,
    private val search: (String) -> String,
    val dealsUrl: String,
    val productLink: Regex,
    /** Suchtreffer lädt der Shop erst per Script: in der App nicht abrufbar, nur „Im Browser“. */
    val browserSearchOnly: Boolean = false,
) {
    val baseUrl get() = "https://${hosts.first()}"
    fun searchUrl(query: String) = search(Fmt.encode(query))
    fun matches(url: String) = Fmt.host(url) in hosts
}

object Shops {
    val all = listOf(
        Shop(
            "brack", "Brack", 0xFFE30613, listOf("www.brack.ch", "brack.ch"),
            { "https://www.brack.ch/search?query=$it" },
            "https://www.brack.ch/aktionen",
            Regex("""^/(?!search|aktionen|marken|c/)[a-z0-9\-]+-\d{5,}$"""),
        ),
        Shop(
            "galaxus", "Galaxus", 0xFF1F2A44, listOf("www.galaxus.ch", "galaxus.ch"),
            { "https://www.galaxus.ch/de/search?q=$it" },
            "https://www.galaxus.ch/de/daily-deal",
            Regex("""^/(de|fr|it|en)/s\d+/product/[^?#]+-\d+$"""),
        ),
        Shop(
            "digitec", "Digitec", 0xFF005598, listOf("www.digitec.ch", "digitec.ch"),
            { "https://www.digitec.ch/de/search?q=$it" },
            "https://www.digitec.ch/de/daily-deal",
            Regex("""^/(de|fr|it|en)/s\d+/product/[^?#]+-\d+$"""),
        ),
        Shop(
            "interdiscount", "Interdiscount", 0xFFD5001C, listOf("www.interdiscount.ch", "interdiscount.ch"),
            { "https://www.interdiscount.ch/de/search?search=$it" },
            "https://www.interdiscount.ch/de/aktionen",
            Regex("""^/(de|fr|it)/product/[^?#]+$"""),
        ),
        Shop(
            "microspot", "Microspot", 0xFF00A0DF, listOf("www.microspot.ch", "microspot.ch"),
            { "https://www.microspot.ch/de/search?search=$it" },
            "https://www.microspot.ch/de/aktionen",
            Regex("""^/(de|fr|it)/[^?#]+--p\d+$"""),
        ),
        Shop(
            "mediamarkt", "MediaMarkt", 0xFFDF0000, listOf("www.mediamarkt.ch", "mediamarkt.ch"),
            { "https://www.mediamarkt.ch/de/search.html?query=$it" },
            "https://www.mediamarkt.ch/de/promo-list/show_all?query=show_all",
            Regex("""^/(de|fr|it)/product/_[^?#]+\.html$"""),
        ),
        Shop(
            "fust", "Fust", 0xFFE2001A, listOf("www.fust.ch", "fust.ch"),
            { "https://www.fust.ch/search?q=$it" },
            "https://www.fust.ch/promos/aktionen",
            Regex("""^(/[a-z0-9\-]+)+/p/\d{6,}$"""),
            browserSearchOnly = true,
        ),
    )

    fun byId(id: String): Shop? = all.firstOrNull { it.id == id }
    fun forUrl(url: String): Shop? = all.firstOrNull { it.matches(url) }
    fun name(id: String) = byId(id)?.name ?: id
    fun index(id: String) = all.indexOfFirst { it.id == id }
}
