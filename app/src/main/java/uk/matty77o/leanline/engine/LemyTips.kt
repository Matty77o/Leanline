package uk.matty77o.leanline.engine

/**
 * Lemy Tips: short, everyday healthy-habit tips (NHS/BDA-style general guidance), each matched to a time of day and
 * to what it helps with. General lifestyle tips only: no diagnosis, medicines or insulin. Tips that could clash with
 * a diabetes plan (such as not eating before bed) are skipped for anyone who uses insulin.
 */
object LemyTips {
    enum class Slot(val label: String) { MORNING("Morning"), BEFORE_MEAL("Before a meal"), AFTERNOON("Afternoon"), EVENING("Evening"), BEDTIME("Before bed"), ANY("Any time") }
    enum class Topic { WEIGHT, FOOD, SUGAR, MOVE, SLEEP, DRINK, MIND }
    data class Tip(val id: Int, val text: String, val slot: Slot, val topics: Set<Topic>, val notWithInsulin: Boolean = false)

    private var n = 0
    private fun t(slot: Slot, text: String, vararg topics: Topic, noInsulin: Boolean = false) = Tip(++n, text, slot, topics.toSet(), noInsulin)
    private val M = Slot.MORNING; private val B = Slot.BEFORE_MEAL; private val A = Slot.AFTERNOON; private val E = Slot.EVENING; private val Z = Slot.BEDTIME; private val X = Slot.ANY
    private val W = Topic.WEIGHT; private val F = Topic.FOOD; private val S = Topic.SUGAR; private val V = Topic.MOVE; private val L = Topic.SLEEP; private val D = Topic.DRINK; private val Mi = Topic.MIND

    val ALL: List<Tip> = listOf(
        // ---- Morning ----
        t(M, "Start with a glass of water before your first coffee. You've gone all night without a drink.", D),
        t(M, "Protein at breakfast (eggs, Greek yoghurt, beans) tends to keep you fuller until lunch.", F, W),
        t(M, "Open the curtains or step outside for 10 minutes. Morning light helps set your body clock for tonight's sleep.", L),
        t(M, "Plan today's snacks now, while you're not hungry. Decisions made hungry are rarely the light ones.", W, F),
        t(M, "Weigh in after the toilet and before breakfast, same scales, same clothes. The trend matters, not one day.", W),
        t(M, "Swap a sugary cereal for porridge or a high-fibre one. Slower carbs mean a steadier morning.", F, S),
        t(M, "Get up at the same time as yesterday, even if you slept badly. It's the anchor for good sleep.", L),
        t(M, "Pack a water bottle for the day and keep it where you can see it.", D),
        t(M, "A short walk this morning counts. Every 10 minutes adds up towards your 150 a week.", V),
        t(M, "Fruit on your cereal counts as one of your 5 a day and adds fibre.", F),
        t(M, "If breakfast is on the go, a banana and a handful of nuts beats a pastry by a long way.", F, W),
        t(M, "Wholemeal toast keeps you fuller than white. Go easy on the butter and try peanut butter for protein.", F),
        t(M, "Write down one small win for today, like '10,000 steps' or 'no takeaway'. Small goals get done.", Mi),
        t(M, "Check your sugar trend before you leave the house so there are no surprises on the commute.", S),
        t(M, "Coffee is fine, but syrups and whipped cream can add 200 kcal or more. Ask for a skinny or plain one.", D, W),
        // ---- Before a meal ----
        t(B, "Fill half your plate with veg or salad first, then add protein, then a fist-sized portion of carbs.", F, W),
        t(B, "Have a glass of water before you eat. Thirst can feel a lot like hunger.", D, W),
        t(B, "Use a smaller plate. The same food looks like more, and you're less likely to go back for seconds.", W),
        t(B, "Eat slowly and put your fork down between bites. It takes about 20 minutes to feel full.", W),
        t(B, "Log it before you eat it. You'll make the lighter choice more often.", W),
        t(B, "Eating protein and veg before the carbs in a meal can soften the rise in sugar afterwards.", S, F),
        t(B, "Measure oils with a spoon instead of pouring. A glug can be 120 kcal or more.", F, W),
        t(B, "Serve up in the kitchen, not at the table. Seconds are less tempting when they're out of reach.", W),
        t(B, "Swap white rice or pasta for wholegrain, or go half and half. More fibre, slower carbs.", F, S),
        t(B, "Turn the TV off while you eat. Distracted eating usually means eating more.", W, Mi),
        t(B, "Check the label: 'high sugar' is more than 22.5 g per 100 g, 'low' is 5 g or less.", S, F),
        t(B, "Beans, lentils and chickpeas bulk out a meal with fibre and protein for very few calories.", F, W),
        t(B, "Sauces and dressings add up. Ask for them on the side and use half.", F, W),
        t(B, "Ready meal? Add a bag of steamed veg to make it go further.", F, W),
        t(B, "Hungry or bored? Rate your hunger 1–10. Under 5, have a drink and wait 15 minutes.", W, Mi),
        // ---- Afternoon ----
        t(A, "The 3pm slump is often thirst or tiredness. Try water and a short walk before a snack.", D, V),
        t(A, "Fancy something sweet? Fruit, a yoghurt or a small square of dark chocolate beats a whole bar.", S, W),
        t(A, "Stand up and move for 2 minutes every half an hour if you're sitting a lot.", V),
        t(A, "Pre-portion snacks into a bowl instead of eating from the bag.", W),
        t(A, "Caffeine can stay in your system for hours. Make this your last coffee or tea with caffeine for the day.", L),
        t(A, "Crisps craving? A bag of popcorn or baked crisps has far fewer calories than a sharing bag.", W),
        t(A, "Keep a lighter snack in your bag so the vending machine isn't your only option.", W, F),
        t(A, "Take the stairs instead of the lift today. It's free exercise.", V),
        t(A, "A brisk 10-minute walk after lunch can help bring after-meal sugar down.", V, S),
        t(A, "Fizzy drinks: one can of regular cola has about 35 g of sugar. Diet or sparkling water instead.", S, D),
        t(A, "Plan tonight's tea now so you're not deciding when you're starving.", W, F),
        t(A, "Fruit juice and smoothies count as just one of your 5 a day, and only 150 ml. Whole fruit fills you more.", S, D),
        t(A, "Try a quick strength set: 10 squats, 10 wall press-ups, repeat twice. Muscle helps burn energy.", V),
        t(A, "Be kind to yourself if lunch went off plan. One meal doesn't undo a week. Just get the next one right.", Mi),
        t(A, "Check your water: aim for about 6–8 glasses across the day.", D),
        // ---- Evening ----
        t(E, "Walk for 10–15 minutes after tea. It's great for digestion and after-meal sugar.", V, S),
        t(E, "Kitchen closed after tea: brush your teeth early to signal that eating is done for the day.", W, noInsulin = true),
        t(E, "Evening snacking is the most common way calories creep up. Decide now what you'll have, if anything.", W),
        t(E, "Alcohol adds calories and lowers willpower. A pint of lager is about 180–250 kcal; a large wine about 230.", W, D),
        t(E, "If you drink alcohol, eat with it and check your sugar later. Alcohol can cause lows hours afterwards.", S, D),
        t(E, "Takeaway night? Pick grilled over fried, skip the extra sides, and share a portion of chips.", W, F),
        t(E, "Make tomorrow easy: pack lunch tonight.", W, F),
        t(E, "Cut down on drinks in the 2 hours before bed if you're up to the toilet in the night.", D, L),
        t(E, "Craving after tea? Have a hot drink like herbal tea. Often the craving passes in 10–15 minutes.", W),
        t(E, "Dim the lights after 9pm. Bright light in the evening tells your brain it's still daytime.", L),
        t(E, "Look back at today's log. What went well? Keep that.", Mi),
        t(E, "Cook a bit extra tonight for tomorrow's lunch: cheaper, lighter and no meal-deal temptation.", F, W),
        t(E, "Watching TV? Do a plank or some squats in each ad break.", V),
        t(E, "Heavy or rich meals close to bed can disturb sleep. Keep tea lighter if it's late.", L, F),
        t(E, "Lay out your workout clothes tonight so tomorrow's exercise is the easy choice.", V),
        // ---- Bedtime ----
        t(Z, "Try to finish eating about 2–3 hours before bed. Late snacks add calories and can disturb sleep.", W, L, noInsulin = true),
        t(Z, "Screens off 30 minutes before bed. Read, stretch or listen to something calm instead.", L),
        t(Z, "Keep your bedroom cool, dark and quiet. Around 16–18°C suits most people.", L),
        t(Z, "Check your sugar before bed and follow your plan from your diabetes team.", S),
        t(Z, "Same bedtime every night, weekends too. Your body likes a routine.", L),
        t(Z, "Can't sleep after 20 minutes? Get up, do something calm in dim light, then go back when sleepy.", L),
        t(Z, "Too little sleep raises hunger hormones the next day. Bed on time is part of the diet.", L, W),
        t(Z, "Write tomorrow's to-do list before bed so it's not going round your head.", L, Mi),
        t(Z, "Phone on charge out of reach. Scrolling in bed keeps you awake longer than you think.", L),
        t(Z, "A warm (not hot) shower or bath an hour before bed can help you fall asleep.", L),
        t(Z, "Slow breathing: in for 4, hold for 4, out for 6. Repeat a few times to wind down.", L, Mi),
        // ---- Any time ----
        t(X, "Losing 0.5–1 kg a week is a healthy, sustainable pace. Slow and steady keeps it off.", W),
        t(X, "Losing just 5% of your weight can bring real health benefits.", W),
        t(X, "Don't shop hungry. Write a list and stick to it.", W, F),
        t(X, "If it's not in the house, you can't snack on it. Fill the cupboards with lighter options.", W),
        t(X, "Low fat doesn't always mean low calorie. Some 'low fat' foods are high in sugar.", F, S),
        t(X, "Aim for 5 portions of fruit and veg a day. Frozen and tinned (in water or juice) count too.", F),
        t(X, "Swap full-fat milk for semi-skimmed or skimmed: same calcium, fewer calories.", F, W),
        t(X, "Grill, bake, steam or air-fry instead of frying.", F, W),
        t(X, "Swap a sugary drink for water, sparkling water or a sugar-free squash.", D, S),
        t(X, "Muscle-strengthening activity twice a week helps keep weight off and sugar steadier.", V, S),
        t(X, "Exercise changes sugar levels. Check before, during and after, and keep your hypo treatment with you.", S, V),
        t(X, "Bad day? Don't write off the week. Get back on plan at the next meal.", Mi, W),
        t(X, "Track how you feel as well as what you eat. Patterns often show up between stress and snacking.", Mi),
        t(X, "Bored eating? Find a 5-minute replacement: a walk, a call, a puzzle, a shower.", Mi, W),
        t(X, "Measure portions now and then. They tend to grow over time without you noticing.", W),
        t(X, "Treat portions, not treat days. Something small you enjoy daily beats a big weekend blow-out.", W, Mi),
        t(X, "Watch out for 'healthy' snacks like granola bars and dried fruit. They can be high in sugar.", S, F),
        t(X, "Protein in every meal (fish, chicken, eggs, tofu, beans) helps you stay full and keeps muscle.", F, W),
        t(X, "Nuts are healthy but energy-dense: a small handful (about 30 g) is a portion.", F, W),
        t(X, "Cheese is high in saturated fat and calories. A matchbox-sized piece (about 30 g) is a portion.", F, W),
        t(X, "Salt: aim for under 6 g a day. Check labels; bread, sauces and ready meals add up.", F),
        t(X, "Walking is exercise. A brisk pace where you can talk but not sing is 'moderate activity'.", V),
        t(X, "Clothes fitting better counts as progress, even when the scales are slow.", W, Mi),
        t(X, "Snack swap: a Freddo-size bar instead of a full-size chocolate bar can save over 100 kcal. Check the labels in your cupboard.", W, S),
        t(X, "Thirsty? Plain water is best. Tea and coffee count towards fluids too.", D),
        t(X, "Ask for a smaller portion when eating out, or box half up to take home.", W),
        t(X, "Notice your trigger times for snacking. Have a plan ready for those moments.", W, Mi),
        t(X, "Celebrate progress with something that isn't food: new trainers, a film, a day out.", Mi),
        t(X, "Low-carb or not, consistency beats perfection. Pick an eating pattern you could keep for a year.", W),
        t(X, "Sugar dropping and you're about to drive or exercise? Check first and follow your hypo plan.", S),
    )

    fun count() = ALL.size

    /** Tips suited to this slot and person, most relevant topics first. */
    private val GLUCOSE_WORDS = Regex("(?i)hypo|diabetes|check your sugar|sugar trend|sugar levels|after-meal sugar|sugar steadier|cause lows|sugar dropping|sugars? down")

    /** [glucose]: diabetes or a glucose goal. Without it, tips about blood sugar, hypos and diabetes teams are left out. */
    fun candidates(slot: Slot, focus: Set<Topic>, usesInsulin: Boolean, glucose: Boolean = usesInsulin, excludedTopics: Set<Topic> = emptySet()): List<Tip> =
        ALL.filter { (it.slot == slot || it.slot == Slot.ANY) && !(usesInsulin && it.notWithInsulin) && (glucose || !GLUCOSE_WORDS.containsMatchIn(it.text)) && it.topics.intersect(excludedTopics).isEmpty() }
            .sortedByDescending { (it.topics intersect focus).size + if (it.slot == slot) 1 else 0 }

    private val CALORIE_WORDS = Regex("(?i)kcal|calorie|deficit|budget")

    /** Picks the next tip for this slot, avoiding the [recent] ids where possible. [seed] varies the choice day to day. */
    fun pick(slot: Slot, focus: Set<Topic>, usesInsulin: Boolean, recent: Collection<Int>, seed: Long, glucose: Boolean = usesInsulin, excludedTopics: Set<Topic> = emptySet(),
             noCalories: Boolean = false): Tip? {
        val c = candidates(slot, focus, usesInsulin, glucose, excludedTopics).filter { !noCalories || !CALORIE_WORDS.containsMatchIn(it.text) }
        val fresh = c.filter { it.id !in recent }.ifEmpty { c }
        val relevant = fresh.filter { (it.topics intersect focus).isNotEmpty() }.ifEmpty { fresh }
        return relevant.getOrNull(((seed % relevant.size) + relevant.size).toInt() % relevant.size)
    }

    /** Which slot a time of day falls in (minutes after midnight), given tonight's bedtime (night clock, can be past 1440). */
    fun slotAt(minute: Int, bedNight: Int = 23 * 60): Slot {
        val bed = bedNight % 1440
        val m = minute
        val toBed = ((bed - m) + 1440) % 1440
        return when {
            toBed in 0..75 -> Slot.BEDTIME
            m in 300 until 690 -> Slot.MORNING
            m in 690 until 750 || m in 1020 until 1110 -> Slot.BEFORE_MEAL
            m in 750 until 1020 -> Slot.AFTERNOON
            else -> Slot.EVENING
        }
    }

    fun focusTopics(weight: Boolean, sugar: Boolean, sleep: Boolean) = buildSet {
        if (weight) { add(Topic.WEIGHT); add(Topic.FOOD) }
        if (sugar) { add(Topic.SUGAR); add(Topic.MOVE) }
        if (sleep) add(Topic.SLEEP)
        add(Topic.DRINK); add(Topic.MIND)
        if (weight) add(Topic.MOVE)
    }
}
