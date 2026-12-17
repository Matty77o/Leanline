package uk.matty77o.leanline

import android.app.Application
import uk.matty77o.leanline.data.AutoBackup

/**
 * Application startup hook.
 *
 * WorkManager persists the unique daily backup request across reboots and app updates.
 * Calling configure on each process start is safe: KEEP prevents duplicate schedules.
 */
class LeanApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AutoBackup.configure(this, AutoBackup.enabled(this))
    }
}
