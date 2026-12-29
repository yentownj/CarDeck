package io.github.cardeck.app.carui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.CallLog
import android.provider.ContactsContract
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallMissed
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private enum class CpPhoneTab(val label: String, val icon: ImageVector) {
    FAVORITES("收藏", Icons.Rounded.Star),
    RECENTS("最近", Icons.Rounded.Schedule),
    CONTACTS("通讯录", Icons.Rounded.Contacts),
    KEYPAD("键盘", Icons.Rounded.Dialpad),
}

private data class CpPhoneEntry(
    val id: String,
    val name: String,
    val number: String,
    val callType: Int = 0, // 1 incoming, 2 outgoing, 3 missed
    val timestampMs: Long = 0L,
)

private val CpTimeFmt = DateTimeFormatter.ofPattern("HH:mm")
private val CpDateShortFmt = DateTimeFormatter.ofPattern("M/d")

/**
 * Native CarPlay-style Phone app rendered directly in Compose (0ms open, no virtual display lag).
 * Places calls via ACTION_CALL when CALL_PHONE is granted (or ACTION_DIAL fallback) over Bluetooth HFP.
 */
@Composable
internal fun CarPlayPhonePage(
    p: CarPlayPalette,
    modifier: Modifier,
    onOpenSystemDialer: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val hasCallLog = remember(context) {
        context.checkSelfPermission(Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED
    }
    val hasContacts = remember(context) {
        context.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
    }

    var tab by remember {
        mutableStateOf(
            when {
                hasCallLog -> CpPhoneTab.RECENTS
                hasContacts -> CpPhoneTab.FAVORITES
                else -> CpPhoneTab.KEYPAD
            },
        )
    }
    var favorites by remember { mutableStateOf<List<CpPhoneEntry>>(emptyList()) }
    var recents by remember { mutableStateOf<List<CpPhoneEntry>>(emptyList()) }
    var contacts by remember { mutableStateOf<List<CpPhoneEntry>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    var dialed by remember { mutableStateOf("") }

    LaunchedEffect(context, hasCallLog, hasContacts) {
        val data = withContext(Dispatchers.IO) {
            Triple(
                if (hasContacts) loadStarredContacts(context) else emptyList(),
                if (hasCallLog) loadRecentCalls(context) else emptyList(),
                if (hasContacts) loadAllContacts(context) else emptyList(),
            )
        }
        favorites = data.first
        recents = data.second
        contacts = data.third
        loaded = true
    }

    fun placeCall(rawNumber: String) {
        val num = rawNumber.filter { it.isDigit() || it in "+*#" }
        if (num.isBlank()) return
        val canDirectCall = context.checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
        val action = if (canDirectCall) Intent.ACTION_CALL else Intent.ACTION_DIAL
        val intent = Intent(action, Uri.parse("tel:${Uri.encode(num)}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching {
            context.startActivity(intent)
            Toast.makeText(context, "正在呼叫 $num", Toast.LENGTH_SHORT).show()
        }.onFailure {
            Toast.makeText(context, "无法发起通话", Toast.LENGTH_SHORT).show()
        }
    }

    Column(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(p.card)
            .border(0.75.dp, p.border, RoundedCornerShape(20.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // ---- CarPlay Top Tab Bar ----
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                Modifier.weight(1f)
                    .height(42.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(p.pill)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                CpPhoneTab.entries.forEach { item ->
                    val active = tab == item
                    Row(
                        Modifier.weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(11.dp))
                            .background(if (active) p.blue else Color.Transparent)
                            .clickable { tab = item },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = null,
                            tint = if (active) Color.White else p.muted,
                            modifier = Modifier.size(17.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = item.label,
                            color = if (active) Color.White else p.ink,
                            fontSize = 14.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                        )
                    }
                }
            }
            if (onOpenSystemDialer != null) {
                Box(
                    Modifier.size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(p.pill)
                        .clickable(onClick = onOpenSystemDialer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.OpenInNew, contentDescription = "系统电话", tint = p.muted, modifier = Modifier.size(18.dp))
                }
            }
        }

        // ---- Body ----
        Box(Modifier.fillMaxWidth().weight(1f)) {
            when (tab) {
                CpPhoneTab.FAVORITES -> {
                    when {
                        !hasContacts -> PhonePermissionHint(p, "请在手机 CarDeck「权限与后台」开启通讯录权限")
                        loaded && favorites.isEmpty() -> PhonePermissionHint(p, "暂无收藏联系人，可在「最近」或「键盘」拨号")
                        else -> PhoneEntryList(entries = favorites, p = p, showCallType = false, onCall = ::placeCall)
                    }
                }
                CpPhoneTab.RECENTS -> {
                    when {
                        !hasCallLog -> PhonePermissionHint(p, "请在手机 CarDeck「权限与后台」开启通话记录权限")
                        loaded && recents.isEmpty() -> PhonePermissionHint(p, "暂无最近通话记录")
                        else -> PhoneEntryList(entries = recents, p = p, showCallType = true, onCall = ::placeCall)
                    }
                }
                CpPhoneTab.CONTACTS -> {
                    when {
                        !hasContacts -> PhonePermissionHint(p, "请在手机 CarDeck「权限与后台」开启通讯录权限")
                        loaded && contacts.isEmpty() -> PhonePermissionHint(p, "通讯录为空")
                        else -> PhoneEntryList(entries = contacts, p = p, showCallType = false, onCall = ::placeCall)
                    }
                }
                CpPhoneTab.KEYPAD -> {
                    CarPlayDialpad(
                        number = dialed,
                        p = p,
                        onAppend = { if (dialed.length < 24) dialed += it },
                        onDelete = { if (dialed.isNotEmpty()) dialed = dialed.dropLast(1) },
                        onClear = { dialed = "" },
                        onCall = { placeCall(dialed) },
                    )
                }
            }
        }
    }
}

@Composable
private fun PhonePermissionHint(p: CarPlayPalette, text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.Phone, null, tint = p.muted.copy(alpha = 0.55f), modifier = Modifier.size(34.dp))
            Text(text, color = p.muted, fontSize = 14.sp, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun PhoneEntryList(
    entries: List<CpPhoneEntry>,
    p: CarPlayPalette,
    showCallType: Boolean,
    onCall: (String) -> Unit,
) {
    LazyColumn(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items(entries, key = { it.id }) { item ->
            val missed = showCallType && item.callType == 3
            Row(
                Modifier.fillMaxWidth()
                    .height(56.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(p.pill.copy(alpha = 0.55f))
                    .clickable { onCall(item.number) }
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    Modifier.size(36.dp).clip(CircleShape).background(if (missed) p.red.copy(alpha = 0.16f) else p.blue.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (showCallType) {
                        val icon = when (item.callType) {
                            1 -> Icons.AutoMirrored.Rounded.CallReceived
                            2 -> Icons.AutoMirrored.Rounded.CallMade
                            3 -> Icons.AutoMirrored.Rounded.CallMissed
                            else -> Icons.Rounded.Call
                        }
                        Icon(icon, null, tint = if (missed) p.red else p.blue, modifier = Modifier.size(18.dp))
                    } else {
                        val initial = item.name.firstOrNull()?.uppercaseChar()?.toString() ?: "#"
                        Text(initial, color = p.blue, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = item.name.ifBlank { item.number },
                        color = if (missed) p.red else p.ink,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (item.name.isBlank()) "点击直接拨出" else item.number,
                        color = p.muted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (showCallType && item.timestampMs > 0L) {
                    Text(
                        text = formatCallTime(item.timestampMs),
                        color = p.muted,
                        fontSize = 12.sp,
                        maxLines = 1,
                    )
                }
                Box(
                    Modifier.size(34.dp).clip(CircleShape).background(p.green.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Call, null, tint = p.green, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun CarPlayDialpad(
    number: String,
    p: CarPlayPalette,
    onAppend: (String) -> Unit,
    onDelete: () -> Unit,
    onClear: () -> Unit,
    onCall: () -> Unit,
) {
    Row(
        Modifier.fillMaxSize().padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        // Left: Number preview + Call button (comfortable horizontal CarPlay ergonomics)
        Column(
            Modifier.weight(1f).fillMaxHeight(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = number.ifBlank { "输入号码" },
                color = if (number.isBlank()) p.muted else p.ink,
                fontSize = if (number.length > 12) 26.sp else 34.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(64.dp)
                        .clip(CircleShape)
                        .background(if (number.isNotBlank()) p.green else p.green.copy(alpha = 0.45f))
                        .clickable(enabled = number.isNotBlank(), onClick = onCall),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Call, contentDescription = "拨打", tint = Color.White, modifier = Modifier.size(30.dp))
                }
                if (number.isNotEmpty()) {
                    Box(
                        Modifier.size(48.dp)
                            .clip(CircleShape)
                            .background(p.pill)
                            .clickable(onClick = onDelete),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Backspace, contentDescription = "删除", tint = p.ink, modifier = Modifier.size(22.dp))
                    }
                    Box(
                        Modifier.height(40.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(p.pill)
                            .clickable(onClick = onClear)
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("清空", color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }

        // Right: Compact 3×4 tactile CarPlay keypad
        val rows = listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf("*", "0", "#"),
        )
        Column(
            Modifier.width(280.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            rows.forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { key ->
                        Box(
                            Modifier.weight(1f)
                                .height(56.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(p.pill)
                                .clickable { onAppend(key) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(key, color = p.ink, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

private fun formatCallTime(timestampMs: Long): String {
    val zone = ZoneId.systemDefault()
    val zdt = Instant.ofEpochMilli(timestampMs).atZone(zone)
    val today = LocalDate.now(zone)
    return when (zdt.toLocalDate()) {
        today -> zdt.format(CpTimeFmt)
        today.minusDays(1) -> "昨天"
        else -> zdt.format(CpDateShortFmt)
    }
}

private fun loadRecentCalls(context: Context): List<CpPhoneEntry> {
    val uri = CallLog.Calls.CONTENT_URI.buildUpon().appendQueryParameter(CallLog.Calls.LIMIT_PARAM_KEY, "40").build()
    return runCatching {
        context.contentResolver.query(
            uri,
            arrayOf(CallLog.Calls._ID, CallLog.Calls.CACHED_NAME, CallLog.Calls.NUMBER, CallLog.Calls.TYPE, CallLog.Calls.DATE),
            "${CallLog.Calls.NUMBER_PRESENTATION}=?",
            arrayOf(CallLog.Calls.PRESENTATION_ALLOWED.toString()),
            CallLog.Calls.DEFAULT_SORT_ORDER,
        )?.use { c ->
            buildList {
                while (c.moveToNext() && size < 40) {
                    val number = c.getString(2)?.takeIf { it.isNotBlank() } ?: continue
                    val type = when (c.getInt(3)) {
                        CallLog.Calls.INCOMING_TYPE -> 1
                        CallLog.Calls.OUTGOING_TYPE -> 2
                        CallLog.Calls.MISSED_TYPE -> 3
                        else -> 0
                    }
                    add(CpPhoneEntry(id = "r_${c.getLong(0)}", name = c.getString(1).orEmpty(), number = number, callType = type, timestampMs = c.getLong(4)))
                }
            }
        }.orEmpty()
    }.getOrDefault(emptyList())
}

private fun loadStarredContacts(context: Context): List<CpPhoneEntry> = runCatching {
    context.contentResolver.query(
        ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
        arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
        ),
        "${ContactsContract.CommonDataKinds.Phone.STARRED}=? AND ${ContactsContract.CommonDataKinds.Phone.NUMBER} IS NOT NULL",
        arrayOf("1"),
        "${ContactsContract.CommonDataKinds.Phone.SORT_KEY_PRIMARY} ASC",
    )?.use { c ->
        val seen = mutableSetOf<Long>()
        buildList {
            while (c.moveToNext() && size < 60) {
                val id = c.getLong(0)
                val number = c.getString(2)?.takeIf { it.isNotBlank() } ?: continue
                if (seen.add(id)) {
                    add(CpPhoneEntry(id = "f_$id", name = c.getString(1).orEmpty(), number = number))
                }
            }
        }
    }.orEmpty()
}.getOrDefault(emptyList())

private fun loadAllContacts(context: Context): List<CpPhoneEntry> = runCatching {
    context.contentResolver.query(
        ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
        arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
        ),
        "${ContactsContract.CommonDataKinds.Phone.NUMBER} IS NOT NULL",
        null,
        "${ContactsContract.CommonDataKinds.Phone.SORT_KEY_PRIMARY} ASC",
    )?.use { c ->
        val seen = mutableSetOf<Long>()
        buildList {
            while (c.moveToNext() && size < 150) {
                val id = c.getLong(0)
                val number = c.getString(2)?.takeIf { it.isNotBlank() } ?: continue
                if (seen.add(id)) {
                    add(CpPhoneEntry(id = "c_$id", name = c.getString(1).orEmpty(), number = number))
                }
            }
        }
    }.orEmpty()
}.getOrDefault(emptyList())
