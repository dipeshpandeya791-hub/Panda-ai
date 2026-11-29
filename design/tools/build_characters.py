#!/usr/bin/env python3
"""Generates every Panda and Spider SVG from one geometry source.

Usage:  python3 design/tools/build_characters.py      (standard library only)

Output rules (so Compose PathParser can read every shape):
  * only <svg>, <g> and <path> elements
  * absolute M / L / C / Z commands, transforms already baked into coordinates
  * flat colours, no CSS, no gradients, no text
All artwork is original and drawn on a 96x96 grid.
"""
import json
import math
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1] / "characters"
K = 0.5522847498  # cubic Bezier circle constant


# ---------- geometry -------------------------------------------------------
class Shape:
    def __init__(self, cmds, fill=None, stroke=None, width=0.0, opacity=1.0):
        self.cmds, self.fill, self.stroke = cmds, fill, stroke
        self.width, self.opacity = width, opacity

    def moved(self, fn):
        cmds = [(c, [fn(p) for p in pts]) for c, pts in self.cmds]
        return Shape(cmds, self.fill, self.stroke, self.width, self.opacity)

    def d(self):
        out = []
        for c, pts in self.cmds:
            nums = " ".join(f"{fmt(x)},{fmt(y)}" for x, y in pts)
            out.append(f"{c}{nums}")
        return " ".join(out)

    def svg(self):
        a = [f'd="{self.d()}"', f'fill="{self.fill or "none"}"']
        if self.stroke:
            a += [f'stroke="{self.stroke}"', f'stroke-width="{fmt(self.width)}"',
                  'stroke-linecap="round"', 'stroke-linejoin="round"']
        if self.opacity < 1:
            a.append(f'opacity="{fmt(self.opacity)}"')
        return f"<path {' '.join(a)}/>"


def fmt(v):
    s = f"{v:.2f}".rstrip("0").rstrip(".")
    return "0" if s in ("-0", "") else s


def rot(p, c, deg):
    a = math.radians(deg)
    x, y = p[0] - c[0], p[1] - c[1]
    return (c[0] + x * math.cos(a) - y * math.sin(a),
            c[1] + x * math.sin(a) + y * math.cos(a))


def ellipse(cx, cy, rx, ry, fill=None, angle=0, **kw):
    kx, ky = rx * K, ry * K
    cmds = [
        ("M", [(cx + rx, cy)]),
        ("C", [(cx + rx, cy + ky), (cx + kx, cy + ry), (cx, cy + ry)]),
        ("C", [(cx - kx, cy + ry), (cx - rx, cy + ky), (cx - rx, cy)]),
        ("C", [(cx - rx, cy - ky), (cx - kx, cy - ry), (cx, cy - ry)]),
        ("C", [(cx + kx, cy - ry), (cx + rx, cy - ky), (cx + rx, cy)]),
        ("Z", []),
    ]
    s = Shape(cmds, fill, **kw)
    return s.moved(lambda p: rot(p, (cx, cy), angle)) if angle else s


def circle(cx, cy, r, fill=None, **kw):
    return ellipse(cx, cy, r, r, fill, **kw)


def poly(points, fill=None, closed=True, **kw):
    cmds = [("M", [points[0]])] + [("L", [p]) for p in points[1:]]
    if closed:
        cmds.append(("Z", []))
    return Shape(cmds, fill, **kw)


def line(points, color, width, **kw):
    return poly(points, None, closed=False, stroke=color, width=width, **kw)


def curve(start, *segments, color=None, width=0, fill=None, closed=False, **kw):
    cmds = [("M", [start])] + [("C", list(s)) for s in segments]
    if closed:
        cmds.append(("Z", []))
    return Shape(cmds, fill, color, width, **kw)


def arc_up(cx, cy, w, h, color, width):
    return curve((cx - w, cy), ((cx - w * .5, cy - h), (cx + w * .5, cy - h), (cx + w, cy)),
                 color=color, width=width)


def arc_down(cx, cy, w, h, color, width):
    return arc_up(cx, cy, w, -h, color, width)


def star(cx, cy, r, fill):
    pts = []
    for i in range(8):
        rr = r if i % 2 == 0 else r * .38
        a = math.radians(i * 45 - 90)
        pts.append((cx + rr * math.cos(a), cy + rr * math.sin(a)))
    return poly(pts, fill)


def mirror(shape):
    return shape.moved(lambda p: (96 - p[0], p[1]))


# ---------- shared effects -------------------------------------------------
def fx(name, accent, ink, light, place=None):
    """State effects. Each becomes a layer called effect_<name>.

    place maps an effect name to (x_scale_about_48, y_offset) for one character.
    """
    bubble = [circle(81, 15, 12, light, stroke=ink, width=1.2),
              circle(70, 28, 2.6, light, stroke=ink, width=1)]
    table = {
        "sound_rings": [arc for r in (5, 9, 13) for arc in (
            curve((10, 40 - r), ((10 - r * .75, 40 - r * .5), (10 - r * .75, 40 + r * .5), (10, 40 + r)), color=accent, width=1.6),
            curve((86, 40 - r), ((86 + r * .75, 40 - r * .5), (86 + r * .75, 40 + r * .5), (86, 40 + r)), color=accent, width=1.6))],
        "web_rings": [circle(48, 50, r, None, stroke=accent, width=.9, opacity=o)
                      for r, o in ((36, .9), (41, .6), (46, .35))],
        "thinking_dots": bubble + [circle(x, 15, 1.9, ink) for x in (75, 81, 87)],
        "question": bubble + [curve((77, 12), ((77, 6), (86, 6), (86, 12)), ((86, 16), (81, 15), (81, 19)), color=ink, width=2.2),
                              circle(81, 23, 1.4, ink)],
        "hard_hat": [curve((29, 22), ((29, 0), (67, 0), (67, 22)), fill="#FFC83D", closed=True, color=ink, width=1.2),
                     poly([(25, 21), (71, 21), (71, 25), (25, 25)], "#F5A800", stroke=ink, width=1),
                     poly([(45, 6), (51, 6), (51, 21), (45, 21)], "#F5A800")],
        "sparkles": [star(10, 18, 6, "#FFC83D"), star(86, 14, 7, accent), star(90, 52, 4.5, "#FFC83D"), star(7, 56, 4, accent)],
        "zzz": [line([(x, y), (x + s, y), (x, y + s), (x + s, y + s)], accent, max(1.2, s * .22))
                for x, y, s in ((68, 22, 5), (76, 11, 7), (85, 1, 9))],
        "sunglasses": [ellipse(36.5, 40, 11, 8, "#2F4A73", stroke="#7CC6FE", width=2),
                       ellipse(59.5, 40, 11, 8, "#2F4A73", stroke="#7CC6FE", width=2),
                       line([(46.5, 38), (49.5, 38)], "#7CC6FE", 2.4),
                       line([(30.5, 39), (36, 35)], "#FFFFFF", 1.8, opacity=.8),
                       line([(53.5, 39), (59, 35)], "#FFFFFF", 1.8, opacity=.8)],
        "shiver": [line([(x, 44), (x + 3, 49), (x, 54), (x + 3, 59)], "#7CC6FE", 1.6) for x in (3, 90)],
        "sweat": [curve((79, 24), ((86, 34), (86, 40), (80, 40)), ((74, 40), (74, 34), (79, 24)), fill="#7CC6FE", closed=True)],
        "battery": [poly([(37, 66), (59, 66), (59, 80), (37, 80)], light, stroke=ink, width=1.6),
                    poly([(59, 70), (62, 70), (62, 76), (59, 76)], ink),
                    poly([(40, 69), (52, 69), (52, 77), (40, 77)], "#5DBB63"),
                    poly([(50, 67), (45, 74), (49, 74), (46, 79), (54, 71), (50, 71), (53, 67)], "#FFC83D")],
        "party_hat": [poly([(48, 0), (37, 20), (59, 20)], "#8B5CF6", stroke=ink, width=1),
                      line([(43.5, 10), (54, 12)], "#FFC83D", 2.4), circle(48, 2.5, 2.8, "#FFB5C2")],
        "music_notes": [s for x, y in ((9, 20), (84, 24)) for s in (
            ellipse(x, y + 10, 3.4, 2.6, accent), line([(x + 3, y + 10), (x + 3, y - 2), (x + 8, y + 1)], accent, 1.6))],
        "dizzy_stars": [star(24, 11, 4.5, "#FFC83D"), star(48, 4, 4, accent), star(72, 11, 4.5, "#FFC83D")],
        "anger_puff": [line([(75, 14), (80, 18), (75, 22)], "#E5484D", 2.2), line([(89, 14), (84, 18), (89, 22)], "#E5484D", 2.2)],
        "heart": [curve((82, 24), ((68, 15), (74, 5), (82, 12)), ((90, 5), (96, 15), (82, 24)), fill="#FF7A93", closed=True)],
        "wave_lines": [arc_down(89, 31, 4, 4, accent, 1.5), arc_down(90, 25, 5, 5, accent, 1.5)],
        "bamboo": [line([(60, 90), (73, 58)], "#4E9A52", 5), line([(63.6, 81), (68.4, 83)], "#2E6B34", 1.6),
                   line([(68, 70), (72.8, 72)], "#2E6B34", 1.6),
                   curve((72, 60), ((78, 48), (88, 50), (90, 52)), ((84, 60), (78, 62), (72, 60)), fill="#7ED084", closed=True)],
        "firefly": [circle(83, 38, 8, "#FFE66D", opacity=.35), circle(83, 38, 3.5, "#FFE66D"),
                    ellipse(80, 33, 3.5, 2, light, angle=35, opacity=.85), ellipse(87, 33, 3.5, 2, light, angle=-35, opacity=.85)],
    }
    sx, dy = (place or {}).get(name, (1, 0))
    return [s.moved(lambda p: (48 + (p[0] - 48) * sx, p[1] + dy)) for s in table[name]]


# ---------- PANDA ----------------------------------------------------------
PANDA_SKINS = {
    "classic":   {"fur": "#FFF8EC", "dark": "#1B1B1F", "line": "#1B1B1F", "belly": "#FFF8EC"},
    "astronaut": {"fur": "#FFF8EC", "dark": "#1B1B1F", "line": "#1B1B1F", "belly": "#DCE6F2"},
    "ninja":     {"fur": "#FFF8EC", "dark": "#1B1B1F", "line": "#1B1B1F", "belly": "#1F3D2B"},
    "festival":  {"fur": "#FFF8EC", "dark": "#1B1B1F", "line": "#1B1B1F", "belly": "#FFF1CC"},
}
PATCH_EDGE = "#4A4A55"  # keeps dark parts visible on dark and AMOLED themes


def panda_arm(pose):
    """Returns (centre_x, centre_y, angle) for the LEFT arm."""
    return {"rest": (25, 71, 28), "raised": (14, 56, -38), "chin": (38, 65, 62),
            "up": (14, 55, -48), "hug": (36, 74, -58), "scratch": (21, 29, 24),
            "hold": (34, 76, -62)}[pose]


def panda_arm_shape(pose, c, right):
    x, y, a = panda_arm(pose)
    s = ellipse(x, y, 7.2, 12.5, c["dark"], angle=a, stroke=PATCH_EDGE, width=.8)
    return mirror(s) if right else s


def panda_ears(mode, c, right):
    x, y, r = {"normal": (22, 19, 11), "up": (23, 14.5, 11.5), "droop": (15, 27, 10)}[mode]
    shapes = [circle(x, y, r, c["dark"], stroke=PATCH_EDGE, width=.8),
              circle(x + 1, y + 1, r * .48, "#3A3A44")]
    return [mirror(s) for s in shapes] if right else shapes


def panda_eyelid(mode, right):
    patch, glint = "#1B1B1F", "#FFF8EC"
    left = {
        "open": [],
        "half": [curve((29.5, 40), ((29, 32), (43, 32), (42.5, 40)), fill=patch, closed=True),
                 line([(30.5, 40), (41.5, 40)], glint, 1.1)],
        "closed": [ellipse(36, 40, 6.4, 7, patch), arc_down(36, 39.5, 5, 4, glint, 1.8)],
        "happy": [ellipse(36, 40, 6.4, 7, patch), arc_up(36, 42, 5, 6, glint, 2.1)],
        "dizzy": [ellipse(36, 40, 6.4, 7, patch), line([(32.5, 36.5), (39.5, 43.5)], glint, 1.8),
                  line([(39.5, 36.5), (32.5, 43.5)], glint, 1.8)],
        "angry": [poly([(29, 32), (43, 32), (43, 40), (29, 35)], patch), line([(30.5, 35.5), (42, 40)], glint, 1.5)],
    }[mode]
    return [mirror(s) for s in left] if right else left


def panda_mouth(mode):
    ink = "#1B1B1F"
    return {
        "closed": [arc_down(44.5, 56, 3.5, 3.6, ink, 1.6), arc_down(51.5, 56, 3.5, 3.6, ink, 1.6)],
        "small": [ellipse(48, 58, 3.4, 2.4, ink)],
        "wide": [curve((41, 55), ((42, 66), (54, 66), (55, 55)), fill=ink, closed=True),
                 ellipse(48, 61.2, 3.8, 2.2, "#FF7A93")],
        "o": [ellipse(48, 59, 3.4, 4.2, ink), ellipse(48, 61, 2, 1.5, "#FF7A93")],
        "frown": [arc_up(48, 60, 5, 4.5, ink, 1.7)],
        "wavy": [curve((42, 58), ((44, 54), (46, 62), (48, 58)), ((50, 54), (52, 62), (54, 58)), color=ink, width=1.6)],
    }[mode]


def panda_accessories(skin):
    ink = "#1B1B1F"
    if skin == "astronaut":
        return [ellipse(48, 40, 40, 36, None, stroke="#9FB4CC", width=2.4),
                curve((17, 28), ((22, 16), (30, 10), (40, 8)), color="#FFFFFF", width=2.6, opacity=.85),
                line([(80, 18), (87, 8)], "#9FB4CC", 2), circle(87.5, 7, 3, "#7CC6FE"),
                poly([(40, 76), (56, 76), (56, 85), (40, 85)], "#9FB4CC", stroke=ink, width=.9),
                circle(44, 80.5, 2, "#5DBB63"), circle(52, 80.5, 2, "#7CC6FE")]
    if skin == "ninja":
        return [curve((18, 27), ((32, 18), (64, 18), (78, 27)), color="#5DBB63", width=6.5),
                line([(77, 26), (90, 22)], "#5DBB63", 3.6), line([(77, 28), (88, 36)], "#5DBB63", 3.6),
                poly([(44, 18.5), (52, 18.5), (52, 24), (44, 24)], "#C9D1D9", stroke=ink, width=.8),
                curve((28, 75), ((38, 81), (58, 81), (68, 75)), color="#5DBB63", width=4)]
    if skin == "festival":
        beads = [(29, 63), (32, 68.5), (37, 72.5), (42.5, 75), (48, 76), (53.5, 75), (59, 72.5), (64, 68.5), (67, 63)]
        out = [circle(x, y, 3.6, "#FF9F1C" if i % 2 == 0 else "#FFD23F", stroke="#C96F00", width=.7)
               for i, (x, y) in enumerate(beads)]
        out += [circle(67 + 4.2 * math.cos(math.radians(a)), 17 + 4.2 * math.sin(math.radians(a)), 3.2, "#FFB5C2")
                for a in range(0, 360, 72)]
        out.append(circle(67, 17, 2.8, "#FFD23F"))
        out.append(ellipse(48, 25, 1.5, 3, "#D6336C"))
        return out
    return []


def panda_layers(pose, skin):
    c = PANDA_SKINS[skin]
    body = [ellipse(35, 89, 9.5, 6.5, c["dark"], stroke=PATCH_EDGE, width=.8),
            ellipse(61, 89, 9.5, 6.5, c["dark"], stroke=PATCH_EDGE, width=.8),
            ellipse(48, 76, 23, 17, c["dark"], stroke=PATCH_EDGE, width=.8),
            ellipse(48, 79, 15, 12, c["belly"])]
    head = [ellipse(48, 40, 33, 28.5, c["fur"], stroke=c["line"], width=1.3),
            ellipse(24, 53, 5.5, 3.2, "#FFB5C2", opacity=.85), ellipse(72, 53, 5.5, 3.2, "#FFB5C2", opacity=.85)]
    patch = ellipse(35, 41, 9.5, 12, c["dark"], angle=32)
    eye = circle(36, 40, 5.6, "#FFFFFF")
    px, py = pose.get("look", (0, 0))
    pupil = [circle(36.6 + px, 40.4 + py, 3.7, "#101014"), circle(38 + px, 38.8 + py, 1.35, "#FFFFFF")]
    nose = [curve((43.5, 49), ((44, 46.5), (52, 46.5), (52.5, 49)), ((52, 52), (49.5, 53.5), (48, 53.5)),
                  ((46.5, 53.5), (44, 52), (43.5, 49)), fill=c["dark"], closed=True),
            ellipse(46.5, 48.7, 1.6, .9, "#FFFFFF", opacity=.7)]
    arm_l, arm_r = pose.get("arms", ("rest", "rest"))
    lid = pose.get("lids", "open")
    ears = pose.get("ears", "normal")
    layers = {
        "body": body,
        "arm_left": [panda_arm_shape(arm_l, c, False)],
        "arm_right": [panda_arm_shape(arm_r, c, True)],
        "ear_left": panda_ears(ears, c, False),
        "ear_right": panda_ears(ears, c, True),
        "head": head,
        "eye_patch_left": [patch], "eye_patch_right": [mirror(patch)],
        "eye_left": [eye], "eye_right": [mirror(eye)],
        "pupil_left": pupil,
        # both pupils look the same way, so shift instead of mirroring
        "pupil_right": [s.moved(lambda p: (p[0] + 22.8, p[1])) for s in pupil],
        "eyelid_left": panda_eyelid(lid, False),
        "eyelid_right": panda_eyelid(pose.get("lid_right", lid), True),
        "nose": nose,
        "mouth": panda_mouth(pose.get("mouth", "closed")),
        "accessories": panda_accessories(skin),
    }
    order = list(layers)
    # paws that touch the face must be drawn above it
    for name, arm in (("arm_left", arm_l), ("arm_right", arm_r)):
        if arm != "rest":
            order.remove(name)
            order.insert(order.index("accessories") + 1, name)
    return layers, order


PANDA_HEAD_GROUP = ("ear_left", "ear_right", "head", "eye_patch_left", "eye_patch_right", "eye_left",
                    "eye_right", "pupil_left", "pupil_right", "eyelid_left", "eyelid_right", "nose", "mouth")

PANDA_STATES = {
    "idle": {},
    "idle_blink": {"lids": "closed"},
    "idle_look": {"look": (-2, 0)},
    "idle_munch": {"arms": ("rest", "hold"), "lids": "happy", "mouth": "small", "fx": ["bamboo"]},
    "idle_yawn": {"arms": ("up", "up"), "lids": "closed", "mouth": "o"},
    "listening": {"ears": "up", "fx": ["sound_rings"]},
    "thinking": {"look": (1.4, -1.8), "arms": ("rest", "chin"), "tilt": -8, "fx": ["thinking_dots"]},
    "speaking": {"mouth": "wide"},
    "working": {"look": (1.8, 1.2), "fx": ["hard_hat"]},
    "happy": {"arms": ("up", "up"), "lids": "happy", "mouth": "wide", "lift": -4, "fx": ["sparkles"]},
    "confused": {"arms": ("rest", "scratch"), "mouth": "wavy", "look": (1, -1), "tilt": 7, "fx": ["question"]},
    "sad": {"ears": "droop", "lids": "half", "mouth": "frown", "look": (0, 1.6)},
    "sleeping": {"ears": "droop", "lids": "closed", "mouth": "small", "dim": .72, "fx": ["zzz"]},
    "waking": {"lids": "closed", "lid_right": "half"},
    "back_online": {"ears": "up", "arms": ("up", "up"), "lids": "happy", "mouth": "o", "fx": ["sparkles"]},
    "dancing": {"arms": ("raised", "rest"), "lids": "happy", "mouth": "wide", "tilt": 10, "fx": ["music_notes"]},
    "driving": {"fx": ["sunglasses"]},
    "cold": {"ears": "droop", "arms": ("hug", "hug"), "lids": "half", "mouth": "wavy", "fx": ["shiver"]},
    "hot": {"lids": "half", "mouth": "o", "fx": ["sweat"]},
    "charging": {"arms": ("hug", "hug"), "lids": "happy", "fx": ["battery"]},
    "birthday": {"lids": "happy", "mouth": "wide", "fx": ["party_hat", "sparkles"]},
    "wave": {"arms": ("rest", "raised"), "mouth": "wide", "fx": ["wave_lines"]},
    "peek": {"look": (2, 0), "shift": (-44, 0)},
    "sneak_away": {"look": (-2, 0), "mouth": "small", "shift": (48, 0), "dim": .85},
    "giggle": {"lids": "happy", "mouth": "wide", "tilt": -6},
    "hug": {"arms": ("hug", "hug"), "lids": "happy", "fx": ["heart"]},
    "dizzy": {"lids": "dizzy", "mouth": "wavy", "tilt": 9, "fx": ["dizzy_stars"]},
    "angry": {"ears": "up", "lids": "angry", "mouth": "frown", "fx": ["anger_puff"]},
    "feeding": {"arms": ("hold", "hold"), "lids": "happy", "mouth": "o", "fx": ["bamboo", "heart"]},
}

# ---------- SPIDER ---------------------------------------------------------
SPIDER_SKINS = {
    "neon":     {"body": "#1A2148", "head": "#252E66", "rim": "#8B5CF6", "leg": "#8B5CF6", "tip": "#35E8FF", "eye": "#FFFFFF", "iris": "#0B1020"},
    "frost":    {"body": "#CFEAFB", "head": "#E8F6FF", "rim": "#4A90C2", "leg": "#4A90C2", "tip": "#9BDcF5", "eye": "#FFFFFF", "iris": "#143A57"},
    "ninja":    {"body": "#23252B", "head": "#31343C", "rim": "#7A808C", "leg": "#5A606C", "tip": "#5DBB63", "eye": "#FFFFFF", "iris": "#101014"},
    "festival": {"body": "#5B2A86", "head": "#7137A6", "rim": "#FFD23F", "leg": "#9D5BD2", "tip": "#FF9F1C", "eye": "#FFFFFF", "iris": "#1E0B30"},
}
# hip, knee, foot for the four LEFT legs (front first); right legs are mirrored
SPIDER_LEGS = {
    "rest": [((29, 60), (14, 62), (10, 82)), ((28, 54), (9, 48), (4, 68)),
             ((30, 47), (12, 32), (3, 46)), ((34, 40), (20, 17), (8, 25))],
    "raised": ((33, 71), (17, 78), (24, 55)),
    "tap": ((29, 60), (13, 55), (7, 66)),
    "chin": ((31, 66), (24, 82), (42, 73)),
    "up": ((31, 69), (11, 70), (6, 42)),
    "hug": ((30, 65), (24, 85), (50, 79)),
    "scratch": ((30, 45), (8, 24), (30, 29)),
    "droop": ((29, 60), (17, 73), (17, 91)),
}


SPIDER_FRONT_POSES = ("chin", "hug", "scratch", "raised", "up")


def spider_leg_points(pose, number):
    right = number >= 5
    idx = (number - 5) if right else (number - 1)
    legs = pose.get("legs", {})
    if number in legs:
        pts = SPIDER_LEGS[legs[number]]
    elif pose.get("droop"):
        hip, knee, foot = SPIDER_LEGS["rest"][idx]
        pts = (hip, (knee[0] + 3, knee[1] + 7), (foot[0] + 4, min(foot[1] + 9, 92)))
    elif pose.get("tangle") and idx < 2:
        pts = [((29, 60), (13, 79), (38, 90)), ((28, 54), (7, 76), (24, 93))][idx]
    else:
        pts = SPIDER_LEGS["rest"][idx]
    if right:
        pts = [(96 - x, y) for x, y in pts]
    return pts


def spider_eyelid(mode, cx, c):
    head, glint = c["head"], c["tip"]
    cover = ellipse(cx, 54, 9.2, 9.8, head)
    return {
        "open": [],
        "half": [curve((cx - 9.2, 54), ((cx - 9.2, 41), (cx + 9.2, 41), (cx + 9.2, 54)), fill=head, closed=True),
                 line([(cx - 8, 54), (cx + 8, 54)], glint, 1.2)],
        "closed": [cover, arc_down(cx, 54, 6.5, 5, glint, 2)],
        "happy": [cover, arc_up(cx, 57, 6.5, 8, glint, 2.3)],
        "dizzy": [cover, line([(cx - 4.5, 49.5), (cx + 4.5, 58.5)], glint, 2), line([(cx + 4.5, 49.5), (cx - 4.5, 58.5)], glint, 2)],
        "angry": [poly([(cx - 10, 43), (cx + 10, 43), (cx + 10, 53 if cx < 48 else 47), (cx - 10, 47 if cx < 48 else 53)], head),
                  line([(cx - 8, 47.5 if cx < 48 else 52.5), (cx + 8, 52.5 if cx < 48 else 47.5)], glint, 1.6)],
    }[mode]


def spider_mouth(mode, c):
    ink, edge = "#0B1020", c["tip"]
    return {
        "closed": [arc_down(48, 66, 4.5, 4, edge, 1.7)],
        "small": [ellipse(48, 68, 3.2, 2.2, ink, stroke=edge, width=1)],
        "wide": [curve((41, 65), ((42, 76), (54, 76), (55, 65)), fill=ink, closed=True, color=edge, width=1.1),
                 ellipse(48, 70.8, 3.4, 1.9, "#FF7A93")],
        "o": [ellipse(48, 69, 3.2, 4, ink, stroke=edge, width=1.1)],
        "frown": [arc_up(48, 70, 4.5, 4.2, edge, 1.7)],
        "wavy": [curve((42, 68), ((44, 64), (46, 72), (48, 68)), ((50, 64), (52, 72), (54, 68)), color=edge, width=1.6)],
    }[mode]


def spider_web():
    cx, cy = 78, 78
    ends = [(cx + 16 * math.cos(math.radians(a)), cy + 16 * math.sin(math.radians(a))) for a in range(0, 360, 60)]
    out = [line([(cx, cy), e], "#35E8FF", .8, opacity=.8) for e in ends]
    for f in (.38, .68, .98):
        out.append(poly([(cx + (x - cx) * f, cy + (y - cy) * f) for x, y in ends], None,
                        stroke="#35E8FF", width=.8, opacity=.8))
    return out


def spider_accessories(skin):
    if skin == "neon":
        return [circle(31, 24, 2.2, "#35E8FF"), circle(65, 24, 2.2, "#35E8FF"),
                curve((38, 22), ((42, 19), (54, 19), (58, 22)), color="#35E8FF", width=1.8)]
    if skin == "frost":
        flake = [line([(48 + 6 * math.cos(math.radians(a)), 26 + 6 * math.sin(math.radians(a))),
                       (48 - 6 * math.cos(math.radians(a)), 26 - 6 * math.sin(math.radians(a)))], "#4A90C2", 1.5)
                 for a in (0, 60, 120)]
        return flake + [curve((29, 72), ((38, 82), (58, 82), (67, 72)), color="#4A90C2", width=5),
                        line([(62, 77), (67, 90)], "#4A90C2", 5)]
    if skin == "ninja":
        return [curve((26, 46), ((36, 38), (60, 38), (70, 46)), color="#5DBB63", width=5),
                line([(70, 45), (84, 39)], "#5DBB63", 3), line([(70, 47), (82, 55)], "#5DBB63", 3)]
    if skin == "festival":
        return [circle(x, y, 3.4, "#FF9F1C" if i % 2 == 0 else "#FFD23F", stroke="#C96F00", width=.7)
                for i, (x, y) in enumerate([(31, 72), (36, 76.5), (42, 79.5), (48, 80.5), (54, 79.5), (60, 76.5), (65, 72)])
                ] + [star(48, 25, 6, "#FFD23F")]
    return []


def spider_layers(pose, skin):
    c = SPIDER_SKINS[skin]
    layers = {}
    layers["thread"] = [line([(48, 0), (48, 20)], c["tip"], 1.1)] if pose.get("thread") else []
    if pose.get("shoot"):
        layers["thread"] = [line([(66, 66), (94, 92)], c["tip"], 1.3), circle(94, 92, 2.2, c["tip"])]
    layers["web"] = spider_web() if pose.get("web") else []
    for n in range(1, 9):
        hip, knee, foot = spider_leg_points(pose, n)
        front = pose.get("legs", {}).get(n) in SPIDER_FRONT_POSES
        # a leg drawn over the head gets a dark edge so it stays readable
        upper = [line([hip, knee], c["body"], 7.2)] if front else []
        lower = [line([knee, foot], c["body"], 6.2)] if front else []
        layers[f"leg_{n}_upper"] = upper + [line([hip, knee], c["leg"], 4.6)]
        layers[f"leg_{n}_lower"] = lower + [line([knee, foot], c["leg"], 3.6),
                                            circle(foot[0], foot[1], 3 if front else 2.3, c["tip"])]
    layers["body"] = [ellipse(48, 36, 22, 18, c["body"], stroke=c["rim"], width=1.6),
                      ellipse(39, 28, 5, 3, "#FFFFFF", angle=-25, opacity=.25)]
    layers["head"] = [ellipse(48, 59, 26, 22, c["head"], stroke=c["rim"], width=1.6),
                      circle(43.5, 42.5, 2, c["tip"]), circle(52.5, 42.5, 2, c["tip"]),
                      ellipse(28.5, 65, 4, 2.4, "#FFB5C2", opacity=.8), ellipse(67.5, 65, 4, 2.4, "#FFB5C2", opacity=.8)]
    px, py = pose.get("look", (0, 0))
    lid = pose.get("lids", "open")
    for side, cx in (("left", 38.5), ("right", 57.5)):
        layers[f"eye_{side}"] = [ellipse(cx, 54, 8.6, 9.2, c["eye"])]
        layers[f"pupil_{side}"] = [circle(cx + px, 55 + py, 5.1, c["iris"]), circle(cx + 1.9 + px, 52.8 + py, 1.9, "#FFFFFF")]
        mode = pose.get("lid_right", lid) if side == "right" else lid
        layers[f"eyelid_{side}"] = spider_eyelid(mode, cx, c)
    layers["mouth"] = spider_mouth(pose.get("mouth", "closed"), c)
    layers["accessories"] = spider_accessories(skin)
    order = ["thread", "web"] + [f"leg_{n}_{s}" for n in range(1, 9) for s in ("upper", "lower")] + \
        ["body", "head", "eye_left", "eye_right", "pupil_left", "pupil_right",
         "eyelid_left", "eyelid_right", "mouth", "accessories"]
    for n, p in pose.get("legs", {}).items():
        if p in SPIDER_FRONT_POSES:
            for seg in ("upper", "lower"):
                order.remove(f"leg_{n}_{seg}")
                order.append(f"leg_{n}_{seg}")
    return layers, order


SPIDER_HEAD_GROUP = ("body", "head", "eye_left", "eye_right", "pupil_left", "pupil_right",
                     "eyelid_left", "eyelid_right", "mouth", "accessories")
BOTH_UP = {1: "up", 5: "up"}
BOTH_HUG = {1: "hug", 5: "hug"}
SPIDER_STATES = {
    "idle": {},
    "idle_blink": {"lids": "closed"},
    "idle_look": {"look": (-2.4, 0)},
    "idle_dangle": {"thread": True},
    "idle_spin_web": {"web": True, "look": (2.2, 1.6)},
    "idle_yawn": {"legs": BOTH_UP, "lids": "closed", "mouth": "o"},
    "listening": {"legs": {1: "raised", 5: "raised"}, "fx": ["web_rings"]},
    "thinking": {"legs": {1: "tap", 5: "chin"}, "look": (1.6, -2), "tilt": -8, "fx": ["thinking_dots"]},
    "speaking": {"mouth": "wide"},
    "working": {"look": (2.4, 1.8), "shoot": True, "fx": ["hard_hat"]},
    "happy": {"legs": BOTH_UP, "lids": "happy", "mouth": "wide", "tilt": -18, "lift": -4, "fx": ["sparkles"]},
    "confused": {"tangle": True, "mouth": "wavy", "look": (1, -1), "fx": ["question"]},
    "sad": {"droop": True, "lids": "half", "mouth": "frown", "look": (0, 2)},
    "sleeping": {"droop": True, "lids": "closed", "mouth": "small", "dim": .72, "fx": ["zzz"]},
    "waking": {"lids": "closed", "lid_right": "half"},
    "back_online": {"legs": BOTH_UP, "lids": "happy", "mouth": "o", "fx": ["sparkles"]},
    "dancing": {"legs": {1: "up", 2: "tap"}, "lids": "happy", "mouth": "wide", "tilt": 10, "fx": ["music_notes"]},
    "driving": {"fx": ["sunglasses"]},
    "cold": {"legs": BOTH_HUG, "lids": "half", "mouth": "wavy", "fx": ["shiver"]},
    "hot": {"droop": True, "lids": "half", "mouth": "o", "fx": ["sweat"]},
    "charging": {"legs": BOTH_HUG, "lids": "happy", "fx": ["battery"]},
    "birthday": {"lids": "happy", "mouth": "wide", "fx": ["party_hat", "sparkles"]},
    "wave": {"legs": {5: "up"}, "mouth": "wide", "fx": ["wave_lines"]},
    "peek": {"look": (2.4, 0), "shift": (-46, 0)},
    "sneak_away": {"look": (-2.4, 0), "mouth": "small", "shift": (50, 0), "dim": .85},
    "giggle": {"lids": "happy", "mouth": "wide", "tilt": -7},
    "hug": {"legs": BOTH_HUG, "lids": "happy", "fx": ["heart"]},
    "dizzy": {"tangle": True, "lids": "dizzy", "mouth": "wavy", "tilt": 10, "fx": ["dizzy_stars"]},
    "angry": {"legs": BOTH_UP, "lids": "angry", "mouth": "frown", "fx": ["anger_puff"]},
    "feeding": {"legs": {5: "raised"}, "lids": "happy", "mouth": "o", "fx": ["firefly", "heart"]},
}

CHARACTERS = {
    "panda": {
        "build": panda_layers, "states": PANDA_STATES, "skins": PANDA_SKINS, "default": "classic",
        "head_group": PANDA_HEAD_GROUP, "head_pivot": (48, 62),
        "fx_colors": {"accent": "#4FA956", "ink": "#1B1B1F", "light": "#FFF8EC"},
        "variants": {"mouth": ("mouth", ["closed", "small", "wide", "o", "frown", "wavy"]),
                     "lids": ("eyelid", ["open", "half", "closed", "happy", "dizzy", "angry"])},
        "pivots": {"head": [48, 62], "body": [48, 90], "arm_left": [31, 64], "arm_right": [65, 64],
                   "ear_left": [28, 25], "ear_right": [68, 25], "eyelid_left": [36, 33], "eyelid_right": [60, 33],
                   "pupil_left": [36.6, 40.4], "pupil_right": [59.4, 40.4], "mouth": [48, 58]},
    },
    "spider": {
        "build": spider_layers, "states": SPIDER_STATES, "skins": SPIDER_SKINS, "default": "neon",
        "head_group": SPIDER_HEAD_GROUP, "head_pivot": (48, 52),
        "fx_colors": {"accent": "#1FB8D1", "ink": "#0B1020", "light": "#F4FBFF",
                      "place": {"sunglasses": (.84, 14), "battery": (1, 12)}},
        "variants": {"mouth": ("mouth", ["closed", "small", "wide", "o", "frown", "wavy"]),
                     "lids": ("eyelid", ["open", "half", "closed", "happy", "dizzy", "angry"])},
        "pivots": dict(
            {"head": [48, 52], "body": [48, 36], "thread": [48, 0], "web": [78, 78], "mouth": [48, 68],
             "eyelid_left": [38.5, 44], "eyelid_right": [57.5, 44], "pupil_left": [38.5, 55], "pupil_right": [57.5, 55]},
            **{f"leg_{n}_{seg}": list(spider_leg_points({}, n)[i]) for n in range(1, 9)
               for i, seg in enumerate(("upper", "lower"))}),
    },
}


# ---------- composition ----------------------------------------------------
def compose(spec, pose, skin):
    layers, order = spec["build"](pose, skin)
    tilt = pose.get("tilt", 0)
    if tilt:
        for name in spec["head_group"] + ("accessories",):
            layers[name] = [s.moved(lambda p: rot(p, spec["head_pivot"], tilt)) for s in layers[name]]
    result = [(n, layers[n]) for n in order]
    result += [(f"effect_{f}", fx(f, **spec["fx_colors"])) for f in pose.get("fx", [])]
    dx, dy = pose.get("shift", (0, 0))
    dy += pose.get("lift", 0)
    if dx or dy:
        result = [(n, s if n.startswith("effect_") else [x.moved(lambda p: (p[0] + dx, p[1] + dy)) for x in s])
                  for n, s in result]
    return result


def document(layers, dim=1.0, title=""):
    out = [f'<svg xmlns="http://www.w3.org/2000/svg" width="96" height="96" viewBox="0 0 96 96" id="{title}">']
    body = [(n, s) for n, s in layers if not n.startswith("effect_")]
    effects = [(n, s) for n, s in layers if n.startswith("effect_")]

    def emit(items, pad):
        for name, shapes in items:
            if shapes:
                out.append(f'{pad}<g id="{name}">')
                out.extend(f"{pad}  {s.svg()}" for s in shapes)
                out.append(f"{pad}</g>")

    if dim < 1:
        out.append(f'  <g id="character" opacity="{fmt(dim)}">')
        emit(body, "    ")
        out.append("  </g>")
    else:
        emit(body, "  ")
    emit(effects, "  ")
    out.append("</svg>")
    return "\n".join(out) + "\n"


def frame_data(spec):
    """Everything the app needs to draw any skin in any state, with shapes stored once.

    The Android build copies this file into the APK; PathParser turns each `d` into a Path.
    """
    shapes, index = [], {}

    def ref(shape):
        entry = [shape.d(), shape.fill or "", shape.stroke or "", round(shape.width, 2), round(shape.opacity, 2)]
        key = json.dumps(entry)
        if key not in index:
            index[key] = len(shapes)
            shapes.append(entry)
        return index[key]

    def pack(layers):
        return [[name, [ref(s) for s in items]] for name, items in layers]

    skins = {}
    for skin in spec["skins"]:
        states = {}
        for state, pose in spec["states"].items():
            states[state] = {"dim": pose.get("dim", 1.0),
                             "layers": pack([(n, s) for n, s in compose(spec, pose, skin) if s])}
        variants = {}
        for pose_key, (part, modes) in spec["variants"].items():
            for mode in modes:
                layers, _ = spec["build"]({pose_key: mode}, skin)
                names = [part] if part == "mouth" else [f"{part}_left", f"{part}_right"]
                variants[f"{part}_{mode}"] = pack([(n, layers[n]) for n in names])
        skins[skin] = {"states": states, "variants": variants}
    return {"defaultSkin": spec["default"], "zOrder": spec["build"]({}, spec["default"])[1],
            "headGroup": list(spec["head_group"]), "pivots": spec["pivots"], "shapes": shapes, "skins": skins}


def write(path, text):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(text, encoding="utf-8")


def main():
    for who, spec in CHARACTERS.items():
        base = ROOT / who
        for old in base.rglob("*.svg"):
            old.unlink()
        for state, pose in spec["states"].items():
            write(base / "states" / f"{state}.svg",
                  document(compose(spec, pose, spec["default"]), pose.get("dim", 1.0), f"{who}_{state}"))
        for skin in spec["skins"]:
            write(base / "skins" / f"{skin}.svg",
                  document(compose(spec, {}, skin), title=f"{who}_skin_{skin}"))
        for pose_key, (part, modes) in spec["variants"].items():
            for mode in modes:
                layers, _ = spec["build"]({pose_key: mode}, spec["default"])
                names = [part] if part == "mouth" else [f"{part}_left", f"{part}_right"]
                # "open" eyelids are intentionally empty, so no file is needed
                if any(layers[n] for n in names):
                    write(base / "variants" / f"{part}_{mode}.svg",
                          document([(n, layers[n]) for n in names], title=f"{who}_{part}_{mode}"))
        effects = sorted({f for p in spec["states"].values() for f in p.get("fx", [])})
        for name in effects:
            write(base / "effects" / f"{name}.svg",
                  document([(f"effect_{name}", fx(name, **spec["fx_colors"]))], title=f"{who}_effect_{name}"))
        rig = {"viewBox": [96, 96], "defaultSkin": spec["default"], "skins": list(spec["skins"]),
               "zOrder": spec["build"]({}, spec["default"])[1],
               "headGroup": list(spec["head_group"]), "pivots": spec["pivots"],
               "states": {s: {k: (list(v) if isinstance(v, tuple) else v) for k, v in p.items()}
                          for s, p in spec["states"].items()}}
        write(base / "rig.json", json.dumps(rig, indent=2) + "\n")
        write(base / "frames.json", json.dumps(frame_data(spec), separators=(",", ":")) + "\n")
        print(f"{who}: {len(list(base.rglob('*.svg')))} SVG files")


if __name__ == "__main__":
    main()
