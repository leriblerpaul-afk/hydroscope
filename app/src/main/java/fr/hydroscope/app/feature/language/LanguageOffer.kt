package fr.hydroscope.app.feature.language

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import fr.hydroscope.core.model.i18n.AppLanguage

/**
 * Proposition faite une fois, après la mise à jour, aux utilisateurs dont le téléphone est dans une autre langue.
 * Les textes sont écrits dans la langue proposée (l'appli est encore en français à ce moment-là).
 */
private data class OfferText(val title: String, val body: String, val yes: String, val no: String)

private val texts: Map<AppLanguage, OfferText> = mapOf(
    AppLanguage.EN to OfferText(
        "Change language?",
        "HydroScope is now available in English. Would you like to switch? The app will restart.",
        "Use English", "Keep French",
    ),
    AppLanguage.DE to OfferText(
        "Sprache ändern?",
        "Ihr Telefon ist auf Deutsch eingestellt. Möchten Sie HydroScope auf Deutsch verwenden? Die App wird neu gestartet.",
        "Deutsch verwenden", "Französisch behalten",
    ),
    AppLanguage.ES to OfferText(
        "¿Cambiar de idioma?",
        "Su teléfono está configurado en español. ¿Desea usar HydroScope en español? La aplicación se reiniciará.",
        "Usar español", "Mantener francés",
    ),
    AppLanguage.IT to OfferText(
        "Cambiare lingua?",
        "Il telefono è impostato in italiano. Vuoi usare HydroScope in italiano? L'app verrà riavviata.",
        "Usa l'italiano", "Mantieni il francese",
    ),
    AppLanguage.PT to OfferText(
        "Mudar de idioma?",
        "O seu telefone está configurado em português. Pretende usar o HydroScope em português? A aplicação será reiniciada.",
        "Usar português", "Manter francês",
    ),
    AppLanguage.NL to OfferText(
        "Taal wijzigen?",
        "Uw telefoon staat in het Nederlands. Wilt u HydroScope in het Nederlands gebruiken? De app wordt opnieuw gestart.",
        "Nederlands gebruiken", "Frans behouden",
    ),
    AppLanguage.PL to OfferText(
        "Zmienić język?",
        "Twój telefon używa języka polskiego. Czy chcesz korzystać z HydroScope po polsku? Aplikacja uruchomi się ponownie.",
        "Przełącz na polski", "Zostaw francuski",
    ),
    AppLanguage.KO to OfferText(
        "언어를 변경할까요?",
        "휴대전화가 한국어로 설정되어 있습니다. HydroScope를 한국어로 사용하시겠습니까? 앱이 다시 시작됩니다.",
        "한국어로 변경", "프랑스어 유지",
    ),
    AppLanguage.JA to OfferText(
        "言語を変更しますか？",
        "お使いのスマートフォンは日本語に設定されています。HydroScope を日本語で使用しますか？アプリが再起動します。",
        "日本語にする", "フランス語のまま",
    ),
    AppLanguage.ZH to OfferText(
        "更改语言？",
        "您的手机语言为中文。要将 HydroScope 切换为简体中文吗？应用将重新启动。",
        "切换为中文", "保留法语",
    ),
    AppLanguage.AR to OfferText(
        "تغيير اللغة؟",
        "لغة هاتفك هي العربية. هل تريد استخدام HydroScope باللغة العربية؟ سيُعاد تشغيل التطبيق.",
        "استخدام العربية", "الإبقاء على الفرنسية",
    ),
)

@Composable
fun LanguageOfferDialog(lang: AppLanguage, onAccept: () -> Unit, onDecline: () -> Unit) {
    val t = texts[lang] ?: return
    AlertDialog(
        onDismissRequest = onDecline,
        title = { Text("${lang.flag}  ${t.title}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(t.body)
                Text(
                    "Votre téléphone est réglé dans une autre langue. La langue se change à tout moment dans Explorer › Réglages.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(onClick = onAccept) { Text(t.yes) } },
        dismissButton = { TextButton(onClick = onDecline) { Text(t.no) } },
    )
}
