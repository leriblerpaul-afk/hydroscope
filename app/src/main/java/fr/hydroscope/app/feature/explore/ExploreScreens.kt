package fr.hydroscope.app.feature.explore

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.StarRate
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Source
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import fr.hydroscope.app.AppContainer
import fr.hydroscope.app.BuildConfig
import fr.hydroscope.app.ui.LocalAppContainer
import fr.hydroscope.app.ui.ScreenScaffold
import fr.hydroscope.app.util.Contact
import fr.hydroscope.core.common.FrenchDates
import fr.hydroscope.core.common.FrenchFormat
import fr.hydroscope.core.common.Zones
import fr.hydroscope.core.data.UserPreferences
import fr.hydroscope.core.designsystem.HydroCard
import fr.hydroscope.core.designsystem.Palette
import fr.hydroscope.core.designsystem.Spacing
import fr.hydroscope.core.designsystem.StateColor
import fr.hydroscope.core.designsystem.StatePill
import fr.hydroscope.core.model.DataSources
import fr.hydroscope.core.model.ReadingMode
import fr.hydroscope.core.model.ThemePreference
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant

// ---------------------------------------------------------------------------------------------
// Écran « bientôt disponible » : honnête sur l'état réel, sans fausse fonctionnalité.
// ---------------------------------------------------------------------------------------------

@Composable
fun ComingSoonScreen(title: String, message: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
    ScreenScaffold(title = title) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(Spacing.xl),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            StatePill("En développement", StateColor(Palette.Sable, Palette.Encre), null)
            Spacer(Modifier.height(Spacing.lg))
            Text(message, style = MaterialTheme.typography.bodyLarge)
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(Spacing.lg))
                Button(onClick = onAction) { Text(actionLabel) }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Explorer : recherche, niveau de lecture, Premium, aide et contact, réglages.
// ---------------------------------------------------------------------------------------------

@Composable
fun ExploreScreen(
    readingMode: ReadingMode,
    onToggleReadingMode: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSources: () -> Unit,
    onOpenAbout: () -> Unit,
    onSearch: () -> Unit,
    onOpenPremium: () -> Unit = {},
    onOpenGuide: () -> Unit = {},
) {
    val context = LocalContext.current
    ScreenScaffold(title = "Explorer") { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(vertical = Spacing.sm),
        ) {
            item { NavRow(Icons.Outlined.Search, "Rechercher une station", "Rivière, commune, département ou code", onSearch) }
            item {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = Spacing.touchTarget)
                        .clickable(role = Role.Switch, onClick = onToggleReadingMode)
                        .padding(horizontal = Spacing.lg, vertical = Spacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Mode expert", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Affiche percentiles, quantiles, statuts et qualifications des données, méthodes de calcul.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = readingMode == ReadingMode.EXPERT, onCheckedChange = null)
                }
            }
            item { HorizontalDivider() }
            item { NavRow(Icons.Outlined.WorkspacePremium, "HydroScope Premium", "Historiques longs, statistiques avancées, export", onOpenPremium) }
            item { HorizontalDivider() }
            item { SectionTitle("Aide et contact") }
            item { NavRow(Icons.Outlined.School, "Découvrir HydroScope", "La présentation en trois écrans", onOpenGuide) }
            item { NavRow(Icons.Outlined.Email, "Nous contacter", "Une question, une idée, un problème ? ${Contact.EMAIL}") { Contact.openMail(context) } }
            item { NavRow(Icons.Outlined.StarRate, "Noter HydroScope", "Votre avis sur Google Play aide l'application à se faire connaître") { fr.hydroscope.app.review.ReviewPrompt.openStorePage(context) } }
            item { HorizontalDivider() }
            item { SectionTitle("Application") }
            item { NavRow(Icons.Outlined.Settings, "Réglages", "Abonnement, affichage, apparence, données locales", onOpenSettings) }
            item { NavRow(Icons.Outlined.Source, "Sources et licences", "Producteurs des données, conditions de réutilisation", onOpenSources) }
            item { NavRow(Icons.Outlined.Info, "À propos", "Version, confidentialité, avertissements", onOpenAbout) }
            item {
                Text(
                    "Données publiques officielles : Hub'Eau (OFB, BRGM), Vigicrues, VigiEau, IGN. Version ${BuildConfig.VERSION_NAME}.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.md),
                )
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = Spacing.lg, top = Spacing.lg, bottom = Spacing.xs),
    )
}

@Composable
private fun NavRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = Spacing.touchTarget)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(Spacing.lg))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null)
    }
}

// ---------------------------------------------------------------------------------------------
// Réglages
// ---------------------------------------------------------------------------------------------

data class ReferentialState(
    val count: Int? = null,
    val lastSuccess: Instant? = null,
    val lastError: String? = null,
    val syncing: Boolean = false,
    val progress: Pair<Int, Int?>? = null,
)

class SettingsViewModel(private val c: AppContainer) : ViewModel() {
    private val _ref = MutableStateFlow(ReferentialState())
    val referential: StateFlow<ReferentialState> = _ref

    init {
        viewModelScope.launch {
            c.stations.observeSync().collect { s ->
                _ref.update {
                    it.copy(
                        count = c.stations.count(),
                        lastSuccess = s?.lastSuccessEpochSec?.let { e -> Instant.ofEpochSecond(e) },
                        lastError = s?.lastError,
                    )
                }
            }
        }
    }

    fun syncNow() {
        if (_ref.value.syncing) return
        viewModelScope.launch {
            _ref.update { it.copy(syncing = true, progress = null) }
            c.stations.syncReferential(force = true) { loaded, total -> _ref.update { s -> s.copy(progress = loaded to total) } }
            _ref.update { it.copy(syncing = false, progress = null, count = c.stations.count()) }
        }
    }
}

@Composable
fun SettingsScreen(onBack: () -> Unit, onOpenPremium: () -> Unit = {}, onManageActive: () -> Unit = {}) {
    val container = LocalAppContainer.current
    val vm: SettingsViewModel = viewModel { SettingsViewModel(container) }
    val prefs by container.preferences.preferences.collectAsStateWithLifecycle(initialValue = UserPreferences())
    val ref by vm.referential.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    ScreenScaffold(title = "Réglages", onBack = onBack) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            fr.hydroscope.app.feature.premium.SubscriptionStatusCard(onOpenPremium = onOpenPremium, onManageActive = onManageActive)
            LanguageCard(container.look)
            HydroCard {
                Text("Niveau de lecture", style = MaterialTheme.typography.titleMedium)
                Column(Modifier.selectableGroup()) {
                    ChoiceRow("Grand public", "Phrases simples, l'essentiel d'abord.", prefs.readingMode == ReadingMode.PUBLIC) {
                        scope.launch { container.preferences.setReadingMode(ReadingMode.PUBLIC) }
                    }
                    ChoiceRow("Expert", "Percentiles, quantiles, statuts, qualifications et méthodes.", prefs.readingMode == ReadingMode.EXPERT) {
                        scope.launch { container.preferences.setReadingMode(ReadingMode.EXPERT) }
                    }
                }
            }
            HydroCard {
                Text("Thème", style = MaterialTheme.typography.titleMedium)
                Column(Modifier.selectableGroup()) {
                    ChoiceRow("Selon le système", null, prefs.theme == ThemePreference.SYSTEM) { scope.launch { container.preferences.setTheme(ThemePreference.SYSTEM) } }
                    ChoiceRow("Clair", null, prefs.theme == ThemePreference.LIGHT) { scope.launch { container.preferences.setTheme(ThemePreference.LIGHT) } }
                    ChoiceRow("Sombre", null, prefs.theme == ThemePreference.DARK) { scope.launch { container.preferences.setTheme(ThemePreference.DARK) } }
                }
            }
            AppearanceCard(container.look)
            MorningSummaryCard()
            HydroCard {
                Text("Référentiel des stations", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    ref.count?.let { "${FrenchFormat.number(it.toDouble(), 0)} stations enregistrées sur cet appareil." } ?: "…",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    ref.lastSuccess?.let { "Dernière mise à jour ${FrenchDates.relative(it, Instant.now(), Zones.PARIS)}." }
                        ?: "Jamais mis à jour.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (ref.lastError != null && !ref.syncing) {
                    Text("Dernière tentative en échec : ${ref.lastError}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
                Text(
                    "Mise à jour automatique chaque semaine sur réseau non limité. Une station retirée par le producteur reste consultable.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(Spacing.sm))
                if (ref.syncing) {
                    val p = ref.progress
                    if (p?.second != null && p.second!! > 0) {
                        LinearProgressIndicator(progress = { (p.first.toFloat() / p.second!!).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                    } else {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                } else {
                    OutlinedButton(onClick = vm::syncNow) { Text("Mettre à jour maintenant") }
                }
            }
            HydroCard {
                Text("Vos données", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Aucun compte, aucune publicité, aucun traceur. Vos favoris et réglages restent sur cet appareil. " +
                        "HydroScope n'utilise pas votre position.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun LanguageCard(look: fr.hydroscope.app.AppLook) {
    val current by look.language.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    HydroCard {
        Text("Langue / Language", style = MaterialTheme.typography.titleMedium)
        Column(Modifier.selectableGroup()) {
            fr.hydroscope.core.model.i18n.AppLanguage.entries.forEach { lang ->
                ChoiceRow("${lang.flag}  ${lang.label}", null, current == lang) {
                    if (lang != current) {
                        look.setLanguage(lang)
                        // Redémarrage : tous les textes (écrans, notifications, widget) passent dans la nouvelle langue.
                        fr.hydroscope.app.util.AppRestart.restart(context)
                    }
                }
            }
        }
        Text(
            "L'application redémarre pour changer de langue. / The app restarts to change language.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ChoiceRow(label: String, description: String?, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = Spacing.touchTarget)
            .selectable(selected = selected, onClick = onSelect, role = Role.RadioButton)
            .padding(vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(Spacing.md))
        Column {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (description != null) Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Sources et licences
// ---------------------------------------------------------------------------------------------

@Composable
fun SourcesScreen(onBack: () -> Unit) {
    val uri = LocalUriHandler.current
    ScreenScaffold(title = "Sources et licences", onBack = onBack) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Text(
                "HydroScope affiche uniquement des données publiques officielles. Il n'invente aucune mesure : une donnée absente est signalée comme telle.",
                style = MaterialTheme.typography.bodyMedium,
            )
            DataSources.all.forEach { s ->
                HydroCard {
                    Text(s.name, style = MaterialTheme.typography.titleMedium)
                    Text(s.producer, style = MaterialTheme.typography.bodyMedium)
                    Text("Licence : ${s.license}", style = MaterialTheme.typography.bodySmall)
                    Text("Mention : ${s.attribution}", style = MaterialTheme.typography.bodySmall)
                    Row {
                        TextButton(onClick = { runCatching { uri.openUri(s.url) } }) { Text("Site") }
                        TextButton(onClick = { runCatching { uri.openUri(s.documentationUrl) } }) { Text("Documentation") }
                    }
                }
            }
            HydroCard {
                Text("Statut des données", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Les mesures récentes sont généralement « brutes » : transmises automatiquement, elles peuvent être corrigées ou invalidées ensuite par le producteur. " +
                        "Les débits journaliers historiques sont le plus souvent validés. Le mode expert indique le statut et la qualification de chaque valeur.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            HydroCard {
                Text("Indicateurs HydroScope", style = MaterialTheme.typography.titleMedium)
                Text(
                    "La situation saisonnière et les tendances sont calculées par HydroScope à partir des données ci-dessus. " +
                        "Ce ne sont ni des vigilances ni des prévisions officielles.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            HydroCard {
                Text("Logiciels et polices", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Police Raleway (SIL Open Font License 1.1). Bibliothèques Android Jetpack, OkHttp et kotlinx (licence Apache 2.0).",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// À propos
// ---------------------------------------------------------------------------------------------

@Composable
fun AboutScreen(onBack: () -> Unit, onOpenLegal: (String) -> Unit = {}) {
    ScreenScaffold(title = "À propos", onBack = onBack) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Text("HydroScope", style = MaterialTheme.typography.headlineMedium)
            Text("Observer, comprendre, anticiper.", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            Text("Version ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodySmall)
            ContactCard()
            HydroCard {
                Text("Ce n'est pas un service officiel", style = MaterialTheme.typography.titleMedium)
                Text(
                    "HydroScope est une application indépendante. Elle n'est affiliée ni à Vigicrues, ni à Météo-France, ni à l'Office français de la biodiversité, ni au BRGM, ni à aucun service de l'État. " +
                        "Elle ne remplace pas les dispositifs officiels de vigilance et d'alerte. En cas de crue, suivez les consignes des autorités.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            HydroCard {
                Text("Confidentialité", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Pas de compte, pas de publicité, pas de traceur publicitaire, pas d'accès à votre position. " +
                        "L'application interroge directement les services publics de données : ceux-ci voient votre adresse IP comme pour tout site web.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Row {
                    TextButton(onClick = { onOpenLegal("confidentialite") }) { Text("Politique de confidentialité") }
                    TextButton(onClick = { onOpenLegal("conditions") }) { Text("Conditions") }
                }
            }
        }
    }
}

@Composable
private fun AppearanceCard(lookStore: fr.hydroscope.app.AppLook) {
    val look by lookStore.look.collectAsStateWithLifecycle()
    val dynamicAvailable = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S
    HydroCard {
        Text("Apparence", style = MaterialTheme.typography.titleMedium)
        SwitchRow(
            "Couleurs du fond d'écran",
            if (dynamicAvailable) "Reprend les teintes de votre fond d'écran (Android 12 et plus). Les couleurs de vigilance et de situation ne changent pas."
            else "Nécessite Android 12 ou plus.",
            checked = look.dynamicColor && dynamicAvailable,
            enabled = dynamicAvailable,
        ) { lookStore.setDynamicColor(it) }
        SwitchRow(
            "Animations",
            "Courbes qui se dessinent, transitions entre écrans, valeurs qui défilent. Coupées automatiquement si Android les a désactivées.",
            checked = look.animations,
        ) { lookStore.setAnimations(it) }
    }
}

/** Résumé du matin : désactivé par défaut ; l'activer demande l'autorisation des notifications. */
@Composable
private fun MorningSummaryCard() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var enabled by remember { mutableStateOf(fr.hydroscope.app.alerts.MorningSummaryWorker.isEnabled(ctx)) }
    var allowed by remember { mutableStateOf(fr.hydroscope.app.alerts.Notifier.allowed(ctx)) }
    val permission = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { allowed = fr.hydroscope.app.alerts.Notifier.allowed(ctx) }
    HydroCard {
        Text("Notifications", style = MaterialTheme.typography.titleMedium)
        SwitchRow(
            "Résumé du matin",
            "Vers 7 h 30, une notification avec la dernière mesure de vos stations favorites et la vigilance crues en cours. " +
                "Android peut la décaler de quelques minutes.",
            checked = enabled,
        ) { on ->
            enabled = on
            fr.hydroscope.app.alerts.MorningSummaryWorker.setEnabled(ctx, on)
            if (on && !allowed && android.os.Build.VERSION.SDK_INT >= 33) {
                permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (enabled && !allowed) {
            Text(
                "Les notifications sont désactivées pour HydroScope : le résumé ne peut pas s'afficher. Autorisez-les dans les réglages d'Android.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
private fun SwitchRow(title: String, detail: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(value = checked, enabled = enabled, role = androidx.compose.ui.semantics.Role.Switch, onValueChange = onChange)
            .padding(vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(Spacing.md))
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

/** Contact de l'éditeur : ouvre la messagerie du téléphone, message prêt à écrire. */
@Composable
fun ContactCard() {
    val context = LocalContext.current
    HydroCard {
        Text("Nous contacter", style = MaterialTheme.typography.titleMedium)
        Text(
            "Une question, une idée, une erreur dans les données ou un problème dans l'application ? Écrivez-nous, chaque message est lu.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(Contact.EMAIL, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = Spacing.xs))
        Text(
            "La version de l'application et le modèle du téléphone sont ajoutés en bas du message : vous pouvez les retirer avant l'envoi.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Spacing.xs),
        )
        Row(Modifier.padding(top = Spacing.xs)) {
            Button(onClick = { Contact.openMail(context) }) { Text("Écrire un e-mail") }
            Spacer(Modifier.width(Spacing.sm))
            TextButton(onClick = { Contact.copyAddress(context) }) { Text("Copier l'adresse") }
        }
    }
}
