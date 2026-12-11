package com.elvisgastelum.einkpomodoro.enforcement

import org.junit.Assert.assertTrue
import org.junit.Test

class NoAnimationEnforcementTest {

    @Test
    fun mainSources_useNoAnimationApis() {
        val result = AnimationApiScanner.scanTree(AnimationApiScanner.mainSourceRoot())

        assertTrue("No source files were scanned; the scan would pass vacuously", result.filesScanned > 0)
        assertTrue(
            buildString {
                appendLine("Banned animation or scrolling APIs found in main sources:")
                result.violations.forEach {
                    appendLine("${it.path}:${it.line} [${it.rule}] ${it.text.trim()}")
                }
                append("Animations and scrolling are banned on e-ink, screens paginate instead; only ")
                append(AnimationApiScanner.ALLOWLIST.joinToString())
                append(" is allowlisted.")
            },
            result.violations.isEmpty(),
        )
    }
}
