package com.sondplay.tweaks.mixins.late;

import com.sondplay.tweaks.Cfg;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * Changes how many times Et Futurum tries to place cave vines in each chunk.
 *
 * WHAT THE MOD DOES. In EtFuturumWorldGenerator.generate, after the overworld check, it throws
 * twenty darts at the column:
 *
 *     for (int i = 0; i < 20; i++)
 *         caveVineGen.generate(world, rand,
 *             x + rand.nextInt(10) - rand.nextInt(10),
 *             rand.nextInt(128),
 *             z + rand.nextInt(10) - rand.nextInt(10));
 *
 * and each dart only lands if the spot is air, the sky light there is 3 or less, and the block above
 * has a solid underside for the vine to hang from. Most of Y 0..127 is solid stone, so most darts
 * miss before the first test. That is why twenty reads generous and plays rare: the real rate is not
 * this number, it is how much open cave sits under the chunk.
 *
 * Raising it raises the odds, not the yield — a chunk with no caves under it still grows nothing, no
 * matter how many darts are thrown at it. Et Futurum exposes no setting for this; enableGlowBerries
 * is the only switch it has.
 *
 * There is exactly one 20 in the whole class, so the constant needs no ordinal to be unambiguous.
 *
 * NEUTRAL BY DEFAULT. caveVineAttempts starts at 20, which is the mod's own number, so this changes
 * nothing until someone asks it to. And like all worldgen it reaches new chunks only — ground that
 * is already explored keeps whatever it was born with.
 */
@Mixin(targets = "ganymedes01.etfuturum.world.EtFuturumWorldGenerator", remap = false)
public abstract class MixinCaveVineAttempts {

    @ModifyConstant(
        method = "generate",
        constant = @Constant(intValue = 20),
        require = 0,
        remap = false)
    private int sondplaytweaks$tentativas(int doMod) {
        int pedido = Cfg.caveVineAttempts;
        return pedido > 0 ? pedido : doMod;
    }
}
