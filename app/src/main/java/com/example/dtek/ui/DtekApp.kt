package com.example.dtek.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.dtek.R
import com.example.dtek.data.DtekStorage
import com.example.dtek.data.OutageDirectory
import com.example.dtek.data.SavedAddress
import com.example.dtek.data.ScheduleSource
import com.example.dtek.data.ScheduleTarget
import com.example.dtek.data.groupNumber

private enum class Sheet { ADDRESS, GROUP }

@Composable
fun DtekApp(storage: DtekStorage, onTrackSchedule: () -> Unit) {
    val directory = remember { OutageDirectory() }
    val source = remember { ScheduleSource() }
    val homeState = rememberSaveableStateHolder()
    var addresses by remember { mutableStateOf(storage.addresses) }
    var group by remember { mutableStateOf(storage.selectedGroup) }
    var targetKey by rememberSaveable { mutableStateOf(storage.initialTarget()?.key) }
    var sheet by rememberSaveable { mutableStateOf<Sheet?>(null) }

    val savedKey = targetKey
    val target = if (savedKey?.startsWith("group:") == true) {
        ScheduleTarget.Group(savedKey.removePrefix("group:"))
    } else {
        val id = savedKey?.removePrefix("address:")
        addresses.firstOrNull { it.id == id }?.let { ScheduleTarget.Address(it) }
    }
    BackHandler(enabled = sheet != null || target != null) {
        if (sheet != null) sheet = null else targetKey = null
    }

    val background = MaterialTheme.colorScheme.background
    Box(
        Modifier.fillMaxSize()
            .background(if (sheet != null) Color.Black.copy(alpha = 0.3f).compositeOver(background) else background)
            .systemBarsPadding()
            .imePadding(),
    ) {
        when (sheet) {
            Sheet.ADDRESS, Sheet.GROUP -> Column(
                Modifier
                    .fillMaxSize()
                    .padding(top = 8.dp)
                    .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                    .background(background),
            ) {
                when (sheet) {
                    Sheet.ADDRESS -> AddressSheet(
                        directory, onDismiss = { sheet = null },
                        onSave = { address ->
                            val saved = storage.add(address)
                            addresses = storage.addresses
                            targetKey = ScheduleTarget.Address(saved).key
                            sheet = null
                        },
                    )
                    Sheet.GROUP -> GroupSheet(
                        group, directory, source, onDismiss = { sheet = null },
                        onSelect = { selected ->
                            storage.selectedGroup = selected
                            group = selected
                            targetKey = ScheduleTarget.Group(selected).key
                            sheet = null
                        },
                    )
                    null -> Unit
                }
            }
            null -> if (target != null) {
                key(target.key) {
                    LaunchedEffect(Unit) { onTrackSchedule() }
                    ScheduleScreen(target, storage, directory, source, onBack = { targetKey = null })
                }
            } else {
                homeState.SaveableStateProvider("home") {
                    HomeScreen(
                        addresses = addresses,
                        group = group,
                        onOpen = { targetKey = it.key },
                        onAddress = { sheet = Sheet.ADDRESS },
                        onGroup = { sheet = Sheet.GROUP },
                        onRemove = {
                            storage.remove(it.id)
                            addresses = storage.addresses
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeScreen(
    addresses: List<SavedAddress>,
    group: String?,
    onOpen: (ScheduleTarget) -> Unit,
    onAddress: () -> Unit,
    onGroup: () -> Unit,
    onRemove: (SavedAddress) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize()) {
        PageTitle("Відключення")
        GroupedList {
            if (addresses.isEmpty() && group == null) {
                item {
                    Column(
                        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Glyph(R.drawable.ic_bolt_circle, colors.primary, 54.dp)
                        Text(
                            "Додайте адресу або оберіть свою чергу.",
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.onSurface,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }

            if (addresses.isNotEmpty()) {
                item { SectionLabel("Збережені адреси") }
                groupRows(addresses, SavedAddress::id, dividerInset = 50.dp) { address ->
                    AddressRow(address, onOpen = { onOpen(ScheduleTarget.Address(address)) }, onRemove = { onRemove(address) })
                }
                item { Spacer(Modifier.height(24.dp)) }
            }

            if (group != null) {
                item {
                    SectionLabel("Збережена черга")
                    GroupCard {
                        LineRow(
                            "Черга ${groupNumber(group)}",
                            icon = R.drawable.ic_bolt_circle,
                            onClick = { onOpen(ScheduleTarget.Group(group)) },
                            trailing = { Chevron() },
                        )
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }

            item {
                GroupCard {
                    LineRow(
                        "Додати адресу", icon = R.drawable.ic_pin,
                        titleColor = colors.primary, onClick = onAddress,
                    )
                    RowDivider()
                    LineRow(
                        if (group == null) "Обрати чергу" else "Змінити чергу",
                        icon = R.drawable.ic_list, titleColor = colors.primary, onClick = onGroup,
                    )
                }
            }
        }
    }
}

@Composable
private fun AddressRow(address: SavedAddress, onOpen: () -> Unit, onRemove: () -> Unit) {
    SwipeToDismissBox(
        state = rememberSwipeToDismissBoxState(),
        onDismiss = { if (it == SwipeToDismissBoxValue.EndToStart) onRemove() },
        enableDismissFromStartToEnd = false,
        backgroundContent = {
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.error).padding(horizontal = 20.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Glyph(R.drawable.ic_delete, Color.White)
            }
        },
    ) {
        LineRow(
            address.streetAddress,
            modifier = Modifier.background(MaterialTheme.colorScheme.surface).semantics {
                customActions = listOf(CustomAccessibilityAction("Видалити адресу") {
                    onRemove()
                    true
                })
            },
            subtitles = listOf(address.city.value),
            icon = R.drawable.ic_pin_circle,
            onClick = onOpen,
            trailing = { Chevron() },
        )
    }
}

