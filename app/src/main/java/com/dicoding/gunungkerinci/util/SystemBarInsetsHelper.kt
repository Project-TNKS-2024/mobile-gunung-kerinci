package com.dicoding.gunungkerinci.util

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.dicoding.gunungkerinci.MainActivity
import com.dicoding.gunungkerinci.Maps.PortraitCaptureActivity
import com.dicoding.gunungkerinci.SplashScreen.OnboardingActivity
import com.dicoding.gunungkerinci.SplashScreen.SplashScreeanActivity
import com.dicoding.gunungkerinci.ui.pelacakan_jejak.JejakHistoryActivity
import java.util.WeakHashMap

/**
 * Menerapkan padding system bars (status bar, display cutout, navigation bar, dan IME)
 * secara terpusat pada root view halaman XML agar header/tombol kembali tidak tertabrak
 * status bar atau lubang kamera di Android 15+ (edge-to-edge).
 *
 * Layar berbasis Compose dan layar fullscreen (splash, onboarding, kamera QR) dikecualikan
 * agar tidak terjadi double padding atau merusak tampilan penuh.
 */
class SystemBarInsetsHelper : Application.ActivityLifecycleCallbacks {

    private val appliedViews = WeakHashMap<View, Boolean>()

    override fun onActivityStarted(activity: Activity) {
        if (!shouldApplyInsets(activity)) return

        val contentView = activity.findViewById<ViewGroup>(android.R.id.content) ?: return
        val rootView = contentView.getChildAt(0) ?: return
        if (rootView is ComposeView || appliedViews[rootView] == true) return

        appliedViews[rootView] = true

        val initialLeft = rootView.paddingLeft
        val initialTop = rootView.paddingTop
        val initialRight = rootView.paddingRight
        val initialBottom = rootView.paddingBottom

        ViewCompat.setOnApplyWindowInsetsListener(rootView) { view, windowInsets ->
            val bars = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            val ime = windowInsets.getInsets(WindowInsetsCompat.Type.ime())
            view.setPadding(
                initialLeft + bars.left,
                initialTop + bars.top,
                initialRight + bars.right,
                initialBottom + maxOf(bars.bottom, ime.bottom)
            )
            windowInsets
        }

        if (rootView.isAttachedToWindow) {
            ViewCompat.requestApplyInsets(rootView)
        }
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityResumed(activity: Activity) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivityStopped(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit

    companion object {
        private const val APP_PACKAGE_PREFIX = "com.dicoding.gunungkerinci."

        private val EXCLUDED_ACTIVITIES: Set<Class<out Activity>> = setOf(
            MainActivity::class.java,
            JejakHistoryActivity::class.java,
            SplashScreeanActivity::class.java,
            OnboardingActivity::class.java,
            PortraitCaptureActivity::class.java
        )

        internal fun shouldApplyInsets(activity: Activity): Boolean {
            val clazz = activity.javaClass
            if (!clazz.name.startsWith(APP_PACKAGE_PREFIX)) return false
            return clazz !in EXCLUDED_ACTIVITIES
        }
    }
}
