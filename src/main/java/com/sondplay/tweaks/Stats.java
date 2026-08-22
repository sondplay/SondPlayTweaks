package com.sondplay.tweaks;

import java.util.concurrent.atomic.LongAdder;

/**
 * Counters for what the patches are actually doing, and the periodic summary that prints them.
 *
 * WHY COUNTERS AND NOT LOG LINES. Every patch in this mod lives in a method called thousands of
 * times per tick. A log call in any of them would cost more than the patch saves and drown the
 * log file. What is affordable there is an increment; what is useful is the ratio between them,
 * printed occasionally.
 *
 * LongAdder rather than long: ASMEventHandler.invoke runs on both the client and the server
 * thread on an integrated server, so plain increments would silently lose counts. LongAdder is
 * built for exactly this — contended increments are cheap, reads are not, and reads happen once
 * a minute.
 *
 * This class is deliberately free of Minecraft imports. It is referenced from mixins that are
 * applied during the LaunchWrapper phase, so it has to be loadable before Minecraft is.
 */
public final class Stats {

    private static final String NL_EBXL = "\n  ebxl guard  ";

    /*
     * Same reason as NL_EBXL: these lines are only ever written through a shell heredoc, and a
     * heredoc eats the backslash in "\n" inside a Java literal every single time. Holding the
     * prefix in a constant that is edited by hand is the only version of this that survives.
     */
    private static final String NL_AOA  = "\n  aoa          ";
    private static final String NL_AOA2 = "\n               ";

    private Stats() {}

    // --- OreSpawn leaves -------------------------------------------------------------------
    /** Leaf removals blocked. A nonzero value is the proof the patch is live. */
    public static final LongAdder leafBlocked = new LongAdder();

    // --- Superheroes guard -----------------------------------------------------------------
    /** Distinct event handlers identified as belonging to the mod. Grows once, then settles. */
    public static final LongAdder shsHandlersMatched = new LongAdder();
    /** Handler calls cancelled because the entity is not a player. */
    public static final LongAdder shsSkippedNotPlayer = new LongAdder();

    /** Dispatches where the listener array handed to the loop was already the shortened one. */
    public static final LongAdder shsDispatchShortened = new LongAdder();
    /** Handler calls cancelled because the player is not carrying the mod's gear. */
    public static final LongAdder shsSkippedNoGear = new LongAdder();
    /** Handler calls let through. */
    public static final LongAdder shsAllowed = new LongAdder();
    /** Inventory rescans — should be roughly one per player per second, not per call. */
    public static final LongAdder shsGearScans = new LongAdder();

    // --- Worldgen cascade -------------------------------------------------------------------
    /** Chunk generations avoided by the cascading-worldgen fixes. */
    public static final LongAdder cascadeBlocked = new LongAdder();

    // --- ExtrabiomesXL leaf probe (measurement only) -----------------------------------------
    /** Times BlockLeafEbxl.updateTick was entered. */
    public static final LongAdder ebxlLeafTicks = new LongAdder();
    /** Of those, how many passed the "needs check" gate and ran the 4913-position flood fill. */
    public static final LongAdder ebxlLeafScans = new LongAdder();

    // --- Wakanda map ------------------------------------------------------------------------
    /** Portal openings the original identity test would have rejected. */
    public static final LongAdder wakandaBiomeAccepted = new LongAdder();

    /** Wakanda citizens whose profession was outside the mod's own five skins. */
    public static final LongAdder wakandaSkinFixed = new LongAdder();

    /** Boss-head parent lookups actually performed, vs served from cache. */
    public static final LongAdder bossHeadScanned = new LongAdder();
    public static final LongAdder bossHeadCached  = new LongAdder();

    /** Worm target searches performed, served from cache, and skipped on the client. */
    public static final LongAdder wormScanned       = new LongAdder();
    public static final LongAdder wormCached        = new LongAdder();
    public static final LongAdder wormSkippedClient = new LongAdder();

    /** Out-of-range metadata reads clamped for ExtrabiomesXL water plants. Each one was a crash. */
    public static final LongAdder ebxlMetaClamped = new LongAdder();

    /** AoA player scans answered from the player list instead of a chunk walk. */
    public static final LongAdder aoaPlayerScanAvoided = new LongAdder();
    /** AoA spawn checks whose crowd scan was skipped because a later test already said no. */
    public static final LongAdder aoaSpawnScanAvoided = new LongAdder();
    /** AoA trail particles not pushed into the client renderer from the server thread. */
    public static final LongAdder aoaParticlesDropped = new LongAdder();
    /** Dead ConfigurationHelper allocations skipped in the AoA HUD renderers. */
    public static final LongAdder aoaHudAllocSkipped = new LongAdder();
    /** ScaledResolution instances served from the shared cache instead of built. */
    public static final LongAdder aoaHudScaledReused = new LongAdder();

    /** AoA boss bar texture paths served from the cache instead of rebuilt. */
    public static final LongAdder aoaBossBarReused = new LongAdder();

    /**
     * The chunk-send gate, in the dimensions where the honest answer is restored.
     *
     * `held` is a chunk that was asked for before its population finished and had to wait a tick.
     * It is a delay, never a drop — the same chunk comes back and eventually lands in `passed`.
     * A large held-to-passed ratio means population is running far behind the player, which is the
     * cost side of this fix; zero held means the fix never had anything to hold.
     */
    public static final LongAdder chunkSendHeld   = new LongAdder();
    public static final LongAdder chunkSendPassed = new LongAdder();

    // --- Chunk supply -----------------------------------------------------------------------
    /*
     * These two are never reset. DimensionProbe reads them directly to measure one transition, and
     * draining them underneath it would make its arithmetic go negative. The periodic summary
     * reports the window by subtracting what it reported last time instead.
     */
    /** Every chunk that entered memory server-side, generated or read back. */
    public static final LongAdder chunksSupplied = new LongAdder();
    /** Of those, the ones read back from a region file rather than generated. */
    public static final LongAdder chunksFromDisk = new LongAdder();

    private static long reportedSupplied = 0;
    private static long reportedFromDisk = 0;

    // --- Path throttle ---------------------------------------------------------------------
    /** Navigators identified as belonging to an OreSpawn entity. Settles at the mob count. */
    public static final LongAdder pathNavigatorsScoped = new LongAdder();
    /** Path requests refused by the cooldown. */
    public static final LongAdder pathSkipped = new LongAdder();
    /** Path requests that went on to run A*. */
    public static final LongAdder pathRan = new LongAdder();
    /** Attempts whose path stopped short of the target, so the penalty grew. */
    public static final LongAdder pathFailed = new LongAdder();
    /** Attempts whose path reached the target, so the penalty reset. */
    public static final LongAdder pathReached = new LongAdder();
    /** Highest failure penalty seen since the last summary. Written from the server thread only. */
    public static volatile int pathPeakPenalty = 0;

    /**
     * Formats one summary and clears every counter.
     *
     * Returns null when nothing happened at all, so a quiet server does not print a wall of zeroes
     * once a minute.
     */
    public static String drain(int seconds) {
        long leaf = leafBlocked.sumThenReset();
        long casc = cascadeBlocked.sumThenReset();
        long ebxlT = ebxlLeafTicks.sumThenReset();
        long ebxlS = ebxlLeafScans.sumThenReset();

        long shsMatched = shsHandlersMatched.sumThenReset();
        long shsMob = shsSkippedNotPlayer.sumThenReset();
        long shsShort = shsDispatchShortened.sumThenReset();
        long shsGear = shsSkippedNoGear.sumThenReset();
        long shsOk = shsAllowed.sumThenReset();
        long shsScans = shsGearScans.sumThenReset();

        long wakanda = wakandaBiomeAccepted.sumThenReset();
        long wSkin = wakandaSkinFixed.sumThenReset();
        long bhS = bossHeadScanned.sumThenReset(), bhC = bossHeadCached.sumThenReset();
        long wmS = wormScanned.sumThenReset(), wmC = wormCached.sumThenReset();
        long wmX = wormSkippedClient.sumThenReset();
        long ebxlM = ebxlMetaClamped.sumThenReset();
        long aoaScan  = aoaPlayerScanAvoided.sumThenReset();
        long aoaSpawn = aoaSpawnScanAvoided.sumThenReset();
        long aoaFx    = aoaParticlesDropped.sumThenReset();
        long aoaBar   = aoaBossBarReused.sumThenReset();
        long hudAloc  = aoaHudAllocSkipped.sumThenReset();
        long hudScal  = aoaHudScaledReused.sumThenReset();
        long csHeld = chunkSendHeld.sumThenReset();
        long csPass = chunkSendPassed.sumThenReset();

        long suppliedNow = chunksSupplied.sum();
        long fromDiskNow = chunksFromDisk.sum();
        long supplied = suppliedNow - reportedSupplied;
        long fromDisk = fromDiskNow - reportedFromDisk;
        reportedSupplied = suppliedNow;
        reportedFromDisk = fromDiskNow;

        long navs = pathNavigatorsScoped.sumThenReset();
        long skipped = pathSkipped.sumThenReset();
        long ran = pathRan.sumThenReset();
        long failed = pathFailed.sumThenReset();
        long reached = pathReached.sumThenReset();
        int peak = pathPeakPenalty;
        pathPeakPenalty = 0;

        if (leaf == 0 && casc == 0 && ebxlT == 0 && shsMob == 0 && shsGear == 0 && shsOk == 0
                && skipped == 0 && ran == 0 && navs == 0 && shsMatched == 0
                && supplied == 0 && wakanda == 0
                && wSkin == 0 && bhS == 0 && bhC == 0 && wmS == 0 && wmC == 0 && wmX == 0 && ebxlM == 0
                && csHeld == 0 && csPass == 0
                && aoaScan == 0 && aoaSpawn == 0 && aoaFx == 0 && aoaBar == 0
                && hudAloc == 0 && hudScal == 0) {
            return null;
        }

        StringBuilder sb = new StringBuilder(512);
        // /spt asks for a summary at an arbitrary moment and has no window to name, so it passes a
        // number that is not a duration. Printing "last 0s" above real counts read as a bug.
        sb.append(seconds > 0 ? "--- last " + seconds + "s ---" : "--- since the last summary ---");

        if (Cfg.orespawnLeaves) {
            sb.append("\n  leaves       blocked ").append(leaf).append(" removal(s)");
            if (leaf == 0) sb.append("   (no OreSpawn leaf ticked here — expected outside its dimensions)");
        }

        if (Cfg.superheroesGuard) {
            long shsTotal = shsMob + shsGear + shsOk;
            sb.append("\n  superheroes  ").append(shsMatched).append(" new handler(s) matched | ")
              .append("skipped ").append(shsMob).append(" not-player + ").append(shsGear).append(" no-gear")
              .append(" | allowed ").append(shsOk);
            if (shsTotal > 0) {
                sb.append(" | ").append(pct(shsMob + shsGear, shsTotal)).append(" skipped");
            }
            sb.append("\n               gear rescans ").append(shsScans)
              .append("  (expect ~1/player/second — a large number means the cache is not holding)");
            if (shsShort > 0) {
                sb.append("\n               dispatch shortened ").append(shsShort)
                  .append(" time(s) — the listener array itself was already smaller");
            }
        }

        if (Cfg.worldgenCascadeFixes) {
            sb.append("\n  worldgen     ").append(casc).append(" chunk generation(s) avoided")
              .append("  (BuildCraft oil / Tropicraft flowers / LootGames)");
        }

        if (Cfg.extrabiomesLeafProbe && ebxlT > 0) {
            sb.append("\n  ebxl leaves  ").append(ebxlT).append(" tick(s), ")
              .append(ebxlS).append(" ran the 4913-position scan")
              .append(" | ").append(pct(ebxlS, ebxlT)).append(" scanned");
            if (ebxlS * 20L < ebxlT) {
                sb.append("\n               the gate is holding — an early exit would buy little");
            } else if (ebxlS > 0) {
                sb.append("\n               the fill runs often — an early exit is worth building");
            }
        }

        if (Cfg.wakandaBiomeFix && wakanda > 0) {
            sb.append("\n  wakanda      ").append(wakanda)
              .append(" portal opening(s) in a biome the mod would have rejected");
        }


        if (Cfg.dimensionProbe && supplied > 0) {
            sb.append("\n  chunk supply ").append(supplied).append(" chunk(s) — ")
              .append(supplied - fromDisk).append(" generated, ").append(fromDisk)
              .append(" read from disk");
        }

        if (Cfg.wakandaCitizenSkin && wSkin > 0) {
            sb.append("\n  wakanda skin ").append(wSkin)
              .append(" citizen(s) put back into the mod's own five professions");
        }

        if (Cfg.orespawnBossHeadCache && (bhS + bhC) > 0) {
            sb.append("\n  boss heads   ").append(bhS).append(" scan(s), ").append(bhC)
              .append(" served from cache | ").append(pct(bhC, bhS + bhC)).append(" avoided");
        }

        if (Cfg.orespawnWormThrottle && (wmS + wmC + wmX) > 0) {
            sb.append("\n  worms        ").append(wmS).append(" search(es), ").append(wmC)
              .append(" cached, ").append(wmX).append(" skipped client-side")
              .append(" | ").append(pct(wmC + wmX, wmS + wmC + wmX)).append(" avoided");
        }

        if (hudAloc + hudScal > 0) {
            sb.append(NL_AOA).append(hudAloc).append(" dead HUD alloc(s) skipped, ")
              .append(hudScal).append(" ScaledResolution(s) shared");
        }

        if (aoaScan + aoaSpawn + aoaFx + aoaBar > 0) {
            sb.append(NL_AOA).append(aoaScan).append(" player scan(s) answered from the list, ")
              .append(aoaSpawn).append(" spawn scan(s) skipped");
            sb.append(NL_AOA2).append(aoaFx).append(" server-side particle(s) dropped, ")
              .append(aoaBar).append(" boss bar path(s) reused");
        }

        if (csHeld + csPass > 0) {
            sb.append("\n  chunk send   ").append(csPass).append(" sent, ").append(csHeld)
              .append(" held for population")
              .append("  (OreSpawn dims — this is what keeps the trees whole)");
        }

        if (Cfg.extrabiomesMetaGuard && ebxlM > 0) {
            sb.append(NL_EBXL).append(ebxlM)
              .append(" out-of-range metadata read(s) clamped — each one was a crash");
        }

        if (Cfg.orespawnPathThrottle) {
            long total = skipped + ran;
            sb.append("\n  pathfinding  ").append(navs).append(" new OreSpawn navigator(s) | ")
              .append("skipped ").append(skipped).append(", ran A* ").append(ran);
            if (total > 0) {
                sb.append(" | ").append(pct(skipped, total)).append(" skipped");
            }
            sb.append("\n               of those that ran: ").append(reached).append(" reached the target, ")
              .append(failed).append(" stopped short")
              .append(" | peak penalty ").append(peak).append(" ticks");
            if (ran > 0 && failed > ran / 2) {
                sb.append("\n               most paths are not reaching — this is the case the backoff exists for");
            }
        }

        return sb.toString();
    }

    private static String pct(long part, long whole) {
        if (whole <= 0) return "0%";
        return (part * 100L / whole) + "%";
    }
}
