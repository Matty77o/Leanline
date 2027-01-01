package uk.matty77o.leanline.data

import androidx.room.ColumnInfo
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
    val mealShares: String = "0.25,0.35,0.30,0.10",
    /** ISO weekdays 1=Monday … 7=Sunday, comma-separated. Empty means no weekly split. */
    val activeDaysOfWeek: String = "",
    /** Extra kcal allocated to each selected active day; rest days are reduced to keep the weekly total steady. */
    val activeDayBonusKcal: Double = 0.0,
    /** Goals, health and lifestyle answers (HealthProfile.encode()). Null on profiles made before 2.5. */
    val health: String? = null
) {
    fun healthProfile() = uk.matty77o.leanline.engine.HealthProfile.decode(health)
    /** Insulin, from the health profile once answered, else the older yes/no question. */
    fun insulin() = healthProfile().usesInsulin(usesInsulin)
    /** Diabetes, glucose goal or anything glucose-related: only then do glucose features show. */
    fun glucoseRelevant() = healthProfile().let { it.glucoseRelevant || (it.diabetes == uk.matty77o.leanline.engine.HealthProfile.Diabetes.NOT_SET && usesInsulin) }
}

/** One strength exercise in a session: sets × reps at a weight. Feeds weekly sets per muscle group and strength progress. */
@Entity(tableName = "strength", indices = [Index("epochDay")])
data class StrengthEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val exercise: String,
    val muscleGroup: String,
    val sets: Int,
    val reps: Int,
    val weightKg: Double = 0.0,
    val minuteOfDay: Int = 0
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

/** Food planned for a later day (or later today): not counted until it's ticked off as eaten. */
@Entity(tableName = "planned_food", indices = [Index("epochDay")])
data class PlannedFoodEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val minuteOfDay: Int,
    val meal: String,
    val foodId: Long?,
    val name: String,
    val grams: Double,
    val kcal: Double, val protein: Double, val fat: Double, val satFat: Double,
    val carbs: Double, val sugars: Double, val fibre: Double, val salt: Double,
    val polyols: Double = 0.0,
    /** Measured in ml (a drink): then [grams] holds the ml. */
    val isLiquid: Boolean = false
) {
    fun nutrients() = Nutrients(kcal, protein, fat, satFat, carbs, sugars, fibre, salt, polyols)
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
    val polyols: Double = 0.0,
    /** Measured in ml (a drink): then [grams] holds the ml. */
    val isLiquid: Boolean = false,
    /** LemyPoints for this entry when it's a LemyPoints meal (a LemyPoints recipe or restaurant pick); null for everything else. */
    val lemyPoints: Double? = null
) {
    fun nutrients() = Nutrients(kcal, protein, fat, satFat, carbs, sugars, fibre, salt, polyols)
}

@Entity(tableName = "weight", indices = [Index("epochDay"), Index(value = ["externalId"], unique = true)])
data class WeightEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val minuteOfDay: Int,
    val kg: Double,
    val bodyFatPct: Double? = null,
    val source: String = "Manual",
    /** Health Connect record id, so the same reading is never imported twice. */
    val externalId: String? = null,
    val leanKg: Double? = null,        // smart-scale estimates (via Health Connect), shown with caution
    val boneKg: Double? = null,
    val waterKg: Double? = null,
    val bmrKcal: Double? = null,
    /** For a weigh-in after eating or drinking: the reading minus food and drink still in the body (estimate). */
    val morningKg: Double? = null,
    /** What you told us when weighing, e.g. "empty=1;toilet=1;clothes=LIGHT". Null for older or synced readings. */
    val context: String? = null
)

/** Per-day activity context. */
@Entity(tableName = "day")
data class DayEntity(
    @PrimaryKey val epochDay: Long,
    val steps: Int? = null,
    val sleepHours: Double? = null,
    val waterMl: Int = 0,
    val stepsSource: String? = null,       // "Manual" or the app that recorded them (via Health Connect)
    val sleepSource: String? = null,
    val distanceKm: Double? = null,
    @ColumnInfo(defaultValue = "0") val hcWaterMl: Int = 0,
    val hcActiveKcal: Double? = null,      // device-reported, shown for comparison only
    val hcTotalKcal: Double? = null,
    val bedtimeMin: Int? = null,           // minutes after midnight of the previous evening (can be > 1440 when after midnight)
    val wakeMin: Int? = null,
    val deepMin: Int? = null,
    val remMin: Int? = null,
    val lightMin: Int? = null,
    val awakeMin: Int? = null,
    val sleepInterruptions: Int? = null
) {
    val totalWaterMl get() = waterMl + hcWaterMl
}

@Entity(tableName = "exercise", indices = [Index("epochDay"), Index(value = ["externalId"], unique = true)])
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
    val source: String = "Manual",
    val externalId: String? = null,
    val claimedType: String? = null,     // ACTIVE (above resting, what most apps report) or TOTAL
    val verifiedBy: String? = null,      // e.g. "Screenshot 16/12/2026"
    val avgSpeedKmh: Double? = null,     // GPS-tracked sessions
    val sessionSteps: Int? = null,       // Health Connect steps during the session
    val route: String? = null,           // encoded GPS track "lat,lng;lat,lng;…"
    val ascentM: Double? = null          // metres climbed (GPS), for the uphill part steps don't cover
)

/** Nightscout CGM reading. Display only. */
@Entity(tableName = "glucose", indices = [Index(value = ["externalId"], unique = true), Index("epochMs")])
data class GlucoseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochMs: Long,
    val mmol: Double,
    val direction: String?,
    val externalId: String
)

/** One toilet visit. Every detail is optional. Mass leaving the body is shown for scale context only, never as calories. */
@Entity(tableName = "toilet", indices = [Index("epochDay")])
data class ToiletEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val minuteOfDay: Int,
    val urine: Boolean,
    val bowel: Boolean,
    val other: Boolean = false,
    val urineMl: Int? = null,
    val urineColour: Int? = null,      // 1 (very pale) … 8 (dark) on the usual urine colour chart
    val urgency: Int? = null,          // 0 none, 1 some, 2 urgent
    val overnight: Boolean = false,
    val bristol: Int? = null,          // Bristol Stool Chart 1-7
    val stoolSize: String? = null,     // SMALL / MEDIUM / LARGE
    val straining: Boolean? = null,
    val notes: String = ""
)

/** A drink with its time, so hydration can be compared with toilet visits and sleep. */
@Entity(tableName = "water_log", indices = [Index("epochDay")])
data class WaterLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val minuteOfDay: Int,
    val ml: Int,
    val kind: String = "WATER"
)

/** Recipe metadata. The recipe itself is a FoodEntity (source RECIPE) so it logs like any food. */
@Entity(tableName = "recipe")
data class RecipeEntity(
    @PrimaryKey val foodId: Long,
    val portions: Int,
    val cookedWeightG: Double? = null,
    /** For household sync: the same recipe on both phones. */
    val uid: String = java.util.UUID.randomUUID().toString(),
    /** Who made it, when it came from the other phone through household sync. Null = made on this phone. */
    val owner: String? = null,
    /**
     * The recipe's ingredients (the amounts used to make it) have come off What have I got. That happens once, the first
     * time anyone logs it, and travels with household sync so the other phone doesn't take them off again.
     */
    val stockTaken: Boolean = false,
    /** The LemyPoints recipe this is (Lemy's, everyone's, or yours once shared). Cleared when its ingredients change. */
    val lpUid: String? = null
)

/** An ingredient. Nutrients are per 100 g of the ingredient (snapshot). */
@Entity(tableName = "recipe_item", indices = [Index("recipeFoodId")])
data class RecipeItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val recipeFoodId: Long,
    val name: String,
    val grams: Double,
    val kcal: Double, val protein: Double, val fat: Double, val satFat: Double,
    val carbs: Double, val sugars: Double, val fibre: Double, val salt: Double,
    val polyols: Double = 0.0
) {
    fun per100() = Nutrients(kcal, protein, fat, satFat, carbs, sugars, fibre, salt, polyols)
}

/** Shopping list item: typed in, or added from a recipe. */
@Entity(tableName = "shopping")
data class ShoppingItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val amount: String = "",
    val done: Boolean = false,
    val fromRecipe: String? = null,
    val addedMs: Long = System.currentTimeMillis(),
    val uid: String = java.util.UUID.randomUUID().toString(),
    val updatedMs: Long = System.currentTimeMillis()
)

/** Tape-measure readings in cm. Any can be left blank. */
@Entity(tableName = "measurement", indices = [Index("epochDay")])
data class MeasurementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val waistCm: Double? = null,
    val hipsCm: Double? = null,
    val chestCm: Double? = null,
    val armCm: Double? = null,
    val thighCm: Double? = null,
    val neckCm: Double? = null,
    val notes: String = ""
)

/** A progress photo, kept in the app's private storage only. The numbers are Lemy's on-phone reading of it. */
@Entity(tableName = "progress_photo", indices = [Index("epochDay")])
data class ProgressPhotoEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val minuteOfDay: Int,
    val file: String,
    val view: String,                     // FRONT or SIDE
    val waistToShoulder: Double? = null,  // body outline width at the waist ÷ shoulder width
    val shoulderFrac: Double? = null,     // shoulder width ÷ photo width (how far away you stood)
    val brightness: Double? = null,       // 0–1
    val tiltDeg: Double? = null,
    val fullBody: Boolean = false,
    val feedback: String = ""
)

/** A planned dish for a day. Nutrition is an estimate (or blank) until you log it. */
@Entity(tableName = "meal_plan", indices = [Index("epochDay")])
data class MealPlanEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val meal: String,
    val name: String,
    val grams: Double? = null,
    val kcal: Double? = null,
    val protein: Double? = null,
    val carbs: Double? = null,
    val fat: Double? = null,
    val note: String = "",
    val source: String = "Manual",
    val uid: String = java.util.UUID.randomUUID().toString(),
    val updatedMs: Long = System.currentTimeMillis()
)

/** Something you've got in: fridge, freezer or cupboard. Nutrition per 100 g, plus the size of one portion. */
@Entity(tableName = "pantry", indices = [Index("place")])
data class PantryItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val place: String,                 // FRIDGE / FREEZER / CUPBOARD
    val name: String,
    val brand: String = "",
    val barcode: String? = null,
    val portionG: Double? = null,      // one bar, bag or pot
    val packG: Double? = null,
    val count: Int = 1,
    val kcal: Double, val protein: Double, val fat: Double, val carbs: Double, val sugars: Double, val fibre: Double = 0.0, val salt: Double = 0.0,
    val isSnack: Boolean = false,
    val addedMs: Long = System.currentTimeMillis(),
    /** How much is left in total, in g (or ml). Null when we don't know the size. */
    val gramsLeft: Double? = null,
    /** For household sync: the same item on both phones, and when it last changed. */
    val uid: String = java.util.UUID.randomUUID().toString(),
    val updatedMs: Long = System.currentTimeMillis()
) {
    /** Nutrition for one portion (or 100 g if no portion size is known). */
    fun portion(): Double = portionG ?: 100.0
}

/** A mood check-in and the movement Lemy suggested. done: null = not checked yet. */
@Entity(tableName = "mood", indices = [Index("epochMs")])
data class MoodEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochMs: Long,
    val slot: String,
    val mood: String,
    val suggestion: String,
    val promised: Boolean,
    val done: Boolean? = null,
    val checkedMs: Long? = null
)
