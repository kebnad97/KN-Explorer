package com.kn.explorer.ui.lists

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.kn.explorer.R
import com.kn.explorer.data.FileItem
import com.kn.explorer.data.MediaQuery
import com.kn.explorer.ui.theme.KnColors
import kotlinx.coroutines.delay
import java.io.File

/** [folder] = null searches all storage; otherwise the user can choose "This folder". */
@Composable
fun SearchScreen(folder: String?, onBack: () -> Unit, onOpenFolder: (File) -> Unit) {
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    var inFolder by rememberSaveable { mutableStateOf(folder != null) }
    var results by remember { mutableStateOf<List<FileItem>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var reloadKey by remember { mutableIntStateOf(0) }
    val focus = remember { FocusRequester() }

    LaunchedEffect(Unit) { focus.requestFocus() }
    LaunchedEffect(query, inFolder, reloadKey) {
        if (query.isBlank()) { results = emptyList(); return@LaunchedEffect }
        delay(300) // wait until typing pauses
        searching = true
        results = MediaQuery.search(context, query, if (inFolder) folder else null)
        searching = false
    }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, null) }
            TextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.search_hint), color = KnColors.Muted) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Outlined.Close, null, tint = KnColors.Muted) }
                },
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = KnColors.Card,
                    unfocusedContainerColor = KnColors.Card,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    cursorColor = KnColors.Turquoise,
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.weight(1f).padding(end = 8.dp).focusRequester(focus),
            )
        }

        if (folder != null) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ScopeChip(stringResource(R.string.search_this_folder, File(folder).name), inFolder) { inFolder = true }
                ScopeChip(stringResource(R.string.search_all), !inFolder) { inFolder = false }
            }
        }
        if (searching) {
            LinearProgressIndicator(color = KnColors.Turquoise, trackColor = KnColors.Track, modifier = Modifier.fillMaxWidth().height(2.dp))
        }

        when {
            query.isBlank() -> Unit
            results.isEmpty() && !searching -> Column(
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.size(72.dp).background(KnColors.Card, RoundedCornerShape(22.dp)),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Outlined.SearchOff, null, tint = KnColors.Muted, modifier = Modifier.size(34.dp)) }
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.search_no_results), color = KnColors.Muted, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(48.dp))
            }
            else -> FlatFileList(
                items = results,
                grid = false,
                showPath = true,
                onOpenFolder = onOpenFolder,
                onChanged = { reloadKey++ },
            )
        }
    }
}

@Composable
private fun ScopeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        label,
        style = MaterialTheme.typography.labelMedium,
        color = if (selected) KnColors.Turquoise else KnColors.Muted,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) KnColors.TurquoiseDim else KnColors.Card)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}
