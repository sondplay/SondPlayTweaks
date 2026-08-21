package com.sondplay.tweaks.mixins.late;

import com.sondplay.tweaks.Cfg;
import com.sondplay.tweaks.Stats;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.biome.WorldChunkManager;
import net.minecraftforge.common.BiomeDictionary;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Makes the Wakanda map work in jungles, which it is documented to do and does not.
 *
 * THE BUG. `ItemWakandaMap.onItemUse` decides whether the ground you clicked can open the portal by
 * comparing the biome against four fixed instances, by identity:
 *
 *     BiomeGenBase.savanna           accepted
 *     BiomeGenBase.savannaPlateau    accepted
 *     BiomeRegistry.biomeWakandaVillage
 *     BiomeGenBase.jungle            accepted
 *
 * Read that list against what vanilla actually generates. A savanna region is made of `Savanna` and
 * `Savanna Plateau` — both covered, 2 of 2. A jungle region is made of `Jungle`, `JungleHills` and
 * `JungleEdge` — only the first is covered, 1 of 3. `JungleHills` is common inside any jungle and
 * `JungleEdge` rings the whole border, so a large share of ground that is plainly jungle fails the
 * test. That is the reported symptom exactly: savanna works, jungle does not.
 *
 * Identity comparison also means no modded jungle can ever match, whatever it is called. This pack
 * runs the `BIOMESOP` world type with Biomes O' Plenty set to override the vanilla jungles, and BoP
 * has jungle-like biomes of its own (Tropical Rainforest, Rainforest, Bamboo Forest). None of them
 * is the `BiomeGenBase.jungle` object, so none of them can pass.
 *
 * THE FIX. Ask Forge's BiomeDictionary instead of comparing pointers. Every biome, vanilla or
 * modded, registers its types there, so `Type.JUNGLE` covers all three vanilla jungles and every
 * mod jungle at once — and `Type.SAVANNA` does the same on the side that already worked.
 *
 * HOW. Rather than rewrite the method, redirect the *first* of its four `getBiomeGenAt` calls. When
 * the real biome qualifies, hand back `BiomeGenBase.savanna` — the constant the first identity test
 * compares against — so the existing branch takes itself. When it does not qualify, hand back the
 * real biome and the original chain runs untouched. The teleport, the portal placement and the
 * item's own bookkeeping are not touched at all.
 *
 * WHY THIS IS NOT A PROGRESSION CHANGE. The mod already grants Wakanda from savanna, and already
 * intends to grant it from jungle — the jungle branch is right there in the bytecode. This makes
 * the jungle half behave the way the savanna half already does. It does not add a biome the mod
 * did not name.
 */
@Mixin(targets = "com.tihyo.superheroes.items.ItemWakandaMap", remap = false)
public class MixinWakandaMap {

    @Redirect(
        method = "func_77648_a",
        at = @At(value = "INVOKE", ordinal = 0,
                 target = "Lnet/minecraft/world/biome/WorldChunkManager;"
                        + "func_76935_a(II)Lnet/minecraft/world/biome/BiomeGenBase;"))
    private BiomeGenBase sondplaytweaks$acceptAnyJungleOrSavanna(WorldChunkManager manager,
                                                                 int x, int z) {
        BiomeGenBase real = manager.func_76935_a(x, z);
        if (!Cfg.wakandaBiomeFix || real == null) return real;

        if (BiomeDictionary.isBiomeOfType(real, BiomeDictionary.Type.JUNGLE)
                || BiomeDictionary.isBiomeOfType(real, BiomeDictionary.Type.SAVANNA)) {
            // Only count the ones the original test would have rejected, so the counter reads as
            // "times this patch was the reason it worked" rather than "times the item was used".
            if (real != BiomeGenBase.field_150588_X          // savanna
                    && real != BiomeGenBase.field_150587_Y   // savanna plateau
                    && real != BiomeGenBase.field_76782_w) { // jungle
                Stats.wakandaBiomeAccepted.increment();
            }
            return BiomeGenBase.field_150588_X;
        }
        return real;
    }
}
