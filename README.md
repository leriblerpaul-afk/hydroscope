# HydroScope

**Observer, comprendre, anticiper.**

HydroScope est une application Android de « météo des rivières » pour la France : débits et hauteurs
des cours d'eau, situation par rapport à la saison, tendances, vigilance crues et prévisions
officielles. Elle n'utilise que des données publiques officielles, sans compte utilisateur, sans
publicité et sans serveur payant.

> HydroScope n'est pas un service officiel d'alerte. Il ne remplace ni Vigicrues ni les consignes
> des autorités.

## État actuel (version 0.1.0, socle)

| Fonction | État |
|---|---|
| Référentiel national des stations Hub'Eau (synchronisé et mis en cache) | Fait, testé sur jeux d'essai ; à confirmer sur l'API réelle (job CI `api-reelles`) |
| Recherche (rivière, station, commune, département, code), insensible aux accents | Fait |
| Fiche station : valeur actuelle, fraîcheur, tendance, graphique 6 h → 30 j, historique journalier | Fait, compilé en CI, non testé sur téléphone |
| Situation saisonnière (percentile ±15 j, robustesse) | Fait, 15 tests unitaires |
| Tendances (1 h, 6 h, 24 h, 7 j ; accélération, pic, décrue) | Fait, 9 tests unitaires |
| Vigilance crues nationale (accueil) et prévisions Vigicrues (fiche) | Fait ; format réel à confirmer en CI |
| Favoris, mode grand public / expert, thème clair / sombre | Fait |
| Carte nationale | Non commencé (écran « en développement ») |
| Radar de pluie | Bloqué : nécessite un accès Météo-France conforme sans clé dans l'APK |
| Nappes, sécheresse, qualité, alertes, Premium | Non commencés (voir [ROADMAP](docs/ROADMAP.md)) |

## Construire

Prérequis : JDK 21, Android SDK (API 37). Le wrapper Gradle télécharge Gradle 9.6.0.

```bash
./gradlew :app:assembleDebug          # APK debug : app/build/outputs/apk/debug/
./gradlew test                        # tests unitaires
```

Sans SDK Android (ex. session cloud), seuls les modules Kotlin purs se construisent :

```bash
HYDROSCOPE_JVM_ONLY=1 ./gradlew :core:hydrology:test :data:hubeau:test
```

La CI GitHub Actions (`.github/workflows/android.yml`) est la référence : chaque push sur `main`
lance les tests, produit l'APK debug en artefact et vérifie les API réelles.

## Documentation

- [Architecture](docs/ARCHITECTURE.md)
- [Sources de données](docs/DATA_SOURCES.md)
- [Méthodes hydrologiques](docs/HYDROLOGICAL_METHODS.md)
- [Coûts](docs/COSTS.md)
- [Politique de confidentialité](docs/PRIVACY_POLICY.md)
- [Licences tierces](docs/THIRD_PARTY_LICENSES.md)
- [Plan de tests](docs/TEST_PLAN.md)
- [Checklist Play Store](docs/PLAY_STORE_CHECKLIST.md)
- [Feuille de route](docs/ROADMAP.md)
- [Maintenance, déploiement, ajout de sources](docs/MAINTENANCE.md)
- [Historique des versions](CHANGELOG.md)

## Indépendance

Projet indépendant de l'application « Débits Doubs-Loue », qui n'est ni modifiée ni remplacée.
Identifiant Android provisoire : `fr.hydroscope.app` (disponibilité sur Google Play à vérifier).
