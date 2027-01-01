# Changelog

Each release has a `## <version>` section; the release workflow uploads only the section matching
`mod.version` in gradle.properties.

## 1.0.10

Requires Golem Core 1.0.10. If you use GemRender, install 0.2.2 or later.

### Added

- Minecraft 1.21.11 support on NeoForge and Fabric, including special item models for machines and jetpacks and
  the happy ghast interactions.
- The world importer accepts HBM's Nuclear Tech Mod Modernized 0.3.0-beta.4 saves on 1.20.1 Forge and 1.21.1
  NeoForge. It converts saved tank contents, pollution and the default chunk radiation. The optional Advanced
  radiation files stay in the source world.
- Pneumatic tubes can move items through sided item handlers such as Applied Energistics 2 interfaces and pattern
  providers (GitHub issue 308).
- Addon computer components registered through `ComputerComponents` also respond at a multiblock's power and
  fluid cells through CC: Tweaked and OpenComputers.
- Addons can use `ItemGunEgon.EXTERNAL` for the Gluon Gun's beam, backpack and sounds, customize burn counters
  through `HbmLivingProps.FIRE_STORE`, and read the area of an `EntityFireLingering`.

### Changed

- Fluid ducts draw from other mods' tanks, including Mekanism tanks. HBM tanks in buffer mode balance their fill
  with those tanks. Output mode still empties into them.
- Harness scenarios declare their loader and mod requirements, share helpers, and run across targets with
  Golem Core's `harness matrix`.

### Fixed

- A partly drained fluid barrel stays in the input until empty. A stack of full barrels waits until there is
  room for one whole barrel (GitHub issue 307).
- Mortar charges leave cracked slag in their craters (GitHub issue 309).
- A poison bomb detonated on a Create Aeronautics ship poisons the surrounding world terrain (GitHub issue 310).
- The thresher takes wood oil through its bottom port and ejects tall-crop harvests from the rear
  (GitHub issue 311).
- Cycling the mode of a modular jetpack fitted to a chestplate saves the new mode.
- Gluon beams hit shootable non-living targets and detect a hit when the beam segment starts inside a hitbox.
- The Hunter Chopper checks the path to its new waypoint after getting far off course.
- On Fabric 1.21.11, smelting recipes keep their configured output counts.
- On Fabric 1.21.1 and 1.20.1, Sneak works when JEI shares the same key, through Golem Core's shared key fix.
- Repeated OBJ block model setup registers its hooks only once.

## 1.0.9

Requires Golem Core 1.0.9. Use GemRender 0.2.1; older versions are refused, as 0.2.0 can crash at startup on 1.20.1 Forge
next to other mods that change entity rendering. Fabric needs Fabric Loader 0.20.1, and on 1.20.1 Fabric the
client needs Indium (with Sodium).

Follows 1.7 X5911 (was X5896). Server owners should update: this release fixes exploits (below).

### Highlights
- The modular jetpack is craftable, with swappable parts, its own HUD and five gun and bomb wings.
- Supply crates draw from configurable loot pools.
- An AUTOCAL can be switched, paused and resumed over Redstone-over-Radio.
- RoR receivers answer `ping` with `pong`.
- Only tanks in buffer mode pass fluid on to the pipes behind them.
- Recipe search in machines finds what a recipe makes and shows recipes that need a blueprint.
- Radiation and blasts work on Create Aeronautics ships without freezing the server.
- Trains of coupled rail cars move.
- Support for Tessellate, which ticks world regions in parallel.
- Black holes close together bend each other's image.
- Addons can extend almost every HBM class.

### Security
- A crafted settings tool could write real items into machine slots through a filter paste, or crash the server with a
  negative index. Both are refused (the first is X5911's fix).
- Using a jetpack part while the jetpack was fitted to a chestplate paid out the installed part without removing it.
- The Insulator could be duplicated: it shredded into more polymer than it costs. It and 14 other plates that 1.7 keeps
  out of its ore dictionary are no longer in the `c:plates` tags and shred to scrap (Discord report).

### Added
- From 1.7 X5911:
  - The modular jetpack in survival: 14 part recipes, fuel tanks, thrusters, a stabilizer and glider wings, also with light
    or heavy machine guns, laser rifles, homing rockets or bomb racks. Right-click equips it, a part used while wearing it
    installs, and sneak-right-click takes it apart. New keys accelerate and decelerate; `JETPACK_HUD_*` client
    settings place the HUD.
  - AUTOCAL commands over RoR: `enable`, `disable`, `suspend` and `resume`. Its log is orange while suspended.
  - RoR `ping`, with the server setting `ROR_ALLOW_PING`.
  - The server setting `ARMOR_PASSIVE_DRAIN` turns off powered armour's idle drain.
- Machine recipe selectors also search by output, and list matches that need a blueprint last, greyed out. Recipe viewers
  mark them "Needs blueprint" (GitHub issue 293).
- `hbm.cfg` `1.95_tanksAlwaysJoinPipes` (off by default) restores the newest 1.7's tank behaviour, below.
- Support for Tessellate's parallel region ticking: networks, radiation, blasts and saved data stay safe across regions.
  The final version is untested under Tessellate itself.
- For addons:
  - `GrenadeFillings`: universal grenade fillings from other mods.
  - `VanishedEntities.vanish` hides an entity from the world for a while.
  - Machine nodes in duct graphs (`LevelNodeGraph.attachMachine`), a shared fluid staging owner
    (`IFluidUserMK2.fluidStagingOwner`) and a `PortNet` attachment slot.
  - `IControlReceiver.maxControlBytes` for screens that upload more than 16 KiB, a machine loop's `rebootAudio`,
    multiblock `playerPlacement`, and optional creative tab positions.

### Changed
- Private fields and methods of HBM's extendable classes are protected, so addons can subclass and override them.
- Tanks and barrels join the pipes on their ports into one network only in buffer mode. In input mode they keep what
  they receive, as in 1.7 X5808; the newest 1.7 joins them in every mode (GitHub issue 297).
- From 1.7 X5911:
  - Supply crates use the `pool_crate_*` item pools. Red crates give three random items instead of all of them; jungle and
    starmetal ammo crates have new contents.
  - DFC cores are made in the plasma forge at costs closer to their tier; their crafting recipes are gone.
  - A new ZIRNOX screen, and clouds of hot fluids from the disperser last one second and hurt more often.
  - Jetpack parts take 1.7's new names.
- Screwdrivers, hand drills and laboratory glassware stay in the grid of any recipe, one use more worn, and a filled fluid
  tank used in crafting gives back the empty one, as in 1.7.
- A recipe that asks for spent fuel refuses it while it is hot, as in 1.7.
- Walking on trinitite gives radiation, as in 1.7.
- The storage drum radiates by 1.7's formula, in the right place.
- The ZIRNOX's slots and shift-click follow 1.7's order.
- Tesla arcs, turret beams and other wavy beams start and end where they should; 1.7 drew their ends off target.
- Tom's impact aftermath stops under `/tick freeze`.
- Other mods' fluid and energy connections are refreshed when a multiblock forms, breaks or moves its ports, and serve only
  the ports that lead to the machine.

### Fixed
- The server froze when a demon lamp stood on a Sable ship (GitHub issue 290). Radiation, storage drums, tesla coils, crashed
  bombs, force fields, nuke knockback, several projectiles and other machines also mixed up ship and world positions.
- Overlapping black holes erased each other, and the digamma quasar flickered at the side of the screen (GitHub issue 304).
- With NTM: Space, ducts of a planet's own groundwater (Alkyl Bromide, CCL, mercury) did not look connected to the
  groundwater pumps, though the fluid flowed (GitHub issue 305).
- AUTOCAL programs over 16 KiB were dropped without a message, so the unit stopped at once. They upload as in 1.7, and one
  that is too large is refused in chat (Discord report).
- Trains of coupled rail cars never moved.
- A game that crashed or was killed left cable, duct and tube connections behind where no block stood, and cables that
  carried nothing. The next start repairs them as their chunks load.
- With TerraFirmaCraft, a click in an HBM screen with an empty hand reopened the screen and did nothing (GitHub issue 291).
- The electrolyser's fluid identifier could not be taken out with JEI installed; the mixer, rotary furnace and particle
  accelerator source had recipe areas over slots too (GitHub issue 298).
- JEI on Fabric 26.1 missed 222 recipes (GitHub issue 293).
- Filter slots of pneumatic tubes, storage, the drone requester, the autocrafter and others show one item, not the stack's
  count (GitHub issue 301).
- The oil derrick and pumpjack stopped drilling at y 5 instead of near the world's floor.
- Guns: the Bolter's, Double Barrel's and MAS-36's reload animations (GitHub issue 294), and the tesla cannon's capacitors
  count down (GitHub issue 295).
- The drain shows its stream (GitHub issue 299), the strand caster's billet sits in place in its metal's colour (GitHub issue
  300), and the fracking tower shows its pipe ports (GitHub issue 302).
- The derrick, firebox, iron furnace and strand caster had wrong or missing sounds.
- An open radiation-proof door kept sealing radiation.
- Any flung RBMK debris broke blocks; only a lid flung upward does, as in 1.7.
- The rod of discord did nothing when aimed at open air.
- From 1.7 X5911: the primary tracking radar ran without power, shift-click in the satellite cargo dock, the gauges'
  overlays, the drone crate's fluid mode and the chicago pile's manual page.

## 1.0.8

Requires Golem Core 1.0.8. Built and tested with GemRender 0.2.0 (0.1.22 also works). Fabric needs Fabric Loader 0.20.1,
and on 1.20.1 Fabric the client needs Indium (with Sodium).

Follows 1.7 X5896 (was X5894).

### Highlights
- Worlds from four other HBM ports convert on first start: Neo Edition, Reinhardt's port, Modernized and Rebirth.
- Guns shoot through iron bars, grates and fence arms, as in 1.7 X5896.
- Inventories full of machine and gun icons draw up to eight times faster on 1.20.1 and 1.21.1.
- Nukes and the detonator work in Earth Platform's Earth world.
- Bullets set off red and pink barrels.
- The RoR calculation relay can join text without calculating it.
- Energy Control and other mods can read HBM machines' energy.
- Modelled armour, jetpacks and masks follow body animation mods.
- Many new addon hooks, from radiation and explosions to turrets, guns, armour and EMPs.

### Added
- World importers for four other HBM ports. A world converts on its first start in NTM - Continuum while that port is
  not installed; it is backed up first, and whatever has no place here is kept in `data/hbm_<port>_leftovers.dat`,
  never deleted. `/hbm import status` reports progress.
  - Neo Edition 128A, 188A and 198A, and Reinhardt's NeoForge port (R26112201, R26120201) on 1.21.1 NeoForge. Reinhardt's
    planets, stations and Dyson swarms move to NTM: Space (install it first).
  - Modernized 0.2.0 and 0.2.1-alpha, and Rebirth 0.5.0 and 0.5.6 on 1.20.1 Forge.
  - Machines keep their inventories, tanks, energy and settings where NTM - Continuum has them; port-only blocks and
    items become the closest NTM - Continuum item, never worth more than the original, or are kept aside.
- Nukes and the detonator work in Earth Platform's Earth world, whose terrain lies outside normal chunk sections (GitHub
  issue 260). Fallout and radiation do not reach that terrain yet.
- A bullet hitting a red or pink barrel sets it off, as in 1.7 (pull request 265, sushio4).
- The rock mill crushes blackstone, with basalt's results (GitHub issue 282).
- Other mods can read an HBM machine's energy without naming a side, as Energy Control's cards do; this view never moves
  energy and never loads a chunk (GitHub issue 266).
- A manual page for the FM radio receiver (pull request 264, sushio4), and Chinese for the RoR panel pages.
- From 1.7 X5896:
  - Bullets and beams pass iron bars, both steel grates and metal fences without a post; vanilla fences stop them only
    at their posts.
  - The RoR calculation relay's concatenate mode sends the text with variables filled in, uncalculated. A failed
    calculation sends "0".
  - The mass storage unit's count is drawn red while it outputs.
  - The FEL's loop sound stops when it unloads.
- Modelled armour, jetpacks, the Egon pack and head masks follow the bone frames a body animation mod reports through
  Golem Core's `BodyAnimations.FRAMES`.
- Addon hooks (each does nothing until another mod registers):
  - Radiation: `RadiationSystemNT.BACKEND` (another mod's radiation field) and `HbmLivingProps.DOSE_STORE` (another
    mod's dose store); the first registered wins. Also resistance, respirator, hazmat and field dose contributions.
  - Explosions and EMPs: the VNT explosion backend, nuke entity blast height and strength, `ExplosionNukeGeneric.EMP_BLAST`,
    `EntityEMP.TAKEOVER`, EMP listeners and `EnergyLocks.LOCKED` (an EMP-locked machine is cut off from cables and other
    mods' energy), explosion protection sources.
  - Weapons: projectile hits (`ProjectileHits.SHOOTABLE`), bullet damage sources, the muzzle origin, ammo predicates, gun
    input claims, gun pose suppression, `EntityChemical.Splash` (spray behaviour for any carrier), landmines
    (`Landmine.detonate`).
  - Missiles and turrets: launch pad `MISSILE_OVERRIDE`, ABM targets, missile entity hits, `IBomb.RESOLVE`, turret target
    verdicts, `FIRED`, `REPLACE` and `STRUCK` (hit-scan), artillery and HIMARS fire through `fire()`.
  - Armour: `ArmorFSB.SET_VIEW` and `worn()` (another mod's armour can stand in for a full-set suit's features such as
    VATS, thermal vision, the geiger click and dash), `ArmorModHandler.STORAGE` (another mod's storage for the nine
    module slots), an armour mod veto, a worn-part filter.
  - Also the glyphid spawn gate, the pollution scout gate, fire permission and a gib hook.
  - `IFluidProviderMK2.providesToLowerPressure`: a provider that opts in feeds its own pressure first, then every lower
    one. HBM's own machines keep 1.7's rule.
  - `LevelNodeGraph.getOrCreate` takes a namespaced id (`mymod:thing_graph`), so an addon's network saves under its own
    namespace; bare names stay `hbm:` and existing networks are unchanged.
- Snapshot builds are published as `<mod.version>-SNAPSHOT` to repo.warfactory.co/snapshots.

### Changed
- An OBJ item draws only the parts 1.7's item renderer draws: no pipes on the klystron, no plasma on the fusion torus, and
  the right parts for the large turbine, RBMK crane console, assembly machine, fireboxes, oven and refueling station.
  The precision assembler's item shows its arms posed as in 1.7 (GitHub issue 286).
- The G3 takes its green or black polymer texture with the polymer furniture, as in 1.7 (Discord report).
- The fluid burner's manual page names the burn-rate slider; 1.7 X5860 removed the screwdriver (Discord report).
- The Tsar Bomba's and Gadget's lenses are named "Array of High-Explosive Lenses" as in 1.7, so a recipe viewer search
  finds them (GitHub issue 275). The heat boiler is "Boiler" again.
- A filter of a subtype item starts in exact mode and a bedrock ore filter in grade mode, as in 1.7 (GitHub issue 263).
- HBM material tags also answer to 1.7's ore spellings (`aluminum`, `lanthanum`, `tantalum`, `saltpeter`, `rare_earth`),
  so other mods' items meet HBM's (GitHub issue 268).
- The gluon gun's assembler recipe takes one lithium battery pack, since they do not stack (GitHub issue 267).
- A primed radioactive barrel is drawn as the barrel, not a cube (GitHub issue 271).
- From 1.7 X5896: RBMK consoles and the manual rod screen round fuel and rod values; both rod screens' tooltips are 1.7's.
  The anvil's 13 duplicate ingot-to-plate rows are gone.
- The gas turbine rig and other large networks spend less server time rebuilding their graph (GitHub issue 262).
- For addons: Golem Core's `BodyAnimations.install` is replaced by `BodyAnimations.ANIMATED.register`, and
  `RadiationSystemNT.installBackend` / `HbmLivingProps.installDoseStore` by the hooks above.

### Fixed
- Tools with abilities (vein miner, hammer) duplicated CC: Tweaked computers and turtles with their contents; they now
  run the block's own harvest.
- A Tsar Bomba fired with the detonator from far away could hang the server inside the bomb chunk's load, seen with
  Distant Horizons (GitHub issue 276). Queued detonations fire on the next tick, waits for crater chunks are bounded, and
  radiation runs on a pool of its own.
- Eating canned singularities left a vortex four times as long as in 1.7 (GitHub issue 278).
- 61 recipes (concrete, metal plates, deco pipes, drone waypoints and crates, posters and more) took only vanilla dyes,
  not chemical dye, crayons or other HBM dyes (GitHub issue 283).
- Radiation fog flashed black for a frame when an item was picked up (GitHub issue 285).
- Machine and gun icons were rebuilt on the CPU every frame in inventories before 26.1 (GitHub issue 189).
- The AMAT's bipod folded flat after the equip animation (GitHub issue 257).
- The detonator refused targets in worlds that keep terrain outside chunk sections (GitHub issue 260).
- Painting a coated duct or setting a pipe anchor's fluid crashed with Krypton Hybrid (GitHub issue 261).
- OpenComputers: Rebooted did not connect to the ZIRNOX, RBMK tops and other multiblocks outside 1.20.1 Forge (GitHub
  issue 270).
- The stealth boy showed worn armour; the whole player is hidden above Invisibility I, as in 1.7 (GitHub issue 273).
- A pneumatic tube connection set with the screwdriver stayed invisible until the chunk reloaded (GitHub issue 274).
- A machine's slot emptied on the server kept drawing its old item on the client until the chunk reloaded.
- Jade showed a generic FE bar beside HBM's own energy readout.

## 1.0.7

Requires Golem Core 1.0.7. Use GemRender 0.1.22; older versions are refused. Fabric needs Fabric Loader 0.20.1, and on
1.20.1 Fabric the client needs Indium (with Sodium), or cables, poles, barrels and painted blocks are invisible (GitHub
issue 212).

Follows 1.7 X5894 (was X5863). Server owners should update: X5894's security fixes apply here too (below).

### Security
- The jigsaw, tandem and structure wands accepted settings from any player. They now take them only from creative
  players within 15 blocks, as in X5894. Wands are unbreakable outside creative and drop nothing, and neither do
  structure air and the logic blocks, so survival players can no longer take them out of generated structures.
- A debug network payload stored every value a client sent and could fill the server's memory; it is capped.
- X5894's other exploit fixes (control packets reaching far-away machines, unchecked radar and fluid identifier data)
  were already covered in the port.

### Added
- The Spinny Light from 1.12.2: a rotating warning light that mounts on any face, turns while powered and takes its
  colour from a dye. With GemRender it casts real spot lights; without GemRender or under a shader pack it draws 1.12.2's
  light cones. Crafted from a glass pane, tungsten wire, redstone and a steel plate (GitHub issue 255).
- The radiation sensor has 1.12.2's tooltip and its computer component `radsensor` (`getRads`, `getDose`, `resetDose`)
  for CC: Tweaked and OpenComputers (GitHub issue 220).
- HBM structures generate in superflat worlds and can be found there with `/locate` (GitHub issue 215).
- 1.7's smelting bonuses: 1 in 64 iron ingots taken from a furnace gives a lodestone, 1 in 64 uranium ingots plutonium
  quartz (GitHub issue 224).
- HBM dusts, tars, dyes and crayons dye wool, terracotta, glass and books and mix into other dyes on every version, as
  in 1.7 (only 26.1 NeoForge accepted them before). Wood tar counts as brown dye; wood ash is light grey as in 1.7.
- `hbm.cfg` `1.94_mobSetBonuses` (off by default): mobs wearing a full armour set get its effects and damage protection
  (GitHub issue 225).
- The yellow, red and grey hazmat hoods take gas mask filters again and warn "Your mask has no filter!" (GitHub issue
  244).
- The ZIRNOX depleted rod conversions show in JEI, REI and EMI (GitHub issue 231).
- The control tab lists 1.7's eight filled cells, and recipe viewers tell cells apart by fluid (GitHub issue 253).
- The FM radio receiver plays vanilla's newer note block instruments as numbers 5 to 21 (1.7's 0 to 4 are unchanged);
  the mob heads play untuned, as on a note block (pull request 230, sushio4).
- Addon hooks: `EntityNukeExplosionMK5.RAY` (another mod's crater ray for a nuclear blast), `ExplosionCreator.INTERCEPT`
  (another mod draws the small, standard and large explosion effects) and `Configuration.override` (another mod's value
  for any `hbm.cfg` key, never written to the file). Suggested by pull request 235.
- From 1.7 X5894:
  - The ASAT satellite and its ammo; satellite positions (`getpositiondata`); the satellite tracking radar (three
    linked over RoR produce targeting data); satellites breaking up in the sky; `/ntmclientdbg sat`.
  - The RoR calculation relay.
  - Bog dirt in swamps, peat briquettes, the anthrax chain and the 12 gauge anthrax shell, estradiol from the red pill.
  - The singularity rework: four singularities made from super dense matter.
  - Red rooms: shaft bricks, the trapped pedestal, the altar structure and what waits there; the red key is made at the
    pedestal.
  - Three CORRUPTED guns (Henry counter, hell minigun, laser missile launcher), unlocked by picking up ten secret globs,
    and the sword beam under estradiol.
  - The modular jetpack (unfinished in 1.7 as well); its cycle key is H by default, since 1.7's F swaps hands.
  - Recipes: press and anvil plates from the material list, flue gas and CO2 hydrotreating, the zirconium pile rod.
  - Shift-click for barrels, tanks, the mixer, the solidifier and the liquefactor; capacity tooltips on tanks;
    descriptions for the network separator and flow control pump; the REDD priority tooltip; 46 QMAW page changes.
- Modelled suits follow limbs that a body animation mod bends through Golem Core's `BodyAnimations.BENDS`: arms, legs
  and the chest are cut at the elbow, knee and waist only while such a mod is installed. `ArmorRenderLayer.submitSleeves`
  draws a chestplate's sleeves on a first-person view's own arms.

### Changed
- Fluids HBM hands to other mods are the same fluid as its buckets, so AE2 and others no longer see bucket and machine
  sulfuric acid (and WATZ mud, schrabidic acid) as two fluids (GitHub issue 242).
- AE2 patterns encoded from JEI or REI with fluids drive HBM machines such as the chemical plant; re-encode older patterns
  (GitHub issue 241, through Golem Core 1.0.7).
- Sulfuric acid and other HBM fluids are no longer in `#minecraft:water`, which other mods read as real water; they still
  behave as water in the world (GitHub issue 237, through Golem Core 1.0.7).
- The vampire ability goes through normal damage, so invulnerability from other mods and vanilla applies, and heals only
  when the hit lands (GitHub issue 239).
- The heliostat mirror tool links with a plain click, reaches up to 100 blocks and reports reach and angle errors, as
  in 1.7 (GitHub issue 229).
- The RoR controller attaches to anything RoR can control, such as the RoR terminal, control rods, the Chicago pile's
  rods and turrets (GitHub issues 223, 252).
- The coker emits 1.7's tower smoke (GitHub issue 245).
- The mining laser walls off water plants such as kelp and seagrass, and roofs its pit under water, as in 1.7 (GitHub
  issue 249).
- A Chicago pile meltdown scatters its debris and leaves a fire field as in 1.7 (GitHub issue 250).
- The RoR gauge screen clicks like the other RoR panels and takes 15-character channels (GitHub issue 251).
- A receiving drone crate can send its fluid out again, as in 1.12.2 (GitHub issue 248).
- The refueling station fills the held item and worn armour (with armour mods) only, as in 1.7, so items in the
  inventory no longer take the fuel meant for a worn jetpack (GitHub issue 254).
- Moss blocks turn to sellafite and moss carpets burn away in fallout (GitHub issue 219).
- DE world import follows NTM: DE 1.0.0-beta.15 and DE: Space 0.1.0-beta.5.

- From 1.7 X5894: RBMK panels round non-integer RoR signals; the chemical factory's top ports are one block lower; the
  Hephaestus takes radioactive lava; the recipe selector opens with its search focused; the panzerschreck reloads in
  50 ticks; flamers give fire resistance, and the shielded ones explosion resistance. The drone crate keeps the
  direction of GitHub issue 248's fix, which X5894 would swap back.

### Removed
- From 1.7 X5894: plate fuels and their wastes, coil strength stats and the pyrolysis syngas recipe. The research
  reactor is inert and its remote control a plain block. Seven legacy blocks left the creative tab. Removed items
  disappear from worlds.

### Fixed
- ZIRNOX waste could be destroyed when dropped; it is protected like other nuclear waste, as in 1.7.
- Coal dust, asbestos dust, chlorine, carbon monoxide, radon and meltdown gas drift and dissipate at 1.7's speed again:
  coal dust is gone in seconds instead of lingering for many minutes (GitHub issue 256). Meltdown gas seeds dense radon
  and irradiates open-sky chunks as in 1.7. Flammable and explosive gas pockets stay in place until a fire source
  reaches them and then burn cell by cell as in 1.7; explosive gas no longer breaks blocks (1.7's blast only sets fire).
- A dedicated server could crash with "peel/forward recursion did not terminate" in the power network (GitHub issue
  218).
- DE world import converts chunks that DE saved without its data stamp (seen on some servers before DE beta.15); their
  DE blocks and items were left unconverted.
- Pre-generating a world (Chunky) could crash or stop the server near missile silo hatches (Discord report).
- Double-clicking items in a mass storage unit duplicated the type slot's item and could wipe the stored stock
  (Discord report).
- The arc furnace's pour stream came out of the wrong side (GitHub issue 217).
- U-238m2 and other ticking items were refused by the plasma forge, PUREX and assembler (GitHub issue 221).
- A niobium capacitor or battery in a buffer socket gained no charge from FE fed into its face (GitHub issue 228).
- Armour mods' extra health was lost on rejoin (GitHub issue 226).
- Water broke the water door and most other generic doors and the cargo elevator (GitHub issue 233).
- The CO2-Desh crystal recipe showed an empty tank in recipe viewers (GitHub issue 234).
- Disassembling an RBMK rod lost the empty rod (GitHub issue 238).
- Broken lanterns, fallen meteorites, surface glyphid hives and pink trees ignored their `hbm.cfg` switches with mods
  such as Streams Reflowing (GitHub issue 232).
- Cooling tower steam, chimney and crucible smoke were invisible under Iris and Oculus shader packs (GitHub issue 240).
- ZIRNOX rods could not be crafted on 1.20.1 (GitHub issue 243).
- The ZIRNOX wreck fire and the combination furnace flame cut a rectangle out of water, clouds and smoke behind them
  (GitHub issue 247).
- The refueling station drew its fuel column below the glass (GitHub issue 254).
- GLFW logged "Invalid key -1" on every tick for an unbound key (through Golem Core 1.0.7).

## 1.0.6

### HUGE Performance gains for people using shaders, anywhre from 5x to 10x.
For the big performance increase with shaders you need to install colorwheel.
There are also big performance increases for anyone playing with modded biomes, the game no longer hitches.
There are other performance gains that range anywhere from 30% to 70%, depending on the current scene.

There is also a new profiler, run `/golem profiler`, it will profile for 30s, the save the profile to `./minecraft/golem`.
Useful to see whats causing lag. Please attach the html file to future issues regarding performance.
Requires Golem Core 1.0.6. Use GemRender 0.1.22; older versions are refused.

### Added
- Other mods' energy cables (Mekanism, Pipez, Team Reborn and others) connect to every HBM and addon machine at its
  power ports, or where an HBM cable would connect, and generators push into other mods' energy blocks.
- French, Italian and Polish translations; German, Japanese, Portuguese, Russian, Ukrainian and Chinese are completed,
  and remaining untranslated names, key binds and messages are fixed.
- The 528, EXP, RAM and 328 mode badges in the top left corner, as in 1.7 (GitHub issue 202).
- Filters have 1.7's bedrock mode, matching bedrock ores by grade (GitHub issue 191).
- The grease gun's modernization kit changes its texture (GitHub issue 178).
- A filled express delivery shell has its own icon (GitHub issue 174).
- 1.7's compressor piston sound and flare stack flame, tower and pilot smoke particles (GitHub issues 172, 182).
- Recipe viewers show fluid amounts and the pressurized line (GitHub issue 185).
- The RBMK console, boiler and control rod screens click like 1.7, with 1.7's tooltips (GitHub issue 199).
- Mekanism tags: sawdust is `c:dusts/wood`; raw-ore radiation applies to any mod's `c:raw_materials/*`; HBM ores carry
  `c:ores_in_ground/*` and `c:ore_rates/*`; deuterium and tritium join `c:deuterium` and `c:tritium`.
- Every HBM death message names the killer when there is one.

### Changed
- Static decoration (scaffold, steel walls and roofs, poles, spotlights, barbed wire, anvils, deco barrels, toasters and
  more) is part of the chunk mesh, as in 1.7: far faster, above all under shader packs (Golem Core issue 1).
- With Colorwheel or Iris & Oculus Flywheel Compat, gem machines stay instanced under a shader pack (Golem Core 1.0.6).
- Battery sockets in buffer mode trade charge by priority as in 1.7 (GitHub issue 176).
- The universal fluid tank and barrel fill and drain partly again, as in 1.12.2 (GitHub issue 183).
- Pneumatic tubes and cranes reach multiblock inventories through 1.7's item ports only, the PWR port included; RBMK
  rods and heaters are closed to automation as in 1.7 (GitHub issue 171).
- Rampant mode spawns follow 1.7's rate and land rule, and glyphid scouts guided to a bed build their hive (GitHub
  issue 197).
- The electrolyser retypes its output tanks to the current recipe every tick, as in 1.7 (GitHub issue 196).
- Conveyor items and boxes and tram crates look like 1.7's (GitHub issue 175).
- The turbofan pulls in and shreds like 1.7, with 1.7's death message (GitHub issue 181).
- Glyphids resist each bullet damage class as in 1.7, and electric damage hurts a powered suit five times as much.
- Survey scanner and lens labels show up to 164 blocks away, enough to read bedrock deposits from the surface.

### Fixed
- Worlds with modded biomes generated slowly: structure starts are about 100 times faster there; ore layers use 1.7's
  noise cache (GitHub issue 208).
- Multiblocks placed by hand onto a Sable ship lost their model or some of their blocks.
- The cargo elevator gave fall damage going down and dipped the camera going up (GitHub issue 170).
- Gibs slid, spent casings wiggled on the ground, and a beam's first frame pointed the wrong way (GitHub issue 172).
- Glyphids, the Mask Man and crabs had no hurt flash or death roll (GitHub issue 173).
- The express delivery shell sank into the ground; grenades, cogs and sawblades could pass through the wall they hit
  (GitHub issue 174).
- The conveyor wand started every run on top of the clicked block (GitHub issue 175).
- Tar sand used the wrong texture (GitHub issue 177).
- Tools held in the off hand showed the wrong face (GitHub issue 186).
- Survey scanner markers disappeared in fog on 1.21.1 and 1.20.1 (GitHub issue 187).
- The neutrino lens missed bedrock ore and oil below y 0 (GitHub issue 188).
- Lootr draw tables were listed in loot viewers without Lootr (GitHub issue 192).
- A duct kept its arm after the anchor beside it was retyped (GitHub issue 194).
- The combustion engine throttle, fluid burner rate and gas turbine slider misbehaved on 1.20.1 servers (GitHub issue
  195).
- Sulfuric acid buckets were refused by identified tanks (GitHub issue 200).
- Oil derricks stopped short in wide drained deposits (GitHub issue 201).
- An inserter feeding a combinator funnel caused lag (GitHub issue 203).
- Balefire cut schrabidium clusters instead of etching them (GitHub issue 206).
- A battery socket in buffer mode gave other mods' machines no power (GitHub issue 207).
- The glider could turn the screen white (GitHub issue 209, fixed in Golem Core 1.0.6).
- Jade disappeared under helmet overlays on 1.21.1 (GitHub issue 210, fixed in Golem Core 1.0.6).
- Some deaths showed a raw translation key.
- A battery socket holding a battery could crash the 26.1 client.
- On 1.20.1 Forge, turret cells had no block entity, so cables and other mods' pipes could not reach them.
- RTG pellet names and tooltips were English only.

## 1.0.5

Requires Golem Core 1.0.5. Use GemRender 0.1.20; older versions are refused.

### Added
- Native EMI support on 1.21.1 and 1.20.1: every HBM recipe category with recipe ids, favourites and the recipe tree
  (GitHub issues 113, 168). Fluid recipes show when looking up a fluid in EMI, JEI and REI (GitHub issue 162).
- Item tags generated from the game: `hbm:guns`, `ammo`, `food`, `armor`, `bombs`, `missiles`, `machines`,
  `hbm:hazardous/<type>`, `hbm:blast_resistant/<tier>`, `hbm:radiation_shielding` and the `c:` / `forge:` convention
  tags (GitHub issue 132).
- HBM fluids join the `c:` fluid tags (crude oil, ethanol, diesel, hydrogen, steam, plant oil and more), so other mods'
  tagged fluids work in HBM tanks and recipes and HBM's work in theirs (GitHub issue 156).
- Every 1.7 structure and scattered site can be found with `/locate` and switched in `hbm.cfg`, including the silo,
  blueprint chest, locked safe, lantern, broadcaster, capsule, glyphid hive and fallen meteorite (GitHub issue 131).
- RBMK columns show 1.7's DODD diagnostic overlay (client config, on by default) (GitHub issues 147, 165).
- Smoking glyphid meat in a smoker (GitHub issue 141).
- Ability tools drop ore experience like a vanilla pickaxe; silk touch and the processing abilities drop none (GitHub
  issue 145).
- Power armour VATS health bars and thermal sight, and the HUD and jetpack toggle messages (GitHub issue 163).
- Fluid ducts, pipes and pneumatic tubes use 1.7's pipe sounds (GitHub issue 146).
- Turrets eject 1.7's spent casings and muzzle flashes (GitHub issue 159).
- An oil derrick destroyed by an explosion with fluid inside blows up, as in 1.7.
- `hbm.cfg`: `1.91_sableHardnessMass` (off: Sable's default block mass), `1.92_sableBlockMasses` (per-block masses) and
  `1.93_deImportBackup` (skip the world backup before a DE import).

### Changed
- Every MK4 gun scatters with 1.7's spread; shots had been 133 times too accurate (GitHub issue 115).
- Recipe machines take ingredient i of the selected recipe in input slot i only, as in 1.7, so one ingredient can no
  longer fill every slot and stall the machine; old saves keep working (GitHub issue 126).
- Powered and fueled suits spend charge through 1.7's armour wear (damage / 4 per piece), lasting about four times as
  long; the Taurun suit is unbreakable as in 1.7 (GitHub issue 140).
- The Goalkeeper CIWS has 1.7's flat 250-block range, and the ABM climbs and locks on as in 1.7 (GitHub issues 117, 119).
- 39 items 1.7 keeps out of its creative tabs are hidden from the tabs and recipe viewers; the turret AI chip, grenade
  parts, drones and carts are listed (GitHub issues 117, 122).
- Every HBM block in a structure turns with the structure; structure bobbleheads and plushies are random (GitHub issue
  161).
- The mining helmet and flashlight fallback light spreads like a placed torch.
- Gun zoom eases in and out like 1.7, and scope overlays cover wide screens (GitHub issue 152).
- Stereo sounds fade with distance as in 1.7; the chemical plant, chemical factory, ore acidizer and assembly factory
  loops use 1.7's volumes (GitHub issue 166).
- Armour pieces with their own 3D model, such as the Taurun suit, hide the matching skin outer layer (GitHub issue
  127).
- The universal fluid bucket is no longer listed, and fluid pickers list HBM and addon fluids only (GitHub issue 156).
- DE world import follows NTM: DE 1.0.0-beta.14; DE's Create motors are refunded.

### Fixed
- Reopening a world with an assembled PWR crashed it, and the world could not load again (GitHub issue 111).
- Desert Atom barrels gave almost no radiation (GitHub issue 110).
- Ducks and Quackos took fall damage (GitHub issue 109).
- Crater biome names were missing (GitHub issue 108).
- Centrifuge and crystallizer showed a certus ore row with an empty input with AE2 installed (GitHub issue 114).
- Vein mining stopped at bent or connected cables, tubes, fences and walls (GitHub issue 120).
- The fan ignored redstone changes on the client (GitHub issue 123).
- A Watz filled with poisonous mud never melted down (GitHub issue 124).
- The assembly factory and precision assembler ignored recipe selection (GitHub issue 125).
- The plasma forge took plasma on the wrong side of the fusion reactor (GitHub issue 128).
- Welders, soldering stations, the Tauon turret, blast furnace, crucible, large arc furnace, turbofan and Maxwell never
  showed their 1.7 effects (GitHub issue 133).
- Conveyor and crane sides could not be changed with a screwdriver (GitHub issue 134).
- Foundry mold melt z-fought (GitHub issue 135); the electrolyser poured without a stream (GitHub issue 136).
- Beam and laser visuals steered with pitch; four grenades were missing on clients; additive effects were plain alpha on
  1.20.1 (GitHub issue 137).
- Folly sight overlays, jingle and rings, plasma blast particles and fog on beam effects (GitHub issue 138).
- Conveyor inserters and other mods' funnels could not reach the firebox, oven and other multiblock inventories; heat
  machines read heat from any cell (GitHub issue 142).
- HBM blocks were missing on Xaero's and vanilla maps (GitHub issue 144).
- Chicago pile loader, vent and control rod animations never ran; pile rods stack to 64 (GitHub issue 148).
- Steam clouds stuck inside blocks on Sable ships (GitHub issue 149).
- Bullet tracers were brown, projectiles jittered, recoil snapped, and the sawblade was not 1.7's (GitHub issue 150).
- Quitting a world with fluid ducts on a Sable ship aborted the game; Chicago piles ejected rods on chunk unload (GitHub
  issue 151).
- SPAS-12 and Congo Lake shells were miscoloured (GitHub issue 153).
- Fusion reactor parts were silent and the plasma forge striker stopped (GitHub issue 154).
- The lever-action rifle and several other guns and machines played the wrong sounds (GitHub issue 155).
- Two "Ethanol Bucket"s, colourless buckets for other mods' fluids, and fluid lists full of foreign fluids (GitHub issue
  156).
- After a respawn, casts and battery sockets showed empty; vault locks ignored the offhand and desh screwdriver; AppleSkin
  icons were erased on Fabric; broken multiblocks dropped working machines or their parts; glyphids hit from too far
  (GitHub issue 157).
- The mining helmet light did nothing under Oculus or 26.1 Iris shader packs (GitHub issue 158).
- Artillery shells flew 1.12.2's course and missed; turret casings were dark on 1.21.1 and 26.1 (GitHub issue 159).
- The charge thrower's hook let go the tick it hit and was forgotten every tick below 26.1 (GitHub issue 160).
- Silo hatches, Methusalem turrets, launch pads, bunkers and offices generated without their multiblock cells, and
  some structure blocks faced backwards (GitHub issue 161).
- Bobbleheads, plushies and snow globes dropped nothing when broken by hand (GitHub issue 167).
- HBM tools played a block's break sound and particles twice, and the drill gun three times (GitHub issue 169).
- Particles flashed at full size, radiation fog had hard edges, liquefactor and solidifier glass was invisible, the
  plasma forge tube was see-through and arc furnace electrodes did not glow (GitHub issue 166).
- Neutron-activated items re-equipped in hand every tick (NTM: Space issue 6).
- The ore slopper's recipe listed every bedrock ore in one row (NTM: Space issue 7).

## 1.0.4

Requires Golem Core 1.0.4. Use GemRender 0.1.20; older versions are refused.

### Added
- OpenComputers: Rebooted support on 1.21.1 NeoForge: every block CC: Tweaked can reach is an OpenComputers component,
  through cables and Adapters, with 1.7's methods.
- Land-protection support: explosions, bombs, missiles, fallout, hazard blocks and clouds, and spreading effects ask
  protection mods (WarForge claims and safe zones) before changing blocks or hurting entities, and carry the player
  who set them off.
- The advanced and high-performance hazmat hoods blur by wear, as in 1.7.
- Upstream 1.7 X5863: the HIMRAAL, a nine-barrel micro rocket launcher (full auto, or the whole drum at once with the
  secondary trigger), and micro rockets from the ammo press. The HIMRAAL is found in weapon crates and C-130 supply
  drops.

### Changed
- Upstream 1.7 X5863: the Panzerschreck reloads in 85 ticks instead of 50; mobs no longer spawn wearing legacy alloy
  armor; updated Russian localization and manual pages.

### Fixed
- Landmines, AT mines, broadcasters, safes, capsules, the chlorine geyser and the radiation hotspot crater generated
  with their `hbm.cfg` spawn setting at 0 next to mods that re-place features near water, such as Streams Reflowing
  (GitHub issue 102).
- Helmet and gas mask overlays covered the hotbar and crosshair (GitHub issue 106).
- JEI recipe registration took many seconds in large packs (18 s in All the Mods 10, now 0.2 s) (GitHub issue 107).
- The electrolyser refused crystals placed by hand, and a second crystal type did nothing after the first; taking a
  module out of the armor table left it on the armor (GitHub issue 101). 63 more menus checked placed items against
  the menu's slot number instead of the container's.
- The geiger counter HUD barely moved; it is 1.7's accumulated radiation bar again (GitHub issue 99).
- Radiation, asbestos, digamma and other damage with no attacker knocked players in a random direction.
- The condenser and Leviathan item icons were invisible below 26.1 with NTM: Space installed (GitHub issue 98).
- A crash ("Index out of bounds") after a Tom impact with C2ME installed.
- Chunk radiation cost up to 10 ms per server tick once the field spread over the loaded area; it is about 2 ms, with
  the same results.
- Map mods such as Xaero's minimap spent time looking up the crater biomes' grass colour.
- QMAW logged a warning for every other mod's manual file; it reads only HBM's manuals.
- The calculator's QMAW search listed template pages, and a middle click on a search result deleted a history entry
  (upstream 1.7 X5863).

## 1.0.3

Requires Golem Core 1.0.3. Use GemRender 0.1.20; older versions are refused.

### Added
- A NTM: DE world Converter. You can convert worlds on first load (1.21.1 NeoForge): blocks, machines, items, players,
  advancements, duct networks, satellites and Sable airships, with a backup first. Anything that cannot be converted is
  kept in `data/hbm_de_leftovers.dat` but the converter covers 99.99% so nothing should be missed.
- 1.7 X5860: the fluid burner's overdrive slot and burn-rate slider, the calculator as a QMAW browser, Redstone-over-Radio
  on every launcher, the Lambda and Soyuz pads and the satellite linker, and the spy satellite's `findplayer`.
- Rock mill rows for sculk and sculk veins.
- Paint and rebar take the colour of the clicked concrete.
- The Clawd bobblehead, made in the assembly machine.
- A creative battery in the battery socket shows the chuddie figure holding an energy ball.
- Lootr support: structure chests and barrels keep a loot table, so Lootr converts them.
- Search bars match through Just Enough Characters (pinyin) when it is installed.
- Plushie compression and battery socket centrepieces for addons.
- Updated Japanese translation (thanks Twister716).

### Fixed
- A server whose `hbm.cfg` recipe switches differed from the client's hid recipe rows in the viewer and machine selectors.
- Wind charges destroyed multiblock machines on 1.21.1.
- The 1.21.1 client hung on world exit while terrain was still generating.
- The templates tab listed the uncraftable multi fluid identifier instead of 1.7's craftable one; JEI and REI find its
  crafting recipe from any listed identifier.
- RBMK cover panels sat inside the top of structural, storage, boiler, heater and other non-fuel columns, and every
  cover panel looked like a thin floating plate (GitHub issue 94).
- The Tom crater only cleared up to y 256 and filled down to y 0; it now uses the world's full height (GitHub issue 95).
- The client failed to load ("Missing key ... minecraft:fluid / hbm:...") next to a mod that registers a fluid early,
  such as Create: Estrogen, on NeoForge and Forge.
- Volcanic lava makes 1.7's basalt ores again and turns any diamond ore, deepslate included, into gem ore.
- Guns in the offhand were drawn inside out.
- The Torex shock ring follows the terrain again; rotated multiblocks kept unrotated hitboxes, and the ore slopper could
  not be placed facing along X.
- The Target Pistol's durability and ammo HUD was missing.
- Other mods' pipes could not reach 1.20.1 Forge multiblocks through their ports.
- The supply crate drops itself with its contents; the B92 is 1.7's model in 1.7's hand position.
- The catalytic cracker's hitbox, and the swapped ducrete and ducrete tile names.
- The blinking CRT draws one frame of its strip, the splitter item shows both lanes, and the crucible and seven other
  machines hold one item per slot as in 1.7. Material and shape names are translatable.
- Untyped tanks and barrels take the fluid of a container in their load slot; foundry mold melt draws with depth.
- A machine port change could load unloading chunks and hang the server.
- 18 duplicate crafting and smelting recipes; structure loot counts on 1.20.1 were capped at the stack size.
- 1.7 X5860's fixes: pneumatic storage dupes and desyncs, wand, radar and balefire hardening, fluid tank connections on
  its long sides only, the Orbus top, the ore slopper, turbofan redstone and the electrolyser's input-only ports.
- Text and stack panels drawn over a menu's slot items sat under them before 26.1.
- The particle source fired a whole stacked input as one particle; it takes one capsule per shot.
- The fluid burner's tooltip still said it is set with a screwdriver.
- A crate opened from the hand could take the wrong layout or lock the wrong hotbar slot if the selection changed while
  it opened.
- Barrels placed from an item, or reloaded below 1.20.5, could keep an earlier exact fluid or identifier pin.
- Dropped-item effects (rags, singularities, cells, antimatter, the demon core) ran from a scan of every loaded entity on
  Fabric and 1.20.1 Forge; they run after each item's own tick.
- The refueler was a 12-pixel slab instead of 1.7's 4-pixel wall.
- Other players' jetpacks showed a stale state after coming into view, and their thrust key was not synced.
- A cargo elevator placed from a picked-up stack builds all its courses, and needs room for them.
- Large explosions had no shockwave; it is drawn 2 blocks up and fades as in 1.7.
- The hand drill removes a burner or electric press's dummy blocks, bomber and C-130 loops play under the Players
  volume, gneiss gas holds 50 mB of petroleum in 528 mode, the sawmill takes only single items from automation and
  jetpack exhaust moves as in 1.7.

## 1.0.2

Requires Golem Core 1.0.2. Use GemRender 0.1.18.

### Added
- Configurability with 1.7 defaults: every 1.7 machine config in `hbmMachines.json` (synced to clients); radiation walls
  and immunity tags, biome and dimension ambient radiation, mob transformations, cladding and gas mask blacklists as data;
  consumable treatments as the `hbm:consumable_treatment` item data map; every worldgen feature configurable.
- Looting mob drops and structure chest loot are loot tables (`hbm:chests/<pool>`), filled the way 1.7 fills them.
- Refined Storage importers, AE2 buses and item pipes can take items from HBM machines on NeoForge and Forge.
- Voxy support for HBM's placed fluids.
- Every 1.7 NEI tab has a recipe viewer category: ten new tabs (annihilator, ore slopper, outgasser, deuterium, grenade
  crafting, ZIRNOX, PWR, Watz, RBMK rod disassembly, waste decay) and the combination furnace, in 1.7's order in REI.
- "Press O to Duck!" as in 1.7.
- 1.7's coal dust and asbestos warnings, the reacher, explosion debris particles and the rarity table.
- Raw aluminium makes fireclay; `any_rubber` accepts latex.

### Fixed
- Nuked uranium ore turned into radon instead of sellafite ore; mined uranium ore and ancient scrap dropped nothing
  before 26.1.
- Held crates: crates picked up while one was open joined its stack and copied its contents (dupe); crates no longer
  take items that carry items.
- KubeJS machine outputs kept no item data (an empty Superb Warfare vehicle crate).
- Gem machines were invisible under a shader pack on 26.1; first-person guns were off screen under Iris on 1.21.1.
- Weapon mods, the AMR, StG 77, laser rifle and infinite water tank recipes were hidden in EMI.
- Crucible automation through its parts; the crucible slash no longer kills creative or spectator players.
- MK108 belt and Liberator animations, the B92 in hand below 1.21.4, helmet overlays below 26.1, chemthrower ammo name,
  1.7 absolute and creative damage flags.
- TELEX ghost text, the hotbar hidden by RBMK columns under ImmediatelyFast, and foods and cement eaten without the
  eating animation.
- The burner press takes coal coke again; asbestos ores and lab tiles outgas as in 1.7.
- Holo Inventory counted items twice at multiblock parts; cargo elevator picking as in 1.7.
- Wand, logic block, HIMARS rocket and jigsaw directions are saved by name.
- Plastic explosive, plane crash and torpedo explosions had no effects; the combine ball is exempt from nukes and 19 wood
  blocks burn as in 1.7.
- `machine_battery` is in no creative tab, as in 1.7.

### Changed
- Release jars are named without the version prefix.

## 1.0.1

Requires Golem Core 1.0.1. Use GemRender 0.1.18. Older versions are refused.

### Added
- AE2 support: pattern providers push into the seven 1.12.2 autocrafting machines, ME storage for the mass storage unit
  and the large arc furnace, radioactive storage cells as in 1.7, 528 explosive energistics and certus cluster recipes.
- Mining helmet lamp and occult shotgun flashlight cast real light through GemRender, with 1.7's block-light fallback
  without it.
- Mo' Bends support: HBM armour follows Mo' Bends animations (1.20.1 Forge, 1.21.1 NeoForge).
- Create Aeronautics / Sable: turbofans push sub-levels; FEL beams, blasts, black holes, sirens, designators, missiles,
  drones and turret aim work across sub-levels and the world; the laser detonator aims at the right spot. Blocks weigh
  iron x hardness / 5 and machines assemble as whole structures.
- TerraFirmaCraft worlds get bedrock ore and bedrock oil (GitHub issue 33).
- Holo Inventory Modern can read machine contents (GitHub issue 35).
- Block tooltips show "[Radiation Shielding]" and "Blast Resistance" as in 1.12.2.
- Machine outlines cover the whole multiblock.
- New bobbleheads: Golem, Norwood and SilentYeti.
- Jetpacks kick up block dust as in 1.7.
- "Cycle Tool Abilities" is a rebindable key.

### Fixed
- Blast resistance now uses 1.7's effective scale, and radiation-sealing blocks update the radiation walls when placed,
  removed or opened.
- Cables, ducts, box ducts, box cables and pneumatic tubes are drawn in the chunk mesh, so painted blocks are no longer too
  dark; coated ducts can be painted as in 1.7.
- Shift-click routes items into the right slots (batteries, fuels, inputs) in 25 machines.
- Watz: placement dupe and GUI tanks and gauge (GitHub issues 37, 38); crates emptied by a player break on 1.20.1
  (issue 39).
- Container titles, item icons with part textures, recipe numbers in JEI and ghost grids (GitHub issues 24-27).
- Fluid identifier sneak-click into barrels and tanks (issue 29); gluon gun ammo use with the daylight cycle off, flamer
  loop and fuel (issue 30); gluon gun tooltip damage (issue 40).
- Cargo elevator ownership, movement, riders, drops and saving.
- Waste drum voided stacked items when they cooled; machine inventories now respect their slot limits.
- Digamma particles turn into a quasar when dropped, as in 1.7; only the right waste items are protected while dropped.
- Pb-209, Au-198 and other 1.12.2-only powders had no radiation; any-material group tags use 1.7's order (technetium steel
  before cadmium steel).
- RBMK terminal legend, RoR terminal rotation, ReaSim boilers made no steam, AE2 cells on 1.20.1 Forge.
- Gas blocks no longer show an outline or block the crosshair; JEI hides 1.7's hidden items; molten metals and fluid icons
  look up all their recipes.
- Depth ores keep their floor through bedrock; Sable dupes, drills on sub-levels and ducts into foreign tanks.
- Disperser canister and glyphid gland icons; break particles for seven machines that showed the missing texture.
- RBMK lids and the RBMK tool are in the creative tabs; occult shotgun and assembly machine recipe ingredients.

## 1.0.0

Initial release

- Install a normal elytra in a chestplate at the armor modification table to glide and use firework boosts while wearing armor. The stored elytra keeps its durability and wears during flight.
