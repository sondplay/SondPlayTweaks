package com.sondplay.tweaks.mixins.late;

import com.sondplay.tweaks.Cfg;
import com.sondplay.tweaks.Log;
import net.minecraft.entity.player.EntityPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Makes a familiar notice that its owner died and came back as a different object.
 *
 * THE SYMPTOM. Die with a familiar equipped and it keeps following you, the guide still shows it
 * equipped, and every one of its powers stops working. Rana is the clearest case: her whole ability
 * is two writes on the owner,
 *
 *     this.player.fallDistance = 0.0F;                       // FamiliarRana.updateAbility
 *     if (holding jump && p.motionY > 0) p.motionY += 0.067;  // ClientProxy.checkRanaAbility
 *
 * and after a death both land on a player that no longer exists.
 *
 * WHY. On 1.7.10 a respawn destroys the EntityPlayer and builds a new one. `Familiar` caches its
 * owner in a public `player` field, filled once in `spawn(EntityPlayer)`, and the only place that
 * refills it is guarded on the field being NULL:
 *
 *     if (world.isRemote) {
 *         if (this.player == null) {          // a stale non-null reference never qualifies
 *             this.player = getOwner();
 *         }
 *     }
 *
 * So a reference that is merely wrong is kept forever. `getOwner()` resolves by name through
 * `World.getPlayerEntityByName` and would return the right object every time — the class simply
 * never asks it again.
 *
 * WHY IT STILL FOLLOWS YOU, which is what makes the bug look like a lie: a familiar's position is
 * server-authoritative. The model stays glued to you because the server sends its coordinates,
 * while the ability runs against the cached reference and does nothing.
 *
 * WHERE THE FIX GOES. `onUpdate` is `func_70636_d` literally in the shipped jar — this mod was
 * compiled against SRG names, so no remapping is wanted anywhere here.
 *
 * BOTH SIDES ON PURPOSE. The powers are lost on the client, but the same stale field is what makes
 * the server-side familiar kill itself:
 *
 *     if (this.player.isDead && !world.isRemote) setDead();
 *
 * With the reference refreshed, the familiar simply survives the respawn instead of dying and being
 * re-equipped a tick later by `FamiliarWatcherServer.onTickInGame`. That path still exists and still
 * handles the case this one cannot — a respawn into another dimension, which the watcher catches by
 * comparing dimension ids.
 *
 * NEVER WRITES NULL. `onUpdate` returns immediately when `player` is null, so nulling the field
 * would freeze the familiar in place. If the owner cannot be resolved this tick — different
 * dimension, not loaded yet — the old reference is left alone and the next tick tries again.
 *
 * This targets the base class in FamiliarsAPI, so it covers the DefaultMobPack, the ExtendedFamPack
 * and the HerobrineFamPack in one go. `require = 0` so a jar without this exact method degrades to
 * "the patch does nothing" rather than refusing to boot.
 */
@Mixin(targets = "de.pitman87.FamiliarsAPI.common.entity.Familiar", remap = false)
public abstract class MixinFamiliarOwnerRelink {

    @Shadow
    public EntityPlayer player;

    @Shadow
    public abstract EntityPlayer getOwner();

    private static boolean sondplaytweaks$announced = false;

    @Inject(method = "func_70636_d", at = @At("HEAD"), require = 0, remap = false)
    private void sondplaytweaks$relinkOwner(CallbackInfo ci) {
        if (!Cfg.familiarsRelinkOnRespawn) return;

        EntityPlayer cached = this.player;
        if (cached == null) return;               // the mod already handles this case itself

        /*
         * Identity, not isDead. The first draft of this checked `cached.isDead` as a cheap early
         * out, which would have made the patch a no-op exactly where it matters: on the client the
         * old EntityClientPlayerMP is dropped and replaced when the respawn packet arrives, and it
         * is not reliably flagged dead first. A stale-but-not-dead reference is the normal case.
         *
         * The comparison costs one walk of the world's player list — one entry in single player,
         * one String equals — for one familiar. Not worth optimising around.
         */
        EntityPlayer current = getOwner();
        if (current == null || current == cached) return;

        this.player = current;

        if (!sondplaytweaks$announced) {
            sondplaytweaks$announced = true;
            Log.info("familiar owner relinked after respawn (" + cached.getClass().getSimpleName()
                    + " -> " + current.getClass().getSimpleName() + ")");
        }
    }
}
