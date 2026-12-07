package com.watchringer.core

import org.junit.Assert.assertEquals
import org.junit.Test

class WearStateTest {
    @Test
    fun wearStateHasThreeExpectedValues() {
        assertEquals(
            listOf(WearState.WORN, WearState.OFF_WRIST, WearState.UNKNOWN),
            WearState.entries
        )
    }

    @Test
    fun protocolVersionIsPositive() {
        assertEquals(1, ProtocolConstants.PROTOCOL_VERSION)
    }
}
