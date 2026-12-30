package io.github.etherealvoyage.bazi.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import io.github.etherealvoyage.bazi.data.AppearanceMode

private val DefaultPalette = resolveBaziPalette(darkTheme = false)

val LocalBaziExtendedColors = staticCompositionLocalOf { DefaultPalette.extended }

object BaziTheme {
    val extendedColors: BaziExtendedColors
        @Composable get() = LocalBaziExtendedColors.current
}

@Composable
fun BaziTheme(
    appearanceMode: AppearanceMode,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (appearanceMode) {
        AppearanceMode.SYSTEM -> isSystemInDarkTheme()
        AppearanceMode.LIGHT -> false
        AppearanceMode.DARK -> true
    }
    val palette = remember(darkTheme) {
        resolveBaziPalette(darkTheme = darkTheme)
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            // 浅色顶栏为深青瓷釉色(#244F5E)，深色顶栏为玄青(#1B2831)，两种模式下状态栏文字均须为浅白色。
            controller.isAppearanceLightStatusBars = false
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    CompositionLocalProvider(
        LocalBaziExtendedColors provides palette.extended,
    ) {
        MaterialTheme(
            colorScheme = palette.colorScheme,
            content = content,
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
