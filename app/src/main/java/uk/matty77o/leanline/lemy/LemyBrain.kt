package uk.matty77o.leanline.lemy

import java.util.Locale
import kotlin.math.roundToInt
import kotlin.random.Random

enum class Mood { HAPPY, SAD, CHEEKY, SURPRISED, PROUD, WORRIED, SLEEPY, ANGRY }

data class Line(val text: String, val mood: Mood)

/** One piece of text read off the screen, in reading order. */
data class ScreenText(val text: String, val top: Int = 0)

data class MenuItem(val name: String, val kcal: Int)

/** What Lemy knows about today, saved by the app whenever the dashboard changes. */
data class DaySnapshot(
    val kcalTarget: Double,
    val kcalEaten: Double,
    val carbsTarget: Double,
    val carbsEaten: Double,
    val weekChangeKg: Double?,
    val isToday: Boolean,
    /** Extra calories planned for a takeaway tonight, if any. */
    val takeawayTonight: Double? = null,
    /** The big ring's nutrient ("SUGARS", "FAT"…) with today's amount and target, when it isn't calories. */
    val focus: String? = null, val focusEaten: Double = 0.0, val focusTarget: Double = 0.0
) {
    /** "about 18 g sugar left" / "6 g sugar over", or null when calories are the focus. */
    val focusLeftText: String? get() {
        val m = focus?.let { f -> uk.matty77o.leanline.engine.TodayRings.Metric.entries.firstOrNull { it.name == f } } ?: return null
        if (focusTarget <= 0 || uk.matty77o.leanline.engine.TodayRings.foodValue(m, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0) == null) return null
        val left = focusTarget - focusEaten
        return if (m.kind == uk.matty77o.leanline.engine.TodayRings.Kind.GOAL)
            (if (left > 0) uk.matty77o.leanline.engine.TodayRings.foodText(m, left) + " still to go" else "your " + m.label.lowercase() + " goal hit")
        else if (left >= 0) uk.matty77o.leanline.engine.TodayRings.foodText(m, left) + " left" else uk.matty77o.leanline.engine.TodayRings.foodText(m, -left) + " over"
    }
    val kcalLeft get() = kcalTarget - kcalEaten
    val carbsLeft get() = carbsTarget - carbsEaten
}

/**
 * Lemy's brain: reads what's on screen in UK supermarket apps and Uber Eats, Deliveroo and Just Eat, and decides
 * what to say. Pure Kotlin so it can be unit tested. It never invents calories: if a menu doesn't
 * show them, Lemy says so. It never gives insulin or medication advice.
 */
object LemyBrain {
    const val SAINSBURYS = "com.sainsburys.gol"
    const val UBER_EATS = "com.ubercab.eats"
    const val DELIVEROO = "com.deliveroo.orderapp"
    const val JUST_EAT = "com.justeat.app.uk"
    /** Supermarket apps: Lemy looks up the product on screen and finds lighter ones like it when you tap him. */
    val groceries = mapOf(
        SAINSBURYS to "Sainsbury's", "com.tesco.grocery.view" to "Tesco", "com.asda.android" to "Asda",
        "com.ocadoretail.mobile.android" to "Ocado", "com.ocado.mobile.android" to "Ocado", "com.waitrose.groceries" to "Waitrose",
        "com.iceland.android" to "Iceland", "uk.co.coop.app" to "Co-op"
    )
    /** Takeaway apps: Lemy reads the menu and its calories. */
    val takeaways = mapOf(UBER_EATS to "Uber Eats", DELIVEROO to "Deliveroo", JUST_EAT to "Just Eat")
    val apps = groceries + takeaways
    /** Other supermarkets, spotted by the app's name (their app IDs change more often): Morrisons, M&S, Aldi, Lidl. */
    private val groceryNames = listOf(Regex("(?i)morrisons") to "Morrisons", Regex("(?i)\\bm&s\\b|marks ?& ?spencer") to "M&S",
        Regex("(?i)\\baldi\\b") to "Aldi", Regex("(?i)\\blidl\\b") to "Lidl", Regex("(?i)sainsbury") to "Sainsbury's",
        Regex("(?i)\\btesco\\b") to "Tesco", Regex("(?i)\\basda\\b") to "Asda", Regex("(?i)waitrose") to "Waitrose", Regex("(?i)\\bocado\\b") to "Ocado")
    /** The shop's name if [label] (the app's name on the phone) is a supermarket app. */
    fun groceryByLabel(label: String?): String? = label?.let { l -> groceryNames.firstOrNull { it.first.containsMatchIn(l) }?.second }

    private val kcalRe = Regex("""(\d{1,2}[,.]\d{3}|\d{2,4})\s*(?:k\s?cal|kcal|cal\b|calories)""", RegexOption.IGNORE_CASE)
    private val priceRe = Regex("""£\s?\d""")
    private val junkRe = Regex("""^(add|basket|checkout|view basket|menu|search|popular|offers?|reviews?|info|delivery|collection|\d+(\.\d+)?|\d+\s*(min|mins)|.*\brating\b.*|free delivery.*|required|optional|choose \d+|choose up to.*|choose your.*|show more|allergy.*|add \d+ to (basket|order).*|add to (basket|order).*|add|read more|contact restaurant|highly rated|#\d+.*|.*best ?seller.*|buy \d+.*|new|.*\b(rated|reviews?|ratings?|stars?)\b.*|.*\d+\s*% ?vol.*|.*\bk[jJ]\b.*|\d+\s*servings?|serves \d+)$""", RegexOption.IGNORE_CASE)
    /** Labels on buttons and icons (read by screen readers), never food. */
    private val uiRe = Regex("""(?i)^(navigate up|back|go back|share|more options|options|close|open menu|menu|home|shop|favourites?|add to favourites|remove from favourites|nectar|trolley.*|basket.*|cart|search.*|zoom.*|image \d+ of \d+|\d+ of \d+|.*\bbutton\b.*|filter.*|sort.*|account|profile|notifications?|scan.*|play|pause|next|previous|collapse|expand|dismiss|ok|cancel|done)$""")
    private val moneyRe = Regex("""[+]?\s?£\s?\d+(?:[.,]\d{1,2})?""")
    private val addButtonRe = Regex("""^\+?\s*add\b.*(basket|order|£)""", RegexOption.IGNORE_CASE)
    private val servingsRe = Regex("""(\d+)\s*servings?""", RegexOption.IGNORE_CASE)

    fun kcalIn(text: String): Int? = kcalRe.find(text)?.groupValues?.get(1)
        ?.replace(",", "")?.replace(".", "")?.toIntOrNull()?.takeIf { it in 10..5000 }

    private fun looksLikeName(t: String): Boolean {
        val s = t.trim()
        if (s.length !in 3..70) return false
        if (kcalRe.containsMatchIn(s) || priceRe.containsMatchIn(s) || junkRe.matches(s) || uiRe.matches(s)) return false
        if (s.count { it.isLetter() } < 3) return false
        return true
    }

    /** Menu items with calories shown next to them. The name is the nearest sensible text above the kcal. */
    fun menuItems(texts: List<ScreenText>): List<MenuItem> {
        val out = LinkedHashMap<String, MenuItem>()
        texts.forEachIndexed { i, t ->
            val kcal = kcalIn(t.text) ?: return@forEachIndexed
            // Name in the same text ("Chicken Wrap · 420 kcal") or within the 4 texts before it.
            // Rows often come as one line: "9 Onion Rings, +£0.80, 337 kcal". Drop prices, then split.
            val inline = moneyRe.replace(t.text.substring(0, kcalRe.find(t.text)!!.range.first), " ")
                .split('·', '•', '|', '\n', ',').map { it.trim().trimEnd('-', '–') }.lastOrNull { looksLikeName(it) }
            val name = inline ?: (i - 1 downTo maxOf(0, i - 4)).map { texts[it].text.trim() }.firstOrNull { looksLikeName(it) && it.length <= 60 }
            if (name != null && name !in out) out[name] = MenuItem(name, kcal)
        }
        return out.values.toList()
    }

    /** A single takeaway item with its choices (sizes, meal or not), recognised by its "Add … to basket" button. */
    data class ItemPage(val title: String, val kcal: Int?, val options: List<MenuItem>, val servings: Int? = null)

    fun itemPage(texts: List<ScreenText>): ItemPage? {
        // An item page has one big add button: "Add 1 to basket • £4.39", "+ Add to order", or "Add" next to its price.
        val hasButton = texts.indices.any { i ->
            val t = texts[i].text.trim()
            addButtonRe.containsMatchIn(t) ||
                (t.equals("Add", true) && (i + 1..minOf(texts.lastIndex, i + 2)).any { moneyRe.containsMatchIn(texts[it].text) })
        }
        if (!hasButton) return null
        // The title is the sensible text just above the first price on the page.
        val firstPrice = texts.indexOfFirst { moneyRe.containsMatchIn(it.text) && !addButtonRe.containsMatchIn(it.text) }
        val rawTitle = (if (firstPrice > 0) (firstPrice - 1 downTo 0) else texts.indices.reversed())
            .map { texts[it].text.trim() }.firstOrNull { looksLikeName(it) } ?: return null
        val titleIdx = texts.indexOfFirst { it.text.trim() == rawTitle }
        val title = rawTitle.replace(Regex("^(NEW|New)!?\\s+"), "")
        // Calories for the item itself: the first kcal shown under the title, before any choices.
        val near = texts.drop(titleIdx + 1).take(8)
            .takeWhile { !Regex("(?i)^(choose|required|optional|select|add)\\b").containsMatchIn(it.text.trim()) }
        val ownIdx = near.indexOfFirst { kcalIn(it.text) != null }
        val ownKcal = if (ownIdx >= 0) kcalIn(near[ownIdx].text) else null
        val servings = if (ownIdx >= 0) servingsRe.find(near[ownIdx].text)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 2..24 } else null
        val options = menuItems(texts.drop(titleIdx + 1)).filter { !it.name.equals(rawTitle, true) && !it.name.equals(title, true) }
        return ItemPage(title, ownKcal, options.distinctBy { it.name }, servings)
    }

    // ---------------- similar, lighter swaps ----------------

    private val categories = mapOf(
        "burger" to listOf("burger", "whopper", "wagyu", "big mac", "cheeseburger", "hamburger", "stack", "quarter pounder", "big tasty", "smash"),
        "chicken" to listOf("chicken", "nugget", "wing", "strip", "fillet", "popcorn chicken", "goujon", "tender"),
        "side" to listOf("fries", "chips", "onion ring", "hash brown", "wedges", "mozzarella", "corn", "side"),
        "wrap" to listOf("wrap", "burrito", "tortilla", "quesadilla", "taco"),
        "pizza" to listOf("pizza", "calzone", "garlic bread"),
        "kebab" to listOf("kebab", "doner", "shawarma", "gyro", "shish"),
        "curry" to listOf("curry", "tikka", "korma", "masala", "balti", "jalfrezi", "biryani", "naan", "bhaji", "dhal"),
        "chinese" to listOf("chow mein", "fried rice", "sweet and sour", "spring roll", "noodle", "satay", "chop suey", "kung po", "szechuan"),
        "salad" to listOf("salad", "bowl", "poke"),
        "bakery" to listOf("sausage roll", "bake", "pasty", "pie", "croissant", "pain au", "roll", "toastie", "sandwich", "baguette", "panini"),
        "sweet" to listOf("sundae", "mcflurry", "cookie", "doughnut", "donut", "cake", "muffin", "brownie", "ice cream", "dessert", "pudding", "churro", "waffle", "pancake"),
        "shake" to listOf("milkshake", "shake", "frappe", "smoothie"),
        "coffee" to listOf("latte", "cappuccino", "flat white", "mocha", "coffee", "americano", "hot chocolate", "tea"),
        "drink" to listOf("cola", "coke", "pepsi", "fanta", "sprite", "lemonade", "juice", "water", "drink", "tango", "irn bru", "7up", "dr pepper")
    )
    private val stop = setOf("the", "a", "and", "with", "new", "meal", "large", "medium", "regular", "small", "box", "of", "in",
        "on", "x", "pc", "piece", "pieces", "classic", "original", "deluxe", "double", "triple", "single", "multipack", "pack", "&")

    // Word starts only, so "tea" doesn't match "steak" and "corn" doesn't match "popcorn".
    private val catRes = categories.mapValues { (_, ws) -> ws.map { Regex("\\b" + Regex.escape(it)) } }
    private fun cats(name: String): Set<String> { val l = name.lowercase(); return catRes.filterValues { rs -> rs.any { it.containsMatchIn(l) } }.keys }
    private fun words(name: String) = name.lowercase().split(Regex("[^a-z]+")).filter { it.length > 2 && it !in stop }.toSet()

    /** How alike two menu items are: shared words count most, extra words count against, same kind of food helps. */
    fun similarity(a: String, b: String): Int {
        val wa = words(a); val wb = words(b)
        val shared = (wa intersect wb).size
        val sameKind = (cats(a) intersect cats(b)).isNotEmpty()
        if (shared == 0 && !sameKind) return Int.MIN_VALUE
        return shared * 3 - (wb - wa).size + if (sameKind) 2 else 0
    }

    /** Lighter items like this one: closest match first, and between equally close ones, the lighter one. */
    private val packRe = Regex("(?i)\\b(\\d+\\s?pk|pack|multipack|sharebox|share box|bucket|sharing|for two|for 2|family|party|platter|banquet|deal)\\b")

    fun lighterSwaps(name: String, kcal: Int, seen: Collection<MenuItem>): List<MenuItem> =
        seen.filter { !it.name.equals(name, true) && it.kcal <= kcal * 0.85 && it.kcal >= 80 && similarity(name, it.name) != Int.MIN_VALUE &&
            !packRe.containsMatchIn(it.name) }
            .sortedWith(compareByDescending<MenuItem> { similarity(name, it.name) }.thenBy { it.kcal })
            .distinctBy { it.name.lowercase() }
            .take(2)

    /** Swaps that need no other data: one instead of the pack, no meal, smaller size. */
    private fun sizeTip(title: String, kcal: Int?, servings: Int?): String? {
        val l = title.lowercase()
        return when {
            servings != null && kcal != null -> "Just have one (${n(kcal)} kcal) and save the rest, or get a single instead of the pack."
            l.contains("multipack") || l.contains("sharing") || l.contains("family") -> "Get a single one instead of the pack. Sharing packs rarely get shared."
            l.contains("meal") -> "Skip the meal deal. Just the main, with water or a zero-sugar drink, saves the fries and the fizzy pop."
            l.contains("large") -> "Go regular instead of large. Same taste, smaller damage."
            else -> null
        }
    }

    /**
     * Lemy's own food sense: what's usually the lighter version of this kind of food. Words only, no numbers;
     * if one of the suggested things is on the menu with calories, he quotes those.
     */
    private data class Idea(val tip: String, val lookFor: List<String>)

    private fun idea(title: String): Idea {
        val l = title.lowercase()
        fun has(vararg w: String) = w.any { l.contains(it) }
        val c = cats(title)
        return when {
            "drink" in c && !has("zero", "diet", "max", "water", "light") ->
                Idea("Get the zero-sugar or diet version. Same fizz, near enough zero kcal.", listOf("zero", "diet", "max", "water"))
            "shake" in c -> Idea("Smallest size, or a diet drink and save the calories for actual food.", listOf("small", "mini", "diet", "zero"))
            "coffee" in c -> Idea("Small, skimmed or oat milk, no syrup, no cream. Or an Americano.", listOf("americano", "small", "skinny", "skimmed"))
            "burger" in c && has("double", "triple", "stack", "bacon", "xl", "mega", "tower", "loaded") ->
                Idea("Single patty, no bacon or extra cheese, and lose the mayo. Still a burger, a few hundred kcal lighter.", listOf("hamburger", "cheeseburger", "grilled chicken", "single"))
            "burger" in c -> Idea("A plain hamburger or a grilled chicken burger is usually the lighter pick. Sauce on the side.", listOf("hamburger", "grilled chicken", "cheeseburger"))
            "pizza" in c -> Idea("Thin base not stuffed crust, chicken or veg not pepperoni and sausage, and stop at a few slices.", listOf("thin", "vegetarian", "veggie", "margherita", "chicken"))
            "kebab" in c -> Idea("Shish (grilled) instead of doner, in a wrap or with salad instead of chips and naan.", listOf("shish", "chicken shish", "salad", "wrap"))
            "curry" in c -> Idea("Tandoori or tikka (grilled, dry) instead of korma, masala or butter chicken. Plain rice not pilau, and share the naan.", listOf("tandoori", "tikka", "plain rice", "boiled rice"))
            "chinese" in c -> Idea("Chicken and veg or chop suey instead of anything battered or crispy. Steamed rice, not egg fried.", listOf("chop suey", "steamed rice", "boiled rice", "chicken and"))
            "wrap" in c -> Idea("Grilled not crispy, salsa instead of sour cream and cheese.", listOf("grilled", "salsa"))
            "chicken" in c && has("fried", "crispy", "popcorn", "wing", "bucket", "zinger", "spicy", "strip", "nugget", "boneless") ->
                Idea("Grilled beats fried. A grilled fillet or grilled wrap, and go easy on the dips.", listOf("grilled", "wrap", "fillet", "rice box"))
            "chicken" in c -> Idea("Grilled is the way. Skip the creamy sauces and the dips.", listOf("grilled", "salad"))
            "side" in c -> Idea("Smallest portion, or swap it for a side salad, corn or a fruit bag.", listOf("small", "regular", "side salad", "corn", "fruit", "salad"))
            "bakery" in c -> Idea("Just one, or a sandwich on plain bread. Puff pastry is mostly butter wearing a disguise.", listOf("sandwich", "wrap", "single", "roll"))
            "sweet" in c -> Idea("Share it, get the mini one, or have a fruit pot instead.", listOf("mini", "small", "fruit"))
            "salad" in c -> Idea("Good shout. Dressing on the side and skip the crispy bits on top.", listOf("dressing"))
            else -> Idea("Smallest size, sauce on the side, water instead of a fizzy drink.", listOf("small", "regular"))
        }
    }

    /** Items on the menu (that Lemy has seen) matching his idea, lighter than this one. */
    private fun ideaOnMenu(title: String, kcal: Int?, seen: Collection<MenuItem>, i: Idea): MenuItem? =
        seen.filter { m -> !m.name.equals(title, true) && (kcal == null || m.kcal < kcal) &&
            i.lookFor.any { m.name.lowercase().contains(it) } && (cats(m.name) intersect cats(title)).isNotEmpty() }
            .minByOrNull { it.kcal }

    data class LogChoice(val label: String, val name: String, val kcal: Int)

    /** What can be logged from an item page: each size, or the item (and the whole pack if it's a multipack). */
    fun logChoices(page: ItemPage): List<LogChoice> {
        fun short(n: String) = n.replace(page.title, "", ignoreCase = true).trim(' ', '-', ',').ifBlank { n }
        return when {
            page.options.isNotEmpty() -> page.options.sortedBy { it.kcal }.take(3).map { LogChoice(short(it.name), "${page.title}: ${it.name}", it.kcal) }
            page.kcal != null && page.servings != null -> listOf(
                LogChoice("1", "${page.title} (1 of ${page.servings})", page.kcal),
                LogChoice("all ${page.servings}", "${page.title} (all ${page.servings})", page.kcal * page.servings))
            page.kcal != null -> listOf(LogChoice("it", page.title, page.kcal))
            else -> emptyList()
        }
    }

    fun itemLine(page: ItemPage, s: DaySnapshot?, seen: Collection<MenuItem> = emptyList()): Line {
        val left = s?.takeIf { it.isToday }?.kcalLeft
        if (page.options.isEmpty() && page.kcal == null)
            return Line("${page.title}: no calories shown. Tap Estimate it and I'll work it out from UK food data with a typical portion you can change. " +
                (sizeTip(page.title, null, null) ?: idea(page.title).tip), Mood.WORRIED)
        val choices = page.options.sortedBy { it.kcal }
        val lightest = choices.firstOrNull()?.kcal ?: page.kcal!!
        // "9 Onion Rings" on the Onion Rings page reads better as "9 = 337 kcal"
        fun short(name: String) = name.replace(page.title, "", ignoreCase = true).trim(' ', '-', ',').ifBlank { name }
        val parts = if (choices.isNotEmpty()) choices.joinToString(", ") { o ->
            val sn = short(o.name); if (sn != o.name) "$sn = ${n(o.kcal)} kcal" else "${o.name} ${n(o.kcal)} kcal"
        } else if (page.servings != null) "${n(page.kcal!!)} kcal each, ${page.servings} in the pack (${n(page.kcal * page.servings)} if you have the lot)"
        else "${n(page.kcal!!)} kcal"
        val fit = when {
            left == null -> ""
            lightest > left -> " Even the smallest is more than the ${n(left.coerceAtLeast(0.0))} kcal you've got left today."
            else -> " The ${if (choices.size > 1) "smallest" else "lot"} is ${(lightest * 100 / left.coerceAtLeast(1.0)).roundToInt()}% of what you've got left (${n(left)} kcal)."
        }
        val biggest = choices.lastOrNull()
        val cheek = when {
            biggest != null && choices.size > 1 && biggest.kcal >= lightest * 2 -> " Go small, you'll barely notice. Your trousers will."
            choices.isEmpty() && page.servings != null -> " One's a treat. Four's a decision."
            choices.isEmpty() && lightest >= 900 -> " That's not a meal, that's a lifestyle."
            else -> ""
        }
        val mood = when {
            choices.isEmpty() && lightest >= 900 && (left == null || lightest <= left) -> Mood.SURPRISED
            left != null && lightest > left -> Mood.SAD
            left != null && lightest > left * 0.5 -> Mood.WORRIED
            choices.size > 1 -> Mood.CHEEKY
            else -> Mood.HAPPY
        }
        // A similar, lighter thing from this menu beats a lecture.
        // For a pack, compare against the whole pack ("4 rolls = 1,388 kcal"), so a single one counts as a swap.
        val ref = page.kcal?.let { k -> if (page.servings != null) k * page.servings else k } ?: choices.firstOrNull()?.kcal
        val swaps = if (ref != null) lighterSwaps(page.title, ref, seen) else emptyList()
        val swap = when {
            swaps.isNotEmpty() -> " Lighter swap: " + swaps.joinToString(" or ") { "${it.name} (${n(it.kcal)} kcal)" } + "."
            else -> {
                val i = idea(page.title)
                val onMenu = ideaOnMenu(page.title, ref, seen, i)?.let { " ${it.name} is ${n(it.kcal)} kcal on this menu." } ?: ""
                " " + (sizeTip(page.title, page.kcal, page.servings) ?: i.tip) + onMenu
            }
        }
        val joke = when {
            cheek.contains("Four's a decision") || cheek.contains("lifestyle") -> cheek
            swaps.isNotEmpty() || swap.contains("mallest") -> ""
            else -> cheek
        }
        return Line("${page.title}: $parts.$fit$swap$joke".replace("..", "."), if (swaps.isNotEmpty() && mood == Mood.CHEEKY) Mood.HAPPY else mood)
    }

    /** kcal per 100 g/ml from a product page nutrition table, if shown. */
    fun per100(texts: List<ScreenText>): Int? {
        val joined = texts.joinToString("\n") { it.text }
        if (!Regex("per\\s*100\\s*(g|ml)", RegexOption.IGNORE_CASE).containsMatchIn(joined)) return null
        val energy = texts.indexOfFirst { it.text.contains("energy", true) }
        if (energy < 0) return null
        return (energy until minOf(texts.size, energy + 6)).firstNotNullOfOrNull { kcalIn(texts[it].text) }
    }

    private val belowProductRe = Regex("(?i)^(shop similar|you might also like|customers also|related products|frequently bought|reviews|read reviews|ingredients|more from|similar products|other customers|people also bought|complete your|you may also like|recommended for you|product details|product information)")

    /**
     * The product on a supermarket product page. The toolbar title is the product (possibly cut short with "…"),
     * so use that, finding the full version if it was cut. Never look below "Shop Similar" and the like.
     */
    fun productTitle(texts: List<ScreenText>): String? {
        val top = texts.takeWhile { !belowProductRe.containsMatchIn(it.text.trim()) }.map { it.text.trim() }
        val names = top.filter { looksLikeName(it) }
        // The product name is usually shown twice: in the title bar and under the picture.
        names.groupingBy { it.lowercase() }.eachCount().entries.firstOrNull { it.value >= 2 }?.let { e ->
            return names.first { it.lowercase() == e.key }
        }
        val first = names.firstOrNull() ?: return null
        val cut = first.endsWith("…") || first.endsWith("...")
        if (!cut) return first
        val prefix = first.trimEnd('…', '.', ' ')
        return top.firstOrNull { it != first && it.startsWith(prefix, ignoreCase = true) && looksLikeName(it) } ?: prefix
    }

    /** Strip brand and pack size so Open Food Facts can find comparable products. */
    fun searchTerms(title: String): String = title
        // Shop names and own-brand ranges, so the search finds the product itself, not the shop
        .replace(Regex("(?i)sainsbury'?s|taste the difference|by sainsbury'?s|be good to yourself|tesco finest|\\btesco\\b|asda extra special|just essentials|\\basda\\b|" +
            "essential waitrose|waitrose (duchy organic|no\\.1)|\\bwaitrose\\b|\\bm&s\\b|marks (and|&) spencer|\\bocado\\b|\\biceland\\b|co-?op irresistible|\\bco-?op\\b|" +
            "morrisons the best|\\bmorrisons\\b|savers|\\baldi\\b|specially selected|\\blidl\\b|deluxe"), "")
        .replace(Regex("(?i)\\b\\d+(\\.\\d+)?\\s*(g|kg|ml|l|x|pk|pack)\\b"), "")
        .replace(Regex("[^A-Za-z ]"), " ").split(' ').filter { it.length > 2 }.take(4).joinToString(" ")

    private fun n(v: Double) = String.format(Locale.UK, "%,d", v.roundToInt())
    private fun n(v: Int) = String.format(Locale.UK, "%,d", v)

    // ---------------- what Lemy says ----------------

    fun greeting(app: String, s: DaySnapshot?, rnd: Random = Random.Default): Line {
        if (s == null || !s.isToday) return Line(pick(rnd,
            "Alright? Open the app once today so I know what you've eaten, then I'm all yours.",
            "Oi, I've been asleep in this cave. Pop into the app so I can catch up on today."), Mood.SLEEPY)
        val left = s.kcalLeft
        val carbs = if (s.carbsTarget > 0 && s.focus != "CARBS") " and about ${n(s.carbsLeft.coerceAtLeast(0.0))} g carbs" else ""
        // Sugar, fat or another nutrient in the big ring: Lemy leads with that. Menus only list calories, so those follow.
        if (s.takeawayTonight == null) s.focusLeftText?.let { f ->
            return when {
                s.focusEaten > s.focusTarget && s.focusTarget > 0 && s.focus != "PROTEIN" && s.focus != "FIBRE" -> Line(pick(rnd,
                    "Heads up: you're $f today. Something without much of it, yeah? You've ${if (left >= 0) "${n(left)} kcal left" else "gone ${n(-left)} kcal over"} too.",
                    "$app, is it? You're already $f. Pick the plainer stuff and I'll point it out."), Mood.WORRIED)
                else -> Line(pick(rnd,
                    "Alright mate. $f today, and ${n(left.coerceAtLeast(0.0))} kcal. Menus only show calories, so I'll flag the obviously sugary or fatty bits.",
                    "$app, is it? You've got $f and ${n(left.coerceAtLeast(0.0))} kcal to play with."), if (left > 300) Mood.HAPPY else Mood.CHEEKY)
            }
        }
        if (s.takeawayTonight != null && left > 0)
            return Line("Takeaway night! You've got ${n(left)} kcal$carbs left, including the ${n(s.takeawayTonight)} you saved up for it. " +
                "Enjoy it. Maybe just not the large.", Mood.HAPPY)
        if (s.weekChangeKg != null && s.weekChangeKg <= -0.3 && left > 200)
            return Line("Down ${String.format(Locale.UK, "%.1f", -s.weekChangeKg)} kg on the trend this week. Look at you. " +
                "${n(left)} kcal$carbs left today, so let's not undo it in $app, yeah?", Mood.PROUD)
        return when {
            left > 700 -> Line(pick(rnd,
                "Alright mate. ${n(left)} kcal$carbs left today. Room for a proper meal, I'll keep an eye on the menu.",
                "$app, is it? You've got ${n(left)} kcal$carbs left. Plenty, just don't go mad."), Mood.HAPPY)
            left > 300 -> Line(pick(rnd,
                "${n(left)} kcal$carbs left. Something sensible will fit fine. I'll point out the lighter bits.",
                "Right, ${n(left)} kcal to play with. Doable. Let's be clever about it."), Mood.CHEEKY)
            left > 0 -> Line(pick(rnd,
                "Easy, tiger. Only ${n(left)} kcal left today. Snack-sized, not feast-sized.",
                "${n(left)} kcal left. I'm not saying no, I'm saying small."), Mood.WORRIED)
            else -> Line(pick(rnd,
                "We're ${n(-left)} kcal over already. Not the end of the world. Something light, or tomorrow's a fresh start.",
                "Already ${n(-left)} kcal over today. I'm not cross, just... a bit sad in my cave."), Mood.SAD)
        }
    }

    private val sweetRe = Regex("(?i)\\b(milkshake|shake|cola|coke|fanta|sprite|lemonade|dessert|brownie|cookie|cake|donut|doughnut|ice cream|sundae|mcflurry|churros?|waffle|cheesecake|pudding)\\b")

    /**
     * React to a takeaway menu on screen, the smart way: what actually fits what's left today (the most filling
     * options first, not just the tiniest), a main-plus-side pair that fits, the one to avoid, sugary bits when sugar
     * is the focus, and a nudge late at night. Only calories printed on the menu are used.
     */
    fun takeaway(app: String, items: List<MenuItem>, s: DaySnapshot?, rnd: Random = Random.Default,
                 minuteOfDay: Int = java.time.LocalTime.now().let { it.hour * 60 + it.minute }): Line? {
        if (items.isEmpty()) return null
        val mains = items.filter { it.kcal >= 250 }.ifEmpty { items }
        val sides = items.filter { it.kcal in 60..249 }
        val heaviest = mains.maxBy { it.kcal }
        val left = s?.takeIf { it.isToday }?.kcalLeft
        val parts = mutableListOf<String>()
        if (left != null && left > 0) {
            val fits = mains.filter { it.kcal <= left }.sortedByDescending { it.kcal }
            if (fits.isNotEmpty()) {
                parts += "Fits your ${n(left)} kcal left: " + fits.take(3).joinToString(", ") { "${it.name} (${n(it.kcal)})" } + "."
                // The most filling main + side pair that still fits.
                val pair = fits.flatMap { m -> sides.filter { it.name != m.name }.map { m to it } }.filter { it.first.kcal + it.second.kcal <= left }
                    .maxByOrNull { it.first.kcal + it.second.kcal }
                if (pair != null) parts += "Or ${pair.first.name} with ${pair.second.name} = ${n(pair.first.kcal + pair.second.kcal)}."
            } else {
                val light = mains.sortedBy { it.kcal }.take(2)
                parts += "Nothing main-sized fits the ${n(left)} kcal you've got left. Lightest: " + light.joinToString(", ") { "${it.name} (${n(it.kcal)})" } + "."
            }
        } else {
            val lightest = mains.sortedBy { it.kcal }.filter { mains.size == 1 || it != heaviest }.take(3)
            parts += "Lightest ones I can see: " + lightest.joinToString(", ") { "${it.name} (${n(it.kcal)})" } + "."
        }
        when {
            left != null && heaviest.kcal > left + 200 -> parts += "${heaviest.name} is ${n(heaviest.kcal)} kcal. That's more than you've got left today, mate."
            heaviest.kcal >= 1200 -> parts += "${heaviest.name} is ${n(heaviest.kcal)} kcal. That's not a meal, that's a lifestyle."
        }
        if (s?.focus == "SUGARS") items.firstOrNull { sweetRe.containsMatchIn(it.name) }?.let { parts += "Minding sugar? Give the ${it.name} a miss." }
        if (minuteOfDay >= 21 * 60 || minuteOfDay < 4 * 60) parts += "It's late, so lighter will sit better."
        val mood = when {
            left != null && heaviest.kcal > left + 200 -> Mood.SURPRISED
            left != null && left > 0 && mains.none { it.kcal <= left } -> Mood.WORRIED
            else -> Mood.CHEEKY
        }
        return Line(parts.joinToString(" "), mood)
    }

    fun noCalories(app: String, rnd: Random = Random.Default): Line = Line(pick(rnd,
        "This place doesn't show calories, so I won't make numbers up. Grilled beats fried, and skip the extra side.",
        "No calories on this menu. Rule of thumb: one main, no starter, sauces on the side. I'll stop judging now."),
        Mood.WORRIED)

    // ---------------- supermarket swaps (any product) ----------------

    data class Grocery(val name: String, val brand: String, val kcal: Double, val categories: List<String>, val perMl: Boolean = false) {
        val label get() = if (brand.isNotBlank() && !name.contains(brand, true)) "$brand $name" else name
    }

    private fun gwords(s: String) = s.lowercase().replace(Regex("\\b\\d+(\\.\\d+)?\\s*(g|kg|ml|cl|l|x|pk|pack)\\b"), " ")
        .split(Regex("[^a-z]+")).filter { it.length > 1 && it !in stop }.toSet()

    /** The Open Food Facts product that is most likely the one on screen. */
    fun bestMatch(title: String, results: List<Grocery>): Grocery? {
        val tw = gwords(title.replace(Regex("(?i)sainsbury'?s"), ""))
        return results.map { it to ((gwords(it.label) intersect tw).size * 3 - (gwords(it.label) - tw).size) }
            .filter { (g, sc) -> (gwords(g.label) intersect tw).isNotEmpty() && sc > 0 }
            .maxByOrNull { it.second }?.first
    }

    /** Its most specific category, e.g. en:colas rather than en:beverages. */
    fun category(g: Grocery): String? = g.categories.lastOrNull { it.startsWith("en:") }

    /** Lighter products of the same kind, the same brand first, then lightest. */
    fun lighterGroceries(ref: Grocery, sameKind: List<Grocery>, title: String): List<Grocery> {
        val tw = gwords(title)
        return sameKind.filter { it.kcal < ref.kcal * 0.85 && it.label.lowercase() != ref.label.lowercase() && it.perMl == ref.perMl }
            .sortedWith(compareByDescending<Grocery> { (gwords(it.label) intersect tw).size }.thenBy { it.kcal })
            .distinctBy { it.label.lowercase() }
            .take(3)
    }

    private fun k(v: Double) = if (v < 10) String.format(Locale.UK, "%.1f", v) else n(v)

    fun groceryLine(title: String, ref: Grocery?, alts: List<Grocery>, offline: Boolean = false): Line {
        if (offline) return Line("Couldn't reach Open Food Facts just now, so I can't compare $title. Try me again in a minute.", Mood.SLEEPY)
        if (ref == null) return Line("I couldn't find $title on Open Food Facts to compare. Check kcal per 100 on the label against the alternatives.", Mood.WORRIED)
        val unit = if (ref.perMl) "ml" else "g"
        if (ref.kcal <= 5) return Line("$title is only about ${k(ref.kcal)} kcal per 100 $unit. Already a good pick, I've got nothing to add.", Mood.PROUD)
        val head = "$title is about ${k(ref.kcal)} kcal per 100 $unit."
        if (alts.isEmpty()) return Line("$head Nothing clearly lighter of the same kind on Open Food Facts, so this is a fair choice.", Mood.CHEEKY)
        val list = alts.joinToString(", ") { "${it.label} (${k(it.kcal)})" }
        val saving = ((1 - alts.first().kcal / ref.kcal) * 100).roundToInt()
        return Line("$head Lighter of the same kind, per 100 $unit: $list. That's up to $saving% fewer calories.", Mood.HAPPY)
    }

    fun product(title: String, per100: Int?, alternatives: List<Pair<String, Int>>, offline: Boolean = false): Line {
        if (alternatives.isEmpty()) {
            val first = when {
                offline -> "Couldn't reach Open Food Facts just now."
                per100 != null -> "$title is about ${n(per100)} kcal per 100. Nothing clearly lighter on Open Food Facts."
                else -> "No clearly lighter match on Open Food Facts."
            }
            // Fall back on his own food sense ("get the zero-sugar version").
            return Line("$first ${idea(title).tip}", Mood.CHEEKY)
        }
        val alt = alternatives.take(3).joinToString(", ") { "${it.first} (${n(it.second)} per 100)" }
        val start = if (per100 != null) "$title is ${n(per100)} kcal per 100. " else ""
        return Line("${start}Lighter swaps on Open Food Facts: $alt.", Mood.HAPPY)
    }

    fun idle(rnd: Random = Random.Default): Line = listOf(
        Line("I'm just sat here. Judging. Lovingly.", Mood.CHEEKY),
        Line("Scroll to a menu with calories and I'll find you the lighter bits.", Mood.HAPPY),
        Line("Fancy a cuppa instead? Zero kcal if you skip the biscuits. Go on, skip the biscuits.", Mood.CHEEKY),
        Line("Long-press me and I'll go back in my cave till next time.", Mood.SLEEPY),
        Line("Drink some water. I'm a leopard, not your mum, but still.", Mood.HAPPY)
    ).random(rnd)

    fun goodbye(rnd: Random = Random.Default): Line = Line(pick(rnd, "Right, I'm off for a nap.", "Back to the cave. Be good.", "Ta-ra!"), Mood.SLEEPY)

    /** The weekly check-in Lemy gives on Monday in the app. */
    fun weeklyCheckIn(avgKcal: Double?, targetKcal: Double, loggedDays: Int, trendChangeKg: Double?, avgSteps: Double?): Line {
        val parts = mutableListOf<String>()
        val mood: Mood
        if (trendChangeKg == null) {
            parts += "Not enough weigh-ins last week for me to say how the trend moved."
            mood = Mood.CHEEKY
        } else if (trendChangeKg <= -0.2) {
            parts += "Trend down ${String.format(Locale.UK, "%.1f", -trendChangeKg)} kg last week. Proper job."
            mood = Mood.PROUD
        } else if (trendChangeKg < 0.2) {
            parts += "Trend held steady last week. Water and salt hide progress sometimes, so keep going."
            mood = Mood.HAPPY
        } else {
            parts += "Trend up ${String.format(Locale.UK, "%.1f", trendChangeKg)} kg last week. Happens. We go again."
            mood = Mood.SAD
        }
        parts += "You logged food on $loggedDays of 7 days" + (avgKcal?.let { ", averaging ${n(it)} kcal against a target of ${n(targetKcal)}." } ?: ".")
        avgSteps?.let { parts += "Average ${n(it)} steps a day." }
        parts += when {
            loggedDays < 5 -> "One thing to try: log every day this week, even the rubbish days. Especially the rubbish days."
            avgKcal != null && avgKcal > targetKcal + 150 -> "One thing to try: plan dinner before 5pm so takeaway o'clock doesn't sneak up on you."
            avgSteps != null && avgSteps < 6000 -> "One thing to try: a 15-minute walk after dinner. I'll come with you. Metaphorically."
            else -> "One thing to try: same again. Boring works."
        }
        return Line(parts.joinToString(" "), mood)
    }

    private fun pick(rnd: Random, vararg s: String) = s[rnd.nextInt(s.size)]
}
