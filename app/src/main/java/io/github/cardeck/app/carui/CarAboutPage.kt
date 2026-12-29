package io.github.cardeck.app.carui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.cardeck.app.BuildConfig
import io.github.cardeck.app.R

@Composable
fun CarAboutPage(modifier: Modifier = Modifier, onBack: () -> Unit) {
    val dark = CarDark
    val panelBg = if (dark) Color(0xE61A1F2B) else Color(0xF5FFFFFF)
    val borderCol = if (dark) Color(0x22FFFFFF) else Color(0x1C0F172A)
    val ink = if (dark) Color(0xFFF8FAFC) else Color(0xFF0F172A)
    val muted = if (dark) Color(0xFFA8B3C7) else Color(0xFF475569)
    val blue = if (dark) Color(0xFF0A84FF) else Color(0xFF007AFF)
    val chipBg = if (dark) Color(0x1CFFFFFF) else Color(0x0D0F172A)
    val divCol = if (dark) Color(0x18FFFFFF) else Color(0x120F172A)

    BackHandler(onBack = onBack)

    Column(
        modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(20.dp))
            .background(panelBg)
            .border(0.75.dp, borderCol, RoundedCornerShape(20.dp))
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onBack)
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.ChevronLeft, "返回", tint = blue, modifier = Modifier.size(22.dp))
                Text("返回", color = blue, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            }
        }

        Box(
            Modifier.size(72.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(
                    Brush.linearGradient(
                        0f to Color(0xFF1E9BFF),
                        0.55f to Color(0xFF0A66FF),
                        1f to Color(0xFF08245E),
                    ),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_cardeck_fg),
                contentDescription = "CarDeck",
                modifier = Modifier.fillMaxSize().scale(1.26f),
            )
        }
        Spacer(Modifier.height(10.dp))
        Text("CarDeck", color = ink, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text("v${BuildConfig.VERSION_NAME} · 开源无线 CarPlay 伴侣", color = muted, fontSize = 13.sp)
        Spacer(Modifier.height(16.dp))

        Column(
            Modifier.widthIn(max = 460.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(chipBg),
        ) {
            CarAboutRow("版本", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", ink, muted)
            HorizontalDivider(Modifier.padding(start = 14.dp), color = divCol)
            CarAboutRow("GitHub", "github.com/yentownj/CarDeck", ink, muted)
            HorizontalDivider(Modifier.padding(start = 14.dp), color = divCol)
            CarAboutRow("Gitee", "gitee.com/yentown/CarDeck", ink, muted)
            HorizontalDivider(Modifier.padding(start = 14.dp), color = divCol)
            CarAboutRow("上游致谢", "fw867/hypercar · GPL v3", ink, muted)
        }
    }
}

@Composable
private fun CarAboutRow(label: String, value: String, ink: Color, muted: Color) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = muted, fontSize = 13.sp)
        Text(value, color = ink, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}
