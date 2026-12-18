package fr.hydroscope.app

import fr.hydroscope.core.model.i18n.tr
import android.app.Activity
import android.content.Intent
import android.graphics.Typeface
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * Écran de rapport de plantage en vues Android classiques (sans Compose), pour rester
 * affichable même si le plantage venait de l'interface Compose.
 */
internal fun Activity.showCrashReport(report: String, onContinue: () -> Unit) {
    val pad = (16 * resources.displayMetrics.density).toInt()
    val root = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(pad, pad * 3, pad, pad * 2)
    }
    root.addView(TextView(this).apply {
        text = tr("HydroScope s'est fermé de façon inattendue", "HydroScope closed unexpectedly")
        textSize = 20f
        setTypeface(typeface, Typeface.BOLD)
    })
    root.addView(TextView(this).apply {
        text = tr("Le rapport technique ci-dessous est resté sur votre téléphone. Envoyez-le par e-mail (${fr.hydroscope.app.util.Contact.EMAIL}) pour aider à corriger le problème : rien n'est envoyé sans votre accord.", "The technical report below stayed on your phone. Send it by e-mail (${fr.hydroscope.app.util.Contact.EMAIL}) to help fix the problem: nothing is sent without your consent.")
        textSize = 15f
        setPadding(0, pad / 2, 0, pad / 2)
    })
    val scroll = ScrollView(this).apply {
        addView(TextView(this@showCrashReport).apply {
            text = report
            textSize = 11f
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
        })
    }
    root.addView(scroll, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
    val buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
    buttons.addView(Button(this).apply {
        text = tr("Envoyer le rapport", "Send the report")
        setOnClickListener {
            // Messagerie avec l'adresse de contact ; à défaut, partage classique du texte.
            val subject = tr("Rapport de plantage HydroScope", "HydroScope crash report")
            val mail = Intent(Intent.ACTION_SENDTO, fr.hydroscope.app.util.Contact.mailtoUri(subject, report)).apply {
                putExtra(Intent.EXTRA_EMAIL, arrayOf(fr.hydroscope.app.util.Contact.EMAIL))
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, report)
            }
            val sent = runCatching { startActivity(mail) }.isSuccess
            if (!sent) {
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_EMAIL, arrayOf(fr.hydroscope.app.util.Contact.EMAIL))
                    putExtra(Intent.EXTRA_SUBJECT, subject)
                    putExtra(Intent.EXTRA_TEXT, report)
                }
                runCatching { startActivity(Intent.createChooser(send, tr("Envoyer le rapport", "Send the report"))) }
            }
        }
    }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
    buttons.addView(Button(this).apply {
        text = tr("Continuer", "Continue")
        setOnClickListener { onContinue() }
    }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
    root.addView(buttons, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    setContentView(root)
}
