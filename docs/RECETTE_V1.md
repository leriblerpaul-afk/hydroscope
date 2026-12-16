# Recette HydroScope 1.0.0

Bilan honnête au 11/12/2026. Légende : ✅ vérifié par un test automatique (nom du test) ·
🖼 vérifié sur capture réelle de la CI · 🧑 à vérifier par toi sur téléphone ou dans la Play Console ·
❌ non vérifié.

Environnement de test : CI GitHub Actions (Linux), Robolectric (Android 15, API 35, écran
411 × 891 dp), vrais services Hub'Eau et Vigicrues. **Aucun test sur téléphone physique, ni sur
Android 16, ni d'achat réel n'a été effectué par Claude.**

## 61. Fonctionnel général
| Point | État |
|---|---|
| Premier démarrage, onglets, vigilance réelle | ✅ `AppStartTest.startsAndShowsMainTabs` |
| Recherche, fiche station, graphiques, historique | ✅ `AppStartTest.searchAndOpenStation` 🖼 |
| Carte nationale | ✅ `AppStartTest.nationalMap` 🖼 |
| Fiches nappe, température, ONDE, qualité | ✅ `AppStartTest.nappes`, `.carteAssecsEtTemperature`, `.qualiteDeLEau`, `EnvScreensTest.temperature`, `.onde` 🖼 |
| Mode sombre, mode expert / grand public | ✅ `AppStartTest.modeSombre` 🖼 |
| Retour à la racine par l'onglet | ✅ `AppStartTest.retapTabReturnsToRoot` |
| Bulletin « météo des rivières » | ✅ `AppStartTest.bulletin` 🖼 |
| Widget (rendu, choix des stations) | ✅ `StationsWidgetTest`, `WidgetChoiceTest` |
| Hors connexion, erreurs réseau | 🧑 mode avion sur téléphone |
| Tailles de police, plusieurs téléphones, Android 16 | 🧑 |

## 62–65. Free, Premium, retour en Free
| Point | État |
|---|---|
| 6e favori bloqué (toutes catégories), proposition fermable | ✅ `PremiumLimitsTest` |
| 3e alerte bloquée | ✅ `PremiumLimitsTest` |
| Premium : favoris et alertes sans limite | ✅ `PremiumLimitsTest` |
| Retour en Free : rien supprimé, 5 favoris et 2 alertes actifs, choix possible | ✅ `PremiumLimitsTest` |
| Nouvel abonnement : tout réactivé | ✅ `PremiumLimitsTest` |
| Paiement en attente / abonnement suspendu sans droits | ✅ `PremiumLimitsTest`, `PremiumTest.pendingPaymentGivesNothing`, `.suspendedGivesNothing` |
| Cache hors connexion 7 jours | ✅ `PremiumTest.offlineToleranceIsSevenDays` |
| Vérification de signature d'achat | ✅ `PremiumTest.verifiesRealSignatureAndRejectsTampering` |
| Historique gratuit : fenêtre + dernière mesure toujours visible | ✅ `PremiumTest.keepsWindowAndAlwaysTheLatestObservation` |
| Écran Premium, prix Google Play, économie calculée, essai si proposé | ✅ `PremiumScreenTest` (faux Google Play, prix fictifs) 🖼 |
| Statut dans Réglages | ✅ `PremiumScreenTest` 🖼 |
| Onglet Analyses : présentation en Free, outils en Premium | ✅ `AnalysesTest.analysesTab` (vraie station, faux Google Play) 🖼 |
| Historiques limités, CSV et statistiques avancées verrouillés | 🧑 visuel sur téléphone (code centralisé, pas de test d'écran dédié) |

## 64. Google Play Billing (vrais achats)
🧑 **Entièrement à faire** avec des testeurs de licence, application installée depuis une piste de
test Google Play : mensuel, annuel, essai, annulation, carte refusée, paiement en attente
(« carte de test lente »), renouvellement accéléré, résiliation, expiration, remboursement
(Console › Gestion des commandes), suspension, changement de formule, réinstallation,
restauration, autre compte Google, mode avion, retour depuis l'écran d'achat.
Le code gère chacun de ces cas (`docs/BILLING.md`), mais **aucun n'a été vérifié avec Google Play**.

## 66. Scientifique
✅ `HydroStatsTest` (module, QMNA, VCN, Gumbel, débits classés, années incomplètes, valeurs
incorrectes, seuils « Données insuffisantes »), `PercentilesTest`, `SeasonalIndexTest`,
`PiezoStatsTest`, `QualityTest`, `SeriesToolsTest`, `TrendEngineTest`, `AlertLogicTest`, `BulletinTest`.
❌ Comparaison systématique avec l'Hydroportail : non faite (accès non automatisable ici).

## 67. Android
| Point | État |
|---|---|
| targetSdk 37 (≥ 36 exigé), compileSdk 37, minSdk 26 | ✅ configuration |
| Bibliothèques natives (pages 16 Ko) | ✅ 8 .so AndroidX, tous alignés sur 16 Ko (0x4000) en 64 bits ; contrôle bloquant à chaque build release |
| Version release R8 + AAB | ✅ compilée en CI le 11/12/2026 (AAB 7,3 Mo, APK 3,2 Mo), **non signée** |
| Téléphone réel, Samsung, Android 16, mémoire limitée | 🧑 |

## 67 bis. Ajouts du 16/12/2026 (version Play Store finale)
| Point | État |
|---|---|
| Qualité, biologie et poissons : 1 an gratuit | ✅ `PremiumTest` |
| Premium annuel 4,99 € (prix affiché fourni par Google Play) | ✅ `PremiumScreenTest` (prix simulé) ; 🧑 à saisir dans la Play Console |
| Nous contacter (messagerie, adresse pré-remplie) | ✅ `ContactTest`, `AppStartTest` |
| Présentation au premier lancement | ✅ `OnboardingTest` |
| Demande d'avis Google Play (règle de fréquence) | ✅ `OnboardingTest.reviewIsAskedRarely` ; 🧑 la fenêtre n'apparaît qu'avec une version installée depuis Google Play |
| Stations amont / aval | ✅ `RiverNeighborsTest` (ordre, stations fermées, évolution 24 h) |
| Résumé du matin | ✅ `MorningSummaryTest` (texte, absence de mesure, heure) ; 🧑 réception réelle sur téléphone |
| Favoris : stockage unique, import des anciennes versions | ✅ `LegacyFavoritesTest`, `FavoritesMigrationTest` |
| Température : chronique complète (Premium) | 🧑 à vérifier sur une station ancienne (téléchargement année par année) |

## 68. Publication
| Point | État |
|---|---|
| versionName 1.0.0, versionCode 10000 | ✅ fichier `VERSION` |
| AAB signé avec la clé d'importation | 🧑 clé à créer par toi (`docs/SIGNING.md`) |
| Contrôle bundletool / pré-lancement Play | 🧑 rapport de pré-lancement automatique de la Play Console après envoi |
| Fiche, déclarations, Data safety | 🧑 textes prêts (`docs/PLAY_LISTING.md`, `docs/PLAY_DECLARATIONS.md`) |
| Mentions légales complètes | 🧑 champs « [À COMPLÉTER] » dans `app/src/main/assets/legal/` |
| Test fermé 12 testeurs × 14 jours | 🧑 (`docs/PLAY_CONSOLE_PROCEDURE.md`) |

**Conclusion :** le code compile, les tests automatiques passent et la release R8 + AAB se
construit. L'application **n'est pas publiée** et **aucun achat réel n'a été testé** : la V1.0 ne
peut être déclarée prête qu'après les points 🧑 ci-dessus.
