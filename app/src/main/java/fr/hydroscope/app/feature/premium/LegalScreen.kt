package fr.hydroscope.app.feature.premium

import fr.hydroscope.core.model.i18n.tr
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import fr.hydroscope.app.ui.ScreenScaffold
import fr.hydroscope.core.designsystem.Spacing

/** Politique de confidentialité et conditions d'utilisation, lisibles sans connexion (fichiers de l'application). */
@Composable
fun LegalScreen(doc: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val name = if (doc == "conditions") "conditions" else "confidentialite"
    val lines = remember(name) {
        // Langue choisie, puis anglais, puis français (texte de référence).
        val code = fr.hydroscope.core.model.i18n.Lang.current.code
        val file = if (code == "fr") "legal/$name.md" else "legal/${name}_$code.md"
        runCatching { context.assets.open(file).bufferedReader().readLines() }
            .recoverCatching { context.assets.open("legal/${name}_en.md").bufferedReader().readLines() }
            .recoverCatching { context.assets.open("legal/$name.md").bufferedReader().readLines() }
            .getOrDefault(listOf(tr("Document indisponible.", "Document unavailable.")))
    }
    val title = if (name == "conditions") tr("Conditions d'utilisation", "Terms of use") else tr("Confidentialité", "Privacy")
    ScreenScaffold(title = title, onBack = onBack) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            lines.forEach { l ->
                when {
                    l.startsWith("# ") -> Text(l.removePrefix("# "), style = MaterialTheme.typography.headlineSmall)
                    l.startsWith("## ") -> Text(l.removePrefix("## "), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
                    l.startsWith("- ") -> Text("• " + l.removePrefix("- "), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 8.dp))
                    l.isNotBlank() -> Text(l, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
