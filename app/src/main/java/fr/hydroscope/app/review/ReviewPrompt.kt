package fr.hydroscope.app.review

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.annotation.VisibleForTesting
import com.google.android.play.core.review.ReviewManagerFactory
import fr.hydroscope.app.BuildConfig
import java.time.Duration
import java.time.Instant

/**
 * Demande d'avis Google Play (fenêtre officielle « In-App Review »), proposée à un moment calme :
 * au retour à l'accueil après la consultation d'une fiche, une fois l'application utilisée
 * plusieurs fois sur plusieurs jours. Google Play décide seul d'afficher ou non la fenêtre
 * (quota), et ne dit jamais si un avis a été laissé : rien n'est enregistré à ce sujet.
 */
object ReviewPrompt {
    const val MIN_OPENS = 5
    val MIN_AGE: Duration = Duration.ofDays(3)
    val RETRY_AFTER: Duration = Duration.ofDays(120)

    private const val PREFS = "avis_google_play"
    private const val KEY_FIRST = "premiere_ouverture"
    private const val KEY_OPENS = "ouvertures"
    private const val KEY_ASKED = "derniere_demande"

    /** Les tests automatisés (Robolectric) n'ouvrent jamais la fenêtre de Google Play. */
    @VisibleForTesting
    var enabledOverride: Boolean? = null
    private val enabled: Boolean get() = enabledOverride ?: (Build.FINGERPRINT != "robolectric")

    /** Règle de décision, sans Android (testée). */
    fun shouldAsk(opens: Int, firstOpen: Instant?, lastAsked: Instant?, now: Instant): Boolean {
        if (opens < MIN_OPENS || firstOpen == null) return false
        if (Duration.between(firstOpen, now) < MIN_AGE) return false
        return lastAsked == null || Duration.between(lastAsked, now) >= RETRY_AFTER
    }

    /** Une ouverture de l'application (lancement, pas une simple rotation d'écran). */
    fun recordOpen(context: Context, now: Instant = Instant.now()) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        p.edit().apply {
            if (!p.contains(KEY_FIRST)) putLong(KEY_FIRST, now.epochSecond)
            putInt(KEY_OPENS, p.getInt(KEY_OPENS, 0) + 1)
        }.apply()
    }

    /** Propose l'avis si les conditions sont réunies ; sinon ne fait rien. */
    fun maybeAsk(activity: Activity, now: Instant = Instant.now()) {
        if (!enabled) return
        val p = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val first = p.getLong(KEY_FIRST, -1).takeIf { it > 0 }?.let(Instant::ofEpochSecond)
        val asked = p.getLong(KEY_ASKED, -1).takeIf { it > 0 }?.let(Instant::ofEpochSecond)
        if (!shouldAsk(p.getInt(KEY_OPENS, 0), first, asked, now)) return
        p.edit().putLong(KEY_ASKED, now.epochSecond).apply()
        runCatching {
            val manager = ReviewManagerFactory.create(activity)
            manager.requestReviewFlow().addOnCompleteListener { task ->
                if (task.isSuccessful && !activity.isFinishing) {
                    runCatching { manager.launchReviewFlow(activity, task.result) }
                }
            }
        }
    }

    /** Identifiant de la fiche Google Play (sans le suffixe des versions de test ou perso). */
    val storePackage: String
        get() = BuildConfig.APPLICATION_ID.removeSuffix(".debug").removeSuffix(".perso")

    /** Ouvre la fiche HydroScope dans Google Play (ou sur le web à défaut). */
    fun openStorePage(context: Context) {
        val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$storePackage"))
        val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$storePackage"))
        listOf(market, web).forEach { i ->
            if (context !is Activity) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                context.startActivity(i)
                return
            } catch (_: ActivityNotFoundException) {
            }
        }
    }
}
