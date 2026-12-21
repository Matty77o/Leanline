package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Example foods only. */
class PantrySyncTest {
    private fun item(name: String, count: Int, pack: Double?, left: Double? = null) = PantryStock.Item(name, "", null, null, pack, count, left)

    @Test fun deductsGramsAndCounts() {
        val pasta = item("Example pasta", 2, 500.0)
        assertEquals(800.0 to 2, PantryStock.deduct(pasta, 200.0))
        assertEquals(0.0 to 0, PantryStock.deduct(pasta, 1200.0))
        assertEquals(null to 2, PantryStock.deduct(item("Example eggs", 3, null), 60.0))
        assertFalse(PantryStock.inStock(item("Example rice", 1, 1000.0, 0.0)))
    }

    @Test fun matchesByNameWords() {
        val l = listOf(item("Example cheddar", 1, 200.0), item("Example pasta", 1, 500.0))
        assertEquals("Example pasta", PantryStock.match(l, { it }, "Example pasta, cooked", null)?.name)
        assertNull(PantryStock.match(l, { it }, "Example apple", null))
    }

    @Test fun mergeNewestWinsAndDeletesSpread() {
        val seen = mapOf("a" to SyncMerge.Seen(SyncMerge.hash("A"), 100), "b" to SyncMerge.Seen(SyncMerge.hash("B"), 100))
        val mine = SyncMerge.local(mapOf("a" to "A2"), seen, 500)          // edited a, deleted b
        val theirs = listOf(SyncMerge.Rec("a", 300, false, "A remote"), SyncMerge.Rec("c", 200, false, "C"))
        val m = SyncMerge.merge(mine, theirs).associateBy { it.uid }
        assertEquals("A2", m["a"]!!.body); assertTrue(m["b"]!!.deleted); assertEquals("C", m["c"]!!.body)
        assertEquals(m.values.toList().sortedBy { it.uid }, SyncMerge.decode(SyncMerge.encode(m.values.toList())).sortedBy { it.uid })
    }

    @Test fun spoons() {
        val sugar = SpoonGuide.ALL.first { it.name.startsWith("Sugar") }
        assertEquals(12.6, SpoonGuide.grams(sugar, SpoonGuide.Spoon.TBSP, 1.0, false)!!, 0.01)
        assertEquals(7.5, SpoonGuide.grams(sugar, SpoonGuide.Spoon.TSP, 1.0, true)!!, 0.01)
        assertNull(SpoonGuide.grams(SpoonGuide.ALL.first { it.name == "Salt" }, SpoonGuide.Spoon.TSP, 1.0, true))
    }
}
