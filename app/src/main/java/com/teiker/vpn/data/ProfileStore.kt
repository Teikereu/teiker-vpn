package com.teiker.vpn.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Локальное хранилище: ключи, выбранный ключ, режим маршрутизации и список выбранных приложений.
 * Состояние отдаётся через StateFlow, чтобы UI и VpnService видели изменения сразу.
 */
class ProfileStore private constructor(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _profiles = MutableStateFlow(readProfiles())
    val profiles: StateFlow<List<VpnProfile>> = _profiles

    private val _selectedProfileId = MutableStateFlow(prefs.getString(KEY_SELECTED_PROFILE, null))
    val selectedProfileId: StateFlow<String?> = _selectedProfileId

    private val _routingMode = MutableStateFlow(
        runCatching {
            RoutingMode.valueOf(prefs.getString(KEY_ROUTING_MODE, RoutingMode.ALL.name) ?: RoutingMode.ALL.name)
        }.getOrDefault(RoutingMode.ALL)
    )
    val routingMode: StateFlow<RoutingMode> = _routingMode

    private val _selectedPackages = MutableStateFlow(
        prefs.getStringSet(KEY_SELECTED_PACKAGES, emptySet())?.toSet() ?: emptySet()
    )
    val selectedPackages: StateFlow<Set<String>> = _selectedPackages

    /** Приложения, которые пользователь добавил вручную на вкладке «Трафик» (в т.ч. не попавшие в общий список). */
    private val _pinnedPackages = MutableStateFlow(
        prefs.getStringSet(KEY_PINNED_PACKAGES, emptySet())?.toSet() ?: emptySet()
    )
    val pinnedPackages: StateFlow<Set<String>> = _pinnedPackages

    // ---------- Профили ----------

    /** Добавляет профили, пропуская дубликаты по исходному ключу. Возвращает только реально добавленные. */
    fun addProfiles(incoming: List<VpnProfile>): List<VpnProfile> {
        val current = _profiles.value
        val existingUris = current.map { it.uri }.toSet()
        val added = incoming.filter { it.uri !in existingUris }.distinctBy { it.uri }
        if (added.isEmpty()) return emptyList()

        val updated = current + added
        _profiles.value = updated
        persistProfiles(updated)

        if (_selectedProfileId.value == null || updated.none { it.id == _selectedProfileId.value }) {
            selectProfile(added.first().id)
        }
        return added
    }

    /**
     * Обновляет профили из свежей подписки: совпадающие серверы (протокол + хост + порт + секрет)
     * заменяются свежими данными с сохранением id и выбранного ключа, новые — добавляются.
     * Возвращает количество обработанных профилей.
     */
    fun mergeProfiles(incoming: List<VpnProfile>): Int {
        if (incoming.isEmpty()) return 0
        val current = _profiles.value.toMutableList()
        incoming.forEach { fresh ->
            val idx = current.indexOfFirst { sameEndpoint(it, fresh) }
            if (idx >= 0) {
                current[idx] = fresh.copy(
                    id = current[idx].id,
                    name = current[idx].name.ifBlank { fresh.name }
                )
            } else {
                current.add(fresh)
            }
        }
        val merged = LinkedHashMap<String, VpnProfile>()
        current.forEach { merged[it.id] = it }
        val list = merged.values.toList()
        _profiles.value = list
        persistProfiles(list)
        if (_selectedProfileId.value == null || list.none { it.id == _selectedProfileId.value }) {
            selectProfile(list.firstOrNull()?.id)
        }
        return incoming.size
    }

    private fun sameEndpoint(a: VpnProfile, b: VpnProfile): Boolean =
        a.protocol == b.protocol && a.host == b.host && a.port == b.port && a.secret == b.secret

    fun removeProfile(id: String) {
        val updated = _profiles.value.filterNot { it.id == id }
        _profiles.value = updated
        persistProfiles(updated)
        if (_selectedProfileId.value == id) {
            selectProfile(updated.firstOrNull()?.id)
        }
    }

    fun selectProfile(id: String?) {
        _selectedProfileId.value = id
        prefs.edit().putString(KEY_SELECTED_PROFILE, id).apply()
    }

    fun activeProfile(): VpnProfile? {
        val list = _profiles.value
        return list.firstOrNull { it.id == _selectedProfileId.value } ?: list.firstOrNull()
    }

    // ---------- Маршрутизация ----------

    fun setRoutingMode(mode: RoutingMode) {
        _routingMode.value = mode
        prefs.edit().putString(KEY_ROUTING_MODE, mode.name).apply()
    }

    fun togglePackage(packageName: String) {
        val next = _selectedPackages.value.toMutableSet()
        if (!next.add(packageName)) next.remove(packageName)
        _selectedPackages.value = next
        prefs.edit().putStringSet(KEY_SELECTED_PACKAGES, next).apply()
    }

    fun clearPackages() {
        _selectedPackages.value = emptySet()
        prefs.edit().putStringSet(KEY_SELECTED_PACKAGES, emptySet()).apply()
    }

    fun pinPackage(packageName: String) {
        val next = _pinnedPackages.value + packageName
        _pinnedPackages.value = next
        prefs.edit().putStringSet(KEY_PINNED_PACKAGES, next).apply()
    }

    fun unpinPackage(packageName: String) {
        val next = _pinnedPackages.value - packageName
        _pinnedPackages.value = next
        prefs.edit().putStringSet(KEY_PINNED_PACKAGES, next).apply()
    }

    // ---------- Сериализация ----------

    private fun readProfiles(): List<VpnProfile> {
        val raw = prefs.getString(KEY_PROFILES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i -> profileFromJson(arr.optJSONObject(i)) }
        }.getOrDefault(emptyList())
    }

    private fun persistProfiles(list: List<VpnProfile>) {
        val arr = JSONArray()
        list.forEach { arr.put(profileToJson(it)) }
        prefs.edit().putString(KEY_PROFILES, arr.toString()).apply()
    }

    private fun profileToJson(p: VpnProfile): JSONObject = JSONObject().apply {
        put("id", p.id)
        put("name", p.name)
        put("protocol", p.protocol.name)
        put("uri", p.uri)
        put("host", p.host)
        put("port", p.port)
        put("transport", p.transport)
        put("security", p.security)
        put("sni", p.sni)
        put("secret", p.secret)
        val paramsJson = JSONObject()
        p.params.forEach { (k, v) -> paramsJson.put(k, v) }
        put("params", paramsJson)
    }

    private fun profileFromJson(o: JSONObject?): VpnProfile? {
        if (o == null) return null
        val params = HashMap<String, String>()
        o.optJSONObject("params")?.let { pj ->
            val keys = pj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                params[k] = pj.optString(k)
            }
        }
        return VpnProfile(
            id = o.optString("id"),
            name = o.optString("name"),
            protocol = runCatching { Protocol.valueOf(o.optString("protocol")) }.getOrDefault(Protocol.UNKNOWN),
            uri = o.optString("uri"),
            host = o.optString("host"),
            port = o.optInt("port"),
            transport = o.optString("transport", "tcp"),
            security = o.optString("security", "none"),
            sni = o.optString("sni"),
            secret = o.optString("secret"),
            params = params
        )
    }

    companion object {
        private const val PREFS_NAME = "teiker_store"
        private const val KEY_PROFILES = "profiles"
        private const val KEY_SELECTED_PROFILE = "selected_profile"
        private const val KEY_ROUTING_MODE = "routing_mode"
        private const val KEY_SELECTED_PACKAGES = "selected_packages"
        private const val KEY_PINNED_PACKAGES = "pinned_packages"

        @Volatile
        private var instance: ProfileStore? = null

        fun init(context: Context) {
            get(context)
        }

        fun get(context: Context): ProfileStore =
            instance ?: synchronized(this) {
                instance ?: ProfileStore(context.applicationContext).also { instance = it }
            }
    }
}
