#!/usr/bin/env python3
"""
Generates Lixo's Store Feature Graphics (24-bit RGB PNG, no alpha channel).

Supported output sizes:
- 1024 x 500 px   (Google Play Feature Graphic)
- 5244 x 2950 px  (16:9 high-res promotional artwork)
- 3840 x 1646 px  (21:9 ultrawide promotional artwork)

Outputs (Swedish primary + English localized):
- doc/store/feature-graphic.png              (1024 x 500, SV)
- doc/store/feature-graphic-en.png           (1024 x 500, EN)
- doc/store/feature-graphic-5244x2950.png    (5244 x 2950, SV)
- doc/store/feature-graphic-en-5244x2950.png (5244 x 2950, EN)
- doc/store/feature-graphic-3840x1646.png    (3840 x 1646, SV)
- doc/store/feature-graphic-en-3840x1646.png (3840 x 1646, EN)
- screenshots/play-store/feature_graphic.png
- screenshots/play-store/feature_graphic_en.png

Visual style matches Lixo's app icon (generate_app_icon.py) and Duolingo-inspired UI tokens (LixoTheme.kt):
- Sky-to-Royal Blue backdrop (#1CB0F6 -> #0958A8) with soft cyan glow rings and golden sparkles
- Lexend ExtraBold / Bold / Medium typography from composeResources/font/
- Tactile 3D pills & floating gameplay showcase cards with signature 4dp bottom lips
- High-res Lixo the Cat Adventurer in green wizard hat reading from the glowing storybook
"""

from __future__ import annotations

import argparse
import math
from dataclasses import dataclass
from pathlib import Path
from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = Path(__file__).resolve().parents[2]
FONT_DIR = ROOT / "composeApp" / "src" / "commonMain" / "composeResources" / "font"
DOC_STORE_DIR = ROOT / "doc" / "store"
PLAY_SCREENSHOTS_DIR = ROOT / "screenshots" / "play-store"


@dataclass(frozen=True)
class LocaleCopy:
    badge: str
    tagline: str
    subtitle: str
    pill_reading: str
    pill_math: str
    pill_english: str
    pill_geo: str
    chest_label: str


@dataclass(frozen=True)
class RenderSpec:
    name: str
    target_w: int
    target_h: int
    logical_w: float
    logical_h: float
    oversample: float
    left_x: float
    hero_dx: float
    content_dy: float
    card_spread_y: float = 0.0

    @property
    def render_w(self) -> int:
        return int(round(self.target_w * self.oversample))

    @property
    def render_h(self) -> int:
        return int(round(self.target_h * self.oversample))

    @property
    def ss(self) -> float:
        """Pixels per logical unit on the supersampled render canvas."""
        return self.render_w / self.logical_w


SPEC_PLAY_STORE = RenderSpec(
    name="1024x500",
    target_w=1024,
    target_h=500,
    logical_w=1024.0,
    logical_h=500.0,
    oversample=4.0,
    left_x=64.0,
    hero_dx=0.0,
    content_dy=0.0,
    card_spread_y=0.0,
)

# 16:9 (5244 x 2950): logical 1024 x 576.05 -> centered vertically with subtle extra card breathing room
SPEC_16_9 = RenderSpec(
    name="5244x2950",
    target_w=5244,
    target_h=2950,
    logical_w=1024.0,
    logical_h=1024.0 * 2950.0 / 5244.0,
    oversample=1.5,
    left_x=64.0,
    hero_dx=0.0,
    content_dy=(1024.0 * 2950.0 / 5244.0 - 500.0) / 2.0,
    card_spread_y=12.0,
)

# 21:9 (3840 x 1646): logical 1166.46 x 500 -> balanced widescreen margins and slightly wider center gap
SPEC_21_9 = RenderSpec(
    name="3840x1646",
    target_w=3840,
    target_h=1646,
    logical_w=500.0 * 3840.0 / 1646.0,
    logical_h=500.0,
    oversample=2.0,
    left_x=112.0,
    hero_dx=94.0,
    content_dy=0.0,
    card_spread_y=0.0,
)

ALL_SPECS = {
    SPEC_PLAY_STORE.name: SPEC_PLAY_STORE,
    SPEC_16_9.name: SPEC_16_9,
    SPEC_21_9.name: SPEC_21_9,
}


COPY_SV = LocaleCopy(
    badge="UTAN REKLAM  •  220 BANOR  •  6–12 ÅR",
    tagline="Läxor som ett äventyr!",
    subtitle="Läs högt i realtid, räkna och klä upp din avatar",
    pill_reading="Läsa högt",
    pill_math="Matte",
    pill_english="Engelska",
    pill_geo="Flaggor & karta",
    chest_label="KISTOR & PRYLAR",
)

COPY_EN = LocaleCopy(
    badge="AD-FREE  •  220 LEVELS  •  AGES 6–12",
    tagline="Homework as an adventure!",
    subtitle="Read Swedish aloud, solve math & dress up your avatar",
    pill_reading="Read aloud",
    pill_math="Math",
    pill_english="English",
    pill_geo="Flags & maps",
    chest_label="CHESTS & GEAR",
)


def hex_rgba(hex_str: str, alpha: int = 255) -> tuple[int, int, int, int]:
    h = hex_str.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), alpha)


def load_font(name: str, size_px: float, ss: float) -> ImageFont.FreeTypeFont:
    return ImageFont.truetype(str(FONT_DIR / name), int(round(size_px * ss)))


def star_polygon(
    cx: float,
    cy: float,
    r_outer: float,
    r_inner: float,
    points: int = 5,
    angle_offset_deg: float = -90.0,
) -> list[tuple[float, float]]:
    pts: list[tuple[float, float]] = []
    for i in range(points * 2):
        r = r_outer if i % 2 == 0 else r_inner
        angle = math.radians(angle_offset_deg + i * (180.0 / points))
        pts.append((cx + math.cos(angle) * r, cy + math.sin(angle) * r))
    return pts


def sparkle_polygon(cx: float, cy: float, r_outer: float, r_inner: float = 0.0) -> list[tuple[float, float]]:
    if r_inner <= 0.0:
        r_inner = r_outer * 0.25
    return star_polygon(cx, cy, r_outer, r_inner, points=4, angle_offset_deg=-90.0)


def draw_backdrop(spec: RenderSpec) -> Image.Image:
    """Renders the rich Sky-to-Royal Blue adventure gradient at 1x logical resolution, upscaled smoothly, plus vector glows."""
    lw = int(round(spec.logical_w))
    lh = int(round(spec.logical_h))
    ss = spec.ss

    base_1x = Image.new("RGBA", (lw, lh))
    px = base_1x.load()

    top_c = (32, 182, 250)     # Bright Lixo Sky #20B6FA
    mid_c = (17, 136, 218)     # #1188DA
    bot_c = (7, 76, 154)       # Deep Royal #074C9A
    hero_glow = (128, 230, 255)
    left_glow = (75, 198, 255)

    hero_gx = 762.0 + spec.hero_dx
    hero_gy = 265.0 + spec.content_dy
    left_gx = spec.left_x + 136.0
    left_gy = 155.0 + spec.content_dy

    for y in range(lh):
        ty = y / max(1, lh - 1)
        if ty < 0.52:
            u = ty / 0.52
            br = top_c[0] + (mid_c[0] - top_c[0]) * u
            bg = top_c[1] + (mid_c[1] - top_c[1]) * u
            bb = top_c[2] + (mid_c[2] - top_c[2]) * u
        else:
            u = (ty - 0.52) / 0.48
            br = mid_c[0] + (bot_c[0] - mid_c[0]) * u
            bg = mid_c[1] + (bot_c[1] - mid_c[1]) * u
            bb = mid_c[2] + (bot_c[2] - mid_c[2]) * u

        for x in range(lw):
            tx = x / max(1, lw - 1)
            r, gr, b = br * (1.0 - 0.06 * (1 - tx)), bg * (1.0 - 0.04 * (1 - tx)), bb

            d_hero = math.hypot((x - hero_gx) * 0.92, (y - hero_gy) * 1.08)
            if d_hero < 310:
                g = (1.0 - d_hero / 310.0) ** 2 * 0.36
                r = r * (1.0 - g) + hero_glow[0] * g
                gr = gr * (1.0 - g) + hero_glow[1] * g
                b = b * (1.0 - g) + hero_glow[2] * g

            d_left = math.hypot((x - left_gx) * 0.85, (y - left_gy) * 1.15)
            if d_left < 240:
                g2 = (1.0 - d_left / 240.0) ** 2 * 0.16
                r = r * (1.0 - g2) + left_glow[0] * g2
                gr = gr * (1.0 - g2) + left_glow[1] * g2
                b = b * (1.0 - g2) + left_glow[2] * g2

            px[x, y] = (int(min(255, max(0, r))), int(min(255, max(0, gr))), int(min(255, max(0, b))), 255)

    canvas = base_1x.resize((spec.render_w, spec.render_h), Image.Resampling.BICUBIC)

    # Vector atmospheric curves & concentric hero halo rings (matching AppIcon-1024)
    overlay = Image.new("RGBA", (spec.render_w, spec.render_h), (0, 0, 0, 0))
    odraw = ImageDraw.Draw(overlay, "RGBA")

    # Subtle rolling horizon silhouette anchored to bottom for depth
    wave1 = []
    wave2 = []
    step = 16
    w_ceil = int(math.ceil(spec.logical_w))
    for xi in range(0, w_ceil + step, step):
        y1 = (spec.logical_h - 48.0) + math.sin(xi * 0.0065 + 0.6) * 22 + math.cos(xi * 0.012) * 8
        y2 = (spec.logical_h - 28.0) + math.sin(xi * 0.008 - 0.9) * 16
        wave1.append((xi * ss, y1 * ss))
        wave2.append((xi * ss, y2 * ss))
    wave1.extend([(spec.render_w, spec.render_h), (0, spec.render_h)])
    wave2.extend([(spec.render_w, spec.render_h), (0, spec.render_h)])
    odraw.polygon(wave1, fill=(5, 52, 118, 72))
    odraw.polygon(wave2, fill=(4, 38, 92, 95))

    # Concentric translucent white halo circles behind Lixo
    hcx = (762.0 + spec.hero_dx) * ss
    hcy = (268.0 + spec.content_dy) * ss
    for radius, alpha in [(215 * ss, 14), (162 * ss, 20), (116 * ss, 24)]:
        odraw.ellipse([hcx - radius, hcy - radius, hcx + radius, hcy + radius], fill=(255, 255, 255, alpha))

    # Subtle soft sky clouds in background
    def draw_soft_cloud(cx: float, cy: float, scale: float, alpha: int) -> None:
        c = (255, 255, 255, alpha)
        blobs = [
            (-26, 4, 18),
            (-8, -8, 24),
            (18, -3, 20),
            (34, 6, 15),
        ]
        for bx, by, br in blobs:
            x0 = (cx + bx * scale) * ss
            y0 = (cy + by * scale) * ss
            rr = br * scale * ss
            odraw.ellipse([x0 - rr, y0 - rr, x0 + rr, y0 + rr], fill=c)
        odraw.rounded_rectangle(
            [(cx - 38 * scale) * ss, (cy + 2 * scale) * ss, (cx + 44 * scale) * ss, (cy + 21 * scale) * ss],
            radius=10 * scale * ss,
            fill=c,
        )

    mid_dx = (spec.left_x - 64.0 + spec.hero_dx) * 0.5
    draw_soft_cloud(452.0 + mid_dx, 74.0 + spec.content_dy * 0.7, 0.85, 16)
    draw_soft_cloud(960.0 + spec.hero_dx, 215.0 + spec.content_dy, 0.75, 14)
    draw_soft_cloud(535.0 + mid_dx, 250.0 + spec.content_dy, 0.68, 12)

    return Image.alpha_composite(canvas, overlay)


def render_lixo_mascot(box_px: int) -> Image.Image:
    """
    Renders Lixo the Cat Adventurer + Open Magical Storybook at `box_px x box_px`
    using the exact 108-unit vector geometry from generate_app_icon.py.
    """
    img = Image.new("RGBA", (box_px, box_px), (0, 0, 0, 0))
    s = box_px / 108.0

    def pts(coords: list[tuple[float, float]]) -> list[tuple[float, float]]:
        return [(x * s, y * s) for (x, y) in coords]

    def rect(x1: float, y1: float, x2: float, y2: float) -> list[float]:
        return [x1 * s, y1 * s, x2 * s, y2 * s]

    # Grounding drop shadow
    shadow_layer = Image.new("RGBA", (box_px, box_px), (0, 0, 0, 0))
    sdraw = ImageDraw.Draw(shadow_layer, "RGBA")
    sdraw.ellipse(rect(22, 76.0, 86, 87.5), fill=(3, 30, 70, 135))
    sdraw.rounded_rectangle(rect(34.5, 39, 74.5, 73), radius=6 * s, fill=(3, 30, 70, 85))
    shadow_layer = shadow_layer.filter(ImageFilter.GaussianBlur(radius=2.5 * s))
    img = Image.alpha_composite(img, shadow_layer)

    draw = ImageDraw.Draw(img, "RGBA")

    # 1. Royal Purple Adventurer Cape
    draw.polygon(pts([(37, 58), (71, 58), (77.5, 74), (30.5, 74)]), fill=hex_rgba("#8E44AD"))
    draw.polygon(pts([(39, 58), (69, 58), (74, 73), (34, 73)]), fill=hex_rgba("#9B59B6"))

    # 2. Blocky 3D Blue Adventurer Tunic
    draw.rounded_rectangle(rect(39, 59, 71, 73), radius=3.5 * s, fill=hex_rgba("#147EB5"))
    draw.rounded_rectangle(rect(37, 59, 68, 73), radius=3.5 * s, fill=hex_rgba("#1CB0F6"))
    draw.polygon(pts([(47.5, 59.5), (57.5, 59.5), (52.5, 65)]), fill=hex_rgba("#FFC800"))

    # 3. Pointed Cat Ears
    draw.polygon(pts([(33.5, 42), (37.5, 28.5), (46.5, 40)]), fill=hex_rgba("#C97800"))
    draw.polygon(pts([(32.5, 42), (36.5, 28.5), (45.5, 40)]), fill=hex_rgba("#F59E0B"))
    draw.polygon(pts([(34.8, 40.5), (37.2, 32.0), (42.8, 39.5)]), fill=hex_rgba("#FF7675"))

    draw.polygon(pts([(62.5, 40), (71.5, 28.5), (75.5, 42)]), fill=hex_rgba("#B86B00"))
    draw.polygon(pts([(61.5, 40), (70.5, 28.5), (74.5, 42)]), fill=hex_rgba("#F59E0B"))
    draw.polygon(pts([(64.2, 39.5), (69.8, 32.0), (72.2, 40.5)]), fill=hex_rgba("#FF7675"))

    # 4. Blocky 3D Cat Head
    draw.rounded_rectangle(rect(39, 39, 72.5, 64.2), radius=5.8 * s, fill=hex_rgba("#CC7A00"))
    draw.rounded_rectangle(rect(35.5, 41, 69.5, 65.0), radius=5.8 * s, fill=hex_rgba("#D98200"))
    draw.rounded_rectangle(rect(35.5, 39, 69.5, 63.2), radius=5.8 * s, fill=hex_rgba("#FFB01F"))
    draw.rounded_rectangle(rect(36.8, 40.0, 68.2, 61.6), radius=5.0 * s, fill=hex_rgba("#FFC442"))
    draw.rounded_rectangle(rect(38.0, 40.0, 67.0, 42.8), radius=1.8 * s, fill=hex_rgba("#FFE082"))

    # Forehead stripes
    draw.rounded_rectangle(rect(51.0, 40.2, 54.0, 45.4), radius=1.3 * s, fill=hex_rgba("#E08600"))
    draw.rounded_rectangle(rect(46.2, 40.6, 48.8, 44.4), radius=1.1 * s, fill=hex_rgba("#E08600"))
    draw.rounded_rectangle(rect(56.2, 40.6, 58.8, 44.4), radius=1.1 * s, fill=hex_rgba("#E08600"))

    # 5. Face details
    draw.ellipse(rect(38.2, 52.2, 43.4, 55.8), fill=hex_rgba("#FF7E6B"))
    draw.ellipse(rect(61.6, 52.2, 66.8, 55.8), fill=hex_rgba("#FF7E6B"))

    draw.ellipse(rect(42.2, 45.8, 47.6, 53.0), fill=hex_rgba("#1E272E"))
    draw.ellipse(rect(57.4, 45.8, 62.8, 53.0), fill=hex_rgba("#1E272E"))

    draw.ellipse(rect(43.2, 46.8, 45.6, 49.2), fill=hex_rgba("#FFFFFF"))
    draw.ellipse(rect(45.4, 50.4, 46.7, 51.7), fill=hex_rgba("#FFFFFF"))
    draw.ellipse(rect(58.4, 46.8, 60.8, 49.2), fill=hex_rgba("#FFFFFF"))
    draw.ellipse(rect(60.6, 50.4, 61.9, 51.7), fill=hex_rgba("#FFFFFF"))

    draw.polygon(pts([(50.6, 51.8), (54.4, 51.8), (52.5, 54.2)]), fill=hex_rgba("#1E272E"))
    draw.chord(rect(48.8, 52.5, 56.2, 58.6), start=0, end=180, fill=hex_rgba("#1E272E"))
    draw.chord(rect(50.1, 54.5, 54.9, 58.5), start=0, end=180, fill=hex_rgba("#FF7675"))
    draw.arc(rect(46.8, 51.4, 52.7, 56.8), start=15, end=165, fill=hex_rgba("#1E272E"), width=max(1, int(1.8 * s)))
    draw.arc(rect(52.3, 51.4, 58.2, 56.8), start=15, end=165, fill=hex_rgba("#1E272E"), width=max(1, int(1.8 * s)))

    draw.line(pts([(34.0, 51.2), (38.8, 52.3)]), fill=hex_rgba("#995200"), width=max(1, int(1.4 * s)))
    draw.line(pts([(34.0, 54.8), (38.8, 54.2)]), fill=hex_rgba("#995200"), width=max(1, int(1.4 * s)))
    draw.line(pts([(66.2, 52.3), (71.0, 51.2)]), fill=hex_rgba("#995200"), width=max(1, int(1.4 * s)))
    draw.line(pts([(66.2, 54.2), (71.0, 54.8)]), fill=hex_rgba("#995200"), width=max(1, int(1.4 * s)))

    # 6. Lixo Green Wizard Hat
    draw.polygon(pts([(37.5, 38.0), (54.2, 20.5), (59.2, 24.5), (69.0, 38.0)]), fill=hex_rgba("#46A302"))
    draw.polygon(pts([(37.5, 38.0), (54.2, 20.5), (65.5, 38.0)]), fill=hex_rgba("#58CC02"))
    draw.polygon(pts([(39.0, 38.0), (54.2, 20.5), (44.8, 38.0)]), fill=hex_rgba("#76DF20"))

    draw.polygon(pts([(37.0, 34.2), (68.5, 34.2), (69.5, 38.2), (36.0, 38.2)]), fill=hex_rgba("#E5B400"))
    draw.polygon(pts([(37.0, 34.2), (65.8, 34.2), (66.8, 38.2), (36.0, 38.2)]), fill=hex_rgba("#FFC800"))

    draw.rounded_rectangle(rect(30.5, 37.6, 77.5, 42.0), radius=2.6 * s, fill=hex_rgba("#3B8C00"))
    draw.rounded_rectangle(rect(29.5, 36.4, 75.8, 40.7), radius=2.6 * s, fill=hex_rgba("#58CC02"))
    draw.rounded_rectangle(rect(31.5, 36.8, 73.8, 38.2), radius=1.2 * s, fill=hex_rgba("#89E219"))

    draw.polygon(pts(star_polygon(53.4, 30.6, 5.6, 2.4)), fill=hex_rgba("#D99B00"))
    draw.polygon(pts(star_polygon(52.8, 30.0, 5.6, 2.4)), fill=hex_rgba("#FFC800"))
    draw.polygon(pts(star_polygon(52.5, 29.7, 3.2, 1.4)), fill=hex_rgba("#FFF7D6"))

    # 7. Open Magical Storybook
    draw.polygon(pts([(28.0, 71.0), (54.0, 75.4), (80.0, 71.0), (80.0, 78.6), (54.0, 83.0), (28.0, 78.6)]), fill=hex_rgba("#3B8C00"))
    draw.polygon(pts([(28.0, 69.4), (54.0, 73.8), (80.0, 69.4), (80.0, 76.8), (54.0, 81.2), (28.0, 76.8)]), fill=hex_rgba("#58CC02"))
    draw.polygon(pts([(28.0, 69.4), (33.0, 70.3), (33.0, 77.7), (28.0, 76.8)]), fill=hex_rgba("#FFC800"))
    draw.polygon(pts([(75.0, 70.3), (80.0, 69.4), (80.0, 76.8), (75.0, 77.7)]), fill=hex_rgba("#FFC800"))

    draw.polygon(pts([(30.0, 67.4), (54.0, 72.3), (78.0, 67.4), (78.0, 74.8), (54.0, 79.6), (30.0, 74.8)]), fill=hex_rgba("#D6EAF8"))
    draw.polygon(pts([(30.0, 65.5), (54.0, 70.4), (54.0, 78.0), (30.0, 73.3)]), fill=hex_rgba("#FFFFFF"))
    draw.polygon(pts([(54.0, 70.4), (78.0, 65.5), (78.0, 73.3), (54.0, 78.0)]), fill=hex_rgba("#F2F9FD"))
    draw.line(pts([(54.0, 70.2), (54.0, 78.2)]), fill=hex_rgba("#A9CCE3"), width=max(1, int(1.5 * s)))

    draw.line(pts([(33.8, 68.5), (42.5, 70.3)]), fill=hex_rgba("#58CC02"), width=max(1, int(2.1 * s)))
    draw.line(pts([(44.4, 70.7), (50.2, 71.8)]), fill=hex_rgba("#FFC800"), width=max(1, int(2.1 * s)))
    draw.line(pts([(33.8, 71.5), (48.5, 74.4)]), fill=hex_rgba("#84D8FF"), width=max(1, int(1.7 * s)))
    draw.line(pts([(57.8, 71.8), (65.6, 70.3)]), fill=hex_rgba("#58CC02"), width=max(1, int(2.1 * s)))
    draw.line(pts([(67.6, 69.9), (74.2, 68.5)]), fill=hex_rgba("#84D8FF"), width=max(1, int(1.7 * s)))
    draw.line(pts([(57.8, 74.4), (73.5, 71.3)]), fill=hex_rgba("#84D8FF"), width=max(1, int(1.7 * s)))

    draw.polygon(pts([(52.0, 77.2), (56.0, 77.2), (56.4, 84.8), (54.0, 82.8), (51.6, 84.8)]), fill=hex_rgba("#FF9600"))
    draw.polygon(pts([(52.0, 77.2), (55.0, 77.2), (55.3, 83.8), (54.0, 82.8), (51.6, 84.8)]), fill=hex_rgba("#FFC800"))

    draw.rounded_rectangle(rect(34.2, 63.4, 41.8, 68.6), radius=2.5 * s, fill=hex_rgba("#D98200"))
    draw.rounded_rectangle(rect(34.2, 62.8, 41.2, 67.8), radius=2.5 * s, fill=hex_rgba("#FFB01F"))
    draw.rounded_rectangle(rect(66.2, 63.4, 73.8, 68.6), radius=2.5 * s, fill=hex_rgba("#D98200"))
    draw.rounded_rectangle(rect(66.2, 62.8, 73.2, 67.8), radius=2.5 * s, fill=hex_rgba("#FFB01F"))

    return img


def paste_rotated_card(
    canvas: Image.Image,
    card: Image.Image,
    center_xy: tuple[float, float],
    angle_deg: float,
    ss: float,
    shadow_offset: tuple[float, float] = (0.0, 7.0),
) -> None:
    """Rotates an RGBA card around its center, adds a soft ambient drop shadow, and composites onto canvas."""
    rotated = card.rotate(angle_deg, resample=Image.Resampling.BICUBIC, expand=True)

    alpha = rotated.getchannel("A")
    shadow = Image.new("RGBA", rotated.size, (3, 28, 68, 0))
    shadow_alpha = alpha.point(lambda p: int(p * 0.36))
    shadow.putalpha(shadow_alpha)
    pad = int(round(14 * ss))
    shadow_padded = Image.new("RGBA", (rotated.width + 2 * pad, rotated.height + 2 * pad), (0, 0, 0, 0))
    shadow_padded.paste(shadow, (pad, pad))
    shadow_blurred = shadow_padded.filter(ImageFilter.GaussianBlur(radius=6.5 * ss))

    cx = int(round(center_xy[0] * ss))
    cy = int(round(center_xy[1] * ss))

    sx = cx - shadow_blurred.width // 2 + int(round(shadow_offset[0] * ss))
    sy = cy - shadow_blurred.height // 2 + int(round(shadow_offset[1] * ss))
    canvas.alpha_composite(shadow_blurred, (sx, sy))

    rx = cx - rotated.width // 2
    ry = cy - rotated.height // 2
    canvas.alpha_composite(rotated, (rx, ry))


def make_reading_card(ss: float) -> Image.Image:
    """
    Creates the floating Live Reading Word-Highlight card showing:
    [Lixo] [läser] [sagor] with realtime green & active blue highlighting + soundwave icon.
    """
    w, h = int(round(236 * ss)), int(round(66 * ss))
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(img, "RGBA")

    pad = 3 * ss
    r = 16 * ss
    lip = 4.5 * ss

    d.rounded_rectangle([pad, pad + lip, w - pad, h - pad], radius=r, fill=hex_rgba("#C8DCEB"))
    d.rounded_rectangle(
        [pad, pad, w - pad, h - pad - lip],
        radius=r,
        fill=hex_rgba("#FFFFFF"),
        outline=hex_rgba("#E1EEF7"),
        width=max(1, int(round(1.5 * ss))),
    )

    font = load_font("lexend_bold.ttf", 15.5, ss)
    words = [
        ("Lixo", "#D7FFB8", "#3B8C00", None),
        ("läser", "#D7FFB8", "#3B8C00", None),
        ("sagor", "#DDF4FF", "#0B72B5", "#1CB0F6"),
    ]

    x = 13 * ss
    cy = (h - lip) / 2
    pill_h = 33 * ss
    y0 = cy - pill_h / 2
    y1 = cy + pill_h / 2

    for text, bg_hex, fg_hex, border_hex in words:
        bbox = d.textbbox((0, 0), text, font=font)
        tw = bbox[2] - bbox[0]
        th = bbox[3] - bbox[1]
        pw = tw + 18 * ss
        if border_hex:
            d.rounded_rectangle(
                [x, y0, x + pw, y1],
                radius=9 * ss,
                fill=hex_rgba(bg_hex),
                outline=hex_rgba(border_hex),
                width=max(1, int(round(2.2 * ss))),
            )
        else:
            d.rounded_rectangle([x, y0, x + pw, y1], radius=9 * ss, fill=hex_rgba(bg_hex))

        tx = x + (pw - tw) / 2 - bbox[0]
        ty = cy - th / 2 - bbox[1] - 0.5 * ss
        d.text((tx, ty), text, font=font, fill=hex_rgba(fg_hex))
        x += pw + 6 * ss

    bar_x = x + 4 * ss
    bar_heights = [10, 19, 14]
    for bh in bar_heights:
        by0 = cy - (bh * ss) / 2
        by1 = cy + (bh * ss) / 2
        d.rounded_rectangle([bar_x, by0, bar_x + 3.4 * ss, by1], radius=1.7 * ss, fill=hex_rgba("#1CB0F6"))
        bar_x += 5.6 * ss

    return img


def make_math_stars_card(ss: float) -> Image.Image:
    """Creates a floating 3-star + math equation card: ★ ★ ★ and '8 + 7 = [15]'."""
    w, h = int(round(148 * ss)), int(round(82 * ss))
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(img, "RGBA")

    pad = 3 * ss
    r = 16 * ss
    lip = 4.5 * ss

    d.rounded_rectangle([pad, pad + lip, w - pad, h - pad], radius=r, fill=hex_rgba("#C8DCEB"))
    d.rounded_rectangle(
        [pad, pad, w - pad, h - pad - lip],
        radius=r,
        fill=hex_rgba("#FFFFFF"),
        outline=hex_rgba("#E1EEF7"),
        width=max(1, int(round(1.5 * ss))),
    )

    star_positions = [(44, 23, 9.5), (74, 20, 11.2), (104, 23, 9.5)]
    for scx, scy, sr in star_positions:
        pts_sh = [(px * ss, (py + 1.4) * ss) for px, py in star_polygon(scx, scy, sr, sr * 0.44)]
        pts_fg = [(px * ss, py * ss) for px, py in star_polygon(scx, scy, sr, sr * 0.44)]
        d.polygon(pts_sh, fill=hex_rgba("#E5A800"))
        d.polygon(pts_fg, fill=hex_rgba("#FFC800"))

    font = load_font("lexend_extrabold.ttf", 17.0, ss)
    lhs = "8 + 7 ="
    lb = d.textbbox((0, 0), lhs, font=font)
    lw = lb[2] - lb[0]
    lh = lb[3] - lb[1]

    ans = "15"
    ab = d.textbbox((0, 0), ans, font=font)
    aw = ab[2] - ab[0]
    ah = ab[3] - ab[1]
    pill_w = aw + 16 * ss
    pill_h = 26 * ss

    total_w = lw + 7 * ss + pill_w
    start_x = (w - total_w) / 2
    row_cy = 53 * ss

    d.text((start_x - lb[0], row_cy - lh / 2 - lb[1]), lhs, font=font, fill=hex_rgba("#2B2B2B"))

    px0 = start_x + lw + 7 * ss
    py0 = row_cy - pill_h / 2
    d.rounded_rectangle([px0, py0 + 2 * ss, px0 + pill_w, py0 + pill_h + 2 * ss], radius=7 * ss, fill=hex_rgba("#46A302"))
    d.rounded_rectangle([px0, py0, px0 + pill_w, py0 + pill_h], radius=7 * ss, fill=hex_rgba("#58CC02"))
    d.text((px0 + (pill_w - aw) / 2 - ab[0], row_cy - ah / 2 - ab[1] - 0.5 * ss), ans, font=font, fill=hex_rgba("#FFFFFF"))

    return img


def make_flag_card(ss: float) -> Image.Image:
    """Creates a tactile 3D Geography card featuring the crisp Swedish flag + green checkmark badge."""
    w, h = int(round(108 * ss)), int(round(82 * ss))
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(img, "RGBA")

    pad = 4 * ss
    r = 15 * ss
    lip = 4.5 * ss

    d.rounded_rectangle([pad, pad + lip, w - pad, h - pad - 2 * ss], radius=r, fill=hex_rgba("#C8DCEB"))
    d.rounded_rectangle(
        [pad, pad, w - pad, h - pad - 2 * ss - lip],
        radius=r,
        fill=hex_rgba("#FFFFFF"),
        outline=hex_rgba("#E1EEF7"),
        width=max(1, int(round(1.5 * ss))),
    )

    fx0, fy0 = 13 * ss, 13 * ss
    fx1, fy1 = w - 13 * ss, h - 15 * ss - lip
    fw = int(round(fx1 - fx0))
    fh = int(round(fy1 - fy0))

    flag_img = Image.new("RGBA", (fw, fh), hex_rgba("#006AA7"))
    fd = ImageDraw.Draw(flag_img, "RGBA")
    cross_x = int(fw * 0.34)
    cross_w = int(fw * 0.14)
    cross_y = int(fh * 0.41)
    cross_h = int(fh * 0.18)
    fd.rectangle([cross_x, 0, cross_x + cross_w, fh], fill=hex_rgba("#FECC02"))
    fd.rectangle([0, cross_y, fw, cross_y + cross_h], fill=hex_rgba("#FECC02"))

    mask = Image.new("L", (fw, fh), 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, fw - 1, fh - 1], radius=int(round(8 * ss)), fill=255)
    img.paste(flag_img, (int(round(fx0)), int(round(fy0))), mask)

    ccx, ccy, cr = w - 16 * ss, 16 * ss, 12 * ss
    d.ellipse([ccx - cr, ccy - cr + 2 * ss, ccx + cr, ccy + cr + 2 * ss], fill=hex_rgba("#3B8C00"))
    d.ellipse([ccx - cr, ccy - cr, ccx + cr, ccy + cr], fill=hex_rgba("#58CC02"), outline=hex_rgba("#FFFFFF"), width=max(1, int(round(2 * ss))))
    d.line(
        [(ccx - 5 * ss, ccy + 0.5 * ss), (ccx - 1.2 * ss, ccy + 4.2 * ss), (ccx + 5.5 * ss, ccy - 3.8 * ss)],
        fill=hex_rgba("#FFFFFF"),
        width=max(1, int(round(2.8 * ss))),
        joint="curve",
    )

    return img


def make_treasure_card(chest_label: str, ss: float) -> Image.Image:
    """Creates a tactile 3D Avatar/Rewards showcase card with a glowing Epic/Legendary treasure chest."""
    w, h = int(round(138 * ss)), int(round(94 * ss))
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(img, "RGBA")

    pad = 3 * ss
    r = 16 * ss
    lip = 4.5 * ss

    d.rounded_rectangle([pad, pad + lip, w - pad, h - pad], radius=r, fill=hex_rgba("#C8DCEB"))
    d.rounded_rectangle(
        [pad, pad, w - pad, h - pad - lip],
        radius=r,
        fill=hex_rgba("#FFFFFF"),
        outline=hex_rgba("#E1EEF7"),
        width=max(1, int(round(1.5 * ss))),
    )

    cx = w / 2
    d.ellipse([cx - 32 * ss, 10 * ss, cx + 32 * ss, 62 * ss], fill=hex_rgba("#F6E8FF"))

    bx0, bx1 = cx - 23 * ss, cx + 23 * ss
    d.rounded_rectangle([bx0, 32 * ss, bx1, 56 * ss], radius=5 * ss, fill=hex_rgba("#7D3C98"))
    d.rounded_rectangle([bx0, 30 * ss, bx1, 53 * ss], radius=5 * ss, fill=hex_rgba("#9B59B6"))
    d.rounded_rectangle([bx0 - 2 * ss, 18 * ss, bx1 + 2 * ss, 34 * ss], radius=6 * ss, fill=hex_rgba("#AF69EE"))
    d.rounded_rectangle([bx0 + 2 * ss, 20 * ss, bx1 - 2 * ss, 25 * ss], radius=2.5 * ss, fill=hex_rgba("#D6A4FF"))
    d.rectangle([bx0 + 5 * ss, 18 * ss, bx0 + 10 * ss, 53 * ss], fill=hex_rgba("#FFC800"))
    d.rectangle([bx1 - 10 * ss, 18 * ss, bx1 - 5 * ss, 53 * ss], fill=hex_rgba("#FFC800"))
    d.line([(bx0 - 2 * ss, 33 * ss), (bx1 + 2 * ss, 33 * ss)], fill=hex_rgba("#5B2C6F"), width=max(1, int(round(2.2 * ss))))
    d.rounded_rectangle([cx - 6.5 * ss, 28 * ss, cx + 6.5 * ss, 40 * ss], radius=3 * ss, fill=hex_rgba("#E5A800"))
    d.rounded_rectangle([cx - 6.5 * ss, 27 * ss, cx + 6.5 * ss, 38 * ss], radius=3 * ss, fill=hex_rgba("#FFC800"))
    d.ellipse([cx - 2 * ss, 31 * ss, cx + 2 * ss, 35 * ss], fill=hex_rgba("#7D5A00"))

    font = load_font("lexend_extrabold.ttf", 10.2, ss)
    tb = d.textbbox((0, 0), chest_label, font=font)
    tw = tb[2] - tb[0]
    th = tb[3] - tb[1]
    pw = tw + 14 * ss
    ph = 18 * ss
    py0 = 62 * ss
    d.rounded_rectangle([cx - pw / 2, py0, cx + pw / 2, py0 + ph], radius=6 * ss, fill=hex_rgba("#FFF4CC"))
    d.text((cx - tw / 2 - tb[0], py0 + (ph - th) / 2 - tb[1] - 0.5 * ss), chest_label, font=font, fill=hex_rgba("#B87D00"))

    return img


def draw_subject_pill(
    canvas: Image.Image,
    x: float,
    y: float,
    text: str,
    face_hex: str,
    lip_hex: str,
    text_hex: str,
    icon_kind: str,
    ss: float,
) -> float:
    """
    Draws a Lixo-style 3D tactile subject pill at (x, y) in logical coordinates
    using a tight local patch for the blurred drop shadow, returning right_x.
    """
    probe = ImageDraw.Draw(canvas)
    font = load_font("lexend_bold.ttf", 17.0, ss)
    tb = probe.textbbox((0, 0), text, font=font)
    tw = tb[2] - tb[0]
    th = tb[3] - tb[1]

    h = 42.0
    lip = 4.5
    icon_slot = 26.0
    pad_l = 14.0
    pad_r = 17.0
    w = pad_l + icon_slot + tw / ss + pad_r

    # Local padded canvas for fast shadow blur
    blur_pad = int(math.ceil(16.0 * ss))
    pw = int(math.ceil(w * ss)) + 2 * blur_pad
    ph = int(math.ceil((h + lip + 4.0) * ss)) + 2 * blur_pad

    px0, py0 = float(blur_pad), float(blur_pad)
    px1, py1 = px0 + w * ss, py0 + h * ss
    r = 13.5 * ss

    sh_patch = Image.new("RGBA", (pw, ph), (0, 0, 0, 0))
    sh_draw = ImageDraw.Draw(sh_patch, "RGBA")
    sh_draw.rounded_rectangle([px0, py0 + (lip + 3.0) * ss, px1, py1 + (lip + 3.0) * ss], radius=r, fill=(3, 30, 74, 95))
    sh_patch = sh_patch.filter(ImageFilter.GaussianBlur(radius=4.0 * ss))

    pill_patch = Image.new("RGBA", (pw, ph), (0, 0, 0, 0))
    draw = ImageDraw.Draw(pill_patch, "RGBA")

    draw.rounded_rectangle([px0, py0 + lip * ss, px1, py1 + lip * ss], radius=r, fill=hex_rgba(lip_hex))
    draw.rounded_rectangle([px0, py0, px1, py1], radius=r, fill=hex_rgba(face_hex))

    icx = px0 + (pad_l + 9.0) * ss
    icy = py0 + (h / 2.0) * ss
    ic = hex_rgba(text_hex)

    if icon_kind == "book":
        draw.polygon(
            [(icx - 8 * ss, icy - 5.5 * ss), (icx - 1.2 * ss, icy - 3.5 * ss), (icx - 1.2 * ss, icy + 6.5 * ss), (icx - 8 * ss, icy + 4.5 * ss)],
            fill=ic,
        )
        draw.polygon(
            [(icx + 8 * ss, icy - 5.5 * ss), (icx + 1.2 * ss, icy - 3.5 * ss), (icx + 1.2 * ss, icy + 6.5 * ss), (icx + 8 * ss, icy + 4.5 * ss)],
            fill=ic,
        )
    elif icon_kind == "math":
        draw.rounded_rectangle([icx - 7.5 * ss, icy - 7.5 * ss, icx + 7.5 * ss, icy + 7.5 * ss], radius=3.5 * ss, outline=ic, width=max(1, int(round(2.2 * ss))))
        draw.line([(icx - 3.8 * ss, icy), (icx + 3.8 * ss, icy)], fill=ic, width=max(1, int(round(2.3 * ss))))
        draw.line([(icx, icy - 3.8 * ss), (icx, icy + 3.8 * ss)], fill=ic, width=max(1, int(round(2.3 * ss))))
    elif icon_kind == "star_chat":
        pts = [(px * ss, py * ss) for px, py in star_polygon(icx / ss, icy / ss, 8.2, 3.6)]
        draw.polygon(pts, fill=ic)
    elif icon_kind == "globe":
        gr = 7.8 * ss
        draw.ellipse([icx - gr, icy - gr, icx + gr, icy + gr], outline=ic, width=max(1, int(round(2.2 * ss))))
        draw.ellipse([icx - gr * 0.48, icy - gr, icx + gr * 0.48, icy + gr], outline=ic, width=max(1, int(round(1.8 * ss))))
        draw.line([(icx - gr, icy), (icx + gr, icy)], fill=ic, width=max(1, int(round(1.8 * ss))))

    tx = px0 + (pad_l + icon_slot) * ss - tb[0]
    ty = icy - th / 2 - tb[1] - 0.5 * ss
    draw.text((tx, ty), text, font=font, fill=ic)

    combined = Image.alpha_composite(sh_patch, pill_patch)
    dest_x = int(round(x * ss)) - blur_pad
    dest_y = int(round(y * ss)) - blur_pad
    canvas.alpha_composite(combined, (dest_x, dest_y))
    return x + w


def render_feature_graphic(copy: LocaleCopy, spec: RenderSpec = SPEC_PLAY_STORE) -> Image.Image:
    ss = spec.ss
    left_x = spec.left_x
    dy = spec.content_dy
    hdx = spec.hero_dx
    cvy = spec.card_spread_y

    canvas = draw_backdrop(spec)

    # 1. Top Eyebrow Trust Pill: ★ UTAN REKLAM • 220 BANOR • 6–12 ÅR
    badge_layer = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
    bdraw = ImageDraw.Draw(badge_layer, "RGBA")
    badge_font = load_font("lexend_bold.ttf", 12.2, ss)
    bb = bdraw.textbbox((0, 0), copy.badge, font=badge_font)
    bw = bb[2] - bb[0]
    bh = bb[3] - bb[1]
    pill_w = 30 * ss + bw + 16 * ss
    pill_h = 30 * ss
    bx0, by0 = left_x * ss, (60.0 + dy) * ss
    bdraw.rounded_rectangle(
        [bx0, by0, bx0 + pill_w, by0 + pill_h],
        radius=15 * ss,
        fill=(6, 62, 130, 155),
        outline=(135, 220, 255, 135),
        width=max(1, int(round(1.5 * ss))),
    )
    star_pts = [(px * ss, py * ss) for px, py in star_polygon(left_x + 16.5, 60.0 + dy + 15.0, 6.6, 2.9)]
    bdraw.polygon(star_pts, fill=hex_rgba("#FFD426"))
    bdraw.text(
        (bx0 + 28.5 * ss - bb[0], by0 + (pill_h - bh) / 2 - bb[1] - 0.5 * ss),
        copy.badge,
        font=badge_font,
        fill=hex_rgba("#FFFFFF"),
    )
    canvas = Image.alpha_composite(canvas, badge_layer)

    # 2. Bold Hero Wordmark: "Lixo" (local shadow patch for speed)
    probe = ImageDraw.Draw(canvas)
    logo_font = load_font("lexend_extrabold.ttf", 106.0, ss)
    logo_text = "Lixo"
    lb = probe.textbbox((0, 0), logo_text, font=logo_font)
    lw_px = lb[2] - lb[0]
    lh_px = lb[3] - lb[1]
    lx = left_x * ss - lb[0]
    ly = (98.0 + dy) * ss - lb[1]

    sh_pad = int(math.ceil(20 * ss))
    sh_w = lw_px + 2 * sh_pad
    sh_h = lh_px + int(math.ceil(12 * ss)) + 2 * sh_pad
    sh_patch = Image.new("RGBA", (sh_w, sh_h), (0, 0, 0, 0))
    sdraw = ImageDraw.Draw(sh_patch, "RGBA")
    sdraw.text((sh_pad - lb[0], sh_pad - lb[1] + 8 * ss), logo_text, font=logo_font, fill=(3, 30, 72, 135))
    sh_patch = sh_patch.filter(ImageFilter.GaussianBlur(radius=4.5 * ss))
    canvas.alpha_composite(sh_patch, (int(round(left_x * ss)) - sh_pad, int(round((98.0 + dy) * ss)) - sh_pad))

    text_layer = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
    tdraw = ImageDraw.Draw(text_layer, "RGBA")
    tdraw.text((lx, ly + 5 * ss), logo_text, font=logo_font, fill=hex_rgba("#063D82"))
    tdraw.text((lx, ly), logo_text, font=logo_font, fill=hex_rgba("#FFFFFF"))

    # Gleaming golden sparkle accent next to "Lixo"
    logo_right = left_x + lw_px / ss
    sp_cx, sp_cy = logo_right + 20.0, 122.0 + dy
    tdraw.polygon([(px * ss, (py + 2.0) * ss) for px, py in sparkle_polygon(sp_cx, sp_cy, 13.5)], fill=hex_rgba("#D99B00"))
    tdraw.polygon([(px * ss, py * ss) for px, py in sparkle_polygon(sp_cx, sp_cy, 13.5)], fill=hex_rgba("#FFD426"))
    tdraw.polygon([(px * ss, py * ss) for px, py in sparkle_polygon(sp_cx, sp_cy, 6.2)], fill=hex_rgba("#FFF9DB"))

    # 3. Tagline & Subtitle
    tag_font = load_font("lexend_extrabold.ttf", 31.5, ss)
    tb = tdraw.textbbox((0, 0), copy.tagline, font=tag_font)
    tx = left_x * ss - tb[0]
    ty = (224.0 + dy) * ss - tb[1]
    tdraw.text((tx, ty + 2.8 * ss), copy.tagline, font=tag_font, fill=(5, 44, 98, 195))
    tdraw.text((tx, ty), copy.tagline, font=tag_font, fill=hex_rgba("#FFD93B"))

    sub_font = load_font("lexend_medium.ttf", 17.5, ss)
    sb = tdraw.textbbox((0, 0), copy.subtitle, font=sub_font)
    sx = left_x * ss - sb[0]
    sy = (271.0 + dy) * ss - sb[1]
    tdraw.text((sx, sy + 1.8 * ss), copy.subtitle, font=sub_font, fill=(5, 44, 98, 155))
    tdraw.text((sx, sy), copy.subtitle, font=sub_font, fill=hex_rgba("#EAF7FF"))
    canvas = Image.alpha_composite(canvas, text_layer)

    # 4. 2x2 Tactile 3D Subject Pills (Lixo Green, Orange, Purple, Gold)
    gap = 12.0
    r1_end = draw_subject_pill(canvas, left_x, 324.0 + dy, copy.pill_reading, "#58CC02", "#3B8C00", "#FFFFFF", "book", ss)
    draw_subject_pill(canvas, r1_end + gap, 324.0 + dy, copy.pill_math, "#FF9600", "#CC7800", "#FFFFFF", "math", ss)

    r2_end = draw_subject_pill(canvas, left_x, 384.0 + dy, copy.pill_english, "#A55EEA", "#7D3C98", "#FFFFFF", "star_chat", ss)
    draw_subject_pill(canvas, r2_end + gap, 384.0 + dy, copy.pill_geo, "#FFC800", "#D99B00", "#1E272E", "globe", ss)

    # 5. Right-Side Hero Scene: Lixo Mascot + Orbiting Showcase Cards
    mascot_box = int(round(530 * ss))
    mascot = render_lixo_mascot(mascot_box)
    mx = int(round((758.0 + hdx) * ss - mascot_box / 2))
    my = int(round((268.0 + dy) * ss - mascot_box / 2))
    canvas.alpha_composite(mascot, (mx, my))

    # Orbiting floating gameplay cards with clean breathing room around Lixo & storybook
    reading_card = make_reading_card(ss)
    paste_rotated_card(canvas, reading_card, center_xy=(610.0 + hdx, 76.0 + dy - cvy), angle_deg=-3.0, ss=ss)

    math_card = make_math_stars_card(ss)
    paste_rotated_card(canvas, math_card, center_xy=(906.0 + hdx, 92.0 + dy - cvy), angle_deg=4.5, ss=ss)

    flag_card = make_flag_card(ss)
    paste_rotated_card(canvas, flag_card, center_xy=(578.0 + hdx, 398.0 + dy + cvy), angle_deg=-5.0, ss=ss)

    chest_card = make_treasure_card(copy.chest_label, ss)
    paste_rotated_card(canvas, chest_card, center_xy=(916.0 + hdx, 396.0 + dy + cvy), angle_deg=4.2, ss=ss)

    # 6. Magic 4-Point Reading Sparkles in clean negative space around hero scene
    sp_layer = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
    sp_draw = ImageDraw.Draw(sp_layer, "RGBA")
    sparkles = [
        (760.0 + hdx, 62.0 + dy - cvy * 0.6, 10.0),
        (898.0 + hdx, 214.0 + dy, 9.5),
        (612.0 + hdx, 218.0 + dy, 10.5),
        (956.0 + hdx, 282.0 + dy, 8.5),
        (520.0 + (hdx + left_x - 64.0) * 0.5, 190.0 + dy, 7.8),
        (756.0 + hdx, 458.0 + dy + cvy * 0.6, 8.2),
    ]
    for scx, scy, sr in sparkles:
        sp_draw.polygon([(px * ss, (py + 1.5) * ss) for px, py in sparkle_polygon(scx, scy, sr)], fill=(8, 56, 120, 95))
        sp_draw.polygon([(px * ss, py * ss) for px, py in sparkle_polygon(scx, scy, sr)], fill=hex_rgba("#FFC800"))
        sp_draw.polygon([(px * ss, py * ss) for px, py in sparkle_polygon(scx, scy, sr * 0.46)], fill=hex_rgba("#FFF9DB"))
    canvas = Image.alpha_composite(canvas, sp_layer)

    # Downsample to exact target dimensions, 24-bit RGB (no alpha channel)
    final_rgb = canvas.resize((spec.target_w, spec.target_h), Image.Resampling.LANCZOS).convert("RGB")
    return final_rgb


def main() -> None:
    parser = argparse.ArgumentParser(description="Generate Lixo store feature graphics.")
    parser.add_argument(
        "--sizes",
        nargs="+",
        choices=list(ALL_SPECS.keys()),
        default=list(ALL_SPECS.keys()),
        help="Sizes to generate (default: all).",
    )
    parser.add_argument(
        "--locales",
        nargs="+",
        choices=["sv", "en"],
        default=["sv", "en"],
        help="Locales to generate (default: sv en).",
    )
    args = parser.parse_args()

    DOC_STORE_DIR.mkdir(parents=True, exist_ok=True)
    PLAY_SCREENSHOTS_DIR.mkdir(parents=True, exist_ok=True)

    outputs: list[Path] = []
    for size_name in args.sizes:
        spec = ALL_SPECS[size_name]
        for locale in args.locales:
            copy = COPY_SV if locale == "sv" else COPY_EN
            img = render_feature_graphic(copy, spec)

            if spec is SPEC_PLAY_STORE:
                paths = (
                    [DOC_STORE_DIR / "feature-graphic.png", PLAY_SCREENSHOTS_DIR / "feature_graphic.png"]
                    if locale == "sv"
                    else [DOC_STORE_DIR / "feature-graphic-en.png", PLAY_SCREENSHOTS_DIR / "feature_graphic_en.png"]
                )
            else:
                suffix = f"-{spec.name}"
                filename = f"feature-graphic{suffix}.png" if locale == "sv" else f"feature-graphic-en{suffix}.png"
                paths = [DOC_STORE_DIR / filename]

            for p in paths:
                img.save(p, format="PNG", optimize=True)
                outputs.append(p)

    for p in outputs:
        with Image.open(p) as im:
            print(f"{p.relative_to(ROOT)}: {im.size[0]}x{im.size[1]} mode={im.mode} ({p.stat().st_size / 1024:.1f} KB)")


if __name__ == "__main__":
    main()
