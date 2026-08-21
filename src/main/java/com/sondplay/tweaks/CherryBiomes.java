package com.sondplay.tweaks;

import net.minecraft.world.biome.BiomeGenBase;
import net.minecraftforge.common.BiomeDictionary;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

/**
 * Widens where Et Futurum will place a cherry tree, by biome dictionary type.
 *
 * WHY REFLECTION AND NOT A MIXIN. The list is an ordinary field on the generator, built once in its
 * constructor and only ever read with contains(). Replacing the field afterwards needs no bytecode
 * transform, keeps this mod naming no Et Futurum class, and simply logs and does nothing on a pack
 * that has no Et Futurum. A mixin here would buy nothing and cost a target that has to keep existing.
 *
 * IT REPLACES THE LIST RATHER THAN ADDING TO IT because the generator builds it with Arrays.asList,
 * which is fixed size — add() on that throws.
 *
 * WHEN IT RUNS. FMLServerAboutToStartEvent, which is the last moment before the world loads and its
 * spawn chunks are generated. Anything later and the chunks around spawn are already decided; at
 * mod init the generator may not be constructed yet.
 *
 * The types the player names win over Et Futurum's own soft exclusions — asking for SAVANNA and
 * getting nothing because savanna is tagged HOT would be a lie. The hard ones below still hold: a
 * cherry tree in the Nether or in the middle of an ocean is not a preference, it is a bug.
 */
final class CherryBiomes {

    private CherryBiomes() {}

    /** Never cherry, whatever the config asks for. */
    private static final BiomeDictionary.Type[] NEVER = {
        BiomeDictionary.Type.NETHER, BiomeDictionary.Type.END, BiomeDictionary.Type.DEAD,
        BiomeDictionary.Type.WASTELAND, BiomeDictionary.Type.OCEAN, BiomeDictionary.Type.RIVER,
        BiomeDictionary.Type.WATER, BiomeDictionary.Type.BEACH, BiomeDictionary.Type.MUSHROOM
    };

    /** Names accepted by the config, reported by /spt cherry when one does not parse. */
    static String added = "not applied";

    static void widen() {
        String raw = Cfg.cherryBiomeTypesAdd;
        if (raw == null || raw.trim().isEmpty()) {
            added = "none — cherryBiomeTypesAdd is empty";
            return;
        }

        List<BiomeDictionary.Type> types = new ArrayList<BiomeDictionary.Type>();
        for (String piece : raw.split(",")) {
            String name = piece.trim().toUpperCase(java.util.Locale.ROOT);
            if (name.isEmpty()) continue;
            try {
                types.add(BiomeDictionary.Type.valueOf(name));
            } catch (IllegalArgumentException e) {
                Log.warn("cherryBiomeTypesAdd: \"" + name + "\" is not a BiomeDictionary type, ignoring it");
            }
        }
        if (types.isEmpty()) {
            added = "none — nothing in cherryBiomeTypesAdd parsed";
            return;
        }

        try {
            Class<?> genClass = Class.forName("ganymedes01.etfuturum.world.EtFuturumWorldGenerator");
            Object generator = genClass.getField("INSTANCE").get(null);

            Field field = genClass.getDeclaredField("cherryBiomes");
            field.setAccessible(true);
            Object current = field.get(generator);
            if (!(current instanceof List)) {
                added = "not applied — cherryBiomes is not a List";
                return;
            }

            List<Object> merged = new ArrayList<Object>((List<?>) current);
            int before = merged.size();

            for (BiomeDictionary.Type type : types) {
                for (BiomeGenBase biome : BiomeDictionary.getBiomesForType(type)) {
                    if (biome == null || merged.contains(biome) || never(biome)) continue;
                    merged.add(biome);
                }
            }

            field.set(generator, merged);
            added = raw.trim() + " → " + before + " to " + merged.size() + " biome(s)";
            Log.info("cherry biomes: " + added);
        } catch (Throwable t) {
            added = "not applied — " + t;
            Log.warn("could not widen the cherry biome list: " + t);
        }
    }

    private static boolean never(BiomeGenBase biome) {
        for (BiomeDictionary.Type type : NEVER) {
            if (BiomeDictionary.isBiomeOfType(biome, type)) return true;
        }
        return false;
    }
}
