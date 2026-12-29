package com.teiker.vpn.traffic

import android.app.AppOpsManager
import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.net.ConnectivityManager
import android.os.Build
import android.os.Process
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap

data class AppInfo(
    val packageName: String,
    val label: String,
    val icon: ImageBitmap?,
    val uid: Int,
    val isSystem: Boolean,
    val rxBytes: Long,
    val txBytes: Long,
    val pinned: Boolean = false
)

/**
 * Список приложений и их трафик за последние 30 дней.
 *
 * Список собирается из трёх источников, чтобы приложения не терялись на разных прошивках:
 *  1) getInstalledApplications — все установленные приложения (при выданном QUERY_ALL_PACKAGES);
 *  2) queryIntentActivities(ACTION_MAIN/CATEGORY_LAUNCHER) — приложения с иконкой в лаунчере
 *     (видны даже без QUERY_ALL_PACKAGES);
 *  3) приложения, которые пользователь добавил вручную («Добавить своё приложение»).
 *
 * Иконки конвертируются в ImageBitmap здесь же (вызывается из IO-диспетчера): Drawable
 * адаптивных и обычных иконок рисуется в битмап 128×128, ошибки не роняют список.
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

    /** Полный список приложений для вкладки «Трафик»: установленные + закреплённые пользователем. */
    fun loadApps(pinned: Set<String> = emptySet()): List<AppInfo> {
        val pm = context.packageManager
        val traffic = trafficByUid()

        val found = LinkedHashMap<String, ApplicationInfo>()

        // 1. Все установленные приложения
        runCatching { pm.getInstalledApplications(0) }.getOrDefault(emptyList()).forEach { ai ->
            found[ai.packageName] = ai
        }

        // 2. Приложения с иконкой в лаунчере
        launcherApplications(pm).forEach { ai ->
            if (!found.containsKey(ai.packageName)) found[ai.packageName] = ai
        }

        // 3. Закреплённые вручную
        val placeholders = ArrayList<AppInfo>()
        pinned.forEach { pkg ->
            if (found.containsKey(pkg)) return@forEach
            val info = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull()
            if (info != null) {
                found[pkg] = info
            } else {
                placeholders.add(
                    AppInfo(pkg, pkg, null, -1, false, 0L, 0L, pinned = true)
                )
            }
        }

        val apps = found.values.asSequence()
            .filter { it.packageName != context.packageName }
            .map { ai ->
                val t = traffic[ai.uid]
                AppInfo(
                    packageName = ai.packageName,
                    label = appLabel(pm, ai),
                    icon = appIcon(pm, ai),
                    uid = ai.uid,
                    isSystem = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
                    rxBytes = t?.first ?: 0L,
                    txBytes = t?.second ?: 0L,
                    pinned = ai.packageName in pinned
                )
            }
            .toList()

        return (placeholders + apps).sortedWith(
            compareByDescending<AppInfo> { it.pinned }
                .thenBy { it.isSystem }
                .thenBy { it.label.lowercase() }
        )
    }

    /** Приложения для диалога «Добавить своё приложение» — то, что видно в лаунчере. */
    fun loadLaunchableApps(): List<AppInfo> {
        val pm = context.packageManager
        val seen = LinkedHashMap<String, ApplicationInfo>()

        launcherApplications(pm).forEach { ai -> seen[ai.packageName] = ai }

        runCatching { pm.getInstalledApplications(0) }.getOrDefault(emptyList()).forEach { ai ->
            val isSystem = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            if (!seen.containsKey(ai.packageName) && !isSystem) seen[ai.packageName] = ai
        }

        return seen.values
            .filter { it.packageName != context.packageName }
            .map { ai ->
                AppInfo(
                    packageName = ai.packageName,
                    label = appLabel(pm, ai),
                    icon = appIcon(pm, ai),
                    uid = ai.uid,
                    isSystem = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
                    rxBytes = 0L,
                    txBytes = 0L
                )
            }
            .sortedBy { it.label.lowercase() }
    }

    private fun launcherApplications(pm: PackageManager): List<ApplicationInfo> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = runCatching { pm.queryIntentActivities(intent, 0) }.getOrDefault(emptyList())
        return resolved.mapNotNull { ri ->
            ri.activityInfo?.applicationInfo?.takeIf { it.packageName != context.packageName }
        }
    }

    private fun appLabel(pm: PackageManager, ai: ApplicationInfo): String =
        runCatching { pm.getApplicationLabel(ai).toString() }.getOrDefault(ai.packageName)

    private fun appIcon(pm: PackageManager, ai: ApplicationInfo): ImageBitmap? =
        runCatching {
            val drawable = pm.getApplicationIcon(ai)
            drawableToBitmap(drawable).asImageBitmap()
        }.getOrNull()

    private fun drawableToBitmap(drawable: Drawable): Bitmap {
        val size = 128
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, size, size)
        drawable.draw(canvas)
        return bitmap
    }

    private fun trafficByUid(): Map<Int, Pair<Long, Long>> {
        if (!hasUsageAccess()) return emptyMap()
        val nsm = context.getSystemService(Context.NETWORK_STATS_SERVICE) as? NetworkStatsManager
            ?: return emptyMap()

        val end = System.currentTimeMillis()
        val start = end - 30L * 24 * 60 * 60 * 1000
        val result = HashMap<Int, Pair<Long, Long>>()

        @Suppress("DEPRECATION")
        val types = listOf(ConnectivityManager.TYPE_WIFI, ConnectivityManager.TYPE_MOBILE)
        for (type in types) {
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
