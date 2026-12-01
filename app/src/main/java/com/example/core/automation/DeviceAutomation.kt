package com.example.core.automation

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Path
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.lang.ref.WeakReference
import java.util.Locale
import kotlin.coroutines.resume

data class InstalledAppInfo(
    val label: String,
    val packageName: String
)

data class CapturedUiNode(
    val index: Int,
    val className: String,
    val text: String,
    val contentDesc: String,
    val hintText: String,
    val viewId: String,
    val bounds: Rect,
    val clickable: Boolean,
    val editable: Boolean,
    val scrollable: Boolean,
    val checked: Boolean?,
    val focused: Boolean,
    val path: List<Int>
)

interface DeviceAutomationBridge {
    val isServiceEnabled: StateFlow<Boolean>
    fun refreshServiceStatus()
    fun listInstalledApps(query: String? = null): List<InstalledAppInfo>
    suspend fun openApp(appNameOrPackage: String? = null, uri: String? = null): Result<String>
    suspend fun getScreenState(): Result<String>
    suspend fun tapElement(
        nodeIndex: Int? = null,
        text: String? = null,
        viewId: String? = null,
        x: Int? = null,
        y: Int? = null
    ): Result<String>
    suspend fun typeText(
        text: String,
        nodeIndex: Int? = null,
        targetHint: String? = null,
        submit: Boolean = false
    ): Result<String>
    suspend fun scrollScreen(direction: String): Result<String>
    suspend fun performGlobalAction(action: String): Result<String>
    suspend fun waitMs(durationMs: Long): Result<String>
}

object AppAliasResolver {
    private val aliasToPackageKeywords: List<Pair<List<String>, List<String>>> = listOf(
        listOf("تلگرام", "تله گرام", "telegram", "tg") to listOf("org.telegram.messenger", "org.telegram", "telegram", "nekogram", "telegraph"),
        listOf("واتساپ", "واتس اپ", "واتس‌اپ", "whatsapp", "wa") to listOf("com.whatsapp", "whatsapp"),
        listOf("اینستاگرام", "اینستا", "instagram", "insta") to listOf("com.instagram.android", "instagram"),
        listOf("یوتیوب", "یوتوب", "youtube", "yt") to listOf("com.google.android.youtube", "youtube"),
        listOf("کروم", "مرورگر کروم", "chrome") to listOf("com.android.chrome", "chrome"),
        listOf("مرورگر", "اینترنت", "browser") to listOf("com.android.chrome", "org.mozilla.firefox", "browser", "sec.android.app.sbrowser"),
        listOf("تنظیمات", "ستینگ", "settings") to listOf("com.android.settings", "settings"),
        listOf("ساعت", "آلارم", "زنگ هشدار", "clock", "alarm") to listOf("deskclock", "clock"),
        listOf("دوربین", "camera") to listOf("camera"),
        listOf("تلفن", "شماره گیر", "تماس", "phone", "dialer") to listOf("dialer", "telecom", "incallui"),
        listOf("پیامک", "پیام ها", "اس ام اس", "messages", "sms") to listOf("messaging", "mms", "apps.messaging"),
        listOf("مخاطبین", "دفترچه تلفن", "contacts") to listOf("contacts"),
        listOf("نقشه", "گوگل مپ", "مپ", "maps") to listOf("apps.maps", "maps"),
        listOf("جیمیل", "gmail") to listOf("com.google.android.gm", "gmail"),
        listOf("ایمیل", "میل", "email", "mail") to listOf("com.google.android.gm", "email", "mail"),
        listOf("ماشین حساب", "calculator") to listOf("calculator"),
        listOf("تقویم", "calendar") to listOf("calendar"),
        listOf("اسپاتیفای", "spotify") to listOf("com.spotify.music", "spotify"),
        listOf("روبیکا", "rubika") to listOf("ir.resaneh1.iptv", "rubika"),
        listOf("ایتا", "eitaa") to listOf("ir.eitaa.messenger", "eitaa"),
        listOf("بله", "bale") to listOf("ir.nasim", "bale"),
        listOf("سروش", "soroush") to listOf("mobi.mmdt.ott", "soroush"),
        listOf("شاد", "shad") to listOf("ir.medu.shad", "shad"),
        listOf("دیوار", "divar") to listOf("ir.divar", "divar"),
        listOf("اسنپ", "snapp") to listOf("cab.snapp.passenger", "snapp"),
        listOf("دیجی کالا", "دیجیکالا", "digikala") to listOf("com.digikala", "digikala"),
        listOf("گالری", "تصاویر", "gallery", "photos") to listOf("photos", "gallery"),
        listOf("فایل ها", "مدیریت فایل", "files") to listOf("documentsui", "files")
    )

    private val settingsActionKeywords: List<Pair<List<String>, String>> = listOf(
        listOf("تنظیمات وای فای", "وای فای", "وایفای", "wifi settings", "wi-fi settings", "wifi") to Settings.ACTION_WIFI_SETTINGS,
        listOf("تنظیمات بلوتوث", "بلوتوث", "bluetooth settings", "bluetooth") to Settings.ACTION_BLUETOOTH_SETTINGS,
        listOf("تنظیمات دسترسی پذیری", "دسترسی پذیری", "accessibility settings", "accessibility") to Settings.ACTION_ACCESSIBILITY_SETTINGS,
        listOf("تنظیمات صفحه نمایش", "صفحه نمایش", "display settings") to Settings.ACTION_DISPLAY_SETTINGS,
        listOf("تنظیمات صدا", "sound settings") to Settings.ACTION_SOUND_SETTINGS,
        listOf("تنظیمات مکان", "مکان یابی", "gps settings", "location settings") to Settings.ACTION_LOCATION_SOURCE_SETTINGS,
        listOf("تنظیمات باتری", "باتری", "battery settings") to Settings.ACTION_BATTERY_SAVER_SETTINGS,
        listOf("تنظیمات برنامه ها", "مدیریت برنامه ها", "application settings", "apps settings") to Settings.ACTION_APPLICATION_SETTINGS,
        listOf("تنظیمات شبکه", "دیتا", "mobile data", "network settings") to Settings.ACTION_WIRELESS_SETTINGS
    )

    fun normalizeText(raw: String): String = raw
        .replace('\u064A', '\u06CC') // Arabic Yeh -> Persian Yeh
        .replace('\u0643', '\u06A9') // Arabic Kaf -> Persian Kaf
        .replace('\u0629', '\u0647') // Teh Marbuta -> Heh
        .replace("\u200C", " ")      // ZWNJ -> space
        .replace("\u0640", "")       // Tatweel
        .lowercase(Locale.US)
        .replace(Regex("\\s+"), " ")
        .trim()

    fun resolveSettingsAction(query: String): String? {
        val norm = normalizeText(query)
        if (norm.isBlank()) return null
        return settingsActionKeywords.firstOrNull { (keys, _) ->
            keys.any { norm == it || norm.contains(it) }
        }?.second
    }

    fun findBestAppMatch(query: String, installed: List<InstalledAppInfo>): InstalledAppInfo? {
        val norm = normalizeText(query)
        if (norm.isBlank() || installed.isEmpty()) return null

        // 1. Exact package name match
        installed.firstOrNull { it.packageName.equals(norm, ignoreCase = true) }?.let { return it }

        // 2. Exact label match
        installed.firstOrNull { normalizeText(it.label) == norm }?.let { return it }

        // 3. Label contains query or query contains label
        installed.firstOrNull { normalizeText(it.label).contains(norm) }?.let { return it }
        installed.firstOrNull { norm.contains(normalizeText(it.label)) && normalizeText(it.label).length >= 3 }?.let { return it }

        // 4. Bilingual alias keyword lookup
        val expandedPkgTokens = aliasToPackageKeywords
            .filter { (aliases, _) -> aliases.any { norm == it || norm.contains(it) } }
            .flatMap { it.second }
        for (token in expandedPkgTokens) {
            installed.firstOrNull {
                it.packageName.lowercase(Locale.US).contains(token) ||
                    normalizeText(it.label).contains(token)
            }?.let { return it }
        }

        // 5. Partial package token match
        return installed.firstOrNull { it.packageName.lowercase(Locale.US).contains(norm) }
    }
}

class HomaAccessibilityService : AccessibilityService() {

    private var lastCapturedNodes: List<CapturedUiNode> = emptyList()

    override fun onServiceConnected() {
        super.onServiceConnected()
        instanceRef = WeakReference(this)
        _isConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Screen tree is read on-demand when agent queries or acts to avoid background overhead.
    }

    override fun onInterrupt() {
        // Keep connection reference intact unless unbound.
    }

    override fun onUnbind(intent: Intent?): Boolean {
        if (instanceRef?.get() === this) {
            instanceRef = null
        }
        _isConnected.value = false
        lastCapturedNodes = emptyList()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (instanceRef?.get() === this) {
            instanceRef = null
        }
        _isConnected.value = false
        lastCapturedNodes = emptyList()
        super.onDestroy()
    }

    private fun getActiveRoot(): AccessibilityNodeInfo? {
        rootInActiveWindow?.let { return it }
        val activeWindow = windows?.firstOrNull {
            it.isActive && it.type == AccessibilityWindowInfo.TYPE_APPLICATION
        } ?: windows?.firstOrNull { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
        return activeWindow?.root
    }

    suspend fun captureScreenSummary(): Result<String> = withContext(Dispatchers.Main) {
        val root = getActiveRoot()
            ?: return@withContext Result.failure(IllegalStateException("No active screen window is currently available to inspect."))

        val nodes = mutableListOf<CapturedUiNode>()
        traverseNode(root, emptyList(), depth = 0, out = nodes)
        lastCapturedNodes = nodes

        val activePkg = root.packageName?.toString().orEmpty()
        val appLabel = resolveAppLabel(activePkg)
        val dm = resources.displayMetrics
        val summary = buildString {
            append("[Screen State]\n")
            append("App: ").append(if (appLabel.isNotBlank()) "$appLabel ($activePkg)" else activePkg.ifBlank { "unknown" })
            append(" | Screen: ${dm.widthPixels}x${dm.heightPixels}\n")
            if (nodes.isEmpty()) {
                append("(No interactive or labeled UI elements detected on screen.)")
            } else {
                append("Visible UI Elements (${nodes.size}):\n")
                for (n in nodes) {
                    append("[").append(n.index).append("] ").append(n.className)
                    if (n.text.isNotEmpty()) append(" | text=\"").append(escapeValue(n.text)).append("\"")
                    if (n.contentDesc.isNotEmpty()) append(" | desc=\"").append(escapeValue(n.contentDesc)).append("\"")
                    if (n.hintText.isNotEmpty() && n.text.isEmpty()) append(" | hint=\"").append(escapeValue(n.hintText)).append("\"")
                    if (n.viewId.isNotEmpty()) append(" | id=\"").append(n.viewId).append("\"")
                    val flags = buildList {
                        if (n.clickable) add("clickable")
                        if (n.editable) add("editable")
                        if (n.scrollable) add("scrollable")
                        if (n.focused) add("focused")
                        if (n.checked != null) add(if (n.checked) "checked=true" else "checked=false")
                    }
                    if (flags.isNotEmpty()) append(" | ").append(flags.joinToString(","))
                    append(" | @(${n.bounds.centerX()},${n.bounds.centerY()})\n")
                }
            }
        }.trimEnd()
        Result.success(summary)
    }

    suspend fun tapElement(
        nodeIndex: Int?,
        text: String?,
        viewId: String?,
        x: Int?,
        y: Int?
    ): Result<String> {
        val actionDesc = withContext(Dispatchers.Main) {
            if (x != null && y != null && nodeIndex == null && text.isNullOrBlank() && viewId.isNullOrBlank()) {
                val tapped = dispatchGestureTap(x.toFloat(), y.toFloat())
                return@withContext if (tapped) {
                    Result.success("Tapped coordinates ($x, $y).")
                } else {
                    Result.failure(IllegalStateException("Gesture tap at ($x, $y) could not be completed."))
                }
            }

            val root = getActiveRoot()
                ?: return@withContext Result.failure(IllegalStateException("No active screen window available."))

            var targetNode: AccessibilityNodeInfo? = null
            var targetBounds: Rect? = null
            var matchedLabel = ""

            if (nodeIndex != null) {
                val captured = lastCapturedNodes.firstOrNull { it.index == nodeIndex }
                    ?: return@withContext Result.failure(IllegalArgumentException("node_index $nodeIndex not found in the last screen snapshot. Call phone_screen_state first."))
                targetNode = resolveLiveNode(root, captured)
                targetBounds = captured.bounds
                matchedLabel = captured.text.ifBlank { captured.contentDesc }.ifBlank { captured.viewId }.ifBlank { captured.className }
            } else if (!viewId.isNullOrBlank()) {
                targetNode = findNodeByViewId(root, viewId.trim())
                matchedLabel = viewId.trim()
            } else if (!text.isNullOrBlank()) {
                targetNode = findNodeByTextOrDesc(root, text.trim())
                matchedLabel = text.trim()
            } else {
                return@withContext Result.failure(IllegalArgumentException("Provide node_index, text, view_id, or (x, y) coordinates to tap."))
            }

            if (targetNode != null) {
                val rect = Rect()
                targetNode.getBoundsInScreen(rect)
                targetBounds = rect

                val clickableTarget = findClickableSelfOrAncestor(targetNode) ?: targetNode
                val performed = clickableTarget.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                if (performed) {
                    return@withContext Result.success("Clicked element \"$matchedLabel\" via accessibility action.")
                }
            }

            if (targetBounds != null && !targetBounds.isEmpty) {
                val cx = targetBounds.centerX().toFloat()
                val cy = targetBounds.centerY().toFloat()
                val gestured = dispatchGestureTap(cx, cy)
                if (gestured) {
                    return@withContext Result.success("Tapped element \"$matchedLabel\" at (${cx.toInt()}, ${cy.toInt()}) via touch gesture.")
                }
            }

            Result.failure(IllegalStateException("Could not find or tap element \"$matchedLabel\" on the current screen."))
        }

        if (actionDesc.isFailure) return actionDesc
        delay(650)
        val screenAfter = captureScreenSummary().getOrNull()
        return Result.success(
            buildString {
                append(actionDesc.getOrThrow())
                if (!screenAfter.isNullOrBlank()) {
                    append("\n\n").append(screenAfter)
                }
            }
        )
    }

    suspend fun typeText(
        inputText: String,
        nodeIndex: Int?,
        targetHint: String?,
        submit: Boolean
    ): Result<String> {
        val actionDesc = withContext(Dispatchers.Main) {
            val root = getActiveRoot()
                ?: return@withContext Result.failure(IllegalStateException("No active screen window available."))

            var targetNode: AccessibilityNodeInfo? = null
            if (nodeIndex != null) {
                val captured = lastCapturedNodes.firstOrNull { it.index == nodeIndex }
                if (captured != null) {
                    targetNode = resolveLiveNode(root, captured)
                }
            }
            if (targetNode == null && !targetHint.isNullOrBlank()) {
                targetNode = findEditableOrLabeledNode(root, targetHint.trim())
            }
            if (targetNode == null) {
                targetNode = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.takeIf { it.isEditable }
                    ?: findFirstEditableNode(root)
            }
            if (targetNode == null) {
                return@withContext Result.failure(IllegalStateException("No editable text field found on screen. Tap the input field first or check phone_screen_state."))
            }

            targetNode.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
            targetNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)

            val args = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, inputText)
            }
            var typed = targetNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)

            if (!typed) {
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                clipboard?.setPrimaryClip(ClipData.newPlainText("HOMA", inputText))
                typed = targetNode.performAction(AccessibilityNodeInfo.ACTION_PASTE)
            }
            if (!typed) {
                return@withContext Result.failure(IllegalStateException("Target field rejected text insertion."))
            }

            var submitNote = ""
            if (submit) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val imeSent = targetNode.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
                    if (imeSent) {
                        submitNote = " and triggered IME Enter/Send."
                    } else {
                        submitNote = " (IME Enter unavailable; tap the visible Send/Search button if needed)."
                    }
                } else {
                    submitNote = " (Tap the visible Send/Search button on screen if needed)."
                }
            }

            Result.success("Entered text (${inputText.length} chars)$submitNote")
        }

        if (actionDesc.isFailure) return actionDesc
        delay(600)
        val screenAfter = captureScreenSummary().getOrNull()
        return Result.success(
            buildString {
                append(actionDesc.getOrThrow())
                if (!screenAfter.isNullOrBlank()) {
                    append("\n\n").append(screenAfter)
                }
            }
        )
    }

    suspend fun scrollScreen(direction: String): Result<String> {
        val dir = direction.lowercase(Locale.US).trim()
        val actionDesc = withContext(Dispatchers.Main) {
            val root = getActiveRoot()
                ?: return@withContext Result.failure(IllegalStateException("No active screen window available."))

            val scrollableNode = findFirstScrollableNode(root)
            if (scrollableNode != null && (dir == "down" || dir == "up" || dir == "forward" || dir == "backward")) {
                val scrollAction = if (dir == "up" || dir == "backward") {
                    AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
                } else {
                    AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                }
                if (scrollableNode.performAction(scrollAction)) {
                    return@withContext Result.success("Scrolled $dir on scrollable container.")
                }
            }

            val dm = resources.displayMetrics
            val w = dm.widthPixels.toFloat().coerceAtLeast(300f)
            val h = dm.heightPixels.toFloat().coerceAtLeast(400f)
            val (sx, sy, ex, ey) = when (dir) {
                "up", "backward" -> floatArrayOf(w * 0.5f, h * 0.30f, w * 0.5f, h * 0.78f)
                "left" -> floatArrayOf(w * 0.20f, h * 0.5f, w * 0.80f, h * 0.5f)
                "right" -> floatArrayOf(w * 0.80f, h * 0.5f, w * 0.20f, h * 0.5f)
                else -> floatArrayOf(w * 0.5f, h * 0.75f, w * 0.5f, h * 0.28f) // down
            }
            val swiped = dispatchGestureSwipe(sx, sy, ex, ey)
            if (swiped) {
                Result.success("Swiped $dir across screen.")
            } else {
                Result.failure(IllegalStateException("Could not scroll screen $dir."))
            }
        }

        if (actionDesc.isFailure) return actionDesc
        delay(550)
        val screenAfter = captureScreenSummary().getOrNull()
        return Result.success(
            buildString {
                append(actionDesc.getOrThrow())
                if (!screenAfter.isNullOrBlank()) {
                    append("\n\n").append(screenAfter)
                }
            }
        )
    }

    suspend fun performGlobalNavAction(action: String): Result<String> {
        val norm = action.lowercase(Locale.US).trim()
        val actionId = when (norm) {
            "back" -> GLOBAL_ACTION_BACK
            "home" -> GLOBAL_ACTION_HOME
            "recents", "overview" -> GLOBAL_ACTION_RECENTS
            "notifications", "notif" -> GLOBAL_ACTION_NOTIFICATIONS
            "quick_settings" -> GLOBAL_ACTION_QUICK_SETTINGS
            else -> return Result.failure(IllegalArgumentException("Unsupported global action '$action'. Use: back, home, recents, notifications."))
        }
        val ok = withContext(Dispatchers.Main) {
            performGlobalAction(actionId)
        }
        if (!ok) {
            return Result.failure(IllegalStateException("System rejected global action '$norm'."))
        }
        delay(650)
        val screenAfter = captureScreenSummary().getOrNull()
        return Result.success(
            buildString {
                append("Performed system global action: $norm.")
                if (!screenAfter.isNullOrBlank()) {
                    append("\n\n").append(screenAfter)
                }
            }
        )
    }

    private fun traverseNode(
        node: AccessibilityNodeInfo,
        path: List<Int>,
        depth: Int,
        out: MutableList<CapturedUiNode>
    ) {
        if (depth > 26 || out.size >= 85) return
        if (!node.isVisibleToUser) return

        val rect = Rect()
        node.getBoundsInScreen(rect)
        val text = node.text?.toString()?.trim().orEmpty()
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        val hint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            node.hintText?.toString()?.trim().orEmpty()
        } else {
            ""
        }
        val rawId = node.viewIdResourceName?.trim().orEmpty()
        val shortId = rawId.substringAfterLast('/', rawId)
        val classSimple = node.className?.toString()?.substringAfterLast('.') ?: "View"

        val meaningful = (rect.width() > 2 && rect.height() > 2) && (
            text.isNotEmpty() ||
                desc.isNotEmpty() ||
                hint.isNotEmpty() ||
                node.isClickable ||
                node.isEditable ||
                node.isScrollable ||
                node.isCheckable
            )

        if (meaningful) {
            out.add(
                CapturedUiNode(
                    index = out.size,
                    className = classSimple,
                    text = text.take(120),
                    contentDesc = desc.take(120),
                    hintText = hint.take(80),
                    viewId = shortId,
                    bounds = rect,
                    clickable = node.isClickable,
                    editable = node.isEditable,
                    scrollable = node.isScrollable,
                    checked = if (node.isCheckable) node.isChecked else null,
                    focused = node.isFocused,
                    path = path
                )
            )
        }

        val childCount = node.childCount
        for (i in 0 until childCount) {
            if (out.size >= 85) break
            val child = node.getChild(i) ?: continue
            traverseNode(child, path + i, depth + 1, out)
        }
    }

    private fun resolveLiveNode(root: AccessibilityNodeInfo, captured: CapturedUiNode): AccessibilityNodeInfo? {
        var curr: AccessibilityNodeInfo? = root
        for (idx in captured.path) {
            if (curr == null || idx < 0 || idx >= curr.childCount) {
                curr = null
                break
            }
            curr = curr.getChild(idx)
        }
        if (curr != null && curr.isVisibleToUser) {
            val r = Rect()
            curr.getBoundsInScreen(r)
            if (r == captured.bounds || (captured.text.isNotEmpty() && curr.text?.toString()?.trim() == captured.text)) {
                return curr
            }
        }
        if (captured.viewId.isNotEmpty()) {
            findNodeByViewId(root, captured.viewId)?.let { return it }
        }
        if (captured.text.isNotEmpty()) {
            findNodeByTextOrDesc(root, captured.text)?.let { return it }
        }
        if (captured.contentDesc.isNotEmpty()) {
            findNodeByTextOrDesc(root, captured.contentDesc)?.let { return it }
        }
        return curr
    }

    private fun findClickableSelfOrAncestor(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var cur: AccessibilityNodeInfo? = node
        repeat(5) {
            val c = cur ?: return null
            if (c.isClickable) return c
            cur = c.parent
        }
        return null
    }

    private fun findNodeByViewId(node: AccessibilityNodeInfo, viewId: String): AccessibilityNodeInfo? {
        val id = node.viewIdResourceName.orEmpty()
        if (id.equals(viewId, ignoreCase = true) || id.endsWith("/$viewId", ignoreCase = true)) {
            return node
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            findNodeByViewId(child, viewId)?.let { return it }
        }
        return null
    }

    private fun findNodeByTextOrDesc(node: AccessibilityNodeInfo, query: String): AccessibilityNodeInfo? {
        val normQuery = AppAliasResolver.normalizeText(query)
        val allMatches = mutableListOf<Pair<Int, AccessibilityNodeInfo>>()
        collectTextMatches(node, normQuery, allMatches)
        return allMatches.maxByOrNull { it.first }?.second
    }

    private fun collectTextMatches(
        node: AccessibilityNodeInfo,
        normQuery: String,
        out: MutableList<Pair<Int, AccessibilityNodeInfo>>
    ) {
        if (!node.isVisibleToUser) return
        val t = AppAliasResolver.normalizeText(node.text?.toString().orEmpty())
        val d = AppAliasResolver.normalizeText(node.contentDescription?.toString().orEmpty())
        val h = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            AppAliasResolver.normalizeText(node.hintText?.toString().orEmpty())
        } else ""

        val score = when {
            t == normQuery || d == normQuery -> 100
            h == normQuery -> 85
            t.contains(normQuery) || d.contains(normQuery) -> 70
            h.contains(normQuery) -> 55
            else -> 0
        }
        if (score > 0) {
            val bonus = if (node.isClickable || node.isEditable) 10 else 0
            out.add((score + bonus) to node)
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collectTextMatches(child, normQuery, out)
        }
    }

    private fun findEditableOrLabeledNode(node: AccessibilityNodeInfo, hintOrLabel: String): AccessibilityNodeInfo? {
        val norm = AppAliasResolver.normalizeText(hintOrLabel)
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(node)
        while (queue.isNotEmpty()) {
            val cur = queue.removeFirst()
            if (!cur.isVisibleToUser) continue
            if (cur.isEditable) {
                val t = AppAliasResolver.normalizeText(cur.text?.toString().orEmpty())
                val d = AppAliasResolver.normalizeText(cur.contentDescription?.toString().orEmpty())
                val h = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    AppAliasResolver.normalizeText(cur.hintText?.toString().orEmpty())
                } else ""
                if (t.contains(norm) || d.contains(norm) || h.contains(norm)) return cur
            }
            for (i in 0 until cur.childCount) {
                cur.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    private fun findFirstEditableNode(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (!node.isVisibleToUser) return null
        if (node.isEditable) return node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            findFirstEditableNode(child)?.let { return it }
        }
        return null
    }

    private fun findFirstScrollableNode(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (!node.isVisibleToUser) return null
        if (node.isScrollable) return node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            findFirstScrollableNode(child)?.let { return it }
        }
        return null
    }

    private suspend fun dispatchGestureTap(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x.coerceAtLeast(1f), y.coerceAtLeast(1f)) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 60L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGestureAwait(gesture)
    }

    private suspend fun dispatchGestureSwipe(sx: Float, sy: Float, ex: Float, ey: Float): Boolean {
        val path = Path().apply {
            moveTo(sx.coerceAtLeast(1f), sy.coerceAtLeast(1f))
            lineTo(ex.coerceAtLeast(1f), ey.coerceAtLeast(1f))
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 340L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGestureAwait(gesture)
    }

    private suspend fun dispatchGestureAwait(gesture: GestureDescription): Boolean {
        return withTimeoutOrNull(1800L) {
            suspendCancellableCoroutine { cont ->
                val dispatched = dispatchGesture(
                    gesture,
                    object : GestureResultCallback() {
                        override fun onCompleted(gestureDescription: GestureDescription?) {
                            if (cont.isActive) cont.resume(true)
                        }

                        override fun onCancelled(gestureDescription: GestureDescription?) {
                            if (cont.isActive) cont.resume(false)
                        }
                    },
                    null
                )
                if (!dispatched && cont.isActive) {
                    cont.resume(false)
                }
            }
        } ?: false
    }

    private fun resolveAppLabel(packageName: String): String {
        if (packageName.isBlank()) return ""
        return try {
            val pm = packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(packageName, 0)
            }
            pm.getApplicationLabel(info).toString()
        } catch (_: Exception) {
            ""
        }
    }

    private fun escapeValue(v: String): String =
        v.replace("\n", " ").replace("\"", "'").trim()

    companion object {
        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        @Volatile
        private var instanceRef: WeakReference<HomaAccessibilityService>? = null

        fun current(): HomaAccessibilityService? = instanceRef?.get()

        fun isServiceActive(context: Context): Boolean {
            if (current() != null) return true
            val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
            val enabledServices = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ).orEmpty()
            val expectedComponent = "${context.packageName}/${HomaAccessibilityService::class.java.name}"
            val shortComponent = "${context.packageName}/.core.automation.HomaAccessibilityService"
            val inSettings = enabledServices.contains(expectedComponent, ignoreCase = true) ||
                enabledServices.contains(shortComponent, ignoreCase = true)
            if (inSettings && am?.isEnabled == true) {
                return true
            }
            return false
        }
    }
}

class AndroidDeviceAutomationController(
    private val context: Context
) : DeviceAutomationBridge {

    private val _isServiceEnabled = MutableStateFlow(HomaAccessibilityService.isServiceActive(context))
    override val isServiceEnabled: StateFlow<Boolean> = _isServiceEnabled.asStateFlow()

    override fun refreshServiceStatus() {
        _isServiceEnabled.value = HomaAccessibilityService.isServiceActive(context) ||
            HomaAccessibilityService.isConnected.value
    }

    override fun listInstalledApps(query: String?): List<InstalledAppInfo> {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(mainIntent, 0)
        }
        val apps = resolved
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                val label = info.loadLabel(pm).toString().trim().ifBlank { pkg }
                InstalledAppInfo(label = label, packageName = pkg)
            }
            .distinctBy { it.packageName }
            .filter { it.packageName != context.packageName }
            .sortedBy { it.label.lowercase(Locale.US) }

        val q = query?.trim().orEmpty()
        if (q.isBlank()) return apps
        val normQ = AppAliasResolver.normalizeText(q)
        val aliasHit = AppAliasResolver.findBestAppMatch(q, apps)
        val filtered = apps.filter {
            AppAliasResolver.normalizeText(it.label).contains(normQ) ||
                it.packageName.lowercase(Locale.US).contains(normQ)
        }
        return if (aliasHit != null && aliasHit !in filtered) {
            listOf(aliasHit) + filtered
        } else {
            filtered
        }
    }

    override suspend fun openApp(appNameOrPackage: String?, uri: String?): Result<String> {
        val cleanUri = uri?.trim().orEmpty()
        val cleanTarget = appNameOrPackage?.trim().orEmpty()

        if (cleanUri.isNotBlank()) {
            val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse(cleanUri)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (cleanTarget.isNotBlank()) {
                    val matched = AppAliasResolver.findBestAppMatch(cleanTarget, listInstalledApps())
                    if (matched != null) setPackage(matched.packageName)
                }
            }
            return try {
                context.startActivity(viewIntent)
                delay(900)
                val screen = HomaAccessibilityService.current()?.captureScreenSummary()?.getOrNull()
                Result.success(
                    buildString {
                        append("Opened URI: $cleanUri")
                        if (!screen.isNullOrBlank()) append("\n\n").append(screen)
                    }
                )
            } catch (e: Exception) {
                Result.failure(IllegalStateException("Failed to open URI '$cleanUri': ${e.message}"))
            }
        }

        if (cleanTarget.isBlank()) {
            return Result.failure(IllegalArgumentException("Provide 'app' name/package or 'uri'."))
        }

        // Check Android Settings action shortcuts first (e.g., Wi-Fi, Bluetooth, Display)
        AppAliasResolver.resolveSettingsAction(cleanTarget)?.let { settingsAction ->
            return try {
                val settingsIntent = Intent(settingsAction).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(settingsIntent)
                delay(850)
                val screen = HomaAccessibilityService.current()?.captureScreenSummary()?.getOrNull()
                Result.success(
                    buildString {
                        append("Opened system screen ($settingsAction).")
                        if (!screen.isNullOrBlank()) append("\n\n").append(screen)
                    }
                )
            } catch (_: Exception) {
                Result.failure(IllegalStateException("Could not open settings screen $settingsAction."))
            }
        }

        val installed = listInstalledApps()
        val match = AppAliasResolver.findBestAppMatch(cleanTarget, installed)
            ?: return Result.failure(
                IllegalStateException(
                    "App '$cleanTarget' was not found among installed launchable apps. Use phone_list_apps to see available apps."
                )
            )

        val launchIntent = context.packageManager.getLaunchIntentForPackage(match.packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        } ?: return Result.failure(
            IllegalStateException("App '${match.label}' (${match.packageName}) has no launchable activity.")
        )

        return try {
            context.startActivity(launchIntent)
            delay(950)
            val svc = HomaAccessibilityService.current()
            val screen = svc?.captureScreenSummary()?.getOrNull()
            Result.success(
                buildString {
                    append("Launched ${match.label} (${match.packageName}).")
                    if (svc == null) {
                        append("\nNote: HOMA Accessibility Service is not active, so screen UI elements cannot be read or tapped yet.")
                    } else if (!screen.isNullOrBlank()) {
                        append("\n\n").append(screen)
                    }
                }
            )
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Failed to launch ${match.label}: ${e.message}"))
        }
    }

    override suspend fun getScreenState(): Result<String> {
        val svc = requireService() ?: return serviceDisabledResult()
        return svc.captureScreenSummary()
    }

    override suspend fun tapElement(
        nodeIndex: Int?,
        text: String?,
        viewId: String?,
        x: Int?,
        y: Int?
    ): Result<String> {
        val svc = requireService() ?: return serviceDisabledResult()
        return svc.tapElement(nodeIndex = nodeIndex, text = text, viewId = viewId, x = x, y = y)
    }

    override suspend fun typeText(
        text: String,
        nodeIndex: Int?,
        targetHint: String?,
        submit: Boolean
    ): Result<String> {
        val svc = requireService() ?: return serviceDisabledResult()
        return svc.typeText(inputText = text, nodeIndex = nodeIndex, targetHint = targetHint, submit = submit)
    }

    override suspend fun scrollScreen(direction: String): Result<String> {
        val svc = requireService() ?: return serviceDisabledResult()
        return svc.scrollScreen(direction)
    }

    override suspend fun performGlobalAction(action: String): Result<String> {
        val svc = requireService() ?: return serviceDisabledResult()
        return svc.performGlobalNavAction(action)
    }

    override suspend fun waitMs(durationMs: Long): Result<String> {
        val bounded = durationMs.coerceIn(200L, 4000L)
        delay(bounded)
        val svc = HomaAccessibilityService.current()
        val screen = svc?.captureScreenSummary()?.getOrNull()
        return Result.success(
            buildString {
                append("Waited ${bounded}ms.")
                if (!screen.isNullOrBlank()) append("\n\n").append(screen)
            }
        )
    }

    private fun requireService(): HomaAccessibilityService? {
        refreshServiceStatus()
        return HomaAccessibilityService.current()
    }

    private fun <T> serviceDisabledResult(): Result<T> = Result.failure(
        IllegalStateException(
            "ACCESSIBILITY_SERVICE_DISABLED: HOMA Device Automation Accessibility Service is not enabled. " +
                "Ask the user to tap 'Enable Automation' in HOMA's Agentic panel and turn on 'HOMA Device Automation' in Android Accessibility Settings."
        )
    )
}
