package com.sondplay.tweaks.mixins.late;

import com.gtnewhorizon.gtnhlib.api.IFlowerPottable;
import com.sondplay.tweaks.Cfg;
import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import org.spongepowered.asm.mixin.Implements;
import org.spongepowered.asm.mixin.Interface;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Makes Et Futurum's azalea a flower pot plant, both halves: going in, and being seen once inside.
 *
 * WHY IT IS NOT ONE ALREADY. Et Futurum picks an ItemBlock per block by type, and only the BaseFlower
 * branch yields a pottable one. BlockAzalea is `extends BlockBush implements ISubBlocksBlock`, so it
 * lands on the plain BaseItemBlock and never learns about pots. Only Nether Roots and Nether Fungus
 * were marked by hand. The mod's flowerPotFixes switch reads like it covers this — it names azalea —
 * but it only swaps which icon the pot asks for; it cannot put anything in a pot, and it cannot draw
 * a shape the pot does not already know.
 *
 * WHY NOT PATCH THE POT. That was the first attempt here, and it was the wrong half of the problem:
 * adding azalea to BlockFlowerPot's private whitelist let it go in and left it invisible, because
 * RenderBlocks decides what to draw from the plant's render type, and BlockAzalea returns a custom
 * Forge render id that vanilla has never heard of.
 *
 * WHAT THIS USES INSTEAD. GTNHLib is already in the pack and already owns this problem: it mixes
 * into both BlockFlowerPot and RenderBlocks, and asks any block whether it implements
 * IFlowerPottable. That is the sanctioned way in, it covers placement, rendering and drops in one
 * go, and it is the same path GTNHLib itself uses to make Biomes O' Plenty flowers pottable. Sixteen
 * mixins already target RenderBlocks in this pack; adding a seventeenth to fight over the same
 * method would be the worst available answer.
 *
 * The metadata is carried through the pot's own NBT rather than read from the world, because at
 * render time the coordinates belong to the POT, not to the plant — reading block metadata there
 * returns the pot's, and azalea and flowering azalea are metadata 0 and 1 of the same block. Writing
 * it on the way in is exactly what writeToFlowerPotNBT exists for.
 *
 * All four interface methods have defaults, so the two left out keep GTNHLib's behaviour.
 */
@Mixin(targets = "ganymedes01.etfuturum.blocks.BlockAzalea", remap = false)
/*
 * THE PREFIX BELONGS TO THE INTERFACE, NOT TO THIS MOD, and it cost a release to learn why. Mixin
 * treats EVERY method whose name starts with the @Interface prefix as a soft implementation of a
 * method on that interface. Every other private helper here is named sondplaytweaks$something for
 * uniqueness in the target, so using that as the prefix made a helper called sondplaytweaks$cross
 * look like IFlowerPottable.cross -- which does not exist:
 *
 *     [mixin]: mixins.sondplaytweaks.late.json:MixinAzaleaPottable from mod (unknown):
 *              cross does not exist in target interface com.gtnewhorizon.gtnhlib.api.IFlowerPottable
 *
 * and the WHOLE mixin was dropped, so the azalea neither drew nor went in. injectors.defaultRequire
 * of 0 does not cover this, same as it does not cover a malformed descriptor: both fail while Mixin
 * is still working out the shape of the class, before there is any injection left to make optional.
 */
@Implements(@Interface(iface = IFlowerPottable.class, prefix = "pottable$"))
public abstract class MixinAzaleaPottable {

    /** Where the subtype is kept, so the pot draws the one that was planted. */
    private static final String META = "sondplaytweaks:azalea";

    public boolean pottable$isFlowerPottable(int meta) {
        return Cfg.flowerPotAzalea;
    }

    public void pottable$writeToFlowerPotNBT(NBTTagCompound nbt, int meta) {
        nbt.func_74768_a(META, meta);
    }

    /**
     * One set of crossed squares, textured from two different sprites above and below row 10.
     *
     * IT IS ONE PLANT, NOT TWO STACKED, and getting that wrong is what broke the last three tries.
     * azalea_plant is not a trunk sprite: it is the whole potted plant, foliage in the top ten rows
     * and the trunk in the bottom six. azalea_side and flowering_azalea_side are the same foliage
     * with nothing below row ten, and they are the only pair that tells the two subtypes apart.
     *
     * So drawing azalea_plant into a short band did not produce a trunk, it produced the entire
     * plant squashed into a third of its height. And drawing the two sprites as separate crossed
     * squares put two sets of quads on the same pair of diagonal planes through the block centre,
     * which is coplanar geometry and flickers — crossed squares always share those planes, so no
     * amount of moving them up or down fixes it, only not overlapping does.
     *
     * What works is one cross of the usual size, split horizontally where the sprites agree: the
     * foliage half takes its UVs from the subtype sprite, the trunk half from azalea_plant, and the
     * seam lands on row 10 in both geometry and texture so the pixel scale is continuous across it.
     * The two halves meet and do not overlap, and the width is the same for both because the sprite
     * transparency is what narrows the trunk — not the quad.
     *
     * Vanilla's drawCrossedSquares cannot do this: it always spans the whole sprite. Hence the
     * quads by hand, in the same order and winding it uses, so lighting and culling behave the same.
     */
    public boolean pottable$renderFlowerPot(NBTTagCompound nbt, IBlockAccess world, Block block,
                                            int x, int y, int z, RenderBlocks render) {
        if (!Cfg.flowerPotAzalea) return false;

        final int meta = nbt.func_74762_e(META);
        final IIcon foliage = block.func_149691_a(2, meta);   // azalea_side / flowering_azalea_side
        final IIcon trunk   = block.func_149691_a(0, meta);   // azalea_plant, same for both
        if (foliage == null || trunk == null) return false;

        // Mesma altura e largura que uma cruz de escala 0.75 erguida em 0.25 - o tamanho que ja
        // estava certo antes de eu partir a planta em duas.
        final double base = y + 0.25D;
        final double top = base + 0.75D;
        final double seam = base + 0.75D * (SPLIT_ROW / 16.0D);
        final double half = 0.45D * 0.75D;

        sondplaytweaks$band(foliage, x, z, seam, top, half, 0.0D, SPLIT_ROW);
        sondplaytweaks$band(trunk, x, z, base, seam, half, SPLIT_ROW, 16.0D);
        return true;
    }

    /** The row where foliage stops and trunk starts, in both sprites. */
    private static final double SPLIT_ROW = 10.0D;

    /**
     * Four quads forming two crossed squares, spanning yBottom..yTop and taking their V from
     * vTopRow..vBottomRow of the sprite, in sprite rows. Same vertex order as vanilla's
     * drawCrossedSquares, which draws each plane from both sides so neither is culled.
     */
    private static void sondplaytweaks$band(IIcon icon, int x, int z,
                                            double yBottom, double yTop, double half,
                                            double vTopRow, double vBottomRow) {
        final Tessellator t = Tessellator.field_78398_a;
        final double u0 = icon.func_94209_e();
        final double u1 = icon.func_94212_f();
        final double v0 = icon.func_94207_b(vTopRow);
        final double v1 = icon.func_94207_b(vBottomRow);

        final double xa = x + 0.5D - half, xb = x + 0.5D + half;
        final double za = z + 0.5D - half, zb = z + 0.5D + half;

        t.func_78374_a(xa, yTop, za, u0, v0);
        t.func_78374_a(xa, yBottom, za, u0, v1);
        t.func_78374_a(xb, yBottom, zb, u1, v1);
        t.func_78374_a(xb, yTop, zb, u1, v0);

        t.func_78374_a(xb, yTop, zb, u0, v0);
        t.func_78374_a(xb, yBottom, zb, u0, v1);
        t.func_78374_a(xa, yBottom, za, u1, v1);
        t.func_78374_a(xa, yTop, za, u1, v0);

        t.func_78374_a(xa, yTop, zb, u0, v0);
        t.func_78374_a(xa, yBottom, zb, u0, v1);
        t.func_78374_a(xb, yBottom, za, u1, v1);
        t.func_78374_a(xb, yTop, za, u1, v0);

        t.func_78374_a(xb, yTop, za, u0, v0);
        t.func_78374_a(xb, yBottom, za, u0, v1);
        t.func_78374_a(xa, yBottom, zb, u1, v1);
        t.func_78374_a(xa, yTop, zb, u1, v0);
    }

}
