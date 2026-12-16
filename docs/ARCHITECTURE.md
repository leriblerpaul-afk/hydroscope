# Architecture

## Principes

- Une donnée affichée vient toujours d'une source identifiée ; une donnée absente reste absente
  (jamais remplacée par zéro ni par une valeur inventée).
- Les calculs (indice saisonnier, tendances, formats) sont en Kotlin pur, sans dépendance Android,
  et testés unitairement. L'interface ne fait qu'afficher.
- Les sources sont isolées derrière des clients dédiés : ajouter une source = ajouter un module `data/…`.
- Hors ligne d'abord : tout ce qui a été récupéré est stocké (Room) et affiché immédiatement,
  puis actualisé.

## Modules

| Module | Type | Rôle |
|---|---|---|
| `core/model` | Kotlin pur | Modèle commun : `Station`, `StationId` (fournisseur + code), `Observation`, `DailyValue`, vigilance, prévisions |
| `core/common` | Kotlin pur | Formats français (virgule, espaces fines, unités), dates relatives, fraîcheur, recherche texte, glossaire, fuseaux d'outre-mer |
| `core/hydrology` | Kotlin pur | `SeasonalIndex`, `TrendEngine`, `Percentiles`, `SeriesTools`, `CurrentValues` |
| `core/network` | Kotlin pur | OkHttp, `JsonHttp` (concurrence bornée, déduplication, retries avec `Retry-After`), disjoncteur, erreurs typées |
| `data/hubeau` | Kotlin pur | Client Hub'Eau Hydrométrie v2 (référentiel, `observations_tr`, `obs_elab`), DTO, conversions d'unités |
| `data/vigicrues` | Kotlin pur | Client Vigicrues (vigilance GeoJSON, stations, prévisions, tronçons), analyse tolérante |
| `core/designsystem` | Android | Thème Material 3, police Raleway, palette, composants, graphique `HydroLineChart` |
| `core/database` | Android | Room : stations, observations, sites, favoris (table unique pour stations, nappes « nappe: », température « temperature: », assecs « onde: » et qualité « qualite: »), état de synchronisation, vigilance |
| `core/data` | Android | Dépôts (cache + actualisation), préférences DataStore, calcul des situations, tâche WorkManager |
| `app` | Android | Application Compose : navigation, écrans, injection manuelle (`AppContainer`) |

Le découpage par fonctionnalité (`feature/home`, `feature/search`, `feature/station`,
`feature/explore`) se fait à l'intérieur de `app` tant que les écrans restent peu nombreux ; ils
pourront devenir des modules séparés si le nombre d'écrans le justifie.

## Flux d'une fiche station

1. `StationViewModel` lit la station en base et publie aussitôt les dernières données enregistrées.
2. En parallèle : mesures temps réel Q et H (incrémentales, recouvrement de 6 h), débits journaliers
   du site (recouvrement de 90 jours), métadonnées du site, informations Vigicrues.
3. `SituationCalculator` recalcule tendance et situation saisonnière à partir de la base.
4. Si la station est une station de prévision Vigicrues, les prévisions H et Q sont demandées.

Chaque échec est signalé à l'écran ; les données précédentes restent affichées avec leur date.

## Identifiants

`StationId` = fournisseur + code officiel (`hubeau-hydrometrie:U263401001`). Deux entités de types
différents ne sont jamais fusionnées d'après un nom ou une position.

## Choix techniques

- AGP 9 (Kotlin intégré), Compose BOM, Room + KSP, DataStore, WorkManager, Navigation typée,
  kotlinx.serialization, OkHttp. Versions alignées sur un projet qui compile déjà en CI.
- Injection manuelle (`AppContainer`) : moins de magie, compilation plus rapide ; Hilt pourra être
  ajouté si le graphe grossit.
- Pas de bibliothèque de graphiques : `HydroLineChart` dessine sur `Canvas` (lacunes non reliées,
  enveloppe de prévision, seuils, info-bulle, description pour TalkBack).
- `HYDROSCOPE_JVM_ONLY=1` permet de construire et tester les modules purs sans SDK Android.
