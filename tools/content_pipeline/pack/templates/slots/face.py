"""FACE slot (bone HEAD, z FACE). 8 styles (doc/plans/069): glasses, masks, moustache, visor, patch, clown nose."""
from __future__ import annotations

from typing import List

from tools.content_pipeline.pack.geometry import circle, ellipse, join, line, poly, rect, round_rect, star4
from tools.content_pipeline.pack.templates.common import StyleTemplate, layer, line_layer

BONE = "HEAD"
Z = "FACE"


def _sunglasses(params: dict) -> List[dict]:
    frames = join(
        round_rect(3, 15, 22, 14, 4),
        round_rect(31, 15, 22, 14, 4),
        rect(24, 18, 8, 4),
        rect(-1, 18, 5, 3),
        rect(52, 18, 5, 3),
    )
    glint = join(
        poly([(7, 17), (12, 17), (8, 25), (5, 25)]),
        poly([(35, 17), (40, 17), (36, 25), (33, 25)]),
    )
    return [
        layer(BONE, Z, frames, "primary", order=0, shading="flat", stroke=("outline", 1.5), pattern_clip=True),
        layer(BONE, Z, glint, "accent", order=1, shading="flat"),
    ]


def _star_glasses(params: dict) -> List[dict]:
    stars = join(star4(14, 22, 12), star4(42, 22, 12))
    bridge = rect(22, 20, 12, 3.5)
    centers = join(circle(14, 22, 4.5), circle(42, 22, 4.5))
    return [
        layer(BONE, Z, bridge, "secondary", order=0, shading="flat"),
        layer(BONE, Z, stars, "primary", order=1, shading="gradient", stroke=("outline", 1.4), pattern_clip=True),
        layer(BONE, Z, centers, "accent", order=2, shading="flat"),
    ]


def _hero_mask(params: dict) -> List[dict]:
    mask = poly([
        (1, 16), (14, 13), (28, 17), (42, 13), (55, 16),
        (53, 28), (40, 30), (28, 25), (16, 30), (3, 28),
    ])
    eye_holes = join(ellipse(14, 22, 5.5, 4), ellipse(42, 22, 5.5, 4))
    return [
        layer(BONE, Z, mask, "primary", order=0, shading="gradient", stroke=("outline", 1.4), pattern_clip=True),
        layer(BONE, Z, eye_holes, "accent", order=1, shading="flat", stroke=("secondary", 1.2)),
    ]


def _monocle(params: dict) -> List[dict]:
    lens = circle(42, 22, 9.5)
    rim = circle(42, 22, 10.5)
    chain = "M 52 24 C 57 34 55 46 49 54"
    glint = poly([(37, 17), (41, 16), (38, 23), (36, 22)])
    return [
        layer(BONE, Z, lens, "accent", order=0, shading="flat"),
        layer(BONE, Z, rim, "primary", order=1, shading="flat", stroke=("primary", 2.4), pattern_clip=True),
        layer(BONE, Z, glint, "secondary", order=2, shading="flat"),
        line_layer(BONE, Z, chain, "primary", width=1.6, order=3),
    ]


def _moustache(params: dict) -> List[dict]:
    left = "M 28 33 C 22 29 12 30 7 35 C 4 38 7 42 12 40 C 17 38 23 39 28 38 Z"
    right = "M 28 33 C 34 29 44 30 49 35 C 52 38 49 42 44 40 C 39 38 33 39 28 38 Z"
    return [
        layer(BONE, Z, join(left, right), "primary", order=0, shading="gradient", stroke=("outline", 1.3), pattern_clip=True),
        layer(BONE, Z, ellipse(28, 35.5, 3, 2.2), "secondary", order=1, shading="flat"),
    ]


def _dive_visor(params: dict) -> List[dict]:
    strap = rect(-2, 19, 60, 5)
    frame = round_rect(4, 13, 48, 18, 7)
    glass = round_rect(7, 16, 42, 12, 5)
    glint = poly([(11, 18), (22, 18), (17, 26), (9, 26)])
    return [
        layer(BONE, Z, strap, "secondary", order=0, shading="flat"),
        layer(BONE, Z, frame, "primary", order=1, shading="block", depth=3, stroke=("outline", 1.4), pattern_clip=True),
        layer(BONE, Z, glass, "accent", order=2, shading="flat"),
        layer(BONE, Z, glint, "secondary", shade=0.25, order=3, shading="flat"),
    ]


def _pirate_patch(params: dict) -> List[dict]:
    strap = line(2, 11, 54, 28)
    patch = ellipse(14, 22, 9.5, 8)
    cross = join(line(10, 19, 18, 25), line(18, 19, 10, 25))
    return [
        line_layer(BONE, Z, strap, "secondary", width=2.8, order=0),
        layer(BONE, Z, patch, "primary", order=1, shading="flat", stroke=("outline", 1.4), pattern_clip=True),
        line_layer(BONE, Z, cross, "accent", width=1.6, order=2),
    ]


def _clown_nose(params: dict) -> List[dict]:
    brows = join(
        round_rect(6, 11, 15, 4.5, 2.2),
        round_rect(35, 11, 15, 4.5, 2.2),
    )
    nose = circle(28, 30, 8.5)
    shine = ellipse(25, 27, 2.6, 2.0)
    return [
        layer(BONE, Z, brows, "secondary", order=0, shading="flat", stroke=("outline", 1.1)),
        layer(BONE, Z, nose, "primary", order=1, shading="gradient", stroke=("outline", 1.3), pattern_clip=True),
        layer(BONE, Z, shine, "accent", order=2, shading="flat"),
    ]


STYLES: List[StyleTemplate] = [
    StyleTemplate("sunglasses", _sunglasses),
    StyleTemplate("star_glasses", _star_glasses),
    StyleTemplate("hero_mask", _hero_mask),
    StyleTemplate("monocle", _monocle),
    StyleTemplate("moustache", _moustache),
    StyleTemplate("dive_visor", _dive_visor),
    StyleTemplate("pirate_patch", _pirate_patch),
    StyleTemplate("clown_nose", _clown_nose),
]
