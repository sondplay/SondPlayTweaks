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
 * Skips the crowd scan in `getCanSpawnHere` when a later test in the same method has already
 * decided the answer.
 *
 * THE SHAPE OF THE ORIGINAL. Every one of these opens the same way:
 *
 *     1  world.getEntitiesWithinAABB(EntityMob.class, box.expand(20, 10, 20)).size() > 5   -> no
 *     2  difficulty == PEACEFUL                                                            -> no
 *     3  posY >= 19                                                                        -> no
 *     4  rand.nextInt(...) != 0                                                            -> no
 *     5  ...the cheap geometry tests...
 *
 * Step 1 is a 41x21x41 box — roughly sixteen chunks, several entity lists each, plus an ArrayList —
 * and it is evaluated first, on every candidate the spawn cycle produces. Steps 2 and 3 are two
 * field reads and decide the same "no" for free.
 *
 * WHY RETURNING AN EMPTY LIST IS EXACT AND NOT A SHORTCUT. This does not cancel the method and does
 * not return a verdict of its own. When steps 2 or 3 have already doomed the call, it hands back an
 * empty list. `size()` is then 0, `0 > 5` is false, and the method carries on to step 2 or 3, which
 * rejects it exactly as it always did. The return value is identical; only the scan is skipped.
 * Nothing is left to a judgement call about what the mod "meant".
 *
 * NO RANDOM IS TOUCHED. Step 4 rejects the large majority of calls and hoisting it would be the
 * bigger win, but it would consume a draw on paths that previously consumed none. That is defensible
 * — the entity is built fresh for each attempt and thrown away, so its `Random` has no continuity —
 * but it is a change in behaviour rather than a reordering of one, so it is not done here.
 *
 * WHY A SEPARATE CLASS FOR THIS GROUP. The eight Creeponia creepers are not interchangeable. Three
 * of them cut at y19, two cut at y50, and three have no height test at all. Applying y19 to a class
 * that allows spawning at y40 would suppress a crowd check that should have run, which is a real
 * behaviour change in the direction of more spawns. Only the three that genuinely test y19 are
 * listed here; {@link MixinAoACreeponiaSpawnY50} carries the two that test y50, and the three
 * without a height test are deliberately left alone.
 *
 * SCOPE. These spawn in Creeponia. Nothing here affects the overworld.
 */
@Mixin(targets = {
        "net.nevermine.mob.entity.creeponia.EntityBoneCreeper",
        "net.nevermine.mob.entity.creeponia.EntityCaveCreepoid",
        "net.nevermine.mob.entity.creeponia.EntityCreeperlock"
}, remap = false)
public abstract class MixinAoACreeponiaSpawnY19 {

    /** The height test this group performs at step 3, read out of their own bytecode. */
    private static final double CEILING = 19.0D;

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
