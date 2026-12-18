package fr.hydroscope.app.feature.nappes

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

private val EXPERT_TABS = listOf("Situation", "Chronique", "Statistiques", "Infos")
private val PUBLIC_TABS = listOf("Situation", "Évolution", "Infos")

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
        ScreenScaffold(title = "Nappe", onBack = onBack) { pad ->
            if (s.notFound) ErrorState("Ce piézomètre est introuvable dans le référentiel Hub'Eau.", Modifier.padding(pad))
            else LoadingState("Chargement du piézomètre…", Modifier.padding(pad))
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
                "Situation" -> SituationTab(vm, s, expert)
                "Chronique", "Évolution" -> ChroniqueTab(vm, p, s, expert)
                "Statistiques" -> PiezoStatsTab(s)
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
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Retour", tint = Color.White) }
                Column(Modifier.weight(1f)) {
                    Text(
                        "Nappe · ${p.name}" + (p.departement?.let { " ($it)" } ?: ""),
                        style = MaterialTheme.typography.headlineSmall, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(p.nappeShort ?: (p.codeBss ?: p.bssId), style = MaterialTheme.typography.bodySmall, color = white85, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = onToggleReadingMode) {
                    Icon(
                        if (expert) Icons.Outlined.Science else Icons.Outlined.School,
                        contentDescription = if (expert) "Mode expert actif, passer en mode grand public" else "Mode grand public actif, passer en mode expert",
                        tint = Color.White,
                    )
                }
                IconButton(onClick = onToggleFollow) {
                    Icon(
                        if (followed) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        contentDescription = if (followed) "Retirer de mes nappes" else "Ajouter à mes nappes",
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
                            Text(" m sous le sol", style = MaterialTheme.typography.titleSmall, color = white85, modifier = Modifier.padding(bottom = 6.dp))
                        }
                        Text(
                            "${h(l.level)} m NGF" + (s.change7d?.let { " · ${formatChange(it)} en 7 j" } ?: ""),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = Color.White,
                        )
                    } else {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(l?.let { h(it.level) } ?: "—", style = BigNumberStyle, color = Color.White)
                            Text(" m NGF", style = MaterialTheme.typography.titleSmall, color = white85, modifier = Modifier.padding(bottom = 6.dp))
                        }
                        s.change7d?.let { Text("${formatChange(it)} en 7 j", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = Color.White) }
                    }
                }
                s.situation?.let { NappePill(it.cls, Modifier.background(Color.White.copy(alpha = 0.92f), RoundedCornerShape(50)), onLightBackground = true) }
            }
            Text(
                when {
                    l == null && s.loading != null -> "Recherche des mesures…"
                    l == null -> "Aucune mesure enregistrée"
                    l.realtime -> "Mesure ${FrenchDates.relative(l.time, java.time.Instant.now(), Zones.PARIS)} · temps réel brut"
                    else -> "Dernier niveau journalier : ${FrenchDates.day(l.time.atZone(ZoneOffset.UTC).toLocalDate())}"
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
        SectionCard("Où en est la nappe ?") {
            val sit = s.situation
            when {
                sit != null -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Niveau ", style = MaterialTheme.typography.bodyLarge)
                        NappePill(sit.cls)
                        Text(" pour la saison", style = MaterialTheme.typography.bodyLarge)
                    }
                    val q = sit.quantile
                    Text(
                        if (q < 0.5) "Plus bas que ${FrenchFormat.number((1 - q) * 100, 0)} % des années passées à la même date."
                        else "Plus haut que ${FrenchFormat.number(q * 100, 0)} % des années passées à la même date.",
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                stats == null && s.loading != null -> Text("La situation s'affiche une fois l'historique téléchargé.", style = MaterialTheme.typography.bodyMedium)
                s.latest == null -> Text("Aucune mesure disponible pour situer le niveau.", style = MaterialTheme.typography.bodyMedium)
                else -> Text(
                    "Historique insuffisant à cette date pour situer le niveau (moins de ${PiezoStats.MIN_YEARS} années de mesure).",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (s.comparisons.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text("Par rapport au ${today.format(dayMonthFmt)} de…", style = MaterialTheme.typography.titleSmall)
                s.comparisons.forEach { (y, d) ->
                    val txt = when {
                        d > 0.005 -> "${h(d)} m plus haut"
                        d < -0.005 -> "${h(-d)} m plus bas"
                        else -> "au même niveau"
                    }
                    KeyValue("$y" + if (y == stats?.recordMin?.year) " (année du record bas)" else "", txt)
                }
            }
            if (expert) {
                s.monthlyIps.lastOrNull { it.z != null }?.let { m ->
                    Spacer(Modifier.height(6.dp))
                    Text("Indicateur mensuel (IPS) de ${m.month.format(monthFmt)} :", style = MaterialTheme.typography.bodyMedium)
                    m.cls?.let { NappePill(it, Modifier.padding(top = 4.dp)) }
                }
            }
        }

        SectionCard(
            "Comparaison avec les années passées",
            subtitle = stats?.let { "Bandes de couleur : ${it.referenceYears} années de mesure (fenêtre de ±${PiezoStats.WINDOW} jours)" },
        ) {
            if (stats == null) {
                Text(if (s.loading != null) "Disponible après le téléchargement de l'historique." else "Pas d'historique publié pour ce piézomètre.", style = MaterialTheme.typography.bodyMedium)
            } else {
                val curves = s.selectedYears.sortedDescending().mapIndexed { i, y ->
                    val emph = y == today.year
                    YearCurve(y, PiezoStats.yearCurve(s.daily, y), if (emph) MaterialTheme.colorScheme.onSurface else YEAR_COLORS[i % YEAR_COLORS.size], emphasized = emph)
                }
                SituationChart(envelope = stats.envelope, curves = curves, thresholds = emptyList(), todayKey = PiezoStats.dayKey(today))
                Text("Toucher ou glisser : valeurs de chaque année à cette date.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                NappeLegend(Modifier.padding(top = 6.dp))
                Spacer(Modifier.height(8.dp))
                Text("Années affichées", style = MaterialTheme.typography.titleSmall)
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
                    "▼ = année du niveau le plus bas jamais mesuré.",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline, modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        Text(
            "Classes calculées par HydroScope sur le modèle des bulletins de situation du BRGM (quantiles 10, 20, 40, 60, 80, 90 %) ; " +
                "elles peuvent différer légèrement des cartes officielles. Ce n'est pas une restriction d'usage de l'eau.",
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
            description = "Chronique des niveaux de la nappe",
        )
        Text(
            "Toucher ou glisser un doigt : valeur · deux doigts : zoom" +
                if (s.range == ChronRange.TR && s.realtime.isEmpty()) " · pas de temps réel publié pour ce piézomètre (niveaux journaliers)" else "",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        if (points.isNotEmpty()) {
            val mn = points.minBy { it.y }
            val mx = points.maxBy { it.y }
            SectionCard("Sur la période") {
                KeyValue("Minimum", "${h(mn.y)} m NGF · ${fmtX(mn.x)}")
                KeyValue("Maximum", "${h(mx.y)} m NGF · ${fmtX(mx.x)}")
                KeyValue("Battement", "${h(mx.y - mn.y)} m")
                KeyValue("Nombre de mesures", "${points.size}")
            }
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp).navigationBarsPadding(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(onClick = {
                    scope.launch {
                        capture.share(
                            context, colors,
                            title = "Nappe · ${p.name}" + (p.departement?.let { " ($it)" } ?: ""),
                            subtitle = "Niveau (m NGF) · ${s.range.label} · ${p.nappeShort ?: p.bssId}",
                            source = "Source : ADES (BRGM) via Hub'Eau Piézométrie (${p.bssId}), " +
                                (if (hourly) "mesures temps réel brutes" else "niveaux journaliers") +
                                ". Consulté le ${FrenchDates.dateTime(java.time.Instant.now(), Zones.PARIS)}.",
                            fileName = "${p.bssId}_${s.range.name}.png",
                        )
                    }
                }) { Icon(Icons.Outlined.Image, null); Text("  Partager l'image") }
                if (expert) {
                    OutlinedButton(onClick = {
                        scope.launch {
                            if (!container.premium.guard(fr.hydroscope.core.model.premium.PremiumFeature.CSV_EXPORT, fr.hydroscope.app.premium.LimitPrompt.CSV_EXPORT)) return@launch
                            val f = CsvExport.write(
                                context, "${p.bssId}_${s.range.name}.csv",
                                listOf("date", "niveau_m_ngf"),
                                points.asSequence().map { listOf(fmtX(it.x), CsvExport.number(it.y, 3)) },
                            )
                            CsvExport.share(context, f, "${p.name} – niveaux ${s.range.label}")
                        }
                    }) { Icon(Icons.Outlined.FileDownload, null); Text("  Exporter en CSV"); fr.hydroscope.app.feature.premium.PremiumLabel() }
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
                if (s.loading != null) "Statistiques disponibles après le téléchargement de l'historique." else "Pas d'historique publié pour ce piézomètre.",
                modifier = Modifier.padding(20.dp),
            )
            return@Column
        }
        fun d(iso: String?) = iso?.let { runCatching { FrenchDates.day(LocalDate.parse(it)) }.getOrNull() } ?: "—"
        SectionCard("Caractéristiques", subtitle = "Années complètes : ${st.period.label}") {
            KeyValue("Chronique", "${d(st.firstDate)} → ${d(st.lastDate)}")
            st.mean?.let { KeyValue("Niveau moyen", "${h(it)} m NGF") }
            st.recordMin?.let { KeyValue("Plus bas niveau mesuré", "${h(it.value)} m · ${d(it.date)}", valueColor = NappeColors.classes[0]) }
            st.recordMax?.let { KeyValue("Plus haut niveau mesuré", "${h(it.value)} m · ${d(it.date)}", valueColor = NappeColors.classes[6]) }
            st.meanAnnualAmplitude?.let { KeyValue("Battement annuel moyen", "${h(it)} m") }
        }

        SectionCard("Indicateur mensuel – 24 derniers mois", subtitle = "Niveau moyen du mois comparé au même mois des autres années (IPS)") {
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
            Text("Case grise : mois sans assez de mesures (moins de 15 jours) ou sans référence.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
            NappeLegend(Modifier.padding(top = 6.dp))
        }

        if (st.annualMinima.isNotEmpty() && !adv) {
            SectionCard("Années les plus basses") {
                fr.hydroscope.app.feature.premium.PremiumHint(
                    "Classement interannuel des niveaux les plus bas avec HydroScope Premium.",
                    fr.hydroscope.app.premium.LimitPrompt.ADVANCED_STATS,
                )
            }
        }
        if (st.annualMinima.isNotEmpty() && adv) {
            SectionCard("Années les plus basses", subtitle = "Minimum annuel (années complètes)") {
                TableRow(listOf("Rang · année", "Minimum (m NGF)", "Date"), header = true, weights = listOf(1.1f, 1.1f, 1f))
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
                        "${today.year} (en cours) : minimum ${h(c.value)} m le ${c.day.format(shortDay)}, " +
                            "soit le $rank${if (rank == 1) "er" else "e"} plus bas sur ${st.annualMinima.size + 1} années.",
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
        SectionCard("Piézomètre") {
            KeyValue("Commune", p.name + (p.departement?.let { " ($it)" } ?: ""))
            p.nomDepartement?.let { KeyValue("Département", it) }
            p.codeBss?.let { KeyValue("Code BSS", it) }
            KeyValue("Identifiant", p.bssId)
            p.libelle?.let { KeyValue("Ouvrage", it) }
            p.nappe?.let { KeyValue("Nappe (masse d'eau)", it) }
            p.altitude?.let { KeyValue("Altitude du sol", "${h(it)} m NGF") }
            p.firstDate?.let { a -> KeyValue("Mesures", "${runCatching { FrenchDates.day(LocalDate.parse(a)) }.getOrDefault(a)} → ${p.lastDate?.let { runCatching { FrenchDates.day(LocalDate.parse(it)) }.getOrDefault(it) } ?: "…"}") }
            p.measures?.let { KeyValue("Nombre de mesures", "$it") }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                val lat = p.latitude
                val lon = p.longitude
                if (lat != null && lon != null) {
                    Button(onClick = {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, "geo:$lat,$lon?q=$lat,$lon(${android.net.Uri.encode(p.name)})".toUri())) }
                    }) { Icon(Icons.Outlined.Map, null); Text("  Plans") }
                }
                TextButton(onClick = {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, "https://ades.eaufrance.fr/Fiche/PtEau?Code=${p.bssId}".toUri())) }
                }) { Text("Fiche ADES") }
            }
        }
        SectionCard("Comprendre") {
            Text(
                "Un piézomètre est un forage qui mesure la profondeur de l'eau souterraine. « m sous le sol » : distance entre le sol et l'eau " +
                    "(plus elle est grande, plus la nappe est basse). « m NGF » : altitude du niveau d'eau.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Text(
            "Source : ADES (BRGM) via Hub'Eau – API Piézométrie. Les mesures temps réel sont brutes et peuvent être corrigées ensuite.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(20.dp).navigationBarsPadding(),
        )
    }
}
