package fr.hydroscope.app.feature.nappes

import fr.hydroscope.core.model.i18n.tr
import fr.hydroscope.app.feature.restrictions.RestrictionsCard
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import fr.hydroscope.app.ui.SwipeTabs
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import fr.hydroscope.app.piezo.Piezometer
import fr.hydroscope.app.ui.LocalAppContainer
import fr.hydroscope.app.ui.ScreenScaffold
import fr.hydroscope.app.util.CsvExport
import fr.hydroscope.app.util.imageColors
import fr.hydroscope.app.util.rememberChartCapture
import fr.hydroscope.core.common.FrenchDates
import fr.hydroscope.core.common.FrenchFormat
import fr.hydroscope.core.common.Zones
import fr.hydroscope.core.designsystem.BigNumberStyle
import fr.hydroscope.core.designsystem.EtatColors
import fr.hydroscope.core.designsystem.readable
import fr.hydroscope.core.designsystem.ErrorState
import fr.hydroscope.core.designsystem.KeyValue
import fr.hydroscope.core.designsystem.LoadingState
import fr.hydroscope.core.designsystem.Palette
import fr.hydroscope.core.designsystem.SectionCard
import fr.hydroscope.core.designsystem.TableRow
import fr.hydroscope.core.designsystem.WaveHeader
import fr.hydroscope.core.designsystem.charts.LineChart
import fr.hydroscope.core.designsystem.charts.TimeAxis
import fr.hydroscope.core.designsystem.charts.XY
import fr.hydroscope.core.hydrology.NappeClass
import fr.hydroscope.core.hydrology.PiezoStats
import fr.hydroscope.core.model.ReadingMode
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val EXPERT_TABS = listOf(tr("Situation", "Overview"), tr("Chronique", "Record"), tr("Statistiques", "Statistics"), tr("Infos", "Info"))
private val PUBLIC_TABS = listOf(tr("Situation", "Overview"), tr("Évolution", "Trend"), tr("Infos", "Info"))

/** Couleurs des années superposées (distinctes de la palette des classes). */
private val YEAR_COLORS = listOf(Color(0xFF7B1FA2), Color(0xFFC2185B), Color(0xFF6D4C41), Color(0xFF00897B), Color(0xFF546E7A), Color(0xFFEF6C00))

private val monthFmt = DateTimeFormatter.ofPattern("MMMM", fr.hydroscope.core.model.i18n.Lang.locale)
private val dayMonthFmt = DateTimeFormatter.ofPattern("d MMMM", fr.hydroscope.core.model.i18n.Lang.locale)
private val shortDay = DateTimeFormatter.ofPattern("dd/MM/yy", fr.hydroscope.core.model.i18n.Lang.locale)

private fun h(v: Double) = FrenchFormat.height(v)

@Composable
fun PiezoScreen(bssId: String, readingMode: ReadingMode, onToggleReadingMode: () -> Unit, onBack: () -> Unit) {
    val container = LocalAppContainer.current
    val vm: PiezoViewModel = viewModel(key = "piezo:$bssId") { PiezoViewModel(container, bssId) }
    val s by vm.state.collectAsStateWithLifecycle()
    val followed by vm.followed.collectAsStateWithLifecycle()
    val expert = readingMode == ReadingMode.EXPERT
    val bg = MaterialTheme.colorScheme.background
    val p = s.piezo
    if (p == null) {
        ScreenScaffold(title = tr("Nappe", "Groundwater"), onBack = onBack) { pad ->
            if (s.notFound) ErrorState(tr("Ce piézomètre est introuvable dans le référentiel Hub'Eau.", "This piezometer cannot be found in the Hub'Eau directory."), Modifier.padding(pad))
            else LoadingState(tr("Chargement du piézomètre…", "Loading the piezometer…"), Modifier.padding(pad))
        }
        return
    }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val tabs = if (expert) EXPERT_TABS else PUBLIC_TABS
    if (tab >= tabs.size) tab = 0
    Column(Modifier.fillMaxSize().background(bg)) {
        PiezoHeader(p, s, followed, expert, bg, onBack, vm::toggleFollow, onToggleReadingMode)
        SwipeTabs(
            titles = tabs,
            selected = tab,
            onSelected = { tab = it },
            background = bg,
            between = {
                s.loading?.let {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
                    }
                }
                s.error?.let {
                    Text(it, color = EtatColors.Basses.readable(), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
                }
            },
        ) { page ->
            when (tabs.getOrNull(page)) {
                tr("Situation", "Overview") -> SituationTab(vm, s, expert)
                tr("Chronique", "Record"), tr("Évolution", "Trend") -> ChroniqueTab(vm, p, s, expert)
                tr("Statistiques", "Statistics") -> PiezoStatsTab(s)
                else -> PiezoInfoTab(p)
            }
        }
    }
}

@Composable
private fun PiezoHeader(
    p: Piezometer,
    s: PiezoUiState,
    followed: Boolean,
    expert: Boolean,
    bg: Color,
    onBack: () -> Unit,
    onToggleFollow: () -> Unit,
    onToggleReadingMode: () -> Unit,
) {
    val white85 = Color.White.copy(alpha = 0.85f)
    WaveHeader(background = bg, waveHeight = 22.dp) {
        Column(Modifier.statusBarsPadding().padding(start = 4.dp, end = 8.dp, top = 4.dp, bottom = 34.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = tr("Retour", "Back"), tint = Color.White) }
                Column(Modifier.weight(1f)) {
                    Text(
                        tr("Nappe · ${p.name}", "Groundwater · ${p.name}") + (p.departement?.let { " ($it)" } ?: ""),
                        style = MaterialTheme.typography.headlineSmall, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(p.nappeShort ?: (p.codeBss ?: p.bssId), style = MaterialTheme.typography.bodySmall, color = white85, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = onToggleReadingMode) {
                    Icon(
                        if (expert) Icons.Outlined.Science else Icons.Outlined.School,
                        contentDescription = if (expert) tr("Mode expert actif, passer en mode grand public", "Expert mode on, switch to general public mode") else tr("Mode grand public actif, passer en mode expert", "General public mode on, switch to expert mode"),
                        tint = Color.White,
                    )
                }
                IconButton(onClick = onToggleFollow) {
                    Icon(
                        if (followed) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        contentDescription = if (followed) tr("Retirer de mes nappes", "Remove from my aquifers") else tr("Ajouter à mes nappes", "Add to my aquifers"),
                        tint = Color.White,
                    )
                }
            }
            val l = s.latest
            Row(Modifier.padding(start = 16.dp, top = 6.dp, end = 12.dp), verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    val depth = l?.depth
                    if (l != null && depth != null) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(h(depth), style = BigNumberStyle, color = Color.White)
                            Text(tr(" m sous le sol", " m below ground"), style = MaterialTheme.typography.titleSmall, color = white85, modifier = Modifier.padding(bottom = 6.dp))
                        }
                        Text(
                            tr("${h(l.level)} m NGF", "${h(l.level)} m NGF") + (s.change7d?.let { tr(" · ${formatChange(it)} en 7 j", " · ${formatChange(it)} in 7 d") } ?: ""),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = Color.White,
                        )
                    } else {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(l?.let { h(it.level) } ?: "—", style = BigNumberStyle, color = Color.White)
                            Text(" m NGF", style = MaterialTheme.typography.titleSmall, color = white85, modifier = Modifier.padding(bottom = 6.dp))
                        }
                        s.change7d?.let { Text(tr("${formatChange(it)} en 7 j", "${formatChange(it)} in 7 d"), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = Color.White) }
                    }
                }
                s.situation?.let { NappePill(it.cls, Modifier.background(Color.White.copy(alpha = 0.92f), RoundedCornerShape(50)), onLightBackground = true) }
            }
            Text(
                when {
                    l == null && s.loading != null -> tr("Recherche des mesures…", "Looking for measurements…")
                    l == null -> tr("Aucune mesure enregistrée", "No measurement recorded")
                    l.realtime -> tr("Mesure ${FrenchDates.relative(l.time, java.time.Instant.now(), Zones.PARIS)} · temps réel brut", "Reading ${FrenchDates.relative(l.time, java.time.Instant.now(), Zones.PARIS)} · raw real-time")
                    else -> tr("Dernier niveau journalier : ${FrenchDates.day(l.time.atZone(ZoneOffset.UTC).toLocalDate())}", "Latest daily level: ${FrenchDates.day(l.time.atZone(ZoneOffset.UTC).toLocalDate())}")
                },
                style = MaterialTheme.typography.bodySmall, color = white85,
                modifier = Modifier.padding(start = 16.dp, top = 4.dp),
            )
        }
    }
}

internal fun formatChange(d: Double): String = when {
    d > 0.005 -> "+${h(d)} m"
    d < -0.005 -> "−${h(-d)} m"
    else -> "stable"
}

// ---------------------------------------------------------------------------------- Situation

@Composable
private fun SituationTab(vm: PiezoViewModel, s: PiezoUiState, expert: Boolean) {
    val stats = s.stats
    val today = LocalDate.now(Zones.PARIS)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        SectionCard(tr("Où en est la nappe ?", "How is the aquifer doing?")) {
            val sit = s.situation
            when {
                sit != null -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("Niveau ", "Level "), style = MaterialTheme.typography.bodyLarge)
                        NappePill(sit.cls)
                        Text(tr(" pour la saison", " for the season"), style = MaterialTheme.typography.bodyLarge)
                    }
                    val q = sit.quantile
                    Text(
                        if (q < 0.5) tr("Plus bas que ${FrenchFormat.number((1 - q) * 100, 0)} % des années passées à la même date.", "Lower than ${FrenchFormat.number((1 - q) * 100, 0)}% of past years on the same date.")
                        else tr("Plus haut que ${FrenchFormat.number(q * 100, 0)} % des années passées à la même date.", "Higher than ${FrenchFormat.number(q * 100, 0)}% of past years on the same date."),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                stats == null && s.loading != null -> Text(tr("La situation s'affiche une fois l'historique téléchargé.", "The situation appears once the history has been downloaded."), style = MaterialTheme.typography.bodyMedium)
                s.latest == null -> Text(tr("Aucune mesure disponible pour situer le niveau.", "No measurement available to place the level."), style = MaterialTheme.typography.bodyMedium)
                else -> Text(
                    tr("Historique insuffisant à cette date pour situer le niveau (moins de ${PiezoStats.MIN_YEARS} années de mesure).", "Not enough history on this date to place the level (fewer than ${PiezoStats.MIN_YEARS} years of measurements)."),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (s.comparisons.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(tr("Par rapport au ${today.format(dayMonthFmt)} de…", "Compared with ${today.format(dayMonthFmt)} in…"), style = MaterialTheme.typography.titleSmall)
                s.comparisons.forEach { (y, d) ->
                    val txt = when {
                        d > 0.005 -> tr("${h(d)} m plus haut", "${h(d)} m higher")
                        d < -0.005 -> tr("${h(-d)} m plus bas", "${h(-d)} m lower")
                        else -> tr("au même niveau", "at the same level")
                    }
                    KeyValue("$y" + if (y == stats?.recordMin?.year) tr(" (année du record bas)", " (record low year)") else "", txt)
                }
            }
            if (expert) {
                s.monthlyIps.lastOrNull { it.z != null }?.let { m ->
                    Spacer(Modifier.height(6.dp))
                    Text(tr("Indicateur mensuel (IPS) de ${m.month.format(monthFmt)} :", "Monthly indicator (SPLI) for ${m.month.format(monthFmt)}:"), style = MaterialTheme.typography.bodyMedium)
                    m.cls?.let { NappePill(it, Modifier.padding(top = 4.dp)) }
                }
            }
        }

        SectionCard(
            tr("Comparaison avec les années passées", "Comparison with past years"),
            subtitle = stats?.let { tr("Bandes de couleur : ${it.referenceYears} années de mesure (fenêtre de ±${PiezoStats.WINDOW} jours)", "Colour bands: ${it.referenceYears} years of measurements (window of ±${PiezoStats.WINDOW} days)") },
        ) {
            if (stats == null) {
                Text(if (s.loading != null) tr("Disponible après le téléchargement de l'historique.", "Available once the history has been downloaded.") else tr("Pas d'historique publié pour ce piézomètre.", "No history published for this piezometer."), style = MaterialTheme.typography.bodyMedium)
            } else {
                val curves = s.selectedYears.sortedDescending().mapIndexed { i, y ->
                    val emph = y == today.year
                    YearCurve(y, PiezoStats.yearCurve(s.daily, y), if (emph) MaterialTheme.colorScheme.onSurface else YEAR_COLORS[i % YEAR_COLORS.size], emphasized = emph)
                }
                SituationChart(envelope = stats.envelope, curves = curves, thresholds = emptyList(), todayKey = PiezoStats.dayKey(today))
                Text(tr("Toucher ou glisser : valeurs de chaque année à cette date.", "Tap or drag: each year's values on that date."), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                NappeLegend(Modifier.padding(top = 6.dp))
                Spacer(Modifier.height(8.dp))
                Text(tr("Années affichées", "Years shown"), style = MaterialTheme.typography.titleSmall)
                val colorOf = curves.associate { it.year to it.color }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    s.years.forEach { y ->
                        val sel = y in s.selectedYears
                        FilterChip(
                            selected = sel,
                            onClick = { vm.toggleYear(y) },
                            label = { Text(y.toString() + if (y == stats.recordMin?.year) " ▼" else "") },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = (colorOf[y] ?: Palette.Canard).copy(alpha = 0.22f)),
                            leadingIcon = if (sel) {
                                { Box(Modifier.width(10.dp).height(4.dp).background(colorOf[y] ?: Palette.Canard, RoundedCornerShape(2.dp))) }
                            } else {
                                null
                            },
                        )
                    }
                }
                Text(
                    tr("▼ = année du niveau le plus bas jamais mesuré.", "▼ = year of the lowest level ever measured."),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline, modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        Text(
            tr("Classes calculées par HydroScope sur le modèle des bulletins de situation du BRGM (quantiles 10, 20, 40, 60, 80, 90 %) ; ", "Classes calculated by HydroScope on the model of BRGM situation bulletins (quantiles 10, 20, 40, 60, 80, 90%); ") +
                tr("elles peuvent différer légèrement des cartes officielles. Ce n'est pas une restriction d'usage de l'eau.", "they may differ slightly from the official maps. This is not a water-use restriction."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp).navigationBarsPadding(),
        )
    }
}

// ---------------------------------------------------------------------------------- Chronique

@Composable
private fun ChroniqueTab(vm: PiezoViewModel, p: Piezometer, s: PiezoUiState, expert: Boolean) {
    val container = LocalAppContainer.current
    val entitlement by container.premium.entitlement.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val capture = rememberChartCapture()
    val colors = imageColors()
    val today = LocalDate.now(Zones.PARIS)
    val hourly = s.range == ChronRange.TR && s.realtime.isNotEmpty()
    // Droits : jamais de niveau antérieur à la fenêtre gratuite, même en cache.
    val freeFrom = entitlement.historyStart(fr.hydroscope.core.model.premium.HistoryKind.PIEZOMETRY, today)
    val range = if (freeFrom != null && (s.range == ChronRange.Y5 || s.range == ChronRange.ALL)) ChronRange.Y1 else s.range
    val points = remember(range, s.daily, s.realtime) {
        fun day(d: LocalDate) = d.toEpochDay() * 86400.0
        when (range) {
            ChronRange.TR -> s.realtime.map { XY(it.time.epochSecond.toDouble(), it.level) }.ifEmpty {
                s.daily.filter { it.day >= today.minusDays(30) }.map { XY(day(it.day), it.value) }
            }
            ChronRange.Y1 -> s.daily.filter { it.day >= today.minusYears(1) }.map { XY(day(it.day), it.value) }
            ChronRange.Y5 -> s.daily.filter { it.day >= today.minusYears(5) }.map { XY(day(it.day), it.value) }
            ChronRange.ALL -> s.daily.map { XY(day(it.day), it.value) }
        }
    }
    val fmtX: (Double) -> String = { x ->
        if (hourly) FrenchDates.dateTime(java.time.Instant.ofEpochSecond(x.toLong()), Zones.PARIS)
        else FrenchDates.day(LocalDate.ofEpochDay((x / 86400).toLong()))
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChronRange.entries.forEach { r ->
                val locked = freeFrom != null && (r == ChronRange.Y5 || r == ChronRange.ALL)
                FilterChip(
                    selected = range == r,
                    onClick = { vm.setRange(r) },
                    label = { Text(r.label) },
                    leadingIcon = if (locked) {
                        { Icon(Icons.Outlined.Lock, contentDescription = "Premium", modifier = Modifier.size(16.dp)) }
                    } else null,
                )
            }
        }
        LineChart(
            points = points,
            xAxis = remember(hourly) { if (hourly) TimeAxis(Zones.PARIS, withTime = true) else TimeAxis(ZoneOffset.UTC, withTime = false) },
            yFormatter = FrenchFormat::height,
            unit = "m NGF",
            modifier = capture.modifier.padding(horizontal = 8.dp),
            height = 280.dp,
            gapThreshold = if (hourly) 6 * 3600.0 else 5 * 86400.0,
            highlightLast = !expert,
            description = tr("Chronique des niveaux de la nappe", "Groundwater level record"),
        )
        Text(
            tr("Toucher ou glisser un doigt : valeur · deux doigts : zoom", "Tap or drag one finger: value · two fingers: zoom") +
                if (s.range == ChronRange.TR && s.realtime.isEmpty()) tr(" · pas de temps réel publié pour ce piézomètre (niveaux journaliers)", " · no real-time data published for this piezometer (daily levels)") else "",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        if (points.isNotEmpty()) {
            val mn = points.minBy { it.y }
            val mx = points.maxBy { it.y }
            SectionCard(tr("Sur la période", "Over the period")) {
                KeyValue(tr("Minimum", "Minimum"), "${h(mn.y)} m NGF · ${fmtX(mn.x)}")
                KeyValue(tr("Maximum", "Maximum"), "${h(mx.y)} m NGF · ${fmtX(mx.x)}")
                KeyValue(tr("Battement", "Range"), "${h(mx.y - mn.y)} m")
                KeyValue(tr("Nombre de mesures", "Number of measurements"), "${points.size}")
            }
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp).navigationBarsPadding(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(onClick = {
                    scope.launch {
                        capture.share(
                            context, colors,
                            title = tr("Nappe · ${p.name}", "Groundwater · ${p.name}") + (p.departement?.let { " ($it)" } ?: ""),
                            subtitle = tr("Niveau (m NGF) · ${s.range.label} · ${p.nappeShort ?: p.bssId}", "Level (m NGF) · ${s.range.label} · ${p.nappeShort ?: p.bssId}"),
                            source = tr("Source : ADES (BRGM) via Hub'Eau Piézométrie (${p.bssId}), ", "Source: ADES (BRGM) via Hub'Eau Piezometry (${p.bssId}), ") +
                                (if (hourly) tr("mesures temps réel brutes", "raw real-time measurements") else tr("niveaux journaliers", "daily levels")) +
                                tr(". Consulté le ${FrenchDates.dateTime(java.time.Instant.now(), Zones.PARIS)}.", ". Accessed on ${FrenchDates.dateTime(java.time.Instant.now(), Zones.PARIS)}."),
                            fileName = "${p.bssId}_${s.range.name}.png",
                        )
                    }
                }) { Icon(Icons.Outlined.Image, null); Text(tr("  Partager l'image", "  Share image")) }
                if (expert) {
                    OutlinedButton(onClick = {
                        scope.launch {
                            if (!container.premium.guard(fr.hydroscope.core.model.premium.PremiumFeature.CSV_EXPORT, fr.hydroscope.app.premium.LimitPrompt.CSV_EXPORT)) return@launch
                            val f = CsvExport.write(
                                context, "${p.bssId}_${s.range.name}.csv",
                                listOf("date", "niveau_m_ngf"),
                                points.asSequence().map { listOf(fmtX(it.x), CsvExport.number(it.y, 3)) },
                            )
                            CsvExport.share(context, f, tr("${p.name} – niveaux ${s.range.label}", "${p.name} – levels ${s.range.label}"))
                        }
                    }) { Icon(Icons.Outlined.FileDownload, null); Text(tr("  Exporter en CSV", "  Export as CSV")); fr.hydroscope.app.feature.premium.PremiumLabel() }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------- Statistiques

@Composable
private fun PiezoStatsTab(s: PiezoUiState) {
    val st = s.stats
    val today = LocalDate.now(Zones.PARIS)
    val entitlement by LocalAppContainer.current.premium.entitlement.collectAsStateWithLifecycle()
    val adv = entitlement.allows(fr.hydroscope.core.model.premium.PremiumFeature.ADVANCED_GROUNDWATER_STATS)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        if (st == null) {
            Text(
                if (s.loading != null) tr("Statistiques disponibles après le téléchargement de l'historique.", "Statistics available once the history has been downloaded.") else tr("Pas d'historique publié pour ce piézomètre.", "No history published for this piezometer."),
                modifier = Modifier.padding(20.dp),
            )
            return@Column
        }
        fun d(iso: String?) = iso?.let { runCatching { FrenchDates.day(LocalDate.parse(it)) }.getOrNull() } ?: "—"
        SectionCard(tr("Caractéristiques", "Characteristics"), subtitle = tr("Années complètes : ${st.period.label}", "Complete years: ${st.period.label}")) {
            KeyValue(tr("Chronique", "Record"), "${d(st.firstDate)} → ${d(st.lastDate)}")
            st.mean?.let { KeyValue(tr("Niveau moyen", "Mean level"), "${h(it)} m NGF") }
            st.recordMin?.let { KeyValue(tr("Plus bas niveau mesuré", "Lowest level measured"), "${h(it.value)} m · ${d(it.date)}", valueColor = NappeColors.classes[0]) }
            st.recordMax?.let { KeyValue(tr("Plus haut niveau mesuré", "Highest level measured"), "${h(it.value)} m · ${d(it.date)}", valueColor = NappeColors.classes[6]) }
            st.meanAnnualAmplitude?.let { KeyValue(tr("Battement annuel moyen", "Mean annual range"), "${h(it)} m") }
        }

        SectionCard(tr("Indicateur mensuel – 24 derniers mois", "Monthly indicator – last 24 months"), subtitle = tr("Niveau moyen du mois comparé au même mois des autres années (IPS)", "Mean level of the month compared with the same month in other years (SPLI)")) {
            s.monthlyIps.chunked(12).forEach { row ->
                Text(
                    row.first().month.year.toString() + if (row.last().month.year != row.first().month.year) "–${row.last().month.year}" else "",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    row.forEach { m ->
                        val c = m.cls
                        Box(
                            Modifier.weight(1f).aspectRatio(0.8f)
                                .background(c?.let { NappeColors.of(it) } ?: MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(4.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                m.month.format(DateTimeFormatter.ofPattern("MMMMM", fr.hydroscope.core.model.i18n.Lang.locale)).uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (c == null || c == NappeClass.MOD_BAS || c == NappeClass.NORMAL || c == NappeClass.MOD_HAUT) Color.Black.copy(alpha = 0.7f) else Color.White,
                            )
                        }
                    }
                }
            }
            Text(tr("Case grise : mois sans assez de mesures (moins de 15 jours) ou sans référence.", "Grey cell: month without enough measurements (fewer than 15 days) or without reference."), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
            NappeLegend(Modifier.padding(top = 6.dp))
        }

        if (st.annualMinima.isNotEmpty() && !adv) {
            SectionCard(tr("Années les plus basses", "Lowest years")) {
                fr.hydroscope.app.feature.premium.PremiumHint(
                    tr("Classement interannuel des niveaux les plus bas avec HydroScope Premium.", "Year-on-year ranking of the lowest levels with HydroScope Premium."),
                    fr.hydroscope.app.premium.LimitPrompt.ADVANCED_STATS,
                )
            }
        }
        if (st.annualMinima.isNotEmpty() && adv) {
            SectionCard(tr("Années les plus basses", "Lowest years"), subtitle = tr("Minimum annuel (années complètes)", "Annual minimum (complete years)")) {
                TableRow(listOf(tr("Rang · année", "Rank · year"), tr("Minimum (m NGF)", "Minimum (m NGF)"), tr("Date", "Date")), header = true, weights = listOf(1.1f, 1.1f, 1f))
                HorizontalDivider()
                st.annualMinima.take(10).forEachIndexed { i, y ->
                    TableRow(
                        listOf("${i + 1}. ${y.year}", h(y.value), runCatching { LocalDate.parse(y.date).format(shortDay) }.getOrDefault(y.date)),
                        weights = listOf(1.1f, 1.1f, 1f),
                    )
                }
                s.daily.filter { it.day.year == today.year }.minByOrNull { it.value }?.let { c ->
                    val rank = st.annualMinima.count { it.value < c.value } + 1
                    Text(
                        tr("${today.year} (en cours) : minimum ${h(c.value)} m le ${c.day.format(shortDay)}, ", "${today.year} (in progress): minimum ${h(c.value)} m on ${c.day.format(shortDay)}, ") +
                            tr("soit le $rank${if (rank == 1) "er" else "e"} plus bas sur ${st.annualMinima.size + 1} années.", "ranking #$rank lowest out of ${st.annualMinima.size + 1} years."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(24.dp).navigationBarsPadding())
    }
}

// ---------------------------------------------------------------------------------- Infos

@Composable
private fun PiezoInfoTab(p: Piezometer) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        RestrictionsCard(p.latitude, p.longitude, zoneType = "SOU")
        SectionCard(tr("Piézomètre", "Piezometer")) {
            KeyValue(tr("Commune", "Town"), p.name + (p.departement?.let { " ($it)" } ?: ""))
            p.nomDepartement?.let { KeyValue(tr("Département", "Département"), it) }
            p.codeBss?.let { KeyValue(tr("Code BSS", "BSS code"), it) }
            KeyValue(tr("Identifiant", "Identifier"), p.bssId)
            p.libelle?.let { KeyValue(tr("Ouvrage", "Borehole"), it) }
            p.nappe?.let { KeyValue(tr("Nappe (masse d'eau)", "Aquifer (water body)"), it) }
            p.altitude?.let { KeyValue(tr("Altitude du sol", "Ground altitude"), "${h(it)} m NGF") }
            p.firstDate?.let { a -> KeyValue(tr("Mesures", "Measurements"), "${runCatching { FrenchDates.day(LocalDate.parse(a)) }.getOrDefault(a)} → ${p.lastDate?.let { runCatching { FrenchDates.day(LocalDate.parse(it)) }.getOrDefault(it) } ?: "…"}") }
            p.measures?.let { KeyValue(tr("Nombre de mesures", "Number of measurements"), "$it") }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                val lat = p.latitude
                val lon = p.longitude
                if (lat != null && lon != null) {
                    Button(onClick = {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, "geo:$lat,$lon?q=$lat,$lon(${android.net.Uri.encode(p.name)})".toUri())) }
                    }) { Icon(Icons.Outlined.Map, null); Text(tr("  Plans", "  Maps")) }
                }
                TextButton(onClick = {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, "https://ades.eaufrance.fr/Fiche/PtEau?Code=${p.bssId}".toUri())) }
                }) { Text(tr("Fiche ADES", "ADES record")) }
            }
        }
        SectionCard(tr("Comprendre", "Understand")) {
            Text(
                tr("Un piézomètre est un forage qui mesure la profondeur de l'eau souterraine. « m sous le sol » : distance entre le sol et l'eau ", "A piezometer is a borehole that measures the depth of groundwater. “m below ground”: distance between the ground and the water ") +
                    tr("(plus elle est grande, plus la nappe est basse). « m NGF » : altitude du niveau d'eau.", "(the larger it is, the lower the aquifer). “m NGF”: altitude of the water level."),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Text(
            tr("Source : ADES (BRGM) via Hub'Eau – API Piézométrie. Les mesures temps réel sont brutes et peuvent être corrigées ensuite.", "Source: ADES (BRGM) via Hub'Eau – Piezometry API. Real-time measurements are raw and may be corrected later."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(20.dp).navigationBarsPadding(),
        )
    }
}
