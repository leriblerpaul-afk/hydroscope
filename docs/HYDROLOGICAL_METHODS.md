# Méthodes hydrologiques

Tous les calculs sont dans `core/hydrology` (Kotlin pur, testés). Ce sont des **indicateurs
HydroScope**, jamais des vigilances ou des prévisions officielles.

## Situation saisonnière (`SeasonalIndex`)

Question : le débit actuel est-il bas, normal ou haut **pour la saison** ?

1. **Valeur actuelle** (`CurrentValues`) : moyenne pondérée dans le temps des mesures des dernières
   24 h si elles couvrent au moins 75 % de la fenêtre ; sinon dernière mesure instantanée, signalée
   comme comparaison approximative (une valeur instantanée n'est pas une moyenne journalière).
2. **Échantillon de référence** : débits moyens journaliers (`QmnJ`) des années **antérieures** à
   l'année en cours, dans une fenêtre de ±15 jours autour du même jour calendaire (le 29 février est
   ramené au 28). Une année n'est retenue que si au moins 80 % des 31 jours sont présents.
   Les valeurs qualifiées « incorrectes » (code 8) sont exclues.
3. **Minimum** : 10 années retenues ; sinon l'indicateur n'est pas affiché et la raison est donnée.
4. **Percentile** à rang moyen : P = 100 × (nombre de valeurs < x + 0,5 × nombre de valeurs = x) / n.
5. **Classes** : P < 5 très bas ; 5–20 bas ; 20–35 plutôt bas ; 35–65 proche de la normale ;
   65–80 plutôt haut ; 80–95 haut ; > 95 très haut.
6. **Robustesse** : faible (10–19 ans), moyenne (20–29 ans), élevée (30 ans et plus).

Le mode expert affiche percentile, médiane, quantiles (P5 … P95, interpolation de type 7),
minimum et maximum de la fenêtre, période de référence, part de données validées, méthode.

Limites : régime influencé (barrages, prélèvements), changements de station ou de courbe de tarage,
chroniques hétérogènes. L'indicateur décrit une position statistique, pas un risque.

## Tendances (`TrendEngine`)

Elles décrivent le **passé récent observé**, jamais l'avenir.

1. Série triée, doublons retirés, lissage par médiane glissante sur 3 points (élimine les pics isolés).
2. **Bruit** : médiane des écarts absolus entre mesures successives sur 24 h.
3. Variation sur 1 h, 6 h, 24 h et 7 jours (point le plus proche dans une tolérance de
   max(15 min, 10 % de l'horizon)). Horizon principal : 6 h, à défaut 1 h, à défaut 24 h.
4. **Seuils** (au moins 2 × bruit pour « stable », 4 × bruit pour « rapide ») :

| Horizon | Débit stable si \|Δ\| ≤ | Débit rapide si \|Δ\| ≥ | Hauteur stable si \|Δ\| ≤ | Hauteur rapide si \|Δ\| ≥ |
|---|---|---|---|---|
| 1 h | 2 % | 10 % | 1 cm | 10 cm |
| 6 h | 5 % | 30 % | 2 cm | 30 cm |
| 24 h | 10 % | 50 % | 5 cm | 50 cm |
| 7 j | 15 % | 100 % | 10 cm | 1 m |

   Pour le débit, le pourcentage s'applique à max(valeur de départ, plancher) avec
   plancher = max(0,01 m³/s, 5 % de la médiane de la série) : pas de pourcentage absurde à l'étiage.
5. **Dynamique** : comparaison des 3 dernières heures avec les 3 précédentes (accélération,
   ralentissement), pic des 72 dernières heures et décrue, durée de stabilité, début de la montée.

## Fraîcheur

Mesure récente ≤ 2 h ; de plus de 2 h ≤ 12 h ; ancienne ≤ 3 jours ; très ancienne au-delà.
Une mesure ancienne est signalée en rouge avec un avertissement.

## Graphiques

Les lacunes supérieures à max(4 × pas médian, 1 h) ne sont pas reliées. Les prévisions officielles
sont en pointillés avec leur fourchette ; les crues historiques peuvent être tracées comme repères.

## Statistiques de la station (`HydroStats`, mode expert)

Méthodes reprises de Débits Doubs-Loue, calculées par HydroScope sur les chroniques Hub'Eau :

- **Années complètes** : années civiles terminées avec au plus 10 % de jours manquants. Les valeurs
  de qualification « incorrecte » (code 8) sont exclues.
- **Module** : moyenne des débits moyens annuels (QmnJ).
- **Débits mensuels** : moyenne d'un mois si au moins 80 % de ses jours sont présents.
- **Étiages** : QMNA (plus faible débit mensuel de l'année, si au moins 10 mois) ajusté par une loi
  log-normale (Galton) → QMNA2 et QMNA5 ; VCN3 et VCN10 (minimum des moyennes glissantes sur 3 et
  10 jours consécutifs, les lacunes coupent la fenêtre) de période 2 et 5 ans.
- **Crues** : maxima annuels des débits journaliers (QJXA) et instantanés (QIXA, à partir de QIXnJ),
  ajustés par une loi de Gumbel (L-moments) ; périodes de retour 2, 5, 10, 20 et 50 ans avec
  intervalle de confiance à 95 %. Signalé « extrapolation » au-delà de deux fois la longueur de la chronique.
- **Débits classés** : valeurs dépassées 10, 25, 50, 75, 90 et 95 % du temps, courbe complète.
- **Situation du débit actuel** : part du temps où il est dépassé (toutes saisons, et ±15 jours
  autour de la date), rapport au module.
- **État hydrologique** (pastille) : « > crue biennale » si Q ≥ crue 2 ans (instantanée si publiée,
  sinon journalière) ; « sous QMNA5 » ; « hautes eaux » si dépassé moins de 10 % du temps ;
  « basses eaux » si dépassé plus de 75 % du temps ; sinon « normal ». Couleurs propres (rouge foncé,
  ambre, vert, bleu canard, violet), distinctes de la vigilance officielle, toujours avec le texte.
- Moins de 5 valeurs : aucune loi ajustée, la case affiche « — » (jamais 0).
- Ces valeurs peuvent différer légèrement des valeurs officielles de l'Hydroportail.
