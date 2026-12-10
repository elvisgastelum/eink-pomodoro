package com.elvisgastelum.einkpomodoro.di

import android.content.Context
import com.elvisgastelum.einkpomodoro.EinkPomodoroApp

/** The process-wide [AppContainer], reached from any context. */
val Context.appContainer: AppContainer
    get() = (applicationContext as EinkPomodoroApp).container
