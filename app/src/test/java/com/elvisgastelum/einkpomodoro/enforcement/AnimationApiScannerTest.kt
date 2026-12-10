package com.elvisgastelum.einkpomodoro.enforcement

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AnimationApiScannerTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun rules(source: String): List<String> =
        AnimationApiScanner.scanText("Fixture.kt", source).map { it.rule }

    private fun assertFlagged(rule: String, source: String) {
        assertTrue("expected [$rule] for: $source but got ${rules(source)}", rule in rules(source))
    }

    private fun assertClean(source: String) {
        val violations = AnimationApiScanner.scanText("Fixture.kt", source)
        assertTrue("expected no violations for: $source but got $violations", violations.isEmpty())
    }

    @Test
    fun flagsAnimateFamily() {
        assertFlagged("animate*", "val m = Modifier.animateContentSize()")
        assertFlagged("animate*", "val a by animateFloatAsState(1f)")
        assertFlagged("animate*", "state.animateTo(1f)")
        assertFlagged("animate*", "animate(0f, 1f) { v, _ -> }")
        assertFlagged("animate*", "val c = animateColorAsState<Color>(Color.Black)")
    }

    @Test
    fun flagsAnimatedVisibility() = assertFlagged("AnimatedVisibility", "AnimatedVisibility(visible) { }")

    @Test
    fun flagsAnimatedContent() = assertFlagged("AnimatedContent", "AnimatedContent(targetState = s) { }")

    @Test
    fun flagsCrossfade() = assertFlagged("Crossfade", "Crossfade(targetState = s) { }")

    @Test
    fun flagsUpdateTransition() = assertFlagged("updateTransition", "val t = updateTransition(s)")

    @Test
    fun flagsRememberInfiniteTransition() =
        assertFlagged("rememberInfiniteTransition", "val t = rememberInfiniteTransition()")

    @Test
    fun flagsAnimatable() = assertFlagged("Animatable", "val a = Animatable(0f)")

    @Test
    fun flagsRememberRipple() =
        assertFlagged("rememberRipple", "indication = rememberRipple()")

    @Test
    fun flagsRippleCall() = assertFlagged("ripple()", "indication = ripple()")

    @Test
    fun flagsMaterialImports() {
        assertFlagged("material import", "import androidx.compose.material3.Text")
        assertFlagged("material import", "import androidx.compose.material.ripple.rememberRipple")
        assertFlagged("material import", "import com.google.android.material.button.MaterialButton")
    }

    @Test
    fun allowsMotionTokensAndNoIndication() {
        assertClean("val motionDurationMillis = 0")
        assertClean("val animationDurationMillis: Int = 0")
        assertClean("data class EinkMotion(val animationSpecMillis: Int = 0)")
        assertClean("object NoIndication : IndicationNodeFactory")
        assertClean("LocalIndication provides NoIndication")
        assertClean("val noRipple = NoIndication")
        assertClean("val isAnimating = false")
        assertClean("val animated = true")
        assertClean("import androidx.compose.foundation.Indication")
    }

    @Test
    fun ignoresComments() {
        assertClean("// animateFloatAsState is banned")
        assertClean("/* AnimatedVisibility */")
        assertClean("val x = 1 // ripple()")
    }

    @Test
    fun reportsCorrectLineAfterMultiLineBlockComment() {
        val source = "package a\n/*\n animateTo(1f)\n AnimatedVisibility\n*/\nval x = 1\nval a = Animatable(0f)\n"
        val violations = AnimationApiScanner.scanText("Fixture.kt", source)
        assertEquals(1, violations.size)
        assertEquals(7, violations.single().line)
        assertEquals("Animatable", violations.single().rule)
    }

    @Test
    fun flagsAnimatableWithTypeArguments() =
        assertFlagged("Animatable", "val c = Animatable<Color, AnimationVector4D>(Color.Black, converter)")

    @Test
    fun blockCommentMarkerInsideStringDoesNotHideLaterViolations() {
        val violations = AnimationApiScanner.scanText("Fixture.kt", "val t = \"image/*\"\nval a = Animatable(0f)")
        assertEquals(1, violations.size)
        assertEquals(2, violations.single().line)
        assertEquals("Animatable", violations.single().rule)
    }

    @Test
    fun lineCommentMarkerInsideStringDoesNotBlankRestOfLine() {
        val violations =
            AnimationApiScanner.scanText("Fixture.kt", "val u = \"http://x\"; val b = animateFloatAsState(1f)")
        assertEquals(1, violations.size)
        assertEquals(1, violations.single().line)
    }

    @Test
    fun rawStringWithBlockCommentMarkerDoesNotHideLaterViolations() {
        val source = "val r = \"\"\"\nimage/*\n\"\"\"\nval a = Animatable(0f)"
        val violations = AnimationApiScanner.scanText("Fixture.kt", source)
        assertEquals(1, violations.size)
        assertEquals(4, violations.single().line)
    }

    @Test
    fun commentAfterStringOnSameLineIsStillIgnored() {
        assertClean("val u = \"x\" // animateFloatAsState(1f)")
    }

    @Test
    fun scanTreeSkipsAllowlistedAndReportsOthers() {
        val pkg = "com/elvisgastelum/einkpomodoro"
        val content = "val a = Animatable(0f)\n"
        val refresh = File(tmp.root, "src/main/java/$pkg/ui/designsystem/refresh/Flash.kt")
        val bad = File(tmp.root, "src/main/java/$pkg/ui/designsystem/theme/Bad.kt")
        listOf(refresh, bad).forEach {
            it.parentFile.mkdirs()
            it.writeText(content)
        }

        val result = AnimationApiScanner.scanTree(tmp.root)

        assertEquals(1, result.filesScanned)
        assertEquals(1, result.violations.size)
        assertEquals("ui/designsystem/theme/Bad.kt", result.violations.single().path)
    }
}
