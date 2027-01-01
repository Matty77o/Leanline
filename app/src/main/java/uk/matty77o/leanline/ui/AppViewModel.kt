package uk.matty77o.leanline.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import androidx.room.withTransaction
import uk.matty77o.leanline.data.Backup
import uk.matty77o.leanline.data.DayEntity
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.ExerciseEntity
import uk.matty77o.leanline.data.FoodEntity
import uk.matty77o.leanline.data.FoodLogEntity
import uk.matty77o.leanline.data.PlannedFoodEntity
import uk.matty77o.leanline.data.LeanDb
import uk.matty77o.leanline.data.ProfileEntity
import uk.matty77o.leanline.data.SeizureSafetyPrefs
import uk.matty77o.leanline.engine.SeizureSafety
import uk.matty77o.leanline.data.WeightEntity
import uk.matty77o.leanline.engine.Meal
import uk.matty77o.leanline.health.HcStatus
import uk.matty77o.leanline.health.HealthSync
import uk.matty77o.leanline.net.Nightscout
import uk.matty77o.leanline.net.NsConfig
import uk.matty77o.leanline.engine.Nutrients
import uk.matty77o.leanline.engine.Nutrition
import uk.matty77o.leanline.net.FoundProduct
import uk.matty77o.leanline.net.OpenFoodFacts
import uk.matty77o.leanline.update.UpdateInfo
import uk.matty77o.leanline.update.Updater

sealed interface SearchState {
    data object Idle : SearchState
    data object Loading : SearchState
    data class Results(val items: List<FoundProduct>, val query: String) : SearchState
    data class Error(val message: String) : SearchState
}

@OptIn(ExperimentalCoroutinesApi::class, kotlinx.coroutines.FlowPreview::class)
class AppViewModel(app: Application) : AndroidViewModel(app) {
    val db = LeanDb.get(app)
    private val dao = db.dao()
    private val prefs = app.getSharedPreferences("ui", Context.MODE_PRIVATE)

    private fun refreshWidget() = uk.matty77o.leanline.widget.LeanlineWidgetProvider.refresh(getApplication())

    val today = MutableStateFlow(Dates.today())
    val selectedDay = MutableStateFlow(Dates.today())
    val stride = MutableStateFlow(uk.matty77o.leanline.track.Stride.get(app))

    val profile = dao.profile().stateIn(viewModelScope, SharingStarted.Eagerly, null)
    init {
        uk.matty77o.leanline.ui.BodyFatPrefs.load(app)
        // No adverts for under-18s or anyone who's told Lemy about eating-disorder history
        viewModelScope.launch {
            profile.collect { p ->
                val age = p?.let { java.time.LocalDate.now().year - it.birthYear }
                uk.matty77o.leanline.plus.Plus.adsUnsuitable = p == null || (age != null && age < 18) || p.healthProfile().eatingDisorderHistory
                // Lock the features that aren't suitable for them too (see Safeguards).
                if (p != null) uk.matty77o.leanline.engine.Safeguards.update(getApplication(), age != null && age < 18, p.healthProfile().eatingDisorderHistory)
            }
        }
    }
    val profileLoaded = MutableStateFlow(false)
    val seizureEvents = MutableStateFlow(SeizureSafetyPrefs.load(app))
    init {
        viewModelScope.launch {
            dao.profileNow()?.let { pr -> val h = pr.healthProfile()
                uk.matty77o.leanline.data.SeizureAppBlock.syncConditions(app, h.hasEpilepsy, pr.glucoseRelevant())
                uk.matty77o.leanline.ui.Tour.showSeizure = h.hasEpilepsy }
        }
    }
    val seizureRestrictionEndMs = MutableStateFlow(SeizureSafetyPrefs.restrictionEndMs(app))
    fun refreshSeizureSafety() {
        val ctx = getApplication<Application>()
        seizureEvents.value = SeizureSafetyPrefs.load(ctx)
        seizureRestrictionEndMs.value = SeizureSafetyPrefs.restrictionEndMs(ctx)
    }
    fun isExerciseSuspended(nowMs: Long = System.currentTimeMillis()): Boolean = SeizureSafetyPrefs.isRestricted(getApplication(), nowMs)
    /** Days covered by a seizure pause: logging was optional, so they never break a streak or feed the weekly balance. */
    fun seizurePauseDays(): Set<Long> = uk.matty77o.leanline.engine.SeizureSafety.pauseDays(seizureEvents.value, Dates.zone,
        SeizureSafetyPrefs.restrictionEndMs(getApplication())) + uk.matty77o.leanline.data.BreakPrefs.days(getApplication())
    /** "I want a break": 24 hours with no exercise, move alarm, lock or calorie logging. */
    val breakEndMs = MutableStateFlow(uk.matty77o.leanline.data.BreakPrefs.endMs(app))
    fun startBreak() {
        val ctx = getApplication<Application>()
        // Breaks are earned: one comes with the update, the rest from the Day off reward.
        if (tokens(uk.matty77o.leanline.engine.Rewards.Kind.DAY_OFF) < 1) { message.value = "No breaks left. Earn one with the Day off reward."; return }
        uk.matty77o.leanline.data.RewardsPrefs.spend(ctx, uk.matty77o.leanline.engine.Rewards.Kind.DAY_OFF)
        rewards.value = rewards.value?.let { val k = uk.matty77o.leanline.engine.Rewards.Kind.DAY_OFF; it.copy(tokens = it.tokens + (k to ((it.tokens[k] ?: 1) - 1))) }
        breakEndMs.value = uk.matty77o.leanline.data.BreakPrefs.start(ctx)
        uk.matty77o.leanline.move.MoveReminder.cancel(ctx)
        if (uk.matty77o.leanline.move.MoveReminder.enabled(ctx))
            uk.matty77o.leanline.move.MoveReminder.schedule(ctx, (uk.matty77o.leanline.data.BreakPrefs.MS / 60000L).toInt() + 1)
        message.value = "Break started. Back to normal at " + java.time.Instant.ofEpochMilli(breakEndMs.value).atZone(Dates.zone)
            .format(java.time.format.DateTimeFormatter.ofPattern("HH:mm 'tomorrow'", java.util.Locale.UK)) + "."
    }
    fun endBreak() {
        val ctx = getApplication<Application>()
        uk.matty77o.leanline.data.BreakPrefs.stop(ctx)
        breakEndMs.value = uk.matty77o.leanline.data.BreakPrefs.endMs(ctx)
        if (!isExerciseSuspended() && uk.matty77o.leanline.move.MoveReminder.enabled(ctx)) uk.matty77o.leanline.move.MoveReminder.schedule(ctx, 1)
        message.value = "Break ended. Everything's back on."
    }
    /** What you've done, for unlocking Lemy's looks. Also notes today's holiday outfit so it unlocks for good. */
    suspend fun lemyStats(): uk.matty77o.leanline.lemy.LemyStats {
        val ctx = getApplication<Application>()
        val today = Dates.today(); val from = today - 3650
        uk.matty77o.leanline.lemy.LemyLook.noteSeasonal(ctx, uk.matty77o.leanline.lemy.LemySeason.seasonal())
        val logs = dao.logsRange(from, today).groupBy { it.epochDay }.filterValues { l -> l.sumOf { it.kcal } >= 300.0 }.keys
        val days = dao.daysRange(from, today)
        val start = profile.value?.startWeightKg
        val latest = dao.allWeights().maxWithOrNull(compareBy({ it.epochDay }, { it.minuteOfDay }))?.kg
        return uk.matty77o.leanline.lemy.LemyStats(
            daysLogged = logs.size, longestStreak = uk.matty77o.leanline.lemy.LemyStats.streak(logs),
            bestSteps = days.maxOfOrNull { it.steps ?: 0 } ?: 0, totalSteps = days.sumOf { (it.steps ?: 0).toLong() },
            workouts = dao.exercisesRange(from, today).size, waterDays = days.count { it.totalWaterMl >= 1500 },
            kgLost = if (start != null && latest != null) (start - latest).coerceAtLeast(0.0) else 0.0,
            rewards = rewards.value?.progress?.sumOf { it.earned } ?: 0)
    }
    /** "Show off my Lemy": makes the animated GIF (a second or two) and hands back the file. */
    val gifBusy = MutableStateFlow(false)
    fun makeLemyGif(look: uk.matty77o.leanline.lemy.LemyLook? = null, done: (java.io.File) -> Unit) {
        if (gifBusy.value) return
        gifBusy.value = true
        viewModelScope.launch {
            val f = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                val l = look ?: uk.matty77o.leanline.lemy.LemyLook.current
                val bytes = uk.matty77o.leanline.lemy.LemyGif.render(l, if (look != null) l.wear else uk.matty77o.leanline.lemy.LemySeason.outfit())
                val dir = java.io.File(getApplication<Application>().cacheDir, "exports").apply { mkdirs() }
                java.io.File(dir, "${uk.matty77o.leanline.lemy.LemyName.clean(l.name).replace(' ', '_')}.gif").apply { writeBytes(bytes) }
            }
            gifBusy.value = false
            done(f)
        }
    }

    /** Set when the name tag is found and "Put it on" is pressed: opens the designer to rename. */
    val nameTagFound = MutableStateFlow(false)
    /** Bumped when Lemy's look changes, so pictures of him redraw. */
    val lemyVersion = MutableStateFlow(0)
    fun lemyLookChanged() { lemyVersion.value++ }
    fun wearItem(item: uk.matty77o.leanline.lemy.LemyItem) {
        val ctx = getApplication<Application>()
        if (uk.matty77o.leanline.lemy.LemyNameFilter.locked(ctx)) { message.value = uk.matty77o.leanline.lemy.LemyNameFilter.LOCKED; return }
        if (item.outfit == uk.matty77o.leanline.lemy.LemyOutfit.NAME_TAG) { nameTagFound.value = true; return }
        val old = uk.matty77o.leanline.lemy.LemyLook.load(ctx)
        val new = old.with(item)
        uk.matty77o.leanline.lemy.LemyLook.save(ctx, new)
        val g = uk.matty77o.leanline.lemy.LemyGender.of(new)
        if (g != uk.matty77o.leanline.lemy.LemyGender.of(old)) { message.value = "${uk.matty77o.leanline.lemy.LemyName.value}: " + uk.matty77o.leanline.lemy.LemyGender.line(g); lemyVersion.value++; return }
        message.value = "${uk.matty77o.leanline.lemy.LemyName.value}'s wearing ${uk.matty77o.leanline.lemy.LemyP.their} ${item.name}."; lemyVersion.value++
    }

    /** Bumped when feast days are ticked or unticked, so today's target is worked out again. */
    val feastVersion = MutableStateFlow(0)
    fun setFeast(id: String, on: Boolean) { uk.matty77o.leanline.data.FeastPrefs.set(getApplication(), id, on); feastVersion.value++ }
    fun setFeastRecovery(on: Boolean) { uk.matty77o.leanline.data.FeastPrefs.setRecoveryOn(getApplication(), on); feastVersion.value++ }
    fun resetFeasts() { uk.matty77o.leanline.data.FeastPrefs.reset(getApplication()); feastVersion.value++ }
    fun setFaith(f: uk.matty77o.leanline.engine.FeastDays.Faith) { uk.matty77o.leanline.data.FeastPrefs.setFaith(getApplication(), f); feastVersion.value++ }

    // ---------- rewards and forfeits ----------
    data class RewardsState(val progress: List<uk.matty77o.leanline.engine.Rewards.Progress>, val tokens: Map<uk.matty77o.leanline.engine.Rewards.Kind, Int>,
                            val forfeit: uk.matty77o.leanline.data.RewardsPrefs.Forfeit?, val check: uk.matty77o.leanline.engine.Rewards.TaskCheck,
                            val forfeitsOn: Boolean)
    /** Something to open with the reveal animation: a reward just earned, or today's forfeit. */
    data class Reveal(val kind: uk.matty77o.leanline.engine.Rewards.Kind? = null, val forfeit: uk.matty77o.leanline.data.RewardsPrefs.Forfeit? = null,
                      val count: Int = 0, val starter: Boolean = false,
                      /** A wardrobe drop for Lemy, and what earned it. */
                      val drop: uk.matty77o.leanline.lemy.LemyItem? = null, val dropWhy: String = "",
                      /** Two or more finds at once: Lemy dives into the toy box and pulls them out. */
                      val drops: List<Pair<uk.matty77o.leanline.lemy.LemyItem, String>> = emptyList())
    val rewards = MutableStateFlow<RewardsState?>(null)
    val reveals = MutableStateFlow<List<Reveal>>(emptyList())
    val rewardAdjust = MutableStateFlow(uk.matty77o.leanline.data.RewardsPrefs.adjust(app))
    private val RK = uk.matty77o.leanline.engine.Rewards.Kind.entries
    fun tokens(k: uk.matty77o.leanline.engine.Rewards.Kind): Int = rewards.value?.tokens?.get(k)
        ?: (uk.matty77o.leanline.data.RewardsPrefs.starter(k) - uk.matty77o.leanline.data.RewardsPrefs.spent(getApplication(), k)).coerceAtLeast(0)
    private fun spendToken(k: uk.matty77o.leanline.engine.Rewards.Kind): Boolean {
        if (tokens(k) < 1) return false
        uk.matty77o.leanline.data.RewardsPrefs.spend(getApplication(), k)
        rewards.value = rewards.value?.let { it.copy(tokens = it.tokens + (k to ((it.tokens[k] ?: 1) - 1))) }
        return true
    }

    fun refreshRewards(baseKcal: Double, stepsToday: Int) = viewModelScope.launch {
        val ctx = getApplication<Application>()
        val R = uk.matty77o.leanline.data.RewardsPrefs
        val today = Dates.today(); val from = today - 120
        val adj = R.adjust(ctx)
        val logs = dao.logsRange(from, today - 1).groupBy { it.epochDay }.mapValues { (_, l) -> l.sumOf { it.kcal } }
        val stepsBy = dao.daysRange(from, today - 1).associate { it.epochDay to it.steps }
        val skip = seizurePauseDays() + R.shieldDays(ctx) + uk.matty77o.leanline.engine.FeastDays.between(from, today).map { it.day }
        val days = (from until today).map { d -> uk.matty77o.leanline.engine.Rewards.Day(d, stepsBy[d], logs[d] ?: 0.0, baseKcal + (adj[d] ?: 0.0), skip = d in skip) }
            .filter { it.epochDay >= (profile.value?.startEpochDay ?: from) }
        val progress = uk.matty77o.leanline.engine.Rewards.progress(days)
        val tokens = progress.associate { it.kind to (it.earned + R.starter(it.kind) - R.spent(ctx, it.kind)).coerceAtLeast(0) }

        R.dropOldCaloriePenalties(ctx, today)
        // Today's forfeit: made once, before 4pm, after a slip, if it's safe to ask.
        var f = R.forfeit(ctx)?.takeIf { it.day == today }
        if (f == null && R.forfeitsOn(ctx) && Dates.nowMinute() < 16 * 60 && !uk.matty77o.leanline.engine.FeastDays.isFeast(today) && !uk.matty77o.leanline.data.ExerciseGate.blocked(ctx) &&
            !uk.matty77o.leanline.lock.CSection.on(ctx) && moveTailor.value.level != uk.matty77o.leanline.engine.MoveTailor.Level.GENTLE) {
            // A task carried over from yesterday counts as a slip of its own (its penalty is never another carry-over)
            val owed = R.owed(ctx) == today
            (uk.matty77o.leanline.engine.Rewards.slip(days.lastOrNull { it.epochDay == today - 1 })
                ?: if (owed) uk.matty77o.leanline.engine.Rewards.Slip(uk.matty77o.leanline.engine.Rewards.SlipKind.LOW_STEPS, "Yesterday's task carried over") else null)?.let { slip ->
                uk.matty77o.leanline.engine.Rewards.pick(slip.kind, today, Dates.nowMinute(), uk.matty77o.leanline.lock.LockPrefs.enabled(ctx), tokens[uk.matty77o.leanline.engine.Rewards.Kind.TREAT] ?: 0)?.let { (task, pen) ->
                    val pen2 = if (owed && pen == uk.matty77o.leanline.engine.Rewards.Penalty.CARRY_OVER) uk.matty77o.leanline.engine.Rewards.Penalty.entries
                        .firstOrNull { it == uk.matty77o.leanline.engine.Rewards.Penalty.EXTRA_LOCK && uk.matty77o.leanline.lock.LockPrefs.enabled(ctx) } ?: pen else pen
                    f = uk.matty77o.leanline.data.RewardsPrefs.Forfeit(today, slip.reason, task, pen2, uk.matty77o.leanline.engine.Rewards.Status.PENDING)
                    R.setForfeit(ctx, f!!)
                    uk.matty77o.leanline.remind.ForfeitWorker.schedule(ctx, task.deadlineMin)
                }
            }
        }
        val check = f?.let { uk.matty77o.leanline.data.RewardsData.check(ctx, today, it.task) }?.let { if (it.steps < stepsToday) it.copy(steps = stepsToday) else it }
            ?: uk.matty77o.leanline.engine.Rewards.TaskCheck(steps = stepsToday)
        f?.let { cur ->
            val s = if (cur.status == uk.matty77o.leanline.engine.Rewards.Status.PENDING && uk.matty77o.leanline.data.ExerciseGate.blocked(ctx)) uk.matty77o.leanline.engine.Rewards.Status.PASSED
                else uk.matty77o.leanline.engine.Rewards.resolve(cur.status, cur.task, check, Dates.nowMinute())
            if (s != cur.status) { f = cur.copy(status = s); R.setForfeit(ctx, f!!) }
        }
        rewardAdjust.value = R.adjust(ctx)
        rewards.value = RewardsState(progress, tokens, f, check, R.forfeitsOn(ctx))

        // New things to open. Tests never get the animation.
        if (android.os.Build.FINGERPRINT != "robolectric") {
            val queue = mutableListOf<Reveal>()
            if (R.seen(ctx, uk.matty77o.leanline.engine.Rewards.Kind.DAY_OFF) == 0 && R.spent(ctx, uk.matty77o.leanline.engine.Rewards.Kind.DAY_OFF) == 0) {
                queue += Reveal(uk.matty77o.leanline.engine.Rewards.Kind.DAY_OFF, count = 1, starter = true); R.setSeen(ctx, uk.matty77o.leanline.engine.Rewards.Kind.DAY_OFF, -1)
            }
            progress.forEach { p ->
                val seen = R.seen(ctx, p.kind).coerceAtLeast(0)
                if (p.earned > seen) { queue += Reveal(p.kind, count = p.earned - seen); R.setSeen(ctx, p.kind, p.earned) }
            }
            f?.takeIf { it.status == uk.matty77o.leanline.engine.Rewards.Status.PENDING && R.forfeitSeen(ctx) != today }?.let { queue += Reveal(forfeit = it); R.setForfeitSeen(ctx, today) }
            val found = wardrobeDrops(stepsToday, progress.sumOf { it.earned })
            queue += if (found.size >= 2) listOf(Reveal(drops = found.map { it.drop!! to it.dropWhy })) else found
            if (queue.isNotEmpty()) reveals.value = reveals.value + queue
        }
    }
    /**
     * Lemy's wardrobe drops, at most one a day: streak milestones, rewards, 15,000-step days, some 30-minute workouts, every 7th day logged
     * and streak milestones. Rarer sources give rarer drops.
     */
    private suspend fun wardrobeDrops(stepsToday: Int, rewardsEarned: Int): List<Reveal> {
        // Finds are meant to be special: at most one a day (the best thing you did), and only for real effort.
        val ctx = getApplication<Application>(); val W = uk.matty77o.leanline.lemy.LemyWardrobe
        val today = Dates.today(); val out = mutableListOf<Reveal>()
        val logged = dao.logsRange(today - 400, today).map { it.epochDay }.toSet()
        // Rewards: a drop for each one earned since the wardrobe started (the first count is just remembered)
        if (!W.claimed(ctx, "rewards-start")) { W.claim(ctx, "rewards-start"); for (n in 1..rewardsEarned) W.claim(ctx, "reward:$n") }
        var run = 0; var d = today; if (d !in logged) d--
        while (d in logged) { run++; d-- }
        val runStart = today - run + 1
        // Streaks: only the milestone just reached; any lower ones you'd passed are counted silently.
        val hit = listOf(14, 30, 60, 100, 200, 365).filter { run >= it }
        hit.dropLast(1).forEach { W.claim(ctx, "streak:$it:$runStart") }
        val todayWorkouts = dao.exercisesRange(today, today).filter { it.minutes >= 30.0 }
        val totalLogged = logged.count { it <= today }
        // In order of how good it is: the first one that's due is today's find.
        val candidates = listOfNotNull(
            hit.lastOrNull()?.let { "streak:$it:$runStart" to uk.matty77o.leanline.lemy.LemyWardrobe.Source.STREAK },
            (1..rewardsEarned).firstOrNull { !W.claimed(ctx, "reward:$it") }?.let { "reward:$it" to uk.matty77o.leanline.lemy.LemyWardrobe.Source.REWARD },
            if (stepsToday >= 15_000) "steps:$today" to uk.matty77o.leanline.lemy.LemyWardrobe.Source.STEPS else null,
            if (todayWorkouts.isNotEmpty() && W.dropped(ctx).size % 3 == 0) "workout:$today" to uk.matty77o.leanline.lemy.LemyWardrobe.Source.WORKOUT else null,
            if (today in logged && totalLogged % 7 == 0) "daily:$today" to uk.matty77o.leanline.lemy.LemyWardrobe.Source.DAILY else null)
        if (!W.claimed(ctx, "dropday:$today")) candidates.firstOrNull { !W.claimed(ctx, it.first) }?.let { (key, src) ->
            W.claim(ctx, key); W.claim(ctx, "dropday:$today")
            out += Reveal(drop = W.roll(ctx, src), dropWhy = src.label)
        }
        // The name tag: guaranteed after 21 days logged (on top of the day's find, once ever)
        if (!W.claimed(ctx, "nametag") && logged.size >= 21) { W.claim(ctx, "nametag"); W.giveNameTag(ctx)?.let { out += Reveal(drop = it, dropWhy = "For logging 21 days") } }
        return out
    }

    fun dismissReveal() { reveals.value = reveals.value.drop(1) }

    private fun refreshAdjust() { rewardAdjust.value = uk.matty77o.leanline.data.RewardsPrefs.adjust(getApplication()) }

    fun useTreat(kind: uk.matty77o.leanline.engine.Rewards.Kind = uk.matty77o.leanline.engine.Rewards.Kind.TREAT) {
        val ctx = getApplication<Application>(); val R = uk.matty77o.leanline.data.RewardsPrefs
        val key = kind.name.lowercase()
        if (R.extraOn(ctx, Dates.today(), key)) { message.value = "You've already used one of those today."; return }
        if (!spendToken(kind)) return
        val kcal = if (kind == uk.matty77o.leanline.engine.Rewards.Kind.TAKEAWAY) uk.matty77o.leanline.engine.Rewards.TAKEAWAY_KCAL else uk.matty77o.leanline.engine.Rewards.TREAT_KCAL
        R.setAdjust(ctx, Dates.today(), key, kcal); refreshAdjust()
        message.value = "${kind.title}: +${kcal.toInt()} kcal on today's budget."
    }
    /** Cancels today's forfeit with a pass, or with a streak shield (which also covers yesterday). */
    fun usePass(kind: uk.matty77o.leanline.engine.Rewards.Kind = uk.matty77o.leanline.engine.Rewards.Kind.PASS) {
        val ctx = getApplication<Application>(); val R = uk.matty77o.leanline.data.RewardsPrefs
        val f = R.forfeit(ctx)?.takeIf { it.day == Dates.today() }
        val cancellable = f != null && (f.status == uk.matty77o.leanline.engine.Rewards.Status.PENDING || (f.status == uk.matty77o.leanline.engine.Rewards.Status.APPLIED &&
            f.penalty == uk.matty77o.leanline.engine.Rewards.Penalty.CARRY_OVER))
        if (kind == uk.matty77o.leanline.engine.Rewards.Kind.PASS && !cancellable) { message.value = "There's no forfeit to cancel."; return }
        if (!spendToken(kind)) return
        if (kind == uk.matty77o.leanline.engine.Rewards.Kind.SHIELD) R.addShield(ctx, Dates.today() - 1)
        if (cancellable) { val nf = f!!.copy(status = uk.matty77o.leanline.engine.Rewards.Status.PASSED); R.setForfeit(ctx, nf); rewards.value = rewards.value?.copy(forfeit = nf) }
        refreshAdjust()
        message.value = if (kind == uk.matty77o.leanline.engine.Rewards.Kind.SHIELD) "Yesterday's covered. Your runs carry on." else "Forfeit cancelled."
    }
    fun useLockSkip() {
        val ctx = getApplication<Application>()
        if (!uk.matty77o.leanline.lock.LockPrefs.enabled(ctx)) { message.value = "The exercise lock isn't on."; return }
        if (!spendToken(uk.matty77o.leanline.engine.Rewards.Kind.LOCK_SKIP)) return
        uk.matty77o.leanline.lock.LockPrefs.unlock(ctx)   // ends a lock now, or pushes the next one back
        message.value = "Lock skipped. The next one is at least 2 hours away."
    }
    fun useQuiet() {
        val ctx = getApplication<Application>()
        if (!uk.matty77o.leanline.move.MoveReminder.enabled(ctx)) { message.value = "The hourly move alarm isn't on."; return }
        if (!spendToken(uk.matty77o.leanline.engine.Rewards.Kind.QUIET)) return
        uk.matty77o.leanline.move.MoveReminder.cancel(ctx)
        ctx.stopService(android.content.Intent(ctx, uk.matty77o.leanline.move.MoveAlarmService::class.java))
        uk.matty77o.leanline.move.MoveReminder.schedule(ctx, uk.matty77o.leanline.engine.Rewards.QUIET_MINUTES)
        message.value = "Quiet hours: no move alarm for 4 hours."
    }
    fun useReward(k: uk.matty77o.leanline.engine.Rewards.Kind) = when (k) {
        uk.matty77o.leanline.engine.Rewards.Kind.DAY_OFF -> startBreak()
        uk.matty77o.leanline.engine.Rewards.Kind.TREAT, uk.matty77o.leanline.engine.Rewards.Kind.TAKEAWAY -> useTreat(k)
        uk.matty77o.leanline.engine.Rewards.Kind.PASS, uk.matty77o.leanline.engine.Rewards.Kind.SHIELD -> usePass(k)
        uk.matty77o.leanline.engine.Rewards.Kind.LOCK_SKIP -> useLockSkip()
        uk.matty77o.leanline.engine.Rewards.Kind.QUIET -> useQuiet()
    }
    fun setForfeitsOn(on: Boolean) {
        uk.matty77o.leanline.data.RewardsPrefs.setForfeitsOn(getApplication(), on)
        rewards.value = rewards.value?.copy(forfeitsOn = on)
    }

    /** Tailors moves to today's food, drinks, water and toilet log. */
    val moveTailor = MutableStateFlow(uk.matty77o.leanline.engine.MoveTailor.PLAIN)
    fun syncFeastRecovery(r: uk.matty77o.leanline.engine.FeastDays.Recovery?) {
        uk.matty77o.leanline.data.FeastPrefs.setRecovery(getApplication(), Dates.today(), r?.let { "day ${it.dayNo} of ${it.days}" })
    }
    fun refreshMoveTailor() = viewModelScope.launch { moveTailor.value = uk.matty77o.leanline.data.MoveTailorData.plan(getApplication()) }
    fun seizureRestrictionEndsAtMs(): Long = SeizureSafetyPrefs.restrictionEndMs(getApplication())
    fun extendSeizureRestriction() {
        val ctx = getApplication<Application>()
        seizureRestrictionEndMs.value = SeizureSafetyPrefs.extend(ctx)
        uk.matty77o.leanline.move.MoveReminder.cancel(ctx)
        if (uk.matty77o.leanline.move.MoveReminder.enabled(ctx)) {
            val remaining = (seizureRestrictionEndMs.value - System.currentTimeMillis()).coerceAtLeast(0L)
            uk.matty77o.leanline.move.MoveReminder.schedule(ctx, kotlin.math.ceil(remaining / 60000.0).toInt().coerceAtLeast(1))
        }
    }
    fun recordSeizure(event: uk.matty77o.leanline.engine.SeizureEvent, old: uk.matty77o.leanline.engine.SeizureEvent? = null) {
        val ctx = getApplication<Application>()
        seizureEvents.value = SeizureSafetyPrefs.record(ctx, event, old)
        seizureRestrictionEndMs.value = SeizureSafetyPrefs.restrictionEndMs(ctx)
        uk.matty77o.leanline.glucose.CamApsListener.instance?.clearBlocked()
        uk.matty77o.leanline.move.MoveReminder.cancel(ctx)
        ctx.stopService(android.content.Intent(ctx, uk.matty77o.leanline.move.MoveAlarmService::class.java))
        uk.matty77o.leanline.track.WalkTrackerService.cancel(ctx)
        val nm = ctx.getSystemService(android.app.NotificationManager::class.java)
        nm.cancel(uk.matty77o.leanline.move.MoveAlarmService.NOTIF)
        nm.cancel(uk.matty77o.leanline.move.MoveAlarmService.NOTIF + 1)
        nm.cancel(7102)
        if (uk.matty77o.leanline.move.MoveReminder.enabled(ctx)) {
            val remaining = uk.matty77o.leanline.engine.SeizureSafety.remainingMs(seizureEvents.value, System.currentTimeMillis())
            uk.matty77o.leanline.move.MoveReminder.schedule(ctx, kotlin.math.ceil(remaining / 60000.0).toInt().coerceAtLeast(1))
        }
    }
    /** Takes out an entry made by mistake, and with it the exercise pause it started. */
    fun removeSeizure(event: uk.matty77o.leanline.engine.SeizureEvent) {
        val ctx = getApplication<Application>()
        SeizureSafetyPrefs.remove(ctx, event)
        refreshSeizureSafety()
        // The move reminder was put off until the pause ended: bring it back if there's no pause any more.
        if (!isExerciseSuspended() && uk.matty77o.leanline.move.MoveReminder.enabled(ctx)) uk.matty77o.leanline.move.MoveReminder.schedule(ctx, 1)
    }
    /** Glucose (and, when you use insulin and Nightscout, insulin) around when a seizure started. Null without diabetes. */
    suspend fun seizureGlucose(e: uk.matty77o.leanline.engine.SeizureEvent, withInsulin: Boolean = true): uk.matty77o.leanline.engine.SeizureGlucose.Result? =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val p = profile.value ?: return@withContext null
            val h = p.healthProfile()
            if (!hypoRelevant(p)) return@withContext null
            val at = e.recordedAtMs
            val readings = dao.glucoseBetween(at - 24 * 3_600_000L, at + 2 * 3_600_000L).first().map { uk.matty77o.leanline.engine.SeizureGlucose.Reading(it.epochMs, it.mmol) }
            val ins = if (withInsulin && h.usesInsulin(p.usesInsulin)) uk.matty77o.leanline.net.Nightscout.config(getApplication())?.let { cfg ->
                runCatching { uk.matty77o.leanline.net.Nightscout.insulinBetween(cfg, at - 4 * 3_600_000L, at) }.getOrDefault(emptyList()) } ?: emptyList() else emptyList()
            uk.matty77o.leanline.engine.SeizureGlucose.check(at, readings, ins)
        }

    suspend fun glucoseAroundSeizure(atMs: Long): uk.matty77o.leanline.engine.SeizureEnergy.GlucoseAround = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        uk.matty77o.leanline.engine.SeizureEnergy.glucoseAround(atMs, dao.glucoseSince(atMs - 2 * 3_600_000L)
            .map { uk.matty77o.leanline.engine.SeizureEnergy.Reading(it.epochMs, it.mmol) })
    }
    val weights = dao.weights().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val library = dao.library().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val dayLogs = selectedDay.flatMapLatest { dao.logsFor(it) }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val dayEntity = selectedDay.flatMapLatest { dao.day(it) }.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val dayExercises = selectedDay.flatMapLatest { dao.exercisesFor(it) }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    /** Diary entries on the selected day that look like hypo treatments (type 1 and type 2 diabetes only). */
    val hypoIds: StateFlow<Set<Long>> = selectedDay.flatMapLatest { d ->
        val start = java.time.LocalDate.ofEpochDay(d).atStartOfDay(Dates.zone).toInstant().toEpochMilli()
        combine(dao.logsFor(d), dao.glucoseBetween(start - 30 * 60_000L, start + 25 * 3_600_000L), profile) { logs, g, p ->
            if (!hypoRelevant(p)) emptySet() else uk.matty77o.leanline.engine.HypoTreatment.ids(
                logs.map { uk.matty77o.leanline.engine.HypoTreatment.Food(it.id, start + it.minuteOfDay * 60_000L, it.meal, it.name, it.sugars) },
                g.map { uk.matty77o.leanline.engine.HypoTreatment.Reading(it.epochMs, it.mmol) })
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    fun hypoRelevant(p: uk.matty77o.leanline.data.ProfileEntity?): Boolean {
        val dia = p?.healthProfile()?.diabetes ?: return false
        return dia == uk.matty77o.leanline.engine.HealthProfile.Diabetes.TYPE1 || dia == uk.matty77o.leanline.engine.HealthProfile.Diabetes.TYPE2 ||
            (dia == uk.matty77o.leanline.engine.HealthProfile.Diabetes.NOT_SET && p.usesInsulin)
    }

    private val todayLogs = today.flatMapLatest { dao.logsFor(it) }
    private val todayDay = today.flatMapLatest { dao.day(it) }
    val todayLogsState = today.flatMapLatest { dao.logsFor(it) }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Caffeine, alcohol units and 5 A Day: today, plus alcohol over the last 7 days (NHS weekly guide). */
    data class Extras(val today: uk.matty77o.leanline.engine.DailyExtras.Day, val weekUnits: Double, val fiveDays: Map<Long, Double>)
    val extras: StateFlow<Extras?> = today.flatMapLatest { t -> dao.logsBetween(t - 6, t) }.map { logs ->
        fun item(l: FoodLogEntity) = uk.matty77o.leanline.engine.DailyExtras.Item(l.name, l.grams,
            isLiquid = Regex("(?i)drink|juice|milk|coffee|tea|latte|smoothie|cola|wine|beer|lager|cider").containsMatchIn(l.name))
        val t = Dates.today()
        Extras(uk.matty77o.leanline.engine.DailyExtras.day(logs.filter { it.epochDay == t }.map(::item)),
            logs.mapNotNull { uk.matty77o.leanline.engine.DailyExtras.units(item(it)) }.sum(),
            logs.groupBy { it.epochDay }.mapValues { (_, l) -> uk.matty77o.leanline.engine.DailyExtras.fiveADay(l.map(::item)) })
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    private val todayEx = today.flatMapLatest { dao.exercisesFor(it) }
    private val logs28 = today.flatMapLatest { dao.logsBetween(it - 28, it) }
    // Only the last 4 weeks are needed (the rolling balance is per week); loading every log ever would slow the app over time.
    private val allLogsHistory = today.flatMapLatest { dao.logsBetween(it - 28, it) }
    private val ex28 = today.flatMapLatest { dao.exercisesBetween(it - 28, it) }
    // 9 weeks of calories by day, for learning your real calorie burn.
    // Days that look incomplete (a usual meal missing, or far under your usual) are left out (Learned.missed).
    private val intake63 = today.flatMapLatest { dao.logsBetween(it - 120, it) }.map { l ->
        val days = dayLogs(l)
        val skip = uk.matty77o.leanline.engine.Learned.incompleteDays(days)
        days.filter { it.epochDay >= Dates.today() - 63 && it.epochDay !in skip }.associate { it.epochDay to it.kcal }
    }
    private fun dayLogs(l: List<FoodLogEntity>) = l.groupBy { it.epochDay }.map { (d, e) ->
        uk.matty77o.leanline.engine.Learned.DayLog(d, e.sumOf { it.kcal }, e.map { it.meal }.toSet(), e.maxOf { it.minuteOfDay }) }
    val todayExercises = todayEx.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val recentExercises = ex28.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val glucose48 = today.flatMapLatest { t ->
        val start = java.time.LocalDate.ofEpochDay(t - 1).atStartOfDay(Dates.zone).toInstant().toEpochMilli()
        dao.glucoseBetween(start, Long.MAX_VALUE)
    }
    val glucose: StateFlow<List<uk.matty77o.leanline.data.GlucoseEntity>> = glucose48.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val importedWeights = dao.importedWeightCount().stateIn(viewModelScope, SharingStarted.Eagerly, 0)
    val importedWorkouts = dao.importedExerciseCount().stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    private data class TodayBundle(val logs: List<FoodLogEntity>, val day: DayEntity?, val ex: List<ExerciseEntity>)
    private data class HistBundle(val logs: List<FoodLogEntity>, val allLogs: List<FoodLogEntity>, val ex: List<ExerciseEntity>, val glucose: List<uk.matty77o.leanline.data.GlucoseEntity>, val stride: Double?)

    // ---------- takeaway nights ----------
    val takeawayPlans = MutableStateFlow(uk.matty77o.leanline.data.TakeawayPrefs.all(app))
    fun planTakeaway(day: Long, kcal: Double) {
        val list = takeawayPlans.value.filter { it.day != day } + uk.matty77o.leanline.engine.TakeawayPlan.Plan(day, kcal, Dates.today())
        uk.matty77o.leanline.data.TakeawayPrefs.save(getApplication(), list); takeawayPlans.value = list
    }
    fun cancelTakeaway(day: Long) {
        val list = takeawayPlans.value.filter { it.day != day }
        uk.matty77o.leanline.data.TakeawayPrefs.save(getApplication(), list); takeawayPlans.value = list
    }

    // ---------- borrowing calories from tomorrow ----------
    val borrows = MutableStateFlow(uk.matty77o.leanline.data.BorrowPrefs.all(app))
    fun borrowFromTomorrow(kcal: Double) {
        val list = borrows.value + uk.matty77o.leanline.engine.CalorieBorrow.Borrow(Dates.today(), kcal)
        uk.matty77o.leanline.data.BorrowPrefs.save(getApplication(), list); borrows.value = list
    }
    fun undoBorrowToday() {
        val list = borrows.value.filter { it.day != Dates.today() }
        uk.matty77o.leanline.data.BorrowPrefs.save(getApplication(), list); borrows.value = list
    }

    val dashboard: StateFlow<DashboardModel?> = combine(
        profile, weights,
        combine(todayLogs, todayDay, todayEx) { a, b, c -> TodayBundle(a, b, c) },
        combine(logs28, allLogsHistory, ex28, glucose48, stride) { a, all, b, g, st -> HistBundle(a, all, b, g, st) },
        combine(today, takeawayPlans, borrows, seizureEvents, combine(breakEndMs, rewardAdjust, feastVersion, uk.matty77o.leanline.ui.BodyFatPrefs.version, intake63) { _, r, _, _, i -> i }) { d, tp, b, se, i -> (Triple(d, tp, b) to se) to i }
    ) { p, w, t, h, dtsI ->
        val dts = dtsI.first
        val dt = dts.first
        p?.let { Calc.dashboard(it, w, t.logs, t.day, t.ex, h.logs, h.allLogs, h.ex, dt.first, h.glucose, h.stride, dt.second, dt.third,
            seizurePause = isExerciseSuspended() && !(SeizureSafetyPrefs.feastNow() && SeizureSafetyPrefs.restrictionEndMs(getApplication()) <= System.currentTimeMillis() && !uk.matty77o.leanline.data.BreakPrefs.active(getApplication())), pauseDays = seizurePauseDays(), rewardKcal = rewardAdjust.value, intake63 = dtsI.second) }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val search = MutableStateFlow<SearchState>(SearchState.Idle)
    val message = MutableStateFlow<String?>(null)
    val update = MutableStateFlow<UpdateInfo?>(null)

    init {
        // Household sync: any change to What have I got or the shopping list syncs shortly after (if set up).
        viewModelScope.launch {
            combine(dao.pantry(), dao.shopping()) { a, b -> a.hashCode() * 31 + b.hashCode() }.drop(1).debounce(3000L)
                .collect { uk.matty77o.leanline.sync.HouseholdSync.soon(getApplication()) }
        }
        // Food and workouts logged in Lemy are copied to Health Connect (if allowed) a few seconds after they change.
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            today.flatMapLatest { t -> combine(dao.logsBetween(t - 2, t), dao.exercisesBetween(t - 2, t)) { a, b -> a to b } }
                .debounce(4000L)
                .collect { runCatching { uk.matty77o.leanline.health.HealthWrite.mirror(getApplication(), dao) } }
        }
        viewModelScope.launch { dao.profileNow(); profileLoaded.value = true }
        // Keep Lemy up to date with today's numbers so he can talk sense in other apps.
        viewModelScope.launch { dashboard.collect { m -> if (m != null) uk.matty77o.leanline.lemy.LemyPrefs.save(getApplication(), m) } }
    }

    // ---------- shopping list ----------
    val shopping = dao.shopping().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    fun addShopping(name: String, amount: String = "") = viewModelScope.launch {
        if (name.isNotBlank()) dao.saveShopping(uk.matty77o.leanline.data.ShoppingItemEntity(name = name.trim(), amount = amount.trim()))
    }
    fun toggleShopping(i: uk.matty77o.leanline.data.ShoppingItemEntity) = viewModelScope.launch { dao.saveShopping(i.copy(done = !i.done)) }
    fun deleteShopping(i: uk.matty77o.leanline.data.ShoppingItemEntity) = viewModelScope.launch { dao.deleteShopping(i) }
    /** Swiped off the shopping list, with Undo. */
    fun deleteShoppingWithUndo(i: uk.matty77o.leanline.data.ShoppingItemEntity) {
        deleteShopping(i)
        undo.value = "Removed ${i.name}" to { viewModelScope.launch { dao.saveShopping(i) }; Unit }
    }
    fun clearDoneShopping() = viewModelScope.launch { dao.clearDoneShopping() }

    /** Shopping lines left off because What have I got already covers them. "Add anyway" puts one back. */
    data class Skipped(val name: String, val amount: String, val why: String)
    private val skipPrefs get() = getApplication<Application>().getSharedPreferences("shopping_skipped", Context.MODE_PRIVATE)
    val skipped = kotlinx.coroutines.flow.MutableStateFlow(
        (skipPrefs.getString("list", "") ?: "").split('\u001e').filter { it.isNotBlank() }.mapNotNull { l ->
            l.split('\u001f').takeIf { it.size == 3 }?.let { Skipped(it[0], it[1], it[2]) } })
    private fun setSkipped(l: List<Skipped>) {
        skipped.value = l.takeLast(60)
        skipPrefs.edit().putString("list", skipped.value.joinToString("\u001e") { "${it.name}\u001f${it.amount}\u001f${it.why}" }).apply()
    }
    fun clearSkipped() = setSkipped(emptyList())
    fun addSkippedAnyway(k: Skipped) = viewModelScope.launch {
        dao.saveShopping(uk.matty77o.leanline.data.ShoppingItemEntity(name = k.name, amount = k.amount, fromRecipe = "added anyway"))
        setSkipped(skipped.value - k)
    }

    private fun placeWord(p: String) = when (p) { "FRIDGE" -> "the fridge"; "FREEZER" -> "the freezer"; else -> "the cupboard" }
    private fun gramsText(g: Double) = if (g >= 1000) String.format(java.util.Locale.UK, "%.1f kg", g / 1000) else "${g.toInt()} g"

    /**
     * Checks a shopping line against What have I got. Returns the amount still to buy (null = don't buy it), and records
     * anything left off so the shopping list can show it with "Add anyway".
     */
    private suspend fun stillNeed(name: String, amount: String, needG: Double?, found: MutableList<Skipped>): String? {
        val hit = uk.matty77o.leanline.engine.PantryStock.have(dao.pantryNow(), ::stockOf, name) ?: return amount
        val l = uk.matty77o.leanline.engine.PantryStock.left(stockOf(hit))
        if (l != null && l < 15 && needG != null && needG > l) return amount // a scrap left over doesn't count
        val where = placeWord(hit.place) + (l?.let { ", ${gramsText(it)} left" } ?: "")
        return when (val c = uk.matty77o.leanline.engine.PantryStock.cover(stockOf(hit), needG)) {
            is uk.matty77o.leanline.engine.PantryStock.Cover.Short -> "${gramsText(c.grams)} more (got ${gramsText(l ?: 0.0)} in ${placeWord(hit.place)})"
            else -> { found += Skipped(name, amount, if (c is uk.matty77o.leanline.engine.PantryStock.Cover.Enough) "Got enough in $where" else "Got ${hit.name} in $where"); null }
        }
    }

    /** What have I got as a spreadsheet (CSV, opens in Excel or Google Sheets), saved for sharing. Only what's in. */
    fun pantryCsv(): java.io.File {
        val order = listOf("FRIDGE", "FREEZER", "CUPBOARD")
        val rows = pantry.value.filter { uk.matty77o.leanline.engine.PantryStock.inStock(stockOf(it)) }.sortedWith(compareBy({ order.indexOf(it.place) }, { it.name.lowercase() }))
        val text = buildString {
            append('\uFEFF') // so Excel reads £ and accents correctly
            append(uk.matty77o.leanline.engine.PantryStock.csvLine(listOf("Place", "Item", "Brand", "Amount left (g)", "Packs", "Pack size (g)", "kcal per 100 g", "Carbs per 100 g", "Sugars per 100 g",
                "Protein per 100 g", "Fat per 100 g", "Snack"))).append("\r\n")
            rows.forEach { i ->
                append(uk.matty77o.leanline.engine.PantryStock.csvLine(listOf(i.place.lowercase().replaceFirstChar { it.uppercase() }, i.name, i.brand, uk.matty77o.leanline.engine.PantryStock.left(stockOf(i))?.let { Math.round(it).toDouble() },
                    i.count, i.packG, i.kcal, i.carbs, i.sugars, i.protein, i.fat, if (i.isSnack) "Yes" else ""))).append("\r\n")
            }
        }
        val dir = java.io.File(getApplication<Application>().cacheDir, "exports").apply { mkdirs() }
        val day = java.time.LocalDate.ofEpochDay(uk.matty77o.leanline.data.Dates.today())
        return java.io.File(dir, "What I have got $day.csv").apply { writeText(text) }
    }

    /** What have I got, as text to share with whoever writes the meal plan. */
    fun pantryExport(): String {
        val by = pantry.value.groupBy { it.place }
        return uk.matty77o.leanline.engine.PantryStock.exportText(listOf("Fridge" to "FRIDGE", "Freezer" to "FREEZER", "Cupboard" to "CUPBOARD").map { (label, key) ->
            label to (by[key] ?: emptyList()).map(::stockOf) }, uk.matty77o.leanline.data.Dates.uk(uk.matty77o.leanline.data.Dates.today()))
    }
    suspend fun recipeNames() = dao.recipeNames()
    /** Recipe food id → who made it (your own name for recipes made on this phone). */
    val recipeOwners = dao.recipesFlow().map { l -> val me = uk.matty77o.leanline.sync.HouseholdSync.myName(getApplication())
        l.associate { it.foodId to (it.owner ?: me) } }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())
    fun ownerOf(r: uk.matty77o.leanline.data.RecipeName) = r.owner ?: uk.matty77o.leanline.sync.HouseholdSync.myName(getApplication())
    /** Add a recipe's ingredients, scaled for the number of batches; items already on the list are merged by name. */
    fun addRecipeToShopping(recipeId: Long, recipeName: String, batches: Int = 1) = viewModelScope.launch {
        val existing = shopping.value.filter { !it.done }.associateBy { it.name.lowercase() }
        val found = mutableListOf<Skipped>()
        dao.recipeItemsNow(recipeId).groupBy { it.name }.forEach { (name, items) ->
            val grams = items.sumOf { it.grams } * batches
            val amount = stillNeed(name, gramsText(grams), grams, found) ?: return@forEach
            val old = existing[name.lowercase()]
            if (old != null) dao.saveShopping(old.copy(amount = listOf(old.amount, amount).filter { it.isNotBlank() }.joinToString(" + "),
                fromRecipe = listOfNotNull(old.fromRecipe, recipeName).distinct().joinToString(", ")))
            else dao.saveShopping(uk.matty77o.leanline.data.ShoppingItemEntity(name = name, amount = amount, fromRecipe = recipeName))
        }
        setSkipped(skipped.value + found)
        message.value = "Added $recipeName to your shopping list" + if (found.isNotEmpty()) ". Left off ${found.size} you've already got" else ""
    }

    // ---------- usual foods ----------
    /** Foods you've logged at least 3 times in a meal over the last 4 weeks, most frequent first. */
    val usuals: StateFlow<Map<String, List<FoodLogEntity>>> = logs28.map { logs ->
        // Ordered by what you're most likely to have next (on-device learning, see Learn.nextFoods), not just how often.
        fun key(l: FoodLogEntity) = l.foodId?.toString() ?: l.name.lowercase()
        val hist = logs.map { uk.matty77o.leanline.engine.Learn.Eat(key(it), it.epochDay, it.minuteOfDay, it.meal) }
        val t = Dates.today()
        logs.groupBy { it.meal }.mapValues { (mealName, l) ->
            val at = if (uk.matty77o.leanline.ui.mealForNow().name == mealName) Dates.nowMinute() else l.map { it.minuteOfDay }.sorted()[l.size / 2]
            val had = l.filter { it.epochDay == t }.map(::key).toSet()
            val rank = uk.matty77o.leanline.engine.Learn.nextFoods(hist, t, at, mealName, had, limit = 40).toMap()
            l.groupBy(::key).filter { it.value.size >= 3 }
                .entries.sortedByDescending { rank[it.key] ?: 0.0 }.map { it.value }.take(4)
                .map { group ->
                    val latest = group.maxWith(compareBy({ it.epochDay }, { it.minuteOfDay }))
                    val grams = group.map { it.grams }.sorted()[group.size / 2]
                    val f = if (latest.grams > 0) grams / latest.grams else 1.0
                    latest.copy(id = 0, grams = grams, kcal = latest.kcal * f, protein = latest.protein * f, fat = latest.fat * f,
                        satFat = latest.satFat * f, carbs = latest.carbs * f, sugars = latest.sugars * f, fibre = latest.fibre * f,
                        salt = latest.salt * f, polyols = latest.polyols * f)
                }
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())
    fun logUsual(template: FoodLogEntity, day: Long) = viewModelScope.launch {
        dao.insertLog(template.copy(id = 0, epochDay = day, minuteOfDay = if (day == Dates.today()) Dates.nowMinute() else template.minuteOfDay))
        // Logged again: take it off What have I got too (not recipes; their ingredients came off the first time).
        val f = template.foodId?.let { dao.foodById(it) }
        val note = if (day >= Dates.today() - 1 && f?.source != "RECIPE") useFromPantry(template.name, f?.barcode, template.grams) else null
        message.value = "Logged ${template.name}" + (note?.let { ". $it" } ?: "")
        refreshWidget()
    }

    // ---------- glucose after meals ----------
    data class MealGlucose(val day: Long, val meal: String, val foods: String, val kcal: Double, val carbs: Double, val before: Double, val after: Double)
    /** Meals in the last 14 days with a CGM reading at the meal and about 2 hours later. Display only. */
    suspend fun mealGlucose(): List<MealGlucose> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val t = Dates.today()
        val logs = dao.logsRange(t - 14, t)
        val fromMs = java.time.LocalDate.ofEpochDay(t - 14).atStartOfDay(Dates.zone).toInstant().toEpochMilli()
        val cgm = dao.allGlucose().filter { it.epochMs >= fromMs }
        if (cgm.isEmpty()) return@withContext emptyList()
        logs.groupBy { it.epochDay to it.meal }.mapNotNull { (key, items) ->
            val first = items.minOf { it.minuteOfDay }
            val ms = java.time.LocalDate.ofEpochDay(key.first).atStartOfDay(Dates.zone).toInstant().toEpochMilli() + first * 60_000L
            val before = Glucose.near(cgm, ms) ?: return@mapNotNull null
            val after = Glucose.near(cgm, ms + 2 * 3_600_000L) ?: return@mapNotNull null
            MealGlucose(key.first, key.second, items.joinToString(", ") { it.name }, items.sumOf { it.kcal }, items.sumOf { it.carbs }, before.mmol, after.mmol)
        }.sortedByDescending { it.day }
    }

    // ---------- recipe from a link ----------
    data class LinkImport(val recipeId: Long, val name: String, val portions: Int, val matched: List<String>, val unmatched: List<String>)

    /**
     * Reads the recipe, then matches each ingredient to UK food data (CoFID, McCance & Widdowson's). Weights given as
     * "2 onions" use typical weights and are marked as estimates. Anything it can't match is listed for you to add.
     */
    suspend fun importRecipe(url: String): LinkImport {
        val web = uk.matty77o.leanline.net.RecipeImport.fetch(url.trim())
        val ctx = getApplication<Application>()
        val portions = uk.matty77o.leanline.engine.IngredientParse.servings(web.servings) ?: 1
        val id = newRecipe(web.name, portions)
        val matched = mutableListOf<String>(); val unmatched = mutableListOf<String>()
        web.ingredients.forEach { line ->
            val ing = uk.matty77o.leanline.engine.IngredientParse.parse(line)
            val words = ing.searchName.split(' ').filter { it.isNotBlank() }
            val tries = listOf(ing.searchName, words.takeLast(2).joinToString(" "), words.lastOrNull().orEmpty()).filter { it.length >= 3 }.distinct()
            val hit = tries.firstNotNullOfOrNull { q -> runCatching { uk.matty77o.leanline.data.CoFidDatabase.search(ctx, q, 10) }.getOrDefault(emptyList())
                .sortedBy { if (it.name.contains("raw", true)) 0 else 1 }.firstOrNull() }
            if (hit == null || ing.grams == null || ing.grams <= 0) { unmatched += line; return@forEach }
            val f = hit.toFood()
            val n = f.per100()
            dao.saveRecipeItem(uk.matty77o.leanline.data.RecipeItemEntity(recipeFoodId = id, name = hit.name + if (ing.estimatedWeight) " (weight estimated)" else "",
                grams = ing.grams, kcal = n.kcal, protein = n.protein, fat = n.fat, satFat = n.satFat, carbs = n.carbs, sugars = n.sugars,
                fibre = n.fibre, salt = n.salt, polyols = n.polyols))
            matched += "${line.take(60)} → ${hit.name}, ${"%.0f".format(ing.grams)} g" + if (ing.estimatedWeight) " (estimated)" else ""
        }
        recalcRecipe(id)
        return LinkImport(id, web.name, portions, matched, unmatched)
    }

    // ---------- report for your doctor ----------
    suspend fun buildReport(fromDay: Long, toDay: Long): java.io.File = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        // Saved in the app's own files so earlier reports stay available to reopen and share.
        uk.matty77o.leanline.report.DoctorReport.appContext = getApplication()
        uk.matty77o.leanline.report.DoctorReport.write(reportsDir(), null, reportData(fromDay, toDay))
    }

    /** Everything the doctor's report shows, for the PDF and the on-phone "Show my GP" view. */
    suspend fun reportData(fromDay: Long, toDay: Long): uk.matty77o.leanline.report.ReportData = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val m = dashboard.value
        val allW = dao.allWeights().sortedWith(compareBy({ it.epochDay }, { it.minuteOfDay }))
        val trendAll = uk.matty77o.leanline.engine.Trend.smooth(allW.map { uk.matty77o.leanline.engine.WeighIn(it.epochDay, it.morningKg ?: it.kg,
            uk.matty77o.leanline.engine.WeighContext.decode(it.context).trendWeight(it.morningKg != null)) })
        val trend = trendAll.filter { it.epochDay in fromDay..toDay }.map { it.epochDay to it.trend }
        val strengthNow = dao.strengthRange(fromDay, toDay)
        val strengthBefore = dao.strengthRange(0, fromDay - 1)
        val logs = dao.logsRange(fromDay, toDay).groupBy { it.epochDay }.filterValues { l -> l.sumOf { it.kcal } >= 800 }
        fun avg(f: (FoodLogEntity) -> Double) = logs.values.takeIf { it.isNotEmpty() }?.map { l -> l.sumOf(f) }?.average()
        val days = dao.daysRange(fromDay, toDay)
        val ex = dao.exercisesRange(fromDay, toDay)
        val water = dao.waterRange(fromDay, toDay)
        val fluidByDay = (water.groupBy { it.epochDay }.mapValues { (_, l) -> l.sumOf { it.ml }.toDouble() }.keys + days.filter { it.hcWaterMl > 0 }.map { it.epochDay })
            .associateWith { d -> water.filter { it.epochDay == d }.sumOf { it.ml }.toDouble() + (days.firstOrNull { it.epochDay == d }?.hcWaterMl ?: 0) }
        val waist = dao.allMeasurements().filter { it.waistCm != null && it.epochDay <= toDay }.maxByOrNull { it.epochDay }
        val fromMs = java.time.LocalDate.ofEpochDay(fromDay).atStartOfDay(Dates.zone).toInstant().toEpochMilli()
        val toMs = java.time.LocalDate.ofEpochDay(toDay + 1).atStartOfDay(Dates.zone).toInstant().toEpochMilli()
        val cgm = dao.allGlucose().filter { it.epochMs in fromMs until toMs }
        val meals = if (cgm.isEmpty()) emptyList() else dao.logsRange(fromDay, toDay).groupBy { it.epochDay to it.meal }.mapNotNull { (key, items) ->
            val ms = java.time.LocalDate.ofEpochDay(key.first).atStartOfDay(Dates.zone).toInstant().toEpochMilli() + items.minOf { it.minuteOfDay } * 60_000L
            val b = Glucose.near(cgm, ms) ?: return@mapNotNull null
            val a = Glucose.near(cgm, ms + 2 * 3_600_000L) ?: return@mapNotNull null
            uk.matty77o.leanline.report.MealRow(key.first, key.second, items.joinToString(", ") { it.name }, items.sumOf { it.kcal }, items.sumOf { it.carbs }, b.mmol, a.mmol)
        }
        val data = uk.matty77o.leanline.report.ReportData(
            fromDay, toDay, allW.filter { it.epochDay in fromDay..toDay }.map { it.epochDay to it.kg }, trend,
            logs.size, avg { it.kcal }, avg { it.carbs }, avg { it.protein }, avg { it.fat }, avg { it.sugars }, avg { it.fibre },
            m?.baseKcal ?: 0.0,
            days.mapNotNull { it.steps?.toDouble() }.takeIf { it.isNotEmpty() }?.average(), days.count { it.steps != null },
            ex.size, ex.sumOf { it.minutes }, days.mapNotNull { it.sleepHours }.takeIf { it.isNotEmpty() }?.average(),
            uk.matty77o.leanline.report.DoctorReport.glucoseStats(cgm.map { it.epochMs to it.mmol }, (toDay - fromDay + 1).toInt()), meals,
            patientName = getApplication<Application>().getSharedPreferences("me", Context.MODE_PRIVATE).getString("name", null),
            ageYears = m?.profile?.let { java.time.LocalDate.now().year - it.birthYear }, sex = m?.profile?.sex,
            heightCm = m?.profile?.heightCm, goalKg = m?.profile?.targetWeightKg, usesInsulin = m?.profile?.usesInsulin == true,
            toilet = dao.toiletRange(fromDay, toDay).map { t -> uk.matty77o.leanline.report.ToiletVisit(t.epochDay, t.minuteOfDay, t.urine, t.bowel, t.urineMl,
                t.urineColour, t.urgency, t.overnight, t.bristol, t.stoolSize, t.straining) },
            avgFluidMl = fluidByDay.values.takeIf { it.isNotEmpty() }?.average(), fluidDays = fluidByDay.size,
            avgEveningFluidMl = water.takeIf { it.isNotEmpty() }?.let { w -> w.filter { it.minuteOfDay >= 18 * 60 }.sumOf { it.ml }.toDouble() / fluidByDay.size.coerceAtLeast(1) },
            sleepNights = days.count { it.sleepHours != null },
            avgBedMin = days.mapNotNull { it.bedtimeMin }.takeIf { it.isNotEmpty() }?.average()?.toInt(),
            avgWakeMin = days.mapNotNull { it.wakeMin }.takeIf { it.isNotEmpty() }?.average()?.toInt(),
            avgInterruptions = days.mapNotNull { it.sleepInterruptions?.toDouble() }.takeIf { it.isNotEmpty() }?.average(),
            avgDeepMin = days.mapNotNull { it.deepMin?.toDouble() }.takeIf { it.isNotEmpty() }?.average(),
            avgRemMin = days.mapNotNull { it.remMin?.toDouble() }.takeIf { it.isNotEmpty() }?.average(),
            waistCm = waist?.waistCm, waistDay = waist?.epochDay,
            daily = (fromDay..toDay).map { day ->
                val dayCgm = cgm.filter { java.time.Instant.ofEpochMilli(it.epochMs).atZone(Dates.zone).toLocalDate().toEpochDay() == day }
                uk.matty77o.leanline.report.DailyRow(day, logs[day]?.sumOf { it.kcal }, days.firstOrNull { it.epochDay == day }?.steps,
                    days.firstOrNull { it.epochDay == day }?.sleepHours, fluidByDay[day]?.toInt(), allW.lastOrNull { it.epochDay == day }?.kg,
                    dayCgm.takeIf { it.size >= 12 }?.map { it.mmol }?.average(),
                    dayCgm.takeIf { it.size >= 12 }?.let { l -> l.count { it.mmol in 3.9..10.0 } * 100.0 / l.size })
            },
            avgSalt = avg { it.salt }, avgSatFat = avg { it.satFat },
            firstMealMin = logs.values.map { l -> l.minOf { it.minuteOfDay } }.takeIf { it.isNotEmpty() }?.average()?.toInt(),
            lastMealMin = logs.values.map { l -> l.maxOf { it.minuteOfDay } }.takeIf { it.isNotEmpty() }?.average()?.toInt(),
            lateEnergyPct = logs.values.flatten().let { all -> all.sumOf { it.kcal }.takeIf { it > 0 }?.let { tot -> all.filter { it.minuteOfDay >= 20 * 60 }.sumOf { it.kcal } * 100 / tot } },
            exerciseTypes = ex.groupBy { it.type }.map { (type, l) ->
                Triple(runCatching { uk.matty77o.leanline.engine.ExerciseType.valueOf(type).label }.getOrDefault(type), l.size, l.sumOf { it.minutes }) }
                .sortedByDescending { it.third },
            moods = dao.moodsSince(java.time.LocalDate.ofEpochDay(fromDay).atStartOfDay(Dates.zone).toInstant().toEpochMilli())
                .filter { java.time.Instant.ofEpochMilli(it.epochMs).atZone(Dates.zone).toLocalDate().toEpochDay() <= toDay }
                .map { uk.matty77o.leanline.report.MoodRow(it.epochMs, it.slot, it.mood, it.suggestion, it.promised, it.done) },
            hypos = if (!hypoRelevant(m?.profile) || cgm.isEmpty()) null else uk.matty77o.leanline.engine.HypoTreatment.summarise(
                dao.logsRange(fromDay, toDay).map { f -> uk.matty77o.leanline.engine.HypoTreatment.Food(f.id,
                    java.time.LocalDate.ofEpochDay(f.epochDay).atStartOfDay(Dates.zone).toInstant().toEpochMilli() + f.minuteOfDay * 60_000L, f.meal, f.name, f.sugars) },
                cgm.map { uk.matty77o.leanline.engine.HypoTreatment.Reading(it.epochMs, it.mmol) }, (toDay - fromDay + 1).toInt()),
            health = m?.profile?.healthProfile(), modeLabel = m?.targets?.mode?.label,
            targetProtein = m?.targets?.protein, targetFibre = m?.targets?.fibre, targetWaterMl = m?.targets?.waterMl,
            strengthSessions = strengthNow.map { it.epochDay }.distinct().size,
            strengthSets = strengthNow.groupBy { it.muscleGroup }.mapValues { (_, l) -> l.sumOf { it.sets } },
            strengthProgress = strengthNow.filter { it.weightKg > 0 }.groupBy { it.exercise }.map { (ex, l) ->
                Triple(ex, l.maxOf { uk.matty77o.leanline.engine.ExercisePlanner.e1rm(it.weightKg, it.reps) },
                    strengthBefore.filter { it.exercise == ex && it.weightKg > 0 }.maxOfOrNull { uk.matty77o.leanline.engine.ExercisePlanner.e1rm(it.weightKg, it.reps) }) },
            previous = previousPeriod(fromDay, toDay, trendAll),
            seizureEvents = seizureEvents.value.filter { event ->
                val eventDay = java.time.Instant.ofEpochMilli(event.recordedAtMs).atZone(Dates.zone).toLocalDate().toEpochDay()
                eventDay in fromDay..toDay
            },
            seizureHistory = seizureEvents.value.filter { java.time.Instant.ofEpochMilli(it.recordedAtMs).atZone(Dates.zone).toLocalDate().toEpochDay() <= toDay },
            seizureGlucose = seizureEvents.value.filter { java.time.Instant.ofEpochMilli(it.recordedAtMs).atZone(Dates.zone).toLocalDate().toEpochDay() in fromDay..toDay }
                .mapNotNull { e -> seizureGlucose(e)?.let { e.recordedAtMs to it.text() } }.toMap(),
            seizureFinding = seizureEvents.value.filter { java.time.Instant.ofEpochMilli(it.recordedAtMs).atZone(Dates.zone).toLocalDate().toEpochDay() <= toDay }
                .mapNotNull { e -> seizureGlucose(e, withInsulin = false)?.let { e.recordedAtMs to it.finding } }.toMap())
        data
    }

    fun reportsDir() = java.io.File(getApplication<Application>().filesDir, "reports")
    fun savedReports(): List<java.io.File> = reportsDir().listFiles { f -> f.extension == "pdf" }?.sortedByDescending { it.lastModified() } ?: emptyList()

    /** The same measures for the equal-length period just before, for comparison in the report. */
    private suspend fun previousPeriod(fromDay: Long, toDay: Long, trendAll: List<uk.matty77o.leanline.engine.TrendPoint>): uk.matty77o.leanline.report.PeriodSummary? {
        val len = toDay - fromDay + 1
        val pf = fromDay - len; val pt = fromDay - 1
        val logs = dao.logsRange(pf, pt).groupBy { it.epochDay }.filterValues { l -> l.sumOf { it.kcal } >= 800 }
        val days = dao.daysRange(pf, pt)
        val tr = trendAll.filter { it.epochDay in pf..pt }
        if (logs.isEmpty() && tr.size < 2 && days.none { it.steps != null }) return null
        fun avg(f: (FoodLogEntity) -> Double) = logs.values.takeIf { it.isNotEmpty() }?.map { l -> l.sumOf(f) }?.average()
        val fromMs = java.time.LocalDate.ofEpochDay(pf).atStartOfDay(Dates.zone).toInstant().toEpochMilli()
        val toMs = java.time.LocalDate.ofEpochDay(pt + 1).atStartOfDay(Dates.zone).toInstant().toEpochMilli()
        val cgm = dao.allGlucose().filter { it.epochMs in fromMs until toMs }
        return uk.matty77o.leanline.report.PeriodSummary(logs.size, avg { it.kcal }, avg { it.protein }, avg { it.fibre }, avg { it.carbs },
            days.mapNotNull { it.steps?.toDouble() }.takeIf { it.isNotEmpty() }?.average(),
            dao.exercisesRange(pf, pt).size + dao.strengthRange(pf, pt).map { it.epochDay }.distinct().size,
            if (tr.size >= 2) tr.last().trend - tr.first().trend else null,
            cgm.takeIf { it.size >= 50 }?.let { l -> l.count { it.mmol in 3.9..10.0 } * 100.0 / l.size })
    }

    /** Lemy's weekly check-in for last week (Monday to Sunday). */
    suspend fun weeklyCheckIn(): uk.matty77o.leanline.lemy.Line? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val m = dashboard.value ?: return@withContext null
        val today = java.time.LocalDate.ofEpochDay(Dates.today())
        val lastMonday = today.with(java.time.DayOfWeek.MONDAY).minusWeeks(1).toEpochDay()
        val lastSunday = lastMonday + 6
        val byDay = dao.logsRange(lastMonday, lastSunday).groupBy { it.epochDay }.mapValues { (_, l) -> l.sumOf { it.kcal } }
            .filterValues { it >= 800 }
        val steps = dao.daysRange(lastMonday, lastSunday).mapNotNull { it.steps?.toDouble() }
        val end = m.trend.lastOrNull { it.epochDay <= lastSunday }
        val start = m.trend.lastOrNull { it.epochDay <= lastMonday - 1 }
        val change = if (end != null && start != null && end.epochDay > start.epochDay) end.trend - start.trend else null
        val line = uk.matty77o.leanline.lemy.LemyBrain.weeklyCheckIn(
            byDay.values.takeIf { it.isNotEmpty() }?.average(), m.baseKcal, byDay.size, change,
            steps.takeIf { it.isNotEmpty() }?.average())
        // A flat or up week: mention medicines that can slow weight loss, so it isn't all put down to effort.
        val hp = m.profile.healthProfile()
        val gain = uk.matty77o.leanline.engine.MedWeight.summary(uk.matty77o.leanline.net.OpenFda.all(getApplication(),
            uk.matty77o.leanline.engine.MedWeight.allNames(hp, m.profile.usesInsulin)).filter { it.effect == uk.matty77o.leanline.engine.MedWeight.Effect.GAIN })
        if (line != null && change != null && change > -0.1 && gain != null)
            line.copy(text = line.text + " Worth knowing: $gain, which can make it slower. Keep taking them as prescribed; your GP can talk it through if you're worried.")
        else line
    }

    fun refreshDate() { val t = Dates.today(); if (today.value != t) { today.value = t } }
    fun shiftDay(by: Int) { selectedDay.value = (selectedDay.value + by).coerceAtMost(Dates.today()) }

    // ---------- profile ----------
    fun saveProfile(p: ProfileEntity, firstWeight: Boolean) = viewModelScope.launch {
        dao.saveProfile(p)
        if (firstWeight) dao.insertWeight(WeightEntity(epochDay = p.startEpochDay, minuteOfDay = Dates.nowMinute(), kg = p.startWeightKg, source = "Setup"))
        refreshWidget()
    }

    /** A restaurant item with official calories only (other nutrients aren't published, so they aren't counted). */
    fun logChainItem(name: String, kcal: Int) = viewModelScope.launch {
        val meal = uk.matty77o.leanline.ui.mealForNow()
        dao.insertLog(FoodLogEntity(epochDay = Dates.today(), minuteOfDay = Dates.nowMinute(), meal = meal.name, foodId = null, name = "$name (eating out)", grams = 1.0,
            kcal = kcal.toDouble(), protein = 0.0, fat = 0.0, satFat = 0.0, carbs = 0.0, sugars = 0.0, fibre = 0.0, salt = 0.0))
        message.value = "Logged $name ($kcal kcal) in ${meal.label.lowercase()}. Calories only."
    }

    // ---------- plan ahead and copy ----------
    fun planned(day: Long) = dao.plannedFor(day)
    /** Ticks a planned item off: it goes into the diary now, through the normal route (so stock comes off too). */
    fun eatPlanned(p: PlannedFoodEntity) = viewModelScope.launch {
        dao.deletePlanned(p.id)
        val today = Dates.today()
        val food = p.foodId?.let { dao.foodById(it) }
        if (food != null) logFood(food, p.grams, Meal.valueOf(p.meal), today, Dates.nowMinute())
        else dao.insertLog(FoodLogEntity(epochDay = today, minuteOfDay = Dates.nowMinute(), meal = p.meal, foodId = null, name = p.name, grams = p.grams,
            kcal = p.kcal, protein = p.protein, fat = p.fat, satFat = p.satFat, carbs = p.carbs, sugars = p.sugars, fibre = p.fibre, salt = p.salt, polyols = p.polyols, isLiquid = p.isLiquid))
    }
    fun deletePlanned(p: PlannedFoodEntity) = viewModelScope.launch { dao.deletePlanned(p.id) }

    /**
     * Copies a day (or one meal of it) to another day. To a future day it becomes a plan; to today or the past it's
     * logged as it was (today also takes it off What have I got).
     */
    fun copyFood(fromDay: Long, toDay: Long, meal: Meal? = null) = viewModelScope.launch {
        val items = dao.logsNow(fromDay).filter { meal == null || it.meal == meal.name }
        if (items.isEmpty()) { message.value = "Nothing to copy"; return@launch }
        items.forEach { l ->
            if (toDay > Dates.today()) dao.insertPlanned(PlannedFoodEntity(epochDay = toDay, minuteOfDay = l.minuteOfDay, meal = l.meal, foodId = l.foodId,
                name = l.name, grams = l.grams, kcal = l.kcal, protein = l.protein, fat = l.fat, satFat = l.satFat, carbs = l.carbs, sugars = l.sugars,
                fibre = l.fibre, salt = l.salt, polyols = l.polyols, isLiquid = l.isLiquid))
            else {
                dao.insertLog(l.copy(id = 0, epochDay = toDay))
                if (toDay == Dates.today()) useFromPantry(l.name, l.foodId?.let { dao.foodById(it) }?.barcode, l.grams)
            }
        }
        message.value = "Copied ${items.size} item${if (items.size == 1) "" else "s"} " + (if (toDay > Dates.today()) "into the plan for " else "to ") + Dates.friendly(toDay)
    }

    // ---------- food ----------
    /** A logged food that isn't in What have I got: the app asks where it came from and how much is left. */
    data class StockAsk(val food: FoodEntity, val gramsEaten: Double)
    val askStock = kotlinx.coroutines.flow.MutableStateFlow<StockAsk?>(null)
    private val stockPrefs get() = getApplication<Application>().getSharedPreferences("stock_ask", Context.MODE_PRIVATE)
    private fun stockNeverAsk(): Set<Long> = stockPrefs.getStringSet("never", emptySet())!!.mapNotNull { it.toLongOrNull() }.toSet()
    /** Eaten out, a takeaway, or just not something you keep in: don't ask about this food again. */
    fun neverAskStock(foodId: Long) { stockPrefs.edit().putStringSet("never", stockNeverAsk().map { it.toString() }.toSet() + foodId.toString()).apply(); askStock.value = null }
    /** Puts the food in What have I got with what's left after this portion (count 0 = it's gone, so it shows under Used up). */
    fun addAskedToPantry(a: StockAsk, place: String, packG: Double?, packs: Int, leftG: Double?) = viewModelScope.launch {
        val base = pantryFrom(a.food, place, null, uk.matty77o.leanline.engine.SnackAdvisor.looksLikeSnack(a.food.name))
        val pack = packG?.takeIf { it > 0 } ?: base.packG
        val left = leftG?.coerceAtLeast(0.0)
        val count = when { left != null && left <= 0.5 -> 0; left != null && pack != null -> kotlin.math.ceil(left / pack - 1e-6).toInt().coerceAtLeast(1); else -> packs.coerceAtLeast(1) }
        dao.savePantry(base.copy(packG = pack, count = count, gramsLeft = left))
        uk.matty77o.leanline.sync.HouseholdSync.soon(getApplication())
        askStock.value = null
        message.value = if (count == 0) "${a.food.name} noted as used up" else "Added ${a.food.name} to What have I got" + (left?.let { ", ${gramsText(it)} left" } ?: "")
    }

    /** A recipe's parts you can see on the plate, and how many portions it makes (null when it has none). */
    suspend fun recipeSplit(foodId: Long): Pair<uk.matty77o.leanline.engine.RecipeParts.Split, Int>? {
        val meta = dao.recipe(foodId) ?: return null
        val items = dao.recipeItemsNow(foodId).map { uk.matty77o.leanline.engine.RecipeParts.Ingredient(it.name, it.grams, it.per100()) }
        val s = uk.matty77o.leanline.engine.RecipeParts.split(items)
        return if (uk.matty77o.leanline.engine.RecipeParts.worthAsking(s)) s to meta.portions else null
    }

    /**
     * [override]: nutrition worked out on the portion screen (cooked weight converted, oil added, or a recipe's parts),
     * used instead of label × grams. [note] goes after the name, like "grilled".
     */
    fun logFood(food: FoodEntity, grams: Double, meal: Meal, day: Long = selectedDay.value, minute: Int = Dates.nowMinute(),
                override: Nutrients? = null, note: String? = null) = viewModelScope.launch {
        val existing = food.barcode?.let { dao.foodByBarcode(it) }
        val id = when {
            food.id != 0L -> food.id
            existing != null -> existing.id
            else -> dao.insertFood(food)
        }
        dao.touchFood(id, System.currentTimeMillis())
        notePick(id)
        // Drinks are measured in ml. Pack labels for drinks are per 100 ml; UK food data is per 100 g, so those ml are
        // turned into grams with the drink's density first (milk is a little heavier than water).
        val liquid = uk.matty77o.leanline.engine.Liquids.isLiquid(food.name, food.isLiquid)
        val n: Nutrients = override ?: Nutrition.forQuantity(food.per100(), if (liquid) uk.matty77o.leanline.engine.Liquids.gramsFor(grams, food.name, food.isLiquid) else grams)
        val shownName = displayName(food) + (note?.let { " ($it)" } ?: "")
        // Only LemyPoints meals (a LemyPoints recipe or restaurant pick, unchanged) get LemyPoints.
        val lp = if (food.source == "RECIPE" && dao.recipe(id)?.lpUid != null) uk.matty77o.leanline.engine.LemyPoints.of(n) else null
        // A future day: it's a plan, not eaten yet. Nothing counts and nothing comes off What have I got until it's ticked.
        if (day > Dates.today()) {
            dao.insertPlanned(PlannedFoodEntity(epochDay = day, minuteOfDay = minute, meal = meal.name, foodId = id, name = shownName,
                grams = grams, kcal = n.kcal, protein = n.protein, fat = n.fat, satFat = n.satFat, carbs = n.carbs, sugars = n.sugars,
                fibre = n.fibre, salt = n.salt, polyols = n.polyols, isLiquid = liquid))
            message.value = "Planned ${displayName(food)} for ${Dates.friendly(day)}"
            return@launch
        }
        dao.insertLog(FoodLogEntity(epochDay = day, minuteOfDay = minute, meal = meal.name, foodId = id, name = shownName,
            grams = grams, kcal = n.kcal, protein = n.protein, fat = n.fat, satFat = n.satFat, carbs = n.carbs, sugars = n.sugars,
            fibre = n.fibre, salt = n.salt, polyols = n.polyols, isLiquid = liquid, lemyPoints = lp))
        // Take it off What have I got: the food itself, or for a recipe each ingredient in proportion to what you had.
        val notes = if (day < Dates.today() - 1) emptyList() else if (food.source == "RECIPE") {
            // A recipe's ingredients are what was used to cook it: the whole lot comes off What have I got the first
            // time anyone logs it, however much they ate, and never again (also not when the other phone logs it).
            val meta = dao.recipe(id)
            if (meta == null || meta.stockTaken) emptyList() else {
                dao.saveRecipe(meta.copy(stockTaken = true))
                uk.matty77o.leanline.sync.HouseholdSync.soon(getApplication())
                dao.recipeItemsNow(id).mapNotNull { useFromPantry(it.name, null, it.grams) }
            }
        } else listOfNotNull(useFromPantry(food.name, food.barcode, grams).also { note ->
            // Not in What have I got: ask where it came from, so it can go in (unless it's never asked for this food).
            if (note == null && day >= Dates.today() - 1 && food.source != "PANTRY" && id !in stockNeverAsk())
                askStock.value = StockAsk(food.copy(id = id), grams)
        })
        message.value = "Added ${displayName(food)}" + (if (notes.isNotEmpty()) ". " + notes.take(2).joinToString("; ") else "")
        if (day == Dates.today()) refreshWidget()
    }

    suspend fun saveFoodNow(food: FoodEntity): Long = dao.insertFood(food).also { if (food.source == "MANUAL") uk.matty77o.leanline.sync.HouseholdSync.soon(getApplication()) }
    fun deleteLog(l: FoodLogEntity) = viewModelScope.launch { dao.deleteLog(l); if (l.epochDay == Dates.today()) refreshWidget() }
    /** A message with an Undo button (e.g. after swiping a food away). */
    val undo = MutableStateFlow<Pair<String, () -> Unit>?>(null)
    /** Swiped away in the Diary: deleted straight away, with Undo putting it back exactly as it was. */
    fun deleteLogWithUndo(l: FoodLogEntity) {
        deleteLog(l)
        undo.value = "Removed ${l.name}" to { viewModelScope.launch { dao.insertLog(l); if (l.epochDay == Dates.today()) refreshWidget() }; Unit }
    }
    // Swipe-to-remove everywhere: each one deletes straight away and offers Undo, which puts it back exactly as it was.
    fun deletePlannedWithUndo(p: PlannedFoodEntity) { deletePlanned(p); undo.value = "Removed ${p.name} from the plan" to { viewModelScope.launch { dao.insertPlanned(p) }; Unit } }
    fun deleteWeightWithUndo(w: WeightEntity) { deleteWeight(w); undo.value = "Removed the ${uk.matty77o.leanline.ui.f1(w.kg)} kg weigh-in" to { viewModelScope.launch { dao.insertWeight(w); refreshWidget() }; Unit } }
    fun deleteExerciseWithUndo(e: ExerciseEntity) { deleteExercise(e); undo.value = "Removed that workout" to { viewModelScope.launch { dao.insertExercise(e) }; Unit } }
    fun deleteExerciseByIdWithUndo(id: Long) = viewModelScope.launch { dao.exerciseById(id)?.let { deleteExerciseWithUndo(it) } }
    fun deleteIngredientWithUndo(i: uk.matty77o.leanline.data.RecipeItemEntity) { deleteIngredient(i)
        undo.value = "Removed ${i.name}" to { viewModelScope.launch { dao.saveRecipeItem(i); recalcRecipe(i.recipeFoodId) }; Unit } }
    fun deleteMeasurementWithUndo(m: uk.matty77o.leanline.data.MeasurementEntity) { deleteMeasurement(m); undo.value = "Removed that measurement" to { viewModelScope.launch { dao.saveMeasurement(m) }; Unit } }
    fun deletePantryWithUndo(i: uk.matty77o.leanline.data.PantryItemEntity) { deletePantry(i); undo.value = "Removed ${i.name}" to { viewModelScope.launch { dao.savePantry(i) }; Unit } }

    /** Change amount (nutrients rescale), time or meal of a logged item. */
    fun editLog(l: FoodLogEntity, grams: Double, minute: Int, meal: Meal) = viewModelScope.launch {
        val f = if (l.grams > 0) grams / l.grams else 1.0
        dao.updateLog(l.copy(grams = grams, minuteOfDay = minute, meal = meal.name, kcal = l.kcal * f, protein = l.protein * f, fat = l.fat * f,
            satFat = l.satFat * f, carbs = l.carbs * f, sugars = l.sugars * f, fibre = l.fibre * f, salt = l.salt * f, polyols = l.polyols * f))
        if (l.epochDay == Dates.today()) refreshWidget()
    }
    fun toggleFavourite(f: FoodEntity) = viewModelScope.launch { dao.setFavourite(f.id, !f.favourite) }
    fun deleteFood(f: FoodEntity) = viewModelScope.launch { dao.deleteFood(f) }
    fun copyMeal(from: Long, meal: Meal, to: Long) = viewModelScope.launch {
        dao.allLogs().filter { it.epochDay == from && it.meal == meal.name }.forEach { dao.insertLog(it.copy(id = 0, epochDay = to)) }
        if (to == Dates.today()) refreshWidget()
    }

    /** Your library first, reordered by what you've picked before for these words (Learned.rerank). */
    suspend fun searchLocal(q: String): List<FoodEntity> {
        if (q.isBlank()) return library.value
        noteQuery(q)
        return uk.matty77o.leanline.engine.Learned.rerank(dao.searchLocal(q.trim()), { it.id }, q, searchPicks())
    }

    fun searchOnline(q: String) {
        if (q.isBlank()) return
        noteQuery(q)
        search.value = SearchState.Loading
        viewModelScope.launch {
            search.value = try { SearchState.Results(OpenFoodFacts.searchUk(q), q) }
            catch (e: Exception) { SearchState.Error(e.message ?: "Couldn't reach Open Food Facts. Check your connection.") }
        }
    }

    /** Barcode → saved food if already in the library (works offline), otherwise Open Food Facts. */
    suspend fun lookupBarcode(code: String): Pair<FoodEntity?, FoundProduct?> {
        dao.foodByBarcode(code)?.let { return it to null }
        return null to OpenFoodFacts.byBarcode(code)
    }

    // ---------- weight / activity ----------
    /** What today's food and drink before [minute] adds to a reading. */
    suspend fun temporaryWeight(kg: Double, day: Long, minute: Int): uk.matty77o.leanline.engine.TemporaryWeight.Result {
        val logs = dao.logsRange(day, day).filter { it.minuteOfDay <= minute }
        val water = dao.waterRange(day, day).filter { it.minuteOfDay <= minute }
        val toilet = dao.toiletRange(day, day).filter { it.minuteOfDay <= minute && !it.overnight }
        val ex = dao.exercisesRange(day, day).filter { it.minuteOfDay <= minute }
        val first = (logs.map { it.minuteOfDay } + water.map { it.minuteOfDay }).minOrNull()
        val sinceFirst = toilet.filter { first != null && it.minuteOfDay >= first }
        val urine = sinceFirst.filter { it.urine }
        return uk.matty77o.leanline.engine.TemporaryWeight.estimate(kg, minute, logs.filter { !it.name.endsWith("(takeaway)") }.sumOf { it.grams } +
            logs.filter { it.name.endsWith("(takeaway)") }.sumOf { it.kcal / 2.0 },   // takeaways have no weight logged: ~2 kcal per g is typical
            water.sumOf { it.ml }.toDouble(), first,
            urine.mapNotNull { it.urineMl }.takeIf { it.isNotEmpty() && it.size == urine.size }?.sum()?.toDouble(), urine.size,
            sinceFirst.filter { it.bowel }.sumOf { when (it.stoolSize) { "SMALL" -> 100.0; "LARGE" -> 300.0; else -> 200.0 } },
            ex.sumOf { e -> uk.matty77o.leanline.engine.Sweat.estimateMl(e.minutes, runCatching { uk.matty77o.leanline.engine.Intensity.valueOf(e.intensity) }.getOrDefault(uk.matty77o.leanline.engine.Intensity.MODERATE)) })
    }

    /** Change a weigh-in's weight or time; the empty-stomach equivalent is worked out again for the new time. */
    fun editWeight(w: WeightEntity, kg: Double, bodyFat: Double?, minute: Int, ctx: uk.matty77o.leanline.engine.WeighContext = uk.matty77o.leanline.engine.WeighContext.decode(w.context)) = viewModelScope.launch {
        val temp = temporaryWeight(kg, w.epochDay, minute)
        // You said your stomach was empty: believe you, and don't take anything off.
        val correct = ctx.emptyStomach != true && temp.temporaryKg >= 0.1
        dao.updateWeight(w.copy(kg = kg, bodyFatPct = bodyFat, minuteOfDay = minute,
            morningKg = if (correct) temp.morningEquivalentKg else null, context = ctx.encode()))
        message.value = if (ctx.clean) "Updated. Clean weigh-in, so it counts fully." else if (correct) "Updated. That reading counts as ${"%.2f".format(java.util.Locale.UK, temp.morningEquivalentKg)} kg after taking off food and drink."
            else "Updated. Before eating or drinking at that time, so it counts as ${"%.2f".format(java.util.Locale.UK, kg)} kg."
        refreshWidget()
    }

    fun addWeight(kg: Double, bodyFat: Double?, day: Long, minute: Int = Dates.nowMinute(), ctx: uk.matty77o.leanline.engine.WeighContext = uk.matty77o.leanline.engine.WeighContext()) = viewModelScope.launch {
        val min = minute
        val temp = temporaryWeight(kg, day, min)
        val correct = ctx.emptyStomach != true && temp.temporaryKg >= 0.1
        val id = dao.insertWeight(WeightEntity(epochDay = day, minuteOfDay = min, kg = kg, bodyFatPct = bodyFat,
            morningKg = if (correct) temp.morningEquivalentKg else null, context = ctx.encode()))
        if (correct || ctx.emptyStomach == false) uk.matty77o.leanline.remind.CleanWeighIn.askFor(getApplication(), day + 1)
        if (ctx.clean) message.value = "Saved ${"%.2f".format(java.util.Locale.UK, kg)} kg. Clean weigh-in: empty stomach, after the toilet. This one counts fully."
        else if (correct) message.value = "Saved ${"%.2f".format(java.util.Locale.UK, kg)} kg. About ${"%.1f".format(java.util.Locale.UK, temp.temporaryKg)} kg of that is today's food and drink, so your trend counts it as ${"%.2f".format(java.util.Locale.UK, temp.morningEquivalentKg)} kg. I'll remind you at 9am tomorrow to weigh before breakfast."
        else message.value = "Weigh-in saved: ${"%.2f".format(java.util.Locale.UK, kg)} kg."
        uk.matty77o.leanline.health.HealthSync.writeWeight(getApplication(), day, min, kg, id)
        refreshWidget()
    }
    fun deleteWeight(w: WeightEntity) = viewModelScope.launch { dao.deleteWeight(w); refreshWidget() }

    fun updateDay(day: Long, f: (DayEntity) -> DayEntity) = viewModelScope.launch {
        dao.saveDay(f(dao.dayNow(day) ?: DayEntity(day)))
        if (day == Dates.today()) refreshWidget()
    }
    fun addExercise(e: ExerciseEntity) = viewModelScope.launch {
        if (uk.matty77o.leanline.data.ExerciseGate.blocked(getApplication())) { message.value = "Exercise is paused " + uk.matty77o.leanline.data.ExerciseGate.reason(getApplication()) + "."; return@launch }
        dao.insertExercise(e)
    }
    suspend fun addExerciseNow(e: ExerciseEntity): Long {
        check(!isExerciseSuspended()) { "Exercise is paused " + uk.matty77o.leanline.data.ExerciseGate.reason(getApplication()) + ". You cannot start or save a workout until it ends." }
        return dao.insertExercise(e)
    }
    fun updateExercise(e: ExerciseEntity) = viewModelScope.launch { dao.updateExercise(e) }
    fun exercise(id: Long) = dao.exercise(id)

    // ---------- GPS stride + water ----------
    fun refreshStride() { stride.value = uk.matty77o.leanline.track.Stride.get(getApplication()) }
    val water = MutableStateFlow(uk.matty77o.leanline.remind.WaterPrefs.get(app))
    fun saveWater(s: uk.matty77o.leanline.remind.WaterSettings) { uk.matty77o.leanline.remind.WaterPrefs.save(getApplication(), s); water.value = s }
    fun deleteExercise(e: ExerciseEntity) = viewModelScope.launch { dao.deleteExercise(e) }

    // ---------- dashboard layout ----------
    val allCards = listOf("hero", "tiles", "meals", "glucose", "journey", "nutrients", "prediction")
    val cardOrder = MutableStateFlow((prefs.getString("cards2", null)?.split(',')?.filter { it in allCards } ?: emptyList()).let { saved ->
        saved + allCards.filter { it !in saved }
    })
    val hiddenCards = MutableStateFlow(prefs.getStringSet("hidden2", emptySet())!!.toSet().let { h ->
        // 3.0: a calmer Today. Journey, nutrients and goal date already live on Progress and in the Diary; turn them back
        // on in Today layout. Done once, so any later choice sticks.
        if (prefs.getBoolean("calm30", false)) h else (h + setOf("journey", "nutrients", "prediction")).also {
            prefs.edit().putStringSet("hidden2", it).putBoolean("calm30", true).apply() }
    })
    fun moveCard(key: String, by: Int) {
        val l = cardOrder.value.toMutableList(); val i = l.indexOf(key); val j = i + by
        if (i < 0 || j !in l.indices) return
        l.removeAt(i); l.add(j, key); cardOrder.value = l
        prefs.edit().putString("cards2", l.joinToString(",")).apply()
    }
    fun toggleCard(key: String) {
        val s = hiddenCards.value.toMutableSet(); if (!s.add(key)) s.remove(key)
        hiddenCards.value = s; prefs.edit().putStringSet("hidden2", s).apply()
    }

    // ---------- backup ----------
    suspend fun exportJson() = Backup.export(db)
    suspend fun exportCsv() = Backup.csvFoodLog(db)
    suspend fun restore(json: String): String {
        val summary = Backup.restore(db, json)
        refreshWidget()
        return summary
    }
    fun deleteEverything() = viewModelScope.launch {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { db.clearAllTables() }
        refreshWidget()
        message.value = "All data deleted"
    }

    // ---------- drinks / toilet ----------
    val dayWater = selectedDay.flatMapLatest { dao.waterFor(it) }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val dayToilet = selectedDay.flatMapLatest { dao.toiletFor(it) }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    fun addWater(ml: Int, day: Long = Dates.today(), minute: Int = Dates.nowMinute(), kind: String = "WATER") =
        viewModelScope.launch { uk.matty77o.leanline.data.WaterRepo.add(db, day, ml, minute, kind, getApplication()) }
    fun removeLastWater(day: Long) = viewModelScope.launch { uk.matty77o.leanline.data.WaterRepo.removeLast(db, day) }
    /** Swiped off the drinks list, with Undo (which adds it back to the day's total too). */
    fun deleteDrinkWithUndo(w: uk.matty77o.leanline.data.WaterLogEntity) {
        deleteDrink(w)
        undo.value = "Removed ${w.ml} ml" to {
            viewModelScope.launch {
                db.withTransaction {
                    dao.insertWater(w)
                    val d = dao.dayNow(w.epochDay) ?: DayEntity(w.epochDay)
                    dao.saveDay(d.copy(waterMl = d.waterMl + w.ml))
                }
            }; Unit
        }
    }
    fun deleteDrink(w: uk.matty77o.leanline.data.WaterLogEntity) = viewModelScope.launch {
        db.withTransaction {
            dao.deleteWater(w)
            val d = dao.dayNow(w.epochDay) ?: DayEntity(w.epochDay)
            dao.saveDay(d.copy(waterMl = (d.waterMl - w.ml).coerceAtLeast(0)))
        }
    }
    fun saveToilet(t: uk.matty77o.leanline.data.ToiletEntity) = viewModelScope.launch { dao.saveToilet(t) }
    fun deleteToilet(t: uk.matty77o.leanline.data.ToiletEntity) = viewModelScope.launch { dao.deleteToilet(t) }

    // ---------- recipes ----------
    fun recipeItems(id: Long) = dao.recipeItems(id)
    suspend fun recipeMeta(id: Long) = dao.recipe(id)
    suspend fun food(id: Long) = dao.foodById(id)
    /** Creates an empty recipe and returns its food id. */
    suspend fun newRecipe(name: String, portions: Int): Long {
        val id = dao.insertFood(FoodEntity(name = name, kcal = 0.0, protein = 0.0, fat = 0.0, satFat = 0.0, carbs = 0.0, sugars = 0.0, fibre = 0.0, salt = 0.0,
            source = "RECIPE", reliability = "Your recipe (calculated from its ingredients)", ukConfirmed = true, lastUsed = System.currentTimeMillis()))
        dao.saveRecipe(uk.matty77o.leanline.data.RecipeEntity(id, portions)); return id
    }
    fun addIngredient(recipeId: Long, f: FoodEntity, grams: Double) = viewModelScope.launch {
        val n = f.per100()
        // A drink measured in ml: recipes weigh everything, so turn it into grams (by the drink's density when its nutrition is per 100 g).
        val g = if (uk.matty77o.leanline.engine.Liquids.isLiquid(f.name, f.isLiquid)) uk.matty77o.leanline.engine.Liquids.gramsFor(grams, f.name, f.isLiquid) else grams
        dao.saveRecipeItem(uk.matty77o.leanline.data.RecipeItemEntity(recipeFoodId = recipeId, name = displayName(f), grams = g, kcal = n.kcal, protein = n.protein,
            fat = n.fat, satFat = n.satFat, carbs = n.carbs, sugars = n.sugars, fibre = n.fibre, salt = n.salt, polyols = n.polyols))
        notLemyPoints(recipeId); recalcRecipe(recipeId)
    }
    /** A LemyPoints recipe whose ingredients change is now your own version: it no longer gives LemyPoints until shared again. */
    private suspend fun notLemyPoints(recipeId: Long) { dao.recipe(recipeId)?.takeIf { it.lpUid != null }?.let { dao.saveRecipe(it.copy(lpUid = null)) } }
    suspend fun markLemyPoints(recipeId: Long, uid: String) { dao.recipe(recipeId)?.let { dao.saveRecipe(it.copy(lpUid = uid)) } }
    fun updateIngredient(i: uk.matty77o.leanline.data.RecipeItemEntity) = viewModelScope.launch { dao.saveRecipeItem(i); notLemyPoints(i.recipeFoodId); recalcRecipe(i.recipeFoodId) }
    /** Deletes a recipe and its ingredients. Anything already logged from it stays in the diary. */
    fun deleteRecipe(id: Long) = viewModelScope.launch {
        val r = dao.recipe(id) ?: return@launch
        dao.deleteRecipeItemsOf(id); dao.deleteRecipeRow(id)
        uk.matty77o.leanline.sync.HouseholdSync.deleted(getApplication(), "recipes", r.uid)
        message.value = "Recipe deleted."
    }
    val recipeList = dao.recipeNamesFlow().stateIn(viewModelScope, SharingStarted.Lazily, emptyList())
    fun deleteIngredient(i: uk.matty77o.leanline.data.RecipeItemEntity) = viewModelScope.launch { dao.deleteRecipeItem(i); notLemyPoints(i.recipeFoodId); recalcRecipe(i.recipeFoodId) }
    fun saveRecipeMeta(id: Long, name: String, portions: Int, cooked: Double?) = viewModelScope.launch {
        val old = dao.recipe(id)
        dao.saveRecipe(old?.copy(portions = portions.coerceAtLeast(1), cookedWeightG = cooked) ?: uk.matty77o.leanline.data.RecipeEntity(id, portions.coerceAtLeast(1), cooked)); dao.foodById(id)?.let { dao.insertFood(it.copy(name = name)) }
        recalcRecipe(id)
    }
    /** Ingredient totals ÷ cooked (or raw) weight → per 100 g; one portion = weight ÷ portions. */
    private suspend fun recalcRecipe(id: Long) {
        uk.matty77o.leanline.sync.HouseholdSync.soon(getApplication())
        val items = dao.recipeItemsNow(id); val meta = dao.recipe(id) ?: return; val food = dao.foodById(id) ?: return
        val total = uk.matty77o.leanline.engine.Recipes.total(items.map { it.per100() to it.grams })
        val weight = meta.cookedWeightG?.takeIf { it > 0 } ?: items.sumOf { it.grams }
        val per100 = if (weight > 0) total.scale(100.0 / weight) else uk.matty77o.leanline.engine.Nutrients.ZERO
        dao.insertFood(food.copy(kcal = per100.kcal, protein = per100.protein, fat = per100.fat, satFat = per100.satFat, carbs = per100.carbs,
            sugars = per100.sugars, fibre = per100.fibre, salt = per100.salt, polyols = per100.polyols,
            servingG = if (weight > 0) weight / meta.portions else null, servingLabel = "1 of ${meta.portions} portions",
            packageSize = "Makes ${meta.portions} portion${if (meta.portions == 1) "" else "s"} · ${uk.matty77o.leanline.ui.f0(weight)} g"))
    }

    // ---------- world recipes ----------
    private val WEEK_PLAN_SHOP = "this week's meal plan"
    suspend fun worldRecipes() = uk.matty77o.leanline.data.WorldRecipes.all(getApplication())

    /** How many of a recipe's ingredients What have I got already has (by name, ignoring brands and sizes). */
    fun haveOf(r: uk.matty77o.leanline.data.WorldRecipes.Recipe, pantry: List<uk.matty77o.leanline.data.PantryItemEntity>): Int =
        r.ingredients.count { uk.matty77o.leanline.engine.PantryStock.have(pantry, ::stockOf, it.shop) != null }

    /** Saves a world recipe as one of your recipes (same name reused), so it logs with real nutrition. Returns its id. */
    suspend fun saveWorldRecipe(r: uk.matty77o.leanline.data.WorldRecipes.Recipe): Long {
        dao.recipeNames().firstOrNull { it.name.equals(r.name, true) }?.let { return it.id }
        val id = newRecipe(r.name, r.portions)
        dao.putRecipeItems(r.ingredients.mapNotNull { i -> i.food?.let { f ->
            uk.matty77o.leanline.data.RecipeItemEntity(recipeFoodId = id, name = i.shop, grams = i.grams, kcal = f.kcal, protein = f.protein, fat = f.fat,
                satFat = f.satFat, carbs = f.carbs, sugars = f.sugars, fibre = f.fibre ?: 0.0, salt = f.salt) } })
        recalcRecipe(id)
        return id
    }
    fun cookWorldRecipe(r: uk.matty77o.leanline.data.WorldRecipes.Recipe) = viewModelScope.launch {
        saveWorldRecipe(r); message.value = "Saved ${r.name} to your recipes"
    }

    // ---------- LemyPoints ----------
    /** One of your recipes, ready to share (same uid every time, so sharing again updates it). */
    suspend fun lemyPointsFromMine(id: Long, cuisine: String, meal: String, minutes: Int, steps: List<String>, author: String): uk.matty77o.leanline.net.LemyPointsCloud.Recipe? {
        val meta = dao.recipe(id) ?: return null; val food = dao.foodById(id) ?: return null
        val items = dao.recipeItemsNow(id)
        return uk.matty77o.leanline.net.LemyPointsCloud.Recipe(meta.uid, food.name, cuisine, meal, meta.portions, minutes, steps, author, 0, 0, 0, true,
            items.map { uk.matty77o.leanline.net.LemyPointsCloud.Ingredient(it.name, it.grams, it.per100()) })
    }

    /** Saves a community recipe as one of yours (same name reused). Returns its id. */
    suspend fun saveLemyPointsRecipe(r: uk.matty77o.leanline.net.LemyPointsCloud.Recipe): Long {
        dao.recipeByLpUid(r.uid)?.let { return it.foodId }
        val taken = dao.recipeNames().any { it.name.equals(r.name, true) }
        val id = newRecipe(if (taken) "${r.name} (LemyPoints)" else r.name, r.portions)
        dao.putRecipeItems(r.ingredients.map { i -> val n = i.per100
            uk.matty77o.leanline.data.RecipeItemEntity(recipeFoodId = id, name = i.name, grams = i.grams, kcal = n.kcal, protein = n.protein, fat = n.fat,
                satFat = n.satFat, carbs = n.carbs, sugars = n.sugars, fibre = n.fibre, salt = n.salt) })
        markLemyPoints(id, r.uid)
        recalcRecipe(id)
        return id
    }

    /** Saves (if needed) and logs one portion of a recipe to [meal] today. */
    fun logLemyPointsPortion(r: uk.matty77o.leanline.net.LemyPointsCloud.Recipe, meal: uk.matty77o.leanline.engine.Meal, community: Boolean) = viewModelScope.launch {
        val id = saveLemyPointsRecipe(r)
        val food = dao.foodById(id) ?: return@launch
        logFood(food, food.servingG ?: (r.ingredients.sumOf { it.grams } / r.portions.coerceAtLeast(1)), meal, Dates.today())
        if (community) kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { uk.matty77o.leanline.net.LemyPointsCloud.vote(getApplication(), r.uid, "use") } }
        message.value = "Logged 1 portion of ${r.name}"
    }

    /** LemyPoints meals per day for the last 7 days (today last). */
    suspend fun lemyPointsWeek(): List<Pair<Long, Int>> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val t = Dates.today()
        val byDay = dao.logsRange(t - 6, t).filter { it.lemyPoints != null }.groupBy { it.epochDay }
        (t - 6..t).map { d -> d to (byDay[d]?.map { it.foodId ?: it.name.hashCode().toLong() }?.toSet()?.size ?: 0) }
    }

    /** Marks one of your recipes as a LemyPoints recipe once it's shared. */
    fun sharedToLemyPoints(recipeId: Long, uid: String) = viewModelScope.launch { markLemyPoints(recipeId, uid) }

    /** Restaurant picks with full official nutrition (see LemyPointsPlaces). */
    fun lemyPointsPlacePicks(): List<uk.matty77o.leanline.net.LemyPointsCloud.Recipe> = uk.matty77o.leanline.engine.LemyPointsPlaces.picks.map { p ->
        uk.matty77o.leanline.net.LemyPointsCloud.Recipe("pick-" + (p.place + p.name).lowercase().hashCode(), "${p.place} ${p.name}", "@" + p.place, p.meal, 1, 0,
            listOf("Official nutrition per serving from ${p.source}"), p.place, 0, 0, 0, false,
            listOf(uk.matty77o.leanline.net.LemyPointsCloud.Ingredient("${p.name} (1 serving)", 100.0, p.perServing)))
    }.filter { it.qualifies }

    /** Lemy's own recipes as LemyPoints recipes (nutrition from UK food data); only those at 8 LP a portion or under. */
    suspend fun lemyPointsBuiltIn(): List<uk.matty77o.leanline.net.LemyPointsCloud.Recipe> = worldRecipes().filter { r -> r.ingredients.all { it.food != null } }.map { r ->
        // Its meal: the first of the recipe's meals it counts as a LemyPoints meal for.
        val perPortion = r.perPortion
        val meal = r.meals.firstOrNull { uk.matty77o.leanline.engine.LemyPoints.qualifies(perPortion, it) } ?: r.meals.firstOrNull() ?: "dinner"
        uk.matty77o.leanline.net.LemyPointsCloud.Recipe("lemy-" + r.name.lowercase().hashCode(), r.name, r.cuisine, meal, r.portions, r.minutes,
            r.steps, "Lemy", 0, 0, 0, false, r.ingredients.map { i -> val f = i.food!!
                uk.matty77o.leanline.net.LemyPointsCloud.Ingredient(i.shop, i.grams,
                    uk.matty77o.leanline.engine.Nutrients(f.kcal, f.protein, f.fat, f.satFat, f.carbs, f.sugars, f.fibre ?: 0.0, f.salt)) })
    }.filter { it.qualifies }.sortedBy { uk.matty77o.leanline.engine.LemyPoints.per100Kcal(it.perPortion) } + lemyPointsPlacePicks()

    // ---------- weekly meal plan ----------
    val weekPlan = kotlinx.coroutines.flow.MutableStateFlow<uk.matty77o.leanline.data.WeekPlanStore.Plan?>(null)
    val weekPlanBusy = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    fun loadWeekPlan() = viewModelScope.launch { weekPlan.value = uk.matty77o.leanline.data.WeekPlanStore.load(getApplication()) }

    /**
     * Breakfast, lunch, dinner and a snack for each day of next week (Monday to Sunday), from the chosen cuisines.
     * Uses what's in What have I got first, avoids last fortnight's meals, and mixes cuisines. With AI on, the
     * person's own Worker writes some fresh recipes too (nutrition still from UK food data). Everything goes on the
     * meal planner and only what's missing goes on the shopping list.
     */
    fun planWeek(cuisines: Set<String>, useAi: Boolean, people: List<uk.matty77o.leanline.data.PlanPeople.Person> = emptyList(), splitLunches: Boolean = false,
                 startMonday: Long? = null) = viewModelScope.launch {
        if (weekPlanBusy.value != null) return@launch
        val ctx = getApplication<Application>()
        val chosen = cuisines.ifEmpty { uk.matty77o.leanline.data.WorldRecipes.CUISINES.toSet() }
        try {
            weekPlanBusy.value = "Choosing meals…"
            val prefs = ctx.getSharedPreferences("world_recipes", android.content.Context.MODE_PRIVATE)
            val recent = prefs.getStringSet("recent", emptySet()).orEmpty()
            val pantryNow = dao.pantryNow()
            val haveNames = pantryNow.filter { uk.matty77o.leanline.engine.PantryStock.inStock(stockOf(it)) }.map { it.name }.distinct()
            var note = ""
            val fresh = mutableListOf<uk.matty77o.leanline.data.WorldRecipes.Recipe>()
            if (useAi && uk.matty77o.leanline.net.FoodPhoto.configured(ctx)) {
                val vocab = uk.matty77o.leanline.data.WorldRecipes.vocabulary(ctx)
                val known = uk.matty77o.leanline.data.WorldRecipes.all(ctx).map { it.name }
                for ((meal, n) in listOf("dinner" to 5, "lunch" to (if (splitLunches) 6 else 4), "breakfast" to 3)) {
                    weekPlanBusy.value = "Asking your AI for fresh $meal ideas…"
                    runCatching { uk.matty77o.leanline.net.FoodPhoto.recipes(ctx, meal, chosen.toList(), haveNames, (known + fresh.map { it.name }).takeLast(40), n, vocab,
                        people.flatMap { it.dislikes }.distinct(), uk.matty77o.leanline.data.KitchenStore.load(ctx).describe()) }
                        .onSuccess { fresh += it }.onFailure { note = "AI ideas weren't available (${it.message}), so this week uses Lemy's recipes." }
                }
                if (fresh.isNotEmpty()) uk.matty77o.leanline.data.WorldRecipes.keepAi(ctx, fresh)
            } else if (useAi) note = "Turn on AI in Me → AI photos and ideas to get fresh AI ideas. This week uses Lemy's recipes."
            weekPlanBusy.value = "Building the week…"
            val all = (fresh + uk.matty77o.leanline.data.WorldRecipes.all(ctx)).distinctBy { it.name.lowercase() }
            val rnd = java.util.Random(System.nanoTime())
            val freshNames = fresh.map { it.name }.toSet()
            val score = all.associate { r -> r.name to (haveOf(r, pantryNow).toDouble() / r.ingredients.size + (if (r.name in recent) -1.0 else 0.0) +
                (if (r.name in freshNames) 0.6 else 0.0) + rnd.nextDouble() * 0.5) }
            val eaters = people.ifEmpty { listOf(uk.matty77o.leanline.data.PlanPeople.Person(uk.matty77o.leanline.sync.HouseholdSync.myName(ctx), emptyList())) }
            val monday = startMonday ?: java.time.LocalDate.ofEpochDay(Dates.today()).with(java.time.temporal.TemporalAdjusters.next(java.time.DayOfWeek.MONDAY)).toEpochDay()
            val res = uk.matty77o.leanline.data.WeekPlanner.plan(all, chosen, eaters, splitLunches, score, monday, uk.matty77o.leanline.data.KitchenStore.load(ctx))
            val days = res.days
            val used = days.flatMap { d -> d.meals.values.flatten().map { it.recipe.name } }.toSet()
            if (res.repeated.isNotEmpty()) note = listOf(note, "Not enough different dishes that everyone likes, so ${res.repeated.size} come back later in the week (${res.repeated.sorted().joinToString(", ")}). " +
                "Pick more cuisines" + (if (!useAi) " or turn on Fresh ideas with AI" else "") + " for more variety.").filter { it.isNotBlank() }.joinToString(" ")
            else if (res.widened) note = listOf(note, "A few meals come from other cuisines so nothing repeats.").filter { it.isNotBlank() }.joinToString(" ")
            val plan = uk.matty77o.leanline.data.WeekPlanStore.Plan(monday, days, chosen.sorted(), fresh.isNotEmpty(), note, eaters.map { it.name })
            uk.matty77o.leanline.data.WeekPlanStore.save(ctx, plan)
            prefs.edit().putStringSet("recent", used).apply()

            // Meal planner: replace this week's earlier plan from here, keep anything else.
            dao.planRangeNow(monday, monday + 6).filter { it.source == "World recipes" }.forEach { dao.deletePlan(it) }
            val key = mapOf("breakfast" to "BREAKFAST", "lunch" to "LUNCH", "dinner" to "DINNER", "snack" to "SNACKS")
            days.forEach { d -> d.meals.forEach { (k, l) -> l.forEach { sv ->
                val r = sv.recipe; val p = r.perPortion
                dao.savePlan(uk.matty77o.leanline.data.MealPlanEntity(epochDay = d.epochDay, meal = key.getValue(k), name = if (sv.person != null) "${sv.person}: ${r.name}" else r.name,
                    kcal = p.kcal, protein = p.protein, carbs = p.carbs, fat = p.fat,
                    note = "${r.cuisine} · " + (if (sv.person != null) "${uk.matty77o.leanline.data.WeekPlanner.portionText(d.portionsOf(sv.person))} portion for ${sv.person}" else "serves ${r.portions}") +
                        (if (d.portions.isNotEmpty()) " · " + d.portions.entries.joinToString(", ") { "${it.key} ${uk.matty77o.leanline.data.WeekPlanner.portionText(it.value)}" } else "") +
                        if (r.ai) " · AI idea" else "", source = "World recipes"))
            } } }
            days.flatMap { d -> d.meals["dinner"].orEmpty() }.forEach { saveWorldRecipe(it.recipe) }

            // Shopping list: drop what's still unticked from an earlier plan, then add what this week needs.
            shopping.value.filter { !it.done && it.fromRecipe in setOf<String?>("next week's dinners", WEEK_PLAN_SHOP) }.forEach { dao.deleteShopping(it) }
            val found = mutableListOf<Skipped>()
            // A shared dish: the whole recipe, or more of it if everyone's portions add up to more. Someone's own: their portions.
            days.flatMap { d -> d.meals.values.flatten().flatMap { sv ->
                val r = sv.recipe
                val factor = if (sv.person == null) maxOf(1.0, kotlin.math.ceil(eaters.sumOf { d.portionsOf(it.name) } / r.portions * 2) / 2)
                    else d.portionsOf(sv.person) / r.portions
                r.ingredients.map { it to factor } } }
                .groupBy { it.first.shop.trim().lowercase() }.forEach { (_, ings) ->
                val grams = uk.matty77o.leanline.data.WeekPlanner.buyable(ings.sumOf { it.first.grams * it.second })
                val name = ings.first().first.shop
                val need = stillNeed(name, gramsText(grams), grams, found) ?: return@forEach
                dao.saveShopping(uk.matty77o.leanline.data.ShoppingItemEntity(name = name, amount = need, fromRecipe = WEEK_PLAN_SHOP))
            }
            setSkipped(skipped.value + found)
            uk.matty77o.leanline.sync.HouseholdSync.soon(ctx)
            weekPlan.value = plan
            message.value = "Planned the week from ${Dates.uk(monday)} and added what you need to the shopping list" +
                if (found.isNotEmpty()) " (${found.size} already got)" else ""
        } catch (e: Exception) {
            message.value = "Couldn't plan the week: ${e.message}"
        } finally { weekPlanBusy.value = null }
    }

    /** Names of people who've shared recipes through household sync. */
    suspend fun recipeOwners(): List<String> = dao.recipeNames().mapNotNull { it.owner?.trim()?.takeIf { o -> o.isNotBlank() } }.distinct()

    /** The shopping list items that came from the weekly plan. */
    fun weekPlanShopping() = shopping.value.filter { it.fromRecipe == WEEK_PLAN_SHOP }

    /** The week's plan as a PDF to share or print. */
    fun weekPlanPdf(p: uk.matty77o.leanline.data.WeekPlanStore.Plan): java.io.File =
        uk.matty77o.leanline.report.WeekPlanPdf.write(getApplication(), p, weekPlanShopping().map { it.name to it.amount }, uk.matty77o.leanline.data.KitchenStore.load(getApplication()))

    // ---------- reports ----------
    suspend fun buildDays(from: Long, to: Long): List<uk.matty77o.leanline.engine.DaySummary> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val p = profile.value ?: return@withContext emptyList()
        val dash = dashboard.value ?: return@withContext emptyList()
        val logs = dao.logsRange(from, to).groupBy { it.epochDay }
        val days = dao.daysRange(from, to).associateBy { it.epochDay }
        val ex = dao.exercisesRange(from, to).groupBy { it.epochDay }
        val toilet = dao.toiletRange(from, to + 1).groupBy { it.epochDay }
        val water = dao.waterRange(from, to).groupBy { it.epochDay }
        val trend = dash.trend.associate { it.epochDay to it.trend }
        val m = dash.metabolic
        (from..minOf(to, Dates.today())).map { d ->
            val l = logs[d].orEmpty(); val n = uk.matty77o.leanline.engine.Nutrients.sum(l.map { it.nutrients() })
            val de = days[d]; val exl = ex[d].orEmpty()
            val body = m.body(trend[d] ?: dash.trendKg)
            val exp = uk.matty77o.leanline.engine.Expenditure.day(uk.matty77o.leanline.engine.DayInput(body, m.activity, de?.steps, p.typicalSteps, de?.sleepHours,
                exl.map { it.toInput() }, n.protein, n.carbs, n.fat))
            val t = toilet[d].orEmpty()
            val night = t.count { it.minuteOfDay >= 23 * 60 } + toilet[d + 1].orEmpty().count { it.minuteOfDay < 7 * 60 }
            uk.matty77o.leanline.engine.DaySummary(d, if (l.isEmpty()) null else n.kcal, exp.total, n.protein, n.fat, n.satFat, n.carbs, n.sugars, n.fibre, n.salt,
                de?.totalWaterMl ?: 0, water[d].orEmpty().filter { it.minuteOfDay >= 18 * 60 }.sumOf { it.ml }, de?.steps, de?.sleepHours,
                exl.map { uk.matty77o.leanline.engine.Exercise.evaluate(body, it.toInput()) }.filter { it.counted }.sumOf { it.netKcal },
                t.count { it.urine }, t.count { it.bowel }, night, t.mapNotNull { it.urineMl }.takeIf { it.isNotEmpty() }?.sum(), trend[d])
        }
    }

    /** Why the scales moved between the last two weigh-ins. */
    suspend fun explainLastChange(): Pair<String, List<uk.matty77o.leanline.engine.Factor>>? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val ws = weights.value.sortedWith(compareBy({ it.epochDay }, { it.minuteOfDay }))
        if (ws.size < 2) return@withContext null
        val a = ws[ws.size - 2]; val b = ws.last()
        val aT = a.epochDay * 1440 + a.minuteOfDay; val bT = b.epochDay * 1440 + b.minuteOfDay
        if (bT <= aT) return@withContext null
        fun inWin(day: Long, min: Int) = (day * 1440 + min).let { it > aT && it <= bT }
        val dash = dashboard.value ?: return@withContext null
        val logs = dao.logsRange(a.epochDay, b.epochDay).filter { inWin(it.epochDay, it.minuteOfDay) }
        val water = dao.waterRange(a.epochDay, b.epochDay).filter { inWin(it.epochDay, it.minuteOfDay) }
        val toilet = dao.toiletRange(a.epochDay, b.epochDay).filter { inWin(it.epochDay, it.minuteOfDay) }
        val ex = dao.exercisesRange(a.epochDay, b.epochDay).filter { inWin(it.epochDay, it.minuteOfDay) }
        val prior = dao.logsRange(b.epochDay - 8, b.epochDay - 1).groupBy { it.epochDay }.values.map { d -> d.sumOf { it.carbs } to d.sumOf { it.salt } }
        val hours = (bT - aT) / 60.0
        val n = uk.matty77o.leanline.engine.Nutrients.sum(logs.map { it.nutrients() })
        val out = dash.expenditure.total * hours / 24.0
        val stool = toilet.filter { it.bowel }.map { when (it.stoolSize) { "SMALL" -> 100.0; "LARGE" -> 300.0; else -> 200.0 } }
        val urine = toilet.filter { it.urine }
        val inputs = uk.matty77o.leanline.engine.BalanceInputs(hours, water.sumOf { it.ml }.toDouble(), logs.sumOf { it.grams },
            urine.mapNotNull { it.urineMl }.takeIf { it.isNotEmpty() && it.size == urine.size }?.sum()?.toDouble(), urine.size,
            stool.takeIf { it.isNotEmpty() }?.sum(),
            ex.sumOf { e -> uk.matty77o.leanline.engine.Sweat.estimateMl(e.minutes, runCatching { uk.matty77o.leanline.engine.Intensity.valueOf(e.intensity) }.getOrDefault(uk.matty77o.leanline.engine.Intensity.MODERATE)) },
            n.carbs * 24 / hours.coerceAtLeast(1.0), prior.map { it.first }.takeIf { it.isNotEmpty() }?.average() ?: n.carbs,
            n.salt * 24 / hours.coerceAtLeast(1.0), prior.map { it.second }.takeIf { it.isNotEmpty() }?.average() ?: n.salt,
            n.kcal - out, uk.matty77o.leanline.engine.BodyComposition.fatMassKg(dash.metabolic.body(dash.trendKg)),
            a.kg - (a.morningKg ?: a.kg), b.kg - (b.morningKg ?: b.kg))
        val title = "${uk.matty77o.leanline.ui.signedKg(b.kg - a.kg)} from ${Dates.uk(a.epochDay)} ${Dates.time(a.minuteOfDay)} to ${Dates.uk(b.epochDay)} ${Dates.time(b.minuteOfDay)}"
        val base = uk.matty77o.leanline.engine.ScaleChange.explain(b.kg - a.kg, inputs)
        // Your own pattern, learned from past weigh-ins: what the day before usually does to your reading.
        val learned = runCatching { waterModel() }.getOrNull()?.let { w ->
            val prevDay = dao.logsRange(b.epochDay - 1, b.epochDay - 1)
            if (prevDay.sumOf { it.kcal } < 800) return@let null
            val past = dao.logsRange(b.epochDay - 29, b.epochDay - 2).groupBy { it.epochDay }.values.filter { d -> d.sumOf { it.kcal } >= 800 }
            if (past.size < 7) return@let null
            val effect = w.predict(prevDay.sumOf { it.salt } - past.map { d -> d.sumOf { it.salt } }.average(),
                prevDay.sumOf { it.carbs } - past.map { d -> d.sumOf { it.carbs } }.average(),
                prevDay.filter { it.minuteOfDay >= 20 * 60 }.sumOf { it.kcal }, java.time.LocalDate.ofEpochDay(b.epochDay).dayOfWeek.value >= 6)
            if (kotlin.math.abs(effect) < 0.15) null
            else uk.matty77o.leanline.engine.Factor("Your usual water swing (learned)", effect,
                "From ${w.n} of your weigh-ins: after a day like yesterday (salt, carbs, late eating) your scales usually read about ${uk.matty77o.leanline.ui.signedKg(effect)} off your trend. Water, not fat.", "water")
        }
        title to (base + listOfNotNull(learned))
    }

    // ---------- body: measurements and progress photos ----------
    val measurements = dao.measurements().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    /** Day rows for a range (steps, sleep), for the little charts in pop-ups. */
    fun daysFlow(from: Long, to: Long) = dao.daysBetween(from, to)
    val photos = dao.photos().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    fun saveMeasurement(m: uk.matty77o.leanline.data.MeasurementEntity) = viewModelScope.launch { dao.saveMeasurement(m) }
    fun deleteMeasurement(m: uk.matty77o.leanline.data.MeasurementEntity) = viewModelScope.launch { dao.deleteMeasurement(m) }
    fun deletePhoto(p: uk.matty77o.leanline.data.ProgressPhotoEntity) = viewModelScope.launch {
        runCatching { java.io.File(getApplication<Application>().filesDir, "progress/${p.file}").delete() }
        dao.deletePhoto(p)
    }
    fun progressDir() = java.io.File(getApplication<Application>().filesDir, "progress").apply { mkdirs() }

    /** Your last 7 days in numbers, for Lemy's "what to do next". */
    suspend fun weekHabits(): uk.matty77o.leanline.engine.PhotoFeedback.Habits {
        val m = dashboard.value
        val t = Dates.today()
        val days = dao.logsRange(t - 7, t - 1).groupBy { it.epochDay }.filterValues { l -> l.sumOf { it.kcal } >= 800 }
        val steps = dao.daysRange(t - 7, t - 1).mapNotNull { it.steps?.toDouble() }
        return uk.matty77o.leanline.engine.PhotoFeedback.Habits(
            days.values.takeIf { it.isNotEmpty() }?.map { l -> l.sumOf { it.kcal } }?.average(), m?.baseKcal ?: 2000.0,
            steps.takeIf { it.isNotEmpty() }?.average(),
            days.values.takeIf { it.isNotEmpty() }?.map { l -> l.sumOf { it.protein } }?.average(), m?.targets?.protein ?: 100.0,
            days.size, m?.lostKg ?: 0.0)
    }

    /** Saves a progress photo (already in the private folder), reads it on the phone and gets Lemy's feedback. */
    suspend fun addPhoto(file: java.io.File, side: Boolean): uk.matty77o.leanline.data.ProgressPhotoEntity = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val today = Dates.today()
        val view = if (side) "SIDE" else "FRONT"
        val metrics = runCatching { uk.matty77o.leanline.body.PhotoAnalyser.analyse(getApplication(), file, side, today) }.getOrNull()
            ?: uk.matty77o.leanline.engine.PhotoFeedback.Metrics(null, null, null, null, false, false, today)
        fun toMetrics(p: uk.matty77o.leanline.data.ProgressPhotoEntity) = uk.matty77o.leanline.engine.PhotoFeedback.Metrics(
            p.waistToShoulder, p.shoulderFrac, p.brightness, p.tiltDeg, p.fullBody, p.waistToShoulder != null, p.epochDay)
        val same = dao.photosNow().filter { it.view == view }
        val first = same.firstOrNull { it.waistToShoulder != null } ?: same.firstOrNull()
        val fb = uk.matty77o.leanline.engine.PhotoFeedback.feedback(metrics, first?.let(::toMetrics), same.lastOrNull()?.let(::toMetrics), weekHabits())
        val text = (listOfNotNull(fb.progress) + fb.photo + fb.next.map { "Next: $it" }).joinToString("\n")
        val e = uk.matty77o.leanline.data.ProgressPhotoEntity(epochDay = today, minuteOfDay = Dates.nowMinute(), file = file.name, view = view,
            waistToShoulder = metrics.waistRatio, shoulderFrac = metrics.shoulderFrac, brightness = metrics.brightness, tiltDeg = metrics.tiltDeg,
            fullBody = metrics.fullBody, feedback = text)
        e.copy(id = dao.insertPhoto(e))
    }

    // ---------- on-device learning ----------
    /** Your usual amount of this food (weighted median of your past logs, last 6 months). */
    suspend fun usualPortion(food: FoodEntity, meal: Meal): uk.matty77o.leanline.engine.Learn.Portion? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val t = Dates.today()
        val key = displayName(food).trim().lowercase()
        val mine = dao.logsRange(t - 180, t).filter { (food.id != 0L && it.foodId == food.id) || it.name.trim().lowercase() == key }
        uk.matty77o.leanline.engine.Learn.usualPortion(mine.map { Triple(it.grams, it.epochDay, it.meal) }, t, meal.name)
    }

    data class LearnedNote(val id: String, val emoji: String, val title: String, val body: String)

    /** A day that looks incomplete next to your normal days (a usual meal missing, or far fewer calories). */
    suspend fun missedFor(day: Long): uk.matty77o.leanline.engine.Learned.Missed? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val t = Dates.today()
        if (day > t) return@withContext null
        val days = dayLogs(dao.logsRange(day - 60, day))
        val d = days.firstOrNull { it.epochDay == day } ?: uk.matty77o.leanline.engine.Learned.DayLog(day, 0.0, emptySet(), 0)
        uk.matty77o.leanline.engine.Learned.missed(days, d, day < t, if (day == t) Dates.nowMinute() else 1440)?.takeIf { it.looksIncomplete }
    }

    /** How your weigh-ins move with salt, carbs and late eating (learned, Learned.waterModel). */
    suspend fun waterModel(): uk.matty77o.leanline.engine.Learned.WaterModel? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val dash = dashboard.value ?: return@withContext null
        val t = Dates.today()
        val trend = dash.trend.associate { it.epochDay to it.trend }
        val logs = dao.logsRange(t - 180, t).groupBy { it.epochDay }
        val ws = dao.allWeights().filter { it.epochDay >= t - 180 && it.morningKg == null && it.minuteOfDay < 12 * 60 }
            .groupBy { it.epochDay }.mapNotNull { (d, l) ->
                val tr = trend[d] ?: return@mapNotNull null
                val prev = logs[d - 1] ?: return@mapNotNull null
                if (prev.sumOf { it.kcal } < 800) return@mapNotNull null
                uk.matty77o.leanline.engine.Learned.WeighDay(d, l.minByOrNull { it.minuteOfDay }!!.kg - tr, prev.sumOf { it.salt }, prev.sumOf { it.carbs },
                    prev.filter { it.minuteOfDay >= 20 * 60 }.sumOf { it.kcal } + (logs[d]?.filter { it.minuteOfDay < l.minOf { w -> w.minuteOfDay } }?.sumOf { it.kcal } ?: 0.0),
                    java.time.LocalDate.ofEpochDay(d).dayOfWeek.value >= 6)
            }
        uk.matty77o.leanline.engine.Learned.waterModel(ws)
    }

    // ---------- smarter search: what you pick for which words ----------
    @Volatile private var lastQuery: Pair<String, Long>? = null
    private val pickPrefs get() = getApplication<Application>().getSharedPreferences("search_picks", Context.MODE_PRIVATE)
    fun noteQuery(q: String) { if (q.isNotBlank()) lastQuery = q to System.currentTimeMillis() }
    private fun notePick(foodId: Long) {
        val (q, at) = lastQuery ?: return
        if (System.currentTimeMillis() - at > 15 * 60_000L || foodId == 0L) return
        lastQuery = null
        val e = pickPrefs.edit()
        q.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length >= 2 }.take(4).forEach { w ->
            val k = "$w|$foodId"; e.putFloat(k, pickPrefs.getFloat(k, 0f) * 0.9f + 1f)
        }
        e.apply()
    }
    /** Learned picks as word → food → strength. */
    fun searchPicks(): Map<String, Map<Long, Double>> = pickPrefs.all.mapNotNull { (k, v) ->
        val i = k.lastIndexOf('|'); val id = k.substring(i + 1).toLongOrNull() ?: return@mapNotNull null
        Triple(k.substring(0, i), id, (v as? Float)?.toDouble() ?: return@mapNotNull null)
    }.groupBy { it.first }.mapValues { (_, l) -> l.associate { it.second to it.third } }

    /** What's in What have I got that will run out within [days] at the rate you're using it, not already on the list. */
    suspend fun runningOut(days: Double = 3.0): List<uk.matty77o.leanline.engine.Learned.RunOut> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val t = Dates.today()
        val logs = dao.logsRange(t - 28, t)
        val onList = dao.shoppingNow().filter { !it.done }.map { it.name.lowercase() }
        dao.pantryNow().mapNotNull { p ->
            val key = p.name.lowercase()
            if (onList.any { it.contains(key) || key.contains(it) }) return@mapNotNull null
            val used = logs.filter { l -> l.name.lowercase().let { it.contains(key) || (key.length > 4 && key.contains(it)) } }.map { it.epochDay to it.grams }
            uk.matty77o.leanline.engine.Learned.runOut(p.name, p.gramsLeft, used, t)?.takeIf { it.daysLeft <= days }
        }.sortedBy { it.daysLeft }
    }

    /** Everything Lemy has learned about you, as short cards (Insights). */
    suspend fun learned(): List<LearnedNote> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val t = Dates.today()
        val out = mutableListOf<LearnedNote>()
        val logs = dao.logsRange(t - 70, t)
        fun hour(h: Int) = when { h == 0 || h == 24 -> "midnight"; h == 12 -> "noon"; h < 12 -> "${h}am"; else -> "${h - 12}pm" }
        uk.matty77o.leanline.engine.Learned.missed(dayLogs(logs), dayLogs(logs).firstOrNull { it.epochDay == t - 1 }
            ?: uk.matty77o.leanline.engine.Learned.DayLog(t - 1, 0.0, emptySet(), 0), true)?.takeIf { it.looksIncomplete }?.let { m ->
            out += LearnedNote("missed", "📝", "Yesterday looks unfinished",
                (if (m.missingMeals.isNotEmpty()) "No ${m.missingMeals.joinToString(" or ") { it.lowercase() }} logged. " else "") +
                "${f0(m.kcal)} kcal against your usual ${f0(m.usualKcal)}. If you missed something, add it; " +
                "either way it's left out when Lemy learns your real calorie burn.")
        }
        val days = dao.daysRange(t - 70, t)
        val app = getApplication<Application>()
        runCatching { uk.matty77o.leanline.net.Weather.refresh(app) }
        val wx = uk.matty77o.leanline.net.Weather.days(app).mapValues { (_, w) -> uk.matty77o.leanline.engine.Learned.WeatherDay(w.maxC, w.rainHours) }
        val stepHist = dao.daysRange(t - 120, t).mapNotNull { d -> d.steps?.let { d.epochDay to it } }.toMap()
        uk.matty77o.leanline.engine.Learned.stepForecastWithWeather(stepHist, wx, t)?.let { (f, adj) ->
            val dow = java.time.LocalDate.ofEpochDay(t).dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.UK)
            val today = wx[t]
            val why = when {
                adj != 0 && today != null -> " ${if (adj < 0) "Less" else "More"} than your usual $dow by about ${"%,d".format(java.util.Locale.UK, kotlin.math.abs(adj))}: " +
                    "${d1(today.rainHours)} hours of rain and ${f0(today.maxC)}°C forecast, and that's how weather like this has moved your steps before."
                else -> " That's your usual $dow (from the last ${f.basedOn})."
            }
            out += LearnedNote("steps", "👟", "Today's steps: about ${"%,d".format(java.util.Locale.UK, f.steps)}",
                why.trim() + " Your budget only goes up as the real steps come in, so nothing is counted early.")
        }
        uk.matty77o.leanline.engine.Learned.weatherSteps(stepHist, wx, t)?.let { w ->
            val rain = -w.perRainHour * 3
            if (rain >= 300) out += LearnedNote("wxsteps", "🌧️", "Rain and your steps",
                "A day with 3 hours of rain usually means about ${"%,d".format(java.util.Locale.UK, (Math.round(rain / 100) * 100).toInt())} fewer steps for you (${w.n} days). " +
                "Weather by Open-Meteo.com.")
        }
        uk.matty77o.leanline.engine.Learned.snackRisks(logs.map { uk.matty77o.leanline.engine.Learned.Eaten(it.epochDay, it.minuteOfDay, it.kcal) }, t).firstOrNull()?.let { r ->
            val day = java.time.DayOfWeek.of(r.dayOfWeek ?: 1).getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.UK)
            out += LearnedNote("snackrisk", "🍫", "${day}s, ${hour(r.fromHour)} to ${hour(r.toHour)}",
                "You usually eat about ${f0(r.extraKcal)} kcal more then than at the same time on other days (${r.times} of the last few ${day}s). " +
                "Planning a snack you enjoy for then can help.")
        }
        val kcalByDay = dayLogs(logs).associate { it.epochDay to it.kcal }
        val skip = uk.matty77o.leanline.engine.Learned.incompleteDays(dayLogs(logs))
        val pairs = days.mapNotNull { d -> d.sleepHours?.let { s -> kcalByDay[d.epochDay]?.takeIf { d.epochDay < t && d.epochDay !in skip && it >= 800 }?.let { s to it } } }
        uk.matty77o.leanline.engine.Learned.sleepLink(pairs)?.let { s ->
            out += LearnedNote("sleep", "😴", "Short nights, bigger days",
                "After nights under ${d1(s.shortNightHours)} hours you eat about ${f0(s.extraKcal)} kcal more (${s.n} nights). Sleep can be worth protecting.")
        }
        waterModel()?.let { w ->
            val parts = listOfNotNull(
                (w.perSaltG * 3).takeIf { kotlin.math.abs(it) >= 0.1 }?.let { "${uk.matty77o.leanline.ui.signedKg(it)} the morning after 3 g more salt than usual" },
                w.perCarbs100g.takeIf { kotlin.math.abs(it) >= 0.1 }?.let { "${uk.matty77o.leanline.ui.signedKg(it)} after 100 g more carbs" },
                w.perLate500.takeIf { kotlin.math.abs(it) >= 0.1 }?.let { "${uk.matty77o.leanline.ui.signedKg(it)} after 500 kcal late in the evening" },
                w.weekend.takeIf { kotlin.math.abs(it) >= 0.1 }?.let { "${uk.matty77o.leanline.ui.signedKg(it)} at weekends" })
            if (parts.isNotEmpty()) out += LearnedNote("water", "💧", "How your scales swing",
                "From ${w.n} weigh-ins: ${parts.joinToString("; ")}. That's water, not fat, and it goes again.")
        }
        glucoseModel()?.let { g ->
            g.walk15?.takeIf { it <= -0.2 }?.let { out += LearnedNote("walk", "🚶", "Walks after meals",
                "With a 15-minute walk in the 2 hours after eating, your rise is usually about ${uk.matty77o.leanline.ui.d1(-it)} mmol/L lower (${g.walkMeals} meals). Information only.") }
            g.sleepHourLess?.takeIf { it >= 0.2 }?.let { out += LearnedNote("sleepglu", "🌙", "Sleep and your glucose",
                "After an hour less sleep, meals usually take you about ${uk.matty77o.leanline.ui.d1(it)} mmol/L higher. Information only.") }
        }
        runningOut().take(3).forEach { r -> out += LearnedNote("run_" + r.name, "🛒", "${r.name} is running low",
            "You use about ${f0(r.perDay)} g a day, so ${if (r.daysLeft < 1) "it'll run out within a day" else "it'll last about ${f0(r.daysLeft)} day${if (r.daysLeft >= 1.5) "s" else ""}"}. Tap Add on your shopping list to get more.") }
        out
    }

    @Volatile private var glucoseModelCache: Pair<Long, uk.matty77o.leanline.engine.Learn.GlucoseModel?>? = null
    /**
     * Your own glucose pattern, learned from meals in the last 120 days that have CGM readings around them (ridge
     * regression, on the phone). Cached for 6 hours. Information only.
     */
    suspend fun glucoseModel(): uk.matty77o.leanline.engine.Learn.GlucoseModel? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        glucoseModelCache?.let { (at, m) -> if (System.currentTimeMillis() - at < 6 * 3_600_000L) return@withContext m }
        val cgm = dao.allGlucose()
        val model = if (cgm.size < 200) null else {
            val t = Dates.today()
            fun ms(d: Long, minute: Int) = java.time.LocalDate.ofEpochDay(d).atStartOfDay(Dates.zone).toInstant().toEpochMilli() + minute * 60_000L
            val readings = cgm.map { uk.matty77o.leanline.engine.FoodGlucose.Reading(it.epochMs, it.mmol) }.sortedBy { it.ms }
            // A meal: everything logged within 30 minutes of its first item, with nothing else eaten in the 2 hours after.
            val logs = dao.logsRange(t - 120, t).filter { it.kcal > 0 }.sortedWith(compareBy({ it.epochDay }, { it.minuteOfDay }))
            val ex = dao.exercisesRange(t - 120, t)
            val sleep = dao.daysRange(t - 120, t).associate { it.epochDay to it.sleepHours }
            val meals = mutableListOf<List<FoodLogEntity>>()
            logs.forEach { l -> val last = meals.lastOrNull()
                if (last != null && last[0].epochDay == l.epochDay && l.minuteOfDay - last[0].minuteOfDay <= 30) meals[meals.size - 1] = last + l else meals += listOf(l) }
            val clean = meals.filterIndexed { i, m -> meals.getOrNull(i + 1)?.let { n -> n[0].epochDay != m[0].epochDay || n[0].minuteOfDay - m[0].minuteOfDay > 120 } ?: true }
            val data = clean.mapNotNull { m ->
                val s = uk.matty77o.leanline.engine.FoodGlucose.summarise(listOf(uk.matty77o.leanline.engine.FoodGlucose.Time(ms(m[0].epochDay, m[0].minuteOfDay), false)), readings, 1)
                    ?: return@mapNotNull null
                val at = m[0].minuteOfDay
                val active = ex.filter { it.epochDay == m[0].epochDay && it.minuteOfDay in at..(at + 120) }.sumOf { it.minutes }
                uk.matty77o.leanline.engine.Learn.Meal(m.sumOf { it.carbs }, m.sumOf { it.sugars }, m.sumOf { it.fibre }, m.sumOf { it.fat }, m.sumOf { it.protein },
                    at, s.avgRise, active, sleep[m[0].epochDay])
            }
            uk.matty77o.leanline.engine.Learn.glucoseModel(data)
        }
        glucoseModelCache = System.currentTimeMillis() to model
        model
    }

    // ---------- your glucose after a particular food ----------
    /** What your CGM did the last few times you ate this food (last 90 days). Display only. */
    suspend fun foodGlucose(foodId: Long?, name: String): uk.matty77o.leanline.engine.FoodGlucose.Summary? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val t = Dates.today()
        val cgm = dao.allGlucose()
        if (cgm.isEmpty()) return@withContext null
        val logs = dao.logsRange(t - 90, t)
        val key = name.trim().lowercase()
        val mine = logs.filter { (foodId != null && it.foodId == foodId) || it.name.trim().lowercase() == key }
        fun ms(l: FoodLogEntity) = java.time.LocalDate.ofEpochDay(l.epochDay).atStartOfDay(Dates.zone).toInstant().toEpochMilli() + l.minuteOfDay * 60_000L
        val times = mine.map { l ->
            val others = logs.any { o -> o.id != l.id && o.epochDay == l.epochDay && kotlin.math.abs(o.minuteOfDay - l.minuteOfDay) <= 30 && o.kcal > 20 }
            uk.matty77o.leanline.engine.FoodGlucose.Time(ms(l), others)
        }
        uk.matty77o.leanline.engine.FoodGlucose.summarise(times, cgm.map { uk.matty77o.leanline.engine.FoodGlucose.Reading(it.epochMs, it.mmol) })
    }

    // ---------- achievements ----------
    suspend fun achievements(): Pair<List<uk.matty77o.leanline.engine.Achievements.Badge>, Map<String, uk.matty77o.leanline.engine.Achievements.Streak>> =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val ctx = getApplication<Application>()
            val t = Dates.today()
            val logged = dao.allLogs().groupBy { it.epochDay }.filterValues { l -> l.sumOf { it.kcal } >= 800 }.keys
            val weighs = dao.allWeights().map { it.epochDay }.toSet()
            val target = water.value.targetMl
            val days = dao.allDays()
            val hcWater = days.associate { it.epochDay to it.hcWaterMl }
            val waterDays = dao.allWater().groupBy { it.epochDay }.filter { (d, l) -> l.sumOf { it.ml } + (hcWater[d] ?: 0) >= target }.keys
            val ex = dao.allExercises()
            val lpLogs = dao.allLogs().filter { it.lemyPoints != null }
            val p = dashboard.value?.profile
            val stats = uk.matty77o.leanline.engine.Achievements.Stats(t, logged, weighs, waterDays,
                ex.count { it.notes.startsWith("${uk.matty77o.leanline.lemy.LemyName.value}'s lock") }, ex.count { it.notes.startsWith("I need more calories") },
                ex.map { it.epochDay }.toSet(), dashboard.value?.lostKg ?: 0.0, uk.matty77o.leanline.motivate.PepTalkPrefs.streak(ctx),
                dao.allMeasurements().size, dao.photosNow().size, days.filter { (it.steps ?: 0) >= 10_000 }.map { it.epochDay }.toSet(),
                p?.let { it.startWeightKg - it.targetWeightKg } ?: 0.0,
                lpLogs.map { it.epochDay }.toSet(), lpLogs.map { it.epochDay to (it.foodId ?: it.name.hashCode().toLong()) }.toSet().size,
                ctx.getSharedPreferences("lemypoints", Context.MODE_PRIVATE).getInt("shared_count", 0),
                ctx.getSharedPreferences("lemypoints", Context.MODE_PRIVATE).getInt("best_ratings", 0))
            val badges = uk.matty77o.leanline.engine.Achievements.badges(stats)
            val pause = seizurePauseDays().filter { it <= t }.toSet()
            // Celebrate anything new since last time (the first look just records what's already earned).
            val prefs = ctx.getSharedPreferences("achievements", Context.MODE_PRIVATE)
            val seen = prefs.getStringSet("seen", null)
            val earned = badges.filter { it.earned }.map { it.id }.toSet()
            if (seen != null) (earned - seen).mapNotNull { id -> badges.firstOrNull { it.id == id } }.firstOrNull()?.let { b ->
                message.value = "${b.emoji} New badge: ${b.title}!"
            }
            prefs.edit().putStringSet("seen", earned).apply()
            badges to mapOf(
                // Days in a seizure pause count as kept: logging was optional then.
                "Logging" to uk.matty77o.leanline.engine.Achievements.streak(logged + pause, t),
                "Weigh-ins" to uk.matty77o.leanline.engine.Achievements.streak(weighs + pause, t),
                "Water target" to uk.matty77o.leanline.engine.Achievements.streak(waterDays + pause, t),
                "Active days" to uk.matty77o.leanline.engine.Achievements.streak(ex.map { it.epochDay }.toSet(), t))
        }

    // ---------- meal plan ----------
    val planWeekStart = MutableStateFlow(java.time.LocalDate.ofEpochDay(Dates.today()).with(java.time.DayOfWeek.MONDAY).toEpochDay())
    @OptIn(ExperimentalCoroutinesApi::class)
    val planWeek = planWeekStart.flatMapLatest { s -> dao.planRange(s, s + 6) }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    fun savePlan(p: uk.matty77o.leanline.data.MealPlanEntity) = viewModelScope.launch { dao.savePlan(p) }
    fun deletePlan(p: uk.matty77o.leanline.data.MealPlanEntity) = viewModelScope.launch { dao.deletePlan(p) }

    data class Estimate(val grams: Double, val n: Nutrients, val note: String)

    /**
     * Estimates a planned dish: first from how much of it you've logged before (your real portion), then your saved
     * foods, then UK food data (CoFID) at a typical portion. Null if nothing sensible matches: never made up.
     */
    suspend fun estimateDish(text: String, slot: uk.matty77o.leanline.engine.PlanParse.MealSlot): Estimate? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val key = text.trim().lowercase()
        val past = dao.logsRange(Dates.today() - 180, Dates.today()).filter { it.name.trim().lowercase() == key || it.name.lowercase().startsWith("$key ") }
        if (past.isNotEmpty()) {
            val g = past.map { it.grams }.average()
            return@withContext Estimate(g, Nutrients(past.map { it.kcal }.average(), past.map { it.protein }.average(), past.map { it.fat }.average(),
                past.map { it.satFat }.average(), past.map { it.carbs }.average(), past.map { it.sugars }.average(), past.map { it.fibre }.average(),
                past.map { it.salt }.average()), "your usual portion (logged ${past.size}×)")
        }
        val ing = uk.matty77o.leanline.engine.IngredientParse.parse(text)
        val words = uk.matty77o.leanline.engine.PlanParse.searchWords(ing.searchName.ifBlank { text })
        if (words.length < 3) return@withContext null
        val local = dao.searchLocal(words).firstOrNull()
        val grams = ing.grams ?: local?.servingG ?: uk.matty77o.leanline.engine.PlanParse.typicalPortionG(slot)
        val assumed = if (ing.grams == null && local?.servingG == null) ", assumed ${grams.toInt()} g portion" else ""
        if (local != null) return@withContext Estimate(grams, Nutrition.forQuantity(local.per100(), grams), "from your saved food \"${displayName(local)}\"$assumed")
        val w = words.split(' ')
        val tries = listOf(words, w.takeLast(2).joinToString(" "), w.take(2).joinToString(" "), w.lastOrNull().orEmpty()).filter { it.length >= 3 }.distinct()
        val hit = tries.firstNotNullOfOrNull { q -> runCatching { uk.matty77o.leanline.data.CoFidDatabase.search(getApplication(), q, 10) }.getOrDefault(emptyList()).firstOrNull() }
            ?: return@withContext null
        Estimate(grams, Nutrition.forQuantity(hit.toFood().per100(), grams), "estimate from UK food data: ${hit.name}$assumed")
    }

    /** Best UK food data match for one ingredient (raw foods first), or null. */
    private suspend fun cofidFor(searchName: String): uk.matty77o.leanline.data.CoFidFood? {
        val words = searchName.split(' ').filter { it.isNotBlank() }
        val tries = listOf(searchName, words.takeLast(2).joinToString(" "), words.lastOrNull().orEmpty()).filter { it.length >= 3 }.distinct()
        return tries.firstNotNullOfOrNull { q -> runCatching { uk.matty77o.leanline.data.CoFidDatabase.search(getApplication(), q, 10) }.getOrDefault(emptyList())
            .sortedBy { if (it.name.contains("raw", true)) 0 else 1 }.firstOrNull() }
    }

    /**
     * Estimates a recipe-book plan's meal from its ingredients: your share of what everyone eats, plus anything marked
     * as yours only. Water, salt and pepper are skipped; anything without an amount is listed, never guessed.
     */
    suspend fun estimateRecipe(r: uk.matty77o.leanline.engine.RecipePlan.Recipe, h: uk.matty77o.leanline.engine.RecipePlan.Household, me: String?): Estimate? {
        val share = uk.matty77o.leanline.engine.RecipePlan.share(h, r.notes)
        var total = Nutrients.ZERO; var grams = 0.0; var matched = 0
        val notCounted = mutableListOf<String>(); val others = mutableListOf<String>()
        r.ingredients.forEach { line ->
            val c = uk.matty77o.leanline.engine.RecipePlan.classify(line, me, h.children)
            val portion = when (c.use) {
                uk.matty77o.leanline.engine.RecipePlan.Use.SHARED -> share
                uk.matty77o.leanline.engine.RecipePlan.Use.MINE -> 1.0
                uk.matty77o.leanline.engine.RecipePlan.Use.NOT_MINE -> { others += c.text.substringBefore('(').trim(); return@forEach }
                else -> return@forEach
            }
            val ing = uk.matty77o.leanline.engine.IngredientParse.parse(c.text)
            val g = c.gramsOverride ?: ing.grams ?: uk.matty77o.leanline.engine.PlanParse.packGrams(c.text)
            val hit = if (g != null && g > 0) cofidFor(ing.searchName) else null
            if (g == null || g <= 0 || hit == null) { notCounted += ing.name.substringBefore('(').trim().lowercase(); return@forEach }
            total += Nutrition.forQuantity(hit.toFood().per100(), g * portion); grams += g * portion; matched++
        }
        if (matched == 0) return null
        val note = buildString {
            append("From the recipe: your share")
            if (h.children.isNotEmpty() || h.adults != 1) append(" (${h.adults} adults" + (if (h.children.isNotEmpty()) " + ${h.children.joinToString(" and ")}" else "") + ")")
            append(", $matched ingredients matched to UK food data.")
            if (notCounted.isNotEmpty()) append(" Not counted (no amount or no match): ${notCounted.distinct().joinToString(", ")}.")
            if (others.isNotEmpty()) append(" Not yours: ${others.joinToString(", ")}.")
            r.planCarbs?.let { append(" Plan says ~$it g carbs.") }
        }
        return Estimate(grams, total, note)
    }

    /** Removes everything imported into the week starting [weekStart] (your own added meals stay). */
    fun clearImported(weekStart: Long) = viewModelScope.launch {
        dao.planRangeNow(weekStart, weekStart + 6).filter { it.source == "Imported" }.forEach { dao.deletePlan(it) }
        message.value = "Removed the imported meals from this week"
    }

    data class PlanImportResult(val dishes: Int, val estimated: Int, val shopping: Int, val basketKcal: Double, val basketMatched: Int, val unread: List<String>, val alreadyGot: Int = 0)

    /**
     * Imports a meal plan and/or shopping list into the week starting [weekStart]: planned dishes go on their days with
     * an estimate, shopping items go on your shopping list (merged with what's there), and the basket's calories are
     * estimated where the pack size is known.
     */
    suspend fun importPlan(uri: android.net.Uri, weekStart: Long): PlanImportResult = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val text = uk.matty77o.leanline.plan.PlanImport.text(getApplication(), uri)
        // Recipe-book plans ("Sun 3 Mar: Example chicken rice", Ingredients, Method): one meal per day, estimated from its recipe.
        if (uk.matty77o.leanline.engine.RecipePlan.looksLikeRecipes(text)) {
            val rp = uk.matty77o.leanline.engine.RecipePlan.parse(text, java.time.LocalDate.ofEpochDay(Dates.today()))
            val me = getApplication<Application>().getSharedPreferences("me", Context.MODE_PRIVATE).getString("name", null)
            var est = 0
            rp.recipes.forEach { r ->
                val day = r.date?.toEpochDay() ?: (weekStart + (r.day.value - 1))
                // Re-importing replaces the same meal rather than adding it twice.
                dao.planRangeNow(day, day).filter { it.source == "Imported" && it.name.equals(r.name, true) }.forEach { dao.deletePlan(it) }
                val e = estimateRecipe(r, rp.household, me)
                if (e != null) est++
                dao.savePlan(uk.matty77o.leanline.data.MealPlanEntity(epochDay = day, meal = "DINNER", name = r.name, grams = e?.grams,
                    kcal = e?.n?.kcal, protein = e?.n?.protein, carbs = e?.n?.carbs, fat = e?.n?.fat,
                    note = e?.note ?: ("No estimate yet: tap to add" + (r.planCarbs?.let { ". Plan says ~$it g carbs." } ?: "")), source = "Imported"))
            }
            rp.recipes.firstOrNull()?.date?.let { planWeekStart.value = it.with(java.time.DayOfWeek.MONDAY).toEpochDay() }
            return@withContext PlanImportResult(rp.recipes.size, est, 0, 0.0, 0, emptyList())
        }
        val parsed = uk.matty77o.leanline.engine.PlanParse.parse(text)
        var estimated = 0
        parsed.dishes.forEach { d ->
            val day = weekStart + (d.day.value - 1)
            val est = estimateDish(d.text, d.slot)
            if (est != null) estimated++
            dao.savePlan(uk.matty77o.leanline.data.MealPlanEntity(epochDay = day, meal = d.slot.name, name = d.text, grams = est?.grams,
                kcal = est?.n?.kcal, protein = est?.n?.protein, carbs = est?.n?.carbs, fat = est?.n?.fat, note = est?.note ?: "No estimate yet: tap to add", source = "Imported"))
        }
        val existing = shopping.value.filter { !it.done }.associateBy { it.name.lowercase() }
        var basket = 0.0; var matched = 0
        val found = mutableListOf<Skipped>()
        parsed.shopping.forEach { s ->
            val amount = (if (s.qty > 1) "${s.qty} ×" else "").trim()
            val need = stillNeed(s.name, amount, s.packGrams?.times(s.qty), found)
            if (need != null && s.name.lowercase() !in existing) dao.saveShopping(uk.matty77o.leanline.data.ShoppingItemEntity(name = s.name, amount = need, fromRecipe = "Imported plan"))
            val pack = s.packGrams ?: return@forEach
            val words = uk.matty77o.leanline.engine.PlanParse.searchWords(s.name)
            val w = words.split(' ')
            val hit = listOf(words, w.takeLast(2).joinToString(" "), w.lastOrNull().orEmpty()).filter { it.length >= 3 }.distinct()
                .firstNotNullOfOrNull { q -> runCatching { uk.matty77o.leanline.data.CoFidDatabase.search(getApplication(), q, 10) }.getOrDefault(emptyList())
                    .sortedBy { if (it.name.contains("raw", true)) 0 else 1 }.firstOrNull() }
            if (hit != null) { basket += hit.kcal * pack / 100.0 * s.qty; matched++ }
        }
        val prefs = getApplication<Application>().getSharedPreferences("meal_plan", Context.MODE_PRIVATE)
        prefs.edit().putLong("basket_week", weekStart).putFloat("basket_kcal", basket.toFloat()).putInt("basket_matched", matched)
            .putInt("basket_items", parsed.shopping.size).apply()
        setSkipped(skipped.value + found)
        PlanImportResult(parsed.dishes.size, estimated, parsed.shopping.size, basket, matched, parsed.ignored.take(10), found.size)
    }

    fun basketFor(weekStart: Long): Triple<Double, Int, Int>? {
        val p = getApplication<Application>().getSharedPreferences("meal_plan", Context.MODE_PRIVATE)
        if (p.getLong("basket_week", -1) != weekStart) return null
        return Triple(p.getFloat("basket_kcal", 0f).toDouble(), p.getInt("basket_matched", 0), p.getInt("basket_items", 0))
    }

    /** Logs a planned dish as eaten, using its estimate (you can edit the entry afterwards). */
    fun logPlanned(p: uk.matty77o.leanline.data.MealPlanEntity) = viewModelScope.launch {
        val k = p.kcal ?: return@launch
        dao.insertLog(FoodLogEntity(epochDay = p.epochDay, minuteOfDay = if (p.epochDay == Dates.today()) Dates.nowMinute() else when (p.meal) {
            "BREAKFAST" -> 480; "LUNCH" -> 750; "SNACKS" -> 900; else -> 1110 }, meal = p.meal, foodId = null, name = p.name, grams = p.grams ?: 0.0,
            kcal = k, protein = p.protein ?: 0.0, fat = p.fat ?: 0.0, satFat = 0.0, carbs = p.carbs ?: 0.0, sugars = 0.0, fibre = 0.0, salt = 0.0))
        message.value = "Logged ${p.name}"
    }

    // ---------- health and goals ----------
    /** Saves goals and health answers. Targets, Today, tips and reports all follow on the next refresh; history is untouched. */
    fun saveHealth(h: uk.matty77o.leanline.engine.HealthProfile) = viewModelScope.launch {
        val p = dao.profileNow() ?: return@launch
        dao.saveProfile(p.copy(health = h.encode(), usesInsulin = h.usesInsulin(p.usesInsulin)))
        uk.matty77o.leanline.data.SeizureAppBlock.syncConditions(getApplication(), h.hasEpilepsy, h.glucoseRelevant)
        uk.matty77o.leanline.ui.Tour.showSeizure = h.hasEpilepsy
        refreshWidget()
    }

    /** Personal recommendations from the profile, the last 7 days of food, weight change and exercise. */
    suspend fun insights(): List<uk.matty77o.leanline.engine.Recommender.Rec> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val m = dashboard.value ?: return@withContext emptyList()
        val p = m.profile
        val today = Dates.today()
        val logs = dao.logsRange(today - 7, today - 1).groupBy { it.epochDay }.filterValues { d -> d.sumOf { it.kcal } >= 800 }
        fun avg(f: (uk.matty77o.leanline.data.FoodLogEntity) -> Double) = if (logs.isEmpty()) null else logs.values.map { d -> d.sumOf(f) }.average()
        val weights = dao.allWeights()
        val ins = weights.map { uk.matty77o.leanline.engine.WeighIn(it.epochDay, it.morningKg ?: it.kg,
            uk.matty77o.leanline.engine.WeighContext.decode(it.context).trendWeight(it.morningKg != null)) }
        val rate = uk.matty77o.leanline.engine.Trend.rate(ins, 28)
        val days = dao.daysRange(today - 7, today - 1)
        val strength = dao.strengthRange(today - 6, today)
        uk.matty77o.leanline.engine.Recommender.make(uk.matty77o.leanline.engine.Recommender.Input(
            p.healthProfile(), m.targets, logs.size, avg { it.kcal }, avg { it.protein }, avg { it.fibre }, avg { it.sugars }, avg { it.satFat }, avg { it.salt }, avg { it.carbs },
            rate?.let { it.kgPerDay * 7 }, ((rate?.spanDays ?: 0L) / 7).toInt(), m.nowKg,
            dao.exercisesRange(today - 6, today).size + strength.map { it.epochDay }.distinct().size, strength.sumOf { it.sets },
            days.mapNotNull { it.steps }.takeIf { it.isNotEmpty() }?.average(), p.typicalSteps, p.usesInsulin))
    }

    // ---------- photo logging ----------
    /** Up to 3 foods that match a name from a photo: what you've got in, your saved foods, then UK food data (CoFID). */
    suspend fun photoCandidates(name: String): List<FoodEntity> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val q = name.lowercase().trim()
        val words = q.split(Regex("[^a-z]+")).filter { it.length >= 3 }
        val out = mutableListOf<FoodEntity>()
        dao.pantryNow().filter { uk.matty77o.leanline.engine.PantryStock.inStock(stockOf(it)) }.filter { p -> words.isNotEmpty() && words.all { w -> (p.name + " " + p.brand).lowercase().contains(w) } }.take(1).forEach { out += pantryFood(it) }
        runCatching { dao.searchLocal(q) }.getOrDefault(emptyList()).filter { it.source != "RECIPE" }.take(2).forEach { f -> if (out.none { it.name == f.name }) out += f }
        val tries = listOf(q) + words.sortedByDescending { it.length }
        for (t in tries) {
            if (out.size >= 3) break
            runCatching { uk.matty77o.leanline.data.CoFidDatabase.search(getApplication(), t, 5) }.getOrDefault(emptyList())
                .map { it.toFood() }.forEach { f -> if (out.size < 3 && out.none { it.name == f.name }) out += f }
        }
        out.take(3)
    }

    /** Saves the confirmed photo meal as a recipe (so it can be reused and edited), logs it, and keeps the photo with it. */
    suspend fun savePhotoMeal(name: String, items: List<Pair<FoodEntity, Double>>, meal: uk.matty77o.leanline.engine.Meal, photo: java.io.File?, day: Long = Dates.today()): Long {
        val id = newRecipe(name, 1)
        items.forEach { (f, g) ->
            val n = f.per100()
            dao.saveRecipeItem(uk.matty77o.leanline.data.RecipeItemEntity(recipeFoodId = id, name = displayName(f), grams = g, kcal = n.kcal, protein = n.protein,
                fat = n.fat, satFat = n.satFat, carbs = n.carbs, sugars = n.sugars, fibre = n.fibre, salt = n.salt, polyols = n.polyols))
        }
        recalcRecipe(id)
        photo?.let { uk.matty77o.leanline.net.FoodPhoto.attach(getApplication(), id, it) }
        dao.foodById(id)?.let { logFood(it, items.sumOf { it.second }, meal, day, if (day == Dates.today()) Dates.nowMinute() else when (meal) {
            uk.matty77o.leanline.engine.Meal.BREAKFAST -> 8 * 60; uk.matty77o.leanline.engine.Meal.LUNCH -> 12 * 60 + 30
            uk.matty77o.leanline.engine.Meal.DINNER -> 18 * 60 + 30; uk.matty77o.leanline.engine.Meal.SNACKS -> 15 * 60 }) }
        message.value = "Logged $name"
        return id
    }

    /** Logs a chain dish by its official (or printed) calories only, like Lemy's takeaway logging. */
    fun logMenuDish(name: String, kcal: Int) = viewModelScope.launch {
        dao.insertLog(FoodLogEntity(epochDay = Dates.today(), minuteOfDay = Dates.nowMinute(), meal = uk.matty77o.leanline.ui.mealForNow().name, foodId = null,
            name = "$name (takeaway)", grams = 1.0, kcal = kcal.toDouble(), protein = 0.0, fat = 0.0, satFat = 0.0, carbs = 0.0, sugars = 0.0, fibre = 0.0, salt = 0.0))
        message.value = "Logged $name ($kcal kcal, calories only)"
        refreshWidget()
    }

    // ---------- strength ----------
    fun strengthLog() = dao.strengthSince(Dates.today() - 56)
    fun addStrength(s: uk.matty77o.leanline.data.StrengthEntity) = viewModelScope.launch {
        if (uk.matty77o.leanline.data.ExerciseGate.blocked(getApplication())) { message.value = "Strength training is paused " + uk.matty77o.leanline.data.ExerciseGate.reason(getApplication()) + "."; return@launch }
        dao.insertStrength(s); message.value = "Logged ${s.sets} × ${s.reps} ${s.exercise}"
    }
    fun deleteStrength(s: uk.matty77o.leanline.data.StrengthEntity) = viewModelScope.launch { dao.deleteStrength(s) }
    fun deleteStrengthWithUndo(s: uk.matty77o.leanline.data.StrengthEntity) { deleteStrength(s); undo.value = "Removed ${s.exercise}" to { viewModelScope.launch { dao.insertStrength(s) }; Unit } }

    // ---------- what have I got ----------
    val pantry = dao.pantry().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    fun savePantry(i: uk.matty77o.leanline.data.PantryItemEntity) = viewModelScope.launch {
        // A hand edit: the amount left follows the count unless it was typed in.
        dao.savePantry(i.copy(updatedMs = System.currentTimeMillis())); uk.matty77o.leanline.sync.HouseholdSync.soon(getApplication())
    }

    private fun stockOf(p: uk.matty77o.leanline.data.PantryItemEntity) =
        uk.matty77o.leanline.engine.PantryStock.Item(p.name, p.brand, p.barcode, p.portionG, p.packG, p.count, p.gramsLeft)

    /** Takes [grams] of a matching item off What have I got (eaten, cooked or put in a recipe). Returns a short note, or null. */
    private suspend fun useFromPantry(name: String, barcode: String?, grams: Double): String? {
        if (grams <= 0) return null
        val items = dao.pantryNow()
        val hit = uk.matty77o.leanline.engine.PantryStock.match(items, ::stockOf, name, barcode)
            ?: uk.matty77o.leanline.engine.PantryStock.have(items, ::stockOf, name) ?: return null
        val (left, count) = uk.matty77o.leanline.engine.PantryStock.deduct(stockOf(hit), grams)
        dao.savePantry(hit.copy(gramsLeft = left, count = count, updatedMs = System.currentTimeMillis()))
        uk.matty77o.leanline.sync.HouseholdSync.soon(getApplication())
        return if (count == 0) "${hit.name} is used up" else left?.let { "${String.format(java.util.Locale.UK, "%.0f", it)} g of ${hit.name} left" } ?: "${hit.name}: $count left"
    }
    /** One receipt line, matched (or not) to a real food, for you to check. */
    data class ReceiptLine(val name: String, val qty: Int, val food: FoodEntity?, val place: String)

    /** Matches receipt lines to your saved foods first, then UK food data (CoFID). Lines with no match keep food = null. */
    suspend fun receiptLines(items: List<Pair<String, Int>>): List<ReceiptLine> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val ctx = getApplication<Application>()
        items.filter { uk.matty77o.leanline.engine.ReceiptMatch.isFood(it.first) }.map { (name, qty) ->
            var food: FoodEntity? = null
            for (q in uk.matty77o.leanline.engine.ReceiptMatch.queries(name)) {
                food = dao.searchLocal(q).firstOrNull { it.source != "RECIPE" && it.kcal > 0 }
                    ?: runCatching { uk.matty77o.leanline.data.CoFidDatabase.search(ctx, q, 5).firstOrNull()?.toFood() }.getOrNull()
                if (food != null) break
            }
            ReceiptLine(name, qty, food, uk.matty77o.leanline.engine.ReceiptMatch.place(name))
        }
    }

    /** Adds the checked lines to What have I got and ticks matching things off the shopping list. Returns (added, ticked). */
    suspend fun applyReceipt(lines: List<ReceiptLine>, allNames: List<String>): Pair<Int, Int> {
        var added = 0
        for (l in lines) {
            val f = l.food ?: continue
            dao.savePantry(pantryFrom(f, l.place, null, uk.matty77o.leanline.engine.SnackAdvisor.looksLikeSnack(f.name))
                .copy(count = l.qty, updatedMs = System.currentTimeMillis()))
            added++
        }
        var ticked = 0
        dao.shoppingNow().filter { !it.done }.forEach { s ->
            if (allNames.any { uk.matty77o.leanline.engine.ReceiptMatch.matchesShopping(it, s.name) }) { dao.saveShopping(s.copy(done = true)); ticked++ }
        }
        if (added > 0 || ticked > 0) uk.matty77o.leanline.sync.HouseholdSync.soon(getApplication())
        return added to ticked
    }

    fun deletePantry(i: uk.matty77o.leanline.data.PantryItemEntity) = viewModelScope.launch {
        dao.deletePantry(i); uk.matty77o.leanline.sync.HouseholdSync.deleted(getApplication(), "pantry", i.uid) }

    /** A pantry item from a saved, scanned or UK-data food (nutrition per 100 g). */
    fun pantryFrom(f: FoodEntity, place: String, portionG: Double?, snack: Boolean) = uk.matty77o.leanline.data.PantryItemEntity(
        place = place, name = f.name, brand = f.brand, barcode = f.barcode, portionG = portionG ?: f.servingG,
        packG = f.packageSize?.let { uk.matty77o.leanline.engine.PlanParse.packGrams(it) },
        kcal = f.kcal, protein = f.protein, fat = f.fat, carbs = f.carbs, sugars = f.sugars, fibre = f.fibre, salt = f.salt, isSnack = snack)

    fun pantryFood(i: uk.matty77o.leanline.data.PantryItemEntity) = FoodEntity(name = i.name, brand = i.brand, barcode = i.barcode, servingG = i.portionG,
        kcal = i.kcal, protein = i.protein, fat = i.fat, satFat = 0.0, carbs = i.carbs, sugars = i.sugars, fibre = i.fibre, salt = i.salt,
        source = "PANTRY", reliability = "From What have I got")

    fun snackOf(i: uk.matty77o.leanline.data.PantryItemEntity): uk.matty77o.leanline.engine.SnackAdvisor.Snack {
        val g = i.portion(); val k = g / 100.0
        return uk.matty77o.leanline.engine.SnackAdvisor.Snack(listOf(i.brand, i.name).filter { it.isNotBlank() && !i.name.contains(i.brand, true) }.joinToString(" ").ifBlank { i.name },
            g, i.kcal * k, i.carbs * k, i.sugars * k, i.place.lowercase().let { if (it == "cupboard") "cupboard" else it })
    }

    /** Your snacks in stock: only items ticked as snacks, so ingredients (cheese for cooking, lemon juice, ham) never count. */
    suspend fun snacksInStockNow() = dao.pantryNow().filter { uk.matty77o.leanline.engine.PantryStock.inStock(stockOf(it)) && it.isSnack }.map(::snackOf)
    fun snacksInStock() = pantry.value.filter { uk.matty77o.leanline.engine.PantryStock.inStock(stockOf(it)) && it.isSnack }.map(::snackOf)

    /** Typical single portions by kind, used only when the food named has no portion size (shown as an estimate). */
    private val TYPICAL_PORTION = mapOf("chocolate" to 45.0, "crisps" to 25.0, "biscuit" to 30.0, "sweets" to 40.0, "cake" to 70.0, "ice cream" to 70.0,
        "yoghurt" to 120.0, "drink" to 330.0, "fruit" to 120.0, "cereal bar" to 30.0, "nuts" to 30.0, "cheese" to 30.0)

    /** Works out the food you named for Lemy: your cupboards first, then your saved foods, then UK food data. */
    suspend fun findSnack(text: String): Pair<uk.matty77o.leanline.engine.SnackAdvisor.Snack, Long?>? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val q = text.lowercase().replace(Regex("(?i)\\b(i|i'm|im|want|wanna|fancy|a|an|some|the|please|bar of|packet of|bag of|can i have|could i have|have|eat|craving|really|just)\\b"), " ")
            .replace(Regex("[^a-z0-9 &'-]"), " ").replace(Regex("\\s+"), " ").trim()
        if (q.length < 3) return@withContext null
        val words = q.split(' ').filter { it.length >= 3 }
        dao.pantryNow().filter { uk.matty77o.leanline.engine.PantryStock.inStock(stockOf(it)) }.maxByOrNull { p -> words.count { w -> (p.name + " " + p.brand).lowercase().contains(w) } }
            ?.takeIf { p -> words.any { w -> (p.name + " " + p.brand).lowercase().contains(w) } }?.let { return@withContext snackOf(it) to null }
        dao.searchLocal(q).firstOrNull()?.let { f ->
            val g = f.servingG ?: TYPICAL_PORTION[uk.matty77o.leanline.engine.SnackAdvisor.kind(f.name)] ?: 50.0
            return@withContext uk.matty77o.leanline.engine.SnackAdvisor.Snack(displayName(f), g, f.kcal * g / 100, f.carbs * g / 100, f.sugars * g / 100) to f.id
        }
        val kind = uk.matty77o.leanline.engine.SnackAdvisor.kind(q)
        // Only the whole phrase or a recognised snack kind. Trying each word on its own matched random foods
        // ("steps" or "today" finding something), so Lemy recommended swaps for things you never asked about.
        val tries = (listOf(q) + listOfNotNull(kind) + (if (words.size == 1) words else emptyList())).distinct()
        val hit = tries.firstNotNullOfOrNull { t -> runCatching { uk.matty77o.leanline.data.CoFidDatabase.search(getApplication(), t, 5) }.getOrDefault(emptyList()).firstOrNull() }
            ?: return@withContext null
        val g = TYPICAL_PORTION[kind ?: uk.matty77o.leanline.engine.SnackAdvisor.kind(hit.name)] ?: 50.0
        uk.matty77o.leanline.engine.SnackAdvisor.Snack("${q.replaceFirstChar { it.uppercase() }} (typical ${g.toInt()} g, estimate)", g, hit.kcal * g / 100, hit.carbs * g / 100, hit.sugars * g / 100) to null
    }

    /** Puts a pantry item into one of your recipes, a portion at a time. */
    fun addPantryToRecipe(i: uk.matty77o.leanline.data.PantryItemEntity, recipeId: Long, grams: Double) = viewModelScope.launch {
        dao.saveRecipeItem(uk.matty77o.leanline.data.RecipeItemEntity(recipeFoodId = recipeId, name = listOf(i.brand, i.name).filter { it.isNotBlank() }.joinToString(" "),
            grams = grams, kcal = i.kcal, protein = i.protein, fat = i.fat, satFat = 0.0, carbs = i.carbs, sugars = i.sugars, fibre = i.fibre, salt = i.salt))
        recalcRecipe(recipeId)
        // Not taken off yet: a recipe is reused, so ingredients come off What have I got when you log eating it.
        message.value = "Added ${i.name} to the recipe"
    }

    // ---------- connections ----------
    val hcStatus = MutableStateFlow<HcStatus?>(null)
    val nsConfig = MutableStateFlow(Nightscout.config(app))
    val syncing = MutableStateFlow(false)
    private var lastAutoSync = 0L

    fun refreshHcStatus() = viewModelScope.launch { hcStatus.value = HealthSync.status(getApplication()) }

    /** Runs on app open/resume (at most every 5 minutes) and from the Sync buttons. */
    fun syncAll(force: Boolean) {
        if (syncing.value) return
        if (!force && System.currentTimeMillis() - lastAutoSync < 5 * 60_000) return
        lastAutoSync = System.currentTimeMillis()
        syncing.value = true
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val out = mutableListOf<String>()
            try {
                if (HealthSync.isAvailable(ctx) && HealthSync.granted(ctx).isNotEmpty())
                    out += kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { HealthSync.sync(ctx, dao) }
                refreshStride()
                if (Nightscout.config(ctx) != null) { out += Nightscout.sync(ctx, dao); uk.matty77o.leanline.glucose.GlucoseLemy.react(ctx) }
            } catch (e: Exception) { out += "Sync failed: ${e.message}" }
            hcStatus.value = HealthSync.status(ctx)
            // Health Connect can import a new weigh-in or today's food/activity context.
            // Keep the launcher widget aligned with the database after every sync attempt.
            refreshWidget()
            syncing.value = false
            if (force) message.value = out.joinToString("\n").ifBlank { "Nothing connected yet" }
        }
    }

    suspend fun testNightscout(cfg: NsConfig) = Nightscout.test(cfg)
    fun saveNightscout(url: String, cred: String, secret: Boolean) {
        Nightscout.save(getApplication(), url, cred, secret); nsConfig.value = Nightscout.config(getApplication()); syncAll(true)
    }
    fun disconnectNightscout() = viewModelScope.launch {
        Nightscout.disconnect(getApplication()); nsConfig.value = null; dao.clearGlucose(); message.value = "Nightscout disconnected"
    }


    // ---------- private, on-device weight-loss assistant ----------
    /** Answers from Lemy's own records. No personal data is sent to a remote service. */
    suspend fun assistantReply(question: String): String = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val q = question.lowercase(java.util.Locale.UK)
        val m = dashboard.value ?: return@withContext "Your dashboard is still loading. Try again shortly."
        val d = Dates.today()
        val logs = dao.logsRange(d, d)
        val weekLogs = dao.logsRange(d - 6, d)
        val total = logs.sumOf { it.kcal }
        val latest = weights.value.maxWithOrNull(compareBy({ it.epochDay }, { it.minuteOfDay }))
        val day = dao.dayNow(d)
        val toilet = dao.toiletRange(d, d)
        val drinks = dao.waterRange(d, d)
        val weekDays = dao.daysRange(d - 6, d)
        val weekToilet = dao.toiletRange(d - 6, d)
        val weekWater = dao.waterRange(d - 6, d)
        val weekExercises = dao.exercisesRange(d - 6, d)
        val weekWeights = weights.value.filter { it.epochDay >= d - 6 }.sortedWith(compareBy({ it.epochDay }, { it.minuteOfDay }))
        fun kcal(v: Double) = "%.0f kcal".format(java.util.Locale.UK, v)
        fun g(v: Double) = "%.1f g".format(java.util.Locale.UK, v)
        // Whole word only, so "update", "upload" or "cup" don't count as "weight went up".
        val up = Regex("\\bup\\b").containsMatchIn(q)
        uk.matty77o.leanline.engine.AssistantSafety.refusal(q)?.let { return@withContext it }
        when {
            "active day" in q || "rest day" in q || "weekly plan" in q -> {
                val active = m.profile.activeDaysOfWeek.split(',').mapNotNull { it.toIntOrNull()?.takeIf { day -> day in 1..7 } }.toSet()
                val names = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
                val labels = active.sorted().map { names[it - 1] }
                val todayType = if (active.isEmpty()) "no weekly split" else if (java.time.LocalDate.ofEpochDay(d).dayOfWeek.value in active) "active day" else "rest day"
                val planNote = when {
                    active.isEmpty() -> "No active/rest-day redistribution is configured."
                    m.profile.overrideKcal != null -> "A manual calorie override is active, so weekly redistribution is paused."
                    else -> "Configured active-day bonus: ${kcal(m.profile.activeDayBonusKcal)}. Rest days are reduced proportionally, with a safe calorie floor."
                }
                "Your weekly plan: ${if (labels.isEmpty()) "not configured" else labels.joinToString()}. $planNote " +
                    "Today is $todayType, with a current target of ${kcal(m.targets.kcal)} (typical-day baseline ${kcal(m.baseKcal)}). " +
                    "Today's macro targets are ${g(m.targets.protein)} protein, ${g(m.targets.fat)} fat and ${g(m.targets.carbs)} carbohydrate. " +
                    "Activity-day calorie changes are allocated through carbohydrate, keeping protein and fat targets steady across the week."
            }
            "sleep" in q && ("weight" in q || "loss" in q || "progress" in q) -> {
                val recorded = weekDays.mapNotNull { it.sleepHours }
                val delta = if (weekWeights.size >= 2) weekWeights.last().kg - weekWeights.first().kg else null
                "Across the last seven days, sleep was recorded on ${recorded.size} day(s), averaging ${recorded.takeIf { it.isNotEmpty() }?.average()?.let { uk.matty77o.leanline.engine.Hm.of(it, true) } ?: "not enough data"}. " +
                    "The recorded scale change over that period was ${delta?.let { uk.matty77o.leanline.ui.signedKg(it) } ?: "not enough weigh-ins"}. These records can show timing and patterns, but cannot prove sleep caused a weight change. Sleep energy remains included in resting expenditure."
            }
            ("step" in q || "walk" in q) && ("weight" in q || "scale" in q || "fluctuat" in q) -> {
                val recordedSteps = weekDays.mapNotNull { it.steps }
                val delta = if (weekWeights.size >= 2) weekWeights.last().kg - weekWeights.first().kg else null
                "Steps were recorded on ${recordedSteps.size} of the last seven days, averaging ${recordedSteps.takeIf { it.isNotEmpty() }?.average()?.let { "%.0f".format(java.util.Locale.UK, it) } ?: "not enough data"} per recorded day. " +
                    "The scale changed ${delta?.let { uk.matty77o.leanline.ui.signedKg(it) } ?: "not enough to compare"} over the same period. These records show timing, not proof that step count caused the weight change."
            }
            ("exercise" in q || "workout" in q || "activity" in q) && ("weight" in q || "scale" in q || "progress" in q) -> {
                val minutes = weekExercises.sumOf { it.minutes }
                val activeDays = weekExercises.map { it.epochDay }.distinct().size
                val delta = if (weekWeights.size >= 2) weekWeights.last().kg - weekWeights.first().kg else null
                "You logged ${weekExercises.size} exercise session(s), totalling ${"%.0f".format(java.util.Locale.UK, minutes)} minutes across ${activeDays} day(s) in the last week. " +
                    "The recorded scale change was ${delta?.let { uk.matty77o.leanline.ui.signedKg(it) } ?: "not enough weigh-ins"} over the same period. Exercise logs and scale changes can be compared descriptively, but they cannot establish causation or exact fat loss."
            }
            ("water" in q || "hydration" in q) && ("weight" in q || "scale" in q || "fluctuat" in q) -> {
                val totalMl = weekWater.sumOf { it.ml }
                val daysWithWater = weekWater.map { it.epochDay }.distinct().size
                val delta = if (weekWeights.size >= 2) weekWeights.last().kg - weekWeights.first().kg else null
                "Over the last seven days, ${weekWater.size} drinks totalling ${totalMl} ml were logged across ${daysWithWater} day(s). " +
                    "The recorded scale change was ${delta?.let { uk.matty77o.leanline.ui.signedKg(it) } ?: "not enough weigh-ins"}. Fluid intake changes body water and scale mass, but these entries do not measure total fluid balance or prove that hydration caused the change."
            }
            ("step" in q || "walk" in q) && ("week" in q || "weekly" in q || "average" in q) && !("weight" in q || "scale" in q) -> {
                val stats = uk.matty77o.leanline.engine.AssistantStats.averageRecorded(weekDays.mapNotNull { it.steps?.toDouble() })
                if (stats == null) "There are no recorded step totals in the last seven days."
                else "You recorded ${stats.total.toLong()} steps across ${stats.count} day(s) in the last seven days, averaging ${"%.0f".format(java.util.Locale.UK, stats.average)} steps per recorded day. Days without synced step data are excluded, not counted as zero."
            }
            "sleep" in q && ("week" in q || "weekly" in q || "average" in q) -> {
                val stats = uk.matty77o.leanline.engine.AssistantStats.averageRecorded(weekDays.mapNotNull { it.sleepHours })
                if (stats == null) "There are no recorded sleep durations in the last seven days."
                else "Your recorded sleep averaged ${uk.matty77o.leanline.engine.Hm.of(stats.average, true)} across ${stats.count} night(s) in the last seven days. Nights without a record are excluded. Sleep energy remains included in resting expenditure."
            }
            ("exercise" in q || "workout" in q) && ("week" in q || "weekly" in q || "average" in q || "how much" in q) -> {
                val minutes = weekExercises.sumOf { it.minutes }
                val sessions = weekExercises.size
                val days = weekExercises.map { it.epochDay }.distinct().size
                if (sessions == 0) "There are no exercise sessions logged in the last seven days."
                else "You logged $sessions exercise session(s), totalling ${"%.0f".format(java.util.Locale.UK, minutes.toDouble())} minutes across $days day(s) in the last seven days. Average session length: ${"%.0f".format(java.util.Locale.UK, minutes.toDouble() / sessions)} minutes. These are logged durations, not a measure of exact calories burned."
            }
            ("water" in q || "hydration" in q || "drink" in q) && ("week" in q || "weekly" in q || "average" in q) && !("weight" in q || "scale" in q) -> {
                val daily = weekWater.groupBy { it.epochDay }.values.map { entries -> entries.sumOf { it.ml }.toDouble() }
                val stats = uk.matty77o.leanline.engine.AssistantStats.averageRecorded(daily)
                if (stats == null) "There are no drink entries logged in the last seven days."
                else "You logged ${stats.total.toLong()} ml of drinks across ${stats.count} day(s), averaging ${"%.0f".format(java.util.Locale.UK, stats.average)} ml per day with entries. Days without drink entries are excluded; this is logged intake, not total body-water balance."
            }
            ("weight" in q || "scale" in q) && ("week" in q || "weekly" in q || "average" in q) -> {
                if (weekWeights.size < 2) "I need at least two weigh-ins in the last seven days to compare your weekly scale change."
                else {
                    val first = weekWeights.first()
                    val last = weekWeights.last()
                    "You have ${weekWeights.size} weigh-ins in the last seven days. From ${Dates.uk(first.epochDay)} to ${Dates.uk(last.epochDay)}, recorded scale weight changed ${uk.matty77o.leanline.ui.signedKg(last.kg - first.kg)}. This is scale change, not a direct measurement of fat loss."
                }
            }
            ("salt" in q || "sodium" in q) && ("weight" in q || "scale" in q || up || "fluctuat" in q) -> {
                val daysLogged = weekLogs.map { it.epochDay }.distinct().size
                val salt = weekLogs.sumOf { it.salt }
                "Your food log contains ${g(salt)} of salt over the last seven days across ${daysLogged} logged day(s). Higher sodium intake can temporarily affect water retention, but the food log may be incomplete and this alone cannot explain a scale change. Check the trend over several weigh-ins rather than one reading."
            }
            ("carb" in q || "glycogen" in q) && ("weight" in q || "scale" in q || up || "fluctuat" in q) -> {
                val daysLogged = weekLogs.map { it.epochDay }.distinct().size
                val carbs = weekLogs.sumOf { it.carbs }
                "You logged ${g(carbs)} of carbohydrate across ${daysLogged} day(s) in the last week. Changes in carbohydrate intake can change glycogen stores and the water stored alongside them, moving scale weight without an equivalent change in body fat. This is a possible mechanism, not a direct glycogen measurement."
            }
            ("toilet" in q || "urine" in q || "wee" in q || "bowel" in q || "poo" in q) && ("weight" in q || "scale" in q || "fluctuat" in q) -> {
                val urineMl = weekToilet.mapNotNull { it.urineMl }.sum()
                "Over the last seven days, ${weekToilet.size} toilet visits were logged, including ${weekToilet.count { it.urine }} urination events and ${weekToilet.count { it.bowel }} bowel movements. Recorded urine volume totals ${urineMl} ml; missing volumes are unknown. Urine and stool change scale mass, not calorie expenditure or body fat directly."
            }
            (("week" in q || "weekly" in q || "average" in q || "last 7" in q) &&
                listOf("protein", "fat", "carb", "fibre", "fiber", "sugar", "salt", "calor", "energy", "kcal").any { it in q }) -> {
                val loggedDays = weekLogs.groupBy { it.epochDay }
                if (loggedDays.isEmpty()) "There are no food entries in the last seven days to calculate an average."
                else {
                    val label = when {
                        "protein" in q -> "protein"
                        "fibre" in q || "fiber" in q -> "fibre"
                        "carb" in q -> "carbohydrate"
                        "sugar" in q -> "sugars"
                        "salt" in q -> "salt"
                        "fat" in q -> "fat"
                        else -> "energy"
                    }
                    val values = loggedDays.values.map { entries -> when (label) {
                        "protein" -> entries.sumOf { it.protein }
                        "fibre" -> entries.sumOf { it.fibre }
                        "carbohydrate" -> entries.sumOf { it.carbs }
                        "sugars" -> entries.sumOf { it.sugars }
                        "salt" -> entries.sumOf { it.salt }
                        "fat" -> entries.sumOf { it.fat }
                        else -> entries.sumOf { it.kcal }
                    } }
                    val average = values.average()
                    val unit = if (label == "energy") "kcal" else "g"
                    "Your average logged $label over the last seven days was ${if (unit == "kcal") kcal(average) else g(average)} per food-logged day, across ${loggedDays.size} day(s). This excludes days with no food entries, which may be unlogged rather than zero-intake days."
                }
            }
                        "protein" in q -> "Today: ${g(m.eaten.protein)} protein logged against ${g(m.targets.protein)}. ${if (m.eaten.protein <= m.targets.protein) "Remaining: ${g(m.targets.protein - m.eaten.protein)}." else "You are ${g(m.eaten.protein - m.targets.protein)} above the target."}"
            "fibre" in q || "fiber" in q -> "Today: ${g(m.eaten.fibre)} fibre logged. The current daily target is ${g(m.targets.fibre)}. Fibre values depend on the completeness of the food records you log."
            "salt" in q || "sodium" in q -> "Today's recorded salt: ${g(m.eaten.salt)} against a daily guide of ${g(m.targets.salt)}. UK labels report salt; sodium is not the same quantity."
            "sugar" in q -> "Today's logged sugars: ${g(m.eaten.sugars)}. Lemy's current daily target is ${g(m.targets.sugars)}."
            "saturat" in q || "fat" in q -> "Today: ${g(m.eaten.fat)} total fat and ${g(m.eaten.satFat)} saturates. Targets: ${g(m.targets.fat)} fat and ${g(m.targets.satFat)} saturates."
            "carb" in q -> "Today's logged carbohydrate: ${g(m.eaten.carbs)} against ${g(m.targets.carbs)}."
            "deficit" in q || "surplus" in q || "balance" in q || "burn" in q -> "Logged intake is ${kcal(total)} and estimated expenditure is ${kcal(m.expenditure.total)}. Current estimated balance: ${if (m.balanceKcal < 0) "deficit ${kcal(-m.balanceKcal)}" else "surplus ${kcal(m.balanceKcal)}"}. Expenditure is an estimate, not a direct measurement."
            ("eaten" in q || "intake" in q || "left" in q || "doing" in q || "remaining" in q) && "calor" !in q && "kcal" !in q &&
                uk.matty77o.leanline.engine.TodayRings.targetOf(uk.matty77o.leanline.ui.RingPrefs.focus(getApplication()), m.targets) != null -> {
                // The big ring's nutrient leads; calories follow.
                val f = uk.matty77o.leanline.ui.RingPrefs.focus(getApplication())
                val t = uk.matty77o.leanline.engine.TodayRings.targetOf(f, m.targets)!!
                val e = uk.matty77o.leanline.engine.TodayRings.foodValue(f, m.eaten.carbs, m.eaten.sugars, m.eaten.fat, m.eaten.satFat, m.eaten.salt, m.eaten.protein, m.eaten.fibre) ?: 0.0
                "Today: ${uk.matty77o.leanline.engine.TodayRings.foodText(f, e)} logged against your ${uk.matty77o.leanline.engine.TodayRings.foodText(f, t)} ${if (f.kind == uk.matty77o.leanline.engine.TodayRings.Kind.LIMIT) "limit" else "goal"}. " +
                    (if (f.kind == uk.matty77o.leanline.engine.TodayRings.Kind.LIMIT) (if (e <= t) "${uk.matty77o.leanline.engine.TodayRings.foodText(f, t - e)} left." else "${uk.matty77o.leanline.engine.TodayRings.foodText(f, e - t)} over.")
                     else (if (e < t) "${uk.matty77o.leanline.engine.TodayRings.foodText(f, t - e)} still to go." else "Goal reached.")) +
                    " Calories: ${kcal(total)} of ${kcal(m.targets.kcal)}."
            }
            ("calor" in q || "eaten" in q || "intake" in q) && !("highest" in q || "most calories" in q || "calorie dense" in q) -> "You've logged ${kcal(total)} today against a ${kcal(m.targets.kcal)} target. ${if (total <= m.targets.kcal) "${kcal(m.targets.kcal - total)} remains in the planned allowance." else "You're ${kcal(total - m.targets.kcal)} above the planned allowance."} This only reflects entries you've logged."
            "highest" in q || "most calories" in q || "calorie dense" in q -> {
                val monthly = "month" in q || "30 day" in q
                val periodLogs = if (monthly) dao.logsRange(d - 29, d) else weekLogs
                val period = if (monthly) "last 30 days" else "last seven days"
                val top = periodLogs.groupBy { it.name }.mapValues { (_, entries) -> entries.sumOf { it.kcal } }.entries.sortedByDescending { it.value }.take(5)
                if (top.isEmpty()) "There are no food entries in the $period to compare."
                else "Highest logged-calorie foods over the $period: " + top.joinToString("; ") { "${it.key}: ${kcal(it.value)}" } + ". These totals depend on what you recorded."
            }
            listOf("breakfast", "lunch", "dinner", "snack").any { it in q } -> {
                val meal = listOf("breakfast", "lunch", "dinner", "snack").first { it in q }
                val entries = logs.filter { entry -> if (meal == "snack") entry.meal.equals("SNACKS", true) else entry.meal.equals(meal, true) }
                "Today, ${meal.replaceFirstChar { it.uppercase() }}: ${kcal(entries.sumOf { it.kcal })} across ${entries.size} logged items. ${if (entries.isEmpty()) "Nothing has been recorded for this meal." else entries.joinToString { it.name }}."
            }
            ("weight" in q || "scale" in q || "weigh" in q) && !("why" in q || "increase" in q || "increased" in q || up || "fluctuat" in q) -> "Latest recorded weight: ${latest?.let { "%.2f kg on %s".format(java.util.Locale.UK, it.kg, Dates.uk(it.epochDay)) } ?: "not recorded"}. Smoothed trend: ${"%.2f".format(java.util.Locale.UK, m.trendKg)} kg. The trend reduces short-term water and digestive fluctuations."
            ("lost" in q || "progress" in q || "goal" in q || "target" in q || "prediction" in q) && !("week" in q || "weekly" in q || "average" in q) -> {
                val date = m.prediction.central.daysToTarget?.let { Dates.uk(d + it) } ?: "not currently predictable"
                "Journey: ${"%.2f".format(java.util.Locale.UK, m.lostKg)} kg lost from starting weight; ${"%.2f".format(java.util.Locale.UK, m.remainingKg)} kg to your ${m.profile.targetWeightKg} kg target (${"%.0f".format(java.util.Locale.UK, m.journeyPct * 100)}% complete). Current modelled target date: $date. Expected trend: ${"%.2f".format(java.util.Locale.UK, m.prediction.weeklyLossKg)} kg/week; modelled monthly equivalent: ${"%.2f".format(java.util.Locale.UK, m.prediction.monthlyLossKg)} kg. Basis: ${m.prediction.basis}."
            }
            "step" in q || "walk" in q -> "Today's recorded steps: ${day?.steps?.toString() ?: "not recorded"}. Estimated step energy: ${kcal(m.expenditure.kcalOf("Steps"))}. If no step data has synced, this may use your typical-step estimate."
            "sleep" in q -> "Today's recorded sleep: ${day?.sleepHours?.let { uk.matty77o.leanline.engine.Hm.of(it, true) } ?: "not recorded"}. Sleep energy is part of resting expenditure and is never added twice."
            "water" in q || "hydration" in q || "drink" in q -> "You've logged ${drinks.sumOf { it.ml }} ml of drinks today across ${drinks.size} entries. This is recorded intake, not a measurement of total body-water balance."
            "toilet" in q || "wee" in q || "urine" in q || "poo" in q || "bowel" in q -> "Today: ${toilet.size} logged toilet visits, ${toilet.count { it.urine }} with urination and ${toilet.count { it.bowel }} with a bowel movement. Recorded urine volume: ${toilet.mapNotNull { it.urineMl }.sum()} ml. Missing volumes remain unknown. Toilet events affect scale mass, not calorie expenditure."
            "week" in q || "weekly" in q || "average" in q -> {
                val s = uk.matty77o.leanline.engine.Reports.summarise(buildDays(d - 6, d))
                "Last 7 days: ${s.loggedDays} complete-looking food-log days. Average intake: ${s.avgIn?.let(::kcal) ?: "not enough data"}; average estimated expenditure: ${kcal(s.avgOut)}; average balance: ${s.avgBalance?.let { if (it < 0) "deficit ${kcal(-it)}" else "surplus ${kcal(it)}" } ?: "not available"}. Trend change: ${s.trendChangeKg?.let { "%.2f kg".format(java.util.Locale.UK, it) } ?: "not enough weigh-ins"}."
            }
            "why" in q || "increase" in q || "increased" in q || up || "fluctuat" in q -> {
                val change = explainLastChange()
                if (change == null) "I need at least two weigh-ins to compare changes. A short-term increase can reflect water, glycogen, food and fluid in the digestive system, urine or stool—not necessarily fat gain."
                else change.first + "\n" + change.second.joinToString("\n") { f -> "• ${f.label}: ${f.kg?.let { "%.2f kg".format(java.util.Locale.UK, it) } ?: "unknown"} — ${f.note}" } + "\nThese are estimates based on recorded information, not direct measurements."
            }
            else -> "I can analyse your logged calories, protein, fat, carbohydrates, sugars, estimated deficit, weight trend, target projection, steps, sleep, hydration, toilet entries and weekly averages. Try asking a specific question about one of those."
        }
    }

    // ---------- updates ----------
    fun checkUpdate(force: Boolean) = viewModelScope.launch {
        val u = Updater.check(getApplication(), force)
        update.value = u
        if (force && u == null) message.value = "You're on the latest version (build ${Updater.installedBuild})"
    }

    companion object {
        fun displayName(f: FoodEntity) = if (f.brand.isNotBlank() && !f.name.contains(f.brand, true)) "${f.brand} ${f.name}" else f.name
    }
}
