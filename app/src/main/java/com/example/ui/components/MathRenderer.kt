package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

sealed interface MathNode {
    data class Row(val items: List<MathNode>) : MathNode
    data class Lines(val lines: List<MathNode>) : MathNode
    data class Symbol(
        val text: String,
        val italic: Boolean = false,
        val bold: Boolean = false,
        val isOperator: Boolean = false
    ) : MathNode
    data class TextRun(val text: String, val bold: Boolean = false, val italic: Boolean = false) : MathNode
    data class Fraction(val num: MathNode, val den: MathNode) : MathNode
    data class Sqrt(val radicand: MathNode, val index: MathNode? = null) : MathNode
    data class SupSub(val base: MathNode, val sup: MathNode? = null, val sub: MathNode? = null) : MathNode
    data class BigOp(val symbol: String, val upper: MathNode? = null, val lower: MathNode? = null) : MathNode
    data class Accent(val base: MathNode, val kind: AccentKind) : MathNode
    data class Delimited(val left: String, val body: MathNode, val right: String) : MathNode
    data class Matrix(
        val rows: List<List<MathNode>>,
        val leftDelim: String,
        val rightDelim: String
    ) : MathNode
}

enum class AccentKind { OVERLINE, UNDERLINE, VECTOR, HAT, TILDE, DOT }

object MathSymbols {
    val greekAndSymbols: Map<String, String> = mapOf(
        // Lowercase Greek
        "alpha" to "α", "beta" to "β", "gamma" to "γ", "delta" to "δ",
        "epsilon" to "ε", "varepsilon" to "ε", "zeta" to "ζ", "eta" to "η",
        "theta" to "θ", "vartheta" to "ϑ", "iota" to "ι", "kappa" to "κ",
        "lambda" to "λ", "mu" to "μ", "nu" to "ν", "xi" to "ξ",
        "pi" to "π", "varpi" to "ϖ", "rho" to "ρ", "varrho" to "ϱ",
        "sigma" to "σ", "varsigma" to "ς", "tau" to "τ", "upsilon" to "υ",
        "phi" to "φ", "varphi" to "ϕ", "chi" to "χ", "psi" to "ψ", "omega" to "ω",
        // Uppercase Greek
        "Gamma" to "Γ", "Delta" to "Δ", "Theta" to "Θ", "Lambda" to "Λ",
        "Xi" to "Ξ", "Pi" to "Π", "Sigma" to "Σ", "Upsilon" to "Υ",
        "Phi" to "Φ", "Psi" to "Ψ", "Omega" to "Ω",
        // Operators & Relations
        "times" to "×", "div" to "÷", "cdot" to "·", "cdots" to "⋯",
        "ldots" to "…", "dots" to "…", "vdots" to "⋮", "ddots" to "⋱",
        "pm" to "±", "mp" to "∓", "ast" to "∗", "star" to "⋆", "circ" to "∘",
        "bullet" to "•", "oplus" to "⊕", "ominus" to "⊖", "otimes" to "⊗", "oslash" to "⊘",
        "leq" to "≤", "le" to "≤", "geq" to "≥", "ge" to "≥",
        "neq" to "≠", "ne" to "≠", "approx" to "≈", "equiv" to "≡",
        "cong" to "≅", "sim" to "∼", "simeq" to "≃", "propto" to "∝",
        "ll" to "≪", "gg" to "≫", "doteq" to "≐",
        // Set theory & Logic
        "in" to "∈", "notin" to "∉", "ni" to "∋",
        "subset" to "⊂", "subseteq" to "⊆", "subsetneq" to "⊊",
        "supset" to "⊃", "supseteq" to "⊇",
        "cup" to "∪", "cap" to "∩", "setminus" to "∖",
        "emptyset" to "∅", "varnothing" to "∅",
        "forall" to "∀", "exists" to "∃", "nexists" to "∄",
        "land" to "∧", "wedge" to "∧", "lor" to "∨", "vee" to "∨",
        "lnot" to "¬", "neg" to "¬", "top" to "⊤", "bot" to "⊥",
        "models" to "⊨", "vdash" to "⊢",
        "therefore" to "∴", "because" to "∵",
        // Arrows
        "rightarrow" to "→", "to" to "→", "leftarrow" to "←", "gets" to "←",
        "leftrightarrow" to "↔", "mapsto" to "↦",
        "Rightarrow" to "⇒", "implies" to "⇒", "Leftarrow" to "⇐",
        "Leftrightarrow" to "⇔", "iff" to "⇔",
        "uparrow" to "↑", "downarrow" to "↓", "nearrow" to "↗", "searrow" to "↘",
        // Calculus & Misc
        "infty" to "∞", "partial" to "∂", "nabla" to "∇",
        "aleph" to "ℵ", "hbar" to "ℏ", "ell" to "ℓ", "Re" to "ℜ", "Im" to "ℑ",
        "angle" to "∠", "measuredangle" to "∡", "triangle" to "△",
        "perp" to "⊥", "parallel" to "∥", "degree" to "°", "prime" to "′",
        "checkmark" to "✓", "dagger" to "†", "ddagger" to "‡",
        "langle" to "⟨", "rangle" to "⟩", "lceil" to "⌈", "rceil" to "⌉",
        "lfloor" to "⌊", "rfloor" to "⌋", "mid" to "|", "Vert" to "‖", "lVert" to "‖", "rVert" to "‖"
    )

    val bigOperators: Map<String, String> = mapOf(
        "sum" to "∑",
        "prod" to "∏",
        "coprod" to "∐",
        "int" to "∫",
        "iint" to "∬",
        "iiint" to "∭",
        "oint" to "∮",
        "bigcup" to "⋃",
        "bigcap" to "⋂",
        "bigoplus" to "⨁",
        "bigotimes" to "⨂",
        "lim" to "lim",
        "limsup" to "lim sup",
        "liminf" to "lim inf",
        "sup" to "sup",
        "inf" to "inf",
        "max" to "max",
        "min" to "min",
        "argmax" to "arg max",
        "argmin" to "arg min"
    )

    val namedFunctions: Set<String> = setOf(
        "sin", "cos", "tan", "cot", "sec", "csc",
        "arcsin", "arccos", "arctan",
        "sinh", "cosh", "tanh", "coth",
        "log", "ln", "lg", "exp", "det", "dim", "ker", "deg",
        "gcd", "lcm", "mod", "bmod", "pmod", "Pr", "hom", "rank"
    )

    val blackboardBold: Map<Char, String> = mapOf(
        'R' to "ℝ", 'N' to "ℕ", 'Z' to "ℤ", 'Q' to "ℚ",
        'C' to "ℂ", 'P' to "ℙ", 'E' to "𝔼", 'F' to "𝔽", 'H' to "ℍ"
    )

    val binaryOps: Set<String> = setOf(
        "+", "-", "=", "<", ">", "≤", "≥", "≠", "≈", "≡", "≅", "∼", "≃", "∝",
        "×", "÷", "·", "±", "∓", "⊕", "⊖", "⊗", "∈", "∉", "⊂", "⊆", "⊃", "⊇",
        "∪", "∩", "∧", "∨", "→", "←", "↔", "⇒", "⇐", "⇔", "↦", "≪", "≫", "∖"
    )

    val simpleVulgarFractions: Map<Pair<String, String>, String> = mapOf(
        ("1" to "2") to "½", ("1" to "3") to "⅓", ("2" to "3") to "⅔",
        ("1" to "4") to "¼", ("3" to "4") to "¾", ("1" to "5") to "⅕",
        ("2" to "5") to "⅖", ("3" to "5") to "⅗", ("4" to "5") to "⅘",
        ("1" to "6") to "⅙", ("5" to "6") to "⅚", ("1" to "8") to "⅛",
        ("3" to "8") to "⅜", ("5" to "8") to "⅝", ("7" to "8") to "⅞"
    )
}

object LatexParser {
    fun parse(input: String): MathNode {
        val cleaned = input.trim()
        if (cleaned.isEmpty()) return MathNode.Symbol("")
        return ParserState(cleaned).parseExpression(stopAtEnvEnd = null)
    }

    private class ParserState(private val src: String) {
        var pos = 0

        private fun skipSpaces() {
            while (pos < src.length && src[pos].isWhitespace()) {
                pos++
            }
        }

        fun parseExpression(stopAtBrace: Boolean = false, stopAtEnvEnd: String? = null): MathNode {
            val lines = mutableListOf<List<MathNode>>()
            var currentLine = mutableListOf<MathNode>()

            while (pos < src.length) {
                skipSpaces()
                if (pos >= src.length) break

                val ch = src[pos]
                if (stopAtBrace && ch == '}') {
                    pos++
                    break
                }
                if (stopAtEnvEnd != null && src.startsWith("\\end{$stopAtEnvEnd}", pos)) {
                    break
                }
                if (stopAtEnvEnd != null && (ch == '&' || src.startsWith("\\\\", pos))) {
                    break
                }

                // Line break outside environment
                if (src.startsWith("\\\\", pos)) {
                    pos += 2
                    // Skip optional [spacing] after \\
                    skipSpaces()
                    if (pos < src.length && src[pos] == '[') {
                        val close = src.indexOf(']', pos + 1)
                        if (close != -1 && close - pos < 16) pos = close + 1
                    }
                    lines.add(currentLine)
                    currentLine = mutableListOf()
                    continue
                }

                // Alignment tab & outside matrix -> gentle spacing
                if (ch == '&') {
                    pos++
                    currentLine.add(MathNode.Symbol("  "))
                    continue
                }

                val node = parseAtomWithScripts()
                if (node != null) {
                    currentLine.add(node)
                }
            }

            if (currentLine.isNotEmpty() || lines.isEmpty()) {
                lines.add(currentLine)
            }

            val rowNodes = lines.map { items ->
                when (items.size) {
                    0 -> MathNode.Symbol("")
                    1 -> items[0]
                    else -> MathNode.Row(items)
                }
            }
            return if (rowNodes.size == 1) rowNodes[0] else MathNode.Lines(rowNodes)
        }

        private fun parseAtomWithScripts(): MathNode? {
            var base = parsePrimaryAtom() ?: return null
            var sup: MathNode? = null
            var sub: MathNode? = null

            while (true) {
                skipSpaces()
                if (pos >= src.length) break
                when (src[pos]) {
                    '^' -> {
                        pos++
                        val arg = parseGroupOrSingleToken()
                        sup = if (sup == null) arg else MathNode.Row(listOf(sup, arg))
                    }
                    '_' -> {
                        pos++
                        val arg = parseGroupOrSingleToken()
                        sub = if (sub == null) arg else MathNode.Row(listOf(sub, arg))
                    }
                    '\'' -> {
                        val primes = StringBuilder()
                        while (pos < src.length && src[pos] == '\'') {
                            primes.append('′')
                            pos++
                        }
                        val primeNode = MathNode.Symbol(primes.toString())
                        sup = if (sup == null) primeNode else MathNode.Row(listOf(sup, primeNode))
                    }
                    else -> break
                }
            }

            if (sup != null || sub != null) {
                base = if (base is MathNode.BigOp && base.upper == null && base.lower == null) {
                    base.copy(upper = sup, lower = sub)
                } else {
                    MathNode.SupSub(base, sup = sup, sub = sub)
                }
            }
            return base
        }

        private fun parsePrimaryAtom(): MathNode? {
            skipSpaces()
            if (pos >= src.length) return null
            val ch = src[pos]

            return when {
                ch == '{' -> {
                    pos++
                    parseExpression(stopAtBrace = true)
                }
                ch == '\\' -> parseCommand()
                ch.isDigit() -> {
                    val start = pos
                    while (pos < src.length && (src[pos].isDigit() || (src[pos] == '.' && pos + 1 < src.length && src[pos + 1].isDigit()))) {
                        pos++
                    }
                    MathNode.Symbol(src.substring(start, pos), italic = false)
                }
                ch.isLetter() -> {
                    pos++
                    MathNode.Symbol(ch.toString(), italic = true)
                }
                else -> {
                    pos++
                    val mapped = when (ch) {
                        '-' -> "−"
                        '*' -> "·"
                        else -> ch.toString()
                    }
                    MathNode.Symbol(mapped, isOperator = mapped in MathSymbols.binaryOps)
                }
            }
        }

        private fun parseGroupOrSingleToken(): MathNode {
            skipSpaces()
            if (pos >= src.length) return MathNode.Symbol("")
            if (src[pos] == '{') {
                pos++
                return parseExpression(stopAtBrace = true)
            }
            return parsePrimaryAtom() ?: MathNode.Symbol("")
        }

        private fun readRawBraceGroup(): String {
            skipSpaces()
            if (pos >= src.length) return ""
            if (src[pos] != '{') {
                val ch = src[pos]
                pos++
                return ch.toString()
            }
            pos++
            val start = pos
            var depth = 1
            while (pos < src.length && depth > 0) {
                when (src[pos]) {
                    '\\' -> pos += if (pos + 1 < src.length) 2 else 1
                    '{' -> {
                        depth++; pos++
                    }
                    '}' -> {
                        depth--
                        if (depth == 0) {
                            val content = src.substring(start, pos)
                            pos++
                            return content
                        }
                        pos++
                    }
                    else -> pos++
                }
            }
            return src.substring(start)
        }

        private fun parseCommand(): MathNode {
            pos++ // skip '\'
            if (pos >= src.length) return MathNode.Symbol("")
            val first = src[pos]

            // Single non-letter command (e.g., \{, \}, \%, \, , \;, \!, \ , \\)
            if (!first.isLetter()) {
                pos++
                return when (first) {
                    '{', '}', '%', '$', '&', '#', '_' -> MathNode.Symbol(first.toString())
                    ',', ':', ';' -> MathNode.Symbol(" ")
                    ' ' -> MathNode.Symbol(" ")
                    '!' -> MathNode.Symbol("")
                    '|' -> MathNode.Symbol("‖")
                    else -> MathNode.Symbol(first.toString())
                }
            }

            val start = pos
            while (pos < src.length && src[pos].isLetter()) pos++
            val cmd = src.substring(start, pos)
            // Skip trailing * on starred commands like align* or equation*
            if (pos < src.length && src[pos] == '*') pos++

            return when (cmd) {
                "frac", "dfrac", "tfrac", "cfrac" -> {
                    val num = parseGroupOrSingleToken()
                    val den = parseGroupOrSingleToken()
                    MathNode.Fraction(num, den)
                }
                "binom", "dbinom", "tbinom" -> {
                    val top = parseGroupOrSingleToken()
                    val bot = parseGroupOrSingleToken()
                    MathNode.Matrix(listOf(listOf(top), listOf(bot)), "(", ")")
                }
                "sqrt" -> {
                    skipSpaces()
                    var index: MathNode? = null
                    if (pos < src.length && src[pos] == '[') {
                        pos++
                        val endBracket = src.indexOf(']', pos)
                        if (endBracket != -1) {
                            val idxRaw = src.substring(pos, endBracket)
                            pos = endBracket + 1
                            index = parse(idxRaw)
                        }
                    }
                    val radicand = parseGroupOrSingleToken()
                    MathNode.Sqrt(radicand, index)
                }
                "left" -> {
                    val leftDelim = readDelimiterToken()
                    val body = parseUntilRightDelimiter()
                    val rightDelim = readDelimiterToken()
                    MathNode.Delimited(leftDelim, body, rightDelim)
                }
                "right" -> {
                    // Unmatched \right: read token and ignore
                    readDelimiterToken()
                    MathNode.Symbol("")
                }
                "begin" -> parseEnvironment()
                "end" -> {
                    readRawBraceGroup()
                    MathNode.Symbol("")
                }
                "overline", "bar" -> MathNode.Accent(parseGroupOrSingleToken(), AccentKind.OVERLINE)
                "underline" -> MathNode.Accent(parseGroupOrSingleToken(), AccentKind.UNDERLINE)
                "vec", "overrightarrow" -> MathNode.Accent(parseGroupOrSingleToken(), AccentKind.VECTOR)
                "hat", "widehat" -> MathNode.Accent(parseGroupOrSingleToken(), AccentKind.HAT)
                "tilde", "widetilde" -> MathNode.Accent(parseGroupOrSingleToken(), AccentKind.TILDE)
                "dot", "ddot" -> MathNode.Accent(parseGroupOrSingleToken(), AccentKind.DOT)
                "text", "textrm", "mathrm", "operatorname", "mbox", "mathsf" -> {
                    val raw = readRawBraceGroup()
                    MathNode.TextRun(raw, bold = false, italic = false)
                }
                "textbf", "mathbf", "boldsymbol" -> {
                    val raw = readRawBraceGroup()
                    MathNode.TextRun(raw, bold = true, italic = false)
                }
                "textit", "mathit" -> {
                    val raw = readRawBraceGroup()
                    MathNode.TextRun(raw, bold = false, italic = true)
                }
                "mathbb" -> {
                    val raw = readRawBraceGroup()
                    val mapped = raw.map { MathSymbols.blackboardBold[it] ?: it.toString() }.joinToString("")
                    MathNode.Symbol(mapped, bold = true)
                }
                "mathcal", "mathscr" -> {
                    val raw = readRawBraceGroup()
                    MathNode.Symbol(raw, italic = true)
                }
                "quad" -> MathNode.Symbol("  ")
                "qquad" -> MathNode.Symbol("    ")
                "displaystyle", "textstyle", "scriptstyle", "limits", "nolimits", "big", "Big", "bigg", "Bigg", "notag", "nonumber" ->
                    MathNode.Symbol("")
                "pmod" -> {
                    val inner = parseGroupOrSingleToken()
                    MathNode.Row(listOf(MathNode.Symbol(" (mod "), inner, MathNode.Symbol(")")))
                }
                "bmod" -> MathNode.Symbol(" mod ")
                "not" -> {
                    skipSpaces()
                    if (pos < src.length && src[pos] == '=') {
                        pos++
                        MathNode.Symbol("≠", isOperator = true)
                    } else if (src.startsWith("\\in", pos)) {
                        pos += 3
                        MathNode.Symbol("∉", isOperator = true)
                    } else if (src.startsWith("\\subset", pos)) {
                        pos += 7
                        MathNode.Symbol("⊄", isOperator = true)
                    } else {
                        MathNode.Symbol("¬")
                    }
                }
                in MathSymbols.bigOperators -> {
                    MathNode.BigOp(MathSymbols.bigOperators[cmd]!!)
                }
                in MathSymbols.namedFunctions -> {
                    MathNode.Symbol(cmd, italic = false)
                }
                in MathSymbols.greekAndSymbols -> {
                    val sym = MathSymbols.greekAndSymbols[cmd]!!
                    MathNode.Symbol(sym, isOperator = sym in MathSymbols.binaryOps)
                }
                else -> MathNode.Symbol(cmd)
            }
        }

        private fun readDelimiterToken(): String {
            skipSpaces()
            if (pos >= src.length) return ""
            val ch = src[pos]
            if (ch == '.') {
                pos++
                return ""
            }
            if (ch == '\\') {
                pos++
                if (pos >= src.length) return ""
                if (!src[pos].isLetter()) {
                    val c = src[pos]
                    pos++
                    return if (c == '|') "‖" else c.toString()
                }
                val s = pos
                while (pos < src.length && src[pos].isLetter()) pos++
                val cmd = src.substring(s, pos)
                return MathSymbols.greekAndSymbols[cmd] ?: cmd
            }
            pos++
            return ch.toString()
        }

        private fun parseUntilRightDelimiter(): MathNode {
            val items = mutableListOf<MathNode>()
            while (pos < src.length) {
                skipSpaces()
                if (pos >= src.length) break
                if (src.startsWith("\\right", pos)) {
                    pos += 6
                    break
                }
                if (src[pos] == '}') break
                val node = parseAtomWithScripts()
                if (node != null) items.add(node) else pos++
            }
            return when (items.size) {
                0 -> MathNode.Symbol("")
                1 -> items[0]
                else -> MathNode.Row(items)
            }
        }

        private fun parseEnvironment(): MathNode {
            val env = readRawBraceGroup().trim()
            val envBase = env.removeSuffix("*")
            val endMarker = "\\end{$env}"
            val isMatrixOrCases = envBase in setOf(
                "pmatrix", "bmatrix", "Bmatrix", "vmatrix", "Vmatrix", "matrix", "smallmatrix", "cases", "array"
            )

            // Optional column spec for array: \begin{array}{cc}
            if (envBase == "array") {
                skipSpaces()
                if (pos < src.length && src[pos] == '{') {
                    readRawBraceGroup()
                }
            }

            if (isMatrixOrCases) {
                val rows = mutableListOf<List<MathNode>>()
                var currentRow = mutableListOf<MathNode>()
                while (pos < src.length) {
                    skipSpaces()
                    if (src.startsWith(endMarker, pos)) {
                        pos += endMarker.length
                        break
                    }
                    val cell = parseCell(endMarker)
                    currentRow.add(cell)
                    skipSpaces()
                    when {
                        src.startsWith("&", pos) -> pos++
                        src.startsWith("\\\\", pos) -> {
                            pos += 2
                            rows.add(currentRow)
                            currentRow = mutableListOf()
                        }
                        src.startsWith(endMarker, pos) -> {
                            pos += endMarker.length
                            break
                        }
                    }
                }
                if (currentRow.isNotEmpty()) rows.add(currentRow)

                val (left, right) = when (envBase) {
                    "pmatrix" -> "(" to ")"
                    "bmatrix" -> "[" to "]"
                    "Bmatrix" -> "{" to "}"
                    "vmatrix" -> "|" to "|"
                    "Vmatrix" -> "‖" to "‖"
                    "cases" -> "{" to ""
                    else -> "" to ""
                }
                return MathNode.Matrix(rows, left, right)
            }

            // Alignment / Equation / Gather environment
            val lines = mutableListOf<MathNode>()
            while (pos < src.length) {
                skipSpaces()
                if (src.startsWith(endMarker, pos)) {
                    pos += endMarker.length
                    break
                }
                val lineParts = mutableListOf<MathNode>()
                while (pos < src.length) {
                    skipSpaces()
                    if (src.startsWith(endMarker, pos) || src.startsWith("\\\\", pos)) break
                    if (src[pos] == '&') {
                        pos++
                        lineParts.add(MathNode.Symbol(" "))
                        continue
                    }
                    val cell = parseCell(endMarker)
                    lineParts.add(cell)
                }
                val lineNode = when (lineParts.size) {
                    0 -> MathNode.Symbol("")
                    1 -> lineParts[0]
                    else -> MathNode.Row(lineParts)
                }
                lines.add(lineNode)
                if (src.startsWith("\\\\", pos)) {
                    pos += 2
                }
            }
            return when (lines.size) {
                0 -> MathNode.Symbol("")
                1 -> lines[0]
                else -> MathNode.Lines(lines)
            }
        }

        private fun parseCell(endMarker: String): MathNode {
            val items = mutableListOf<MathNode>()
            while (pos < src.length) {
                skipSpaces()
                if (pos >= src.length) break
                if (src.startsWith(endMarker, pos) || src.startsWith("\\\\", pos) || src[pos] == '&') {
                    break
                }
                if (src[pos] == '}') break
                val node = parseAtomWithScripts()
                if (node != null) items.add(node) else pos++
            }
            return when (items.size) {
                0 -> MathNode.Symbol("")
                1 -> items[0]
                else -> MathNode.Row(items)
            }
        }
    }
}

/**
 * Formats an inline LaTeX expression into a styled AnnotatedString using serif mathematical
 * typography, real BaselineShift superscripts/subscripts, and Unicode mathematical notation.
 */
fun formatInlineMathAnnotated(
    latex: String,
    colors: ColorScheme,
    useAccentColor: Boolean = false
): AnnotatedString {
    val ast = LatexParser.parse(latex)
    val baseColor = if (useAccentColor) colors.primary else colors.onSurface
    return buildAnnotatedString {
        appendMathNodeInline(ast, baseColor, baseFontSize = 15.sp)
    }
}

/**
 * Plain-text mathematical rendering (useful for testing and clipboard/speech fallback).
 */
fun formatMathPlainText(latex: String): String {
    val ast = LatexParser.parse(latex)
    return buildString { appendMathNodePlain(ast) }.trim()
}

private fun AnnotatedString.Builder.appendMathNodeInline(
    node: MathNode,
    color: Color,
    baseFontSize: TextUnit,
    shift: BaselineShift = BaselineShift.None
) {
    when (node) {
        is MathNode.Row -> node.items.forEach { appendMathNodeInline(it, color, baseFontSize, shift) }
        is MathNode.Lines -> node.lines.forEachIndexed { idx, line ->
            if (idx > 0) append("; ")
            appendMathNodeInline(line, color, baseFontSize, shift)
        }
        is MathNode.Symbol -> {
            val display = if (node.isOperator && node.text !in listOf("-", "−", "/")) {
                " ${node.text} "
            } else if (node.text == "−") {
                " − "
            } else {
                node.text
            }
            withStyle(
                SpanStyle(
                    fontFamily = FontFamily.Serif,
                    fontStyle = if (node.italic) FontStyle.Italic else FontStyle.Normal,
                    fontWeight = if (node.bold) FontWeight.Bold else FontWeight.Normal,
                    color = color,
                    fontSize = baseFontSize,
                    baselineShift = shift
                )
            ) {
                append(display)
            }
        }
        is MathNode.TextRun -> {
            withStyle(
                SpanStyle(
                    fontStyle = if (node.italic) FontStyle.Italic else FontStyle.Normal,
                    fontWeight = if (node.bold) FontWeight.Bold else FontWeight.Normal,
                    color = color,
                    fontSize = baseFontSize,
                    baselineShift = shift
                )
            ) {
                append(node.text)
            }
        }
        is MathNode.Fraction -> {
            val numPlain = buildString { appendMathNodePlain(node.num) }.trim()
            val denPlain = buildString { appendMathNodePlain(node.den) }.trim()
            val vulgar = MathSymbols.simpleVulgarFractions[numPlain to denPlain]
            if (vulgar != null && shift == BaselineShift.None) {
                withStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Serif,
                        color = color,
                        fontSize = baseFontSize
                    )
                ) {
                    append(vulgar)
                }
            } else {
                val wrapNum = isCompoundForSlash(node.num)
                val wrapDen = isCompoundForSlash(node.den)
                if (wrapNum) appendMathChar("(", color, baseFontSize, shift)
                appendMathNodeInline(node.num, color, baseFontSize, shift)
                if (wrapNum) appendMathChar(")", color, baseFontSize, shift)
                appendMathChar("/", color, baseFontSize, shift)
                if (wrapDen) appendMathChar("(", color, baseFontSize, shift)
                appendMathNodeInline(node.den, color, baseFontSize, shift)
                if (wrapDen) appendMathChar(")", color, baseFontSize, shift)
            }
        }
        is MathNode.Sqrt -> {
            if (node.index != null) {
                appendMathNodeInline(
                    node.index,
                    color,
                    (baseFontSize.value * 0.72f).sp,
                    BaselineShift.Superscript
                )
            }
            appendMathChar("√", color, baseFontSize, shift)
            val needsParen = !isSingleShortAtom(node.radicand)
            if (needsParen) appendMathChar("(", color, baseFontSize, shift)
            appendMathNodeInline(node.radicand, color, baseFontSize, shift)
            if (needsParen) appendMathChar(")", color, baseFontSize, shift)
        }
        is MathNode.SupSub -> {
            appendMathNodeInline(node.base, color, baseFontSize, shift)
            val scriptSize = (baseFontSize.value * 0.74f).sp
            node.sub?.let {
                appendMathNodeInline(it, color, scriptSize, BaselineShift.Subscript)
            }
            node.sup?.let {
                appendMathNodeInline(it, color, scriptSize, BaselineShift.Superscript)
            }
        }
        is MathNode.BigOp -> {
            appendMathChar(node.symbol, color, baseFontSize, shift)
            val scriptSize = (baseFontSize.value * 0.74f).sp
            node.lower?.let {
                appendMathNodeInline(it, color, scriptSize, BaselineShift.Subscript)
            }
            node.upper?.let {
                appendMathNodeInline(it, color, scriptSize, BaselineShift.Superscript)
            }
            append(" ")
        }
        is MathNode.Accent -> {
            when (node.kind) {
                AccentKind.VECTOR -> {
                    appendMathNodeInline(node.base, color, baseFontSize, shift)
                    appendMathChar("\u20D7", color, baseFontSize, shift)
                }
                AccentKind.HAT -> {
                    appendMathNodeInline(node.base, color, baseFontSize, shift)
                    appendMathChar("\u0302", color, baseFontSize, shift)
                }
                AccentKind.TILDE -> {
                    appendMathNodeInline(node.base, color, baseFontSize, shift)
                    appendMathChar("\u0303", color, baseFontSize, shift)
                }
                AccentKind.DOT -> {
                    appendMathNodeInline(node.base, color, baseFontSize, shift)
                    appendMathChar("\u0307", color, baseFontSize, shift)
                }
                AccentKind.OVERLINE -> {
                    withStyle(SpanStyle(textDecoration = TextDecoration.Underline, color = color)) {
                        appendMathNodeInline(node.base, color, baseFontSize, shift)
                    }
                    appendMathChar("\u0304", color, baseFontSize, shift)
                }
                AccentKind.UNDERLINE -> {
                    withStyle(SpanStyle(textDecoration = TextDecoration.Underline, color = color)) {
                        appendMathNodeInline(node.base, color, baseFontSize, shift)
                    }
                }
            }
        }
        is MathNode.Delimited -> {
            if (node.left.isNotEmpty()) appendMathChar(node.left, color, baseFontSize, shift)
            appendMathNodeInline(node.body, color, baseFontSize, shift)
            if (node.right.isNotEmpty()) appendMathChar(node.right, color, baseFontSize, shift)
        }
        is MathNode.Matrix -> {
            // Special binomial formatting inline if 2x1 with "(" ")"
            if (node.leftDelim == "(" && node.rightDelim == ")" && node.rows.size == 2 && node.rows.all { it.size == 1 }) {
                appendMathChar("C(", color, baseFontSize, shift)
                appendMathNodeInline(node.rows[0][0], color, baseFontSize, shift)
                appendMathChar(", ", color, baseFontSize, shift)
                appendMathNodeInline(node.rows[1][0], color, baseFontSize, shift)
                appendMathChar(")", color, baseFontSize, shift)
            } else {
                appendMathChar(node.leftDelim.ifEmpty { "[" }, color, baseFontSize, shift)
                node.rows.forEachIndexed { rIdx, row ->
                    if (rIdx > 0) appendMathChar("; ", color, baseFontSize, shift)
                    row.forEachIndexed { cIdx, cell ->
                        if (cIdx > 0) appendMathChar(", ", color, baseFontSize, shift)
                        appendMathNodeInline(cell, color, baseFontSize, shift)
                    }
                }
                appendMathChar(node.rightDelim.ifEmpty { "]" }, color, baseFontSize, shift)
            }
        }
    }
}

private fun AnnotatedString.Builder.appendMathChar(
    ch: String,
    color: Color,
    fontSize: TextUnit,
    shift: BaselineShift
) {
    withStyle(
        SpanStyle(
            fontFamily = FontFamily.Serif,
            color = color,
            fontSize = fontSize,
            baselineShift = shift
        )
    ) {
        append(ch)
    }
}

private fun StringBuilder.appendMathNodePlain(node: MathNode) {
    when (node) {
        is MathNode.Row -> node.items.forEach { appendMathNodePlain(it) }
        is MathNode.Lines -> node.lines.forEachIndexed { idx, line ->
            if (idx > 0) append('\n')
            appendMathNodePlain(line)
        }
        is MathNode.Symbol -> {
            if (node.isOperator && node.text !in listOf("-", "−", "/")) {
                append(" ").append(node.text).append(" ")
            } else if (node.text == "−") {
                append(" − ")
            } else {
                append(node.text)
            }
        }
        is MathNode.TextRun -> append(node.text)
        is MathNode.Fraction -> {
            val wrapNum = isCompoundForSlash(node.num)
            val wrapDen = isCompoundForSlash(node.den)
            if (wrapNum) append('(')
            appendMathNodePlain(node.num)
            if (wrapNum) append(')')
            append('/')
            if (wrapDen) append('(')
            appendMathNodePlain(node.den)
            if (wrapDen) append(')')
        }
        is MathNode.Sqrt -> {
            if (node.index != null) {
                appendMathNodePlain(node.index)
            }
            append('√')
            val needsParen = !isSingleShortAtom(node.radicand)
            if (needsParen) append('(')
            appendMathNodePlain(node.radicand)
            if (needsParen) append(')')
        }
        is MathNode.SupSub -> {
            appendMathNodePlain(node.base)
            node.sub?.let {
                append('_')
                val txt = buildString { appendMathNodePlain(it) }
                if (txt.length > 1) append("($txt)") else append(txt)
            }
            node.sup?.let {
                val txt = buildString { appendMathNodePlain(it) }
                when (txt) {
                    "2" -> append('²')
                    "3" -> append('³')
                    else -> {
                        append('^')
                        if (txt.length > 1) append("($txt)") else append(txt)
                    }
                }
            }
        }
        is MathNode.BigOp -> {
            append(node.symbol)
            node.lower?.let {
                append('_')
                appendMathNodePlain(it)
            }
            node.upper?.let {
                append('^')
                appendMathNodePlain(it)
            }
            append(' ')
        }
        is MathNode.Accent -> {
            appendMathNodePlain(node.base)
        }
        is MathNode.Delimited -> {
            append(node.left)
            appendMathNodePlain(node.body)
            append(node.right)
        }
        is MathNode.Matrix -> {
            append(node.leftDelim)
            node.rows.forEachIndexed { r, row ->
                if (r > 0) append("; ")
                row.forEachIndexed { c, cell ->
                    if (c > 0) append(", ")
                    appendMathNodePlain(cell)
                }
            }
            append(node.rightDelim)
        }
    }
}

private fun isCompoundForSlash(node: MathNode): Boolean = when (node) {
    is MathNode.Row -> node.items.size > 1
    is MathNode.Fraction, is MathNode.Lines -> true
    else -> false
}

private fun isSingleShortAtom(node: MathNode): Boolean = when (node) {
    is MathNode.Symbol -> node.text.length <= 2
    else -> false
}

@Composable
fun MathBlockView(
    latex: String,
    modifier: Modifier = Modifier
) {
    val ast = remember(latex) { LatexParser.parse(latex) }
    val textColor = MaterialTheme.colorScheme.onSurface
    val accentColor = MaterialTheme.colorScheme.primary

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("math_block_view")
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                RenderMathNode(
                    node = ast,
                    fontSize = 18.sp,
                    textColor = textColor,
                    accentColor = accentColor
                )
            }
        }
    }
}

@Composable
private fun RenderMathNode(
    node: MathNode,
    fontSize: TextUnit,
    textColor: Color,
    accentColor: Color,
    depth: Int = 0
) {
    when (node) {
        is MathNode.Lines -> {
            Column(
                horizontalAlignment = Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                node.lines.forEach { line ->
                    RenderMathNode(line, fontSize, textColor, accentColor, depth)
                }
            }
        }

        is MathNode.Row -> {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                node.items.forEach { child ->
                    RenderMathNode(child, fontSize, textColor, accentColor, depth)
                }
            }
        }

        is MathNode.Symbol -> {
            val padded = if (node.isOperator && node.text !in listOf("-", "−", "/")) {
                " ${node.text} "
            } else if (node.text == "−") {
                " − "
            } else {
                node.text
            }
            if (padded.isNotEmpty()) {
                Text(
                    text = padded,
                    fontFamily = FontFamily.Serif,
                    fontStyle = if (node.italic) FontStyle.Italic else FontStyle.Normal,
                    fontWeight = if (node.bold) FontWeight.Bold else FontWeight.Normal,
                    fontSize = fontSize,
                    color = textColor
                )
            }
        }

        is MathNode.TextRun -> {
            Text(
                text = node.text,
                fontStyle = if (node.italic) FontStyle.Italic else FontStyle.Normal,
                fontWeight = if (node.bold) FontWeight.Bold else FontWeight.Normal,
                fontSize = (fontSize.value * 0.88f).sp,
                color = textColor
            )
        }

        is MathNode.Fraction -> {
            val childSize = (fontSize.value * if (depth == 0) 0.88f else 0.78f).coerceAtLeast(11f).sp
            Column(
                modifier = Modifier
                    .padding(horizontal = 3.dp)
                    .width(IntrinsicSize.Max),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    RenderMathNode(node.num, childSize, textColor, accentColor, depth + 1)
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.3.dp)
                        .background(textColor.copy(alpha = 0.85f))
                )
                Box(
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    RenderMathNode(node.den, childSize, textColor, accentColor, depth + 1)
                }
            }
        }

        is MathNode.Sqrt -> {
            val idxSize = (fontSize.value * 0.62f).coerceAtLeast(10f).sp
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 2.dp)
            ) {
                if (node.index != null) {
                    Box(modifier = Modifier.padding(bottom = 10.dp)) {
                        RenderMathNode(node.index, idxSize, textColor, accentColor, depth + 1)
                    }
                }
                Text(
                    text = "√",
                    fontFamily = FontFamily.Serif,
                    fontSize = (fontSize.value * 1.15f).sp,
                    color = accentColor
                )
                Column(modifier = Modifier.width(IntrinsicSize.Max)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.2.dp)
                            .background(textColor.copy(alpha = 0.85f))
                    )
                    Box(modifier = Modifier.padding(start = 3.dp, end = 4.dp, top = 3.dp)) {
                        RenderMathNode(node.radicand, fontSize, textColor, accentColor, depth + 1)
                    }
                }
            }
        }

        is MathNode.SupSub -> {
            val scriptSize = (fontSize.value * 0.70f).coerceAtLeast(10.5f).sp
            Row(verticalAlignment = Alignment.CenterVertically) {
                RenderMathNode(node.base, fontSize, textColor, accentColor, depth)
                Column(
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.Start
                ) {
                    if (node.sup != null) {
                        Box(modifier = Modifier.padding(bottom = if (node.sub == null) 8.dp else 1.dp)) {
                            RenderMathNode(node.sup, scriptSize, textColor, accentColor, depth + 1)
                        }
                    }
                    if (node.sub != null) {
                        Box(modifier = Modifier.padding(top = if (node.sup == null) 8.dp else 1.dp)) {
                            RenderMathNode(node.sub, scriptSize, textColor, accentColor, depth + 1)
                        }
                    }
                }
            }
        }

        is MathNode.BigOp -> {
            val limitSize = (fontSize.value * 0.68f).coerceAtLeast(10.5f).sp
            val isWordOp = node.symbol.firstOrNull()?.isLetter() == true
            val opSize = if (isWordOp) fontSize else (fontSize.value * 1.35f).sp
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 4.dp)
            ) {
                if (node.upper != null) {
                    RenderMathNode(node.upper, limitSize, textColor, accentColor, depth + 1)
                }
                Text(
                    text = node.symbol,
                    fontFamily = FontFamily.Serif,
                    fontSize = opSize,
                    color = accentColor
                )
                if (node.lower != null) {
                    RenderMathNode(node.lower, limitSize, textColor, accentColor, depth + 1)
                }
            }
        }

        is MathNode.Accent -> {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.width(IntrinsicSize.Max)
            ) {
                when (node.kind) {
                    AccentKind.VECTOR -> Text("→", fontSize = (fontSize.value * 0.65f).sp, color = textColor)
                    AccentKind.HAT -> Text("^", fontSize = (fontSize.value * 0.7f).sp, color = textColor)
                    AccentKind.TILDE -> Text("~", fontSize = (fontSize.value * 0.7f).sp, color = textColor)
                    AccentKind.DOT -> Text("·", fontSize = (fontSize.value * 0.8f).sp, color = textColor)
                    AccentKind.OVERLINE -> Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.2.dp)
                            .background(textColor)
                    )
                    AccentKind.UNDERLINE -> Unit
                }
                RenderMathNode(node.base, fontSize, textColor, accentColor, depth)
                if (node.kind == AccentKind.UNDERLINE) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.2.dp)
                            .background(textColor)
                    )
                }
            }
        }

        is MathNode.Delimited -> {
            val isTall = containsTallNode(node.body)
            if (isTall) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.height(IntrinsicSize.Min)
                ) {
                    if (node.left.isNotEmpty()) {
                        StretchDelimiter(node.left, isLeft = true, color = textColor)
                    }
                    Box(modifier = Modifier.padding(horizontal = 2.dp)) {
                        RenderMathNode(node.body, fontSize, textColor, accentColor, depth)
                    }
                    if (node.right.isNotEmpty()) {
                        StretchDelimiter(node.right, isLeft = false, color = textColor)
                    }
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (node.left.isNotEmpty()) {
                        Text(node.left, fontFamily = FontFamily.Serif, fontSize = fontSize, color = textColor)
                    }
                    RenderMathNode(node.body, fontSize, textColor, accentColor, depth)
                    if (node.right.isNotEmpty()) {
                        Text(node.right, fontFamily = FontFamily.Serif, fontSize = fontSize, color = textColor)
                    }
                }
            }
        }

        is MathNode.Matrix -> {
            val cellSize = (fontSize.value * 0.90f).coerceAtLeast(12f).sp
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .height(IntrinsicSize.Min)
                    .padding(horizontal = 3.dp)
            ) {
                if (node.leftDelim.isNotEmpty()) {
                    StretchDelimiter(node.leftDelim, isLeft = true, color = textColor)
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    node.rows.forEach { row ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            row.forEach { cell ->
                                Box(
                                    modifier = Modifier.widthIn(min = 16.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    RenderMathNode(cell, cellSize, textColor, accentColor, depth + 1)
                                }
                            }
                        }
                    }
                }
                if (node.rightDelim.isNotEmpty()) {
                    StretchDelimiter(node.rightDelim, isLeft = false, color = textColor)
                }
            }
        }
    }
}

private fun containsTallNode(node: MathNode): Boolean = when (node) {
    is MathNode.Fraction, is MathNode.Matrix, is MathNode.BigOp, is MathNode.Lines -> true
    is MathNode.Row -> node.items.any { containsTallNode(it) }
    is MathNode.Delimited -> containsTallNode(node.body)
    is MathNode.Sqrt -> containsTallNode(node.radicand)
    else -> false
}

@Composable
private fun StretchDelimiter(
    delim: String,
    isLeft: Boolean,
    color: Color
) {
    Canvas(
        modifier = Modifier
            .width(10.dp)
            .fillMaxHeight()
            .padding(vertical = 1.dp)
    ) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (delim) {
            "(" -> {
                val p = Path().apply {
                    moveTo(w * 0.85f, 0f)
                    quadraticTo(w * 0.1f, h * 0.5f, w * 0.85f, h)
                }
                drawPath(p, color = color, style = stroke)
            }
            ")" -> {
                val p = Path().apply {
                    moveTo(w * 0.15f, 0f)
                    quadraticTo(w * 0.9f, h * 0.5f, w * 0.15f, h)
                }
                drawPath(p, color = color, style = stroke)
            }
            "[" -> {
                val p = Path().apply {
                    moveTo(w * 0.85f, 0f)
                    lineTo(w * 0.25f, 0f)
                    lineTo(w * 0.25f, h)
                    lineTo(w * 0.85f, h)
                }
                drawPath(p, color = color, style = stroke)
            }
            "]" -> {
                val p = Path().apply {
                    moveTo(w * 0.15f, 0f)
                    lineTo(w * 0.75f, 0f)
                    lineTo(w * 0.75f, h)
                    lineTo(w * 0.15f, h)
                }
                drawPath(p, color = color, style = stroke)
            }
            "|" -> {
                drawLine(color, Offset(w * 0.5f, 0f), Offset(w * 0.5f, h), strokeWidth = 1.5.dp.toPx())
            }
            "‖" -> {
                drawLine(color, Offset(w * 0.35f, 0f), Offset(w * 0.35f, h), strokeWidth = 1.3.dp.toPx())
                drawLine(color, Offset(w * 0.65f, 0f), Offset(w * 0.65f, h), strokeWidth = 1.3.dp.toPx())
            }
            "{" -> {
                val p = Path().apply {
                    moveTo(w * 0.85f, 0f)
                    quadraticTo(w * 0.45f, 0f, w * 0.45f, h * 0.38f)
                    lineTo(w * 0.15f, h * 0.5f)
                    lineTo(w * 0.45f, h * 0.62f)
                    quadraticTo(w * 0.45f, h, w * 0.85f, h)
                }
                drawPath(p, color = color, style = stroke)
            }
            "}" -> {
                val p = Path().apply {
                    moveTo(w * 0.15f, 0f)
                    quadraticTo(w * 0.55f, 0f, w * 0.55f, h * 0.38f)
                    lineTo(w * 0.85f, h * 0.5f)
                    lineTo(w * 0.55f, h * 0.62f)
                    quadraticTo(w * 0.55f, h, w * 0.15f, h)
                }
                drawPath(p, color = color, style = stroke)
            }
            else -> {
                val x = if (isLeft) w * 0.65f else w * 0.35f
                drawLine(color, Offset(x, 0f), Offset(x, h), strokeWidth = 1.4.dp.toPx())
            }
        }
    }
}
