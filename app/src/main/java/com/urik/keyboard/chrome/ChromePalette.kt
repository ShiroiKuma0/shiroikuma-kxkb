package com.urik.keyboard.chrome

import android.app.Activity
import android.app.Application
import android.content.res.Resources
import android.content.res.loader.ResourcesLoader
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.annotation.RequiresApi
import com.google.android.material.color.KxkbColorLoaderBridge
import java.util.WeakHashMap

/**
 * The mixed way (白い熊, 2026-12-08): lays the colour roles over the role colour resources (`@color/kxr_…`),
 * so that upstream's layouts, its vector icons and the theme — which name those resources and never a value
 * — resolve to each role's present value. Upstream's XML is therefore not edited for colour, and a sync
 * brings no colour conflicts. The fork's own layouts carry no colour at all and are painted in code
 * ([KxkbViewInflater]).
 *
 * Applied to each ACTIVITY's resources before it is created — never to the application's, which the
 * keyboard service draws from: the keyboard has its own look. An activity built on older colours is
 * recreated when it comes back. Needs Android 11; below it the resources show each role's default and the
 * roles reach only what code paints.
 */
object ChromePalette : Application.ActivityLifecycleCallbacks {
    private const val TAG = "ChromePalette"

    private class Applied(val loader: ResourcesLoader, val generation: Int)

    private val applied = WeakHashMap<Resources, Applied>()
    private val builtAt = WeakHashMap<Activity, Int>()

    fun install(app: Application) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        app.registerActivityLifecycleCallbacks(this)
    }

    override fun onActivityPreCreated(activity: Activity, savedInstanceState: Bundle?) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) apply(activity)
        builtAt[activity] = ChromeColors.generation
    }

    override fun onActivityResumed(activity: Activity) {
        val at = builtAt[activity] ?: return
        if (at != ChromeColors.generation) {
            builtAt[activity] = ChromeColors.generation
            activity.recreate()
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    @Synchronized
    private fun apply(activity: Activity) {
        val resources = activity.resources
        val current = applied[resources]
        val generation = ChromeColors.generation
        if (current != null && current.generation == generation) return
        try {
            // With every role at its default the resources already say the same; nothing to lay over them.
            if (!ChromeColors.customised) {
                if (current != null) {
                    resources.removeLoaders(current.loader)
                    applied.remove(resources)
                }
                return
            }
            val loader = KxkbColorLoaderBridge.create(activity, ChromeColors.resourceColors()) ?: return
            if (current != null) resources.removeLoaders(current.loader)
            resources.addLoaders(loader)
            applied[resources] = Applied(loader, generation)
        } catch (e: Throwable) {
            Log.e(TAG, "could not lay the colour roles over the resources", e)
        }
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
    override fun onActivityStarted(activity: Activity) {}
    override fun onActivityPaused(activity: Activity) {}
    override fun onActivityStopped(activity: Activity) {}
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
    override fun onActivityDestroyed(activity: Activity) {}
}
