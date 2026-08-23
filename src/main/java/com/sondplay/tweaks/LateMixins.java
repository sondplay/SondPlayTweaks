package com.sondplay.tweaks;

import com.gtnewhorizon.gtnhmixins.ILateMixinLoader;
import com.gtnewhorizon.gtnhmixins.LateMixin;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Registers the late-phase mixin config and decides which of its mixins to request.
 *
 * WHY A LATE CONFIG EXISTS. A mixin config listed in the jar manifest under MixinConfigs is
 * processed during the LaunchWrapper phase, before FML has added ordinary mod jars to the
 * classpath. Any mixin in it that targets a class belonging to a regular mod finds nothing, and
 * Mixin drops it with a warning rather than an error:
 *
 *     [mixin]: Error loading class: some/mod/SomeClass (ClassNotFoundException)
 *     [mixin]: @Mixin target some.mod.SomeClass was not found ...
 *
 * The boot continues and the patch silently never applies. Late configs are registered by
 * GTNHMixins (shipped inside UniMixins) at LoaderState.CONSTRUCTING, by which point mod classes
 * are loadable.
 *
 * MOD IDS ARE NOT RELIABLY CASED, so the check here is case-insensitive. OreSpawn is the example
 * that proved it: its mcmod.info declares "modid": "orespawn" while the @Mod annotation on
 * danger.orespawn.OreSpawnMain declares modid = "OreSpawn", and it is the annotation that reaches
 * this method. An exact-match check against the lowercase spelling silently requested nothing and
 * the leaf patch never applied — the log said `Preparing mixins.sondplaytweaks.late.json (0)` and
 * nothing else. Hence also the log line at the end of getMixins: a gate that silently declines is
 * indistinguishable from a gate that was never asked.
 */
@LateMixin
public class LateMixins implements ILateMixinLoader {

    @Override
    public String getMixinConfig() {
        return "mixins.sondplaytweaks.late.json";
    }

    /**
     * Requested purely on whether the target mod is present. The config is deliberately not
     * consulted here: this runs at CONSTRUCTING and the config file is not read until preInit, so
     * anything read here would be the compiled-in default rather than what the player set. The
     * config switches are honoured at runtime, inside each mixin.
     */
    @Override
    public List<String> getMixins(Set<String> loadedMods) {
        List<String> mixins = new ArrayList<String>();

        boolean oreSpawn = has(loadedMods, "orespawn");
        if (oreSpawn) mixins.add("MixinOreSpawnLeaves");

        // Cascading-worldgen fixes. Each is gated on its own mod so an absent mod is simply not
        // requested, rather than producing a "target not found" warning at boot.
        if (has(loadedMods, "BuildCraft|Energy")) mixins.add("MixinBuildCraftOilPopulate");
        if (has(loadedMods, "tropicraft"))        mixins.add("MixinTropicraftTallFlower");
        if (has(loadedMods, "lootgames"))         mixins.add("MixinLootGamesStructure");
        if (has(loadedMods, "BiomesOPlenty"))     mixins.add("MixinBoPHellPopulate");
        if (has(loadedMods, "MineFactoryReloaded")) mixins.add("MixinMFRWorldGen");
        if (has(loadedMods, "ExtrabiomesXL")) {
            mixins.add("MixinExtraBiomesLeafProbe");
            mixins.add("MixinExtraBiomesWaterPlant");
        }
        if (has(loadedMods, "sus")) {
            mixins.add("MixinWakandaMap");
            mixins.add("MixinWakandaNativeSkin");
            mixins.add("MixinShsCatwomanCollide");
            mixins.add("MixinShsJokerCollide");
            mixins.add("MixinShsLokiCollide");
            mixins.add("MixinShsProfessorZoomCollide");
            mixins.add("MixinShsScarecrowCollide");
            mixins.add("MixinShsFrozoCollide");
            mixins.add("MixinShsRSpiderCollide");
            mixins.add("MixinShsMark7PodOwner");
        }
        if (oreSpawn) {
            mixins.add("MixinOreSpawnBossHead");
            mixins.add("MixinOreSpawnWorm");
            mixins.add("MixinOreSpawnAltarRarity");
            mixins.add("MixinOreSpawnTreeProbe");
            mixins.add("MixinBeaverWoodType");
            mixins.add("MixinBeaverEatsAllWood");
            mixins.add("MixinOreSpawnFishHookAngler");
        }

        if (has(loadedMods, "betterquesting")) {
            mixins.add("MixinBetterQuestingFirstChapter");
        }

        // Nomeia classes do Extra Utilities e do ForgeMultipart, entao so e pedido com os tres.
        if (has(loadedMods, "etfuturum") && has(loadedMods, "ExtraUtilities")
                && has(loadedMods, "ForgeMultipart")) {
            mixins.add("MixinLanternOnMultipartWall");
        }

        if (has(loadedMods, "etfuturum")) {
            mixins.add("MixinEtFuturumShulkerBullet");
            mixins.add("MixinCaveVineAttempts");
        }

        // Cita o IFlowerPottable do GTNHLib, entao so e pedido com os dois. Sem o GTNHLib a
        // interface nao existe e o Mixin cairia ao carregar a classe, coisa que require = 0 nao
        // segura -- e sem ele o patch tambem nao teria efeito, porque quem pergunta pela interface
        // sao os mixins DELE no BlockFlowerPot e no RenderBlocks.
        if (has(loadedMods, "etfuturum") && has(loadedMods, "gtnhlib")) {
            mixins.add("MixinAzaleaPottable");
        }

        if (has(loadedMods, "NotEnoughItems")) {
            mixins.add("MixinNEIRepairCache");
            mixins.add("MixinNEIRepairKeyHash");
        }

        if (has(loadedMods, "eplus")) {
            mixins.add("MixinEnchantingPlusClientPacket");
        }

        if (has(loadedMods, "lucky")) {
            mixins.add("MixinLuckyScriptEngine");
            mixins.add("MixinLuckyFallingBlockName");
        }

        // Gated on the API alone: the three fam packs all subclass its Familiar, so patching the
        // base class once covers DefaultMobPack, ExtendedFamPack and HerobrineFamPack.
        if (has(loadedMods, "FamiliarsAPI")) {
            mixins.add("MixinFamiliarOwnerRelink");
        }

        if (has(loadedMods, "nevermine")) {
            mixins.add("MixinAoAPlayerScan");
            mixins.add("MixinAoACreeponiaSpawnY19");
            mixins.add("MixinAoACreeponiaSpawnY50");
            mixins.add("MixinAoAProjectileFX");
            mixins.add("MixinAoABossBar");
            mixins.add("MixinAoAHudGarbage");
            mixins.add("MixinAoAHudScaled");
            mixins.add("MixinAoAPersistedData");
        }

        // No fim, depois de todos os blocos: uma linha impressa no meio sub-reporta o pedido e
        // faz parecer que um mixin nao foi requisitado quando so foi requisitado mais adiante.
        Log.info("late mixins: OreSpawn " + (oreSpawn ? "present" : "absent")
                + " -> requesting " + mixins);
        return mixins;
    }

    /** Mod ids come from @Mod annotations written by many different people. Do not trust the case. */
    private static boolean has(Set<String> loadedMods, String modid) {
        if (loadedMods == null) return false;
        if (loadedMods.contains(modid)) return true;
        for (String id : loadedMods) {
            if (id != null && id.equalsIgnoreCase(modid)) return true;
        }
        return false;
    }
}
