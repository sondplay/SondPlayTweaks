package com.sondplay.tweaks;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;

import java.lang.reflect.Method;

/**
 * Reads ForgeData/PlayerPersisted when a player logs in and when they log out, so a wipe that
 * happens across a world reload can be pinned to the side it happens on.
 *
 * WHAT IT IS FOR. On 17/08/26 a save went from 46 morphs and 11 hats to one morph and no hats
 * across a close-and-reopen, while the same player's AoA skills and score carried on rising. Both
 * Morph and Hats keep their data in this tag and both load it on PlayerLoggedInEvent, so the two
 * possible stories are:
 *
 *   logout says 46, next login says 1   the file was written wrong on the way out
 *   logout says 46, next login says 46  the file was fine and a mod failed to read it, then
 *                                       saved its own empty state over the top
 *
 * Those need opposite fixes, and no amount of staring at the saved file separates them: by the
 * time it can be read, both sessions have already written to it.
 *
 * WHY REFLECTION FOR getEntityData. Everything outside the mixins package compiles against the
 * SRG-named vanilla jar, which is vanilla and nothing else — getEntityData is added by Forge and
 * simply is not on Entity there, so the call cannot be written directly. It exists at runtime.
 * A diagnostic is the right place to pay for that with reflection; a patch would not be.
 *
 * OFF BY DEFAULT, like every probe here. Two lines per session, and only for whoever turns it on.
 */
public class PersistedProbe {

    private static Method getEntityData;
    private static boolean lookedUp = false;

    private static NBTTagCompound persisted(EntityPlayer player) {
        if (!lookedUp) {
            lookedUp = true;
            try {
                getEntityData = Entity.class.getMethod("getEntityData");
            } catch (Throwable missing) {
                Log.info("PersistedProbe: getEntityData not found, probe inert (" + missing + ")");
            }
        }
        if (getEntityData == null) return null;
        try {
            NBTTagCompound data = (NBTTagCompound) getEntityData.invoke(player);
            return data == null ? null : data.func_74775_l("PlayerPersisted");
        } catch (Throwable failed) {
            return null;
        }
    }

    /** Counts rather than dumps: the tag holds a whole morph list, which is megabytes of NBT. */
    private static String snapshot(EntityPlayer player) {
        NBTTagCompound pp = persisted(player);
        if (pp == null) return "PlayerPersisted unreadable";

        int morphs = pp.func_74775_l("MorphSave").func_74762_e("morphStatesCount");
        String hats = pp.func_74779_i("Hats_unlocked");
        int hatCount = (hats == null || hats.length() == 0) ? 0 : hats.split(":").length;

        return "chaves=" + pp.func_150296_c().size()
             + " morphs=" + morphs
             + " hats=" + hatCount
             + (pp.func_74764_b("MorphSave") ? "" : " [sem MorphSave]")
             + (pp.func_74764_b("Hats_unlocked") ? "" : " [sem Hats_unlocked]");
    }

    /**
     * The earliest hookable point after readFromNBT has restored ForgeData. If the tag is already
     * short here, nothing that runs at login is to blame and the loss is in the read itself.
     */
    @SubscribeEvent
    public void onJoinWorld(net.minecraftforge.event.entity.EntityJoinWorldEvent event) {
        if (!Cfg.persistedProbe) return;
        if (!(event.entity instanceof net.minecraft.entity.player.EntityPlayerMP)) return;
        EntityPlayer player = (EntityPlayer) event.entity;
        Log.info("persisted entrou  " + player.func_70005_c_() + ": " + snapshot(player));
    }

    @SubscribeEvent
    public void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!Cfg.persistedProbe) return;
        Log.info("persisted login  " + event.player.func_70005_c_() + ": " + snapshot(event.player));
    }

    @SubscribeEvent
    public void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!Cfg.persistedProbe) return;
        Log.info("persisted logout " + event.player.func_70005_c_() + ": " + snapshot(event.player));
    }
}
