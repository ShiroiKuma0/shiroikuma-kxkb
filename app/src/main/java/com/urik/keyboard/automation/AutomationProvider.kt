package com.urik.keyboard.automation

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import com.urik.keyboard.data.VoiceCaptureStore
import com.urik.keyboard.data.VoiceHandoffOutbox
import com.urik.keyboard.service.BackupManager
import com.urik.keyboard.service.BackupPart
import com.urik.keyboard.service.voice.VoiceMemo
import com.urik.keyboard.service.voice.VoiceMemoTranscriber
import dagger.hilt.android.EntryPointAccessors
import com.urik.keyboard.utils.isUserUnlocked
import org.json.JSONArray
import org.json.JSONObject

/**
 * The data door: export this keyboard's own state, and put it back, for a caller we can identify.
 *
 * ## Why a provider and not the broadcast receiver next to it
 *
 * Two reasons, and the first is the whole point of contract v2.
 *
 * **A broadcast cannot tell you who sent it.** v1's answer to that was a shared secret, which cannot survive
 * the wipe this feature exists to recover from. A provider gets the caller's identity from the framework for
 * free — see [AutomationCallers] for what is actually checked, and why a `shiroikuma.*` prefix test would have
 * been strictly *weaker* than the token it replaces.
 *
 * **A list needs a synchronous answer.** 応用管理 draws a row per installed app before any export exists; a
 * broadcast round trip per app to fill a list is the wrong shape entirely.
 *
 * ## What does NOT happen here
 *
 * The payload. [call] validates, starts a foreground service and returns — tens of megabytes over minutes
 * inside a binder call would block the caller, report no progress, refuse cancellation and die silently if
 * this process were killed. The bytes go through a descriptor the caller opened, and the terminal answer comes
 * back on the broadcast the family already proved on EMUI.
 *
 * ## Why a descriptor and not a path
 *
 * A backup is not a stable directory while it is being assembled: 応用管理 writes into a temporary path and
 * renames on commit, and it encrypts and checksums **per file it knows about**. A file this app dropped into
 * that directory itself would be renamed out from under it, would sit in plaintext inside an otherwise
 * encrypted backup, and would be unverified rather than verified-and-failing. A descriptor is also a
 * capability that **expires when it is closed**.
 *
 * It also means the automation path no longer needs `MANAGE_EXTERNAL_STORAGE` — that permission was only ever
 * required because v1 handed apps an absolute path. (This app still declares it for the §1 receiver's `path`
 * extra and its own Export/import page.)
 *
 * ## One thing specific to a keyboard
 *
 * **Before first unlock every store a backup touches is locked** — DataStore, Room and `filesDir` are all
 * credential-protected. This app's IME is `directBootAware` and therefore *runs* on the lock screen, so unlike
 * most sister apps its process may genuinely be alive when a call arrives. This provider is not
 * `directBootAware`, so the system should not publish it that early — but the guard is stated rather than
 * assumed, because the alternative is a crash inside a binder call.
 */
class AutomationProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    /**
     * Every method answers a [Bundle] with [KEY_RESULT] — `OK…` or `ERROR:…`, the same vocabulary the broadcast
     * contract uses, so a caller has one grammar to parse rather than two.
     *
     * A refusal is **returned, never thrown**: an exception across a binder reaches the caller as a
     * `RuntimeException` carrying our stack trace, which tells 白い熊 nothing and tells a misbehaving caller
     * rather more than it should.
     */
    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val ctx = context?.applicationContext ?: return fail("ERROR:not ready")

        // WHO, before WHAT. A caller we cannot identify gets the same answer whatever it asked for.
        val voice = method in VOICE_METHODS
        when (val verdict = AutomationCallers.verify(ctx, callingPackage, voiceMethod = voice)) {
            is AutomationCallers.Verdict.Refused -> return fail(verdict.why)
            AutomationCallers.Verdict.Allowed -> Unit
        }
        // Then this app's own switches — a token is ignored unless this app asks for one.
        AutomationAuth.refuse(ctx, extras?.getString(KEY_TOKEN))?.let { return fail(it) }

        // Cancel is answerable while locked; everything else reads or writes credential-protected stores.
        if (method != METHOD_CANCEL && !ctx.isUserUnlocked) {
            // The walk-capture offer has the contract's own shorter word for it, which tells 自由作業盤 to keep
            // its clips and offer them again rather than to treat the refusal as permanent.
            val why = when {
                voice -> "ERR:locked"
                method == METHOD_VOICE_CAPTURE_OFFER -> "ERROR:locked"
                else -> "ERROR:device locked (before first unlock)"
            }
            return fail(why)
        }

        return when (method) {
            METHOD_DESCRIBE -> ok(describe(ctx))
            METHOD_EXPORT -> start(ctx, extras, importing = false)
            METHOD_IMPORT -> start(ctx, extras, importing = true)
            METHOD_CANCEL -> {
                AutomationJobs.cancel(extras?.getString(KEY_JOB_ID))
                ok("OK:cancelled")
            }
            METHOD_VOICE_CAPTURE_OFFER -> voiceCaptureOffer(ctx, extras)
            METHOD_GENGOSHIMA_PULL -> gengoshimaPull(ctx, extras)
            METHOD_GENGOSHIMA_ACK -> gengoshimaAck(ctx, extras)
            METHOD_VOICE_TRANSCRIBE, METHOD_VOICE_STATUS, METHOD_VOICE_CORRECT, METHOD_VOICE_ACCEPT,
            METHOD_VOICE_FORGET ->
                runCatching { voiceMemo(ctx, method, extras) }
                    .getOrElse { fail("ERR:${it.javaClass.simpleName}") }
            else -> fail("ERROR:unknown method: $method")
        }
    }

    /**
     * What this app would export, answered without exporting anything.
     *
     * Returned from the call rather than written into the archive, deliberately: 応用管理 must draw a row
     * before an export exists, and at restore must judge compatibility **before** streaming megabytes into an
     * app that would reject them — which it cannot do if the header is buried inside an encrypted archive.
     *
     * `contains` is rendered verbatim to 白い熊, so the part labels say plainly what each part holds — a
     * keyboard's backup includes the words it has learned from what was typed on it, and a line reading only
     * "Learned words" would not have said so.
     */
    private fun describe(ctx: Context): String {
        val info = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0) }.getOrNull()
        val parts = BackupPart.entries.filter { it.defaultSelected }
        val header = JSONObject()
            .put("app_id", ctx.packageName)
            .put("version_code", @Suppress("DEPRECATION") (info?.versionCode ?: 0))
            .put("version_name", info?.versionName.orEmpty())
            .put("format", FORMAT)
            .put("min_format_readable", MIN_FORMAT_READABLE)
            // This keyboard imports into stores it creates on demand and merges per row, so it does not need
            // to have been launched once before a restore lands.
            .put("requires_launch_first", false)
            .put("contains", JSONArray(parts.map { ctx.getString(it.labelRes) }))
        // The walk-capture budget, so 自由作業盤 can see how much audio this phone will still take instead of
        // discovering the ceiling as an `ERROR:budget` after a walk it cannot hand over.
        val capture = VoiceCaptureStore(ctx)
        if (capture.usable) {
            header
                .put("capture_budget_bytes", capture.budgetBytes())
                .put("capture_used_bytes", capture.usedBytes())
        }
        return "OK:$header"
    }

    /**
     * The clips of a walk (contract §1): up to [VoiceCaptureOffer.MAX_ITEMS] of them, each as a
     * `ParcelFileDescriptor` named by its item's `fd` field, copied into the capture inbox HERE, inside the
     * call, because the answer `OK:<uuid>` is the other side's permission to delete its only copy.
     *
     * Unlike [start] the descriptors are not duplicated: nothing outlives this method, so each is wrapped
     * once and closed on the way out — a descriptor we still held would be a file 自由作業盤 could not delete.
     */
    private fun voiceCaptureOffer(ctx: Context, extras: Bundle?): Bundle {
        val streams = mutableListOf<java.io.InputStream>()
        return try {
            val answer = VoiceCaptureOffer(VoiceCaptureStore(ctx)).apply(extras?.getString(KEY_ITEMS)) { key ->
                @Suppress("DEPRECATION")
                val descriptor = extras?.getParcelable<ParcelFileDescriptor>(key)
                descriptor?.let { ParcelFileDescriptor.AutoCloseInputStream(it).also(streams::add) }
            }
            Bundle().apply {
                putString(KEY_RESULT, answer.result)
                answer.rejected?.let { putString(KEY_REJECTED, it) }
            }
        } catch (e: Exception) {
            fail("ERROR:${e.javaClass.simpleName}")
        } finally {
            for (stream in streams) runCatching { stream.close() }
        }
    }

    /**
     * Hand the descriptor to a foreground service and get out of the way.
     *
     * The descriptor is **duplicated** before it leaves this method. The one in [extras] belongs to the binder
     * transaction and is closed when `call()` returns; a service reading it afterwards would find it shut.
     * That is a bug you only see under load, so it is not left to the service to remember.
     *
     * A refused service start (Android 12+ restricts starting a foreground service from a binder call, which
     * is a background start) is answered as an `ERROR:` like any other refusal rather than thrown across the
     * binder — and the descriptor is released rather than stranded in a map nothing will ever read, because a
     * descriptor we still hold is a file the caller cannot close, checksum or encrypt.
     * [AutomationDataService.start] closes it itself on that path, so there is deliberately no `dup.close()`
     * here: closing it twice would be a different bug in place of the leak.
     */
    private fun start(ctx: Context, extras: Bundle?, importing: Boolean): Bundle {
        @Suppress("DEPRECATION")
        val fd = extras?.getParcelable<ParcelFileDescriptor>(KEY_FD) ?: return fail("ERROR:no descriptor")
        val dup = runCatching { fd.dup() }.getOrNull() ?: return fail("ERROR:descriptor unusable")
        val jobId = AutomationJobs.begin()
        AutomationDataService.start(ctx, jobId, dup, importing, extras)?.let { why ->
            AutomationJobs.finish(jobId)
            return fail(why)
        }
        return ok("OK:$jobId")
    }

    /**
     * The hand-over queue read from the outside (contract §2's fallback): the reviewed sentences waiting for
     * 言語島, as the same `items` array the push would have sent. Reading changes nothing — a sentence leaves
     * the queue only when [METHOD_GENGOSHIMA_ACK] says it is stored on the other side.
     */
    private fun gengoshimaPull(ctx: Context, extras: Bundle?): Bundle {
        val limit = extras?.getInt(KEY_LIMIT, GengoshimaHandoff.MAX_ITEMS) ?: GengoshimaHandoff.MAX_ITEMS
        val items = GengoshimaHandoff(VoiceHandoffOutbox(ctx)).pullItems(limit)
        val count = runCatching { org.json.JSONArray(items).length() }.getOrDefault(0)
        return Bundle().apply {
            putString(KEY_RESULT, "OK:$count")
            putString(KEY_ITEMS, items)
        }
    }

    /** 自由作業盤 stored these uuids: they leave the queue, and the answer names the ones that actually did. */
    private fun gengoshimaAck(ctx: Context, extras: Bundle?): Bundle =
        ok(GengoshimaHandoff(VoiceHandoffOutbox(ctx)).ack(extras?.getString(KEY_ITEMS)))

    /**
     * The four methods of the transcription contract (`sister-app-contract-kxkb-voice-transcribe.md`, kept
     * by 自由作業盤). Their refusals are `ERR:<reason>`, as that contract writes them — the older methods of
     * this door keep `ERROR:…`; a caller treats every result that does not begin with `OK` as an error.
     */
    private fun voiceMemo(ctx: Context, method: String, extras: Bundle?): Bundle {
        val transcriber = EntryPointAccessors
            .fromApplication(ctx, VoiceMemoTranscriber.Access::class.java)
            .voiceMemoTranscriber()
        val id = extras?.getString(KEY_UTTERANCE)
        if (method == METHOD_VOICE_FORGET) {
            // Nothing of the memo is left to describe: the answer is the word and the utterance it was.
            transcriber.forget(id)?.let { return fail(it) }
            return ok("OK").apply { putString(KEY_UTTERANCE, id) }
        }
        val answer = when (method) {
            METHOD_VOICE_TRANSCRIBE -> {
                @Suppress("DEPRECATION")
                val descriptor = extras?.getParcelable<ParcelFileDescriptor>(KEY_FD)
                // Read inside the call and not kept: the caller closes its copy when the call returns.
                transcriber.transcribe(
                    extras?.getString(KEY_PATH),
                    descriptor,
                    extras?.getString(KEY_NAME),
                    extras?.getString(KEY_LANGUAGE),
                    findOnly = extras?.getBoolean(KEY_FIND_ONLY, false) == true,
                    again = extras?.getBoolean(KEY_AGAIN, false) == true
                )
            }
            METHOD_VOICE_STATUS -> transcriber.status(id)
            METHOD_VOICE_ACCEPT -> transcriber.accept(id)
            else -> {
                val text = extras?.getString(KEY_TEXT)
                val word = extras?.getString(KEY_WORD)
                val boundary = extras?.takeIf { it.containsKey(KEY_BOUNDARY_MS) }?.getInt(KEY_BOUNDARY_MS)
                val revision = extras?.getInt(KEY_REVISION, -1) ?: -1
                transcriber.correct(id, revision) { memo ->
                    when (extras?.getString(KEY_OP)) {
                        "replace" -> memo.replace(word.orEmpty(), text.orEmpty())
                        "split" -> memo.split(word.orEmpty(), text.orEmpty(), boundary)
                        "merge" -> memo.merge(extras.getStringArray(KEY_WORDS)?.toList().orEmpty(), text)
                        "insert" -> memo.insert(extras.getString(KEY_AFTER), text.orEmpty(), boundary)
                        "delete" -> memo.delete(word.orEmpty())
                        "accept" -> memo.accept(word.orEmpty())
                        else -> VoiceMemo.Outcome("ERR:unknown_op")
                    }
                }
            }
        }
        val memo = answer.memo ?: return fail(answer.error ?: "ERR:unknown_utterance")
        return synchronized(memo) {
            Bundle().apply {
                putString(KEY_RESULT, answer.error ?: "OK")
                putString(KEY_UTTERANCE, memo.id)
                putString(KEY_STATE, memo.state.tag)
                putInt(KEY_PROGRESS, memo.progress)
                // What the memo was made from, so that a caller can tell its memos apart before it acts on
                // one: the name it gave (the file's own otherwise) and where the file lay, if it had a path.
                putString(KEY_NAME, memo.name)
                memo.sourcePath?.let { putString(KEY_PATH, it) }
                memo.error?.let { putString(KEY_ERROR, it) }
                putString(KEY_LANGUAGES, transcriber.languagesJson())
                if (memo.state == VoiceMemo.State.DONE) {
                    putString(KEY_TEXT, memo.text())
                    putInt(KEY_REVISION, memo.revision)
                    putString(KEY_LANGUAGE, memo.language)
                    memo.languageConfidence?.let { putFloat(KEY_LANGUAGE_CONFIDENCE, it) }
                    putBoolean(KEY_REVIEWED, memo.reviewed)
                    putString(KEY_WORDS, memo.wordsJson())
                    putString(KEY_PIECES, memo.piecesJson())
                }
            }
        }
    }

    private fun ok(result: String) = Bundle().apply { putString(KEY_RESULT, result) }

    private fun fail(why: String) = Bundle().apply { putString(KEY_RESULT, why) }

    // A provider that is only ever `call()`ed still has to answer these. Refusing loudly beats returning an
    // empty cursor, which reads downstream as "there is no data" rather than "wrong door".
    override fun query(u: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?): Cursor? =
        throw UnsupportedOperationException("automation is call() only")

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? =
        throw UnsupportedOperationException("automation is call() only")

    override fun delete(uri: Uri, s: String?, a: Array<String>?): Int =
        throw UnsupportedOperationException("automation is call() only")

    override fun update(u: Uri, v: ContentValues?, s: String?, a: Array<String>?): Int =
        throw UnsupportedOperationException("automation is call() only")

    companion object {
        const val METHOD_DESCRIBE = "describe"
        const val METHOD_EXPORT = "export"
        const val METHOD_IMPORT = "import"
        const val METHOD_CANCEL = "cancel"

        /** Walk capture, contract §1: 自由作業盤 offers the clips it recorded with the 物理鍵 key grabber. */
        const val METHOD_VOICE_CAPTURE_OFFER = "voice_capture_offer"

        /**
         * Contract §2's fallback direction: 自由作業盤 reads the reviewed sentences waiting for 言語島 and
         * acknowledges what it stored. Normal operation is the push the other way — these exist so a
         * refused push cannot strand a walk.
         */
        const val METHOD_GENGOSHIMA_PULL = "gengoshima_pull"
        const val METHOD_GENGOSHIMA_ACK = "gengoshima_ack"

        /** Transcription of a recording for a sister app — the contract's sections 1 to 4. */
        const val METHOD_VOICE_TRANSCRIBE = "voice_transcribe"
        const val METHOD_VOICE_STATUS = "voice_status"
        const val METHOD_VOICE_CORRECT = "voice_correct"
        const val METHOD_VOICE_ACCEPT = "voice_accept"

        /** A memo is removed from this keyboard: its entry, its kept audio, its place in the corpus. */
        const val METHOD_VOICE_FORGET = "voice_forget"
        private val VOICE_METHODS = setOf(
            METHOD_VOICE_TRANSCRIBE,
            METHOD_VOICE_STATUS,
            METHOD_VOICE_CORRECT,
            METHOD_VOICE_ACCEPT,
            METHOD_VOICE_FORGET
        )

        const val KEY_UTTERANCE = "utterance"
        const val KEY_PATH = "path"
        const val KEY_NAME = "name"
        const val KEY_LANGUAGE = "language"
        const val KEY_STATE = "state"
        const val KEY_PROGRESS = "progress"
        const val KEY_ERROR = "error"
        const val KEY_TEXT = "text"
        const val KEY_REVISION = "revision"
        const val KEY_REVIEWED = "reviewed"
        const val KEY_WORDS = "words"
        const val KEY_PIECES = "pieces"
        const val KEY_OP = "op"
        const val KEY_WORD = "word"
        const val KEY_AFTER = "after"
        const val KEY_BOUNDARY_MS = "boundary_ms"

        const val KEY_RESULT = "result"
        const val KEY_FD = "fd"

        /** `voice_transcribe`: only say whether the file has an utterance already; start nothing. */
        const val KEY_FIND_ONLY = "find_only"

        /** `voice_transcribe`: decode a file that has an utterance once more, from the start. */
        const val KEY_AGAIN = "again"

        /** In an answer: how sure the recogniser was of a language it detected itself (Float, 0–1). */
        const val KEY_LANGUAGE_CONFIDENCE = "language_confidence"

        /** In an answer: the languages a memo may be decoded as — a JSON array of `code` and `name`. */
        const val KEY_LANGUAGES = "languages"
        const val KEY_TOKEN = "token"
        const val KEY_JOB_ID = "job_id"
        const val KEY_ITEMS = "items"
        const val KEY_REPLY_ACTION = "reply_action"
        const val KEY_REPLY_PACKAGE = "reply_package"
        const val KEY_PROGRESS_ACTION = "progress_action"

        /**
         * The per-uuid refusals of a capture offer ("uuid:reason,…"), beside the `OK:` list in the same
         * reply: a batch of ten where one clip fails its checksum can say so without throwing away the
         * acknowledgement of the nine that are already on disk.
         */
        const val KEY_REJECTED = "rejected"

        /** How many hand-over items one pull may take (optional; the §2 cap otherwise). */
        const val KEY_LIMIT = "limit"

        /**
         * This app's archive format — [BackupManager.FORMAT_VERSION], stated here as the number the contract
         * negotiates on so the two can never disagree. Bumped when an older build could no longer read what we
         * write.
         */
        const val FORMAT = BackupManager.FORMAT_VERSION

        /**
         * The oldest archive this build can still read.
         *
         * Version skew has a direction: old data into a newer app is normally fine, because an app migrates
         * its own storage; newer data into an older app is not. This field is what lets a caller refuse the
         * second case at discovery time, before anything is streamed.
         */
        const val MIN_FORMAT_READABLE = 1
    }
}
