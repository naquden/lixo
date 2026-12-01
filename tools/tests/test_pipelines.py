import copy
import hashlib
import json
import re
import tempfile
import unittest
from pathlib import Path
from unittest import mock

from tools.content_pipeline.upload_content import validate_bundle
from tools.item_pipeline.generate_wardrobe_items import (
    ACHIEVEMENT_REWARDS,
    EPIC_ACCENT_GOLD,
    EPIC_ACCENT_SILVER,
    HANDMADE_ITEM_IDS,
    LEGENDARY_COLORWAYS,
    RARITIES,
    SLOTS,
    bundled_item_ids,
    generate_catalog,
    slug_key,
)

REPO_ROOT = Path(__file__).resolve().parents[2]

SEED_BUNDLE_PATH = (
    Path(__file__).resolve().parents[2]
    / "composeApp/src/commonMain/composeResources/files/seed_campaign_content.json"
)


def load_seed_bundle() -> dict:
    # The bundled JSON is the source of truth for curriculum content (the generator script was removed).
    return json.loads(SEED_BUNDLE_PATH.read_text(encoding="utf-8"))


def math_levels_by_index(bundle: dict) -> dict:
    math_levels = sorted(
        (lvl for lvl in bundle["levels"] if lvl["subject"] == "MATH"), key=lambda lvl: lvl["order"]
    )
    return {n: lvl for n, lvl in enumerate(math_levels, start=1)}


def math_problems_for_index(bundle: dict, n: int) -> list:
    tasks_by_id = {t["id"]: t for t in bundle["tasks"]}
    return tasks_by_id[math_levels_by_index(bundle)[n]["taskId"]]["mathProblems"]


class LixoPipelineAndSpecificationTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls) -> None:
        cls.repo_root = Path(__file__).resolve().parents[2]

    def test_seed_bundle_passes_all_mvp_constraints(self) -> None:
        bundle = load_seed_bundle()
        self.assertEqual(len(bundle["levels"]), 160)
        self.assertEqual(len(bundle["tasks"]), 160)
        self.assertEqual(sorted(lvl["order"] for lvl in bundle["levels"]), list(range(1, 161)))
        self.assertGreaterEqual(len(bundle["wardrobeItems"]), 100)
        task_ids = {t["id"] for t in bundle["tasks"]}
        for lvl in bundle["levels"]:
            self.assertIn(lvl["taskId"], task_ids)
        riddarvagn = next(d for d in bundle["dictionary"] if d["wordNormalized"] == "riddarvagn")
        self.assertEqual(riddarvagn["syllables"], "rid-dar-vagn")

    def test_seed_bundle_tasks_have_no_reward_item_id(self) -> None:
        bundle = load_seed_bundle()
        for t in bundle["tasks"]:
            self.assertNotIn("rewardItemId", t)
        self.assertEqual(validate_bundle(bundle), [])

    def test_validate_bundle_rejects_task_with_reward_item_id(self) -> None:
        bundle = copy.deepcopy(load_seed_bundle())
        bundle["tasks"][0]["rewardItemId"] = "item_hat_2"
        errors = validate_bundle(bundle)
        matching = [e for e in errors if bundle["tasks"][0]["id"] in e and "rewardItemId" in e]
        self.assertEqual(len(matching), 1)

    def test_swedish_stories_are_unique_and_progress_in_difficulty(self) -> None:
        bundle = load_seed_bundle()
        tasks_by_id = {t["id"]: t for t in bundle["tasks"]}
        sv_levels = sorted(
            (lvl for lvl in bundle["levels"] if lvl["subject"] == "SWEDISH"), key=lambda lvl: lvl["order"]
        )
        self.assertEqual(len(sv_levels), 40)
        texts = [tasks_by_id[lvl["taskId"]]["textContent"] for lvl in sv_levels]
        self.assertEqual(len(set(texts)), 40, "Every Swedish level must have its own story")

        def avg_words_per_sentence(course_id: str) -> float:
            course_texts = [
                tasks_by_id[lvl["taskId"]]["textContent"] for lvl in sv_levels if lvl["courseId"] == course_id
            ]
            words = sum(len(re.findall(r"\w+", t)) for t in course_texts)
            sentences = sum(len([s for s in re.split(r"[.!?]+", t) if re.search(r"\w", s)]) for t in course_texts)
            return words / sentences

        sv1, sv2, sv3 = (avg_words_per_sentence(c) for c in ("course_sv_1", "course_sv_2", "course_sv_3"))
        self.assertLess(sv1, sv2)
        self.assertLess(sv2, sv3)

    def test_math_parity_fixture(self) -> None:
        bundle = load_seed_bundle()
        by_index = math_levels_by_index(bundle)
        self.assertEqual(len(by_index), 100)
        self.assertEqual(by_index[1]["order"], 2)
        self.assertEqual(by_index[31]["order"], 76)
        self.assertEqual(by_index[40]["order"], 98)
        self.assertEqual(by_index[41]["order"], 101)
        self.assertEqual(by_index[92]["order"], 152)
        self.assertEqual(by_index[100]["order"], 160)

        n1_prompts = [
            "Vad blir 1 + 1?",
            "Vad blir 1 + 2?",
            "Vad blir 2 + 1?",
            "Vad blir 1 + 3?",
            "Vad blir 3 + 1?",
            "Vad blir 1 + 4?",
        ]
        n1_choices = [
            ["1", "3", "2", "4"],
            ["2", "4", "5", "3"],
            ["3", "2", "4", "5"],
            ["3", "4", "5", "6"],
            ["3", "5", "4", "6"],
            ["4", "6", "7", "5"],
        ]
        n1_problems = math_problems_for_index(bundle, 1)
        self.assertEqual([p["promptSv"] for p in n1_problems], n1_prompts)
        self.assertEqual([p["choices"] for p in n1_problems], n1_choices)

        n31_prompts = [
            "Vad blir 2 - 1?",
            "Vad blir 3 - 1?",
            "Timvisaren pekar rakt på 3 och minutvisaren pekar rakt upp på 12. Vad är klockan?",
            "Timvisaren pekar rakt på 4 och minutvisaren pekar rakt upp på 12. Vad är klockan?",
            "Timvisaren pekar rakt på 5 och minutvisaren pekar rakt upp på 12. Vad är klockan?",
            "Timvisaren pekar rakt på 6 och minutvisaren pekar rakt upp på 12. Vad är klockan?",
            "Timvisaren pekar rakt på 7 och minutvisaren pekar rakt upp på 12. Vad är klockan?",
            "Timvisaren pekar rakt på 8 och minutvisaren pekar rakt upp på 12. Vad är klockan?",
        ]
        n31_answers = ["1", "2", "03:00", "04:00", "05:00", "06:00", "07:00", "08:00"]
        n31_problems = math_problems_for_index(bundle, 31)
        self.assertEqual([p["promptSv"] for p in n31_problems], n31_prompts)
        self.assertEqual([p["correctAnswer"] for p in n31_problems], n31_answers)

        n92_prompts = [
            "Timvisaren är mellan 7 och 8, och minutvisaren pekar på 4. Vad är klockan?",
            "Timvisaren är mellan 10 och 11, och minutvisaren pekar på 7. Vad är klockan?",
            "Timvisaren är mellan 2 och 3, och minutvisaren pekar på 2. Vad är klockan?",
            "Timvisaren närmar sig 6 och minutvisaren pekar på 9. Vad är klockan?",
            "Timvisaren är mellan 8 och 9, och minutvisaren pekar på 1. Vad är klockan?",
            "Timvisaren är mellan 11 och 12, och minutvisaren pekar på 10. Vad är klockan?",
            "Timvisaren är mellan 3 och 4, och minutvisaren pekar på 5. Vad är klockan?",
            "Timvisaren är mellan 6 och 7, och minutvisaren pekar på 8. Vad är klockan?",
            "Timvisaren är strax efter 9 och minutvisaren pekar på 3. Vad är klockan?",
            "Timvisaren är mellan 12 och 1, och minutvisaren pekar på 11. Vad är klockan?",
        ]
        n92_answers = [
            "07:20", "10:35", "02:10", "05:45", "08:05",
            "11:50", "03:25", "06:40", "09:15", "12:55",
        ]
        n92_problems = math_problems_for_index(bundle, 92)
        self.assertEqual([p["promptSv"] for p in n92_problems], n92_prompts)
        self.assertEqual([p["correctAnswer"] for p in n92_problems], n92_answers)

    def test_math_constraints(self) -> None:
        bundle = load_seed_bundle()
        by_index = math_levels_by_index(bundle)
        self.assertEqual(len(by_index), 100)

        tasks_by_id = {t["id"]: t for t in bundle["tasks"]}
        types_seen = set()
        for n, lvl in by_index.items():
            mps = tasks_by_id[lvl["taskId"]]["mathProblems"]
            self.assertLessEqual(len(mps), 10)
            if n <= 5:
                self.assertEqual(len(mps), 6)
            positions = {mp["choices"].index(mp["correctAnswer"]) for mp in mps}
            self.assertGreater(len(positions), 1, f"n={n} choice position never varies")
            for mp in mps:
                types_seen.add(mp["type"].lower())
                self.assertIn(mp["correctAnswer"], mp["choices"])
                self.assertEqual(len(set(mp["choices"])), len(mp["choices"]))

        self.assertEqual(types_seen, {
            "addition", "subtraction", "ten_crossing", "clock", "money", "word_problem",
        })

    def test_swedish_strings_xml_and_firestore_rules_exist(self) -> None:
        strings_xml = (
            self.repo_root
            / "composeApp"
            / "src"
            / "commonMain"
            / "composeResources"
            / "values"
            / "strings.xml"
        )
        self.assertTrue(strings_xml.exists())
        content = strings_xml.read_text(encoding="utf-8")
        self.assertIn("Jag har läst klart", content)
        self.assertIn("Föräldravy", content)

        rules_file = self.repo_root / "firebase" / "firestore.rules"
        self.assertTrue(rules_file.exists())
        rules_text = rules_file.read_text(encoding="utf-8")
        self.assertIn("friend_cards", rules_text)
        self.assertNotIn("match /wardrobe/", rules_text)

    def test_firebase_project_id_configured_across_all_configs(self) -> None:
        firebaserc = json.loads((self.repo_root / ".firebaserc").read_text(encoding="utf-8"))
        self.assertEqual(firebaserc["projects"]["default"], "lixo-fd45d")

        firebase_json = json.loads((self.repo_root / "firebase.json").read_text(encoding="utf-8"))
        self.assertEqual(firebase_json["firestore"]["rules"], "firebase/firestore.rules")

        google_services = json.loads(
            (self.repo_root / "composeApp" / "google-services.json").read_text(encoding="utf-8")
        )
        self.assertEqual(google_services["project_info"]["project_id"], "lixo-fd45d")

        plist_text = (self.repo_root / "iosApp" / "GoogleService-Info.plist").read_text(encoding="utf-8")
        self.assertIn("<string>lixo-fd45d</string>", plist_text)


class WardrobeItemGeneratorTests(unittest.TestCase):
    def test_deterministic_with_fixed_seed(self) -> None:
        catalog_a = generate_catalog(per_slot=64, seed=42)
        catalog_b = generate_catalog(per_slot=64, seed=42)
        self.assertEqual(catalog_a, catalog_b)

    def test_different_seed_changes_output(self) -> None:
        catalog_a = generate_catalog(per_slot=64, seed=42)
        catalog_b = generate_catalog(per_slot=64, seed=7)
        self.assertNotEqual(catalog_a, catalog_b)

    def test_per_slot_count_and_full_style_and_rarity_coverage(self) -> None:
        catalog = generate_catalog(per_slot=64, seed=42)
        self.assertEqual(len(SLOTS), 9)
        for slot in SLOTS:
            items = catalog[slot.slot_id]
            self.assertEqual(len(items), 64, f"slot {slot.slot_id} must have 64 items")

            styles_present = {i.style_index for i in items}
            self.assertEqual(styles_present, set(range(8)), f"slot {slot.slot_id} missing a style")

            rarities_present = {i.rarity for i in items}
            self.assertEqual(rarities_present, set(RARITIES), f"slot {slot.slot_id} missing a rarity")

    def test_rarity_split_is_approximately_40_25_17_12_6_with_at_least_one_each(self) -> None:
        catalog = generate_catalog(per_slot=64, seed=42)
        for slot in SLOTS:
            items = catalog[slot.slot_id]
            counts = {r: sum(1 for i in items if i.rarity == r) for r in RARITIES}
            for r in RARITIES:
                self.assertGreaterEqual(counts[r], 1, f"slot {slot.slot_id} rarity {r} must have >= 1 item")
            self.assertEqual(sum(counts.values()), 64)
            # Roughly matches the target split (40/25/17/12/6%).
            self.assertGreater(counts["COMMON"], counts["LEGENDARY"])
            self.assertGreaterEqual(counts["COMMON"], 20)
            self.assertLessEqual(counts["LEGENDARY"], 8)

    def test_no_duplicate_style_colorway_pattern_combo_within_slot(self) -> None:
        catalog = generate_catalog(per_slot=64, seed=42)
        for slot in SLOTS:
            items = catalog[slot.slot_id]
            combos = [(i.style_index, i.colorway_name, i.pattern) for i in items]
            self.assertEqual(len(combos), len(set(combos)), f"slot {slot.slot_id} has a duplicate combo")

    def test_no_duplicate_name_sv_within_slot(self) -> None:
        catalog = generate_catalog(per_slot=64, seed=42)
        for slot in SLOTS:
            items = catalog[slot.slot_id]
            names = [i.name_sv for i in items]
            self.assertEqual(
                len(names), len(set(names)), f"slot {slot.slot_id} has a duplicate nameSv"
            )

    def test_only_a_small_common_uncommon_subset_is_star_unlockable(self) -> None:
        # Only ~6 COMMON + ~2 UNCOMMON items per slot should star-unlock at all; every other
        # item (including all RARE/EPIC/LEGENDARY) must be unlockStarRequirement == 0, i.e. only
        # obtainable via level rewards, chests, or gifts -- otherwise the whole catalog
        # auto-unlocks once total stars is high enough.
        catalog = generate_catalog(per_slot=64, seed=42)
        for slot in SLOTS:
            items = catalog[slot.slot_id]
            star_unlockable = [i for i in items if i.unlock_star_requirement > 0]
            self.assertLessEqual(len(star_unlockable), 8, f"slot {slot.slot_id} has too many star-unlockable items")
            self.assertGreater(len(star_unlockable), 0, f"slot {slot.slot_id} has no star-unlockable items")
            for item in star_unlockable:
                self.assertIn(item.rarity, ("COMMON", "UNCOMMON"))
                self.assertIsNone(item.unlock_achievement_id)
            for item in items:
                if item.rarity in ("RARE", "EPIC", "LEGENDARY"):
                    self.assertEqual(item.unlock_star_requirement, 0)
            thresholds = sorted(i.unlock_star_requirement for i in star_unlockable)
            self.assertEqual(len(thresholds), len(set(thresholds)), f"slot {slot.slot_id} has duplicate star thresholds")
            self.assertLessEqual(thresholds[-1], 250)

    def test_star_unlock_thresholds_are_staggered_across_slots(self) -> None:
        # Different slots' lowest star-unlock threshold should not all coincide -- otherwise
        # every slot's first item would unlock on the exact same star count.
        catalog = generate_catalog(per_slot=64, seed=42)
        first_thresholds = set()
        for slot in SLOTS:
            items = catalog[slot.slot_id]
            star_unlockable = [i.unlock_star_requirement for i in items if i.unlock_star_requirement > 0]
            first_thresholds.add(min(star_unlockable))
        self.assertGreater(len(first_thresholds), 1, "all slots unlock their first item on the same star count")

    def test_star_unlock_thresholds_form_one_global_widening_curve(self) -> None:
        catalog = generate_catalog(per_slot=64, seed=42)
        all_items = [i for slot in SLOTS for i in catalog[slot.slot_id] if i.unlock_star_requirement > 0]
        all_items.sort(key=lambda i: i.unlock_star_requirement)

        self.assertEqual(len(all_items), 72)
        thresholds = [i.unlock_star_requirement for i in all_items]
        self.assertEqual(len(thresholds), len(set(thresholds)), "star thresholds must be unique")
        self.assertGreaterEqual(thresholds[0], 25)
        self.assertLessEqual(thresholds[-1], 250)

        for i in range(2, len(thresholds)):
            gap = thresholds[i] - thresholds[i - 1]
            prev_gap = thresholds[i - 1] - thresholds[i - 2]
            self.assertGreaterEqual(gap, prev_gap - 1, f"gap at index {i} must not shrink by more than 1")

        for i in range(1, len(all_items)):
            self.assertNotEqual(
                all_items[i].slot.slot_id,
                all_items[i - 1].slot.slot_id,
                "consecutive star unlocks must be different slots",
            )

        max_common = max(i.unlock_star_requirement for i in all_items if i.rarity == "COMMON")
        min_uncommon = min(i.unlock_star_requirement for i in all_items if i.rarity == "UNCOMMON")
        self.assertLess(max_common, min_uncommon)

    def test_item_ids_are_unique_and_follow_convention(self) -> None:
        catalog = generate_catalog(per_slot=64, seed=42)
        all_ids = [i.item_id for slot in SLOTS for i in catalog[slot.slot_id]]
        self.assertEqual(len(all_ids), len(set(all_ids)))
        handmade_ids = {
            "item_hat_starter_explorer",
            "item_hand_right_math_sword_1",
            "item_shoulders_back_sv_cape_1",
            "item_hat_weekly_hero",
            "item_armor_shirt_crystal_voice",
            "item_hand_right_clock_money",
        }
        self.assertFalse(handmade_ids & set(all_ids))
        for slot in SLOTS:
            for item in catalog[slot.slot_id]:
                style_key = slug_key(item.style_name)
                colorway_key = slug_key(item.colorway_name)
                self.assertRegex(style_key, r"^[a-z0-9]+$")
                self.assertRegex(colorway_key, r"^[a-z0-9]+$")
                self.assertEqual(item.item_id, f"item_{slot.slot_id}_{style_key}_{colorway_key}")
                self.assertEqual(item.mesh_node_name, f"{slot.socket_name}_{style_key}_{colorway_key}")

    def test_item_ids_are_stable_across_per_slot_changes(self) -> None:
        # Content-derived ids: the same (slot, style, colorway) item keeps its id regardless of
        # catalog size. per_slot must be >= 44 so every ACHIEVEMENT_REWARDS rarity (11 LEGENDARY)
        # still has an eligible item; smaller sizes make _assign_achievement_items raise.
        large = generate_catalog(per_slot=64, seed=42)
        for other_size in (48, 80):
            other = generate_catalog(per_slot=other_size, seed=42)
            shared = 0
            for slot in SLOTS:
                by_combo_other = {(i.style_name, i.colorway_name): i.item_id for i in other[slot.slot_id]}
                by_combo_large = {(i.style_name, i.colorway_name): i.item_id for i in large[slot.slot_id]}
                for combo, item_id in by_combo_other.items():
                    if combo in by_combo_large:
                        shared += 1
                        self.assertEqual(item_id, by_combo_large[combo], f"{combo} per_slot={other_size}")
            self.assertGreater(shared, 0, f"per_slot={other_size} shares no combos with 64")

    def test_slug_key(self) -> None:
        self.assertEqual(slug_key("Hög Hatt"), "hoghatt")
        self.assertEqual(slug_key("Tunika med Bälte"), "tunikamedbalte")
        self.assertEqual(slug_key("Komet-svans"), "kometsvans")
        self.assertEqual(slug_key("Isblå"), "isbla")
        self.assertEqual(slug_key("Krona"), "krona")

    def test_exactly_one_weekly_streak_set_piece_per_slot(self) -> None:
        catalog = generate_catalog(per_slot=64, seed=42)
        for slot in SLOTS:
            items = catalog[slot.slot_id]
            set_pieces = [i for i in items if i.is_weekly_streak_set_piece]
            self.assertEqual(len(set_pieces), 1, f"slot {slot.slot_id} must have exactly 1 set piece")
            self.assertEqual(set_pieces[0].rarity, "LEGENDARY")

    def test_achievement_items_reserved(self) -> None:
        catalog = generate_catalog(per_slot=64, seed=42)
        all_items = [i for slot in SLOTS for i in catalog[slot.slot_id]]

        self.assertEqual(len(ACHIEVEMENT_REWARDS), 44)
        ids_seen = [achievement_id for achievement_id, _rarity in ACHIEVEMENT_REWARDS]
        self.assertEqual(len(ids_seen), len(set(ids_seen)), "achievement ids must be unique")

        matched_slots = []
        for achievement_id, rarity in ACHIEVEMENT_REWARDS:
            matches = [i for i in all_items if i.unlock_achievement_id == achievement_id]
            self.assertEqual(len(matches), 1, f"expected exactly 1 item for {achievement_id}")
            item = matches[0]
            self.assertEqual(item.rarity, rarity)
            self.assertEqual(item.unlock_star_requirement, 0)
            self.assertFalse(item.is_weekly_streak_set_piece)
            matched_slots.append(item.slot.slot_id)

        reserved_count = len([i for i in all_items if i.unlock_achievement_id is not None])
        self.assertEqual(reserved_count, 44)

        star_ids = [achievement_id for achievement_id, _rarity in ACHIEVEMENT_REWARDS[:8]]
        self.assertEqual(
            star_ids,
            [f"ach_stars_{n}" for n in (20, 45, 75, 120, 175, 250, 350, 480)],
        )
        self.assertEqual(matched_slots[:8], [slot.slot_id for slot in SLOTS[:8]])

        for a, b in zip(matched_slots, matched_slots[1:]):
            self.assertNotEqual(a, b, "consecutive achievement rewards must be in different slots")

    def test_rejects_per_slot_smaller_than_rarity_count(self) -> None:
        with self.assertRaises(ValueError):
            generate_catalog(per_slot=3, seed=42)

    def test_ids_names_rarities_unchanged(self) -> None:
        # Plan 011 section 3: the visual ladder (pattern/ornament/secondary accent) must never
        # shift ids, names, rarities, star thresholds or achievement ids -- all new visual
        # randomness goes through a separate per-item rng, not the main per-slot rng.
        fixture_path = Path(__file__).resolve().parent / "fixtures" / "catalog_ids_v1.json"
        fixture = json.loads(fixture_path.read_text(encoding="utf-8"))

        catalog = generate_catalog(per_slot=64, seed=42)
        generated = sorted(
            (
                {
                    "id": i.item_id,
                    "nameSv": i.name_sv,
                    "rarity": i.rarity,
                    "unlockStarRequirement": i.unlock_star_requirement,
                    "unlockAchievementId": i.unlock_achievement_id,
                }
                for slot in SLOTS
                for i in catalog[slot.slot_id]
            ),
            key=lambda d: d["id"],
        )
        self.assertEqual(generated, fixture)

    def test_visual_ladder(self) -> None:
        catalog = generate_catalog(per_slot=64, seed=42)
        all_items = [i for slot in SLOTS for i in catalog[slot.slot_id]]
        epic_accents = set()

        for item in all_items:
            if item.rarity == "COMMON":
                self.assertEqual(item.pattern, "NONE")
                self.assertEqual(item.ornament, "NONE")
            elif item.rarity == "UNCOMMON":
                self.assertEqual(item.ornament, "TRIM")
                self.assertIn(item.pattern, {"NONE", "STRIPES", "DOTS"})
            elif item.rarity == "RARE":
                self.assertEqual(item.ornament, "GEM")
                self.assertNotEqual(item.pattern, "NONE")
            elif item.rarity == "EPIC":
                self.assertEqual(item.ornament, "GLOW")
                self.assertNotEqual(item.pattern, "NONE")
                self.assertIn(item.secondary_color_hex, {EPIC_ACCENT_GOLD, EPIC_ACCENT_SILVER})
                epic_accents.add(item.secondary_color_hex)
            else:  # LEGENDARY
                self.assertEqual(item.ornament, "SPARKLE")
                self.assertNotEqual(item.pattern, "NONE")
                self.assertIn(item.colorway_name, LEGENDARY_COLORWAYS)
                self.assertEqual(item.scale_multiplier, 1.15)

        self.assertEqual(epic_accents, {EPIC_ACCENT_GOLD, EPIC_ACCENT_SILVER})


class ContentPackPipelineTests(unittest.TestCase):
    """doc/plans/021-content-pack-authoring-pipeline.md."""

    @classmethod
    def setUpClass(cls) -> None:
        from tools.content_pipeline.pack import build_pack, gen_catalog, validate_pack
        from tools.content_pipeline.pack.templates.avatars import body as avatar_body
        from tools.content_pipeline.pack.templates.slots import SLOT_TEMPLATES

        cls.build_pack = build_pack
        cls.gen_catalog = gen_catalog
        cls.validate_pack = validate_pack
        cls.avatar_body = avatar_body
        cls.slot_templates = SLOT_TEMPLATES
        cls.pack_dir = REPO_ROOT / "tools" / "content_pipeline" / "pack"

    def test_build_is_deterministic(self) -> None:
        self.assertEqual(self.build_pack.build(1), self.build_pack.build(1))

    def test_every_template_passes_bounds_and_caps(self) -> None:
        for slot_id, styles in self.slot_templates.items():
            for style in styles:
                layers = style.layers({})
                self.assertLessEqual(len(layers), 24, f"{slot_id}:{style.key} has too many layers")
                pattern_clips = sum(1 for l in layers if l.get("patternClip"))
                self.assertEqual(
                    pattern_clips, 1, f"{slot_id}:{style.key} must have exactly one patternClip layer"
                )
                for layer in layers:
                    box = self.validate_pack.STANDARD_BONE_BOX[layer["bone"]]
                    errors = self.validate_pack.layer_errors(layer, box, allowed_roles=None)
                    self.assertEqual(errors, [], f"{slot_id}:{style.key}: {errors}")

        allowed_roles = self.validate_pack.AVATAR_PART_ROLES | self.validate_pack.AVATAR_PALETTE_ROLES
        for avatar in self.build_pack.build_avatars():
            effective_boxes = {
                bone: tuple(box["size"]) for bone, box in avatar.get("bones", {}).items()
            }
            for part in avatar["parts"]:
                self.assertLessEqual(len(part["layers"]), 24)
                for layer in part["layers"]:
                    bone = layer["bone"]
                    box = effective_boxes.get(bone, self.validate_pack.STANDARD_BONE_BOX[bone])
                    errors = self.validate_pack.layer_errors(layer, box, allowed_roles=allowed_roles)
                    self.assertEqual(errors, [], f"avatar {avatar['id']} part {part['part']}: {errors}")

    def test_avatars_pairwise_distinct(self) -> None:
        avatars = self.build_pack.build_avatars()
        for i in range(len(avatars)):
            for j in range(i + 1, len(avatars)):
                a, b = avatars[i], avatars[j]
                self.assertTrue(
                    (a["skinHex"], a["defaultTintHex"]) != (b["skinHex"], b["defaultTintHex"])
                    and a.get("bones", {}) != b.get("bones", {}),
                    f"{a['id']} and {b['id']} are not visually distinct",
                )

    def test_avatars_have_two_signature_parts(self) -> None:
        for avatar in self.build_pack.build_avatars():
            signature = [p for p in avatar["parts"] if p["part"] not in self.avatar_body.BODY_PART_NAMES]
            self.assertGreaterEqual(len(signature), 2, f"{avatar['id']} has too few signature parts")

    def test_bear_is_brown_with_round_belly_and_robot_has_mechanical_arms(self) -> None:
        avatars = {a["id"]: a for a in self.build_pack.build_avatars()}

        bear = avatars["avatar_bear"]
        self.assertEqual(bear["skinHex"], "#5D4037")
        self.assertEqual(bear["defaultTintHex"], "#6D4C41")
        bear_tw = bear["bones"]["TORSO"]["size"][0]
        bear_belly = next(p for p in bear["parts"] if p["part"] == "belly")
        torso_over_layers = [l for l in bear_belly["layers"] if l["z"] == "TORSO_OVER"]
        self.assertGreaterEqual(len(torso_over_layers), 1)
        min_x = min(self.validate_pack.path_bounds(l["d"])[0] for l in torso_over_layers)
        max_x = max(self.validate_pack.path_bounds(l["d"])[2] for l in torso_over_layers)
        self.assertLess(min_x, 0.0, "bear round belly must bulge past left torso edge on TORSO_OVER")
        self.assertGreater(max_x, bear_tw, "bear round belly must bulge past right torso edge on TORSO_OVER")

        robot = avatars["avatar_robot"]
        self.assertEqual(robot["defaultTintHex"], "#90A4AE")
        robot_parts = {p["part"]: p for p in robot["parts"]}
        self.assertIn("shoulder_bolts", robot_parts)
        joint_orders = [l.get("order", 0) for l in robot_parts["shoulder_bolts"]["layers"] if l["z"] == "ARM"]
        self.assertTrue(all(o >= 4 for o in joint_orders), "robot mechanical joints must draw above shirt sleeves")
        self.assertGreaterEqual(len(robot_parts["arms"]["layers"]), 2)
        self.assertGreaterEqual(len(robot_parts["hands"]["layers"]), 2)

    def test_built_avatars_validate(self) -> None:
        for avatar in self.build_pack.build_avatars():
            self.assertEqual(self.validate_pack.avatar_errors(avatar), [], avatar["id"])

    def test_tails_clear_left_arm(self) -> None:
        # doc/plans/029: `LayerGeometry.boneLayoutAu` puts the TAIL origin at x = torsoRight - 6,
        # while ARM_L starts at torsoRight and TAIL draws behind ARM. So a tail only shows past
        # the arm if its max x reaches past 6 + ARM_L width.
        ids = []
        for avatar in self.build_pack.build_avatars():
            tail_parts = [p for p in avatar["parts"] if p["part"] == "tail"]
            if not tail_parts:
                continue
            ids.append(avatar["id"])
            arm_w = avatar.get("bones", {}).get("ARM_L", {}).get(
                "size", self.validate_pack.STANDARD_BONE_BOX["ARM_L"]
            )[0]
            max_x = max(
                self.validate_pack.path_bounds(l["d"])[2]
                for part in tail_parts
                for l in part["layers"]
                if l["bone"] == "TAIL"
            )
            self.assertGreater(max_x, 6 + arm_w + 4, f"{avatar['id']} tail hidden behind ARM_L")
        self.assertEqual(
            sorted(ids),
            ["avatar_bear", "avatar_cat", "avatar_dog", "avatar_dragon", "avatar_fox", "avatar_owl", "avatar_unicorn"],
        )

    def test_body_parts_standard_matches_legacy(self) -> None:
        sizes = self.avatar_body.expand_bones({})
        parts = {p["part"]: p for p in self.avatar_body.body_parts(sizes)}
        self.assertEqual(parts["torso"]["layers"][0]["d"], "M 0 0 L 80 0 L 80 80 L 0 80 Z")
        self.assertEqual(parts["arms"]["layers"][0]["d"], "M 0 0 L 38 0 L 38 48 L 0 48 Z")
        self.assertEqual(parts["hands"]["layers"][0]["d"], "M 0 6 L 38 6 L 38 38 L 0 38 Z")
        self.assertEqual(parts["shoes"]["layers"][0]["d"], "M -3 62 L 43 62 L 43 80 L -3 80 Z")

        published = json.loads(
            (self.pack_dir / "published" / "pack_v1.json").read_text(encoding="utf-8")
        )
        legacy_cat = next(a for a in published["avatars"] if a["id"] == "avatar_cat")
        legacy_head = next(p for p in legacy_cat["parts"] if p["part"] == "head")
        self.assertEqual(parts["head"]["layers"][0]["d"], legacy_head["layers"][0]["d"])

    def test_avatar_palette_validation(self) -> None:
        avatars = self.build_pack.build_avatars()
        cat = next(a for a in avatars if a["id"] == "avatar_cat")

        no_palette = copy.deepcopy(cat)
        del no_palette["palette"]
        errors = self.validate_pack.avatar_errors(no_palette)
        self.assertTrue(any("fill.role not allowed" in e for e in errors), errors)

        bad_palette = copy.deepcopy(cat)
        bad_palette["palette"]["primary"] = "nope"
        errors = self.validate_pack.avatar_errors(bad_palette)
        self.assertTrue(any("palette.primary invalid" in e for e in errors), errors)

    def test_stability_against_published_v1(self) -> None:
        pack = json.loads(self.build_pack.build(4).decode("utf-8"))
        published_v1 = json.loads(
            (self.pack_dir / "published" / "pack_v1.json").read_text(encoding="utf-8")
        )
        self.assertEqual(
            self.validate_pack.stability_errors(pack, published_v1, allow_star_unlock_change=True), []
        )
        published_v3 = json.loads(
            (self.pack_dir / "published" / "pack_v3.json").read_text(encoding="utf-8")
        )
        self.assertEqual(self.validate_pack.stability_errors(pack, published_v3), [])

    def test_pack_ids_names_rarities_unchanged(self) -> None:
        catalog = generate_catalog(per_slot=64, seed=42)
        committed = json.loads((self.pack_dir / "catalog" / "generated.json").read_text(encoding="utf-8"))
        committed_by_id = {row["id"]: row for row in committed}

        ids_seen = set()
        for slot in SLOTS:
            for item in catalog[slot.slot_id]:
                row = committed_by_id.get(item.item_id)
                self.assertIsNotNone(row, f"missing committed row for {item.item_id}")
                self.assertEqual(row["rarity"], item.rarity)
                ids_seen.add(item.item_id)
        self.assertEqual(ids_seen, set(committed_by_id))

        strings = json.loads((self.pack_dir / "strings" / "generated.sv.json").read_text(encoding="utf-8"))
        for slot in SLOTS:
            for item in catalog[slot.slot_id]:
                self.assertEqual(strings[f"{item.item_id}.name"], item.name_sv)

        drop_rules = json.loads((self.pack_dir / "drop_rules.json").read_text(encoding="utf-8"))
        recomputed_star_unlocks = {
            (s["stars"], s["itemId"]) for s in self.gen_catalog._star_unlocks(catalog)
        }
        committed_star_unlocks = {(s["stars"], s["itemId"]) for s in drop_rules["starUnlocks"]}
        self.assertEqual(recomputed_star_unlocks, committed_star_unlocks)

        recomputed_achievements = self.gen_catalog._achievement_rewards(catalog)
        self.assertEqual(recomputed_achievements, drop_rules["achievementRewards"])

    def test_level_rewards_cover_1_to_160(self) -> None:
        drop_rules = json.loads((self.pack_dir / "drop_rules.json").read_text(encoding="utf-8"))
        level_rewards = drop_rules["levelRewards"]
        levels = sorted(r["level"] for r in level_rewards)
        self.assertEqual(levels, list(range(1, 161)))

        all_item_ids = {row["id"] for row in json.loads((self.pack_dir / "catalog" / "handmade.json").read_text(encoding="utf-8"))}
        all_item_ids |= {row["id"] for row in json.loads((self.pack_dir / "catalog" / "generated.json").read_text(encoding="utf-8"))}
        for r in level_rewards:
            self.assertIn(r["itemId"], all_item_ids)

        catalog = generate_catalog(per_slot=64, seed=42)
        self.assertEqual(level_rewards, self.gen_catalog.replay_level_rewards(catalog))

    def test_nickname_words_authored_and_built(self) -> None:
        """doc/plans/030 §3: the authored word lists are unique/non-blank/no-whitespace and end
        up verbatim in the built pack."""
        words = json.loads((self.pack_dir / "nickname_words.json").read_text(encoding="utf-8"))
        self.assertEqual(self.validate_pack.nickname_words_errors(words), [])
        for key in ("adjectives", "animals"):
            entries = words[key]
            self.assertGreaterEqual(len(entries), 1)
            self.assertLessEqual(len(entries), self.validate_pack.MAX_NICKNAME_WORDS)
            self.assertEqual(len(set(entries)), len(entries))
            for word in entries:
                self.assertNotIn(" ", word)
                self.assertTrue(word)
                self.assertEqual(word, word.strip())

        pack = json.loads(self.build_pack.build(1).decode("utf-8"))
        self.assertEqual(pack["nicknameWords"], words)

    def test_nickname_words_errors_catches_duplicates_blanks_and_too_many(self) -> None:
        self.assertEqual(
            self.validate_pack.nickname_words_errors({"adjectives": ["Modig"], "animals": ["Räv"]}), []
        )
        dup_errors = self.validate_pack.nickname_words_errors(
            {"adjectives": ["Modig", "Modig"], "animals": ["Räv"]}
        )
        self.assertTrue(any("duplicate" in e for e in dup_errors), dup_errors)

        blank_errors = self.validate_pack.nickname_words_errors(
            {"adjectives": ["Modig", ""], "animals": ["Räv"]}
        )
        self.assertTrue(any("blank" in e for e in blank_errors), blank_errors)

        whitespace_errors = self.validate_pack.nickname_words_errors(
            {"adjectives": ["Modig Modig"], "animals": ["Räv"]}
        )
        self.assertTrue(any("whitespace" in e for e in whitespace_errors), whitespace_errors)

        too_many = {"adjectives": [f"Ord{i}" for i in range(257)], "animals": ["Räv"]}
        too_many_errors = self.validate_pack.nickname_words_errors(too_many)
        self.assertTrue(any("more than" in e for e in too_many_errors), too_many_errors)

    def test_nickname_words_stability_diff_is_append_only(self) -> None:
        old = {"nicknameWords": {"adjectives": ["Modig", "Glad"], "animals": ["Räv", "Uggla"]}, "version": 1}

        appended = {"nicknameWords": {"adjectives": ["Modig", "Glad", "Snabb"], "animals": ["Räv", "Uggla"]}, "version": 2}
        self.assertEqual(self.validate_pack.stability_errors(appended, old), [])

        changed = {"nicknameWords": {"adjectives": ["Stolt", "Glad"], "animals": ["Räv", "Uggla"]}, "version": 2}
        errors = self.validate_pack.stability_errors(changed, old)
        self.assertTrue(any("adjectives[0] changed" in e for e in errors), errors)

        shrunk = {"nicknameWords": {"adjectives": ["Modig"], "animals": ["Räv", "Uggla"]}, "version": 2}
        errors = self.validate_pack.stability_errors(shrunk, old)
        self.assertTrue(any("shrank" in e for e in errors), errors)

    def test_stability_diff(self) -> None:
        pack = json.loads(self.build_pack.build(5).decode("utf-8"))
        baseline = copy.deepcopy(pack)
        baseline["version"] = 4

        self.assertEqual(self.validate_pack.stability_errors(pack, baseline), [])

        removed = copy.deepcopy(pack)
        removed["items"] = removed["items"][1:]
        errors = self.validate_pack.stability_errors(removed, baseline)
        self.assertTrue(any("removed item id" in e for e in errors))

        changed_reward = copy.deepcopy(pack)
        changed_reward["dropRules"]["levelRewards"][0] = {
            "level": changed_reward["dropRules"]["levelRewards"][0]["level"],
            "itemId": "item_hat_starter_explorer"
            if changed_reward["dropRules"]["levelRewards"][0]["itemId"] != "item_hat_starter_explorer"
            else pack["items"][-1]["id"],
        }
        errors = self.validate_pack.stability_errors(changed_reward, baseline)
        self.assertTrue(any("levelRewards" in e for e in errors))

        changed_slot = copy.deepcopy(pack)
        changed_slot["items"][0] = dict(changed_slot["items"][0])
        changed_slot["items"][0]["slot"] = "tail" if changed_slot["items"][0]["slot"] != "tail" else "hat"
        errors = self.validate_pack.stability_errors(changed_slot, baseline)
        self.assertTrue(any("slot changed" in e for e in errors))

        same_version = copy.deepcopy(pack)
        same_version["version"] = baseline["version"]
        errors = self.validate_pack.stability_errors(same_version, baseline)
        self.assertTrue(any("not greater than" in e for e in errors))

    def test_bundled_snapshot_up_to_date(self) -> None:
        bundled_path = (
            REPO_ROOT
            / "composeApp"
            / "src"
            / "commonMain"
            / "composeResources"
            / "files"
            / "content_pack.json"
        )
        bundled_bytes = bundled_path.read_bytes()
        bundled = json.loads(bundled_bytes.decode("utf-8"))
        fresh = self.build_pack.build(bundled["version"], bundled.get("publishedAt", ""))
        self.assertEqual(bundled_bytes, fresh)

        fixture_path = REPO_ROOT / "tools" / "tests" / "fixtures" / "mini_pack.json"
        fixture = json.loads(fixture_path.read_bytes().decode("utf-8"))
        self.assertEqual(fixture, self.build_pack.mini_pack(bundled))

    def test_bundled_pack_validates(self) -> None:
        bundled_path = (
            REPO_ROOT
            / "composeApp"
            / "src"
            / "commonMain"
            / "composeResources"
            / "files"
            / "content_pack.json"
        )
        pack = json.loads(bundled_path.read_text(encoding="utf-8"))
        self.assertEqual(self.validate_pack.validate(pack), [])

    def test_handmade_json_ids_match(self) -> None:
        handmade = json.loads((self.pack_dir / "catalog" / "handmade.json").read_text(encoding="utf-8"))
        ids = {row["id"] for row in handmade}
        self.assertEqual(ids, set(HANDMADE_ITEM_IDS))

    def test_jul_2026_event_in_bundled_pack(self) -> None:
        bundled_path = (
            REPO_ROOT
            / "composeApp"
            / "src"
            / "commonMain"
            / "composeResources"
            / "files"
            / "content_pack.json"
        )
        pack = json.loads(bundled_path.read_text(encoding="utf-8"))

        self.assertEqual(len(pack["events"]), 1)
        event = pack["events"][0]
        self.assertEqual(event["id"], "event_jul_2026")
        self.assertEqual(len(event["itemIds"]), 21)

        items_by_id = {item["id"]: item for item in pack["items"]}
        for item_id in event["itemIds"]:
            item = items_by_id[item_id]
            self.assertEqual(item["pool"], "event")
            self.assertEqual(item["eventId"], "event_jul_2026")

        sv = pack["strings"]["sv"]
        self.assertEqual(sv[event["banner"]["titleKey"]], "God Jul!")
        for item_id in event["itemIds"]:
            self.assertIn(items_by_id[item_id]["nameKey"], sv)

        self.assertEqual(self.validate_pack.validate(pack), [])

    def test_geography_items_in_bundled_pack(self) -> None:
        bundled_path = (
            REPO_ROOT
            / "composeApp"
            / "src"
            / "commonMain"
            / "composeResources"
            / "files"
            / "content_pack.json"
        )
        pack = json.loads(bundled_path.read_text(encoding="utf-8"))

        expected_rarities = {
            "item_hand_right_geo_sverigeflagga": "COMMON",
            "item_hand_left_geo_norgeflagga": "COMMON",
            "item_hat_geo_upptackarhatt": "UNCOMMON",
            "item_shoulders_back_geo_resryggsack": "UNCOMMON",
            "item_shoulders_back_geo_nordenmantel": "RARE",
            "item_hand_left_geo_kompass": "RARE",
            "item_armor_shirt_geo_flaggtroja": "EPIC",
            "item_hand_right_geo_jordglob": "LEGENDARY",
        }
        items_by_id = {item["id"]: item for item in pack["items"]}
        for item_id, rarity in expected_rarities.items():
            self.assertIn(item_id, items_by_id)
            item = items_by_id[item_id]
            self.assertEqual(item["pool"], "achievement")
            self.assertEqual(item["subjectTheme"], "GEOGRAPHY")
            self.assertEqual(item["rarity"], rarity)

        rewards = pack["dropRules"]["achievementRewards"]
        expected_rewards = {
            "ach_explore_world_1": "item_hand_right_geo_sverigeflagga",
            "ach_explore_world_3": "item_hand_left_geo_norgeflagga",
            "ach_explore_world_6": "item_hat_geo_upptackarhatt",
            "ach_explore_world_10": "item_shoulders_back_geo_resryggsack",
            "ach_explore_world_15": "item_shoulders_back_geo_nordenmantel",
            "ach_explore_world_20": "item_hand_left_geo_kompass",
            "ach_explore_world_25": "item_armor_shirt_geo_flaggtroja",
            "ach_explore_world_30": "item_hand_right_geo_jordglob",
        }
        for ach_id, item_id in expected_rewards.items():
            self.assertEqual(rewards.get(ach_id), item_id)

        sv = pack["strings"]["sv"]
        for item_id in expected_rarities:
            item = items_by_id[item_id]
            self.assertIn(item["nameKey"], sv)
            self.assertIn(item["descKey"], sv)

        jul_items = [i for i in pack["items"] if i.get("eventId") == "event_jul_2026"]
        jul_indices = [pack["items"].index(i) for i in jul_items]
        geo_indices = [pack["items"].index(items_by_id[item_id]) for item_id in expected_rarities]
        self.assertTrue(max(jul_indices) < min(geo_indices))

        self.assertEqual(self.validate_pack.validate(pack), [])

    def test_mythic_map_mastery_sets_in_bundled_pack(self) -> None:
        """doc/plans/078: MYTHIC rarity, 4 maps x 10 slots of placeholder mastery_set items."""
        bundled_path = (
            REPO_ROOT / "composeApp" / "src" / "commonMain" / "composeResources" / "files" / "content_pack.json"
        )
        pack = json.loads(bundled_path.read_text(encoding="utf-8"))
        self.assertIn("MYTHIC", self.validate_pack.RARITIES)
        self.assertGreater(pack["dropRules"]["rarityWeights"]["MYTHIC"], 0)

        sets = pack["dropRules"]["masterySetItemIds"]
        self.assertEqual(set(sets), {"SWEDISH", "MATH", "ENGLISH", "GEOGRAPHY"})
        items_by_id = {item["id"]: item for item in pack["items"]}
        sv = pack["strings"]["sv"]
        for subject, ids in sets.items():
            self.assertEqual(len(ids), 10)
            self.assertEqual({items_by_id[i]["slot"] for i in ids}, set(self.validate_pack.EQUIPMENT_SLOTS))
            for item_id in ids:
                item = items_by_id[item_id]
                self.assertEqual(item["rarity"], "MYTHIC")
                self.assertEqual(item["pool"], "mastery_set")
                self.assertEqual(item["subjectTheme"], subject)
                self.assertIn(item["nameKey"], sv)
                self.assertIn(item["descKey"], sv)
        mythic_ids = {i["id"] for i in pack["items"] if i["rarity"] == "MYTHIC"}
        self.assertEqual(mythic_ids, {i for ids in sets.values() for i in ids})
        self.assertEqual(len(mythic_ids), 40)
        self.assertEqual(self.validate_pack.validate(pack), [])

        # Mythic items sit after every older catalog file (append-only index order).
        first_mythic = min(pack["items"].index(items_by_id[i]) for i in mythic_ids)
        last_face = max(i for i, item in enumerate(pack["items"]) if item["id"].startswith("item_face_"))
        self.assertGreater(first_mythic, last_face)

    def test_mastery_set_errors_reject_broken_sets(self) -> None:
        pack = json.loads(self.build_pack.build(1).decode("utf-8"))
        items_by_id = {item["id"]: item for item in pack["items"]}
        good = pack["dropRules"]["masterySetItemIds"]
        self.assertEqual(self.validate_pack.mastery_set_errors(good, items_by_id), [])

        short = {"ENGLISH": good["ENGLISH"][:9]}
        self.assertTrue(any("exactly 10" in e for e in self.validate_pack.mastery_set_errors(short, items_by_id)))

        duplicate_slot = {"ENGLISH": [good["ENGLISH"][0]] * 2 + good["ENGLISH"][2:]}
        self.assertTrue(
            any("two items for slot" in e for e in self.validate_pack.mastery_set_errors(duplicate_slot, items_by_id))
        )

        wrong_subject = {"ENGLISH": [good["SWEDISH"][0]] + good["ENGLISH"][1:]}
        self.assertTrue(
            any("subjectTheme" in e for e in self.validate_pack.mastery_set_errors(wrong_subject, items_by_id))
        )

        not_mythic = {"ENGLISH": ["item_hat_starter_explorer"] + good["ENGLISH"][1:]}
        errors = self.validate_pack.mastery_set_errors(not_mythic, items_by_id)
        self.assertTrue(any("must be MYTHIC" in e for e in errors), errors)
        self.assertTrue(any("mastery_set" in e for e in errors), errors)

        unknown = {"ENGLISH": good["ENGLISH"][:9] + ["item_mythic_missing"]}
        self.assertTrue(any("unknown item" in e for e in self.validate_pack.mastery_set_errors(unknown, items_by_id)))

        self.assertTrue(
            any("unknown subject" in e for e in self.validate_pack.mastery_set_errors({"ART": good["ENGLISH"]}, items_by_id))
        )

    def test_stability_diff_freezes_published_mastery_sets(self) -> None:
        pack = json.loads(self.build_pack.build(8).decode("utf-8"))
        baseline = copy.deepcopy(pack)
        baseline["version"] = 7
        self.assertEqual(self.validate_pack.stability_errors(pack, baseline), [])

        changed = copy.deepcopy(pack)
        changed["dropRules"]["masterySetItemIds"]["MATH"] = list(reversed(changed["dropRules"]["masterySetItemIds"]["MATH"]))
        errors = self.validate_pack.stability_errors(changed, baseline)
        self.assertTrue(any("masterySetItemIds[MATH]" in e for e in errors), errors)

        removed = copy.deepcopy(pack)
        del removed["dropRules"]["masterySetItemIds"]["GEOGRAPHY"]
        errors = self.validate_pack.stability_errors(removed, baseline)
        self.assertTrue(any("masterySetItemIds[GEOGRAPHY]" in e for e in errors), errors)

        # An older published pack without mastery sets never conflicts with a newer one adding them.
        v5 = json.loads((self.pack_dir / "published" / "pack_v5.json").read_text(encoding="utf-8"))
        self.assertEqual(self.validate_pack.stability_errors(pack, v5), [])

    def test_mini_pack_keeps_only_complete_mastery_sets(self) -> None:
        pack = json.loads(self.build_pack.build(1).decode("utf-8"))
        mini = self.build_pack.mini_pack(pack)
        self.assertEqual(mini["dropRules"]["masterySetItemIds"], {})
        self.assertGreater(mini["dropRules"]["rarityWeights"]["MYTHIC"], 0)
        self.assertEqual(self.validate_pack.validate(mini), [])

    def test_event_errors_reject_bad_event(self) -> None:
        pack = json.loads(self.build_pack.build(1).decode("utf-8"))
        event = next(e for e in pack["events"] if e["id"] == "event_jul_2026")
        items_by_id = {item["id"]: item for item in pack["items"]}

        bad_window = dict(event)
        bad_window["endExclusive"] = bad_window["start"]
        errors = self.validate_pack.event_errors(bad_window, items_by_id)
        self.assertTrue(any("start must be before endExclusive" in e for e in errors))

        bad_hex = copy.deepcopy(event)
        bad_hex["banner"]["bgHex"] = "not-a-hex"
        errors = self.validate_pack.event_errors(bad_hex, items_by_id)
        self.assertTrue(any("banner.bgHex invalid" in e for e in errors))

        bad_chance = copy.deepcopy(event)
        bad_chance["dropBoost"]["eventItemChance"] = 1.5
        errors = self.validate_pack.event_errors(bad_chance, items_by_id)
        self.assertTrue(any("dropBoost.eventItemChance out of range" in e for e in errors))


class UploadPackTests(unittest.TestCase):
    """doc/plans/024-cloud-content-sync.md: `tools/content_pipeline/pack/upload_pack.py`."""

    @classmethod
    def setUpClass(cls) -> None:
        from tools.content_pipeline.pack import upload_pack

        cls.upload_pack = upload_pack
        cls.bundled_path = (
            REPO_ROOT
            / "composeApp"
            / "src"
            / "commonMain"
            / "composeResources"
            / "files"
            / "content_pack.json"
        )
        cls.bundled_text = cls.bundled_path.read_text(encoding="utf-8")

    def test_split_chunks_round_trips(self) -> None:
        chunks = self.upload_pack.split_chunks(self.bundled_text)
        self.assertEqual("".join(chunks), self.bundled_text)
        for chunk in chunks:
            self.assertLessEqual(len(chunk.encode("utf-8")), self.upload_pack.CHUNK_MAX_BYTES)
            # Every chunk must itself be valid UTF-8 (no split multi-byte sequence).
            self.assertEqual(chunk.encode("utf-8").decode("utf-8"), chunk)

        big = ("åäö🙂abc" * 400_000)
        self.assertGreater(len(big.encode("utf-8")), 2_000_000)
        big_chunks = self.upload_pack.split_chunks(big)
        self.assertEqual("".join(big_chunks), big)
        for chunk in big_chunks:
            self.assertLessEqual(len(chunk.encode("utf-8")), self.upload_pack.CHUNK_MAX_BYTES)
            self.assertEqual(chunk.encode("utf-8").decode("utf-8"), chunk)

    def test_build_pack_writes_puts_meta_last_with_correct_fields(self) -> None:
        pack_bytes = self.bundled_text.encode("utf-8")
        writes = self.upload_pack.build_pack_writes(pack_bytes, "projects/p/databases/(default)/documents", "2026-01-01T00:00:00Z")

        pack = json.loads(self.bundled_text)
        schema = pack["schemaVersion"]
        version = pack["version"]

        meta_write = writes[-1]
        self.assertEqual(meta_write["updateMask"]["fieldPaths"], ["packs.`1`"])
        entry_fields = meta_write["update"]["fields"]["packs"]["mapValue"]["fields"][str(schema)]["mapValue"]["fields"]
        chunk_writes = writes[:-1]
        self.assertEqual(entry_fields["chunkCount"]["integerValue"], str(len(chunk_writes)))
        self.assertEqual(entry_fields["sha256"]["stringValue"], hashlib.sha256(pack_bytes).hexdigest())

        for i, write in enumerate(chunk_writes):
            expected_name = f"projects/p/databases/(default)/documents/content_chunks/{schema}_{version}_{i}"
            self.assertEqual(write["update"]["name"], expected_name)

    def test_stability_failure_blocks_upload(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            published_dir = Path(tmp) / "published"
            published_dir.mkdir()

            old_pack = json.loads(self.bundled_text)
            old_version = old_pack["version"]
            extra_item = dict(old_pack["items"][0])
            extra_item["id"] = "item_hat_upload_pack_stability_extra"
            old_pack["items"] = old_pack["items"] + [extra_item]
            (published_dir / f"pack_v{old_version}.json").write_text(
                json.dumps(old_pack, sort_keys=True, separators=(",", ":"), ensure_ascii=False), encoding="utf-8"
            )

            new_pack = json.loads(self.bundled_text)
            new_pack["version"] = old_version + 1
            new_bytes = json.dumps(new_pack, sort_keys=True, separators=(",", ":"), ensure_ascii=False).encode("utf-8")
            pack_path = Path(tmp) / "content_pack.json"
            pack_path.write_bytes(new_bytes)

            with mock.patch.object(self.upload_pack, "commit_writes") as commit_mock, mock.patch.object(
                self.upload_pack, "_load_firebase_cli_access_token", return_value="fake-token"
            ):
                code = self.upload_pack.main(
                    ["--pack", str(pack_path), "--published-dir", str(published_dir)]
                )

            self.assertEqual(code, 1)
            commit_mock.assert_not_called()
            self.assertFalse((published_dir / f"pack_v{old_version + 1}.json").exists())

    def test_success_path_commits_chunks_before_meta_and_prunes(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            published_dir = Path(tmp) / "published"
            published_dir.mkdir()

            old_pack = json.loads(self.bundled_text)
            # Pre-populate enough published versions (well above the real bundled version, which
            # may be as low as 1) that pruning actually has something to do -- `build_prune_writes`
            # only emits deletes beyond `KEEP_VERSIONS`.
            base_version = 100
            for v in range(base_version - self.upload_pack.KEEP_VERSIONS - 1, base_version + 1):
                dated = dict(old_pack)
                dated["version"] = v
                (published_dir / f"pack_v{v}.json").write_text(
                    json.dumps(dated, sort_keys=True, separators=(",", ":"), ensure_ascii=False), encoding="utf-8"
                )
            old_version = base_version

            new_pack = json.loads(self.bundled_text)
            new_pack["version"] = old_version + 1
            new_bytes = json.dumps(new_pack, sort_keys=True, separators=(",", ":"), ensure_ascii=False).encode("utf-8")
            pack_path = Path(tmp) / "content_pack.json"
            pack_path.write_bytes(new_bytes)

            commit_calls: list = []

            def fake_commit(writes, project, database, token=None):
                commit_calls.append(writes)
                return len(writes)

            with mock.patch.object(self.upload_pack, "commit_writes", side_effect=fake_commit), mock.patch.object(
                self.upload_pack, "_load_firebase_cli_access_token", return_value="fake-token"
            ):
                code = self.upload_pack.main(
                    ["--pack", str(pack_path), "--published-dir", str(published_dir)]
                )

            self.assertEqual(code, 0)
            self.assertGreaterEqual(len(commit_calls), 2)
            # Every chunk commit (all but the last two: meta, then prune) precedes the meta commit.
            meta_call_index = next(
                i for i, writes in enumerate(commit_calls) if writes and "updateMask" in writes[0]
            )
            for i in range(meta_call_index):
                self.assertNotIn("updateMask", commit_calls[i][0])

            published_file = published_dir / f"pack_v{old_version + 1}.json"
            self.assertTrue(published_file.exists())
            self.assertEqual(published_file.read_bytes(), new_bytes)

            prune_calls = [writes for writes in commit_calls if writes and "delete" in writes[0]]
            self.assertEqual(len(prune_calls), 1)

    def test_build_prune_writes_keeps_last_n_versions(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            published_dir = Path(tmp)
            base_pack = json.loads(self.bundled_text)
            for v in range(1, 6):
                pack = dict(base_pack)
                pack["version"] = v
                (published_dir / f"pack_v{v}.json").write_text(
                    json.dumps(pack, sort_keys=True, separators=(",", ":"), ensure_ascii=False), encoding="utf-8"
                )

            writes = self.upload_pack.build_prune_writes(published_dir, 1, "projects/p/databases/(default)/documents", keep=3)
            deleted_names = {w["delete"] for w in writes}

            for v in (3, 4, 5):
                self.assertFalse(any(f"_{v}_" in name for name in deleted_names), f"v{v} should be kept")
            for v in (1, 2):
                self.assertTrue(any(f"_{v}_" in name for name in deleted_names), f"v{v} should be pruned")


class MapPipelineTests(unittest.TestCase):
    """doc/plans/079-geography-map-course.md §1: `tools/map_pipeline/build_map.py`."""

    @classmethod
    def setUpClass(cls) -> None:
        from tools.map_pipeline import build_map

        cls.build_map = build_map
        cls.map_path = (
            REPO_ROOT / "composeApp/src/commonMain/composeResources/files/geo/world_map.json"
        )
        cls.world = json.loads(cls.map_path.read_text(encoding="utf-8"))
        cls.by_iso = {c["iso2"]: c for c in cls.world["countries"]}
        cls.iso_rows = build_map.parse_iso_numeric(
            build_map.ISO_NUMERIC_FILE.read_text(encoding="utf-8")
        )

    @staticmethod
    def _decode(ring: list) -> list:
        points = []
        x = y = 0
        for i in range(0, len(ring), 2):
            x += ring[i]
            y += ring[i + 1]
            points.append((x, y))
        return points

    def test_bundled_map_is_within_the_size_budget(self) -> None:
        size = self.map_path.stat().st_size
        self.assertLessEqual(size, self.build_map.MAX_TOTAL_BYTES, f"world_map.json is {size} bytes")
        self.assertEqual(self.world["version"], self.build_map.FORMAT_VERSION)
        self.assertEqual(self.world["scale"], self.build_map.GRID)
        self.assertIn("Natural Earth", self.world["source"])

    def test_iso_numeric_covers_exactly_the_194_app_countries(self) -> None:
        kotlin = (
            REPO_ROOT
            / "composeApp/src/commonMain/kotlin/se/lixo/app/domain/content/GeographyCountries.kt"
        ).read_text(encoding="utf-8")
        app_isos = re.findall(r'Country\("(\w\w)"', kotlin)
        self.assertEqual(len(app_isos), 194)
        self.assertEqual(sorted({r[1] for r in self.iso_rows}), sorted(app_isos))
        self.assertEqual(sorted(self.by_iso), sorted(app_isos))
        # Tuvalu is the only country Natural Earth 1:50m omits entirely.
        self.assertEqual([r[1] for r in self.iso_rows if r[3]], ["tv"])

    def test_every_country_has_a_drawable_outline_with_consistent_boxes(self) -> None:
        for iso2, country in self.by_iso.items():
            rings = [self._decode(r) for r in country["polys"]]
            self.assertTrue(rings, f"{iso2} has no outline")
            for ring in rings:
                self.assertGreaterEqual(len(ring), 3, f"{iso2} has a degenerate ring")
                self.assertNotEqual(ring[0], ring[-1], f"{iso2} ring is closed on disk")
            xs = [p[0] for ring in rings for p in ring]
            ys = [p[1] for ring in rings for p in ring]
            self.assertEqual(country["bbox"], [min(xs), min(ys), max(xs), max(ys)], iso2)
            bx0, by0, bx1, by1 = country["bbox"]
            cx0, cy0, cx1, cy1 = country["core"]
            self.assertTrue(bx0 <= cx0 <= cx1 <= bx1 and by0 <= cy0 <= cy1 <= by1, f"{iso2} core")
            lx, ly = country["label"]
            self.assertTrue(
                self.build_map.point_in_rings(lx + 0.5, ly + 0.5, rings),
                f"{iso2} label point is outside the country",
            )

    def test_land_borders_are_symmetric_between_known_countries(self) -> None:
        for iso2, country in self.by_iso.items():
            self.assertEqual(country["neighbours"], sorted(set(country["neighbours"])), iso2)
            for other in country["neighbours"]:
                self.assertIn(other, self.by_iso, f"{iso2} borders unknown {other}")
                self.assertIn(iso2, self.by_iso[other]["neighbours"], f"{iso2}-{other} asymmetric")

    def test_land_borders_match_the_atlas_on_spot_checks(self) -> None:
        self.assertEqual(self.by_iso["se"]["neighbours"], ["fi", "no"])
        self.assertEqual(self.by_iso["is"]["neighbours"], [])
        self.assertEqual(self.by_iso["jp"]["neighbours"], [])
        self.assertEqual(self.by_iso["cy"]["neighbours"], [])
        self.assertEqual(self.by_iso["tv"]["neighbours"], [])
        self.assertEqual(self.by_iso["dk"]["neighbours"], ["de"])
        self.assertEqual(self.by_iso["va"]["neighbours"], ["it"])
        self.assertEqual(len(self.by_iso["ru"]["neighbours"]), 14)
        self.assertEqual(len(self.by_iso["cn"]["neighbours"]), 14)
        self.assertEqual(len(self.by_iso["de"]["neighbours"]), 9)
        self.assertLessEqual({"sm", "va"}, set(self.by_iso["it"]["neighbours"]))

    def test_neighbour_overrides_are_applied(self) -> None:
        additions, removals = self.build_map.parse_overrides(
            self.build_map.OVERRIDES_FILE.read_text(encoding="utf-8")
        )
        self.assertEqual(additions, {frozenset(("dj", "so"))})
        self.assertEqual(removals, {frozenset(("br", "fr")), frozenset(("fr", "sr"))})
        self.assertIn("dj", self.by_iso["so"]["neighbours"])
        self.assertIn("so", self.by_iso["dj"]["neighbours"])
        self.assertNotIn("br", self.by_iso["fr"]["neighbours"])
        self.assertNotIn("sr", self.by_iso["fr"]["neighbours"])
        self.assertEqual(
            self.by_iso["br"]["neighbours"],
            ["ar", "bo", "co", "gy", "pe", "py", "sr", "uy", "ve"],
        )

    def test_apply_overrides_rejects_stale_entries(self) -> None:
        graph = {"a": {"b"}, "b": {"a"}, "c": set()}
        merged = self.build_map.apply_overrides(graph, {frozenset(("a", "c"))}, {frozenset(("a", "b"))})
        self.assertEqual(merged, {"a": {"c"}, "b": set(), "c": {"a"}})

        with self.assertRaises(ValueError):  # already border
            self.build_map.apply_overrides(graph, {frozenset(("a", "b"))}, set())
        with self.assertRaises(ValueError):  # do not border
            self.build_map.apply_overrides(graph, set(), {frozenset(("a", "c"))})
        with self.assertRaises(ValueError):  # unknown country
            self.build_map.apply_overrides(graph, {frozenset(("a", "zz"))}, set())

    def test_parsers_reject_malformed_input(self) -> None:
        with self.assertRaises(ValueError):
            self.build_map.parse_iso_numeric("752|se")
        with self.assertRaises(ValueError):
            self.build_map.parse_iso_numeric("752|se|Sweden\n578|se|Norway")
        with self.assertRaises(ValueError):
            self.build_map.parse_overrides("* se|no")
        with self.assertRaises(ValueError):
            self.build_map.parse_overrides("+ se|se")
        with self.assertRaises(ValueError):
            self.build_map.parse_overrides("+ se|no\n- no|se")
        self.assertEqual(self.build_map.parse_overrides("# nothing\n\n"), (set(), set()))

    def test_projection_matches_web_mercator(self) -> None:
        grid = self.build_map.GRID
        self.assertEqual(self.build_map.project(-180.0, 0.0), (0.0, grid / 2))
        self.assertEqual(self.build_map.project(180.0, 0.0), (float(grid), grid / 2))
        x, y = self.build_map.project(0.0, 0.0)
        self.assertAlmostEqual(x, grid / 2)
        self.assertAlmostEqual(y, grid / 2)
        # Clamped, so the poles do not blow up and both axes share one scale.
        self.assertEqual(self.build_map.project(0.0, 90.0), self.build_map.project(0.0, 85.0))
        self.assertEqual(self.build_map.project(0.0, -90.0), self.build_map.project(0.0, -85.0))
        self.assertLess(self.build_map.project(0.0, 60.0)[1], grid / 2)

    def test_douglas_peucker_keeps_corners_and_drops_collinear_points(self) -> None:
        line = [(0.0, 0.0), (1.0, 0.0), (2.0, 0.0), (3.0, 0.0)]
        self.assertEqual(self.build_map.douglas_peucker(line, 0.5), [(0.0, 0.0), (3.0, 0.0)])
        spike = [(0.0, 0.0), (1.0, 10.0), (2.0, 0.0)]
        self.assertEqual(self.build_map.douglas_peucker(spike, 0.5), spike)
        self.assertEqual(self.build_map.douglas_peucker(spike, 20.0), [(0.0, 0.0), (2.0, 0.0)])

    def test_delta_encode_and_quantize_round_trip(self) -> None:
        points = [(10.4, 20.6), (10.4, 20.6), (30.2, -5.1), (10.0, 21.0)]
        quantized = self.build_map.quantize(points)
        self.assertEqual(quantized, [(10, 21), (30, -5)])
        self.assertEqual(self.build_map.delta_encode(quantized), [10, 21, 20, -26])
        self.assertEqual(self._decode(self.build_map.delta_encode(quantized)), quantized)

    def test_point_in_rings_uses_even_odd_so_holes_punch_through(self) -> None:
        outer = [(0, 0), (10, 0), (10, 10), (0, 10)]
        hole = [(4, 4), (6, 4), (6, 6), (4, 6)]
        self.assertTrue(self.build_map.point_in_rings(1.0, 1.0, [outer]))
        self.assertTrue(self.build_map.point_in_rings(5.0, 5.0, [outer]))
        self.assertFalse(self.build_map.point_in_rings(5.0, 5.0, [outer, hole]))
        self.assertFalse(self.build_map.point_in_rings(-1.0, 5.0, [outer]))

    def test_context_shapes_are_present_but_never_clickable(self) -> None:
        self.assertGreaterEqual(len(self.world["context"]), 20)
        for shape in self.world["context"]:
            self.assertEqual(set(shape), {"polys"})
            self.assertTrue(shape["polys"])

    def test_no_ring_ever_steps_more_than_half_a_world_sideways(self) -> None:
        """The antimeridian regression: a ring that jumps from +179 to -179 degrees fills a band
        right across every map it is drawn on (Ryssland and Fiji used to smear one)."""
        half_world = self.build_map.GRID // 2
        shapes = [(c["iso2"], c["polys"]) for c in self.world["countries"]]
        shapes += [(f"context[{i}]", s["polys"]) for i, s in enumerate(self.world["context"])]
        for name, polys in shapes:
            for index, ring in enumerate(polys):
                points = self._decode(ring)
                widest = max(
                    abs(points[i][0] - points[(i + 1) % len(points)][0]) for i in range(len(points))
                )
                self.assertLess(widest, half_world, f"{name} ring {index} jumps {widest} grid units")

    def test_the_antimeridian_countries_keep_a_piece_on_each_side(self) -> None:
        grid = self.build_map.GRID
        # Ryssland: the bulk of the country runs up to the +180 edge, with Chukotka cut off past it.
        russia = self.by_iso["ru"]
        self.assertEqual(russia["bbox"][0], 0)
        self.assertEqual(russia["bbox"][2], grid)
        self.assertGreater(russia["core"][0], grid * 0.5, "Ryssland's core must be the Eurasian piece")
        self.assertEqual(russia["core"][2], grid)
        west_rings = [r for r in russia["polys"] if max(p[0] for p in self._decode(r)) < grid * 0.1]
        self.assertTrue(west_rings, "Ryssland lost its Chukotka piece west of the antimeridian")
        # Fiji straddles 180 degrees; Viti Levu, its biggest island, sits just east of 177.
        fiji = self.by_iso["fj"]
        self.assertEqual(fiji["bbox"][0], 0)
        self.assertEqual(fiji["bbox"][2], grid)
        self.assertGreater(fiji["core"][0], grid * 0.5)
        self.assertGreater(fiji["label"][0], grid * 0.5)

    def test_unwrap_longitudes_turns_a_crossing_ring_into_a_continuous_one(self) -> None:
        crossing = [(179.0, 10.0), (-179.0, 10.0), (-178.0, -10.0), (179.5, -10.0)]
        self.assertEqual(
            self.build_map.unwrap_longitudes(crossing),
            [(179.0, 10.0), (181.0, 10.0), (182.0, -10.0), (179.5, -10.0)],
        )
        plain = [(10.0, 1.0), (20.0, 1.0), (20.0, -1.0)]
        self.assertEqual(self.build_map.unwrap_longitudes(plain), plain)

    def test_split_ring_cuts_a_crossing_ring_into_one_piece_per_window(self) -> None:
        box = [(170.0, 10.0), (-170.0, 10.0), (-170.0, -10.0), (170.0, -10.0)]
        self.assertEqual(
            self.build_map.split_ring_at_antimeridian(box),
            [
                (0, [(170.0, 10.0), (180.0, 10.0), (180.0, -10.0), (170.0, -10.0), (170.0, 10.0)]),
                (1, [(-180.0, 10.0), (-170.0, 10.0), (-170.0, -10.0), (-180.0, -10.0), (-180.0, 10.0)]),
            ],
        )

    def test_split_ring_leaves_an_ordinary_ring_alone(self) -> None:
        ring = [(10.0, 10.0), (20.0, 10.0), (20.0, 0.0), (10.0, 0.0)]
        self.assertEqual(self.build_map.split_ring_at_antimeridian(ring), [(0, ring)])
        # A ring touching +-180 exactly belongs to the window it was drawn in, not to both.
        edge = [(170.0, 5.0), (180.0, 5.0), (180.0, -5.0), (170.0, -5.0)]
        self.assertEqual(self.build_map.split_ring_at_antimeridian(edge), [(0, edge)])

    def test_split_ring_drops_a_ring_that_winds_around_a_pole(self) -> None:
        # Antarctica's frame along the -89.999 degree parallel. It belongs to every 360-degree
        # window at once, so there is no piece to cut; clamped Mercator flattens it anyway.
        frame = [(180.0, -89.9), (60.0, -89.9), (-60.0, -89.9), (-180.0, -89.9)]
        self.assertEqual(self.build_map.split_ring_at_antimeridian(frame), [])

    def test_split_polygon_keeps_each_hole_with_the_piece_it_belongs_to(self) -> None:
        outer = [(170.0, 20.0), (-170.0, 20.0), (-170.0, -20.0), (170.0, -20.0)]
        west_hole = [(174.0, 5.0), (176.0, 5.0), (176.0, -5.0), (174.0, -5.0)]
        east_hole = [(-176.0, 5.0), (-174.0, 5.0), (-174.0, -5.0), (-176.0, -5.0)]
        parts = self.build_map.split_polygon_at_antimeridian([outer, west_hole, east_hole])
        self.assertEqual(len(parts), 2)
        self.assertEqual(parts[0][0][:2], [(170.0, 20.0), (180.0, 20.0)])
        self.assertEqual(parts[0][1:], [west_hole])
        self.assertEqual(parts[1][0][:2], [(-180.0, 20.0), (-170.0, 20.0)])
        self.assertEqual(parts[1][1:], [east_hole])


if __name__ == "__main__":
    unittest.main()
