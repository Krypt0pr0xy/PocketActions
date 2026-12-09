package app.pocketactions.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pocketactions.AppState
import app.pocketactions.Fmt
import app.pocketactions.data.Facets
import app.pocketactions.data.SearchHit
import app.pocketactions.data.SortMode

/** "Empfohlen / Günstigste / Grösster Rabatt". */
@Composable
fun SortChips(a: AppState, modifier: Modifier = Modifier) {
    LazyRow(modifier, contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Icon(Icons.AutoMirrored.Filled.Sort, "Sortieren", Modifier.padding(top = 12.dp).size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        for (m in SortMode.entries) item {
            FilterChip(selected = a.sort == m, onClick = { a.sort = m }, label = { Text(m.label, maxLines = 1, softWrap = false) })
        }
    }
}

/** Kategorien und Marken der Treffer als Chips (nur, wenn es mindestens zwei gibt). */
@Composable
fun FacetChips(a: AppState, hits: List<SearchHit>) {
    val cats = Facets.top(hits, { Facets.category(it.url) })
    val brands = Facets.top(hits, { Facets.brand(it.name) })
    if (cats.size >= 2 || a.facetCategory != null) FacetRow("Kategorie", cats, a.facetCategory) { a.facetCategory = it }
    if (brands.size >= 2 || a.facetBrand != null) FacetRow("Marke", brands, a.facetBrand) { a.facetBrand = it }
}

@Composable
private fun FacetRow(label: String, values: List<Pair<String, Int>>, selected: String?, onSelect: (String?) -> Unit) {
    Column(Modifier.padding(top = 4.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item { FilterChip(selected = selected == null, onClick = { onSelect(null) }, label = { Text("Alle", maxLines = 1, softWrap = false) }) }
            if (selected != null && values.none { it.first == selected }) item {
                FilterChip(selected = true, onClick = { onSelect(null) }, label = { Text(selected, maxLines = 1, softWrap = false) })
            }
            for ((v, n) in values) item {
                FilterChip(selected = selected == v, onClick = { onSelect(if (selected == v) null else v) }, label = { Text("$v ($n)", maxLines = 1, softWrap = false) })
            }
        }
    }
}

/** Treffer gefiltert (Marke/Kategorie) und sortiert. */
fun visibleHits(a: AppState, hits: List<SearchHit>): List<SearchHit> =
    hits.filter { Facets.matches(it, a.facetBrand, a.facetCategory) }.let { l ->
        when (a.sort) {
            SortMode.RECOMMENDED -> l
            SortMode.CHEAPEST -> l.sortedWith(compareBy<SearchHit> { it.price == null }.thenBy { it.price ?: 0.0 })
            SortMode.DISCOUNT -> l.sortedWith(compareByDescending<SearchHit> { it.discountPercent ?: -1.0 }.thenBy { it.price ?: Double.MAX_VALUE })
        }
    }

/** Preis, Streichpreis und Rabatt ("CHF 159.95  CHF 219.95  -27%"). */
@Composable
fun PriceLine(price: Double?, regular: Double?, discount: Double?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        price?.let { Text(Fmt.chf(it), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false) }
        if (discount != null && regular != null) {
            Spacer(Modifier.size(6.dp))
            Text(
                Fmt.chf(regular), style = MaterialTheme.typography.bodySmall.copy(textDecoration = TextDecoration.LineThrough),
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, softWrap = false,
            )
            Spacer(Modifier.size(6.dp))
            Tag("-${Fmt.percent(discount, 0)}%", Red)
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun HitRow(
    h: SearchHit, adding: Boolean, showShop: Boolean = false,
    /** null = keine Auswahl möglich; sonst Treffer zum Zusammenführen ausgewählt? */
    selected: Boolean? = null, onLongPress: (() -> Unit)? = null, onAdd: () -> Unit,
) {
    val bg = if (selected == true) Modifier.background(MaterialTheme.colorScheme.secondaryContainer) else Modifier
    Row(
        Modifier.fillMaxWidth().then(bg).combinedClickable(enabled = !adding, onClick = onAdd, onLongClick = onLongPress).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProductImage(h.imageUrl, 48.dp, pageUrl = h.url)
        Spacer(Modifier.size(12.dp))
        Column(Modifier.weight(1f)) {
            Text(h.name ?: h.url, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
            if (showShop) ShopTag(h.shopId, Modifier.padding(vertical = 2.dp))
            PriceLine(h.price, h.regularPrice, h.discountPercent)
        }
        if (adding) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        else if (selected != null) androidx.compose.material3.Checkbox(checked = selected, onCheckedChange = { onAdd() })
        else Icon(Icons.Filled.AddShoppingCart, "Hinzufügen", tint = MaterialTheme.colorScheme.primary)
    }
}
