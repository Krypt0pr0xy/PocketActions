package app.pocketactions.data

import app.pocketactions.ioDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/**
 * Lokaler Speicher: Warenkorb, Angebote und Preishistorie in einer JSON-Datei, Einstellungen in einer
 * zweiten. Alle Zugriffe laufen über einen Mutex; wurde die Datei von einem anderen Prozess/Worker
 * geändert, wird sie vor dem nächsten Zugriff neu gelesen.
 */
class Store(private val dir: KFile) {
    private val dbFile = KFile(dir, "basket.json")
    private val settingsFile = KFile(dir, "settings.json")
    private val lock = Mutex()

    private var products = ArrayList<Product>()
    private var offers = ArrayList<Offer>()
    private var history = ArrayList<PricePoint>()
    private var watches = ArrayList<Watch>()
    private var nextId = 1L
    private var loadedAt = -1L

    init { dir.mkdirs() }

    private fun ensureLoaded() {
        val m = if (dbFile.exists()) dbFile.lastModified() else 0L
        if (m == loadedAt) return
        products = ArrayList(); offers = ArrayList(); history = ArrayList(); watches = ArrayList(); nextId = 1
        if (dbFile.exists()) runCatching {
            val root = Json.parseToJsonElement(dbFile.readText()).jsonObject
            nextId = root.long("nextId") ?: 1
            root["products"]?.jsonArray?.forEach { e ->
                val o = e.jsonObject
                products += Product(
                    id = o.long("id")!!, name = o.str("name") ?: "?", imageUrl = o.str("image"), gtin = o.str("gtin"),
                    targetPrice = o.dbl("target"), quantity = o.int("qty") ?: 1, createdAt = o.long("created") ?: 0,
                )
            }
            root["offers"]?.jsonArray?.forEach { e ->
                val o = e.jsonObject
                offers += Offer(
                    productId = o.long("p")!!, shopId = o.str("shop")!!, url = o.str("url")!!, price = o.dbl("price"),
                    regularPrice = o.dbl("regular"), available = o.bool("avail") ?: true, lastChecked = o.long("checked"),
                    error = o.str("error"),
                )
            }
            root["watches"]?.jsonArray?.forEach { e ->
                val o = e.jsonObject
                watches += Watch(
                    id = o.long("id")!!, title = o.str("title") ?: "?", query = o.str("q"), shopId = o.str("shop"), url = o.str("url"),
                    brand = o.str("brand"), category = o.str("cat"), onlyReduced = o.bool("reduced") ?: false,
                    hits = o["hits"]?.jsonArray?.map { h ->
                        val x = h.jsonObject
                        SearchHit(x.str("s") ?: "", x.str("u") ?: "", x.str("n"), x.str("i"), x.dbl("p"), x.dbl("r"))
                    } ?: emptyList(),
                    seen = o["seen"]?.jsonArray?.map { it.jsonPrimitive.content }?.toSet() ?: emptySet(),
                    newCount = o.int("new") ?: 0, lastChecked = o.long("checked"), error = o.str("error"), createdAt = o.long("created") ?: 0,
                )
            }
            // Historie kompakt: [produkt, shop, preis, zeit]
            root["history"]?.jsonArray?.forEach { e ->
                val a = e.jsonArray
                history += PricePoint(
                    a[0].jsonPrimitive.long(), a[1].jsonPrimitive.content, a[2].jsonPrimitive.doubleOrNull ?: 0.0, a[3].jsonPrimitive.long(),
                )
            }
        }
        loadedAt = m
    }

    private fun save() {
        val root = buildJsonObject {
            put("version", 1)
            put("nextId", nextId)
            put("products", buildJsonArray {
                products.forEach { p ->
                    add(buildJsonObject {
                        put("id", p.id); put("name", p.name); putOpt("image", p.imageUrl); putOpt("gtin", p.gtin)
                        putOpt("target", p.targetPrice); put("qty", p.quantity); put("created", p.createdAt)
                    })
                }
            })
            put("offers", buildJsonArray {
                offers.forEach { o ->
                    add(buildJsonObject {
                        put("p", o.productId); put("shop", o.shopId); put("url", o.url); putOpt("price", o.price)
                        putOpt("regular", o.regularPrice); put("avail", o.available); putOpt("checked", o.lastChecked)
                        putOpt("error", o.error)
                    })
                }
            })
            put("watches", buildJsonArray {
                watches.forEach { w ->
                    add(buildJsonObject {
                        put("id", w.id); put("title", w.title); putOpt("q", w.query); putOpt("shop", w.shopId); putOpt("url", w.url)
                        putOpt("brand", w.brand); putOpt("cat", w.category); put("reduced", w.onlyReduced)
                        put("hits", buildJsonArray {
                            w.hits.forEach { h ->
                                add(buildJsonObject {
                                    put("s", h.shopId); put("u", h.url); putOpt("n", h.name); putOpt("i", h.imageUrl); putOpt("p", h.price); putOpt("r", h.regularPrice)
                                })
                            }
                        })
                        put("seen", JsonArray(w.seen.map { JsonPrimitive(it) }))
                        put("new", w.newCount); putOpt("checked", w.lastChecked); putOpt("error", w.error); put("created", w.createdAt)
                    })
                }
            })
            put("history", buildJsonArray {
                history.forEach { h ->
                    add(buildJsonArray {
                        add(JsonPrimitive(h.productId)); add(JsonPrimitive(h.shopId)); add(JsonPrimitive(h.price)); add(JsonPrimitive(h.time))
                    })
                }
            })
        }
        dbFile.writeAtomic(root.toString())
        loadedAt = dbFile.lastModified()
    }

    private suspend fun <T> read(block: () -> T): T = withContext(ioDispatcher) { lock.withLock { ensureLoaded(); block() } }
    private suspend fun <T> write(block: () -> T): T = withContext(ioDispatcher) { lock.withLock { ensureLoaded(); block().also { save() } } }

    // --- Artikel ---------------------------------------------------------------
    suspend fun products(): List<Product> = read { products.sortedByDescending { it.createdAt } }
    suspend fun product(id: Long): Product? = read { products.firstOrNull { it.id == id } }
    suspend fun productByGtin(gtin: String): Product? = read {
        val g = gtin.trimStart('0')
        products.firstOrNull { it.gtin != null && it.gtin.trimStart('0') == g }
    }

    suspend fun insertProduct(p: Product): Long = write {
        val id = nextId++
        products += p.copy(id = id)
        id
    }

    suspend fun updateProduct(p: Product) = write {
        val i = products.indexOfFirst { it.id == p.id }
        if (i >= 0) products[i] = p
    }

    suspend fun deleteProduct(id: Long) = write {
        products.removeAll { it.id == id }
        offers.removeAll { it.productId == id }
        history.removeAll { it.productId == id }
    }

    // --- Angebote --------------------------------------------------------------
    suspend fun offers(productId: Long? = null): List<Offer> = read { offers.filter { productId == null || it.productId == productId } }

    suspend fun upsertOffer(o: Offer) = write {
        val i = offers.indexOfFirst { it.productId == o.productId && it.shopId == o.shopId }
        if (i >= 0) offers[i] = o else offers += o
    }

    suspend fun deleteOffer(productId: Long, shopId: String) = write {
        offers.removeAll { it.productId == productId && it.shopId == shopId }
        history.removeAll { it.productId == productId && it.shopId == shopId }
    }

    // --- Beobachtete Kategorien -------------------------------------------------
    suspend fun watches(): List<Watch> = read { watches.sortedByDescending { it.createdAt } }
    suspend fun watch(id: Long): Watch? = read { watches.firstOrNull { it.id == id } }
    suspend fun insertWatch(w: Watch): Long = write { val id = nextId++; watches += w.copy(id = id); id }
    suspend fun updateWatch(w: Watch) = write { val i = watches.indexOfFirst { it.id == w.id }; if (i >= 0) watches[i] = w }
    suspend fun deleteWatch(id: Long) = write { watches.removeAll { it.id == id } }

    // --- Preishistorie ---------------------------------------------------------
    suspend fun addPricePoint(p: PricePoint) = write { history += p }

    suspend fun history(productId: Long, since: Long? = null): List<PricePoint> = read {
        history.filter { it.productId == productId && (since == null || it.time >= since) }.sortedBy { it.time }
    }

    suspend fun lastPricePoint(productId: Long, shopId: String): PricePoint? = read {
        history.filter { it.productId == productId && it.shopId == shopId }.maxByOrNull { it.time }
    }

    suspend fun lowestEver(productId: Long): Double? = read { history.filter { it.productId == productId }.minOfOrNull { it.price } }

    /** Viele Änderungen auf einmal (Demo-Daten): nur ein Schreibvorgang. */
    suspend fun bulk(products: List<Product>, offers: List<Offer>, points: List<PricePoint>): Unit = write {
        this.products += products
        this.offers += offers
        this.history += points
        nextId = maxOf(nextId, (this.products.maxOfOrNull { it.id } ?: 0) + 1)
    }

    suspend fun reserveIds(n: Int): Long = write { val first = nextId; nextId += n; first }

    suspend fun clearAll() = write { products.clear(); offers.clear(); history.clear(); watches.clear() }

    // --- Datensicherung -------------------------------------------------------
    /** Warenkorb, Preisverlauf, beobachtete Kategorien und Einstellungen als eine JSON-Datei. */
    suspend fun exportJson(): String = withContext(ioDispatcher) {
        lock.withLock {
            buildJsonObject {
                put("pocketactionsBackup", 1)
                put("basket", if (dbFile.exists()) Json.parseToJsonElement(dbFile.readText()) else JsonObject(emptyMap()))
                put("settings", if (settingsFile.exists()) Json.parseToJsonElement(settingsFile.readText()) else JsonObject(emptyMap()))
            }.toString()
        }
    }

    /** Ersetzt alle Daten durch eine Sicherung aus [exportJson]; danach [loadSettings] neu lesen. */
    suspend fun importJson(text: String) = withContext(ioDispatcher) {
        val root = runCatching { Json.parseToJsonElement(text).jsonObject }.getOrNull()
        if (root == null || root.int("pocketactionsBackup") == null) throw IllegalArgumentException("Keine PocketActions-Datensicherung")
        val basket = root["basket"] as? JsonObject ?: throw IllegalArgumentException("Sicherung ohne Warenkorb")
        lock.withLock {
            dbFile.writeAtomic(basket.toString())
            (root["settings"] as? JsonObject)?.takeIf { it.isNotEmpty() }?.let { settingsFile.writeAtomic(it.toString()) }
            loadedAt = -1L
        }
    }

    // --- Einstellungen ---------------------------------------------------------
    fun loadSettings(): Settings {
        if (!settingsFile.exists()) return Settings().also { Shops.custom = emptyList() }
        return runCatching {
            // eigene Shops zuerst bekannt machen (Standard-Auswahl, Shops.all)
            Shops.custom = Json.parseToJsonElement(settingsFile.readText()).jsonObject["custom"]?.jsonArray?.mapNotNull { e ->
                val c = e.jsonObject
                CustomShop(c.str("id") ?: return@mapNotNull null, c.str("name") ?: "?", c.str("host") ?: return@mapNotNull null,
                    c.str("search"), c.str("deals"), c.bool("stores") ?: false)
            }?.map(Shops::fromCustom) ?: emptyList()
            val o = Json.parseToJsonElement(settingsFile.readText()).jsonObject
            val d = Settings()
            Settings(
                enabledShops = o["shops"]?.jsonArray?.map { it.jsonPrimitive.content }?.toSet()?.let { saved ->
                    // Shops, die beim Speichern noch nicht existierten, sind eingeschaltet
                    val known = o["known"]?.jsonArray?.map { it.jsonPrimitive.content }?.toSet() ?: Shops.legacy
                    saved + Shops.all.map { it.id }.filter { it !in known }
                } ?: d.enabledShops,
                intervalHours = o.int("interval") ?: d.intervalHours,
                notifications = o.bool("notify") ?: d.notifications,
                dropPercent = o.int("drop") ?: d.dropPercent,
                theme = ThemeMode.entries.firstOrNull { it.name == o.str("theme") } ?: d.theme,
                style = ThemeStyle.entries.firstOrNull { it.name == o.str("style") } ?: d.style,
                filter = ShopFilter.entries.firstOrNull { it.name == o.str("filter") } ?: d.filter,
                customShops = o["custom"]?.jsonArray?.mapNotNull { e ->
                    val c = e.jsonObject
                    CustomShop(c.str("id") ?: return@mapNotNull null, c.str("name") ?: "?", c.str("host") ?: return@mapNotNull null,
                        c.str("search"), c.str("deals"), c.bool("stores") ?: false)
                } ?: emptyList(),
            )
        }.getOrDefault(Settings())
    }

    fun saveSettings(s: Settings) {
        settingsFile.writeAtomic(buildJsonObject {
            put("shops", JsonArray(s.enabledShops.map { JsonPrimitive(it) }))
            put("interval", s.intervalHours); put("notify", s.notifications); put("drop", s.dropPercent)
            Shops.custom = s.customShops.map(Shops::fromCustom)
            put("known", JsonArray(Shops.all.map { JsonPrimitive(it.id) }))
            put("custom", buildJsonArray {
                s.customShops.forEach { c ->
                    add(buildJsonObject {
                        put("id", c.id); put("name", c.name); put("host", c.host); putOpt("search", c.searchUrl); putOpt("deals", c.dealsUrl); put("stores", c.stores)
                    })
                }
            })
            put("theme", s.theme.name); put("style", s.style.name); put("filter", s.filter.name)
        }.toString())
    }
}

private fun JsonObject.prim(k: String) = (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }
private fun JsonObject.str(k: String) = prim(k)?.content
private fun JsonObject.long(k: String) = prim(k)?.longOrNull
private fun JsonObject.int(k: String) = prim(k)?.intOrNull
private fun JsonObject.dbl(k: String) = prim(k)?.doubleOrNull
private fun JsonObject.bool(k: String) = prim(k)?.booleanOrNull
private fun JsonPrimitive.long() = longOrNull ?: doubleOrNull?.toLong() ?: 0L

private fun kotlinx.serialization.json.JsonObjectBuilder.putOpt(k: String, v: String?) { if (v != null) put(k, v) }
private fun kotlinx.serialization.json.JsonObjectBuilder.putOpt(k: String, v: Double?) { if (v != null) put(k, v) }
private fun kotlinx.serialization.json.JsonObjectBuilder.putOpt(k: String, v: Long?) { if (v != null) put(k, v) }

