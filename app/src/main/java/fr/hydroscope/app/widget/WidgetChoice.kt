package fr.hydroscope.app.widget

import android.content.Context

/**
 * Stations choisies pour le widget, dans l'ordre voulu. Liste vide = ordre automatique (toutes les
 * favorites, par cours d'eau de l'amont vers l'aval, puis les températures suivies).
 */
object WidgetChoice {
    private const val PREFS = "widget"
    private const val KEY = "choix"

    fun load(ctx: Context): List<String> =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null).orEmpty()
            .split('\n').filter { it.isNotBlank() }

    fun save(ctx: Context, keys: List<String>) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, keys.joinToString("\n")).apply()
    }

    /**
     * Applique le choix : seulement les éléments choisis, dans l'ordre choisi. Si aucun élément
     * choisi n'existe plus (favoris retirés), l'ordre automatique est rétabli plutôt qu'un widget vide.
     */
    fun <T> apply(items: List<T>, chosen: List<String>, key: (T) -> String): List<T> {
        if (chosen.isEmpty()) return items
        val rank = chosen.withIndex().associate { (i, k) -> k to i }
        val kept = items.filter { key(it) in rank }.sortedBy { rank.getValue(key(it)) }
        return kept.ifEmpty { items }
    }
}
