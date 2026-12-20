package uk.matty77o.leanline.engine

import uk.matty77o.leanline.engine.HealthProfile.Equipment
import uk.matty77o.leanline.engine.HealthProfile.Experience
import uk.matty77o.leanline.engine.HealthProfile.Goal

/**
 * A weekly exercise plan built from goals, experience, days available, equipment and health. Based on the UK Chief
 * Medical Officers' guidelines (150 minutes of moderate activity and strength work on 2 days a week) and common
 * resistance-training practice (about 10–20 hard sets per muscle group a week, progressive overload, rest days).
 */
object ExercisePlanner {
    enum class Group(val label: String) { LEGS("Legs (squat)"), HINGE("Hips and hamstrings"), PUSH("Chest (push)"), PULL("Back (pull)"), SHOULDERS("Shoulders"), CORE("Core") }

    data class Move(val name: String, val group: Group, val needs: Equipment?, val gym: Boolean = false, val lowImpact: Boolean = true)
    data class Item(val name: String, val prescription: String, val group: Group? = null)
    data class Day(val title: String, val items: List<Item>, val rest: Boolean = false)
    data class Plan(val headline: String, val why: String, val days: List<Day>, val weeklyTargets: List<String>,
                    val progression: List<String>, val safety: List<String>, val modifications: List<String>)

    /** Best option first for each group; the first one the person has the kit for is used. */
    private val LIBRARY = listOf(
        Move("Barbell back squat", Group.LEGS, Equipment.BARBELL, lowImpact = false), Move("Leg press", Group.LEGS, Equipment.MACHINES, gym = true),
        Move("Goblet squat", Group.LEGS, Equipment.DUMBBELLS), Move("Goblet squat (kettlebell)", Group.LEGS, Equipment.KETTLEBELL),
        Move("Banded squat", Group.LEGS, Equipment.BANDS), Move("Bodyweight squat (or sit-to-stand from a chair)", Group.LEGS, null),
        Move("Romanian deadlift", Group.HINGE, Equipment.BARBELL), Move("Dumbbell Romanian deadlift", Group.HINGE, Equipment.DUMBBELLS),
        Move("Kettlebell swing", Group.HINGE, Equipment.KETTLEBELL, lowImpact = false), Move("Band good morning", Group.HINGE, Equipment.BANDS),
        Move("Glute bridge", Group.HINGE, null),
        Move("Bench press", Group.PUSH, Equipment.BARBELL), Move("Chest press machine", Group.PUSH, Equipment.MACHINES, gym = true),
        Move("Dumbbell bench or floor press", Group.PUSH, Equipment.DUMBBELLS), Move("Band chest press", Group.PUSH, Equipment.BANDS),
        Move("Press-ups (on a wall or worktop to make them easier)", Group.PUSH, null),
        Move("Barbell row", Group.PULL, Equipment.BARBELL), Move("Lat pulldown or seated row", Group.PULL, Equipment.MACHINES, gym = true),
        Move("One-arm dumbbell row", Group.PULL, Equipment.DUMBBELLS), Move("Band row", Group.PULL, Equipment.BANDS),
        Move("Back extension (superman) on the floor", Group.PULL, null),
        Move("Overhead press", Group.SHOULDERS, Equipment.BARBELL), Move("Shoulder press machine", Group.SHOULDERS, Equipment.MACHINES, gym = true),
        Move("Dumbbell shoulder press", Group.SHOULDERS, Equipment.DUMBBELLS), Move("Band overhead press", Group.SHOULDERS, Equipment.BANDS),
        Move("Pike press-up (or wall slides)", Group.SHOULDERS, null),
        Move("Plank", Group.CORE, null), Move("Dead bug", Group.CORE, null), Move("Side plank", Group.CORE, null)
    )

    fun moveFor(group: Group, h: HealthProfile, low: Boolean): Move {
        val kit = h.equipment + (if (h.gym == true) setOf(Equipment.BARBELL, Equipment.MACHINES, Equipment.DUMBBELLS) else emptySet())
        return LIBRARY.filter { it.group == group && (it.needs == null || it.needs in kit) && (!low || it.lowImpact) }.firstOrNull()
            ?: LIBRARY.first { it.group == group && it.needs == null }
    }

    fun plan(h: HealthProfile, legacyInsulin: Boolean = false, typicalSteps: Int? = null): Plan {
        val g = h.goals
        val exp = h.experience ?: Experience.BEGINNER
        val days = (h.exerciseDaysPerWeek ?: when (exp) { Experience.BEGINNER -> 3; Experience.INTERMEDIATE -> 4; Experience.ADVANCED -> 5 }).coerceIn(2, 6)
        val muscle = Goal.BUILD_MUSCLE in g || Goal.BUILD_STRENGTH in g || Goal.RECOMPOSITION in g
        val strengthFocus = Goal.BUILD_STRENGTH in g
        val cardio = Goal.CARDIO_FITNESS in g || Goal.ENDURANCE in g
        val low = h.limitations.isNotBlank()
        val sets = when (exp) { Experience.BEGINNER -> "2–3"; Experience.INTERMEDIATE -> "3–4"; Experience.ADVANCED -> "4" }
        val reps = if (strengthFocus) "4–6" else "8–12"
        fun lift(group: Group) = moveFor(group, h, low).let { Item(it.name, "$sets sets × $reps reps", group) }
        fun core() = moveFor(Group.CORE, h, low).let { Item(it.name, "2–3 × 20–40 seconds", Group.CORE) }
        val walk = Item("Brisk walk", if (typicalSteps != null && typicalSteps < 6000) "20–30 min (build up from your usual ${typicalSteps} steps)" else "30–45 min")
        val cardioName = when {
            HealthProfile.ExercisePref.CYCLING in h.exercisePrefs || Equipment.BIKE in h.equipment -> "Cycling"
            HealthProfile.ExercisePref.SWIMMING in h.exercisePrefs -> "Swimming"
            HealthProfile.ExercisePref.RUNNING in h.exercisePrefs && !low -> "Running (or run/walk intervals)"
            Equipment.TREADMILL in h.equipment -> "Treadmill walk or jog"
            else -> "Brisk walk"
        }

        val fullBody = Day("Full body", listOf(lift(Group.LEGS), lift(Group.PUSH), lift(Group.PULL), lift(Group.HINGE), core()))
        val upper = Day("Upper body", listOf(lift(Group.PUSH), lift(Group.PULL), lift(Group.SHOULDERS), core()))
        val lower = Day("Lower body", listOf(lift(Group.LEGS), lift(Group.HINGE), core()))
        val push = Day("Push", listOf(lift(Group.PUSH), lift(Group.SHOULDERS), core()))
        val pull = Day("Pull", listOf(lift(Group.PULL), lift(Group.HINGE)))
        val legs = Day("Legs", listOf(lift(Group.LEGS), lift(Group.HINGE), core()))
        val easyCardio = Day("Cardio", listOf(Item(cardioName, "20–40 min at a pace where you can talk but not sing")))
        val longCardio = Day("Longer cardio", listOf(Item(cardioName, "Your longest session of the week; add about 10 % each week")))
        val intervals = Day("Intervals", listOf(Item(cardioName, "Warm up, then 6–8 × 1 min harder / 2 min easy")))
        val rest = Day("Rest or gentle walk", listOf(Item("Walk, stretch or mobility", "Recovery: muscles grow between sessions")), rest = true)

        val (headline, why, week) = when {
            muscle -> {
                val split = when {
                    days <= 3 -> List(days) { fullBody }
                    days == 4 -> listOf(upper, lower, upper, lower)
                    else -> listOf(push, pull, legs, upper, lower, push).take(days)
                }
                val withCardio = if (cardio || Goal.LOSE_WEIGHT in g || Goal.RECOMPOSITION in g) split + easyCardio else split
                Triple(if (strengthFocus) "Strength programme" else "Muscle-building programme",
                    when {
                        days <= 3 -> "Full-body sessions $days times a week hit every muscle often enough to grow, which suits ${exp.label.lowercase()}."
                        days == 4 -> "An upper/lower split lets each muscle train twice a week with time to recover."
                        else -> "A push/pull/legs split spreads the work over $days days so each session stays manageable."
                    } + if (Goal.RECOMPOSITION in g) " Lifting tells your body to keep muscle while you lose fat." else "",
                    withCardio)
            }
            cardio -> Triple(if (Goal.ENDURANCE in g) "Endurance plan" else "Heart and lung fitness plan",
                "Mostly easy sessions with one longer and (once you're used to it) one harder session is how fitness builds safely. Strength twice a week protects joints.",
                (listOf(easyCardio, fullBody, if (exp == Experience.BEGINNER) easyCardio else intervals, longCardio, fullBody).take(days.coerceAtLeast(3))))
            Goal.LOSE_WEIGHT in g -> Triple("Weight-loss activity plan",
                "Walking and cardio burn energy; strength sessions help you keep muscle so more of what you lose is fat.",
                listOf(easyCardio, fullBody, easyCardio, fullBody, longCardio, easyCardio).take(days))
            Goal.MAINTAIN_AFTER_LOSS in g || Goal.MAINTAIN in g -> Triple("Maintenance plan",
                "Staying active is one of the strongest habits for keeping weight off. Pick sessions you enjoy so they last.",
                listOf(fullBody, easyCardio, fullBody, longCardio).take(days))
            else -> Triple("General fitness plan",
                "A mix of cardio, strength and mobility covers the UK guidelines for health.",
                listOf(easyCardio, fullBody, Day("Mobility", listOf(Item("Stretching or yoga", "15–20 min"))), fullBody, easyCardio).take(days))
        }
        val weekDays = buildList {
            addAll(week)
            while (size < 7) add(rest)
        }.let { interleaveRest(it) }

        val targets = buildList {
            add("At least 150 minutes of moderate activity a week (UK guidelines), or 75 minutes of vigorous.")
            add("Strength work on at least 2 days a week.")
            if (muscle) add("Aim for about 10–20 hard sets per muscle group each week; Leanline counts your logged sets.")
            add("Daily steps: " + (typicalSteps?.let { if (it < 8000) "build from about $it towards 8,000+ by adding 1,000 a fortnight" else "keep around $it or more" } ?: "aim for 8,000+"))
        }
        val progression = buildList {
            if (muscle) {
                add("Double progression: when you hit the top of the rep range on every set, add a little weight (about 2.5–5 %) next time.")
                add("Leave 1–3 reps in the tank on most sets; form first.")
                add("Rest 1–3 minutes between hard sets.")
            }
            add("Increase total activity gradually, about 10 % a week.")
            if (exp == Experience.BEGINNER) add("For the first 2–3 weeks, keep everything easy while you learn the moves.")
        }
        val safety = buildList {
            if (h.hypoRisk(legacyInsulin)) {
                add("Check your glucose before, during (for longer sessions) and after exercise, and carry fast-acting carbs.")
                add("Know the signs of a low: shaking, sweating, hunger, confusion. Stop and treat it straight away.")
                add("Lows can happen hours later, including overnight, after more or harder exercise than usual.")
                if (h.diabetes == HealthProfile.Diabetes.TYPE1) add("Diabetes UK advice: if your glucose is high and you have ketones, don't exercise until they've cleared.")
                if (h.type1.exerciseHypos == true) add("You've said exercise often causes you lows: plan sessions with your diabetes team's advice.")
                add("Leanline won't suggest changes to insulin or carbs for exercise. Your diabetes team can help you plan that.")
            } else if (h.diabetes == HealthProfile.Diabetes.TYPE2 || h.diabetes == HealthProfile.Diabetes.PREDIABETES) {
                add("A 10–15 minute walk after meals can help lower the rise in glucose after eating.")
                add("Both cardio and strength training improve how your body uses insulin.")
            }
            if (h.pregnant) add("In pregnancy, keep to activity your midwife is happy with and avoid lying flat on your back for long after 16 weeks.")
            if (h.conditions.isNotBlank()) add("You've recorded health conditions: check with your GP before starting anything much harder than you do now.")
            add("Stop if you feel chest pain, faintness or unusual breathlessness, and get medical advice.")
        }
        val mods = if (!low) emptyList() else listOf(
            "You've told us about: ${h.limitations.trim()}. Moves above are the lower-impact versions.",
            "Swap anything that hurts for a seated or supported version (chair sit-to-stands, wall press-ups, exercise bike).",
            "A physiotherapist can tailor a plan to your limitation."
        )
        return Plan(headline, why, weekDays, targets, progression, safety, mods)
    }

    /** Spreads rest days out so hard days aren't back to back where possible. */
    private fun interleaveRest(days: List<Day>): List<Day> {
        val work = days.filter { !it.rest }.toMutableList(); val rests = days.filter { it.rest }.toMutableList()
        val out = mutableListOf<Day>()
        while (work.isNotEmpty() || rests.isNotEmpty()) {
            if (work.isNotEmpty()) out += work.removeAt(0)
            if (rests.isNotEmpty() && (rests.size >= work.size || out.size % 2 == 1)) out += rests.removeAt(0)
        }
        return out.take(7)
    }

    /** Weekly hard sets per muscle group from logged strength work. */
    fun weeklySets(logs: List<Pair<String, Int>>): Map<Group, Int> =
        logs.groupBy { (g, _) -> Group.entries.firstOrNull { it.name == g } }.filterKeys { it != null }
            .map { (g, l) -> g!! to l.sumOf { it.second } }.toMap()

    /** Estimated one-rep max (Epley), for tracking strength over time. Labelled as an estimate wherever shown. */
    fun e1rm(weightKg: Double, reps: Int) = if (reps <= 1) weightKg else weightKg * (1 + reps / 30.0)
}
