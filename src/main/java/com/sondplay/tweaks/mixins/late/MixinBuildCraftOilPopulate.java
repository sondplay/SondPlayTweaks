package com.sondplay.tweaks.mixins.late;

import com.sondplay.tweaks.Cfg;
import com.sondplay.tweaks.Stats;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Stops BuildCraft's oil generator from generating neighbouring chunks while looking for oil.
 *
 * THE BUG.
 *
 *     private boolean isOil(World world, int x, int y, int z) {
 *         return world.getBlock(x, y, z) == BuildCraftEnergy.blockOil;
 *     }
 *
 * `getBlock` on a coordinate whose chunk is not loaded **generates that chunk**. `isOil` is called
 * from `isOilAdjacent` and `isOilSurrounded`, which sweep the edge of a forming oil lake — so
 * sweeping past the chunk border generates the neighbour, mid-population. That is cascading
 * worldgen, and it accounted for 99 of the 2890 events measured in this pack.
 *
 * THE FIX. Answer "no oil there" when the chunk does not exist, without touching the world.
 * `World.blockExists` is the read that does not load.
 *
 * WHY THIS IS SAFE. A chunk that has not generated yet has no oil in it — there is nothing to
 * find. The only behavioural difference is that a lake stops at the border of ungenerated terrain
 * instead of merging with oil that does not exist yet, and that border moves as the world fills
 * in. Nothing a player can observe.
 */
@Mixin(targets = "buildcraft.energy.worldgen.OilPopulate", remap = false)
public class MixinBuildCraftOilPopulate {

    @Inject(method = "isOil", at = @At("HEAD"), cancellable = true)
    private void sondplaytweaks$dontGenerateChunkToLookForOil(World world, int x, int y, int z,
                                                              CallbackInfoReturnable<Boolean> cir) {
        if (!Cfg.worldgenCascadeFixes) return;
        if (!world.func_72899_e(x, y, z)) {   // blockExists — does not load
            Stats.cascadeBlocked.increment();
            cir.setReturnValue(false);
        }
    }
}
