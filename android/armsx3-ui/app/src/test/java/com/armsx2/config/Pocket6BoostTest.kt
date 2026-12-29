package com.armsx2.config

import com.armsx2.config.Pocket6Boost.Mode
import org.junit.Assert.assertEquals
import org.junit.Test

class Pocket6BoostTest {
    private val threshold = "Video@@Vulkan@@Early Submit Draw Threshold"
    private val other = mapOf("Video@@Write Color Buffers" to "true")

    @Test
    fun nothingRecordedIsDefault() {
        assertEquals(Mode.DEFAULT, Pocket6Boost.modeOf(emptyMap()))
        assertEquals(Mode.DEFAULT, Pocket6Boost.modeOf(other))
    }

    @Test
    fun everyModeReadsBackAsItself() {
        for (mode in listOf(Mode.DEFAULT, Mode.OFF, Mode.ON)) {
            assertEquals(mode, Pocket6Boost.modeOf(Pocket6Boost.edited(other, mode)))
        }
    }

    @Test
    fun otherEditsSurvive() {
        val on = Pocket6Boost.edited(other, Mode.ON)
        assertEquals("true", on["Video@@Write Color Buffers"])
        assertEquals(other, Pocket6Boost.edited(on, Mode.DEFAULT))
    }

    @Test
    fun handPickedValueIsCustom() {
        val on = Pocket6Boost.edited(emptyMap(), Mode.ON)
        assertEquals(Mode.CUSTOM, Pocket6Boost.modeOf(on + (threshold to "512")))
        assertEquals(Mode.CUSTOM, Pocket6Boost.modeOf(on - threshold))
    }
}
