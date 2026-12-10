package fr.hydroscope.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import fr.hydroscope.app.ui.HydroScopeRoot

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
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

    private fun showApp() {
        val container = (application as HydroScopeApplication).container
        setContent { HydroScopeRoot(container) }
    }
}
