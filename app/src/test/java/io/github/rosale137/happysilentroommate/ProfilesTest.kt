package io.github.rosale137.happysilentroommate

import io.github.rosale137.happysilentroommate.schedule.QuietTime
import io.github.rosale137.happysilentroommate.settings.FlashMode
import io.github.rosale137.happysilentroommate.settings.Profile
import io.github.rosale137.happysilentroommate.settings.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfilesTest {

    private fun withHome(): Settings {
        val s = Settings(limitDb = -30f)
        return s.copy(profiles = listOf(Profile(1, "Home", s.profileValues)), activeProfileId = 1)
    }

    @Test
    fun switchingKeepsTheValuesOfTheProfileLeftBehind() {
        var s = withHome().copy(limitDb = -28f) // changed after the last save
        s = s.withNewProfile("Work", fromCurrent = false)
        assertEquals("Work", s.activeProfileName)
        assertEquals(Profile.STANDARD_VALUES.limitDb, s.limitDb)
        s = s.copy(limitDb = -45f, flashMode = FlashMode.Off).withProfile(1)
        assertEquals(-28f, s.limitDb)
        s = s.withProfile(2)
        assertEquals(-45f, s.limitDb)
        assertEquals(FlashMode.Off, s.flashMode)
    }

    @Test
    fun aCopyStartsWithTheCurrentValues() {
        val s = withHome().withNewProfile("Train", fromCurrent = true)
        assertEquals(-30f, s.limitDb)
        assertEquals(2, s.profiles.size)
    }

    @Test
    fun theStandardProfileStaysAsItIs() {
        val s = withHome().withProfile(Profile.STANDARD_ID)
        assertTrue(s.isStandard)
        assertEquals(Profile.STANDARD_VALUES, s.profileValues)
        assertEquals(s, s.withProfileReset())
        assertEquals(s, s.withoutProfile(Profile.STANDARD_ID))
        assertTrue(s.changesProfile(s.copy(limitDb = -20f)))
        assertFalse(s.changesProfile(s.copy(activeMic = "Phone")))
    }

    @Test
    fun deletingTheActiveProfileMovesOnAndFreesTheQuietTimes() {
        var s = withHome().withNewProfile("Work", fromCurrent = false)
        s = s.copy(quietTimes = listOf(QuietTime(1, 540, 1020, profileId = 2)), profileReturnId = 2)
        s = s.withoutProfile(2)
        assertEquals(1, s.activeProfileId)
        assertEquals(-30f, s.limitDb)
        assertNull(s.quietTimes.single().profileId)
        assertNull(s.profileReturnId)
    }

    @Test
    fun resetKeepsTheName() {
        val s = withHome().withProfileReset()
        assertEquals("Home", s.activeProfileName)
        assertEquals(Profile.STANDARD_VALUES, s.profileValues)
    }

    @Test
    fun atMostFiveOwnProfiles() {
        var s = withHome()
        repeat(10) { s = s.withNewProfile("P$it", fromCurrent = true) }
        assertEquals(Profile.MAX_OWN, s.profiles.size)
    }
}
