package app.pocketactions.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Restore
import kotlinx.coroutines.launch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.pocketactions.AppState
import app.pocketactions.data.Shops
import app.pocketactions.data.ShopKind
import androidx.compose.material.icons.outlined.AddBusiness
import androidx.compose.material.icons.outlined.Delete
import app.pocketactions.data.ThemeMode
import app.pocketactions.data.ThemeStyle

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(a: AppState, bottomBar: @Composable () -> Unit) {
    val st = a.settings
    var confirm by remember { mutableStateOf<String?>(null) }
    var pendingImport by remember { mutableStateOf<String?>(null) }
    var working by remember { mutableStateOf(false) }
    val cs = MaterialTheme.colorScheme
    Scaffold(
        snackbarHost = { androidx.compose.material3.SnackbarHost(app.pocketactions.LocalSnackbar.current) },
        topBar = { TopAppBar(colors = appBarColors(), title = { Text("Einstellungen", maxLines = 1, softWrap = false) }) },
        bottomBar = bottomBar,
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 720.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Header("Design", Modifier.padding(top = 4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (t in ThemeStyle.entries) FilterChip(
                        selected = st.style == t, onClick = { a.updateSettings(st.copy(style = t)) },
                        label = { Text(t.label, maxLines = 1, softWrap = false) },
                    )
                }
                Header("Darstellung", Modifier.padding(top = 8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (t in ThemeMode.entries) FilterChip(
                        selected = st.theme == t, onClick = { a.updateSettings(st.copy(theme = t)) },
                        label = { Text(t.label, maxLines = 1, softWrap = false) },
                    )
                }

                Header("Distributoren", Modifier.padding(top = 8.dp))
                Text("Nur ausgewählte Shops werden durchsucht, verglichen und überwacht.", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                for (kind in ShopKind.entries) {
                    val group = Shops.all.filter { it.kind == kind }
                    if (group.isEmpty()) continue
                    val allOn = group.all { it.id in st.enabledShops }
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(kind.label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        TextButton(onClick = {
                            val ids = group.map { it.id }.toSet()
                            a.updateSettings(st.copy(enabledShops = if (allOn) st.enabledShops - ids else st.enabledShops + ids))
                        }) { Text(if (allOn) "Alle aus" else "Alle an", maxLines = 1, softWrap = false) }
                    }
                    for (shop in group) {
                        val on = shop.id in st.enabledShops
                        Row(
                            Modifier.fillMaxWidth().toggleable(on, role = Role.Switch) {
                                a.updateSettings(st.copy(enabledShops = if (it) st.enabledShops + shop.id else st.enabledShops - shop.id))
                            }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                ShopTagWithStore(shop.id)
                                Text(
                                    shop.hosts.first().removePrefix("www.") + if (shop.stores) " · Filialen" else " · nur online",
                                    style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                                )
                            }
                            if (shop.kind == ShopKind.EIGENE) androidx.compose.material3.IconButton(onClick = { a.removeCustomShop(shop.id) }) {
                                Icon(Icons.Outlined.Delete, "${shop.name} entfernen")
                            }
                            Switch(checked = on, onCheckedChange = null)
                        }
                    }
                }
                CustomShopForm(a)

                Header("Überwachung", Modifier.padding(top = 8.dp))
                Text("Preise automatisch prüfen", style = MaterialTheme.typography.bodyLarge)
                Text("Im Hintergrund, auch wenn die App geschlossen ist", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    for ((h, l) in listOf(1 to "stündlich", 3 to "alle 3 h", 6 to "alle 6 h", 12 to "alle 12 h", 24 to "täglich")) FilterChip(
                        selected = st.intervalHours == h, onClick = { a.updateSettings(st.copy(intervalHours = h)) },
                        label = { Text(l, maxLines = 1, softWrap = false) },
                    )
                }
                Toggle("Benachrichtigungen", "Bei Preissenkungen und erreichtem Wunschpreis", st.notifications) { a.updateSettings(st.copy(notifications = it)) }
                Text("Melden ab Preissenkung von", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (p in listOf(1, 3, 5, 10, 20)) FilterChip(
                        selected = st.dropPercent == p, onClick = { a.updateSettings(st.copy(dropPercent = p)) },
                        label = { Text("$p %", maxLines = 1, softWrap = false) },
                    )
                }

                Header("Daten", Modifier.padding(top = 8.dp))
                val scope = androidx.compose.runtime.rememberCoroutineScope()
                val saveFile = rememberSaveFile { ok -> a.message = if (ok) "Datensicherung gespeichert" else "Nicht gespeichert" }
                val openFile = rememberOpenFile { text -> pendingImport = text; confirm = "import" }
                if (saveFile != null) Action(Icons.Outlined.Save, "Daten exportieren", "Warenkorb, Preisverlauf und Einstellungen als Datei sichern") {
                    scope.launch { saveFile("PocketActions-Sicherung-${app.pocketactions.Fmt.dateTime(app.pocketactions.nowMillis()).replace(Regex("[^0-9]"), "")}.json", a.exportData()) }
                }
                if (openFile != null) Action(Icons.Outlined.Restore, "Daten importieren", "Datensicherung laden (ersetzt die aktuellen Daten)") { openFile() }
                Action(Icons.Outlined.Science, "Demo-Daten laden", "Beispielartikel mit 6 Monaten Preisverlauf") { confirm = "demo" }
                Action(Icons.Outlined.DeleteForever, "Alle Daten löschen", "Warenkorb und gesamte Preishistorie") { confirm = "clear" }
                Header("App", Modifier.padding(top = 8.dp))
                Text("PocketActions ${appVersion()}", style = MaterialTheme.typography.bodyLarge)
                UpdateCheck(auto = false)
                Text(
                    "PocketActions liest die öffentlich sichtbaren Preise direkt auf deinem Gerät aus. Alle Daten bleiben lokal. " +
                        "Shops können ihre Seiten jederzeit ändern oder automatische Abfragen einschränken.",
                    style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp, bottom = 24.dp),
                )
            }
        }
    }

    when (confirm) {
        "demo" -> ConfirmDialog("Demo-Daten laden?", "Es werden Beispielartikel mit simulierter Preishistorie hinzugefügt.", "Laden", { confirm = null }) {
            confirm = null; working = true; a.loadDemo { working = false }
        }
        "import" -> ConfirmDialog("Daten importieren?", "Warenkorb, Preisverlauf und Einstellungen werden durch die Sicherung ersetzt.", "Importieren", { confirm = null; pendingImport = null }) {
            confirm = null; pendingImport?.let { a.importData(it) }; pendingImport = null
        }
        "clear" -> ConfirmDialog("Alles löschen?", "Warenkorb und gesamte Preishistorie werden gelöscht.", "Löschen", { confirm = null }) {
            confirm = null; working = true; a.clearAll { working = false }
        }
    }
    if (working) AlertDialog(onDismissRequest = {}, confirmButton = {}, text = {
        Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(24.dp)); Spacer(Modifier.size(16.dp)); Text("Bitte warten …") }
    })
}

/** Eigenen Shop per Link hinzufügen (ohne Dialog: Eingabefelder direkt in der Liste). */
@Composable
private fun CustomShopForm(a: AppState) {
    var open by remember { mutableStateOf(false) }
    var site by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var search by remember { mutableStateOf("") }
    var stores by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    if (!open) {
        TextButton(onClick = { open = true }) {
            Icon(Icons.Outlined.AddBusiness, null); Spacer(Modifier.size(8.dp)); Text("Eigenen Shop hinzufügen")
        }
        return
    }
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Eigener Shop", style = MaterialTheme.typography.titleSmall)
        Text(
            "Tipp: Einfacher geht es, wenn du einen Produkt-Link eines neuen Shops mit PocketActions teilst: Der Shop wird dann automatisch hinzugefügt.",
            style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
        )
        androidx.compose.material3.OutlinedTextField(site, { site = it; error = null }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text("Website") }, placeholder = { Text("https://www.shop.ch") })
        androidx.compose.material3.OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Name (optional)") })
        androidx.compose.material3.OutlinedTextField(search, { search = it; error = null }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text("Such-Link (optional)") }, placeholder = { Text("https://www.shop.ch/suche?q=pocket") },
            supportingText = { Text("Im Shop nach \"pocket\" suchen und den Link der Trefferseite einfügen: dann sucht die App auch dort.") })
        Toggle("Hat Filialen", "Vor Ort kaufen oder abholen möglich", stores) { stores = it }
        error?.let { Text(it, color = cs.error, style = MaterialTheme.typography.bodySmall) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            androidx.compose.material3.Button(onClick = {
                error = a.addCustomShop(site, name, search, stores)
                if (error == null) { open = false; site = ""; name = ""; search = ""; stores = false }
            }) { Text("Hinzufügen") }
            TextButton(onClick = { open = false; error = null }) { Text("Abbrechen") }
        }
    }
}

@Composable
private fun Toggle(title: String, sub: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(value, role = Role.Switch, onValueChange = onChange).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = value, onCheckedChange = null, modifier = Modifier.padding(start = 8.dp))
    }
}

@Composable
private fun Action(icon: ImageVector, title: String, sub: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.small) {
        Icon(icon, null)
        Spacer(Modifier.size(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
