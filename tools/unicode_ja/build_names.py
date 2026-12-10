#!/usr/bin/env python3
"""Builds the Japanese character-name tables of the XK character card.

    build_names.py <source dir> <assets/unicode dir>

<source dir> holds files fetched from unicode.org and the CLDR repository (see README.md beside this
script):  UnicodeData.txt  Blocks.txt  Unihan_Readings.txt  ja.xml  ja_derived.xml  main_ja.xml  main_en.xml
confusables.txt

Writes, each sorted and tab-separated:
    names_ja.tsv    <text>\t<Japanese name>        one code point, or a sequence CLDR names
    kanji_ja.tsv    <hex code point>\t<readings>   Unihan kJapanese: on readings in katakana, kun in hiragana
    blocks_ja.tsv   <key>\t<English>\t<Japanese>   key = block name, lower case, letters and digits only
    lookalikes.tsv  <hex> <hex> …                  one line per set of characters that look alike (UTS #39)

Where a Japanese name comes from, in this order of precedence:
    1. HAND below      — the names Japanese text itself uses (JIS X 0208 / 0213 usage), written by the fork
    2. CLDR            — the annotation names of emoji and common symbols
    3. rules below     — composed from the English name: letters with marks, kana, width and shape variants
A character none of them reaches has no entry; the card then shows the English name alone.
"""
import re
import sys
import unicodedata
from pathlib import Path

src, out = Path(sys.argv[1]), Path(sys.argv[2])

# ---------------------------------------------------------------------------------------------------------
# UnicodeData
names, decomp, cat = {}, {}, {}
for line in (src / "UnicodeData.txt").read_text(encoding="utf8").splitlines():
    f = line.split(";")
    cp = int(f[0], 16)
    if f[1].startswith("<"):
        continue
    names[cp], cat[cp] = f[1], f[2]
    if f[5]:
        parts = f[5].split()
        tag = parts[0][1:-1] if parts[0].startswith("<") else ""
        decomp[cp] = (tag, [int(p, 16) for p in parts if not p.startswith("<")])

# ---------------------------------------------------------------------------------------------------------
# 1. Hand table
HAND = {
    " ": "空白（スペース）", "!": "感嘆符", '"': "引用符", "#": "番号記号（井げた）", "$": "ドル記号",
    "%": "パーセント", "&": "アンパサンド", "'": "アポストロフィー", "(": "左小括弧", ")": "右小括弧",
    "*": "アステリスク（星印）", "+": "正符号（プラス）", ",": "コンマ", "-": "ハイフンマイナス",
    ".": "ピリオド（終止符）", "/": "斜線（スラッシュ）", ":": "コロン", ";": "セミコロン",
    "<": "不等号（より小）", "=": "等号", ">": "不等号（より大）", "?": "疑問符",
    "@": "アットマーク（単価記号）", "[": "左大括弧", "\\": "逆斜線（バックスラッシュ）", "]": "右大括弧",
    "^": "サーカムフレックス（アクサンシルコンフレックス）", "_": "アンダーライン（下線）",
    "`": "グレーブアクセント（アクサングラーブ）", "{": "左中括弧", "|": "縦線", "}": "右中括弧",
    "~": "チルダ",
    "\u00a0": "ノーブレークスペース", "¡": "逆感嘆符", "¢": "セント記号", "£": "ポンド記号", "¤": "不特定通貨記号",
    "¥": "円記号", "¦": "破断線", "§": "節記号", "¨": "ダイエレシス（ウムラウト）", "©": "著作権表示記号",
    "ª": "女性序数標識", "«": "始め二重山括弧引用記号", "¬": "否定", "\u00ad": "ソフトハイフン",
    "®": "登録商標記号", "¯": "マクロン", "°": "度", "±": "正又は負符号（プラスマイナス）",
    "´": "アキュートアクセント", "µ": "マイクロ記号", "¶": "段落記号", "·": "中点（ラテン）",
    "¸": "セディラ", "º": "男性序数標識", "»": "終わり二重山括弧引用記号", "¿": "逆疑問符",
    "×": "乗算記号", "÷": "除算記号",
    "\u2002": "enスペース", "\u2003": "emスペース", "\u2009": "細いスペース", "\u200a": "極細スペース",
    "\u200b": "ゼロ幅スペース", "\u200c": "ゼロ幅非接合子", "\u200d": "ゼロ幅接合子",
    "\u200e": "左横書きマーク", "\u200f": "右横書きマーク", "\u2060": "単語結合子", "\ufeff": "バイト順マーク",
    "\u2010": "ハイフン", "\u2011": "ノンブレークハイフン", "\u2012": "数字ダッシュ", "\u2013": "enダッシュ",
    "\u2014": "emダッシュ（全角ダッシュ）", "\u2015": "ホリゾンタルバー", "‖": "双柱", "‗": "二重下線",
    "‘": "左シングル引用符", "’": "右シングル引用符", "‚": "下付きシングル引用符",
    "“": "左ダブル引用符", "”": "右ダブル引用符", "„": "下付きダブル引用符",
    "†": "ダガー（短剣符）", "‡": "ダブルダガー（二重短剣符）", "•": "ビュレット", "‥": "二点リーダー",
    "…": "三点リーダー", "‰": "パーミル", "‱": "パーミリアド", "′": "分（プライム）", "″": "秒（ダブルプライム）",
    "‴": "トリプルプライム", "‹": "始め山括弧引用記号", "›": "終わり山括弧引用記号", "※": "米印",
    "‼": "感嘆符二つ", "‽": "インテロバング", "‾": "オーバーライン", "⁂": "アステリズム", "⁄": "分数スラッシュ",
    "⁇": "疑問符二つ", "⁈": "疑問符感嘆符", "⁉": "感嘆符疑問符",
    "₠": "ユーロ通貨記号（旧）", "₩": "ウォン記号", "€": "ユーロ記号", "₽": "ルーブル記号", "₹": "インドルピー記号",
    "₺": "トルコリラ記号", "₴": "フリヴニャ記号", "₿": "ビットコイン記号", "₫": "ドン記号", "₪": "新シェケル記号",
    "₱": "ペソ記号", "₦": "ナイラ記号", "฿": "バーツ記号", "₸": "テンゲ記号", "₮": "トゥグルグ記号",
    "℃": "セ氏度記号", "℉": "カ氏度記号", "\u212a": "ケルビン記号", "\u212b": "オングストローム", "№": "全角NO",
    "℡": "全角TEL", "™": "商標記号", "℠": "サービスマーク", "ℓ": "リットル（筆記体のl）", "\u2126": "オーム記号",
    "℧": "モー記号", "ℏ": "換算プランク定数", "ℵ": "アレフ", "℗": "録音著作権記号", "ℹ": "情報記号",
    "←": "左向矢印", "↑": "上向矢印", "→": "右向矢印", "↓": "下向矢印", "↔": "左右向矢印", "↕": "上下向矢印",
    "↖": "左上向矢印", "↗": "右上向矢印", "↘": "右下向矢印", "↙": "左下向矢印", "⇒": "ならば（含意）",
    "⇔": "同値", "⇐": "左向二重矢印", "⇑": "上向二重矢印", "⇓": "下向二重矢印", "↵": "改行矢印",
    "∀": "すべての（全称記号）", "∂": "デル（偏微分記号）", "∃": "存在する（存在記号）", "∅": "空集合",
    "∇": "ナブラ", "∈": "属する", "∉": "属さない", "∋": "元として含む", "∏": "総乗記号", "∑": "総和記号",
    "−": "負符号（マイナス）", "∓": "負又は正符号", "∕": "除算スラッシュ", "∗": "アステリスク演算子",
    "∘": "合成の丸", "∙": "ビュレット演算子", "√": "根号", "∛": "立方根", "∜": "四乗根", "∝": "比例",
    "∞": "無限大", "∟": "直角", "∠": "角", "∥": "平行", "∦": "平行の否定", "∧": "及び（合接）",
    "∨": "又は（離接）", "∩": "共通集合", "∪": "合併集合", "∫": "積分記号", "∬": "二重積分記号",
    "∮": "周回積分記号", "∴": "ゆえに", "∵": "なぜならば", "∶": "比", "∼": "チルダ演算子", "∽": "相似",
    "≈": "ほとんど等しい", "≅": "合同", "≒": "ほとんど等しい（近似）", "≠": "等号否定", "≡": "常に等しい（合同）",
    "≢": "合同否定", "≤": "より小さいか又は等しい", "≥": "より大きいか又は等しい", "≦": "より小さいか又は等しい（日本式）",
    "≧": "より大きいか又は等しい（日本式）", "≪": "非常に小さい", "≫": "非常に大きい", "⊂": "真部分集合",
    "⊃": "真部分集合（逆方向）", "⊆": "部分集合", "⊇": "部分集合（逆方向）", "⊕": "直和", "⊗": "直積",
    "⊥": "垂直", "⊿": "直角三角", "⋅": "ドット演算子", "⋯": "中央三点リーダー",
    "⌒": "弧", "⌘": "コマンドキー記号", "⌥": "オプションキー記号", "⌫": "後退キー記号", "⏎": "リターン記号",
    "␣": "空白記号",
    "■": "黒四角", "□": "四角", "▲": "黒三角", "△": "三角", "▼": "逆黒三角", "▽": "逆三角", "◆": "黒ひし形",
    "◇": "ひし形", "○": "丸印（白丸）", "◎": "二重丸", "●": "黒丸", "◯": "大きな丸", "◌": "点線の丸",
    "★": "黒星", "☆": "白星", "♀": "雌記号", "♂": "雄記号", "♪": "音符", "♭": "フラット", "♮": "ナチュラル",
    "♯": "シャープ", "♠": "スペード", "♣": "クラブ", "♥": "ハート", "♦": "ダイヤ", "♤": "白スペード",
    "♧": "白クラブ", "♡": "白ハート", "♢": "白ダイヤ", "✓": "チェックマーク", "✔": "太字チェックマーク",
    "✕": "乗算のバツ", "✗": "バツ印", "✚": "太字十字", "✦": "黒四芒星", "✧": "白四芒星",
    "\u3000": "和字間隔（全角スペース）", "、": "読点", "。": "句点", "〃": "同じく記号", "〄": "JISマーク",
    "々": "繰返し記号（同の字点）", "〆": "しめ", "〇": "漢数字ゼロ", "〈": "始め山括弧", "〉": "終わり山括弧",
    "《": "始め二重山括弧", "》": "終わり二重山括弧", "「": "始めかぎ括弧", "」": "終わりかぎ括弧",
    "『": "始め二重かぎ括弧", "』": "終わり二重かぎ括弧", "【": "始めすみ付き括弧", "】": "終わりすみ付き括弧",
    "〒": "郵便記号", "〓": "げた記号", "〔": "始めきっこう括弧", "〕": "終わりきっこう括弧",
    "〖": "始め白抜きすみ付き括弧", "〗": "終わり白抜きすみ付き括弧", "〘": "始め二重きっこう括弧",
    "〙": "終わり二重きっこう括弧", "〚": "始め二重大括弧", "〛": "終わり二重大括弧", "〜": "波ダッシュ",
    "〝": "始めダブルミニュート", "〟": "終わりダブルミニュート", "〠": "顔郵便マーク", "〰": "波線",
    "〱": "くの字点", "〲": "くの字点（濁点付き）", "〻": "二の字点", "〼": "ます記号", "〽": "庵点",
    "゛": "濁点", "゜": "半濁点", "ゝ": "平仮名繰返し記号", "ゞ": "平仮名繰返し記号（濁点）", "ゟ": "より（合字）",
    "゠": "二重ハイフン", "・": "中点", "ー": "長音記号", "ヽ": "片仮名繰返し記号", "ヾ": "片仮名繰返し記号（濁点）",
    "ヿ": "コト（合字）", "\u3099": "濁点（結合文字）", "\u309a": "半濁点（結合文字）",
    "〃": "同じく記号", "仝": "同上記号", "〴": "くの字点上（濁点）", "〵": "くの字点下",
    "～": "全角チルダ", "￥": "全角円記号", "￠": "全角セント記号", "￡": "全角ポンド記号", "￢": "全角否定",
    "￣": "全角オーバーライン", "￤": "全角破断線", "￦": "全角ウォン記号", "･": "半角中点", "ｰ": "半角長音記号",
    "｡": "半角句点", "｢": "半角始めかぎ括弧", "｣": "半角終わりかぎ括弧", "､": "半角読点", "ﾞ": "半角濁点",
    "ﾟ": "半角半濁点", "\ufffd": "置換文字", "\ufffc": "オブジェクト置換文字",
    "\t": "水平タブ", "\n": "改行（LF）", "\r": "復帰（CR）", "\u001b": "エスケープ", "\u007f": "削除（DEL）",
    "ƒ": "フック付きラテン小文字f（フロリン記号）", "ß": "エスツェット", "ẞ": "大文字エスツェット",
    "ı": "点なしラテン小文字i", "ȷ": "点なしラテン小文字j", "ə": "シュワー", "Ə": "大文字シュワー",
    "ŉ": "アポストロフィー付きラテン小文字n", "ĸ": "ラテン小文字クラ", "ſ": "長いs",
}

# ---------------------------------------------------------------------------------------------------------
# 2. CLDR annotation names
def cldr(path):
    text = (src / path).read_text(encoding="utf8")
    return {m.group(1): m.group(2).strip() for m in
            re.finditer(r'<annotation cp="([^"]+)" type="tts">([^<]+)</annotation>', text)}

def unescape(s):
    return s.replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", '"')

CLDR = {}
for path in ("ja_derived.xml", "ja.xml"):
    for k, v in cldr(path).items():
        CLDR[unescape(k)] = unescape(v)

# ---------------------------------------------------------------------------------------------------------
# 3. Rules
MARKS = {
    "ACUTE": "アキュート", "GRAVE": "グレーブ", "CIRCUMFLEX": "サーカムフレックス", "TILDE": "チルダ",
    "DIAERESIS": "ダイエレシス", "RING ABOVE": "上リング", "RING BELOW": "下リング", "CEDILLA": "セディラ",
    "CARON": "キャロン", "MACRON": "マクロン", "BREVE": "ブリーブ", "OGONEK": "オゴネク",
    "DOT ABOVE": "上ドット", "DOT BELOW": "下ドット", "DOUBLE ACUTE": "ダブルアキュート",
    "STROKE": "ストローク", "HOOK": "フック", "HOOK ABOVE": "上フック", "HORN": "ホーン",
    "COMMA BELOW": "下コンマ", "COMMA ABOVE": "上コンマ", "DOUBLE GRAVE": "ダブルグレーブ",
    "INVERTED BREVE": "逆ブリーブ", "LINE BELOW": "下線", "MIDDLE DOT": "中点", "BAR": "横棒",
    "DIAERESIS BELOW": "下ダイエレシス", "CIRCUMFLEX BELOW": "下サーカムフレックス",
    "TILDE BELOW": "下チルダ", "BREVE BELOW": "下ブリーブ", "MACRON BELOW": "下マクロン",
    "TAIL": "尾", "PALATAL HOOK": "口蓋化フック", "RETROFLEX HOOK": "そり舌フック", "LONG STROKE OVERLAY": "長いストローク",
    "DIAGONAL STROKE": "斜めストローク", "CURL": "カール", "SWASH TAIL": "スワッシュの尾", "TOPBAR": "上の横棒",
    "TONOS": "トノス", "DIALYTIKA": "ディアリティカ", "DIALYTIKA AND TONOS": None, "PSILI": "無気記号",
    "DASIA": "有気記号", "VARIA": "ヴァリア", "OXIA": "オクシア", "PERISPOMENI": "ペリスポメニ",
    "YPOGEGRAMMENI": "下書きのイオタ", "PROSGEGRAMMENI": "横書きのイオタ", "VRACHY": "ヴラヒ",
    "DESCENDER": "ディセンダー", "UPTURN": "上向きの鉤", "VERTICAL STROKE": "縦ストローク",
}
LATIN_NAMED = {
    "AE": "AE", "OE": "OE", "ETH": "エズ", "THORN": "ソーン", "SHARP S": "エスツェット", "ENG": "エング",
    "ESH": "エッシュ", "EZH": "エッジュ", "SCHWA": "シュワー", "DOTLESS I": "点なしi", "DOTLESS J": "点なしj",
    "LONG S": "長いs", "OPEN E": "開いたe", "OPEN O": "開いたo", "WYNN": "ウィン", "YOGH": "ヨッホ",
    "GLOTTAL STOP": "声門閉鎖音", "ALPHA": "アルファ", "GAMMA": "ガンマ", "IOTA": "イオタ", "UPSILON": "ウプシロン",
    "DZ": "DZ", "LJ": "LJ", "NJ": "NJ", "IJ": "IJ", "KRA": "クラ", "TURNED E": "逆さe", "TURNED A": "逆さa",
    "TURNED M": "逆さm", "TURNED R": "逆さr", "TURNED V": "逆さv", "TURNED W": "逆さw", "TURNED Y": "逆さy",
    "TURNED H": "逆さh", "AFRICAN D": "アフリカのD",
}
GREEK = {
    "ALPHA": "アルファ", "BETA": "ベータ", "GAMMA": "ガンマ", "DELTA": "デルタ", "EPSILON": "イプシロン",
    "ZETA": "ゼータ", "ETA": "イータ", "THETA": "シータ", "IOTA": "イオタ", "KAPPA": "カッパ", "LAMDA": "ラムダ",
    "MU": "ミュー", "NU": "ニュー", "XI": "クサイ", "OMICRON": "オミクロン", "PI": "パイ", "RHO": "ロー",
    "SIGMA": "シグマ", "FINAL SIGMA": "語末形シグマ", "TAU": "タウ", "UPSILON": "ウプシロン", "PHI": "ファイ",
    "CHI": "カイ", "PSI": "プサイ", "OMEGA": "オメガ", "DIGAMMA": "ディガンマ", "STIGMA": "スティグマ",
    "KOPPA": "コッパ", "SAMPI": "サンピ", "HETA": "ヘータ", "SAN": "サン", "SHO": "ショー",
}
CYRILLIC = {
    "A": "アー", "BE": "ベー", "VE": "ヴェー", "GHE": "ゲー", "DE": "デー", "IE": "イェー", "IO": "ヨー",
    "ZHE": "ジェー", "ZE": "ゼー", "I": "イー", "SHORT I": "イー・クラトコエ", "KA": "カー", "EL": "エル",
    "EM": "エム", "EN": "エヌ", "O": "オー", "PE": "ペー", "ER": "エル（р）", "ES": "エス", "TE": "テー",
    "U": "ウー", "EF": "エフ", "HA": "ハー", "TSE": "ツェー", "CHE": "チェー", "SHA": "シャー",
    "SHCHA": "シチャー", "HARD SIGN": "硬音記号", "YERU": "ウィ", "SOFT SIGN": "軟音記号", "E": "エー",
    "YU": "ユー", "YA": "ヤー", "UKRAINIAN IE": "ウクライナ語のイェー", "YI": "イー（ї）",
    "BYELORUSSIAN-UKRAINIAN I": "ベラルーシ・ウクライナ語のイー", "GHE WITH UPTURN": None, "DJE": "ジェ（ђ）",
    "GJE": "ギェ", "DZE": "ゼ（ѕ）", "JE": "イェ（ј）", "LJE": "リェ", "NJE": "ニェ", "TSHE": "チェ（ћ）",
    "KJE": "キェ", "SHORT U": "短いウー", "DZHE": "ジェ（џ）", "YAT": "ヤチ", "FITA": "フィタ", "IZHITSA": "イジツァ",
}
DIGITS = "ZERO ONE TWO THREE FOUR FIVE SIX SEVEN EIGHT NINE".split()

def marks(tail):
    """' WITH A AND B' → 'A・B付き', or None when a mark is unknown."""
    if not tail:
        return ""
    if tail in MARKS and MARKS[tail]:
        return MARKS[tail] + "付き"
    parts = [p.strip() for p in tail.split(" AND ")]
    out = []
    for p in parts:
        j = MARKS.get(p)
        if not j:
            return None
        out.append(j)
    return "・".join(out) + "付き"

def rule(cp):
    n = names[cp]
    ch = chr(cp)
    m = re.fullmatch(r"LATIN (CAPITAL|SMALL) LETTER (.+?)(?: WITH (.+))?", n)
    if m:
        case = "大文字" if m.group(1) == "CAPITAL" else "小文字"
        letter, tail = m.group(2), m.group(3)
        if len(letter) == 1:
            base = letter if m.group(1) == "CAPITAL" else letter.lower()
        else:
            base = LATIN_NAMED.get(letter)
            if not base:
                return None
        mk = marks(tail)
        return None if mk is None else f"{mk}ラテン{case}{base}"
    m = re.fullmatch(r"LATIN SMALL LETTER CAPITAL ([A-Z])|LATIN LETTER SMALL CAPITAL ([A-Z])", n)
    if m:
        return "ラテン小型大文字" + (m.group(1) or m.group(2))
    m = re.fullmatch(r"GREEK (CAPITAL|SMALL) LETTER (.+?)(?: WITH (.+))?", n)
    if m:
        case = "大文字" if m.group(1) == "CAPITAL" else "小文字"
        base = GREEK.get(m.group(2))
        mk = marks(m.group(3))
        return None if not base or mk is None else f"{mk}ギリシャ{case}{base}"
    m = re.fullmatch(r"CYRILLIC (CAPITAL|SMALL) LETTER (.+)", n)
    if m:
        case = "大文字" if m.group(1) == "CAPITAL" else "小文字"
        base = CYRILLIC.get(m.group(2))
        return f"キリル{case}{base}" if base else None
    m = re.fullmatch(r"(HIRAGANA|KATAKANA) LETTER (SMALL )?[A-Z]+", n)
    if m:
        kind = "平仮名" if m.group(1) == "HIRAGANA" else "片仮名"
        return ("小書き" if m.group(2) else "") + f"{kind}「{ch}」"
    m = re.fullmatch(r"HALFWIDTH KATAKANA LETTER (SMALL )?[A-Z]+", n)
    if m:
        return "半角" + ("小書き" if m.group(1) else "") + f"片仮名「{ch}」"
    m = re.fullmatch(r"DIGIT (\w+)", n)
    if m and m.group(1) in DIGITS:
        return f"数字{DIGITS.index(m.group(1))}"
    m = re.fullmatch(r"COMBINING (.+?)(?: ACCENT)?", n)
    if m and MARKS.get(m.group(1)):
        return MARKS[m.group(1)] + "（結合文字）"
    m = re.fullmatch(r"CJK COMPATIBILITY IDEOGRAPH-[0-9A-F]+", n)
    if m:
        return "CJK互換漢字"
    return None

SHAPES = {
    "wide": "全角{}", "narrow": "半角{}", "super": "上付き{}", "sub": "下付き{}", "circle": "丸囲み{}",
    "small": "小字形{}", "vertical": "縦書き用{}", "square": "組文字{}", "fraction": "分数{}",
    "font": "{}（字形の異体）", "noBreak": "{}（改行禁止）", "initial": "{}（語頭形）", "medial": "{}（語中形）",
    "final": "{}（語末形）", "isolated": "{}（独立形）",
}

result = {}

def name_of(text):
    if text in result:
        return result[text]
    if text in HAND:
        return HAND[text]
    if text in CLDR:
        return CLDR[text]
    if len(text) == 1 and ord(text) in names:
        return rule(ord(text))
    return None

# first pass: everything that does not lean on another name
for text in list(HAND) + list(CLDR):
    result[text] = name_of(text)
for cp in names:
    ch = chr(cp)
    if ch not in result:
        r = rule(cp)
        if r:
            result[ch] = r

# second pass: variants named after what they are a variant of
def plain(seq):
    """The Japanese name of a decomposition target, or the target itself when it is plain text."""
    text = "".join(chr(c) for c in seq)
    if text in result and result[text]:
        return result[text]
    if all(unicodedata.category(chr(c))[0] in "LN" or 0x20 < c < 0x7f for c in seq) and len(text) <= 6:
        return "「" + text + "」"
    return None

for _ in range(2):
    for cp, (tag, seq) in decomp.items():
        ch = chr(cp)
        if result.get(ch):
            continue
        n = names[cp]
        if tag == "compat" and n.startswith("PARENTHESIZED") and len(seq) >= 3:
            inner = plain(seq[1:-1])
            if inner:
                result[ch] = "括弧付き" + inner
            continue
        if tag == "fraction":
            result[ch] = "分数" + "".join(chr(c) for c in seq).replace("\u2044", "/")
            continue
        if tag == "compat" and "LIGATURE" in n and all(unicodedata.category(chr(c))[0] == "L" for c in seq):
            result[ch] = "合字「" + "".join(chr(c) for c in seq) + "」"
            continue
        if tag in SHAPES:
            base = plain(seq)
            if base:
                result[ch] = SHAPES[tag].format(base)

result = {k: v for k, v in result.items() if v}
lines = [f"{k}\t{v}" for k, v in sorted(result.items()) if "\t" not in k and "\n" not in k and "\r" not in k]
# control characters cannot stand in a line of their own: write them as \uXXXX
for k in ("\t", "\n", "\r"):
    if k in result:
        lines.append(f"\\u{ord(k):04X}\t{result[k]}")
out.mkdir(parents=True, exist_ok=True)
(out / "names_ja.tsv").write_text("\n".join(lines) + "\n", encoding="utf8")

# ---------------------------------------------------------------------------------------------------------
# Kanji readings
kanji = []
for line in (src / "Unihan_Readings.txt").read_text(encoding="utf8").splitlines():
    f = line.split("\t")
    if len(f) == 3 and f[1] == "kJapanese":
        kanji.append((int(f[0][2:], 16), f[2].strip()))
kanji.sort()
(out / "kanji_ja.tsv").write_text("".join(f"{cp:X}\t{r}\n" for cp, r in kanji), encoding="utf8")

# ---------------------------------------------------------------------------------------------------------
# Block names
def scripts(path):
    text = (src / path).read_text(encoding="utf8")
    return {m.group(1): unescape(m.group(2)) for m in
            re.finditer(r'<script type="([A-Za-z]+)">([^<]+)</script>', text)}

en_scripts, ja_scripts = scripts("main_en.xml"), scripts("main_ja.xml")
SCRIPT_JA = {en.lower(): ja_scripts[code] for code, en in en_scripts.items() if code in ja_scripts}
ALIAS = {
    "bengali": "Beng", "oriya": "Orya", "mandaic": "Mand", "tai tham": "Lana", "saurashtra": "Saur",
    "meetei mayek": "Mtei", "osage": "Osge", "elbasan": "Elba", "caucasian albanian": "Aghb",
    "old turkic": "Orkh", "hanifi rohingya": "Rohg", "old sogdian": "Sogo", "sogdian": "Sogd", "newa": "Newa",
    "modi": "Modi", "ahom": "Ahom", "nushu": "Nshu", "duployan": "Dupl", "mende kikakui": "Mend",
    "mahajani": "Mahj", "multani": "Mult", "warang citi": "Wara", "zanabazar square": "Zanb",
    "soyombo": "Soyo", "pau cin hau": "Pauc", "bhaiksuki": "Bhks", "marchen": "Marc", "masaram gondi": "Gonm",
    "gunjala gondi": "Gong", "makasar": "Maka", "medefaidrin": "Medf", "nyiakeng puachue hmong": "Hmnp",
    "wancho": "Wcho", "hatran": "Hatr", "yezidi": "Yezi", "chorasmian": "Chrs", "elymaic": "Elym",
    "dogra": "Dogr", "dives akuru": "Diak", "nandinagari": "Nand", "khitan small script": "Kits",
    "old uyghur": "Ougr", "vithkuqi": "Vith", "toto": "Toto", "tangsa": "Tnsa", "cypro-minoan": "Cpmn",
    "kawi": "Kawi", "nag mundari": "Nagm", "meroitic hieroglyphs": "Mero",
}
SCRIPT_JA.update({k: ja_scripts[v] for k, v in ALIAS.items() if v in ja_scripts})
SCRIPT_JA.update({
    "latin": "ラテン文字", "greek": "ギリシャ文字", "cyrillic": "キリル文字", "hangul": "ハングル",
    "nko": "ンコ文字", "phags-pa": "パスパ文字", "kana": "仮名", "hiragana": "平仮名", "katakana": "片仮名",
    "yi": "彝文字", "lisu": "リス文字", "miao": "ミャオ文字", "old italic": "古イタリア文字",
    "myanmar": "ミャンマー文字", "ethiopic": "エチオピア文字", "canadian aboriginal": "カナダ先住民音節文字",
    "unified canadian aboriginal syllabics": "統合カナダ先住民音節文字", "georgian": "ジョージア文字",
    "hangul jamo": "ハングル字母", "arabic": "アラビア文字", "hebrew": "ヘブライ文字", "syriac": "シリア文字",
    "sinhala": "シンハラ文字", "ol chiki": "オルチキ文字", "tai le": "タイ・ルー文字（徳宏）",
    "new tai lue": "新タイ・ルー文字", "linear b": "線文字B", "linear a": "線文字A",
    "cuneiform": "楔形文字", "egyptian hieroglyphs": "エジプト聖刻文字", "anatolian hieroglyphs": "アナトリア聖刻文字",
    "sutton signwriting": "サットン手話表記", "braille patterns": "点字", "cjk": "CJK",
})
BLOCK_JA = {
    "Basic Latin": "基本ラテン文字", "Latin-1 Supplement": "ラテン1補助", "IPA Extensions": "IPA拡張",
    "Spacing Modifier Letters": "前進を伴う修飾文字", "Combining Diacritical Marks": "ダイアクリティカルマーク（結合文字）",
    "Combining Diacritical Marks Extended": "ダイアクリティカルマーク（結合文字）拡張",
    "Combining Diacritical Marks Supplement": "ダイアクリティカルマーク（結合文字）補助",
    "Combining Diacritical Marks for Symbols": "記号用ダイアクリティカルマーク（結合文字）",
    "Combining Half Marks": "半記号（結合文字）", "Greek and Coptic": "ギリシャ文字及びコプト文字",
    "Phonetic Extensions": "音声記号拡張", "Phonetic Extensions Supplement": "音声記号拡張補助",
    "General Punctuation": "一般句読点", "Supplemental Punctuation": "補助句読点",
    "Superscripts and Subscripts": "上付き・下付き", "Currency Symbols": "通貨記号",
    "Letterlike Symbols": "文字様記号", "Number Forms": "数字に準じるもの", "Arrows": "矢印",
    "Supplemental Arrows-A": "補助矢印A", "Supplemental Arrows-B": "補助矢印B", "Supplemental Arrows-C": "補助矢印C",
    "Miscellaneous Symbols and Arrows": "その他の記号及び矢印", "Mathematical Operators": "数学記号",
    "Supplemental Mathematical Operators": "補助数学記号", "Miscellaneous Mathematical Symbols-A": "その他の数学記号A",
    "Miscellaneous Mathematical Symbols-B": "その他の数学記号B", "Mathematical Alphanumeric Symbols": "数学用英数字記号",
    "Miscellaneous Technical": "その他の技術用記号", "Control Pictures": "制御機能用記号",
    "Optical Character Recognition": "光学的文字認識（OCR）", "Enclosed Alphanumerics": "囲み英数字",
    "Enclosed Alphanumeric Supplement": "囲み英数字補助", "Box Drawing": "罫線素片", "Block Elements": "ブロック要素",
    "Geometric Shapes": "幾何学模様", "Geometric Shapes Extended": "幾何学模様拡張",
    "Miscellaneous Symbols": "その他の記号", "Dingbats": "装飾記号", "Ornamental Dingbats": "装飾用絵記号",
    "Braille Patterns": "点字図形", "CJK Radicals Supplement": "CJK部首補助", "Kangxi Radicals": "康熙部首",
    "Ideographic Description Characters": "漢字構成記述文字", "CJK Symbols and Punctuation": "CJKの記号及び句読点",
    "Hiragana": "平仮名", "Katakana": "片仮名", "Katakana Phonetic Extensions": "片仮名拡張",
    "Kana Supplement": "仮名補助", "Kana Extended-A": "仮名拡張A", "Kana Extended-B": "仮名拡張B",
    "Small Kana Extension": "小書き仮名拡張", "Bopomofo": "注音字母", "Bopomofo Extended": "注音字母拡張",
    "Hangul Compatibility Jamo": "ハングル互換字母", "Hangul Syllables": "ハングル音節文字",
    "Hangul Jamo": "ハングル字母", "Hangul Jamo Extended-A": "ハングル字母拡張A",
    "Hangul Jamo Extended-B": "ハングル字母拡張B", "Kanbun": "漢文用記号", "CJK Strokes": "CJKの筆画",
    "Enclosed CJK Letters and Months": "囲みCJK文字・月", "CJK Compatibility": "CJK互換用文字",
    "CJK Unified Ideographs": "CJK統合漢字", "CJK Compatibility Ideographs": "CJK互換漢字",
    "CJK Compatibility Ideographs Supplement": "CJK互換漢字補助", "CJK Compatibility Forms": "CJK互換形",
    "Yijing Hexagram Symbols": "易経記号", "Private Use Area": "私用領域",
    "Supplementary Private Use Area-A": "補助私用領域A", "Supplementary Private Use Area-B": "補助私用領域B",
    "High Surrogates": "上位代用符号位置", "High Private Use Surrogates": "上位私用代用符号位置",
    "Low Surrogates": "下位代用符号位置", "Alphabetic Presentation Forms": "アルファベット表示形",
    "Arabic Presentation Forms-A": "アラビア表示形A", "Arabic Presentation Forms-B": "アラビア表示形B",
    "Variation Selectors": "字形選択子", "Variation Selectors Supplement": "字形選択子補助",
    "Vertical Forms": "縦書き形", "Small Form Variants": "小字形", "Halfwidth and Fullwidth Forms": "半角・全角形",
    "Specials": "特殊用途文字", "Tags": "タグ", "Emoticons": "顔文字",
    "Miscellaneous Symbols and Pictographs": "その他の記号及び絵記号",
    "Supplemental Symbols and Pictographs": "補助記号及び絵記号", "Symbols and Pictographs Extended-A": "記号及び絵記号拡張A",
    "Transport and Map Symbols": "交通及び地図の記号", "Alchemical Symbols": "錬金術記号",
    "Enclosed Ideographic Supplement": "囲み漢字補助", "Mahjong Tiles": "麻雀牌", "Domino Tiles": "ドミノ牌",
    "Playing Cards": "トランプ", "Chess Symbols": "チェス記号", "Musical Symbols": "音楽記号",
    "Byzantine Musical Symbols": "ビザンチン音楽記号", "Ancient Greek Musical Notation": "古代ギリシャ音符記号",
    "Ancient Greek Numbers": "古代ギリシャ数字", "Ancient Symbols": "古代記号", "Tai Xuan Jing Symbols": "太玄経記号",
    "Counting Rod Numerals": "算木", "Symbols for Legacy Computing": "レガシーコンピューター用記号",
    "Symbols for Legacy Computing Supplement": "レガシーコンピューター用記号補助",
    "Modifier Tone Letters": "声調修飾文字", "Common Indic Number Forms": "共通インド数字に準じるもの",
    "Shorthand Format Controls": "速記書式制御記号", "Ideographic Symbols and Punctuation": "漢字の記号及び句読点",
    "Znamenny Musical Notation": "ズナメニ音楽記号", "Rumi Numeral Symbols": "ルーミー数字記号",
    "Indic Siyaq Numbers": "インド・スィヤーク数字", "Ottoman Siyaq Numbers": "オスマン・スィヤーク数字",
    "Mayan Numerals": "マヤ数字", "Kaktovik Numerals": "カクトビク数字", "Coptic Epact Numbers": "コプト・エパクト数字",
    "Sinhala Archaic Numbers": "シンハラ古代数字", "Cuneiform Numbers and Punctuation": "楔形文字の数字及び句読点",
    "Aegean Numbers": "エーゲ数字", "Phaistos Disc": "ファイストスの円盤", "Vedic Extensions": "ヴェーダ拡張",
    "Arabic Mathematical Alphabetic Symbols": "アラビア数学用文字記号", "Latin Extended Additional": "ラテン文字拡張追加",
    "Miscellaneous Symbols Supplement": "その他の記号補助",
}
SUFFIX = [
    (r" Extended-([A-Z])$", r"拡張\1"), (r" Extension ([A-Z])$", r"拡張\1"), (r" Extended$", "拡張"),
    (r" Extensions$", "拡張"), (r" Supplement$", "補助"), (r" Supplement-([A-Z])$", r"補助\1"),
    (r" Components$", "構成要素"), (r" Syllabary$", "音節文字"), (r" Ideograms$", "表意文字"),
    (r" Numbers$", "数字"), (r" Numerals$", "数字"), (r" Symbols$", "記号"), (r" Format Controls$", "書式制御記号"),
    (r" Radicals$", "部首"), (r" Syllables$", "音節文字"), (r" Sup$", "補助"),
]

def block_ja(name):
    if name in BLOCK_JA:
        return BLOCK_JA[name]
    base, tail = name, ""
    for _ in range(3):
        for pat, rep in SUFFIX:
            m = re.search(pat, base)
            if m:
                tail = m.expand(rep) + tail
                base = base[:m.start()]
                break
        else:
            break
    if base in BLOCK_JA:
        return BLOCK_JA[base] + tail
    j = SCRIPT_JA.get(base.lower())
    return j + tail if j else ""

blocks = []
for line in (src / "Blocks.txt").read_text(encoding="utf8").splitlines():
    m = re.match(r"[0-9A-F]+\.\.[0-9A-F]+; (.+)", line)
    if m:
        name = m.group(1).strip()
        blocks.append((re.sub(r"[^a-z0-9]", "", name.lower()), name, block_ja(name)))
(out / "blocks_ja.tsv").write_text("".join("\t".join(b) + "\n" for b in sorted(blocks)), encoding="utf8")

# ---------------------------------------------------------------------------------------------------------
# Lookalikes: the confusables of UTS #39, as sets of single code points. A source and its prototype look
# alike; so do all sources of one prototype. Sequences (a source or prototype of several code points) are left
# out — the card describes one character.
classes = {}
for line in (src / "confusables.txt").read_text(encoding="utf-8-sig").splitlines():
    line = line.split("#")[0]
    f = [x.strip() for x in line.split(";")]
    if len(f) < 2 or not f[0] or " " in f[0] or " " in f[1]:
        continue
    source, proto = int(f[0], 16), int(f[1], 16)
    classes.setdefault(proto, {proto}).add(source)
sets = sorted(sorted(c) for c in classes.values() if len(c) > 1)
(out / "lookalikes.tsv").write_text(
    "".join(" ".join(f"{cp:X}" for cp in c) + "\n" for c in sets), encoding="utf8")
print(f"lookalikes.tsv {len(sets)} sets, {sum(len(c) for c in sets)} characters")

# ---------------------------------------------------------------------------------------------------------
single = sum(1 for k in result if len(k) == 1)
print(f"names_ja.tsv   {len(lines)} entries ({single} single code points, {len(lines) - single} sequences)")
print(f"   hand {len(HAND)}, CLDR {len(CLDR)}")
print(f"kanji_ja.tsv   {len(kanji)} entries")
missing = [b[1] for b in blocks if not b[2]]
print(f"blocks_ja.tsv  {len(blocks)} blocks, {len(blocks) - len(missing)} with a Japanese name")
if "-v" in sys.argv:
    print("blocks without one:", "; ".join(missing))
