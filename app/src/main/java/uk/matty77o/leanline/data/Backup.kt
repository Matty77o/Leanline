package uk.matty77o.leanline.data

import androidx.room.withTransaction
import org.json.JSONArray
import org.json.JSONObject

/** Full JSON backup / restore and CSV export. Nothing leaves the phone unless you share the file. */
object Backup {
    const val FORMAT = 1

    private fun JSONObject.optD(k: String): Double? = if (has(k) && !isNull(k)) getDouble(k) else null
    private fun JSONObject.optI(k: String): Int? = if (has(k) && !isNull(k)) getInt(k) else null
    private fun JSONObject.optS(k: String): String? = if (has(k) && !isNull(k)) getString(k) else null
    private fun JSONObject.putN(k: String, v: Any?): JSONObject = put(k, v ?: JSONObject.NULL)

    suspend fun export(db: LeanDb): String {
        val d = db.dao()
        val root = JSONObject().put("app", "Lemy").put("format", FORMAT).put("exportedAt", System.currentTimeMillis())
        d.profileNow()?.let { p ->
            root.put("profile", JSONObject().put("sex", p.sex).put("birthYear", p.birthYear).put("heightCm", p.heightCm)
                .put("startWeightKg", p.startWeightKg).put("startEpochDay", p.startEpochDay).put("targetWeightKg", p.targetWeightKg)
                .put("activity", p.activity).put("typicalSteps", p.typicalSteps).put("goalKgPerWeek", p.goalKgPerWeek)
                .put("weeklyExerciseKcal", p.weeklyExerciseKcal).put("usesInsulin", p.usesInsulin)
                .putN("overrideKcal", p.overrideKcal).putN("overrideProtein", p.overrideProtein)
                .putN("overrideFat", p.overrideFat).putN("overrideCarbs", p.overrideCarbs).put("mealShares", p.mealShares)
                .put("activeDaysOfWeek", p.activeDaysOfWeek).put("activeDayBonusKcal", p.activeDayBonusKcal).putN("health", p.health))
        }
        root.put("foods", JSONArray(d.allFoods().map { f ->
            JSONObject().put("id", f.id).put("name", f.name).put("brand", f.brand).putN("barcode", f.barcode).putN("servingG", f.servingG)
                .putN("servingLabel", f.servingLabel).putN("packageSize", f.packageSize).put("isLiquid", f.isLiquid)
                .put("kcal", f.kcal).put("protein", f.protein).put("fat", f.fat).put("satFat", f.satFat).put("carbs", f.carbs)
                .put("sugars", f.sugars).put("fibre", f.fibre).put("salt", f.salt).put("polyols", f.polyols)
                .put("source", f.source).put("reliability", f.reliability).put("ukConfirmed", f.ukConfirmed).putN("imageUrl", f.imageUrl)
                .putN("lastVerifiedEpochSec", f.lastVerifiedEpochSec).put("favourite", f.favourite).put("lastUsed", f.lastUsed)
        }))
        root.put("foodLog", JSONArray(d.allLogs().map { l ->
            JSONObject().put("id", l.id).put("epochDay", l.epochDay).put("minuteOfDay", l.minuteOfDay).put("meal", l.meal).putN("foodId", l.foodId)
                .put("name", l.name).put("grams", l.grams).put("kcal", l.kcal).put("protein", l.protein).put("fat", l.fat).put("satFat", l.satFat)
                .put("carbs", l.carbs).put("sugars", l.sugars).put("fibre", l.fibre).put("salt", l.salt).put("polyols", l.polyols).put("isLiquid", l.isLiquid).put("lemyPoints", l.lemyPoints ?: JSONObject.NULL)
        }))
        root.put("weights", JSONArray(d.allWeights().map { w ->
            JSONObject().put("id", w.id).put("epochDay", w.epochDay).put("minuteOfDay", w.minuteOfDay).put("kg", w.kg)
                .putN("bodyFatPct", w.bodyFatPct).put("source", w.source).putN("externalId", w.externalId)
                .putN("leanKg", w.leanKg).putN("boneKg", w.boneKg).putN("waterKg", w.waterKg).putN("bmrKcal", w.bmrKcal).putN("morningKg", w.morningKg).putN("context", w.context)
        }))
        root.put("days", JSONArray(d.allDays().map { x ->
            JSONObject().put("epochDay", x.epochDay).putN("steps", x.steps).putN("sleepHours", x.sleepHours).put("waterMl", x.waterMl)
                .putN("stepsSource", x.stepsSource).putN("sleepSource", x.sleepSource).putN("distanceKm", x.distanceKm).put("hcWaterMl", x.hcWaterMl)
                .putN("hcActiveKcal", x.hcActiveKcal).putN("hcTotalKcal", x.hcTotalKcal).putN("bedtimeMin", x.bedtimeMin).putN("wakeMin", x.wakeMin)
                .putN("deepMin", x.deepMin).putN("remMin", x.remMin).putN("lightMin", x.lightMin).putN("awakeMin", x.awakeMin).putN("sleepInterruptions", x.sleepInterruptions)
        }))
        root.put("exercises", JSONArray(d.allExercises().map { e ->
            JSONObject().put("id", e.id).put("epochDay", e.epochDay).put("minuteOfDay", e.minuteOfDay).put("type", e.type).put("intensity", e.intensity)
                .put("minutes", e.minutes).putN("distanceKm", e.distanceKm).putN("avgHr", e.avgHr).putN("claimedKcal", e.claimedKcal)
                .put("useClaimed", e.useClaimed).put("countedInSteps", e.countedInSteps).put("notes", e.notes).put("source", e.source).putN("externalId", e.externalId)
                .putN("claimedType", e.claimedType).putN("verifiedBy", e.verifiedBy).putN("avgSpeedKmh", e.avgSpeedKmh).putN("sessionSteps", e.sessionSteps).putN("route", e.route).putN("ascentM", e.ascentM)
        }))
        root.put("toilet", JSONArray(d.allToilet().map { t ->
            JSONObject().put("id", t.id).put("epochDay", t.epochDay).put("minuteOfDay", t.minuteOfDay).put("urine", t.urine).put("bowel", t.bowel)
                .put("other", t.other).putN("urineMl", t.urineMl).putN("urineColour", t.urineColour).putN("urgency", t.urgency).put("overnight", t.overnight)
                .putN("bristol", t.bristol).putN("stoolSize", t.stoolSize).putN("straining", t.straining).put("notes", t.notes)
        }))
        root.put("drinks", JSONArray(d.allWater().map { w ->
            JSONObject().put("id", w.id).put("epochDay", w.epochDay).put("minuteOfDay", w.minuteOfDay).put("ml", w.ml).put("kind", w.kind)
        }))
        // Nightscout records are personal data too: include them in full backups and restores.
        root.put("glucose", JSONArray(d.allGlucose().map { g ->
            JSONObject().put("id", g.id).put("epochMs", g.epochMs).put("mmol", g.mmol)
                .putN("direction", g.direction).put("externalId", g.externalId)
        }))
        root.put("recipes", JSONArray(d.allRecipes().map { r -> JSONObject().put("foodId", r.foodId).put("portions", r.portions).putN("cookedWeightG", r.cookedWeightG).put("uid", r.uid).put("stockTaken", r.stockTaken) }))
        root.put("recipeItems", JSONArray(d.allRecipeItems().map { i ->
            JSONObject().put("id", i.id).put("recipeFoodId", i.recipeFoodId).put("name", i.name).put("grams", i.grams).put("kcal", i.kcal)
                .put("protein", i.protein).put("fat", i.fat).put("satFat", i.satFat).put("carbs", i.carbs).put("sugars", i.sugars)
                .put("fibre", i.fibre).put("salt", i.salt).put("polyols", i.polyols)
        }))
        root.put("measurements", JSONArray(d.allMeasurements().map { m ->
            JSONObject().put("id", m.id).put("epochDay", m.epochDay).putN("waistCm", m.waistCm).putN("hipsCm", m.hipsCm).putN("chestCm", m.chestCm)
                .putN("armCm", m.armCm).putN("thighCm", m.thighCm).putN("neckCm", m.neckCm).put("notes", m.notes)
        }))
        root.put("mealPlan", JSONArray(d.allPlan().map { m ->
            JSONObject().put("id", m.id).put("epochDay", m.epochDay).put("meal", m.meal).put("name", m.name).putN("grams", m.grams).putN("kcal", m.kcal)
                .putN("protein", m.protein).putN("carbs", m.carbs).putN("fat", m.fat).put("note", m.note).put("source", m.source)
        }))
        root.put("pantry", JSONArray(d.pantryNow().map { i ->
            JSONObject().put("id", i.id).put("place", i.place).put("name", i.name).put("brand", i.brand).putN("barcode", i.barcode).putN("portionG", i.portionG)
                .putN("packG", i.packG).put("count", i.count).put("kcal", i.kcal).put("protein", i.protein).put("fat", i.fat).put("carbs", i.carbs)
                .put("sugars", i.sugars).put("fibre", i.fibre).put("salt", i.salt).put("isSnack", i.isSnack).put("addedMs", i.addedMs)
        }))
        root.put("strength", JSONArray(d.allStrength().map { s ->
            JSONObject().put("id", s.id).put("epochDay", s.epochDay).put("exercise", s.exercise).put("muscleGroup", s.muscleGroup)
                .put("sets", s.sets).put("reps", s.reps).put("weightKg", s.weightKg).put("minuteOfDay", s.minuteOfDay)
        }))
        root.put("mood", JSONArray(d.allMoods().map { m ->
            JSONObject().put("id", m.id).put("epochMs", m.epochMs).put("slot", m.slot).put("mood", m.mood).put("suggestion", m.suggestion)
                .put("promised", m.promised).putN("done", m.done).putN("checkedMs", m.checkedMs)
        }))
        return root.toString(1)
    }

    private fun <T> JSONArray?.mapObj(f: (JSONObject) -> T): List<T> =
        if (this == null) emptyList() else (0 until length()).map { f(getJSONObject(it)) }

    /** Replaces all data with the backup's contents, in one transaction (all or nothing). Returns a summary. */
    suspend fun restore(db: LeanDb, json: String): String {
        val r = JSONObject(json)
        require(r.optString("app") in setOf("Lemy", "Lemy")) { "This isn't a Lemy backup file" }
        val format = r.optInt("format", 1)
        require(format in 1..FORMAT) { "This backup format isn't supported by this version of Lemy" }
        val d = db.dao()
        val foods = r.optJSONArray("foods").mapObj { o ->
            FoodEntity(o.getLong("id"), o.getString("name"), o.optString("brand"), o.optS("barcode"), o.optD("servingG"), o.optS("servingLabel"),
                o.optS("packageSize"), o.optBoolean("isLiquid"), o.getDouble("kcal"), o.getDouble("protein"), o.getDouble("fat"), o.getDouble("satFat"),
                o.getDouble("carbs"), o.getDouble("sugars"), o.getDouble("fibre"), o.getDouble("salt"), o.optDouble("polyols", 0.0),
                o.getString("source"), o.getString("reliability"), o.optBoolean("ukConfirmed"), o.optS("imageUrl"),
                if (o.has("lastVerifiedEpochSec") && !o.isNull("lastVerifiedEpochSec")) o.getLong("lastVerifiedEpochSec") else null,
                o.optBoolean("favourite"), o.optLong("lastUsed"))
        }
        val logs = r.optJSONArray("foodLog").mapObj { o ->
            FoodLogEntity(o.getLong("id"), o.getLong("epochDay"), o.getInt("minuteOfDay"), o.getString("meal"),
                if (o.has("foodId") && !o.isNull("foodId")) o.getLong("foodId") else null, o.getString("name"), o.getDouble("grams"),
                o.getDouble("kcal"), o.getDouble("protein"), o.getDouble("fat"), o.getDouble("satFat"), o.getDouble("carbs"),
                o.getDouble("sugars"), o.getDouble("fibre"), o.getDouble("salt"), o.optDouble("polyols", 0.0), o.optBoolean("isLiquid", false),
                if (o.isNull("lemyPoints")) null else o.optDouble("lemyPoints").takeIf { !it.isNaN() })
        }
        val weights = r.optJSONArray("weights").mapObj { o ->
            WeightEntity(o.getLong("id"), o.getLong("epochDay"), o.getInt("minuteOfDay"), o.getDouble("kg"), o.optD("bodyFatPct"), o.optString("source", "Manual"), o.optS("externalId"),
                o.optD("leanKg"), o.optD("boneKg"), o.optD("waterKg"), o.optD("bmrKcal"), o.optD("morningKg"), o.optS("context"))
        }
        val days = r.optJSONArray("days").mapObj { o -> DayEntity(o.getLong("epochDay"), o.optI("steps"), o.optD("sleepHours"), o.optInt("waterMl", 0),
            o.optS("stepsSource"), o.optS("sleepSource"), o.optD("distanceKm"), o.optInt("hcWaterMl", 0), o.optD("hcActiveKcal"), o.optD("hcTotalKcal"),
            o.optI("bedtimeMin"), o.optI("wakeMin"), o.optI("deepMin"), o.optI("remMin"), o.optI("lightMin"), o.optI("awakeMin"), o.optI("sleepInterruptions")) }
        val ex = r.optJSONArray("exercises").mapObj { o ->
            ExerciseEntity(o.getLong("id"), o.getLong("epochDay"), o.getInt("minuteOfDay"), o.getString("type"), o.getString("intensity"),
                o.getDouble("minutes"), o.optD("distanceKm"), o.optD("avgHr"), o.optD("claimedKcal"), o.optBoolean("useClaimed"),
                o.getBoolean("countedInSteps"), o.optString("notes"), o.optString("source", "Manual"), o.optS("externalId"),
                o.optS("claimedType"), o.optS("verifiedBy"), o.optD("avgSpeedKmh"), o.optI("sessionSteps"), o.optS("route"), o.optD("ascentM"))
        }
        val p = r.optJSONObject("profile")?.let { o ->
            ProfileEntity(1, o.getString("sex"), o.getInt("birthYear"), o.getDouble("heightCm"), o.getDouble("startWeightKg"), o.getLong("startEpochDay"),
                o.getDouble("targetWeightKg"), o.getString("activity"), o.getInt("typicalSteps"), o.getDouble("goalKgPerWeek"),
                o.optDouble("weeklyExerciseKcal", 0.0), o.optBoolean("usesInsulin"), o.optD("overrideKcal"), o.optD("overrideProtein"),
                o.optD("overrideFat"), o.optD("overrideCarbs"), o.optString("mealShares", "0.25,0.35,0.30,0.10"),
                o.optString("activeDaysOfWeek", ""), o.optDouble("activeDayBonusKcal", 0.0), o.optS("health"))
        }
        val toilet = r.optJSONArray("toilet").mapObj { o ->
            ToiletEntity(o.getLong("id"), o.getLong("epochDay"), o.getInt("minuteOfDay"), o.getBoolean("urine"), o.getBoolean("bowel"), o.optBoolean("other"),
                o.optI("urineMl"), o.optI("urineColour"), o.optI("urgency"), o.optBoolean("overnight"), o.optI("bristol"), o.optS("stoolSize"),
                if (o.has("straining") && !o.isNull("straining")) o.getBoolean("straining") else null, o.optString("notes"))
        }
        val drinks = r.optJSONArray("drinks").mapObj { o -> WaterLogEntity(o.getLong("id"), o.getLong("epochDay"), o.getInt("minuteOfDay"), o.getInt("ml"), o.optString("kind", "WATER")) }
        val recipes = r.optJSONArray("recipes").mapObj { o -> RecipeEntity(o.getLong("foodId"), o.getInt("portions"), o.optD("cookedWeightG"), stockTaken = true).let { e: RecipeEntity -> o.optString("uid").takeIf { u -> u.isNotBlank() }?.let { u -> e.copy(uid = u) } ?: e } }
        val items = r.optJSONArray("recipeItems").mapObj { o ->
            RecipeItemEntity(o.getLong("id"), o.getLong("recipeFoodId"), o.getString("name"), o.getDouble("grams"), o.getDouble("kcal"), o.getDouble("protein"),
                o.getDouble("fat"), o.getDouble("satFat"), o.getDouble("carbs"), o.getDouble("sugars"), o.getDouble("fibre"), o.getDouble("salt"), o.optDouble("polyols", 0.0))
        }
        // Optional for older format-1 backups created before glucose was included.
        val glucose = r.optJSONArray("glucose").mapObj { o ->
            GlucoseEntity(o.getLong("id"), o.getLong("epochMs"), o.getDouble("mmol"), o.optS("direction"), o.getString("externalId"))
        }
        val measurements = r.optJSONArray("measurements")?.mapObj { o ->
            MeasurementEntity(o.getLong("id"), o.getLong("epochDay"), o.optD("waistCm"), o.optD("hipsCm"), o.optD("chestCm"), o.optD("armCm"),
                o.optD("thighCm"), o.optD("neckCm"), o.optString("notes"))
        }
        val plan = r.optJSONArray("mealPlan")?.mapObj { o ->
            MealPlanEntity(o.getLong("id"), o.getLong("epochDay"), o.getString("meal"), o.getString("name"), o.optD("grams"), o.optD("kcal"),
                o.optD("protein"), o.optD("carbs"), o.optD("fat"), o.optString("note"), o.optString("source", "Manual"))
        }
        val pantry = r.optJSONArray("pantry")?.mapObj { o ->
            PantryItemEntity(o.getLong("id"), o.getString("place"), o.getString("name"), o.optString("brand"), o.optS("barcode"), o.optD("portionG"),
                o.optD("packG"), o.optInt("count", 1), o.getDouble("kcal"), o.optDouble("protein", 0.0), o.optDouble("fat", 0.0), o.optDouble("carbs", 0.0),
                o.optDouble("sugars", 0.0), o.optDouble("fibre", 0.0), o.optDouble("salt", 0.0), o.optBoolean("isSnack"), o.optLong("addedMs", 0L))
        }
        val strength = r.optJSONArray("strength")?.mapObj { o ->
            StrengthEntity(o.getLong("id"), o.getLong("epochDay"), o.getString("exercise"), o.getString("muscleGroup"), o.getInt("sets"), o.getInt("reps"),
                o.optDouble("weightKg", 0.0), o.optInt("minuteOfDay", 0))
        }
        val moods = r.optJSONArray("mood")?.mapObj { o ->
            MoodEntity(o.getLong("id"), o.getLong("epochMs"), o.getString("slot"), o.getString("mood"), o.getString("suggestion"), o.optBoolean("promised"),
                if (o.isNull("done") || !o.has("done")) null else o.getBoolean("done"), if (o.isNull("checkedMs") || !o.has("checkedMs")) null else o.getLong("checkedMs"))
        }
        db.withTransaction {
            moods?.let { d.clearMoods(); d.putMoods(it) }
            strength?.let { d.clearStrength(); d.putStrength(it) }
            pantry?.let { d.clearPantry(); d.putPantry(it) }
            // Older backups don't have these: leave what's on the phone alone rather than wiping it.
            measurements?.let { d.clearMeasurements(); d.putMeasurements(it) }
            plan?.let { d.clearPlan(); d.putPlan(it) }
            d.clearLogs(); d.clearFoods(); d.clearWeights(); d.clearDays(); d.clearExercises(); d.clearProfile()
            d.clearToilet(); d.clearWater(); d.clearRecipes(); d.clearRecipeItems(); d.clearGlucose()
            d.putToilet(toilet); d.putWater(drinks); d.putRecipes(recipes); d.putRecipeItems(items); d.putGlucose(glucose)
            p?.let { d.saveProfile(it) }
            d.putFoods(foods); d.putLogs(logs); d.putWeights(weights); d.putDays(days); d.putExercises(ex)
        }
        return "Restored ${logs.size} food entries, ${weights.size} weigh-ins, ${ex.size} workouts, ${toilet.size} toilet visits, ${drinks.size} drinks, ${glucose.size} glucose readings and ${foods.size} saved foods."
    }

    private fun csv(s: String) = "\"" + s.replace("\"", "\"\"") + "\""

    suspend fun csvFoodLog(db: LeanDb): String {
        val sb = StringBuilder("date,time,meal,food,grams,kcal,kj,protein_g,fat_g,saturates_g,carbs_g,sugars_g,fibre_g,salt_g\n")
        for (l in db.dao().allLogs().sortedWith(compareBy({ it.epochDay }, { it.minuteOfDay }))) {
            sb.append(Dates.uk(l.epochDay)).append(',').append(Dates.time(l.minuteOfDay)).append(',').append(l.meal).append(',')
                .append(csv(l.name)).append(',').append(l.grams).append(',').append(l.kcal).append(',').append(l.kcal * 4.184).append(',')
                .append(l.protein).append(',').append(l.fat).append(',').append(l.satFat).append(',').append(l.carbs).append(',')
                .append(l.sugars).append(',').append(l.fibre).append(',').append(l.salt).append('\n')
        }
        sb.append("\ntoilet visits\ndate,time,urine,bowel,urine_ml,colour,urgency,overnight,bristol,size,straining,notes\n")
        for (t in db.dao().allToilet().sortedWith(compareBy({ it.epochDay }, { it.minuteOfDay })))
            sb.append(Dates.uk(t.epochDay)).append(',').append(Dates.time(t.minuteOfDay)).append(',').append(t.urine).append(',').append(t.bowel).append(',')
                .append(t.urineMl ?: "").append(',').append(t.urineColour ?: "").append(',').append(t.urgency ?: "").append(',').append(t.overnight).append(',')
                .append(t.bristol ?: "").append(',').append(t.stoolSize ?: "").append(',').append(t.straining ?: "").append(',').append(csv(t.notes)).append('\n')
        sb.append("\ndrinks\ndate,time,ml,kind\n")
        for (w in db.dao().allWater().sortedWith(compareBy({ it.epochDay }, { it.minuteOfDay })))
            sb.append(Dates.uk(w.epochDay)).append(',').append(Dates.time(w.minuteOfDay)).append(',').append(w.ml).append(',').append(w.kind).append('\n')
        sb.append("\nweigh-ins\ndate,time,kg,body_fat_pct,source\n")
        for (w in db.dao().allWeights().sortedWith(compareBy({ it.epochDay }, { it.minuteOfDay })))
            sb.append(Dates.uk(w.epochDay)).append(',').append(Dates.time(w.minuteOfDay)).append(',').append(w.kg).append(',')
                .append(w.bodyFatPct ?: "").append(',').append(csv(w.source)).append('\n')
        return sb.toString()
    }
}
