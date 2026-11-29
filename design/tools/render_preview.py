#!/usr/bin/env python3
"""Renders contact sheets of all states and skins to design/preview/*.png.

Needs the `playwright` Python package and its Chromium (only for previews;
the app never uses this).
"""
from pathlib import Path

from playwright.sync_api import sync_playwright

DESIGN = Path(__file__).resolve().parents[1]


def cell(path, label, bg, fg):
    return (f'<figure style="background:{bg};color:{fg}">{path.read_text()}'
            f"<figcaption>{label}</figcaption></figure>")


def main():
    out = DESIGN / "preview"
    out.mkdir(exist_ok=True)
    with sync_playwright() as p:
        browser = p.chromium.launch()
        page = browser.new_page(viewport={"width": 1100, "height": 600})
        for who in ("panda", "spider"):
            base = DESIGN / "characters" / who
            cells = [cell(f, f"skin: {f.stem}", bg, fg)
                     for bg, fg in (("#FFF8EC", "#1B1B1F"), ("#000000", "#FFF8EC"))
                     for f in sorted((base / "skins").glob("*.svg"))]
            cells += [cell(f, f.stem, "#FFF8EC", "#1B1B1F") for f in sorted((base / "states").glob("*.svg"))]
            page.set_content(
                "<style>body{margin:0;padding:12px;background:#888;display:grid;"
                "grid-template-columns:repeat(8,1fr);gap:8px;font:12px sans-serif}"
                "figure{margin:0;padding:6px;border-radius:12px;text-align:center}"
                "svg{width:100%;height:auto}</style>" + "".join(cells))
            page.screenshot(path=str(out / f"{who}.png"), full_page=True)
        browser.close()


if __name__ == "__main__":
    main()
