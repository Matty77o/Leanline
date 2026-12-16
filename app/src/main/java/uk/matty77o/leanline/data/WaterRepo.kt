package uk.matty77o.leanline.data

import androidx.room.withTransaction

/** Drinks are logged with a time; the day's manual total is kept in step for quick reads. */
object WaterRepo {
    suspend fun add(db: LeanDb, day: Long, ml: Int, minute: Int = Dates.nowMinute(), kind: String = "WATER") = db.withTransaction {
        val dao = db.dao()
        dao.insertWater(WaterLogEntity(epochDay = day, minuteOfDay = minute, ml = ml, kind = kind))
        val d = dao.dayNow(day) ?: DayEntity(day)
        dao.saveDay(d.copy(waterMl = d.waterMl + ml))
    }

    suspend fun removeLast(db: LeanDb, day: Long) = db.withTransaction {
        val dao = db.dao()
        val last = dao.lastWater(day) ?: return@withTransaction
        dao.deleteWater(last)
        val d = dao.dayNow(day) ?: DayEntity(day)
        dao.saveDay(d.copy(waterMl = (d.waterMl - last.ml).coerceAtLeast(0)))
    }
}
