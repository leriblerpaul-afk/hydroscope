package fr.hydroscope.app.feature.station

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
        SectionCard("Station") {
            KeyValue("Libellé", st.label)
            st.riverLabel?.let { r -> KeyValue("Cours d'eau", FrenchFormat.placeName(r) + (st.riverCode?.let { " ($it)" } ?: "")) }
            st.communeLabel?.let { c -> KeyValue("Commune", FrenchFormat.placeName(c) + (st.communeCode?.let { " ($it)" } ?: "")) }
            st.departmentLabel?.let { d -> KeyValue("Département", FrenchFormat.placeName(d) + (st.departmentCode?.let { " ($it)" } ?: "")) }
            st.regionLabel?.let { KeyValue("Région", FrenchFormat.placeName(it)) }
            KeyValue("Code station (temps réel)", st.id.code)
            KeyValue("Code site (données élaborées)", st.siteCode ?: FrenchFormat.MISSING)
            val grandeurs = listOfNotNull(
                "Hauteur".takeIf { state.height?.latest != null },
                "Débit".takeIf { state.discharge?.latest != null || state.daily.isNotEmpty() },
            )
            if (grandeurs.isNotEmpty()) KeyValue("Grandeurs publiées", grandeurs.joinToString(" et "))
            st.active?.let { KeyValue("En service", if (it) "Oui" else "Non") }
            st.stationType?.let { KeyValue("Type de station", it) }
        }
        SectionCard("Localisation") {
            val loc = st.location
            if (loc != null) {
                KeyValue("Latitude (WGS84)", FrenchFormat.number(loc.latitude, 5))
                KeyValue("Longitude (WGS84)", FrenchFormat.number(loc.longitude, 5))
            }
            st.altitudeM?.let { KeyValue("Altitude de référence", "${FrenchFormat.number(it, 1)} m") }
            if (loc != null) {
                Button(onClick = { openInMaps(context, state) }, modifier = Modifier.padding(top = 8.dp)) {
                    Icon(Icons.Outlined.Map, null)
                    Text("  Ouvrir dans Maps")
                }
            } else {
                Text("Coordonnées non publiées dans le référentiel.", style = MaterialTheme.typography.bodySmall)
            }
        }
        SectionCard("Site hydrométrique") {
            if (site == null) {
                Text(
                    if (st.siteCode == null) "Aucun site hydrométrique associé à cette station." else "Informations du site indisponibles (connexion ?).",
                    style = MaterialTheme.typography.bodySmall,
                )
            } else {
                KeyValue("Libellé", site.label)
                site.catchmentAreaKm2?.let { KeyValue("Surface du bassin versant", FrenchFormat.areaKm2(it)) }
                site.hydroYearFirstMonth?.let { KeyValue("Début de l'année hydrologique", FrenchDates.monthName(it)) }
                site.lowFlowYearFirstMonth?.let { KeyValue("Début de l'année d'étiage", FrenchDates.monthName(it)) }
                (site.generalInfluenceComment ?: site.generalInfluenceCode?.toString())?.let { KeyValue("Influence générale", it) }
            }
        }
        SectionCard("Période couverte") {
            st.openedOn?.let { KeyValue("Ouverture de la station", FrenchDates.day(it)) }
            st.closedOn?.let { KeyValue("Fermeture", FrenchDates.day(it)) }
            when (val s = stats.stats) {
                is StationStats.Discharge -> {
                    val a = s.stats.firstDate
                    val b = s.stats.lastDate
                    if (a != null && b != null) KeyValue("Débits journaliers (QmnJ)", "${FrenchDates.day(a)} → ${FrenchDates.day(b)}")
                    KeyValue("Années complètes", s.stats.period.label)
                }
                is StationStats.Height -> {
                    val a = s.stats.firstDate
                    val b = s.stats.lastDate
                    if (a != null && b != null) KeyValue("Hauteurs (HIXnJ)", "${FrenchDates.day(a)} → ${FrenchDates.day(b)}")
                }
                null -> Text(
                    if (stats.loading != null) "Calcul en cours…" else "La période de données s'affiche une fois les statistiques calculées.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        SectionCard("Dernières mesures transmises") {
            LastObs("Débit", state.latestDischargeObs, state)
            LastObs("Hauteur", state.latestHeightObs, state)
            if (state.latestDischargeObs == null && state.latestHeightObs == null) {
                Text("Aucune mesure temps réel sur 30 jours.", style = MaterialTheme.typography.bodySmall)
            }
            state.lastRealtimeSync?.let { KeyValue("Récupérées", FrenchDates.relative(it, state.now, state.zone)) }
        }
        st.comment?.takeIf { it.isNotBlank() }?.let {
            SectionCard("Commentaire du producteur") { Text(it, style = MaterialTheme.typography.bodyMedium) }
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
            details.joinToString(" · ") + " · valeur d'origine ${FrenchFormat.number(o.originalValue, 0)} ${o.originalUnit.symbol}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
