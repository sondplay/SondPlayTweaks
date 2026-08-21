package com.sondplay.tweaks.mixins.late;

import com.sondplay.tweaks.Cfg;
import com.sondplay.tweaks.Stats;
import net.minecraft.entity.IEntityLivingData;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.nbt.NBTTagCompound;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Stops Wakanda citizens from rendering as villagers belonging to other mods.
 *
 * THE BUG. `RenderWakandaNative.getEntityTexture` is a `tableswitch` over the entity's villager
 * profession:
 *
 *     0 -> male1   1 -> female2   2 -> female3   3 -> female1   4 -> male3
 *     default -> VillagerRegistry.getVillagerSkin(profession, wakandaM2Textures)
 *
 * and `getVillagerSkin(id, fallback)` returns `newVillagers.get(id)` — *another mod's texture* —
 * whenever that id belongs to a registered modded profession.
 *
 * The profession is set in `EntityWakandaNative.onSpawnWithEgg`, which calls
 * `VillagerRegistry.applyRandomTrade`. Forge's implementation is:
 *
 *     int trade = rand.nextInt(5 + newVillagerIds.size());
 *     setProfession(trade < 5 ? trade : newVillagerIds.get(trade - 5));
 *
 * Eight mods in this pack register a villager profession — ArchitectureCraft, Forestry,
 * MineFactory Reloaded, OpenBlocks, ProjectBlue, Railcraft, rftools and Tinkers' Construct. So the
 * roll is over far more than five, and most citizens land outside the mod's own five skins. Roughly
 * half of them come out wearing some other mod's villager. That is the "broken on some and not on
 * others" exactly.
 *
 * `EntityWakandaSoldier` is unaffected — its render returns one fixed ResourceLocation.
 *
 * THE FIX. Clamp the profession back into 0..4 after it is assigned, both on spawn and when an
 * already-broken citizen is loaded from disk. Rerolling within the mod's own five keeps the variety
 * the author intended.
 *
 * WHY THIS DOES NOT TOUCH TRADES. `addDefaultEquipmentAndRecipies` is called with a constant in this
 * entity, so profession here only ever selects a skin. Nothing about buying or selling changes.
 *
 * WHY LATE AND NOT EARLY. The target belongs to Superheroes Unlimited, so its class does not exist
 * during the LaunchWrapper phase.
 */
@Mixin(targets = "com.tihyo.superheroes.entities.EntityWakandaNative", remap = false)
public abstract class MixinWakandaNativeSkin {

    /** The five professions the mod actually ships a texture for. */
    private static final int SKINS = 5;

    private void sondplaytweaks$clampProfession() {
        if (!Cfg.wakandaCitizenSkin) return;

        EntityVillager self = (EntityVillager) (Object) this;
        int profession = self.func_70946_n();
        if (profession >= 0 && profession < SKINS) return;

        self.func_70938_b(self.field_70170_p.field_73012_v.nextInt(SKINS));
        Stats.wakandaSkinFixed.increment();
    }

    @Inject(method = "func_110161_a", at = @At("RETURN"), remap = true)
    private void sondplaytweaks$onSpawn(IEntityLivingData data,
                                        CallbackInfoReturnable<IEntityLivingData> cir) {
        sondplaytweaks$clampProfession();
    }

    @Inject(method = "func_70037_a", at = @At("RETURN"), remap = true)
    private void sondplaytweaks$onLoad(NBTTagCompound nbt, CallbackInfo ci) {
        sondplaytweaks$clampProfession();
    }
}
