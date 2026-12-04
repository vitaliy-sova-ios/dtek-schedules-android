package com.example.dtek.data

import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DtekDataTest {
    @Test
    fun readsEmbeddedScheduleAcrossKyivDaylightSavingChange() {
        val today = Instant.parse("2026-03-28T22:00:00Z").epochSecond
        val tomorrow = Instant.parse("2026-03-29T21:00:00Z").epochSecond
        val fullDay = (1..24).joinToString(",") { """"$it":"yes"""" }
        val html = """
            <script>DisconSchedule.fact = {"data": "invalid"};</script>
            <script type="text/javascript">
                DisconSchedule . fact = {
                    "description": "A quoted } and an escaped \"",
                    "data": {
                        "$today": {"GPV1.1": {"1": "first"}},
                        "$tomorrow": {"GPV2.1": {$fullDay}}
                    }
                };
            </script>
        """.trimIndent()
        val data = ScheduleSource.pageData(html)
        val schedules = ScheduleSource.schedules(data, Instant.parse("2026-03-29T00:00:00Z"))

        assertEquals(mapOf("GPV2.1" to Schedule(emptyList(), List(24) { Hour.YES })), schedules)
    }

    @Test
    fun acceptsAllAddressGroupFormats() {
        assertEquals("GPV2.0", OutageDirectory.decodeGroup(2))
        assertEquals("GPV2.1", OutageDirectory.decodeGroup("2.1"))
        assertEquals("GPV2.1", OutageDirectory.decodeGroup(JSONObject("""{"group":2,"subgroup":1}""")))
        assertNull(OutageDirectory.decodeGroup(JSONObject.NULL))
        assertNull(OutageDirectory.decodeGroup("2.1.4"))
    }

    @Test
    fun restoresSavedAddressAfterDirectoryIdsChange() = runBlocking {
        val testContext = InstrumentationRegistry.getInstrumentation().context
        val prefix = "address-repair-${UUID.randomUUID()}"
        val context = object : ContextWrapper(testContext) {
            override fun getSharedPreferences(name: String, mode: Int) =
                super.getSharedPreferences("$prefix-$name", mode)
        }
        val preferences = context.getSharedPreferences("dtek", Context.MODE_PRIVATE)
        preferences.edit().putString("dtek_addresses", """
            [{
                "city":{"id":6,"value":"м. Дніпро"},
                "street":{"id":1576,"value":"просп. Дмитра Яворницького"},
                "house":{"id":86235,"value":"41"}
            }]
        """.trimIndent()).apply()
        try {
            val storage = DtekStorage(context)
            val saved = (storage.initialTarget() as ScheduleTarget.Address).address
            assertEquals("6/1576/86235", saved.id)

            var exactHouseAvailable = true
            val directory = OutageDirectory { url ->
                val uri = Uri.parse(url)
                when (uri.lastPathSegment) {
                    "cities" -> {
                        assertEquals(saved.city.value, uri.getQueryParameter("query"))
                        """[{"id":6,"value":"м. Дніпро"}]"""
                    }
                    "streets" -> {
                        assertEquals("6", uri.getQueryParameter("cityId"))
                        assertEquals(saved.street.value, uri.getQueryParameter("query"))
                        """[{"id":1576,"value":"вул. Дмитра Яворницького"},{"id":1595,"value":"просп. Дмитра Яворницького"}]"""
                    }
                    "houses" -> {
                        assertEquals("1595", uri.getQueryParameter("streetId"))
                        assertEquals("41", uri.getQueryParameter("query"))
                        if (exactHouseAvailable) """[{"id":90750,"value":"41"}]"""
                        else """[{"id":90755,"value":"41А"}]"""
                    }
                    "group" -> {
                        check(exactHouseAvailable)
                        assertEquals("1595", uri.getQueryParameter("streetId"))
                        assertEquals("90750", uri.getQueryParameter("houseId"))
                        """{"group":17,"subgroup":1}"""
                    }
                    else -> error("Unexpected endpoint ${uri.path}")
                }
            }
            val repaired = checkNotNull(directory.resolve(saved))
            storage.update(repaired)

            assertEquals(saved.id, repaired.id)
            assertEquals("GPV17.1", repaired.group)
            assertEquals(listOf(repaired), DtekStorage(context).addresses)
            assertEquals(repaired, storage.add(SavedAddress(repaired.city, repaired.street, repaired.house)))

            exactHouseAvailable = false
            assertNull(directory.resolve(repaired))
            assertEquals(setOf("GPV17.1"), storage.trackedGroups())
        } finally {
            testContext.deleteSharedPreferences("$prefix-dtek")
        }
    }
}
