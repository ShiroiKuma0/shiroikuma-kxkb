package com.urik.keyboard.service.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A Japanese sentence as words a correction can take hold of. */
class JapaneseWordsTest {
    private fun cut(text: String) = JapaneseWords.split(text).joinToString("/")

    @Test
    fun `a content word after kana begins a new word`() {
        assertEquals("これも/試してみます", cut("これも試してみます"))
        assertEquals("今日は/天気がいいですね", cut("今日は天気がいいですね"))
        assertEquals("東京に/行きます", cut("東京に行きます"))
    }

    @Test
    fun `latin letters and digits stand apart from kanji, not from kana`() {
        assertEquals("これは/3rd/試合です", cut("これは3rd試合です"))
        assertEquals("りんごを/3つ/買いました", cut("りんごを3つ買いました"))
    }

    @Test
    fun `punctuation stays with the word before it`() {
        assertEquals("はい、/分かりました。", cut("はい、分かりました。"))
        assertEquals("彼は/「行く」と/言った。", cut("彼は「行く」と言った。"))
    }

    @Test
    fun `the object particle always ends a word`() {
        assertEquals("これを/ください", cut("これをください"))
    }

    @Test
    fun `a polite prefix and a kana inside a compound do not cut`() {
        assertEquals("お願いします", cut("お願いします"))
        assertEquals("ご飯を/食べる", cut("ご飯を食べる"))
        assertEquals("取り扱いに/注意", cut("取り扱いに注意"))
        assertEquals("申し込み", cut("申し込み"))
        assertEquals("私の/本", cut("私の本"))
    }

    @Test
    fun `katakana joins kanji and keeps its long vowel`() {
        assertEquals("テスト用の/データ", cut("テスト用のデータ"))
        assertEquals("コーヒーを/飲む", cut("コーヒーを飲む"))
    }

    @Test
    fun `kana alone stays one word, and the pieces always join to the text`() {
        assertEquals("これもためしてみます", cut("これもためしてみます"))
        for (text in listOf("これは3rd試合です", "彼は「行く」と言った。", "", "あ", "ABC")) {
            assertEquals(text, JapaneseWords.split(text).joinToString(""))
        }
    }

    @Test
    fun `japanese is told from other writing`() {
        assertTrue(JapaneseWords.isJapanese("これは test"))
        assertFalse(JapaneseWords.isJapanese("this is a test"))
    }
}
