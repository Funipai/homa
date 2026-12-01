package com.example.core.agent

import com.example.core.automation.DeviceAutomationBridge
import com.example.core.model.AgentConfig
import com.example.core.model.AgentStep
import com.example.core.model.AgentStepKind
import com.example.core.model.AgentStepStatus
import com.example.core.model.AgentToolType
import com.example.core.model.AppLanguage
import com.example.core.model.ChatMessage
import com.example.core.model.ConnectionConfig
import com.example.core.model.MessageRole
import com.example.core.model.ModelConfig
import com.example.core.network.HttpClientProvider
import com.example.core.network.StreamEvent
import com.example.core.network.UniversalAiClient
import com.example.data.HomaRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.E
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

object MathExpressionEvaluator {
    fun evaluate(rawExpression: String): Double {
        val expr = rawExpression
            .replace("×", "*")
            .replace("÷", "/")
            .replace("−", "-")
            .replace("π", "pi")
            .trim()
        require(expr.isNotEmpty()) { "Empty expression" }
        val parser = Parser(expr)
        val result = parser.parseExpression()
        parser.skipSpaces()
        if (parser.pos < expr.length) {
            throw IllegalArgumentException("Unexpected token at '${expr.substring(parser.pos)}'")
        }
        return result
    }

    fun formatNumber(value: Double): String {
        if (value.isNaN() || value.isInfinite()) return value.toString()
        val rounded = round(value)
        if (abs(value - rounded) < 1e-11 && abs(rounded) <= 1e15) {
            return rounded.toLong().toString()
        }
        return String.format(Locale.US, "%.10f", value).trimEnd('0').trimEnd('.')
    }

    private class Parser(private val s: String) {
        var pos = 0

        fun skipSpaces() {
            while (pos < s.length && s[pos].isWhitespace()) pos++
        }

        fun parseExpression(): Double {
            var left = parseTerm()
            while (true) {
                skipSpaces()
                if (pos >= s.length) break
                when (s[pos]) {
                    '+' -> { pos++; left += parseTerm() }
                    '-' -> { pos++; left -= parseTerm() }
                    else -> break
                }
            }
            return left
        }

        private fun parseTerm(): Double {
            var left = parsePower()
            while (true) {
                skipSpaces()
                if (pos >= s.length) break
                when (s[pos]) {
                    '*' -> { pos++; left *= parsePower() }
                    '/' -> {
                        pos++
                        val d = parsePower()
                        if (d == 0.0) throw ArithmeticException("Division by zero")
                        left /= d
                    }
                    '%' -> {
                        pos++
                        val d = parsePower()
                        if (d == 0.0) throw ArithmeticException("Modulo by zero")
                        left %= d
                    }
                    else -> break
                }
            }
            return left
        }

        private fun parsePower(): Double {
            val base = parseUnary()
            skipSpaces()
            return if (pos < s.length && s[pos] == '^') {
                pos++
                base.pow(parsePower())
            } else {
                base
            }
        }

        private fun parseUnary(): Double {
            skipSpaces()
            if (pos < s.length) {
                if (s[pos] == '+') { pos++; return parseUnary() }
                if (s[pos] == '-') { pos++; return -parseUnary() }
            }
            return parsePrimary()
        }

        private fun parsePrimary(): Double {
            skipSpaces()
            if (pos >= s.length) throw IllegalArgumentException("Unexpected end of expression")
            val ch = s[pos]
            if (ch == '(') {
                pos++
                val v = parseExpression()
                skipSpaces()
                if (pos >= s.length || s[pos] != ')') {
                    throw IllegalArgumentException("Missing closing parenthesis")
                }
                pos++
                return v
            }
            if (ch.isDigit() || ch == '.') {
                val start = pos
                while (pos < s.length && (s[pos].isDigit() || s[pos] == '.')) pos++
                if (pos < s.length && (s[pos] == 'e' || s[pos] == 'E')) {
                    pos++
                    if (pos < s.length && (s[pos] == '+' || s[pos] == '-')) pos++
                    while (pos < s.length && s[pos].isDigit()) pos++
                }
                return s.substring(start, pos).toDoubleOrNull()
                    ?: throw IllegalArgumentException("Invalid number")
            }
            if (ch.isLetter() || ch == '_') {
                val start = pos
                while (pos < s.length && (s[pos].isLetterOrDigit() || s[pos] == '_')) pos++
                val ident = s.substring(start, pos).lowercase(Locale.US)
                skipSpaces()
                if (pos < s.length && s[pos] == '(') {
                    pos++
                    val args = mutableListOf<Double>()
                    skipSpaces()
                    if (pos < s.length && s[pos] != ')') {
                        args.add(parseExpression())
                        while (true) {
                            skipSpaces()
                            if (pos < s.length && s[pos] == ',') {
                                pos++
                                args.add(parseExpression())
                            } else {
                                break
                            }
                        }
                    }
                    skipSpaces()
                    if (pos >= s.length || s[pos] != ')') {
                        throw IllegalArgumentException("Missing ')' after $ident(")
                    }
                    pos++
                    return evalFunction(ident, args)
                }
                return when (ident) {
                    "pi" -> PI
                    "e" -> E
                    "tau" -> 2.0 * PI
                    else -> throw IllegalArgumentException("Unknown symbol '$ident'")
                }
            }
            throw IllegalArgumentException("Unexpected character '$ch'")
        }

        private fun evalFunction(name: String, args: List<Double>): Double {
            fun one(): Double = args.firstOrNull() ?: throw IllegalArgumentException("$name requires 1 argument")
            return when (name) {
                "sqrt" -> {
                    val v = one()
                    if (v < 0) throw IllegalArgumentException("sqrt of negative number")
                    sqrt(v)
                }
                "abs" -> abs(one())
                "sin" -> sin(one())
                "cos" -> cos(one())
                "tan" -> tan(one())
                "asin" -> asin(one())
                "acos" -> acos(one())
                "atan" -> atan(one())
                "ln" -> ln(one())
                "log10" -> log10(one())
                "log" -> if (args.size >= 2) ln(args[1]) / ln(args[0]) else log10(one())
                "exp" -> exp(one())
                "floor" -> floor(one())
                "ceil" -> ceil(one())
                "round" -> round(one())
                "pow" -> {
                    if (args.size < 2) throw IllegalArgumentException("pow requires 2 arguments")
                    args[0].pow(args[1])
                }
                "min" -> if (args.isEmpty()) throw IllegalArgumentException("min requires arguments") else args.reduce { a, b -> min(a, b) }
                "max" -> if (args.isEmpty()) throw IllegalArgumentException("max requires arguments") else args.reduce { a, b -> max(a, b) }
                else -> throw IllegalArgumentException("Unknown function '$name'")
            }
        }
    }
}

object JalaliCalendarHelper {
    fun gregorianToJalali(gy: Int, gm: Int, gd: Int): Triple<Int, Int, Int> {
        val gdm = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)
        val gy2 = if (gm > 2) gy + 1 else gy
        var days = 355666 + (365 * gy) + ((gy2 + 3) / 4) - ((gy2 + 99) / 100) + ((gy2 + 399) / 400) + gd + gdm[gm - 1]
        var jy = -1595 + 33 * (days / 12053)
        days %= 12053
        jy += 4 * (days / 1461)
        days %= 1461
        if (days > 365) {
            jy += (days - 1) / 365
            days = (days - 1) % 365
        }
        val jm: Int
        val jd: Int
        if (days < 186) {
            jm = 1 + days / 31
            jd = 1 + (days % 31)
        } else {
            jm = 7 + (days - 186) / 30
            jd = 1 + ((days - 186) % 30)
        }
        return Triple(jy, jm, jd)
    }
}

data class ParsedToolCall(
    val tool: String,
    val args: JSONObject
)

data class ParsedAgentTurn(
    val thoughts: List<String>,
    val toolCalls: List<ParsedToolCall>,
    val visibleText: String
)

object AgenticParser {
    private val THOUGHT_REGEX = Regex("<thought>([\\s\\S]*?)</thought>", RegexOption.IGNORE_CASE)
    private val TOOL_CALL_REGEX = Regex("<tool_call>([\\s\\S]*?)</tool_call>", RegexOption.IGNORE_CASE)
    private val FENCED_TOOL_REGEX = Regex("```(?:tool_call|tool)\\s*\\n([\\s\\S]*?)```", RegexOption.IGNORE_CASE)
    private val FINAL_TAG_REGEX = Regex("</?final_answer>", RegexOption.IGNORE_CASE)

    fun parseTurn(raw: String): ParsedAgentTurn {
        val thoughts = THOUGHT_REGEX.findAll(raw).map { it.groupValues[1].trim() }.filter { it.isNotEmpty() }.toList()
        val calls = mutableListOf<ParsedToolCall>()

        TOOL_CALL_REGEX.findAll(raw).forEach { m ->
            parseToolJson(m.groupValues[1])?.let { calls.add(it) }
        }
        if (calls.isEmpty()) {
            FENCED_TOOL_REGEX.findAll(raw).forEach { m ->
                parseToolJson(m.groupValues[1])?.let { calls.add(it) }
            }
        }

        var cleaned = raw
            .replace(THOUGHT_REGEX, "")
            .replace(TOOL_CALL_REGEX, "")
            .replace(FENCED_TOOL_REGEX, "")
            .replace(FINAL_TAG_REGEX, "")
            .trim()

        // Strip trailing incomplete <thought> or <tool_call> if model was cut off mid-tag
        val danglingIdx = listOf("<thought", "<tool_call")
            .mapNotNull { tag -> cleaned.indexOf(tag, ignoreCase = true).takeIf { it >= 0 } }
            .minOrNull()
        if (danglingIdx != null) {
            cleaned = cleaned.substring(0, danglingIdx).trim()
        }

        return ParsedAgentTurn(
            thoughts = thoughts,
            toolCalls = calls,
            visibleText = cleaned
        )
    }

    private fun parseToolJson(rawBlock: String): ParsedToolCall? {
        val trimmed = rawBlock.trim()
        val start = trimmed.indexOf('{')
        val end = trimmed.lastIndexOf('}')
        if (start == -1 || end <= start) return null
        return try {
            val obj = JSONObject(trimmed.substring(start, end + 1))
            val toolName = obj.optString("tool").ifBlank { obj.optString("name") }.trim()
            if (toolName.isBlank()) return null
            val args = obj.optJSONObject("args") ?: obj.optJSONObject("arguments") ?: obj.optJSONObject("input") ?: JSONObject()
            ParsedToolCall(tool = toolName, args = args)
        } catch (_: Exception) {
            null
        }
    }
}

class AgentToolExecutor(
    private val repo: HomaRepository,
    private val httpClient: OkHttpClient = HttpClientProvider.client,
    private val automationBridge: DeviceAutomationBridge? = null
) {
    suspend fun execute(
        toolCall: ParsedToolCall,
        enabledTools: Set<AgentToolType>,
        excludeConversationId: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        val normalizedTool = toolCall.tool.lowercase(Locale.US).trim()
        val mappedToolType = resolveToolType(normalizedTool)
        if (mappedToolType == null || mappedToolType !in enabledTools) {
            return@withContext Result.failure(
                IllegalStateException("Tool '${toolCall.tool}' is not enabled or does not exist.")
            )
        }

        when (mappedToolType) {
            AgentToolType.CALCULATOR -> executeCalculator(toolCall.args)
            AgentToolType.DATETIME -> executeDateTime(toolCall.args)
            AgentToolType.WEB_SEARCH -> executeWebSearch(toolCall.args)
            AgentToolType.FETCH_WEBPAGE -> executeFetchWebpage(toolCall.args)
            AgentToolType.CHAT_MEMORY -> executeChatMemorySearch(toolCall.args, excludeConversationId)
            AgentToolType.DEVICE_AUTOMATION -> executeDeviceAutomation(normalizedTool, toolCall.args)
        }
    }

    private fun resolveToolType(normalizedTool: String): AgentToolType? {
        AgentToolType.fromId(normalizedTool)?.let { return it }
        return when (normalizedTool) {
            "phone_list_apps",
            "phone_open_app",
            "phone_screen_state",
            "phone_tap",
            "phone_type_text",
            "phone_scroll",
            "phone_global_action",
            "phone_wait" -> AgentToolType.DEVICE_AUTOMATION
            else -> null
        }
    }

    private suspend fun executeDeviceAutomation(toolName: String, args: JSONObject): Result<String> {
        val bridge = automationBridge
            ?: return Result.failure(IllegalStateException("Device automation controller is not available in this environment."))

        val effectiveOp = if (toolName == "device_automation") {
            args.optString("action").ifBlank { "phone_screen_state" }.lowercase(Locale.US).trim()
        } else {
            toolName
        }

        return when (effectiveOp) {
            "phone_list_apps", "list_apps" -> {
                val query = args.optString("query").ifBlank { args.optString("q") }.trim().takeIf { it.isNotEmpty() }
                val apps = bridge.listInstalledApps(query)
                if (apps.isEmpty()) {
                    Result.success("No matching installed launchable apps found${if (query != null) " for \"$query\"" else ""}.")
                } else {
                    val lines = apps.take(50).joinToString("\n") { "- ${it.label} (${it.packageName})" }
                    val suffix = if (apps.size > 50) "\n...(${apps.size - 50} more; pass 'query' to filter)" else ""
                    Result.success("Installed Apps (${apps.size}):\n$lines$suffix")
                }
            }
            "phone_open_app", "open_app" -> {
                val app = args.optString("app")
                    .ifBlank { args.optString("app_name") }
                    .ifBlank { args.optString("package") }
                    .ifBlank { args.optString("package_name") }
                    .trim()
                    .takeIf { it.isNotEmpty() }
                val uri = args.optString("uri").ifBlank { args.optString("url") }.trim().takeIf { it.isNotEmpty() }
                bridge.openApp(appNameOrPackage = app, uri = uri)
            }
            "phone_screen_state", "screen_state", "inspect_screen" -> {
                bridge.getScreenState()
            }
            "phone_tap", "tap", "click" -> {
                val nodeIndex = if (args.has("node_index") && !args.isNull("node_index")) {
                    args.optInt("node_index", -1).takeIf { it >= 0 }
                } else if (args.has("index") && !args.isNull("index")) {
                    args.optInt("index", -1).takeIf { it >= 0 }
                } else null
                val text = args.optString("text")
                    .ifBlank { args.optString("label") }
                    .ifBlank { args.optString("desc") }
                    .trim()
                    .takeIf { it.isNotEmpty() }
                val viewId = args.optString("view_id")
                    .ifBlank { args.optString("id") }
                    .trim()
                    .takeIf { it.isNotEmpty() }
                val x = if (args.has("x") && !args.isNull("x")) args.optInt("x", -1).takeIf { it >= 0 } else null
                val y = if (args.has("y") && !args.isNull("y")) args.optInt("y", -1).takeIf { it >= 0 } else null
                bridge.tapElement(nodeIndex = nodeIndex, text = text, viewId = viewId, x = x, y = y)
            }
            "phone_type_text", "type_text", "input_text" -> {
                val text = args.optString("text").ifBlank { args.optString("content") }
                if (text.isEmpty()) {
                    return Result.failure(IllegalArgumentException("Missing 'text' argument for phone_type_text."))
                }
                val nodeIndex = if (args.has("node_index") && !args.isNull("node_index")) {
                    args.optInt("node_index", -1).takeIf { it >= 0 }
                } else null
                val targetHint = args.optString("target_hint")
                    .ifBlank { args.optString("hint") }
                    .ifBlank { args.optString("field") }
                    .trim()
                    .takeIf { it.isNotEmpty() }
                val submit = args.optBoolean("submit", false)
                bridge.typeText(text = text, nodeIndex = nodeIndex, targetHint = targetHint, submit = submit)
            }
            "phone_scroll", "scroll" -> {
                val direction = args.optString("direction").ifBlank { "down" }
                bridge.scrollScreen(direction)
            }
            "phone_global_action", "global_action" -> {
                val action = args.optString("action").ifBlank { args.optString("key") }.trim()
                if (action.isEmpty()) {
                    return Result.failure(IllegalArgumentException("Missing 'action' argument (back, home, recents, notifications)."))
                }
                bridge.performGlobalAction(action)
            }
            "phone_wait", "wait" -> {
                val ms = args.optLong("ms", args.optLong("duration_ms", 1000L))
                bridge.waitMs(ms)
            }
            else -> Result.failure(IllegalArgumentException("Unknown device automation operation '$effectiveOp'."))
        }
    }

    private fun executeCalculator(args: JSONObject): Result<String> {
        val expr = args.optString("expression")
            .ifBlank { args.optString("expr") }
            .ifBlank { args.optString("formula") }
            .trim()
        if (expr.isBlank()) {
            return Result.failure(IllegalArgumentException("Missing 'expression' argument"))
        }
        return try {
            val value = MathExpressionEvaluator.evaluate(expr)
            val formatted = MathExpressionEvaluator.formatNumber(value)
            Result.success("$expr = $formatted")
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException("Calculation error: ${e.message}"))
        }
    }

    private fun executeDateTime(args: JSONObject): Result<String> {
        val tzId = args.optString("timezone").trim()
        val tz = if (tzId.isNotBlank()) TimeZone.getTimeZone(tzId) else TimeZone.getDefault()
        val now = Date()
        val cal = Calendar.getInstance(tz).apply { time = now }
        val isoFmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US).apply { timeZone = tz }
        val dayFmt = SimpleDateFormat("EEEE", Locale.US).apply { timeZone = tz }
        val (jy, jm, jd) = JalaliCalendarHelper.gregorianToJalali(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
        val jalaliStr = String.format(Locale.US, "%04d-%02d-%02d", jy, jm, jd)
        return Result.success(
            "Gregorian: ${isoFmt.format(now)} (${dayFmt.format(now)})\n" +
                "Jalali (Persian): $jalaliStr\n" +
                "Timezone: ${tz.id}"
        )
    }

    private fun executeWebSearch(args: JSONObject): Result<String> {
        val query = args.optString("query").ifBlank { args.optString("q") }.trim()
        if (query.isBlank()) {
            return Result.failure(IllegalArgumentException("Missing 'query' argument"))
        }
        val encoded = URLEncoder.encode(query, "UTF-8")
        val findings = mutableListOf<String>()

        // 1. DuckDuckGo Instant Answer JSON API
        try {
            val ddgUrl = "https://api.duckduckgo.com/?q=$encoded&format=json&no_html=1&skip_disambig=1"
            val req = Request.Builder()
                .url(ddgUrl)
                .header("User-Agent", "HomaAgent/1.0")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val body = resp.body?.string().orEmpty()
                    val json = JSONObject(body)
                    val abstractText = json.optString("AbstractText").trim()
                    val abstractUrl = json.optString("AbstractURL").trim()
                    if (abstractText.isNotEmpty()) {
                        findings.add("Summary ($abstractUrl): $abstractText")
                    }
                    val related = json.optJSONArray("RelatedTopics")
                    if (related != null) {
                        var count = 0
                        for (i in 0 until related.length()) {
                            if (count >= 4) break
                            val item = related.optJSONObject(i) ?: continue
                            val text = item.optString("Text").trim()
                            val firstUrl = item.optString("FirstURL").trim()
                            if (text.isNotEmpty()) {
                                findings.add("- $text ($firstUrl)")
                                count++
                            }
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }

        // 2. Wikipedia OpenSearch + Extract API (great multi-language factual coverage incl. Persian & English)
        val wikiLang = if (query.any { it in '\u0600'..'\u06FF' }) "fa" else "en"
        try {
            val wikiUrl = "https://$wikiLang.wikipedia.org/w/api.php?action=query&list=search&srsearch=$encoded&srlimit=4&format=json&utf8=1"
            val req = Request.Builder()
                .url(wikiUrl)
                .header("User-Agent", "HomaAgent/1.0")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val body = resp.body?.string().orEmpty()
                    val results = JSONObject(body)
                        .optJSONObject("query")
                        ?.optJSONArray("search")
                        ?: JSONArray()
                    for (i in 0 until results.length()) {
                        val item = results.optJSONObject(i) ?: continue
                        val title = item.optString("title").trim()
                        val snippet = stripHtml(item.optString("snippet"))
                        val pageUrl = "https://$wikiLang.wikipedia.org/wiki/${URLEncoder.encode(title.replace(' ', '_'), "UTF-8")}"
                        if (title.isNotEmpty()) {
                            findings.add("[$title] ($pageUrl): $snippet")
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }

        // 3. Fallback to DuckDuckGo HTML lightweight results if still sparse
        if (findings.isEmpty()) {
            try {
                val htmlUrl = "https://html.duckduckgo.com/html/?q=$encoded"
                val req = Request.Builder()
                    .url(htmlUrl)
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36")
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        return Result.failure(IllegalStateException("Web search failed with HTTP ${resp.code}"))
                    }
                    val html = resp.body?.string().orEmpty()
                    val resultRegex = Regex("<a[^>]*class=\"result__a\"[^>]*href=\"([^\"]+)\"[^>]*>([\\s\\S]*?)</a>")
                    val snippetRegex = Regex("<a[^>]*class=\"result__snippet\"[^>]*>([\\s\\S]*?)</a>")
                    val links = resultRegex.findAll(html).take(5).toList()
                    val snippets = snippetRegex.findAll(html).take(5).toList()
                    links.forEachIndexed { idx, match ->
                        val url = decodeHtmlEntities(match.groupValues[1])
                        val title = stripHtml(match.groupValues[2])
                        val snip = snippets.getOrNull(idx)?.let { stripHtml(it.groupValues[1]) }.orEmpty()
                        findings.add("- $title ($url)${if (snip.isNotEmpty()) ": $snip" else ""}")
                    }
                }
            } catch (e: Exception) {
                return Result.failure(IllegalStateException("Web search network error: ${e.message}"))
            }
        }

        return if (findings.isEmpty()) {
            Result.success("No public search results found for \"$query\".")
        } else {
            Result.success(findings.distinct().take(6).joinToString("\n"))
        }
    }

    private fun executeFetchWebpage(args: JSONObject): Result<String> {
        val url = args.optString("url").trim()
        if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("URL must start with http:// or https://"))
        }
        return try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 15) HomaAgent/1.0")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return Result.failure(IllegalStateException("HTTP ${resp.code} while fetching $url"))
                }
                val contentType = resp.header("Content-Type").orEmpty().lowercase(Locale.US)
                val raw = resp.body?.string().orEmpty().take(250_000)
                val title = Regex("<title[^>]*>([\\s\\S]*?)</title>", RegexOption.IGNORE_CASE)
                    .find(raw)?.groupValues?.get(1)?.let { stripHtml(it) }.orEmpty()
                val text = if (contentType.contains("json") || contentType.contains("text/plain")) {
                    raw.trim()
                } else {
                    stripHtmlPage(raw)
                }
                val clipped = if (text.length > 5500) text.take(5500) + "\n...[truncated]" else text
                Result.success(
                    buildString {
                        if (title.isNotEmpty()) append("Title: ").append(title).append("\n")
                        append("URL: ").append(url).append("\n\n")
                        append(clipped.ifBlank { "(Empty page text)" })
                    }
                )
            }
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Fetch error: ${e.message}"))
        }
    }

    private suspend fun executeChatMemorySearch(args: JSONObject, excludeConversationId: String?): Result<String> {
        val query = args.optString("query").ifBlank { args.optString("q") }.trim()
        if (query.isBlank()) {
            return Result.failure(IllegalArgumentException("Missing 'query' argument"))
        }
        val convs = repo.getAllConversations().filter { it.id != excludeConversationId }
        val matches = mutableListOf<String>()
        val terms = query.lowercase(Locale.US).split(Regex("\\s+")).filter { it.length >= 2 }

        for (conv in convs) {
            if (matches.size >= 5) break
            val msgs = repo.getMessages(conv.id)
            val hitMsg = msgs.firstOrNull { msg ->
                val text = (msg.content + " " + msg.attachments.joinToString(" ") { it.extractedText.orEmpty() })
                    .lowercase(Locale.US)
                terms.any { text.contains(it) } || conv.title.lowercase(Locale.US).contains(query.lowercase(Locale.US))
            }
            if (hitMsg != null) {
                val excerpt = hitMsg.content.ifBlank {
                    hitMsg.attachments.firstOrNull { !it.extractedText.isNullOrBlank() }?.extractedText.orEmpty()
                }.replace('\n', ' ').take(280)
                matches.add("Conversation \"${conv.title}\": $excerpt")
            }
        }
        return if (matches.isEmpty()) {
            Result.success("No matching records found in saved conversation history for \"$query\".")
        } else {
            Result.success(matches.joinToString("\n"))
        }
    }

    private fun stripHtmlPage(html: String): String {
        val noScripts = html
            .replace(Regex("<script[\\s\\S]*?</script>", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("<style[\\s\\S]*?</style>", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("<noscript[\\s\\S]*?</noscript>", RegexOption.IGNORE_CASE), " ")
        return stripHtml(noScripts)
    }

    private fun stripHtml(raw: String): String {
        val noTags = raw.replace(Regex("<[^>]+>"), " ")
        return decodeHtmlEntities(noTags)
            .replace(Regex("[ \\t\\x0B\\f\\r]+"), " ")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
    }

    private fun decodeHtmlEntities(input: String): String = input
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
        .replace("&nbsp;", " ")
}

data class AgentRunResult(
    val finalText: String,
    val combinedReasoning: String,
    val steps: List<AgentStep>,
    val totalPromptTokens: Int?,
    val totalCompletionTokens: Int?,
    val totalLatencyMs: Long
)

class AgenticRunner(
    private val aiClient: UniversalAiClient,
    private val toolExecutor: AgentToolExecutor
) {
    suspend fun run(
        connection: ConnectionConfig,
        plainApiKey: String,
        modelId: String,
        modelConfig: ModelConfig?,
        history: List<ChatMessage>,
        baseSystemPrompt: String,
        agentConfig: AgentConfig,
        language: AppLanguage,
        conversationId: String,
        onConnectionAdapted: suspend (ConnectionConfig) -> Unit,
        onProgress: suspend (steps: List<AgentStep>, partialText: String, reasoning: String) -> Unit
    ): Result<AgentRunResult> {
        val startNs = System.nanoTime()
        var activeConn = connection
        val steps = mutableListOf<AgentStep>()
        val workingMessages = history.toMutableList()
        val reasoningAcc = StringBuilder()
        var totalPrompt = 0
        var totalCompletion = 0
        var hasTokens = false
        val maxSteps = agentConfig.maxSteps.coerceIn(1, 20)
        val systemPrompt = buildAgentSystemPrompt(baseSystemPrompt, agentConfig.enabledTools, maxSteps, language)

        for (stepIdx in 1..maxSteps) {
            val planStepId = "plan-$stepIdx"
            val runningPlanTitle = if (language == AppLanguage.PERSIAN) {
                "گام $stepIdx: تحلیل و برنامه‌ریزی..."
            } else {
                "Step $stepIdx: Analyzing & planning..."
            }
            steps.add(
                AgentStep(
                    id = planStepId,
                    stepNumber = stepIdx,
                    kind = AgentStepKind.PLAN,
                    title = runningPlanTitle,
                    status = AgentStepStatus.RUNNING
                )
            )
            onProgress(steps.toList(), "", reasoningAcc.toString())

            val turnResult = executeModelTurn(
                connection = activeConn,
                plainApiKey = plainApiKey,
                modelId = modelId,
                modelConfig = modelConfig,
                messages = workingMessages,
                systemPrompt = systemPrompt,
                stream = modelConfig?.streaming != com.example.core.model.CapabilityState.UNSUPPORTED,
                onConnectionAdapted = { adapted ->
                    activeConn = adapted
                    onConnectionAdapted(adapted)
                }
            ).getOrElse { err ->
                val idx = steps.indexOfFirst { it.id == planStepId }
                if (idx >= 0) {
                    steps[idx] = steps[idx].copy(
                        status = AgentStepStatus.FAILED,
                        output = err.message ?: "Model error"
                    )
                }
                onProgress(steps.toList(), "", reasoningAcc.toString())
                return Result.failure(err)
            }

            if (turnResult.promptTokens != null || turnResult.completionTokens != null) {
                hasTokens = true
                totalPrompt += turnResult.promptTokens ?: 0
                totalCompletion += turnResult.completionTokens ?: 0
            }
            if (turnResult.reasoning.isNotBlank()) {
                if (reasoningAcc.isNotEmpty()) reasoningAcc.append("\n\n")
                reasoningAcc.append(turnResult.reasoning)
            }

            val parsed = AgenticParser.parseTurn(turnResult.text)
            if (parsed.thoughts.isNotEmpty()) {
                val thoughtSummary = parsed.thoughts.joinToString("\n")
                if (reasoningAcc.isNotEmpty()) reasoningAcc.append("\n\n")
                reasoningAcc.append(thoughtSummary)
            }

            val planIdx = steps.indexOfFirst { it.id == planStepId }
            if (planIdx >= 0) {
                val doneTitle = if (parsed.toolCalls.isEmpty()) {
                    if (language == AppLanguage.PERSIAN) "گام $stepIdx: جمع‌بندی پاسخ نهایی" else "Step $stepIdx: Synthesizing final answer"
                } else {
                    if (language == AppLanguage.PERSIAN) "گام $stepIdx: تصمیم به اجرای ابزار" else "Step $stepIdx: Selected tool action"
                }
                steps[planIdx] = steps[planIdx].copy(
                    title = doneTitle,
                    output = parsed.thoughts.joinToString("\n"),
                    status = AgentStepStatus.DONE,
                    durationMs = turnResult.latencyMs
                )
            }

            if (parsed.toolCalls.isEmpty()) {
                val finalAnswer = parsed.visibleText.ifBlank { turnResult.text.trim() }
                steps.add(
                    AgentStep(
                        stepNumber = stepIdx,
                        kind = AgentStepKind.FINAL,
                        title = if (language == AppLanguage.PERSIAN) "پاسخ نهایی آماده شد" else "Final answer ready",
                        status = AgentStepStatus.DONE
                    )
                )
                val totalLatency = (System.nanoTime() - startNs) / 1_000_000L
                onProgress(steps.toList(), finalAnswer, reasoningAcc.toString())
                return Result.success(
                    AgentRunResult(
                        finalText = finalAnswer,
                        combinedReasoning = reasoningAcc.toString(),
                        steps = steps.toList(),
                        totalPromptTokens = if (hasTokens) totalPrompt else null,
                        totalCompletionTokens = if (hasTokens) totalCompletion else null,
                        totalLatencyMs = totalLatency
                    )
                )
            }

            // Append assistant tool-request turn into working scratchpad
            workingMessages.add(
                ChatMessage(
                    conversationId = conversationId,
                    role = MessageRole.ASSISTANT,
                    content = turnResult.text
                )
            )

            val observationBundle = StringBuilder()
            for (call in parsed.toolCalls) {
                val toolStepId = "tool-$stepIdx-${steps.size}"
                val argsSummary = call.args.toString().take(180)
                steps.add(
                    AgentStep(
                        id = toolStepId,
                        stepNumber = stepIdx,
                        kind = AgentStepKind.TOOL_CALL,
                        title = toolDisplayTitle(call.tool, language),
                        toolName = call.tool,
                        toolInput = argsSummary,
                        status = AgentStepStatus.RUNNING
                    )
                )
                onProgress(steps.toList(), "", reasoningAcc.toString())

                val toolStartNs = System.nanoTime()
                val execResult = toolExecutor.execute(
                    toolCall = call,
                    enabledTools = agentConfig.enabledTools,
                    excludeConversationId = conversationId
                )
                val toolMs = (System.nanoTime() - toolStartNs) / 1_000_000L

                val sIdx = steps.indexOfFirst { it.id == toolStepId }
                execResult.fold(
                    onSuccess = { out ->
                        if (sIdx >= 0) {
                            steps[sIdx] = steps[sIdx].copy(
                                output = out.take(1500),
                                status = AgentStepStatus.DONE,
                                durationMs = toolMs
                            )
                        }
                        observationBundle.append("<tool_result tool=\"").append(call.tool).append("\">\n")
                            .append(out).append("\n</tool_result>\n")
                    },
                    onFailure = { err ->
                        val msg = err.message ?: "Tool execution failed"
                        if (sIdx >= 0) {
                            steps[sIdx] = steps[sIdx].copy(
                                output = msg,
                                status = AgentStepStatus.FAILED,
                                durationMs = toolMs
                            )
                        }
                        observationBundle.append("<tool_result tool=\"").append(call.tool).append("\" error=\"true\">\n")
                            .append(msg).append("\n</tool_result>\n")
                    }
                )
                onProgress(steps.toList(), "", reasoningAcc.toString())
            }

            workingMessages.add(
                ChatMessage(
                    conversationId = conversationId,
                    role = MessageRole.USER,
                    content = "Tool execution results:\n${observationBundle.toString().trim()}\n\nContinue reasoning and call another tool if strictly needed, or provide the complete final answer directly without <tool_call> tags."
                )
            )
        }

        // Step budget exhausted: force a clean final synthesis without tools
        val synthStepId = "final-synth"
        steps.add(
            AgentStep(
                id = synthStepId,
                stepNumber = maxSteps + 1,
                kind = AgentStepKind.FINAL,
                title = if (language == AppLanguage.PERSIAN) "جمع‌بندی نهایی نتایج..." else "Synthesizing gathered results...",
                status = AgentStepStatus.RUNNING
            )
        )
        onProgress(steps.toList(), "", reasoningAcc.toString())

        workingMessages.add(
            ChatMessage(
                conversationId = conversationId,
                role = MessageRole.USER,
                content = "Step limit reached. Provide the complete final answer now using only verified observations gathered so far. Do NOT output <tool_call> tags."
            )
        )
        val synthTurn = executeModelTurn(
            connection = activeConn,
            plainApiKey = plainApiKey,
            modelId = modelId,
            modelConfig = modelConfig,
            messages = workingMessages,
            systemPrompt = baseSystemPrompt,
            stream = modelConfig?.streaming != com.example.core.model.CapabilityState.UNSUPPORTED,
            onConnectionAdapted = { adapted ->
                activeConn = adapted
                onConnectionAdapted(adapted)
            }
        ).getOrElse { err ->
            return Result.failure(err)
        }
        val finalParsed = AgenticParser.parseTurn(synthTurn.text)
        val finalAnswer = finalParsed.visibleText.ifBlank { synthTurn.text.trim() }
        val sIdx = steps.indexOfFirst { it.id == synthStepId }
        if (sIdx >= 0) {
            steps[sIdx] = steps[sIdx].copy(
                title = if (language == AppLanguage.PERSIAN) "پاسخ نهایی آماده شد" else "Final answer ready",
                status = AgentStepStatus.DONE,
                durationMs = synthTurn.latencyMs
            )
        }
        val totalLatency = (System.nanoTime() - startNs) / 1_000_000L
        return Result.success(
            AgentRunResult(
                finalText = finalAnswer,
                combinedReasoning = reasoningAcc.toString(),
                steps = steps.toList(),
                totalPromptTokens = if (hasTokens) totalPrompt else null,
                totalCompletionTokens = if (hasTokens) totalCompletion else null,
                totalLatencyMs = totalLatency
            )
        )
    }

    private data class ModelTurnOutput(
        val text: String,
        val reasoning: String,
        val promptTokens: Int?,
        val completionTokens: Int?,
        val latencyMs: Long
    )

    private suspend fun executeModelTurn(
        connection: ConnectionConfig,
        plainApiKey: String,
        modelId: String,
        modelConfig: ModelConfig?,
        messages: List<ChatMessage>,
        systemPrompt: String,
        stream: Boolean,
        onConnectionAdapted: suspend (ConnectionConfig) -> Unit
    ): Result<ModelTurnOutput> {
        val textAcc = StringBuilder()
        val reasonAcc = StringBuilder()
        var completedEvent: StreamEvent.Completed? = null
        var failedEvent: StreamEvent.Failed? = null

        try {
            aiClient.sendChat(
                connection = connection,
                plainApiKey = plainApiKey,
                modelId = modelId,
                modelConfig = modelConfig,
                messages = messages,
                systemPrompt = systemPrompt,
                stream = stream
            ).collect { event ->
                when (event) {
                    is StreamEvent.ConnectionAdapted -> onConnectionAdapted(event.updatedConnection)
                    is StreamEvent.Delta -> {
                        textAcc.append(event.textDelta)
                        reasonAcc.append(event.reasoningDelta)
                    }
                    is StreamEvent.Completed -> completedEvent = event
                    is StreamEvent.Failed -> failedEvent = event
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            return Result.failure(e)
        }

        val fail = failedEvent
        if (fail != null) {
            return Result.failure(IllegalStateException(fail.message))
        }
        val comp = completedEvent
        return Result.success(
            ModelTurnOutput(
                text = comp?.fullText?.ifEmpty { textAcc.toString() } ?: textAcc.toString(),
                reasoning = comp?.fullReasoning?.ifEmpty { reasonAcc.toString() } ?: reasonAcc.toString(),
                promptTokens = comp?.promptTokens,
                completionTokens = comp?.completionTokens,
                latencyMs = comp?.latencyMs ?: 0L
            )
        )
    }

    private fun buildAgentSystemPrompt(
        baseSystemPrompt: String,
        enabledTools: Set<AgentToolType>,
        maxSteps: Int,
        language: AppLanguage
    ): String {
        val toolDocs = buildString {
            if (AgentToolType.WEB_SEARCH in enabledTools) {
                append("- `web_search`: {\"query\": \"search terms\"} — Search live web & Wikipedia for up-to-date facts.\n")
            }
            if (AgentToolType.FETCH_WEBPAGE in enabledTools) {
                append("- `fetch_webpage`: {\"url\": \"https://...\"} — Read clean text from a webpage or JSON endpoint.\n")
            }
            if (AgentToolType.CALCULATOR in enabledTools) {
                append("- `calculate`: {\"expression\": \"(12.5 * 8) + sqrt(144)\"} — Exact mathematical expression evaluator (+, -, *, /, ^, %, sqrt, sin, cos, tan, ln, log10, exp, abs, pi, e).\n")
            }
            if (AgentToolType.DATETIME in enabledTools) {
                append("- `current_datetime`: {\"timezone\": \"Asia/Tehran\"} — Get current Gregorian & Persian (Jalali) date, time, and weekday.\n")
            }
            if (AgentToolType.CHAT_MEMORY in enabledTools) {
                append("- `search_chat_memory`: {\"query\": \"keywords\"} — Search the user's saved conversation history in HOMA.\n")
            }
            if (AgentToolType.DEVICE_AUTOMATION in enabledTools) {
                append("- `phone_list_apps`: {\"query\": \"optional name\"} — List installed launchable apps on the user's phone.\n")
                append("- `phone_open_app`: {\"app\": \"Telegram\", \"uri\": \"optional deep link\"} — Open an app by Persian/English name, package, settings screen (e.g. wifi/bluetooth), or URI, and inspect the opened screen.\n")
                append("- `phone_screen_state`: {} — Read current visible screen UI elements with [index], text, desc, id, flags, and coordinates.\n")
                append("- `phone_tap`: {\"node_index\": 3} or {\"text\": \"Send\"} or {\"view_id\": \"...\"} or {\"x\": 500, \"y\": 900} — Tap a button/item and observe the updated screen.\n")
                append("- `phone_type_text`: {\"text\": \"سلام\", \"node_index\": 2, \"target_hint\": \"Message\", \"submit\": false} — Type text into an editable field and observe the updated screen.\n")
                append("- `phone_scroll`: {\"direction\": \"down|up|left|right\"} — Scroll the current screen and observe the updated screen.\n")
                append("- `phone_global_action`: {\"action\": \"back|home|recents|notifications\"} — Trigger system navigation action.\n")
                append("- `phone_wait`: {\"ms\": 1200} — Wait briefly for an app or message list to finish loading.\n")
            }
        }
        val automationGuide = if (AgentToolType.DEVICE_AUTOMATION in enabledTools) {
            """

            Device Automation Rules:
            - When the user asks to open an app, send a message (e.g., Telegram/WhatsApp/SMS), or operate the phone, use `phone_open_app` first, inspect the returned [Screen State] elements carefully, and execute one clear UI step at a time (`phone_tap`, `phone_type_text`, `phone_scroll`, `phone_global_action`).
            - Always verify element indices/text from the latest [Screen State] before tapping or typing. After typing a message in chat apps, inspect the refreshed screen to confirm and tap the visible Send button if needed.
            - Safety Guardrail: NEVER perform financial transfers, purchases, password/security changes, account deletions, or irreversible destructive actions without explicit confirmation from the user. If an unexpected login, permission prompt, or ambiguous recipient appears, stop and ask the user.
            - If any tool returns `ACCESSIBILITY_SERVICE_DISABLED`, stop calling automation tools and clearly tell the user to tap the "Enable Automation" banner in HOMA to turn on HOMA Device Automation in Android Accessibility Settings.
            """.trimIndent()
        } else ""

        val langNote = if (language == AppLanguage.PERSIAN) {
            "Respond to the user in clear Persian (unless they ask for another language) and format math cleanly with LaTeX ($...$ / $$...$$)."
        } else {
            "Respond cleanly in the user's language and format math cleanly with LaTeX ($...$ / $$...$$)."
        }
        return buildString {
            if (baseSystemPrompt.isNotBlank()) {
                append(baseSystemPrompt.trim()).append("\n\n")
            }
            append(
                """
                You are operating in HOMA Autonomous Agentic Mode (budget: up to $maxSteps steps).
                You can plan multi-step tasks and invoke real tools when helpful to verify facts, run exact math, fetch web pages, check current date/time, search saved chats, or automate actions across apps on the phone.

                Available tools:
                $toolDocs
                How to invoke a tool:
                Output a brief <thought>...</thought> explaining what you need, followed by one or more <tool_call>{"tool": "tool_name", "args": {...}}</tool_call> blocks, and STOP immediately after </tool_call> without guessing tool results.$automationGuide

                When you have verified information or completed the requested action (or if no tool is needed), write ONLY the clean final answer directly for the user with NO <tool_call> tags.
                $langNote
                """.trimIndent()
            )
        }
    }

    private fun toolDisplayTitle(toolName: String, language: AppLanguage): String = when (toolName.lowercase(Locale.US)) {
        "web_search" -> if (language == AppLanguage.PERSIAN) "جستجوی وب" else "Web Search"
        "fetch_webpage" -> if (language == AppLanguage.PERSIAN) "خواندن صفحه وب" else "Fetch Webpage"
        "calculate" -> if (language == AppLanguage.PERSIAN) "محاسبه دقیق ریاضی" else "Precision Calculator"
        "current_datetime" -> if (language == AppLanguage.PERSIAN) "دریافت زمان و تاریخ" else "Date & Time"
        "search_chat_memory" -> if (language == AppLanguage.PERSIAN) "جستجو در حافظه گفتگوها" else "Search Chat Memory"
        "phone_list_apps" -> if (language == AppLanguage.PERSIAN) "فهرست برنامه‌های گوشی" else "List Installed Apps"
        "phone_open_app" -> if (language == AppLanguage.PERSIAN) "باز کردن برنامه" else "Open App"
        "phone_screen_state" -> if (language == AppLanguage.PERSIAN) "بررسی عناصر صفحه" else "Inspect Screen"
        "phone_tap" -> if (language == AppLanguage.PERSIAN) "لمس دکمه / عنصر صفحه" else "Tap UI Element"
        "phone_type_text" -> if (language == AppLanguage.PERSIAN) "نوشتن متن در صفحه" else "Type Text"
        "phone_scroll" -> if (language == AppLanguage.PERSIAN) "اسکرول صفحه" else "Scroll Screen"
        "phone_global_action" -> if (language == AppLanguage.PERSIAN) "کلید ناوبری سیستم" else "System Navigation"
        "phone_wait" -> if (language == AppLanguage.PERSIAN) "انتظار بارگذاری صفحه" else "Wait for UI"
        else -> toolName
    }
}
