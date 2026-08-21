package com.sondplay.tweaks.mixins.late;

import com.sondplay.tweaks.Cfg;
import com.sondplay.tweaks.Stats;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Shares one ScaledResolution between the twenty-three Advent of Ascension HUD renderers instead of
 * building one each.
 *
 * WHAT THEY DO. Every renderer builds its own `new ScaledResolution(mc, width, height)` and then
 * asks it exactly two questions — `getScaledWidth` and `getScaledHeight`. Twenty-three objects per
 * frame for two numbers that are the same for all of them, because they are all handed the same
 * `mc.displayWidth` and `mc.displayHeight`.
 *
 * WHY A CACHE IS CORRECT HERE. ScaledResolution computes everything in its constructor from three
 * inputs — the two display dimensions and the gui scale option — and exposes no mutator. Two
 * instances built from the same three inputs are interchangeable. So the cache is keyed on exactly
 * those three: change the window size or the GUI scale and the next call builds a fresh one.
 *
 * Reading the gui scale matters. Keying on width and height alone would hand back a stale object
 * after the player changes the scale in the options without resizing the window, and the HUD would
 * draw at the old scale until the next resize.
 *
 * SINGLE THREAD BY CONSTRUCTION. All of this runs on the render thread inside a tick event, so
 * plain fields are enough — no synchronisation, no volatile.
 */
@Mixin(targets = {
        "net.nevermine.resource.boss.bossBarRenderer",
        "net.nevermine.resource.creation.creationRenderer",
        "net.nevermine.resource.energy.energyRenderer",
        "net.nevermine.resource.rage.rageRenderer",
        "net.nevermine.resource.revenge.revengeRenderer",
        "net.nevermine.resource.soulpower.soulPowerRenderer",
        "net.nevermine.resource.tribute.tributeRenderer",
        "net.nevermine.skill.anima.animaRenderer",
        "net.nevermine.skill.augury.auguryRenderer",
        "net.nevermine.skill.butchery.butcheryRenderer",
        "net.nevermine.skill.creation.creationSkillRenderer",
        "net.nevermine.skill.expedition.expeditionRenderer",
        "net.nevermine.skill.extraction.extractionRenderer",
        "net.nevermine.skill.foraging.foragingRenderer",
        "net.nevermine.skill.hauling.haulingRenderer",
        "net.nevermine.skill.hermetism.hermetismRenderer",
        "net.nevermine.skill.hunter.hunterRenderer",
        "net.nevermine.skill.infusion.infusionRenderer",
        "net.nevermine.skill.innervation.innervationRenderer",
        "net.nevermine.skill.logging.loggingRenderer",
        "net.nevermine.skill.robbery.robberyRenderer",
        "net.nevermine.skill.runation.runationRenderer",
        "net.nevermine.skill.vulcanism.vulcanismRenderer"
}, remap = false)
public abstract class MixinAoAHudScaled {

    private static ScaledResolution sondplaytweaks$cache;
    private static int sondplaytweaks$w = -1;
    private static int sondplaytweaks$h = -1;
    private static int sondplaytweaks$escala = -1;

    @Redirect(
        method = "onTickRender",
        at = @At(value = "NEW",
                 target = "(Lnet/minecraft/client/Minecraft;II)Lnet/minecraft/client/gui/ScaledResolution;"),
        require = 0)
    private ScaledResolution sondplaytweaks$shared(Minecraft mc, int largura, int altura) {
        if (!Cfg.aoaHudScaledCache) {
            return new ScaledResolution(mc, largura, altura);
        }

        int escala = mc.field_71474_y == null ? -1 : mc.field_71474_y.field_74335_Z;
        if (sondplaytweaks$cache == null
                || largura != sondplaytweaks$w
                || altura != sondplaytweaks$h
                || escala != sondplaytweaks$escala) {
            sondplaytweaks$cache = new ScaledResolution(mc, largura, altura);
            sondplaytweaks$w = largura;
            sondplaytweaks$h = altura;
            sondplaytweaks$escala = escala;
            return sondplaytweaks$cache;
        }

        Stats.aoaHudScaledReused.increment();
        return sondplaytweaks$cache;
    }
}
