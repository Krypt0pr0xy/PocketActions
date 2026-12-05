package app.pocketactions.ui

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.outlined.ShoppingBasket
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pocketactions.AppState
import app.pocketactions.BasketItem
import app.pocketactions.Fmt
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.filled.Search

val Green = Color(0xFF2E9D57)
val Red = Color(0xFFE5484D)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BasketScreen(a: AppState, bottomBar: @Composable () -> Unit) {
    Scaffold(
        snackbarHost = { androidx.compose.material3.SnackbarHost(app.pocketactions.LocalSnackbar.current) },
        topBar = {
            TopAppBar(
                colors = appBarColors(),
                title = { Text("Mein Warenkorb", maxLines = 1, softWrap = false) },
                actions = {
                    if (a.refreshing) Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = androidx.compose.material3.LocalContentColor.current)
                    } else IconButton(onClick = { a.refreshAll() }, enabled = a.items.isNotEmpty() || a.watches.isNotEmpty()) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Alle Preise jetzt prüfen")
                    }
                },
            )
        },
        bottomBar = bottomBar,
        floatingActionButton = {
            if (a.items.isNotEmpty() || a.watches.isNotEmpty()) ExtendedFloatingActionButton(
                onClick = { a.openAdd() },
                icon = { Icon(Icons.Filled.Add, null) },
                text = { Text("Artikel") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = MaterialTheme.shapes.large,
            )
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            when {
                !a.loaded -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                a.items.isEmpty() && a.watches.isEmpty() -> Empty(a)
                else -> {
                    val list = LocalSpec.current.layout == ListLayout.LIST
                    LazyColumn(
                        Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(if (list) 0.dp else 8.dp),
                    ) {
                        if (a.items.isNotEmpty()) item { Summary(a.items) }
                        if (a.watches.isNotEmpty()) {
                            item { Header("Kategorien & Suchen", Modifier.padding(start = 4.dp, top = 8.dp, bottom = 4.dp)) }
                            items(a.watches, key = { "w" + it.id }) { WatchRow(it) { a.openWatch(it.id) } }
                            if (a.items.isNotEmpty()) item { Header("Artikel", Modifier.padding(start = 4.dp, top = 8.dp, bottom = 4.dp)) }
                        }
                        items(a.items, key = { it.product.id }) { ItemRow(it) { a.openProduct(it.product.id) } }
                    }
                }
            }
        }
    }
}

@Composable
private fun Empty(a: AppState) {
    Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Outlined.ShoppingBasket, null, Modifier.size(72.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(16.dp))
        Text("Dein Warenkorb ist leer", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(
            "Füge Artikel per Suche oder Link hinzu – oder teile einen Produkt-Link direkt aus der Shop-App mit PocketActions. " +
                "Die Preise werden danach automatisch überwacht.",
            textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        Button(onClick = { a.openAdd() }, shape = MaterialTheme.shapes.large) {
            Icon(Icons.Filled.Add, null, Modifier.size(18.dp)); Spacer(Modifier.size(8.dp)); Text("Ersten Artikel hinzufügen")
        }
        Spacer(Modifier.height(8.dp))
        androidx.compose.material3.OutlinedButton(onClick = { a.openAdd(2) }, shape = MaterialTheme.shapes.large) {
            Icon(Icons.Outlined.Category, null, Modifier.size(18.dp)); Spacer(Modifier.size(8.dp)); Text("Kategorie beobachten")
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Summary(items: List<BasketItem>) {
    var mix = 0.0
    var complete = 0
    val perShop = HashMap<String, Double>()
    val perShopCount = HashMap<String, Int>()
    for (it in items) {
        it.best?.let { b -> mix += b.price!! * it.product.quantity; complete++ }
        for (o in it.offers.filter { o -> o.price != null && o.available }) {
            perShop[o.shopId] = (perShop[o.shopId] ?: 0.0) + o.price!! * it.product.quantity
            perShopCount[o.shopId] = (perShopCount[o.shopId] ?: 0) + 1
        }
    }
    val full = perShop.keys.filter { perShopCount[it] == items.size }.sortedBy { perShop[it] }
    val onSale = items.count { i -> i.offers.any { it.isOnSale } }
    val cs = MaterialTheme.colorScheme
    ItemSurface(stripe = cs.primary, modifier = Modifier.padding(bottom = if (LocalSpec.current.layout == ListLayout.LIST) 8.dp else 0.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Günstigste Kombination", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
            Text(Fmt.chf(mix), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("$complete von ${items.size} Artikeln mit Preis", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            if (full.isNotEmpty()) {
                HorizontalDivider(Modifier.padding(vertical = 10.dp), color = cs.outlineVariant)
                Text("Alles bei einem Shop:", style = MaterialTheme.typography.bodyMedium)
                for (s in full.take(3)) Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    ShopTag(s)
                    Spacer(Modifier.weight(1f))
                    Text(Fmt.chf(perShop[s]!!), fontWeight = FontWeight.SemiBold)
                }
            }
            if (onSale > 0) Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.LocalOffer, null, Modifier.size(16.dp), tint = Red)
                Spacer(Modifier.size(6.dp))
                Text("$onSale Artikel gerade in Aktion", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** Beobachtete Kategorie/Suche: Anzahl, günstigster Treffer, Rabatte, neue Treffer. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WatchRow(w: app.pocketactions.data.Watch, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val sp = LocalSpec.current
    val cheapest = w.hits.mapNotNull { it.price }.minOrNull()
    val reduced = w.hits.count { it.isOnSale }
    val maxDiscount = w.hits.mapNotNull { it.discountPercent }.maxOrNull()
    ItemSurface(stripe = cs.tertiary, onClick = onClick) {
        Row(Modifier.padding(if (sp.layout == ListLayout.LIST) PaddingValues(vertical = 12.dp, horizontal = 4.dp) else PaddingValues(12.dp)), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
                Icon(if (w.query != null) Icons.Filled.Search else Icons.Outlined.Category, null, Modifier.size(32.dp), tint = cs.primary)
            }
            Spacer(Modifier.size(12.dp))
            Column(Modifier.weight(1f)) {
                Text(w.title, style = MaterialTheme.typography.titleSmall, fontWeight = sp.titleWeight, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.size(4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (w.newCount > 0) Tag("${w.newCount} neu", cs.primary)
                    if (reduced > 0) Tag("$reduced reduziert", Red)
                    Text(
                        if (w.hits.isEmpty()) (w.error ?: "noch nicht geladen") else "${w.hits.size} Artikel",
                        style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, modifier = Modifier.align(Alignment.CenterVertically),
                    )
                }
            }
            Spacer(Modifier.size(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                cheapest?.let {
                    Text("ab", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                    Text(Fmt.chf(it), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
                maxDiscount?.let { Text("bis -${Fmt.percent(it, 0)}%", style = MaterialTheme.typography.labelSmall, color = Red, maxLines = 1, softWrap = false) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ItemRow(it: BasketItem, onClick: () -> Unit) {
    val best = it.best
    val cs = MaterialTheme.colorScheme
    val sp = LocalSpec.current
    ItemSurface(stripe = best?.let { b -> shopColor(b.shopId) }, onClick = onClick) {
        Row(Modifier.padding(if (sp.layout == ListLayout.LIST) PaddingValues(vertical = 12.dp, horizontal = 4.dp) else PaddingValues(12.dp)), verticalAlignment = Alignment.CenterVertically) {
            ProductImage(it.product.imageUrl, 56.dp)
            Spacer(Modifier.size(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    (if (it.product.quantity > 1) "${it.product.quantity}× " else "") + it.product.name,
                    style = MaterialTheme.typography.titleSmall, fontWeight = sp.titleWeight, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.size(4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    best?.let { b -> ShopTag(b.shopId) }
                    if (best?.isOnSale == true) Tag("-${Fmt.percent(best.discountPercent!!, 0)}%", Red)
                    Text(
                        "${it.offers.size} Shop" + if (it.offers.size == 1) "" else "s",
                        style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, modifier = Modifier.align(Alignment.CenterVertically),
                    )
                }
            }
            Spacer(Modifier.size(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(best?.price?.let { p -> Fmt.chf(p) } ?: "–", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                it.weekChange?.takeIf { c -> kotlin.math.abs(c) >= 0.05 }?.let { c ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (c < 0) Icons.Filled.TrendingDown else Icons.Filled.TrendingUp, null, Modifier.size(14.dp), tint = if (c < 0) Green else Red)
                        Text(" ${Fmt.percent(kotlin.math.abs(c))}% / 7T", style = MaterialTheme.typography.labelSmall, color = if (c < 0) Green else Red, maxLines = 1, softWrap = false)
                    }
                }
                it.product.targetPrice?.let { t ->
                    Text("Ziel ${Fmt.chf(t)}", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}
