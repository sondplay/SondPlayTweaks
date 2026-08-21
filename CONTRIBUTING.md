# Contributing

## Ground rules for patches

A patch gets added here only if it clears these:

1. **Read the bytecode first.** Every claim in the README traces to a disassembly or a comparison
   against vanilla. `javap -p -c` on the target class, before writing anything. The leaf patch
   changed shape entirely once the disassembly showed the block's drops lived inside the branch
   the original plan was going to cancel.
2. **Say what was measured and what was inferred.** "This is 17% of the tick" is a claim that
   needs a profile behind it. If there isn't one, the README says so.
3. **Never A/B two profiles.** Each profiling run happens on a different world, in a different
   region, with different terrain and a different mob population. Comparing run A to run B
   measures the worlds, not the patch, and it will manufacture a result every time. Read *ratios
   within a single run* — what dominates, what is a rounding error, what shape a hot path has.
   To measure a patch, the setup has to be reproducible (superflat, N entities spawned by
   command), not two ordinary sessions placed side by side.
4. **A profile cannot show what a patch prevented.** Work that was skipped does not appear. If a
   guard exists to stop handlers from running, the handlers it stopped are invisible, and the
   surviving ones are not a measure of what it saved. Costs are measurable; avoided costs are
   not. Do not write a verdict that depends on the counterfactual.
5. **Absence in a profile is not zero.** A block that never ticked in the profiled region may
   dominate somewhere else. Say where the profile was taken.
3. **No behaviour loss disguised as optimisation.** Throttling a mob's update by distance makes
   the mob visibly worse; that is not a performance fix, it is a downgrade with a benchmark
   attached.

## Mixin rules for 1.7.10

Each of these cost either a crash or hours of bytecode reading.

**Never touch `net.minecraft.client.*`.** Rendering belongs to Angelica, which carries a
hardcoded incompatibility list (`optifine`, `fastcraft`, `optimizationsandtweaks`) and removes
matching mods from the boot. Sharing that space is not a negotiation you win.

**Target the mod class, never the vanilla superclass.** A subclass that overrides the method
escapes an `@Overwrite` on its parent — virtual dispatch calls the subclass. Mods that patch
`BlockLeaves` have never covered OreSpawn's leaves for exactly this reason.

**Prefer a cancellable `@Inject` over `@Overwrite`.** `@Overwrite` replaces the method body, and
every injection point another mod relies on disappears with it. Observed live: a leaf-decay mod
overwriting `BlockLeaves.func_149674_a` at priority 1000 killed BugTorch's `@At("STORE")`
injection at priority 100, producing `MixinApplyError` → `NoClassDefFoundError` → no boot.

**List mixins in the JSON, not through a plugin.** A `MixinPlugin` that populates the list at
runtime means anyone auditing the mod has to disassemble it to find out what it loads. Both
OptimizationsAndTweaks and the noleafdecay fork do this, and both cost real time to audit.

**Static members in a mixin must be `private`**, or you get `InvalidMixinException`.

**`@Overwrite` requires `@author` and `@reason`** in the javadoc.

**No ASM class transformers.** In a lwjgl3ify + RetroFuturaBootstrap setup they are unreliable —
lwjgl3ify adds packages to the `LaunchClassLoader` transformer exclusion list, and a transformer
in an excluded package registers successfully, logs nothing, and silently never runs. Mixin is
the only dependable route here.

## Build

`bash build.sh`. See the README for why there is no Gradle. Keep `SondPlayTweaks.VERSION` and the
`VERSION` variable in `build.sh` in sync — the script refuses to build otherwise.

**Before adding a populate offset, read the generator's first instructions.** There is no
convention about where the +8 lives — it is per-class, and both halves of it exist in vanilla:

    WorldGenMinable       x+8, z+8 at the top of generate    -> the caller adds nothing
    WorldGenLakes(Meta)   iinc -8 at the top of generate     -> the caller adds +8
    WorldGenHellLava      no adjustment                      -> the caller adds +8
    WorldGenRubberTree    no adjustment                      -> the caller adds +8

A call site with no `+8` is therefore not evidence of a bug. `javap -c` on the generator and look at
the first few instructions of `func_76484_a` before deciding anything.

This cost a released build. v0.9.1 offset Biomes O' Plenty's quartz call, which self-offsets — the
result was +16, the vein was pushed out of the chunk, and it *created* a cascade at a line that had
never appeared in the log before. BoP's share went from 980 to 1260 events, and the patch was read
as "applied but not working" for an entire session because the stacktrace showed the handler in the
call chain. Confirmation that an injection applied says nothing about whether it was right.

The check that would have caught it in seconds: ArchaicFix fixes this same family of bugs in
vanilla, and its `MixinChunkProviderHell` redirects `WorldGenHellLava` and nothing else. When a
patch for the same bug already exists somewhere, compare against its target list first.

**`@Redirect` demands the exact owner type of the call.** Naming a supertype fails at apply time
with `InvalidInjectionException: Found unexpected argument type ... expected ...`, which takes the
game down at init. When the owner belongs to the target mod and is therefore not on this project's
compile classpath, use `@ModifyArgs` instead — it takes only an `Args` box and never names the
owner. Observed on MineFactory Reloaded's `WorldGenLakesMeta`.

**Never build a Java string literal through a shell heredoc.** A `\n` written inside a Python
heredoc reaches Python as a real newline, which lands in the `.java` file as a literal line break
inside the string and fails to compile. This has now cost three build cycles. Edit the file
directly, or write the script to disk first and run it as a file — the heredoc is the trap, not
Python.

**`deobfed.jar` is vanilla; the game runs Forge.** They are not the same class. Forge rewrites
several vanilla methods, and a check you found in vanilla may live somewhere else at runtime.

Observed: vanilla keeps the "is this chunk populated" test inside `World.setBlock`
(`func_147465_d`). Forge pulls it out into `markAndNotifyBlock`, a method Forge adds, and has
`setBlock` call that. A `@Redirect` aimed at `func_147465_d` therefore scanned **zero** targets and,
with `defaultRequire: 1`, killed the boot with `InjectionError: ... (0/1) succeeded`.

Before targeting any vanilla method, disassemble it from **forgeSrc**, not from `deobfed.jar`. Use
`deobfed.jar` only to look up SRG member names.

Two follow-on rules from the same crash:

- **Forge-added methods are not SRG-renamed.** `markAndNotifyBlock` is literally that at runtime.
  When one injection mixes a Forge name with a vanilla SRG name, `remap = false` is the honest
  setting: it makes Mixin take both exactly as written.
- **Put `require = 0` on any patch that is an improvement rather than a necessity.** A miss should
  degrade to "the patch does nothing", never to a boot failure. A counter in `/spt` is what tells
  the two apart afterwards.

**A `World` under construction is not a finished `World`.** `World.<init>` calls
`WorldServer.initialize()` → `createSpawnPosition()`, which places blocks — and all of that runs
*before* the `WorldServer` constructor has assigned its `PlayerManager`. Any injection reached from
`setBlock` must therefore tolerate a null `PlayerManager`, a null spawn point, and a world that is
not yet in `DimensionManager`.

This crashed every new world with `NullPointerException: ... func_73040_p() is null`, and it did not
show up in normal play at all — the patch had already been tested by loading an existing world.

Rule: for anything injected into a path that worldgen can reach, ask what state exists *the first
time the method is called on a brand new world*, not what exists once the game is running. And test
a fresh world before calling such a patch done.
