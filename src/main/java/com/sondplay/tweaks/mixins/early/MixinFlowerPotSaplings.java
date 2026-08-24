package com.sondplay.tweaks.mixins.early;

import com.sondplay.tweaks.Cfg;
import net.minecraft.block.Block;
import net.minecraft.block.BlockFlowerPot;
import net.minecraft.block.BlockSapling;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.OreDictionary;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Lets modded saplings go in a flower pot.
 *
 * WHY THEY CANNOT TODAY. The pot's guard is a hardcoded list of seven vanilla blocks, written as one
 * chain of != comparisons in a private method. It names Blocks.sapling, so the six vanilla trees go
 * in; nothing else does, and no mod can add to it because the list is not data, it is code.
 *
 * WHY NOT IFlowerPottable, WHICH IS ALREADY IN USE HERE. That is the right door when there is ONE
 * block to let through and it needs custom drawing — the azalea, see MixinAzaleaPottable. It is the
 * wrong door for this, because it works by implementing an interface on a target class, and there is
 * no single target: the pack has saplings in Twilight Forest, ExtraBiomes, Erebus, Forestry, IC2,
 * Railcraft, Pam's, tropicraft, Extra Utilities, Et Futurum and more. GTNHLib already spends six
 * mixins covering Biomes O' Plenty alone that way. One test that asks the block what it is scales;
 * a mixin per mod does not, and every one of them breaks when that mod updates.
 *
 * HOW A SAPLING IS RECOGNISED. Two signals, both structural, neither a guess about the name:
 *
 *   the block IS-A vanilla BlockSapling                    — covers everything that subclasses it
 *   the block is registered in the ore dictionary as       — covers everything that does not, and it
 *   "treeSapling"                                            is the mod's OWN declaration, not mine
 *
 * Seventeen jars in this pack mention treeSapling, so the second test is doing most of the work. The
 * ore dictionary is read once and cached: this method only runs when somebody right-clicks a pot,
 * but building the set on every click would still be waste.
 *
 * THE RENDER TYPE TEST IS NOT OPTIONAL. renderBlockFlowerpot draws exactly two things: render type 1
 * (crossed squares) and render type 13 (cactus). A plant with any other type goes in, is held, drops
 * correctly — and is drawn as nothing. That is precisely the bug the azalea had before GTNHLib's API
 * was used, and Forestry's sapling is a tile entity with its own renderer, so it is not hypothetical
 * here. Anything that the pot cannot draw is refused rather than swallowed.
 *
 * Metadata needs no handling: TileEntityFlowerPot already stores the item damage, the renderer passes
 * it to getIcon, and getDrops hands it back. Subtyped saplings keep their variant on the way in, on
 * screen, and on the way out.
 *
 * HEAD rather than RETURN so this never has to reason about what the vanilla chain decided. It only
 * ever turns a no into a yes, so overriding the answer early cannot lose one.
 */
@Mixin(BlockFlowerPot.class)
public abstract class MixinFlowerPotSaplings {

    @Inject(
        method = "func_149928_a",
        at = @At("HEAD"),
        cancellable = true,
        require = 0,
        remap = false)
    private void sondplaytweaks$allowModdedSaplings(Block block, int meta,
                                                    CallbackInfoReturnable<Boolean> cir) {
        if (Cfg.flowerPotModdedSaplings && sondplaytweaks$isPottableSapling(block)) {
            cir.setReturnValue(Boolean.TRUE);
        }
    }

    /** Blocks registered as "treeSapling", resolved once. Null until the first pot is clicked. */
    private static java.util.Set<Block> sondplaytweaks$saplings;

    private static boolean sondplaytweaks$isPottableSapling(Block block) {
        if (block == null) return false;

        // O vaso so desenha tipo 1 (cruz) e 13 (cacto). Deixar entrar o que ele nao sabe desenhar
        // produz um vaso com nada dentro, que e pior que recusar.
        if (block.func_149645_b() != 1) return false;

        if (block instanceof BlockSapling) return true;

        java.util.Set<Block> known = sondplaytweaks$saplings;
        if (known == null) {
            known = new java.util.HashSet<Block>();
            for (ItemStack stack : OreDictionary.getOres("treeSapling")) {
                if (stack == null) continue;
                final Block b = Block.func_149634_a(stack.func_77973_b());
                if (b != null && b != Blocks.field_150350_a) known.add(b);
            }
            sondplaytweaks$saplings = known;
        }
        return known.contains(block);
    }
}
