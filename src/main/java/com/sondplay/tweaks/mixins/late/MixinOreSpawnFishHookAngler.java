package com.sondplay.tweaks.mixins.late;

import com.sondplay.tweaks.Cfg;
import com.sondplay.tweaks.Log;
import net.minecraft.entity.projectile.EntityFishHook;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Removes an OreSpawn fishing bobber that has no angler, instead of letting it crash the tick.
 *
 * THE DEFECT, AND WHERE IT COMES FROM. UltimateFishHook extends vanilla's EntityFishHook and
 * inherits its angler field, which vanilla never writes to NBT. It does not have to: in ordinary
 * play the bobber is built by the constructor that takes the player, and it is removed when the rod
 * leaves their hand. What vanilla did not account for is the bobber outliving the save.
 *
 * The mod registers the entity, which means the no-argument constructor exists and the game will use
 * it to rebuild the bobber out of a chunk file. Everything else comes back; the angler does not,
 * because it was never written. The first tick then reads getHeldItem off it with no test and takes
 * the world down. Quitting while a line is in the water is the whole recipe.
 *
 * WHAT THIS DOES. If there is no angler, the bobber is removed and the tick ends there. That is
 * what the very next lines of the same method already do for a bobber whose angler has put the rod
 * away, so it is the behaviour the mod itself chose for a bobber with nobody holding it -- reached
 * one test earlier. A bobber with an angler never enters this at all.
 *
 * VANILLA'S OWN BOBBER HAS THE SAME HOLE and is not touched here: no mixin in this mod targets a
 * vanilla class, because a hard target on EntityFishHook is a fight with every other mod that wants
 * the same method.
 */
@Mixin(targets = "danger.orespawn.UltimateFishHook", remap = false)
public abstract class MixinOreSpawnFishHookAngler extends EntityFishHook {

    private MixinOreSpawnFishHookAngler() { super(null); }

    private static boolean sondplaytweaks$announced = false;

    @Inject(method = "func_70071_h_", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void sondplaytweaks$dropAnglerlessHook(CallbackInfo ci) {
        if (!Cfg.orespawnFishHookAnglerGuard) return;
        if (this.field_146042_b != null) return;
        if (!sondplaytweaks$announced) {
            sondplaytweaks$announced = true;
            Log.info("OreSpawn: an UltimateFishHook came back with no angler (the field is never"
                    + " written to NBT); removing it instead of crashing the tick");
        }
        this.func_70106_y();
        ci.cancel();
    }
}
