package com.kn.explorer.ui.browser

import android.widget.Toast
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kn.explorer.R
import com.kn.explorer.data.UndoManager
import com.kn.explorer.ui.theme.KnColors
import com.kn.explorer.ui.theme.knCard
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** "3 items moved   UNDO": appears after a delete, move or rename and disappears after a few seconds. */
@Composable
fun UndoBar(modifier: Modifier = Modifier) {
    val item by UndoManager.current.collectAsStateWithLifecycle()
    val it = item ?: return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(it.id) {
        delay(UndoManager.SHOW_MS)
        UndoManager.dismiss(it.id)
    }
    Row(
        modifier.fillMaxWidth().knCard(radius = 16.dp, color = KnColors.Overlay).padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(it.message, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        TextButton(onClick = {
            UndoManager.dismiss(it.id)
            scope.launch {
                val ok = runCatching { it.undo() }.getOrDefault(false)
                Toast.makeText(context, if (ok) R.string.undo_done else R.string.undo_failed, Toast.LENGTH_SHORT).show()
            }
        }) { Text(stringResource(R.string.undo_action), color = KnColors.Turquoise) }
    }
}
