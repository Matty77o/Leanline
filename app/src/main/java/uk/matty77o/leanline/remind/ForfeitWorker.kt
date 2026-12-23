package uk.matty77o.leanline.remind

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.RewardsPrefs
import uk.matty77o.leanline.engine.Rewards

/** At 6pm: were the forfeit's 5,000 steps done? If not, 300 kcal comes off today's budget. */
class ForfeitWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val f = RewardsPrefs.forfeit(ctx) ?: return Result.success()
        if (f.day != Dates.today() || f.status != Rewards.Status.PENDING) return Result.success()
        val dao = uk.matty77o.leanline.data.LeanDb.get(ctx).dao()
        runCatching { uk.matty77o.leanline.move.MoveReminder.readSteps(ctx)?.let { uk.matty77o.leanline.move.PhoneSteps.record(ctx, dao, it) } }
        val steps = dao.daysRange(f.day, f.day).firstOrNull()?.steps ?: 0
        // A break or a safety pause that started since cancels the forfeit.
        val status = if (uk.matty77o.leanline.data.ExerciseGate.blocked(ctx)) Rewards.Status.PASSED
            else Rewards.resolve(f.status, steps, Rewards.FORFEIT_DEADLINE_MIN)
        RewardsPrefs.setForfeit(ctx, f.copy(status = status))
        return Result.success()
    }

    companion object {
        fun schedule(ctx: Context) {
            val now = java.time.ZonedDateTime.now(Dates.zone)
            val at = now.toLocalDate().atTime(18, 0).atZone(Dates.zone)
            val delay = java.time.Duration.between(now, at).toMillis().coerceAtLeast(0L)
            WorkManager.getInstance(ctx).enqueueUniqueWork("forfeit", ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<ForfeitWorker>().setInitialDelay(delay, java.util.concurrent.TimeUnit.MILLISECONDS).build())
        }
    }
}
