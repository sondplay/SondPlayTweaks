package com.sondplay.tweaks.mixins.late;

import com.sondplay.tweaks.Cfg;
import com.sondplay.tweaks.Stats;
import net.minecraft.world.World;
import net.minecraft.world.gen.feature.WorldGenHellLava;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.Random;

/**
 * Restores the +8 populate offset on the one Biomes O' Plenty Nether generator that lost it.
 *
 * THE BUG. During `populate`, only the 2x2 block of chunks around the one being populated is
 * guaranteed loaded. A feature placed at the chunk's *corner* reaches into a neighbour that may not
 * exist, and touching it generates it — mid-population. That is cascading worldgen. The offset that
 * keeps a feature's radius inside the guaranteed area is +8 on X and Z.
 *
 * WHERE THAT +8 LIVES IS PER-GENERATOR, AND IT IS NOT A CONVENTION. Read the first instructions of
 * the generator's `generate` before touching a call site:
 *
 *     WorldGenHellLava     no adjustment          -> the caller must add +8
 *     WorldGenMinable      x+8 and z+8 internally -> the caller must add nothing
 *
 * `ChunkProviderBOPHell.populate` makes eight generator calls, and exactly one is wrong: the second
 * `WorldGenHellLava` (bytecode offset 1059, java line 572, which the cascade log names). The first
 * one carries its offset. The `WorldGenMinable` quartz call has no offset at the call site and is
 * *correct that way* — vanilla's own `ChunkProviderHell` passes the same bare coordinates for the
 * same reason, and ArchaicFix, which patches this exact family of bugs in vanilla, likewise
 * redirects only `WorldGenHellLava`.
 *
 * This was learned the expensive way: an earlier build also offset the quartz call, which took it
 * to +16, pushed the vein out of the chunk, and *created* a cascade at java line 564 that had not
 * existed before. BoP's share of cascade events went from 980 to 1260. See CONTRIBUTING.md.
 *
 * Measured before that mistake: 980 of 2890 cascade events in this pack came from this method,
 * 33.9% of the total and the single largest source across every dimension.
 *
 * WHY THIS IS SAFE. The lava still generates, in the same chunk, from the same random seed. It
 * lands eight blocks toward the centre, which is where vanilla would have put it.
 *
 * VERSION NOTE. Checked against BoP 2.1.0.2310 as well: that build's `ChunkProviderBOPHell` is
 * byte-identical to 2308 apart from constant-pool ordering, so updating the mod does not fix this.
 */
@Mixin(targets = "biomesoplenty.common.world.ChunkProviderBOPHell", remap = false)
public class MixinBoPHellPopulate {

    private static final int OFFSET = 8;

    @Redirect(
        method = "func_73153_a",
        at = @At(value = "INVOKE", ordinal = 1,
                 target = "Lnet/minecraft/world/gen/feature/WorldGenHellLava;"
                        + "func_76484_a(Lnet/minecraft/world/World;Ljava/util/Random;III)Z"))
    private boolean sondplaytweaks$offsetLava(WorldGenHellLava self, World world, Random rand,
                                              int x, int y, int z) {
        if (!Cfg.worldgenCascadeFixes) return self.func_76484_a(world, rand, x, y, z);
        Stats.cascadeBlocked.increment();
        return self.func_76484_a(world, rand, x + OFFSET, y, z + OFFSET);
    }
}
