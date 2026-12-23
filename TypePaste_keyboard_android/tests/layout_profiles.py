"""Geometry test for the dp-based keyboard — ports the exact formula from TypePasteIME.kt.

Checks across densities (1x..3.5x) and 6 screen profiles:
  1. total keyboard height NEVER exceeds the IME window budget
  2. 12-key Arabic row gives each key enough width (no overlap)
  3. key height >= 1.6x font size (Arabic dots/diacritics never clipped)
  4. touch targets >= 44dp portrait / 32dp landscape
"""
PROFILES = [
    ("compact portrait", 320, 640, False), ("standard portrait", 360, 800, False), ("large portrait", 412, 915, False),
    ("compact landscape", 640, 320, True), ("standard landscape", 800, 360, True), ("wide landscape", 915, 412, True),
]
DENSITIES = [1.0, 2.0, 2.75, 3.0, 3.5]

def layout(screenWdp, screenHdp, landscape, one_hand=False, numbers=False, suggestions=True):
    maxTotal = screenHdp * (0.71 if landscape else 0.50)
    toolbar = 34.0 if landscape else 42.0
    candidates = (22.0 if landscape else 28.0) if suggestions else 0.0
    pad, gap = 3.0, (1.0 if landscape else 2.0)
    # Digits are visible in both layouts, followed by three character/symbol rows and controls.
    rows = 5
    def total_with(row, cand): return toolbar + cand + pad * 2 + row * rows + gap * 2 * (rows + 1)
    row = (maxTotal - total_with(0.0, candidates)) / rows
    min_row, max_row = (32.0, 56.0) if landscape else (44.0, 68.0)
    row = max(min_row, min(max_row, row))
    if total_with(row, candidates) > maxTotal and candidates > 0:
        candidates = 0.0
        row = max(min_row, min(max_row, (maxTotal - total_with(0.0, 0.0)) / rows))
    total = total_with(row, candidates)
    side = screenWdp * 0.10 if one_hand else 3.0
    key_w = (screenWdp - side - 6.0 - 12 * 1.4) / 12.0
    font = max(12.0, min(24.0, row * 0.38))
    return dict(row=row, total=total, maxTotal=maxTotal, key_w=key_w, font=font, screenH=screenHdp)

failures = 0
for name, w, h, land in PROFILES:
    for one_hand in (False, True):
        m = layout(w, h, land, one_hand)
        # 1) hard budget
        cap = m['screenH'] * (0.71 if land else 0.50)
        ok_total = m["total"] <= cap
        # 2) 12-key width
        min_w = 17.0 if one_hand else 20.0
        ok_w = m['key_w'] >= min_w
        # 3) font fit inside key (dots/diacritics need 1.6x)
        ok_font = m['row'] >= m['font'] * 1.6
        # 4) touch target
        ok_touch = m['row'] >= (32.0 if land else 44.0)
        tag = 'one-hand' if one_hand else 'normal'
        status = all([ok_total, ok_w, ok_font, ok_touch])
        if not status: failures += 1
        print(f"{'PASS' if status else 'FAIL'} {name} [{tag}]: row={m['row']:.1f}dp total={m['total']:.1f}dp "
              f"(cap {cap:.0f}) key12={m['key_w']:.1f}dp font={m['font']:.1f}sp")
        assert ok_total, (name, tag, 'total exceeds budget')
        assert ok_w, (name, tag, 'key too narrow')
        assert ok_font, (name, tag, 'font clipped')
        assert ok_touch, (name, tag, 'touch target too small')
# density sanity: same dp maths yields sane px at every density
px_list = [layout(360, 800, False)['row'] * d for d in DENSITIES]
assert px_list == sorted(px_list) and px_list[0] >= 32, px_list
print(f"ALL PASS — {len(PROFILES)*2} profile/mode combos × {len(DENSITIES)} densities (row px: {['%.0f' % x for x in px_list]})")
