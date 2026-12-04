package com.example.dtek.ui

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.dtek.R
import com.example.dtek.data.DtekStorage
import com.example.dtek.data.OutageDirectory
import com.example.dtek.data.PowerInterval
import com.example.dtek.data.Schedule
import com.example.dtek.data.ScheduleSource
import com.example.dtek.data.ScheduleTarget
import com.example.dtek.data.groupNumber
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive

private sealed interface ScheduleState {
    data object Loading : ScheduleState
    data object Unavailable : ScheduleState
    data class Loaded(
        val group: String,
        val schedule: Schedule?,
        val groupConfirmed: Boolean,
    ) : ScheduleState
    data class Failed(val message: String) : ScheduleState
}

private enum class Day(val label: String) { TODAY("Сьогодні"), TOMORROW("Завтра") }

@Composable
internal fun ScheduleScreen(
    target: ScheduleTarget,
    storage: DtekStorage,
    directory: OutageDirectory,
    source: ScheduleSource,
    onBack: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var day by rememberSaveable { mutableStateOf(Day.TODAY) }
    var attempt by remember { mutableIntStateOf(0) }
    var state by remember { mutableStateOf<ScheduleState>(ScheduleState.Loading) }

    LaunchedEffect(target.key, attempt) {
        state = ScheduleState.Loading
        val (group, groupConfirmed) = when (target) {
            is ScheduleTarget.Group -> target.id to true
            is ScheduleTarget.Address -> {
                val address = storage.addresses.firstOrNull { it.id == target.address.id } ?: target.address
                val resolved = try {
                    directory.resolve(address)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    Log.w("DTEK", "Address group lookup failed", error)
                    if (address.group == null) {
                        state = ScheduleState.Failed("Не вдалося визначити чергу за адресою.")
                        return@LaunchedEffect
                    }
                    null
                }
                ensureActive()
                if (resolved != null && resolved.group != null) {
                    storage.update(resolved)
                    resolved.group to true
                } else {
                    val savedGroup = address.group
                    if (savedGroup == null) {
                        state = ScheduleState.Unavailable
                        return@LaunchedEffect
                    }
                    savedGroup to false
                }
            }
        }
        try {
            val schedule = source.fetch()[group]
            ensureActive()
            if (schedule != null) storage.storeSchedule(group, schedule)
            state = ScheduleState.Loaded(group, schedule, groupConfirmed)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.w("DTEK", "Schedule download failed", error)
            state = ScheduleState.Failed("Не вдалося завантажити графік відключень.")
        }
    }

    Column(Modifier.fillMaxSize()) {
        NavigationBar(
            "Графік",
            start = { ToolbarButton("Відключення", onBack, icon = R.drawable.ic_back) },
            end = {
                ToolbarButton(
                    "Оновити графік",
                    onClick = { attempt++ },
                    icon = R.drawable.ic_refresh,
                    iconOnly = true,
                    enabled = state != ScheduleState.Loading,
                )
            },
        )
        GroupedList {
            item {
                GroupCard {
                    when (target) {
                        is ScheduleTarget.Group -> LineRow(
                            "Черга ${groupNumber(target.id)}",
                            modifier = Modifier.padding(vertical = 5.dp),
                            subtitles = listOf("ДТЕК Дніпровські електромережі"),
                            icon = R.drawable.ic_bolt_circle, iconSize = 36.dp, emphasized = true,
                        )
                        is ScheduleTarget.Address -> LineRow(
                            target.address.streetAddress,
                            modifier = Modifier.padding(vertical = 5.dp),
                            subtitles = buildList {
                                add(target.address.city.value)
                                val loaded = state as? ScheduleState.Loaded
                                if (loaded != null) {
                                    val number = groupNumber(loaded.group)
                                    add(if (loaded.groupConfirmed) "Черга $number" else "Остання відома черга $number")
                                }
                            },
                            icon = R.drawable.ic_pin_circle, iconSize = 36.dp, emphasized = true,
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
            }

            when (val current = state) {
                ScheduleState.Loading -> item { LoadingCard("Завантажуємо графік…") }
                ScheduleState.Unavailable -> item {
                    StatusCard("Для цієї адреси чергу не знайдено.", R.drawable.ic_pin, "Повторити", { attempt++ })
                }
                is ScheduleState.Failed -> item {
                    StatusCard(current.message, R.drawable.ic_error, "Повторити", { attempt++ })
                }
                is ScheduleState.Loaded -> {
                    item {
                        GroupCard { DayPicker(day, onDay = { day = it }) }
                        Spacer(Modifier.height(22.dp))
                    }
                    val hours = when (day) {
                        Day.TODAY -> current.schedule?.today.orEmpty()
                        Day.TOMORROW -> current.schedule?.tomorrow.orEmpty()
                    }
                    if (hours.isEmpty()) {
                        item {
                            StatusCard("На цей день графік ще не опубліковано.", R.drawable.ic_calendar, subdued = true)
                        }
                    } else {
                        item { SectionLabel("Розклад на добу") }
                        groupRows(PowerInterval.from(hours), key = { it.start.toString() }, dividerInset = 50.dp) { interval ->
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)
                                    .semantics(mergeDescendants = true) {},
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val color = if (interval.isOff) colors.tertiary else colors.primary
                                Glyph(if (interval.isOff) R.drawable.ic_bolt_off else R.drawable.ic_bolt_circle, color)
                                Column(Modifier.padding(start = 12.dp)) {
                                    Text(
                                        "${formatTime(interval.start)} – ${formatTime(interval.end)}",
                                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                        color = colors.onSurface,
                                    )
                                    Text(
                                        if (interval.isOff) "Без світла" else "Зі світлом",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayPicker(day: Day, onDay: (Day) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(8.dp)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp)
            .clip(shape).background(colors.surfaceVariant).padding(2.dp).selectableGroup(),
    ) {
        for (option in Day.entries) {
            val selected = day == option
            val fill = if (selected) colors.surface else Color.Transparent
            Text(
                option.label,
                modifier = Modifier.weight(1f).clip(shape).background(fill)
                    .selectable(selected, role = Role.Tab, onClick = { onDay(option) })
                    .padding(horizontal = 4.dp, vertical = 7.dp).heightIn(min = 18.dp),
                style = if (selected) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                color = colors.onSurface,
            )
        }
    }
}

private fun formatTime(minutes: Int) = String.format(Locale.ROOT, "%02d:%02d", minutes / 60, minutes % 60)
