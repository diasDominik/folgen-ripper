package ripper.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import ripper.domain.formatDuration
import ripper.presentation.Activity
import ripper.presentation.EpisodeStatus
import ripper.presentation.EpisodeUi
import ripper.presentation.UiState
import ripper.resources.*
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private const val BAND_INNER = 0.53f
private const val BAND_OUTER = 0.965f
private const val GAP_DEGREES = 1.6f
private const val MAX_NUMBERED = 26

/**
 * The disc as a table of contents: each section of the data ring is an episode, clockwise in playback
 * order and as long as its running time. While ripping, the laser fills it with violet.
 */
@Composable
fun DiscView(
    state: UiState,
    highlighted: String?,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val colors = palette
    val numberStyle = MaterialTheme.typography.titleLarge
    val shown = remember(state.episodes, state.orderSecured) { state.episodes.filter { state.orderSecured || it.selected } }

    Box(modifier.aspectRatio(1f), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            drawBody(colors)
            val arcs = arcsOf(shown)
            if (arcs.isEmpty()) drawBand(0f, 360f, colors.track)
            arcs.forEach { drawEpisode(it, highlighted = it.episode.key == highlighted, colors) }
            drawTracks(colors)
            drawSheen(colors)
            if (arcs.size <= MAX_NUMBERED) arcs.forEach { drawNumber(it, measurer, numberStyle, colors) }
        }
        if (state.activity is Activity.Working) SearchingLaser(Modifier.fillMaxSize())
        DiscLabel(state, shown)
    }
}

@Composable
private fun DiscLabel(
    state: UiState,
    shown: List<EpisodeUi>,
) {
    val activity = state.activity
    val [big, small] =
        when {
            activity is Activity.Ripping -> {
                "${(activity.progress * 100).roundToInt()} %" to
                    (
                        activity.minutesLeft?.let { stringResource(Res.string.disc_minutes_left, it) }
                            ?: stringResource(Res.string.disc_episode_of, activity.current, activity.count)
                    )
            }

            shown.isNotEmpty() -> {
                "${shown.size}" to
                    "${pluralStringResource(Res.plurals.episodes_unit, shown.size)}\n${formatDuration(shown.sumOf { it.durationSec })}"
            }

            else -> {
                return
            }
        }
    Column(Modifier.fillMaxWidth(0.46f), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(big, style = MaterialTheme.typography.displayMedium, color = palette.text, maxLines = 1)
        Text(small, style = MaterialTheme.typography.bodyMedium, color = palette.soft, textAlign = TextAlign.Center)
    }
}

@Composable
private fun SearchingLaser(modifier: Modifier) {
    val laser = palette.laser
    val angle by rememberInfiniteTransition().animateFloat(0f, 360f, infiniteRepeatable(tween(1800, easing = LinearEasing)))
    Canvas(modifier) {
        rotate(angle) {
            val trail = Brush.sweepGradient(0f to Color.Transparent, 0.72f to Color.Transparent, 1f to laser)
            val width = bandWidth()
            drawArc(trail, 260f, 100f, false, bandTopLeft(), bandSize(), style = Stroke(width))
        }
    }
}

private val DrawScope.radius get() = size.minDimension / 2

private fun DrawScope.bandWidth() = radius * (BAND_OUTER - BAND_INNER)

private fun DrawScope.bandRadius() = radius * (BAND_OUTER + BAND_INNER) / 2

private fun DrawScope.bandTopLeft() = center - Offset(bandRadius(), bandRadius())

private fun DrawScope.bandSize() = Size(bandRadius() * 2, bandRadius() * 2)

private fun DrawScope.drawBody(palette: Palette) {
    drawCircle(palette.well, radius)
    drawCircle(palette.episode.copy(alpha = 0.55f), radius - 0.75.dp.toPx(), style = Stroke(1.5.dp.toPx()))
    drawCircle(palette.track, radius * 0.475f, style = Stroke(1.dp.toPx())) // stacking ring
}

/** Angles run clockwise from 12 o'clock. */
private fun DrawScope.drawBand(
    from: Float,
    sweep: Float,
    color: Color,
) = drawArc(color, from - 90f, sweep, false, bandTopLeft(), bandSize(), style = Stroke(bandWidth()))

private class Arc(
    val episode: EpisodeUi,
    val start: Float,
    val share: Float,
    val gap: Float,
) {
    val from get() = start + gap / 2
    val sweep get() = (share - gap).coerceAtLeast(0.5f)
    val middle get() = start + share / 2
}

private fun arcsOf(episodes: List<EpisodeUi>): List<Arc> {
    val total = episodes.sumOf { it.durationSec }.coerceAtLeast(1).toFloat()
    val gap = if (episodes.size == 1) 0f else GAP_DEGREES
    var start = 0f
    return episodes.map { episode ->
        Arc(episode, start, episode.durationSec / total * 360f, gap).also { start += it.share }
    }
}

private fun DrawScope.drawEpisode(
    arc: Arc,
    highlighted: Boolean,
    palette: Palette,
) {
    val status = arc.episode.status
    val color =
        when {
            status == EpisodeStatus.Done -> palette.laser
            status is EpisodeStatus.Failed -> palette.error
            arc.episode.isPending -> palette.episode
            else -> palette.track
        }
    drawBand(arc.from, arc.sweep, color)
    if (status is EpisodeStatus.Ripping) drawBand(arc.from, arc.sweep * status.progress, palette.laser)
    if (highlighted) drawBand(arc.from, arc.sweep, Color.White.copy(alpha = 0.22f))
}

private fun DrawScope.drawNumber(
    arc: Arc,
    measurer: TextMeasurer,
    style: TextStyle,
    palette: Palette,
) {
    val number = arc.episode.number ?: return
    val status = arc.episode.status
    val isFilled =
        status == EpisodeStatus.Done || status is EpisodeStatus.Failed || (status is EpisodeStatus.Ripping && status.progress > 0.55f)
    val ink =
        if (isFilled) {
            palette.onLaser
        } else if (arc.episode.isPending) {
            palette.text
        } else {
            palette.soft
        }
    val layout = measurer.measure("$number", style.copy(color = ink))
    val radians = (arc.middle - 90f) * PI.toFloat() / 180f
    val middle = center + Offset(cos(radians), sin(radians)) * bandRadius()
    drawText(layout, topLeft = middle - Offset(layout.size.width / 2f, layout.size.height / 2f))
}

private operator fun Offset.times(factor: Float) = Offset(x * factor, y * factor)

/** Fine tracks on the data ring. */
private fun DrawScope.drawTracks(palette: Palette) {
    val lines = 9
    repeat(lines) { i ->
        val r = radius * (BAND_INNER + (BAND_OUTER - BAND_INNER) * (i + 1) / (lines + 1))
        drawCircle(palette.well.copy(alpha = 0.16f), r, style = Stroke(1.dp.toPx()))
    }
}

/** Two wedges of light, as every disc shows them. */
private fun DrawScope.drawSheen(palette: Palette) {
    val light = palette.sheen
    val none = Color.White.copy(alpha = 0f)
    val sheen =
        Brush.sweepGradient(
            0.04f to none,
            0.10f to light,
            0.17f to none,
            0.54f to none,
            0.60f to light,
            0.67f to none,
        )
    drawArc(sheen, 0f, 360f, false, bandTopLeft(), bandSize(), style = Stroke(bandWidth()))
}
