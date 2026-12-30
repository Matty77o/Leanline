package uk.matty77o.leanline.engine

/**
 * Cooking changes weight, not calories: meat loses water (and some fat) so 100 g of cooked chicken holds more than
 * 100 g raw; rice and pasta soak water up so 100 g cooked holds far less than 100 g dry. Frying also adds the oil.
 *
 * Labels say whether their numbers are for raw or cooked food. When you weigh it the other way round, the weight is
 * turned into the label's basis with a typical cooking yield (cooked weight ÷ raw weight). The yields are middle values
 * from published cooking-yield tables (USDA cooking yields for meat and poultry, UK cookery references) and are always
 * shown as estimates. Calories in oil use the legal 9 kcal per gram of fat.
 */
object Cooking {
    enum class Method(val label: String, val emoji: String) {
        BOILED("Boiled", "♨️"), STEAMED("Steamed", "💨"), ROASTED("Roasted or baked", "🔥"), GRILLED("Grilled", "🥩"),
        FRIED("Fried", "🍳"), AIR_FRIED("Air fried", "🌀"), MICROWAVED("Microwaved", "📡"), STEWED("Stewed or slow cooked", "🍲")
    }

    enum class Kind(val label: String) {
        POULTRY("poultry"), MEAT("meat"), MINCE("mince, sausages, burgers"), FISH("fish"), POTATO("potatoes"), VEG("veg"),
        RICE("rice"), BROWN_RICE("brown rice"), PASTA("pasta or noodles"), COUSCOUS("couscous or bulgur"), QUINOA("quinoa"),
        PULSES("dried lentils or beans"), EGG("eggs")
    }

    private val kinds = listOf(
        Kind.MINCE to "mince|minced|meatballs?|burgers?|sausages?|k[oö]fte|kofta|kebab meat|chipolatas?|hot dogs?",
        Kind.POULTRY to "chicken|turkey|duck",
        Kind.FISH to "fish|salmon|cod|haddock|tuna steak|mackerel|sea bass|trout|plaice|pollock|prawns?|king prawns",
        Kind.MEAT to "beef|steak|lamb|pork|chops?|gammon|bacon|venison|brisket|joint",
        Kind.BROWN_RICE to "brown rice|wholegrain rice",
        Kind.RICE to "rice|pilau|pilaf",
        Kind.PASTA to "pasta|spaghetti|penne|fusilli|macaroni|tagliatelle|linguine|noodles?|lasagne sheets",
        Kind.COUSCOUS to "couscous|bulgu?a?r",
        Kind.QUINOA to "quinoa",
        Kind.PULSES to "dried lentils|red lentils|green lentils|split peas|dried beans|dried chickpeas",
        Kind.POTATO to "potato(es)?|chips|wedges|roasties|sweet potato",
        Kind.EGG to "eggs?",
        Kind.VEG to "broccoli|carrots?|peas|green beans|cauliflower|courgettes?|peppers?|mushrooms?|onions?|spinach|cabbage|" +
            "sprouts|parsnips?|butternut|squash|aubergines?|leeks?|sweetcorn|corn on the cob|asparagus|kale",
    ).map { (k, w) -> k to Regex("(?i)\\b($w)\\b") }

    // Things that are already made or not really "cooked food" (sauces, drinks, crisps…), so no cooking question.
    private val skip = Regex("(?i)\\b(crisps|sauce|soup|stock|gravy|juice|drink|milk|cake|biscuits?|bar|sandwich|wrap|pie|pizza|ready meal|" +
        "paste|powder|flour|oil|vinegar|noodle pot|pot noodle|cup|crackers|rice cakes?|crispies|puffed|pudding|instant)\\b")

    fun kind(name: String): Kind? {
        if (skip.containsMatchIn(name)) return null
        return kinds.firstOrNull { it.second.containsMatchIn(name) }?.first
    }

    /** Typical cooked ÷ raw weight. */
    fun yieldOf(kind: Kind, m: Method): Double = when (kind) {
        Kind.POULTRY -> when (m) { Method.BOILED, Method.STEWED, Method.MICROWAVED -> 0.75; Method.STEAMED -> 0.80; Method.FRIED -> 0.78
            Method.ROASTED, Method.GRILLED, Method.AIR_FRIED -> 0.72 }
        Kind.MEAT -> when (m) { Method.BOILED, Method.STEWED -> 0.65; Method.STEAMED, Method.ROASTED, Method.AIR_FRIED -> 0.70
            Method.GRILLED, Method.FRIED, Method.MICROWAVED -> 0.72 }
        Kind.MINCE -> when (m) { Method.BOILED, Method.STEWED -> 0.72; Method.AIR_FRIED -> 0.73; Method.MICROWAVED -> 0.78; Method.STEAMED -> 0.80
            Method.ROASTED, Method.GRILLED, Method.FRIED -> 0.75 }
        Kind.FISH -> when (m) { Method.ROASTED, Method.GRILLED, Method.AIR_FRIED -> 0.80; else -> 0.85 }
        Kind.POTATO -> when (m) { Method.BOILED, Method.STEWED -> 1.0; Method.STEAMED -> 0.98; Method.MICROWAVED -> 0.85; Method.GRILLED -> 0.80
            Method.ROASTED -> 0.75; Method.AIR_FRIED -> 0.70; Method.FRIED -> 0.60 }
        Kind.VEG -> when (m) { Method.BOILED, Method.STEWED -> 1.0; Method.STEAMED -> 0.95; Method.MICROWAVED -> 0.90
            Method.GRILLED, Method.FRIED -> 0.75; Method.ROASTED, Method.AIR_FRIED -> 0.70 }
        Kind.RICE -> 2.5
        Kind.BROWN_RICE -> 2.4
        Kind.PASTA -> 2.3
        Kind.COUSCOUS -> 2.4
        Kind.QUINOA -> 2.7
        Kind.PULSES -> 2.5
        Kind.EGG -> if (m == Method.FRIED) 0.90 else 1.0
    }

    /** The usual way it's cooked, as a starting point. */
    fun usual(kind: Kind): Method = when (kind) {
        Kind.POULTRY, Kind.FISH -> Method.ROASTED
        Kind.MEAT, Kind.MINCE -> Method.FRIED
        Kind.POTATO, Kind.VEG, Kind.RICE, Kind.BROWN_RICE, Kind.PASTA, Kind.COUSCOUS, Kind.QUINOA, Kind.PULSES, Kind.EGG -> Method.BOILED
    }

    /** Methods that make sense for this food (nobody air-fries couscous). */
    fun methodsFor(kind: Kind): List<Method> = when (kind) {
        Kind.RICE, Kind.BROWN_RICE, Kind.PASTA, Kind.COUSCOUS, Kind.QUINOA, Kind.PULSES ->
            listOf(Method.BOILED, Method.STEAMED, Method.MICROWAVED)
        Kind.EGG -> listOf(Method.BOILED, Method.FRIED, Method.MICROWAVED, Method.ROASTED)
        else -> Method.entries.toList()
    }

    /** Whether oil is usually added (asked, never assumed). */
    fun mayUseOil(m: Method) = m == Method.FRIED || m == Method.ROASTED || m == Method.AIR_FRIED || m == Method.GRILLED

    enum class Basis { RAW, COOKED }

    private val saysCooked = Regex("(?i)\\b(cooked|boiled|roast(ed)?|grilled|fried|baked|steamed|poached|stewed|microwaved|ready to eat|smoked|tinned|canned|in brine)\\b")
    private val saysRaw = Regex("(?i)\\b(raw|uncooked|dry|dried|uncooked weight)\\b")

    /** What the label's numbers are for: said in the name, else raw for meat, fish and dry starches (how they're sold). */
    fun labelBasis(name: String, kind: Kind): Basis = when {
        saysRaw.containsMatchIn(name) -> Basis.RAW
        saysCooked.containsMatchIn(name) -> Basis.COOKED
        else -> Basis.RAW
    }

    /** Your weight turned into the weight the label's numbers are for. */
    fun labelGrams(weighed: Double, weighedAs: Basis, label: Basis, kind: Kind, m: Method): Double {
        if (weighedAs == label) return weighed
        val y = yieldOf(kind, m)
        return if (weighedAs == Basis.COOKED) weighed / y else weighed * y
    }

    /** Oil added in cooking (spoons are UK measures: 5 ml and 15 ml; oil weighs about 0.92 g per ml). */
    fun oil(spoonsMl: Double): Nutrients {
        val g = spoonsMl * 0.92
        return Nutrients(kcal = g * 9.0, fat = g) // saturates depend on the oil, so they aren't guessed
    }
}
