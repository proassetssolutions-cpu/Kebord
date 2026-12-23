"""Regression checks for Arabic/English letters, digits, and the three paste actions."""
from pathlib import Path
import re

base = Path(__file__).resolve().parents[1]
src = (base / "app/src/main/java/com/example/typepaste/TypePasteIME.kt").read_text(encoding="utf-8")
manifest = (base / "app/src/main/AndroidManifest.xml").read_text(encoding="utf-8")

required_arabic = set("ابتثجحخدذرزسشصضطظعغفقكلمنهوي") | set("ءةىؤئ")
visible = set()
for literal in re.findall(r'"([ء-ي]+)"\.map \{ it\.toString\(\) \}', src):
    visible.update(literal)
for literal in re.findall(r'listOf\(("(?:[^"\\]|\\.)*"(?:,\s*"(?:[^"\\]|\\.)*")*)\)', src):
    visible.update(re.findall(r'"([^"\\]+)"', literal))
long_press = set(re.findall(r'"(.)"\s+to\s+listOf\("(.)"', src))
covered = visible | {ch for pair in long_press for ch in pair}
missing = required_arabic - covered
assert not missing, f"Arabic letters are unreachable: {''.join(sorted(missing))}"
assert '"ذ"' in src and '"د" to listOf("ذ"' in src, "ذ must be visible and available on long-press of د"

assert '"١٢٣٤٥٦٧٨٩٠"' in src, "Arabic digit row is missing"
assert '"1234567890"' in src, "Western digit row is missing"
assert "val keyRows = listOf(digitRow) + if (numbers) symbolRows else letterRows" in src, \
    "Digit row must remain visible in both letter and symbol modes"
for mode in ("FAST", "HUMAN", "SLOW"):
    assert f"insertClipboard(Mode.{mode})" in src, f"Missing {mode} paste action"
assert 'toolButton("لصق"' in src and 'toolButton("بطيء"' in src, "Visible paste controls are missing"
assert "android.permission.INTERNET" not in manifest, "Offline build must not request internet permission"
assert 'maxChars:0' in (base / "tools/KeyboardPro-License-Issuer.html").read_text(encoding="utf-8"), "New licenses must have unlimited text length"
assert 'text.length > license.maxChars' not in src, "Paste must not be capped by the signed text limit"
assert 'toolButton("نسخ"' in src and 'copyEditorText()' in src, "Top copy button is missing"
assert 'toolButton("نص"' in src and 'plainOnly = true' in src and 'normalizePlainText(it)' in src, "Plain-text paste option is missing"
assert 'source.replace("\\r\\n", "\\n")' in src and 'Normalizer.Form.NFC' not in src, "Plain paste must preserve Arabic code points"
assert 'toolButton("منسق"' in src and 'performContextMenuAction(android.R.id.paste)' in src, "Rich clipboard paste action is missing"
assert 'ClipData.newHtmlText' in (base / "app/src/main/java/com/example/typepaste/MainActivity.kt").read_text(encoding="utf-8"), "Formatted editor copy is missing"
assert 'R.id.section_editor' in (base / "app/src/main/java/com/example/typepaste/MainActivity.kt").read_text(encoding="utf-8"), "Text editor screen is missing"
assert 'onSwipe = { distance -> setLanguage(isArabic = distance > 0f) }' in src and 'commit(" ")' in src, "Spacebar swipe language-switch or ordinary space input is missing"
assert 'android.permission.VIBRATE' in manifest and 'vibrate(VibrationEffect.createOneShot(10, 32))' in src, "Direct light vibration is missing"
layout = (base / "app/src/main/res/layout/activity_main.xml").read_text(encoding="utf-8")
assert 'pref_sound' in layout and 'theme_choices' in layout and 'button_style_choices' in layout and 'background_choices' in layout, "Settings controls are missing"
assert 'KeyboardThemes.all' in src and 'button_style' in src and 'background_style' in src, "Theme and button customization is missing"
assert 'showEmojiPicker()' in src, "Emoji picker is missing"
assert 'setDuration(38)' in src and 'stateListAnimator = null' in src, "Fast press feedback is missing"
print("PASS: Arabic letters, visible ذ + long-press, digits, paste modes, unlimited text, copy, spacebar swipes, vibrator, themes/styles, emoji, offline")
