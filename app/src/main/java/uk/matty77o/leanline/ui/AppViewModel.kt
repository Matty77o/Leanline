package uk.matty77o.leanline.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import uk.matty77o.leanline.data.Backup
import uk.matty77o.leanline.data.DayEntity
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.ExerciseEntity
import uk.matty77o.leanline.data.FoodEntity
import uk.matty77o.leanline.data.FoodLogEntity
import uk.matty77o.leanline.data.LeanDb
import uk.matty77o.leanline.data.ProfileEntity
import uk.matty77o.leanline.data.WeightEntity
import uk.matty77o.leanline.engine.Meal
import uk.matty77o.leanline.health.HcStatus
import uk.matty77o.leanline.health.HealthSync
import uk.matty77o.leanline.net.Nightscout
import uk.matty77o.leanline.net.NsConfig
import uk.matty77o.leanline.engine.Nutrients
import uk.matty77o.leanline.engine.Nutrition
import uk.matty77o.leanline.net.FoundProduct
import uk.matty77o.leanline.net.OpenFoodFacts
import uk.matty77o.leanline.update.UpdateInfo
import uk.matty77o.leanline.update.Updater

sealed interface SearchState {
    data object Idle : SearchState
    data object Loading : SearchState
    data class Results(val items: List<FoundProduct>, val query: String) : SearchState
    data class Error(val message: String) : SearchState
}

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModel(app: Application) : AndroidViewModel(app) {
    val db = LeanDb.get(app)
    private val dao = db.dao()
    private val prefs = app.getSharedPreferences("ui", Context.MODE_PRIVATE)

    val today = MutableStateFlow(Dates.today())
    val selectedDay = MutableStateFlow(Dates.today())

    val profile = dao.profile().stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val profileLoaded = MutableStateFlow(false)
    val weights = dao.weights().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val library = dao.library().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val dayLogs = selectedDay.flatMapLatest { dao.logsFor(it) }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val dayEntity = selectedDay.flatMapLatest { dao.day(it) }.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val dayExercises = selectedDay.flatMapLatest { dao.exercisesFor(it) }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val todayLogs = today.flatMapLatest { dao.logsFor(it) }
    private val todayDay = today.flatMapLatest { dao.day(it) }
    val todayLogsState = today.flatMapLatest { dao.logsFor(it) }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val todayEx = today.flatMapLatest { dao.exercisesFor(it) }
    private val logs28 = today.flatMapLatest { dao.logsBetween(it - 28, it) }
    private val ex28 = today.flatMapLatest { dao.exercisesBetween(it - 28, it) }

    private val glucose48 = today.flatMapLatest { t ->
        val start = java.time.LocalDate.ofEpochDay(t - 1).atStartOfDay(Dates.zone).toInstant().toEpochMilli()
        dao.glucoseBetween(start, Long.MAX_VALUE)
    }
    val glucose: StateFlow<List<uk.matty77o.leanline.data.GlucoseEntity>> = glucose48.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val importedWeights = dao.importedWeightCount().stateIn(viewModelScope, SharingStarted.Eagerly, 0)
    val importedWorkouts = dao.importedExerciseCount().stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    private data class TodayBundle(val logs: List<FoodLogEntity>, val day: DayEntity?, val ex: List<ExerciseEntity>)
    private data class HistBundle(val logs: List<FoodLogEntity>, val ex: List<ExerciseEntity>, val glucose: List<uk.matty77o.leanline.data.GlucoseEntity>, val stride: Double?)

    val dashboard: StateFlow<DashboardModel?> = combine(
        profile, weights,
        combine(todayLogs, todayDay, todayEx) { a, b, c -> TodayBundle(a, b, c) },
        combine(logs28, ex28, glucose48, stride) { a, b, g, st -> HistBundle(a, b, g, st) },
        today
    ) { p, w, t, h, d ->
        p?.let { Calc.dashboard(it, w, t.logs, t.day, t.ex, h.logs, h.ex, d, h.glucose, h.stride) }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val search = MutableStateFlow<SearchState>(SearchState.Idle)
    val message = MutableStateFlow<String?>(null)
    val update = MutableStateFlow<UpdateInfo?>(null)

    init {
        viewModelScope.launch { dao.profileNow(); profileLoaded.value = true }
    }

    fun refreshDate() { val t = Dates.today(); if (today.value != t) { today.value = t } }
    fun shiftDay(by: Int) { selectedDay.value = (selectedDay.value + by).coerceAtMost(Dates.today()) }

    // ---------- profile ----------
    fun saveProfile(p: ProfileEntity, firstWeight: Boolean) = viewModelScope.launch {
        dao.saveProfile(p)
        if (firstWeight) dao.insertWeight(WeightEntity(epochDay = p.startEpochDay, minuteOfDay = Dates.nowMinute(), kg = p.startWeightKg, source = "Setup"))
    }

    // ---------- food ----------
    fun logFood(food: FoodEntity, grams: Double, meal: Meal, day: Long = selectedDay.value, minute: Int = Dates.nowMinute()) = viewModelScope.launch {
        val existing = food.barcode?.let { dao.foodByBarcode(it) }
        val id = when {
            food.id != 0L -> food.id
            existing != null -> existing.id
            else -> dao.insertFood(food)
        }
        dao.touchFood(id, System.currentTimeMillis())
        val n: Nutrients = Nutrition.forQuantity(food.per100(), grams)
        dao.insertLog(FoodLogEntity(epochDay = day, minuteOfDay = minute, meal = meal.name, foodId = id, name = displayName(food),
            grams = grams, kcal = n.kcal, protein = n.protein, fat = n.fat, satFat = n.satFat, carbs = n.carbs, sugars = n.sugars,
            fibre = n.fibre, salt = n.salt, polyols = n.polyols))
        message.value = "Added ${displayName(food)}"
    }

    suspend fun saveFoodNow(food: FoodEntity): Long = dao.insertFood(food)
    fun deleteLog(l: FoodLogEntity) = viewModelScope.launch { dao.deleteLog(l) }
    /** Change amount (nutrients rescale), time or meal of a logged item. */
    fun editLog(l: FoodLogEntity, grams: Double, minute: Int, meal: Meal) = viewModelScope.launch {
        val f = if (l.grams > 0) grams / l.grams else 1.0
        dao.updateLog(l.copy(grams = grams, minuteOfDay = minute, meal = meal.name, kcal = l.kcal * f, protein = l.protein * f, fat = l.fat * f,
            satFat = l.satFat * f, carbs = l.carbs * f, sugars = l.sugars * f, fibre = l.fibre * f, salt = l.salt * f, polyols = l.polyols * f))
    }
    fun toggleFavourite(f: FoodEntity) = viewModelScope.launch { dao.setFavourite(f.id, !f.favourite) }
    fun deleteFood(f: FoodEntity) = viewModelScope.launch { dao.deleteFood(f) }
    fun copyMeal(from: Long, meal: Meal, to: Long) = viewModelScope.launch {
        dao.allLogs().filter { it.epochDay == from && it.meal == meal.name }.forEach { dao.insertLog(it.copy(id = 0, epochDay = to)) }
    }

    suspend fun searchLocal(q: String) = if (q.isBlank()) library.value else dao.searchLocal(q.trim())

    fun searchOnline(q: String) {
        if (q.isBlank()) return
        search.value = SearchState.Loading
        viewModelScope.launch {
            search.value = try { SearchState.Results(OpenFoodFacts.searchUk(q), q) }
            catch (e: Exception) { SearchState.Error(e.message ?: "Couldn't reach Open Food Facts. Check your connection.") }
        }
    }

    /** Barcode → saved food if already in the library (works offline), otherwise Open Food Facts. */
    suspend fun lookupBarcode(code: String): Pair<FoodEntity?, FoundProduct?> {
        dao.foodByBarcode(code)?.let { return it to null }
        return null to OpenFoodFacts.byBarcode(code)
    }

    // ---------- weight / activity ----------
    fun addWeight(kg: Double, bodyFat: Double?, day: Long) = viewModelScope.launch {
        dao.insertWeight(WeightEntity(epochDay = day, minuteOfDay = Dates.nowMinute(), kg = kg, bodyFatPct = bodyFat))
    }
    fun deleteWeight(w: WeightEntity) = viewModelScope.launch { dao.deleteWeight(w) }

    fun updateDay(day: Long, f: (DayEntity) -> DayEntity) = viewModelScope.launch {
        dao.saveDay(f(dao.dayNow(day) ?: DayEntity(day)))
    }
    fun addExercise(e: ExerciseEntity) = viewModelScope.launch { dao.insertExercise(e) }
    suspend fun addExerciseNow(e: ExerciseEntity): Long = dao.insertExercise(e)
    fun updateExercise(e: ExerciseEntity) = viewModelScope.launch { dao.updateExercise(e) }
    fun exercise(id: Long) = dao.exercise(id)

    // ---------- GPS stride + water ----------
    val stride = MutableStateFlow(uk.matty77o.leanline.track.Stride.get(app))
    fun refreshStride() { stride.value = uk.matty77o.leanline.track.Stride.get(getApplication()) }
    val water = MutableStateFlow(uk.matty77o.leanline.remind.WaterPrefs.get(app))
    fun saveWater(s: uk.matty77o.leanline.remind.WaterSettings) { uk.matty77o.leanline.remind.WaterPrefs.save(getApplication(), s); water.value = s }
    fun deleteExercise(e: ExerciseEntity) = viewModelScope.launch { dao.deleteExercise(e) }

    // ---------- dashboard layout ----------
    val allCards = listOf("hero", "tiles", "meals", "glucose", "journey", "nutrients", "prediction")
    val cardOrder = MutableStateFlow((prefs.getString("cards2", null)?.split(',')?.filter { it in allCards } ?: emptyList()).let { saved ->
        saved + allCards.filter { it !in saved }
    })
    val hiddenCards = MutableStateFlow(prefs.getStringSet("hidden2", emptySet())!!.toSet())
    fun moveCard(key: String, by: Int) {
        val l = cardOrder.value.toMutableList(); val i = l.indexOf(key); val j = i + by
        if (i < 0 || j !in l.indices) return
        l.removeAt(i); l.add(j, key); cardOrder.value = l
        prefs.edit().putString("cards2", l.joinToString(",")).apply()
    }
    fun toggleCard(key: String) {
        val s = hiddenCards.value.toMutableSet(); if (!s.add(key)) s.remove(key)
        hiddenCards.value = s; prefs.edit().putStringSet("hidden2", s).apply()
    }

    // ---------- backup ----------
    suspend fun exportJson() = Backup.export(db)
    suspend fun exportCsv() = Backup.csvFoodLog(db)
    suspend fun restore(json: String) = Backup.restore(db, json)
    fun deleteEverything() = viewModelScope.launch {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { db.clearAllTables() }
        message.value = "All data deleted"
    }

    // ---------- connections ----------
    val hcStatus = MutableStateFlow<HcStatus?>(null)
    val nsConfig = MutableStateFlow(Nightscout.config(app))
    val syncing = MutableStateFlow(false)
    private var lastAutoSync = 0L

    fun refreshHcStatus() = viewModelScope.launch { hcStatus.value = HealthSync.status(getApplication()) }

    /** Runs on app open/resume (at most every 5 minutes) and from the Sync buttons. */
    fun syncAll(force: Boolean) {
        if (syncing.value) return
        if (!force && System.currentTimeMillis() - lastAutoSync < 5 * 60_000) return
        lastAutoSync = System.currentTimeMillis()
        syncing.value = true
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val out = mutableListOf<String>()
            try {
                if (HealthSync.isAvailable(ctx) && HealthSync.granted(ctx).isNotEmpty())
                    out += kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { HealthSync.sync(ctx, dao) }
                if (Nightscout.config(ctx) != null) out += Nightscout.sync(ctx, dao)
            } catch (e: Exception) { out += "Sync failed: ${e.message}" }
            hcStatus.value = HealthSync.status(ctx)
            syncing.value = false
            if (force) message.value = out.joinToString("\n").ifBlank { "Nothing connected yet" }
        }
    }

    suspend fun testNightscout(cfg: NsConfig) = Nightscout.test(cfg)
    fun saveNightscout(url: String, cred: String, secret: Boolean) {
        Nightscout.save(getApplication(), url, cred, secret); nsConfig.value = Nightscout.config(getApplication()); syncAll(true)
    }
    fun disconnectNightscout() = viewModelScope.launch {
        Nightscout.disconnect(getApplication()); nsConfig.value = null; dao.clearGlucose(); message.value = "Nightscout disconnected"
    }

    // ---------- updates ----------
    fun checkUpdate(force: Boolean) = viewModelScope.launch {
        val u = Updater.check(getApplication(), force)
        update.value = u
        if (force && u == null) message.value = "You're on the latest version (build ${Updater.installedBuild})"
    }

    companion object {
        fun displayName(f: FoodEntity) = if (f.brand.isNotBlank() && !f.name.contains(f.brand, true)) "${f.brand} ${f.name}" else f.name
    }
}
