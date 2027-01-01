package com.urik.keyboard.chrome.share

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.os.BundleCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.urik.keyboard.R
import com.urik.keyboard.chrome.files.FileDialog
import com.urik.keyboard.chrome.files.FileMode
import com.urik.keyboard.chrome.files.FileRequest
import com.urik.keyboard.chrome.files.SkFiles
import com.urik.keyboard.utils.KxkbToast
import java.util.WeakHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * What is open of the share dialog on one screen: the dialog, the editor of a pill, and what was asked of another app
 * or of the file dialog. A fold makes the screen anew; the next one opens it all again where it stood, and an answer
 * still on its way finds it, since both launchers are registered under fixed keys.
 */
internal class ShareSession private constructor(private val activity: ComponentActivity) : ShareEditor.Asks {
    private var send: Intent? = null
    private var dialog: ShareDialog? = null
    private var editor: ShareEditor? = null
    private var files: FileDialog? = null
    private var again: Bundle? = null

    /** The app whose places are on show, and whether the editor asked for them. */
    private var asked: String? = null
    private var askedByEditor = false

    private lateinit var destinations: ActivityResultLauncher<Intent>
    private lateinit var pictures: ActivityResultLauncher<Intent>

    private fun start() {
        val registry = activity.activityResultRegistry
        val contract = ActivityResultContracts.StartActivityForResult()
        destinations = registry.register("kxkb_share_destination", contract) { destination(it) }
        pictures = registry.register("kxkb_share_picture", contract) { r -> r.data?.data?.takeIf { r.resultCode == Activity.RESULT_OK }?.let { picture(it) } }
        again = activity.savedStateRegistry.consumeRestoredStateForKey(STATE)?.takeIf { it.containsKey(SEND) }
        activity.savedStateRegistry.registerSavedStateProvider(STATE) { again ?: state() }
        activity.lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                again?.let { restore(it) }
                again = null
            }

            override fun onDestroy(owner: LifecycleOwner) {
                files?.dismiss()
                editor?.dismiss()
                dialog?.dismiss()
                sessions.remove(activity)
            }
        })
    }

    private fun state() = Bundle().apply {
        val s = send ?: return@apply
        putParcelable(SEND, s)
        putString(ASKED, asked)
        putBoolean(ASKED_BY_EDITOR, askedByEditor)
        editor?.let { putBundle(EDITOR, it.state()) }
        files?.let { putBundle(FILES, it.present().toBundle()) }
    }

    // At once, not in the background: an answer may come right after the start, and needs the editor.
    private fun restore(b: Bundle) {
        val s = BundleCompat.getParcelable(b, SEND, Intent::class.java) ?: return
        send = s
        asked = b.getString(ASKED)
        askedByEditor = b.getBoolean(ASKED_BY_EDITOR)
        val targets = ShareDialog.targets(activity, s)
        open(s, targets)
        b.getBundle(EDITOR)?.let { e ->
            val link = ShareEditor.linkOf(e)
            val target = if (link != null) linkTarget(link) else targets.firstOrNull { it.key == e.getString(ShareEditor.KEY) }
            if (target != null) editor = ShareEditor(activity, target, e.getBoolean(ShareEditor.NEW), e.getBoolean(ShareEditor.NOTED), this, e)
        }
        b.getBundle(FILES)?.let { openFiles(FileRequest.of(it)) }
    }

    fun show(s: Intent) {
        activity.lifecycleScope.launch {
            // Names and icons of some thirty apps are read from their packages: not on the drawing thread.
            val targets = withContext(Dispatchers.IO) { ShareDialog.targets(activity, s) }
            if (!activity.isFinishing && !activity.isDestroyed) open(s, targets)
        }
    }

    private fun open(s: Intent, targets: List<ShareDialog.Target>) {
        val before = dialog
        dialog = null
        before?.dismiss()
        send = s
        dialog = ShareDialog(activity, s, targets).apply {
            closed = {
                if (dialog === this) {
                    dialog = null
                    send = null
                }
            }
            show()
        }
    }

    /** The list anew, after something was changed. */
    fun refresh() {
        send?.let { show(it) }
    }

    private fun linkTarget(link: ShareTargets.Link) =
        ShareDialog.Target(null, link, link.name, runCatching { activity.packageManager.getApplicationIcon(link.app) }.getOrNull())

    fun edit(t: ShareDialog.Target) {
        editor = ShareEditor(activity, t, isNew = false, isProtected = false, this)
    }

    // ---- a destination in another app ----------------------------------------------------------------------

    /** Asks [app] for one of its places; the present one goes along, so that it can be marked. */
    fun pick(app: String, present: ShareTargets.Link? = null) {
        asked = app
        askedByEditor = present != null
        val intent = Intent(ShareTargets.ACTION_PICK).setPackage(app)
        present?.let { intent.putExtra(ShareTargets.EXTRA_DESTINATION, it.destination) }
        try {
            destinations.launch(intent)
        } catch (_: ActivityNotFoundException) {
            KxkbToast.show(activity, R.string.share_app_gone)
        } catch (_: SecurityException) {
            KxkbToast.show(activity, R.string.share_app_gone)
        }
    }

    private fun destination(result: ActivityResult) {
        val app = asked ?: return
        asked = null
        val data = result.data
        val destination = data?.getStringExtra(ShareTargets.EXTRA_DESTINATION)
        if (result.resultCode != Activity.RESULT_OK || destination.isNullOrEmpty()) return
        val name = data.getStringExtra(ShareTargets.EXTRA_LABEL)?.takeIf { it.isNotBlank() } ?: activity.getString(R.string.share_unnamed)
        val link = ShareTargets.Link(app, destination, name, SharePicture.ofAnswer(data.getByteArrayExtra(ShareTargets.EXTRA_ICON)))
        val isProtected = data.getBooleanExtra(ShareTargets.EXTRA_PROTECTED, false)
        when {
            askedByEditor -> editor?.takeDestination(link, isProtected)
            ShareTargets.links(activity).any { it.key == link.key } -> KxkbToast.show(activity, R.string.share_link_exists)
            // Its name and picture are kept only once that was agreed to.
            isProtected -> editor = ShareEditor(activity, linkTarget(link), isNew = true, isProtected = true, this)
            ShareTargets.saveLink(activity, null, link, null) -> refresh()
        }
    }

    // ---- what the editor asks for --------------------------------------------------------------------------

    override fun destination(link: ShareTargets.Link) = pick(link.app, link)

    override fun picture() {
        if (SkFiles.allowed) {
            openFiles(FileRequest(FileMode.OPEN, activity.getString(R.string.share_picture_for), endings = PICTURES))
        } else {
            try {
                pictures.launch(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"))
            } catch (_: ActivityNotFoundException) {
                KxkbToast.show(activity, R.string.share_failed)
            }
        }
    }

    private fun openFiles(request: FileRequest) {
        val d = FileDialog(activity, request) { picture(Uri.fromFile(it.first())) }
        files = d
        d.onClosed = { if (files === d) files = null }
        d.show()
    }

    private fun picture(uri: Uri) {
        activity.lifecycleScope.launch {
            val taken = withContext(Dispatchers.IO) { SharePicture.ofFile(activity, uri) }
            if (taken == null) KxkbToast.show(activity, R.string.share_picture_unreadable) else editor?.takePicture(taken)
        }
    }

    override fun saved() = refresh()

    override fun closed() {
        editor = null
    }

    companion object {
        private const val STATE = "kxkb_share"
        private const val SEND = "send"
        private const val ASKED = "asked"
        private const val ASKED_BY_EDITOR = "askedByEditor"
        private const val EDITOR = "editor"
        private const val FILES = "files"
        private val PICTURES = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "avif")
        private val sessions = WeakHashMap<ComponentActivity, ShareSession>()

        fun of(activity: ComponentActivity): ShareSession =
            sessions[activity] ?: ShareSession(activity).also { sessions[activity] = it; it.start() }
    }
}
