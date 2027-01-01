#!/usr/bin/env bash
# List the ORDINARY words of the bundled .urik dictionaries: those that exist in lower case.
#
# The dictionaries carry no case, so "mate" (a word) and "praha" (a name) look alike in them. When 白い熊 has
# added a word with a capital only ("Mate"), the bar offers the lower-case spelling beside it just when that is
# a word of its own (白い熊, 2026-12-31) — SpellCheckManager reads the list for that. A dictionary word counts as
# ordinary when hunspell accepts it as written, in lower case, and neither <lang>.cased (shown with a capital)
# nor <lang>.removed (foreign) holds it. A language without a list (Russian: no hunspell dictionary here) offers
# the lower-case spelling only when it was added too.
#
# Prereqs: hunspell + hunspell-en-us, hunspell-cs. Run from the repo root, after clean_ and case_dictionaries.sh.
set -euo pipefail
cd "$(dirname "$0")/.."

LANGS=("en:en_US" "cs:cs_CZ")
DUMP=/tmp/urikdump
ASSETS=app/src/main/assets/dictionaries
if [ ! -f "$DUMP/en.words" ]; then
  JAVA_HOME=${JAVA_HOME:-/usr/lib/jvm/java-21-openjdk-amd64} ANDROID_HOME=${ANDROID_HOME:-$HOME/android-sdk} \
    ./gradlew :app:testDebugUnitTest --tests '*DictDumpTool' -Durik.dump=1 --console=plain < /dev/null
fi

for entry in "${LANGS[@]}"; do
  lang="${entry%%:*}"; dic="${entry##*:}"
  cut -f1 "$DUMP/$lang.words" | hunspell -d "$dic" -i utf-8 -G | sort -u > "$DUMP/$lang.accepted"
  python3 - "$DUMP/$lang.accepted" "$ASSETS/$lang" <<'PY'
import os, sys
accepted, base = sys.argv[1:3]
def words(path):
    return {l.strip().lower() for l in open(path, encoding='utf-8') if l.strip()} if os.path.exists(path) else set()
out = sorted(w for w in words(accepted) - words(base + '.cased') - words(base + '.removed') if len(w) > 1)
with open(base + '.common', 'w', encoding='utf-8') as f:
    f.writelines(w + '\n' for w in out)
print(f"{base}.common: {len(out)} words")
PY
done
