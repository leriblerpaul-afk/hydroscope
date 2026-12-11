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

- Tracés des tronçons (carte, couche « Vigilance crues ») : même `InfoVigiCru.geojson`, géométries
  `MultiLineString` en degrés WGS84, sans membre `crs` (constaté en CI le 10/12/2026 : 337 tronçons,
  2,2 Mo). Couleur = `NivInfViCr` publié ; un niveau inconnu n'est pas dessiné.

## Hub'Eau Piézométrie (v1) – nappes

- Base `https://hubeau.eaufrance.fr/api/v1/niveaux_nappes/`, sans clé. Données ADES (BRGM et producteurs).
- `stations` : 23 415 piézomètres au 10/12/2026. HydroScope télécharge chaque semaine ceux qui ont
  des mesures depuis deux ans (`date_recherche`, 3 442 au 10/12/2026), pour la recherche ; la carte
  montre ceux dont la dernière mesure date de moins de 400 jours.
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

- Cours d'eau (couche « Cours d'eau » de la carte) : `LAYER=HYDROGRAPHY.HYDROGRAPHY`, `STYLE=normal`,
  `TILEMATRIXSET=PM_6_18` (zooms 6 à 18), `image/png` transparent. Constaté dans les capacités WMTS
  en CI le 10/12/2026 (tuile d'essai : HTTP 200).

## Météo-France : radar de précipitations (mis de côté le 10/12/2026, non utilisé par l'application)

- API « Radar » du portail https://portail-api.meteofrance.fr (abonnement gratuit du propriétaire) :
  `GET https://public-api.meteofrance.fr/public/DPRadar/v1/mosaiques/METROPOLE/observations/LAME_D_EAU/produit?maille=500`
  (HDF5 ; `maille=1000` = BUFR). Dernière mosaïque seulement, nouvelle image toutes les 5 min,
  conservation 20 h. Authentification : jeton OAuth2 obtenu avec l'« Application ID » (en-tête
  `Authorization: Basic …` sur `https://portail-api.meteofrance.fr/token`, jeton valable 1 h).
- La clé reste sur le serveur du propriétaire (`/etc/hydroscope-radar.env`, droits 600) ; jamais
  dans l'APK ni sur GitHub (éventuellement en secret chiffré GitHub Actions pour un test ponctuel).
- Le relais lit le fichier ODIM (gain, offset, nodata, undetect, projection `projdef`), convertit
  le cumul 5 min en mm/h, reprojette en Web Mercator et publie `index.json` + `frames/AAAAMMJJHHMM.png`
  (2 h). Pixel sans donnée = grisé « Pas de donnée radar », jamais « pas de pluie ».
- L'application affiche la date réelle de chaque image (heure de Paris) et précise qu'il s'agit
  d'observations, pas de prévisions. Licence Ouverte Etalab ; mention « Source : Météo-France ».
- Structure HDF5 exacte : vérifiée sur un fichier réel dès l'ouverture de l'abonnement
  (`inspect.txt` publié par le relais, job CI « relais-radar »). Non vérifiée au 10/12/2026.

## Non utilisées pour l'instant

- Hub'Eau Hydrobiologie, Poissons : prévus.

## Hub'Eau Température des cours d'eau (v1)

`https://hubeau.eaufrance.fr/api/v1/temperature/` : `station` et `chronique`.

- Constaté le 10/12/2026 : sans `format=json`, l'API répond HTTP 500. Le paramètre est toujours envoyé.
- `station` : `code_station` (ex. 06462950 « CUSANCIN A BAUME-LES-DAMES 1 »), libellé, localisation,
  commune, département, cours d'eau, masse d'eau, coordonnées WGS84. Référentiel gardé 7 jours dans
  `filesDir/env/temperature-stations.json`.
- `chronique` : `date_mesure_temp` + `heure_mesure_temp`, `resultat` en °C. **Hypothèse documentée** :
  date et heure sont lues comme l'heure légale de Paris (heure locale de la station) ; à confirmer.
  Les 400 derniers jours (au plus 15 000 mesures), gardés 30 min en mémoire. Les valeurs hors
  −5…45 °C sont écartées des moyennes journalières. Les données arrivent souvent avec retard :
  la fiche affiche toujours la date de la dernière mesure publiée, jamais « en ce moment ».
- Stations en service : d'après la fiche data.gouv de l'API, une cinquantaine seulement des ~760
  stations sont encore actives. La carte n'affiche que celles qui ont publié au moins une mesure
  l'un des jours sondés (3, 10, 20 jours avant aujourd'hui et le 15 de chacun des 12 mois
  précédents, `fields=code_station`) ; liste gardée 3 jours. Si le sondage échoue, toutes les
  stations sont affichées avec un avertissement. Constaté le 10/12/2026 : 148 stations avec
  mesure le 24/05/2026, 11 le 10/11/2026, aucune sur les 20 derniers jours (publication en
  retard de plusieurs semaines) ; Cusancin à Baume-les-Dames (06462950) : 818 mesures au total,
  aucune sur la dernière année.
- Qualité : constaté le 10/12/2026 à 05191900, 9 035 mesures sur 400 jours, toutes « 4 = Non qualifié »,
  maximum 90,1 °C, 253 valeurs au-dessus de 30 °C (fin d'après-midi en septembre : sonde à l'air).
  Règles HydroScope (`TemperatureStats`) : valeurs hors −1…35 °C écartées (comptées et signalées) ;
  journée dont l'écart max − min dépasse 10 °C jugée douteuse et exclue des résumés annuels
  (comptée et signalée). Aucune valeur n'est corrigée. Avertissement « mesures brutes » sur la fiche.
- Repères 20 et 25 °C : indicatifs (espèces d'eau froide), pas des seuils réglementaires.

## Hub'Eau Écoulement des cours d'eau (ONDE, OFB, v1)

`https://hubeau.eaufrance.fr/api/v1/ecoulement/` : `observations` (aussi `stations`, `campagnes`).

- Constaté le 10/12/2026 : 374 825 observations, 3 548 sites ; tri `sort=desc` ; sur 400 jours,
  20 000 lignes (profondeur maximale) couvrant 3 302 sites. Codes : 1 et 1a (écoulement visible),
  1f (visible faible), 2 (non visible), 3 (assec), 4 (observation impossible), parfois vide.
- Les codes de site peuvent contenir des espaces (ex. « O968 5312 ») : ils sont gardés tels quels.
- Carte : dernière observation de chaque site sur 400 jours (`filesDir/env/onde-recent.json`, 12 h).
  Fiche : toutes les observations du site depuis 2010 (6 h en mémoire).
- ONDE est une observation visuelle : ce n'est ni un débit ni une restriction d'usage.

## Hub'Eau Qualité des cours d'eau (v2, Naïades)

`https://hubeau.eaufrance.fr/api/v2/qualite_rivieres/` : `station_pc` et `analyse_pc`.

- Constaté en CI le 11/12/2026 : 25 742 stations ; 4 368 avec au moins un prélèvement depuis un an
  (`date_debut_prelevement`, 0,9 Mo en une page de 20 000 avec `fields`). Coordonnées WGS84 fournies.
- `analyse_pc` : `date_prelevement`, `code_parametre`, `libelle_parametre`, `resultat`,
  `symbole_unite` (ex. « mg(NO3)/L »), `code_remarque` + `mnemo_remarque` (10 = « Résultat < au seuil
  de quantification » : la valeur publiée est le seuil), `libelle_qualification` (« Correcte »…),
  `libelle_fraction`. Plusieurs codes de paramètre séparés par des virgules sont acceptés.
  Une grande station publie plus de 58 000 analyses (06017100) : HydroScope filtre toujours sur ses
  13 paramètres (1340, 1433, 1350, 1335, 1339, 1311, 1312, 1313, 1841, 1302, 1303, 1305, 1301).
- Délai : à la station 06003100 (Buhin à Sancey), dernier prélèvement publié le 03/04/2026, soit
  8 mois avant la consultation. La fiche affiche toujours la date du prélèvement et ce retard.
- Grilles (code : `QualityGrid`, relues le 11/12/2026) ; comparaison seulement si l'unité publiée
  est celle de la grille ; classes indicatives, jamais présentées comme l'état officiel :
  - DCE : arrêté du 27 juillet 2018, annexe 3, tableau 38 (cours d'eau, cas général) : O2 8/6/4/3,
    saturation 90/70/50/30, DBO5 3/6/10/25, COD 5/7/10/15, PO4 0,1/0,5/1/2, Ptot 0,05/0,2/0,5/1,
    NH4 0,1/0,5/2/5, NO2 0,1/0,3/0,5/1, NO3 10/50 (pas de limite plus fine), pH min 6,5/6/5,5/4,5 et
    max 8,2/9/9,5/10. Règle : 90e percentile (10e pour l'oxygène et le pH min), < LQ = LQ/2.
  - SEQ-Eau v2 (MEDD et agences, 21/03/2003), classes par altération (grille de Débits Doubs-Loue
    vérifiée ligne à ligne ; MES et turbidité laissées sans classe faute de lecture concordante des
    sources) ; règle : 90e percentile dès 10 analyses, sinon la plus défavorable.
  - Baignade : directive 2006/7/CE, eaux intérieures : E. coli 500/1 000, entérocoques 200/400 par
    100 ml (95e percentile). Constaté : E. coli (1449) et entérocoques (6455) rares dans Naïades
    (234 et 184 analyses en un an, France entière).
- Les températures de la grille DCE dépendent du type piscicole (salmonicole ou cyprinicole), non
  connu par station : pas de classe DCE pour la température.

## Hub'Eau Hydrobiologie (v1) et État piscicole (v1)

- Hydrobiologie `indices` : constaté le 11/12/2026, `size=20000` refusé (HTTP 400) ; pages de 5 000.
  Codes : 7613 I2M2, 5910 IBG équivalent IBGN, 5856 IBD, 2928 IBMR ; 19 341 I2M2 publiés depuis 6 ans.
  Classe I2M2 : limites du cas le plus courant de l'arrêté du 27/07/2018 (tableau 16) :
  0,665 / 0,443 / 0,295 / 0,148 ; IBG, IBD, IBMR affichés sans classe.
- État piscicole `indicateurs` : `ipr_note`, `ipr_code_classe` (1 à 5) et `ipr_libelle_classe`
  publiés par l'OFB : affichés tels quels. 8 991 pêches depuis 6 ans (2,3 Mo, 20 s) ; la carte
  garde 4 ans, liste gardée 7 jours sur le téléphone.

## Données fictives

Uniquement dans `src/test/resources` (fichier `LISEZMOI.md` à côté), jamais dans l'application.

## VigiEau (restrictions d'usage de l'eau)

`https://api.vigieau.gouv.fr/api/zones?lon=…&lat=…&zoneType=SUP|SOU` (sans clé, Licence Ouverte 2.0,
code : github.com/MTES-MCT/vigieau-api). Constaté le 10/12/2026 : réponse `[]` pour Besançon,
Vuillafans et un point en mer (aucune zone d'alerte en vigueur en décembre) ; la documentation
prévoit aussi 404 dans ce cas. HydroScope affiche alors « aucune restriction en vigueur signalée
par VigiEau à cet endroit » et un lien vers vigieau.gouv.fr ; seul l'arrêté préfectoral fait foi.
Champs lus : nom, code, type, niveauGravite, departement, arrete (dates, PDF), usages.
