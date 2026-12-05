package app.pocketactions.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pocketactions.AppState
import app.pocketactions.data.Shops
import app.pocketactions.data.Watch

/** Beobachtete Kategorie / Suche: alle Treffer, sortier- und filterbar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WatchScreen(a: AppState) {
    val w = a.watch ?: return
    val open = rememberOpenUrl()
    val cs = MaterialTheme.colorScheme
    var confirmDelete by remember { mutableStateOf(false) }
    Scaffold(
        snackbarHost = { androidx.compose.material3.SnackbarHost(app.pocketactions.LocalSnackbar.current) },
        topBar = {
            TopAppBar(
                colors = appBarColors(),
                title = { Text(w.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onClick = { a.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück") } },
                actions = {
                    sourceUrl(w)?.let { u -> IconButton(onClick = { open(u) }) { Icon(Icons.AutoMirrored.Filled.OpenInNew, "Im Browser öffnen") } }
                    IconButton(onClick = { a.refreshWatch() }, enabled = !a.watchLoading) { Icon(Icons.Filled.Refresh, "Neu laden") }
                    IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Outlined.Delete, "Nicht mehr beobachten") }
                },
            )
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(Modifier.widthIn(max = 720.dp).fillMaxWidth(), contentPadding = PaddingValues(bottom = 24.dp)) {
                if (a.watchLoading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                item {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Text(describe(w), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("Nur reduzierte Artikel", Modifier.weight(1f))
                            Switch(checked = w.onlyReduced, onCheckedChange = { a.setWatchReduced(it) })
                        }
                    }
                }
                item { SortChips(a) }
                item { FacetChips(a, w.hits) }
                val shown = visibleHits(a, w.hits)
                item {
                    Text(
                        if (w.hits.isEmpty()) (w.error ?: if (a.watchLoading) "Wird geladen …" else "Keine Treffer")
                        else "${shown.size} Artikel" + (shown.count { it.isOnSale }.takeIf { it > 0 }?.let { " · $it mit Rabatt" } ?: ""),
                        style = MaterialTheme.typography.bodySmall, color = if (w.hits.isEmpty() && w.error != null) cs.error else cs.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
                val multiShop = w.hits.map { it.shopId }.distinct().size > 1
                items(shown, key = { "w-" + it.url }) { h -> HitRow(h, adding = a.adding[h.url] == true, showShop = multiShop) { a.addDeal(h) } }
            }
            if (a.watchLoading && w.hits.isEmpty()) CircularProgressIndicator(Modifier.align(Alignment.Center))
        }
    }
    if (confirmDelete) ConfirmDialog("Nicht mehr beobachten?", "\"${w.title}\" wird aus dem Warenkorb entfernt.", "Entfernen", { confirmDelete = false }) {
        confirmDelete = false; a.deleteWatch()
    }
}

private fun sourceUrl(w: Watch): String? = when {
    w.url != null -> w.url
    w.shopId != null && w.shopId != Watch.ALL_SHOPS -> Shops.byId(w.shopId)?.dealsUrl
    else -> null
}

fun describe(w: Watch): String = buildString {
    append(
        when {
            w.query != null -> "Suche \"${w.query}\" in allen Shops mit App-Suche"
            w.url != null -> "Seite bei ${Shops.forUrl(w.url)?.name ?: "Shop"}"
            w.shopId == Watch.ALL_SHOPS -> "Aktionen aller Shops"
            w.shopId != null -> "Aktionen von ${Shops.name(w.shopId)}"
            else -> ""
        },
    )
    w.brand?.let { append(" · Marke $it") }
    w.category?.let { append(" · Kategorie $it") }
    append(". Neue Treffer werden gemeldet.")
}
