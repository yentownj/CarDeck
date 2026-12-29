@file:Suppress("DEPRECATION")
package io.github.cardeck.app.carui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.cardeck.app.R
import io.github.cardeck.app.ui.components.GlassSwitch

private enum class CarPlaySettingsTab(val title: String, val icon: ImageVector) {
    APPEARANCE("外观与布局", Icons.Rounded.Palette),
    NAVIGATION("导航", Icons.Rounded.Navigation),
    MUSIC("音乐与音频", Icons.Rounded.MusicNote),
}

/**
 * Clean Apple CarPlay-style in-car settings screen.
 * Removes legacy Theme/Wallpaper, MusicCard projection mode, and broken dropdown rows.
 */
@Composable
fun CarSettingsPage(
    modifier: Modifier,
    musicListsAllowed: Boolean,
    players: List<MusicApps.Entry>,
    candidates: List<MusicApps.Entry>,
    onBack: () -> Unit,
) {
    val dark = CarDark
    val panelBg = if (dark) Color(0xE61A1F2B) else Color(0xF5FFFFFF)
    val railBg = if (dark) Color(0x66000000) else Color(0x0D0F172A)
    val borderCol = if (dark) Color(0x22FFFFFF) else Color(0x1C0F172A)
    val ink = if (dark) Color(0xFFF8FAFC) else Color(0xFF0F172A)
    val muted = if (dark) Color(0xFFA8B3C7) else Color(0xFF475569)
    val blue = if (dark) Color(0xFF0A84FF) else Color(0xFF007AFF)
    val chipBg = if (dark) Color(0x1CFFFFFF) else Color(0x120F172A)
    val divCol = if (dark) Color(0x18FFFFFF) else Color(0x120F172A)

    var tab by remember { mutableStateOf(CarPlaySettingsTab.APPEARANCE) }
    BackHandler(onBack = onBack)

    Row(
        modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(20.dp))
            .background(panelBg)
            .border(0.75.dp, borderCol, RoundedCornerShape(20.dp)),
    ) {
        // Left navigation rail
        Column(
            Modifier.width(156.dp)
                .fillMaxHeight()
                .background(railBg)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onBack)
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Rounded.ChevronLeft, "返回", tint = blue, modifier = Modifier.size(22.dp))
                Text("设置", color = ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(4.dp))
            CarPlaySettingsTab.entries.forEach { item ->
                val selected = item == tab
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) blue else Color.Transparent)
                        .clickable { tab = item }
                        .padding(horizontal = 12.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    Icon(item.icon, null, tint = if (selected) Color.White else muted, modifier = Modifier.size(19.dp))
                    Text(
                        item.title,
                        color = if (selected) Color.White else ink,
                        fontSize = 14.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Right detail pane
        Column(
            Modifier.weight(1f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(tab.title, color = ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)

            when (tab) {
                CarPlaySettingsTab.APPEARANCE -> {
                    CarSettingOptionGroup(
                        title = "车机日夜模式",
                        options = listOf(
                            CarThemeMode.AUTO to "跟随车灯",
                            CarThemeMode.LIGHT to "日间",
                            CarThemeMode.DARK to "夜间",
                        ),
                        selected = CarUiSettings.themeMode,
                        onSelect = CarUiSettings::updateThemeMode,
                        ink = ink, muted = muted, chipBg = chipBg, blue = blue,
                    )
                    HorizontalDivider(color = divCol)
                    CarSettingOptionGroup(
                        title = "驾驶位（Dock 位置）",
                        options = listOf(
                            CarDrivingMode.LEFT to "左舵（左 Dock）",
                            CarDrivingMode.RIGHT to "右舵（右 Dock）",
                        ),
                        selected = if (CarUiSettings.drivingMode == CarDrivingMode.RIGHT) CarDrivingMode.RIGHT else CarDrivingMode.LEFT,
                        onSelect = CarUiSettings::updateDrivingMode,
                        ink = ink, muted = muted, chipBg = chipBg, blue = blue,
                    )
                    HorizontalDivider(color = divCol)
                    CarSettingOptionGroup(
                        title = "界面缩放",
                        options = listOf(
                            CarUiScale.COMPACT to "紧凑",
                            CarUiScale.STANDARD to "标准",
                            CarUiScale.LARGE to "放大",
                        ),
                        selected = CarUiSettings.uiScale,
                        onSelect = CarUiSettings::updateUiScale,
                        ink = ink, muted = muted, chipBg = chipBg, blue = blue,
                    )
                }

                CarPlaySettingsTab.NAVIGATION -> {
                    val context = LocalContext.current
                    val maps = remember(context) {
                        MapApps.installed(context).filterNot { it == MapProvider.AMAP_AUTO }
                    }
                    if (maps.isEmpty()) {
                        Text("未检测到已支持的导航应用", color = muted, fontSize = 14.sp)
                    } else {
                        val selectedMap = MapApps.resolve(CarUiSettings.savedMap, maps) ?: maps.first()
                        Text("默认导航", color = muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Column(
                            Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(chipBg),
                        ) {
                            maps.forEachIndexed { idx, provider ->
                                if (idx > 0) HorizontalDivider(Modifier.padding(start = 14.dp), color = divCol)
                                val active = provider == selectedMap
                                Row(
                                    Modifier.fillMaxWidth()
                                        .clickable { CarUiSettings.updateDefaultMap(provider) }
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        carString(provider.labelRes),
                                        color = ink,
                                        fontSize = 15.sp,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                    )
                                    if (active) Icon(Icons.Rounded.Check, null, tint = blue, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                }

                CarPlaySettingsTab.MUSIC -> {
                    Row(
                        Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(chipBg)
                            .clickable { CarUiSettings.updateAutoPlayOnConnect(!CarUiSettings.autoPlayOnConnect) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(Modifier.weight(1f).padding(end = 10.dp)) {
                            Text("连接后自动播放", color = ink, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            Text("进入车机后自动恢复音乐", color = muted, fontSize = 12.sp)
                        }
                        GlassSwitch(checked = CarUiSettings.autoPlayOnConnect, onCheckedChange = null)
                    }

                    if (musicListsAllowed && players.isNotEmpty()) {
                        Text("默认音乐播放器", color = muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        val selectedPkg = CarUiSettings.defaultMusicPackage
                        Column(
                            Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(chipBg),
                        ) {
                            players.forEachIndexed { idx, app ->
                                if (idx > 0) HorizontalDivider(Modifier.padding(start = 50.dp), color = divCol)
                                val active = app.packageName == selectedPkg
                                Row(
                                    Modifier.fillMaxWidth()
                                        .clickable { CarUiSettings.updateDefaultMusicPackage(app.packageName) }
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    app.icon?.let {
                                        Image(it.asImageBitmap(), null, Modifier.size(28.dp).clip(RoundedCornerShape(7.dp)))
                                    } ?: Box(Modifier.size(28.dp).clip(CircleShape).background(blue.copy(alpha = 0.2f)))
                                    Text(
                                        app.label,
                                        color = ink,
                                        fontSize = 15.sp,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (active) Icon(Icons.Rounded.Check, null, tint = blue, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun <T> CarSettingOptionGroup(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    ink: Color,
    muted: Color,
    chipBg: Color,
    blue: Color,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, color = muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Row(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(chipBg)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            options.forEach { (value, label) ->
                val active = value == selected
                Box(
                    Modifier.weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (active) blue else Color.Transparent)
                        .clickable { onSelect(value) }
                        .padding(vertical = 10.dp, horizontal = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        color = if (active) Color.White else ink,
                        fontSize = 13.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}
