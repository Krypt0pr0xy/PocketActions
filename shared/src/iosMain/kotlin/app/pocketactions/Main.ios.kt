package app.pocketactions

import androidx.compose.runtime.Composable

/** iOS hat keine Zurück-Taste; jeder Screen hat einen Zurück-Pfeil. */
@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {}
