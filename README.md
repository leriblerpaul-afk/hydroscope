# HydroScope

**Observer, comprendre, anticiper.**

HydroScope est une application Android de « météo des rivières » pour la France : débits et hauteurs
des cours d'eau, situation par rapport à la saison, tendances, vigilance crues et prévisions
officielles. Elle n'utilise que des données publiques officielles, sans compte utilisateur, sans
publicité et sans serveur payant.

> HydroScope n'est pas un service officiel d'alerte. Il ne remplace ni Vigicrues ni les consignes
> des autorités.

## État actuel (version 1.0.0, en préparation pour Google Play)

| Domaine | Contenu |
|---|---|
| Rivières | Référentiel national Hub'Eau, recherche, fiche station (direct, historique, statistiques, analyses), situation saisonnière, tendances |
| Crues | Vigilance Vigicrues (accueil, carte, bulletin), prévisions officielles, crues historiques |
| Nappes, sécheresse | Piézomètres (Hub'Eau), observations ONDE, restrictions VigiEau |
| Température, qualité | Hub'Eau Température, Naïades (DCE, SEQ-Eau, baignade), hydrobiologie, poissons |
| Carte nationale | Fonds IGN, couches thématiques, vigilance et cours d'eau |
| Suivi | Favoris en dossiers, alertes personnelles, widget, bulletin « Météo des rivières du jour » |
| Premium | Google Play Billing (voir [BILLING](docs/BILLING.md)) |

Détail dans le [journal des versions](CHANGELOG.md) et la [feuille de route](docs/ROADMAP.md).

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
lance les tests et produit les APK de test ; les API réelles sont vérifiées à la demande.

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
