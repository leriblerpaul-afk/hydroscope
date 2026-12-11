# Feuille de route

Reprend les phases du cahier des charges (§42). État au 10/12/2026.

## Phase 1 — Socle national

| Élément | État |
|---|---|
| Projet indépendant, architecture modulaire | Fait |
| Design system (palette provisoire, Raleway) | Fait, identité propre à définir |
| Référentiel national, recherche, cache local | Fait |
| Débits et hauteurs, historiques, favoris | Fait |
| Mode grand public / expert, fiche d'identité | Fait |
| Carte nationale | Fait (carte maison, fonds IGN) |

## Phase 2 — Compréhension hydrologique

| Élément | État |
|---|---|
| Situation saisonnière, percentiles, tendances | Fait (testé) |
| Crues historiques, vigilance, prévisions officielles | Fait (formats confirmés en CI) |
| Statistiques (débits caractéristiques, records, années) | Fait |
| Alertes simples (seuils personnels, WorkManager) | Fait (crue et étiage, prévision Vigicrues) |
| Graphiques partageables (image) | Fait |

## Phase 3 — Généralisation environnementale

Nappes (Hub'Eau Piézométrie), température de l'eau (Hub'Eau Température) et assecs (ONDE) : **fait**
(carte et fiches). Qualité de l'eau : physico-chimie (Naïades, grilles DCE, SEQ-Eau, baignade),
hydrobiologie (I2M2, IBG, IBD, IBMR) et poissons (IPR) : **fait** le 11/12/2026, fiche en onglets.
Chaque source = un module `data/…` + un onglet.

## Phase 4 — Différenciation

Radar national : mis de côté par le propriétaire (10/12/2026) et retiré de l'application. Le relais
serveur reste dans tools/radar-relay (l'écran est dans l'historique Git, commit 286adfd) pour une
reprise éventuelle. Ensuite : bassins versants, cumuls spatialisés, réseau amont-aval, graphiques multi-stations, synthèses.

## Phase 5 — Préparation commerciale

Widgets, alertes avancées, bulletins, Google Play Billing, droits Premium, vérification sécurisée
des abonnements, fiche Play Store. Aucune fonction Premium n'est affichée tant qu'elle n'existe pas.

## Phases 6 et 7

Publication (APK de validation, AAB signé, tests internes puis fermés, production) et améliorations
post-publication. Pas d'iOS ni de version internationale sans demande explicite.

## Prochaines étapes proposées

1. Valider l'APK 0.1.0 sur téléphone (stations variées, outre-mer, stations fermées).
2. Carte nationale.
3. Alertes simples et statistiques.
4. Nappes.
