package com.example.dtek.ui

import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.dtek.R
import com.example.dtek.data.AddressOption
import com.example.dtek.data.AddressSearch
import com.example.dtek.data.OutageDirectory
import com.example.dtek.data.SavedAddress
import com.example.dtek.data.ScheduleSource
import com.example.dtek.data.groupNumber
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive

private sealed interface RemoteList<out T> {
    data object Waiting : RemoteList<Nothing>
    data object Loading : RemoteList<Nothing>
    data object Failed : RemoteList<Nothing>
    data class Results<T>(val values: List<T>) : RemoteList<T>
}

private enum class AddressField(
    val title: String, val prompt: String, val icon: Int, val minimumLength: Int = 2,
) {
    CITY("Населений пункт", "Назва населеного пункту", R.drawable.ic_city),
    STREET("Вулиця", "Назва вулиці", R.drawable.ic_street),
    HOUSE("Номер будинку", "Номер будинку", R.drawable.ic_house, 0),
}

private val optionSaver = listSaver<AddressOption?, Any>(
    save = { option -> option?.let { listOf(it.id, it.value) }.orEmpty() },
    restore = { if (it.isEmpty()) null else AddressOption(it[0] as Int, it[1] as String) },
)

@Composable
internal fun AddressSheet(
    directory: OutageDirectory,
    onDismiss: () -> Unit,
    onSave: (SavedAddress) -> Unit,
) {
    var city by rememberSaveable(stateSaver = optionSaver) { mutableStateOf<AddressOption?>(null) }
    var street by rememberSaveable(stateSaver = optionSaver) { mutableStateOf<AddressOption?>(null) }
    var house by rememberSaveable(stateSaver = optionSaver) { mutableStateOf<AddressOption?>(null) }
    var field by rememberSaveable { mutableStateOf<AddressField?>(null) }

    val searching = field
    val search = when (searching) {
        AddressField.CITY -> AddressSearch.Cities
        AddressField.STREET -> city?.let { AddressSearch.Streets(it.id) }
        AddressField.HOUSE -> city?.let { c -> street?.let { s -> AddressSearch.Houses(c.id, s.id) } }
        null -> null
    }
    if (searching != null && search != null) {
        BackHandler { field = null }
        key(searching) {
            AddressSearchScreen(searching, search, directory, onBack = { field = null }) { option ->
                when (searching) {
                    AddressField.CITY -> if (option != city) {
                        city = option
                        street = null
                        house = null
                    }
                    AddressField.STREET -> if (option != street) {
                        street = option
                        house = null
                    }
                    AddressField.HOUSE -> house = option
                }
                field = null
            }
        }
    } else {
        val selectedCity = city
        val selectedStreet = street
        val selectedHouse = house
        NavigationBar(
            "Нова адреса",
            start = { ToolbarButton("Скасувати", onDismiss) },
            end = {
                ToolbarButton(
                    "Зберегти",
                    enabled = selectedCity != null && selectedStreet != null && selectedHouse != null,
                    onClick = {
                        if (selectedCity != null && selectedStreet != null && selectedHouse != null) {
                            onSave(SavedAddress(selectedCity, selectedStreet, selectedHouse))
                        }
                    },
                )
            },
        )
        GroupedList {
            item {
                GroupCard {
                    AddressFieldRow(AddressField.CITY, selectedCity, true) { field = AddressField.CITY }
                    RowDivider()
                    AddressFieldRow(AddressField.STREET, selectedStreet, selectedCity != null) { field = AddressField.STREET }
                    RowDivider()
                    AddressFieldRow(AddressField.HOUSE, selectedHouse, selectedStreet != null) { field = AddressField.HOUSE }
                }
                Text(
                    "Вводьте назви українською та вибирайте з підказок.",
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun AddressFieldRow(field: AddressField, selection: AddressOption?, enabled: Boolean, open: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    LineRow(
        field.title,
        subtitles = listOfNotNull(selection?.value),
        icon = field.icon,
        iconColor = if (enabled) colors.onSurface else colors.onSurfaceVariant,
        titleColor = if (enabled) colors.onSurface else colors.onSurfaceVariant,
        onClick = open.takeIf { enabled },
        trailing = if (enabled) ({ Chevron() }) else null,
    )
}

@Composable
private fun AddressSearchScreen(
    field: AddressField,
    search: AddressSearch,
    directory: OutageDirectory,
    onBack: () -> Unit,
    onPick: (AddressOption) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var attempt by remember { mutableIntStateOf(0) }
    val term = query.trim()
    var state by remember(term, attempt) {
        mutableStateOf<RemoteList<AddressOption>>(
            if (term.length < field.minimumLength) RemoteList.Waiting else RemoteList.Loading,
        )
    }
    LaunchedEffect(search, term, attempt) {
        if (term.length < field.minimumLength) return@LaunchedEffect
        try {
            if (term.isNotEmpty()) delay(250)
            val options = directory.suggestions(search, term)
            ensureActive()
            state = RemoteList.Results(options)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.w("DTEK", "Address suggestions failed", error)
            state = RemoteList.Failed
        }
    }

    Column(Modifier.fillMaxSize()) {
        NavigationBar(field.title, start = { ToolbarButton("Нова адреса", onBack, icon = R.drawable.ic_back) })
        SearchBox(query, field.prompt, update = { query = it })
        GroupedList {
            when (val current = state) {
                RemoteList.Waiting -> item {
                    StatusCard("Введіть щонайменше 2 символи.", R.drawable.ic_search, subdued = true)
                }
                RemoteList.Loading -> item { LoadingCard("Шукаємо…") }
                RemoteList.Failed -> item {
                    StatusCard("Не вдалося завантажити підказки.", R.drawable.ic_error, "Повторити", { attempt++ })
                }
                is RemoteList.Results -> if (current.values.isEmpty()) {
                    item { StatusCard("За цим запитом нічого не знайдено.", R.drawable.ic_search, subdued = true) }
                } else {
                    groupRows(current.values, key = { it.id.toString() }) { option ->
                        LineRow(option.value, onClick = { onPick(option) })
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchBox(query: String, prompt: String, update: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    BasicTextField(
        value = query,
        onValueChange = update,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).semantics { contentDescription = prompt },
        singleLine = true,
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
        cursorBrush = SolidColor(colors.primary),
        decorationBox = { input ->
            Row(
                Modifier.clip(RoundedCornerShape(10.dp)).background(colors.surfaceVariant)
                    .heightIn(min = 42.dp).padding(start = 9.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Glyph(R.drawable.ic_search, colors.onSurfaceVariant, 18.dp)
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(prompt, style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant)
                    }
                    input()
                }
                if (query.isNotEmpty()) {
                    ToolbarButton("Очистити пошук", onClick = { update("") }, icon = R.drawable.ic_close, iconOnly = true)
                }
            }
        },
    )
}

@Composable
internal fun GroupSheet(
    selected: String?,
    directory: OutageDirectory,
    source: ScheduleSource,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
) {
    var attempt by remember { mutableIntStateOf(0) }
    var state by remember { mutableStateOf<RemoteList<String>>(RemoteList.Loading) }
    LaunchedEffect(attempt) {
        state = RemoteList.Loading
        try {
            val catalog = try {
                directory.groups()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.w("DTEK", "Queue catalog download failed", error)
                emptyList()
            }
            val groups = catalog.ifEmpty { source.fetch().keys.toList() }
            ensureActive()
            state = RemoteList.Results(groups.sortedWith(compareBy(
                { groupNumber(it).substringBefore('.').toIntOrNull() ?: Int.MAX_VALUE },
                { groupNumber(it).substringAfter('.', "0").toIntOrNull() ?: Int.MAX_VALUE },
                { it },
            )))
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.w("DTEK", "Queue list download failed", error)
            state = RemoteList.Failed
        }
    }

    NavigationBar("Оберіть чергу", start = { ToolbarButton("Закрити", onDismiss) })
    GroupedList {
        when (val current = state) {
            RemoteList.Waiting, RemoteList.Loading -> item { LoadingCard("Завантажуємо черги…") }
            RemoteList.Failed -> item {
                StatusCard("Не вдалося завантажити черги.", R.drawable.ic_error, "Повторити", { attempt++ })
            }
            is RemoteList.Results -> if (current.values.isEmpty()) {
                item { StatusCard("Список черг поки недоступний.", R.drawable.ic_list, "Оновити", { attempt++ }) }
            } else {
                groupRows(current.values, key = { it }) { group ->
                    LineRow(
                        "Черга ${groupNumber(group)}",
                        onClick = { onSelect(group) },
                        trailing = if (group == selected) {
                            { Glyph(R.drawable.ic_check, MaterialTheme.colorScheme.primary, description = "Вибрана черга") }
                        } else null,
                    )
                }
            }
        }
    }
}
