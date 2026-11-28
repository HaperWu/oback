package io.github.haperwu.oback.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.haperwu.oback.R
import io.github.haperwu.oback.core.ObConfig

/**
 * 「自定义 Shell」执行身份的可选项（与 [ObConfig.IDENTITY_*] 一一对应）。
 *
 * 两套主题（Material 3 / Miuix）共用同一份文案与顺序。
 */
@Composable
fun identityLabels(): List<String> = listOf(
    stringResource(R.string.identity_systemui),
    stringResource(R.string.identity_user),
    stringResource(R.string.identity_root)
)
