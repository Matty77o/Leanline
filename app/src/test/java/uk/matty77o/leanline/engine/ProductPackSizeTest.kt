package uk.matty77o.leanline.engine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import uk.matty77o.leanline.net.ProductPackSize
class ProductPackSizeTest {
 @Test fun parsesMultipackGrams() { val size=ProductPackSize.parse("4 x 35 g",false)!!; assertEquals(140.0,size.amount,1e-9); assertEquals("g",size.unit) }
 @Test fun parsesKilogramsAndLitres() { assertEquals(1500.0,ProductPackSize.parse("1.5 kg",false)!!.amount,1e-9); assertEquals(1500.0,ProductPackSize.parse("1.5 l",true)!!.amount,1e-9) }
 @Test fun parsesLiquidMultipacks() { assertEquals(990.0,ProductPackSize.parse("3 x 330 ml",true)!!.amount,1e-9) }
 @Test fun parsesSinglePackUnits() { assertEquals(500.0,ProductPackSize.parse("500 g",false)!!.amount,1e-9); assertEquals(500.0,ProductPackSize.parse("500 ml",true)!!.amount,1e-9) }
 @Test fun rejectsUnitThatDoesNotMatchNutritionBasis() { assertNull(ProductPackSize.parse("500 ml",false)); assertNull(ProductPackSize.parse("500 g",true)) }
 @Test fun rejectsUnknownOrInvalidPackSizes() { assertNull(ProductPackSize.parse(null,false)); assertNull(ProductPackSize.parse("family pack",false)); assertNull(ProductPackSize.parse("0 g",false)) }
}