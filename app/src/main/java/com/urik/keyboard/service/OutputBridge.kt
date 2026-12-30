package com.urik.keyboard.service

import android.graphics.Color
import android.text.SpannableString
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.view.KeyEvent
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection
import com.urik.keyboard.ui.keyboard.components.SwipeDetector
import com.urik.keyboard.utils.BackspaceUtils
import com.urik.keyboard.utils.CursorEditingUtils
import com.urik.keyboard.utils.ErrorLogger

class OutputBridge(
    private val state: InputStateManager,
    private val swipeDetector: SwipeDetector,
    private val swipeSpaceManager: SwipeSpaceManager,
    private val icProvider: () -> InputConnection?,
    private val keyEventSender: (Int) -> Unit = {},
    private val keyCharEventSender: (String) -> Unit = {}
) {
    private val ic: InputConnection?
        get() = icProvider()

    fun safeGetTextBeforeCursor(length: Int, flags: Int = 0): String = try {
        ic
            ?.getTextBeforeCursor(length, flags)
            ?.toString()
            ?.take(length)
            ?: ""
    } catch (_: Exception) {
        ""
    }

    fun safeGetTextAfterCursor(length: Int, flags: Int = 0): String = try {
        ic
            ?.getTextAfterCursor(length, flags)
            ?.toString()
            ?.take(length)
            ?: ""
    } catch (_: Exception) {
        ""
    }

    fun safeGetCursorPosition(maxChars: Int = MAX_CURSOR_POSITION_CHARS): Int = try {
        val extracted = ic?.getExtractedText(ExtractedTextRequest(), 0)
        if (extracted != null && extracted.startOffset >= 0 && extracted.selectionStart >= 0) {
            extracted.startOffset + extracted.selectionStart
        } else {
            ic
                ?.getTextBeforeCursor(maxChars, 0)
                ?.take(maxChars)
                ?.length
                ?: 0
        }
    } catch (_: Exception) {
        0
    }

    /**
     * Where the caret stands, or null when the field does not say: [safeGetCursorPosition] counts the text
     * instead, which is right only as long as the text is shorter than what it asks for.
     */
    fun caretPosition(): Int? {
        val read = safeGetCursorPosition()
        if (read < MAX_CURSOR_POSITION_CHARS) return read
        val reported = state.selectionStateTracker.getCurrentState().selectionStart
        return maxOf(read, reported).takeIf { reported >= MAX_CURSOR_POSITION_CHARS }
    }

    fun highlightCurrentWord() {
        try {
            if (state.displayBuffer.isNotEmpty()) {
                val spannableString = SpannableString(state.displayBuffer)

                spannableString.setSpan(
                    BackgroundColorSpan(Color.RED),
                    0,
                    state.displayBuffer.length,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )

                spannableString.setSpan(
                    ForegroundColorSpan(Color.WHITE),
                    0,
                    state.displayBuffer.length,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )

                ic?.beginBatchEdit()
                try {
                    ic?.setComposingText(spannableString, 1)
                } finally {
                    ic?.endBatchEdit()
                }
            }
        } catch (e: Exception) {
            ErrorLogger.logException(
                component = "OutputBridge",
                severity = ErrorLogger.Severity.LOW,
                exception = e,
                context = mapOf("operation" to "highlightCurrentWord")
            )
        }
    }

    fun reassertComposingRegion(newSelStart: Int): Boolean {
        if (state.displayBuffer.isEmpty() || state.composingRegionStart == -1) return false
        if (state.composingReassertionCount >= MAX_COMPOSING_REASSERTIONS) return false

        val expectedStart = state.composingRegionStart
        val expectedEnd = state.composingRegionStart + state.displayBuffer.length
        if (newSelStart !in expectedStart..expectedEnd) return false

        state.onComposingReasserted()

        ic?.beginBatchEdit()
        try {
            ic?.setComposingText(state.displayBuffer, 1)
            if (state.composingRegionStart != -1 && newSelStart < expectedEnd) {
                ic?.setSelection(newSelStart, newSelStart)
            }
        } finally {
            ic?.endBatchEdit()
        }

        return true
    }

    fun attemptRecompositionAtCursor(cursorPosition: Int): Boolean {
        if (state.requiresDirectCommit || state.isUrlOrEmailField || state.isSuggestionsDisabled) return false
        if (state.displayBuffer.isNotEmpty()) return false

        val textBefore = safeGetTextBeforeCursor(WORD_BOUNDARY_CONTEXT_LENGTH)
        val textAfter = safeGetTextAfterCursor(WORD_BOUNDARY_CONTEXT_LENGTH)

        if (textBefore.isNotEmpty() && (textBefore.last().isWhitespace() || textBefore.last() == '\n')) {
            return false
        }

        val wordBeforeInfo =
            if (textBefore.isNotEmpty()) {
                CursorEditingUtils.extractWordBoundedByParagraph(textBefore)
            } else {
                null
            }

        if (wordBeforeInfo != null && wordBeforeInfo.first.isNotEmpty()) {
            val wordAfterStart =
                textAfter.indexOfFirst { char ->
                    char.isWhitespace() || char == '\n' || CursorEditingUtils.isPunctuation(char)
                }
            val wordAfter = if (wordAfterStart >= 0) textAfter.take(wordAfterStart) else textAfter
            val trimmedWordAfter = if (wordAfter.isNotEmpty() &&
                CursorEditingUtils.isValidTextInput(wordAfter)
            ) {
                wordAfter
            } else {
                ""
            }

            val fullWord = wordBeforeInfo.first + trimmedWordAfter
            val wordStart = cursorPosition - wordBeforeInfo.first.length

            if (wordStart >= 0 && fullWord.length >= 2) {
                ic?.setComposingRegion(wordStart, wordStart + fullWord.length)
                state.onRecompositionSucceeded(fullWord, wordStart)
                return true
            }
        }
        return false
    }

    /**
     * Underline [text] — which starts at [start] in the field — as the composing region, the way a tap
     * recomposes one word (the dictation review uses it for a run of several words).
     */
    fun recomposeRange(start: Int, text: String) {
        if (start < 0 || text.isEmpty()) return
        ic?.setComposingRegion(start, start + text.length)
        state.onRecompositionSucceeded(text, start)
    }

    /**
     * Replace the [length] characters at [start] — a word behind the caret — with [word] and leave the caret
     * at [caret]. The word in progress, if any, stays in progress: it only moves by the difference in length.
     * [caretMoves] says whether [caret] differs from where the caret stands now — the field reports only then.
     */
    fun replaceWord(start: Int, length: Int, word: String, caret: Int, caretMoves: Boolean) {
        val connection = ic ?: return
        val shift = word.length - length
        val composing = state.displayBuffer
        val composingStart =
            if (composing.isNotEmpty() && state.composingRegionStart > start) state.composingRegionStart + shift else -1
        val composingEnd = if (composingStart == -1) -1 else composingStart + composing.length

        val expected = InputStateManager.ExpectedTypingOus(composingStart, composingEnd, caret)
        state.clearPendingTypingOus()
        when {
            composingStart == -1 -> state.isActivelyEditing = caretMoves
            caretMoves -> state.enqueueTypingOus(expected)
        }
        state.expectSettling(expected, android.os.SystemClock.uptimeMillis() + SETTLE_MS)
        state.selectionStateTracker.setExpectedPositionAfterOperation(caret)

        connection.beginBatchEdit()
        try {
            connection.setComposingRegion(start, start + length)
            connection.commitText(word, 1)
            connection.setSelection(caret, caret)
            if (composingStart != -1) {
                connection.setComposingRegion(composingStart, composingEnd)
                state.composingRegionStart = composingStart
            }
        } finally {
            connection.endBatchEdit()
        }
        state.lastKnownCursorPosition = caret
    }

    fun commitPreviousSwipeAndInsertSpace() {
        if (!state.wordState.isFromSwipe || state.displayBuffer.isEmpty()) return

        swipeDetector.updateLastCommittedWord(state.displayBuffer)

        ic?.beginBatchEdit()
        try {
            ic?.finishComposingText()
            val textBefore = safeGetTextBeforeCursor(1)
            if (!swipeSpaceManager.isWhitespace(textBefore)) {
                ic?.commitText(" ", 1)
                swipeSpaceManager.markAutoSpaceInserted()
            }
        } finally {
            ic?.endBatchEdit()
        }
        state.onSwipeCommitted()
    }

    fun clearSpellConfirmationState() {
        state.clearSpellConfirmationFields()

        try {
            if (state.displayBuffer.isNotEmpty()) {
                ic?.setComposingText(state.displayBuffer, 1)
            } else {
                ic?.finishComposingText()
            }
        } catch (e: Exception) {
            ErrorLogger.logException(
                component = "OutputBridge",
                severity = ErrorLogger.Severity.LOW,
                exception = e,
                context = mapOf("operation" to "clearSpellConfirmationState")
            )
        }
    }

    fun finishComposingText() {
        ic?.finishComposingText()
    }

    fun commitText(text: CharSequence, cursorPosition: Int = 1) {
        ic?.commitText(text, cursorPosition)
    }

    fun beginBatchEdit() {
        ic?.beginBatchEdit()
    }

    fun endBatchEdit() {
        ic?.endBatchEdit()
    }

    fun setComposingText(text: CharSequence, newCursorPosition: Int = 1) {
        ic?.setComposingText(text, newCursorPosition)
    }

    fun setComposingRegion(start: Int, end: Int) {
        ic?.setComposingRegion(start, end)
    }

    fun deleteSurroundingText(beforeLength: Int, afterLength: Int) {
        ic?.deleteSurroundingText(beforeLength, afterLength)
    }

    fun setSelection(start: Int, end: Int) {
        ic?.setSelection(start, end)
    }

    fun performEditorAction(actionCode: Int): Boolean = ic?.performEditorAction(actionCode) ?: false

    fun getSelectedText(flags: Int = 0): CharSequence? = try {
        ic?.getSelectedText(flags)
    } catch (_: Exception) {
        null
    }

    fun updateLastCommittedWord(word: String) {
        swipeDetector.updateLastCommittedWord(word)
    }

    fun coordinateStateClear() {
        state.clearInternalStateOnly()
        ic?.finishComposingText()
    }

    fun invalidateComposingStateOnCursorJump() {
        state.invalidateComposingState()
        ic?.finishComposingText()
    }

    fun calculateParagraphBoundedComposingRegion(
        textBeforeCursor: String,
        cursorPosition: Int
    ): Triple<Int, Int, String>? {
        if (textBeforeCursor.isEmpty()) return null

        val paragraphBoundary = textBeforeCursor.lastIndexOf('\n')
        val textInParagraph =
            if (paragraphBoundary >= 0) {
                textBeforeCursor.substring(paragraphBoundary + 1)
            } else {
                textBeforeCursor
            }

        if (textInParagraph.isEmpty()) return null

        val wordInfo = BackspaceUtils.extractWordBeforeCursor(textInParagraph) ?: return null
        val (word, _) = wordInfo

        if (word.isEmpty()) return null

        val wordStart = cursorPosition - word.length
        if (wordStart < 0) return null

        if (paragraphBoundary >= 0) {
            val absoluteParagraphBoundary = cursorPosition - textInParagraph.length
            if (wordStart < absoluteParagraphBoundary) {
                return null
            }
        }

        return Triple(wordStart, cursorPosition, word)
    }

    fun sendCharacter(char: String) {
        if (state.isRawKeyEventField) {
            keyCharEventSender(char)
        } else {
            ic?.commitText(char, 1)
        }
    }

    fun sendBackspace() {
        if (state.isRawKeyEventField) {
            keyEventSender(KeyEvent.KEYCODE_DEL)
        } else {
            val textBefore = safeGetTextBeforeCursor(1)
            if (textBefore.isNotEmpty()) {
                deleteSurroundingText(BackspaceUtils.getLastGraphemeClusterLength(textBefore), 0)
            }
        }
    }

    fun sendSpace() {
        if (state.isRawKeyEventField) {
            keyEventSender(KeyEvent.KEYCODE_SPACE)
        } else {
            ic?.commitText(" ", 1)
        }
    }

    fun sendEnter() {
        if (state.isTerminalField) {
            keyEventSender(KeyEvent.KEYCODE_ENTER)
        } else {
            ic?.commitText("\n", 1)
        }
    }

    fun sendTab() {
        if (state.isRawKeyEventField) {
            keyEventSender(KeyEvent.KEYCODE_TAB)
        } else {
            ic?.commitText("\t", 1)
        }
    }

    companion object {
        /** How long a replaced word may take to settle in a field that reports every step. */
        const val SETTLE_MS = 300L
        const val MAX_CURSOR_POSITION_CHARS = 1000
        const val MAX_COMPOSING_REASSERTIONS = 2
        const val WORD_BOUNDARY_CONTEXT_LENGTH = 64
    }
}
