package com.sondplay.tweaks;

import java.io.File;

/**
 * Per-patch switches and logging settings, read from config/sondplaytweaks.cfg.
 *
 * WHY EACH PATCH HAS A SWITCH. Turning one patch off and seeing whether a symptom moves is the
 * only reliable way to attribute a change to a patch in a pack this size. Without that, every
 * report is a guess about which of several mods did it.
 *
 * TIMING. Mixins are applied during the LaunchWrapper phase, long before this file is read at
 * preInit, but the code they inject does not *run* until the game is playing. So the defaults
 * here are what a mixin sees only in the impossible case of being invoked before preInit, and the
 * real values are in place by the time anything ticks.
 *
 * A patch switched off still has its mixin applied; the injected code returns immediately. That
 * costs a static boolean read, which is the price of being able to bisect a problem without
 * rebuilding the jar.
 *
 * Loading is done by hand rather than through Forge's Configuration class so that this stays
 * loadable from an early mixin without dragging Forge in behind it.
 */
public final class Cfg {

    private Cfg() {}

    public static boolean orespawnLeaves = true;
    public static boolean superheroesGuard = true;
    /**
     * Vanilla's path-recompute cooldown and failure backoff, for OreSpawn entities.
     *
     * The bosses are exempt by name -- see orespawnPathThrottleExempt. Against a boss tracking a
     * player a hundred blocks away the path never reaches, the failure penalty climbs to its cap,
     * and the delay becomes about 114 ticks -- six seconds standing still between attempts to move.
     * The OreSpawn bosses are the largest mobs in this pack and are meant to find you from far away.
     * Its own A/B measured -1.14 ms with 150 Emperor Scorpions, so it was not paying for that.
     */
    public static boolean orespawnPathThrottle = true;

    /**
     * OreSpawn classes the throttle above leaves alone, by simple class name.
     *
     * The bosses find the player from a hundred blocks away and A* does not reach that far, so every
     * attempt stops short, the failure penalty climbs to its cap, and the delay reaches about 114
     * ticks. Six seconds standing still is not a slower boss, it is a broken one.
     *
     * WHY A LIST AND NOT A RULE. There is nothing in OreSpawn to test. No entity implements
     * IBossDisplayData, nothing calls BossStatus, and the two health systems the mod uses do not
     * contain The King at all. An earlier version of this exempted anything over six blocks, which
     * is a guess wearing the clothes of a measurement: it caught the Girlfriend and missed Mothra.
     *
     * So the list is explicit, and the default is everything the mod gives 400 health or more --
     * the line the pack's owner drew, and the only one with a defensible edge.
     *
     * The numbers live in two places. Most come from OreSpawn.cfg, one <name>_health key per mob,
     * read into MobStats: TheKing 7000, TheQueen 6000, Mobzilla 4000, SpiderRobot 1500, Kraken 1000,
     * Jeffery 550, CaterKiller 450. The rest are hardcoded in mygetMaxHealth: ThePrinceAdult 3000,
     * ThePrinceTeen 1500, PurplePower 1000, Girlfriend 800, ThePrince 500, ThePrincess 400.
     *
     * Two of those names are not the class. The mob called Mobzilla is the class Godzilla, and the
     * one called Jeffery is the class GiantRobot. The three heads are here because the King, Queen
     * and Godzilla are the mod's only multi-part entities -- they alone get a second spawn block,
     * TheKingPartSpawnBlock and its two siblings, and MixinOreSpawnBossHead named the same three
     * independently.
     *
     * Girlfriend at 800 is a companion rather than a boss, and belongs here anyway: a follower that
     * stands still for six seconds at a time is broken in the same way and for the same reason.
     */
    public static String orespawnPathThrottleExempt =
            "TheKing,TheQueen,Godzilla,KingHead,QueenHead,GodzillaHead,SpiderRobot,Kraken,GiantRobot,CaterKiller,ThePrince,ThePrinceTeen,ThePrinceAdult,ThePrincess,PurplePower,Girlfriend";

    /**
     * Fixes for generators that read or write outside the chunk being populated, which forces the
     * neighbour to generate mid-population (cascading worldgen). One switch because they are the
     * same class of bug in different mods.
     */
    public static boolean worldgenCascadeFixes = true;

    /**
     * Re-points a Familiar at its owner after a respawn. The mod caches the EntityPlayer and only
     * refreshes it when the field is null, so dying silently kills every familiar ability while the
     * model keeps following you.
     */
    public static boolean familiarsRelinkOnRespawn = true;

    /** Measurement only — counts ExtrabiomesXL leaf decay without changing it. */
    public static boolean extrabiomesLeafProbe = false;

    /**
     * Lets the Wakanda map open its portal in every jungle, not only the one vanilla biome the mod
     * compares against by identity.
     */
    public static boolean wakandaBiomeFix = true;

    /** Measurement only — times each dimension change and counts the chunks it demanded. */
    public static boolean dimensionProbe = true;

    /**
     * Clamps Wakanda citizens back into the five professions Superheroes Unlimited ships a skin
     * for. Eight mods in this pack register villager professions, so most citizens were rendering
     * as some other mod's villager.
     */
    public static boolean wakandaCitizenSkin = true;

    /** Caches the parent lookup the OreSpawn boss heads do every tick over a 64-block cube. */
    public static boolean orespawnBossHeadCache = true;

    /** Gives the OreSpawn worms a target cache, and skips their search entirely on the client. */
    public static boolean orespawnWormThrottle = true;

    /**
     * Removes an OreSpawn bobber whose angler is gone, instead of letting it read the held item off
     * null. Vanilla never writes the angler to NBT, so any bobber rebuilt from a chunk file has
     * none -- quitting with a line in the water is the whole recipe. See
     * MixinOreSpawnFishHookAngler.
     */
    public static boolean orespawnFishHookAnglerGuard = true;

    /**
     * Clamps the metadata ExtrabiomesXL's water plants read, so a modded neighbour with extended
     * metadata cannot index their 16-slot array out of bounds. Fixes a hard crash during worldgen.
     */
    public static boolean extrabiomesMetaGuard = true;

    /**
     * Chunks per King altar in OreSpawn. The mod hardcodes 2000 and offers no setting of its own;
     * this is the only way to change it. Higher is rarer. 0 keeps whatever the mod ships.
     */
    public static int orespawnAltarRarity = 5000;

    /**
     * Chunks per OreSpawn ore tree (the emerald/diamond/gold/obsidian/ruby/amethyst one). The mod
     * hardcodes 50, which puts two of them within sight of each other. Higher is rarer.
     * 0 keeps whatever the mod ships. Plain big trees are a different generator and unaffected.
     */
    public static int orespawnOreTreeRarity = 250;

    /**
     * Answers "which players are near me" from the player list instead of a chunk walk, for the 36
     * Advent of Ascension mobs that ask every tick with no guard at all. Same members, same test,
     * same result — see MixinAoAPlayerScan for why order cannot matter here.
     */
    public static boolean aoaPlayerScan = true;

    /**
     * Lets five Creeponia creepers skip their 41x21x41 crowd scan when a later test in the same
     * method has already rejected the spawn. Returns an empty list rather than a verdict, so the
     * original code still decides. Nothing outside Creeponia is affected.
     */
    public static boolean aoaSpawnCheckOrder = true;

    /**
     * Stops 102 Advent of Ascension projectiles from pushing trail particles into the client's
     * renderer from the server thread. Removes a data race and an O(n) arraycopy; the five the mod
     * already guards itself are untouched.
     */
    public static boolean aoaProjectileParticles = true;

    /**
     * Interns the 45 texture paths the AoA boss bar rebuilds on every frame of a boss fight. Changes
     * no pixel and no frame — only stops the allocation.
     */
    public static boolean aoaBossBarCache = true;

    /**
     * Opens the quest book on the first chapter when no chapter is selected.
     *
     * BetterQuesting already does this, but only for a player who has not completed any quest. Our
     * starting quest completes itself on world entry, so that test always fails and the book opens
     * on a blank page. See MixinBetterQuestingFirstChapter.
     */
    public static boolean bqOpenFirstChapter = true;

    /**
     * Stops 17 AoA HUD renderers from allocating a ConfigurationHelper they never read.
     * The object is stored in a local and no instruction ever loads it back.
     */
    public static boolean aoaHudGarbage = true;

    /**
     * Shares one ScaledResolution across the 23 AoA HUD renderers instead of one each per
     * frame. Keyed on display size and gui scale, so a resize or an options change rebuilds it.
     */
    public static boolean aoaHudScaledCache = true;

    /**
     * Stops AoA from replacing the shared PlayerPersisted tag with a copy holding only its own keys,
     * which deleted Morph's morph list and every Hats unlock on each save. See
     * MixinAoAPersistedData.
     */
    public static boolean aoaPersistedDataMerge = true;

    /**
     * Evaluates the Lucky Block's expressions ourselves when the JRE has no JavaScript engine,
     * which is every Java 15 and later. Without it the mod rejects its own config — a literal 200
     * included — and most drops load broken. See MixinLuckyScriptEngine.
     */
    public static boolean luckyExpressions = true;

    /**
     * Turns a Lucky Block drop that names an unregistered block into no drop, instead of a null
     * block that crashes the world on the next tick. See MixinLuckyFallingBlockName.
     */
    public static boolean luckyBlockNameGuard = true;

    /**
     * Diagnostic. Prints a player's experience at death, at the clone and after the respawn, so a
     * report of XP going missing can be settled with numbers. Off by default: one line per death is
     * noise for anyone not chasing it. See XpProbe.
     */
    public static boolean xpDeathProbe = false;

    /**
     * Diagnostic. Prints how much is in ForgeData/PlayerPersisted at login and at logout, so a
     * wipe across a world reload can be pinned to the save or to the load. Off by default.
     * See PersistedProbe.
     */
    public static boolean persistedProbe = false;

    /**
     * Stops Enchanting Plus from killing the connection when the server answers the client. Its
     * packet decoder casts the client net handler to the server one, so any message it tries to
     * show disconnects you instead. See MixinEnchantingPlusClientPacket.
     */
    public static boolean eplusClientPacketFix = true;

    /**
     * Stops an Et Futurum shulker bullet from crashing the world when its levitation potion was
     * never registered - which is what happens whenever enableShulker is off. The damage still
     * lands; only the effect is skipped. See MixinEtFuturumShulkerBullet.
     */
    public static boolean etfuturumShulkerBulletGuard = true;

    /**
     * Six Superheroes Unlimited villains cast whatever collided with them, without asking what it
     * is. Catwoman, the Joker, Loki, Professor Zoom and the Scarecrow reach for EntityLivingBase;
     * Frozo reaches for EntityPlayer, so for her even another mob is enough. It only fires while the
     * mob is mid-swing, which is why it can sit there for years: something inanimate has to touch her
     * at that exact moment. On 22/08/26 it was an Et Futurum boat and the server went down inside the
     * entity tick. A minecart, an arrow, an item frame or a falling block does the same.
     *
     * With this on, a swing that lands on something which cannot take mob damage simply does not try
     * to damage it. The push, the animation and every branch against a real target are untouched.
     */
    public static boolean superheroesCollideCastGuard = true;

    /**
     * Holds a Mark VII Pod still while its owner is not in this world, instead of letting it read
     * posY off a null owner and take the tick down. Logging out, walking through a nether portal or
     * dying is enough. See MixinShsMark7PodOwner.
     */
    public static boolean superheroesOwnerlessGuard = true;

    /**
     * Lets an Et Futurum lantern stand on an Extra Utilities wall. Those walls are ForgeMultipart
     * microblocks, not blocks, so none of the lantern tests recognise them. See
     * MixinLanternOnMultipartWall.
     */
    public static boolean lanternOnModdedWalls = true;

    /**
     * Makes the OreSpawn beaver drop the wood it actually felled. It builds the drop with a
     * hardcoded metadata of 0, so every tree came out as oak. See MixinBeaverWoodType.
     */
    public static boolean beaverRealWoodType = true;

    /**
     * Lets Et Futurum azalea go into a flower pot, and be seen once it is in one. The mod never
     * marked it pottable, so the pot refuses it; and even forced in, the pot draws nothing,
     * because azalea has a custom render type vanilla's pot has never heard of.
     *
     * Both halves come from implementing GTNHLib's IFlowerPottable on the block, which is the
     * sanctioned way in and is why this needs GTNHLib as well as Et Futurum. See
     * MixinAzaleaPottable.
     */
    public static boolean flowerPotAzalea = true;

    /**
     * Lets any modded sapling go into a flower pot. The pot's guard is a hardcoded chain of !=
     * against seven vanilla blocks; it names Blocks.sapling, so vanilla trees go in and nothing
     * else can, because the list is code, not data.
     *
     * A sapling is recognised structurally - it IS-A vanilla BlockSapling, or the mod itself
     * registered it in the ore dictionary as "treeSapling" - and it is only let through if the
     * pot can actually draw it. See MixinFlowerPotSaplings.
     */
    public static boolean flowerPotModdedSaplings = true;

    /**
     * Gives a trapdoor placed on the top or bottom face of a block the hinge the player was
     * facing, instead of always south.
     *
     * BlockTrapDoor.onBlockPlaced only maps faces 2-5, because vanilla refuses to place a
     * trapdoor on a top or bottom face at all. BugTorch's freeFloatingTrapDoors flips the Forge
     * flag that lifts that refusal, so the method now receives two faces it has no branch for
     * and falls through to hinge 0, which is south. Wall placement is untouched. Covers vanilla,
     * Malisis and Et Futurum in one patch, since both extend BlockTrapDoor without overriding
     * it. See MixinTrapDoorFacing.
     */
    public static boolean trapdoorHingeFromLook = true;

    /**
     * How many times Et Futurum tries to place cave vines per chunk. The mod hardcodes 20 and
     * offers no setting; 20 here means leave it alone. Higher raises the odds, not the yield - a
     * chunk with no cave under it grows none either way. New chunks only. See MixinCaveVineAttempts.
     */
    public static int caveVineAttempts = 20;

    /** Seconds between summaries. 0 turns the summary off. */
    public static int statsIntervalSeconds = 60;

    /**
     * Dimensions in which a chunk is not handed to the client until it has really been populated.
     *
     * Hodgepodge's fastload sends a chunk as soon as it has been ticked once, before population.
     * That is fine for every mod that writes blocks through the normal path, because the follow-up
     * packet catches the client up. OreSpawn writes its trees straight into the chunk storage with
     * no notify at all, so anything it builds after the send is never mentioned again — which is
     * why the trees came out cut. See MixinChunkSendGate for the full chain.
     *
     * The default is the six OreSpawn dimensions, which are BaseDimensionID plus zero through five.
     * With OreSpawn.cfg at its own default of 80 that is 80 to 85. If you moved BaseDimensionID,
     * move these too.
     *
     * Empty switches the fix off. "*" applies it everywhere, which undoes Hodgepodge's early send
     * for the whole game — the wait it exists to remove comes back with it.
     */
    /**
     * Extra BiomeDictionary types where Et Futurum may place a cherry tree, on top of the MOUNTAIN
     * it already uses. Comma separated, empty leaves the mod's own list alone.
     *
     * Any name from BiomeDictionary.Type: HOT COLD SPARSE DENSE WET DRY SAVANNA CONIFEROUS JUNGLE
     * SPOOKY DEAD LUSH NETHER END MUSHROOM MAGICAL OCEAN RIVER WATER MESA FOREST PLAINS MOUNTAIN
     * HILLS SWAMP SANDY SNOWY WASTELAND BEACH DESERT FROZEN.
     *
     * What is asked for here overrides Et Futurum's own exclusions, so SAVANNA really does mean
     * savanna even though savanna is tagged HOT. Nether, End, ocean, river, beach and mushroom are
     * refused regardless — see CherryBiomes.
     */
    public static String cherryBiomeTypesAdd = "HILLS,FOREST";

    /**
     * Stops NEI building the anvil repair recipe cache, which allocates about 23 million
     * ItemStacks on a client-side thread and takes memory to 99% within two minutes of loading a
     * world. Costs the repair tab in the NEI panel and nothing else. See MixinNEIRepairCache.
     */
    /**
     * Removes the Superheroes Unlimited listeners from the dispatch array for mobs, instead of
     * calling all ~250 and having each return at once. Needs superheroesGuard, which is what
     * decides which listeners those are. See MixinEventBus.
     */
    public static boolean superheroesEventBusFilter = true;

    /**
     * Lets the OreSpawn beaver fell any log in the ore dictionary, not only Blocks.log. Without
     * this it ignores acacia and dark oak as well as every modded tree. See MixinBeaverEatsAllWood.
     */
    public static boolean beaverEatsModdedWood = true;

    /**
     * Gives NEI's repair cache key a hash consistent with its own equals, which is where the whole
     * cost lives - 2.37 billion bucket comparisons in the pack this was written for. Fixes the leak
     * without losing the repair tab, so it is the better of the two. See MixinNEIRepairKeyHash.
     */
    public static boolean neiRepairKeyHashFix = true;

    public static boolean neiSkipRepairCache = true;

    public static String honestChunkSendDims = "80,81,82,83,84,85";

    /**
     * {@link #honestChunkSendDims} parsed once at load. Null means "every dimension".
     *
     * A plain int array rather than a Set: this is read once per queued chunk per player tick, the
     * list has six entries, and a linear scan over six ints beats boxing an Integer to ask a HashSet.
     */
    private static int[] honestChunkSendParsed = {};
    private static boolean honestChunkSendAll = false;

    /** Whether the chunk-send gate should ignore Hodgepodge's stand-in in this dimension. */
    public static boolean honestChunkSendIn(int dimension) {
        if (honestChunkSendAll) return true;
        final int[] dims = honestChunkSendParsed;
        for (int i = 0; i < dims.length; i++) {
            if (dims[i] == dimension) return true;
        }
        return false;
    }

    private static void parseHonestChunkSend() {
        String raw = honestChunkSendDims == null ? "" : honestChunkSendDims.trim();
        honestChunkSendAll = "*".equals(raw);
        if (honestChunkSendAll || raw.isEmpty()) {
            honestChunkSendParsed = new int[0];
            return;
        }
        String[] parts = raw.split(",");
        int[] out = new int[parts.length];
        int n = 0;
        for (int i = 0; i < parts.length; i++) {
            String s = parts[i].trim();
            if (s.isEmpty()) continue;
            try {
                out[n++] = Integer.parseInt(s);
            } catch (NumberFormatException e) {
                Log.warn("honestChunkSendDims: \"" + s + "\" is not a dimension id, ignoring it");
            }
        }
        int[] trimmed = new int[n];
        System.arraycopy(out, 0, trimmed, 0, n);
        honestChunkSendParsed = trimmed;
    }

    /**
     * Log every single decision instead of counting them.
     *
     * This writes a line from inside methods that run thousands of times per tick. It will cost
     * more than every patch in this mod saves and it will produce log files measured in hundreds
     * of megabytes. It exists for pinning down one specific misbehaving entity, for a minute, on
     * purpose.
     */
    public static boolean verbose = false;

    private static final String FILE_HEADER =
            "# SondPlayTweaks\n"
          + "#\n"
          + "# Each patch can be switched off independently. Turning one off and seeing whether a\n"
          + "# symptom moves is the only reliable way to attribute a change to a patch.\n"
          + "#\n"
          + "# A MISSING KEY IS NOT \"OFF\". It falls back to the value compiled into the mod. Up to\n"
          + "# 0.9.12 the save routine only wrote nine of these seventeen, so anything you set in the\n"
          + "# other eight survived one session and was then quietly dropped on the next boot. Fixed\n"
          + "# in 0.9.13 - the file is now rewritten with every key, whatever you set stays set.\n"
          + "#\n"
          + "# --- worldgen and block delivery ---------------------------------------------------\n"
          + "# worldgenCascadeFixes  stops BuildCraft oil, Tropicraft flowers and LootGames dungeons\n"
          + "#                       from generating neighbouring chunks while they probe the world,\n"
          + "#                       restores the +8 populate offset that Biomes O' Plenty and\n"
          + "#                       MineFactory Reloaded dropped on some of their generators, and\n"
          + "#                       centres the OreSpawn ore tree in its own chunk\n"
          + "#\n"
          + "# --- OreSpawn ------------------------------------------------------------------------\n"
          + "# orespawnLeaves        stops OreSpawn leaves from deleting themselves\n"
          + "# orespawnPathThrottle  gives OreSpawn entities vanilla's path recompute cooldown and\n"
          + "#                       failure backoff\n"
          + "# orespawnPathThrottleExempt  OreSpawn classes it leaves alone, by simple class name.\n"
          + "#                       The bosses find you from a hundred blocks away and A* does not\n"
          + "#                       reach that far, so every attempt stops short, the penalty climbs\n"
          + "#                       to its cap, and they stand still six seconds at a time. Nothing\n"
          + "#                       in OreSpawn marks a boss - no IBossDisplayData, no BossStatus,\n"
          + "#                       and The King is in neither of its health systems - so this is a\n"
          + "#                       list, not a rule. The default is only what its own structures\n"
          + "#                       prove; add the rest yourself. Class name, not the in-game name:\n"
          + "#                       the mob called Mobzilla is the class Godzilla.\n"
          + "# orespawnBossHeadCache caches the 64-block parent lookup the King, Queen and Godzilla\n"
          + "#                       heads do every single tick\n"
          + "# orespawnWormThrottle  same for the three worm sizes, which scan for a target every\n"
          + "#                       tick with no cooldown and no client-side guard\n"
          + "# orespawnFishHookAnglerGuard  the angler is never written to NBT, so a bobber rebuilt\n"
          + "#                       from a chunk file has none and the first tick reads the held\n"
          + "#                       item off null. Quitting with a line in the water is enough.\n"
          + "# orespawnAltarRarity   one chunk in N for the King altar - the temple whose chest holds\n"
          + "#                       both the King and the Queen egg. OreSpawn hardcodes 2000 and\n"
          + "#                       exposes no config for it. Higher means rarer.\n"
          + "# orespawnOreTreeRarity one chunk in N for the giant ore tree. OreSpawn hardcodes 50.\n"
          + "#                       The ordinary big trees are a different generator and untouched.\n"
          + "# honestChunkSendDims   dimensions where a chunk waits for its own population before\n"
          + "#                       being sent to the client. Hodgepodge's fastload sends it as soon\n"
          + "#                       as it has been ticked once; OreSpawn then builds its trees with\n"
          + "#                       raw writes that send no packet, so whatever it adds after that\n"
          + "#                       never reaches the screen - the cut trees. Default is the six\n"
          + "#                       OreSpawn dimensions, BaseDimensionID plus 0..5. Empty turns the\n"
          + "#                       fix off; \"*\" applies it everywhere and undoes Hodgepodge's early\n"
          + "#                       send for the whole game. Hodgepodge's chunk generation throttle\n"
          + "#                       is untouched either way, so the long freezes do not come back.\n"
          + "#\n"
          + "# --- Advent of Ascension --------------------------------------------------------------\n"
          + "# aoaPlayerScan         36 mobs ask \"which players are near me\" by walking every chunk in\n"
          + "#                       a box, every tick, with no guard. Answered from the player list\n"
          + "#                       instead - same members, same test, same result.\n"
          + "# aoaSpawnCheckOrder    five Creeponia creepers run a 41x21x41 crowd scan before the\n"
          + "#                       height and difficulty tests that had already rejected the spawn.\n"
          + "#                       The scan is skipped in that case; the mod still decides.\n"
          + "# aoaProjectileParticles  102 projectiles push trail particles into the client renderer\n"
          + "#                       from the server thread. That is a data race and, past 4000\n"
          + "#                       particles, an O(n) arraycopy per add. Dropped server-side only.\n"
          + "# aoaBossBarCache       the boss bar rebuilds 45 texture paths every frame of a fight.\n"
          + "#                       Interned. No pixel and no frame changes.\n"
          + "# aoaPersistedDataMerge AoA rebuilt the shared ForgeData/PlayerPersisted tag from its own\n"
          + "#                       keys and wrote it back over the top, so every save wiped whatever\n"
          + "#                       other mods kept there - Morph's whole morph list, every Hats\n"
          + "#                       unlock and the worn hat. Its keys are now merged in instead of\n"
          + "#                       replacing the tag. AoA itself sees no difference.\n"
          + "# aoaHudGarbage         the HUD allocates a fresh ConfigurationHelper every frame just to\n"
          + "#                       read one boolean. Read from a single instance instead.\n"
          + "# aoaHudScaledCache     and rebuilds the scaled-resolution object every frame with it.\n"
          + "#\n"
          + "# --- Et Futurum -----------------------------------------------------------------------\n"
          + "# etfuturumShulkerBulletGuard  registers its levitation potion only when enableShulker is\n"
          + "#                       on, but the shulker bullet reads it with no guard. One bullet with\n"
          + "#                       shulkers off is a ticking-entity crash.\n"
          + "# lanternOnModdedWalls  Extra Utilities walls are ForgeMultipart microblocks, not blocks,\n"
          + "#                       so the Et Futurum lantern refuses to stand on them even though it\n"
          + "#                       stands on the vanilla wall next to it.\n"
          + "# flowerPotAzalea       Et Futurum never marked its azalea as pottable, so the flower pot\n"
          + "#                       refuses it - and forced in, it is drawn as nothing, because azalea\n"
          + "#                       has a render type the pot has never heard of. Both halves are fixed\n"
          + "#                       through GTNHLib's pottable-plant API, so it needs GTNHLib present\n"
          + "#                       as well as Et Futurum.\n"
          + "# flowerPotModdedSaplings  the flower pot accepts seven hardcoded vanilla blocks and\n"
          + "#                       nothing else. This lets in any sapling the pot can actually draw,\n"
          + "#                       recognised by IS-A BlockSapling or by the mod own ore dictionary\n"
          + "#                       entry treeSapling - never by guessing at class names.\n"
          + "# trapdoorHingeFromLook  a trapdoor put on the top or bottom of a block always opens south,\n"
          + "#                       whatever you aimed at. Vanilla maps only the four side faces, and\n"
          + "#                       bugtorch freeFloatingTrapDoors lets the other two through, where they\n"
          + "#                       fall to hinge 0. Wall placement is not touched.\n"
          + "# caveVineAttempts      darts thrown per chunk to place cave vines (glow berries). The mod\n"
          + "#                       hardcodes 20 and has no setting. Most miss because most of Y 0-127\n"
          + "#                       is solid rock, so this raises odds, not yield.\n"
          + "# cherryBiomeTypesAdd   extra BiomeDictionary types where Et Futurum may place a cherry\n"
          + "#                       tree, on top of the MOUNTAIN it already uses. Comma separated,\n"
          + "#                       empty leaves its list alone. What you name here beats the mod own\n"
          + "#                       exclusions, so SAVANNA really means savanna even though savanna is\n"
          + "#                       tagged HOT. Nether, End, ocean, river, beach and mushroom are\n"
          + "#                       refused whatever you write.\n"
          + "#\n"
          + "# --- Lucky Block ----------------------------------------------------------------------\n"
          + "# luckyExpressions      the Lucky Block evaluates its config through a JDK JavaScript\n"
          + "#                       engine. Java 15 removed Nashorn, so on Java 17 the lookup gives\n"
          + "#                       back null and the mod rejects its own file - a literal 200\n"
          + "#                       included. 100 of its 176 drops loaded broken here. Evaluated\n"
          + "#                       directly instead; on a Java 8 launch this does nothing.\n"
          + "# luckyBlockNameGuard   a Lucky Block drop naming a block that is not registered handed\n"
          + "#                       null to a falling-block entity and took the world down on its next\n"
          + "#                       tick. It now drops nothing, through the mod own air path.\n"
          + "#\n"
          + "# --- diagnostics ----------------------------------------------------------------------\n"
          + "# xpDeathProbe          prints a player XP at death, at the clone and after the respawn.\n"
          + "#                       Turn on to find where experience is going.\n"
          + "# persistedProbe        prints how much is in ForgeData/PlayerPersisted at login and at\n"
          + "#                       logout - morph count, hat count, key count. Turn on to tell a bad\n"
          + "#                       save from a bad load across a world reload.\n"
          + "# eplusClientPacketFix  Enchanting Plus casts the CLIENT net handler to the server one when\n"
          + "#                       decoding its own packets, so any message the server sends back - a\n"
          + "#                       failed repair, for one - throws inside netty and drops the\n"
          + "#                       connection. The value that cast produces is never read.\n"
          + "# familiarsRelinkOnRespawn  a familiar loses its owner across a respawn, because the player\n"
          + "#                       entity it was holding was replaced.\n"
          + "# bqOpenFirstChapter    BetterQuesting opens on whichever chapter it feels like.\n"
          + "# beaverRealWoodType    the OreSpawn beaver fells a whole tree but built the drop with\n"
          + "#                       metadata 0, so spruce, birch and jungle all came out oak.\n"
          + "#\n"
          + "# --- other mods ----------------------------------------------------------------------\n"
          + "# neiRepairKeyHashFix   the repair cache key hashes on the Item alone while its equals\n"
          + "#                       compares item, damage and NBT, so every subtype of one Item\n"
          + "#                       lands in one bucket - 2.37 billion comparisons here, 83% of\n"
          + "#                       them from ForgeMicroblock alone. Hashing the damage too fixes\n"
          + "#                       it and KEEPS the repair tab, so prefer this over the switch\n"
          + "#                       below. Run /spt nei to see the numbers for your own pack.\n"
          + "# neiSkipRepairCache    NEI builds an anvil repair cache by walking its item list\n"
          + "#                       against itself, deep-copying NBT for every pair - about 23\n"
          + "#                       million ItemStacks, on a client thread, taking memory to 99%\n"
          + "#                       within two minutes of loading a world. Costs the repair tab\n"
          + "#                       in the NEI panel and nothing else; anvils work normally.\n"
          + "# superheroesGuard      skips Superheroes Unlimited event handlers for entities they\n"
          + "#                       cannot affect. Cancels ~250 listeners per mob per tick.\n"
          + "# superheroesEventBusFilter  goes one further and takes those listeners out of the\n"
          + "#                       dispatch array for mobs, so the loop does not walk them at\n"
          + "#                       all. Same listeners, same outcome, fewer iterations. Needs\n"
          + "#                       superheroesGuard on, since that is what classifies them.\n"
          + "# beaverEatsModdedWood  the OreSpawn beaver only knows Blocks.log, so acacia, dark oak\n"
          + "#                       and every modded tree are invisible to it. Reads logWood from\n"
          + "#                       the ore dictionary instead. Only adds; never removes.\n"
          + "#                       cannot affect\n"
          + "# superheroesCollideCastGuard  Catwoman, the Joker, Loki, Professor Zoom, the Scarecrow\n"
          + "#                       and Frozo cast whatever collided with them without asking what\n"
          + "#                       it is. Only while mid-swing, which is why it can sit there for\n"
          + "#                       years: a boat took the server down on 22/08/26.\n"
          + "# superheroesOwnerlessGuard    a Mark VII Pod reads posY straight off its owner, and the\n"
          + "#                       owner is null the moment that player leaves the dimension, logs\n"
          + "#                       out or dies. Holds the pod still until the owner is back.\n"
          + "# wakandaBiomeFix       lets the Superheroes Unlimited Wakanda map work in every jungle.\n"
          + "#                       The mod compares the biome by identity against one vanilla\n"
          + "#                       jungle, so JungleHills, JungleEdge and every modded jungle\n"
          + "#                       silently fail while savanna works.\n"
          + "# wakandaCitizenSkin    clamps the Wakanda citizen's villager profession into the range\n"
          + "#                       its skin array actually has, instead of throwing\n"
          + "# extrabiomesMetaGuard  clamps ExtrabiomesXL water plant metadata to 0..15. The block\n"
          + "#                       indexes a sixteen-entry array with raw metadata and crashes on\n"
          + "#                       anything larger.\n"
          + "#\n"
          + "# --- measurement ---------------------------------------------------------------------\n"
          + "# extrabiomesLeafProbe  counts ExtrabiomesXL leaf decay. Changes nothing.\n"
          + "# dimensionProbe        times each dimension change and reports how many chunks it\n"
          + "#                       demanded and how many had to be generated.\n"
          + "# statsIntervalSeconds  seconds between summary lines in the log; 0 disables them\n"
          + "# verbose               log every decision instead of counting them. Writes from inside\n"
          + "#                       methods that run thousands of times per tick. Expect it to cost\n"
          + "#                       more than every patch here saves, and to produce log files in\n"
          + "#                       the hundreds of megabytes. For pinning down one entity, briefly.\n"
          + "\n";

    public static void load(File file) {
        java.util.Properties p = new java.util.Properties();
        if (file.isFile()) {
            java.io.InputStream in = null;
            try {
                in = new java.io.FileInputStream(file);
                p.load(in);
            } catch (Exception e) {
                Log.warn("could not read " + file.getName() + ", using defaults: " + e);
            } finally {
                if (in != null) try { in.close(); } catch (Exception ignored) {}
            }
        }

        orespawnLeaves       = bool(p, "orespawnLeaves", orespawnLeaves);
        neiSkipRepairCache   = bool(p, "neiSkipRepairCache", neiSkipRepairCache);
        neiRepairKeyHashFix  = bool(p, "neiRepairKeyHashFix", neiRepairKeyHashFix);
        superheroesEventBusFilter = bool(p, "superheroesEventBusFilter", superheroesEventBusFilter);
        beaverEatsModdedWood = bool(p, "beaverEatsModdedWood", beaverEatsModdedWood);
        superheroesGuard     = bool(p, "superheroesGuard", superheroesGuard);
        orespawnPathThrottle = bool(p, "orespawnPathThrottle", orespawnPathThrottle);
        orespawnPathThrottleExempt = str(p, "orespawnPathThrottleExempt", orespawnPathThrottleExempt);
        worldgenCascadeFixes = bool(p, "worldgenCascadeFixes", worldgenCascadeFixes);
        extrabiomesLeafProbe = bool(p, "extrabiomesLeafProbe", extrabiomesLeafProbe);
        familiarsRelinkOnRespawn = bool(p, "familiarsRelinkOnRespawn", familiarsRelinkOnRespawn);
        wakandaBiomeFix      = bool(p, "wakandaBiomeFix", wakandaBiomeFix);
        dimensionProbe       = bool(p, "dimensionProbe", dimensionProbe);
        wakandaCitizenSkin   = bool(p, "wakandaCitizenSkin", wakandaCitizenSkin);
        orespawnBossHeadCache= bool(p, "orespawnBossHeadCache", orespawnBossHeadCache);
        orespawnWormThrottle = bool(p, "orespawnWormThrottle", orespawnWormThrottle);
        orespawnFishHookAnglerGuard = bool(p, "orespawnFishHookAnglerGuard", orespawnFishHookAnglerGuard);
        extrabiomesMetaGuard = bool(p, "extrabiomesMetaGuard", extrabiomesMetaGuard);
        orespawnAltarRarity  = integer(p, "orespawnAltarRarity", orespawnAltarRarity);
        orespawnOreTreeRarity= integer(p, "orespawnOreTreeRarity", orespawnOreTreeRarity);
        aoaPlayerScan        = bool(p, "aoaPlayerScan", aoaPlayerScan);
        aoaSpawnCheckOrder   = bool(p, "aoaSpawnCheckOrder", aoaSpawnCheckOrder);
        aoaProjectileParticles = bool(p, "aoaProjectileParticles", aoaProjectileParticles);
        aoaBossBarCache      = bool(p, "aoaBossBarCache", aoaBossBarCache);
        bqOpenFirstChapter   = bool(p, "bqOpenFirstChapter", bqOpenFirstChapter);
        aoaHudGarbage        = bool(p, "aoaHudGarbage", aoaHudGarbage);
        aoaHudScaledCache    = bool(p, "aoaHudScaledCache", aoaHudScaledCache);
        aoaPersistedDataMerge= bool(p, "aoaPersistedDataMerge", aoaPersistedDataMerge);
        luckyExpressions     = bool(p, "luckyExpressions", luckyExpressions);
        luckyBlockNameGuard  = bool(p, "luckyBlockNameGuard", luckyBlockNameGuard);
        xpDeathProbe         = bool(p, "xpDeathProbe", xpDeathProbe);
        persistedProbe       = bool(p, "persistedProbe", persistedProbe);
        eplusClientPacketFix = bool(p, "eplusClientPacketFix", eplusClientPacketFix);
        etfuturumShulkerBulletGuard = bool(p, "etfuturumShulkerBulletGuard", etfuturumShulkerBulletGuard);
        superheroesCollideCastGuard = bool(p, "superheroesCollideCastGuard", superheroesCollideCastGuard);
        superheroesOwnerlessGuard = bool(p, "superheroesOwnerlessGuard", superheroesOwnerlessGuard);
        lanternOnModdedWalls = bool(p, "lanternOnModdedWalls", lanternOnModdedWalls);
        beaverRealWoodType   = bool(p, "beaverRealWoodType", beaverRealWoodType);
        flowerPotAzalea      = bool(p, "flowerPotAzalea", flowerPotAzalea);
        flowerPotModdedSaplings = bool(p, "flowerPotModdedSaplings", flowerPotModdedSaplings);
        trapdoorHingeFromLook   = bool(p, "trapdoorHingeFromLook", trapdoorHingeFromLook);
        caveVineAttempts     = integer(p, "caveVineAttempts", caveVineAttempts);
        honestChunkSendDims  = str(p, "honestChunkSendDims", honestChunkSendDims);
        cherryBiomeTypesAdd  = str(p, "cherryBiomeTypesAdd", cherryBiomeTypesAdd);
        statsIntervalSeconds = integer(p, "statsIntervalSeconds", statsIntervalSeconds);
        verbose              = bool(p, "verbose", verbose);

        parseHonestChunkSend();

        save(file);

        Log.info("config: leaves=" + orespawnLeaves
                + " superheroes=" + superheroesGuard
                + " pathThrottle=" + orespawnPathThrottle
                + " cascadeFixes=" + worldgenCascadeFixes
                + " ebxlProbe=" + extrabiomesLeafProbe
                + " famRelink=" + familiarsRelinkOnRespawn
                + " wakanda=" + wakandaBiomeFix
                + " dimProbe=" + dimensionProbe
                + " wakandaSkin=" + wakandaCitizenSkin
                + " bossHead=" + orespawnBossHeadCache
                + " worm=" + orespawnWormThrottle
                + " ebxlMeta=" + extrabiomesMetaGuard
                + " altarRarity=1/" + orespawnAltarRarity
                + " oreTree=1/" + orespawnOreTreeRarity
                + " aoaScan=" + aoaPlayerScan
                + " aoaSpawn=" + aoaSpawnCheckOrder
                + " aoaFX=" + aoaProjectileParticles
                + " aoaBossBar=" + aoaBossBarCache
                + " bqFirstChapter=" + bqOpenFirstChapter
                + " aoaHudGarbage=" + aoaHudGarbage
                + " aoaHudScaled=" + aoaHudScaledCache
                + " aoaPersisted=" + aoaPersistedDataMerge
                + " luckyExpr=" + luckyExpressions
                + " honestSendDims=[" + honestChunkSendDims + "]"
                + " statsInterval=" + statsIntervalSeconds + "s"
                + " verbose=" + verbose);
        if (verbose) {
            Log.warn("VERBOSE LOGGING IS ON. This logs from inside per-tick hot paths and will "
                   + "cost more than these patches save. Turn it off when you are done.");
        }
    }

    private static void save(File file) {
        java.io.Writer w = null;
        try {
            File dir = file.getParentFile();
            if (dir != null && !dir.isDirectory()) dir.mkdirs();
            w = new java.io.OutputStreamWriter(new java.io.FileOutputStream(file), "UTF-8");
            w.write(FILE_HEADER);
            /*
             * EVERY SWITCH GOES HERE, ALWAYS. A key that load() reads but save() forgets is worse
             * than no config at all: the player's setting survives exactly one session, then the
             * file is rewritten without it and the compiled default silently takes over.
             *
             * That happened. Seven keys were missing from this method for several versions, and
             * settings kept "reverting on their own". If you add a field above, add its line here
             * in the same commit.
             */
            w.write("orespawnLeaves=" + orespawnLeaves + "\n");
            w.write("neiSkipRepairCache=" + neiSkipRepairCache + "\n");
            w.write("neiRepairKeyHashFix=" + neiRepairKeyHashFix + "\n");
            w.write("superheroesEventBusFilter=" + superheroesEventBusFilter + "\n");
            w.write("beaverEatsModdedWood=" + beaverEatsModdedWood + "\n");
            w.write("superheroesGuard=" + superheroesGuard + "\n");
            w.write("orespawnPathThrottle=" + orespawnPathThrottle + "\n");
            w.write("orespawnPathThrottleExempt=" + orespawnPathThrottleExempt + "\n");
            w.write("worldgenCascadeFixes=" + worldgenCascadeFixes + "\n");
            w.write("extrabiomesLeafProbe=" + extrabiomesLeafProbe + "\n");
            w.write("familiarsRelinkOnRespawn=" + familiarsRelinkOnRespawn + "\n");
            w.write("wakandaBiomeFix=" + wakandaBiomeFix + "\n");
            w.write("dimensionProbe=" + dimensionProbe + "\n");
            w.write("wakandaCitizenSkin=" + wakandaCitizenSkin + "\n");
            w.write("orespawnBossHeadCache=" + orespawnBossHeadCache + "\n");
            w.write("orespawnWormThrottle=" + orespawnWormThrottle + "\n");
            w.write("orespawnFishHookAnglerGuard=" + orespawnFishHookAnglerGuard + "\n");
            w.write("extrabiomesMetaGuard=" + extrabiomesMetaGuard + "\n");
            w.write("\n");
            w.write("aoaPlayerScan=" + aoaPlayerScan + "\n");
            w.write("aoaSpawnCheckOrder=" + aoaSpawnCheckOrder + "\n");
            w.write("aoaProjectileParticles=" + aoaProjectileParticles + "\n");
            w.write("aoaBossBarCache=" + aoaBossBarCache + "\n");
            w.write("\n");
            w.write("bqOpenFirstChapter=" + bqOpenFirstChapter + "\n");
            w.write("aoaHudGarbage=" + aoaHudGarbage + "\n");
            w.write("aoaHudScaledCache=" + aoaHudScaledCache + "\n");
            w.write("aoaPersistedDataMerge=" + aoaPersistedDataMerge + "\n");
            w.write("luckyExpressions=" + luckyExpressions + "\n");
            w.write("luckyBlockNameGuard=" + luckyBlockNameGuard + "\n");
            w.write("xpDeathProbe=" + xpDeathProbe + "\n");
            w.write("persistedProbe=" + persistedProbe + "\n");
            w.write("eplusClientPacketFix=" + eplusClientPacketFix + "\n");
            w.write("etfuturumShulkerBulletGuard=" + etfuturumShulkerBulletGuard + "\n");
            w.write("superheroesCollideCastGuard=" + superheroesCollideCastGuard + "\n");
            w.write("superheroesOwnerlessGuard=" + superheroesOwnerlessGuard + "\n");
            w.write("lanternOnModdedWalls=" + lanternOnModdedWalls + "\n");
            w.write("beaverRealWoodType=" + beaverRealWoodType + "\n");
            w.write("flowerPotAzalea=" + flowerPotAzalea + "\n");
            w.write("flowerPotModdedSaplings=" + flowerPotModdedSaplings + "\n");
            w.write("trapdoorHingeFromLook=" + trapdoorHingeFromLook + "\n");
            w.write("caveVineAttempts=" + caveVineAttempts + "\n");
            w.write("cherryBiomeTypesAdd=" + cherryBiomeTypesAdd + "\n");
            w.write("\n");
            w.write("orespawnAltarRarity=" + orespawnAltarRarity + "\n");
            w.write("orespawnOreTreeRarity=" + orespawnOreTreeRarity + "\n");
            w.write("\n");
            w.write("honestChunkSendDims=" + honestChunkSendDims + "\n");
            w.write("\n");
            w.write("statsIntervalSeconds=" + statsIntervalSeconds + "\n");
            w.write("verbose=" + verbose + "\n");
        } catch (Exception e) {
            Log.warn("could not write " + file.getName() + ": " + e);
        } finally {
            if (w != null) try { w.close(); } catch (Exception ignored) {}
        }
    }

    private static boolean bool(java.util.Properties p, String key, boolean def) {
        String v = p.getProperty(key);
        return v == null ? def : Boolean.parseBoolean(v.trim());
    }

    private static String str(java.util.Properties p, String key, String def) {
        String v = p.getProperty(key);
        return v == null ? def : v.trim();
    }

    private static int integer(java.util.Properties p, String key, int def) {
        String v = p.getProperty(key);
        if (v == null) return def;
        try {
            return Integer.parseInt(v.trim());
        } catch (NumberFormatException e) {
            Log.warn(key + "=" + v + " is not a number, using " + def);
            return def;
        }
    }
}
