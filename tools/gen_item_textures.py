#!/usr/bin/env python3
"""Programmatic pixel-art generator for the ImmersiveHealth treatment items.

Why this script exists: `bandage`, `homemade_bandage` and `tourniquet` shipped as
byte-identical sprites (three items, one texture), and `clotting_agent` never had
its own texture — its model pointed at the bandage mark. Sourcing pixel art online
was not an option (licensing and style-match), so the distinct sprites are painted
here, in the palette language the originals already use: a dark warm outline
(45,37,36), muted desaturated fills, one highlight row and one shadow row — flat
colors, no gradients, 1px outline, readable at 16px.
(Recolor language shared with the hospital items: a COLOURED band or fill means
"filled", grey/greyish means "empty" — the bottle variants follow that.)

Usage:
    python3 tools/gen_item_textures.py            # regenerate everything below
    python3 tools/gen_item_textures.py --render   # and print an ASCII preview
    (needs nothing beyond the Python stdlib: this file decodes/encodes PNGs itself
    via tools/pnglib.py)

Sprites produced into  src/main/resources/assets/immersivehealth/textures/item/:

  bloodied_bandage  the bandage sprite with deterministic blood-bandage recolor
  tourniquet        re-drawn from the photo reference: black strap loop, white
                    TIME band with red keeper, dark windlass rod, buckle
  clotting_agent    the procoagulant injection bottle: the emin empty-bottle
                     flat with its 16-px content window tinted crimson (the
                     injection bottles are FLAT items upstream — the bottle geo
                     jar is the pill-bottle/family shape)
  anticoagulant     the same empty bottle flat with a blue content window
  zombicideantiseruminjection the same empty bottle flat with a brown content
                     window: the antiserum injection bottle
  ibru              the lamivudine powder mound recolored to ibuprofen's amber:
                     ibru is the substance's powder role (the LAMIVUDINE /
                     LAMIVUDINEPOWDER pattern), so its art loses the banded
                     tablet look and reads as a powder heap

Regeneration is safe: every sprite is derived deterministically (fixed pixel map,
no RNG) and overwrites only its own file.
"""
import argparse
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)

from pnglib import read_png, render, write_png  # noqa: E402

ROOT = os.path.dirname(HERE)
OUT = os.path.join(ROOT, "src/main/resources/assets/immersivehealth/textures/item")

# Palette language shared with the originals.
OUTLINE = (45, 37, 36, 255)
HARD_SHADE = (50, 50, 54, 255)
CLEAR = (0, 0, 0, 0)

def blank():
    return [[CLEAR for _ in range(16)] for _ in range(16)]

def put(px, x, y, color):
    if 0 <= x < 16 and 0 <= y < 16:
        px[y][x] = color

def rect(px, x0, y0, x1, y1, color):
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            put(px, x, y, color)

def outline_around(px, x0, y0, x1, y1):
    """1px silhouette border around a solid rect (does not overwrite the fill)."""
    for x in range(x0 - 1, x1 + 2):
        put(px, x, y0 - 1, OUTLINE)
        put(px, x, y1 + 1, OUTLINE)
    for y in range(y0 - 1, y1 + 2):
        put(px, x0 - 1, y, OUTLINE)
        put(px, x1 + 1, y, OUTLINE)


# ---------------------------------------------------------------- tourniquet
# The CAT the photo shows: a black strap gone all the way round into a loop, a
# white TIME band on the right arc with the red keeper band under it, the dark
# windlass rod you turn lying above, and the buckle at the bottom. On 16px the
# read is black ring + white patch + red sliver + rod.
def draw_tourniquet():
    import math
    px = blank()
    STRAP = (38, 36, 38, 255)        # black webbing
    STRAP_LO = (22, 21, 22, 255)     # strap underside / outline replacement
    STRAP_HI = (58, 56, 58, 255)     # webbing sheen
    ROD = (66, 66, 70, 255)          # grey-black windlass rod
    ROD_LO = (44, 44, 47, 255)
    WHITE = (238, 238, 238, 255)     # the TIME band
    WHITE_LO = (176, 176, 180, 255)  # its text/shadow line
    RED = (168, 46, 52, 255)         # the keeper band under the TIME band
    BUCKLE = (52, 52, 56, 255)
    BUCKLE_HI = (84, 84, 88, 255)

    # The loop: a 2px-thick black ring, centred, with a sheen on the upper-left arc.
    cx = cy = 7.5
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - cx, y - cy)
            if 4.1 <= d <= 6.6:
                px[y][x] = STRAP_LO if d > 6.0 else STRAP
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - cx, y - cy)
            if 4.1 <= d <= 5.4 and (y < cy and x < cx):
                px[y][x] = STRAP_HI

    # TIME band: white plate riding the right arc (the strap passes through it).
    rect(px, 9, 6, 13, 8, WHITE)
    rect(px, 9, 8, 10, 8, WHITE_LO)
    put(px, 13, 6, WHITE_LO)
    # Red keeper band right under it.
    rect(px, 9, 9, 12, 10, RED)
    put(px, 9, 10, (120, 32, 38, 255))

    # Windlass rod above the ring, horizontal, with stub ends.
    rect(px, 3, 2, 12, 2, ROD)
    rect(px, 3, 3, 12, 3, ROD_LO)
    put(px, 3, 2, ROD_LO)
    put(px, 12, 2, ROD_LO)
    put(px, 2, 2, (28, 28, 30, 255))
    put(px, 13, 2, (28, 28, 30, 255))

    # Buckle: the blocky keeper at the bottom of the loop.
    rect(px, 5, 13, 9, 14, BUCKLE)
    rect(px, 6, 13, 8, 13, BUCKLE_HI)
    put(px, 5, 14, STRAP_LO)
    put(px, 9, 14, STRAP_LO)
    return px


# ---------------------------------------------------------------- injection bottles
# The injection bottles are FLAT 16x16 items upstream — emin.png (the empty
# bottle) whose ONLY per-substance difference is a 16-pixel content window at
# rows 10-11, x 4-11: the substance colour seen through the glass (verified:
# emin vs broadspectrumantibioticsinjection differ in exactly those 16 pixels,
# a luma-preserving pale khaki tint). Each substance flat is therefore the
# EMPTY bottle with its content window tinted — grey bottle, coloured content,
# the same "coloured = filled" language as every other container family.
def _tint_content(dark, light):
    """Recolor emin's 16-px content window to the dark/light substance pair,
    preserving each pixel's relative brightness so the glazing shades survive."""
    src, w, h = read_png(os.path.join(OUT, "emin.png"))
    assert (w, h) == (16, 16)
    px = [[(r, g, b, a) for (r, g, b, a) in row] for row in src]
    for y in range(10, 12):
        for x in range(4, 12):
            r, g, b, a = px[y][x]
            if a < 32:
                continue
            t = max(0.0, min(1.0, ((r + g + b) / 3 - 56) / 66))
            target = light if t > 0.5 else dark
            mixed = tuple(int(ch * (1 - t) + tch * t) for ch, tch in zip((r, g, b), target))
            px[y][x] = (*mixed, a)
    return px


def draw_procoagulant_flat():
    """clotting_agent.png — the empty injection bottle with a crimson content
    window: the procoagulant injection bottle."""
    return _tint_content((121, 24, 42), (226, 80, 92))


def draw_anticoagulant_flat():
    """anticoagulant.png — the same bottle with a blue content window."""
    return _tint_content((28, 52, 124), (84, 120, 205))


def draw_zombicide_antiserum_flat():
    """zombicideantiseruminjection.png — the empty injection bottle with a brown
    content window: the antiserum injection bottle."""
    return _tint_content((102, 64, 28), (149, 110, 59))


def draw_oral_liquid_bottle_flat(dark, light):
    """oral_liquid_bottle.png — emptoral.png with tinted content window."""
    return draw_medicine_bottle_flat(dark, light)


OUTLINE_LUM = 90


def _lerp(a, b, t):
    return tuple(int(a[i] * (1 - t) + b[i] * t) for i in range(3))


def _ramp(shadow, base, hi, t):
    return _lerp(shadow, base, t * 2) if t < 0.5 else _lerp(base, hi, (t - 0.5) * 2)


def _recolor_ramp(px, ramp_for):
    pts = [(x, y) for y in range(16) for x in range(16) if px[y][x][3] >= 32]
    lum = lambda p: sum(p[:3]) / 3
    body = [lum(px[y][x]) for x, y in pts if lum(px[y][x]) >= OUTLINE_LUM]
    lo, hi_l = (min(body), max(body)) if body else (0, 255)
    for x, y in pts:
        r, g, b, a = px[y][x]
        l = (r + g + b) / 3
        if l < OUTLINE_LUM:
            sh = ramp_for(x, y)[0]
            px[y][x] = (int(sh[0] * 0.55), int(sh[1] * 0.55), int(sh[2] * 0.55), a)
            continue
        t = (l - lo) / max(1, hi_l - lo)
        px[y][x] = (*_ramp(*ramp_for(x, y), t), a)
    return px


def draw_pill_flat(ramp):
    src, w, h = read_png(os.path.join(OUT, "ibuprofen.png"))
    px = [[tuple(p) for p in row] for row in src]
    return _recolor_ramp(px, lambda x, y: ramp)


def draw_capsule_flat(ramp_a, ramp_b):
    src, w, h = read_png(os.path.join(OUT, "maobinhibitor.png"))
    px = [[tuple(p) for p in row] for row in src]
    pts = [(x, y) for y in range(16) for x in range(16) if px[y][x][3] >= 32]
    mid = sum(x - y for x, y in pts) / len(pts)
    return _recolor_ramp(px, lambda x, y: ramp_a if (x - y) > mid else ramp_b)


def draw_ibru_powder_flat():
    """ibru.png — the lamivudine powder mound recolored to ibuprofen's amber.

    ibru is the substance's POWDER role (the lamivudine/lamivudinepowder pattern:
    one powder stock, one capsule), so its art has to read as a powder heap, not
    the banded tablet it shipped as. Source sprite: lamivudinepowder's mound —
    the established powder silhouette in this set. Ramp: orange sampled straight
    off ibuprofen's capsule bands so the pair stays one hue, and the outline
    darkens through the ramp's shadow (the _recolor_ramp contract)."""
    src, w, h = read_png(os.path.join(OUT, "lamivudinepowder.png"))
    assert (w, h) == (16, 16)
    px = [[tuple(p) for p in row] for row in src]
    IBU = ((96, 57, 20), (182, 110, 45), (228, 178, 105))
    return _recolor_ramp(px, lambda x, y: IBU)


PURPLE = ((90, 40, 130), (150, 80, 190), (205, 150, 235))
RED = ((90, 16, 28), (160, 30, 40), (225, 80, 80))
WHITE = ((170, 172, 182), (225, 225, 230), (255, 255, 255))

# ----------------------------------------------------------- supplement families
# The supplement pipeline (pill / powder / medicine bottle / injection bottle /
# high-dose injection / contaminated high-dose) is one palette per substance,
# reused everywhere a substance colour enters art: the ramp triplets below feed
# the pill recolour, (dark, light) pairs feed the glass-window tints, the 64px
# high-dose sheets and the fluid block textures.
#
# The hues are chosen to be absent from the rest of the palette so the three
# supplement substances identify at a glance against every other family:
#   magenta      (multivitamin)  — no other family sits this close to violet
#   peacock cyan (multimineral)  — distinct from adrenaline's darker teal
#   deep violet  (complete supp) — distinct from the gram-negative purples
# Fluids (block/") use the same hue slightly darkened for still and further
# for flow, matching how the coagulant fluids pair their still/flow sheets.
MV_DARK, MV_LIGHT = (120, 16, 110), (235, 90, 210)
MM_DARK, MM_LIGHT = (10, 105, 125), (95, 220, 240)
CS_DARK, CS_LIGHT = (70, 25, 130), (185, 105, 240)

MULTIVITAMIN_RAMP = (MV_DARK, (200, 40, 180), MV_LIGHT)
MULTIMINERAL_RAMP = (MM_DARK, (30, 175, 200), MM_LIGHT)
COMPLETE_SUPPLEMENT_RAMP = (CS_DARK, (130, 50, 195), CS_LIGHT)

def draw_pill_flat(ramp):
    src, w, h = read_png(os.path.join(OUT, "ibuprofen.png"))
    px = [[tuple(p) for p in row] for row in src]
    return _recolor_ramp(px, lambda x, y: ramp)


def draw_medicine_bottle_flat(dark, light):
    """medicine_bottle.png — emptoral.png with tinted content window."""
    src, w, h = read_png(os.path.join(OUT, "emptoral.png"))
    assert (w, h) == (16, 16)
    px = [[(r, g, b, a) for (r, g, b, a) in row] for row in src]
    for y in range(10, 14):
        for x in range(4, 12):
            r, g, b, a = px[y][x]
            if a < 32:
                continue
            t = max(0.0, min(1.0, ((r + g + b) / 3 - 56) / 66))
            target = light if t > 0.5 else dark
            mixed = tuple(int(ch * (1 - t) + tch * t) for ch, tch in zip((r, g, b), target))
            px[y][x] = (*mixed, a)
    return px
    """zombicideantiseruminjection.png — the empty injection bottle with a brown
    content window: the antiserum injection bottle. Grey glass body with a brown
    streak of content where procoagulant's clotting_agent shows crimson."""
    return _tint_content((102, 64, 28), (149, 110, 59))


# -------------------------------------------------------------- bloodied bandage
# The bandage sprite, with a deterministic blood recolor — same shape (it IS the
# same dressing), plus the soaked patches after the wound has run.
def draw_bloodied_bandage():
    src, w, h = read_png(os.path.join(OUT, "bandage.png"))
    assert (w, h) == (16, 16)
    # Blotch centres in the light bandage fill. Blended by distance so the edges
    # of a stain darken, not snap.
    BLOOD_DARK = (108, 34, 36)
    BLOOD_MID = (146, 54, 44)
    centres = [(5, 5), (9, 8), (7, 12), (11, 12)]
    px = [[(r, g, b, a) for (r, g, b, a) in row] for row in src]
    for y in range(16):
        for x in range(16):
            r, g, b, a = px[y][x]
            if a < 16:
                continue
            lum = (r + g + b) / 3
            if lum < 140:  # outline and shading stay: blood does not repaint the thread
                continue
            d = min(abs(x - cx) + abs(y - cy) for cx, cy in centres)
            if d > 3:
                continue
            t = (3 - d) / 3  # 1 at the core, 0 at the rim
            target = BLOOD_DARK if t > 0.6 else BLOOD_MID
            mixed = tuple(int(ch * (1 - t) + tch * t) for ch, tch in zip((r, g, b), target))
            px[y][x] = (*mixed, 255)
    return px


# ---------------------------------------------------------------- coagulant pipeline
# The injection pipeline (powder -> solution bucket -> filled bottle -> syringe)
# is generated in one language: take the EMPTY container's own art and recolor
# only its content pixels to the drug's crimson/blue pair, luma-preserving, so
# shading stays and "coloured = filled" holds across every family.
PROCOAGULANT_DARK = (121, 24, 42)
PROCOAGULANT_LIGHT = (226, 80, 92)
ANTICOAGULANT_DARK = (28, 52, 124)
ANTICOAGULANT_LIGHT = (84, 120, 205)
ZOMBICIDE_ANTISERUM_DARK = (102, 64, 28)
ZOMBICIDE_ANTISERUM_LIGHT = (149, 110, 59)
MORPHINE_DARK = (20, 40, 120)
MORPHINE_LIGHT = (60, 90, 180)
ADRENALINE_DARK = (20, 120, 110)
ADRENALINE_LIGHT = (60, 180, 170)
PINK_DARK = (220, 120, 150)
PINK_LIGHT = (250, 180, 200)

def _luma_mix(r, g, b, dark, light):
    """Map one pixel's brightness to a point between the dark and light drug
    tones, and blend the target onto it — the recolor the bottle flats use."""
    lum = (r + g + b) / 3
    spread = max(light) - min(dark)
    t = max(0.0, min(1.0, (lum - min(dark)) / max(1, spread)))
    target = light if t > 0.5 else dark
    return tuple(int(ch * (1 - t) + tch * t) for ch, tch in zip((r, g, b), target))

# ------------------------------------------------------- substance colour lookup
# (dark, light) pair per pipeline key. The drawers below resolve through this
# table instead of an if-chain, which is what lets the supplement substances
# join without five copies of the same else-if ladder.
KEYS = {
    "procoagulant": (PROCOAGULANT_DARK, PROCOAGULANT_LIGHT),
    "anticoagulant": (ANTICOAGULANT_DARK, ANTICOAGULANT_LIGHT),
    "zombicide": (ZOMBICIDE_ANTISERUM_DARK, ZOMBICIDE_ANTISERUM_LIGHT),
    "morphine": (MORPHINE_DARK, MORPHINE_LIGHT),
    "adrenaline": (ADRENALINE_DARK, ADRENALINE_LIGHT),
    "pink": (PINK_DARK, PINK_LIGHT),
    "multivitamin": (MV_DARK, MV_LIGHT),
    "multimineral": (MM_DARK, MM_LIGHT),
    "complete": (CS_DARK, CS_LIGHT),
}


def _key(k):
    return KEYS[k]


def _draw_syringe_flat(k):
    """procoagulant_syringe.png / anticoagulant_syringe.png — the empty syringe
    flat (highdosesyringe.png) with the content pixels of the filled reference
    (broadspectrumantibioticssyringe.png, a 21-px window at rows 4-9, x 5-10)
    tinted to the drug's palette."""
    base, w, h = read_png(os.path.join(OUT, "highdosesyringe.png"))
    ref, _, _ = read_png(os.path.join(OUT, "broadspectrumantibioticssyringe.png"))
    dark, light = _key(k)
    px = [[(r, g, b, a) for (r, g, b, a) in row] for row in base]
    for y in range(h):
        for x in range(w):
            if ref[y][x] == base[y][x]:
                continue
            r, g, b, a = px[y][x]
            if a < 32:
                continue
            px[y][x] = (*_luma_mix(r, g, b, dark, light), a)
    return px

def _draw_syringe_sheet(k):
    """inject_procoagulant.png / inject_anticoagulant.png — the 64x64 geo sheet
    for the filled syringe. inject2.png is the upstream filled sheet (green
    content); the drug sheets are that sheet with its green-dominant content
    pixels remapped, so fill marks and shading survive untouched."""
    src, w, h = read_png(os.path.join(OUT, "inject2.png"))
    dark, light = _key(k)
    px = [[(r, g, b, a) for (r, g, b, a) in row] for row in src]
    for y in range(h):
        for x in range(w):
            r, g, b, a = px[y][x]
            if a < 32:
                continue
            if not (g > r + 24 and g > b + 24):  # green content only, not fill greys
                continue
            px[y][x] = (*_luma_mix(r, g, b, dark, light), a)
    return px

def _draw_powder_flat(k):
    """procoagulant_powder.png / anticoagulant_powder.png — the pouch flat
    (p1.png) with its saturated content pixels (75 px of greenish powder)
    remapped to the drug's palette. Outline, label and strings stay grey."""
    src, w, h = read_png(os.path.join(OUT, "p1.png"))
    dark, light = _key(k)
    px = [[(r, g, b, a) for (r, g, b, a) in row] for row in src]
    for y in range(h):
        for x in range(w):
            r, g, b, a = px[y][x]
            if a < 32:
                continue
            if max(r, g, b) - min(r, g, b) <= 40:  # keep the desaturated parts
                continue
            px[y][x] = (*_luma_mix(r, g, b, dark, light), a)
    return px

def draw_procoagulant_syringe_flat():
    return _draw_syringe_flat("procoagulant")

def draw_anticoagulant_syringe_flat():
    return _draw_syringe_flat("anticoagulant")

def draw_morphine_syringe_flat():
    return _draw_syringe_flat("morphine")

def draw_morphine_syringe_sheet():
    return _draw_syringe_sheet("morphine")

def draw_adrenaline_syringe_flat():
    return _draw_syringe_flat("adrenaline")

def draw_adrenaline_syringe_sheet():
    return _draw_syringe_sheet("adrenaline")

def draw_contaminated_morphine_syringe_flat():
    """contaminated morphine syringe with red tip."""
    px = _draw_syringe_flat("morphine")
    for (x, y) in [(1,13),(2,13),(3,13),(1,14),(2,14)]:
        px[y][x] = (140, 4, 4, 255)
    for (x, y) in [(2,12),(3,12)]:
        px[y][x] = (204, 122, 122, 255)
    return px

def draw_contaminated_adrenaline_syringe_flat():
    """contaminated adrenaline syringe with red tip."""
    px = _draw_syringe_flat("adrenaline")
    for (x, y) in [(1,13),(2,13),(3,13),(1,14),(2,14)]:
        px[y][x] = (140, 4, 4, 255)
    for (x, y) in [(2,12),(3,12)]:
        px[y][x] = (204, 122, 122, 255)
    return px

def draw_contaminated_zombicide_syringe_flat():
    """contaminatedzombicidesyringe.png — zombicide syringe with red tip."""
    px = _draw_syringe_flat("zombicide")
    # Red tip at needle (rows 12-14, x 1-3), matching contaminatedribavirinsyringes
    for (x, y) in [(1,13),(2,13),(3,13),(1,14),(2,14)]:
        px[y][x] = (140, 4, 4, 255)
    for (x, y) in [(2,12),(3,12)]:
        px[y][x] = (204, 122, 122, 255)
    px[12][1] = (117, 7, 7, 255) if False else px[12][1]
    return px

def draw_pink_syringe_flat():
    return _draw_syringe_flat("pink")

def draw_pink_syringe_sheet():
    return _draw_syringe_sheet("pink")

def draw_contaminated_pink_syringe_flat():
    px = _draw_syringe_flat("pink")
    for (x, y) in [(1,13),(2,13),(3,13),(1,14),(2,14)]:
        px[y][x] = (140, 4, 4, 255)
    for (x, y) in [(2,12),(3,12)]:
        px[y][x] = (204, 122, 122, 255)
    return px

def draw_pink_oral_liquid_bottle_flat():
    return draw_medicine_bottle_flat(PINK_DARK, PINK_LIGHT)

def draw_zombicide_antiserum_syringe_flat():
    return _draw_syringe_flat("zombicide")

def draw_zombicide_antiserum_syringe_sheet():
    return _draw_syringe_sheet("zombicide")

def draw_procoagulant_syringe_sheet():
    return _draw_syringe_sheet("procoagulant")

def draw_anticoagulant_syringe_sheet():
    return _draw_syringe_sheet("anticoagulant")

def draw_procoagulant_powder_flat():
    return _draw_powder_flat("procoagulant")

def draw_anticoagulant_powder_flat():
    return _draw_powder_flat("anticoagulant")


# ---------------------------------------------------------------- coagulant fluid textures
# The solution fluids need block textures (the fluid renderer's still/flow pair;
# the same name language as protoplasm2 / protoplasm2flow). Static 16x16 painted
# liquids: the substance colour with lighter vertical streaks (still) and
# diagonal streaks (flow), so the read is "liquid" and not "flat colour".
def _draw_fluid(color, streak, flow):
    """A static 16x16 liquid: the substance colour with regular lighter
    streaks, diagonal for the flow sheet so the moving texture reads as flow."""
    base = [[(color[0], color[1], color[2], 255) for _ in range(16)] for _ in range(16)]
    for y in range(16):
        for x in range(16):
            if (y * 3 + x) % 7 == 0 or (x + (0 if not flow else y // 2)) % 11 == 0:
                base[y][x] = (streak[0], streak[1], streak[2], 255)
    return base

def draw_procoagulant_fluid():
    return _draw_fluid((155, 32, 48), (196, 54, 72), False)

def draw_procoagulant_fluid_flow():
    return _draw_fluid((118, 22, 36), (150, 40, 56), True)

def draw_anticoagulant_fluid():
    return _draw_fluid((40, 84, 176), (70, 116, 210), False)

def draw_anticoagulant_fluid_flow():
    return _draw_fluid((30, 62, 140), (54, 92, 170), True)


# (name, drawer, square size). Sizes differ: the flats are 16x16; geo sheets
# (none currently) would be 64x64. See the injection-bottle section for the
# language: an "empty" container flat with its content window tinted.
def draw_pill_flat_default():    return draw_pill_flat(PURPLE)

def draw_capsule_flat_default(): return draw_capsule_flat(RED, WHITE)

def draw_oral_liquid_bottle_flat_default():
    return draw_oral_liquid_bottle_flat((40, 80, 140), (80, 140, 200))

def draw_medicine_bottle_flat_default():
    return draw_medicine_bottle_flat((60, 100, 60), (120, 180, 120))


# ---------------------------------------------------------------- supplement pipeline
# One language across the family, mirroring the coagulant pipeline: pills are
# the ibuprofen ramp recolour, powders are the pouch recolour, the two bottles
# are the EMPTY container flats with tinted content windows (grey glass, tinted
# fill — "coloured = filled"), and the high-dose injection is the 64px sheet
# game: einject.png (the EMPTY high-dose syringe sheet the empty container
# draws) gets its fill region — exactly the pixels inject2 paints green over
# einject's transparent barrel — remapped to the substance pair. The
# contaminated variant reuses inject2.5's proven red-tip pixels on the same
# coordinates the upstream contaminated sheet puts them.
def _draw_einject_sheet(k):
    """einject_<substance>.png — the empty high-dose syringe sheet with the
    barrel fill (the 172 px inject2 paints green over the same einject base)
    remapped to the substance palette, luma-mixing along a fixed diagonal so
    the fill reads as liquid, not flat colour."""
    base, w, h = read_png(os.path.join(OUT, "einject.png"))
    ref, _, _ = read_png(os.path.join(OUT, "inject2.png"))
    dark, light = _key(k)
    px = [[(r, g, b, a) for (r, g, b, a) in row] for row in base]
    for y in range(h):
        for x in range(w):
            ref_px = ref[y][x]
            if ref_px == base[y][x]:
                continue
            # The four glass-sparkle pixels inject2 repainted (not fill, not
            # substance): carry inject2's own answer so the sheet matches the
            # reference exactly outside the fill region.
            if not (ref_px[1] > ref_px[0] + 24 and ref_px[1] > ref_px[2] + 24):
                px[y][x] = ref_px
                continue
            # The fill is one flat green (91,175,70) everywhere — there is no
            # luma information to preserve, so a blend would leave the green
            # channel and read as mud. Direct ramp instead: a fixed diagonal
            # pattern picks where between the dark and light substance tones
            # each pixel sits, which is how the fluid sheets fake shading.
            t = ((x * 3 + y * 5) % 11) / 11.0
            target = _lerp(dark, light, t)
            px[y][x] = (*target, 255)
    return px


def _draw_contaminated_einject_sheet(k):
    """contaminated_einject_<substance>.png — the filled sheet with inject2.5's
    red-tip pixels (the contaminated language upstream established: the glass
    around the needle turns dirty red) copied on top, positions and colours
    straight from the reference so the marker lands identically every time."""
    px = _draw_einject_sheet(k)
    src = read_png(os.path.join(OUT, "inject2.5.png"))[0]
    for y in range(64):
        for x in range(64):
            r, g, b, a = src[y][x]
            if a < 32 or not (r > g + 40 and r > b + 40):
                continue
            px[y][x] = (r, g, b, a)
    return px


def _draw_inject_sheet(k):
    """inject_<substance>.png — the 64x64 sheet for the real (non-high-dose)
    filled syringe: inject2.png with its green-dominant content pixels remapped
    to the substance palette along the same fixed diagonal the einject sheets
    use, so every supplement sheet shares one shading language. This replaces
    the former placeholder copy of inject_procoagulant."""
    src, w, h = read_png(os.path.join(OUT, "inject2.png"))
    dark, light = _key(k)
    px = [[(r, g, b, a) for (r, g, b, a) in row] for row in src]
    for y in range(h):
        for x in range(w):
            r, g, b, a = px[y][x]
            if a < 32 or not (g > r + 24 and g > b + 24):
                continue
            t = ((x * 3 + y * 5) % 11) / 11.0
            px[y][x] = (*_lerp(dark, light, t), a)
    return px


def _draw_contaminated_syringe_flat(k):
    """contaminated_<substance>_syringe.png — the filled syringe flat with the
    red contaminated-tip marker at the needle, the exact pixel language the
    existing contaminated syringe flats use (contaminatedmorphinesyringe etc.)."""
    px = _draw_syringe_flat(k)
    for (x, y) in [(1, 13), (2, 13), (3, 13), (1, 14), (2, 14)]:
        px[y][x] = (140, 4, 4, 255)
    for (x, y) in [(2, 12), (3, 12)]:
        px[y][x] = (204, 122, 122, 255)
    return px


def _supplement_bottle_flat(dark, light):
    """<prefix>_bottle.png — the medicine-bottle flat with its content window
    tinted to the substance pair. The reference glass window is
    semi-transparent (alphas down to 35), which makes a dark substance read
    as an untextured bottle at 16px; the window is forced opaque so the fill
    is visible the way the injection bottle's window reads. Same coordinates
    _tint_content paints (rows 10-11, x 4-11)."""
    px = draw_medicine_bottle_flat(dark, light)
    for y in (10, 11):
        for x in range(4, 12):
            r, g, b, a = px[y][x]
            if a >= 32:
                px[y][x] = (r, g, b, 255)
    return px


def _supplement_sprites(prefix, k, ramp):
    return {
        f"{prefix}_pill.png": (lambda: draw_pill_flat(ramp), 16),
        f"{prefix}_powder.png": (lambda: _draw_powder_flat(k), 16),
        f"{prefix}_bottle.png": (lambda: _supplement_bottle_flat(*_key(k)), 16),
        f"{prefix}_injectionbottle.png": (lambda: _tint_content(*_key(k)), 16),
        # Flat syringe icons for the GUI: the displaysettings files need a
        # layer0 sprite per substance (the GUI perspective is a baked
        # item/generated model, not the geo renderer). The clean flat serves
        # both the injection and the filled high-dose syringe icons.
        f"{prefix}_syringe.png": (lambda: _draw_syringe_flat(k), 16),
        f"contaminated_{prefix}_syringe.png": (lambda: _draw_contaminated_syringe_flat(k), 16),
        f"inject_{prefix}.png": (lambda: _draw_inject_sheet(k), 64),
        f"einject_{prefix}.png": (lambda: _draw_einject_sheet(k), 64),
        f"contaminated_einject_{prefix}.png": (lambda: _draw_contaminated_einject_sheet(k), 64),
    }


SUPPLEMENT_SPRITES = {}
SUPPLEMENT_SPRITES.update(_supplement_sprites("multivitamin", "multivitamin", MULTIVITAMIN_RAMP))
SUPPLEMENT_SPRITES.update(_supplement_sprites("multimineral", "multimineral", MULTIMINERAL_RAMP))
SUPPLEMENT_SPRITES.update(_supplement_sprites("complete_supplement", "complete", COMPLETE_SUPPLEMENT_RAMP))


def _supplement_fluids(prefix, k):
    # The fluid blocks reuse the substance hue barely darkened for still and
    # 78% for flow — the pairing procoagulant.png / procoagulantflow.png uses.
    dark, light = _key(k)
    still_c = ((dark[0] + light[0]) // 2, (dark[1] + light[1]) // 2, (dark[2] + light[2]) // 2)
    still_s = tuple(min(255, c + 28) for c in light)
    flow_c = tuple(int(c * 0.78) for c in still_c)
    flow_s = tuple(int(c * 0.78) for c in still_s)
    return {
        f"{prefix}.png": (lambda: _draw_fluid(still_c, still_s, False), 16),
        f"{prefix}flow.png": (lambda: _draw_fluid(flow_c, flow_s, True), 16),
    }


SUPPLEMENT_BLOCKS = {}
SUPPLEMENT_BLOCKS.update(_supplement_fluids("multivitamin", "multivitamin"))
SUPPLEMENT_BLOCKS.update(_supplement_fluids("multimineral", "multimineral"))
SUPPLEMENT_BLOCKS.update(_supplement_fluids("complete_supplement", "complete"))

SPRITES = {
    "tourniquet.png": (draw_tourniquet, 16),
    "bloodied_bandage.png": (draw_bloodied_bandage, 16),
    "clotting_agent.png": (draw_procoagulant_flat, 16),
    "anticoagulant.png": (draw_anticoagulant_flat, 16),
    "zombicideantiseruminjection.png": (draw_zombicide_antiserum_flat, 16),
    "procoagulant_powder.png": (draw_procoagulant_powder_flat, 16),
    "anticoagulant_powder.png": (draw_anticoagulant_powder_flat, 16),
    "procoagulant_syringe.png": (draw_procoagulant_syringe_flat, 16),
    "anticoagulant_syringe.png": (draw_anticoagulant_syringe_flat, 16),
    "zombicideantiserumsyringe.png": (draw_zombicide_antiserum_syringe_flat, 16),
    "contaminatedzombicidesyringe.png": (draw_contaminated_zombicide_syringe_flat, 16),
    "morphinesyringe.png": (draw_morphine_syringe_flat, 16),
    "adrenalinesyringe.png": (draw_adrenaline_syringe_flat, 16),
    "contaminatedmorphinesyringe.png": (draw_contaminated_morphine_syringe_flat, 16),
    "contaminatedadrenalinesyringe.png": (draw_contaminated_adrenaline_syringe_flat, 16),
    "metronidazolesyringe.png": (draw_pink_syringe_flat, 16),
    "contaminatedmetronidazolesyringe.png": (draw_contaminated_pink_syringe_flat, 16),
    "inject_metronidazole.png": (draw_pink_syringe_sheet, 64),
    "inject_morphine.png": (draw_morphine_syringe_sheet, 64),
    "inject_adrenaline.png": (draw_adrenaline_syringe_sheet, 64),
    "pill.png": (draw_pill_flat_default, 16),
    "capsule.png": (draw_capsule_flat_default, 16),
    "ibru.png": (draw_ibru_powder_flat, 16),
    "medicine_bottle.png": (draw_medicine_bottle_flat_default, 16),
    "oral_liquid_bottle.png": (draw_oral_liquid_bottle_flat_default, 16),
    "metronidazoleoralliquidbottle.png": (draw_pink_oral_liquid_bottle_flat, 16),
    "inject_procoagulant.png": (draw_procoagulant_syringe_sheet, 64),
    "inject_anticoagulant.png": (draw_anticoagulant_syringe_sheet, 64),
    "inject_zombicide.png": (draw_zombicide_antiserum_syringe_sheet, 64),
}

# Fluid textures live under textures/block/, not textures/item/.
BROTHER_OUT = os.path.join(ROOT, "src/main/resources/assets/immersivehealth/textures/block")
BLOCKS = {
    "procoagulant.png": (draw_procoagulant_fluid, 16),
    "procoagulantflow.png": (draw_procoagulant_fluid_flow, 16),
    "anticoagulant.png": (draw_anticoagulant_fluid, 16),
    "anticoagulantflow.png": (draw_anticoagulant_fluid_flow, 16),
}

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--render", action="store_true", help="print an ASCII preview")
    show = ap.parse_args().render
    for name, (drawer, size) in {**SPRITES, **SUPPLEMENT_SPRITES}.items():
        px = drawer()
        write_png(os.path.join(OUT, name), px, size, size)
        print(f"wrote item/{name} ({size}x{size})")
        if show:
            render(px, size, size)
    for name, (drawer, size) in {**BLOCKS, **SUPPLEMENT_BLOCKS}.items():
        px = drawer()
        write_png(os.path.join(BROTHER_OUT, name), px, size, size)
        print(f"wrote block/{name} ({size}x{size})")

if __name__ == "__main__":
    main()
