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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pocketactions.AppState
import app.pocketactions.Fmt
import app.pocketactions.data.Shops

/** Aktionen: (1) reduzierte Artikel im Warenkorb, (2) Aktions-/Tagesangebote der Shops. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DealsScreen(a: AppState, bottomBar: @Composable () -> Unit) {
    val open = rememberOpenUrl()
    val cs = MaterialTheme.colorScheme
    Scaffold(
        snackbarHost = { androidx.compose.material3.SnackbarHost(app.pocketactions.LocalSnackbar.current) },
        topBar = {
            TopAppBar(
                colors = appBarColors(),
                title = { Text("Aktionen", maxLines = 1, softWrap = false) },
                actions = { IconButton(onClick = { a.loadBasketDeals(); a.dealShop?.let { a.selectDealShop(it, force = true) } }) { Icon(Icons.Filled.Refresh, "Neu laden") } },
            )
        },
        bottomBar = bottomBar,
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(Modifier.widthIn(max = 720.dp).fillMaxWidth(), contentPadding = PaddingValues(bottom = 24.dp)) {
                item { Header("In deinem Warenkorb", Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)) }
                if (a.basketDeals.isEmpty()) item {
                    Text(
                        "Aktuell ist kein Artikel aus deinem Warenkorb reduziert.", style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
                items(a.basketDeals, key = { "b-${it.product.id}-${it.offer.shopId}" }) { d ->
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).let { m -> m },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ProductImage(d.product.imageUrl, 48.dp)
                        Spacer(Modifier.size(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(d.product.name, maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ShopTag(d.offer.shopId); Spacer(Modifier.size(6.dp))
                                Text(d.reason, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(Fmt.chf(d.offer.price!!), fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                            d.percent?.let { Tag("-${Fmt.percent(it, 0)}%", Red) }
                        }
                    }
                }
                item { HorizontalDivider(Modifier.padding(vertical = 12.dp), color = cs.outlineVariant) }
                item { Header("Aktionen der Shops", Modifier.padding(horizontal = 16.dp)) }
                item {
                    FlowRow(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (s in a.enabledShops) FilterChip(
                            selected = a.dealShop == s.id, onClick = { a.selectDealShop(s.id) },
                            label = { Text(s.name, maxLines = 1, softWrap = false) },
                        )
                    }
                }
                val id = a.dealShop
                if (id != null) {
                    item {
                        TextButton(onClick = { open(Shops.byId(id)!!.dealsUrl) }, modifier = Modifier.padding(horizontal = 8.dp)) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp))
                            Text("Aktionsseite von ${Shops.name(id)} öffnen")
                        }
                    }
                    val err = a.dealErrors[id]
                    val hits = a.dealHits[id]
                    when {
                        a.dealsLoading && hits == null && err == null -> item { Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
                        err != null && hits.isNullOrEmpty() -> item {
                            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(err, style = MaterialTheme.typography.bodyMedium, color = cs.error)
                                Text(
                                    "Manche Shops schützen ihre Seiten vor automatischen Abfragen. Über den Button oben kannst du die Aktionen direkt im Browser ansehen.",
                                    style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                                )
                            }
                        }
                        hits != null -> items(hits, key = { "d-" + it.url }) { h -> HitRow(h, adding = a.adding[h.url] == true) { a.addDeal(h) } }
                    }
                }
            }
        }
    }
}
