package com.sondplay.tweaks.mixins.late;

import com.sondplay.tweaks.Cfg;
import com.sondplay.tweaks.Log;
import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Stops a Lucky Block drop naming a block that does not exist from killing the server.
 *
 * THE CRASH. mod.lucky.util.SpawnOther resolves a drop's block by name and uses the result without
 * checking it:
 *
 *     new EntityLuckyFallingBlock(world, x + 0.5, y + 6.5, z + 0.5,
 *                                 Block.getBlockFromName(drop.getId()), drop.getDamage())
 *
 * getBlockFromName returns null for any name the registry does not know — including null itself,
 * which is what a drop gets when its parse aborted before the id was assigned. The entity stores
 * the null and its very first tick dereferences it:
 *
 *     NullPointerException: Cannot invoke "Block.func_149688_o()" because "this.field_145811_e" is null
 *         at mod.lucky.entity.EntityLuckyFallingBlock.onUpdate(EntityLuckyFallingBlock.java:109)
 *
 * That is a "Ticking entity" crash: it takes the world down, not just the drop. The crash report
 * prints `Immitating block ID: -1`, which is getIdFromBlock's answer for null and the signature to
 * look for. The same method resolves the block for `type=block` drops a few lines earlier, where a
 * null reaches StructureUtil.setBlock instead — the second call site is covered too.
 *
 * WHY AIR AND NOT A CANCELLED SPAWN. onUpdate already opens with the mod's own handling for this:
 *
 *     if (this.field_145811_e.getMaterial() == Material.air) { this.setDead(); return; }
 *
 * Handing back Blocks.air therefore routes an unresolvable drop into a path the mod already wrote
 * and already tests — the entity removes itself on its first tick. No new behaviour is invented,
 * nothing is placed, and there is no cancelled callback or shadowed private field to get wrong.
 * For the `type=block` call site air is equally right: the spot was cleared to air a moment before.
 *
 * THIS IS NOT THE ROOT CAUSE, AND IS NOT MEANT TO BE. What emptied the ids in this pack was the
 * missing script engine — see MixinLuckyScriptEngine, which is the actual fix. This stays because
 * a drop can also name a block from a mod that was removed, and a config typo should cost the
 * player one drop rather than the session.
 */
@Mixin(targets = "mod.lucky.util.SpawnOther", remap = false)
public abstract class MixinLuckyFallingBlockName {

    private static boolean sondplaytweaks$announced = false;

    @Redirect(
        method = "spawnOther",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/block/Block;func_149684_b(Ljava/lang/String;)Lnet/minecraft/block/Block;"),
        require = 0,
        remap = false)
    private Block sondplaytweaks$blockOrAir(String name) {
        Block block = Block.func_149684_b(name);
        if (block != null || !Cfg.luckyBlockNameGuard) return block;

        if (!sondplaytweaks$announced) {
            sondplaytweaks$announced = true;
            Log.info("Lucky Block: drop asked for block '" + name
                    + "', which is not registered; dropping nothing instead of crashing the world");
        }
        return Blocks.field_150350_a;
    }
}
