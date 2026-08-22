package com.sondplay.tweaks.mixins.late;

import com.sondplay.tweaks.Cfg;
import com.sondplay.tweaks.Log;
import net.minecraft.entity.passive.EntityTameable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Stops the Mark VII Pod from taking the world down when its owner is not there.
 *
 * THE DEFECT. Six instructions into its onLivingUpdate the pod does
 *
 *     this.posY = this.getOwner().posY;
 *
 * with no test at all, and getOwner on a tamed entity is
 *
 *     this.worldObj.getPlayerEntityByName(this.getOwnerName())
 *
 * which is null the moment that player is not in this world -- logged out, in another dimension, or
 * dead and not yet respawned. The same method does test further down, at the point where it casts
 * the owner to EntityPlayer, so the omission is at the top and not everywhere. The pod is the only
 * one of the Iron Man entities with the hole: the thirty-odd Mark armours all reach for the owner
 * behind an ifnull.
 *
 * It came out of a bench sweep on 22/08/26, where the pod was spawned with no owner at all, but
 * nothing about it needs a bench: a pod summoned in the overworld and an owner who steps through a
 * nether portal is the same null.
 *
 * WHY THE WHOLE UPDATE IS CANCELLED, WHICH IS MORE THAN THE TWO BAD LINES. The two reads cannot be
 * redirected around: a redirect on getOwner applies to every call in the method, and one of the
 * others is cast to EntityPlayer, so anything non-null we could return there is a ClassCastException
 * and null is the crash we started with. Cancelling is the honest option left, and it is defensible
 * on its own terms -- with no owner there is nothing for the pod to follow, and the method it skips
 * is entirely about following. The pod hangs where it is and picks up again the moment its owner is
 * back in the world.
 */
@Mixin(targets = "com.tihyo.superheroes.entities.EntityMark7Pod", remap = false)
public abstract class MixinShsMark7PodOwner extends EntityTameable {

    private MixinShsMark7PodOwner() { super(null); }

    private static boolean sondplaytweaks$announced = false;

    @Inject(method = "func_70636_d", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void sondplaytweaks$waitForOwner(CallbackInfo ci) {
        if (!Cfg.superheroesOwnerlessGuard) return;
        if (this.func_70902_q() != null) return;
        if (!sondplaytweaks$announced) {
            sondplaytweaks$announced = true;
            Log.info("Superheroes: a Mark VII Pod has no owner in this world -- holding it still"
                    + " instead of crashing the tick; it resumes when the owner is back");
        }
        ci.cancel();
    }
}
