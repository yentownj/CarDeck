package io.github.cardeck.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.cardeck.app.R
import io.github.cardeck.app.carui.CarDrivingMode
import io.github.cardeck.app.carui.CarThemeMode
import io.github.cardeck.app.carui.CarUiScale
import io.github.cardeck.app.carui.CarUiSettings
import io.github.cardeck.app.carui.MapApps
import io.github.cardeck.app.carui.MapProvider
import io.github.cardeck.app.carui.MusicApps
import io.github.cardeck.app.carui.ProjectionApps
import io.github.cardeck.app.carui.ShortVideoApps
import io.github.cardeck.app.carui.VideoAudioPreference
import io.github.cardeck.app.ui.components.GlassSwitch
import io.github.cardeck.app.ui.components.CardeckGroupCard
import io.github.cardeck.app.ui.components.CardeckGroupedRow
import io.github.cardeck.app.ui.components.CardeckRowDivider
import io.github.cardeck.app.ui.components.CardeckSectionTitle
import io.github.cardeck.app.ui.components.CardeckSegmentedControl
import io.github.cardeck.app.ui.components.cardeckUiColors
import io.github.cardeck.app.ui.theme.TextPrimary
import io.github.cardeck.app.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Clean CarDeck CarPlay-only preference panel.
 * Legacy DesktopThemeStore, WallpaperPicker, Weather, Album, and unused MusicCard projection
 * controls have been removed.
 */
@Composable
internal fun CarUiSection() {
    val context = LocalContext.current
    val c = cardeckUiColors()
    val loadedMaps by produceState<List<MapProvider>?>(null, context) {
        value = withContext(Dispatchers.IO) { MapApps.installed(context) }
    }
    val loadedMusicApps by produceState<List<MusicApps.Entry>?>(null, context) {
        value = withContext(Dispatchers.IO) { MusicApps.installed(context) }
    }
    val loadedCuratedExtras by produceState<List<MusicApps.Entry>>(emptyList(), context) {
        value = withContext(Dispatchers.IO) {
            listOfNotNull(ProjectionApps.weChat(context)) + ShortVideoApps.installed(context)
        }
    }
    val maps = loadedMaps.orEmpty()
    val selectedMap = MapApps.resolve(CarUiSettings.savedMap, maps)
    val musicApps = loadedMusicApps.orEmpty()

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // ---- 1. Appearance & Layout ----
        Column {
            CardeckSectionTitle("外观与布局")
            CardeckGroupCard {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("车机日夜模式", color = c.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        CardeckSegmentedControl(
                            options = listOf(
                                CarThemeMode.AUTO to "跟随车灯",
                                CarThemeMode.LIGHT to "日间",
                                CarThemeMode.DARK to "夜间",
                            ),
                            selected = CarUiSettings.themeMode,
                            onSelect = CarUiSettings::updateThemeMode,
                        )
                    }
                    HorizontalDivider(color = c.divider)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("驾驶位（Dock 位置）", color = c.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        CardeckSegmentedControl(
                            options = listOf(
                                CarDrivingMode.LEFT to "左舵（左 Dock）",
                                CarDrivingMode.RIGHT to "右舵（右 Dock）",
                            ),
                            selected = if (CarUiSettings.drivingMode == CarDrivingMode.RIGHT) CarDrivingMode.RIGHT else CarDrivingMode.LEFT,
                            onSelect = CarUiSettings::updateDrivingMode,
                        )
                    }
                    HorizontalDivider(color = c.divider)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("界面缩放", color = c.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Text("按屏幕分辨率自适应", color = c.muted, fontSize = 11.sp)
                        }
                        CardeckSegmentedControl(
                            options = listOf(
                                CarUiScale.COMPACT to "紧凑",
                                CarUiScale.STANDARD to "标准",
                                CarUiScale.LARGE to "放大",
                            ),
                            selected = CarUiSettings.uiScale,
                            onSelect = CarUiSettings::updateUiScale,
                        )
                    }
                }
            }
        }

        // ---- 2. Default Apps ----
        Column {
            CardeckSectionTitle("默认应用")
            CardeckGroupCard {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("默认导航", color = c.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    if (loadedMaps == null) {
                        Text(stringResource(R.string.phone_loading_installed_apps), color = c.muted, fontSize = 12.sp)
                    } else if (maps.isEmpty()) {
                        Text(stringResource(R.string.car_map_install), color = c.muted, fontSize = 12.sp)
                    } else {
                        CardeckSegmentedControl(
                            options = maps.take(4).map { it to stringResource(it.labelRes) },
                            selected = selectedMap ?: CarUiSettings.savedMap,
                            onSelect = { CarUiSettings.updateDefaultMap(it, fromPhone = true) },
                        )
                    }
                    if (selectedMap == MapProvider.AMAP_AUTO) {
                        SwitchRow(
                            title = stringResource(R.string.phone_amap_auto_gps),
                            subtitle = stringResource(R.string.phone_amap_auto_gps_hint),
                            checked = CarUiSettings.autoVehicleGps,
                            onCheckedChange = CarUiSettings::updateAutoVehicleGps,
                        )
                    }
                    if (CarUiSettings.savedMap != CarUiSettings.defaultMap) {
                        Text(stringResource(R.string.phone_car_map_pending), color = c.muted, fontSize = 12.sp)
                    }
                }

                CardeckRowDivider(insetStart = 14.dp)

                var choosingMusic by rememberSaveable { mutableStateOf(false) }
                val selectedMusic = CarUiSettings.defaultMusicPackage
                val unset = stringResource(R.string.car_unset)
                val musicLabel = when {
                    selectedMusic.isBlank() -> unset
                    else -> musicApps.firstOrNull { it.packageName == selectedMusic }?.label ?: stringResource(R.string.phone_app_currently_unavailable)
                }
                CardeckGroupedRow(
                    icon = Icons.Rounded.MusicNote,
                    iconBg = Color(0xFFFF2D55),
                    title = "默认音乐",
                    subtitle = musicLabel,
                    onClick = if (musicApps.isNotEmpty()) ({ choosingMusic = true }) else null,
                )
                if (choosingMusic) {
                    AppSelectionDialog(
                        title = stringResource(R.string.car_default_music),
                        apps = musicApps,
                        defaultLabel = unset,
                        selected = selectedMusic,
                        onDismiss = { choosingMusic = false },
                        onSelect = { pkg ->
                            if (pkg != selectedMusic) CarUiSettings.updateDefaultMusicPackage(pkg)
                            choosingMusic = false
                        },
                    )
                }

                CardeckRowDivider()
                var managingApps by rememberSaveable { mutableStateOf(false) }
                val curatedApps = remember(maps, musicApps, loadedCuratedExtras, selectedMap) {
                    buildList {
                        maps.forEach { provider ->
                            add(
                                CuratedCarApp(
                                    packageName = provider.packageName,
                                    label = "",
                                    labelRes = provider.labelRes,
                                    category = "导航",
                                    icon = MusicApps.iconFor(context, provider.packageName),
                                    lockedVisible = provider == selectedMap,
                                ),
                            )
                        }
                        musicApps.forEach { app ->
                            add(
                                CuratedCarApp(
                                    packageName = app.packageName,
                                    label = app.label,
                                    category = "音乐",
                                    icon = app.icon,
                                ),
                            )
                        }
                        loadedCuratedExtras.forEach { app ->
                            add(
                                CuratedCarApp(
                                    packageName = app.packageName,
                                    label = app.label,
                                    category = if (app.packageName == ProjectionApps.WECHAT_PACKAGE) "通讯" else "影音",
                                    icon = app.icon,
                                ),
                            )
                        }
                    }.distinctBy { it.packageName }
                }
                val hiddenApps = CarUiSettings.hiddenCarApps
                val shownCount = curatedApps.count { it.lockedVisible || it.packageName !in hiddenApps }
                CardeckGroupedRow(
                    icon = Icons.Rounded.Apps,
                    iconBg = Color(0xFF30D158),
                    title = "车机应用显示",
                    subtitle = "已显示 $shownCount/${curatedApps.size} 个（仅已适配应用）",
                    onClick = if (curatedApps.isNotEmpty()) ({ managingApps = true }) else null,
                )
                if (managingApps) {
                    CarAppsVisibilityDialog(
                        apps = curatedApps,
                        hidden = hiddenApps,
                        onToggle = { pkg, visible -> CarUiSettings.setCarAppVisible(pkg, visible) },
                        onDismiss = { managingApps = false },
                    )
                }

                CardeckRowDivider(insetStart = 14.dp)
                Column(Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                    SwitchRow(
                        title = stringResource(R.string.car_autoplay),
                        subtitle = stringResource(R.string.car_autoplay_hint),
                        checked = CarUiSettings.autoPlayOnConnect,
                        onCheckedChange = CarUiSettings::updateAutoPlayOnConnect,
                    )
                    val audio = CarUiSettings.videoAudio
                    var confirmAudio by rememberSaveable { mutableStateOf(false) }
                    SwitchRow(
                        title = stringResource(R.string.car_video_audio),
                        subtitle = stringResource(R.string.car_video_audio_hint),
                        checked = audio.enabled,
                        onCheckedChange = {
                            if (it && audio == VideoAudioPreference.UNCONFIRMED) confirmAudio = true
                            else CarUiSettings.updateVideoAudio(it)
                        },
                    )
                    if (confirmAudio && audio == VideoAudioPreference.UNCONFIRMED) {
                        AlertDialog(
                            onDismissRequest = { confirmAudio = false },
                            title = { Text(stringResource(R.string.car_video_audio_disclaimer)) },
                            text = { Text(stringResource(R.string.car_video_audio_terms)) },
                            confirmButton = {
                                TextButton(onClick = {
                                    confirmAudio = false
                                    CarUiSettings.updateVideoAudio(true, agreed = true)
                                }) { Text(stringResource(R.string.car_video_audio_agree)) }
                            },
                            dismissButton = {
                                TextButton(onClick = { confirmAudio = false }) { Text(stringResource(R.string.phone_cancel)) }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun SettingsSelectionRow(
    value: String,
    onClick: () -> Unit,
    caption: String? = null,
    leading: (@Composable () -> Unit)? = null,
) {
    val c = cardeckUiColors()
    Row(
        Modifier.fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f)) {
            if (caption != null) Text(caption, color = c.muted, fontSize = 11.sp)
            Text(value, color = c.text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.Rounded.ArrowDropDown, null, tint = c.muted)
    }
}

private data class CuratedCarApp(
    val packageName: String,
    val label: String,
    val category: String,
    val icon: android.graphics.Bitmap?,
    val labelRes: Int? = null,
    val lockedVisible: Boolean = false,
)

@Composable
private fun CarAppsVisibilityDialog(
    apps: List<CuratedCarApp>,
    hidden: Set<String>,
    onToggle: (String, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = cardeckUiColors()
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.card,
        title = { Text("车机应用显示", color = c.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "仅包含已适配车机横屏的应用，可自由控制在九宫格显示或隐藏。",
                    color = c.muted,
                    fontSize = 12.sp,
                )
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 380.dp)) {
                    items(apps, key = { it.packageName }) { app ->
                        val title = app.labelRes?.let { stringResource(it) } ?: app.label
                        val visible = app.lockedVisible || app.packageName !in hidden
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !app.lockedVisible) { onToggle(app.packageName, !visible) }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            app.icon?.let { Image(it.asImageBitmap(), null, Modifier.size(32.dp)) }
                            Column(Modifier.weight(1f)) {
                                Text(title, color = c.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    if (app.lockedVisible) "${app.category} · 当前默认" else app.category,
                                    color = c.muted,
                                    fontSize = 11.sp,
                                )
                            }
                            GlassSwitch(
                                checked = visible,
                                onCheckedChange = null,
                                enabled = !app.lockedVisible,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("完成", color = c.blue) }
        },
    )
}

@Composable
private fun AppSelectionDialog(
    title: String,
    apps: List<MusicApps.Entry>,
    defaultLabel: String,
    selected: String,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
    hint: String? = null,
) {
    val options = listOf("" to defaultLabel) + apps.map { it.packageName to it.label }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp).selectableGroup()) {
                if (hint != null) item { Text(hint, style = MaterialTheme.typography.bodySmall, color = TextSecondary) }
                items(options, key = { it.first }) { (pkg, label) ->
                    val app = apps.firstOrNull { it.packageName == pkg }
                    Row(
                        Modifier.fillMaxWidth()
                            .selectable(selected == pkg, role = Role.RadioButton, onClick = { onSelect(pkg) })
                            .heightIn(min = 48.dp).padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        RadioButton(selected = selected == pkg, onClick = null)
                        app?.icon?.let { Image(it.asImageBitmap(), null, Modifier.size(26.dp)) }
                        Text(label, style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.phone_cancel)) }
        },
    )
}
