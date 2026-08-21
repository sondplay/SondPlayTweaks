package com.sondplay.tweaks.mixins.late;

import com.sondplay.tweaks.Cfg;
import com.sondplay.tweaks.Stats;
import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Stops LootGames' dungeon placement from generating chunks while probing for the surface.
 *
 * THE BUG. `StructureGenerator.setSurfaceLevel` walks downward calling `World.getBlock` until it
 * finds something it considers ground. There is no check that the column it is probing belongs to
 * a chunk that exists, and `getBlock` generates the chunk when it does not.
 *
 * The structure itself is small — this is not a case of a large build legitimately spanning
 * chunks. It is a probe reaching past the border of what has been generated.
 *
 * THE FIX. Report air for a column whose chunk does not exist. The surface scan then finds no
 * valid ground there and the placement is abandoned, which is the correct outcome: a dungeon
 * should not be sited against terrain that has not been decided yet.
 *
 * WHY THIS IS SAFE. Rejecting a site is already a normal outcome of this method — it rejects
 * water, it rejects invalid materials. This adds one more reason to reject, and the site was never
 * validly evaluable in the first place.
 */
@Mixin(targets = "eu.usrv.legacylootgames.StructureGenerator", remap = false)
public class MixinLootGamesStructure {

    @Redirect(
        method = "setSurfaceLevel",
        at = @At(value = "INVOKE",
                 target = "Lnet/minecraft/world/World;func_147439_a(III)Lnet/minecraft/block/Block;"))
    private Block sondplaytweaks$dontGenerateChunkToProbeSurface(World world, int x, int y, int z) {
        if (Cfg.worldgenCascadeFixes && !world.func_72899_e(x, y, z)) {   // blockExists
            Stats.cascadeBlocked.increment();
            return Blocks.field_150350_a;   // air — not valid ground, scan moves on
        }
        return world.func_147439_a(x, y, z);
    }
}
