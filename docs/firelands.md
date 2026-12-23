# Firelands

Firelands provides a temporary source of Nether materials for playtesting. It ships inside Skyweave: Compatibility Patches for Minecraft 1.21.1. Use the same Compat build on the client and server. No separate dimension download or Resource Patches installation is required.

1. Build an upright smooth basalt frame. Leave an empty opening 2 to 21 blocks wide and 3 to 21 blocks high.
2. Place an amethyst shard and a lava bucket beside each other in a crafting grid to make a Firelands Portal Igniter.
3. Use the igniter on the inside of the frame. An incomplete or obstructed frame keeps the igniter. A successful activation consumes one in survival.
4. Step into the portal to travel immediately. A portal in Firelands leads to the Overworld, even when you originally entered from another dimension.

Firelands has a fixed midnight clock, red fog, netherrack terrain, lava, quartz veins, and blazes. Beds and respawn anchors cannot set your spawn here.

## World identity

The dimension and biome use `skyweave_firelands:firelands` in their respective registries. The MCreator prototype used temporary identifiers. This port does not migrate prototype saves. Keep a backup before changing the mods that supply dimensions to an existing world.

The [Firelands module](../firelands/src/main) owns the dimension, biome, portal, and recipe. Both NeoForge feature modifiers select only the Firelands biome. The terrain uses the original noise settings, with a minimum Y of −64, height of 384, lava level of 32, and coordinate scale of 1.
