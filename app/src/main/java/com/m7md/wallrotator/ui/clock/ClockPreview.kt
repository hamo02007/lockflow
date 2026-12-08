package com.m7md.wallrotator.ui.clock

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.Typeface as ComposeTypeface
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.m7md.wallrotator.R
import com.m7md.wallrotator.core.model.ClockFontStyle
import com.m7md.wallrotator.core.model.ClockSettings
import com.m7md.wallrotator.engine.ClockFontProvider
import com.m7md.wallrotator.engine.ClockRenderer
import com.m7md.wallrotator.engine.ClockRenderingEntryPoint
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** The renderer singleton the lock screen uses — the preview is pixel-identical. */
@Composable
fun rememberClockRendering(): ClockRenderingEntryPoint {
    val context = LocalContext.current.applicationContext
    return remember(context) {
        EntryPointAccessors.fromApplication(context, ClockRenderingEntryPoint::class.java)
    }
}

/** Font families for the chips, built off the main thread (fonts are copied on first use). */
@Composable
fun rememberClockFontFamilies(provider: ClockFontProvider): Map<ClockFontStyle, FontFamily> {
    val families by produceState(initialValue = emptyMap<ClockFontStyle, FontFamily>(), provider) {
        value = withContext(Dispatchers.IO) {
            provider.prewarm()
            ClockFontStyle.entries.associateWith { style ->
                FontFamily(ComposeTypeface(provider.typeface(style, style.defaultWeight, ClockFontProvider.DEFAULT_WIDTH_AXIS)))
            }
        }
    }
    return families
}

/** Wall-clock time that ticks per frame for a sweeping hand, otherwise once per second. */
@Composable
private fun rememberClockTime(continuous: Boolean): State<Long> =
    produceState(initialValue = System.currentTimeMillis(), continuous) {
        while (true) {
            if (continuous) {
                withFrameMillis { value = System.currentTimeMillis() }
            } else {
                val now = System.currentTimeMillis()
                delay(MILLIS_PER_SECOND - now % MILLIS_PER_SECOND + TICK_SLOP_MS)
                value = System.currentTimeMillis()
            }
        }
    }

/**
 * Live lock-screen preview. Time and spring progress are read inside drawBehind,
 * so ticking only re-runs the draw phase (no recomposition per frame).
 */
@Composable
fun ClockPreview(
    settings: ClockSettings,
    background: ClockPreviewBackground?,
    renderer: ClockRenderer,
    showNotifications: Boolean,
    modifier: Modifier = Modifier,
) {
    val time = rememberClockTime(continuous = settings.needsContinuousFrames)
    val progress = animateFloatAsState(
        targetValue = if (showNotifications && settings.reactToNotifications) 1f else 0f,
        animationSpec = spring(dampingRatio = PREVIEW_DAMPING, stiffness = Spring.StiffnessMediumLow),
        label = "notificationSpring",
    )
    val shape = RoundedCornerShape(28.dp)

    Box(
        modifier = modifier
            .clip(shape)
            .background(Color.Black),
    ) {
        if (background != null) {
            AsyncImage(
                model = background.file,
                contentDescription = stringResource(R.string.cd_preview_background),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    drawIntoCanvas { canvas ->
                        renderer.draw(
                            canvas = canvas.nativeCanvas,
                            width = size.width.toInt(),
                            height = size.height.toInt(),
                            settings = settings,
                            nowMillis = time.value,
                            notificationProgress = progress.value,
                            visibility = 1f,
                        )
                    }
                },
        )
        AnimatedVisibility(
            visible = showNotifications,
            enter = fadeIn() + slideInVertically { it / 3 },
            exit = fadeOut() + slideOutVertically { it / 3 },
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .padding(horizontal = 10.dp),
        ) {
            FakeNotifications(modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun FakeNotifications(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        repeat(FAKE_NOTIFICATION_COUNT) { index ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.85f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.preview_fake_notification, index + 1),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                )
            }
        }
    }
}

private const val MILLIS_PER_SECOND = 1_000L
private const val TICK_SLOP_MS = 10L
private const val PREVIEW_DAMPING = 0.6f
private const val FAKE_NOTIFICATION_COUNT = 2
