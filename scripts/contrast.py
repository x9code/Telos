"""Check opaque widget colors against a WCAG 4.5:1 text threshold."""
import re
from pathlib import Path

source = (Path(__file__).resolve().parents[1] /
          "app/src/main/java/site/hellodeepak/telos/feature/widget/Wisdom.kt")
palettes = re.findall(
    r'"(\w+)" to listOf\("([\dA-F]{6})", "([\dA-F]{6})", "([\dA-F]{6})"\)',
    source.read_text(encoding="utf8"),
)


def linear(channel):
    value = int(channel, 16) / 255
    return value / 12.92 if value <= 0.04045 else ((value + 0.055) / 1.055) ** 2.4


def luminance(color):
    return sum(linear(color[i:i + 2]) * w for i, w in zip((0, 2, 4), (0.2126, 0.7152, 0.0722)))


def ratio(a, b):
    low, high = sorted([luminance(a), luminance(b)])
    return (high + 0.05) / (low + 0.05)


assert len(palettes) == 7
for name, bg, fg, by in palettes + [
    ("Ivory selection", "F7E5DA", "A9462A", "62625B"),
    ("Dark selection", "503A32", "F59B7A", "F0EFEA"),
    ("OLED", "000000", "F0EFEA", "C2C0B6"),
]:
    minimum = min(ratio(bg, fg), ratio(bg, by))
    print(name, round(minimum, 2))
    assert minimum >= 4.5, name

