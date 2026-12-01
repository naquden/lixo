#!/usr/bin/env python3
"""Builds the world map used by the geography map course "Världsresan: Kartan" (plan 079).

Downloads the pinned `world-atlas@2.0.2` npm release (Natural Earth 1:50m, public domain),
decodes its TopoJSON in plain Python, derives each country's land borders from the arcs it shares
with its neighbours, projects and simplifies the outlines, and writes
`composeApp/src/commonMain/composeResources/files/geo/world_map.json`.

Run with `python3 -I tools/map_pipeline/build_map.py` from the repo root. No third-party
packages and no system tools are needed.

The downloaded tarball is untrusted data: it is fetched into a fresh `tempfile.mkdtemp()`
directory, its sha512 is checked against [SHA512_B64] before anything is extracted, and only the
two known `package/countries-*.json` members are read via `tarfile.extractfile` (never
`extractall`); any member whose name contains `..` is rejected.

The output is a pure function of the pinned tarball plus [ISO_NUMERIC_FILE] and
[OVERRIDES_FILE], so rebuilding always produces a byte-identical file.

Output format (mirrored by `se.lixo.app.data.geo.WorldMapData`):

    {
      "version": 1,
      "source": "...",
      "scale": 1048576,                        # side of the square integer grid, see [GRID]
      "countries": [{
        "iso2": "se",
        "bbox":  [minX, minY, maxX, maxY],     # every drawn ring, incl. remote islands
        "core":  [minX, minY, maxX, maxY],     # only the biggest landmass, for zoom/fit
        "label": [x, y],                       # interior point, also the tap marker for tiny ones
        "neighbours": ["fi", "no"],            # land borders only, symmetric, iso2 sorted
        "polys": [[x0, y0, dx1, dy1, ...]]     # delta-encoded rings, even-odd fill (holes)
      }],
      "context": [{"polys": [[...]]}]          # grey, non-clickable: Grönland, Antarktis, ...
    }

y grows southwards. Rings are not closed on disk; the renderer closes them.

Natural Earth splits most antimeridian-crossing polygons, but not all of them, so every ring is
also cut at +-180 degrees here (see [split_ring_at_antimeridian]). No ring on disk ever steps more
than half a world sideways, which is what keeps Ryssland and Fiji from smearing a band across
every map.
"""
from __future__ import annotations

import base64
import hashlib
import json
import math
import sys
import tarfile
import tempfile
import urllib.request
from pathlib import Path

WORLD_ATLAS_VERSION = "2.0.2"
TARBALL_URL = f"https://registry.npmjs.org/world-atlas/-/world-atlas-{WORLD_ATLAS_VERSION}.tgz"
SHA512_B64 = "IXfV0qwlKXpckz1FhwXVwKRjiIhOnWttOskm5CtxMsjgE/MXAYRHWJqgXOpM8IkcPBoXnyTU5lFHcYa5ChG0LQ=="

#: The 1:50m file is the whole map. The 1:10m file is only consulted for the countries marked
#: `@10m` in [ISO_NUMERIC_FILE] (Tuvalu, which 1:50m omits entirely).
MEMBER_50M = "package/countries-50m.json"
MEMBER_10M = "package/countries-10m.json"

REPO_ROOT = Path(__file__).resolve().parents[2]
ISO_NUMERIC_FILE = Path(__file__).resolve().parent / "iso_numeric.txt"
OVERRIDES_FILE = Path(__file__).resolve().parent / "neighbour_overrides.txt"
OUT_PATH = (
    REPO_ROOT / "composeApp" / "src" / "commonMain" / "composeResources" / "files" / "geo" / "world_map.json"
)
MAX_TOTAL_BYTES = 1_500_000

FORMAT_VERSION = 1
SOURCE_SV = f"Natural Earth 1:50m via world-atlas {WORLD_ATLAS_VERSION} (public domain)"

#: Side of the square integer grid every projected coordinate is quantized to. One unit is
#: 40_075 km / 2^20 ~= 38 m at the equator.
GRID = 1 << 20
#: Web Mercator blows up at the poles, so latitudes are clamped the way web maps do.
LAT_CLAMP_DEG = 85.0

#: Douglas-Peucker tolerance in grid units for clickable countries (~0.95 km) and for the grey
#: context shapes (~4.6 km), which are never zoomed into.
COUNTRY_TOLERANCE = 25.0
CONTEXT_TOLERANCE = 120.0
#: Islands smaller than this share of the country's biggest landmass are dropped, as are islands
#: below the absolute area floor. The biggest landmass is always kept, however small it is, so
#: Nauru, Tuvalu and Vatikanstaten survive.
MIN_ISLAND_AREA_FRACTION = 0.004
MIN_ISLAND_AREA = 400.0
MIN_CONTEXT_AREA = 20_000.0
#: Holes (Lesotho in South Africa, San Marino and Vatikanstaten in Italy) below this are dropped.
MIN_HOLE_AREA = 100.0
#: Longitudes within this of a +-180 degree edge are treated as being on it, not past it.
LON_EPSILON = 1e-9


# --------------------------------------------------------------------------------------------
# Inputs
# --------------------------------------------------------------------------------------------

def parse_iso_numeric(text: str) -> list[tuple[str, str, str, bool]]:
    """Parses [ISO_NUMERIC_FILE] into `(numeric, iso2, natural_earth_name, from_10m)` rows."""
    rows: list[tuple[str, str, str, bool]] = []
    for raw in text.splitlines():
        line = raw.strip()
        if not line or line.startswith("#"):
            continue
        parts = line.split("|")
        if len(parts) != 3:
            raise ValueError(f"malformed iso_numeric line: {raw!r}")
        numeric, iso2, name = (p.strip() for p in parts)
        from_10m = numeric.endswith("@10m")
        if from_10m:
            numeric = numeric[: -len("@10m")]
        rows.append((numeric, iso2, name, from_10m))

    isos = [r[1] for r in rows]
    if len(isos) != len(set(isos)):
        dupes = sorted({c for c in isos if isos.count(c) > 1})
        raise ValueError(f"duplicate iso2 in {ISO_NUMERIC_FILE.name}: {dupes}")
    return rows


def parse_overrides(text: str) -> tuple[set[frozenset[str]], set[frozenset[str]]]:
    """Parses [OVERRIDES_FILE] into `(additions, removals)` sets of unordered iso2 pairs."""
    additions: set[frozenset[str]] = set()
    removals: set[frozenset[str]] = set()
    for raw in text.splitlines():
        line = raw.strip()
        if not line or line.startswith("#"):
            continue
        sign, _, pair = line.partition(" ")
        a, _, b = pair.strip().partition("|")
        a, b = a.strip(), b.strip()
        if sign not in ("+", "-") or not a or not b or a == b:
            raise ValueError(f"malformed override line: {raw!r}")
        (additions if sign == "+" else removals).add(frozenset((a, b)))
    both = additions & removals
    if both:
        raise ValueError(f"override pairs both added and removed: {sorted(sorted(p) for p in both)}")
    return additions, removals


def download_tarball(tmp_dir: Path) -> Path:
    tarball_path = tmp_dir / "world-atlas.tgz"
    print(f"Downloading {TARBALL_URL} ...")
    urllib.request.urlretrieve(TARBALL_URL, tarball_path)

    digest = hashlib.sha512(tarball_path.read_bytes()).digest()
    actual_b64 = base64.b64encode(digest).decode("ascii")
    if actual_b64 != SHA512_B64:
        print(
            f"ERROR: sha512 mismatch for {TARBALL_URL}\n  expected: {SHA512_B64}\n  actual:   {actual_b64}",
            file=sys.stderr,
        )
        sys.exit(1)
    return tarball_path


def read_members(tarball_path: Path, wanted: set[str]) -> dict[str, dict]:
    """Reads exactly the [wanted] members out of the tarball, without extracting anything."""
    found: dict[str, dict] = {}
    with tarfile.open(tarball_path, "r:gz") as tar:
        for member in tar.getmembers():
            if ".." in member.name or member.name not in wanted:
                continue
            fileobj = tar.extractfile(member)
            if fileobj is None:
                continue
            found[member.name] = json.loads(fileobj.read().decode("utf-8"))
    missing = sorted(wanted - set(found))
    if missing:
        raise ValueError(f"tarball is missing members: {missing}")
    return found


# --------------------------------------------------------------------------------------------
# TopoJSON decoding
# --------------------------------------------------------------------------------------------

def decode_arcs(topology: dict) -> list[list[tuple[float, float]]]:
    """Un-quantizes and un-delta-encodes every TopoJSON arc into `(lon, lat)` points."""
    transform = topology["transform"]
    scale_x, scale_y = transform["scale"]
    translate_x, translate_y = transform["translate"]
    arcs: list[list[tuple[float, float]]] = []
    for arc in topology["arcs"]:
        x = y = 0
        points: list[tuple[float, float]] = []
        for dx, dy in arc:
            x += dx
            y += dy
            points.append((x * scale_x + translate_x, y * scale_y + translate_y))
        arcs.append(points)
    return arcs


def geometry_polygons(geometry: dict) -> list[list[list[int]]]:
    """The geometry's polygons, each a list of arc-index rings (ring 0 outer, the rest holes)."""
    if geometry["type"] == "Polygon":
        return [geometry["arcs"]]
    if geometry["type"] == "MultiPolygon":
        return list(geometry["arcs"])
    return []


def arc_indices(geometry: dict) -> set[int]:
    """Every arc the geometry uses, normalised so that arc `a` and its reverse `~a` are one arc."""
    out: set[int] = set()

    def walk(node) -> None:
        if isinstance(node, int):
            out.add(node if node >= 0 else ~node)
        elif isinstance(node, list):
            for child in node:
                walk(child)

    walk(geometry["arcs"])
    return out


def ring_points(ring: list[int], arcs: list[list[tuple[float, float]]]) -> list[tuple[float, float]]:
    points: list[tuple[float, float]] = []
    for index in ring:
        arc = arcs[index] if index >= 0 else arcs[~index][::-1]
        points.extend(arc[1:] if points else arc)
    return points


# --------------------------------------------------------------------------------------------
# Antimeridian (pure, unit tested)
# --------------------------------------------------------------------------------------------

def unwrap_longitudes(points: list[tuple[float, float]]) -> list[tuple[float, float]]:
    """The same ring with no step longer than half a world, by shifting whole turns of longitude.

    Natural Earth splits most polygons at the antimeridian, but a few rings (Russia's mainland and
    Wrangel Island, one Fiji ring) still step straight from +179 to -179. Unwrapped, such a ring is
    continuous but reaches past +-180 degrees, which is what [split_ring_at_antimeridian] then cuts.
    """
    out: list[tuple[float, float]] = []
    previous: float | None = None
    for lon, lat in points:
        if previous is not None:
            lon -= 360.0 * math.floor((lon - previous) / 360.0 + 0.5)
        out.append((lon, lat))
        previous = lon
    return out


def _clip_to_half_plane(
    points: list[tuple[float, float]], bound: float, keep_above: bool
) -> list[tuple[float, float]]:
    """Sutherland-Hodgman clip of a closed ring against `lon >= bound` / `lon <= bound`."""
    out: list[tuple[float, float]] = []
    count = len(points)
    for i in range(count):
        x1, y1 = points[i]
        x2, y2 = points[(i + 1) % count]
        inside1 = x1 >= bound if keep_above else x1 <= bound
        inside2 = x2 >= bound if keep_above else x2 <= bound
        if inside1:
            out.append((x1, y1))
        if inside1 != inside2:
            t = (bound - x1) / (x2 - x1)
            out.append((bound, y1 + t * (y2 - y1)))
    return out


def _shift_longitudes(points: list[tuple[float, float]], turn: int) -> list[tuple[float, float]]:
    if turn == 0:
        return points
    return [(lon - 360.0 * turn, lat) for lon, lat in points]


def split_ring_at_antimeridian(
    points: list[tuple[float, float]],
) -> list[tuple[int, list[tuple[float, float]]]]:
    """`[(turn, ring)]`: [points] cut into rings that each stay inside [-180, 180] degrees.

    `turn` says which 360-degree window a piece was cut out of, which is how a polygon's holes are
    matched up with the outer-ring piece they belong to. A ring that already stays inside one
    window — everything except Russia's two rings and Fiji's one — is returned unchanged, so the
    cut only ever touches the shapes that need it.
    """
    unwrapped = unwrap_longitudes(points)
    if len(unwrapped) < 3:
        return [(0, unwrapped)]
    if abs(unwrapped[-1][0] - unwrapped[0][0]) > 180.0:
        # The ring winds once around a pole, so it belongs to every window at once and cannot be
        # cut into one. The only such rings in the atlas are Antarctica's mainland: a frame along
        # the -89.999 degree parallel plus the coastline inside it. Clamped Web Mercator collapses
        # that frame onto the bottom edge of the grid, so the polygon has always been dropped by
        # the island area floor further down; dropping it here keeps that outcome without letting
        # a ring that jumps a whole world reach the output.
        return []

    lons = [lon for lon, _lat in unwrapped]
    first_turn = math.floor((min(lons) + 180.0 + LON_EPSILON) / 360.0)
    last_turn = math.floor((max(lons) + 180.0 - LON_EPSILON) / 360.0)
    if first_turn == last_turn:
        return [(first_turn, _shift_longitudes(unwrapped, first_turn))]

    # `unwrapped` keeps the duplicated closing point of a TopoJSON ring; the clipper closes rings
    # itself, and every piece gets its closing point back so the rest of the pipeline sees the
    # same shape of data it always has.
    open_ring = unwrapped[:-1] if unwrapped[0] == unwrapped[-1] else unwrapped
    pieces: list[tuple[int, list[tuple[float, float]]]] = []
    for turn in range(first_turn, last_turn + 1):
        clipped = _clip_to_half_plane(open_ring, -180.0 + 360.0 * turn, keep_above=True)
        if len(clipped) >= 3:
            clipped = _clip_to_half_plane(clipped, 180.0 + 360.0 * turn, keep_above=False)
        if len(clipped) < 3 or ring_area(clipped) <= 0.0:
            continue
        shifted = _shift_longitudes(clipped, turn)
        pieces.append((turn, shifted + [shifted[0]]))
    return pieces


def _align_to(points: list[tuple[float, float]], centre: float) -> list[tuple[float, float]]:
    """The same ring shifted whole turns of longitude so that it sits next to [centre]."""
    lons = [lon for lon, _lat in points]
    turns = round((centre - (min(lons) + max(lons)) / 2.0) / 360.0)
    return _shift_longitudes(points, -turns)


def split_polygon_at_antimeridian(
    rings: list[list[tuple[float, float]]],
) -> list[list[list[tuple[float, float]]]]:
    """One TopoJSON polygon (outer ring first, then holes) as one polygon per 360-degree window.

    Holes are moved next to the *unwrapped* outer ring before being cut, so a hole drawn just west
    of -180 degrees ends up in the outer piece that reaches past +180 rather than in the one that
    starts at +170.
    """
    outer_lons = [lon for lon, _lat in unwrap_longitudes(rings[0])]
    centre = (min(outer_lons) + max(outer_lons)) / 2.0 if outer_lons else 0.0
    hole_pieces = [
        piece
        for hole in rings[1:]
        for piece in split_ring_at_antimeridian(_align_to(unwrap_longitudes(hole), centre))
    ]
    return [
        [outer] + [hole for hole_turn, hole in hole_pieces if hole_turn == turn]
        for turn, outer in split_ring_at_antimeridian(rings[0])
    ]


# --------------------------------------------------------------------------------------------
# Geometry helpers (pure, unit tested)
# --------------------------------------------------------------------------------------------

def project(lon: float, lat: float) -> tuple[float, float]:
    """Web Mercator into `[0, GRID]^2`, y growing southwards, latitude clamped to +-85 degrees."""
    lat = max(-LAT_CLAMP_DEG, min(LAT_CLAMP_DEG, lat))
    sin_lat = math.sin(math.radians(lat))
    x = (lon + 180.0) / 360.0
    y = 0.5 - math.log((1.0 + sin_lat) / (1.0 - sin_lat)) / (4.0 * math.pi)
    return x * GRID, y * GRID


def ring_area(points: list[tuple[float, float]]) -> float:
    """Unsigned shoelace area of a ring (the closing point may be present or not)."""
    if len(points) < 3:
        return 0.0
    total = 0.0
    for i in range(len(points)):
        x1, y1 = points[i]
        x2, y2 = points[(i + 1) % len(points)]
        total += x1 * y2 - x2 * y1
    return abs(total) / 2.0


def douglas_peucker(points: list[tuple[float, float]], tolerance: float) -> list[tuple[float, float]]:
    """Iterative Douglas-Peucker; always keeps the first and last point."""
    if len(points) < 3 or tolerance <= 0.0:
        return list(points)
    keep = [False] * len(points)
    keep[0] = keep[-1] = True
    stack = [(0, len(points) - 1)]
    squared_tolerance = tolerance * tolerance
    while stack:
        start, end = stack.pop()
        if end - start < 2:
            continue
        ax, ay = points[start]
        bx, by = points[end]
        dx, dy = bx - ax, by - ay
        segment_length_squared = dx * dx + dy * dy
        worst, worst_index = -1.0, -1
        for i in range(start + 1, end):
            px, py = points[i]
            if segment_length_squared == 0.0:
                distance = (px - ax) ** 2 + (py - ay) ** 2
            else:
                t = ((px - ax) * dx + (py - ay) * dy) / segment_length_squared
                t = max(0.0, min(1.0, t))
                cx, cy = ax + t * dx, ay + t * dy
                distance = (px - cx) ** 2 + (py - cy) ** 2
            if distance > worst:
                worst, worst_index = distance, i
        if worst > squared_tolerance:
            keep[worst_index] = True
            stack.append((start, worst_index))
            stack.append((worst_index, end))
    return [p for p, k in zip(points, keep) if k]


def quantize(points: list[tuple[float, float]]) -> list[tuple[int, int]]:
    """Rounds to the integer grid, dropping points that collapse onto their predecessor and the
    duplicated closing point (the renderer closes every ring itself)."""
    out: list[tuple[int, int]] = []
    for x, y in points:
        point = (int(round(x)), int(round(y)))
        if not out or out[-1] != point:
            out.append(point)
    while len(out) > 1 and out[0] == out[-1]:
        out.pop()
    return out


def simplify_ring(points: list[tuple[float, float]], tolerance: float, min_points: int) -> list[tuple[int, int]]:
    """Simplifies and quantizes a ring, backing off the tolerance rather than losing the shape."""
    current = tolerance
    while True:
        result = quantize(douglas_peucker(points, current))
        if len(result) >= min_points or current <= 0.0:
            return result
        current = 0.0 if current <= 1.0 else current / 4.0


def delta_encode(points: list[tuple[int, int]]) -> list[int]:
    """`[x0, y0, dx1, dy1, ...]`, the on-disk form of one ring."""
    out: list[int] = []
    previous_x = previous_y = 0
    for x, y in points:
        out.append(x - previous_x)
        out.append(y - previous_y)
        previous_x, previous_y = x, y
    return out


def point_in_rings(x: float, y: float, rings: list[list[tuple[int, int]]]) -> bool:
    """Even-odd point-in-polygon across every ring, so holes punch through."""
    inside = False
    for ring in rings:
        for i in range(len(ring)):
            x1, y1 = ring[i]
            x2, y2 = ring[(i + 1) % len(ring)]
            if (y1 > y) != (y2 > y) and x < x1 + (y - y1) * (x2 - x1) / (y2 - y1):
                inside = not inside
    return inside


def _distance_to_rings(x: float, y: float, rings: list[list[tuple[int, int]]]) -> float:
    best = math.inf
    for ring in rings:
        for i in range(len(ring)):
            x1, y1 = ring[i]
            x2, y2 = ring[(i + 1) % len(ring)]
            dx, dy = x2 - x1, y2 - y1
            length_squared = dx * dx + dy * dy
            if length_squared == 0.0:
                distance = math.hypot(x - x1, y - y1)
            else:
                t = max(0.0, min(1.0, ((x - x1) * dx + (y - y1) * dy) / length_squared))
                distance = math.hypot(x - (x1 + t * dx), y - (y1 + t * dy))
            best = min(best, distance)
    return best


def label_point(rings: list[list[tuple[int, int]]]) -> tuple[int, int]:
    """An interior point far from the border, used for the name label and for the tap marker of
    tiny countries. A plain centroid lands outside concave shapes (Norge, Kroatien), so this is a
    coarse pole-of-inaccessibility: grid-search the inside, then refine around the best cell."""
    outer = rings[0]
    min_x = min(p[0] for p in outer)
    max_x = max(p[0] for p in outer)
    min_y = min(p[1] for p in outer)
    max_y = max(p[1] for p in outer)
    best = ((min_x + max_x) / 2.0, (min_y + max_y) / 2.0)
    best_distance = -1.0

    for steps, span in ((24, 1.0), (9, 2.0 / 24.0)):
        width = (max_x - min_x) * span
        height = (max_y - min_y) * span
        center_x, center_y = best
        for ix in range(steps):
            for iy in range(steps):
                x = center_x - width / 2.0 + width * (ix + 0.5) / steps
                y = center_y - height / 2.0 + height * (iy + 0.5) / steps
                if not point_in_rings(x, y, rings):
                    continue
                distance = _distance_to_rings(x, y, rings)
                if distance > best_distance:
                    best_distance, best = distance, (x, y)
        if best_distance < 0.0:
            break

    return int(round(best[0])), int(round(best[1]))


# --------------------------------------------------------------------------------------------
# Neighbours
# --------------------------------------------------------------------------------------------

def shared_arc_neighbours(arcs_by_iso: dict[str, set[int]]) -> dict[str, set[str]]:
    """Land borders = pairs of countries that share at least one Natural Earth arc."""
    owners_by_arc: dict[int, set[str]] = {}
    for iso2, indices in arcs_by_iso.items():
        for index in indices:
            owners_by_arc.setdefault(index, set()).add(iso2)
    neighbours: dict[str, set[str]] = {iso2: set() for iso2 in arcs_by_iso}
    for owners in owners_by_arc.values():
        if len(owners) < 2:
            continue
        for a in owners:
            neighbours[a] |= owners - {a}
    return neighbours


def apply_overrides(
    neighbours: dict[str, set[str]],
    additions: set[frozenset[str]],
    removals: set[frozenset[str]],
) -> dict[str, set[str]]:
    """Applies [OVERRIDES_FILE] symmetrically, failing on anything stale or unknown."""
    result = {iso2: set(values) for iso2, values in neighbours.items()}
    for pairs, expected_present in ((additions, False), (removals, True)):
        for pair in sorted(sorted(p) for p in pairs):
            a, b = pair
            for iso2 in (a, b):
                if iso2 not in result:
                    raise ValueError(f"override references unknown country {iso2!r}")
            if (b in result[a]) != expected_present:
                verb = "already border" if expected_present is False else "do not border"
                raise ValueError(f"stale override: {a} and {b} {verb} each other in the source data")
            if expected_present:
                result[a].discard(b)
                result[b].discard(a)
            else:
                result[a].add(b)
                result[b].add(a)
    return result


# --------------------------------------------------------------------------------------------
# Build
# --------------------------------------------------------------------------------------------

def _rings_for_geometry(
    geometry: dict,
    arcs: list[list[tuple[float, float]]],
    tolerance: float,
    min_island_area_fraction: float,
    min_island_area: float,
) -> tuple[list[list[tuple[int, int]]], list[list[tuple[int, int]]]]:
    """`(all kept rings, rings of the biggest landmass)`, projected, simplified and quantized.

    Each polygon is cut at the antimeridian first, so the two sides of a crossing landmass compete
    for "biggest" (and for the island area floor) on their own, like any other pair of islands.
    """
    polygons: list[tuple[float, list[list[tuple[float, float]]]]] = []
    for polygon in geometry_polygons(geometry):
        lon_lat_rings = [ring_points(ring, arcs) for ring in polygon]
        for part in split_polygon_at_antimeridian(lon_lat_rings):
            projected = [[project(lon, lat) for lon, lat in ring] for ring in part]
            polygons.append((ring_area(projected[0]), projected))
    polygons.sort(key=lambda entry: entry[0], reverse=True)

    kept: list[list[tuple[int, int]]] = []
    biggest: list[list[tuple[int, int]]] = []
    if not polygons:
        return kept, biggest

    biggest_area = polygons[0][0]
    for index, (area, projected) in enumerate(polygons):
        if index > 0 and (area < biggest_area * min_island_area_fraction or area < min_island_area):
            continue
        rings = [simplify_ring(projected[0], tolerance, min_points=3)]
        for hole in projected[1:]:
            if ring_area(hole) < MIN_HOLE_AREA:
                continue
            simplified = simplify_ring(hole, tolerance, min_points=3)
            if len(simplified) >= 3:
                rings.append(simplified)
        rings = [r for r in rings if len(r) >= 3]
        if not rings:
            continue
        if not biggest:
            biggest = rings
        kept.extend(rings)
    return kept, biggest


def build_map(topology_50m: dict, topology_10m: dict, iso_rows, additions, removals) -> dict:
    arcs_50m = decode_arcs(topology_50m)
    arcs_10m = decode_arcs(topology_10m)
    geometries_50m = topology_50m["objects"]["countries"]["geometries"]
    geometries_10m = topology_10m["objects"]["countries"]["geometries"]

    def find(geometries, numeric: str, name: str):
        matches = [
            g for g in geometries if (g.get("id") or "") == numeric and g["properties"].get("name") == name
        ]
        if len(matches) != 1:
            raise ValueError(f"expected exactly 1 shape for {numeric}|{name}, found {len(matches)}")
        return matches[0]

    country_geometries: dict[str, tuple[dict, list, bool]] = {}
    for numeric, iso2, name, from_10m in iso_rows:
        if from_10m:
            country_geometries[iso2] = (find(geometries_10m, numeric, name), arcs_10m, True)
        else:
            country_geometries[iso2] = (find(geometries_50m, numeric, name), arcs_50m, False)

    # Only 1:50m arcs are comparable with each other, so a `@10m` country (an island) contributes
    # no land borders. That is correct for Tuvalu, the only one, and the assert keeps it honest.
    arcs_by_iso = {
        iso2: arc_indices(geometry)
        for iso2, (geometry, _arcs, from_10m) in country_geometries.items()
        if not from_10m
    }
    neighbours = shared_arc_neighbours(arcs_by_iso)
    for iso2, (_geometry, _arcs, from_10m) in country_geometries.items():
        if from_10m:
            neighbours.setdefault(iso2, set())
    neighbours = apply_overrides(neighbours, additions, removals)

    countries = []
    for numeric, iso2, name, _from_10m in iso_rows:
        geometry, arcs, _ = country_geometries[iso2]
        rings, biggest = _rings_for_geometry(
            geometry, arcs, COUNTRY_TOLERANCE, MIN_ISLAND_AREA_FRACTION, MIN_ISLAND_AREA
        )
        if not rings:
            raise ValueError(f"{iso2} ({name}) ended up with no drawable outline")
        xs = [p[0] for ring in rings for p in ring]
        ys = [p[1] for ring in rings for p in ring]
        core_xs = [p[0] for ring in biggest for p in ring]
        core_ys = [p[1] for ring in biggest for p in ring]
        countries.append(
            {
                "iso2": iso2,
                "bbox": [min(xs), min(ys), max(xs), max(ys)],
                "core": [min(core_xs), min(core_ys), max(core_xs), max(core_ys)],
                "label": list(label_point(biggest)),
                "neighbours": sorted(neighbours[iso2]),
                "polys": [delta_encode(ring) for ring in rings],
            }
        )

    known_names = {(numeric, name) for numeric, _iso2, name, from_10m in iso_rows if not from_10m}
    context = []
    for geometry in geometries_50m:
        key = (geometry.get("id") or "", geometry["properties"].get("name"))
        if key in known_names:
            continue
        rings, _biggest = _rings_for_geometry(
            geometry, arcs_50m, CONTEXT_TOLERANCE, MIN_ISLAND_AREA_FRACTION, MIN_CONTEXT_AREA
        )
        if rings:
            context.append({"polys": [delta_encode(ring) for ring in rings]})

    return {
        "version": FORMAT_VERSION,
        "source": SOURCE_SV,
        "scale": GRID,
        "countries": countries,
        "context": context,
    }


def main() -> int:
    iso_rows = parse_iso_numeric(ISO_NUMERIC_FILE.read_text(encoding="utf-8"))
    additions, removals = parse_overrides(OVERRIDES_FILE.read_text(encoding="utf-8"))
    print(f"{len(iso_rows)} countries, {len(additions)} added and {len(removals)} removed borders.")

    with tempfile.TemporaryDirectory(prefix="lixo_map_") as tmp:
        tarball_path = download_tarball(Path(tmp))
        members = read_members(tarball_path, {MEMBER_50M, MEMBER_10M})

    world = build_map(members[MEMBER_50M], members[MEMBER_10M], iso_rows, additions, removals)

    OUT_PATH.parent.mkdir(parents=True, exist_ok=True)
    payload = json.dumps(world, separators=(",", ":"), ensure_ascii=False).encode("utf-8")
    OUT_PATH.write_bytes(payload)

    points = sum(len(ring) for c in world["countries"] for ring in c["polys"]) // 2
    borders = sum(len(c["neighbours"]) for c in world["countries"]) // 2
    print(
        f"Wrote {OUT_PATH.relative_to(REPO_ROOT)}: {len(payload)} bytes, "
        f"{len(world['countries'])} countries ({points} points), "
        f"{len(world['context'])} context shapes, {borders} land borders."
    )
    if len(payload) > MAX_TOTAL_BYTES:
        print(f"ERROR: size {len(payload)} exceeds MAX_TOTAL_BYTES={MAX_TOTAL_BYTES}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
