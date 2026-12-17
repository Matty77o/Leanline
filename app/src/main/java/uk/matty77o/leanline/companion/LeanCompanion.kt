package uk.matty77o.leanline.companion

import android.content.Context
import java.time.LocalDate

data class CompanionState(
    val xp: Int,
    val streak: Int,
    val lastCheckIn: String,
    val outfit: String,
    val popupsEnabled: Boolean,
    val overlayEnabled: Boolean
) {
    val level: Int get() = xp / 250 + 1
    val levelProgress: Int get() = xp % 250
}

object LeanCompanion {
    private const val PREFS = "lean_companion_v1"
    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun state(context: Context): CompanionState {
        val p = prefs(context)
        return CompanionState(
            p.getInt("xp", 0),
            p.getInt("streak", 0),
            p.getString("last_checkin", "").orEmpty(),
            p.getString("outfit", "leaf_bandana").orEmpty(),
            p.getBoolean("popups", true),
            p.getBoolean("overlay", false)
        )
    }

    fun checkIn(context: Context): CompanionState {
        val p = prefs(context)
        val today = LocalDate.now().toString()
        val last = p.getString("last_checkin", "").orEmpty()
        if (last == today) return state(context)
        val yesterday = LocalDate.now().minusDays(1).toString()
        val streak = if (last == yesterday) p.getInt("streak", 0) + 1 else 1
        p.edit().putString("last_checkin", today).putInt("streak", streak)
            .putInt("xp", p.getInt("xp", 0) + 15).apply()
        return state(context)
    }

    fun claimQuest(context: Context, questId: String, points: Int = 20): Boolean {
        val p = prefs(context)
        val key = "quest_${LocalDate.now()}_$questId"
        if (p.getBoolean(key, false)) return false
        p.edit().putBoolean(key, true).putInt("xp", p.getInt("xp", 0) + points).apply()
        return true
    }

    fun questClaimed(context: Context, questId: String): Boolean =
        prefs(context).getBoolean("quest_${LocalDate.now()}_$questId", false)

    fun setOutfit(context: Context, outfit: String) {
        prefs(context).edit().putString("outfit", outfit).apply()
    }

    fun setPopups(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("popups", enabled).apply()
    }

    fun setOverlay(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("overlay", enabled).apply()
    }
}
