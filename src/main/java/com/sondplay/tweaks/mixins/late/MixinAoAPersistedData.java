package com.sondplay.tweaks.mixins.late;

import com.sondplay.tweaks.Cfg;
import com.sondplay.tweaks.Log;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.Iterator;

/**
 * Stops Advent of Ascension from deleting every other mod's data out of the player's PlayerPersisted
 * tag on every save.
 *
 * WHAT PlayerPersisted IS. Forge gives each entity a free-form NBT compound, reachable as
 * getEntityData() and written to the save file under "ForgeData". One key inside it is special:
 * EntityPlayer.clonePlayer copies "PlayerPersisted" — and only that — from the dying player onto the
 * fresh one at respawn. So it is the one place a mod can put player data that has to survive death,
 * and a lot of mods do. It is shared ground: every mod owns its own keys inside it and nobody owns
 * the compound itself.
 *
 * WHAT AoA DOES. PlayerContainer.saveNBTSkillData, saveNBTTributeData and saveNBTPortalReturnData
 * all end the same way:
 *
 *     NBTTagCompound persisted = tag.getCompoundTag("PlayerPersisted");   // from the ARGUMENT
 *     ... write AoA's own keys into persisted ...
 *     tag.setTag("PlayerPersisted", persisted);
 *     player.getEntityData().setTag("PlayerPersisted", persisted);        // <- overwrites the shared one
 *
 * The compound it builds comes from the argument, not from getEntityData(), so the last line does
 * not update the shared compound — it REPLACES it with one that has only AoA's keys in it.
 *
 * WHY THAT LANDS ON DISK. Forge's Entity.writeToNBT hands each IExtendedEntityProperties the
 * entity's ROOT nbt compound, which has no "PlayerPersisted" at top level — PlayerPersisted lives
 * one level down, inside ForgeData. So on that path the compound AoA builds starts out empty, and
 * the write throws away everything anyone else had stored. writeToNBT runs on every autosave, every
 * logout and every dimension change, so it happened constantly.
 *
 * HOW IT WAS FOUND. The saved player file carried the signature of exactly this bug: ForgeData ->
 * PlayerPersisted held eighteen keys and all eighteen were AoA's, while Morph's "MorphSave" and Hats'
 * "Hats_unlocked" / "Hats_wornHat" / "Hats_hatMode" / "Hats_colour*" were absent. And, because
 * `tag.setTag("PlayerPersisted", ...)` writes into the root, the file also had an orphan
 * "PlayerPersisted" at top level, a sibling of ForgeData and byte-identical to it. Sweeping all 186
 * mod jars for the string turned up eleven others that touch the tag; every one of them reads and
 * writes through getEntityData(), so their write is the same object going back in and harms nobody.
 * AoA is alone in this.
 *
 * WHAT THIS PATCH DOES. It redirects setTag inside those three methods. Any key but
 * "PlayerPersisted" is passed straight through. For "PlayerPersisted" it keeps the compound already
 * in place and copies the incoming keys into it, instead of swapping the whole compound out. AoA
 * ends up with every key it wrote, at the value it wrote, in both places it wrote them — from AoA's
 * side nothing changes at all — and the keys belonging to other mods stay where they were.
 *
 * WHY REDIRECT AND NOT SOMETHING SIMPLER. Reaching for getEntityData() from our own code is not
 * possible here: the build resolves net.minecraft.* against the vanilla jar first, so that
 * Forge-added method is not on the compile classpath (see the classpath note in build.sh). Going
 * through the setTag call gives us the real compound as the redirect's receiver without ever naming
 * the method.
 *
 * The rule is written against the key name rather than a call ordinal on purpose. All three methods
 * call setTag three times, and only the shape of the call — which compound, under which name —
 * decides what is safe, so testing that shape is both shorter and less likely to break if the jar
 * is ever repatched.
 *
 * WHAT IT DOES NOT DO. It stops the loss; it does not undo it. Anything already dropped from a saved
 * player file is gone and has to be re-earned or restored from a backup of the world.
 */
@Mixin(targets = "net.nevermine.container.PlayerContainer", remap = false)
public abstract class MixinAoAPersistedData {

    private static final String PERSISTED = "PlayerPersisted";

    private static boolean sondplaytweaks$announced = false;

    /** Trace counter. Bounded because this runs on every save of every skill. */
    private static int sondplaytweaks$traced = 0;

    /** One readable line about a compound: how big, and whether the two tags at issue are in it. */
    private static String sondplaytweaks$shape(NBTTagCompound tag) {
        int morphs = tag.func_74775_l("MorphSave").func_74762_e("morphStatesCount");
        return tag.func_150296_c().size() + " chaves, morphs=" + morphs
             + ", hats=" + (tag.func_74764_b("Hats_unlocked") ? "sim" : "NAO");
    }

    @Redirect(
        // loadNBTData was missed in 0.9.24 and cost the morphs a second time on 17/08/26. It is the
        // same line of code as the three save methods, on the way IN:
        //
        //     NBTTagCompound persisted = tag.getCompoundTag("PlayerPersisted");   // tag = the ROOT
        //     ...
        //     player.getEntityData().setTag("PlayerPersisted", persisted);
        //
        // The root has no real PlayerPersisted, only the orphan copy AoA's own save leaves lying
        // there, so the load reads back AoA's keys and writes them over the shared tag that
        // readEntityFromNBT had just restored in full. The player logs in with morphs and hats
        // already gone, and the next save makes it permanent. Measured: 21 keys at login, all AoA's.
        method = {"saveNBTSkillData", "saveNBTTributeData", "saveNBTPortalReturnData", "loadNBTData"},
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/nbt/NBTTagCompound;func_74782_a(Ljava/lang/String;Lnet/minecraft/nbt/NBTBase;)V"),
        require = 0,
        remap = false)
    private void sondplaytweaks$mergePersisted(NBTTagCompound target, String key, NBTBase value) {
        if (!Cfg.aoaPersistedDataMerge || !PERSISTED.equals(key) || !(value instanceof NBTTagCompound)) {
            target.func_74782_a(key, value);
            return;
        }

        NBTTagCompound existing = target.func_74775_l(key);
        NBTTagCompound incoming = (NBTTagCompound) value;

        // Trace, off unless persistedProbe is on. The merge kept 8 keys on 17/08/26 and the morphs
        // were already down to 2 by then, so the loss is upstream of here and only the sequence of
        // calls can say where. Bounded to the first calls of a launch, which is where a login lives.
        if (Cfg.persistedProbe && sondplaytweaks$traced < 12) {
            sondplaytweaks$traced++;
            Log.info("aoa persisted #" + sondplaytweaks$traced
                    + "  ja tinha [" + sondplaytweaks$shape(existing) + "]"
                    + "  chegando [" + sondplaytweaks$shape(incoming) + "]"
                    + (existing == incoming ? "  (mesmo objeto)" : "")
                    + (existing.func_82582_d() ? "  (vazio -> troca)" : "  (mescla)"));
        }

        /*
         * Two cases where replacing is exactly right and merging would only cost work. Same object:
         * this is AoA's own call path (liveDieEvent passes getEntityData() straight in), where the
         * compound it filled in already IS the shared one. Nothing there: no key exists to be lost,
         * which is every brand new player.
         */
        if (existing == incoming || existing.func_82582_d()) {
            target.func_74782_a(key, value);
            return;
        }

        int rescued = 0;
        for (Iterator<?> it = existing.func_150296_c().iterator(); it.hasNext(); ) {
            if (!incoming.func_74764_b((String) it.next())) rescued++;
        }

        for (Iterator<?> it = incoming.func_150296_c().iterator(); it.hasNext(); ) {
            String k = (String) it.next();
            existing.func_74782_a(k, incoming.func_74781_a(k));
        }
        target.func_74782_a(key, existing);

        if (rescued > 0 && !sondplaytweaks$announced) {
            sondplaytweaks$announced = true;
            Log.info("AoA no longer overwrites PlayerPersisted; kept " + rescued
                    + " key(s) belonging to other mods (Morph, Hats and anything else stored there)");
        }
    }
}
