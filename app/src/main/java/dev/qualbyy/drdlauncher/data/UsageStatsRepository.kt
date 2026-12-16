package dev.qualbyy.drdlauncher.data

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.Process
import dev.qualbyy.drdlauncher.ui.L10n
import java.util.Calendar
import java.util.Locale

data class AppUsageItem(
    val packageName: String,
    val label: String,
    val durationMs: Long
)

data class DayUsageSummary(
    val dayOfWeekShort: String,
    val totalMs: Long,
    val isToday: Boolean
)

data class ScreenTimeSnapshot(
    val totalTodayMs: Long,
    val topApps: List<AppUsageItem>,
    val last7Days: List<DayUsageSummary>,
    val computedAtMs: Long
)

/**
 * Queries Android UsageStatsManager via UsageEvents for accurate midnight-bounded screen time.
 * Excludes Apertura itself and caches snapshots for 60s.
 */
class UsageStatsRepository(context: Context) {
    private val appContext = context.applicationContext

    @Volatile
    private var cached: ScreenTimeSnapshot? = null

    fun hasUsageAccess(): Boolean {
        val appOps = appContext.getSystemService(AppOpsManager::class.java) ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                appContext.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                appContext.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun invalidate() {
        cached = null
    }

    fun loadSnapshot(force: Boolean = false): ScreenTimeSnapshot? {
        if (!hasUsageAccess()) return null
        val now = System.currentTimeMillis()
        val prev = cached
        if (!force && prev != null && now - prev.computedAtMs < 60_000L) {
            return prev
        }
        val usm = appContext.getSystemService(UsageStatsManager::class.java) ?: return null
        val selfPkg = appContext.packageName
        val pm = appContext.packageManager

        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val todayStart = cal.timeInMillis
        val weekStart = todayStart - 6L * DAY_MS

        val dayBuckets = LongArray(7)
        val todayPerPkg = HashMap<String, Long>()
        val openStartByPkg = HashMap<String, Long>()

        fun addInterval(pkg: String, startMs: Long, endMs: Long) {
            if (pkg == selfPkg || pkg == "com.android.systemui") return
            val clampedStart = startMs.coerceAtLeast(weekStart)
            val clampedEnd = endMs.coerceAtMost(now)
            val dur = clampedEnd - clampedStart
            if (dur <= 0L || dur > 12L * 60L * 60L * 1000L) return

            var cursor = clampedStart
            while (cursor < clampedEnd) {
                val dayIdx = ((cursor - weekStart) / DAY_MS).toInt().coerceIn(0, 6)
                val dayEnd = weekStart + (dayIdx + 1) * DAY_MS
                val segEnd = minOf(clampedEnd, dayEnd)
                val segDur = (segEnd - cursor).coerceAtLeast(0L)
                dayBuckets[dayIdx] += segDur
                if (dayIdx == 6) {
                    todayPerPkg[pkg] = (todayPerPkg[pkg] ?: 0L) + segDur
                }
                cursor = segEnd
            }
        }

        runCatching {
            val events = usm.queryEvents(weekStart, now)
            val ev = UsageEvents.Event()
            while (events.hasNextEvent()) {
                events.getNextEvent(ev)
                val pkg = ev.packageName ?: continue
                when (ev.eventType) {
                    UsageEvents.Event.ACTIVITY_RESUMED -> {
                        openStartByPkg[pkg] = ev.timeStamp
                    }
                    UsageEvents.Event.ACTIVITY_PAUSED,
                    UsageEvents.Event.ACTIVITY_STOPPED -> {
                        val started = openStartByPkg.remove(pkg)
                        if (started != null) {
                            addInterval(pkg, started, ev.timeStamp)
                        }
                    }
                }
            }
            // Close any still-resumed session up to now
            openStartByPkg.forEach { (pkg, started) ->
                if (now - started < 2L * 60L * 60L * 1000L) {
                    addInterval(pkg, started, now)
                }
            }
        }

        val topApps = todayPerPkg.entries
            .filter { it.value >= 60_000L }
            .sortedByDescending { it.value }
            .take(10)
            .map { (pkg, ms) ->
                val lbl = runCatching {
                    pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
                }.getOrElse { pkg.substringAfterLast('.') }
                AppUsageItem(pkg, lbl, ms)
            }

        val loc = L10n.locale()
        val days = List(7) { i ->
            val dCal = Calendar.getInstance().apply { timeInMillis = weekStart + i * DAY_MS }
            val shortName = dCal.getDisplayName(Calendar.DAY_OF_WEEK, Calendar.SHORT, loc)
                ?.take(2)
                ?.uppercase(loc)
                ?: ""
            DayUsageSummary(
                dayOfWeekShort = shortName,
                totalMs = dayBuckets[i],
                isToday = i == 6
            )
        }

        val snap = ScreenTimeSnapshot(
            totalTodayMs = dayBuckets[6],
            topApps = topApps,
            last7Days = days,
            computedAtMs = now
        )
        cached = snap
        return snap
    }

    companion object {
        private const val DAY_MS = 24L * 60L * 60L * 1000L

        fun formatDuration(ms: Long): String {
            val totalMin = (ms / 60_000L).coerceAtLeast(0L)
            val h = totalMin / 60L
            val m = totalMin % 60L
            val hUnit = L10n.t("ч", "h", "h", "Std", "h", "时")
            val mUnit = L10n.t("м", "m", "m", "m", "m", "分")
            return when {
                h > 0L && m > 0L -> "$h$hUnit $m$mUnit"
                h > 0L -> "$h$hUnit"
                else -> "$m$mUnit"
            }
        }
    }
}
