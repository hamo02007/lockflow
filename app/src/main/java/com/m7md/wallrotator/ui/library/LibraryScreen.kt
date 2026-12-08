package com.m7md.wallrotator.ui.library

import android.content.res.Resources
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.m7md.wallrotator.R
import com.m7md.wallrotator.core.model.ImportResult
import com.m7md.wallrotator.core.model.LibraryLimits
import com.m7md.wallrotator.core.model.RotationMode
import com.m7md.wallrotator.core.model.RotationSettings
import com.m7md.wallrotator.core.model.RotationTrigger
import com.m7md.wallrotator.ui.components.ScreenHeader
import com.m7md.wallrotator.ui.components.SectionCard
import com.m7md.wallrotator.ui.components.SwitchRow
import java.util.Date

private val PRESET_MINUTES = listOf(1, 5, 15, 30, 60)

@Composable
fun LibraryRoute(
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
    viewModel: LibraryViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val resources = LocalContext.current.resources

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            val message = when (effect) {
                is LibraryEffect.ImportFinished -> importMessage(resources, effect.result)
                is LibraryEffect.Message -> resources.getString(effect.messageRes)
            }
            snackbarHostState.showSnackbar(message)
        }
    }

    val remaining = (state as? LibraryUiState.Ready)?.remaining ?: LibraryLimits.MAX_ITEMS
    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = pickerLimit(remaining)),
    ) { uris -> viewModel.onEvent(LibraryEvent.MediaPicked(uris)) }

    LibraryScreen(
        state = state,
        modifier = modifier,
        onEvent = viewModel::onEvent,
        onAddClick = {
            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
        },
    )
}

@Composable
fun LibraryScreen(
    state: LibraryUiState,
    modifier: Modifier = Modifier,
    onEvent: (LibraryEvent) -> Unit,
    onAddClick: () -> Unit,
) {
    when (state) {
        LibraryUiState.Loading -> Box(modifier = modifier, contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        is LibraryUiState.Ready -> LibraryContent(
            state = state,
            modifier = modifier,
            onEvent = onEvent,
            onAddClick = onAddClick,
        )
    }
}

@Composable
private fun LibraryContent(
    state: LibraryUiState.Ready,
    modifier: Modifier = Modifier,
    onEvent: (LibraryEvent) -> Unit,
    onAddClick: () -> Unit,
) {
    Box(modifier = modifier) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 104.dp),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "header", span = { GridItemSpan(maxLineSpan) }, contentType = "header") {
                ScreenHeader(
                    title = stringResource(R.string.library_title),
                    subtitle = stringResource(R.string.library_subtitle),
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }
            item(key = "rotation", span = { GridItemSpan(maxLineSpan) }, contentType = "rotation") {
                RotationCard(
                    rotation = state.rotation,
                    nextRotationAt = state.nextRotationAt,
                    customIntervalText = state.customIntervalText,
                    modifier = Modifier.fillMaxWidth(),
                    onEvent = onEvent,
                )
            }
            item(key = "library_header", span = { GridItemSpan(maxLineSpan) }, contentType = "library_header") {
                LibraryHeader(
                    count = state.count,
                    isImporting = state.isImporting,
                    canAdd = state.remaining > 0,
                    modifier = Modifier.fillMaxWidth(),
                    onAddClick = onAddClick,
                    onClearClick = { onEvent(LibraryEvent.ClearRequested) },
                )
            }
            if (state.tiles.isEmpty()) {
                item(key = "empty", span = { GridItemSpan(maxLineSpan) }, contentType = "empty") {
                    EmptyLibrary(modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp))
                }
            }
            items(items = state.tiles, key = { it.id.raw }, contentType = { "tile" }) { tile ->
                WallpaperTile(
                    tile = tile,
                    isCurrent = tile.id == state.currentId,
                    modifier = Modifier
                        .aspectRatio(9f / 16f)
                        .animateItem(),
                    onClick = { onEvent(LibraryEvent.TileClicked(tile.id)) },
                )
            }
        }

        state.selectedTile?.let { tile ->
            TileActionsSheet(
                position = tile.position,
                isFirst = tile.position == 1,
                isLast = tile.position == state.count,
                onDismiss = { onEvent(LibraryEvent.SheetDismissed) },
                onShowNow = { onEvent(LibraryEvent.ShowNow(tile.id)) },
                onMoveEarlier = { onEvent(LibraryEvent.MoveEarlier(tile.id)) },
                onMoveLater = { onEvent(LibraryEvent.MoveLater(tile.id)) },
                onRemove = { onEvent(LibraryEvent.Remove(tile.id)) },
            )
        }

        if (state.showClearDialog) {
            AlertDialog(
                onDismissRequest = { onEvent(LibraryEvent.ClearDismissed) },
                title = { Text(text = stringResource(R.string.clear_dialog_title)) },
                text = { Text(text = stringResource(R.string.clear_dialog_body)) },
                confirmButton = {
                    TextButton(onClick = { onEvent(LibraryEvent.ClearConfirmed) }) {
                        Text(text = stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { onEvent(LibraryEvent.ClearDismissed) }) {
                        Text(text = stringResource(R.string.action_cancel))
                    }
                },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun RotationCard(
    rotation: RotationSettings,
    nextRotationAt: Long,
    customIntervalText: String,
    modifier: Modifier = Modifier,
    onEvent: (LibraryEvent) -> Unit,
) {
    val context = LocalContext.current
    val trigger = rotation.trigger
    val nextText = remember(nextRotationAt) {
        if (nextRotationAt > 0L) DateFormat.getTimeFormat(context).format(Date(nextRotationAt)) else null
    }

    SectionCard(
        title = stringResource(R.string.rotation_title),
        subtitle = stringResource(R.string.rotation_subtitle),
        modifier = modifier,
    ) {
        SwitchRow(
            label = stringResource(R.string.rotation_enabled),
            checked = rotation.enabled,
            modifier = Modifier.fillMaxWidth(),
            supportingText = when {
                !rotation.enabled -> null
                trigger == RotationTrigger.OnScreenOn -> stringResource(R.string.rotation_status_screen_on)
                nextText != null -> stringResource(R.string.rotation_next_at, nextText)
                else -> null
            },
            onCheckedChange = { onEvent(LibraryEvent.RotationToggled(it)) },
        )

        Text(
            text = stringResource(R.string.rotation_every),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            PRESET_MINUTES.forEach { minutes ->
                FilterChip(
                    selected = trigger is RotationTrigger.Every && trigger.minutes == minutes,
                    onClick = { onEvent(LibraryEvent.IntervalSelected(minutes)) },
                    label = { Text(text = intervalLabel(minutes)) },
                )
            }
            if (trigger is RotationTrigger.Every && trigger.minutes !in PRESET_MINUTES) {
                FilterChip(
                    selected = true,
                    onClick = {},
                    label = { Text(text = stringResource(R.string.interval_custom_selected, trigger.minutes)) },
                )
            }
            FilterChip(
                selected = trigger == RotationTrigger.OnScreenOn,
                onClick = { onEvent(LibraryEvent.ScreenOnSelected) },
                label = { Text(text = stringResource(R.string.trigger_screen_on)) },
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = customIntervalText,
                onValueChange = { onEvent(LibraryEvent.CustomIntervalChanged(it)) },
                label = { Text(text = stringResource(R.string.interval_custom_label)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onEvent(LibraryEvent.CustomIntervalSubmitted) }),
                modifier = Modifier.weight(1f),
            )
            FilledTonalButton(
                onClick = { onEvent(LibraryEvent.CustomIntervalSubmitted) },
                enabled = customIntervalText.isNotEmpty(),
            ) {
                Text(text = stringResource(R.string.action_apply))
            }
        }

        Text(
            text = stringResource(R.string.rotation_order),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = rotation.mode == RotationMode.SEQUENTIAL,
                onClick = { onEvent(LibraryEvent.ModeSelected(RotationMode.SEQUENTIAL)) },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
            ) { Text(text = stringResource(R.string.mode_sequential)) }
            SegmentedButton(
                selected = rotation.mode == RotationMode.SHUFFLE,
                onClick = { onEvent(LibraryEvent.ModeSelected(RotationMode.SHUFFLE)) },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
            ) { Text(text = stringResource(R.string.mode_shuffle)) }
        }
        Text(
            text = stringResource(
                if (rotation.mode == RotationMode.SHUFFLE) R.string.mode_shuffle_hint else R.string.mode_sequential_hint,
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (trigger is RotationTrigger.Every && trigger.minutes < RotationTrigger.Every.WORK_MANAGER_THRESHOLD) {
            Text(
                text = stringResource(R.string.rotation_short_interval_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.tertiary,
            )
        }

        OutlinedButton(
            onClick = { onEvent(LibraryEvent.RotateNow) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(imageVector = Icons.Filled.Refresh, contentDescription = null)
            Text(text = stringResource(R.string.rotate_now), modifier = Modifier.padding(start = 8.dp))
        }
    }
}

@Composable
private fun LibraryHeader(
    count: Int,
    isImporting: Boolean,
    canAdd: Boolean,
    modifier: Modifier = Modifier,
    onAddClick: () -> Unit,
    onClearClick: () -> Unit,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.library_section_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.library_count, count, LibraryLimits.MAX_ITEMS),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (count < LibraryLimits.MIN_ITEMS) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                )
            }
            TextButton(onClick = onClearClick, enabled = count > 0 && !isImporting) {
                Icon(imageVector = Icons.Filled.Delete, contentDescription = null)
                Text(text = stringResource(R.string.action_clear_all), modifier = Modifier.padding(start = 4.dp))
            }
        }
        Button(
            onClick = onAddClick,
            enabled = canAdd && !isImporting,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(imageVector = Icons.Filled.Add, contentDescription = null)
            Text(text = stringResource(R.string.action_add_media), modifier = Modifier.padding(start = 8.dp))
        }
        if (isImporting) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        Text(
            text = stringResource(R.string.library_limits_hint, LibraryLimits.MIN_ITEMS, LibraryLimits.MAX_ITEMS),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun WallpaperTile(
    tile: WallpaperTileUi,
    isCurrent: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .border(
                border = if (isCurrent) {
                    BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                } else {
                    BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                },
                shape = shape,
            )
            .clickable(onClick = onClick),
    ) {
        AsyncImage(
            model = tile.file,
            contentDescription = stringResource(R.string.cd_wallpaper, tile.position),
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(6.dp),
        ) {
            Text(
                text = tile.position.toString(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            )
        }
        if (isCurrent) {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = stringResource(R.string.cd_current_wallpaper),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(20.dp),
            )
        }
        if (tile.isVideo) {
            Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = stringResource(R.string.cd_video),
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .size(22.dp),
            )
        }
    }
}

@Composable
private fun EmptyLibrary(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = stringResource(R.string.library_empty_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = stringResource(R.string.library_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TileActionsSheet(
    position: Int,
    isFirst: Boolean,
    isLast: Boolean,
    onDismiss: () -> Unit,
    onShowNow: () -> Unit,
    onMoveEarlier: () -> Unit,
    onMoveLater: () -> Unit,
    onRemove: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.sheet_title, position),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            TextButton(onClick = onShowNow, modifier = Modifier.fillMaxWidth()) {
                Text(text = stringResource(R.string.sheet_show_now))
            }
            TextButton(onClick = onMoveEarlier, enabled = !isFirst, modifier = Modifier.fillMaxWidth()) {
                Text(text = stringResource(R.string.sheet_move_earlier))
            }
            TextButton(onClick = onMoveLater, enabled = !isLast, modifier = Modifier.fillMaxWidth()) {
                Text(text = stringResource(R.string.sheet_move_later))
            }
            TextButton(onClick = onRemove, modifier = Modifier.fillMaxWidth()) {
                Text(text = stringResource(R.string.sheet_remove), color = MaterialTheme.colorScheme.error)
            }
            Box(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun intervalLabel(minutes: Int): String = when (minutes) {
    1 -> stringResource(R.string.interval_1)
    60 -> stringResource(R.string.interval_60)
    else -> stringResource(R.string.interval_minutes, minutes)
}

/** PickMultipleVisualMedia requires maxItems > 1. */
private fun pickerLimit(remaining: Int): Int = remaining.coerceIn(2, LibraryLimits.MAX_ITEMS)

private fun importMessage(resources: Resources, result: ImportResult): String {
    val parts = mutableListOf(resources.getString(R.string.import_added, result.added))
    if (result.skippedOverLimit > 0) parts += resources.getString(R.string.import_over_limit, result.skippedOverLimit)
    if (result.unsupported > 0) parts += resources.getString(R.string.import_unsupported, result.unsupported)
    if (result.tooLarge > 0) parts += resources.getString(R.string.import_too_large, result.tooLarge)
    if (result.failed > 0) parts += resources.getString(R.string.import_failed, result.failed)
    return parts.joinToString(separator = " • ")
}
