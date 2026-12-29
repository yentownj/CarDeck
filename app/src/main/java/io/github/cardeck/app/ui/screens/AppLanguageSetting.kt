package io.github.cardeck.app.ui.screens

import android.app.LocaleConfig
import android.app.LocaleManager
import android.os.Build
import android.os.LocaleList
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.cardeck.app.R
import io.github.cardeck.app.ui.components.CardeckGroupedRow
import io.github.cardeck.app.ui.components.CardeckRowDivider
import io.github.cardeck.app.ui.components.cardeckUiColors
import java.util.Locale

/** Unified clickable row + dialog for selecting App Language (matches supported_locales.xml). */
@Composable
internal fun AppLanguageRow() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val context = LocalContext.current
    val c = cardeckUiColors()
    val manager = context.getSystemService(LocaleManager::class.java)
    val systemLabel = stringResource(R.string.language_system)
    val configuration = LocalConfiguration.current
    val options = remember(context, systemLabel) {
        buildList {
            add("" to systemLabel)
            val supported = LocaleConfig(context).supportedLocales ?: return@buildList
            for (index in 0 until supported.size()) {
                val locale = supported[index]
                val tag = locale.toLanguageTag()
                val label = if (tag == "zh-Hans") "简体中文" else locale.getDisplayName(locale)
                add(tag to label)
            }
        }
    }
    val requested = manager.applicationLocales.takeUnless { it.isEmpty }?.get(0)
    val currentTag = options.firstOrNull { (tag, _) ->
        requested != null && tag.isNotEmpty() &&
            LocaleList.matchesLanguageAndScript(requested, Locale.forLanguageTag(tag))
    }?.first.orEmpty()
    var selected by remember(currentTag, configuration) { mutableStateOf(currentTag) }
    var dialogOpen by remember { mutableStateOf(false) }
    val currentLabel = options.firstOrNull { it.first == selected }?.second ?: systemLabel

    CardeckGroupedRow(
        icon = Icons.Rounded.Language,
        iconBg = c.blue,
        title = "应用语言",
        trailingText = currentLabel,
        onClick = { dialogOpen = true },
    )

    if (dialogOpen) {
        AlertDialog(
            onDismissRequest = { dialogOpen = false },
            containerColor = c.card,
            title = { Text("应用语言", color = c.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                Column {
                    options.forEachIndexed { idx, (tag, label) ->
                        if (idx > 0) CardeckRowDivider(insetStart = 0.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    manager.applicationLocales = LocaleList.forLanguageTags(tag)
                                    selected = tag
                                    dialogOpen = false
                                }
                                .padding(vertical = 13.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(label, color = c.text, fontSize = 15.sp, fontWeight = if (tag == selected) FontWeight.SemiBold else FontWeight.Normal)
                            if (tag == selected) {
                                Icon(Icons.Rounded.Check, contentDescription = null, tint = c.blue)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { dialogOpen = false }) {
                    Text("取消", color = c.blue)
                }
            },
        )
    }
}

@Composable
internal fun AppLanguageSetting() = AppLanguageRow()
