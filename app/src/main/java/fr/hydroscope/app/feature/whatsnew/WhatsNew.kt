package fr.hydroscope.app.feature.whatsnew

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import fr.hydroscope.app.BuildConfig
import fr.hydroscope.core.model.i18n.tr

/** Une version et ses nouveautés, en français et en anglais. */
data class ReleaseNotes(val version: String, val itemsFr: List<String>, val itemsEn: List<String>)

/**
 * Fenêtre « Nouveautés » : affichée une fois après une mise à jour (jamais à la première installation,
 * où la présentation de l'appli suffit). Pour une nouvelle version, ajouter ses notes en tête de [history].
 */
object WhatsNew {
    private const val PREFS = "nouveautes"
    private const val KEY_SEEN = "version_vue"

    val history = listOf(
        ReleaseNotes(
            version = "1.1.0",
            itemsFr = listOf(
                "L'application parle désormais 12 langues (anglais, allemand, espagnol, italien, portugais, néerlandais, polonais, coréen, japonais, chinois, arabe…) : choisissez-la dans Explorer › Réglages. Au premier lancement, la langue du téléphone est reprise.",
                "Cette fenêtre « Nouveautés » présente désormais les changements après chaque mise à jour.",
                "Page Sources complétée : chaque jeu de données public est cité avec son producteur et sa licence.",
                "Conditions d'utilisation relues : droit de rétractation, licences des données et droit applicable.",
            ),
            itemsEn = listOf(
                "The app now speaks 12 languages (English, German, Spanish, Italian, Portuguese, Dutch, Polish, Korean, Japanese, Chinese, Arabic…): pick yours in Explore › Settings. On first launch, the phone's language is used.",
                "This “What's new” window now explains the changes after each update.",
                "Sources page completed: every public dataset is credited with its producer and licence.",
                "Terms of use reviewed: right of withdrawal, data licences and governing law.",
            ),
        ),
    )

    /** Les tests automatisés ne voient pas la fenêtre, sauf ceux qui l'activent explicitement. */
    @androidx.annotation.VisibleForTesting
    var enabledOverride: Boolean? = null

    /** Vrai si l'utilisateur vient de mettre l'appli à jour et n'a pas encore vu les nouveautés. */
    fun shouldShow(context: Context, freshInstall: Boolean): Boolean {
        if (!(enabledOverride ?: (android.os.Build.FINGERPRINT != "robolectric"))) return false
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val seen = prefs.getInt(KEY_SEEN, 0)
        if (freshInstall) {
            markSeen(context)
            return false
        }
        return seen < BuildConfig.VERSION_CODE && notesForCurrent() != null
    }

    fun markSeen(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_SEEN, BuildConfig.VERSION_CODE).apply()
    }

    // Sans suffixe de variante (« 1.1.0-perso », « 1.1.0-debug » → « 1.1.0 »).
    fun notesForCurrent(): ReleaseNotes? = history.firstOrNull { it.version == BuildConfig.VERSION_NAME.substringBefore('-') }
}

@Composable
fun WhatsNewDialog(notes: ReleaseNotes, onDismiss: () -> Unit) {
    val items = notes.itemsFr.zip(notes.itemsEn) { f, e -> tr(f, e) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Nouveautés de la version {0}", "What's new in version {0}", notes.version)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items.forEach { item ->
                    Row {
                        Text("•", style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.width(8.dp))
                        Text(item, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("C'est noté", "Got it")) } },
    )
}
