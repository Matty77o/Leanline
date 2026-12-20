package uk.matty77o.leanline.engine

import uk.matty77o.leanline.engine.HealthProfile.DietPref
import uk.matty77o.leanline.engine.HealthProfile.EnergyMode
import uk.matty77o.leanline.engine.HealthProfile.Goal

/**
 * Personal recommendations from the profile, the food diary, weight change and exercise. Each one says why it's being
 * made. Nothing here prescribes insulin or medication, and blood-glucose framing only appears for people it applies to.
 */
object Recommender {
    data class Input(
        val health: HealthProfile,
        val targets: Targets,
        val loggedDays: Int,                // days with food logged in the last 7
        val avgKcal: Double?, val avgProtein: Double?, val avgFibre: Double?, val avgSugars: Double?, val avgSatFat: Double?, val avgSalt: Double?,
        val avgCarbs: Double?,
        val kgPerWeek: Double?,             // negative = losing
        val weeksOfData: Int,
        val weightKg: Double,
        val exerciseSessions7: Int,
        val strengthSets7: Int,
        val avgSteps: Double?,
        val typicalSteps: Int,
        val legacyInsulin: Boolean = false
    )
    data class Rec(val id: String, val title: String, val why: String, val actions: List<String>, val priority: Int)

    fun make(i: Input): List<Rec> {
        val h = i.health; val t = i.targets; val out = mutableListOf<Rec>()
        val enough = i.loggedDays >= 3
        val loss = i.kgPerWeek?.let { -it }                         // positive = losing
        val muscle = Goal.BUILD_MUSCLE in h.goals || Goal.BUILD_STRENGTH in h.goals || Goal.RECOMPOSITION in h.goals

        // Protein
        if (enough && i.avgProtein != null && i.avgProtein < 0.85 * t.protein) {
            val why = when {
                muscle -> "You're building or keeping muscle, and protein is what it's built from."
                t.mode == EnergyMode.LOSE -> "In a calorie deficit, enough protein helps you keep muscle and feel fuller."
                else -> "Protein helps keep you full and supports muscles as you get older."
            }
            out += Rec("protein", "Protein's been short: ${f0(i.avgProtein)} g a day vs ${f0(t.protein)} g",
                "$why You've averaged ${f0(i.avgProtein)} g over ${i.loggedDays} logged days.",
                listOf("Add a protein food to each meal: " + proteinFoods(h).take(6).joinToString(", ") + ".",
                    "Spread it out: three or four meals with some protein each beats one big serving."), if (muscle) 1 else 2)
        }
        // Fibre
        if (enough && i.avgFibre != null && i.avgFibre < 0.7 * t.fibre) {
            out += Rec("fibre", "Fibre: ${f0(i.avgFibre)} g a day vs the UK's 30 g",
                "Fibre keeps you full for longer and is good for your gut and heart" +
                    (if (h.glucoseRelevant) ", and it slows how quickly carbs reach your blood." else "."),
                listOf("Easy adds: " + fibreFoods(h).take(6).joinToString(", ") + ".", "Add one at a time and drink a bit more water as you do."), 3)
        }
        // Rate of change, by goal
        when (t.mode) {
            EnergyMode.LOSE, EnergyMode.RECOMPOSITION -> {
                if (loss != null && i.weeksOfData >= 2 && (loss > 1.0 || loss > 0.01 * i.weightKg)) out += Rec("too_fast",
                    "You're losing faster than planned (${f1(loss)} kg a week)",
                    "Losing more than about 1 kg (or 1 % of your weight) a week makes it harder to keep muscle and to stick with it.",
                    listOf("Check you're eating up to your calorie target, especially protein.", "If it carries on, review your target with Leanline's settings or your GP."), 1)
            }
            EnergyMode.MAINTAIN, EnergyMode.MAINTAIN_AFTER_LOSS -> {
                if (loss != null && i.weeksOfData >= 2 && loss > 0.25) out += Rec("maint_losing",
                    "You're still losing (${f1(loss)} kg a week) on maintenance",
                    "You've chosen to maintain, so there's no need to keep losing.",
                    listOf("Add about 100–150 kcal a day (a yoghurt, a slice of toast or a handful of nuts) and watch for two weeks."), 2)
                if (loss != null && i.weeksOfData >= 2 && loss < -0.25) out += Rec("maint_gaining",
                    "Weight's creeping up (${f1(-loss)} kg a week)",
                    "Small ups and downs are normal, but a steady rise over a few weeks is worth catching early.",
                    listOf("Look at portion sizes and snacks over the last fortnight.", "Keep weighing the same way (empty stomach, after the toilet) so the trend is fair."), 2)
                out += Rec("maint_no_deficit", "Maintenance: no deficit needed",
                    if (t.mode == EnergyMode.MAINTAIN_AFTER_LOSS) "You've done the hard part. Keeping it off is about steady habits, not dieting."
                    else "You're aiming to stay the same, so targets are at maintenance.",
                    listOf("Weigh in a few times a week; judge by the weekly average, not one day.", "Keep protein and activity up: they help most with keeping weight off."), 6)
            }
            EnergyMode.LEAN_GAIN -> {
                if (loss != null && i.weeksOfData >= 3 && loss >= 0) out += Rec("gain_none", "You're not gaining yet",
                    "To build muscle with a surplus, weight should creep up slowly.", listOf("Add about 100–150 kcal a day, mostly carbs around training."), 2)
                if (loss != null && i.weeksOfData >= 2 && -loss > 0.005 * i.weightKg) out += Rec("gain_fast", "Gaining a bit quickly (${f1(-loss)} kg a week)",
                    "Faster gain is mostly fat. About 0.25–0.5 % of your weight a week is plenty.", listOf("Trim about 100–150 kcal a day."), 2)
            }
        }
        // Strength for muscle goals
        if (muscle && i.strengthSets7 < 20) out += Rec("strength",
            if (i.strengthSets7 == 0) "No strength sessions logged this week" else "Only ${i.strengthSets7} strength sets this week",
            "Muscle grows when it's trained. About 10–20 hard sets per muscle group a week is a good range.",
            listOf("Follow the plan on the Move tab and log your sets so Leanline can track each muscle group."), 2)
        // Activity
        if (i.exerciseSessions7 >= 3 || (i.avgSteps != null && i.avgSteps > i.typicalSteps * 1.3))
            out += Rec("active", "You've been active this week",
                "Your daily targets already go up on days you do more, so eat to your target rather than cutting back.",
                listOf(if (muscle) "Have some carbs and protein within a few hours of training." else "Drink a bit more on active days."), 5)
        // Diet quality
        if (enough && i.avgSatFat != null && i.avgSatFat > t.satFat * 1.2) out += Rec("satfat", "Saturated fat's been high",
            "Too much saturated fat raises cholesterol. The UK guide is under about 30 g (men) or 20 g (women) a day.",
            listOf("Swap butter for a spread or oil, choose leaner meats, and go easy on cheese, pastries and processed meat."), 4)
        if (enough && i.avgSalt != null && i.avgSalt > 6.5) out += Rec("salt", "Salt's averaged ${f1(i.avgSalt)} g a day",
            "The UK limit is 6 g; high salt raises blood pressure.", listOf("Check labels on bread, sauces and ready meals; season with herbs, lemon or pepper."), 4)
        // Diabetes-specific education (never dosing)
        when (h.diabetes) {
            HealthProfile.Diabetes.TYPE2, HealthProfile.Diabetes.PREDIABETES -> if (enough && i.avgSugars != null && i.avgSugars > t.sugars)
                out += Rec("t2_carbs", "Carb quality and meal make-up",
                    "With ${h.diabetes.label.lowercase()}, the type and amount of carbs and what they're eaten with affects glucose. Your sugars have averaged ${f0(i.avgSugars)} g.",
                    listOf("Build meals around veg and protein, then add a portion of slower carbs (wholegrains, beans, lentils).",
                        "Swap sugary drinks and snacks for lower-sugar ones.",
                        if (h.type2.advisedDiet.isNotBlank()) "Keep following the advice you were given: ${h.type2.advisedDiet}." else "Your GP or dietitian can tailor this to you."), 2)
            HealthProfile.Diabetes.TYPE1 -> if (h.type1.carbCounting == true && enough)
                out += Rec("t1_carbs", "Carb counting check",
                    "You carb count, so accurate carb numbers in your diary help you and your team spot patterns.",
                    listOf("Scan barcodes or weigh foods where you can; restaurant and homemade carbs are the hardest to judge.",
                        "Leanline shows carbs on every food but never suggests insulin doses or ratio changes: those stay with your diabetes team."), 4)
            else -> {}
        }
        if (h.pregnancyRelated) out += Rec("pregnancy", "Pregnancy or breastfeeding",
            "Calorie deficits aren't set while you're pregnant or breastfeeding.", listOf("Follow your midwife's and GP's advice on eating and supplements."), 1)
        return out.sortedBy { it.priority }
    }

    fun proteinFoods(h: HealthProfile): List<String> {
        val vegan = DietPref.VEGAN in h.diet; val veggie = vegan || DietPref.VEGETARIAN in h.diet
        val pesc = DietPref.PESCATARIAN in h.diet; val noDairy = vegan || DietPref.DAIRY_FREE in h.diet
        val all = buildList {
            if (!veggie && !pesc) addAll(listOf("chicken or turkey breast", "lean mince"))
            if (!veggie) addAll(listOf("tinned tuna or salmon", "prawns"))
            if (!vegan) add("eggs")
            if (!noDairy) addAll(listOf("Greek yoghurt or skyr", "cottage cheese", "milk"))
            addAll(listOf("lentils", "chickpeas or beans", "tofu", "edamame"))
            if (noDairy) addAll(listOf("soya yoghurt", "soya milk"))
            if (DietPref.GLUTEN_FREE !in h.diet && vegan) add("seitan")
        }
        return all.filterNot { allergic(h, it) }
    }

    fun fibreFoods(h: HealthProfile): List<String> {
        val gf = DietPref.GLUTEN_FREE in h.diet
        return listOf(if (gf) "gluten-free oats" else "porridge oats", if (gf) "brown rice" else "wholemeal bread", "beans or lentils", "chickpeas",
            "berries", "apples or pears with the skin on", "frozen peas", "potatoes with skins", if (gf) "quinoa" else "wholewheat pasta", "seeds such as linseed or chia", "nuts")
            .filterNot { allergic(h, it) }
    }

    private val ALLERGEN_WORDS = mapOf("egg" to listOf("egg"), "fish" to listOf("tuna", "salmon"), "shellfish" to listOf("prawn"),
        "prawn" to listOf("prawn"), "nut" to listOf("nuts"), "peanut" to listOf("nuts"), "soy" to listOf("soya", "tofu", "edamame"),
        "milk" to listOf("yoghurt", "milk", "cheese"), "dairy" to listOf("yoghurt", "milk", "cheese"), "lactose" to listOf("milk", "cheese"),
        "gluten" to listOf("wholemeal", "wholewheat", "seitan"), "wheat" to listOf("wholemeal", "wholewheat", "seitan"), "sesame" to listOf("seeds"),
        "legume" to listOf("lentil", "chickpea", "bean", "edamame", "peas"))

    private fun allergic(h: HealthProfile, food: String): Boolean {
        val txt = (h.allergies + " " + h.intolerances + " " + h.dislikes).lowercase()
        if (txt.isBlank()) return false
        return ALLERGEN_WORDS.any { (k, words) -> txt.contains(k) && words.any { food.lowercase().contains(it) } } ||
            h.dislikes.lowercase().split(',', ';', '\n').map { it.trim() }.filter { it.length > 2 }.any { food.lowercase().contains(it) }
    }

    private fun f0(v: Double) = String.format(java.util.Locale.UK, "%.0f", v)
    private fun f1(v: Double) = String.format(java.util.Locale.UK, "%.1f", v)
}
