package fr.hydroscope.core.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Référentiel des stations. Les stations disparues du référentiel ne sont jamais supprimées. */
@Entity(
    tableName = "stations",
    indices = [Index("searchText"), Index("departmentCode"), Index("siteCode")],
)
data class StationEntity(
    /** « fournisseur:code », ex. « hubeau-hydrometrie:U255201001 ». */
    @PrimaryKey val id: String,
    val provider: String,
    val code: String,
    val kind: String,
    val label: String,
    val siteCode: String?,
    val siteLabel: String?,
    val riverCode: String?,
    val riverLabel: String?,
    val communeCode: String?,
    val communeLabel: String?,
    val departmentCode: String?,
    val departmentLabel: String?,
    val regionCode: String?,
    val regionLabel: String?,
    val latitude: Double?,
    val longitude: Double?,
    val altitudeM: Double?,
    val active: Boolean?,
    /** Dates ISO (aaaa-mm-jj). */
    val openedOn: String?,
    val closedOn: String?,
    val stationType: String?,
    val comment: String?,
    val influenceCode: Int?,
    val updatedAtEpochSec: Long?,
    /** Texte normalisé (sans accents) : libellé, cours d'eau, commune, département, codes. */
    val searchText: String,
    val syncedAtEpochSec: Long,
)

/**
 * Observation normalisée. La clé primaire déduplique ; une correction du producteur
 * (même date, nouvelle valeur ou qualification) remplace la valeur précédente.
 */
@Entity(
    tableName = "observations",
    primaryKeys = ["provider", "stationCode", "quantity", "aggregation", "timeEpochSec"],
    indices = [Index(value = ["stationCode", "quantity", "aggregation", "timeEpochSec"])],
)
data class ObservationEntity(
    val provider: String,
    val stationCode: String,
    val quantity: String,
    val aggregation: String,
    val timeEpochSec: Long,
    val value: Double,
    val originalValue: Double,
    val originalUnit: String,
    val qualificationCode: Int?,
    val qualificationLabel: String?,
    val statusCode: Int?,
    val statusLabel: String?,
    val methodCode: Int?,
    val methodLabel: String?,
    val continuityCode: Int?,
    val producedAtEpochSec: Long?,
    val acquiredAtEpochSec: Long,
)

@Entity(tableName = "sites")
data class SiteEntity(
    @PrimaryKey val code: String,
    val label: String,
    val riverLabel: String?,
    val catchmentAreaKm2: Double?,
    val hydroYearFirstMonth: Int?,
    val lowFlowYearFirstMonth: Int?,
    val generalInfluenceCode: Int?,
    val generalInfluenceComment: String?,
    val latitude: Double?,
    val longitude: Double?,
    val fetchedAtEpochSec: Long,
)

@Entity(tableName = "favorites")
data class FavoriteEntity(
    @PrimaryKey val stationId: String,
    val customName: String?,
    val position: Int,
    val groupName: String?,
    val addedAtEpochSec: Long,
)

/** État des synchronisations (référentiel, séries…), pour l'affichage « dernière mise à jour ». */
@Entity(tableName = "sync_state")
data class SyncStateEntity(
    @PrimaryKey val key: String,
    val lastSuccessEpochSec: Long?,
    val lastAttemptEpochSec: Long,
    val lastError: String?,
    val itemCount: Int?,
)

@Entity(tableName = "vigilance")
data class VigilanceEntity(
    @PrimaryKey val sectionCode: String,
    val sectionLabel: String,
    val level: Int,
    val updatedAtEpochSec: Long?,
    val acquiredAtEpochSec: Long,
)
