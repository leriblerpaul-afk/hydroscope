package fr.hydroscope.data.hubeau

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Réponse fictive, au format décrit par la documentation VigiEau (réservée au test). */
class VigiEauTest {
    @Test fun parsesZoneLeniently() {
        val body = """
            {"id":1,"code":"ZA_TEST","nom":"Zone fictive","type":"SUP","niveauGravite":"alerte_renforcee","departement":"25",
             "arrete":{"id":2,"dateDebutValidite":"2026-08-01","dateFinValidite":"2026-09-30","cheminFichier":"https://exemple.invalid/a.pdf"},
             "usages":[{"nom":"Arrosage des jardins","thematique":"Arroser","description":"Interdit de 9h à 20h","concerneParticulier":true},
                       {"thematique":"sans nom"}]}
        """.trimIndent()
        val z = VigiEauApi.parse(body).single()
        assertEquals("alerte_renforcee", z.niveauGravite)
        assertEquals("2026-09-30", z.arreteFin)
        assertEquals(1, z.usages.size)
        assertEquals(true, z.usages[0].concerneParticulier)
        assertNull(z.arreteCadrePdf)
    }
}
