package uk.matty77o.leanline.insights

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.LeanDb
import uk.matty77o.leanline.data.PersonalData
import uk.matty77o.leanline.engine.DataTips
import uk.matty77o.leanline.engine.ExerciseType
import uk.matty77o.leanline.engine.LemyTips
import uk.matty77o.leanline.engine.LemyYear
import uk.matty77o.leanline.engine.MoodCoach
import uk.matty77o.leanline.engine.Patterns
import java.time.Instant
import java.time.LocalDate

/** Collects a year of the person's own records for Lemy Wrapped. */
object YearData {
    suspend fun input(ctx: Context, year: Int): LemyYear.Input = withContext(Dispatchers.IO) {
        val dao = LeanDb.get(ctx).dao()
        val jan1 = LocalDate.of(year, 1, 1).toEpochDay()
        val end = minOf(LocalDate.of(year, 12, 31).toEpochDay(), Dates.today())
        val logs = dao.logsRange(jan1, end)
        val dayRows = dao.daysRange(jan1, end)
        val exercises = dao.exercisesRange(jan1, end)
        val strength = dao.strengthRange(jan1, end)
        val days = PersonalData.days(ctx, jan1, end)
        val prof = dao.profileNow()
        val glucose = prof?.glucoseRelevant() == true
        val lemy = ctx.getSharedPreferences("lemy", Context.MODE_PRIVATE)
        val proteinTarget = lemy.getFloat("protein_target", 0f).toDouble().takeIf { it > 0 }

        val firstDay = listOfNotNull(logs.minOfOrNull { it.epochDay }, dayRows.filter { it.steps != null || it.sleepHours != null }.minOfOrNull { it.epochDay },
            prof?.startEpochDay?.takeIf { it in jan1..end }).minOrNull() ?: end
        val logged = days.filter { it.logged }
        val byDay = logs.groupBy { it.epochDay }
        var best = 0; var run = 0
        (jan1..end).forEach { d -> if (byDay.containsKey(d)) { run++; best = maxOf(best, run) } else run = 0 }

        val weighs = dao.allWeights().filter { it.epochDay in jan1..end && it.morningKg == null }.sortedWith(compareBy({ it.epochDay }, { it.minuteOfDay }))
        val fromMs = LocalDate.ofEpochDay(jan1).atStartOfDay(Dates.zone).toInstant().toEpochMilli()
        val moods = dao.moodsSince(fromMs).filter { Instant.ofEpochMilli(it.epochMs).atZone(Dates.zone).year == year }
        val topMood = moods.groupingBy { it.mood }.eachCount().maxByOrNull { it.value }?.key?.let { m ->
            runCatching { MoodCoach.Mood.valueOf(m) }.getOrNull()?.let { it.emoji to it.label } }
        val steps = dayRows.filter { it.steps != null }
        val sleeps = dayRows.filter { it.sleepHours != null && it.sleepHours > 0 }
        val totalKcal = logged.sumOf { it.kcal!! }
        val recent = days.filter { it.day > end - 14 }
        val patterns = Patterns.find(days.filter { it.day > end - 60 }, glucose)
        val tips = DataTips.make(recent, proteinTarget, patterns, days.lastOrNull())
        val name = ctx.getSharedPreferences("me", Context.MODE_PRIVATE).getString("name", null)

        LemyYear.Input(
            year = year, name = name, firstDay = firstDay, lastDay = end,
            daysLogged = logged.size, mealsLogged = logs.size, kcalLogged = logs.sumOf { it.kcal },
            topFoods = logs.groupingBy { it.name.trim() }.eachCount().entries.sortedByDescending { it.value }.take(5).map { it.key to it.value },
            favouriteMeal = logs.groupingBy { it.meal }.eachCount().maxByOrNull { it.value }?.key?.lowercase()?.replaceFirstChar { it.uppercase() },
            avgKcal = if (logged.isEmpty()) null else totalKcal / logged.size,
            onTargetDays = logged.count { d -> d.targetKcal != null && d.kcal!! <= d.targetKcal * 1.05 },
            proteinAvg = logged.takeIf { it.isNotEmpty() }?.map { it.protein }?.average(), proteinTarget = proteinTarget,
            breakfastProteinAvg = logged.takeIf { it.size >= 3 }?.map { it.breakfastProtein }?.average(),
            lateShare = if (totalKcal > 0) logged.sumOf { it.lateKcal } / totalKcal else null,
            totalSteps = steps.sumOf { it.steps!!.toLong() }, stepDays = steps.size,
            bestSteps = steps.maxByOrNull { it.steps!! }?.let { it.epochDay to it.steps!! },
            distanceKm = dayRows.mapNotNull { it.distanceKm }.sum().takeIf { it > 0 },
            workouts = exercises.map { it.epochDay }.toSet().size + strength.map { it.epochDay }.toSet().count { d -> exercises.none { it.epochDay == d } },
            exerciseMin = exercises.sumOf { it.minutes },
            topExercise = exercises.groupingBy { it.type }.eachCount().maxByOrNull { it.value }?.key?.let { t ->
                runCatching { ExerciseType.valueOf(t).label }.getOrDefault(t.lowercase().replace('_', ' ')) },
            strengthSets = strength.sumOf { it.sets },
            weightFirst = weighs.firstOrNull()?.let { it.epochDay to it.kg }, weightLast = weighs.lastOrNull()?.let { it.epochDay to it.kg },
            avgSleep = sleeps.takeIf { it.size >= 3 }?.map { it.sleepHours!! }?.average(),
            bestSleep = sleeps.filter { it.sleepHours!! <= 11 }.maxByOrNull { it.sleepHours!! }?.let { it.epochDay to it.sleepHours!! },
            moodCheckins = moods.size, topMood = topMood, longestStreak = best,
            drinksLitres = days.sumOf { it.waterMl } / 1000.0,
            glucose = glucose, avgTir = if (glucose) days.mapNotNull { it.tirPct }.takeIf { it.isNotEmpty() }?.average() else null,
            pattern = patterns.firstOrNull(),
            nextFocus = DataTips.pick(tips, LemyTips.Slot.MORNING, emptyList(), year.toLong())?.text ?: tips.firstOrNull()?.text
        )
    }
}
