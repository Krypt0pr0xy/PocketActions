package app.pocketactions.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onAllNodesWithText
import app.pocketactions.AppState
import app.pocketactions.Main
import app.pocketactions.Screen
import app.pocketactions.Tab
import app.pocketactions.data.PriceMonitor
import app.pocketactions.data.Store
import app.pocketactions.data.ThemeStyle
import app.pocketactions.data.loadDemoData
import app.pocketactions.net.Http
import app.pocketactions.net.Scraper
import app.pocketactions.ui.AppTheme
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.longClick
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Klickt sich durch alle Screens und Untermenüs (ohne Netz: Shop-Seiten aus Testdateien) und legt
 * Screenshots in app/build/screens/ ab – alle Stile, hell und dunkel.
 */
@OptIn(com.github.takahirom.roborazzi.ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "w393dp-h851dp-xxhdpi")
class ScreensTest {
    @get:Rule val compose = createComposeRule()

    private fun page(name: String) = javaClass.classLoader!!.getResource("pages/$name")!!.readBytes()

    /** Offline-Shop: Suche/Aktionen liefern die MediaMarkt-Testseite, Produktseiten die Produkt-Testseite. */
    private val fakeScraper = Scraper { url ->
        when {
            "mediamarkt" in url && ("search" in url || "promo-list" in url) -> Http.Response(200, page("mediamarkt_search.html"), "text/html")
            "mediamarkt" in url -> Http.Response(200, page("mediamarkt_product.html"), "text/html")
            "fust" in url && "promos/aktionen" in url -> Http.Response(200, page("fust_deals.html"), "text/html")
            "fust" in url && "/p/" in url -> Http.Response(200, page("fust_product.html"), "text/html")
            "brack" in url -> throw java.net.SocketTimeoutException("timed out")
            else -> Http.Response(403, ByteArray(0), null)
        }
    }

    private fun idle(cond: () -> Boolean = { true }) {
        val until = System.currentTimeMillis() + 15_000
        while (System.currentTimeMillis() < until) {
            compose.waitForIdle()
            compose.mainClock.advanceTimeBy(400)
            if (cond()) break
            Thread.sleep(50)
        }
        Thread.sleep(150)
        compose.waitForIdle(); compose.mainClock.advanceTimeBy(600); compose.waitForIdle()
    }

    private fun shot(name: String) {
        com.github.takahirom.roborazzi.captureScreenRoboImage("build/screens/$name.png", RoborazziOptions(taskType = RoborazziTaskType.Record))
    }

    @Test fun walkThrough() {
        app.pocketactions.ui.Images.download = { null }
        app.pocketactions.ui.Images.fetchPage = { null }
        val store = Store(kotlin.io.path.createTempDirectory().toFile())
        val a = AppState(store, CoroutineScope(Dispatchers.Main), PriceMonitor(store, fakeScraper))
        val style = mutableStateOf(ThemeStyle.KONTRAST)
        val dark = mutableStateOf(false)
        compose.mainClock.autoAdvance = false   // blinkender Cursor wäre sonst eine Endlos-Animation
        compose.setContent { AppTheme(dark = dark.value, style = style.value) { Main(a) } }
        a.start()
        idle { a.loaded }
        shot("01-basket-empty")

        // Artikel suchen und hinzufügen
        compose.onNodeWithText("Ersten Artikel hinzufügen").performClick(); idle()
        compose.onNode(hasSetTextAction()).performTextInput("Sony WH-1000XM5")
        compose.onNodeWithContentDescription("Suchen").performClick()
        idle { a.results.isNotEmpty() && a.results.none { it.loading } }
        shot("02-add-search")
        assertTrue(a.results.first { it.shop.id == "mediamarkt" }.hits.isNotEmpty())
        assertEquals("Zeitüberschreitung", a.results.first { it.shop.id == "brack" }.error)
        // Filter: nur Shops mit Filialen
        compose.onNodeWithText("Im Laden abholbar").performClick(); idle { a.results.none { it.loading } }
        assertTrue(a.results.none { it.shop.id == "brack" } && a.results.any { it.shop.id == "jumbo" })
        shot("02b-add-search-store")
        compose.onNodeWithText("Alle Shops").performClick(); idle { a.results.none { it.loading } }
        compose.onNodeWithText("Link").performClick(); idle()
        shot("03-add-link")
        compose.onNodeWithText("Suchen").performClick(); idle()
        // Zusammenführen: lange drücken wählt den Treffer (und gleiche Artikel anderer Shops) aus
        compose.mainClock.autoAdvance = true   // Scroll-Animation braucht laufende Uhr
        compose.onNodeWithTag("searchList").performScrollToNode(hasText("SONY", substring = true))
        compose.mainClock.autoAdvance = false; idle()
        compose.onAllNodesWithText("SONY", substring = true).onFirst().performTouchInput { longClick() }; idle()
        assertTrue(a.selected.isNotEmpty())
        shot("03b-add-merge")
        compose.onNodeWithText("Hinzufügen").performClick()
        idle { a.items.isNotEmpty() }
        shot("04-basket-one")
        assertEquals(1, a.items.size)

        // Demo-Daten über die Einstellungen
        compose.mainClock.advanceTimeBy(6000); idle()
        compose.onNodeWithText("Einstellungen").performClick(); idle()
        shot("05-settings")
        compose.mainClock.autoAdvance = true
        compose.onNodeWithText("Nach Updates suchen").performScrollTo()
        compose.mainClock.autoAdvance = false; idle()
        shot("05b-settings-app")
        compose.mainClock.autoAdvance = true
        compose.onNodeWithText("Lebensmittel").performScrollTo()
        compose.mainClock.autoAdvance = false; idle()
        shot("05c0-settings-groceries")
        compose.mainClock.autoAdvance = true
        compose.onNodeWithText("Baumarkt & Garten").performScrollTo()
        compose.mainClock.autoAdvance = false; idle()
        shot("05c-settings-shops")
        compose.mainClock.autoAdvance = true   // Scroll-Animation braucht laufende Uhr (kein Textfeld fokussiert)
        compose.onNodeWithText("Demo-Daten laden").performScrollTo()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Demo-Daten laden").performClick(); idle()
        shot("06-settings-demo-dialog")
        compose.onNodeWithText("Laden").performClick()
        idle { a.items.size >= 5 }
        compose.onNodeWithText("Warenkorb").performClick(); idle { a.items.size == 5 }
        shot("07-basket-demo")

        // Artikel mit Verlauf
        compose.onNodeWithText("Sony WH-1000XM5 Kopfhörer, Schwarz").performClick(); idle { a.detail != null }
        shot("08-product")
        compose.onNodeWithText("Alle").performClick(); idle()
        shot("09-product-all")
        // Wunschpreis-Dialog nicht öffnen: Textfelder in Dialogen werden unter Robolectric nie "idle"
        a.setTarget(300.0, 1); idle { a.detail?.product?.targetPrice == 300.0 }
        shot("11-product-target")
        compose.onRoot().performTouchInput { click(androidx.compose.ui.geometry.Offset(centerX, 900f)) }; idle()
        shot("12-product-tooltip")
        compose.onNodeWithContentDescription("Entfernen").performClick(); idle()
        shot("13-delete-dialog")
        compose.onNodeWithText("Abbrechen").performClick(); idle()
        a.back(); idle()

        // Aktionen
        compose.onNodeWithText("Aktionen").performClick()
        a.selectDealShop("mediamarkt"); idle { a.dealHits["mediamarkt"] != null }
        shot("14-deals")
        a.selectDealShop("galaxus"); idle { a.dealErrors["galaxus"] != null }
        shot("15-deals-blocked")

        // Aktionen mit Rabatt: sortieren, nach Kategorie filtern, als Kategorie beobachten
        a.selectDealShop("fust"); idle { a.dealHits["fust"] != null }
        assertTrue(a.dealHits["fust"]!!.count { it.isOnSale } >= 5)
        shot("16-deals-fust")
        compose.onNodeWithText("Grösster Rabatt").performClick(); idle()
        shot("17-deals-discount")
        val cat = app.pocketactions.data.Facets.top(a.dealHits["fust"]!!, { app.pocketactions.data.Facets.category(it.url) }).first().first
        a.facetCategory = cat; idle()
        shot("18-deals-category")
        compose.onNodeWithText("Beobachten").performClick()
        idle { a.watches.any { it.hits.isNotEmpty() } }
        assertEquals(Tab.BASKET, a.tab)
        val w = a.watches.first()
        assertEquals(cat, w.category)
        assertTrue(w.hits.all { app.pocketactions.data.Facets.category(it.url) == cat && it.isOnSale })
        shot("19-basket-watch")
        compose.onNodeWithText(w.title).performClick(); idle { a.watch != null && !a.watchLoading }
        assertEquals(Screen.WATCH, a.screen)
        shot("20-watch")
        a.back(); idle()
        a.sort = app.pocketactions.data.SortMode.RECOMMENDED; a.facetCategory = null

        // Kategorie per Link beobachten
        a.openAdd(2); idle()
        shot("21-add-category")
        a.back(); idle()

        // eigenen Shop hinzufügen
        a.selectTab(Tab.SETTINGS); idle()
        compose.mainClock.autoAdvance = true
        compose.onNodeWithText("Eigenen Shop hinzufügen").performScrollTo()
        compose.mainClock.autoAdvance = false
        compose.mainClock.advanceTimeBy(8000); idle()   // Snackbar ausblenden
        compose.onNodeWithText("Eigenen Shop hinzufügen").performClick(); idle()
        compose.mainClock.autoAdvance = true
        compose.onAllNodes(hasSetTextAction()).onFirst().performTextInput("https://www.velo-mueller.ch/")
        compose.onNodeWithText("Hinzufügen").performScrollTo()
        compose.mainClock.autoAdvance = false; idle()
        shot("22-settings-custom-shop")
        compose.onNodeWithText("Hinzufügen").performClick(); idle()
        assertEquals("Velo Mueller", a.settings.customShops.single().name)
        assertTrue("custom-velo-mueller.ch" in a.settings.enabledShops)
        compose.mainClock.autoAdvance = true
        compose.onNodeWithText("Eigene Shops").performScrollTo()
        compose.mainClock.autoAdvance = false; idle()
        shot("23-settings-custom-list")

        // Alle Stile, hell und dunkel
        a.selectTab(Tab.BASKET)
        for (st in ThemeStyle.entries) for (d in listOf(false, true)) {
            style.value = st; dark.value = d
            val tag = "${st.name.lowercase()}-${if (d) "dark" else "light"}"
            a.selectTab(Tab.BASKET); idle(); shot("theme-$tag-1-basket")
            a.openProduct(a.items.first { it.offers.size > 3 }.product.id); idle { a.detail != null }; shot("theme-$tag-2-product")
            a.back(); a.selectTab(Tab.DEALS); idle(); shot("theme-$tag-3-deals")
            a.selectTab(Tab.SETTINGS); idle(); shot("theme-$tag-4-settings")
        }
    }

    /** App-Icon (adaptiv) als Bild, zum Vergleich mit den anderen Pocket-Apps. */
    @Test fun icon() {
        val ctx = RuntimeEnvironment.getApplication()
        val d = ctx.packageManager.getApplicationIcon(ctx.applicationInfo).let { ctx.getDrawable(app.pocketactions.R.mipmap.ic_launcher)!! }
        val bmp = Bitmap.createBitmap(432, 432, Bitmap.Config.ARGB_8888)
        d.setBounds(0, 0, 432, 432)
        d.draw(Canvas(bmp))
        File("build/screens").mkdirs()
        File("build/screens/icon.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        runBlocking { }
    }
}
