package fr.hydroscope.app.ui

import fr.hydroscope.core.model.i18n.tr
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import fr.hydroscope.app.AppContainer
import fr.hydroscope.core.designsystem.LocalMotion
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import fr.hydroscope.app.feature.alerts.AlertsScreen
import fr.hydroscope.app.feature.env.OndeScreen
import fr.hydroscope.app.feature.env.TemperatureScreen
import fr.hydroscope.app.feature.explore.AboutScreen
import fr.hydroscope.app.feature.explore.ComingSoonScreen
import fr.hydroscope.app.feature.explore.ExploreScreen
import fr.hydroscope.app.feature.explore.SettingsScreen
import fr.hydroscope.app.feature.explore.SourcesScreen
import fr.hydroscope.app.feature.home.HomeScreen
import fr.hydroscope.app.feature.map.MapScreen
import fr.hydroscope.app.feature.nappes.PiezoScreen
import fr.hydroscope.app.feature.search.SearchScreen
import fr.hydroscope.app.feature.station.StationScreen
import fr.hydroscope.core.data.UserPreferences
import fr.hydroscope.core.designsystem.HydroScopeTheme
import fr.hydroscope.core.model.ReadingMode
import fr.hydroscope.core.model.ThemePreference
import kotlinx.coroutines.launch

val LocalAppContainer = staticCompositionLocalOf<AppContainer> { error("AppContainer absent") }

private data class TopLevel(val route: Any, val label: String, val icon: ImageVector)

private val topLevels = listOf(
    TopLevel(HomeRoute, tr("Accueil", "Home"), Icons.Outlined.Home),
    TopLevel(MapRoute, tr("Carte", "Map"), Icons.Outlined.Map),
    TopLevel(AlertsRoute, tr("Alertes", "Alerts"), Icons.Outlined.NotificationsNone),
    TopLevel(ExploreRoute, tr("Explorer", "Explore"), Icons.Outlined.Explore),
)

@Composable
fun HydroScopeRoot(container: AppContainer, openStation: String? = null, onStationOpened: () -> Unit = {}) {
    val prefs by container.preferences.preferences.collectAsStateWithLifecycle(initialValue = UserPreferences())
    val dark = when (prefs.theme) {
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
        ThemePreference.LIGHT -> false
        ThemePreference.DARK -> true
    }
    val scope = rememberCoroutineScope()
    val look by container.look.look.collectAsStateWithLifecycle()
    // Animations : réglage de l'utilisateur, coupées si Android les a désactivées.
    val motion = look.animations && remember { container.look.systemAnimationsOn() }
    // Présentation au premier lancement (pas si l'appli s'ouvre sur une fiche depuis une alerte ou le widget).
    val context = androidx.compose.ui.platform.LocalContext.current
    var onboarding by rememberSaveable { mutableStateOf(openStation == null && fr.hydroscope.app.feature.onboarding.Onboarding.shouldShow(context)) }
    var searchAfterOnboarding by remember { mutableStateOf(false) }
    // Nouveautés : après chaque mise à jour (pas à la première installation).
    var whatsNew by rememberSaveable {
        mutableStateOf(fr.hydroscope.app.feature.whatsnew.WhatsNew.shouldShow(context, freshInstall = onboarding))
    }
    // Mise à jour : proposer une fois la langue du téléphone (avant les Nouveautés, qui suivront dans la langue choisie).
    var languageOffer by remember { mutableStateOf(container.look.languageOffer) }
    CompositionLocalProvider(LocalAppContainer provides container) {
        HydroScopeTheme(darkTheme = dark, dynamicColor = look.dynamicColor, motion = motion) {
            if (onboarding) {
                fr.hydroscope.app.feature.onboarding.OnboardingScreen { search ->
                    fr.hydroscope.app.feature.onboarding.Onboarding.markDone(context)
                    searchAfterOnboarding = search
                    onboarding = false
                }
            } else AppNavigation(
                openSearch = searchAfterOnboarding,
                openStation = openStation,
                onStationOpened = onStationOpened,
                readingMode = prefs.readingMode,
                onToggleReadingMode = {
                    scope.launch {
                        container.preferences.setReadingMode(if (prefs.readingMode == ReadingMode.PUBLIC) ReadingMode.EXPERT else ReadingMode.PUBLIC)
                    }
                },
            )
            languageOffer?.takeIf { !onboarding }?.let { offered ->
                fr.hydroscope.app.feature.language.LanguageOfferDialog(
                    lang = offered,
                    onAccept = {
                        container.look.dismissLanguageOffer()
                        container.look.setLanguage(offered)
                        fr.hydroscope.app.util.AppRestart.restart(context)
                    },
                    onDecline = {
                        container.look.dismissLanguageOffer()
                        languageOffer = null
                    },
                )
            }
            if (!onboarding && whatsNew && languageOffer == null) {
                fr.hydroscope.app.feature.whatsnew.WhatsNew.notesForCurrent()?.let { notes ->
                    fr.hydroscope.app.feature.whatsnew.WhatsNewDialog(notes) {
                        fr.hydroscope.app.feature.whatsnew.WhatsNew.markSeen(context)
                        whatsNew = false
                    }
                }
            }
        }
    }
}

@Composable
private fun AppNavigation(openSearch: Boolean = false, openStation: String?, onStationOpened: () -> Unit, readingMode: ReadingMode, onToggleReadingMode: () -> Unit) {
    val nav = rememberNavController()
    LaunchedEffect(Unit) { if (openSearch) nav.navigate(SearchRoute()) }
    LaunchedEffect(openStation) {
        if (openStation != null) {
            nav.navigate(StationRoute(openStation)) { launchSingleTop = true }
            onStationOpened()
        }
    }
    // Propositions Premium (limite atteinte) : une seule boîte de dialogue, toujours fermable.
    val container = LocalAppContainer.current
    var prompt by remember { mutableStateOf<fr.hydroscope.app.premium.LimitPrompt?>(null) }
    LaunchedEffect(Unit) { container.premium.prompts.collect { prompt = it } }
    prompt?.let { p ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { prompt = null },
            title = { Text(p.title) },
            text = { Text(p.message) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { prompt = null; nav.navigate(PremiumRoute) }) { Text(tr("Découvrir Premium", "Discover Premium")) }
            },
            dismissButton = {
                androidx.compose.foundation.layout.Row {
                    if (p == fr.hydroscope.app.premium.LimitPrompt.FAVORITES || p == fr.hydroscope.app.premium.LimitPrompt.ALERTS) {
                        androidx.compose.material3.TextButton(onClick = { prompt = null; nav.navigate(ManageActiveRoute) }) {
                            Text(if (p == fr.hydroscope.app.premium.LimitPrompt.FAVORITES) tr("Gérer mes favoris", "Manage my favourites") else tr("Gérer mes alertes", "Manage my alerts"))
                        }
                    }
                    androidx.compose.material3.TextButton(onClick = { prompt = null }) { Text(tr("Fermer", "Close")) }
                }
            },
        )
    }
    val backStack by nav.currentBackStackEntryAsState()
    val destination = backStack?.destination
    // Onglet dans lequel on se trouve, même quand une fiche est ouverte par-dessus.
    var currentTab by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(destination) {
        val i = topLevels.indexOfFirst { t -> destination?.hierarchy?.any { it.hasRoute(t.route::class) } == true }
        if (i >= 0) currentTab = i
    }
    // Avis Google Play : proposé (rarement) au retour à l'accueil après la consultation d'une fiche.
    val activity = androidx.compose.ui.platform.LocalContext.current as? android.app.Activity
    var previousWasStation by remember { mutableStateOf(false) }
    LaunchedEffect(destination) {
        val isStation = destination?.hasRoute(StationRoute::class) == true
        if (destination?.hasRoute(HomeRoute::class) == true && previousWasStation && activity != null) {
            fr.hydroscope.app.review.ReviewPrompt.maybeAsk(activity)
        }
        previousWasStation = isStation
    }
    val onboardingOpen = destination?.hasRoute(OnboardingRoute::class) == true
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (!onboardingOpen) androidx.compose.foundation.layout.Column {
            OfflineBanner()
            NavigationBar {
                topLevels.forEachIndexed { index, item ->
                    NavigationBarItem(
                        selected = index == currentTab,
                        onClick = {
                            if (index == currentTab) {
                                // Nouvel appui sur l'onglet en cours : retour à son écran principal
                                // (fiches ouvertes refermées), comme le demandait Paul le 11/12/2026.
                                if (!nav.popBackStack(item.route, inclusive = false)) {
                                    nav.navigate(item.route) {
                                        popUpTo(nav.graph.findStartDestination().id)
                                        launchSingleTop = true
                                    }
                                }
                            } else {
                                currentTab = index
                                nav.navigate(item.route) {
                                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        },
                        icon = { Icon(item.icon, contentDescription = null) },
                        label = { Text(item.label) },
                    )
                }
            }
            }
        },
    ) { padding ->
        val motion = LocalMotion.current
        NavHost(
            nav, startDestination = HomeRoute, modifier = Modifier.padding(padding),
            enterTransition = { if (motion) fadeIn(tween(220)) + slideInHorizontally(tween(260)) { it / 12 } else EnterTransition.None },
            exitTransition = { if (motion) fadeOut(tween(160)) else ExitTransition.None },
            popEnterTransition = { if (motion) fadeIn(tween(220)) else EnterTransition.None },
            popExitTransition = { if (motion) fadeOut(tween(160)) + slideOutHorizontally(tween(220)) { it / 12 } else ExitTransition.None },
        ) {
            composable<HomeRoute> {
                HomeScreen(
                    onOpenStation = { nav.navigate(StationRoute(it)) },
                    onOpenPiezo = { nav.navigate(PiezoRoute(it)) },
                    onOpenTemperature = { nav.navigate(TemperatureRoute(it)) },
                    onOpenOnde = { nav.navigate(OndeRoute(it)) },
                    onOpenQuality = { nav.navigate(QualityRoute(it)) },
                    onSearch = { nav.navigate(SearchRoute()) },
                    onOpenBulletin = { nav.navigate(BulletinRoute) },
                    onOpenSection = { code ->
                        fr.hydroscope.app.feature.map.MapFocus.section.value = code
                        nav.navigate(MapRoute) {
                            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                )
            }
            composable<SearchRoute> { entry ->
                SearchScreen(
                    onOpenStation = { nav.navigate(StationRoute(it)) },
                    onOpenPiezo = { nav.navigate(PiezoRoute(it)) },
                    onBack = { nav.popBackStack() },
                    startWithNappes = entry.toRoute<SearchRoute>().nappes,
                )
            }
            composable<PiezoRoute> { entry ->
                PiezoScreen(
                    bssId = entry.toRoute<PiezoRoute>().bssId,
                    readingMode = readingMode,
                    onToggleReadingMode = onToggleReadingMode,
                    onBack = { nav.popBackStack() },
                )
            }
            // Fiche station : elle « s'ouvre » depuis la liste (léger zoom et fondu) et s'y referme.
            composable<StationRoute>(
                enterTransition = {
                    if (motion) fadeIn(tween(240)) + androidx.compose.animation.scaleIn(tween(300, easing = androidx.compose.animation.core.FastOutSlowInEasing), initialScale = 0.92f)
                    else EnterTransition.None
                },
                popExitTransition = {
                    if (motion) fadeOut(tween(180)) + androidx.compose.animation.scaleOut(tween(220), targetScale = 0.92f)
                    else ExitTransition.None
                },
            ) { entry ->
                StationScreen(
                    stationId = entry.toRoute<StationRoute>().stationId,
                    readingMode = readingMode,
                    onToggleReadingMode = onToggleReadingMode,
                    onBack = { nav.popBackStack() },
                    onOpenStation = { nav.navigate(StationRoute(it)) },
                )
            }
            composable<MapRoute> {
                MapScreen(
                    onOpenStation = { nav.navigate(StationRoute(it)) },
                    onOpenPiezo = { nav.navigate(PiezoRoute(it)) },
                    onOpenOnde = { nav.navigate(OndeRoute(it)) },
                    onOpenTemperature = { nav.navigate(TemperatureRoute(it)) },
                    onOpenQuality = { nav.navigate(QualityRoute(it)) },
                    onSearch = { nappes -> nav.navigate(SearchRoute(nappes)) },
                )
            }
            composable<OndeRoute> { entry ->
                OndeScreen(code = entry.toRoute<OndeRoute>().code, onBack = { nav.popBackStack() })
            }
            composable<BulletinRoute> {
                fr.hydroscope.app.feature.bulletin.BulletinScreen(
                    onOpenStation = { nav.navigate(StationRoute(it)) },
                    onBack = { nav.popBackStack() },
                )
            }
            composable<QualityRoute> { entry ->
                fr.hydroscope.app.feature.env.QualityScreen(
                    code = entry.toRoute<QualityRoute>().code,
                    readingMode = readingMode,
                    onToggleReadingMode = onToggleReadingMode,
                    onBack = { nav.popBackStack() },
                )
            }
            composable<TemperatureRoute> { entry ->
                TemperatureScreen(code = entry.toRoute<TemperatureRoute>().code, onBack = { nav.popBackStack() })
            }
            composable<AlertsRoute> {
                AlertsScreen(
                    onOpenStation = { nav.navigate(StationRoute(it)) },
                    onSearch = { nav.navigate(SearchRoute()) },
                    onManageActive = { nav.navigate(ManageActiveRoute) },
                )
            }
            composable<ExploreRoute> {
                ExploreScreen(
                    readingMode = readingMode,
                    onToggleReadingMode = onToggleReadingMode,
                    onOpenSettings = { nav.navigate(SettingsRoute) },
                    onOpenSources = { nav.navigate(SourcesRoute) },
                    onOpenAbout = { nav.navigate(AboutRoute) },
                    onSearch = { nav.navigate(SearchRoute()) },
                    onOpenPremium = { nav.navigate(PremiumRoute) },
                    onOpenGuide = { nav.navigate(OnboardingRoute) },
                )
            }
            composable<OnboardingRoute> {
                fr.hydroscope.app.feature.onboarding.OnboardingScreen { search ->
                    nav.popBackStack()
                    if (search) nav.navigate(SearchRoute())
                }
            }
            composable<SettingsRoute> {
                SettingsScreen(
                    onBack = { nav.popBackStack() },
                    onOpenPremium = { nav.navigate(PremiumRoute) },
                    onManageActive = { nav.navigate(ManageActiveRoute) },
                )
            }
            composable<SourcesRoute> { SourcesScreen(onBack = { nav.popBackStack() }) }
            composable<AboutRoute> { AboutScreen(onBack = { nav.popBackStack() }, onOpenLegal = { nav.navigate(LegalRoute(it)) }) }
            composable<PremiumRoute> {
                fr.hydroscope.app.feature.premium.PremiumScreen(onBack = { nav.popBackStack() }, onOpenLegal = { nav.navigate(LegalRoute(it)) })
            }
            composable<ManageActiveRoute> {
                fr.hydroscope.app.feature.premium.ManageActiveScreen(onBack = { nav.popBackStack() }, onOpenPremium = { nav.navigate(PremiumRoute) })
            }
            composable<LegalRoute> { entry ->
                fr.hydroscope.app.feature.premium.LegalScreen(doc = entry.toRoute<LegalRoute>().doc, onBack = { nav.popBackStack() })
            }
        }
    }
}
