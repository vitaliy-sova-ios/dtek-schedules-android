package com.example.dtek.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.dtek.R

private val GroupShape = RoundedCornerShape(12.dp)

@Composable
internal fun GroupedList(content: LazyListScope.() -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp),
        content = content,
    )
}

@Composable
internal fun PageTitle(title: String) {
    Text(
        title,
        modifier = Modifier
            .padding(start = 20.dp, end = 20.dp, top = 9.dp, bottom = 1.dp)
            .semantics { heading() },
        style = MaterialTheme.typography.headlineLarge,
        color = MaterialTheme.colorScheme.onSurface,
    )
}

@Composable
internal fun NavigationBar(
    title: String,
    start: @Composable () -> Unit = {},
    end: @Composable () -> Unit = {},
) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) { start() }
        Text(
            title,
            modifier = Modifier.weight(1.12f).semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { end() }
    }
}

@Composable
internal fun ToolbarButton(
    title: String,
    onClick: () -> Unit,
    @DrawableRes icon: Int? = null,
    iconOnly: Boolean = false,
    enabled: Boolean = true,
) {
    val color = if (enabled) MaterialTheme.colorScheme.primary
    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    Row(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = if (iconOnly) 12.dp else 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (icon != null) Glyph(icon, color, if (iconOnly) 21.dp else 17.dp, description = title.takeIf { iconOnly })
        if (!iconOnly) {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun GroupCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(GroupShape).background(MaterialTheme.colorScheme.surface),
        content = content,
    )
}

internal fun <T> LazyListScope.groupRows(
    values: List<T>,
    key: (T) -> String,
    dividerInset: Dp = 16.dp,
    row: @Composable (T) -> Unit,
) {
    itemsIndexed(values, key = { _, value -> key(value) }) { index, value ->
        val top = if (index == 0) 12.dp else 0.dp
        val bottom = if (index == values.lastIndex) 12.dp else 0.dp
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(top, top, bottom, bottom))
                .background(MaterialTheme.colorScheme.surface),
        ) {
            row(value)
            if (index != values.lastIndex) RowDivider(dividerInset)
        }
    }
}

@Composable
internal fun SectionLabel(text: String) {
    Text(
        text,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 7.dp).semantics { heading() },
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall,
    )
}

@Composable
internal fun RowDivider(inset: Dp = 52.dp) {
    HorizontalDivider(
        Modifier.padding(start = inset),
        thickness = Dp.Hairline,
        color = MaterialTheme.colorScheme.outlineVariant,
    )
}

@Composable
internal fun LineRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitles: List<String> = emptyList(),
    @DrawableRes icon: Int? = null,
    iconColor: Color = MaterialTheme.colorScheme.primary,
    iconSize: Dp = 22.dp,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    emphasized: Boolean = false,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val action = if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick)
    Row(
        modifier = modifier.fillMaxWidth().then(action)
            .heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 10.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (icon != null) Glyph(icon, iconColor, iconSize)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                title,
                style = if (emphasized) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyLarge,
                color = titleColor,
            )
            for (subtitle in subtitles) {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        trailing?.invoke(this)
    }
}

@Composable
internal fun StatusCard(
    title: String,
    @DrawableRes icon: Int,
    action: String? = null,
    onAction: (() -> Unit)? = null,
    subdued: Boolean = false,
) {
    GroupCard {
        val color = if (subdued) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
        LineRow(title, icon = icon, iconColor = color, titleColor = color)
        if (action != null && onAction != null) {
            RowDivider(16.dp)
            LineRow(action, titleColor = MaterialTheme.colorScheme.primary, onClick = onAction)
        }
    }
}

@Composable
internal fun LoadingCard(title: String) {
    GroupCard {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
internal fun Glyph(@DrawableRes res: Int, color: Color, size: Dp = 22.dp, description: String? = null) {
    Icon(painterResource(res), description, Modifier.size(size), tint = color)
}

@Composable
internal fun Chevron() {
    Glyph(R.drawable.ic_next, MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f), size = 14.dp)
}
