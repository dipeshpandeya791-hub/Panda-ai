#!/usr/bin/env python3
"""M0 checks for design files. Standard library only. Exit code 1 on failure.

Usage:  python3 design/tools/check_design.py
"""
import json
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

DESIGN = Path(__file__).resolve().parents[1]
NS = "{http://www.w3.org/2000/svg}"
errors, checks = [], 0


def check(ok, message):
    global checks
    checks += 1
    if not ok:
        errors.append(message)


def luminance(hex_color):
    vals = [int(hex_color[i:i + 2], 16) / 255 for i in (1, 3, 5)]
    r, g, b = [v / 12.92 if v <= .04045 else ((v + .055) / 1.055) ** 2.4 for v in vals]
    return .2126 * r + .7152 * g + .0722 * b


def contrast(a, b):
    hi, lo = sorted((luminance(a), luminance(b)), reverse=True)
    return (hi + .05) / (lo + .05)


TEXT_PAIRS = [(f"on{n[0].upper()}{n[1:]}", n) for n in (
    "primary", "primaryContainer", "secondary", "secondaryContainer", "tertiary", "tertiaryContainer",
    "error", "errorContainer", "background", "surface", "surfaceVariant")]
TEXT_PAIRS += [("onSurface", f"surfaceContainer{n}") for n in ("Lowest", "Low", "", "High", "Highest")]
TEXT_PAIRS += [("inverseOnSurface", "inverseSurface"), ("primary", "surface"), ("inversePrimary", "inverseSurface")]


def check_tokens():
    tokens = json.loads((DESIGN / "tokens.json").read_text())
    schemes = tokens["color"]["schemes"]
    keys = set(schemes["light"])
    for name, scheme in schemes.items():
        check(set(scheme) == keys, f"{name}: role list differs from light")
        variants = {name: scheme,
                    f"{name}+spider": {**scheme, **tokens["color"]["characterOverrides"]["spider"][name]}}
        for label, s in variants.items():
            check(all(re.fullmatch(r"#[0-9A-F]{6}", v) for v in s.values()), f"{label}: bad hex colour")
            for fg, bg in TEXT_PAIRS:
                ratio = contrast(s[fg], s[bg])
                check(ratio >= 4.5, f"{label}: {fg} on {bg} = {ratio:.2f} (< 4.5)")
            ratio = contrast(s["outline"], s["surface"])
            check(ratio >= 3, f"{label}: outline on surface = {ratio:.2f} (< 3)")


REQUIRED = {
    "panda": ["body", "arm_left", "arm_right", "ear_left", "ear_right", "head", "eye_patch_left",
              "eye_patch_right", "eye_left", "eye_right", "pupil_left", "pupil_right", "nose", "mouth"],
    "spider": ["body", "head", "eye_left", "eye_right", "pupil_left", "pupil_right", "mouth"]
    + [f"leg_{n}_{s}" for n in range(1, 9) for s in ("upper", "lower")],
}
STATES = ["idle", "listening", "thinking", "speaking", "working", "happy", "confused", "sad", "sleeping",
          "waking", "back_online", "dancing", "driving", "cold", "hot", "charging", "birthday", "wave",
          "peek", "sneak_away", "giggle", "hug", "dizzy", "angry", "feeding"]
D_PATTERN = re.compile(r"^(?:[ML]-?[\d.]+,-?[\d.]+|C(?:-?[\d.]+,-?[\d.]+(?: |(?=$))){3}|Z| )+$")
ALLOWED_ATTRS = {"d", "fill", "stroke", "stroke-width", "stroke-linecap", "stroke-linejoin", "opacity"}


def check_svgs():
    for who, required in REQUIRED.items():
        base = DESIGN / "characters" / who
        for state in STATES:
            check((base / "states" / f"{state}.svg").exists(), f"{who}: missing state {state}")
        check(len(list((base / "skins").glob("*.svg"))) == 4, f"{who}: expected 4 skins")
        for path in sorted(base.rglob("*.svg")):
            rel = path.relative_to(DESIGN)
            root = ET.parse(path).getroot()
            check(root.get("viewBox") == "0 0 96 96", f"{rel}: wrong viewBox")
            check(all(e.tag in (f"{NS}g", f"{NS}path") for e in root.iter() if e is not root),
                  f"{rel}: only <g> and <path> are allowed")
            ids = [e.get("id") for e in root.iter() if e.get("id")]
            check(len(ids) == len(set(ids)), f"{rel}: duplicate layer ids")
            for e in root.iter(f"{NS}path"):
                check(set(e.attrib) <= ALLOWED_ATTRS, f"{rel}: unsupported attribute {set(e.attrib)}")
                check(bool(D_PATTERN.match(e.get("d", ""))), f"{rel}: bad path data {e.get('d')[:60]}")
            if path.parent.name in ("states", "skins"):
                missing = [n for n in required if n not in ids]
                check(not missing, f"{rel}: missing layers {missing}")
        rig = json.loads((base / "rig.json").read_text())
        check(set(STATES) <= set(rig["states"]), f"{who}: rig.json is missing states")


if __name__ == "__main__":
    check_tokens()
    check_svgs()
    for message in errors:
        print("FAIL", message)
    print(f"{checks} checks, {len(errors)} failures")
    sys.exit(1 if errors else 0)
