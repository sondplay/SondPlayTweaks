package com.sondplay.tweaks.mixins.late;

import codechicken.multipart.TMultiPart;
import codechicken.multipart.TileMultipart;
import com.rwtema.extrautils.multipart.microblock.IWall;
import com.sondplay.tweaks.Cfg;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Lets an Et Futurum lantern sit on an Extra Utilities wall, the way it already sits on a vanilla
 * one.
 *
 * WHY IT DOES NOT ALREADY. Extra Utilities does not add wall BLOCKS. Its walls are ForgeMultipart
 * microblocks — PartWall implements IWall, and what actually occupies the coordinate is
 * ForgeMultipart's block with a TileMultipart holding the part. So every test the lantern runs
 * comes back no:
 *
 *     canPlaceBelow  ->  block.canPlaceTorchOnTop(...) || doesBlockHaveSolidTopSurface(...)
 *
 * A wall-shaped microblock reports neither. The vanilla cobblestone wall passes the first one,
 * which is why that one works and the identical-looking Extra Utilities wall does not.
 *
 * WHAT THIS ADDS. One more way to say yes, asked only after the mod's own tests have already said
 * no: if the block below holds a multipart and any part of it is an IWall, the lantern may stand on
 * it. Nothing else changes — the same method, the same callers, one extra accepted support.
 *
 * WHY IWall AND NOT "ANY MULTIPART". A microblock can be a thin cover, a hollow panel or a cable,
 * and standing a lantern on those is not the same promise. IWall is Extra Utilities' own marker for
 * the shape that behaves like a wall, so this follows the mod's judgement rather than inventing one.
 *
 * Requested only when all three mods are present (see LateMixins), because it names classes from
 * two of them.
 */
@Mixin(targets = "ganymedes01.etfuturum.blocks.BlockLantern", remap = false)
public abstract class MixinLanternOnMultipartWall {

    @Inject(method = "canPlaceBelow", at = @At("RETURN"), cancellable = true, require = 0, remap = false)
    private void sondplaytweaks$aceitaWallDeMicrobloco(World world, int x, int y, int z,
                                                       CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()) return;          // o mod ja aceitou; nao ha o que acrescentar
        if (!Cfg.lanternOnModdedWalls) return;
        if (sondplaytweaks$temWall(world, x, y - 1, z)) cir.setReturnValue(Boolean.TRUE);
    }

    private static boolean sondplaytweaks$temWall(World world, int x, int y, int z) {
        TileEntity te = world.func_147438_o(x, y, z);
        if (!(te instanceof TileMultipart)) return false;
        for (TMultiPart parte : ((TileMultipart) te).jPartList()) {
            if (parte instanceof IWall) return true;
        }
        return false;
    }
}
