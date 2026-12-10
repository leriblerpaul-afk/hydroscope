# Maintenance, déploiement, nouvelles sources, abonnements

## Maintenance courante

- Chaque push sur `main` lance la CI : tests, APK debug (artefact `hydroscope-debug-apk`, 14 jours),
  lint, et le job `api-reelles` qui interroge Hub'Eau et Vigicrues pour détecter un changement de
  format. Lire ses constats dans le résumé du job.
- Dépendances : mettre à jour `gradle/libs.versions.toml`, pousser, vérifier la CI.
- Schéma Room : toute modification augmente la version de `HydroScopeDatabase` et exige une
  migration testée (les schémas sont exportés dans `core/database/schemas`).

## Déploiement

1. Mettre à jour `VERSION` (ex. `0.2.0`) et `CHANGELOG.md`.
2. Pousser sur `main`. Si les secrets de signature existent et que la version n'a pas de Release,
   la CI construit l'APK et l'AAB signés et crée une Release GitHub (pré-version).
3. Téléverser l'AAB dans la Play Console (piste de test interne d'abord).

Jamais de keystore, de mot de passe ou de clé API dans le dépôt (`.gitignore` les exclut).

## Ajouter une source de données

1. Vérifier la documentation officielle et la licence ; noter les champs réels dans DATA_SOURCES.md
   (aucun point d'accès supposé).
2. Créer un module Kotlin pur `data/<source>` : DTO fidèles aux champs, client sur `JsonHttp`,
   conversions d'unités explicites, valeurs absentes laissées absentes.
3. Tests sur jeux d'essai fictifs (`src/test/resources`, avec un LISEZMOI) + un test réel
   conditionné par `HYDROSCOPE_LIVE=1`.
4. Ajouter le fournisseur à `DataProvider` (identifiant stable) et `DataSources` (licence, mention).
5. Stockage Room si nécessaire (avec migration), dépôt dans `core/data`, écran dans `app`.

## Configuration des abonnements (phase 5, non commencée)

Prévu : produits d'abonnement dans la Play Console, Google Play Billing Library dans l'application,
vérification des achats côté serveur (identifiants de service Google jamais dans l'APK). Aucun
abonnement n'est activé automatiquement ; aucune fonction non opérationnelle n'est vendue.
