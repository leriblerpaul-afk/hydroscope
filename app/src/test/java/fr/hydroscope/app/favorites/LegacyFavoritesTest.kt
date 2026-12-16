package fr.hydroscope.app.favorites

import org.junit.Assert.assertEquals
import org.junit.Test

/** Import des favoris des anciennes versions : rien de perdu, rien d'inventé, pas de doublon. */
class LegacyFavoritesTest {
    @Test fun nappesThenEnvironmentInOriginalOrder() {
        val keys = LegacyFavoritesImport.keysFrom(
            piezoJson = """["06216X0051/P1","01234X0001/S"]""",
            envJson = """["temperature:06462950","onde:V2210001","qualite:06012500"]""",
        )
        assertEquals(
            listOf("nappe:06216X0051/P1", "nappe:01234X0001/S", "temperature:06462950", "onde:V2210001", "qualite:06012500"),
            keys,
        )
    }

    @Test fun missingOrUnreadableFilesImportNothing() {
        assertEquals(emptyList<String>(), LegacyFavoritesImport.keysFrom(null, null))
        assertEquals(listOf("nappe:A"), LegacyFavoritesImport.keysFrom("""["A",""]""", "{pas du json"))
    }

    @Test fun unknownEnvironmentKeysAndDuplicatesAreDropped() {
        val keys = LegacyFavoritesImport.keysFrom("""["A","A"]""", """["radar:1","temperature:X","temperature:X"]""")
        assertEquals(listOf("nappe:A", "temperature:X"), keys)
    }
}
