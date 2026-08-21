package com.sondplay.tweaks.mixins.late;

import com.sondplay.tweaks.Cfg;
import com.sondplay.tweaks.Log;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * Makes the rarity of the OreSpawn King altar configurable.
 *
 * WHAT IT IS. `OreSpawnWorld.addKingAltar` opens with `rand.nextInt(2000)` — one chunk in two
 * thousand. It places `MyDungeon` marker blocks, and the dungeon those markers build is the temple
 * whose central chest holds the King and Queen eggs.
 *
 * There is exactly one altar generator. There is no `addQueenAltar`: both eggs come out of the same
 * structure, so one number governs both.
 *
 * WHY A MIXIN AND NOT A CONFIG. OreSpawn hardcodes the 2000. Its own `OreSpawn.cfg` has no entry for
 * it — `LessLag` scales other features but never touches this one. Without patching the constant
 * there is no way to change it at all.
 *
 * WHY `@ModifyConstant` AND NOT `@Redirect`. The value is a `sipush` literal, not a method call.
 * `@ModifyConstant` is the only injector that reaches a constant, and it leaves the surrounding
 * logic — the LessLag branches, the space check, the placement — exactly as the mod wrote it.
 *
 * `require = 0` so that an OreSpawn update which changes the number degrades to "the config does
 * nothing" instead of refusing to boot.
 */
@Mixin(targets = "danger.orespawn.OreSpawnWorld", remap = false)
public class MixinOreSpawnAltarRarity {

    /** The literal OreSpawn ships with, kept so the log can say what it replaced. */
    private static final int ORIGINAL = 2000;

    private static boolean sondplaytweaks$announced = false;

    @ModifyConstant(
        method = "addKingAltar",
        constant = @Constant(intValue = ORIGINAL),
        require = 0)
    private int sondplaytweaks$altarRarity(int original) {
        int wanted = Cfg.orespawnAltarRarity;
        if (wanted <= 0) return original;

        if (!sondplaytweaks$announced) {
            sondplaytweaks$announced = true;
            Log.info("king altar rarity: 1 in " + original + " -> 1 in " + wanted);
        }
        return wanted;
    }

    /**
     * The ore tree — the one built out of emerald, diamond, gold, obsidian, ruby and amethyst by
     * `MakeBigSquareTree` and its siblings. `addHugeTree` opens with `rand.nextInt(50)`: one chunk
     * in fifty, which is common enough to find two of them within sight of each other.
     *
     * ORDINAL 0 MATTERS. There are two `50` literals in this method:
     *
     *     offset  4   bipush 50 -> nextInt      the rarity roll
     *     offset 93   bipush 50 -> if_icmple    a terrain height comparison
     *
     * `@ModifyConstant` without an ordinal would rewrite both, and changing the second one would
     * move where the tree is allowed to grow rather than how often. Only the first is the rarity.
     *
     * The plain big trees are untouched: they come from `addOtherTrees`, a separate generator with
     * its own `nextInt(30)`.
     */
    private static final int TREE_ORIGINAL = 50;
    private static boolean sondplaytweaks$treeAnnounced = false;

    /**
     * Centres the ore tree in its chunk.
     *
     * `OreSpawnWorld.generate` hands `addHugeTree` the raw `chunkX * 16` and `chunkZ * 16` — the
     * chunk's *corner*. Vanilla offsets every populate feature by +8 so its radius stays inside the
     * 2x2 area guaranteed loaded; OreSpawn does not, for any of its surface features.
     *
     * For a small feature that means the occasional cascade. For a tree this size it means roughly
     * half of every tree is built outside its own chunk — which is why the cascade guard on
     * `isBoringBlock` fired 4704 times in one minute and the trees came out visibly thinned.
     *
     * With the base moved to the centre, most of the tree lands inside its own chunk, the guard
     * stops firing on ordinary trees, and they come out whole again. The tree still generates in
     * the same chunk from the same seed — it lands eight blocks over, which is where vanilla would
     * have put it.
     */
    @org.spongepowered.asm.mixin.injection.ModifyArgs(
        method = "generate",
        require = 0,
        at = @org.spongepowered.asm.mixin.injection.At(
            value = "INVOKE",
            target = "Ldanger/orespawn/OreSpawnWorld;addHugeTree"
                   + "(Lnet/minecraft/world/World;Ljava/util/Random;IILnet/minecraft/world/chunk/Chunk;)Z"))
    private void sondplaytweaks$centreOreTree(
            org.spongepowered.asm.mixin.injection.invoke.arg.Args args) {
        if (!Cfg.worldgenCascadeFixes) return;
        args.set(2, ((Integer) args.get(2)) + 8);   // x
        args.set(3, ((Integer) args.get(3)) + 8);   // z
    }

    /**
     * Centres the OTHER trees too - the ordinary giants, which is where the trees actually are.
     *
     * The ore tree is one chunk in 250. `addOtherTrees` is `nextInt(30)` and it is what builds
     * SkyTree and WindTree, the giants you fly over. It also builds the King altar, the Queen altar,
     * the Kyuubi dungeon and the Basilisk maze - the whole method is misnamed.
     *
     * `generate` hands it the same raw corner it handed `addHugeTree`:
     *
     *     108: iload_2 / bipush 16 / imul     chunkX * 16
     *     112: iload_3 / bipush 16 / imul     chunkZ * 16
     *     116: invokevirtual addOtherTrees
     *
     * I centred `addHugeTree` and left this one alone, because at the time I was chasing the ore
     * tree. That was the wrong half: building a giant from the chunk CORNER puts roughly half of it
     * in the neighbour, and with `throttleChunkGeneration` on, a write into a chunk that has not been
     * generated yet is dropped. The tree does not come out clipped - it does not come out. Which is
     * what "poucas / faltando" looks like from inside the dimension.
     *
     * Same +8 as vanilla uses for every populate feature, same chunk, same seed: the structure lands
     * eight blocks over, inside the 2x2 area that is guaranteed loaded.
     */
    @org.spongepowered.asm.mixin.injection.ModifyArgs(
        method = "generate",
        require = 0,
        at = @org.spongepowered.asm.mixin.injection.At(
            value = "INVOKE",
            target = "Ldanger/orespawn/OreSpawnWorld;addOtherTrees"
                   + "(Lnet/minecraft/world/World;Ljava/util/Random;II)Z"))
    private void sondplaytweaks$centreOtherTrees(
            org.spongepowered.asm.mixin.injection.invoke.arg.Args args) {
        if (!Cfg.worldgenCascadeFixes) return;
        args.set(2, ((Integer) args.get(2)) + 8);   // x
        args.set(3, ((Integer) args.get(3)) + 8);   // z
    }

    @ModifyConstant(
        method = "addHugeTree",
        constant = @Constant(intValue = TREE_ORIGINAL, ordinal = 0),
        require = 0)
    private int sondplaytweaks$oreTreeRarity(int original) {
        int wanted = Cfg.orespawnOreTreeRarity;
        if (wanted <= 0) return original;

        if (!sondplaytweaks$treeAnnounced) {
            sondplaytweaks$treeAnnounced = true;
            Log.info("ore tree rarity: 1 in " + original + " -> 1 in " + wanted);
        }
        return wanted;
    }
}
