package com.sojibhuiya.jarves.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Muse-inspired dark surface tokens used only by the Settings, Plugins, Skills and API Keys
 * surfaces. Home keeps using [JarvesColors], so this palette cannot change the home screen.
 */
object MuseColors {
    val Background = Color(0xFF000000)
    val Card = Color(0xFF181818)
    val CardElevated = Color(0xFF242424)
    val Surface = Card
    val SurfaceMuted = Color(0xFF141414)
    val IconBackground = Color(0xFF1A1A1A)
    val Border = Color(0xFF2A2A2A)
    val Divider = Border
    val BorderFocused = Color(0xFF4A4A4A)

    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFFB0B0B5)
    val TextMuted = Color(0xFF8E8E93)
    val IconDefault = Color(0xFFFFFFFF)
    val IconMuted = TextMuted
    val Chevron = TextMuted

    /** The connectors reference uses blue for its right-hand View/Connect actions. */
    val Action = Color(0xFF0A84FF)
    val Accent = Action
    val AccentSoft = Color(0x1F0A84FF)
    val OnAccent = Color(0xFFFFFFFF)

    val ButtonNeutral = Color(0xFF2C2C2E)
    val ButtonNeutralBorder = Border
    val ButtonPrimary = Color(0xFF123A5A)
    val ButtonPrimaryBorder = Color(0x660A84FF)
    val ButtonDanger = Color(0xFF3A2226)
    val ButtonDangerBorder = Color(0x80CF6B72)

    val Danger = Color(0xFFCF6B72)
    val DangerSoft = Color(0x1FCF6B72)
    val Success = Color(0xFF6FBF9B)
    val SuccessSoft = Color(0x1F6FBF9B)
}

/** Compact dimensions for the dark settings/connector surfaces. */
object MuseDimens {
    val ScreenPadding: Dp = 16.dp
    val CardPadding: Dp = 16.dp
    val CardRadius: Dp = 20.dp
    val ControlRadius: Dp = 14.dp
    val FieldRadius: Dp = 14.dp
    val SectionGap: Dp = 20.dp
    val ItemGap: Dp = 12.dp

    val IconSize: Dp = 22.dp
    val IconSmall: Dp = 18.dp
    val IconLarge: Dp = 22.dp
    val ChevronSize: Dp = 18.dp
    val TouchTarget: Dp = 48.dp
    val IconActionSize: Dp = 40.dp
    val HeaderButtonHeight: Dp = 40.dp
    val ButtonHeight: Dp = 44.dp
    val CompactButtonHeight: Dp = 40.dp
    val ButtonGap: Dp = 8.dp
    val RowMinHeight: Dp = 56.dp
    val NavRowHeight: Dp = 48.dp
    val IconButtonSize: Dp = 44.dp
}
