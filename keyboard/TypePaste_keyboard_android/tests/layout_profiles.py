"""Geometry smoke test for the adaptive keyboard, matching TypePasteIME.kt sizing rules."""
profiles = [
    ("compact portrait", 320, 640, False),
    ("standard portrait", 360, 800, False),
    ("large portrait", 412, 915, False),
    ("compact landscape", 640, 320, True),
    ("standard landscape", 800, 360, True),
    ("wide landscape", 915, 412, True),
]
for name, width, height, landscape in profiles:
    row = max(22, min(30, int(height * .11))) if landscape else max(34, min(44, int(height * .055)))
    toolbar = min(28, row + 1) if landscape else min(46, row + 2)
    candidate = 20 if landscape else 25
    total = 4 * row + toolbar + candidate + 8 + (0 if landscape else 12)
    horizontal_gap = 1 if landscape else 2
    row_margins = 2 * horizontal_gap * 12
    normal_cell = (width - 8 - 8 - row_margins) / 12
    onehand_cell = (width - int(width * .10) - 8 - row_margins) / 12
    assert normal_cell >= 18, (name, "normal key width", normal_cell)
    assert onehand_cell >= 18, (name, "one-handed key width", onehand_cell)
    assert total < height * .8, (name, "keyboard height", total, height)
    print(f"PASS {name}: row={row}dp, total≈{total}dp, Arabic key width≈{normal_cell:.1f}dp, one-hand≈{onehand_cell:.1f}dp")
