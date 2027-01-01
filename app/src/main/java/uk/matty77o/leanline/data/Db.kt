package uk.matty77o.leanline.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface LeanDao {
    @Query("SELECT * FROM profile WHERE id = 1") fun profile(): Flow<ProfileEntity?>
    @Query("SELECT * FROM profile WHERE id = 1") suspend fun profileNow(): ProfileEntity?
    @Upsert suspend fun saveProfile(p: ProfileEntity)

    @Query("SELECT * FROM food WHERE NOT (source = 'RECIPE' AND id NOT IN (SELECT foodId FROM recipe)) ORDER BY favourite DESC, lastUsed DESC LIMIT 200") fun library(): Flow<List<FoodEntity>>
    @Query("SELECT * FROM food WHERE barcode = :code LIMIT 1") suspend fun foodByBarcode(code: String): FoodEntity?
    /** Foods typed in or corrected by hand: these are shared with the household. */
    @Query("SELECT * FROM food WHERE source = 'MANUAL'") suspend fun manualFoodsNow(): List<FoodEntity>
    /** A hand-entered food with no barcode, by name and brand (how shared corrections without a barcode are matched). */
    @Query("SELECT * FROM food WHERE LOWER(name) = LOWER(:name) AND LOWER(brand) = LOWER(:brand) AND source = 'MANUAL' AND (barcode IS NULL OR barcode = '') LIMIT 1") suspend fun manualByNameBrand(name: String, brand: String): FoodEntity?
    @Query("SELECT * FROM food WHERE LOWER(name) = LOWER(:name) AND LOWER(brand) = LOWER(:brand) AND source = 'MANUAL' AND (barcode IS NULL OR barcode = '')") suspend fun manualsByNameBrand(name: String, brand: String): List<FoodEntity>
    @Query("SELECT * FROM food WHERE barcode = :code") suspend fun foodsByBarcode(code: String): List<FoodEntity>
    @Query("SELECT * FROM food WHERE LOWER(name) = LOWER(:name) AND LOWER(brand) = LOWER(:brand) AND source != 'RECIPE' LIMIT 1") suspend fun foodByNameBrand(name: String, brand: String): FoodEntity?
    @Query("SELECT * FROM food WHERE (name LIKE '%' || :q || '%' OR brand LIKE '%' || :q || '%') AND NOT (source = 'RECIPE' AND id NOT IN (SELECT foodId FROM recipe)) ORDER BY favourite DESC, lastUsed DESC LIMIT 50")
    suspend fun searchLocal(q: String): List<FoodEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertFood(f: FoodEntity): Long
    @Query("UPDATE food SET lastUsed = :t WHERE id = :id") suspend fun touchFood(id: Long, t: Long)
    @Query("UPDATE food SET favourite = :fav WHERE id = :id") suspend fun setFavourite(id: Long, fav: Boolean)
    @Delete suspend fun deleteFood(f: FoodEntity)

    @Query("SELECT * FROM food_log WHERE epochDay = :day ORDER BY minuteOfDay") fun logsFor(day: Long): Flow<List<FoodLogEntity>>
    @Query("SELECT * FROM food_log ORDER BY epochDay, minuteOfDay") fun allLogsFlow(): Flow<List<FoodLogEntity>>
    @Query("SELECT * FROM food_log WHERE epochDay BETWEEN :from AND :to") fun logsBetween(from: Long, to: Long): Flow<List<FoodLogEntity>>
    @Insert suspend fun insertLog(l: FoodLogEntity): Long
    @Insert suspend fun insertPlanned(p: PlannedFoodEntity): Long
    @Query("SELECT * FROM food_log ORDER BY epochDay DESC, minuteOfDay DESC LIMIT 1") suspend fun lastLog(): FoodLogEntity?
    @Query("SELECT * FROM planned_food WHERE epochDay = :day ORDER BY minuteOfDay") fun plannedFor(day: Long): Flow<List<PlannedFoodEntity>>
    @Query("SELECT * FROM planned_food WHERE id = :id") suspend fun plannedById(id: Long): PlannedFoodEntity?
    @Query("DELETE FROM planned_food WHERE id = :id") suspend fun deletePlanned(id: Long)
    @Query("DELETE FROM planned_food WHERE epochDay < :day") suspend fun deletePlannedBefore(day: Long)
    @Query("SELECT * FROM food_log WHERE epochDay = :day ORDER BY minuteOfDay") suspend fun logsNow(day: Long): List<FoodLogEntity>
    @androidx.room.Update suspend fun updateLog(l: FoodLogEntity)
    @Delete suspend fun deleteLog(l: FoodLogEntity)

    @Query("SELECT * FROM weight ORDER BY epochDay, minuteOfDay") fun weights(): Flow<List<WeightEntity>>
    @Insert suspend fun insertWeight(w: WeightEntity): Long
    @Delete suspend fun deleteWeight(w: WeightEntity)

    @Query("SELECT * FROM day WHERE epochDay = :day") fun day(day: Long): Flow<DayEntity?>
    @Query("SELECT * FROM day WHERE epochDay = :day") suspend fun dayNow(day: Long): DayEntity?
    @Query("SELECT * FROM day WHERE epochDay BETWEEN :from AND :to ORDER BY epochDay") fun daysBetween(from: Long, to: Long): Flow<List<DayEntity>>
    @Upsert suspend fun saveDay(d: DayEntity)

    @Query("SELECT * FROM exercise WHERE epochDay = :day ORDER BY minuteOfDay") fun exercisesFor(day: Long): Flow<List<ExerciseEntity>>
    @Query("SELECT * FROM exercise WHERE epochDay BETWEEN :from AND :to") fun exercisesBetween(from: Long, to: Long): Flow<List<ExerciseEntity>>
    @Insert suspend fun insertExercise(e: ExerciseEntity): Long
    @androidx.room.Update suspend fun updateExercise(e: ExerciseEntity)
    @Query("SELECT * FROM exercise WHERE id = :id") fun exercise(id: Long): Flow<ExerciseEntity?>
    @Query("SELECT * FROM exercise WHERE id = :id") suspend fun exerciseById(id: Long): ExerciseEntity?
    @Query("SELECT * FROM exercise WHERE epochDay = :day") suspend fun exercisesOn(day: Long): List<ExerciseEntity>
    /** Walks with both a measured distance and the steps taken, for learning your stride. */
    @Query("SELECT * FROM exercise WHERE distanceKm IS NOT NULL AND sessionSteps IS NOT NULL AND epochDay >= :from") suspend fun walksWithSteps(from: Long): List<ExerciseEntity>
    @Delete suspend fun deleteExercise(e: ExerciseEntity)

    // ---- backup / restore ----
    @Query("SELECT * FROM food") suspend fun allFoods(): List<FoodEntity>
    @Query("SELECT * FROM food_log") suspend fun allLogs(): List<FoodLogEntity>
    @Query("SELECT * FROM weight") suspend fun allWeights(): List<WeightEntity>
    @Query("SELECT * FROM day") suspend fun allDays(): List<DayEntity>
    @Query("SELECT * FROM exercise") suspend fun allExercises(): List<ExerciseEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putFoods(l: List<FoodEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putLogs(l: List<FoodLogEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putWeights(l: List<WeightEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putDays(l: List<DayEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putExercises(l: List<ExerciseEntity>)
    @Query("DELETE FROM food") suspend fun clearFoods()
    @Query("DELETE FROM food_log") suspend fun clearLogs()
    @Query("DELETE FROM weight") suspend fun clearWeights()
    @Query("DELETE FROM day") suspend fun clearDays()
    @Query("DELETE FROM exercise") suspend fun clearExercises()
    @Query("DELETE FROM profile") suspend fun clearProfile()

    // ---- Health Connect ----
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertWeightIgnore(w: WeightEntity): Long
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertExerciseIgnore(e: ExerciseEntity): Long
    @Query("SELECT * FROM weight WHERE epochDay = :day") suspend fun weightsOn(day: Long): List<WeightEntity>
    @androidx.room.Update suspend fun updateWeight(w: WeightEntity)
    @Query("SELECT COUNT(*) FROM weight WHERE externalId IS NOT NULL") fun importedWeightCount(): Flow<Int>
    @Query("SELECT COUNT(*) FROM exercise WHERE externalId IS NOT NULL") fun importedExerciseCount(): Flow<Int>

    // ---- Nightscout ----
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertGlucose(l: List<GlucoseEntity>)
    @Query("SELECT * FROM glucose WHERE epochMs BETWEEN :from AND :to ORDER BY epochMs") fun glucoseBetween(from: Long, to: Long): Flow<List<GlucoseEntity>>
    @Query("SELECT MAX(epochMs) FROM glucose") suspend fun latestGlucoseMs(): Long?
    @Query("DELETE FROM glucose WHERE epochMs < :before") suspend fun pruneGlucose(before: Long)
    @Query("DELETE FROM glucose") suspend fun clearGlucose()
    @Query("SELECT * FROM glucose") suspend fun allGlucose(): List<GlucoseEntity>
    @Query("SELECT * FROM glucose WHERE epochMs >= :from ORDER BY epochMs") suspend fun glucoseSince(from: Long): List<GlucoseEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putGlucose(l: List<GlucoseEntity>)

    // ---- toilet ----
    @Query("SELECT * FROM toilet WHERE epochDay = :day ORDER BY minuteOfDay") fun toiletFor(day: Long): Flow<List<ToiletEntity>>
    @Query("SELECT * FROM toilet WHERE epochDay BETWEEN :from AND :to ORDER BY epochDay, minuteOfDay") suspend fun toiletRange(from: Long, to: Long): List<ToiletEntity>
    @Upsert suspend fun saveToilet(t: ToiletEntity): Long
    @Delete suspend fun deleteToilet(t: ToiletEntity)
    @Query("SELECT * FROM toilet") suspend fun allToilet(): List<ToiletEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putToilet(l: List<ToiletEntity>)
    @Query("DELETE FROM toilet") suspend fun clearToilet()

    // ---- drinks ----
    @Insert suspend fun insertWater(w: WaterLogEntity): Long
    @Delete suspend fun deleteWater(w: WaterLogEntity)
    @Query("SELECT * FROM water_log WHERE epochDay = :day ORDER BY minuteOfDay") fun waterFor(day: Long): Flow<List<WaterLogEntity>>
    @Query("SELECT * FROM water_log WHERE epochDay = :day ORDER BY minuteOfDay DESC, id DESC LIMIT 1") suspend fun lastWater(day: Long): WaterLogEntity?
    @Query("SELECT * FROM water_log WHERE epochDay BETWEEN :from AND :to") suspend fun waterRange(from: Long, to: Long): List<WaterLogEntity>
    @Query("SELECT * FROM water_log") suspend fun allWater(): List<WaterLogEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putWater(l: List<WaterLogEntity>)
    @Query("DELETE FROM water_log") suspend fun clearWater()

    // ---- body measurements and progress photos ----
    @Query("SELECT * FROM measurement ORDER BY epochDay") fun measurements(): Flow<List<MeasurementEntity>>
    @Upsert suspend fun saveMeasurement(m: MeasurementEntity)
    @Delete suspend fun deleteMeasurement(m: MeasurementEntity)
    @Query("SELECT * FROM progress_photo ORDER BY epochDay, minuteOfDay") fun photos(): Flow<List<ProgressPhotoEntity>>
    @Query("SELECT * FROM progress_photo ORDER BY epochDay, minuteOfDay") suspend fun photosNow(): List<ProgressPhotoEntity>
    @Insert suspend fun insertPhoto(p: ProgressPhotoEntity): Long
    @Delete suspend fun deletePhoto(p: ProgressPhotoEntity)

    @Query("SELECT * FROM measurement") suspend fun allMeasurements(): List<MeasurementEntity>
    @Query("DELETE FROM measurement") suspend fun clearMeasurements()
    @Insert suspend fun putMeasurements(l: List<MeasurementEntity>)
    @Query("SELECT * FROM meal_plan") suspend fun allPlan(): List<MealPlanEntity>
    @Query("DELETE FROM meal_plan") suspend fun clearPlan()
    @Insert suspend fun putPlan(l: List<MealPlanEntity>)

    // ---- what have I got ----
    @Query("SELECT * FROM pantry ORDER BY place, name") fun pantry(): Flow<List<PantryItemEntity>>
    @Query("SELECT * FROM pantry") suspend fun pantryNow(): List<PantryItemEntity>
    @Upsert suspend fun savePantry(i: PantryItemEntity)
    @Delete suspend fun deletePantry(i: PantryItemEntity)
    @Query("DELETE FROM pantry") suspend fun clearPantry()
    @Insert suspend fun putPantry(l: List<PantryItemEntity>)

    // ---- strength ----
    @Insert suspend fun insertStrength(s: StrengthEntity): Long
    @Delete suspend fun deleteStrength(s: StrengthEntity)
    @Query("SELECT * FROM strength WHERE epochDay >= :from ORDER BY epochDay DESC, id DESC") fun strengthSince(from: Long): Flow<List<StrengthEntity>>
    @Query("SELECT * FROM strength WHERE epochDay BETWEEN :from AND :to") suspend fun strengthRange(from: Long, to: Long): List<StrengthEntity>
    @Query("SELECT * FROM strength") suspend fun allStrength(): List<StrengthEntity>
    @Query("DELETE FROM strength") suspend fun clearStrength()
    @Insert suspend fun putStrength(l: List<StrengthEntity>)

    // ---- mood ----
    @Insert suspend fun insertMood(m: MoodEntity): Long
    @Update suspend fun updateMood(m: MoodEntity)
    @Query("SELECT * FROM mood WHERE id = :id") suspend fun mood(id: Long): MoodEntity?
    @Query("SELECT * FROM mood WHERE epochMs >= :from ORDER BY epochMs") suspend fun moodsSince(from: Long): List<MoodEntity>
    @Query("SELECT * FROM mood") suspend fun allMoods(): List<MoodEntity>
    @Query("DELETE FROM mood") suspend fun clearMoods()
    @Insert suspend fun putMoods(l: List<MoodEntity>)

    // ---- meal plan ----
    @Query("SELECT * FROM meal_plan WHERE epochDay BETWEEN :from AND :to ORDER BY epochDay, id") fun planRange(from: Long, to: Long): Flow<List<MealPlanEntity>>
    @Query("SELECT * FROM meal_plan WHERE epochDay BETWEEN :from AND :to") suspend fun planRangeNow(from: Long, to: Long): List<MealPlanEntity>
    @Upsert suspend fun savePlan(p: MealPlanEntity)
    @Delete suspend fun deletePlan(p: MealPlanEntity)

    // ---- shopping list ----
    @Query("SELECT * FROM shopping ORDER BY done, addedMs") fun shopping(): Flow<List<ShoppingItemEntity>>
    @Upsert suspend fun saveShopping(i: ShoppingItemEntity)
    @Delete suspend fun deleteShopping(i: ShoppingItemEntity)
    @Query("DELETE FROM shopping WHERE done = 1") suspend fun clearDoneShopping()
    @Query("SELECT * FROM shopping") suspend fun shoppingNow(): List<ShoppingItemEntity>
    @Query("SELECT * FROM shopping WHERE uid = :uid LIMIT 1") suspend fun shoppingByUid(uid: String): ShoppingItemEntity?
    @Query("DELETE FROM shopping WHERE uid = :uid") suspend fun deleteShoppingUid(uid: String)
    @Query("SELECT * FROM pantry WHERE uid = :uid LIMIT 1") suspend fun pantryByUid(uid: String): PantryItemEntity?
    @Query("DELETE FROM pantry WHERE uid = :uid") suspend fun deletePantryUid(uid: String)
    @Query("SELECT f.id AS id, f.name AS name, r.owner AS owner FROM food f INNER JOIN recipe r ON r.foodId = f.id ORDER BY f.name") suspend fun recipeNames(): List<RecipeName>

    // ---- recipes ----
    @Query("SELECT * FROM recipe WHERE foodId = :id") suspend fun recipe(id: Long): RecipeEntity?
    @Query("SELECT * FROM recipe WHERE lpUid = :uid LIMIT 1") suspend fun recipeByLpUid(uid: String): RecipeEntity?
    @Query("SELECT f.id AS id, f.name AS name, r.owner AS owner FROM food f INNER JOIN recipe r ON r.foodId = f.id ORDER BY f.name COLLATE NOCASE") fun recipeNamesFlow(): Flow<List<RecipeName>>
    @Upsert suspend fun saveRecipe(r: RecipeEntity)
    @Query("SELECT * FROM recipe_item WHERE recipeFoodId = :id ORDER BY id") fun recipeItems(id: Long): Flow<List<RecipeItemEntity>>
    @Query("SELECT * FROM recipe_item WHERE recipeFoodId = :id") suspend fun recipeItemsNow(id: Long): List<RecipeItemEntity>
    @Upsert suspend fun saveRecipeItem(i: RecipeItemEntity)
    @Delete suspend fun deleteRecipeItem(i: RecipeItemEntity)
    @Query("SELECT * FROM food WHERE id = :id") suspend fun foodById(id: Long): FoodEntity?
    @Query("SELECT * FROM recipe") suspend fun allRecipes(): List<RecipeEntity>
    @Query("SELECT * FROM recipe") fun recipesFlow(): Flow<List<RecipeEntity>>
    @Query("SELECT * FROM recipe WHERE uid = :uid") suspend fun recipeByUid(uid: String): RecipeEntity?
    @Query("DELETE FROM recipe_item WHERE recipeFoodId = :id") suspend fun deleteRecipeItemsOf(id: Long)
    @Query("DELETE FROM recipe WHERE foodId = :id") suspend fun deleteRecipeRow(id: Long)
    @Query("SELECT * FROM recipe_item") suspend fun allRecipeItems(): List<RecipeItemEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putRecipes(l: List<RecipeEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putRecipeItems(l: List<RecipeItemEntity>)
    @Query("DELETE FROM recipe") suspend fun clearRecipes()
    @Query("DELETE FROM recipe_item") suspend fun clearRecipeItems()

    // ---- reports ----
    @Query("SELECT * FROM food_log WHERE epochDay BETWEEN :from AND :to") suspend fun logsRange(from: Long, to: Long): List<FoodLogEntity>
    @Query("SELECT * FROM day WHERE epochDay BETWEEN :from AND :to") suspend fun daysRange(from: Long, to: Long): List<DayEntity>
    @Query("SELECT * FROM exercise WHERE epochDay BETWEEN :from AND :to") suspend fun exercisesRange(from: Long, to: Long): List<ExerciseEntity>
}

/** v1 → v2: Health Connect sources and de-duplication ids, device-reported energy, Nightscout glucose table. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `weight` ADD COLUMN `externalId` TEXT")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_weight_externalId` ON `weight` (`externalId`)")
        db.execSQL("ALTER TABLE `exercise` ADD COLUMN `externalId` TEXT")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_exercise_externalId` ON `exercise` (`externalId`)")
        db.execSQL("ALTER TABLE `day` ADD COLUMN `stepsSource` TEXT")
        db.execSQL("ALTER TABLE `day` ADD COLUMN `sleepSource` TEXT")
        db.execSQL("ALTER TABLE `day` ADD COLUMN `distanceKm` REAL")
        db.execSQL("ALTER TABLE `day` ADD COLUMN `hcWaterMl` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `day` ADD COLUMN `hcActiveKcal` REAL")
        db.execSQL("ALTER TABLE `day` ADD COLUMN `hcTotalKcal` REAL")
        db.execSQL("CREATE TABLE IF NOT EXISTS `glucose` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `epochMs` INTEGER NOT NULL, `mmol` REAL NOT NULL, `direction` TEXT, `externalId` TEXT NOT NULL)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_glucose_externalId` ON `glucose` (`externalId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_glucose_epochMs` ON `glucose` (`epochMs`)")
    }
}

/** v2 → v3: workout calorie type, screenshot verification, GPS walk details. */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `exercise` ADD COLUMN `claimedType` TEXT")
        db.execSQL("ALTER TABLE `exercise` ADD COLUMN `verifiedBy` TEXT")
        db.execSQL("ALTER TABLE `exercise` ADD COLUMN `avgSpeedKmh` REAL")
        db.execSQL("ALTER TABLE `exercise` ADD COLUMN `sessionSteps` INTEGER")
        db.execSQL("ALTER TABLE `exercise` ADD COLUMN `route` TEXT")
        // Health Connect workouts were imported with ACTIVE calories
        db.execSQL("UPDATE `exercise` SET `claimedType` = 'ACTIVE' WHERE `externalId` IS NOT NULL AND `claimedKcal` IS NOT NULL")
    }
}

/** v3 → v4: toilet tracking, timestamped drinks, recipes. Existing daily water totals become a midday entry. */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `toilet` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `epochDay` INTEGER NOT NULL, `minuteOfDay` INTEGER NOT NULL, `urine` INTEGER NOT NULL, `bowel` INTEGER NOT NULL, `other` INTEGER NOT NULL, `urineMl` INTEGER, `urineColour` INTEGER, `urgency` INTEGER, `overnight` INTEGER NOT NULL, `bristol` INTEGER, `stoolSize` TEXT, `straining` INTEGER, `notes` TEXT NOT NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_toilet_epochDay` ON `toilet` (`epochDay`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `water_log` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `epochDay` INTEGER NOT NULL, `minuteOfDay` INTEGER NOT NULL, `ml` INTEGER NOT NULL, `kind` TEXT NOT NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_water_log_epochDay` ON `water_log` (`epochDay`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `recipe` (`foodId` INTEGER NOT NULL, `portions` INTEGER NOT NULL, `cookedWeightG` REAL, PRIMARY KEY(`foodId`))")
        db.execSQL("CREATE TABLE IF NOT EXISTS `recipe_item` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `recipeFoodId` INTEGER NOT NULL, `name` TEXT NOT NULL, `grams` REAL NOT NULL, `kcal` REAL NOT NULL, `protein` REAL NOT NULL, `fat` REAL NOT NULL, `satFat` REAL NOT NULL, `carbs` REAL NOT NULL, `sugars` REAL NOT NULL, `fibre` REAL NOT NULL, `salt` REAL NOT NULL, `polyols` REAL NOT NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_recipe_item_recipeFoodId` ON `recipe_item` (`recipeFoodId`)")
        db.execSQL("INSERT INTO `water_log` (`epochDay`, `minuteOfDay`, `ml`, `kind`) SELECT `epochDay`, 720, `waterMl`, 'WATER' FROM `day` WHERE `waterMl` > 0")
    }
}

/** v4 → v5: sleep timing and stages, smart-scale body composition. */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        listOf("bedtimeMin", "wakeMin", "deepMin", "remMin", "lightMin", "awakeMin", "sleepInterruptions")
            .forEach { db.execSQL("ALTER TABLE `day` ADD COLUMN `$it` INTEGER") }
        listOf("leanKg", "boneKg", "waterKg", "bmrKcal").forEach { db.execSQL("ALTER TABLE `weight` ADD COLUMN `$it` REAL") }
    }
}

/** v5 → v6: user-selected weekly active-day calorie allocation. */
val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `profile` ADD COLUMN `activeDaysOfWeek` TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE `profile` ADD COLUMN `activeDayBonusKcal` REAL NOT NULL DEFAULT 0.0")
    }
}

/** v6 → v7: shopping list. */
val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `shopping` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `amount` TEXT NOT NULL, `done` INTEGER NOT NULL, `fromRecipe` TEXT, `addedMs` INTEGER NOT NULL)")
    }
}

/** v7 → v8: weigh-ins remember their "empty stomach" equivalent. */
val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE weight ADD COLUMN morningKg REAL")
    }
}

/** v8 → v9: body measurements, progress photos and the meal plan. */
val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `measurement` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `epochDay` INTEGER NOT NULL, `waistCm` REAL, `hipsCm` REAL, `chestCm` REAL, `armCm` REAL, `thighCm` REAL, `neckCm` REAL, `notes` TEXT NOT NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_measurement_epochDay` ON `measurement` (`epochDay`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `progress_photo` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `epochDay` INTEGER NOT NULL, `minuteOfDay` INTEGER NOT NULL, `file` TEXT NOT NULL, `view` TEXT NOT NULL, `waistToShoulder` REAL, `shoulderFrac` REAL, `brightness` REAL, `tiltDeg` REAL, `fullBody` INTEGER NOT NULL, `feedback` TEXT NOT NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_progress_photo_epochDay` ON `progress_photo` (`epochDay`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `meal_plan` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `epochDay` INTEGER NOT NULL, `meal` TEXT NOT NULL, `name` TEXT NOT NULL, `grams` REAL, `kcal` REAL, `protein` REAL, `carbs` REAL, `fat` REAL, `note` TEXT NOT NULL, `source` TEXT NOT NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_meal_plan_epochDay` ON `meal_plan` (`epochDay`)")
    }
}

/** v9 → v10: what have I got (fridge, freezer, cupboard). */
val MIGRATION_9_10 = object : Migration(9, 10) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `pantry` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `place` TEXT NOT NULL, `name` TEXT NOT NULL, `brand` TEXT NOT NULL, `barcode` TEXT, `portionG` REAL, `packG` REAL, `count` INTEGER NOT NULL, `kcal` REAL NOT NULL, `protein` REAL NOT NULL, `fat` REAL NOT NULL, `carbs` REAL NOT NULL, `sugars` REAL NOT NULL, `fibre` REAL NOT NULL, `salt` REAL NOT NULL, `isSnack` INTEGER NOT NULL, `addedMs` INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_pantry_place` ON `pantry` (`place`)")
    }
}

/** v10 → v11: mood check-ins. */
val MIGRATION_10_11 = object : Migration(10, 11) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `mood` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `epochMs` INTEGER NOT NULL, `slot` TEXT NOT NULL, `mood` TEXT NOT NULL, `suggestion` TEXT NOT NULL, `promised` INTEGER NOT NULL, `done` INTEGER, `checkedMs` INTEGER)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_mood_epochMs` ON `mood` (`epochMs`)")
    }
}

/** v11 → v12: what you told us about each weigh-in (empty stomach, toilet, clothes). */
val MIGRATION_11_12 = object : Migration(11, 12) {
    override fun migrate(db: SupportSQLiteDatabase) { db.execSQL("ALTER TABLE `weight` ADD COLUMN `context` TEXT") }
}

/** v12 → v13: goals and health profile, strength log. Profiles made before keep balancing over-eating across the week, as they had it. */
/** 14: amounts left in What have I got, and ids for household sync. Existing rows get a unique id each. */
/** v15 → v16: whether a recipe's ingredients have already come off What have I got. */
/** v16 → v17: food planned ahead (Plan tomorrow). */
val MIGRATION_19_20 = object : Migration(19, 20) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `food_log` ADD COLUMN `lemyPoints` REAL")
        db.execSQL("ALTER TABLE `recipe` ADD COLUMN `lpUid` TEXT")
    }
}

val MIGRATION_18_19 = object : Migration(18, 19) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `food_log` ADD COLUMN `isLiquid` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `planned_food` ADD COLUMN `isLiquid` INTEGER NOT NULL DEFAULT 0")
        // Drinks saved with a per-100-ml label were already measured in ml when logged: show them in ml from now on.
        db.execSQL("UPDATE `food_log` SET `isLiquid` = 1 WHERE `foodId` IN (SELECT `id` FROM `food` WHERE `isLiquid` = 1)")
        db.execSQL("UPDATE `planned_food` SET `isLiquid` = 1 WHERE `foodId` IN (SELECT `id` FROM `food` WHERE `isLiquid` = 1)")
    }
}

val MIGRATION_17_18 = object : Migration(17, 18) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `exercise` ADD COLUMN `ascentM` REAL")
    }
}

val MIGRATION_16_17 = object : Migration(16, 17) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `planned_food` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `epochDay` INTEGER NOT NULL, " +
            "`minuteOfDay` INTEGER NOT NULL, `meal` TEXT NOT NULL, `foodId` INTEGER, `name` TEXT NOT NULL, `grams` REAL NOT NULL, `kcal` REAL NOT NULL, " +
            "`protein` REAL NOT NULL, `fat` REAL NOT NULL, `satFat` REAL NOT NULL, `carbs` REAL NOT NULL, `sugars` REAL NOT NULL, `fibre` REAL NOT NULL, " +
            "`salt` REAL NOT NULL, `polyols` REAL NOT NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_planned_food_epochDay` ON `planned_food` (`epochDay`)")
    }
}

val MIGRATION_15_16 = object : Migration(15, 16) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `recipe` ADD COLUMN `stockTaken` INTEGER NOT NULL DEFAULT 0")
        // Recipes already logged before this change had their ingredients taken off then.
        db.execSQL("UPDATE `recipe` SET `stockTaken` = 1 WHERE `foodId` IN (SELECT DISTINCT `foodId` FROM `food_log` WHERE `foodId` IS NOT NULL)")
    }
}

/** v14 → v15: recipes get a sync id so they can be shared through household sync. */
val MIGRATION_14_15 = object : Migration(14, 15) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `recipe` ADD COLUMN `uid` TEXT NOT NULL DEFAULT ''")
        db.execSQL("UPDATE `recipe` SET `uid` = lower(hex(randomblob(16))) WHERE `uid` = ''")
        db.execSQL("ALTER TABLE `recipe` ADD COLUMN `owner` TEXT")
    }
}

val MIGRATION_13_14 = object : Migration(13, 14) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `pantry` ADD COLUMN `gramsLeft` REAL")
        for (t in listOf("pantry", "shopping", "meal_plan")) {
            db.execSQL("ALTER TABLE `$t` ADD COLUMN `uid` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `$t` ADD COLUMN `updatedMs` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("UPDATE `$t` SET `uid` = lower(hex(randomblob(16))) WHERE `uid` = ''")
        }
    }
}

val MIGRATION_12_13 = object : Migration(12, 13) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `profile` ADD COLUMN `health` TEXT")
        db.execSQL("UPDATE `profile` SET `health` = 'balanceOverspend=true'")
        db.execSQL("CREATE TABLE IF NOT EXISTS `strength` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `epochDay` INTEGER NOT NULL, `exercise` TEXT NOT NULL, `muscleGroup` TEXT NOT NULL, `sets` INTEGER NOT NULL, `reps` INTEGER NOT NULL, `weightKg` REAL NOT NULL, `minuteOfDay` INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_strength_epochDay` ON `strength` (`epochDay`)")
    }
}

data class RecipeName(val id: Long, val name: String, val owner: String? = null)

/**
 * Every schema change MUST ship an explicit Migration (never fallbackToDestructiveMigration),
 * so updates installed over the top keep every record. Migrations are tested in MigrationTest.
 */
@Database(
    entities = [PlannedFoodEntity::class, ProfileEntity::class, FoodEntity::class, FoodLogEntity::class, WeightEntity::class, DayEntity::class, ExerciseEntity::class, GlucoseEntity::class, ToiletEntity::class, WaterLogEntity::class, RecipeEntity::class, RecipeItemEntity::class, ShoppingItemEntity::class,
        MeasurementEntity::class, ProgressPhotoEntity::class, MealPlanEntity::class, PantryItemEntity::class, MoodEntity::class, StrengthEntity::class],
    version = 20,
    exportSchema = true
)
abstract class LeanDb : RoomDatabase() {
    abstract fun dao(): LeanDao

    companion object {
        @Volatile private var inst: LeanDb? = null
        fun get(ctx: Context): LeanDb = inst ?: synchronized(this) {
            inst ?: Room.databaseBuilder(ctx.applicationContext, LeanDb::class.java, "leanline.db").addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17, MIGRATION_17_18, MIGRATION_18_19, MIGRATION_19_20).build().also { inst = it }
        }
    }
}
