package com.elvisgastelum.einkpomodoro.enforcement

import java.io.File

/**
 * Source scanner that flags animation, ripple and Material APIs, plus animated pager and scroll
 * calls, fling/snap behaviors and scrolling containers (`verticalScroll`, `horizontalScroll`, lazy
 * lists and grids), which are banned on e-ink: screens paginate instead of scrolling.
 */
internal object AnimationApiScanner {

    /** Paths relative to the app package root (`com/elvisgastelum/einkpomodoro/`) that are skipped. */
    val ALLOWLIST = listOf("ui/designsystem/refresh/")

    private const val PACKAGE_ROOT = "com/elvisgastelum/einkpomodoro/"

    data class Violation(val path: String, val line: Int, val rule: String, val text: String)

    data class ScanResult(val filesScanned: Int, val violations: List<Violation>)

    private val RULES: List<Pair<String, Regex>> = listOf(
        "animate*" to Regex("""\banimate(?:[A-Z]\w*)?\s*[(<{]"""),
        "AnimatedVisibility" to Regex("""\bAnimatedVisibility\b"""),
        "AnimatedContent" to Regex("""\bAnimatedContent\b"""),
        "Crossfade" to Regex("""\bCrossfade\b"""),
        "updateTransition" to Regex("""\bupdateTransition\b"""),
        "rememberInfiniteTransition" to Regex("""\brememberInfiniteTransition\b"""),
        "Animatable" to Regex("""\bAnimatable\s*(?:<[^>]*>)?\s*\("""),
        "rememberRipple" to Regex("""\brememberRipple\b"""),
        "ripple()" to Regex("""\bripple\s*\("""),
        "material import" to Regex(
            """^\s*import\s+(?:androidx\.compose\.material3?|com\.google\.android\.material)(?:\.|\s|$)""",
        ),
        "animateScrollToPage" to Regex("""\banimateScrollToPage\b"""),
        "animateScrollToItem" to Regex("""\banimateScrollToItem\b"""),
        "animateScrollTo" to Regex("""\banimateScrollTo\b"""),
        "animateScrollBy" to Regex("""\banimateScrollBy\b"""),
        "Pager" to Regex("""\b(?:HorizontalPager|VerticalPager)\b"""),
        "PagerDefaults.flingBehavior" to Regex("""\bPagerDefaults\s*\.\s*flingBehavior\b"""),
        "ScrollableDefaults.flingBehavior" to Regex("""\bScrollableDefaults\s*\.\s*flingBehavior\b"""),
        "snap fling" to Regex("""\b(?:rememberSnapFlingBehavior|snapFlingBehavior|SnapFlingBehavior)\b"""),
        "decay animation spec" to Regex("""\b(?:rememberSplineBasedDecay|splineBasedDecay|exponentialDecay)\b"""),
        "verticalScroll" to Regex("""\bverticalScroll\s*\("""),
        "horizontalScroll" to Regex("""\bhorizontalScroll\s*\("""),
        "Lazy list or grid" to Regex("""\bLazy\w*(?:Column|Row|Grid)\b"""),
    )

    fun scanText(path: String, source: String): List<Violation> {
        val lines = blankComments(source).split('\n')
        val originalLines = source.split('\n')
        val violations = mutableListOf<Violation>()
        lines.forEachIndexed { index, line ->
            RULES.forEach { (rule, regex) ->
                if (regex.containsMatchIn(line)) {
                    violations += Violation(path, index + 1, rule, originalLines[index])
                }
            }
        }
        return violations
    }

    fun scanTree(root: File): ScanResult {
        var scanned = 0
        val violations = mutableListOf<Violation>()
        root.walkTopDown()
            .filter { it.isFile && (it.extension == "kt" || it.extension == "java") }
            .sortedBy { it.path }
            .forEach { file ->
                val relative = file.relativeTo(root).path.replace(File.separatorChar, '/')
                val packageRelative = if (relative.contains(PACKAGE_ROOT)) {
                    relative.substringAfter(PACKAGE_ROOT)
                } else {
                    relative
                }
                if (ALLOWLIST.any { packageRelative.startsWith(it) }) return@forEach
                scanned++
                violations += scanText(packageRelative, file.readText())
            }
        return ScanResult(scanned, violations)
    }

    fun mainSourceRoot(): File =
        listOf(File("src/main"), File("app/src/main")).firstOrNull { it.isDirectory }
            ?: throw IllegalStateException(
                "Could not find the main source root: neither src/main nor app/src/main exists " +
                    "relative to ${File(".").absoluteFile.normalize()}",
            )

    /** Replaces comment characters with spaces, keeping newlines so line numbers stay correct. */
    private fun blankComments(source: String): String {
        val out = StringBuilder(source.length)
        var i = 0
        val n = source.length
        while (i < n) {
            val c = source[i]
            if (c == '/' && i + 1 < n && source[i + 1] == '/') {
                while (i < n && source[i] != '\n') {
                    out.append(' ')
                    i++
                }
            } else if (c == '/' && i + 1 < n && source[i + 1] == '*') {
                out.append("  ")
                i += 2
                while (i < n && !(source[i] == '*' && i + 1 < n && source[i + 1] == '/')) {
                    out.append(if (source[i] == '\n') '\n' else ' ')
                    i++
                }
                if (i < n) {
                    out.append("  ")
                    i += 2
                }
            } else if (source.startsWith("\"\"\"", i)) {
                out.append("\"\"\"")
                i += 3
                while (i < n && !source.startsWith("\"\"\"", i)) {
                    out.append(source[i])
                    i++
                }
                if (i < n) {
                    out.append("\"\"\"")
                    i += 3
                }
            } else if (c == '"' || c == '\'') {
                i = copyQuoted(source, i, out)
            } else {
                out.append(c)
                i++
            }
        }
        return out.toString()
    }

    /** Copies a regular string or char literal starting at [start] unchanged; returns the next index. */
    private fun copyQuoted(source: String, start: Int, out: StringBuilder): Int {
        val quote = source[start]
        out.append(quote)
        var i = start + 1
        val n = source.length
        while (i < n) {
            val c = source[i]
            if (c == '\\' && i + 1 < n) {
                out.append(c).append(source[i + 1])
                i += 2
            } else if (c == quote) {
                out.append(c)
                return i + 1
            } else if (c == '\n') {
                return i
            } else {
                out.append(c)
                i++
            }
        }
        return i
    }
}
