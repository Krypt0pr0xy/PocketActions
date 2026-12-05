package app.pocketactions

import app.pocketactions.data.KFile
import app.pocketactions.data.Note
import app.pocketactions.data.PriceMonitor
import app.pocketactions.data.Store

/** Preisprüfung im Hintergrund (Android WorkManager / iOS BGTask): prüft alle Artikel, liefert Meldungen. */
object BackgroundCheck {
    suspend fun run(dir: KFile): List<Note> {
        val store = Store(dir)
        val s = store.loadSettings()
        val r = PriceMonitor(store).refreshAll(s)
        return if (s.notifications) r.notes else emptyList()
    }
}
