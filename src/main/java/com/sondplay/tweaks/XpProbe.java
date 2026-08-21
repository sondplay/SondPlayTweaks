package com.sondplay.tweaks;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.event.entity.living.LivingDeathEvent;

/**
 * Measures a player's experience at the three points a death passes through, so a report of "I lose
 * XP when I die" can be answered with numbers instead of a guess.
 *
 * WHY THIS IS NEEDED AT ALL. With keepInventory on, Forge's EntityPlayer.clonePlayer copies
 * experienceLevel, experienceTotal and experience to the new player. When a player says the XP is
 * gone anyway, the saved file cannot settle it: experienceTotal only ever grows, and spending levels
 * at an anvil or an enchanting table lowers the level without touching it, so an anvil and a death
 * penalty leave the same fingerprint half an hour later. The only way to tell them apart is to read
 * the numbers on either side of the respawn itself.
 *
 * THE THREE POINTS, and what each one rules out:
 *
 *   death   LivingDeathEvent, the last reading of the dying player.
 *   clone   PlayerEvent.Clone, old and new side by side. A drop here is clonePlayer, which means
 *           either keepInventory is off or a mod is undoing the copy.
 *   respawn PlayerRespawnEvent, after the new player is in the world. A drop between clone and
 *           respawn is some mod's handler, and one that ran late.
 *
 * If all three read the same, nothing takes XP at death and the levels are going somewhere else.
 * That is a real answer too, and the cheapest one to get wrong by assuming.
 *
 * OFF BY DEFAULT. It prints a line per player death, which is noise in a pack that is not chasing
 * this. Turn on xpDeathProbe to collect, and turn it back off once the question is settled.
 *
 * Forge events only, no mixin: the three hooks all exist in the API, so there is nothing here that
 * can fail to apply or that ties the mod to any particular mod being present.
 */
public class XpProbe {

    /** experienceLevel, experienceTotal and experience read together, so a line is one instant. */
    private static String read(EntityPlayer player) {
        return "nivel=" + player.field_71068_ca
             + " total=" + player.field_71067_cb
             + " barra=" + String.format("%.3f", player.field_71106_cc);
    }

    @SubscribeEvent
    public void onDeath(LivingDeathEvent event) {
        if (!Cfg.xpDeathProbe) return;
        if (!(event.entityLiving instanceof EntityPlayerMP)) return;
        EntityPlayer player = (EntityPlayer) event.entityLiving;
        Log.info("xp morte   " + player.func_70005_c_() + ": " + read(player)
                + " (keepInventory=" + player.field_70170_p.func_82736_K().func_82766_b("keepInventory") + ")");
    }

    /**
     * Forge fires this around the copy, with the dead player as `original`. Both sides are printed
     * because the interesting case is them disagreeing.
     */
    @SubscribeEvent
    public void onClone(net.minecraftforge.event.entity.player.PlayerEvent.Clone event) {
        if (!Cfg.xpDeathProbe || !event.wasDeath) return;
        Log.info("xp clone   " + event.entityPlayer.func_70005_c_()
                + ": antigo [" + read(event.original) + "]  novo [" + read(event.entityPlayer) + "]");
    }

    @SubscribeEvent
    public void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!Cfg.xpDeathProbe) return;
        Log.info("xp respawn " + event.player.func_70005_c_() + ": " + read(event.player));
    }
}
