# NTM - Continuum (Only Bombs)

A stripped-down NeoForge fork of [Warfactory-Official/NTM-Continuum](https://github.com/Warfactory-Official/NTM-Continuum) keeping **only the 11 nuclear bombs, their assembly components, detonators, fallout/radiation aftermath, and the Sable & Happy Ghast integrations**.

## Included Content

- **Classic Nuclear Bombs (6):** Fat Man (`nuke_man`), Little Boy (`nuke_boy`), The Gadget (`nuke_gadget`), Ivy Mike (`nuke_mike`), Tsar Bomba (`nuke_tsar`), and N² Mine (`nuke_n2`).
- **Exotic Nuclear Bombs (5):** Custom Nuke (`nuke_custom`), F.L.E.I.J.A. (`nuke_fleija`), Solinium Bomb (`nuke_solinium`), The Prototype (`nuke_prototype`), and Balefire Bomb (`nuke_fstbmb`).
- **Detonators:** Remote Detonator, Multi-Detonator, Laser Detonator, Dead Man's Detonator, and Drop Detonator.
- **Assembly Components & Cells:** Cores, igniters, lenses/explosives, shielding, cooling units, quad fuel rods, fluid cells (`DEUTERIUM`, `TRITIUM`, `SAS3`, `AMAT`, `ASCHRAB`), Custom Nuke payload items, and Balefire Eggs.
- **Nuclear Aftermath:** Torex mushroom clouds, shockwaves, fallout rain, terrain vitrification (`waste_*`, `sellafield_*`, `fallout`, `balefire`), crater biomes, and radiation/hazard effects.
- **Integrations:**
  - **Happy Ghast** (`26.1-neoforge`): Rigged Fat Man aerial drop integration.
  - **Sable** (`1.21.1-neoforge`): Sub-level ship blast support (`SubLevelBlasts`).

## Supported Targets (NeoForge only)

- `26.1-neoforge` (Stonecutter active / source of truth, includes Happy Ghast)
- `1.21.1-neoforge` (includes Sable)

## Building

1. Clone this repository and [Golem-Core](https://github.com/Warfactory-Official/Golem-Core) side-by-side (`../Golem-Core`).
2. Build **one Stonecutter node at a time** (recommended on machines with ≤16 GB RAM instead of `chiseledBuild`):

   ```powershell
   .\gradlew.bat :26.1-neoforge:jar
   .\gradlew.bat :1.21.1-neoforge:jar
   ```

3. Run the dev client on a specific node:

   ```powershell
   .\gradlew.bat :26.1-neoforge:runClient
   .\gradlew.bat :1.21.1-neoforge:runClient
   ```

## License & Credits

Licensed under **LGPL-3.0** (see [`LICENSE`](LICENSE) and [`LICENSE.LESSER`](LICENSE.LESSER)).

Original mod by **HbMinecraft** and the HBM's Nuclear Tech Mod 1.7.10 team, NTM Community Edition, NTM Reloaded, NTM NEXT, and **Warfactory-Official / Golem** (NTM - Continuum).
