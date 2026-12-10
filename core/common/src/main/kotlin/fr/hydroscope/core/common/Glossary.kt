package fr.hydroscope.core.common

/** Définitions accessibles des termes techniques (affichées par simple pression). */
object Glossary {
    val terms: Map<String, String> = mapOf(
        "Débit" to "Volume d'eau qui passe en une seconde à l'endroit de la station, exprimé en mètres cubes par seconde (m³/s). 1 m³/s = 1 000 litres par seconde.",
        "Hauteur" to "Niveau de l'eau lu sur l'échelle de la station, en mètres, par rapport au zéro propre à cette échelle. Ce n'est ni une profondeur ni une altitude.",
        "Situation saisonnière" to "Indicateur HydroScope qui situe le débit actuel parmi les débits moyens journaliers observés les années précédentes à la même période (± 15 jours). Ce n'est pas une vigilance officielle.",
        "Percentile" to "Position d'une valeur dans un ensemble de valeurs passées. Un débit au percentile 80 est supérieur à 80 % des débits observés à cette période les années précédentes.",
        "Médiane saisonnière" to "Débit qui partage en deux moitiés égales les débits observés à cette période les années précédentes : la moitié était plus faible, l'autre moitié plus forte.",
        "Moyenne glissante sur 24 h" to "Moyenne des mesures des dernières 24 heures. Elle permet de comparer la situation actuelle aux débits moyens journaliers historiques.",
        "Vigilance crues" to "Niveau officiel publié par le réseau Vigicrues (vert, jaune, orange, rouge) pour chaque tronçon de cours d'eau surveillé. HydroScope le reproduit sans jamais le déduire d'un débit.",
        "Prévision officielle" to "Évolution attendue de la hauteur ou du débit, produite par un service de prévision des crues et publiée sur Vigicrues, avec une fourchette d'incertitude.",
        "Station" to "Point de mesure d'un cours d'eau, identifié par un code officiel unique.",
        "Site hydrométrique" to "Portion de cours d'eau sur laquelle les débits sont considérés comme comparables. Les débits journaliers historiques sont publiés à l'échelle du site.",
        "Donnée brute" to "Mesure transmise automatiquement, pas encore contrôlée par le producteur. Elle peut être corrigée ensuite.",
        "Donnée validée" to "Mesure contrôlée et validée par le producteur des données.",
        "Tendance" to "Évolution observée sur les dernières heures. Elle décrit le passé récent et ne constitue pas une prévision.",
    )
}
