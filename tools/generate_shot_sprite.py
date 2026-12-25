# /// script
# requires-python = ">=3.9"
# dependencies = ["pillow"]
# ///
"""Generate the shots: the bat's lance and the fireball everything hostile throws, four frames of each,
in every colorway that fires them - and the hit each one leaves where it is spent, in the same
colorways.

Kept as a script rather than a loose PNG so the pixel art stays editable: tweak the maps below
and re-run, instead of reverse-engineering colors out of the image.

    uv run tools/generate_shot_sprite.py

Both point right, which is the only direction the *player* fires; enemy shots travel left and are
turned by `FacingSystem`, so one drawing serves every heading.

The two are different shapes on purpose. The screen can hold the bat's shots and a boss's ring at
once, and which ones hurt has to be told at a glance, by day and in the dark, and by a player who does
not see the difference between their colors. So the bat's is a lance, long and slim and pointed, and
clean at its edges; and a hostile shot is a ball, round and heavy, in a near-black rim that stands it
out from the desert's pale noon as well as from the cave, trailing a ragged flame.

Both burn as they fly. The lance's white heart throbs, and each throb sends bands of light running
back down it; the fireball's core rolls inside it and its flame licks. The outline of the part that
hurts never moves, so a shot keeps its shape at any speed and only the light inside it runs; four
frames loop, as the game plays them.

Fourteen colorways, laid out left to right and addressed the way the enemy sheet is: each one's four
frames side by side, then the next one's. The player's is cyan, the next three are the cave's enemy
palettes from `generate_enemy_sprites.py` - violet, amber and crimson - the next three are the
jungle's shooters, the next is the desert's boss, the next five are the elites', one per
`ElitePalette`, and the last is the lagoon's boss - so a shot is the same color as whatever fired it.

Heavy Rounds makes the bat's bolts bigger, and `shotHeavy.png` draws its colorway again at each size,
a band of four frames per size, top to bottom, so that a bigger bolt is drawn rather than stretched.
Each is stouter than the last as well as bigger, its weight carried further forward, and it pushes a
bow wave off its shoulders, so that a heavy bolt looks like it lands harder and not only wider.

The hit (`impact.png`) is laid out the same way, six frames a colorway: a star of light where the shot
struck, its points thick at the root, opening into a ring that breaks up as it spreads, with sparks
thrown out past it. It is round,
so it needs no turning to match the way the shot came in, and it is a good deal smaller than a death's
blast: a hit is not a kill, and a tough enemy under fire would be lost behind effects the size of one.
"""

import pathlib
import random
from math import atan2, cos, floor, hypot, pi, sin, sqrt

from PIL import Image

# . transparent   f the tail's wisps   o the fireball's rim   d dim tail   c body   h hot core
# w white-hot heart
#
# The shots are drawn from their outlines rather than from a pixel map, so that the bat's can be drawn
# again at every size Heavy Rounds gives it: stretched nearest-neighbor, a pixel of art came out one
# pixel wide here and two there, and it went lumpy. Drawn at each size, it keeps the pixel density of
# the rest of the art, and a clean outline, at all of them.
#
# Its box is 24x12 at the base size, but the outline fills a column and a row less: a blit paints one
# column and one row short of its frame (`ComposeGraphics.drawPixmap`), and a nose drawn out to the
# last column was cut off there, to a straight line.
FRAME_WIDTH = 24
FRAME_HEIGHT = 12

FRAMES = 4

# --- the bat's lance ---
#
# Its outline, as a half-thickness along it from the tail's end (0) to the point (1), against the
# widest: widest at `shoulder`, drawn in to a point ahead of it by `nose`, and behind it tapering to a
# thread, bowed inward by a `taper` over 1.
LANCE = dict(shoulder=0.64, nose=0.55, taper=0.95)
# How much of its box's height it is at its widest.
LANCE_GIRTH = 0.78
# How much stouter each Heavy Rounds size is, and how much further forward its shoulder sits.
HEAVY_GIRTH = 0.03
HEAVY_SHOULDER = 0.035
# The bow waves a heavy bolt pushes off its shoulders, a size's worth of them: where along the bolt
# each springs from, and how far back it has been swept when it reaches the edge of the box.
BOW_WAVES = ((), ((0.66, 0.34),), ((0.7, 0.42), (0.5, 0.2)), ((0.74, 0.48), (0.56, 0.3), (0.38, 0.14)))
# The body inside it: how far in from the outline it starts, in pixels at the base size, and how far
# back it reaches. What is left round it is the dim glow, which edges it on a pale sky. Whatever is
# tuned here, the body has to stay the color most of it is drawn in: it is the light the shot gives.
LANCE_EDGE = 0.6
LANCE_BODY_FROM = 0.08
# The white heart, a spindle along its middle: frame by frame, where it starts and how thick it is at
# its thickest, in pixels at the base size. It ends just behind the point.
HEART = ((0.42, 1.2), (0.5, 0.9), (0.58, 0.6), (0.5, 0.9))
HEART_TO = 0.96
# The bands of light running back down it: how far apart, how wide, and how far they have got, frame by
# frame, all in pixels at the base size. They move a quarter of their spacing a frame, so the loop
# closes.
BAND_APART = 8.0
BAND_WIDTH = 1.5

# --- the fireball ---
#
# The ball: its middle along the frame, and its radius, rim and all, in pixels.
BALL_X = 17.4
BALL_RADIUS = 5.6
RIM_WIDTH = 1.25
# Its hot core and white heart, as radii, and where they have rolled to off the ball's middle, frame by
# frame: round, a little forward of it, where it is hottest.
CORE_RADIUS = 2.6
CORE_HEART = 1.5
CORE_ROLL = ((1.3, 0.0), (0.7, -0.8), (0.2, 0.0), (0.7, 0.8))
# Its flame, a tongue a row down from the top: how far back from the ball's middle each reaches, frame
# by frame, in pixels. The middle ones reach furthest, and which of them leads changes every frame.
TONGUES = (
    (0, 4, 8, 11, 12, 16, 13, 9, 7, 3, 0),
    (0, 3, 7, 9, 14, 14, 11, 12, 8, 4, 0),
    (0, 4, 6, 11, 12, 13, 15, 10, 8, 3, 0),
    (0, 5, 8, 10, 11, 15, 13, 11, 6, 4, 0),
)
# How much of each tongue is the body's color before it dims to the tail's.
TONGUE_LIT = 0.62

# The sizes Heavy Rounds draws the bat's bolts at, as `SHOT_SCALE_PER_LEVEL` and `MAX_SHOT_SIZE_LEVEL`
# in `CyanBatConstants` declare them: the box at each is the base box scaled and rounded, as the game
# rounds it. Only the bat's bolts grow, so only its colorway is drawn bigger, in `shotHeavy.png`.
SCALE_PER_LEVEL = 0.2
MAX_SIZE_LEVEL = 3

# One ramp per colorway: a part-transparent tail, a solid body, and a hot tip. The tip stays near
# white in every one of them - that is the part which reads as "this is moving fast" - so the hue
# lives in the body and the tail, where there is enough of it to carry a color. The hot core and the
# tail's wisps are worked out from these (see `palette`), so each colorway stays one ramp.
#
# The order is the order `EntityFactory` addresses them in: the player first, then the three enemy
# types in the order the enemy sheet lays them out.
COLORWAYS = (
    # player: cyan, the bat's own color
    {"d": (0, 140, 200, 180), "c": (0, 229, 255, 255), "w": (240, 255, 255, 255)},
    # SCOUT: violet
    {"d": (96, 40, 150, 180), "c": (176, 92, 232, 255), "w": (244, 222, 255, 255)},
    # SINE: amber
    {"d": (150, 78, 20, 180), "c": (232, 148, 44, 255), "w": (255, 240, 206, 255)},
    # ZIGZAG, and so the boss: crimson. The jungle's beetle fires these too - it is crimson.
    {"d": (140, 30, 50, 180), "c": (220, 66, 80, 255), "w": (255, 222, 216, 255)},
    # The jungle's own, from `generate_jungle_enemy_sprites.py` and `generate_jungle_boss_sprite.py`.
    # SPITTER: magenta, the pod's color.
    {"d": (130, 30, 120, 180), "c": (228, 90, 204, 255), "w": (255, 226, 248, 255)},
    # WISP: flame orange.
    {"d": (170, 56, 20, 180), "c": (252, 140, 40, 255), "w": (255, 244, 200, 255)},
    # the Moth Queen: rose, and a touch paler than the spitter's so the two read apart mid-fight.
    {"d": (150, 50, 96, 180), "c": (240, 128, 170, 255), "w": (255, 236, 244, 255)},
    # The desert's, from `generate_desert_boss_sprite.py`. The Sand Wyrm: molten gold, the glow in
    # its throat. The desert's other shooters fire in colorways already here - the djinn in the
    # spitter's magenta, the scarab in crimson, an armed hawk in flame - because each of those is
    # the color of the thing firing it.
    {"d": (186, 104, 20, 180), "c": (255, 204, 64, 255), "w": (255, 250, 226, 255)},
    # The elites', one per `ElitePalette` in the order it declares them. An elite of any species can
    # wear any of them, so each body is exactly its palette's rim - the outside of its glow - and a
    # bolt is the color of the light around whatever fired it rather than of the creature inside.
    # SCARLET
    {"d": (150, 24, 40, 180), "c": (255, 56, 72, 255), "w": (255, 226, 228, 255)},
    # EMBER
    {"d": (160, 62, 14, 180), "c": (255, 122, 30, 255), "w": (255, 238, 214, 255)},
    # VENOM
    {"d": (40, 130, 24, 180), "c": (116, 238, 60, 255), "w": (236, 255, 226, 255)},
    # ULTRAVIOLET
    {"d": (84, 36, 160, 180), "c": (164, 88, 255, 255), "w": (240, 228, 255, 255)},
    # FUCHSIA
    {"d": (150, 24, 112, 180), "c": (255, 64, 196, 255), "w": (255, 226, 246, 255)},
    # The lagoon's, from `generate_lagoon_boss_sprite.py`. The Naga: neon pink, the light in its hood -
    # hotter and less violet than the fuchsia elite's, so the boss's spit and an elite's bolt read
    # apart. The lagoon's other shooters fire in colorways already here - the crab in crimson, the
    # puffer in amber, an armed krait in flame - each the color of the thing firing it.
    {"d": (160, 20, 80, 180), "c": (255, 61, 142, 255), "w": (255, 224, 238, 255)},
)

# How opaque a wisp is: the tail's own color, but as faint again as the tail.
WISP_ALPHA = 96

# How bright the fireball's rim is, against its tail's color.
RIM_SHADE = 0.28

# --- the hit -------------------------------------------------------------------------------------

# Odd, so the star has a middle pixel to be drawn around.
IMPACT_FRAME = 21
IMPACT_CENTER = IMPACT_FRAME // 2
TAU = 2.0 * pi

# Frame by frame, from the flash to the last sparks:
#   core     the white heart, as a radius out from the middle (a diamond, the shape a star's middle
#            takes on the grid)
#   halo     the hot core around it
#   rays     the star's four long points: how far they reach, the key of their tips and of the rest
#   diagonal its four short points: how far they reach, and their key
#   ring     the ring the flash opens into: its radius, key, how broken up it is, as 0..1, and half
#            how thick it is
#   sparks   how far out the sparks have flown, and their key
#
# The star is all there is for the first two frames and gone by the third: a hit is an instant, and
# what is left after it is light spreading out and going. It is big from the first frame, which lands
# under the number the hit knocks off and the white of the struck creature's flash, and has to reach
# out past both to be seen at all.
IMPACT = (
    dict(core=(1.5, "w"), halo=(3.0, "h"), rays=(7.5, "w", "h"), diagonal=(4.6, "h"), ring=None, sparks=None),
    dict(core=(2.0, "w"), halo=(3.6, "h"), rays=(8.5, "w", "h"), diagonal=(5.8, "c"), ring=None, sparks=(4.6, "w")),
    dict(core=(0.8, "w"), halo=(2.0, "h"), rays=None, diagonal=None, ring=(5.2, "c", 0.1, 0.95), sparks=(6.8, "h")),
    dict(core=None, halo=(0.8, "c"), rays=None, diagonal=None, ring=(7.2, "c", 0.35, 0.8), sparks=(8.3, "c")),
    dict(core=None, halo=None, rays=None, diagonal=None, ring=(8.7, "d", 0.5, 0.6), sparks=(9.4, "d")),
    dict(core=None, halo=None, rays=None, diagonal=None, ring=None, sparks=(10.2, "f")),
)

# How many sparks a hit throws, and how far each flies against the others, so they do not all land
# on the ring. Their headings are spread evenly round and then jittered, so none of them bunch up.
SPARK_COUNT = 9
# How much of a long point, from the middle out, is three pixels thick.
RAY_ROOT = 0.5
SPARK_REACH = (0.75, 1.2)
# How many arcs the ring is broken into as it spreads, each with a strength of its own: an arc goes
# once the ring's own `broken` passes it.
RING_ARCS = 23

SEED = 20261005

ASSETS = pathlib.Path(__file__).resolve().parent.parent / "assets"
TRANSPARENT = (0, 0, 0, 0)


def palette(ramp):
    """A colorway's whole palette: its ramp, the hot core between its body and its tip, the wisps, and
    the rim, its tail's color most of the way to black."""
    hot = tuple((a + b + 1) // 2 for a, b in zip(ramp["c"][:3], ramp["w"][:3])) + (255,)
    rim = tuple(round(a * RIM_SHADE) for a in ramp["d"][:3]) + (255,)
    return {**ramp, "h": hot, "f": ramp["d"][:3] + (WISP_ALPHA,), "o": rim}


def profile(u, shoulder, nose, taper):
    """The half-thickness of the lance's outline [u] of the way along it, against its widest."""
    if u >= 1 or u <= 0:
        return 0.0
    if u > shoulder:
        return (1 - (u - shoulder) / (1 - shoulder)) ** nose
    return (u / shoulder) ** taper


def box(level):
    """The bolt's box at Heavy Rounds size [level], and its scale: rounded half up, as roundToInt is."""
    scale = 1 + level * SCALE_PER_LEVEL
    return floor(FRAME_WIDTH * scale + 0.5), floor(FRAME_HEIGHT * scale + 0.5), scale


def lance(frame, level=0):
    """The bat's shot at Heavy Rounds size [level]."""
    frame_width, frame_height, scale = box(level)
    # The outline fills the box less its last column and row, which the blit never paints.
    width, height = frame_width - 1, frame_height - 1
    middle = height / 2
    heart_from, heart_thick = HEART[frame]
    shape = dict(LANCE, shoulder=LANCE["shoulder"] + HEAVY_SHOULDER * level)
    girth = LANCE_GIRTH + HEAVY_GIRTH * level

    grid = [["." for _ in range(frame_width)] for _ in range(frame_height)]
    for y in range(height):
        down = abs(y + 0.5 - middle)
        for x in range(width):
            u = (x + 0.5) / width
            half = profile(u, **shape) * middle * girth
            # The middle row is always drawn, or the thread of the tail and the point fall between
            # pixels.
            if down > half and not (down < 0.5 and u > 0.08):
                continue
            key = "d"
            if u > LANCE_BODY_FROM and (down <= half - LANCE_EDGE or down < 0.5):
                key = "c"
            # The bands lift the body they pass over to the core's color.
            run = ((width - x - 0.5) / scale - frame * BAND_APART / FRAMES + down / scale * 0.8)
            if run % BAND_APART < BAND_WIDTH and u < 0.86:
                key = "h" if key == "c" else key
            if heart_from < u < HEART_TO:
                along = (u - heart_from) / (HEART_TO - heart_from)
                # Thickest two thirds of the way along, as the lance is.
                thick = heart_thick * scale * min(along / 0.66, (1 - along) / 0.34) ** 0.6
                if down <= max(thick, 0.5):
                    key = "w"
                elif down <= thick + scale and key == "c":
                    key = "h"
            if x == width - 1:
                key = "w"
            grid[y][x] = key
    # The bow waves, thinning to a wisp as they are swept back, in what the outline leaves clear.
    for wave, (springs, swept) in enumerate(BOW_WAVES[level]):
        root = profile(springs, **shape) * middle * girth
        for step in range(width):
            back = step / width
            if back > springs - swept:
                break
            out = back / (springs - swept)
            down = root * (1 - 0.25 * out) + (middle - 0.5 - root * 0.75) * out
            x = int((springs - back) * width) - (frame + wave) % 2
            for y in (int(middle - down), height - 1 - int(middle - down)):
                if 0 <= x and 0 <= y < height and grid[y][x] == ".":
                    grid[y][x] = "d" if out < 0.6 else "f"
    # The thread of its tail comes and goes a pixel, as the end of a flame does.
    row = grid[height // 2]
    end = next(x for x, key in enumerate(row) if key != ".")
    row[end] = "f"
    if frame % 2:
        row[end] = "."
        row[end + 1] = "f"
    return grid


def fireball(frame):
    """What everything hostile throws."""
    width, height = FRAME_WIDTH - 1, FRAME_HEIGHT - 1
    middle = height / 2
    core_x, core_y = CORE_ROLL[frame]
    grid = [["." for _ in range(FRAME_WIDTH)] for _ in range(FRAME_HEIGHT)]
    for y in range(height):
        down = y + 0.5 - middle
        for x in range(width):
            across = x + 0.5 - BALL_X
            away = hypot(across, down)
            if away <= BALL_RADIUS - RIM_WIDTH:
                from_core = hypot(across - core_x, down - core_y)
                grid[y][x] = "w" if from_core <= CORE_HEART else "h" if from_core <= CORE_RADIUS else "c"
                continue
            # Behind the ball the flame, tongue by tongue; the rim closes round the rest of it.
            reach = TONGUES[frame][y]
            if across < -1.5 and -across <= reach:
                lit = -across <= reach * TONGUE_LIT and abs(down) < 3
                grid[y][x] = "f" if -across > reach - 1 else "c" if lit else "d"
            elif away <= BALL_RADIUS:
                grid[y][x] = "o"
    return grid


def impact(spec, sparks, arcs):
    size = IMPACT_FRAME
    middle = IMPACT_CENTER
    grid = [["." for _ in range(size)] for _ in range(size)]

    def put(x, y, key):
        if 0 <= x < size and 0 <= y < size:
            grid[y][x] = key

    if spec["ring"]:
        radius, key, broken, thick = spec["ring"]
        for y in range(size):
            for x in range(size):
                if abs(hypot(x - middle, y - middle) - radius) > thick:
                    continue
                arc = int((atan2(y - middle, x - middle) % TAU) / TAU * len(arcs)) % len(arcs)
                if arcs[arc] >= broken:
                    grid[y][x] = key

    if spec["rays"]:
        reach, tip, rest = spec["rays"]
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            for step in range(1, int(reach) + 1):
                put(middle + dx * step, middle + dy * step, tip if step > reach - 2 else rest)
                # Thick at the root, so it is a blade of light rather than a hair.
                if step <= reach * RAY_ROOT:
                    for side in (-1, 1):
                        put(middle + dx * step + dy * side, middle + dy * step + dx * side, "c")

    if spec["diagonal"]:
        reach, key = spec["diagonal"]
        for dx, dy in ((1, 1), (-1, 1), (1, -1), (-1, -1)):
            for step in range(1, int(reach / 1.414) + 1):
                put(middle + dx * step, middle + dy * step, key)

    for part in ("halo", "core"):
        if spec[part]:
            radius, key = spec[part]
            for y in range(size):
                for x in range(size):
                    if abs(x - middle) + abs(y - middle) <= radius:
                        grid[y][x] = key

    # Last, so a spark reads over the ring it is flying past. A bright one draws a streak behind it.
    if spec["sparks"]:
        flown, key = spec["sparks"]
        for heading, reach in sparks:
            distance = flown * reach
            put(round(middle + cos(heading) * distance), round(middle + sin(heading) * distance), key)
            if key in ("w", "h"):
                behind = distance - 1.2
                put(round(middle + cos(heading) * behind), round(middle + sin(heading) * behind), "c")
    return grid


def save(name, grids_of, width, height):
    """Every colorway's grids, as [grids_of] gives them for its index: each one's frames side by side
    and then the next colorway's."""
    frames = len(grids_of(0))
    sheet = Image.new("RGBA", (width * frames * len(COLORWAYS), height), TRANSPARENT)
    for index, ramp in enumerate(COLORWAYS):
        colors = palette(ramp)
        for frame, grid in enumerate(grids_of(index)):
            left = (index * frames + frame) * width
            for y, row in enumerate(grid):
                for x, key in enumerate(row):
                    if key != ".":
                        sheet.putpixel((left + x, y), colors[key])
    path = ASSETS / name
    sheet.save(path)
    print(f"{path} ({sheet.width}x{sheet.height}, {len(COLORWAYS)} colorways of {frames} frames of {width}x{height})")


def save_heavy(name):
    """The bat's lance at every size past the base one: a band of its frames per size, top to bottom,
    each frame as wide as its box."""
    bands = [(box(level), [lance(frame, level) for frame in range(FRAMES)])
             for level in range(1, MAX_SIZE_LEVEL + 1)]
    widest = max(width for (width, _, _), _ in bands)
    tall = sum(height for (_, height, _), _ in bands)
    sheet = Image.new("RGBA", (widest * FRAMES, tall), TRANSPARENT)
    colors = palette(COLORWAYS[0])
    top = 0
    for (width, height, _), grids in bands:
        for frame, grid in enumerate(grids):
            for y, row in enumerate(grid):
                for x, key in enumerate(row):
                    if key != ".":
                        sheet.putpixel((frame * width + x, top + y), colors[key])
        top += height
    path = ASSETS / name
    sheet.save(path)
    print(f"{path} ({sheet.width}x{sheet.height}, {len(bands)} sizes of {FRAMES} frames)")


def main() -> int:
    lances = [lance(frame) for frame in range(FRAMES)]
    fireballs = [fireball(frame) for frame in range(FRAMES)]
    # The player's colorway is the first; everything after it is hostile.
    save("shot.png", lambda index: fireballs if index else lances, FRAME_WIDTH, FRAME_HEIGHT)
    save_heavy("shotHeavy.png")

    rng = random.Random(SEED)
    sparks = [
        (index * TAU / SPARK_COUNT + rng.uniform(-0.25, 0.25), rng.uniform(*SPARK_REACH))
        for index in range(SPARK_COUNT)
    ]
    arcs = [rng.random() for _ in range(RING_ARCS)]
    impacts = [impact(spec, sparks, arcs) for spec in IMPACT]
    save("impact.png", lambda index: impacts, IMPACT_FRAME, IMPACT_FRAME)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
