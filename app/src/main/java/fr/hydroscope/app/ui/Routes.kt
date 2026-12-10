package fr.hydroscope.app.ui

import kotlinx.serialization.Serializable

/** Destinations de navigation (type-safe). */
@Serializable object HomeRoute
@Serializable object MapRoute
@Serializable object RadarRoute
@Serializable object AlertsRoute
@Serializable object ExploreRoute
@Serializable object SearchRoute
@Serializable object SettingsRoute
@Serializable object SourcesRoute
@Serializable object AboutRoute

/** [stationId] = « fournisseur:code », ex. « hubeau-hydrometrie:U255201001 ». */
@Serializable data class StationRoute(val stationId: String)
