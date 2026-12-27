package com.sojibhuiya.jarves.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sojibhuiya.jarves.ui.icons.JarvesIcons
import com.sojibhuiya.jarves.ui.theme.MuseColors
import com.sojibhuiya.jarves.ui.theme.MuseDimens

/** Plain top bar shared by Settings and its child pages, with only a circular back button. */
@Composable
fun MuseTopBar(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(MuseDimens.RowMinHeight),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MuseIconButton(
            icon = JarvesIcons.ArrowLeft,
            contentDescription = "Back",
            onClick = onBack
        )
        Text(
            text = title,
            color = MuseColors.TextPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp)
        )
        // Balance the back button so the title remains optically centred.
        Spacer(Modifier.width(MuseDimens.IconButtonSize))
    }
}

/** Circular dark icon button used for back and row actions. */
@Composable
fun MuseIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MuseColors.IconDefault,
    background: Color = MuseColors.ButtonNeutral,
    borderColor: Color = MuseColors.ButtonNeutralBorder
) {
    Box(
        modifier = modifier
            .size(MuseDimens.IconButtonSize)
            .clip(CircleShape)
            .background(background)
            .border(1.dp, borderColor, CircleShape)
            .clickable(onClickLabel = contentDescription, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(MuseDimens.IconLarge)
        )
    }
}

@Composable
fun MuseBackRow(onBack: () -> Unit, modifier: Modifier = Modifier) {
    MuseIconButton(
        icon = JarvesIcons.ArrowLeft,
        contentDescription = "Back",
        onClick = onBack,
        modifier = modifier
    )
}

/** Rounded dark-grey card used for grouped rows. */
@Composable
fun MuseCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(MuseDimens.CardRadius))
            .background(MuseColors.Card)
            .border(
                1.dp,
                MuseColors.Border.copy(alpha = 0.45f),
                RoundedCornerShape(MuseDimens.CardRadius)
            ),
        content = content
    )
}

@Composable
fun MuseSectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        color = MuseColors.TextMuted,
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 1.2.sp,
        modifier = modifier.padding(bottom = 8.dp)
    )
}

/**
 * Compact grouped row with an unboxed 22dp icon, one title line, optional grey value/action,
 * and an inset hairline divider. Trailing controls retain their existing callbacks.
 */
@Composable
fun MuseRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    @DrawableRes iconRes: Int? = null,
    trailing: String? = null,
    onTrailingClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    titleColor: Color? = null,
    trailingColor: Color? = null,
    clickLabel: String? = null,
    showChevron: Boolean = true,
    divider: Boolean = false,
    trailingContent: (@Composable RowScope.() -> Unit)? = null
) {
    Column(modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(MuseDimens.RowMinHeight)
                .padding(horizontal = MuseDimens.CardPadding),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable(enabled = enabled, onClickLabel = clickLabel ?: title, onClick = onClick),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (iconRes != null) {
                    Icon(
                        painter = painterResource(id = iconRes),
                        contentDescription = null,
                        tint = MuseColors.IconDefault,
                        modifier = Modifier.size(MuseDimens.IconSize)
                    )
                } else {
                    Icon(
                        imageVector = icon ?: JarvesIcons.Blocks,
                        contentDescription = null,
                        tint = MuseColors.IconDefault,
                        modifier = Modifier.size(MuseDimens.IconSize)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    text = title,
                    color = titleColor ?: if (enabled) MuseColors.TextPrimary else MuseColors.TextMuted,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            if (trailingContent != null) {
                Spacer(Modifier.width(8.dp))
                trailingContent?.invoke(this)
            }
            if (trailing != null) {
                Spacer(Modifier.width(8.dp))
                Text(
                    text = trailing,
                    color = trailingColor ?: if (onTrailingClick == null) MuseColors.TextMuted else MuseColors.Action,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = if (onTrailingClick != null) {
                        Modifier.clickable(onClickLabel = trailing, onClick = onTrailingClick)
                    } else {
                        Modifier
                    }
                )
            }
            if (showChevron) {
                Spacer(Modifier.width(8.dp))
                Icon(
                    imageVector = JarvesIcons.ChevronRight,
                    contentDescription = null,
                    tint = MuseColors.Chevron,
                    modifier = Modifier
                        .size(MuseDimens.ChevronSize)
                        .clickable(enabled = enabled, onClickLabel = clickLabel ?: title, onClick = onClick)
                )
            }
        }
        if (divider) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 50.dp, end = MuseDimens.CardPadding)
                    .height(1.dp)
                    .background(MuseColors.Divider)
            )
        }
    }
}

/** Dark search field with the same rounded connector-search shape. */
@Composable
fun MuseSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    MuseTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = "Search",
        leadingIcon = JarvesIcons.Search,
        shape = RoundedCornerShape(28.dp),
        modifier = modifier
    )
}

/** Available/Connected segmented control; selection is real filtering in the Plugins screen. */
@Composable
fun MuseSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(MuseColors.Card)
            .padding(4.dp)
    ) {
        options.forEachIndexed { index, option ->
            val selected = index == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(24.dp))
                    .background(if (selected) MuseColors.CardElevated else Color.Transparent)
                    .clickable(onClickLabel = option, onClick = { onSelect(index) })
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = option,
                    color = if (selected) MuseColors.TextPrimary else MuseColors.TextSecondary,
                    fontSize = 15.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                )
            }
        }
    }
}

/** Dark switch with a white/blue checked state and a grey unchecked state. */
@Composable
fun MuseSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier.semantics { this.contentDescription = contentDescription },
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = MuseColors.Action,
            checkedBorderColor = MuseColors.Action,
            uncheckedThumbColor = MuseColors.TextMuted,
            uncheckedTrackColor = MuseColors.CardElevated,
            uncheckedBorderColor = MuseColors.Border
        )
    )
}

@Composable
fun MuseIconAction(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    tint: Color = MuseColors.IconDefault,
    modifier: Modifier = Modifier,
    background: Color = MuseColors.ButtonNeutral,
    borderColor: Color = MuseColors.ButtonNeutralBorder
) {
    MuseIconButton(
        icon = icon,
        contentDescription = contentDescription,
        onClick = onClick,
        modifier = modifier,
        tint = tint,
        background = background,
        borderColor = borderColor
    )
}

/** Invisible-touch-target icon action for compact rows; deliberately has no visible tile. */
@Composable
fun MusePlainIconAction(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    tint: Color = MuseColors.TextMuted,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(MuseDimens.IconActionSize)
            .clickable(onClickLabel = contentDescription, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(MuseDimens.IconSize)
        )
    }
}

@Composable
fun MuseAddButton(
    onClick: () -> Unit,
    label: String = "Add",
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .height(MuseDimens.HeaderButtonHeight)
            .clip(RoundedCornerShape(MuseDimens.ControlRadius))
            .background(MuseColors.ButtonNeutral)
            .border(1.dp, MuseColors.ButtonNeutralBorder, RoundedCornerShape(MuseDimens.ControlRadius))
            .clickable(onClickLabel = label, onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = JarvesIcons.Add,
            contentDescription = null,
            tint = MuseColors.Action,
            modifier = Modifier.size(MuseDimens.IconSmall)
        )
        Spacer(Modifier.width(6.dp))
        Text(label, color = MuseColors.Action, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun MuseTextAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = MuseColors.Action,
    enabled: Boolean = true
) {
    Box(
        modifier = modifier
            .height(MuseDimens.CompactButtonHeight)
            .clip(RoundedCornerShape(MuseDimens.ControlRadius))
            .background(if (enabled) MuseColors.ButtonNeutral else MuseColors.SurfaceMuted)
            .border(
                1.dp,
                if (enabled) MuseColors.ButtonNeutralBorder else MuseColors.Border,
                RoundedCornerShape(MuseDimens.ControlRadius)
            )
            .clickable(enabled = enabled, onClickLabel = text, onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (enabled) color else MuseColors.TextMuted,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
fun MusePrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Box(
        modifier = modifier
            .height(MuseDimens.ButtonHeight)
            .clip(RoundedCornerShape(MuseDimens.ControlRadius))
            .background(if (enabled) MuseColors.ButtonPrimary else MuseColors.SurfaceMuted)
            .border(
                1.dp,
                if (enabled) MuseColors.ButtonPrimaryBorder else MuseColors.Border,
                RoundedCornerShape(MuseDimens.ControlRadius)
            )
            .clickable(enabled = enabled, onClickLabel = text, onClick = onClick)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (enabled) MuseColors.Action else MuseColors.TextMuted,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
fun MuseSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(MuseDimens.ButtonHeight)
            .clip(RoundedCornerShape(MuseDimens.ControlRadius))
            .background(MuseColors.ButtonNeutral)
            .border(1.dp, MuseColors.ButtonNeutralBorder, RoundedCornerShape(MuseDimens.ControlRadius))
            .clickable(onClickLabel = text, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = MuseColors.TextSecondary, fontSize = 14.sp)
    }
}

/** Dark outlined input used by API Keys and connector pairing forms. */
@Composable
fun MuseTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
    supportingText: String? = null,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailing: (@Composable () -> Unit)? = null,
    singleLine: Boolean = true,
    leadingIcon: ImageVector? = null,
    shape: RoundedCornerShape = RoundedCornerShape(MuseDimens.FieldRadius)
) {
    Column(modifier) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 14.sp, color = MuseColors.TextPrimary),
            placeholder = {
                Text(
                    placeholder,
                    color = MuseColors.TextMuted,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            singleLine = singleLine,
            isError = isError,
            shape = shape,
            visualTransformation = visualTransformation,
            leadingIcon = if (leadingIcon != null) {
                {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        tint = MuseColors.TextMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
            } else {
                null
            },
            trailingIcon = trailing,
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = MuseColors.TextPrimary,
                unfocusedTextColor = MuseColors.TextPrimary,
                errorTextColor = MuseColors.TextPrimary,
                focusedContainerColor = MuseColors.SurfaceMuted,
                unfocusedContainerColor = MuseColors.SurfaceMuted,
                errorContainerColor = MuseColors.SurfaceMuted,
                cursorColor = MuseColors.Action,
                focusedBorderColor = MuseColors.Action,
                unfocusedBorderColor = MuseColors.Border,
                errorBorderColor = MuseColors.Danger,
                focusedLabelColor = MuseColors.TextSecondary,
                unfocusedLabelColor = MuseColors.TextMuted,
                errorLabelColor = MuseColors.Danger,
                focusedPlaceholderColor = MuseColors.TextMuted,
                unfocusedPlaceholderColor = MuseColors.TextMuted,
                errorPlaceholderColor = MuseColors.TextMuted,
                focusedSupportingTextColor = MuseColors.Danger,
                unfocusedSupportingTextColor = MuseColors.TextMuted,
                errorSupportingTextColor = MuseColors.Danger
            )
        )
        if (supportingText != null) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = supportingText,
                color = if (isError) MuseColors.Danger else MuseColors.TextMuted,
                fontSize = 11.sp
            )
        }
    }
}

/** Consistent dark dialog surface for plugin and skill details. */
@Composable
fun MuseAlertDialog(
    onDismissRequest: () -> Unit,
    title: String,
    text: @Composable ColumnScope.() -> Unit,
    confirmText: String = "Close",
    onConfirm: (() -> Unit)? = null
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = {
            Text(title, color = MuseColors.TextPrimary, fontWeight = FontWeight.SemiBold)
        },
        text = { Column(content = text) },
        confirmButton = {
            TextButton(onClick = onConfirm ?: onDismissRequest) {
                Text(confirmText, color = MuseColors.Action)
            }
        },
        containerColor = MuseColors.Card,
        titleContentColor = MuseColors.TextPrimary,
        textContentColor = MuseColors.TextSecondary
    )
}
