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
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface LeanDao {
    @Query("SELECT * FROM profile WHERE id = 1") fun profile(): Flow<ProfileEntity?>
    @Query("SELECT * FROM profile WHERE id = 1") suspend fun profileNow(): ProfileEntity?
    @Upsert suspend fun saveProfile(p: ProfileEntity)

    @Query("SELECT * FROM food ORDER BY favourite DESC, lastUsed DESC LIMIT 200") fun library(): Flow<List<FoodEntity>>
    @Query("SELECT * FROM food WHERE barcode = :code LIMIT 1") suspend fun foodByBarcode(code: String): FoodEntity?
    @Query("SELECT * FROM food WHERE name LIKE '%' || :q || '%' OR brand LIKE '%' || :q || '%' ORDER BY favourite DESC, lastUsed DESC LIMIT 50")
    suspend fun searchLocal(q: String): List<FoodEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertFood(f: FoodEntity): Long
    @Query("UPDATE food SET lastUsed = :t WHERE id = :id") suspend fun touchFood(id: Long, t: Long)
    @Query("UPDATE food SET favourite = :fav WHERE id = :id") suspend fun setFavourite(id: Long, fav: Boolean)
    @Delete suspend fun deleteFood(f: FoodEntity)

    @Query("SELECT * FROM food_log WHERE epochDay = :day ORDER BY minuteOfDay") fun logsFor(day: Long): Flow<List<FoodLogEntity>>
    @Query("SELECT * FROM food_log WHERE epochDay BETWEEN :from AND :to") fun logsBetween(from: Long, to: Long): Flow<List<FoodLogEntity>>
    @Insert suspend fun insertLog(l: FoodLogEntity): Long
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
}

/**
 * Schema version 1. Future versions MUST add explicit Migrations (never fallbackToDestructiveMigration),
 * so updates installed over the top keep every record.
 */
@Database(
    entities = [ProfileEntity::class, FoodEntity::class, FoodLogEntity::class, WeightEntity::class, DayEntity::class, ExerciseEntity::class],
    version = 1,
    exportSchema = true
)
abstract class LeanDb : RoomDatabase() {
    abstract fun dao(): LeanDao

    companion object {
        @Volatile private var inst: LeanDb? = null
        fun get(ctx: Context): LeanDb = inst ?: synchronized(this) {
            inst ?: Room.databaseBuilder(ctx.applicationContext, LeanDb::class.java, "leanline.db").build().also { inst = it }
        }
    }
}
