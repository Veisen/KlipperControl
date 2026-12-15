package org.orcaport.mobile.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp

/** OrcaSlicer's palette dynamically bound to the host KlipperControl theme when embedded. */
object OrcaColors {
    var accent by mutableStateOf(Color(0xFF009688))
    var accentDark by mutableStateOf(Color(0xFF00675B))
    var onAccent by mutableStateOf(Color.White)
    val modified = Color(0xFFF1754E)
    val warning = Color(0xFFFF6F00)
    var error by mutableStateOf(Color(0xFFE14747))
}

@Immutable
data class OrcaExtraColors(
    val labelSys: Color,
    val labelModified: Color,
    val panel: Color,
    val panelAlt: Color,
    val divider: Color,
    val canvas: Color,
)

@Immutable
data class FramePalette(
    val topbar: Color,
    val tabbar: Color,
    val tabSelected: Color,
    val onSelected: Color,
    val text: Color,
    val textDim: Color,
    val sliceNormal: Color,
    val slicePressed: Color,
    val sliceDisabled: Color,
    val isDark: Boolean,
)

val LocalOrcaColors = staticCompositionLocalOf {
    OrcaExtraColors(Color(0xFF363636), OrcaColors.modified, Color.White, Color(0xFFF1F1F1), Color(0xFFDBDBDB), Color(0xFFEDEDED))
}

val LocalOrcaDark = staticCompositionLocalOf { false }

val LocalFrameColors = staticCompositionLocalOf {
    FramePalette(
        topbar = Color(0xFF262E30),
        tabbar = Color(0xFF3B4446),
        tabSelected = Color(0xFF009688),
        onSelected = Color.White,
        text = Color.White,
        textDim = Color(0xFF9DA6A8),
        sliceNormal = Color(0xFF009688),
        slicePressed = Color(0xFF00897B),
        sliceDisabled = Color(0xFF5B6A6C),
        isDark = true,
    )
}

@Composable
fun OrcaTheme(
    hostColorScheme: ColorScheme? = null,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val scheme = remember(hostColorScheme, systemDark) {
        hostColorScheme ?: if (systemDark) darkColorScheme(
            primary = Color(0xFF009688),
            onPrimary = Color.White,
            secondary = Color(0xFF009688),
            background = Color(0xFF2D2D31),
            surface = Color(0xFF2B2B2B),
            surfaceVariant = Color(0xFF36363B),
            onBackground = Color(0xFFEFEFF0),
            onSurface = Color(0xFFEFEFF0),
            onSurfaceVariant = Color(0xFFB2B3B5),
            outline = Color(0xFF4D4D54),
            primaryContainer = Color(0xFF00544C),
            onPrimaryContainer = Color(0xFFE0F2F1),
            error = Color(0xFFE14747),
        ) else lightColorScheme(
            primary = Color(0xFF009688),
            onPrimary = Color.White,
            secondary = Color(0xFF009688),
            background = Color(0xFFF8F8F8),
            surface = Color.White,
            surfaceVariant = Color(0xFFF1F1F1),
            onBackground = Color(0xFF262E30),
            onSurface = Color(0xFF262E30),
            onSurfaceVariant = Color(0xFF6B6A6A),
            outline = Color(0xFFDBDBDB),
            primaryContainer = Color(0xFFD9F0EE),
            onPrimaryContainer = Color(0xFF00403A),
            error = Color(0xFFE14747),
        )
    }
    val dark = remember(scheme) { scheme.background.luminance() < 0.5f }
    val borderCol = remember(scheme, dark) {
        scheme.onSurface.copy(alpha = if (dark) 0.16f else 0.14f)
    }
    val extra = remember(scheme, borderCol) {
        OrcaExtraColors(
            labelSys = scheme.onSurfaceVariant,
            labelModified = OrcaColors.modified,
            panel = scheme.surface,
            panelAlt = scheme.surfaceVariant,
            divider = borderCol,
            canvas = scheme.background,
        )
    }
    val deskPalette = remember(scheme, dark, borderCol) {
        DeskColors(
            panel = scheme.surface,
            header = scheme.surfaceVariant,
            border = borderCol,
            borderFocus = scheme.primary,
            text = scheme.onSurface,
            textDim = scheme.onSurfaceVariant,
            textDisabled = scheme.onSurface.copy(alpha = 0.38f),
            field = scheme.background,
            fieldDisabled = scheme.surfaceVariant.copy(alpha = 0.6f),
            selection = scheme.primaryContainer,
            accent = scheme.primary,
            modified = OrcaColors.modified,
        )
    }
    val framePalette = remember(scheme, dark) {
        FramePalette(
            topbar = if (dark) scheme.surface else scheme.surfaceVariant,
            tabbar = if (dark) scheme.surfaceVariant else scheme.surface,
            tabSelected = scheme.primary,
            onSelected = scheme.onPrimary,
            text = scheme.onSurface,
            textDim = scheme.onSurfaceVariant,
            sliceNormal = scheme.primary,
            slicePressed = scheme.primary.copy(alpha = 0.85f),
            sliceDisabled = scheme.onSurface.copy(alpha = 0.16f),
            isDark = dark,
        )
    }

    SideEffect {
        OrcaColors.accent = scheme.primary
        OrcaColors.accentDark = scheme.primaryContainer
        OrcaColors.onAccent = scheme.onPrimary
        OrcaColors.error = scheme.error
    }

    val base = Typography()
    val typo = base.copy(
        bodyMedium = base.bodyMedium.copy(fontSize = 14.sp),
        bodySmall = base.bodySmall.copy(fontSize = 12.sp),
        labelMedium = base.labelMedium.copy(fontSize = 13.sp),
    )
    CompositionLocalProvider(
        LocalOrcaColors provides extra,
        LocalOrcaDark provides dark,
        LocalDeskColors provides deskPalette,
        LocalFrameColors provides framePalette,
    ) {
        MaterialTheme(colorScheme = scheme, typography = typo, content = content)
    }
}

val monoStyle = TextStyle(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, fontSize = 13.sp)
