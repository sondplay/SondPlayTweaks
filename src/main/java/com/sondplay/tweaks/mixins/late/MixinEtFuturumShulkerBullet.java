package com.sondplay.tweaks.mixins.late;

import com.sondplay.tweaks.Cfg;
import com.sondplay.tweaks.Log;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Stops an Et Futurum shulker bullet from taking the world down when levitation was never
 * registered.
 *
 * THE DEFECT. Et Futurum registers its levitation potion only inside the shulker switch:
 *
 *     if (ConfigEntities.enableShulker) {
 *         levitation = new PotionLevitation("levitation", levitationID, ...);
 *     }
 *
 * and its own config says as much — "since this is essential for Shulkers, this is tied to Shulkers
 * being enabled instead of having its own option". But EntityShulkerBullet.bulletHit reads the field
 * with no guard at all:
 *
 *     if (target.attackEntityFrom(source, 4) && mop.entityHit instanceof EntityLivingBase)
 *         ((EntityLivingBase) mop.entityHit).addPotionEffect(
 *             new PotionEffect(ModPotions.levitation.getId(), 200));
 *
 * With enableShulker off that field is null, the read throws inside the entity tick, and Forge turns
 * a ticking-entity exception into a crash. It cost two sessions on 18/08/26.
 *
 * WHY THE ID CANNOT BE TRUSTED AS A MARKER. The first attempt at this passed -1 out of getId and had
 * the second redirect look for it. It did not survive: EndlessIDs mixes into PotionEffect to widen
 * the id space, and by the time the effect reached addPotionEffect the -1 had become an ordinary
 * in-range index — into a slot that is null, which is a different crash in the same tick:
 *
 *     Potion.field_76425_a[PotionEffect.func_76456_a()] is null
 *
 * So the second redirect no longer looks for a value it wrote. It asks the question the caller was
 * always going to ask — does this id name a potion that exists — and answers it before
 * onNewPotionEffect indexes the table blind. That also covers any other unregistered potion, not
 * only this one.
 *
 * WHAT CHANGES. The damage is dealt before this line and is untouched. Only the levitation is
 * skipped, which is the one thing the pack cannot deliver anyway.
 *
 * The other repair — switching enableShulker on — would register the potion, and also add the mob,
 * its box, its item and its spawning. That is a content change nobody asked for.
 */
@Mixin(targets = "ganymedes01.etfuturum.entities.EntityShulkerBullet", remap = false)
public abstract class MixinEtFuturumShulkerBullet {

    private static boolean sondplaytweaks$announced = false;

    /** Only has to stop the null read; what it returns is checked again below. */
    @Redirect(
        method = "bulletHit",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/potion/Potion;func_76396_c()I"),
        require = 0,
        remap = false)
    private int sondplaytweaks$levitationId(Potion potion) {
        if (potion != null) return potion.func_76396_c();
        // Switched off means the original behaviour, and the original behaviour here is the NPE.
        if (!Cfg.etfuturumShulkerBulletGuard) return potion.func_76396_c();
        if (!sondplaytweaks$announced) {
            sondplaytweaks$announced = true;
            Log.info("Et Futurum: a shulker bullet hit something but levitation was never registered"
                    + " (enableShulker is off); dealing the damage and skipping the effect");
        }
        return -1;
    }

    /** Applies the effect only if its id actually names a registered potion. */
    @Redirect(
        method = "bulletHit",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/entity/EntityLivingBase;func_70690_d(Lnet/minecraft/potion/PotionEffect;)V"),
        require = 0,
        remap = false)
    private void sondplaytweaks$applyIfRegistered(EntityLivingBase target, PotionEffect effect) {
        if (!Cfg.etfuturumShulkerBulletGuard) {
            target.func_70690_d(effect);
            return;
        }
        if (effect == null) return;

        int id = effect.func_76456_a();
        Potion[] tabela = Potion.field_76425_a;
        if (tabela == null || id < 0 || id >= tabela.length || tabela[id] == null) return;

        target.func_70690_d(effect);
    }
}
