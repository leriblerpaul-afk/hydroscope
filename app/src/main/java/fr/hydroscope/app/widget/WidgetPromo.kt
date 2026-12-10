package fr.hydroscope.app.widget

import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import fr.hydroscope.core.designsystem.SectionCard

/** Carte d'accueil : ajout du widget « Mes stations », masquée dès qu'un widget est posé. */
@Composable
fun WidgetPromo() {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }
    @Suppress("UNUSED_EXPRESSION") tick
    if (StationsWidget.installedCount(ctx) > 0) return
    var refused by remember { mutableStateOf(false) }
    val canPin = StationsWidget.canRequestPin(ctx)
    SectionCard("Widget d'écran d'accueil", subtitle = "Vos stations suivies sans ouvrir l'appli") {
        if (canPin && !refused) {
            Button(onClick = { if (!StationsWidget.requestPin(ctx)) refused = true }) { Text("Ajouter le widget") }
            Text(
                "Votre téléphone vous demande de confirmer, puis le widget se place sur l'écran d'accueil.",
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp),
            )
        } else {
            Text(
                "Votre écran d'accueil ne permet pas l'ajout depuis l'appli. Appuyez longuement sur un espace vide de l'écran d'accueil, " +
                    "touchez « Widgets », puis cherchez « HydroScope » et faites glisser « Mes stations ».",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}
