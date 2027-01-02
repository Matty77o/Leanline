package uk.matty77o.leanline.ui

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.rounded.QuestionMark
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.ui.unit.dp
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uk.matty77o.leanline.engine.ExerciseType
import uk.matty77o.leanline.ui.screens.CalorieHero
import uk.matty77o.leanline.ui.screens.DailyRings
import uk.matty77o.leanline.ui.screens.HeroData
import uk.matty77o.leanline.ui.screens.MoveContent
import uk.matty77o.leanline.ui.screens.MoveData
import uk.matty77o.leanline.ui.screens.MoveWorkout
import java.io.File

/** Lemy 2.0 screens in light and dark (saved to build/lemy-preview, attached to each release). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h838dp-xxhdpi", application = android.app.Application::class)
class V2ScreenshotTest {
    private val hero = HeroData(1243.0, 2050.0, 412.0, 120.0, 140.0, 230.0, 41.0, 68.0, 96.0, 140.0, 1500, 2000, 6420, 10_000)
    private val move = MoveData(6420, 10_000, "Samsung Health", 4.6, 412.0,
        listOf(MoveWorkout(1, ExerciseType.HOME_WORKOUT, "Lemy's lock: 24 jumping jacks", "10:42 · 1 min · Lemy", 6.0),
            MoveWorkout(2, ExerciseType.WALKING, "Walking", "12:10 · 34 min · GPS", 148.0)),
        4, 186.0, 1240.0, true, true, "today 15:20")

    private fun shot(name: String, content: @Composable () -> Unit) {
        val dir = File("build/lemy-preview").apply { mkdirs() }
        try {
            val activity = org.robolectric.Robolectric.buildActivity(androidx.activity.ComponentActivity::class.java).setup().get()
            val view = androidx.compose.ui.platform.ComposeView(activity)
            activity.setContentView(view)
            view.setContent { LeanTheme { Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() } } }
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            val w = activity.resources.displayMetrics.widthPixels; val h = activity.resources.displayMetrics.heightPixels
            view.measure(android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY))
            view.layout(0, 0, w, h)
            repeat(3) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(800)) }
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(bmp))
            File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } catch (e: Throwable) {
            runCatching {
                val bmp = Bitmap.createBitmap(1200, 900, Bitmap.Config.ARGB_8888)
                val c = android.graphics.Canvas(bmp); c.drawColor(android.graphics.Color.WHITE)
                val p = android.graphics.Paint().apply { textSize = 22f; color = android.graphics.Color.BLACK }
                (e.toString() + "\n" + e.stackTrace.take(25).joinToString("\n")).lines().forEachIndexed { i, l -> c.drawText(l.take(110), 10f, 30f + i * 28f, p) }
                File(dir, "$name-error.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
    }

    @Composable
    private fun WithBar(tab: Tab, content: @Composable () -> Unit) = Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) { content() }
        uk.matty77o.leanline.BottomBar(Nav().also { it.tab = tab }) {}
    }

    @Composable
    private fun Today() = WithBar(Tab.TODAY) {
        TabPage("Today", "Saturday 19 December", compact = true, action = {
            androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
                HeaderButton(androidx.compose.material.icons.Icons.Rounded.QuestionMark, "") {}
                HeaderButton(androidx.compose.material.icons.Icons.Rounded.Sync, "") {}
            }
        }) { item { CalorieHero(hero); DailyRings(hero, {}, {}); AppCard { androidx.compose.material3.Text("You use insulin: read this before changing carbs") } } }
    }

    @Composable
    private fun Move() = WithBar(Tab.MOVE) { MoveContent(move, {}, {}, {}, {}, {}, {}, {}) }

    private val me = uk.matty77o.leanline.ui.screens.MeData("Sam Sample", 92.4, 80.0, 1.6, 21, 2200.0, "01/06/2027", "Synced 5 min ago", "Connected", true, "2.0.0 · build 412")

    @Composable
    private fun Me() = WithBar(Tab.ME) { uk.matty77o.leanline.ui.screens.MeContent(me, {}, {}, {}, {}, {}, {}, {}, {}, {}) }

    @Test fun meLight() = shot("v2-me-light") { Me() }
    @Config(qualifiers = "+night") @Test fun meDark() = shot("v2-me-dark") { Me() }

    @Test fun pills() = shot("v2-pills") {
        androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().padding(top = 40.dp)) {
            AppCard {
                CardTitle("Quick burn")
                PillRow(listOf("5", "10", "15", "20", "30"), 4) {}
                androidx.compose.foundation.layout.Spacer(Modifier.padding(6.dp))
                PillRow(listOf("Day", "Week", "Month", "3 mo", "Custom"), 1) {}
                androidx.compose.foundation.layout.Spacer(Modifier.padding(6.dp))
                PillRow(listOf("Brekkie", "Lunch", "Dinner", "Snacks"), 0) {}
                androidx.compose.foundation.layout.Row(Modifier.padding(top = 12.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                    androidx.compose.material3.OutlinedButton(onClick = {}, modifier = Modifier.weight(1f)) { ButtonText("‹ Last") }
                    androidx.compose.material3.OutlinedButton(onClick = {}, modifier = Modifier.weight(1f)) { ButtonText("This week") }
                    androidx.compose.material3.OutlinedButton(onClick = {}, modifier = Modifier.weight(1f)) { ButtonText("Next ›") }
                }
                androidx.compose.foundation.layout.Row(Modifier.padding(top = 12.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
                    androidx.compose.material3.Button(onClick = {}, modifier = Modifier.weight(1f)) { ButtonText("Call 999") }
                    androidx.compose.material3.OutlinedButton(onClick = {}, modifier = Modifier.weight(1f)) { ButtonText("Emergency code") }
                }
            }
        }
    }

    private fun setup(step: Int) = shot("v2-setup-$step") {
        androidx.compose.runtime.CompositionLocalProvider(uk.matty77o.leanline.ui.LocalNav provides uk.matty77o.leanline.ui.Nav(),
            uk.matty77o.leanline.ui.LocalReducedMotion provides true) {
            uk.matty77o.leanline.ui.screens.SetupScreen(null, null, step) {} }
    }
    @Test fun setupWelcome() = setup(0)
    @Test fun setupYou() = setup(1)
    @Test fun setupBody() = setup(2)
    @Test fun setupGoals() = setup(4)
    @Test fun setupHealth() = setup(5)
    @Test fun setupReminders() = setup(8)

    /** The food pop-up, with made-up example values. */
    @Test fun foodPopup() = shot("v2-food-popup") {
        val food = uk.matty77o.leanline.data.FoodLogEntity(epochDay = 0, minuteOfDay = 15 * 60 + 5, meal = "SNACKS", foodId = null, name = "Example fruit sweets",
            grams = 20.0, kcal = 70.0, protein = 0.2, fat = 0.0, satFat = 0.0, carbs = 17.0, sugars = 11.0, fibre = 0.0, salt = 0.02)
        val t = uk.matty77o.leanline.engine.Targets(1800.0, 120.0, 60.0, 20.0, 180.0, 90.0, 30.0, 6.0, 2300.0, 500.0, 0.5, emptyList())
        androidx.compose.material3.Surface(Modifier.padding(horizontal = 40.dp, vertical = 24.dp), shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Box(Modifier.padding(24.dp)) { uk.matty77o.leanline.ui.screens.FoodNutritionContent(food, t) }
        }
    }

    private fun story(page: Int) = shot("v2-story-$page") {
        val st = uk.matty77o.leanline.engine.LemyStory.Story(uk.matty77o.leanline.engine.LemyStory.Kind.EVENING, "Lemy's evening insights", "Mon 4 Mar", listOf(
            uk.matty77o.leanline.engine.LemyStory.Page(uk.matty77o.leanline.engine.LemyStory.Tone.WELCOME, "🌙", "Good evening", "Evening, Sam", "Here's your day in numbers, what went well, and a plan for tomorrow."),
            uk.matty77o.leanline.engine.LemyStory.Page(uk.matty77o.leanline.engine.LemyStory.Tone.FOOD, "🍽️", "Today", "Within your target", "1,690 of 1,780 kcal. Protein was 96 g of 124 g.", "1,690", "of 1,780 kcal"),
            uk.matty77o.leanline.engine.LemyStory.Page(uk.matty77o.leanline.engine.LemyStory.Tone.WIN, "🏆", "What went well", "Today's wins", "", bullets = listOf("Stayed within your calories", "8,240 steps, a good active day", "Drinks target reached")),
            uk.matty77o.leanline.engine.LemyStory.Page(uk.matty77o.leanline.engine.LemyStory.Tone.OUTRO, "🐆", "That's your day", "Night, Sam", "See you in the morning.")))
        uk.matty77o.leanline.insights.StoryPlayer(st, {}, startPage = page, autoplay = false, still = true)
    }
    private fun wrapped(page: Int) = shot("v2-wrapped-$page") {
        val d = { m: Int, day: Int -> java.time.LocalDate.of(2030, m, day).toEpochDay() }
        val st = uk.matty77o.leanline.engine.LemyYear.story(uk.matty77o.leanline.engine.LemyYear.Input(
            2030, "Sam", d(11, 1), d(12, 20), 40, 310, 72_000.0, listOf("Example porridge" to 30, "Example chicken salad" to 18, "Example apple" to 12),
            "Breakfast", 1800.0, 28, 110.0, 120.0, 22.0, 0.1, 400_000L, 50, d(11, 14) to 15_200, 290.0, 20, 600.0, "Walking", 40,
            d(11, 1) to 80.0, d(12, 20) to 76.5, 7.1, d(11, 9) to 8.6, 90, "🙂" to "Good", 18, 85.0, false, null, null, "Have an egg at breakfast."))
        val i = when (page) { 0 -> 0; 1 -> st.pages.indexOfFirst { it.tone == uk.matty77o.leanline.engine.LemyStory.Tone.PERSONA }
            else -> st.pages.indexOfFirst { it.tone == uk.matty77o.leanline.engine.LemyStory.Tone.NEW_YEAR } }
        uk.matty77o.leanline.insights.StoryPlayer(st, {}, startPage = i, autoplay = false, still = true)
    }
    @Test fun wrappedStart() = wrapped(0)
    @Test fun wrappedTitle() = wrapped(1)
    @Test fun wrappedNewYear() = wrapped(2)
    @Test fun storyFood() = story(1)
    @Test fun storyWins() = story(2)
    @Test fun storyEnd() = story(3)

    // LemyPoints, with made-up example recipes.
    private fun lpRecipe(name: String, meal: String, kcal: Double, protein: Double, sat: Double, sugar: Double, fibre: Double, salt: Double,
                         stars: Double = 0.0, ratings: Int = 0, place: String? = null) =
        uk.matty77o.leanline.net.LemyPointsCloud.Recipe("u-$name", name, if (place != null) "@$place" else "English", meal, 2, 25,
            listOf("Chop everything.", "Cook for 20 minutes, stirring now and then.", "Season and serve."), "Sample cook", 0, 3, 0, false,
            listOf(uk.matty77o.leanline.net.LemyPointsCloud.Ingredient("Example chicken breast", 250.0,
                uk.matty77o.leanline.engine.Nutrients(kcal * 0.6, protein * 0.8, 2.0, sat * 0.5, 0.0, 0.0, 0.0, salt * 0.3)),
                uk.matty77o.leanline.net.LemyPointsCloud.Ingredient("Example mixed vegetables", 300.0,
                uk.matty77o.leanline.engine.Nutrients(kcal * 0.267, protein * 0.13, 1.0, sat * 0.33, 10.0, sugar * 0.67, fibre * 0.67, salt * 0.5))),
            stars, ratings)
    private val lpList = listOf(
        lpRecipe("Example chicken and vegetable stir-fry", "dinner", 420.0, 38.0, 2.0, 9.0, 7.0, 1.4, 4.6, 12),
        lpRecipe("Example lentil soup", "lunch", 300.0, 18.0, 0.8, 6.0, 9.0, 1.2, 4.2, 5),
        lpRecipe("Example quark with strawberries", "snack", 104.0, 15.0, 0.1, 10.0, 3.8, 0.1),
        lpRecipe("Example Greens soup", "lunch", 146.0, 10.0, 0.5, 3.8, 5.3, 1.6, place = "Pret"),
    )

    @Composable
    private fun LpHome() = androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(androidx.compose.ui.platform.LocalDensity.current.density, 1.3f)) {
        androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().padding(top = 24.dp)) {
            androidx.compose.material3.Text("LemyPoints", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            uk.matty77o.leanline.ui.screens.LpHero(0, 0.0, listOf("S", "S", "M", "T", "W", "T", "F").mapIndexed { i, d -> d to (i == 3 || i == 5) })
            uk.matty77o.leanline.ui.screens.LpSegmented(listOf("Lemy's", "Everyone's", "Yours"), 0) {}
            uk.matty77o.leanline.ui.screens.LpChipRow { listOf("All", "Breakfast", "Lunch", "Dinner", "Snack", "Eating out").forEachIndexed { i, l -> uk.matty77o.leanline.ui.screens.LpFilter(l, i == 0) {} } }
            androidx.compose.material3.Text("49 recipes · healthiest first", fontSize = androidx.compose.ui.unit.TextUnit(12f, androidx.compose.ui.unit.TextUnitType.Sp), color = Muted, modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp))
            lpList.chunked(2).forEach { uk.matty77o.leanline.ui.screens.LpTileRow(it) {} }
        }
    }

    @Composable
    private fun LpEveryone() = androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(androidx.compose.ui.platform.LocalDensity.current.density, 1.3f)) {
        androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().padding(top = 24.dp)) {
            uk.matty77o.leanline.ui.screens.LpHero(2, 9.0, listOf("S", "S", "M", "T", "W", "T", "F").mapIndexed { i, d -> d to (i > 3) })
            uk.matty77o.leanline.ui.screens.LpSegmented(listOf("Lemy's", "Everyone's", "Yours"), 1) {}
            uk.matty77o.leanline.ui.screens.LpSearch("", {}, "Search recipes, places or people")
            uk.matty77o.leanline.ui.screens.LpChipRow { listOf("Healthiest", "Top rated", "Newest", "Most cooked").forEachIndexed { i, l -> uk.matty77o.leanline.ui.screens.LpFilter(l, i == 0) {} } }
            uk.matty77o.leanline.ui.screens.LpEmpty("🥄", "Nothing shared yet", "Be the first: share a recipe from Yours.")
        }
    }
    @Config(qualifiers = "+night") @Test fun lpEveryoneDark() = shot("v2-lp-everyone-dark") { LpEveryone() }

    @Composable
    private fun LpDetail() = androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize().padding(top = 24.dp),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
        item { uk.matty77o.leanline.ui.screens.LpDetailHeader(lpList[0]) }
        item { AppCard { uk.matty77o.leanline.ui.screens.LpBreakdown(lpList[0]) } }
        item { AppCard { uk.matty77o.leanline.ui.screens.LpIngredients(lpList[0]) } }
        item { AppCard { uk.matty77o.leanline.ui.screens.LpMethod(lpList[0].steps, uk.matty77o.leanline.ui.screens.lpMealColour(lpList[0])) } }
    }

    private fun exampleProduct(name: String, brand: String, kcal: Double, protein: Double, fat: Double, sat: Double, carbs: Double, sugar: Double, fibre: Double, salt: Double) =
        uk.matty77o.leanline.net.FoundProduct("2030000000000", name, brand, "400 g", "1 bowl (45 g)", 45.0, false, false, kcal, protein, fat, sat, carbs, sugar, fibre, salt, null,
            true, false, emptyList(), null, null, listOf("en:cereals"))

    @Composable
    private fun Compare(both: Boolean) = androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize().padding(top = 24.dp)) {
        val a = exampleProduct("Example oat cereal", "Sample Foods", 372.0, 11.2, 7.0, 1.2, 60.1, 8.4, 9.0, 0.05)
        val b = exampleProduct("Example honey hoops", "Sample Mills", 390.0, 7.9, 3.4, 0.9, 78.0, 24.5, 5.1, 0.6)
        item { uk.matty77o.leanline.ui.Tools.Compare.let { look ->
            Column(Modifier.padding(start = 26.dp, bottom = 12.dp)) {
                uk.matty77o.leanline.ui.ToolEmoji(look, 64.dp, androidx.compose.foundation.shape.RoundedCornerShape(22.dp))
                androidx.compose.material3.Text("Compare products", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.padding(top = 14.dp))
            } } }
        item { uk.matty77o.leanline.ui.screens.CompareSlots(listOf(a, if (both) b else null), 1) {} }
        if (both) item { uk.matty77o.leanline.ui.screens.CompareTable(a, b) }
        else item { uk.matty77o.leanline.ui.screens.CompareSearch(1, "honey hoops", {}, false, null, listOf(b, exampleProduct("Example multigrain hoops", "Sample Mills", 381.0, 8.1, 3.9, 0.8, 74.0, 19.0, 6.4, 0.5)), {}, {}) }
    }
    @Config(qualifiers = "+night") @Test fun compareSearchDark() = shot("v2-compare-search-dark") { Compare(false) }
    @Config(qualifiers = "+night") @Test fun compareTableDark() = shot("v2-compare-table-dark") { Compare(true) }
    @Test fun compareTableLight() = shot("v2-compare-table-light") { Compare(true) }

    @Composable
    private fun FoodToolsSheet() = Column(Modifier.fillMaxSize().padding(20.dp).padding(top = 40.dp)) {
        val T = uk.matty77o.leanline.ui.Tools
        androidx.compose.foundation.layout.Row(Modifier.padding(bottom = 24.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
            listOf(T.Planner to "Planner", T.Shopping to "Shopping", T.EatingOut to "Eating out", T.More to "More").forEach { (l, n) ->
                uk.matty77o.leanline.ui.ToolTile(l, n, Modifier.weight(1f), height = 100.dp) {} }
        }
        androidx.compose.material3.Text("Food tools", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 14.dp))
        uk.matty77o.leanline.ui.ToolGrid(listOf(T.Snap to "Snap a meal", T.TakeawayOrder to "Takeaway order", T.LemyPoints to "LemyPoints",
            T.MealExercise to "Meal & exercise", T.RecipeIdeas to "Recipe ideas", T.FoodInsights to "Food insights", T.Habits to "Habits",
            T.MealPlan to "Meal plan", T.TakeawayNight to "Takeaway night", T.RecipeLink to "Recipe from a link", T.Compare to "Compare products",
            T.UkFoods to "UK foods", T.SnackGames to "Snack games")) {}
    }
    @Config(qualifiers = "+night") @Test fun foodToolsDark() = shot("v2-food-tools-dark") { FoodToolsSheet() }
    @Test fun foodToolsLight() = shot("v2-food-tools-light") { FoodToolsSheet() }

    @Composable
    private fun AddFoodButtons(scale: Float) = androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(androidx.compose.ui.platform.LocalDensity.current.density, scale)) {
        Column(Modifier.fillMaxSize().padding(top = 40.dp)) {
            androidx.compose.material3.Text("Add to dinner", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.padding(horizontal = 26.dp, vertical = 12.dp))
            TonalPillButton(onClick = {}, modifier = androidx.compose.ui.Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp)) { androidx.compose.material3.Text("Snap your food (set up AI photos first)", textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
            AdaptiveRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                val pad = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                OutlinePillButton(onClick = {}, contentPadding = pad) { androidx.compose.material3.Text("New recipe") }
                OutlinePillButton(onClick = {}, contentPadding = pad) { androidx.compose.material3.Text("Your recipes") }
                OutlinePillButton(onClick = {}, contentPadding = pad) { androidx.compose.material3.Text("LemyPoints") }
            }
        }
    }
    @Config(qualifiers = "+night") @Test fun addFoodButtonsNormal() = shot("v2-addfood-buttons-normal") { AddFoodButtons(1f) }
    @Config(qualifiers = "w360dp-h740dp-night-xxhdpi") @Test fun addFoodButtonsBigText() = shot("v2-addfood-buttons-bigtext") { AddFoodButtons(1.3f) }
    @Config(qualifiers = "w320dp-h640dp-night-xhdpi") @Test fun addFoodButtonsSmallPhone() = shot("v2-addfood-buttons-smallphone") { AddFoodButtons(1.5f) }

    @Test fun lpHomeLight() = shot("v2-lp-home-light") { LpHome() }
    @Config(qualifiers = "+night") @Test fun lpHomeDark() = shot("v2-lp-home-dark") { LpHome() }
    @Test fun lpDetailLight() = shot("v2-lp-recipe-light") { LpDetail() }
    @Config(qualifiers = "+night") @Test fun lpDetailDark() = shot("v2-lp-recipe-dark") { LpDetail() }

    @Test fun sugarRings() = shot("v2-rings-sugar") {
        val h = hero.copy(sugars = 18.0, sugarsT = 30.0, fibre = 14.0, fibreT = 30.0,
            layout = uk.matty77o.leanline.engine.TodayRings.Layout(uk.matty77o.leanline.engine.TodayRings.Metric.SUGARS,
                listOf(uk.matty77o.leanline.engine.TodayRings.Metric.CARBS, uk.matty77o.leanline.engine.TodayRings.Metric.CALORIES),
                listOf(uk.matty77o.leanline.engine.TodayRings.Metric.PROTEIN, uk.matty77o.leanline.engine.TodayRings.Metric.FIBRE, uk.matty77o.leanline.engine.TodayRings.Metric.WATER)))
        androidx.compose.foundation.layout.Column { CalorieHero(h); DailyRings(h, {}, {}) }
    }

    @Test fun moveHowTo() = shot("v2-move-howto") {
        androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize()) { uk.matty77o.leanline.lock.MoveHowTo(uk.matty77o.leanline.lock.Move.BURPEES, {}, still = true) }
    }

    @Test fun todayLight() = shot("v2-today-light") { Today() }
    @Config(qualifiers = "+night") @Test fun todayDark() = shot("v2-today-dark") { Today() }
    @Test fun moveLight() = shot("v2-move-light") { Move() }
    @Config(qualifiers = "+night") @Test fun moveDark() = shot("v2-move-dark") { Move() }
    @Config(qualifiers = "+night") @Test fun moveSugarFocus() = shot("v2-move-sugar") {
        WithBar(Tab.MOVE) { MoveContent(move.copy(focus = uk.matty77o.leanline.engine.TodayRings.Metric.SUGARS), {}, {}, {}, {}, {}, {}, {}) } }

    @Composable
    private fun Pop(title: String?, body: @Composable () -> Unit, confirm: String = "Save", dismiss: String? = "Cancel") =
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.45f)).padding(12.dp),
            contentAlignment = androidx.compose.ui.Alignment.Center) {
            LemyDialogCard(title = title?.let { t -> { androidx.compose.material3.Text(t) } }, text = body,
                confirmButton = { DialogPill(danger = false, onClick = {}) { androidx.compose.material3.Text(confirm) } },
                dismissButton = dismiss?.let { d -> { DialogPill(danger = false, onClick = {}) { androidx.compose.material3.Text(d) } } })
        }

    private val day = 20_816L
    @Composable private fun StepsSleep() = Pop("Steps and sleep", {
        uk.matty77o.leanline.ui.screens.StepsSleepBody(day, "2221", {}, 595, {},
            listOf(8200.0, 11_400.0, null, 6400.0, 9900.0, 12_800.0), listOf(7.5, 6.2, 8.1, null, 7.0, 9.4))
    }, dismiss = "Use Health Connect")
    @Test fun popStepsSleep() = shot("pop-steps-sleep") { StepsSleep() }
    @Config(qualifiers = "+night") @Test fun popStepsSleepDark() = shot("pop-steps-sleep-dark") { StepsSleep() }
    @Config(qualifiers = "+night") @Test fun popWeigh() = shot("pop-weigh-dark") { Pop("Log weigh-in", {
        Column {
            NumberDial("Weight", "92.4", {}, "kg", OneUi.Blue, step = 0.1, decimals = 1, hint = "−0.60 kg since last")
            MiniTrend(listOf(95.1, 94.8, 94.9, 94.2, 93.8, 93.9, 93.3, 93.0, 92.4), OneUi.Blue, caption = "Your last 8 weigh-ins", modifier = Modifier.padding(top = 12.dp))
            androidx.compose.foundation.layout.Row(Modifier.padding(top = 12.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
                NumberTile("Body fat (optional)", "", {}, "%", OneUi.Orange, Modifier.weight(1f))
                NumberTile("Waist", "98", {}, "cm", OneUi.Green, Modifier.weight(1f), hint = "last 99 cm")
            }
        }
    }) }
    @Test fun popSpoons() = shot("pop-result") { Pop("Spoons to grams", {
        Column { NumberDial("How many", "1.5", {}, "spoons", OneUi.Blue, step = 0.5, decimals = 1)
            androidx.compose.foundation.layout.Spacer(Modifier.padding(top = 10.dp))
            ResultPanel("≈ 6.3 g", "Sugar · level", OneUi.Green) }
    }, confirm = "Use 6 g") }

    @Config(qualifiers = "+night") @Test fun popMeal() = shot("pop-meal-dark") {
        val items = listOf(
            uk.matty77o.leanline.data.FoodLogEntity(epochDay = day, minuteOfDay = 729, meal = "LUNCH", foodId = null, name = "Example multiseed bread", grams = 100.0, kcal = 270.0, protein = 10.0, fat = 5.0, satFat = 0.8, carbs = 42.0, sugars = 3.0, fibre = 6.0, salt = 0.9),
            uk.matty77o.leanline.data.FoodLogEntity(epochDay = day, minuteOfDay = 729, meal = "LUNCH", foodId = null, name = "Example ham slices", grams = 18.0, kcal = 19.0, protein = 3.5, fat = 0.4, satFat = 0.1, carbs = 0.5, sugars = 0.4, fibre = 0.0, salt = 0.4),
            uk.matty77o.leanline.data.FoodLogEntity(epochDay = day, minuteOfDay = 731, meal = "LUNCH", foodId = null, name = "Example corn chips", grams = 30.0, kcal = 144.0, protein = 2.0, fat = 7.0, satFat = 0.7, carbs = 18.0, sugars = 0.5, fibre = 1.2, salt = 0.3))
        val t = uk.matty77o.leanline.engine.Targets(2050.0, 120.0, 68.0, 20.0, 230.0, 90.0, 30.0, 6.0, 2550.0, 500.0, 0.5, emptyList())
        Pop(null, {
            Column {
                uk.matty77o.leanline.ui.screens.FoodNutritionContent(uk.matty77o.leanline.ui.screens.mealTotal(uk.matty77o.leanline.engine.Meal.LUNCH, items), t, subtitle = "3 items · 148 g · 12:09–12:11")
                uk.matty77o.leanline.ui.screens.MealBreakdown(items, OneUi.Green)
            }
        }, confirm = "Close", dismiss = null)
    }
}
