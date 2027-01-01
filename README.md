<div align="center">

<img src="app/src/main/ic_launcher-playstore.png" width="120" alt="白い熊 kxkb app icon" />

# 白い熊 kxkb

**An offline, privacy-respecting keyboard — supercharged for power users.**

A true-**FLOSS** keyboard for Android (GPL-3.0), developed on its own: fully offline Whisper
voice input, cluster-word prediction in any language, a per-geometry look-and-theme system, live
on-keyboard resizing, an instant spacebar switcher, a curated multi-layout roster
(QWERTY/QWERTZ/ЯВЕРТЫ + cluster and compass layouts), a FUTO-style candidate line, and walk
capture — sentences spoken outside with the screen off, reviewed at home.

Installs **side-by-side** with any other keyboard (package `shiroikuma.kxkb`).

**📥 Latest release: [`1.6.1+002`](https://github.com/ShiroiKuma0/shiroikuma-kxkb/releases/latest)** — [all releases & APK downloads »](https://github.com/ShiroiKuma0/shiroikuma-kxkb/releases)

</div>

---

## 🔮 Cluster-word prediction — in any language

Type whole words on **multi-letter cluster keys** and let the keyboard figure out the word you
meant. A constrained walk over the dictionary trie, with **accent-folding**, makes
prediction work even for languages with **no neural model and lots of diacritics** (Czech, Russian,
…). Each tap is ambiguous over a small band of letters; the keyboard enumerates every dictionary
word consistent with what you tapped and ranks them by frequency.

- **Space commits** the highlighted candidate — both the word you’re typing *and* the next-word
  (bigram) prediction.
- **The word before decides** between words on the same taps — “Show me”, not “Show we”; “Let’s
  go”, but “What do”. Your own word pairs come first, in every language; a table of English rules
  covers the rest. Pairs respect punctuation: after “it.” the row offers how you begin a sentence.
- **Tab cycles** the highlight across the candidates the bar is showing; **long-press Space**
  inserts a literal space when you don’t want the prediction.
- **Your words keep their capital**: “Jiyūsagyōban” is never offered as “jiyūsagyōban”. Where a word lives
  in both cases, both are offered, and the word before decides which leads — “speak Polish”, “to polish”.
- A **▾ expandable pane** opens a scrollable grid of the full long tail (tens of candidates).

---

## ↺ One tap corrects a word — and what was learned from it

Different words share the same taps, so fast typing sometimes commits “it” where you meant “in”. A
**correction strip** above the suggestion bar keeps your last words in view with their rivals:

- **One tap fixes the text** a word or two later, without moving the cursor; **↺** undoes it.
- **The learning is corrected too**: the wrong word loses what it had just gained, the right one gains it
  together with its neighbours — so each correction makes the next mistake less likely.
- **A double vibration** tells you that a word looks wrong, even when you are not watching the text. It
  learns from your own word pairs as you type, in every language.
- **Slips stay letters**: within a word, a number or a mark takes a clear swipe, and overlapping presses
  are entered in the order you made them.

---

## 🎙 Offline voice input — Whisper on the mic key

Dictate in any keyboard language with **OpenAI's Whisper running entirely on the phone** (the
[whisperIMEplus](https://github.com/woheller69/whisperIMEplus) ONNX engine). The keyboard has **no
internet permission** — nothing you type or say can leave the device — so a guided settings page
walks the one-time setup: your browser downloads the model, the page imports it, done.

- **Tap the mic** (it replaced the right Shift) to dictate; **continuous mode** commits sentence by
  sentence at your natural pauses while the mic keeps listening — recognition runs in parallel, so
  nothing said during a decode is lost. Beeps confirm each committed sentence and the session end.
- **Dictation follows the keyboard language**; **long-press the mic** to quick-flip to the pair's
  other language (Czech ⇄ English and friends), announced right in the candidate line.
- The model loads on first press (overlapping your speaking) and unloads after a minute idle.

---

## 🧠 Dictation that learns from you — privately

Every dictated sentence is **reviewed in the suggestion strip**: all its words, with the ones the
recogniser was unsure of in red, words not in your dictionary in orange. **Tap any word** — on the
strip or in the text — and the correction box opens on it; **◂ / ▸** pull neighbouring words in when
several misheard words should be one. Fix a word by ordinary typing and that counts too. **✓** (or
the next dictation) accepts the rest.

- **A correction you made once is applied automatically from then on** — shown blue, one tap
  away from **↺** if it was wrong this time.
- **Every correction is kept with the recording of its sentence** in a private voice corpus on the
  phone: listen, delete, back it up — material for fine-tuning a personal model later.
- **The recogniser leans towards your words** — your dictionary, your corrections, the words you
  usually type next — using the model's own token table.
- **Spoken punctuation** (*čárka, tečka, otazník, nový řádek…*; *“doslova tečka”* for the word) and
  the **Czech clause commas** Whisper leaves out.

---

## 🚶 Walk capture — talk outside, review at home

Collect spoken sentences on a walk **with the screen off and the phone in your pocket**: a physical-key
press marks each sentence, and nothing is transcribed out there — the recordings simply pile up.

At home the **Walk capture** page decodes them all behind a progress dialog, with everything the
keyboard has learned since behind the decode, and each sentence arrives with the **same marked words
as a dictation**: unsure in red, unknown in orange, replaced-by-an-earlier-correction in blue, and the
ones you fix here in green — four colours you can set yourself. Play the recording, tap a word to
correct it, **edit the punctuation** where the recogniser ended a sentence mid-breath, then send.

- **Each sentence is decoded in the language it was spoken in** — a pill on every row flips between
  English and čeština, and two pills mark a whole walk at once. That choice is what Whisper decodes
  with, what the marked words are judged against, and what the sentence is handed on with, so a walk
  spoken in two languages comes out right in both.
- **A sentence you keep teaches exactly what a dictation teaches** — the same corrections, the same
  confirmations, and its recording moves into the private voice corpus rather than being re-encoded.
- **A recording that is not one sentence is kept too** — save it as an **Opus OGG** into a directory you
  choose, named by when it was spoken and never written over, and **cut it into sentences** at its own
  pauses. An hour recorded by accident is an hour you can still use.
- **The buttons under a row are yours to arrange** — hold one and drag it, and the order you set is the
  order under every sentence on the page.
- **Nothing is lost and nothing is filed twice**: the recordings arrive through a verified door
  (checksum, format and length checked before they are taken in), and a reviewed sentence leaves the
  queue only once the other side says it holds it.
- Built for the [白い熊 自由作業盤](https://github.com/ShiroiKuma0/shiroikuma-jiyusagyoban) sentence
  workflow, which records the clips and files the finished sentences.

## 📝 Voice memos — transcribed here, corrected word by word

A voice memo recorded by [白い熊 自由作業盤](https://github.com/ShiroiKuma0/shiroikuma-jiyusagyoban) is
handed to the keyboard's recogniser, decoded under a notification and stored in the private voice
corpus. The transcript goes back as words — each with its mark, its confidence, its alternatives and
its place in time — so that 白い熊 MPV 拡張 can play the memo and correct it word by word.

- **Every correction teaches the keyboard exactly as its own review does** — replace, split, merge,
  insert and accept; the next dictation and the next memo are decoded with it.
- **The same file is the same memo**: asked again, it comes back with the corrections made so far,
  never as a fresh decoding.
- **Pieces of a few seconds**: the memo is decoded with the recogniser's own timestamps, so the
  phrases it marked say where each run of words lies in the recording.
- **Spoken in any of your languages**: the language is detected among the languages the keyboard has
  layouts for — one memo in English, the next in Czech or Japanese — and a memo can be decoded again
  in another one.
- **Words that lie on the speech**: each word is placed where a voice was heard, and breaks at the
  pauses; a Japanese sentence is cut into words that can be corrected one by one.
- **WAV, FLAC or Ogg Opus**, at any rate.
- **Forgotten on request**: the app that sent a memo can have it removed again — its entry, the
  audio kept for it and what it taught.
- **Alternatives where the recogniser was unsure** — the words you taught it that lie close, then the
  dictionary's — offered to the correcting app and, in its text field, on the keyboard's own
  candidate bar.
- **A double beep says “speak”, a triple beep “done”** on the mic key, at a loudness you set.

---

## ⌨️ New kinds of keys, and many layouts

Far more than one letter per button, and far more than two layouts per language:

- **Cluster keys** pack several letters into one key.
- **Compass / 8-way keys** flick in eight directions for extra characters — including a full
  **GNU** compass layout and Emacs-style modifier chords.
- **Column** layouts for compact one-letter-per-key typing.
- A **layout registry** designed for *many* layouts per language (cs / en / ru / ja / gnu), with
  **width variants** grouped by family and per-language active-layout memory.
- **Secondary characters** ride on the keys (top row, bottom row, the flick sides), each with its
  own font, weight, size, colour and spacing.

---

## 👆 Glide typing on the flat boards — and tap-to-fix

The 10/12-column boards type by **swiping** — accent-aware (swipe `dobry`, get **dobrý**), scoped
to the current language, tuned for the compact kxkb arrangements. And fixing what's already written
is one tap: **tap any word** for correction candidates in the bar, or hit the **✎ chip** to edit it
letter-by-letter in an in-keyboard editor with a real caret — no prediction interference — then
commit it back over the word. Long-press any candidate to edit or ban it, and browse everything the
keyboard has learned in the per-language **Learned words** page (registered words wear a ＋ pill).

---

## 🎨 Per-geometry look — theme every pixel

A bold **black-and-yellow, square-key** high-contrast look ships as the default. Everything is
adjustable and **saved per geometry** (portrait / landscape / folded-inner / folded-outer):

- Recolour the **keyboard, keys, key text, borders, the caps-lock Shift glyph and the suggestion
  bar** with a full **RGBA picker**.
- Choose fonts — **system, monospace or your own imported font files** — via a glyph picker.
- Tune **key height, width, corner radius, border width, label weight, font scale, horizontal /
  vertical key spacing** and the secondary-character formatting.
- A **logical settings page** (Geometry / Keyboard / Keys / Rows / Compass keys / Cluster keys /
  Suggestion bar) instead of a flat list.

---

## 📐 Resize and reshape it live

Drag hot-points **on the keyboard itself** — height, bottom-lift, width — and watch it change
**underneath your finger** in real time. Every change persists for that geometry. A see-through
bottom-lift lets the app show through the gap below the keys.

---

## 🌀 One swipe to switch

**Slide the spacebar in any direction** for an instant 3-column menu: quick **actions**
(open the kxkb settings, the languages list, all settings, the system keyboard chooser), your other
**active languages**, and the **layouts** available in the current language — release on an item to
pick it, release outside to dismiss.

---

## 🔒 It types before the phone is unlocked

Most keyboards are gone at the very moment you need one — the first unlock after a reboot. This one
is **Direct Boot aware**: it comes up on the lock screen, drawn tall and gapless with double-size
glyphs for fast PIN entry, while every credential-protected store (settings, learned words, the
database) stays untouched and locked.

**Pick which board that is** — a *Lock-screen keyboard* section in the 白い熊 kxkb settings offers
the bundled layouts, defaulting to **GNU QWERTY 10c**. The choice is kept in device-protected
storage so the lock screen can actually read it, and a pick that ever fails to resolve falls back to
the default and then to a built-in QWERTY: the PIN field is never left without a keyboard.

---

## 💾 Back it up — by hand or automatically

Everything settable — colours, layouts, learned words, the user dictionary, per-app memory — exports
to **one ZIP**, part by part, into a real directory you choose (no SAF hoops). Import merges rather than
wipes, so a restore never destroys what it didn’t cover.

The same export answers a **token-gated broadcast**, so an automation app can back the keyboard up
headlessly alongside every other app on the phone: one master switch (off until you turn it on), one
copyable token, real-count progress while it runs, and the written path and size reported back. The
keyboard tells the caller which categories start ticked, and a run in flight can be **cancelled** —
the half-written file is removed, so a stopped backup leaves the directory exactly as it found it.

And the word database itself is **never deleted by code**: it is probed before Room opens it, a file
that cannot be read is set aside under a dated name rather than wiped, whatever was set aside is
merged back the moment it can be read again, and a backup taken while the real database is not
available refuses the dictionary parts instead of exporting them empty. (The database is
encrypted with a real passphrase; one from an early version is re-encrypted on first sight.)

---

## 🗂 Files and sharing — in dialogs of its own

**One file dialog** opens and saves everything: backups, layouts, recordings, the voice model, fonts. Five
looks, the directories used last, and a **search through the subdirectories** by name, by tag or by regular
expression, with filters for kind, code, year and tag.

**One share dialog** replaces the system’s sheet: the apps as pills in **your own order**, the ones you never
use hidden, direct targets beside them. Hold a pill to give it **a name, an icon and a colour of your own** —
one of 25 glyphs, the icon of any app, or any picture. Fold the phone in the middle of it and everything
is still there.

---

## 🔎 Know every character — the Unicode card
Slide along a key’s long-press row and a card tells you exactly what you are about to type: the Unicode
name and code point, the Japanese name, the character in its cell, its width class, variants, case forms
and lookalikes. Slide up to hold it — then tap to enter, open a variant, copy the code in six notations,
or add the character to that key’s row for good. “＠” and “@” are never confused again.

---

## ✍️ Power-user touches

- **No three-language cap** — Czech, English, Russian and Japanese coexist, all active at once.
- **Per-app layout-language memory** — each app reopens in the language you last used there.
- **Code / no-prediction field mode** — auto-detected raw-input fields turn off prediction and
  auto-caps, plus a manual toggle.
- **A real `Tab` key** that emits `KEYCODE_TAB` for shell / editor completion.
- **Punctuation auto-spacing** — `word ` + `.` becomes `word. ` (eat the space, attach the mark,
  re-space) for `.` `,` `:` `;` `!` `?`.
- The spacebar shows the **current language’s native name** (English, 日本語, GNU, …).
- **Japanese conversion ranks nouns ahead of verb inflections** — the bundled reading table is
  flattened from Mozc, which files every conjugated form as its own entry carrying the verb’s cost,
  so すもう used to offer 住もう (“let’s live”) before 相撲. The paradigms are re-derived from the
  table and the inflections demoted, while dictionary forms and real nouns keep their rank.
- **App interface language** setting, independent of the phone locale.

---

## Licence and version

**白い熊 kxkb** is free software under the **[GNU GPL v3](LICENSE)**. It grew out of the code of
[Urik](https://github.com/urikdev/Urik) (Copyright © 2025 Urik Development, GPL-3.0).

The version is `<version>+<build>`, for example `1.6.1+002`: our own numbering, with a build counter
that starts again at `+000` on each new version. Development happens on the `custom` branch.

## Building

```bash
git clone https://github.com/ShiroiKuma0/shiroikuma-kxkb.git
cd shiroikuma-kxkb
export JAVA_HOME=/path/to/jdk-21 ANDROID_HOME=/path/to/android-sdk
./gradlew :app:assembleDebug      # fast debug build
./gradlew buildApk                # signed release build
```

Requirements: JDK 21, Android SDK 36, minSdk 26 (Android 8.0+). No NDK.

## Changelog

See **[CHANGELOG-shiroikuma.md](CHANGELOG-shiroikuma.md)** for the full, specific list of every change.
