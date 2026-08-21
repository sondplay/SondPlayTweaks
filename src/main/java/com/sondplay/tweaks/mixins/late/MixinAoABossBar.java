package com.sondplay.tweaks.mixins.late;

import com.sondplay.tweaks.Cfg;
import com.sondplay.tweaks.Stats;
import net.minecraft.util.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Stops the AoA boss bar from building forty-five texture paths from scratch on every frame it draws.
 *
 * WHAT IT DOES. `bossBarRenderer.onTickRender` has one `new ResourceLocation(...)` per boss — forty
 * five of them — each immediately handed to `bindTexture` and then dropped. A `ResourceLocation`
 * constructor splits the string on ':' and keeps two substrings, so every frame of a boss fight
 * allocates a hundred and thirty-five short-lived objects for a value that is a constant.
 *
 * The renderer does return early when no boss is active, so this costs nothing while walking around.
 * It costs during the fight, which is when the frame budget is already worst.
 *
 * NOT PART OF THE EXISTING PATCH. The `AoAHudHooks` already in this jar — the one that draws one
 * frame in three and replaces text drawing with a no-op — covers twenty of the mod's twenty-three
 * HUD renderers. This one, the tribute bar and the revenge bar are outside it. The other two are
 * one and four binds behind a `currentScreen` guard and are not worth touching; this one is not.
 *
 * WHY NOT JUST THROTTLE IT TOO. Because it is a health bar in a boss fight. A bar that updates every
 * third frame reads as the game stuttering, and the fix is supposed to be invisible. Interning the
 * paths removes the cost without changing a single pixel or a single frame.
 *
 * The map only ever sees the forty-five literals compiled into the method, so it stops growing after
 * the first fight and no eviction is needed. Concurrent rather than plain because a
 * corrupted HashMap does not throw, it spins forever, and that is not a risk worth
 * taking to save a field read on a map that is written forty-five times ever.
 */
@Mixin(targets = "net.nevermine.resource.boss.bossBarRenderer", remap = false)
public abstract class MixinAoABossBar {

    private static final Map<String, ResourceLocation> SONDPLAYTWEAKS$CACHE =
            new ConcurrentHashMap<String, ResourceLocation>(64);

    @Redirect(
        method = "onTickRender",
        at = @At(value = "NEW", target = "(Ljava/lang/String;)Lnet/minecraft/util/ResourceLocation;"),
        require = 0)
    private ResourceLocation sondplaytweaks$interned(String path) {
        if (!Cfg.aoaBossBarCache) return new ResourceLocation(path);

        ResourceLocation cached = SONDPLAYTWEAKS$CACHE.get(path);
        if (cached == null) {
            cached = new ResourceLocation(path);
            SONDPLAYTWEAKS$CACHE.put(path, cached);
        } else {
            Stats.aoaBossBarReused.increment();
        }
        return cached;
    }
}
