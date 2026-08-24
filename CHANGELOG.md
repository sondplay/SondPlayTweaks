# Changelog

## 0.9.81

**Modded saplings go in a flower pot, and a trapdoor put on the floor faces where you were
looking.** Two separate fixes, both to vanilla code, both caused by a vanilla method being asked a
question it was never written to answer.

### The flower pot

`BlockFlowerPot`'s guard is a hardcoded chain of `!=` against seven vanilla blocks. It names
`Blocks.sapling`, so the six vanilla trees go in and nothing else can, because that list is code,
not data.

GTNHLib's `IFlowerPottable` is already used here for the azalea, and it is the wrong door for this:
it works by implementing an interface on a target class, and there is no single target. This pack
has saplings in Twilight Forest, ExtraBiomes, Erebus, Forestry, IC2, Railcraft, Pam's, tropicraft,
Extra Utilities and Et Futurum. GTNHLib spends six mixins on Biomes O' Plenty alone that way.

So the test asks the block what it is, structurally, and never guesses at a class name:

    IS-A vanilla BlockSapling            covers everything that subclasses it
    ore dictionary entry "treeSapling"   covers everything that does not - and it is the
                                         mod's own declaration, not mine

Seventeen jars in this pack mention `treeSapling`.

**A sapling the pot cannot draw is refused, not swallowed.** `renderBlockFlowerpot` draws render
type 1 and render type 13 and nothing else; anything else goes in, is held, drops correctly, and
appears as an empty pot. That is exactly the bug the azalea had. Forestry's sapling is a tile entity
with its own renderer, so this is not hypothetical.

### The trapdoor

A trapdoor placed on the ground always opened south, whatever the player was aiming at.

Neither trapdoor mod is at fault. `BlockTrapDoor.onBlockPlaced` maps faces 2 through 5 - the four
sides - and has no branch for 0 or 1, because in vanilla it never sees them: `canPlaceBlockOnSide`
refuses the top and bottom face outright. Every face it can receive is handled.

This pack lifts that refusal:

    config/bugtorch/base.cfg    freeFloatingTrapDoors=true

which flips Forge's `BlockTrapDoor.disableValidation`. Now the method receives two faces it has no
branch for, the local starts at 0, falls through untouched, and hinge 0 means the support is south.
(Et Futurum has the same switch under `enableFloatingTrapDoors`; it is off here. Either mod flips
the same static field.)

The fix goes in `ItemBlock.onItemUse`, not in `BlockTrapDoor`, because that call site is the only
place that holds the player and the clicked face at the same moment - `onBlockPlaced` is never given
the player, and by the time `onBlockPlacedBy` gets one the face is gone, with metadata 0 meaning
both "placed on a wall to the south" and "fell through". Malisis' `TrapDoor` and Et Futurum's
`BaseTrapdoor` both extend `BlockTrapDoor` without overriding `onBlockPlaced`, and both register a
plain `ItemBlock`, so one patch covers vanilla and both mods.

**Wall placement is untouched.** The handler runs the real method and returns its answer unchanged
for faces 2 through 5.

The hinge goes in the direction the player faces, which makes a trapdoor on the ground behave like
one on the wall in front of him: clicking a block's north face puts the support south of the
trapdoor, and to click that face he was facing south. The door also lifts away from him rather than
into his face. Half follows vanilla's own `hitY` rule - clicking the top of a block puts the door in
the bottom half above it, clicking the bottom puts it in the top half below.

### Housekeeping

`build.sh` finds GTNHLib by glob instead of by version number, so updating it in the mods folder no
longer breaks the build.

## 0.9.80

**The exempt list is now everything OreSpawn gives 400 health or more.** That line is the pack
owner's, and it is the only one with a defensible edge — the earlier attempts, size and then
structure, were each a guess about what a boss is.

The numbers live in two places. Most are in `OreSpawn.cfg`, one `<name>_health` key per mob, read
into `MobStats`: TheKing 7000, TheQueen 6000, Mobzilla 4000, SpiderRobot 1500, Kraken 1000, Jeffery
550, CaterKiller 450. The rest are hardcoded in `mygetMaxHealth`: ThePrinceAdult 3000, ThePrinceTeen
1500, PurplePower 1000, Girlfriend 800, ThePrince 500, ThePrincess 400.

Two of those are not class names. **The mob called Mobzilla is the class `Godzilla`, and the one
called Jeffery is the class `GiantRobot`** — the same GiantRobot that was 7.87 ms of the 12.98 this
patch was written against. Exempting it gives up most of the original saving, which the A/B had
already put at −1.14 ms anyway.

Girlfriend at 800 is a companion rather than a boss and belongs here regardless: a follower that
stands still for six seconds at a time is broken in the same way and for the same reason.

## 0.9.79

**The exempt list is the three bosses the mod itself distinguishes, and nothing else.**

Every mob OreSpawn ships gets one `XSpawnBlock`. Exactly three get a second:

    TheKingSpawnBlock   + TheKingPartSpawnBlock
    TheQueenSpawnBlock  + TheQueenPartSpawnBlock
    GodzillaSpawnBlock  + GodzillaPartSpawnBlock

Those are the multi-part bosses, and two of them also get an altar of their own — `KingSpawner` and
`QueenSpawner`, separate from the ordinary spawn blocks. The parts are the heads, which
`MixinOreSpawnBossHead` had already named independently in an earlier session: `KingHead`,
`QueenHead`, `GodzillaHead`. Two routes, same three.

Basilisk and Ruby Bird came out. `BasiliskMaze` and `RubyBirdDungeon` are structures, and a dungeon
holding a mob does not make it a boss — both have the ordinary single spawn block like everything
else.

## 0.9.78

**The path throttle's exemption is a list of names, not a size rule.**

0.9.77 exempted any OreSpawn entity over six blocks. That is a guess wearing the clothes of a
measurement, and it behaved like one: it caught the Girlfriend, whose second form is eight blocks
tall, and missed Mothra at five.

There is nothing in OreSpawn to test against. No entity implements `IBossDisplayData`, nothing calls
`BossStatus`, and neither of the two health systems the mod uses contains The King at all — the
attribute path tops out at 100 and `mygetMaxHealth` is for its tameable companions.

What the mod does state, in its own structures, is which entities are summoned rather than found:
`KingSpawnerBlock` places The King, `QueenSpawnerBlock` the Queen, `BasiliskMaze` the Basilisk,
`RubyBirdDungeon` the Ruby Bird. Those, plus the three boss heads, are the default. Anything past
that is a judgement about a particular pack and belongs to whoever plays it, so it is a config line.

Class names, not in-game names — the mob called Mobzilla is the class `Godzilla`.

## 0.9.77

**The path throttle is back on, with the big ones exempt by size.** Switching the whole patch off was
the blunt answer: it also gave up the saving on every ordinary OreSpawn mob, which is most of them
and the reason the patch exists.

The bosses are the only ones it breaks, and for a specific reason. They find the player from a
hundred blocks away and A* does not reach that far, so every attempt "stops short", the failure
penalty climbs to its cap, and the delay reaches about 114 ticks — six seconds standing still between
attempts to move. That is not a slower boss, it is a broken one. Ordinary mobs chase from close up,
their paths do reach, the penalty stays at zero, and they keep the whole benefit.

Nothing in OreSpawn implements `IBossDisplayData`, so there is no flag to read. The sizes separate
them on their own: Godzilla 25, King and Queen 24, GiantRobot 9.75 — then a gap — Hammerhead 5,
Alosaurus 3.6, Crab 2.5. `orespawnPathThrottleExempt` puts the line at 6 and can be moved.

The size is read fresh on every call rather than remembered alongside the scope: The King ships two
`setSize` calls, 22×24 and 5.5×6, so it changes shape while alive and a verdict taken once would be
wrong for the rest of its life.

## 0.9.76

**The Superheroes guard remembers its verdict in a field instead of a hash map, and the OreSpawn
path throttle is off by default.**

The guard runs at the head of every `LivingUpdateEvent` invocation — every handler, from every mod,
for every entity, every tick — and asked a `ConcurrentHashMap` each time whether *this* handler
belongs to Superheroes. That is tens of thousands of hashed lookups a tick to answer a question about
the receiver itself. Measured with 150 zombies on 23/08/26, the guard came out at **−0.89 ms**: it
was costing more than the handlers it cancels. A handler's owner never changes, so the answer is
permanent and the receiver is a field away. Same verdict, same classification, no hashing.

**`orespawnPathThrottle` now ships off.** It gave OreSpawn entities vanilla's path-recompute cooldown
and failure backoff, and against a boss it does the wrong thing: a boss tracking a player a hundred
blocks away never reaches the target, so the failure penalty climbs to its cap and the delay becomes
about 114 ticks — roughly six seconds standing still between attempts to move. The OreSpawn bosses
are the largest mobs in this pack and they are meant to find the player from far away.

Its own A/B settles the rest: with 150 Emperor Scorpions it measured **−1.14 ms**, so the patch was
not paying for the behaviour it changed. The 12.98 ms it was written against came from a profile of
hundreds of bosses fighting at once — which is exactly the population it must not throttle.

## 0.9.75

**Enchanting Plus stops dropping the connection on the other branch too, and its error messages now
arrive.** `decodeInto` picks a branch by side and then, in *both* branches, casts the net handler to
`NetHandlerPlayServer`. The first version of this patch neutralised only the first, on the reasonable
assumption that a client takes the client branch.

The crash report says line 42, and the class's own LineNumberTable puts line 42 at bytecode 110 —
inside the server branch. So a packet arriving at the client took the server half. Why is still
unknown: FML decides the side purely on the thread name and nothing in the log admits to changing
that. What is certain is that the assumption was wrong, so the patch stops assuming.

Three redirects, none tied to a branch. The side is taken from the thread name, which is FML's own
rule applied again here. The handler is passed on only when it really is a `NetHandlerPlayServer`,
and null otherwise, so the cast survives either way. The player is read only from a handler that
exists — safe, because `executeClient` ignores its argument in all four of the mod's packets;
`ErrorPacket` reaches for the Minecraft instance itself and writes into the open table GUI.

That last part is the fix beyond the crash: the old patch stopped the disconnect but left the packet
running the wrong half, so the reason a repair failed never reached the screen. On 23/08/26 the
server decided "Not enough bookcases. Required 25" and the reply took the connection down instead of
saying so.

## 0.9.74

**Every row records how many entities were actually alive in the world, not only how many were
asked for.** Some subjects arrive with company: an OreSpawn Big Worm spawns twenty Small and twenty
Medium worms on its first tick, so a run of 150 of them is 6150 entities. That difference is the
entire explanation for a client dropping to one frame a second and appearing never to finish
despawning — the server had nothing left over, and the client had six thousand destroy packets to
work through at one frame a second.

Without the column the run reports 150 and the number reads as the cost of one worm, rather than the
cost of one worm and its forty relatives — which, for deciding what to do about it, is the number
that matters. A subject that ends with more than half again the entities it asked for now says so in
the chat as well.

## 0.9.73

**The Radioactive Spider is the seventh Superheroes villain that crashes on anything not alive, and
the likeliest of them to do it.** Its `instanceof EntityLivingBase` guards only the first of four
blocks; the three after it are gated on dice rather than on a swing:

    if (rand(20) + 1 >= 15 && isSuitableTarget((EntityLivingBase) collided, true)) { ...webs... }
    if (rand(10) + 1 >= 6  && isSuitableTarget((EntityLivingBase) collided, true)) { ...poison... }
    if (rand(12) + 1 >= 5  && isSuitableTarget((EntityLivingBase) collided, true)) { ...wither... }

Six casts down there, and a boat in contact is roughly a one-in-three chance on the first roll alone,
every tick — not a narrow window during an attack animation.

Six casts is six injection points with nothing safe to return, since the value goes to a method that
wants a living thing. The dice are three `Math.random` calls in one method and one `@Redirect` covers
all three: zero makes every roll its lowest value, every comparison fails, and the blocks are skipped
before a cast is reached. Against a living target every roll is the real one.

**Found by a scanner rather than by a crash.** The morning's version of it returned twenty-nine false
positives, because it asked "is there a cast" instead of "is the cast inside the if". Rewritten to
test dominance — an `instanceof` whose jump lands after the cast — it named the six already patched
and this one, and nothing else. The same pass over OreSpawn, Twilight Forest, Erebus, Hardcore Ender
Expansion, Tropicraft, Blood Magic and Advent of Ascension came back empty: this defect belongs to
one mod.

## 0.9.72

**The worm cache gets one slot per thing the worm looks for, and covers both methods that look.**

Two defects, and each was hiding the other.

The cache had a single slot. Where a worm makes two searches in one method they do not ask the same
question — the first asks for the next size down, and only if that comes back empty does the second
ask for a player. One slot hands the second call the first call's answer, which is that empty, every
time. A worm has therefore never seen a player through `onLivingUpdate` since this patch shipped. It
did not crash, because a `checkcast` accepts null, and it did not show, because the worms went on
finding players perfectly well through `updateAITasks` — which was the half of the problem the patch
never covered.

`WormLarge` calls `findNearestEntityWithinAABB` four times a tick, two in each method, and only the
two in `onLivingUpdate` were redirected. With the patch on, it measured 2.07 ms per worm — the most
expensive single entity out of 806 timed on 22/08/26. Both methods are redirected now.

**The build's injector audit reads the list form of `method=`.** It only understood a single string,
so an injector written as `method = {"a", "b"}` left the loop unchecked — quietly, which is the one
thing that tool exists not to do. Verified by pointing this very patch at a method that does not
exist and watching it fail for all three worms.

## 0.9.71

**A quoted entity name works.** `/spt bench "Leaf Monster" 150` answered that no such entity exists,
because 1.7.10 hands the command through untouched and the quotes arrived as part of the name. They
are stripped now. Quoting a name with a space in it is what everything else on a command line
teaches, so the command should accept it rather than the person should remember not to.

## 0.9.70

**A subject that crashed the last run is written off before the queue is built, not after.** The csv
is what decides who stays out, and the write-off was happening at start-up — after the filtering had
already read the file. So the offender went into the queue one more time and took the game down again
the same day. It only escaped notice this once because the crash it would have caused had just been
patched.

## 0.9.69

**An OreSpawn bobber with no angler is removed instead of crashing the tick.** `UltimateFishHook`
extends vanilla's `EntityFishHook` and inherits its angler field, which vanilla never writes to NBT
— it does not have to, since in ordinary play the bobber is built by the constructor that takes the
player and removed when the rod leaves their hand.

What that did not account for is the bobber outliving the save. The mod registers the entity, so the
no-argument constructor exists and the game uses it to rebuild the bobber out of a chunk file:
everything comes back except the angler, and the first tick reads the held item off null. Quitting
with a line in the water is the whole recipe.

The bobber is removed and the tick ends there, which is what the next lines of the same method
already do for a bobber whose angler has put the rod away — reached one test earlier. Vanilla's own
bobber has the identical hole and is deliberately not touched: no mixin here targets a vanilla class.

## 0.9.68

**What survives the clean is counted and written into every row.** An entity that setDead does not
remove — one that rebuilds itself, a part of a multipart, a child something respawns — sits inside
the next measurement without appearing anywhere, and a whole block of neighbouring subjects comes out
ten times more expensive with nothing in the file to say why. It is a column now.

**The empty world is re-measured after an expensive subject, whatever it costs in time.** Debris is
left by the heavy ones, and inheriting a clean baseline while measuring a dirty world puts the whole
of the mess on the next subject's bill. Over 20 ms, or any leftovers at all, forces a fresh one.

## 0.9.67

**The Mark VII Pod waits for its owner instead of taking the world down.** Six instructions into its
`onLivingUpdate` it does `this.posY = this.getOwner().posY` with no test, and `getOwner` on a tamed
entity is `worldObj.getPlayerEntityByName(getOwnerName())` — null the moment that player is not in
this world. Logged out, through a nether portal, or dead and not yet respawned is enough. The same
method does test further down, where it casts the owner to a player, so the omission is at the top
rather than everywhere; the thirty-odd Mark armours all reach for the owner behind an `ifnull`.

It surfaced in a bench sweep, where the pod was spawned with no owner at all, but nothing about it
needs a bench.

The two bad reads cannot be redirected around: a redirect on `getOwner` applies to every call in the
method, one of the others is cast to `EntityPlayer`, so anything non-null breaks that cast and null
is the crash we started with. Cancelling the update is what is left, and it stands on its own — with
no owner there is nothing for the pod to follow, and the method it skips is entirely about following.

## 0.9.66

**The sample size survives closing the game.** It was a static field and nothing else, which is fine
until the game restarts — and a long sweep is exactly the thing that gets interrupted. A sweep of 261
was set to 900, the game crashed on an unspawnable entity, and the run after it went quietly back to
the factory 25 and measured a tenth of the list. Nothing was wrong with the output; there was just
far less of it than anybody had asked for, and only counting the rows showed it.

It is written to `config/sondplaytweaks-bench.sample` now, and a sweep that is about to be truncated
says so in four lines with the exact command to lift it, instead of one line among the others.

## 0.9.65

**A subject that crashes the game is written off and stepped over on the next run.** Some entity
types cannot be created from their name alone — vanilla's own `FallingSand` built with no NBT keeps a
null block and throws on its first tick, inside `World.updateEntities`, where nothing in this code
could catch it. `/summon FallingSand` does the same in an unmodded 1.7.10.

Guessing which of eleven hundred registered names behave that way is not something a list can be
trusted to do; most of them belong to mods nobody here has read. So the run records the subject it is
about to touch, and if that record is still there when the next run starts, that subject took the
game down: it goes into the csv as skipped, and the resume passes over it like any finished row. One
crash costs one restart and never costs the same subject twice.

`EntityFallingBlock` and `EntityHanging` are also filtered up front, the same way projectiles are —
both shapes are born without the field their own tick reads, and both have modded subclasses.

## 0.9.64

**Six Superheroes Unlimited villains stop taking the world down when something that is not alive
walks into them.** `collideWithEntity` receives an `Entity` — any entity, that is the vanilla
signature — and Catwoman, the Joker, Loki, Professor Zoom and the Scarecrow cast it to
`EntityLivingBase` without asking. Frozo casts it to `EntityPlayer`, so for her another mob is
enough. The first half of the same method does ask, with `instanceof`, so this is one missing test
rather than a misunderstanding.

It only fires while the mob is mid-swing, which is why it can sit there for years: something
inanimate has to touch her at that exact moment. On 22/08/26 that was an Et Futurum boat, and the
server went down inside the entity tick. A minecart, an arrow, an item frame or a falling block does
it just as well.

Cancelling the method for everything that is not alive would also cancel the two things after it
that work today — the swing packet, and the super call that hands the collision to vanilla and
physically pushes the other entity. So the branch is not removed; the question it asks is answered.
Frozo reads the switch twice and only the second read guards the bad cast, so hers is taken by
ordinal and the branch that damages whatever touched her is left exactly as it is.

**A bench run holds `doMobSpawning` off and puts it back.** Anything that wandered in during the six
seconds of a subject was counted as part of that subject — the world is emptied before the baseline,
so whatever arrived after it was pure addition. It is also how the crash above got into a sweep: a
villain spawned into the middle of a run, walked into one of the boats being measured, and took the
remaining subjects down with it.

## 0.9.63

**A measurement window is the median of its ticks, not the mean.** The server saves the world every
900 ticks, a window is 40 or 60, and one save tick of a hundred milliseconds diluted across forty
lifts the mean by two and a half. Six baselines of the same empty flat world came out between 1.27
and 5.47 ms because of it, which put a couple of milliseconds of ghost into whatever was being
measured at the time and produced six negative results. A median ignores the spike instead of
spreading it. The empty world is also re-measured every ten subjects rather than every twenty.

**`/spt bench sample 900` set the sample to 25.** The parser takes a trailing number as the count,
and it consumed the argument before `sample` could read it. Three full sweeps silently ran their
first twenty-five subjects — seventy-five rows out of one thousand and ninety-seven — and nothing in
the output said so. Subcommands that take no count are dispatched before the count is looked for now.

## 0.9.62

Six changes to `/spt bench`, all of them for the same reason: a full sweep of Advent of Ascension is
seven hundred subjects and over an hour of standing still, and the first version of this would have
wasted that hour.

**Results are written to `config/sondplaytweaks-bench.csv` as they complete.** The chat buffer holds
about a hundred lines and a long sweep produces several hundred, so most of the run would have
scrolled away before it could be read. Chat now gets progress and the twenty most expensive; the file
gets everything.

**A sweep skips subjects already in that file,** so an hour can be done in pieces. A crash at minute
fifty used to mean starting over, which is the same as never finishing. `/spt bench fresh` archives
the file and starts clean. A/B rows do not count as measured — otherwise a switch tested earlier
would silently vanish from the sweep later, leaving a hole nothing reports.

**The world is emptied before every baseline.** Several of these mobs summon; the minions were still
standing when the next subject was measured, and their cost landed on that subject. Across hundreds
of subjects that accumulates in one direction and reads as "the later entries are more expensive" —
a conclusion about the running order rather than the mods.

**Projectiles are dropped from the queue.** Six of the first twenty-five sampled were arrows and
thrown things, which die on contact: they timed the impact rather than the entity, and one came out
negative. Anything implementing `IProjectile` or extending `EntityThrowable` or `EntityFireball` is
not queued.

**The sample is shuffled rather than taken at a constant stride.** A stride over an alphabetical list
is systematic, not random, and mod authors name things in families — which is exactly how those six
projectiles arrived together. The seed is fixed so two runs of the same filter compare.

**`ab` alternates.** Two identical runs measured 9.01 and 10.76 ms, so the floor here is around
1.8 ms — which is why the same switch came out at −0.72 and +0.28 on consecutive tries. The switch is
now flipped between every window, on/off/on/off/on/off, and the two sides averaged: alternating stops
anything that drifts during the run from landing entirely on one side and being read as the patch
working. `one` takes three windows and reports the median with the spread beside it, and a difference
smaller than its own spread is now printed as inconclusive rather than as a result. `sweep` still
takes one window per subject, because triage is separating 2 ms from 91 ms and a second window would
double an already long run to buy precision nobody will use.

**The empty world is measured once every twenty subjects instead of once per subject.** The world is
cleared before each one, so it is the same empty world every time; timing it seven hundred times cost
twenty-five of the seventy-six minutes. Every csv row records whether its baseline was measured or
inherited.

**`sweep noprefix`** takes every entity registered without a modid in front of its name — vanilla plus
OreSpawn plus anything else that skipped the prefix. Vanilla in the same run is the only scale these
numbers have: a modded mob at 5 ms means nothing until a zombie measured the same way sits beside it,
and a substring filter cannot express "has no dot".

A subject where nothing spawned is recorded and skipped instead of being measured for six seconds.

## 0.9.58

`/spt bench mods` groups every registered entity by the prefix its mod gives it and says how long a
sweep of each would take. A sweep is fifteen seconds per entity and some mods register two hundred
of them; that is an hour of standing still, and it should be a decision rather than an accident.

`sweep` also takes several filters at once now, comma separated, so a whole night of measuring is
one command instead of one per mod.

## 0.9.57

**`/spt bench`.** A spark profile of a live world tells you what was expensive where you happened to
be standing — the profile this pack was tuned from was taken at sea, named four OreSpawn water mobs,
and said nothing about Twilight Forest, Erebus or Superheroes Unlimited because none of them were in
the water. Reading that as "only OreSpawn is expensive" is reading the location, not the mods.

This puts N copies of one thing into an empty world and reports what it costs, from the server's own
`tickTimeArray` so the number can be checked against `/spark tps`. Four modes: a single entity, a
block placed in a grid, `sweep` over a whole batch with a ranked table at the end, and `ab`, which
flips one of this mod's config switches between two measurements — proving a patch pays for itself
rather than assuming it.

Population is reported rather than assumed: mods refuse spawns, mobs suffocate and hostiles kill
each other, so every run prints asked / spawned / still alive, and a run that lost a fifth of them is
marked unreliable. Creative only, and everything spawned or placed is undone, including on abort.

## 0.9.56

`Material.gourd` and `Material.cactus` are out of the foliage bucket in `/spt plants`. They are
solid blocks: including them swept up sixteen Chisel jack-o-lanterns and every pumpkin variant, and
a swaying pumpkin reads as a bug rather than as weather. A few blocks still declare `Material.plants`
while being structural — OreSpawn's dungeon and boss spawners do — so the output stays a list to
read rather than a list to paste blind.

The injection-point audit went from **1m47s to 9s**. The cost was never the class index; it was
calling `javap` once per target class, and every call starts a JVM. Everything is extracted first
and disassembled in one call, and the index is cached beside it keyed on the name, size and mtime of
every jar. A check that costs two minutes of build time is a check somebody eventually comments out.

Also verified that it fails when it should: pointing a mixin at a method that does not exist, and at
a constant that is not in the target, are both reported.

## 0.9.55

`/spt plants` replaces `/spt leaves` and covers everything a shaderpack needs, in the four buckets
it uses: low foliage, leaves, vines, and the upper half of double plants. `leaves` still works as an
alias.

Sorted by the material a block declares rather than by what it inherits from. Superclass alone
misses things it should not: Et Futurum's cave vine, the block that carries glow berries, extends
`Block` directly rather than `BlockVine`, and so does its glow lichen — both declare `Material.vine`
and are caught that way. `BlockDoublePlant` is tested before `BlockBush` because it extends it, and
a tall flower filed as low foliage bends from the wrong end.

## 0.9.53

**`cherryBiomeTypesAdd` was read but never written, so the config erased it on every load.** Cfg
rewrites the whole file when it loads; a key with a reader and no writer therefore disappears the
first time the game starts and falls back to the compiled default from then on — silently, looking
exactly like a setting nobody changed. The owner's choice of biome types was wiped that way.

This is the second time. Up to 0.9.12 the save routine wrote nine of seventeen keys and eight
settings evaporated on every boot; the header of the generated config still explains it. So the
check is now part of the build and it aborts: `tools/audit-config-roundtrip.py` compares every key
read against every key written, and a reader without a writer is always a defect, never a false
positive.

## 0.9.52

**Corrects the condition 0.9.51 hashed on.** It reused NEI's own `ItemStack.isItemStackDamageable`,
which looks exact and reads NBT — it returns false when the stack carries an `Unbreakable` tag. And
NEI's equality accepts a stack with no NBT as matching one that has some, because `NBTHelper.matchTag`
returns true the moment its first argument is null. So a bare tool and the same tool tagged
`Unbreakable` are equal to NEI while landing on opposite sides of that test: two equal keys hashing
apart, which is the one failure that corrupts a map.

The branch is `Item.getMaxDamage()` now — a property of the `Item` rather than of the stack. Two
equal keys share an `Item` by definition, so they always take the same branch.

## 0.9.51

**The NEI leak has a proper fix now, not just an off switch.** `ItemStackKey.hashCode` returns the
`Item`'s hash and nothing else, while its `equals` compares item, damage and NBT — so every subtype
of one `Item` lands in one `HashMap` bucket, which cannot be treeified because the key is not
`Comparable`. Measured in this pack: 135,386 stacks over 11,004 Items and **2,374,354,723**
comparisons, with ForgeMicroblock's single `microblock` Item carrying 62,904 stacks and 83% of the
cost on its own.

None of it is recipe work: `getRepairRecipe` returns `null` on its first line for anything not
damageable, and a microblock is not. Hashing the damage as well — on exactly the condition `equals`
uses, so tools are unaffected — spreads the buckets and keeps the repair tab alive.

`/spt nei` now also reports how many stacks are damageable, which is what decides whether the
cache can be left on.

## 0.9.50

**The Superheroes listeners leave the dispatch array, not just their bodies.** The per-listener
guard already stopped those ~250 handlers doing anything for an entity they cannot affect, and the
counters said what that still cost: over 35 million cancelled dispatches in a normal minute. Only
listeners the guard already cancels are removed, so nothing that was running stops running; players
keep the whole array, since their case depends on held and worn items.

The cache behind it is two volatile fields and a generation counter rather than a map from array to
array that is never cleared — that shape is the leak that had to be removed from an earlier tweak
mod. The guard's own maps became `ConcurrentHashMap` in the same pass: `LivingUpdateEvent` is posted
from the server thread and the client thread, and they were plain `HashMap`s.

**The OreSpawn beaver fells every log.** Its `isWood` compares against `Blocks.log` and stops, which
is four subtypes of one block — acacia and dark oak are invisible to it in vanilla, and no modded
tree exists as far as it is concerned. It reads `logWood` from the ore dictionary now, and only ever
adds to what the mod already accepted.

**`/spt nei`** names the mod making NEI's repair cache expensive. Its `ItemStackKey` hashes on the
`Item` alone while its `equals` compares item, damage and NBT, so every subtype of one `Item` lands
in one `HashMap` bucket — and the bucket cannot be treeified, because `ItemStackKey` is not
`Comparable`. N stacks of one `Item` cost N(N-1)/2 NBT comparisons before a single repair recipe is
considered. That is why the same NEI is fine in one pack and unplayable in another.

## 0.9.48

**The NEI anvil repair cache moves out of a patched jar and into a mixin.** It walks NEI's item
list against itself, deep-copying NBT for every pair — about 23 million `ItemStack`s, allocated on
a client-side thread, taking memory to 99% within two minutes of loading an empty world. It had
been fixed by editing the jar directly since June, and a patched jar loses to the next update: it
was silently overwritten three separate times, each putting the freeze back into production for
about a day. A mixin cannot be overwritten by updating the mod it patches.

Note for anyone reading NEI's source: since 2.8.100 `buildCache` looks like a single loop over a
`HashMap`, as though the quadratic version were already gone. It is not — the nested loops are
inside `getRepairRecipe`, which the `computeIfAbsent` lambda calls, and every `Repair*` class in
2.8.100, 2.8.117 and 2.8.119 is byte for byte identical.

Costs the repair tab in the NEI panel and nothing else. Anvils work normally in game.

## 0.9.47

Everything between 0.5.3 and here, released at once. Those versions were built and played in the
pack this mod exists for but never committed, so there is no per-version history to publish and
inventing one would be a lie.

**Crashes fixed**

- Shulker bullet with `enableShulker` off — Et Futurum only registers its levitation potion with
  that switch on, and the bullet read it with no guard. The first fix wrote a `-1` sentinel and
  looked for it later, which does not survive EndlessIDs; it reads the potion table directly now.
- Lucky Block drop naming an unregistered block, which handed `null` to a falling-block entity.
- ExtrabiomesXL water plants on metadata above 15.
- Wakanda citizen with a villager profession outside its skin array.
- Enchanting Plus dropping the connection on any server reply, from casting the client net handler
  to the server one.

**Data loss fixed**

- **Morphs and hats were deleted on every save.** AoA rebuilt the shared
  `ForgeData/PlayerPersisted` tag from its own keys and wrote it back over everything else in it.
- Up to 0.9.12 this mod's own config wrote nine of seventeen keys, so eight settings survived one
  session and were dropped on the next boot.

**Broken behaviour fixed**

- **100 of the Lucky Block's 176 drops were loading broken on Java 17.** It reads its drop file
  through a JDK JavaScript engine, and Java 15 removed Nashorn.
- OreSpawn trees arrived cut in half, from Hodgepodge sending the chunk before OreSpawn's raw
  writes were in it.
- The OreSpawn beaver dropped oak for every tree it felled.
- Azalea would not go into a flower pot, and forced in it drew as nothing.
- Et Futurum lanterns refused Extra Utilities walls, which are microblocks rather than blocks.
- The Wakanda map worked in exactly one vanilla jungle.
- Familiars lost their owner across a respawn.

**Performance**

- OreSpawn boss heads and worms stopped scanning every tick.
- AoA: 36 mobs walking chunks for nearby players, five creepers running a 41x21x41 scan after the
  spawn was already rejected, 102 projectiles pushing particles from the server thread, 45 boss-bar
  texture paths per frame, and a config object allocated per HUD frame.
- BuildCraft oil, Tropicraft flowers and LootGames dungeons no longer cascade into neighbour
  chunks; Biomes O' Plenty and MineFactory Reloaded got their `+8` populate offset back.

**Now configurable, having been hardcoded**

- OreSpawn King altar (1 in 2000) and giant ore tree (1 in 50).
- Et Futurum cave vine attempts per chunk (20), and which biome types grow cherry trees.

**Diagnostics** — `/spt cherry`, `/spt leaves`, and probes for experience at death,
`PlayerPersisted` at login and logout, and dimension change timing.

**Build** — classpath roots are environment variables with working defaults. The published script
named an instance that had already been deleted, so the repository could not be built by anyone,
its author included.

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
