package io.github.cardeck.app.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.PriorityHigh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.cardeck.app.R
import io.github.cardeck.app.core.LinkState
import io.github.cardeck.app.core.SessionSnapshot
import io.github.cardeck.app.core.localizedStatus
import io.github.cardeck.app.headunit.HeadUnitProfiles
import io.github.cardeck.app.perm.PermGroup
import io.github.cardeck.app.perm.PermissionSummary
import io.github.cardeck.app.session.StartupReadiness
import io.github.cardeck.app.settings.SettingsRevision
import io.github.cardeck.app.settings.SettingsStore
import io.github.cardeck.app.ui.components.CapsuleButton
import io.github.cardeck.app.ui.components.GlassSwitch
import io.github.cardeck.app.ui.components.LocalFloatingNavBarClearance
import io.github.cardeck.app.ui.components.PermissionChecklistCard
import io.github.cardeck.app.ui.theme.LocalAppPalette

/**
 * Clean, distraction-free CarDeck phone Home screen:
 * Brand header + single prominent Hero connection card + 3 compact readiness chips
 * (Shizuku / 蓝牙·定位 / 外屏显示) + 2 symmetrical quick toggles (自动连接 / 外屏仪表).
 */
@Composable
fun HomeScreen(
    startup: StartupReadiness,
    onRefreshSetup: () -> Unit,
    snapshot: SessionSnapshot,
    onStart: () -> Unit,
    onMakeDiscoverable: (() -> Unit)?,
    onStop: () -> Unit,
    onToggleAutoConnect: (Boolean) -> Unit,
    onRequestDegradedPermission: () -> Unit,
    permissions: PermissionSummary,
    locationServiceOn: Boolean,
    onRequestPermission: (PermGroup) -> Unit,
    onRequestAllPermissions: () -> Unit,
    onOpenOverlay: () -> Unit,
    onBatteryOptimization: () -> Unit,
    onAutostart: () -> Unit,
    onOpenShizukuSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val pal = LocalAppPalette.current
    val dark = pal.dark
    val revision = SettingsRevision.value
    val autoConnect = remember(revision) { SettingsStore.autoConnect }
    val coverHudEnabled = remember(revision) { SettingsStore.coverHudEnabled }
    val selection = remember(revision) { HeadUnitProfiles.selection() }
    val profileLabel = selection.displayLabel(context)
    val startBlockReason = (listOfNotNull(selection.blockReason(context)) +
        startup.manualIssues.map { it.localizedStatus(context) })
        .joinToString(stringResource(R.string.phone_issue_separator))

    val link = snapshot.link
    val connected = link is LinkState.Connected
    val negotiating = link is LinkState.Negotiating
    val stopping = link is LinkState.Stopping
    val shizukuReady = io.github.cardeck.app.shizuku.ShizukuTools.currentGrant != null
    val btLocReady = permissions.nearby && (!permissions.locationRequired || (permissions.location && locationServiceOn))
    val overlayReady = permissions.overlay
    val allChipsReady = shizukuReady && btLocReady && overlayReady

    val cardBg = if (dark) Color(0xFF161920) else Color.White
    val borderCol = if (dark) Color(0x14FFFFFF) else Color(0x120F172A)
    val mutedCol = pal.secondaryText
    val blue = pal.accent
    val green = pal.success
    val amber = pal.warning
    val red = pal.error

    val heroBrush = remember(dark, connected, negotiating) {
        when {
            connected -> if (dark) {
                Brush.linearGradient(listOf(Color(0xFF0D2E2B), Color(0xFF10233D), Color(0xFF090D14)))
            } else {
                Brush.linearGradient(listOf(Color(0xFFE2F6EC), Color(0xFFE7F1FD), Color.White))
            }
            else -> if (dark) {
                Brush.linearGradient(listOf(Color(0xFF132238), Color(0xFF0D131F), Color(0xFF090B10)))
            } else {
                Brush.linearGradient(listOf(Color(0xFFE7F0FB), Color(0xFFF7FAFF), Color.White))
            }
        }
    }

    val pulse = rememberInfiniteTransition(label = "hero_pulse")
    val pulseScale by pulse.animateFloat(
        initialValue = 1f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(tween(1300), RepeatMode.Reverse),
        label = "pulse_scale",
    )
    val pulseAlpha by pulse.animateFloat(
        initialValue = 0.42f,
        targetValue = 0.10f,
        animationSpec = infiniteRepeatable(tween(1300), RepeatMode.Reverse),
        label = "pulse_alpha",
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // ---- Top Brand Header ----
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text("CarDeck", color = pal.text, fontSize = 26.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp)
                Text(
                    if (connected) "● 投屏会话运行中" else "无线车机伴侣",
                    color = if (connected) green else mutedCol,
                    fontSize = 12.sp,
                )
            }
            Row(
                Modifier
                    .clip(RoundedCornerShape(99.dp))
                    .background(cardBg)
                    .border(1.dp, borderCol, RoundedCornerShape(99.dp))
                    .clickable(onClick = onOpenShizukuSettings)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    Modifier.size(7.dp)
                        .clip(CircleShape)
                        .background(if (allChipsReady || connected) green else amber),
                )
                Text(
                    when {
                        connected -> "已连接"
                        allChipsReady -> "已就绪"
                        else -> "待授权"
                    },
                    color = if (allChipsReady || connected) green else amber,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        // ---- Hero Connection Card ----
        Column(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(heroBrush)
                .border(1.dp, borderCol, RoundedCornerShape(28.dp))
                .padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(88.dp), contentAlignment = Alignment.Center) {
                if (!connected) {
                    Box(
                        Modifier.size(84.dp)
                            .scale(if (negotiating) pulseScale else 1.04f)
                            .clip(CircleShape)
                            .background(blue.copy(alpha = if (negotiating) pulseAlpha else 0.16f)),
                    )
                }
                Box(
                    Modifier.size(64.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            if (connected) Brush.linearGradient(listOf(green, blue))
                            else Brush.linearGradient(listOf(blue, Color(0xFF2563EB))),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (connected) Icons.Rounded.Check else Icons.Rounded.DirectionsCar,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(32.dp),
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            val heroTitle = when (link) {
                is LinkState.Connected -> link.carName.ifBlank { profileLabel }
                is LinkState.Negotiating -> link.step.ifBlank { "正在连接车机…" }
                is LinkState.Stopping -> "正在断开…"
                is LinkState.Failed -> link.reason.ifBlank { "连接失败" }
                else -> "等待连接车机"
            }
            val heroSubtitle = when (link) {
                is LinkState.Connected -> "无线连接稳定 · CarPlay 仪表盘模式"
                is LinkState.Negotiating -> "请保持蓝牙与 Wi-Fi 开启"
                is LinkState.Failed -> "点击下方按钮重试"
                else -> profileLabel
            }

            Text(
                heroTitle,
                color = pal.text,
                fontSize = 19.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                heroSubtitle,
                color = mutedCol,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            // Compact live metrics when connected
            if (link is LinkState.Connected) {
                val pipe = snapshot.pipeline
                Spacer(Modifier.height(18.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HeroMetric(
                        value = pipe.displaySize?.ifBlank { null } ?: "1280×720",
                        label = "分辨率",
                        dark = dark,
                        modifier = Modifier.weight(1f),
                    )
                    HeroMetric(
                        value = if (pipe.writtenFrames > 0) "${pipe.writtenFrames} 帧" else "稳定",
                        label = "画面推流",
                        dark = dark,
                        modifier = Modifier.weight(1f),
                    )
                    HeroMetric(
                        value = if (selection.profile?.id == "wireless_carplay_box_bt") "HFT" else "CarPlay",
                        label = "音频通道",
                        dark = dark,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            Spacer(Modifier.height(20.dp))

            if (connected || negotiating || stopping) {
                Button(
                    onClick = onStop,
                    enabled = !stopping,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(99.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = red, contentColor = Color.White),
                ) {
                    Text(if (stopping) "正在断开…" else "断开连接", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            } else {
                val canStart = startup.manualReady && selection.profile != null
                Button(
                    onClick = onStart,
                    enabled = canStart,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(99.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = blue,
                        contentColor = Color.White,
                        disabledContainerColor = blue.copy(alpha = 0.35f),
                        disabledContentColor = Color.White.copy(alpha = 0.7f),
                    ),
                ) {
                    Text("开始连接", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
                if (!canStart && startBlockReason.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(startBlockReason, color = amber, fontSize = 12.sp, textAlign = TextAlign.Center)
                }
                if (onMakeDiscoverable != null) {
                    TextButton(onClick = onMakeDiscoverable) {
                        Text("车机搜不到手机？点此开启可发现", color = mutedCol, fontSize = 12.sp)
                    }
                }
            }
        }

        // ---- 3 Compact Readiness Chips ----
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ReadinessChip(
                label = "Shizuku",
                ready = shizukuReady,
                cardBg = cardBg,
                borderCol = borderCol,
                green = green,
                amber = amber,
                textCol = pal.text,
                onClick = onOpenShizukuSettings,
                modifier = Modifier.weight(1f),
            )
            ReadinessChip(
                label = "蓝牙·定位",
                ready = btLocReady,
                cardBg = cardBg,
                borderCol = borderCol,
                green = green,
                amber = amber,
                textCol = pal.text,
                onClick = { onRequestAllPermissions() },
                modifier = Modifier.weight(1f),
            )
            ReadinessChip(
                label = "外屏显示",
                ready = overlayReady,
                cardBg = cardBg,
                borderCol = borderCol,
                green = green,
                amber = amber,
                textCol = pal.text,
                onClick = onOpenOverlay,
                modifier = Modifier.weight(1f),
            )
        }

        // ---- 2 Symmetrical Quick Toggle Cards ----
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuickToggleCard(
                title = "自动连接",
                subtitle = "上车连蓝牙后启动",
                checked = autoConnect,
                enabled = startup.automaticReady || autoConnect,
                onCheckedChange = onToggleAutoConnect,
                cardBg = cardBg,
                borderCol = borderCol,
                textCol = pal.text,
                mutedCol = mutedCol,
                modifier = Modifier.weight(1f),
            )
            QuickToggleCard(
                title = "外屏仪表",
                subtitle = "合盖显示外屏导航",
                checked = coverHudEnabled,
                enabled = true,
                onCheckedChange = { SettingsStore.coverHudEnabled = it },
                cardBg = cardBg,
                borderCol = borderCol,
                textCol = pal.text,
                mutedCol = mutedCol,
                modifier = Modifier.weight(1f),
            )
        }

        // Show full setup checklist ONLY when something required for first-run is missing.
        if (!startup.manualReady) {
            PermissionChecklistCard(
                summary = permissions,
                selfDrawn = startup.source == "car_ui",
                locationServiceOn = locationServiceOn,
                onRequest = onRequestPermission,
                onRequestAll = onRequestAllPermissions,
                onOpenOverlay = onOpenOverlay,
                onBattery = onBatteryOptimization,
                onAutostart = onAutostart,
                onNotificationAccess = {
                    io.github.cardeck.app.carui.MusicBridge.openAccessSettings(context)
                },
            )
            CarSourceSection(
                startup = startup,
                onRefreshSetup = onRefreshSetup,
                connected = connected || negotiating,
            )
            if (!startup.bluetoothEnabled) {
                CapsuleButton(
                    "打开蓝牙设置",
                    onClick = {
                        runCatching { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
                            .recoverCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    filled = false,
                )
            }
            if (!startup.wifiEnabled) {
                CapsuleButton(
                    "打开 Wi-Fi 设置",
                    onClick = {
                        runCatching { context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) }
                            .recoverCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    filled = false,
                )
            }
        }

        Spacer(Modifier.height(10.dp + LocalFloatingNavBarClearance.current))
    }
}

@Composable
private fun HeroMetric(value: String, label: String, dark: Boolean, modifier: Modifier = Modifier) {
    val pal = LocalAppPalette.current
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (dark) Color(0x16FFFFFF) else Color(0x100F172A))
            .padding(vertical = 10.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, color = pal.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text(label, color = pal.secondaryText, fontSize = 11.sp, maxLines = 1)
    }
}

@Composable
private fun ReadinessChip(
    label: String,
    ready: Boolean,
    cardBg: Color,
    borderCol: Color,
    green: Color,
    amber: Color,
    textCol: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(cardBg)
            .border(1.dp, borderCol, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 11.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(
            imageVector = if (ready) Icons.Rounded.Check else Icons.Rounded.PriorityHigh,
            contentDescription = null,
            tint = if (ready) green else amber,
            modifier = Modifier.size(16.dp),
        )
        Text(label, color = textCol, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

@Composable
private fun QuickToggleCard(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    cardBg: Color,
    borderCol: Color,
    textCol: Color,
    mutedCol: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(cardBg)
            .border(1.dp, borderCol, RoundedCornerShape(20.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, color = textCol, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            GlassSwitch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
        }
        Text(subtitle, color = mutedCol, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
