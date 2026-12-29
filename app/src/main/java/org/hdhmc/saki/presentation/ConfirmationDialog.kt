package org.hdhmc.saki.presentation

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import org.hdhmc.saki.R
import org.hdhmc.saki.domain.model.CachedSong
import org.hdhmc.saki.domain.model.DownloadRemovalTarget

@Composable
internal fun DownloadRemovalDialog(
    target: DownloadRemovalTarget,
    downloads: Collection<CachedSong>,
    onRemove: (DownloadRemovalTarget) -> Unit,
    onDismiss: () -> Unit,
) {
    val song = downloads.firstOrNull(target::matches)
    if (song == null) {
        LaunchedEffect(target) { onDismiss() }
        return
    }
    ConfirmationDialog(
        actionLabel = R.string.settings_remove_download,
        message = stringResource(R.string.settings_confirm_remove_download, song.title),
        onConfirm = {
            onDismiss()
            onRemove(target)
        },
        onDismiss = onDismiss,
    )
}

@Composable
internal fun rememberBackupImport(onImport: (Uri) -> Unit): () -> Unit {
    var pending by rememberSaveable { mutableStateOf<Uri?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { pending = it }
    pending?.let { uri ->
        ConfirmationDialog(
            actionLabel = R.string.settings_import,
            message = stringResource(R.string.settings_confirm_import),
            onConfirm = {
                pending = null
                onImport(uri)
            },
            onDismiss = { pending = null },
        )
    }
    return { launcher.launch(arrayOf("application/json", "*/*")) }
}

@Composable
internal fun ConfirmationDialog(
    @StringRes actionLabel: Int,
    message: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(actionLabel)) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(actionLabel), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        },
    )
}
