package com.urik.keyboard.service.voice

import androidx.test.core.app.ApplicationProvider
import com.urik.keyboard.data.VoiceCorpusRepository
import com.urik.keyboard.data.VoiceMemoStore
import com.urik.keyboard.markUserUnlocked
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.robolectric.RobolectricTestRunner

/**
 * `voice_forget`: one memo goes — its entry, the audio kept for it, its place in the corpus — and every
 * other memo stays exactly as it was. The second half is the point: the method exists to take copies out
 * from between memos that carry corrections.
 */
@RunWith(RobolectricTestRunner::class)
class VoiceMemoForgetTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val corpus: VoiceCorpusRepository = mock()
    private val store = VoiceMemoStore(context)
    private val memoDir get() = File(context.filesDir, VoiceMemoStore.DIR)
    private val corpusDir get() = File(context.filesDir, VoiceCorpusRepository.CORPUS_DIR)

    private fun transcriber() = VoiceMemoTranscriber(context, mock(), corpus, mock(), mock(), mock())

    @Before
    fun clean() {
        context.markUserUnlocked()
        memoDir.deleteRecursively()
        corpusDir.deleteRecursively()
        corpusDir.mkdirs()
    }

    private fun memo(id: String, name: String, state: VoiceMemo.State = VoiceMemo.State.DONE): VoiceMemo {
        val memo = VoiceMemo(id, name, "en", "/sdcard/tmp/$name", 10L, 20L, "hash-$id", 1L)
        memo.state = state
        assertTrue(store.save(memo))
        File(corpusDir, "$id.wav").writeBytes(ByteArray(64))
        return memo
    }

    @Test
    fun `a forgotten memo leaves nothing and its neighbour is untouched`() {
        memo("aaaa-1", "memo.ogg")
        memo("bbbb-2", "memo.flac")
        File(corpusDir, "aaaa-1.src").writeBytes(ByteArray(8))
        val keptEntry = File(memoDir, "bbbb-2.json").readText()
        val subject = transcriber()

        assertNull(subject.forget("aaaa-1"))

        assertFalse(File(memoDir, "aaaa-1.json").exists())
        assertFalse(File(corpusDir, "aaaa-1.wav").exists())
        assertFalse(File(corpusDir, "aaaa-1.src").exists())
        assertNull(store.load("aaaa-1"))
        runBlocking { verify(corpus).delete("aaaa-1") }

        assertEquals(keptEntry, File(memoDir, "bbbb-2.json").readText())
        assertTrue(File(corpusDir, "bbbb-2.wav").isFile)
        assertNotNull(subject.status("bbbb-2").memo)
    }

    @Test
    fun `a forgotten memo is unknown afterwards, also to the transcriber that had it in hand`() {
        memo("aaaa-1", "memo.ogg")
        val subject = transcriber()
        assertNotNull(subject.status("aaaa-1").memo)

        assertNull(subject.forget("aaaa-1"))

        assertEquals(VoiceMemoTranscriber.ERR_UNKNOWN_UTTERANCE, subject.status("aaaa-1").error)
        assertEquals(VoiceMemoTranscriber.ERR_UNKNOWN_UTTERANCE, subject.forget("aaaa-1"))
    }

    @Test
    fun `an utterance nobody knows is refused, and so is no utterance at all`() {
        memo("bbbb-2", "memo.flac")
        val subject = transcriber()

        assertEquals(VoiceMemoTranscriber.ERR_UNKNOWN_UTTERANCE, subject.forget("cccc-3"))
        assertEquals(VoiceMemoTranscriber.ERR_UNKNOWN_UTTERANCE, subject.forget(null))
        assertEquals(VoiceMemoTranscriber.ERR_UNKNOWN_UTTERANCE, subject.forget("../bbbb-2"))
        assertTrue(File(memoDir, "bbbb-2.json").isFile)
    }
}
