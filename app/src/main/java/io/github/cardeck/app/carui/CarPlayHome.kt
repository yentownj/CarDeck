@file:Suppress("DEPRECATION")
package io.github.cardeck.app.carui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.os.BatteryManager
import android.os.SystemClock
import android.telecom.TelecomManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.cardeck.app.R
import io.github.cardeck.app.core.RustCoreBridge
import io.github.cardeck.app.core.StatusStrings
import io.github.cardeck.app.navigation.AmapAutoNavigation
import io.github.cardeck.app.navigation.AmapLinkNavigation
import io.github.cardeck.app.navigation.AmapNavigation
import io.github.cardeck.app.navigation.BaiduNavigation
import io.github.cardeck.app.navigation.GoogleNavigation
import io.github.cardeck.app.navigation.NavigationCue
import io.github.cardeck.app.navigation.withDisplayInstruction
import io.github.cardeck.app.session.CarDeckRepo
import io.github.cardeck.app.shizuku.ShizukuTools
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Date
import java.util.Locale

private enum class CarPlayView { DASHBOARD, GRID, MAP, PHONE, SETTINGS, ABOUT, APP }

internal data class CarPlayPalette(
    val dark: Boolean,
    val bgTop: Color,
    val bgBottom: Color,
    val dock: Color,
    val card: Color,
    val cardSolid: Color,
    val border: Color,
    val ink: Color,
    val muted: Color,
    val pill: Color,
    val blue: Color,
    val green: Color,
    val red: Color,
    val navStart: Color,
    val navEnd: Color,
)

private fun carPlayPalette(dark: Boolean) = if (dark) CarPlayPalette(
    dark = true,
    bgTop = Color(0xFF102A54),
    bgBottom = Color(0xFF060A14),
    dock = Color(0xCC121622),
    card = Color(0xD91A1F2B),
    cardSolid = Color(0xFF1A1F2B),
    border = Color(0x24FFFFFF),
    ink = Color(0xFFF8FAFC),
    muted = Color(0xFFA8B3C7),
    pill = Color(0x1FFFFFFF),
    blue = Color(0xFF0A84FF),
    green = Color(0xFF30D158),
    red = Color(0xFFFF453A),
    navStart = Color(0xFF15416E),
    navEnd = Color(0xFF0E2947),
) else CarPlayPalette(
    dark = false,
    bgTop = Color(0xFF3B82F6),
    bgBottom = Color(0xFF1E4E9C),
    dock = Color(0xE8F8FAFC),
    card = Color(0xF5FFFFFF),
    cardSolid = Color(0xFFFFFFFF),
    border = Color(0x33FFFFFF),
    ink = Color(0xFF0F172A),
    muted = Color(0xFF475569),
    pill = Color(0x140F172A),
    blue = Color(0xFF007AFF),
    green = Color(0xFF16A34A),
    red = Color(0xFFDC2626),
    navStart = Color(0xFF0D74E7),
    navEnd = Color(0xFF064EA3),
)

private val CpClockFmt = DateTimeFormatter.ofPattern("HH:mm")
private val CpDateFmt = DateTimeFormatter.ofPattern("M月d日")

/**
 * Authentic Apple CarPlay 3-state interface (Dashboard ⇄ 4×2 App Grid ⇄ Fullscreen Map/App).
 * Zero real-time blur shaders for smooth frame pacing on Exynos hardware encoders.
 * Reuses the single persistent MapCard display so navigation never restarts on view switches.
 */
@Composable
internal fun CarPlayHomeContent(
    safe: DisplayRect,
    background: DisplayRect,
    drivingArrangement: CarHomeArrangement,
) {
    val context = LocalContext.current
    val receiver by CarReceiverUi.state.collectAsStateWithLifecycle()
    val music by MusicBridge.state.collectAsStateWithLifecycle()
    val selectedPlayer by MusicBridge.preferredPlayer.collectAsStateWithLifecycle()
    val density = LocalDensity.current
    val dark = CarDark
    val p = remember(dark) { carPlayPalette(dark) }
    val dialer = remember(context) {
        runCatching { context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage }.getOrNull()
    }
    val limits = receiver.limits
    val dockOnRight = drivingArrangement.dockEdge == CarDockEdge.RIGHT

    var view by remember(receiver.session) { mutableStateOf(CarPlayView.DASHBOARD) }
    var gridPage by remember { mutableIntStateOf(0) }
    var projectedEntry by remember(receiver.session) { mutableStateOf<MusicApps.Entry?>(null) }

    // Load curated car-ready apps only (exclude portrait short-video apps like Douyin/Hongguo
    // from default grid so unadapted portrait apps don't degrade the CarPlay experience).
    var musicApps by remember { mutableStateOf<List<MusicApps.Entry>>(emptyList()) }
    var weChatRaw by remember { mutableStateOf<MusicApps.Entry?>(null) }
    LaunchedEffect(context, view == CarPlayView.GRID) {
        val loaded = withContext(Dispatchers.IO) {
            listOf(
                ProjectionApps.weChat(context),
                MusicApps.installed(context),
            )
        }
        weChatRaw = loaded[0] as MusicApps.Entry?
        @Suppress("UNCHECKED_CAST")
        musicApps = loaded[1] as List<MusicApps.Entry>
    }

    val mediaApps = remember(musicApps, weChatRaw, limits, dialer) {
        (musicApps + listOfNotNull(weChatRaw))
            .filter { limits.allowsProjection(it.packageName, dialer) }
    }
    val idlePlayer = MusicApps.idlePlayer(musicApps.map { it.packageName }, selectedPlayer, CarUiSettings.defaultMusicPackage)
    val musicPkg = music.packageName.ifBlank { idlePlayer.orEmpty() }
    val musicApp = remember(musicApps, musicPkg) { musicApps.firstOrNull { it.packageName == musicPkg } ?: musicApps.firstOrNull() }
    val phoneApp = remember(context, dialer, limits) {
        val pkg = dialer?.takeIf { it.isNotBlank() && limits.allowsProjection(it, it) } ?: return@remember null
        val pm = context.packageManager
        val label = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrDefault("电话")
        MusicApps.Entry(pkg, label, MusicApps.iconFor(context, pkg))
    }
    val session by MapApps.launchSessions.collectAsStateWithLifecycle()
    val installedMaps = remember(context, session) {
        MapApps.installed(context).filterNot { it == MapProvider.AMAP_AUTO }
    }
    val currentMap = session.resolve(CarUiSettings.defaultMap, installedMaps) ?: CarUiSettings.defaultMap
    val currentMapIcon = remember(context, currentMap.packageName) {
        MusicApps.iconFor(context, currentMap.packageName)
    }
    val musicIcon = musicApp?.icon ?: remember(context, musicPkg) { MusicApps.iconFor(context, musicPkg) }
    val phoneIcon = phoneApp?.icon ?: remember(context, dialer) {
        dialer?.let { MusicApps.iconFor(context, it) }
    }

    // Keep the most recent projected app alive (hidden behind alpha=0 / INVISIBLE) so switching
    // Dashboard <-> Feiniu Music <-> Map is instant instead of recreating virtual displays every tap.
    val mediaHome = LocalMediaHome.current
    var keptEntry by remember(receiver.session) { mutableStateOf<MusicApps.Entry?>(null) }
    val activeProjection = remember(context, mediaHome, receiver.session, dialer, keptEntry?.packageName) {
        val target = keptEntry ?: return@remember null
        if (mediaHome == null) null else MediaCardProjection(context, target.packageName, dialer, mediaHome, receiver.session)
    }
    DisposableEffect(activeProjection) {
        onDispose { activeProjection?.dispose() }
    }

    // Cancel stale HID touch frames whenever view layout changes.
    LaunchedEffect(view, dockOnRight, safe) {
        CarUiCaster.cancelHomeLayoutTouches()
    }

    // Sync clock/battery & Shizuku cellular signal.
    var timeText by remember { mutableStateOf(LocalTime.now().format(CpClockFmt)) }
    var dateText by remember {
        mutableStateOf(
            "${LocalDate.now().format(CpDateFmt)} · ${
                LocalDate.now().dayOfWeek.getDisplayName(TextStyle.FULL, Locale.CHINA)
            }",
        )
    }
    var battery by remember { mutableIntStateOf(100) }
    var charging by remember { mutableStateOf(false) }
    DisposableEffect(context) {
        val appCtx = context.applicationContext
        fun updateBattery(intent: Intent) {
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
            battery = (intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / scale).coerceIn(0, 100)
            charging = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        }
        val rx = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                if (intent.action == Intent.ACTION_BATTERY_CHANGED) updateBattery(intent)
                else {
                    timeText = LocalTime.now().format(CpClockFmt)
                    dateText = "${LocalDate.now().format(CpDateFmt)} · ${
                        LocalDate.now().dayOfWeek.getDisplayName(TextStyle.FULL, Locale.CHINA)
                    }"
                }
            }
        }
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED).apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(appCtx, rx, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            ?.takeIf { it.action == Intent.ACTION_BATTERY_CHANGED }?.let(::updateBattery)
        onDispose { appCtx.unregisterReceiver(rx) }
    }

    var signal by remember { mutableStateOf(DockSignal.Unavailable) }
    LaunchedEffect(Unit) {
        while (true) {
            val grant = ShizukuTools.currentGrant
            val sample = if (grant == null) null else withContext(Dispatchers.IO) {
                val res = runCatching {
                    ShizukuTools.exec("dumpsys telephony.registry | grep -m 4 -E 'mSignalStrength|mNetworkType'", 4_000)
                }.getOrNull()
                parseDockSignal(res?.out.orEmpty())
            }
            signal = sample?.takeIf { grant === ShizukuTools.currentGrant } ?: DockSignal.Unavailable
            delay(15_000)
        }
    }

    // Active navigation cue (polled lightly at 500ms only when navigating/dashboard/map visible).
    val cue by produceState<NavigationCue?>(null, view) {
        while (true) {
            value = runCatching {
                AmapAutoNavigation.snapshot()
                    ?: (if (CarDeckRepo.mapNavigationAllowed) AmapLinkNavigation.snapshot() ?: AmapNavigation.snapshot() else null)
                    ?: BaiduNavigation.snapshot()
                    ?: GoogleNavigation.snapshot()
            }.getOrNull()
            delay(500)
        }
    }

    // Smoothly mirror receiver routes (e.g. hardware buttons).
    LaunchedEffect(receiver.route) {
        val req = receiver.route ?: return@LaunchedEffect
        if (!CarReceiverUi.consumeRoute(req)) return@LaunchedEffect
        projectedEntry = null
        view = when (req.value) {
            CarUiDestination.MAPS -> CarPlayView.MAP
            CarUiDestination.MUSIC, CarUiDestination.NOW_PLAYING -> CarPlayView.DASHBOARD
            CarUiDestination.PHONE -> CarPlayView.GRID
        }
    }

    // Sync keptEntry whenever projectedEntry is set (keep warm when user leaves APP back to Dashboard/Map).
    LaunchedEffect(projectedEntry?.packageName) {
        projectedEntry?.let { keptEntry = it }
    }

    // Keep AMap in clean MAP_PREVIEW mode on the split Dashboard card and full interactive UCAR
    // mode in Fullscreen Map, matching authentic Apple CarPlay behavior.
    LaunchedEffect(view) {
        when (view) {
            CarPlayView.DASHBOARD -> MapPreview.setCarPlayDashboardPreview(true)
            CarPlayView.MAP -> MapPreview.setCarPlayDashboardPreview(false)
            else -> Unit
        }
    }
    DisposableEffect(Unit) {
        MapPreview.setCarPlayDashboardPreview(view == CarPlayView.DASHBOARD)
        onDispose { MapPreview.clearCarPlayDashboardPreview() }
    }

    fun openFullscreenApp(entry: MusicApps.Entry) {
        if (ShortVideoApps.isSupported(entry.packageName)) {
            MusicBridge.pauseForShortVideo()
        } else if (MusicApps.isKnownPlayer(entry.packageName)) {
            MusicBridge.selectPackage(context, entry.packageName, launchOnPhone = false)
        }
        projectedEntry = entry
        view = CarPlayView.APP
    }

    fun openMapFullscreen() {
        projectedEntry = null
        MapPreview.setCarPlayDashboardPreview(false)
        view = CarPlayView.MAP
    }

    fun returnToDashboard() {
        projectedEntry = null
        MapPreview.setCarPlayDashboardPreview(true)
        view = CarPlayView.DASHBOARD
    }

    fun toggleHomeGrid() {
        if (view == CarPlayView.DASHBOARD) {
            projectedEntry = null
            view = CarPlayView.GRID
        } else {
            returnToDashboard()
        }
    }

    BackHandler(enabled = view != CarPlayView.DASHBOARD) {
        returnToDashboard()
    }

    fun bounds(rect: DisplayRect): Modifier = with(density) {
        Modifier.absoluteOffset(rect.x.toDp(), rect.y.toDp())
            .requiredSize(rect.width.toDp(), rect.height.toDp())
    }

    val mapVisible = view == CarPlayView.DASHBOARD || view == CarPlayView.MAP
    // Reference 820×460dp (authentic Apple CarPlay density on 9-inch 1280×720 head units -> ~1.56×),
    // multiplied by the user's Compact / Standard / Large preference.
    val userScaleFactor = CarUiSettings.uiScale.factor
    val uiScale = ((minOf(safe.width / 820f, safe.height / 460f) / density.density) * userScaleFactor).coerceIn(0.75f, 2.5f)
    val scaledDensity = remember(density, uiScale) { Density(density.density * uiScale, fontScale = 1f) }
    val pad = 10.dp
    val gap = 10.dp
    val dockWidth = 74.dp

    Box(
        Modifier.fillMaxSize().background(Color.Black),
        contentAlignment = AbsoluteAlignment.TopLeft,
    ) {
        // Rich CarPlay mesh-style gradient backdrop so frosted Dock & cards stand out clearly
        Box(
            bounds(background).background(
                Brush.linearGradient(
                    colors = if (dark) listOf(Color(0xFF102A54), Color(0xFF0A162F), Color(0xFF05080F))
                    else listOf(Color(0xFF2F80ED), Color(0xFF5A67F2), Color(0xFF1DA1D6)),
                ),
            ),
        )

        // Safe content area positioned in raw pixels, with scaled CarPlay density inside.
        Box(bounds(safe)) {
            CompositionLocalProvider(LocalDensity provides scaledDensity) {
            BoxWithConstraints(Modifier.fillMaxSize().padding(pad)) {
            val contentW = maxWidth - dockWidth - gap
            val contentH = maxHeight
            val mapCardW = if (view == CarPlayView.MAP) contentW else (contentW - gap) * 0.60f
            val contentStartX = if (dockOnRight) 0.dp else dockWidth + gap
            val dockStartX = if (dockOnRight) contentW + gap else 0.dp

            // ---- Persistent Map Layer (hidden via INVISIBLE/alpha=0 on non-map views to avoid reload) ----
            Box(
                Modifier.absoluteOffset(x = contentStartX, y = 0.dp)
                    .size(width = mapCardW, height = contentH)
                    .graphicsLayer { alpha = if (mapVisible) 1f else 0f }
                    .zIndex(if (mapVisible) 1f else -1f)
                    .clip(RoundedCornerShape(20.dp))
                    .border(0.75.dp, p.border, RoundedCornerShape(20.dp)),
            ) {
                MapCard(
                    modifier = Modifier.fillMaxSize(),
                    limited = limits.blockMapApp,
                    // Match real Apple CarPlay: Dashboard map card is a live preview that expands
                    // to Fullscreen on tap so AMap's landscape search/route UI never gets crushed
                    // inside a narrow split box. All map touch input happens in Fullscreen.
                    interactive = view == CarPlayView.MAP,
                    themed = false,
                    visible = mapVisible,
                )
                if (view == CarPlayView.DASHBOARD) {
                    Box(Modifier.fillMaxSize().clickable { openMapFullscreen() })
                }
            }

            // ---- Dashboard Right Stacked Cards (Nav/Clock + Music) ----
            if (view == CarPlayView.DASHBOARD) {
                val rightW = contentW - mapCardW - gap
                Column(
                    Modifier.absoluteOffset(x = contentStartX + mapCardW + gap, y = 0.dp)
                        .size(width = rightW, height = contentH)
                        .zIndex(2f),
                    verticalArrangement = Arrangement.spacedBy(gap),
                ) {
                    val activeCue = cue?.takeIf { it.state == 1 }
                    if (activeCue != null) {
                        CarPlayNavCard(
                            cue = activeCue,
                            p = p,
                            modifier = Modifier.fillMaxWidth().weight(1f).clickable { openMapFullscreen() },
                        )
                    } else {
                        CarPlayIdleCard(
                            timeText = timeText,
                            dateText = dateText,
                            p = p,
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            onQuickRoute = { dest ->
                                Toast.makeText(context, "打开高德导航：$dest", Toast.LENGTH_SHORT).show()
                                openMapFullscreen()
                            },
                        )
                    }
                    CarPlayMusicCard(
                        music = music,
                        musicLabel = music.appLabel.ifBlank { musicApp?.label ?: carString(R.string.car_music) },
                        p = p,
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        onOpenPlayer = {
                            musicApp?.let(::openFullscreenApp) ?: run { view = CarPlayView.GRID }
                        },
                    )
                }
            }

            // ---- App Grid (4×2 squircle icons) ----
            if (view == CarPlayView.GRID) {
                CarPlayAppGrid(
                    p = p,
                    installedMaps = installedMaps,
                    currentMap = currentMap,
                    mediaApps = mediaApps,
                    page = gridPage,
                    onPageChange = { gridPage = it },
                    onSelectMap = { provider ->
                        CarUiSettings.updateDefaultMap(provider)
                        openMapFullscreen()
                    },
                    onOpenMedia = ::openFullscreenApp,
                    onSettings = { view = CarPlayView.SETTINGS },
                    onAbout = { view = CarPlayView.ABOUT },
                    onReturnCar = {
                        val ok = RustCoreBridge.nativeRequestHostUi()
                        if (!ok) Toast.makeText(context, context.getString(R.string.car_not_connected), Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.absoluteOffset(x = contentStartX, y = 0.dp)
                        .size(width = contentW, height = contentH)
                        .zIndex(3f),
                )
            }

            // ---- Settings Overlay ----
            if (view == CarPlayView.SETTINGS) {
                Box(
                    Modifier.absoluteOffset(x = contentStartX, y = 0.dp)
                        .size(width = contentW, height = contentH)
                        .zIndex(4f),
                ) {
                    CarSettingsPage(
                        modifier = Modifier.fillMaxSize(),
                        musicListsAllowed = !limits.musicLists,
                        players = musicApps,
                        candidates = emptyList(),
                        onBack = { view = CarPlayView.DASHBOARD },
                    )
                }
            }

            // ---- About Overlay ----
            if (view == CarPlayView.ABOUT) {
                Box(
                    Modifier.absoluteOffset(x = contentStartX, y = 0.dp)
                        .size(width = contentW, height = contentH)
                        .zIndex(4f),
                ) {
                    CarAboutPage(Modifier.fillMaxSize()) { view = CarPlayView.GRID }
                }
            }

            // ---- Native Instant CarPlay Phone Page (0ms open, no virtual display lag) ----
            if (view == CarPlayView.PHONE) {
                CarPlayPhonePage(
                    p = p,
                    modifier = Modifier.absoluteOffset(x = contentStartX, y = 0.dp)
                        .size(width = contentW, height = contentH)
                        .zIndex(4f),
                    onOpenSystemDialer = phoneApp?.let { entry -> { openFullscreenApp(entry) } },
                )
            }

            // ---- Fullscreen Projected App (kept mounted while hidden for instant re-entry) ----
            if (activeProjection != null) {
                val appVisible = view == CarPlayView.APP
                Box(
                    Modifier.absoluteOffset(x = contentStartX, y = 0.dp)
                        .size(width = contentW, height = contentH)
                        .graphicsLayer { alpha = if (appVisible) 1f else 0f }
                        .zIndex(if (appVisible) 4f else -2f)
                        .clip(RoundedCornerShape(24.dp))
                        .border(0.75.dp, p.border, RoundedCornerShape(24.dp)),
                ) {
                    ProjectedMediaPanel(
                        projection = activeProjection,
                        modifier = Modifier.fillMaxSize(),
                        interactive = appVisible,
                        showClose = appVisible && keptEntry?.packageName == dialer,
                        onClose = ::returnToDashboard,
                    )
                }
            }

            // ---- Fixed Narrow CarPlay Dock ----
            CarPlayDock(
                p = p,
                timeText = timeText,
                signal = signal,
                battery = battery,
                charging = charging,
                currentView = view,
                mapIcon = currentMapIcon,
                musicIcon = musicIcon,
                phoneIcon = phoneIcon,
                onTapMap = {
                    if (view == CarPlayView.MAP) returnToDashboard()
                    else openMapFullscreen()
                },
                onTapMusic = {
                    val target = musicApp
                    if (target != null) {
                        openFullscreenApp(target)
                    } else {
                        Toast.makeText(context, "未检测到支持的音乐应用", Toast.LENGTH_SHORT).show()
                    }
                },
                onTapPhone = {
                    projectedEntry = null
                    view = if (view == CarPlayView.PHONE) CarPlayView.DASHBOARD else CarPlayView.PHONE
                },
                onToggleGrid = ::toggleHomeGrid,
                modifier = Modifier.absoluteOffset(x = dockStartX, y = 0.dp)
                    .size(width = dockWidth, height = contentH)
                    .zIndex(5f),
            )
            }
            }
        }
    }
}

@Composable
private fun CarPlayDock(
    p: CarPlayPalette,
    timeText: String,
    signal: DockSignal,
    battery: Int,
    charging: Boolean,
    currentView: CarPlayView,
    mapIcon: Bitmap?,
    musicIcon: Bitmap?,
    phoneIcon: Bitmap?,
    onTapMap: () -> Unit,
    onTapMusic: () -> Unit,
    onTapPhone: () -> Unit,
    onToggleGrid: () -> Unit,
    modifier: Modifier,
) {
    Column(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(p.dock)
            .border(0.75.dp, p.border, RoundedCornerShape(20.dp))
            .padding(vertical = 12.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // Status header
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(timeText, color = p.ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Spacer(Modifier.height(5.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                // Compact 4-bar signal
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(1.5.dp)) {
                    val available = signal != DockSignal.Unavailable
                    val bars = if (available) signal.level.coerceIn(0, 4) else 3
                    val alpha = if (available) 0.92f else 0.42f
                    listOf(4, 6, 8, 11).forEachIndexed { i, h ->
                        Box(
                            Modifier.size(width = 2.5.dp, height = h.dp)
                                .clip(RoundedCornerShape(99.dp))
                                .background(p.ink.copy(alpha = if (i < bars) alpha else 0.22f)),
                        )
                    }
                }
                // Battery capsule
                Box(
                    Modifier.size(width = 20.dp, height = 10.dp)
                        .border(1.dp, p.ink.copy(alpha = 0.78f), RoundedCornerShape(2.5.dp))
                        .padding(1.5.dp),
                ) {
                    Box(
                        Modifier.fillMaxHeight()
                            .fillMaxWidth((battery / 100f).coerceIn(0.08f, 1f))
                            .clip(RoundedCornerShape(1.dp))
                            .background(if (charging || battery > 25) p.green else p.red),
                    )
                }
            }
        }

        // 3 pinned CarPlay app icons
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            CarPlayDockIcon(
                bitmap = mapIcon,
                fallback = Icons.Rounded.Navigation,
                bgTop = Color(0xFF22C55E),
                bgBottom = Color(0xFF2563EB),
                selected = currentView == CarPlayView.MAP,
                accent = p.blue,
                onClick = onTapMap,
            )
            CarPlayDockIcon(
                bitmap = musicIcon,
                fallback = Icons.Rounded.MusicNote,
                bgTop = Color(0xFFFF5E62),
                bgBottom = Color(0xFFFF2D55),
                selected = currentView == CarPlayView.APP,
                accent = p.blue,
                onClick = onTapMusic,
            )
            CarPlayDockIcon(
                bitmap = phoneIcon,
                fallback = Icons.Rounded.Call,
                bgTop = Color(0xFF34D399),
                bgBottom = Color(0xFF16A34A),
                selected = currentView == CarPlayView.PHONE,
                accent = p.blue,
                onClick = onTapPhone,
            )
        }

        // Single bottom toggle: App Grid on Dashboard, Dashboard on all other views (authentic CarPlay)
        Box(
            Modifier.size(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(p.pill)
                .clickable(onClick = onToggleGrid),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (currentView == CarPlayView.DASHBOARD) Icons.Rounded.Apps else Icons.Rounded.Dashboard,
                contentDescription = if (currentView == CarPlayView.DASHBOARD) "应用九宫格" else "返回仪表盘",
                tint = p.ink,
                modifier = Modifier.size(26.dp),
            )
        }
    }
}

@Composable
private fun CarPlayDockIcon(
    bitmap: Bitmap?,
    fallback: ImageVector,
    bgTop: Color,
    bgBottom: Color,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    // Solid white backing under app bitmaps prevents transparent icons (e.g. AMap triangle)
    // from floating bare on the Dock, matching uniform CarPlay squircles.
    Box(
        Modifier.size(48.dp)
            .then(if (selected) Modifier.border(2.2.dp, accent, shape) else Modifier)
            .clip(shape)
            .background(
                if (bitmap != null && !bitmap.isRecycled) Brush.linearGradient(listOf(Color.White, Color(0xFFF1F5F9)))
                else Brush.linearGradient(listOf(bgTop, bgBottom)),
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null && !bitmap.isRecycled) {
            Image(bitmap.asImageBitmap(), null, Modifier.fillMaxSize().padding(3.dp).clip(RoundedCornerShape(11.dp)), contentScale = ContentScale.Fit)
        } else {
            Icon(fallback, null, tint = Color.White, modifier = Modifier.size(26.dp))
        }
    }
}

@Composable
private fun CarPlayNavCard(cue: NavigationCue, p: CarPlayPalette, modifier: Modifier) {
    val resources = carStringResources()
    val strings = remember(resources) { StatusStrings(resources::getString) }
    val localized = remember(cue, strings) { cue.withDisplayInstruction(strings) }
    val arrowIcon = cpManeuverIcon(cue.maneuver)
    val trip = cpFormatTrip(cue)

    Column(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.linearGradient(listOf(p.navStart, p.navEnd)))
            .border(0.75.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.size(58.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White.copy(alpha = 0.20f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(arrowIcon, null, tint = Color.White, modifier = Modifier.size(36.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    cue.distanceMeters?.let(::cpFormatDistance).orEmpty().ifBlank { "行驶中" },
                    color = Color.White,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                Text(
                    localized.instruction.ifBlank { localized.nextRoad }.ifBlank { "沿当前道路行驶" },
                    color = Color.White.copy(alpha = 0.94f),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (cue.lanes.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        cue.lanes.take(6).forEach { lane ->
                            Text(
                                cpLaneSymbol(lane.foregroundDirection ?: lane.direction),
                                color = if (lane.recommended) Color(0xFF5FF086) else Color.White.copy(alpha = 0.35f),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (lane.recommended) Color(0x3830D158) else Color.White.copy(alpha = 0.08f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }
        }
        if (trip.isNotBlank()) {
            Box(Modifier.fillMaxWidth().height(0.75.dp).background(Color.White.copy(alpha = 0.18f)))
            Text(trip, color = Color(0xFFBAE6FD), fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        }
    }
}

@Composable
private fun CarPlayIdleCard(
    timeText: String,
    dateText: String,
    p: CarPlayPalette,
    modifier: Modifier,
    onQuickRoute: (String) -> Unit,
) {
    Column(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(p.card)
            .border(0.75.dp, p.border, RoundedCornerShape(20.dp))
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column {
            Text(timeText, color = p.ink, fontSize = 44.sp, fontWeight = FontWeight.SemiBold, lineHeight = 46.sp)
            Spacer(Modifier.height(4.dp))
            Text(dateText, color = p.muted, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf("回家" to Icons.Rounded.Home, "去公司" to Icons.Rounded.Work).forEach { (label, icon) ->
                Row(
                    Modifier.weight(1f)
                        .height(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(p.pill)
                        .clickable { onQuickRoute(label) }
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(icon, null, tint = p.blue, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(7.dp))
                    Text(label, color = p.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun CarPlayMusicCard(
    music: NowPlaying,
    musicLabel: String,
    p: CarPlayPalette,
    modifier: Modifier,
    onOpenPlayer: () -> Unit,
) {
    val progress = remember(music.positionMs, music.durationMs, music.playing, music.positionAnchor) {
        if (music.durationMs <= 0L) 0f
        else {
            val pos = music.positionAnchor?.positionAt(SystemClock.elapsedRealtime(), music.durationMs) ?: music.positionMs
            (pos.toFloat() / music.durationMs.toFloat()).coerceIn(0f, 1f)
        }
    }
    Column(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(p.card)
            .border(0.75.dp, p.border, RoundedCornerShape(20.dp))
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onOpenPlayer),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier.size(68.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFFF97316), Color(0xFFDB2777)))),
                contentAlignment = Alignment.Center,
            ) {
                val art = music.albumArt
                if (art != null && !art.isRecycled) {
                    Image(art.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                } else {
                    Icon(Icons.Rounded.MusicNote, null, tint = Color.White, modifier = Modifier.size(32.dp))
                }
            }
            Column(Modifier.weight(1f)) {
                Text(
                    music.title.ifBlank { "未在播放" },
                    color = p.ink,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    if (music.artist.isNotBlank()) "${music.artist} · $musicLabel" else musicLabel,
                    color = p.muted,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(10.dp))
                Box(Modifier.fillMaxWidth().height(4.5.dp).clip(RoundedCornerShape(99.dp)).background(p.pill)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(progress).clip(RoundedCornerShape(99.dp)).background(p.blue))
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(46.dp).clip(CircleShape).background(p.pill).clickable { MusicBridge.previous() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.SkipPrevious, "上一首", tint = p.ink, modifier = Modifier.size(26.dp))
            }
            Box(
                Modifier.size(54.dp).clip(CircleShape).background(p.ink).clickable { MusicBridge.playPause() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (music.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    if (music.playing) "暂停" else "播放",
                    tint = if (p.dark) Color(0xFF0B0E14) else Color.White,
                    modifier = Modifier.size(30.dp),
                )
            }
            Box(
                Modifier.size(46.dp).clip(CircleShape).background(p.pill).clickable { MusicBridge.next() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.SkipNext, "下一首", tint = p.ink, modifier = Modifier.size(26.dp))
            }
        }
    }
}

@Composable
private fun CarPlayFullscreenEtaBar(cue: NavigationCue, p: CarPlayPalette, modifier: Modifier) {
    val etaFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val etaText = remember(cue.estimatedArrivalEpochSeconds, cue.remainingTimeSeconds) {
        val sec = cue.estimatedArrivalEpochSeconds?.takeIf { it > 0 }
            ?: cue.remainingTimeSeconds?.takeIf { it > 0 }?.let { System.currentTimeMillis() / 1000L + it }
        sec?.let { etaFmt.format(Date(it * 1000L)) } ?: "--:--"
    }
    val minsText = cue.remainingTimeSeconds?.takeIf { it > 0 }?.let {
        val m = (it / 60).coerceAtLeast(1)
        if (m >= 60) "${m / 60}h${m % 60}m" else "${m}分"
    } ?: "--"
    val distText = cue.remainingDistanceMeters?.takeIf { it >= 0 }?.let(::cpFormatDistance) ?: "--"

    Row(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(p.card)
            .border(0.75.dp, p.border, RoundedCornerShape(18.dp))
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EtaMetric(etaText, "到达", p)
        EtaMetric(minsText, "时间", p)
        EtaMetric(distText, "距离", p)
    }
}

@Composable
private fun EtaMetric(value: String, label: String, p: CarPlayPalette) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = p.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text(label, color = p.muted, fontSize = 11.sp)
    }
}

private data class CarPlayGridItem(
    val key: String,
    val label: String,
    val bitmap: Bitmap?,
    val icon: ImageVector,
    val colorTop: Color,
    val colorBottom: Color,
    val onClick: () -> Unit,
)

@Composable
private fun CarPlayAppGrid(
    p: CarPlayPalette,
    installedMaps: List<MapProvider>,
    currentMap: MapProvider,
    mediaApps: List<MusicApps.Entry>,
    page: Int,
    onPageChange: (Int) -> Unit,
    onSelectMap: (MapProvider) -> Unit,
    onOpenMedia: (MusicApps.Entry) -> Unit,
    onSettings: () -> Unit,
    onAbout: () -> Unit,
    onReturnCar: () -> Unit,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val hidden = CarUiSettings.hiddenCarApps
    val items = buildList {
        installedMaps
            .filter { it == currentMap || it.packageName !in hidden }
            .forEach { provider ->
                val label = carString(provider.labelRes)
                add(
                    CarPlayGridItem(
                        key = "map_${provider.id}",
                        label = label,
                        bitmap = remember(provider.packageName) { MusicApps.iconFor(context, provider.packageName) },
                        icon = Icons.Rounded.Navigation,
                        colorTop = Color(0xFF22C55E),
                        colorBottom = Color(0xFF2563EB),
                        onClick = { onSelectMap(provider) },
                    ),
                )
            }
        mediaApps
            .filter { it.packageName !in hidden }
            .forEach { app ->
                add(
                    CarPlayGridItem(
                        key = "app_${app.packageName}",
                        label = app.label,
                        bitmap = app.icon,
                    icon = if (MusicApps.isKnownPlayer(app.packageName)) Icons.Rounded.MusicNote else Icons.Rounded.Apps,
                    colorTop = Color(0xFFFF5E62),
                    colorBottom = Color(0xFFFF2D55),
                    onClick = { onOpenMedia(app) },
                ),
            )
        }
        add(CarPlayGridItem("settings", "设置", null, Icons.Rounded.Settings, Color(0xFF64748B), Color(0xFF334155), onSettings))
        add(CarPlayGridItem("about", "关于", null, Icons.Rounded.Info, Color(0xFF38BDF8), Color(0xFF2563EB), onAbout))
        add(CarPlayGridItem("car", "返回车机", null, Icons.Rounded.ExitToApp, Color(0xFF475569), Color(0xFF1E293B), onReturnCar))
    }

    val pages = remember(items.size) { ((items.size + 7) / 8).coerceAtLeast(1) }
    val safePage = page.coerceIn(0, pages - 1)
    val slice = items.drop(safePage * 8).take(8)

    Column(
        modifier.padding(horizontal = 24.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.SpaceEvenly) {
            for (rowIdx in 0..1) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    for (colIdx in 0..3) {
                        val idx = rowIdx * 4 + colIdx
                        val item = slice.getOrNull(idx)
                        if (item != null) {
                            Column(
                                Modifier.width(102.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable(onClick = item.onClick)
                                    .padding(vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Box(
                                    Modifier.size(68.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(
                                            if (item.bitmap != null && !item.bitmap.isRecycled)
                                                Brush.linearGradient(listOf(Color.White, Color(0xFFF1F5F9)))
                                            else Brush.linearGradient(listOf(item.colorTop, item.colorBottom)),
                                        )
                                        .border(0.75.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(18.dp)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (item.bitmap != null && !item.bitmap.isRecycled) {
                                        Image(item.bitmap.asImageBitmap(), null, Modifier.fillMaxSize().padding(4.dp).clip(RoundedCornerShape(14.dp)), contentScale = ContentScale.Fit)
                                    } else {
                                        Icon(item.icon, null, tint = Color.White, modifier = Modifier.size(34.dp))
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    item.label,
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        } else {
                            Spacer(Modifier.width(102.dp))
                        }
                    }
                }
            }
        }
        if (pages > 1) {
            Row(
                Modifier.fillMaxWidth().padding(top = 6.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(pages) { i ->
                    Box(
                        Modifier.padding(horizontal = 5.dp)
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(p.ink.copy(alpha = if (i == safePage) 0.95f else 0.28f))
                            .clickable { onPageChange(i) },
                    )
                }
            }
        }
    }
}

private fun cpFormatDistance(meters: Long): String =
    if (meters < 1000) "$meters 米"
    else String.format(Locale.getDefault(), "%.1f 公里", meters / 1000.0)

private fun cpFormatTrip(cue: NavigationCue): String {
    val parts = mutableListOf<String>()
    cue.remainingDistanceMeters?.takeIf { it >= 0 }?.let { parts += "剩 ${cpFormatDistance(it)}" }
    cue.remainingTimeSeconds?.takeIf { it > 0 }?.let {
        val m = (it / 60).coerceAtLeast(1)
        parts += if (m >= 60) "${m / 60}小时${m % 60}分" else "${m}分钟"
    }
    val etaSec = cue.estimatedArrivalEpochSeconds?.takeIf { it > 0 }
        ?: cue.remainingTimeSeconds?.takeIf { it > 0 }?.let { System.currentTimeMillis() / 1000L + it }
    etaSec?.let {
        parts += "${SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(it * 1000L))} 到达"
    }
    return parts.joinToString("  ·  ")
}

private fun cpManeuverIcon(maneuver: Int?): ImageVector = when (maneuver) {
    1 -> Icons.Rounded.TurnLeft
    2 -> Icons.Rounded.TurnRight
    3 -> Icons.Rounded.Straight
    4 -> Icons.Rounded.UTurnLeft
    6 -> Icons.Rounded.RoundaboutRight
    7 -> Icons.Rounded.Merge
    11 -> Icons.Rounded.RoundaboutRight
    12 -> Icons.Rounded.Flag
    13, 49 -> Icons.Rounded.TurnSlightLeft
    14, 50 -> Icons.Rounded.TurnSlightRight
    19 -> Icons.Rounded.UTurnLeft
    47 -> Icons.Rounded.TurnSharpLeft
    48 -> Icons.Rounded.TurnSharpRight
    else -> Icons.Rounded.Navigation
}

private fun cpLaneSymbol(action: Int): String = when (action) {
    0 -> "↑"; 1 -> "↰"; 2 -> "↰↑"; 3 -> "↱"; 4 -> "↑↱"; 5 -> "↶"
    6 -> "↰↱"; 7 -> "↰↑↱"; 8 -> "↷"; 9 -> "↑↶"; 10 -> "↑↷"; 11 -> "↰↶"; 12 -> "↱↷"
    else -> "·"
}
