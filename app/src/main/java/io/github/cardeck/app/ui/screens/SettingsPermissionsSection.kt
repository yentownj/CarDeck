@file:Suppress("DEPRECATION")
package io.github.cardeck.app.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.cardeck.app.R
import io.github.cardeck.app.perm.AppPermissions
import io.github.cardeck.app.shizuku.ShizukuState
import io.github.cardeck.app.shizuku.ShizukuTools
import io.github.cardeck.app.ui.components.CardeckGroupCard
import io.github.cardeck.app.ui.components.CardeckGroupedRow
import io.github.cardeck.app.ui.components.CardeckRowDivider
import io.github.cardeck.app.ui.components.CardeckSectionTitle
import io.github.cardeck.app.ui.components.cardeckUiColors

@Composable
internal fun ShizukuSection() {
    val context = LocalContext.current
    val c = cardeckUiColors()
    val state by ShizukuTools.status.collectAsStateWithLifecycle()

    val (statusText, fg, bg) = when (state) {
        ShizukuState.Ready -> Triple("已就绪", c.green, c.greenSoft)
        ShizukuState.NotGranted -> Triple("待授权", c.amber, c.amberSoft)
        ShizukuState.NotRunning -> Triple("未启动", c.amber, c.amberSoft)
        ShizukuState.NotInstalled -> Triple("未安装", c.muted, c.chip)
    }

    Column {
        CardeckSectionTitle("Shizuku 服务")
        CardeckGroupCard {
            CardeckGroupedRow(
                icon = Icons.Rounded.Shield,
                iconBg = c.blue,
                title = "Shizuku 授权",
                subtitle = state.hint(),
                trailingPill = Triple(statusText, fg, bg),
                showChevron = false,
            )
            if (state != ShizukuState.Ready) {
                Box(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 14.dp)) {
                    Button(
                        onClick = {
                            when (state) {
                                ShizukuState.NotInstalled -> ShizukuTools.openShizukuSite(context)
                                ShizukuState.NotRunning -> if (!ShizukuTools.openShizukuApp(context)) ShizukuTools.openShizukuSite(context)
                                ShizukuState.NotGranted -> ShizukuTools.requestPermissionIfNeeded()
                                ShizukuState.Ready -> Unit
                            }
                        },
                        shape = RoundedCornerShape(99.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = c.blue, contentColor = Color.White),
                        modifier = Modifier.fillMaxWidth().height(42.dp),
                    ) {
                        Text(
                            when (state) {
                                ShizukuState.NotInstalled -> stringResource(R.string.phone_install_shizuku)
                                ShizukuState.NotRunning -> stringResource(R.string.phone_start_shizuku_service)
                                else -> stringResource(R.string.phone_request_authorization)
                            },
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

private fun ShizukuState.hint(): String = when (this) {
    ShizukuState.Ready -> "免 Root 创建高德副屏与触控转发"
    ShizukuState.NotGranted -> "请点击授权以启用虚拟屏与触控"
    ShizukuState.NotRunning -> "请先启动 Shizuku 服务"
    ShizukuState.NotInstalled -> "安装后即可免 Root 使用完整车机功能"
}

@Composable
internal fun PermissionSettingsSection() {
    val context = LocalContext.current
    val c = cardeckUiColors()
    var version by remember { mutableIntStateOf(0) }
    val summary = remember(version) { AppPermissions.summary(context) }
    val missing = remember(version) { AppPermissions.missingRequired(context) }
    val shizukuState by ShizukuTools.status.collectAsStateWithLifecycle()

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) version++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { version++ }
    val carCallAccess = remember(version) { io.github.cardeck.app.iap2.Iap2InCallService.access(context) }
    val missingPhonePermissions = buildList {
        if (!carCallAccess.phoneState) add(Manifest.permission.READ_PHONE_STATE)
        if (!carCallAccess.callPhone) add(Manifest.permission.CALL_PHONE)
    }
    val notifAccess = remember(version) { io.github.cardeck.app.carui.MusicBridge.hasAccess(context) }
    val shizukuOk = shizukuState == ShizukuState.Ready
    val locOk = !summary.locationRequired || summary.location
    val readyCount = listOf(
        shizukuOk, summary.nearby, locOk, summary.overlay, summary.batteryWhitelisted, notifAccess, summary.autostart == true,
    ).count { it }
    val essentialsOk = missing.isEmpty() && shizukuOk

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // ---- Top readiness summary card ----
        CardeckGroupCard {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    Modifier.size(44.dp).clip(CircleShape)
                        .background(if (essentialsOk) c.greenSoft else c.amberSoft),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (essentialsOk) Icons.Rounded.Check else Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = if (essentialsOk) c.green else c.amber,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = if (essentialsOk) "核心权限已就绪（$readyCount/7）" else "仍有必需权限待开启",
                        color = c.text,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "免 Root · 保护系统完整性",
                        color = c.muted,
                        fontSize = 12.sp,
                    )
                }
                Text(
                    text = "刷新",
                    color = c.blue,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { version++ }.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
            if (missing.isNotEmpty()) {
                Box(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 14.dp)) {
                    Button(
                        onClick = {
                            val all = missing.flatMap { AppPermissions.perms(it).toList() }.distinct()
                            if (all.isNotEmpty()) launcher.launch(all.toTypedArray())
                        },
                        shape = RoundedCornerShape(99.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = c.blue, contentColor = Color.White),
                        modifier = Modifier.fillMaxWidth().height(42.dp),
                    ) {
                        Text(stringResource(R.string.phone_grant_missing_permissions), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // ---- Required permissions ----
        Column {
            CardeckSectionTitle("必需权限")
            CardeckGroupCard {
                CardeckGroupedRow(
                    icon = Icons.Rounded.Bluetooth,
                    iconBg = Color(0xFF5E5CE6),
                    title = "蓝牙与附近设备",
                    subtitle = "发现并自动握手车机",
                    trailingPill = if (summary.nearby) Triple("已授权", c.green, c.greenSoft) else Triple("去授权", c.amber, c.amberSoft),
                    showChevron = false,
                    onClick = {
                        if (!summary.nearby) launcher.launch(AppPermissions.perms(io.github.cardeck.app.perm.PermGroup.Nearby))
                        else AppPermissions.openAppDetails(context)
                    },
                )
                CardeckRowDivider()
                CardeckGroupedRow(
                    icon = Icons.Rounded.LocationOn,
                    iconBg = c.green,
                    title = "定位权限",
                    subtitle = "Wi-Fi 热点发现需要",
                    trailingPill = if (summary.location) Triple("已授权", c.green, c.greenSoft) else Triple("去授权", c.amber, c.amberSoft),
                    showChevron = false,
                    onClick = {
                        if (!summary.location) launcher.launch(AppPermissions.perms(io.github.cardeck.app.perm.PermGroup.Location))
                        else AppPermissions.openAppDetails(context)
                    },
                )
            }
        }

        // ---- Background & Cover HUD experience ----
        Column {
            CardeckSectionTitle("后台与外屏体验")
            CardeckGroupCard {
                CardeckGroupedRow(
                    icon = Icons.Rounded.Layers,
                    iconBg = c.amber,
                    title = "外屏显示（悬浮窗）",
                    subtitle = "合盖显示纯黑导航仪表兜底",
                    trailingPill = if (summary.overlay) Triple("已开启", c.green, c.greenSoft) else Triple("去开启", c.amber, c.amberSoft),
                    showChevron = false,
                    onClick = { AppPermissions.openOverlaySettings(context) },
                )
                CardeckRowDivider()
                CardeckGroupedRow(
                    icon = Icons.Rounded.BatteryChargingFull,
                    iconBg = c.green,
                    title = "忽略电池优化",
                    subtitle = "防止息屏后投屏会话被杀",
                    trailingPill = if (summary.batteryWhitelisted) Triple("已开启", c.green, c.greenSoft) else Triple("去开启", c.amber, c.amberSoft),
                    showChevron = false,
                    onClick = { AppPermissions.requestIgnoreBatteryOptimizations(context) },
                )
                CardeckRowDivider()
                CardeckGroupedRow(
                    icon = Icons.Rounded.Notifications,
                    iconBg = Color(0xFFFF2D55),
                    title = "通知使用权",
                    subtitle = "读取音乐封面与歌词信息",
                    trailingPill = if (notifAccess) Triple("已开启", c.green, c.greenSoft) else Triple("去开启", c.amber, c.amberSoft),
                    showChevron = false,
                    onClick = { io.github.cardeck.app.carui.MusicBridge.openAccessSettings(context) },
                )
                CardeckRowDivider()
                CardeckGroupedRow(
                    icon = Icons.Rounded.PowerSettingsNew,
                    iconBg = Color(0xFF64748B),
                    title = "自启动权限",
                    subtitle = "上车连蓝牙后自动唤醒",
                    trailingPill = when (summary.autostart) {
                        true -> Triple("已允许", c.green, c.greenSoft)
                        false -> Triple("被拦截", c.red, c.redSoft)
                        null -> Triple("去检查", c.muted, c.chip)
                    },
                    showChevron = false,
                    onClick = {
                        if (!AppPermissions.openAutostartSettings(context)) AppPermissions.openAppDetails(context)
                    },
                )
                CardeckRowDivider()
                CardeckGroupedRow(
                    icon = Icons.Rounded.Phone,
                    iconBg = c.blue,
                    title = "通话状态与拨号",
                    subtitle = "用于车机接听/控制电话",
                    trailingPill = if (missingPhonePermissions.isEmpty()) Triple("已授权", c.green, c.greenSoft) else Triple("去授权", c.muted, c.chip),
                    showChevron = false,
                    onClick = {
                        if (missingPhonePermissions.isEmpty()) AppPermissions.openAppDetails(context)
                        else launcher.launch(missingPhonePermissions.toTypedArray())
                    },
                )
                CardeckRowDivider()
                CardeckGroupedRow(
                    icon = Icons.Rounded.Mic,
                    iconBg = Color(0xFF5E5CE6),
                    title = "麦克风",
                    subtitle = "语音助手与通话使用",
                    trailingPill = if (summary.microphone) Triple("已授权", c.green, c.greenSoft) else Triple("去授权", c.muted, c.chip),
                    showChevron = false,
                    onClick = {
                        if (summary.microphone) AppPermissions.openAppDetails(context)
                        else launcher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                    },
                )
                CardeckRowDivider()
                CardeckGroupedRow(
                    icon = Icons.Rounded.Settings,
                    iconBg = Color(0xFF475569),
                    title = "打开系统应用详情",
                    onClick = { AppPermissions.openAppDetails(context) },
                )
            }
        }
    }
}
