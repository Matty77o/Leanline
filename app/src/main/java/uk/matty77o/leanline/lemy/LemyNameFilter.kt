package uk.matty77o.leanline.lemy

import android.content.Context

/**
 * Keeps Lemy's name friendly. Names are checked after squashing leetspeak (f4ck, 5h1t), spaces, dots and repeated
 * letters (fuuuck), against a blocklist (kept ROT13-encoded so the source isn't a list of rude words). After three
 * refused names he keeps "Lemy" and customising is switched off for good on this install (cleared by uninstalling).
 */
object LemyNameFilter {
    private fun rot13(s: String) = s.map { c -> when (c) { in 'a'..'z' -> 'a' + (c - 'a' + 13) % 26; in 'A'..'Z' -> 'A' + (c - 'A' + 13) % 26; else -> c } }.joinToString("")
    private val ANYWHERE = listOf("pag", "shpx", "shx", "spx", "fuvg", "phag", "xhag", "jnax", "gjng", "ovgpu", "onfgneq", "obyybpx", "oryyraq", "zvatr", "abapr", "fyhg", "juber", "cbea", "cravf", "intvan", "qvyqb", "crqb", "cnrqb", "encvfg", "avttn", "avtn", "avte", "snttbg", "ergneq", "fcnm", "fcnfgvp", "genaal", "anmv", "uvgyre", "xvxr", "puvax", "tbbx", "wvunq", "pbpxfhpx", "oybjwbo", "unaqwbo", "znfgheo", "betnfz", "ubeal", "obare", "rerpgvba", "pyvg", "nahf", "fpebghz", "grfgvpyr", "frzra", "fcrez", "wvmm", "funt", "cvff", "ohttre", "fbqbzv", "vaprfg", "fhvpvq", "xvyylbhefrys", "zheqre", "greebevfg", "zbyrfg", "tebcr", "gvggl", "gvggvrf", "snaal", "fxnax", "cebfgvghg", "ubbxre", "pbpnvar", "urebva", "qvpxurnq", "nffubyr", "nefrubyr", "qhzonff", "wnpxnff", "zbgures", "frkl", "kkk").map { rot13(it) }
    private val WHOLE = listOf("nff", "nefr", "pbpx", "qvpx", "cevpx", "frk", "phz", "pbba", "jbt", "qlxr", "cbbs", "ubzb", "gvg", "gvgf", "phpx", "abo", "xabo", "tnl", "yrfob", "snt", "chor", "cbb", "cbbc", "gheq", "ohgg", "ohz", "uryy", "qnza", "tbq", "wrfhf", "nyynu", "ubr", "nany", "penc", "zrgu", "jrrq", "obzo", "fcvp", "cnxv", "avttre", "avtre", "encr", "obbo", "obbof", "ahqr", "xlf", "vfvf", "xxx", "cvzc", "fgbare").map { rot13(it) }.toSet()

    private val LEET = mapOf('0' to 'o', '1' to 'i', '!' to 'i', '|' to 'i', '3' to 'e', '4' to 'a', '@' to 'a', '5' to 's', '$' to 's',
        '7' to 't', '+' to 't', '8' to 'b', '9' to 'g', '6' to 'g', '2' to 'z', '(' to 'c', '<' to 'c', '€' to 'e', '£' to 'l')

    /** Lowercase, leetspeak to letters, accents and symbols off. Keeps spaces between words. */
    fun normalise(s: String): String {
        val base = java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
        return base.map { LEET[it] ?: it }.joinToString("").replace(Regex("[^a-z ]"), "")
    }
    /** Repeated letters squashed: "fuuuck" → "fuck". */
    private fun collapse(s: String) = s.replace(Regex("(.)\\1+"), "$1")
    /** A word matches as written, or squashed (only when squashing it can't turn it into a harmless short word). */
    private fun hit(text: String, w: String, whole: Boolean): Boolean {
        val cw = collapse(w)
        val useSquashed = cw == w || cw.length >= 5
        return if (whole) text == w || (useSquashed && collapse(text) == cw)
        else text.contains(w) || (useSquashed && collapse(text).contains(cw))
    }

    /** True when the name is fine. */
    fun ok(name: String): Boolean {
        val n = normalise(name)
        val joined = n.replace(" ", "")
        val words = n.split(" ").filter { it.isNotBlank() }
        for (w in ANYWHERE) if (hit(joined, w, false) || (w.length >= 4 && hit(joined.reversed(), w, false))) return false
        for (w in WHOLE) if (hit(joined, w, true) || words.any { hit(it, w, true) }) return false
        return true
    }

    // ---------- tries and the lockout (stored in no-backup space: gone when the app is uninstalled) ----------
    const val MAX_TRIES = 3
    private fun file(ctx: Context, n: String) = java.io.File(ctx.noBackupFilesDir, n)
    fun locked(ctx: Context) = file(ctx, "lemy_name_locked").exists()
    fun refusals(ctx: Context) = runCatching { file(ctx, "lemy_name_refusals").readText().trim().toInt() }.getOrDefault(0)

    sealed interface Result {
        data class Accepted(val name: String) : Result
        data class Refused(val triesLeft: Int) : Result
        data object LockedOut : Result
    }

    /** Tries a new name: accepted, refused (with tries left) or, on the last refusal, customising is locked. */
    fun tryName(ctx: Context, raw: String): Result {
        if (locked(ctx)) return Result.LockedOut
        val name = LemyName.clean(raw)
        if (ok(name)) return Result.Accepted(name)
        val n = refusals(ctx) + 1
        file(ctx, "lemy_name_refusals").writeText(n.toString())
        if (n >= MAX_TRIES) {
            file(ctx, "lemy_name_locked").writeText("1")
            LemyLook.save(ctx, LemyLook.load(ctx).copy(name = "Lemy"))
            return Result.LockedOut
        }
        return Result.Refused(MAX_TRIES - n)
    }

    const val REFUSED = "I don't wanna be called that. Can you try something else?"
    const val LOCKED = "Thanks for calling me Lemy and using your name tag. Unfortunately, you won't be able to customise me any more."
}
