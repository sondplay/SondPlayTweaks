package com.sondplay.tweaks.mixins.late;

import com.sondplay.tweaks.Cfg;
import com.sondplay.tweaks.Stats;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Fixes a double bit-shift that made Tropicraft's flower generator load a chunk kilometres away.
 *
 * THE BUG. `WorldGenTallFlower.generate` opens with:
 *
 *     int chunkX = x >> 4;                                   // block -> chunk. correct.
 *     int chunkZ = z >> 4;
 *     Chunk c = worldObj.getChunkFromChunkCoords(chunkX >> 4, chunkZ >> 4);   // shifted AGAIN
 *     if (!c.isChunkLoaded) return false;
 *
 * Two mistakes in the same statement.
 *
 * The shift is applied twice, so a chunk coordinate is shifted as though it were a block
 * coordinate. The result is a chunk sixteen times closer to the origin than the one intended. The
 * cascade log proves it exactly — every Tropicraft entry reads like
 *
 *     loaded a new chunk [2, 3] while populating chunk [39, 59]
 *
 * and 39 >> 4 is 2, 59 >> 4 is 3. The generator was reaching 37 chunks away.
 *
 * And `getChunkFromChunkCoords` is the wrong call for the question being asked. It **generates**
 * the chunk when it is absent, so a defensive "is this loaded?" check causes the very load it was
 * written to avoid. The class even has an `isWithinChunkBounds` helper that goes unused here.
 *
 * THE FIX. Redirect the lookup to the chunk the code meant to ask about. Mixin hands the target
 * method's own arguments to the handler, so the un-shifted coordinates are available.
 *
 * WHY THIS IS SAFE. The chunk being populated is loaded by definition, so asking for the correct
 * one loads nothing. The flower still generates where it was always meant to. What disappears is
 * the generation of an unrelated chunk 37 chunks away, which was never intended by anyone.
 */
@Mixin(targets = "net.tropicraft.world.worldgen.WorldGenTallFlower", remap = false)
public class MixinTropicraftTallFlower {

    @Redirect(
        method = "generate",
        at = @At(value = "INVOKE",
                 target = "Lnet/minecraft/world/World;func_72964_e(II)Lnet/minecraft/world/chunk/Chunk;"))
    private Chunk sondplaytweaks$undoDoubleShift(World world, int shiftedTwiceX, int shiftedTwiceZ,
                                                 int x, int y, int z) {
        if (!Cfg.worldgenCascadeFixes) {
            return world.func_72964_e(shiftedTwiceX, shiftedTwiceZ);
        }
        int chunkX = x >> 4;
        int chunkZ = z >> 4;
        if (chunkX != shiftedTwiceX || chunkZ != shiftedTwiceZ) {
            Stats.cascadeBlocked.increment();
        }
        return world.func_72964_e(chunkX, chunkZ);
    }
}
