package app.pocketactions.data

/** Store auf einem java.io.File-Verzeichnis (Android, JVM-Tests). */
fun Store(dir: java.io.File) = Store(KFile(dir.path))
