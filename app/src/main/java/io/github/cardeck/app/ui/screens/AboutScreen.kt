package io.github.cardeck.app.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.cardeck.app.R
import io.github.cardeck.app.core.localizedStatus
import io.github.cardeck.app.settings.SettingsStore
import io.github.cardeck.app.ui.components.CardeckGroupCard
import io.github.cardeck.app.ui.components.CardeckGroupedRow
import io.github.cardeck.app.ui.components.CardeckRowDivider
import io.github.cardeck.app.ui.components.LocalFloatingNavBarClearance
import io.github.cardeck.app.ui.components.cardeckUiColors
import io.github.cardeck.app.update.InstallState
import io.github.cardeck.app.update.UpdateCenter
import io.github.cardeck.app.update.UpdateDownloadService
import io.github.cardeck.app.update.UpdateInstaller
import io.github.cardeck.app.update.UpdateUiState
import io.github.cardeck.app.ui.openUpdateBrowser

/**
 * Clean centered About screen matching the unified CarDeck grouped-card design system.
 * Intentionally omits update-source details per user preference.
 */
@Composable
fun AboutScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val c = cardeckUiColors()
    val state by UpdateCenter.state.collectAsStateWithLifecycle()
    val install by UpdateInstaller.state.collectAsStateWithLifecycle()
    val checking = state is UpdateUiState.Checking
    var versionTaps by remember { mutableIntStateOf(0) }
    var lastVersionTap by remember { mutableLongStateOf(0L) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // ---- Centered brand hero ----
        Column(
            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                Modifier.size(76.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        Brush.linearGradient(
                            colorStops = arrayOf(
                                0f to Color(0xFF1E9BFF),
                                0.55f to Color(0xFF0A66FF),
                                1f to Color(0xFF08245E),
                            ),
                        ),
                    )
                    .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(22.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_cardeck_fg),
                    contentDescription = "CarDeck",
                    modifier = Modifier.fillMaxSize().scale(1.28f),
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "CarDeck",
                    color = c.text,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.4).sp,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "v${UpdateCenter.currentVersion} · 开源无线 CarPlay 伴侣",
                    color = c.muted,
                    fontSize = 12.sp,
                )
            }

            val downloading = install as? InstallState.Downloading
            if (downloading != null) {
                Text(
                    text = stringResource(
                        if (downloading.waiting) R.string.phone_update_waiting else R.string.phone_update_progress,
                        downloading.percent,
                    ),
                    color = c.muted,
                    fontSize = 12.sp,
                )
                OutlinedButton(
                    onClick = { UpdateDownloadService.cancel(context, downloading) },
                    shape = RoundedCornerShape(99.dp),
                ) {
                    Text(stringResource(R.string.phone_cancel), color = c.text)
                }
            } else {
                when (val s = state) {
                    is UpdateUiState.Available -> {
                        Text(
                            text = stringResource(R.string.phone_update_available_versions, s.info.version, UpdateCenter.currentVersion),
                            color = c.green,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                        )
                        if (s.info.notes.isNotBlank()) {
                            Text(
                                text = s.info.notes.take(360),
                                color = c.muted,
                                fontSize = 12.sp,
                                maxLines = 5,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }
                        Button(
                            onClick = {
                                if (s.info.apkUrl != null) UpdateInstaller.download(context, s.info)
                                else openUrl(context, s.info.pageUrl)
                            },
                            shape = RoundedCornerShape(99.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = c.green, contentColor = Color.White),
                            modifier = Modifier.height(42.dp),
                        ) {
                            Text(
                                text = if (s.info.apkUrl != null) stringResource(R.string.phone_download_update)
                                else stringResource(R.string.phone_open_release_page),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        if (s.info.apkUrl != null) {
                            OutlinedButton(
                                onClick = { openUpdateBrowser(context, s.info) },
                                shape = RoundedCornerShape(99.dp),
                            ) {
                                Text(stringResource(R.string.phone_update_browser), color = c.blue, fontSize = 13.sp)
                            }
                        }
                    }

                    else -> {
                        val statusMsg = when (s) {
                            is UpdateUiState.UpToDate -> stringResource(R.string.phone_up_to_date, s.latest) to c.muted
                            is UpdateUiState.Failed -> stringResource(R.string.phone_update_check_failed, s.message.localizedStatus()) to c.red
                            UpdateUiState.Checking -> stringResource(R.string.phone_checking_for_updates) to c.muted
                            else -> null
                        }
                        statusMsg?.let { (msg, col) ->
                            Text(
                                text = msg,
                                color = col,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }
                        Button(
                            onClick = { UpdateCenter.check(context) },
                            enabled = !checking,
                            shape = RoundedCornerShape(99.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = c.blue,
                                contentColor = Color.White,
                                disabledContainerColor = c.blue.copy(alpha = 0.4f),
                            ),
                            modifier = Modifier.height(42.dp),
                        ) {
                            Text(
                                text = if (checking) stringResource(R.string.phone_checking)
                                else stringResource(R.string.phone_check_for_updates),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp),
                            )
                        }
                    }
                }
            }
        }

        // ---- Version details card ----
        CardeckGroupCard {
            AboutKeyValueRow(
                label = "当前版本",
                value = "${UpdateCenter.currentVersion} (${UpdateCenter.currentBuild})",
                monospace = true,
                onClick = {
                    if (!SettingsStore.developerMenuVisible) {
                        val now = SystemClock.uptimeMillis()
                        if (now - lastVersionTap > 2_000L) versionTaps = 0
                        lastVersionTap = now
                        if (++versionTaps == 10) {
                            versionTaps = 0
                            SettingsStore.showDeveloperMenu()
                            Toast.makeText(context, R.string.phone_developer_mode_enabled, Toast.LENGTH_SHORT).show()
                        }
                    }
                },
            )
            CardeckRowDivider(insetStart = 14.dp)
            AboutKeyValueRow(
                label = "核心引擎",
                value = "Rust · arm64-v8a",
                monospace = true,
            )
        }

        // ---- Open source repositories & attribution ----
        CardeckGroupCard {
            CardeckGroupedRow(
                icon = Icons.Rounded.Code,
                iconBg = Color(0xFF1F2937),
                title = "GitHub 仓库",
                subtitle = "github.com/yentownj/CarDeck",
                onClick = { openUrl(context, "https://github.com/yentownj/CarDeck") },
            )
            CardeckRowDivider()
            CardeckGroupedRow(
                icon = Icons.Rounded.Link,
                iconBg = Color(0xFFDC2626),
                title = "Gitee 镜像仓库",
                subtitle = "gitee.com/yentown/CarDeck",
                onClick = { openUrl(context, "https://gitee.com/yentown/CarDeck") },
            )
            CardeckRowDivider()
            CardeckGroupedRow(
                icon = Icons.Rounded.Favorite,
                iconBg = Color(0xFF16A34A),
                title = "上游开源致谢",
                subtitle = "fw867/hypercar · GPL v3",
                onClick = { openUrl(context, "https://github.com/fw867/hypercar") },
            )
        }

        Spacer(Modifier.height(10.dp + LocalFloatingNavBarClearance.current))
    }
}

@Composable
private fun AboutKeyValueRow(
    label: String,
    value: String,
    monospace: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val c = cardeckUiColors()
    androidx.compose.foundation.layout.Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = c.muted, fontSize = 14.sp)
        Text(
            text = value,
            color = c.text,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            fontFamily = if (monospace) FontFamily.Monospace else FontFamily.Default,
        )
    }
}

private fun openUrl(context: android.content.Context, url: String) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
