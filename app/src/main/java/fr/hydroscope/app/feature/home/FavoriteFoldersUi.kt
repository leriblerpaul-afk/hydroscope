package fr.hydroscope.app.feature.home

import fr.hydroscope.core.model.i18n.tr
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import fr.hydroscope.app.favorites.Folders

@Composable
internal fun FolderModeBar(byFolder: Boolean, onMode: (Boolean) -> Unit, onManage: () -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = !byFolder, onClick = { onMode(false) }, label = { Text(tr("Par cours d'eau", "By river")) })
            FilterChip(selected = byFolder, onClick = { onMode(true) }, label = { Text(tr("Par dossier", "By folder")) })
            TextButton(onClick = onManage) { Text(tr("Dossiers…", "Folders…")) }
        }
    }
}

/** Choix du dossier d'une station ; [onDone] (dossier choisi ou null, nom d'un nouveau dossier ou null). */
@Composable
internal fun MoveToFolderDialog(label: String, folders: Folders, current: String?, onDismiss: () -> Unit, onDone: (String?, String?) -> Unit) {
    var choice by rememberSaveable { mutableStateOf(current) }
    var newName by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Ranger « {0} »", "Move “{0}”", label)) },
        text = {
            Column {
                (listOf<String?>(null) + folders.names).forEach { n ->
                    Row(
                        Modifier.fillMaxWidth().clickable { choice = n; newName = "" },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = choice == n && newName.isBlank(), onClick = { choice = n; newName = "" })
                        Text(n ?: fr.hydroscope.core.model.i18n.tr("Sans dossier", "No folder"), style = MaterialTheme.typography.bodyLarge)
                    }
                }
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it.take(40) },
                    label = { Text(tr("Ou nouveau dossier", "Or new folder")) },
                    singleLine = true,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onDone(choice, newName.takeIf { it.isNotBlank() }) }) { Text(tr("Ranger", "Move")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Annuler", "Cancel")) } },
    )
}

@Composable
internal fun ManageFoldersDialog(folders: Folders, onDismiss: () -> Unit, onCreate: (String) -> Unit, onDelete: (String) -> Unit) {
    var newName by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Mes dossiers", "My folders")) },
        text = {
            Column {
                if (folders.names.isEmpty()) {
                    Text(tr("Aucun dossier pour l'instant (exemples : un bassin versant, un territoire, un projet).", "No folder yet (examples: a catchment, an area, a project)."), style = MaterialTheme.typography.bodyMedium)
                }
                folders.names.forEach { n ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val count = folders.assign.values.count { it == n }
                        Text("$n ($count)", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        IconButton(onClick = { onDelete(n) }) { Icon(Icons.Outlined.Delete, contentDescription = tr("Supprimer le dossier {0} (les stations restent en favoris)", "Delete folder {0} (stations stay in favourites)", n)) }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it.take(40) },
                        label = { Text(tr("Nouveau dossier", "New folder")) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { onCreate(newName); newName = "" }, enabled = newName.isNotBlank()) { Text(tr("Créer", "Create")) }
                }
                Text(
                    tr("Supprimer un dossier ne retire pas ses stations des favoris.", "Deleting a folder does not remove its stations from favourites."),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("Fermer", "Close")) } },
    )
}
