package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import uk.matty77o.leanline.engine.DailyExtras.Item

class DailyExtrasTest {
    @Test fun caffeineFromNhsFigures() {
        assertEquals(100.0, DailyExtras.caffeineMg(Item("Example instant coffee", 250.0))!!.first, 0.01)
        assertEquals(75.0, DailyExtras.caffeineMg(Item("Example tea with milk", 250.0))!!.first, 0.01)
        assertEquals(40.0, DailyExtras.caffeineMg(Item("Example cola", 330.0))!!.first, 0.01)
        assertEquals(80.0, DailyExtras.caffeineMg(Item("Example energy drink", 250.0))!!.first, 0.01)
        assertNull(DailyExtras.caffeineMg(Item("Example decaf coffee", 250.0)))
        assertNull(DailyExtras.caffeineMg(Item("Example peppermint tea", 250.0)))
    }

    @Test fun unitsMatchNhsExamples() {
        assertEquals(2.1, DailyExtras.units(Item("Example red wine", 175.0))!!, 0.01)
        assertEquals(1.0, DailyExtras.units(Item("Example vodka", 25.0))!!, 0.01)
        assertEquals(2.4, DailyExtras.units(Item("Example lager 5.5%", 440.0))!!, 0.05)
        assertNull(DailyExtras.units(Item("Example ginger beer", 330.0)))
        assertNull(DailyExtras.units(Item("Example alcohol free lager", 330.0)))
    }

    @Test fun fiveADayWithNhsCaps() {
        val day = listOf(Item("Example apple", 160.0, false), Item("Example orange juice", 300.0), Item("Example apple juice", 150.0),
            Item("Example baked beans", 200.0, false), Item("Example chickpeas", 80.0, false), Item("Example raisins", 30.0, false),
            Item("Example oven chips", 150.0, false), Item("Example strawberry yoghurt", 125.0, false))
        assertEquals(2.0 + 1.0 + 1.0 + 1.0, DailyExtras.fiveADay(day), 0.01)
    }
}
