package com.example.dtek.data

import androidx.core.net.toUri
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener

private class HttpError(val status: Int) : IOException("HTTP $status")

private suspend fun download(url: String): String = withContext(Dispatchers.IO) {
    val connection = URL(url).openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 12_000
        connection.readTimeout = 12_000
        val status = connection.responseCode
        if (status !in 200..299) throw HttpError(status)
        connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    } finally {
        connection.disconnect()
    }
}

class OutageDirectory(private val load: suspend (String) -> String = ::download) {
    suspend fun suggestions(search: AddressSearch, query: String): List<AddressOption> {
        val params = mutableListOf("query" to query)
        val endpoint = when (search) {
            AddressSearch.Cities -> "cities"
            is AddressSearch.Streets -> {
                params += "cityId" to search.cityId.toString()
                "streets"
            }
            is AddressSearch.Houses -> {
                params += "cityId" to search.cityId.toString()
                params += "streetId" to search.streetId.toString()
                "houses"
            }
        }

        val values = JSONArray(request("addresses/v2/$endpoint", params))
        return List(values.length()) { index -> values.getJSONObject(index).addressOption() }
    }

    suspend fun resolve(address: SavedAddress): SavedAddress? {
        val city = match(address.city, AddressSearch.Cities) ?: return null
        val street = match(address.street, AddressSearch.Streets(city.id)) ?: return null
        val house = match(address.house, AddressSearch.Houses(city.id, street.id)) ?: return null
        val group = group(city.id, street.id, house.id) ?: return null
        return SavedAddress(city, street, house, group, localId = address.id)
    }

    private suspend fun match(saved: AddressOption, search: AddressSearch): AddressOption? {
        val matches = suggestions(search, saved.value).filter {
            it.value.equals(saved.value, ignoreCase = true)
        }
        return matches.singleOrNull() ?: matches.firstOrNull { it.id == saved.id }
    }

    private suspend fun group(cityId: Int, streetId: Int, houseId: Int): String? {
        val json = try {
            request(
                "addresses/v2/group",
                listOf(
                    "cityId" to cityId.toString(),
                    "streetId" to streetId.toString(),
                    "houseId" to houseId.toString(),
                ),
            )
        } catch (error: HttpError) {
            if (error.status == 404) return null
            throw error
        }
        if (json.isBlank()) return null
        return decodeGroup(JSONTokener(json).nextValue())
    }

    suspend fun groups(): List<String> {
        val catalog = JSONObject(request("probable-outages"))
        val groups = catalog.optJSONObject(REGION)
            ?.getJSONObject("dsos")
            ?.optJSONObject(OPERATOR)
            ?.getJSONObject("groups")
        return groups?.keys()?.asSequence()?.map { "GPV$it" }?.toList().orEmpty()
    }

    private suspend fun request(
        endpoint: String,
        params: List<Pair<String, String>> = emptyList(),
    ): String {
        val uri = "$BASE_URL/$endpoint".toUri().buildUpon()
            .appendQueryParameter("regionId", REGION)
            .appendQueryParameter("dsoId", OPERATOR)
        for ((name, value) in params) uri.appendQueryParameter(name, value)
        return load(uri.build().toString())
    }

    companion object {
        private const val BASE_URL = "https://app.yasno.ua/api/blackout-service/public/shutdowns"
        private const val REGION = "3"
        private const val OPERATOR = "301"

        internal fun decodeGroup(value: Any): String? {
            val parts = when (value) {
                JSONObject.NULL -> return null
                is Number -> integer(value) to 0
                is String -> {
                    val tokens = value.split('.')
                    if (tokens.size > 2) return null
                    tokens[0].toIntOrNull() to
                        (if (tokens.size == 2) tokens[1].toIntOrNull() else 0)
                }
                is JSONObject -> {
                    val group = if (value.isNull("group")) null else integer(value.get("group"))
                    val subgroup = if (value.isNull("subgroup")) 0 else integer(value.get("subgroup"))
                    group to subgroup
                }
                else -> throw JSONException("Invalid address group")
            }
            val (group, subgroup) = parts
            return if (group != null && group > 0 && subgroup != null && subgroup >= 0) {
                "GPV$group.$subgroup"
            } else {
                null
            }
        }

        private fun integer(value: Any): Int {
            if (value is Number && value.toDouble() == value.toInt().toDouble()) {
                return value.toInt()
            }
            throw JSONException("Invalid group number")
        }
    }
}

class ScheduleSource {
    suspend fun fetch(): Map<String, Schedule> = withContext(Dispatchers.Default) {
        val data = try {
            pageData(download(SOURCE))
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            val snapshot = JSONObject(download(MIRROR))
            if (!snapshot.getJSONObject("lastUpdateStatus").getBoolean("ok")) {
                throw IOException("DTEK mirror is unavailable", error)
            }
            readData(snapshot.getJSONObject("fact"))
        }
        schedules(data, Instant.now())
    }

    companion object {
        private const val SOURCE = "https://www.dtek-dnem.com.ua/ua/shutdowns"
        private const val MIRROR =
            "https://raw.githubusercontent.com/Baskerville42/outage-data-ua/main/data/dnipro.json"
        private val kyiv = ZoneId.getAvailableZoneIds()
            .let { ZoneId.of(if ("Europe/Kyiv" in it) "Europe/Kyiv" else "Europe/Kiev") }
        private val scriptTag = Regex(
            """<script\b[^>]*>(.*?)</script\s*>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
        )
        private val assignment = Regex("""\bDisconSchedule\s*\.\s*fact\s*=\s*(?=\{)""")

        internal fun pageData(html: String): JSONObject {
            for (script in scriptTag.findAll(html)) {
                val content = script.groupValues[1]
                for (match in assignment.findAll(content)) {
                    val json = extractObject(content, match.range.last + 1) ?: continue
                    try {
                        return readData(JSONObject(json))
                    } catch (_: JSONException) {
                        // The page may contain another assignment with the complete data.
                    }
                }
            }
            throw JSONException("DTEK schedule data is missing")
        }

        private fun extractObject(source: String, start: Int): String? {
            var depth = 0
            var inString = false
            var escaped = false
            for (index in start until source.length) {
                val char = source[index]
                if (inString) {
                    when {
                        escaped -> escaped = false
                        char == '\\' -> escaped = true
                        char == '"' -> inString = false
                    }
                } else {
                    when (char) {
                        '"' -> inString = true
                        '{' -> depth++
                        '}' -> {
                            depth--
                            if (depth == 0) return source.substring(start, index + 1)
                        }
                    }
                }
            }
            return null
        }

        private fun readData(model: JSONObject): JSONObject = when (val data = model.get("data")) {
            is JSONObject -> data.apply {
                for (day in keys()) {
                    val groups = getJSONObject(day)
                    for (group in groups.keys()) {
                        val slots = groups.getJSONObject(group)
                        for (slot in slots.keys()) {
                            if (slots.get(slot) !is String) throw JSONException("Invalid schedule slot")
                        }
                    }
                }
            }
            is JSONArray -> if (data.length() == 0) JSONObject() else throw JSONException("Invalid data")
            else -> throw JSONException("Invalid data")
        }

        internal fun schedules(data: JSONObject, now: Instant): Map<String, Schedule> {
            val date = now.atZone(kyiv).toLocalDate()
            val today = data.optJSONObject(date.atStartOfDay(kyiv).toEpochSecond().toString()).hoursByGroup()
            val tomorrow = data.optJSONObject(
                date.plusDays(1).atStartOfDay(kyiv).toEpochSecond().toString(),
            ).hoursByGroup()
            return (today.keys + tomorrow.keys).associateWith { group ->
                Schedule(today[group].orEmpty(), tomorrow[group].orEmpty())
            }
        }

        private fun JSONObject?.hoursByGroup(): Map<String, List<Hour>> {
            if (this == null) return emptyMap()
            return buildMap {
                for (group in keys()) {
                    val slots = optJSONObject(group) ?: continue
                    val hours = (1..24).mapNotNull { Hour.fromWire(slots.optString(it.toString())) }
                    if (hours.size == 24) put(group, hours)
                }
            }
        }
    }
}

internal fun JSONObject.addressOption() = AddressOption(getInt("id"), getString("value"))
