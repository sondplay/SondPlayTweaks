package com.sondplay.tweaks.mixins.late;

import com.sondplay.tweaks.Cfg;
import com.sondplay.tweaks.Stats;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Stops ExtrabiomesXL's water plants from crashing the server on a neighbour they do not own.
 *
 * THE CRASH, verbatim:
 *
 *     java.lang.ArrayIndexOutOfBoundsException: Index 1025 out of bounds for length 16
 *       at extrabiomes.blocks.BlockWaterPlant.canBlockStay
 *       at extrabiomes.module.summa.worldgen.WorldGenEelGrass.generate
 *
 * THE CODE. Every one of the nineteen places this class reads a sub-block does the same thing:
 *
 *     5:  World.func_72805_g(x, y, z)      getBlockMetadata
 *     11: getfield subBlocks : [SubBlock;   an array of length 16
 *     16: aaload                            subBlocks[metadata]
 *
 * Metadata is four bits in vanilla, so indexing a sixteen-slot array with it is safe — in vanilla.
 * Here it came back as 1025.
 *
 * WHAT IS *NOT* THE CAUSE, checked so nobody re-checks it: EndlessIDs' `extraBlockIDBits` and
 * `extendBlockItem` widen the number of **block IDs**, not the width of metadata — its own config
 * text says so ("The vanilla default is 4k block IDs ... increase when running out of BLOCK IDs").
 * Turning those down would not fix this, and would break a pack that needs IDs past 4096. So this
 * is not an ID conflict and there is no config that repairs it.
 *
 * The true origin of a 1025 where a nibble belongs is still unknown. It is reachable only from
 * worldgen — the eel grass generator probing a position it does not own — which is why it took
 * flying across a dimension at speed to hit it.
 *
 * The guard below is correct regardless of the cause: an index outside a sixteen-slot array is
 * never a valid answer, whatever produced it.
 *
 * THE FIX. Clamp the value this class reads. Anything outside the array becomes 0, which is the
 * slot that always exists, and the caller then answers "no, a water plant cannot stay here" — the
 * correct answer for a position occupied by somebody else's block.
 *
 * WHY REDIRECT getBlockMetadata AND NOT canBlockStay. The same read feeds nineteen call sites in
 * this class: icon lookup, drops, placement, bounding box. Guarding the one method in the crash
 * would leave the other eighteen able to crash later on a different path. Redirecting the read
 * covers all of them with one injection.
 *
 * WHY THIS CANNOT BREAK THE MOD'S OWN BLOCKS. An ExtrabiomesXL water plant only ever stores
 * metadata 0..15, so for its own blocks this returns exactly what it returned before.
 */
@Mixin(targets = "extrabiomes.blocks.BlockWaterPlant", remap = false)
public class MixinExtraBiomesWaterPlant {

    /** `subBlocks` is allocated with sixteen slots. */
    private static final int SLOTS = 16;

    @Redirect(
        method = "*",
        require = 0,
        at = @At(value = "INVOKE",
                 target = "Lnet/minecraft/world/World;func_72805_g(III)I"))
    private int sondplaytweaks$clampMeta(World world, int x, int y, int z) {
        int meta = world.func_72805_g(x, y, z);
        if (!Cfg.extrabiomesMetaGuard || (meta >= 0 && meta < SLOTS)) return meta;

        Stats.ebxlMetaClamped.increment();
        return 0;
    }
}
