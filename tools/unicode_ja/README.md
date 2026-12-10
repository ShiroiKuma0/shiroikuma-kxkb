# Japanese character names for the XK character card

`build_names.py` writes the four tables under `app/src/main/assets/unicode/`. Run it again when a new
Unicode or CLDR version is wanted:

    mkdir src && cd src
    curl -O https://www.unicode.org/Public/UCD/latest/ucd/UnicodeData.txt
    curl -O https://www.unicode.org/Public/UCD/latest/ucd/Blocks.txt
    curl -O https://www.unicode.org/Public/UCD/latest/ucd/Unihan.zip && unzip Unihan.zip Unihan_Readings.txt
    curl -o ja.xml         https://raw.githubusercontent.com/unicode-org/cldr/main/common/annotations/ja.xml
    curl -o ja_derived.xml https://raw.githubusercontent.com/unicode-org/cldr/main/common/annotationsDerived/ja.xml
    curl -o main_ja.xml    https://raw.githubusercontent.com/unicode-org/cldr/main/common/main/ja.xml
    curl -o main_en.xml    https://raw.githubusercontent.com/unicode-org/cldr/main/common/main/en.xml
    curl -O https://www.unicode.org/Public/security/latest/confusables.txt
    cd .. && python3 build_names.py src ../../app/src/main/assets/unicode -v

The sources are data files of the Unicode Consortium (Unicode Character Database, Unihan, CLDR, the confusables of UTS #39), used under
the Unicode License v3 (https://www.unicode.org/license.txt). The built tables were last generated from
Unicode 18.0 and the CLDR `main` branch of 2026-12-10.

No complete Japanese translation of the Unicode character names exists. The script says, at its top, where
each name comes from; the hand table and the composition rules are the fork's own wording.
