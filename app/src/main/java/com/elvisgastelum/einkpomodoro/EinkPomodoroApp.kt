package com.elvisgastelum.einkpomodoro

import android.app.Application
import com.elvisgastelum.einkpomodoro.di.AppContainer

class EinkPomodoroApp : Application() {

    /** The manual dependency container, created in [onCreate]. */
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
