package uk.matty77o.leanline.engine

import java.math.BigDecimal

/** Drink amounts, shown exactly: 250 ml, 1.25 L, 2 L. Never rounded to the nearest 100 ml. */
object Fluid {
    /** Litres with only the digits needed: 1250 → "1.25", 1500 → "1.5", 2000 → "2", 250 → "0.25". */
    fun litres(ml: Int): String = BigDecimal(ml).divide(BigDecimal(1000)).stripTrailingZeros().toPlainString()
    /** Under a litre in ml, otherwise in litres. */
    fun label(ml: Int): String = if (ml < 1000) "$ml ml" else "${litres(ml)} L"
}
