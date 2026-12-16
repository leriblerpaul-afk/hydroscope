package fr.hydroscope.app

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import org.junit.After
import org.junit.Assert.assertNull
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Lancement réel de l'application (Robolectric), avec les vrais services Hub'Eau et Vigicrues.
 * Échoue si un plantage est enregistré, y compris dans un fil d'arrière-plan (cas du 10/12/2026 :
 * exception dans le fil OkHttp, invisible sans cette vérification).
 * Captures d'écran si SCREENSHOTS désigne un dossier (CI).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class AppStartTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val outDir = System.getenv("SCREENSHOTS")?.takeIf { it.isNotBlank() }

    @After fun noCrashRecorded() {
        assertNull("Plantage enregistré pendant le test", CrashRecorder.pending(rule.activity.applicationContext))
    }

    private fun shot(name: String) {
        val dir = outDir ?: return
        rule.waitForIdle()
        val bmp = rule.onRoot().captureToImage().asAndroidBitmap()
        File(dir).mkdirs()
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun hasAny(vararg texts: String) = texts.any { t ->
        rule.onAllNodesWithText(t, substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    }

    private fun waitAny(vararg texts: String, timeoutMs: Long = 30_000) = rule.waitUntil(timeoutMs) { hasAny(*texts) }

    private fun tryWaitAny(vararg texts: String, timeoutMs: Long): Boolean =
        runCatching { waitAny(*texts, timeoutMs = timeoutMs) }.isSuccess

    private fun scrollTo(text: String) {
        rule.onAllNodesWithText(text, substring = true).onFirst().performScrollTo()
    }

    private fun clickText(text: String) = rule.onAllNodesWithText(text).onFirst().performClick()

    /** Onglet Carte, en attendant que l'accueil (qui a aussi des onglets « Nappes », « Assecs ») ait disparu. */
    private fun openMap() {
        clickText("Carte")
        rule.waitUntil(30_000) { hasAny("© IGN") && !hasAny("Mes stations") }
    }

    @Test fun startsAndShowsMainTabs() {
        waitAny("Mes stations")
        // Requête Vigicrues réelle : succès (source affichée) ou échec signalé, mais jamais de plantage.
        waitAny("Source : Vigicrues", "Vigilance indisponible", "n'a pas pu", timeoutMs = 120_000)
        shot("01_accueil")

        clickText("Explorer")
        waitAny("Aide et contact")
        shot("02_explorer")

        // Contact de l'éditeur, en bas d'Explorer.
        rule.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText("Nous contacter"))
        waitAny("hydroscopedebitsrivieres@gmail.com")
        shot("02b_explorer_contact")

        // La liste des modules est paresseuse : amener « Réglages » à l'écran avant de le toucher.
        rule.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText("Réglages"))
        clickText("Réglages")
        waitAny("Niveau de lecture")
        shot("03_reglages")
    }

    /** Carte nationale : référentiel réel (≈ 6 500 stations) sur fond IGN. */
    @Test fun nationalMap() {
        waitAny("Mes stations")
        clickText("Carte")
        val loaded = tryWaitAny("Rechercher parmi", "Référentiel des stations indisponible", timeoutMs = 240_000)
        assumeTrue("Référentiel Hub'Eau indisponible pendant le test", loaded && hasAny("Rechercher parmi"))
        // Laisse arriver les tuiles IGN (réseau réel).
        repeat(10) { Thread.sleep(1_000); rule.waitForIdle() }
        shot("04_carte_france")
        repeat(3) { rule.onAllNodesWithContentDescription("Zoomer").onFirst().performClick() }
        repeat(10) { Thread.sleep(1_000); rule.waitForIdle() }
        shot("05_carte_zoom")
        // Vigilance crues officielle et cours d'eau IGN par-dessus (panneau « Fond de carte et calques »).
        rule.onAllNodesWithContentDescription("Fond de carte et calques").onFirst().performClick()
        tryWaitAny("Par-dessus", timeoutMs = 10_000)
        rule.onAllNodesWithText("Vigilance crues").onFirst().performClick()
        rule.onAllNodesWithText("Cours d'eau").onFirst().performClick()
        // Referme le panneau en le faisant glisser vers le bas (un retour quitterait la carte).
        runCatching { rule.onAllNodesWithText("Fond de carte").onFirst().performTouchInput { swipeDown() } }
        rule.waitForIdle()
        println("[carte] panneau des calques encore ouvert : ${hasAny("Par-dessus")}")
        val vig = tryWaitAny("par tronçon", "Vigilance Vigicrues indisponible", timeoutMs = 120_000)
        println("[carte] vigilance chargée : $vig")
        // Tuiles « Cours d'eau » : servies plus lentement (rendu à la demande côté IGN).
        for (i in 1..40) {
            Thread.sleep(1_000); rule.waitForIdle()
            val (mem, pend) = fr.hydroscope.app.feature.map.IgnTiles.countFor("HYDROGRAPHY.HYDROGRAPHY")
            if (i % 5 == 0) println("[carte] hydro après ${i}s : en mémoire=$mem en cours=$pend")
            if (mem > 0 && pend == 0 && i >= 6) break
        }
        shot("05b_carte_vigilance")
        println("[carte] tuiles : chargées=${fr.hydroscope.app.feature.map.IgnTiles.loaded} échecs=${fr.hydroscope.app.feature.map.IgnTiles.failed} dernière erreur=${fr.hydroscope.app.feature.map.IgnTiles.lastError}")
        println("[carte] hydro en mémoire / en cours : ${fr.hydroscope.app.feature.map.IgnTiles.countFor("HYDROGRAPHY.HYDROGRAPHY")}")
        val probe = okhttp3.OkHttpClient()
        outDir?.let { dir ->
            val u = fr.hydroscope.app.feature.map.IgnTiles.url(fr.hydroscope.app.feature.map.HYDROGRAPHY, 8, 132, 90)
            runCatching { probe.newCall(okhttp3.Request.Builder().url(u).build()).execute().use { r -> java.io.File(dir, "99_tuile_hydro_z8.png").writeBytes(r.body!!.bytes()) } }
        }
        for ((z, x, y) in listOf(Triple(8, 132, 90), Triple(10, 529, 361), Triple(12, 2116, 1446))) {
            val u = fr.hydroscope.app.feature.map.IgnTiles.url(fr.hydroscope.app.feature.map.HYDROGRAPHY, z, x, y)
            val r = runCatching { probe.newCall(okhttp3.Request.Builder().url(u).build()).execute().use { "HTTP ${it.code} ${it.header("Content-Type")} ${it.body?.bytes()?.size} o" } }
            println("[carte] hydro z$z : ${r.getOrElse { it.toString() }} ($u)")
        }
        rule.onAllNodesWithContentDescription("Toute la France").onFirst().performClick()
        repeat(8) { Thread.sleep(1_000); rule.waitForIdle() }
        shot("05c_carte_vigilance_france")
    }

    /** Parcours complet : recherche par code, fiche grand public, puis fiche expert à onglets. */
    @Test fun searchAndOpenStation() {
        waitAny("Mes stations")
        rule.onAllNodesWithContentDescription("Rechercher une station").onFirst().performClick()
        rule.onNode(hasSetTextAction()).performTextInput("U263401001")
        val found = tryWaitAny("Code U263401001", timeoutMs = 240_000)
        shot("06_recherche")
        assumeTrue("Référentiel Hub'Eau indisponible pendant le test", found)

        rule.onAllNodesWithText("Code U263401001", useUnmergedTree = true).onFirst().performClick()
        // La fiche attend la description du site Hub'Eau, parfois lente (constaté le 10/12/2026).
        waitAny("En ce moment", timeoutMs = 180_000)
        // Fin de la récupération temps réel : valeur affichée, ou absence/erreur explicitement signalée.
        waitAny("Mesure ", "indisponibles pour le moment", "Aucune mesure récente", timeoutMs = 120_000)
        println("[parcours] mesure temps réel affichée : ${hasAny("temps réel brut")}")
        Thread.sleep(2_000)
        shot("07_public_haut")

        runCatching {
            scrollTo("Évolution")
            shot("08_public_graphique")
        }.onFailure { println("[parcours] graphique : $it") }
        runCatching {
            waitAny("Débit moyen sur l'année", timeoutMs = 300_000)
            scrollTo("Débit moyen sur l'année")
            shot("09_public_annee")
        }.onFailure { println("[parcours] moyennes mensuelles : $it") }
        runCatching {
            scrollTo("Crues et prévisions officielles")
            waitAny("Crues historiques", "aucune prévision", "Vigicrues momentanément", "ne bénéficie", timeoutMs = 120_000)
            scrollTo("Crues et prévisions officielles")
            shot("10_public_crues")
        }.onFailure { println("[parcours] crues : $it") }
        runCatching {
            scrollTo("Ajouter une alerte")
            clickText("Ajouter une alerte")
            waitAny("Au-dessous (étiage)")
            scrollTo("Enregistrer")
            shot("10b_public_alerte")
            clickText("Annuler")
        }.onFailure { println("[parcours] alertes : $it") }

        // Mode expert : onglets à la manière de Débits Doubs-Loue.
        rule.onAllNodesWithContentDescription("Mode grand public actif, passer en mode expert").onFirst().performClick()
        waitAny("Statistiques")
        waitAny("Sur la période", "Aucune mesure temps réel", timeoutMs = 60_000)
        shot("11_expert_direct")

        clickText("Historique")
        runCatching {
            waitAny("Chronique disponible", "Aucune donnée", "Impossible de télécharger", timeoutMs = 240_000)
            Thread.sleep(1_000)
            shot("12_expert_historique")
        }.onFailure { println("[parcours] historique : $it") }

        clickText("Statistiques")
        runCatching {
            waitAny("Valeurs caractéristiques", "Calcul impossible", "Aucune chronique", timeoutMs = 300_000)
            Thread.sleep(1_000)
            shot("13_expert_stats")
            scrollTo("Ajustement de Gumbel")
            shot("14_expert_crues")
            scrollTo("Débits mensuels moyens")
            shot("15_expert_mensuels")
            scrollTo("ébits classés") // courbe (Premium) ou encart Premium (Free)
            shot("16_expert_classes")
        }.onFailure { println("[parcours] statistiques : $it") }

        clickText("Infos")
        waitAny("Localisation")
        shot("17_expert_infos")

        // Retour au mode grand public pour les tests suivants (préférence enregistrée).
        rule.onAllNodesWithContentDescription("Mode expert actif, passer en mode grand public").onFirst().performClick()
    }

    /** Nouvel appui sur l'onglet en cours : retour à son écran principal (demande du 11/12/2026). */
    @Test fun retapTabReturnsToRoot() {
        waitAny("Mes stations")
        rule.onAllNodesWithContentDescription("Rechercher une station").onFirst().performClick()
        rule.waitUntil(30_000) { rule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }
        clickText("Accueil")
        waitAny("Mes stations")
        clickText("Alertes")
        waitAny("Mes alertes")
        clickText("Alertes")
        waitAny("Mes alertes")
    }

    /** Bulletin « météo des rivières » : vigilance, débits de toutes les stations sur 24 h, assecs. */
    @Test fun bulletin() {
        waitAny("Mes stations")
        clickText("Météo des rivières du jour")
        waitAny("En bref")
        runCatching { waitAny("stations comparées", "Débits indisponibles", "Aucune station comparable", timeoutMs = 300_000) }
        runCatching { waitAny("Dernière campagne ONDE", "Observations ONDE indisponibles", "Pas d'observation ONDE", timeoutMs = 120_000) }
        Thread.sleep(1_000)
        shot("34_bulletin")
        runCatching {
            scrollTo("Plus fortes hausses")
            shot("35_bulletin_debits")
        }.onFailure { println("[bulletin] hausses : $it") }
        // Noms des stations des classements (lus sur Hub'Eau si le référentiel local est absent).
        val named = runCatching { rule.waitUntil(60_000) { !hasAny("Station K", "Station O", "Station P", "Station U", "Station Y", "Station V", "Station W") } }.isSuccess
        println("[bulletin] noms des stations affichés : $named")
        // Couverture nationale (bug du 15/12/2026 : bassin Doubs-Saône absent, publié par lots horaires).
        val app = org.robolectric.RuntimeEnvironment.getApplication() as HydroScopeApplication
        val t0 = System.currentTimeMillis()
        val part = kotlinx.coroutines.runBlocking { app.container.bulletin.debits(force = true) }
        part.onSuccess { d ->
            val codes = d.moves.map { it.move.code }
            val byBasin = codes.groupingBy { it.take(1) }.eachCount().toSortedMap()
            println("[bulletin] couverture : ${codes.size} stations comparées en ${System.currentTimeMillis() - t0} ms, par bassin : $byBasin")
            org.junit.Assert.assertTrue("Trop peu de stations comparées : ${codes.size}", codes.size > 1000)
            org.junit.Assert.assertTrue("Bassin Doubs-Saône (U) absent", codes.count { it.startsWith("U") } > 20)
        }.onFailure { println("[bulletin] débits indisponibles : $it") }
        runCatching {
            scrollTo("Les campagnes usuelles ONDE")
            shot("36_bulletin_assecs")
        }.onFailure { println("[bulletin] assecs : $it") }
        println("[bulletin] " + rule.onAllNodesWithText("stations comparées", substring = true, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.config?.toString()?.take(300))
    }

    @Test fun alertsTab() {
        waitAny("Mes stations")
        clickText("Alertes")
        waitAny("Mes alertes")
        shot("18_alertes")
    }

    /** Nappes : recherche nationale de piézomètres (Hub'Eau Piézométrie réel), fiche, puis carte. */
    @Test fun nappes() {
        waitAny("Mes stations")
        rule.onAllNodesWithContentDescription("Rechercher une station").onFirst().performClick()
        clickText("Nappes")
        rule.onNode(hasSetTextAction()).performTextInput("Scey-Maisieres")
        // Code BSS du piézomètre de Scey-Maisières (constaté via Hub'Eau le 10/12/2026).
        val found = tryWaitAny("05301X0042", "Aucun piézomètre", "n'a pas pu", timeoutMs = 400_000)
        shot("19_recherche_nappes")
        assumeTrue("Référentiel piézométrique indisponible pendant le test", found && hasAny("05301X0042"))
        rule.onAllNodesWithText("05301X0042", substring = true, useUnmergedTree = true).onFirst().performClick()
        waitAny("Où en est la nappe")
        runCatching { waitAny("pour la saison", "Historique insuffisant", "Pas d'historique", "indisponible", timeoutMs = 240_000) }
        Thread.sleep(1_000)
        shot("20_nappe_situation")
        runCatching {
            scrollTo("Années affichées")
            shot("21_nappe_annees")
        }.onFailure { println("[nappes] graphique : $it") }
        rule.onAllNodesWithContentDescription("Mode grand public actif, passer en mode expert").onFirst().performClick()
        // Le mode de lecture est enregistré de façon asynchrone : attendre l'apparition des onglets experts.
        waitAny("Statistiques")
        clickText("Statistiques")
        runCatching {
            waitAny("Caractéristiques", timeoutMs = 60_000)
            shot("22_nappe_stats")
        }.onFailure { println("[nappes] statistiques : $it") }
        clickText("Chronique")
        Thread.sleep(1_000)
        shot("23_nappe_chronique")
        rule.onAllNodesWithContentDescription("Mode expert actif, passer en mode grand public").onFirst().performClick()

        rule.onAllNodesWithContentDescription("Retour").onFirst().performClick()
        rule.onAllNodesWithContentDescription("Retour").onFirst().performClick()
        openMap()
        waitAny("Nappes")
        clickText("Nappes")
        runCatching {
            waitAny("piézomètres actifs", "Piézomètres indisponibles", timeoutMs = 120_000)
            repeat(8) { Thread.sleep(1_000); rule.waitForIdle() }
            shot("24_carte_nappes")
        }.onFailure { println("[nappes] carte : $it") }
    }

    @Test fun carteAssecsEtTemperature() {
        waitAny("Mes stations")
        openMap()
        waitAny("Assecs")
        clickText("Assecs")
        runCatching {
            waitAny("sites ONDE", "ONDE indisponibles", timeoutMs = 180_000)
            repeat(6) { Thread.sleep(1_000); rule.waitForIdle() }
            shot("25_carte_assecs")
        }.onFailure { println("[env] carte assecs : $it") }
        clickText("Température")
        runCatching {
            waitAny("stations de température en service", "stations de température de l'eau", "Stations de température indisponibles", timeoutMs = 180_000)
            repeat(6) { Thread.sleep(1_000); rule.waitForIdle() }
            shot("26_carte_temperature")
        }.onFailure { println("[env] carte température : $it") }
    }

    /** Couche « Qualité » (Naïades, hydrobiologie, poissons) et fiches ouvertes depuis l'onglet « Qualité » de l'accueil. */
    @Test fun qualiteDeLEau() {
        waitAny("Mes stations")
        // Stations du Doubs constatées en CI le 11/12/2026 : 06003100 (physico-chimie 2026), 06018200 (I2M2 2025).
        val c = (rule.activity.application as HydroScopeApplication).container
        kotlinx.coroutines.runBlocking {
            c.envFavorites.set(fr.hydroscope.app.env.EnvFavorite(fr.hydroscope.app.env.EnvKind.QUALITE, "06003100"), true)
            c.envFavorites.set(fr.hydroscope.app.env.EnvFavorite(fr.hydroscope.app.env.EnvKind.QUALITE, "06018200"), true)
        }
        rule.onAllNodesWithText("Qualité").onFirst().performScrollTo().performClick()
        waitAny("Prélèvement du", "Analyses indisponibles", "Aucune analyse publiée", timeoutMs = 120_000)
        shot("27_accueil_qualite")
        runCatching { rule.onAllNodesWithText("Sancey", substring = true).onFirst().performClick() }
        waitAny("Dernières analyses", "Analyses indisponibles", "Aucune analyse", timeoutMs = 120_000)
        repeat(3) { Thread.sleep(1_000); rule.waitForIdle() }
        shot("28_fiche_qualite")
        runCatching {
            rule.onAllNodesWithText("Classes par année").onFirst().performScrollTo()
            shot("29_fiche_qualite_classes")
            rule.onAllNodesWithText("SEQ-Eau").onFirst().performScrollTo().performClick()
            rule.onAllNodesWithText("analyses depuis", substring = true).onFirst().performScrollTo()
            repeat(2) { Thread.sleep(1_000); rule.waitForIdle() }
            shot("29b_fiche_qualite_seq_eau")
        }.onFailure { println("[qualite] fiche : $it") }
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        runCatching {
            waitAny("Arcon", "ARCON", timeoutMs = 60_000)
            rule.onAllNodesWithText("Arcon", substring = true, ignoreCase = true).onFirst().performClick()
            // Fiche en onglets (11/12/2026) : Physico-chimie, Macroinvertébrés, Poissons, Infos.
            waitAny("Physico-chimie", timeoutMs = 60_000)
            clickText("Macroinvertébrés")
            waitAny("Derniers indices", "Hydrobiologie indisponible", "Aucun indice", timeoutMs = 120_000)
            repeat(2) { Thread.sleep(1_000); rule.waitForIdle() }
            shot("29c_fiche_biologie")
            rule.onAllNodesWithText("Voir le détail en mode expert").onFirst().performScrollTo().performClick()
            waitAny("Indices par prélèvement", timeoutMs = 30_000)
            repeat(2) { Thread.sleep(1_000); rule.waitForIdle() }
            rule.onAllNodesWithText("Arrêté du 27 juillet 2018 (tableau 16", substring = true).onFirst().performScrollTo()
            shot("29d_fiche_biologie_expert")
            clickText("Poissons")
            waitAny("Indice poissons rivière", "Pêches indisponibles", "Aucune pêche", timeoutMs = 120_000)
            repeat(2) { Thread.sleep(1_000); rule.waitForIdle() }
            shot("29e_fiche_poissons_expert")
            rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        }.onFailure { println("[qualite] biologie : $it") }
        // Le mode de lecture est enregistré : revenir au mode grand public pour les autres tests.
        kotlinx.coroutines.runBlocking { c.preferences.setReadingMode(fr.hydroscope.core.model.ReadingMode.PUBLIC) }
        openMap()
        rule.onAllNodesWithText("Qualité").onFirst().performScrollTo().performClick()
        runCatching {
            waitAny("stations · physico", "Stations de qualité de l'eau indisponibles", timeoutMs = 180_000)
            rule.onAllNodesWithText("Macroinvertébrés").onFirst().performScrollTo().performClick()
            rule.onAllNodesWithText("Poissons").onFirst().performScrollTo().performClick()
            waitAny("poissons", "indisponibles", timeoutMs = 240_000)
            rule.waitUntil(240_000) { !hasAny("Chargement des stations de qualité") }
            repeat(6) { Thread.sleep(1_000); rule.waitForIdle() }
            shot("27b_carte_qualite")
        }.onFailure { println("[qualite] carte : $it") }
    }

    /**
     * Mode sombre (demande du 11/12/2026 : annotations jaunes illisibles). Captures des écrans à
     * graphiques et pastilles colorées ; le thème est remis « selon le système » à la fin.
     */
    @Test fun modeSombre() {
        waitAny("Mes stations")
        val c = (rule.activity.application as HydroScopeApplication).container
        kotlinx.coroutines.runBlocking { c.preferences.setTheme(fr.hydroscope.core.model.ThemePreference.DARK) }
        try {
            Thread.sleep(1_000); rule.waitForIdle()
            shot("D1_accueil_sombre")
            // Nappe : pastille de situation dans l'en-tête et graphique par classes.
            runCatching {
                rule.onAllNodesWithContentDescription("Rechercher une station").onFirst().performClick()
                clickText("Nappes")
                rule.onNode(hasSetTextAction()).performTextInput("Scey-Maisieres")
                waitAny("05301X0042", timeoutMs = 400_000)
                rule.onAllNodesWithText("05301X0042", substring = true, useUnmergedTree = true).onFirst().performClick()
                waitAny("Où en est la nappe")
                runCatching { waitAny("pour la saison", "Historique insuffisant", "Pas d'historique", "indisponible", timeoutMs = 240_000) }
                Thread.sleep(1_000)
                shot("D2_nappe_sombre")
                scrollTo("Années affichées")
                shot("D3_nappe_graphique_sombre")
                rule.onAllNodesWithContentDescription("Retour").onFirst().performClick()
                rule.onAllNodesWithContentDescription("Retour").onFirst().performClick()
            }.onFailure { println("[sombre] nappe : $it") }
            // Station hydrométrique : lignes de référence (module, QMNA5, crues) sur le graphique.
            runCatching {
                waitAny("Mes stations")
                rule.onAllNodesWithContentDescription("Rechercher une station").onFirst().performClick()
                rule.onNode(hasSetTextAction()).performTextInput("U263401001")
                waitAny("Code U263401001", timeoutMs = 240_000)
                rule.onAllNodesWithText("Code U263401001", useUnmergedTree = true).onFirst().performClick()
                waitAny("En ce moment", timeoutMs = 180_000)
                waitAny("Mesure ", "indisponibles pour le moment", "Aucune mesure récente", timeoutMs = 120_000)
                scrollTo("Évolution")
                Thread.sleep(2_000)
                shot("D4_station_graphique_sombre")
                // Fiche → recherche → accueil.
                rule.onAllNodesWithContentDescription("Retour").onFirst().performClick()
                rule.onAllNodesWithContentDescription("Retour").onFirst().performClick()
            }.onFailure { println("[sombre] station : $it") }
            // Qualité : bandes de classes et pastilles.
            runCatching {
                kotlinx.coroutines.runBlocking {
                    c.envFavorites.set(fr.hydroscope.app.env.EnvFavorite(fr.hydroscope.app.env.EnvKind.QUALITE, "06003100"), true)
                }
                waitAny("Mes stations")
                rule.onAllNodesWithText("Qualité").onFirst().performScrollTo().performClick()
                waitAny("Sancey", timeoutMs = 120_000)
                rule.onAllNodesWithText("Sancey", substring = true).onFirst().performClick()
                waitAny("Dernières analyses", "Analyses indisponibles", timeoutMs = 120_000)
                rule.onAllNodesWithText("analyses depuis", substring = true).onFirst().performScrollTo()
                Thread.sleep(1_000)
                shot("D5_qualite_graphique_sombre")
            }.onFailure { println("[sombre] qualité : $it") }
        } finally {
            kotlinx.coroutines.runBlocking { c.preferences.setTheme(fr.hydroscope.core.model.ThemePreference.SYSTEM) }
        }
    }
}
