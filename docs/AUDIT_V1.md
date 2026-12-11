# Audit du projet avant la V1.0 (11/12/2026)

Point de départ : version test19 (commit du bulletin « météo des rivières »). Audit mené en lisant
le code, la CI et les captures réelles ; rien n'est supposé fonctionner parce qu'un écran existe.
Référence : cahier des charges « Finalisation V1.0 » (docs/specs dans le dossier du projet).

## 1. Architecture

| Élément | Constat |
|---|---|
| Langage, interface | Kotlin 2.3.20, Jetpack Compose (BOM 2026.11.01), Material 3 |
| Construction | AGP 9.5.3, Gradle 9.6, KSP (Room), compileSdk 37, targetSdk 37, minSdk 26 |
| Package | `fr.hydroscope.app` (debug : `.debug`). Pas encore publié : à confirmer avant la création de l'application dans Play Console |
| Modules | `app` (écrans), `core:designsystem`, `core:data` (dépôts, Room, DataStore), `core:database`, `core:model`, `core:hydrology` (calculs Kotlin purs, testés), `core:network` (OkHttp), `core:common`, `data:hubeau`, `data:vigicrues` |
| Navigation | Navigation Compose typée (routes `@Serializable`), barre du bas à 4 onglets |
| Injection | Manuelle (`AppContainer`) |
| Stockage | Room (stations, observations, vigilance, favoris de stations), DataStore (préférences), fichiers JSON (`FileCache` : nappes suivies, favoris environnementaux, caches ONDE/température/qualité), alertes (fichier) |
| Arrière-plan | WorkManager : `AlertWorker` (alertes, périodique ~15 min), `StationsWidgetWorker` (30 min), `ReferentialSyncWorker` |
| Réseau | Hub'Eau (hydrométrie v2, piézométrie, température, écoulement ONDE, qualité v2, hydrobiologie, état piscicole), Vigicrues, VigiEau, fonds IGN. Aucune clé API, aucun compte |
| Permissions | INTERNET, ACCESS_NETWORK_STATE, POST_NOTIFICATIONS (demandée à la création d'une alerte). Pas de localisation |
| Composants exportés | `MainActivity` seulement (lanceur). Widget et FileProvider non exportés |
| Bibliothèques natives | Aucune (pas de contrainte 16 Ko à traiter) |
| Release | R8 + réduction des ressources activés ; signature lue dans des variables d'environnement ou `keystore.properties` (ignoré par Git) ; la CI ne compile la release que si les secrets existent : **la version release n'a donc jamais été compilée ni testée** |

## 2. Fonctionnalités : état réel

| Module | État |
|---|---|
| Hydrométrie : débit/hauteur instantanés, tendance, fiche grand public | Fonctionnel (captures CI) |
| Historique journalier (QmnJ, QIXnJ, HIXnJ…), sélection de période | Fonctionnel, **toute la chronique accessible sans limite** |
| Statistiques (module, QMNA2/5, VCN3/10, crues Gumbel Q2–Q50, débits classés, mensuels) | Fonctionnel, **seuils de validité insuffisants** (voir § 4) |
| Prévisions et crues historiques Vigicrues | Fonctionnel |
| Nappes : situation, années comparées, IPS mensuel, statistiques, chronique | Fonctionnel, chronique entière sans limite |
| Température : dernière mesure, série 400 jours, statistiques | Fonctionnel |
| Assecs ONDE : carte, fiche, historique | Fonctionnel |
| Qualité physico-chimique (DCE, SEQ-Eau, baignade), hydrobiologie, poissons | Fonctionnel (10 ans physico, tout l'historique biologie) |
| Restrictions VigiEau (au point de la station) | Fonctionnel |
| Carte nationale, couches, vigilance | Fonctionnel |
| Favoris | Fonctionnel, **trois stockages séparés** (stations Room, nappes, autres thèmes) et **aucune limite** |
| Alertes personnalisées (débit/hauteur, au-dessus/au-dessous, prévision) | Fonctionnel, **aucune limite** |
| Widget « Mes stations » | Fonctionnel, affiche **tous** les favoris (pas de choix de station) |
| Bulletin « météo des rivières » | Fonctionnel (test19) |
| Partage de graphique en image | Fonctionnel |
| Export CSV | Existe pour débits/hauteurs (direct, historique) et nappes ; **gratuit** ; pas pour température, qualité, ONDE |
| Mode grand public / expert | Fonctionnel, indépendant de tout abonnement |
| Radar de pluie | Retiré (10/12/2026), relais conservé hors APK : **ne pas réintroduire** (cahier § 3) |
| Free / Premium, Google Play Billing | **Absents** |

## 3. Écarts avec le cahier des charges (bloquants P0)

1. Aucune gestion des droits Free/Premium ni de Google Play Billing.
2. Favoris : pas de limite de 5 toutes catégories ; trois stockages à compter ensemble ; pas de
   gestion « favoris inactifs » au retour en Free.
3. Alertes : pas de limite de 2 règles actives ; pas de choix des alertes actives au retour en Free.
4. Historiques : aucune fenêtre gratuite (journalier 1 an, nappes 1 an, température 1 an, qualité et
   biologie 3 ans, ONDE 2 ans). Le calcul doit rester sur la chronique complète, seul l'affichage est limité.
5. Statistiques avancées (QMNA5, VCN3/VCN10, débits classés, mensuels interannuels détaillés,
   Q5–Q50, comparaisons interannuelles) non distinguées des statistiques gratuites.
6. Export CSV gratuit (doit devenir Premium) ; partage d'image reste gratuit.
7. Widget : Free limité à 1 station choisie.
8. Validité statistique (§ 4).
9. Version `0.1.0` → `1.0.0` ; release jamais compilée en CI (R8 non vérifié), AAB jamais produit.
10. Documents de publication incomplets (politique de confidentialité à compléter avec la
    facturation, conditions d'utilisation absentes, fiche Play Store, procédure Play Console, démarches).

## 4. Validité des statistiques (constats)

| Calcul | Constat | Correction prévue |
|---|---|---|
| Années utilisées | Années civiles complètes à 90 % (bon) | Conserver |
| Module interannuel | Calculé dès **1** année complète | Exiger au moins 5 années complètes, sinon « Données insuffisantes pour le calcul » |
| QMNA2 / QMNA5 (log-normale) | Ajusté dès 2 années | Exiger au moins 10 années (QMNA2 : 5) |
| VCN3 / VCN10 | Même règle que QMNA | Même seuil |
| Crues (Gumbel, L-moments) | Ajusté dès 5 années ; Q50 affiché même extrapolé (signalé « extrapolé » si T > 2n) | Masquer un quantile si T > 2n (« Données insuffisantes ») ; intervalles de confiance conservés |
| Situation saisonnière | ± 15 jours, au moins 60 valeurs (bon) | Conserver |
| Classes de qualité | Grilles officielles sourcées, unités contrôlées, < LQ gérées | Conserver |
| ONDE | Observations ponctuelles, jamais présentées comme continues | Conserver |
| Bulletin | Comparaison de deux mesures publiées, stations sans mesure non comptées | Conserver |

## 5. Sécurité et confidentialité

- Aucune clé ni secret dans le code ou l'APK (vérifié : pas de clé API, pas de compte de service).
- Pas de compte utilisateur, pas de collecte de données personnelles, pas de statistiques d'usage,
  pas de publicité. Les requêtes partent directement du téléphone vers les services publics.
- Sauvegarde Android autorisée avec règles (préférences et favoris) : à garder, utile pour
  retrouver ses favoris après changement de téléphone.
- Le relais radar (dossier `tools/`) n'est pas dans l'APK.

## 6. Ordre de travail retenu

1. Droits centralisés (`PremiumFeature`, `EntitlementPolicy`, limites dans un seul fichier), testés.
2. Google Play Billing 9 (architecture A, voir docs/BILLING.md) avec cache des droits 7 jours.
3. Application des limites à tous les niveaux (interface, logique, widget, exports, alertes).
4. Écran Premium, statut dans les réglages, retour en Free sans perte de données.
5. Seuils statistiques ci-dessus.
6. Compilation release + AAB en CI sans clé (non signé) pour vérifier R8, puis signée avec tes clés.
7. Documents et procédure Play Console.
