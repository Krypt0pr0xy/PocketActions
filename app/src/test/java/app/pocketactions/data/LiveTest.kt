package app.pocketactions.data

import app.pocketactions.net.Scraper
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Echte Abfrage bei allen Shops (nur mit -Plive=true): zeigt, welche Shops von hier aus antworten.
 * ./gradlew :app:testDebugUnitTest --tests '*LiveTest*' -Plive=true
 */
class LiveTest {
    @Test fun shops() {
        assumeTrue(System.getProperty("live") == "true")
        val s = Scraper()
        for (shop in Shops.all) {
            val r = runCatching { s.search(shop, "Sony WH-1000XM5", 4) }
            println("SEARCH ${shop.name}: " + r.fold({ "${it.size} Treffer, ${it.count { h -> h.price != null }} mit Preis: ${it.firstOrNull()}" }, { "FEHLER ${it.message}" }))
            r.getOrNull()?.firstOrNull()?.let { h ->
                println("  PRODUKT: " + runCatching { s.scrapeProduct(h.url) }.fold({ it.toString() }, { "FEHLER ${it.message}" }))
            }
            println("DEALS ${shop.name}: " + runCatching { s.deals(shop, 5) }.fold({ "${it.size} Treffer" }, { "FEHLER ${it.message}" }))
        }
    }
}
