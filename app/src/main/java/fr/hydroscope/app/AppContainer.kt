package fr.hydroscope.app

import android.content.Context
import fr.hydroscope.app.alerts.AlertStore
import fr.hydroscope.app.alerts.AlertWorker
import fr.hydroscope.core.data.FavoritesRepository
import fr.hydroscope.core.data.FloodRepository
import fr.hydroscope.core.data.ObservationRepository
import fr.hydroscope.core.data.PreferencesRepository
import fr.hydroscope.core.data.SiteRepository
import fr.hydroscope.core.data.StationRepository
import fr.hydroscope.core.data.StatsRepository
import fr.hydroscope.core.database.HydroScopeDatabase
import fr.hydroscope.core.network.HttpClients
import fr.hydroscope.core.network.HttpConfig
import fr.hydroscope.core.network.JsonHttp
import fr.hydroscope.data.hubeau.HubEauHydrometryApi
import fr.hydroscope.data.hubeau.HubEauPiezoApi
import fr.hydroscope.app.piezo.PiezoRepository
import fr.hydroscope.app.env.EnvFavorites
import fr.hydroscope.app.env.OndeRepository
import fr.hydroscope.app.env.TemperatureRepository
import fr.hydroscope.data.hubeau.HubEauEcoulementApi
import fr.hydroscope.data.hubeau.HubEauTemperatureApi
import fr.hydroscope.data.hubeau.VigiEauApi
import fr.hydroscope.data.vigicrues.VigicruesApi
import okhttp3.Cache
import java.io.File

/** Injection de dépendances manuelle : un seul graphe d'objets pour toute l'application. */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    /** Client HTTP partagé (aussi utilisé par la carte pour les tuiles IGN, avec son propre cache disque). */
    val httpClient = HttpClients.create(
        HttpConfig(userAgent = "HydroScope/${BuildConfig.VERSION_NAME} (Android; consultation de donnees publiques)"),
        cache = Cache(File(appContext.cacheDir, "http"), 20L * 1024 * 1024),
    )

    // Concurrence limitée par fournisseur : jamais de rafale de requêtes vers un service public.
    private val hubEauHttp = JsonHttp(httpClient, maxConcurrentRequests = 3)
    private val vigicruesHttp = JsonHttp(httpClient, maxConcurrentRequests = 2)
    private val piezoHttp = JsonHttp(httpClient, maxConcurrentRequests = 2)
    // Une instance par service : une panne de l'API Température ne coupe pas ONDE (disjoncteur séparé).
    private val ondeHttp = JsonHttp(httpClient, maxConcurrentRequests = 2)
    private val temperatureHttp = JsonHttp(httpClient, maxConcurrentRequests = 2)
    private val qualityHttp = JsonHttp(httpClient, maxConcurrentRequests = 2)

    val database: HydroScopeDatabase by lazy { HydroScopeDatabase.build(appContext) }

    private val hubEau = HubEauHydrometryApi(hubEauHttp)
    val vigicrues = VigicruesApi(vigicruesHttp)

    val stations by lazy { StationRepository(database, hubEau) }
    val observations by lazy { ObservationRepository(database, hubEau) }
    val sites by lazy { SiteRepository(database, hubEau) }
    val floods by lazy { FloodRepository(database, vigicrues) }
    val stats by lazy { StatsRepository(observations) }
    val favorites by lazy { FavoritesRepository(database) }
    val preferences by lazy { PreferencesRepository(appContext) }
    /** Import unique des favoris des anciennes versions dans le stockage commun. */
    val legacyFavorites by lazy { fr.hydroscope.app.favorites.LegacyFavoritesImport(appContext, favorites) }
    val piezo by lazy {
        PiezoRepository(appContext, HubEauPiezoApi(piezoHttp), favorites, legacyFavorites)
    }
    val onde by lazy { OndeRepository(appContext, HubEauEcoulementApi(ondeHttp)) }
    val bulletin by lazy { fr.hydroscope.app.bulletin.BulletinRepository(hubEau, stations, floods, onde) }
    val temperature by lazy { TemperatureRepository(appContext, HubEauTemperatureApi(temperatureHttp)) }
    val quality by lazy {
        fr.hydroscope.app.env.QualityRepository(
            appContext,
            fr.hydroscope.data.hubeau.HubEauQualiteApi(qualityHttp),
            fr.hydroscope.data.hubeau.HubEauHydrobioApi(qualityHttp),
            fr.hydroscope.data.hubeau.HubEauFishApi(qualityHttp),
        )
    }
    private val vigieauHttp = JsonHttp(httpClient, maxConcurrentRequests = 2)
    val vigieau by lazy { VigiEauApi(vigieauHttp) }
    val envFavorites by lazy { EnvFavorites(favorites, legacyFavorites) }
    /** Dossiers de favoris (nouveauté en test, version perso). */
    val folders by lazy { fr.hydroscope.app.favorites.FavoriteFolders(appContext) }
    val look by lazy { fr.hydroscope.app.AppLook(appContext) }
    val alerts by lazy { AlertStore(appContext) { rules -> AlertWorker.sync(appContext, rules) } }

    /** Droits Free / Premium (Google Play Billing) : seule source de vérité pour toute l'application. */
    val premium by lazy {
        fr.hydroscope.app.premium.PremiumManager(
            appContext, billingGatewayFactory(appContext), favorites, piezo, envFavorites, alerts,
            ownerUnlock = BuildConfig.OWNER_UNLOCK,
        )
    }

    companion object {
        /**
         * Fabrique de l'accès Google Play. Remplacée uniquement par les tests automatisés (faux Google
         * Play pour vérifier l'affichage) : l'application publiée utilise toujours Google Play Billing.
         */
        @androidx.annotation.VisibleForTesting
        var billingGatewayFactory: (Context) -> fr.hydroscope.app.premium.BillingGateway = { ctx ->
            fr.hydroscope.app.premium.PlayBillingGateway(ctx, BuildConfig.PLAY_LICENSE_KEY)
        }
    }
}
