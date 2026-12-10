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
- Constat : certaines stations (ex. Doubs à Dole, U255201001) n'ont ni débit temps réel ni QmnJ.
  L'application l'affiche tel quel.

## Vigicrues

- Services sans clé utilisés : `services/1/InfoVigiCru.geojson` (vigilance par tronçon),
  `services/station.json/index.php?CdStationHydro=…` (crues historiques, station de prévision),
  `services/previsions.json/index.php?CdStationHydro=…&FormatDate=iso[&GrdSimul=Q]`
  (prévisions, vides hors épisode), `services/TronEntVigiCru.json` (tronçons et stations).
- Licence : Etalab 2.0 (page services de Vigicrues), mention « Source : Vigicrues ».
- À confirmer en CI : fuseau horaire du champ `dhmentcru`, association station ↔ tronçon.
- Règle : un niveau de vigilance n'est jamais déduit d'un débit, d'une hauteur ou d'un percentile.

## Non utilisées pour l'instant

- Météo-France (radar) : impossible sans clé secrète ; nécessite un relais conforme (voir COSTS.md).
- Hub'Eau Piézométrie, Température, Qualité, Hydrobiologie, Poissons ; ONDE ; VigiEau : prévus.

## Données fictives

Uniquement dans `src/test/resources` (fichier `LISEZMOI.md` à côté), jamais dans l'application.
