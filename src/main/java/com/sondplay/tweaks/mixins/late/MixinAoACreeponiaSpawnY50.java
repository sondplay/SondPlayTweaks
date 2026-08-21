package com.sondplay.tweaks.mixins.late;

import com.sondplay.tweaks.Cfg;
import com.sondplay.tweaks.Stats;
import net.minecraft.entity.Entity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.Collections;
import java.util.List;

/**
 * The y50 half of the Creeponia spawn-check reordering. See {@link MixinAoACreeponiaSpawnY19} for
 * why this is exact and why the group had to be split by ceiling.
 *
 * `EntityCreepuple` and `EntityMagicalCreeper` test `posY >= 50` where the other three test 19.
 * Using the wrong constant would not crash — it would quietly skip a crowd check on spawns between
 * the two heights, which shows up as creepers appearing in packs. Hence two classes rather than one
 * with the tighter number.
 *
 * `EntityCreepird`, `EntityKingCreeper` and `EntityWingedCreeper` have no height test at all and are
 * in neither class. For them the only remaining hoist would be the difficulty read, which is not
 * worth an injection on its own.
 */
@Mixin(targets = {
        "net.nevermine.mob.entity.creeponia.EntityCreepuple",
        "net.nevermine.mob.entity.creeponia.EntityMagicalCreeper"
}, remap = false)
public abstract class MixinAoACreeponiaSpawnY50 {

    private static final double CEILING = 50.0D;

    @Redirect(
        method = "func_70601_bi",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/World;func_72872_a"
                   + "(Ljava/lang/Class;Lnet/minecraft/util/AxisAlignedBB;)Ljava/util/List;"),
        require = 0)
    private List<?> sondplaytweaks$skipDoomedScan(World world, Class<?> type, AxisAlignedBB box) {
        if (Cfg.aoaSpawnCheckOrder) {
            Entity self = (Entity) (Object) this;
            if (world.field_73013_u == EnumDifficulty.PEACEFUL || self.field_70163_u >= CEILING) {
                Stats.aoaSpawnScanAvoided.increment();
                return Collections.emptyList();
            }
        }
        return world.func_72872_a(type, box);
    }
}
