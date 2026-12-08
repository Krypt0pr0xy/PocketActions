package app.pocketactions

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.pocketactions.data.Store
import app.pocketactions.data.ThemeMode
import app.pocketactions.ui.AppTheme
import app.pocketactions.ui.UpdateCheck

/** Hält den AppState über Drehungen hinweg. */
class MainViewModel(app: android.app.Application) : androidx.lifecycle.AndroidViewModel(app) {
    init { AndroidContext.app = app }
    val store = Store(app.filesDir)
    val state = AppState(store, viewModelScope)
    init {
        state.onNotes = { notes -> notes.forEach { PriceWorker.show(app, it) } }
        state.start()
    }
}

class MainActivity : ComponentActivity() {
    private val askNotify = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private fun vm() = ViewModelProvider(this, ViewModelProvider.AndroidViewModelFactory.getInstance(application))[MainViewModel::class.java]

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val a = vm().state
        a.onSettingsChanged = { s ->
            PriceWorker.schedule(applicationContext, s)
            if (s.notifications) askNotifications()
        }
        PriceWorker.schedule(applicationContext, a.settings)
        if (a.settings.notifications) askNotifications()
        setContent {
            val dark = when (a.settings.theme) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }
            AppTheme(dark = dark, style = a.settings.style) {
                Main(a)
                UpdateCheck(auto = true)   // neue Version auf GitHub? -> Dialog
            }
        }
        if (savedInstanceState == null) handle(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    override fun onResume() {
        super.onResume()
        vm().state.reload()   // der Hintergrund-Job kann neue Preise gespeichert haben
    }

    private fun askNotifications() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    /** Geteilter Link oder Tippen auf eine Preis-Meldung. */
    private fun handle(intent: Intent?) {
        intent ?: return
        if (intent.action == Intent.ACTION_SEND) {
            intent.getStringExtra(Intent.EXTRA_TEXT)?.let { vm().state.handleShared(it) }
            intent.action = null
            return
        }
        val id = intent.getLongExtra(EXTRA_PRODUCT, -1)
        if (id > 0) {
            intent.removeExtra(EXTRA_PRODUCT)
            vm().state.openProduct(id)
        }
    }

    companion object {
        const val EXTRA_PRODUCT = "product"
    }
}
