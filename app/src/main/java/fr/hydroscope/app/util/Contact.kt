package fr.hydroscope.app.util

import fr.hydroscope.core.model.i18n.tr
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import fr.hydroscope.app.BuildConfig

/**
 * Contact de l'éditeur (retours, questions, problèmes). L'adresse est publique : elle figure aussi
 * dans la fiche Google Play et les mentions légales.
 */
object Contact {
    const val EMAIL = "hydroscopedebitsrivieres@gmail.com"

    /** Informations techniques ajoutées en bas du message (visibles et modifiables avant l'envoi). */
    fun technicalFooter(): String =
        "\n\n---\nHydroScope ${BuildConfig.VERSION_NAME} · Android ${Build.VERSION.RELEASE} · ${Build.MANUFACTURER} ${Build.MODEL}"

    /** Adresse `mailto:` complète (destinataire, objet, texte), comprise par toutes les messageries. */
    fun mailtoUri(subject: String, body: String): Uri =
        Uri.parse("mailto:$EMAIL?subject=${Uri.encode(subject)}&body=${Uri.encode(body)}")

    /**
     * Ouvre la messagerie du téléphone avec un message prêt à écrire. Rien n'est envoyé sans que
     * l'utilisateur appuie sur « Envoyer » dans sa messagerie. Sans application de messagerie,
     * l'adresse est copiée dans le presse-papiers.
     */
    fun openMail(context: Context, subject: String = tr("HydroScope : mon retour", "HydroScope: my feedback"), body: String = technicalFooter()) {
        val intent = Intent(Intent.ACTION_SENDTO, mailtoUri(subject, body)).apply {
            putExtra(Intent.EXTRA_EMAIL, arrayOf(EMAIL))
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
            if (context !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            copyAddress(context)
        } catch (_: SecurityException) {
            copyAddress(context)
        }
    }

    /** Copie l'adresse et le signale (téléphone sans messagerie). */
    fun copyAddress(context: Context) {
        runCatching {
            val cm = context.getSystemService(ClipboardManager::class.java)
            cm?.setPrimaryClip(ClipData.newPlainText("Adresse de contact HydroScope", EMAIL))
        }
        Toast.makeText(context, tr("Aucune messagerie trouvée : adresse {0} copiée", "No e-mail app found: address {0} copied", EMAIL), Toast.LENGTH_LONG).show()
    }
}
