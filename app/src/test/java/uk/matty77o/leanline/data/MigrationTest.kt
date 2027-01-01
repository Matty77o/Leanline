package uk.matty77o.leanline.data

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Builds a database exactly as version 1 (the first release) created it, fills it, then opens it with the
 * current Room database. Room validates every table and index after migrating, so this fails if an update
 * would lose data or crash on start-up.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = MigrationTestApplication::class, sdk = [34])
class MigrationTest {
    private val v1 = listOf(
        "CREATE TABLE IF NOT EXISTS `profile` (`id` INTEGER NOT NULL, `sex` TEXT NOT NULL, `birthYear` INTEGER NOT NULL, `heightCm` REAL NOT NULL, `startWeightKg` REAL NOT NULL, `startEpochDay` INTEGER NOT NULL, `targetWeightKg` REAL NOT NULL, `activity` TEXT NOT NULL, `typicalSteps` INTEGER NOT NULL, `goalKgPerWeek` REAL NOT NULL, `weeklyExerciseKcal` REAL NOT NULL, `usesInsulin` INTEGER NOT NULL, `overrideKcal` REAL, `overrideProtein` REAL, `overrideFat` REAL, `overrideCarbs` REAL, `mealShares` TEXT NOT NULL, PRIMARY KEY(`id`))",
        "CREATE TABLE IF NOT EXISTS `food` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `brand` TEXT NOT NULL, `barcode` TEXT, `servingG` REAL, `servingLabel` TEXT, `packageSize` TEXT, `isLiquid` INTEGER NOT NULL, `kcal` REAL NOT NULL, `protein` REAL NOT NULL, `fat` REAL NOT NULL, `satFat` REAL NOT NULL, `carbs` REAL NOT NULL, `sugars` REAL NOT NULL, `fibre` REAL NOT NULL, `salt` REAL NOT NULL, `polyols` REAL NOT NULL, `source` TEXT NOT NULL, `reliability` TEXT NOT NULL, `ukConfirmed` INTEGER NOT NULL, `imageUrl` TEXT, `lastVerifiedEpochSec` INTEGER, `favourite` INTEGER NOT NULL, `lastUsed` INTEGER NOT NULL)",
        "CREATE INDEX IF NOT EXISTS `index_food_barcode` ON `food` (`barcode`)",
        "CREATE INDEX IF NOT EXISTS `index_food_lastUsed` ON `food` (`lastUsed`)",
        "CREATE TABLE IF NOT EXISTS `food_log` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `epochDay` INTEGER NOT NULL, `minuteOfDay` INTEGER NOT NULL, `meal` TEXT NOT NULL, `foodId` INTEGER, `name` TEXT NOT NULL, `grams` REAL NOT NULL, `kcal` REAL NOT NULL, `protein` REAL NOT NULL, `fat` REAL NOT NULL, `satFat` REAL NOT NULL, `carbs` REAL NOT NULL, `sugars` REAL NOT NULL, `fibre` REAL NOT NULL, `salt` REAL NOT NULL, `polyols` REAL NOT NULL)",
        "CREATE INDEX IF NOT EXISTS `index_food_log_epochDay` ON `food_log` (`epochDay`)",
        "CREATE TABLE IF NOT EXISTS `weight` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `epochDay` INTEGER NOT NULL, `minuteOfDay` INTEGER NOT NULL, `kg` REAL NOT NULL, `bodyFatPct` REAL, `source` TEXT NOT NULL)",
        "CREATE INDEX IF NOT EXISTS `index_weight_epochDay` ON `weight` (`epochDay`)",
        "CREATE TABLE IF NOT EXISTS `day` (`epochDay` INTEGER NOT NULL, `steps` INTEGER, `sleepHours` REAL, `waterMl` INTEGER NOT NULL, PRIMARY KEY(`epochDay`))",
        "CREATE TABLE IF NOT EXISTS `exercise` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `epochDay` INTEGER NOT NULL, `minuteOfDay` INTEGER NOT NULL, `type` TEXT NOT NULL, `intensity` TEXT NOT NULL, `minutes` REAL NOT NULL, `distanceKm` REAL, `avgHr` REAL, `claimedKcal` REAL, `useClaimed` INTEGER NOT NULL, `countedInSteps` INTEGER NOT NULL, `notes` TEXT NOT NULL, `source` TEXT NOT NULL)",
        "CREATE INDEX IF NOT EXISTS `index_exercise_epochDay` ON `exercise` (`epochDay`)"
    )

    @Test fun v1DataSurvivesUpgrade() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val file = ctx.getDatabasePath("migration-test.db"); file.parentFile?.mkdirs(); file.delete()
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            v1.forEach { db.execSQL(it) }
            db.execSQL("INSERT INTO profile (id, sex, birthYear, heightCm, startWeightKg, startEpochDay, targetWeightKg, activity, typicalSteps, goalKgPerWeek, weeklyExerciseKcal, usesInsulin, mealShares) VALUES (1, 'MALE', 1990, 175, 80, 19999, 70, 'LIGHT', 5000, 0.5, 0, 0, '0.25,0.35,0.30,0.10')")
            db.execSQL("INSERT INTO weight (epochDay, minuteOfDay, kg, bodyFatPct, source) VALUES (20000, 420, 77.4, NULL, 'Manual')")
            db.execSQL("INSERT INTO day (epochDay, steps, sleepHours, waterMl) VALUES (20000, 8000, 7.5, 500)")
            db.execSQL("INSERT INTO exercise (epochDay, minuteOfDay, type, intensity, minutes, distanceKm, avgHr, claimedKcal, useClaimed, countedInSteps, notes, source) VALUES (20000, 600, 'CYCLING', 'MODERATE', 30, NULL, NULL, NULL, 0, 0, '', 'Manual')")
            db.version = 1
        }
        val room = Room.databaseBuilder(ctx, LeanDb::class.java, file.absolutePath).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17, MIGRATION_17_18, MIGRATION_18_19, MIGRATION_19_20).allowMainThreadQueries().build()
        runBlocking {
            val d = room.dao()
            val migratedProfile = d.profileNow()!!
            assertEquals("", migratedProfile.activeDaysOfWeek)
            assertEquals(0.0, migratedProfile.activeDayBonusKcal, 1e-9)
            // v13: existing people keep weekly balancing (they had it); goals and health start empty.
            org.junit.Assert.assertTrue(migratedProfile.healthProfile().balanceOverspend)
            org.junit.Assert.assertTrue(migratedProfile.healthProfile().goals.isEmpty())
            // Changing the profile later never touches history.
            val before = d.allWeights().size to d.allExercises().size
            d.saveProfile(migratedProfile.copy(health = uk.matty77o.leanline.engine.HealthProfile(
                goals = setOf(uk.matty77o.leanline.engine.HealthProfile.Goal.BUILD_MUSCLE), diabetes = uk.matty77o.leanline.engine.HealthProfile.Diabetes.TYPE2).encode()))
            assertEquals(before, d.allWeights().size to d.allExercises().size)
            assertEquals(uk.matty77o.leanline.engine.HealthProfile.Diabetes.TYPE2, d.profileNow()!!.healthProfile().diabetes)
            d.insertStrength(StrengthEntity(epochDay = 20000, exercise = "Example squat", muscleGroup = "LEGS", sets = 3, reps = 8, weightKg = 40.0))
            assertEquals(1, d.strengthRange(20000, 20000).size)
            d.saveProfile(migratedProfile)
            val w = d.allWeights().single()
            assertEquals(77.4, w.kg, 1e-9); assertNull(w.externalId)
            val day = d.allDays().single()
            assertEquals(8000, day.steps); assertEquals(0, day.hcWaterMl); assertEquals(500, day.totalWaterMl)
            assertEquals(1, d.allExercises().size)
            assertNull(d.allExercises().single().claimedType)
            // v4: the old 500 ml water total became one timestamped drink
            val w4 = d.allWater().single()
            assertEquals(500, w4.ml); assertEquals(720, w4.minuteOfDay)
            d.saveToilet(ToiletEntity(epochDay = 20000, minuteOfDay = 600, urine = true, bowel = false, urineMl = 300))
            assertEquals(1, d.toiletRange(20000, 20000).size)
            assertNull(d.allDays().single().deepMin); assertNull(d.allWeights().first().leanKg)
            // new v2 features work after the upgrade
            assertEquals(1L, d.insertWeightIgnore(WeightEntity(epochDay = 20001, minuteOfDay = 400, kg = 77.0, source = "Samsung Health", externalId = "hc:x")).let { if (it > 0) 1L else 0L })
            assertEquals(-1L, d.insertWeightIgnore(WeightEntity(epochDay = 20001, minuteOfDay = 400, kg = 77.0, source = "Samsung Health", externalId = "hc:x")))
            d.insertGlucose(listOf(GlucoseEntity(epochMs = 1L, mmol = 6.0, direction = null, externalId = "ns:1")))
            assertEquals(1L, d.latestGlucoseMs())
            d.saveProfile(migratedProfile.copy(activeDaysOfWeek = "1,3,5", activeDayBonusKcal = 150.0))
            val completeBackup = Backup.export(room)
            d.saveProfile(migratedProfile)
            d.clearGlucose()
            Backup.restore(room, completeBackup)
            assertEquals("1,3,5", d.profileNow()!!.activeDaysOfWeek)
            assertEquals(150.0, d.profileNow()!!.activeDayBonusKcal, 1e-9)
            assertEquals(1, d.allGlucose().size)
        }
        room.close()
    }
}

/** Migration tests need a neutral Application: WorkManager scheduling is unrelated to Room schema migration. */
class MigrationTestApplication : Application()
