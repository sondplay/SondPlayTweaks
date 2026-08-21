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
 * Stops the OreSpawn ore tree from generating a neighbouring chunk while it decides where to grow.
 *
 * MEASURED, NOT GUESSED. Over one session with cascade logging on, this pack produced 3540
 * cascading-worldgen events. The single biggest source, by a wide margin:
 *
 *     1468   ItemMagicApple.isBoringBlock      41% of every cascade in the world
 *      387   OreSpawnMain.setBlockFast
 *      517   WorldGenLakesMeta (MFR, two call sites)
 *      188   ItemAppleSeed.makeTree
 *
 * and 2751 of the 3540 were in Dimension-Utopia, which is where those trees live.
 *
 * WHAT IT IS DOING. `isBoringBlock` asks "is the block here something I may overwrite" — tall
 * grass, cactus, a flower — by calling `World.getBlock`. During populate, a `getBlock` aimed at a
 * chunk that does not exist yet *generates that chunk*, right there, in the middle of generating
 * the current one. The ore tree is enormous, so it asks this question well outside its own chunk.
 *
 * THE FIX. If the position belongs to a chunk that is not loaded, answer without generating it.
 *
 * WHICH ANSWER, AND THE MISTAKE THAT COST A SESSION. The first version of this returned stone,
 * reasoning that stone is solid and therefore the safe, conservative answer. It is the exact
 * opposite. Read what the method actually does:
 *
 *      tall grass / cactus / flower / leaves / snow / strawberry / apple leaves  -> true
 *      isAirBlock                                                               -> true
 *      block object is null                                                     -> true
 *      anything else                                                            -> FALSE
 *
 * "Boring" means *replaceable*. Stone is not on that list, so it lands on the final `false` and
 * every caller reads it as "do not build here". `isBoringBlock` is asked seventeen times per tree
 * from make_branch, MakeCirclularBranch, MakeRoundBranch and growVines, so answering stone did not
 * clip a tree at the seam — it aborted the branch, and often the tree. In game that showed up as
 * trees becoming scarce and the ones that survived coming out in pieces.
 *
 * Air is the honest answer, not merely the convenient one. These probes happen at trunk and branch
 * height in a chunk that has not been generated; had it been generated, the overwhelmingly likely
 * content at that height is air. Returning air approximates the real answer, where stone inverted
 * it systematically.
 *
 * WHAT IT COSTS. A branch may now be written into a chunk that is not loaded, and that write can be
 * dropped. That is why the `+8` centring on the call site matters — it is what keeps the tree
 * inside its own chunk in the first place. This guard is the second line, not the first.
 *
 * `isBoringBaseBlock` gets the same treatment — it is the same question asked about the block
 * underneath, and it appears in the log for the same reason.
 */
@Mixin(targets = "danger.orespawn.ItemMagicApple", remap = false)
public class MixinOreSpawnTreeProbe {

    @Redirect(
        method = {"isBoringBlock", "isBoringBaseBlock"},
        require = 0,
        at = @At(value = "INVOKE",
                 target = "Lnet/minecraft/world/World;func_147439_a(III)Lnet/minecraft/block/Block;"))
    private Block sondplaytweaks$dontGenerateToLook(World world, int x, int y, int z) {
        if (!Cfg.worldgenCascadeFixes) return world.func_147439_a(x, y, z);

        // blockExists: true only when the chunk is already in memory. Asking anything else about a
        // position outside it is what triggers the generation.
        if (!world.func_72899_e(x, y, z)) {
            Stats.cascadeBlocked.increment();
            // Air is on the mod's "boring" list, so the tree keeps building instead of aborting
            // the branch. Returning stone here is what made the trees vanish — see the note above.
            return Blocks.field_150350_a;
        }
        return world.func_147439_a(x, y, z);
    }

    /**
     * The second probe in the same method, and the reason this mixin needed a second pass.
     *
     * `isBoringBlock` does not stop at the whitelist. When the block matches nothing on it, the
     * method falls through to `World.isAirBlock` — a *different* World method, with its own
     * `getBlock` inside it, which the redirect above does not cover:
     *
     *      114: World.func_147437_c   <- isAirBlock, unguarded
     *      131: block == null         -> true
     *      141: otherwise             -> false
     *
     * While the guard above answered stone, this was almost never reached: stone aborted the branch
     * immediately, so few probes got this far. Answering air fixed the trees and, in the same
     * motion, sent every one of those probes down to this line. The count went from zero to 1084 in
     * a single session, back to first place overall — not a regression in the fix, an unguarded path
     * the fix finally exposed.
     *
     * Answering `true` here is the only answer consistent with the one above: we already said the
     * block is air, so of course isAirBlock is true. Saying anything else would make the method
     * contradict itself.
     */
    @Redirect(
        method = {"isBoringBlock", "isBoringBaseBlock"},
        require = 0,
        at = @At(value = "INVOKE",
                 target = "Lnet/minecraft/world/World;func_147437_c(III)Z"))
    private boolean sondplaytweaks$airWithoutGenerating(World world, int x, int y, int z) {
        if (!Cfg.worldgenCascadeFixes) return world.func_147437_c(x, y, z);

        if (!world.func_72899_e(x, y, z)) {
            Stats.cascadeBlocked.increment();
            return true;
        }
        return world.func_147437_c(x, y, z);
    }
}
