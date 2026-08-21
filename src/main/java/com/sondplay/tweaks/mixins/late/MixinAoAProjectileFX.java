package com.sondplay.tweaks.mixins.late;

import com.sondplay.tweaks.Cfg;
import com.sondplay.tweaks.Stats;
import net.minecraft.client.particle.EffectRenderer;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Stops 107 AoA projectiles from pushing their trail particles into the client's renderer from the
 * server thread.
 *
 * WHAT THEY DO. Every one of these calls
 * `FMLClientHandler.instance().getClient().effectRenderer.addEffect(new ...FX(...))` inside
 * `onEntityUpdate`, with no `world.isRemote` test. On an integrated server that method runs twice
 * per tick per projectile — once on each side — and both runs reach the same `EffectRenderer`.
 *
 * The mod knows better elsewhere: `EntityStickyBomb`, `EntityBlastBomb`, `EntityIonShot`,
 * `EntityOdiousBeam` and `EntityReturningGrenade` do guard the call. Those five are the intent; the
 * other 102 are the oversight.
 *
 * THREE PROBLEMS, ONE CAUSE. The server-side run allocates particles nobody will ever draw; it
 * mutates the renderer's ArrayList from the wrong thread, which is a plain data race; and once that
 * list reaches four thousand entries every further add does a `remove(0)`, an O(n) arraycopy. The
 * third is what turns a waste into a cost.
 *
 * WHY THIS AND NOT CANCELLING THE METHOD. The obvious fix is to cancel `onEntityUpdate` outright
 * when the world is not remote. That breaks things: 18 of these classes write real state inside
 * that method — `explosionRadius` in 13 of them, `shot1`/`shot2`/`switch1`/`switch2` in 5. Cancel
 * it and the explosion fires with a stale radius. Redirecting the single call that is genuinely
 * client-only leaves every other instruction, including those writes, running exactly as before.
 *
 * The `EntityFX` object is still constructed on the server and immediately dropped. Removing that
 * allocation too would mean skipping the constructor, which is where the jitter draws come from, and
 * skipping those would shift the entity's random stream. Not worth it — the allocation is cheap, the
 * race and the arraycopy were the expensive part.
 */
@Mixin(targets = {
        "net.nevermine.projectiles.cannon.EntityAncientDischarger",
        "net.nevermine.projectiles.cannon.EntityBoomBall",
        "net.nevermine.projectiles.cannon.EntityBoomCannonGrenade",
        "net.nevermine.projectiles.cannon.EntityEnergyShot",
        "net.nevermine.projectiles.cannon.EntityFloroRPG",
        "net.nevermine.projectiles.cannon.EntityFungalBall",
        "net.nevermine.projectiles.cannon.EntityGoldenCannonball",
        "net.nevermine.projectiles.cannon.EntityMoonCannonShot",
        "net.nevermine.projectiles.cannon.EntityRPGShot",
        "net.nevermine.projectiles.cannon.EntityReturningGrenade",
        "net.nevermine.projectiles.cannon.EntityRockFragmentFungal",
        "net.nevermine.projectiles.cannon.EntityWaterBalloonBomb",
        "net.nevermine.projectiles.enemy.EntityBamShot",
        "net.nevermine.projectiles.enemy.EntityBaronessShot",
        "net.nevermine.projectiles.enemy.EntityBloodball",
        "net.nevermine.projectiles.enemy.EntityClownShot",
        "net.nevermine.projectiles.enemy.EntityClunkheadShot",
        "net.nevermine.projectiles.enemy.EntityConstructShot",
        "net.nevermine.projectiles.enemy.EntityCraexxeusNuke",
        "net.nevermine.projectiles.enemy.EntityCraexxeusShot",
        "net.nevermine.projectiles.enemy.EntityCreepTube",
        "net.nevermine.projectiles.enemy.EntityCreeperShot",
        "net.nevermine.projectiles.enemy.EntityDestructorShot",
        "net.nevermine.projectiles.enemy.EntityFungiShot",
        "net.nevermine.projectiles.enemy.EntityGuardianProjectileBlue",
        "net.nevermine.projectiles.enemy.EntityGuardianProjectileGreen",
        "net.nevermine.projectiles.enemy.EntityGuardianProjectileRed",
        "net.nevermine.projectiles.enemy.EntityGuardianProjectileYellow",
        "net.nevermine.projectiles.enemy.EntityHagShot",
        "net.nevermine.projectiles.enemy.EntityLelyetianShot",
        "net.nevermine.projectiles.enemy.EntityMagicBall",
        "net.nevermine.projectiles.enemy.EntityMagicBallSeaTroll",
        "net.nevermine.projectiles.enemy.EntityMagicBallWither",
        "net.nevermine.projectiles.enemy.EntityMechShot",
        "net.nevermine.projectiles.enemy.EntityMiskelShot",
        "net.nevermine.projectiles.enemy.EntityPenumbraShot",
        "net.nevermine.projectiles.enemy.EntityReaperShot",
        "net.nevermine.projectiles.enemy.EntityRunicGuardianShot",
        "net.nevermine.projectiles.enemy.EntitySkelemanShot",
        "net.nevermine.projectiles.enemy.EntitySpectralShot",
        "net.nevermine.projectiles.enemy.EntitySurgeBlue",
        "net.nevermine.projectiles.enemy.EntitySurgeRed",
        "net.nevermine.projectiles.energy.EntityBloodDrainShot",
        "net.nevermine.projectiles.energy.EntityConfetti",
        "net.nevermine.projectiles.energy.EntityDeathRayShot",
        "net.nevermine.projectiles.energy.EntityDestroyerShot",
        "net.nevermine.projectiles.energy.EntityDoomShot",
        "net.nevermine.projectiles.energy.EntityGoldBringer",
        "net.nevermine.projectiles.energy.EntityIceBlastShot",
        "net.nevermine.projectiles.energy.EntityIonShot",
        "net.nevermine.projectiles.energy.EntityIroMineShot",
        "net.nevermine.projectiles.energy.EntityLightBlaster",
        "net.nevermine.projectiles.energy.EntityLightSpark",
        "net.nevermine.projectiles.energy.EntityMindShot",
        "net.nevermine.projectiles.energy.EntityMoonDestroyer",
        "net.nevermine.projectiles.energy.EntityMoonShineShot",
        "net.nevermine.projectiles.energy.EntityOdiousBeam",
        "net.nevermine.projectiles.energy.EntityParalyzerShot",
        "net.nevermine.projectiles.energy.EntityPowerRayShot",
        "net.nevermine.projectiles.energy.EntityReefShot",
        "net.nevermine.projectiles.energy.EntityShyreShot",
        "net.nevermine.projectiles.energy.EntitySoulSparkShot",
        "net.nevermine.projectiles.energy.EntitySwarmShot",
        "net.nevermine.projectiles.energy.EntityToxicShot",
        "net.nevermine.projectiles.energy.EntityVortex",
        "net.nevermine.projectiles.energy.EntityWinder",
        "net.nevermine.projectiles.energy.EntityWitherPierce",
        "net.nevermine.projectiles.gun.EntityFloroMetalPellet",
        "net.nevermine.projectiles.gun.EntityGoldenBullet",
        "net.nevermine.projectiles.gun.EntityIominatorShot",
        "net.nevermine.projectiles.gun.EntityLightSlug",
        "net.nevermine.projectiles.gun.EntityMetalFungShot",
        "net.nevermine.projectiles.gun.EntityMetalPelletFire",
        "net.nevermine.projectiles.gun.EntityMoonMaker",
        "net.nevermine.projectiles.gun.EntitySkeletalPellet",
        "net.nevermine.projectiles.gun.EntitySpineShot",
        "net.nevermine.projectiles.gun.EntitySwarmShot",
        "net.nevermine.projectiles.gun.EntityTigerShot",
        "net.nevermine.projectiles.staff.EntityFireflyStaff",
        "net.nevermine.projectiles.staff.EntityHauntersShot",
        "net.nevermine.projectiles.staff.EntityLyonicShot",
        "net.nevermine.projectiles.staff.EntityPolymorphShot",
        "net.nevermine.projectiles.staff.EntityPrimordialShot",
        "net.nevermine.projectiles.staff.EntityRosidianShot",
        "net.nevermine.projectiles.staff.EntityStaffAquatic",
        "net.nevermine.projectiles.staff.EntityStaffBaron",
        "net.nevermine.projectiles.staff.EntityStaffFire",
        "net.nevermine.projectiles.staff.EntityStaffGhoul",
        "net.nevermine.projectiles.staff.EntityStaffMecha",
        "net.nevermine.projectiles.staff.EntityStaffPoison",
        "net.nevermine.projectiles.staff.EntityStaffPower",
        "net.nevermine.projectiles.staff.EntityStaffWater",
        "net.nevermine.projectiles.staff.EntityStaffWind",
        "net.nevermine.projectiles.staff.EntityStaffWither",
        "net.nevermine.projectiles.staff.EntitySunEmitter",
        "net.nevermine.projectiles.staff.EntitySunShot",
        "net.nevermine.projectiles.sticky.EntityBlastBomb",
        "net.nevermine.projectiles.sticky.EntityErebonShot",
        "net.nevermine.projectiles.sticky.EntityErebonStickler",
        "net.nevermine.projectiles.sticky.EntityLuxonShot",
        "net.nevermine.projectiles.sticky.EntityLuxonStickler",
        "net.nevermine.projectiles.sticky.EntityPlutonShot",
        "net.nevermine.projectiles.sticky.EntityPlutonStickler",
        "net.nevermine.projectiles.sticky.EntitySelyanShot",
        "net.nevermine.projectiles.sticky.EntitySelyanStickler",
        "net.nevermine.projectiles.sticky.EntityStickyBomb",
        "net.nevermine.projectiles.throwable.EntityHellFireProjectile"
}, remap = false)
public abstract class MixinAoAProjectileFX {

    @Redirect(
        method = "func_70030_z",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/particle/EffectRenderer;func_78873_a"
                   + "(Lnet/minecraft/client/particle/EntityFX;)V"),
        require = 0)
    private void sondplaytweaks$clientSideOnly(EffectRenderer renderer, EntityFX particle) {
        if (!Cfg.aoaProjectileParticles || ((Entity) (Object) this).field_70170_p.field_72995_K) {
            renderer.func_78873_a(particle);
            return;
        }
        Stats.aoaParticlesDropped.increment();
    }
}
