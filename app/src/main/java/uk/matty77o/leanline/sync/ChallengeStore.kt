package uk.matty77o.leanline.sync

import android.content.Context
import org.json.JSONObject
import uk.matty77o.leanline.ui.toInput
import uk.matty77o.leanline.engine.Challenges

/**
 * Household challenges on this phone: whether you've joined (which shares your daily step totals, nothing else,
 * with your household), a random id for this phone, and the other phones' steps from the last sync.
 */
object ChallengeStore {
    private const val P = "challenges"
    private fun p(ctx: Context) = ctx.getSharedPreferences(P, Context.MODE_PRIVATE)

    fun joined(ctx: Context) = p(ctx).getBoolean("joined", false) && !uk.matty77o.leanline.engine.Safeguards.on(ctx)
    fun setJoined(ctx: Context, on: Boolean) {
        p(ctx).edit().putBoolean("joined", on && !uk.matty77o.leanline.engine.Safeguards.on(ctx)).apply()
        if (!on) p(ctx).edit().remove(HOUSEHOLD).remove(FRIENDS).apply()
        HouseholdSync.soon(ctx); FriendSync.soon(ctx)
    }

    fun myId(ctx: Context): String = p(ctx).getString("me", null) ?: java.util.UUID.randomUUID().toString().take(12).also { p(ctx).edit().putString("me", it).apply() }

    /**
     * This phone's last 14 days for the challenges: steps, the calories burnt by steps and workouts (worked out the same way
     * as the app's own daily burn), active minutes, distance in metres and workouts. Never food, weight or health.
     */
    suspend fun myDays(ctx: Context, today: Long = uk.matty77o.leanline.data.Dates.today()): Map<Long, IntArray> {
        val dao = uk.matty77o.leanline.data.LeanDb.get(ctx).dao()
        val p = dao.profileNow() ?: return emptyMap()
        val w = dao.allWeights().maxByOrNull { it.epochDay * 1440 + it.minuteOfDay }?.kg ?: p.startWeightKg
        val stride = runCatching { uk.matty77o.leanline.track.Stride.get(ctx) }.getOrNull()
        val m = uk.matty77o.leanline.ui.Calc.metabolic(p, 0.0, null, stride)
        val body = m.body(w)
        val days = dao.daysRange(today - 13, today).associateBy { it.epochDay }
        return (today - 13..today).mapNotNull { d ->
            val day = days[d]; val ex = dao.exercisesOn(d)
            if ((day?.steps ?: 0) <= 0 && ex.isEmpty()) return@mapNotNull null
            val exp = uk.matty77o.leanline.engine.Expenditure.day(uk.matty77o.leanline.engine.DayInput(body, m.activity, day?.steps, p.typicalSteps,
                day?.sleepHours, ex.map { it.toInput() }, 0.0, 0.0, 0.0, 0.0))
            val burn = exp.kcalOf(uk.matty77o.leanline.engine.Expenditure.STEPS) + exp.kcalOf(uk.matty77o.leanline.engine.Expenditure.EXERCISE)
            val km = maxOf(day?.distanceKm ?: 0.0, ex.sumOf { it.distanceKm ?: 0.0 },
                (day?.steps ?: 0).let { uk.matty77o.leanline.engine.Energy.stepsToKm(it, body) })
            d to intArrayOf(day?.steps ?: 0, burn.toInt(), ex.sumOf { it.minutes }.toInt(), (km * 1000).toInt(), ex.size)
        }.toMap()
    }

    /** uid "<phone id>:<epoch day>" → body {"name", "steps", "burn", "mins", "m", "workouts"} */
    const val HOUSEHOLD = "others"
    const val FRIENDS = "others_friends"
    fun saveOthers(ctx: Context, recs: Map<String, String>, group: String = HOUSEHOLD) = p(ctx).edit().putString(group, JSONObject(recs).toString()).apply()

    fun others(ctx: Context, group: String = HOUSEHOLD): List<Challenges.Member> {
        val j = runCatching { JSONObject(p(ctx).getString(group, "{}")!!) }.getOrNull() ?: return emptyList()
        data class Row(val id: String, val day: Long, val name: String, val steps: Int, val burn: Int, val mins: Int, val metres: Int, val workouts: Int)
        val rows = j.keys().asSequence().mapNotNull { uid ->
            val id = uid.substringBefore(':'); val day = uid.substringAfter(':').toLongOrNull() ?: return@mapNotNull null
            val b = runCatching { JSONObject(j.getString(uid)) }.getOrNull() ?: return@mapNotNull null
            Row(id, day, b.optString("name", "Someone"), b.optInt("steps", 0), b.optInt("burn", 0), b.optInt("mins", 0), b.optInt("m", 0), b.optInt("workouts", 0))
        }.toList()
        return rows.groupBy { it.id }.map { (id, l) -> Challenges.Member(id, l.maxBy { it.day }.name, l.associate { it.day to it.steps },
            burn = l.associate { it.day to it.burn }, minutes = l.associate { it.day to it.mins }, metres = l.associate { it.day to it.metres },
            workouts = l.associate { it.day to it.workouts }) }
    }

    /** This phone as a challenge member, from [myDays]. */
    fun me(ctx: Context, days: Map<Long, IntArray>) = Challenges.Member(myId(ctx), "You", days.mapValues { it.value[0] }, me = true,
        burn = days.mapValues { it.value[1] }, minutes = days.mapValues { it.value[2] }, metres = days.mapValues { it.value[3] },
        workouts = days.mapValues { it.value[4] })

    /** Shown once each: joining, and each week's result. */
    fun shown(ctx: Context, key: String) = p(ctx).getBoolean("shown_$key", false)
    fun markShown(ctx: Context, key: String) = p(ctx).edit().putBoolean("shown_$key", true).apply()
}
