package fr.hydroscope.app.feature.premium

import fr.hydroscope.core.model.i18n.tr
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.hydroscope.app.premium.LimitPrompt
import fr.hydroscope.app.ui.LocalAppContainer

/**
 * Mention « favori inactif » (version gratuite au-delà de cinq favoris) : le favori est conservé et
 * consultable, mais ne compte pas dans le widget. Toucher la mention propose de gérer ses favoris.
 */
@Composable
fun InactiveFavoriteBadge(key: String, modifier: Modifier = Modifier) {
    val c = LocalAppContainer.current
    val active by remember { c.premium.activeFavorites }.collectAsStateWithLifecycle(initialValue = null)
    val set = active ?: return
    if (key in set) return
    Row(
        modifier.clickable { c.premium.prompt(LimitPrompt.FAVORITES) }.padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            tr(" Favori inactif (version gratuite) · conservé", " Inactive favourite (free version) · kept"),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
