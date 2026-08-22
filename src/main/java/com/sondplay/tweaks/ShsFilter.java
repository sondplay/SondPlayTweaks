package com.sondplay.tweaks;

import cpw.mods.fml.common.eventhandler.IEventListener;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The one place that decides whether a listener is one of the Superheroes Unlimited handlers this
 * mod skips, shared by the two patches that act on that decision.
 *
 * MixinASMEventHandler classifies a listener the first time it fires and records the verdict here.
 * MixinEventBus reads those verdicts to drop the same listeners out of the dispatch array before
 * the loop runs. Sharing the verdict rather than the rule is deliberate: two copies of "is this
 * one of theirs" would eventually disagree, and the one that disagreed quietly would be the one
 * that changed behaviour.
 *
 * WHY A GENERATION COUNTER. The array filter wants to cache its result, but on the very first
 * LivingUpdateEvent nothing has been classified yet, so a cache taken then would be an unfiltered
 * copy held forever. Every new verdict bumps the generation, and a cache stamped with an older
 * generation is rebuilt. After the first second of a world nothing bumps it again.
 *
 * ConcurrentHashMap, not IdentityHashMap: LivingUpdateEvent is posted from the server thread and
 * the client thread, and a plain HashMap written from two threads can corrupt or spin forever.
 * ASMEventHandler does not override equals or hashCode, so a ConcurrentHashMap keyed on the
 * listener gives identity semantics anyway.
 */
public final class ShsFilter {

    private ShsFilter() {}

    private static final Map<Object, Boolean> VERDICTS = new ConcurrentHashMap<Object, Boolean>(512);

    /** Bumped by every new verdict. Read by the array cache to know its copy is still current. */
    public static volatile int generation = 0;

    public static Boolean verdict(Object listener) {
        return VERDICTS.get(listener);
    }

    public static void record(Object listener, boolean isTarget) {
        if (VERDICTS.put(listener, Boolean.valueOf(isTarget)) == null) generation++;
    }

    /**
     * The same array with every known target listener removed, or the array itself when there is
     * nothing to remove — so the common case allocates nothing and the caller can compare by
     * identity to know whether anything happened.
     */
    public static IEventListener[] without(IEventListener[] original) {
        if (original == null || original.length == 0) return original;

        int drop = 0;
        for (IEventListener listener : original) {
            if (Boolean.TRUE.equals(VERDICTS.get(listener))) drop++;
        }
        if (drop == 0) return original;

        List<IEventListener> keep = new ArrayList<IEventListener>(original.length - drop);
        for (IEventListener listener : original) {
            if (Boolean.TRUE.equals(VERDICTS.get(listener))) continue;
            keep.add(listener);
        }
        return keep.toArray(new IEventListener[keep.size()]);
    }
}
