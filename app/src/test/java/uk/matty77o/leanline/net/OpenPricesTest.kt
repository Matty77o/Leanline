package uk.matty77o.leanline.net

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenPricesTest {
    @Test fun parsesDatedUkSterlingObservationsAndSortsNewestFirst() {
        val json = JSONObject(
            """{"items":[
              {"id":1,"price":"2.50","currency":"GBP","date":"2026-11-02","price_is_discounted":false,
               "location":{"osm_name":"Tesco","osm_address_city":"Huddersfield"},"proof":{"type":"PRICE_TAG"}},
              {"id":2,"price":"1.99","currency":"GBP","date":"2026-12-01","price_is_discounted":true,
               "price_without_discount":"2.50","location":{"osm_name":"ASDA","osm_address_city":"Leeds"},"proof":{"type":"RECEIPT"}}
            ]}"""
        )
        val prices = OpenPrices.parse(json)
        assertEquals(2, prices.size)
        assertEquals(2L, prices[0].id)
        assertEquals(1.99, prices[0].price, 0.001)
        assertTrue(prices[0].discounted)
        assertEquals(2.50, prices[0].priceWithoutDiscount!!, 0.001)
        assertEquals("ASDA · Leeds", prices[0].locationLabel)
        assertEquals("2026-11-02", prices[1].date)
    }

    @Test fun ignoresNonSterlingMissingAndMalformedPriceRows() {
        val json = JSONObject(
            """{"items":[
              {"id":1,"price":"2.50","currency":"EUR","date":"2026-11-02"},
              {"id":2,"price":"oops","currency":"GBP","date":"2026-11-02"},
              {"id":3,"currency":"GBP","date":"2026-11-02"},
              {"id":4,"price":"0","currency":"GBP","date":"bad"}
            ]}"""
        )
        val prices = OpenPrices.parse(json)
        assertEquals(1, prices.size)
        assertEquals(0.0, prices.single().price, 0.001)
        assertEquals(null, prices.single().date)
    }

    @Test fun emptyOrInvalidPayloadReturnsNoObservations() {
        assertTrue(OpenPrices.parse(JSONObject()).isEmpty())
        assertTrue(OpenPrices.parse(JSONObject("""{"items":[]}""")).isEmpty())
    }
}
