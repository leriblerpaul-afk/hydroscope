package fr.hydroscope.app.feature.bulletin

import fr.hydroscope.core.model.i18n.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import fr.hydroscope.app.AppContainer
import fr.hydroscope.app.bulletin.AssecsPart
import fr.hydroscope.app.bulletin.BulletinMove
import fr.hydroscope.app.bulletin.DebitsPart
import fr.hydroscope.app.bulletin.Departements
import fr.hydroscope.app.bulletin.VigilancePart
import fr.hydroscope.app.feature.env.OndeColors
import fr.hydroscope.app.ui.LocalAppContainer
import fr.hydroscope.app.ui.ScreenScaffold
import fr.hydroscope.app.util.shortCause
import fr.hydroscope.core.common.FrenchDates
import fr.hydroscope.core.common.FrenchFormat
import fr.hydroscope.core.common.Zones
import fr.hydroscope.core.designsystem.EtatColors
import fr.hydroscope.core.designsystem.SectionCard
import fr.hydroscope.core.designsystem.TrendColors
import fr.hydroscope.core.designsystem.VigilancePill
import fr.hydroscope.core.designsystem.LocalDarkTheme
import fr.hydroscope.core.designsystem.readable
import fr.hydroscope.core.hydrology.Bulletin
import fr.hydroscope.core.hydrology.OndeStatus
import fr.hydroscope.core.hydrology.TrendDirection
import fr.hydroscope.core.model.VigilanceLevel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

data class BulletinUiState(
    val debits: Result<DebitsPart>? = null,
    val vigilance: Result<VigilancePart>? = null,
    val assecs: Result<AssecsPart>? = null,
)

class BulletinViewModel(private val c: AppContainer) : ViewModel() {
    private val _state = MutableStateFlow(BulletinUiState())
    val state: StateFlow<BulletinUiState> = _state

    init { load(false) }

    fun load(force: Boolean) {
        if (force) _state.value = BulletinUiState()
        viewModelScope.launch { val r = c.bulletin.vigilance(); _state.update { it.copy(vigilance = r) } }
        viewModelScope.launch { val r = c.bulletin.assecs(); _state.update { it.copy(assecs = r) } }
        viewModelScope.launch { val r = c.bulletin.debits(force); _state.update { it.copy(debits = r) } }
    }
}

private val longDay = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", fr.hydroscope.core.model.i18n.Lang.locale)
private val monthYear = DateTimeFormatter.ofPattern("MMMM yyyy", fr.hydroscope.core.model.i18n.Lang.locale)

/** Ordre d'affichage des sens de variation (de la hausse rapide à la baisse rapide). */
private val DIRECTIONS = listOf(
    TrendDirection.RISING_FAST, TrendDirection.RISING, TrendDirection.STABLE, TrendDirection.FALLING, TrendDirection.FALLING_FAST,
)

@Composable
private fun directionColor(d: TrendDirection): Color {
    val dark = LocalDarkTheme.current
    return when (d) {
        TrendDirection.RISING_FAST -> EtatColors.Hautes.readable(3f)
        TrendDirection.RISING -> EtatColors.Hautes.copy(alpha = 0.55f)
        TrendDirection.STABLE -> TrendColors.of(TrendDirection.STABLE, dark).copy(alpha = 0.45f)
        TrendDirection.FALLING -> EtatColors.Basses.copy(alpha = 0.55f)
        TrendDirection.FALLING_FAST -> EtatColors.Basses
    }
}

@Composable
fun BulletinScreen(onOpenStation: (String) -> Unit, onBack: () -> Unit) {
    val container = LocalAppContainer.current
    val vm: BulletinViewModel = viewModel { BulletinViewModel(container) }
    val s by vm.state.collectAsStateWithLifecycle()
    var dept by rememberSaveable { mutableStateOf<String?>(null) }
    val today = java.time.LocalDate.now(Zones.PARIS).format(longDay).replaceFirstChar { it.uppercase() }

    ScreenScaffold(
        title = tr("Météo des rivières", "River weather"),
        subtitle = today,
        onBack = onBack,
        actions = { IconButton(onClick = { vm.load(true) }) { Icon(Icons.Outlined.Refresh, contentDescription = tr("Actualiser le bulletin", "Refresh the bulletin")) } },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            val debits = s.debits?.getOrNull()
            val assecs = s.assecs?.getOrNull()
            val depts = remember(debits, assecs) {
                (debits?.moves.orEmpty().mapNotNull { it.departement } + assecs?.obs.orEmpty().mapNotNull { Departements.normalize(it.departement) })
                    .distinct().sortedWith(compareBy({ it.length > 2 }, { it }))
            }
            ZoneSelector(dept, depts) { dept = it }
            val moves = debits?.moves?.filter { dept == null || it.departement == dept }.orEmpty()
            val ondeObs = assecs?.obs?.filter { dept == null || Departements.normalize(it.departement) == dept }.orEmpty()

            Summary(s, moves, ondeObs, dept)
            VigilanceSection(s.vigilance)
            DebitsSection(s.debits, moves, dept, onOpenStation)
            AssecsSection(s.assecs, ondeObs, dept)

            SectionCard(tr("D'où viennent ces informations ?", "Where does this information come from?")) {
                Text(
                    tr("Crues : carte de vigilance Vigicrues (France entière). Débits : mesures temps réel brutes de toutes les stations Hub'Eau ", "Floods: Vigicrues warning map (all of France). Flows: raw real-time measurements from all Hub'Eau ") +
                        tr("Hydrométrie, dernière mesure comparée à celle d'il y a 24 h (seuils identiques aux fiches : stable à ±10 %, rapide au-delà ", "Hydrometry stations, latest measurement compared with the one 24 h earlier (same thresholds as the station pages: stable within ±10%, fast beyond ") +
                        tr("de 50 %) ; une station sans ces deux mesures n'est pas comptée. Assecs : observations visuelles du réseau ONDE de l'OFB, ", "50%); a station without both measurements is not counted. Dry beds: visual observations from the OFB ONDE network, ") +
                        tr("faites de mai à septembre.", "made from May to September."),
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    tr("HydroScope n'est pas un service officiel d'alerte : pour la sécurité des personnes, suivre Vigicrues et les consignes des autorités.", "HydroScope is not an official alert service: for people's safety, follow Vigicrues and the authorities' instructions."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp),
                )
            }
            Spacer(Modifier.height(16.dp).navigationBarsPadding())
        }
    }
}

@Composable
private fun ZoneSelector(dept: String?, depts: List<String>, onSelect: (String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        OutlinedButton(onClick = { open = true }) {
            Text(dept?.let { Departements.label(it) } ?: tr("France entière", "All of France"))
            Icon(Icons.Outlined.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text(tr("France entière", "All of France")) }, onClick = { onSelect(null); open = false })
            depts.forEach { d -> DropdownMenuItem(text = { Text(Departements.label(d)) }, onClick = { onSelect(d); open = false }) }
        }
    }
}

@Composable
private fun Summary(s: BulletinUiState, moves: List<BulletinMove>, ondeObs: List<fr.hydroscope.app.env.OndeObs>, dept: String?) {
    val lines = ArrayList<String>()
    s.vigilance?.getOrNull()?.let { v ->
        val byLevel = v.active.groupingBy { it.level }.eachCount()
        lines += if (v.active.isEmpty()) {
            tr("Aucun tronçon surveillé par Vigicrues n'est en vigilance crues jaune, orange ou rouge.", "No section monitored by Vigicrues is under a yellow, orange or red flood warning.")
        } else {
            tr("Vigilance crues : ", "Flood warning: ") + listOf(VigilanceLevel.RED to tr("rouge", "red"), VigilanceLevel.ORANGE to "orange", VigilanceLevel.YELLOW to tr("jaune", "yellow"))
                .mapNotNull { (l, n) -> byLevel[l]?.let { tr("$it tronçon${if (it > 1) "s" else ""} en $n", "$it section${if (it > 1) "s" else ""} on $n") } }.joinToString(", ") + tr(" (France entière).", " (all of France).")
        }
    }
    if (s.debits?.isSuccess == true) Bulletin.movesSentence(Bulletin.counts(moves.map { it.move }))?.let { lines += it }
    s.assecs?.getOrNull()?.lastDay?.let { last ->
        if (ondeObs.isNotEmpty()) {
            val dry = ondeObs.count { it.status == OndeStatus.ASSEC }
            val notVisible = ondeObs.count { it.status == OndeStatus.NON_VISIBLE }
            lines += tr("Dernière campagne d'observation des assecs (${last.format(monthYear)}) : $dry station${if (dry > 1) "s" else ""} en assec et ", "Latest dry-bed observation campaign (${last.format(monthYear)}): $dry station${if (dry > 1) "s" else ""} dry and ") +
                tr("$notVisible sans écoulement visible sur ${ondeObs.size} observée${if (ondeObs.size > 1) "s" else ""}.", "$notVisible without visible flow out of ${ondeObs.size} observed.")
        }
    }
    SectionCard(tr("En bref", "In brief"), subtitle = dept?.let { Departements.label(it) } ?: tr("France entière", "All of France")) {
        if (lines.isEmpty()) {
            Text(tr("Préparation du bulletin…", "Preparing the bulletin…"), style = MaterialTheme.typography.bodyMedium)
        } else {
            lines.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 3.dp)) }
        }
    }
}

@Composable
private fun VigilanceSection(r: Result<VigilancePart>?) {
    SectionCard(tr("Crues", "Floods"), subtitle = tr("Vigilance Vigicrues, France entière", "Vigicrues warning, all of France")) {
        when {
            r == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
            r.isFailure -> Text(tr("Vigilance indisponible pour le moment (${r.exceptionOrNull()?.shortCause()}).", "Warning unavailable for now (${r.exceptionOrNull()?.shortCause()})."), color = MaterialTheme.colorScheme.error)
            else -> {
                val v = r.getOrThrow()
                if (v.active.isEmpty()) {
                    Text(tr("Aucun tronçon en vigilance jaune, orange ou rouge.", "No section under a yellow, orange or red warning."), style = MaterialTheme.typography.bodyMedium)
                } else {
                    v.active.sortedByDescending { it.level.code }.take(12).forEach { x ->
                        Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            VigilancePill(x.level)
                            Spacer(Modifier.width(8.dp))
                            Text(x.sectionLabel, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    if (v.active.size > 12) Text(tr("… et ${v.active.size - 12} autres tronçons.", "… and ${v.active.size - 12} other sections."), style = MaterialTheme.typography.bodySmall)
                }
                v.acquiredAt?.let {
                    Text(
                        tr("Carte récupérée ${FrenchDates.relative(it, Instant.now(), Zones.PARIS)}.", "Map retrieved ${FrenchDates.relative(it, Instant.now(), Zones.PARIS)}."),
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun DebitsSection(r: Result<DebitsPart>?, moves: List<BulletinMove>, dept: String?, onOpenStation: (String) -> Unit) {
    SectionCard(tr("Débits sur 24 heures", "Flows over 24 hours"), subtitle = tr("Toutes les stations mesurant le débit en temps réel", "All stations measuring flow in real time")) {
        when {
            r == null -> {
                Text(tr("Comparaison des débits de toutes les stations de France (environ une minute)…", "Comparing the flows of all stations in France (about one minute)…"), style = MaterialTheme.typography.bodyMedium)
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 6.dp))
            }
            r.isFailure -> Text(tr("Débits indisponibles pour le moment (Hub'Eau : ${r.exceptionOrNull()?.shortCause()}).", "Flows unavailable for now (Hub'Eau: ${r.exceptionOrNull()?.shortCause()})."), color = MaterialTheme.colorScheme.error)
            moves.isEmpty() -> Text(
                if (dept != null) tr("Aucune station de ce département n'a de mesure récente et de mesure d'il y a 24 h.", "No station in this département has both a recent measurement and one from 24 h ago.") else tr("Aucune station comparable pour le moment.", "No comparable station for now."),
                style = MaterialTheme.typography.bodyMedium,
            )
            else -> {
                val counts = Bulletin.counts(moves.map { it.move })
                // Barre répartie selon le nombre de stations dans chaque sens.
                Row(Modifier.fillMaxWidth().height(22.dp).background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(6.dp))) {
                    DIRECTIONS.forEach { d ->
                        val n = counts.of(d)
                        if (n > 0) Box(Modifier.weight(n.toFloat()).fillMaxHeight().background(directionColor(d)))
                    }
                }
                Spacer(Modifier.height(8.dp))
                DIRECTIONS.forEach { d ->
                    val n = counts.of(d)
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).background(directionColor(d), CircleShape))
                        Spacer(Modifier.width(8.dp))
                        Text("${d.arrow} ${d.label}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Text("$n · ${Math.round(100.0 * n / counts.total)} %", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    }
                }
                Text(
                    tr("${counts.total} stations comparées · mesures récupérées ${FrenchDates.relative(r.getOrThrow().acquiredAt, Instant.now(), Zones.PARIS)}.", "${counts.total} stations compared · measurements retrieved ${FrenchDates.relative(r.getOrThrow().acquiredAt, Instant.now(), Zones.PARIS)}."),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp),
                )
                val rises = Bulletin.strongestRises(moves.map { it.move }).mapNotNull { m -> moves.firstOrNull { it.move === m } }
                if (rises.isNotEmpty()) MoveList(tr("Plus fortes hausses", "Biggest rises"), rises, onOpenStation)
                val falls = moves.filter { (it.move.relative ?: 0.0) < 0 && it.move.before.value >= 1.0 && it.move.direction != TrendDirection.STABLE }
                    .sortedBy { it.move.relative }.take(5)
                if (falls.isNotEmpty()) MoveList(tr("Plus fortes baisses", "Biggest falls"), falls, onOpenStation)
                Text(
                    tr("Variation entre deux mesures brutes, sans rapport avec la saison : une hausse n'est pas forcément une crue. ", "Change between two raw measurements, unrelated to the season: a rise is not necessarily a flood. ") +
                        tr("Classement limité aux stations dont le débit dépassait 1 m³/s il y a 24 h.", "Ranking limited to stations whose flow exceeded 1 m³/s 24 h ago."),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun MoveList(title: String, list: List<BulletinMove>, onOpenStation: (String) -> Unit) {
    val container = LocalAppContainer.current
    val missing = list.filter { it.pin == null }.map { it.move.code }
    var names by remember(missing) { mutableStateOf<Map<String, fr.hydroscope.app.bulletin.StationLabel>>(emptyMap()) }
    androidx.compose.runtime.LaunchedEffect(missing) { if (missing.isNotEmpty()) names = container.bulletin.labels(missing) }
    Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 12.dp, bottom = 2.dp))
    list.forEachIndexed { i, b ->
        if (i > 0) HorizontalDivider()
        val m = b.move
        val pin = b.pin
        Row(
            Modifier.fillMaxWidth()
                .clickable { onOpenStation(pin?.id?.toString() ?: fr.hydroscope.core.model.StationId(fr.hydroscope.core.model.DataProvider.HUBEAU_HYDROMETRIE, m.code).toString()) }
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val extra = names[m.code]
            Column(Modifier.weight(1f)) {
                Text(pin?.label ?: extra?.label ?: "Station ${m.code}", style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                Text(
                    listOfNotNull(pin?.riverLabel ?: extra?.river, (b.departement ?: extra?.departement)?.let { Departements.label(it) })
                        .joinToString(" · ").ifBlank { m.code },
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    (m.relative?.let { (if (it > 0) "+" else "−") + "${Math.round(abs(it) * 100)} %" } ?: ""),
                    style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                    color = (if ((m.relative ?: 0.0) > 0) EtatColors.Hautes else EtatColors.Basses).readable(),
                )
                Text(
                    "${FrenchFormat.number(m.before.value, 1)} → ${FrenchFormat.number(m.now.value, 1)} m³/s",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun AssecsSection(r: Result<AssecsPart>?, obs: List<fr.hydroscope.app.env.OndeObs>, dept: String?) {
    val last = r?.getOrNull()?.lastDay
    SectionCard(tr("Assecs", "Dry beds"), subtitle = last?.let { tr("Dernière campagne ONDE : ${it.format(monthYear)}", "Latest ONDE campaign: ${it.format(monthYear)}") } ?: tr("Réseau ONDE (OFB)", "ONDE network (OFB)")) {
        when {
            r == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
            r.isFailure -> Text(tr("Observations ONDE indisponibles pour le moment (${r.exceptionOrNull()?.shortCause()}).", "ONDE observations unavailable for now (${r.exceptionOrNull()?.shortCause()})."), color = MaterialTheme.colorScheme.error)
            obs.isEmpty() -> Text(
                if (dept != null) tr("Pas d'observation ONDE dans ce département lors de la dernière campagne.", "No ONDE observation in this département during the latest campaign.") else tr("Pas d'observation ONDE récente.", "No recent ONDE observation."),
                style = MaterialTheme.typography.bodyMedium,
            )
            else -> {
                listOf(OndeStatus.VISIBLE, OndeStatus.FAIBLE, OndeStatus.NON_VISIBLE, OndeStatus.ASSEC).forEach { st ->
                    val n = obs.count { it.status == st }
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).background(OndeColors.of(st), CircleShape))
                        Spacer(Modifier.width(8.dp))
                        Text(st.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Text("$n", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    }
                }
                val other = obs.count { it.status == null || it.status == OndeStatus.IMPOSSIBLE }
                if (other > 0) Text(tr("$other observation${if (other > 1) "s" else ""} impossible${if (other > 1) "s" else ""} ou non renseignée${if (other > 1) "s" else ""}.", "$other observation${if (other > 1) "s" else ""} impossible or not provided."), style = MaterialTheme.typography.labelSmall)
                Text(
                    tr("Les campagnes usuelles ONDE ont lieu de mai à septembre : en dehors de cette période, ce sont les dernières observations disponibles.", "Regular ONDE campaigns take place from May to September: outside this period, these are the latest available observations."),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
}
