package app.nekodrama

import org.junit.Assert.*
import org.junit.Test

class PlayerTest {
    @Test fun errorsTakePriorityOverBuffering() {
        assertEquals(Phase.Failed, phase(true, false, true, false))
        assertEquals(Phase.Loading, phase(false, false, true, false))
        assertEquals(Phase.Running, phase(false, false, false, true))
        assertEquals(Phase.Paused, phase(false, false, false, false))
    }

    @Test fun completionClearsProgressAndShowsReplay() {
        val end = phase(false, true, false, false)
        assertEquals(Phase.Finished, end)
        assertEquals(0L, checkpointPosition(end, 89000, 100000))
        assertFalse(canHide(end, true, false, false))
    }

    @Test fun errorsAndUnknownDurationDoNotOverwriteProgress() {
        assertNull(checkpointPosition(Phase.Failed, 0, 90000))
        assertNull(checkpointPosition(Phase.Loading, 0, -1))
        assertEquals(13000L, checkpointPosition(Phase.Paused, 13000, 90000))
    }

    @Test fun seekingRespectsBounds() {
        assertEquals(0L, skipTo(5000, 60000, -10))
        assertEquals(60000L, skipTo(55000, 60000, 15))
        assertEquals(20000L, skipTo(10000, 60000, 10))
    }

    @Test fun controlsStayWhileInteracting() {
        assertTrue(canHide(Phase.Running, false, false, false))
        assertFalse(canHide(Phase.Running, false, true, false))
        assertFalse(canHide(Phase.Running, false, false, true))
        assertFalse(canHide(Phase.Paused, false, false, false))
        assertFalse(canHide(Phase.Failed, true, false, false))
    }

    @Test fun settingsDefaultAndValidatePersistedValues() {
        assertEquals(10, interval(null))
        assertEquals(10, interval(-1))
        assertEquals(30, interval(30))
        assertEquals(100, captionScale(0))
        assertEquals(125, captionScale(125))
    }

    @Test fun automaticSelectionDoesNotDisableAudioOrVideo() {
        val auto: TrackChoice? = null
        assertFalse(auto.selectionDisablesTrack(false))
        assertTrue(auto.selectionDisablesTrack(true))
        assertFalse(TrackChoice(0, 2, "en", false).selectionDisablesTrack(true))
    }

    @Test fun englishPreferenceFollowsSwitch() {
        assertEquals("en", preferredCaption(true))
        assertNull(preferredCaption(false))
    }

    @Test fun fallbackAndLanguageLabels() {
        assertEquals("Track 2", trackLabel("und", null, "Track 2"))
        assertEquals("Director · en", trackLabel("en", "Director", "Track 1"))
    }

    @Test fun renderedRateUsesElapsedTimeAndIgnoresDecoderResets() {
        assertEquals(24, renderedRate(8, 38, 1250))
        assertNull(renderedRate(30, 2, 1000))
        assertNull(renderedRate(null, null, 1000))
    }

    @Test fun formattedClockHandlesHoursAndUnsetDuration() {
        assertEquals("1:01:02", clock(3662000))
        assertEquals("00:03", clock(3000))
        assertEquals("–:––", clock(-1))
    }

    @Test fun searchIncludesAllThreeDistinctSamples() {
        val results = Samples.titles(emptyList()).filterBy("", null)
        assertEquals(3, results.map { it.url }.distinct().size)
    }
}
