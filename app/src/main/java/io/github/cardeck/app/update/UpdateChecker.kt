package io.github.cardeck.app.update

import android.content.Context
import io.github.cardeck.app.BuildConfig
import io.github.cardeck.app.session.CarDeckRepo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * 自动更新：读 GitHub Releases API 比较版本。
 *
 * 本地和 CI 均读取 version.properties，Release tag 为 v<versionName>。
 * 显示版本和安装编号独立递增；更新比较使用显示版本，不从版本名推算安装编号。
 * 重复开发构建保留当前版本，发布新代码前统一升级版本文件。
 *
 * 不引第三方 HTTP/JSON 依赖：`HttpURLConnection` + `org.json` 足够，
 * 也避免为了一个检查功能把 APK 撑大（本项目刚把体积压到 3.3MB）。
 */
data class ReleaseInfo(
    val tag: String,
    val version: String,
    val notes: String,
    val pageUrl: String,
    val apkUrl: String?,
    val apkSize: Long,
    val publishedAt: String,
    val sha256: String? = null,
) {
    // CI puts one commit subject per bullet before the comparison and APK sections.
    internal fun updateTitles(): List<String> {
        val lines = notes.lineSequence().map(String::trim).dropWhile { it.isBlank() || it.startsWith('#') }
        val type = Regex("""^(?:feat|fix|perf|refactor|chore|docs|test|build|ci|style|revert)(?:\([^)]*\))?!?[:：]\s*""",
            RegexOption.IGNORE_CASE)
        val link = Regex("""\[([^]]+)]\(https?://[^)]+\)""")
        val change = Regex("""^[-*+]\s+""")
        return lines.takeWhile { change.containsMatchIn(it) }
            .map { line ->
                line.replaceFirst(change, "").substringBeforeLast(" ([")
                    .replace(link, "$1").replace("**", "").replace("`", "").trim()
                    .replaceFirst(type, "").trim()
            }
            .filter { it.isNotBlank() }.distinct().toList()
    }
}

sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState
    data class UpToDate(val latest: String) : UpdateUiState
    data class Available(val info: ReleaseInfo) : UpdateUiState
    data class Failed(val message: String) : UpdateUiState
}

/** Main-thread state shared by the About page and foreground starts. */
internal class UpdateChecks {
    private val resultState = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    private val offer = MutableStateFlow<ReleaseInfo?>(null)
    val state = resultState.asStateFlow()
    val pending = offer.asStateFlow()
    private var startupRequested = false

    fun begin(startup: Boolean): Boolean {
        if (startup && pending.value != null) return false
        if (startup) startupRequested = true
        if (state.value == UpdateUiState.Checking) return false
        resultState.value = UpdateUiState.Checking
        return true
    }

    fun disableStartup() {
        startupRequested = false
        offer.value = null
    }

    fun take(info: ReleaseInfo) = offer.compareAndSet(info, null)

    // Start the six-hour cooldown only when there is no reminder left to deliver.
    fun finish(result: UpdateUiState, previousTag: String?): Boolean {
        resultState.value = result
        // A manual refresh can finish while a startup reminder is queued behind
        // the installer. Refresh that reminder, but never recreate a consumed one.
        val startup = startupRequested
        startupRequested = false
        if (!startup && offer.value == null) return false
        when (result) {
            is UpdateUiState.Available ->
                offer.value = result.info.takeIf { UpdateCenter.shouldOffer(it.version, previousTag) }
            is UpdateUiState.UpToDate -> offer.value = null
            else -> return false
        }
        return startup && offer.value == null
    }
}

object UpdateCenter {

    private const val GITEE_REPO = "yentown/CarDeck"
    private const val GITHUB_REPO = "yentownj/CarDeck"
    private const val GITEE_API = "https://gitee.com/api/v5/repos/$GITEE_REPO/releases/latest"
    private const val API = "https://api.github.com/repos/$GITHUB_REPO/releases/latest"
    private const val PREFS = "cardeck_update"
    private const val KEY_LAST_CHECK = "last_auto_check_at"
    private const val KEY_DISMISSED = "dismissed_tag"
    private const val KEY_STARTUP = "check_on_startup"

    /** 自动检查间隔：6 小时（手动检查不受限）。 */
    private const val AUTO_CHECK_INTERVAL_MS = 6 * 60 * 60 * 1000L

    private val checks = UpdateChecks()
    val state: StateFlow<UpdateUiState> = checks.state
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    internal val startupOffer: StateFlow<ReleaseInfo?> = checks.pending

    /** 当前安装版本（来自共享版本文件）。 */
    val currentVersion: String get() = BuildConfig.VERSION_NAME

    val currentBuild: Int get() = BuildConfig.VERSION_CODE

    fun startupEnabled(context: Context) = prefs(context).getBoolean(KEY_STARTUP, true)

    fun setStartupEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_STARTUP, enabled).apply()
        if (!enabled) checks.disableStartup()
    }

    internal fun due(enabled: Boolean, last: Long, now: Long) =
        enabled && (last <= 0 || now < last || now - last >= AUTO_CHECK_INTERVAL_MS)

    internal fun shouldOffer(version: String, previousTag: String?) =
        previousTag.isNullOrBlank() || isNewer(version, previousTag.trimStart('v', 'V'))

    // Only a foreground UI consumes an offer. Reuse the old "later" key for upgrades.
    internal fun takeStartupOffer(context: Context, info: ReleaseInfo): Boolean {
        if (!checks.take(info) || !startupEnabled(context)) return false
        val prefs = prefs(context)
        if (!shouldOffer(info.version, prefs.getString(KEY_DISMISSED, null))) return false
        prefs.edit().putString(KEY_DISMISSED, info.tag).putLong(KEY_LAST_CHECK, System.currentTimeMillis()).apply()
        CarDeckRepo.log("UPDATE: 启动提醒已显示 ${info.tag}")
        return true
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Share one check across tab changes. A manual check only updates the About page. */
    fun check(context: Context, startup: Boolean = false) {
        val app = context.applicationContext
        val prefs = prefs(app)
        if (startup) {
            val enabled = startupEnabled(app)
            val last = prefs.getLong(KEY_LAST_CHECK, 0L)
            val now = System.currentTimeMillis()
            if (!due(enabled, last, now)) {
                CarDeckRepo.log(if (enabled) "UPDATE: 自动检查间隔未到，距上次 ${(now - last) / 60000} 分钟" else "UPDATE: 启动检查已关闭")
                return
            }
        }
        if (!checks.begin(startup)) return
        scope.launch {
            val result = load(app)
            val previous = prefs.getString(KEY_DISMISSED, null)
            if (checks.finish(result, previous)) {
                prefs.edit().putLong(KEY_LAST_CHECK, System.currentTimeMillis()).apply()
            }
            val outcome = when (result) {
                is UpdateUiState.Available -> "latest=${result.info.version} seen=$previous pending=${startupOffer.value?.tag}"
                is UpdateUiState.UpToDate -> "latest=${result.latest} 无需升级"
                is UpdateUiState.Failed -> "检查失败 ${result.message.take(120)}"
                else -> return@launch
            }
            CarDeckRepo.log("UPDATE: startup=$startup current=$currentVersion $outcome")
        }
    }

    private suspend fun load(context: Context): UpdateUiState =
        try {
            val latest = fetchLatest(context)
            when {
                latest == null -> UpdateUiState.Failed("仓库还没有发布任何 Release")
                isNewer(latest.version, currentVersion) -> UpdateUiState.Available(latest)
                else -> UpdateUiState.UpToDate(latest.version)
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            UpdateUiState.Failed(e.message ?: "检查失败")
        }

    private suspend fun fetchLatest(context: Context): ReleaseInfo? = withContext(Dispatchers.IO) {
        // 国内优先 Gitee Releases，失败或无 Release 时自动回退 GitHub Releases。
        // 两者均走 InternetRoute（连着车机热点时自动切蜂窝流量），并校验 SHA-256。
        val sources = listOf(
            SourceSpec("Gitee", GITEE_API, "https://gitee.com/$GITEE_REPO/releases"),
            SourceSpec("GitHub", API, "https://github.com/$GITHUB_REPO/releases"),
        )
        var lastError: Exception? = null
        var sawMissing = false
        var fallbackWithoutApk: ReleaseInfo? = null
        for (src in sources) {
            try {
                val info = fetchFromSource(context, src)
                if (info == null) {
                    sawMissing = true
                } else if (info.apkUrl != null && info.apkSize > 0L) {
                    // Never downgrade to an older source just because the newer release lacked an APK.
                    val pendingNoApk = fallbackWithoutApk
                    if (pendingNoApk == null || !isNewer(pendingNoApk.version, info.version)) {
                        return@withContext info
                    }
                } else {
                    val reason = if (info.apkUrl == null) "has no APK asset" else "has unknown APK size"
                    CarDeckRepo.log("UPDATE: ${src.name} release ${info.tag} $reason, checking fallback source")
                    val current = fallbackWithoutApk
                    if (current == null ||
                        isNewer(info.version, current.version) ||
                        (info.version == current.version && info.apkUrl != null && current.apkUrl == null)
                    ) {
                        fallbackWithoutApk = info
                    }
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                CarDeckRepo.log("UPDATE: ${src.name} check failed: ${e.message}")
                lastError = e
            }
        }
        if (fallbackWithoutApk != null) return@withContext fallbackWithoutApk
        if (sawMissing && lastError == null) return@withContext null
        throw lastError ?: IllegalStateException("检查更新失败")
    }

    private data class SourceSpec(val name: String, val apiUrl: String, val releasesBase: String)

    private fun fetchFromSource(context: Context, src: SourceSpec): ReleaseInfo? {
        val conn = io.github.cardeck.app.net.InternetRoute.open(context, src.apiUrl).apply {
            requestMethod = "GET"
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "CarDeck/${BuildConfig.VERSION_NAME}")
        }
        try {
            val code = conn.responseCode
            if (code == 404) return null
            if (code == 403) {
                throw IllegalStateException("${src.name} API 限流（稍后再试）")
            }
            if (code !in 200..299) throw IllegalStateException("${src.name} 返回 HTTP $code")
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val parsed = parseReleaseFrom(json, src.releasesBase) ?: return null
            // Gitee API v5 returns "size": null for release attachments; fetch Content-Length via HEAD.
            val size = if (parsed.apkSize > 0L || parsed.apkUrl == null) parsed.apkSize
                else resolveContentLength(context, parsed.apkUrl)
            return if (size == parsed.apkSize) parsed else parsed.copy(apkSize = size)
        } finally {
            conn.disconnect()
        }
    }

    private fun resolveContentLength(context: Context, url: String): Long = runCatching {
        val conn = io.github.cardeck.app.net.InternetRoute.open(context, url).apply {
            requestMethod = "HEAD"
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "CarDeck/${BuildConfig.VERSION_NAME}")
        }
        try {
            if (conn.responseCode in 200..299) conn.contentLengthLong.coerceAtLeast(0L) else 0L
        } finally {
            conn.disconnect()
        }
    }.getOrDefault(0L)

    internal fun parseRelease(json: JSONObject): ReleaseInfo? =
        parseReleaseFrom(json, "https://github.com/$GITHUB_REPO/releases")

    private fun parseReleaseFrom(json: JSONObject, releasesBase: String): ReleaseInfo? {
        val tag = json.optString("tag_name")
        val expected = releaseAsset(tag, 0, null, releasesBase) ?: return null
        val targetName = expected.apkUrl?.substringAfterLast('/')
        val apk = json.optJSONArray("assets")?.let { assets ->
            (0 until assets.length()).asSequence().mapNotNull(assets::optJSONObject)
                .firstOrNull {
                    it.optString("name") == targetName &&
                        it.optString("browser_download_url").startsWith("https://")
                }
        }
        val notes = json.optString("body").trim()
        val digestHash = apk?.optString("digest")?.takeIf { it.isNotBlank() && it != "null" }?.removePrefix("sha256:")
        val noteHash = Regex("""SHA-256\s*\|\s*`?([0-9a-fA-F]{64})`?""").find(notes)?.groupValues?.get(1)?.lowercase()
        val resolvedUrl = apk?.optString("browser_download_url")?.takeIf { it.isNotBlank() }
        val published = json.optString("published_at").ifBlank { json.optString("created_at") }
        return expected.copy(
            notes = notes,
            publishedAt = published,
            apkUrl = resolvedUrl,
            apkSize = apk?.optLong("size") ?: 0L,
            sha256 = digestHash ?: noteHash,
        )
    }

    internal fun releaseAsset(
        tag: String,
        size: Long,
        hash: String?,
        base: String = "https://github.com/$GITHUB_REPO/releases",
    ): ReleaseInfo? {
        if (!tag.matches(Regex("""[vV]?\d+(\.\d+){1,4}"""))) return null
        val version = tag.trimStart('v', 'V')
        val name = "CarDeck-$version-release.apk"
        val url = "$base/download/$tag/$name"
        return ReleaseInfo(tag, version, "", "$base/tag/$tag", url, size, "", hash)
    }

    /**
     * 版本比较：按 `.` 拆段做数值比较，缺失段按 0 处理（`0.1.0` < `0.1.0.42`）。
     * 非数字后缀（如 `-beta`）忽略，只比较数字段。
     */
    fun isNewer(latest: String, current: String): Boolean {
        fun segments(v: String) = v.split('.', '-', '+')
            .mapNotNull { it.takeWhile(Char::isDigit).toIntOrNull() }
        val a = segments(latest)
        val b = segments(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

}
