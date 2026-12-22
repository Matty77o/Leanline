package uk.matty77o.leanline.data

import android.content.Context
import uk.matty77o.leanline.engine.Kitchen

/** The cooking equipment, kept on this phone. Nothing set = recipes are shown as written. */
object KitchenStore {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("kitchen", Context.MODE_PRIVATE)

    fun load(ctx: Context): Kitchen.Kit = prefs(ctx).let { p ->
        Kitchen.Kit(oven = p.getString("oven", null)?.let { runCatching { Kitchen.Oven.valueOf(it) }.getOrNull() },
            hob = p.getString("hob", null)?.let { runCatching { Kitchen.Hob.valueOf(it) }.getOrNull() }, hobMax = p.getInt("hob_max", 9),
            microwave = p.getBoolean("microwave", false), ninja = p.getBoolean("ninja", false), airFryer = p.getBoolean("air_fryer", false),
            grill = p.getBoolean("grill", false), toaster = p.getBoolean("toaster", false), kettle = p.getBoolean("kettle", false),
            toastieMaker = p.getBoolean("toastie", false), slowCooker = p.getBoolean("slow_cooker", false),
            other = p.getString("other", "").orEmpty().split('\n').map { it.trim() }.filter { it.isNotBlank() })
    }

    fun save(ctx: Context, k: Kitchen.Kit) = prefs(ctx).edit().putString("oven", k.oven?.name).putString("hob", k.hob?.name).putInt("hob_max", k.hobMax)
        .putBoolean("microwave", k.microwave).putBoolean("ninja", k.ninja).putBoolean("air_fryer", k.airFryer).putBoolean("grill", k.grill)
        .putBoolean("toaster", k.toaster).putBoolean("kettle", k.kettle).putBoolean("toastie", k.toastieMaker).putBoolean("slow_cooker", k.slowCooker).putString("other", k.other.joinToString("\n")).apply()
}
