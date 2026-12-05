package app.pocketactions.ui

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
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
fun AddScreen(a: AppState) {
    Scaffold(
        snackbarHost = { androidx.compose.material3.SnackbarHost(app.pocketactions.LocalSnackbar.current) },
        topBar = {
            Column {
                TopAppBar(
                    colors = appBarColors(),
                    title = { Text("Artikel hinzufügen", maxLines = 1, softWrap = false) },
                    navigationIcon = { IconButton(onClick = { a.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück") } },
                )
                PrimaryTabRow(selectedTabIndex = a.addTab, containerColor = MaterialTheme.colorScheme.background) {
                    Tab(a.addTab == 0, { a.addTab = 0 }, text = { Text("Suchen") }, icon = { Icon(Icons.Filled.Search, null) })
                    Tab(a.addTab == 1, { a.addTab = 1 }, text = { Text("Link") }, icon = { Icon(Icons.Filled.Link, null) })
                }
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Box(Modifier.widthIn(max = 720.dp).fillMaxSize()) {
                if (a.addTab == 0) SearchTab(a) else LinkTab(a)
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
    val open = rememberOpenUrl()
    val cs = MaterialTheme.colorScheme
    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            OutlinedTextField(
                a.query, { a.query = it }, Modifier.fillMaxWidth().padding(16.dp), singleLine = true,
                placeholder = { Text("Produktname oder EAN, z. B. \"Sony WH-1000XM5\"", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                trailingIcon = { IconButton(onClick = { focus.clearFocus(); a.search() }) { Icon(Icons.AutoMirrored.Filled.ArrowForward, "Suchen") } },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus(); a.search() }),
            )
        }
        item { ShopFilterChips(a, Modifier.padding(horizontal = 16.dp)) }
        if (a.results.isEmpty()) item {
            Text(
                "Es wird in allen aktivierten Shops gleichzeitig gesucht (\"Im Laden abholbar\": nur Shops mit Filialen, zum Kaufen vor Ort " +
                    "oder Abholen). Tippe auf einen Treffer, um ihn in den Warenkorb zu legen – " +
                    "PocketActions sucht danach automatisch die Preise in den anderen Shops.",
                textAlign = TextAlign.Center, color = cs.onSurfaceVariant, modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
            )
        }
        for (r in a.results) {
            item(key = "h-" + r.shop.id) {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    ShopTagWithStore(r.shop.id)
                    Spacer(Modifier.size(8.dp))
                    if (r.loading) CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                    r.error?.let { e ->
                        Text(e, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        TextButton(onClick = { open(r.shop.searchUrl(a.lastQuery)) }) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(16.dp)); Spacer(Modifier.size(4.dp)); Text("Im Browser", maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
            items(r.hits, key = { "r-" + r.shop.id + it.url }) { h -> HitRow(h, adding = false) { a.addHit(h) } }
        }
    }
}

@Composable
fun HitRow(h: SearchHit, adding: Boolean, onAdd: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(enabled = !adding, onClick = onAdd).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        ProductImage(h.imageUrl, 48.dp)
        Spacer(Modifier.size(12.dp))
        Column(Modifier.weight(1f)) {
            Text(h.name ?: h.url, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
            Row(verticalAlignment = Alignment.CenterVertically) {
                h.price?.let { Text(Fmt.chf(it), style = MaterialTheme.typography.bodyMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold) }
                if (h.regularPrice != null && h.price != null && h.regularPrice > h.price) {
                    Spacer(Modifier.size(6.dp))
                    Text(
                        Fmt.chf(h.regularPrice), style = MaterialTheme.typography.bodySmall.copy(textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (adding) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        else Icon(Icons.Filled.AddShoppingCart, "Hinzufügen", tint = MaterialTheme.colorScheme.primary)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LinkTab(a: AppState) {
    val paste = rememberClipboard()
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Füge den Link einer Produktseite ein. Tipp: In der Shop-App oder im Browser auf \"Teilen\" tippen und PocketActions wählen – dann geht es automatisch.")
        OutlinedTextField(
            a.urlText, { a.urlText = it }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text("Produkt-Link") }, placeholder = { Text("https://www.brack.ch/…") },
            trailingIcon = { IconButton(onClick = { paste()?.let { t -> Fmt.extractUrl(t)?.let { a.urlText = it } } }) { Icon(Icons.Filled.ContentPaste, "Aus Zwischenablage einfügen") } },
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
