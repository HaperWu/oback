package io.github.haperwu.oback.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import io.github.haperwu.oback.core.ObTheme
import io.github.haperwu.oback.ui.md3.Md3SettingsScreen
import io.github.haperwu.oback.ui.miuix.MiuixSettingsScreen
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController

/** MD3 品牌主色（与模块图标同色系）。 */
private val BrandPrimary = Color(0xFF2A5A9E)
private val BrandSecondary = Color(0xFF2A9E6B)

/**
 * OBack 双主题引擎。
 *
 * 设置页只有一份状态模型（[ObSettingsState]），这里按当前风格选择渲染层：
 *
 * - [ObTheme.STYLE_MD3]：Material 3（MaterialTheme + Material You 动态取色）。
 * - [ObTheme.STYLE_MIUIX]：Miuix 0.9.5-rc01（MiuixTheme + ThemeController）。
 *
 * 切换风格只会改变这个 `when` 的分支，Compose 重组即刻完成，
 * **不需要重启 Activity，也不需要重启 SystemUI**。
 */
@Composable
fun ObThemeRoot(state: ObSettingsState) {
    when (state.themeStyle) {
        ObTheme.STYLE_MIUIX -> {
            val controller = remember { ThemeController(ColorSchemeMode.System) }
            MiuixTheme(controller = controller) {
                MiuixSettingsScreen(state)
            }
        }

        else -> Md3ThemeRoot(state)
    }
}

/**
 * MD3 主题根节点。
 *
 * Android 12+ 使用系统动态取色（Material You），低版本回退到模块品牌色。
 */
@Composable
private fun Md3ThemeRoot(state: ObSettingsState) {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    val colorScheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)

        dark -> darkColorScheme(primary = BrandPrimary, secondary = BrandSecondary)

        else -> lightColorScheme(primary = BrandPrimary, secondary = BrandSecondary)
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography(),
        shapes = Shapes()
    ) {
        Md3SettingsScreen(state)
    }
}
