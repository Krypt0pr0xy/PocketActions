package app.pocketactions.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupTest {
    private fun dir() = KFile(kotlin.io.path.createTempDirectory().toString())

    /** Export aus einer App, Import in eine andere (neuer Paketname): alles kommt mit. */
    @Test fun roundTrip() = runBlocking {
        val a = Store(dir())
        val id = a.insertProduct(Product(0, "Sony WH-1000XM5", null, "4548736132580", targetPrice = 250.0, createdAt = 1))
        a.upsertOffer(Offer(id, "mediamarkt", "https://www.mediamarkt.ch/de/product/_x-1.html", 279.0, null, true, 2))
        a.addPricePoint(PricePoint(id, "mediamarkt", 279.0, 2))
        a.saveSettings(Settings(intervalHours = 12))
        val backup = a.exportJson()

        val b = Store(dir())
        b.importJson(backup)
        val p = b.products().single()
        assertEquals("Sony WH-1000XM5", p.name)
        assertEquals(250.0, p.targetPrice!!, 0.0)
        assertEquals(279.0, b.offers(p.id).single().price!!, 0.0)
        assertEquals(1, b.history(p.id).size)
        assertEquals(12, b.loadSettings().intervalHours)
    }

    @Test fun rejectsOtherFiles() = runBlocking {
        val b = Store(dir())
        val r = runCatching { b.importJson("""{"foo":1}""") }
        assertTrue(r.isFailure)
    }
}
