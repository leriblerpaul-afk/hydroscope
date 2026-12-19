package fr.hydroscope.app.feature.explore

import fr.hydroscope.core.model.i18n.tr
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
            StatePill(tr("En développement", "In development"), StateColor(Palette.Sable, Palette.Encre), null)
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
    ScreenScaffold(title = tr("Explorer", "Explore")) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(vertical = Spacing.sm),
        ) {
            item { NavRow(Icons.Outlined.Search, tr("Rechercher une station", "Search for a station"), tr("Rivière, commune, département ou code", "River, town, département or code"), onSearch) }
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
                        Text(tr("Mode expert", "Expert mode"), style = MaterialTheme.typography.titleSmall)
                        Text(
                            tr("Affiche percentiles, quantiles, statuts et qualifications des données, méthodes de calcul.", "Shows percentiles, quantiles, data statuses and qualifications, calculation methods."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = readingMode == ReadingMode.EXPERT, onCheckedChange = null)
                }
            }
            item { HorizontalDivider() }
            item { NavRow(Icons.Outlined.WorkspacePremium, "HydroScope Premium", tr("Historiques longs, statistiques avancées, export", "Long histories, advanced statistics, export"), onOpenPremium) }
            item { HorizontalDivider() }
            item { SectionTitle(tr("Aide et contact", "Help and contact")) }
            item { NavRow(Icons.Outlined.School, tr("Découvrir HydroScope", "Discover HydroScope"), tr("La présentation en trois écrans", "The three-screen introduction"), onOpenGuide) }
            item { NavRow(Icons.Outlined.Email, tr("Nous contacter", "Contact us"), tr("Une question, une idée, un problème ? {0}", "A question, an idea, a problem? {0}", Contact.EMAIL)) { Contact.openMail(context) } }
            item { NavRow(Icons.Outlined.StarRate, tr("Noter HydroScope", "Rate HydroScope"), tr("Votre avis sur Google Play aide l'application à se faire connaître", "Your review on Google Play helps the app get known")) { fr.hydroscope.app.review.ReviewPrompt.openStorePage(context) } }
            item { HorizontalDivider() }
            item { SectionTitle(tr("Application", "App")) }
            item { NavRow(Icons.Outlined.Settings, tr("Réglages", "Settings"), tr("Abonnement, affichage, apparence, données locales", "Subscription, display, appearance, local data"), onOpenSettings) }
            item { NavRow(Icons.Outlined.Source, tr("Sources et licences", "Sources and licences"), tr("Producteurs des données, conditions de réutilisation", "Data producers, reuse conditions"), onOpenSources) }
            item { NavRow(Icons.Outlined.Info, tr("À propos", "About"), tr("Version, confidentialité, avertissements", "Version, privacy, disclaimers"), onOpenAbout) }
            item {
                Text(
                    tr("Données publiques officielles : Hub'Eau (OFB, BRGM), Vigicrues, VigiEau, IGN. Version {0}.", "Official public data: Hub'Eau (OFB, BRGM), Vigicrues, VigiEau, IGN. Version {0}.", BuildConfig.VERSION_NAME),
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

    ScreenScaffold(title = tr("Réglages", "Settings"), onBack = onBack) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            fr.hydroscope.app.feature.premium.SubscriptionStatusCard(onOpenPremium = onOpenPremium, onManageActive = onManageActive)
            LanguageCard(container.look)
            HydroCard {
                Text(tr("Niveau de lecture", "Reading level"), style = MaterialTheme.typography.titleMedium)
                Column(Modifier.selectableGroup()) {
                    ChoiceRow(tr("Grand public", "General public"), tr("Phrases simples, l'essentiel d'abord.", "Simple sentences, the essentials first."), prefs.readingMode == ReadingMode.PUBLIC) {
                        scope.launch { container.preferences.setReadingMode(ReadingMode.PUBLIC) }
                    }
                    ChoiceRow(tr("Expert", "Expert"), tr("Percentiles, quantiles, statuts, qualifications et méthodes.", "Percentiles, quantiles, statuses, qualifications and methods."), prefs.readingMode == ReadingMode.EXPERT) {
                        scope.launch { container.preferences.setReadingMode(ReadingMode.EXPERT) }
                    }
                }
            }
            HydroCard {
                Text(tr("Thème", "Theme"), style = MaterialTheme.typography.titleMedium)
                Column(Modifier.selectableGroup()) {
                    ChoiceRow(tr("Selon le système", "Follow system"), null, prefs.theme == ThemePreference.SYSTEM) { scope.launch { container.preferences.setTheme(ThemePreference.SYSTEM) } }
                    ChoiceRow(tr("Clair", "Light"), null, prefs.theme == ThemePreference.LIGHT) { scope.launch { container.preferences.setTheme(ThemePreference.LIGHT) } }
                    ChoiceRow(tr("Sombre", "Dark"), null, prefs.theme == ThemePreference.DARK) { scope.launch { container.preferences.setTheme(ThemePreference.DARK) } }
                }
            }
            AppearanceCard(container.look)
            MorningSummaryCard()
            fr.hydroscope.app.feature.alerts.BackgroundCard(showHistory = false)
            HydroCard {
                Text(tr("Référentiel des stations", "Station directory"), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    ref.count?.let { tr("{0} stations enregistrées sur cet appareil.", "{0} stations stored on this device.", (FrenchFormat.number(it.toDouble(), 0))) } ?: "…",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    ref.lastSuccess?.let { tr("Dernière mise à jour {0}.", "Last updated {0}.", (FrenchDates.relative(it, Instant.now(), Zones.PARIS))) }
                        ?: tr("Jamais mis à jour.", "Never updated."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (ref.lastError != null && !ref.syncing) {
                    Text(tr("Dernière tentative en échec : {0}", "Last attempt failed: {0}", ref.lastError), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
                Text(
                    tr("Mise à jour automatique chaque semaine sur réseau non limité. Une station retirée par le producteur reste consultable.", "Updated automatically every week on an unmetered network. A station withdrawn by the producer remains viewable."),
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
                    OutlinedButton(onClick = vm::syncNow) { Text(tr("Mettre à jour maintenant", "Update now")) }
                }
            }
            HydroCard {
                Text(tr("Vos données", "Your data"), style = MaterialTheme.typography.titleMedium)
                Text(
                    tr("Aucun compte, aucune publicité, aucun traceur. Vos favoris et réglages restent sur cet appareil. ", "No account, no ads, no trackers. Your favourites and settings stay on this device. ") +
                        tr("HydroScope n'utilise pas votre position.", "HydroScope does not use your location."),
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
    var menuOpen by remember { mutableStateOf(false) }
    // Langue choisie dans la liste, en attente de confirmation (évite un changement par erreur).
    var pending by remember { mutableStateOf<fr.hydroscope.core.model.i18n.AppLanguage?>(null) }
    HydroCard {
        Text(tr("Langue", "Language"), style = MaterialTheme.typography.titleMedium)
        Box {
            OutlinedButton(onClick = { menuOpen = true }, modifier = Modifier.fillMaxWidth()) {
                Text("${current.flag}  ${current.label}", modifier = Modifier.weight(1f))
                Text("▾")
            }
            androidx.compose.material3.DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                fr.hydroscope.core.model.i18n.AppLanguage.entries.forEach { lang ->
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text("${lang.flag}  ${lang.label}" + if (lang == current) "  ✓" else "") },
                        onClick = {
                            menuOpen = false
                            if (lang != current) pending = lang
                        },
                    )
                }
            }
        }
        Text(
            tr("L'application redémarre pour changer de langue.", "The app restarts to change language."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    pending?.let { lang ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("${lang.flag}  ${lang.label}") },
            text = { Text(tr("Passer l'application en {0} ? Elle va redémarrer.", "Switch the app to {0}? It will restart.", lang.label)) },
            confirmButton = {
                TextButton(onClick = {
                    pending = null
                    look.setLanguage(lang)
                    // Redémarrage : tous les textes (écrans, notifications, widget) passent dans la nouvelle langue.
                    fr.hydroscope.app.util.AppRestart.restart(context)
                }) { Text(tr("Confirmer", "Confirm")) }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text(tr("Annuler", "Cancel")) } },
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
    ScreenScaffold(title = tr("Sources et licences", "Sources and licences"), onBack = onBack) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Text(
                tr("HydroScope affiche uniquement des données publiques officielles. Il n'invente aucune mesure : une donnée absente est signalée comme telle.", "HydroScope only displays official public data. It never invents a measurement: missing data is shown as missing."),
                style = MaterialTheme.typography.bodyMedium,
            )
            DataSources.all.forEach { s ->
                HydroCard {
                    Text(s.name, style = MaterialTheme.typography.titleMedium)
                    Text(s.producer, style = MaterialTheme.typography.bodyMedium)
                    Text(tr("Licence : {0}", "Licence: {0}", s.license), style = MaterialTheme.typography.bodySmall)
                    Text(tr("Mention : {0}", "Credit: {0}", s.attribution), style = MaterialTheme.typography.bodySmall)
                    Row {
                        TextButton(onClick = { runCatching { uri.openUri(s.url) } }) { Text(tr("Site", "Website")) }
                        TextButton(onClick = { runCatching { uri.openUri(s.documentationUrl) } }) { Text(tr("Documentation", "Documentation")) }
                    }
                }
            }
            HydroCard {
                Text(tr("Statut des données", "Data status"), style = MaterialTheme.typography.titleMedium)
                Text(
                    tr("Les mesures récentes sont généralement « brutes » : transmises automatiquement, elles peuvent être corrigées ou invalidées ensuite par le producteur. ", "Recent measurements are usually “raw”: sent automatically, they may later be corrected or invalidated by the producer. ") +
                        tr("Les débits journaliers historiques sont le plus souvent validés. Le mode expert indique le statut et la qualification de chaque valeur.", "Historical daily flows are usually validated. Expert mode shows the status and qualification of each value."),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            HydroCard {
                Text(tr("Indicateurs HydroScope", "HydroScope indicators"), style = MaterialTheme.typography.titleMedium)
                Text(
                    tr("La situation saisonnière et les tendances sont calculées par HydroScope à partir des données ci-dessus. ", "The seasonal situation and trends are calculated by HydroScope from the data above. ") +
                        tr("Ce ne sont ni des vigilances ni des prévisions officielles.", "They are neither official warnings nor official forecasts."),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            HydroCard {
                Text(tr("Logiciels et polices", "Software and fonts"), style = MaterialTheme.typography.titleMedium)
                Text(
                    tr("Police Raleway (SIL Open Font License 1.1). Bibliothèques Android Jetpack, OkHttp et kotlinx (licence Apache 2.0).", "Raleway font (SIL Open Font License 1.1). Android Jetpack, OkHttp and kotlinx libraries (Apache 2.0 licence)."),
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
    ScreenScaffold(title = tr("À propos", "About"), onBack = onBack) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Text("HydroScope", style = MaterialTheme.typography.headlineMedium)
            Text(tr("Observer, comprendre, anticiper.", "Observe, understand, anticipate."), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            Text(tr("Version {0}", "Version {0}", BuildConfig.VERSION_NAME), style = MaterialTheme.typography.bodySmall)
            ContactCard()
            HydroCard {
                Text(tr("Ce n'est pas un service officiel", "This is not an official service"), style = MaterialTheme.typography.titleMedium)
                Text(
                    tr("HydroScope est une application indépendante. Elle n'est affiliée ni à Vigicrues, ni à Météo-France, ni à l'Office français de la biodiversité, ni au BRGM, ni à aucun service de l'État. ", "HydroScope is an independent app. It is not affiliated with Vigicrues, Météo-France, the French Biodiversity Agency (OFB), BRGM or any French government service. ") +
                        tr("Elle ne remplace pas les dispositifs officiels de vigilance et d'alerte. En cas de crue, suivez les consignes des autorités.", "It does not replace official warning and alert systems. In case of flooding, follow the authorities' instructions."),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            HydroCard {
                Text(tr("Confidentialité", "Privacy"), style = MaterialTheme.typography.titleMedium)
                Text(
                    tr("Pas de compte, pas de publicité, pas de traceur publicitaire, pas d'accès à votre position. ", "No account, no ads, no advertising trackers, no access to your location. ") +
                        tr("L'application interroge directement les services publics de données : ceux-ci voient votre adresse IP comme pour tout site web.", "The app queries the public data services directly: they see your IP address as with any website."),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Row {
                    TextButton(onClick = { onOpenLegal("confidentialite") }) { Text(tr("Politique de confidentialité", "Privacy policy")) }
                    TextButton(onClick = { onOpenLegal("conditions") }) { Text(tr("Conditions", "Terms")) }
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
        Text(tr("Apparence", "Appearance"), style = MaterialTheme.typography.titleMedium)
        SwitchRow(
            tr("Couleurs du fond d'écran", "Wallpaper colours"),
            if (dynamicAvailable) tr("Reprend les teintes de votre fond d'écran (Android 12 et plus). Les couleurs de vigilance et de situation ne changent pas.", "Uses the tones of your wallpaper (Android 12 and later). Warning and situation colours do not change.")
            else tr("Nécessite Android 12 ou plus.", "Requires Android 12 or later."),
            checked = look.dynamicColor && dynamicAvailable,
            enabled = dynamicAvailable,
        ) { lookStore.setDynamicColor(it) }
        SwitchRow(
            tr("Animations", "Animations"),
            tr("Courbes qui se dessinent, transitions entre écrans, valeurs qui défilent. Coupées automatiquement si Android les a désactivées.", "Curves that draw themselves, screen transitions, scrolling values. Turned off automatically if Android has disabled them."),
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
        Text(tr("Notifications", "Notifications"), style = MaterialTheme.typography.titleMedium)
        SwitchRow(
            tr("Résumé du matin", "Morning summary"),
            tr("Vers 7 h 30, une notification avec la dernière mesure de vos stations favorites et la vigilance crues en cours. ", "Around 7:30 am, a notification with the latest reading of your favourite stations and any flood warning in progress. ") +
                tr("Android peut la décaler de quelques minutes.", "Android may delay it by a few minutes."),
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
                tr("Les notifications sont désactivées pour HydroScope : le résumé ne peut pas s'afficher. Autorisez-les dans les réglages d'Android.", "Notifications are turned off for HydroScope: the summary cannot be shown. Allow them in Android settings."),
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
        Text(tr("Nous contacter", "Contact us"), style = MaterialTheme.typography.titleMedium)
        Text(
            tr("Une question, une idée, une erreur dans les données ou un problème dans l'application ? Écrivez-nous, chaque message est lu.", "A question, an idea, an error in the data or a problem in the app? Write to us, every message is read."),
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(Contact.EMAIL, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = Spacing.xs))
        Text(
            tr("La version de l'application et le modèle du téléphone sont ajoutés en bas du message : vous pouvez les retirer avant l'envoi.", "The app version and phone model are added at the bottom of the message: you can remove them before sending."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Spacing.xs),
        )
        Row(Modifier.padding(top = Spacing.xs)) {
            Button(onClick = { Contact.openMail(context) }) { Text(tr("Écrire un e-mail", "Write an e-mail")) }
            Spacer(Modifier.width(Spacing.sm))
            TextButton(onClick = { Contact.copyAddress(context) }) { Text(tr("Copier l'adresse", "Copy the address")) }
        }
    }
}
