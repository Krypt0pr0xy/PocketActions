package app.pocketactions.ui

import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.material.icons.outlined.NotificationAdd
import androidx.compose.material.icons.outlined.Category
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pocketactions.AppState
import app.pocketactions.Fmt
import app.pocketactions.data.SearchHit
import app.pocketactions.data.Shops

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddScreen(a: AppState, bottomBar: @Composable () -> Unit) {
    Scaffold(
        bottomBar = {
            if (a.selected.isEmpty()) bottomBar() else androidx.compose.material3.Surface(tonalElevation = 3.dp) {
                Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.TextButton(onClick = { a.selected.clear() }) { Text("Abbrechen") }
                    Spacer(Modifier.weight(1f))
                    val shops = a.selected.map { it.shopId }.distinct().size
                    Button(onClick = { a.addMerged() }, shape = MaterialTheme.shapes.large) {
                        Icon(Icons.Filled.AddShoppingCart, null, Modifier.size(18.dp)); Spacer(Modifier.size(8.dp))
                        Text(if (shops <= 1) "Hinzufügen" else "Als 1 Artikel ($shops Shops)", maxLines = 1)
                    }
                }
            }
        },
        snackbarHost = { androidx.compose.material3.SnackbarHost(app.pocketactions.LocalSnackbar.current) },
        topBar = {
            Column {
                TopAppBar(
                    colors = appBarColors(),
                    title = { Text("Suche", maxLines = 1, softWrap = false) },
                )
                PrimaryTabRow(selectedTabIndex = a.addTab, containerColor = MaterialTheme.colorScheme.background) {
                    Tab(a.addTab == 0, { a.addTab = 0 }, text = { Text("Suchen") }, icon = { Icon(Icons.Filled.Search, null) })
                    Tab(a.addTab == 1, { a.addTab = 1 }, text = { Text("Link") }, icon = { Icon(Icons.Filled.Link, null) })
                    Tab(a.addTab == 2, { a.addTab = 2 }, text = { Text("Kategorie") }, icon = { Icon(Icons.Outlined.Category, null) })
                }
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Box(Modifier.widthIn(max = 720.dp).fillMaxSize()) {
                when (a.addTab) { 0 -> SearchTab(a); 1 -> LinkTab(a); else -> CategoryTab(a) }
            }
            a.addStatus?.let { s ->
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)).clickable(enabled = true) {}, contentAlignment = Alignment.Center) {
                    Card(shape = MaterialTheme.shapes.large) {
                        Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator()
                            Spacer(Modifier.size(16.dp))
                            Text(s, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchTab(a: AppState) {
    val focus = LocalFocusManager.current
    val scan = rememberScanner { a.handleScan(it) }
    val open = rememberOpenUrl()
    val cs = MaterialTheme.colorScheme
    LazyColumn(Modifier.testTag("searchList"), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            OutlinedTextField(
                a.query, { a.query = it }, Modifier.fillMaxWidth().padding(16.dp), singleLine = true,
                placeholder = { Text("Produktname, EAN oder scannen", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                trailingIcon = {
                    Row {
                        scan?.let { IconButton(onClick = { focus.clearFocus(); it() }) { Icon(Icons.Filled.QrCodeScanner, "Barcode / QR-Code scannen") } }
                        IconButton(onClick = { focus.clearFocus(); a.search() }) { Icon(Icons.AutoMirrored.Filled.ArrowForward, "Suchen") }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus(); a.search() }),
            )
        }
        item { ShopFilterChips(a, Modifier.padding(horizontal = 16.dp)) }
        if (a.query.isNotBlank()) item {
            TextButton(
                onClick = { a.openBrowser(app.pocketactions.net.Toppreise.shop, app.pocketactions.net.Toppreise.shop.searchUrl(a.query.trim())) },
                modifier = Modifier.padding(horizontal = 8.dp),
            ) {
                Icon(Icons.Filled.Search, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp))
                Text("Auf Toppreise vergleichen (alle Shops, auch Interdiscount/Microspot)", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (a.results.isEmpty()) item {
            Text(
                "Es wird in allen aktivierten Shops gleichzeitig gesucht (\"Im Laden abholbar\": nur Shops mit Filialen, zum Kaufen vor Ort " +
                    "oder Abholen). Tippe auf einen Treffer, um ihn in den Warenkorb zu legen – " +
                    "PocketActions sucht danach automatisch die Preise in den anderen Shops. " +
                    "Lange drücken: gleiche Artikel aus mehreren Shops auswählen und als einen Artikel zusammenführen.",
                textAlign = TextAlign.Center, color = cs.onSurfaceVariant, modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
            )
        }
        if (a.results.isNotEmpty()) {
            item { SortChips(a, Modifier.padding(top = 4.dp)) }
            item {
                TextButton(
                    onClick = { a.addWatch(app.pocketactions.data.Watch(0, a.lastQuery, query = a.lastQuery)) },
                    modifier = Modifier.padding(horizontal = 8.dp), enabled = a.results.none { it.loading },
                ) {
                    Icon(Icons.Outlined.NotificationAdd, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp))
                    Text("Suche \"${a.lastQuery}\" im Warenkorb beobachten", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (a.sort != app.pocketactions.data.SortMode.RECOMMENDED && a.results.isNotEmpty()) {
            // sortiert: alle Treffer in einer Liste, Shops ohne Treffer darunter
            val all = visibleHits(a, a.results.flatMap { it.hits })
            items(all, key = { "s-" + it.shopId + it.url }) { h -> HitRow(h, adding = false, showShop = true, selected = if (a.selected.isEmpty()) null else a.isSelected(h), onLongPress = { a.startMerge(h) }) { if (a.selected.isEmpty()) a.addHit(h) else a.toggleSelected(h) } }
            for (r in a.results.filter { it.hits.isEmpty() }) item(key = "e-" + r.shop.id) { ShopResultHeader(a, r) }
        } else for (r in a.results) {
            item(key = "h-" + r.shop.id) { ShopResultHeader(a, r) }
            items(r.hits, key = { "r-" + r.shop.id + it.url }) { h -> HitRow(h, adding = false, selected = if (a.selected.isEmpty()) null else a.isSelected(h), onLongPress = { a.startMerge(h) }) { if (a.selected.isEmpty()) a.addHit(h) else a.toggleSelected(h) } }
        }
    }
}

@Composable
private fun ShopResultHeader(a: AppState, r: app.pocketactions.ShopResult) {
    val open = rememberOpenUrl()
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        ShopTagWithStore(r.shop.id)
        Spacer(Modifier.size(8.dp))
        if (r.loading) CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
        r.error?.let { e ->
            Text(e, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            TextButton(onClick = { a.openBrowser(r.shop, r.shop.searchUrl(a.lastQuery)) }) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(16.dp)); Spacer(Modifier.size(4.dp)); Text(if (r.blocked) "Captcha lösen" else "Im Browser", maxLines = 1, softWrap = false)
            }
        }
    }
}

/** Ganze Kategorie / Marke / Aktionsseite eines Shops beobachten (statt eines einzelnen Artikels). */
@Composable
private fun CategoryTab(a: AppState) {
    var link by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var reduced by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val paste = rememberClipboard()
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            "Kein bestimmter Artikel? Beobachte eine ganze Kategorie-, Marken- oder Aktionsseite eines Shops, z. B. alle Einhell-Werkzeuge. " +
                "Die App lädt die Liste regelmässig und meldet neue Treffer.",
        )
        OutlinedTextField(
            link, { link = it; error = null }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text("Link zur Kategorie- oder Markenseite") }, placeholder = { Text("https://www.obi.ch/akkuschrauber/…") },
            trailingIcon = { IconButton(onClick = { paste()?.let { t -> Fmt.extractUrl(t)?.let { link = it } } }) { Icon(Icons.Filled.ContentPaste, "Aus Zwischenablage einfügen") } },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
        )
        OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Name (optional)") }, placeholder = { Text("z. B. Akkuschrauber OBI") })
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Nur reduzierte Artikel", Modifier.weight(1f))
            androidx.compose.material3.Switch(checked = reduced, onCheckedChange = { reduced = it })
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        Button(onClick = {
            val url = Fmt.extractUrl(link)
            val shop = url?.let { app.pocketactions.data.Shops.forUrl(it) }
            error = when {
                url == null -> "Bitte einen gültigen Link einfügen."
                shop == null -> "Diesen Shop kennt die App noch nicht. Füge ihn zuerst in den Einstellungen hinzu."
                else -> null
            }
            if (error == null) {
                val title = name.trim().ifEmpty { app.pocketactions.data.Facets.category(url!! + "/x")?.let { "$it – ${shop!!.name}" } ?: shop!!.name }
                a.addWatch(app.pocketactions.data.Watch(0, title, shopId = shop!!.id, url = url, onlyReduced = reduced))
            }
        }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Outlined.NotificationAdd, null, Modifier.size(18.dp)); Spacer(Modifier.size(8.dp)); Text("Kategorie beobachten")
        }
        Text(
            "Oder: Suche im Tab \"Suchen\" und tippe \"Suche beobachten\", oder filtere im Tab Aktionen nach Marke/Kategorie und tippe \"Beobachten\".",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LinkTab(a: AppState) {
    val paste = rememberClipboard()
    val scan = rememberScanner { a.handleScan(it) }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Füge den Link einer Produktseite ein. Tipp: In der Shop-App oder im Browser auf \"Teilen\" tippen und PocketActions wählen – dann geht es automatisch.")
        OutlinedTextField(
            a.urlText, { a.urlText = it }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text("Produkt-Link") }, placeholder = { Text("https://www.brack.ch/…") },
            trailingIcon = {
                Row {
                    scan?.let { IconButton(onClick = it) { Icon(Icons.Filled.QrCodeScanner, "QR-Code scannen") } }
                    IconButton(onClick = { paste()?.let { t -> Fmt.extractUrl(t)?.let { a.urlText = it } } }) { Icon(Icons.Filled.ContentPaste, "Aus Zwischenablage einfügen") }
                }
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { a.addUrl() }),
        )
        Button(onClick = { a.addUrl() }, enabled = a.urlText.isNotBlank(), shape = MaterialTheme.shapes.large) {
            Icon(Icons.Filled.AddShoppingCart, null, Modifier.size(18.dp)); Spacer(Modifier.size(8.dp)); Text("Hinzufügen & überwachen")
        }
        Header("Unterstützte Shops")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (s in Shops.all) ShopTag(s.id)
        }
    }
}
