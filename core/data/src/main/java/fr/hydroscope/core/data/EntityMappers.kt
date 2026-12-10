package fr.hydroscope.core.data

import fr.hydroscope.core.common.TextSearch
import fr.hydroscope.core.database.ObservationEntity
import fr.hydroscope.core.database.SiteEntity
import fr.hydroscope.core.database.StationEntity
import fr.hydroscope.core.model.Aggregation
import fr.hydroscope.core.model.CodedValue
import fr.hydroscope.core.model.DailyValue
import fr.hydroscope.core.model.DataProvider
import fr.hydroscope.core.model.GeoPoint
import fr.hydroscope.core.model.HydrometricSite
import fr.hydroscope.core.model.MeasureUnit
import fr.hydroscope.core.model.Observation
import fr.hydroscope.core.model.Quantity
import fr.hydroscope.core.model.Station
import fr.hydroscope.core.model.StationId
import fr.hydroscope.core.model.StationKind
import fr.hydroscope.core.model.TimePoint
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

internal fun Station.toEntity(syncedAt: Instant): StationEntity = StationEntity(
    id = id.toString(),
    provider = id.provider.id,
    code = id.code,
    kind = kind.name,
    label = label,
    siteCode = siteCode,
    siteLabel = siteLabel,
    riverCode = riverCode,
    riverLabel = riverLabel,
    communeCode = communeCode,
    communeLabel = communeLabel,
    departmentCode = departmentCode,
    departmentLabel = departmentLabel,
    regionCode = regionCode,
    regionLabel = regionLabel,
    latitude = location?.latitude,
    longitude = location?.longitude,
    altitudeM = altitudeM,
    active = active,
    openedOn = openedOn?.toString(),
    closedOn = closedOn?.toString(),
    stationType = stationType,
    comment = comment,
    influenceCode = influenceCode,
    updatedAtEpochSec = updatedAt?.epochSecond,
    searchText = TextSearch.normalize(
        listOfNotNull(label, riverLabel, communeLabel, departmentLabel, departmentCode, regionLabel, id.code, siteCode).joinToString(" "),
    ),
    syncedAtEpochSec = syncedAt.epochSecond,
)

internal fun StationEntity.toModel(): Station = Station(
    id = StationId(DataProvider.fromId(provider) ?: DataProvider.HUBEAU_HYDROMETRIE, code),
    kind = runCatching { StationKind.valueOf(kind) }.getOrDefault(StationKind.HYDROMETRIC_STATION),
    label = label,
    siteCode = siteCode,
    siteLabel = siteLabel,
    riverCode = riverCode,
    riverLabel = riverLabel,
    communeCode = communeCode,
    communeLabel = communeLabel,
    departmentCode = departmentCode,
    departmentLabel = departmentLabel,
    regionCode = regionCode,
    regionLabel = regionLabel,
    location = if (latitude != null && longitude != null) GeoPoint(latitude, longitude) else null,
    altitudeM = altitudeM,
    active = active,
    openedOn = openedOn?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
    closedOn = closedOn?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
    stationType = stationType,
    comment = comment,
    influenceCode = influenceCode,
    updatedAt = updatedAtEpochSec?.let { Instant.ofEpochSecond(it) },
)

internal fun Observation.toEntity(): ObservationEntity = ObservationEntity(
    provider = provider.id,
    stationCode = stationCode,
    quantity = quantity.name,
    aggregation = aggregation.name,
    timeEpochSec = time.epochSecond,
    value = value,
    originalValue = originalValue,
    originalUnit = originalUnit.name,
    qualificationCode = qualification?.code,
    qualificationLabel = qualification?.label,
    statusCode = status?.code,
    statusLabel = status?.label,
    methodCode = method?.code,
    methodLabel = method?.label,
    continuityCode = continuity?.code,
    producedAtEpochSec = producedAt?.epochSecond,
    acquiredAtEpochSec = acquiredAt.epochSecond,
)

internal fun ObservationEntity.toModel(): Observation = Observation(
    provider = DataProvider.fromId(provider) ?: DataProvider.HUBEAU_HYDROMETRIE,
    stationCode = stationCode,
    quantity = Quantity.valueOf(quantity),
    aggregation = Aggregation.valueOf(aggregation),
    time = Instant.ofEpochSecond(timeEpochSec),
    value = value,
    originalValue = originalValue,
    originalUnit = runCatching { MeasureUnit.valueOf(originalUnit) }.getOrDefault(Quantity.valueOf(quantity).unit),
    qualification = qualificationCode?.let { CodedValue(it, qualificationLabel) },
    status = statusCode?.let { CodedValue(it, statusLabel) },
    method = methodCode?.let { CodedValue(it, methodLabel) },
    continuity = continuityCode?.let { CodedValue(it, null) },
    producedAt = producedAtEpochSec?.let { Instant.ofEpochSecond(it) },
    acquiredAt = Instant.ofEpochSecond(acquiredAtEpochSec),
)

internal fun ObservationEntity.toTimePoint() = TimePoint(Instant.ofEpochSecond(timeEpochSec), value)

internal fun ObservationEntity.toDailyValue() = DailyValue(
    day = Instant.ofEpochSecond(timeEpochSec).atOffset(ZoneOffset.UTC).toLocalDate(),
    value = value,
    qualificationCode = qualificationCode,
    statusCode = statusCode,
)

internal fun HydrometricSite.toEntity(fetchedAt: Instant) = SiteEntity(
    code = code,
    label = label,
    riverLabel = riverLabel,
    catchmentAreaKm2 = catchmentAreaKm2,
    hydroYearFirstMonth = hydroYearFirstMonth,
    lowFlowYearFirstMonth = lowFlowYearFirstMonth,
    generalInfluenceCode = generalInfluenceCode,
    generalInfluenceComment = generalInfluenceComment,
    latitude = location?.latitude,
    longitude = location?.longitude,
    fetchedAtEpochSec = fetchedAt.epochSecond,
)

internal fun SiteEntity.toModel() = HydrometricSite(
    code = code,
    label = label,
    riverLabel = riverLabel,
    catchmentAreaKm2 = catchmentAreaKm2,
    hydroYearFirstMonth = hydroYearFirstMonth,
    lowFlowYearFirstMonth = lowFlowYearFirstMonth,
    generalInfluenceCode = generalInfluenceCode,
    generalInfluenceComment = generalInfluenceComment,
    location = if (latitude != null && longitude != null) GeoPoint(latitude, longitude) else null,
)
