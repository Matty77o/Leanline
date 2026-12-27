package uk.matty77o.leanline.plus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class PlusTest {
    @Test fun githubBuildHasEverything() {
        assertFalse(Store.isPlay)
        assertFalse(Plus.adsOn())
    }

    @Test fun codesIgnoreCaseSpacesAndDashes() {
        assertEquals("LEANABCD1234EFGH5678", Plus.normalise(" lean-abcd 1234-efgh-5678 "))
        assertEquals(Plus.hash("LEAN-ABCD-1234-EFGH-5678"), Plus.hash("lean abcd1234 efgh5678"))
    }

    @Test fun wrongCodesFail() {
        listOf("", "LEAN", "LEAN-AAAA-AAAA-AAAA-AAAA", "password", "LEAN-ARN5-99GB-VGXK-MT8X").forEach { assertFalse(it, Plus.isValid(it)) }
    }

    @Test fun safetyIsNeverPlus() {
        val text = PlusFeature.entries.joinToString(" ") { it.label + " " + it.blurb }.lowercase()
        listOf("glucose", "hypo", "seizure", "insulin", "doctor", "log").forEach { assertFalse(it, text.contains(it)) }
    }
}
