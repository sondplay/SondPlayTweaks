package com.sondplay.tweaks.mixins.late;

import com.sondplay.tweaks.Cfg;
import net.minecraft.block.Block;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Makes the OreSpawn beaver drop the wood it actually felled instead of turning every tree into oak.
 *
 * THE DEFECT is one hardcoded zero. breakRecursor clears each log with setBlock(air), which drops
 * nothing, and then hands the drop to a helper:
 *
 *     world.setBlock(x, y, z, Blocks.air, 0, 2);
 *     dropItemRand(Item.getItemFromBlock(block), 1);
 *
 *     private ItemStack dropItemRand(Item item, int count) {
 *         ItemStack st = new ItemStack(item, count, 0);      // <- metadata
 *         ...
 *     }
 *
 * Item.getItemFromBlock carries the block but not its metadata, and the stack is then built with a
 * literal 0. For Blocks.log that is oak, so spruce, birch and jungle all come out as oak.
 *
 * WHY THE FIX HAS TWO HALVES. The metadata only exists at the coordinate, and the coordinate only
 * exists in breakRecursor; the stack is built one call later in a method that never sees it. So the
 * value is read where it lives and used where it is needed:
 *
 *   1. on the setBlock, and BEFORE it turns to air, ask the block what it drops for that metadata
 *   2. on the stack, use that instead of the zero
 *
 * The handoff is an instance field rather than a static one, so two beavers chewing at once cannot
 * read each other's tree. dropItemRand has exactly one caller — this one — so nothing else can land
 * between the two halves.
 *
 * WHY damageDropped AND NOT THE RAW METADATA. A log's metadata packs the trunk axis into the upper
 * bits, so a horizontal oak reads 4 or 8, not 0. damageDropped is the vanilla answer to "what
 * metadata does this drop as", already correct for logs and for any modded block with its own rule.
 *
 * NOT CHANGED: which trees the beaver recognises. isWood only knows Blocks.log, so acacia and dark
 * oak (Blocks.log2) are not felled at all — a separate gap, and widening it would give the beaver
 * new trees to eat rather than fix the wood it already drops.
 */
@Mixin(targets = "danger.orespawn.Beaver", remap = false)
public abstract class MixinBeaverWoodType {

    /** What the log at the coordinate being cleared should drop as. Per beaver, not shared. */
    private int sondplaytweaks$metaDoDrop = 0;

    @Redirect(
        method = "breakRecursor",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/World;func_147465_d(IIILnet/minecraft/block/Block;II)Z"),
        require = 0,
        remap = false)
    private boolean sondplaytweaks$anotaMadeira(World world, int x, int y, int z,
                                                Block novo, int meta, int flag) {
        if (Cfg.beaverRealWoodType) {
            Block derrubado = world.func_147439_a(x, y, z);
            sondplaytweaks$metaDoDrop = derrubado == null
                    ? 0
                    : derrubado.func_149692_a(world.func_72805_g(x, y, z));
        }
        return world.func_147465_d(x, y, z, novo, meta, flag);
    }

    @ModifyArg(
        method = "dropItemRand",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/item/ItemStack;<init>(Lnet/minecraft/item/Item;II)V"),
        index = 2,
        require = 0,
        remap = false)
    private int sondplaytweaks$usaMadeiraCerta(int zeroDoMod) {
        return Cfg.beaverRealWoodType ? sondplaytweaks$metaDoDrop : zeroDoMod;
    }
}
