package com.sondplay.tweaks.mixins.late;

import com.sondplay.tweaks.Cfg;
import com.sondplay.tweaks.Stats;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

/**
 * Restores the +8 populate offset on the two MineFactory Reloaded generators that lost it.
 *
 * THE BUG. Same shape as the Biomes O' Plenty Nether one. `generateFeature` makes four generator
 * calls and offsets only some of them:
 *
 *     ordinal 0   WorldGenLakesMeta    +8 present
 *     ordinal 1   WorldGenLakesMeta    +8 present
 *     ordinal 2   WorldGenLakesMeta    no offset
 *     ordinal 0   WorldGenRubberTree   no offset
 *
 * A lake is roughly 16 by 16 around its centre. Placed from the chunk's corner it reaches eight
 * blocks into the chunk *behind*, which is outside the 2x2 area guaranteed loaded during populate.
 * Touching it generates it. The cascade log names `WorldGenLakesMeta` lines 29 and 91 — the block
 * reads inside the lake generator — 128 times, and `WorldGenRubberTree.growTree` a further 20.
 *
 * THE FIX. Add the missing 8 at those two call sites, addressed by ordinal so the two lakes that
 * already carry the offset are untouched.
 *
 * WHY @ModifyArgs AND NOT @Redirect. A @Redirect handler must declare the *exact* owner type of
 * the call it replaces — `WorldGenLakesMeta`, not its supertype. That class belongs to the mod and
 * is not on this project's compile classpath, and naming the supertype fails at apply time:
 *
 *     InvalidInjectionException: Found unexpected argument type
 *     net.minecraft.world.gen.feature.WorldGenerator at index 0,
 *     expected powercrystals.minefactoryreloaded.world.WorldGenLakesMeta
 *
 * @ModifyArgs takes only an `Args` box, so it never names the owner and compiles against nothing
 * belonging to the target mod. Argument order is (World, Random, x, y, z), so x is index 2 and z
 * is index 4.
 *
 * The mega and sacred-spring rubber trees live in their own methods and are not touched: they are
 * rare special placements rather than per-chunk decoration, and they never appear in the cascade
 * log.
 *
 * WHY THIS IS SAFE. The feature still generates, in the same chunk, from the same seed, eight
 * blocks nearer the centre — which is where vanilla puts its own.
 */
@Mixin(targets = "powercrystals.minefactoryreloaded.world.MineFactoryReloadedWorldGen", remap = false)
public class MixinMFRWorldGen {

    private static final int OFFSET = 8;

    private static void sondplaytweaks$shiftToChunkCentre(Args args) {
        args.set(2, ((Integer) args.get(2)) + OFFSET);   // x
        args.set(4, ((Integer) args.get(4)) + OFFSET);   // z
        Stats.cascadeBlocked.increment();
    }

    @ModifyArgs(
        method = "generateFeature",
        at = @At(value = "INVOKE", ordinal = 2,
                 target = "Lpowercrystals/minefactoryreloaded/world/WorldGenLakesMeta;"
                        + "func_76484_a(Lnet/minecraft/world/World;Ljava/util/Random;III)Z"))
    private void sondplaytweaks$offsetLake(Args args) {
        if (Cfg.worldgenCascadeFixes) sondplaytweaks$shiftToChunkCentre(args);
    }

    @ModifyArgs(
        method = "generateFeature",
        at = @At(value = "INVOKE", ordinal = 0,
                 target = "Lpowercrystals/minefactoryreloaded/world/WorldGenRubberTree;"
                        + "func_76484_a(Lnet/minecraft/world/World;Ljava/util/Random;III)Z"))
    private void sondplaytweaks$offsetRubberTree(Args args) {
        if (Cfg.worldgenCascadeFixes) sondplaytweaks$shiftToChunkCentre(args);
    }
}
