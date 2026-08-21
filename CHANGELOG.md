# Changelog

## 0.9.46

Everything between 0.5.3 and here, released at once. Those forty-one versions were built and run
in the pack this mod exists for, but they were never committed, so there is no per-version history
to publish and inventing one would be a lie. What follows is grouped by the mod being patched.

**A crash, and where it came from.** Et Futurum registers its levitation potion only when
`enableShulker` is on, but the shulker bullet reads it with no guard. The first attempt at the fix
wrote `-1` as a sentinel and checked for it later — which does not survive EndlessIDs, whose own
mixin on `PotionEffect` widens the id space and does not preserve a value written that way. The
guard reads `Potion.potionTypes` directly now. Looking for a value you wrote yourself is not a
check.

**The Lucky Block was never reading its own config on Java 17.** The mod evaluates its drop file
through a JDK JavaScript engine, and Java 15 removed Nashorn, so the lookup returns null and the
mod rejects everything — a literal `200` included. A hundred of its hundred and seventy-six drops
loaded broken. A drop naming an unregistered block separately handed `null` to a falling-block
entity and took the world down on its next tick.

**Morphs and hats were being deleted on every save.** AoA rebuilt the shared
`ForgeData/PlayerPersisted` tag from its own keys and wrote it back over the top of whatever else
lived there. Its keys are merged in now; AoA sees no difference.

**Advent of Ascension, performance.** Thirty-six mobs asked which players were nearby by walking
every chunk in a box every tick; five Creeponia creepers ran a 41x21x41 crowd scan before the tests
that had already rejected the spawn; a hundred and two projectiles pushed particles into the client
renderer from the server thread; the boss bar rebuilt forty-five texture paths per frame; the HUD
allocated a config helper per frame to read one boolean.

**OreSpawn.** Boss head parent lookups and worm target scans are cached and throttled. The King
altar and the giant ore tree have configurable rarity, which the mod hardcodes at 2000 and 50. The
beaver drops the wood it actually cut instead of oak. And the cut trees: Hodgepodge's fastload
sends a chunk as soon as it has been ticked once, while OreSpawn builds its trees with raw writes
that send no packet, so anything added after that never reached the screen.

**Worldgen cascades.** BuildCraft oil, Tropicraft flowers and LootGames dungeons read outside the
chunk they are populating; Biomes O' Plenty and MineFactory Reloaded dropped the `+8` populate
offset on some generators. Read `CONTRIBUTING.md` before touching another one of these — v0.9.1
offset a Biomes O' Plenty generator that already self-offsets, and *created* a cascade that had
never appeared in the log before.

**Et Futurum, the rest.** Lanterns stand on Extra Utilities microblock walls. Azalea goes into a
flower pot and is visible once it is there, through GTNHLib's `IFlowerPottable` rather than a
seventeenth mixin fighting over `RenderBlocks`. Cave vine attempts per chunk and the cherry tree
biome list are both configurable, neither being so in the mod.

**Smaller ones.** Enchanting Plus no longer drops the connection when the server replies to its
packets. The Wakanda map works in every jungle rather than one. A familiar keeps its owner across a
respawn. BetterQuesting opens on the first chapter.

**Diagnostics.** `xpDeathProbe`, `persistedProbe`, `dimensionProbe` and `/spt cherry`. Each exists
because a bug could not be attributed from the log, and each is off by default.

**Config.** Up to 0.9.12 the save routine wrote nine of seventeen keys, so anything set in the
other eight survived one session and was quietly dropped on the next boot. Every key is written
now.

**Build.** The classpath roots are environment variables with working defaults. The published
script had named an instance that was already deleted, which meant the repository could not be
built by anyone, its author included.


## 0.5.3

Two bugs the counters found on the first run that produced any.

**The leaf patch still was not applying, because of mod id casing.** `getMixins` gated on
`loadedMods.contains("orespawn")`, but OreSpawn's `mcmod.info` declares `"modid": "orespawn"`
while the `@Mod` annotation on `danger.orespawn.OreSpawnMain` declares `modid = "OreSpawn"` — the
jar disagrees with itself, and it is the annotation that reaches this method. The gate silently
returned an empty list and the log said `Preparing mixins.sondplaytweaks.late.json (0)` and
nothing else. The check is now case-insensitive, and `getMixins` logs what it decided, because a
gate that declines in silence is indistinguishable from one that was never called.

Also removed the config check from `getMixins`: that runs at `CONSTRUCTING` and the config file is
not read until `preInit`, so it could only ever have seen the compiled-in default. The switches
are honoured at runtime inside each mixin, where they belong.

**The Superheroes guard was cancelling handlers for players wearing the gear.** New cache entries
recorded their last-scan time as `Long.MIN_VALUE` to mean "never scanned", but `now -
Long.MIN_VALUE` is roughly 9.22e18 + 1.75e12, past `Long.MAX_VALUE`. It overflowed negative, the
`> TTL` test was never true, the inventory scan never ran, and the entry stayed at "no gear"
forever. The timestamp now starts at 0.

The counters are what exposed it, in a single line that could not be true:

```
skipped 29034776 not-player + 123352 no-gear | allowed 0
gear rescans 0
```

123352 handlers cancelled for "no gear" against zero inventory scans.

## 0.5.1

**Adds `ForceLoadAsMod: true` to the manifest. Without it FML never loaded this as a mod at all.**

A jar that declares a `TweakClass` is classified by FML as a library rather than a mod unless it
also says otherwise, and the log says so plainly:

```
[FML]: Skipping known library file ... SondPlayTweaks-1.7.10-0.5.0.jar
[FML]: Skipping already parsed coremod or tweaker SondPlayTweaks-1.7.10-0.5.0.jar
```

Two things broke from that one omission:

- The `@Mod` class never constructed, so 0.5.0 produced no config file, no `/spt` command and no
  summary — the entire point of that release.
- GTNHMixins discovers `ILateMixinLoader` implementations through FML's ASMData table, which only
  contains classes from jars loaded as mods. Ours was never in it, so the late config was never
  registered and **the OreSpawn leaf patch has still never applied**, in any version.

The two early mixins were unaffected and did apply — the log shows `MixinASMEventHandler` merged
into `ASMEventHandler` and `MixinPathNavigateThrottle` into `PathNavigate`, with no injection
errors. Being able to see all of this at a glance is what 0.5.0 was for; it found its own bug on
the first boot.

## 0.5.0

Makes the mod observable. Nothing about what the patches do changes.

- **Counters and a periodic summary.** Each patch counts what it does; a line goes to the log every
  `statsIntervalSeconds`. Nothing logs per call — these methods run thousands of times per tick and
  a log line in any of them would cost more than the patch saves.
- **`/spt`** prints the counters on demand and clears them, so a single action can be measured:
  `/spt reset`, do the thing, `/spt`.
- **`config/sondplaytweaks.cfg`, with a switch per patch.** Turning one off and seeing whether a
  symptom moves is the only reliable way to attribute a change to a patch in a pack this size. A
  disabled patch still has its mixin applied and returns immediately.
- **`verbose=true`** logs every individual decision instead of counting it. It writes from inside
  per-tick hot paths and will cost more than every patch here saves. For pinning down one entity,
  briefly, on purpose.

## 0.4.0

- **OreSpawn entities get vanilla's path recompute cooldown and failure backoff.** The largest
  single cost in the profile: `GiantRobot` 7.12, `Hammerhead` 4.04 and `Godzilla` 1.82 ms/tick in
  `tryMoveToEntityLiving`, **12.98 ms/tick** from three classes against a 50 ms budget, with
  8.57 ms of that spent reading blocks inside A*. The cause is not how often OreSpawn paths — its
  callers are gated behind their own rolls — it is that an unreachable target is re-pathed at full
  rate forever, because the mod calls `PathNavigate` directly out of `updateAITasks` and skips the
  delay counter and failure penalty that `EntityAIAttackOnCollide` gives every vanilla mob. This
  reproduces that arithmetic at the navigator level, scoped to `danger.orespawn.` classes.
- **Removed the water despawn patch.** It shortened the despawn timer for junk items floating in
  water from five minutes to thirty seconds. It was carried over from the pack's earlier patch jar
  because it was there, not because it had earned a place: there was no measurement behind it, and
  it made loot disappear ten times faster, which is a behaviour change a player pays for. That is
  the exact thing `CONTRIBUTING.md` rule 3 forbids.

## 0.3.0

Absorbs the pack's earlier patch jar, which is now retired.

- **Superheroes Unlimited event handlers skip entities they cannot affect.** Carried over, with
  every reflective access removed. The inherited version reached the event's entity through
  `Field.get` and spent 1.94 ms/tick on it — `LivingEvent.entityLiving` is `public final`.
  `ASMEventHandler.owner` and `.readable` are now `@Shadow`ed, the player test is an `instanceof`
  instead of a class-name string search, and the inventory scan uses the real fields. Its periodic
  cache cleanup used `(++n & 0x2710) == 0`, a bitwise AND rather than a modulo, which fired for
  n = 1 through 15 and then only sporadically; it is now `% 10000`.
- **Worthless drops in water despawn in 30 seconds instead of 5 minutes.** Carried over unchanged
  in behaviour. Player-dropped, enchanted, named, unstackable and OreSpawn items are untouched.
- A third patch from that jar was dropped rather than migrated: it fixed a `ClassCastException` in
  `MorphState.parseTag` that Morph 0.9.2 caused by casting the NBT map to `HashMap`. Morph 0.9.3
  casts to `Map`, so the crash is gone at the source. That mixin had also never applied — it was
  in an early config targeting a mod class, the same bug fixed in 0.2.0.
- **Build fix: classpath order.** 1.7.10 runs with MCP class names but SRG member names, so
  without a refmap the emitted bytecode has to name SRG members or die with `NoSuchMethodError`.
  The build now puts an SRG-named Minecraft jar ahead of the MCP-named one. This is why the
  inherited code used reflection everywhere — it was working around not having one.

## 0.2.0

**The leaf patch in 0.1.0 never applied.** It was registered in the early mixin config, which is
processed before FML puts ordinary mod jars on the classpath, so `danger.orespawn.BlockAppleLeaves`
and its three siblings did not exist yet and Mixin dropped the mixin with a warning instead of an
error. Boot continued and nothing was patched.

- Moved every mixin to `mixins.sondplaytweaks.late.json`, registered through GTNHMixins'
  `ILateMixinLoader` at `LoaderState.CONSTRUCTING`. Mod classes are loadable by then.
- Each patch is now gated on `loadedMods` containing its target mod, so an absent mod means the
  mixin is simply not requested rather than producing a not-found warning.
- UniMixins is now a hard requirement, not just "any Mixin 0.8+ provider".
- Renamed from `$ondPlayTweaks` to `SondPlayTweaks`: GitHub strips `$` from release asset
  filenames, so the published jar did not match the documented name.
- Replaced the leaf patch's "not measured" note with what a profile actually shows, and with the
  caveat that the profile was taken in the overworld rather than in the OreSpawn dimensions where
  the symptom was reported.

## 0.1.0

First release.

- **OreSpawn leaves no longer delete themselves.** The mod's four leaf classes override
  `func_149674_a` with a decay implementation that has no "needs check" metadata gate and no
  flood fill, so canopy leaves on large trees decay simply for having spawned more than 3
  Manhattan steps from a log. Cancels `removeLeaves` rather than the whole tick method, which
  keeps the XP bottle drops and the day/night Scary ↔ Apple transformation intact.
