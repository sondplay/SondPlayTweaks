package com.sondplay.tweaks;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.event.FMLServerAboutToStartEvent;
import cpw.mods.fml.common.event.FMLServerStartingEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraftforge.common.MinecraftForge;

import java.io.File;

/**
 * SondPlayTweaks — patches for Minecraft 1.7.10.
 *
 * The patches themselves are all Mixins, declared in mixins.sondplaytweaks.json (targets that
 * exist at LaunchWrapper time) and mixins.sondplaytweaks.late.json (targets belonging to other
 * mods). This class does the three things a mixin cannot do for itself: read the config, print the
 * periodic summary, and register the command.
 *
 * THIS MOD MUST NEVER BREAK A PACK THAT IS NOT OURS. Three rules keep it standalone, and all three
 * are easy to violate by accident:
 *
 *   1. Nothing outside com.sondplay.tweaks.mixins imports a class from another mod. Only java.*,
 *      net.minecraft.*, net.minecraftforge.*, cpw.mods.fml.*, log4j — plus GTNHMixins in
 *      LateMixins, which is the one thing this mod genuinely cannot run without. A mod is
 *      identified by its modid string (see the Superheroes set in MixinASMEventHandler), never by
 *      referencing one of its classes from shared code.
 *   2. Every mixin whose target belongs to a mod is requested only when that mod is loaded, in
 *      LateMixins.getMixins. An absent mod is never asked for, so it produces no warning at all.
 *   3. Both mixin configs set injectors.defaultRequire to 0. A mod that IS present but is a
 *      different version than the one a patch was written against then loses that one patch and
 *      logs it, instead of taking the game down. Our own pack is pinned, so this costs us nothing
 *      and is the whole difference between a mod anyone can drop in and one that only works here.
 */
@Mod(modid = SondPlayTweaks.MODID,
     name = SondPlayTweaks.NAME,
     version = SondPlayTweaks.VERSION,
     acceptableRemoteVersions = "*")
public class SondPlayTweaks {

    public static final String MODID   = "sondplaytweaks";
    public static final String NAME    = "SondPlayTweaks";
    public static final String VERSION = "0.9.72";

    private int tickCounter = 0;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        Log.info(NAME + " " + VERSION);
        Cfg.load(new File(event.getModConfigurationDirectory(), MODID + ".cfg"));
        FMLCommonHandler.instance().bus().register(this);

        // The probe listens on both buses: chunk loads are Forge events, the dimension change is an
        // FML one. Registered even when switched off so the switch can be flipped without a restart
        // mattering — the handlers return immediately.
        DimensionProbe probe = new DimensionProbe();
        MinecraftForge.EVENT_BUS.register(probe);
        FMLCommonHandler.instance().bus().register(probe);

        // Same two-bus story: the death and the clone are Forge events, the respawn is an FML one.
        XpProbe xp = new XpProbe();
        MinecraftForge.EVENT_BUS.register(xp);
        FMLCommonHandler.instance().bus().register(xp);

        // Login and logout are FML events; the join-world reading is a Forge one.
        PersistedProbe persisted = new PersistedProbe();
        FMLCommonHandler.instance().bus().register(persisted);
        MinecraftForge.EVENT_BUS.register(persisted);
    }

    /**
     * The last moment before the world loads and its spawn chunks are generated — which is exactly
     * when the cherry biome list has to already be wide, and one event later would be too late.
     */
    @Mod.EventHandler
    public void serverAboutToStart(FMLServerAboutToStartEvent event) {
        CherryBiomes.widen();
    }

    @Mod.EventHandler
    public void serverStarting(FMLServerStartingEvent event) {
        event.registerServerCommand(new StatsCommand());
        Log.info("/spt prints the counters on demand");
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        // O benchmark cronometra o tick de ponta a ponta. O tickTimeArray do servidor seria mais
        // simples de ler, mas e uma janela rolante de cem ticks: medir por menos de cinco segundos
        // nao mede nada, porque a janela nem trocou. Com START e END a medida vale a partir de um
        // tick, e uma varredura de setecentas entidades cabe em minutos em vez de horas.
        if (event.phase == TickEvent.Phase.START) { Bench.tickStart(); return; }
        if (event.phase != TickEvent.Phase.END) return;
        Bench.tickEnd();

        // Watched separately from the summary: a dimension fill has to be reported when it finishes,
        // not on the next minute boundary.
        DimensionProbe.tick();
        Bench.tick();

        int interval = Cfg.statsIntervalSeconds;
        if (interval <= 0) return;
        if (++tickCounter < interval * 20) return;
        tickCounter = 0;

        String summary = Stats.drain(interval);
        if (summary == null) return;
        for (String line : summary.split("\n")) {
            Log.info(line);
        }
    }
}
