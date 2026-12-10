# Design — the source of truth for how the world looks

Read this before changing the look of anything in `game3d/` (people, buildings, ships, props). The concept sheets in
`docs/design/concepts/` are Aika's approved designs: **the game follows the sheets, not the other way round.**
Palette, light and world notes: `docs/design/game3d-style.md`. Lore: `docs/lore/world-bible.md`.

> Islands: each island is drawn in a technique of its own, chosen by Aika (ADR-0026, 0029) — Spark Harbour in pen
> and ink (the style below), Silk Reach as **katazome**, a Japanese stencil-resist print in several blues, ochre and rust (sheet 28; 27 for the motifs), Amber Cliff
> in **pen and watercolour**, a French travel sketchbook (sheets 29–34), the short sellers' island as **noir** —
> black, white and one red (sheets 35–40; ADR-0030), the index island as a **pastel toy town** (sheets 47–51; ADR-0033), the crypto island as **synthwave pixel art, softened** — sharp edges, texels fixed to the world, no dithering (sheets 41–46;
> ADR-0031). **No real brands**: where a sheet showed a real coin's mark or ticker, the copy here has it covered and
> the game uses its own wind coin. The technique and its colours are a row in
> `game3d/scripts/island_style.gd`. **The captain is redrawn in the technique of every port** by the island's wind
> (ADR-0025); a test holds every technique to that. Pictures: `docs/demo/G3D-techniques.md`.
>
> Amber Cliff is also the one place where **signs carry words** (French): reading them is the point of the island.
> Its sheets (29–33) show more than is built: see the rows below.

## Art style (ADR-0024)
Stylised low-poly: flat colours of the palette, meshes built in code, soft light; people read by **silhouette** (hat,
coat, sash), no faces; an ink outline by default and an engraving mode on **V** (`game3d/shaders/ink.gdshader`).
`Style` (`game3d/scripts/style.gd`) is the switch; `--pbr` is the old realistic look. The concept sheets give the
silhouettes and the colours; their pen line is what the ink outline stands for. Pictures: `docs/demo/G3D-style.md`.

**Characters are told apart by outline.** Reference for the feeling, by Aika: the illustrated sky-pirate books of
The Edge Chronicles — principles only (exaggerated proportions, big hats, long noses, layers of clothes and gear, a
pen line), never their characters or drawings. Builds are in `Costume.BUILDS`; give every new role its own.

## Concept sheets (`docs/design/concepts/`)
Ink-and-watercolour sheets drawn by an image model from our own brief (the brief is at the end of this file). Original
world; nothing is copied from a book, film or game. The palette row at the bottom of each sheet is the game palette.

| Sheet | Who | In the game | Code |
|---|---|---|---|
| `01-captain.jpg` | The young captain | the player | `Costume._r_captain` |
| `02-sailors.jpg` | Tall, stocky and old sailor | strollers on the wharf and on Silk Reach | `_r_sailor`, `_r_sailor2`, `_r_sailor3` |
| `03-mara.jpg` | Mara of the Anchor Order | Mara on the wharf (plans the voyage) | `_r_mara` |
| `04-townsfolk.jpg` | Money-changer, Olva, market woman, old man, child | brokers in the hall, Ольва Перо, the post keeper and strollers | `_r_changer`, `_r_olva`, `_r_trader`, `_r_townsman`, `_r_child` |
| `05-chronicler.jpg` | The Chronicler, an owl scholar — **superseded by `26-chronicler.jpg`**, kept for history | — | — |
| `06-comic-style.jpg` | **The approved style of the dialogue panels** and the look of six heroes there: ink outline, hatching, bright flat colour, sound words, balloons | every talk page (ADR-0027) | `scripts/ui/comic_page.gd`, `comic_frame.gd` |
| `07-faces-captain.jpg` | The young captain, six faces | the player in every talk | `game3d/art/portraits/captain_*.jpg` |
| `08-faces-mara.jpg` | Mara, six faces | Mara's talk | `…/mara_*.jpg` |
| `09-faces-vetla.jpg` | Бабушка Ветла, six faces | the market woman who strolls the square (talk about her basket = an index fund) | `…/vetla_*.jpg` |
| `10-faces-olva.jpg` | Олва Перо, six faces | Olva's talks | `…/olva_*.jpg` |
| `11-faces-old-sailor.jpg` | The old sailor, six faces | the old sailor on the wharf | `…/oldsailor_*.jpg` |
| `12-faces-merchant.jpg` | The merchant, six faces | M. Lenoir at the bureau de change on Amber Cliff | `…/merchant_*.jpg` |
| `13-faces-chronicler.jpg` | Хронист (the Chronicler), six faces | the Chronicler's talks | `…/chronicler_*.jpg` |
| `14-faces-keeper.jpg` | Хранительница лавки, six faces | the post keeper on Silk Reach | `…/keeper_*.jpg` |
| `15-faces-sailor.jpg` | Матрос, six faces | the tall sailor on the wharf | `…/sailor_*.jpg` |
| `16-faces-second-sailor.jpg` | Второй матрос, six faces | the stocky sailor (boatswain) on Silk Reach | `…/sailor2_*.jpg` |
| `17-faces-ship-boy.jpg` | Юнга, six faces | the boy on the square | `…/child_*.jpg` |
| `18-faces-townsman.jpg` | Горожанин, six faces | the old man on the square | `…/townsman_*.jpg` |
| `19-faces-banquiere.jpg` | La banquière, six faces | Mme Sorel, Banque d'Ambre | `…/banquiere_*.jpg` |
| `20-faces-boulangere.jpg` | La boulangère, six faces | Colette, the bakery | `…/boulangere_*.jpg` |
| `21-faces-garcon.jpg` | Le garçon, six faces | Lucien, Café du Phare | `…/garcon_*.jpg` |
| `22-faces-libraire.jpg` | Le libraire, six faces | Anatole, the bookshop | `…/libraire_*.jpg` |
| `23-faces-gardienne.jpg` | La gardienne, six faces | Maëlle, the lighthouse | `…/gardienne_*.jpg` |
| `24-spark-harbour.jpg` | "Sheet 9 — Spark Harbour": the establishing view (mill on a stepped terrace, houses, market square, timber wharf, moored ship, rope bridges to islets, waterfall, crystals) | Spark Harbour; **not all built**: no rope bridges, islets or waterfall yet | `scripts/archipelago.gd` |
| `25-props.jpg` | "Sheet 10 — Props": street lamp, market stall, crate, barrel, rope coil, notice board, chest, scales, ledger, spyglass, anchor, bollard, rope railing, silk rack, five picture signboards | the props of Spark Harbour (low-poly look) | `scripts/props.gd` |
| `26-chronicler.jpg` | "Sheet 5 — The Chronicler", a **new** version: a layered slate-blue feather robe, belts, ink bottle, chained book, lantern. **Replaces `05-chronicler.jpg`** (cream cloak, blue cape) | the Chronicler in the world | `Costume._r_chronicler` |
| `27-silk-katazome.jpg` | Silk Reach, strict **katazome** (Japanese stencil-resist print): indigo `#1f2f5a` and cream `#efe6d2` only, patterns everywhere. **Secondary now**: Aika found it too harsh on the eyes | reference for the motifs (waves, diamonds) | — |
| `28-silk-katazome-loose.jpg` | Silk Reach, **the main sheet**: katazome in a looser manner — several blues (deep indigo, middle, pale), sand and ochre for rock and timber, rust for cloth and accents, cream paper, soft half-tones; patterns only on big things | the technique of Silk Reach (ADR-0029) | `shaders/ink.gdshader` (`tech == 1`), `island_style.gd` row `silk` |
| `29-amber-view.jpg` | Amber Cliff, the establishing view, in **pen and watercolour** (a French travel sketchbook) | the technique of Amber Cliff (ADR-0029); the island's shape is **not rebuilt** to it yet | `shaders/ink.gdshader` (`tech == 2`), row `amber` |
| `30-amber-houses.jpg` | Amber Cliff, the town-house kit: mansard roof, stone base, plaster front, geranium-red door, sea-teal shutters, iron balcony | colours of `AmberCliff.townhouse`; the kit's small house and outside stairs are not built | `scripts/amber_cliff.gd` |
| `31-amber-street.jpg` | Amber Cliff, the street of shops | reference; the game's street is wider and plainer | — |
| `32-amber-lighthouse.jpg` | Amber Cliff, the lighthouse with the keeper's quarters | **not rebuilt**: the game's lighthouse has amber bands and no house | — |
| `33-amber-props.jpg` | Amber Cliff, props: café table and chairs, flower stand, newspaper kiosk, bicycle, lamp, fountain, carousel, market parasol | **not rebuilt** | — |
| `34-amber-technique.jpg` | Amber Cliff, **samples of the technique** with its palette: wall, slate roof, foliage, water, sky, shade | what the watercolour shader is tuned by | `shaders/ink.gdshader` (`tech == 2`) |
| `35-shorts-view.jpg` | The short sellers' island, the establishing view: a tilted slab, leaning towers, red etherite, a pier; **noir** — ink black, paper white, one red `#c4302b` | the island and its technique (ADR-0030) | `scripts/short_isle.gd`, `shaders/ink.gdshader` (`tech == 3`), row `shorts` |
| `36-shorts-people.jpg` | Its people: the broker in a trench coat, the old man with a red armband, the pale youth, the woman with a red scarf | the four islanders; their busts are also their comic portraits (one face each, no expression sheet yet) | `Costume._r_noir_*`, `game3d/art/portraits/noir_*_neutral.jpg` |
| `37-shorts-technique.jpg` | Samples of the technique: hard light, deep shade, slanted rain, fog, the signal red, contrast | what the noir shader is tuned by | `shaders/ink.gdshader` (`tech == 3`) |
| `38-shorts-houses.jpg` | The crooked house kit: skewed plinth and walls, sagging roof, bent chimney, hanging balcony, broken stairs, red doors and windows; small, mansard and tall houses | the island's houses and towers | `ShortIsle.crooked_house` |
| `39-shorts-exchange.jpg` | The Exchange of Falling Prices: a leaning mill with broken blades outside; inside, crooked beams, a gallery and a great red board | the exchange outside; **the inside is not built** (no trading there yet) | `ShortIsle._exchange` |
| `40-shorts-props.jpg` | Props: street lamp with a red lantern, umbrella stand, card table, ticker machine, crooked signpost, lopsided scales, black ship's lantern | lamp, signpost, ship's lantern, umbrella stand and ticker are built; the card table and scales are not | `ShortIsle` |
| `41-crypto-view.jpg` | The crypto island, the establishing view: a night town of neon towers, a ground grid, a striped sun, a pier; **synthwave pixel art**. *Two real coin marks on the original are covered in this copy* | the island and its technique (ADR-0031) | `scripts/crypto_isle.gd`, `shaders/ink.gdshader` (`tech == 4`), row `crypto` |
| `42-crypto-houses.jpg` | The building kit: tower blocks, neon bands and signs, glass walls, antennas, stairs; small house, tall tower, office | the island's towers; outside stairs are not built | `CryptoIsle.tower` |
| `43-crypto-exchange.jpg` | The exchange: outside, a tower "always open" with neon blades; inside, a wall of charts, glowing gears, holograms | the exchange outside; **the inside is not built** (no trading there yet) | `CryptoIsle._exchange` |
| `44-crypto-people.jpg` | People and bots: trader, miner, dreamer, analyst; trading bot, mining bot, news bot. *A real coin mark is covered in this copy* | the islanders and the three robots; their figures are also their comic portraits (one face each) | `Costume._r_crypto_*`, `CryptoIsle.bot`, `game3d/art/portraits/crypto_*`, `bot_*` |
| `45-crypto-props.jpg` | Props: mining machine, ticker board, vending machine, wallet chest, neon palm, **the coin monument — our own wind coin**, a broken neon sign. *Real tickers on the board are covered in this copy* | palm, monument, mining machine, vending machine, ticker board (a chart, no letters) are built; the chest and the neon sign are not | `CryptoIsle` |
| `46-crypto-technique.jpg` | Samples of the technique: how pixels are drawn, dithered glow, the perspective grid, the striped sun, water, pixel shadows | what the pixel shader is tuned by | `shaders/ink.gdshader` (`tech == 4`) |
| `47-index-view.jpg` | **The pastel toy town** — the first look of the index island (ADR-0033, superseded by 0035): a symmetrical town under a glass dome, palace bank, identical mansions, fountain, sky yachts. **Kept for another island** (Aika decides which) | nothing now: the town was rebuilt after sheets 59–66; the technique stays | `shaders/ink.gdshader` (`tech == 5`), `IslandStyle.TECHNIQUES["toy"]` |
| `48-index-houses.jpg` | The toy town's mansion kit: pink walls with mint trim, arched windows, lavender or blue roofs with gold finials | nothing now (kept with sheet 47) | — |
| `49-index-bank.jpg` | The toy town's bank palace, outside and inside | nothing now (kept with sheet 47) | — |
| `50-index-people.jpg` | The toy town's people: the calm rich gentleman, the elegant lady, the retired couple, the child in a sailor suit | nobody now; the costume roles and portraits are kept for the island that gets the technique | `Costume._r_toy_*`, `game3d/art/portraits/toy_*_neutral.jpg` |
| `51-index-technique.jpg` | Samples of the toy technique: glossy plastic and wood, tilt-shift blur, pastel light, soft shadows, gold accents | what the toy shader is tuned by | `shaders/ink.gdshader` (`tech == 5`) |
| `52-race-view.jpg` | The race island, the establishing view: a rock with a banked track round it, a streamlined tower, grandstands with flags, red gates over the track, a second islet with hangars across a suspension bridge, skiffs with speed lines, a sunburst sky; **an art-deco poster** | the island and its technique (ADR-0034); **the hangar islet and the bridge are not built** | `scripts/race_isle.gd`, `shaders/ink.gdshader` (`tech == 6`), row `race` |
| `53-race-buildings.jpg` | The kit: grandstand with a sunburst canopy, pit box, judges' tower, ceremonial gates, pylon, barriers; the main tower with clocks, the entrance | the tower, the pit boxes, the grandstand, the gates and pylons; the entrance complex with turnstiles is not built | `RaceIsle._tower`, `pit_box`, `_grandstand`, `_gate_pylon` |
| `54-race-pitstop.jpg` | The pit stop (a skiff on wheels, the crew, a copper fuel tank on a cart) and a pit box cut open (gallery, gearbox, status board) | the skiff on its stand before a box, the fuel cart; **the inside of the box is not built** (it waits for the mechanics) | `RaceIsle._pit_lane` |
| `55-race-skiffs.jpg` | Four sky skiffs, side and top: №1 Swift Star (navy, ivory, red), №2 Storm (teal, copper), №3 Phoenix (red, copper), №4 Admiral (brass, navy) | the four skiffs, as decoration | `RaceIsle.skiff` |
| `56-race-people.jpg` | Its people: the aviator, the chief mechanic, the crew member, the marshal with signal flags, the spectator | the five islanders; their figures are also their comic portraits (one face each) | `Costume._r_deco_*`, `game3d/art/portraits/deco_*_neutral.jpg` |
| `57-race-props.jpg` | Props: tool trolley, spare air screws, a stack of wheels, fuel barrels, racing flags, stopwatch, cup, loudspeaker | barrels, wheels, air screws, the trolley, the loudspeaker, flags; the stopwatch and the cup are not built | `RaceIsle._props` |
| `58-race-technique.jpg` | Samples of the technique: aerodynamic forms, metal stripes, sun rays, soft gradient, contrast shadows, highlights | what the deco shader is tuned by | `shaders/ink.gdshader` (`tech == 6`) |
| `59-dutch-view.jpg` | The index island, **the second look** (replaces 47–51 on this island): a canal town of the Dutch Golden Age in soft oil paint — stepped gables, a canal with bridges, the exchange with its clock tower, sky ships, amber under the rock | the island and its technique (ADR-0035) | `scripts/index_isle.gd`, `shaders/ink.gdshader` (`tech == 7`), row `index` |
| `60-dutch-houses.jpg` | The canal-house kit: brick and ochre fronts, stepped and bell gables, windows with black or olive shutters, arched doors, tiled roofs in red and slate blue, chimneys, lanterns, iron railings | the houses; the carved ornaments and iron railings are not built | `IndexIsle.house` |
| `61-dutch-exchange.jpg` | The exchange: outside, a stepped brick hall with a windmill on a floating harbour; inside, a courtyard under arcades with a great board and merchants in black | the exchange outside after sheet 59 (classical front, arcade, clock tower); **the courtyard inside and the windmill are not built** | `IndexIsle._exchange` |
| `62-dutch-canal.jpg` | The canal and the quay: lindens, brick paving, mooring posts, an arched bridge, boats | the canal, quay walls, bridges, lindens, boats | `IndexIsle._canal`, `_bridge`, `linden` |
| `63-dutch-people.jpg` | Its people, of every age: the merchant with a ruff, the young woman, the market woman, the young father with a child, the old couple | the seven islanders; their figures are also their comic portraits (one face each) | `Costume._r_oil_*`, `game3d/art/portraits/oil_*_neutral.jpg` |
| `64-dutch-props.jpg` | Props: bench, street lantern, canal boat, barrels, crates, flower boxes, market stall, **the family album**, the stone fountain with coins | bench, lantern, boat, barrels, crates, stall, fountain; the album and the flower boxes are not built | `IndexIsle._props`, `_fountain` |
| `65-dutch-overcast.jpg` | The same town on an **overcast day** (for the falling phase): bare trees, wet stone, dark indigo; quay, bridges, gates, railings | **not built**: it waits for the market's phases (intent 03) | — |
| `66-dutch-technique.jpg` | Samples of the technique: warm evening light, long soft shadows, brickwork, canal and reflections, golden sky, painted figures | what the oil shader is tuned by | `shaders/ink.gdshader` (`tech == 7`) |
| `67-ship-view.jpg` | **The ship «Попутчик»**, the establishing view in flight: two masts, square sails forward, a gaff sail aft, jibs, wing sails that drip, the etherite crystal in a cage under the keel, the black flag. **The one realistic thing in the game** | the ship (ADR-0036) | `scripts/wayfarer.gd` |
| `68-ship-ortho.jpg` | The ship from the side, above, ahead and astern: the rig, the wing sails, the crystal's net, the stern lantern | proportions of hull, masts and wing sails | `Wayfarer.build` |
| `69-ship-stern-bow.jpg` | The carved stern (gallery windows, the wind spirit's face, the name, two lanterns) and the bird figurehead under the bowsprit | stern and figurehead; the carving is suggested with gilded mouldings, not sculpted | `Wayfarer._stern`, `_figurehead` |
| `70-ship-deck.jpg` | The deck from above (forecastle, grating, four guns, barrels, wheel, quarterdeck, anchor) and a cutaway (cabin, hold, gun deck) | the deck and its things; **nothing below deck is built** | `Wayfarer._deck_things` |
| `71-ship-flag-sails.jpg` | The flag — black, ragged, a compass rose over crossed bones (our sign, no skull) — and the wet wing sails with drops | the flag shader and the wing sails with their drops | `shaders/ship_flag.gdshader`, `Wayfarer._wings` |
| `72-ship-monkey.jpg` | The monkey: six expressions; sitting with a spyglass, climbing a rope, running, holding a coin; a red waistcoat, an earring | the monkey's figure, her sitting and running; **the spyglass, the coin and the expressions are not built** | `scripts/monkey.gd`, `scripts/core/monkey_mind.gd` |
| `73-pyramid-view.jpg` | **The pyramid island**, the establishing view: a pastel fairground under a gold-ribbed glass dome on a rock with pastel crystals — carousels, a big wheel, a roller coaster, tents, bunting; balloons and an airship in the sky | the island and its look (ADR-0038); the coaster, balloons and airship are not built | `scripts/pyramid_isle.gd`, `shaders/ink.gdshader` (`tech == 5`), row `pyramid` |
| `74-pyramid-facades.jpg` | Facades and their backs: a pink tent-pyramid, a mint domed pavilion, a block of toy cubes — and the same from behind: raw plywood on grey scaffolding, sandbags, clutter | every building is a front on props | `PyramidIsle` |
| `75-pyramid-rides.jpg` | The rides: carousel, big wheel, wheel of fortune, ticket booth, and the staircase pyramid of booths with a golden pavilion on top. *The booth's lettering is not built: pictograms only* | the rides and the pyramid | `PyramidIsle` |
| `76-pyramid-people.jpg` | Its people as wooden toys: the host in a top hat with a cane, the barker with a megaphone, the happy man with tickets, the worried man counting coins, the grey sweeper | the islanders; their figures are their comic portraits (one face each) | `Costume._r_pyr_*` |
| `77-pyramid-stages.jpg` | **Four stages**: crowded and shining → fewer people → cracked dome, bare plywood, shut stalls → broken dome, bare props, tickets on the ground | the stage by visit count (ADR-0038) | `PyramidIsle.stage` |
| `78-pyramid-props.jpg` | Props: golden ticket, megaphone, tiered coin fountain on scaffolding, balloons, confetti cannon, plywood boards on sandbags, glass shards. *The ticket's lettering is not built* | the island's props | `PyramidIsle` |
| `79-pyramid-technique.jpg` | Samples of the technique: glossy pastel, raw plywood and grey scaffolding, translucent dome glass, cracks, soft even light | what the toy technique is tuned by on this island | `shaders/ink.gdshader` (`tech == 5`) |

**Cut-outs (ADR-0037).** The page does not show the sheets' cuts themselves but figures cut out of their paper:
`godot --headless --path game3d -s tools/cut_portraits.gd` makes `game3d/art/cutouts/*.webp` from
`game3d/art/portraits/*.jpg`; hand corrections and where each sheet's mouth is live in `game3d/data/cutouts.json`.
Run it again after replacing a sheet. Sheets drawn with the faces apart (not overlapping, as the captain's hats do
on sheet 07) cut clean; overlapped brims and shoulders are faded at the cut.

**Dialogue panels (sheets 06–23).** The faces on a page are these drawings, one per emotion, left to right on each
sheet: neutral, happy, surprised, sly, worried, angry. The emotion is chosen per line in `game3d/data/talks.json`.
`game3d/art/portraits/` holds the cut-outs (recut them with the boxes in `docs/demo/G3D-talk.md` if a sheet is
replaced). Lettering and the marks round a head are our own. Sheets 06–12 came later than 01–05 and differ from them
(Mara is younger with a headband, Olva wears a top hat): the 3D figures still follow 01–05 — which one wins is Aika's
call. Speakers **without** an expression sheet are drawn by a plain stand-in (`ComicDoodle`): only the five strollers
of Amber Cliff now — Yann the sailor, Rose the florist, the boy Léo, M. Hector and Inès the student.

**Rendered panels (ADR-0045, Proposed).** `make comic-panels` renders every panel of `data/talks.json` from the
game's own island and people into `game3d/art/comic/` (no text in them; the page letters over them). In `two`, `low`
and `close` shots everybody with a portrait is that portrait (the line's emotion) laid over the rendered place, kept
clear of the balloons; painted cards and ovals fade into the place at their edges. The faceless 3D figures appear in
`wide` shots, turned three-quarters to the camera, and for people with no portrait yet. Where a 3D figure still
follows an older sheet (Mara, Olva: see above), a wide shot and a close-up of one talk show both looks. To go back to
the assembled frames, delete the files.

Sheets 24 and 25 cover the establishing view and the props. Still not drawn (the brief's sheets 6–8): the houses
kit, the Wind Exchange inside and out, the ship «Попутчик»; and nothing yet for Silk Reach, Amber Cliff's town or its
five strollers. When sheets arrive, put them here with the next number, add a row above, and rebuild to match.

## How a sheet becomes a character (`game3d/scripts/costume.gd`)
- A role is one function `_r_<role>` that reads like the sheet: recolour the person's own clothes, then put garments on.
- Garments are simple shapes skinned to one bone each, all one mesh per person: `_open_coat`, `_coat_sleeves`,
  `_waistcoat`, `_sash`, `_breeches`, `_slops`, `_boots`, `_stockings`, `_long_skirt`, `_apron`, `_shawl`, hats
  (`_tricorn`, `_wide_hat`, `_bandana`, `_knit_cap`, `_beret`, `_kerchief`, `_headscarf`), accessories (`_pouch`,
  `_spyglass`, `_medallion`, `_chart`, `_satchel`, `_buckles`).
- People are built whole in code on a small skeleton (`Costume.stand_in`), faceted and faceless; the same role
  function also dresses a MakeHuman person in the `--pbr` look. The Chronicler is an owl with no human under the feathers.
- Check your work against the sheet: `godot --path game3d --resolution 1600x900 -- --people=<dir>` makes the line-up.

## How agents check a look change
Before Aika sees a look change, it goes through `docs/design/look-check.md`: the machine checks in `make test-game3d`
(colours against the palettes written on the sheets, `game3d/data/look/sheets.json`; no balloon over a face), then
`make sheet-check ROLE=<role>|ISLAND=<id>` before and after (the sheet next to the render) and `make look-golden`
(one key view per island, `game3d/tests/golden/`), then a reviewer subagent that did not write the change answers the
yes/no checklist of that page. Aika gets the before/after pairs of anything the sheets do not cover. What the checks
flagged when they were written is listed there and in `game3d/data/look/known.json` (follow-ups).

## Rules
- Keep to the sheet's silhouette first (hat, coat length, sash, boots), colours second, small detail last.
- Colours come from the palette row on the sheets; no new hues without a reason written in `DECISIONS.md`.
- No user-visible words on clothes or signs (pictograms only), no modern garments, no logos.
- Do not copy characters, ships or towns from existing games, films or books. The sheets are ours; inspiration from the
  age of sail and from old illustrated travel journals is fine.
- A design change that the sheets do not cover is a question for Aika, not a guess.

## The brief the sheets were drawn from
World: people lifted islands into the sky on glowing crystals of etherite and live above a sea of clouds; ships carry
an etherite crystal in a brass cage under the keel and sails of wind silk; Spark Harbour is a small trading town round
the Wind Exchange, a windmill with a glowing price board; age of sail, cosy and a little shabby, never grim.
Style: pen-and-ink line with cross-hatching over flat watercolour, like an antique illustrated travel journal; chunky
readable silhouettes, slightly exaggerated proportions, everything patched and lived-in.
Sheet rules: one sheet per image, 16:9, off-white paper, neutral pose, orthographic front / side / back, hand-written
labels, palette swatches with hex codes. The full prompt (ten sheets) is in `docs/design/concept-prompt.md`.
