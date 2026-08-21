package com.sondplay.tweaks.mixins.late;

import com.sondplay.tweaks.Cfg;
import com.sondplay.tweaks.Stats;
import net.minecraft.entity.Entity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Gives the OreSpawn worms a target cache, and stops them searching on the client at all.
 *
 * WHAT THEY DO. `WormSmall`, `WormMedium` and `WormLarge` call
 * `World.findNearestEntityWithinAABB` inside `onLivingUpdate` on every tick with no cooldown:
 *
 *     WormSmall    1 call, box expand(8,8,8)   no isRemote guard at all
 *     WormMedium   2 calls, same box           guarded
 *     WormLarge    2 calls, same box           guarded only *after* both searches have run
 *
 * A 16-block cube is 3x3 chunks of entity lists. And a Big Worm spawns twenty Small and twenty
 * Medium worms once, so a single nest turns into roughly sixty of these searches per tick.
 *
 * THE FIX, IN TWO PARTS.
 *
 * The client never needs the answer: the target only feeds server-side movement decisions, and the
 * client interpolates position from packets regardless. So on the client the search returns null
 * without touching an entity list.
 *
 * On the server the result is cached briefly. A worm reconsidering its target three times a second
 * instead of twenty is not a worm that behaves differently — vanilla's own attack AI recomputes on
 * a similar cadence — but it is one that costs a fifteenth as much.
 *
 * WHY @Redirect AND NOT A CANCEL. `onLivingUpdate` also moves the worm, ages it and handles its
 * segments. Cancelling it would break the entity. Only the search is replaced.
 *
 * WHY THE CACHE CAN HOLD A DEAD ENTITY. It cannot: a dead target is discarded on read, which costs
 * one field check and keeps the worm from chasing a corpse.
 */
@Mixin(targets = {
        "danger.orespawn.WormSmall",
        "danger.orespawn.WormMedium",
        "danger.orespawn.WormLarge"
}, remap = false)
public class MixinOreSpawnWorm {

    /** Seven ticks — roughly three re-targets a second. */
    private static final int REFRESH_TICKS = 7;

    private Entity sondplaytweaks$target;
    private int sondplaytweaks$nextRefresh;

    @Redirect(
        method = "func_70636_d",
        at = @At(value = "INVOKE",
                 target = "Lnet/minecraft/world/World;"
                        + "func_72857_a(Ljava/lang/Class;Lnet/minecraft/util/AxisAlignedBB;"
                        + "Lnet/minecraft/entity/Entity;)Lnet/minecraft/entity/Entity;"),
        remap = true)
    private Entity sondplaytweaks$throttledSearch(World world, Class<?> type,
                                                  AxisAlignedBB box, Entity closestTo) {
        if (!Cfg.orespawnWormThrottle) return world.func_72857_a(type, box, closestTo);

        // The client has no use for this answer.
        if (world.field_72995_K) {
            Stats.wormSkippedClient.increment();
            return null;
        }

        Entity self = (Entity) (Object) this;

        if (sondplaytweaks$target != null && sondplaytweaks$target.field_70128_L) {
            sondplaytweaks$target = null;
        }
        if (self.field_70173_aa < sondplaytweaks$nextRefresh) {
            Stats.wormCached.increment();
            return sondplaytweaks$target;
        }

        sondplaytweaks$target = world.func_72857_a(type, box, closestTo);
        sondplaytweaks$nextRefresh = self.field_70173_aa + REFRESH_TICKS;
        Stats.wormScanned.increment();
        return sondplaytweaks$target;
    }
}
