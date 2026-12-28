# World Tree (NeoForge 21.1.268, Minecraft 1.21.1, Java 21)

Build: `./gradlew build` (jar lands in `build/libs/`). Try it: `./gradlew runClient`.

## Playing
- Craft: 8 dark oak saplings around a golden apple, or take it from the Natural Blocks creative tab.
- Plant one sapling and use bone meal once: a dark oak grows.
- Use bone meal on the logs at the base to feed it. Sneak to feed a whole stack.
- Right-click the base with an empty hand for tier, bone meal, water and progress.
- Testing: `/worldtree finish` (cheats on) completes the next tier quickly, ignoring water.

| Tier | Height | Bone meal | Water sources | Within | Growth (MC days) |
|---|---|---|---|---|---|
| 1 | 8 | 1 | 0 | - | instant |
| 2 | 16 | 32 | 8 | 10 | 2 |
| 3 | 32 | 128 | 32 | 18 | 2.5 |
| 4 | 64 | 384 | 96 | 30 | 3 |
| 5 | 140 | 1024 | 256 | 48 | 4 |

Water counts from 6 below the sapling to 2 above. Balance numbers are in `Tiers.java`.

## Known limits of this version
- Natural water (ocean, river) counts, so planting on a shore is easy mode.
- Leaves do not decay after the tree is chopped.
- Roots and trunk can replace dirt and grass. Stone, builds and fluids are left alone.
