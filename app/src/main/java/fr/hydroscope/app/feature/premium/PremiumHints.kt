package fr.hydroscope.app.feature.premium

import fr.hydroscope.core.model.i18n.tr
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.hydroscope.app.premium.LimitPrompt
import fr.hydroscope.app.ui.LocalAppContainer

/** Petit cadenas « Premium » discret à côté d'une fonction réservée (rien en Premium). */
@Composable
fun PremiumLabel(modifier: Modifier = Modifier) {
    val e by LocalAppContainer.current.premium.entitlement.collectAsStateWithLifecycle()
    if (e.premium) return
    Row(modifier.padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(14.dp))
        Text(" Premium", style = MaterialTheme.typography.labelSmall)
    }
}

/** Explication contextualisée d'une limite gratuite, avec un bouton de découverte non intrusif. */
@Composable
fun PremiumHint(text: String, prompt: LimitPrompt, modifier: Modifier = Modifier) {
    val c = LocalAppContainer.current
    val e by c.premium.entitlement.collectAsStateWithLifecycle()
    if (e.premium) return
    Row(modifier.padding(horizontal = 20.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        TextButton(onClick = { c.premium.prompt(prompt) }) { Text(tr("En savoir plus", "Learn more")) }
    }
}
