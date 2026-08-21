package com.sondplay.tweaks;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.event.world.ChunkDataEvent;
import net.minecraftforge.event.world.ChunkEvent;

/**
 * Measures how long a dimension change actually takes, and why.
 *
 * THE SYMPTOM. Arriving in a dimension drops you into empty space for a long time before terrain
 * appears. Hodgepodge's own config documents that void: with `throttleChunkGeneration` on, "missing
 * chunks return empty air blocks during blocked phases; the scheduler loads them shortly after."
 * The throttle is correct — it refuses to generate a whole view distance at once so the tick
 * survives. What nobody has is the number: how many chunks the arrival demands, how many of those
 * have to be *generated* rather than read back from disk, and how long the fill takes end to end.
 *
 * WHY THIS USES NO MIXIN. The obvious hook is `ChunkProviderServer.originalLoadChunk`, and
 * Hodgepodge already has three mixins on that class, two of them on that method. Injecting into a
 * method another mod may be rewriting is how the MineFactory crash happened. Forge already fires
 * events that carry the same information:
 *
 *     ChunkEvent.Load       every chunk that enters memory
 *     ChunkDataEvent.Load   only the ones read back from a region file
 *
 * The difference between the two counts is how many were generated from scratch. No bytecode is
 * touched, so nothing here can collide with anything.
 *
 * HOW SETTLING IS DETECTED. From the dimension change, chunk arrivals are watched until two full
 * seconds pass with none — that is the fill finishing. The two-second window is subtracted from the
 * reported time so the number is the wait, not the wait plus the detector.
 */
public final class DimensionProbe {

    /* The state is static — there is one fill being watched at a time — but Forge's event bus
     * subscribes instances, so this one has to be constructible. */

    /** Ticks of no chunk arriving that count as "the terrain has stopped filling". */
    private static final int QUIET_TICKS = 40;
    /** Give up and report anyway rather than watch forever. */
    private static final long GIVE_UP_NANOS = 180L * 1000000000L;

    private static boolean watching;
    private static long startNanos;
    private static int fromDim;
    private static int toDim;
    private static long baseSupplied;
    private static long baseFromDisk;
    private static long lastSupplied;
    private static int quietTicks;

    // --- counting ------------------------------------------------------------------------------

    @SubscribeEvent
    public void onChunkLoad(ChunkEvent.Load event) {
        // The client keeps its own chunk cache and fires this too. Only the server side generates.
        if (event.world == null || event.world.field_72995_K) return;
        Stats.chunksSupplied.increment();
    }

    @SubscribeEvent
    public void onChunkDataLoad(ChunkDataEvent.Load event) {
        if (event.world == null || event.world.field_72995_K) return;
        Stats.chunksFromDisk.increment();
    }

    // --- the transition ------------------------------------------------------------------------

    @SubscribeEvent
    public void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (!Cfg.dimensionProbe) return;

        // A second change while one is still being watched replaces it. Reporting a half-finished
        // fill would be worse than losing it.
        watching = true;
        startNanos = System.nanoTime();
        fromDim = event.fromDim;
        toDim = event.toDim;
        baseSupplied = Stats.chunksSupplied.sum();
        baseFromDisk = Stats.chunksFromDisk.sum();
        lastSupplied = baseSupplied;
        quietTicks = 0;

        Log.info("dimension " + fromDim + " -> " + toDim + ": watching the terrain fill");
    }

    /** Called once per server tick. Cheap: one LongAdder read. */
    static void tick() {
        if (!watching) return;

        long supplied = Stats.chunksSupplied.sum();
        if (supplied != lastSupplied) {
            lastSupplied = supplied;
            quietTicks = 0;
        } else if (++quietTicks >= QUIET_TICKS) {
            report(true);
            return;
        }

        if (System.nanoTime() - startNanos > GIVE_UP_NANOS) report(false);
    }

    private static void report(boolean settled) {
        watching = false;

        long supplied = lastSupplied - baseSupplied;
        long fromDisk = Stats.chunksFromDisk.sum() - baseFromDisk;
        long generated = supplied - fromDisk;
        double seconds = (System.nanoTime() - startNanos) / 1.0e9;
        if (settled) seconds -= QUIET_TICKS / 20.0;

        StringBuilder sb = new StringBuilder(160);
        sb.append("dimension ").append(fromDim).append(" -> ").append(toDim).append(": ");
        sb.append(settled ? "terrain settled after " : "still filling after ");
        sb.append(String.format("%.1fs", seconds));
        sb.append(" | ").append(supplied).append(" chunk(s) supplied — ")
          .append(generated).append(" generated, ").append(fromDisk).append(" read from disk");

        if (supplied > 0 && seconds > 0.1) {
            sb.append(" | ").append(String.format("%.0f", supplied / seconds)).append("/s");
        }
        Log.info(sb.toString());

        if (generated > supplied / 2 && supplied > 200) {
            Log.info("             most of that was generated from scratch — this is worldgen "
                   + "cost, not disk. Fewer chunks demanded (render distance) or cheaper chunks "
                   + "(cascade fixes) are the two levers.");
        }
    }
}
