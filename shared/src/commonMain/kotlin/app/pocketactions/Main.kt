package app.pocketactions

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.filled.ShoppingBasket
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.ShoppingBasket
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.pocketactions.ui.AddScreen
import app.pocketactions.ui.BasketScreen
import app.pocketactions.ui.DealsScreen
import app.pocketactions.ui.ProductScreen
import app.pocketactions.ui.SettingsScreen

/** Gemeinsame Snackbar für Meldungen aus [AppState.message]; jeder Scaffold zeigt sie über FAB/Leiste. */
val LocalSnackbar = androidx.compose.runtime.staticCompositionLocalOf { SnackbarHostState() }

@Composable
fun Main(a: AppState) {
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(a.message) {
        val m = a.message ?: return@LaunchedEffect
        snack.currentSnackbarData?.dismiss()
        snack.showSnackbar(m)
        if (a.message == m) a.message = null
    }
    PlatformBackHandler(enabled = a.screen != Screen.MAIN) { a.back() }
    androidx.compose.runtime.CompositionLocalProvider(LocalSnackbar provides snack) {
        Box(Modifier.fillMaxSize()) {
            when (a.screen) {
                Screen.MAIN -> when (a.tab) {
                    Tab.BASKET -> BasketScreen(a) { NavBar(a) }
                    Tab.SEARCH -> AddScreen(a) { NavBar(a) }
                    Tab.DEALS -> DealsScreen(a) { NavBar(a) }
                    Tab.SETTINGS -> SettingsScreen(a) { NavBar(a) }
                }
                Screen.PRODUCT -> ProductScreen(a)
                Screen.ADD -> AddScreen(a) { NavBar(a) }
                Screen.WATCH -> app.pocketactions.ui.WatchScreen(a)
                Screen.BROWSER -> app.pocketactions.ui.BrowserScreen(a)
            }
        }
    }
}

@Composable
fun NavBar(a: AppState) {
    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        for (t in Tab.entries) {
            val sel = a.tab == t
            NavigationBarItem(
                selected = sel,
                onClick = { a.selectTab(t) },
                icon = {
                    Icon(
                        when (t) {
                            Tab.BASKET -> if (sel) Icons.Filled.ShoppingBasket else Icons.Outlined.ShoppingBasket
                            Tab.SEARCH -> if (sel) Icons.Filled.Search else Icons.Outlined.Search
                            Tab.DEALS -> if (sel) Icons.Filled.LocalOffer else Icons.Outlined.LocalOffer
                            Tab.SETTINGS -> if (sel) Icons.Filled.Tune else Icons.Outlined.Tune
                        },
                        contentDescription = null,
                    )
                },
                label = { Text(t.label, maxLines = 1, softWrap = false) },
                colors = NavigationBarItemDefaults.colors(
                    indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                    selectedIconColor = MaterialTheme.colorScheme.onSurface,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                ),
            )
        }
    }
}

/** System-Zurück (Android-Taste / Geste; iOS: nichts, die Screens haben Zurück-Pfeile). */
@Composable
expect fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit)
