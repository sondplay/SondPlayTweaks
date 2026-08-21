package com.sondplay.tweaks.mixins.late;

import com.sondplay.tweaks.Cfg;
import com.sondplay.tweaks.Stats;
import net.minecraft.entity.Entity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.Collections;
import java.util.List;

/**
 * Stops the OreSpawn boss heads from sweeping a 64-block cube every single tick.
 *
 * WHAT THEY DO. `KingHead`, `QueenHead` and `GodzillaHead` are the separate head entities of The
 * King, The Queen and Godzilla. Every tick, on the server branch of `onUpdate`, each one runs:
 *
 *     world.getEntitiesWithinAABB(TheKing.class, boundingBox.expand(32, 32, 32))
 *
 * and then does nothing with the list except copy the parent's position, rotation, motion and
 * health, or call setDead if it came back empty. A 64x64x64 box spans 5x5 chunks, and the lookup
 * walks sixteen entity slices per chunk.
 *
 * THE FIX. The answer to "which King is my parent" does not change from tick to tick, so it is
 * cached. The cache is refreshed when it expires, when the remembered parent has died, or when it
 * came back empty — so the setDead path still fires within half a second of the boss dying.
 *
 * WHY NOT CANCEL THE WHOLE UPDATE. The head still has to follow its parent every tick; that is its
 * entire job. Only the *search* is redundant, so only the search is redirected.
 *
 * WHY THIS IS SAFE. On a miss it calls the original method and behaves exactly as before. The one
 * observable difference is that a head can outlive its parent by up to ten ticks, which is the same
 * order as the death animation it plays anyway.
 */
@Mixin(targets = {
        "danger.orespawn.KingHead",
        "danger.orespawn.QueenHead",
        "danger.orespawn.GodzillaHead"
}, remap = false)
public class MixinOreSpawnBossHead {

    /** Half a second. Long enough to matter, short enough that setDead still looks immediate. */
    private static final int REFRESH_TICKS = 10;

    private List<?> sondplaytweaks$cached;
    private int sondplaytweaks$nextRefresh;

    @SuppressWarnings("unchecked")
    @Redirect(
        method = "func_70071_h_",
        at = @At(value = "INVOKE",
                 target = "Lnet/minecraft/world/World;"
                        + "func_72872_a(Ljava/lang/Class;Lnet/minecraft/util/AxisAlignedBB;)Ljava/util/List;"),
        remap = true)
    private List<?> sondplaytweaks$cachedParent(World world, Class<?> type, AxisAlignedBB box) {
        if (!Cfg.orespawnBossHeadCache) return world.func_72872_a(type, box);

        Entity self = (Entity) (Object) this;
        boolean stale = sondplaytweaks$cached == null
                || sondplaytweaks$cached.isEmpty()
                || self.field_70173_aa >= sondplaytweaks$nextRefresh;

        // A remembered parent that has since died has to be noticed, or the head never despawns.
        if (!stale) {
            Object first = sondplaytweaks$cached.get(0);
            if (!(first instanceof Entity) || ((Entity) first).field_70128_L) stale = true;
        }

        if (stale) {
            sondplaytweaks$cached = world.func_72872_a(type, box);
            sondplaytweaks$nextRefresh = self.field_70173_aa + REFRESH_TICKS;
            Stats.bossHeadScanned.increment();
        } else {
            Stats.bossHeadCached.increment();
        }

        return sondplaytweaks$cached == null ? Collections.emptyList() : sondplaytweaks$cached;
    }
}
