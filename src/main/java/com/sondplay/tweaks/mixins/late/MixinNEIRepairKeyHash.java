package com.sondplay.tweaks.mixins.late;

import com.sondplay.tweaks.Cfg;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Gives NEI's repair cache key a hash that matches its own idea of equality, which is the whole of
 * the memory leak.
 *
 * WHAT IS WRONG. ItemStackKey.hashCode returns stack.getItem().hashCode() and nothing else, while
 * its equals compares item, damage AND nbt. Every distinct stack of one Item therefore hashes to
 * one bucket, and the bucket cannot be treeified because ItemStackKey is not Comparable — so the
 * map degrades to a linear scan in which every comparison walks NBT. Inserting N stacks of a single
 * Item costs N(N-1)/2 comparisons.
 *
 * MEASURED IN THE PACK THIS WAS WRITTEN FOR: 135,386 stacks over 11,004 Items, and 2,374,354,723
 * comparisons before a single repair recipe is considered. ForgeMicroblock's one `microblock` Item
 * carries 62,904 of those stacks and 83% of the cost by itself; adding Extra Utilities microblocks,
 * BuildCraft facades and AE2 facades reaches 99.4%.
 *
 * THAT IS WHY THE SAME NEI IS FINE IN ONE PACK AND UNPLAYABLE IN ANOTHER. The cost is not how many
 * items exist, it is how lopsidedly they are spread across Items. One mod shipping a single Item
 * with sixty thousand subtypes outweighs a hundred mods shipping one item each.
 *
 * NONE OF IT IS RECIPE WORK. getRepairRecipe returns null on its first line for anything that is
 * not damageable, and a microblock is not damageable. Every one of those two billion comparisons is
 * spent deciding which bucket entry a key belongs to.
 *
 * WHY THE DAMAGE MAY GO IN THE HASH, AND ONLY SOMETIMES. NEIServerUtils.areStacksSameTypeWithNBT
 * compares damage only when the stack is NOT damageable — for a tool, a half-used one equals a
 * fresh one. Hashing damage unconditionally would therefore break the contract for tools, so it is
 * included on exactly the same condition equals uses.
 *
 * NBT IS DELIBERATELY LEFT OUT. Equality there goes through NBTHelper.matchTag, which is not plain
 * equality, so hashing the tag risks two keys that are equal hashing apart — the one failure mode
 * that corrupts a map. Leaving it out only means NBT-different stacks of one Item share a bucket,
 * which is correct, and rare next to what this fixes.
 */
@Mixin(targets = "codechicken.nei.recipe.RepairRecipeHandler$ItemStackKey", remap = false)
public abstract class MixinNEIRepairKeyHash {

    @Shadow(remap = false)
    private ItemStack stack;

    @Inject(method = "hashCode", at = @At("HEAD"), cancellable = true, require = 0)
    private void sondplaytweaks$spreadTheBuckets(CallbackInfoReturnable<Integer> cir) {
        if (!Cfg.neiRepairKeyHashFix) return;
        final ItemStack s = this.stack;
        if (s == null || s.func_77973_b() == null) return;

        int hash = s.func_77973_b().hashCode();
        // Exatamente a condicao que o equals deles usa para olhar o damage.
        if (!s.func_77984_f()) hash = 31 * hash + s.func_77960_j();
        cir.setReturnValue(Integer.valueOf(hash));
    }
}
