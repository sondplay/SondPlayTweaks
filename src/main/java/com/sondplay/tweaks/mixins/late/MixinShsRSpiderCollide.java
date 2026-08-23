package com.sondplay.tweaks.mixins.late;

import com.sondplay.tweaks.Cfg;
import com.sondplay.tweaks.Log;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Stops the Radioactive Spider crashing the tick on anything that is not alive.
 *
 * THE DEFECT, AND WHY IT IS WORSE THAN THE OTHER SIX. Like its neighbours it casts whatever collided
 * with it, but it does so behind three dice rolls rather than behind a swing:
 *
 *     if (collided instanceof EntityLivingBase && !(collided instanceof EntityRSpider)) { ... }
 *     // <- the instanceof stops being in force here
 *     if (rand(20) + 1 >= 15  && isSuitableTarget((EntityLivingBase) collided, true)) { ...webs... }
 *     if (rand(10) + 1 >= 6   && isSuitableTarget((EntityLivingBase) collided, true)) { ...poison...}
 *     if (rand(12) + 1 >= 5   && isSuitableTarget((EntityLivingBase) collided, true)) { ...wither...}
 *
 * The test at the top guards only the first block. Everything after it runs for any entity at all,
 * and there are six casts down there. So a boat, a minecart, an arrow or an item frame touching this
 * spider is not a rare window during an attack animation -- it is roughly a one-in-three chance on
 * the first roll alone, every tick they stay in contact.
 *
 * WHY THE DICE AND NOT THE CASTS. Six casts is six injection points and no clean way to make any of
 * them return something safe: the value is handed to isSuitableTarget, which wants a living thing.
 * The dice are three calls to Math.random in one method, and one @Redirect covers all three. Zero
 * turns every roll into its lowest value, every comparison fails, and the three blocks are skipped
 * before a cast is ever reached.
 *
 * WHAT CHANGES. Against a living target every roll is the real one and every branch behaves exactly
 * as before. Against a boat the spider does not try to web, poison or wither it -- which it could
 * never do anyway, since the attempt was the crash. The swing packet and the collision push, which
 * sit outside all three blocks, still happen.
 */
@Mixin(targets = "com.tihyo.superheroes.entities.EntityRSpider", remap = false)
public abstract class MixinShsRSpiderCollide {

    private static boolean sondplaytweaks$announced = false;

    @Redirect(
        method = "func_82167_n",
        at = @At(value = "INVOKE", target = "Ljava/lang/Math;random()D"),
        require = 0,
        remap = false)
    private double sondplaytweaks$noRollForNonLiving(Entity collided) {
        if (!Cfg.superheroesCollideCastGuard) return Math.random();
        if (collided instanceof EntityLivingBase) return Math.random();
        if (!sondplaytweaks$announced) {
            sondplaytweaks$announced = true;
            Log.info("Superheroes: a Radioactive Spider walked into a "
                    + collided.getClass().getName() + ", which cannot be webbed or poisoned;"
                    + " skipping the three rolls instead of crashing the tick");
        }
        return 0.0D;
    }
}
