# 063 — Distinct character shapes, brown bear with big round belly, mechanical robot arms & metallic grey swatch

**Type**: feature  
**Depends on**: 061

## Goal
Make the avatar characters — especially Bear (`Björn`), Knight (`Riddare`), and Robot (`Robot`) — clearly distinguishable in shape and silhouette even when wearing full equipment (hat, shirt, gloves, pants, shoes, held items). Ensure bears are brown with a big round belly, robots have mechanical arms, the wardrobe colour bar has a first "no tint (avatar default)" option (`tintHex = null`) alongside metallic-grey and brown swatches, and switching characters resets to each character's own default colour.

## Context
- **Why Bear, Knight, and Robot look too similar with items equipped (`temp/verify/059_060_061/lixo_screenshots/verify021/avatar_avatar_{bear,knight,robot}_style0.png`)**:
  1. **Near-identical boxy proportions**:
     - `avatar_robot` (`TORSO [92,80], ARM [42,80], LEG [42,74], HEAD [62,52]`, width `176`), `avatar_knight` (`TORSO [100,88], ARM [46,86], LEG [44,84], HEAD [56,54]`, width `192`), and `avatar_bear` (`TORSO [108,82], ARM [46,76], LEG [48,68], HEAD [64,58]`, width `200`) all use similar wide rectangular boxes from `body_parts(sizes)` (`tools/content_pipeline/pack/templates/avatars/body.py:63-130`).
  2. **Equipped items cover the signature parts**:
     - `ARMOR_SHIRT` items draw a rectangular block on `TORSO` at `z = TORSO_OVER` (`order = 0`) and sleeves on `ARM_L` (`z = ARM`, `order = 1`, covering `0..0.6*ah`). Because `bear_belly`, `knight_breastplate`, and `robot_core` sit on `z = TORSO` (`order = 2`) strictly inside `0..tw × 0..th`, equipping any shirt completely hides them and turns all three torsos into the same flat rectangle.
     - `HAT` items draw a brim across `y in [-10, 2]` on `HEAD` (`z = HAT`). Because `bear_ears` (`circle(0.14*w, 0.04*h, 0.18*w)` on `z = HEAD`) and `robot_antenna` (`x = 0.5*w` on `z = HEAD_OVER`) sit at the top-centre of the head, hats cover them almost completely.
     - `robot_joints` (`tools/content_pipeline/pack/templates/avatars/extras.py:781-800`) only draws two thin flat strips on the upper arm, while the robot's arms and hands themselves are standard human cloth sleeves and flesh hands (`body_parts`).
  3. **Bear is grey-beige instead of brown and lacks a protruding round belly**:
     - In `tools/content_pipeline/pack/templates/avatars/avatar_bear.json:6`, `skinHex` is `"#D7CCC8"` (light grey-beige). Because `body_parts` uses role `"skin"` for the torso and upper arms and `"outline"` for `"pants"`, the bare bear looks like it is wearing a beige T-shirt and dark grey slacks (`bare_avatar_bear.png`), and its belly is just a flat circle painted inside a square box.
  4. **Missing "no tint (avatar default)", metallic-grey, and brown colour swatches & sticky `tintHex` across character switches**:
     - `WardrobeScreen.kt:238,332` types `onCustomizeBaseTraits: (Long, Int, Int) -> Unit` (non-null `Long`), and `:337` hardcodes `val tintChoices = listOf(0xFFF5A623L, 0xFF3498DBL, 0xFF2ECC71L, 0xFF9B59B6L, 0xFFE74C3CL)` (orange, blue, green, purple, red). There is no option for `tintHex = null` ("no tint / avatar default"), nor are **metallic grey** (`0xFF90A4AEL`, Robot's `#90A4AE`) or **brown** (`0xFF6D4C41L`, Bear's `#6D4C41`) in the list.
     - `Repositories.kt:565` (`selectAvatarOnActiveProfile`) keeps `profile.appearance.tintHex` unchanged when switching `avatarId`. Once a player taps any colour swatch on one character (e.g. orange on Cat), switching to Bear, Knight, or Robot paints all of them orange, erasing their natural colours (`defaultTintHex`) with no way to reset `tintHex` back to `null` (avatar default).

## Steps

### 1. Add first "no tint (avatar default)" option (`null`), metallic-grey & brown swatches, and reset `tintHex` when switching character
1. **`composeApp/src/commonMain/kotlin/se/lixo/app/ui/screens/wardrobe/WardrobeScreen.kt`**:
   - Change `onCustomizeBaseTraits` parameter type on `WardrobeScreen` (`:238`) and `WardrobeColumnContent` (`:332`) from `(Long, Int, Int) -> Unit` to `(Long?, Int, Int) -> Unit` (matching `LixoRepository.customizeBaseAppearanceOnActiveProfile(tintHex: Long?, eyeIndex: Int, smileIndex: Int)`).
   - Extract the base swatch list to a top-level constant `WARDROBE_TINT_CHOICES: List<Long?>` with `null` ("ingen tint / avatar default") as the **first** choice:
     ```kotlin
     val WARDROBE_TINT_CHOICES: List<Long?> = listOf(
         null,        // Ingen tint (avatar default: activeAvatar.defaultTintHex)
         0xFFF5A623L, // Orange
         0xFF6D4C41L, // Brun (Bear)
         0xFF90A4AEL, // Metallgrå (Robot)
         0xFF3498DBL, // Blå
         0xFF2ECC71L, // Grön
         0xFF9B59B6L, // Lila
         0xFFE74C3CL  // Röd
     )
     ```
   - For each `hex` in `WARDROBE_TINT_CHOICES`:
     - Selection check is `val isSelected = profile.appearance.tintHex == hex` (so when `profile.appearance.tintHex == null`, the first `null` swatch is selected; when a custom `tintHex` is chosen, that swatch is selected).
     - Swatch background colour is `val swatchColor = (hex ?: parseContentHex(activeAvatar.defaultTintHex))?.let(::Color) ?: Color.Gray`, and when `hex == null` render `LixoIcon(icon = LixoIcons.Close, tint = LixoColors.TextPrimary, size = 14.dp)` centred inside the swatch (with `LixoColors.Border` when unselected) so it clearly represents "no custom tint / avatar default" even on characters whose `defaultTintHex` matches another swatch (e.g. Cat `#F5A623`).
     - Tapping the first swatch passes `null` to `onCustomizeBaseTraits(null, (profile.appearance.eyeIndex + 1) % 2, profile.appearance.smileIndex)`, restoring `profile.appearance.tintHex = null` (avatar default).
   - Make the swatch `Row` (`:395`) horizontally scrollable (`Modifier.horizontalScroll(rememberScrollState())`) so all swatches fit cleanly on narrow screens (`360dp`), and add a `testTag` on each swatch (`"wardrobe_tint_swatch_default"` when `hex == null`, `"wardrobe_tint_swatch_${hex.toString(16)}"` otherwise).
2. **`composeApp/src/commonMain/kotlin/se/lixo/app/data/repository/Repositories.kt`**:
   - In `selectAvatarOnActiveProfile(avatarId: String)` (`:565-578`), when switching to a different `avatarId` (`profile.appearance.avatarId != avatarId`), reset `tintHex = null` on `profile.appearance`:
     ```kotlin
     appearance = profile.appearance.copy(
         avatarId = avatarId,
         tintHex = if (profile.appearance.avatarId != avatarId) null else profile.appearance.tintHex
     )
     ```
     This ensures that selecting Bear immediately renders Bear in its default brown (`#6D4C41`), selecting Robot renders Robot in metallic grey (`#90A4AE`), and selecting Knight renders Knight in peach (`#F2C29B`), while still allowing the player to pick any custom tint swatch afterwards.

### 2. Redesign Bear (`avatar_bear`): Brown fur, big round belly (`runda stora mage`), wide ears & rounded paws
1. **`tools/content_pipeline/pack/templates/avatars/avatar_bear.json`**:
   - Change `skinHex` from `"#D7CCC8"` to rich brown `"#5D4037"` (so torso and arms are brown fur, not a beige shirt), keep `defaultTintHex: "#6D4C41"`, and set `palette`: `primary: "#E6CCB2"` (warm tan belly/muzzle), `secondary: "#3E2723"` (dark espresso nose/claws), `accent: "#FFA000"`.
   - Update `bones` to make Bear the widest, roundest, stockiest character:
     `{"HEAD": [68, 56], "TORSO": [116, 84], "ARM": [48, 72], "LEG": [50, 62]}` (silhouette `212 × 203.5` au).
   - Set `extras`: `["bear_ears", "bear_snout", "bear_belly", "bear_arms", "bear_legs", "bear_tail"]`.
2. **`tools/content_pipeline/pack/templates/avatars/extras.py` (Bear parts)**:
   - **`bear_belly`** (part `"belly"`):
     - On `TORSO`, `z = TORSO`, `order = 2`: wide rounded brown belly sides (`ellipse(0.5 * tw, 0.54 * th, 0.68 * tw, 0.48 * th)`, role `"tint"`, `shading = "gradient"`) and large round warm-tan belly patch (`ellipse(0.5 * tw, 0.56 * th, 0.44 * tw, 0.40 * th)`, role `"primary"`, `order = 3`).
     - On `TORSO`, `z = TORSO_OVER`, `order = 10` (so the round belly silhouette stays visible even when wearing a rectangular `ARMOR_SHIRT`!):
       - Left and right rounded pot-belly side bulges extending past the rectangular torso edge (`[-0.16 * tw .. 0.06 * tw]` and `[0.94 * tw .. 1.16 * tw]`, `y in [0.22 * th, 0.94 * th]`, role `"tint"`, `stroke = ("outline", 1.5)`).
       - Rounded pot-belly bottom curve hanging slightly below the shirt hem (`ellipse(0.5 * tw, 0.88 * th, 0.54 * tw, 0.20 * th)`, role `"tint"`, plus an inner tan belly arc `ellipse(0.5 * tw, 0.86 * th, 0.36 * tw, 0.14 * th)`, role `"primary"`, `order = 11`) and a fluffy brown/tan chest fur tuft at the neckline (`y in [-0.02 * th, 0.16 * th]`).
   - **`bear_ears`** (part `"ears"`):
     - Move the round ears outward to the upper side corners of the head (`cx = 0.02 * w` and `0.98 * w`, `cy = 0.16 * h`, outer radius `0.22 * w` in `"tint"` `shade = -0.14` with `"outline"` stroke, inner radius `0.12 * w` in `"primary"`, on `z = HEAD_OVER`) so they protrude horizontally (`[-0.20 * w .. 1.20 * w]`) well clear of every `HAT` brim.
   - **`bear_snout`** (part `"snout"`):
     - Add chubby round side-cheeks (`ellipse(0.06 * w, 0.66 * h, 0.18 * w, 0.22 * h)` and mirrored at `0.94 * w` on `z = HEAD`, `order = 2`, role `"tint"`) so Bear's head has a wide, round teddy/grizzly cheek contour, plus a larger oval tan muzzle (`ellipse(0.5 * w, 0.72 * h, 0.28 * w, 0.20 * h)`, `"primary"`, `order = 3`), big dark nose (`ellipse(0.5 * w, 0.58 * h, 0.12 * w, 0.08 * h)`, `"secondary"` on `z = FACE`), and vertical philtrum line.
   - **`bear_arms`** (replaces `"arms"` on `ARM_L`, `mirror = True`):
     - Rounded full-length brown fur arms (`round_rect(-0.08 * aw, 0.02 * ah, 1.16 * aw, 0.78 * ah, 0.35 * aw)`, role `"tint"`, `z = ARM`, `order = 0`) + furry shoulder tufts (`z = ARM`, `order = 3`, sticking out at the outer shoulder edge so the rounded furry arm contour shows past sleeves) and dark bear claws on `HAND_L` (`z = HAND`, `order = 2`, role `"secondary"`).
   - **`bear_legs`** (replaces `"pants"` on `LEG_L`, `mirror = True`):
     - Rounded brown furry bear haunches (`round_rect(-0.08 * lw, 0, 1.16 * lw, 0.78 * lh, 0.25 * lw)`, role `"tint"`, `shade = -0.08`, `z = LEGS`, `order = 1`) so bare Bear has brown fur legs instead of dark grey human trousers, while equipping any `PANTS` item still hides `"pants"` cleanly.
   - **`bear_tail`** (part `"tail"` on `TAIL`):
     - Ensure `max_x` reaches `aw + 20 = 68` (`> 6 + 48 + 4 = 58`) with a larger round pom-pom (`circle(aw + 12, 6, 10)`) so `test_tails_clear_left_arm` passes.

### 3. Redesign Robot (`avatar_robot`): Mechanical segmented arms (`mekaniska armar`), clamp hands & side transceivers
1. **`tools/content_pipeline/pack/templates/avatars/avatar_robot.json`**:
   - Update `bones` to a wide angular monitor head and slimmer mechanical chassis/limbs:
     `{"HEAD": [68, 48], "TORSO": [88, 78], "ARM": [38, 84], "LEG": [38, 76]}` (silhouette `164 × 203.5` au — 28 au narrower than Knight and 48 au narrower than Bear).
   - Set `extras`: `["robot_antenna", "robot_visor", "robot_core", "robot_arms", "robot_joints", "robot_claws", "robot_legs"]`.
2. **`tools/content_pipeline/pack/templates/avatars/extras.py` (Robot parts)**:
   - **`robot_arms`** (replaces `"arms"` on `ARM_L`, `z = ARM`, `mirror = True`):
     - Instead of a human cloth sleeve, draw a narrow dark steel hydraulic shaft (`rect(0.24 * aw, 0, 0.52 * aw, 0.92 * ah)`, role `"outline"`, `shade = 0.15`) with twin vertical piston rods (`rect(0.12 * aw, 0.08 * ah, 0.14 * aw, 0.78 * ah)` and `rect(0.74 * aw, 0.08 * ah, 0.14 * aw, 0.78 * ah)`, role `"secondary"`) and horizontal accordion joint rings.
   - **`robot_joints`** (part `"shoulder_bolts"`, bone `ARM_L`, `z = ARM`, `mirror = True`, `order = 4` — drawn **above** `ARMOR_SHIRT` sleeves so the mechanical arms remain unmistakable even with shirts and gloves equipped):
     - **Mechanical shoulder servo dome**: bolted octagonal/round shoulder rotor (`ellipse(0.18 * aw, 0.16 * ah, 0.36 * aw, 0.15 * ah)`, role `"secondary"`, `stroke = ("outline", 1.5)`) protruding out to `-0.18 * aw` with a glowing orange/cyan servo hub (`circle(0.18 * aw, 0.16 * ah, 0.14 * aw)`, role `"accent"`).
     - **Segmented mechanical elbow & forearm hydraulic piston (`0.46 * ah .. 0.76 * ah`)**:
       - Heavy metallic elbow cylinder (`round_rect(-0.20 * aw, 0.48 * ah, 1.40 * aw, 0.15 * ah, 4)`, role `"secondary"`, `stroke = ("outline", 1.5)`) with central pivot bolt (`circle(0.50 * aw, 0.555 * ah, 0.11 * aw)`, role `"primary"`) and side hydraulic damper struts (`rect(-0.16 * aw, 0.28 * ah, 0.14 * aw, 0.44 * ah)`, role `"secondary"`, `stroke = ("outline", 1.2)`).
       - Forearm cuff ring (`round_rect(-0.14 * aw, 0.66 * ah, 1.28 * aw, 0.10 * ah, 3)`, role `"secondary"`, `stroke = ("outline", 1.2)`).
   - **`robot_claws`** (replaces `"hands"` on `HAND_L`, `z = HAND`, `mirror = True`):
     - C-shaped metallic pincer/clamp (`poly` outer wrench jaw from `(0.0, 0.10*hh)` to `(-0.16*hw, 0.55*hh)` to `(0.18*hw, 0.98*hh)` and inner jaw from `(1.0*hw, 0.10*hh)` to `(1.16*hw, 0.55*hh)` to `(0.82*hw, 0.98*hh)`, role `"secondary"`, `stroke = ("outline", 1.5)`, plus wrist rotary ring in `"accent"`).
   - **`robot_antenna`** (part `"antenna"` on `HEAD`, `z = HEAD_OVER`):
     - Keep the top antenna rod + glowing cyan orb (`circle(0.5 * w, -0.38 * h, 0.10 * w)`), and enlarge the side ear-bolts into **protruding side transceiver coils with glowing cyan tips** extending to `-0.26 * w` and `1.26 * w` at `y = 0.28 * h .. 0.64 * h` (well below any hat brim!).
   - **`robot_visor`** (part `"visor"` on `HEAD`):
     - Wide glowing cyan eye-visor bar (`round_rect(0.08 * w, 0.12 * h, 0.84 * w, 0.14 * h, 3)`, `"primary"`, `stroke = ("outline", 1.2)`) + segmented metallic jaw grille (`z = HEAD`, `order = 3`) + side chassis corner bolts.
   - **`robot_core`** (part `"chest_core"` on `TORSO`):
     - In addition to the chest power core (`z = TORSO`, `order = 2..4`), add side chassis exhaust vents and waist hydraulic pistons at the edges (`[-0.10 * tw .. 0.04 * tw]` and `[0.96 * tw .. 1.10 * tw]`, `z = TORSO_OVER`, `order = 10`) and a metallic neck collar ring (`z = TORSO_OVER`, `order = 10`) so Robot's mechanical chassis shows around equipped shirts.
   - **`robot_legs`** (replaces `"pants"` on `LEG_L`, `mirror = True`):
     - Segmented metallic leg struts with knee bolts (`role = "secondary"` and `"accent"`) when bare.

### 4. Redesign Knight (`avatar_knight`) & refine remaining characters' shapes when equipped
1. **Knight (`avatar_knight` in `extras.py`)**:
   - **`knight_pauldrons`**: Make the shoulder pauldrons larger, tiered, and winged/scalloped (`z = ARM`, `order = 4`, `mirror = True`), sweeping from `(-0.32 * aw, 0.24 * ah)` up to a raised outer shoulder guard crest at `(-0.24 * aw, -0.20 * ah)` and across to `(1.18 * aw, 0.22 * ah)` in steel `"secondary"` with `"outline"` stroke, a bold crimson heraldic stripe (`"accent"`), and steel rivets.
   - **`knight_breastplate`**: Add a raised steel gorget / neck-armour collar at `y in [-0.06 * th, 0.14 * th]` and plated waist tassets at `y in [0.78 * th, 0.98 * th]` on `z = TORSO_OVER` (`order = 10`) so the knight's plate armour is visible above and below equipped shirts.
   - **`knight_sideburns`**: Add steel helmet temple-guards protruding at the sides of the head (`[-0.14 * w .. 0.08 * w]` and `[0.92 * w .. 1.14 * w]`, `y in [0.18 * h, 0.62 * h]`, `z = HEAD_OVER`, role `"secondary"`, `stroke = ("outline", 1.2)`) alongside the brown sideburns and cleft chin shadow.
2. **Other animal & fantasy characters (`extras.py` & `avatar_*.json`)**:
   - Replace the default dark-grey human trousers (`"pants"` in `"outline"` role) and contrasting shirt-sleeve look on bare animals (`cat`, `dog`, `fox`, `owl`, `dragon`, `unicorn`) with animal fur/feather/scale leg parts (`_part("pants", ...)` in `"tint"` / `"primary"`) and natural fur/feather/scale `skinHex` tones, so bare animals look like animals instead of wearing human slacks, while equipping `PANTS` items still replaces `"pants"` via `hidesParts`.
   - Ensure every character has head/body features that extend outside the standard hat brim (`y in [-10, 2]`) and shirt rectangle (`0..tw × 0..th`):
     - **Owl (`avatar_owl`)**: Wider ear tufts (`-0.26 * w` and `1.26 * w`), rounded feathered body sides on `TORSO_OVER` (`[-0.12 * tw .. 1.12 * tw]`), and talons replacing `"shoes"`.
     - **Dragon (`avatar_dragon`)**: Wider bat-wings (`dragon_wings` reaching `-0.48 * tw` and `1.48 * tw` on `z = BACK` so the wings clearly silhouette past the arms from the front even with a shirt equipped), wider side ear-frills (`-0.24 * w` and `1.24 * w`), and spiked neck/tail details.
     - **Fox (`avatar_fox`)**: Wider pointed cheek fur tufts (`-0.18 * w` and `1.18 * w` on `HEAD_OVER`) and fluffy chest bib tuft at the collar (`TORSO_OVER`, `order = 10`).
     - **Cat (`avatar_cat`) & Dog (`avatar_dog`)**: Wider cheek whiskers/tufts on Cat and wider floppy ears on Dog (`-0.22 * w` and `1.22 * w`).
     - **Alien (`avatar_alien`)**: Wide-splayed curved antennae (`-0.16 * w` and `1.16 * w`) and high flared cosmic collar (`TORSO_OVER`, `order = 10`).

### 5. Rebuild content pack & verify stability
1. Run `python3 tools/content_pipeline/pack/build_pack.py` to regenerate `out/content_pack.json`, `composeApp/src/commonMain/composeResources/files/content_pack.json`, and `tools/tests/fixtures/mini_pack.json`.
2. Run `python3 tools/content_pipeline/pack/validate_pack.py` to confirm 0 validation or stability errors.

## Tests / verification
- **Python pipeline tests (`pytest tools/tests/test_pipelines.py`)**:
  - `test_every_template_passes_bounds_and_caps`, `test_avatars_pairwise_distinct`, `test_avatars_have_two_signature_parts`, `test_tails_clear_left_arm`, `test_body_parts_standard_matches_legacy`, `test_bundled_pack_validates`.
  - Add `test_bear_is_brown_with_round_belly_and_robot_has_mechanical_arms`:
    - Asserts `avatar_bear` has brown `skinHex` (`#5D4037`) and `defaultTintHex` (`#6D4C41`), and `belly` part has layers on `TORSO_OVER` extending wider than `[0, tw]` so the round belly is visible with a shirt equipped.
    - Asserts `avatar_robot` has custom mechanical `arms`, `hands`, and `shoulder_bolts` (`order >= 4` on `ARM` so mechanical joints draw over shirt sleeves).
- **Host unit tests (`./gradlew :composeApp:testAndroidHostTest`)**:
  - `AvatarSilhouetteTest`: all 13 avatars have pairwise-distinct silhouettes (`everyAvatarHasDistinctSilhouette`) and `styleZeroOutfitFitsEveryBody` passes; add `bearKnightRobot_remainDistinctWhenEquippedWithStyleZero` verifying that with `STYLE_0_EQUIPPED`, Bear, Knight, and Robot differ in placed layer bounds and visible avatar part layers on `TORSO_OVER` / `ARM` / `HEAD_OVER`.
  - `LixoEnginesTest` / `ProfileStoreTest`: add unit test verifying `selectAvatarOnActiveProfile` resets `tintHex` to `null` when switching to a different character so Bear defaults to brown and Robot defaults to metallic grey, and that `WARDROBE_TINT_CHOICES` has `null` (no tint / avatar default) as its first element alongside metallic grey (`0xFF90A4AEL`) and brown (`0xFF6D4C41L`).
- **Instrumented tests (`emulator-5554`)**:
  - `se.lixo.app.verify.BundledCatalogRenderTest`: renders all 13 bare avatars and all 13 avatars wearing styles 0..7, confirming Bear, Knight, and Robot are visually distinct both bare and equipped.
  - `se.lixo.app.verify.WardrobeScreenContentTest`: add test verifying that the first colour swatch (`wardrobe_tint_swatch_default`) resets `profile.appearance.tintHex` to `null` (avatar default), and that the metallic-grey (`0xFF90A4AEL`) and brown (`0xFF6D4C41L`) colour swatches exist and can be selected in the wardrobe.

## Open questions
None.
