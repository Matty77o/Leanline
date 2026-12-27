package uk.matty77o.leanline.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.DayEntity
import uk.matty77o.leanline.data.ExerciseEntity
import uk.matty77o.leanline.data.FoodLogEntity
import uk.matty77o.leanline.data.LeanDb
import uk.matty77o.leanline.data.ProfileEntity
import uk.matty77o.leanline.data.WeightEntity
import uk.matty77o.leanline.engine.Meal
import uk.matty77o.leanline.ui.screens.*
import java.io.File

/**
 * Renders every screen of the real app with fictional data ("Sam Sample"), on a narrow phone with large text and on a
 * normal phone, tall enough to see whole pages. For checking layout, clutter and wrapping. Saved to build/lemy-preview.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class)
class AppTourTest {
    private fun seed(app: android.app.Application) = runBlocking {
        app.getSharedPreferences("app_setup", 0).edit().putBoolean("done", true).apply()
        val dao = LeanDb.get(app).dao()
        val t = Dates.today()
        dao.saveProfile(ProfileEntity(sex = "MALE", birthYear = 1990, heightCm = 178.0, startWeightKg = 96.0, startEpochDay = t - 60,
            targetWeightKg = 80.0, activity = "MIXED", typicalSteps = 6000))
        for (d in 0..60 step 2) dao.insertWeight(WeightEntity(epochDay = t - 60 + d, minuteOfDay = 7 * 60, kg = 96.0 - d * 0.06))
        for (d in 0..6) {
            dao.saveDay(DayEntity(t - d, steps = 5000 + d * 700, sleepHours = 6.5 + d * 0.2, waterMl = 1500))
            listOf(Triple("BREAKFAST", "Example porridge with banana", 380.0), Triple("LUNCH", "Example chicken salad sandwich", 520.0),
                Triple("DINNER", "Example spaghetti bolognese", 690.0), Triple("SNACK", "Example apple", 80.0)).forEachIndexed { i, (meal, name, kcal) ->
                dao.insertLog(FoodLogEntity(epochDay = t - d, minuteOfDay = 8 * 60 + i * 240, meal = meal, foodId = null, name = name, grams = 250.0,
                    kcal = kcal, protein = kcal / 20, fat = kcal / 30, satFat = kcal / 90, carbs = kcal / 8, sugars = kcal / 40, fibre = 3.0, salt = 0.6))
            }
        }
        dao.insertExercise(ExerciseEntity(epochDay = t, minuteOfDay = 12 * 60, type = "WALKING", intensity = "MODERATE", minutes = 34.0, countedInSteps = true, source = "Leanline GPS", distanceKm = 2.6))
        dao.insertExercise(ExerciseEntity(epochDay = t, minuteOfDay = 10 * 60, type = "HOME_WORKOUT", intensity = "VIGOROUS", minutes = 1.0, countedInSteps = false,
            notes = "Lemy's lock: 24 jumping jacks", source = "Lemy", claimedKcal = 6.0, useClaimed = true, claimedType = "ACTIVE"))
    }

    private fun screens(vm: AppViewModel, m: DashboardModel, p: ProfileEntity): List<Pair<String, @Composable () -> Unit>> {
        val t = Dates.today()
        return listOf(
            "today" to { TodayScreen(m, vm) }, "diary" to { DiaryScreen(vm, m) }, "move" to { MoveScreen(vm, m) },
            "progress" to { ProgressScreen(vm, m) }, "me" to { MeScreen(vm, m) },
            "add-food" to { AddFoodScreen(vm, Route.AddFood(Meal.LUNCH, t)) }, "add-exercise" to { AddExerciseScreen(vm, m, Route.AddExercise(t)) },
            "manual-food" to { ManualFoodScreen(vm, Route.ManualFood(Meal.LUNCH, t, null, null)) },
            "goals" to { ProfileScreen(p, onBack = {}) { _, _ -> } }, "connections" to { ConnectionsScreen(vm) }, "layout" to { LayoutScreen(vm) },
            "data" to { DataScreen(vm) }, "about" to { AboutScreen() }, "assistant" to { AssistantScreen(vm) }, "lemy" to { LemyScreen(vm) },
            "shopping" to { ShoppingScreen(vm) }, "takeaway" to { TakeawayScreen(vm) }, "report" to { ReportScreen(vm) },
            "need-more" to { NeedMoreScreen(vm, m) }, "dance" to { DanceScreen(vm) }, "body" to { BodyScreen(vm, m) },
            "achievements" to { AchievementsScreen(vm) }, "meal-plan" to { MealPlanScreen(vm, m) }, "whats-new" to { WhatsNewScreen() },
            "pantry" to { PantryScreen(vm) }, "health" to { HealthScreen(vm) }, "strength" to { StrengthScreen(vm) },
            "insights" to { InsightsScreen(vm) }, "cravings" to { CravingsScreen() }, "track" to { TrackScreen(vm) },
            "reminders" to { RemindersScreen(vm) }, "product-compare" to { ProductCompareScreen() },
            "glucose-chart" to { androidx.compose.material3.Surface(color = androidx.compose.material3.MaterialTheme.colorScheme.background) {
                androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(top = 40.dp)) { uk.matty77o.leanline.ui.AppCard {
                    val now = 1_900_000_000_000L
                    val pts = (0 until 72).map { i -> val t = now - (71 - i) * 5 * 60_000L
                        uk.matty77o.leanline.ui.screens.GPoint(t, 6.5 + 4.5 * kotlin.math.sin(i / 9.0) + (if (i in 50..56) -4.0 else 0.0) + (if (i in 20..30) 3.0 else 0.0)) }
                    uk.matty77o.leanline.ui.screens.GlucoseChart3(pts, listOf(uk.matty77o.leanline.ui.screens.GMeal(now - 4 * 3_600_000L, 45.0), uk.matty77o.leanline.ui.screens.GMeal(now - 90 * 60_000L, 30.0)),
                        listOf(uk.matty77o.leanline.ui.screens.GMove(now - 150 * 60_000L, now - 120 * 60_000L)), 6, now)
                } } } },
            "food-insights" to { uk.matty77o.leanline.ui.screens.FoodInsightsScreen(m) }, "restaurant" to { uk.matty77o.leanline.ui.screens.RestaurantScreen(vm, m) },
            "habits" to { uk.matty77o.leanline.ui.screens.HabitsScreen(vm) }, "world-recipes" to { uk.matty77o.leanline.ui.screens.WorldRecipesScreen(vm, m) },
            "battery" to { uk.matty77o.leanline.ui.screens.BatteryScreen(vm) },
            "plus" to { uk.matty77o.leanline.plus.Plus.previewState(false); uk.matty77o.leanline.ui.screens.PlusScreen(uk.matty77o.leanline.plus.PlusFeature.MEAL_PLANNER) })
    }

    private fun tour(prefix: String, fontScale: Float) {
        val app = RuntimeEnvironment.getApplication()
        if (fontScale != 1f) RuntimeEnvironment.setFontScale(fontScale)
        uk.matty77o.leanline.plus.Plus.previewState(true)   // show every screen as it looks with Plus (the Plus page shows the locked view)
        seed(app)
        val vm = AppViewModel(app)
        var m: DashboardModel? = null
        for (i in 0 until 200) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); m = vm.dashboard.value; if (m != null) break; Thread.sleep(50) }
        val dir = File("build/lemy-preview").apply { mkdirs() }
        val model = m ?: run { File(dir, "$prefix-no-dashboard.txt").writeText("dashboard never loaded"); return }
        val p = vm.profile.value!!
        screens(vm, model, p).forEach { (name, content) -> shot(dir, "$prefix-$name") { content() } }
    }

    private fun shot(dir: File, name: String, content: @Composable () -> Unit) {
        try {
            val activity = org.robolectric.Robolectric.buildActivity(androidx.activity.ComponentActivity::class.java).setup().get()
            val view = androidx.compose.ui.platform.ComposeView(activity)
            activity.setContentView(view)
            view.setContent { LeanTheme { CompositionLocalProvider(LocalNav provides Nav(), LocalReducedMotion provides true) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() } } } }
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            val w = activity.resources.displayMetrics.widthPixels; val h = activity.resources.displayMetrics.heightPixels
            view.measure(android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY))
            view.layout(0, 0, w, h)
            repeat(3) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(600)) }
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(bmp))
            File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } catch (e: Throwable) {
            File(dir, "$name-error.txt").writeText(e.toString() + "\n" + e.stackTrace.take(30).joinToString("\n"))
        }
    }

    @Test @Config(qualifiers = "w360dp-h1800dp-xhdpi") fun narrowLargeText() = tour("tour-narrow", 1.3f)
    @Test @Config(qualifiers = "w411dp-h1800dp-xhdpi") fun normal() = tour("tour", 1f)
    @Test @Config(qualifiers = "w411dp-h1800dp-night-xhdpi") fun dark() = tour("tour-dark", 1f)
}
