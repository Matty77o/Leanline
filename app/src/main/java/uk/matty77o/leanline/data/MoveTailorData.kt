package uk.matty77o.leanline.data

import android.content.Context
import uk.matty77o.leanline.engine.DailyExtras
import uk.matty77o.leanline.engine.MoveTailor

/** Reads today's food, drinks, water and toilet log for [MoveTailor]. Everything stays on the phone. */
object MoveTailorData {
    suspend fun today(ctx: Context, day: Long = Dates.today(), minute: Int = Dates.nowMinute()): MoveTailor.Today {
        val dao = LeanDb.get(ctx).dao()
        val logs = dao.logsRange(day, day).filter { it.minuteOfDay <= minute }
        val meals = logs.groupBy { it.meal }.map { (_, l) -> MoveTailor.Meal(l.maxOf { it.minuteOfDay }, l.sumOf { it.kcal }) }
        val extras = DailyExtras.day(logs.map { DailyExtras.Item(it.name, it.grams) })
        val water = dao.daysRange(day, day).firstOrNull()?.totalWaterMl ?: 0
        val toilet = dao.toiletRange(day, day).filter { !it.overnight }.map {
            MoveTailor.Visit(it.minuteOfDay, it.urine, it.bowel, it.bristol, it.urineColour, it.urgency)
        }
        // On a feast day calories are blocked off, so food never changes the moves (no "over your calories").
        val target = if (uk.matty77o.leanline.engine.FeastDays.isFeast(day)) 0.0 else uk.matty77o.leanline.lemy.LemyPrefs.snapshot(ctx)?.kcalTarget ?: 0.0
        return MoveTailor.Today(minute, target, meals, water, uk.matty77o.leanline.remind.WaterPrefs.get(ctx).targetMl,
            extras.units, extras.caffeineMg, toilet, FeastPrefs.recovery(ctx, day))
    }

    suspend fun plan(ctx: Context): MoveTailor.Plan =
        runCatching { MoveTailor.plan(today(ctx)) }.getOrDefault(MoveTailor.PLAIN)

    /** For code that isn't in a coroutine (services, alarms). The queries are tiny. */
    fun planBlocking(ctx: Context): MoveTailor.Plan =
        runCatching { kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) { kotlinx.coroutines.withTimeoutOrNull(1500) { plan(ctx) } } }.getOrNull() ?: MoveTailor.PLAIN
}
