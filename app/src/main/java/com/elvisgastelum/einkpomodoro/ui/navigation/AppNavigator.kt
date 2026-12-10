package com.elvisgastelum.einkpomodoro.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import com.elvisgastelum.einkpomodoro.data.settings.Settings

/**
 * State-based router over a back stack of [Routes]. It has no transitions: a route change
 * replaces the screen at once.
 *
 * @param initialBackStack the starting stack, bottom first; non-empty, every entry in [Routes.ALL].
 */
class AppNavigator(initialBackStack: List<String>) {

    private val stack = mutableStateListOf<String>()

    init {
        require(initialBackStack.isNotEmpty()) { "The back stack must not be empty" }
        require(initialBackStack.all { it in Routes.ALL }) { "Unknown route in $initialBackStack" }
        stack.addAll(initialBackStack)
    }

    /** The route on top of the stack. */
    val current: String get() = stack.last()

    /** A read-only copy of the stack, bottom first. */
    val backStack: List<String> get() = stack.toList()

    /** True when there is a route below [current]. */
    val canGoBack: Boolean get() = stack.size > 1

    /**
     * Goes to [route]. [Routes.TIMER] is home and resets the stack to just itself (this also drops
     * onboarding). A route already in the stack pops everything above it; otherwise it is pushed.
     */
    fun navigate(route: String) {
        require(route in Routes.ALL) { "Unknown route: $route" }
        if (route == Routes.TIMER) {
            stack.clear()
            stack.add(Routes.TIMER)
            return
        }
        val index = stack.indexOf(route)
        if (index >= 0) {
            while (stack.size > index + 1) stack.removeAt(stack.lastIndex)
        } else {
            stack.add(route)
        }
    }

    /** Pops the top route. Returns false, changing nothing, when already at the root. */
    fun back(): Boolean {
        if (!canGoBack) return false
        stack.removeAt(stack.lastIndex)
        return true
    }
}

/**
 * Remembers an [AppNavigator] across activity recreation. [startRoute] only applies the first
 * time; afterwards the saved stack wins.
 */
@Composable
fun rememberAppNavigator(startRoute: String): AppNavigator = rememberSaveable(
    saver = listSaver<AppNavigator, String>(
        save = { it.backStack },
        restore = { AppNavigator(it) },
    ),
) { AppNavigator(listOf(startRoute)) }

/** The first route for [settings]: the timer once onboarding is done, else onboarding. */
fun startRouteFor(settings: Settings): String =
    if (settings.onboardingDone) Routes.TIMER else Routes.ONBOARDING
