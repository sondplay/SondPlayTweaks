package com.sondplay.tweaks;

import net.minecraft.command.ICommand;
import net.minecraft.command.ICommandSender;
import net.minecraft.util.ChatComponentText;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraftforge.common.BiomeDictionary;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * /spt — prints the counters on demand and clears them.
 *
 * The periodic summary tells you what has been happening on average. This tells you what happened
 * during the thing you just did: clear it, spawn what you want to watch, run it again.
 *
 * Implemented against ICommand directly rather than CommandBase because CommandBase carries a pile
 * of static helpers this does not need, and every one of its members would have to be named in SRG
 * anyway.
 */
public class StatsCommand implements ICommand {

    /** getCommandName */
    @Override
    public String func_71517_b() {
        return "spt";
    }

    /** getCommandUsage */
    @Override
    public String func_71518_a(ICommandSender sender) {
        return "/spt [reset|cherry] — counters since the last summary, or where cherry trees can generate";
    }

    /** getCommandAliases */
    @Override
    public List func_71514_a() {
        return new ArrayList<String>(Arrays.asList("sondplaytweaks"));
    }

    /** processCommand */
    @Override
    public void func_71515_b(ICommandSender sender, String[] args) {
        if (args.length > 0 && "cherry".equalsIgnoreCase(args[0])) {
            cherryBiomes(sender);
            return;
        }
        if (args.length > 0 && "reset".equalsIgnoreCase(args[0])) {
            Stats.drain(-1);
            send(sender, "counters cleared");
            return;
        }
        String summary = Stats.drain(-1);
        if (summary == null) {
            send(sender, "nothing counted since the last summary — "
                       + "either no patch had anything to do, or all three are off");
            return;
        }
        for (String line : summary.split("\n")) {
            send(sender, line);
        }
    }

    /** canCommandSenderUseCommand */
    @Override
    public boolean func_71519_b(ICommandSender sender) {
        return true;
    }

    /** addTabCompletionOptions */
    @Override
    public List func_71516_a(ICommandSender sender, String[] args) {
        if (args.length == 1) return new ArrayList<String>(Arrays.asList("reset", "cherry"));
        return null;
    }

    /** isUsernameIndex */
    @Override
    public boolean func_82358_a(String[] args, int index) {
        return false;
    }

    @Override
    public int compareTo(Object other) {
        return func_71517_b().compareTo(((ICommand) other).func_71517_b());
    }


    /**
     * Why a cherry tree is or is not generating, read out of the running generator.
     *
     * WHAT THE FIRST VERSION GOT WRONG. It rebuilt Et Futurum's biome rule from the types and
     * printed the answer, which tells you what the list SHOULD be and nothing about what it IS. The
     * generator builds its list once, in its constructor, from BiomeDictionary.getBiomesForType —
     * so if that ran before some mod finished tagging biomes, or if a mod in this pack added one of
     * the excluded types to a biome that would otherwise qualify, the real list is different and a
     * recomputation agrees with itself forever while the game generates nothing.
     *
     * So this reads the generator itself: whether the tree generator exists at all, what its biome
     * list actually holds, what rarity it is actually using, and whether the biome underfoot is in
     * that list. Reflection by name rather than an import, so this mod still names no Et Futurum
     * class and simply says so on a pack that does not have it.
     *
     * The recomputed list is printed only when it disagrees with the real one — agreement is the
     * boring case and a wall of biome names buries the line that matters.
     */
    private static void cherryBiomes(ICommandSender sender) {
        List<String> real = null;
        Boolean genPresent = null;
        Integer rarity = null;

        try {
            Class<?> genClass = Class.forName("ganymedes01.etfuturum.world.EtFuturumWorldGenerator");
            Object gen = genClass.getField("INSTANCE").get(null);

            java.lang.reflect.Field treeField = genClass.getDeclaredField("cherryTreeGen");
            treeField.setAccessible(true);
            genPresent = Boolean.valueOf(treeField.get(gen) != null);

            java.lang.reflect.Field biomesField = genClass.getDeclaredField("cherryBiomes");
            biomesField.setAccessible(true);
            Object list = biomesField.get(gen);
            if (list instanceof List) {
                real = new ArrayList<String>();
                for (Object o : (List<?>) list) {
                    if (o instanceof BiomeGenBase) real.add(((BiomeGenBase) o).field_76791_y);
                }
                Collections.sort(real);
            }

            rarity = Integer.valueOf(Class.forName("ganymedes01.etfuturum.configuration.configs.ConfigWorld")
                    .getField("cherryTreeRarity").getInt(null));
        } catch (Throwable t) {
            send(sender, "could not read Et Futurum's generator: " + t);
        }

        if (genPresent != null && !genPresent.booleanValue()) {
            send(sender, "cherryTreeGen is NULL — no cherry tree can generate anywhere.");
            send(sender, "  it is only built when both the cherry wood and the new leaves are enabled");
        }
        if (rarity != null) {
            send(sender, "rarity in use: 1 in " + rarity + (rarity.intValue() <= 0 ? "  (0 = off)" : ""));
        }

        if (real != null) {
            send(sender, "generator's own biome list: " + real.size() + " biome(s)");
            sondplaytweaks$print(sender, real);
        }

        // O bioma debaixo dos pes, que e a pergunta que importa quando se esta procurando.
        try {
            net.minecraft.util.ChunkCoordinates at = sender.func_82114_b();
            BiomeGenBase here = sender.func_130014_f_().func_72807_a(at.field_71574_a, at.field_71573_c);
            if (here != null) {
                String name = here.field_76791_y;
                boolean ok = real != null && real.contains(name);
                send(sender, "you are standing in: " + name + (ok ? "  — IS on the list" : "  — is NOT on the list"));
                send(sender, "  its types: " + sondplaytweaks$types(here));
            }
        } catch (Throwable t) {
            // um remetente sem posicao (console) nao invalida o resto do relatorio
        }

        send(sender, "widened by us: " + CherryBiomes.added);

        List<String> rule = sondplaytweaks$byRule();
        if (real == null || !rule.equals(real)) {
            send(sender, "recomputed from the type rule: " + rule.size() + " biome(s) — DIFFERENT from the above");
            sondplaytweaks$print(sender, rule);
        }
    }

    /** MOUNTAIN minus the eleven types Et Futurum drops. Copied from its generator, not shared. */
    private static List<String> sondplaytweaks$byRule() {
        final BiomeDictionary.Type[] excluded = {
            BiomeDictionary.Type.SNOWY, BiomeDictionary.Type.HOT, BiomeDictionary.Type.SANDY,
            BiomeDictionary.Type.MESA, BiomeDictionary.Type.SPARSE, BiomeDictionary.Type.JUNGLE,
            BiomeDictionary.Type.NETHER, BiomeDictionary.Type.END, BiomeDictionary.Type.DEAD,
            BiomeDictionary.Type.SPOOKY, BiomeDictionary.Type.WASTELAND
        };
        List<String> kept = new ArrayList<String>();
        for (BiomeGenBase biome : BiomeDictionary.getBiomesForType(BiomeDictionary.Type.MOUNTAIN)) {
            if (biome == null) continue;
            boolean out = false;
            for (BiomeDictionary.Type type : excluded) {
                if (BiomeDictionary.isBiomeOfType(biome, type)) { out = true; break; }
            }
            if (!out) kept.add(biome.field_76791_y);
        }
        Collections.sort(kept);
        return kept;
    }

    private static String sondplaytweaks$types(BiomeGenBase biome) {
        StringBuilder sb = new StringBuilder();
        for (BiomeDictionary.Type type : BiomeDictionary.getTypesForBiome(biome)) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(type.name());
        }
        return sb.length() == 0 ? "(none registered)" : sb.toString();
    }

    /** Uma linha por vez ate encher: o chat corta linha longa, e uma lista cortada mente. */
    private static void sondplaytweaks$print(ICommandSender sender, List<String> names) {
        StringBuilder line = new StringBuilder();
        for (String name : names) {
            if (line.length() > 0 && line.length() + name.length() + 2 > 90) {
                send(sender, "  " + line);
                line.setLength(0);
            }
            if (line.length() > 0) line.append(", ");
            line.append(name);
        }
        if (line.length() > 0) send(sender, "  " + line);
    }

    private static void send(ICommandSender sender, String msg) {
        sender.func_145747_a(new ChatComponentText("[SondPlayTweaks] " + msg));
    }
}
