"""Every Arabic letter must be reachable: either a visible key or a long-press alternative."""
import re
from pathlib import Path

base = Path(__file__).resolve().parents[1]
src = (base / 'app/src/main/java/com/example/typepaste/TypePasteIME.kt').read_text(encoding='utf-8')
rows = re.findall(r'listOf\((.*?)\)\n', src)
visible = set()
for chunk in re.findall(r'"ضصثقفغعهخحجد"|"شسيبلاتنمكط"|listOf\("ئ".*?\)', src):
    if chunk.startswith('"'):
        visible.update(chunk.strip('"'))
    else:
        visible.update(re.findall(r'"([^"]+)"', chunk))
alts = set(re.findall(r'"[^"]+"\s+to\s+listOf\([^)]*\)', src))
alt_letters = set()
for m in re.findall(r'listOf\(([^)]*)\)', src):
    for lit in re.findall(r'"([^"]*)"', m):
        if len(lit) == 1: alt_letters.add(lit)
for m in re.findall(r'"(.)" to listOf', src):
    alt_letters.add(m)
covered = visible | alt_letters
required = set("ابتثجحخدذرزسشصضطظعغفقكلمنهوي") | set("ءةىؤئ")
missing = required - covered
print("visible keys:", ''.join(sorted(visible)))
assert not missing, ("MISSING LETTERS:", missing)
print("PASS: all 28 Arabic letters + ء ة ى ؤ ئ reachable (visible or long-press)")
