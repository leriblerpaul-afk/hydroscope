package fr.hydroscope.app.feature.bulletin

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
        title = "Météo des rivières",
        subtitle = today,
        onBack = onBack,
        actions = { IconButton(onClick = { vm.load(true) }) { Icon(Icons.Outlined.Refresh, contentDescription = "Actualiser le bulletin") } },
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

            SectionCard("D'où viennent ces informations ?") {
                Text(
                    "Crues : carte de vigilance Vigicrues (France entière). Débits : mesures temps réel brutes de toutes les stations Hub'Eau " +
                        "Hydrométrie, dernière mesure comparée à celle d'il y a 24 h (seuils identiques aux fiches : stable à ±10 %, rapide au-delà " +
                        "de 50 %) ; une station sans ces deux mesures n'est pas comptée. Assecs : observations visuelles du réseau ONDE de l'OFB, " +
                        "faites de mai à septembre.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    "HydroScope n'est pas un service officiel d'alerte : pour la sécurité des personnes, suivre Vigicrues et les consignes des autorités.",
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
            Text(dept?.let { Departements.label(it) } ?: "France entière")
            Icon(Icons.Outlined.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text("France entière") }, onClick = { onSelect(null); open = false })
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
            "Aucun tronçon surveillé par Vigicrues n'est en vigilance crues jaune, orange ou rouge."
        } else {
            "Vigilance crues : " + listOf(VigilanceLevel.RED to "rouge", VigilanceLevel.ORANGE to "orange", VigilanceLevel.YELLOW to "jaune")
                .mapNotNull { (l, n) -> byLevel[l]?.let { "$it tronçon${if (it > 1) "s" else ""} en $n" } }.joinToString(", ") + " (France entière)."
        }
    }
    if (s.debits?.isSuccess == true) Bulletin.movesSentence(Bulletin.counts(moves.map { it.move }))?.let { lines += it }
    s.assecs?.getOrNull()?.lastDay?.let { last ->
        if (ondeObs.isNotEmpty()) {
            val dry = ondeObs.count { it.status == OndeStatus.ASSEC }
            val notVisible = ondeObs.count { it.status == OndeStatus.NON_VISIBLE }
            lines += "Dernière campagne d'observation des assecs (${last.format(monthYear)}) : $dry station${if (dry > 1) "s" else ""} en assec et " +
                "$notVisible sans écoulement visible sur ${ondeObs.size} observée${if (ondeObs.size > 1) "s" else ""}."
        }
    }
    SectionCard("En bref", subtitle = dept?.let { Departements.label(it) } ?: "France entière") {
        if (lines.isEmpty()) {
            Text("Préparation du bulletin…", style = MaterialTheme.typography.bodyMedium)
        } else {
            lines.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 3.dp)) }
        }
    }
}

@Composable
private fun VigilanceSection(r: Result<VigilancePart>?) {
    SectionCard("Crues", subtitle = "Vigilance Vigicrues, France entière") {
        when {
            r == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
            r.isFailure -> Text("Vigilance indisponible pour le moment (${r.exceptionOrNull()?.shortCause()}).", color = MaterialTheme.colorScheme.error)
            else -> {
                val v = r.getOrThrow()
                if (v.active.isEmpty()) {
                    Text("Aucun tronçon en vigilance jaune, orange ou rouge.", style = MaterialTheme.typography.bodyMedium)
                } else {
                    v.active.sortedByDescending { it.level.code }.take(12).forEach { x ->
                        Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            VigilancePill(x.level)
                            Spacer(Modifier.width(8.dp))
                            Text(x.sectionLabel, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    if (v.active.size > 12) Text("… et ${v.active.size - 12} autres tronçons.", style = MaterialTheme.typography.bodySmall)
                }
                v.acquiredAt?.let {
                    Text(
                        "Carte récupérée ${FrenchDates.relative(it, Instant.now(), Zones.PARIS)}.",
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun DebitsSection(r: Result<DebitsPart>?, moves: List<BulletinMove>, dept: String?, onOpenStation: (String) -> Unit) {
    SectionCard("Débits sur 24 heures", subtitle = "Toutes les stations mesurant le débit en temps réel") {
        when {
            r == null -> {
                Text("Comparaison des débits de toutes les stations de France (environ une minute)…", style = MaterialTheme.typography.bodyMedium)
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 6.dp))
            }
            r.isFailure -> Text("Débits indisponibles pour le moment (Hub'Eau : ${r.exceptionOrNull()?.shortCause()}).", color = MaterialTheme.colorScheme.error)
            moves.isEmpty() -> Text(
                if (dept != null) "Aucune station de ce département n'a de mesure récente et de mesure d'il y a 24 h." else "Aucune station comparable pour le moment.",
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
                    "${counts.total} stations comparées · mesures récupérées ${FrenchDates.relative(r.getOrThrow().acquiredAt, Instant.now(), Zones.PARIS)}.",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp),
                )
                val rises = Bulletin.strongestRises(moves.map { it.move }).mapNotNull { m -> moves.firstOrNull { it.move === m } }
                if (rises.isNotEmpty()) MoveList("Plus fortes hausses", rises, onOpenStation)
                val falls = moves.filter { (it.move.relative ?: 0.0) < 0 && it.move.before.value >= 1.0 && it.move.direction != TrendDirection.STABLE }
                    .sortedBy { it.move.relative }.take(5)
                if (falls.isNotEmpty()) MoveList("Plus fortes baisses", falls, onOpenStation)
                Text(
                    "Variation entre deux mesures brutes, sans rapport avec la saison : une hausse n'est pas forcément une crue. " +
                        "Classement limité aux stations dont le débit dépassait 1 m³/s il y a 24 h.",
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
    SectionCard("Assecs", subtitle = last?.let { "Dernière campagne ONDE : ${it.format(monthYear)}" } ?: "Réseau ONDE (OFB)") {
        when {
            r == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
            r.isFailure -> Text("Observations ONDE indisponibles pour le moment (${r.exceptionOrNull()?.shortCause()}).", color = MaterialTheme.colorScheme.error)
            obs.isEmpty() -> Text(
                if (dept != null) "Pas d'observation ONDE dans ce département lors de la dernière campagne." else "Pas d'observation ONDE récente.",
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
                if (other > 0) Text("$other observation${if (other > 1) "s" else ""} impossible${if (other > 1) "s" else ""} ou non renseignée${if (other > 1) "s" else ""}.", style = MaterialTheme.typography.labelSmall)
                Text(
                    "Les campagnes usuelles ONDE ont lieu de mai à septembre : en dehors de cette période, ce sont les dernières observations disponibles.",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
}
