package com.dicoding.gunungkerinci

import android.app.Application
import com.dicoding.gunungkerinci.util.SystemBarInsetsHelper

class GunungKerinciApp : Application() {
    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(SystemBarInsetsHelper())
    }
}
