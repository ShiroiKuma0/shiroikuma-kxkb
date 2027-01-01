# Status journal

What has shipped, build line by build line — moved here from `CLAUDE.md` on 2026-12-08 so that file
stays short. Newest at the bottom. Version names up to `0.23.1+384` are written as they were then
(no `-beta`, unpadded counter); from `0.23.1-beta+385` on the name is Urik’s own plus `+NNN`.

**Phase 0 complete** (identity + icon): repackaged `shiroikuma.kxkb` / `白い熊 kxkb`, fork versioning +
signing, the 熊 launcher icon.

**Phase 1 complete** (quick wins): removed the 3-active-language cap (cs/en/ru/ja coexist); Tab key →
real `KEYCODE_TAB` (symbols page); per-app layout-language memory; code/no-predict field mode (auto-caps
also suppressed in auto-detected no-predict fields + a manual "No-prediction mode" setting). Along the way
we also fixed four upstream Urik bugs: the `buildApk` configuration-cache failure (it was silently
skipping the `BUILD_NUMBER` bump); the keyboard's non-English name (18 locales still said "Urik …");
Japanese kana-kanji conversion when `ja` isn't the primary language; and the `さ` flick being cancelled
by the parent view on longer swipes.

**M1 complete** (usable runtime base): per-geometry look knobs + runtime store + the full logical
**白い熊 kxkb UI** page (Geometry / Keyboard / Keys{Primary·Secondary·Key body} / Rows{Suggestion bar·Top·
Bottom} / Compass keys / Cluster keys / Suggestion bar); HighContrastYellow default; seamless on-keyboard
resize; **1D space-slide menu** (Actions | Languages | Layouts); secondary-character row rendering, cluster
main-band rendering, shifted faces (uppercase/katakana), caps-lock shift colour, space bar shows the
language's native name, app interface-language (per-app locale) setting.

**M2 complete** (layout registry + import): `tools/gnu_yaml_to_json.py` extended; imported 12 futokxkb
layouts (cs/en/ru/gnu/ja) + `LayoutRegistry` (`assets/layouts/registry.json`) with per-language
active-layout resolution.

**M3 complete** (cluster prediction — the soul): DAWG-constrained DFS over the `.urik` dictionary with
accent-folding; Space commits the highlighted candidate, Tab advances, long-press Space = literal space;
the FUTO-style as-many-as-fit candidate line + an expandable long-tail pane; cluster-typing casing,
contractions, punctuation + auto-spacing refinements.

**M4 complete** (the curation layer): **L1** Library browse (live per-layout preview + Activate;
Duplicate/Delete into an app-private custom store; the shadow model). **L2** the visual **Keyboard
editor** (recursive per-key editor, main sections, Special/Icon pickers, YAML export, preview taps,
space-slide + Settings entry points) + the full futokxkb key-type capabilities
(case/column/cycle/macro/chord/appearance/attributes) re-imported at full fidelity. **L3** the **git
archive** — in-app JGit at a settable real path (no SAF): init/import/commit with messages, HTTPS
clone/pull/push, a history browser that previews/restores a layout at any commit, commit-from-editor.

**M5 substantially complete** (typing refinements + Keyboard UI parity): functional-key colour,
top/bottom row height, a per-geometry **Mode** picker (Standard/Split/One-handed/**Floating**),
**floating keyboard mode** (drag + resize, per-geometry), **key-preview popup**; split keyboard with a
see-through gap + a custom suggestion row; **Czech dead keys** (´ˇ¨˚¯ combining); **Japanese** — no
trailing space on candidate commit, reading→kanji registration (a `＋登録` flow + a user-dictionary
editor), never auto-capitalises (katakana on explicit Shift only); every Settings dialog in the
black/yellow house style. Fixes along the way: Enter committing a space in single-line fields; the
half-keyboard on cold start.

**Shipped since `+147`** (beyond the original milestones): a dedicated **Number pad** (6×4 calc page on a
"Num" flick, height-matched to letters; numeric fields no longer force the symbol page); **re-sync** of an
edited shadow layout with bundled updates (additive, identity-matched merge); **Library** stock/custom
pills + in-list rename (custom + a persisted name-override for bundled stock); **functional toolbar
shortcuts** (`service/SpecialTokens.kt` — cursor pairs place the caret between, `[Paste]`/`[Copy]`/`[Cut]`/
`[All]`/`[Tab]` run the editor action, `{{`-date tokens) + the custom candidate toolbar in no-prediction
layouts; **hardware-keyboard remapping** (a top-level `hardwareKeymap` layout drives a physical BT/USB
keyboard by position — `onKeyDown` + `gnu_nexdock_xl.json`; sticky across apps, works with the soft
keyboard hidden); **before-first-unlock (Direct Boot)** — the IME is `directBootAware` and usable on the
lock screen as **GNU 15c** (no-prediction), built **un-brickable** (every credential-protected store —
DataStore/Room/`filesDir`/ErrorLogger — bypassed or made injection-safe; `utils/DeviceLock.kt` is the
gate), restarting into the full keyboard on unlock with a tall/gapless/edge-to-edge BFU look;
**primary-glyph position sliders** (two centred Keys → Primary controls — `primaryOffsetXDp`/`YDp`, ±24 dp
horizontal/vertical offset of the main character; per-geometry, live-applied, honoured by both standard key
labels and the cluster/column main bands); **RESHOW** (swipe-up on the topmost-rightmost key — paired with
the existing swipe-down HIDE — hides then re-shows the keyboard to clear the rare cold-start bottom-clip:
API 30+ `requestShowSelf`, else `forceInputViewRemeasure`; a new `"reshow"` flick-action bound on the
top-right key of all 13 soft layouts with an up-triangle hint); **per-combo everywhere** (the kxkb UI +
Mode picker read/write the live (app·layout·geometry) combo the keyboard was last shown in
(`currentSizeTarget`) instead of the shared per-geometry baseline; Mode is a per-combo look knob —
`KeyboardLookKnobs.displayMode` — with the legacy global scalar as fallback-then-retired; the in-UI
preview borrows the last REAL app·layout so an edited copy shows its true size; per-app layout-language
memory skips our own settings app, so the kxkb UI/editor always opens on the current layout);
**deliberate-casing learning** (all-caps "OK" / internal-caps "iPhone" learned with their exact surface
past the case-insensitive in-dictionary short-circuit, on both the cluster-candidate commit and the
literal long-space path; ambiguous "Ok" stays unlearned); **cluster Enter commits the highlighted
candidate** (no trailing space, then the field's Enter action — mirrors Space/punctuation; long-space
stays the literal escape); **＋登録 honest save toast** (reports 登録に失敗しました when the write didn't
persist — the registration path itself is the unified `user_dictionary`, same as User dictionary → Add);
**dead-slider regression fixed** (`+222` opened the Keyboard UI on a stale FOLDED_PORT default so every
slider wrote to the wrong geometry key — the UI now follows the IME-published live geometry+combo as one
`combine` stream, loads are serialized, the IME seeds `lastRealApp`/`lastRealLayoutId` from the persisted
`currentSizeTarget` after a process restart, and the settings-UI preview resolves the same key the sliders
write); **4× split gap** (`MAX_SPLIT_GAP_DP` 200→800 dp, slider + resize drag; stored legacy `spf`
fractions rescaled on decode, new writes use `spg`); **editor Add/Clone row+column** (preset dialog —
Letters/Numbers/Symbols/Function/Empty rows, Character/Spacer/Backspace/Shift columns, or clone any —
plus an insert-position picker; short rows padded with a spacer on column clone); **per-colour ↺ reset**
(per-key editor colour rows clear back to Inherited visibly; long-press on the swatch still works);
**hold-only compass guide** (a tap or swipe never flashes the FlickPopup — it appears only after a
~200 ms hold, then tracks the flick; a flick-sized move cancels the pending guide; BFU included);
**custom-toolbar punctuation gate** (a custom entry commits on cluster punctuation only when
Tab-selected — no more auto-committed "+" when candidates run dry).

**Shipped since `+230`** (the `+250` line): **offline Whisper voice input** — the whisperIMEplus ONNX
engine as a git submodule (`external/whisperIMEplus`, fork branch `kxkb` with catch-all + real-destroy
hardening patches; only the UI-free engine subset compiles, Kotlin recorder/orchestrator in
`service/voice/`); the mic key replaced the letters-layer right Shift (traced outline vector, press/flip
haptics); dictation follows the keyboard language with a long-press en⇄cs-style flip (candidate-line
flash); continuous dictation (parallel decode, per-sentence + session-end beeps on USAGE_MEDIA); the
guided no-network model-import settings page; 60 s idle unload + watchdogs; R8 keep rules for the
JNI-bound ONNX runtime (without them the IME died at first transcription). Plus: **per-language
switcher curation** (Library ⇄ pills + the visible-layouts store) with the "…" overflow (dwell-gated
middle-column swap); **18 new layouts** (GNU 10c + GNU QWERTY 10c/13c/15c; en/cs 10c + QWERTY + Q/QZ
clusters; ru 12c/10c/ЯВЕРТЫ/Я cluster 4) and ru repairs (Cluster 8c deleted, backspace bottom row,
uniform number rows); **newbie fresh-install defaults** with an upgrade migration that freezes existing
curation first; **＋ Add language** in the Library (standard keyboards for the 15 dictionary-equipped
languages, incl. RTL); git archive at the Library page end, folded by default; the 12 long-standing
Mockito matcher test failures fixed — the suite (1 924 tests) is fully green.

**Shipped since `+250`** (the `+287` line): **swipe typing on the flat boards** — the seven 10c boards
(en/cs kxkb/QWERTY/QWERTZ, ru kxkb/ЯВЕРТЫ) + ru 12c converted to flat tap keys with XK accents; eleven
root causes fixed (detector gating, ranked-candidate bar, 500/512 ring overflow, single-language dict +
prewarm keying, **accent folding** — geometry on folded letters, real word displayed/committed —, the
**partial-path live-prune corruption** — finalize re-selects from the full index against the complete
path —, after-Enter bar wipe, length-penalty floors; see `memory/swipe-typing-10c.md`); **tap-to-correct**
(tapping a committed word feeds recompose through the pipeline → candidates in the bar; smart trailing-
space suppression) + the **✎ edit-word overlay** (in-keyboard strip, drawn caret, keys type into the
buffer prediction-free, ✓/✕/🗑; candidate long-press opens it; the resize grip forwards quick taps to the
chip, long-press still resizes — the grip is the topmost child and eats corner DOWNs, see
`memory/word-correction-edit-overlay.md`); the **Learned words page** (space-slide Actions, replacing the
Voice-input entry — per-language tabs with native names + current-language preselect + swipe-to-switch;
merged learned + user-dictionary entries, ＋ pill marker, tight rows, per-row no-confirm delete routed to
the right store; GNU excluded); **prediction hygiene** — single letters never learned as deliberate
all-caps (the learned "A" shadowed 4.5M-freq Czech "a"), stored single-letter surfaces fold at query,
`tools/removed_manual/` hand-curated dictionary removals (danny/donno/… + non-word "e") merged into
`cs.removed` by `clean_dictionaries.sh` (the hunspell heuristic can't catch them — cs accepts "Danny",
and rejected-by-both includes valid colloquial Czech).

**Shipped since `+287`** (the `+292` line): **spacing around paired punctuation** — a commit that
suppresses its trailing space (cursor at „word“| before a closing mark) sets
`InputStateManager.pendingWordSeparator`, consumed when the next word starts (typed or swiped) so words
inside „quotes“/() stay separated with no space before the closer; the mirror geometry (new word right
AFTER "(test)|" via arrow-out) via `CursorEditingUtils.needsSpaceAfterClosingPair` (")]}»" always,
quote glyphs only letter-preceded — U+201C closes cs „…“ but opens en "…"); the auto-separator is
PRE-ANNOUNCED via `ExpectedTypingOus(-1,-1,pos)` — committed bare, its selection update hit
`reassertComposingRegion` which pulled the cursor back mid-word and REVERSED the next word's letters
(every IC text op must be pre-announced!); arrow flicks clear bigram predictions (Space after arrow =
literal, not a stale candidate commit); **typed word leads the flat-board bar** (flat boards run in
cluster mode so Space commits from the BAR, but spell-check excludes distance-0 — `requestSuggestions`
prepends the buffer when `!hasClusterAmbiguity`); **cluster centre-word rescue** (valid centre words —
hit/fit/lit, dít via folding, rare luft — were pool-truncated; a singleton re-query merges them past
the CLUSTER_BAR_POOL cut).

**Shipped since `+292`** (the `+295` line): **the Samsung dictation crash fix** — One UI restarts the
input connection after every committed text, rebuilding the keyboard while the voice indicator is
visible; the cached indicator was still a child of the OLD suggestion bar and the bare re-add threw
"child already has a parent", killing the IME once per dictated sentence (diagnosed via dropbox crash
records + R8-mapping retrace; fix = detach-first at all indicator add-sites; RULE: any view cached
across keyboard rebuilds must detach before addView — see `memory/samsung-fold5-indicator-crash.md`);
**slideable voice timings** (silence-before-stop 200–2000 ms/100 ms, session-end 1–30 s/0.5 s; stored
as `voice_session_end_ms` with legacy-seconds migration; fresh-install default **2.5 s**).

**Shipped since `+295`** (the `+296` line): **flat boards get REAL cluster mode** — the `+292`
"flat boards run in cluster mode" was never true on-device: the `;.:`/`?,!` cluster keys sit only on
the numbers/symbols pages while `publishClusterBands` runs for LETTERS only, so `clusterLayoutActive`
stayed false and typedLeads / Space-commits-from-bar / long-space-literal-and-learn were dead code
(unit tests set the flag directly, hiding it); `publishClusterBands` now also reports `hasFlatLetters`
(any Character LETTER key) and the service activates cluster mode on either signal — the typed word is
always candidate #1 on flat boards, Space commits it verbatim, long-space commits+learns+spaces
(`recordWordUsage` boosts even in-dictionary words); **the Samsung long-press-Space swallow fix** —
`configureButton`'s `setOnLongClickListener(null)` still sets LONG_CLICKABLE (AOSP quirk), so One UI
popped a content-description tooltip ("Mezerník") on held Space, marked the press handled and ate the
release click; keys are now created `isLongClickable = false` (backspace's real listener re-enables
itself) and the space long-press runnable always consumes and commits the space itself (see
`memory/swipe-typing-10c.md`, root cause #12).

**Shipped since `+296`** (the `+298` line): **the apply-to-all-keyboards toggle** — a new switch at
the top of the kxkb UI page (default ON, between the new Voice-input heading and Geometry) fans an
edit out as ONLY the touched field via `SettingsRepository.applyLookDeltaEverywhere`: style knobs
(colours/fonts/weights/bold/corner/border — `KeyboardLookKnobs.styleOnly`) land on all six geometry
baselines + every stored `app|layout|geometry` combo, dimension knobs (`dimensionOnly` — heights,
width, split, offsets, scales, mode, floating rect) stay confined to the edited geometry, so fold
states never cross-contaminate; OFF = the legacy strictly-per-combo write; the delta comes from
`KeyboardLookKnobs.changedFrom` so a colour change never drags the current combo's sizes along;
"Voice input" is now a real section heading (category + row, `preference_switch_kxkb_divided.xml`
carries the block divider). Plus **the bottom-row redesign** of the nine en/cs flat/cluster boards
(QWERTY/QWERTZ 10c, Q/QZ cluster 4c/9c): backspace to the home-row end, Enter to the punctuation-row
end, bottom row = Shift | ! | ? (layer flicks) | 4-wide Space | . | , | mic; `'`/`"` case key on the
flat boards; Tab key dropped, uniform widths.

**Shipped since `+298`** (the `+299` line): **kxkb UI page restructure** — Export/import moved from
the page bottom to the top as the first section (own underlined heading + navigation row, Voice-input
style); Voice input follows as the second section opening its own divider block; the apply-to-all
toggle sits under its own "Apply to all keyboards" heading in its own block (Geometry opens a fresh
block below); the orphaned `preference_switch_kxkb_divided.xml` deleted.

**Shipped since `+299`** (the `+300` line): **the Export/import page in the Kōjiki sheet format**
(`settings/eximport/ExportImportFragment.kt`, visual only — engine/flows untouched): the whole page in
one bordered rounded box (2 dp yellow stroke, 16 dp corners, inset from the edges) with a centred bold
title + dim intro; the backup directory as its own bordered tappable box (small label over the bold path,
warn-red when unset) with the last-backup line beneath; thin yellow 40 %-alpha dividers around the
flat, yellow-tinted checkbox checklist (bold Select all); Import | Export as equal-width side-by-side
pills; the All-Files-Access gate kept between intro and directory box.

**Shipped since `+300`** (the `+301` line): **the ArcaneChat-style button bar** on the Export/import
page — Cancel alone on the left (back navigation), Import + Export grouped right; all pills fully
round (50 dp radius, 1.5 dp yellow stroke, black fill, yellow text, translucent-yellow ripple),
natural width instead of the stretched halves; the grant-access button shares the styling.

**Shipped since `+301`** (the `+302` line): **the 保存復元 state-export automation contract** — the
sister-app wire shape 白い熊 自由作業盤 uses to back every app up in one batch. Two exported receiver
actions (`shiroikuma.kxkb.action.EXPORT_STATE` / `.LIST_CATEGORIES`, no `android:permission` — the token
is the gate) in `automation/StateExportReceiver.kt`: the export runs headlessly through the SAME
`BackupManager` the Export/import page uses (now with an `onProgress` hook), honours a `path` override
and an `items` category subset, and replies with a **fresh broadcast** carrying
`OK:<path>|<bytes>|<human>|<n> categories` (no Binder, no ordered-result — EMUI severs both;
`FLAG_INCLUDE_STOPPED_PACKAGES` or a stopped caller never hears us). Progress broadcasts report real
counts (`区分 3/8 — …`), never a percentage, throttled ≥500 ms with the completion one always sent.
`automation/AutomationAuth.kt` holds the master switch (**default OFF**) + a 24-byte SecureRandom hex
token in its own SharedPreferences file (never in the export ZIP), compared constant-time; its two rows
sit inside the kxkb UI page's Export/import section under the navigation row (tap the token to copy,
Regenerate on the right). Backup filenames now follow the **mandatory family convention** —
`shiroikuma-kxkb_<yyyy-MM-dd_HH-mm-ss>.zip`, no version, no `_backup` suffix, from the UI page and the
automation path alike — and the newest-backup scan / import picker filter by that prefix, since every
sister app's backups share one directory.

**Shipped since `+302`** (the `+304` line): **the GNU 10c bottom-row fix** (`gnu_5r10c` +
`gnu_qwerty_5r10c` — the letters bottom row packed 10 keys / 12 grid units into a 10-column grid, so
every key was narrower than the letters above and Space wasn't really 3 keys wide; the `:` key and the
`?,!` cluster deleted leaves `Shift | Tab | Esc | Ctrl | Space(3) | ⌫ | ⏎ | 🎙` = 8 keys / exactly 10
units, Esc+Ctrl at `appearance.fontScale 0.6` so their labels fit, and the punctuation moves up to the
row above where the `;.:` cluster becomes `:.,` — tap `.`, left `:`, right `,`, up `?`, down `!`; `;`
and `…` remain on the numbers page); **the selectable BFU layout** — the Direct Boot board was the
compile-time const `gnu_5r15c` because DataStore/Room/`filesDir` are all locked before first unlock, so
the pick now lives in DEVICE-PROTECTED SharedPreferences (`data/BfuLayoutPrefs.kt`, file `kb_bfu` — the
same mechanism as the cold-start window-height cache, read synchronously on the show path), the default
is **GNU QWERTY 10c**, and a "Lock-screen keyboard" section in the kxkb UI page (between Voice input and
Apply to all keyboards) picks from the BUNDLED boards only (custom copies would silently render as their
stock original at BFU; `hwkeymap` entries aren't soft boards); the chain **cannot fail** — pick (if its
asset is present) → `gnu_qwerty_5r10c` → the built-in code QWERTY, malformed/path-escaping ids rejected
at read, and `getLayoutForMode` at BFU always returns success now; the pick rides in the Export/import
**Layouts** category (device-protected prefs are outside DataStore) and `BfuLayoutTest` covers the five
cases (suite 1 932 green).

**Shipped since `+304`** (the `+305` line): **the automation contract's `on|off` column and a
cancellable export** — `LIST_CATEGORIES` now emits the contract's optional fourth field
(`id⇥label⇥parent⇥on|off`, the parent always empty since our parts are flat) so 保存復元 redraws its
item picker from OUR answer instead of assuming everything starts ticked; `NEXT_WORD` is the one
part with `defaultSelected = false` (the statistics rebuild themselves from typing), and an
`EXPORT_STATE` with no `items` extra now means that default set rather than every category. Plus a
third exported action `shiroikuma.kxkb.action.CANCEL_EXPORT` (token-gated, optional `reply_id`,
**answers nothing** — not an `OK:`, not even a gate error): a `@Volatile` flag in the receiver's
COMPANION (each broadcast lands on a fresh instance) that `BackupManager.export` polls at every
entry boundary, unwinding through the new `BackupCancelledException` — never an interrupt, never a
kill; every export is now written as `<name>.zip.part` and renamed only when complete, with the
partial deleted in the same `finally` as any other failure (the suffix keeps partials out of
`isBackupFileName`), the original request still gets its single `ERROR:cancelled`, and nothing
running / already finished / a foreign `reply_id` is a silent no-op. `BackupManager.exportToDirectory`
is the one `.part` writer both callers use, so the in-app Export button can't leave a half-written
backup either.

**Shipped since `+305`** (the `+306` line): **per-(app · fold-state · orientation) layout memory** —
the layout a switch picked lived in `active_layout_by_language`, ONE global cell per language, and
the per-app memory held only the language, keyed by package with no geometry; so one board set in
Termux semi-folded and another folded wrote the same cell twice and both fold states showed the
second (geometry reached the LOOK store — `app|layout|geometry` — but never the layout IDENTITY).
futokxkb bound the whole subtype per (package × geometry) and re-applied it on focus AND on geometry
change; only the per-app half had been re-derived here. New store `per_app_layout_bindings` (key
`<package>` + U+001F + `<geometry>`, value `<language>|<layoutId>` — bound TOGETHER so a fold state
can't keep a language while landing on another language's board), written by `switchToLayout` (with
the id it just activated) and `handleLanguageSwitch` (resolving the id that language loads), skipped
in our own settings app and for `hwkeymap` layouts; `restoreLayoutForApp` (was
`restoreLayoutLanguageForApp`) resolves binding-for-this-geometry → the geometry-less language memory
→ nothing, re-validates the bound layout against the registry (still present, still that language)
and writes it to `active_layout_by_language` BEFORE the language switch so the reload the switch
triggers already loads it (one rebuild, never a visible flip through the old board); a
`postureInfo → geometryKey` collector (`distinctUntilChanged` + `drop(1)`) restores on fold/rotate,
not only at the next field focus — without it a geometry-keyed store would still have been invisible
until a refocus; registry lookups moved to `Dispatchers.IO` (they sit on the input path); the key
rides in the existing **Per-app** backup category (`PerAppLayoutBindingTest`, suite 1 940 green).

**Shipped since `+306`** (the `+309` line): **spacing around marks and pairs typed INSIDE quotation
pairs** — `+292` taught the WORD commit to hold its trailing space back before a closer and hand it
to the next word (`pendingWordSeparator`), but punctuation never learned it, so „Ahoj|“ + `,` gave
the stranded „Ahoj, |“; every mark that wants a trailing space (`.,?!:;`, `…`, closing
brackets/quotes, both dashes) now suppresses it on the same shared rule
(`CursorEditingUtils.trailingSpaceSuppressedByNextChar`, read by the word commits too) across the
cluster path, the auto-spacing path and the ellipsis path, and defers it as the next word's
separator; the MIRROR case — openers (`([{"“‘`) and the spaced dashes KEEP a preceding space, but
inside a pair the word commit had already suppressed it, so they glued („Ahoj(“) — is fixed by
`CursorEditingUtils.needsSpaceBeforeOpeningPair` (a real word end only: letter/digit or a mark that
closed one; never after whitespace/another opener/a dash/at line start, URL+email fields exempt);
the **en dash U+2013 was not a cluster terminator at all** (`isPunctuation` excludes
DASH_PUNCTUATION and only U+2014 was named), so on every cluster and flat board it was appended to
the centre-letter buffer — the Bug C corruption — and both dashes now share one `SPACED_DASHES` set
driving routing and both spaces; the **custom-row cursor pairs** (`(…)` `[…]` `{…}` `„…“` `«…»`
`"…"`) open a group like a typed bracket and take the same separator in `coordinateSpecialCommit`
(Japanese exempt — 「…」 hugs its text —, URL/email exempt, date templates and plain literals
untouched). Suite 1 961 green. Known gap left alone: a Czech closing `“` typed from a KEY (not a
pair) still keeps the word's auto-space in front of it — U+201C is an English opener and a Czech
closer, so resolving it needs a per-layout-language decision.

**Shipped since `+309`** (the `+312` line): **cluster prediction survives a typed apostrophe** — the
apostrophe is deliberately NOT a cluster terminator (it is a contraction character), so it joins the
centre-letter buffer, and the constrained DAWG walk then demanded a literal `'` at that tap: no
dictionary holds `notes'` (the possessive is an open class), the walk went EMPTY and the bar fell
back to a Levenshtein guess at the centres, turning "notes" (buffer `titeh`) into "titch", then
"titch'h"; `SpellCheckManager.apostropheSplit` now resolves the taps BEFORE the apostrophe as a word
of their own and re-attaches it (`notes'`, and with one tap on the `sh)` key — whose band holds the
possessive `s` — `notes's`), ranked by the HEAD word's standing (dict frequency + your own usage) so
the bar order never jumps; **only the possessive is synthesized** — every other ending is
closed-class (`it'll`, `we've`, `don't`, `o'clock` are dictionary words the whole-buffer walk finds
itself), and hanging endings on every band word had ranked the huge frequency of `in`/`on` over the
real one ("In'll", "On'll", then "It'll"); an unattested ending is offered only for a head the
dictionary already knows an apostrophe form of (`it'` → it'll/it's, so `it'd` is offered; `in'` →
nothing); every synthesized guess is ranked strictly UNDER the weakest attested form of the same
buffer (evidence beats frequency); the learned-words and user-dictionary paths take the same
possessive split (so a name only you taught the keyboard carries `'s`), and the cluster paths
canonicalise `’`→`'` so the cs boards split like the en ones. Plus **no trailing space for a `:`,
`,` or `.` inside a number** — the cluster path appends a trailing space after EVERY mark, even with
nothing composing (flat boards never did), so a Czech time came out `10: 35`, a decimal `3, 14`,
English thousands `1, 000`; those three marks typed straight after a digit now defer the space into
`pendingWordSeparator` (`CursorEditingUtils.isNumberInternalMark`), which only a following WORD
consumes — `10:35`/`3,14`/`3.14` stay whole while `bod 3: text` and the Czech ordinal `10. května`
get the separator back; `?`/`!` keep theirs; side effect: `10.` leaves no whitespace so auto-cap no
longer arms on an ordinal; trade-off: bare `1, 2, 3` glues to `1,2,3`. Suite 1 975 green.

**Shipped since `+312`** (the `+313` line): **candidates row + Japanese key placement** — the
custom-suggestion toolbar moves `:@)` in front of the `"…"` pair and gains `[All]` (select-all,
a `SpecialTokens` action no built-in row had used) right behind `[Paste]`, in all four built-in
rows (general/en + cs/ru/ja; a stored per-language override still wins); **Backspace left of
Enter** on all four Japanese boards (携帯/五十音/かな/5×10) on all three pages each — twelve bottom
rows go from `… ⏎ | 〜 | ⇧ | ⌫` to `… Space | ⌫ | ⏎ | …`, the pairing the en/cs boards already use;
**the 携帯 third row realigned** — its Space carried `width 2.0` inside a 5-column grid, so the row
totalled 6 units and, since rows are LinearLayout-weighted to the full keyboard width, every key in
it rendered narrower than the rows above with the kana off-column (the futokxkb reference YAML has
it as a plain regular-width space); Space back to 1 cell + `appearance.fontScale 0.85` so the
`日本語` label still fits, exactly the remedy the GNU 10c bottom row uses for `Esc`/`Ctrl`. Suite
1 975 green.

**Shipped since `+313`** (the `+316` line): **dash spacing per language** — both dashes were committed
with a space on each side everywhere (the rule was written for the Czech pomlčka), so English read
"word — word" and a range couldn't be typed at all; en/cs now enter a dash **tight** (it eats the
word's auto-space and adds none behind: `word—word`, `slovo–slovo`, `1999–2003`) while **ru keeps the
spaced тире** for both dashes, and the spaced form in the tight languages is **one Space away** —
`SpaceInputHandler.expandDashToSpacedForm` rewrites a bare dash before the cursor as ` – ` (leading
space only after a real word end, never in URL/email, never on long-press Space, and it zeroes
`lastSpaceTime` so the double-space period can't eat the trailing space into "slovo –. "); the em/en
pair is defined once in `CursorEditingUtils.isDash`. **The language must be read from
`languageManager.currentLayoutLanguage`** — `currentLanguage` is the PRIMARY (settings) language and
does NOT follow a layout switch, so the first cut left the Russian board on the English primary's
tight dash; the tests passed through it because each stubbed the flow the code read, and the ru cases
now set layout=ru with primary=en (the on-device geometry). Plus **the ru boards' dash prominence**:
`ru_3p2_5r4c`/`ru_ycluster_5r4c` had the em dash on the cluster band's left end AND duplicated on the
left+down flicks → band/left carry the **en** dash, em keeps down; `ru_5r12c`'s whole em-dash key →
en dash with em on its down flick (the en/cs boards already carry both on the hyphen key's
upLeft/upRight). `ru_5r10c`/`ru_yaverty_5r10c` carry no dash on any page — left alone. Known
same-root-cause gap left alone: the English pronoun correction (`i`→`I`) still reads
`currentLanguage`, so with an English primary it fires on the cs/ru boards. Suite 1 987 green.

**Shipped since `+316`** (the `+320` line): **sister-app automation contract v2** — the gate stops being
the token (`automation_enabled` default false→**true**, new `automation_require_token` default **false**,
both checks in ONE `AutomationAuth.refuse` so "disabled" and "bad token" cannot drift, and a token sent to
an app that does not require one is **IGNORED, never an error** — a pasted secret cannot survive the wipe
this whole feature exists to recover from); the **data door** (`automation/AutomationProvider.kt` at
`shiroikuma.kxkb.automation`, exported, no permission, `describe`/`export`/`import`/`cancel` answering the
same `OK:`/`ERROR:` grammar and **never throwing across the binder**) whose caller is identified three ways
— **exact package name (never a prefix**: a sideloaded app may call itself `shiroikuma.evil`), uid
cross-check against `getPackagesForUid`, and a **pinned signing certificate** (`AutomationCallers.kt` +
`AutomationJobs.kt` **copied verbatim** from 自由作業盤) — moving the payload through a caller-supplied
`ParcelFileDescriptor` (`dup()`ed before `call()` returns, closed in a `finally`) rather than a path,
because the caller renames/encrypts/checksums per file it knows about; **`import` exists ONLY there**, an
import on the unauthenticated receiver would let any app wipe any sister app. `AutomationDataService`
(foreground, `specialUse`) streams the SAME one-ZIP `BackupManager` archive, and `AutomationProgress.kt` is
the **one** §3 progress sender both doors share, parameterised on the correlation id (`reply_id` for the
receiver, `job_id` for the door, written into both extras) — which is how the §1 receiver finally gained the
required `item` category id. Four traps paid for along the way: **`onStartCommand` must call
`startForeground` BEFORE every early return** (the platform kills the process with
`ForegroundServiceDidNotStartInTimeException`, so a caller retrying with a stale job id **killed the
keyboard**); the `<queries>` block named an `InputMethod` intent but **neither caller**, and on Android 11+
an invisible caller does not merely lose the reply, it fails the identity check as "signature unreadable"
(both `shiroikuma.oyokanri` and `shiroikuma.jiyusagyoban` now named); a refused `startForegroundService`
closes the fd and drops the job instead of throwing, with one `handedOff` flag covering every other exit;
and an import is **spooled to a cache file**, never read whole into memory. Plus **`BfuLayoutPrefs` writes
with `commit()`** — 応用管理 force-stops the app with a SIGKILL the instant an import reports success (an
orderly shutdown would write cached prefs back out and undo the restore), which discards a scheduled
`apply()`; it was the ONLY lazily-flushed write on the restore path (DataStore, Room and the layout files
are all durable on return), and it decides **which keyboard exists on the lock screen of a freshly restored
phone**. The backup category labels now say plainly what they hold, since 応用管理 renders them verbatim and
a keyboard's backup carries text that was actually typed — "Learned words (words saved from your typing)",
"User dictionary (words and shortcuts you added)", "Next-word predictions (word pairs from your typing)",
"Blocked words (words you told it to forget)", "Per-app layout memory (which keyboard each app opens)".
Also **flick sectors widen to the directions a key actually carries** (resolved against the face that would
commit, so a binding on the base key and a character on the shifted face both count; a bare-centre key keeps
the plain 45° sectors and a flick towards nothing is never dragged into a populated direction), and the
direction lock is gone — the direction follows the finger to the release point. Suite 1 991 green.

**Shipped since `+320`** (the `+321` line): **numbers stay whole** — the `+312` digit rule was tested on a
geometry the keys never produce: digits are compass keys with no `keyType`, so the codec types them LETTER
and "12" COMPOSES as a word; `:` then commits the candidate "12 " and the mark ate that space but judged
the number rule on the space itself, and even a deferred separator was consumed one key later because the
next digit starts a new "word" to `LetterInputHandler`. Now `commitPunctuationAfterClusterCommit` reads the
char BEHIND the auto-space it eats, and a digit continuing `<digit><:,.>` DROPS the deferred separator
(`CursorEditingUtils.continuesNumber`) while a letter still takes it ("10:35", "3,14", "1,000" vs "10.
května", "bod 3: text"); **the bar shows "I"** — the pronoun rule ran only on commit, so the bar showed "i"
while Space wrote "I"; `SuggestionPipeline.withProperCasing` now applies it at the bar funnel
(`storeAndCapitalizeSuggestions`, the expand pane, the swipe bar) as a preserve-case surface, and every
pronoun site (`SpaceInputHandler`, `NonLetterInputHandler`, `SwipeWordHandler`) reads the LAYOUT language —
the "known gap" closed (Czech "i" on the cs board is no longer capitalised under an English primary; the
swipe path's learned-casing lookup was keyed on the primary too and now matches where words are stored);
**dictionary proper casing** — the bundled `.urik` dictionaries carry NO case ("english", "czech",
"monday", "london", "john" — zero capitalised entries), so `tools/case_dictionaries.sh` derives
`dictionaries/en.cased` (9 601 words) with hunspell (rejected lowercase + accepted capitalised) plus
`tools/cased_manual/en.add` (English/French/German/John/China/Japan/Bible/Christian… — words hunspell knows
in both cases) and `en.exclude` (ur); `SpellCheckManager.properCasing` loads it next to the dictionary, the
funnel swaps a candidate — the flat-board typed lead included — for its cased surface, so "czech" typed
and Space-committed is "Czech" (long-press Space keeps the literal; learned words keep your casing). **Czech
deliberately not generated** (hunspell cs_CZ's ~100 k surnames collide with colloquials: teda/mlíko/todle —
see `docs/PLAN.md` cross-cutting); **haptics on every key** — compass/cluster/column keys are `FlickKey`s
whose own touch listener (`flickTouchListener`, now extracted) never fired a haptic (only the mic key did),
so every LETTER on the kxkb boards was silent while Space/Enter/Backspace clicked; the touch-down click now
fires for all of them, typed by key kind; and **strength drives the pulse LENGTH too**
(`HapticSignature.durationScaleFor`: 128 → ×1, 255 → ×2, 1 → ×0.25) — a ~30 ms pulse at amplitude 255 was
still faint, and on a vibrator without amplitude control (Huawei) the slider changed nothing and the
settings preview bailed out silently; the preview now plays the real LetterClick at the chosen strength.
Suite 2 008 green.

**Shipped since `+321`** (the `+322` line): **the database is never deleted by code** — the 2026-09-03
data loss: every learned word and user-dictionary entry on the old phone vanished (backups from 09-03 and
09-05 hold empty `user_dictionary.json`/`learned_words.json`; only 08-24's has them), and the new phone was
restored from one of those in good faith. Root cause: `DatabaseModule` built Room on the encrypted file even
when the SQLCipher passphrase came back null (the master key was `setUnlockedDeviceRequired`, so any process
start while the screen was LOCKED — the lock-screen password field, a sister-app backup broadcast, a
scheduled batch — could not decrypt it); Room opens lazily, so the "aborting_to_prevent_data_loss" catch never
fired, the first query hit SQLITE_NOTADB as a plain-SQLite "corruption", and Room's default `onCorruption`
DELETED the file; `UrikApplication`'s uncaught-exception handler deleted on NOTADB too, and SQLCipher's own
helper deletes on corruption as well — three delete sites, all gone. Now: `DatabaseSecurityManager` returns a
sealed `PassphraseResult` (Available / NoEncryption / Unavailable / KeyGone), decrypts a stored passphrase
regardless of the lock-screen setting, generates new master keys WITHOUT the unlocked-device binding and
re-wraps legacy ones on first successful use (`kxkb_database_master_key`); `DatabaseFiles.probe` opens the file
EAGERLY through SQLCipher with a throwing error handler before Room sees it, and `DatabaseModule` decides:
readable → open; plain file (pre-encryption upgrade, or what an old build's wipe left) → `encryptPlainDatabase`;
unreadable-for-good / corrupt → `DatabaseFiles.moveAside` (`<name>.unreadable-<stamp>` + sidecars, never
deleted) and a fresh one; passphrase merely `Unavailable` → the in-memory stand-in with the file UNTOUCHED, a
strike per unlocked start (`MAX_UNLOCKED_STRIKES` 5 → set aside), and the IME ends its process at the next
hide-while-unlocked so the real store comes back (`healDatabaseStandInIfUnlocked`); Room opens through
`SafeEncryptedOpenHelperFactory`/`SafePlainOpenHelperFactory`, whose corruption handlers move aside too.
`DatabaseAvailability` names the mode process-wide and **`BackupManager` refuses the three Room-backed parts
(export AND import) on a stand-in** — reported as failed, no entry written, `SETTINGS` drops its key-mappings
section — so a batch can never again produce a valid-looking empty backup; the Export/import page shows a red
notice in that state. Tests: `DatabaseModuleTest` (the whole tree against a real file), `DatabaseFilesTest`,
`BackupManagerStandInTest`; the three upstream recovery tests retired. Suite 2 011 green. **`+322` crashed at
launch** (`UnsatisfiedLinkError` in `SQLiteConnection.nativeOpen`): Hilt injects the Application's fields inside
`super.onCreate()`, and the graph's first node is the database — whose probe now opens the file through SQLCipher
— while `System.loadLibrary("sqlcipher")` came only AFTER `super.onCreate()`, an order that was safe solely
because Room opened lazily; `+323` loads the library (and inits `ErrorLogger`) before `super.onCreate()`, and
`probe` answers ERROR instead of crashing if the library is somehow absent. **`+323` wiped on every start**:
its probe used the REAL passphrase, but **every database Urik/kxkb ever made is keyed with 32 ZERO bytes** —
`DatabaseModule` zeroed the passphrase array in a `finally` right after building Room, Room opens lazily, and
SQLCipher keys from the array by reference at open (`nativeKey`; nothing in factory → helper → configuration
copies), so upstream's encryption was always nominal; the probe therefore judged every existing file
"unreadable", set it aside, and the fresh file was keyed with zeros again by the same reference bug in the new
factory. `+324`: `SafeEncryptedOpenHelperFactory` COPIES the key; `DatabaseFiles.LEGACY_ZERO_KEY` is the second
key the probe tries, and a zero-keyed file is re-encrypted to the real passphrase through
`DatabaseFiles.reencrypt` (`sqlcipher_export` into a verified fresh file; the original renamed
`.rekeyed-<stamp>`, never deleted — the plain-file upgrade goes through the same routine); **`SetAsideRecovery`**
(run once per process from `UrikApplication`, only against a REAL live DB) merges every
`keyboard_database.{unreadable,corrupt,rekeyed}-*` copy that opens (zero key, real key, or plain) back into the
live database through the backup engine — a second `BackupManager` over the copy's DAOs exports the three
dictionary parts, the live one imports (row-merging) — and renames it `.recovered-<stamp>`;
`KeyboardDatabase.openFile` builds that second Room instance. `SetAsideRecoveryTest` runs the merge end to end on
real Room databases. Suite 2 021 green. The old phone's
dictionary was restored from the 08-24 backup by hand (8 entries, 252 words, 5 988 pairs).

**Shipped since `+324`** (the `+335` line): **the dictation review loop** (`service/voice/`) — the engine
(submodule `kxkb`, `dd6c088`) reports a per-word confidence (lowest token probability, mapped by
detokenizing growing prefixes) and takes a `LogitBias` hook in the greedy decoder. `VoiceWordJudge` marks a
word red (confidence < slider, default 15 %), orange (not known in the dictation language — dictionary,
learned, user dictionary via `SpellCheckManager.isKnownWord`) or blue (auto-replaced by an earlier
correction). `VoiceReviewCoordinator` owns the loop: `SpokenPunctuation` (accent-folded nominative
commands, escape „doslova“/literal/буквально) → `CzechCommas` → phrase + word auto-replacement → commit
(optional `SuggestionSpan` underline) → `VoiceSessionLedger` (every word's field offset, re-located by a
word-level LCS on each debounced selection change; typed-over runs become `TypedCorrection`s). The strip
(SwipeKeyboardView `setVoiceReview`) = ✕ | all words | ✓; ONLY ✓ or the next mic press accepts (field
switches/hides/Enter never do — 白い熊's rule); the pending ledger lives in `voice_pending/` until then.
Tapping a dictated word opens the edit overlay (◂/▸ extend to neighbours; ↺ for auto-replaced words).
Corpus: Room v10 `voice_utterance` + `voice_word_event` (`VoiceCorpusRepository`, newest event per
recognised key wins), WAV clips in `filesDir/voice_corpus/`, the Voice corrections page, the opt-in
`VOICE_CORPUS` backup part (`VoiceCorpusBackup`, binary entries streamed — `readZip` never reads
`voice_corpus/` as text; `BackupManager.voiceCorpusBackup` is FIELD-injected so hand-built engines need
not provide it). Decoder bias: `WhisperTokenizer` reads `id_vocab` out of the installed
`Whisper_detokenizer.onnx` (tiktoken BPE, rank = id) and `VocabularyBias` boosts continuations of your
vocabulary + quarter-strength next-word predictions from `user_word_bigram`. Also: unreadable (shell-owned)
model files reported and repaired by re-import; the emoji button is a setting (default off); a tap under
the resize grip reaches any bar control beneath it. Suite 2 079 green.

**Shipped since `+335`** (the `+337` line): the Voice corrections backup part is DEFAULT-selected (白い熊,
2026-10-04 — the automation contract's default set carries it too); inline-autofill chips are laid out at
the remote view's exact pixel size (an `InlineContentView` measured UNSPECIFIED inside the bar's scroll view
resolved to zero and drew nothing) and requested at the real, resizable bar height (`InlineChipSizing`).

**Shipped since `+338`** (the `+343` line): **walk capture** — the whole sentence-collecting loop built
with 白い熊 自由作業盤 to one wire contract both sides implement (`docs/sister-app-contract-kxkb-gengoshima.md`,
kept identical in both repos; 自由作業盤 records with its 物理鍵 grabber, screen off, a vol-down press per
sentence). **Clips in** (`voice_capture_offer` on `AutomationProvider`, logic in `automation/VoiceCaptureOffer.kt`):
≤10 per call, each a `ParcelFileDescriptor` (no `dup()` — nothing outlives the call), copied into
`filesDir/voice_capture/` INSIDE the call and verified before the index names it (canonical 16 kHz mono
PCM16 WAV via a RIFF chunk walk, declared `byteLength`, sha256, 0.2–30 s), written `<uuid>.wav.part` and
renamed only when whole — **`OK:<uuid>` means written AND fsynced**, never "accepted for processing", because
it is the other side's permission to delete its only copy (the +322 empty-backup lesson applied to someone
else's data); per-uuid refusals ride in a `rejected` extra (§5 of the doc, our amendment) so one bad clip in
a batch of ten cannot cost the other nine their acknowledgement, and a uuid already held is answered INSIDE
`OK:` (`seen.json` outlives the sentence, so a re-offer is answered rather than imported twice) — a
`duplicate` refusal would have made them offer it for ever. **Decoding at home**, never on the walk
(battery, EMUI freezing a busy process, the 60 s model unload between sentences): `VoiceInputController`
gained a batch lane — `beginBatch`/`transcribeSamples`/`endBatch`, resolving the engine callback through its
own token before the mic path's bookkeeping, with the unload held off for the run and mutual exclusion
against the microphone in both directions. **The review page** (`settings/voice/VoiceCaptureFragment.kt`):
one `VoiceSessionLedger` per sentence at `fieldStart = 0` (the field machinery — `verify`'s LCS re-location
— is never called; it compares EXACT tokens, so a punctuation-only edit would drop the word), a progress
dialog that names the step (the model load is seconds and looked frozen), play, tap-a-word corrections with
◂/▸ and ↺, a whole-sentence editor for punctuation Whisper put mid-utterance (re-derives the row; the
confidences re-align on word CORES so a changed comma keeps them), a row that says "No speech recognised
(tried n×)" instead of looking untouched, Close that ends the settings task outright, and Send/Send-all.
**The marks are the dictation strip's own** — `VoiceJudging.markOf` is now the single rule both renderers
read (the strip folds CORRECTED into NONE) — and `VoiceJudging` also holds the judging lifted out of
`VoiceReviewCoordinator.prepare` so the two reviews cannot drift. **Keeping teaches what a dictation
teaches**: the same `recordCorrection`/`recordAcceptance`, `keepAll` on (a walk sentence is deliberate
training material), and the clip MOVES into the corpus via the new `VoiceSessionLedger.Entry.clipPath`
instead of a PCM16→float→PCM16 re-encode. **Sentences out** (`gengoshima_intake` on
`shiroikuma.jiyusagyoban.automation`): `data/VoiceHandoffOutbox.kt` queues them in
`filesDir/voice_handoff/`, `automation/GengoshimaHandoff.kt` pushes batches of 50 and drops ONLY the uuids
they name (a refusal, an app that is not installed and a phone that answered nothing all leave the queue
intact), with `gengoshima_pull`/`gengoshima_ack` mirroring the bookkeeping on our door as the fallback
(§6a: `items` there is a JSON array of uuid STRINGS, and a uuid we never queued is IGNORED rather than
remembered as sent, or a sentence later kept under it would be refused for ever). **One exported way in**:
`settings/WalkCaptureEntryActivity.kt`, an action-only trampoline (`shiroikuma.kxkb.action.OPEN_WALK_CAPTURE`,
`Theme.NoDisplay`, `noHistory`, `taskAffinity=""`, adds its own `CLEAR_TOP`) that reads NOTHING from the
intent and can open exactly one page — chosen over an `activity-alias` because an alias would let any caller
name any page through `open_page`; `SettingsActivity` stays `exported=false` and gained `PAGE_WALK_CAPTURE`.
Plus **the four voice-review mark colours are settable** (白い熊, 2026-10-04 — they are red-green
colour-blind and want colours SETTABLE rather than redesigned, defaults untouched): nullable style look
knobs `voiceMark{Unsure,Unknown,Replaced,Corrected}Color` (`vmu/vmk/vmr/vmc`) through
`KeyboardLookKnobs`→`AdaptiveDimensions`→the kxkb UI page's Rows → Suggestion bar, with
`ui/keyboard/components/VoiceReviewColors` as the one place the defaults live and both renderers falling
back to it. Suite 2 141 green.

**Shipped since `+343`** (the `+347` line): **the candidate bar's ▾ expand button, and the candidate
row itself, at any system font size** — the ▾ (the only way into the long-tail pane) was usually
absent; the fit loop measured each candidate with `sp * density` while the chip draws through
`setTextSize(COMPLEX_UNIT_SP, …)`, i.e. **`scaledDensity`**, so at the 150 % system text size this
phone runs (scaledDensity 3.50 vs density 2.33) every candidate measured a THIRD narrower than it
drew, the bar admitted more chips than fit, the row overflowed, the weighted spacer collapsed to 0
and the ▾ — the last child — was laid out starting exactly at the bar's right edge and clipped
(on device: bar 2010 px, arrow at 2010..2074, 64 px, yellow, `visibility=0`, clickable, off-screen);
short candidate sets didn't overflow, which is why it came and went. `SwipeKeyboardView.spToPx`
converts sp exactly as `setTextSize` does and both measure-paint sites use it — this was never
only about the arrow, ANY font scale > 100 % over-filled the row on every board and lost the
rightmost candidate too. Plus `reservedBarButtonWidth` (the ✎/▾/emoji buttons are measured, not
given a flat 40 dp — their glyph scales with the suggestion-text-size knob; the constant stays as a
floor) + the bar's own horizontal padding subtracted, and the ▾ decoupled from
`suggestionSelectionEnabled` (that flag reaches the view asynchronously and
`setSuggestionSelectionEnabled` only re-applies the HIGHLIGHT, never re-rendering the bar, so a
render preceding the flag carried no arrow until the next rebuild; the pane is board-agnostic, so
the arrow now shows wherever there are candidates — the no-prediction custom-toolbar rows included).
**The diagnosis took three wrong fixes** (`+344` width reserve, `+345` the flag) before a temporary
`Log.e("kxkb-bar", …)` build (`+346`) printed the arrow's real bounds — EMUI suppresses INFO/DEBUG
from app processes but `Log.e` survives, and `uiautomator dump` on this device omits the IME window
entirely, so in-app logging is the only way to see the keyboard's own view tree.
`SuggestionBarExpandArrowTest` pins it (the font-scale test was verified to FAIL against the old
measurement). Suite 2 146 green.

**Shipped since `+347`** (the `+348` line): **Japanese conversion ranks nouns ahead of verb
inflections** — すもう offered the volitional 住もう before 相撲, and the cause is the ASSET: `ja_readings.txt`
is flattened from Mozc, which stores every conjugated form as its own entry carrying the VERB's cost, a
number Mozc itself only ever uses as a word cost inside a Viterbi search where the POS connection matrix
stops a bare volitional winning a one-word conversion; flattened to a per-reading unigram list that
correction is gone and inflections of common verbs bury nouns (住す 17595, 住し 17120, 住すれ 16768,
住もう 16606, all above 住宅 16384 and 住民 15922; also えん 得ん before 円, ふもう 踏もう before 不毛,
じゅうし the bare サ変 fragment 住し before 重視). `tools/demote_ja_conjugations.py` re-derives the
paradigms FROM THE TABLE (the export has no POS ids): reading and surface share their okurigana, so a stem
is an entry with its trailing kana cut and a paradigm is confirmed by its SIBLING SLOTS (住/す is む-row
godan because 住ま/住む/住め/住も/住ん are all present) — no terminal form required (Mozc omits it for
compounds like 会いにいく) but an ANCHOR is, the 未然形 or 意志形, the two slots a noun stem never has:
without it 白う+白い+白っ look like a verb "白う" and the detector PROTECTS 白う, and anything ending in a
godan kana reads as a verb (the first prototype demoted the adjectives 暗い and 欲しい). Protected:
dictionary forms (読む, 白い, 欲しい, 住する), the nominalisable bare 連用形/仮定形 (読み, 残し, 話し,
晴れ, 届け — the す-row 連用形 and 音便形 are both し, so global), ichidan bare stems, adjective
〜さ/〜み/〜げ; a サ変 verb's 〜し is NOT (住し is a fragment — protection withheld where stem + する is
attested). Orthographic variants FOLLOW their sibling (曲がっ/曲っ, 見積もっ/見積っ — the rarer spelling's
paradigm is too sparse to attest, so demoting only the common one hands it the lead), while a kanji-final
surface (相撲, 調子, 円) shares no kana tail and is never touched. `tools/demoted_manual/ja.demote` +
`ja.keep` carry what the structure cannot reach — nearly all Mozc READING errors (高そう filed under
こうそう where nothing links it to 高い/たかい, 轢こう under びこう though the verb is 轢く/ひく, the
カ変 forms of 来る whose reading changes per slot) and the over-demotions (向こう lexicalised, 良く/対し
far commoner than 翌/太子, いえよう/うえん/なめん with only 家用/う炎/な面 to promote).
`KanaKanjiConverter.INFLECTION_PENALTY = 2000` is **graded on purpose** — the band is 14000–20000, so a
third of it puts an inflection behind a noun of comparable standing while a very common one still beats a
rare homophone (知ろう 17916 keeps its lead over the name 四郎 15810); measured at 3000, below the whole
band, it starts offering 亜子 for あこ and 以遠 for いえん. Upstream's `ja_readings.txt` is UNTOUCHED:
`dictionaries/ja.demoted` (22 649 pairs) loads beside it like `.removed`/`.cased`, is folded into the
stored frequency while the index builds and then dropped, so the lookup path consults nothing new and an
upstream dict refresh merges cleanly; learning still climbs from the demoted base and ＋登録 still
overrides. **Measure reorderings BOTH ways** — `getCandidates` does a PREFIX `subMap`, so the exact-reading
figure (309 readings change their first candidate) understates what is shown (1810), most of the difference
mid-typing states that also improve (うけ 受けよ→受け, まな 学ぼ→学ぶ, ぶか 深かっ→深い); `--report` prints
both. Known residue: じゅうし now leads with the prefix completion 住職 with 重視 fourth (住し fell from
first) — the prefix-completion ranking is a separate matter, untouched. `JapaneseInflectionDemotionTest`
runs against the REAL bundled assets and was verified to FAIL (7 of 15) with the penalty forced to 0.
Suite 2 161 green.

**Shipped since `+348`** (the `+349` line): **a walk sentence is decoded in the language it was
spoken in** — every clip arrived declaring `en` (the recorder's default, never a verdict) and was
decoded as English whatever had been said into it, so a Czech walk was unusable; the Walk capture
page now carries a language pill per sentence ("English ⇄ čeština", current half bold + bright, the
other dim — bold as well as bright, since brightness alone is a thin thread to hang a row's meaning
on) plus two "mark all" pills above "Transcribe all", in the order the work happens. ONE field
already decided everything (`VoiceCaptureStore.Entry.language` → the Whisper decode language, the
dictionary the word marks are judged against, whether `CzechCommas` runs, what the corpus learns,
and the `language` handed to 言語島), so the change is `setLanguage`/`setLanguageForAll` (one index
write for a whole walk) + the controls; `service/voice/VoiceLanguages.kt` is now the one place the
pair and the language names live (the mic key's long-press flash reads them from there). Switching
DISCARDS that sentence's decode — a transcription belongs to the language it was made in — with a
confirm whenever one would be dropped (per sentence, or per batch naming the count); saved
corrections stay (they went to the corpus when saved), the failed-attempt count resets with the
decode, the clip is untouched. **Contract §7** (`docs/sister-app-contract-kxkb-gengoshima.md`, the
same text handed to the 自由作業盤 chat for its identical copy): §2's `language` has been on the wire
from the start and only ever held `en`; it now holds `en` or `cs`, is on every item, and is
AUTHORITATIVE — the review's verdict and the language the audio was really decoded in — with an
unagreed code normalised where it ENTERS, so 言語島 never sees a third value. §1 unchanged, no audio
either way. 言語島's half (per-row language, cs→ja, a Czech source voice, the `li::lang::cs` tag,
settable on 未分類/the islands editor/文入力) is 自由作業盤's own work, decided there with 白い熊.
Suite 2 168 green.

**Shipped since `+349`** (the `+350` line): **a walk sentence's recording is followed across its two
homes** — a per-word correction is stored the moment it is saved, and storing it MOVES the clip out of
`filesDir/voice_capture/` into `filesDir/voice_corpus/` as `<utteranceId>.wav` (= the capture uuid) while
the inbox row stays until the sentence is sent, so the review page — which looked only in the inbox — lost
the Play pill on the first correction and, silently with it, the ability to TRANSCRIBE that sentence again
(`readSamples` null → counted as another silent attempt) and to SWITCH ITS LANGUAGE (which discards the
decode by design, expecting a re-decode that had no audio left to run on: permanently undecodable, only
deletable); one resolver now serves every clip site — `VoiceCaptureFragment.clipOf` =
`store.clipFile(entry) ?: corpus.clipOf(uuid)` — with `VoiceCorpusRepository.clipOf` naming the adopted
clip after the utterance and a `VoiceCaptureStore.readSamples(File)` overload for the decode (the existing
one resolves through the inbox directory); **deleting a walk sentence is undoable** — the walk is over and
the recording cannot be made again, so a confirmed delete no longer reaches the store: the row collapses in
place to what it held, struck through, with `↺ Undo` beside it, and the removal commits in `onDestroyView`
— but only when the page is REALLY going (`isRemoving || activity.isFinishing`), because the settings
activity is recreated on every fold/rotation and that must not end the undo window (the pending uuids ride
in the instance state and the stubs come back); a killed process simply leaves the sentence standing, and a
waiting row is skipped by "Transcribe all", left out of the waiting count and the "mark all" tallies, and
never sent. `VoiceCaptureClipTest` runs the move end to end against a real Room corpus. Suite 2 172 green.

**Shipped since `+350`** (the `+354` line): **a walk sentence 白い熊 has settled is never rewritten** —
the Walk capture page re-judges every row after every save and judged each as a FRESH decode, so a
correction saved in sentence #10 fanned out as a rewrite rule over the nine approved before it, and #10
could not be corrected at all because the whole-sentence Edit box recorded no evidence of its own and the
rule re-applied on the very next rebuild; `VoiceCaptureStore.Entry.edited` is now persisted (set by
`saveText`, by a hand-typed `saveTranscript`, cleared with the decode by `setLanguage`, and INFERRED on
first read for a pre-flag row whose `text != recognized`, so an inbox reviewed by an older build freezes as
it stands) and `rowFor` passes `replace = !entry.edited` into `VoiceJudging.judge`, whose new `replace`
flag derives the marks and hands the text back untouched; **the judge's three per-word lists now describe
the words that STAND** — it replaced known misrecognitions in a `StringBuilder` while returning the
confidences/judgements/originals of the words that stood BEFORE, so any replacement that was not exactly
one word (`jsemtady` → `jsem tady`) shifted every later word onto the wrong recognition, confidence and
mark, and the dictation path hangs its underlines and `SuggestionSpan` originals on the same indices; one
forward pass rebuilds all three against the new text with the recognised token riding on the FIRST word a
replacement reads as, and `judge` gained a pure entry point (`knowledge`, `isKnownWord` instead of three
repositories) which is what made `VoiceJudgingTest` possible at all. Plus **per-sentence Transcribe / Copy
/ Share**: Transcribe decodes that one clip (on a row that already reads something it says "Transcribe
again" and confirms first — "Transcribe all" still skips every row with text), Copy puts the current text
on the clipboard, Share hands it on as `text/plain` and never the recording; the row's controls moved into
the existing `FlowLayout` so six pills wrap instead of running off a folded screen at a 150 % font scale,
with Send still on a line of its own. And **leaving the review returns to 言語島's board** (contract
§8/§8a, agreed with the 自由作業盤 chat): the board **finishes itself** when a tile hands its task over
(`GengoshimaBoardActivity`), so there is nothing behind the review to reveal — in no task, in no recents —
and it is `exported="false"`, so 自由作業盤 added a door of its own
(`shiroikuma.jiyusagyoban.action.OPEN_GENGOSHIMA_BOARD`, the mirror of our `WalkCaptureEntryActivity`)
which the review fires package-pinned and resolve-checked on Back, the toolbar arrow and Close whenever it
was opened through our door; a caller may name a 自由作業盤 task instead in the door's one optional
`return_task` extra (run through that app's own exported `TaskRunActivity`), an explicit task wins, the
board is the default, and with neither the page closes as before. The `+352` attempt —
`getLaunchIntentForPackage` — was wrong twice: the board lives in its own `.gengoshimaboard` task, not
`MainActivity`'s (白い熊 landed on the Variables page), and the board was gone regardless. Suite 2 188
green.

**Shipped since `+354`** (the `+355` line): **a hand edit of a walk sentence costs only the words it
changed** — editing the whole sentence took the colour marks off every word in it, the untouched ones
included, because two of the four are EVENTS and were never written down anywhere: the word an earlier
correction replaced when the sentence was decoded (blue, ↺ puts the recognition back) and the word
corrected here by hand (green). The review page rebuilds every row from the store after each save and
each fold of the phone, so blue died on `+354`'s own rule (a settled row is judged with
`replace = false`, and a row that is never rewritten produces no `originals`) and green never outlived
even the save of the correction that earned it (`Word.corrected` lives only in the live ledger); the
other two are DERIVED and were always right — the stored confidences are re-aligned onto the words that
now stand, and "not a word of this language" is re-asked of the dictionary every time.
`service/voice/VoiceSettledWords.kt` now holds `{index, heard, state}` per settled word,
`VoiceCaptureStore.Entry.settled` persists it in the inbox index beside the text (a fresh decode and
`setLanguage` clear it, a failed attempt keeps it), and `rowFor` restores it through
`VoiceSessionLedger.add`'s new `correctedAt` set — so a restored replacement gets its ↺ pill and its
"Heard:" line back, a restored correction is green rather than blue, and `recordAcceptance` records the
"replacement you let stand" evidence for settled sentences again. A hand edit carries them onto the new
text by the same core matching the confidences use (`VoiceTranscript.alignByCore`, extracted out of
`alignConfidences` so the two cannot drift), so only a word really changed loses its mark; `of()` indexes
against `currentText()` counting intact words only, so a run of words pulled into one correction leaves
the words after it where they now are; and `commitCorrection` saves the ledger's own state with the text
it describes, so a correction survives the rebuild its own save triggers. **The rule:** screen state the
page cannot re-derive has to be persisted, because every row is rebuilt from the store — the lesson
`VoicePendingStore` already embodies, having persisted exactly these per-word flags for the dictation
review all along. Rows edited by an older build have nothing stored and cannot get their blue or green
back. Suite 2 195 green (`VoiceSettledWordsTest` runs the page's own sequence — judge, ledger, read the
marks, carry, judge and rebuild — and was verified to fail 3 of 5 against the old behaviour).

**Shipped since `+355`** (the `+361` line): **a walk recording that is not one sentence is kept too** —
the screen-off recorder marks a sentence with a 物理鍵 press, so a missed, held or mid-breath-stopped press
left a recording that was no sentence and could only be deleted, though the walk cannot be walked again;
**Save as OGG** (`service/voice/VoiceOggExport.kt`, `MediaCodec` Opus → `MediaMuxer`, API 29+) writes it into
a directory 白い熊 picks once (`voice_recording_path`, deliberately NOT in the backup — a path is a fact
about one phone) named by its `capturedAt`, as a `.part` renamed only when the encoder finishes and never
over an existing name, and **Cut into sentences** (`service/voice/VoiceLongSplit.kt`) splits it at its own
pauses into inbox rows; each is offered ONCE, what has been done is on the row, and the recording goes only
when both have been — and keeping the audio is offered on EVERY row that still has its recording, not only
a long one (contract §9, 白い熊: what makes audio worth keeping is what was said into it). **The row's pills
are draggable** (`settings/voice/VoiceCaptureControls.kt`): ONE order over all nine controls, each row
rendering the subset it has in that sequence, so a pill moved under one sentence moves under all of them —
a long press lifts it into a framework drag (the dragged id is recorded BEFORE `startDragAndDrop`, since
ACTION_DRAG_STARTED arrives off the back of that call and `getClipData` is null until the drop), the
`FlowLayout` reorders its children live under the finger, and the drop writes the order to
`voice_capture_button_order`, which DOES ride in the backup. **Only the dragged pill moves** — rewriting the
whole order from the row that was dragged in would let a long row's four pills decide where Copy and Share
sit on every sentence, from a line they never appear on — so the drop is read as "before THAT shown one",
with the controls the row has no pill for keeping their places; **Save as OGG now comes after Delete**
(白い熊, 2026-10-20), the drag is confined to the row it started in (every row has a pill with the same
id), and Send keeps its own line. In the directory browser **"Use this directory" is the POSITIVE button**,
at the bottom right of Cancel — a decision belongs where a dialog's decisions are, not at the top of a list
of places to go. Plus **the cluster bar predicts from what 白い熊 types** (a word's own typing count earns a
rung above dictionary frequency) and **the strongly preferred forms outrank every count**: `(io mwk` IS
"I'm" and `(io btn sh)` IS "it's", but the apostrophe is on no band so those taps spell the bare "im"/"ith"
and the contraction must come from the curated table — emitted at `0.995` it lost to a typed word's
`0.9994`, so "implement" and "other" took the row; `queryPreferredFormSuggestions` is now a rung of its own
at `CONTRACTION_PREFERRED_CONFIDENCE = 1.05`, run FIRST in `querySingleLanguage`, above the user dictionary
(deliberately above 1.0, which every ladder tops out at — a decision, not a probability). With the
apostrophe TAPPED the buffer is `it'h` and the open-class possessive synthesized over every allowed head
ranked "in's" first, so `Contractions.candidatesForBands` now matches a contraction TWO ways — the bare key
and the form itself — and the real one leads with the possessive under it (still offered on purpose, `+312`).
**Right arrow releases the composing word**: at the end of the text `KEYCODE_DPAD_RIGHT` moves nothing, no
selection change arrives, nothing invalidated the composing state, so the next Space committed a candidate
instead of typing a space; the released word is NOT learned and NOT counted as typed (Japanese exempt — an
arrow during kana conversion means something else). **Č on a shifted Czech cluster board** — two faults:
`clearShiftAfterCharacter` ran before the arming was noticed (so the diacritic itself spent the shift and
the base arrived lowercase), and the `is KeyboardKey.Action` branch cleared `pendingDeadKey` for SHIFT,
discarding the háček; arming now spends nothing, the COMPOSED letter spends the shift, and Shift/caps-lock
leave an armed mark alone while space, Enter, backspace and a layer switch still end it. **Auto-capitalisation
in an editor that buffers its edits** — after writing a terminal mark the handler asked the field for the
text it had just written, INSIDE its own batch edit, and every Compose text field (the Android Claude app
among them) answers with the pre-commit text, so the mark and its space were invisible and no capital was
ever armed there; the four punctuation sites now report what they wrote, a suppressed trailing space still
means no capital (`10. května` untouched), and the period cases need Robolectric because ICU's `S_TERM` is
stubbed false in plain unit tests. **NEVER READ BACK YOUR OWN WRITE INSIDE A BATCH EDIT.** And the word
**"folder" is gone** — the Library git archive and its browser (two resource NAMES with it:
`library_git_select_directory`, `library_git_new_directory`), Export/import, the voice model import,
`browseForDirectory` in both fragments, the comments/KDoc of five files, README, `docs/PLAN.md` and the
fork's own `CHANGELOG.md` entries; the CLDR emoji keywords for 📂/📁 are left alone, being what someone
types to FIND the emoji. Suite 2 259 green.

**Shipped since `+361`** (the `+362` line): **the word the taps spell leads the candidate row** —
one tap on `(io` offered "in it is on I" and three on `;l:` `aev` `btn` offered
"let's language lens languages let", the word actually spelled LAST, because the band-constrained
PREFIX ladders (`queryTypedHistorySuggestions`, `queryLearnedHeavySuggestions`,
`queryCompletionSuggestions`) score through `learnedHeavyConfidence` — 0.9994 rising to 1.0 — while the
exact-length DAWG walk tops out at 0.99, so a count that says how often a word has been typed, and
nothing about how much of it the taps account for, buried the word being typed;
`SpellCheckManager.holdBackBeyondTaps` (run inside `mergeAndRankSuggestions` BEFORE the pool cap, or a
full-length word is truncated out of the row it should lead) now holds every prediction standing above
the BEST full-length word down to just under it (`BEYOND_TAPS_GAP`), keeping their own order — so one
tap answers "I in it is on" and three "let let's language lens languages". **Deliberately NOT the
strict reading**: measured against the real `en.urik`, those three taps spell SIX words
(let 1.74M · lab 29819 · lan 2780 · len 2598 · lat 363 · leb 44), so "all short ones first" would bury
the word 白い熊 types behind five rarities — one word moves, not the band. Held above the rule: the
preferred forms above 1.0 (`(io mwk` still MEANS "I'm" though those taps also spell "ok"), the user
dictionary (a shortcut's surface — "on my way" off three taps — says nothing about its taps), and the
apostrophe, which is on no band and costs no tap, so length is counted WITHOUT apostrophes ("don't" off
four taps is full-length; "let's" off three still wants a fourth). **Cluster boards only** — on a flat
board the buffer IS the word and already leads the bar, and a longer candidate there is usually a real
correction ("helo" → "hello" must not fall behind "help"; the suite caught both that and
"dont" → "don't" against the first cut). This REVERSES one aspect of the `+361` ranking: a word typed
once no longer leads every rival — with three taps spelling "rec", "rec" leads and "recommend" is
second (`TypedHistoryPredictionTest` says so in those words). Suite 2 265 green
(`FullWordLeadsPredictionTest`, verified to fail 3 of 6 against the old ranking).

**Shipped since `+362`** (the `+368` line): **full-word peers** — `holdBackBeyondTaps` holds predictions
under the WEAKEST full-length word within `FULL_WORD_PEER_MARGIN` (0.05) of the best, so "hiwe" leads
"some home" before "something"; **the compass guide hides** when the long-press strip opens;
**10c long-press = the strip** — `KeyboardKey.Character.longPressExtraKeys` (layout `longPressKeys`) shown
verbatim by a restyled `CharacterVariationPopup` at `extraStripTextSizePx`, the en 10c boards carrying
GNU 15c's lists; **tap-only predictions after a number** (`InputStateManager.clearCandidateSelection`, Space
with no explicit selection on an empty buffer types a space — "1. " not "1.57"); **the slash rule** —
`/ @ \ §` (`SPACE_KEEPING_MARKS`) keep a space PRESSED with Space ("and /") but attach straight after the
word or after the space a TAPPED candidate added (`tapAddedSpaceAfter`, "and/or"), long-press Space after a
tapped word confirms its space; **editor slides** — the codec reads a slide stored as a full key object
(character/macro/chord), and `settings/library/EditorKeyObjects` keeps an action/chord/layer slide's binding
and label when the editor opens it; **the kxkb UI page in the black-yellow settings rules**
(`KxkbActionPreference` pills, 2 dp rows, bold label + dim-gold left rule on explained rows via an
`onCreateAdapter` bind hook). Suite green.

**Shipped since `+368`** (the `+381` line): **the layout editor edits what the keyboard reads** — the
long-press (XK) list (`longPressKeys`) on compass and flat keys, a real numeric `width` field (the dead
`widthClass` dropdown and `overrideWidths` sliders removed; an action key no longer loses its width when its
key object is rebuilt — `replaceKeepingSize`), the compass `shifted` face as a page of its own, appearance
numbers as switch + typed value, `keyType`, the layout's `showFlickHints`, and the special-key picker storing
the lower-case action names the codec reads (every pick used to parse as Enter); fields the engine ignores
are off the page and ride through untouched. The renderer now honours per-key `hintScale`,
`labelOffsetX/Y`, `clusterLeft/RightOffset` and `flickTop/Bottom/Left/RightOffset` (fractions of the key's
size, as in futokxkb); a `case` key takes its own `width` only where its `normal` face has none (the two
DISAGREE on 141 bundled keys — the face's is what is drawn). **Pending changes**: the key page shows Cancel +
Apply on top only while dirty (`EditorChrome`, order-insensitive `canonical` + `comparable`, which reads a
key the editor merely opened as unchanged); the main page shows Cancel + Activate only while dirty, and
Activate applies, activates and leaves. **An edit reaches every app**: each app remembers its board per fold
state (`per_app_layout_bindings`), and an app bound to the STOCK layout switched back to it on every focus
while the editor made a new copy on every open (twelve “GNU 15c” copies on 2026-11-20) — leaving the editor
now settles it (`settleOnExit`: a changed stock's copy replaces it in every binding via
`SettingsRepository.rebindPerAppLayouts` + `CustomLayoutStore.familyOf`; an unchanged copy is deleted again),
the Library's Activate rebinds too, `restoreLayoutForApp` resolves a bound stock to the active copy of that
board, and the IME rebuilds on `KeyboardRepository.layoutEdits`. **Diagnosis recipe:** the app-private store
is readable over adb through the automation export (`am broadcast -a shiroikuma.kxkb.action.EXPORT_STATE
--es path /sdcard/tmp/… --es items layouts,per_app`). **The black-yellow theme, whole app** (`chrome/`):
settable colour roles in device-protected prefs (`ChromeColors`), `Pills`, `KxkbSwitch` (a `SwitchCompat`
that draws itself), `ChromeIcons` (drawn in code), `KxkbViewInflater` (the theme's `viewInflaterClass` —
inflated buttons, dialog button bars, switches), `ChromeDialogs`, `PillMenuItemView` + `MenuPills`,
`ChromePreferences` (icons + tight rows on the plain preference pages), and the kxkb UI page as a folding
accordion with a draggable chip index (`SectionIndex`, `ChromePageState`; **a preference's root view loses
its id on bind — look the row up as `holder.itemView`**). Suite 2 304 green.

**Shipped since `+381`** (the `+382` line): **the Library list keeps its scroll position** — a
switcher toggle rebuilt the list and sometimes threw the page to the top: `rebuild()` emptied the list
BEFORE a suspending store read, so a frame drawn in that gap saw a list shorter than the screen and
the `ScrollView` clamped its offset to zero (a race, hence "only sometimes"); every suspending read
now comes first, the list is held at its height (`minimumHeight`) until the async git section has
been built too (`buildGitSection` returns its `Job`), and the offset is restored. **A `case` key's
page lists each shift state's slides** — under every state holding a cluster/compass/column key, its
slide rows (Edit / Add key / ✕) drill straight to `path + state + dir` (`slotRow` takes a `holder` +
`prefix`), with a note that "Edit" on the state opens the whole key; the band letters stay behind it.

**Shipped since `+382`** (the `+383` line): **each fold state keeps its own board** — the per-app
bindings (`per_app_layout_bindings`) were distinct per fold state all along, but an app·geometry never
bound fell back to the ONE global `active_layout_by_language` cell, so a pick semi-folded showed up
folded in every app not set up there by hand (most apps hold one binding). New store
`geometry_layouts` (key `<geometry>` + U+001F + `<language>` → layout id; written by
`rememberLayoutForApp` and by the Library's Activate for the geometry in `currentSizeTarget`; until a
pick exists, `getGeometryLayout` answers the board MOST per-app bindings of that geometry·language
name); `layoutForGeometry` is the one resolver — the app's binding when it is for that language →
the geometry's board → the global cell — used by `restoreLayoutForApp` (which now also serves an app
with no language memory, in the language it is shown in) and by `handleLanguageSwitch`, which used
to load the board the language had in ANOTHER fold state and then bind it to this one. Restores run
under `restoreLayoutMutex` and read the geometry INSIDE the lock (two interleaved restores let the
old fold state write last). `CustomLayoutStore.standInFor` (pure) replaces the `+381` family rule on
the read path: an existing copy opens itself, a stock opens the active copy of it or the one copy the
switcher offers in its place; `supersededBy` (family minus other existing copies) is what a rebind
moves — two copies of one board are two boards. `rebindPerAppLayouts` moves the geometry boards too;
the key rides in the **Per-app** backup part. The on-device fault was NOT reproduced — these are the
crossings found in the code. Suite 2 308 green.

**Shipped since `+383`** (the `+384` line): **an edited copy takes its stock's place in the
switcher** — the editor made the copy of a stock layout active but never touched the switcher's visible
set (`visible_layouts_by_language`, explicit since the defaults migration), so the switcher kept
offering the STOCK under the same name; switching away and back picked the unedited stock by its id,
and `switchToLayout` bound the app and the fold state to it (the Library showed exactly that: stock
displayed, copy not). `SettingsRepository.replaceInSwitcher` (pure rule: `swapInSwitcher`) now swaps
the ids — on `settleOnExit` for a changed copy (a copy made just now always; an existing one only when
hidden), on the Library's Activate of a hidden copy whose stock is offered, and in reverse on delete.
The editor's rule is unchanged: an active COPY is edited in place, only an active stock is copied.
Suite 2 312 green.

**Released `0.23.1+384`** (2026-11-28; the work above). **Released `0.23.1+383`** (2026-11-26; the `+383` work above). **Released `0.23.1+382`** (2026-11-22; the `+381`–`+382` work above). **Released `0.23.1+381`** (2026-11-20; the `+368`–`+381` work above). **Released `0.23.1+368`** (2026-11-10; the `+362`–`+368` work above). **Released `0.23.1+362`** (2026-10-29;
tagged `0.23.1+362` — the word the taps spell in full leads the
candidate row; APK attached, on the fork's GitHub; default branch `custom`; README badge +
`CHANGELOG.md` track it). **Release tags carry NO `v` prefix** (白い熊,
2026-09-05): the first fork release was the bare `0.23.1+72`, the `v` crept in at `+147`, and the 30 tags
from `+147` to `+316` were renamed to bare — their GitHub releases were MOVED onto the new tags
(`gh release edit --tag`), never deleted and re-cut, so every APK asset, release note and **publication**
date survived; 11 release TITLES that also carried the `v` were stripped to match. Upstream Urik's own tags
(`v0.23.1-beta`, `v0.8.x`, …) are untouched — the rename matched `^v0\.23\.1\+[0-9]+$` only.
**The retag gotcha:** a release's `created_at` is the date of the TAG OBJECT, and the releases page orders
by it — so recreating 30 tags at once sorted them all above the genuinely newest release, which had an
older tag object. `publishedAt` is untouched and the `releases/latest` API stayed correct, but the page
looked wrong until `0.23.1+320`'s tag was force-recreated so its object was the newest again. Retag oldest
first, or re-cut the newest tag last. Recent fork releases:
`+320`, `+321`, `+324`, `+335`, `+337`, `+338`, `+343`, `+347`, `+348`, `+349`, `+350`, `+354`,
`+355`, `+361`, `+362`, `+368`, `+381`, `+382`, `+383`, `+384` (earlier: `+316`, `+313`, `+72`, `+147`, `+156`, `+164`, `+172`, `+198`, `+204`,
`+211`, `+213`,
`+214`, `+215`, `+217`, `+222`, `+230`, `+250`, `+287`, `+292`, `+295`, `+296`, `+298`, `+299`, `+300`,
`+301`, `+302`, `+304`, `+305`, `+306`, `+309`, `+312`). Remaining M5 tail (low priority): number/arrow
rows on the look page, quick-period flick. Full architecture + milestone sequence in `docs/PLAN.md`.

**0.23.1-beta+389 (2026-12-08) — the black-yellow theme in full, and the number pad in the editor.** The app's
own pages have 61 colour roles (`chrome/ChromeRoleTable.kt`, generated by `.scratch/gen_roles.py`, which is
gitignored), stored by `chrome/ChromeColors.kt`. The mixed way: our layouts carry `android:tag="ink:|bg:|tint:<role>"`
and are painted in `chrome/KxkbViewInflater.kt`; the theme and upstream's layouts name `@color/kxr_<key>`
(default `values/` only), which `chrome/ChromePalette.kt` overrides per activity through
`com/google/android/material/color/KxkbColorLoaderBridge.java` (Android 11+; never the IME). The UI page has
"App language" first (`chrome/AppLanguage.kt`, `chrome/LanguagePicker.kt`, flags in `drawable-nodpi/`),
"About this app" under the index, and the section registry `SECTION_LOOK`. The editor shows the shared
built-in number pad on every layout (`data/BuiltInNumpad.kt`, `settings/library/EditorPages.kt`) and stores a
copy only when it is changed. Japanese is complete: `values-ja/strings.xml` plus `values-ja/strings_kxkb.xml`.
Not yet confirmed on the device when this was written. Fork releases: add `+389`.

**0.23.1-beta+390 (2026-12-09) — upstream's posture fix, ported.** Upstream commit `0d3a9ac` (#843) is not in
any upstream tag yet; it is ported by hand into `service/PostureDetector.kt` (`refresh()`, which our HALL
listener uses too and which recomputes `foldState`; orientation from the metrics) and
`UrikInputMethodService.onStartInputView`. When the next upstream beta contains it, the rebase conflicts in
those two places and our port is kept. Fork releases: add `+390`.

**0.23.1-beta+394 (2026-12-10) — the character card, and corrections that are remembered.** The card is
`ui/keyboard/components/CharInfoCardPopup.kt`, a canvas-drawn popup of its own: not touchable while a row is
up, touchable once held (hit regions recorded while drawing, pages for the lookalikes and the notations).
`unicode/UnicodeInfo.kt` reads everything from the platform ICU; `unicode/UnicodeJa.kt` loads the generated
tables in `assets/unicode/` off the main thread (`tools/unicode_ja/build_names.py` writes them; its sources
are downloaded, not tracked). Both long-press rows feed it: `ExtraKeyStripPopup` (hold zone above the row,
`Release.PIN`, `PIN_SENTINEL`) and `CharacterVariationPopup` (`pinRequested`, checked by
`KeyTouchDispatcher.tryPinCard`); `KeyboardLayoutManager` owns `charCard` and `pinnedCard`.
`ExtraKeyStripPopup.kt` holds NUL bytes in its sentinel strings — grep treats it as binary.
`data/LongPressListEditor.kt` appends to a key's `longPressKeys` in the raw layout JSON, finding the key by
its own character and its exact list. Corrections: the overlay's ✓ calls `SpellCheckManager.learnCorrection`
(a user-dictionary SHORTCUT keyed by the composing buffer); `UserDictionaryRepository.Entry.foldedKey` has
punctuation folded away and `typedInFull` closes shortcuts and abbreviations to exact length;
`data/AbbreviationDefaults.kt` is the starter set, adopted on first use in `recordUserDictionaryUse`;
`AutoCorrectionEngine` never forces a `userdict` or `abbreviation` candidate. `CharInfoCardRenderTest` writes
real card pictures to `app/build/char-card/`. +391 was confirmed on the device; the hold gesture (+392), the
additions of +393 and the corrections of +394 were not yet when this was written. Fork releases: add `+394`.

## 1.0.0+000 — our own version numbering, one-shot alt and symbol pages (2026-12-12)

**Version.** 白い熊, 2026-12-12: upstream looks abandoned, so the fork numbers itself. `gradle.properties`
has a new key `FORK_VERSION_NAME` (`1.0.0`), raised by hand and only when 白い熊 says so; the name is
`<FORK_VERSION_NAME>+NNN`, the counter restarted at `+000`, and `FORK_VERSION_CODE` went on counting
(`640395` for this build). `app/build.gradle.kts` reads it as `forkBaseVersionName`; upstream's literals
stay above the fork lines for the rebase. Tags from here on are `1.0.0+NNN`.

**One-shot pages.** `KeyboardModeUtils.shouldReturnToLettersAfterKey` is true for `NUMBERS`, `SYMBOLS`
and `SYMBOLS_SECONDARY`, false for `LETTERS` and `NUMPAD`. `UrikInputMethodService.returnToLettersAfterAltKey`
is called at the points every entered character passes — `onLetterInput`, `onNonLetterInput` (the router
feeds both for taps, flicks and long-press rows) and the special-token branch of `onKeyClick` — and emits
`ModeChanged(LETTERS)`. Action keys, flick-bound actions (arrows), cycle (multitap) keys and an arming dead
key never reach it, so they leave the page up. There is no setting for it. Only `KeyboardModeUtilsTest` was
run for this build; the behaviour was not yet confirmed on the device when this was written. The R8 mapping
of the build is kept in `.scratch/mapping-1.0.0+000.txt`. Fork releases: add `1.0.0+000`.

## 1.0.1+000 — split keyboard with a solid middle, the keyboard follows the app language (2026-12-14)

**Solid middle.** `KeyboardLookKnobs.splitSolid` (token `sps`, in `dimensionOnly`, so per
app·layout·geometry like `splitFraction`) is carried into `AdaptiveDimensions.splitSolid`. With it set,
`KeyboardLayoutManager` and `UrikInputMethodService.applySwipeKeyboardBackground` paint a plain fill
instead of `SplitBackgroundDrawable`, and `onComputeInsets` leaves the default insets, so the app is laid
out above the keyboard. Toggles: the space menu's first column gets a ninth item on a split keyboard only
(action `split_solid` → `toggleSplitSolid`, stored like `commitResize`), and the switch `kb_ui_split_solid`
under “Keyboard” on the kxkb UI page, disabled while the split size is 0.

**App language in the keyboard.** The system's per-app language reaches activities only; an input method's
context is configured by the window manager with the phone's locale. `AppLanguage.applyToKeyboard` puts
the stored tag onto the service's resources (`updateConfiguration`) and is called in `onCreate`,
`onConfigurationChanged` and `onStartInputView`. The cause was reasoned from the platform, not measured:
neither change was confirmed on the device when this was written. Only the look-knob and
adaptive-dimension tests were run. The R8 mapping of the build is kept in `.scratch/mapping-1.0.1+000.txt`.
Fork releases: add `1.0.1+000`.

## 1.0.1+001 — a space pressed after a list number capitalises the next word (2026-12-14)

**Auto-cap after a hand-pressed space.** A period typed after a digit is a number-internal mark
(`CursorEditingUtils.isNumberInternalMark`) and commits without a trailing space, so in “1.2. ” the space
comes from `SpaceInputHandler`'s plain-space path. That path committed the space and then handed
`onCheckAutoCapitalization` a read-back (`safeGetTextBeforeCursor(50)`) taken inside the same batch edit —
stale in every editor that buffers its edits (Compose), the trap already fixed on 2026-10-20 for the
punctuation commits and the double-space period. The tail is now read before the space is written and
passed on with the space appended. The four spell-check branches above it still read back, which is
harmless there: a composing word never ends in a sentence-ending mark.

A side effect, wanted: “10. ” with a pressed Space now capitalises in those editors too, as it always did
in the others; “10.” followed straight by a word still takes the deferred separator and no capital.
The cause was reasoned from the code, not measured on the device. Tests run: `SpaceInputHandlerTest`
(one new case) and `AutoCapReportingTest`. The R8 mapping of the build is kept in
`.scratch/mapping-1.0.1+001.txt`.
Fork releases: add `1.0.1+001`.

## 1.1.0+000 — the character card opens its character in 白い熊 文字 (2026-12-14)

**“Open in 文字” on the held card.** 白い熊 文字 (`shiroikuma.moji`) published a contract for being opened
from outside: an explicit intent to `shiroikuma.moji.MainActivity`, action `shiroikuma.moji.action.SHOW`,
extra `codePoint` (int) for one character or `text` (String) for a sequence, `FLAG_ACTIVITY_NEW_TASK`
because a keyboard has no activity. `CharInfoCardPopup` adds a fourth pill, `HIT_MOJI`, last in the row of
a held card (`drawPills`); `openInMoji` sends one code point as `codePoint` and anything longer as `text`,
dismisses the card when the activity started, and puts a notice in the footer when it did not. The pill is
drawn only when the package is installed (`mojiInstalled`, asked once per card), which needs the new
`<package android:name="shiroikuma.moji" />` under `<queries>` in the manifest.

Not confirmed on the device when this was written — neither the pill row with four pills (it narrows its
text to fit, down to 0.6) nor 文字’s own side. Tests run: `CharInfoCardRenderTest`. The version went to
`1.1.0` on 白い熊’s word (second-number step). The R8 mapping of the build is kept in
`.scratch/mapping-1.1.0+000.txt`.
Fork releases: add `1.1.0+000`.

## 1.2.0+002 — 閉 layouts, filters, lock screen per fold state (2026-12-17)

**閉 layouts.** `.scratch/closed_layouts.py` (2026-12-16) made a `<id>_closed` variant of every layout whose
letters bottom row has two spacebars, inserted after its parent in `registry.json`; `.scratch/closed_widths.py`
(2026-12-17) added `gnu_5r10c_closed` / `gnu_qwerty_5r10c_closed` and set every bottom-row key of every 閉
page to width 1, the spacebar to 2 (白い熊: the only double-width key is the spacebar). The Japanese boards
took GNU 15c's bottom-row order plus a mic. The stock `gnu_5r15c.json` is 白い熊's custom copy (fetched with
a layouts-only `EXPORT_STATE` broadcast to `/sdcard/tmp`) minus the `action_settings` key.

**BFU per fold.** `BfuLayoutPrefs` keeps three picks (`bfu_layout_id`, `_folded`, `_semi`); the IME tracks
`repository.bfuFold` from the `PostureDetector` and reloads on a fold change while locked; the key height is
derived from the measured screen shares. `migrateOpenTo15c` sets the open picks to `gnu_5r15c` once.

**Filters.** `chrome/FilterBar.kt` (shared) + `chrome/FilterMeasures.kt`; roles in the area `FILTERS` via
`.scratch/gen_roles.py`. State, pins, order, open state and size live in the chrome prefs as `flt_<screen>_*`.
The Library's language sections fold under the `ChromePageState` page `library_langs`. Walk capture is the
`WALK_CAPTURE` backup part (`walk_capture/<uuid>.wav` + `walk_capture.json`, merged on restore).

Not confirmed on the device when this was written (filters, drag tick, BFU per fold, 閉 widths).
Builds `1.2.0+000` and `1.2.0+001` were delivered but not released. The R8 mappings are in
`.scratch/mapping-1.2.0+00{0,1,2}.txt`.
Fork releases: add `1.2.0+002`.

## 1.2.1+000 — 二 cluster layouts, folded switcher (2026-12-17)

**二 layouts.** `.scratch/ni_layouts.py` writes eight `<id>_ni` / `<id>_ni_closed` layouts from 白い熊's custom
copies (read from a layouts export kept as `.scratch/layouts-export-2026-12-17.json`) and the stock 閉
layouts. Clusters are regrouped by slot (left, tap, right) in the `normal` and `shifted` variants; on 9c
the `?` compass key becomes a case key s/S with the old key's attributes. Russian is left out (Cyrillic).

**Folded switcher.** `SettingsRepository` has `VISIBLE_LAYOUTS_FOLDED_BY_LANGUAGE` (raw backup name
`visible_layouts_folded_by_language`); the folded map is the open map overlaid with the folded entries.
`KeyboardLayoutManager.updateFoldedScreen` picks the map from the IME's `PostureDetector`; the Library runs
its own `PostureDetector` and rebuilds on a fold change. `replaceInSwitcher` swaps in both maps.

Not confirmed on the device when this was written. The R8 mapping is in `.scratch/mapping-1.2.1+000.txt`.
Fork releases: add `1.2.1+000`.

## 1.2.2+003 — armed modifiers; the 二 layouts removed (2026-12-19)

**Armed modifiers.** `UrikInputMethodService.armedMeta`: `handleFlickBinding` arms on an action named
`ctrl`/`alt`/`meta`; `spendArmedModifiers` (called first in `onKeyClick`) sends a character or an action
key as a chord through `emitCharChord`/`sendChordKeyEvent`; a `Layer` binding keeps it armed.
`modifierFlagOf` (hardware remap) now accepts the modifier on any slide. Editor: `KeyEditActivity.
specialKeyPicker` adds the three names for a slide.

**二 layouts removed** (白い熊, 2026-12-19) after builds 1.2.1+000 – 1.2.2+002 carried them.
`SettingsRepository.dropRemovedLayouts` cleans stored ids. Builds 1.2.2+000 – +002 were test builds, never
released; +002 swapped q/g in the stock 3p2 layouts and, by a one-time migration, in the user's copies —
a misreading. Stock is restored, and `CustomLayoutStore.restoreQgOnce` (flag `restore_q_g_2026_12_19`)
swaps copies with a `gfr` band back.

The R8 mapping is in `.scratch/mapping-1.2.2+003.txt`. Fork releases: add `1.2.2+003`.

## 1.2.3+001 — the word before decides between same-tap words (2026-12-19)

**Context ranking.** `SuggestionPipeline.rankPeersByContext` runs after `processWordInput` (the spell
checker's cache is keyed by the buffer alone, so context cannot live there), only on a cluster board with
an ambiguous buffer. `ContextPeerRanker.rerank` moves one peer to the leader's position: the peer with the
highest own pair count of at least 2 (`WordFrequencyRepository.pairCounts`, pending updates included), else
for English `EnglishContextRules.preferred` (about 95 rules, keyed by the previous word or `^` for a
sentence start; `EnglishContextRulesTest` refuses two rules that contradict). A peer is a full-length,
all-letter suggestion the taps really spell (`SpellCheckManager.spellsTaps`), never a user-dictionary
word, a preferred form or an edit-distance correction — build 1.2.3+000 (test build, never released)
lacked the last check and put “what” before “kept” after “it”.

**Pairs and punctuation.** `PairBoundary` decides the key a pair is stored and looked up under: the plain
previous word, or the word with its mark (`it.`, `it,`; dashes normalised to `–`) across `.,!?…:;–`;
none across a new line, a bracket or a quotation mark alone. `recordWordUsage` and `showBigramPredictions`
both use it; list numbers and caseless languages keep plain pairs (`usesPlainPairs`). Removing a learned
word also deletes its marked first-word rows (`deleteByFirstWords`). Pairs stored before this build stay,
false cross-sentence ones included; swipe scoring still uses the plain previous word.

The R8 mapping is in `.scratch/mapping-1.2.3+001.txt`. Fork releases: add `1.2.3+001`.

## 1.2.3+003 — bracket after bracket; English cluster copies made stock (2026-12-21)

**Bracket after bracket.** `CursorEditingUtils.opensAgainstClosingBracket`: an opening bracket `([{`
after a closing one `)]}` glues to it. `InputStateManager.bracketAddedSpace` marks the space a closing
bracket wrote (`NonLetterInputHandler.commitPunctuationAfterClusterCommit` sets it); the opener eats that
space only while the flag stands, so a pressed space stays. `SpaceInputHandler` swallows a Space pressed
right after such a bracket and clears the flag; Backspace clears it. `SuggestionPipeline.
coordinateSpecialCommit` applies the same rule to a custom-row bracket pair. Quotes are not brackets here.

**Copies made stock** (白い熊, 2026-12-21). `en_3p2_5r9c.json` and `en_3p2_5r4c.json` are the content of
白い熊's copies `en_3p2_5r9c_copy` / `en_3p2_5r4c_copy`, read from a layouts export of that day (the
`EXPORT_STATE` broadcast with `items=layouts`); only the letters page differed. The 閉 variants were not
changed. `SettingsRepository.adoptCopiesMadeStock` (flag `adopt_en_cluster_copies_2026_12_21` in
`kxkb_layout_migrations`, called after `dropRemovedLayouts` in the IME and the Library) runs once:
`CustomLayoutStore.dropCopiesMadeStock` deletes a copy that equals the stock asset
(`AdoptedCopies.sameLayout`, `2` equal to `2.0`), then the ids are rewritten in both switcher sets, the
active layout, `PER_APP_LAYOUT_BINDINGS`, `GEOMETRY_LAYOUTS`, `CURRENT_SIZE_TARGET` and the look map
(`AdoptedCopies.rewriteLookMap`; the copy's size wins over the stock's).

Build `1.2.3+002` (bracket change alone) was delivered but not released. The R8 mapping is in
`.scratch/mapping-1.2.3+003.txt`. Fork releases: add `1.2.3+003`.

**Word lists, house tabs, 9c modifiers** (白い熊, 2026-12-22; release `1.2.3+010`, builds `+004`–`+009`
delivered, not released). `settings/wordlists/WordListsFragment` hosts `LearnedWordsFragment` and the new
`settings/wordpairs/` (`WordPairsFragment`, `WordPairsViewModel`, `WordPairDialog`; repository
`allPairs` / `deletePair` / `savePair`, DAO `deleteById`) as child fragments under `chrome/TabRow.top`;
each child puts `TabRow.sub` (languages, one shared key `tab_word_lists_language` in the chrome
preferences) above its `FilterBar`, whose states are now typed / registered and deciding / once.
`TabRow` is the house tab bar re-derived from 白い熊 天気 (roles `TAB_LABEL`, `TAB_DIM`, `TAB_FRAME`,
added through `.scratch/gen_roles.py`). `chrome/LetterList` groups rows by letter (one heading per
letter, “#” and “0–9” first; open letters in `ChromePageState`). `EnglishContextRules` takes two-word
keys (`WordContext.wordBefore`); `CustomSuggestionRow.pinned` / `layOut` keep the pairs at the end of
the bar (`SwipeKeyboardView.activeSuggestionIndices` maps chips to list indices);
`CursorEditingUtils.predictionNeedsLeadingSpace` writes the owed space before a committed prediction.
The four 9c layouts (`en`/`cs`, open and 閉): Ctrl key = tap `alt0`, up `ctrl` (“C-”), down `alt3`; the
key under it “Meta” = tap `alt1`, up `alt` (“M-”); Tab and Esc without `altGr`; `appearance.fontScale`
0.36 (Ctrl, Meta) and 0.48 (Esc). `KeyboardLayoutManager.flickFace` leaves a slot with a binding
uncapitalised. Open: “Give we” still offered “we” first although “give → me” was stored three times —
cause not found. Not checked on the device beyond 白い熊's screenshots. R8 mappings in
`.scratch/mapping-1.2.3+004.txt` … `+010.txt`. Fork releases: add `1.2.3+010`.

**Voice memos through the door, mic-key signals** (白い熊, 2026-12-22; release `1.3.1+000`, builds
`1.3.0+000` and `1.3.0+001` delivered, not released; project 音声覚書). Mic key: `VoiceInputController`
plays two beeps and opens the recorder `START_SIGNAL_MS` (360 ms) later (`pendingStart`), three beeps
`END_SIGNAL_DELAY_MS` after `finishListening` (`endSignalled` keeps `finishSession` from repeating them);
`voiceBeepVolume` (default 30, slider 5–100) scales `BEEP_FULL_LEVEL`; the beeps switch left the
continuous-dictation block of `VoiceSettingsFragment`. The door: `AutomationProvider.voiceMemo` serves
`voice_transcribe` / `voice_status` / `voice_correct` / `voice_accept` (refusals `ERR:…`, unlike the
older methods' `ERROR:…`); `AutomationCallers.VOICE_CALLERS` pins `shiroikuma.mpvkakucho` for those four
only (also in the manifest's `<queries>`). `service/voice/VoiceMemo` is the memo and its word
operations (pure, `VoiceMemoTest`), `data/VoiceMemoStore` one JSON per memo under `filesDir/voice_memo/`,
`VoiceMemoTranscriber` (singleton, own scope; Hilt entry point `Access`) copies the audio to
`voice_corpus/<id>.wav` inside the call, plans the cuts with `VoiceLongSplit`, decodes cut by cut with
`transcribeSamples(timestamps = true)` and teaches through `VoiceCorpusRepository.recordExternal`;
`automation/VoiceTranscribeService` is only the foreground notification. Phrase marks: submodule
`Recognizer.recognizeWithTimestamps` → `RecognizerListener.onSpeechRecognizedSegments` →
`VoiceTranscript.segments` → `VoiceMemo.addCut` (cuts are the decode units, pieces the phrases); the
plain decode is the fallback. `VoiceMemoAlternatives` + `SpellCheckManager.closeWords` fill a doubtful
word's alternatives; `UrikInputMethodService.voiceMemoAlternatives` puts them in place of the custom
row for a field whose `privateImeOptions` holds `shiroikuma.kxkb.voice=<utterance>:<word id>` (fields
of MPV 拡張 and 自由作業盤 only), and a tap replaces the field's content. The contract is
`docs/sister-app-contract-kxkb-voice-transcribe.md` in the 自由作業盤 repository (section 7 holds what
kxkb answers beyond it). Known limits: the mic does not start while a cut is being decoded; a Japanese
piece is one word; no true word times (the model export gives no attention weights). Not checked on
the device: the beeps, the decode with timestamps, the four methods, the candidate bar — the timestamp
rules ran only as a Python copy on the PC. R8 mapping in `.scratch/mapping-1.3.1+000.txt` (those of
`1.3.0+000` and `+001` were not kept). Fork releases: add `1.3.1+000`.

**Voice memos: language, decode again, words on the speech, Japanese words, FLAC and Opus** (白い熊,
2026-12-22; release `1.3.2+001`, builds `1.3.1+001` and `1.3.2+000` delivered, not released; project
音声覚書, ordered through the 自由作業盤 chat as hub). `VoiceMemoTranscriber.transcribe` takes `findOnly`
(lookup by source or hash, nothing copied, no model needed; `rewind` puts a descriptor back to its
first byte before and after reading) and `again` (`known` → `VoiceMemo.restart`: words, pieces, cuts
and `reviewed` cleared, revision and word-id counter go on; refused as `ERR:not_done` unless `done` or
`failed`). Language: absent or `auto` = `LANGUAGE_AUTO` (a stored `""` of older builds is read as
`auto`); `VoiceInputController.keyboardLanguages()` (active languages, GNU → `en`, only Whisper's
codes) goes through `transcribeSamples(autoLanguages = …)` to the submodule's
`Recognizer.setAutoLanguages`, which narrows the language step of an `auto` decode and reports the
chosen language's share through `RecognizerListener.onSpeechRecognizedLanguage` →
`VoiceTranscript.languageConfidence` → `VoiceMemo.languageConfidence`; the narrowing is set per file
decode and taken back in `resolveBatch`, so dictation detects as before. The door answers
`language_confidence` (Float) and `languages` (JSON array of `code`, `name`). Word times:
`VoiceWordTimes` (pure, `VoiceWordTimesTest` with the detector's real verdicts on two memos) —
`islands` from the per-frame verdicts (pause ≥ 150 ms, island ≥ 120 ms, which drops the microphone's
90 ms start thump), `place` (words over speaking time, each pause claims the nearest word boundary
within 350 ms or a fifth of the speech, punctuation pulls), `snapMarks` (a phrase mark within 500 ms of
a pause moves onto it); `decode` takes the verdicts on every run and hands them to `VoiceMemo.addCut`.
`JapaneseWords.split` (pure, `JapaneseWordsTest`) cuts a phrase by script; `heardOf` uses it for `ja`,
passing only the judge's low-confidence doubt down to the words. `VoiceAudioIntake` (MediaExtractor +
MediaCodec, `Resampler` = windowed sinc with cached phases, `ResamplerTest`) turns a file kept as
`voice_corpus/<id>.src` into the corpus WAV inside the job; `hasAudio` refuses a file without sound in
the call. `VoiceMemo.replace` (new text), `split`, `merge`, `insert`, `delete` clear `reviewed`.
Measured on the PC with the phone's own model files (a Python copy of the decode loop, in the session
scratchpad, not kept): between two words the decoder gives all time marks together a probability of
0.0001–0.001 and would choose round numbers unrelated to the sound, so no word times can be read from
it — true ones need a model export with attention weights; Whisper's phrase END marks are coarse too
(4.00 s in a 2.7 s memo). Opus at 32 kbit/s (libopus) gave the same words as FLAC on three short
English memos. Checked on the phone: only `VoiceAudioIntake`, run as a dex under `app_process` (FLAC
and WAV bit-identical, Opus aligned to the sample, ten minutes of Opus in 21 s); 白い熊 reported decode
again and FLAC memos working in 1.3.2+000. Not checked by this chat on the device: the door's new
extras (it answers only pinned callers), a Japanese memo (no recording existed; the split is tested on
text). The contract is `docs/sister-app-contract-kxkb-voice-transcribe.md` in the 自由作業盤 repository.
R8 mapping in `.scratch/mapping-1.3.2+001.txt` (those of `1.3.1+001` and `1.3.2+000` were not kept).
Fork releases: add `1.3.2+001`.

**Voice memos: a memo can be forgotten; Ogg against FLAC measured** (白い熊, 2026-12-22; build `1.3.3+000`, delivered, not released;
ordered through the 自由作業盤 chat as hub). `voice_forget` (pinned voice callers, `utterance`):
`VoiceMemoTranscriber.forget` takes the memo's turn in `active` the way a decode does (so `ERR:not_done`
while one runs or waits), then `VoiceMemoStore.delete` (the JSON and a `.part`), the kept audio
(`voice_corpus/<id>.wav`, `.wav.part`, `.src`) and `VoiceCorpusRepository.delete` (row, word evidence,
what it taught); the caller's own file is not touched. Answers `OK` with the utterance, nothing else.
The memo answers of the other four methods now carry `name` and, where the file came by path, `path`.
`VoiceMemoForgetTest`. The reason: a comparison of Ogg Opus (MediaCodec, 32 kbit/s, 16 kHz mono — the
recorder's settings in 自由作業盤) with FLAC on 15 memos left 15 Ogg entries in the store with no way
to remove them. Its result, on which 白い熊 decided that memos stay FLAC: Ogg is 35–41 % of the size;
texts identical in 7, different in writing only in 2, in words in 6 (FLAC better in 4, Ogg in 1, mixed
in 1; mostly Czech); language detection equal in all; a first decode takes 0.9–3.7 s longer (0.09–0.18 s
per second of speech) — the platform hands a FLAC out as finished 16 kHz PCM in 14–53 ms, while Opus goes
through the decoder in 20 ms packets (0.4–1.8 s for 10–20 s of speech, measured with the intake's loop
alone) and comes out at 48 kHz for `Resampler`. Speeding that up was dropped with the decision. The door
admits no adb shell, so every call in the comparison came from a task in 自由作業盤. Checked on the
device with `1.3.3+000` by the 自由作業盤 chat: the fifteen Ogg memos found by hash (`find_only`, the
files put back byte for byte), `name` ending in `.ogg`, `voice_forget` → `OK`, `voice_status` →
`ERR:unknown_utterance`; the fifteen real memos answered utterance, revision, name and text identically
before and after. The contract's wording is section 12 of the contract file there.
R8 mapping in `.scratch/mapping-1.3.3+000.txt`. Fork releases: add `1.3.3+000`.

**Czech Cluster 9c copy made stock** (白い熊, 2026-12-23; release `1.3.3+001`).
`cs_3p2_5r9c.json` is the content of 白い熊's copy `cs_3p2_5r9c_copy`, read from a layouts export of that
day, with the Esc, Ctrl and Meta keys (and Tab without `altGr`) of the English 9c put back. From the copy:
right Shift where the mic key was, `〇` on slide-up of `0`, `℃` on the numbers page, two toolbar entries
without trailing space. The 閉 variant is unchanged. `AdoptedCopies.BATCHES` gives each adoption its own
flag in `kxkb_layout_migrations` (`adopt_cs_cluster_9c_copy_2026_12_23`); because this stock differs from
the copy, the copy as adopted is kept in `assets/adopted/cs_3p2_5r9c_copy.json`
(`AdoptedCopies.adoptedSnapshot`) and `CustomLayoutStore.dropCopiesMadeStock` removes a copy equal to the
stock or to that snapshot. Not checked on the device. R8 mapping in `.scratch/mapping-1.3.3+001.txt`. Fork releases: add `1.3.3+001`.

**A learned word is offered from the next taps** (白い熊, 2026-12-24; release `1.3.3+002`).
“AOD”, typed five times, was missing from the row for `aev` `(io` `gdy`, although stored (`en`, count 7,
not blocked). Two caches hold suggestion lists: `SpellCheckManager`'s, cleared whole on every use, and
`TextInputProcessor`'s in front of it (TTL five minutes), where `invalidateWord` dropped only the entry
under the word itself — but the key is the typed buffer, on a cluster board the centre letters (“eid”).
`invalidateWord` now drops every list, and `recordWordUsage` calls it too (a dictionary word never reached
it). Tests in `TextInputProcessorTest` and `SuggestionPipelineTest`. R8 mapping in `.scratch/mapping-1.3.3+002.txt`. Fork releases: add `1.3.3+002`.

**Correction strip, alarm, no numbers in words** (白い熊, 2026-12-26 to 2026-12-30; builds `1.4.0+000`,
`1.4.0+001`, release `1.4.0+002`). `CorrectionJournal` holds the last 50 words in memory only;
`CorrectionCoordinator` finds the rivals (`SpellCheckManager.tapRivals`), corrects, undoes, recognises a
retyped rival and raises the alarm (`SuspectRules`, English, by the following word, plus stored
corrections). `WordCorrectionRepository` and the table `word_correction` (database version 11,
`MIGRATION_10_11`) keep what was corrected by the word before and after; one correction weighs three
typings. `CorrectionStripView` is hosted by `SwipeKeyboardView`; its height is the look knob
`correctionStripHeightDp` (token `csh`) or the layout's own field of the same name. In a backup the
corrections are inside the next-word part. `ContextPeerRanker.rankContractions` relaxes the rule of
2026-10-20 for its/it's and were/we're. `SuggestionPipeline.boundaryBefore`: a prediction committed with
nothing composing pairs with the last word, no longer with the one before it.
Numbers in words had two causes. The slip: `FlickGestureDetector.setClearSwipeProvider` with
`KeyboardLayoutManager.needsClearSwipe` (cluster key, letter centre, last typed character a letter,
position not a letter, guide not up; `clusterSwipeDp`, default 40). The overlap: all flick keys share one
detector; `flickOwner` / `finishHeldFlickKey` enter the held key when the next goes down, and
`cleanupButton` posts an overlapping press that a redraw would drop. Still open: a press that does not
overlap but falls into the redraw after a capital is lost as before. `CustomSuggestionRow.pinned` holds
`:@)` as the second of four, in every language whose row has it. Agreed for later: the stored word pairs
join the alarm once they are cleaned. 2 465 tests green; not checked on the device by this chat. R8
mappings in `.scratch/mapping-1.4.0+000.txt` to `+002`. Fork releases: add `1.4.0+002`.

**Start page, Tips page, test field in black-yellow** (白い熊, 2026-12-30; build `1.4.0+003`). `MainActivity` is one
scrolling column: name, icon, keyboard preview, then `addAction` pills with a note beneath — kxkb UI (main),
settings, Enable, Tips, About. The tips are `TipsSheet`, a pull-up in the dialog frame (a page of its own in +003, which
白い熊 did not want), and `AboutActivity` shows the UI page's own block (`chrome/AboutBlock.kt`, shared); the cursor tip gave way to
the space bar menu, which takes every slide from space first. The test field was a yellow slab because
`createEditText` tints the background and the tint filled the whole box: a field with its own frame now names
`box:<role>` in `android:tag` (`KxkbViewInflater.paintByTag`). The theme names the four Material surface roles
it had left out (`colorSurfaceContainerLow` and its kin), whose grey was the ground of every bottom sheet.
`StartPagesTest`. First look at the stored word pairs (read-only): only 43 of 430 English
and 2 of 47 Czech rival spots are clear (winner ≥ 8 and 8:1), 7 of 161 for it/in/on — too few for the alarm.

**Pairs thrown out, "I", no upstream in the About block** (白い熊, 2026-12-30; build `1.4.0+004`). Database
version 12 (`MIGRATION_11_12`, no new tables) runs `WordPairCleanup` once: the pairs 白い熊 read through and
rejected, and the words nsa / hhiuld / hhiw with their counts. "nsa" is out of the English dictionary
(`BareFormRemovelist`). An older backup restored brings the pairs back. The pronoun is stored in lower case
like every word but shown as "I" (`EnglishPronounCorrection.forDisplay`, the Word pairs page and dialog), and
"i’m" with the curly apostrophe is corrected too. 白い熊 kxkb is developed on its own: the About block names no
upstream; Urik's copyright notice stands on the licences page, as the GPL asks. Found: 109 English pairs (524 typings) and 34 Czech (90) join two words of the SAME
taps ("we me" 56, "when what" 32, "got dot") — a wrong word and its correction, stored as if they followed
each other. 2 471 tests green.

**Corrections stored as pairs, thrown out; README as our own keyboard** (白い熊, 2026-12-30; build `1.4.0+005`).
Database version 13 (`WordPairCleanup.dropCorrectionPairs`) deletes once the English and Czech pairs of two
words on the same taps, told by the cluster keys rather than a list, and "is to". Kept as real: it in, it on,
in it, on it, no to (both languages), ti to; Czech "tak jo" stays too. In the export the last such pair in
English dates from 2026-12-19. The README no longer calls 白い熊 kxkb a fork; one line credits Urik's code.

**The alarm reads the learned pairs** (白い熊, 2026-12-30; build `1.4.1+000`). `PairEvidence`, asked by
`CorrectionCoordinator.byPairs` after the stored corrections and `SuspectRules`: a rival that stood before the
FOLLOWING word at least 8 times, and 8 times as often as the typed word and as any other rival, raises the
alarm — per place, live, in every language. Silent for a chosen word, where the word before asks for the typed
one (own pairs or `EnglishContextRules`). Simulated on the export: buzzes at 87 of 36 048 English typings, most
of them real slips, and finds 33 % of simulated slips (Czech 2 of 4 519, 20 %); 5 and 5:1 would find 42 % and
buzz at 142. 2 479 tests green.

**The start page in big tiles** (白い熊, 2026-12-30; build `1.4.1+001`). `chrome/Tiles.kt` takes the place of the
pills with a note beneath, which did not read as one thing: one frame per action, pressed as a whole, with the
icon in a ring of its colour, title, note and ›. The kxkb UI tile spans the width in the 3 dp frame; the others
stand two to a row from 520 dp of width divided by the font scale, else one. 2 481 tests green.

**Released as `1.4.1+001`** (白い熊, 2026-12-30), builds `1.4.0+003` to `1.4.1+000` included. R8 mappings in
`.scratch/mapping-<version>.txt`. Fork releases: add `1.4.1+001`.

**Own capitals, and both spellings of a word** (白い熊, 2026-12-31; build `1.5.0+000`). “jiyūsagyōban” came
from the typing history, which is lower case; a shortcut or a correction is offered only once typed in full, so
its first taps were left to the history. `UserDictionaryRepository.casedValues` now dresses every store
(`SpellCheckManager.userCasing`, ahead of the `.cased` list). A word with two spellings — both added, or added
with a capital while `dictionaries/<lang>.common` (`tools/common_words.sh`, hunspell; en and cs, none for ru) has
it as an ordinary word — is split in two at the bar funnel (`SuggestionPipeline.withSpellings`), ordered by
`word_casing` (database version 14, `WordCasingRepository`): counts per word before, then overall, then the
user dictionary's. Written by `noteSpelling`, never where `shouldAutoCapitalize` holds. The plain spelling is not
preserve-case, so a sentence start makes the two one (`distinct` in the display only: the raw list keeps both,
for a change of shift). `recaseForCommit` looks for the exact spelling first. On a flat board the typed spelling
leads until the place has shown the other. The old pairs hold no case, so this starts without evidence.

**File dialog and share dialog** (白い熊, 2026-12-31; build `1.6.0+000`, 2027-01-01). `chrome/files/`: pages use
`FileChooser` (made as a fragment field; keeps the open request, its place and its extra through
`savedStateRegistry`, falls back to Android's picker without all-files access) → `FileDialog`. `SkTagNames.kt` and
`SkFileSearch.kt` are ported from 書類管理 and 相撲: a rule is changed there first. The filters above what was found
are `FilterBar(embedded = true)`. `chrome/share/`: `ShareDialog.show(activity, send)`, never `createChooser`; the
manifest's queries make the other apps visible. Choices of both live in the chrome prefs, so they travel with the
colours; the directories used last do not. Icons of pills there are set by side (`setCompoundDrawables…`, not
`…Relative…`): a pill measured before its direction is resolved left no room for the icon and cut “Cancel”.

**All files access at the start** (白い熊, 2027-01-01; build `1.6.0+001`). `chrome/files/FileAccess.kt`:
`atStart(activity, entry, restored)` in the `onCreate` of `MainActivity` (the entry) and of `SettingsActivity` (only
when it comes back after the process had ended, and never through 自由作業盤's door). An open question is kept over a
fold through `savedStateRegistry`. Tests set `FileAccess.missing`, since Robolectric cannot answer Android's question.

**The editor of the share pills** (白い熊, 2027-01-01; build `1.6.1+000`). Model: 書類管理's `SkShareEditor.kt`.
`ShareEditor` (the form), `SharePill` (the look of a pill with its edits, the glyphs, `SharePicture`),
`ShareColorPicker`, `AppIconPicker`. `ShareSession` holds what is open on one screen and reopens it after a fold:
a screen that shares calls `ShareDialog.attach(this)` in its `onCreate`. Its two launchers have fixed keys, so that an
answer on its way still arrives. `ShareTargets.saveLink` writes link, order and edits at once; edits are kept in
`share_edits` of the chrome prefs. The glyph key `folder` is the sister apps' common key, not a word of ours.

**Released as `1.6.1+000`** (白い熊, 2027-01-01), builds `1.5.0+000` to `1.6.0+001` included. R8 mappings in
`.scratch/mapping-<version>.txt`. Fork releases: add `1.6.1+000`.

**The four pinned items survive the cap** (白い熊, 2027-01-01; build `1.6.1+001`). `CustomSuggestionRow.merge` put a
pinned item lost to the cap of 16 back by dropping entries from the end, which could be pinned ones themselves: with
8 to 11 predictions one or two were missing. Their places are now set aside first. 2 538 tests green; the full suite
ran out of memory with Gradle's default test heap and was run with 4 GB, set by an init script outside the repository.

**No candidate left out that has room** (白い熊, 2027-01-01; build `1.6.1+002`). `populateSuggestions` counted the ▾ as
at least 40 dp and kept 16 dp more free, 85 px too much on the Mate XT. Every fixed item of the bar now counts with
its measured width, the dictation and warning signs included, and text widths are rounded up. Words are still taken in
order: the line ends at the first one that does not fit. 2 539 tests green.

**Released as `1.6.1+002`** (白い熊, 2027-01-01), build `1.6.1+001` included. R8 mappings in
`.scratch/mapping-<version>.txt`. Fork releases: add `1.6.1+002`.
