package ripper

import ripper.data.MakeMkvOutput
import ripper.domain.DiscPlaylists
import ripper.domain.DiscTitle
import ripper.domain.EpisodeOrder
import ripper.domain.EpisodeOrderResolver
import ripper.domain.Playlist
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

private const val EPISODE = 1446

class EpisodeOrderResolverTest {
    private fun title(
        id: Int,
        segments: String,
        duration: Int = EPISODE,
    ) = DiscTitle(id, duration, MakeMkvOutput.parseSegments(segments), segments, "$id.mpls", 0)

    private fun playlists(
        vararg segments: Int,
        bumpers: Set<Int> = emptySet(),
    ) = DiscPlaylists(listOf(Playlist("all.mpls", segments.toList(), segments.size * EPISODE.toDouble())), bumpers)

    private fun assertOrder(
        expected: List<Int>,
        titles: List<DiscTitle>,
        disc: DiscPlaylists = DiscPlaylists(),
    ) = assertEquals(expected, assertIs<EpisodeOrder.Secured>(EpisodeOrderResolver.resolve(titles, disc)).episodes.map { it.id })

    private fun assertUnsecured(
        titles: List<DiscTitle>,
        disc: DiscPlaylists = DiscPlaylists(),
    ) {
        assertIs<EpisodeOrder.Unsecured>(EpisodeOrderResolver.resolve(titles, disc))
    }

    @Test fun `scrambled titles follow play all`() =
        assertOrder(
            listOf(3, 4, 1, 0),
            listOf(title(0, "7"), title(1, "5"), title(2, "2,4-5,7", 4 * EPISODE), title(3, "2"), title(4, "4")),
        )

    @Test fun `segment numbers need not ascend`() =
        assertOrder(listOf(3, 0, 1), listOf(title(0, "1"), title(1, "2"), title(2, "3,1,2", 3 * EPISODE), title(3, "3")))

    @Test fun `segments are compared as numbers`() =
        assertOrder(listOf(1, 0), listOf(title(0, "10"), title(1, "9"), title(2, "9,10", 2 * EPISODE)))

    @Test fun `several segments per episode and an extra`() =
        assertOrder(listOf(1, 0), listOf(title(0, "3,4"), title(1, "1,2"), title(2, "1-4", 2 * EPISODE), title(3, "99", 900)))

    @Test fun `play all split up by MakeMKV is read from the disc`() =
        assertOrder(listOf(1, 0), listOf(title(0, "2"), title(1, "8,1,8")), playlists(1, 2, bumpers = setOf(8)))

    @Test fun `missing episode is not secured`() =
        assertUnsecured(listOf(title(0, "7"), title(1, "5"), title(2, "2,4,5,7", 4 * EPISODE), title(3, "2")))

    @Test fun `no play all is not secured`() = assertUnsecured(listOf(title(0, "7"), title(1, "5")))

    @Test fun `repeated episode is not secured`() = assertUnsecured(listOf(title(0, "7"), title(1, "5"), title(2, "5,7,5", 3 * EPISODE)))

    @Test fun `unknown segment format is not secured`() =
        assertUnsecured(
            listOf(title(0, "7"), title(1, "5"), title(2, "(5),7", 2 * EPISODE)),
        )

    @Test fun `contradicting playlists are not secured`() =
        assertUnsecured(listOf(title(0, "2"), title(1, "1"), title(2, "1,2", 2 * EPISODE)), playlists(2, 1))

    @Test fun `episode outside play all is not secured`() =
        assertUnsecured(listOf(title(0, "2"), title(1, "1"), title(2, "1,2", 2 * EPISODE), title(3, "3")))
}
