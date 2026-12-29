package io.github.cardeck.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.cardeck.app.ui.theme.LocalAppPalette

/** Unified iOS / CarPlay-inspired phone UI design tokens shared across all 10 CarDeck screens. */
internal data class CardeckUiColors(
    val dark: Boolean,
    val bg: Color,
    val card: Color,
    val cardSoft: Color,
    val border: Color,
    val divider: Color,
    val text: Color,
    val muted: Color,
    val chip: Color,
    val chipActive: Color,
    val blue: Color,
    val blueSoft: Color,
    val green: Color,
    val greenSoft: Color,
    val amber: Color,
    val amberSoft: Color,
    val red: Color,
    val redSoft: Color,
)

@Composable
@ReadOnlyComposable
internal fun cardeckUiColors(): CardeckUiColors {
    val dark = LocalAppPalette.current.dark
    return if (dark) CardeckUiColors(
        dark = true,
        bg = Color(0xFF07090E),
        card = Color(0xFF151922),
        cardSoft = Color(0xFF1B202B),
        border = Color(0x14FFFFFF),
        divider = Color(0x12FFFFFF),
        text = Color(0xFFF5F7FA),
        muted = Color(0xFF8E98AA),
        chip = Color(0x14FFFFFF),
        chipActive = Color(0xFF252B38),
        blue = Color(0xFF0A84FF),
        blueSoft = Color(0x280A84FF),
        green = Color(0xFF30D158),
        greenSoft = Color(0x2830D158),
        amber = Color(0xFFFF9F0A),
        amberSoft = Color(0x28FF9F0A),
        red = Color(0xFFFF453A),
        redSoft = Color(0x24FF453A),
    ) else CardeckUiColors(
        dark = false,
        bg = Color(0xFFF2F4F8),
        card = Color(0xFFFFFFFF),
        cardSoft = Color(0xFFF7F9FC),
        border = Color(0x130F172A),
        divider = Color(0x120F172A),
        text = Color(0xFF0F172A),
        muted = Color(0xFF64748B),
        chip = Color(0x0F0F172A),
        chipActive = Color(0xFFFFFFFF),
        blue = Color(0xFF007AFF),
        blueSoft = Color(0x1F007AFF),
        green = Color(0xFF16A34A),
        greenSoft = Color(0x2116A34A),
        amber = Color(0xFFD97706),
        amberSoft = Color(0x21D97706),
        red = Color(0xFFDC2626),
        redSoft = Color(0x1ADC2626),
    )
}

@Composable
internal fun CardeckSectionTitle(text: String, modifier: Modifier = Modifier) {
    val c = cardeckUiColors()
    Text(
        text = text,
        color = c.muted,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = modifier.padding(start = 6.dp, bottom = 6.dp),
    )
}

@Composable
internal fun CardeckGroupCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = cardeckUiColors()
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.card)
            .border(1.dp, c.border, shape),
        content = content,
    )
}

@Composable
internal fun CardeckRowDivider(insetStart: Dp = 56.dp) {
    val c = cardeckUiColors()
    HorizontalDivider(modifier = Modifier.padding(start = insetStart), color = c.divider)
}

@Composable
internal fun CardeckIconBadge(
    icon: ImageVector,
    bg: Color,
    size: Dp = 30.dp,
    iconSize: Dp = 17.dp,
) {
    Box(
        Modifier.size(size)
            .clip(RoundedCornerShape(9.dp))
            .background(bg),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(iconSize))
    }
}

@Composable
internal fun CardeckStatusPill(
    text: String,
    fg: Color,
    bg: Color,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        color = fg,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        modifier = modifier
            .clip(RoundedCornerShape(99.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

@Composable
internal fun CardeckGroupedRow(
    icon: ImageVector? = null,
    iconBg: Color = Color(0xFF0A84FF),
    title: String,
    subtitle: String? = null,
    trailingText: String? = null,
    trailingPill: Triple<String, Color, Color>? = null,
    showChevron: Boolean = true,
    onClick: (() -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    val c = cardeckUiColors()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (icon != null) {
            CardeckIconBadge(icon = icon, bg = iconBg)
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = c.text,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = c.muted,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailingContent != null) {
            trailingContent()
        } else {
            if (!trailingText.isNullOrBlank()) {
                Text(
                    text = trailingText,
                    color = c.muted,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (trailingPill != null) {
                CardeckStatusPill(trailingPill.first, trailingPill.second, trailingPill.third)
            }
            if (showChevron && onClick != null) {
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = c.muted.copy(alpha = 0.55f),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
internal fun CardeckSubHeader(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    rightAction: (@Composable () -> Unit)? = null,
) {
    val c = cardeckUiColors()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 2.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(99.dp))
                .clickable(onClick = onBack)
                .padding(end = 10.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.ChevronLeft, null, tint = c.blue, modifier = Modifier.size(24.dp))
            Text("返回", color = c.blue, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        }
        Text(
            text = title,
            color = c.text,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (rightAction != null) {
            rightAction()
        } else {
            Spacer(Modifier.width(8.dp))
        }
    }
}

@Composable
internal fun <T> CardeckSegmentedControl(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = cardeckUiColors()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(c.chip)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEach { (value, label) ->
            val active = value == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (active) c.chipActive else Color.Transparent)
                    .clickable { onSelect(value) }
                    .padding(horizontal = 4.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    color = if (active) c.text else c.muted,
                    fontSize = 12.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
internal fun CardeckSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    val c = cardeckUiColors()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp)
            .clip(CircleShape)
            .background(c.chip)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Rounded.Search, contentDescription = null, tint = c.muted, modifier = Modifier.size(18.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) {
                Text(placeholder, color = c.muted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = TextStyle(color = c.text, fontSize = 14.sp),
                cursorBrush = SolidColor(c.blue),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (query.isNotEmpty()) {
            Icon(
                Icons.Rounded.Close,
                contentDescription = "清除",
                tint = c.muted,
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .clickable { onQueryChange("") },
            )
        }
    }
}
