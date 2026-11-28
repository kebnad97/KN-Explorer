package com.kn.explorer.ui.browser

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kn.explorer.R
import com.kn.explorer.data.SortBy
import com.kn.explorer.data.SortOrder
import com.kn.explorer.ui.theme.KnColors

fun SortBy.labelRes(): Int = when (this) {
    SortBy.NAME -> R.string.sort_name
    SortBy.SIZE -> R.string.sort_size
    SortBy.DATE -> R.string.sort_date
    SortBy.TYPE -> R.string.sort_type
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SortSheet(
    order: SortOrder,
    foldersFirst: Boolean,
    onOrder: (SortOrder) -> Unit,
    onFoldersFirst: (Boolean) -> Unit,
    onApplyToAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = KnColors.Sheet,
    ) {
        Column(Modifier.padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Outlined.Sort, null, tint = KnColors.Turquoise)
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.sort_by), style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(8.dp))
            SortBy.entries.forEach { by ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .clickable { onOrder(if (order.by == by) order else SortOrder.defaultFor(by)) }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(
                        selected = order.by == by,
                        onClick = null,
                        colors = RadioButtonDefaults.colors(selectedColor = KnColors.Turquoise),
                        modifier = Modifier.padding(12.dp),
                    )
                    Text(stringResource(by.labelRes()), style = MaterialTheme.typography.bodyMedium)
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DirectionPill(
                    Icons.Outlined.ArrowUpward, stringResource(R.string.sort_ascending),
                    selected = order.ascending, modifier = Modifier.weight(1f),
                ) { onOrder(order.copy(ascending = true)) }
                DirectionPill(
                    Icons.Outlined.ArrowDownward, stringResource(R.string.sort_descending),
                    selected = !order.ascending, modifier = Modifier.weight(1f),
                ) { onOrder(order.copy(ascending = false)) }
            }
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { onFoldersFirst(!foldersFirst) }
                    .padding(vertical = 8.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.folders_first), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Switch(
                    checked = foldersFirst,
                    onCheckedChange = onFoldersFirst,
                    colors = SwitchDefaults.colors(
                        checkedTrackColor = KnColors.Turquoise,
                        checkedThumbColor = KnColors.Background,
                        uncheckedTrackColor = KnColors.Track,
                        uncheckedThumbColor = KnColors.Muted,
                        uncheckedBorderColor = KnColors.Track,
                    ),
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.sort_folder_hint), style = MaterialTheme.typography.bodySmall, color = KnColors.Muted)
            Spacer(Modifier.height(12.dp))
            OutlinedButton(
                onClick = onApplyToAll,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(14.dp),
            ) { Text(stringResource(R.string.sort_apply_all), color = KnColors.Turquoise) }
        }
    }
}

@Composable
private fun DirectionPill(icon: ImageVector, label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) KnColors.TurquoiseDim else KnColors.CardHigh)
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = if (selected) KnColors.Turquoise else KnColors.Muted, modifier = Modifier.padding(end = 6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = if (selected) KnColors.Turquoise else KnColors.Muted)
    }
}
