package io.github.cardeck.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Semantic colors scoped to this composition, including dialogs and inactive tabs. */
@Immutable
data class AppPalette(
    val dark: Boolean,
    val background: Color,
    val panel: Color,
    val outline: Color,
    val accent: Color,
    val secondary: Color,
    val success: Color,
    val warning: Color,
    val error: Color,
    val text: Color,
    val secondaryText: Color,
    val onAccent: Color,
    val inset: Color,
    val navigation: Color,
    val scrim: Color,
)

val DarkAppPalette = AppPalette(
    true, Color(0xFF07090E), Color(0xE01C1E24), Color(0x1CFFFFFF),
    Color(0xFF0A84FF), Color(0xFF5E5CE6), Color(0xFF30D158), Color(0xFFFF9F0A),
    Color(0xFFFF453A), Color(0xFFF5F7FA), Color(0xFF98A2B3), Color.White,
    Color(0xFF14161C), Color(0xF014161C), Color(0xB3000000),
)

val LightAppPalette = AppPalette(
    false, Color(0xFFEFF2F6), Color.White, Color(0x1A0F172A),
    Color(0xFF007AFF), Color(0xFF5856D6), Color(0xFF16A34A), Color(0xFFD97706),
    Color(0xFFEF4444), Color(0xFF111827), Color(0xFF64748B), Color.White,
    Color(0xFFE4E9F0), Color.White, Color(0x88000000),
)

val LocalAppPalette = staticCompositionLocalOf { DarkAppPalette }

// Preserve the existing component API while resolving colors per composition.
val DeepSpace: Color
    @Composable @ReadOnlyComposable get() = LocalAppPalette.current.background

val PanelGlass: Color
    @Composable @ReadOnlyComposable get() = LocalAppPalette.current.panel

val StrokeGlass: Color
    @Composable @ReadOnlyComposable get() = LocalAppPalette.current.outline

val ElectricCyan: Color
    @Composable @ReadOnlyComposable get() = LocalAppPalette.current.accent

val NebulaViolet: Color
    @Composable @ReadOnlyComposable get() = LocalAppPalette.current.secondary

val MintGreen: Color
    @Composable @ReadOnlyComposable get() = LocalAppPalette.current.success

val AmberWarning: Color
    @Composable @ReadOnlyComposable get() = LocalAppPalette.current.warning

val CoralError: Color
    @Composable @ReadOnlyComposable get() = LocalAppPalette.current.error

val TextPrimary: Color
    @Composable @ReadOnlyComposable get() = LocalAppPalette.current.text

val TextSecondary: Color
    @Composable @ReadOnlyComposable get() = LocalAppPalette.current.secondaryText

val InkBlack: Color
    @Composable @ReadOnlyComposable get() = LocalAppPalette.current.onAccent

val SurfaceInset: Color
    @Composable @ReadOnlyComposable get() = LocalAppPalette.current.inset

val SurfaceNavBar: Color
    @Composable @ReadOnlyComposable get() = LocalAppPalette.current.navigation

val ScrimDeepSpace: Color
    @Composable @ReadOnlyComposable get() = LocalAppPalette.current.scrim
