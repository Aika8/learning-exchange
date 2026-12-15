# game3d — assets and licences

**Since ADR-0024 the default look uses none of the downloads below**: the world and the people are built in code
(our own work, CC0). The Poly Haven art and the MakeHuman people are used only with `--pbr`.

## Downloaded CC0 art (ADR-0019)

Not in git. `make assets` downloads every file listed in `game3d/assets.lock` (source URL, size, MD5 published by
Poly Haven) into `game3d/assets/` and checks each MD5. Total 198 MB, 248 files.
To change the list: edit `game3d/tools/assets_resolve.py`, run it to regenerate the lock, run `make assets`.

All Poly Haven assets are CC0 1.0 — public domain, no attribution required (https://polyhaven.com/license).
We credit them anyway. No assets from ambientCG, Quaternius or Kenney ended up in use: Poly Haven covered every need
with one licence and stable direct URLs (Quaternius has no stable direct URLs; Kenney/Quaternius are stylised and
clash with PBR).

| Asset | Kind | Source | Licence | Size |
|---|---|---|---|---|
| `qwantani_late_afternoon_puresky` | HDRI sky | [polyhaven.com/a/qwantani_late_afternoon_puresky](https://polyhaven.com/a/qwantani_late_afternoon_puresky) | CC0 | 4.4 MB |
| `Lantern_01` | glTF model (1k textures) | [polyhaven.com/a/Lantern_01](https://polyhaven.com/a/Lantern_01) | CC0 | 1.4 MB |
| `WoodenChair_01` | glTF model (1k textures) | [polyhaven.com/a/WoodenChair_01](https://polyhaven.com/a/WoodenChair_01) | CC0 | 1.1 MB |
| `WoodenTable_01` | glTF model (1k textures) | [polyhaven.com/a/WoodenTable_01](https://polyhaven.com/a/WoodenTable_01) | CC0 | 0.6 MB |
| `book_encyclopedia_set_01` | glTF model (1k textures) | [polyhaven.com/a/book_encyclopedia_set_01](https://polyhaven.com/a/book_encyclopedia_set_01) | CC0 | 3.3 MB |
| `boulder_01` | glTF model (1k textures) | [polyhaven.com/a/boulder_01](https://polyhaven.com/a/boulder_01) | CC0 | 5.8 MB |
| `dutch_ship_medium` | glTF model (1k textures) | [polyhaven.com/a/dutch_ship_medium](https://polyhaven.com/a/dutch_ship_medium) | CC0 | 8.7 MB |
| `fern_02` | glTF model (1k textures) | [polyhaven.com/a/fern_02](https://polyhaven.com/a/fern_02) | CC0 | 1.1 MB |
| `fishermans_hat` | glTF model (1k textures) | [polyhaven.com/a/fishermans_hat](https://polyhaven.com/a/fishermans_hat) | CC0 | 2.3 MB |
| `grass_medium_01` | glTF model (1k textures) | [polyhaven.com/a/grass_medium_01](https://polyhaven.com/a/grass_medium_01) | CC0 | 3.1 MB |
| `island_tree_02` | glTF model (1k textures) | [polyhaven.com/a/island_tree_02](https://polyhaven.com/a/island_tree_02) | CC0 | 46.2 MB |
| `lantern_chandelier_01` | glTF model (1k textures) | [polyhaven.com/a/lantern_chandelier_01](https://polyhaven.com/a/lantern_chandelier_01) | CC0 | 1.5 MB |
| `lifebuoy` | glTF model (1k textures) | [polyhaven.com/a/lifebuoy](https://polyhaven.com/a/lifebuoy) | CC0 | 2.6 MB |
| `rock_moss_set_01` | glTF model (1k textures) | [polyhaven.com/a/rock_moss_set_01](https://polyhaven.com/a/rock_moss_set_01) | CC0 | 1.9 MB |
| `seadogs_compass` | glTF model (1k textures) | [polyhaven.com/a/seadogs_compass](https://polyhaven.com/a/seadogs_compass) | CC0 | 2.7 MB |
| `ship_pinnace` | glTF model (1k textures) | [polyhaven.com/a/ship_pinnace](https://polyhaven.com/a/ship_pinnace) | CC0 | 21.1 MB |
| `shrub_01` | glTF model (1k textures) | [polyhaven.com/a/shrub_01](https://polyhaven.com/a/shrub_01) | CC0 | 6.9 MB |
| `street_lamp_02` | glTF model (1k textures) | [polyhaven.com/a/street_lamp_02](https://polyhaven.com/a/street_lamp_02) | CC0 | 1.9 MB |
| `treasure_chest` | glTF model (1k textures) | [polyhaven.com/a/treasure_chest](https://polyhaven.com/a/treasure_chest) | CC0 | 5.5 MB |
| `vintage_grandfather_clock_01` | glTF model (1k textures) | [polyhaven.com/a/vintage_grandfather_clock_01](https://polyhaven.com/a/vintage_grandfather_clock_01) | CC0 | 2.4 MB |
| `wine_barrel_01` | glTF model (1k textures) | [polyhaven.com/a/wine_barrel_01](https://polyhaven.com/a/wine_barrel_01) | CC0 | 0.9 MB |
| `wooden_barrels_01` | glTF model (1k textures) | [polyhaven.com/a/wooden_barrels_01](https://polyhaven.com/a/wooden_barrels_01) | CC0 | 7.5 MB |
| `wooden_bucket_01` | glTF model (1k textures) | [polyhaven.com/a/wooden_bucket_01](https://polyhaven.com/a/wooden_bucket_01) | CC0 | 2.3 MB |
| `wooden_crate_01` | glTF model (1k textures) | [polyhaven.com/a/wooden_crate_01](https://polyhaven.com/a/wooden_crate_01) | CC0 | 2.3 MB |
| `wooden_crate_02` | glTF model (1k textures) | [polyhaven.com/a/wooden_crate_02](https://polyhaven.com/a/wooden_crate_02) | CC0 | 2.2 MB |
| `wooden_display_shelves_01` | glTF model (1k textures) | [polyhaven.com/a/wooden_display_shelves_01](https://polyhaven.com/a/wooden_display_shelves_01) | CC0 | 0.5 MB |
| `wooden_lantern_01` | glTF model (1k textures) | [polyhaven.com/a/wooden_lantern_01](https://polyhaven.com/a/wooden_lantern_01) | CC0 | 3.8 MB |
| `clay_roof_tiles_02` | PBR texture set (diff, nor_gl, arm, 1k) | [polyhaven.com/a/clay_roof_tiles_02](https://polyhaven.com/a/clay_roof_tiles_02) | CC0 | 2.5 MB |
| `cobblestone_floor_04` | PBR texture set (diff, nor_gl, arm, 1k) | [polyhaven.com/a/cobblestone_floor_04](https://polyhaven.com/a/cobblestone_floor_04) | CC0 | 1.6 MB |
| `dark_wood` | PBR texture set (diff, nor_gl, arm, 1k) | [polyhaven.com/a/dark_wood](https://polyhaven.com/a/dark_wood) | CC0 | 1.7 MB |
| `denim_fabric` | PBR texture set (diff, nor_gl, arm, 1k) | [polyhaven.com/a/denim_fabric](https://polyhaven.com/a/denim_fabric) | CC0 | 1.6 MB |
| `leafy_grass` | PBR texture set (diff, nor_gl, arm, 1k) | [polyhaven.com/a/leafy_grass](https://polyhaven.com/a/leafy_grass) | CC0 | 3.7 MB |
| `marble_01` | PBR texture set (diff, nor_gl, arm, 1k) | [polyhaven.com/a/marble_01](https://polyhaven.com/a/marble_01) | CC0 | 0.5 MB |
| `mossy_rock` | PBR texture set (diff, nor_gl, arm, 1k) | [polyhaven.com/a/mossy_rock](https://polyhaven.com/a/mossy_rock) | CC0 | 3.0 MB |
| `old_wooden_floor_02` | PBR texture set (diff, nor_gl, arm, 1k) | [polyhaven.com/a/old_wooden_floor_02](https://polyhaven.com/a/old_wooden_floor_02) | CC0 | 1.8 MB |
| `plastered_wall_02` | PBR texture set (diff, nor_gl, arm, 1k) | [polyhaven.com/a/plastered_wall_02](https://polyhaven.com/a/plastered_wall_02) | CC0 | 1.9 MB |
| `quatrefoil_jacquard_fabric` | PBR texture set (diff, nor_gl, arm, 1k) | [polyhaven.com/a/quatrefoil_jacquard_fabric](https://polyhaven.com/a/quatrefoil_jacquard_fabric) | CC0 | 2.6 MB |
| `rock_face_03` | PBR texture set (diff, nor_gl, arm, 1k) | [polyhaven.com/a/rock_face_03](https://polyhaven.com/a/rock_face_03) | CC0 | 2.9 MB |
| `weathered_planks` | PBR texture set (diff, nor_gl, arm, 1k) | [polyhaven.com/a/weathered_planks](https://polyhaven.com/a/weathered_planks) | CC0 | 1.8 MB |
| `namaqualand_cliff_01` | glTF model (1k textures) | [polyhaven.com/a/namaqualand_cliff_01](https://polyhaven.com/a/namaqualand_cliff_01) | CC0 | 4.5 MB |
| `rock_07` | glTF model (1k textures) | [polyhaven.com/a/rock_07](https://polyhaven.com/a/rock_07) | CC0 | 2.2 MB |
| `rock_09` | glTF model (1k textures) | [polyhaven.com/a/rock_09](https://polyhaven.com/a/rock_09) | CC0 | 2.0 MB |
| `rock_face_01` | glTF model (1k textures) | [polyhaven.com/a/rock_face_01](https://polyhaven.com/a/rock_face_01) | CC0 | 3.0 MB |
| `rock_face_02` | glTF model (1k textures) | [polyhaven.com/a/rock_face_02](https://polyhaven.com/a/rock_face_02) | CC0 | 3.5 MB |
| `root_cluster_01` | glTF model (1k textures) | [polyhaven.com/a/root_cluster_01](https://polyhaven.com/a/root_cluster_01) | CC0 | 9.5 MB |
| `single_root` | glTF model (1k textures) | [polyhaven.com/a/single_root](https://polyhaven.com/a/single_root) | CC0 | 3.8 MB |

How they are used: `scripts/assets.gd` (paths, fallbacks), `scripts/proc.gd` (`_pbr_for` palette → texture set,
`_person`), `scripts/wayfarer.gd` (the ship's wood: `dark_wood`, `weathered_planks`; ADR-0036), `scripts/archipelago.gd` (sky, harbour props, trees), `scripts/hall.gd` (interior).

## Our own work

| What | Source | Licence |
|---|---|---|
| Island, windmill, wharf, pier and figure meshes; fallback look of everything | Generated in code: `scripts/proc.gd`, `scripts/archipelago.gd`, `scripts/board.gd`, `scripts/hall_room.gd` | Our own work, CC0 |
| Modular half-timbered houses (plinth, frame, windows with shutters, door, tiled roof, chimney, sign) | Generated in code: `scripts/houses.gd`, `scripts/kit.gd`; materials are the Poly Haven sets above | Our own work, CC0 |
| Period costumes of the people (tricorn, bandana, coat and tails, sash, slops, skirt, boots, stockings; cloth and stripe materials) | Generated in code: `scripts/costume.gd`, skinned to the MakeHuman rig | Our own work, CC0 |
| Concept sheets `docs/design/concepts/*.jpg` (reference only, not shipped in the game) | Drawn by an image model from our own brief (`docs/design/concept-prompt.md`), chosen by Aika | Ours; no third-party work copied |
| Grime and wear decal textures | Painted in code from `FastNoiseLite`: `scripts/decals.gd` | Our own work, CC0 |
| Colliders, edge fences, navmesh | Generated in code: `scripts/solid.gd`, `scripts/nav.gd` (Godot `NavigationServer3D`) | Our own work; engine MIT |
| Cloud sea, sail, terrain shaders | `shaders/cloud_sea.gdshader`, `shaders/sail.gdshader`, `shaders/terrain.gdshader` | Our own work, CC0 |
| Noise textures | Generated at runtime by Godot `FastNoiseLite` / `NoiseTexture2D` | Engine feature (MIT), output ours |
| Fallback sky | Godot `ProceduralSkyMaterial` | Engine feature (MIT) |
| Fonts | Godot default font (Noto Sans, OFL) for UI; system Georgia/Times and Menlo/Consolas via `SystemFont` (not shipped) | OFL / OS fonts, not redistributed |
| GUT test framework | `addons/gut` → symlink to `game/addons/gut` (GUT 9.7.1) | MIT |
| Network, i18n, money, book logic | `shared/` → symlinks to `game/scripts/*.gd` | This repo |

No sounds or music. Nothing is taken from existing games: the Poly Haven models are generic real-world objects
(a 17th-century Dutch ship, barrels, lamps), and the world, names and layout are ours.

## MakeHuman villagers (generated, not downloaded)

`sailor`, `trader`, `oldman`, `child` in `assets/models/people/*.glb` are built by `game3d/tools/people/build.sh`
(Blender 4.5 + MPFB 2 add-on + MakeHuman CC0 system assets, makehumancommunity.org). The base mesh, rig and every
clothes, hair, eye and skin asset used are CC0; the clothes are recoloured and the pose set as rest pose by
`restyle.py`. In the game `Costume` replaces the look of those clothes (no denim, prints or fedora) and adds period pieces. MPFB itself is GPL, its output is not. The files are git-ignored like the rest and **`make assets` cannot download them** (it warns, and builds them when
`BLENDER` and `MH_ASSETS` are set). Without them `Costume.stand_in` builds each person in code in the same period costume.

## Animation

The captain and the villagers move with a gait computed in code (`scripts/walker.gd`): a cycle of planted and swinging
feet with two-bone IK on the MakeHuman game-engine rig, feet put on the ground found under them; idle, walk and run
are the same cycle blended by speed. No animation files are downloaded; nothing new was added to `assets.lock` in the
G3D polish pass. `street_lamp_02` is a wall lantern: it now hangs on our own timber post and by house doors.

`ship_pinnace` is the hero's ship «Попутчик» (ADR-0036, amended): `scripts/wayfarer.gd` loads it, scales it and adds the wing sails, crystal, flag and figures. `dutch_ship_medium` is no longer used for her.

## Modelled people (ADR-0048, Proposed) — tools and inputs, 2026-12-15

Aika said yes to these on 15.12.2026. What is committed is our own output (`game3d/people/*.glb`, `people/clips.res`)
and the two source clip files below; the tools and the MakeHuman packs are needed only to rebuild.

| What | Source | Licence | Size | Checksum (SHA-256) |
|---|---|---|---|---|
| Blender 4.5.9 LTS (macOS arm64), a tool, not shipped | https://download.blender.org/release/Blender4.5/blender-4.5.9-macos-arm64.dmg | GPL (what it makes is ours) | 308 MB | `e3a3d7aac381fb4e4d05197f99cd8899484d7e8bc4497c134066e6733f372238` (as published in `blender-4.5.9.sha256`) |
| MPFB 2 (build 20261010), a Blender extension, not shipped | Blender's extension repository (`blender --command extension install mpfb`) | GPLv3 code; what it makes from CC0 assets is CC0 | 83 MB | — (installed by Blender) |
| MakeHuman system assets | https://files.makehumancommunity.org/asset_packs/makehuman_system_assets/makehuman_system_assets_cc0.zip | CC0 (every asset listed CC0 on the pack's page) | 281 MB | `b542127a8e25547c7c29c19f2d1d2adb9a664c80396ecd694095dbc8028a0107` |
| MakeHuman `hair01` (not used yet: the captain's hair is modelled) | https://files.makehumancommunity.org/asset_packs/hair01/hair01_cc0.zip | CC0 (every asset listed CC0) | 228 MB | `49445d69848a313ec41a9970f6a0fe4bcf925c9f1c6ef40a76f119c2e07940c9` |
| MakeHuman `faceunits01` (ARKit-style face units, by Mika Suominen) | https://files.makehumancommunity.org/functional/faceunits01.zip | CC0 (stated per target in `packs/faceunits01.json`) | 0.26 MB | `d113107bd7eb59f3af4df6fc0ec29bfcc593f496d0b336aec14f086a80ce7146` |
| MakeHuman `visemes02` (by Mika Suominen; not used yet) | https://files.makehumancommunity.org/functional/visemes02.zip | CC0 (stated per target in `packs/visemes02.json`) | 0.13 MB | `a69ab6fb95ddd5f56f70acc7e859f5f9c6ae613c527d577ea1571eff2183d29e` |
| Universal Animation Library, Standard (free tier), by Quaternius | https://quaternius.itch.io/universal-animation-library | CC0 1.0 (`License.txt` in the zip; the page: "Free to use in personal, educational and commercial projects. (CC0 License)") | 15.9 MB zip | zip `cc73fc4e495b82958207316596317a3f40b9fa38065bde1027937452da537724` |
| Universal Animation Library 2, Standard (free tier), by Quaternius | https://quaternius.itch.io/universal-animation-library-2 | CC0 1.0 (as above) | 18.7 MB zip | zip `4008ea208a604773a2b2177d965f0f5d3195498b5bf838c3f5785d68e95f2a68` |

itch.io has no stable download address, so the two files the baker reads are kept in the repo:
`game3d/tools/people/vendor/quaternius/UAL1_Standard.glb`, `UAL2_Standard.glb`, their `License.txt` and `SHA256SUMS`
(15 MB; the folder is not imported by Godot). Nothing was paid, no account was made. Credits, though none is
required: animations by **Quaternius** (and Gonzalo Furnier, named on the pack's page); face units by **Mika Suominen**;
bodies from **MakeHuman** by the MakeHuman community.

The only picture a model carries is its painted face (`game3d/people/<role>_<role>_face.png`, written next to the
model by Godot's import): our own work, painted by `tools/people/build_role.py` with colours taken from the pixels of
our own sheet (`docs/design/concepts/07-faces-captain.jpg`); nothing of MakeHuman's textures is in it. Each walking clip's pace is
measured on our own body when it is baked; `tools/people/clips.json` also carries the pace of the library's own
root motion (`*_RM.glb`, in the same zips; not kept in the repo) as the cross-check.

Rebuild a person: `BLENDER -b --python game3d/tools/people/build_role.py -- captain game3d/people/captain.glb`
(the packs unpacked into MPFB's user data folder). Rebake the clips:
`godot --headless --path game3d -s tools/people/bake_clips.gd -- --body=<abs>/game3d/people/captain.glb --out=<abs>/game3d/people/clips.res --clips=<abs>/game3d/tools/people/clips.json <abs>/…/UAL1_Standard.glb <abs>/…/UAL2_Standard.glb`.
