package fr.hydroscope.app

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
        text = "HydroScope s'est fermé de façon inattendue"
        textSize = 20f
        setTypeface(typeface, Typeface.BOLD)
    })
    root.addView(TextView(this).apply {
        text = "Le rapport technique ci-dessous est resté sur votre téléphone. Envoyez-le par e-mail (${fr.hydroscope.app.util.Contact.EMAIL}) pour aider à corriger le problème : rien n'est envoyé sans votre accord."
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
        text = "Envoyer le rapport"
        setOnClickListener {
            // Messagerie avec l'adresse de contact ; à défaut, partage classique du texte.
            val subject = "Rapport de plantage HydroScope"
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
                runCatching { startActivity(Intent.createChooser(send, "Envoyer le rapport")) }
            }
        }
    }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
    buttons.addView(Button(this).apply {
        text = "Continuer"
        setOnClickListener { onContinue() }
    }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
    root.addView(buttons, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    setContentView(root)
}
