package com.elvisgastelum.einkpomodoro

import android.content.Context
import android.content.res.Resources
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WindowTransitionsThemeTest {

    private fun applicationTheme(): Resources.Theme {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val themeRes = context.packageManager
            .getApplicationInfo(context.packageName, 0)
            .theme
        assertNotEquals(0, themeRes)
        return context.resources.newTheme().apply { applyStyle(themeRes, true) }
    }

    private fun Resources.Theme.resourceId(attr: Int): Int {
        val array = obtainStyledAttributes(intArrayOf(attr))
        try {
            return array.getResourceId(0, 0)
        } finally {
            array.recycle()
        }
    }

    private fun Resources.Theme.boolean(attr: Int, default: Boolean): Boolean {
        val array = obtainStyledAttributes(intArrayOf(attr))
        try {
            return array.getBoolean(0, default)
        } finally {
            array.recycle()
        }
    }

    @Test
    fun applicationThemeHasNoWindowAnimationStyle() {
        assertEquals(0, applicationTheme().resourceId(android.R.attr.windowAnimationStyle))
    }

    @Test
    fun applicationThemeDisablesActivityTransitions() {
        assertFalse(applicationTheme().boolean(android.R.attr.windowActivityTransitions, true))
    }

    @Test
    fun applicationThemeDisablesContentTransitions() {
        assertFalse(applicationTheme().boolean(android.R.attr.windowContentTransitions, true))
    }

    @Test
    fun applicationThemeStaysLight() {
        assertTrue(applicationTheme().boolean(android.R.attr.isLightTheme, false))
    }

    @Test
    fun applicationThemeStaysWithoutActionBar() {
        val theme = applicationTheme()
        assertFalse(theme.boolean(android.R.attr.windowActionBar, true))
        assertTrue(theme.boolean(android.R.attr.windowNoTitle, false))
    }
}
