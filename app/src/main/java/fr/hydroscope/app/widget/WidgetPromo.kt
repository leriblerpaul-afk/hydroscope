package fr.hydroscope.app.widget

import fr.hydroscope.core.model.i18n.tr
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import fr.hydroscope.app.AppContainer
import fr.hydroscope.app.env.EnvKind
import fr.hydroscope.app.feature.home.FavoriteSummary
import fr.hydroscope.app.feature.home.groupFavoritesByRiver
import fr.hydroscope.app.ui.LocalAppContainer
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.hydroscope.core.common.FrenchFormat
import fr.hydroscope.core.designsystem.SectionCard
import kotlinx.coroutines.flow.first

/** Élément proposable dans le widget. */
data class WidgetCandidate(val key: String, val title: String, val subtitle: String)

/** Favoris dans l'ordre automatique du widget (cours d'eau amont → aval, puis températures). */
suspend fun widgetCandidates(c: AppContainer): List<WidgetCandidate> {
    val active = runCatching { c.premium.activeFavoritesNow() }.getOrNull()
    val stations = c.stations.getAll(c.favorites.observe().first().filter { active == null || "s:$it" in active })
    val hydro = groupFavoritesByRiver(stations.map { FavoriteSummary(it, null) }).flatMap { (river, list) ->
        list.map { f -> WidgetCandidate("station:${f.station.id}", river, f.station.label) }
    }
    val temps = c.envFavorites.observe().first().filter { it.kind == EnvKind.TEMPERATURE && (active == null || "e:${it.key}" in active) }.map { f ->
        val st = c.temperature.station(f.code)
        WidgetCandidate(f.key, st?.coursEau ?: tr("Température de l'eau", "Water temperature"), st?.libelle?.let { FrenchFormat.placeName(it) } ?: f.code)
    }
    return hydro + temps
}

/**
 * Carte d'accueil du widget « Mes stations » : bouton d'ajout tant qu'aucun widget n'est posé,
 * puis choix des stations affichées et de leur ordre.
 */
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
    val installed = StationsWidget.installedCount(ctx) > 0
    var refused by remember { mutableStateOf(false) }
    var choosing by remember { mutableStateOf(false) }
    val canPin = StationsWidget.canRequestPin(ctx)
    val custom = WidgetChoice.load(ctx).isNotEmpty()
    val widgetLimit = LocalAppContainer.current.premium.entitlement.collectAsStateWithLifecycle().value.widgetStations

    SectionCard(tr("Widget d'écran d'accueil", "Home screen widget"), subtitle = tr("Vos stations suivies sans ouvrir l'appli", "Your followed stations without opening the app")) {
        if (installed) {
            val cap = StationsWidget.capacity(ctx)
            Text(
                (if (custom) tr("Stations choisies, dans votre ordre.", "Chosen stations, in your order.") else tr("Ordre automatique : par cours d'eau, de l'amont vers l'aval.", "Automatic order: by river, from upstream to downstream.")) +
                    if (widgetLimit != null) {
                        tr(" Version gratuite : le widget affiche une station. Plusieurs stations avec HydroScope Premium.", " Free version: the widget shows one station. Several stations with HydroScope Premium.")
                    } else {
                        cap?.let { tr(" Le widget affiche $it ligne${if (it > 1) "s" else ""} à sa taille actuelle ; agrandissez-le pour en voir plus.", " The widget shows $it line${if (it > 1) "s" else ""} at its current size; enlarge it to see more.") } ?: ""
                    },
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(onClick = { choosing = true }, modifier = Modifier.padding(top = 6.dp)) { Text(tr("Choisir les stations du widget", "Choose the widget stations")) }
        } else if (canPin && !refused) {
            Button(onClick = { if (!StationsWidget.requestPin(ctx)) refused = true }) { Text(tr("Ajouter le widget", "Add the widget")) }
            Text(
                tr("Votre téléphone vous demande de confirmer, puis le widget se place sur l'écran d'accueil.", "Your phone asks you to confirm, then the widget is placed on the home screen."),
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp),
            )
            TextButton(onClick = { choosing = true }) { Text(tr("Choisir les stations du widget", "Choose the widget stations")) }
        } else {
            Text(
                tr("Votre écran d'accueil ne permet pas l'ajout depuis l'appli. Appuyez longuement sur un espace vide de l'écran d'accueil, ", "Your home screen does not allow adding from the app. Long-press an empty area of the home screen, ") +
                    tr("touchez « Widgets », puis cherchez « HydroScope » et faites glisser « Mes stations ».", "tap “Widgets”, then look for “HydroScope” and drag “My stations”."),
                style = MaterialTheme.typography.bodyMedium,
            )
            TextButton(onClick = { choosing = true }) { Text(tr("Choisir les stations du widget", "Choose the widget stations")) }
        }
    }
    if (choosing) WidgetChoiceDialog(onDone = { choosing = false; tick++ })
}

/** Choix des stations du widget : cocher, monter, descendre. */
@Composable
fun WidgetChoiceDialog(onDone: () -> Unit) {
    val ctx = LocalContext.current
    val container = LocalAppContainer.current
    var loaded by remember { mutableStateOf(false) }
    val order = remember { mutableStateListOf<WidgetCandidate>() }
    val checked = remember { mutableStateListOf<String>() }
    var auto by remember { mutableStateOf(emptyList<String>()) }
    val limit = container.premium.entitlement.collectAsStateWithLifecycle().value.widgetStations
    LaunchedEffect(Unit) {
        val all = widgetCandidates(container)
        auto = all.map { it.key }
        val chosen = WidgetChoice.load(ctx)
        val byKey = all.associateBy { it.key }
        val first = chosen.mapNotNull { byKey[it] }
        order.clear(); order.addAll(first + all.filter { it.key !in chosen })
        checked.clear(); checked.addAll((if (first.isEmpty()) all.map { it.key } else first.map { it.key }).let { l -> if (limit != null) l.take(limit) else l })
        loaded = true
    }
    fun move(i: Int, d: Int) {
        val j = i + d
        if (j !in order.indices) return
        val a = order[i]; order[i] = order[j]; order[j] = a
    }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(tr("Stations du widget", "Widget stations")) },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                Text(
                    if (limit != null) {
                        tr("Version gratuite : choisissez la station affichée par le widget. Plusieurs stations avec HydroScope Premium.", "Free version: choose the station shown by the widget. Several stations with HydroScope Premium.")
                    } else {
                        tr("Cochez les stations à afficher et rangez-les avec les flèches : les premières sont celles que le widget montre.", "Tick the stations to show and order them with the arrows: the first ones are those the widget shows.")
                    },
                    style = MaterialTheme.typography.bodySmall,
                )
                if (loaded && order.isEmpty()) {
                    Text(tr("Aucune station favorite : touchez l'étoile sur une fiche station ou température.", "No favourite station: tap the star on a station or temperature page."), modifier = Modifier.padding(top = 8.dp))
                }
                order.forEachIndexed { i, c ->
                    HorizontalDivider(Modifier.padding(vertical = 2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Checkbox(
                            checked = c.key in checked,
                            onCheckedChange = { on ->
                                if (!on) {
                                    checked.remove(c.key)
                                } else {
                                    // Version gratuite : une seule station, la nouvelle remplace l'ancienne.
                                    if (limit != null && checked.size >= limit) checked.clear()
                                    checked.add(c.key)
                                }
                            },
                        )
                        Column(Modifier.weight(1f)) {
                            Text(c.subtitle, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(c.title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { move(i, -1) }, enabled = i > 0) { Icon(Icons.Filled.KeyboardArrowUp, contentDescription = tr("Monter", "Move up")) }
                        IconButton(onClick = { move(i, 1) }, enabled = i < order.size - 1) { Icon(Icons.Filled.KeyboardArrowDown, contentDescription = tr("Descendre", "Move down")) }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = loaded && checked.isNotEmpty(),
                onClick = {
                    val keys = order.filter { it.key in checked }.map { it.key }
                    // Tout coché dans l'ordre automatique : on garde l'automatique (les nouveaux favoris s'ajouteront).
                    WidgetChoice.save(ctx, if (keys == auto && limit == null) emptyList() else keys)
                    StationsWidget.refreshNow(ctx)
                    onDone()
                },
            ) { Text(tr("Enregistrer", "Save")) }
        },
        dismissButton = {
            OutlinedButton(onClick = {
                WidgetChoice.save(ctx, emptyList())
                StationsWidget.refreshNow(ctx)
                onDone()
            }) { Text(tr("Ordre automatique", "Automatic order")) }
        },
    )
}
