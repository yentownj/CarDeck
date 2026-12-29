@file:Suppress("DEPRECATION")
package io.github.cardeck.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.cardeck.app.BuildConfig
import io.github.cardeck.app.R
import io.github.cardeck.app.headunit.ElectricVehicleProfile
import io.github.cardeck.app.headunit.HeadUnitProfiles
import io.github.cardeck.app.session.StartupReadiness
import io.github.cardeck.app.settings.AppThemeMode
import io.github.cardeck.app.settings.ProjectionTarget
import io.github.cardeck.app.settings.SettingsRevision
import io.github.cardeck.app.settings.SettingsStore
import io.github.cardeck.app.ui.components.CardeckGroupCard
import io.github.cardeck.app.ui.components.CardeckGroupedRow
import io.github.cardeck.app.ui.components.CardeckRowDivider
import io.github.cardeck.app.ui.components.CardeckSectionTitle
import io.github.cardeck.app.ui.components.CardeckSegmentedControl
import io.github.cardeck.app.ui.components.CardeckSubHeader
import io.github.cardeck.app.ui.components.GlassSwitch
import io.github.cardeck.app.ui.components.LocalFloatingNavBarClearance
import io.github.cardeck.app.ui.components.cardeckUiColors
import io.github.cardeck.app.update.UpdateCenter

private enum class SettingsPage(@androidx.annotation.StringRes val title: Int) {
    Main(R.string.phone_settings),
    Permissions(R.string.phone_permissions_and_background),
    Advanced(R.string.phone_advanced_settings),
    Diagnostics(R.string.phone_diagnostics),
    About(R.string.phone_about),
    Developer(R.string.phone_developer_menu);

    val parent: SettingsPage get() = Main
}

/** Standalone bottom-tab screen for "我的车机" using the unified grouped-card system. */
@Composable
fun MyCarTab(
    startup: StartupReadiness,
    modifier: Modifier = Modifier,
    linkConnected: Boolean = false,
) {
    val c = cardeckUiColors()
    val revision = SettingsRevision.value
    val target = remember(revision) { SettingsStore.projectionTarget }
    val selection = remember(revision) { HeadUnitProfiles.selection() }
    val profileLabel = when (target) {
        ProjectionTarget.Browser -> stringResource(R.string.browser_title)
        ProjectionTarget.Yadea -> stringResource(R.string.phone_yadea_profile_title)
        ProjectionTarget.CarPlay -> selection.displayLabel(LocalContext.current)
    }

    var showPicker by rememberSaveable { mutableStateOf(false) }
    var electricProfile by rememberSaveable { mutableStateOf<String?>(null) }
    var showCarUi by rememberSaveable { mutableStateOf(false) }
    var showCarAudio by rememberSaveable { mutableStateOf(false) }

    BackHandler(enabled = showPicker || electricProfile != null || showCarUi || showCarAudio) {
        when {
            electricProfile != null -> electricProfile = null
            showPicker -> showPicker = false
            showCarUi -> showCarUi = false
            showCarAudio -> showCarAudio = false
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
        when {
            showCarUi -> {
                CardeckSubHeader("车机显示与偏好", onBack = { showCarUi = false })
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    CarUiSection()
                    ResolutionSection()
                    ScreenResourceSection()
                    VoiceAssistantSettingsSection()
                    Spacer(Modifier.height(12.dp + LocalFloatingNavBarClearance.current))
                }
            }

            showCarAudio -> {
                CardeckSubHeader("车机音频", onBack = { showCarAudio = false })
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    AudioSection()
                    Spacer(Modifier.height(12.dp + LocalFloatingNavBarClearance.current))
                }
            }

            electricProfile != null -> {
                CardeckSubHeader(stringResource(R.string.phone_electric_vehicles), onBack = { electricProfile = null })
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    when (ElectricVehicleProfile.entries.firstOrNull { it.name == electricProfile } ?: ElectricVehicleProfile.Yadea) {
                        ElectricVehicleProfile.Yadea -> ElectricVehicleSettings(target == ProjectionTarget.Yadea, linkConnected)
                    }
                    Spacer(Modifier.height(12.dp + LocalFloatingNavBarClearance.current))
                }
            }

            else -> {
                Text(
                    text = stringResource(R.string.phone_my_head_unit),
                    color = c.text,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp).padding(bottom = 12.dp),
                )
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Column {
                        CardeckSectionTitle("连接目标")
                        CardeckGroupCard {
                            CardeckGroupedRow(
                                icon = Icons.Rounded.DirectionsCar,
                                iconBg = c.blue,
                                title = "车机型号",
                                subtitle = profileLabel,
                                onClick = { if (!linkConnected) showPicker = true },
                            )
                            if (target != ProjectionTarget.Browser) {
                                CardeckRowDivider()
                                TargetCarRow()
                            }
                        }
                    }

                    Column {
                        CardeckSectionTitle("车机体验")
                        CardeckGroupCard {
                            CardeckGroupedRow(
                                icon = Icons.Rounded.Apps,
                                iconBg = c.green,
                                title = "车机显示与偏好",
                                subtitle = "布局 · 分辨率 · 帧率 · 应用显示",
                                onClick = { showCarUi = true },
                            )
                            CardeckRowDivider()
                            CardeckGroupedRow(
                                icon = Icons.Rounded.Tune,
                                iconBg = Color(0xFFFF375F),
                                title = "车机音频",
                                subtitle = "音频格式 · 独立导航通道 · 铃声",
                                onClick = { showCarAudio = true },
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp + LocalFloatingNavBarClearance.current))
                }
            }
        }
    }
}

/** Unified Settings hub matching the approved CarDeck 10-page design system. */
@Composable
fun SettingsScreen(
    startup: StartupReadiness,
    onRefreshSetup: () -> Unit,
    modifier: Modifier = Modifier,
    linkConnected: Boolean = false,
) {
    val context = LocalContext.current
    val c = cardeckUiColors()
    var pageName by rememberSaveable { mutableStateOf(SettingsPage.Main.name) }
    val page = remember(pageName) { SettingsPage.entries.firstOrNull { it.name == pageName } ?: SettingsPage.Main }
    val revision = SettingsRevision.value
    val themeMode = remember(revision) { SettingsStore.appThemeMode }
    val developerMenuVisible = remember(revision) { SettingsStore.developerMenuVisible }

    fun open(target: SettingsPage) { pageName = target.name }
    fun back() { pageName = page.parent.name }

    BackHandler(enabled = page != SettingsPage.Main) { back() }

    Column(modifier = modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp)) {
        if (page != SettingsPage.Main) {
            CardeckSubHeader(title = stringResource(page.title), onBack = ::back)
        } else {
            Text(
                text = stringResource(R.string.phone_settings),
                color = c.text,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp).padding(bottom = 12.dp),
            )
        }

        key(page) {
            when (page) {
                // Full-height screens managing their own scrolling (avoid nested scroll crash!)
                SettingsPage.About -> AboutScreen(Modifier.weight(1f))
                SettingsPage.Diagnostics -> androidx.compose.foundation.layout.Box(Modifier.weight(1f)) {
                    io.github.cardeck.app.ui.DiagnosticsTab()
                }

                else -> Column(
                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    when (page) {
                        SettingsPage.Main -> {
                            CardeckGroupCard {
                                CardeckGroupedRow(
                                    icon = Icons.Rounded.Shield,
                                    iconBg = c.amber,
                                    title = "权限与后台保活",
                                    subtitle = if (startup.manualReady) "Shizuku 与系统权限已就绪" else "仍有待授权项",
                                    trailingPill = if (startup.manualReady) Triple("正常", c.green, c.greenSoft)
                                    else Triple("待设置", c.amber, c.amberSoft),
                                    onClick = { open(SettingsPage.Permissions) },
                                )
                                CardeckRowDivider()
                                CardeckGroupedRow(
                                    icon = Icons.Rounded.Contrast,
                                    iconBg = Color(0xFF5E5CE6),
                                    title = "深浅外观",
                                    subtitle = "跟随系统或手动固定",
                                    showChevron = false,
                                    trailingContent = {
                                        Box(Modifier.width(146.dp)) {
                                            CardeckSegmentedControl(
                                                options = listOf(
                                                    AppThemeMode.System to "自动",
                                                    AppThemeMode.Light to "浅",
                                                    AppThemeMode.Dark to "深",
                                                ),
                                                selected = themeMode,
                                                onSelect = { SettingsStore.appThemeMode = it },
                                            )
                                        }
                                    },
                                )
                            }

                            CardeckGroupCard {
                                CardeckGroupedRow(
                                    icon = Icons.Rounded.Build,
                                    iconBg = Color(0xFF64748B),
                                    title = "高级选项",
                                    subtitle = "语言 · 蓝牙 MAC · 重置配对",
                                    onClick = { open(SettingsPage.Advanced) },
                                )
                                CardeckRowDivider()
                                CardeckGroupedRow(
                                    icon = Icons.Rounded.BugReport,
                                    iconBg = Color(0xFF475569),
                                    title = "诊断日志",
                                    subtitle = "导出排查日志与连接状态",
                                    onClick = { open(SettingsPage.Diagnostics) },
                                )
                                CardeckRowDivider()
                                CardeckGroupedRow(
                                    icon = Icons.Rounded.Info,
                                    iconBg = c.blue,
                                    title = "关于 CarDeck",
                                    subtitle = "v${BuildConfig.VERSION_NAME} · GPL v3",
                                    onClick = { open(SettingsPage.About) },
                                )
                                if (developerMenuVisible) {
                                    CardeckRowDivider()
                                    CardeckGroupedRow(
                                        icon = Icons.Rounded.Build,
                                        iconBg = Color(0xFF334155),
                                        title = stringResource(R.string.phone_developer_menu),
                                        onClick = { open(SettingsPage.Developer) },
                                    )
                                }
                            }
                        }

                        SettingsPage.Permissions -> {
                            PermissionSettingsSection()
                            ShizukuSection()
                        }

                        SettingsPage.Advanced -> {
                            var autoCheck by remember { mutableStateOf(UpdateCenter.startupEnabled(context)) }
                            Column {
                                CardeckSectionTitle("常规")
                                CardeckGroupCard {
                                    AppLanguageRow()
                                    CardeckRowDivider()
                                    CardeckGroupedRow(
                                        icon = Icons.Rounded.Autorenew,
                                        iconBg = c.green,
                                        title = "启动自动检查更新",
                                        showChevron = false,
                                        trailingContent = {
                                            GlassSwitch(
                                                checked = autoCheck,
                                                onCheckedChange = {
                                                    UpdateCenter.setStartupEnabled(context, it)
                                                    autoCheck = it
                                                },
                                            )
                                        },
                                    )
                                }
                            }

                            Column {
                                CardeckSectionTitle("故障排查")
                                CardeckGroupCard {
                                    IdentityRow()
                                }
                            }

                            ResetPairingRow()

                            if (developerMenuVisible) {
                                CardeckGroupCard {
                                    CardeckGroupedRow(
                                        icon = Icons.Rounded.Build,
                                        iconBg = Color(0xFF475569),
                                        title = stringResource(R.string.phone_show_developer_menu),
                                        showChevron = false,
                                        trailingContent = {
                                            GlassSwitch(
                                                checked = developerMenuVisible,
                                                onCheckedChange = { SettingsStore.developerMenuVisible = it },
                                            )
                                        },
                                    )
                                }
                            }
                        }

                        SettingsPage.Developer -> {
                            CardeckGroupCard {
                                Text(
                                    text = stringResource(R.string.phone_no_developer_options),
                                    color = c.muted,
                                    fontSize = 14.sp,
                                    modifier = Modifier.padding(16.dp),
                                )
                            }
                        }

                        SettingsPage.About, SettingsPage.Diagnostics -> Unit
                    }
                    Spacer(Modifier.height(12.dp + LocalFloatingNavBarClearance.current))
                }
            }
        }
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
    val c = cardeckUiColors()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = if (enabled) c.text else c.muted, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, color = c.muted, style = MaterialTheme.typography.bodySmall)
            }
        }
        GlassSwitch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}
