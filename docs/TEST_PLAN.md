# Plan de tests

## Automatisés (CI à chaque push)

| Module | Tests | Ce qui est vérifié |
|---|---|---|
| `core/common` | 7 | Formats français (décimales, espaces, signe moins), dates relatives, recherche sans accents |
| `core/hydrology` | 32 | Percentile à rang moyen, quantiles, fenêtres saisonnières (29 février, fin d'année, couverture 80 %, qualification 8 exclue, année en cours exclue), robustesse, tendances (stable, hausse rapide, bruit, débit quasi nul, pic et décrue), lacunes |
| `core/network` | 7 | Retries 429/5xx avec `Retry-After`, pas de retry sur 4xx, déduplication, 206 accepté, disjoncteur |
| `data/hubeau` | 5 + 2 réels | Pagination `next`, conversions l/s → m³/s et mm → m, valeurs nulles ignorées (jamais 0) |
| `data/vigicrues` | 5 + 2 réels | Analyse GeoJSON, niveaux inconnus ignorés, crues historiques à 0 → absentes |

Les jeux d'essai (`src/test/resources`) sont fictifs et uniquement utilisés par les tests.

## Contrôle des API réelles (job `api-reelles`)

Quelques requêtes réelles : nombre de stations du référentiel, station U263401001 (Loue à
Champagne-sur-Loue), site U2634010, mesures des dernières 48 h, QmnJ sur un an, vigilance nationale,
tronçons, station et prévisions Vigicrues. Les constats sont publiés en annotations du job.

## À ajouter

- Tests Room (migrations dès la version 2 du schéma).
- Captures d'écran Robolectric en CI (comme dans l'application de référence).
- Tests d'accessibilité (TalkBack, tailles de police 200 %).
- Recette manuelle sur téléphone : stations sans débit, stations fermées, outre-mer (fuseau),
  mode avion (cache), station de prévision en période de crue.
