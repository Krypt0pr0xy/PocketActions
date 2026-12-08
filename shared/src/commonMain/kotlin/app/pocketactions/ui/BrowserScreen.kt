package app.pocketactions.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.Done
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pocketactions.AppState
import app.pocketactions.Fmt
import app.pocketactions.data.ScrapedProduct
import app.pocketactions.data.SearchHit
import app.pocketactions.ioDispatcher
import app.pocketactions.net.Scraper
import app.pocketactions.net.Toppreise
import kotlinx.coroutines.withContext

/**
 * In-App-Browser für Shops, deren Suche die App nicht direkt abrufen kann (Treffer per Script,
 * Bot-Schutz). Der Benutzer sieht und bedient die Seite selbst; die App liest nur, was angezeigt
 * wird: Treffer einer Liste übernehmen oder die geöffnete Produktseite hinzufügen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserScreen(a: AppState) {
    val shop = a.browserShop ?: return
    val open = rememberOpenUrl()
    var pageUrl by remember(a.browserUrl) { mutableStateOf(a.browserUrl) }
    var html by remember(a.browserUrl) { mutableStateOf<String?>(null) }
    var hits by remember(a.browserUrl) { mutableStateOf<List<SearchHit>>(emptyList()) }
    var product by remember(a.browserUrl) { mutableStateOf<ScrapedProduct?>(null) }
    var tpPage by remember(a.browserUrl) { mutableStateOf<Toppreise.Page?>(null) }
    val isToppreise = shop.id == Toppreise.shop.id

    LaunchedEffect(html, pageUrl) {
        val h = html ?: return@LaunchedEffect
        val u = pageUrl
        val isProduct = shop.matches(u) && shop.productLink.matches(Fmt.path(u))
        withContext(ioDispatcher) {
            if (isToppreise) {
                tpPage = if (Toppreise.isProductUrl(u)) runCatching { Toppreise.parse(h, u) }.getOrNull()?.takeIf { it.known.isNotEmpty() } else null
                return@withContext
            }
            // Produktseite: Link-Muster des Shops oder schema.org-Produkt mit Preis (auch bei unbekanntem Muster)
            val pp = runCatching { Scraper.parseProductPage(h, u) }.getOrNull()?.takeIf { it.name != null && it.price != null }
            val strict = if (isProduct) emptyList() else runCatching { Scraper.parseListingPage(h, shop, 60) }.getOrDefault(emptyList())
            val hasProductLd = h.contains("\"Product\"") || h.contains("\"ProductGroup\"")
            product = if (isProduct || (hasProductLd && strict.size < 3)) pp else null
            hits = if (product != null) emptyList()
                else if (strict.size >= 3) strict
                else runCatching { Scraper.parseListingGeneric(h, shop, 60) }.getOrDefault(emptyList()).ifEmpty { strict }
        }
    }

    Scaffold(
        snackbarHost = { androidx.compose.material3.SnackbarHost(app.pocketactions.LocalSnackbar.current) },
        topBar = {
            TopAppBar(
                colors = appBarColors(),
                title = { Text(shop.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onClick = { a.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück") } },
                actions = { IconButton(onClick = { open(pageUrl) }) { Icon(Icons.AutoMirrored.Filled.OpenInNew, "Im externen Browser öffnen") } },
            )
        },
        bottomBar = {
            val p = product
            val tpp = tpPage
            Surface(tonalElevation = 3.dp) {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    when {
                        a.addStatus != null -> Text(a.addStatus!!)
                        tpp != null -> Button(onClick = { a.addFromToppreise(pageUrl, html!!) }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Filled.AddShoppingCart, null, Modifier.size(18.dp)); Spacer(Modifier.size(8.dp))
                            val k = tpp.known
                            Text("Preise von ${k.size} Shops übernehmen – ab ${Fmt.chf(k.values.minOf { it.price })}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        isToppreise -> Text(
                            "Produkt antippen – dann die Preise der Shops übernehmen.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        p != null -> Button(onClick = { a.addFromBrowserPage(shop, pageUrl, html!!) }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Filled.AddShoppingCart, null, Modifier.size(18.dp)); Spacer(Modifier.size(8.dp))
                            Text("Hinzufügen – ${Fmt.chf(p.price!!)}", maxLines = 1)
                        }
                        hits.isNotEmpty() -> Button(onClick = { a.takeBrowserHits(shop, hits) }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Filled.Done, null, Modifier.size(18.dp)); Spacer(Modifier.size(8.dp))
                            Text("${hits.size} Treffer übernehmen", maxLines = 1)
                        }
                        else -> Text(
                            if (html == null) "Seite lädt …" else "Noch keine Artikel erkannt – Seite fertig laden oder scrollen.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
    ) { pad ->
        ShopWebView(a.browserUrl, Modifier.fillMaxSize().padding(pad)) { u, h -> pageUrl = u; html = h }
    }
}

/**
 * Sichtbarer Web-Browser in der App. [onPage] erhält Adresse und aktuelles HTML der angezeigten
 * Seite, sobald sie geladen ist oder sich ändert (Script-Inhalte, Seitenwechsel).
 */
@Composable
expect fun ShopWebView(url: String, modifier: Modifier, onPage: (url: String, html: String) -> Unit)
