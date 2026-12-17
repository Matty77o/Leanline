package uk.matty77o.leanline.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoBackupValidationTest {
    private fun backup(app: String = "Leanline", format: Int = 1, includeFoods: Boolean = true): String {
        val foods = if (includeFoods) "[]" else "null"
        return """{"app":"$app","format":$format,"foods":$foods,
            "foodLog":[],"weights":[],"days":[],"exercises":[],"toilet":[],"drinks":[],
            "glucose":[],"recipes":[],"recipeItems":[]}"""
    }

    @Test fun acceptsCompleteLeanlineBackup() {
        assertTrue(AutoBackup.isRestorableBackupJson(backup()))
    }

    @Test fun rejectsWrongApplication() {
        assertFalse(AutoBackup.isRestorableBackupJson(backup(app = "Other")))
    }

    @Test fun rejectsUnsupportedFormat() {
        assertFalse(AutoBackup.isRestorableBackupJson(backup(format = Backup.FORMAT + 1)))
    }

    @Test fun rejectsMissingBackupCollections() {
        assertFalse(AutoBackup.isRestorableBackupJson(backup(includeFoods = false)))
    }

    @Test fun rejectsMalformedJson() {
        assertFalse(AutoBackup.isRestorableBackupJson("{not-json"))
    }
}
