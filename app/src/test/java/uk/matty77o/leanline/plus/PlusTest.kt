package uk.matty77o.leanline.plus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class PlusTest {
    @Test fun testsRunTheGithubVersion() = assertFalse(Store.isPlay)

    @Test fun codesIgnoreCaseSpacesAndDashes() {
        assertEquals("LEANABCD1234EFGH5678", Plus.normalise(" lean-abcd 1234-efgh-5678 "))
        assertEquals(Plus.hash("LEAN-ABCD-1234-EFGH-5678"), Plus.hash("lean abcd1234 efgh5678"))
    }

    @Test fun wrongCodesFail() {
        listOf("", "LEAN", "LEAN-AAAA-AAAA-AAAA-AAAA", "password", "LEAN-ARN5-99GB-VGXK-MT8X").forEach { assertFalse(it, Plus.isValid(it)) }
    }

    @Test fun safetyIsNeverPlus() {
        val text = PlusFeature.entries.joinToString(" ") { it.label + " " + it.blurb }.lowercase()
        listOf("glucose", "hypo", "seizure", "insulin", "epilep", "eating disorder").forEach { assertFalse(it, text.contains(it)) }
    }
}

