#!/usr/bin/env python3
"""
Generates Lixo's Google Play Feature Graphic (1024 x 500 px, 24-bit RGB PNG, < 15 MB).

Outputs:
- doc/store/feature-graphic.png        (Swedish / sv-SE primary listing)
- doc/store/feature-graphic-en.png     (English / en-US localized listing)
- screenshots/play-store/feature_graphic.png
- screenshots/play-store/feature_graphic_en.png

Visual style matches Lixo's app icon (generate_app_icon.py) and Duolingo-inspired UI tokens (LixoTheme.kt):
- Sky-to-Royal Blue backdrop (#1CB0F6 -> #0958A8) with soft cyan glow rings and golden sparkles
- Lexend ExtraBold / Bold / Medium typography from composeResources/font/
- Tactile 3D pills & floating gameplay showcase cards with signature 4dp bottom lips
- High-res Lixo the Cat Adventurer in green wizard hat reading from the glowing storybook
"""

from __future__ import annotations

import math
from dataclasses import dataclass
from pathlib import Path
from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = Path(__file__).resolve().parents[2]
FONT_DIR = ROOT / "composeApp" / "src" / "commonMain" / "composeResources" / "font"
DOC_STORE_DIR = ROOT / "doc" / "store"
PLAY_SCREENSHOTS_DIR = ROOT / "screenshots" / "play-store"

WIDTH = 1024
HEIGHT = 500
SS = 4  # 4x supersampling (4096 x 2000 -> Lanczos downscale to 1024 x 500)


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


def load_font(name: str, size_px: float) -> ImageFont.FreeTypeFont:
    return ImageFont.truetype(str(FONT_DIR / name), int(round(size_px * SS)))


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


def draw_backdrop() -> Image.Image:
    """Renders the rich Sky-to-Royal Blue adventure gradient at 1x, upscaled smoothly, plus vector glows at 4x."""
    # Compute smooth gradient at 1024x500 then upscale with bicubic (gradient is ultra-low-frequency)
    base_1x = Image.new("RGBA", (WIDTH, HEIGHT))
    px = base_1x.load()

    top_c = (32, 182, 250)     # Bright Lixo Sky #20B6FA
    mid_c = (17, 136, 218)     # #1188DA
    bot_c = (7, 76, 154)       # Deep Royal #074C9A
    hero_glow = (128, 230, 255)
    left_glow = (75, 198, 255)

    for y in range(HEIGHT):
        ty = y / (HEIGHT - 1)
        if ty < 0.52:
            u = ty / 0.52
            br = top_c[0] + (mid_c[0] - top_c[0]) * u
            bg = top_c[1] + (mid_c[1] - top_c[1]) * u
            bb = top_c[2] + (bot_c[2] - top_c[2]) * (u * 0.48)
            bb = top_c[2] + (mid_c[2] - top_c[2]) * u
        else:
            u = (ty - 0.52) / 0.48
            br = mid_c[0] + (bot_c[0] - mid_c[0]) * u
            bg = mid_c[1] + (bot_c[1] - mid_c[1]) * u
            bb = mid_c[2] + (bot_c[2] - mid_c[2]) * u

        for x in range(WIDTH):
            # Subtle horizontal warmth toward right hero scene
            tx = x / (WIDTH - 1)
            r, gr, b = br * (1.0 - 0.06 * (1 - tx)), bg * (1.0 - 0.04 * (1 - tx)), bb

            # Hero glow around (762, 265)
            d_hero = math.hypot((x - 762) * 0.92, (y - 265) * 1.08)
            if d_hero < 310:
                g = (1.0 - d_hero / 310.0) ** 2 * 0.36
                r = r * (1.0 - g) + hero_glow[0] * g
                gr = gr * (1.0 - g) + hero_glow[1] * g
                b = b * (1.0 - g) + hero_glow[2] * g

            # Subtle glow behind Lixo wordmark around (200, 155)
            d_left = math.hypot((x - 200) * 0.85, (y - 155) * 1.15)
            if d_left < 240:
                g2 = (1.0 - d_left / 240.0) ** 2 * 0.16
                r = r * (1.0 - g2) + left_glow[0] * g2
                gr = gr * (1.0 - g2) + left_glow[1] * g2
                b = b * (1.0 - g2) + left_glow[2] * g2

            px[x, y] = (int(min(255, max(0, r))), int(min(255, max(0, gr))), int(min(255, max(0, b))), 255)

    canvas = base_1x.resize((WIDTH * SS, HEIGHT * SS), Image.Resampling.BICUBIC)

    # Vector atmospheric curves & concentric hero halo rings (matching AppIcon-1024)
    overlay = Image.new("RGBA", (WIDTH * SS, HEIGHT * SS), (0, 0, 0, 0))
    odraw = ImageDraw.Draw(overlay, "RGBA")

    # Subtle rolling horizon silhouette at bottom for depth
    wave1 = []
    wave2 = []
    for xi in range(0, WIDTH + 16, 16):
        y1 = 452 + math.sin(xi * 0.0065 + 0.6) * 22 + math.cos(xi * 0.012) * 8
        y2 = 472 + math.sin(xi * 0.008 - 0.9) * 16
        wave1.append((xi * SS, y1 * SS))
        wave2.append((xi * SS, y2 * SS))
    wave1.extend([(WIDTH * SS, HEIGHT * SS), (0, HEIGHT * SS)])
    wave2.extend([(WIDTH * SS, HEIGHT * SS), (0, HEIGHT * SS)])
    odraw.polygon(wave1, fill=(5, 52, 118, 72))
    odraw.polygon(wave2, fill=(4, 38, 92, 95))

    # Concentric translucent white halo circles behind Lixo
    hcx, hcy = 762 * SS, 268 * SS
    for radius, alpha in [(215 * SS, 14), (162 * SS, 20), (116 * SS, 24)]:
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
            x0 = (cx + bx * scale) * SS
            y0 = (cy + by * scale) * SS
            rr = br * scale * SS
            odraw.ellipse([x0 - rr, y0 - rr, x0 + rr, y0 + rr], fill=c)
        odraw.rounded_rectangle(
            [(cx - 38 * scale) * SS, (cy + 2 * scale) * SS, (cx + 44 * scale) * SS, (cy + 21 * scale) * SS],
            radius=10 * scale * SS,
            fill=c,
        )

    draw_soft_cloud(452, 74, 0.85, 16)
    draw_soft_cloud(960, 215, 0.75, 14)
    draw_soft_cloud(535, 250, 0.68, 12)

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
    shadow_offset: tuple[float, float] = (0.0, 7.0),
) -> None:
    """Rotates an RGBA card around its center, adds a soft ambient drop shadow, and composites onto canvas."""
    rotated = card.rotate(angle_deg, resample=Image.Resampling.BICUBIC, expand=True)

    # Extract alpha for soft ambient shadow
    alpha = rotated.getchannel("A")
    shadow = Image.new("RGBA", rotated.size, (3, 28, 68, 0))
    shadow_alpha = alpha.point(lambda p: int(p * 0.36))
    shadow.putalpha(shadow_alpha)
    pad = 14 * SS
    shadow_padded = Image.new("RGBA", (rotated.width + 2 * pad, rotated.height + 2 * pad), (0, 0, 0, 0))
    shadow_padded.paste(shadow, (pad, pad))
    shadow_blurred = shadow_padded.filter(ImageFilter.GaussianBlur(radius=6.5 * SS))

    cx = int(round(center_xy[0] * SS))
    cy = int(round(center_xy[1] * SS))

    sx = cx - shadow_blurred.width // 2 + int(round(shadow_offset[0] * SS))
    sy = cy - shadow_blurred.height // 2 + int(round(shadow_offset[1] * SS))
    canvas.alpha_composite(shadow_blurred, (sx, sy))

    rx = cx - rotated.width // 2
    ry = cy - rotated.height // 2
    canvas.alpha_composite(rotated, (rx, ry))


def make_reading_card() -> Image.Image:
    """
    Creates the floating Live Reading Word-Highlight card showing:
    [Lixo] [läser] [högt!] with realtime green & active blue highlighting + soundwave icon.
    """
    w, h = 236 * SS, 66 * SS
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(img, "RGBA")

    pad = 3 * SS
    r = 16 * SS
    lip = 4.5 * SS

    # 3D bottom lip + crisp white card surface + border
    d.rounded_rectangle([pad, pad + lip, w - pad, h - pad], radius=r, fill=hex_rgba("#C8DCEB"))
    d.rounded_rectangle(
        [pad, pad, w - pad, h - pad - lip],
        radius=r,
        fill=hex_rgba("#FFFFFF"),
        outline=hex_rgba("#E1EEF7"),
        width=max(1, int(1.5 * SS)),
    )

    font = load_font("lexend_bold.ttf", 15.5)
    words = [
        ("Lixo", "#D7FFB8", "#3B8C00", None),
        ("läser", "#D7FFB8", "#3B8C00", None),
        ("sagor", "#DDF4FF", "#0B72B5", "#1CB0F6"),
    ]

    x = 13 * SS
    cy = (h - lip) / 2
    pill_h = 33 * SS
    y0 = cy - pill_h / 2
    y1 = cy + pill_h / 2

    for text, bg_hex, fg_hex, border_hex in words:
        bbox = d.textbbox((0, 0), text, font=font)
        tw = bbox[2] - bbox[0]
        th = bbox[3] - bbox[1]
        pw = tw + 18 * SS
        if border_hex:
            d.rounded_rectangle(
                [x, y0, x + pw, y1],
                radius=9 * SS,
                fill=hex_rgba(bg_hex),
                outline=hex_rgba(border_hex),
                width=max(1, int(2.2 * SS)),
            )
        else:
            d.rounded_rectangle([x, y0, x + pw, y1], radius=9 * SS, fill=hex_rgba(bg_hex))

        tx = x + (pw - tw) / 2 - bbox[0]
        ty = cy - th / 2 - bbox[1] - 0.5 * SS
        d.text((tx, ty), text, font=font, fill=hex_rgba(fg_hex))
        x += pw + 6 * SS

    # Cute active voice soundwave bars on the right
    bar_x = x + 4 * SS
    bar_heights = [10, 19, 14]
    for bh in bar_heights:
        by0 = cy - (bh * SS) / 2
        by1 = cy + (bh * SS) / 2
        d.rounded_rectangle([bar_x, by0, bar_x + 3.4 * SS, by1], radius=1.7 * SS, fill=hex_rgba("#1CB0F6"))
        bar_x += 5.6 * SS

    return img


def make_math_stars_card() -> Image.Image:
    """Creates a floating 3-star + math equation card: ★ ★ ★ and '8 + 7 = [15]'."""
    w, h = 148 * SS, 82 * SS
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(img, "RGBA")

    pad = 3 * SS
    r = 16 * SS
    lip = 4.5 * SS

    d.rounded_rectangle([pad, pad + lip, w - pad, h - pad], radius=r, fill=hex_rgba("#C8DCEB"))
    d.rounded_rectangle(
        [pad, pad, w - pad, h - pad - lip],
        radius=r,
        fill=hex_rgba("#FFFFFF"),
        outline=hex_rgba("#E1EEF7"),
        width=max(1, int(1.5 * SS)),
    )

    # Top row: 3 gleaming golden stars
    star_positions = [(44, 23, 9.5), (74, 20, 11.2), (104, 23, 9.5)]
    for scx, scy, sr in star_positions:
        pts_sh = [(px * SS, (py + 1.4) * SS) for px, py in star_polygon(scx, scy, sr, sr * 0.44)]
        pts_fg = [(px * SS, py * SS) for px, py in star_polygon(scx, scy, sr, sr * 0.44)]
        d.polygon(pts_sh, fill=hex_rgba("#E5A800"))
        d.polygon(pts_fg, fill=hex_rgba("#FFC800"))

    # Bottom row: "8 + 7 =" + green answer badge "15"
    font = load_font("lexend_extrabold.ttf", 17.0)
    lhs = "8 + 7 ="
    lb = d.textbbox((0, 0), lhs, font=font)
    lw = lb[2] - lb[0]
    lh = lb[3] - lb[1]

    ans = "15"
    ab = d.textbbox((0, 0), ans, font=font)
    aw = ab[2] - ab[0]
    ah = ab[3] - ab[1]
    pill_w = aw + 16 * SS
    pill_h = 26 * SS

    total_w = lw + 7 * SS + pill_w
    start_x = (w - total_w) / 2
    row_cy = 53 * SS

    d.text((start_x - lb[0], row_cy - lh / 2 - lb[1]), lhs, font=font, fill=hex_rgba("#2B2B2B"))

    px0 = start_x + lw + 7 * SS
    py0 = row_cy - pill_h / 2
    d.rounded_rectangle([px0, py0 + 2 * SS, px0 + pill_w, py0 + pill_h + 2 * SS], radius=7 * SS, fill=hex_rgba("#46A302"))
    d.rounded_rectangle([px0, py0, px0 + pill_w, py0 + pill_h], radius=7 * SS, fill=hex_rgba("#58CC02"))
    d.text((px0 + (pill_w - aw) / 2 - ab[0], row_cy - ah / 2 - ab[1] - 0.5 * SS), ans, font=font, fill=hex_rgba("#FFFFFF"))

    return img


def make_flag_card() -> Image.Image:
    """Creates a tactile 3D Geography card featuring the crisp Swedish flag + green checkmark badge."""
    w, h = 108 * SS, 82 * SS
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(img, "RGBA")

    pad = 4 * SS
    r = 15 * SS
    lip = 4.5 * SS

    d.rounded_rectangle([pad, pad + lip, w - pad, h - pad - 2 * SS], radius=r, fill=hex_rgba("#C8DCEB"))
    d.rounded_rectangle(
        [pad, pad, w - pad, h - pad - 2 * SS - lip],
        radius=r,
        fill=hex_rgba("#FFFFFF"),
        outline=hex_rgba("#E1EEF7"),
        width=max(1, int(1.5 * SS)),
    )

    # Inner rounded Swedish flag
    fx0, fy0 = 13 * SS, 13 * SS
    fx1, fy1 = w - 13 * SS, h - 15 * SS - lip
    fw = fx1 - fx0
    fh = fy1 - fy0

    flag_img = Image.new("RGBA", (int(fw), int(fh)), hex_rgba("#006AA7"))
    fd = ImageDraw.Draw(flag_img, "RGBA")
    cross_x = int(fw * 0.34)
    cross_w = int(fw * 0.14)
    cross_y = int(fh * 0.41)
    cross_h = int(fh * 0.18)
    fd.rectangle([cross_x, 0, cross_x + cross_w, int(fh)], fill=hex_rgba("#FECC02"))
    fd.rectangle([0, cross_y, int(fw), cross_y + cross_h], fill=hex_rgba("#FECC02"))

    mask = Image.new("L", (int(fw), int(fh)), 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, int(fw) - 1, int(fh) - 1], radius=int(8 * SS), fill=255)
    img.paste(flag_img, (int(fx0), int(fy0)), mask)

    # Crisp green 3D checkmark circle in top-right corner
    ccx, ccy, cr = w - 16 * SS, 16 * SS, 12 * SS
    d.ellipse([ccx - cr, ccy - cr + 2 * SS, ccx + cr, ccy + cr + 2 * SS], fill=hex_rgba("#3B8C00"))
    d.ellipse([ccx - cr, ccy - cr, ccx + cr, ccy + cr], fill=hex_rgba("#58CC02"), outline=hex_rgba("#FFFFFF"), width=int(2 * SS))
    d.line(
        [(ccx - 5 * SS, ccy + 0.5 * SS), (ccx - 1.2 * SS, ccy + 4.2 * SS), (ccx + 5.5 * SS, ccy - 3.8 * SS)],
        fill=hex_rgba("#FFFFFF"),
        width=int(2.8 * SS),
        joint="curve",
    )

    return img


def make_treasure_card(chest_label: str) -> Image.Image:
    """Creates a tactile 3D Avatar/Rewards showcase card with a glowing Epic/Legendary treasure chest."""
    w, h = 138 * SS, 94 * SS
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(img, "RGBA")

    pad = 3 * SS
    r = 16 * SS
    lip = 4.5 * SS

    d.rounded_rectangle([pad, pad + lip, w - pad, h - pad], radius=r, fill=hex_rgba("#C8DCEB"))
    d.rounded_rectangle(
        [pad, pad, w - pad, h - pad - lip],
        radius=r,
        fill=hex_rgba("#FFFFFF"),
        outline=hex_rgba("#E1EEF7"),
        width=max(1, int(1.5 * SS)),
    )

    # Soft holo/purple-gold aura behind chest
    cx = w / 2
    d.ellipse([cx - 32 * SS, 10 * SS, cx + 32 * SS, 62 * SS], fill=hex_rgba("#F6E8FF"))

    # Cute 3D Blocky Flitkista / Treasure Chest
    bx0, bx1 = cx - 23 * SS, cx + 23 * SS
    # Base box (#8E44AD / #9B59B6 epic royal chest with gold trim)
    d.rounded_rectangle([bx0, 32 * SS, bx1, 56 * SS], radius=5 * SS, fill=hex_rgba("#7D3C98"))
    d.rounded_rectangle([bx0, 30 * SS, bx1, 53 * SS], radius=5 * SS, fill=hex_rgba("#9B59B6"))
    # Chest lid
    d.rounded_rectangle([bx0 - 2 * SS, 18 * SS, bx1 + 2 * SS, 34 * SS], radius=6 * SS, fill=hex_rgba("#AF69EE"))
    d.rounded_rectangle([bx0 + 2 * SS, 20 * SS, bx1 - 2 * SS, 25 * SS], radius=2.5 * SS, fill=hex_rgba("#D6A4FF"))
    # Gold side straps & center lock
    d.rectangle([bx0 + 5 * SS, 18 * SS, bx0 + 10 * SS, 53 * SS], fill=hex_rgba("#FFC800"))
    d.rectangle([bx1 - 10 * SS, 18 * SS, bx1 - 5 * SS, 53 * SS], fill=hex_rgba("#FFC800"))
    d.line([(bx0 - 2 * SS, 33 * SS), (bx1 + 2 * SS, 33 * SS)], fill=hex_rgba("#5B2C6F"), width=int(2.2 * SS))
    # Gold center clasp
    d.rounded_rectangle([cx - 6.5 * SS, 28 * SS, cx + 6.5 * SS, 40 * SS], radius=3 * SS, fill=hex_rgba("#E5A800"))
    d.rounded_rectangle([cx - 6.5 * SS, 27 * SS, cx + 6.5 * SS, 38 * SS], radius=3 * SS, fill=hex_rgba("#FFC800"))
    d.ellipse([cx - 2 * SS, 31 * SS, cx + 2 * SS, 35 * SS], fill=hex_rgba("#7D5A00"))

    # Bottom mini pill label: "700+ FÖREMÅL" / "700+ ITEMS"
    font = load_font("lexend_extrabold.ttf", 10.2)
    tb = d.textbbox((0, 0), chest_label, font=font)
    tw = tb[2] - tb[0]
    th = tb[3] - tb[1]
    pw = tw + 14 * SS
    ph = 18 * SS
    py0 = 62 * SS
    d.rounded_rectangle([cx - pw / 2, py0, cx + pw / 2, py0 + ph], radius=6 * SS, fill=hex_rgba("#FFF4CC"))
    d.text((cx - tw / 2 - tb[0], py0 + (ph - th) / 2 - tb[1] - 0.5 * SS), chest_label, font=font, fill=hex_rgba("#B87D00"))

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
) -> tuple[Image.Image, float]:
    """
    Draws a Lixo-style 3D tactile subject pill at (x, y) in 1x logical coordinates
    with a blurred ambient shadow, returning (updated_canvas, right_x).
    """
    probe = ImageDraw.Draw(canvas)
    font = load_font("lexend_bold.ttf", 17.0)
    tb = probe.textbbox((0, 0), text, font=font)
    tw = tb[2] - tb[0]
    th = tb[3] - tb[1]

    h = 42.0
    lip = 4.5
    icon_slot = 26.0
    pad_l = 14.0
    pad_r = 17.0
    w = pad_l + icon_slot + tw / SS + pad_r

    x0, y0 = x * SS, y * SS
    x1, y1 = (x + w) * SS, (y + h) * SS
    r = 13.5 * SS

    # Soft blurred ambient drop shadow
    sh_layer = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
    sh_draw = ImageDraw.Draw(sh_layer, "RGBA")
    sh_draw.rounded_rectangle([x0, y0 + (lip + 3.0) * SS, x1, y1 + (lip + 3.0) * SS], radius=r, fill=(3, 30, 74, 95))
    sh_layer = sh_layer.filter(ImageFilter.GaussianBlur(radius=4.0 * SS))
    canvas = Image.alpha_composite(canvas, sh_layer)

    pill_layer = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
    draw = ImageDraw.Draw(pill_layer, "RGBA")

    # 3D bottom lip + crisp face
    draw.rounded_rectangle([x0, y0 + lip * SS, x1, y1 + lip * SS], radius=r, fill=hex_rgba(lip_hex))
    draw.rounded_rectangle([x0, y0, x1, y1], radius=r, fill=hex_rgba(face_hex))

    # Crisp geometric vector icon
    icx = (x + pad_l + 9.0) * SS
    icy = (y + h / 2.0) * SS
    ic = hex_rgba(text_hex)

    if icon_kind == "book":
        draw.polygon(
            [(icx - 8 * SS, icy - 5.5 * SS), (icx - 1.2 * SS, icy - 3.5 * SS), (icx - 1.2 * SS, icy + 6.5 * SS), (icx - 8 * SS, icy + 4.5 * SS)],
            fill=ic,
        )
        draw.polygon(
            [(icx + 8 * SS, icy - 5.5 * SS), (icx + 1.2 * SS, icy - 3.5 * SS), (icx + 1.2 * SS, icy + 6.5 * SS), (icx + 8 * SS, icy + 4.5 * SS)],
            fill=ic,
        )
    elif icon_kind == "math":
        draw.rounded_rectangle([icx - 7.5 * SS, icy - 7.5 * SS, icx + 7.5 * SS, icy + 7.5 * SS], radius=3.5 * SS, outline=ic, width=int(2.2 * SS))
        draw.line([(icx - 3.8 * SS, icy), (icx + 3.8 * SS, icy)], fill=ic, width=int(2.3 * SS))
        draw.line([(icx, icy - 3.8 * SS), (icx, icy + 3.8 * SS)], fill=ic, width=int(2.3 * SS))
    elif icon_kind == "star_chat":
        pts = [(px * SS, py * SS) for px, py in star_polygon(icx / SS, icy / SS, 8.2, 3.6)]
        draw.polygon(pts, fill=ic)
    elif icon_kind == "globe":
        gr = 7.8 * SS
        draw.ellipse([icx - gr, icy - gr, icx + gr, icy + gr], outline=ic, width=int(2.2 * SS))
        draw.ellipse([icx - gr * 0.48, icy - gr, icx + gr * 0.48, icy + gr], outline=ic, width=int(1.8 * SS))
        draw.line([(icx - gr, icy), (icx + gr, icy)], fill=ic, width=int(1.8 * SS))

    tx = (x + pad_l + icon_slot) * SS - tb[0]
    ty = icy - th / 2 - tb[1] - 0.5 * SS
    draw.text((tx, ty), text, font=font, fill=ic)

    canvas = Image.alpha_composite(canvas, pill_layer)
    return canvas, x + w


def render_feature_graphic(copy: LocaleCopy) -> Image.Image:
    canvas = draw_backdrop()

    left_x = 64.0

    # 1. Top Eyebrow Trust Pill on dedicated RGBA layer: ★ UTAN REKLAM • 220 BANOR • 6–12 ÅR
    badge_layer = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
    bdraw = ImageDraw.Draw(badge_layer, "RGBA")
    badge_font = load_font("lexend_bold.ttf", 12.2)
    bb = bdraw.textbbox((0, 0), copy.badge, font=badge_font)
    bw = bb[2] - bb[0]
    bh = bb[3] - bb[1]
    pill_w = 30 * SS + bw + 16 * SS
    pill_h = 30 * SS
    bx0, by0 = left_x * SS, 60 * SS
    bdraw.rounded_rectangle(
        [bx0, by0, bx0 + pill_w, by0 + pill_h],
        radius=15 * SS,
        fill=(6, 62, 130, 155),
        outline=(135, 220, 255, 135),
        width=max(1, int(1.5 * SS)),
    )
    star_pts = [(px * SS, py * SS) for px, py in star_polygon(left_x + 16.5, 60 + 15.0, 6.6, 2.9)]
    bdraw.polygon(star_pts, fill=hex_rgba("#FFD426"))
    bdraw.text(
        (bx0 + 28.5 * SS - bb[0], by0 + (pill_h - bh) / 2 - bb[1] - 0.5 * SS),
        copy.badge,
        font=badge_font,
        fill=hex_rgba("#FFFFFF"),
    )
    canvas = Image.alpha_composite(canvas, badge_layer)

    # 2. Bold Hero Wordmark: "Lixo"
    probe = ImageDraw.Draw(canvas)
    logo_font = load_font("lexend_extrabold.ttf", 106.0)
    logo_text = "Lixo"
    lb = probe.textbbox((0, 0), logo_text, font=logo_font)
    lx = left_x * SS - lb[0]
    ly = 98 * SS - lb[1]

    shadow_layer = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
    sdraw = ImageDraw.Draw(shadow_layer, "RGBA")
    sdraw.text((lx, ly + 8 * SS), logo_text, font=logo_font, fill=(3, 30, 72, 135))
    shadow_layer = shadow_layer.filter(ImageFilter.GaussianBlur(radius=4.5 * SS))
    canvas = Image.alpha_composite(canvas, shadow_layer)

    text_layer = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
    tdraw = ImageDraw.Draw(text_layer, "RGBA")
    tdraw.text((lx, ly + 5 * SS), logo_text, font=logo_font, fill=hex_rgba("#063D82"))
    tdraw.text((lx, ly), logo_text, font=logo_font, fill=hex_rgba("#FFFFFF"))

    # Gleaming golden sparkle accent next to "Lixo"
    logo_right = left_x + (lb[2] - lb[0]) / SS
    sp_cx, sp_cy = logo_right + 20.0, 122.0
    tdraw.polygon([(px * SS, (py + 2.0) * SS) for px, py in sparkle_polygon(sp_cx, sp_cy, 13.5)], fill=hex_rgba("#D99B00"))
    tdraw.polygon([(px * SS, py * SS) for px, py in sparkle_polygon(sp_cx, sp_cy, 13.5)], fill=hex_rgba("#FFD426"))
    tdraw.polygon([(px * SS, py * SS) for px, py in sparkle_polygon(sp_cx, sp_cy, 6.2)], fill=hex_rgba("#FFF9DB"))

    # 3. Tagline & Subtitle
    tag_font = load_font("lexend_extrabold.ttf", 31.5)
    tb = tdraw.textbbox((0, 0), copy.tagline, font=tag_font)
    tx = left_x * SS - tb[0]
    ty = 224 * SS - tb[1]
    tdraw.text((tx, ty + 2.8 * SS), copy.tagline, font=tag_font, fill=(5, 44, 98, 195))
    tdraw.text((tx, ty), copy.tagline, font=tag_font, fill=hex_rgba("#FFD93B"))

    sub_font = load_font("lexend_medium.ttf", 17.5)
    sb = tdraw.textbbox((0, 0), copy.subtitle, font=sub_font)
    sx = left_x * SS - sb[0]
    sy = 271 * SS - sb[1]
    tdraw.text((sx, sy + 1.8 * SS), copy.subtitle, font=sub_font, fill=(5, 44, 98, 155))
    tdraw.text((sx, sy), copy.subtitle, font=sub_font, fill=hex_rgba("#EAF7FF"))
    canvas = Image.alpha_composite(canvas, text_layer)

    # 4. 2x2 Tactile 3D Subject Pills (Lixo Green, Orange, Purple, Gold)
    gap = 12.0
    canvas, r1_end = draw_subject_pill(canvas, left_x, 324.0, copy.pill_reading, "#58CC02", "#3B8C00", "#FFFFFF", "book")
    canvas, _ = draw_subject_pill(canvas, r1_end + gap, 324.0, copy.pill_math, "#FF9600", "#CC7800", "#FFFFFF", "math")

    canvas, r2_end = draw_subject_pill(canvas, left_x, 384.0, copy.pill_english, "#A55EEA", "#7D3C98", "#FFFFFF", "star_chat")
    canvas, _ = draw_subject_pill(canvas, r2_end + gap, 384.0, copy.pill_geo, "#FFC800", "#D99B00", "#1E272E", "globe")

    # 5. Right-Side Hero Scene: Lixo Mascot + Orbiting Showcase Cards
    mascot_box = int(round(530 * SS))
    mascot = render_lixo_mascot(mascot_box)
    mx = int(round(758 * SS - mascot_box / 2))
    my = int(round(268 * SS - mascot_box / 2))
    canvas.alpha_composite(mascot, (mx, my))

    # Orbiting floating gameplay cards with clean breathing room around Lixo & storybook
    reading_card = make_reading_card()
    paste_rotated_card(canvas, reading_card, center_xy=(610, 76), angle_deg=-3.0)

    math_card = make_math_stars_card()
    paste_rotated_card(canvas, math_card, center_xy=(906, 92), angle_deg=4.5)

    flag_card = make_flag_card()
    paste_rotated_card(canvas, flag_card, center_xy=(578, 398), angle_deg=-5.0)

    chest_card = make_treasure_card(copy.chest_label)
    paste_rotated_card(canvas, chest_card, center_xy=(916, 396), angle_deg=4.2)

    # 6. Magic 4-Point Reading Sparkles in clean negative space around hero scene
    sp_layer = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
    sp_draw = ImageDraw.Draw(sp_layer, "RGBA")
    sparkles = [
        (760, 62, 10.0),
        (898, 214, 9.5),
        (612, 218, 10.5),
        (956, 282, 8.5),
        (520, 190, 7.8),
        (756, 458, 8.2),
    ]
    for scx, scy, sr in sparkles:
        sp_draw.polygon([(px * SS, (py + 1.5) * SS) for px, py in sparkle_polygon(scx, scy, sr)], fill=(8, 56, 120, 95))
        sp_draw.polygon([(px * SS, py * SS) for px, py in sparkle_polygon(scx, scy, sr)], fill=hex_rgba("#FFC800"))
        sp_draw.polygon([(px * SS, py * SS) for px, py in sparkle_polygon(scx, sp_cy if False else scy, sr * 0.46)], fill=hex_rgba("#FFF9DB"))
    canvas = Image.alpha_composite(canvas, sp_layer)

    # Downsample 4x -> exact 1024 x 500 24-bit RGB (no alpha channel per Google Play spec)
    final_rgb = canvas.resize((WIDTH, HEIGHT), Image.Resampling.LANCZOS).convert("RGB")
    return final_rgb


def main() -> None:
    DOC_STORE_DIR.mkdir(parents=True, exist_ok=True)
    PLAY_SCREENSHOTS_DIR.mkdir(parents=True, exist_ok=True)

    sv_img = render_feature_graphic(COPY_SV)
    en_img = render_feature_graphic(COPY_EN)

    sv_paths = [
        DOC_STORE_DIR / "feature-graphic.png",
        PLAY_SCREENSHOTS_DIR / "feature_graphic.png",
    ]
    en_paths = [
        DOC_STORE_DIR / "feature-graphic-en.png",
        PLAY_SCREENSHOTS_DIR / "feature_graphic_en.png",
    ]

    for p in sv_paths:
        sv_img.save(p, format="PNG", optimize=True)
    for p in en_paths:
        en_img.save(p, format="PNG", optimize=True)

    for p in sv_paths + en_paths:
        with Image.open(p) as im:
            print(f"{p.relative_to(ROOT)}: {im.size[0]}x{im.size[1]} mode={im.mode} ({p.stat().st_size / 1024:.1f} KB)")


if __name__ == "__main__":
    main()
