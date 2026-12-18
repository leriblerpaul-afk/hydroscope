package fr.hydroscope.app.feature.station

import fr.hydroscope.core.model.i18n.tr
import fr.hydroscope.app.feature.restrictions.RestrictionsCard
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import fr.hydroscope.core.common.FrenchDates
import fr.hydroscope.core.common.FrenchFormat
import fr.hydroscope.core.data.StationStats
import fr.hydroscope.core.designsystem.KeyValue
import fr.hydroscope.core.designsystem.SectionCard
import fr.hydroscope.core.model.Observation

@Composable
internal fun InfoTab(state: StationUiState, stats: StatsState) {
    val st = state.station ?: return
    val site = state.site
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        RestrictionsCard(st.location?.latitude, st.location?.longitude)
        SectionCard(tr("Station", "Station")) {
            KeyValue(tr("Libellé", "Name"), st.label)
            st.riverLabel?.let { r -> KeyValue(tr("Cours d'eau", "River"), FrenchFormat.placeName(r) + (st.riverCode?.let { " ($it)" } ?: "")) }
            st.communeLabel?.let { c -> KeyValue(tr("Commune", "Town"), FrenchFormat.placeName(c) + (st.communeCode?.let { " ($it)" } ?: "")) }
            st.departmentLabel?.let { d -> KeyValue(tr("Département", "Département"), FrenchFormat.placeName(d) + (st.departmentCode?.let { " ($it)" } ?: "")) }
            st.regionLabel?.let { KeyValue(tr("Région", "Region"), FrenchFormat.placeName(it)) }
            KeyValue(tr("Code station (temps réel)", "Station code (real time)"), st.id.code)
            KeyValue(tr("Code site (données élaborées)", "Site code (processed data)"), st.siteCode ?: FrenchFormat.MISSING)
            val grandeurs = listOfNotNull(
                tr("Hauteur", "Level").takeIf { state.height?.latest != null },
                tr("Débit", "Flow").takeIf { state.discharge?.latest != null || state.daily.isNotEmpty() },
            )
            if (grandeurs.isNotEmpty()) KeyValue(tr("Grandeurs publiées", "Published quantities"), grandeurs.joinToString(tr(" et ", " and ")))
            st.active?.let { KeyValue(tr("En service", "Active"), if (it) tr("Oui", "Yes") else tr("Non", "No")) }
            st.stationType?.let { KeyValue(tr("Type de station", "Station type"), it) }
        }
        SectionCard(tr("Localisation", "Location")) {
            val loc = st.location
            if (loc != null) {
                KeyValue(tr("Latitude (WGS84)", "Latitude (WGS84)"), FrenchFormat.number(loc.latitude, 5))
                KeyValue(tr("Longitude (WGS84)", "Longitude (WGS84)"), FrenchFormat.number(loc.longitude, 5))
            }
            st.altitudeM?.let { KeyValue(tr("Altitude de référence", "Reference altitude"), "${FrenchFormat.number(it, 1)} m") }
            if (loc != null) {
                Button(onClick = { openInMaps(context, state) }, modifier = Modifier.padding(top = 8.dp)) {
                    Icon(Icons.Outlined.Map, null)
                    Text(tr("  Ouvrir dans Maps", "  Open in Maps"))
                }
            } else {
                Text(tr("Coordonnées non publiées dans le référentiel.", "Coordinates not published in the directory."), style = MaterialTheme.typography.bodySmall)
            }
        }
        SectionCard(tr("Site hydrométrique", "Hydrometric site")) {
            if (site == null) {
                Text(
                    if (st.siteCode == null) tr("Aucun site hydrométrique associé à cette station.", "No hydrometric site linked to this station.") else tr("Informations du site indisponibles (connexion ?).", "Site information unavailable (connection?)."),
                    style = MaterialTheme.typography.bodySmall,
                )
            } else {
                KeyValue(tr("Libellé", "Name"), site.label)
                site.catchmentAreaKm2?.let { KeyValue(tr("Surface du bassin versant", "Catchment area"), FrenchFormat.areaKm2(it)) }
                site.hydroYearFirstMonth?.let { KeyValue(tr("Début de l'année hydrologique", "Start of the hydrological year"), FrenchDates.monthName(it)) }
                site.lowFlowYearFirstMonth?.let { KeyValue(tr("Début de l'année d'étiage", "Start of the low-flow year"), FrenchDates.monthName(it)) }
                (site.generalInfluenceComment ?: site.generalInfluenceCode?.toString())?.let { KeyValue(tr("Influence générale", "General influence"), it) }
            }
        }
        SectionCard(tr("Période couverte", "Period covered")) {
            st.openedOn?.let { KeyValue(tr("Ouverture de la station", "Station opened"), FrenchDates.day(it)) }
            st.closedOn?.let { KeyValue(tr("Fermeture", "Closed"), FrenchDates.day(it)) }
            when (val s = stats.stats) {
                is StationStats.Discharge -> {
                    val a = s.stats.firstDate
                    val b = s.stats.lastDate
                    if (a != null && b != null) KeyValue(tr("Débits journaliers (QmnJ)", "Daily flows (QmnJ)"), "${FrenchDates.day(a)} → ${FrenchDates.day(b)}")
                    KeyValue(tr("Années complètes", "Complete years"), s.stats.period.label)
                }
                is StationStats.Height -> {
                    val a = s.stats.firstDate
                    val b = s.stats.lastDate
                    if (a != null && b != null) KeyValue(tr("Hauteurs (HIXnJ)", "Levels (HIXnJ)"), "${FrenchDates.day(a)} → ${FrenchDates.day(b)}")
                }
                null -> Text(
                    if (stats.loading != null) tr("Calcul en cours…", "Calculating…") else tr("La période de données s'affiche une fois les statistiques calculées.", "The data period appears once the statistics are calculated."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        SectionCard(tr("Dernières mesures transmises", "Latest transmitted measurements")) {
            LastObs(tr("Débit", "Flow"), state.latestDischargeObs, state)
            LastObs(tr("Hauteur", "Level"), state.latestHeightObs, state)
            if (state.latestDischargeObs == null && state.latestHeightObs == null) {
                Text(tr("Aucune mesure temps réel sur 30 jours.", "No real-time measurement in 30 days."), style = MaterialTheme.typography.bodySmall)
            }
            state.lastRealtimeSync?.let { KeyValue(tr("Récupérées", "Retrieved"), FrenchDates.relative(it, state.now, state.zone)) }
        }
        st.comment?.takeIf { it.isNotBlank() }?.let {
            SectionCard(tr("Commentaire du producteur", "Producer's comment")) { Text(it, style = MaterialTheme.typography.bodyMedium) }
        }
        Disclaimer()
        SourcesNote(state)
        Spacer(Modifier.height(16.dp).navigationBarsPadding())
    }
}

@Composable
private fun LastObs(label: String, o: Observation?, state: StationUiState) {
    o ?: return
    KeyValue(
        label,
        "${FrenchFormat.valueWithUnit(o.quantity, o.value)} · ${FrenchDates.dateTime(o.time, state.zone)}",
    )
    val details = listOfNotNull(o.status?.label, o.qualification?.label, o.method?.label)
    if (details.isNotEmpty()) {
        Text(
            details.joinToString(" · ") + tr(" · valeur d'origine ${FrenchFormat.number(o.originalValue, 0)} ${o.originalUnit.symbol}", " · original value ${FrenchFormat.number(o.originalValue, 0)} ${o.originalUnit.symbol}"),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
