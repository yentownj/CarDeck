@file:Suppress("DEPRECATION")   // 平台 API / 旧图标名已废弃但当前无替代，统一在此抑制
package io.github.cardeck.app.ui.screens

import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.cardeck.app.R
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.key
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.cardeck.app.session.CarLifeShortcutHost
import io.github.cardeck.app.session.CarWithSourceProvider
import io.github.cardeck.app.session.CarLifeSourcePolicy
import io.github.cardeck.app.session.CarDeckRepo
import io.github.cardeck.app.session.PairingEvidence
import io.github.cardeck.app.session.JoviCarLifeShortcut
import io.github.cardeck.app.session.StartupRequirements
import io.github.cardeck.app.session.HonorCarLifeShortcut
import io.github.cardeck.app.headunit.HeadUnitProfiles
import io.github.cardeck.app.settings.SettingsRevision
import io.github.cardeck.app.settings.SettingsStore
import io.github.cardeck.app.settings.InstrumentMusicMode
import io.github.cardeck.app.settings.FillAction
import io.github.cardeck.app.settings.HardwareVideoSupport
import io.github.cardeck.app.settings.VideoHardwareCapabilities
import io.github.cardeck.app.settings.fillAction
import io.github.cardeck.app.settings.ProjectionTarget
import io.github.cardeck.app.shizuku.ShizukuState
import io.github.cardeck.app.shizuku.ShizukuTools
import io.github.cardeck.app.ui.components.AdaptiveChoiceGroup
import io.github.cardeck.app.ui.components.CapsuleButton
import io.github.cardeck.app.ui.components.GlassPanel
import io.github.cardeck.app.ui.components.SectionLabel
import io.github.cardeck.app.ui.theme.AmberWarning
import io.github.cardeck.app.ui.theme.ElectricCyan
import io.github.cardeck.app.ui.theme.StrokeGlass
import io.github.cardeck.app.ui.theme.TextPrimary
import io.github.cardeck.app.ui.theme.TextSecondary

/**
 * 分辨率预设（**兜底用**）。实际分辨率以车机 `/info` 回报为准，手机回报实际
 * 编码尺寸后还会再覆盖一次；只有两者都拿不到时才落到这里。宽度均为偶数。
 */
private val FpsOptions = listOf(30, 60)


/* ---------- 分辨率 / 帧率 ---------- */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ResolutionSection() {
    val c = io.github.cardeck.app.ui.components.cardeckUiColors()
    var width by rememberSaveable { mutableStateOf(SettingsStore.videoWidth) }
    var height by rememberSaveable { mutableStateOf(SettingsStore.videoHeight) }
    var fps by rememberSaveable { mutableStateOf(SettingsStore.videoFps) }
    var videoCodec by rememberSaveable { mutableStateOf(SettingsStore.videoCodec) }
    var commonOpen by rememberSaveable { mutableStateOf(false) }
    var customOpen by rememberSaveable { mutableStateOf(false) }

    val commonPresets = listOf(
        Triple(800, 480, "老款 7 寸车机"),
        Triple(1024, 600, "常见 7–9 寸屏"),
        Triple(1280, 720, "主流 9 寸 16:9"),
        Triple(1600, 720, "20:9 宽屏"),
        Triple(1920, 720, "8:3 带鱼屏"),
        Triple(1920, 1080, "高清 10–15 寸 16:9"),
        Triple(2560, 1080, "21:9 超宽屏"),
    )
    val isDefaultAuto = width == SettingsStore.DEFAULT_VIDEO_WIDTH && height == SettingsStore.DEFAULT_VIDEO_HEIGHT
    val isCommon = !isDefaultAuto && commonPresets.any { it.first == width && it.second == height }
    val isCustom = !isDefaultAuto && !isCommon

    Column {
        io.github.cardeck.app.ui.components.CardeckSectionTitle("画面")
        io.github.cardeck.app.ui.components.CardeckGroupCard {
            Column(
                modifier = androidx.compose.ui.Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("兜底分辨率", color = c.text, style = MaterialTheme.typography.titleSmall)
                        Text("优先跟随车机回报", color = c.muted, style = MaterialTheme.typography.labelSmall)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        androidx.compose.foundation.layout.Box(
                            modifier = Modifier
                                .weight(1f)
                                .background(
                                    if (isDefaultAuto) c.blueSoft else c.chip,
                                    androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                                )
                                .clickable {
                                    width = SettingsStore.DEFAULT_VIDEO_WIDTH
                                    height = SettingsStore.DEFAULT_VIDEO_HEIGHT
                                    SettingsStore.videoWidth = width
                                    SettingsStore.videoHeight = height
                                }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("自动识别", color = if (isDefaultAuto) c.blue else c.muted, style = MaterialTheme.typography.labelMedium)
                        }
                        androidx.compose.foundation.layout.Box(
                            modifier = Modifier
                                .weight(1f)
                                .background(
                                    if (isCommon) c.blueSoft else c.chip,
                                    androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                                )
                                .clickable { commonOpen = true }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                if (isCommon) "${width}×${height}" else "常用…",
                                color = if (isCommon) c.blue else c.muted,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                        androidx.compose.foundation.layout.Box(
                            modifier = Modifier
                                .weight(1f)
                                .background(
                                    if (isCustom) c.blueSoft else c.chip,
                                    androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                                )
                                .clickable { customOpen = true }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                if (isCustom) "${width}×${height}" else "自定义…",
                                color = if (isCustom) c.blue else c.muted,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }
                HorizontalDivider(color = c.divider)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("界面缩放", color = c.text, style = MaterialTheme.typography.titleSmall)
                        Text("按屏幕分辨率自适应", color = c.muted, style = MaterialTheme.typography.labelSmall)
                    }
                    io.github.cardeck.app.ui.components.CardeckSegmentedControl(
                        options = listOf(
                            io.github.cardeck.app.carui.CarUiScale.COMPACT to "紧凑",
                            io.github.cardeck.app.carui.CarUiScale.STANDARD to "标准",
                            io.github.cardeck.app.carui.CarUiScale.LARGE to "放大",
                        ),
                        selected = io.github.cardeck.app.carui.CarUiSettings.uiScale,
                        onSelect = io.github.cardeck.app.carui.CarUiSettings::updateUiScale,
                    )
                }
                HorizontalDivider(color = c.divider)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("目标帧率", color = c.text, style = MaterialTheme.typography.titleSmall)
                    io.github.cardeck.app.ui.components.CardeckSegmentedControl(
                        options = listOf(30 to "30 fps（稳定省电）", 60 to "60 fps（高刷流畅）"),
                        selected = fps,
                        onSelect = { fps = it; SettingsStore.videoFps = it },
                    )
                }
                HorizontalDivider(color = c.divider)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("视频编码", color = c.text, style = MaterialTheme.typography.titleSmall)
                    io.github.cardeck.app.ui.components.CardeckSegmentedControl(
                        options = listOf("h264" to "H.264（兼容）", "hevc" to "HEVC（省带宽）"),
                        selected = videoCodec,
                        onSelect = { videoCodec = it; SettingsStore.videoCodec = it },
                    )
                    Text(stringResource(R.string.phone_hevc_fallback_hint), color = c.muted, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }

    if (commonOpen) {
        AlertDialog(
            onDismissRequest = { commonOpen = false },
            containerColor = c.card,
            title = { Text("常用分辨率", color = c.text) },
            text = {
                Column {
                    commonPresets.forEachIndexed { idx, (pw, ph, desc) ->
                        if (idx > 0) HorizontalDivider(color = c.divider)
                        val selected = width == pw && height == ph && !isDefaultAuto
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    width = pw; height = ph
                                    SettingsStore.videoWidth = pw
                                    SettingsStore.videoHeight = ph
                                    commonOpen = false
                                }
                                .padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text("${pw}×${ph}", color = c.text, style = MaterialTheme.typography.bodyMedium)
                                Text(desc, color = c.muted, style = MaterialTheme.typography.labelSmall)
                            }
                            if (selected) Text("✓", color = c.blue, style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { commonOpen = false }) { Text("取消", color = c.muted) }
            },
        )
    }

    if (customOpen) {
        var wText by rememberSaveable { mutableStateOf(width.toString()) }
        var hText by rememberSaveable { mutableStateOf(height.toString()) }
        AlertDialog(
            onDismissRequest = { customOpen = false },
            containerColor = c.card,
            title = { Text("自定义分辨率", color = c.text) },
            text = {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = wText,
                        onValueChange = { wText = it.filter(Char::isDigit).take(5) },
                        label = { Text("宽") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = hText,
                        onValueChange = { hText = it.filter(Char::isDigit).take(5) },
                        label = { Text("高") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val nw = wText.toIntOrNull()?.coerceAtLeast(320) ?: width
                    val nh = hText.toIntOrNull()?.coerceAtLeast(240) ?: height
                    width = nw; height = nh
                    SettingsStore.videoWidth = nw
                    SettingsStore.videoHeight = nh
                    customOpen = false
                }) { Text("保存", color = c.blue) }
            },
            dismissButton = {
                TextButton(onClick = { customOpen = false }) { Text("取消", color = c.muted) }
            },
        )
    }
}

@Composable
internal fun ScreenResourceSection() {
    var resourceLifecycle by rememberSaveable { mutableStateOf(SettingsStore.screenResourceLifecycle) }
    val profileLifecycle = remember(io.github.cardeck.app.settings.SettingsRevision.value) {
        io.github.cardeck.app.headunit.HeadUnitProfiles.current().useScreenResourceLifecycle
    }
    if (!profileLifecycle) {
        io.github.cardeck.app.ui.components.CardeckGroupCard {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                SwitchRow(
                    title = stringResource(R.string.phone_screen_ownership_setting),
                    subtitle = stringResource(R.string.phone_screen_ownership_hint),
                    checked = resourceLifecycle,
                    onCheckedChange = {
                        SettingsStore.screenResourceLifecycle = it
                        resourceLifecycle = SettingsStore.screenResourceLifecycle
                        CarDeckRepo.log("SCREEN-LIFECYCLE: 实验开关=${if (it) "开" else "关"}，下次连接生效")
                    },
                )
            }
        }
    }
}

internal fun audioFormatHint(codec: String): Int = when (codec) {
    "pcm" -> R.string.phone_audio_format_pcm_hint
    "aac" -> R.string.phone_audio_format_aac_hint
    else -> R.string.phone_audio_format_auto_hint
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AudioSection() {
    val c = io.github.cardeck.app.ui.components.cardeckUiColors()
    var ringtone by remember { mutableStateOf(SettingsStore.carRingtone) }
    var codec by rememberSaveable { mutableStateOf(SettingsStore.audioCodec) }
    var independentNavigationAudio by rememberSaveable { mutableStateOf(SettingsStore.independentNavigationAudio) }
    Column {
        io.github.cardeck.app.ui.components.CardeckSectionTitle("声音")
        io.github.cardeck.app.ui.components.CardeckGroupCard {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.phone_audio_format), color = c.text, style = MaterialTheme.typography.titleSmall)
                io.github.cardeck.app.ui.components.CardeckSegmentedControl(
                    options = listOf(
                        "auto" to stringResource(R.string.phone_automatic),
                        "pcm" to "PCM",
                        "aac" to "AAC",
                    ),
                    selected = codec,
                    onSelect = { codec = it; SettingsStore.audioCodec = it },
                )
                Text(stringResource(audioFormatHint(codec)), color = c.muted, style = MaterialTheme.typography.labelSmall)
            }
            io.github.cardeck.app.ui.components.CardeckRowDivider(insetStart = 14.dp)
            Column(Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                SwitchRow(
                    title = stringResource(R.string.phone_separate_navigation_audio_channel),
                    subtitle = stringResource(R.string.phone_navigation_audio_hint),
                    checked = independentNavigationAudio,
                    onCheckedChange = {
                        SettingsStore.independentNavigationAudio = it
                        independentNavigationAudio = it
                    },
                )
                HorizontalDivider(color = c.divider)
                SwitchRow(
                    title = stringResource(R.string.phone_car_ringtone),
                    subtitle = stringResource(R.string.phone_car_ringtone_hint),
                    checked = ringtone,
                    onCheckedChange = {
                        SettingsStore.carRingtone = it
                        ringtone = it
                    },
                )
            }
        }
    }
}


@Composable
fun CarSourceSection(
    startup: io.github.cardeck.app.session.StartupReadiness,
    onRefreshSetup: () -> Unit,
    connected: Boolean = false,
    title: String = stringResource(R.string.phone_2_choose_the_projection_source),
    compact: Boolean = false,
) {
    val ctx = LocalContext.current
    val current = startup.source
    val carWithProvider = startup.carWithSourceProvider
    val carWithLabel = carWithProvider?.label
    val shizukuState by ShizukuTools.status.collectAsStateWithLifecycle()
    val shizukuReadyForSwitches = shizukuState == ShizukuState.Ready
    val scope = rememberCoroutineScope()
    val connectedNow by androidx.compose.runtime.rememberUpdatedState(connected)
    fun selectSource(source: String) = scope.launch {
        if (connectedNow || source == "car_ui" && !ShizukuTools.verifyReady()) return@launch
        if (connectedNow || CarDeckRepo.hasCurrentSession || current != SettingsStore.carSource.takeIf { SettingsStore.carSourceSelected } ||
            source == "car_ui" && !ShizukuTools.isReady) return@launch
        if (source == "carwith" && StartupRequirements.carWithSourceProvider(ctx) == null) return@launch
        if (source != current) CarDeckRepo.clearVideoAssessment()
        SettingsStore.carSource = source
        io.github.cardeck.app.settings.SettingsRevision.bump()
        CarDeckRepo.log("STARTUP: 画面来源=$source，重新检查启动条件")
        onRefreshSetup()
    }
    if (compact) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionLabel(text = title)
            GlassPanel(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
                AdaptiveChoiceGroup(
                    hint = when {
                        connected -> stringResource(R.string.phone_disconnect_to_switch_projection_sources)
                        current == "system_carlife" -> stringResource(R.string.phone_carlife_wireless_instructions)
                        current == "carwith" && carWithLabel != null -> stringResource(R.string.phone_carwith_scaling_hint, carWithLabel)
                        current == "carwith" -> stringResource(R.string.phone_carwith_unavailable)
                        !shizukuReadyForSwitches -> stringResource(R.string.phone_hypercar_authorization_needed)
                        else -> stringResource(R.string.phone_hypercar_display_hint)
                    },
                    options = buildList {
                        add("car_ui" to stringResource(R.string.phone_hypercar_interface))
                        if (carWithLabel != null) add("carwith" to carWithLabel)
                        add("system_carlife" to "CarLife+")
                    },
                    selected = current,
                    onSelect = { selectSource(it) },
                    enabled = { source -> !connected && when (source) {
                        "car_ui" -> shizukuReadyForSwitches
                        else -> true
                    } },
                )
                if (current == "carwith" && carWithProvider == CarWithSourceProvider.Xiaomi) {
                    CarWithSettingsShortcut()
                }
                if (current == "system_carlife") {
                    SystemCarLifeSettingsShortcut(!connected, showJoviGuide = true)
                }
                if (current == "system_carlife" || current == "carwith" && carWithLabel != null) {
                    ProjectionFillSwitch(current, connected)
                    InstrumentMapSwitch(current, connected, shizukuState)
                }
                if (current == "car_ui" || current == "system_carlife" || current == "carwith" && carWithProvider != null) {
                    ProjectionControlSwitches(current, connected, shizukuReadyForSwitches, carWithProvider)
                }
            }
        }
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel(text = title)
        GlassPanel(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
            if (connected) {
                Text(stringResource(R.string.phone_disconnect_to_change_source), color = AmberWarning,
                    style = MaterialTheme.typography.bodySmall)
            }
            Text(stringResource(R.string.phone_hypercar_head_unit_interface), color = TextPrimary, style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(4.dp))
            Text(if (compact) stringResource(R.string.phone_hypercar_source_summary)
                else stringResource(R.string.phone_hypercar_source_details),
                color = TextSecondary, style = MaterialTheme.typography.bodySmall)
            if (current == "car_ui") {
                ProjectionControlSwitches(current, connected, shizukuReadyForSwitches)
            }
            Spacer(Modifier.height(8.dp))
            if (shizukuReadyForSwitches) {
                CapsuleButton(if (current == "car_ui") stringResource(R.string.phone_hypercar_interface_selected) else stringResource(R.string.phone_select_hypercar_interface),
                    onClick = { selectSource("car_ui") }, enabled = !connected,
                    modifier = Modifier.fillMaxWidth(), filled = current == "car_ui")
            } else {
                Text(when (shizukuState) {
                    ShizukuState.NotInstalled -> stringResource(R.string.phone_shizuku_setup_steps)
                    ShizukuState.NotRunning -> stringResource(R.string.phone_shizuku_start_instructions)
                    ShizukuState.NotGranted -> stringResource(R.string.phone_shizuku_grant_instructions)
                    ShizukuState.Ready -> stringResource(R.string.phone_authorized_refreshing_status)
                }, color = AmberWarning, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                CapsuleButton(when (shizukuState) {
                    ShizukuState.NotInstalled -> stringResource(R.string.phone_download_shizuku)
                    ShizukuState.NotRunning -> stringResource(R.string.phone_open_shizuku)
                    ShizukuState.NotGranted -> stringResource(R.string.phone_request_shizuku_authorization)
                    ShizukuState.Ready -> stringResource(R.string.phone_check_authorization_again)
                }, onClick = {
                    when (shizukuState) {
                        ShizukuState.NotInstalled -> ShizukuTools.openShizukuSite(ctx)
                        ShizukuState.NotRunning -> ShizukuTools.openShizukuApp(ctx)
                        ShizukuState.NotGranted -> ShizukuTools.requestPermissionIfNeeded()
                        ShizukuState.Ready -> onRefreshSetup()
                    }
                }, modifier = Modifier.fillMaxWidth(), enabled = !connected)
            }
            Spacer(Modifier.height(16.dp))
            HorizontalDivider(color = StrokeGlass.copy(alpha = 0.5f))
            Spacer(Modifier.height(16.dp))
            if (carWithLabel != null) {
                Text(stringResource(R.string.phone_carwith_mode, carWithLabel), color = TextPrimary, style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.phone_carwith_available_hint, carWithLabel), color = TextSecondary,
                    style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                CapsuleButton(if (current == "carwith") stringResource(R.string.phone_carwith_selected, carWithLabel)
                    else stringResource(R.string.phone_select_carwith, carWithLabel),
                    onClick = { selectSource("carwith") }, enabled = !connected,
                    modifier = Modifier.fillMaxWidth(), filled = current == "carwith")
                if (carWithProvider == CarWithSourceProvider.Xiaomi) CarWithSettingsShortcut()
                if (current == "carwith") {
                    ProjectionFillSwitch(current, connected)
                    InstrumentMapSwitch(current, connected, shizukuState)
                    ProjectionControlSwitches(current, connected, shizukuReadyForSwitches, carWithProvider)
                }
            } else if (current == "carwith") {
                Text(stringResource(R.string.phone_carwith_unavailable), color = AmberWarning,
                    style = MaterialTheme.typography.bodySmall)
            }
            if (carWithLabel != null || current == "carwith") {
                Spacer(Modifier.height(16.dp))
                HorizontalDivider(color = StrokeGlass.copy(alpha = 0.5f))
                Spacer(Modifier.height(16.dp))
            }
            Text(stringResource(R.string.phone_phone_carlife), color = TextPrimary, style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.phone_carlife_source_instructions),
                color = TextSecondary, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(8.dp))
            CapsuleButton(if (current == "system_carlife") stringResource(R.string.phone_carlife_selected) else stringResource(R.string.phone_select_carlife),
                onClick = { selectSource("system_carlife") }, enabled = !connected,
                modifier = Modifier.fillMaxWidth(), filled = current == "system_carlife")
            SystemCarLifeSettingsShortcut(!connected, showJoviGuide = true)
            if (current == "system_carlife") {
                ProjectionFillSwitch(current, connected)
                InstrumentMapSwitch(current, connected, shizukuState)
                ProjectionControlSwitches(current, connected, shizukuReadyForSwitches)
            }
            if (!compact) {
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.phone_authorization_refresh_hint), color = TextSecondary,
                    style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

internal class ShizukuSwitchState(saved: Boolean, connected: Boolean, shizukuReady: Boolean) {
    // Keep the user's opt-in across a temporary service stop without showing it as active.
    val checked = saved && shizukuReady
    val enabled = !connected && shizukuReady

    fun canChange(readyNow: Boolean, connectedNow: Boolean = false, sameSource: Boolean = true) =
        enabled && readyNow && !connectedNow && sameSource
}

internal fun instrumentMapHint(system: Boolean, connected: Boolean, permission: ShizukuState): Int = when (permission) {
    ShizukuState.NotInstalled -> R.string.phone_instrument_map_install_shizuku
    ShizukuState.NotRunning -> R.string.phone_instrument_map_start_shizuku
    ShizukuState.NotGranted -> R.string.phone_instrument_map_authorize_shizuku
    ShizukuState.Ready -> when {
        connected -> R.string.phone_instrument_map_disconnect
        system -> R.string.phone_system_instrument_map_hint
        else -> R.string.phone_instrument_map_hint
    }
}

@Composable
private fun ProjectionFillSwitch(source: String, connected: Boolean) {
    val revision = SettingsRevision.value
    var confirming by remember(source, connected, revision) { mutableStateOf(false) }
    fun change(enable: Boolean, confirmed: Boolean = false) {
        when (fillAction(source, SettingsStore.carSource, connected || CarDeckRepo.hasCurrentSession, enable, confirmed)) {
            FillAction.IGNORE -> return
            FillAction.CONFIRM -> confirming = true
            FillAction.ENABLE, FillAction.DISABLE -> {
                SettingsStore.projectionForceFill = enable
                SettingsRevision.bump()
            }
        }
    }
    SwitchRow(
        title = stringResource(R.string.phone_projection_force_fill),
        subtitle = stringResource(R.string.phone_projection_force_fill_hint),
        checked = remember(revision) { SettingsStore.projectionForceFill },
        enabled = !connected,
        onCheckedChange = { change(it) },
    )
    if (!confirming) return
    val support by produceState<HardwareVideoSupport?>(null, source, revision) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val selected = SettingsStore.targetCarMac
                val peer = PairingEvidence.assessmentReceiver(selected, SettingsStore.pairedCars)
                val display = peer?.let {
                    SettingsStore.assessmentDisplay(HeadUnitProfiles.selection().profile?.protocolProfileId,
                        it, selected.isNullOrBlank())
                }
                VideoHardwareCapabilities().projectionFillSupport(source, display)
            }.getOrDefault(HardwareVideoSupport.UNKNOWN)
        }
    }
    val warning = when (support) {
        null -> R.string.phone_checking
        HardwareVideoSupport.UNSUPPORTED -> R.string.phone_projection_fill_insufficient
        HardwareVideoSupport.UNGUARANTEED -> R.string.phone_projection_fill_limited
        HardwareVideoSupport.UNKNOWN -> R.string.phone_projection_fill_unknown
        HardwareVideoSupport.GUARANTEED -> R.string.phone_projection_fill_warning
    }
    AlertDialog(
        onDismissRequest = { confirming = false },
        title = { Text(stringResource(R.string.phone_projection_force_fill)) },
        text = { Text(stringResource(warning)) },
        confirmButton = {
            TextButton(enabled = support != null, onClick = {
                confirming = false
                change(true, confirmed = true)
            }) { Text(stringResource(R.string.phone_projection_fill_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = { confirming = false }) { Text(stringResource(R.string.phone_cancel)) }
        },
    )
}

@Composable
private fun InstrumentMapSwitch(source: String, connected: Boolean, shizukuState: ShizukuState) {
    val shizukuReady = shizukuState == ShizukuState.Ready
    val scope = rememberCoroutineScope()
    val connectedNow by androidx.compose.runtime.rememberUpdatedState(connected)
    val system = source == "system_carlife"
    val saved = remember(source, SettingsRevision.value) {
        if (system) SettingsStore.systemCarLifeInstrumentMap else SettingsStore.carWithInstrumentMap
    }
    val state = ShizukuSwitchState(saved, connected, shizukuReady)
    SwitchRow(
        title = stringResource(R.string.phone_instrument_map),
        subtitle = stringResource(instrumentMapHint(system, connected, shizukuState)),
        dimDisabledSubtitle = false,
        checked = state.checked,
        enabled = state.enabled,
        onCheckedChange = {
            scope.launch {
                if (!state.canChange(ShizukuTools.verifyReady(), connectedNow || CarDeckRepo.hasCurrentSession,
                        source == SettingsStore.carSource)) return@launch
                if (system) SettingsStore.systemCarLifeInstrumentMap = it else SettingsStore.carWithInstrumentMap = it
                SettingsRevision.bump()
            }
        },
    )
}

@Composable
private fun InstrumentMusicOptions(connected: Boolean) {
    val saved = remember(SettingsRevision.value) { SettingsStore.instrumentMusicMode }
    AdaptiveChoiceGroup(
        title = stringResource(R.string.phone_instrument_music),
        hint = stringResource(R.string.phone_instrument_music_hint),
        options = listOf(
            InstrumentMusicMode.Standard to stringResource(R.string.phone_instrument_standard),
            InstrumentMusicMode.Lyrics to stringResource(R.string.phone_instrument_lyrics),
            InstrumentMusicMode.Mixed to stringResource(R.string.phone_instrument_mixed),
        ),
        selected = saved, enabled = { !connected },
        onSelect = {
            if (it != saved && !CarDeckRepo.hasCurrentSession && SettingsStore.projectionTarget == ProjectionTarget.CarPlay) {
                SettingsStore.instrumentMusicMode = it
                SettingsRevision.bump()
            }
        },
    )
}

@Composable
private fun ProjectionControlSwitches(source: String, connected: Boolean, shizukuReady: Boolean,
                            provider: CarWithSourceProvider? = null) {
    val scope = rememberCoroutineScope()
    val connectedNow by androidx.compose.runtime.rememberUpdatedState(connected)
    val self = source == "car_ui"
    if (SettingsStore.projectionTarget == ProjectionTarget.CarPlay) {
        Spacer(Modifier.height(if (self) 12.dp else 2.dp))
        InstrumentMusicOptions(connected)
    }
    if (self) {
        val saved = remember(SettingsRevision.value) { SettingsStore.shortVideoKeys }
        SwitchRow(
            title = stringResource(R.string.phone_short_video_keys),
            subtitle = stringResource(R.string.phone_short_video_keys_hint),
            dimDisabledSubtitle = false,
            checked = saved,
            enabled = !connected && (saved || shizukuReady),
            onCheckedChange = { enable ->
                scope.launch {
                    if (enable && !ShizukuTools.verifyReady()) return@launch
                    if (connectedNow || CarDeckRepo.hasCurrentSession || source != SettingsStore.carSource) return@launch
                    SettingsStore.shortVideoKeys = enable
                    SettingsRevision.bump()
                }
            },
        )
    }
    val carPlus = source == "carwith" && provider == CarWithSourceProvider.Oppo
    val xiaomi = source == "carwith" && provider == CarWithSourceProvider.Xiaomi
    val profile = remember(SettingsRevision.value) { HeadUnitProfiles.selection().profile?.id }
    if ((carPlus || xiaomi) && profile == null) return
    var saved by remember(source, provider, profile) {
        mutableStateOf(when {
            self -> SettingsStore.selfCallAudio
            carPlus -> SettingsStore.carPlusCallAudio(checkNotNull(profile))
            xiaomi -> SettingsStore.xiaomiCallAudio(checkNotNull(profile))
            source == "carwith" -> true
            else -> SettingsStore.systemCarLifeCallAudio
        })
    }
    val state = ShizukuSwitchState(saved, connected, shizukuReady)
    if (source != "carwith" || carPlus || xiaomi) SwitchRow(
        title = stringResource(when {
            self -> R.string.phone_hypercar_calls
            carPlus -> R.string.phone_carplus_calls
            xiaomi -> R.string.phone_xiaomi_calls
            else -> R.string.phone_carlife_calls_experimental
        }),
        subtitle = stringResource(when {
            !shizukuReady -> R.string.phone_calls_require_shizuku
            self -> R.string.phone_hypercar_calls_hint
            carPlus || xiaomi -> R.string.phone_carplus_calls_hint
            else -> R.string.phone_carlife_calls_hint
        }),
        checked = state.checked,
        onCheckedChange = {
            // The service may stop between the last readiness refresh and this tap.
            scope.launch {
                if (!state.canChange(ShizukuTools.verifyReady(), connectedNow || CarDeckRepo.hasCurrentSession,
                        source == SettingsStore.carSource)) return@launch
                when {
                    self -> SettingsStore.selfCallAudio = it
                    carPlus || xiaomi -> {
                        if (profile == null || profile != HeadUnitProfiles.selection().profile?.id) return@launch
                        if (xiaomi) SettingsStore.setXiaomiCallAudio(profile, it)
                        else SettingsStore.setCarPlusCallAudio(profile, it)
                    }
                    else -> SettingsStore.systemCarLifeCallAudio = it
                }
                saved = it
            }
        },
        enabled = state.enabled,
    )
}

@Composable
internal fun SystemCarLifeSettingsShortcut(enabled: Boolean, showFallback: Boolean = false, filled: Boolean = true,
                                           showJoviGuide: Boolean = false) {
    val context = LocalContext.current
    val host = remember(context) { CarLifeShortcutHost.detect(context) }
    if (host == null && !showFallback && StartupRequirements.systemCarLifePackage(context) == null) return
    var manualHint by rememberSaveable { mutableStateOf<Int?>(null) }
    val label = when (host) {
        CarLifeShortcutHost.Jovi -> R.string.phone_open_jovi_wireless
        CarLifeShortcutHost.Honor -> R.string.phone_open_honor_wireless
        null -> R.string.phone_open_vehicle_connectivity
    }
    if (showJoviGuide && host == CarLifeShortcutHost.Jovi) {
        Text(stringResource(R.string.phone_jovi_bluetooth_help), color = TextSecondary,
            style = MaterialTheme.typography.bodySmall)
    }
    CapsuleButton(stringResource(label), onClick = {
        val hint = when (host) {
            CarLifeShortcutHost.Jovi -> when (JoviCarLifeShortcut.open(context).also {
                if (showJoviGuide) CarDeckRepo.log("SYSTEM-CARLIFE: user_entry=jovi page=${it ?: "manual"}")
            }) {
                JoviCarLifeShortcut.Page.Wireless -> null
                JoviCarLifeShortcut.Page.Settings -> R.string.phone_jovi_wireless_instructions
                null -> {
                    manualHint = R.string.phone_jovi_wireless_manually
                    null
                }
            }
            CarLifeShortcutHost.Honor -> {
                val route = HonorCarLifeShortcut.open(context)
                CarDeckRepo.log("SYSTEM-CARLIFE: user_entry=honor opened=${route != null} " +
                    "route=${route?.let { it.activityName ?: it.action } ?: "manual"}")
                if (route != null) R.string.phone_honor_wireless_instructions
                else {
                    manualHint = R.string.phone_honor_wireless_manually
                    null
                }
            }
            null -> if (StartupRequirements.openSystemCarLife(context)) null
                else R.string.phone_open_wireless_carlife_manually
        }
        if (hint != null) {
            android.widget.Toast.makeText(context, hint, android.widget.Toast.LENGTH_LONG).show()
        }
    }, enabled = enabled, modifier = Modifier.fillMaxWidth(), filled = filled)
    // An installed APK does not identify the CMD listener. Never switch engines automatically.
    if (host == CarLifeShortcutHost.Honor && remember(context) {
            StartupRequirements.launcher(context, HonorCarLifeShortcut.BAIDU) != null
        }) {
        CapsuleButton(stringResource(R.string.phone_open_baidu_carlife), onClick = {
            val opened = StartupRequirements.openLauncher(context, HonorCarLifeShortcut.BAIDU)
            CarDeckRepo.log("SYSTEM-CARLIFE: user_entry=baidu opened=$opened")
            if (!opened) manualHint = R.string.phone_open_wireless_carlife_manually
        }, enabled = enabled, modifier = Modifier.fillMaxWidth(), filled = false)
    }
    manualHint?.let { hint ->
        AlertDialog(
            onDismissRequest = { manualHint = null },
            title = { Text(stringResource(R.string.phone_wireless_carlife_manual_title)) },
            text = { Text(stringResource(hint)) },
            confirmButton = {
                TextButton(onClick = { manualHint = null }) { Text(stringResource(R.string.phone_done)) }
            },
        )
    }
}

@Composable
internal fun CarWithSettingsShortcut() {
    val ctx = LocalContext.current
    TextButton(onClick = {
        val intent = android.content.Intent().setClassName(
            io.github.cardeck.app.session.StartupRequirements.CARWITH_PACKAGE,
            "com.carwith.launcher.settings.phone.UCarScreenSettingsActivity",
        )
        try {
            ctx.startActivity(intent)
        } catch (_: android.content.ActivityNotFoundException) {
            android.widget.Toast.makeText(ctx, ctx.getString(R.string.phone_carwith_shortcut_unavailable),
                android.widget.Toast.LENGTH_LONG).show()
        } catch (_: SecurityException) {
            android.widget.Toast.makeText(ctx, ctx.getString(R.string.phone_carwith_shortcut_blocked),
                android.widget.Toast.LENGTH_LONG).show()
        }
    }) {
        Text(stringResource(R.string.phone_open_carwith_settings), color = ElectricCyan)
    }
}
