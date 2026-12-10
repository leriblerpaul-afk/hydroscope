package fr.hydroscope.app.feature.home

import fr.hydroscope.core.model.DataProvider
import fr.hydroscope.core.model.Station
import fr.hydroscope.core.model.StationId
import fr.hydroscope.core.model.StationKind
import org.junit.Assert.assertEquals
import org.junit.Test

/** Codes et noms fictifs réservés au test. */
class FavoriteOrderTest {
    private fun fav(code: String, river: String?) = FavoriteSummary(
        Station(StationId(DataProvider.entries.first(), code), StationKind.entries.first(), "Station $code", riverLabel = river),
        null,
    )

    @Test fun groupedByRiverThenUpstreamToDownstream() {
        val groups = groupFavoritesByRiver(
            listOf(fav("U2722010", "Le Doubs"), fav("U2142010", "Le Doubs"), fav("U2655010", "La Loue"), fav("X0000001", null)),
        )
        assertEquals(listOf("La Loue", "Le Doubs", "Cours d'eau non renseigné"), groups.map { it.first })
        assertEquals(listOf("U2142010", "U2722010"), groups[1].second.map { it.station.id.code })
    }
}
