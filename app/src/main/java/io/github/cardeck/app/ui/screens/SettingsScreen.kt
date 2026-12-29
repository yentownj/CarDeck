@file:Suppress("DEPRECATION")
package io.github.cardeck.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.cardeck.app.BuildConfig
import io.github.cardeck.app.R
import io.github.cardeck.app.carui.CarUiSettings
import io.github.cardeck.app.headunit.ElectricVehicleProfile
import io.github.cardeck.app.headunit.HeadUnitProfiles
import io.github.cardeck.app.session.StartupReadiness
import io.github.cardeck.app.settings.AppThemeMode
import io.github.cardeck.app.settings.ProjectionTarget
import io.github.cardeck.app.settings.SettingsRevision
import io.github.cardeck.app.settings.SettingsStore
import io.github.cardeck.app.ui.components.GlassPanel
import io.github.cardeck.app.ui.components.GlassSwitch
import io.github.cardeck.app.ui.components.LocalFloatingNavBarClearance
import io.github.cardeck.app.ui.theme.LocalAppPalette
import io.github.cardeck.app.ui.theme.StrokeGlass
import io.github.cardeck.app.ui.theme.TextPrimary
import io.github.cardeck.app.ui.theme.TextSecondary
import io.github.cardeck.app.update.UpdateCenter

private enum class SettingsPage(@androidx.annotation.StringRes val title: Int) {
    Main(R.string.phone_settings),
    Display(R.string.phone_display_and_sound),
    Permissions(R.string.phone_permissions_and_background),
    Advanced(R.string.phone_advanced_settings),
    Diagnostics(R.string.phone_diagnostics),
    About(R.string.phone_about),
    Developer(R.string.phone_developer_menu);

    val parent: SettingsPage get() = Main
}

/** Standalone bottom-tab screen for "我的车机" (replaces Diagnostics in the center tab slot). */
@Composable
fun MyCarTab(
    startup: StartupReadiness,
    modifier: Modifier = Modifier,
    linkConnected: Boolean = false,
) {
    val pal = LocalAppPalette.current
    val dark = pal.dark
    val cardBg = if (dark) Color(0xFF161920) else Color.White
    val borderCol = if (dark) Color(0x14FFFFFF) else Color(0x120F172A)
    val revision = SettingsRevision.value
    val target = remember(revision) { SettingsStore.projectionTarget }
    val coverHudEnabled = remember(revision) { SettingsStore.coverHudEnabled }

    var showPicker by rememberSaveable { mutableStateOf(false) }
    var electricProfile by rememberSaveable { mutableStateOf<String?>(null) }
    var showCarUi by rememberSaveable { mutableStateOf(false) }
    val isSelfRenderedUi = startup.source == "car_ui"

    BackHandler(enabled = showPicker || electricProfile != null || showCarUi) {
        when {
            electricProfile != null -> electricProfile = null
            showPicker -> showPicker = false
            showCarUi -> showCarUi = false
        }
    }

    if (showPicker && electricProfile == null) {
        HeadUnitPickerScreen(
            connected = linkConnected,
            modifier = modifier,
            onOpenElectricVehicle = { electricProfile = it.name },
            onClose = { showPicker = false },
        )
        return
    }

    Column(modifier = modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp)) {
        if (showCarUi) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    Modifier.clip(RoundedCornerShape(99.dp))
                        .clickable { showCarUi = false }
                        .padding(end = 10.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.ChevronLeft, null, tint = pal.accent, modifier = Modifier.size(22.dp))
                    Text("返回", color = pal.accent, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                }
                Text("车机界面偏好", color = pal.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            }
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                var showProjectionApps by rememberSaveable { mutableStateOf(false) }
                CarUiSection()
                GlassPanel(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                    SettingsMenuItem(
                        stringResource(R.string.phone_projection_apps),
                        stringResource(R.string.phone_selected_apps_count, CarUiSettings.projectionPackages.size),
                    ) { showProjectionApps = true }
                }
                if (showProjectionApps) {
                    ProjectionAppsDialog { showProjectionApps = false }
                }
                VoiceAssistantSettingsSection()
                Spacer(Modifier.height(10.dp + LocalFloatingNavBarClearance.current))
            }
        } else if (electricProfile != null) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    Modifier.clip(RoundedCornerShape(99.dp))
                        .clickable { electricProfile = null }
                        .padding(end = 10.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.ChevronLeft, null, tint = pal.accent, modifier = Modifier.size(22.dp))
                    Text("返回", color = pal.accent, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                }
                Text(stringResource(R.string.phone_electric_vehicles), color = pal.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            }
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                when (ElectricVehicleProfile.entries.firstOrNull { it.name == electricProfile } ?: ElectricVehicleProfile.Yadea) {
                    ElectricVehicleProfile.Yadea -> ElectricVehicleSettings(target == ProjectionTarget.Yadea, linkConnected)
                }
                Spacer(Modifier.height(10.dp + LocalFloatingNavBarClearance.current))
            }
        } else {
            Text(
                stringResource(R.string.phone_my_head_unit),
                color = pal.text,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp).padding(bottom = 8.dp),
            )
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                HeadUnitSection(
                    target = target,
                    connected = linkConnected && target != ProjectionTarget.Yadea,
                    onOpenPicker = { showPicker = true },
                )
                if (isSelfRenderedUi) {
                    SettingsGroupCard(cardBg, borderCol) {
                        GroupedSettingsRow(
                            icon = Icons.Rounded.Apps,
                            iconBg = Color(0xFF30D158),
                            title = "车机界面偏好",
                            subtitle = "CarPlay 风格 · 默认导航 · 音乐 · 左右舵",
                            onClick = { showCarUi = true },
                        )
                    }
                }
                if (target != ProjectionTarget.Browser) TargetCarSection()
                Spacer(Modifier.height(10.dp + LocalFloatingNavBarClearance.current))
            }
        }
    }
}

/**
 * Clean grouped Settings hub matching the CarDeck design language:
 * Rounded icon-badge rows, inline 3-option appearance switcher (自动 / 浅 / 深),
 * single About entry (no duplicate Diagnostics row).
 */
@Composable
fun SettingsScreen(
    startup: StartupReadiness,
    onRefreshSetup: () -> Unit,
    modifier: Modifier = Modifier,
    linkConnected: Boolean = false,
) {
    val context = LocalContext.current
    val pal = LocalAppPalette.current
    val dark = pal.dark
    val cardBg = if (dark) Color(0xFF161920) else Color.White
    val borderCol = if (dark) Color(0x14FFFFFF) else Color(0x120F172A)
    val divCol = if (dark) Color(0x12FFFFFF) else Color(0x120F172A)

    var pageName by rememberSaveable { mutableStateOf(SettingsPage.Main.name) }
    val revision = SettingsRevision.value
    val developerMode = remember(revision) { SettingsStore.developerModeEnabled }
    val developerMenuVisible = remember(revision) { SettingsStore.developerMenuVisible }
    val themeMode = remember(revision) { SettingsStore.appThemeMode }
    val isSelfRenderedUi = startup.source == "car_ui"

    val page = SettingsPage.entries.firstOrNull {
        it.name == pageName && (it != SettingsPage.Developer || developerMenuVisible)
    } ?: SettingsPage.Main
    fun open(destination: SettingsPage) { pageName = destination.name }
    BackHandler(enabled = page != SettingsPage.Main) { open(page.parent) }

    Column(modifier = modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp)) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (page != SettingsPage.Main) {
                Row(
                    Modifier.clip(RoundedCornerShape(99.dp))
                        .clickable { open(page.parent) }
                        .padding(end = 10.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.ChevronLeft, null, tint = pal.accent, modifier = Modifier.size(22.dp))
                    Text("返回", color = pal.accent, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                }
                Text(
                    stringResource(page.title),
                    color = pal.text,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            } else {
                Text(
                    stringResource(R.string.phone_settings),
                    color = pal.text,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }
        }

        key(page) {
            if (page == SettingsPage.About) {
                AboutScreen(Modifier.weight(1f))
            } else {
            Column(
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                when (page) {
                    SettingsPage.Main -> {
                        // Group 1: Display
                        SettingsGroupCard(cardBg, borderCol) {
                            GroupedSettingsRow(
                                icon = Icons.Rounded.Tune,
                                iconBg = Color(0xFFFF375F),
                                title = "显示与声音",
                                subtitle = "分辨率 · 帧率 · 音频通道",
                                onClick = { open(SettingsPage.Display) },
                            )
                        }

                        // Group 2: Permissions & Inline Appearance Switcher
                        SettingsGroupCard(cardBg, borderCol) {
                            GroupedSettingsRow(
                                icon = Icons.Rounded.Shield,
                                iconBg = Color(0xFFFF9F0A),
                                title = "权限与后台保活",
                                subtitle = if (startup.manualReady) "Shizuku 与系统权限已就绪" else "仍有待授权项",
                                trailingBadge = if (startup.manualReady) "正常" to pal.success else "待设置" to pal.warning,
                                onClick = { open(SettingsPage.Permissions) },
                            )
                            HorizontalDivider(Modifier.padding(start = 56.dp), color = divCol)
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF5E5CE6)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.Contrast, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                                Column(Modifier.weight(1f)) {
                                    Text("深浅外观", color = pal.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                    Text("跟随系统或手动固定", color = pal.secondaryText, fontSize = 12.sp)
                                }
                                Row(
                                    Modifier.clip(RoundedCornerShape(10.dp))
                                        .background(if (dark) Color(0x14FFFFFF) else Color(0x0E0F172A))
                                        .padding(2.dp),
                                ) {
                                    listOf(
                                        AppThemeMode.System to "自动",
                                        AppThemeMode.Light to "浅",
                                        AppThemeMode.Dark to "深",
                                    ).forEach { (mode, label) ->
                                        val active = themeMode == mode
                                        Box(
                                            Modifier.clip(RoundedCornerShape(8.dp))
                                                .background(if (active) cardBg else Color.Transparent)
                                                .clickable { SettingsStore.appThemeMode = mode }
                                                .padding(horizontal = 9.dp, vertical = 5.dp),
                                        ) {
                                            Text(
                                                label,
                                                color = if (active) pal.text else pal.secondaryText,
                                                fontSize = 12.sp,
                                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Group 3: Advanced / Diagnostics / About
                        SettingsGroupCard(cardBg, borderCol) {
                            GroupedSettingsRow(
                                icon = Icons.Rounded.Tune,
                                iconBg = Color(0xFF64748B),
                                title = "高级选项",
                                subtitle = "语言 · 设备标识 · 重置配对",
                                onClick = { open(SettingsPage.Advanced) },
                            )
                            HorizontalDivider(Modifier.padding(start = 56.dp), color = divCol)
                            GroupedSettingsRow(
                                icon = Icons.Rounded.BugReport,
                                iconBg = Color(0xFF475569),
                                title = "诊断日志",
                                subtitle = "导出排查日志与连接状态",
                                onClick = { open(SettingsPage.Diagnostics) },
                            )
                            HorizontalDivider(Modifier.padding(start = 56.dp), color = divCol)
                            GroupedSettingsRow(
                                icon = Icons.Rounded.Info,
                                iconBg = Color(0xFF0EA5E9),
                                title = "关于 CarDeck",
                                subtitle = "v${BuildConfig.VERSION_NAME} · GPL v3",
                                onClick = { open(SettingsPage.About) },
                            )
                            if (developerMenuVisible) {
                                HorizontalDivider(Modifier.padding(start = 56.dp), color = divCol)
                                GroupedSettingsRow(
                                    icon = Icons.Rounded.Tune,
                                    iconBg = Color(0xFF475569),
                                    title = stringResource(R.string.phone_developer_menu),
                                    subtitle = null,
                                    onClick = { open(SettingsPage.Developer) },
                                )
                            }
                        }
                    }

                    SettingsPage.Diagnostics -> io.github.cardeck.app.ui.DiagnosticsTab()

                    SettingsPage.Display -> {
                        CarSourceSection(
                            startup, onRefreshSetup, connected = linkConnected,
                            title = stringResource(R.string.phone_projection_source), compact = true,
                        )
                        AudioSection()
                        ResolutionSection()
                        ScreenResourceSection()
                    }

                    SettingsPage.Permissions -> {
                        PermissionSettingsSection()
                        ShizukuSection()
                    }

                    SettingsPage.Advanced -> {
                        AppLanguageSetting()
                        var autoCheck by remember { mutableStateOf(UpdateCenter.startupEnabled(context)) }
                        GlassPanel(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                            SwitchRow(
                                title = stringResource(R.string.phone_update_on_start),
                                subtitle = stringResource(R.string.phone_update_on_start_hint),
                                checked = autoCheck,
                                onCheckedChange = {
                                    UpdateCenter.setStartupEnabled(context, it)
                                    autoCheck = it
                                },
                            )
                        }
                        IdentitySection()
                        ResetPairingSection()
                        if (developerMode) {
                            GlassPanel(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                                SwitchRow(
                                    title = stringResource(R.string.phone_show_developer_menu),
                                    subtitle = stringResource(R.string.phone_show_developer_menu_hint),
                                    checked = developerMenuVisible,
                                    onCheckedChange = { SettingsStore.developerMenuVisible = it },
                                )
                            }
                        }
                    }

                    SettingsPage.About -> Unit

                    SettingsPage.Developer -> GlassPanel(contentPadding = PaddingValues(16.dp)) {
                        Text(
                            stringResource(R.string.phone_no_developer_options),
                            color = TextSecondary,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                Spacer(Modifier.height(10.dp + LocalFloatingNavBarClearance.current))
            }
            }
        }
    }
}

@Composable
private fun SettingsGroupCard(bg: Color, borderCol: Color, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(bg)
            .border(1.dp, borderCol, RoundedCornerShape(20.dp)),
    ) {
        content()
    }
}

@Composable
private fun GroupedSettingsRow(
    icon: ImageVector,
    iconBg: Color,
    title: String,
    subtitle: String?,
    trailingBadge: Pair<String, Color>? = null,
    onClick: () -> Unit,
) {
    val pal = LocalAppPalette.current
    Row(
        Modifier.fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).background(iconBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(18.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = pal.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, color = pal.secondaryText, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (trailingBadge != null) {
            Text(trailingBadge.first, color = trailingBadge.second, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = pal.secondaryText.copy(alpha = 0.65f), modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun SettingsMenuItem(title: String, description: String? = null, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = TextPrimary, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!description.isNullOrBlank()) {
                Text(description, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
            }
        }
        Text("›", color = TextSecondary, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 12.dp))
    }
}

@Composable
internal fun SwitchRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    dimDisabledSubtitle: Boolean = true,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = if (enabled) TextPrimary else TextSecondary, style = MaterialTheme.typography.titleSmall)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
            }
        }
        GlassSwitch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}
