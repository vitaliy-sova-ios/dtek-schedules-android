package com.example.dtek.data

import java.util.UUID

data class AddressOption(val id: Int, val value: String)

data class SavedAddress(
    val city: AddressOption,
    val street: AddressOption,
    val house: AddressOption,
    val group: String? = null,
    val localId: String? = UUID.randomUUID().toString(),
) {
    val id: String get() = localId ?: "${city.id}/${street.id}/${house.id}"
    val streetAddress: String get() = "${street.value}, ${house.value}"
}

sealed interface ScheduleTarget {
    val key: String

    data class Address(val address: SavedAddress) : ScheduleTarget {
        override val key: String get() = "address:${address.id}"
    }

    data class Group(val id: String) : ScheduleTarget {
        override val key: String get() = "group:$id"
    }
}

fun groupNumber(id: String): String = id.removePrefix("GPV")

sealed interface AddressSearch {
    data object Cities : AddressSearch
    data class Streets(val cityId: Int) : AddressSearch
    data class Houses(val cityId: Int, val streetId: Int) : AddressSearch
}

enum class Hour(val wireValue: String, val firstOff: Boolean, val secondOff: Boolean) {
    FIRST("first", true, false),
    NO("no", true, true),
    SECOND("second", false, true),
    YES("yes", false, false);

    companion object {
        fun fromWire(value: String): Hour? = entries.find { it.wireValue == value }
    }
}

data class Schedule(val today: List<Hour>, val tomorrow: List<Hour>)

data class PowerInterval(val start: Int, val end: Int, val isOff: Boolean) {
    companion object {
        fun from(hours: List<Hour>): List<PowerInterval> {
            val slots = hours.flatMap { listOf(it.firstOff, it.secondOff) }
            var isOff = slots.firstOrNull() ?: return emptyList()
            var start = 0
            return buildList {
                for (index in 1 until slots.size) {
                    if (slots[index] != isOff) {
                        add(PowerInterval(start, index * 30, isOff))
                        start = index * 30
                        isOff = slots[index]
                    }
                }
                add(PowerInterval(start, slots.size * 30, isOff))
            }
        }
    }
}
