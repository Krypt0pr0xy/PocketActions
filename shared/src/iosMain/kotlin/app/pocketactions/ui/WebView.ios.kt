package app.pocketactions.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** iOS: noch kein eingebetteter Browser – Seite extern öffnen und Link teilen. */
@Composable
actual fun ShopWebView(url: String, modifier: Modifier, onPage: (url: String, html: String) -> Unit) {
    val open = rememberOpenUrl()
    Column(modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Seite im Browser öffnen und den Produkt-Link mit PocketActions teilen.")
        Button(onClick = { open(url) }) { Text("Im Browser öffnen") }
    }
}
