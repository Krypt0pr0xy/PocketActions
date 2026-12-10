package app.pocketactions

import app.pocketactions.data.ScrapeException

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.pocketactions.data.Note
import app.pocketactions.data.Offer
import app.pocketactions.data.PriceMonitor
import app.pocketactions.data.PricePoint
import app.pocketactions.data.Product
import app.pocketactions.data.SearchHit
import app.pocketactions.data.Settings
import app.pocketactions.data.SortMode
import app.pocketactions.data.Watch
import app.pocketactions.data.CustomShop
import app.pocketactions.data.Shop
import app.pocketactions.data.ShopFilter
import app.pocketactions.data.accepts
import app.pocketactions.data.Shops
import app.pocketactions.data.Store
import app.pocketactions.data.loadDemoData
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Tab(val label: String) { BASKET("Warenkorb"), SEARCH("Suche"), DEALS("Aktionen"), SETTINGS("Einstellungen") }

enum class Screen { MAIN, PRODUCT, ADD, WATCH, BROWSER }

/** Zeitraum im Preisverlauf. */
enum class Range(val label: String, val days: Int?) { WEEK("7T", 7), MONTH("30T", 30), QUARTER("90T", 90), YEAR("1J", 365), ALL("Alle", null) }

class BasketItem(val product: Product, val offers: List<Offer>, val priceWeekAgo: Double?, val filter: ShopFilter = ShopFilter.ALL) {
    /** Bester Preis unter den Shops, die zum Filter (im Laden / online) passen. */
    val best get() = PriceMonitor.best(offers.filter { o -> Shops.byId(o.shopId)?.let { filter.accepts(it) } ?: true })

    /** Veränderung des Bestpreises gegenüber vor 7 Tagen (%). */
    val weekChange: Double?
        get() {
            val b = best?.price ?: return null
            val old = priceWeekAgo ?: return null
            return if (old == 0.0) null else (b - old) / old * 100
        }
}

class ProductDetail(val product: Product, val offers: List<Offer>, val history: List<PricePoint>, val lowest: Double?)

class ShopResult(val shop: Shop) {
    var hits by mutableStateOf<List<SearchHit>>(emptyList())
    var error by mutableStateOf<String?>(null)
    var loading by mutableStateOf(true)
    /** Bot-Schutz: im Browser der App öffnen (dort Treffer übernehmen), danach erneut versuchen. */
    var blocked by mutableStateOf(false)
}

class BasketDeal(val product: Product, val offer: Offer, val reason: String, val percent: Double?)

/** Zustand der App; alle Arbeit läuft in [scope]. */
class AppState(val store: Store, private val scope: CoroutineScope, val monitor: PriceMonitor = PriceMonitor(store)) {
    var settings by mutableStateOf(store.loadSettings()); private set
    var tab by mutableStateOf(Tab.BASKET)
    var screen by mutableStateOf(Screen.MAIN); private set
    var message by mutableStateOf<String?>(null)

    /** Plattform: Hintergrundprüfung planen, Benachrichtigungen anzeigen, Links öffnen. */
    var onSettingsChanged: (Settings) -> Unit = {}
    var onNotes: (List<Note>) -> Unit = {}

    // Warenkorb
    var items by mutableStateOf<List<BasketItem>>(emptyList()); private set
    var loaded by mutableStateOf(false); private set
    var refreshing by mutableStateOf(false); private set

    var watches by mutableStateOf<List<Watch>>(emptyList()); private set
    var watch by mutableStateOf<Watch?>(null); private set
    var watchLoading by mutableStateOf(false); private set

    /** Reihenfolge der Treffer in Aktionen, Suche und Kategorien. */
    var sort by mutableStateOf(SortMode.RECOMMENDED)
    /** Filter innerhalb einer Treffer-Liste (Aktionen / Kategorie). */
    var facetBrand by mutableStateOf<String?>(null)
    var facetCategory by mutableStateOf<String?>(null)

    // Artikel
    var detail by mutableStateOf<ProductDetail?>(null); private set
    var range by mutableStateOf(Range.QUARTER)
    var busy by mutableStateOf(false); private set

    // Hinzufügen
    var query by mutableStateOf("")
    var lastQuery by mutableStateOf(""); private set
    val results = mutableStateListOf<ShopResult>()
    var urlText by mutableStateOf("")
    var addStatus by mutableStateOf<String?>(null); private set
    var addTab by mutableStateOf(0)

    // Aktionen
    var basketDeals by mutableStateOf<List<BasketDeal>>(emptyList()); private set
    var dealShop by mutableStateOf<String?>(null); private set
    val dealHits = mutableStateMapOf<String, List<SearchHit>>()
    val dealErrors = mutableStateMapOf<String, String>()
    var dealsLoading by mutableStateOf(false); private set
    val adding = mutableStateMapOf<String, Boolean>()

    val enabledShops: List<Shop> get() = Shops.all.filter { it.id in settings.enabledShops }

    fun start() {
        reload()
        loadDeals()
    }

    private fun say(t: String) { message = t }

    private fun launchSafe(block: suspend () -> Unit) = scope.launch {
        try { block() } catch (e: Exception) { say(e.message ?: e.toString()) }
    }

    // --- Navigation -------------------------------------------------------------
    fun selectTab(t: Tab) {
        tab = t
        if (t == Tab.BASKET) reload()
        if (t == Tab.DEALS) loadBasketDeals()
    }

    fun back() {
        when (screen) {
            Screen.MAIN -> {}
            Screen.BROWSER -> {
                screen = browserFrom
                // Nach dem Browser gesperrte Shops neu versuchen
                val sh = browserShop
                if (sh != null && browserFromSearch) results.firstOrNull { it.shop.id == sh.id && it.hits.isEmpty() && !sh.browserSearchOnly }?.let { retryShop(it) }
                if (browserFrom == Screen.PRODUCT && detail != null) refreshProduct()
                if (sh != null && !browserFromSearch && browserFrom == Screen.MAIN && dealShop == sh.id && dealHits[sh.id].isNullOrEmpty()) selectDealShop(sh.id, force = true)
            }
            else -> { screen = Screen.MAIN; detail = null; watch = null; reload() }
        }
    }

    fun openProduct(id: Long) {
        screen = Screen.PRODUCT
        range = Range.QUARTER
        loadDetail(id)
    }

    // In-App-Browser: Shops, deren Suche nur im Browser geht (Script / Bot-Schutz)
    var browserShop by mutableStateOf<Shop?>(null); private set
    var browserUrl by mutableStateOf(""); private set
    private var browserFrom = Screen.MAIN
    private var browserFromSearch = false

    fun openBrowser(shop: Shop, url: String) {
        if (screen != Screen.BROWSER) { browserFrom = screen; browserFromSearch = screen == Screen.MAIN && tab == Tab.SEARCH }
        browserShop = shop; browserUrl = url
        screen = Screen.BROWSER
    }

    /** Treffer, die der Benutzer im In-App-Browser gesehen hat, in die Suchergebnisse übernehmen. */
    fun takeBrowserHits(shop: Shop, hits: List<SearchHit>) {
        if (browserFromSearch) {
            val r = results.firstOrNull { it.shop.id == shop.id } ?: ShopResult(shop).also { results.add(it) }
            r.hits = hits; r.error = null; r.loading = false
        } else {
            dealHits[shop.id] = hits; dealErrors.remove(shop.id)
        }
        screen = browserFrom
        say("${hits.size} Treffer von ${shop.name} übernommen")
    }

    /** Produktseite, die gerade im In-App-Browser angezeigt wird, hinzufügen (ohne erneuten Abruf). */
    fun addFromBrowserPage(shop: Shop, url: String, html: String) = runAdd { monitor.addFromPage(shop, url, html) }

    /** Toppreise-Produktseite aus dem Browser der App übernehmen (Preise aller bekannten Shops). */
    fun addFromToppreise(url: String, html: String) = runAdd { monitor.addFromToppreise(url, html) }

    /**
     * Ergebnis des Scanners: EAN/Barcode -> in allen Shops suchen; Link eines Shops -> hinzufügen;
     * Toppreise-Link -> im Browser der App; anderer Link -> in den Reiter Link; sonst Text suchen.
     */
    fun handleScan(raw: String) {
        val code = raw.trim()
        val url = Fmt.extractUrl(code)
        when {
            url != null && app.pocketactions.net.Toppreise.shop.matches(url) -> openBrowser(app.pocketactions.net.Toppreise.shop, url)
            url != null && Shops.forUrl(url) != null -> { addTab = 1; urlText = url; addUrl() }
            url != null -> { addTab = 1; urlText = url; say("Link gescannt – \"Hinzufügen\" tippen, um den Shop zu übernehmen") }
            else -> { addTab = 0; query = code; search() }
        }
    }

    /** Reiter "Suche" öffnen (Suchen / Link / Kategorie). Ergebnisse bleiben erhalten. */
    fun openAdd(tab: Int = 0) {
        addTab = tab
        screen = Screen.MAIN
        this.tab = Tab.SEARCH
    }

    // --- Zusammenführen: mehrere Treffer (verschiedene Shops) als ein Artikel ----------
    val selected = mutableStateListOf<SearchHit>()

    /** Langes Drücken: Treffer auswählen und gleiche Artikel aus anderen Shops vorschlagen. */
    fun startMerge(h: SearchHit) {
        selected.clear(); selected += h
        val name = h.name ?: return
        val others = results.filter { it.shop.id != h.shopId }.mapNotNull { r ->
            r.hits.map { it to PriceMonitor.nameSimilarity(it.name ?: "", name) }.filter { it.second >= 0.6 }.maxByOrNull { it.second }?.first
        }
        selected += others
    }

    fun toggleSelected(h: SearchHit) {
        val i = selected.indexOfFirst { it.url == h.url }
        if (i >= 0) selected.removeAt(i) else selected += h
    }

    fun isSelected(h: SearchHit) = selected.any { it.url == h.url }

    /** Ausgewählte Treffer als einen Artikel mit mehreren Angeboten hinzufügen (je Shop ein Angebot). */
    fun addMerged() {
        val hits = selected.distinctBy { it.shopId }
        if (hits.isEmpty()) return
        selected.clear()
        runAdd {
            val id = monitor.addFromHit(hits.first())
            for (h in hits.drop(1)) runCatching { monitor.addOfferFromHit(id, h) }
            id
        }
    }

    // --- Warenkorb --------------------------------------------------------------
    fun reload() = launchSafe {
        val products = store.products()
        val all = store.offers()
        val weekAgo = nowMillis() - 7 * DAY
        items = products.map { p ->
            val hist = store.history(p.id, since = weekAgo - 3 * DAY)
            val perShop = HashMap<String, Double>()
            for (h in hist) if (h.time < weekAgo) perShop[h.shopId] = h.price
            BasketItem(p, all.filter { it.productId == p.id }, perShop.values.minOrNull(), settings.filter)
        }
        watches = store.watches()
        loaded = true
    }

    fun refreshAll() = launchSafe {
        if (refreshing) return@launchSafe
        refreshing = true
        try {
            val r = monitor.refreshAll(settings)
            if (settings.notifications) onNotes(r.notes)
            say("${r.checked} Preise geprüft" + (if (r.failed > 0) ", ${r.failed} fehlgeschlagen" else "") + (if (r.drops > 0) ", ${r.drops} Preissenkung(en)!" else ""))
        } finally {
            refreshing = false
            reload()
        }
    }

    // --- Artikel ----------------------------------------------------------------
    private fun loadDetail(id: Long) = launchSafe {
        val p = store.product(id) ?: run { back(); return@launchSafe }
        detail = ProductDetail(p, store.offers(id).sortedBy { it.price ?: 1e12 }, store.history(id), store.lowestEver(id))
    }

    private fun withBusy(block: suspend (Product) -> Unit) = launchSafe {
        val p = detail?.product ?: return@launchSafe
        busy = true
        try { block(p) } finally { busy = false; loadDetail(p.id) }
    }

    fun refreshProduct() = withBusy { p ->
        val r = monitor.refreshProduct(p, settings)
        if (settings.notifications) onNotes(r.notes)
        say(if (r.failed > 0) "${r.failed} von ${r.checked} Shops nicht erreichbar" else "${r.checked} Preise geprüft")
    }

    fun discover() = withBusy { p ->
        val n = monitor.discoverOffers(p, settings.enabledShops)
        say(if (n == 0) "Keine weiteren Angebote gefunden" else "$n weitere(s) Angebot(e) gefunden")
    }

    fun setTarget(target: Double?, qty: Int) = withBusy { p ->
        store.updateProduct(p.copy(targetPrice = target, quantity = qty.coerceAtLeast(1)))
    }

    fun deleteProduct() = launchSafe {
        val p = detail?.product ?: return@launchSafe
        store.deleteProduct(p.id)
        back()
    }

    fun deleteOffer(o: Offer) = withBusy { store.deleteOffer(o.productId, o.shopId) }

    /** Punkte im gewählten Zeitraum; der letzte Punkt davor wird an den Rand gesetzt. */
    fun visibleHistory(d: ProductDetail): List<PricePoint> {
        val days = range.days ?: return d.history
        val since = nowMillis() - days * DAY
        val before = HashMap<String, PricePoint>()
        val result = ArrayList<PricePoint>()
        for (h in d.history) if (h.time < since) before[h.shopId] = h else result += h
        return before.values.map { it.copy(time = since) } + result
    }

    // --- Hinzufügen -------------------------------------------------------------
    fun search() = launchSafe {
        val q = query.trim()
        if (q.isEmpty()) return@launchSafe
        lastQuery = q
        val list = enabledShops.filter { settings.filter.accepts(it) }.map { ShopResult(it) }
        results.clear(); results.addAll(list)
        list.map { r ->
            scope.async {
                try {
                    r.hits = withContext(ioDispatcher) { monitor.scraper.search(r.shop, q, 6) }
                    if (r.hits.isEmpty()) r.error = NO_HITS
                } catch (e: Exception) {
                    r.error = e.message ?: e.toString(); r.blocked = (e as? ScrapeException)?.blocked == true
                }
                r.loading = false
            }
        }.awaitAll()
    }

    private fun retryShop(r: ShopResult) = scope.launch {
        r.loading = true; r.error = null; r.blocked = false
        try {
            r.hits = withContext(ioDispatcher) { monitor.scraper.search(r.shop, lastQuery, 6) }
            if (r.hits.isEmpty()) r.error = NO_HITS
        } catch (e: Exception) {
            r.error = e.message ?: e.toString(); r.blocked = (e as? ScrapeException)?.blocked == true
        }
        r.loading = false
    }

    fun addHit(h: SearchHit) = runAdd { monitor.addFromHit(h) }

    fun addUrl() {
        val t = urlText.trim()
        if (t.isNotEmpty()) runAdd { addFromUrlOrNewShop(t) }
    }

    /** Link eines unbekannten Shops: Shop als eigenen Shop übernehmen und Artikel trotzdem hinzufügen. */
    private suspend fun addFromUrlOrNewShop(t: String): Long = try {
        monitor.addFromUrl(t)
    } catch (e: app.pocketactions.data.UnknownShopException) {
        val c = Shops.customFromUrl(e.url) ?: throw e
        addCustomShop(c)
        say("Neuer Shop \"${c.name}\" hinzugefügt")
        monitor.addFromUrl(t)
    }

    private fun runAdd(add: suspend () -> Long) = scope.launch {
        if (addStatus != null) return@launch
        addStatus = "Artikel wird gelesen …"
        try {
            val id = add()
            addStatus = "Suche denselben Artikel in weiteren Shops …"
            store.product(id)?.let { monitor.discoverOffers(it, settings.enabledShops) }
            addStatus = null
            screen = Screen.MAIN
            tab = Tab.BASKET
            reload()
            say("Zum Warenkorb hinzugefügt")
        } catch (e: Exception) {
            addStatus = null
            say(e.message ?: e.toString())
        }
    }

    /** Geteilter Link aus einer Shop-App / dem Browser. */
    fun handleShared(text: String) {
        screen = Screen.MAIN
        tab = Tab.BASKET
        say("Artikel wird hinzugefügt …")
        launchSafe {
            val id = addFromUrlOrNewShop(text)
            reload()
            say("Hinzugefügt – suche in anderen Shops …")
            store.product(id)?.let { monitor.discoverOffers(it, settings.enabledShops) }
            reload()
            say("Zum Warenkorb hinzugefügt")
        }
    }

    // --- Aktionen ---------------------------------------------------------------
    fun loadDeals() {
        loadBasketDeals()
        if (dealShop != Watch.ALL_SHOPS && dealShop !in settings.enabledShops) dealShop = null
        dealHits.remove(Watch.ALL_SHOPS); dealErrors.remove(Watch.ALL_SHOPS)
        if (enabledShops.isNotEmpty()) selectDealShop(dealShop ?: Watch.ALL_SHOPS)
    }

    fun loadBasketDeals() = launchSafe {
        val since = nowMillis() - 30 * DAY
        val deals = ArrayList<BasketDeal>()
        for (p in store.products()) {
            val hist = store.history(p.id, since)
            for (o in store.offers(p.id).filter { it.price != null && it.available }) {
                if (o.isOnSale) {
                    deals += BasketDeal(p, o, "Aktion statt ${Fmt.chf(o.regularPrice!!)}", o.discountPercent)
                    continue
                }
                val sh = hist.filter { it.shopId == o.shopId }.map { it.price }
                if (sh.size < 2) continue
                val drop = (1 - o.price!! / sh.average()) * 100
                if (drop >= 5) deals += BasketDeal(p, o, "${Fmt.percent(drop, 0)}% unter 30-Tage-Schnitt", drop)
            }
        }
        basketDeals = deals.sortedByDescending { it.percent ?: 0.0 }
    }

    fun selectDealShop(id: String, force: Boolean = false) = launchSafe {
        if (dealShop != id) { facetBrand = null; facetCategory = null }
        dealShop = id
        if (force) { dealHits.remove(id); dealErrors.remove(id) }
        if (dealHits.containsKey(id) || (dealErrors.containsKey(id) && !force)) return@launchSafe
        dealsLoading = true
        try {
            val hits = if (id == Watch.ALL_SHOPS) {
                // alle aktivierten Shops parallel; gesperrte Shops fallen einfach weg
                enabledShops.map { sh -> scope.async(ioDispatcher) { runCatching { monitor.scraper.deals(sh) }.getOrDefault(emptyList()).also { dealHits[sh.id] = it } } }
                    .awaitAll().flatten()
            } else withContext(ioDispatcher) { monitor.scraper.deals(Shops.byId(id)!!) }
            dealHits[id] = hits
            if (hits.isEmpty()) dealErrors[id] = "Keine Aktionen erkannt."
        } catch (e: Exception) {
            dealErrors[id] = e.message ?: e.toString()
        } finally {
            if (dealShop == id) dealsLoading = false
        }
    }

    fun addDeal(h: SearchHit) = launchSafe {
        adding[h.url] = true
        try {
            val id = monitor.addFromHit(h)
            store.product(id)?.let { monitor.discoverOffers(it, settings.enabledShops) }
            say("Zum Warenkorb hinzugefügt")
            reload()
        } finally {
            adding.remove(h.url)
        }
    }

    // --- Beobachtete Kategorien -------------------------------------------------
    /** Neue beobachtete Kategorie/Suche; lädt sofort die Treffer. */
    fun addWatch(w: Watch) = launchSafe {
        val id = store.insertWatch(w.copy(createdAt = nowMillis()))
        say("\"${w.title}\" wird beobachtet")
        screen = Screen.MAIN; tab = Tab.BASKET
        reload()
        store.watch(id)?.let { monitor.refreshWatch(it, settings) }
        reload()
    }

    /** Aktuelle Aktionsliste (Shop + Marke/Kategorie) als Kategorie beobachten. */
    fun watchCurrentDeals() {
        val shop = dealShop ?: return
        val title = listOfNotNull(facetBrand, facetCategory).joinToString(" · ").ifEmpty { "Aktionen" } +
            " – " + (if (shop == Watch.ALL_SHOPS) "alle Shops" else Shops.name(shop))
        addWatch(Watch(0, title, shopId = shop, brand = facetBrand, category = facetCategory, onlyReduced = true))
    }

    fun openWatch(id: Long) = launchSafe {
        val w = store.watch(id) ?: return@launchSafe
        facetBrand = null; facetCategory = null
        watch = w; screen = Screen.WATCH
        if (w.newCount > 0) store.updateWatch(w.copy(newCount = 0))
        if (w.lastChecked == null || nowMillis() - w.lastChecked > 3_600_000L) refreshWatch()
    }

    fun refreshWatch() = launchSafe {
        val w = watch ?: return@launchSafe
        watchLoading = true
        try {
            val (nw, _) = monitor.refreshWatch(w, settings)
            store.updateWatch(nw.copy(newCount = 0))
            watch = nw.copy(newCount = 0)
        } finally { watchLoading = false }
    }

    fun setWatchReduced(on: Boolean) = launchSafe {
        val w = watch ?: return@launchSafe
        watch = w.copy(onlyReduced = on).also { store.updateWatch(it) }
        refreshWatch()
    }

    fun deleteWatch() = launchSafe {
        val w = watch ?: return@launchSafe
        store.deleteWatch(w.id)
        back()
    }

    // --- Eigene Shops -----------------------------------------------------------
    fun addCustomShop(c: CustomShop) {
        val list = settings.customShops.filter { it.id != c.id } + c
        updateSettings(settings.copy(customShops = list, enabledShops = settings.enabledShops + c.id))
    }

    /** Aus dem Formular in den Einstellungen; liefert eine Fehlermeldung oder null. */
    fun addCustomShop(site: String, name: String, searchLink: String, stores: Boolean): String? {
        val url = Fmt.extractUrl(site) ?: Fmt.extractUrl("https://" + site.trim().removePrefix("https://").removePrefix("http://"))
            ?: return "Bitte einen Link der Website eingeben, z. B. https://www.shop.ch"
        if (Shops.builtin.any { it.matches(url) }) return "${Shops.forUrl(url)!!.name} ist schon dabei."
        val tpl = searchLink.trim().ifEmpty { null }?.let { Shops.searchTemplate(it) ?: return "Im Such-Link fehlt das Wort \"pocket\"." }
        val c = Shops.customFromUrl(url, name, null, stores)?.copy(searchUrl = tpl) ?: return "Ungültiger Link"
        addCustomShop(c)
        say("\"${c.name}\" hinzugefügt")
        return null
    }

    fun removeCustomShop(id: String) {
        updateSettings(settings.copy(customShops = settings.customShops.filter { it.id != id }, enabledShops = settings.enabledShops - id))
    }

    // --- Einstellungen ----------------------------------------------------------
    /** Filter „im Laden abholbar / nur online“; eine laufende Suche wird mit dem neuen Filter wiederholt. */
    fun setFilter(f: ShopFilter) {
        if (f == settings.filter) return
        updateSettings(settings.copy(filter = f))
        reload()
        if (lastQuery.isNotEmpty() && query.trim() == lastQuery) search()
    }

    fun updateSettings(s: Settings) {
        val shopsChanged = s.enabledShops != settings.enabledShops
        settings = s
        store.saveSettings(s)
        onSettingsChanged(s)
        if (shopsChanged) loadDeals()
    }

    /** Datensicherung als Text (für Datei speichern / teilen). */
    suspend fun exportData(): String = store.exportJson()

    fun importData(text: String) = launchSafe {
        store.importJson(text)
        settings = store.loadSettings()
        onSettingsChanged(settings)
        reload(); loadBasketDeals()
        say("Daten wiederhergestellt: ${items.size.coerceAtLeast(store.products().size)} Artikel")
    }

    fun loadDemo(done: () -> Unit) = launchSafe {
        try { loadDemoData(store, nowMillis()); say("Demo-Daten geladen") } finally { reload(); loadBasketDeals(); done() }
    }

    fun clearAll(done: () -> Unit) = launchSafe {
        try { store.clearAll(); say("Alle Daten gelöscht") } finally { reload(); loadBasketDeals(); done() }
    }

    companion object {
        const val DAY = 86_400_000L
        const val NO_HITS = "Keine Treffer"
    }
}
