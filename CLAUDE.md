# shiroikuma-kxkb

A true-**FLOSS** fork of [Urik](https://github.com/urikdev/Urik) (GPL-3.0) — package `shiroikuma.kxkb`,
label **"白い熊 kxkb"**, installable side-by-side with upstream Urik and with any other keyboard.

This is the successor to `shiroikuma-futokxkb`. That fork built ~140 customisation commits on **FUTO
Keyboard**, but FUTO's licence (FUTO Source First License) is **not FLOSS** and cannot be relicensed by
us. So we are **re-implementing the whole kxkb feature span — in spirit, not in code — on Urik**, which is
GPL-3, pure-Kotlin, already ships cs/en/ru/ja dictionaries + layouts, a layout-agnostic flick/compass key
model, glide typing, themes/resize. **Do not copy FUTO source into this repo.**

The roadmap lives in **`docs/PLAN.md`**; what has shipped, build line by build line, in
**`docs/STATUS.md`** (the journal — read the part that touches what you are about to change).

**Sync, commit and release are the global skills “up”, “c”, “p”** with the sheet
`~/.claude/skills/up/repos/shiroikuma-kxkb.md`; this repository has no local skills.

## Architecture & directive (read before touching layouts/looks)

- **`~/git/shiroikuma-futokxkb` is the permanent design reference.** Study it to re-derive features and
  conventions (its `CLAUDE.md`, the `futo-keyboard-build`/`multiling-futo-conversion`/
  `cluster-prediction-testing` skills, and `kxkb/*.yaml` layout design data). **Re-derive in spirit; never
  copy FUTO or AOSP source.** Full parity with futokxkb is the goal.
- **Runtime store = authoritative, self-contained binary** (app-private). The keyboard boots and runs
  entirely from it, with **zero dependency on any external directory**. This is non-negotiable.
- **Git library = archival mirror + curation workbench** — a real git repo at a Library-page-settable real
  path (All-Files-Access, in-app **JGit**, **no SAF, no Termux**), read **only in the Library tab**, never
  on the hot path or boot. Repo unset → internal browse only.
- **Looks compose in 3 layers:** general default → reusable look artifacts (bound per geometry) → per-key
  particulars embedded in the layout JSON. Nullable/inherit at each layer.
- **Design for many layouts per language (~10+), not 2-3** — the layout registry, the space-slide switcher
  and the Library browse must all scale. Width variants are separate files grouped by family.

Full detail + milestone sequence (M1 runtime base → M2 registry/import → M3 cluster prediction → M4 Library
tab/editor/git → M5 refinements) is in **`docs/PLAN.md`**.

## Branch & remote model (same as the sister forks)

- `origin` = `git@github.com:ShiroiKuma0/shiroikuma-kxkb.git` (ssh) — our fork.
- `upstream` = `https://github.com/urikdev/Urik.git` (https, fetch-only).
- **`main`** is the mirror: exactly the upstream **release tag** we are based on (Urik tags every beta).
- **`custom`** carries all our work, rebased onto `main` on each new upstream release. **All development
  happens on `custom`.**
- **Do not rename the `com.urik.keyboard` code namespace** — only the installed `APP_ID` differs
  (`shiroikuma.kxkb`). Renaming would make every rebase a mass-conflict.

## Build and version

- **Build env (this machine):** default `java` is JDK 11 (can't run Gradle 9.x). Always:
  `export JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 ANDROID_HOME=/home/shiroikuma/android-sdk`.
- **Build:** `./gradlew buildApk` (release-signed; copies the APK to `~/tmp`, refuses to overwrite one,
  and raises `BUILD_NUMBER` and `FORK_VERSION_CODE`). Fast dev iteration: `./gradlew :app:assembleDebug`.
- **Version:** our own numbering since `1.0.0` (白い熊, 2026-12-12 — upstream looks abandoned): the name
  is `<FORK_VERSION_NAME>+NNN` (`BUILD_NUMBER`, three digits), the code the plain `FORK_VERSION_CODE`.
  All three keys live in `gradle.properties`; the counter and the code hold the NEXT build's values and
  are raised by `buildApk`. **`FORK_VERSION_NAME` is raised only when 白い熊 says so** (the counter then
  restarts at `+000`). Upstream's `versionCode`/`versionName` literals stay in `app/build.gradle.kts`
  for the rebase, overridden by the fork lines right after them. The APK is arm64-v8a only (the Whisper
  engine's native libraries).
- **Commit subjects:** plain descriptive summary, no prefix.

## Repo layout (upstream Urik)

- `app/src/main/java/com/urik/keyboard/` — Kotlin sources: `service/` (40+ single-responsibility input
  handlers + `SuggestionPipeline`, `SpellCheckManager`, `KanaKanjiConverter`, …), `dictionary/`
  (`UrikDictionary`, `UrikFormat`, `LevenshteinAutomaton`), `ui/keyboard/components/` (View-based renderer,
  flick/swipe gesture stack), `data/`, `model/`, `theme/`, `settings/`, `di/` (Hilt), `utils/`.
- `app/src/main/assets/` — `layouts/*.json` (incl. cs/en/ru/ja), `dictionaries/*.urik` (+ `ja_readings.txt`),
  `punctuation/`, `emoji/`, `characters/`.
- `app/src/test/` — the unit tests (Robolectric/Mockito): `./gradlew :app:test`.
- Stack: Kotlin, Hilt, Room + SQLCipher, DataStore, **View-based** UI (not Compose), no NDK of our own. minSdk 26,
  targetSdk 36, JDK 21.
- Upstream gitignores its `.urik` dict build tooling (`buildSrc/`, `raw_dicts`) — see `docs/PLAN.md`
  (cross-cutting) for our own dict-build plan.
