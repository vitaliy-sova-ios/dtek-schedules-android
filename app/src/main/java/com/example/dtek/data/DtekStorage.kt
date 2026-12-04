package com.example.dtek.data

import android.content.Context
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

class DtekStorage(context: Context) {
    private val preferences = context.getSharedPreferences("dtek", Context.MODE_PRIVATE)

    var selectedGroup: String?
        get() = preferences.getString("dtek_group", null)
        set(value) {
            preferences.edit { putString("dtek_group", value) }
        }

    var notificationPermissionRequested: Boolean
        get() = preferences.getBoolean("notification_permission_requested", false)
        set(value) {
            preferences.edit { putBoolean("notification_permission_requested", value) }
        }

    val addresses: List<SavedAddress>
        get() = decodeOrNull {
            val array = JSONArray(preferences.getString("dtek_addresses", "[]"))
            List(array.length()) { index -> array.getJSONObject(index).savedAddress() }
        }.orEmpty()

    fun initialTarget(): ScheduleTarget? {
        val saved = addresses
        if (saved.isEmpty()) return selectedGroup?.let { ScheduleTarget.Group(it) }
        return saved.singleOrNull()?.let { ScheduleTarget.Address(it) }
    }

    fun trackedGroups(): Set<String> = buildSet {
        for (address in addresses) address.group?.let(::add)
        selectedGroup?.let(::add)
    }

    fun add(address: SavedAddress): SavedAddress = synchronized(lock) {
        val saved = addresses
        val existing = saved.firstOrNull {
            it.city == address.city && it.street == address.street && it.house == address.house
        }
        if (existing != null) return@synchronized existing
        storeAddresses(saved + address)
        address
    }

    fun remove(id: String) = synchronized(lock) {
        storeAddresses(addresses.filterNot { it.id == id })
    }

    fun update(address: SavedAddress) = synchronized(lock) {
        val saved = addresses
        val existing = saved.firstOrNull { it.id == address.id }
        if (existing != null && existing != address) {
            storeAddresses(saved.map { if (it.id == address.id) address else it })
        }
    }

    fun storeSchedule(group: String, schedule: Schedule) {
        preferences.edit { putString(cacheKey(group), schedule.toJson().toString()) }
    }

    fun compareAndStore(schedules: Map<String, Schedule>): Boolean = synchronized(lock) {
        val edit = preferences.edit()
        var changed = false
        for (group in trackedGroups()) {
            val schedule = schedules[group] ?: continue
            val key = cacheKey(group)
            val old = preferences.getString(key, null)?.let { json ->
                decodeOrNull { JSONObject(json).schedule() }
            }
            if (old != null && old != schedule) changed = true
            edit.putString(key, schedule.toJson().toString())
        }
        edit.apply()
        changed
    }

    private fun storeAddresses(addresses: List<SavedAddress>) {
        val json = JSONArray(addresses.map { it.toJson() })
        preferences.edit { putString("dtek_addresses", json.toString()) }
    }

    private fun cacheKey(group: String) = "dtek_cache.$group"

    private companion object {
        val lock = Any()
    }
}

private inline fun <T> decodeOrNull(decode: () -> T): T? = try {
    decode()
} catch (_: JSONException) {
    null
}

private fun JSONObject.savedAddress() = SavedAddress(
    city = getJSONObject("city").addressOption(),
    street = getJSONObject("street").addressOption(),
    house = getJSONObject("house").addressOption(),
    group = if (isNull("group")) null else getString("group"),
    localId = if (isNull("localId")) null else getString("localId"),
)

private fun SavedAddress.toJson() = JSONObject()
    .put("city", city.toJson())
    .put("street", street.toJson())
    .put("house", house.toJson())
    .put("group", group)
    .put("localId", localId)

private fun AddressOption.toJson() = JSONObject().put("id", id).put("value", value)

private fun Schedule.toJson() = JSONObject()
    .put("today", JSONArray(today.map(Hour::wireValue)))
    .put("tomorrow", JSONArray(tomorrow.map(Hour::wireValue)))

private fun JSONObject.schedule() = Schedule(
    getJSONArray("today").hours(),
    getJSONArray("tomorrow").hours(),
)

private fun JSONArray.hours(): List<Hour> = List(length()) { index ->
    Hour.fromWire(getString(index)) ?: throw JSONException("Invalid hour")
}
