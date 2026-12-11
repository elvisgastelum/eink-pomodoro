package com.elvisgastelum.einkpomodoro

import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import com.elvisgastelum.einkpomodoro.di.appContainer
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkPageKeyRouter
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.LocalEinkPageKeyRouter
import com.elvisgastelum.einkpomodoro.ui.navigation.AppShell
import com.elvisgastelum.einkpomodoro.ui.navigation.LocalScreensPanelKeyRouter
import com.elvisgastelum.einkpomodoro.ui.navigation.ScreensPanelKeyRouter

class MainActivity : ComponentActivity() {

    /** Routes the volume keys to the paged layout on screen. */
    internal val pageKeyRouter = EinkPageKeyRouter()

    /** Routes Ctrl+G and the Menu key to the screens panel, with or without keyboard focus. */
    internal val screensPanelKeyRouter = ScreensPanelKeyRouter()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            CompositionLocalProvider(
                LocalEinkPageKeyRouter provides pageKeyRouter,
                LocalScreensPanelKeyRouter provides screensPanelKeyRouter,
            ) {
                AppShell(appContainer)
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean =
        pageKeyRouter.onKeyDown(keyCode, event) ||
            screensPanelKeyRouter.onKeyDown(keyCode, event) ||
            super.onKeyDown(keyCode, event)

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean =
        pageKeyRouter.onKeyUp(keyCode) ||
            screensPanelKeyRouter.onKeyUp(keyCode, event) ||
            super.onKeyUp(keyCode, event)
}
