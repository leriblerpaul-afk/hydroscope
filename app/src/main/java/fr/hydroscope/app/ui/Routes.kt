package fr.hydroscope.app.ui

import kotlinx.serialization.Serializable

/** Destinations de navigation (type-safe). */
@Serializable object HomeRoute
@Serializable object MapRoute
@Serializable object RadarRoute
@Serializable object AlertsRoute
@Serializable object ExploreRoute
/** [nappes] : ouvrir directement la recherche de piézomètres. */
@Serializable data class SearchRoute(val nappes: Boolean = false)
@Serializable object SettingsRoute
@Serializable object SourcesRoute
@Serializable object AboutRoute

/** [stationId] = « fournisseur:code », ex. « hubeau-hydrometrie:U255201001 ». */
@Serializable data class StationRoute(val stationId: String)

/** Piézomètre (nappe), identifiant ADES `bss_id`, ex. « BSS001KWDK ». */
@Serializable data class PiezoRoute(val bssId: String)
