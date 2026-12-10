package com.urik.keyboard.unicode

import android.icu.lang.UCharacter
import android.icu.lang.UProperty
import android.icu.lang.UScript
import android.icu.text.Normalizer2
import android.icu.text.UnicodeSet
import android.icu.util.ULocale
import java.util.Locale

/**
 * What Unicode knows about a character, read from the platform's own ICU — nothing is bundled for it. Feeds the
 * character card shown above the long-press (XK) strip, so that look-alikes such as "@" and "＠" can be told
 * apart (白い熊, 2026-12-10).
 */
object UnicodeInfo {
    /** One code point. The `Int` properties are ICU's own constants; the card turns them into words. */
    data class CodePoint(
        val codePoint: Int,
        /** The official name, e.g. "FULLWIDTH COMMERCIAL AT"; ICU's bracketed stand-in where there is none. */
        val name: String,
        /** [UCharacter.EastAsianWidth]: 0 neutral, 1 ambiguous, 2 halfwidth, 3 fullwidth, 4 narrow, 5 wide. */
        val widthClass: Int,
        /** General category, 0..29 as [UCharacter.getType] numbers them. */
        val category: Int,
        /** Index into the card's five direction groups — see [directionGroup]. */
        val direction: Int,
        /** Block name with spaces, as ICU spells it ("Latin 1 Supplement"). */
        val block: String,
        /** [block] in lower case, letters and digits only — the key of the Japanese block table. */
        val blockKey: String,
        val script: Int,
        /** The Unicode version that introduced it, "1.1". */
        val since: String,
        val utf8: String,
        /** [UCharacter.DecompositionType]: 0 none, 1 canonical, 2.. the compatibility kinds. */
        val variantKind: Int,
        /** What a compatibility variant stands for ("＠" → "@"); null for every other character. */
        val variantOf: String?,
        /** The parts of a canonically composed character ("á" → "a" + U+0301); null otherwise. */
        val composedOf: String?,
        val combining: Boolean,
        /** Draws nothing by itself: spaces, controls, format characters. */
        val invisible: Boolean
    ) {
        val label: String get() = label(codePoint)
    }

    fun label(codePoint: Int): String = "U+" + String.format(Locale.ROOT, "%04X", codePoint)

    fun codePoints(text: String): IntArray = text.codePoints().toArray()

    fun describe(codePoint: Int): CodePoint {
        val category = UCharacter.getType(codePoint)
        val kind = UCharacter.getIntPropertyValue(codePoint, UProperty.DECOMPOSITION_TYPE)
        val block = runCatching {
            UCharacter.getPropertyValueName(
                UProperty.BLOCK,
                UCharacter.getIntPropertyValue(codePoint, UProperty.BLOCK),
                UProperty.NameChoice.LONG
            )
        }.getOrNull().orEmpty().replace('_', ' ')
        val age = UCharacter.getAge(codePoint)
        return CodePoint(
            codePoint = codePoint,
            name = UCharacter.getName(codePoint)?.takeIf { it.isNotEmpty() }
                ?: UCharacter.getExtendedName(codePoint).orEmpty(),
            widthClass = UCharacter.getIntPropertyValue(codePoint, UProperty.EAST_ASIAN_WIDTH),
            category = category,
            direction = directionGroup(UCharacter.getDirection(codePoint)),
            block = block,
            blockKey = blockKey(block),
            script = UScript.getScript(codePoint),
            since = if (age.major == 0) "" else "${age.major}.${age.minor}",
            utf8 = String(Character.toChars(codePoint)).toByteArray(Charsets.UTF_8)
                .joinToString(" ") { String.format(Locale.ROOT, "%02X", it.toInt() and 0xFF) },
            variantKind = kind,
            variantOf = if (kind >= COMPATIBILITY) NFKD.getRawDecomposition(codePoint) else null,
            composedOf = if (kind == CANONICAL) NFD.getRawDecomposition(codePoint) else null,
            combining = category in 6..8,
            invisible = category in 12..18 ||
                UCharacter.hasBinaryProperty(codePoint, UProperty.DEFAULT_IGNORABLE_CODE_POINT)
        )
    }

    fun blockKey(block: String): String = block.lowercase(Locale.ROOT).filter { it in 'a'..'z' || it in '0'..'9' }

    /** The script's name in [locale] ("Latin", "ラテン文字"), from the platform's CLDR. */
    fun scriptName(script: Int, locale: Locale): String = runCatching {
        ULocale.getDisplayScript("und-" + UScript.getShortName(script), ULocale.forLocale(locale))
    }.getOrNull()?.takeIf { it.isNotEmpty() } ?: UScript.getName(script).replace('_', ' ')

    /**
     * The reverse of [CodePoint.variantOf]: the characters that are compatibility variants of [codePoint] alone
     * ("@" → "＠", "﹫"). The width forms come first, the rest in code order.
     */
    fun variantsOf(codePoint: Int): List<Int> = reverse[codePoint].orEmpty()

    private val reverse: Map<Int, List<Int>> by lazy {
        val out = HashMap<Int, MutableList<Int>>()
        val set = UnicodeSet("[[:^Decomposition_Type=None:]-[:Decomposition_Type=Canonical:]]").freeze()
        for (range in set.ranges()) {
            for (cp in range.codepoint..range.codepointEnd) {
                val target = NFKD.getRawDecomposition(cp) ?: continue
                if (target.codePointCount(0, target.length) != 1) continue
                out.getOrPut(target.codePointAt(0)) { ArrayList(2) }.add(cp)
            }
        }
        out.mapValues { (_, list) -> list.sortedBy { if (isWidthForm(it)) 0 else 1 } }
    }

    /** The one character [codePoint] is a compatibility variant of, or null (none, or a sequence). */
    fun compatibilityBase(codePoint: Int): Int? {
        if (UCharacter.getIntPropertyValue(codePoint, UProperty.DECOMPOSITION_TYPE) < COMPATIBILITY) return null
        val target = NFKD.getRawDecomposition(codePoint) ?: return null
        return target.takeIf { it.codePointCount(0, it.length) == 1 }?.codePointAt(0)
    }

    /** The other cases of [text] — upper, lower, title — that differ from it ("a" → "A"; "ß" → "SS"). */
    fun caseForms(text: String): List<String> {
        val out = LinkedHashSet<String>()
        out += UCharacter.toUpperCase(text)
        out += UCharacter.toLowerCase(text)
        out += UCharacter.toTitleCase(text, null)
        out.remove(text)
        return out.toList()
    }

    /** The ways a code point is written down in text and code, for copying. */
    fun notations(codePoint: Int): List<String> {
        val utf16 = String(Character.toChars(codePoint))
            .map { "\\u" + String.format(Locale.ROOT, "%04X", it.code) }.joinToString("")
        val hex = String.format(Locale.ROOT, "%X", codePoint)
        return listOf(label(codePoint), utf16, "&#x$hex;", "&#$codePoint;", "0x$hex", codePoint.toString())
    }

    private fun isWidthForm(codePoint: Int): Boolean =
        UCharacter.getIntPropertyValue(codePoint, UProperty.DECOMPOSITION_TYPE).let { it == WIDE || it == NARROW }

    /** 0 left to right, 1 right to left, 2 number, 3 neutral, 4 follows its surroundings. */
    internal fun directionGroup(bidiClass: Int): Int = when (bidiClass) {
        0, 11, 12, 20 -> 0
        1, 13, 14, 15, 21 -> 1
        2, 5 -> 2 // European and Arabic digits; their separators and terminators read as neutral
        3, 4, 6, 7, 8, 9, 10 -> 3
        else -> 4
    }

    /** General category as its two-letter code, "Po". */
    fun categoryCode(category: Int): String = CATEGORY_CODES.getOrElse(category) { "Cn" }

    private val CATEGORY_CODES = arrayOf(
        "Cn", "Lu", "Ll", "Lt", "Lm", "Lo", "Mn", "Me", "Mc", "Nd", "Nl", "No", "Zs", "Zl", "Zp", "Cc", "Cf", "Co",
        "Cs", "Pd", "Ps", "Pe", "Pc", "Po", "Sm", "Sc", "Sk", "So", "Pi", "Pf"
    )

    const val CANONICAL = 1
    const val COMPATIBILITY = 2
    const val NARROW = 10
    const val WIDE = 17

    private val NFKD: Normalizer2 get() = Normalizer2.getNFKDInstance()
    private val NFD: Normalizer2 get() = Normalizer2.getNFDInstance()
}
