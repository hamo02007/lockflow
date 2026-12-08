package com.m7md.wallrotator.ui.clock

import androidx.annotation.StringRes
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.m7md.wallrotator.R
import com.m7md.wallrotator.core.model.ClockFontStyle
import com.m7md.wallrotator.core.model.ClockLayout
import com.m7md.wallrotator.core.model.ClockSettings
import com.m7md.wallrotator.core.model.SecondHandMode
import com.m7md.wallrotator.engine.ClockRenderer
import com.m7md.wallrotator.ui.components.LabeledSlider
import com.m7md.wallrotator.ui.components.SectionCard
import com.m7md.wallrotator.ui.components.SwitchRow
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Palette offered for the clock (ARGB). */
private val CLOCK_COLORS: List<Int> = listOf(
    0xFFFFFFFF, 0xFFF5F5F0, 0xFFD4AF37, 0xFFFFDE00, 0xFFFF9F0A, 0xFFFF3B30,
    0xFFFF6FAE, 0xFFB18CFF, 0xFF4F8BFF, 0xFF00F0FF, 0xFF4ADE80, 0xFF0B0B0D,
).map { it.toInt() }

private data class ZoneOption(val zoneId: String, @StringRes val labelRes: Int)

private val SECONDARY_ZONES = listOf(
    ZoneOption("Asia/Riyadh", R.string.zone_mecca),
    ZoneOption("Asia/Dubai", R.string.zone_dubai),
    ZoneOption("Africa/Cairo", R.string.zone_cairo),
    ZoneOption("Europe/Istanbul", R.string.zone_istanbul),
    ZoneOption("Europe/London", R.string.zone_london),
    ZoneOption("Europe/Paris", R.string.zone_paris),
    ZoneOption("America/New_York", R.string.zone_new_york),
    ZoneOption("America/Los_Angeles", R.string.zone_los_angeles),
    ZoneOption("Asia/Tokyo", R.string.zone_tokyo),
)

@Composable
fun ClockRoute(
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
    viewModel: ClockViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val resources = LocalContext.current.resources
    val rendering = rememberClockRendering()
    val fontFamilies = rememberClockFontFamilies(rendering.clockFontProvider())

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is ClockEffect.Message -> snackbarHostState.showSnackbar(resources.getString(effect.messageRes))
            }
        }
    }

    ClockScreen(
        state = state,
        renderer = rendering.clockRenderer(),
        fontFamilies = fontFamilies,
        modifier = modifier,
        onEvent = viewModel::onEvent,
    )
}

@Composable
fun ClockScreen(
    state: ClockUiState,
    renderer: ClockRenderer,
    fontFamilies: Map<ClockFontStyle, FontFamily>,
    modifier: Modifier = Modifier,
    onEvent: (ClockEvent) -> Unit,
) {
    when (state) {
        ClockUiState.Loading -> Box(modifier = modifier, contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        is ClockUiState.Ready -> ClockContent(
            state = state,
            renderer = renderer,
            fontFamilies = fontFamilies,
            modifier = modifier,
            onEvent = onEvent,
        )
    }
}

@Composable
private fun ClockContent(
    state: ClockUiState.Ready,
    renderer: ClockRenderer,
    fontFamilies: Map<ClockFontStyle, FontFamily>,
    modifier: Modifier = Modifier,
    onEvent: (ClockEvent) -> Unit,
) {
    val configuration = LocalConfiguration.current
    val shortSide = min(configuration.screenWidthDp, configuration.screenHeightDp).toFloat()
    val longSide = max(configuration.screenWidthDp, configuration.screenHeightDp).toFloat()
    val screenRatio = if (longSide > 0f) shortSide / longSide else 9f / 19.5f
    val wide = configuration.screenWidthDp >= WIDE_LAYOUT_DP && configuration.screenWidthDp > configuration.screenHeightDp

    if (wide) {
        Row(modifier = modifier) {
            PreviewPanel(
                state = state,
                renderer = renderer,
                screenRatio = screenRatio,
                modifier = Modifier
                    .weight(0.42f)
                    .fillMaxHeight()
                    .padding(16.dp),
            )
            ClockControls(
                settings = state.settings,
                previewNotifications = state.previewNotifications,
                fontFamilies = fontFamilies,
                modifier = Modifier
                    .weight(0.58f)
                    .fillMaxHeight(),
                onEvent = onEvent,
            )
        }
    } else {
        Column(modifier = modifier) {
            PreviewPanel(
                state = state,
                renderer = renderer,
                screenRatio = screenRatio,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.42f)
                    .padding(top = 12.dp, bottom = 8.dp),
            )
            ClockControls(
                settings = state.settings,
                previewNotifications = state.previewNotifications,
                fontFamilies = fontFamilies,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.58f),
                onEvent = onEvent,
            )
        }
    }
}

@Composable
private fun PreviewPanel(
    state: ClockUiState.Ready,
    renderer: ClockRenderer,
    screenRatio: Float,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        ClockPreview(
            settings = state.settings,
            background = state.background,
            renderer = renderer,
            showNotifications = state.previewNotifications,
            modifier = Modifier
                .fillMaxHeight()
                .aspectRatio(screenRatio),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun ClockControls(
    settings: ClockSettings,
    previewNotifications: Boolean,
    fontFamilies: Map<ClockFontStyle, FontFamily>,
    modifier: Modifier = Modifier,
    onEvent: (ClockEvent) -> Unit,
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "preview_notifications", contentType = "switch") {
            SwitchRow(
                label = stringResource(R.string.preview_notifications),
                checked = previewNotifications,
                supportingText = stringResource(R.string.preview_notifications_hint),
                modifier = Modifier.fillMaxWidth(),
                onCheckedChange = { onEvent(ClockEvent.PreviewNotificationsChanged(it)) },
            )
        }

        item(key = "layout", contentType = "section") {
            SectionCard(title = stringResource(R.string.clock_layout_title), modifier = Modifier.fillMaxWidth()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    ClockLayout.entries.forEach { layout ->
                        FilterChip(
                            selected = settings.layout == layout,
                            onClick = { onEvent(ClockEvent.LayoutSelected(layout)) },
                            label = { Text(text = stringResource(layoutLabel(layout))) },
                        )
                    }
                }
                if (settings.layout == ClockLayout.DUAL) {
                    Text(
                        text = stringResource(R.string.clock_secondary_zone),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        SECONDARY_ZONES.forEach { zone ->
                            FilterChip(
                                selected = settings.secondaryZoneId == zone.zoneId,
                                onClick = { onEvent(ClockEvent.SecondaryZoneSelected(zone.zoneId)) },
                                label = { Text(text = stringResource(zone.labelRes)) },
                            )
                        }
                    }
                }
            }
        }

        item(key = "font", contentType = "section") {
            SectionCard(
                title = stringResource(R.string.clock_font_title),
                subtitle = stringResource(R.string.clock_font_hint),
                modifier = Modifier.fillMaxWidth(),
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    ClockFontStyle.entries.forEach { font ->
                        FilterChip(
                            selected = settings.font == font,
                            onClick = { onEvent(ClockEvent.FontSelected(font)) },
                            label = {
                                Text(
                                    text = stringResource(fontLabel(font)),
                                    fontFamily = fontFamilies[font],
                                )
                            },
                        )
                    }
                }
                val weightRange = settings.font.minWeight.toFloat()..settings.font.maxWeight.toFloat()
                LabeledSlider(
                    label = stringResource(R.string.clock_weight),
                    valueText = settings.weight.toString(),
                    value = settings.weight.toFloat(),
                    valueRange = weightRange,
                    enabled = settings.font.minWeight < settings.font.maxWeight,
                    modifier = Modifier.fillMaxWidth(),
                    onValueChange = { onEvent(ClockEvent.WeightChanged(it.roundToInt())) },
                )
                LabeledSlider(
                    label = stringResource(R.string.clock_stretch),
                    valueText = stringResource(R.string.percent_value, (settings.stretch * 100).roundToInt()),
                    value = settings.stretch,
                    valueRange = ClockSettings.STRETCH_MIN..ClockSettings.STRETCH_MAX,
                    modifier = Modifier.fillMaxWidth(),
                    onValueChange = { onEvent(ClockEvent.StretchChanged(it)) },
                )
            }
        }

        item(key = "size_color", contentType = "section") {
            SectionCard(title = stringResource(R.string.clock_look_title), modifier = Modifier.fillMaxWidth()) {
                LabeledSlider(
                    label = stringResource(R.string.clock_size),
                    valueText = stringResource(R.string.percent_value, (settings.sizeScale * 100).roundToInt()),
                    value = settings.sizeScale,
                    valueRange = ClockSettings.SIZE_MIN..ClockSettings.SIZE_MAX,
                    modifier = Modifier.fillMaxWidth(),
                    onValueChange = { onEvent(ClockEvent.SizeChanged(it)) },
                )
                LabeledSlider(
                    label = stringResource(R.string.clock_opacity),
                    valueText = stringResource(R.string.percent_value, (settings.alpha * 100).roundToInt()),
                    value = settings.alpha,
                    valueRange = ClockSettings.ALPHA_MIN..ClockSettings.ALPHA_MAX,
                    modifier = Modifier.fillMaxWidth(),
                    onValueChange = { onEvent(ClockEvent.AlphaChanged(it)) },
                )
                Text(
                    text = stringResource(R.string.clock_color),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CLOCK_COLORS.forEach { color ->
                        ColorSwatch(
                            color = color,
                            selected = settings.color == color,
                            modifier = Modifier.size(36.dp),
                            onClick = { onEvent(ClockEvent.ColorSelected(color)) },
                        )
                    }
                }
            }
        }

        item(key = "position", contentType = "section") {
            SectionCard(title = stringResource(R.string.clock_position_title), modifier = Modifier.fillMaxWidth()) {
                LabeledSlider(
                    label = stringResource(R.string.clock_position_x),
                    valueText = stringResource(R.string.percent_value, (settings.positionX * 100).roundToInt()),
                    value = settings.positionX,
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth(),
                    onValueChange = { onEvent(ClockEvent.PositionXChanged(it)) },
                )
                LabeledSlider(
                    label = stringResource(R.string.clock_position_y),
                    valueText = stringResource(R.string.percent_value, (settings.positionY * 100).roundToInt()),
                    value = settings.positionY,
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth(),
                    onValueChange = { onEvent(ClockEvent.PositionYChanged(it)) },
                )
            }
        }

        item(key = "seconds", contentType = "section") {
            SectionCard(title = stringResource(R.string.clock_time_title), modifier = Modifier.fillMaxWidth()) {
                SwitchRow(
                    label = stringResource(R.string.clock_show_seconds),
                    checked = settings.showSeconds,
                    modifier = Modifier.fillMaxWidth(),
                    onCheckedChange = { onEvent(ClockEvent.ShowSecondsChanged(it)) },
                )
                Text(
                    text = stringResource(R.string.clock_second_hand),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val handEnabled = settings.layout.isAnalog && settings.showSeconds
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = settings.secondHand == SecondHandMode.SWEEP,
                        onClick = { onEvent(ClockEvent.SecondHandSelected(SecondHandMode.SWEEP)) },
                        enabled = handEnabled,
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    ) { Text(text = stringResource(R.string.second_hand_sweep)) }
                    SegmentedButton(
                        selected = settings.secondHand == SecondHandMode.TICK,
                        onClick = { onEvent(ClockEvent.SecondHandSelected(SecondHandMode.TICK)) },
                        enabled = handEnabled,
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    ) { Text(text = stringResource(R.string.second_hand_tick)) }
                }
                if (!settings.layout.isAnalog) {
                    Text(
                        text = stringResource(R.string.second_hand_analog_only),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                SwitchRow(
                    label = stringResource(R.string.clock_show_date),
                    checked = settings.showDate,
                    modifier = Modifier.fillMaxWidth(),
                    onCheckedChange = { onEvent(ClockEvent.ShowDateChanged(it)) },
                )
                SwitchRow(
                    label = stringResource(R.string.clock_24h),
                    checked = settings.use24Hour,
                    modifier = Modifier.fillMaxWidth(),
                    onCheckedChange = { onEvent(ClockEvent.Use24HourChanged(it)) },
                )
            }
        }

        item(key = "notifications", contentType = "section") {
            SectionCard(title = stringResource(R.string.clock_notifications_title), modifier = Modifier.fillMaxWidth()) {
                SwitchRow(
                    label = stringResource(R.string.clock_react_notifications),
                    checked = settings.reactToNotifications,
                    supportingText = stringResource(R.string.clock_react_notifications_hint),
                    modifier = Modifier.fillMaxWidth(),
                    onCheckedChange = { onEvent(ClockEvent.ReactToNotificationsChanged(it)) },
                )
            }
        }

        item(key = "reset", contentType = "action") {
            OutlinedButton(
                onClick = { onEvent(ClockEvent.ResetRequested) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
            ) {
                Icon(imageVector = Icons.Filled.Refresh, contentDescription = null)
                Text(text = stringResource(R.string.clock_reset), modifier = Modifier.padding(start = 8.dp))
            }
        }
    }
}

@Composable
private fun ColorSwatch(
    color: Int,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val description = stringResource(R.string.cd_color_swatch)
    Surface(
        shape = CircleShape,
        color = Color(color),
        modifier = modifier
            .border(
                width = if (selected) 3.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                shape = CircleShape,
            )
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = description },
    ) {}
}

@StringRes
private fun layoutLabel(layout: ClockLayout): Int = when (layout) {
    ClockLayout.HORIZONTAL -> R.string.layout_horizontal
    ClockLayout.VERTICAL_STACKED -> R.string.layout_vertical
    ClockLayout.ANALOG_CLASSIC -> R.string.layout_analog_classic
    ClockLayout.ANALOG_MINIMAL -> R.string.layout_analog_minimal
    ClockLayout.DUAL -> R.string.layout_dual
}

@StringRes
private fun fontLabel(font: ClockFontStyle): Int = when (font) {
    ClockFontStyle.BOLD -> R.string.font_bold
    ClockFontStyle.LIGHT -> R.string.font_light
    ClockFontStyle.ROUNDED -> R.string.font_rounded
    ClockFontStyle.STENCIL -> R.string.font_stencil
    ClockFontStyle.SERIF -> R.string.font_serif
    ClockFontStyle.SERIF_HEAVY -> R.string.font_serif_heavy
    ClockFontStyle.SLAB -> R.string.font_slab
    ClockFontStyle.RAILS -> R.string.font_rails
}

private const val WIDE_LAYOUT_DP = 600
