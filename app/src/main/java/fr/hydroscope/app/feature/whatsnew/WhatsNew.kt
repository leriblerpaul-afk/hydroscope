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
    private const val KEY_SEEN_STAMP = "installation_vue"

    val history = listOf(
        ReleaseNotes(
            version = "1.1.4",
            itemsFr = listOf(
                "Premium : vous pouvez passer de l'offre mensuelle à l'offre annuelle, et inversement, sans message d'erreur.",
            ),
            itemsEn = listOf(
                "Premium: you can switch between the monthly and yearly plans without an error message.",
            ),
        ),
        ReleaseNotes(
            version = "1.1.3",
            itemsFr = listOf(
                "Fiche station : les mesures en direct s'affichent de nouveau pour les stations que vous n'aviez jamais ouvertes.",
            ),
            itemsEn = listOf(
                "Station page: live measurements are shown again for stations you had never opened before.",
            ),
        ),
        ReleaseNotes(
            version = "1.1.2",
            itemsFr = listOf(
                "Accueil : les tronçons en vigilance Vigicrues sont nommés ; touchez-en un pour le voir sur la carte.",
                "Nouveau bouton « Stations près de moi » quand aucune station n'est suivie (position utilisée sur le téléphone seulement).",
                "Tirez l'écran vers le bas pour actualiser l'accueil ou une fiche station.",
                "Chargements plus doux, ouverture des fiches animée et bandeau « Hors connexion » quand le réseau manque.",
            ),
            itemsEn = listOf(
                "Home: Vigicrues warning sections are named; tap one to see it on the map.",
                "New “Stations near me” button when no station is followed (location used on the phone only).",
                "Pull the screen down to refresh the Home screen or a station page.",
                "Smoother loading, animated station pages and an “Offline” banner when there is no network.",
            ),
        ),
        ReleaseNotes(
            version = "1.1.1",
            itemsFr = listOf(
                "Un bandeau sur l'accueil prévient quand une nouvelle version est disponible sur Google Play.",
                "Alertes et Réglages : la marche à suivre pour que l'économie d'énergie du téléphone ne bloque pas les alertes est affichée directement.",
                "Carte : message plus clair quand le fond de carte IGN est bloqué par le téléphone ou le réseau.",
            ),
            itemsEn = listOf(
                "A banner on the Home screen tells you when a new version is available on Google Play.",
                "Alerts and Settings: the steps to stop the phone's battery saving from blocking alerts are now shown directly.",
                "Map: clearer message when the IGN base map is blocked by the phone or the network.",
            ),
        ),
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

    /**
     * Vrai après chaque mise à jour (nouvelle version ou réinstallation par-dessus, APK perso compris),
     * jamais à la première installation. Repère : date d'installation de cette version par Android.
     */
    fun shouldShow(context: Context, freshInstall: Boolean): Boolean {
        if (!(enabledOverride ?: (android.os.Build.FINGERPRINT != "robolectric"))) return false
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (freshInstall) {
            markSeen(context)
            return false
        }
        val installed = installStamp(context)
        val seenStamp = prefs.getLong(KEY_SEEN_STAMP, 0L)
        val seenCode = prefs.getInt(KEY_SEEN, 0)
        val updated = if (installed != 0L) installed != seenStamp else seenCode < BuildConfig.VERSION_CODE
        return updated && notesForCurrent() != null
    }

    fun markSeen(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt(KEY_SEEN, BuildConfig.VERSION_CODE)
            .putLong(KEY_SEEN_STAMP, installStamp(context))
            .apply()
    }

    /** Date de la dernière installation ou mise à jour de l'appli (0 si illisible). */
    private fun installStamp(context: Context): Long = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
    }.getOrDefault(0L)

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
