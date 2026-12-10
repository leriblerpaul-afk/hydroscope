# Sources de données

Vérifications faites le 10/12/2026. Toute information marquée « à confirmer » doit être revérifiée
avant publication sur Google Play.

## Hub'Eau Hydrométrie (v2)

- Base : `https://hubeau.eaufrance.fr/api/v2/hydrometrie/` (la v1 est arrêtée depuis le 05/05/2025).
- Accès ouvert, sans clé. Limite d'appels non documentée ; aucun engagement de disponibilité
  publié (fiche data.gouv.fr). Tableau d'état : `https://hubeau.eaufrance.fr/status`.
- Licence : la fiche data.gouv.fr renvoie à la Licence Ouverte 2.0 « sauf indication contraire ».
  **À confirmer** auprès de Hub'Eau avant usage commercial.
- Points d'accès utilisés :
  - `referentiel/stations` : stations (code_station, code_site, libellés, cours d'eau, commune,
    département, région, coordonnées WGS84, en_service, dates d'ouverture et de fermeture…).
  - `referentiel/sites` : sites (surface_bv, premier_mois_annee_hydro_site, influence…).
  - `observations_tr` : mesures temps réel, environ 30 jours, tri décroissant, pagination par `next`.
    H en **mm**, Q en **l/s** (convertis en m et m³/s, valeur d'origine conservée).
  - `obs_elab` : données élaborées par **site** (`QmnJ` débit moyen journalier, `QmM`, `QIXnJ`…),
    tri croissant, `size` ≤ 20000, 206 + `next` si pagination.
- Codes de statut : 4 brute, 8 corrigée, 12 pré-validée, 16 validée. Qualification : 8 incorrecte
  (exclue des statistiques), 12 douteuse, 20 bonne.
- Constaté en CI le 10/12/2026 : 6 573 stations au référentiel ; U263401001 : 282 mesures de débit
  sur 48 h (pas d'environ 10 min) ; site U2634010 : surface du bassin 1 300 km², année hydrologique
  débutant en septembre. `obs_elab` interrogé par site renvoie chaque jour deux fois (ligne du site
  avec `code_station` nul et ligne de la station) : seule la valeur du site est conservée.
- Constat : certaines stations (ex. Doubs à Dole, U255201001) n'ont ni débit temps réel ni QmnJ.
  L'application l'affiche tel quel.

## Vigicrues

- Services sans clé utilisés : `services/1/InfoVigiCru.geojson` (vigilance par tronçon),
  `services/station.json/index.php?CdStationHydro=…` (crues historiques, station de prévision),
  `services/previsions.json/index.php?CdStationHydro=…&FormatDate=iso[&GrdSimul=Q]`
  (prévisions, vides hors épisode), `services/TronEntVigiCru.json` (tronçons et stations).
- Licence : Etalab 2.0 (page services de Vigicrues), mention « Source : Vigicrues ».
- Constaté en CI le 10/12/2026 : 337 tronçons dans `InfoVigiCru.geojson` (niveau `NivInfViCr`) ;
  le champ `dhmentcru` vaut 2020-09-15 : c'est une date de mise à jour de l'entité, **pas** de la
  vigilance, elle n'est donc pas affichée. 341 tronçons dans `TronEntVigiCru.json` ; le tronçon RS41
  liste 14 stations (dont U263401001) ; `station.json` U263401001 = station de prévision avec 3 crues
  historiques ; `previsions.json` vide hors épisode de crue.
- Règle : un niveau de vigilance n'est jamais déduit d'un débit, d'une hauteur ou d'un percentile.

## Hub'Eau Piézométrie (v1) – nappes

- Base `https://hubeau.eaufrance.fr/api/v1/niveaux_nappes/`, sans clé. Données ADES (BRGM et producteurs).
- `stations` : référentiel national (téléchargé une fois par semaine, découpé par département si le
  total dépasse 20 000) ; un piézomètre est dit « actif » si sa dernière mesure date de moins de
  400 jours (seuls ceux-là sont sur la carte, tous sont dans la recherche).
- `chroniques` (clé `bss_id`, le code BSS contient « / ») : niveaux journaliers, toute la chronique
  au premier affichage puis les 60 derniers jours.
- `chroniques_tr` : niveaux temps réel des piézomètres télétransmis (30 derniers jours, en mémoire).
- `niveau_nappe_eau` / `niveau_eau_ngf` en m NGF ; `profondeur_nappe` en m sous le repère.
  Une valeur absente reste absente.
- Classes de situation (très bas → très haut) calculées par HydroScope sur le modèle des bulletins
  BRGM (quantiles 10/20/40/60/80/90 % par jour de l'année, fenêtre ±7 jours, au moins 5 années) :
  ce ne sont pas des restrictions d'usage officielles.

## Fonds de carte IGN (Géoplateforme)

- Service WMTS public `https://data.geopf.fr/wmts`, sans clé ni compte (`TILEMATRIXSET=PM`,
  Web Mercator). Couches : `GEOGRAPHICALGRIDSYSTEMS.PLANIGNV2` (Plan IGN, affiché aussi en gris)
  et `ORTHOIMAGERY.ORTHOPHOTOS` (photographies aériennes). Mêmes URL que Débits Doubs-Loue.
- Licence : données IGN sous Licence Ouverte Etalab 2.0 ; mention « © IGN – Plan IGN » affichée sur la carte.
- Aucune limite de débit publiée pour le WMTS au 10/12/2026 (non vérifié sur une source officielle) :
  HydroScope garde un cache disque de 80 Mo et télécharge au plus 6 tuiles à la fois.
- Points des stations : coordonnées WGS84 du référentiel Hub'Eau (aucune position déduite).

## Non utilisées pour l'instant

- Météo-France (radar) : impossible sans clé secrète ; nécessite un relais conforme (voir COSTS.md).
- Hub'Eau Piézométrie, Température, Qualité, Hydrobiologie, Poissons ; ONDE ; VigiEau : prévus.

## Données fictives

Uniquement dans `src/test/resources` (fichier `LISEZMOI.md` à côté), jamais dans l'application.
