# Historique des versions

## 0.1.0 (en cours, non publiée)

Identité et fiche station de Débits Doubs-Loue (demande du 10/12/2026).

- Couleurs, formes, typographie Raleway et en-têtes ondulés identiques à Débits Doubs-Loue.
- Fiche station : en-tête ondulé avec débit, hauteur, tendance et état hydrologique.
  - Mode expert : onglets Direct, Historique, Statistiques, Infos comme Débits Doubs-Loue
    (graphique zoomable avec lignes de référence et prévision officielle, 7 grandeurs élaborées
    avec dates et export CSV, module, QMNA5, VCN, crues 2 à 50 ans, débits mensuels et classés).
  - Mode grand public : « En ce moment » en phrases, graphique en dégradé avec lecture au doigt,
    trois chiffres clés, débit moyen de chaque mois, crues, la station.
- Accueil : en-tête ondulé, cartes de stations avec grand chiffre et courbe des 48 dernières heures.
- Carte nationale : toutes les stations géolocalisées sur fond IGN (plan, plan gris, photo),
  regroupées selon le zoom ; toucher une station ouvre sa fiche.

Socle de l'application.

- Référentiel national des stations Hub'Eau (≈ 6 570 stations constatées le 10/12/2026), stocké sur
  l'appareil et mis à jour chaque semaine.
- Recherche par rivière, station, commune, département ou code, sans tenir compte des accents.
- Fiche station : débit et hauteur actuels, fraîcheur de la mesure, tendance (1 h à 7 jours),
  graphique 6 h à 30 jours, historique des débits journaliers, informations techniques et sources.
- Situation saisonnière du débit (percentile sur ±15 jours, au moins 10 années de référence).
- Vigilance crues nationale à l'accueil, crues historiques et prévisions officielles Vigicrues sur la fiche.
- Favoris, mode grand public / expert, thème clair / sombre / système.
- Débits journaliers : la valeur du site est retenue quand Hub'Eau renvoie aussi celles de ses stations.
