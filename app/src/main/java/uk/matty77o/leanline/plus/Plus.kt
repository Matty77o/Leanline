package uk.matty77o.leanline.plus

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.security.MessageDigest
import java.time.LocalDate

/**
 * Lemy Plus: the optional paid extras, in both the Google Play and GitHub versions.
 *
 * Never behind Plus: logging, targets, steps, water, weight, workouts and the exercise lock, every diabetes,
 * hypo, epilepsy and seizure feature, eating-disorder safeguards, Show my GP on the phone, rewards and Lemy.
 */
enum class PlusFeature(val label: String, val emoji: String, val blurb: String) {
    NO_ADS("No adverts", "🚫", "No banners anywhere, ever"),
    REPORTS("Unlimited doctor's reports", "🩺", "As many PDFs and emails to your GP as you like (one a month is free)"),
    FEAST_CUSTOM("Choose your own feast days", "🎉", "Tick and untick any holiday (free: set by your religion and region)"),
    MEAL_PLANNER("Meal planner", "🗓️", "Plan the week's dinners and turn them into a shopping list"),
    RECIPES("Recipes", "🍲", "Recipe from a link and recipes from around the world"),
    EATING_OUT("Eating out", "🍕", "Takeaway night planner and restaurant mode"),
    INSIGHTS("Deeper insights", "📊", "Food insights and 3-month or custom reports"),
    LEMY_EXTRAS("Lemy extras", "📸", "Photo booth and the animated show-off GIF"),
    HOME_LEMY("Your Lemy on your home screen", "🏠", "Your dressed-up Lemy as a home-screen icon, with the name you've given them"),
    ALL_GAMES("All snack games", "🎮", "All seven games for cravings (two are free)"),
    SEASONS("Seasonal themes and outfits", "🎄", "The app's colours change for the feast days you celebrate, and Lemy dresses head to toe for each one"),
    CHALLENGES("Every household challenge", "🏆", "Most calories burnt, active minutes, distance and workouts, plus today's duel, 10K days, team goal, weekend warrior, best day, most improved, streaks and the two-week race (the weekly step race is free)"),
    SOUNDS("Notification sounds and Lemy's voice", "🔔", "Pick Lemy's notification sound, and have Lemy say reminders out loud"),
}

/** A way to buy Plus, as Google Play prices it. */
data class PlusOffer(val id: String, val title: String, val price: String, val note: String, val token: String? = null)

object Plus {
    const val SUBSCRIPTION = "lemy_plus"              // base plans "monthly" and "yearly"
    const val LIFETIME = "lemy_plus_lifetime"         // one-off purchase

    private val _active = MutableStateFlow(false)
    /** Has Plus: bought through Google Play or unlocked with an access code, on a genuine copy of Lemy. */
    val active: StateFlow<Boolean> = _active
    private var purchased = false
    private var code = false
    @Volatile private var genuine = true
    /** Called when Plus switches on or off, so things like feast days can follow. */
    @Volatile var onChange: (() -> Unit)? = null

    /** Set by the app from the profile: no adverts for under-18s or anyone with eating-disorder history. */
    @Volatile var adsUnsuitable = false

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("plus", Context.MODE_PRIVATE)

    fun load(ctx: Context) {
        genuine = Integrity.genuine(ctx)
        // The code itself isn't kept, only its check, and it's checked again every start
        code = prefs(ctx).getString("code_hash", null)?.let { it in CODES } == true
        refresh()
    }
    fun setPurchased(on: Boolean) { purchased = on; refresh() }
    private fun refresh() {
        val was = _active.value
        _active.value = genuine && (purchased || code)
        if (was != _active.value) onChange?.invoke()
    }
    fun isGenuine() = genuine

    // ---------- access codes ----------
    // Only hashes live in the code: the codes themselves were handed out privately. Each is 16 random characters,
    // so working one out from its hash isn't practical.
    private val CODES = setOf(
        "9a25f8099f855068e1812c2d7efe7716e6208a604243f5686d6229fc19e1b87c",
        "1793464ce48c9700edfa197e08d904f9f29d0aa1cb865a42b8d8c1eb67280dd9")

    fun normalise(code: String) = code.uppercase().filter { it.isLetterOrDigit() }
    fun hash(code: String): String = MessageDigest.getInstance("SHA-256").digest(("leanline-plus:" + normalise(code)).toByteArray())
        .joinToString("") { "%02x".format(it) }
    fun isValid(code: String) = normalise(code).length >= 12 && hash(code) in CODES

    /** Unlocks Plus for good on this phone. False if the code isn't right or this copy has been changed. */
    fun redeem(ctx: Context, input: String): Boolean {
        if (!isValid(input) || !genuine) return false
        prefs(ctx).edit().putString("code_hash", hash(input)).apply()
        code = true; refresh(); return true
    }
    fun unlockedByCode() = code

    /** Adverts: never with Plus, and never for people they wouldn't suit. */
    fun adsOn() = !_active.value && !adsUnsuitable

    // ---------- one free doctor's report a month ----------
    private fun month(d: LocalDate = LocalDate.now()) = d.year * 100 + d.monthValue
    /** Can a doctor's report PDF be made now (Plus, or this month's free one not used yet)? */
    fun reportAvailable(ctx: Context) = _active.value || prefs(ctx).getInt("free_report_month", 0) != month()
    fun useFreeReport(ctx: Context) { if (!_active.value) prefs(ctx).edit().putInt("free_report_month", month()).apply() }
    fun nextFreeReport(): LocalDate = LocalDate.now().withDayOfMonth(1).plusMonths(1)

    /** For screenshot tests only. */
    fun previewState(active: Boolean) { _active.value = active }
}
