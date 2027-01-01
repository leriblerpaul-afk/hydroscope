# HydroScope — notes pour les sessions de développement

Application Android nationale « météo des rivières ». Propriétaire non développeur : expliquer
simplement, en français ; ne jamais livrer une version qui ne compile pas. Cahier des charges :
règles strictes (aucune donnée, station, statistique ou point d'accès inventés ; donnée absente ≠ 0 ;
aucune clé secrète dans l'APK ; aucune dépense engagée automatiquement). Projet indépendant de
« Débits Doubs-Loue » (ne jamais le modifier).

## Construire
- AGP 9.5 (Kotlin intégré), Gradle 9.6, KSP pour Room, compileSdk/targetSdk 37, minSdk 26.
- Sans SDK Android (session cloud) : `HYDROSCOPE_JVM_ONLY=1 ./gradlew :core:hydrology:test …`
  (modules purs seulement). Maven Central renvoie souvent 429 : réessayer avec `--max-workers=1`.
- La CI GitHub Actions est l'oracle de compilation. Lire ses journaux :
  `gh api repos/leriblerpaul-afk/hydroscope/actions/jobs/<id>/logs` (lignes `e: ` = erreurs Kotlin).
- Smart cast impossible sur une propriété d'un autre module : utiliser `?.let`.

## Hub'Eau (constaté en CI le 10/12/2026)
- Référentiel : ≈ 6 570 stations. `observations_tr` ≈ 10 min de pas, 30 jours, tri décroissant.
- `observations_tr` refuse (HTTP 400) un `date_debut_obs` antérieur à 30 jours à la réception (constaté le
  28/12/2026, api_version 2.1.0) : toujours passer par `HubEauHydrometryApi.realtimeSince` (marge d'une heure).
- `obs_elab` par code site renvoie aussi les lignes des stations (code_station non nul) :
  `HubEauMappers.preferSiteLevel` garde la valeur du site.
- H en mm, Q en l/s. Statut 16 = validée ; qualification 8 = incorrecte (exclue des statistiques).

## Vigicrues (constaté en CI le 10/12/2026)
- `InfoVigiCru.geojson` : 337 tronçons ; niveau = `NivInfViCr`. `dhmentcru` date de 2020 : ce n'est
  PAS la date de la vigilance (ne pas l'afficher comme telle) ; afficher la date de récupération.
- `TronEntVigiCru.json?CdEntVigiCru=RS41&TypEntVigiCru=8` liste les stations du tronçon.
- `station.json` U263401001 : station de prévision, 3 crues historiques. `previsions.json` vide hors crue.

## Google Play Billing (constaté le 01/01/2027)
- Changer de formule dans le même abonnement (`monthly` ↔ `yearly`) : seuls `CHARGE_FULL_PRICE` et
  `WITHOUT_PRORATION` sont acceptés ; tout autre mode affiche « Une erreur s'est produite de notre côté ».
- Play Console, « Définir les prix » : montant hors taxes. 0,83 € → 0,99 € TTC ; 4,16 € → 4,99 € TTC (France).

## Organisation
Voir docs/ARCHITECTURE.md. Calculs en Kotlin pur testés (`core/hydrology`), UI dans `app/feature/*`.

## Fenêtre « Nouveautés »
- S'affiche après CHAQUE mise à jour (repère : `lastUpdateTime` d'Android), jamais à la 1re installation.
- À chaque nouvelle version : ajouter ses notes (FR + EN) dans `WhatsNew.history`, sinon rien ne s'affiche.
