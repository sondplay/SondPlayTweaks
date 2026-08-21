package com.sondplay.tweaks.mixins.late;

import com.sondplay.tweaks.Cfg;
import com.sondplay.tweaks.Stats;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Random;

/**
 * Measures ExtrabiomesXL leaf decay. Changes nothing.
 *
 * WHY MEASURE BEFORE FIXING. `BlockLeafEbxl.updateTick` is the largest single block tick in this
 * pack — 2.85 ms/tick in one profile, 2.43% of the server thread in another, 57% of all block-tick
 * time, and it appears at the top in every profile taken so far regardless of dimension.
 *
 * The cause is known and it is *not* the OreSpawn bug. This mod copied vanilla's algorithm
 * faithfully, gate and flood fill and all, and changed one number:
 *
 *     vanilla        radius 4   ->  9x9x9   =   729 positions
 *     ExtrabiomesXL  radius 8   -> 17x17x17 = 4913 positions
 *
 * That is not carelessness. Their redwoods are tall enough that radius 4 would make the canopy
 * decay on its own — the exact failure OreSpawn has. The bigger radius is the fix for a real
 * problem, and shrinking it would break their trees.
 *
 * So the obvious optimisation is an early exit: a leaf touching a log is sustained under any rule,
 * so the flood fill can be skipped entirely for it. Whether that is worth building depends on a
 * number nobody has: **what fraction of decaying leaves are adjacent to a log?** In a redwood
 * canopy it could be most of them or almost none.
 *
 * This counts two things and does nothing else:
 *
 *     ticks   how often the method is entered at all
 *     scans   how often it passes vanilla's "needs check" gate and runs the 4913-position fill
 *
 * A high tick count with few scans means the gate is doing its job and the cost is spread thin —
 * an early exit would buy little. A high scan count means the fill is running constantly and the
 * early exit is worth the build.
 */
@Mixin(targets = "extrabiomes.blocks.BlockLeafEbxl", remap = false)
public class MixinExtraBiomesLeafProbe {

    @Inject(method = "func_149674_a", at = @At("HEAD"))
    private void sondplaytweaks$measure(World world, int x, int y, int z, Random rand,
                                        CallbackInfo ci) {
        if (!Cfg.extrabiomesLeafProbe) return;
        Stats.ebxlLeafTicks.increment();

        // Vanilla's gate, read without touching anything: bit 3 means "a neighbour was broken,
        // re-check me", bit 2 means "placed by a player, never decay". Only the first combination
        // goes on to run the flood fill.
        int meta = world.func_72805_g(x, y, z);
        if ((meta & 8) != 0 && (meta & 4) == 0) {
            Stats.ebxlLeafScans.increment();
        }
    }
}
