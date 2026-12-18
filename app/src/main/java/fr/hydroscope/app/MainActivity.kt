package fr.hydroscope.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import fr.hydroscope.app.alerts.Notifier
import fr.hydroscope.app.ui.HydroScopeRoot

class MainActivity : ComponentActivity() {
    /** Station à ouvrir quand l'application est lancée depuis une notification d'alerte. */
    private val pendingStation = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            pendingStation.value = intent?.getStringExtra(Notifier.EXTRA_STATION)
            fr.hydroscope.app.review.ReviewPrompt.recordOpen(this)
        }
        val report = CrashRecorder.pending(this)
        if (report != null) {
            showCrashReport(report) {
                CrashRecorder.clear(this)
                showApp()
            }
        } else {
            showApp()
        }
    }

    override fun onResume() {
        super.onResume()
        runCatching { (application as HydroScopeApplication).container.premium.refresh() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(Notifier.EXTRA_STATION)?.let { pendingStation.value = it }
    }

    private fun showApp() {
        val container = (application as HydroScopeApplication).container
        setContent {
            // Changer de langue recompose toute l'interface (les textes sont choisis par tr()).
            val lang by container.look.language.collectAsState()
            // Arabe : interface de droite à gauche, quelle que soit la version d'Android.
            val direction = if (lang.rtl) androidx.compose.ui.unit.LayoutDirection.Rtl else androidx.compose.ui.unit.LayoutDirection.Ltr
            key(lang) {
                androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides direction) {
                HydroScopeRoot(
                    container = container,
                    openStation = pendingStation.value,
                    onStationOpened = { pendingStation.value = null },
                )
                }
            }
        }
    }
}
