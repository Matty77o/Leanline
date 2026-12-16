package uk.matty77o.leanline.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import uk.matty77o.leanline.engine.Nutrients

@Entity(tableName = "profile")
data class ProfileEntity(
    @PrimaryKey val id: Int = 1,
    val sex: String,                 // MALE / FEMALE (needed by validated equations)
    val birthYear: Int,
    val heightCm: Double,
    val startWeightKg: Double,
    val startEpochDay: Long,
    val targetWeightKg: Double = 70.0,
    val activity: String,            // ActivityLevel name
    val typicalSteps: Int,
    val goalKgPerWeek: Double = 0.5,
    val weeklyExerciseKcal: Double = 0.0,
    val usesInsulin: Boolean = false,
    val overrideKcal: Double? = null,
    val overrideProtein: Double? = null,
    val overrideFat: Double? = null,
    val overrideCarbs: Double? = null,
    val mealShares: String = "0.25,0.35,0.30,0.10"
)

/** A food in the personal library. Nutrients are per 100 g (or per 100 ml for drinks). */
@Entity(tableName = "food", indices = [Index("barcode"), Index("lastUsed")])
data class FoodEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val brand: String = "",
    val barcode: String? = null,
    val servingG: Double? = null,
    val servingLabel: String? = null,
    val packageSize: String? = null,
    val isLiquid: Boolean = false,
    val kcal: Double, val protein: Double, val fat: Double, val satFat: Double,
    val carbs: Double, val sugars: Double, val fibre: Double, val salt: Double,
    val polyols: Double = 0.0,
    val source: String,              // OFF / MANUAL
    val reliability: String,         // e.g. "Manufacturer data (via Open Food Facts)" / "Community-submitted" / "Entered by you"
    val ukConfirmed: Boolean = false,
    val imageUrl: String? = null,
    val lastVerifiedEpochSec: Long? = null,
    val favourite: Boolean = false,
    val lastUsed: Long = 0
) {
    fun per100() = Nutrients(kcal, protein, fat, satFat, carbs, sugars, fibre, salt, polyols)
}

/** A logged portion. Nutrients are stored as eaten (snapshot) so later edits to a food don't rewrite history. */
@Entity(tableName = "food_log", indices = [Index("epochDay")])
data class FoodLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val minuteOfDay: Int,
    val meal: String,
    val foodId: Long?,
    val name: String,
    val grams: Double,
    val kcal: Double, val protein: Double, val fat: Double, val satFat: Double,
    val carbs: Double, val sugars: Double, val fibre: Double, val salt: Double,
    val polyols: Double = 0.0
) {
    fun nutrients() = Nutrients(kcal, protein, fat, satFat, carbs, sugars, fibre, salt, polyols)
}

@Entity(tableName = "weight", indices = [Index("epochDay")])
data class WeightEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val minuteOfDay: Int,
    val kg: Double,
    val bodyFatPct: Double? = null,
    val source: String = "Manual"
)

/** Per-day activity context. */
@Entity(tableName = "day")
data class DayEntity(
    @PrimaryKey val epochDay: Long,
    val steps: Int? = null,
    val sleepHours: Double? = null,
    val waterMl: Int = 0
)

@Entity(tableName = "exercise", indices = [Index("epochDay")])
data class ExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val minuteOfDay: Int,
    val type: String,
    val intensity: String,
    val minutes: Double,
    val distanceKm: Double? = null,
    val avgHr: Double? = null,
    val claimedKcal: Double? = null,
    val useClaimed: Boolean = false,
    val countedInSteps: Boolean,
    val notes: String = "",
    val source: String = "Manual"
)
