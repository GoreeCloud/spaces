package com.goreecloud.spaces

import android.app.AlarmManager
import android.app.AppOpsManager
import android.app.PendingIntent
import android.app.admin.DeviceAdminService
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Handler
import android.os.HandlerThread
import android.os.PowerManager
import android.os.Process
import kotlin.concurrent.thread

/** What the person chose about freezing apps together. Kept in Work only. */
internal class FreezePlan(private val context: Context) {
    private val notes = context.getSharedPreferences("freezing", Context.MODE_PRIVATE)
    val group: Set<String> get() = notes.getStringSet("group", null).orEmpty()
    /** Minutes to wait after the screen turns off, or [OFF]. */
    val minutes: Int get() = notes.getInt("minutes", OFF)
    /** Whether to leave apps in use alone. Never true while Android withholds what that needs. */
    val sparing: Boolean get() = notes.getBoolean("sparing", false) && AppUse(context).allowed()
    var darkSince: Long
        get() = notes.getLong("dark-since", 0)
        set(value) { notes.edit().putLong("dark-since", value).apply() }

    fun setMember(pkgs: Collection<String>, member: Boolean) {
        check(pkgs.all(Guard::validPackage))
        notes.edit().putStringSet("group", if (member) group + pkgs else group - pkgs.toSet()).commit()
    }
    /** App icons on the home screen can be seen by anyone nearby, so they stay hidden until allowed. */
    val icons: Boolean get() = notes.getBoolean("widget-icons", false)
    fun setIcons(value: Boolean) { notes.edit().putBoolean("widget-icons", value).commit() }
    fun setSparing(value: Boolean) { notes.edit().putBoolean("sparing", value).commit() }
    fun setMinutes(value: Int) {
        check(value in CHOICES)
        notes.edit().putInt("minutes", value).commit()
        follow()
    }
    /** Android runs [FreezeWatch] only while it is needed. */
    fun follow() {
        val wanted = context.role() == SpaceRole.OWNED_WORK && minutes != OFF
        context.packageManager.setComponentEnabledSetting(ComponentName(context, FreezeWatch::class.java),
            if (wanted) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, PackageManager.DONT_KILL_APP)
        if (!wanted) FreezeTimer.cancel(context)
    }
    /** Freezes the group now. Used after the screen turned off, so it may leave out what is in use. */
    fun freezeInTheDark() {
        if (context.role() != SpaceRole.OWNED_WORK || minutes == OFF) return
        ProfileEngine(context).freezeGroup(if (sparing) AppUse(context).inUse(darkSince) else emptySet())
        FreezeWidget.refresh(context)
    }
    companion object {
        const val OFF = -1
        val CHOICES = listOf(OFF, 0, 5, 30)
    }
}

/** Does short work off the main thread, and lets Android know when it is over. */
internal fun BroadcastReceiver.briefly(work: () -> Unit) {
    val pending = goAsync()
    thread { try { runCatching(work) } finally { pending.finish() } }
}

/**
 * Notices when the screen turns off. Android itself keeps this running for the app that owns Work, so it
 * needs no notification and no extra permission. It is switched off unless the person asks for it.
 */
class FreezeWatch : DeviceAdminService() {
    private val screen = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_OFF) briefly { FreezeTimer.dark(context) } else FreezeTimer.cancel(context)
        }
    }
    override fun onCreate() {
        super.onCreate()
        registerReceiver(screen, IntentFilter(Intent.ACTION_SCREEN_OFF).apply { addAction(Intent.ACTION_SCREEN_ON) })
        // The screen may have turned off before Android got this far, for example right after a restart.
        if (!getSystemService(PowerManager::class.java).isInteractive) thread { runCatching { FreezeTimer.dark(applicationContext) } }
    }
    override fun onDestroy() {
        unregisterReceiver(screen)
        super.onDestroy()
    }
}

/**
 * Freezes at once, or when the chosen time has passed with the screen still off.
 * Two timers wait for that. The first is on time, and works while [FreezeWatch] runs. The second is a backup:
 * it survives if Spaces is stopped, but Android may let it wait up to ten minutes longer. Freezing twice is harmless.
 */
class FreezeTimer : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = briefly { due(context) }
    internal companion object {
        private val worker by lazy { Handler(HandlerThread("freeze").apply { start() }.looper) }
        private var waiting: AlarmManager.OnAlarmListener? = null
        private fun due(context: Context) {
            if (!context.getSystemService(PowerManager::class.java).isInteractive) FreezePlan(context).freezeInTheDark()
        }
        private fun alarm(context: Context) = PendingIntent.getBroadcast(context, 0, Intent(context, FreezeTimer::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        @Synchronized fun dark(context: Context) {
            cancel(context)
            val plan = FreezePlan(context)
            val now = System.currentTimeMillis()
            plan.darkSince = now
            when (val minutes = plan.minutes) {
                FreezePlan.OFF -> Unit
                0 -> plan.freezeInTheDark()
                else -> {
                    val app = context.applicationContext
                    val clock = app.getSystemService(AlarmManager::class.java)
                    val listener = AlarmManager.OnAlarmListener { runCatching { due(app) } }
                    waiting = listener
                    clock.setExact(AlarmManager.RTC_WAKEUP, now + minutes * 60_000L, "freeze", listener, worker)
                    clock.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, now + minutes * 60_000L, alarm(app))
                }
            }
        }
        @Synchronized fun cancel(context: Context) {
            val clock = context.getSystemService(AlarmManager::class.java)
            waiting?.let(clock::cancel)
            waiting = null
            clock.cancel(alarm(context))
        }
    }
}

internal enum class Use { FRONT, LEFT, BUSY, QUIET, RESTART }
internal class UseEvent(val pkg: String, val part: String, val use: Use, val at: Long)

/** Which apps in Work are open or doing something you can notice, such as playing music. Asked only at freezing time, never stored. */
internal class AppUse(private val context: Context) {
    fun allowed() = context.getSystemService(AppOpsManager::class.java)
        .unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName) == AppOpsManager.MODE_ALLOWED

    fun inUse(darkSince: Long): Set<String> {
        val now = System.currentTimeMillis()
        val log = context.getSystemService(UsageStatsManager::class.java).queryEvents(now - DAY, now) ?: return emptySet()
        val events = ArrayList<UseEvent>()
        val e = UsageEvents.Event()
        while (log.getNextEvent(e)) {
            val use = when (e.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> Use.FRONT
                UsageEvents.Event.ACTIVITY_PAUSED -> Use.LEFT
                UsageEvents.Event.FOREGROUND_SERVICE_START -> Use.BUSY
                UsageEvents.Event.FOREGROUND_SERVICE_STOP -> Use.QUIET
                UsageEvents.Event.DEVICE_STARTUP -> Use.RESTART
                else -> continue
            }
            events += UseEvent(e.packageName.orEmpty(), e.className.orEmpty(), use, e.timeStamp)
        }
        return inUse(events, darkSince)
    }
    companion object {
        private const val DAY = 24 * 60 * 60_000L
        /** Turning the screen off also ends the open screen, so an app left just then still counts. */
        const val GRACE = 3_000L
        fun inUse(events: List<UseEvent>, darkSince: Long): Set<String> {
            val front = HashMap<String, UseEvent>()
            val busy = HashSet<Pair<String, String>>()
            for (e in events.sortedBy { it.at }) when (e.use) {
                Use.FRONT, Use.LEFT -> front[e.pkg] = e
                Use.BUSY -> busy += e.pkg to e.part
                Use.QUIET -> busy -= e.pkg to e.part
                Use.RESTART -> { front.clear(); busy.clear() }
            }
            return front.values.filter { it.use == Use.FRONT || it.at >= darkSince - GRACE }.map { it.pkg }.toSet() + busy.map { it.first }
        }
    }
}
