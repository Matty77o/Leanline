package uk.matty77o.leanline.engine

import java.util.Locale

/**
 * Restaurants and takeaways for LemyPoints. LemyPoints is for meals that are proven healthy, so places built around
 * burgers, fried chicken, pizza, kebabs or doughnuts don't get the option at all. Places with real healthy choices do,
 * but only for items with full official nutrition (calories alone aren't enough) that come in at 8 LP or under.
 */
object LemyPointsPlaces {
    /** Never LemyPoints, whatever the item. */
    private val excluded = listOf("mcdonald", "burger king", "kfc", "domino", "pizza hut", "papa john", "five guys", "taco bell", "popeyes",
        "wendy", "doner", "döner", "kebab", "wingstop", "krispy kreme", "morley", "chicken cottage", "greggs", "tim hortons", "chopstix",
        "chicken shop", "fried chicken", "pizza", "chippy", "fish and chip", "fish & chip", "burger", "donut", "doughnut")

    /** Places with healthy choices that can have LemyPoints picks. */
    val eligible = listOf("Pret", "Itsu", "Wagamama", "Nando's", "Leon", "Subway", "Costa", "Starbucks", "Caffe Nero", "Pure", "Tortilla", "Honest Greens", "Farmer J", "Tossed")

    fun allowed(place: String): Boolean {
        val p = place.lowercase(Locale.UK)
        return p.isNotBlank() && excluded.none { p.contains(it) }
    }

    data class Pick(val place: String, val name: String, val perServing: Nutrients, val source: String, val meal: String = "lunch")

    /** Official nutrition per serving, copied from each item's page on the chain's own website (checked 1 January 2027). */
    val picks = listOf(
        Pick("Pret", "Souper Greens soup", Nutrients(146.0, 10.0, 4.9, 0.5, 12.7, 3.8, 5.3, 1.62), "pret.co.uk/en-GB/products/UK020248"),
        Pick("Pret", "Souper Tomato soup", Nutrients(183.0, 5.4, 10.9, 1.0, 14.2, 12.8, 3.5, 1.55), "pret.co.uk/en-GB/products/UK006220"),
        Pick("Pret", "Rich Garam Masala Lentil soup", Nutrients(209.0, 8.8, 3.3, 0.4, 32.5, 13.9, 7.3, 2.15), "pret.co.uk/en-GB/products/UK020865"),
        Pick("Pret", "Chilli Chicken Broth", Nutrients(121.0, 8.7, 2.6, 0.7, 14.8, 4.4, 1.8, 2.48), "pret.co.uk/en-GB/products/UK020435"),
    )
}
