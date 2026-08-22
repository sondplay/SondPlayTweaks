package com.sondplay.tweaks;

import net.minecraft.command.ICommand;
import net.minecraft.command.ICommandSender;
import net.minecraft.util.ChatComponentText;
import net.minecraft.block.Block;
import net.minecraft.block.BlockLeaves;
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
        return "/spt [reset|cherry|leaves|nei|plants|bench] — counters, cherry biomes, leaf blocks, or what makes NEI's repair cache expensive";
    }

    /** getCommandAliases */
    @Override
    public List func_71514_a() {
        return new ArrayList<String>(Arrays.asList("sondplaytweaks"));
    }

    /** processCommand */
    @Override
    public void func_71515_b(ICommandSender sender, String[] args) {
        if (args.length > 0 && "bench".equalsIgnoreCase(args[0])) {
            benchCommand(sender, args);
            return;
        }
        if (args.length > 0 && "nei".equalsIgnoreCase(args[0])) {
            neiRepairCost(sender);
            return;
        }
        if (args.length > 0 && ("leaves".equalsIgnoreCase(args[0]) || "plants".equalsIgnoreCase(args[0]))) {
            plantBlocks(sender);
            return;
        }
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


    /**
     * Splits "/spt bench ..." into a subcommand, a name and a count.
     *
     * The name may contain spaces, which is not a hypothetical: Twilight Forest registers an entity
     * as "TwilightForest.Tower Boss", and quoting it does not help because the command arrives here
     * already split on whitespace. So the trailing argument is taken as the count only when it
     * parses as a number, and everything between the subcommand and it is joined back into one name.
     */
    private static void benchCommand(ICommandSender sender, String[] args) {
        if (args.length < 2) { Bench.help(sender); return; }
        final String sub = args[1];

        // Os subcomandos sem contagem sao despachados ANTES de procurar um numero no fim, porque a
        // procura consome o ultimo argumento. Foi assim que "sample 900" virou "sample" com o 900
        // lido como contagem: a amostra ficou no padrao de 25, tres varreduras inteiras sairam
        // cortadas nos primeiros 25 assuntos, e nada no comando disse que isso tinha acontecido.
        if ("keys".equalsIgnoreCase(sub))   { Bench.keys(sender); return; }
        if ("mods".equalsIgnoreCase(sub))   { Bench.mods(sender); return; }
        if ("stop".equalsIgnoreCase(sub))   { Bench.stop(sender); return; }
        if ("clear".equalsIgnoreCase(sub))  { Bench.clear(sender); return; }
        if ("fresh".equalsIgnoreCase(sub))  { Bench.fresh(sender); return; }
        if ("sample".equalsIgnoreCase(sub)) {
            if (args.length < 3 || !isNumber(args[2])) { Bench.help(sender); return; }
            Bench.sample(sender, parseCount(args[2]));
            return;
        }
        if ("list".equalsIgnoreCase(sub))   { Bench.list(sender, args.length > 2 ? join(args, 2, args.length - 1) : null); return; }

        int last = args.length - 1;
        int count = 150;
        if (last > 1 && isNumber(args[last])) { count = parseCount(args[last]); last--; }

        if ("sweep".equalsIgnoreCase(sub)) { if (last >= 2) Bench.sweep(sender, join(args, 2, last), count); else Bench.help(sender); return; }
        if ("block".equalsIgnoreCase(sub)) { if (last >= 2) Bench.block(sender, join(args, 2, last), count); else Bench.help(sender); return; }
        if ("ab".equalsIgnoreCase(sub))    { if (last >= 3) Bench.ab(sender, args[2], join(args, 3, last), count); else Bench.help(sender); return; }

        Bench.one(sender, join(args, 1, last), count);
    }

    private static boolean isNumber(String raw) {
        if (raw == null || raw.isEmpty()) return false;
        for (int i = 0; i < raw.length(); i++) if (!Character.isDigit(raw.charAt(i))) return false;
        return true;
    }

    /**
     * Joins args[from..to] with a space, which is how the name came out of the registry, and drops a
     * pair of quotes around the result.
     *
     * The quotes are not decoration. A name with a space in it looks like it needs them -- everything
     * else on a command line does -- but 1.7.10 hands the command straight through, so what arrives
     * here is a name with two extra characters in it and the answer is that no such entity exists.
     * Stripping them costs three lines and saves that from ever being anyone's problem.
     */
    private static String join(String[] args, int from, int to) {
        final StringBuilder sb = new StringBuilder();
        for (int i = from; i <= to && i < args.length; i++) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(args[i]);
        }
        String joined = sb.toString().trim();
        while (joined.length() > 1
                && (joined.charAt(0) == '"' || joined.charAt(0) == '\'')
                && joined.charAt(joined.length() - 1) == joined.charAt(0)) {
            joined = joined.substring(1, joined.length() - 1).trim();
        }
        return joined;
    }

    private static int parseCount(String raw) {
        try { return Integer.parseInt(raw); } catch (NumberFormatException e) { return 150; }
    }

    /** canCommandSenderUseCommand */
    @Override
    public boolean func_71519_b(ICommandSender sender) {
        return true;
    }

    /** addTabCompletionOptions */
    @Override
    public List func_71516_a(ICommandSender sender, String[] args) {
        if (args.length == 1) return new ArrayList<String>(Arrays.asList("reset", "cherry", "leaves", "nei", "plants", "bench"));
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



    /**
     * Which mod is making NEI's anvil repair cache expensive, by name and by number.
     *
     * THE DEFECT IS IN NEI, but what it costs is decided entirely by the pack. RepairRecipeHandler
     * keys its cache on an ItemStackKey whose hashCode is only the Item, while its equals compares
     * item, damage AND nbt. So every distinct stack of the same Item lands in one HashMap bucket,
     * and a bucket cannot be treeified here because ItemStackKey is not Comparable — it degrades to
     * a linear scan, and each comparison walks NBT. Inserting N stacks of one Item costs N(N-1)/2
     * comparisons, and that happens before a single repair recipe is even considered.
     *
     * That is why the same NEI is fine in one pack and unplayable in another: the cost is not the
     * item count, it is how lopsidedly those items are distributed across Items. One mod shipping a
     * single Item with thousands of subtypes outweighs a hundred mods shipping one item each.
     *
     * So this counts, per Item, how many distinct stacks NEI holds, names the mod that registered
     * it, and reports the comparison count each one is responsible for. It is read through
     * reflection so this class still names no NEI type.
     */
    private static void neiRepairCost(ICommandSender sender) {
        final List<?> items;
        try {
            items = (List<?>) Class.forName("codechicken.nei.ItemList").getField("items").get(null);
        } catch (Throwable t) {
            send(sender, "could not read NEI's item list: " + t);
            return;
        }
        if (items == null) { send(sender, "NEI's item list is null - has it finished loading?"); return; }

        // Contagem por Item, por identidade: e exatamente o que o hashCode do NEI usa.
        final java.util.IdentityHashMap<Object, int[]> perItem = new java.util.IdentityHashMap<Object, int[]>();
        int total = 0;
        for (Object o : items) {
            if (!(o instanceof net.minecraft.item.ItemStack)) continue;
            net.minecraft.item.Item item = ((net.minecraft.item.ItemStack) o).func_77973_b();
            if (item == null) continue;
            int[] n = perItem.get(item);
            if (n == null) perItem.put(item, new int[] { 1 });
            else n[0]++;
            total++;
        }

        long comparisons = 0L;
        final List<Object[]> rows = new ArrayList<Object[]>();
        for (java.util.Map.Entry<Object, int[]> e : perItem.entrySet()) {
            long n = e.getValue()[0];
            comparisons += n * (n - 1L) / 2L;
            rows.add(new Object[] { Long.valueOf(n), e.getKey() });
        }
        java.util.Collections.sort(rows, new java.util.Comparator<Object[]>() {
            public int compare(Object[] a, Object[] b) {
                return ((Long) b[0]).compareTo((Long) a[0]);
            }
        });

        int damageable = 0;
        for (Object o : items) {
            if (o instanceof net.minecraft.item.ItemStack
                    && ((net.minecraft.item.ItemStack) o).func_77984_f()) damageable++;
        }

        send(sender, total + " stacks over " + perItem.size() + " distinct Items");
        send(sender, damageable + " of them are damageable - getRepairRecipe returns at once for the rest,");
        send(sender, "  so what is left after the hash fix is about " + ((long) damageable * total) + " cheap checks");
        send(sender, "worst case comparisons before any recipe is built: " + comparisons);
        send(sender, "the ten Items carrying most of it:");
        for (int i = 0; i < rows.size() && i < 10; i++) {
            long n = ((Long) rows.get(i)[0]).longValue();
            if (n < 2) break;
            send(sender, "  " + n + " stacks  " + sondplaytweaks$owner(rows.get(i)[1])
                       + "   (" + (n * (n - 1L) / 2L) + " comparisons)");
        }
    }

    /** modid:name for an Item, falling back to the class when FML does not know it. */
    private static String sondplaytweaks$owner(Object item) {
        try {
            cpw.mods.fml.common.registry.GameRegistry.UniqueIdentifier id =
                cpw.mods.fml.common.registry.GameRegistry.findUniqueIdentifierFor((net.minecraft.item.Item) item);
            if (id != null) return id.modId + ":" + id.name;
        } catch (Throwable t) {
            // um item que o FML nao reconhece ainda merece aparecer no relatorio
        }
        return item.getClass().getName();
    }


    /**
     * Every plant in the pack, sorted into the buckets a shaderpack's block.properties uses.
     *
     * A pack decides what bends in the wind from the block, through registry names in
     * shaders/block.properties, and modern packs write those names for modern Minecraft. On 1.7.10
     * only the vanilla entries resolve, so vanilla grass sways and every modded flower, sapling,
     * crop, vine and leaf stands rigid.
     *
     * SUPERCLASS ALONE IS NOT ENOUGH, and the first version of this got that wrong. Et Futurum's
     * cave vine — the one that carries glow berries — extends Block directly rather than BlockVine,
     * and so does its glow lichen. Both would have been missed. What catches them is the material:
     * both declare Material.vine, which is a thing a block says about itself no matter what it
     * inherits from.
     *
     * So each block is asked three questions, cheapest first: what material did it declare, what
     * does it inherit from, and failing both, does it look like a plant and refuse to be a solid
     * cube. The third bucket is reported separately as a weaker claim, to be read before pasting.
     *
     * Order matters in one place: BlockDoublePlant extends BlockBush, so it is tested first or
     * every tall flower would be filed as low foliage and bend from the wrong end.
     *
     * Material.gourd and Material.cactus were in the foliage test and were taken out. They are
     * solid blocks: including them swept up sixteen Chisel jack-o-lanterns and every pumpkin
     * variant, and a swaying pumpkin reads as a bug rather than as weather. A few blocks still
     * declare Material.plants while being structural - OreSpawn's dungeon and boss spawners do -
     * so the output is a list to read, not a list to paste blind.
     *
     * An unknown name costs nothing — Iris looks each one up in the block registry and silently
     * drops what it cannot resolve — so a name here that a given pack does not have is harmless.
     */
    private static void plantBlocks(ICommandSender sender) {
        final List<String> leaves = new ArrayList<String>();
        final List<String> foliage = new ArrayList<String>();
        final List<String> vines = new ArrayList<String>();
        final List<String> doubles = new ArrayList<String>();
        final List<String> unsure = new ArrayList<String>();

        for (Object entry : Block.field_149771_c) {
            if (!(entry instanceof Block)) continue;
            final Block block = (Block) entry;
            final String name = Block.field_149771_c.func_148750_c(block);
            if (name == null) continue;

            net.minecraft.block.material.Material material = null;
            try { material = block.func_149688_o(); } catch (Throwable t) { /* bloco mal-comportado */ }

            if (block instanceof net.minecraft.block.BlockDoublePlant) { doubles.add(name); continue; }
            if (material == net.minecraft.block.material.Material.field_151582_l
                    || block instanceof net.minecraft.block.BlockVine) { vines.add(name); continue; }
            if (material == net.minecraft.block.material.Material.field_151584_j
                    || block instanceof BlockLeaves) { leaves.add(name); continue; }
            // Material.plants only. gourd and cactus were tried and are wrong: they are solid
            // blocks, and a pumpkin or a jack-o-lantern swaying in the wind reads as a bug.
            if (material == net.minecraft.block.material.Material.field_151585_k
                    || block instanceof net.minecraft.block.BlockBush) { foliage.add(name); continue; }

            final String lower = name.toLowerCase(java.util.Locale.ROOT);
            final boolean looksLikeOne = lower.contains("vine") || lower.contains("flower")
                    || lower.contains("plant") || lower.contains("bush") || lower.contains("sapling")
                    || lower.contains("grass") || lower.contains("crop") || lower.contains("berr")
                    || lower.contains("leaf") || lower.contains("leaves") || lower.contains("reed")
                    || lower.contains("bamboo") || lower.contains("petal") || lower.contains("lichen")
                    || lower.contains("moss") || lower.contains("fern") || lower.contains("azalea");
            if (!looksLikeOne) continue;
            boolean solid = true;
            try { solid = block.func_149662_c() || block.func_149686_d(); } catch (Throwable t) { }
            if (!solid) unsure.add(name);
        }
        Collections.sort(leaves); Collections.sort(foliage);
        Collections.sort(vines); Collections.sort(doubles); Collections.sort(unsure);

        send(sender, "paste each list onto the block.properties line that already holds its kind:");
        send(sender, "--- block.10005, low foliage: grass, flowers, saplings, crops (" + foliage.size() + ") ---");
        sondplaytweaks$print(sender, foliage);
        send(sender, "--- block.10009, leaves (" + leaves.size() + ") ---");
        sondplaytweaks$print(sender, leaves);
        send(sender, "--- block.10013, vines, glow berries and lichen included (" + vines.size() + ") ---");
        sondplaytweaks$print(sender, vines);
        send(sender, "--- block.10021, upper half of double plants (" + doubles.size() + ") ---");
        sondplaytweaks$print(sender, doubles);
        send(sender, "--- looks like a plant but declared no plant material, read before pasting ("
                   + unsure.size() + ") ---");
        sondplaytweaks$print(sender, unsure);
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
