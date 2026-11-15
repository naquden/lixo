# 061 — More unlockable characters: Dragon, Robot, Unicorn, Fox, Alien, Bear, Owl (13 total)

**Type**: feature

## Goal
Add 7 new unlockable avatar characters — Fox (`Räv`), Owl (`Uggla`), Bear (`Björn`), Robot (`Robot`), Unicorn (`Enhörning`), Alien (`Rymdvarelse`), and Dragon (`Drake`) — bringing the total roster to 13 distinct characters. Place some earlier in the star progression curve (between 12⭐ and 135⭐) and place the higher-tier characters (with `Drake` near the top) up to 260⭐ so players have plenty of wiggle room out of the 570+ available campaign stars.

## Context
- **Authoring pipeline**:
  - Avatar sources live in `tools/content_pipeline/pack/templates/avatars/avatar_*.json`. Currently there are 6 avatars (`avatar_cat`, `avatar_dog`, `avatar_knight`, `avatar_princess`, `avatar_wizard`, `avatar_witch`) with `order` 0..5 and star unlocks `default`, `12`, `30`, `55`, `90`, `135`.
  - Signature parts live in `tools/content_pipeline/pack/templates/avatars/extras.py` (`EXTRAS` dict), and base body parts are built by `tools/content_pipeline/pack/templates/avatars/body.py`.
  - Swedish display names live in `tools/content_pipeline/pack/strings/sv.json` (`avatar_<id>.name`).
  - `tools/content_pipeline/pack/build_pack.py` builds `out/content_pack.json`, copies it byte-identically to `composeApp/src/commonMain/composeResources/files/content_pack.json`, and updates `tools/tests/fixtures/mini_pack.json`.
  - `published/pack_v1.json` and `published/pack_v2.json` are version 1 and 2; building with `--version 3` (or default when latest published is 2) satisfies `validate_pack.stability_errors` (`version > old.version`, no removed avatar/item IDs).
- **Geometry & silhouette constraints**:
  - `AvatarSilhouetteTest.everyAvatarHasDistinctSilhouette` (`composeApp/src/androidHostTest/kotlin/se/lixo/app/content/AvatarSilhouetteTest.kt:41-60`) asserts that for every pair of avatars `(a, b)`, `abs(a.width - b.width) > 2f || abs(a.height - b.height) > 2f`, where silhouette union width = `max(TORSO.w + 2 * ARM.w, 2 * LEG.w)` and height = `LEG.h + TORSO.h + 1.5 + HEAD.h`.
  - `test_pipelines.py` (`ContentPackPipelineTests`):
    - `test_avatars_pairwise_distinct` (`:527-536`): every pair differs in `(skinHex, defaultTintHex)` AND in `bones`.
    - `test_avatars_have_two_signature_parts` (`:538-541`): every avatar has `>= 2` signature parts whose `part` name is not in `BODY_PART_NAMES` (`torso`, `arms`, `hands`, `legs`, `pants`, `shoes`, `head`).
    - `test_tails_clear_left_arm` (`:547-567`): every avatar with a `"tail"` part must have max `x > 6 + ARM_L.width + 4` on `TAIL` bone layers. Currently asserts `self.assertEqual(sorted(ids), ["avatar_cat", "avatar_dog"])` at `:567`.
    - `test_every_template_passes_bounds_and_caps` (`:500-525`): every avatar part has `<= 24` layers and every layer's path bounds fit inside `expanded_box(effective_bone_box)` (`1.5×` overhang on each side).
- **Star progression & wiggle room**:
  - The campaign has 190 levels (570 max stars, plus 8 course bonus levels = 594 stars).
  - Star-collection achievement milestones (`BalanceConfig.kt:188-198`, `AchievementLadders.kt:57-68`) sit at `5, 10, 20, 45, 75, 120, 175, 250, 350, 480`. Avatar unlocks should avoid landing on those exact numbers so big moments don't collide in the same run.
  - Existing 6 avatars keep their exact star thresholds (`default`, `12`, `30`, `55`, `90`, `135`) so existing tests (`AvatarUnlockByIdTest`) and player expectations stay intact, while 3 new characters slot into the gaps (`22`, `42`, `72`) and 4 unlock above Witch (`160`, `190`, `225`, `260`), topping out at `260⭐` (< 46% of total campaign stars — over 310 stars of wiggle room).
- **Hardcoded avatar count assertions in tests**:
  - `composeApp/src/androidHostTest/kotlin/se/lixo/app/content/BundledPackValidTest.kt:44` and `:82-101` assert `6` avatars and the exact `expectedUnlocks` map.
  - `androidApp/src/androidTest/kotlin/se/lixo/app/verify/BundledCatalogRenderTest.kt:76` asserts `assertEquals(6, content.avatarsOrdered.size)`.
  - `WardrobeScreen.kt:429` renders `content.avatarsOrdered` dynamically in a horizontal scroll row (no code change needed in UI, just update comment at `:422`).

## Steps

### 1. Author the 13-avatar roster & silhouettes
Keep the 6 existing avatars' `id`, `skinHex`, `defaultTintHex`, `bones`, `palette`, `pose`, `extras`, and `unlock` unchanged, updating only `order` to match the sorted progression order `0..12`. Add 7 new `avatar_<slug>.json` files in `tools/content_pipeline/pack/templates/avatars/`:

| `order` | `id` | Swedish name (`sv.json`) | `unlock` | `humanoid` | `bones` (`HEAD`, `TORSO`, `ARM`, `LEG`) | Silhouette `W × H` (au) | `skinHex` / `defaultTintHex` | `palette` (`primary` / `secondary` / `accent`) | `pose` | `extras` |
|---:|---|---|---|---|---|---|---|---|---|---|
| 0 | `avatar_cat` | `Katt` | `default` | `false` | `[66,60]`, `[70,62]`, `[32,62]`, `[34,58]` | `134 × 181.5` | `#FFFFFF` / `#F5A623` | `#FFFFFF` / `#F48FB1` / `#C77700` | `headBob: 1.2, tailWag: 1.3` | `cat_ears`, `cat_muzzle`, `cat_stripes`, `cat_tail` |
| 1 | `avatar_dog` | `Hund` | `12⭐` | `false` | `[62,56]`, `[90,72]`, `[40,70]`, `[42,66]` | `170 × 195.5` | `#E57373` / `#C08A5A` | `#F3E0C8` / `#3E2723` / `#EF5350` | `tailWag: 1.8, armSwing: 1.2` | `dog_ears`, `dog_snout`, `dog_spot`, `dog_tail` |
| 2 | `avatar_fox` | `Räv` | `22⭐` | `false` | `[60,54]`, `[74,66]`, `[34,66]`, `[36,64]` | `142 × 185.5` | `#FFF3E0` / `#E65100` | `#FFF8E1` / `#263238` / `#FF8F00` | `headBob: 1.1, tailWag: 1.5, armSwing: 1.1` | `fox_ears`, `fox_muzzle`, `fox_bib`, `fox_tail` |
| 3 | `avatar_knight` | `Riddare` | `30⭐` | `true` | `[56,54]`, `[100,88]`, `[46,86]`, `[44,84]` | `192 × 227.5` | `#7F8C9A` / `#F2C29B` | `#6D4C41` / `#B0BEC5` / `#C0392B` | `breath: 0.8, headBob: 0.7` | `knight_pauldrons`, `knight_breastplate`, `knight_sideburns` |
| 4 | `avatar_owl` | `Uggla` | `42⭐` | `false` | `[68,58]`, `[84,68]`, `[36,64]`, `[36,52]` | `156 × 179.5` | `#FFF9C4` / `#8D6E63` | `#5D4037` / `#FFB300` / `#FFF8E1` | `headBob: 1.4, breath: 1.1, tailWag: 0.8` | `owl_tufts`, `owl_face`, `owl_chest`, `owl_tail` |
| 5 | `avatar_princess` | `Prinsessa` | `55⭐` | `true` | `[54,58]`, `[66,74]`, `[28,78]`, `[30,88]` | `122 × 221.5` | `#F48FB1` / `#F2C29B` | `#F6C945` / `#F06292` / `#FFF59D` | `headBob: 1.1, armSwing: 0.7` | `princess_hair`, `princess_skirt`, `princess_face`, `princess_tiara` |
| 6 | `avatar_bear` | `Björn` | `72⭐` | `false` | `[64,58]`, `[108,82]`, `[46,76]`, `[48,68]` | `200 × 209.5` | `#D7CCC8` / `#6D4C41` | `#EFEBE9` / `#3E2723` / `#FFA000` | `breath: 1.2, headBob: 0.8, tailWag: 1.0` | `bear_ears`, `bear_snout`, `bear_belly`, `bear_tail` |
| 7 | `avatar_wizard` | `Trollkarl` | `90⭐` | `true` | `[54,60]`, `[70,94]`, `[30,90]`, `[34,68]` | `130 × 223.5` | `#5E35B1` / `#F2C29B` | `#ECEFF1` / `#FFD54F` / `#3949AB` | `headBob: 0.6, breath: 0.7, armSwing: 0.6` | `wizard_beard`, `wizard_brows`, `wizard_robe` |
| 8 | `avatar_robot` | `Robot` | `112⭐` | `true` | `[62,52]`, `[92,80]`, `[42,80]`, `[42,74]` | `176 × 207.5` | `#546E7A` / `#90A4AE` | `#00E5FF` / `#CFD8DC` / `#FF6D00` | `headBob: 0.5, breath: 0.4, armSwing: 0.9` | `robot_antenna`, `robot_visor`, `robot_core`, `robot_joints` |
| 9 | `avatar_witch` | `Häxa` | `135⭐` | `true` | `[50,64]`, `[64,80]`, `[28,82]`, `[30,84]` | `120 × 229.5` | `#2E7D32` / `#A5D6A7` | `#263238` / `#8E24AA` / `#FF7043` | `headBob: 1.3, armSwing: 1.1` | `witch_hair`, `witch_face`, `witch_stockings`, `witch_skirt` |
| 10 | `avatar_unicorn` | `Enhörning` | `165⭐` | `false` | `[56,62]`, `[74,78]`, `[32,80]`, `[34,92]` | `138 × 233.5` | `#F8BBD0` / `#FFFFFF` | `#FFD54F` / `#EC407A` / `#7E57C2` | `headBob: 1.2, armSwing: 0.8, tailWag: 1.4` | `unicorn_horn_ears`, `unicorn_mane`, `unicorn_muzzle`, `unicorn_tail`, `unicorn_hooves` |
| 11 | `avatar_alien` | `Rymdvarelse` | `205⭐` | `true` | `[72,64]`, `[58,68]`, `[26,74]`, `[28,66]` | `110 × 199.5` | `#311B92` / `#69F0AE` | `#00E676` / `#B388FF` / `#FFEA00` | `headBob: 1.3, breath: 0.9, armSwing: 1.0` | `alien_antennae`, `alien_collar`, `alien_spots` |
| 12 | `avatar_dragon` | `Drake` | `250⭐` → use `245⭐` (avoid `ach_stars_250` at 250) | `false` | `[64,62]`, `[96,86]`, `[44,82]`, `[46,78]` | `184 × 227.5` | `#FFB300` / `#C62828` | `#FFD54F` / `#8E0000` / `#FF6F00` | `breath: 1.3, headBob: 0.9, tailWag: 1.4` | `dragon_horns`, `dragon_wings`, `dragon_snout`, `dragon_belly`, `dragon_tail` |

*(Verify pairwise silhouette `W × H` differences: widths are `110, 120, 122, 130, 134, 138, 142, 156, 170, 176, 184, 192, 200` — every pair differs by `>= 4` au in width except `120` vs `122` (Witch vs Princess, which differ in height by `8` au: `229.5` vs `221.5`)! Every single pair of the 13 avatars satisfies `abs(w1 - w2) > 2 || abs(h1 - h2) > 2`.)*

*(Verify star thresholds: `12, 22, 30, 42, 55, 72, 90, 112, 135, 165, 205, 245` — none collide with `COLLECT_STARS` ladder targets `5, 10, 20, 45, 75, 120, 175, 250, 350, 480`, nor with `starUnlocks` at 28..250 where progression already shares a slot cleanly.)*

### 2. Author signature part templates in `tools/content_pipeline/pack/templates/avatars/extras.py`
Add the new part builder functions and register them in `EXTRAS`:
- **Fox (`avatar_fox`)**:
  - `fox_ears` (part `"ears"`, bone `HEAD`, z `HEAD`): large pointed triangle ears reaching `-0.45*h` with dark tips (`secondary`) and cream inner triangles (`primary`).
  - `fox_muzzle` (part `"muzzle"`): white cheek fur patches (`HEAD`, z `HEAD`, order 3, `primary`), dark triangle nose (`FACE`, `secondary`), and whiskers (`FACE`, `outline`).
  - `fox_bib` (part `"bib"`, bone `TORSO`, z `TORSO`, order 2): fluffy cream chest V-patch (`primary`).
  - `fox_tail` (part `"tail"`, bone `TAIL`, z `TAIL`): bushy curved tail reaching `aw + 36` (`> 6 + 34 + 4 = 44`), orange (`tint`) with a cream pointed tip (`primary`, order 1).
- **Owl (`avatar_owl`)**:
  - `owl_tufts` (part `"ears"`, bone `HEAD`, z `HEAD_OVER`): plumed ear tufts angled outward at top corners (`primary`) + brow ridge.
  - `owl_face` (part `"beak"`): large cream facial discs under the eyes (`HEAD`, z `HEAD`, order 2, `accent`) and a curved golden-orange diamond beak (`HEAD`, z `FACE`, `secondary`).
  - `owl_chest` (part `"feather_chest"`, bone `TORSO`, z `TORSO`, order 2): cream belly oval (`accent`) with chevron feather markings (`primary`, order 3).
  - `owl_tail` (part `"tail"`, bone `TAIL`, z `TAIL`): fanned tail feathers reaching `aw + 26` (`> 6 + 36 + 4 = 46`), `primary` and `tint`.
- **Bear (`avatar_bear`)**:
  - `bear_ears` (part `"ears"`, bone `HEAD`, z `HEAD`): rounded ears on top corners (`tint`, shade `-0.12` outer, `primary` inner circles).
  - `bear_snout` (part `"snout"`): light oval muzzle (`HEAD`, z `HEAD`, order 3, `primary`) + wide dark brown nose and philtrum line (`HEAD`, z `FACE`, `secondary`).
  - `bear_belly` (part `"belly"`, bone `TORSO`, z `TORSO`, order 2): large rounded belly patch (`primary`).
  - `bear_tail` (part `"tail"`, bone `TAIL`, z `TAIL`): round pom-pom stub tail extended on a base so its max x reaches `aw + 20` (`> 6 + 46 + 4 = 56`).
- **Robot (`avatar_robot`)**:
  - `robot_antenna` (part `"antenna"`, bone `HEAD`, z `HEAD_OVER`): central metallic rod (`secondary`) with a glowing cyan orb tip (`primary`) + side ear-bolts (`secondary`) on the head sides.
  - `robot_visor` (part `"visor"`): glowing cyan brow visor bar above the eyes and metallic jaw grille lines (`HEAD`, z `HEAD`, order 2..3, `primary` / `secondary`).
  - `robot_core` (part `"chest_core"`, bone `TORSO`, z `TORSO`, order 2): chest panel frame (`secondary`) with a glowing power core (`primary` + `accent`).
  - `robot_joints` (part `"shoulder_bolts"`, bone `ARM_L`, z `ARM`, mirror `True`, order 2): segmented mechanical shoulder/elbow rings (`secondary` / `accent`).
- **Unicorn (`avatar_unicorn`)**:
  - `unicorn_horn_ears` (part `"horn"`, bone `HEAD`, z `HEAD_OVER`): horse ears on the sides (`tint`, inner `secondary`) + spiral golden horn rising from forehead center (`(0.5*w, 0.08*h)` up to `(0.5*w, -0.48*h)`, `primary` with `outline` stroke).
  - `unicorn_mane` (part `"mane"`): flowing rainbow/pastel mane behind head (`HEAD`, z `BACK`, `parallax=0.9`, multi-colored bands in `secondary`, `accent`, `primary`) + forelock curl (`HEAD_OVER`).
  - `unicorn_muzzle` (part `"muzzle"`): soft pink snout patch (`HEAD`, z `HEAD`, order 3, `secondary`, shade `0.3`) + nostrils (`FACE`, `outline`).
  - `unicorn_tail` (part `"tail"`, bone `TAIL`, z `TAIL`): long flowing 3-stripe tail (`secondary`, `accent`, `primary`) reaching `aw + 36` (`> 6 + 32 + 4 = 42`).
  - `unicorn_hooves` (part `"shoes"`, replaces `"shoes"` body part on `LEG_L`, z `FOOTWEAR`, mirror `True`): golden hooves (`primary`, block shading).
- **Alien (`avatar_alien`)**:
  - `alien_antennae` (part `"antennae"`, bone `HEAD`, z `HEAD_OVER`): twin curved stalks with glowing orbs (`primary` stalks, `accent` orbs) + pointed side ears (`tint`).
  - `alien_collar` (part `"collar"`, bone `TORSO`, z `TORSO_OVER` or `TORSO` order 2): V-shaped cosmic space-suit collar and emblem (`secondary` + `accent`).
  - `alien_spots` (part `"spots"`): forehead trilogy of glowing cosmic dots (`HEAD`, z `HEAD`, order 2, `secondary` / `accent`) + cheek markings.
- **Dragon (`avatar_dragon`)**:
  - `dragon_horns` (part `"horns"`, bone `HEAD`, z `HEAD_OVER`): pair of curved golden horns sweeping up and back (`primary`) + head crest spikes (`accent`) + ear frills (`secondary`).
  - `dragon_wings` (part `"wings"`, bone `TORSO`, z `BACK`): bat-like dragon wings spreading out to the sides (`[-0.55*tw .. 1.55*tw]`, well within `expanded_box` `[-1.5*tw .. 2.5*tw]`), outer membrane in `secondary` and inner wing web in `accent` / `primary`.
  - `dragon_snout` (part `"snout"`): scaly snout ridge (`HEAD`, z `HEAD`, order 3, `tint`, shade `-0.12`), nostrils + two small white/gold fangs poking at corners of the mouth (`HEAD`, z `FACE`, `primary`).
  - `dragon_belly` (part `"belly_scales"`, bone `TORSO`, z `TORSO`, order 2): ribbed golden belly plates (`primary` with horizontal scale lines in `accent`).
  - `dragon_tail` (part `"tail"`, bone `TAIL`, z `TAIL`): thick scaly tail sweeping out to `aw + 38` (`> 6 + 44 + 4 = 54`) with dorsal spikes and an arrow/spade tip (`secondary` / `primary`).

### 3. Add Swedish strings & rebuild the content pack
1. In `tools/content_pipeline/pack/strings/sv.json`, add:
   - `"avatar_fox.name": "Räv"`
   - `"avatar_owl.name": "Uggla"`
   - `"avatar_bear.name": "Björn"`
   - `"avatar_robot.name": "Robot"`
   - `"avatar_unicorn.name": "Enhörning"`
   - `"avatar_alien.name": "Rymdvarelse"`
   - `"avatar_dragon.name": "Drake"`
2. Run `python3 tools/content_pipeline/pack/build_pack.py` (which builds version 3, updates `composeApp/src/commonMain/composeResources/files/content_pack.json`, and updates `tools/tests/fixtures/mini_pack.json`).
3. Run `python3 tools/content_pipeline/pack/validate_pack.py` to verify 0 errors and clean stability diff against `published/pack_v2.json`.
4. Update `doc/content/content-pack.md` if any avatar count or table is referenced, and update the comment in `WardrobeScreen.kt:422` (`// Avatar Character Picker`).

### 4. Update unit & instrumented tests
1. `tools/tests/test_pipelines.py`:
   - In `test_tails_clear_left_arm` (`:567`), update the expected list of tailed avatars from `["avatar_cat", "avatar_dog"]` to `["avatar_bear", "avatar_cat", "avatar_dog", "avatar_dragon", "avatar_fox", "avatar_owl", "avatar_unicorn"]`.
2. `composeApp/src/androidHostTest/kotlin/se/lixo/app/content/BundledPackValidTest.kt`:
   - Update `assertEquals(13, pack.avatars.size)` (`:44`).
   - Update `expectedUnlocks` (`:83-90`) to include all 13 avatars and their star thresholds (`cat` -> `null`, `dog` -> `12`, `fox` -> `22`, `knight` -> `30`, `owl` -> `42`, `princess` -> `55`, `bear` -> `72`, `wizard` -> `90`, `robot` -> `112`, `witch` -> `135`, `unicorn` -> `165`, `alien` -> `205`, `dragon` -> `245`).
3. `composeApp/src/androidHostTest/kotlin/se/lixo/app/content/AvatarUnlockByIdTest.kt`:
   - Update `recordLevelCompletion_28plus3Stars_unlocksDogThenKnight` (`:73-77`) to expect `listOf("avatar_dog", "avatar_fox", "avatar_knight")` (since `28 + 3 = 31` stars now also crosses `avatar_fox` at `22⭐`).
   - Add a test `recordLevelCompletion_unlocksDragonAt245Stars` verifying the new top-tier `avatar_dragon` unlock and that all 13 avatars are unlocked by 245 stars (leaving >325 stars of wiggle room in the campaign).
4. `androidApp/src/androidTest/kotlin/se/lixo/app/verify/BundledCatalogRenderTest.kt`:
   - Update `assertEquals(13, content.avatarsOrdered.size)` (`:76`).

## Tests / verification
- **Python pipeline tests**:
  - `pytest tools/tests/test_pipelines.py` (verifies `test_every_template_passes_bounds_and_caps`, `test_avatars_pairwise_distinct`, `test_avatars_have_two_signature_parts`, `test_built_avatars_validate`, `test_tails_clear_left_arm`, `test_bundled_snapshot_up_to_date`, `test_bundled_pack_validates`).
  - `python3 tools/content_pipeline/pack/validate_pack.py`
- **Host unit tests (`androidHostTest` & `commonTest`)**:
  - `./gradlew :composeApp:testAndroidHostTest` (runs `BundledPackValidTest`, `AvatarSilhouetteTest`, `AvatarUnlockByIdTest`, `AvatarTurnGeometryTest`, etc.).
- **Instrumented tests (`emulator-5554`)**:
  - `se.lixo.app.verify.BundledCatalogRenderTest` (renders all 13 bare avatars, all 13 avatars wearing styles 0..7 in every slot, and opposite-hand items).
  - `se.lixo.app.verify.WardrobeScreenContentTest` (`avatarPicker_showsEveryPackAvatar` scrolls/checks every avatar chip in the wardrobe picker).

## Open questions
None.
