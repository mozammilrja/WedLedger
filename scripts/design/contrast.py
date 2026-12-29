#!/usr/bin/env python3
"""Contrast of the text colours on the surfaces they are used on, in both themes. WCAG AA asks for 4.5 : 1. Usage: python3 -I contrast.py <Theme.kt>"""
import re, sys
s = open(sys.argv[1]).read(); names = re.search(r"data class WlColors\((.*?)\n\)", s, re.S).group(1); names = re.findall(r"val (\w+): Color,", names); bad = 0
def lum(h):
    v = [int(h[i:i + 2], 16) / 255 for i in (0, 2, 4)]; v = [x / 12.92 if x <= .03928 else ((x + .055) / 1.055) ** 2.4 for x in v]; return .2126 * v[0] + .7152 * v[1] + .0722 * v[2]
def ratio(a, b): a, b = sorted((lum(a), lum(b)), reverse=True); return (a + .05) / (b + .05)
for theme in ("Light", "Dark"):
    body = re.search(r"private val %s =\s*WlColors\((.*?)\n    \)" % theme, s, re.S).group(1); c = dict(zip(names, [m or "FFFFFF" for m in re.findall(r"Color(?:\(0xFF([0-9A-F]{6})\)|\.White)", body)])); assert len(c) == len(names), (len(c), len(names))
    for ink, boxes in {"text": ("surface", "card", "low", "tone"), "soft": ("surface", "card", "low", "tone"), "good": ("surface", "card", "low"), "warn": ("surface", "card", "low"), "bad": ("surface", "card", "low"), "info": ("surface", "card", "low"), "primary": ("surface", "card"), "onPrimary": ("primary",), "onInverse": ("inverse",), "onGoodBox": ("goodBox",), "onWarnBox": ("warnBox",), "onBadBox": ("badBox",), "onInfoBox": ("infoBox",)}.items():
        for b in boxes:
            r = ratio(c[ink], c[b]); bad += r < 4.5
            if r < 4.5: print("TOO LOW %s: %s on %s %.2f" % (theme, ink, b, r))
print("contrast:", "all pairs at least 4.5 : 1" if not bad else "%d too low" % bad); sys.exit(bad > 0)
