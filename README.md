# SondPlayTweaks

Mixin patches for Minecraft 1.7.10 — bugs and performance problems in old mods that nobody ever
fixed. Every patch starts from reading the bytecode of the mod being patched and comparing it
against what vanilla does. Where a number appears below, it was measured; where something was
inferred, it says so.

```
Minecraft   1.7.10
Requires    UniMixins
Version     0.9.47
```

Each patch has its own switch in `config/sondplaytweaks.cfg`, and its reasoning in the comment at
the top of its own mixin.

---

## OreSpawn

- **Leaves stop deleting themselves** — all four leaf classes (apple, crystal, experience, scary),
  across Utopia, Extreme, Village Mania, Islands, Crystal and Chaos. The leaf-decay mods that patch
  `BlockLeaves` never covered these, because a subclass that overrides the method escapes a
  superclass overwrite.
- **Trees arrive whole instead of cut in half.** Hodgepodge's fastload sends a chunk as soon as it
  has been ticked once; OreSpawn then builds its trees with raw writes that send no packet, so
  everything it added after that never reached the screen.
- **Entities get vanilla's path recompute cooldown and failure backoff** — 12.98 ms/tick measured
  across three classes.
- The King, Queen and Godzilla heads stop walking a 64-block box for their own parent every tick.
- All three worm sizes stop scanning for a target every tick, with no cooldown and no client guard.
- King altar and giant ore tree rarity become configurable. The mod hardcodes 1 in 2000 and 1 in 50.
- **The beaver drops the wood it actually felled.** It built the drop with metadata 0, so spruce,
  birch and jungle all came out oak.

## Advent of Ascension

- **Morphs and hats survive a save.** AoA rebuilt the shared `ForgeData/PlayerPersisted` tag from
  its own keys and wrote it back over the top, deleting Morph's entire list, every Hats unlock and
  the worn hat.
- 36 mobs stop walking every chunk in a box, every tick, to find nearby players.
- Five Creeponia creepers stop running a 41x21x41 crowd scan *after* the height and difficulty
  tests had already rejected the spawn.
- 102 projectiles stop pushing trail particles into the client renderer from the server thread — a
  data race, and past 4000 particles an O(n) arraycopy per add.
- The boss bar stops rebuilding 45 texture paths every frame of a fight.
- The HUD stops allocating a config helper and a scaled-resolution object every frame to read one
  boolean.

## Et Futurum Requiem

- **No more ticking-entity crash from a shulker bullet** when `enableShulker` is off. The levitation
  potion is only registered with that switch on, and the bullet reads it with no guard.
- **Azalea goes into a flower pot, and is visible once it is there** — flowering told apart from
  plain. It was never marked pottable, and forced in it drew as nothing.
- Lanterns stand on Extra Utilities walls, which are ForgeMultipart microblocks rather than blocks.
- Cave vine attempts per chunk become configurable. The mod hardcodes 20.
- Cherry trees can generate outside `MOUNTAIN`, chosen by biome dictionary type.

## Lucky Block

- **Its drop config parses on Java 17.** The mod reads that file through a JDK JavaScript engine,
  and Java 15 removed Nashorn — so it rejected its own file, a literal `200` included. 100 of its
  176 drops were loading broken.
- A drop naming an unregistered block no longer hands `null` to a falling-block entity and takes
  the world down on the next tick.

## Worldgen

- BuildCraft oil, Tropicraft flowers and LootGames dungeons stop reading outside the chunk they are
  populating, which forced that neighbour to generate, which populated, and cascaded.
- Biomes O' Plenty and MineFactory Reloaded generators get back the `+8` populate offset they
  dropped.
- ExtrabiomesXL water plants stop crashing on metadata above 15 — the block indexes a sixteen-entry
  array with raw metadata.

## Other mods

- **Enchanting Plus stops dropping the connection.** It casts the *client* net handler to the
  server one when decoding its own packets, so any reply from the server throws inside netty. The
  value that cast produces is never read.
- The Superheroes Unlimited Wakanda map works in every jungle. The mod compared the biome by
  identity against one vanilla jungle, so JungleHills, JungleEdge and every modded jungle failed
  silently while savanna worked.
- The Wakanda citizen stops throwing on a villager profession outside its skin array.
- Familiars keep their owner across a respawn — the player entity they held gets replaced.
- Superheroes Unlimited event handlers skip entities they cannot affect.
- BetterQuesting opens on the first chapter.

## Diagnostics

All off by default, all measured rather than guessed.

- `/spt` — what each patch has actually done since the last summary.
- `/spt cherry` — reads Et Futurum's live cherry generator: whether it exists, the rarity in use,
  its real biome list, and whether the biome underfoot is in it.
- `/spt leaves` — every registered leaf block by registry name, for pasting into a shaderpack's
  `block.properties`. Modern packs list leaves in modern Minecraft names, so on 1.7.10 only vanilla
  leaves wave in the wind and every modded leaf stands still.
- Experience at death, at the clone and after the respawn.
- `ForgeData/PlayerPersisted` contents at login and logout — how a bad save was told from a bad load.
- Dimension change timing, with chunks demanded against chunks generated.

---

## Compatibility

**No mixin here targets a vanilla class.** Every target is a mod class, named as a string. Four
patches do reference `net.minecraft.client.*` — the azalea in a flower pot, two AoA HUD patches and
the Enchanting Plus packet fix — but they reach rendering through the mod's own class or through
GTNHLib's pottable-plant API, never by mixing into `RenderBlocks`. Sixteen mixins already fight over
that class in the pack this was built for; a seventeenth is not a contribution.

**Nothing here uses `@Overwrite` on a vanilla class.** A hard overwrite deletes the method body and
destroys the injection points every other mod depends on. This is not hypothetical — in the pack
this mod was built for, `noleafdecay-1.0fork1` overwrites `BlockLeaves.func_149674_a` at priority
1000, which kills BugTorch's `@At("STORE")` injection at priority 100 and takes the game down at
boot with a `MixinApplyError` into `NoClassDefFoundError`.

Targeting mod classes rather than a vanilla superclass is also why these patches reach anything at
all: a subclass that overrides the method escapes a superclass overwrite, which is precisely why the
leaf-decay mods that patch `BlockLeaves` never covered OreSpawn.

Known to run alongside: UniMixins, lwjgl3ify, RetroFuturaBootstrap, Angelica, ArchaicFix, Hodgepodge,
BugTorch, FalsePatternLib, GTNHLib.

---

## Building

`./build.sh`. No gradle: the mixins target mod classes by name and SRG members that already appear
literally in the bytecode, so there is nothing to remap and the refmap is empty.

Three classpath roots, each overridable by environment variable, defaulting to a normal PolyMC
layout. Put your own in a `build.env` beside the script if they differ.

```
FORGE_CACHE   gradle cache holding Forge 1.7.10-10.13.4.1614
POLYMC_LIBS   PolyMC's libraries folder
MODS          the mods folder of the instance being patched
```

Classpath order, and which mixin phase a target belongs in, are covered in
[`CONTRIBUTING.md`](CONTRIBUTING.md). Both have cost a released build.

---

## Roadmap

Ordered by measured cost. Numbers are ms per tick from a 20-minute spark profile on a deliberately
overloaded world (hundreds of OreSpawn bosses fighting), server thread total **75.96 ms/tick**
against a 50 ms budget.

| Next | Measured |
|---|---|
| **ExtrabiomesXL leaf decay.** `BlockLeafEbxl` overrides `updateTick` and, like OreSpawn's, is covered by neither Hodgepodge's BFS decay nor BugTorch. | **2.85 ms/tick**, 29% of all block-tick time |
| `findSomethingToAttack` sorts the full entity list before filtering it. | `GiantRobot` 0.02, `Hammerhead` 0.05, `Godzilla` 0.03 ms/tick |

Two things were looked at and **rejected**, and stay rejected:

- **Dropped item behaviour, in any form.** `EntityItem.onUpdate` measured 7.50 ms/tick, 20% of
  entity time. It is not a target: `EntityItem` already overrides `Entity.handleWaterMovement` with
  a leaner version, the cost scales with item count rather than with the method, and that item count
  came from deliberately killing hundreds of bosses. Every way to attack it either changes physics
  for every item from every mod, caches a value that goes stale when water changes, or deletes loot
  the player wanted.
- **`chunkLoadOverride` / `dummyChunk`.** Pathfinding never reaches disk in this configuration —
  0.3 ms/tick through a fastutil map hit, with no `loadChunk` beneath it. Hodgepodge's
  `preventLoadingChunksWhenPathfinding` already closes it.

---

## License

[LGPL-3.0](LICENSE). The LGPL incorporates the GPL by reference, so the full GPL-3.0 text is
included as [`GPL-3.0.txt`](GPL-3.0.txt).

Modpacks may bundle this freely. Forks must stay open.
