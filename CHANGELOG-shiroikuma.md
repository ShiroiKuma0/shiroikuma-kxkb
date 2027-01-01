# Changelog

Every change of **白い熊 kxkb**, newest first. The version is `<version>+<NNN>`: the version number, and
the build counter in three digits, which rises with every build and starts again at `+000` on each new
version. (The numbering is our own since `1.0.0`; the entries before it carry the older `0.23.1` numbers.)

## 1.6.1+002 — 2027-01-01

### 白い熊 kxkb

Two repairs of the suggestion line. (Build 1.6.1+001 led here; it was not released.)

- **The quotation marks, “:@)” and both pairs of brackets always close the suggestion line.** With eight to
  eleven predicted words one or two of them went missing. All Czech and English layouts, and the other languages too.
- **No word is left out of the suggestion line that has room in it.** The line kept more free before the ▾ than the
  ▾ takes.

## 1.6.1+000 — 2027-01-01

### 白い熊 kxkb

Your words keep the capital you gave them, and files, directories and sharing have dialogs of our own.
(Builds 1.5.0+000 to 1.6.0+001 led here; none of them was released.)

- **An added word keeps its capital.** “Jiyūsagyōban”, once in the user dictionary, is never offered as
  “jiyūsagyōban”: not from the first taps, not in the next-word row, the expanded list, a swipe or the
  correction strip. The typing history is stored in lower case and used to be offered as it stood.
- **Words added in both cases are offered in both**, side by side, and the one chosen is the one written.
- **The word before decides which comes first.** Each choice is remembered with the word before it: “Polish”
  after “speak”, “polish” after “to”. Without such a memory the one written more often leads. The next-word
  row offers the spelling you use in that place, or both when you use both there.
- **At the beginning of a sentence** the two read the same and are shown once; that use counts for neither.
- **An ordinary word added only with a capital** (“Mate”) is offered in lower case too, in English and Czech.
  Names (“Praha”) are not. A long press on the lower-case one takes it off the bar for good.
- **An added lower-case word** now takes the capital at the beginning of a sentence.
- **One file dialog** for everything the keyboard saves, opens or keeps in a directory: backups, the layout
  library, recordings, the voice model, learned words, settings, fonts. Five looks, four orders, hidden files,
  the storages and the directories used last, a typed path, a new directory. It reopens where it stood after a fold.
- **Its search** goes through the subdirectories by name, by tags (“sumo -- 相撲”) or by regular expression,
  with filters for kind, code, year and tag.
- **Importing a backup** takes any backup of this keyboard, from any directory; files of other apps are dimmed.
- **The access to all files** is asked for at each start of the app while it is missing: “Grant” opens Android’s
  page for it, “Not now” asks again at the next start. The keyboard itself never asks, nor does a page that
  another app opened. The UI page shows whether it is granted, and a backup can be imported without it, through
  Android’s own picker.
- **One share dialog** in place of the system’s sheet, for a dictated sentence, a layout as YAML and the error
  log: the apps as pills, held and moved into your own order, hidden from their menu, and direct targets such as a
  paired device of 魔法絨毯.
- **Every pill of the share dialog can be edited**, from “Edit…” in the menu of a held pill: the name, the icon
  and the colour, with the pill as it will look above them.
- **Its icon** is the app’s own, one of 25 glyphs, the icon of any installed app, or any picture. Where the pill
  does not show its app’s icon, a small one at the lower right says where the item goes.
- **Its colour** changes the glyph; the frame and the text take it too where that is switched on. “…” opens a
  picker with swatches, three sliders and the colour code.
- **“Send to”** chooses another destination for a direct target; its place and its changes move along.
- **A protected contact** opens the editor first, with a note; nothing of it is kept without “Add”.
- **A dictated sentence** goes as text to a direct target that takes text, as a file to the others.
- **Folding the phone** leaves the share dialog, the editor and its pickers open, with everything entered so far.
- **The UI page** has the colours of both dialogs, and the tag list file the search reads.
- **In the backup:** the spellings travel with the word pairs; the looks, the order, the hidden apps, the direct
  targets and the changes to the pills travel with the colours. The database is now version 14 (one new table).

## 1.4.1+001 — 2026-12-30

### 白い熊 kxkb

The alarm learns from your typing, the learned word pairs are cleaned, and the start page is new.
(Builds 1.4.0+003 to 1.4.1+000 led here; none of them was released.)

- **The alarm uses your own word pairs.** The word that follows shows whether the last one was the wrong
  one of its same-tap rivals: “if the” buzzes where you nearly always write “of the”. A rival must have
  stood before that word at least 8 times, and 8 times as often as the typed word and any other rival.
  Each place joins as soon as it is clear and leaves when it no longer is, in every language. A word you
  picked yourself, or one that the word before asks for, stays quiet.
- **The learned pairs are cleaned, once.** Slips such as “need no” for “need to” go, as do doubled words and,
  in English and Czech, pairs of two words on the same taps (“we me”, “when what”), which an old fault had
  stored from a wrong word and its correction. Pairs people really write stay: “it in”, “it on”, “no to”.
  The database is now version 13. Restoring an older backup brings the deleted pairs back.
- **“nsa” is no longer an English word** of the dictionary; its taps spell “the”.
- **“I” is always a capital.** The Word pairs page shows “I” instead of “i”, and “i’m”, “i’ll”, “i’ve” and
  “i’d” are corrected with the curly apostrophe too.
- **A new start page.** Big tiles with a coloured icon, a title and a description: 白い熊 kxkb UI first, then
  the settings, Enable, Tips and About. Two to a row on a wide screen, one on a narrow one.
- **Tips in a black pull-up** with coloured icons, in place of the grey one behind the “i”. The tip about
  moving the cursor from the space bar is replaced by the space bar menu, which is what a slide opens.
- **One About.** The About page shows the same block as the kxkb UI page: package, version, build, times,
  author, licence and the source code. Urik’s copyright notice is on the licences page.
- **The “Test changes” field** of the settings pages is black in a yellow frame; it was a yellow slab with
  grey text. Pull-ups everywhere take the black ground of the theme.

## 1.4.0+002 — 2026-12-30

### 白い熊 kxkb

Mistakes of fast typing on the cluster boards: corrected with one tap, learned from, and fewer of them.
(1.4.0+000 brought the correction strip, 1.4.0+001 the end of numbers in words, 1.4.0+002 the fourth
fixed item; none of the three was released before.)

- **The correction strip.** On cluster boards a row above the suggestion bar shows the last words that
  have a rival on the same taps — “it → in · on”, “that → then · than”, Czech “být → byt”. One tap on the
  rival replaces the word in the text while the cursor stays at the end; “↺” undoes it.
- **A correction is learned as a whole.** It takes back what the wrong word had taught — its count and its
  pairs with the word before and after — and teaches the right one. The first correction counts as three
  typings; from the second in the same place the right word always leads there. Later typing can turn it
  round again.
- **Two more ways to correct.** Tapping the word in the text and choosing the rival, after which the cursor
  returns; and deleting the word and typing its rival.
- **An alarm for suspicious words.** Two long pulses, distinct from the key vibration, when a word looks
  like the wrong one of its rivals (“it the” for “in the”); the word stands out in the strip. It follows
  built-in English rules and your own corrections.
- **“its” / “it’s” and “were” / “we’re” by context.** The following words and your corrections decide;
  where nothing speaks for either, the contraction leads.
- **Settings.** kxkb UI → Rows → Correction strip: the strip and the alarm each have a switch, the strip its
  height (24–64 dp, default 36), the alarm its strength. The Keyboard editor can give a layout a strip
  height of its own, which wins.
- **Kept and backed up.** Corrections are stored in the encrypted database (now version 11) and are exported
  and imported together with the next-word predictions.
- **No more numbers in the middle of a word.** A finger that slipped about 3 mm while typing fast entered
  the number, mark or action of a cluster key instead of its letter. Within a word these now need a clear
  swipe up or down: at least 40 dp, at most 30° off vertical. The length is settable from 20 to 80 dp (kxkb
  UI → Cluster keys → Swipe length within a word). Outside a word, within a number and with the compass
  guide open, the short swipe works as before.
- **Overlapping presses no longer lose letters.** When the next key went down before the last was lifted,
  the first letter was dropped and the second key’s swipe was measured from the wrong finger, which could
  also give a number. Both keys are now entered in the order pressed, on every swipe key. A key pressed
  while the board redraws after a capital is kept too, where it overlapped the key before.
- **“:@)” is a fixed item of the candidate bar.** When the candidates do not all fit, the first line ends
  with the quotation marks of the language, “:@)”, “(…)” and “[…]” — each where the row contains it.
- **Next-word pairs are stored correctly.** A predicted word accepted without typing was paired with the
  word before the last one: after “They live”, accepting “in” taught “they → in”. It now teaches “live → in”.

### Upstream Urik

Nothing new: the base is unchanged, `v0.23.1-beta`.

## 1.3.3+002 — 2026-12-24

### 白い熊 kxkb

- **A new word is offered from the very next taps.** On a cluster board a word just learned (“AOD”, off
  the taps `aev` `(io` `gdy`) could stay out of the candidate row for up to five minutes when the same
  keys had been tapped shortly before: the row computed then was shown again. Every use of a word now
  discards the remembered rows, so new words and changed counts show at once.

## 1.3.3+001 — 2026-12-23

### 白い熊 kxkb

The Czech Cluster 9c layout is now the board 白い熊 had made of it on the phone.

- **Czech Cluster 9c takes the content of the own copy.** From the copy: the right-hand key of the
  bottom row is Shift again, where the microphone was; slide-up on “0” writes “〇” instead of showing
  the keyboard again; the numbers page has “℃” where “_” was; and two toolbar entries (the date
  template and “☺”) no longer carry a trailing space.
- **Esc, Ctrl and Meta as on the English Cluster 9c.** Ctrl: a tap opens the symbols page, slide-up
  arms Ctrl for the next key (“C-”), slide-down opens the number pad. The key under it is “Meta”, in
  place of the settings key: a tap opens the altGr page, slide-up arms Alt for the next key (“M-”).
  Esc and Tab no longer carry altGr on slide-up, which the Meta key now gives. The labels of the three
  keys are scaled to fit.
- **The copy goes.** On its first start the build removes the copy “Cluster 9c” from the own layouts,
  provided that it still is the board that was adopted — a copy changed since stays — and moves what
  was stored under it to the stock layout: the switcher sets of the open and the folded screen, the
  active layout, the per-app and per-geometry bindings and the per-app sizes, where the copy's size
  wins. The step runs once and leaves the English adoption of 1.2.3+003 alone.
- The folded variant (9c閉) is unchanged.

## 1.3.3+000 — 2026-12-22

### 白い熊 kxkb

One addition to the transcription of a recording for the sister apps (the automation door's `voice_*`
methods).

- **A memo can be forgotten.** The new method `voice_forget` (`utterance`), open to the same pinned
  callers as the other voice methods, removes a memo from the keyboard: its entry, the audio kept for
  it and — where the memo was corrected or accepted — its row in the voice corpus together with what it
  taught. The caller's own file is not touched; offered again, it is a new memo and is decoded afresh.
  The answer is `OK` with the utterance. Refused with `ERR:unknown_utterance` (also for a memo already
  forgotten), `ERR:not_done` while the memo is being decoded or waits its turn, and `ERR:unreadable`
  where the entry could not be deleted, in which case nothing is removed. Until now a memo, once
  transcribed, could only stay. 白い熊 自由作業盤 names the method in its contract document from
  1.5.0+003 (section 12).
- **The answers say what a memo was made from.** `voice_transcribe`, `voice_status`, `voice_correct`
  and `voice_accept` now carry `name` — the name the caller gave, otherwise the file's own — and, for a
  memo that came by path, `path`, in every state, so that a caller can tell its memos apart before it
  acts on one.
- **Checked on the phone** on 2026-12-22: fifteen test memos were forgotten one by one, and the fifteen
  real memos beside them answered utterance, revision, name and text exactly as before.

The test memos came from a comparison of Ogg Opus (32 kbit/s, 16 kHz mono) with FLAC on fifteen
recordings: Ogg is 35–41 % of the size, but its first decode takes 0.9–3.7 s longer and the text
differed by a word or two in six of fifteen, more often for the worse. Memos stay FLAC; the keyboard goes
on accepting WAV, FLAC and Ogg Opus alike.

### Upstream Urik

Nothing new: the base is unchanged, `v0.23.1-beta`.

## 1.3.2+001 — 2026-12-22

### 白い熊 kxkb

Builds 1.3.1+001 and 1.3.2+000 were delivered but never released; this section holds what they brought.
All of it concerns the transcription of a recording for the sister apps (the automation door's
`voice_*` methods).

- **Asking without decoding.** `voice_transcribe` with `find_only` = true only looks up the utterance
  a file already has — by path, size and time of writing, else by the SHA-256 of its content — and
  answers `ERR:unknown_utterance` where it has none. Nothing is copied, nothing enters the voice
  corpus, no decode starts and no model is needed, so 白い熊 MPV 拡張 can ask about every sound file it
  opens. A file handed over as a descriptor is now read from its first byte and put back there, so the
  same descriptor can be sent again.
- **The language of a memo is detected.** A memo sent without a language, or with `auto`, is no longer
  decoded in the language of the layout the keyboard happens to be on — English speech with a Japanese
  layout came out as Japanese text. The recogniser now detects the language on the memo's first piece,
  choosing only among the languages the keyboard has layouts for, and decodes the whole memo in it. The
  answer carries the detected language, how sure the detection was (`language_confidence`), and the
  list of the keyboard's languages with their names (`languages`). Dictation is unchanged.
- **Decode again.** `voice_transcribe` with `again` = true decodes a file that already has an utterance
  once more, from the start, in a given language or a newly detected one. The utterance keeps its id
  and its recording; its words, its pieces and its acceptance are discarded; its revision goes on
  rising and word ids are never used twice, so a caller still holding the old words is refused as
  stale. What the corrections made so far taught the keyboard stays taught.
- **Words lie on the speech.** The words of a piece used to share the piece's whole span by their
  lengths, pauses included. They are now spread only over the stretches where the speech detector
  heard a voice; where a pause lies close to a boundary between two words, the word before ends where
  the speech stops and the next begins where it starts again. A phrase mark of the recogniser that
  lies near a pause is moved onto it. The microphone's thump at the start of a recording — 90 ms that
  the detector takes for speech, the same sound in every memo — no longer carries the first word.
  Word times are still estimates: the recogniser gives none, and what its decoder believes about time
  between two words was measured and is unusable with this model.
- **Japanese is cut into words.** A Japanese phrase used to be one word, so nothing in it could be
  tapped or corrected alone. It is now cut where the writing shows a content word beginning — kanji,
  katakana, Latin letters or digits after hiragana, after を, after 、 and 。 — with particles and
  punctuation staying with the word before them: 「これも試してみます」 is これも / 試してみます. A stretch
  written in hiragana alone stays one word, and so does a kanji compound.
- **FLAC and Ogg Opus.** Beside the 16 kHz mono WAV, a memo may now be a FLAC, Opus in an Ogg, a WAV
  of another rate or channel count, or any other sound the phone can decode. It is brought to 16 kHz
  mono by the decode job and kept in that form in the voice corpus; FLAC and WAV come out identical to
  the bit. A file that holds no sound is refused at once as `ERR:format`.
- **A corrected memo is no longer “reviewed”.** After `voice_accept`, a change of the text — a new
  text for a word, a split, a merge, an insert, a delete — sets `reviewed` back to false; confirming a
  word leaves it. Before, only decoding again cleared it.

## 1.3.1+000 — 2026-12-22

### 白い熊 kxkb

Builds 1.3.0+000 and 1.3.0+001 were delivered but never released; this section holds what they brought.

- **Dictation: a start and an end signal.** With the beeps on, the mic key now answers with two beeps
  before the recorder opens — speak after the second; the signal is never in the recording. Three
  beeps sound at the moment the key asks for the end, no longer when the last sentence has been
  decoded; a session that silence ends still gets its three beeps then. The single beep keeps its
  meaning: the sentence is captured, keep talking. The signals hold in every mode, so the switch
  moved out of the continuous-dictation options.
- **Beep volume.** A slider beside the switch, 5–100 %; 100 % is the loudness the beeps had so far,
  and the default is 30 %.
- **Transcription of a recording for the sister apps.** Four new methods on the automation door —
  `voice_transcribe`, `voice_status`, `voice_correct`, `voice_accept` — let 白い熊 自由作業盤 hand over a
  voice memo (a 16 kHz mono WAV, by path or by descriptor) and 白い熊 MPV 拡張 correct its words one by
  one: replace, split, merge, insert, delete, accept. The recording is copied into the voice corpus at
  once, cut at pauses into pieces of at most 28 s and decoded under a notification; the same file
  always gives the same utterance with the corrections made so far. Every correction teaches the
  keyboard exactly as its own review does; a deleted word teaches nothing. Word times are estimated
  inside exact pieces, and a boundary set while correcting is kept. 白い熊 MPV 拡張 is let in for these
  four methods only, by its pinned signing certificate.
- **Phrase marks in a transcribed memo.** A memo is now decoded with the recogniser's own timestamps
  on, so its pieces are the phrases it marked — a few seconds each instead of up to 28 s — and the
  estimated word times lie that much closer to the words. Dictation is decoded as before. Where the
  decode with marks gives nothing, the plain one is used and the stretch stays one piece.
- **Alternatives for a memo's doubtful words.** A word marked as uncertain or unknown is offered up to
  five replacements: the words you taught the voice corpus that lie close to it, then the
  dictionary's close words — each carrying the word's own punctuation and capital. A word an earlier
  correction replaced still offers first what the recogniser heard.
- **The alternatives on the candidate bar.** A field of 白い熊 MPV 拡張 that corrects one word of a memo
  names it in its `privateImeOptions`; the keyboard then shows that word's alternatives in place of
  the custom row, and a tap replaces the field's content with the one chosen. The keyboard records
  nothing itself — the correction still arrives through `voice_correct`.

## 1.2.3+010 — 2026-12-22

### 白い熊 kxkb

Builds 1.2.3+004 to +009 were delivered but never released; this section holds what they brought.

- **Word pairs page.** A new list of every pair of words the keyboard has stored from your typing,
  with how often each was typed: “give → me 3”. A pair typed twice decides between words that share
  their taps and fills the next-word row, so a pair stored by mistake kept coming back. A tap on a row
  edits the pair (word before, word after, count); the bin forgets it. The house filter narrows the
  list by search and by “typed twice or more” / “typed once”, and sorts it by the word before (the
  default), by the word after or by count; “Delete the pairs shown” in the menu removes what the
  filter shows.
- **Learned words and Word pairs are one page with two tabs.** The tabs are the house tab bar, the
  look of 白い熊 天気 and 白い熊 書類管理: one line under the bar that rises around the chosen tab,
  the others lower and shaded; each tab has its coloured icon. The tab last shown is remembered; the
  space menu, the kxkb UI page (Lists) and the Privacy page each open the page on their own tab.
  Three new colours on the UI page, under Bars: the chosen label, the other labels, the outline.
- **A second row of tabs, by language.** Each of the two tabs has a smaller row of the same tabs
  beneath it, one per language with the number of its entries. The language chosen is shared by both
  tabs and remembered; where it has nothing on the other tab, the first language with entries is
  shown. A sideways fling on Learned words steps through the languages. The share bar under the
  search field shows the split inside the language — typed and registered words; pairs typed twice
  or more and once.
- **Both lists are alphabetical, under folding letters.** The rows sort in one alphabet and stand
  under letter headings in the UI page's heading format — bold, underlined, the number of rows beside
  it, › folded and ⌄ open; marks under “#” and digits under “0–9” lead, each letter once. A letter is
  folded until it is opened; the open letters are kept per page, survive a restart and travel in the
  export. A search shows every letter it finds something under. The menu has “Unfold all letters” and
  “Fold all letters”. Sorted by count, Word pairs is a flat list.
- **A new look for the rows.** Each row has an icon coloured as the filter chips are: light blue for
  a word learned from typing, orange with a ＋ badge for a registered word; orange with a check for a
  pair typed twice or more, light blue for a pair typed once, the count in a badge of the same
  colour. The bin is a red-framed pill of 64 × 40 dp. Every colour comes from the roles of the UI
  page.
- **Two words before decide where one cannot.** After “is” both “to” and “no” are ordinary, so the
  bar kept its order and “The goal is” offered “no”. The English rules may now look two words back:
  “to” leads after a noun of intention and is/was/are/were (“the goal is to”, “my plan was to”, “the
  options are to”), “no” after there/it/this/that/here and is/was (“there is no”).
- **Brackets and quotation marks at the end of the line.** When the candidates do not all fit on the
  bar, the quotation pair of the language, the round and the square brackets — “…”, (…), […], Czech
  „…“ — stand at the right end of the line as they are written in the custom row, and the candidates
  fill the room before them; the rest is in the pane behind ▾. In every fold state. Tab still walks
  the chips in the order they stand.
- **The second word inside brackets or quotation marks gets its space.** A word predicted for the next
  place and entered from the bar — by Space or by a tap — right after a word typed inside a pair was
  glued to it: “(recordingrules)”. It now writes the space first, as a typed word does.
- **Cluster 9c, English and Czech, open and 閉: Ctrl and Meta wait for the next key.** A tap on the
  Ctrl key opens the symbols page, a slide up (“C-”) arms Ctrl for the next key, a slide down still
  opens the number pad. The key beneath it — a leftover that typed Enter — is “Meta”: a tap opens the
  altGr page, a slide up (“M-”) arms Alt. Tab and Esc no longer open the altGr page on a slide up.
  The three names are drawn small enough to fit whole, Esc a third larger than Ctrl and Meta; the
  size is the per-key font scale of the keyboard editor.
- **Shift no longer capitalises a label that is a name.** A slide bound to an action, a chord or a
  page keeps its label as written under Shift — “Ctrl”, “Meta”, “Esc”, “Num” — where it used to read
  “CTRL”, “META”. Letters are capitalised as before. On every layout.

## 1.2.3+003 — 2026-12-21

### 白い熊 kxkb

- **A bracket straight after a bracket.** On a cluster board a closing bracket brings a space with it,
  and an opening bracket typed next kept that space: “[666]” and “[” gave “[666] [”. Now an opening
  bracket — “(”, “[” or “{” — typed after a closing one takes the space back: “[666][”, “[text](”,
  “a[i][j]”. The bracket pairs of the custom row do the same (“[666][]” with the cursor inside).
- **A space you press stays.** Space right after a closing bracket adds no second space; it makes the
  one that is there yours, and the next opening bracket leaves it standing — “(a) (b)”. Quotation
  marks are unchanged: an opening one after a closing bracket still gets its space.
- **English Cluster 9c and Cluster 4c are 白い熊’s own boards now.** The stock layouts take the content
  of the edited copies: on the “9” key slide-up is redo and slide-down undo; slide-down gives “/” on the key
  where it sent Tab and, on 9c, on the “;” key where it hid the keyboard; on 4c the former Tab key
  is two units wide. The folded (閉) variants are unchanged.
- **The duplicate copies are removed.** Once, at the first start of this build, an own copy
  “en_3p2_5r9c_copy” or “en_3p2_5r4c_copy” that equals the new stock layout is deleted, and what was
  stored under its id moves to the stock layout: both switcher sets, the active layout, the per-app
  and per-geometry bindings and the per-app sizes (where both had a size, the copy’s is kept). A copy
  that differs from the new stock layout stays as a board of its own.
- Build 1.2.3+002 (never released) carried the bracket change alone.

### Upstream Urik

Nothing new: the base is still `v0.23.1-beta`.

## 1.2.3+001 — 2026-12-19

### 白い熊 kxkb

- **The word before decides between words on the same taps.** On a cluster board “me” and “we”, “do” and
  “go”, “an” and “at”, “it”, “in” and “on”, “of”, “if” and “or”, “to” and “no” are the same taps, and the
  bar ranked them the same way whatever the sentence — “Show me” offered “we”. Now the word that leads
  among the words the taps spell in full follows the word before it.
- **Your own pairs first.** A pair you have typed twice (“show me”, “let’s go”) puts its word first after
  that word, in every language.
- **English rules.** Where you have no pair yet, a built-in table of about 95 rules decides for the
  common same-tap groups of English: “want to” but “Oh no”, “one of” but “even if”, “more than”, “I am”,
  “to get” but “not yet”, “What do” but “Let’s go”, and at the start of a sentence “We”, “If”, “No”,
  “So”, “What” and “How”. An own pair overrides a rule.
- **Otherwise nothing changes.** Without a pair or a rule the order is as before; predictions of longer
  words, the user dictionary and the preferred forms (“I’m”) are not touched.
- **Word pairs respect punctuation.** A pair used to be stored for any two words typed one after the
  other, so “… do it. What …” taught the keyboard “it → what”. Now a word that follows across a period,
  a comma, a question or exclamation mark, a colon, a semicolon or a dash is stored under the word with
  its mark: after “do” the next-word row offers “it”, after “it” what you type after “it” inside a
  sentence, and after “it.” what you usually begin the next sentence with. Across a new line, a bracket
  or a quotation mark alone no pair is kept. Pairs stored before this build stay as they are.
- **Only words the taps really spell are re-ordered.** The test build 1.2.3+000 (never released) could
  put a spelling correction of the same length first — “it what” for “it kept”.

### Upstream Urik

Nothing new: the base is still `v0.23.1-beta`.

## 1.2.2+003 — 2026-12-19

### 白い熊 kxkb

- **Ctrl and Meta for the next key.** A key binding can arm a modifier: Ctrl, then c sends Ctrl+C; Meta
  (Alt), then x sends M-x; both can be armed together. A notice names what is armed, and a second press
  releases it. Shift, caps lock and a switch to another page keep it armed, so Ctrl, then the symbols
  page, then a symbol works; Space, Enter, Tab, Esc and the arrows combine too. An automatic capital at
  the start of a sentence does not turn Ctrl+C into Ctrl+Shift+C. A tap on a layout’s Ctrl key, which
  did nothing on screen before, now arms Ctrl.
- **Editable in the layout editor.** “Special key…” on a slide of a key offers “Ctrl for the next key”,
  “Meta (Alt) for the next key” and “Super (the Android Meta key) for the next key”.
- **The 二 cluster layouts are removed.** The eight layouts added in 1.2.1+000 are gone; their marks are
  taken out of both switcher sets, and anything bound to one falls back to the layout it came from.
- **Own cluster copies repaired.** The test build 1.2.2+002 (never released) swapped q and g in the
  user’s own copies of the English and Czech cluster layouts; this build swaps them back once, on its
  first start. The stock cluster layouts are as in 1.2.1+000: q in the 2nd row, g in the 4th.

## 1.2.1+000 — 2026-12-17

### 白い熊 kxkb

- **二 cluster layouts.** English and Czech Cluster 9c, 4c, 9c閉 and 4c閉 each have a twin named with
  “二”, its clusters regrouped: “c” and mwk become cm“ and ”wk, qfr and ;l: become qf; and :rl (Czech
  keeps its own marks: cm„ “wk qf´ ˇrl). On 9c, btn and sh) become bt) and ?nh, and the ? key becomes
  s; on 4c, btn, sh) and —j_ become bt), —nh and js_. Prediction follows the new clusters. The plain
  twins come from 白い熊’s own copies, the 閉 ones from the stock 閉 layouts. They start hidden in the
  switcher.
- **The folded screen has its own switcher.** The ⇄ marks in the Layout library now belong to the fold
  the phone is in: folded has its own set, semi-folded and unfolded share the open one. A line at the
  top of the list says which set is shown, and the list follows a fold. A language never changed while
  folded offers the same layouts folded as open. Both sets travel in the export.

## 1.2.0+002 — 2026-12-17

### 白い熊 kxkb

- **Folded (閉) layouts.** Every layout with two spacebars now has a 閉 variant for the folded screen,
  listed right after it — 10c閉, Cluster 9c閉, GNU 15c閉 and so on, 23 in all, GNU 10c and GNU QWERTY 10c
  included. The bottom row keeps one spacebar, two keys wide, in the middle; every other key there is one
  wide. They are ordinary layouts in the switcher; nothing switches to them on its own when you fold.
- **The Japanese layouts have GNU 15c’s bottom row.** 五十音, かな, ケータイ and the portrait board arrange
  their bottom row like GNU 15c’s — Shift, space, Tab, 。, ？, 「, 〜, Backspace, Enter, space — with a mic
  key added.
- **GNU 15c without the faulty key.** The settings key whose icon name was drawn as text (“ac…”) is gone
  from GNU 15c and GNU QWERTY 15c. The stock GNU 15c is now 白い熊’s own copy, so z’s long-press carries ꝫ.
- **The lock-screen keyboard per fold state.** Before the first unlock, the keyboard shows its own pick for
  folded, semi-folded and unfolded — three rows on the UI page, any bundled layout. The defaults are
  English 10c閉 folded and GNU 15c open, at the heights measured on the phone; the open picks move to
  GNU 15c once with this version.
- **Filters on the lists.** Learned Words, the User dictionary and the Layout library have one filter look:
  a search field with the count, a bar that shows each language’s share and chooses it with a tap, a row
  with what is on (or the pinned filters), and a panel that folds out with every filter group and the
  sort orders. Chips are dragged to rearrange them, carried up to pin them and down to unpin them; the
  phone ticks when a drag starts, and a chip held and let go explains itself. Learned Words lose their
  tabs to it (the sideways swipe still changes the language).
- **Filters on the UI page.** A new section “Filters” sets the colours of the look — six state colours
  among them — and its measures: frames, glow, the bar’s height and dimming, the badge, the panel. “Reset
  filter order” under Maintenance puts the chips and pins back. The filter state travels in the export
  with the appearance.
- **The Layout library’s languages fold.** Each language is a section with its count, folded until you
  open it; a search opens every section with a match. A long layout name no longer gets squeezed into one
  letter a line: the pills move under it when they do not fit beside it.
- **Lists on the UI page.** A new section links straight to the Layout library, the User dictionary,
  Learned Words, Walk capture and Voice corrections.
- **Walk capture in the export.** The recordings waiting for review, with their sentences, are a separate
  part of the export, unticked by default because they are audio. A restore adds what is missing and
  overwrites nothing.

## 1.1.0+000 — 2026-12-14

### 白い熊 kxkb

- **The character card opens the character in 白い熊 文字.** A held card has a new pill, “Open in 文字 ›”:
  one character opens its page there, a sequence the text inspector. The pill is shown only when
  白い熊 文字 (`shiroikuma.moji`) is installed.

## 1.0.1+001 — 2026-12-14

### 白い熊 kxkb

- **A list number capitalises the word after it.** After “1.2.” and a pressed Space, the next word
  kept its small letter in every app that buffers its edits — the Android Claude app among them. The
  period after a digit brings no space of its own, since it may be a decimal point, and the space
  pressed by hand was not yet visible to the rule that decides on the capital. The keyboard now
  judges from the text it has written itself, so “1.2. yes” comes out as “1.2. Yes”. The same holds
  for a Space pressed after any other sentence-ending mark that took no space of its own.

### Upstream Urik

- Nothing new: the base is still `v0.23.1-beta`.

## 1.0.1+000 — 2026-12-14

### 白い熊 kxkb

- **A split keyboard with a solid middle.** The gap between the two halves can now be filled with the
  keyboard’s background, and the app is then laid out above the keyboard instead of running beneath
  it — for the times when the text being typed has to stay in view. It is switched from the space
  menu (“Solid middle” / “See-through middle”, shown on a split keyboard only) or by the switch
  “Solid middle” under “Keyboard” on the 白い熊 kxkb UI page, and it is kept per app, layout, fold
  state and orientation like the split size itself.
- **The keyboard follows the app language.** The language chosen under “App language” reached the
  app’s pages only; the space menu and the keyboard’s own dialogs stayed in the phone’s language.
  The keyboard now applies the chosen language to itself.

### Upstream Urik

- Nothing new: the base is still `v0.23.1-beta`.

## 1.0.0+000 — 2026-12-12

### 白い熊 kxkb

- **Our own version numbers, from 1.0.0.** Urik has stood still at `0.23.1-beta`, so the fork no longer
  borrows its version: the name is now `1.0.0+NNN`, with the same three-digit build counter, restarted
  at `+000`. The version code goes on counting where it was, so the build installs over the last one.
- **Alt and symbol pages are one-shot.** One entered key on an alt or symbol page — a tap, a flick, a
  character from a long-press row, a shortcut key — and the board is back on its letters, in every
  layout, with no press of the back key. Keys that enter nothing (arrows, backspace, shift, a switch
  to another page) leave the page up, and the number pad stays until it is left, since it is there
  for whole numbers and sums.

### Upstream Urik

- Nothing new: the base is still `v0.23.1-beta`.

## 0.23.1-beta+394 — 2026-12-10

### 白い熊 kxkb

- **A character card on every long-press row.** Sliding along the row a key raises on a long-press shows
  a card above it for the highlighted character: its Unicode name and code point; its Japanese name
  where a source has one (10,185 names, and on- and kun-readings for 51,583 kanji); the character in its
  cell with baseline and advance width; and a table of width class, variants, case forms, lookalikes,
  block, category, script, direction, the Unicode version it came in and its UTF-8 bytes. A fullwidth
  “＠” and a plain “@” can be told apart at a glance: the card says which one is a variant of which.
- **Hold the card with a slide up.** The row closes, the card stays and takes taps: a tap enters the
  character; a tap on a variant or a lookalike opens that character, with an arrow back; a tap on the
  code point copies it, and a long-press there (or “Copy the code as ›”) offers `U+FF20`, `\uFF20`,
  `&#xFF20;`, `&#65312;`, `0xFF20` and `65312`; a long-press on any text copies it. ✕ or a touch
  outside closes it, together with any row still up.
- **Lookalikes.** Characters that look the same without being Unicode variants — Latin “a” and Cyrillic
  “а”, the hyphen and its many dashes — are listed from Unicode’s own table of confusables, in a row of
  the card and in a paged gallery with code point and script.
- **“Add to this key”** on the held card appends the character shown to the long-press list of the key
  the row came from, in the layout itself. A bundled layout is first copied into an editable one that
  takes its place, as the keyboard editor does.
- **The card on the compass guide.** A held compass key shows the card above its 3×3 guide, following
  the highlighted direction.
- **The card for text already typed.** Space menu → “Character info” describes the selected character
  or the one before the cursor; a long-press on a character in the word-edit overlay describes that one.
- **Settings**, under Keys → Popups: the card on or off, the card on the compass guide on or off, its
  size (60–150 %), and the colour of its baseline.
- **What you correct once is offered ever after.** Type “ie”, tap ✎, make it “i.e.” and press ✓: the
  pair is stored in the user dictionary of that language, a short message confirms it, and the same taps
  offer “i.e.” from then on. A long-press on ✓ commits without remembering.
- **Punctuation inside a word costs no tap.** A period, hyphen, apostrophe or slash in a user-dictionary
  entry is skipped when matching, so an own word “s.r.o.” is reached by “sro”.
- **A shortcut is offered when it is typed in full**, no longer from its first letters, and so is an
  abbreviation written with a period or a slash. Entries of the user dictionary are offered and never
  put in place of the typed word on Space.
- **The trash button deletes an entry of your own** — a learned correction, a shortcut, an own word —
  from the user dictionary, instead of striking the word from prediction for good.
- **Starter abbreviations** for English (19: “i.e.”, “e.g.”, “a.m.”, “etc.”, “a.k.a.”, “w/o” …) and
  Czech (23: “tj.”, “tzn.”, “např.”, “atd.”, “apod.”, “s.r.o.” …) are offered when their letters are
  typed; the first one chosen moves into the user dictionary.
- The Japanese names, readings, block names and lookalike sets are generated by
  `tools/unicode_ja/build_names.py` from the Unicode Character Database, Unihan, CLDR and the
  confusables of UTS #39; every other property comes from the system’s own ICU.

### Upstream Urik

No new release: the base is still `v0.23.1-beta`.

## 0.23.1-beta+390 — 2026-12-09

### 白い熊 kxkb

- **Fold and rotation are read more reliably** (upstream Urik #843, not yet in an upstream release, ported
  onto our fold detection). The keyboard re-reads the screen size every time it is shown; a rotation, a
  font-size change or a fold event no longer forgets the hinge position on phones that report one, so the
  split layout stays split; and portrait or landscape is told from the screen's width and height, the same
  numbers the size comes from.

### Upstream Urik

No new release: the base is still `v0.23.1-beta`. One unreleased upstream commit is contained, ported by
hand: “Update posture detection handling” (#843, `0d3a9ac`).

## 0.23.1-beta+389 — 2026-12-08

### 白い熊 kxkb

- **The built-in number pad can be edited.** A layout without a number pad page of its own shows the
  shared built-in one on its `alt3` layer, and the layout editor could not show that page at all. It now
  has a “Number pad” pill on every layout, marked “built-in”; the first change made there gives the
  layout its own copy, and “Reset to built-in” in “Alt pages” puts the shared one back. A layout that
  never changes it stores nothing and keeps following the built-in design.
- **The editor’s page pills name the layer** a key reaches the page by — “Numbers · alt0”,
  “Symbols · alt1”, “Number pad · alt3” — and the row scrolls sideways when it outgrows the screen.
- **The version name is Urik’s own, verbatim.** It keeps upstream’s `-beta` and carries our build
  counter in three digits: `0.23.1-beta+385` follows `0.23.1+384`.
- **The version code is a plain running number** (`640385` onwards), one higher with every build
  and no longer computed from Urik’s code and the counter.
- **A build never overwrites an older APK**: the build stops if its file exists already.
- **The black-yellow theme, applied in full to the app's own pages.**
  - Every item has a colour of its own (61 roles): button label, frame and inside; dialog ground, frame,
    title, text and buttons; switch on and off; selection marks; menu ground, label, frame, divider and
    icons; list text, divider and selection; headings, text fields, sliders, bars, toasts. Each is set in
    the section of its item on the kxkb UI page, with "Default" in the picker and "Reset all colours" in
    Maintenance. A role never set follows the two primaries, `#FFFF00` and `#000000`.
  - No colour is pinned in XML any more. The fork's own layouts and shapes carry none and are painted from
    the roles in code; upstream's layouts and the theme name role colour resources, which the stored
    roles are laid over at run time (Android 11 and later; the app's pages only, never the keyboard).
  - "App language" is the first section and the first chip: 日本語 and English on top, then the other
    languages the app is translated into, each with its flag, in its own language, with its tag. The
    choice is kept by the app and put back after an update.
  - "About this app" under the chip index: package, versions, installation times, running time, origin,
    licence, and a pill to the source code.
  - Every section heading and every chip carries an icon in one of seven colours by what the section is;
    the seven are settable.
  - The hint a long-press shows on a bar icon is drawn in the toast colours instead of the system's grey.
- **Japanese: the whole app is translated.** Some 690 strings of the fork that were still English are
  translated; the English and the Japanese key sets match.
- **The version keeps Urik's own name.** It is now `0.23.1-beta+389` — upstream's version verbatim, with
  our build counter in three digits — and the version code is a plain number that rises by one with every
  build (`640389`). A build never overwrites an older APK. Builds `+385` to `+388` were not released.

### Upstream Urik

Nothing new: the base is still `v0.23.1-beta`.

## 0.23.1+384 — 2026-11-28

Built on Urik `0.23.1-beta`.

### 🎛 Switcher and editor

- **An edited layout stays the one you switch back to.** Editing a stock layout makes a copy of it
  and activates that copy — but the copy never entered the switcher, which went on offering the
  stock original under the same name. Switching to another layout and back therefore picked the
  unedited original, and remembered it for the app and the fold state. Leaving the editor with a
  changed copy now puts the copy into the switcher in the stock's place.
- **Activating a hidden copy in the Library shows it.** A copy the switcher does not offer, while it
  offers the stock it was made from, takes that slot when it is activated — so copies left hidden by
  earlier builds are repaired with one tap.
- **Deleting a copy brings its stock back** into the switcher in the copy's place.
- **Boards shown side by side stay.** A stock layout and its copy that are both offered in the
  switcher on purpose are left as they are.

## 0.23.1+383

Built on Urik `0.23.1-beta`.

### 📱 Fold states

- **Each fold state keeps its own board.** The keyboard remembered a board per app and fold state,
  but an app that had never been given one in a fold state fell back to a single shared choice per
  language — so the board picked semi-folded turned up folded in every app not set up there by hand,
  and the other way round. Each fold state and orientation now remembers the board last picked in it
  for each language, across all apps; an app's own choice there still wins.
- **Apart from the first start.** Until a board is picked in a fold state, it opens the one most of
  your apps already use there.
- **A language switch stays in its fold state.** Switching language loaded the board that language
  was last given in another fold state, and then remembered it for the current one. It now opens the
  board the language has in this app and this fold state.
- **Folding can no longer land on the old board.** Two restores started by one fold could run
  interleaved, and the one for the fold state just left could finish last. They now run one after
  the other and read the fold state at the moment they run.
- **Two copies of one board are two boards.** One copy tuned for the folded screen and another for
  the semi-folded were treated as the same board, so every fold state opened whichever was activated
  last. A copy now opens itself; only the stock original follows its edited copy.
- **Activate in the Library is a choice for one fold state** — the one the keyboard was last shown
  in. The others keep theirs.
- **In the backup.** The fold-state boards ride in the “Per-app layout memory” part.

## 0.23.1+382

Built on Urik `0.23.1-beta`.

### 📚 Layout library

- **The list stays where it is.** Showing or hiding a layout in the switcher sometimes threw the
  page back to the top. The list is rebuilt after every change, and whenever a frame was drawn while
  it stood empty the scroll position was lost. The list now keeps its height through the rebuild and
  the position is put back, so a toggle — or a return from the editor — leaves the page untouched.

### ✏ Keyboard editor

- **The slides of a shift-state key are on its page.** A key with shift states (“case”) listed only
  the states, and what each one holds was a page further down behind “Edit”. Each state that holds a
  cluster, compass or column key now lists its slides — up, down and the diagonals — directly under
  it, each with its own Edit, Add key and ✕.
- **A note says where the rest is.** “Edit” on a state opens its whole key: the letters, the slides
  and the long-press list.

## 0.23.1+381

Built on Urik `0.23.1-beta`.

### ✏ Keyboard editor

- **The long-press list of a key is editable.** A compass key and a flat key have a “Long-press keys
  (XK)” field: one line, entries separated by spaces. The old “More keys” field, which the keyboard
  never read, is gone.
- **A real width.** “Width in keys” sets the number the keyboard sizes a key by. The “width”
  dropdown and the “Custom key widths” sliders, which did nothing, are removed.
- **Space, Shift, Enter and Backspace keep their width.** An action key was rebuilt one key wide on
  every Apply, Move, Duplicate and Insert, and on a change of type.
- **The shifted face is a key of its own.** A compass, cluster or column key has a “Shifted face”
  row: add a face (it starts as a copy of the key) and edit its character, slides and long-press list
  on its own page. Without one the keyboard upper-cases the key as before.
- **Appearance numbers can be typed.** Font size, hint size and the offsets are a switch plus a
  value; a switch alone could only keep or drop a number.
- **Character class and slide hints.** Each key has a “Character class” (letter, number, symbol,
  punctuation, or automatic); the layout has a “Show the slide characters on the keys” switch.
- **“Special key…” stores what the keyboard reads.** Every pick used to be stored under a name the
  keyboard read as Enter. The list now also has the number pad.
- **Only what works is on the page.** “hint”, “code override”, the compact “slide” string, the
  cluster “icon” and the attributes the keyboard ignores are no longer shown; what a layout stores
  under them is left untouched.
- **Cancel and Apply are at the top**, shown only once something has changed: Cancel in red, Apply in
  blue with the heavy frame. They no longer sit at the end of a long page.
- **The main page offers Activate only after a change.** Cancel and Activate appear together at the
  end of the button row once anything has changed, on this page or on a key page. Activate accepts the
  changes, makes the layout the active one and leaves the editor. Cancel puts the layout back as it
  was when the editor was opened.
- **Removing an alt page asks first.**

### 🔁 An edited layout reaches every app

- **Leaving the editor settles the layout everywhere.** Each app remembers its board per fold state.
  An app that remembered the stock layout switched back to it on every focus, so an edit never showed
  there — and the editor, finding the stock active again, made a new copy each time it was opened.
  Now a stock layout that was opened and changed is replaced by its copy in every app; one that was
  opened and not changed leaves no copy behind.
- **Activating in the Library does the same**, and the keyboard rebuilds as soon as the editor saves.
- **Copies can be told apart.** A copy’s row in the Library shows the tail of its id (“copy2”).

### ⌨ Keyboard

- **Per-key hint size and offsets are drawn.** A key’s own hint size, label offset, band offsets and
  hint-row offsets were stored and ignored. The `Esc`, `Ctrl` and `⇥` keys of GNU 15c carry such
  values and now look as designed.
- **A case key without a width on its normal face takes its own.**

### 🎨 The black-yellow look, across the app

- **Every button is an outlined pill**, the main action of a block the heavy one, a deleting one in
  red — dialog buttons included.
- **Every switch is the outlined switch**: a round outline with a dot, right and bright when on, left
  and dim when off. The backup parts on the Export / import page and the voice options are switches
  now.
- **Icons everywhere, coloured by what a row does**: the settings list, every plain settings page,
  the Library, the walk-capture buttons, action lists in dialogs and the Learned-words menu.
- **The 白い熊 kxkb UI page folds.** Under an “App settings” link sits an index of small chips, one per
  section: tap a chip to open its section and jump to it, long-press to drag the sections into
  another order. Every section starts folded; order and fold state are remembered and travel in a
  backup. “Maintenance” has “Reset section order”.
- **App colours are settable.** A new section sets the colours of the app’s own pages — accent,
  background, text, notes, the switch that is off, the icon colours, the delete red and the Apply
  blue — separately from the keyboard’s look.
- **The plain settings pages are tighter**: no minimum row height.

## 0.23.1+368

Built on Urik `0.23.1-beta`.

### ⌨ Typing

- **A full word close to the best one leads the row too.** Four taps on `sh)` `(io` `mwk` `aev`
  spell both “some” and “home”, but only “some” led: “home” was pushed below “something”,
  “however” and “somewhere”, the longer words those taps only begin. Every word the taps spell in
  full, if it is nearly as common as the best one, now comes before those longer words, so the row
  reads “some home something …”. A much rarer full word (“lab” beside “let”) still waits behind
  them.
- **After a number, Space types a space.** “1.” + Space gave “1.57”, because Space committed a
  next-word prediction for “1”. Those predictions still show, but none is highlighted: tap one, or
  pick it with Tab, to use it. A numbered list (“1. ”) now types normally.
- **The slash keeps a space you pressed.** “and” + Space + `/` used to glue into “and/”. Now:
  - `/` straight after the word gives “and/” (for “and/or”, “km/h”);
  - after a word you committed with Space, the space stays: “and /”;
  - after a word you **tapped** in the bar, the space the tap added is taken back: “and/”;
  - long-press Space after a tapped word keeps its space without adding a second one, so `/` then
    gives “and /”.

  `@`, `\` and `§` follow the same rule. None of them adds a space after itself.

### 🧭 Long-press strips

- **The compass guide disappears when the candidate strip opens.** Holding a compass key showed the
  compass, then the full strip of extra characters, with the compass still on screen behind it.
- **The 10c boards’ long-press popup looks like the compass strip:** the same font size, cells and
  frame, wrapping onto further rows when it is wider than the screen. It used a much smaller font
  before.
- **The English 10c boards (kxkb and QWERTY) carry the GNU 15c candidate lines.** A long press on a
  letter offers that letter’s full GNU 15c list (á ä ā æ α ą å & @ … on `a`), in place of the
  built-in accents. A board can now set any letter key’s long-press list in its layout file
  (`longPressKeys`).

### ✏ Keyboard editor

- **An edited slide no longer vanishes.** Setting a slide to a character in the key editor (Down of
  `sh)` → `/`) saved it in a form the keyboard did not read back. Nothing showed on the key and the
  flick typed the centre letter. Every slide edited this way works now, and none needs editing again.
- **Opening a slide keeps what it does.** Opening a Tab slide turned it into the text “⇥”. Action,
  chord and layer slides now keep their function and label when opened, and action and layer slides
  get an editable “label shown on the key” field.

### 🎛 Settings page

- **Buttons look like buttons.** On the kxkb UI page, Export / import, Voice input and Reset are
  outlined pills as wide as their label, with a › on those that open another screen. The section’s
  main action has the thicker frame and a bold label. Rows with a switch, slider or value stay
  plain.
- **Tighter rows.** Every row is only as tall as its content: 2 dp above and below, and no 48 dp
  minimum height, switches included.
- **Explained rows stand out.** A row with an explanation has a bold label and a thin dim-gold rule
  down its left edge.

## 0.23.1+362

Built on Urik `0.23.1-beta`.

### ⌨ The word your taps spell leads the row

One tap on the `(io` key offered “in it is on I”, and three on `;l:` `aev` `btn` offered
“let's language lens languages let”: the word you had actually spelled came **last**. The bar was
ranking how often a word has been typed over how much of it the taps account for — and not by a
hair. A word reached by its opening taps alone scores from your own count, which starts near the
ceiling and stays there, while the word of exactly the tapped length is ranked on dictionary
frequency, which cannot reach it. Any word you type often buried the word you were typing.

- **Nothing the taps merely begin may outrank the best word they spell in full.** One tap now
  answers “I in it is on”, three answer “let let's language lens languages”.
- **The predictions are not thrown away** — only the ones standing above that word move, and only
  to just below it, keeping the order your own counts gave them. Typing a long word from a handful
  of taps works exactly as before, one place lower.
- **Not the strict reading of “shortest first”.** Those three taps spell six real English words
  (let, lab, lan, len, lat, leb); putting the whole band ahead of the row would bury the word you
  type behind five rarities. One word moves, the one the taps spell best.
- The curated forms still lead where they mean something: two taps on `(io` and `mwk` are still
  “I'm”, though those taps also spell “ok”. Your own dictionary still leads, because a shortcut's
  surface (“on my way” from three taps) says nothing about how many taps it cost. And the
  apostrophe costs no tap, sitting on no band — so “don't” is the word four taps spell, while
  “let's” off three still wants a fourth and waits behind “let”.
- **Cluster boards only.** On a flat board what you typed already leads the bar, and a longer
  candidate there is usually a correction of a real typo: “helo” still answers “hello”, not “help”.

A word you have typed once still leads every other prediction — the word the taps spell is now the
one exception to it.

## 0.23.1+361

Built on Urik `0.23.1-beta`.

### 🎧 A walk recording that is not one sentence is still worth keeping

The screen-off recorder marks a sentence with a press of a physical key — and a walk where that press
is missed, or held, or where the recorder is stopped mid-breath, produced a recording that was no
sentence at all. It could only be deleted, and the walk cannot be walked again.

- **Save as OGG** — the recording is written as an Opus OGG into a directory you pick once, named by
  when it was spoken. It goes down as a `.part` and is renamed only when the encoder has finished, and
  an existing name is never written over: neither the recording nor anything else in that directory
  can be made a second time.
- **Cut into sentences** — the recording is split at its own pauses into the sentences the walk was
  meant to produce, each arriving in the inbox as a row of its own.
- Each is offered **once**, what has been done is on the row, and the recording itself goes only when
  both have been. Keeping the audio is offered on **every** row that still has its recording, not only
  a long one — what makes audio worth keeping is what was said into it.

### 👆 The buttons under a sentence are yours to arrange

Hold any pill under a row and drag it; the row re-arranges under your finger, and where you drop it
is where it sits **under every line on the page**. The order covers all nine controls and each row
renders the ones it has in that sequence, so an order set on a long recording reads the same way on a
sentence. **Save as OGG now comes after Delete.**

- Only the pill you dragged moves. A long recording shows four of the nine, and reading its new order
  as the whole order would let it decide where Copy and Share sit on every sentence — from a line they
  never appear on.
- The order is a preference, so it **rides in your backup** and restores onto another phone.
- “Send to 白い熊 自由作業盤” keeps the line of its own it was given, being the one action that cannot be
  taken back.
- In the directory browser, **“Use this directory” is now the button at the bottom right of Cancel** —
  the decision belongs where a dialog's decisions are, not at the top of a list of places to go.

### ⌨ The cluster bar predicts from what you actually type

A word's own typing count now earns it a rung above dictionary frequency, so this phone's vocabulary
leads the row that the bundled corpus used to.

- **The strongly preferred forms outrank every count.** On the en 3+2 board, two taps on `(io` and
  `mwk` ARE “I'm” and three on `(io` `btn` `sh)` ARE “it's” — whatever else the bands allow. The
  apostrophe sits on no band, so those taps spell the bare “im” and “ith” and the contraction has to
  come from the curated table; it was ranked below a word you have typed, so “implement” and “other”
  took the row. The preferred forms are now a rung of their own, above the user dictionary included:
  they are not predictions to be outvoted by a count.
- **A tapped apostrophe finds the real contraction.** With the apostrophe actually typed, the
  possessive synthesized over every head those taps allow ranked “in's” — from the far commoner
  “in” — ahead of “it's”. The table now matches a contraction both ways, so the real one leads and
  the possessive sits under it, where it is still offered on purpose.
- **Right arrow lets the word go as it stands.** At the end of the text the caret has nowhere to move,
  no selection change arrives, and the word stayed highlighted — so the next Space committed a
  candidate instead of typing a space. The released word is not learned and not counted as typed: the
  arrow says “leave this alone”, while long-press Space stays the gesture that keeps a word.

### 🇨🇿 Č is typeable on a shifted Czech cluster board

Two faults, either of which alone lost the capital. Arming a dead key ran the same “spend the shift”
step a typed letter does, before it had noticed the key was arming anything — so a flick onto ˇ
dropped the board to lowercase and the base letter arrived as “c”. And pressing Shift to get the
capital back **discarded the háček**: Shift chooses the case of the letter the mark is waiting for, so
it cannot be the thing that throws the mark away. Arming now spends nothing, the composed letter
spends the shift exactly as any letter does, and Shift and caps lock leave an armed mark alone — while
space, Enter, backspace and a layer switch still end it.

### 📝 The next sentence is capitalised in every app

After writing a sentence-ending mark the keyboard asked the field what stood before the cursor —
inside the batch edit it had just written through. An editor that buffers its edits until the batch
closes, which is every Compose text field, answers that with the text as it stood **before** the
commit: the mark and its space were invisible, and in those apps no capital was ever armed. In a
classic text field the same read is accurate, which is why it worked everywhere else. The four sites
that write punctuation now report the text they wrote, which they know without asking. A suppressed
trailing space still means no capital, so the Czech ordinal “10. května” is untouched.

### 🗂 It is a directory, not a folder

The app says “directory” now — in the Library's git archive and its browser, on the Export/import
page, in the voice model import, and in the two button labels whose resource names carried the word
as well. A directory is what the filesystem calls it and what every tool calls it. The emoji search
keywords are left alone, where “folder” is the word you type to find 📁.

## 0.23.1+355

Built on Urik `0.23.1-beta`.

### 🎨 Editing a walk sentence costs only the words you changed

Fixing one comma in the whole-sentence Edit box took the colours off every word in the sentence, the
ones you never touched included — and with the blue went the ↺ that puts the original recognition
back.

Two of the four marks are **events** rather than judgements, and nothing can work them out again:
the word an earlier correction of yours replaced when the sentence was decoded (blue), and the word
you corrected here by hand (green). The review page rebuilds every row from the store after each
save and after each fold of the phone, and neither mark was ever written down — so both were gone
the moment anything about the sentence was saved, the green not even surviving the save of the
correction that earned it. The other two were always right and still are: the recogniser's own doubt
rides on the stored confidences, re-aligned onto whatever the sentence now reads as, and “not a word
of this language” is a question the dictionary answers afresh every time.

- **What you have settled about the single words now travels with the sentence** — in the inbox,
  beside the text, so it outlives a save, a fold of the phone, and the keyboard's process being
  killed overnight.
- **An edit carries the marks word by word**, by the same notion of “the same word” the confidences
  already use: the word's core, case folded. A comma moved or a capital gained is not a change; a
  word you really replaced keeps nothing, and every word around it keeps what it had.
- **A restored replacement is whole again** — its ↺ pill and its “Heard:” line come back with it,
  and a replacement you leave standing is once more recorded as evidence that it was right.
- A fresh decode, and a language switch, clear it all: a new recognition has settled nothing yet.

Sentences you edited with an earlier build carry nothing stored, so their blue and green cannot come
back — they were never written down.

## 0.23.1+354

Built on Urik `0.23.1-beta`.

### ✅ A sentence you have settled stays settled

Correcting a word in the tenth sentence of a walk rewrote most of the nine before it, and the tenth
could no longer be corrected at all. The Walk capture page re-judges every row after every save, and
it judged each one as a **fresh decode** — which replaces the recognitions you have corrected before,
because that is precisely what correcting them is for. Nothing told the judge that a sentence had
already been through your hands.

- **Every hand edit now marks its sentence**, and a marked sentence is judged for its colours alone:
  the text is handed back exactly as you left it. A word corrected in the box, a whole sentence typed
  over, a sentence typed onto a clip the engine heard nothing in — all three.
- **The whole-sentence Edit box is authoritative at last.** It recorded nothing of its own before, so
  an auto-replacement rule simply re-applied on the next rebuild and undid what you had just typed.
- **Sentences already corrected are marked on first read**, so an inbox reviewed by an older build
  freezes exactly as it stands instead of being rewritten once more.
- Switching a sentence's language clears the mark with the decode — a new decode is a new decode.

### 🎯 The judge's word-by-word bookkeeping describes the words that are there

A stored correction need not be one word for one word: “jsemtady” → “jsem tady” makes the sentence a
word longer. The replacement pass handed back the confidences, the marks and the recognitions of the
words that stood **before** it ran, so everything after a replacement of any other length was read
against the wrong word — the wrong colour, the wrong confidence, the wrong “Heard:”. The same
indices carry the dictation path's underlines, so that was quietly wrong too. The pass is now a
single forward walk that rebuilds all three against the words that now stand, with what was heard
riding on the first word a replacement reads as — the blue one, the one ↺ puts back.

### 🎛 Transcribe, Copy and Share, per sentence

- **Transcribe** decodes that one recording, without putting the whole walk through the engine again
  — for a sentence that came back wrong, or one the keyboard has learned something since. On a
  sentence that already reads something the pill says **Transcribe again** and asks first, since the
  text may be one you corrected or typed by hand. “Transcribe all” is unchanged and still skips every
  sentence that has text.
- **Copy** puts the sentence, as it now reads, on the clipboard.
- **Share** hands it to another app as plain text — never the recording, which belongs to the voice
  corpus.
- The row's controls **wrap** now instead of running off the edge of a folded screen: there are six
  of them, the language pill is as wide as two, and a large system font size made that worse.
  “Send to 白い熊 自由作業盤” keeps a line of its own, being the one that cannot be taken back.

### ↩ Back returns to 言語島's board

Opening the review from the 言語島 board's 「録音確認」 tile and pressing Back left you anywhere but
the board. The board **finishes itself** the moment a tile hands its task over, so by the time the
review appears there is nothing left behind it — in no task, in no recents list — and an activity
that no longer exists cannot be revealed by any amount of stack juggling. It has to be opened again,
and only 自由作業盤 can open it.

Agreed with 自由作業盤 as §8/§8a of the shared contract: that app now has a door of its own to the
board, the mirror of this keyboard's walk-capture door, and the review knocks on it — pinned to that
one app, and only when it answers — on Back, on the toolbar arrow and on Close. A caller may name a
自由作業盤 task to run instead; an explicit task wins, the board is the default, and when there is
neither the page simply closes as it always did.

## 0.23.1+350

Built on Urik `0.23.1-beta`.

### 🎧 A walk sentence’s recording is followed, not lost

Correcting one word on the Walk capture page made that sentence’s **Play** button disappear. The
recording was never lost — it had moved. Saving a correction stores the evidence at once, and
storing it hands the clip to the voice corpus, while the sentence’s own row stays in the capture
inbox until it is sent. The page looked only in the inbox, so a corrected sentence behaved as
though it had no audio at all.

- **Play comes back**, because every place that wants the audio now resolves both homes — the
  capture inbox first, then the corpus under the sentence’s own id.
- **A corrected sentence can be transcribed again.** The decode read the audio through the same
  single-home lookup, so it found nothing and counted the sentence as one more silent attempt.
- **…and its language can still be switched.** Switching discards the transcription by design,
  expecting a fresh decode to follow. After a correction there was no audio left to decode from, so
  the sentence became permanently undecodable and could only be deleted. Both halves of that are now
  covered by tests that run against a real corpus.

### ↺ Deleting a walk sentence can be undone

A walk recording cannot be made again — the walk is over — so a confirmed delete no longer reaches
the store at once.

- **The row stays, as its own undo.** It collapses in place to the sentence it held, struck through,
  with “↺ Undo” and “Deleted when you leave this page.” beside it. Undo brings the sentence back
  whole: its transcription, its word marks, its language pill.
- **The deletion is committed when the page goes**, and only then. Unfolding the phone mid-review
  rebuilds the page, and that is not the end of the undo window: the pending deletions ride along
  and the rows come back as they were.
- **The worst that can happen is a sentence left standing.** A process killed with deletions pending
  simply does not perform them, which is the right way round for audio that cannot be recovered.
- **A waiting row is out of the way** meanwhile: skipped by “Transcribe all”, left out of the
  waiting count and the “mark all” tallies, and never sent.

## 0.23.1+349

Built on Urik `0.23.1-beta`.

### 🚶 A walk sentence is decoded in the language it was spoken in

A walk is mostly spoken in English and sometimes in Czech, and nothing could say so: every clip
arrived declaring `en` — the recorder’s default, never a verdict — and was decoded as English
whatever had been said into it.

- **A language pill on every sentence.** It shows both halves of the pair, “English ⇄ čeština”, with
  the current one bold and bright and the other dim, so scrolling the page shows at a glance which
  sentences are Czech; a tap switches it. Bold as well as bright on purpose — a brightness difference
  alone is a poor thing to hang the meaning of a row on.
- **Two pills mark the whole walk at once**, sitting above “Transcribe all” in the order the work
  actually happens: mark the walk, then decode it. One index write for all of it rather than one per
  sentence.
- **One field already decided everything**, which is why the change is a small one: a captured
  sentence’s language chooses the Whisper decode language, the dictionary its marked words are judged
  against, whether the Czech clause commas run over it, what the voice corpus learns from it, and the
  language it is handed on with. Setting the pill sets all five.
- **Switching discards that sentence’s transcription.** A transcription belongs to the language it
  was made in, and a Czech sentence read as English is not a sentence to correct but one to decode
  again: the row goes back to “Not transcribed yet” and the next “Transcribe all” picks it up. The
  page asks first whenever a transcription would be dropped — once for one sentence, once for a
  batch, naming how many are affected. Corrections already saved stay (they went into the corpus the
  moment they were saved), the “no speech recognised” count resets with the decode so a clip that
  came back silent in the wrong language is not still accused of silence, and the recording itself is
  untouched, which is all a re-decode needs.
- **The sentence carries its language onward.** The sister-app hand-over field has been on the wire
  from the start and only ever held `en`; it now holds `en` or `cs` and is authoritative — the verdict
  made in the review, and the language the audio was really decoded in, not the recorder’s guess. A
  code neither side agreed on is normalised where it enters, so the far side never sees a third value
  and never has to guess which language to translate from. The agreement itself is written down in
  `docs/sister-app-contract-kxkb-gengoshima.md` §7, kept identical in both repositories.

## 0.23.1+348

Built on Urik `0.23.1-beta`.

### 住 Japanese conversion ranks nouns ahead of verb inflections

Typing すもう offered **住もう** — the volitional of 住む, “let’s live” — as the first candidate, with
相撲 second. The cause is in the dictionary asset, not in the converter.

- **Mozc stores every conjugated form as its own entry, carrying the verb’s cost.** The bundled
  `ja_readings.txt` is flattened from Mozc, and in Mozc that number is only ever a word cost inside a
  Viterbi search over a whole sentence, where the part-of-speech connection matrix is what stops a
  bare volitional from winning a one-word conversion. Flattened into a per-reading frequency list,
  that correction is gone and the inflections of common verbs bury genuine nouns. The 住 family
  proves it: 住す 17595, 住し 17120, 住すれ 16768, 住もう 16606 — every one of them above 住宅 16384
  and 住民 15922. It was systematic across the ～もう and ～ろう readings, and the same defect gave
  えん the fragment 得ん before 円, ふもう 踏もう before 不毛, and じゅうし the bare サ変 fragment
  住し before 重視.
- **The paradigms are re-derived from the table itself**, since the export carries no
  part-of-speech ids. A reading and its surface share their okurigana, so a stem is an entry with its
  trailing kana cut, and a paradigm is confirmed by its **sibling slots**: 住/す is a む-row godan verb
  because 住ま, 住む, 住め, 住も and 住ん are all present. No terminal form is required — Mozc’s export
  omits it for compounds like 会いにいく — but an **anchor** is: the 未然形 or 意志形, the two slots a
  noun stem never has. Without that anchor, 白う + 白い + 白っ look like a verb “白う”, and anything
  ending in a godan kana reads as one (the first prototype demoted the adjectives 暗い and 欲しい).
- **Nothing a word could be is demoted.** Dictionary forms (読む, 食べる, 白い, 欲しい, 住する), the
  productively nominalisable bare 連用形 and 仮定形 (読み, 残し, 話し, 晴れ, 届け — the す-row 連用形
  and 音便形 are both し, so this protection is global), the bare ichidan stems, and the adjective
  nominalisations 〜さ / 〜み / 〜げ all keep their rank. A サ変 verb’s 〜し does not: 住し is a
  fragment, not a word, so the protection is withheld wherever stem + する is attested.
- **Orthographic variants follow their sibling.** Mozc spells one inflection several ways (曲がっ /
  曲っ, 見積もっ / 見積っ) and the rarer spelling’s paradigm is too sparse to attest, so demoting only
  the common form would simply hand the lead to the worse spelling. A surface that shares a kana tail
  with its reading follows the demotion; a kanji-final surface — 相撲, 調子, 円 — shares no tail and is
  never touched.
- **A hand-curated pair of lists** (`tools/demoted_manual/ja.demote` and `ja.keep`) carries what the
  structure cannot reach, and nearly every one of them is a Mozc **reading** error rather than a gap
  in the logic: 高そう is the 〜そう form of 高い / たかい but is filed under こうそう, where nothing
  links it to the adjective; 轢こう is filed under びこう, though the verb is 轢く / ひく; the カ変
  forms of 来る change reading per slot, so no sibling set ever assembles. The keep list holds the
  over-demotions — 向こう has lexicalised into a noun, 良く and 対し are far commoner than the 翌 and
  太子 that would replace them, and いえよう / うえん / なめん have nothing but corpus junk (家用, う炎,
  な面) to promote.
- **The penalty is graded, not absolute.** The bundled band is 14000–20000, so subtracting 2000 — a
  third of it — puts an inflection behind a noun of comparable standing while a very common
  inflection still beats a rare homophone: 知ろう keeps its lead over the name 四郎. Pushing every
  inflection below the whole band instead starts offering 亜子 for あこ and 以遠 for いえん.
- **Upstream’s `ja_readings.txt` is untouched.** The demotions ship as their own asset beside it,
  loaded like the existing removal and casing lists, folded into the stored frequency once while the
  index is built and then dropped — so the lookup path consults nothing new, the evidence stays
  auditable, and an upstream dictionary refresh merges cleanly.
- **Learning and registration are unchanged**: selecting a demoted form still climbs from its demoted
  base, and ＋登録 still puts a registered surface straight at the top.

Measured on the real assets, 309 readings change their first candidate by exact reading and 1810 as
actually shown, since the converter looks up by prefix — most of the difference is mid-typing states,
and they improve too (うけ offered 受けよ, now 受け; まな offered 学ぼ, now 学ぶ; ぶか offered 深かっ,
now 深い). すもう → 相撲, ふもう → 不毛, えん → 円, しろう → 知ろう with 白う out of the top four,
こうそう → 構想 ahead of 高そう. Not fixed: じゅうし now leads with the prefix completion 住職 and 重視
is fourth — 住し fell from first, but the ranking of long prefix completions is a separate matter and
untouched here.

## 0.23.1+347

Built on Urik `0.23.1-beta`.

### ▾ The candidate bar’s expand arrow, and the candidate row itself, at any system font size

The suggestion bar’s **▾ expand button** — the only way into the long-tail candidate pane — was
missing far more often than not, so the candidates beyond the ones the bar happened to show were
simply unreachable.

- **Root cause: the candidate row was measured in the wrong units.** The fit loop that decides how
  many candidates fit measured each one with `sp × density`, while the chip that draws it is a
  `TextView` set through `setTextSize(COMPLEX_UNIT_SP, …)` — which converts through
  **`scaledDensity`**, the system font-size setting. At a 150 % text size every candidate measured a
  **third narrower than it drew**, so the bar admitted more chips than fit. The row overflowed, the
  weighted spacer collapsed to zero width, and the ▾ — the row’s last child — was laid out starting
  exactly at the bar’s right edge and clipped away: on device, a 2010 px bar with the arrow at
  2010–2074, 64 px wide, yellow, visible and clickable, and entirely off-screen. Short candidate sets
  did not overflow, which is why it came and went.
- **This was never only about the arrow.** Any system font scale above 100 % over-filled the
  candidate row on every board, pushing the rightmost candidate off the edge as well. Sizes now
  convert exactly as `setTextSize` does, so the fit loop and the renderer agree on how wide a word is.
- **The bar’s right-hand buttons are measured, not guessed.** The ✎ edit chip, the ▾ and the emoji
  button each had a flat 40 dp reserved for them, but their glyph and padding scale with the
  suggestion-text-size knob, so the reserve under-counted them on a large-text look; the constant
  stays only as a floor. The bar’s own horizontal padding is now subtracted from the available width
  too.
- **The ▾ no longer depends on cluster-selection mode.** That flag reaches the keyboard view
  asynchronously and changing it only re-applies the candidate highlight — it never re-renders the
  bar — so a render that preceded the flag carried no arrow until the next keyboard rebuild. The
  expand pane is board-agnostic anyway (it re-queries for a typed word and falls back to the pending
  row), so the arrow now appears wherever there are candidates at all, including the no-prediction
  boards with the custom toolbar row.

## 0.23.1+343

Built on Urik `0.23.1-beta`.

### 🚶 Walk capture — sentences spoken outside, reviewed at home

The whole feature, built with [白い熊 自由作業盤](https://github.com/ShiroiKuma0/shiroikuma-jiyusagyoban)
to one wire contract both sides implement (`docs/sister-app-contract-kxkb-gengoshima.md`, kept
identical in both repos). 自由作業盤 records the clips with its physical-key grabber — screen off,
phone in a pocket, a key press per sentence — and this keyboard decodes, reviews and hands the
finished sentences back for its 言語島 collection.

- **The clip door** (`voice_capture_offer` on the automation provider): up to ten recordings per
  call, each as a file descriptor, copied into app-private storage **inside the call** and verified
  before it counts — canonical 16 kHz mono PCM16 WAV, the declared byte length, an SHA-256 and a
  0.2–30 s duration. `OK:<uuid>` therefore means *written and fsynced here*, never "accepted for
  processing", because it is the other side's permission to delete its only copy of a recording.
- **A partial answer**: per-uuid refusals ride beside the acknowledgement, so one clip with a bad
  checksum in a batch of ten cannot cost the other nine theirs. A clip already held is answered as
  taken — the uuid is remembered past the sentence's own life, so a re-offer is answered rather than
  imported twice.
- **Decoding happens at home, not on the walk** — battery, OEM power management and a model that
  unloads between sentences all argue against transcribing outside. The decode reuses the dictation
  engine, its vocabulary bias and its watchdogs, with the idle unload held off for the run and mutual
  exclusion against the microphone.
- **The Walk capture review page**: transcribe everything behind a **progress dialog that names the
  step** (loading the model is seconds of native work and used to look frozen), play any recording,
  tap a word to correct it with **◂ / ▸** merging a run into one correction and **↺** restoring what
  was heard, **edit the whole sentence** where the recogniser put a period mid-utterance, delete what
  is not worth keeping, and send. A clip nothing was recognised in says so on its row instead of
  looking untouched.
- **The word marks are the dictation strip's own**, from one shared rule so the two can never drift,
  plus one the page adds: a colour for a word you corrected here.
- **Sending teaches what a dictation teaches** — the same correction and confirmation calls, and the
  recording **moves** into the private voice corpus rather than being re-encoded from samples.
- **The hand-over** (`gengoshima_intake`): sentences queue in app-private storage and go out in
  batches of fifty, leaving the queue only for the uuids 自由作業盤 names as stored — so a refusal, an
  app that is not installed and a phone that answered nothing all leave the queue intact and retry
  later. `gengoshima_pull` / `gengoshima_ack` mirror the same bookkeeping on this app's own door as
  the fallback a refused push would need.
- **One exported way in**: an action-only trampoline (`shiroikuma.kxkb.action.OPEN_WALK_CAPTURE`)
  that reads nothing from the intent and can open exactly one page, so a sister-app task reaches the
  review in a single tap while the settings activity itself stays unexported.
- **Close** on the review page closes the keyboard's UI outright, not one page of a settings tree
  nobody walked down.

### 🎨 Settable voice-review mark colours

- The four review marks — **unsure · unknown word · replaced earlier · corrected here** — are now
  colour rows in the 白い熊 kxkb UI page under **Rows → Suggestion bar**, with long-press ↺ to inherit
  like every other colour there. They are style knobs, so "apply to all keyboards" fans a choice to
  every keyboard, and the dictation strip and the Walk capture page always show the same four.
  Defaults unchanged.

## 0.23.1+338

Built on Urik `0.23.1-beta`.

- The inline-autofill path no longer writes diagnostic lines to the system log: the request, response,
  inflate-count and chip-size messages left in by `+337` are removed, with their `KxkbAutofill` tag. A
  failed chip inflate is still recorded in the keyboard’s own error log. No change in behaviour.

## 0.23.1+337

Built on Urik `0.23.1-beta`.

### 💾 Voice corrections in every default backup

- The **Voice corrections** backup category now starts selected: the dictation recordings and what you
  corrected in them, the training material that can’t be recreated. That applies on the Export/import
  page and on the automation contract alike. `LIST_CATEGORIES` reports it `on`, and an export with no
  item list includes it, so the sister-app backup batch carries it without any change on its side.
- The next-word statistics are now the only category off by default. The recordings add roughly 2 MB
  per minute of kept speech, streamed into the archive, never held in memory.

### 🔑 Autofill chips show up in the suggestion bar

- Inline autofill suggestions (passwords, logins) **no longer render as nothing**. A chip is a surface
  drawn by the autofill service, and inside the bar’s scroll view it was measured to zero width, so it
  stayed blank while the rest of the bar drew normally. It is now laid out at exactly the pixel size the
  framework reports for it.
- Chips are **requested at the real suggestion-bar height**, which is resizable here, instead of a
  hard-coded 40 dp. Each one is inflated within its own presentation spec, so an action chip’s narrow
  icon spec can no longer make the inflate fail and lose the chip.

## 0.23.1+335

Built on Urik `0.23.1-beta`. One subject: **dictation that learns from you, on the phone** — every
dictated word can be checked and corrected, every correction is kept with its recording, and the
recogniser is steered towards how you write.

### 🔍 Review every dictation

- **Suspect words are marked** before the text is committed. The engine now reports a confidence per
  word (its lowest token probability). Red means the recogniser was unsure, below a slideable
  threshold (default 15 %). Orange means the word is not in the dictation language’s dictionary,
  your learned words or your user dictionary. Numbers and Japanese are never marked.
- **The suggestion strip lists every dictated word**, marked ones coloured, with **✕** (close without
  learning) on the left and **✓** (accept) on the right. Accepting stores every suspect word you left
  standing as confirmed, and it is never marked again.
- **Only ✓ or the next mic press accepts.** Switching apps, hiding the keyboard or sending does not;
  the review waits for its field and comes back with it. It is **kept on disk**, so a keyboard
  process killed meanwhile does not lose it.
- **Tap any dictated word** — on the strip or in the text — and the correction box opens on it.
  **◂ / ▸** in the box pull the neighbouring dictated words in, so several misheard words become one
  correction („lukou i ostupu“ → one word).
- **Corrections typed by hand count too.** Backspace over a dictated word and retype it, and the
  change is found when you accept — word for word, or several words into one. Deleting or appending
  text is not mistaken for a correction.
- Marked words are also **underlined in the text field** where the app honours it (switchable).

### 🔁 Corrections apply themselves

- **A recognition you corrected once is replaced automatically from then on** — single words and
  merged runs alike, up to six words. On the strip it shows as the new word, in blue.
- Tapping a blue word opens the box as „houské → housky ↺ ✓“: edit the replacement, or **↺** to put
  the recognised text back. That records the recognition as right and stops the rule.

### 🎧 The voice corpus

- Each correction and confirmation is stored **with the recording of its sentence** (16 kHz WAV in
  the keyboard’s private storage), plus the recognised and the reviewed text. That is a personal
  training set for later.
- **Voice corrections page** (Voice input settings): every kept dictation with its date, language,
  length, text and what it taught; **▶ play**, **delete** (what it taught is forgotten with it),
  **delete all**.
- **Backup category “Voice corrections”**, opt-in. The recordings are streamed into and out of the
  archive, never read into memory; import merges without duplicating.
- **Keep all dictation audio** (off by default) also keeps sentences you accepted without corrections.
- Database schema 10 adds `voice_utterance` and `voice_word_event`. New tables only, migration tested
  against a real version-9 file.

### 🎯 The recogniser leans your way

- **Your vocabulary** — the user dictionary, every correction and every confirmed dictated word. Once
  Whisper starts one of these words, the tokens that continue it are boosted (shallow fusion in the
  greedy decoder). A word’s first token never is, so ordinary speech is not pulled towards the list.
- **Your typing** — your 5 000 most frequent word pairs. While Whisper writes a word you usually
  follow with certain words, their first token gets a quarter-strength nudge, and the continuation
  full strength once started. Nothing is predicted after a sentence end.
- The tokenizer is **read from your installed model** (the detokenizer’s `id_vocab`), so nothing
  extra is shipped. One slider, “Boost for your own words” (default 2.0, 0 = off).

### ✍️ Punctuation

- **Spoken punctuation**: *čárka, tečka, otazník, vykřičník, dvojtečka, středník, pomlčka,
  spojovník, tři tečky, uvozovky, nový řádek, nový odstavec* (English and Russian equivalents too).
  - Whisper’s own commas around a spoken mark are removed.
  - Accents the recogniser gets wrong still count („čarka“).
  - **„doslova“** (*literal*, *буквально*) before a mark word types the word itself.
  - Only the base form triggers, so „dej tam čárku“ stays a sentence.
- **Czech commas**: the comma before a subordinate clause that Whisper-small leaves out — že, aby,
  protože, když, který, ve kterém, jak… Never after a joining word („a že“, „i když“), never before
  a comparing „jak“ („tak jak“).

### 🩹 Fixes and smaller changes

- **Unreadable model files are reported** instead of “Voice recognition failed”. Files copied in by
  adb or a restore tool belong to the shell user and can’t be opened by the keyboard. Re-importing
  the model now replaces them with files the keyboard owns.
- The **😊 emoji button** in the suggestion bar is a setting (kxkb UI → Rows → Suggestion bar),
  **off by default**. The emoji picker stays reachable through a layout’s emoji key.
- A quick tap under the **resize grip** in the bar’s top-left corner now reaches whatever control
  lies beneath it — the first candidate, the review strip’s ✕ — not only the ✎ chip.
- Engine (`whisperIMEplus`, branch `kxkb`): per-word confidences and a `LogitBias` hook in the
  greedy decoder.

## 0.23.1+324

Built on Urik `0.23.1-beta`. One release, one subject: **the word database is never deleted by
code again** — and, found underneath, **it was never really encrypted either**. Three builds
(`+322` crashed at launch, `+323` wiped on every start) were the price of getting to the bottom
of it; the tag is `+324`, which restores what those two set aside.

### 🕳 What was lost, and why

On 2026-09-03 every learned word, user-dictionary entry and next-word pair on the phone vanished.
The backups taken afterwards faithfully exported the empty tables — a valid-looking archive with no
words in it — and a restore on a new phone in good faith brought back nothing. Only the backup
from 08-24 still held the words.

Three code paths **deleted** the database file. The database module built Room on the encrypted
file even when the SQLCipher passphrase came back null: the master key was bound to an *unlocked*
device, so any process start while the screen was locked — the lock-screen password field, a
sister app’s backup broadcast, a scheduled batch — could not decrypt it. Room opens lazily, so the
module’s “prevent data loss” catch never ran; the first query hit `SQLITE_NOTADB`, the platform
counted that as corruption, and Room’s default corruption handler deleted the file. The
application’s uncaught-exception handler deleted on the same error, and SQLCipher’s own open
helper deletes on corruption as well.

### 🗝 The key was thirty-two zeros

Underneath that: **every database this keyboard — and upstream Urik — ever made was keyed with 32
zero bytes.** The module zeroed the passphrase array in a `finally` right after building Room; Room
opens lazily; and SQLCipher keys from that array *by reference* at the open — nothing in the
factory, the helper or the configuration copies it. The encryption was nominal. A database that
answers to the zero key is now re-encrypted to the real passphrase on first sight, through
`sqlcipher_export` into a fresh file that is verified before it takes the original’s place; the
original is renamed `.rekeyed-<stamp>`, never deleted.

### 🛡 Never deleted, never opened without its key

- The file is **probed eagerly**, through SQLCipher with a handler that throws instead of deleting,
  before Room ever sees it. Readable with the real passphrase → opened. Keyed with the legacy zero
  key, or a plain file (the pre-encryption upgrade, or what an old build’s wipe left behind) →
  re-encrypted. Unreadable for good, or corrupt → **set aside** as
  `keyboard_database.unreadable-<stamp>` / `.corrupt-<stamp>` with its sidecars, and a fresh
  database made.
- A passphrase that merely cannot be decrypted *right now* (a keystore hiccup) leaves the file
  **untouched**: the keyboard runs on an in-memory stand-in for that session and ends its own
  process at the next quiet unlocked moment so the real store comes back. Only a run of such
  starts while unlocked is taken as permanent.
- New master keys carry no unlocked-device binding — the trigger of the whole loss; keys made by
  earlier builds are re-wrapped on their first successful use. A stored passphrase is decrypted
  whether or not a lock screen is still set, so removing your lock screen no longer locks you
  out of your own words.
- Room opens through open helpers whose corruption handlers **move aside** rather than delete;
  the application’s uncaught-exception handler moves aside too.
- **Every set-aside copy is merged back.** Once per process the keyboard looks for
  `keyboard_database.{unreadable,corrupt,rekeyed}-*` files, opens each with whatever key fits —
  the zero key, the real passphrase, or none — and merges its user dictionary, learned words and
  next-word pairs into the live database through the backup engine’s row-merging import, then
  renames it `.recovered-<stamp>`. That is what brings back what `+323` set aside.

### 💾 A backup never lies about the words again

The three dictionary parts are **refused** — reported as failed, no entry written — while the
database in use is the stand-in, on export and import alike, so a batch backup can never again
produce an archive that looks complete and holds nothing; the Settings part drops its key-mappings
section in that state instead of exporting it empty. The Export/import page shows a red notice
while it lasts.

### 🧰 Along the way

- SQLCipher’s native library, and the error log, are loaded before `super.onCreate()` — Hilt now
  builds the database eagerly in there (`+322` crashed for want of this).
- New tests drive the whole open decision tree against a real file, the corruption-to-set-aside
  handlers, the backup refusal on a stand-in, and the set-aside merge end to end on real Room
  databases; the three upstream recovery tests that documented the old delete-and-retry path are
  retired. Suite: 2 021 green.

## 0.23.1+321

Built on Urik `0.23.1-beta`. Four things you reported, each traced to its root: times and decimals
typed on the Czech and English boards stay whole; the candidate bar shows the English pronoun the
way it will be committed; English proper nouns come out capitalised; and every key vibrates — at a
strength the slider actually controls.

### 🔢 “12:00” no longer becomes “12: 00”

The `+312` rule that keeps a colon, comma or period inside a number was tested on a geometry the keys
never produce. On our boards the digits are compass keys typed as letters, so “12” **composes as a
word**; the `:` then commits the candidate “12 ” first and eats that auto-space — but judged the
number rule on the space itself, never seeing the “2” behind it. And even when the space was deferred,
the next digit started a new “word” and consumed the deferred separator one key later. Both halves
are fixed: the mark now reads the character *behind* the space it eats, and a digit that continues
`<digit><:,.>` **drops** the deferred separator while a letter still takes it. “10:35”, “3,14” and
“1,000” stay whole; “10. května” and “bod 3: text” keep their space.

### 🔠 The bar shows “I”, not “i”

Mid-sentence, the candidate bar offered the lowercase “i” while Space committed “I”: the pronoun rule
ran only on commit. It now applies where the bar is built — the typed lead, the cluster candidates,
the expand pane and the swipe bar — so what you see is what lands, for “I’m”, “I’ll”, “I’ve” and “I’d”
too. Every pronoun site now also reads the **layout** language rather than the primary one, so the
Czech “i” on the Czech board is no longer capitalised when English is your primary language, and a
swiped word looks up your learned casing under the language it was learned in.

### 🇬🇧 Proper nouns are capitalised on the English board

“czech” and “english” were offered lowercase because the bundled dictionaries carry **no case at
all** — every one of their 137 000 English entries is lowercase, “monday”, “london” and “john”
included. A generated overlay (`dictionaries/en.cased`, 9 601 words) now gives the English board the
proper surface of names, places, days, months, nationalities and holidays: a dictionary “czech” is
shown and committed as “Czech”, on the flat boards’ typed lead as well, so the word you typed lowercase
comes out capitalised on Space. Long-press Space still commits exactly what you typed, and a word you
taught the keyboard keeps the casing you gave it. The list is derived with hunspell — a word it rejects
lowercase but accepts capitalised is a proper noun — plus a hand list for the words it knows in both
cases (English, French, German, John, China, Japan, Bible, Christian…). English only for now: the
Czech dictionary has the same limitation (“anglie”, “praha”, “čech”), but hunspell’s hundred thousand
Czech surnames collide with colloquial spellings (teda, mlíko, todle), so a Czech list needs curating.

### 📳 Every key vibrates, and the strength setting means something

With haptic feedback on, only Space, Enter, Backspace and the candidate bar clicked — the letters
were silent. Every compass, cluster and column key has its own touch handling that never fired the
click (the mic key alone did); all of them now click on touch-down, by key kind. And “255 still
super weak”: the strength was only an amplitude on ~30 ms pulses, faint on most motors even at full
drive — and on a vibrator without amplitude control (Huawei’s, typically) the slider changed
**nothing**, while the settings preview silently did nothing there too. The strength now also scales
the pulse **length**: 128 is the previous feel, 255 twice as long at full amplitude, 1 a quarter.
The settings preview plays the real letter click at the chosen strength, so you can judge it there.

## 0.23.1+320

Built on Urik `0.23.1-beta`. The sister-app automation is rebuilt to contract v2: the keyboard now
answers a backup request out of the box, and can hand its whole state to 白い熊 応用管理 — and take
it back — so a wiped phone can be restored with the words this keyboard learned still in it. Flick
sectors also stop losing off-axis flicks.

### 💾 The keyboard can be backed up *with its data*, onto a clean phone

A new **data door** — a `ContentProvider` at `shiroikuma.kxkb.automation` — lets 応用管理 export this
keyboard's entire state and restore it later. The backup travels through a **file descriptor the
caller opens**, never a path, so it lands inside the caller's encrypted, checksummed archive instead
of beside it. `import` lives only here, never on the broadcast surface: an import that any app on the
phone could trigger would let any app on the phone wipe the keyboard.

Because a broadcast cannot say who sent it, the caller is identified three ways — its **exact package
name** (never a `shiroikuma.*` prefix, which any sideloaded app could take), a **uid cross-check**
against what the kernel reports, and a **pinned signing certificate**. A caller that fails any of the
three is refused with a reason, not an exception.

### 🔓 The authorization token is now optional, and off by default

Automation used to ship closed: the switch was off, and every request had to carry a 48-character
secret pasted from this app's settings into the caller's. **A pasted secret cannot survive a wipe** —
which is precisely the situation the backup exists for. So the master switch now ships **on**, and a
new **「Use authorization token?」** switch (default **off**) decides whether a token is wanted at all.
A token sent to the keyboard when it is not asking for one is **ignored, never refused**, so a caller
configured long ago keeps working. The token row is hidden unless it is actually being asked for.

### 📝 A backup now says plainly what it contains

The export categories are what the backup app shows you when you choose what to save, so they now
name what they actually hold rather than what they are called internally: **Learned words (words
saved from your typing)**, **User dictionary (words and shortcuts you added)**, **Next-word
predictions (word pairs from your typing)**, **Blocked words (words you told it to forget)** and
**Per-app layout memory (which keyboard each app opens)**. A keyboard's backup carries text you
actually typed, and the list you tick should say so.

### 🔒 The lock-screen keyboard survives a restore

Restoring an app ends with it being force-stopped immediately, by design — otherwise the shutting-down
process writes its cached settings back out and silently undoes the restore. That kill also discards
any settings write that was merely *scheduled*, and the **lock-screen (Direct Boot) keyboard choice**
was the one such write on the restore path: it lives in device-protected storage, outside the normal
settings store, because it has to be readable before the phone is first unlocked. It is now written
synchronously. Everything else restored was already durable, so the learned-words and user-dictionary
corpora were never at risk — but the setting deciding *which keyboard exists on the lock screen of a
freshly restored phone* was.

### 🧭 An off-axis flick reaches the direction the key actually has

A compass key rarely carries all eight positions, yet every key was split into the same plain 45°
sectors — so a flick aimed at the one direction a key *does* have could land in an empty neighbouring
sector and commit nothing. Each key's sectors now widen to the positions it really carries, resolved
against the face that would actually commit (so a binding on the base key and a character on the
shifted face both count). A key with a bare centre keeps the plain sectors, and a flick towards
genuinely nothing is never dragged into a populated direction. The direction also follows the finger
through to the release point now, instead of freezing once the gesture passed a threshold.

### 🐛 Fixes

- **The automation service could kill the keyboard.** Once a foreground service has been requested,
  Android requires it to actually go foreground — and kills the process if it does not. Two paths that
  ignored a stale or malformed request returned *before* doing so, so a caller retrying with an expired
  job id could take the keyboard down with it. It now goes foreground first, then decides.
- **The exported receiver could not be heard from.** The app's `<queries>` block declared an
  InputMethod intent but named neither automation caller, so on Android 11+ those apps were invisible
  to us — which does not merely lose the reply, it fails the caller identity check outright.
- A caller-supplied descriptor is no longer left open if the export service fails to start, and a
  restore is spooled to disk rather than read whole into memory.

## 0.23.1+316

Built on Urik `0.23.1-beta`. The em and en dashes get a spacing rule per language — tight where the
language closes them up, spaced where it does not, and one keypress between the two.

### — The dash is entered tight, and Space opens it up

- Both dashes were committed with a space on each side, on every board. The rule had been written
  for the Czech pomlčka and swept everything else along with it: English came out `word — word`,
  and a range like `1999–2003` could not be typed at all.
- **English and Czech now enter a dash tight** — it eats the auto-space the word before it left and
  adds none behind, so `word—word`, `slovo–slovo` and `1999–2003` all come out whole.
- **The spaced form is one keypress away:** press Space with the cursor right after the dash and it
  is rewritten in place as ` – ` — a space in front, a space behind — ready for the next word. Type
  the next word instead and the tight form stands. That is the Czech contract in full: the tight
  dash for ranges and compounds, the spaced pomlčka between clauses. It is also why tight is the
  default — the spaced form can always be reached afterwards, the tight one could not.
- The rewrite is careful about the edges: nothing composing, no leading space unless a real word
  ends in front of the dash (a dialogue dash at the start of a line keeps its margin), never in a
  URL or email field, never on a long-press Space (the literal escape), and it disarms the
  double-space period, which would otherwise have eaten the dash's trailing space into `slovo –. `.
- **Russian keeps the spaced тире** by default, for both dashes — it is the one language that never
  closes them up. The Space rewrite can never fire there: the mark is already written spaced.
- The rule follows the **board you are typing on**, not the primary language in Settings. The first
  cut read the primary one, which does not move when you switch boards — so with English primary the
  Russian board stayed on English's tight dash.

### 🇷🇺 The Russian boards make the en dash the prominent one

- All three Russian boards that carry a dash had the **em** dash in the prominent slot. In `3+2 4c`
  and `Я cluster 4c` it sat on the cluster band's left end and was duplicated on the left and down
  flicks; the band and the left flick now carry the **en** dash, and the em dash keeps the down
  flick. In `12c` a whole key was the em dash; its glyph is now the en dash, with the em dash on its
  down flick.
- The en/cs boards already carry both on the hyphen key (up-left and up-right), so Russian now
  matches the family. `ru 10c` and `ЯВЕРТЫ 10c` carry no dash on any page and were left alone.

## 0.23.1+313

Built on Urik `0.23.1-beta`. Small layout work: the candidate toolbar reordered and given a
select-all, Backspace moved next to Enter on every Japanese board, and the 携帯 grid's third row
put back on the grid.

### ⌨ The candidates row

- `:@)` moves in front of the `"…"` quote pair, so the two quote pairs no longer sit side by side
  and the smiley keeps its place among the plain literals.
- A **select-all** entry — `[All]` — is added directly behind `[Paste]`. The token was already
  understood (it runs the editor's select-all, like `[Paste]`/`[Copy]`/`[Cut]`), but no built-in row
  had ever used it.
- Both changes land in all four built-in rows: the general/English default and the Czech, Russian
  and Japanese ones. A language whose row you have edited yourself keeps your version — the
  built-in defaults are what changed.

### ⌫ Backspace sits left of Enter on the Japanese boards

- All four Japanese boards — 携帯, 五十音, かな and 5×10 — carried Backspace at the far end of the
  bottom row, with Enter four keys to its left. Backspace now sits immediately **left of Enter**:
  `… | Space | ⌫ | ⏎ | …`, the pairing the English and Czech boards already use (GNU 10c:
  `Space(3) | ⌫ | ⏎ | 🎙`).
- Applied to all three pages of each board — letters, numbers and symbols — so the bottom row is
  identical wherever you are.

### 📐 The 携帯 third row aligns again

- The row `→| ま や ら 日本語` rendered narrower than the rows above it, its kana off-column: the
  Space key carried a width of two cells inside a five-column grid, so the row totalled six units.
  Rows are weighted to the full keyboard width, so those six units were squeezed into the width of
  the other rows' five.
- Space is back to one cell — the row totals five units and `ま や ら` line up with `あ か さ` and
  `た な は` above. Its `日本語` label is drawn at 0.85 scale so it still fits the narrower key, the
  same remedy the GNU 10c bottom row uses for its `Esc`/`Ctrl` labels.

## 0.23.1+312

Built on Urik `0.23.1-beta`. Two spacing/prediction repairs: a typed **apostrophe** no longer
destroys the cluster word being predicted, and a `:`, `,` or `.` **inside a number** no longer
splits it with a space.

### ’ Cluster prediction survives a typed apostrophe

- The apostrophe is deliberately not a cluster terminator — it is a contraction character, so it
  joins the centre-letter buffer. The constrained dictionary walk then demanded a literal `'` at
  that tap position, and no dictionary holds `notes'`: the possessive is an open class. The walk
  went empty and the bar fell back to a similarity guess at the raw centre letters, so `notes` (the
  tapped centres `titeh`) became **`titch`**, and the next tap **`titch'h`**.
- The taps **before** the apostrophe are now resolved as a word of their own and the apostrophe is
  re-attached: `notes'`, and with one tap on the `sh)` key — whose band holds the possessive `s` —
  `notes's`.
- Only the possessive is synthesized. Every other ending is closed-class: `it'll`, `we've`, `don't`
  and `o'clock` are dictionary words the whole-buffer walk finds by itself, and hanging endings on
  every band word ranked the huge frequency of `in`/`on` above the real one — `In'll`, `On'll`, then
  `It'll`. An unattested ending is offered only for a head the dictionary already knows an
  apostrophe form of (`it'` → it'll/it's, so `it'd` is offered; `in'` → nothing, so `in'll` is not).
- Evidence beats frequency: a synthesized form is always ranked under the weakest attested form of
  the same buffer, so a rare real contraction outranks a common wrong head.
- An apostrophe form inherits its **head word's** standing — dictionary frequency and your own
  usage — so whatever led the bar before the apostrophe still leads after it.
- Learned words and your user dictionary take the same possessive split, so a name only you have
  taught the keyboard still carries `'s`. The cs boards' `’` and the en boards' `'` are canonicalised
  to one character first.

### 🔢 A time, a decimal and a thousands separator stay whole

- Every punctuation commit on a cluster board appends a trailing space, even with nothing composing,
  so a Czech 24-hour time came out as `10: 35`, a decimal as `3, 14`, English thousands as `1, 000`.
  (Flat boards were unaffected — that path adds no trailing space at all.)
- A `:`, `,` or `.` typed straight after a digit now **holds its space back** on the same rule the
  quotation-pair spacing uses: it is deferred, not dropped, and only a following **word** consumes
  it. So the rest of the number arrives glued — `10:35`, `3,14`, `1,000`, `3.14` — while the
  readings that really do end a clause get their space back the moment a word follows: `bod 3: text`,
  the Czech ordinal `10. května`.
- `?` and `!` never sit inside a number and keep their space as before.
- Because `10.` no longer leaves whitespace behind it, auto-capitalisation stops arming on a Czech
  ordinal — `10. května` stays lowercase.
- The one trade-off: a list of **bare** numbers typed as `1, 2, 3` glues to `1,2,3`, since digits do
  not consume the deferred separator — the other side of the decimal comma.

## 0.23.1+309

Built on Urik `0.23.1-beta`. Punctuation, brackets and dashes typed **inside quotation marks** now
space themselves the way words already did.

### 🔤 A mark inside quotes no longer strands its space

- Typing `,` or `.` inside „…“ / “…” / (…) pushed a space in front of the closing mark — „Ahoj, “
  instead of „Ahoj,“. Words learned this rule long ago: a commit that lands before a closer holds
  its space back and hands it to the next word. Every mark now does the same, so the space appears
  only when the following word starts — „Ahoj, světe“.
- Applies to `.,?!:;`, the ellipsis, closing brackets and quotes and both dashes, on the cluster
  path, the auto-spacing path and the ellipsis path alike.
- The decision is made from the character actually sitting after the caret, so every language's
  quotes are covered at once — “…”, „…“, «…», (…), […], {…}.

### ➡️ Openers and dashes write the space they expect

- The mirror case: `(`, `[`, `{`, `"`, `“`, `‘` and the dashes keep the space **before** them — but
  inside quotes there was none left to keep, so they glued to the word: „Ahoj(“. They now write it
  themselves when the character before really ends a word (a letter, a digit, or a mark that closed
  one).
- Nothing is added after a space, after another opener or dash, at the start of a line, or in URL
  and e-mail fields, where an injected space would break the address.

### ➖ The en dash is a real keyboard character again

- `–` (U+2013) was never registered as a word terminator — only the em dash `—` was — so on every
  cluster and flat board it was appended to the tapped centre letters and corrupted the word being
  composed. It is now a spaced dash alongside the em dash: it ends the word, keeps the space before
  it and takes one after — „slovo – slovo“.

### 🔗 The `()` and `[]` entries in the candidate row

- The custom-row cursor pairs — `(…)`, `[…]`, `{…}`, `„…“`, `«…»`, `"…"` — open a group exactly like
  a typed bracket, so they take the same separator: tapped straight after a word inside quotes they
  now give „Ahoj (|)“ instead of „Ahoj()“, with the caret still between the brackets.
- Japanese is exempt (「…」 hugs its text, as the language requires), as are URL and e-mail fields;
  date templates and plain literals are untouched.

## 0.23.1+306

Built on Urik `0.23.1-beta`. Each app now remembers its keyboard **per fold state and orientation**,
not just per app.

### 🖥️ A layout per app · per fold state · per orientation

- Until now the layout a switch picked was remembered **per language** — one setting for the whole
  device. Choosing one board for Termux with the phone half-open and a different one folded wrote
  the same setting twice: the second choice replaced the first, and both fold states showed it.
  Size, colours and split already varied per fold state; **which keyboard** did not.
- Each app now remembers a **language and layout together, separately in every fold state and
  orientation** — folded, half-open and unfolded, portrait and landscape, six independent slots per
  app. Set Termux to a compact cluster board folded and a wide QWERTZ half-open, and each stays
  where you put it.
- The switch happens **the moment you fold, unfold or rotate**, not at the next time you tap a text
  field. The keyboard that opens is already the one that geometry belongs to.
- A fold state you have never chosen in falls back to the language that app last used, so it opens
  in something sensible rather than blank — and becomes independent the instant you pick a layout
  there.
- Activating a layout in the **Library** still sets the per-language default, which is what apps and
  fold states with no choice of their own follow.
- The bindings are carried in the **Per-app** category of a backup, so export/import and the 保存復元
  automation preserve them.

## 0.23.1+305

Built on Urik `0.23.1-beta`. The backup contract learns to say which categories start ticked, and a
running headless export can now be stopped.

### ☑️ The keyboard states its own default selection

- `LIST_CATEGORIES` — the answer an automation app draws its item picker from — now carries the
  contract's fourth field: `id⇥label⇥parent⇥on|off`. Whether a category starts ticked is the
  keyboard's to state, not the caller's to guess. The parent field stays empty because these parts
  are flat, but it is positional, so it is still sent.
- **Next-word predictions** is the one category that starts **off**. The statistics rebuild
  themselves from ordinary typing, so nothing you authored is lost by leaving them out of a backup;
  everything else — appearance, settings, layouts, the user dictionary, learned words, blocked
  words, per-app memory — still starts ticked.
- The Export / import page already read the same flag, so the in-app sheet and an automation app's
  picker now open on the same answer. An `EXPORT_STATE` that names no categories means that default
  set rather than literally everything.

### ⏹ A headless export can be cancelled

- A third broadcast action, **`shiroikuma.kxkb.action.CANCEL_EXPORT`**, stops the export that is
  running. It sits on the same exported receiver behind the same token, takes an optional `reply_id`,
  and answers nothing at all — it is fire-and-forget by design.
- The stop is a flag the write loop checks **between entries**, so the archive unwinds at a clean
  boundary. Nothing is interrupted mid-write, no thread is killed, and the process is never
  terminated.
- **A cancelled export leaves the backup directory exactly as it found it.** Every export is now built
  as `<name>.zip.part` and renamed to its real name only once the archive is complete; the partial is
  deleted on cancel and on every other failure alike. No short archive, no stray file — and because
  a `.part` is not a backup name, one can never be offered for import or counted as your last backup.
- The request that started the export still gets its single terminal answer, `ERROR:cancelled`, so a
  run is proven ended rather than left to finish unseen.
- **Safe to send at any moment**: with nothing running, after the export already finished, or for a
  different run, it is a silent no-op — not an error, not a crash.
- The in-app **Export** button writes through the same `.part` path, so a failure there can no longer
  leave a half-written backup in the directory either.

## 0.23.1+304

Built on Urik `0.23.1-beta`. The lock-screen keyboard becomes a choice, and the GNU 10c boards get
their bottom row straightened out.

### 🔒 Choose the lock-screen (before-first-unlock) keyboard

- The Direct Boot keyboard — the one you get on the lock screen after a reboot, before the phone has
  been unlocked once — is no longer hardcoded to GNU 15c. The new default is **GNU QWERTY 10c**.
- A **Lock-screen keyboard** section in the 白い熊 kxkb UI page (between Voice input and Apply to all
  keyboards) picks it: **Layout before first unlock**, listing the bundled boards with the GNU family
  first and the language boards under their native language names.
- Only **bundled** layouts are offered, by design. Custom and edited copies live in
  credential-protected storage that is unreadable before first unlock, so choosing one would silently
  render its unedited stock original; hardware keymaps aren't soft boards at all.
- The pick is stored in **device-protected storage** — the one place the lock screen can read, and
  the same mechanism the cold-start window-height cache uses, so it resolves synchronously on the
  show path with no DataStore access.
- **It cannot leave you without a keyboard at the PIN field.** The chain is: your pick, if its layout
  is still present → GNU QWERTY 10c → the built-in code QWERTY. A malformed or path-escaping id is
  rejected when read, a missing store reads as the default, and the before-unlock layout load now
  always succeeds instead of being able to fail.
- The choice travels in the Export / import **Layouts** category, so a restore doesn't silently drop
  it back to the default (device-protected preferences sit outside the settings store).

### ⌨️ GNU 10c bottom rows aligned to the grid

- On **GNU 10c** and **GNU QWERTY 10c** the bottom row held ten keys across a ten-column grid's worth
  of width — twelve units squeezed into ten, so every key in it was narrower than the letters above
  and the spacebar wasn't really three keys wide.
- The **`:`** key and the **`?,!`** cluster are gone, leaving `Shift | Tab | Esc | Ctrl | Space | ⌫ |
  ⏎ | 🎙` — eight keys, exactly ten units, flush with the rows above, with a spacebar of exactly
  three key widths.
- **Esc** and **Ctrl** now carry a smaller label font so their multi-character names fit inside the
  key instead of running to the edges.
- The punctuation moves up: the row's leftmost key becomes the **`:.,`** cluster — tap for `.`, slide
  left for `:`, right for `,` — with **`?` on the up flick and `!` on the down flick**.

## 0.23.1+302

Built on Urik `0.23.1-beta`. The keyboard joins 白い熊 自由作業盤's 保存復元 backup batch.

### 🤖 The 保存復元 state-export automation contract

- The keyboard now answers the **sister-app backup contract**, so 白い熊 自由作業盤's 保存復元
  project can back it up **headlessly** in the same run as every other app — no Activity, no taps.
- Two exported broadcast actions: **`shiroikuma.kxkb.action.EXPORT_STATE`** runs the export, and
  **`shiroikuma.kxkb.action.LIST_CATEGORIES`** enumerates the backup parts for the caller's
  checkbox picker (`id⇥label` per line). Neither is protected by a permission — **the token is the
  gate**, and both are dead until the switch below is turned on.
- The headless export goes through the **same engine as the Export / import page** — one ZIP, the
  same parts, the same format — so an automated backup restores exactly like a manual one. It
  honours a `path` extra (an absolute directory that overrides the configured backup directory) and an
  `items` extra (a comma-separated subset of category ids).
- The reply is a **fresh broadcast** carrying `OK:<path>|<bytes>|<human size>|<n> categories`, or a
  distinct `ERROR:…` line — exactly one reply per request. No Binder is ever handed over and the
  ordered-broadcast result is never relied upon, because EMUI severs both between third-party apps.
- **Progress broadcasts report real numbers, never a percentage** — `区分 3/8 — 学習した単語`, with
  structured `current`/`total`/`unit` extras alongside, throttled to at most one every 500 ms and
  always sending the final one.

### 🔑 Automation switch and token

- Two new rows sit **inside the Export / import section** of the 白い熊 kxkb UI page, right below
  the Export / import entry — because this is a backup feature, and it belongs where backup lives.
- **Automation export** — a master switch, **off by default**. Nothing external can reach the
  keyboard until it is on.
- **Automation token** — a 24-byte random secret shown abbreviated; **tap the row to copy the whole
  token**, or hit **Regenerate** on the right to roll it (pasted copies then need updating). The
  token is compared in constant time, lives in its own private preferences file, and is **never
  included in a backup ZIP**.

### 📛 One uniform backup filename

- Backups are now named **`shiroikuma-kxkb_<yyyy-MM-dd_HH-mm-ss>.zip`** — no version, no `_backup`
  suffix, no decoration — from the Export / import page and the automation path alike. Every 白い熊
  app writes its backups into one shared directory, so they must sort and read uniformly.
- The "last backup" line and the import picker now **filter by the app's own prefix**, so a directory
  full of sister-app backups no longer offers you somebody else's ZIP. Backups written under the
  old name are still recognised.

## 0.23.1+301

Built on Urik `0.23.1-beta`. The Export / import buttons get the ArcaneChat treatment.

### 💊 ArcaneChat-style button bar on the Export / import page

- The bottom button line now mirrors ArcaneChat's export/import dialog: **Cancel alone on the
  left** (closes the page), **Import and Export grouped on the right**.
- All three are **true round pills** — black fill, fully rounded corners, a thin yellow stroke,
  yellow text, compact padding, and a translucent-yellow ripple on press — replacing the two
  stretched half-width buttons.
- The grant-access button shares the same pill styling.

## 0.23.1+300

Built on Urik `0.23.1-beta`. The Export / import page gets the Kōjiki look.

### 📦 Export / import page in the Kōjiki sheet format

- The whole page now lives in **one bordered rounded box** (yellow stroke, rounded corners, inset
  from the screen edges) — the same surface as Kōjiki's export/import sheet — with a **centred
  bold title** and the dim intro line at the top.
- The **backup directory is a bordered, clearly-tappable box** of its own: a small yellow label over
  the path in bold, shown **warn-red when unset**; the last-backup line sits directly beneath it.
- A thin yellow divider separates the directory area from the checklist — bold **Select all** over
  the flat list of part checkboxes, all with yellow-tinted boxes — and a second divider closes
  the checklist before the **Import | Export buttons, side by side at equal width**.
- The All-Files-Access gate (red warning + grant button) keeps its place between the intro and
  the directory box.

## 0.23.1+299

Built on Urik `0.23.1-beta`. A small settings-page release: the 白い熊 kxkb UI page opens on the
things you reach for, each under its own heading.

### 🧭 kxkb UI page restructure

- **Export / import moved to the top of the page** — it was the very last row; now it is the
  first section, a real bold word-underlined heading (like Voice input) with the navigation row
  beneath it, separated from the rest of the page by the full-width divider line.
- **Voice input** follows as the second section, now opening its own divider block.
- **"Apply to all keyboards" is a section of its own** — the toggle no longer floats between
  Voice input and Geometry; it sits under its own underlined heading in its own divider block,
  and Geometry opens a fresh block below it.
- The now-unused divided-switch row layout was removed.

## 0.23.1+298

Built on Urik `0.23.1-beta`. The edit-once release: keyboard-look edits finally apply everywhere
by default instead of forking the one keyboard on screen, and the nine en/cs flat and cluster
boards get a redesigned bottom row.

### 🎨 Apply to all keyboards

- New **"Apply to all keyboards" toggle** at the top of the 白い熊 kxkb UI page (default **ON**),
  sitting between the Voice input section and the Geometry heading. Until now every colour, font
  or size edit stuck only to the exact (app · layout · geometry) combo the keyboard was last
  shown in — right for sizes, maddening for colours, which had to be re-set per app and layout.
- With the toggle on, an edit propagates **only the knob just touched** — never the whole look
  snapshot of the current keyboard: **style knobs** (all colours, font families, weights, bold,
  corner radius, border width) go to every geometry baseline **and** every stored per-app/layout
  fork, so they hold everywhere — including layouts and apps never customised, which inherit the
  baselines from then on; **dimension knobs** (heights, width, split, offsets, scales, display
  mode, floating rect) fan out to every app and layout but stay **confined to the geometry being
  edited**, so the folded keyboard's height can never overwrite the unfolded one's.
- Toggled off, edits behave exactly as before: strictly per current app · layout · geometry.
- Page restructure: **Voice input is now a real section heading** (bold, word-underlined, with
  its divider) like Geometry, with the navigation row beneath it; the next divider block opens
  with the new toggle and then the Geometry heading.

### ⌨️ Flat/cluster boards: bottom-row redesign

- The nine en/cs boards (QWERTY/QWERTZ 10c and the Q/QZ cluster 4c/9c families) get a rebuilt
  bottom area: **backspace moves up to the end of the home row**, **Enter to the end of the
  punctuation row**, and the bottom row becomes Shift | **!** | **?** (carrying the
  altGr/sym/Num layer flicks) | a **4-wide spacebar** | . | , | mic.
- On the flat boards the apostrophe becomes a case key — `'` normally, `"` when shifted. The Tab
  compass key is dropped and all custom width classes removed: every bottom-row key is a uniform
  width except the spacebar.

## 0.23.1+296

Built on Urik `0.23.1-beta`. The flat-board typing release: the swiping boards finally run the
real cluster typing model — the typed word always leads the bar, long-press Space commits and
learns it — and the Samsung long-press-Space swallow is fixed at its root.

### ⌨️ Flat boards get real cluster mode

- The flat swipe boards (en/cs/ru 10c, QWERTY/QWERTZ/ЯВЕРТЫ, ru 12c) never actually ran in
  cluster mode: the small `;.:`/`?,!` cluster keys live only on the numbers/symbols pages, and
  cluster bands are published from the letters page only — so the `+292` typed-word-leads-the-bar
  path, Space-commits-from-the-bar, and the long-press-Space literal-commit-and-learn escape were
  all silently inactive on-device. The letters page now also reports its flat letter keys, and
  either signal activates cluster mode.
- Result on every swiping board: the **directly typed word is always candidate #1** in the bar —
  prepended unconditionally, so a common word ("sebou") can never be crowded out of its own bar
  by frequency neighbours again — plain Space commits exactly what was typed, and **long-press
  Space commits the literal word, learns it (and boosts its personal ranking even when it is
  already in the dictionary), and enters the space** — identical to the cluster boards.

### 🛠 Samsung long-press-Space swallow

- On One UI, holding Space flashed a "Mezerník" tooltip and then did **nothing** — no space, no
  commit. Root cause: the key recycler's `setOnLongClickListener(null)` still marks a view
  long-clickable (AOSP sets the flag even for a null listener), so every key was framework-long-
  clickable; One UI popped a tooltip with the key's accessibility label, marked the long press
  handled, and swallowed the release click.
- Keys are now created explicitly non-long-clickable (backspace's real long-press listener
  re-enables itself), and the Space long-press always consumes and acts itself — when neither the
  literal-commit escape nor the punctuation popup applies, it commits the space directly, leaving
  nothing for OEM long-press machinery to eat.

## 0.23.1+295

Built on Urik `0.23.1-beta`. The Samsung release: the Galaxy Fold 5 dictation crash fixed, and the
voice timing settings turned into fine-grained sliders.

### 🛠 Samsung dictation crash

- On Samsung (Galaxy Fold 5, One UI): **every dictated sentence killed the keyboard** — One UI
  restarts the input connection after each committed text, which rebuilds the keyboard while the
  "Dictating…" indicator is visible; the cached indicator view was still a child of the previous
  suggestion bar, and re-adding it threw "The specified child already has a parent" on the main
  thread (One UI's crash-loop dialog after repeats). Diagnosed from the device's dropbox crash
  records retraced against the release R8 mapping.
- Fixed with detach-first at every indicator add-site — which also cures the inverted symptom
  (the indicator silently NOT appearing after a rebuild, because a stale parent skipped the add).
  The voice engine itself was blameless: pure-CPU ONNX, no device-specific inference issue.

### 🎚 Slideable voice timings

- **Silence before stop** and **End dictation after silence** are now sliders in the house style
  (live value while dragging, persisted on release) instead of fixed four-value pickers:
  200–2000 ms in 100 ms steps, and 1–30 s in 0.5 s steps — 3.5 s is a real choice now.
- The session-end value is stored in milliseconds (the legacy seconds key migrates transparently;
  a previously chosen value carries over exactly). **Fresh-install default: 2.5 s** (was 10 s).

## 0.23.1+292

Built on Urik `0.23.1-beta`. The spacing-and-pairs release: correct word separation around
„quotes“, brackets and parentheses on every input path, a literal Space after cursor movement, the
typed word restored to its own candidate bar on the flat boards, and valid centre-letter words
rescued on the cluster boards.

### ⌨️ Spacing around paired punctuation

- **Inside „quotes“/() words stay separated**: a commit that suppresses its trailing space (the
  cursor sits at „word“| before the closing mark) now remembers that the separator is still owed —
  the next word started there, typed or swiped, gets its space inserted automatically; any other
  input (space, punctuation, backspace, Enter, a cursor jump, a field change) cancels it. No space
  ever precedes the closing mark, and words never glue.
- **Typing right after a closing pair**: a new word begun at "(test)|" (arrow-out of the pair, the
  composition finished by the arrow) auto-inserts the separator — ")]}»" always; quote glyphs only
  when preceded by a letter, which correctly distinguishes the just-closed Czech „…“ from a
  just-opened English "…" (the same U+201C glyph); apostrophes excluded so elisions and
  contractions still glue.
- **The auto-inserted separator is pre-announced** through the expected-selection queue like every
  other text operation — committed bare it desynced the composing bookkeeping (the cursor was
  pulled back one position mid-word and the following word's letters came out REVERSED on the
  cluster boards).
- **Space after an arrow is literal**: the arrow flicks now clear the pending next-word (bigram)
  candidates, so arrowing out of a pair and pressing Space inserts a space instead of committing a
  stale prediction (tapped keys already cleared them; the flick path bypassed it).

### 🔤 The typed word in its own bar

- The flat 10/12-column boards run in cluster mode — Space commits from the bar — yet the spell
  checker excludes exact matches, so the word you actually typed ("test") was missing from its own
  candidate row. The typed buffer now leads the bar whenever it was typed on flat keys (no cluster
  ambiguity); true cluster centre-letter garbage stays excluded.
- **Cluster centre-word rescue**: the frequency-capped candidate pool truncated valid centre-letter
  words — "hit"/"fit"/"lit" on English, Czech "dít" via the folded centres, rare words like "luft".
  A singleton re-query of the exact centres merges them past the cut, ranked naturally.

## 0.23.1+287

Built on Urik `0.23.1-beta`. The swipe-and-correct release: glide typing on all the flat 10/12-column
boards with native-language ranking, one-tap correction of already-committed words with an
in-keyboard word editor, a per-language Learned words maintenance page, and a second round of
Czech dictionary cleanup.

### 👆 Swipe typing on the flat boards

- The seven 10-column boards (en/cs kxkb + QWERTY + QWERTZ, ru kxkb + ЯВЕРТЫ) and the ru 12c
  converted from compass keys to **flat tap keys with long-press (XK) accents** — swipe-capable;
  bottom-row punctuation keys at standard width, only Space stays wide.
- Eleven root causes fixed to make swiping work and rank natively, among them:
  - the detector was disabled on any layout containing a flick key — now a two-gate design
    (user setting + per-layout flat-letters capability);
  - swipe results now travel as the **ranked list** and the bar leads with the composed word
    (it used to show spell-checker neighbours and even filter the swiped word out);
  - a ring-buffer overflow silently crashed every longer swipe (“interesting”, „привет” — the
    500-point cap vs the 512-slot buffer);
  - the swipe dictionary is the **current layout language only** — English no longer shadows
    Czech/Russian — with the prewarm cache keyed to match;
  - **accent folding**: path geometry runs on accent-folded letters while the bar and the commit
    carry the real word — so swiping `dobry` finally offers **dobrý** (199k frequency) instead of
    subtitle-corpus junk, and ё-words work in Russian;
  - **the live-prune corruption**: the 50 ms ticker pruned candidates against the PARTIAL path, so
    words whose letters come later in the gesture were destroyed mid-swipe, timing-dependently —
    finalize now re-selects from the full index against the COMPLETE path;
  - the after-Enter candidate-bar wipe (the swipe's own composing hop was classified as a cursor
    jump on a fresh line) — defused via the tracker's expected-position announcement;
  - length-penalty floor and point-budget scaling so short words (“is”) and long words
    (“interesting”) both survive on the packed kxkb arrangements.

### ✎ Correct what's already written

- **Tap into any committed word**: it underlines and the bar offers correction candidates; picking
  one replaces the word in place — and commits no longer inject a double space when the text
  already continues with whitespace or punctuation.
- The **✎ chip** (leftmost in the bar whenever a word is composing — even with zero candidates,
  exactly when manual editing is the only fix) opens the **edit-word overlay**: a strip over the
  suggestion bar with the word and a drawn caret; the keyboard's own keys type into it with
  prediction inherently off; tap the text to move the caret; **✓** commits the edited text verbatim
  over the underlined word (multi-word “Jak se” and punctuation “kina?” included), **✕** cancels,
  **🗑** (a line-traced bin) removes the word from prediction — unlearn + blacklist.
- **Long-press any candidate** opens the same overlay prefilled with it (replacing the old
  full-screen removal confirmation).
- The **resize grip coexists**: long-press in the corner still activates resize; a quick tap there
  is forwarded to the ✎ chip; the grip yields while the overlay is open.

### 📚 Learned words page

- In the space-slide **Actions** column (in place of “Voice input” — the mic key covers voice):
  everything the keyboard has learned, in **per-language tabs** (native names, the current keyboard
  language preselected, **left/right swipe changes tabs**).
- The list merges implicitly **learned words** with explicit **user-dictionary entries**
  (registered words like 白い熊 included) — the explicit ones marked with a **＋ pill** in an
  aligned gutter so every word lines up; tight rows; **per-row delete without confirmation**,
  routed to the right store. A learned-word delete only forgets (typing it again relearns —
  unlike the candidate 🗑, it does not blacklist); “Delete all” clears the learned store but
  never touches your registrations.
- **GNU is excluded** — a no-prediction keyboard learns nothing.

### 🧹 Prediction hygiene

- **Single letters are never learned as “deliberate all-caps”**: a sentence-start “A” commit used
  to be stored as a preserve-case word that ranked first mid-sentence and — via the
  case-insensitive dedupe — shadowed the 4.5-million-frequency Czech “a” entirely. New single
  letters aren't learned; already-stored ones display recased to context.
- **Czech dictionary cleanup, round 2**: hand-curated removals the hunspell heuristic can't catch —
  proper-noun and slang residue the Czech speller itself accepts or both spellers reject (danny,
  donny, davey, darby, debra, deane, denver, donno, dovey, dong, gonna, wanna, dunno, gotta) plus
  the non-word “e” (14k corpus frequency) — while protecting real Czech lookalikes (davy, dogy,
  doby, dobrej). Kept in `tools/removed_manual/` and merged into `cs.removed` on every
  regeneration by `clean_dictionaries.sh`.
- The autofill coordinator no longer force-clears the whole suggestion bar on an empty inline
  response.

## 0.23.1+250

Built on Urik `0.23.1-beta`. The voice-input release: fully offline Whisper dictation on a new mic
key, plus a curated multi-layout roster (18 new layouts), per-language switcher curation with
overflow, newcomer-friendly defaults, and an add-language generator — and the test suite is fully
green for the first time.

### 🎙 Offline Whisper voice input

- **The engine**: [whisperIMEplus](https://github.com/woheller69/whisperIMEplus)'s ONNX Whisper
  recognizer (GPL-3), vendored as a git submodule (`external/whisperIMEplus`, fork branch `kxkb`
  with two hardening patches: catch-all exception handling on the engine threads — an engine error
  can never kill the keyboard — and a real `destroy()` that releases the six ONNX sessions). Only
  the UI-free engine subset is compiled; the recorder/orchestrator layer is new Kotlin
  (`service/voice/`). ONNX Runtime + WebRTC VAD, arm64 only, R8 keep rules for the JNI runtime.
- **The mic key** replaced the letters-layer right Shift on 11 layouts, drawn as a traced
  yellow-outline vector tinted like a label (no colour-emoji glyph). Firm haptic pulse on press,
  double tick on the long-press language flip.
- **Dictation follows the keyboard language** (GNU counts as English); **long-press flips** to the
  pair's other language (non-en ⇄ en, en/GNU ⇄ cs), flashed in the candidate line. Commits respect
  the house spacing rules; Japanese commits bare.
- **Continuous dictation** (default on): each pause commits that sentence and the mic keeps
  listening while the engine decodes in parallel — commits stay in speaking order and nothing said
  during a decode is lost. Ends on a mic tap, after a configurable silence (5/10/15/30 s), or a
  5-minute cap; a transcribing tail drains in-flight sentences. Settable beeps: one per committed
  sentence, three at session end (played with USAGE_MEDIA attributes — proper media routing).
- **Zero network permission, by design**: the Voice input settings page (top of the kxkb UI page,
  space-slide menu, and the mic key itself when setup is missing) walks the model setup — the
  browser downloads the ~243 MB Whisper small int8 zip from Hugging Face, the page imports it from
  disk with progress + validation (All-Files-Access, no SAF), and a button grants the mic
  permission. Model status, remove-model, VAD auto-stop + silence, auto-detect language, and
  translate-to-English options included.
- **Lifecycle**: the model loads lazily on the first mic press (overlapping your speaking), stays
  resident while used, and unloads its ~500 MB of native memory after a minute idle and on IME
  teardown. Watchdogs force-reset any wedged state; errors flash in the candidate line (background
  IME toasts are suppressed by Android). Voice is inert before first unlock (Direct Boot).

### ⌨️ Eighteen new layouts + Russian repairs

- **GNU**: 10c (13c minus the middle nav columns; Esc/Ctrl on the bottom row, single space) and
  QWERTY versions of all three widths (10c/13c/15c — chords and flicks travel with their keys).
- **English**: 10c (the GNU arrangement as predictive keys with the Cluster-4c bottom bar), QWERTY
  10c, Q cluster 4, Q cluster 9 (the cluster grids regrouped in QWERTY order).
- **Czech**: the same four, plus QWERTZ 10c and QZ cluster 4/9 (y ⇄ z), with „.“ quotes in the
  cluster frames.
- **Russian**: the garbled Cluster 8c deleted; Cluster 4c's bottom-row Ctrl replaced by a
  repeatable backspace; uniform number-row widths everywhere; new 12c (individual keys), compact
  10c (ю/ш in the bottom corners), phonetic ЯВЕРТЫ 10c, and Я cluster 4.

### 🔀 Layout curation & switcher overflow

- **Choose which layouts the switcher offers**: every Library row has a ⇄ pill — filled means
  listed in the space-slide Layouts column. Per language, backed up by Export/import, live-updating.
- **Overflow "…"**: the Layouts column caps at six + Library; the rest spill behind a "…" item
  that swaps the middle column for the extras after a deliberate dwell — slide on and release.
- **Newcomer defaults on fresh installs**: en QWERTY (+ Q clusters), cs QWERTZ/QWERTY (+ four
  cluster variants), ru ЯВЕРТЫ (+ Я cluster 4); GNU and Japanese start hidden. **Existing
  installations are untouched** — a one-time migration freezes the current curation and active
  layouts explicitly before the new defaults can apply.
- **＋ Add language**: the Library can generate a sensible standard keyboard (QWERTZ, AZERTY,
  ЙЦУКЕН, Greek, Bulgarian phonetic, RTL Arabic/Farsi, …) for any of the 15 dictionary-equipped
  languages that lack layouts — created as an editable custom layout, with the language activated
  and ready to type.
- The Library's git archive moved to the end of the page and folds by default (state persists).

### 🔧 Fixes & internals

- Layout re-sync now inserts new stock long-press candidates at their stock positions and copies
  in whole shifted faces the shadow lacks (the `+231` i-key case), with tests.
- The 12 long-standing test failures (a Kotlin default-argument/Mockito matcher trap) fixed — the
  full suite (1 924 tests) is green.
- New Robolectric coverage for the voice language-resolution matrix.

## 0.23.1+230

Built on Urik `0.23.1-beta`. Repairs the settings-UI regression `+222` shipped with, quadruples the
split-gap range, and rounds out the editor with row/column tooling and per-item resets — plus a calmer
compass guide and a cluster punctuation fix.

### Look & sizing

- **Settings-UI sliders work again.** `+222`'s per-combo rework opened the Keyboard UI on a stale
  default geometry, so every slider wrote to `folded_port` while the live keyboard read the real
  bucket — no edit had any visible effect. The UI now always follows the IME-published live geometry
  (and the same app·layout the keyboard resolves), so the sliders and the on-screen keyboard agree by
  construction — including right after installing an update.
- **Split gap up to 4×.** The see-through split gap now reaches 800 dp (was 200) — on both the Split
  slider and the on-keyboard resize drag. Already-saved gaps keep their exact size (legacy values are
  rescaled on read).

### Keyboard editor

- **Add row / Add column.** Two new buttons under the row list. Each asks WHAT — row presets
  (Letters / Numbers / Symbols / Function / Empty) or column presets (Character / Spacer / Backspace /
  Shift), each prefilled with real example keys, or *Clone row/column N* — and WHERE (at start / after
  any existing one / at end). A cloned column pads shorter rows with a spacer so alignment holds.
- **Per-colour ↺ reset.** Every colour row in the per-key editor has a visible reset that clears the
  override back to Inherited — previously you could only pick the default-looking colour, which still
  counted as a per-key modification. The button dims when already inherited; long-press on the swatch
  still clears too.

### Input

- **The compass guide is hold-only.** A plain tap on a compass key just enters it — no more guide
  panel flashing above the key (visible ever since the guide became the bordered black panel in
  `+156`). The guide appears only after a ~200 ms hold, keeps tracking the flick direction once up,
  and a flick/swipe in motion cancels it. Applies everywhere, including the BFU lock-screen keyboard.
- **No stray “+” before punctuation.** Composing a cluster word past the point where real candidates
  run out (the bar falls back to the custom toolbar) no longer auto-commits the toolbar's first entry
  when punctuation is typed: a custom entry commits only when Tab explicitly selected it — the same
  rule Space and Enter follow. The literal word is finished as-is, then the mark.

## 0.23.1+222

Built on Urik `0.23.1-beta`. Every size, look and mode setting is now truly per layout — nothing
bleeds between layouts or apps any more — plus exact-casing learning and a faster cluster Enter.

### Look & sizing

- **The Keyboard UI edits the layout you were just using.** The settings page (and its live
  preview) now targets the (app · layout · geometry) combo the keyboard was last shown in, instead
  of a shared per-geometry baseline: the preview opens at that layout's real size/split/mode, and
  every slider change sticks to that one layout only. Previously an edited copy looked like the
  unmodified stock inside the UI, and a height/split edit leaked into every layout of the geometry.
- **Keyboard mode is per layout too.** Standard / Split / One-handed / Floating is stored per
  (app · layout · geometry) exactly like the size knobs — making one layout split no longer splits
  them all. The old global mode value is retired on the first per-layout change.

### Input

- **Opening the kxkb UI / Keyboard editor keeps the current layout.** Per-app layout memory no
  longer applies to the keyboard's own settings app, so entering the UI to modify the active
  layout doesn't swap in whatever language was last used there — and previewing a language inside
  the UI is never recorded as that "app's" layout.
- **Deliberate casing is learned.** A word committed as all-caps (“OK”) or with internal capitals
  (“iPhone”) is remembered with that exact casing — even when a lowercase twin exists in the
  dictionary — and offered verbatim from then on. Works both when committing a cluster candidate
  and when long-space-committing a literally typed word. A plain “Ok” stays unlearned (it is
  indistinguishable from an auto-capital).
- **Enter commits the highlighted cluster candidate.** On cluster layouts Enter now works like
  Space and punctuation: it commits the highlighted candidate first (with no trailing space), then
  performs the field's Enter action — instead of committing the raw centre-letter buffer.
  Long-press Space, then Enter, remains the literal escape.

### Japanese

- **＋登録 reports failure honestly.** The reading→kanji registration screen shows
  登録に失敗しました when the entry didn't persist, instead of always claiming success — a dropped
  registration is visible immediately, and a successful one is offered right away while typing.

## 0.23.1+217

Built on Urik `0.23.1-beta`. Two power-user additions to the Keys layer: precise primary-glyph
positioning, and a one-gesture way to redraw a clipped keyboard.

### Look

- **Primary-glyph position sliders.** Two new centred sliders under **Keys → Primary character** —
  *Horizontal position* and *Vertical position* (−24…+24 dp, neutral 0 in the middle) — nudge the main
  character on every key: +X right / −X left, +Y down / −Y up. Saved per geometry like the other look
  knobs, applied live, and honoured by both the standard key labels and the cluster / column main bands.

### Input

- **RESHOW — swipe up to redraw the keyboard.** The topmost-rightmost key already hides the keyboard on
  swipe-down; swipe **up** on it now hides and immediately re-shows the keyboard, forcing a fresh window
  layout that clears the rare cold-start case where the bottom row is clipped. Bound across all thirteen
  on-screen layouts (cs / en / ru / gnu / column / ja) with an up-triangle hint that mirrors each layout's
  hide glyph (⌃ where hide is ⌄, ▴ where hide is ▾). On Android 11+ it is a true hide-then-reshow; older
  versions fall back to an in-place window remeasure.

## 0.23.1+215

Built on Urik `0.23.1-beta`. Extends the Czech dictionary cleanup to **every Latin-script language**.

### Dictionary

- **Foreign-word pollution removed from all Latin-script dictionaries** — Catalan, German, Spanish, French,
  Italian, Dutch, Polish, Portuguese, Slovak and Swedish (Czech was already cleaned in `+211`). The bundled
  corpus-built dictionaries had inherited foreign (mostly English) words; each language now ships a generated
  removal list of words a real spell-checker for that language rejects while English accepts, so cluster
  prediction leads with genuine native words. Native words and accepted loanwords are kept; the non-Latin
  dictionaries need no list (English words can't match their cluster bands). Roughly 56,000 foreign entries
  removed across the ten languages.

## 0.23.1+214

Built on Urik `0.23.1-beta`. A focused fix completing the per-language isolation work: the suggestion
pipeline now follows the language you are **typing**, not your primary language.

### Prediction

- **No more English leaking into other languages.** Several parts of the suggestion pipeline keyed off the
  primary language instead of the active layout language, so typing Czech could surface English: the
  contraction "I'd" was offered for the cluster taps of "od", and English pronoun capitalisation ("i" → "I")
  was applied regardless of language. Contraction injection, pronoun capitalisation, the caseless-language
  casing rules and the autocorrect-undo frequency boost now all use the language you are actually typing.

## 0.23.1+213

Built on Urik `0.23.1-beta`. Polish on top of `+211`: **next-word prediction** now respects the language
you're typing, and every transient **flash** adopts the black-and-yellow house style.

### Prediction

- **Next-word (bigram) prediction is per-language.** It was reading suggestions under the primary language
  while recording them under the language being typed, so typing Czech surfaced stale English next-words and
  never the Czech word you'd just typed (after "Teď" it offered old English pairs instead of "půjdeme"). The
  read now uses the active layout language, matching how they're recorded.
- **"Clear learned words"** (Privacy & data) now also clears the next-word/bigram table, so it is a complete
  reset of everything you've taught the keyboard.

### Look

- **House-style flashes.** Every toast in the app — confirmations, import/export results, validation and
  error messages, the space-slide language-switch flash — is now a black pill with yellow text and a yellow
  frame, instead of the system's default white toast.

## 0.23.1+211

Built on Urik `0.23.1-beta`. A modular **export / import** backup system, a **per-language**
custom-suggestion toolbar, and a deep fix to **cluster prediction** — common words now lead the bar, and
the bundled Czech dictionary is cleaned of foreign-word pollution.

### Export / import

- A new **Export / import** window (space-slide Actions column, and a link at the end of the kxkb UI page)
  backs up and restores the keyboard as a single `.zip`. Tick the parts to include — **appearance &
  colours, settings, keyboard layouts, user dictionary, learned words, next-word predictions, blocked
  words, per-app layout memory** — then Export or Import. Each part is one JSON file plus a manifest;
  import merges per row (never wipes; re-import is idempotent) and one failing part never aborts the rest.
- The backup directory is a real filesystem path (All-Files-Access, no SAF — the Library model); the page
  scans it and shows when the last backup was made.

### Suggestion bar

- **Custom suggestions are now per-language.** "Custom suggestions" is a sub-category under Suggestion bar
  with one editable row per active language; the toolbar swaps live as you switch layout language. Built-in
  defaults are English's general set with locale-appropriate marks for Czech (`„…“`), Russian (`«…»` + `№`)
  and Japanese (`「…」`).

### Cluster prediction

- **Common words now lead the bar.** The cluster word-finder no longer truncates its dictionary walk before
  ranking by frequency — so the most frequent match (e.g. Czech `Teď`) is always offered, not dropped.
- **Cluster suggestions are scoped to the layout language**, so a Czech cluster no longer surfaces English
  words from the merged dictionaries (and the expand pane uses the layout language, not the primary one).
- **Your own typing is prioritised**: usage and word-learning are now recorded under the language you're
  actually typing, and cluster candidates are boosted by how often you've typed them — a word you use a lot
  climbs to the top.

### Dictionary

- The bundled corpus-derived dictionaries inherited foreign words (the Czech dictionary literally contained
  English `bad/bed/bag`). The **Czech dictionary is now cleaned** with a generated removal list — words a
  real Czech spell-checker rejects while English accepts (7681 words), keeping genuine Czech loanwords and
  inflections. The loader auto-loads any `dictionaries/<lang>.removed`; regenerate via
  `tools/clean_dictionaries.sh`.

### Input / fixes

- Space-slide: the left Actions column's "Languages" entry is now **"User dictionary"** (the language
  switcher remains its own column). The Export/import action buttons no longer clip their bottom border.

## 0.23.1+204

Built on Urik `0.23.1-beta`. A **unified, per-language user dictionary** — your own words, text
shortcuts and Japanese reading→kanji registrations in one place, offered first as you type — plus a
reworked Japanese candidate flow and a GNU-layout Tab fix for terminal/Emacs use.

### User dictionary

- A new top-level **User dictionary** settings page (under Auto-Correct) lists every entry with add,
  tap-to-edit and delete. The house-style dialog covers three kinds: a plain **word**, a
  **shortcut → expansion** (e.g. `omw` → `on my way`), and a Japanese **reading → kanji**.
- Entries are **strictly per-language** — a word taught in one language is never offered while typing
  another. The add dialog shows languages by their **native name** (日本語, Čeština, …) and omits `ja`
  (its own kind) and the no-prediction `gnu`; the 日本語 kind sits on its own row.
- Backed by a new per-language store (database migrated to v9); existing Japanese registrations are
  carried over. Designed to plug into the planned granular export/import.

### Prediction

- The user's own entries are **heavily prioritised**: used once they sit near the top, used twice or
  more they become the **#1 candidate**, ties broken by frequency.
- They surface on **every layout** — matched accent-folded, and **band-by-band on cluster layouts**,
  so a registered word reappears from just its opening cluster taps. Your typed (learned) words are
  now surfaced and frequency-ranked on cluster layouts too.

### Japanese

- Registrations live in the user dictionary and **lead the candidate row** from the first matching
  kana. The in-keyboard **＋登録** flow and the editor write to the same store; the old hidden
  Japanese-only editor is gone.
- Candidate selection follows the **traditional flow**: **Space and Tab advance** the highlighted
  candidate, **Enter (確定) commits** it (and is consumed — a second Enter is a newline), and a tap
  commits directly.

### Input / fixes

- **GNU (no-prediction) layouts:** Tab and Space no longer cycle or commit the static custom toolbar
  — those entries are tap-only there. On a GNU layout **Tab now sends a real Tab key event**, so apps
  like GUI Emacs run their TAB command (completion / indent) instead of inserting a literal tab
  character — fixing Tab-completion in the minibuffer.

## 0.23.1+198

Built on Urik `0.23.1-beta`. **Compass long-press extra keys** with slide-to-pick and a lock, two
per-geometry glyph-size sliders, a Japanese-punctuation toolbar, and a thorough rework of keyboard
sizing — including a definitive fix for the cold-start clip.

### Compass long-press extra-key strip

- **Long-press a GNU compass key** to raise a strip of extra characters above the compass: slide
  right to pick (release commits), left onto a **🔒 lock** to keep the strip up and tappable, or pull
  down to cancel. The glyphs are a curated table derived from Multiling-O `XK:` data.
- The strip packs its glyphs tightly with a fast linear cursor and wraps onto more rows when narrow;
  the compass preview is enlarged into a bordered black panel with a yellow border.
- **Per-geometry glyph-size sliders** for the compass and the extra-key strip, grouped with the key
  preview toggle under a new **Popups** subsection of the **Keys** settings page.

### Keyboard sizing

- **Per-(app·layout·geometry) size resolved synchronously**, so the keyboard comes up correctly sized
  instead of clipping a frame late; a screen-fit clamp keeps a too-large saved size on-screen.
- **Constant keyboard height across all pages** (letters / symbols / number pad) — alternate pages no
  longer change the keyboard height.
- A **per-app “reset to default” button** at the bottom of the Keyboard UI page, scoped to the app you
  were typing in.
- **Cold-start clip fixed for good** — the keyboard height is cached per app·geometry in
  device-protected storage and applied before the window is measured, so a slow first-open build no
  longer leaves the bottom row clipped (or the keyboard lifted off the bottom). Verified on-device
  against a forced build-race.

### Japanese

- A **Japanese-punctuation toolbar** on the bottom row of the Japanese layouts (`「」 ？！ 。、 〜`).

### Fixes

- The candidate bar’s **expand triangle (▾) no longer multiplies** on keyboard rebuilds — the rebuild
  was re-adding it as a suggestion.

## 0.23.1+172

Built on Urik `0.23.1-beta`. A **NexDock XL** focus: a Czech variant with dead keys on the physical
keyboard and a **fully reassignable** hardware keymap (move Ctrl/Alt anywhere), plus **per-layout**
keyboard sizing and a resize-gesture fix.

### NexDock XL CZ + dead keys on the physical keyboard

- New **NexDock XL CZ** layout — a no-prediction Czech variant of the NexDock XL hardware keymap: a
  Czech number row (`ě š č ř ž ý á í é` and `ů` as the base faces, digits on Shift) and Czech
  quotes/brackets (`„ " ’ ( ) [ ]`).
- **`´` and `ˇ` are dead keys on the physical keyboard** — press the accent, then a letter, to compose
  (`´`+a → á, `ˇ`+c → č); held modifiers stay transparent. The hardware keymap commits straight to the
  field, so no prediction candidates ever appear while typing on the physical board.
- The base **NexDock XL** top rows gained the curly quotes `“ ”` and reshuffled brackets.

### A fully reassignable hardware keymap

- **Modifier chords now follow the remap.** Holding Ctrl/Alt and pressing a key sends the modifier with
  the **remapped** key — `Ctrl` + the key that types “g” → `C-g`, not the physical g — so Emacs-style
  chords match your layout, not the key labels. Action chords work too (`C-Space`, `C-←`, `S-Tab`).
- **Ctrl / Alt / Meta are layout-driven and fully reassignable.** Assign a modifier to **any** key
  (Caps → Ctrl), reassign a Ctrl/Alt key to a regular letter, or turn a modifier key into an action
  (Alt → Enter). Shift stays native, so Shift+navigation and the caps interplay keep working.
- A **HIDE key** sits at the right end of the top (F-key) row on both NexDock layouts — tap it to
  dismiss the on-screen keyboard while the physical keyboard keeps typing.
- On both NexDock layouts the **Ctrl and Alt keys are swapped** — the physical Ctrl keys act as Alt,
  the Alt keys as Ctrl.

### Per-layout keyboard size

- Keyboard size — height, width, bottom-lift and split — is now remembered **per app, per layout, per
  geometry**. Resizing one layout (e.g. the tall NexDock) no longer changes the size of your other
  layouts; the Keyboard-UI sliders still set the general default.

### Fixes

- The on-keyboard **resize gesture no longer opens the space-slide menu**: long-pressing the top-left
  grip and dragging now resizes cleanly instead of popping the layout/language menu.

## 0.23.1+164

Built on Urik `0.23.1-beta`. The keyboard now works **on the lock screen** before first unlock,
**remaps a physical keyboard** to a layout, and turns the **toolbar shortcuts** into real actions.

### Type on the lock screen (before first unlock)

- kxkb is now usable **before the device is first unlocked** (Direct Boot) — pick it on the lock
  screen to enter your PIN. It comes up as the bundled **GNU 15c** keymap (no prediction, so no
  dictionary is needed) and restarts itself into the full keyboard the moment you unlock.
- Built to be **un-brickable**: while locked, every credential-protected store (settings, the
  database, custom layouts, even the error log) is bypassed or made safe, so nothing on the lock
  screen can crash.
- The lock-screen keyboard renders **tall, gapless and edge-to-edge with double-size glyphs** for fast
  PIN entry; your normal look is untouched.

### Remap a physical keyboard

- A layout can now drive a **hardware (Bluetooth/USB) keyboard**: switch to a `hardwareKeymap` layout
  and the physical keys produce that layout's characters by position — Multiling-style, no separate
  setting.
- Ships a **NexDock XL** GNU keymap matching that board (every key with an explicit shifted face); it
  stays active across apps and keeps working with the on-screen keyboard hidden.

### Functional toolbar shortcuts

- The custom-toolbar / layout shortcuts now **act** instead of typing their label: **cursor-pair**
  tokens (e.g. `"…"`, `(…)`) insert the pair and drop the cursor between them; **`[Paste]` / `[Copy]`
  / `[Cut]` / `[All]` / `[Tab]`** run the editor action; **`{{`-date** tokens insert a formatted date.
- The **custom toolbar with candidates now shows in no-prediction layouts** (e.g. GNU), which have no
  suggestion strip.

## 0.23.1+156

Built on Urik `0.23.1-beta`. A dedicated **Number pad**, a way to **re-sync** edited layouts with
bundled updates, and a clearer **Library** list.

### A dedicated Number pad

- A new **Number pad** page — a 6×4 calculator grid (1–9 / 0 with the math and punctuation operators),
  re-derived from the Multiling “num” keypad — reachable on **every** layout via a **“Num”** flick on
  the layers key (the `Ctrl` / `⇥` key that also hosts `sym`).
- Its bottom-left is a **`←`** back-to-letters key, and the page is **height-matched to the letters
  layout** so switching to it never resizes the keyboard.
- **Number-entry fields no longer force the symbol page** — focusing a numeric field stays on the main
  letters layout instead of jumping to “sym”.

### Re-sync an edited layout with its stock

- An edited layout (a **shadow** of a bundled one) can now **Re-sync from stock**: it pulls in later
  bundled-asset changes — new keys, flicks and pages — **without discarding your edits** (an additive,
  identity-matched merge).

### A clearer Library

- Stock and custom layouts now **coexist** in the list, each tagged with a **`stock` / `custom` pill**
  (a custom no longer hides the stock it derives from).
- **Rename** any layout in place — custom layouts, and the bundled stock ones too via a persisted name
  override (the bundled asset itself stays read-only).

## 0.23.1+147

Built on Urik `0.23.1-beta`. A large release: the whole **Library** (browse, a visual editor, and a
git archive), **Keyboard-UI parity** with the futokxkb reference (floating mode, key preview, a mode
picker, per-row sizing), and Czech / Japanese input work.

### The Library — browse every layout

- A **Library** screen listing every layout grouped per language, each rendered as a **true live
  keyboard** (the real renderer + the resolved look) without switching to it; **Activate** makes it a
  language’s active layout in place.
- **Duplicate / Delete** layouts into an app-private custom store; a custom copy can **shadow** the
  stock it derives from (the stock returns when the copy is deleted).
- Full **futokxkb key-type capabilities** are now representable, editable and rendered: multi-state
  **case** keys, **column** (vertical predictive band), **cycle**, first-class **macro** / **chord**
  tap keys, per-key **appearance** and **attributes** (named widths, tri-states) — and the shipped
  cs/en/ru/gnu/ja layouts were re-imported at full fidelity.

### Visual Keyboard editor

- A View-based editor mirroring futokxkb: a tappable live preview + the editable grid, a recursive
  per-key editor (9 key types, slot drill-in, breadcrumb, single-key preview, appearance/attributes),
  **Special-key** and **Icon** pickers, alt-pages, per-key width sliders, top-bar and number-row.
- Reached from the **space-slide** and **Settings**; editing the active keyboard auto-creates an
  editable copy. **Export YAML** for portability with futokxkb.

### Git archive (in-app JGit, Library-tab only)

- A real git repo at a **settable real path** (All-Files-Access, an in-app directory picker — no SAF):
  **init**, **import**, and **commit** the whole effective layout set under clean names.
- **HTTPS remotes** — set origin, **clone / pull / push** (token stored in app settings).
- **History browser** — browse the commit log and **preview / restore** a layout as it was at any
  commit (live-rendered from the git blob).
- **Commit messages** — committing prompts for a description; the **Keyboard editor** has its own
  **Commit** with the message pre-stamped `<language> · <layout-id>:`.

### Keyboard look & modes

- A per-geometry **Mode** picker (Standard / Split / One-handed L·R / **Floating**), also reachable
  from the space-slide.
- **Floating keyboard mode** — a movable, resizable floating panel (drag grip + corner handle),
  position and size persisted per geometry.
- **Key-preview popup** — a magnified glyph above a pressed character key (on by default; toggle in
  Keys → Key body).
- New look knobs: **functional-key colour** (functional keys distinct from letters) and independent
  **top-row / bottom-row height**.
- **Split keyboard** with a see-through gap (the app shows through), and a custom **suggestion row**.
- All Settings dialogs — Library, theme, and the choice pickers — are the black / yellow house style
  (including yellow list-item text and the selected radio).

### Czech & Japanese input

- **Czech dead keys**: `´ ˇ ¨ ˚ ¯` are combining now — type the diacritic then the base letter and it
  composes (`ˇ`+`c` → `č`, `´`+`e` → `é`, `˚`+`u` → `ů`); shift composes too.
- **Japanese**: no trailing space when Space commits a conversion candidate; **register an unknown
  reading→kanji** (a `＋登録` chip → a registration screen → it’s offered afterward, and replaces the
  composing reading on save) with a **user-dictionary editor**; Japanese layouts **never
  auto-capitalise** (katakana only on an explicit Shift).

### Fixes

- **Enter** committed a newline that single-line fields turned into a **space** (search boxes, the
  browser address bar) — Enter now performs the field’s action or a real key event.
- The **half-keyboard on cold start** (bottom row clipped at a large Height scale) is fixed.
- Japanese selections weren’t learned when `ja` wasn’t the primary language; cluster punctuation,
  casing, contractions and auto-spacing refinements throughout.

## 0.23.1+72

Built on Urik `0.23.1-beta`. The features below are cumulative across the fork so far.

### Cluster-word prediction (DAWG-constrained)

- Constrained depth-first walk over the `.urik` dictionary trie: each cluster tap is ambiguous over
  a band of letters, and the keyboard enumerates every dictionary word whose accent-folded letters
  match all positions, ranked by frequency.
- Accent-folding (NFD strip + lowercase) so accented dictionary letters (`á`, `č`, …) match a
  base-letter cluster — prediction works for Czech, Russian and other diacritic-heavy languages.
- The reconstructed allowed-set comes from the typed centres plus the active layout’s cluster
  bands, which the renderer publishes to the spell checker on every letters-layout build.
- **Space commits** the highlighted candidate — for the word being typed and for the empty-buffer
  **next-word (bigram)** prediction. The commit re-applies the sentence-start capital.
- **Tab** (the “tap” key — a flick-bound `⇥`) **advances** the highlight across exactly the
  candidates shown in the bar, wrapping around; it falls back to a literal `KEYCODE_TAB` when there
  is nothing to cycle.
- **Long-press Space** (held, not slid) inserts a **literal space**, committing the typed buffer
  as-is — the escape for when you want a space, not the word.
- **FUTO-style candidate line**: instead of three fixed cells, the bar lays candidates out at their
  natural width, left to right, showing **as many as fit**; the candidate pool for cluster layouts
  is raised to 16 end-to-end so the line fills.
- **Expandable ▾ pane**: overlays the keys with a scrollable wrapping grid of the full long tail
  (a fresh DAWG walk, up to ~48 candidates; the bigram list in the next-word state); tap a chip to
  commit, `▴` to collapse.
- **Cluster-typing casing**: the keys render uppercase under auto-shift (matching the letter keys),
  but the suggestion bar stays in dictionary case — the sentence-start capital is applied on commit,
  not by offering shifted candidates.

### New key kinds & imported layouts

- **8-way compass keyboard engine** and a full **GNU** compass layout + language (`zxx`), with
  Emacs-style modifier-chord keys and function/layer bindings.
- Imported 白い熊’s **FUTO-v2 layouts** for cs / en / ru / ja / gnu: cluster, compass and column
  layouts, with `3p2` width variants and the Japanese `gojūon` and `ketai` flick layouts.
- **Layout registry** (`assets/layouts/registry.json` + `LayoutRegistry`) with per-language
  active-layout resolution (active → registry default → bundled), designed for *many* layouts per
  language and width variants grouped by family.
- **Per-key column widths** honoured from the layout JSON (shift = 1 column, space spans, etc.),
  with consistent bottom-bar sizing across layouts.
- **Shifted faces** — keys show the shifted/uppercase variant (or katakana for Japanese) when shift
  or caps-lock is engaged.
- **Secondary characters on keys** — top-row, bottom-row and flick-side glyphs rendered with their
  own font, weight, size, colour and per-side margins; cluster main-band rendering drawn at full
  primary size.
- The YAML→JSON layout converter (`tools/gnu_yaml_to_json.py`) extended for locale/script,
  `gap`/`case`/`shifted`, native action keys, cluster bands and per-key `width`; the parser infers
  a `PUNCTUATION` type for flick keys whose centre is sentence punctuation.

### Look, theme & the Keyboard-UI page

- **HighContrastYellow** black-and-yellow theme as the shipped default; square keys + bold labels.
- **Per-geometry look store**: a nullable knob set resolved per (language · layout · geometry) and
  overlaid onto the adaptive dimensions through a single seam — corner radius, key border width,
  bold labels, label weight, font scale, key height/width scale, horizontal/vertical key spacing,
  bottom-lift and hint sizing.
- **Settable colours** with an **RGBA picker** and colour swatches: keyboard background, key
  background, key text, key border, the **caps-lock Shift-glyph** colour, and the suggestion bar
  (background / font / weight / size / colour).
- **Font system**: system, monospace or **imported font files**, chosen via a glyph picker; applied
  to keys, hints and the suggestion bar.
- **See-through bottom-lift** — transparent container / root / IME window so the app shows through
  the gap below the keys and the narrowed sides.
- Key labels honour case (Button `textAllCaps` disabled).
- **HALL-sensor fold detection** for foldables (hinge popcount → folded / semi / unfolded), with a
  screen-area fallback.
- A **logical Keyboard-UI settings page** — Geometry / Keyboard (Height · Width · Key spacing) /
  Keys (Primary character · Secondary character · Key body, each with font/weight/size/colour) /
  Rows (Suggestion bar · Top · Bottom) / Compass keys / Cluster keys — instead of a flat list.
- A black/yellow **app-shell UI** and a restructured kxkb settings page, with a themed dialog look
  and a cold-start look-seed cache so the first render is already the right size.

### Resize & switching

- **Seamless on-keyboard resize gesture** — drag height / bottom-lift / width hot-points and the
  keyboard reshapes live, persisting per geometry.
- **1D spacebar-slide switcher** — slide the spacebar any direction for a 3-column menu: actions
  (kxkb UI / Languages / All settings / system keyboard chooser), other active languages, and the
  current language’s layouts; continuous gesture with under-finger highlight, release-to-pick,
  release-outside-to-cancel.

### Languages, fields & input

- **Removed the 3-active-language cap** — Czech, English, Russian and Japanese coexist.
- **Per-app layout-language memory** — each app reopens in its last-used language.
- **Code / no-prediction field mode** — auto-detected raw-input fields suppress prediction and
  auto-caps, plus a manual “No-prediction mode” setting.
- **Real `Tab` key** emitting `KEYCODE_TAB` (symbols page).
- **Punctuation auto-spacing** — a committed word’s trailing space is eaten when `.` `,` `:` `;`
  `!` `?` follows, the mark attaches to the word, and a fresh trailing space is added.
- The **spacebar shows the language’s native name** (English, 日本語, GNU, …).
- **App interface-language** (per-app locale) setting, independent of the phone locale.

### Identity & packaging

- Repackaged as the FLOSS fork **`shiroikuma.kxkb`** / label **“白い熊 kxkb”**, installable
  side-by-side with upstream Urik and any other keyboard.
- The **熊 launcher icon** (yellow-on-black wordmark).
- Fork versioning (`<VERSION_NAME>+<BUILD_NUMBER>`, monotonic `versionCode`) and release signing
  from a dedicated keystore.
- The keyboard reports **its own name in non-English locales** (18 locales previously still said
  “Urik …”).

### Upstream Urik bugs fixed along the way

- `buildApk` configuration-cache failure that silently skipped the build-number bump.
- Japanese kana-kanji conversion when `ja` is not the primary language.
- The `さ` flick being cancelled by the parent view on longer swipes.
- Half-keyboard clip on the first cold start after an app update (the mode flow built the first
  input view with no dimensions; dimensions are now seeded synchronously from the live posture).

### Tooling & docs

- Skills: **build-apk** (build + transfer), **upstream-new-version** (rebase onto a new Urik
  release), **publish-version** (this release flow).
- Project docs: `CLAUDE.md`, `docs/PLAN.md` and `HANDOFF.md` recording the runtime-store-vs-git-
  archive architecture, the futokxkb design-reference directive and the milestone sequence.
