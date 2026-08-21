package com.sondplay.tweaks.mixins.late;

import com.sondplay.tweaks.Cfg;
import com.sondplay.tweaks.Stats;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Stops seventeen Advent of Ascension HUD renderers from allocating an object they never read.
 *
 * WHAT THEY DO. Every one of these opens `onTickRender` with
 *
 *     0: new           class net/nevermine/assist/ConfigurationHelper
 *     4: invokespecial ConfigurationHelper.<init>
 *     7: astore_1
 *
 * and `aload_1` never appears again. The object is built and dropped on the same frame. Its
 * constructor is `Object.<init>` and the class has no instance members at all — everything on it is
 * static — so the instance carries nothing and answers nothing. It is pure garbage.
 *
 * WHY IT MATTERS. This is before every guard in the method, so it happens even with the skill HUD
 * switched off. Seventeen renderers times sixty frames is about a thousand dead objects a second,
 * for a value nobody reads.
 *
 * ONE SHARED INSTANCE, NOT NULL. The first version of this returned null, reasoning that the only
 * instruction touching the reference is the `astore_1` that files it away — no field read, no call,
 * no null test. That reasoning was right about the mod and wrong about Mixin: a `@Redirect` on NEW
 * has its own null check and throws before the value ever reaches the method.
 *
 *     NullPointerException: @Redirect constructor handler
 *       hunterRenderer::sondplaytweaks$dontAllocate returned null
 *
 * So it hands back one shared instance instead. The class has no instance state at all — every
 * member on it is static — so every instance is interchangeable with every other, and sharing one
 * is indistinguishable from building seventeen. The allocation count per frame goes to zero after
 * the first, which was the whole point.
 */
@Mixin(targets = {
        "net.nevermine.resource.revenge.revengeRenderer",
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
public abstract class MixinAoAHudGarbage {

    /**
     * A instancia unica. Sem estado de instancia na classe, uma serve para todos - e o Mixin
     * exige um objeto de verdade aqui, nao aceita null.
     */
    private static final net.nevermine.assist.ConfigurationHelper SONDPLAYTWEAKS$UNICA =
            new net.nevermine.assist.ConfigurationHelper();

    @Redirect(
        method = "onTickRender",
        at = @At(value = "NEW", target = "()Lnet/nevermine/assist/ConfigurationHelper;"),
        require = 0)
    private net.nevermine.assist.ConfigurationHelper sondplaytweaks$dontAllocate() {
        // O tipo de retorno tem que ser exatamente o que o NEW constroi. Com Object o injetor
        // recusa o redirect e o patch nao aplica - em silencio, porque require = 0.
        if (!Cfg.aoaHudGarbage) {
            return new net.nevermine.assist.ConfigurationHelper();
        }
        Stats.aoaHudAllocSkipped.increment();
        return SONDPLAYTWEAKS$UNICA;
    }
}
