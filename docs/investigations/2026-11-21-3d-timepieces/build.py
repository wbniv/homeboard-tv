#!/usr/bin/env python3
"""Draw the concept sketches for ../2026-11-21-3d-timepieces.md.

Usage: python3 build.py        writes NN-slug.svg beside this file
       python3 build.py -h     shows this text

Every sketch is a schematic in one small isometric toolkit, not a render.
Most show 10:08:22 so the reading can be compared between ideas.
"""
import math
import pathlib
import random
import sys

OUT = pathlib.Path(__file__).resolve().parent
BG = "#0f1420"
BRASS, STEEL, WATER, SAND = "#d9a441", "#9fb3c8", "#4fc3f7", "#e8c98a"
RED, GREEN, VIOLET, INK = "#ff6b5e", "#7bd389", "#b392f0", "#e8eef7"
MUTE, DARK, WOOD, STONE = "#7f8aa3", "#2a3347", "#b07a4a", "#aab0bc"
SUN = "#ffd166"
HA, MA, SA = 304.0, 48.0, 132.0          # hand angles for 10:08:22
UW, UP, NW = (0.9, -0.436, 0.0), (0.0, 0.0, 1.0), (0.436, 0.9, 0.0)


def cd(t):
    return math.cos(math.radians(t))


def sd(t):
    return math.sin(math.radians(t))


def shade(c, f):
    r, g, b = (int(c[i:i + 2], 16) for i in (1, 3, 5))
    if f <= 1:
        r, g, b = (int(v * f) for v in (r, g, b))
    else:
        r, g, b = (int(v + (255 - v) * min(f - 1, 1)) for v in (r, g, b))
    return f"#{r:02x}{g:02x}{b:02x}"


def add(a, b):
    return tuple(x + y for x, y in zip(a, b))


def mul(a, k):
    return tuple(x * k for x in a)


def at(o, u, v, a, b):
    return tuple(o[i] + u[i] * a + v[i] * b for i in range(3))


def q(a, z, n=0.0):
    """Point on the three-quarter-view wall: a along it, z up, n toward the viewer."""
    return (UW[0] * a + NW[0] * n, UW[1] * a + NW[1] * n, z)


def hd(theta, r):
    """Floor direction for a clock angle: 0 is away from the viewer, clockwise from above."""
    k = r / math.sqrt(2)
    return (k * (sd(theta) - cd(theta)), k * (-sd(theta) - cd(theta)))


def Hh(theta, r, z=0.0):
    x, y = hd(theta, r)
    return (x, y, z)


PL = {"xy": ((1, 0, 0), (0, 1, 0)), "xz": ((1, 0, 0), (0, 0, 1)),
      "yz": ((0, 1, 0), (0, 0, 1)), "w": (UW, UP)}
BACK = {"xy": (0, 0, -1), "xz": (0, -1, 0), "yz": (-1, 0, 0), "w": (-NW[0], -NW[1], 0)}
SEG = {"a": ((0, 2), (1, 2)), "b": ((1, 2), (1, 1)), "c": ((1, 1), (1, 0)), "d": ((0, 0), (1, 0)),
       "e": ((0, 0), (0, 1)), "f": ((0, 1), (0, 2)), "g": ((0, 1), (1, 1))}
DIG = {"0": "abcdef", "1": "bc", "2": "abged", "3": "abgcd", "4": "fgbc", "5": "afgcd",
       "6": "afgedc", "7": "abc", "8": "abcdefg", "9": "abcdfg"}
F3 = {"0": "111101101101111", "1": "010110010010111", "2": "111001111100111",
      "3": "111001111001111", "4": "101101111001001", "5": "111100111001111",
      "6": "111100111101111", "7": "111001001001001", "8": "111101111101111",
      "9": "111101111001111", ":": "000010000010000"}


def segs(text, o, u, v, w, h, gap):
    """Seven-segment strokes for text in the plane (o, u, v); returns (char, name, p, q)."""
    out, cx = [], 0.0
    for ch in text:
        if ch == ":":
            for yy in (0.6, 1.4):
                p = at(o, u, v, cx + w * 0.25, yy * h)
                out.append((ch, ":", p, at(p, u, v, 0, h * 0.12)))
            cx += w * 0.5 + gap
            continue
        for name in DIG[ch]:
            (x1, y1), (x2, y2) = SEG[name]
            out.append((ch, name, at(o, u, v, cx + x1 * w, y1 * h), at(o, u, v, cx + x2 * w, y2 * h)))
        cx += w + gap
    return out


def dots(text):
    """Lit cells of a 3x5 dot font, as (column, row) with row 0 at the top."""
    return [(i * 4 + k % 3, k // 3) for i, ch in enumerate(text) for k, b in enumerate(F3[ch]) if b == "1"]


class S:
    def __init__(s):
        s.e, s.g = [], {}
        s.view()

    def view(s, ox=240, oy=165, k=1.0):
        s.ox, s.oy, s.k = ox, oy, k

    def p(s, x, y, z=0.0):
        return (s.ox + (x - y) * 0.866 * s.k, s.oy + (x + y) * 0.5 * s.k - z * s.k)

    def _pts(s, pts):
        return " ".join(f"{a:.1f},{b:.1f}" for a, b in (s.p(*t) for t in pts))

    def raw(s, txt):
        s.e.append(txt)

    def poly(s, pts, fill, stroke=None, sw=1, op=1):
        s.e.append(f'<polygon points="{s._pts(pts)}" fill="{fill}" stroke="{stroke or "none"}" '
                   f'stroke-width="{sw}" stroke-linejoin="round" opacity="{op}"/>')

    def line(s, pts, col, sw=2, dash=None, op=1):
        d = f' stroke-dasharray="{dash}"' if dash else ""
        s.e.append(f'<polyline points="{s._pts(pts)}" fill="none" stroke="{col}" stroke-width="{sw}" '
                   f'stroke-linecap="round" stroke-linejoin="round" opacity="{op}"{d}/>')

    def box(s, x, y, z, dx, dy, dz, col, op=1):
        X, Y, Z = x + dx, y + dy, z + dz
        s.poly([(x, Y, z), (X, Y, z), (X, Y, Z), (x, Y, Z)], shade(col, 0.6), op=op)
        s.poly([(X, y, z), (X, Y, z), (X, Y, Z), (X, y, Z)], shade(col, 0.8), op=op)
        s.poly([(x, y, Z), (X, y, Z), (X, Y, Z), (x, Y, Z)], col, op=op)

    def wbox(s, a0, a1, z0, z1, n0, n1, col, op=1, stroke=None):
        """Box aligned to the three-quarter wall; n1 is the face toward the viewer."""
        s.poly([q(a1, z0, n0), q(a1, z0, n1), q(a1, z1, n1), q(a1, z1, n0)], shade(col, 0.6), op=op)
        s.poly([q(a0, z1, n0), q(a1, z1, n0), q(a1, z1, n1), q(a0, z1, n1)], shade(col, 1.15), op=op)
        s.poly([q(a0, z0, n1), q(a1, z0, n1), q(a1, z1, n1), q(a0, z1, n1)], col, stroke, op=op)

    def ring(s, c, r, plane="xy", fill="none", stroke=None, sw=1.5, teeth=0, depth=0.14,
             a0=0, a1=360, op=1, dash=None):
        u, v = PL[plane]
        n = max(48, teeth * 8)
        pts = []
        for i in range(n + 1):
            f = i / n
            rr = r * (1 - depth) if teeth and (f * teeth) % 1 >= 0.5 else r
            t = a0 + (a1 - a0) * f
            pts.append(s.p(*at(c, u, v, rr * cd(t), rr * sd(t))))
        d = "M" + " L".join(f"{a:.1f},{b:.1f}" for a, b in pts) + ("Z" if a1 - a0 >= 360 else "")
        da = f' stroke-dasharray="{dash}"' if dash else ""
        s.e.append(f'<path d="{d}" fill="{fill}" stroke="{stroke or "none"}" stroke-width="{sw}" '
                   f'stroke-linejoin="round" stroke-linecap="round" opacity="{op}"{da}/>')

    def gear(s, c, r, plane, teeth, col, th=4):
        u, v = PL[plane]
        s.ring(add(c, mul(BACK[plane], th)), r, plane, fill=shade(col, 0.45), teeth=teeth)
        s.ring(c, r, plane, fill=col, stroke=shade(col, 0.55), sw=0.8, teeth=teeth)
        s.ring(c, r * 0.58, plane, fill="#141b2b")
        for t in (20, 110, 200, 290):
            s.line([c, at(c, u, v, r * 0.62 * cd(t), r * 0.62 * sd(t))], col, max(1.5, r * 0.11))
        s.ring(c, r * 0.18, plane, fill=shade(col, 1.3))

    def cyl(s, x, y, z, r, h, col, op=1):
        cx, cy = s.p(x, y, z)
        tx, ty = s.p(x, y, z + h)
        rx, ry = r * 1.2247 * s.k, r * 0.7071 * s.k
        s.e.append(f'<path d="M{cx - rx:.1f},{cy:.1f} A{rx:.1f},{ry:.1f} 0 0 0 {cx + rx:.1f},{cy:.1f} '
                   f'L{tx + rx:.1f},{ty:.1f} L{tx - rx:.1f},{ty:.1f} Z" fill="{shade(col, 0.66)}" opacity="{op}"/>')
        s.e.append(f'<ellipse cx="{tx:.1f}" cy="{ty:.1f}" rx="{rx:.1f}" ry="{ry:.1f}" fill="{col}" opacity="{op}"/>')

    def _g(s, col):
        if col not in s.g:
            s.g[col] = f"g{len(s.g)}"
        return s.g[col]

    def ball(s, x, y, z, r, col, op=1):
        cx, cy = s.p(x, y, z)
        s.e.append(f'<circle cx="{cx:.1f}" cy="{cy:.1f}" r="{r * s.k:.1f}" fill="url(#{s._g(col)})" opacity="{op}"/>')

    def c2(s, cx, cy, r, fill, stroke=None, sw=1, op=1, dash=None):
        da = f' stroke-dasharray="{dash}"' if dash else ""
        s.e.append(f'<circle cx="{cx:.1f}" cy="{cy:.1f}" r="{r}" fill="{fill}" stroke="{stroke or "none"}" '
                   f'stroke-width="{sw}" opacity="{op}"{da}/>')

    def l2(s, x1, y1, x2, y2, col, sw=1, dash=None, op=1):
        da = f' stroke-dasharray="{dash}"' if dash else ""
        s.e.append(f'<line x1="{x1:.1f}" y1="{y1:.1f}" x2="{x2:.1f}" y2="{y2:.1f}" stroke="{col}" '
                   f'stroke-width="{sw}" stroke-linecap="round" opacity="{op}"{da}/>')

    def t(s, x, y, txt, col=MUTE, size=10.5, anchor="start", weight=400):
        s.e.append(f'<text x="{x:.1f}" y="{y:.1f}" fill="{col}" font-size="{size}" text-anchor="{anchor}" '
                   f'font-weight="{weight}">{txt}</text>')

    def t3(s, pt, txt, **kw):
        x, y = s.p(*pt)
        s.t(x, y, txt, **kw)

    def tp(s, o, u, v, txt, size, col=INK, anchor="middle", weight=700):
        """Text lying in the plane (o, u, v)."""
        ox, oy = s.p(*o)
        ux, uy = s.p(*add(o, u))
        vx, vy = s.p(*add(o, v))
        s.e.append(f'<text transform="matrix({ux - ox:.3f},{uy - oy:.3f},{ox - vx:.3f},{oy - vy:.3f},{ox:.1f},{oy:.1f})" '
                   f'fill="{col}" font-size="{size}" text-anchor="{anchor}" font-weight="{weight}">{txt}</text>')

    def note(s, x, y, txt, to=None, anchor="start", col=MUTE):
        s.t(x, y, txt, col=col, anchor=anchor)
        if to is None:
            return
        tx, ty = s.p(*to) if len(to) == 3 else to
        w = len(txt) * 5.5
        x0 = x if anchor == "start" else (x - w if anchor == "end" else x - w / 2)
        sx = x0 - 4 if tx < x0 + w / 2 else x0 + w + 4
        s.l2(sx, y - 3.5, tx, ty, MUTE, 0.8, op=0.8)
        s.c2(tx, ty, 1.8, MUTE)

    def arrow(s, x1, y1, x2, y2, bend=0.0, col="#c9d3e6", sw=1.3):
        mx, my = (x1 + x2) / 2, (y1 + y2) / 2
        dx, dy = x2 - x1, y2 - y1
        s.e.append(f'<path d="M{x1:.1f},{y1:.1f} Q{mx - dy * bend:.1f},{my + dx * bend:.1f} {x2:.1f},{y2:.1f}" '
                   f'fill="none" stroke="{col}" stroke-width="{sw}" marker-end="url(#ah)"/>')

    def hands(s, c, rh, rm, rs=None):
        z = c[2]
        s.line([c, add((c[0], c[1], 0), Hh(HA, rh, z))], INK, 4)
        s.line([c, add((c[0], c[1], 0), Hh(MA, rm, z))], INK, 2.5)
        if rs:
            s.line([c, add((c[0], c[1], 0), Hh(SA, rs, z))], RED, 1.2)

    def save(s, num, slug, title, reads):
        defs = ['<marker id="ah" viewBox="0 0 10 10" refX="8" refY="5" markerWidth="6" markerHeight="6" '
                'orient="auto"><path d="M0,0 L10,5 L0,10 z" fill="#c9d3e6"/></marker>']
        for col, gid in s.g.items():
            defs.append(f'<radialGradient id="{gid}" cx=".35" cy=".3" r=".8"><stop offset="0" stop-color="{shade(col, 1.55)}"/>'
                        f'<stop offset=".5" stop-color="{col}"/><stop offset="1" stop-color="{shade(col, 0.42)}"/></radialGradient>')
        head = (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 480 270" width="480" height="270" '
                f'font-family="Inter, \'Segoe UI\', \'DejaVu Sans\', sans-serif" role="img" aria-label="{title}">')
        body = [head, "<defs>" + "".join(defs) + "</defs>", f'<rect width="480" height="270" rx="14" fill="{BG}"/>']
        body += s.e
        body.append(f'<text x="16" y="24" fill="{INK}" font-size="12.5" font-weight="700">{num:02d}  {title}</text>')
        body.append(f'<text x="16" y="258" fill="{BRASS}" font-size="10.5">{reads}</text>')
        body.append("</svg>")
        (OUT / f"{num:02d}-{slug}.svg").write_text("\n".join(body) + "\n", encoding="utf-8")


# --------------------------------------------------------------- gears

def exploded(s):
    s.view(oy=208)
    R = 58

    def axis(z0, z1):
        s.line([(0, 0, z0), (0, 0, z1)], MUTE, 1, dash="2 4")

    s.cyl(0, 0, -6, R, 6, DARK)
    s.gear((-14, 8, 5), 30, "xy", 20, BRASS)
    axis(5, 38)
    s.gear((-24, -10, 38), 17, "xy", 12, shade(BRASS, 0.8))
    s.gear((16, -8, 38), 23, "xy", 16, BRASS)
    s.gear((10, 26, 38), 12, "xy", 10, shade(BRASS, 1.25))
    axis(38, 76)
    c = (-12, 4, 76)
    s.ring(c, 25, "xy", stroke=STEEL, sw=3.5)
    for t in (30, 150, 270):
        s.line([c, (c[0] + 25 * cd(t), c[1] + 25 * sd(t), 76)], STEEL, 2)
    for r in (5, 9, 13):
        s.ring(c, r, "xy", stroke=RED, sw=1)
    s.gear((26, -12, 76), 11, "xy", 15, STEEL, th=3)
    axis(76, 118)
    top = (0, 0, 118)
    s.ring(top, R, "xy", fill="#1b2438", stroke=INK, sw=1.5, op=0.93)
    for i in range(12):
        s.line([Hh(i * 30, 49, 118), Hh(i * 30, 55, 118)], INK, 2 if i % 3 == 0 else 1)
    s.hands(top, 28, 44, 48)
    s.note(352, 80, "dial and hands", to=Hh(90, R, 118))
    s.note(352, 128, "balance wheel", to=(26, -12, 76))
    s.note(352, 170, "going train", to=(16, -8, 38))
    s.note(352, 212, "mainspring barrel", to=(-14, 8, 5))
    s.note(128, 150, "layers drift apart,", anchor="end")
    s.note(128, 163, "then close on the hour", anchor="end")


def gimbal(s):
    s.view(oy=192)
    s.cyl(0, 0, 0, 58, 7, DARK)
    C = (0, 0, 98)
    for th in (90, 270):
        x, y = hd(th, 70)
        s.line([(x * 0.8, y * 0.8, 7), (x, y, 98)], STEEL, 3)
    s.ring(C, 70, "xy", stroke=STEEL, sw=4)
    s.ring(C, 56, "xz", stroke=BRASS, sw=4)
    s.ring(C, 42, "yz", stroke=VIOLET, sw=4)
    s.ring(C, 17, "w", stroke=INK, sw=2.5)
    s.line([at(C, UW, UP, -17, 0), at(C, UW, UP, 17, 0)], INK, 1.5)
    s.ball(*C, 5, RED)
    s.ball(*Hh(SA, 70, 98), 5.5, GREEN)
    cx, cy = 404, 196
    s.c2(cx, cy, 24, "#1b2438", stroke=INK, sw=1.2)
    s.l2(cx, cy, cx + 13 * sd(HA), cy - 13 * cd(HA), INK, 3)
    s.l2(cx, cy, cx + 20 * sd(MA), cy - 20 * cd(MA), INK, 1.8)
    s.t(cx, cy + 40, "hours, minutes", anchor="middle")
    s.arrow(150, 70, 178, 52, bend=-0.3)
    s.arrow(330, 126, 322, 150, bend=-0.3)
    s.note(352, 62, "three cages, three axes", to=at(C, (1, 0, 0), UP, 40, 40))
    s.note(120, 118, "balance at the centre", to=C, anchor="end")
    s.note(352, 110, "bead: seconds", to=Hh(SA, 70, 98))


def planetary(s):
    s.view(oy=142, k=0.85)
    c = (0, 0, 0)

    def pc(th, r):
        return at(c, UW, UP, r * sd(th), r * cd(th))

    s.ring(c, 104, "w", fill="#141b2b", stroke="#2a3550", sw=1)
    for i in range(12):
        s.line([pc(i * 30, 96), pc(i * 30, 103)], INK, 2 if i % 3 == 0 else 1)
    s.ring(c, 90, "w", fill="#1b2438", stroke=STEEL, sw=5)
    s.ring(c, 84, "w", stroke=shade(STEEL, 0.7), sw=1, teeth=48, depth=0.07)
    s.line([pc(HA, 52), pc(HA + 120, 52), pc(HA + 240, 52), pc(HA, 52)], INK, 1.5, op=0.6)
    for k in (1, 2, 0):
        s.gear(pc(HA + 120 * k, 52), 28, "w", 18, RED if k == 0 else shade(STEEL, 0.75), th=3)
    s.gear(c, 22, "w", 14, BRASS, th=3)
    s.ball(*pc(MA, 15), 4, GREEN)
    s.note(118, 62, "red planet: the hour", to=pc(HA, 52), anchor="end")
    s.note(364, 62, "sun-gear dot: minute", to=pc(MA, 15))
    s.note(364, 222, "ring gear, fixed", to=pc(135, 88))


def verge(s):
    s.view(oy=222)
    s.box(-60, -5, 0, 8, 10, 125, WOOD)
    s.line([(-52, 0, 62), (72, 0, 62)], STEEL, 3)
    s.ring((-34, 0, 62), 10, "yz", fill=shade(WOOD, 0.7), stroke=WOOD)
    s.ring((-18, 0, 62), 10, "yz", fill=WOOD, stroke=shade(WOOD, 0.6))
    s.line([(-26, 10, 62), (-26, 10, 26)], INK, 1)
    s.cyl(-26, 10, 8, 7, 18, STONE)
    s.gear((16, 0, 62), 27, "yz", 15, BRASS)
    s.box(52, -5, 0, 8, 10, 125, WOOD)
    s.box(-60, -5, 125, 120, 10, 7, WOOD)
    s.line([(34, 0, 34), (34, 0, 142)], STEEL, 2.5)
    for z in (50, 74):
        s.line([(34, 0, z), (25, 0, z)], STEEL, 3)
    a = add((34, 0, 0), Hh(62, 50, 142))
    b = add((34, 0, 0), Hh(242, 50, 142))
    s.line([a, b], STEEL, 3.5)
    s.ball(*a, 5.5, STONE)
    s.ball(*b, 5.5, STONE)
    d = (72, 0, 62)
    s.ring(d, 22, "yz", fill="#1b2438", stroke=INK, sw=1.5)
    for i in range(12):
        s.line([(72, -sd(i * 30) * 17, 62 + cd(i * 30) * 17), (72, -sd(i * 30) * 21, 62 + cd(i * 30) * 21)], INK, 1)
    s.line([d, (72, -sd(HA) * 15, 62 + cd(HA) * 15)], INK, 3.5)
    s.arrow(338, 66, 350, 92, bend=-0.35)
    s.arrow(200, 126, 190, 100, bend=-0.35)
    s.note(362, 60, "foliot bar swings", to=a)
    s.note(362, 150, "one hand: the hour", to=(72, 0, 84))
    s.note(120, 110, "crown wheel", to=(16, 0, 80), anchor="end")
    s.note(120, 205, "falling weight", to=(-26, 10, 18), anchor="end")


# --------------------------------------------------------------- pendulums

def wave(s):
    s.view(oy=190)
    Zb = 112
    for a in (-122, 122):
        s.line([q(a, 0), q(a, Zb)], STEEL, 3)
        s.line([q(a, 0, -18), q(a, 0, 18)], STEEL, 3)
    items = []
    for i in range(12):
        a, L = -104 + i * 19, 96 - i * 5
        ph = math.radians(26) * math.sin(i * 0.62 + 0.3)
        items.append((L * math.sin(ph), a, Zb - L * math.cos(ph), i))
    for n, a, z, i in sorted(items):
        s.line([q(a, Zb), q(a, z, n)], MUTE, 1)
        s.ball(*q(a, z, n), 6.5, BRASS if i < 10 else "#55627d")
    s.line([q(-126, Zb), q(126, Zb)], WOOD, 6)
    for j in range(60):
        x, y = s.p(*q(-118 + j * 4, Zb + 7))
        s.c2(x, y, 1.5, GREEN if j < 8 else "#3a4660")
    s.note(300, 56, "beads on the beam: minutes", to=q(-88, Zb + 7))
    s.note(196, 234, "10 lit bobs: the hour", to=q(-9, 41, 0))
    s.note(40, 234, "all realign every 60 s")


def foucault(s):
    s.view(oy=178, k=0.82)
    s.ring((0, 0, 0), 100, fill="#161d2e", stroke="#2a3550", sw=1)
    al = 24
    s.line([Hh(al, 88), Hh(al + 180, 88)], MUTE, 1, dash="3 4")
    pegs = []
    for j in range(60):
        th = j * 6
        pegs.append((sum(hd(th, 88)), th, th <= al or 180 <= th <= 180 + al))
    for _, th, down in sorted(pegs):
        if down:
            s.line([Hh(th, 88, 1), Hh(th, 99, 1)], RED, 2, op=0.85)
        else:
            s.line([Hh(th, 88), Hh(th, 88, 10)], INK, 1.6)
    for h in range(12):
        s.ball(*Hh(h * 30, 112, 3), 3.5, BRASS if 1 <= h <= 10 else "#3a4660")
    bob = Hh(al, 62, 16)
    s.ring(Hh(al, 62, 0.5), 9, fill="#000000", op=0.35)
    s.line([(0, 0, 160), bob], STEEL, 1)
    s.ball(*bob, 9, BRASS)
    s.note(372, 70, "swing plane turns", to=Hh(al, 88))
    s.t(372, 83, "half a turn an hour")
    s.note(108, 92, "fallen pegs: minutes", to=Hh(196, 95, 1), anchor="end")
    s.note(372, 222, "10 lamps: the hour", to=Hh(120, 112, 3))


def conical(s):
    s.view(oy=196, k=0.8)
    s.ring((0, 0, 0), 100, fill="#161d2e", stroke="#2a3550", sw=1)
    for r in (78, 92):
        s.ring((0, 0, 0), r, stroke="#33405c", sw=1)
    for i in range(12):
        s.line([Hh(i * 30, 58), Hh(i * 30, 67)], INK, 2 if i % 3 == 0 else 1)
    apex = (0, 0, 172)
    s.line([Hh(0, 98), apex], STEEL, 2.5)
    s.line([(0, 0, 0.5), Hh(SA, 60, 0.5)], RED, 1, dash="3 3")
    s.ring(Hh(SA, 60, 0.5), 8, fill="#000000", op=0.4)
    s.ball(*Hh(MA, 78, 4), 5, GREEN)
    s.ball(*Hh(HA, 92, 4), 5, BRASS)
    s.ring((0, 0, 48), 60, stroke=MUTE, sw=1, dash="2 4")
    s.line([apex, Hh(SA + 180, 60, 48)], MUTE, 0.8, dash="2 5")
    s.line([apex, Hh(SA, 60, 48)], INK, 1.2)
    s.ball(*Hh(SA, 60, 48), 8, RED)
    for th in (125, 235):
        s.line([Hh(th, 98), apex], STEEL, 2.5)
    s.note(366, 66, "one lap = 60 s", to=Hh(SA, 60, 110))
    s.note(366, 120, "minute bead", to=Hh(MA, 78, 4))
    s.note(366, 236, "shadow: seconds", to=Hh(SA, 60, 0.5))
    s.note(114, 120, "hour bead", to=Hh(HA, 92, 4), anchor="end")


# --------------------------------------------------------------- water and sand

def clepsydra(s):
    s.view(oy=222)

    def P(a):
        return (UW[0] * a, UW[1] * a)

    x, y = P(-98)
    for dx, dy in ((-14, -14), (14, -14), (-14, 14), (14, 14)):
        s.line([(x + dx, y + dy, 0), (x + dx, y + dy, 88)], WOOD, 3)
    s.cyl(x, y, 88, 24, 38, STONE)
    s.ring((x, y, 126.5), 21, fill=WATER)
    s.line([q(-76, 96), q(-52, 90)], STONE, 3)
    s.line([q(-52, 90), q(-52, 48)], WATER, 1.5, dash="1 5")
    x, y = P(-30)
    s.cyl(x, y, 0, 29, 44, WATER, op=0.8)
    s.cyl(x, y, 44, 15, 6, WOOD)
    s.cyl(x, y, 0, 31, 78, INK, op=0.1)
    s.ring((x, y, 78), 31, stroke=INK, sw=1, op=0.5)
    s.line([(x, y, 50), (x, y, 113)], STEEL, 2)
    s.line([(x, y, 113), q(40, 113)], INK, 2)
    s.ball(*q(42, 113), 3, RED)
    x, y = P(58)
    s.cyl(x, y, 0, 13, 140, shade(STONE, 1.2))
    for i in range(13):
        cx, cy = s.p(x, y, 20 + i * 110 / 12)
        s.l2(cx - 12, cy + 1, cx - 3, cy + 3.5, "#3a3f4a", 1.3)
        if i % 6 == 0:
            s.t(cx + 22, cy + 5, str(i), size=10)
    s.note(150, 50, "reservoir, kept full", to=(P(-98)[0], P(-98)[1], 126))
    s.note(350, 84, "pointer on the float", to=q(42, 113))
    s.note(20, 228, "one mark an hour;")
    s.note(20, 241, "drained at 12")


def timeflow(s):
    s.view(oy=216)
    s.line([q(-102, 0), q(-102, 160), q(126, 160), q(126, 0)], "#3a4660", 2)
    s.line([q(0, 128), q(-80, 154), q(-80, 150)], WATER, 1.2, op=0.5)
    s.line([q(0, 128), q(70, 138), q(70, 130)], WATER, 1.2, op=0.5)
    s.line([q(70, 138), q(108, 138), q(108, 130)], WATER, 1.2, op=0.5)
    s.ball(*q(0, 146), 12, WATER)
    s.line([q(0, 135), q(0, 128)], WATER, 2)
    s.line([q(0, 128), q(22, 62)], STEEL, 2)
    s.ball(*q(22, 62), 7, BRASS)
    for i in range(12):
        pt = q(-80, 20 + i * 11.5)
        if i < 10:
            s.ball(*pt, 5.6, WATER)
        else:
            px, py = s.p(*pt)
            s.c2(px, py, 5.6, "#141b2b", stroke=MUTE)
    x, y, _ = q(70, 0)
    for i in range(5):
        s.cyl(x, y, 18 + i * 24, 15, 10, WATER if i < 3 else "#2a3347")
    x, y, _ = q(108, 0)
    s.cyl(x, y, 18, 3.5, 88, WATER)
    s.cyl(x, y, 18, 4.5, 110, INK, op=0.15)
    s.t3(q(-80, -6), "hours", anchor="middle")
    s.t3(q(64, -8), "×10 min", anchor="middle")
    s.t3(q(110, -8), "min", anchor="middle")
    s.arrow(250, 160, 282, 164, bend=0.4)
    for i, line in enumerate(("pendulum doses", "the flow; full", "columns siphon", "empty")):
        s.note(392, 110 + i * 13, line)


def buckets(s):
    s.view(oy=196)

    def step(a, n, z, bit, label):
        x, y, _ = q(a, 0, n)
        s.box(x - 15, y - 11, z - 4, 30, 22, 4, "#2a3347")
        s.box(x - 9, y - 8, z, 18, 16, 15, WATER if bit else "#39445c")
        px, py = s.p(x, y, z - 4)
        s.t(px, py + 22, label, col=INK if bit else MUTE, size=10, anchor="middle", weight=700 if bit else 400)

    s.line([q(-150, 100, -30), q(-118, 100, -30), q(-118, 94, -30)], STEEL, 3)
    s.line([q(-118, 94, -30), q(-116, 84, -30)], WATER, 1.5, dash="1 4")
    for i, (wgt, bit) in enumerate(zip((1, 2, 4, 8, 16, 32), (0, 0, 0, 1, 0, 0))):
        step(-115 + i * 40, -30, 70 - i * 10, bit, str(wgt))
    s.line([q(98, 22, -30), q(98, 44, 38), q(-55, 44, 38)], WATER, 1, dash="2 4", op=0.6)
    for i, (wgt, bit) in enumerate(zip((1, 2, 4, 8), (0, 1, 0, 1))):
        step(-55 + i * 40, 38, 34 - i * 10, bit, str(wgt))
    s.note(128, 50, "one fill a minute")
    s.note(262, 70, "a full bucket tips into the next")
    s.note(372, 150, "minutes: 8")
    s.note(336, 226, "hours: 2 + 8")
    s.note(40, 150, "at 60 the carry")
    s.note(40, 163, "feeds the hour row")


def carousel(s):
    s.view(oy=128)
    c = (0, 0, 0)

    def pc(th, r):
        return at(c, UW, UP, r * sd(th), r * cd(th))

    def hg(cx, cy, top, bot, col, sw=1):
        w, h = 7, 11
        s.raw(f'<path d="M{cx - w:.1f},{cy - h:.1f} L{cx + w:.1f},{cy - h:.1f} L{cx:.1f},{cy:.1f} L{cx + w:.1f},{cy + h:.1f} '
              f'L{cx - w:.1f},{cy + h:.1f} L{cx:.1f},{cy:.1f} Z" fill="#1b2438" stroke="{col}" stroke-width="{sw}"/>')
        if bot:
            s.raw(f'<path d="M{cx - w * 0.85:.1f},{cy + h - 1:.1f} L{cx + w * 0.85:.1f},{cy + h - 1:.1f} '
                  f'L{cx:.1f},{cy + h - 1 - (h - 2) * bot:.1f} Z" fill="{SAND}"/>')
        if top:
            s.raw(f'<path d="M{cx - w * 0.8 * top:.1f},{cy - (h - 1) * top:.1f} L{cx + w * 0.8 * top:.1f},{cy - (h - 1) * top:.1f} '
                  f'L{cx:.1f},{cy - 1:.1f} Z" fill="{SAND}"/>')

    s.line([q(0, 0), q(-45, -92)], WOOD, 4)
    s.line([q(0, 0), q(45, -92)], WOOD, 4)
    s.ring(c, 68, "w", stroke=STEEL, sw=3)
    for h in range(12):
        s.line([c, pc(h * 30, 68)], "#3a4660", 1)
    s.ball(0, 0, 0, 5, STEEL)
    for h in range(1, 13):
        x, y = s.p(*pc(h * 30, 68))
        if h <= 10:
            hg(x, y, 0, 1, INK)
        elif h == 11:
            hg(x, y, 0.85, 0.3, BRASS, 1.8)
            s.l2(x, y, x, y + 8, SAND, 1)
        else:
            hg(x, y, 1, 0, INK)
        tx, ty = s.p(*pc(h * 30, 88))
        s.t(tx, ty + 4, str(h), size=9.5, anchor="middle", col=INK if h == 11 else MUTE)
    s.note(124, 70, "glass 11 is running", to=pc(330, 68), anchor="end")
    s.note(372, 96, "10 glasses spent", to=pc(90, 68))
    s.note(372, 196, "wheel indexes and")
    s.note(372, 209, "flips one an hour")


def sandtable(s):
    s.view(oy=150, k=0.88)
    s.box(-118, -68, -16, 236, 136, 16, WOOD)
    s.poly([(-110, -60, 0.5), (110, -60, 0.5), (110, 60, 0.5), (-110, 60, 0.5)], SAND)
    for k in range(-5, 6):
        s.line([(-108, k * 11, 0.6), (108, k * 11, 0.6)], shade(SAND, 0.92), 1)
    strokes = segs("10:08", (-84, 24, 0.8), (1, 0, 0), (0, -1, 0), 24, 22, 12)
    for _, _, a, b in strokes[:-2]:
        s.line([a, b], shade(SAND, 0.5), 4.5)
        s.line([a, b], shade(SAND, 0.72), 1.5)
    for _, _, a, b in strokes[-2:]:
        s.line([a, b], "#6b5a3a", 1.2, dash="2 3")
    end = strokes[-3][3]
    s.ball(end[0], end[1], 6, 5.5, STEEL)
    s.line([(-104, -58, 3), (-104, 58, 3)], STEEL, 3.5)
    s.note(330, 70, "ball follows a magnet", to=(end[0], end[1], 8))
    s.t(330, 83, "under the table")
    s.note(22, 70, "wiper bar levels the", to=(-104, -20, 3))
    s.t(22, 83, "sand before a rewrite")


def curtain(s):
    s.view(oy=208)
    s.poly([q(-116, 0, -20), q(116, 0, -20), q(116, 0, 22), q(-116, 0, 22)], shade(WATER, 0.3), stroke=shade(WATER, 0.7))
    for a in (-80, -30, 22, 70):
        s.ring(q(a, 0.5, 4), 6, stroke=WATER, sw=0.8, op=0.6)
    for c, r in dots("10:07"):
        z = 40 - r * 13
        if z > 5:
            s.ball(*q((c - 9) * 10.5, z), 3.4, WATER, op=0.35)
    s.line([q(-112, 142), q(112, 142)], STEEL, 8)
    for c in range(19):
        s.line([q((c - 9) * 10.5, 136), q((c - 9) * 10.5, 133)], "#55627d", 2)
    for c, r in dots("10:08"):
        a, z = (c - 9) * 10.5, 118 - r * 13
        s.line([q(a, z + 9), q(a, z + 2)], WATER, 1.2, op=0.5)
        s.ball(*q(a, z), 3.6, WATER)
    s.note(322, 62, "valve bar, 19 nozzles", to=q(96, 142))
    s.note(374, 156, "this minute", to=q(98, 92))
    s.note(374, 206, "last minute,", to=q(98, 27))
    s.t(374, 219, "still falling")


# --------------------------------------------------------------- balls and chain reactions

def congreve(s):
    s.view(oy=186, k=0.88)

    def zt(y):
        return 64 - 0.2 * y

    s.box(-92, -52, 0, 184, 104, 9, WOOD)
    for x in (-80, 80):
        s.line([(x, -50, 9), (x, -50, 104)], BRASS, 2.5)
    s.line([(-80, -50, 104), (80, -50, 104)], BRASS, 2.5)
    s.line([(-80, -50, 80), (80, -50, 80)], BRASS, 2.5)
    for x, th, lab in ((-42, HA, "h"), (0, MA, "min"), (42, 0, "s")):
        d = (x, -50, 92)
        s.ring(d, 11, "xz", fill="#1b2438", stroke=INK, sw=1.2)
        s.line([d, (x + sd(th) * 8, -50, 92 + cd(th) * 8)], INK, 2)
    s.box(-6, -6, 9, 12, 12, 48, STEEL)
    s.poly([(-85, 45, zt(45)), (85, 45, zt(45)), (85, 45, zt(45) - 4), (-85, 45, zt(45) - 4)], shade(BRASS, 0.5))
    s.poly([(85, -45, zt(-45)), (85, 45, zt(45)), (85, 45, zt(45) - 4), (85, -45, zt(-45) - 4)], shade(BRASS, 0.65))
    s.poly([(-85, -45, zt(-45)), (85, -45, zt(-45)), (85, 45, zt(45)), (-85, 45, zt(45))], "#3b3524", stroke=BRASS)
    pts = []
    for j in range(6):
        y = -38 + j * 15.2
        xs = (-78, 78) if j % 2 == 0 else (78, -78)
        pts += [(xs[0], y, zt(y) + 0.5), (xs[1], y, zt(y) + 0.5)]
    s.line(pts, shade(BRASS, 1.4), 1.3)
    s.ball(-20, -7.6, zt(-7.6) + 5, 5.5, STEEL)
    s.arrow(392, 150, 396, 182, bend=-0.4)
    s.note(196, 50, "h, min and s dials", to=(-42, -50, 103), anchor="end")
    s.note(40, 150, "ball zigzags down")
    s.note(40, 163, "for 30 s")
    s.note(318, 236, "then the table tips")
    s.note(318, 249, "and the hands step")


def railclock(s):
    s.view(oy=218)
    s.line([q(104, 8), q(104, 146)], "#3a4660", 3)
    for z0, n, col, lab in ((128, 3, GREEN, "minutes: 3"), (92, 1, BRASS, "×5 min: 1"), (56, 10, INK, "hours: 10")):
        s.line([q(-62, z0 + 3.1), q(100, z0 - 5)], STEEL, 2.5)
        for i in range(n):
            a = 93 - i * 11.5
            s.ball(*q(a, z0 - 0.05 * a + 5.5), 5.5, col)
        x, y = s.p(*q(104, z0 - 5))
        s.t(x + 10, y + 2, lab, col=INK)
    s.line([q(100, 30), q(-112, 16)], "#55627d", 2)
    for i in range(4):
        a = -100 + i * 11.5
        s.ball(*q(a, 16.8 + (a + 112) * 0.066 + 5.5), 5.5, "#8a94a8")
    c = q(-104, 76)
    s.ring(c, 44, "w", stroke=STEEL, sw=2)
    tip = at(c, UW, UP, 44 * sd(40), 44 * cd(40))
    s.line([c, tip], STEEL, 3)
    s.ball(*tip, 5.5, "#8a94a8")
    s.ball(*c, 4, STEEL)
    s.line([q(-90, 134), q(-62, 131.5)], STEEL, 2.5)
    s.note(60, 52, "arm lifts one ball a minute", to=tip)
    s.note(96, 238, "a full rail tips: one ball carries down, the rest run home")


def domino(s):
    s.view(oy=158, k=0.92)
    s.ring((0, 0, 0), 104, fill="#161d2e", stroke="#2a3550", sw=1)
    front = 22
    s.line([(0, 0, 1), Hh(front * 6 + 180, 92, 1)], STEEL, 2)
    s.ball(*Hh(front * 6 + 180, 92, 5), 4, STEEL)
    items = []
    for j in range(60):
        items.append((sum(hd(j * 6, 92)), "sec", j, (front - j) % 60))
        items.append((sum(hd(j * 6, 64)), "min", j, 0))
    for h in range(12):
        items.append((sum(hd(h * 30, 38)), "hr", h, 0))
    for _, kind, j, age in sorted(items):
        if kind == "sec":
            th = j * 6
            if age <= 2:
                s.line([Hh(th, 92), Hh(th + 2 + age, 92, 11 - age * 3)], RED, 3)
            elif age < 30:
                s.line([Hh(th, 92, 1.5), Hh(th + 5, 92, 2.5)], RED, 3, op=0.7)
            else:
                s.line([Hh(th, 92), Hh(th, 92, 13)], INK, 3)
        elif kind == "min":
            if j == 8:
                s.ball(*Hh(j * 6, 64, 4), 4.8, GREEN)
            else:
                x, y = s.p(*Hh(j * 6, 64, 1))
                s.c2(x, y, 1.4, "#4a5876")
        else:
            x, y = hd(j * 30, 38)
            s.box(x - 5, y - 5, 0, 10, 10, 10 if j == 10 else 4, BRASS if j == 10 else "#39445c")
    s.note(362, 232, "falling front: 22 s", to=Hh(SA, 92, 6))
    s.note(372, 84, "minute tile 08", to=Hh(48, 64, 4))
    s.note(116, 70, "hour block 10", to=Hh(300, 38, 10), anchor="end")
    s.note(104, 150, "reset arm", to=Hh(312, 92, 5), anchor="end")
    s.t(104, 163, "half a lap behind", anchor="end")


def rube(s):
    s.view(oy=200)
    s.line([q(-128, 122), q(-72, 98)], STEEL, 3)
    s.ball(*q(-112, 121), 6, BRASS)
    s.line([q(-72, 82), q(2, 82)], "#55627d", 2.5)
    for i in range(6):
        a = -62 + i * 10
        lean = (3 - i) * 4 if i < 3 else 0
        s.line([q(a, 82), q(a + lean, 99 - lean * 0.5)], INK, 3)
    s.poly([q(14, 50), q(34, 50), q(24, 62)], "#55627d")
    s.line([q(-2, 72), q(50, 52)], WOOD, 4)
    s.ball(*q(45, 60), 5, STEEL)
    s.line([q(66, 46), q(66, 128), q(132, 128), q(132, 102)], INK, 1)
    for a in (66, 132):
        px, py = s.p(*q(a, 128))
        s.c2(px, py, 4, "#141b2b", stroke=STEEL, sw=1.5)
    x, y, _ = q(66, 0)
    s.box(x - 8, y - 8, 30, 16, 16, 16, "#39445c")
    for a0, txt in ((80, "10"), (116, "08")):
        s.poly([q(a0, 58), q(a0 + 32, 58), q(a0 + 32, 102), q(a0, 102)], "#0a0d14", stroke="#2a3550")
        s.tp(q(a0 + 16, 72), UW, UP, txt, 21)
    s.poly([q(116, 92), q(148, 92), q(148, 100, 11), q(116, 100, 11)], "#232c44", stroke="#3a4660")
    for pt, lab in ((q(-98, 128), "0 s"), (q(-46, 108), "15 s"), (q(14, 84), "30 s"), (q(80, 26), "45 s"), (q(104, 44), "60 s: flap drops")):
        s.t3(pt, lab, col=BRASS, weight=700, size=10)
    s.arrow(350, 240, 104, 240, col=MUTE)
    s.note(120, 232, "the ball is lifted back and every piece re-arms")


def marbles(s):
    s.view(oy=148)
    s.poly([q(-112, 40), q(112, 40), q(112, 40, -10), q(-112, 40, -10)], "#2a3347")
    s.poly([q(112, -40), q(112, 40), q(112, 40, -10), q(112, -40, -10)], "#141b2b")
    s.poly([q(-112, -40), q(112, -40), q(112, 40), q(-112, 40)], "#1b2438", stroke="#2a3550")
    lit = set(dots("10:08"))
    for c in range(19):
        for r in range(5):
            pt = q((c - 9) * 11, (2 - r) * 13)
            if (c, r) in lit:
                s.ball(*pt, 4.8, BRASS)
            else:
                x, y = s.p(*pt)
                s.c2(x, y, 2, "#0b0f18")
    s.poly([q(-40, 80), q(40, 80), q(16, 48), q(-16, 48)], "#232c44", stroke=STEEL)
    for a, z in ((-14, 71), (0, 73), (14, 70), (-6, 61), (8, 62)):
        s.ball(*q(a, z), 4.8, shade(BRASS, 0.85))
    s.line([q(-116, -56), q(120, -64)], STEEL, 3)
    for a in (60, 74, 88, 102):
        s.ball(*q(a, -56 - (a + 116) * 0.034 + 5.5), 4.8, shade(BRASS, 0.85))
    s.line([q(124, -64), q(124, 86), q(44, 86)], "#55627d", 2, dash="4 3")
    s.arrow(398, 190, 398, 120, col=MUTE)
    s.note(52, 52, "gates under the hopper")
    s.note(52, 65, "route each marble")
    s.note(392, 206, "screw lift")
    s.note(30, 216, "trapdoors dump the")
    s.note(30, 229, "old minute")


# --------------------------------------------------------------- light, shadow and fire

def sundial(s):
    s.view(oy=182, k=0.9)
    s.cyl(0, 0, 0, 92, 8, STONE)
    Z = 8.4
    N = -35                                # north, turned so the gnomon is not edge-on
    for h in range(6, 19):
        s.line([Hh(N + (h - 12) * 15, 30, Z), Hh(N + (h - 12) * 15, 66, Z)], "#5b6270", 1.2)
    for h in (6, 9, 12, 15, 18):
        x, y = s.p(*Hh(N + (h - 12) * 15, 78, Z))
        s.t(x, y + 4, str(h), col="#3a3f4a", size=10, anchor="middle", weight=700)
    s.poly([Hh(N + 180, 18, Z), Hh(N, 58, Z), Hh(N - 28, 86, Z)], "#000000", op=0.5)
    apex = Hh(N, 58, 52)
    s.poly([Hh(N + 180, 18, Z), Hh(N, 58, Z), apex], BRASS, stroke=shade(BRASS, 0.6))
    ax, ay = s.p(*apex)
    s.c2(278, 40, 26, SUN, op=0.15)
    s.c2(278, 40, 12, SUN)
    s.l2(278, 40, ax, ay, SUN, 1, dash="3 4", op=0.6)
    s.raw(f'<path d="M168,60 Q290,-14 446,100" fill="none" stroke="{MUTE}" stroke-width="1" stroke-dasharray="2 5"/>')
    s.note(310, 36, "sun where it really is")
    s.note(388, 122, "its path today")
    s.note(16, 92, "shadow = hour hand", to=Hh(N - 28, 76, Z))
    s.note(20, 226, "no sun at night: the")
    s.note(20, 239, "moon takes over")


def shadowblocks(s):
    s.view(oy=172, k=0.86)
    random.seed(7)
    s.poly([(-115, -55, 0), (115, -55, 0), (115, 55, 0), (-115, 55, 0)], "#1e2944", stroke="#2f3b57")
    strokes = segs("10:08", (-52, 46, 0.5), (1, 0, 0), (0, -1, 0), 19, 16, 9)
    for _, _, a, b in strokes:
        s.line([a, b], "#070a12", 5)
    lamp = (245, 36)
    for pt in ((-56, 30, 0), (72, 30, 0)):
        x, y = s.p(*pt)
        s.l2(lamp[0], lamp[1], x, y, SUN, 1, dash="3 4", op=0.4)
    blocks = []
    for _ in range(26):
        x, y, z = (-30 + random.uniform(-24, 24), -25 + random.uniform(-24, 24), 62 + random.uniform(-18, 18))
        blocks.append((x + y, z, x, y, random.uniform(6, 13), shade(STEEL, random.uniform(0.6, 1.1))))
    for _, z, x, y, d, col in sorted(blocks):
        s.box(x, y, z, d, d, d, col)
    s.c2(lamp[0], lamp[1], 18, SUN, op=0.18)
    s.c2(lamp[0], lamp[1], 7, SUN)
    s.note(326, 96, "from the room: noise", to=(-12, -30, 62))
    s.note(346, 236, "in shadow: the time", to=(72, 30, 0))
    s.note(20, 222, "blocks reshuffle")
    s.note(20, 235, "every minute")


def anamorph(s):
    s.view(oy=160)
    random.seed(21)
    data = [(random.uniform(-60, 60), a, b) for _, _, a, b in segs("10:08", q(-98, -34), UW, UP, 30, 30, 14)]
    for _ in range(12):
        a0, z0 = random.uniform(-130, 110), random.choice((random.uniform(40, 60), random.uniform(-62, -46)))
        s.line([q(a0, z0), q(a0 + random.uniform(-14, 14), z0 + random.uniform(-10, 10))], MUTE, random.uniform(2, 5), op=0.35)
    for d, a, b in sorted(data, key=lambda t: t[0]):
        mx, my = s.p(*mul(add(a, b), 0.5))
        s.l2(mx, my, mx, 34, MUTE, 0.5, op=0.3)
    for d, a, b in sorted(data, key=lambda t: t[0]):
        s.line([a, b], shade(INK, 0.55 + (d + 60) / 120 * 0.45), 5 + d / 20)
    s.raw('<rect x="350" y="36" width="118" height="78" rx="8" fill="#141b2b" stroke="#2a3550"/>')
    s2 = S()
    s2.view(ox=406, oy=72, k=0.3)
    for d, a, b in data:
        off = add(mul(NW, d * 1.0), mul(UW, d * 0.6))
        s2.line([add(a, off), add(b, off)], shade(INK, 0.55 + (d + 60) / 120 * 0.45), 1.8)
    s.e += s2.e
    s.t(409, 127, "same shards, 30 s later", size=9.5, anchor="middle")
    s.note(60, 222, "shards hang at different depths and line up")
    s.note(60, 235, "from the drifting camera once a minute")


def candle(s):
    s.view(oy=212)
    zh = lambda h: 172 - 13.5 * h
    wax = zh(10.13)
    s.cyl(0, 0, 0, 48, 5, BRASS)
    balls = [(-162 + i * 36) for i in range(10)]
    for th in balls:
        if abs(th) < 90:
            s.ball(*Hh(th, 36, 9), 4.2, STEEL)
    for sign in (90, 270):
        s.line([Hh(sign, 13, wax), Hh(sign, 13, 167)], MUTE, 0.9, dash="2 4")
    s.ring((0, 0, 167), 13, stroke=MUTE, sw=0.9, dash="2 4")
    for h in range(1, 11):
        s.ring((0, 0, zh(h)), 13, stroke="#3a4660", sw=0.8, a0=-45, a1=135)
        if h % 2 == 0 and h < 10:
            s.t3(Hh(90, 24, zh(h) - 3), str(h), size=9)
    s.cyl(0, 0, 5, 13, wax - 5, "#efe6d0")
    for h in (11, 12):
        s.ring((0, 0, zh(h)), 13.3, stroke="#b8ad90", sw=1, a0=-45, a1=135)
        s.line([Hh(90, 11, zh(h)), Hh(90, 22, zh(h))], STEEL, 1.5)
        s.ball(*Hh(90, 24, zh(h)), 4.2, STEEL)
        s.t3(Hh(90, 39, zh(h) - 3), str(h), col=INK, size=9.5)
    fx, fy = s.p(0, 0, wax + 3)
    s.c2(fx, fy - 10, 34, "#ffb347", op=0.13)
    s.raw(f'<path d="M{fx:.1f},{fy - 24:.1f} C{fx + 9:.1f},{fy - 9:.1f} {fx + 7:.1f},{fy:.1f} {fx:.1f},{fy:.1f} '
          f'C{fx - 7:.1f},{fy:.1f} {fx - 9:.1f},{fy - 9:.1f} {fx:.1f},{fy - 24:.1f} Z" fill="#ffb347"/>')
    s.raw(f'<path d="M{fx:.1f},{fy - 14:.1f} C{fx + 4:.1f},{fy - 6:.1f} {fx + 3:.1f},{fy - 1:.1f} {fx:.1f},{fy - 1:.1f} '
          f'C{fx - 3:.1f},{fy - 1:.1f} {fx - 4:.1f},{fy - 6:.1f} {fx:.1f},{fy - 14:.1f} Z" fill="#fff3c4"/>')
    for th in balls:
        if abs(th) >= 90:
            s.ball(*Hh(th, 36, 9), 4.2, STEEL)
    s.note(318, 62, "ghost: wax burnt since 00:00", to=Hh(90, 13, 160))
    s.note(190, 150, "wax level: minutes", to=Hh(270, 13, wax), anchor="end")
    s.note(150, 226, "10 balls rung", to=Hh(234, 36, 9), anchor="end")
    s.note(336, 186, "pins 11 and 12", to=Hh(90, 52, zh(11)))
    s.t(336, 199, "still held in the wax")


# --------------------------------------------------------------- sky

def orrery(s):
    s.view(oy=160, k=0.92)
    s.ring((0, 0, 0), 122, fill="#131a2a", stroke="#2a3550", sw=1)
    for i in range(60):
        s.line([Hh(i * 6, 109 if i % 5 == 0 else 113), Hh(i * 6, 118)], INK if i % 5 == 0 else MUTE, 1.5 if i % 5 == 0 else 0.8)
    for r in (42, 72, 100):
        s.ring((0, 0, 0), r, stroke="#3a4660", sw=1, dash="2 4")
    bodies = [(HA, 42, 8, RED), (MA, 72, 9, WATER), (SA, 100, 4.5, INK)]
    for th, r, _, _ in bodies:
        s.line([(0, 0, 6), Hh(th, r, 6)], "#8a94a8", 1.2)
    for j in range(1, 9):
        s.ball(*Hh(SA - j * 5, 100, 6), 4.5 - j * 0.45, shade(INK, 0.9), op=1 - j * 0.11)

    def body(th, r, size, col):
        s.ball(*Hh(th, r, 6), size, col)
        if col == WATER:
            s.ring(Hh(th, r, 6), 15, stroke="#55627d", sw=0.8)
            s.ball(*add(Hh(th, r, 6), (10.6, 10.6, 0)), 3, STEEL)

    for th, r, size, col in bodies:
        if sum(hd(th, r)) < 0:
            body(th, r, size, col)
    cx, cy = s.p(0, 0, 8)
    s.c2(cx, cy, 26, SUN, op=0.15)
    s.ball(0, 0, 8, 13, "#ffc94d")
    for th, r, size, col in bodies:
        if sum(hd(th, r)) >= 0:
            body(th, r, size, col)
    x, y = s.p(*Hh(0, 128))
    s.t(x, y + 3, "12", col=INK, size=10, anchor="middle", weight=700)
    s.note(20, 52, "inner planet laps in 12 h", to=Hh(HA, 42, 6))
    s.note(326, 52, "blue planet laps hourly", to=Hh(MA, 72, 6))
    s.note(372, 240, "comet: 60 s lap", to=Hh(SA, 100, 6))


def globe(s):
    cx, cy, R, rx, ry = 232, 142, 76, 124, 36

    def rp(t, k=1.0):
        return (cx + rx * k * cd(t), cy + ry * k * sd(t))

    def ticks(front):
        for i in range(24):
            t = i * 15
            if (sd(t) > 0.01) == front:
                (x1, y1), (x2, y2) = rp(t), rp(t, 1.08)
                s.l2(x1, y1, x2, y2, INK if i % 6 == 0 else MUTE, 1.6 if i % 6 == 0 else 0.9)

    s.raw(f'<path d="M{cx - rx},{cy} A{rx},{ry} 0 0 1 {cx + rx},{cy}" fill="none" stroke="{STEEL}" stroke-width="3"/>')
    ticks(False)
    s.raw(f'<clipPath id="gl"><circle cx="{cx}" cy="{cy}" r="{R}"/></clipPath>')
    s.raw(f'<circle cx="{cx}" cy="{cy}" r="{R}" fill="url(#{s._g("#2f7fc2")})"/>')
    land = "".join(f'<ellipse cx="{cx + dx}" cy="{cy + dy}" rx="{a}" ry="{b}" transform="rotate({rot} {cx + dx} {cy + dy})"/>'
                   for dx, dy, a, b, rot in ((22, -32, 30, 17, -20), (40, 20, 13, 24, 15), (-30, -8, 20, 30, 10), (-6, 48, 18, 9, 0), (58, -8, 9, 14, 0)))
    s.raw(f'<g clip-path="url(#gl)" fill="#4f9d69">{land}</g>')
    s.raw(f'<path d="M{cx - R},{cy} A{R},{R * 0.29:.1f} 0 0 0 {cx + R},{cy}" fill="none" stroke="#ffffff" stroke-width="1" '
          f'stroke-dasharray="2 4" opacity=".35"/>')
    s.raw(f'<path d="M{cx},{cy - R} A{R},{R} 0 0 0 {cx},{cy + R} A20,{R} 0 0 0 {cx},{cy - R} Z" fill="#05070d" opacity=".66"/>')
    for dx, dy in ((-40, -20), (-52, 6), (-30, 30), (-18, -44), (-60, -30), (-24, 2)):
        s.c2(cx + dx, cy + dy, 1.2, SUN)
    px, py = cx + R * 0.96 * cd(28), cy + R * 0.29 * sd(28) - 17
    ex, ey = rp(28)
    s.l2(px, py, ex, ey, RED, 1.2, dash="3 3")
    s.c2(px, py, 3.6, RED)
    s.t(px - 4, py - 8, "home", col=INK, size=10, anchor="end", weight=700)
    s.raw(f'<path d="M{cx - rx},{cy} A{rx},{ry} 0 0 0 {cx + rx},{cy}" fill="none" stroke="{STEEL}" stroke-width="3"/>')
    ticks(True)
    for t, lab in ((0, "12"), (90, "6"), (180, "24"), (270, "18")):
        x, y = rp(t, 1.2)
        s.t(x, y + 4, lab, col=INK, size=10, anchor="middle", weight=700)
    for y in (96, 190):
        s.arrow(468, y, 404, y, col=SUN)
    s.t(436, 88, "sunlight", col=SUN, size=10, anchor="middle")
    s.note(300, 50, "globe turns once a day")
    s.note(300, 236, "the ring stays facing the sun")


def stardome(s):
    random.seed(25)
    s.raw('<ellipse cx="240" cy="224" rx="204" ry="26" fill="#121a2b" stroke="#2a3550"/>')
    s.raw('<path d="M36,224 A204,196 0 0 1 444,224" fill="none" stroke="#2a3550" stroke-dasharray="3 5"/>')
    n = 0
    while n < 70:
        x, y = random.uniform(50, 430), random.uniform(40, 210)
        if ((x - 240) / 204) ** 2 + ((224 - y) / 196) ** 2 < 0.9:
            s.c2(x, y, round(random.uniform(0.5, 1.3), 1), INK, op=round(random.uniform(0.35, 0.85), 2))
            n += 1
    P = (240, 116)
    s.c2(P[0], P[1], 64, "none", stroke="#3a4660", dash="2 4")
    for h in range(24):
        a = h * 15
        r1 = 58 if h % 6 == 0 else 61
        s.l2(P[0] - r1 * sd(a), P[1] - r1 * cd(a), P[0] - 66 * sd(a), P[1] - 66 * cd(a), INK if h % 6 == 0 else MUTE, 1.4 if h % 6 == 0 else 0.8)
        if h % 6 == 0:
            s.t(P[0] - 76 * sd(a), P[1] - 76 * cd(a) + 4, str(h), col=INK, size=10, anchor="middle", weight=700)
    ang = 22.133 * 15
    d = (-sd(ang), -cd(ang))
    pe = (d[1], -d[0])
    loc = [(52, 50), (46, 38), (48, 27), (51, 15), (62, 14), (60, 0), (48, 0)]
    pts = [(P[0] + r * d[0] + t * pe[0], P[1] + r * d[1] + t * pe[1]) for r, t in loc]
    s.l2(P[0], P[1], P[0] + 70 * d[0], P[1] + 70 * d[1], BRASS, 1.4, dash="4 3")
    for (x1, y1), (x2, y2) in zip(pts, pts[1:] + [pts[3]]):
        s.l2(x1, y1, x2, y2, STEEL, 1)
    for x, y in pts:
        s.c2(x, y, 2.6, INK)
    s.c2(P[0], P[1], 3.2, SUN)
    s.t(P[0] - 8, P[1] + 4, "Polaris", size=9.5, anchor="end")
    s.raw('<path d="M96,224 L96,208 L108,198 L120,208 L120,224 Z" fill="#070a12"/>')
    s.raw('<rect x="132" y="210" width="3" height="14" fill="#070a12"/><circle cx="133.5" cy="205" r="8" fill="#070a12"/>')
    s.arrow(168, 84, 160, 130, bend=0.25)
    s.note(332, 60, "Dubhe and Merak:", to=pts[5])
    s.t(332, 73, "the sky's hour hand")
    s.note(36, 150, "turns anticlockwise,")
    s.note(36, 163, "gaining 4 min a day")


# --------------------------------------------------------------- digit machines

def splitflap(s):
    s.view(oy=150)
    A0, A1 = -142, 76
    s.poly([q(A0, 50), q(A1, 50), q(A1, 50, -14), q(A0, 50, -14)], "#2a3347")
    s.poly([q(A1, -50), q(A1, 50), q(A1, 50, -14), q(A1, -50, -14)], "#1b2233")
    s.poly([q(A0, -50), q(A1, -50), q(A1, 50), q(A0, 50)], "#141a28", stroke="#2a3550")
    for a0, ch in ((-134, "1"), (-88, "0"), (-20, "0"), (26, "8")):
        s.poly([q(a0, -36), q(a0 + 42, -36), q(a0 + 42, 36), q(a0, 36)], "#0a0d14", stroke="#2a3550")
        s.tp(q(a0 + 21, -20), UW, UP, ch, 54)
        s.line([q(a0, 0), q(a0 + 42, 0)], "#141a28", 2)
    for z in (-12, 12):
        x, y = s.p(*q(-33, z))
        s.c2(x, y, 3, INK)
    s.poly([q(26, 0), q(68, 0), q(68, 16, 22), q(26, 16, 22)], "#1d2538", stroke="#3a4660")
    cx, cy = 412, 168
    for i in range(20):
        s.l2(cx + 8 * cd(i * 18), cy + 8 * sd(i * 18), cx + 30 * cd(i * 18), cy + 30 * sd(i * 18), MUTE, 0.8)
    s.c2(cx, cy, 30, "none", stroke=STEEL, sw=1.5)
    s.c2(cx, cy, 8, "#141b2b", stroke=STEEL)
    s.l2(cx - 8, cy, cx - 40, cy, INK, 2)
    ex, ey = s.p(*q(68, 0))
    s.l2(cx - 40, cy, ex, ey, MUTE, 0.8, dash="2 3")
    s.t(cx, cy + 46, "flaps on a drum", anchor="middle")
    s.note(292, 70, "a flap falls each minute", to=q(60, 12, 16))


def pins(s):
    s.view(oy=150, k=0.95)
    s.box(-110, -40, -10, 220, 80, 10, "#232c44")
    lit = set(dots("10:08"))
    cells = [(c, r) for c in range(-1, 20) for r in range(-1, 6)]
    for c, r in sorted(cells, key=lambda t: t[0] + t[1]):
        on = (c, r) in lit
        s.box((c - 9) * 10 - 4, (r - 2) * 10 - 4, 0, 8, 8, 17 if on else 3, VIOLET if on else "#39445c")
    s.arrow(60, 118, 108, 142, col=SUN)
    s.note(22, 106, "raking light", col=SUN)
    s.note(312, 70, "pins rise to form the digits")
    s.note(22, 216, "the relief casts its own")
    s.note(22, 229, "shadow, so no backlight")


def crew(s):
    s.view(oy=152)

    def fig(x, y):
        s.c2(x, y - 15, 3.2, INK)
        s.l2(x, y - 12, x, y - 4, INK, 1.6)
        s.l2(x, y - 4, x - 3, y, INK, 1.6)
        s.l2(x, y - 4, x + 3, y, INK, 1.6)
        s.l2(x - 4, y - 9, x + 4, y - 9, INK, 1.6)

    for a in range(-130, 111, 30):
        s.line([q(a, -58), q(a, 52)], "#33405c", 1)
    for z in (-58, -20, 16, 52):
        s.line([q(-130, z), q(110, z)], "#33405c", 1)
    s.line([q(-140, -58), q(120, -58)], "#55627d", 2)
    for i, z in enumerate((-55, -50, -45)):
        s.line([q(-128 + i * 4, z), q(-100 + i * 4, z)], shade(WOOD, 0.7 + i * 0.1), 5)
    for _, _, a, b in segs("10:0", q(-116, -36), UW, UP, 28, 36, 15):
        s.line([a, b], WOOD, 7)
    for _, name, a, b in segs("8", q(42, -36), UW, UP, 28, 36, 15):
        if name in "afgb":
            s.line([a, b], WOOD, 7)
        else:
            s.line([a, b], MUTE, 1.3, dash="3 3")
    s.line([q(96, -58), q(96, 86)], STEEL, 3)
    s.line([q(26, 86), q(114, 86)], STEEL, 3)
    s.line([q(96, 100), q(40, 86)], STEEL, 1)
    s.line([q(56, 86), q(56, 63)], INK, 1)
    s.line([q(44, 56), q(68, 62)], shade(WOOD, 1.2), 7)
    fig(*s.p(*q(80, -20)))
    x, y = s.p(*q(-12, -58))
    fig(x, y)
    s.l2(x - 12, y - 21, x + 14, y - 19, WOOD, 4)
    s.note(232, 52, "each minute takes 60 s to build")
    s.note(40, 240, "last minute's planks", to=q(-112, -50))
    s.note(372, 236, "missing planks", to=q(70, -18))


# --------------------------------------------------------------- living things and toys

def trains(s):
    s.view(oy=160, k=0.92)
    s.ring((0, 0, 0), 112, fill="#16201c", stroke="#2a3550", sw=1)
    for r in (96, 68, 40):
        for d in (-2.5, 2.5):
            s.ring((0, 0, 0), r + d, stroke="#6a7690", sw=1)
    for i in range(12):
        pt = Hh(i * 30, 106)
        s.line([pt, (pt[0], pt[1], 8)], INK if i % 3 == 0 else MUTE, 1.6)
    for i, lab in ((0, "12"), (3, "3"), (6, "6"), (9, "9")):
        x, y = s.p(*Hh(i * 30, 121))
        s.t(x, y + 4, lab, col=INK, size=10, anchor="middle", weight=700)
    items = []

    def car(x, y, col, engine):
        def draw():
            s.box(x - 5.5, y - 4.5, 1, 11, 9, 7, col)
            if engine:
                s.cyl(x, y, 8, 2, 4, "#141b2b")
        return draw

    def tree(x, y):
        def draw():
            s.line([(x, y, 0), (x, y, 8)], WOOD, 2)
            s.ball(x, y, 11, 5.5, "#4f9d69")
        return draw

    for th, r, n, col in ((HA, 40, 2, RED), (MA, 68, 4, GREEN), (SA, 96, 1, BRASS)):
        for j in range(n):
            x, y = hd(th - j * math.degrees(12.5 / r), r)
            items.append((x + y, car(x, y, shade(col, 1.25) if j == 0 else col, j == 0)))
    for th, r in ((200, 54), (95, 82), (262, 83), (20, 54)):
        x, y = hd(th, r)
        items.append((x + y, tree(x, y)))
    items.append((0, lambda: s.box(-10, -8, 0, 20, 16, 12, STONE)))
    for _, fn in sorted(items, key=lambda t: t[0]):
        fn()
    s.note(20, 52, "hour train: short and slow", to=Hh(HA, 40, 8))
    s.note(330, 52, "minute train", to=Hh(MA, 68, 8))
    s.note(372, 240, "express: seconds", to=Hh(SA, 96, 8))


def tree(s):
    s.view(oy=222)
    s.ring((0, 0, 0), 44, fill="#18251f", stroke="#2a3550", sw=1)
    br = []
    for h in range(1, 13):
        L = 58 - h * 2.6 if h <= 10 else (20 if h == 11 else 6)
        x, y = hd(h * 137.5, L)
        br.append((x + y, h, 24 + h * 10, x, y))

    def draw(h, zb, x, y):
        if h <= 10:
            s.line([(0, 0, zb), (x * 0.6, y * 0.6, zb + 7), (x, y, zb + 16)], WOOD, 2.6)
            s.ball(x, y, zb + 18, 11.5 - h * 0.35, shade(GREEN, 0.7 + 0.03 * h))
        elif h == 11:
            s.line([(0, 0, zb), (x, y, zb + 8)], WOOD, 2)
            s.ball(x, y, zb + 10, 4, GREEN)
            for f in (0.35, 0.55, 0.78):
                s.ball(x * f, y * f, zb + 8 * f + 3, 2, "#c9e8a8")
        else:
            s.ball(x, y, zb + 3, 2, "#c9e8a8")

    for _, h, zb, x, y in sorted(b for b in br if b[0] < 0):
        draw(h, zb, x, y)
    s.line([(0, 0, 0), (0, 0, 90)], WOOD, 9)
    s.line([(0, 0, 90), (0, 0, 150)], WOOD, 5)
    for _, h, zb, x, y in sorted(b for b in br if b[0] >= 0):
        draw(h, zb, x, y)
    b11 = br[10]
    b9 = br[8]
    s.note(318, 60, "newest branch: a leaf per", to=(b11[3], b11[4], b11[2] + 10))
    s.t(318, 73, "5 min, buds for the rest")
    s.note(118, 110, "one branch per hour", to=(b9[3], b9[4], b9[2] + 18), anchor="end")
    s.note(318, 210, "at 00:00 and 12:00 the")
    s.note(318, 223, "leaves fall and it regrows")


# --------------------------------------------------------------- the other 20

def walk(pts, d):
    """Split a polyline at distance d along it: (the part travelled, the rest)."""
    done = [pts[0]]
    for i in range(len(pts) - 1):
        a, b = pts[i], pts[i + 1]
        seg = math.dist(a, b)
        if d <= seg:
            m = tuple(a[j] + (b[j] - a[j]) * d / seg for j in range(len(a)))
            return done + [m], [m] + pts[i + 1:]
        done.append(b)
        d -= seg
    return done, [pts[-1]]


def house(s, x, y, z, dx, dy, dz, col, roof):
    s.box(x, y, z, dx, dy, dz, col)
    h, Z = dy * 0.45, z + dz
    s.poly([(x, y, Z), (x + dx, y, Z), (x + dx, y + dy / 2, Z + h), (x, y + dy / 2, Z + h)], shade(roof, 0.7))
    s.poly([(x + dx, y, Z), (x + dx, y + dy, Z), (x + dx, y + dy / 2, Z + h)], shade(col, 0.8))
    s.poly([(x, y + dy, Z), (x + dx, y + dy, Z), (x + dx, y + dy / 2, Z + h), (x, y + dy / 2, Z + h)], roof)
    s.poly([(x + dx * 0.3, y + dy, z + dz * 0.3), (x + dx * 0.6, y + dy, z + dz * 0.3),
            (x + dx * 0.6, y + dy, z + dz * 0.7), (x + dx * 0.3, y + dy, z + dz * 0.7)], SUN, op=0.85)


def cradle(s):
    s.view(oy=140)
    Zb, L = 72, 58
    s.wbox(-100, 100, -62, -30, -24, 24, "#232c44")
    for a0, txt in ((-74, "10"), (14, "08")):
        s.poly([q(a0, -57, 24), q(a0 + 60, -57, 24), q(a0 + 60, -35, 24), q(a0, -35, 24)],
               "#0a0d14", stroke="#3a4660")
        s.tp(q(a0 + 30, -53, 24), UW, UP, txt, 19)

    def side(n):
        for a in (-78, 78):
            s.line([q(a, -30, n), q(a, Zb, n)], STEEL, 3)
        s.line([q(-78, Zb, n), q(78, Zb, n)], STEEL, 3)

    side(-16)
    ph = math.radians(32)
    for i in range(3):
        x, y = s.p(*q(-27.5 + i * 11 - L * math.sin(ph), Zb - L * math.cos(ph)))
        s.c2(x, y, 6.2, "none", stroke=MUTE, sw=0.9, op=0.7, dash="2 3")
    for i in range(6):
        a0 = -27.5 + i * 11
        a, z = (a0 + L * math.sin(ph), Zb - L * math.cos(ph)) if i >= 3 else (a0, Zb - L)
        s.line([q(a0, Zb, -16), q(a, z)], MUTE, 0.8)
        s.ball(*q(a, z), 6.2, STEEL if i < 3 else BRASS)
        s.line([q(a0, Zb, 16), q(a, z)], MUTE, 0.8)
    side(16)
    s.arrow(300, 143, 258, 139, bend=-0.25)
    s.note(330, 64, "3 balls swing: 20 to 29 s", to=q(58.2, 22.8))
    s.note(24, 84, "one click a second", to=q(-27.5, 14))
    s.note(24, 110, "then 3 leave this side", to=q(-64, 23))
    s.note(374, 186, "hour and minute", to=q(74, -46, 24))
    s.t(374, 199, "drums in the base")


def metronomes(s):
    s.view(oy=150)
    s.box(-112, -50, -4, 224, 100, 4, "#1b2233")
    cells = [(c, r) for c in range(12) for r in range(5)]
    for c, r in sorted(cells, key=lambda t: t[0] + t[1]):
        x, y, k = (c - 5.5) * 18, (r - 2) * 18, c * 5 + (4 - r)
        col = BRASS if c < 10 else "#55627d"
        b, e, h = 5.5, 1.5, 20
        s.poly([(x - b, y + b, 0), (x + b, y + b, 0), (x + e, y + e, h), (x - e, y + e, h)], shade(col, 0.5))
        s.poly([(x + b, y - b, 0), (x + b, y + b, 0), (x + e, y + e, h), (x + e, y - e, h)], shade(col, 0.75))
        ph = math.radians(32) * math.sin(k * 0.37 + 0.4)
        px, py, pz = x + 3, y + 3, 5
        dx, dz = 0.707 * math.sin(ph), math.cos(ph)
        s.line([(px, py, pz), (px + 24 * dx, py - 24 * dx, pz + 24 * dz)], INK, 1)
        s.ball(px + 15 * dx, py - 15 * dx, pz + 15 * dz, 2.4, GREEN if k < 8 else "#8a94a8")
    s.note(318, 58, "10 brass columns: the hour", to=(63, -36, 20))
    s.note(24, 60, "8 green weights: minutes", to=(-96, 3, 21))
    s.note(24, 222, "every arm is back in step at :00")


def galton(s):
    s.view(oy=142)
    s.wbox(-74, 74, -74, 84, -6, 0, "#161d2e", stroke="#2a3550")
    for a0, txt in ((-70, "10"), (44, "08")):
        s.poly([q(a0, 62, 0.4), q(a0 + 26, 62, 0.4), q(a0 + 26, 79, 0.4), q(a0, 79, 0.4)],
               "#0a0d14", stroke="#3a4660")
        s.tp(q(a0 + 13, 65.5, 0.4), UW, UP, txt, 13)
    s.line([q(-30, 80), q(-4, 62), q(-4, 57)], STEEL, 1.5)
    s.line([q(30, 80), q(4, 62), q(4, 57)], STEEL, 1.5)
    for a, z in ((-12, 76), (-4, 77), (5, 76), (13, 77), (-7, 70), (1, 70), (8, 71), (0, 64)):
        s.ball(*q(a, z, 1), 2.8, BRASS)
    for r in range(7):
        for i in range(r + 1):
            x, y = s.p(*q((i - r / 2) * 14, 50 - r * 11, 1))
            s.c2(x, y, 1.7, STEEL)
    s.line([q(0, 57), q(0, 53), q(-7, 42), q(0, 31), q(-7, 20)], MUTE, 0.9, dash="2 3")
    s.ball(*q(-7, 18, 1), 2.8, RED)
    for j in range(9):
        s.line([q((j - 4) * 14, -70), q((j - 4) * 14, -26)], "#3a4660", 1.2)
    s.line([q(-56, -70), q(56, -70)], "#3a4660", 1.5)
    for j, n in enumerate((0, 1, 3, 5, 6, 4, 2, 1)):
        for m in range(n):
            s.ball(*q((j - 3.5) * 14, -66.5 + m * 6.2, 1), 2.8, BRASS)
    s.arrow(340, 92, 340, 186, bend=-0.3)
    s.note(378, 128, "the board turns")
    s.note(378, 141, "over on the")
    s.note(378, 154, "minute")
    s.note(20, 66, "hour and minute wheels", to=q(-70, 70))
    s.note(20, 120, "one ball a second", to=q(-7, 18, 1))
    s.note(20, 200, "22 balls down: 22 s", to=q(-21, -62, 1))


def spirals(s):
    s.view(oy=205)
    H, R = 126, 20
    for c, turns, f, col, name, end in ((-95, 6, (10 + 8.37 / 60) / 12, BRASS, "hours", "12"),
                                         (0, 5, 8.37 / 60, GREEN, "minutes", "60"),
                                         (95, 3, 22 / 60, RED, "seconds", "60")):
        cx, cy = c * 0.707, -c * 0.707
        x0, y0 = s.p(cx, cy, 0)
        s.cyl(cx, cy, 0, 25, 4, "#232c44")

        def hp(g):
            th = math.radians(g * turns * 360 + 40)
            return ((cx + R * math.cos(th), cy + R * math.sin(th), 4 + H * (1 - g)),
                    math.cos(th) + math.sin(th) > 0)

        runs, n = [], turns * 40
        for i in range(n + 1):
            pt, front = hp(i / n)
            if runs and runs[-1][0] == front:
                runs[-1][1].append(pt)
            else:
                runs.append((front, ([runs[-1][1][-1]] if runs else []) + [pt]))
        for front, pts in runs:
            if not front:
                s.line(pts, "#55627d", 1.6, op=0.7)
        s.line([(cx, cy, 4), (cx, cy, H + 12)], STEEL, 3)
        for front, pts in runs:
            if front:
                s.line(pts, INK, 2)
        pt, _ = hp(f)
        s.ball(pt[0], pt[1], pt[2] + 4, 5, col)
        rx, top = x0 + 36, y0 - 4 - H
        s.l2(rx, y0 - 4, rx, top, MUTE, 1)
        for j in range(7):
            s.l2(rx, top + j * H / 6, rx + 4, top + j * H / 6, MUTE, 1)
        s.t(rx + 7, top + 3, "0", size=9)
        s.t(rx + 7, y0 - 1, end, size=9)
        yl = y0 - 4 - H * (1 - f)
        s.l2(x0, yl, rx, yl, col, 0.9, dash="2 3")
        s.c2(rx, yl, 2.2, col)
        s.arrow(x0 - 34, y0 - 8, x0 - 34, top + 6, col=MUTE, sw=1)
        s.t(x0, y0 + 31, name, anchor="middle")
    s.note(24, 46, "a marble takes its whole period to roll down; a lift returns it")


def incense(s):
    s.view(oy=160)
    s.box(-78, -62, 0, 156, 124, 8, shade(WOOD, 0.5))
    s.poly([(-72, -56, 8.2), (72, -56, 8.2), (72, 56, 8.2), (-72, 56, 8.2)], "#645f56")
    pts = []
    for r in range(6):
        xs = (-62, 62) if r % 2 == 0 else (62, -62)
        pts += [(xs[0], -45 + r * 18, 8.4), (xs[1], -45 + r * 18, 8.4)]
    total = 6 * 124 + 5 * 18
    burnt, rest = walk(pts, total * (10 + 8.37 / 60) / 12)
    s.line(rest, "#2b1e15", 4)
    s.line(burnt, "#e9e5db", 2.2)
    for h in range(13):
        x, y, z = walk(pts, total * h / 12)[0][-1]
        s.line([(x, y, z), (x, y, z + (11 if h % 3 == 0 else 7))], BRASS, 1.8)
        if h % 3 == 0:
            s.t3((x, y, z + 14), str(h), size=9, anchor="middle", col=INK)
    ex, ey, ez = burnt[-1]
    cx, cy = s.p(ex, ey, ez)
    s.c2(cx, cy, 8, SUN, op=0.3)
    s.ball(ex, ey, ez + 1, 3, RED)
    s.line([(ex + 3 * math.sin(i * 1.3), ey, ez + 4 + i * 9) for i in range(8)], INK, 1, op=0.45)
    s.note(318, 60, "pale ash: the day so far", to=(20, -45, 8.4))
    s.note(24, 204, "unburnt incense", to=(-30, 45, 8.4))
    s.note(318, 226, "ember, just past peg 10", to=(ex, ey, ez + 1))


def ice(s):
    s.view(oy=186)
    s.box(-46, -46, 0, 92, 92, 6, "#232c44")
    for x, y in ((-40, -40), (40, -40), (-40, 40)):
        s.line([(x, y, 6), (x, y, 72)], STEEL, 2.5)
    toks = [(-30, -22), (-12, -30), (8, -26), (26, -14), (-24, -4), (-6, -10), (14, 2), (-16, 16), (4, 20), (24, 22)]
    for x, y in sorted(toks, key=sum):
        s.ball(x, y, 10, 4.5, BRASS)
    for x, y in ((-8, 10), (12, -4), (2, 16)):
        s.line([(x, y, 70), (x, y, 14)], WATER, 1.2, dash="1 6")
    s.poly([(-40, -40, 72), (40, -40, 72), (40, 40, 72), (-40, 40, 72)], "#1b2233", stroke=STEEL, op=0.6)
    for x in range(-30, 31, 12):
        s.line([(x, -40, 72), (x, 40, 72)], STEEL, 0.8, op=0.6)
    s.line([(-26, -26, 122), (26, -26, 122), (26, 26, 122), (-26, 26, 122), (-26, -26, 122)], MUTE, 0.9, dash="3 3")
    for x, y in ((26, -26), (26, 26), (-26, 26)):
        s.line([(x, y, 72), (x, y, 122)], MUTE, 0.9, dash="3 3")
    s.ball(-5, 4, 84, 4.5, BRASS)
    s.ball(8, -6, 91, 4.5, BRASS)
    s.box(-19, -19, 72, 38, 38, 26, "#bfe6f7", op=0.5)
    s.line([(40, 0, 70), (70, -10, 52)], STEEL, 2)
    s.line([(70, -10, 52), (70, -10, 8)], WATER, 1.2, dash="1 6")
    s.cyl(70, -10, 0, 9, 6.5, WATER)
    s.cyl(70, -10, 0, 9, 46, INK, op=0.13)
    s.ring((70, -10, 46), 9, stroke=INK, sw=0.8, op=0.5)
    gx, gy = s.p(70, -10, 0)
    for j in range(7):
        s.l2(gx + 12, gy - j * 46 / 6, gx + 16, gy - j * 46 / 6, MUTE, 0.8)
    s.t(gx + 19, gy - 43, "60", size=9)
    s.t(gx + 19, gy + 3, "0", size=9)
    s.note(336, 62, "the block at 00:00", to=(26, -26, 122))
    s.note(336, 100, "2 tokens still frozen", to=(8, -6, 91))
    s.note(350, 150, "meltwater glass:", to=(70, -10, 40))
    s.t(350, 163, "8 of 60 min")
    s.note(24, 196, "10 tokens in the tray:", to=(-24, -4, 10))
    s.t(24, 209, "the hour")


def lava(s):
    s.view(oy=138)
    rnd = random.Random(37)
    hot = "#ff7a3c"
    s.wbox(-110, 110, -60, -48, -13, 13, "#232c44")
    s.wbox(-104, 104, -48, 60, -10, 10, "#231735", stroke="#3a4660")
    s.line([q(-102, -46.5, 10), q(102, -46.5, 10)], SUN, 2.5, op=0.7)
    for _ in range(16):
        s.ball(*q(rnd.uniform(-92, 92), rnd.uniform(-38, -8), 10), rnd.uniform(3, 8.5), hot, op=0.9)
    for c, r in dots("10:08"):
        s.ball(*q((c - 9) * 9.6 + rnd.uniform(-1, 1), 46 - r * 9 + rnd.uniform(-1, 1), 10),
               rnd.uniform(5.8, 6.8), hot)
    s.wbox(-110, 110, 60, 65, -13, 13, "#232c44")
    for i, line in enumerate(("blobs rise,", "merge into", "the digits,", "then sink")):
        s.note(384, 110 + i * 13, line)
    s.note(20, 216, "a lamp in the base heats the wax", to=q(-60, -47, 10))


def ferro(s):
    s.view(oy=138)
    inky = "#05070b"
    s.wbox(-110, 110, -60, -48, -13, 13, "#232c44")
    s.wbox(-104, 104, -48, 60, -10, 10, "#b8c2d4")

    def spikes(p3, q3, n, size):
        (x1, y1), (x2, y2) = s.p(*p3), s.p(*q3)
        ln = math.hypot(x2 - x1, y2 - y1) or 1
        ux, uy = (x2 - x1) / ln, (y2 - y1) / ln
        for i in range(n):
            bx, by = x1 + (x2 - x1) * (i + 0.5) / n, y1 + (y2 - y1) * (i + 0.5) / n
            for sg in (1, -1):
                s.raw(f'<polygon points="{bx - ux * 2.4:.1f},{by - uy * 2.4:.1f} {bx + ux * 2.4:.1f},{by + uy * 2.4:.1f} '
                      f'{bx - uy * size * sg:.1f},{by + ux * size * sg:.1f}" fill="{inky}"/>')

    for _, name, a, b in segs("10:08", q(-78, -14, 10), UW, UP, 24, 28, 12):
        if name == ":":
            x, y = s.p(*a)
            s.c2(x, y, 4, inky)
        else:
            s.line([a, b], inky, 7)
            spikes(a, b, 4, 6)
    s.poly([q(-104, -48, 10), q(104, -48, 10), q(104, -41, 10), q(-104, -41, 10)], inky)
    spikes(q(-100, -41, 10), q(100, -41, 10), 30, 5)
    s.wbox(-110, 110, 60, 65, -13, 13, "#232c44")
    cx, cy = 424, 112
    on = {(0, 1), (1, 1), (2, 1), (3, 1), (3, 2), (3, 3), (0, 3), (1, 3), (2, 3)}
    for c in range(4):
        for r in range(5):
            s.c2(cx - 16.5 + c * 11, cy - 22 + r * 11, 4, BRASS if (c, r) in on else "#232c44", stroke=STEEL, sw=0.8)
    ex, ey = s.p(*q(104, 10, 0))
    s.l2(cx - 24, cy, ex, ey, MUTE, 0.8, dash="2 3")
    s.t(cx, cy + 48, "coils behind", anchor="middle")
    s.t(cx, cy + 61, "the glass", anchor="middle")
    s.note(20, 216, "spare fluid waits in the sump", to=q(-60, -44, 10))


def bamboo(s):
    s.view(ox=205, oy=160, k=0.95)
    cane = "#7fae5b"
    s.ring((0, 0, 0), 84, fill="#12324a", stroke="#2a3550", sw=1)
    for r in (40, 64):
        s.ring((0, 0, 0.2), r, stroke="#2f5f80", sw=0.8, dash="2 5")
    for _, i in sorted((sum(hd(i * 30, 96)), i) for i in range(12)):
        s.ball(*Hh(i * 30, 96, 3), 6.5 if i % 3 == 0 else 5, STONE if i % 3 == 0 else "#6f7788")
    for i, lab in ((0, "12"), (3, "3"), (6, "6"), (9, "9")):
        x, y = s.p(*Hh(i * 30, 114))
        s.t(x, y + 4, lab, col=INK, size=10, anchor="middle", weight=700)
    kx, ky = hd(MA, 64)
    tx, ty = hd(MA - 14, 64)
    s.ring((kx, ky, 0.3), 10, stroke=INK, sw=0.6, op=0.4)
    s.line([(tx, ty, 0.5), (kx, ky, 0.5)], "#ff8a3d", 4)
    s.ball(kx, ky, 1, 3.5, "#ff8a3d")
    lx, ly = hd(HA, 40)
    px, py = s.p(lx, ly, 6)
    s.c2(px, py, 13, SUN, op=0.18)
    s.box(lx - 4, ly - 4, 1, 8, 8, 9, SUN)
    D = (0.707, -0.707, 0)
    T = mul(D, 168)
    tau = math.radians(24)
    ax = (D[0] * math.cos(tau), D[1] * math.cos(tau), math.sin(tau))
    piv = (T[0], T[1], 30)
    mouth, tail = add(piv, mul(ax, 26)), add(piv, mul(ax, -34))
    s.box(T[0] - 33 * D[0] - 6, T[1] - 33 * D[1] - 6, 0, 12, 12, 4, "#6f7788")
    s.line([T, piv], WOOD, 3.5)
    s.line([tail, mouth], cane, 7)
    sp0, sp1 = add(T, (D[0] * 46, D[1] * 46, 60)), add(T, (D[0] * 30, D[1] * 30, 51))
    s.line([add(T, mul(D, 46)), sp0], WOOD, 3)
    s.line([sp0, sp1], cane, 4)
    s.line([sp1, mouth], WATER, 1.3, dash="1 4")
    s.note(24, 70, "lantern: once round in 12 h", to=(lx, ly, 10))
    s.note(214, 44, "koi: one lap an hour", to=(kx, ky, 1))
    s.note(350, 70, "fills for 60 s,", to=mouth)
    s.t(350, 83, "tips and knocks")
    s.note(24, 232, "12 hour stones", to=Hh(210, 96, 3))


def harbour(s):
    s.view(oy=165)
    s.box(-100, -56, 0, 200, 40, 36, "#6b7385")
    house(s, -88, -50, 36, 30, 24, 16, WOOD, shade(RED, 0.8))
    house(s, -30, -48, 36, 26, 22, 14, "#8a93a6", "#55627d")
    s.box(52, -50, 36, 20, 20, 44, "#8a93a6")
    apex = (62, -40, 96)
    s.poly([(72, -50, 80), (72, -30, 80), apex], shade(RED, 0.55))
    s.poly([(52, -30, 80), (72, -30, 80), apex], shade(RED, 0.8))
    s.ring((62, -29.8, 64), 8, "xz", fill=INK)
    s.line([(62, -29.7, 64), (62 + 4.5 * sd(HA), -29.7, 64 + 4.5 * cd(HA))], "#141b2b", 1.8)
    s.line([(62, -29.7, 64), (62 + 7 * sd(MA), -29.7, 64 + 7 * cd(MA))], "#141b2b", 1.1)
    s.line([(-100, -16, 31), (100, -16, 31)], INK, 0.9, dash="4 4", op=0.6)
    s.line([(-60, -16, 0), (-60, -16, 36)], INK, 2.5)
    for j in range(7):
        s.line([(-60, -16, j * 6), (-53, -16, j * 6)], INK, 1)
    s.box(-100, -16, 0, 200, 60, 22, WATER, op=0.55)

    def boat(x, y, col):
        s.line([(x + 2, y, 26), (x - 2, -16, 37)], MUTE, 0.8)
        s.box(x, y, 21, 24, 9, 5, col)
        s.line([(x + 12, y + 4.5, 26), (x + 12, y + 4.5, 50)], INK, 1.2)
        s.poly([(x + 12, y + 4.5, 29), (x + 12, y + 4.5, 49), (x + 23, y + 4.5, 29)], INK, op=0.85)

    boat(-44, 2, WOOD)
    boat(26, 22, RED)
    s.note(352, 84, "harbour clock: 10:08", to=(62, -29.8, 64))
    s.note(24, 70, "dashed: high water", to=(-90, -16, 31))
    s.note(24, 206, "tide staff: the real tide", to=(-60, -16, 28))
    s.t(24, 219, "for a chosen port")
    s.note(356, 232, "boats ride the tide", to=(38, 26.5, 32))


def armillary(s):
    s.view(oy=128)
    R = 68
    b, e = math.radians(50), math.radians(26.6)
    PL["eq"] = ((1, 0, 0), (0, math.cos(b), -math.sin(b)))
    PL["ecl"] = ((1, 0, 0), (0, math.cos(e), -math.sin(e)))
    rings = (("xy", R, STEEL, 2.5), ("yz", R, BRASS, 3), ("eq", R * 0.9, BRASS, 3.5),
             ("ecl", R * 0.78, shade(BRASS, 0.75), 2))

    def span(pl):
        (ux, uy, _), (vx, vy, _) = PL[pl]
        return math.degrees(math.atan2(vx + vy, ux + uy)) - 90

    def on(pl, r, t):
        u, v = PL[pl]
        return at((0, 0, 0), u, v, r * cd(t), r * sd(t))

    s.cyl(0, 0, -R - 22, 20, 5, "#232c44")
    s.line([(0, 0, -R - 17), (0, 0, -R)], BRASS, 4)
    for pl, r, col, sw in rings:
        s.ring((0, 0, 0), r, pl, stroke=shade(col, 0.5), sw=sw, a0=span(pl) + 180, a1=span(pl) + 360)
    axis = (0, math.sin(b), math.cos(b))
    s.line([mul(axis, -R), mul(axis, R)], STEEL, 1.5)
    s.ball(0, 0, 0, 9, WATER)
    for pl, r, col, sw in rings:
        s.ring((0, 0, 0), r, pl, stroke=col, sw=sw, a0=span(pl), a1=span(pl) + 180)
    for h in range(24):
        t = -90 + (h - 12) * 15
        s.line([on("eq", R * 0.9, t), on("eq", R * 0.99, t)], INK if h % 6 == 0 else MUTE, 1.6 if h % 6 == 0 else 0.9)
    for h, lab in ((12, "12"), (6, "6"), (18, "18"), (0, "24")):
        x, y = s.p(*on("eq", R * 1.14, -90 + (h - 12) * 15))
        s.t(x, y + 3, lab, col=INK, size=9, anchor="middle")
    sun = on("eq", R * 0.9, -90 + (10 + 8.37 / 60 - 12) * 15)
    s.ball(*sun, 7, SUN)
    bead = on("ecl", R * 0.78, -90 + 8.37 * 6)
    s.ball(*bead, 4, GREEN)
    s.note(318, 62, "sun bead: one lap in 24 h", to=sun)
    s.note(356, 124, "small bead: minutes", to=bead)
    for i, line in enumerate(("four rings: horizon,", "meridian, equator,", "ecliptic")):
        s.note(24, 150 + i * 13, line)


def moondial(s):
    s.view(oy=176, k=0.9)
    G = 46
    s.ring((0, 0, 0), 92, fill="#161d2e", stroke="#2a3550", sw=1)
    for i in range(12):
        s.line([Hh(i * 30, 76), Hh(i * 30, 88)], INK if i % 3 == 0 else MUTE, 2 if i % 3 == 0 else 1)
    moon, lamp = Hh(HA + 180, 50, 115), Hh(MA + 180, 70, 92)
    tip_h, tip_m = Hh(HA, 50 * G / (115 - G), 0.3), Hh(MA, 70 * G / (92 - G), 0.3)
    s.ring((0, 0, 92), 70, stroke="#33405c", sw=1, dash="2 5")
    s.ring((0, 0, 115), 50, stroke="#33405c", sw=1, dash="2 5")
    s.line([(0, 0, 0.3), tip_m], "#05070b", 3, op=0.8)
    s.line([(0, 0, 0.3), tip_h], "#05070b", 5.5, op=0.85)
    s.line([lamp, tip_m], "#b8f29a", 0.8, dash="3 4", op=0.45)
    s.line([moon, tip_h], SUN, 0.8, dash="3 4", op=0.5)
    s.line([(0, 0, 0), (0, 0, G)], STONE, 3.5)
    s.ball(0, 0, G, 2.6, STONE)
    lx, ly = s.p(*lamp)
    s.c2(lx, ly, 10, "#b8f29a", op=0.18)
    s.ball(*lamp, 4.5, "#b8f29a")
    mx, my = s.p(*moon)
    s.c2(mx, my, 24, SUN, op=0.1)
    s.c2(mx, my, 13, "#2a3347")
    s.raw(f'<path d="M{mx:.1f},{my - 13:.1f} A13,13 0 0 1 {mx:.1f},{my + 13:.1f} A5.5,13 0 0 0 {mx:.1f},{my - 13:.1f} Z" '
          f'fill="#f4efd8"/>')
    s.note(346, 66, "moon: true phase,", to=(mx + 13, my))
    s.t(346, 79, "one lap in 12 h")
    s.note(24, 104, "firefly lantern:", to=(lx - 5, ly))
    s.t(24, 117, "one lap an hour")
    s.note(356, 226, "long shadow: minutes", to=Hh(MA, 52, 0.3))
    s.note(24, 226, "short shadow: the hour", to=Hh(HA, 24, 0.3))


def lighthouse(s):
    s.view(oy=172, k=0.9)
    s.ring((0, 0, 0), 104, fill="#0f2740", stroke="#2a3550", sw=1)

    def rock(i):
        s.ball(*Hh(i * 30, 90, 3), 7 if i % 3 == 0 else 5.5, STONE if i % 3 == 0 else "#55627d")

    order = sorted((sum(hd(i * 30, 90)), i) for i in range(12))
    for d, i in order:
        if d < 0:
            rock(i)
    for i, lab in ((0, "12"), (3, "3"), (9, "9")):
        x, y = s.p(*Hh(i * 30, 118))
        s.t(x, y + 4, lab, col=INK, size=10, anchor="middle", weight=700)
    bx, by = hd(MA, 60)
    s.box(bx - 6, by - 3, 1, 12, 6, 4, WOOD)
    s.line([(bx, by, 5), (bx, by, 19)], INK, 1)
    s.poly([(bx, by, 7), (bx, by, 18), (bx + 7, by, 7)], INK, op=0.85)
    s.ring((0, 0, 0.3), 26, fill="#3a4660")
    s.cyl(0, 0, 0, 13, 30, "#d8dee9")
    s.cyl(0, 0, 30, 11, 28, RED)
    s.cyl(0, 0, 58, 9, 26, "#d8dee9")
    s.cyl(0, 0, 84, 12.5, 3, "#232c44")
    x0, y0 = s.p(0, 0, 0)
    for i in range(12):
        z = 7 + i * 6.3
        r = 13 if z < 30 else (11 if z < 58 else 9)
        s.c2(x0 + (3.5 if i % 2 else -3.5), y0 - z * s.k + r * 0.707 * s.k - 1, 1.8, SUN if i < 10 else "#55627d")
    s.poly([(0, 0, 94), Hh(SA - 9, 104, 2), Hh(SA + 9, 104, 2)], SUN, op=0.2)
    s.line([(0, 0, 94), Hh(SA, 104, 2)], SUN, 1.2, op=0.8)
    s.ball(0, 0, 94, 7.5, SUN)
    s.line([(0, 0, 101), (0, 0, 109)], STEEL, 1.5)
    for d, i in order:
        if d >= 0:
            rock(i)
    s.note(24, 70, "10 lit windows: the hour", to=(x0 - 4, y0 - 30))
    s.note(330, 62, "boat: one lap an hour", to=(bx, by, 8))
    s.note(372, 200, "beam: one", to=Hh(SA, 86, 16))
    s.t(372, 213, "sweep a minute")


def beams(s):
    s.view(oy=172, k=0.9)
    rnd = random.Random(44)
    s.ring((0, 0, 0), 100, fill="#161d2e", stroke="#2a3550", sw=1)
    for _ in range(9):
        s.c2(rnd.uniform(150, 330), rnd.uniform(70, 190), round(rnd.uniform(18, 40)), INK, op=0.035)
    s.ring((0, 0, 78), 100, stroke="#33405c", sw=1)
    for i in range(12):
        s.line([Hh(i * 30, 100), Hh(i * 30, 100, 78)], INK if i % 3 == 0 else "#33405c",
               1.2 if i % 3 == 0 else 0.8, op=0.6)
    x, y = s.p(*Hh(0, 100, 78))
    s.t(x, y - 5, "12", col=INK, size=10, anchor="middle", weight=700)
    s.cyl(0, 0, 0, 5, 76, "#232c44")
    for th, z, col, w, sw in ((HA, 26, SUN, 6, 3), (MA, 46, GREEN, 3.5, 2), (SA, 66, RED, 1.5, 1)):
        s.poly([(0, 0, z), Hh(th - w, 100, z), Hh(th + w, 100, z)], col, op=0.22)
        s.line([(0, 0, z), Hh(th, 100, z)], col, sw, op=0.9)
        s.ball(0, 0, z, 3.5, STEEL)
        s.ball(*Hh(th, 100, z), 4, col)
    s.note(24, 84, "amber, wide: the hour", to=Hh(HA, 100, 26))
    s.note(346, 62, "green: minutes", to=Hh(MA, 100, 46))
    s.note(362, 200, "red, thin: seconds", to=Hh(SA, 100, 66))
    s.note(24, 226, "mirrors turn on the column")


def flipdot(s):
    s.view(oy=142)
    PL["wflip"] = (mul(UW, 0.3), UP)
    s.wbox(-112, 112, -46, 46, -8, 0, "#0a0d14", stroke="#2a3550")
    lit, was = set(dots("10:08")), set(dots("10:07"))
    for c in range(-1, 20):
        for r in range(-1, 6):
            o = q((c - 9) * 10.4, (2 - r) * 12, 0.5)
            if ((c, r) in lit) != ((c, r) in was):
                s.ring(o, 4.6, "wflip", fill="#a8903f")
            else:
                s.ring(o, 4.6, "w", fill=SUN if (c, r) in lit else "#1b2233")
    cx, cy = 420, 112
    s.raw(f'<path d="M{cx},{cy - 14} A14,14 0 0 0 {cx},{cy + 14} Z" fill="{SUN}"/>')
    s.raw(f'<path d="M{cx},{cy - 14} A14,14 0 0 1 {cx},{cy + 14} Z" fill="#1b2233" stroke="{MUTE}"/>')
    s.l2(cx, cy - 22, cx, cy + 22, STEEL, 1.2)
    s.arrow(cx - 20, cy - 26, cx + 20, cy - 26, bend=-0.4)
    for i, line in enumerate(("one disc: black", "one side, yellow", "the other")):
        s.t(cx, cy + 40 + i * 13, line, anchor="middle")
    s.note(24, 208, "6 discs mid-flip: 10:07 becomes 10:08", to=q(72.8, 0, 0.5))


def twist(s):
    s.view(oy=196)
    R = 38
    f, t = (0.707, 0.707, 0), (0.707, -0.707, 0)

    def P(phi, z, r=R):
        return (r * (cd(phi) * f[0] + sd(phi) * t[0]), r * (cd(phi) * f[1] + sd(phi) * t[1]), z)

    def num(phi, z, txt, size, col):
        u = tuple(0.82 * (-sd(phi) * f[i] + cd(phi) * t[i]) for i in range(3))
        s.tp(P(phi, z), u, UP, txt, size, col=col)

    s.cyl(0, 0, -5, 45, 5, "#1b2233")
    for z0, h, col in ((0, 18, "#3a4660"), (21, 30, "#46536f"), (54, 30, "#3a4660"), (87, 30, "#46536f")):
        s.cyl(0, 0, z0, R, h, col)
    s.cyl(0, 0, 117, 6, 5, BRASS)
    for z, mid, left, right in ((95, "10", "9", "11"), (62, "0", "5", "1"), (29, "8", "7", "9")):
        num(-42, z, left, 22, MUTE)
        num(0, z, mid, 22, INK)
        num(42, z, right, 22, MUTE)
    for sec in range(11, 34):
        phi = (sec - 22) * 6
        s.line([P(phi, 9 if sec % 5 == 0 else 12), P(phi, 16)], INK if sec % 5 == 0 else MUTE, 0.9)
    for sec in (15, 20, 25, 30):
        num((sec - 22) * 6, 1.5, str(sec), 8.5, INK)
    for phi in (-20, 20):
        s.line([P(phi, 20, R + 1), P(phi, 118, R + 1)], BRASS, 1.3)
    s.line([P(0, 12, R + 1), P(0, 20, R + 1)], RED, 2)
    for y, txt in ((98, "hours, 1 to 12"), (131, "tens of minutes"), (164, "minutes"), (191, "seconds: never stops")):
        s.t(302, y, txt)
    s.note(24, 60, "a ring turns only when")
    s.note(24, 73, "its digit changes")
    s.note(24, 122, "read down the brass index", to=P(-20, 70, R + 1))


def abacus(s):
    s.view(oy=140)
    A, Z0, Z1, ZB = 110, -58, 62, 26
    off = "#6b4a2e"
    s.poly([q(-A, Z0), q(A, Z0), q(A, Z1), q(-A, Z1)], "#141a28")
    for i, ch in enumerate("100822"):
        a, d = -85 + 34 * i, int(ch)
        s.line([q(a, Z0), q(a, Z1)], STEEL, 1.5)
        s.ball(*q(a, ZB + 9 if d >= 5 else Z1 - 9, 1), 7.5, BRASS if d >= 5 else off)
        for j in range(4):
            up = j < d % 5
            s.ball(*q(a, ZB - 9 - 11 * j if up else Z0 + 9 + 11 * (3 - j), 1), 7.5, BRASS if up else off)
        s.t3(q(a, Z1 + 9), ch, size=10, anchor="middle", col=INK)
    s.line([q(-A, ZB), q(A, ZB)], WOOD, 4)
    for a in (-34, 34):
        x, y = s.p(*q(a, ZB))
        s.c2(x, y, 1.8, INK)
    s.line([q(-A, Z0), q(A, Z0), q(A, Z1), q(-A, Z1), q(-A, Z0)], WOOD, 6)
    for a, name in ((-68, "hours"), (0, "minutes"), (68, "seconds")):
        s.t3(q(a, Z0 - 16), name, anchor="middle")
    for i, line in enumerate(("a bead slides", "each second;", "carries ripple", "leftwards")):
        s.note(386, 100 + i * 13, line)
    s.note(14, 120, "brass beads")
    s.note(14, 133, "are counted")


def village(s):
    s.view(oy=165)
    s.box(-96, -40, -4, 192, 80, 4, "#1b2a22")
    tile, slate, plaster = shade(RED, 0.8), "#55627d", shade(SAND, 0.8)

    def tower():
        s.box(-12, -34, 0, 24, 24, 70, "#8a93a6")
        apex = (0, -22, 90)
        s.poly([(12, -34, 70), (12, -10, 70), apex], shade(RED, 0.55))
        s.poly([(-12, -10, 70), (12, -10, 70), apex], tile)
        s.poly([(-3, -9.8, 63), (3, -9.8, 63), (3, -9.8, 69), (-3, -9.8, 69)], "#0a0d14")
        s.ring((0, -9.8, 52), 9, "xz", fill=INK)
        s.line([(0, -9.7, 52), (5.5 * sd(HA), -9.7, 52 + 5.5 * cd(HA))], "#141b2b", 1.8)
        s.line([(0, -9.7, 52), (8 * sd(MA), -9.7, 52 + 8 * cd(MA))], "#141b2b", 1.1)
        s.poly([(-5, -9.8, 27), (5, -9.8, 27), (5, -9.8, 39), (-5, -9.8, 39)], "#0a0d14")
        s.box(-16, -10, 24, 32, 7, 3, WOOD)
        for x, col in ((-11, RED), (-4, GREEN), (4, VIOLET), (11, SUN)):
            s.ball(x, -6.5, 30, 2.6, col)

    def tree():
        s.line([(-20, 18, 0), (-20, 18, 9)], WOOD, 2)
        s.ball(-20, 18, 13, 6.5, "#4f9d69")

    def fountain():
        s.cyl(8, 14, 0, 8, 3, STONE)
        s.ball(8, 14, 6, 2.5, WATER)

    things = [(-22, tower), (-2, tree), (22, fountain)]
    for x, y, dx, dy, dz, col, roof in ((-90, -34, 28, 22, 20, WOOD, tile), (-54, -36, 26, 22, 28, "#8a93a6", slate),
                                        (22, -36, 28, 22, 24, plaster, tile), (58, -34, 30, 22, 18, WOOD, slate),
                                        (-74, 6, 24, 20, 15, "#8a93a6", tile), (44, 10, 26, 20, 15, plaster, slate)):
        things.append((x + dx / 2 + y + dy / 2,
                       lambda x=x, y=y, dx=dx, dy=dy, dz=dz, col=col, roof=roof: house(s, x, y, 0, dx, dy, dz, col, roof)))
    for _, fn in sorted(things, key=lambda t: t[0]):
        fn()
    s.note(336, 60, "a bird calls the hour", to=(0, -9.8, 66))
    s.note(350, 104, "tower dial: 10:08", to=(0, -9.8, 52))
    s.note(24, 84, "figures parade on the hour;", to=(-11, -6.5, 30))
    s.t(24, 97, "one steps out each quarter")


def knitting(s):
    s.view(oy=215)
    ZT, BH, RT = 140, 9, 15
    s.line([(-50, 50, 0), (-50, 50, 160), (10, -10, 160)], STEEL, 3)
    s.line([(-50, 50, 144), (-15, 15, 144)], STEEL, 2)
    s.cyl(0, 0, 0, 24, 12, WOOD)
    s.ring((0, 0, 12), 20, fill="#1b2233")
    s.ring((0, 0, 12.5), 13, stroke=VIOLET, sw=4)
    s.ring((0, 0, 13), 6, stroke=SAND, sw=4)
    z = ZT - 10 * BH - BH * 8.37 / 60
    for h in range(11):
        hh = BH if h < 10 else BH * 8.37 / 60
        s.cyl(0, 0, z, RT, hh, VIOLET if h % 2 == 0 else SAND)
        z += hh
    s.ring((0, 0, 144), 21, stroke=STEEL, sw=3)
    for i in range(24):
        s.line([Hh(i * 15, 21, 144), Hh(i * 15, 21, 151)], INK, 0.9)
    car = Hh(SA, 21, 152)
    s.ball(40, -80, 11, 11, VIOLET)
    s.line([(40, -80, 22), (10, -10, 160), car], VIOLET, 0.9)
    s.ball(*car, 4, RED)
    s.note(318, 62, "carriage: one row a minute", to=car)
    s.note(318, 120, "10 full stripes: the hour", to=(259, 125))
    s.note(24, 96, "new stripe, just begun:", to=(223, 77))
    s.t(24, 109, "8 min")
    s.note(318, 220, "cut at 00:00; drops into", to=(268, 208))
    s.t(318, 233, "the basket")


def city(s):
    s.view(oy=150)
    for x, y, r in ((40, 52, 1), (96, 78, 0.8), (150, 46, 1), (300, 44, 0.8), (352, 84, 1), (452, 104, 0.8), (70, 120, 0.8)):
        s.c2(x, y, r, INK, op=0.7)
    s.c2(412, 62, 13, "#f4efd8", op=0.9)
    s.poly([q(-110, -60, 0), q(106, -60, 0), q(106, -60, 14), q(-110, -60, 14)], "#161d2e")

    def win(a, top, on):
        s.poly([q(a, top - 9, 0.3), q(a + 8, top - 9, 0.3), q(a + 8, top, 0.3), q(a, top, 0.3)],
               SUN if on else "#262f47")

    for a0, w, top, ch in ((-97, 38, 52, "1"), (-53, 38, 70, "0"), (-9, 14, 30, ":"), (11, 38, 60, "0"), (55, 38, 78, "8")):
        s.wbox(a0, a0 + w, -60, top, -22, 0, "#1b2233", stroke="#2a3550")
        if ch == ":":
            win(a0 + 3, 10, True)
            win(a0 + 3, -8, True)
            continue
        for r in range(int((top + 55) // 12)):
            for c in range(3):
                win(a0 + 3.5 + c * 11.5, top - 5 - r * 12, r < 5 and F3[ch][r * 3 + c] == "1")
    for i, line in enumerate(("one building", "per digit; a", "window or two", "changes each", "minute")):
        s.note(374, 126 + i * 13, line)
    s.note(24, 222, "lower floors stay dark", to=q(-80, -40, 0.3))


# --------------------------------------------------------------- Dutch tulips

DELFT, CREAM, PETAL, LEAF = "#689bd1", "#f3e5c7", "#e76678", "#72a786"


def contour(s, path, fill="none", stroke="none", width=1):
    s.raw(f'<path d="{path}" fill="{fill}" stroke="{stroke}" stroke-width="{width}" '
          'stroke-linejoin="round" stroke-linecap="round"/>')


def tulip(s, x, y, scale=1, colour=PETAL, lean=0):
    """Side elevation. The origin is the stem end."""
    s.raw(f'<g transform="translate({x} {y}) rotate({lean}) scale({scale})">')
    contour(s, "M0 0 Q3 -21 0 -45", stroke=LEAF, width=3)
    contour(s, "M0 -8 Q-21 -17 -19 -35 Q-6 -30 0 -8 M1 -15 Q4 -33 18 -39 Q16 -24 1 -15", LEAF)
    contour(s, "M0 -44 Q-18 -46 -18 -72 L-9 -66 Q-6 -76 0 -80 Q7 -73 10 -66 L18 -72 Q18 -49 0 -44Z", colour)
    contour(s, "M-17 -71 Q-5 -65 0 -47 Q1 -60 10 -66", stroke=shade(colour, .72), width=1.7)
    s.raw("</g>")


def bulb_shape(s, x, y, scale=1):
    s.raw(f'<g transform="translate({x} {y}) scale({scale})">')
    contour(s, "M-4 -41 Q-5 -29 -18 -16 C-35 1 -22 21 0 20 C26 21 34 -1 16 -17 Q5 -26 6 -39 L1 -32Z", WOOD, SAND, 1.3)
    contour(s, "M-3 -29 Q-23 3 -7 16 M3 -25 Q18 -4 12 13 M-10 20 l-5 9 m11 -8 l-1 11 m9 -11 l5 8", stroke=SAND, width=1.3)
    s.raw("</g>")


def tag(s, x, y, label, colour=BRASS):
    """A nursery tag with a punched eyelet, sized to its inscription."""
    width = 32 + len(label) * 8
    contour(s, f"M{x} {y} l8 -13 h{width} v26 h-{width}Z", colour)
    s.c2(x+8, y, 2, BG)
    s.t(x+16, y+4, label, BG, 13, weight=700)


def vase(s, x, y, size=1):
    s.raw(f'<g transform="translate({x} {y}) scale({size})">')
    contour(s, "M-25 -45 Q-16 -35 -29 -21 Q-35 -4 -17 5 L17 5 Q35 -4 29 -21 Q16 -35 25 -45Z", CREAM, DELFT, 2)
    contour(s, "M-27 -23 Q-15 -35 0 -21 T27 -23 M-24 -14 Q-13 -26 0 -12 T24 -14", stroke=DELFT, width=3)
    s.raw("</g>")


def auction(s):
    s.t(75, 65, "ASKING PRICE  ·  CENTS", STEEL, 11)
    s.l2(76, 110, 405, 110, STEEL, 2)
    for i in range(7):
        x = 76 + 54*i
        s.l2(x, 105, x, 119, STEEL)
        s.t(x, 137, str(60-i*10), STEEL, anchor="middle")
    tag(s, 326, 86, "08")
    s.arrow(130, 83, 315, 83)
    for x in range(100, 208, 16):
        tulip(s, x, 206, .57, PETAL, (x % 11)-5)
    contour(s, "M84 194 l133 -5 -6 24 -119 4Z", WOOD)
    for x in [104, 196]:
        s.c2(x, 218, 5, STEEL)
    tag(s, 257, 190, "LOT 10")


def half_elf(s):
    for x, word, lean in [(120, "vijf", -25), (196, "voor", -9), (274, "half", 10), (350, "elf", 26)]:
        s.l2(235, 190, x, 145, LEAF, 3)
        tulip(s, x, 147, .73, PETAL if x<240 else CREAM, lean)
        tag(s, x-30, 67, word)
    vase(s, 236, 217, 1.45)


def odd_bulb(s):
    for row in range(5):
        for plot in range(9):
            x, y = 79+plot*32+row*8, 115+row*21
            tulip(s, x, y, .25, PETAL if (row,plot)==(2,4) else SAND)
        s.t(50+row*8, 115+row*21, str(8+row), CREAM)
    s.t(208, 72, "08", BRASS, 14)
    s.l2(213, 79, 223, 124, BRASS, 1, "2 3")
    s.t(280, 224, "detail of trial plots", MUTE)


def corolla(s):
    s.raw('<g transform="translate(219 184)">')
    contour(s,"M0 0 Q-60 -17 -48 -122 Q-14 -92 0 0", PETAL)
    contour(s,"M0 0 Q12 -64 18 -119 Q34 -35 0 0", CREAM)
    s.l2(0,0,0,-125,LEAF,3)
    for deg in range(0, 61, 2):
        r = 134 if deg%10==0 else 129
        s.l2(124*sd(deg),-124*cd(deg),r*sd(deg),-r*cd(deg),STEEL)
    s.raw("</g>")
    tag(s, 274, 76, "8°")
    s.l2(219,182,219,209,LEAF,4)
    tag(s,184,218,"POT 10")


def spiral_tie(s):
    for i in range(9):
        x = 85+36*i
        bottom = 240 + (4-i)*20
        s.l2(bottom,204,x,104,LEAF,3)
        tulip(s,x,107,.54,PETAL)
    contour(s,"M307 213 Q249 157 128 97",stroke=CREAM,width=4)
    tulip(s,128,98,.64,CREAM,-12)
    contour(s,"M215 144 l33 8 -4 8 -32 -9Z",WOOD)
    tag(s,64,60,"10")
    tag(s,307,212,"08")


def bulb_sizer(s):
    bulb_shape(s,214,153,2.25)
    contour(s,"M157 149 Q209 173 273 151 L272 170 Q207 191 155 168Z", CREAM)
    for x in range(164,268,7):
        y=158+9*math.sin((x-154)*math.pi/120)
        s.l2(x,y,x,y+5,BG)
    tag(s,242,166,"10.08 cm")
    s.t(300,205,"circumference",STEEL)


def colour_juror(s):
    contour(s,"M179 86 Q205 59 238 93 Q273 54 299 89 Q291 154 239 207 Q186 162 179 86Z",SAND)
    contour(s,"M240 198 Q249 153 218 125 Q240 135 234 91 Q270 124 251 141 Q269 137 279 110 Q279 158 240 198Z",PETAL)
    for i,col in enumerate([WOOD,BRASS,SAND]):
        contour(s,f"M60 198 L{128+i*20} {88+i*7} l19 15 L69 204Z",col)
    for i,col in enumerate([VIOLET,RED,PETAL]):
        contour(s,f"M425 195 L{348-i*19} {83+i*10} l-15 17 L418 204Z",col)
    tag(s,88,210,"10",SAND)
    tag(s,326,210,"08",PETAL)


def corso(s):
    contour(s,"M32 190 Q66 163 103 175 Q138 175 145 120 Q153 80 175 105 l18 7 -19 5 Q152 106 155 133 Q159 200 98 201Z",CREAM)
    contour(s,"M276 178 l25 -18 8 -55 24 23 32 -31 -3 53 46 25 -43 16 -64 5Z",WOOD)
    for x,y in [(71,184),(89,188),(105,177),(131,165),(315,164),(338,168),(363,157)]:
        tulip(s,x,y,.15,PETAL)
    s.t(97,196,"10",BG,22,weight=700)
    s.t(327,184,"08",BG,22,weight=700)
    contour(s,"M197 211 V92 Q234 53 270 92 V211 M205 211 V98 Q234 68 262 98 V211",stroke=WOOD,width=5)
    s.arrow(149,220,247,220)


def pedigree(s):
    for x,col,name in [(96,CREAM,"SEED 10"),(375,VIOLET,"POLLEN 08")]:
        contour(s,f"M{x-41} 62 h82 v95 h-82Z",DARK,BRASS,3)
        tulip(s,x,145,.9,col)
        tag(s,x-42,181,name)
        s.l2(x,199,237,219,col,2)
    tulip(s,237,215,1.3,CREAM)
    contour(s,"M228 123 q12 7 14 28 q2 -23 10 -31",stroke=VIOLET,width=4)


def still_life(s):
    for i,col in enumerate([WOOD,DARK,DELFT,WOOD,LEAF]):
        x,y=72+7*i,188-i*12
        contour(s,f"M{x} {y} l176 16 54 -34 -176 -17Z",col,STEEL)
    tulip(s,204,143,.7,CREAM,20)
    s.c2(196,130,36,"none",BRASS,5)
    s.l2(222,155,265,195,BRASS,8)
    tag(s,280,99,"LAYER 10")
    tag(s,285,150,"8 / 60")
    s.t(74,223,"section through the painted bouquet",STEEL)


def forcing(s):
    for i,(stage,hour) in enumerate([("cold","00"),("shoot","06"),("bud","12"),("cup","18")]):
        x=85+i*102
        bulb_shape(s,x,164,.52)
        if i==1: contour(s,f"M{x} 148 q-9 -12 5 -31 q4 20 -5 31Z",LEAF)
        if i==2:
            s.l2(x,148,x,102,LEAF,3)
            contour(s,f"M{x} 107 q-12 -9 1 -31 q12 19 -1 31Z",PETAL)
        if i==3: tulip(s,x,146,1.12,CREAM)
        s.l2(x-32,151,x+32,151,STEEL)
        s.t(x,199,hour,BRASS,15,"middle")
        s.t(x,217,stage,STEEL,11,"middle")


def sun_print(s):
    contour(s,"M42 176 l139 15 42 -68 -135 -16Z",DELFT,CREAM)
    tulip(s,135,174,.69,PETAL,-33)
    s.l2(252,71,428,59,WOOD,2)
    contour(s,"M276 75 l128 -8 8 115 -128 8Z","#335f99",DELFT)
    tulip(s,330,166,.86,CREAM,-12)
    s.t(350,150,"10",CREAM,16)
    s.t(350,169,"08",CREAM,16)
    s.l2(339,63,342,83,SAND,7)
    s.arrow(215,180,273,143,bend=.18)


def root_loupe(s):
    contour(s,"M126 83 Q160 122 133 162 Q100 222 190 220 Q275 219 250 172 Q220 128 255 82",stroke=DELFT,width=3)
    bulb_shape(s,190,93,1.16)
    for x in [178,188,196,204]:
        contour(s,f"M{x} 116 q-15 18 4 32 t-1 31",stroke=CREAM,width=1.5)
    s.c2(193,175,29,"none",BRASS,4)
    s.l2(215,193,253,216,BRASS,7)
    s.t(300,128,"52",CREAM,36,weight=700)
    s.t(300,157,"minutes to 11",BRASS,15)
    s.l2(226,164,294,139,STEEL)


def strings(s):
    contour(s,"M110 83 Q155 107 176 77 Q220 111 248 76 Q289 106 336 78 Q309 195 224 211 Q137 188 110 83Z",shade(PETAL,.55),PETAL,2)
    for i in range(6):
        x=152+29*i
        s.l2(210+i*5,192,x,99,CREAM,2)
        s.c2(x,97,5,BRASS)
    contour(s,"M166 136 l117 -8 2 8 -117 9Z",WOOD)
    tag(s,64,171,"B♭")
    tag(s,310,140,"08")


def dewdrop(s):
    contour(s,"M61 193 Q169 61 411 65 Q292 173 61 193Z",LEAF)
    contour(s,"M70 187 Q242 115 393 75",stroke=CREAM)
    contour(s,"M135 145 l191 -50 8 27 -191 50Z",SAND)
    for i in range(8):
        s.t(147+23*i,157-6*i,f"{i+4:02}",BG,6)
    s.c2(242,127,33,"#9ed5d3",CREAM,2)
    s.c2(230,112,5,CREAM)
    s.t(242,137,"08",BG,26,"middle",700)
    tag(s,84,207,"HOUR 10")


def packet(s):
    contour(s,"M105 87 l116 -30 120 41 -9 97 -117 30 -107 -42Z",SAND,WOOD,2)
    contour(s,"M105 87 l109 78 127 -67 M107 183 l82 -41 M332 195 l-81 -52",stroke=WOOD,width=2)
    bulb_shape(s,211,135,.64)
    bulb_shape(s,292,130,.36)
    s.arrow(155,99,155,145,col=BG)
    s.t(126,128,"10",BG,16,weight=700)
    s.arrow(228,155,292,155,col=BG)
    s.t(250,176,"08",BG,16,weight=700)


def balance(s):
    contour(s,"M219 209 l19 -100 21 100Z",BRASS)
    s.l2(91,100,387,100,BRASS,5)
    for x in [120,350]:
        contour(s,f"M{x} 100 l-46 78 h92Z",stroke=STEEL)
        contour(s,f"M{x-49} 177 q49 47 98 0Z",WOOD)
    bulb_shape(s,120,157,.91)
    for x,y,val,size in [(319,163,"10h",16),(350,165,"5",11),(370,167,"2",9),(387,169,"1",7)]:
        s.c2(x,y,size,BRASS)
        s.t(x,y+3,val,BG,9,"middle",700)


def signature(s):
    left="l-7 -17 6 -8 -12 -15 5 -12 -8 -16"
    right="l-7 12 3 5 -8 7 4 8 -10 9 3 8 -7 10"
    contour(s,f"M216 182 {left} Q213 75 239 103 {right}Z",PETAL)
    contour(s,f"M174 182 {left} H85 V182Z",DELFT,CREAM)
    contour(s,f"M277 103 {right} H365 V103Z",DELFT,CREAM)
    s.arrow(135,203,186,203)
    s.arrow(351,203,291,203)
    tag(s,100,70,"10")
    tag(s,300,70,"08")


def tile(s):
    for r in range(4):
        for c in range(4):
            x,y=156+c*41,58+r*41
            slot = r*4 + (c if r%2==0 else 3-c)
            contour(s,f"M{x} {y} h39 v39 h-39Z",DARK if slot==8 else CREAM,DELFT)
            if slot==8:
                s.t(x+19,y+25,"8",BRASS,16,"middle",700)
            else:
                s.raw(f'<defs><clipPath id="tile{slot}"><rect x="{x}" y="{y}" width="39" height="39"/></clipPath></defs>')
                s.raw(f'<g clip-path="url(#tile{slot})">')
                tulip(s, 237 + (3 if slot % 2 else -2), 216, 1.91, DELFT)
                s.raw("</g>")
    tag(s,54,77,"+ 0")
    tag(s,328,195,"10 h")


def pollen_post(s):
    tulip(s,113,209,1.45,CREAM)
    tulip(s,352,209,1.45,PETAL)
    s.arrow(145,110,309,100,bend=-.45)
    s.c2(234,71,9,"none",CREAM)
    s.c2(249,68,9,"none",CREAM)
    contour(s,"M220 82 Q233 60 257 73 Q266 89 245 96 Q229 97 220 82Z",BRASS)
    s.l2(234,73,241,93,BG,4)
    s.l2(245,73,251,89,BG,4)
    s.t(351,126,"10",BG,14,"middle",700)
    tag(s,71,220,"FROM 10")
    tag(s,322,220,"TO 08")


def almanac(s):
    contour(s,"M49 141 l91 -30 96 32 88 -44 97 25 -81 76 -106 -23 -92 33Z",CREAM,WOOD,3)
    contour(s,"M143 209 l-3 -98 M234 178 l2 -35 M340 200 l-16 -101",stroke=WOOD)
    contour(s,"M206 165 l-28 -22 26 -10 -17 -24 29 1 12 -36 17 32 24 -10 -2 25 23 1 -40 41Z",LEAF)
    tulip(s,232,153,.96,PETAL)
    tag(s,75,182,"10")
    tag(s,276,164,"DAY 08")


def barber(s):
    tulip(s,116,212,1.63,PETAL,-8)
    contour(s,"M98 91 Q125 116 150 100 T200 100 Q223 118 248 94 M102 98 Q128 153 171 144 T246 145 Q267 155 275 145",stroke=CREAM,width=6)
    s.c2(323,174,11,"none",STEEL,3)
    s.c2(340,154,11,"none",STEEL,3)
    contour(s,"M315 169 l-60 -52 75 34 M334 153 l-83 -20 67 34",stroke=STEEL,width=2)
    for y, end in [(104, 249), (151, 276)]:
        s.l2(169,y,end,y,SAND)
        for mark in range(170, end, 8):
            s.l2(mark,y,mark,y+4,SAND)
    tag(s,257,82,"10")
    tag(s,180,194,"08")


def speculator(s):
    contour(s,"M58 180 l93 -22 77 26 -96 26Z","#853f50",PETAL)
    bulb_shape(s,146,149,1.2)
    tag(s,65,82,"DUE 10 h")
    contour(s,"M281 73 l125 5 -7 102 -124 -4Z",DARK,WOOD,4)
    s.t(296,111,"BID",STEEL,15)
    s.t(296,148,"ƒ108",CREAM,28)
    tag(s,223,210,"CONTRACT  ƒ100")


def mirror_stalls(s):
    for start in [52,277]:
        contour(s,f"M{start} 69 h148 l9 29 h-166Z",SAND,WOOD)
        s.t(start+73,91,"10",BG,19,"middle",700)
        for i in range(4):
            x=start+19+35*i
            tulip(s,x,187,.72,CREAM if i in (0,3) else PETAL)
            lean=1
            for y in [173,180]:
                contour(s,f"M{x} {y} q{15*lean} -2 {16*lean} -12 q{-13*lean} 2 {-16*lean} 12Z",LEAF)
        s.l2(start,192,start+150,192,WOOD,4)
    s.t(240,224,"8 pairs of leaves curl the same way across the alley",STEEL,11,"middle")


def porcelain(s):
    contour(s,"M76 128 Q83 207 172 211 Q253 209 272 128 L290 128 Q309 128 315 144",stroke=DELFT,width=6)
    contour(s,"M84 138 Q182 148 263 137 L252 164 Q229 202 170 204 Q106 195 84 138Z",shade(WATER,.67))
    s.raw('<g transform="translate(174 66) rotate(180)">')
    tulip(s,0,0,1.07,CREAM)
    s.raw("</g>")
    s.l2(174,54,174,67,STEEL,2)
    tag(s,191,64,"MOULD 10")
    contour(s,"M302 170 l7 46 h59 l8 -54",stroke=STEEL,width=3)
    contour(s,"M309 195 h61 l-3 18 h-55Z",WATER)
    for i in range(4):
        s.l2(357,174+7*i,368,174+7*i,CREAM)
    s.c2(316,154,3,WATER)
    s.t(387,200,"08",BRASS,16)


def small_clock(s, x, y, radius, hour, minute):
    s.c2(x, y, radius + 2, BRASS)
    s.c2(x, y, radius, CREAM)
    for i in range(12):
        angle = i * 30
        s.l2(x + .8 * radius * sd(angle), y - .8 * radius * cd(angle),
             x + .94 * radius * sd(angle), y - .94 * radius * cd(angle), BG, 1.2)
    for angle, length, width in [((hour + minute / 60) * 30, .53, 2.6), (minute * 6, .75, 1.7)]:
        s.l2(x, y, x + radius * length * sd(angle), y - radius * length * cd(angle), BG, width)
    s.c2(x, y, 1.8, BG)


def thirteenth_tulip(s):
    cx, cy = 233, 151
    s.raw('<ellipse cx="233" cy="151" rx="165" ry="76" fill="#817774"/>')
    s.raw('<ellipse cx="233" cy="151" rx="145" ry="65" fill="#36393a"/>')
    for minute in range(60):
        angle = minute * 6
        s.l2(cx + 146 * sd(angle), cy - 65 * cd(angle),
             cx + 165 * sd(angle), cy - 76 * cd(angle), CREAM if minute % 5 == 0 else DARK, 2)
    for hour in sorted(range(12), key=lambda h: -cd(h * 30)):
        x, y = cx + 110 * sd(hour * 30), cy - 48 * cd(hour * 30)
        tulip(s, x, y, .44, PETAL)
        if hour == 10:
            s.c2(x-3, y-33, 6, BRASS)
            s.l2(x-5, y-37, x-3, y-29, BG, 2)
            s.c2(x+2, y-32, 3, BG)
            s.c2(x-6, y-39, 3, CREAM, STEEL, 1)
    tulip(s, cx + 155 * sd(48), cy - 71 * cd(48), .46, SUN)
    s.t(233, 150, "10:08", CREAM, 16, "middle")
    s.t(233, 169, "bee · bloom", STEEL, 10, "middle")


def field_window(s, x, bent):
    s.raw(f'<g transform="translate({x} 60)">')
    contour(s, "M0 0 h207 v144 H0Z", "#8297a5", WOOD, 5)
    contour(s, "M3 79 l40 -6 46 3 48 -4 67 4 v65 H3Z", "#465853")
    contour(s, "M86 92 V47 h25 v46Z", "#70594e")
    contour(s, "M83 48 l15 -23 16 23Z", "#374958")
    small_clock(s, 98, 62, 14, 10, 15)
    for row in range(4):
        y = 91 + row * 11
        for column in range(9):
            stem = 8 + 22 * column + (row % 2) * 5
            tulip(s, stem, y, .14 + row * .043, "#b76976", 40 if bent else -3)
    # Two near blooms hide the clock in the still field and fold to its right in the gust.
    tulip(s, 101, 140, 1.09, PETAL, 57 if bent else -3)
    tulip(s, 69, 139, .71, "#a64e64", 46 if bent else -6)
    for px, py, length in [(12, 13, 17), (32, 39, 30), (58, 8, 9), (130, 17, 25),
                           (143, 68, 12), (173, 3, 19), (189, 90, 20), (25, 103, 10)]:
        s.l2(px + 2, py, px, py + length, "#c9dde2", 1.2, op=.7)
        s.c2(px, py + length, 1.8, "#dbe8e6")
    contour(s, "M-4 142 h215 v8 H-4Z", WOOD)
    s.raw("</g>")


def clock_behind_fields(s):
    field_window(s, 22, False)
    field_window(s, 252, True)
    s.t(125, 230, "Rain on the kitchen window", STEEL, 12, "middle")
    s.t(356, 230, "The gust reaches the glass", CREAM, 12, "middle")


def tulip_painter(s):
    contour(s, "M32 200 L450 180 V239 H32Z", "#42332e")
    for x in range(45, 450, 70):
        s.l2(x+12, 197 - (x-32)*.045, x-23, 239, "#675344")
    contour(s, "M87 46 h292 v133 H87Z", WOOD, BRASS, 4)
    contour(s, "M95 53 h276 v118 H95Z", "#24262b", "#dfbb77", 2)
    tulip(s, 200, 135, .84, CREAM, -31)
    tulip(s, 202, 135, .9, "#a66f88", 17)
    contour(s, "M202 126 Q198 92 219 68 M215 71 l4 -7 5 4", stroke=LEAF, width=2.5)
    vase(s, 201, 161, .8)
    s.c2(291, 89, 6, "none", BRASS, 2)
    small_clock(s, 291, 120, 24, 11, 59)
    for i in range(11):
        x = 150 + i * 13
        y = 213 + (i * 7 % 17)
        contour(s, f"M{x-2} {y+2} q7 -7 19 -3 q-8 7 -19 3Z", "#261f23")
        contour(s, f"M{x} {y} q4 -10 15 -7 q-3 8 -15 7Z", PETAL if i % 3 else "#a74c62")


SCENES = [
    ("exploded-movement", "Exploded skeleton movement", "Reads 10:08:22 on the top dial; every layer below is turning", exploded),
    ("gimbal-tourbillon", "Triple-axis tourbillon", "Reads 10:08 on the sub-dial, 22 s on the green bead", gimbal),
    ("planetary-ring", "Planetary ring-gear clock", "Reads 10:08: red planet at 10, sun-gear dot at 8 min", planetary),
    ("verge-foliot", "Verge and foliot tower clock", "Reads a little past 10: one hand, hours only", verge),
    ("pendulum-wave", "Pendulum wave", "Reads 10:08: 10 lit bobs, 8 beads; the wave shape is the seconds", wave),
    ("foucault-pegs", "Foucault pendulum and pegs", "Reads 10:08: 10 lamps lit, 8 pegs down (4 each side)", foucault),
    ("conical-pendulum", "Conical pendulum", "Reads 10:08:22: hour bead, minute bead, the ball's shadow", conical),
    ("clepsydra", "Float clepsydra", "Reads 10:08 where the pointer meets the hour column", clepsydra),
    ("time-flow", "Siphon time-flow clock", "Reads 10:38: 10 hour bulbs, 3 ten-minute vessels, tube at 8", timeflow),
    ("binary-buckets", "Tipping-bucket binary cascade", "Reads 10:08 by adding the full buckets", buckets),
    ("hourglass-carousel", "Hourglass carousel", "Reads 10:08: 10 spent, the 11th 8 min into its run", carousel),
    ("sand-table", "Sand table that writes the time", "Reads 10:08, with the 8 still being drawn", sandtable),
    ("water-curtain", "Water-curtain digits", "Reads 10:08 in the upper drops; 10:07 is still falling", curtain),
    ("congreve", "Congreve rolling-ball clock", "Reads 10:08 on the three dials; ball mid-run", congreve),
    ("ball-rails", "Rolling-ball rail clock", "Reads 10:08: 10 hours + 1×5 min + 3 min", railclock),
    ("domino-ring", "Domino ring", "Reads 10:08:22: hour block, minute tile, falling front", domino),
    ("minute-machine", "Sixty-second chain reaction", "Reads 10:08 on the flaps; the run has just begun", rube),
    ("marble-pixels", "Marble pixel board", "Reads 10:08 in marbles", marbles),
    ("sundial", "Sundial under a real sun", "Reads about 10:08 where the shadow crosses the hour lines", sundial),
    ("shadow-digits", "Shadow-digit sculpture", "Reads 10:08, but only in the shadow", shadowblocks),
    ("anamorphic", "Anamorphic shards", "Reads 10:08 from this one camera position", anamorph),
    ("candle", "Candle clock with dropping balls", "Reads 10:08: 10 balls down, wax just into band 11", candle),
    ("orrery", "Orrery geared to the clock", "Reads 10:08:22: inner planet, blue planet, comet", orrery),
    ("globe", "Globe in a 24-hour sun ring", "Reads 10:08 where the home meridian meets the ring", globe),
    ("star-dome", "Star dome with the Plough as hand", "Reads 22:08 on the 24 h ring, after date correction", stardome),
    ("split-flap", "Split-flap wall", "Reads 10:08; the last flap is mid-fall", splitflap),
    ("pin-field", "Pin-field relief", "Reads 10:08 in raised pins", pins),
    ("construction-crew", "Construction crew", "Reads 10:08 once the crane sets the last planks", crew),
    ("train-loops", "Train loops", "Reads 10:08:22: one train per hand", trains),
    ("hour-tree", "Hour tree", "Reads 10:08: 10 branches, then 1 leaf and 3 buds", tree),
    ("newtons-cradle", "Newton's cradle", "Reads 10:08 on the drums; 3 balls swinging means 20 to 29 s", cradle),
    ("metronome-forest", "Metronome forest", "Reads 10:08: 10 brass columns, 8 green weights; the ripple is the seconds", metronomes),
    ("galton-board", "Galton board", "Reads 10:08 on the wheels; 22 balls down is 22 s", galton),
    ("marble-spirals", "Marble spiral towers", "Reads 10:08:22 from the height of the three marbles", spirals),
    ("incense-seal", "Incense seal clock", "Reads a little after 10: the ember is just past the 10th peg", incense),
    ("melting-ice", "Melting ice block", "Reads 10:08: 10 tokens in the tray, glass at 8 min", ice),
    ("lava-lamp", "Lava-lamp digits", "Reads 10:08 while the blobs hold together", lava),
    ("ferrofluid", "Ferrofluid digits", "Reads 10:08 in black fluid on a lit panel", ferro),
    ("bamboo-tipper", "Bamboo tipper and pond", "Reads 10:08: lantern at 10, koi at 8 min; the tube is a third full", bamboo),
    ("tide-harbour", "Tide harbour", "Reads 10:08 on the harbour clock; the water shows the tide", harbour),
    ("armillary", "Armillary sphere", "Reads 10:08: sun bead on the 24 h ring, small bead at 8 min", armillary),
    ("moon-lantern", "Moon lantern", "Reads 10:08: the moon's shadow at 10, the lantern's at 8 min", moondial),
    ("lighthouse", "Lighthouse", "Reads 10:08:22: 10 lit windows, boat at 8 min, beam at 22 s", lighthouse),
    ("mirror-haze", "Mirror and haze", "Reads 10:08:22: three beams as hands", beams),
    ("flip-dot", "Flip-dot wall", "Reads 10:08; six discs are mid-flip", flipdot),
    ("twist-tower", "Twist tower", "Reads 10:08:22 down the brass index", twist),
    ("abacus", "Abacus", "Reads 10:08:22 as six columns of beads", abacus),
    ("cuckoo-village", "Cuckoo village", "Reads 10:08 on the tower dial; the parade waits for 11:00", village),
    ("knitting", "Knitting clock", "Reads 10:08: 10 full stripes and the start of an 11th", knitting),
    ("window-city", "Window city", "Reads 10:08 in lit windows", city),
    ("auction", "Aalsmeer at the hammer", "10:08 · lot 10 sold for 08 cents", auction),
    ("half-elf", "A bouquet for half elf", "10:25 · vijf voor half elf", half_elf),
    ("odd-bulb", "The odd bulb in Lisse", "10:08 · row 10, plot 08", odd_bulb),
    ("corolla", "The corolla gauge", "10:08 · specimen 10, eight degrees open", corolla),
    ("spiral", "Spiral-tied bouquet", "10:08 · trace the ivory stem through the tie", spiral_tie),
    ("bulb-sizer", "Bulbs by the centimetre", "10:08 · the buckle reads 10.08 cm", bulb_sizer),
    ("colour-juror", "The colour juror", "10:08 · match the petal ground, then its central flame", colour_juror),
    ("corso", "Two halves of a corso float", "10:08 · the two animals share the gate", corso),
    ("pedigree", "The breeder’s family portrait", "10:08 · seed parent 10 crossed with pollen parent 08", pedigree),
    ("still-life", "Under the still life", "10:08 · layer 10, eight divisions into the canvas", still_life),
    ("forcing", "A winter’s worth of spring", "Four stages of one day · the open cup marks about 18:00", forcing),
    ("sun-print", "The florist’s sun print", "10:08 · lift the flower and read the contact print", sun_print),
    ("root-loupe", "A root in the loupe", "10:08 · 52 minutes to eleven", root_loupe),
    ("strings", "Six strings in a tulip cup", "10:08 · B♭ is hour ten, the bridge stops at fret eight", strings),
    ("dewdrop", "Dewdrop type", "10:08 · read the tag and the number in the drop", dewdrop),
    ("packet", "The paper bulb packet", "10:08 · planting depth 10, spacing 08", packet),
    ("balance", "The Haarlem bulb balance", "10:08 · 10 hours and 5 + 2 + 1 minutes", balance),
    ("signature", "The parrot tulip’s signature", "10:08 · left template 10, right template 08", signature),
    ("tile", "One missing Delft tile", "10:08 · first quarter, socket 8", tile),
    ("pollen-post", "Pollen post", "10:08 · the pollen carries the hour to the minute flower", pollen_post),
    ("almanac", "A bulb grower’s almanac", "10:08 · spine 10, day 08", almanac),
    ("barber", "The striped tulip barber", "10:08 · follow the two trimmed ends", barber),
    ("speculator", "The tulip speculator", "10:08 · delivery hour 10, paper gain 8 guilders", speculator),
    ("mirror", "Two florists and a mirror", "10:08 · eight leaf pairs break the reflection", mirror_stalls),
    ("porcelain", "How much water does a tulip hold?", "10:08 · mould 10, eight measures displaced", porcelain),
    ("thirteenth-tulip", "The thirteenth tulip", "10:08 · look for the bee at ten and the yellow bloom at eight minutes", thirteenth_tulip),
    ("clock-behind-the-bulb-fields", "The clock behind the bulb fields", "10:15 · the same window a few seconds apart as the field bows", clock_behind_fields),
    ("midnight-at-the-tulip-painters", "Midnight at the tulip painter’s", "11:59 · eleven petals on the floor and one minute before they rise", tulip_painter),
]


def main():
    if len(sys.argv) > 1:
        print(__doc__.strip())
        sys.exit(0 if sys.argv[1] in ("-h", "--help") else 2)
    for i, (slug, title, reads, fn) in enumerate(SCENES, 1):
        sc = S()
        fn(sc)
        sc.save(i, slug, title, reads)
    print(f"wrote {len(SCENES)} sketches to {OUT}")


if __name__ == "__main__":
    main()
