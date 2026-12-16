package fr.hydroscope.app.feature.onboarding

import android.content.Context
import android.os.Build
import androidx.annotation.VisibleForTesting
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Water
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.hydroscope.app.ui.LocalAppContainer
import fr.hydroscope.core.data.UserPreferences
import fr.hydroscope.core.designsystem.Spacing
import fr.hydroscope.core.designsystem.WaveHeader
import fr.hydroscope.core.model.ReadingMode
import kotlinx.coroutines.launch

/**
 * Présentation au premier lancement (trois écrans), revue à tout moment depuis Explorer.
 * Les tests automatisés ne la voient pas, sauf ceux qui l'activent explicitement.
 */
object Onboarding {
    private const val PREFS = "presentation"
    private const val KEY_DONE = "vue"

    @VisibleForTesting
    var enabledOverride: Boolean? = null

    fun shouldShow(context: Context): Boolean {
        val enabled = enabledOverride ?: (Build.FINGERPRINT != "robolectric")
        return enabled && !context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_DONE, false)
    }

    fun markDone(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_DONE, true).apply()
    }
}

private data class Feature(val icon: ImageVector, val text: String)

/**
 * [onFinish] : true pour ouvrir ensuite la recherche (« Trouver ma rivière »).
 */
@Composable
fun OnboardingScreen(onFinish: (openSearch: Boolean) -> Unit) {
    val container = LocalAppContainer.current
    val prefs by container.preferences.preferences.collectAsStateWithLifecycle(initialValue = UserPreferences())
    val pager = rememberPagerState { 3 }
    val scope = rememberCoroutineScope()
    val bg = MaterialTheme.colorScheme.background
    val last = pager.currentPage == 2

    // Couleur de texte par défaut adaptée au thème (sinon noir, illisible en mode sombre).
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
    Column(Modifier.fillMaxSize().background(bg)) {
        WaveHeader(background = bg) {
            Column(Modifier.statusBarsPadding().padding(start = 24.dp, end = 8.dp, top = 8.dp, bottom = 44.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("HydroScope", style = MaterialTheme.typography.headlineLarge, color = Color.White, modifier = Modifier.weight(1f))
                    if (!last) TextButton(onClick = { onFinish(false) }) { Text("Passer", color = Color.White) }
                }
                Text("La météo des rivières", style = MaterialTheme.typography.titleMedium, color = Color.White)
            }
        }
        HorizontalPager(state = pager, modifier = Modifier.weight(1f)) { page ->
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Spacing.xl, vertical = Spacing.md),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                when (page) {
                    0 -> {
                        PageTitle("L'eau en France, en direct")
                        Body("Débits et hauteurs de milliers de rivières, vigilance crues, nappes, sécheresse, température et qualité de l'eau, sur une seule application.")
                        FeatureRow(Feature(Icons.Outlined.Water, "Uniquement des données publiques officielles (Hub'Eau, Vigicrues, VigiEau, IGN), toujours datées."))
                        Body("HydroScope n'est pas un service officiel d'alerte : en cas de crue, suivez les consignes des autorités.", muted = true)
                    }
                    1 -> {
                        PageTitle("Suivez vos rivières")
                        FeatureRow(Feature(Icons.Outlined.Search, "Cherchez une rivière, une commune ou une station, ou touchez-la sur la carte."))
                        FeatureRow(Feature(Icons.Outlined.StarBorder, "Touchez l'étoile : la station apparaît sur l'accueil, avec sa tendance."))
                        FeatureRow(Feature(Icons.Outlined.NotificationsActive, "Créez une alerte pour être prévenu quand un seuil de débit ou de hauteur est franchi."))
                        FeatureRow(Feature(Icons.Outlined.Widgets, "Posez le widget pour voir vos stations sur l'écran d'accueil du téléphone."))
                    }
                    else -> {
                        PageTitle("À votre niveau")
                        Body("Choisissez comment lire les données. Vous pourrez changer à tout moment dans Explorer.")
                        Column(Modifier.selectableGroup()) {
                            ModeChoice(
                                "Grand public",
                                "Des phrases simples : la rivière est-elle haute ou basse pour la saison, monte-t-elle ?",
                                prefs.readingMode == ReadingMode.PUBLIC,
                            ) { scope.launch { container.preferences.setReadingMode(ReadingMode.PUBLIC) } }
                            ModeChoice(
                                "Expert",
                                "Statuts et qualifications des données, percentiles, statistiques hydrologiques et méthodes de calcul.",
                                prefs.readingMode == ReadingMode.EXPERT,
                            ) { scope.launch { container.preferences.setReadingMode(ReadingMode.EXPERT) } }
                        }
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(vertical = Spacing.sm).semantics { contentDescription = "Écran ${pager.currentPage + 1} sur 3" },
            horizontalArrangement = Arrangement.Center,
        ) {
            repeat(3) { i ->
                Box(
                    Modifier.padding(horizontal = 4.dp).size(if (i == pager.currentPage) 10.dp else 8.dp).clip(CircleShape)
                        .background(if (i == pager.currentPage) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                )
            }
        }
        // Boutons empilés sur toute la largeur : lisibles et touchables même sur un petit écran.
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = Spacing.xl, vertical = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            if (last) {
                Button(onClick = { onFinish(true) }, modifier = Modifier.fillMaxWidth()) { Text("Trouver ma rivière") }
                OutlinedButton(onClick = { onFinish(false) }, modifier = Modifier.fillMaxWidth()) { Text("Commencer") }
            } else {
                Button(
                    onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Suivant") }
            }
        }
    }
    }
}

@Composable
private fun PageTitle(text: String) {
    Text(text, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun Body(text: String, muted: Boolean = false) {
    Text(
        text,
        style = if (muted) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyLarge,
        color = if (muted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
    )
}

@Composable
private fun FeatureRow(f: Feature) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) { Icon(f.icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer) }
        Spacer(Modifier.width(Spacing.md))
        Text(f.text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun ModeChoice(label: String, description: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = Spacing.touchTarget)
            .selectable(selected = selected, onClick = onSelect, role = Role.RadioButton)
            .padding(vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(Spacing.md))
        Column {
            Text(label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
