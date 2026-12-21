package uk.matty77o.leanline.engine

/**
 * Household sync without changing how the app saves things: each sync compares what's on the phone with what it
 * looked like after the last sync (by a fingerprint of each item), so new, edited and deleted items are found by
 * difference. Then the phone's and the shared copy are merged item by item: the newest change wins.
 */
object SyncMerge {
    /** One item. [body] is its contents as text; [deleted] marks a removal so the other phone removes it too. */
    data class Rec(val uid: String, val updated: Long, val deleted: Boolean, val body: String)

    /** What the phone looked like after the last sync: uid → (fingerprint, last change time). */
    data class Seen(val hash: String, val updated: Long)

    fun hash(body: String): String = java.security.MessageDigest.getInstance("SHA-256").digest(body.toByteArray()).take(12).joinToString("") { "%02x".format(it) }

    /** The phone's items as records: unchanged ones keep their time, changed and new ones get [now], missing ones become deletions. */
    fun local(current: Map<String, String>, seen: Map<String, Seen>, now: Long): List<Rec> {
        val out = current.map { (uid, body) ->
            val s = seen[uid]
            Rec(uid, if (s != null && s.hash == hash(body)) s.updated else now, false, body)
        }.toMutableList()
        seen.keys.filter { it !in current }.forEach { out += Rec(it, now, true, "") }
        return out
    }

    /** Newest change wins; on a tie a deletion wins (so a removed item doesn't come back). */
    fun merge(a: List<Rec>, b: List<Rec>): List<Rec> = (a + b).groupBy { it.uid }.map { (_, l) ->
        l.maxWith(compareBy<Rec> { it.updated }.thenBy { it.deleted })
    }

    /** Drops deletions older than [keepDays] so the shared copy stays small. */
    fun prune(l: List<Rec>, now: Long, keepDays: Int = 60) = l.filter { !it.deleted || now - it.updated < keepDays * 86_400_000L }

    // ---- compact text format: one record per line, tab separated, body escaped ----
    fun encode(l: List<Rec>): String = l.joinToString("\n") { r ->
        listOf(r.uid, r.updated.toString(), if (r.deleted) "1" else "0", r.body.replace("\\", "\\\\").replace("\n", "\\n").replace("\t", "\\t")).joinToString("\t")
    }
    fun decode(s: String): List<Rec> = s.lineSequence().filter { it.isNotBlank() }.mapNotNull { line ->
        val p = line.split('\t', limit = 4)
        if (p.size < 4) return@mapNotNull null
        val body = buildString { var i = 0; val t = p[3]
            while (i < t.length) { val c = t[i]
                if (c == '\\' && i + 1 < t.length) { when (t[i + 1]) { 'n' -> append('\n'); 't' -> append('\t'); else -> append(t[i + 1]) }; i += 2 } else { append(c); i++ } } }
        Rec(p[0], p[1].toLongOrNull() ?: 0, p[2] == "1", body)
    }.toList()
}
