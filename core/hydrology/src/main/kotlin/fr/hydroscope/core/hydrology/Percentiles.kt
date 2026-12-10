package fr.hydroscope.core.hydrology

/** Outils de percentiles empiriques (documentés dans HYDROLOGICAL_METHODS.md). */
object Percentiles {

    /**
     * Rang percentile de [v] dans l'échantillon trié [sorted], en %, par la méthode du rang moyen :
     * P = 100 × (nombre de valeurs < v + 0,5 × nombre de valeurs = v) / n.
     * Les ex æquo (dont les débits nuls répétés) reçoivent ainsi tous le même rang moyen.
     */
    fun rank(sorted: DoubleArray, v: Double): Double {
        require(sorted.isNotEmpty()) { "échantillon vide" }
        val below = lowerBound(sorted, v)
        val equalEnd = upperBound(sorted, v)
        val equal = equalEnd - below
        return 100.0 * (below + 0.5 * equal) / sorted.size
    }

    /** Quantile empirique de type 7 (interpolation linéaire, défaut de R) ; p dans [0, 1]. */
    fun quantile(sorted: DoubleArray, p: Double): Double {
        require(sorted.isNotEmpty()) { "échantillon vide" }
        if (sorted.size == 1) return sorted[0]
        val h = (sorted.size - 1) * p.coerceIn(0.0, 1.0)
        val lo = h.toInt()
        val hi = minOf(lo + 1, sorted.size - 1)
        return sorted[lo] + (h - lo) * (sorted[hi] - sorted[lo])
    }

    fun median(sorted: DoubleArray): Double = quantile(sorted, 0.5)

    /** Premier indice i tel que sorted[i] >= v. */
    private fun lowerBound(a: DoubleArray, v: Double): Int {
        var lo = 0
        var hi = a.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (a[mid] < v) lo = mid + 1 else hi = mid
        }
        return lo
    }

    /** Premier indice i tel que sorted[i] > v. */
    private fun upperBound(a: DoubleArray, v: Double): Int {
        var lo = 0
        var hi = a.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (a[mid] <= v) lo = mid + 1 else hi = mid
        }
        return lo
    }
}
