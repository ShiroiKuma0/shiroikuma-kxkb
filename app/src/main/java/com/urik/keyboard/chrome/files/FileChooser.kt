package com.urik.keyboard.chrome.files

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.MimeTypeMap
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import java.io.File

/**
 * The way every page of the app reaches a file or a directory: the app's own [FileDialog] where the access to all
 * files is given, Android's picker for a file where it is not, so that saving and opening never fail for it.
 * Directories are always worked on by their path, so a page asks for the access before it asks for one.
 *
 * Made with the fragment, as a result launcher is: a dialog that was open when the screen was folded or turned
 * opens again where it stood, and its answer still finds [onPicked]. That gets “file://…” from the dialog and
 * “content://…” from the picker ([pathOf] tells them apart), with the request's extra.
 */
class FileChooser(private val fragment: Fragment, key: String, private val onPicked: (Uri, String?) -> Unit) {
    private var dialog: FileDialog? = null
    private var again: FileRequest? = null
    private var extra: String? = null

    private val picker = fragment.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data
        if (result.resultCode == Activity.RESULT_OK && uri != null) onPicked(uri, extra)
    }

    init {
        fragment.lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onCreate(owner: LifecycleOwner) {
                val registry = fragment.savedStateRegistry
                registry.consumeRestoredStateForKey(key)?.let { b ->
                    again = b.getBundle(OPEN)?.let { FileRequest.of(it) }
                    extra = b.getString(EXTRA)
                }
                registry.registerSavedStateProvider(key) {
                    Bundle().apply {
                        (dialog?.present() ?: again)?.let { putBundle(OPEN, it.toBundle()) }
                        putString(EXTRA, extra)
                    }
                }
            }

            override fun onStart(owner: LifecycleOwner) {
                again?.let { open(it) }
                again = null
            }

            override fun onDestroy(owner: LifecycleOwner) {
                dialog?.dismiss()
                dialog = null
            }
        })
    }

    fun open(request: FileRequest) {
        if (dialog != null) return
        if (!SkFiles.allowed) {
            extra = request.extra
            picker.launch(intent(request))
            return
        }
        val d = FileDialog(fragment.requireContext(), request) { files -> onPicked(Uri.fromFile(files.first()), request.extra) }
        dialog = d
        d.onClosed = { if (dialog === d) dialog = null }
        d.show()
    }

    private fun intent(request: FileRequest): Intent = when (request.mode) {
        FileMode.SAVE -> Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType(MimeTypeMap.getSingleton().getMimeTypeFromExtension(SkFiles.ending(request.name)) ?: "*/*")
            .putExtra(Intent.EXTRA_TITLE, request.name)
        FileMode.OPEN -> Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").apply {
            val types = request.endings.map { MimeTypeMap.getSingleton().getMimeTypeFromExtension(it) }
            // An ending Android has no kind for (a font) would hide the very files that are looked for.
            if (types.isNotEmpty() && null !in types) putExtra(Intent.EXTRA_MIME_TYPES, types.filterNotNull().distinct().toTypedArray())
        }
        FileMode.DIRECTORY -> Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
    }

    companion object {
        private const val OPEN = "open"
        private const val EXTRA = "extra"

        /** The file or directory behind an answer of the app's own dialog; null for one of Android's picker. */
        fun pathOf(uri: Uri): File? = if (uri.scheme == "file") uri.path?.let { File(it) } else null
    }
}
