package ripper.domain

import kotlin.math.abs
import kotlin.math.roundToInt

sealed interface EpisodeOrder {
    /** Confirmed by a "Play all" title on the disc. */
    data class Secured(
        val evidence: String,
        val episodes: List<DiscTitle>,
        val extras: List<DiscTitle>,
    ) : EpisodeOrder

    data class Unsecured(
        val reason: Problem,
    ) : EpisodeOrder
}

/**
 * Derives the episode order from the "Play all" title. It never guesses:
 * any inconsistency leads to [EpisodeOrder.Unsecured].
 */
object EpisodeOrderResolver {
    private const val SUM_TOLERANCE_SEC = 60
    private val EPISODE_LENGTH_RANGE = 0.8..1.25

    private class Candidate(
        val name: String,
        val titleId: Int?,
        val segments: List<Int>,
        val durationSec: Double,
    )

    private class Part(
        val positions: List<Int>,
        val length: Int,
        val title: DiscTitle,
    )

    private class Undetermined(
        val problem: Problem,
    ) : Exception()

    fun resolve(
        titles: List<DiscTitle>,
        disc: DiscPlaylists = DiscPlaylists(),
    ): EpisodeOrder =
        try {
            secured(titles, disc)
        } catch (e: Undetermined) {
            EpisodeOrder.Unsecured(e.problem)
        }

    private fun secured(
        titles: List<DiscTitle>,
        disc: DiscPlaylists,
    ): EpisodeOrder.Secured {
        val segments = titles.associate { it.id to it.segments.orEmpty().filterNot(disc.bumpers::contains) }
        val candidates =
            titles.map { Candidate(it.playlist, it.id, segments.getValue(it.id), it.durationSec.toDouble()) } +
                disc.playlists.map { Candidate(it.name, null, it.segments, it.durationSec) }

        val matches =
            candidates
                .map { it to partsOf(it, titles, segments) }
                .filter { [_, parts] -> parts.size >= 2 }
        if (matches.isEmpty()) {
            throw Undetermined(Problem.NoPlayAll)
        }

        val most = matches.maxOf { it.second.size }
        val best = matches.filter { it.second.size == most }.map { [candidate, parts] -> candidate to orderedEpisodes(candidate, parts) }
        if (best.distinctBy { [_, episodes] -> episodes.map(DiscTitle::id) }.size > 1) {
            throw Undetermined(Problem.ContradictingPlaylists)
        }

        val [evidence, episodes] = best.first()
        val playAllIds = best.mapNotNull { it.first.titleId }.toSet()
        val extras = titles.filter { it.id !in playAllIds && it !in episodes }
        checkNoEpisodeLeftOut(episodes, extras)
        return EpisodeOrder.Secured(evidence.name, episodes, extras)
    }

    private fun partsOf(
        big: Candidate,
        titles: List<DiscTitle>,
        segments: Map<Int, List<Int>>,
    ): List<Part> =
        titles.mapNotNull { title ->
            val own = segments.getValue(title.id)
            if (title.id == big.titleId || own.isEmpty() || own.size >= big.segments.size) return@mapNotNull null
            val positions = (0..big.segments.size - own.size).filter { big.segments.subList(it, it + own.size) == own }
            if (positions.isEmpty()) null else Part(positions, own.size, title)
        }

    private fun orderedEpisodes(
        big: Candidate,
        parts: List<Part>,
    ): List<DiscTitle> {
        if (parts.any { it.positions.size != 1 }) {
            throw Undetermined(Problem.EpisodeRepeated)
        }
        val sorted = parts.sortedBy { it.positions.single() }
        if (sorted.zipWithNext().any { [a, b] -> a.positions.single() + a.length > b.positions.single() }) {
            throw Undetermined(Problem.TitlesOverlap)
        }
        val difference = big.durationSec - sorted.sumOf { it.title.durationSec }
        if (abs(difference) > SUM_TOLERANCE_SEC) {
            throw Undetermined(Problem.LengthMismatch(difference.roundToInt()))
        }
        return sorted.map(Part::title)
    }

    private fun checkNoEpisodeLeftOut(
        episodes: List<DiscTitle>,
        extras: List<DiscTitle>,
    ) {
        val typical = episodes.map(DiscTitle::durationSec).sorted()[episodes.size / 2]
        val suspicious = extras.count { it.durationSec.toDouble() / typical in EPISODE_LENGTH_RANGE }
        if (suspicious > 0) {
            throw Undetermined(Problem.EpisodesLeftOut(suspicious))
        }
    }
}
