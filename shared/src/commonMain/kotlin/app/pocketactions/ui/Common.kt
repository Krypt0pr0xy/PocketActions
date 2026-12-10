package app.pocketactions.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.LocalShipping
import app.pocketactions.data.Shops

/** Markenfarbe eines Shops, im Dunkelmodus aufgehellt (lesbar auf dunklem Grund). */
@Composable
fun shopColor(id: String, forText: Boolean = false): Color {
    val c = Color(Shops.byId(id)?.color ?: 0xFF888888)
    val dark = MaterialTheme.colorScheme.background.luminanceApprox() < 0.4f
    return if (forText && dark) lerp(c, Color.White, 0.55f) else c
}

private fun Color.luminanceApprox() = 0.2126f * red + 0.7152f * green + 0.0722f * blue

/** Shop-Etikett im Stil des Themes ([brack], BRACK, Brack …). */
@Composable
fun ShopTag(id: String, modifier: Modifier = Modifier) {
    val sp = LocalSpec.current
    // gefüllte Etiketten brauchen die echte Markenfarbe, Text-Etiketten die lesbare
    Tag(Shops.name(id), shopColor(id, forText = sp.tags != TagLook.SOLID), modifier)
}

/** Shop-Etikett plus Laden-Symbol, wenn der Shop Filialen hat (vor Ort kaufen / abholen). */
@Composable
fun ShopTagWithStore(id: String, modifier: Modifier = Modifier) {
    androidx.compose.foundation.layout.Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        ShopTag(id)
        if (Shops.byId(id)?.stores == true) Icon(
            Icons.Outlined.Storefront, "Filialen", Modifier.padding(start = 4.dp).size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Auswahl „Alle Shops / Im Laden abholbar / Nur online“ (gilt für Suche und Preisvergleich). */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun ShopFilterChips(a: app.pocketactions.AppState, modifier: Modifier = Modifier) {
    androidx.compose.foundation.layout.FlowRow(modifier, horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
        for (f in app.pocketactions.data.ShopFilter.entries) androidx.compose.material3.FilterChip(
            selected = a.settings.filter == f, onClick = { a.setFilter(f) },
            leadingIcon = when (f) {
                app.pocketactions.data.ShopFilter.STORE -> ({ Icon(Icons.Outlined.Storefront, null, Modifier.size(18.dp)) })
                app.pocketactions.data.ShopFilter.ONLINE -> ({ Icon(Icons.Outlined.LocalShipping, null, Modifier.size(18.dp)) })
                else -> null
            },
            label = { Text(f.label, maxLines = 1, softWrap = false) },
        )
    }
}

/** Produktbild (weisser Grund, ganzes Bild sichtbar) mit Platzhalter. */
@Composable
fun ProductImage(url: String?, size: Dp = 56.dp, pageUrl: String? = null) {
    var img by remember(url, pageUrl) { mutableStateOf<ImageBitmap?>(null) }
    var done by remember(url, pageUrl) { mutableStateOf(url == null && pageUrl == null) }
    LaunchedEffect(url, pageUrl) {
        if (url != null) img = Images.load(url, 300)
        // Kein / defektes Bild in der Trefferliste: Bild der Produktseite verwenden
        if (img == null && pageUrl != null) Images.pageImage(pageUrl)?.let { img = Images.load(it, 300) }
        done = true
    }
    val shape = MaterialTheme.shapes.small
    val bmp = img
    if (bmp != null) {
        Box(Modifier.size(size).clip(shape).background(Color.White).padding(3.dp), contentAlignment = Alignment.Center) {
            Image(bmp, null, contentScale = ContentScale.Fit, modifier = Modifier.matchParentSize())
        }
    } else {
        Box(Modifier.size(size).clip(shape).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
            if (done) Icon(Icons.Outlined.Inventory2, null, Modifier.size(size * 0.45f), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Listen-Element in der Form des Themes: Karte, Liste mit Haarlinie oder Karte mit Farbstreifen. */
@Composable
fun ItemSurface(stripe: Color?, modifier: Modifier = Modifier, highlight: Boolean = false, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val sp = LocalSpec.current
    val cs = MaterialTheme.colorScheme
    val border = if (highlight) androidx.compose.foundation.BorderStroke(1.5.dp, cs.primary) else cardBorder()
    val mod = modifier.fillMaxWidth()
    when (sp.layout) {
        ListLayout.LIST -> Column(mod.then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)) {
            Box(Modifier.then(if (highlight) Modifier.drawBehind { drawRect(cs.primary, size = androidx.compose.ui.geometry.Size(3.dp.toPx(), size.height)) }.padding(start = 8.dp) else Modifier)) { content() }
            HorizontalDivider(color = cs.outlineVariant)
        }
        ListLayout.STRIPE -> {
            val body: @Composable () -> Unit = {
                Box(Modifier.drawBehind { if (stripe != null) drawRect(stripe, size = androidx.compose.ui.geometry.Size(5.dp.toPx(), size.height)) }.padding(start = if (stripe != null) 5.dp else 0.dp)) { content() }
            }
            val colors = CardDefaults.cardColors(containerColor = cs.surfaceContainer)
            if (onClick != null) Card(onClick = onClick, modifier = mod, shape = MaterialTheme.shapes.medium, colors = colors, border = if (highlight) border else null) { body() }
            else Card(modifier = mod, shape = MaterialTheme.shapes.medium, colors = colors, border = if (highlight) border else null) { body() }
        }
        ListLayout.CARD -> {
            val colors = CardDefaults.cardColors(containerColor = if (sp.tintCards && stripe != null) lerp(cs.surfaceContainer, stripe, 0.06f) else cs.surfaceContainer)
            if (onClick != null) Card(onClick = onClick, modifier = mod, shape = MaterialTheme.shapes.medium, border = border, colors = colors) { content() }
            else Card(modifier = mod, shape = MaterialTheme.shapes.medium, border = border, colors = colors) { content() }
        }
    }
}

/** Kleine Kennzahl ("Tiefstpreis CHF 262.30"). */
@Composable
fun Stat(label: String, value: String) {
    Column(
        Modifier.clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    }
}

/** Abschnittstitel. */
@Composable
fun Header(t: String, modifier: Modifier = Modifier) {
    Text(t, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, modifier = modifier)
}

/** Link im Browser öffnen (Plattform). */
@Composable
expect fun rememberOpenUrl(): (String) -> Unit

/** Text aus der Zwischenablage (Plattform). */
@Composable
expect fun rememberClipboard(): () -> String?

/** Barcode-/QR-Scanner der Plattform: liefert eine Start-Funktion, oder null wenn es keinen gibt. */
@Composable
expect fun rememberScanner(onResult: (String) -> Unit): (() -> Unit)?

/** Datei speichern (Dateiauswahl der Plattform): liefert eine Funktion (Dateiname, Inhalt), oder null. */
@Composable
expect fun rememberSaveFile(onDone: (Boolean) -> Unit): ((name: String, content: String) -> Unit)?

/** Textdatei öffnen (Dateiauswahl der Plattform), oder null. */
@Composable
expect fun rememberOpenFile(onText: (String) -> Unit): (() -> Unit)?
