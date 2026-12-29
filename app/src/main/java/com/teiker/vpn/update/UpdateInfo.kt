package com.teiker.vpn.update

data class UpdateInfo(
    val version: String,
    val tag: String,
    val title: String,
    val notes: String,
    val apkUrl: String,
    val apkSize: Long,
    val releasePageUrl: String,
    val publishedAt: String
)

/** "v1.2.3-beta" -> "1.2.3" */
fun normalizeVersion(raw: String): String =
    raw.trim().removePrefix("v").removePrefix("V").substringBefore('-').substringBefore('+')

/** Сравнивает версии по числовым сегментам: 1.0.10 > 1.0.9. */
fun isVersionNewer(candidate: String, current: String): Boolean {
    val a = parseVersion(candidate)
    val b = parseVersion(current)
    val size = maxOf(a.size, b.size)
    for (i in 0 until size) {
        val x = a.getOrElse(i) { 0 }
        val y = b.getOrElse(i) { 0 }
        if (x != y) return x > y
    }
    return false
}

private fun parseVersion(raw: String): List<Int> =
    normalizeVersion(raw).split('.').map { it.toIntOrNull() ?: 0 }
