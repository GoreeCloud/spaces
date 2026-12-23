package com.goreecloud.spaces

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.os.UserManager

/** Timing rules for the temporary install window. Missing, future or elapsed times all count as expired. */
internal object InstallWindowPolicy {
    const val WINDOW_MS = 10L * 60 * 1000
    fun expired(openedAt: Long, now: Long): Boolean =
        openedAt <= 0 || now < openedAt || now - openedAt >= WINDOW_MS
}

/**
 * Android blocks unknown-source installs by default in a profile that an app owns, and records the
 * restriction against that owner. This class lifts only that restriction, only in the profile Spaces
 * owns, and only after the person asks. It never touches restrictions set by anyone else.
 *
 * The screen and the scheduled job use separate instances, so every change holds one shared lock.
 */
internal class InstallWindow(private val context: Context) {
    private val prefs = context.getSharedPreferences("install-window", Context.MODE_PRIVATE)
    private val users = context.getSystemService(UserManager::class.java)
    private val jobs = context.getSystemService(JobScheduler::class.java)

    fun isOpen(): Boolean = prefs.contains(OPENED_AT)

    /** True only when the restriction is recorded against Spaces itself. */
    fun ownProtection(): Boolean = context.role() == SpaceRole.OWNED_WORK &&
        context.policy().getUserRestrictions(context.admin()).getBoolean(RESTRICTION)

    fun open(now: Long = System.currentTimeMillis()): Boolean = synchronized(LOCK) {
        if (!ownProtection()) return false
        // Record before lifting: a crash in between leaves a stale record, never an untracked opening.
        if (!prefs.edit().putLong(OPENED_AT, now).commit()) return false
        val opened = try {
            context.policy().clearUserRestriction(context.admin(), RESTRICTION)
            !users.hasUserRestriction(RESTRICTION) && scheduleClose()
        } catch (_: RuntimeException) { false }
        if (!opened) close()
        return opened
    }

    /** Restores the protection and forgets the window only after Android reports the restriction again. */
    fun close(): Boolean = synchronized(LOCK) {
        if (!isOpen()) return true
        if (context.role() != SpaceRole.OWNED_WORK) return false
        return try {
            context.policy().addUserRestriction(context.admin(), RESTRICTION)
            val restored = ownProtection() && users.hasUserRestriction(RESTRICTION)
            if (restored) {
                prefs.edit().remove(OPENED_AT).commit()
                jobs.cancel(JOB_ID)
            }
            restored
        } catch (_: RuntimeException) { false }
    }

    /**
     * Matches the record to the facts: closes an overdue window, or one whose block is already back.
     * After a sudden power loss Android can enforce the block without crediting it to Spaces, so this
     * checks what Android enforces. Closing then makes Spaces the recorded owner again.
     */
    fun reconcile(now: Long = System.currentTimeMillis()): Boolean = synchronized(LOCK) {
        val stale = isOpen() &&
            (InstallWindowPolicy.expired(prefs.getLong(OPENED_AT, 0), now) || users.hasUserRestriction(RESTRICTION))
        if (stale) close() else true
    }

    private fun scheduleClose(): Boolean = jobs.schedule(
        JobInfo.Builder(JOB_ID, ComponentName(context, InstallWindowJob::class.java))
            .setMinimumLatency(InstallWindowPolicy.WINDOW_MS)
            .setOverrideDeadline(InstallWindowPolicy.WINDOW_MS + 60_000)
            .setPersisted(true)
            .build()
    ) == JobScheduler.RESULT_SUCCESS

    private companion object {
        val LOCK = Any()
        const val OPENED_AT = "opened-at"
        const val JOB_ID = 1001
        const val RESTRICTION = UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES
    }
}

/** Closes the window when Spaces is no longer in the foreground. Retries if Android does not confirm. */
class InstallWindowJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        val closed = InstallWindow(this).close()
        if (!closed) jobFinished(params, true)
        return !closed
    }
    override fun onStopJob(params: JobParameters): Boolean = true
}
