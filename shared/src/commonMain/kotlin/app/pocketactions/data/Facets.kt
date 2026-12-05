package app.pocketactions.data

import app.pocketactions.Fmt

/** Marke und Kategorie eines Treffers (aus Name und Link), zum Filtern von Aktionslisten. */
object Facets {
    private val SKIP = setOf(
        "de", "fr", "it", "en", "de-ch", "fr-ch", "it-ch", "ch", "p", "product", "produkt", "products", "shop", "c", "s",
        "search", "suche", "promos", "promo", "aktionen", "angebote", "sale",
    )
    private val NO_BRAND = setOf("set", "neu", "new", "the", "die", "der", "das", "mini", "pack", "original", "damen", "herren", "kinder", "unisex")

    /** Spezifischste Kategorie aus dem Link-Pfad, z. B. /haushalt/staubsauger/x-123/p/1 -> "Staubsauger". */
    fun category(url: String): String? {
        val segs = Fmt.path(url).split('/').filter { it.isNotEmpty() }
        val end = segs.indexOfFirst { it == "p" || it == "product" || it == "produkt" }.let { if (it < 0) segs.size else it }
        val before = segs.subList(0, end).dropLast(if (end < segs.size) 1 else 1)   // letzter Teil ist der Artikel selbst
        val seg = before.lastOrNull { it.lowercase() !in SKIP && !it.any(Char::isDigit) && it.length > 2 } ?: return null
        return seg.replace('-', ' ').replace('_', ' ').trim().replaceFirstChar { it.uppercase() }
    }

    /** Marke = erstes Wort des Namens ("SONY WH-1000XM5" -> "Sony", "LUX Akkuschrauber" -> "LUX"). */
    fun brand(name: String?): String? {
        val w = name?.trim()?.split(Regex("[\\s,]+"))?.firstOrNull()?.trim('-', ':', '(', ')', '"', '®', '™') ?: return null
        if (w.length < 2 || w.none(Char::isLetter) || w.first().isLowerCase() || w.lowercase() in NO_BRAND) return null
        return if (w.length >= 4 && w == w.uppercase()) w.lowercase().replaceFirstChar { it.uppercase() } else w
    }

    fun matches(h: SearchHit, brand: String?, category: String?): Boolean =
        (brand == null || brand(h.name).equals(brand, ignoreCase = true)) && (category == null || category(h.url) == category)

    /** Häufigste Werte (mind. 2 Treffer), mit Anzahl. */
    fun top(hits: List<SearchHit>, of: (SearchHit) -> String?, max: Int = 20): List<Pair<String, Int>> =
        hits.mapNotNull(of).groupingBy { it }.eachCount().filter { it.value >= 2 }.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).take(max).map { it.key to it.value }
}
