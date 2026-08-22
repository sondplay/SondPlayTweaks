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
 * WHY THE DAMAGE MAY GO IN THE HASH, AND ONLY SOMETIMES. areStacksSameTypeWithNBT compares damage
 * only when the stack is not damageable — for a tool, a half-used one equals a fresh one — so
 * hashing damage unconditionally would break the contract for tools.
 *
 * THE OBVIOUS CONDITION IS THE WRONG ONE, and it was written that way first. Reusing NEI's own test,
 * ItemStack.isItemStackDamageable, looks exact but reads NBT: it returns false when the stack
 * carries an Unbreakable tag. And NEI's equality accepts a stack with no NBT as matching one that
 * has some — NBTHelper.matchTag returns true the moment its first argument is null. So a bare tool
 * and the same tool tagged Unbreakable are equal to NEI while landing on opposite sides of that
 * test, which is two equal keys hashing apart: the one failure that corrupts a map.
 *
 * The branch is therefore Item.getMaxDamage(), a property of the Item rather than of the stack. Two
 * equal keys share an Item by definition, so they always take the same branch. When it is zero the
 * stack cannot be damageable at all, which is exactly when NEI compared the damage; when it is not,
 * the damage is left out and equal keys hash together whatever their durability.
 *
 * Residual, and stated rather than waved away: a mod could override the stack-aware
 * getMaxDamage(ItemStack) to be non-zero while the plain getMaxDamage() stays zero. Two such stacks
 * differing only in damage would then hash apart, and the visible result would be a duplicated row
 * in NEI's repair tab. Never a crash, never a wrong recipe, and it needs an item whose durability
 * comes from NBT to also publish several damage values into the item list.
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
        if (s == null) return;
        final net.minecraft.item.Item item = s.func_77973_b();
        if (item == null) return;

        int hash = item.hashCode();
        // getMaxDamage() e do ITEM, nao do stack: dois objetos iguais tem o mesmo Item, logo o
        // mesmo ramo. isItemStackDamageable() nao serve aqui - ver o comentario da classe.
        if (item.func_77612_l() == 0) hash = 31 * hash + s.func_77960_j();
        cir.setReturnValue(Integer.valueOf(hash));
    }
}
