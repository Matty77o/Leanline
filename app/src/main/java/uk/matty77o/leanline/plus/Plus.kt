package uk.matty77o.leanline.plus

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.security.MessageDigest

/**
 * Leanline Plus: the optional paid extras on the Google Play build.
 *
 * Never behind Plus: logging, targets, steps, water, weight, workouts and the exercise lock, every diabetes,
 * hypo, epilepsy and seizure feature, eating-disorder safeguards, the doctor's report, rewards and Lemy's basics.
 * The GitHub build has everything unlocked and no ads.
 */
enum class PlusFeature(val label: String, val emoji: String, val blurb: String) {
    NO_ADS("No adverts", "🚫", "No banners anywhere, ever"),
    MEAL_PLANNER("Meal planner", "🗓️", "Plan the week's dinners and turn them into a shopping list"),
    RECIPES("Recipes", "🍲", "Recipe from a link and recipes from around the world"),
    EATING_OUT("Eating out", "🍕", "Takeaway night planner and restaurant mode"),
    INSIGHTS("Deeper insights", "📊", "Food insights and 3-month or custom reports"),
    LEMY_EXTRAS("Lemy extras", "📸", "Photo booth and the animated show-off GIF"),
    ALL_GAMES("All snack games", "🎮", "All seven games for cravings (two are free)"),
}

/** A way to buy Plus, as Google Play prices it. */
data class PlusOffer(val id: String, val title: String, val price: String, val note: String, val token: String? = null)

object Plus {
    const val SUBSCRIPTION = "leanline_plus"          // base plans "monthly" and "yearly"
    const val LIFETIME = "leanline_plus_lifetime"     // one-off purchase

    private val _active = MutableStateFlow(!Store.isPlay)
    /** Has Plus: always on the GitHub build; on Play, bought or unlocked with an access code. */
    val active: StateFlow<Boolean> = _active
    private var purchased = false
    private var code = false

    /** Set by the app from the profile: no adverts for under-18s or anyone with eating-disorder history. */
    @Volatile var adsUnsuitable = false

    /** For screenshot tests: show the Play paywall on the GitHub build. */
    @Volatile var previewAsPlay = false

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("plus", Context.MODE_PRIVATE)

    fun load(ctx: Context) { code = prefs(ctx).getBoolean("code", false); refresh() }
    fun setPurchased(on: Boolean) { purchased = on; refresh() }
    private fun refresh() { _active.value = !Store.isPlay || purchased || code }

    // ---------- access codes ----------
    // Only hashes live in the code: the codes themselves were handed out privately. Each is 16 random characters,
    // so guessing one from its hash isn't practical.
    private val CODES = setOf(
        "9a25f8099f855068e1812c2d7efe7716e6208a604243f5686d6229fc19e1b87c",
        "1793464ce48c9700edfa197e08d904f9f29d0aa1cb865a42b8d8c1eb67280dd9")

    fun normalise(code: String) = code.uppercase().filter { it.isLetterOrDigit() }
    fun hash(code: String): String = MessageDigest.getInstance("SHA-256").digest(("leanline-plus:" + normalise(code)).toByteArray())
        .joinToString("") { "%02x".format(it) }
    fun isValid(code: String) = normalise(code).length >= 12 && hash(code) in CODES

    /** Unlocks Plus for good on this phone. False if the code isn't right. */
    fun redeem(ctx: Context, input: String): Boolean {
        if (!isValid(input)) return false
        prefs(ctx).edit().putBoolean("code", true).apply()
        code = true; refresh(); return true
    }
    fun unlockedByCode() = code

    /** For screenshot tests only: show the locked (or unlocked) Play state. */
    fun previewState(active: Boolean) { previewAsPlay = true; _active.value = active }

    /** Adverts only on the Play build, never with Plus, and never for people they wouldn't suit. */
    fun adsOn() = Store.isPlay && !_active.value && !adsUnsuitable
}
