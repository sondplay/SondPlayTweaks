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
 * Gives the OreSpawn worms a target cache, one slot per thing they look for, and stops them
 * searching on the client at all.
 *
 * WHAT THEY DO. `WormSmall`, `WormMedium` and `WormLarge` call
 * `World.findNearestEntityWithinAABB` over a 16-block cube -- three chunks of entity list -- with no
 * cooldown, in two different methods, on every tick:
 *
 *     WormSmall    onLivingUpdate 1, updateAITasks 1
 *     WormMedium   onLivingUpdate 2, updateAITasks 2
 *     WormLarge    onLivingUpdate 2, updateAITasks 2
 *
 * and a Big Worm spawns twenty Small and twenty Medium worms once, so a single nest is roughly
 * eighty of these searches per tick. Measured on 22/08/26 with 150 Large Worms in an empty world:
 * 2.07 ms per worm per tick, the most expensive single entity out of 806 measured.
 *
 * THE PAIR IS NOT ONE QUESTION ASKED TWICE. Where there are two, they ask for different classes:
 *
 *     Entity smaller = findNearest(WormMedium.class, box, this);
 *     if (smaller == null)
 *         Entity player = findNearest(EntityPlayer.class, box, this);
 *
 * A cache with one slot answers the second call with the first call's result. It is worse than it
 * sounds: the second call only runs when the first returned null, so a single-slot cache hands it
 * that null every time and the worm never sees a player at all through this path. The first version
 * of this patch had exactly that bug, and it hid behind the other half of the same problem -- the
 * worms went on finding players through updateAITasks, which was not patched.
 *
 * So the cache is keyed on the class asked for. Four slots, matched by identity; three are ever
 * used. The player slot can only ever hold a player, which also means the checkcast the mod does on
 * the result cannot be handed the wrong kind of entity.
 *
 * THE OTHER TWO PARTS.
 *
 * The client never needs the answer: the target only feeds server-side movement decisions, and the
 * client interpolates position from packets regardless. So on the client the search returns null
 * without touching an entity list.
 *
 * On the server the result is held for seven ticks. A worm reconsidering three times a second
 * instead of twenty is not a worm that behaves differently -- vanilla's own attack AI recomputes on
 * a similar cadence -- but it is one that costs a fifteenth as much.
 *
 * WHY @Redirect AND NOT A CANCEL. Both methods do far more than search: onLivingUpdate moves the
 * worm, ages it and handles its segments, and updateAITasks is where a Big Worm decides to spawn its
 * brood. Cancelling either would break the entity. Only the search is replaced.
 *
 * WHY THE CACHE CANNOT HOLD A CORPSE. A dead target is discarded on read, which costs one field
 * check and keeps the worm from chasing something that is not there.
 */
@Mixin(targets = {
        "danger.orespawn.WormSmall",
        "danger.orespawn.WormMedium",
        "danger.orespawn.WormLarge"
}, remap = false)
public class MixinOreSpawnWorm {

    /** Seven ticks — roughly three re-targets a second. */
    private static final int REFRESH_TICKS = 7;

    /** Four is two more than any of the three worms needs; nothing is ever evicted. */
    private static final int SLOTS = 4;

    private Class<?>[] sondplaytweaks$asked;
    private Entity[] sondplaytweaks$found;
    private int[] sondplaytweaks$due;

    @Redirect(
        method = {"func_70636_d", "func_70619_bc"},
        at = @At(value = "INVOKE",
                 target = "Lnet/minecraft/world/World;"
                        + "func_72857_a(Ljava/lang/Class;Lnet/minecraft/util/AxisAlignedBB;"
                        + "Lnet/minecraft/entity/Entity;)Lnet/minecraft/entity/Entity;"),
        require = 0,
        remap = true)
    private Entity sondplaytweaks$throttledSearch(World world, Class<?> type,
                                                  AxisAlignedBB box, Entity closestTo) {
        if (!Cfg.orespawnWormThrottle) return world.func_72857_a(type, box, closestTo);

        // The client has no use for this answer.
        if (world.field_72995_K) {
            Stats.wormSkippedClient.increment();
            return null;
        }

        if (sondplaytweaks$asked == null) {
            sondplaytweaks$asked = new Class<?>[SLOTS];
            sondplaytweaks$found = new Entity[SLOTS];
            sondplaytweaks$due = new int[SLOTS];
        }

        int slot = -1;
        for (int i = 0; i < SLOTS; i++) {
            if (sondplaytweaks$asked[i] == type) { slot = i; break; }
            if (sondplaytweaks$asked[i] == null && slot < 0) slot = i;
        }
        if (slot < 0) slot = 0;                       // nao acontece com tres classes; nao mente se acontecer

        if (sondplaytweaks$found[slot] != null && sondplaytweaks$found[slot].field_70128_L) {
            sondplaytweaks$found[slot] = null;
        }

        final Entity self = (Entity) (Object) this;
        if (sondplaytweaks$asked[slot] == type && self.field_70173_aa < sondplaytweaks$due[slot]) {
            Stats.wormCached.increment();
            return sondplaytweaks$found[slot];
        }

        sondplaytweaks$asked[slot] = type;
        sondplaytweaks$found[slot] = world.func_72857_a(type, box, closestTo);
        sondplaytweaks$due[slot] = self.field_70173_aa + REFRESH_TICKS;
        Stats.wormScanned.increment();
        return sondplaytweaks$found[slot];
    }
}
