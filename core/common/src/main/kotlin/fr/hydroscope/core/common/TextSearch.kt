package fr.hydroscope.core.common

import java.text.Normalizer
import java.util.Locale

/**
 * Normalisation pour la recherche : minuscules, sans accents ni ligatures, apostrophes et
 * tirets remplacés par des espaces. « L'Ognon à Montessaux » → « l ognon a montessaux ».
 */
object TextSearch {
    private val marks = Regex("\\p{Mn}+")
    private val separators = Regex("[\\s'’`´\\-_/.,;:()\\[\\]\"«»]+")

    fun normalize(s: String): String {
        val lower = s.lowercase(Locale.FRANCE)
            .replace("œ", "oe")
            .replace("æ", "ae")
            .replace("ß", "ss")
        val stripped = marks.replace(Normalizer.normalize(lower, Normalizer.Form.NFD), "")
        return separators.replace(stripped, " ").trim()
    }

    /** Mots de la requête, sans les articles et prépositions qui n'aident pas à discriminer. */
    fun tokens(query: String): List<String> =
        normalize(query).split(' ').filter { it.isNotBlank() && it !in stopWords }

    private val stopWords = setOf("l", "la", "le", "les", "d", "de", "du", "des", "a", "au", "aux", "en", "sur", "sous")

    /** Vrai si tous les mots de la requête apparaissent (en début de mot) dans le texte normalisé. */
    fun matches(normalizedText: String, queryTokens: List<String>): Boolean {
        if (queryTokens.isEmpty()) return false
        val words = normalizedText.split(' ')
        return queryTokens.all { t -> words.any { it.startsWith(t) } }
    }
}
