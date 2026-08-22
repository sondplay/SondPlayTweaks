package com.sondplay.tweaks.mixins.late;

import com.sondplay.tweaks.Cfg;
import net.minecraft.block.Block;
import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.OreDictionary;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * Lets the OreSpawn beaver fell every log in the pack, not just four of them.
 *
 * ITS isWood COMPARES AGAINST Blocks.log AND STOPS. That is oak, spruce, birch and jungle — the
 * four subtypes of one block. It does not know Blocks.log2, so acacia and dark oak are safe from it
 * in vanilla, and it does not know a single modded log: Twilight, Erebus, Tropicraft, Natura,
 * Biomes O' Plenty, all ignored.
 *
 * THE ORE DICTIONARY ALREADY HAS THE ANSWER. Every mod that adds a tree registers its log under
 * logWood, and Forge registers both vanilla log blocks there too. Asking it once gives the complete
 * list without naming a single mod.
 *
 * WHY A SET BUILT ONCE, AND NOT A LOOKUP PER CALL. isWood is called from breakRecursor, which is a
 * recursion over every block of a tree. Building an ItemStack and asking OreDictionary for its ids
 * on every one of those would cost more than the feature is worth. The set is built on first use
 * and held afterwards; the ore dictionary does not change after post-init, so nothing goes stale in
 * a running game.
 *
 * IT ONLY ADDS. The injection returns early unless the mod already said no, so nothing the beaver
 * used to eat stops being edible, and the mod keeps every decision it was already making.
 *
 * The drop is already handled: MixinBeaverWoodType asks the felled block what it drops for its own
 * metadata, which is correct for a modded log the same way it is for spruce.
 */
@Mixin(targets = "danger.orespawn.Beaver", remap = false)
public abstract class MixinBeaverEatsAllWood {

    /** Built on first use. Volatile so a second thread either sees the finished set or builds its own. */
    private static volatile Set<Block> sondplaytweaks$logs;

    @Inject(method = "isWood", at = @At("RETURN"), cancellable = true, require = 0)
    private void sondplaytweaks$alsoModdedLogs(Block block, CallbackInfoReturnable<Boolean> cir) {
        if (!Cfg.beaverEatsModdedWood) return;
        if (cir.getReturnValueZ()) return;          // o mod ja disse que sim
        if (block == null) return;
        if (sondplaytweaks$logSet().contains(block)) cir.setReturnValue(Boolean.TRUE);
    }

    private static Set<Block> sondplaytweaks$logSet() {
        Set<Block> set = sondplaytweaks$logs;
        if (set != null) return set;

        Set<Block> built = new HashSet<Block>();
        try {
            for (ItemStack stack : OreDictionary.getOres("logWood")) {
                if (stack == null) continue;
                Block block = Block.func_149634_a(stack.func_77973_b());
                if (block != null) built.add(block);
            }
        } catch (Throwable t) {
            // um dicionario que nao responde nao pode derrubar o castor; ele volta ao normal
        }
        set = Collections.unmodifiableSet(built);
        sondplaytweaks$logs = set;
        return set;
    }
}
