package com.urik.keyboard.utils

import android.text.InputType
import android.view.inputmethod.EditorInfo
import com.urik.keyboard.model.KeyboardMode

object KeyboardModeUtils {
    fun isNumberInputType(editorInfo: EditorInfo?): Boolean {
        val inputType = editorInfo?.inputType ?: return false
        val inputClass = inputType and InputType.TYPE_MASK_CLASS
        return inputClass == InputType.TYPE_CLASS_NUMBER
    }

    fun isTextClassInput(editorInfo: EditorInfo?): Boolean {
        val inputType = editorInfo?.inputType ?: return false
        val inputClass = inputType and InputType.TYPE_MASK_CLASS
        return inputClass == InputType.TYPE_CLASS_TEXT
    }

    fun shouldResetToLettersOnEnter(currentMode: KeyboardMode, editorInfo: EditorInfo?): Boolean =
        currentMode != KeyboardMode.LETTERS && isTextClassInput(editorInfo)

    /**
     * The alt and symbol pages are one-shot (白い熊, 2026-12-12): one entered key, and the board is
     * back on its letters without a press of the back key. The number pad stays up — it is there
     * for whole numbers and sums, a key at a time would defeat it.
     */
    fun shouldReturnToLettersAfterKey(currentMode: KeyboardMode): Boolean = when (currentMode) {
        KeyboardMode.NUMBERS, KeyboardMode.SYMBOLS, KeyboardMode.SYMBOLS_SECONDARY -> true
        KeyboardMode.LETTERS, KeyboardMode.NUMPAD -> false
    }

    fun determineTargetMode(editorInfo: EditorInfo?, currentMode: KeyboardMode): KeyboardMode {
        // A number-entry field must NOT auto-switch to the NUMBERS page (the "sym"-style layout):
        // the user types numbers from the main LETTERS layout. We only drop back to LETTERS when we
        // somehow arrive in NUMBERS, which is now reachable solely via the manual mode-switch key.
        return if (currentMode == KeyboardMode.NUMBERS) KeyboardMode.LETTERS else currentMode
    }
}
