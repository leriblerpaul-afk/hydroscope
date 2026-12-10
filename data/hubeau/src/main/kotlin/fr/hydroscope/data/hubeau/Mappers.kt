package fr.hydroscope.data.hubeau

import fr.hydroscope.core.model.CodedValue
import fr.hydroscope.core.model.DailyValue
import fr.hydroscope.core.model.DataProvider
import fr.hydroscope.core.model.GeoPoint
import fr.hydroscope.core.model.HydrometricSite
import fr.hydroscope.core.model.Observation
import fr.hydroscope.core.model.Quantity
import fr.hydroscope.core.model.Station
import fr.hydroscope.core.model.StationId
import fr.hydroscope.core.model.StationKind
import fr.hydroscope.core.model.Aggregation
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneOffset

/** Conversion des structures Hub'Eau vers le modèle normalisé HydroScope. */
object HubEauMappers {

    fun parseInstant(s: String?): Instant? = s?.let {
        runCatching { Instant.parse(it) }.getOrNull()
            ?: runCatching { OffsetDateTime.parse(it).toInstant() }.getOrNull()
            ?: runCatching { LocalDate.parse(it.take(10)).atStartOfDay(ZoneOffset.UTC).toInstant() }.getOrNull()
    }

    fun parseDay(s: String?): LocalDate? = s?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() }

    fun station(d: StationDto): Station = Station(
        id = StationId(DataProvider.HUBEAU_HYDROMETRIE, d.codeStation),
        kind = StationKind.HYDROMETRIC_STATION,
        label = d.libelleStation?.trim().orEmpty().ifEmpty { d.codeStation },
        siteCode = d.codeSite,
        siteLabel = d.libelleSite,
        riverCode = d.codeCoursEau,
        riverLabel = d.libelleCoursEau,
        communeCode = d.codeCommune,
        communeLabel = d.libelleCommune,
        departmentCode = d.codeDepartement,
        departmentLabel = d.libelleDepartement,
        regionCode = d.codeRegion,
        regionLabel = d.libelleRegion,
        location = if (d.latitude != null && d.longitude != null) GeoPoint(d.latitude, d.longitude) else null,
        altitudeM = d.altitude,
        active = d.enService,
        openedOn = parseDay(d.dateOuverture),
        closedOn = parseDay(d.dateFermeture),
        stationType = d.typeStation,
        comment = d.commentaire,
        influenceCode = d.influenceLocale,
        updatedAt = parseInstant(d.dateMaj),
    )

    fun site(d: SiteDto): HydrometricSite = HydrometricSite(
        code = d.codeSite,
        label = d.libelleSite ?: d.codeSite,
        riverLabel = d.libelleCoursEau,
        catchmentAreaKm2 = d.surfaceBv?.takeIf { it > 0 },
        hydroYearFirstMonth = d.premierMoisAnneeHydro?.takeIf { it in 1..12 },
        lowFlowYearFirstMonth = d.premierMoisEtiage?.takeIf { it in 1..12 },
        generalInfluenceCode = d.influenceGenerale,
        generalInfluenceComment = d.commentaireInfluenceGenerale,
        location = if (d.latitude != null && d.longitude != null) GeoPoint(d.latitude, d.longitude) else null,
    )

    /** Une observation sans valeur ou sans date valide est ignorée, jamais remplacée par zéro. */
    fun observationTr(d: ObservationTrDto, quantity: Quantity, fallbackStation: String, acquiredAt: Instant): Observation? {
        val raw = d.resultatObs ?: return null
        val t = parseInstant(d.dateObs) ?: return null
        val unit = Units.trUnit(quantity)
        return Observation(
            provider = DataProvider.HUBEAU_HYDROMETRIE,
            stationCode = d.codeStation ?: fallbackStation,
            quantity = quantity,
            aggregation = Aggregation.INSTANTANEOUS,
            time = t,
            value = Units.toNormalized(raw, unit),
            originalValue = raw,
            originalUnit = unit,
            qualification = d.codeQualification?.let { CodedValue(it, d.libelleQualification) },
            status = d.codeStatut?.let { CodedValue(it, d.libelleStatut) },
            method = d.codeMethode?.let { CodedValue(it, d.libelleMethode) },
            continuity = d.codeContinuite?.let { CodedValue(it, d.libelleContinuite) },
            acquiredAt = acquiredAt,
        )
    }

    fun observationElab(d: ObservationElabDto, q: ElabQuantity, fallbackEntity: String, acquiredAt: Instant): Observation? {
        val raw = d.resultatObsElab ?: return null
        val day = parseDay(d.dateObsElab) ?: return null
        return Observation(
            provider = DataProvider.HUBEAU_HYDROMETRIE,
            stationCode = d.codeSite ?: d.codeStation ?: fallbackEntity,
            quantity = q.quantity,
            aggregation = q.aggregation,
            time = day.atStartOfDay(ZoneOffset.UTC).toInstant(),
            value = Units.toNormalized(raw, q.unit),
            originalValue = raw,
            originalUnit = q.unit,
            qualification = d.codeQualification?.let { CodedValue(it, d.libelleQualification) },
            status = d.codeStatut?.let { CodedValue(it, d.libelleStatut) },
            method = d.codeMethode?.let { CodedValue(it, d.libelleMethode) },
            producedAt = parseInstant(d.dateProd),
            acquiredAt = acquiredAt,
        )
    }

    /**
     * `obs_elab` interrogé avec un code de site renvoie à la fois les valeurs du site
     * (code_station nul) et celles de ses stations (constaté le 10/12/2026 sur U2634010 : chaque
     * jour en double). On garde la valeur du site ; à défaut, la valeur d'une station seulement si
     * elle est la seule ce jour-là. Plusieurs stations sans valeur de site : jour ignoré (ambigu).
     */
    fun preferSiteLevel(rows: List<ObservationElabDto>): List<ObservationElabDto> =
        rows.groupBy { it.dateObsElab.take(10) }.values.mapNotNull { sameDay ->
            sameDay.firstOrNull { it.codeStation == null }
                ?: sameDay.distinctBy { it.codeStation }.singleOrNull()
        }.sortedBy { it.dateObsElab }

    fun dailyValue(o: Observation): DailyValue = DailyValue(
        day = o.time.atOffset(ZoneOffset.UTC).toLocalDate(),
        value = o.value,
        qualificationCode = o.qualification?.code,
        statusCode = o.status?.code,
    )
}
