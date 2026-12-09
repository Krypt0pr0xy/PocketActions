package app.pocketactions.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pocketactions.AppState
import app.pocketactions.data.accepts
import app.pocketactions.Fmt
import app.pocketactions.Range
import app.pocketactions.data.Offer
import app.pocketactions.data.PriceMonitor
import app.pocketactions.data.Shops
import app.pocketactions.nowMillis

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProductScreen(a: AppState) {
    val d = a.detail
    var editTarget by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var removeOffer by remember { mutableStateOf<Offer?>(null) }
    val open = rememberOpenUrl()

    Scaffold(
        snackbarHost = { androidx.compose.material3.SnackbarHost(app.pocketactions.LocalSnackbar.current) },
        topBar = {
            Column {
                TopAppBar(
                    colors = appBarColors(),
                    title = { Text("Artikel", maxLines = 1, softWrap = false) },
                    navigationIcon = { IconButton(onClick = { a.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück") } },
                    actions = {
                        IconButton(onClick = { editTarget = true }, enabled = d != null) { Icon(Icons.Outlined.Flag, "Wunschpreis") }
                        IconButton(onClick = { confirmDelete = true }, enabled = d != null) { Icon(Icons.Outlined.Delete, "Entfernen") }
                    },
                )
                if (a.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        },
    ) { pad ->
        if (d == null) {
            Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        val p = d.product
        val shown = d.offers.filter { o -> Shops.byId(o.shopId)?.let { a.settings.filter.accepts(it) } ?: true }
        val best = PriceMonitor.best(shown)
        val cs = MaterialTheme.colorScheme
        Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 720.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row {
                    ProductImage(p.imageUrl, 96.dp)
                    Spacer(Modifier.size(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.name, style = MaterialTheme.typography.titleMedium, fontWeight = LocalSpec.current.titleWeight)
                        p.gtin?.let { Text("EAN $it", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant) }
                        if (best != null) {
                            Spacer(Modifier.size(6.dp))
                            Text(Fmt.chf(best.price!!), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("bei ", style = MaterialTheme.typography.bodyMedium)
                                ShopTag(best.shopId)
                            }
                        }
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    d.lowest?.let { Stat("Tiefstpreis", Fmt.chf(it)) }
                    p.targetPrice?.let { Stat("Wunschpreis", Fmt.chf(it)) }
                    if (p.quantity > 1) Stat("Menge", "${p.quantity}×")
                    Stat("Messpunkte", "${d.history.size}")
                }

                Header("Preisverlauf", Modifier.padding(top = 12.dp))
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    Range.entries.forEachIndexed { i, r ->
                        SegmentedButton(
                            selected = a.range == r, onClick = { a.range = r },
                            shape = SegmentedButtonDefaults.itemShape(i, Range.entries.size, MaterialTheme.shapes.small),
                            icon = {}, label = { Text(r.label, maxLines = 1, softWrap = false) },
                        )
                    }
                }
                val visible = a.visibleHistory(d)
                if (visible.isEmpty()) {
                    Text(
                        "Noch keine Preisdaten – die Historie wächst mit jeder Prüfung.",
                        style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, modifier = Modifier.padding(vertical = 32.dp),
                    )
                } else {
                    PriceChart(visible, p.targetPrice, nowMillis(), Modifier.fillMaxWidth().height(240.dp))
                    ChartLegend(Shops.all.map { it.id }.filter { id -> visible.any { it.shopId == id } })
                }

                Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Header("Preisvergleich", Modifier.weight(1f))
                    TextButton(onClick = { a.discover() }, enabled = !a.busy) {
                        Icon(Icons.Filled.TravelExplore, null, Modifier.size(18.dp)); Spacer(Modifier.size(4.dp)); Text("Mehr Shops")
                    }
                    IconButton(onClick = { a.refreshProduct() }, enabled = !a.busy) { Icon(Icons.Filled.Refresh, "Jetzt prüfen") }
                }
                ShopFilterChips(a, Modifier.padding(bottom = 4.dp))
                if (shown.isEmpty()) Text(if (d.offers.isEmpty()) "Noch keine Angebote." else "Kein Angebot passt zum Filter.", color = cs.onSurfaceVariant)
                for (o in shown) OfferRow(o, best, onOpen = {
                    // Gesperrt: im Browser der App öffnen, dort Captcha lösen; danach wird neu geprüft
                    val sh = app.pocketactions.data.Shops.byId(o.shopId)
                    if (o.error == app.pocketactions.net.Scraper.BLOCKED && sh != null) a.openBrowser(sh, o.url) else open(o.url)
                }, onLongPress = { removeOffer = o })
                Text(
                    "Antippen öffnet den Shop, lange drücken entfernt ein falsch erkanntes Angebot.",
                    style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp, bottom = 24.dp),
                )
            }
        }
    }

    if (editTarget && d != null) TargetDialog(d.product.targetPrice, d.product.quantity, onDismiss = { editTarget = false }) { t, q ->
        editTarget = false
        a.setTarget(t, q)
    }
    if (confirmDelete) ConfirmDialog(
        "Artikel entfernen?", "Der Artikel und seine Preishistorie werden gelöscht.", "Entfernen",
        onDismiss = { confirmDelete = false },
    ) { confirmDelete = false; a.deleteProduct() }
    removeOffer?.let { o ->
        ConfirmDialog(
            "${Shops.name(o.shopId)} entfernen?", "Falscher Artikel gefunden? Das Angebot wird nicht mehr überwacht.", "Entfernen",
            onDismiss = { removeOffer = null },
        ) { removeOffer = null; a.deleteOffer(o) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun OfferRow(o: Offer, best: Offer?, onOpen: () -> Unit, onLongPress: () -> Unit) {
    val isBest = best != null && o.shopId == best.shopId
    val diff = if (best?.price != null && o.price != null) o.price - best.price else null
    val cs = MaterialTheme.colorScheme
    ItemSurface(stripe = shopColor(o.shopId), highlight = isBest, modifier = Modifier.combinedClickable(onClick = onOpen, onLongClick = onLongPress)) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                ShopTagWithStore(o.shopId)
                Spacer(Modifier.size(4.dp))
                Text(
                    (if (o.error == app.pocketactions.net.Scraper.BLOCKED) "Bot-Schutz – antippen, Captcha lösen" else o.error) ?: o.lastChecked?.let { "geprüft ${Fmt.dateTime(it)}" } ?: "nie geprüft",
                    style = MaterialTheme.typography.bodySmall, color = if (o.error != null) cs.error else cs.onSurfaceVariant,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                if (!o.available) Text("nicht lieferbar", style = MaterialTheme.typography.bodySmall, color = Red)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(o.price?.let { Fmt.chf(it) } ?: "–", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                if (o.isOnSale) Text(Fmt.chf(o.regularPrice!!), style = MaterialTheme.typography.bodySmall.copy(textDecoration = TextDecoration.LineThrough), color = cs.onSurfaceVariant)
                if (!isBest && diff != null && diff > 0.005) Text("+${Fmt.chf(diff)}", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun TargetDialog(target: Double?, qty: Int, onDismiss: () -> Unit, onSave: (Double?, Int) -> Unit) {
    var t by remember { mutableStateOf(target?.let { Fmt.num(it).replace("'", "") } ?: "") }
    var q by remember { mutableStateOf(qty.toString()) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Wunschpreis & Menge") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    t, { t = it }, Modifier.fillMaxWidth().focusRequester(focus), singleLine = true,
                    label = { Text("Wunschpreis (CHF)") },
                    supportingText = { Text("Meldung, sobald ein Shop darunter liegt. Leer = kein Wunschpreis.") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                OutlinedTextField(
                    q, { q = it.filter(Char::isDigit).take(3) }, Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("Menge") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            }
        },
        confirmButton = { Button(onClick = { onSave(t.replace(',', '.').replace("'", "").trim().toDoubleOrNull()?.takeIf { it > 0 }, q.toIntOrNull() ?: 1) }) { Text("Speichern") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

@Composable
fun ConfirmDialog(title: String, text: String, ok: String, onDismiss: () -> Unit, onOk: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { Button(onClick = onOk) { Text(ok) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}
