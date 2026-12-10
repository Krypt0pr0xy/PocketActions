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
    /** Filialen in der Schweiz: vor Ort kaufen oder online bestellen und im Laden abholen. */
    val stores: Boolean,
    val kind: ShopKind,
    /** Suchtreffer lädt der Shop erst per Script: in der App nicht abrufbar, nur „Im Browser“. */
    val browserSearchOnly: Boolean = false,
) {
    val baseUrl get() = "https://${hosts.first()}"
    fun searchUrl(query: String) = search(Fmt.encode(query))
    fun matches(url: String) = Fmt.host(url) in hosts
}

enum class ShopKind(val label: String) {
    ELEKTRONIK("Elektronik & Haushalt"), LEBENSMITTEL("Lebensmittel"), BAUMARKT("Baumarkt & Garten"), WARENHAUS("Warenhaus & Wohnen"), SPORT("Sport"), EIGENE("Eigene Shops"),
}

/** Welche Shops die Suche und der Preisvergleich zeigen. */
enum class ShopFilter(val label: String) { ALL("Alle Shops"), STORE("Im Laden abholbar"), ONLINE("Nur online") }

fun ShopFilter.accepts(s: Shop) = when (this) { ShopFilter.ALL -> true; ShopFilter.STORE -> s.stores; ShopFilter.ONLINE -> !s.stores }

/** Suchbegriff als Pfad-Teil (/search/sony%20wh) statt Query (?q=sony+wh). */
private fun path(q: String) = q.replace("+", "%20")

/** Eigene Shops: Pfad mit langer Artikelnummer oder /p/, /product/, /produkt/, /artikel/. */
private val GENERIC_LINK = Regex("""^/.*(\d{5,}|/p/|/products?/|/produkte?/|/artikel/|/item/|/dp/).*$""", RegexOption.IGNORE_CASE)

/** Produkt-Links der Form …/p/<id> (viele Shops auf SAP Commerce). */
private val P_LINK = Regex("""^(/[a-z0-9\-]+)*/p/[^?#/]+$""")

object Shops {
    /** Shops, die es vor dem Umbau auf mehr Shops gab: neue Shops werden bei bestehenden Einstellungen eingeschaltet. */
    val legacy = setOf("brack", "galaxus", "digitec", "interdiscount", "microspot", "mediamarkt", "fust")

    /** Vom Benutzer hinzugefügte Shops (Einstellungen), gesetzt beim Laden der Einstellungen. */
    var custom: List<Shop> = emptyList()

    val all: List<Shop> get() = builtin + custom

    /** Eigener Shop -> Shop: Produkt-Links erkennt ein allgemeines Muster (Artikelnummer oder /p/, /product/ im Pfad). */
    fun fromCustom(c: CustomShop) = Shop(
        c.id, c.name, 0xFF546E7A, listOf(c.host, c.host.removePrefix("www."), "www." + c.host.removePrefix("www.")).distinct(),
        { q -> c.searchUrl?.replace("{q}", q) ?: "https://${c.host}/" },
        c.dealsUrl ?: "https://${c.host}/",
        GENERIC_LINK, stores = c.stores, kind = ShopKind.EIGENE, browserSearchOnly = c.searchUrl == null,
    )

    /** Neuer eigener Shop aus einem beliebigen Link der Website. */
    fun customFromUrl(url: String, name: String? = null, searchUrl: String? = null, stores: Boolean = false): CustomShop? {
        val host = Fmt.host(url) ?: return null
        val base = host.removePrefix("www.").substringBeforeLast('.')
        val n = name?.trim()?.ifEmpty { null } ?: base.split('.', '-').joinToString(" ") { it.replaceFirstChar(Char::uppercase) }
        return CustomShop("custom-" + host.removePrefix("www."), n, host, searchUrl?.let(::searchTemplate), null, stores)
    }

    /**
     * Such-Link -> Vorlage: Benutzer sucht im Shop nach "pocket" und fügt den Link ein; das Wort wird zu {q}.
     * Enthält der Link schon {q}, bleibt er so.
     */
    fun searchTemplate(link: String): String? {
        val t = link.trim()
        if ("{q}" in t) return t
        val i = t.indexOf("pocket", ignoreCase = true)
        return if (i < 0) null else t.substring(0, i) + "{q}" + t.substring(i + 6)
    }

    val builtin = listOf(
        Shop(
            "brack", "Brack", 0xFFE30613, listOf("www.brack.ch", "brack.ch"),
            { "https://www.brack.ch/search?query=$it" },
            "https://www.brack.ch/aktionen",
            Regex("""^/(?!search|aktionen|marken|c/)[a-z0-9\-]+-\d{5,}$"""),
            stores = false, kind = ShopKind.ELEKTRONIK,
        ),
        Shop(
            "galaxus", "Galaxus", 0xFF1F2A44, listOf("www.galaxus.ch", "galaxus.ch"),
            { "https://www.galaxus.ch/de/search?q=$it" },
            "https://www.galaxus.ch/de/daily-deal",
            Regex("""^/(de|fr|it|en)/s\d+/product/[^?#]+-\d+$"""),
            stores = true, kind = ShopKind.ELEKTRONIK, browserSearchOnly = true,
        ),
        Shop(
            "digitec", "Digitec", 0xFF005598, listOf("www.digitec.ch", "digitec.ch"),
            { "https://www.digitec.ch/de/search?q=$it" },
            "https://www.digitec.ch/de/daily-deal",
            Regex("""^/(de|fr|it|en)/s\d+/product/[^?#]+-\d+$"""),
            stores = true, kind = ShopKind.ELEKTRONIK, browserSearchOnly = true,
        ),
        Shop(
            "interdiscount", "Interdiscount", 0xFFD5001C, listOf("www.interdiscount.ch", "interdiscount.ch"),
            { "https://www.interdiscount.ch/de/search?search=$it" },
            "https://www.interdiscount.ch/de",
            Regex("""^/(de|fr|it)/product/[^?#]+$"""),
            stores = true, kind = ShopKind.ELEKTRONIK,
        ),
        Shop(
            "microspot", "Microspot", 0xFF00A0DF, listOf("www.microspot.ch", "microspot.ch"),
            { "https://www.microspot.ch/de/search?search=$it" },
            "https://www.microspot.ch/de",
            Regex("""^/(de|fr|it)/[^?#]+--p\d+$"""),
            stores = true, kind = ShopKind.ELEKTRONIK,
        ),
        Shop(
            "mediamarkt", "MediaMarkt", 0xFFDF0000, listOf("www.mediamarkt.ch", "mediamarkt.ch"),
            { "https://www.mediamarkt.ch/de/search.html?query=$it" },
            "https://www.mediamarkt.ch/de/promo-list/show_all?query=show_all",
            Regex("""^/(de|fr|it)/product/_[^?#]+\.html$"""),
            stores = true, kind = ShopKind.ELEKTRONIK,
        ),
        Shop(
            "fust", "Fust", 0xFFE2001A, listOf("www.fust.ch", "fust.ch"),
            { "https://www.fust.ch/search?q=$it" },
            "https://www.fust.ch/promos/aktionen",
            Regex("""^(/[a-z0-9\-]+)+/p/\d{6,}$"""),
            stores = true, kind = ShopKind.ELEKTRONIK, browserSearchOnly = true,
        ),
        Shop(
            "nettoshop", "Nettoshop", 0xFF00A651, listOf("www.nettoshop.ch", "nettoshop.ch"),
            { "https://www.nettoshop.ch/search?q=$it" },
            "https://www.nettoshop.ch/promos/aktionen",
            P_LINK, stores = false, kind = ShopKind.ELEKTRONIK, browserSearchOnly = true,
        ),
        Shop(
            "conrad", "Conrad", 0xFF0062A8, listOf("www.conrad.ch", "conrad.ch"),
            { "https://www.conrad.ch/de/search.html?search=$it" },
            "https://www.conrad.ch/de/angebote.html",
            Regex("""^/(de|fr|it|en)/p/[^?#]+\.html$"""), stores = false, kind = ShopKind.ELEKTRONIK,
        ),
        Shop(
            "jumbo", "Jumbo", 0xFFB38600, listOf("www.jumbo.ch", "jumbo.ch"),
            { "https://www.jumbo.ch/de/search?q=$it" },
            "https://www.jumbo.ch/de/aktionen",
            P_LINK, stores = true, kind = ShopKind.BAUMARKT,
        ),
        Shop(
            "hornbach", "Hornbach", 0xFFE8750F, listOf("www.hornbach.ch", "hornbach.ch"),
            { "https://www.hornbach.ch/s/${path(it)}" },
            "https://www.hornbach.ch/aktionen/",
            Regex("""^(/[a-z0-9\-]+)*/p/[^?#]+/\d+/?$"""), stores = true, kind = ShopKind.BAUMARKT, browserSearchOnly = true,
        ),
        Shop(
            "bauhaus", "Bauhaus", 0xFFE30613, listOf("www.bauhaus.ch", "bauhaus.ch"),
            { "https://www.bauhaus.ch/de/search?text=$it" },
            "https://www.bauhaus.ch/de/angebote",
            P_LINK, stores = true, kind = ShopKind.BAUMARKT,
        ),
        Shop(
            "obi", "OBI", 0xFFE8650A, listOf("www.obi.ch", "obi.ch"),
            { "https://www.obi.ch/search/${path(it)}/" },
            "https://www.obi.ch/angebote",
            Regex("""^(/[a-z0-9\-]+)+/p/\d{5,}$"""), stores = true, kind = ShopKind.BAUMARKT,
        ),
        Shop(
            "landi", "Landi", 0xFFE2001A, listOf("www.landi.ch", "landi.ch"),
            { "https://www.landi.ch/shop/suche?q=$it" },
            "https://www.landi.ch/laden/aktuell/top-angebote",
            Regex("""^/shop/[a-z0-9\-]+_\d{7,}$"""), stores = true, kind = ShopKind.BAUMARKT, browserSearchOnly = true,
        ),
        Shop(
            // Supermarkt und Do it + Garden; Suche und Aktionen lädt migros.ch per Script: Browser der App
            "migros", "Migros", 0xFFFF6600, listOf("www.migros.ch", "migros.ch"),
            { "https://www.migros.ch/de/search?query=$it" },
            "https://www.migros.ch/de/offers/home",
            Regex("""^/(de|fr|it)/product/[^?#]+$"""), stores = true, kind = ShopKind.LEBENSMITTEL, browserSearchOnly = true,
        ),
        Shop(
            // Supermarkt und Bau+Hobby (coop.ch hat Bot-Schutz: Suche über den Browser der App)
            "coop", "Coop", 0xFFE5501E, listOf("www.coop.ch", "coop.ch"),
            { "https://www.coop.ch/de/search/?text=$it" },
            "https://www.coop.ch/de/aktionen/aktuelle-aktionen/c/m_1011",
            P_LINK, stores = true, kind = ShopKind.LEBENSMITTEL, browserSearchOnly = true,
        ),
        Shop(
            // Aktionen und Produktseiten direkt, die Suche lädt per Script
            "denner", "Denner", 0xFFE2001A, listOf("www.denner.ch", "denner.ch"),
            { "https://www.denner.ch/de/search?q=$it" },
            "https://www.denner.ch/de/aktionen",
            Regex("""^/(de|fr|it)/.+~p\d+$"""), stores = true, kind = ShopKind.LEBENSMITTEL, browserSearchOnly = true,
        ),
        Shop(
            // Angebote stehen als JSON in der Startseite, Produktseiten direkt; Suche per Script
            "lidl", "Lidl", 0xFF0050AA, listOf("www.lidl.ch", "lidl.ch"),
            { "https://www.lidl.ch/q/de-CH/search?q=$it" },
            "https://www.lidl.ch/",
            Regex("""^/p/de-CH/[^/]+/p\d+$"""), stores = true, kind = ShopKind.LEBENSMITTEL, browserSearchOnly = true,
        ),
        Shop(
            "aldi", "Aldi", 0xFF00005F, listOf("www.aldi-suisse.ch", "aldi-suisse.ch"),
            { "https://www.aldi-suisse.ch/de/search?q=$it" },
            "https://www.aldi-suisse.ch/de/aktionen-und-angebote",
            Regex("""^/de/p/.+$"""), stores = true, kind = ShopKind.LEBENSMITTEL, browserSearchOnly = true,
        ),
        Shop(
            "manor", "Manor", 0xFFD0021B, listOf("www.manor.ch", "manor.ch"),
            { "https://www.manor.ch/de/search?text=$it" },
            "https://www.manor.ch/de/u/sale",
            P_LINK, stores = true, kind = ShopKind.WARENHAUS, browserSearchOnly = true,
        ),
        Shop(
            "ottos", "Otto's", 0xFFE3000F, listOf("www.ottos.ch", "ottos.ch"),
            { "https://www.ottos.ch/de/search?text=$it" },
            "https://www.ottos.ch/de/prospekte",
            P_LINK, stores = true, kind = ShopKind.WARENHAUS, browserSearchOnly = true,
        ),
        Shop(
            "ikea", "IKEA", 0xFF0058A3, listOf("www.ikea.com"),
            { "https://www.ikea.com/ch/de/search/?q=$it" },
            "https://www.ikea.com/ch/de/offers/",
            Regex("""^/ch/(de|fr|it|en)/p/[^?#]+-\d+/?$"""), stores = true, kind = ShopKind.WARENHAUS, browserSearchOnly = true,
        ),
        Shop(
            "pfister", "Pfister", 0xFF1D1D1B, listOf("www.pfister.ch", "pfister.ch"),
            { "https://www.pfister.ch/de/suche?q=$it" },
            "https://www.pfister.ch/de/sale",
            P_LINK, stores = true, kind = ShopKind.WARENHAUS, browserSearchOnly = true,
        ),
        Shop(
            "conforama", "Conforama", 0xFF0082C3, listOf("www.conforama.ch", "conforama.ch"),
            { "https://www.conforama.ch/de/search?q=$it" },
            "https://www.conforama.ch/de/",
            P_LINK, stores = true, kind = ShopKind.WARENHAUS, browserSearchOnly = true,
        ),
        Shop(
            "decathlon", "Decathlon", 0xFF3643BA, listOf("www.decathlon.ch", "decathlon.ch"),
            { "https://www.decathlon.ch/de/search?Ntt=$it" },
            "https://www.decathlon.ch/de/angebote",
            Regex("""^/(de|fr|it)/p/[^?#]+$"""), stores = true, kind = ShopKind.SPORT,
        ),
        Shop(
            "ochsner", "Ochsner Sport", 0xFFE10019, listOf("www.ochsnersport.ch", "ochsnersport.ch"),
            { "https://www.ochsnersport.ch/de-ch/search/${path(it)}" },
            "https://www.ochsnersport.ch/de-ch/c/alle-sale-4171",
            Regex("""^/(de|fr|it)-ch/p/[^?#]+-\d+$"""), stores = true, kind = ShopKind.SPORT,
        ),
    )

    fun byId(id: String): Shop? = all.firstOrNull { it.id == id }
    fun forUrl(url: String): Shop? = all.firstOrNull { it.matches(url) }
    fun name(id: String) = byId(id)?.name ?: id
    fun index(id: String) = all.indexOfFirst { it.id == id }
}
