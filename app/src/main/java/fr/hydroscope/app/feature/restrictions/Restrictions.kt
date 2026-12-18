package fr.hydroscope.app.feature.restrictions

import fr.hydroscope.core.model.i18n.tr
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import fr.hydroscope.app.ui.LocalAppContainer
import fr.hydroscope.app.util.shortCause
import fr.hydroscope.core.common.FrenchDates
import fr.hydroscope.core.common.Zones
import fr.hydroscope.core.designsystem.EtatColors
import fr.hydroscope.core.designsystem.readable
import fr.hydroscope.core.designsystem.KeyValue
import fr.hydroscope.core.designsystem.SectionCard
import fr.hydroscope.data.hubeau.VigiEauResult
import fr.hydroscope.data.hubeau.VigiEauZone
import java.time.Instant
import java.time.LocalDate

/** Libellés des niveaux publiés par VigiEau (texte officiel, sans interprétation). */
private fun levelLabel(code: String?): String = when (code?.lowercase()) {
    "vigilance" -> tr("Vigilance", "Vigilance")
    "alerte" -> tr("Alerte", "Alert")
    "alerte_renforcee" -> tr("Alerte renforcée", "Heightened alert")
    "crise" -> tr("Crise", "Crisis")
    null -> tr("Niveau non précisé", "Level not specified")
    else -> code
}

/** Couleurs HydroScope croissantes avec la gravité (repère visuel, pas la charte VigiEau). */
private fun levelColor(code: String?): Color = when (code?.lowercase()) {
    "vigilance" -> Color(0xFFE8C547)
    "alerte" -> Color(0xFFE39B17)
    "alerte_renforcee" -> Color(0xFFD7301F)
    "crise" -> Color(0xFF7A1020)
    else -> Color(0xFF8A9198)
}

private fun day(s: String?): String? = s?.take(10)?.let { runCatching { FrenchDates.day(LocalDate.parse(it)) }.getOrNull() ?: it }

/**
 * Restrictions d'usage de l'eau en vigueur au point donné (VigiEau, eaux superficielles ou
 * souterraines). Information officielle, toujours gratuite ; HydroScope n'en déduit rien.
 */
@Composable
fun RestrictionsCard(lat: Double?, lon: Double?, zoneType: String = "SUP") {
    if (lat == null || lon == null) return
    val c = LocalAppContainer.current
    val ctx = LocalContext.current
    var result by remember(lat, lon, zoneType) { mutableStateOf<Result<VigiEauResult>?>(null) }
    val fetchedAt = remember(lat, lon, zoneType) { mutableStateOf<Instant?>(null) }
    LaunchedEffect(lat, lon, zoneType) {
        result = runCatching { c.vigieau.zonesAt(lon, lat, zoneType) }
        fetchedAt.value = Instant.now()
    }
    val ressource = if (zoneType == "SOU") tr("eaux souterraines", "groundwater") else tr("eaux superficielles (rivières)", "surface water (rivers)")
    SectionCard(tr("Restrictions d'eau", "Water restrictions"), subtitle = tr("Arrêtés sécheresse en vigueur · $ressource", "Drought orders in force · $ressource")) {
        val r = result
        when {
            r == null -> LinearProgressIndicator()
            r.isFailure -> Text(
                tr("Restrictions indisponibles pour le moment (VigiEau : ${r.exceptionOrNull()!!.shortCause()}).", "Restrictions unavailable for now (VigiEau: ${r.exceptionOrNull()!!.shortCause()})."),
                style = MaterialTheme.typography.bodySmall, color = EtatColors.Basses.readable(),
            )
            else -> when (val v = r.getOrThrow()) {
                is VigiEauResult.NoZone -> NoRestriction()
                is VigiEauResult.Zones -> if (v.zones.isEmpty()) NoRestriction() else v.zones.forEach { ZoneBlock(it) }
            }
        }
        Row {
            TextButton(onClick = { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, "https://vigieau.gouv.fr".toUri())) } }) {
                Text(tr("Vérifier sur VigiEau", "Check on VigiEau"))
            }
        }
        Text(
            tr("Source : VigiEau (ministère de la Transition écologique)", "Source: VigiEau (French Ministry of Ecological Transition)") +
                (fetchedAt.value?.let { tr(", consulté le ${FrenchDates.dateTime(it, Zones.PARIS)}", ", accessed on ${FrenchDates.dateTime(it, Zones.PARIS)}") } ?: "") +
                tr(". Les restrictions s'appliquent par zone d'alerte ; seul l'arrêté préfectoral fait foi.", ". Restrictions apply by alert zone; only the prefectoral order is legally binding."),
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun NoRestriction() {
    Text(
        tr("Aucune restriction en vigueur signalée par VigiEau à cet endroit.", "No restriction in force reported by VigiEau at this location."),
        style = MaterialTheme.typography.bodyMedium,
    )
}

@Composable
private fun ZoneBlock(z: VigiEauZone) {
    val ctx = LocalContext.current
    var all by rememberSaveable(z.code) { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 4.dp)) {
        Box(Modifier.size(12.dp).background(levelColor(z.niveauGravite), CircleShape))
        Spacer(Modifier.width(8.dp))
        Text(levelLabel(z.niveauGravite), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
    }
    z.nom?.let { KeyValue(tr("Zone d'alerte", "Alert zone"), it + (z.departement?.let { d -> " ($d)" } ?: "")) }
    if (z.arreteDebut != null || z.arreteFin != null) {
        KeyValue(tr("Arrêté", "Order"), listOfNotNull(day(z.arreteDebut)?.let { tr("du $it", "from $it") }, day(z.arreteFin)?.let { tr("au $it", "to $it") }).joinToString(" "))
    }
    if (z.usages.isNotEmpty()) {
        val shown = if (all) z.usages else z.usages.take(4)
        Text(tr("Usages restreints (${z.usages.size})", "Restricted uses (${z.usages.size})"), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp))
        shown.forEach { u ->
            Column(Modifier.padding(vertical = 3.dp)) {
                Text(u.nom, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                u.description?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
        }
        if (z.usages.size > 4) TextButton(onClick = { all = !all }) { Text(if (all) tr("Voir moins", "See less") else tr("Voir les ${z.usages.size} usages", "See the ${z.usages.size} uses")) }
    }
    z.arretePdf?.let { url ->
        TextButton(onClick = { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) } }) { Text(tr("Lire l'arrêté (PDF)", "Read the order (PDF)")) }
    }
}
