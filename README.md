# World Tree (NeoForge 21.1.268, Minecraft 1.21.1, Java 21)

Build: `./gradlew build` (jar lands in `build/libs/`). Try it: `./gradlew runClient`.

## Playing
- Craft: 8 saplings of one kind around a golden apple, or take one from the Natural Blocks creative tab.
  Kinds: dark oak, oak, birch, spruce, jungle, cherry.
- Plant one sapling and use bone meal once: a young tree of that kind grows.
- Use bone meal on the logs at the base to feed it. Sneak to feed a whole stack.
- Right-click the base with an empty hand for tier, bone meal, water and progress.
- Testing: `/worldtree finish` (cheats on) completes the next tier quickly, ignoring water.

Heights below are for dark oak; other kinds differ (see `Species.java`). Costs are the same for all.

| Tier | Height | Bone meal | Water sources | Within | Growth (MC days) |
|---|---|---|---|---|---|
| 1 | 8 | 1 | 0 | - | instant |
| 2 | 16 | 32 | 8 | 10 | 2 |
| 3 | 32 | 128 | 32 | 18 | 2.5 |
| 4 | 64 | 384 | 96 | 30 | 3 |
| 5 | 140 | 1024 | 256 | 48 | 4 |

Water counts from 6 below the sapling to 2 above. Balance numbers are in `Tiers.java`.

## Effects
Drawn on the client, except for the wisps and a few flowers that open on bare grass at each tier-up.
- Wisps light the shade under the crown, the trunk and the bare branches, from tier 2. They are real light
  blocks that you can walk and build through, and they go out if their branch or the whole tree is cut.
  Spacing is in `CanopyLights.java` (ground, crown) and `BarkLights.java` (trunk, branches).
- Sap veins on the trunk beat like a heart. They flare when fed, dim when thirsty, and shine while growing.
- Each kind has its own air, sap colour and tier-up flower. Edit them in `client/Mood.java` and `Palette.java`.
- Reaching a tier rings a bell and rolls a ring of light over the ground. The last tier also raises a beam.
- From tier 2 the air around a tree takes on its colours: tinted sky and haze, a shining crown, wandering
  spirit lights, glowing grass and mist; light shafts join at tier 3. It builds up with each tier.
  Colours are in `client/Mood.java`, haze distances at the top of `client/Atmosphere.java`.
- Specks follow the vanilla Particles setting, and sounds follow the Ambient/Environment volume.

## Known limits of this version
- Natural water (ocean, river) counts, so planting on a shore is easy mode.
- Leaves do not decay after the tree is chopped.
- Roots and trunk can replace dirt and grass. Stone, builds and fluids are left alone.
