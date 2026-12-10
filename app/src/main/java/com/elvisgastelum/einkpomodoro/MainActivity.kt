package com.elvisgastelum.einkpomodoro

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.elvisgastelum.einkpomodoro.di.appContainer
import com.elvisgastelum.einkpomodoro.ui.navigation.AppShell

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { AppShell(appContainer) }
    }
}
