package com.sondplay.tweaks.mixins.late;

import com.sondplay.tweaks.Cfg;
import com.sondplay.tweaks.Log;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Stops Professor Zoom taking the world down when something that is not a living thing walks into her.
 *
 * THE DEFECT. collideWithEntity receives an Entity -- any entity, that is the vanilla signature --
 * and the mod casts it without asking:
 *
 *     if (isPunching == true && isSuitableTarget((EntityLivingBase) collided, true))
 *
 * The first half of the same method does ask, and gets it right:
 *
 *     if (collided instanceof EntityLiving && ...)
 *
 * so this is one missing test rather than a misunderstanding. It only fires while isPunching is set,
 * which is why it can go years without showing up: the mob has to be mid-swing at the moment
 * something inanimate touches her. On 22/08/26 that was an Et Futurum boat, and the server went down
 * inside the entity tick -- a boat, a minecart, an arrow, an item frame or a falling block does it
 * just as well.
 *
 * WHY THE SWITCH AND NOT THE HEAD OF THE METHOD. Cancelling collideWithEntity for everything that is
 * not a living thing would also cancel the two things after it that work today: the swing packet, and
 * the super call that hands the collision to vanilla and physically pushes the other entity. With
 * isPunching off, that whole path already runs correctly for a boat. Only the one branch is wrong,
 * so only the one branch is turned off -- by answering the question the branch asks, instead of
 * removing the branch.
 *
 * WHAT CHANGES. When she is mid-swing and the thing that touched her cannot take mob damage, she
 * does not try to damage it. Nothing else: the push still happens, the animation still plays, and
 * against a real target every branch behaves exactly as before.
 */
@Mixin(targets = "com.tihyo.superheroes.entities.EntityProfessorZoom", remap = false)
public abstract class MixinShsProfessorZoomCollide {

    private static boolean sondplaytweaks$announced = false;

    @Shadow(remap = false)
    private static boolean isPunching;

    @Redirect(
        method = "func_82167_n",
        at = @At(
            // Sem opcode de proposito: o ASM nao esta no classpath de compilacao por causa de uma
            // constante, e isPunching so e LIDO nestes metodos -- nenhum putstatic, conferido no
            // bytecode das seis classes. Sem escrita para casar, ler e a unica coisa que sobra.
            value = "FIELD",
            target = "Lcom/tihyo/superheroes/entities/EntityProfessorZoom;isPunching:Z"),
        require = 0,
        remap = false)
    private boolean sondplaytweaks$punchOnlyLiving(Entity collided) {
        if (!Cfg.superheroesCollideCastGuard) return isPunching;
        if (isPunching && !(collided instanceof EntityLivingBase)) {
            if (!sondplaytweaks$announced) {
                sondplaytweaks$announced = true;
                Log.info("Superheroes: ProfessorZoom swung at a "
                        + collided.getClass().getName() + ", which is not an EntityLivingBase -- skipping the hit"
                        + " instead of crashing the tick");
            }
            return false;
        }
        return isPunching;
    }
}
