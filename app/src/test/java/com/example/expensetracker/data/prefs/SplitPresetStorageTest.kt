package com.example.expensetracker.data.prefs

import com.example.expensetracker.domain.model.SplitPreset
import com.example.expensetracker.domain.model.SplitType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The stored (and backed-up) form of a split preset reads back exactly. */
class SplitPresetStorageTest {

    @Test
    fun roundTrip() {
        val preset = SplitPreset(id = "p1", name = "Flat 60/40", splitType = SplitType.PERCENT, personIds = listOf("me", "ravi"), values = mapOf("me" to "60", "ravi" to "40"))
        assertEquals(preset, AppSettings.StoredPreset.of(preset).toDomain())
    }

    @Test
    fun unknownSplitTypeFromANewerVersionIsSkipped() {
        assertNull(AppSettings.StoredPreset("p2", "X", "SOMETHING_NEW", listOf("me")).toDomain())
    }
}
