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

class MainActivity : ComponentActivity() {

    /** Routes the volume keys to the paged layout on screen. */
    internal val pageKeyRouter = EinkPageKeyRouter()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            CompositionLocalProvider(LocalEinkPageKeyRouter provides pageKeyRouter) {
                AppShell(appContainer)
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean =
        pageKeyRouter.onKeyDown(keyCode, event) || super.onKeyDown(keyCode, event)

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean =
        pageKeyRouter.onKeyUp(keyCode) || super.onKeyUp(keyCode, event)
}
