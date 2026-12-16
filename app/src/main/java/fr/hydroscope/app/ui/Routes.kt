package fr.hydroscope.app.ui

import kotlinx.serialization.Serializable

/** Destinations de navigation (type-safe). */
@Serializable object HomeRoute
@Serializable object MapRoute
@Serializable object AlertsRoute
@Serializable object ExploreRoute
/** [nappes] : ouvrir directement la recherche de piézomètres. */
@Serializable data class SearchRoute(val nappes: Boolean = false)
@Serializable object SettingsRoute
@Serializable object SourcesRoute
@Serializable object AboutRoute
@Serializable object BulletinRoute
@Serializable object PremiumRoute
/** Présentation de l'application (premier lancement, ou Explorer › Découvrir HydroScope). */
@Serializable object OnboardingRoute
/** Choix des favoris et alertes actifs en version gratuite. */
@Serializable object ManageActiveRoute
/** [doc] : « confidentialite » ou « conditions ». */
@Serializable data class LegalRoute(val doc: String)

/** [stationId] = « fournisseur:code », ex. « hubeau-hydrometrie:U255201001 ». */
@Serializable data class StationRoute(val stationId: String)

/** Piézomètre (nappe), identifiant ADES `bss_id`, ex. « BSS001KWDK ». */
@Serializable data class PiezoRoute(val bssId: String)

/** Site d'observation ONDE (écoulement visuel, OFB), code tel que publié par Hub'Eau. */
@Serializable data class OndeRoute(val code: String)

/** Station de mesure de la température de l'eau (Hub'Eau Température). */
@Serializable data class TemperatureRoute(val code: String)

/** Fiche « qualité de l'eau » d'une station Naïades (code Sandre). */
@Serializable data class QualityRoute(val code: String)
