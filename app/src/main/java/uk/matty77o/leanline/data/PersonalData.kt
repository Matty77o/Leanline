package uk.matty77o.leanline.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uk.matty77o.leanline.engine.DayData
import uk.matty77o.leanline.engine.WeighContext
import java.time.Instant
import java.time.LocalDate

/** Builds day-by-day summaries of the person's own records (food, sleep, steps, water, workouts, weight, mood, glucose). */
object PersonalData {
    suspend fun days(ctx: Context, from: Long, to: Long): List<DayData> = withContext(Dispatchers.IO) {
        val dao = LeanDb.get(ctx).dao()
        val profile = dao.profileNow()
        val glucose = profile?.glucoseRelevant() == true
        val logs = dao.logsRange(from, to).groupBy { it.epochDay }
        val dayRows = dao.daysRange(from, to).associateBy { it.epochDay }
        val water = dao.waterRange(from, to).groupBy { it.epochDay }
        val ex = dao.exercisesRange(from, to).groupBy { it.epochDay }
        val strength = dao.strengthRange(from, to).groupBy { it.epochDay }
        val weights = dao.allWeights().filter { it.epochDay in from..to && it.morningKg == null && WeighContext.decode(it.context).emptyStomach != false }
            .groupBy { it.epochDay }.mapValues { (_, l) -> l.minByOrNull { it.minuteOfDay }!!.kg }
        val fromMs = LocalDate.ofEpochDay(from).atStartOfDay(Dates.zone).toInstant().toEpochMilli()
        val moods = dao.moodsSince(fromMs).groupBy { Instant.ofEpochMilli(it.epochMs).atZone(Dates.zone).toLocalDate().toEpochDay() }
        val cgm = if (glucose) dao.allGlucose().filter { it.epochMs >= fromMs }.groupBy { Instant.ofEpochMilli(it.epochMs).atZone(Dates.zone).toLocalDate().toEpochDay() } else emptyMap()
        val target = lemyPrefs(ctx).getFloat("kcal_target", 0f).toDouble().takeIf { it > 0 }
        (from..to).map { d ->
            val l = logs[d].orEmpty()
            val total = l.sumOf { it.kcal }
            val row = dayRows[d]
            val g = cgm[d].orEmpty().takeIf { it.size >= 12 }
            DayData(
                day = d, kcal = total.takeIf { it >= 800 },
                protein = l.sumOf { it.protein }, carbs = l.sumOf { it.carbs }, sugars = l.sumOf { it.sugars }, fibre = l.sumOf { it.fibre },
                satFat = l.sumOf { it.satFat }, salt = l.sumOf { it.salt },
                lateKcal = l.filter { it.minuteOfDay >= 20 * 60 }.sumOf { it.kcal },
                snackKcal = l.filter { it.meal == "SNACKS" }.sumOf { it.kcal },
                breakfastProtein = l.filter { it.meal == "BREAKFAST" }.sumOf { it.protein },
                kcalByHour = l.filter { it.meal == "SNACKS" }.groupBy { it.minuteOfDay / 60 }.mapValues { (_, x) -> x.sumOf { it.kcal } },
                steps = row?.steps, sleepH = row?.sleepHours, bedtimeMin = row?.bedtimeMin,
                waterMl = row?.totalWaterMl ?: water[d].orEmpty().sumOf { it.ml },
                exerciseMin = ex[d].orEmpty().sumOf { it.minutes } + if (strength[d].isNullOrEmpty()) 0.0 else 20.0,
                strengthSets = strength[d].orEmpty().sumOf { it.sets },
                weightKg = weights[d],
                lowMoods = moods[d].orEmpty().count { it.mood in setOf("LOW", "STRESSED", "ANXIOUS") }, moodCheckins = moods[d].orEmpty().size,
                glucoseMean = g?.map { it.mmol }?.average(), tirPct = g?.let { x -> x.count { it.mmol in 3.9..10.0 } * 100.0 / x.size },
                // That day's own target (higher on active days), not this morning's.
                // Days before Lemy kept these have no target, rather than a wrong one.
                targetKcal = if (d == Dates.today()) target else uk.matty77o.leanline.lemy.LemyPrefs.targetFor(ctx, d, row?.steps),
                dayOfWeek = LocalDate.ofEpochDay(d).dayOfWeek.value, fat = l.sumOf { it.fat })
        }
    }

    private fun lemyPrefs(ctx: Context) = ctx.getSharedPreferences("lemy", Context.MODE_PRIVATE)
}
