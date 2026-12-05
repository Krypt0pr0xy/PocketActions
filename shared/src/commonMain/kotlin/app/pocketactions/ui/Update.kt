package app.pocketactions.ui

import androidx.compose.runtime.Composable

/** Installierte App-Version, z. B. "2.0.0" (leer, wenn unbekannt). */
@Composable
expect fun appVersion(): String

/**
 * Selbst-Update aus dem GitHub-Branch "apk" (version.json). [auto]: stille Prüfung beim Start,
 * Dialog nur bei neuer Version; sonst ein Button für die Einstellungen. iOS: nichts.
 */
@Composable
expect fun UpdateCheck(auto: Boolean)
