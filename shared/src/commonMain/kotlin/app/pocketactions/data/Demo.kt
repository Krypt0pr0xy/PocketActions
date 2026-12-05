package app.pocketactions.data

import kotlin.random.Random

/** Beispielartikel mit simulierter Preishistorie (6 Monate) zum Ausprobieren ohne Internet. */
suspend fun loadDemoData(store: Store, now: Long) {
    val rnd = Random(42)
    val day = 86_400_000L
    val demo = listOf(
        Triple("Sony WH-1000XM5 Kopfhörer, Schwarz", 329.0, listOf("brack", "galaxus", "digitec", "interdiscount", "mediamarkt")),
        Triple("Apple AirPods Pro (2. Generation, USB-C)", 229.0, listOf("brack", "galaxus", "microspot", "interdiscount", "mediamarkt")),
        Triple("Nintendo Switch 2", 469.0, listOf("galaxus", "digitec", "microspot", "mediamarkt")),
        Triple("Samsung Galaxy Tab S10 FE 128 GB", 449.0, listOf("brack", "galaxus", "interdiscount", "microspot")),
    )
    val firstId = store.reserveIds(demo.size)
    val products = ArrayList<Product>(); val offers = ArrayList<Offer>(); val points = ArrayList<PricePoint>()
    demo.forEachIndexed { i, (name, base, shops) ->
        val id = firstId + i
        products += Product(id, name, createdAt = now - i)
        for (shopId in shops) {
            var price = base * (0.95 + rnd.nextDouble() * 0.12)
            var regular: Double? = null
            var last = 0.0
            var d = 180
            while (d >= 0) {
                if (rnd.nextDouble() < 0.18) price *= 0.985 + rnd.nextDouble() * 0.03
                var p = price
                val sale = rnd.nextDouble() < 0.06
                if (sale) p = price * (0.82 + rnd.nextDouble() * 0.08)
                p = kotlin.math.round(p * 20) / 20 - 0.05 // ,95-Preise
                points += PricePoint(id, shopId, p, now - d * day - rnd.nextInt(12) * 3_600_000L)
                last = p
                regular = if (sale && d < 3) kotlin.math.round(price * 20) / 20 - 0.05 else null
                d -= 1 + rnd.nextInt(3)
            }
            offers += Offer(id, shopId, Shops.byId(shopId)!!.searchUrl(name), last, regular, true, now)
        }
    }
    store.bulk(products, offers, points)
}
