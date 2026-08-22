package com.sondplay.tweaks.mixins.early;

import com.sondplay.tweaks.Cfg;
import com.sondplay.tweaks.ShsFilter;
import com.sondplay.tweaks.Stats;
import cpw.mods.fml.common.eventhandler.Event;
import cpw.mods.fml.common.eventhandler.EventBus;
import cpw.mods.fml.common.eventhandler.IEventListener;
import cpw.mods.fml.common.eventhandler.ListenerList;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.event.entity.living.LivingEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Takes the Superheroes Unlimited listeners out of the dispatch array for mobs, instead of calling
 * every one of them and having each return immediately.
 *
 * WHAT IS LEFT TO WIN. MixinASMEventHandler already stops those ~250 listeners from doing anything
 * for an entity they cannot affect, and the counters say what that costs: on a normal minute in the
 * pack this was built for, over 35 million cancelled dispatches. Each one is cheap. Thirty-five
 * million of anything is not.
 *
 * EventBus.post reads the listener array once and then loops it. Handing it a shorter array skips
 * the loop as well as the work.
 *
 * IT CHANGES NOTHING THAT WAS RUNNING. Only listeners already classified as targets are removed,
 * and those are exactly the ones whose invoke is already cancelled. Same set, same outcome, fewer
 * iterations. A listener nobody has classified yet is kept.
 *
 * ONLY MOBS. The player case depends on what is in the player's hands and armour, which changes
 * constantly and cannot be cached against a listener array. Players keep the whole array, and the
 * per-listener guard handles them as it did before. That is 0.9% of the cancellations, by count.
 *
 * THE CACHE IS TWO FIELDS, NOT A MAP. The version this idea came from kept an IdentityHashMap from
 * original array to filtered array, never cleared, written from two threads. That is the same shape
 * as the leak that had to be removed from an earlier tweak mod, and a HashMap written concurrently
 * can spin forever. One key, one value, one generation, all volatile: two threads racing lose
 * nothing but a rebuild, and nothing is retained after the array is replaced.
 *
 * Written value first, then generation, then key; read key first, then generation, then value. A
 * reader that sees the new key has therefore seen the value that goes with it.
 */
@Mixin(value = EventBus.class, remap = false)
public abstract class MixinEventBus {

    private static volatile IEventListener[] sondplaytweaks$cachedFor;
    private static volatile IEventListener[] sondplaytweaks$cached;
    private static volatile int sondplaytweaks$cachedGeneration = -1;

    @Redirect(
            method = "post",
            at = @At(value = "INVOKE",
                     target = "Lcpw/mods/fml/common/eventhandler/ListenerList;"
                            + "getListeners(I)[Lcpw/mods/fml/common/eventhandler/IEventListener;"),
            require = 0)
    private IEventListener[] sondplaytweaks$dropUnaffectedListeners(ListenerList list, int busId, Event event) {
        final IEventListener[] original = list.getListeners(busId);

        if (!Cfg.superheroesEventBusFilter) return original;
        if (!(event instanceof LivingEvent.LivingUpdateEvent)) return original;

        final EntityLivingBase entity = ((LivingEvent) event).entityLiving;
        if (entity == null || entity instanceof EntityPlayer) return original;

        final IEventListener[] cachedFor = sondplaytweaks$cachedFor;
        if (cachedFor == original && sondplaytweaks$cachedGeneration == ShsFilter.generation) {
            Stats.shsDispatchShortened.increment();
            return sondplaytweaks$cached;
        }

        final IEventListener[] filtered = ShsFilter.without(original);
        sondplaytweaks$cached = filtered;
        sondplaytweaks$cachedGeneration = ShsFilter.generation;
        sondplaytweaks$cachedFor = original;

        if (filtered != original) Stats.shsDispatchShortened.increment();
        return filtered;
    }
}
