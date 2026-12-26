"""Draws every Duskbrood sprite, the font, the launcher icons and the store art. Deterministic.

Usage: python tools/make_art.py [contact_sheet_dir]
"""
import math, re, sys
from pathlib import Path
import numpy as np
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "app/src/main/assets"
RES = ROOT / "app/src/main/res"
STORE = ROOT / "store"

PAL = {k: tuple(int(v[i:i + 2], 16) for i in (0, 2, 4)) for k, v in {
    "k": "0c0918",                                                            # outline
    "1": "1c1838", "2": "322b5e", "3": "524a94", "4": "8b82d0",               # indigo
    "5": "12303c", "6": "1f5560", "7": "36868a", "8": "72c9b4",               # teal
    "a": "5c1f22", "b": "b03a20", "c": "ee7429", "d": "ffb644", "e": "fff0a8",  # ember
    "m": "574d66", "n": "978a94", "o": "d8cab0", "p": "fbf4de",               # bone
    "q": "4a1032", "r": "93203f", "s": "e03a50", "u": "ff8b88",               # crimson
    "v": "1f4f8c", "w": "3a97d6", "x": "82e0f7", "y": "e6fcff",               # moon-cyan
    "f": "234a34", "g": "44853f", "h": "93d24e", "i": "e2f894",               # poison
    "A": "3d1d56", "B": "7a3594", "C": "c46cd6",                              # hex purple
    "D": "38232c", "E": "684036", "F": "a06a45",                              # leather
}.items()}

SPR = {m[0]: (int(m[1]), int(m[2]), int(m[3] or 1)) for m in re.findall(
    r"\b([A-Z]+_?[A-Z]*)\((\d+), (\d+)(?:, (\d+))?\)",
    (ROOT / "sim/src/main/kotlin/com/duskbrood/sim/Defs.kt").read_text(encoding="utf-8")
    .split("enum class Spr")[1].split(";")[0])}


def nb(m, dx, dy):
    """Mask shifted by dx, dy with empty fill."""
    r = np.zeros_like(m)
    h, w = m.shape
    r[max(dy, 0):h + min(dy, 0), max(dx, 0):w + min(dx, 0)] = \
        m[max(-dy, 0):h + min(-dy, 0), max(-dx, 0):w + min(-dx, 0)]
    return r


class Cv:
    def __init__(self, w, h):
        self.w, self.h = w, h
        self.a = np.zeros((h, w, 4), np.uint8)

    def mask(self, fn):
        im = Image.new("1", (self.w, self.h))
        fn(ImageDraw.Draw(im))
        return np.array(im, bool)

    def fill(self, m, ramp, alpha=255):
        """ramp: one colour (flat) or dark+mid+light, lit from the top-left."""
        def put(mm, c):
            self.a[mm] = (*PAL[c], alpha)
        if len(ramp) == 1:
            return put(m, ramp)
        lit = m & ~(nb(m, 1, 0) & nb(m, 0, 1))
        dark = m & ~(nb(m, -1, 0) & nb(m, 0, -1)) & ~lit
        put(m, ramp[1]); put(dark, ramp[0]); put(lit, ramp[2])

    def poly(self, pts, ramp, **k): self.fill(self.mask(lambda d: d.polygon(pts, 1, 1)), ramp, **k)
    def ell(self, x0, y0, x1, y1, ramp, **k): self.fill(self.mask(lambda d: d.ellipse((x0, y0, x1, y1), 1, 1)), ramp, **k)
    def rect(self, x0, y0, x1, y1, ramp, **k): self.fill(self.mask(lambda d: d.rectangle((x0, y0, x1, y1), 1)), ramp, **k)
    def line(self, pts, ramp, width=1, **k): self.fill(self.mask(lambda d: d.line(pts, 1, width)), ramp, **k)

    def px(self, c, *pts):
        for x, y in pts:
            if 0 <= x < self.w and 0 <= y < self.h:
                self.a[y, x] = (*PAL[c], 255)

    def grid(self, rows, x=0, y=0):
        for j, r in enumerate(rows.split()):
            assert len(r) + x <= self.w, (r, len(r), self.w)
            for i, c in enumerate(r):
                if c != ".":
                    self.px(c, (x + i, y + j))

    def outline(self, c="k"):
        m = self.a[..., 3] > 0
        o = (nb(m, 1, 0) | nb(m, -1, 0) | nb(m, 0, 1) | nb(m, 0, -1)) & ~m
        self.a[o] = (*PAL[c], 255)


ART = {}


def art(name, outline=True):
    def deco(fn):
        ART[name] = (fn, outline)
        return fn
    return deco


# ---------------------------------------------------------------- heroes
WARDEN = """
......777.......
.....78877......
....7887777.....
....7876oo7.....
....776pkpk.....
....776oooo.....
.....666nn......
....7bccb6......
...778bb666.FF..
..77877666oo.F..
..7877666677.F..
..787766667.cdc.
..7776FFEE7.ded.
..7766F6666.cdc.
..766566656.....
...65665665....."""
REAPER = """
......333.......
....344333......
...34433333.....
...3432oppp.....
...343oppppp....
...332pkkpkk....
...332pskpsk....
....322pppo.....
...333rnono.....
..3443rssr33....
..34332rr2333...
..3433222233oo..
..343322223.....
..33322rr233....
...32221222.....
...3212212......"""
WITCH = """
....BB..........
...BCCB.........
....BCCB........
.....BCBB.......
....BCCBBB......
....ddcddc......
.BBCCCCBBBBBB...
..AAAAAAAAAAA...
...bbooookok....
..bccoooooo.....
..bcbBnoon......
..bbBCBBBB..o...
...BCBBABBoihi..
...BCBAABB.hhh..
..BCBBABBBB.g...
..BBBABBABA....."""
STORM = """
...x..x.........
...xx.xyx.x.....
..xxyxyyxxx.....
...xyyyxxxx.....
.xxyyxoooo......
..wxxookok......
..wwxooooo......
...wwvnoo..y....
...opppwp.yx....
..oppppwpo.y....
..oppopwpooox...
..opoopwpo.x....
...nooowoo......
...opddddo......
..oppoowooo.....
..opooowono....."""


def hero(name, rows, boot, bend=2):
    @art(name)
    def draw(c, f):
        lift = f % 2
        # (x, bottom y) of back and front boot for each walk frame
        for x, y in [[(5, 18), (9, 18)], [(3, 17), (10, 18)], [(5, 18), (9, 18)], [(6, 18), (8, 17)]][f]:
            c.rect(x, y - bend, x + 1, y, boot[0])
            c.rect(x, y, x + 2, y, boot[1])
        c.grid(rows, 0, 1 - lift + (0 if lift else 0))


hero("HERO_WARDEN", WARDEN, "EF")
hero("HERO_REAPER", REAPER, "mn")
hero("HERO_WITCH", WITCH, "DE")
hero("HERO_STORM", STORM, "vw")


def drawn(name, boot, body):
    """A hero built from shapes; body(c, y) draws everything above the boots, y shifted by the walk bob."""
    @art(name)
    def draw(c, f):
        for x, y in [[(5, 18), (9, 18)], [(3, 17), (10, 18)], [(5, 18), (9, 18)], [(6, 18), (8, 17)]][f]:
            c.rect(x, y - 2, x + 1, y, boot[0]); c.rect(x, y, x + 2, y, boot[1])
        body(c, 1 - f % 2)


def frostborn(c, y):
    c.poly([(5, y + 8), (10, y + 8), (12, y + 15), (2, y + 15)], "vwx"); c.line([(7, y + 10), (7, y + 15)], "y")
    c.poly([(3, y + 3), (5, y + 1), (9, y + 1), (11, y + 3), (10, y + 8), (4, y + 9), (2, y + 12)], "xyp")
    c.rect(7, y + 4, 11, y + 7, "o"); c.px("v", (8, y + 5), (10, y + 5)); c.px("n", (9, y + 7))
    c.px("x", (4, y), (7, y - 0), (10, y)); c.px("w", (5, y + 1), (7, y + 1), (9, y + 1))
    c.rect(3, y + 8, 11, y + 9, "nop")
    c.line([(14, y + 5), (14, y + 16)], "v"); c.poly([(14, y + 0), (15, y + 2), (14, y + 4), (13, y + 2)], "y"); c.px("o", (13, y + 11), (12, y + 11))


def gravecaller(c, y):
    c.poly([(5, y + 8), (10, y + 8), (12, y + 15), (2, y + 15)], "ABB"); c.line([(8, y + 9), (8, y + 15)], "C")
    c.poly([(3, y + 9), (3, y + 4), (6, y + 0), (9, y + 0), (12, y + 4), (12, y + 9)], "ABC")
    c.rect(6, y + 4, 11, y + 8, "p"); c.rect(7, y + 5, 7, y + 6, "k"); c.rect(10, y + 5, 10, y + 6, "k"); c.px("k", (7, y + 8), (9, y + 8), (11, y + 8)); c.px("h", (7, y + 5), (10, y + 5))
    c.line([(11, y + 11), (13, y + 11)], "o"); c.ell(12, y + 7, 15, y + 10, "ghi"); c.px("p", (13, y + 8)); c.px("h", (14, y + 5))


def stargazer(c, y):
    c.poly([(5, y + 8), (10, y + 8), (13, y + 15), (3, y + 15)], "122"); c.px("e", (5, y + 12), (8, y + 14), (10, y + 11), (6, y + 10))
    c.rect(6, y + 4, 11, y + 7, "o"); c.px("k", (8, y + 5), (10, y + 5))
    c.poly([(6, y + 7), (11, y + 7), (10, y + 11), (8, y + 12)], "nop")
    c.poly([(2, y + 4), (13, y + 4), (9, y + 2), (6, y - 1), (5, y + 2)], "234"); c.line([(3, y + 4), (12, y + 4)], "d"); c.px("e", (7, y + 2))
    c.px("o", (12, y + 11)); c.px("e", (14, y + 7), (13, y + 8), (14, y + 8), (15, y + 8), (14, y + 9)); c.px("d", (14, y + 6), (12, y + 8), (14, y + 10)); c.px("p", (14, y + 8))


def bonewright(c, y):
    c.poly([(4, y + 8), (11, y + 8), (12, y + 15), (3, y + 15)], "DEF")
    for k in (10, 12): c.line([(5, y + k), (10, y + k)], "p")
    c.line([(8, y + 9), (8, y + 13)], "o"); c.rect(4, y + 14, 11, y + 14, "b")
    c.ell(3, y + 1, 12, y + 8, "nop"); c.rect(7, y + 4, 8, y + 5, "k"); c.rect(10, y + 4, 11, y + 5, "k"); c.px("c", (8, y + 5), (11, y + 5)); c.px("m", (7, y + 7), (9, y + 7), (11, y + 7))
    c.line([(3, y + 3), (1, y + 1), (1, y - 0)], "n"); c.line([(12, y + 3), (14, y + 1), (14, y + 0)], "n")
    c.line([(13, y + 9), (13, y + 16)], "F"); c.rect(12, y + 7, 15, y + 9, "nop")


drawn("HERO_FROST", "vw", frostborn)
drawn("HERO_SOUL", "12", gravecaller)
drawn("HERO_STAR", "DE", stargazer)
drawn("HERO_BONE", "DE", bonewright)


def robe(c, y, ramp, x0=2, x1=12): c.poly([(5, y + 8), (10, y + 8), (x1, y + 15), (x0, y + 15)], ramp)
def face(c, y, skin="o", eye="k"): c.rect(6, y + 4, 11, y + 7, skin); c.px(eye, (8, y + 5), (10, y + 5))


def hunter(c, y):
    robe(c, y, "DEF", 3, 11); c.rect(4, y + 8, 10, y + 9, "fgh"); c.line([(5, y + 9), (10, y + 14)], "D"); c.px("d", (8, y + 12))
    face(c, y); c.px("E", (7, y + 7), (9, y + 7), (11, y + 7), (8, y + 7))
    c.poly([(3, y + 7), (3, y + 3), (6, y + 0), (11, y + 1), (12, y + 3), (6, y + 4), (5, y + 8)], "fgh"); c.line([(5, y + 1), (2, y - 1)], "s")
    c.line([(14, y + 3), (14, y + 16)], "F"); c.poly([(14, y - 1), (15, y + 2), (14, y + 4), (13, y + 2)], "nop"); c.px("o", (12, y + 11), (13, y + 11))


def moonblade(c, y):
    robe(c, y, "123", 3, 12); c.line([(6, y + 9), (10, y + 13)], "x"); c.rect(4, y + 12, 11, y + 12, "4")
    c.poly([(3, y + 13), (2, y + 4), (5, y + 0), (10, y + 0), (12, y + 4), (6, y + 4), (5, y + 11)], "4yp"); face(c, y)
    c.px("x", (9, y + 2), (8, y + 1), (8, y + 3))
    c.ell(10, y + 7, 15, y + 14, "wxy"); c.ell(9, y + 8, 13, y + 12, "2"); c.px("o", (11, y + 11), (12, y + 11))


def ravenlord(c, y):
    c.poly([(4, y + 7), (10, y + 7), (13, y + 15), (0, y + 15)], "123"); c.px("k", (2, y + 14), (5, y + 14), (8, y + 14), (11, y + 14))
    c.poly([(2, y + 9), (4, y + 6), (11, y + 6), (12, y + 9)], "234")
    c.ell(3, y + 0, 11, y + 8, "123"); c.poly([(10, y + 3), (15, y + 6), (10, y + 6)], "cde"); c.rect(8, y + 3, 9, y + 4, "e"); c.px("k", (9, y + 4))
    c.line([(3, y + 2), (1, y - 0)], "3"); c.line([(4, y + 1), (3, y - 1)], "4"); c.px("d", (7, y + 10)); c.px("o", (12, y + 11), (13, y + 11))


def briarheart(c, y):
    robe(c, y, "fgh"); c.line([(4, y + 14), (10, y + 9)], "D"); c.px("s", (6, y + 12), (9, y + 14)); c.px("u", (6, y + 11))
    c.poly([(3, y + 9), (3, y + 3), (6, y + 1), (10, y + 1), (12, y + 4), (6, y + 4), (5, y + 9)], "abc"); face(c, y)
    for x in (4, 7, 10): c.px("h", (x, y + 1)); c.px("i", (x, y - 0))
    c.px("s", (5, y + 2), (6, y + 2), (5, y + 3)); c.px("u", (5, y + 2))
    c.line([(12, y + 11), (14, y + 9), (13, y + 6), (15, y + 4)], "g"); c.px("h", (12, y + 7), (15, y + 8), (13, y + 4)); c.px("o", (11, y + 11))


def sunpriest(c, y):
    robe(c, y, "opp"); c.line([(8, y + 9), (8, y + 15)], "d"); c.line([(3, y + 15), (11, y + 15)], "c"); c.px("c", (7, y + 11), (9, y + 11))
    c.ell(2, y - 1, 12, y + 8, "d"); c.ell(3, y + 0, 11, y + 7, "e"); face(c, y, "F")
    c.poly([(5, y + 4), (6, y + 0), (8, y + 1), (9, y - 1), (10, y + 1), (12, y + 0), (12, y + 3)], "cde"); c.px("s", (9, y + 2))
    c.line([(14, y + 7), (14, y + 16)], "c"); c.ell(12, y + 3, 15, y + 6, "cde"); c.px("e", (14, y + 1)); c.px("F", (12, y + 11), (13, y + 11))


def cutpurse(c, y):
    robe(c, y, "567", 3, 11); c.rect(4, y + 12, 10, y + 12, "F"); c.ell(3, y + 12, 6, y + 15, "EFd")
    c.poly([(3, y + 9), (2, y + 4), (5, y + 0), (9, y + 0), (12, y + 4), (12, y + 8)], "567"); c.rect(6, y + 4, 11, y + 5, "o"); c.px("k", (8, y + 5), (10, y + 5))
    c.rect(6, y + 6, 11, y + 8, "rss"); c.px("s", (4, y + 8), (3, y + 9), (2, y + 9))
    c.line([(12, y + 11), (15, y + 8)], "p"); c.px("o", (11, y + 11)); c.px("d", (13, y + 13), (14, y + 15)); c.px("e", (14, y + 14))


def monk(c, y):
    robe(c, y, "bcd"); c.line([(5, y + 8), (10, y + 13)], "a"); c.rect(4, y + 12, 11, y + 12, "a")
    c.ell(4, y + 0, 11, y + 8, "Foo"); c.px("k", (8, y + 4), (10, y + 4)); c.px("d", (9, y + 2)); c.rect(4, y + 3, 5, y + 5, "F")
    for p in ((4, 9), (6, 10), (8, 10), (10, 9)): c.px("E", (p[0], y + p[1]))
    c.ell(11, y + 8, 15, y + 12, "e", alpha=170); c.rect(12, y + 9, 13, y + 11, "o"); c.px("p", (13, y + 9))


def tidecaller(c, y):
    robe(c, y, "678"); c.px("y", (3, y + 14), (5, y + 13), (7, y + 14), (9, y + 13), (11, y + 14))
    c.poly([(3, y + 12), (2, y + 4), (5, y + 0), (10, y + 0), (12, y + 4), (6, y + 4), (6, y + 10)], "vwx"); face(c, y, "8", "1")
    c.px("u", (5, y + 1), (7, y - 0), (9, y + 1)); c.px("s", (7, y + 1)); c.px("p", (5, y + 9), (7, y + 9), (9, y + 9))
    c.line([(14, y + 3), (14, y + 16)], "d"); c.line([(12, y + 1), (12, y + 4)], "d"); c.line([(15, y + 1), (15, y + 4)], "d"); c.line([(12, y + 4), (15, y + 4)], "d"); c.px("e", (14, y + 0), (14, y + 1)); c.px("8", (13, y + 11), (12, y + 11))


def plaguedoctor(c, y):
    robe(c, y, "Dmm"); c.line([(8, y + 9), (8, y + 14)], "D"); c.px("d", (7, y + 10), (7, y + 12))
    c.ell(5, y + 2, 11, y + 8, "nop"); c.poly([(10, y + 4), (15, y + 8), (14, y + 9), (9, y + 7)], "nop"); c.rect(8, y + 4, 9, y + 5, "h"); c.px("i", (8, y + 4))
    c.rect(2, y + 2, 12, y + 3, "D"); c.rect(5, y - 1, 10, y + 2, "Dmm"); c.line([(5, y + 1), (10, y + 1)], "s")
    c.rect(11, y + 11, 13, y + 14, "ghi"); c.px("F", (12, y + 10)); c.px("o", (10, y + 11))


def pyromancer(c, y):
    robe(c, y, "ars"); c.line([(3, y + 15), (12, y + 15)], "d"); c.px("c", (4, y + 13), (7, y + 13), (10, y + 13)); c.rect(4, y + 11, 10, y + 11, "d")
    face(c, y); c.poly([(3, y + 8), (2, y + 3), (4, y + 1), (4, y - 1), (7, y + 1), (9, y - 1), (10, y + 1), (12, y + 1), (11, y + 3), (6, y + 4), (5, y + 8)], "bcd"); c.px("e", (6, y + 2), (8, y + 1))
    c.poly([(12, y + 11), (12, y + 8), (14, y + 5), (15, y + 9), (15, y + 11)], "cde"); c.px("p", (14, y + 9)); c.px("o", (12, y + 12), (13, y + 12), (14, y + 12))


def fallenknight(c, y):
    c.poly([(3, y + 8), (0, y + 15), (5, y + 15)], "qrs"); c.poly([(4, y + 8), (11, y + 8), (11, y + 15), (4, y + 15)], "mno"); c.line([(8, y + 9), (8, y + 14)], "m"); c.rect(4, y + 12, 11, y + 12, "D")
    c.ell(2, y + 7, 6, y + 10, "nop"); c.ell(9, y + 7, 12, y + 10, "nop")
    c.rect(4, y + 1, 11, y + 7, "mno"); c.line([(6, y + 4), (11, y + 4)], "k"); c.px("s", (8, y + 4), (10, y + 4)); c.line([(9, y + 5), (9, y + 7)], "m")
    c.poly([(5, y + 1), (2, y - 1), (0, y + 4), (3, y + 3)], "qrs"); c.line([(14, y + 1), (14, y + 10)], "p"); c.line([(15, y + 2), (15, y + 10)], "n"); c.line([(12, y + 11), (15, y + 11)], "d"); c.line([(14, y + 12), (14, y + 13)], "F")


def duskborn(c, y):
    c.poly([(4, y + 7), (11, y + 7), (14, y + 15), (0, y + 15)], "qrs"); c.poly([(5, y + 8), (10, y + 8), (10, y + 15), (5, y + 15)], "122"); c.poly([(7, y + 8), (10, y + 8), (9, y + 11)], "p"); c.px("s", (9, y + 9))
    c.poly([(1, y + 4), (4, y + 9), (3, y + 9)], "s"); c.poly([(12, y + 9), (14, y + 4), (13, y + 9)], "s")
    face(c, y, "p", "s"); c.px("s", (9, y + 7)); c.px("n", (5, y + 5), (5, y + 6))
    c.poly([(4, y + 6), (3, y + 2), (6, y + 0), (10, y + 0), (12, y + 3), (9, y + 4), (8, y + 3), (6, y + 4), (5, y + 6)], "123")


for n, boot, fn in (("HUNT", "DE", hunter), ("MOON", "12", moonblade), ("RAVEN", "Dc", ravenlord), ("THORN", "DE", briarheart), ("SUN", "cd", sunpriest), ("THIEF", "DE", cutpurse),
                    ("MONK", "FF", monk), ("TIDE", "78", tidecaller), ("PLAGUE", "Dm", plaguedoctor), ("PYRE", "Dr", pyromancer), ("KNIGHT", "mn", fallenknight), ("VAMP", "12", duskborn)):
    drawn("HERO_" + n, boot, fn)


@art("I_SHIELD")
def _(c, f):
    c.poly([(2, 2), (13, 2), (13, 8), (8, 14), (7, 14), (2, 8)], "nop"); c.poly([(4, 4), (11, 4), (11, 8), (8, 12), (7, 12), (4, 8)], "vwx"); c.line([(7, 4), (7, 11)], "e", 2); c.line([(4, 7), (11, 7)], "e")


@art("I_SPARK")
def _(c, f):
    c.poly([(8, 0), (10, 5), (15, 8), (10, 10), (8, 15), (5, 10), (0, 8), (5, 5)], "cde"); c.ell(6, 6, 9, 9, "p"); c.px("d", (2, 2), (13, 2), (2, 13), (13, 13))


# ---------------------------------------------------------------- foes
@art("E_BAT")
def _(c, f):
    c.grid(["""
................
.B...........B..
.CB..B..B...BC..
.CCB.CBBC..BCC..
.BCCBCCCCBBCCB..
..BCCCCsCsCCB...
...B.BCCCCB.B...
.....BpCpB......
......BBB.......""", """
................
................
.....B..B.......
.....CBBC.......
..CCBCCCCBCCC...
.CCCBCCsCsBCCC..
.CBCBBCCCCBCBC..
.BB.B.pCpB.B.B..
.B....BBB....B.."""][f], 0, 1)


@art("E_GHOUL")
def _(c, f):
    c.grid("""
......hhhhh.....
....hhhggggg....
....hhgggggg....
....hgeegeeg....
....hgekgekg....
.....ggqqqqg....
...hhgqpqpq.....
..hggBCCggf.....
..hgBCBBBghhhh..
..hgfBBBBggggho.
..hg.fBBBAfff.o.
..gg.ABBBA......
..oo.ABABBA.....""", 0, 1)
    for x in ((5, 9) if f == 0 else (4, 8)):
        c.rect(x, 14, x + 1, 16, "g"); c.px("h", (x, 14)); c.px("f", (x + 2, 16))


@art("E_SKELETON")
def _(c, f):
    s = f
    c.grid("""
.....oppp.......
....oppppp......
....opkkpk......
....opksps......
.....opppo......
.....nkokn......
......no........
...ooppppoo.....
...o.nknknoo....
...o.oppo..oo...
...n.nknk.......
...oo.no........
.....oooo.......""", 0, s)
    c.line([(12, 10 + s), (12, 1 + s)], "x"); c.line([(13, 8 + s), (13, 2 + s)], "w")
    c.line([(11, 9 + s), (14, 9 + s)], "F")
    for x in ((5, 8) if f == 0 else (4, 9)):
        c.rect(x, 13, x, 16, "o"); c.px("n", (x, 15)); c.px("p", (x + 1, 16))


@art("E_WISP")
def _(c, f):
    c.grid(["""
.....x......
....xx..x...
..x.xyx.....
...xyyxx....
..xxyyyxx...
.wxyyyyyxw..
.wxykyykxw..
.wxykyykxw..
.wxxyyyyxw..
..wxykkxw...
...wwxxw....
.....ww.....""", """
......x.....
...x.xx.....
.....xyx.x..
...xxyyx....
..xxyyyxx...
.wxyyyyyxw..
.wxykyykxw..
.wxykyykxw..
.wxxyyyyxw..
..wxykkxw...
...wxxww....
....ww......"""][f], 0, 1)


@art("E_SPIDER")
def _(c, f):
    for i, leg in enumerate(([(7, 6), (2, 4), (1, 10)], [(8, 7), (6, 8), (5, 10)], [(11, 7), (12, 8), (12, 10)], [(12, 6), (15, 3), (16, 10)])):
        k = 1 if (i + f) % 2 else 0
        (ax, ay), (kx, ky), (ex, ey) = leg
        c.line([(ax, ay), (kx, ky + k), (ex + (k if ex < 9 else -k), ey - k)], "c")
    c.ell(3, 1, 9, 7, "abc"); c.px("e", (6, 3), (5, 4), (7, 4), (6, 5))
    c.ell(9, 3, 14, 8, "abc"); c.px("e", (11, 5), (13, 5)); c.px("s", (12, 4), (10, 4)); c.px("p", (12, 8), (14, 8))


@art("E_KNIGHT")
def _(c, f):
    b = f
    for x in ((6, 11) if f == 0 else (5, 12)):
        c.rect(x, 16, x + 2, 20, "234"); c.rect(x, 20, x + 3, 20, "3")
    c.poly([(5, 8 + b), (13, 8 + b), (12, 16), (5, 16)], "234")
    c.line([(9, 9 + b), (9, 15)], "2"); c.rect(5, 14, 13, 14, "F"); c.px("d", (9, 14))
    c.rect(6, 2 + b, 13, 8 + b, "344")
    c.rect(9, 4 + b, 13, 5 + b, "k"); c.px("s", (10, 4 + b), (12, 4 + b), (10, 5 + b)); c.px("u", (12, 5 + b))
    c.line([(11, 7 + b), (13, 7 + b)], "2")
    c.poly([(8, 1 + b), (3, 1 + b), (1, 5 + b), (4, 4 + b), (6, 3 + b)], "rsu")
    c.line([(17, 1 + b), (17, 11 + b)], "y"); c.line([(16, 2 + b), (16, 11 + b)], "w")
    c.line([(14, 12 + b), (18, 12 + b)], "d"); c.rect(16, 13 + b, 17, 14 + b, "F"); c.rect(13, 10 + b, 15, 12 + b, "3")
    c.poly([(1, 9 + b), (7, 9 + b), (7, 14 + b), (4, 17 + b), (1, 14 + b)], "rsd")
    c.line([(4, 11 + b), (4, 15 + b)], "o"); c.line([(3, 12 + b), (5, 12 + b)], "o")


@art("E_SHADE")
def _(c, f):
    c.poly([(5, 2), (9, 1), (12, 4), (12, 9), (13, 13), (10, 15), (4, 16), (2, 12), (4, 7)], "678")
    c.ell(6, 3, 12, 9, "k")
    c.px("y", (8, 5), (11, 5)); c.px("x", (8, 6), (11, 6))
    c.line([(8, 8), (11, 8)], "7")
    for i, x in enumerate((2, 5, 8, 11)):
        c.poly([(x, 13), (x + 2, 13), (x + (0 if (i + f) % 2 else 1), 16 + (i + f) % 2 * 2)], "7")
    c.line([(11, 11), (14, 9 + f)], "8", 2); c.px("y", (14, 8 + f), (14, 11 + f))
    c.line([(5, 9), (5, 14)], "6"); c.line([(8, 11), (8, 15)], "6")


@art("E_BRUTE")
def _(c, f):
    b = f
    for x, y in (((6, 24), (15, 24)) if f == 0 else ((5, 24), (16, 23))):
        c.rect(x, 17, x + 4, y, "EFF"); c.rect(x, y, x + 5, y, "o")
    c.ell(3, 5 + b, 20, 20 + b, "rsu")
    c.ell(9, 10 + b, 19, 20 + b, "FoF")
    c.line([(11, 14 + b), (17, 14 + b)], "F"); c.line([(11, 17 + b), (17, 17 + b)], "F")
    c.poly([(4, 18 + b), (20, 18 + b), (18, 22), (12, 21), (6, 22)], "DEF")
    c.ell(12, 2 + b, 22, 11 + b, "rsu")
    c.poly([(13, 4 + b), (10, 1 + b), (14, 2 + b)], "o"); c.poly([(20, 3 + b), (23, 1 + b), (22, 5 + b)], "p")
    c.rect(16, 5 + b, 17, 6 + b, "e"); c.rect(20, 5 + b, 21, 6 + b, "e"); c.px("k", (17, 6 + b), (21, 6 + b))
    c.line([(16, 9 + b), (21, 9 + b)], "q"); c.px("p", (16, 8 + b), (20, 8 + b), (18, 10 + b))
    c.line([(5, 9 + b), (3, 15 + b), (4, 18 + b)], "rsu", 4); c.ell(1, 16 + b, 7, 21 + b, "rsu")
    c.line([(19, 12 + b), (22, 15 + b)], "rsu", 4); c.ell(19, 14 + b, 24, 19 + b, "rsu")
    c.px("d", (6, 7 + b), (8, 9 + b), (5, 11 + b)); c.px("b", (7, 8 + b), (9, 7 + b))


# ---------------------------------------------------------------- bosses
@art("B_STAG")
def _(c, f):
    b = f
    # far legs, then near legs
    for x, k, r in ((13, 1, "2"), (24, -1, "2"), (7, -1, "234"), (28, 1, "234")):
        s = k * (2 if f else 0)
        c.line([(x + 1, 27), (x + s, 34), (x + 1 + s, 41)], r, 3)
        c.rect(x + s, 41, x + 3 + s, 42, "n" if r != "2" else "m")
    c.poly([(5, 20 + b), (12, 17 + b), (25, 18 + b), (32, 14 + b), (35, 21 + b), (31, 30 + b), (22, 28 + b), (12, 30 + b), (5, 27 + b)], "234")
    # mane, torn hide and exposed ribs
    c.poly([(23, 17 + b), (31, 11 + b), (37, 16 + b), (34, 24 + b), (31, 33 + b), (28, 27 + b), (25, 30 + b)], "123")
    for i in range(4):
        x = 12 + i * 3
        c.line([(x, 20 + b), (x + 1, 24 + b), (x, 28 + b)], "o"); c.px("p", (x, 20 + b))
        c.line([(x + 1, 20 + b), (x + 2, 24 + b), (x + 1, 27 + b)], "q")
    c.line([(10, 19 + b), (23, 19 + b)], "p")
    c.poly([(5, 20 + b), (1, 24 + b), (2, 30 + b), (5, 26 + b)], "234")
    for x, y in ((7, 23), (8, 26), (26, 21), (29, 24)):
        c.px("8", (x, y + b)); c.px("7", (x, y + 1 + b))
    # skull
    c.poly([(29, 11 + b), (35, 9 + b), (39, 13 + b), (42, 19 + b), (40, 22 + b), (36, 20 + b), (30, 17 + b)], "nop")
    c.rect(34, 13 + b, 36, 15 + b, "k"); c.px("x", (35, 14 + b), (36, 14 + b), (35, 13 + b)); c.px("y", (36, 13 + b))
    c.px("k", (40, 18 + b), (41, 19 + b)); c.line([(36, 20 + b), (39, 21 + b)], "m")
    c.px("k", (37, 21 + b), (39, 22 + b))
    # antlers
    for pts, r in (([(35, 10), (39, 7), (40, 1)], "n"), ([(38, 7), (42, 5), (42, 2)], "n"), ([(36, 9), (36, 4)], "n"),
                   ([(31, 11), (27, 7), (20, 6), (15, 1)], "o"), ([(26, 7), (27, 1)], "o"), ([(21, 6), (21, 1)], "o"),
                   ([(18, 4), (12, 5)], "o"), ([(30, 10), (31, 4)], "o")):
        pts = [(x, y + b) for x, y in pts]
        c.line(pts, r, 2); c.px("p", pts[-1])
    c.px("x", (15, 1 + b), (27, 1 + b), (40, 1 + b))


@art("B_WIDOW")
def _(c, f):
    w = f
    for i, (x0, kx, ky, ex) in enumerate(((22, 17, 4, 11), (26, 24, 1, 20), (32, 37, 2, 42), (35, 42, 6, 46))):
        d = (i + f) % 2 * 2
        c.line([(x0, 20), (kx, ky + d), (ex, 31 + d)], "2", 2); c.px("s", (kx, ky + d))
    c.ell(1, 5 + w, 24, 27 + w, "123")
    c.ell(3, 7 + w, 18, 19 + w, "2"); c.ell(5, 8 + w, 11, 12 + w, "3"); c.line([(6, 9 + w), (8, 8 + w)], "4")
    c.poly([(9, 11 + w), (17, 11 + w), (13, 17 + w)], "rsu"); c.poly([(13, 17 + w), (9, 23 + w), (17, 23 + w)], "rsu")
    c.px("s", (4, 18 + w), (6, 22 + w), (20, 13 + w), (20, 20 + w))
    c.ell(20, 14 + w, 36, 28 + w, "234")
    c.ell(30, 15 + w, 43, 28 + w, "234")
    # crown of bone spikes
    for x, y in ((30, 10), (34, 7), (38, 7), (42, 10)):
        c.poly([(x, y + w), (x + 1, 17 + w), (x - 1, 17 + w)], "o"); c.px("p", (x, y + w), (x, y + 1 + w))
    for x in (33, 38):
        c.rect(x, 19 + w, x + 3, 21 + w, "s"); c.rect(x + 1, 19 + w, x + 3, 20 + w, "e"); c.px("k", (x + 3, 20 + w))
    c.px("u", (32, 17 + w), (35, 17 + w), (39, 17 + w), (42, 18 + w), (35, 23 + w), (39, 23 + w))
    c.poly([(35, 26 + w), (38, 26 + w), (38, 33 + w)], "nop"); c.poly([(40, 26 + w), (43, 25 + w), (41, 33 + w)], "nop")
    c.px("h", (38, 34 + w), (41, 34 + w))
    for i, (x0, kx, ky, ex) in enumerate(((22, 7, 19, 3), (25, 17, 22, 14), (28, 27, 26, 25), (33, 44, 23, 45))):
        d = (i + 1 + f) % 2 * 2
        c.line([(x0, 23 + w), (kx, ky + d), (ex, 36 + d)], "234", 3)
        c.px("s", (kx, ky + d)); c.px("p", (ex, 37 + d), (ex, 36 + d))


@art("B_BROOD")
def _(c, f):
    lift = -4 if f == 0 else 5
    for s in (-1, 1):
        X = lambda x: 28 + s * x
        tip, mid = 12 + lift, 5 + lift
        c.poly([(X(6), 22), (X(14), mid + 5), (X(23), max(mid, 1)), (X(27), tip + 4), (X(26), tip + 20), (X(21), tip + 15),
                (X(18), tip + 25), (X(13), tip + 17), (X(9), 38)], "qrs")
        for ex, ey in ((26, tip + 18), (18, tip + 23), (22, tip + 14)):
            c.line([(X(15), mid + 6), (X(ex), ey)], "q")
        c.line([(X(6), 23), (X(14), mid + 5), (X(23), max(mid, 1)), (X(26), tip + 4)], "o", 2)
        c.line([(X(14), mid + 5), (X(14), max(mid, 1))], "p")
        # tendrils
        for i, (a, e) in enumerate(((4, 5), (8, 12), (11, 18))):
            k = (i + f) % 2 * 3
            c.line([(X(a), 40), (X(e - 1), 46), (X(e + 1 - k), 53 - i * 2)], "AAB", 3)
            c.px("C", (X(e + 1 - k), 53 - i * 2))
    c.ell(15, 13, 41, 47, "ABC")
    c.ell(17, 15, 36, 40, "B")
    # horns
    for s in (-1, 1):
        X = lambda x: 28 + s * x
        c.poly([(X(6), 15), (X(13), 4), (X(12), 12), (X(9), 18)], "nop")
        c.poly([(X(1), 13), (X(4), 6), (X(5), 14)], "nop")
    # great eye looking right, brood of small ones round it
    c.ell(20, 17, 36, 29, "A"); c.ell(21, 18, 35, 28, "cde"); c.ell(27, 19, 33, 27, "b"); c.rect(30, 19, 31, 27, "k")
    c.px("p", (25, 22), (26, 22), (25, 23))
    c.poly([(21, 16), (34, 16), (37, 18), (29, 21), (18, 19)], "ABB")
    for x, y in ((16, 28), (20, 32), (26, 31), (32, 31), (37, 27), (36, 34)):
        c.ell(x - 1, y - 1, x + 3, y + 3, "A"); c.rect(x, y, x + 2, y + 2, "d"); c.px("p", (x, y)); c.px("k", (x + 1, y + 1))
    c.poly([(18, 44), (21, 38), (28, 35), (35, 38), (38, 44), (33, 42), (28, 41), (23, 42)], "k")
    for x, y in ((21, 38), (24, 37), (27, 36), (30, 37), (33, 38)):
        c.poly([(x, y), (x + 2, y), (x + 1, y + 3)], "p")
    for x, y in ((22, 42), (26, 41), (30, 41), (34, 42)):
        c.px("o", (x, y), (x, y - 1), (x + 1, y))


# ---------------------------------------------------------------- attacks
@art("S_BOLT", False)
def _(c, f):
    c.poly([(0, 4), (4, 1), (7, 1), (9, 3), (9, 4), (7, 6), (4, 6)], "c")
    c.poly([(3, 4), (5, 2), (7, 2), (8, 3), (8, 4), (7, 5), (5, 5)], "d"); c.rect(5, 3, 7, 4, "e"); c.px("b", (1, 1), (1, 6), (0, 4))


@art("S_FIREBALL", False)
def _(c, f):
    c.poly([(0, 2), (4, 2), (7, 0), (11, 1), (13, 4), (13, 7), (11, 10), (7, 11), (4, 9), (0, 10), (3, 6)], "b")
    c.poly([(2, 4), (6, 3), (8, 1), (11, 2), (12, 5), (11, 9), (8, 10), (5, 8), (2, 8), (5, 6)], "c")
    c.ell(6, 3, 11, 8, "d"); c.ell(8, 4, 11, 7, "e"); c.px("p", (9, 5), (10, 5))


def crescent(cols):
    def draw(c, f):
        y, x = np.mgrid[0:c.h, 0:c.w].astype(float)
        cy, R = (c.h - 1) / 2, c.h / 2 - .5
        v = (y - cy) / R
        with np.errstate(invalid="ignore"):
            half = np.sqrt(1 - v * v)
        outer = c.w * .28 + half * (c.w * .70)
        inner = c.w * .28 + half * (c.w * .30) - 2
        t = (x - inner) / (outer - inner)          # 0 at the hollow, 1 at the cutting edge
        ok = (np.abs(v) < 1) & (t >= 0) & (x <= outer)
        for lo, col, al in cols:
            c.a[ok & (t >= lo)] = (*PAL[col], al)
        streak = ok & (t < .8) & ((y.astype(int) * 7 // 3) % 5 == 0)
        c.a[streak, 3] = (c.a[streak, 3] * .55).astype(np.uint8)
    return draw


ART["S_SCYTHE"] = (crescent([(0, "2", 70), (.3, "3", 130), (.55, "4", 200), (.76, "o", 255), (.9, "p", 255)]), False)
ART["S_REAPER"] = (crescent([(0, "q", 90), (.25, "r", 150), (.5, "s", 215), (.72, "u", 255), (.88, "p", 255)]), False)


def polar(c):
    y, x = np.mgrid[0:c.h, 0:c.w].astype(float)
    y -= (c.h - 1) / 2; x -= (c.w - 1) / 2
    return np.hypot(x, y), np.arctan2(y, x)


def disc(cols, rays, ring):
    def draw(c, f):
        r, th = polar(c)
        R = c.w / 2
        for hi, col, al in cols:
            c.a[r < R * hi] = (*PAL[col], al)
        # rune ring: broken arcs plus ray ticks
        arc = (np.abs(r - R * .80) < .8) & (np.sin(th * rays) > -.5)
        tick = (r > R * .84) & (r < R * .94) & (np.cos(th * rays) > .965)
        c.a[arc | tick] = (*PAL[ring], 190)
    return draw


ART["S_HALO"] = (disc([(1, "d", 170), (.965, "c", 95), (.9, "c", 50), (.62, "d", 62), (.34, "d", 84)], 12, "e"), False)
ART["S_SUN"] = (disc([(1, "e", 210), (.95, "s", 130), (.88, "B", 90), (.66, "r", 95), (.42, "c", 115), (.2, "d", 140)], 16, "d"), False)


def puddle(cols, seed):
    def draw(c, f):
        r, th = polar(c)
        w = 1 - .05 * (1 + np.sin(th * 5 + seed)) - .03 * (1 + np.sin(th * 9 + 2 * seed))
        for hi, col, al in cols:
            c.a[r < 24 * hi * w] = (*PAL[col], al)
        rng = np.random.default_rng(seed)
        for i in range(11):
            a, d, s = i * 2.4, 4 + 15 * math.sqrt((i + .5) / 11), int(rng.integers(1, 4))
            x, y = int(24 + d * math.cos(a)), int(24 + d * math.sin(a))
            c.ell(x - s, y - s, x + s, y + s, cols[0][1], alpha=200)
            if s > 1:
                c.ell(x - s + 1, y - s + 1, x + s - 1, y + s - 1, cols[1][1], alpha=170)
            c.px("p", (x - s // 2, y - s // 2))
    return draw


ART["S_PUDDLE"] = (puddle([(1, "h", 220), (.92, "g", 150), (.8, "g", 120), (.45, "h", 120)], 3), False)
ART["S_PLAGUE"] = (puddle([(1, "C", 230), (.92, "B", 165), (.8, "B", 135), (.45, "h", 130)], 8), False)


@art("S_RAVEN")
def _(c, f):
    c.poly([(1, 7), (4, 5), (9, 5), (9, 8), (5, 9), (1, 9)], "nop")
    c.ell(8, 3, 11, 7, "nop"); c.px("s", (10, 5)); c.px("d", (12, 5), (12, 6))
    c.poly([(4, 6), (8, 6), (5, 1), (2, 1)] if f == 0 else [(3, 6), (8, 6), (6, 10), (3, 10)], "mmn")


@art("S_PHOENIX", False)
def _(c, f):
    c.poly([(0, 8), (4, 7), (8, 6), (12, 6), (12, 10), (7, 11), (3, 13), (4, 10)], "bcd")
    c.poly([(5, 8), (11, 8), (8, 3), (3, 0), (4, 4)] if f == 0 else [(5, 8), (11, 8), (9, 13), (4, 15), (5, 11)], "bcd")
    c.poly([(7, 7), (10, 7), (8, 4)] if f == 0 else [(7, 8), (10, 8), (8, 12)], "e")
    c.ell(10, 4, 15, 9, "cde"); c.rect(12, 5, 13, 7, "e"); c.px("q", (14, 6)); c.px("p", (16, 7), (17, 7), (16, 6)); c.px("d", (10, 3), (9, 2))


@art("S_THORN", False)
def _(c, f):
    c.poly([(0, 2), (3, 0), (11, 2), (11, 3), (3, 5), (0, 3)], "g"); c.line([(1, 2), (10, 2)], "h"); c.line([(6, 2), (11, 2)], "i"); c.px("p", (11, 3), (10, 2))


@art("S_SPEAR", False)
def _(c, f):
    c.rect(0, 3, 10, 4, "g"); c.line([(0, 3), (10, 3)], "h")
    c.poly([(8, 0), (17, 3), (17, 4), (8, 7), (10, 4)], "h"); c.poly([(10, 2), (17, 3), (17, 4), (11, 5)], "i"); c.line([(12, 3), (17, 3)], "p")
    c.poly([(3, 3), (0, 0), (5, 2)], "h"); c.poly([(3, 4), (0, 7), (5, 5)], "g")


@art("S_LIGHTNING", False)
def _(c, f):
    rng = np.random.default_rng(21 + f)
    ys = [0, 11, 20, 33, 42, 55, 66, 77, 90]
    pts = [(int(7 + (3 if (i + f) % 2 else -3) + rng.integers(-1, 2)), y) for i, y in enumerate(ys)]
    pts[-1] = (8, 90)
    c.line(pts, "v", 7, alpha=90); c.line(pts, "w", 5, alpha=170)
    for i in (2, 5):
        x, y = pts[i]; s = 1 if x > 7 else -1
        c.line([(x, y), (x + 3 * s, y + 5), (x + 2 * s, y + 9)], "x")
    c.line(pts, "x", 3); c.line(pts, "y", 1); c.line([(x + 1, y) for x, y in pts], "y", 1)
    c.ell(0, 86, 15, 95, "v", alpha=140); c.ell(2, 88, 13, 94, "w", alpha=220); c.ell(4, 89, 11, 93, "x"); c.ell(6, 90, 9, 92, "y")
    for x, y in ((1, 84), (14, 85), (3, 80 + f), (12, 81 - f), (0, 88)):
        c.px("x", (x, y))


@art("S_FLASK")
def _(c, f):
    c.rect(3, 1, 4, 3, "o"); c.ell(1, 3, 6, 8, "ghi"); c.px("p", (2, 5)); c.px("F", (3, 1), (4, 1))


@art("S_MOON", False)
def _(c, f):
    c.ell(0, 0, 17, 17, "w"); c.ell(1, 1, 16, 16, "xyy"); c.ell(5, 2, 16, 13, "w"); c.ell(6, 3, 15, 12, "v", alpha=150)
    c.px("w", (3, 10), (5, 13), (9, 15)); c.line([(9, 7), (11, 9)], "y"); c.line([(11, 7), (9, 9)], "y")


@art("S_ECLIPSE", False)
def _(c, f):
    r, th = polar(c)
    c.a[r < 11.5 + 2.4 * np.cos(th * 8)] = (*PAL["b"], 230)
    c.a[r < 10.6 + 1.6 * np.cos(th * 8)] = (*PAL["c"], 255)
    c.a[r < 10.6] = (*PAL["d"], 255); c.a[r < 9.6] = (*PAL["e"], 255)
    c.ell(6, 6, 22, 22, "k"); c.ell(6, 6, 20, 20, "1"); c.ell(8, 8, 22, 22, "k")
    c.px("p", (5, 9), (6, 7), (7, 6), (9, 5)); c.px("s", (12, 13), (16, 13), (12, 14), (16, 14))


@art("S_NOVA", False)
def _(c, f):
    r, th = polar(c)
    edge = 46 - 3 * (np.abs(np.sin(th * 14)) > .6)
    for lo, col, al in ((0, "w", 40), (26, "w", 90), (36, "x", 150), (42, "y", 235)):
        c.a[(r < edge) & (r >= lo)] = (*PAL[col], al)
    c.a[(r < 44) & (r > 12) & (np.abs(np.sin(th * 4)) < 1.1 / np.maximum(r, 1) * 4)] = (*PAL["y"], 170)


@art("S_SOUL", False)
def _(c, f):
    c.poly([(0, 5 + f), (3, 3), (6, 2), (6, 9), (3, 9), (0, 8 - f), (2, 6)], "g", alpha=200); c.ell(3, 1, 11, 9, "ghi"); c.ell(5, 2, 11, 8, "ipp")
    c.rect(6, 4, 7, 5, "k"); c.rect(9, 4, 10, 5, "k"); c.px("k", (8, 7))


@art("S_METEOR", False)
def _(c, f):
    c.poly([(1, 15), (6, 8), (15, 0), (17, 2), (13, 12), (9, 20)], "b", alpha=220); c.poly([(3, 15), (8, 8), (15, 2), (11, 13), (8, 18)], "c"); c.poly([(5, 14), (12, 5), (9, 15)], "d")
    c.ell(0, 11, 10, 21, "abc"); c.ell(2, 14, 7, 19, "de" + "e"); c.px("p", (3, 16), (4, 15))


@art("S_BLAST", False)
def _(c, f):
    r, th = polar(c)
    for R, col, al in ((23, "b", 170), (20, "c", 220), (15, "d", 245), (10, "e", 255), (5, "p", 255)):
        c.a[r < R - 2.5 * (np.sin(th * 9 + R) > .2)] = (*PAL[col], al)


@art("S_TOTEM")
def _(c, f):
    c.rect(5, 9, 8, 20, "DEF"); c.rect(3, 19, 10, 20, "mno"); c.line([(3, 12), (10, 12)], "o"); c.px("p", (3, 11), (10, 13), (3, 13), (10, 11))
    c.ell(2, 2, 11, 9, "nop"); c.rect(4, 5, 5, 6, "k"); c.rect(8, 5, 9, 6, "k"); c.px("c", (4, 6), (9, 6)); c.px("m", (5, 9), (7, 9), (9, 9))
    c.px("n", (1, 1), (2, 2), (12, 1), (11, 2)); c.rect(5, 15, 8, 16, "b")


@art("S_BONE", False)
def _(c, f):
    c.rect(2, 2, 9, 3, "p"); c.line([(2, 3), (9, 3)], "o"); c.rect(0, 1, 2, 2, "p"); c.rect(0, 3, 2, 4, "o"); c.rect(9, 1, 11, 2, "p"); c.rect(9, 3, 11, 4, "o")


@art("S_ENEMY", False)
def _(c, f):
    c.ell(0, 0, 7, 7, "r"); c.ell(1, 1, 6, 6, "s"); c.ell(2, 2, 5, 5, "u"); c.rect(3, 3, 4, 4, "p")


# ---------------------------------------------------------------- pickups
def gem(ramp):
    def draw(c, f):
        w, h = c.w - 1, c.h - 1
        m = w // 2
        c.poly([(m, 1), (w - m, 1), (w - 1, h // 2), (w - m, h - 1), (m, h - 1), (1, h // 2)], ramp[:3])
        c.line([(m, 2), (m, h - 2)], ramp[2]); c.px(ramp[3], (m, 2), (m - 1, 3), (m, 3))
    return draw


ART["GEM_BLUE"] = (gem("vwxy"), True)
ART["GEM_GREEN"] = (gem("ghip"), True)
ART["GEM_RED"] = (gem("rsup"), True)


@art("COIN")
def _(c, f):
    if f % 2:
        c.ell(2, 1, 5, 6, "cde"); c.line([(3 if f == 1 else 4, 3), (3 if f == 1 else 4, 4)], "c")
    elif f == 2:
        c.rect(3, 1, 4, 6, "d"); c.line([(3, 1), (3, 6)], "e")
    else:
        c.ell(1, 1, 6, 6, "cde"); c.rect(3, 3, 4, 4, "c"); c.px("p", (2, 2))


@art("MEAT")
def _(c, f):
    c.line([(7, 6), (10, 8)], "p", 2); c.px("o", (10, 7), (9, 8), (10, 8))
    c.ell(1, 1, 8, 7, "rsu"); c.line([(3, 3), (5, 2)], "u"); c.px("p", (3, 3)); c.px("r", (5, 5), (6, 4))


def magnet(c, x, y):
    c.grid("""
.ssuuss.
sssssssr
ssr..ssr
ss....sr
ss....sr
pp....pn
oo....on""", x, y)


@art("MAGNET")
def _(c, f):
    magnet(c, 2, 2); c.px("x", (5, 8), (6, 6), (5, 10))


@art("BOMB")
def _(c, f):
    c.ell(1, 4, 9, 11, "234"); c.rect(5, 3, 7, 4, "n"); c.line([(7, 2), (8, 2)], "F"); c.px("d", (9, 1), (10, 2)); c.px("e", (9, 2)); c.px("s", (10, 1))
    c.px("p", (3, 6), (3, 7)); c.px("s", (5, 8), (7, 8))


@art("CHEST")
def _(c, f):
    if f:  # lid up, light spilling out
        c.poly([(1, 7), (3, 1), (16, 1), (18, 7)], "c"); c.line([(3, 1), (16, 1)], "e"); c.poly([(3, 7), (4, 2), (15, 2), (16, 7)], "D")
        c.poly([(3, 7), (6, 5), (8, 5), (10, 4), (12, 5), (14, 5), (16, 7)], "d"); c.px("e", (6, 5), (7, 6), (10, 4), (9, 5), (13, 5), (12, 6), (4, 7), (15, 7)); c.px("p", (10, 5), (5, 6)); c.px("c", (8, 7), (11, 7))
        c.rect(1, 8, 18, 14, "EFF"); c.line([(1, 8), (18, 8)], "e"); c.line([(3, 11), (16, 11)], "E")
        for x in (3, 15): c.rect(x, 9, x + 1, 14, "c")
        c.rect(8, 8, 11, 11, "cde")
        return
    c.rect(1, 7, 18, 14, "EFF"); c.poly([(1, 6), (3, 2), (16, 2), (18, 6)], "EFF")
    c.line([(4, 4), (15, 4)], "E"); c.line([(3, 11), (16, 11)], "E")
    c.rect(1, 6, 18, 7, "c"); c.line([(1, 6), (18, 6)], "e")
    for x in (3, 15):
        c.rect(x, 2, x + 1, 14, "c"); c.line([(x, 2), (x, 14)], "d")
    c.rect(8, 5, 11, 10, "cde"); c.rect(9, 7, 10, 8, "k")


# ---------------------------------------------------------------- 16x16 icons
@art("W_BOLT")
def _(c, f):
    c.poly([(1, 13), (5, 6), (9, 2), (13, 2), (13, 6), (9, 10), (3, 14)], "bcd")
    c.poly([(6, 8), (10, 3), (12, 3), (12, 5), (8, 9)], "e"); c.px("p", (11, 4), (10, 4)); c.px("d", (2, 8), (8, 13), (4, 4))


@art("W_SCYTHE")
def _(c, f):
    c.line([(3, 14), (11, 3)], "F", 2); c.line([(3, 13), (10, 3)], "E")
    c.poly([(12, 2), (7, 1), (3, 3), (1, 8), (5, 5), (10, 5)], "nop"); c.px("s", (11, 3), (12, 3))


@art("W_HALO")
def _(c, f):
    c.line([(6, 2), (9, 2)], "o"); c.px("o", (5, 3), (10, 3))
    c.rect(4, 4, 11, 5, "EFF"); c.rect(5, 6, 10, 11, "d"); c.rect(6, 7, 9, 11, "e"); c.rect(7, 8, 8, 11, "p")
    c.line([(4, 6), (4, 11)], "F"); c.line([(11, 6), (11, 11)], "E"); c.rect(3, 12, 12, 13, "EFF")
    c.px("c", (1, 8), (2, 5), (14, 8), (13, 5))


@art("W_RAVENS")
def _(c, f):
    c.poly([(5, 9), (9, 9), (6, 2), (1, 2), (3, 6)], "mno"); c.poly([(2, 12), (6, 7), (11, 7), (11, 11), (6, 13)], "nop")
    c.ell(9, 4, 13, 9, "nop"); c.px("s", (12, 6)); c.px("d", (14, 7), (13, 7), (14, 6))


@art("W_THORNS")
def _(c, f):
    r, th = polar(c)
    c.fill((r < 5.6) & (r > 3), "fgh")
    for i in range(8):
        a = i * math.pi / 4
        c.line([(7.5 + 5 * math.cos(a), 7.5 + 5 * math.sin(a)), (7.5 + 6.6 * math.cos(a + .2), 7.5 + 6.6 * math.sin(a + .2))], "i")
    c.rect(7, 7, 8, 8, "s")


@art("W_STORM")
def _(c, f):
    c.ell(1, 2, 8, 8, "234"); c.ell(6, 1, 14, 8, "234"); c.rect(3, 5, 12, 7, "3")
    c.poly([(8, 6), (11, 6), (9, 9), (12, 9), (6, 14), (7, 10), (5, 10)], "x"); c.line([(9, 6), (7, 9), (9, 10), (7, 13)], "y")


def flask(c, body):
    c.rect(6, 2, 9, 6, "wxy"); c.rect(6, 1, 9, 2, "F"); c.poly([(6, 6), (9, 6), (13, 12), (12, 14), (3, 14), (2, 12)], "wxy")
    c.poly([(5, 9), (10, 9), (12, 12), (11, 13), (4, 13), (3, 12)], body)


@art("W_FLASK")
def _(c, f):
    flask(c, "ghi"); c.px("i", (6, 11), (9, 12)); c.px("p", (5, 10), (8, 4)); c.px("h", (12, 4), (11, 2))


@art("W_MOON")
def _(c, f):
    m = c.mask(lambda d: d.ellipse((1, 1, 14, 14), 1)) & ~c.mask(lambda d: d.ellipse((5, 1, 14, 10), 1))
    c.fill(m, "wxy"); c.px("w", (4, 9), (7, 12)); c.px("y", (10, 5), (9, 6), (11, 6), (10, 7), (10, 6))


@art("W_FROST")
def _(c, f):
    for a in range(6):
        t = a * math.pi / 3 + math.pi / 6; p = lambda r, d=0: (7.5 + r * math.cos(t + d), 7.5 + r * math.sin(t + d))
        c.line([(7.5, 7.5), p(6.4)], "x"); c.line([p(3.4), p(5.6, .42)], "w"); c.line([p(3.4), p(5.6, -.42)], "w")
    c.rect(6, 6, 9, 9, "y"); c.rect(7, 7, 8, 8, "p")


@art("W_SOULS")
def _(c, f):
    c.poly([(1, 14), (2, 8), (6, 11), (9, 12), (5, 13)], "g"); c.ell(3, 1, 13, 11, "ghi"); c.ell(5, 2, 13, 10, "ipp")
    c.rect(6, 5, 7, 7, "k"); c.rect(10, 5, 11, 7, "k"); c.px("k", (8, 9), (9, 9))


@art("W_STAR")
def _(c, f):
    c.poly([(3, 9), (13, 1), (14, 2), (8, 13)], "b"); c.poly([(5, 9), (13, 2), (8, 11)], "d")
    c.ell(1, 6, 9, 14, "abc"); c.ell(3, 8, 7, 12, "dee"); c.px("p", (4, 9), (13, 9), (3, 3)); c.px("e", (12, 12), (6, 2))


@art("W_TOTEM")
def _(c, f):
    c.rect(6, 9, 9, 14, "DEF"); c.line([(3, 11), (12, 11)], "o"); c.px("p", (3, 10), (12, 12))
    c.ell(3, 2, 12, 9, "nop"); c.rect(5, 5, 6, 6, "k"); c.rect(9, 5, 10, 6, "k"); c.px("c", (5, 6), (10, 6)); c.px("n", (2, 1), (13, 1), (3, 2), (12, 2)); c.px("m", (6, 9), (8, 9), (10, 9))


@art("P_FANG")
def _(c, f):
    c.poly([(3, 2), (12, 2), (12, 6), (9, 11), (5, 14), (6, 9), (3, 6)], "nop"); c.rect(3, 2, 12, 4, "rsu"); c.line([(6, 6), (7, 9)], "p")


@art("P_GLASS")
def _(c, f):
    c.poly([(4, 3), (11, 3), (8, 7), (11, 12), (4, 12), (7, 7)], "x"); c.poly([(5, 4), (10, 4), (8, 6), (7, 6)], "y")
    c.rect(7, 7, 8, 10, "d"); c.poly([(5, 12), (10, 12), (8, 9), (7, 9)], "d")
    c.rect(3, 1, 12, 2, "EFd"); c.rect(3, 13, 12, 14, "EFd")


@art("P_CANDLE")
def _(c, f):
    c.rect(5, 7, 10, 13, "nop"); c.px("p", (10, 8), (10, 9), (11, 7)); c.poly([(7, 1), (10, 4), (9, 6), (6, 6), (5, 4)], "c"); c.rect(7, 3, 8, 5, "e")
    c.rect(2, 13, 13, 14, "EFd")


@art("P_FEATHER")
def _(c, f):
    c.poly([(4, 11), (4, 7), (8, 3), (13, 1), (13, 5), (10, 10), (6, 12)], "678"); c.line([(2, 14), (12, 2)], "p"); c.px("5", (6, 7), (10, 8), (8, 10))


HEART = [(7, 4), (5, 2), (3, 2), (1, 4), (1, 7), (7, 14), (8, 14), (14, 7), (14, 4), (12, 2), (10, 2), (8, 4)]


@art("P_HEART")
def _(c, f):
    c.poly(HEART, "rsu"); c.px("p", (3, 4), (4, 4), (3, 5)); c.line([(1, 7), (14, 7)], "m"); c.line([(2, 8), (13, 8)], "n"); c.px("p", (4, 8), (11, 8))


@art("P_BOOTS")
def _(c, f):
    c.poly([(5, 2), (10, 2), (10, 8), (14, 10), (14, 12), (5, 12)], "EFF"); c.rect(5, 2, 10, 3, "o"); c.rect(5, 13, 14, 13, "D")
    c.poly([(5, 6), (1, 4), (2, 7), (1, 8), (3, 9), (5, 9)], "wxy"); c.px("d", (9, 6), (9, 8))


@art("P_LODE")
def _(c, f):
    c.poly([(8, 1), (13, 5), (12, 11), (7, 14), (2, 10), (3, 4)], "234"); c.poly([(8, 4), (10, 7), (8, 11), (5, 8)], "x"); c.px("y", (7, 7), (8, 6), (7, 8)); c.px("4", (5, 4), (11, 6))


@art("P_COIN")
def _(c, f):
    c.ell(1, 1, 14, 14, "cde"); c.ell(3, 3, 12, 12, "c")
    c.grid("""
...DDD..
..DDDDD.
..DDeDDD
.DDDDD.D
.DDDD...
DDDDD...
DDDD....""", 4, 4); c.px("p", (3, 4), (4, 3))


@art("I_LOCK")
def _(c, f):
    c.line([(5, 7), (5, 3), (6, 2), (9, 2), (10, 3), (10, 7)], "n", 2); c.rect(3, 7, 12, 14, "cde"); c.rect(7, 9, 8, 12, "k")


@art("I_SKULL")
def _(c, f):
    c.ell(2, 1, 13, 11, "nop"); c.rect(5, 10, 10, 13, "nop"); c.rect(4, 6, 6, 8, "k"); c.rect(9, 6, 11, 8, "k"); c.px("s", (5, 7), (10, 7))
    c.px("k", (7, 9), (8, 9), (6, 13), (6, 12), (9, 13), (9, 12))


@art("I_STAR")
def _(c, f):
    c.poly([(7, 1), (8, 1), (10, 5), (14, 6), (11, 9), (12, 14), (8, 12), (7, 12), (3, 14), (4, 9), (1, 6), (5, 5)], "cde"); c.px("p", (7, 4), (6, 6))


@art("I_CLOCK")
def _(c, f):
    c.ell(1, 1, 14, 14, "cde"); c.ell(3, 3, 12, 12, "p"); c.line([(7, 4), (7, 8), (10, 8)], "r"); c.px("n", (3, 7), (12, 7), (7, 12))


@art("I_PAUSE")
def _(c, f):
    c.rect(3, 2, 6, 13, "nop"); c.rect(9, 2, 12, 13, "nop")


@art("I_REROLL")
def _(c, f):
    r, th = polar(c)
    c.fill((r < 6.3) & (r > 3.6) & ~((np.abs(th + .55) < .5) | (np.abs(th - 2.6) < .5)), "wxy")
    c.poly([(9, 6), (14, 6), (14, 1)], "y"); c.poly([(6, 9), (1, 9), (1, 14)], "x")


# ---------------------------------------------------------------- menu icons: bone and steel objects with one ember or crimson accent
@art("I_SWORDS")
def _(c, f):
    for s in (0, 1):
        X = lambda x: 15 - x if s else x
        c.line([(X(2), 2), (X(10), 10)], "w" if s else "x", 2); c.line([(X(2), 1), (X(10), 9)], "y")
        c.line([(X(8), 12), (X(12), 8)], "d", 1); c.line([(X(11), 11), (X(13), 13)], "E", 2); c.px("s", (X(13), 13), (X(14), 14), (X(13), 14), (X(14), 13))


@art("I_HELM")
def _(c, f):
    c.poly([(3, 6), (5, 3), (10, 3), (12, 6), (12, 11), (9, 14), (6, 14), (3, 11)], "mno")
    c.line([(7, 1), (7, 5)], "s"); c.line([(8, 1), (8, 5)], "r"); c.px("s", (6, 1), (9, 2), (10, 1))
    c.rect(4, 7, 11, 8, "k"); c.px("d", (5, 7), (10, 7)); c.line([(7, 9), (7, 13)], "k"); c.line([(8, 9), (8, 13)], "m"); c.px("k", (5, 11), (10, 11))


@art("I_MAP")
def _(c, f):
    c.poly([(1, 3), (5, 2), (10, 4), (14, 2), (14, 12), (10, 14), (5, 12), (1, 13)], "nop")
    c.line([(5, 3), (5, 11)], "n"); c.line([(10, 5), (10, 13)], "n")
    c.px("g", (3, 5), (2, 6), (3, 6), (4, 6)); c.px("E", (3, 7), (4, 9), (6, 10), (7, 9), (8, 8), (9, 9)); c.px("s", (11, 6), (13, 6), (12, 7), (11, 8), (13, 8))


@art("I_ANVIL")
def _(c, f):
    c.poly([(1, 7), (13, 7), (13, 9), (10, 10), (5, 10), (1, 8)], "234"); c.rect(6, 10, 9, 12, "2"); c.rect(4, 13, 11, 14, "234")
    c.rect(8, 2, 14, 3, "F"); c.rect(3, 1, 7, 4, "nop"); c.px("e", (2, 6), (10, 5)); c.px("d", (1, 4), (9, 6), (12, 6))


@art("I_CHALICE")
def _(c, f):
    c.line([(3, 4), (1, 4), (1, 6), (3, 8)], "c"); c.line([(12, 4), (14, 4), (14, 6), (12, 8)], "b")
    c.poly([(3, 2), (12, 2), (12, 7), (9, 10), (6, 10), (3, 7)], "cde"); c.rect(4, 2, 11, 3, "r"); c.px("s", (5, 2), (6, 2), (7, 2))
    c.rect(7, 10, 8, 12, "c"); c.rect(4, 13, 11, 14, "cde"); c.px("s", (7, 6), (8, 6), (7, 7)); c.px("r", (8, 7))


@art("I_GEAR")
def _(c, f):
    r, th = polar(c)
    c.fill((r < 5.2) | ((r < 7.2) & (np.cos(th * 6 + f * math.pi) > -.1)), "mno"); c.fill(r < 2.4, "k"); c.fill(r < 1.2, "c")


@art("I_BACK")
def _(c, f):
    c.poly([(1, 7), (7, 1), (7, 4), (14, 4), (14, 10), (7, 10), (7, 13)], "nop")


@art("I_CHECK")
def _(c, f):
    c.line([(2, 8), (6, 12), (13, 3)], "g", 3); c.line([(2, 7), (6, 11), (13, 2)], "h")


@art("I_SOUND")
def _(c, f):
    c.poly([(1, 6), (4, 6), (8, 2), (8, 13), (4, 10), (1, 10)], "nop"); c.line([(10, 6), (11, 7), (11, 8), (10, 10)], "d"); c.line([(12, 3), (14, 6), (14, 9), (12, 12)], "c")


@art("I_MUSIC")
def _(c, f):
    c.poly([(5, 2), (13, 1), (13, 4), (5, 5)], "BCC"); c.line([(5, 3), (5, 11)], "C"); c.line([(13, 2), (13, 10)], "C"); c.ell(1, 10, 5, 13, "ABC"); c.ell(9, 9, 13, 12, "ABC")


@art("I_BUZZ")
def _(c, f):
    c.rect(5, 2, 10, 13, "234"); c.rect(6, 4, 9, 10, "x"); c.px("y", (6, 4), (7, 4), (6, 5)); c.px("p", (7, 12), (8, 12))
    for x in (2, 13): c.px("d", (x, 5), (x + (1 if x < 8 else -1), 7), (x, 9))
    c.px("c", (1, 3), (14, 3), (1, 11), (14, 11))


@art("I_SHAKE")
def _(c, f):
    c.poly([(1, 7), (6, 9), (5, 11), (7, 14), (1, 14)], "mno"); c.poly([(14, 6), (9, 8), (8, 11), (10, 14), (14, 14)], "mno")
    c.line([(7, 9), (6, 11), (8, 14)], "c"); c.line([(8, 8), (7, 11), (9, 14)], "d")
    c.rect(6, 4, 8, 6, "mno"); c.rect(2, 3, 3, 4, "n"); c.rect(11, 2, 12, 3, "n"); c.px("d", (5, 2), (9, 2), (10, 5))


@art("I_SCROLL")
def _(c, f):
    c.rect(4, 3, 11, 12, "nop"); c.rect(2, 1, 13, 3, "nop"); c.rect(2, 12, 13, 14, "nop"); c.px("m", (2, 2), (13, 2), (2, 13), (13, 13))
    c.line([(6, 5), (9, 5)], "m"); c.line([(6, 7), (9, 7)], "m"); c.rect(7, 9, 8, 10, "s")


@art("I_EXIT")
def _(c, f):
    c.poly([(1, 14), (1, 5), (4, 1), (8, 1), (11, 5), (11, 14)], "mno"); c.poly([(4, 14), (4, 6), (5, 4), (7, 4), (8, 6), (8, 14)], "2")
    c.poly([(5, 8), (10, 8), (10, 6), (14, 9), (10, 12), (10, 10), (5, 10)], "k"); c.rect(5, 9, 10, 9, "d")
    c.poly([(10, 6), (14, 9), (10, 12)], "cde")


@art("I_CROWN")
def _(c, f):
    c.poly([(1, 4), (4, 8), (7, 2), (8, 2), (11, 8), (14, 4), (13, 12), (2, 12)], "cde"); c.rect(2, 12, 13, 13, "b"); c.px("s", (7, 10), (8, 10), (4, 10), (11, 10)); c.px("u", (7, 9), (8, 9))


@art("TORCH")
def _(c, f):
    c.line([(5, 14), (5, 24)], "E"); c.line([(6, 14), (6, 24)], "D"); c.rect(3, 12, 8, 14, "mno"); c.rect(4, 19, 7, 19, "n")
    tip = (5, 7, 6, 4)[f]; top = (2, 1, 3, 2)[f]
    c.poly([(2, 10), (3, 6), (tip, top), (8, 6), (9, 10), (7, 12), (4, 12)], "c")
    c.poly([(4, 10), (4 + f % 2, 7), (tip, top + 3), (7, 8), (7, 11), (4, 11)], "d"); c.rect(5, 9, 6, 11, "e")
    c.px("b", ((9, 3), (2, 4), (9, 5), (8, 2))[f])


@art("CORNER", False)
def _(c, f):
    c.grid("""
.ddddd.
dcbbbb.
dbecb..
dbcb...
dbb....
db.....
.......""")


# ---------------------------------------------------------------- ground
def tile(base, detail):
    def draw(c, v):
        rng = np.random.default_rng(5)
        n = np.zeros((32, 32))
        # periodic value noise; the same base in every variant keeps any pairing seamless
        for s, amp in ((8, 1.), (4, .7), (2, .5)):
            g = rng.random((32 // s, 32 // s))
            n += amp * np.kron(g, np.ones((s, s)))
        n = sum(np.roll(n, (dy, dx), (0, 1)) for dy in (-1, 0, 1) for dx in (-1, 0, 1)) / 9
        n = (n - n.min()) / (n.max() - n.min())
        cols = [tuple(int(h[i:i + 2], 16) for i in (0, 2, 4)) for h in base]
        # keep the noise faint, or the 32px repeat shows across the screen
        for i, col in enumerate([tuple((2 * b + a) // 3 for a, b in zip(q, cols[1])) for q in cols[:4]]):
            c.a[n >= [0, .32, .6, .82][i]] = (*col, 255)
        T = lambda k, *pts: [c.a.__setitem__((y % 32, x % 32), (*cols[k], 255)) for x, y in pts]
        detail(c, v, T, rng)
    return draw


def woods(c, v, T, rng):
    for x, y in ((3, 6), (19, 3), (27, 14), (10, 17), (21, 25), (5, 28)):
        T(3, (x, y), (x + 1, y - 1), (x + 2, y)); T(0, (x + 1, y + 1))
    if v == 1:
        for x, y in ((8, 9), (12, 12), (22, 18), (16, 24)):
            T(5, (x, y), (x, y - 1), (x + 2, y), (x + 3, y - 2), (x + 3, y - 1), (x + 1, y)); T(4, (x - 1, y - 2), (x + 2, y - 3))
    if v == 2:
        T(6, *[(x, 14) for x in range(10, 16)], (9, 13), (9, 15), (16, 13), (16, 15)); T(0, *[(x, 15) for x in range(10, 16)])
        T(6, (21, 22), (22, 21), (23, 20)); T(0, (22, 22), (23, 21))
    if v == 3:
        for x, y in ((9, 20), (13, 22), (20, 9)):
            T(7, (x, y), (x + 1, y), (x + 2, y), (x + 1, y - 1)); T(6, (x + 1, y + 1)); T(0, (x, y + 2), (x + 1, y + 2), (x + 2, y + 2))


def crypt(c, v, T, rng):
    for y in (0, 16):
        T(4, *[(x, y) for x in range(32)]); T(3, *[(x, y + 1) for x in range(32)])
    for y0, xs in ((0, (0, 16)), (16, (8, 24))):
        for x in xs:
            T(4, *[(x, y) for y in range(y0, y0 + 16)]); T(3, *[(x + 1, y) for y in range(y0 + 2, y0 + 16)])
    if v == 1:
        T(4, (4, 5), (5, 6), (6, 6), (7, 7), (7, 8), (8, 9), (9, 9), (10, 10), (6, 7), (5, 9), (6, 8)); T(5, (5, 5), (6, 5), (8, 8), (9, 8))
    if v == 2:
        for x, y in ((12, 20), (15, 23), (20, 21), (18, 26)):
            T(6, (x, y), (x + 1, y), (x, y + 1)); T(7, (x, y - 1))
    if v == 3:
        T(5, *[(x, 9) for x in range(20, 26)], (19, 8), (19, 10), (26, 8), (26, 10)); T(4, *[(x, 10) for x in range(20, 26)])
        T(5, (22, 5), (23, 5), (22, 6), (24, 5), (24, 6)); T(4, (23, 6), (22, 7))


def ash(c, v, T, rng):
    for x, y in ((2, 4), (13, 7), (25, 5), (7, 21), (18, 19), (28, 26), (15, 29)):
        T(4, (x, y), (x + 1, y)); T(3, (x, y - 1))
    if v in (1, 3):
        P = [(6, 10), (7, 10), (8, 11), (9, 12), (10, 12), (11, 13), (12, 13), (13, 14), (14, 14), (15, 15), (16, 15), (17, 14), (18, 13), (19, 13), (15, 16), (14, 17), (14, 18), (13, 19), (13, 20)]
        T(4, *P); T(4, *[(x, y - 1) for x, y in P])
        if v == 3:
            T(5, *P[2:16]); T(6, *P[7:12])
    if v == 2:
        for x, y in ((8, 8), (21, 11), (12, 23), (24, 21), (17, 16)):
            T(5, (x, y)); T(6, (x, y - 1))


ART["TILE_WOODS"] = (tile(["141c2a", "17212e", "1a2631", "1f2d36", "1c3a3c", "2a4c47", "5a5666", "74405c"], woods), False)
ART["TILE_CRYPT"] = (tile(["1a1c34", "1d203a", "20243f", "262b49", "121327", "4b4a63", "245058", "35706c"], crypt), False)
ART["TILE_ASH"] = (tile(["221a27", "261d2a", "2b212d", "332732", "171119", "7a3026", "b8532b"], ash), False)


# ---------------------------------------------------------------- utility
@art("SHADOW", False)
def _(c, f):
    c.ell(0, 0, 15, 5, "k", alpha=60); c.ell(2, 1, 13, 4, "k", alpha=115)


@art("PIXEL", False)
def _(c, f): c.a[:] = 255


@art("GLOW", False)
def _(c, f):
    r, _ = polar(c)
    c.a[..., :3] = 255; c.a[..., 3] = (255 * np.clip(1 - r / 32, 0, 1) ** 1.8).astype(np.uint8)


# Letters on a 15x26 field: (outer polygons, holes)
O_ = ([[(4, 0), (10, 0), (14, 4), (14, 21), (10, 25), (4, 25), (0, 21), (0, 4)]], [[(6, 5), (8, 5), (9, 6), (9, 19), (8, 20), (6, 20), (5, 19), (5, 6)]])
LET = {
    "D": ([[(-1, 0), (9, 0), (14, 5), (14, 20), (9, 25), (-1, 25), (1, 22), (1, 3)]], [[(6, 5), (8, 5), (9, 7), (9, 18), (8, 20), (6, 20)]]),
    "U": ([[(-1, 0), (6, 0), (5, 3), (5, 19), (6, 20), (8, 20), (9, 19), (9, 3), (8, 0), (15, 0), (14, 3), (14, 21), (10, 25), (4, 25), (0, 21), (0, 3)]], []),
    "S": ([[(4, 0), (14, 0), (13, 6), (10, 5), (6, 5), (5, 6), (5, 9), (14, 13), (14, 21), (10, 25), (0, 25), (1, 19), (4, 20), (8, 20), (9, 19), (9, 16), (0, 12), (0, 4)]], []),
    "K": ([[(-1, 0), (6, 0), (5, 3), (5, 9), (9, 0), (15, 0), (9, 12), (15, 25), (9, 25), (5, 16), (5, 22), (6, 25), (-1, 25), (0, 22), (0, 3)]], []),
    "B": ([[(-1, 0), (10, 0), (14, 4), (14, 9), (12, 12), (14, 15), (14, 21), (10, 25), (-1, 25), (1, 22), (1, 3)]], [[(6, 5), (9, 5), (9, 10), (6, 10)], [(6, 15), (9, 15), (9, 20), (6, 20)]]),
    "R": ([[(-1, 0), (10, 0), (14, 4), (14, 11), (11, 14), (15, 25), (10, 25), (7, 15), (6, 15), (6, 22), (7, 25), (-1, 25), (1, 22), (1, 3)]], [[(6, 5), (9, 5), (9, 10), (6, 10)]]),
    "O": O_,
}


@art("LOGO", False)
def _(c, f):
    for s in (-1, 1):
        X = lambda x: 80 + (s * x if s > 0 else -x - 1)
        c.poly([(X(8), 20), (X(12), 9), (X(20), 2), (X(66), 7), (X(56), 12), (X(54), 20)], "qrs")
        for ex, ey in ((30, 20), (47, 20)):
            c.line([(X(20), 2), (X(ex), ey)], "q", 2)
        c.line([(X(9), 18), (X(12), 9), (X(20), 2), (X(66), 7)], "o", 2); c.line([(X(20), 1), (X(22), 0)], "p")
    c.ell(66, 1, 93, 28, "k"); c.ell(67, 2, 92, 27, "cde"); c.ell(70, 4, 86, 18, "d")
    for s in (-1, 1):
        X = lambda x: 80 + (x if s > 0 else -x - 1)
        c.poly([(X(2), 12), (X(8), 8), (X(8), 11), (X(5), 13)], "k"); c.px("s", (X(5), 11), (X(6), 11))
    c.rect(6, 21, 153, 42, "k")
    word = np.zeros((c.h, c.w), bool)
    for i, ch in enumerate("DUSKBROOD"):
        ox, oy = 4 + i * 17, 19
        outer, holes = LET[ch]
        m = np.zeros_like(word)
        for p in outer: m |= c.mask(lambda d: d.polygon([(x + ox, y + oy) for x, y in p], 1, 1))
        for p in holes: m &= ~c.mask(lambda d: d.polygon([(x + ox, y + oy) for x, y in p], 1, 1))
        word |= m
    o = word.copy()
    for dx in (-2, -1, 0, 1, 2):
        for dy in (-2, -1, 0, 1, 2, 3):
            if abs(dx) + abs(dy) < 4: o |= nb(word, dx, dy)
    c.a[o] = (*PAL["k"], 255)
    ys = np.mgrid[0:c.h, 0:c.w][0] - 19
    xs = np.mgrid[0:c.h, 0:c.w][1]
    d = ys + (xs % 2)                               # dithered bone-to-ember fade
    for lo, col in ((-9, "p"), (8, "o"), (12, "d"), (16, "c"), (22, "b")):
        c.a[word & (d >= lo)] = (*PAL[col], 255)
    c.a[word & ~nb(word, 0, 1)] = (*PAL["p"], 255)
    c.a[word & ~nb(word, 0, -1)] = (*PAL["a"], 255)
    c.outline()


# ---------------------------------------------------------------- font: thin strokes, thickened 1px to the right
FONT = {
    " ": "..", "!": "#/#/#/#/#/./#", '"': "#..#/#..#/#..#", "#": "=....../.#..#./######/.#..#./.#..#./######/.#..#.",
    "$": "..#../.####/#.#../.###./..#.#/####./..#..", "%": "=##...##/##..##./...##../...##../..##.../.##..##/##...##",
    "&": ".##../#..#./#.#../.#.../#.#.#/#..#./.##.#", "'": "#/#/#", "(": "..#/.#./#../#../#../.#./..#", ")": "#../.#./..#/..#/..#/.#./#..",
    "*": "..../#..#/.##./####/.##./#..#", "+": "...../..#../..#../#####/..#../..#..", ",": "../../../../../.#/.#/#.", "-": "..../..../..../####",
    ".": "./././././#/#", "/": "...#/...#/..#./..#./.#../.#../#...",
    "0": ".###./#...#/#...#/#...#/#...#/#...#/.###.", "1": ".#./##./.#./.#./.#./.#./###", "2": ".###./#...#/....#/..##./.#.../#..../#####",
    "3": ".###./#...#/....#/..##./....#/#...#/.###.", "4": "...#./..##./.#.#./#..#./#####/...#./...#.", "5": "#####/#..../####./....#/....#/#...#/.###.",
    "6": ".###./#..../#..../####./#...#/#...#/.###.", "7": "#####/....#/...#./...#./..#../..#../..#..", "8": ".###./#...#/#...#/.###./#...#/#...#/.###.",
    "9": ".###./#...#/#...#/.####/....#/....#/.###.", ":": "././#/#/./#/#", ";": "../../.#/.#/../.#/.#/#.", "<": "...#/..#./.#../#.../.#../..#./...#",
    "=": "..../..../####/..../####", ">": "#.../.#../..#./...#/..#./.#../#...", "?": ".###./#...#/....#/...#./..#../...../..#..",
    "@": ".###./#...#/#.###/#.#.#/#.###/#..../.####", "A": ".###./#...#/#...#/#####/#...#/#...#/#...#", "B": "####./#...#/#...#/####./#...#/#...#/####.",
    "C": ".###./#...#/#..../#..../#..../#...#/.###.", "D": "####./#...#/#...#/#...#/#...#/#...#/####.", "E": "#####/#..../#..../####./#..../#..../#####",
    "F": "#####/#..../#..../####./#..../#..../#....", "G": ".####/#..../#..../#..##/#...#/#...#/.####", "H": "#...#/#...#/#...#/#####/#...#/#...#/#...#",
    "I": "###/.#./.#./.#./.#./.#./###", "J": "...##/....#/....#/....#/#...#/#...#/.###.", "K": "#...#/#..#./#.#../##.../#.#../#..#./#...#",
    "L": "#.../#.../#.../#.../#.../#.../####", "M": "=##...##/###.###/#######/##.#.##/##...##/##...##/##...##", "N": "#...#/##..#/##..#/#.#.#/#..##/#..##/#...#",
    "O": ".###./#...#/#...#/#...#/#...#/#...#/.###.", "P": "####./#...#/#...#/####./#..../#..../#....", "Q": ".###./#...#/#...#/#...#/#.#.#/#..#./.##.#",
    "R": "####./#...#/#...#/####./#.#../#..#./#...#", "S": ".####/#..../#..../.###./....#/....#/####.", "T": "=######/..##../..##../..##../..##../..##../..##..",
    "U": "#...#/#...#/#...#/#...#/#...#/#...#/.###.", "V": "=##..##/##..##/##..##/##..##/.####./.####./..##..", "W": "=##...##/##...##/##...##/##.#.##/#######/###.###/##...##",
    "X": "=##..##/##..##/.####./..##../.####./##..##/##..##", "Y": "=##..##/##..##/##..##/.####./..##../..##../..##..", "Z": "#####/....#/...#./..#../.#.../#..../#####",
    "[": "##/#./#./#./#./#./##", "\\": "#.../#.../.#../.#../..#./..#./...#", "]": "##/.#/.#/.#/.#/.#/##", "^": "..#../.#.#./#...#", "_": "...../...../...../...../...../...../#####",
    "`": "#./.#", "a": "...../...../.###./....#/.####/#...#/.####", "b": "#..../#..../####./#...#/#...#/#...#/####.", "c": "..../..../.###/#.../#.../#.../.###",
    "d": "....#/....#/.####/#...#/#...#/#...#/.####", "e": "...../...../.###./#...#/#####/#..../.###.", "f": ".##/#../###/#../#../#../#..",
    "g": "...../...../.####/#...#/#...#/#...#/.####/....#/.###.", "h": "#..../#..../####./#...#/#...#/#...#/#...#", "i": "#/./#/#/#/#/#", "j": ".#/../.#/.#/.#/.#/.#/.#/#.",
    "k": "#.../#.../#..#/#.#./##../#.#./#..#", "l": "#/#/#/#/#/#/#", "m": "=......./......./######./##.#.##/##.#.##/##.#.##/##.#.##", "n": "...../...../####./#...#/#...#/#...#/#...#",
    "o": "...../...../.###./#...#/#...#/#...#/.###.", "p": "...../...../####./#...#/#...#/#...#/####./#..../#....", "q": "...../...../.####/#...#/#...#/#...#/.####/....#/....#",
    "r": "..../..../#.##/##../#.../#.../#...", "s": "..../..../.###/#.../.##./...#/###.", "t": "#../#../###/#../#../#../.##", "u": "...../...../#...#/#...#/#...#/#...#/.####",
    "v": "=....../....../##..##/##..##/##..##/.####./..##..", "w": "=......./......./##...##/##.#.##/##.#.##/#######/.##.##.", "x": "=....../....../##..##/.####./..##../.####./##..##",
    "y": "...../...../#...#/#...#/#...#/#...#/.####/....#/.###.", "z": "..../..../####/...#/.##./#.../####", "{": "..#/.#./.#./#../.#./.#./..#", "|": "#/#/#/#/#/#/#/#", "}": "#../.#./.#./..#/.#./.#./#..",
    "~": "...../...../.#..#/#.#.#/#..#.",
}


def make_font():
    """A leading = marks a glyph drawn at full weight already."""
    a = np.zeros((60, 128, 4), np.uint8)
    adv = []
    for i in range(95):
        g = FONT[chr(32 + i)]
        bold = g[0] != "="
        rows = g.lstrip("=").split("/")
        w = len(rows[0])
        assert all(len(r) == w for r in rows) and len(rows) <= 9, chr(32 + i)
        m = np.array([[ch == "#" for ch in r] for r in rows], bool)
        if bold:
            m = np.pad(m, ((0, 0), (0, 1)))
            m |= nb(m, 1, 0)
        assert m.shape[1] <= 7
        x, y = i % 16 * 8, i // 16 * 10
        cell = a[y + 1:y + 1 + len(rows), x:x + m.shape[1]]
        cell[m] = 255
        adv.append(m.shape[1] + 1)
    return a, adv


# ---------------------------------------------------------------- output
def render(name):
    w, h, n = SPR[name]
    fn, outl = ART[name]
    out = []
    for f in range(n):
        c = Cv(w, h)
        fn(c, f)
        if outl:
            c.outline()
        assert c.a.shape == (h, w, 4), name
        assert c.a[..., 3].any(), f"{name} is empty"
        out.append(c.a)
    return np.concatenate(out, 1)


def pack(items, W=512):
    pos, x, y, shelf = {}, 2, 2, 0
    for name, a in sorted(items.items(), key=lambda t: (-t[1].shape[0], t[0])):
        h, w = a.shape[:2]
        if x + w + 2 > W:
            x, y, shelf = 2, y + shelf + 4, 0
        pos[name] = (x, y)
        x += w + 4
        shelf = max(shelf, h)
    H = 1 << math.ceil(math.log2(y + shelf + 2))
    assert H <= 1024
    atlas = np.zeros((H, W, 4), np.uint8)
    for name, (x, y) in pos.items():
        a = items[name]
        h, w = a.shape[:2]
        if name.startswith("TILE") or name == "PIXEL":
            atlas[y - 2:y + h + 2, x - 2:x + w + 2] = np.pad(a, ((2, 2), (2, 2), (0, 0)), "edge")
        atlas[y:y + h, x:x + w] = a
    return atlas, pos


def scale_to(im, size):
    """Nearest-neighbour by a whole factor, then centre-crop, so pixels stay square."""
    k = math.ceil(max(size[0] / im.width, size[1] / im.height))
    im = im.resize((im.width * k, im.height * k), Image.NEAREST)
    l, t = (im.width - size[0]) // 2, (im.height - size[1]) // 2
    return im.crop((l, t, l + size[0], t + size[1]))


def sky(c, cols):
    y, x = np.mgrid[0:c.h, 0:c.w]
    t = y / c.h * (len(cols) - 1) + np.array([[0, .5], [.75, .25]])[y % 2, x % 2] * .5
    idx = np.clip(t.astype(int), 0, len(cols) - 1)
    c.a[..., 3] = 255
    c.a[..., :3] = np.array([[int(h[i:i + 2], 16) for i in (0, 2, 4)] for h in cols], np.uint8)[idx]


def icon_layers():
    bg = Cv(54, 54)
    sky(bg, ["171333", "1f1a44", "2b2356", "3d2a62", "532c60"])
    for x, y in ((14, 13), (40, 15), (11, 30), (43, 33), (20, 9), (34, 8), (6, 18), (48, 22)):
        bg.px("4", (x, y))
    bg.ell(12, 11, 41, 40, "b"); bg.ell(13, 12, 40, 39, "cde"); bg.ell(15, 14, 37, 36, "d")
    for x, y, s in ((17, 18, 3), (32, 15, 4), (34, 31, 3), (22, 33, 2)):
        bg.ell(x, y, x + s, y + s, "c")
    fg = Cv(54, 54)
    for s in (-1, 1):
        X = lambda x: (27 + x) if s > 0 else (26 - x)
        fg.poly([(X(3), 25), (X(8), 16), (X(13), 18), (X(12), 22), (X(13), 29), (X(10), 26), (X(8), 33), (X(6), 28), (X(3), 31)], "qrs")
        for e in ((12, 27), (8, 31)):
            fg.line([(X(8), 17), (X(e[0]), e[1])], "q")
        fg.line([(X(3), 24), (X(8), 16), (X(13), 18)], "o"); fg.px("p", (X(8), 15))
        fg.poly([(X(1), 20), (X(5), 12), (X(5), 21)], "nop")
        fg.line([(X(4), 34), (X(7), 38)], "2", 2); fg.line([(X(1), 34), (X(1), 41)], "2", 2)
    fg.ell(20, 18, 33, 37, "123")
    for s in (-1, 1):
        X = lambda x: (27 + x) if s > 0 else (26 - x)
        fg.poly([(X(1), 26), (X(6), 22), (X(6), 27), (X(2), 28)], "k"); fg.poly([(X(2), 26), (X(5), 24), (X(5), 27), (X(2), 27)], "e")
        fg.px("s", (X(3), 27), (X(3), 26)); fg.px("d", (X(2), 21), (X(4), 30))
        fg.px("k", (X(0), 31), (X(1), 31), (X(2), 32), (X(3), 32), (X(0), 32), (X(1), 32), (X(3), 33), (X(0), 33), (X(1), 33), (X(2), 33)); fg.px("p", (X(0), 32), (X(2), 33), (X(2), 32))
    fg.outline()
    return Image.fromarray(bg.a), Image.fromarray(fg.a)


def feature(spr):
    c = Cv(256, 125)
    sky(c, ["120f2a", "1a1640", "2a2154", "452b60", "6b3258", "8f3f45"])
    rng = np.random.default_rng(4)
    for _ in range(60):
        c.px("4" if rng.random() < .7 else "p", (int(rng.integers(256)), int(rng.integers(55))))
    c.ell(92, 14, 163, 85, "b", alpha=255); c.ell(95, 17, 160, 82, "cde"); c.ell(98, 20, 155, 77, "d")
    for x, y, s in ((104, 58, 9), (140, 60, 10), (122, 70, 5), (146, 44, 5), (101, 45, 5)):
        c.ell(x, y, x + s, y + s, "c")
    # ridge and dead trees
    c.poly([(0, 78), (30, 70), (60, 80), (100, 74), (150, 80), (190, 71), (225, 79), (256, 70), (256, 125), (0, 125)], "1")
    for x, h, s in ((14, 58, 1), (44, 38, -1), (212, 40, 1), (243, 60, -1)):
        top = 88 - h
        c.poly([(x - 3, 90), (x + 3, 90), (x + 1, top), (x, top)], "k")
        for i in range(4):
            y = top + 6 + i * h // 7; k = s * (-1) ** i; r = 7 + i * 2
            c.line([(x, y + 6), (x + k * r, y), (x + k * (r + 2), y - 6)], "k", 2); c.line([(x + k * r // 2, y + 3), (x + k * r // 2, y - 4)], "k")
    im = Image.fromarray(c.a)
    g = spr["TILE_WOODS"]
    for ty in range(2):
        for tx in range(8):
            v = int(rng.integers(4))
            im.paste(Image.fromarray(g[:, v * 32:v * 32 + 32]), (tx * 32, 88 + ty * 32))

    def put(name, x, y, f=0, flip=False, k=1, shadow=True):
        w, h, _ = SPR[name]
        s = Image.fromarray(spr[name][:, f * w:(f + 1) * w])
        if flip: s = s.transpose(Image.FLIP_LEFT_RIGHT)
        s = s.resize((w * k, h * k), Image.NEAREST)
        if shadow:
            sh = Image.fromarray(spr["SHADOW"]).resize((w * k, max(4, w * k // 4)), Image.NEAREST)
            im.alpha_composite(sh, (x, y + h * k - sh.height // 2 - 1))
        im.alpha_composite(s, (x, y))

    put("B_BROOD", 14, 40, 0, shadow=False)
    put("B_STAG", 186, 58, 0, True)
    halo = Image.fromarray(spr["S_HALO"]).resize((96, 44), Image.NEAREST)
    im.alpha_composite(halo, (80, 80))
    foes = [("E_BAT", 74, 72), ("E_BAT", 166, 66), ("E_BAT", 236, 62), ("E_BAT", 4, 44), ("E_SHADE", 60, 88), ("E_GHOUL", 178, 90), ("E_SKELETON", 40, 92),
            ("E_KNIGHT", 228, 86), ("E_GHOUL", 8, 92), ("E_SKELETON", 196, 98), ("E_WISP", 168, 104), ("E_GHOUL", 62, 106), ("E_SPIDER", 84, 111),
            ("E_BRUTE", 26, 98), ("E_SHADE", 214, 104), ("E_SPIDER", 184, 112), ("E_SKELETON", 238, 104), ("E_WISP", 4, 110)]
    for i, (n, x, y) in enumerate(foes):
        put(n, x, y, i % 2, x > 120, shadow=n not in ("E_BAT", "E_WISP"))
    put("S_FIREBALL", 151, 92, shadow=False); put("S_BOLT", 98, 86, 0, True, shadow=False)
    put("HERO_WARDEN", 112, 79, 0, k=2)
    im.alpha_composite(Image.fromarray(spr["LOGO"]), (48, 4))
    return im


def main():
    missing = set(SPR) ^ set(ART)
    assert not missing, f"sprites without art, or art without sprite: {missing}"
    spr = {n: render(n) for n in SPR}
    font, adv = make_font()
    atlas, pos = pack({**spr, "FONT": font})
    ASSETS.mkdir(parents=True, exist_ok=True); STORE.mkdir(exist_ok=True)
    Image.fromarray(atlas).save(ASSETS / "atlas.png", optimize=True)
    (ASSETS / "atlas.txt").write_text("".join(f"{n} {pos[n][0]} {pos[n][1]}\n" for n in [*SPR, "FONT"])
                                      + "FONTW " + " ".join(map(str, adv)) + "\n", newline="\n")

    bg, fg = icon_layers()
    flat = Image.alpha_composite(bg, fg)
    for d, k in (("mdpi", 1), ("hdpi", 1.5), ("xhdpi", 2), ("xxhdpi", 3), ("xxxhdpi", 4)):
        p = RES / f"mipmap-{d}"; p.mkdir(parents=True, exist_ok=True)
        s = int(108 * k)
        bg.convert("RGB").resize((s, s), Image.NEAREST).save(p / "ic_launcher_background.png")
        fg.resize((s, s), Image.NEAREST).save(p / "ic_launcher_foreground.png")
        flat.crop((8, 8, 46, 46)).convert("RGB").resize((int(48 * k),) * 2, Image.NEAREST).save(p / "ic_launcher.png")
    p = RES / "mipmap-anydpi-v26"; p.mkdir(exist_ok=True)
    (p / "ic_launcher.xml").write_text("""<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@mipmap/ic_launcher_background" />
    <foreground android:drawable="@mipmap/ic_launcher_foreground" />
</adaptive-icon>
""", newline="\n")
    scale_to(flat.crop((8, 8, 46, 46)).convert("RGB"), (512, 512)).save(STORE / "icon-512.png")
    scale_to(feature(spr).convert("RGB"), (1024, 500)).save(STORE / "feature-1024x500.png")

    if len(sys.argv) > 1:
        contact(spr, font, adv, Path(sys.argv[1]))
    print(f"{len(spr)} sprites, atlas {atlas.shape[1]}x{atlas.shape[0]}")


def contact(spr, font, adv, out):
    out.mkdir(parents=True, exist_ok=True)

    def sheet(name, names, k, W=1500):
        im = Image.new("RGBA", (W, 1500), (26, 34, 46, 255)); x = y = 6; row = 0
        for n in names:
            s = Image.fromarray(spr[n]).resize((spr[n].shape[1] * k, spr[n].shape[0] * k), Image.NEAREST)
            if x + s.width > W: x, y, row = 6, y + row + 8, 0
            im.alpha_composite(s, (x, y)); x += s.width + 10; row = max(row, s.height)
        im.crop((0, 0, W, y + row + 6)).save(out / name)
    sheet("chars.png", [n for n in spr if n[:2] in ("HE", "E_")], 7)
    sheet("boss.png", [n for n in spr if n[:2] == "B_"], 6)
    sheet("fx.png", [n for n in spr if n[:2] == "S_"], 5)
    sheet("icons.png", [n for n in spr if n[:2] in ("W_", "P_", "I_") or n in ("COIN", "MEAT", "MAGNET", "BOMB", "CHEST", "TORCH", "CORNER") or n[:3] == "GEM"], 6)
    im = Image.new("RGBA", (384, 230), (26, 34, 46, 255))
    rng = np.random.default_rng(1)
    for i, t in enumerate(("TILE_WOODS", "TILE_CRYPT", "TILE_ASH")):
        for a in range(4):
            for b in range(3):
                v = int(rng.integers(4)); im.paste(Image.fromarray(spr[t][:, v * 32:v * 32 + 32]), (i * 128 + a * 32, b * 32))
        im.alpha_composite(Image.fromarray(spr["HERO_WARDEN"][:, :16]), (i * 128 + 30, 40)); im.alpha_composite(Image.fromarray(spr["E_GHOUL"][:, :16]), (i * 128 + 60, 40))
        im.alpha_composite(Image.fromarray(spr["E_SHADE"][:, :16]), (i * 128 + 90, 30))
    im.alpha_composite(Image.fromarray(spr["LOGO"]), (4, 100)); im.alpha_composite(Image.fromarray(font), (180, 100))
    for j, t in enumerate(("Endless piercing fireballs. Quick jumps, 90%!", "THE WIDOW WAKES - Lv 12  +5% MIGHT (x3)", "ghoul & wyvern: kill 1,204 / time 07:36?")):
        x = 6
        for ch in t:
            i = ord(ch) - 32; im.alpha_composite(Image.fromarray(font[i // 16 * 10:i // 16 * 10 + 10, i % 16 * 8:i % 16 * 8 + 8]), (x, 170 + j * 14)); x += adv[i]
    im.resize((im.width * 4, im.height * 4), Image.NEAREST).save(out / "tiles.png")


if __name__ == "__main__":
    main()
