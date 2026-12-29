package com.teiker.vpn.traffic

import android.app.AppOpsManager
import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.ConnectivityManager
import android.os.Build
import android.os.Process

data class AppInfo(
    val packageName: String,
    val label: String,
    val icon: Drawable?,
    val uid: Int,
    val isSystem: Boolean,
    val rxBytes: Long,
    val txBytes: Long
)

/**
 * Список установленных приложений и их трафик за последние 30 дней.
 * Трафик берётся через NetworkStatsManager — требует разрешения «Статистика использования»
 * (выдаётся пользователем вручную в настройках). Без него ссылка на статистику просто есть,
 * а цифры покажутся нулями.
 */
class AppTrafficRepository(private val context: Context) {

    fun hasUsageAccess(): Boolean = runCatching {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        }
        mode == AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)

    fun loadApps(): List<AppInfo> {
        val pm = context.packageManager
        val traffic = trafficByUid()
        val installed = runCatching { pm.getInstalledApplications(PackageManager.GET_META_DATA) }
            .getOrDefault(emptyList())

        return installed
            .asSequence()
            .filter { it.packageName != context.packageName }
            .map { ai ->
                val t = traffic[ai.uid]
                AppInfo(
                    packageName = ai.packageName,
                    label = runCatching { pm.getApplicationLabel(ai).toString() }.getOrDefault(ai.packageName),
                    icon = runCatching { pm.getApplicationIcon(ai) }.getOrNull(),
                    uid = ai.uid,
                    isSystem = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
                    rxBytes = t?.first ?: 0L,
                    txBytes = t?.second ?: 0L
                )
            }
            .sortedWith(compareBy<AppInfo> { it.isSystem }.thenBy { it.label.lowercase() })
            .toList()
    }

    private fun trafficByUid(): Map<Int, Pair<Long, Long>> {
        if (!hasUsageAccess()) return emptyMap()
        val nsm = context.getSystemService(Context.NETWORK_STATS_SERVICE) as? NetworkStatsManager
            ?: return emptyMap()

        val end = System.currentTimeMillis()
        val start = end - 30L * 24 * 60 * 60 * 1000
        val result = HashMap<Int, Pair<Long, Long>>()

        for (type in listOf(ConnectivityManager.TYPE_WIFI, ConnectivityManager.TYPE_MOBILE)) {
            runCatching {
                val stats = nsm.querySummary(type, null, start, end)
                val bucket = NetworkStats.Bucket()
                while (stats.hasNextBucket()) {
                    stats.getNextBucket(bucket)
                    val prev = result[bucket.uid] ?: (0L to 0L)
                    result[bucket.uid] = (prev.first + bucket.rxBytes) to (prev.second + bucket.txBytes)
                }
                stats.close()
            }
        }
        return result
    }
}
