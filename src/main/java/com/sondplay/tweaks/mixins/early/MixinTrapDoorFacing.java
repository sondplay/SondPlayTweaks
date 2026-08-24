package com.sondplay.tweaks.mixins.early;

import com.sondplay.tweaks.Cfg;
import net.minecraft.block.Block;
import net.minecraft.block.BlockTrapDoor;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Gives a trapdoor placed on the top or the bottom of a block the hinge the player was looking at,
 * instead of always south.
 *
 * THE DEFECT IS A HOLE THAT ANOTHER MOD OPENED. BlockTrapDoor.onBlockPlaced maps the clicked face to
 * the hinge, and it only ever tests faces 2 through 5 — the four sides. It never tests 0 or 1,
 * because in vanilla it never sees them: canPlaceBlockOnSide returns false for top and bottom, so a
 * trapdoor can only be put on a wall. Every face it can receive is handled.
 *
 * Forge added a static escape hatch, BlockTrapDoor.disableValidation, and this pack turns it on:
 *
 *     config/bugtorch/base.cfg    freeFloatingTrapDoors=true
 *
 * (Et Futurum has the same switch under enableFloatingTrapDoors; it is off here. Either one flips the
 * same static field, so this fix does not care which mod did it.)
 *
 * With validation off, canPlaceBlockOnSide says yes to face 0 and face 1 — and onBlockPlaced still
 * has no branch for them. The local starts at 0 and falls through untouched, and hinge 0 means the
 * support is to the south. Hence: no matter where you stand or what you aim at, a trapdoor placed on
 * the ground opens south. Nothing is broken in either trapdoor mod. The face they now receive is one
 * the vanilla method was never written to answer.
 *
 * WHY THIS PATCHES ItemBlock AND NOT BlockTrapDoor. The rule wanted is "the hinge goes where the
 * player is facing", and onBlockPlaced is not given the player — it gets a world and a face, and by
 * the time onBlockPlacedBy does get the player, the face is gone and the metadata alone cannot say
 * whether it came from a wall or from the ground. Both are 0. The one place that holds the player and
 * the face at the same moment is the call site in ItemBlock.onItemUse, so that is where this goes.
 *
 * Malisis' TrapDoor and Et Futurum's BaseTrapdoor both extend BlockTrapDoor without overriding
 * onBlockPlaced, and both are registered with a plain ItemBlock, so one patch covers vanilla and both
 * mods. Twilight Forest's BlockTFTrapDoor is in the same position.
 *
 * WALL PLACEMENT IS NOT TOUCHED. The handler runs the real method first and returns its answer
 * unchanged for faces 2 through 5. Only 0 and 1 — the two the vanilla method has no branch for — are
 * answered here. Nothing that works today changes.
 *
 * THE MAPPING, and why it is this way round rather than the other. Metadata bits 0-1 say where the
 * hinge is, read off the support check in onNeighborBlockChange: 0 south, 1 north, 2 east, 3 west.
 * The vanilla yaw quantiser gives 0 south, 1 west, 2 north, 3 east. Putting the hinge in the
 * direction the player faces makes a trapdoor on the ground behave exactly like one on the wall in
 * front of him — clicking a block's north face puts the support south of the trapdoor, and to click
 * that face he was facing south. The door also lifts away from him rather than into his face.
 *
 * The half follows 1.13's rule and vanilla's own hitY test: clicking the TOP of a block puts the
 * trapdoor in the bottom half of the space above it, clicking the BOTTOM puts it in the top half of
 * the space below. Bit 8 set is the top half, per func_150117_b.
 *
 * The dropped metadata is not a loss: vanilla ignores the item's damage here too — its local starts
 * at 0 and the argument is never read. Trapdoor variants are separate blocks, not subtypes.
 */
@Mixin(ItemBlock.class)
public abstract class MixinTrapDoorFacing {

    @Redirect(
        method = "func_77648_a(Lnet/minecraft/item/ItemStack;Lnet/minecraft/entity/player/EntityPlayer;Lnet/minecraft/world/World;IIIIFFF)Z",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/block/Block;func_149660_a(Lnet/minecraft/world/World;IIIIFFFI)I"),
        require = 0,
        remap = false)
    private int sondplaytweaks$trapdoorHingeFromLook(
            Block block, World world, int x, int y, int z, int side,
            float hitX, float hitY, float hitZ, int meta,
            ItemStack usedStack, EntityPlayer player, World usedWorld,
            int usedX, int usedY, int usedZ, int usedSide,
            float usedHitX, float usedHitY, float usedHitZ) {

        final int placed = block.func_149660_a(world, x, y, z, side, hitX, hitY, hitZ, meta);

        if (!Cfg.trapdoorHingeFromLook) return placed;
        if (side > 1) return placed;                       // parede: o vanilla ja acertou
        if (!(block instanceof BlockTrapDoor)) return placed;
        if (player == null) return placed;

        final int look = MathHelper.func_76128_c((double) (player.field_70177_z * 4.0F / 360.0F) + 0.5D) & 3;

        final int hinge;
        switch (look) {
            case 0:  hinge = 0; break;                     // olhando pro sul  -> dobradica ao sul
            case 1:  hinge = 3; break;                     // oeste            -> oeste
            case 2:  hinge = 1; break;                     // norte            -> norte
            default: hinge = 2; break;                     // leste            -> leste
        }

        // face 0 = clicou por baixo de um bloco: a porta fica na metade de cima do espaco abaixo.
        return hinge | (side == 0 ? 8 : 0);
    }
}
