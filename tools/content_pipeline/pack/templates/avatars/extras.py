"""Signature-part templates per avatar (doc/plans/026): 22 ids, each building one `_part(name,
layers)` authored in the *effective* box of its bone(s) -- see `body.Sizes`/`expand_bones`.

Face reference points, for layers placed relative to a HEAD w x h (from `LayerRenderer.drawFace`
scaled by `faceMatrix`): eyes at (0.25w, 0.4h) and (0.75w, 0.4h), about 0.11w x 0.16h; the smile
box spans x in [0.27w, 0.73w], y in [0.58h, 0.9h] (the arc sits in its lower half).

Z-bucket rule: `drawLayerList` draws the face just before the first FACE+ layer, so a PATCH
feature that must sit *under* the eyes/smile (muzzle, snout, tongue, cheeks, jaw shadow, eye
spot, stripes, chin) goes in z HEAD with `order >= 2` (the head block itself is order 1). A LINE
or NOSE feature that draws *over* the face (whiskers, nose, lashes, brows) goes in z FACE.
"""
from __future__ import annotations

from typing import Callable, Dict, List, Tuple

from tools.content_pipeline.pack.geometry import circle, ellipse, join, line, poly, rect, round_rect, star4
from tools.content_pipeline.pack.templates.avatars.body import Sizes, _part
from tools.content_pipeline.pack.templates.common import layer, line_layer

Point = Tuple[float, float]


def _mirror_pts(pts: List[Point], w: float) -> List[Point]:
    """Mirrors [pts] across the vertical centreline of a `w`-wide box: x -> w - x."""
    return [(w - x, y) for x, y in pts]


def _mirror_round_rect(x: float, y: float, w: float, h: float, r: float, box_w: float) -> str:
    return round_rect(box_w - x - w, y, w, h, r)


def _mirror_line(x1: float, y1: float, x2: float, y2: float, box_w: float) -> str:
    return line(box_w - x1, y1, box_w - x2, y2)


# --- cat ---------------------------------------------------------------------------------------

def cat_ears(sizes: Sizes) -> dict:
    w, h = sizes["HEAD"]
    outer_l = [(0.02 * w, 0.25 * h), (0.16 * w, -0.42 * h), (0.40 * w, 0.12 * h)]
    inner_l = [(0.09 * w, 0.2 * h), (0.17 * w, -0.25 * h), (0.32 * w, 0.12 * h)]
    return _part(
        "ears",
        [
            layer(
                "HEAD", "HEAD",
                join(poly(outer_l), poly(_mirror_pts(outer_l, w))),
                "tint", shade=-0.22, shading="flat",
            ),
            layer(
                "HEAD", "HEAD",
                join(poly(inner_l), poly(_mirror_pts(inner_l, w))),
                "secondary", shading="flat",
            ),
        ],
    )


def cat_muzzle(sizes: Sizes) -> dict:
    w, h = sizes["HEAD"]
    tuft_l = [(0.02 * w, 0.50 * h), (-0.18 * w, 0.58 * h), (-0.14 * w, 0.72 * h), (0.04 * w, 0.78 * h)]
    whisker_l = [(0.2 * w, 0.66 * h, -0.22 * w, 0.58 * h), (0.2 * w, 0.72 * h, -0.24 * w, 0.74 * h)]
    whiskers = join(
        *[line(*wl) for wl in whisker_l],
        *[_mirror_line(*wl, box_w=w) for wl in whisker_l],
    )
    return _part(
        "muzzle",
        [
            layer(
                "HEAD", "HEAD_OVER",
                join(poly(tuft_l), poly(_mirror_pts(tuft_l, w))),
                "tint", shade=-0.06, shading="flat",
            ),
            layer("HEAD", "HEAD", ellipse(0.5 * w, 0.72 * h, 0.24 * w, 0.16 * h), "primary", order=3, shading="flat"),
            layer(
                "HEAD", "FACE",
                poly([(0.44 * w, 0.56 * h), (0.56 * w, 0.56 * h), (0.5 * w, 0.64 * h)]),
                "secondary", shading="flat",
            ),
            line_layer("HEAD", "FACE", whiskers, "outline", width=1.5),
        ],
    )


def cat_legs(sizes: Sizes) -> dict:
    lw, lh = sizes["LEG_L"]
    return _part(
        "pants",
        [
            layer(
                "LEG_L", "LEGS",
                round_rect(-0.04 * lw, 0, 1.08 * lw, 0.78 * lh, 0.18 * lw),
                "tint", shade=-0.08, order=1, shading="block", depth=4, mirror=True,
            )
        ],
    )


def cat_stripes(sizes: Sizes) -> dict:
    w, h = sizes["HEAD"]
    return _part(
        "stripes",
        [
            layer(
                "HEAD", "HEAD",
                join(
                    poly([(0.42 * w, 0), (0.58 * w, 0), (0.5 * w, 0.2 * h)]),
                    poly([(0.22 * w, 0.02 * h), (0.32 * w, 0), (0.3 * w, 0.16 * h)]),
                    poly([(0.68 * w, 0), (0.78 * w, 0.02 * h), (0.7 * w, 0.16 * h)]),
                ),
                "accent", order=2, shading="flat",
            )
        ],
    )


def cat_tail(sizes: Sizes) -> dict:
    return _part(
        "tail",
        [
            layer(
                "TAIL", "TAIL",
                join(round_rect(0, 0, 70, 14, 7), round_rect(56, -30, 14, 44, 7)),
                "tint", shade=-0.1, shading="flat",
            ),
            layer(
                "TAIL", "TAIL",
                join(rect(14, 0, 6, 14), rect(30, 0, 6, 14), rect(46, 0, 6, 14), rect(56, -16, 14, 6)),
                "accent", order=1, shading="flat",
            ),
        ],
    )


# --- dog -----------------------------------------------------------------------------------------

def dog_ears(sizes: Sizes) -> dict:
    w, h = sizes["HEAD"]
    return _part(
        "ears",
        [
            layer(
                "HEAD", "HEAD_OVER",
                join(
                    round_rect(-0.22 * w, 0.05 * h, 0.30 * w, 0.80 * h, 0.12 * w),
                    round_rect(0.92 * w, 0.05 * h, 0.30 * w, 0.80 * h, 0.12 * w),
                ),
                "tint", shade=-0.3, shading="flat",
            )
        ],
    )


def dog_legs(sizes: Sizes) -> dict:
    lw, lh = sizes["LEG_L"]
    return _part(
        "pants",
        [
            layer(
                "LEG_L", "LEGS",
                round_rect(-0.04 * lw, 0, 1.08 * lw, 0.78 * lh, 0.18 * lw),
                "tint", shade=-0.10, order=1, shading="block", depth=4, mirror=True,
            )
        ],
    )


def dog_snout(sizes: Sizes) -> dict:
    w, h = sizes["HEAD"]
    return _part(
        "snout",
        [
            layer("HEAD", "HEAD", ellipse(0.5 * w, 0.74 * h, 0.22 * w, 0.17 * h), "primary", order=3, shading="flat"),
            layer(
                "HEAD", "HEAD", round_rect(0.43 * w, 0.82 * h, 0.14 * w, 0.16 * h, 0.06 * w),
                "accent", order=4, shading="flat",
            ),
            layer("HEAD", "FACE", ellipse(0.5 * w, 0.6 * h, 0.09 * w, 0.06 * h), "secondary", shading="flat"),
        ],
    )


def dog_spot(sizes: Sizes) -> dict:
    w, h = sizes["HEAD"]
    return _part(
        "spot",
        [layer("HEAD", "HEAD", ellipse(0.75 * w, 0.36 * h, 0.15 * w, 0.15 * h), "secondary", shade=0.3, order=2, shading="flat")],
    )


def dog_tail(sizes: Sizes) -> dict:
    """A stubby tail that tips up. The TAIL origin sits 6 au inside the torso's right edge, where ARM_L starts
    (`LayerGeometry.boneLayoutAu`), and TAIL draws behind ARM. So the tail must reach past 6 + arm width
    to show. It reaches aw + 34, so the tip stays clear of the arm through most of the dog's
    tailWag 1.8 swing (doc/plans/029)."""
    aw = sizes["ARM_L"][0]
    return _part(
        "tail",
        [
            layer(
                "TAIL", "TAIL",
                join(
                    round_rect(0, 0, aw + 28, 12, 6),
                    poly([(aw + 18, 4), (aw + 24, -18), (aw + 34, -16), (aw + 30, 8)]),
                ),
                "tint", shade=-0.22, shading="flat",
            )
        ],
    )


# --- knight --------------------------------------------------------------------------------------

def knight_pauldrons(sizes: Sizes) -> dict:
    aw, ah = sizes["ARM_L"]
    outer_plate = [
        (-0.32 * aw, 0.24 * ah),
        (-0.24 * aw, -0.20 * ah),
        (0.45 * aw, -0.18 * ah),
        (1.18 * aw, 0.02 * ah),
        (1.18 * aw, 0.26 * ah),
        (0.30 * aw, 0.30 * ah),
    ]
    lower_lame = [
        (-0.26 * aw, 0.24 * ah),
        (1.14 * aw, 0.22 * ah),
        (1.10 * aw, 0.38 * ah),
        (-0.20 * aw, 0.40 * ah),
    ]
    crest_stripe = [
        (0.08 * aw, -0.17 * ah),
        (0.34 * aw, -0.16 * ah),
        (0.30 * aw, 0.28 * ah),
        (0.04 * aw, 0.28 * ah),
    ]
    return _part(
        "pauldrons",
        [
            layer(
                "ARM_L", "ARM",
                poly(lower_lame),
                "secondary", shade=-0.12, order=4, shading="flat", stroke=("outline", 1.5), mirror=True,
            ),
            layer(
                "ARM_L", "ARM",
                poly(outer_plate),
                "secondary", order=5, shading="block", depth=4, stroke=("outline", 1.5), mirror=True,
            ),
            layer(
                "ARM_L", "ARM",
                poly(crest_stripe),
                "accent", order=6, shading="flat", mirror=True,
            ),
            layer(
                "ARM_L", "ARM",
                join(
                    circle(-0.10 * aw, 0.08 * ah, 2.5),
                    circle(0.65 * aw, 0.10 * ah, 2.5),
                    circle(0.95 * aw, 0.14 * ah, 2.5),
                ),
                "primary", order=7, shading="flat", mirror=True,
            ),
        ],
    )


def knight_breastplate(sizes: Sizes) -> dict:
    tw, th = sizes["TORSO"]
    gorget = [
        (0.14 * tw, -0.06 * th),
        (0.86 * tw, -0.06 * th),
        (0.94 * tw, 0.10 * th),
        (0.50 * tw, 0.16 * th),
        (0.06 * tw, 0.10 * th),
    ]
    tasset_l = [
        (-0.04 * tw, 0.78 * th),
        (0.46 * tw, 0.78 * th),
        (0.42 * tw, 0.98 * th),
        (-0.08 * tw, 0.96 * th),
    ]
    return _part(
        "breastplate",
        [
            layer(
                "TORSO", "TORSO",
                join(
                    circle(0.15 * tw, 0.12 * th, 2.5),
                    circle(0.85 * tw, 0.12 * th, 2.5),
                    circle(0.15 * tw, 0.6 * th, 2.5),
                    circle(0.85 * tw, 0.6 * th, 2.5),
                ),
                "secondary", order=2, shading="flat",
            ),
            layer(
                "TORSO", "TORSO",
                poly([(0.1 * tw, 0), (0.28 * tw, 0), (0.9 * tw, 0.84 * th), (0.72 * tw, 0.84 * th)]),
                "accent", order=2, shading="flat",
            ),
            layer(
                "TORSO", "TORSO_OVER",
                poly(gorget),
                "secondary", order=10, shading="flat", stroke=("outline", 1.4),
            ),
            layer(
                "TORSO", "TORSO_OVER",
                join(poly(tasset_l), poly(_mirror_pts(tasset_l, tw))),
                "secondary", shade=-0.08, order=10, shading="flat", stroke=("outline", 1.4),
            ),
        ],
    )


def knight_sideburns(sizes: Sizes) -> dict:
    w, h = sizes["HEAD"]
    cheek_guard_l = [
        (-0.14 * w, 0.18 * h),
        (0.06 * w, 0.16 * h),
        (0.08 * w, 0.62 * h),
        (-0.10 * w, 0.56 * h),
    ]
    return _part(
        "sideburns",
        [
            layer(
                "HEAD", "HEAD_OVER",
                join(poly(cheek_guard_l), poly(_mirror_pts(cheek_guard_l, w))),
                "secondary", order=2, shading="flat", stroke=("outline", 1.2),
            ),
            layer(
                "HEAD", "HEAD_OVER",
                join(
                    round_rect(-0.02 * w, 0.1 * h, 0.12 * w, 0.5 * h, 0.05 * w),
                    _mirror_round_rect(-0.02 * w, 0.1 * h, 0.12 * w, 0.5 * h, 0.05 * w, w),
                ),
                "primary", shading="flat",
            ),
            layer(
                "HEAD", "HEAD_OVER", round_rect(0, -0.04 * h, w, 0.18 * h, 0.08 * w),
                "primary", shading="flat",
            ),
            layer(
                "HEAD", "HEAD", round_rect(0.18 * w, 0.8 * h, 0.64 * w, 0.2 * h, 0.08 * w),
                "tint", shade=-0.15, order=2, shading="flat",
            ),
        ],
    )


# --- princess --------------------------------------------------------------------------------------

def princess_hair(sizes: Sizes) -> dict:
    w, h = sizes["HEAD"]
    return _part(
        "hair",
        [
            layer(
                "HEAD", "BACK", round_rect(-0.35 * w, -0.08 * h, 1.7 * w, 2.1 * h, 0.5 * w),
                "primary", shading="flat", parallax=0.9,
            ),
            layer(
                "HEAD", "HEAD_OVER",
                join(
                    round_rect(-0.12 * w, 0.05 * h, 0.2 * w, 0.95 * h, 0.1 * w),
                    _mirror_round_rect(-0.12 * w, 0.05 * h, 0.2 * w, 0.95 * h, 0.1 * w, w),
                ),
                "primary", shading="flat",
            ),
            layer(
                "HEAD", "HEAD_OVER", ellipse(0.5 * w, 0.06 * h, 0.56 * w, 0.16 * h),
                "primary", shading="flat",
            ),
        ],
    )


def princess_skirt(sizes: Sizes) -> dict:
    lw, lh = sizes["LEG_L"]
    return _part(
        "pants",
        [
            layer(
                "LEG_L", "LEGWEAR",
                poly([(0, 0), (1.05 * lw, 0), (1.9 * lw, 0.7 * lh), (0, 0.7 * lh)]),
                "secondary", mirror=True,
            ),
            line_layer(
                "LEG_L", "LEGWEAR", line(0, 0.7 * lh, 1.9 * lw, 0.7 * lh),
                "outline", width=1.5, order=1, mirror=True,
            ),
        ],
    )


def princess_face(sizes: Sizes) -> dict:
    w, h = sizes["HEAD"]
    lash_lines: List[str] = []
    for cx in (0.25 * w, 0.75 * w):
        lash_lines.append(line(cx - 0.08 * w, 0.31 * h, cx - 0.12 * w, 0.25 * h))
        lash_lines.append(line(cx, 0.29 * h, cx, 0.22 * h))
        lash_lines.append(line(cx + 0.08 * w, 0.31 * h, cx + 0.12 * w, 0.25 * h))
    return _part(
        "lashes",
        [
            line_layer("HEAD", "FACE", join(*lash_lines), "outline", width=1.2),
            layer(
                "HEAD", "HEAD",
                join(
                    ellipse(0.17 * w, 0.6 * h, 0.08 * w, 0.05 * h),
                    ellipse(0.83 * w, 0.6 * h, 0.08 * w, 0.05 * h),
                ),
                "secondary", shade=0.35, order=2, shading="flat",
            ),
        ],
    )


def princess_tiara(sizes: Sizes) -> dict:
    w, h = sizes["HEAD"]
    return _part(
        "tiara",
        [
            layer(
                "HEAD", "HEAD_OVER",
                poly(
                    [
                        (0.3 * w, 0.02 * h), (0.36 * w, -0.12 * h), (0.43 * w, 0),
                        (0.5 * w, -0.18 * h), (0.57 * w, 0), (0.64 * w, -0.12 * h), (0.7 * w, 0.02 * h),
                    ]
                ),
                "accent", order=1, shading="flat", stroke=("primary", 1),
            )
        ],
    )


# --- wizard --------------------------------------------------------------------------------------

def wizard_beard(sizes: Sizes) -> dict:
    w, h = sizes["HEAD"]
    return _part(
        "beard",
        [
            layer(
                "HEAD", "HEAD_OVER",
                poly(
                    [
                        (0.06 * w, 0.5 * h), (0.24 * w, 0.92 * h), (0.5 * w, 0.96 * h), (0.76 * w, 0.92 * h),
                        (0.94 * w, 0.5 * h), (1.05 * w, 1.2 * h), (0.85 * w, 1.85 * h), (0.5 * w, 2.3 * h),
                        (0.15 * w, 1.85 * h), (-0.05 * w, 1.2 * h),
                    ]
                ),
                "primary",
            )
        ],
    )


def wizard_brows(sizes: Sizes) -> dict:
    w, h = sizes["HEAD"]
    brow_l = [(0.1 * w, 0.24 * h), (0.4 * w, 0.2 * h), (0.4 * w, 0.27 * h), (0.12 * w, 0.3 * h)]
    return _part(
        "brows",
        [
            layer(
                "HEAD", "FACE",
                join(poly(brow_l), poly(_mirror_pts(brow_l, w))),
                "primary", shade=-0.15, shading="flat",
            ),
            layer(
                "HEAD", "FACE",
                poly([(0.47 * w, 0.38 * h), (0.53 * w, 0.38 * h), (0.6 * w, 0.66 * h), (0.44 * w, 0.66 * h)]),
                "tint", shade=-0.15, order=1, shading="flat",
            ),
        ],
    )


def wizard_robe(sizes: Sizes) -> dict:
    lw, lh = sizes["LEG_L"]
    return _part(
        "pants",
        [
            layer(
                "LEG_L", "LEGWEAR",
                poly([(0, 0), (1.1 * lw, 0), (1.45 * lw, 0.92 * lh), (0, 0.92 * lh)]),
                "skin", mirror=True,
            ),
            layer(
                "LEG_L", "LEGWEAR",
                poly([(0, 0.8 * lh), (1.4 * lw, 0.8 * lh), (1.45 * lw, 0.92 * lh), (0, 0.92 * lh)]),
                "accent", order=1, shading="flat", mirror=True,
            ),
            layer(
                "LEG_L", "LEGWEAR",
                join(star4(0.4 * lw, 0.86 * lh, 3), star4(1.0 * lw, 0.86 * lh, 3)),
                "secondary", order=2, shading="flat", mirror=True,
            ),
        ],
    )


# --- witch --------------------------------------------------------------------------------------

_WITCH_HAIR_FRACS: List[Point] = [
    (0.5, -0.15), (0.8, -0.08), (1.1, -0.12), (1.15, 0.1), (1.5, 0.15), (1.3, 0.4), (1.6, 0.6),
    (1.3, 0.8), (1.55, 1.1), (1.2, 1.15), (1.35, 1.5), (0.95, 1.3), (0.5, 1.2), (0.05, 1.3),
    (-0.35, 1.5), (-0.2, 1.15), (-0.55, 1.1), (-0.3, 0.8), (-0.6, 0.6), (-0.3, 0.4), (-0.5, 0.15),
    (-0.15, 0.1), (-0.1, -0.12), (0.2, -0.08),
]


def witch_hair(sizes: Sizes) -> dict:
    w, h = sizes["HEAD"]
    spiky = [(fx * w, fy * h) for fx, fy in _WITCH_HAIR_FRACS]
    return _part(
        "hair",
        [
            layer("HEAD", "BACK", poly(spiky), "primary", shading="flat", parallax=0.9),
            layer(
                "HEAD", "HEAD_OVER",
                join(
                    poly([(0, 0), (0.35 * w, 0), (0.1 * w, 0.35 * h)]),
                    poly([(0.65 * w, 0), (w, 0), (0.9 * w, 0.35 * h)]),
                    poly([(0.3 * w, -0.05 * h), (0.7 * w, -0.05 * h), (0.5 * w, 0.2 * h)]),
                ),
                "primary", shading="flat",
            ),
        ],
    )


def witch_face(sizes: Sizes) -> dict:
    w, h = sizes["HEAD"]
    return _part(
        "nose",
        [
            layer(
                "HEAD", "FACE",
                poly(
                    [
                        (0.48 * w, 0.36 * h), (0.56 * w, 0.36 * h), (0.72 * w, 0.6 * h),
                        (0.6 * w, 0.66 * h), (0.56 * w, 0.6 * h), (0.46 * w, 0.58 * h),
                    ]
                ),
                "tint", shade=-0.12,
            ),
            layer("HEAD", "FACE", circle(0.68 * w, 0.56 * h, 2), "tint", shade=-0.35, order=1, shading="flat"),
            layer(
                "HEAD", "HEAD",
                poly([(0.3 * w, 0.9 * h), (0.7 * w, 0.9 * h), (0.5 * w, 1.12 * h)]),
                "tint", order=2, shading="flat",
            ),
        ],
    )


def witch_stockings(sizes: Sizes) -> dict:
    lw, lh = sizes["LEG_L"]
    stripes: List[str] = []
    y = 0.1 * lh
    step = 0.14 * lh
    while y < 0.9 * lh:
        stripes.append(rect(0, y, lw, 0.06 * lh))
        y += step
    return _part(
        "legs",
        [
            layer("LEG_L", "LEGS", rect(0, 0, lw, lh), "accent", shading="block", depth=4, mirror=True),
            layer("LEG_L", "LEGS", join(*stripes), "primary", order=1, shading="flat", mirror=True),
        ],
    )


def witch_skirt(sizes: Sizes) -> dict:
    lw, lh = sizes["LEG_L"]
    return _part(
        "pants",
        [
            layer(
                "LEG_L", "LEGWEAR",
                poly(
                    [
                        (0, 0), (1.15 * lw, 0), (1.5 * lw, 0.42 * lh), (1.25 * lw, 0.36 * lh),
                        (1.1 * lw, 0.46 * lh), (0.85 * lw, 0.38 * lh), (0.6 * lw, 0.48 * lh),
                        (0.35 * lw, 0.38 * lh), (0, 0.46 * lh),
                    ]
                ),
                "secondary", mirror=True,
            )
        ],
    )


# --- fox ----------------------------------------------------------------------------------------

def fox_ears(sizes: Sizes) -> dict:
    w, h = sizes["HEAD"]
    outer_l = [(0.0 * w, 0.28 * h), (0.12 * w, -0.46 * h), (0.42 * w, 0.10 * h)]
    tip_l = [(0.05 * w, -0.05 * h), (0.12 * w, -0.46 * h), (0.25 * w, -0.10 * h)]
    inner_l = [(0.08 * w, 0.20 * h), (0.14 * w, -0.22 * h), (0.34 * w, 0.12 * h)]
    return _part(
        "ears",
        [
            layer(
                "HEAD", "HEAD",
                join(poly(outer_l), poly(_mirror_pts(outer_l, w))),
                "tint", shade=-0.15, shading="flat",
            ),
            layer(
                "HEAD", "HEAD",
                join(poly(tip_l), poly(_mirror_pts(tip_l, w))),
                "secondary", order=1, shading="flat",
            ),
            layer(
                "HEAD", "HEAD",
                join(poly(inner_l), poly(_mirror_pts(inner_l, w))),
                "primary", order=2, shading="flat",
            ),
        ],
    )


def fox_muzzle(sizes: Sizes) -> dict:
    w, h = sizes["HEAD"]
    cheek_l = [(-0.18 * w, 0.58 * h), (0.5 * w, 0.54 * h), (0.5 * w, 0.96 * h), (0.04 * w, 0.90 * h)]
    tuft_l = [(-0.02 * w, 0.46 * h), (-0.20 * w, 0.54 * h), (-0.04 * w, 0.68 * h)]
    whisker_l = [(0.18 * w, 0.68 * h, -0.18 * w, 0.64 * h), (0.18 * w, 0.74 * h, -0.18 * w, 0.76 * h)]
    whiskers = join(
        *[line(*wl) for wl in whisker_l],
        *[_mirror_line(*wl, box_w=w) for wl in whisker_l],
    )
    return _part(
        "muzzle",
        [
            layer(
                "HEAD", "HEAD_OVER",
                join(poly(tuft_l), poly(_mirror_pts(tuft_l, w))),
                "primary", shading="flat",
            ),
            layer(
                "HEAD", "HEAD",
                join(poly(cheek_l), poly(_mirror_pts(cheek_l, w))),
                "primary", order=3, shading="flat",
            ),
            layer(
                "HEAD", "FACE",
                poly([(0.43 * w, 0.54 * h), (0.57 * w, 0.54 * h), (0.5 * w, 0.64 * h)]),
                "secondary", shading="flat",
            ),
            line_layer("HEAD", "FACE", whiskers, "outline", width=1.5),
        ],
    )


def fox_bib(sizes: Sizes) -> dict:
    tw, th = sizes["TORSO"]
    return _part(
        "bib",
        [
            layer(
                "TORSO", "TORSO",
                poly([(0.18 * tw, 0.04 * th), (0.82 * tw, 0.04 * th), (0.68 * tw, 0.44 * th), (0.5 * tw, 0.68 * th), (0.32 * tw, 0.44 * th)]),
                "primary", order=2, shading="flat",
            ),
            layer(
                "TORSO", "TORSO_OVER",
                poly([(0.24 * tw, -0.02 * th), (0.76 * tw, -0.02 * th), (0.64 * tw, 0.18 * th), (0.50 * tw, 0.28 * th), (0.36 * tw, 0.18 * th)]),
                "primary", order=10, shading="flat", stroke=("outline", 1.2),
            ),
        ],
    )


def fox_legs(sizes: Sizes) -> dict:
    lw, lh = sizes["LEG_L"]
    return _part(
        "pants",
        [
            layer(
                "LEG_L", "LEGS",
                round_rect(-0.04 * lw, 0, 1.08 * lw, 0.78 * lh, 0.18 * lw),
                "secondary", order=1, shading="block", depth=4, mirror=True,
            )
        ],
    )


def fox_tail(sizes: Sizes) -> dict:
    aw = sizes["ARM_L"][0]
    return _part(
        "tail",
        [
            layer(
                "TAIL", "TAIL",
                poly([(0, 2), (aw + 14, -8), (aw + 36, -24), (aw + 32, 8), (aw + 10, 18), (0, 14)]),
                "tint", shade=-0.1, shading="flat",
            ),
            layer(
                "TAIL", "TAIL",
                poly([(aw + 18, -12), (aw + 36, -24), (aw + 32, 8), (aw + 20, 4)]),
                "primary", order=1, shading="flat",
            ),
        ],
    )


# --- owl ----------------------------------------------------------------------------------------

def owl_tufts(sizes: Sizes) -> dict:
    w, h = sizes["HEAD"]
    tuft_l = [(-0.04 * w, 0.24 * h), (-0.26 * w, -0.22 * h), (0.28 * w, 0.06 * h)]
    return _part(
        "ears",
        [
            layer(
                "HEAD", "HEAD_OVER",
                join(poly(tuft_l), poly(_mirror_pts(tuft_l, w))),
                "primary", shading="flat", stroke=("outline", 1.2),
            ),
        ],
    )


def owl_face(sizes: Sizes) -> dict:
    w, h = sizes["HEAD"]
    return _part(
        "beak",
        [
            layer(
                "HEAD", "HEAD",
                join(
                    ellipse(0.26 * w, 0.42 * h, 0.22 * w, 0.24 * h),
                    ellipse(0.74 * w, 0.42 * h, 0.22 * w, 0.24 * h),
                ),
                "accent", order=2, shading="flat",
            ),
            layer(
                "HEAD", "FACE",
                poly([(0.5 * w, 0.42 * h), (0.58 * w, 0.54 * h), (0.5 * w, 0.68 * h), (0.42 * w, 0.54 * h)]),
                "secondary", shading="flat",
            ),
        ],
    )


def owl_chest(sizes: Sizes) -> dict:
    tw, th = sizes["TORSO"]
    chevrons = join(
        poly([(0.34 * tw, 0.26 * th), (0.42 * tw, 0.34 * th), (0.50 * tw, 0.26 * th), (0.42 * tw, 0.30 * th)]),
        poly([(0.50 * tw, 0.26 * th), (0.58 * tw, 0.34 * th), (0.66 * tw, 0.26 * th), (0.58 * tw, 0.30 * th)]),
        poly([(0.38 * tw, 0.44 * th), (0.50 * tw, 0.54 * th), (0.62 * tw, 0.44 * th), (0.50 * tw, 0.49 * th)]),
    )
    return _part(
        "feather_chest",
        [
            layer("TORSO", "TORSO", ellipse(0.5 * tw, 0.48 * th, 0.34 * tw, 0.38 * th), "accent", order=2, shading="flat"),
            layer("TORSO", "TORSO", chevrons, "primary", order=3, shading="flat"),
            layer(
                "TORSO", "TORSO_OVER",
                join(
                    ellipse(-0.02 * tw, 0.54 * th, 0.12 * tw, 0.34 * th),
                    ellipse(1.02 * tw, 0.54 * th, 0.12 * tw, 0.34 * th),
                ),
                "tint", shade=-0.06, order=10, shading="flat", stroke=("outline", 1.2),
            ),
        ],
    )


def owl_legs(sizes: Sizes) -> dict:
    lw, lh = sizes["LEG_L"]
    return _part(
        "pants",
        [
            layer(
                "LEG_L", "LEGS",
                round_rect(-0.08 * lw, 0, 1.16 * lw, 0.74 * lh, 0.28 * lw),
                "tint", shade=-0.06, order=1, shading="block", depth=4, mirror=True,
            )
        ],
    )


def owl_talons(sizes: Sizes) -> dict:
    lw, lh = sizes["LEG_L"]
    return _part(
        "shoes",
        [
            layer(
                "LEG_L", "FOOTWEAR",
                join(
                    round_rect(-0.08 * lw, 0.76 * lh, 0.38 * lw, 0.24 * lh, 3),
                    round_rect(0.30 * lw, 0.76 * lh, 0.38 * lw, 0.24 * lh, 3),
                    round_rect(0.68 * lw, 0.76 * lh, 0.38 * lw, 0.24 * lh, 3),
                ),
                "secondary", shading="block", depth=4, mirror=True,
            )
        ],
    )


def owl_tail(sizes: Sizes) -> dict:
    aw = sizes["ARM_L"][0]
    return _part(
        "tail",
        [
            layer(
                "TAIL", "TAIL",
                poly([(0, 0), (aw + 26, -8), (aw + 24, 6), (aw + 26, 18), (0, 14)]),
                "primary", shading="flat",
            ),
            layer(
                "TAIL", "TAIL",
                poly([(0, 2), (aw + 18, -2), (aw + 18, 12), (0, 12)]),
                "tint", order=1, shading="flat",
            ),
        ],
    )


# --- bear ---------------------------------------------------------------------------------------

def bear_ears(sizes: Sizes) -> dict:
    w, h = sizes["HEAD"]
    return _part(
        "ears",
        [
            layer(
                "HEAD", "HEAD_OVER",
                join(circle(0.04 * w, 0.14 * h, 0.22 * w), circle(0.96 * w, 0.14 * h, 0.22 * w)),
                "tint", shade=-0.14, shading="flat",
            ),
            layer(
                "HEAD", "HEAD_OVER",
                join(circle(0.04 * w, 0.15 * h, 0.12 * w), circle(0.96 * w, 0.15 * h, 0.12 * w)),
                "primary", order=1, shading="flat",
            ),
        ],
    )


def bear_snout(sizes: Sizes) -> dict:
    w, h = sizes["HEAD"]
    return _part(
        "snout",
        [
            layer(
                "HEAD", "HEAD",
                join(
                    ellipse(0.06 * w, 0.66 * h, 0.18 * w, 0.22 * h),
                    ellipse(0.94 * w, 0.66 * h, 0.18 * w, 0.22 * h),
                ),
                "tint", shade=-0.04, order=2, shading="flat",
            ),
            layer("HEAD", "HEAD", ellipse(0.5 * w, 0.72 * h, 0.28 * w, 0.20 * h), "primary", order=3, shading="flat"),
            layer("HEAD", "FACE", ellipse(0.5 * w, 0.58 * h, 0.12 * w, 0.08 * h), "secondary", shading="flat"),
            line_layer("HEAD", "FACE", line(0.5 * w, 0.64 * h, 0.5 * w, 0.76 * h), "outline", width=1.6, order=1),
        ],
    )


def bear_belly(sizes: Sizes) -> dict:
    tw, th = sizes["TORSO"]
    return _part(
        "belly",
        [
            layer(
                "TORSO", "TORSO",
                ellipse(0.5 * tw, 0.54 * th, 0.64 * tw, 0.50 * th),
                "tint", order=2, shading="gradient",
            ),
            layer(
                "TORSO", "TORSO",
                ellipse(0.5 * tw, 0.56 * th, 0.44 * tw, 0.40 * th),
                "primary", order=3, shading="flat",
            ),
            layer(
                "TORSO", "TORSO_OVER",
                join(
                    ellipse(-0.02 * tw, 0.56 * th, 0.14 * tw, 0.38 * th),
                    ellipse(1.02 * tw, 0.56 * th, 0.14 * tw, 0.38 * th),
                    ellipse(0.50 * tw, 0.84 * th, 0.56 * tw, 0.24 * th),
                ),
                "tint", order=10, shading="gradient",
            ),
            layer(
                "TORSO", "TORSO_OVER",
                join(
                    ellipse(0.50 * tw, 0.83 * th, 0.40 * tw, 0.17 * th),
                    poly([(0.34 * tw, -0.02 * th), (0.66 * tw, -0.02 * th), (0.58 * tw, 0.14 * th), (0.50 * tw, 0.20 * th), (0.42 * tw, 0.14 * th)]),
                ),
                "primary", order=11, shading="flat",
            ),
        ],
    )


def bear_arms(sizes: Sizes) -> dict:
    aw, ah = sizes["ARM_L"]
    hw, hh = sizes["HAND_L"]
    return _part(
        "arms",
        [
            layer(
                "ARM_L", "ARM",
                round_rect(-0.08 * aw, 0.02 * ah, 1.16 * aw, 0.78 * ah, 0.35 * aw),
                "tint", order=0, shading="block", depth=4, mirror=True,
            ),
            layer(
                "ARM_L", "ARM",
                ellipse(0.96 * aw, 0.28 * ah, 0.18 * aw, 0.24 * ah),
                "tint", shade=-0.06, order=4, shading="flat", mirror=True,
            ),
            layer(
                "HAND_L", "HAND",
                join(
                    round_rect(0.10 * hw, 0.78 * hh, 0.18 * hw, 0.24 * hh, 2),
                    round_rect(0.41 * hw, 0.80 * hh, 0.18 * hw, 0.24 * hh, 2),
                    round_rect(0.72 * hw, 0.78 * hh, 0.18 * hw, 0.24 * hh, 2),
                ),
                "secondary", order=2, shading="flat", mirror=True,
            ),
        ],
    )


def bear_legs(sizes: Sizes) -> dict:
    lw, lh = sizes["LEG_L"]
    return _part(
        "pants",
        [
            layer(
                "LEG_L", "LEGS",
                round_rect(-0.08 * lw, 0, 1.16 * lw, 0.78 * lh, 0.25 * lw),
                "tint", shade=-0.08, order=1, shading="block", depth=4, mirror=True,
            )
        ],
    )


def bear_tail(sizes: Sizes) -> dict:
    aw = sizes["ARM_L"][0]
    return _part(
        "tail",
        [
            layer(
                "TAIL", "TAIL",
                join(round_rect(0, 2, aw + 12, 10, 5), circle(aw + 12, 6, 10)),
                "tint", shade=-0.16, shading="flat",
            )
        ],
    )


# --- robot --------------------------------------------------------------------------------------

def robot_antenna(sizes: Sizes) -> dict:
    w, h = sizes["HEAD"]
    return _part(
        "antenna",
        [
            layer(
                "HEAD", "HEAD_OVER",
                join(
                    round_rect(0.46 * w, -0.34 * h, 0.08 * w, 0.36 * h, 2),
                    round_rect(-0.18 * w, 0.28 * h, 0.18 * w, 0.34 * h, 3),
                    round_rect(1.00 * w, 0.28 * h, 0.18 * w, 0.34 * h, 3),
                ),
                "secondary", shading="flat", stroke=("outline", 1.3),
            ),
            layer(
                "HEAD", "HEAD_OVER",
                join(
                    circle(0.5 * w, -0.38 * h, 0.10 * w),
                    circle(-0.22 * w, 0.45 * h, 0.07 * w),
                    circle(1.22 * w, 0.45 * h, 0.07 * w),
                ),
                "primary", order=1, shading="flat", stroke=("outline", 1.2),
            ),
        ],
    )


def robot_visor(sizes: Sizes) -> dict:
    w, h = sizes["HEAD"]
    return _part(
        "visor",
        [
            layer(
                "HEAD", "HEAD",
                round_rect(0.08 * w, 0.12 * h, 0.84 * w, 0.14 * h, 3),
                "primary", order=2, shading="flat", stroke=("outline", 1.2),
            ),
            layer(
                "HEAD", "HEAD",
                join(
                    round_rect(0.18 * w, 0.80 * h, 0.64 * w, 0.14 * h, 2),
                    circle(0.10 * w, 0.10 * h, 2.2),
                    circle(0.90 * w, 0.10 * h, 2.2),
                    circle(0.10 * w, 0.88 * h, 2.2),
                    circle(0.90 * w, 0.88 * h, 2.2),
                ),
                "secondary", order=3, shading="flat",
            ),
        ],
    )


def robot_core(sizes: Sizes) -> dict:
    tw, th = sizes["TORSO"]
    return _part(
        "chest_core",
        [
            layer(
                "TORSO", "TORSO",
                round_rect(0.18 * tw, 0.16 * th, 0.64 * tw, 0.56 * th, 6),
                "secondary", order=2, shading="flat",
            ),
            layer(
                "TORSO", "TORSO",
                circle(0.5 * tw, 0.44 * th, 0.16 * tw),
                "primary", order=3, shading="flat",
            ),
            layer(
                "TORSO", "TORSO",
                circle(0.5 * tw, 0.44 * th, 0.07 * tw),
                "accent", order=4, shading="flat",
            ),
            layer(
                "TORSO", "TORSO_OVER",
                join(
                    round_rect(0.26 * tw, -0.06 * th, 0.48 * tw, 0.10 * th, 3),
                    round_rect(-0.10 * tw, 0.26 * th, 0.12 * tw, 0.46 * th, 3),
                    round_rect(0.98 * tw, 0.26 * th, 0.12 * tw, 0.46 * th, 3),
                ),
                "secondary", order=10, shading="flat", stroke=("outline", 1.3),
            ),
            layer(
                "TORSO", "TORSO_OVER",
                join(
                    circle(-0.04 * tw, 0.38 * th, 2.5),
                    circle(-0.04 * tw, 0.58 * th, 2.5),
                    circle(1.04 * tw, 0.38 * th, 2.5),
                    circle(1.04 * tw, 0.58 * th, 2.5),
                ),
                "primary", order=11, shading="flat",
            ),
        ],
    )


def robot_arms(sizes: Sizes) -> dict:
    aw, ah = sizes["ARM_L"]
    return _part(
        "arms",
        [
            layer(
                "ARM_L", "ARM",
                rect(0.22 * aw, 0, 0.56 * aw, 0.92 * ah),
                "outline", shade=0.15, order=0, shading="block", depth=4, mirror=True,
            ),
            layer(
                "ARM_L", "ARM",
                join(
                    rect(0.08 * aw, 0.08 * ah, 0.14 * aw, 0.80 * ah),
                    rect(0.78 * aw, 0.08 * ah, 0.14 * aw, 0.80 * ah),
                    round_rect(0.14 * aw, 0.24 * ah, 0.72 * aw, 0.08 * ah, 2),
                    round_rect(0.14 * aw, 0.36 * ah, 0.72 * aw, 0.08 * ah, 2),
                    round_rect(0.14 * aw, 0.74 * ah, 0.72 * aw, 0.08 * ah, 2),
                ),
                "secondary", order=1, shading="flat", stroke=("outline", 1.1), mirror=True,
            ),
        ],
    )


def robot_joints(sizes: Sizes) -> dict:
    aw, ah = sizes["ARM_L"]
    return _part(
        "shoulder_bolts",
        [
            layer(
                "ARM_L", "ARM",
                join(
                    ellipse(0.50 * aw, 0.12 * ah, 0.68 * aw, 0.14 * ah),
                    round_rect(-0.20 * aw, 0.48 * ah, 1.40 * aw, 0.15 * ah, 4),
                    round_rect(-0.14 * aw, 0.66 * ah, 1.28 * aw, 0.10 * ah, 3),
                    rect(-0.16 * aw, 0.24 * ah, 0.14 * aw, 0.44 * ah),
                    rect(1.02 * aw, 0.24 * ah, 0.14 * aw, 0.44 * ah),
                ),
                "secondary", order=4, shading="flat", stroke=("outline", 1.4), mirror=True,
            ),
            layer(
                "ARM_L", "ARM",
                join(
                    circle(0.50 * aw, 0.12 * ah, 0.16 * aw),
                    circle(-0.08 * aw, 0.555 * ah, 0.09 * aw),
                    circle(1.08 * aw, 0.555 * ah, 0.09 * aw),
                ),
                "accent", order=5, shading="flat", mirror=True,
            ),
            layer(
                "ARM_L", "ARM",
                circle(0.50 * aw, 0.555 * ah, 0.13 * aw),
                "primary", order=6, shading="flat", stroke=("outline", 1.2), mirror=True,
            ),
        ],
    )


def robot_claws(sizes: Sizes) -> dict:
    hw, hh = sizes["HAND_L"]
    jaw_l = [
        (0.04 * hw, 0.14 * hh),
        (-0.18 * hw, 0.52 * hh),
        (0.16 * hw, 0.98 * hh),
        (0.32 * hw, 0.86 * hh),
        (0.14 * hw, 0.54 * hh),
        (0.30 * hw, 0.24 * hh),
    ]
    jaw_r = _mirror_pts(jaw_l, hw)
    return _part(
        "hands",
        [
            layer(
                "HAND_L", "HAND",
                join(poly(jaw_l), poly(jaw_r)),
                "secondary", order=0, shading="block", depth=4, stroke=("outline", 1.4), mirror=True,
            ),
            layer(
                "HAND_L", "HAND",
                round_rect(0.06 * hw, 0.04 * hh, 0.88 * hw, 0.22 * hh, 3),
                "accent", order=1, shading="flat", stroke=("outline", 1.2), mirror=True,
            ),
        ],
    )


def robot_legs(sizes: Sizes) -> dict:
    lw, lh = sizes["LEG_L"]
    return _part(
        "pants",
        [
            layer(
                "LEG_L", "LEGS",
                join(
                    rect(0.14 * lw, 0, 0.72 * lw, 0.76 * lh),
                    round_rect(-0.06 * lw, 0.34 * lh, 1.12 * lw, 0.14 * lh, 3),
                ),
                "secondary", order=1, shading="block", depth=4, stroke=("outline", 1.2), mirror=True,
            ),
            layer(
                "LEG_L", "LEGS",
                circle(0.50 * lw, 0.41 * lh, 0.12 * lw),
                "accent", order=2, shading="flat", mirror=True,
            ),
        ],
    )


# --- unicorn ------------------------------------------------------------------------------------

def unicorn_horn_ears(sizes: Sizes) -> dict:
    w, h = sizes["HEAD"]
    ear_l = [(0.04 * w, 0.18 * h), (0.10 * w, -0.26 * h), (0.30 * w, 0.08 * h)]
    inner_l = [(0.08 * w, 0.14 * h), (0.12 * w, -0.14 * h), (0.24 * w, 0.08 * h)]
    return _part(
        "horn",
        [
            layer(
                "HEAD", "HEAD",
                join(poly(ear_l), poly(_mirror_pts(ear_l, w))),
                "tint", shade=-0.08, shading="flat",
            ),
            layer(
                "HEAD", "HEAD",
                join(poly(inner_l), poly(_mirror_pts(inner_l, w))),
                "secondary", order=1, shading="flat",
            ),
            layer(
                "HEAD", "HEAD_OVER",
                poly([(0.40 * w, 0.06 * h), (0.50 * w, -0.48 * h), (0.60 * w, 0.06 * h)]),
                "primary", order=2, shading="flat", stroke=("outline", 1.2),
            ),
        ],
    )


def unicorn_mane(sizes: Sizes) -> dict:
    w, h = sizes["HEAD"]
    return _part(
        "mane",
        [
            layer(
                "HEAD", "BACK",
                round_rect(-0.28 * w, -0.04 * h, 1.56 * w, 1.70 * h, 0.40 * w),
                "secondary", shading="flat", parallax=0.9,
            ),
            layer(
                "HEAD", "BACK",
                round_rect(-0.20 * w, 0.20 * h, 1.40 * w, 1.30 * h, 0.35 * w),
                "accent", order=1, shading="flat", parallax=0.9,
            ),
            layer(
                "HEAD", "HEAD_OVER",
                poly([(0.24 * w, -0.02 * h), (0.42 * w, -0.06 * h), (0.34 * w, 0.22 * h)]),
                "secondary", order=1, shading="flat",
            ),
        ],
    )


def unicorn_muzzle(sizes: Sizes) -> dict:
    w, h = sizes["HEAD"]
    return _part(
        "muzzle",
        [
            layer(
                "HEAD", "HEAD",
                ellipse(0.5 * w, 0.74 * h, 0.24 * w, 0.16 * h),
                "secondary", shade=0.35, order=3, shading="flat",
            ),
            layer(
                "HEAD", "FACE",
                join(circle(0.42 * w, 0.62 * h, 1.8), circle(0.58 * w, 0.62 * h, 1.8)),
                "accent", shading="flat",
            ),
        ],
    )


def unicorn_tail(sizes: Sizes) -> dict:
    aw = sizes["ARM_L"][0]
    return _part(
        "tail",
        [
            layer(
                "TAIL", "TAIL",
                poly([(0, 0), (aw + 20, -10), (aw + 36, -4), (aw + 32, 16), (0, 14)]),
                "secondary", shading="flat",
            ),
            layer(
                "TAIL", "TAIL",
                poly([(0, 4), (aw + 18, -2), (aw + 34, 4), (aw + 26, 16), (0, 12)]),
                "accent", order=1, shading="flat",
            ),
            layer(
                "TAIL", "TAIL",
                poly([(0, 6), (aw + 14, 4), (aw + 28, 10), (0, 12)]),
                "primary", order=2, shading="flat",
            ),
        ],
    )


def unicorn_legs(sizes: Sizes) -> dict:
    lw, lh = sizes["LEG_L"]
    return _part(
        "pants",
        [
            layer(
                "LEG_L", "LEGS",
                round_rect(-0.04 * lw, 0, 1.08 * lw, 0.76 * lh, 0.16 * lw),
                "tint", shade=-0.04, order=1, shading="block", depth=4, mirror=True,
            )
        ],
    )


def unicorn_hooves(sizes: Sizes) -> dict:
    lw, lh = sizes["LEG_L"]
    return _part(
        "shoes",
        [
            layer(
                "LEG_L", "FOOTWEAR",
                round_rect(-0.08 * lw, 0.76 * lh, 1.16 * lw, 0.26 * lh, 4),
                "primary", shading="block", depth=4, mirror=True,
            )
        ],
    )


# --- alien --------------------------------------------------------------------------------------

def alien_antennae(sizes: Sizes) -> dict:
    w, h = sizes["HEAD"]
    ear_l = [(-0.02 * w, 0.34 * h), (-0.24 * w, 0.22 * h), (-0.02 * w, 0.56 * h)]
    stalk_l = [(0.14 * w, 0.10 * h), (-0.14 * w, -0.32 * h), (-0.06 * w, -0.34 * h), (0.22 * w, 0.08 * h)]
    return _part(
        "antennae",
        [
            layer(
                "HEAD", "HEAD",
                join(poly(ear_l), poly(_mirror_pts(ear_l, w))),
                "tint", shade=-0.12, shading="flat",
            ),
            layer(
                "HEAD", "HEAD_OVER",
                join(poly(stalk_l), poly(_mirror_pts(stalk_l, w))),
                "primary", shading="flat",
            ),
            layer(
                "HEAD", "HEAD_OVER",
                join(circle(-0.10 * w, -0.35 * h, 0.09 * w), circle(1.10 * w, -0.35 * h, 0.09 * w)),
                "accent", order=1, shading="flat", stroke=("outline", 1.2),
            ),
        ],
    )


def alien_collar(sizes: Sizes) -> dict:
    tw, th = sizes["TORSO"]
    return _part(
        "collar",
        [
            layer(
                "TORSO", "TORSO",
                poly([(0.06 * tw, 0), (0.94 * tw, 0), (0.5 * tw, 0.42 * th)]),
                "secondary", order=2, shading="flat",
            ),
            layer(
                "TORSO", "TORSO",
                circle(0.5 * tw, 0.22 * th, 0.10 * tw),
                "accent", order=3, shading="flat",
            ),
            layer(
                "TORSO", "TORSO_OVER",
                poly([(-0.12 * tw, -0.06 * th), (1.12 * tw, -0.06 * th), (0.86 * tw, 0.16 * th), (0.14 * tw, 0.16 * th)]),
                "secondary", order=10, shading="flat", stroke=("outline", 1.2),
            ),
        ],
    )


def alien_spots(sizes: Sizes) -> dict:
    w, h = sizes["HEAD"]
    return _part(
        "spots",
        [
            layer(
                "HEAD", "HEAD",
                join(
                    circle(0.5 * w, 0.16 * h, 0.05 * w),
                    circle(0.38 * w, 0.20 * h, 0.035 * w),
                    circle(0.62 * w, 0.20 * h, 0.035 * w),
                ),
                "secondary", order=2, shading="flat",
            )
        ],
    )


# --- dragon -------------------------------------------------------------------------------------

def dragon_horns(sizes: Sizes) -> dict:
    w, h = sizes["HEAD"]
    horn_l = [(0.06 * w, 0.12 * h), (-0.18 * w, -0.44 * h), (0.28 * w, 0.02 * h)]
    frill_l = [(0.0 * w, 0.28 * h), (-0.24 * w, 0.22 * h), (-0.20 * w, 0.50 * h), (0.0 * w, 0.58 * h)]
    return _part(
        "horns",
        [
            layer(
                "HEAD", "HEAD_OVER",
                join(poly(horn_l), poly(_mirror_pts(horn_l, w))),
                "primary", shading="flat", stroke=("outline", 1.2),
            ),
            layer(
                "HEAD", "HEAD_OVER",
                poly([(0.44 * w, 0.02 * h), (0.50 * w, -0.22 * h), (0.56 * w, 0.02 * h)]),
                "accent", order=1, shading="flat",
            ),
            layer(
                "HEAD", "HEAD_OVER",
                join(poly(frill_l), poly(_mirror_pts(frill_l, w))),
                "secondary", order=2, shading="flat", stroke=("outline", 1.2),
            ),
        ],
    )


def dragon_wings(sizes: Sizes) -> dict:
    tw, th = sizes["TORSO"]
    wing_l = [
        (0.08 * tw, 0.14 * th),
        (-0.48 * tw, -0.22 * th),
        (-0.44 * tw, 0.42 * th),
        (-0.26 * tw, 0.34 * th),
        (-0.18 * tw, 0.56 * th),
        (0.08 * tw, 0.44 * th),
    ]
    inner_l = [
        (0.06 * tw, 0.18 * th),
        (-0.38 * tw, -0.06 * th),
        (-0.34 * tw, 0.32 * th),
        (0.06 * tw, 0.36 * th),
    ]
    return _part(
        "wings",
        [
            layer(
                "TORSO", "BACK",
                join(poly(wing_l), poly(_mirror_pts(wing_l, tw))),
                "secondary", shading="flat", stroke=("outline", 1.4), parallax=0.2,
            ),
            layer(
                "TORSO", "BACK",
                join(poly(inner_l), poly(_mirror_pts(inner_l, tw))),
                "accent", order=1, shading="flat", parallax=0.2,
            ),
        ],
    )


def dragon_snout(sizes: Sizes) -> dict:
    w, h = sizes["HEAD"]
    return _part(
        "snout",
        [
            layer(
                "HEAD", "HEAD",
                round_rect(0.22 * w, 0.56 * h, 0.56 * w, 0.22 * h, 0.08 * w),
                "tint", shade=-0.12, order=3, shading="flat",
            ),
            layer(
                "HEAD", "FACE",
                join(
                    poly([(0.30 * w, 0.72 * h), (0.36 * w, 0.72 * h), (0.33 * w, 0.82 * h)]),
                    poly([(0.64 * w, 0.72 * h), (0.70 * w, 0.72 * h), (0.67 * w, 0.82 * h)]),
                ),
                "primary", shading="flat",
            ),
        ],
    )


def dragon_belly(sizes: Sizes) -> dict:
    tw, th = sizes["TORSO"]
    return _part(
        "belly_scales",
        [
            layer(
                "TORSO", "TORSO",
                round_rect(0.24 * tw, 0.10 * th, 0.52 * tw, 0.76 * th, 0.14 * tw),
                "primary", order=2, shading="flat",
            ),
            layer(
                "TORSO", "TORSO",
                join(
                    rect(0.26 * tw, 0.28 * th, 0.48 * tw, 0.04 * th),
                    rect(0.26 * tw, 0.48 * th, 0.48 * tw, 0.04 * th),
                    rect(0.26 * tw, 0.68 * th, 0.48 * tw, 0.04 * th),
                ),
                "accent", order=3, shading="flat",
            ),
        ],
    )


def dragon_legs(sizes: Sizes) -> dict:
    lw, lh = sizes["LEG_L"]
    return _part(
        "pants",
        [
            layer(
                "LEG_L", "LEGS",
                round_rect(-0.06 * lw, 0, 1.12 * lw, 0.78 * lh, 0.20 * lw),
                "tint", shade=-0.10, order=1, shading="block", depth=4, mirror=True,
            )
        ],
    )


def dragon_tail(sizes: Sizes) -> dict:
    aw = sizes["ARM_L"][0]
    return _part(
        "tail",
        [
            layer(
                "TAIL", "TAIL",
                round_rect(0, 0, aw + 30, 14, 7),
                "tint", shade=-0.14, shading="flat",
            ),
            layer(
                "TAIL", "TAIL",
                poly([(aw + 24, -6), (aw + 38, 7), (aw + 24, 20), (aw + 28, 7)]),
                "primary", order=1, shading="flat",
            ),
        ],
    )


# --- sirenhead ----------------------------------------------------------------------------------

def sirenhead_sirens(sizes: Sizes) -> dict:
    w, h = sizes["HEAD"]
    # Central pole neck rising above the head box
    pole = round_rect(0.43 * w, -0.35 * h, 0.14 * w, 1.38 * h, 0.06 * w)
    # Two outward-pointing megaphone horns angled ~20 deg upward
    left_horn = poly([
        (0.44 * w, 0.06 * h),
        (-0.52 * w, -0.30 * h),
        (-0.44 * w, 0.44 * h),
        (0.44 * w, 0.36 * h),
    ])
    right_horn = poly([
        (0.56 * w, 0.22 * h),
        (1.50 * w, -0.10 * h),
        (1.44 * w, 0.64 * h),
        (0.56 * w, 0.54 * h),
    ])
    # Open mouth ellipses at the outer ends of both horns
    left_mouth = ellipse(-0.48 * w, 0.07 * h, 0.14 * w, 0.36 * h)
    right_mouth = ellipse(1.47 * w, 0.27 * h, 0.14 * w, 0.36 * h)
    # Rounded cartoon ivory teeth around each mouth rim (6 per horn)
    teeth = join(
        # Left horn teeth
        ellipse(-0.54 * w, -0.14 * h, 0.045 * w, 0.065 * h),
        ellipse(-0.42 * w, -0.16 * h, 0.045 * w, 0.065 * h),
        ellipse(-0.57 * w, 0.07 * h, 0.045 * w, 0.065 * h),
        ellipse(-0.39 * w, 0.07 * h, 0.045 * w, 0.065 * h),
        ellipse(-0.54 * w, 0.27 * h, 0.045 * w, 0.065 * h),
        ellipse(-0.42 * w, 0.28 * h, 0.045 * w, 0.065 * h),
        # Right horn teeth
        ellipse(1.41 * w, 0.05 * h, 0.045 * w, 0.065 * h),
        ellipse(1.53 * w, 0.06 * h, 0.045 * w, 0.065 * h),
        ellipse(1.38 * w, 0.27 * h, 0.045 * w, 0.065 * h),
        ellipse(1.56 * w, 0.27 * h, 0.045 * w, 0.065 * h),
        ellipse(1.41 * w, 0.48 * h, 0.045 * w, 0.065 * h),
        ellipse(1.53 * w, 0.47 * h, 0.045 * w, 0.065 * h),
    )
    # Subtle warm siren-light glow inside each horn
    glow = join(
        ellipse(-0.48 * w, 0.07 * h, 0.05 * w, 0.12 * h),
        ellipse(1.47 * w, 0.27 * h, 0.05 * w, 0.12 * h),
    )
    return _part(
        "head",
        [
            layer("HEAD", "HEAD", pole, "tint", shade=-0.08, order=1, shading="block", depth=3, stroke=("outline", 1.6)),
            layer("HEAD", "HEAD", join(left_horn, right_horn), "tint", order=2, shading="block", depth=3, stroke=("outline", 1.6)),
            layer("HEAD", "FACE", join(left_mouth, right_mouth), "secondary", order=1, shading="flat", stroke=("outline", 1.6)),
            layer("HEAD", "FACE", teeth, "primary", order=2, shading="flat"),
            layer("HEAD", "FACE", glow, "accent", order=3, shading="flat"),
        ],
    )


def sirenhead_ribs(sizes: Sizes) -> dict:
    tw, th = sizes["TORSO"]
    # 4 curved rib arcs per side in the upper 55% of the torso
    ribs_l = join(
        round_rect(0.06 * tw, 0.10 * th, 0.38 * tw, 0.075 * th, 0.035 * th),
        round_rect(0.08 * tw, 0.21 * th, 0.36 * tw, 0.075 * th, 0.035 * th),
        round_rect(0.11 * tw, 0.32 * th, 0.33 * tw, 0.070 * th, 0.035 * th),
        round_rect(0.15 * tw, 0.43 * th, 0.29 * tw, 0.065 * th, 0.030 * th),
    )
    ribs_r = join(
        round_rect(0.56 * tw, 0.10 * th, 0.38 * tw, 0.075 * th, 0.035 * th),
        round_rect(0.56 * tw, 0.21 * th, 0.36 * tw, 0.075 * th, 0.035 * th),
        round_rect(0.56 * tw, 0.32 * th, 0.33 * tw, 0.070 * th, 0.035 * th),
        round_rect(0.56 * tw, 0.43 * th, 0.29 * tw, 0.065 * th, 0.030 * th),
    )
    # Narrow waist pinch spine segments
    spine = join(
        round_rect(0.36 * tw, 0.51 * th, 0.28 * tw, 0.08 * th, 0.04 * th),
        round_rect(0.38 * tw, 0.61 * th, 0.24 * tw, 0.08 * th, 0.04 * th),
    )
    # Bow-tie shaped pelvis at the bottom
    pelvis = poly([
        (0.10 * tw, 0.72 * th),
        (0.42 * tw, 0.78 * th),
        (0.58 * tw, 0.78 * th),
        (0.90 * tw, 0.72 * th),
        (0.94 * tw, 0.94 * th),
        (0.56 * tw, 0.98 * th),
        (0.44 * tw, 0.98 * th),
        (0.06 * tw, 0.94 * th),
    ])
    return _part(
        "ribs",
        [
            layer("TORSO", "TORSO", join(ribs_l, ribs_r), "tint", shade=-0.15, order=2, shading="flat", stroke=("outline", 1.3)),
            layer("TORSO", "TORSO", spine, "tint", shade=-0.20, order=3, shading="flat", stroke=("outline", 1.2)),
            layer("TORSO", "TORSO", pelvis, "tint", shade=-0.10, order=4, shading="flat", stroke=("outline", 1.3)),
        ],
    )


def sirenhead_cable(sizes: Sizes) -> dict:
    tw, th = sizes["TORSO"]
    hw, hh = sizes["HEAD"]
    # Cable loop hanging from the pole down onto the chest
    chest_loop = f"M {0.26 * tw:.2f} {0.0:.2f} Q {0.50 * tw:.2f} {0.24 * th:.2f} {0.74 * tw:.2f} {0.0:.2f}"
    # Tangled, dangling cable end hanging from the left horn
    horn_cable = (
        f"M {-0.46 * hw:.2f} {0.14 * hh:.2f} "
        f"C {-0.76 * hw:.2f} {0.08 * hh:.2f} {-0.84 * hw:.2f} {0.42 * hh:.2f} {-0.64 * hw:.2f} {0.48 * hh:.2f} "
        f"C {-0.48 * hw:.2f} {0.52 * hh:.2f} {-0.72 * hw:.2f} {0.26 * hh:.2f} {-0.92 * hw:.2f} {0.20 * hh:.2f}"
    )
    return _part(
        "cable",
        [
            line_layer("TORSO", "TORSO_OVER", chest_loop, "secondary", width=2.4, order=1),
            layer("HEAD", "HEAD_OVER", horn_cable, "tint", shade=-0.20, order=2, shading="flat", stroke=("secondary", 2.4)),
        ],
    )


def sirenhead_legs(sizes: Sizes) -> dict:
    lw, lh = sizes["LEG_L"]
    return _part(
        "pants",
        [
            layer(
                "LEG_L", "LEGS",
                round_rect(0.14 * lw, 0, 0.72 * lw, 0.86 * lh, 0.24 * lw),
                "tint", shade=-0.06, order=1, shading="block", depth=3, mirror=True,
            ),
            layer(
                "LEG_L", "LEGS",
                ellipse(0.50 * lw, 0.50 * lh, 0.44 * lw, 0.055 * lh),
                "tint", shade=-0.14, order=2, shading="flat", mirror=True,
            ),
            layer(
                "LEG_L", "FOOTWEAR",
                round_rect(-0.14 * lw, 0.77 * lh, 1.28 * lw, 0.24 * lh, 0.18 * lw),
                "tint", shade=-0.10, order=2, shading="block", depth=3, mirror=True,
            ),
        ],
    )


def sirenhead_claws(sizes: Sizes) -> dict:
    hw, hh = sizes["HAND_L"]
    palm = round_rect(0.12 * hw, 0.12 * hh, 0.76 * hw, 0.42 * hh, 0.24 * hw)
    fingers = join(
        round_rect(0.06 * hw, 0.44 * hh, 0.18 * hw, 0.64 * hh, 0.09 * hw),
        round_rect(0.28 * hw, 0.46 * hh, 0.18 * hw, 0.68 * hh, 0.09 * hw),
        round_rect(0.52 * hw, 0.46 * hh, 0.18 * hw, 0.68 * hh, 0.09 * hw),
        round_rect(0.74 * hw, 0.44 * hh, 0.18 * hw, 0.62 * hh, 0.09 * hw),
    )
    return _part(
        "hands",
        [
            layer("HAND_L", "HAND", palm, "tint", order=0, shading="block", depth=3, mirror=True),
            layer("HAND_L", "HAND", fingers, "tint", shade=-0.10, order=1, shading="flat", mirror=True),
        ],
    )


# --- astronaut ----------------------------------------------------------------------------------

def astronaut_helmet(sizes: Sizes) -> dict:
    w, h = sizes["HEAD"]
    # Outer bubble rim (stroke-only ellipse so the face inside stays completely visible)
    bubble_rim = ellipse(0.5 * w, 0.48 * h, 0.64 * w, 0.62 * h)
    # Curved glass specular reflection highlight on the top-left of the bubble
    glint = f"M {0.06 * w:.2f} {0.16 * h:.2f} C {0.14 * w:.2f} {-0.02 * h:.2f} {0.32 * w:.2f} {-0.06 * h:.2f} {0.42 * w:.2f} {-0.02 * h:.2f}"
    # Helmet neck collar ring at the bottom of the head
    collar = round_rect(0.06 * w, 0.90 * h, 0.88 * w, 0.16 * h, 0.08 * h)
    # Side ear pods on the helmet
    ear_pods = join(
        round_rect(-0.18 * w, 0.34 * h, 0.14 * w, 0.28 * h, 0.06 * w),
        round_rect(1.04 * w, 0.34 * h, 0.14 * w, 0.28 * h, 0.06 * w),
    )
    # Small antenna on top with orange tip
    antenna_stem = line(0.5 * w, -0.14 * h, 0.5 * w, -0.34 * h)
    antenna_tip = circle(0.5 * w, -0.38 * h, 0.075 * w)
    return _part(
        "helmet",
        [
            layer("HEAD", "HEAD_OVER", ear_pods, "primary", order=0, shading="block", depth=3, stroke=("outline", 1.4)),
            layer("HEAD", "HEAD_OVER", collar, "secondary", order=1, shading="block", depth=3, stroke=("outline", 1.4)),
            line_layer("HEAD", "HEAD_OVER", bubble_rim, "accent", width=3.8, order=2),
            line_layer("HEAD", "HEAD_OVER", glint, "accent", width=3.0, order=3),
            line_layer("HEAD", "HEAD_OVER", antenna_stem, "secondary", width=2.4, order=4),
            layer("HEAD", "HEAD_OVER", antenna_tip, "primary", order=5, shading="flat", stroke=("outline", 1.2)),
        ],
    )


def astronaut_panel(sizes: Sizes) -> dict:
    tw, th = sizes["TORSO"]
    # Puffy white spacesuit overlay + orange shoulder & waist trim
    suit = round_rect(-0.04 * tw, 0, 1.08 * tw, th, 0.16 * tw)
    trim = join(
        round_rect(-0.04 * tw, 0.04 * th, 1.08 * tw, 0.10 * th, 0.04 * th),
        round_rect(-0.04 * tw, 0.82 * th, 1.08 * tw, 0.12 * th, 0.04 * th),
    )
    # Chest control panel with 3 buttons + star patch
    panel = round_rect(0.24 * tw, 0.22 * th, 0.52 * tw, 0.48 * th, 0.08 * tw)
    btn_1 = circle(0.35 * tw, 0.40 * th, 0.055 * tw)
    btn_2 = circle(0.50 * tw, 0.40 * th, 0.055 * tw)
    btn_3 = circle(0.65 * tw, 0.40 * th, 0.055 * tw)
    star_patch = star4(0.50 * tw, 0.58 * th, 0.08 * tw)
    return _part(
        "panel",
        [
            layer("TORSO", "TORSO_OVER", suit, "tint", order=0, shading="block", depth=4, stroke=("outline", 1.4)),
            layer("TORSO", "TORSO_OVER", trim, "primary", order=1, shading="flat", stroke=("outline", 1.1)),
            layer("TORSO", "TORSO_OVER", panel, "secondary", order=2, shading="flat", stroke=("outline", 1.2)),
            layer("TORSO", "TORSO_OVER", btn_1, "primary", order=3, shading="flat"),
            layer("TORSO", "TORSO_OVER", btn_2, "accent", order=4, shading="flat"),
            layer("TORSO", "TORSO_OVER", btn_3, "tint", order=5, shading="flat"),
            layer("TORSO", "TORSO_OVER", star_patch, "primary", order=6, shading="flat"),
        ],
    )


def astronaut_jetpack(sizes: Sizes) -> dict:
    tw, th = sizes["TORSO"]
    # Chunky twin-tank jetpack on BACK (parallax=0.2 like dragon_wings so back gear peeks past it)
    pack = round_rect(0.06 * tw, 0.04 * th, 0.88 * tw, 0.78 * th, 0.14 * tw)
    stripe = rect(0.06 * tw, 0.36 * th, 0.88 * tw, 0.14 * th)
    nozzles = join(
        round_rect(0.14 * tw, 0.78 * th, 0.22 * tw, 0.16 * th, 0.04 * tw),
        round_rect(0.64 * tw, 0.78 * th, 0.22 * tw, 0.16 * th, 0.04 * tw),
    )
    flames = join(
        poly([(0.16 * tw, 0.94 * th), (0.25 * tw, 1.24 * th), (0.34 * tw, 0.94 * th)]),
        poly([(0.66 * tw, 0.94 * th), (0.75 * tw, 1.24 * th), (0.84 * tw, 0.94 * th)]),
    )
    return _part(
        "jetpack",
        [
            layer("TORSO", "BACK", pack, "tint", shade=-0.08, order=0, shading="block", depth=5, stroke=("outline", 1.4), parallax=0.2),
            layer("TORSO", "BACK", stripe, "primary", order=1, shading="flat", parallax=0.2),
            layer("TORSO", "BACK", nozzles, "secondary", order=2, shading="flat", stroke=("outline", 1.2), parallax=0.2),
            layer("TORSO", "BACK", flames, "primary", order=3, shading="flat", parallax=0.2),
        ],
    )


def astronaut_boots(sizes: Sizes) -> dict:
    lw, lh = sizes["LEG_L"]
    boot = round_rect(-0.14 * lw, 0.56 * lh, 1.28 * lw, 0.46 * lh, 0.24 * lw)
    sole = round_rect(-0.16 * lw, 0.86 * lh, 1.32 * lw, 0.16 * lh, 0.08 * lh)
    cuff = round_rect(-0.10 * lw, 0.54 * lh, 1.20 * lw, 0.12 * lh, 0.06 * lh)
    return _part(
        "shoes",
        [
            layer("LEG_L", "FOOTWEAR", boot, "tint", order=0, shading="block", depth=4, stroke=("outline", 1.4), mirror=True),
            layer("LEG_L", "FOOTWEAR", sole, "secondary", order=1, shading="flat", mirror=True),
            layer("LEG_L", "FOOTWEAR", cuff, "primary", order=2, shading="flat", mirror=True),
        ],
    )


EXTRAS: Dict[str, Callable[[Sizes], dict]] = {
    "cat_ears": cat_ears,
    "cat_muzzle": cat_muzzle,
    "cat_stripes": cat_stripes,
    "cat_legs": cat_legs,
    "cat_tail": cat_tail,
    "dog_ears": dog_ears,
    "dog_snout": dog_snout,
    "dog_spot": dog_spot,
    "dog_legs": dog_legs,
    "dog_tail": dog_tail,
    "fox_ears": fox_ears,
    "fox_muzzle": fox_muzzle,
    "fox_bib": fox_bib,
    "fox_legs": fox_legs,
    "fox_tail": fox_tail,
    "knight_pauldrons": knight_pauldrons,
    "knight_breastplate": knight_breastplate,
    "knight_sideburns": knight_sideburns,
    "owl_tufts": owl_tufts,
    "owl_face": owl_face,
    "owl_chest": owl_chest,
    "owl_legs": owl_legs,
    "owl_talons": owl_talons,
    "owl_tail": owl_tail,
    "princess_hair": princess_hair,
    "princess_skirt": princess_skirt,
    "princess_face": princess_face,
    "princess_tiara": princess_tiara,
    "bear_ears": bear_ears,
    "bear_snout": bear_snout,
    "bear_belly": bear_belly,
    "bear_arms": bear_arms,
    "bear_legs": bear_legs,
    "bear_tail": bear_tail,
    "wizard_beard": wizard_beard,
    "wizard_brows": wizard_brows,
    "wizard_robe": wizard_robe,
    "robot_antenna": robot_antenna,
    "robot_visor": robot_visor,
    "robot_core": robot_core,
    "robot_arms": robot_arms,
    "robot_joints": robot_joints,
    "robot_claws": robot_claws,
    "robot_legs": robot_legs,
    "witch_hair": witch_hair,
    "witch_face": witch_face,
    "witch_stockings": witch_stockings,
    "witch_skirt": witch_skirt,
    "unicorn_horn_ears": unicorn_horn_ears,
    "unicorn_mane": unicorn_mane,
    "unicorn_muzzle": unicorn_muzzle,
    "unicorn_legs": unicorn_legs,
    "unicorn_tail": unicorn_tail,
    "unicorn_hooves": unicorn_hooves,
    "alien_antennae": alien_antennae,
    "alien_collar": alien_collar,
    "alien_spots": alien_spots,
    "dragon_horns": dragon_horns,
    "dragon_wings": dragon_wings,
    "dragon_snout": dragon_snout,
    "dragon_belly": dragon_belly,
    "dragon_legs": dragon_legs,
    "dragon_tail": dragon_tail,
    "sirenhead_sirens": sirenhead_sirens,
    "sirenhead_ribs": sirenhead_ribs,
    "sirenhead_cable": sirenhead_cable,
    "sirenhead_legs": sirenhead_legs,
    "sirenhead_claws": sirenhead_claws,
    "astronaut_helmet": astronaut_helmet,
    "astronaut_panel": astronaut_panel,
    "astronaut_jetpack": astronaut_jetpack,
    "astronaut_boots": astronaut_boots,
}
