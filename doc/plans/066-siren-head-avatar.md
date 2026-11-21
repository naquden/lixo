# 066 — New unlockable character: Siren Head (`Sirenhuvud`)

**Type**: feature

## Goal
Add a 14th unlockable avatar character, Siren Head (Swedish name `Sirenhuvud`), based on the user's reference image. It's a very tall, skinny, brown-red creature with a pole for a neck, two megaphone/siren horns as a head (mouths with teeth), a hanging cable, a visible rib cage, a narrow waist and pelvis, knobby knees and long claw-like fingers. Make it a kid-friendly cartoon version (rounded teeth, not gory) and the new top-tier unlock.

Reference image (user upload): `/Users/atte/.gemini/antigravity/brain/39837bf9-ca36-4db4-a955-4554abcaeea3/.user_uploaded/media_1795247977125_29d98647.png`. Copy it to `doc/plans/assets/066-siren-head-reference.png` while implementing.

## Context
- **Authoring pipeline** (same as 061/063):
  - Avatar sources: `tools/content_pipeline/pack/templates/avatars/avatar_*.json` (13 today, `order` 0..12, top = `avatar_dragon` at `245⭐`).
  - Signature parts: `tools/content_pipeline/pack/templates/avatars/extras.py` (builders + `EXTRAS` dict at `:1496`). Base body: `templates/avatars/body.py` (`BODY_PART_NAMES` = `torso, arms, hands, legs, pants, shoes, head`). An extra whose `part` name is in `BODY_PART_NAMES` **replaces** that body part in place, e.g. `dragon_legs` returns part `"pants"` (`extras.py:1463`).
  - Swedish names: `tools/content_pipeline/pack/strings/sv.json` (`avatar_<id>.name`).
  - `python3 tools/content_pipeline/pack/build_pack.py` builds the next version (latest published is `published/pack_v4.json` → builds v5), copies to `composeApp/src/commonMain/composeResources/files/content_pack.json` and refreshes `tools/tests/fixtures/mini_pack.json`.
- **Constraints** (see 061 plan for details):
  - `AvatarSilhouetteTest` (`composeApp/src/androidHostTest/kotlin/se/lixo/app/content/AvatarSilhouetteTest.kt`): every pair differs `> 2` au in width **or** height. W = `max(TORSO.w + 2*ARM.w, 2*LEG.w)`, H = `LEG.h + TORSO.h + 1.5 + HEAD.h`.
  - `tools/tests/test_pipelines.py`: `test_avatars_pairwise_distinct` (`:527`, distinct `(skinHex, defaultTintHex)` and `bones`), `test_avatars_have_two_signature_parts` (`:538`, at least 2 parts whose name is not in `BODY_PART_NAMES`), `test_every_template_passes_bounds_and_caps` (at most 24 layers per part, path bounds inside the `1.5×` expanded bone box), `test_tails_clear_left_arm` (`:571`, only matters if a `"tail"` part is added. Siren Head has **no tail**).
  - Existing widths: 110 (alien) … 212 (bear). Tallest existing H = 233.5 (unicorn).
- **Hardcoded counts / lists to update**:
  - `composeApp/src/androidHostTest/kotlin/se/lixo/app/content/BundledPackValidTest.kt:45` (`13`) and `expectedUnlocks` map (`:83-98`).
  - `composeApp/src/androidHostTest/kotlin/se/lixo/app/content/ContentRepositoryBundledTest.kt:20-33` (ordered id list).
  - `composeApp/src/androidHostTest/kotlin/se/lixo/app/content/AvatarUnlockByIdTest.kt:~85-100` (all-avatars-at-245 test: 13 ids, `size == 13`).
  - `androidApp/src/androidTest/kotlin/se/lixo/app/verify/BundledCatalogRenderTest.kt:76` (`13`).
- Star ladder (`COLLECT_STARS` milestones `5, 10, 20, 45, 75, 120, 175, 250, 350, 480`): avoid those exact values. The campaign has about 594 stars.

## Steps

### 1. Avatar source `tools/content_pipeline/pack/templates/avatars/avatar_sirenhead.json`
```json
{
  "id": "avatar_sirenhead",
  "nameKey": "avatar_sirenhead.name",
  "order": 13,
  "humanoid": false,
  "skinHex": "#7A3E36",
  "defaultTintHex": "#8D4A40",
  "unlock": {"type": "stars", "stars": 290},
  "bones": {"HEAD": [70, 56], "TORSO": [50, 92], "ARM": [22, 100], "LEG": [24, 104]},
  "palette": {"primary": "#F5EEDC", "secondary": "#2A1714", "accent": "#FFCA28"},
  "pose": {"headBob": 0.7, "breath": 0.6, "armSwing": 0.5},
  "extras": ["sirenhead_sirens", "sirenhead_ribs", "sirenhead_cable", "sirenhead_legs", "sirenhead_claws"]
}
```
- Silhouette: W = `max(50 + 44, 48)` = **94** (narrowest, 16 au below alien's 110). H = `104 + 92 + 1.5 + 56` = **253.5** (tallest, 20 au above unicorn). It is unique on both axes.
- Unlock `290⭐`: above dragon (245), not on any ladder milestone, and still leaves about 300 stars of headroom.
- Colours: brown-red skin from the reference. `primary` = ivory teeth, `secondary` = dark mouth interior and cable, `accent` = warm siren-light glow.

### 2. Signature parts in `extras.py` (register all in `EXTRAS`)
- `sirenhead_sirens`: part **`"head"`** (replaces the round head), bone `HEAD`:
  - Thin vertical pole centred, from the neck up to about `-0.35*h` above the head box (`tint`, shade `-0.08`, z `HEAD`).
  - Two megaphone horns attached near the top of the pole, angled about 20° upward and pointing **outward** left and right (cone polys mirrored around the head centre, each reaching about `±0.65*w` past the head box edge, within the 1.5× expanded box). Fill `tint`, outline stroke.
  - The open end of each horn is an ellipse: dark mouth (`secondary`) with a ring of 5–6 **rounded** ivory teeth (`primary`) and a small `accent` glow ring (z `FACE`).
  - Keep the layer count at 24 or fewer.
- `sirenhead_ribs`: part `"ribs"` (signature), bone `TORSO`, z `TORSO`, order 2: 4 curved rib arcs per side in the upper 55% (`tint`, shade `-0.15`, outline strokes), a narrow waist pinch (spine segments) and a bow-tie-shaped pelvis at the bottom.
- `sirenhead_cable`: part `"cable"` (signature): a cable loop hanging from the pole down onto the chest (bone `TORSO`, z `TORSO_OVER`, `secondary`, stroke-only curve) and a tangled, dangling cable end hanging from the left horn (bone `HEAD`, z `HEAD_OVER`, `tint` shade `-0.2`).
- `sirenhead_legs`: part `"pants"` (replaces pants, like `dragon_legs`): skinny bare legs in `tint` with small knobby knee bumps around `0.5*lh` and long flat feet. Mirror the left leg.
- `sirenhead_claws`: part `"hands"` (replaces hands): long thin 4-finger claw hands that reach a bit below the hand box. Fingertips are rounded, not sharp. Mirror the left hand.

Hand-held items and gloves must still line up. Hand bones derive from `ARM` (`HAND = [22, 47.5]`), so nothing extra is needed. Check this in the render test.

### 3. Strings and pack
1. `sv.json`: `"avatar_sirenhead.name": "Sirenhuvud"`.
2. `python3 tools/content_pipeline/pack/build_pack.py`, then `python3 tools/content_pipeline/pack/validate_pack.py` (0 errors, add-only diff against `pack_v4`).
3. Update the avatar count/table in `doc/content/content-pack.md` if it lists avatars.

### 4. Tests
- `BundledPackValidTest`: count `14`, add `"avatar_sirenhead" to 290`.
- `ContentRepositoryBundledTest`: append `"avatar_sirenhead"` to the ordered list.
- `AvatarUnlockByIdTest`: keep the existing 245⭐ test, but it must now expect 13 of the 14 avatars (not Siren Head). Add `recordLevelCompletion_unlocksSirenHeadAt290Stars` (289 → none, 290 → `avatar_sirenhead`, total 14).
- `AvatarSilhouetteTest`: should pass unchanged. Optionally add an assertion that `avatar_sirenhead` is the tallest and narrowest.
- `BundledCatalogRenderTest`: count `14`.

## Tests / verification
- `pytest tools/tests/test_pipelines.py` and `python3 tools/content_pipeline/pack/validate_pack.py`.
- `./gradlew :composeApp:testAndroidHostTest` (`BundledPackValidTest`, `ContentRepositoryBundledTest`, `AvatarUnlockByIdTest`, `AvatarSilhouetteTest`, `AvatarTurnGeometryTest`).
- Instrumented on emulator-5554:
  - `se.lixo.app.verify.BundledCatalogRenderTest`: Siren Head bare and wearing styles 0..7 in every slot. Save captures to `temp/verify/066/`. Check visually that the horns aren't clipped, the tall body fits the preview box, and hats/held items sit sensibly.
  - `se.lixo.app.verify.WardrobeScreenContentTest` (`avatarPicker_showsEveryPackAvatar`): the `Sirenhuvud` chip exists.

## Open questions
- **Copyright/policy**: Siren Head is a character created by Trevor Henderson. Earlier content plans (060/061) said "homage only, no copyrighted characters". Is it OK to use the name and recognisable look, or should it be a loose homage (e.g. name `Sirenmonster` with a slightly different design)?
- **Scariness**: the plan makes it a cartoon, kid-friendly version (rounded teeth, warm colours). Is that the right level, or should it look scarier?
- Unlock at `290⭐` as the new top tier, OK?
