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
        val root = JSONObject().put("app", "Leanline").put("format", FORMAT).put("exportedAt", System.currentTimeMillis())
        d.profileNow()?.let { p ->
            root.put("profile", JSONObject().put("sex", p.sex).put("birthYear", p.birthYear).put("heightCm", p.heightCm)
                .put("startWeightKg", p.startWeightKg).put("startEpochDay", p.startEpochDay).put("targetWeightKg", p.targetWeightKg)
                .put("activity", p.activity).put("typicalSteps", p.typicalSteps).put("goalKgPerWeek", p.goalKgPerWeek)
                .put("weeklyExerciseKcal", p.weeklyExerciseKcal).put("usesInsulin", p.usesInsulin)
                .putN("overrideKcal", p.overrideKcal).putN("overrideProtein", p.overrideProtein)
                .putN("overrideFat", p.overrideFat).putN("overrideCarbs", p.overrideCarbs).put("mealShares", p.mealShares))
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
                .put("carbs", l.carbs).put("sugars", l.sugars).put("fibre", l.fibre).put("salt", l.salt).put("polyols", l.polyols)
        }))
        root.put("weights", JSONArray(d.allWeights().map { w ->
            JSONObject().put("id", w.id).put("epochDay", w.epochDay).put("minuteOfDay", w.minuteOfDay).put("kg", w.kg)
                .putN("bodyFatPct", w.bodyFatPct).put("source", w.source).putN("externalId", w.externalId)
        }))
        root.put("days", JSONArray(d.allDays().map { x ->
            JSONObject().put("epochDay", x.epochDay).putN("steps", x.steps).putN("sleepHours", x.sleepHours).put("waterMl", x.waterMl)
                .putN("stepsSource", x.stepsSource).putN("sleepSource", x.sleepSource).putN("distanceKm", x.distanceKm).put("hcWaterMl", x.hcWaterMl)
                .putN("hcActiveKcal", x.hcActiveKcal).putN("hcTotalKcal", x.hcTotalKcal)
        }))
        root.put("exercises", JSONArray(d.allExercises().map { e ->
            JSONObject().put("id", e.id).put("epochDay", e.epochDay).put("minuteOfDay", e.minuteOfDay).put("type", e.type).put("intensity", e.intensity)
                .put("minutes", e.minutes).putN("distanceKm", e.distanceKm).putN("avgHr", e.avgHr).putN("claimedKcal", e.claimedKcal)
                .put("useClaimed", e.useClaimed).put("countedInSteps", e.countedInSteps).put("notes", e.notes).put("source", e.source).putN("externalId", e.externalId)
                .putN("claimedType", e.claimedType).putN("verifiedBy", e.verifiedBy).putN("avgSpeedKmh", e.avgSpeedKmh).putN("sessionSteps", e.sessionSteps).putN("route", e.route)
        }))
        return root.toString(1)
    }

    private fun <T> JSONArray?.mapObj(f: (JSONObject) -> T): List<T> =
        if (this == null) emptyList() else (0 until length()).map { f(getJSONObject(it)) }

    /** Replaces all data with the backup's contents, in one transaction (all or nothing). Returns a summary. */
    suspend fun restore(db: LeanDb, json: String): String {
        val r = JSONObject(json)
        require(r.optString("app") == "Leanline") { "This isn't a Leanline backup file" }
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
                o.getDouble("sugars"), o.getDouble("fibre"), o.getDouble("salt"), o.optDouble("polyols", 0.0))
        }
        val weights = r.optJSONArray("weights").mapObj { o ->
            WeightEntity(o.getLong("id"), o.getLong("epochDay"), o.getInt("minuteOfDay"), o.getDouble("kg"), o.optD("bodyFatPct"), o.optString("source", "Manual"), o.optS("externalId"))
        }
        val days = r.optJSONArray("days").mapObj { o -> DayEntity(o.getLong("epochDay"), o.optI("steps"), o.optD("sleepHours"), o.optInt("waterMl", 0),
            o.optS("stepsSource"), o.optS("sleepSource"), o.optD("distanceKm"), o.optInt("hcWaterMl", 0), o.optD("hcActiveKcal"), o.optD("hcTotalKcal")) }
        val ex = r.optJSONArray("exercises").mapObj { o ->
            ExerciseEntity(o.getLong("id"), o.getLong("epochDay"), o.getInt("minuteOfDay"), o.getString("type"), o.getString("intensity"),
                o.getDouble("minutes"), o.optD("distanceKm"), o.optD("avgHr"), o.optD("claimedKcal"), o.optBoolean("useClaimed"),
                o.getBoolean("countedInSteps"), o.optString("notes"), o.optString("source", "Manual"), o.optS("externalId"),
                o.optS("claimedType"), o.optS("verifiedBy"), o.optD("avgSpeedKmh"), o.optI("sessionSteps"), o.optS("route"))
        }
        val p = r.optJSONObject("profile")?.let { o ->
            ProfileEntity(1, o.getString("sex"), o.getInt("birthYear"), o.getDouble("heightCm"), o.getDouble("startWeightKg"), o.getLong("startEpochDay"),
                o.getDouble("targetWeightKg"), o.getString("activity"), o.getInt("typicalSteps"), o.getDouble("goalKgPerWeek"),
                o.optDouble("weeklyExerciseKcal", 0.0), o.optBoolean("usesInsulin"), o.optD("overrideKcal"), o.optD("overrideProtein"),
                o.optD("overrideFat"), o.optD("overrideCarbs"), o.optString("mealShares", "0.25,0.35,0.30,0.10"))
        }
        db.withTransaction {
            d.clearLogs(); d.clearFoods(); d.clearWeights(); d.clearDays(); d.clearExercises(); d.clearProfile()
            p?.let { d.saveProfile(it) }
            d.putFoods(foods); d.putLogs(logs); d.putWeights(weights); d.putDays(days); d.putExercises(ex)
        }
        return "Restored ${logs.size} food entries, ${weights.size} weigh-ins, ${ex.size} exercise sessions and ${foods.size} saved foods."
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
        sb.append("\nweigh-ins\ndate,time,kg,body_fat_pct,source\n")
        for (w in db.dao().allWeights().sortedWith(compareBy({ it.epochDay }, { it.minuteOfDay })))
            sb.append(Dates.uk(w.epochDay)).append(',').append(Dates.time(w.minuteOfDay)).append(',').append(w.kg).append(',')
                .append(w.bodyFatPct ?: "").append(',').append(csv(w.source)).append('\n')
        return sb.toString()
    }
}
