package com.sondplay.tweaks.mixins.late;

import com.sondplay.tweaks.Cfg;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;

/**
 * Stops NEI building the anvil repair recipe cache, which allocates roughly 23 million ItemStacks.
 *
 * THE SYMPTOM was memory reaching 99% within about two minutes of loading a world — an empty world,
 * with the player standing still — then a freeze, and the same again on the next world. Nothing in
 * the pack looked responsible, because nothing in the pack was: NEI does this on its own thread,
 * named "NEI Repair Recipe Reloading", as soon as the item list is ready.
 *
 * THE CAUSE is quadratic. buildCache walks ItemList.items against itself — roughly fifteen thousand
 * by fifteen thousand — and every pair reaches ItemStack.copy through
 * PositionedStack.generatePermutations, which deep-copies NBT. The heap dump showed ItemStack,
 * NBTTagCompound and Object2ObjectOpenHashMap in a one-to-one-to-one ratio, twenty-three million of
 * each, and the garbage collector never got ahead of it.
 *
 * IT DOES NOT SHOW UP IN A NORMAL PROFILE. A CPU profile of the server thread shows nothing at all,
 * because the allocation is on a client-side thread. It took an allocation profile aimed
 * specifically at the client thread to name the method.
 *
 * LOOKING AT A NEWER buildCache WILL FOOL YOU, and it fooled me once. Since 2.8.100 it reads as a
 * single loop over a HashMap with computeIfAbsent, which looks like the quadratic version was
 * already fixed. It was not: the two nested loops live inside getRepairRecipe, which the
 * computeIfAbsent lambda calls. Every Repair* class in 2.8.100, 2.8.117 and 2.8.119 is byte for
 * byte identical.
 *
 * WHY THIS EXISTS AS A MIXIN AT ALL. It was a patched jar for months, and a patched jar loses to
 * the next update — this one was silently overwritten three separate times, each time putting the
 * freeze back into production for about a day before anyone noticed. A mixin cannot be overwritten
 * by updating the mod it patches.
 *
 * WHAT IT COSTS: the repair tab in the NEI panel, and nothing else. Anvils work normally in game.
 * The list is left empty rather than null so every reader downstream still works.
 */
@Mixin(targets = "codechicken.nei.recipe.RepairRecipeHandler", remap = false)
public abstract class MixinNEIRepairCache {

    /** Raw on purpose: assigning an empty list means no NEI type has to be named here at all. */
    @Shadow
    private static List cachedRecipes;

    @Inject(method = "buildCache", at = @At("HEAD"), cancellable = true, require = 0)
    private void sondplaytweaks$skipRepairCache(CallbackInfo ci) {
        if (!Cfg.neiSkipRepairCache) return;
        cachedRecipes = new ArrayList();
        ci.cancel();
    }
}
