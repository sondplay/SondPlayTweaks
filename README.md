<div align="center">

# SondPlayTweaks

**TPS and FPS fixes for Minecraft 1.7.10.**

Crashes, memory leaks and decade-old lag in mods nobody maintains any more. Every patch is its
own switch, so you take what you want and leave the rest.

`Minecraft 1.7.10` · `Requires UniMixins` · `v0.9.77` · `LGPL-3.0`

</div>

---

## What it fixes

**The OreSpawn tree lag.** Its four leaf classes run a 5×5×5 Manhattan search on every
random tick, with none of vanilla's "needs checking" bit — which is why its dimensions crawl and
its trees fall apart on their own. Every leaf-decay mod misses it, including the one most packs
ship: `noleafdecay-1.0fork1` uses `@Overwrite` on `BlockLeaves`, and a subclass that overrides the
method escapes a superclass overwrite. This targets the four classes directly.

**The NEI memory leak.** Memory to 99% within two minutes of loading a world — an empty world,
standing still — then a freeze, then the same on the next world. NEI's anvil repair cache walks its
item list against itself, deep-copying NBT for every pair, on a thread where a normal profile cannot
see it.

**Morphs and hats stop disappearing.** Advent of Ascension rebuilt the shared
`ForgeData/PlayerPersisted` tag from its own keys and wrote it back over the top — deleting Morph's
entire list, every Hats unlock and the worn hat, on every single save.

**Eight crashes that had no workaround.** A shulker bullet with shulkers disabled, a Lucky Block
drop naming an unregistered block, ExtrabiomesXL water plants above metadata 15, the Wakanda
citizen with an unexpected villager profession, Enchanting Plus dropping the connection on any
server reply, six Superheroes Unlimited villains casting whatever walked into them, and its Mark VII
Pod reading a position off an owner who left the dimension, and an OreSpawn bobber that came back
from disk without its angler.

**Mobs that stopped searching every tick.** OreSpawn's entities never had the path recompute
cooldown vanilla has always had, its boss heads walked a 64-block box looking for their own parent,
and its worms scanned for a target twenty times a second. Thirty-six Advent of Ascension mobs walked
every chunk in a box to find nearby players, and five of its creepers ran a crowd scan after the
spawn had already been rejected.

---

## Compatibility

**Built inside a 269-mod pack on the GTNH stack**, and run there daily: UniMixins, lwjgl3ify,
RetroFuturaBootstrap, Angelica, ArchaicFix, Hodgepodge, BugTorch, FalsePatternLib, GTNHLib,
Celeritas. Tracks their current releases rather than pinning to old ones.

**Needs none of them.** UniMixins is the only hard requirement — everything else is optional, and
every patch is requested only when the mod it patches is actually loaded. A pack with none of the
above loads this mod and gets exactly the patches that apply to it, with no warnings and no
missing-target errors.

**Java 8 through 25.** The emitted bytecode is Java 8 because Mixin merges these methods into
classes compiled for Java 6; the runtime above it is free. One patch exists specifically because
Java 15 removed Nashorn.

**One mixin targets a vanilla class; the rest do not.** Every target is a mod class, named as a string. Four
patches reference `net.minecraft.client.*`, but they reach rendering through the mod's own class or
through GTNHLib's pottable-plant API — never by mixing into `RenderBlocks`, which already has
sixteen mods fighting over it. The exception is `PathNavigate`, where the gate engages only for
classes under `danger.orespawn` and every other mob pays one byte-field read; it ships off.

**Nothing here uses `@Overwrite`.** A hard overwrite deletes the method body and destroys the
injection points every other mod depends on. Every patch is a cancellable `@Inject`, a `@Redirect`
or a `@ModifyConstant`, and every mixin config sets `injectors.defaultRequire` to `0` — so a mod
that is present but a different version than a patch was written against loses that one patch and
logs it, instead of taking the game down.

---

## What it fixes

### OreSpawn

- **Leaves stop deleting themselves** — all four classes (apple, crystal, experience, scary),
  across Utopia, Extreme, Village Mania, Islands, Crystal and Chaos.
- **Trees arrive whole instead of cut in half.** Hodgepodge's fastload sends a chunk as soon as it
  has been ticked once; OreSpawn then builds its trees with raw writes that send no packet, so
  everything after that never reached the screen. Fixed per dimension, so Hodgepodge's other
  fastload paths stay on everywhere and the one-minute freezes do not come back.
- **Path recompute cooldown and failure backoff** — 12.98 ms/tick measured across three classes.
- The King, Queen and Godzilla heads stop walking a 64-block box for their own parent every tick.
- **All three worm sizes stop scanning for a target every tick**, in both methods that do it, with
  no cooldown and no client guard. A 16-block cube is three chunks of entity list, and a Big Worm
  spawns forty smaller worms, so one nest is around eighty of those searches per tick. Measured with
  150 Large Worms alone in a world: 2.07 ms each, the most expensive of 806 entities timed.
  The cache has one slot per class asked for — where a worm makes two searches in a method they ask
  for different things, and one slot answers the second with the first one's result.
- **A bobber with no angler is removed instead of crashing the tick.** Vanilla never writes the
  angler to NBT — it does not have to, since in ordinary play the bobber is built with the player and
  removed when the rod leaves their hand. But the mod registers the entity, so the game rebuilds it
  out of a chunk file with everything except the angler, and the first tick reads the held item off
  null. Quitting with a line in the water is the whole recipe. It is removed one test earlier than
  the mod already removes a bobber nobody is holding.
- **The beaver drops the wood it actually felled.** It built the drop with metadata 0, so spruce,
  birch and jungle all came out oak.
- **And it fells every log, not four of them.** Its `isWood` compares against `Blocks.log` and
  stops, so acacia and dark oak are invisible to it in vanilla and no modded tree exists as far as
  it is concerned. It reads `logWood` from the ore dictionary now.

### Advent of Ascension

- **Morphs and hats survive a save** (see Highlights).
- 36 mobs stop walking every chunk in a box, every tick, to find nearby players.
- Five Creeponia creepers stop running a 41×21×41 crowd scan *after* the height and difficulty
  tests had already rejected the spawn.
- 102 projectiles stop pushing trail particles into the client renderer from the server thread — a
  data race, and past 4000 particles an O(n) arraycopy per add.
- The boss bar stops rebuilding 45 texture paths every frame of a fight, and the HUD stops
  allocating a config object and a scaled-resolution object every frame to read one boolean.

### Et Futurum Requiem

- **Ticking-entity crash from a shulker bullet** when `enableShulker` is off. The levitation potion
  is only registered with that switch on, and the bullet reads it with no guard.
- **Azalea goes into a flower pot, and is visible once it is there** — flowering told apart from
  plain. It was never marked pottable, and forced in it drew as nothing, because it returns a
  custom render type the pot has never heard of.
- Lanterns stand on Extra Utilities walls, which are ForgeMultipart microblocks rather than blocks.

### Not Enough Items

- **The 23-million-`ItemStack` repair cache** (see Highlights). Its key hashes on the `Item` alone
  while its `equals` compares item, damage *and* NBT, so every subtype of one `Item` lands in a
  single bucket that cannot be treeified. Measured here: **2,374,354,723 comparisons** before a
  single repair recipe is considered, 83% of them from ForgeMicroblock's one `microblock` Item and
  its 62,904 stacks. Hashing the damage as well — on exactly the condition `equals` uses — spreads
  the buckets and keeps the repair tab.

### Lucky Block

- **100 of its 176 drops were loading broken on Java 17.** It reads its drop file through a JDK
  JavaScript engine, and Java 15 removed Nashorn — so it rejected its own config, a literal `200`
  included.
- A drop naming an unregistered block no longer hands `null` to a falling-block entity and takes
  the world down on the next tick.

### Worldgen

- BuildCraft oil, Tropicraft flowers and LootGames dungeons stop reading outside the chunk they are
  populating, which forced that neighbour to generate, which populated, and cascaded.
- Biomes O' Plenty and MineFactory Reloaded generators get back the `+8` populate offset they
  dropped.
- ExtrabiomesXL water plants stop crashing on metadata above 15 — the block indexes a sixteen-entry
  array with raw metadata.

### Everything else

- **Enchanting Plus stops dropping the connection.** It casts the *client* net handler to the
  server one when decoding its own packets, so any reply from the server throws inside netty. The
  value that cast produces is never read.
- **Seven Superheroes Unlimited villains stop crashing on anything that is not alive.** Catwoman,
  the Joker, Loki, Professor Zoom and the Scarecrow cast the colliding entity to `EntityLivingBase`;
  Frozo casts it to `EntityPlayer`, so for her another mob is enough. The first half of the same
  method does test with `instanceof`, so it is one missing check rather than a misunderstanding. It
  only fires mid-swing, which is why it can sit unnoticed for years — a boat took the server down.
  The switch the branch reads is answered instead of the branch being removed, so the push, the
  animation and every branch against a real target are untouched. The Radioactive Spider is the
  seventh and the worst: its `instanceof` covers only the first of four blocks, and the three after it
  are gated on dice rather than on a swing, so contact with a boat is about a one-in-three chance of
  going down on the first roll alone, every tick. Its three `Math.random` calls are answered with
  zero when the thing it touched cannot be webbed, which skips all six casts at once.
- **The Mark VII Pod waits for its owner instead of crashing.** Six instructions into its update it
  reads `getOwner().posY` with no test, and `getOwner` is null the moment that player is not in this
  world — logged out, through a portal, or dead. It is the only one of the Iron Man entities with the
  hole; the thirty-odd Mark armours all reach for the owner behind an `ifnull`. With no owner there
  is nothing to follow, so the pod hangs where it is and picks up when the owner is back.
- The Superheroes Unlimited Wakanda map works in every jungle. The mod compared the biome by
  identity against one vanilla jungle, so JungleHills, JungleEdge and every modded jungle failed
  silently while savanna worked. Its citizen also stops throwing on a villager profession outside
  its skin array.
- Familiars keep their owner across a respawn — the player entity they held gets replaced.
- Superheroes Unlimited event handlers skip entities they cannot affect — and for mobs they are
  taken out of the dispatch array entirely, so the loop does not walk them either. The counters
  measured over 35 million cancelled dispatches in a normal minute before this.
- BetterQuesting opens on the first chapter.

---

## What you can configure

Things the mods hardcode and never exposed. All in `config/sondplaytweaks.cfg`, alongside a switch
for every patch above.

| | |
|---|---|
| `orespawnAltarRarity` | One chunk in N for the King altar — the temple whose chest holds both the King and the Queen egg. OreSpawn hardcodes 2000. |
| `orespawnOreTreeRarity` | One chunk in N for the giant ore tree. OreSpawn hardcodes 50. Ordinary big trees are a different generator and untouched. |
| `caveVineAttempts` | Placement attempts per chunk for cave vines and glow berries. Et Futurum hardcodes 20. |
| `cherryBiomeTypesAdd` | Extra biome dictionary types that may grow cherry trees, on top of the `MOUNTAIN` Et Futurum allows. Nether, End, ocean, river, beach and mushroom are refused whatever you write. |
| `honestChunkSendDims` | Which dimensions wait for their own population before the chunk is sent. |
| `statsIntervalSeconds` | How often the counters print, or `0` to silence them. |

---

## Diagnostics

Off by default. Each exists because a bug could not be attributed from the log.

- **`/spt`** — what each patch has actually done since the last summary. It was these counters that
  exposed a `Long.MIN_VALUE` overflow silently cancelling 123,352 handlers against zero scans.
- **`/spt cherry`** — reads Et Futurum's live cherry generator: whether it exists at all, the
  rarity actually in use, its real biome list, and whether the biome underfoot is in it.
- **`/spt nei`** — names the mod making NEI's anvil repair cache expensive. Its `ItemStackKey`
  hashes on the `Item` alone but compares item, damage *and* NBT, so every subtype of one `Item`
  lands in a single bucket and N stacks cost N(N-1)/2 NBT comparisons. The cost is not the item
  count, it is how lopsidedly items are spread across `Item`s — which is why the same NEI is fine
  in one pack and unplayable in another.
- **`/spt leaves`** — every registered leaf block by registry name, for a shaderpack's
  `block.properties`. Modern packs list leaves in modern Minecraft names, so on 1.7.10 only vanilla
  leaves wave in the wind and every modded leaf stands still.
- **`/spt bench`** — puts a known number of one thing into an empty world and reports what it costs
  the server tick, read from the same `tickTimeArray` that `/spark tps` uses. Four modes: one entity,
  one block placed in a grid, a `sweep` that walks a whole batch and ranks them, and an `ab` that
  measures the same subject with one of this mod's own switches on and then off — which is the only
  way to prove a patch does what its comment claims. Creative only, and everything it spawns or
  places is undone at the end.
- **Experience probe** — XP at death, at the clone, and after the respawn.
- **Persisted-data probe** — `ForgeData/PlayerPersisted` at login and logout. This is what told a
  bad save apart from a bad load.
- **Dimension probe** — time per dimension change, chunks demanded against chunks generated.

---

## Known incompatibilities

- **`noleafdecay-1.0fork1`** `@Overwrite`s `BlockLeaves.func_149674_a` at priority 1000, which
  kills BugTorch's `@At("STORE")` injection at priority 100 and takes the game down at boot with a
  `MixinApplyError` into `NoClassDefFoundError`. That is between those two mods, not this one — but
  it is also why leaf decay needs targeting per class.
- **Angelica removes `optifine`, `fastcraft` and `optimizationsandtweaks`** from the boot entirely
  through a hardcoded list. Nothing here fights that.
- **Any mod that `@Overwrite`s a method this patches** wins, and that patch silently does nothing.
  `defaultRequire: 0` means it logs and the game keeps running. If a patch seems inert, that is the
  first thing to check.

**Probable, not confirmed.** Anything else redirecting the same mod methods — a second OreSpawn
tweak mod, a second NEI performance mod, another PlayerPersisted rewriter. Load order decides, and
whichever loses does so quietly.

---

## Deliberately not done

Investigated and rejected, and staying rejected.

- **Dropped item physics, in any form.** `EntityItem.onUpdate` measured 7.50 ms/tick, 20% of entity
  time — and it is still not a target. `EntityItem` already overrides `handleWaterMovement` with a
  leaner version; the cost scales with item count, not with the method, and that item count came
  from deliberately killing hundreds of bosses. Every way to attack it changes physics for every
  item from every mod, caches a value that goes stale when water changes, or deletes loot.
- **Asynchronous entity AI.** Leaf archived their own `AsyncGoalExecutor` after four months of
  correctness bugs, and theirs was a single lock-free thread rather than anything exotic.
- **`chunkLoadOverride` / `dummyChunk`.** Pathfinding never reaches disk in this configuration —
  0.3 ms/tick through a map hit, no `loadChunk` beneath it. Hodgepodge already closes it.
- **Bundling OptimizationsAndTweaks.** 301 mixins, 106 mods most packs do not have, no usable
  licence, and its own maintainer confirms it does not touch `updateAITasks` — the actual
  bottleneck here.

**Still open, measured, not yet written:** ExtrabiomesXL leaf decay (**2.85 ms/tick**, 29% of all
block-tick time — same fault as OreSpawn's, covered by neither Hodgepodge nor BugTorch), and
`findSomethingToAttack` sorting the full entity list before filtering it.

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

Classpath order, mixin phase selection, and the populate-offset rule are in
[`CONTRIBUTING.md`](CONTRIBUTING.md). All three have cost a released build.

---

## License

[LGPL-3.0](LICENSE). The LGPL incorporates the GPL by reference, so the full GPL-3.0 text is
included as [`GPL-3.0.txt`](GPL-3.0.txt).

Modpacks may bundle this freely. Forks must stay open.
