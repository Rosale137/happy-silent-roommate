package io.github.rosale137.happysilentroommate

import io.github.rosale137.happysilentroommate.settings.MicValues
import io.github.rosale137.happysilentroommate.settings.Profile
import io.github.rosale137.happysilentroommate.settings.Settings
import org.junit.Assert.assertEquals
import org.junit.Test

class MicLimitsTest {

    /** Settings on an own profile "Home": the standard profile never changes. */
    private fun home(limitDb: Float = -35f, windowSeconds: Float = 4f): Settings {
        val s = Settings(limitDb = limitDb, windowSeconds = windowSeconds)
        return s.copy(profiles = listOf(Profile(1, "Home", s.profileValues)), activeProfileId = 1)
    }

    @Test
    fun eachMicrophoneKeepsItsOwnValues() {
        var s = home()
        s = s.withActiveMic("Bluetooth:Flip 6")
        // A microphone used for the first time starts with the values in use.
        assertEquals(MicValues(-35f, 4f), MicValues(s.limitDb, s.windowSeconds))
        s = s.copy(limitDb = -28f, windowSeconds = 2f)
        s = s.withActiveMic("Automatic")
        assertEquals(MicValues(-35f, 4f), MicValues(s.limitDb, s.windowSeconds))
        s = s.withActiveMic("Bluetooth:Flip 6")
        assertEquals(MicValues(-28f, 2f), MicValues(s.limitDb, s.windowSeconds))
        assertEquals(MicValues(-35f, 4f), s.valuesOf("Automatic"))
        assertEquals(null, s.valuesOf("Phone"))
    }

    @Test
    fun twoBluetoothDevicesAreKeptApart() {
        var s = home(limitDb = -30f).withActiveMic("Bluetooth:Flip 6").copy(limitDb = -20f)
        s = s.withActiveMic("Bluetooth:Jabra").copy(limitDb = -40f)
        assertEquals(-20f, s.valuesOf("Bluetooth:Flip 6")?.limitDb)
        assertEquals(-40f, s.valuesOf("Bluetooth:Jabra")?.limitDb)
    }

    @Test
    fun theSameMicrophoneChangesNothing() {
        val s = home(limitDb = -30f)
        assertEquals(s, s.withActiveMic(s.activeMic))
    }

    @Test
    fun theStandardProfileKeepsItsValuesOnEveryMicrophone() {
        val s = Settings().withActiveMic("Bluetooth:Flip 6")
        assertEquals("Bluetooth:Flip 6", s.activeMic)
        assertEquals(Settings().limitDb, s.limitDb)
        assertEquals(emptyMap<String, MicValues>(), s.micValues)
    }
}
