package com.urik.keyboard.chrome.files

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.urik.keyboard.R

/**
 * The access to all files, asked for at every start by hand while it is missing (白い熊, 2026-12-31; the
 * black-yellow skill, “All files access is requested at the start”). After “Not now”, and back from Android's page
 * without the access, the app goes on and asks again at the next start.
 */
object FileAccess {
    private const val ASKING = "file_access_asking"

    /** The start of this process was looked at; the keyboard itself, in the same process, does not count. */
    internal var checked = false

    /** Android 11 is the first with this access; before it there is nothing to ask for. */
    internal var missing: () -> Boolean = { Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !SkFiles.allowed }

    /**
     * Whether a screen that is being made counts as a start: the [entry] of the app opened anew, any screen that
     * comes back from the recent apps after the process had ended, and one whose question was open at a fold.
     */
    internal fun isStart(entry: Boolean, restored: Boolean, asking: Boolean): Boolean = asking || if (restored) !checked else entry

    /** To be called in the onCreate of a screen, after super. */
    fun atStart(activity: AppCompatActivity, entry: Boolean, restored: Boolean) {
        val registry = activity.savedStateRegistry
        val asking = registry.consumeRestoredStateForKey(ASKING)?.getBoolean(ASKING) == true
        var dialog: AlertDialog? = null
        registry.registerSavedStateProvider(ASKING) { Bundle().apply { putBoolean(ASKING, dialog?.isShowing == true) } }
        if (!isStart(entry, restored, asking)) return
        checked = true
        if (!missing() || activity.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true) return
        dialog = AlertDialog.Builder(activity, R.style.Theme_Urik_Dialog)
            .setTitle(R.string.files_access_title)
            .setMessage(R.string.files_access_why)
            .setPositiveButton(R.string.files_access_grant) { _, _ -> openPage(activity) }
            .setNegativeButton(R.string.files_access_later, null)
            .show()
        activity.lifecycle.addObserver(object : DefaultLifecycleObserver {
            // Granted in the meantime, from Android's settings.
            override fun onResume(owner: LifecycleOwner) {
                if (!missing()) dialog.dismiss()
            }

            override fun onDestroy(owner: LifecycleOwner) = dialog.dismiss()
        })
    }

    /** Android's page for this very app; the list of all apps where that page is missing. */
    fun openPage(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        try {
            context.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + context.packageName)))
        } catch (_: Exception) {
            runCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
        }
    }
}
