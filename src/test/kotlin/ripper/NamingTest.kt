package ripper

import ripper.data.parseMountPoint
import ripper.domain.EpisodeInfo
import ripper.domain.FileNamePattern
import ripper.domain.RipperException
import ripper.domain.SeriesGuess
import ripper.domain.guessSeries
import ripper.domain.seriesFromFiles
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class NamingTest {
    private fun name(
        pattern: String,
        info: EpisodeInfo,
    ) = FileNamePattern.parse(pattern).fileName(info)

    @Test fun `patterns build file names`() {
        val episode = EpisodeInfo("Sailor Moon", 4, 1)
        assertEquals("Sailor Moon.S04.E01.mkv", name("<name><.>S<0-9>.E<0-9>", episode))
        assertEquals("Sailor Moon - 4x01.mkv", name("<name> - <s>x<ee>", episode))
        assertEquals("Sailor Moon.E001.mkv", name("<name>.E<eee>", episode))
        assertEquals("Sailor Moon.S04E01.mkv", name("<name>.S<ss>E<ee>.<titel>", episode))
        assertEquals("Sailor Moon.S04E01.Wer - ich $1.mkv", name("<name>.S<ss>E<ee>.<titel>", episode.copy(title = "Wer: ich $1?")))
        assertEquals("Sailor Moon.S04E01.Who.mkv", name("<name>.S<ss>E<ee>.<Title>", episode.copy(title = "Who")))
    }

    @Test fun `bad patterns are rejected`() {
        listOf(
            "<name>.S<ss>",
            "<name><foo><ee>",
            "a:<ee>",
            "",
        ).forEach { assertFailsWith<RipperException>(it) { FileNamePattern.parse(it) } }
    }

    @Test fun `series and season come from the disc name`() {
        mapOf(
            "Sailor Moon R - Disc 1" to SeriesGuess("Sailor Moon R", null),
            "Sailor_Moon_Vol1_Disc1" to SeriesGuess("Sailor Moon", null),
            "Supernatural_S15_Disc_3" to SeriesGuess("Supernatural", 15),
            "House - Season 8 Disc 5" to SeriesGuess("House", 8),
            "RELIC HUNTER S2 D1" to SeriesGuess("RELIC HUNTER", 2),
            "Dragon Ball 1-1" to SeriesGuess("Dragon Ball", 1),
            "ROSEANNE_1_2" to SeriesGuess("ROSEANNE", 1),
            "" to SeriesGuess("", null),
        ).forEach { [disc, expected] -> assertEquals(expected, guessSeries(disc), disc) }
    }

    @Test fun `existing episodes are recognised`() {
        val files = listOf("RELIC HUNTER S02.E08.Römische Ferien.mkv", "RELIC HUNTER S02.E09.mkv", "RELIC HUNTER S03.E01.mkv")
        assertEquals(setOf(8, 9), FileNamePattern.parse("<name> S<ss>.E<ee>.<titel>").existingNumbers(files, "RELIC HUNTER", 2))
        assertEquals(setOf(5), FileNamePattern.parse("<name> - <s>x<ee>").existingNumbers(listOf("X - 1x05.mkv", "X - 2x06.mkv"), "X", 1))
        assertEquals(SeriesGuess("RELIC HUNTER", 2), seriesFromFiles(files))
    }

    @Test fun `mounted discs are found on mac and linux`() {
        assertEquals(
            "/Volumes/DRAGON BALL 1",
            parseMountPoint(listOf("/dev/disk4 on /Volumes/DRAGON BALL 1 (udf, local, read-only)"), "/dev/rdisk4"),
        )
        assertEquals("/run/media/x/DB 1", parseMountPoint(listOf("/dev/sr0 on /run/media/x/DB 1 type udf (ro,nosuid)"), "/dev/sr0"))
        assertEquals(null, parseMountPoint(listOf("/dev/sda1 on / type ext4 (rw)"), "/dev/sr0"))
    }
}
