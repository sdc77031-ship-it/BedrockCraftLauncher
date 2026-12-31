package com.bedrockcraft.launcher.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bedrockcraft.launcher.ui.theme.CornRadii
import com.bedrockcraft.launcher.ui.theme.CornSpacing
import com.bedrockcraft.launcher.ui.theme.CornTokens

enum class ClientButtonStyle {
    PRIMARY,
    SECONDARY,
    GHOST,
    DANGER
}

val ClientShape = RoundedCornerShape(CornRadii.control)
val ClientCardShape = RoundedCornerShape(CornRadii.container)

/**
 * Slim left-aligned section header with 1dp divider (no caps, no wide tracking).
 */
@Composable
fun ClientSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailing: @Composable (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(32.dp)
            .padding(horizontal = CornSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (trailing != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(CornSpacing.xs)) {
                trailing()
            }
        }
    }
    HorizontalDivider(thickness = CornTokens.BorderWidth, color = MaterialTheme.colorScheme.outlineVariant)
}

/**
 * Compact flat rectangular button using theme tokens only (zero alpha fills, zero elevation).
 */
@Composable
fun ClientButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    style: ClientButtonStyle = ClientButtonStyle.SECONDARY,
    enabled: Boolean = true,
    heightDp: Int = 34
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    val bg = when (style) {
        ClientButtonStyle.PRIMARY -> if (pressed) CornTokens.AmberPressed else MaterialTheme.colorScheme.primary
        ClientButtonStyle.SECONDARY -> if (pressed) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.surfaceVariant
        ClientButtonStyle.GHOST -> if (pressed) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent
        ClientButtonStyle.DANGER -> if (pressed) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent
    }
    val fg = when (style) {
        ClientButtonStyle.PRIMARY -> MaterialTheme.colorScheme.onPrimary
        ClientButtonStyle.SECONDARY -> MaterialTheme.colorScheme.onSurface
        ClientButtonStyle.GHOST -> MaterialTheme.colorScheme.onSurfaceVariant
        ClientButtonStyle.DANGER -> CornTokens.StatusError
    }
    val border = when (style) {
        ClientButtonStyle.PRIMARY -> null
        ClientButtonStyle.SECONDARY -> BorderStroke(CornTokens.BorderWidth, MaterialTheme.colorScheme.outline)
        ClientButtonStyle.GHOST -> null
        ClientButtonStyle.DANGER -> BorderStroke(CornTokens.BorderWidth, CornTokens.StatusError)
    }

    Row(
        modifier = modifier
            .height(heightDp.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(ClientShape)
            .background(bg)
            .then(if (border != null) Modifier.border(border, ClientShape) else Modifier)
            .clickable(enabled = enabled, interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = CornSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(CornSpacing.xs))
        }
        Text(
            text = text,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Compact square icon button without colored alpha backdrop squares.
 */
@Composable
fun ClientIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    selected: Boolean = false,
    sizeDp: Int = 32
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val bg = if (selected || pressed) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent
    val iconTint = if (selected) MaterialTheme.colorScheme.primary else tint

    Box(
        modifier = modifier
            .size(sizeDp.dp)
            .clip(ClientShape)
            .background(bg)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = contentDescription, tint = iconTint, modifier = Modifier.size(18.dp))
    }
}

/**
 * Flat compact underline tab item.
 */
@Composable
fun ClientTabItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val bg = if (pressed) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent

    Box(
        modifier = modifier
            .height(36.dp)
            .background(bg)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = CornSpacing.md),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (selected) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(MaterialTheme.colorScheme.primary)
            )
        }
    }
}

/**
 * Flat crisp micro-tag using solid surface tokens (zero alpha tints).
 */
@Composable
fun ClientTag(
    text: String,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(CornRadii.badge))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(CornTokens.BorderWidth, MaterialTheme.colorScheme.outline, RoundedCornerShape(CornRadii.badge))
            .padding(horizontal = CornSpacing.sm, vertical = 2.dp)
    ) {
        Text(
            text = text,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.Medium,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Compact 36dp flat search field using surfaceVariant + 1dp outline border.
 */
@Composable
fun ClientSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    onSearch: (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .height(36.dp)
            .clip(ClientShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(CornTokens.BorderWidth, MaterialTheme.colorScheme.outline, ClientShape)
            .padding(horizontal = CornSpacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Rounded.Search,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(CornSpacing.sm))
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                Text(
                    placeholder,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch?.invoke() }),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (value.isNotEmpty()) {
            Icon(
                Icons.Rounded.Close,
                contentDescription = "Clear",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(18.dp)
                    .clickable { onValueChange("") }
            )
        }
    }
}
