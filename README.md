# Xenomorph (Minecraft 1.20.1 / Forge 47.3)

131 xenomorph castes (+ Predator, Engineer, facehuggers, chestbursters, eggs). Procedural models/textures, no external deps.

## Play
- Creative tab **Xenomorph**: spawn eggs, resin, tools. Build: JDK 17, `./gradlew build` (or `gradlew.bat`). Smoke tests: `mkdir -p run/gameteststructures && cp tools/gameteststructures/* run/gameteststructures/` once, then `./gradlew runGameTestServer`. Xenos fight with the terrain: higher ground (+25%), blows from behind (+20%), hunting in the dark (+10%), and prey standing at a drop gets shoved off the edge. Raids now sound a warden rumble to players near the target.
- **Hives** generate underground in new overworld chunks (resin cave, eggs, queen, brood, cocooned hosts). Kinds: classic, pathogen, protomorph, neomorph, red, K-Series, clone. Find them: `/xenomorph hive [list|tp]` (op) or the **Hive Locator**. **Motion Tracker** pings xenos within 48 blocks.
- **Factions** fight each other (classic, red, pathogen, neomorph, protomorph, deacon, clone, K-Series, white hybrid, rogue king, Predator/Engineer) and every other hostile mob.
- **Life cycle**: egg → facehugger → embryo → chestburster; the form depends on the host species (DNA reflex). Cut embryos out with the **Surgical Kit**.
- **Gear**: Pulse Rifle, Flamethrower, Acid Spear (acid gland + sticks), Shed Skin (dropped on molt; 3 → acid gland), Mutagen (acid gland + fermented spider eye + glowstone dust + bottle; use on a creature to mutate it into its xenomorph mutant), Xenopedia (book + acid gland; right-click a xeno for its stats and attack list), held Motion Tracker beeps faster the closer a contact is, Acid-Neutralizing Suit (resin), Acid Gland / Royal Jelly drops. Xenos burn (except fire-resistant castes).
- **Behaviour**: unique attacks per caste, weight/ferocity, wall climbing, ceiling ambush, melting corpses, boss bars + boss theme for giants, pack flanking, stalking (freeze under the prey's gaze), drifting out of bright light, acid-blood spray, saliva, hit-stop and attack footwork, embryo symptoms before the burst.
- **Hives** lie about 16 blocks under the ground and open to the surface through one short resin stair (usually 15-35 steps, five blocks wide and high) that ends in a ribbed maw where the natural ground begins; trees, towers and buildings are never climbed. Older worlds: the endless stairs in the sky are taken down a few seconds after a player comes within 160 blocks of the hive.
- A hive is a vaulted throne room with side chambers: an egg nursery, a gallery of hosts glued to the walls, and a guards' den that it digs later. Chambers are only dug through untouched rock. Resin, ribs, strands and nodes take the colour of the strain (black, red, K-Series ochre, pathogen ash), and warm mist hangs inside.
- **Hive Node**: heals xenos nearby, spreads resin, strips invisibility and wakes the brood when a player comes close. Breaking it enrages the hive. **Resin strands** slow anyone who is not of the hive, and burn.
- **Life of a hive**: it regrows eggs, digs new chambers, goes mad when its queen dies, crowns a successor from the brood after a while, and falls silent when the last xeno is dead (advancement; the Hive Locator then skips it).
- **In and out**: every hive remembers its stair, and its brood goes in and out by it, on all fours. By night up to half of the brood (two to five) climbs out to hunt within 64 blocks of the maw and goes home with a kill or at dawn; anything that strays outside finds its way back. A stair that floods is sealed and pumped dry, or given up for a new one on a dry side. Raiding parties march out of the maw and cross the country to their target instead of appearing beside it (only a hive in chunks where nothing moves still sends them the old way). Queens and everything too bulky for the stair (Titan, Brute, True King ...) stay as throne guards and let the prey come to them.
- Config: `config/xenomorph-common.toml` (hive rarity, acid armor damage, ceiling ambush, damage multiplier, fight other monsters, hive creep, hive raids, `hiveHunts` (night hunts), `hiveGrowth` (new chambers and queens), `hiveFog` (mist), difficulty preset easy/normal/nightmare).

Mutant lineage: xenomorph versions of the Mutant Monsters mutants (Hulk, Bone, Blast, Void, Frost) and Mutant More mutants (Wither, Blaze, Shulker, Husk, Hoglin, Frozen, Jungle), all with the inner-jaw bite, tail, acid blood and DNA-reflex births (a one-in-six chance when the host is the vanilla counterpart), plus their abilities (seismic slam, throw, roar, arrows, rib crush, chain explosions + minions, teleport, clones, tele-smash, block throw). Rare in classic hives.

Also: host-derived strains (gorilla, rhino, crocodile, scorpion, snake, mantis, saurian, lion-worm, jockey), aquatic strains (dolphin, shark, beluga, swimmer: they swim and dry out on land), burster variants (giant, multi, body, queen), Abomination, Larva, Earth xeno, Necromorph and Terminator crossovers, octo and flying facehuggers, seven per-family voices, the Spider Pig (feed a pig a fermented spider eye, then use Mutagen on it) and rare ruined Derelict Laboratories with Mutagen (config `labs`).

Godzilla-morph (boss, 1000 hp): an acid ray with its own effects: the dorsal plates light up from the tail to the neck, slam shut, and the ray breaks out of the jaws, sweeps across the target, dissolves blocks where it lands (needs mobGriefing; config `acidMelt`) and makes the ground erupt behind it; and a tail that keeps laying facehuggers. The camera shake follows the "Distortion Effects" slider, the amount of spray and vapour the "Particles" setting. Spawns very rarely in the overworld.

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

Every one of the 131 castes has its own set of traits; no two share the same one. The text is in the Xenopedia and in the spawn egg tooltip (Japanese and English), the table is `TABLE` in `entity/Traits.java`. A few examples:

- **Defence**: Crusher shrugs off shots from the front, Rhino is immune to shots and fire but not to cold, Armored loses five plates one by one, Xenoborg carries a recharging energy shield, Praetorians take part of the blows meant for their queen.
- **Offence**: Drone and Lurker stab from behind, Reaper finishes off the weak, Spiker's and Xenoborg's shots home in, Giant Burster and Lion-worm tunnel under their prey, Brute, Crusher, King and Wraith break through soft walls.
- **Death**: Carrier spills its facehuggers, Multiburster splits into larvae, Necromorph gets up again unless an axe finishes it, Hulk unless it burns, Terminator goes on as a bare endoskeleton, the Cloned Queen gives birth to the Newborn.
- **K-Series** (AvP Extinction): Drone, Warrior, Runner, Ravager, Carrier, Praetorian, Queen and Fatalis, with golden eggs, facehuggers and chestbursters of their own. Runners hunt down the other strains, Ravagers behead the wounded, Carriers hold six facehuggers on their launching spines.
- **Pathogen strain** (Aliens: Fireteam Elite): what the black goo makes depends on the host. People turn into Husks, livestock into Stalkers, vermin into Poppers, other xenomorphs into Pathogen Drones, Runners or Brutes. Stalkers are unseen but for a glint and slip away to heal, Poppers come in threes and burst, Husks hit harder the more of them there are, Drones (an original design, the source has none) convert every xenomorph they kill. Pathogen hives hold no eggs or hosts: Poppers swarm in their nurseries.
- **Hive life**: Worker mends and glues, Predalien collects trophies, Biodrone turns victims into eggs, Larva moults into a Drone, Ultramorph keeps growing, Infectoid picks up weapons.

Config: `signatureAbilities` (all of the above on/off), `smashWalls` (breaking walls; also needs mobGriefing).

## Art pipeline
- `client/Sculpt.java` turns the animated part rig into skin: boxes become tapered hulls, claws, teeth and tubes (the kind is the box's `texOffs` u), bodies, limbs, skulls, crests and wings are free-form lofts from `XenoModel.lofts()`. Three levels of detail, picked by distance and by how many creatures share the frame.
- `tools/bake/bake.sh all|small|<caste id>...` repaints the skins: `tools/dev/Bake.java` writes position / normal / ambient-occlusion buffers per texel, `tools/bake/paint.py` paints anatomy from them with the caste's colours in `palettes.json`. **Any change to the geometry moves the atlas, so re-run it.** `tools/bake/items.py <textures dir>` draws the item icons and the resin block.
- `./gradlew runStudio` opens a flat world that obeys `run/studio/cmd.txt` (summon, attack, walk, shot, film strips; see `src/dev/.../Studio.java`), for looking at any creature or move in the real game.
