# Xenomorph (Minecraft 1.20.1 / Forge 47.3)

127 xenomorph castes (+ Predator, Engineer, facehuggers, chestbursters, eggs). Procedural models/textures, no external deps.

## Play
- Creative tab **Xenomorph**: spawn eggs, resin, tools. Build: JDK 17, `./gradlew build` (or `gradlew.bat`). Smoke tests: `mkdir -p run/gameteststructures && cp tools/gameteststructures/* run/gameteststructures/` once, then `./gradlew runGameTestServer`. Xenos fight with the terrain: higher ground (+25%), blows from behind (+20%), hunting in the dark (+10%), and prey standing at a drop gets shoved off the edge. Raids now sound a warden rumble to players near the target.
- **Hives** generate underground in new overworld chunks (resin cave, eggs, queen, brood, cocooned hosts). Kinds: classic, pathogen, protomorph, neomorph, red, K-Series, clone. Find them: `/xenomorph hive [list|tp]` (op) or the **Hive Locator**. **Motion Tracker** pings xenos within 48 blocks.
- **Factions** fight each other (classic, red, pathogen, neomorph, protomorph, deacon, clone, K-Series, white hybrid, rogue king, Predator/Engineer) and every other hostile mob.
- **Life cycle**: egg → facehugger → embryo → chestburster; the form depends on the host species (DNA reflex). Cut embryos out with the **Surgical Kit**.
- **Gear**: Pulse Rifle, Flamethrower, Acid Spear (acid gland + sticks), Shed Skin (dropped on molt; 3 → acid gland), Mutagen (acid gland + fermented spider eye + glowstone dust + bottle; use on a creature to mutate it into its xenomorph mutant), Xenopedia (book + acid gland; right-click a xeno for its stats and attack list), held Motion Tracker beeps faster the closer a contact is, Acid-Neutralizing Suit (resin), Acid Gland / Royal Jelly drops. Xenos burn (except fire-resistant castes).
- **Behaviour**: unique attacks per caste, weight/ferocity, wall climbing, ceiling ambush, melting corpses, boss bars + boss theme for giants, pack flanking, stalking (freeze under the prey's gaze), drifting out of bright light, acid-blood spray, saliva, hit-stop and attack footwork, embryo symptoms before the burst.
- **Hives** open to the surface through a resin-floored ramp tunnel (existing hives get one on the next regrow pass), regrow eggs, creep resin over nearby stone/dirt/wood, and hum with drips and hisses.
- Config: `config/xenomorph-common.toml` (hive rarity, acid armor damage, ceiling ambush, damage multiplier, fight other monsters, hive creep, hive raids, difficulty preset easy/normal/nightmare).

Mutant lineage: xenomorph versions of the Mutant Monsters mutants (Hulk, Bone, Blast, Void, Frost) and Mutant More mutants (Wither, Blaze, Shulker, Husk, Hoglin, Frozen, Jungle), all with the inner-jaw bite, tail, acid blood and DNA-reflex births (a one-in-six chance when the host is the vanilla counterpart), plus their abilities (seismic slam, throw, roar, arrows, rib crush, chain explosions + minions, teleport, clones, tele-smash, block throw). Rare in classic hives.

Also: host-derived strains (gorilla, rhino, crocodile, scorpion, snake, mantis, saurian, lion-worm, jockey), aquatic strains (dolphin, shark, beluga, swimmer: they swim and dry out on land), burster variants (giant, multi, body, queen), Abomination, Larva, Earth xeno, Necromorph and Terminator crossovers, octo and flying facehuggers, seven per-family voices, the Spider Pig (feed a pig a fermented spider eye, then use Mutagen on it) and rare ruined Derelict Laboratories with Mutagen (config `labs`).

Godzilla-morph (boss, 1000 hp): acid beam that sweeps and dissolves blocks where it lands (needs mobGriefing; config `acidMelt`), and a tail that keeps laying facehuggers. Spawns very rarely in the overworld.

Source notes and gaps: `docs/RESEARCH.md`.

## How they move and fight

- **Movement**: crawl through one-block gaps, kick off walls, run along ceilings, leap gaps and fences, swim and drag prey under; winged queens fly and dive.
- **Styles** (shown by the Xenopedia): *skirmishers* hit and run, *lurkers* lie flat in resin until prey comes close, *bulwarks* advance behind the crest (strike them from behind), *packs* circle while one or two attack, *brutes* just come.
- **They learn**: repeated melee, arrows, fire or shield blocks make them dodge, weave, keep out of the flames or rip the shield away with the tail.
- **Attacks chain** into strings of blows; badly wounded prey is pinned and executed with the inner jaw. **Tap sneak** (or have a friend hurt the captor) to break free.
- **Abduction**: wounded players and villagers are dragged to a hive within 64 blocks and walled in. Config `abduction`.
- **Acid breach**: a xeno shut out by a wall bleeds a hole through it. Never touches containers or blast-proof blocks, needs mobGriefing. Config `acidBreach`.
- **Last stand**: some lose their legs instead of dying and crawl on until they bleed out. Config `lastStandChance` (0.2).

## Signature abilities

Every one of the 127 castes has its own set of traits; no two share the same one. The text is in the Xenopedia and in the spawn egg tooltip (Japanese and English), the table is `TABLE` in `entity/Traits.java`. A few examples:

- **Defence**: Crusher shrugs off shots from the front, Rhino is immune to shots and fire but not to cold, Armored loses five plates one by one, Xenoborg carries a recharging energy shield, Praetorians take part of the blows meant for their queen.
- **Offence**: Drone and Lurker stab from behind, Reaper finishes off the weak, Spiker's and Xenoborg's shots home in, Giant Burster and Lion-worm tunnel under their prey, Brute, Crusher, King and Wraith break through soft walls.
- **Death**: Carrier spills its facehuggers, Multiburster splits into larvae, Necromorph gets up again unless an axe finishes it, Hulk unless it burns, Terminator goes on as a bare endoskeleton, the Cloned Queen gives birth to the Newborn.
- **K-Series** (AvP Extinction): Drone, Warrior, Runner, Ravager, Carrier, Praetorian, Queen and Fatalis, with golden eggs, facehuggers and chestbursters of their own. Runners hunt down the other strains, Ravagers behead the wounded, Carriers hold six facehuggers on their launching spines.
- **Hive life**: Worker mends and glues, Predalien collects trophies, Biodrone turns victims into eggs, Larva moults into a Drone, Ultramorph keeps growing, Infectoid picks up weapons.

Config: `signatureAbilities` (all of the above on/off), `smashWalls` (breaking walls; also needs mobGriefing).

## Art pipeline
- `client/Sculpt.java` turns the animated part rig into skin: boxes become tapered hulls, claws, teeth and tubes (the kind is the box's `texOffs` u), bodies, limbs, skulls, crests and wings are free-form lofts from `XenoModel.lofts()`. Three levels of detail, picked by distance and by how many creatures share the frame.
- `tools/bake/bake.sh all|small|<caste id>...` repaints the skins: `tools/dev/Bake.java` writes position / normal / ambient-occlusion buffers per texel, `tools/bake/paint.py` paints anatomy from them with the caste's colours in `palettes.json`. **Any change to the geometry moves the atlas, so re-run it.** `tools/bake/items.py <textures dir>` draws the item icons and the resin block.
- `./gradlew runStudio` opens a flat world that obeys `run/studio/cmd.txt` (summon, attack, walk, shot, film strips; see `src/dev/.../Studio.java`), for looking at any creature or move in the real game.
