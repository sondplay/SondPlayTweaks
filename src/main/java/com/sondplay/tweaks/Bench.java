package com.sondplay.tweaks;

import net.minecraft.block.Block;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ChatComponentText;
import net.minecraft.world.World;

import java.lang.reflect.Field;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Locale;

/**
 * Puts a known number of one thing into an empty world and reports what it costs the server tick.
 *
 * WHY IT EXISTS. A spark profile of a live world tells you what was expensive where the player was
 * standing. The profile this pack was tuned from was taken at sea, so it named OreSpawn's Crab,
 * WaterDragon, SeaViper and AttackSquid and said nothing at all about Twilight Forest, Erebus or
 * Superheroes Unlimited — not because those are cheap, but because none of them were in the water.
 * Reading that as "only OreSpawn is expensive" is reading the location, not the mods.
 *
 * A flat world with nothing in it and N copies of one mob answers what the profile cannot: what
 * does THIS thing cost, alone, reproducibly, with nothing else to blame.
 *
 * WHAT IT MEASURES. The server's own tickTimeArray — the hundred most recent tick durations in
 * nanoseconds, the same number /spark tps reports, so any result here can be sanity-checked against
 * it. It is sampled after a quiet baseline and again with the subject present, and the answer is the
 * difference. No stacks and no attribution inside the tick: just the honest wall cost of the thing
 * being there.
 *
 * FOUR MODES.
 *   one     a single entity, or a single block placed in a grid
 *   sweep   a whole batch, one at a time, ranked at the end — for asking "which of these mods
 *           actually costs anything" instead of guessing
 *   ab      the same subject measured with one of our config switches ON and then OFF, which is
 *           the only way to prove a patch does what its comment claims
 *
 * THE RESULT IS ONLY AS GOOD AS THE POPULATION, so the population is reported. Mods refuse spawns,
 * mobs suffocate, hostiles kill each other and peaceful difficulty deletes them. Every run prints
 * how many were asked for, how many took, and how many were still alive at the end; a run that lost
 * a fifth of them is marked unreliable rather than quietly averaged.
 *
 * IT REFUSES OUTSIDE CREATIVE. Dropping hundreds of hostile mobs into a survival world is not a
 * measurement, it is an accident. Everything spawned or placed is tracked and undone at the end,
 * including when the run is aborted.
 */
public final class Bench {

    private Bench() {}

    private static final int BASELINE_TICKS = 40;    // 2 s parado
    private static final int SETTLE_TICKS   = 20;    // 1 s pro assunto assentar
    private static final int MEASURE_TICKS  = 60;    // 3 s medindo
    private static final int MAX_COUNT      = 800;
    private static final int DEFAULT_SAMPLE = 25;    // quantas entidades distintas por sweep

    /** Cronometro do tick, alimentado pelo START e pelo END do ServerTickEvent. */
    private static long tickStartNanos;
    private static long windowNanos;
    private static int  windowTicks;

    static void tickStart() { tickStartNanos = System.nanoTime(); }

    static void tickEnd() {
        if (phase == Phase.IDLE || tickStartNanos == 0L) return;
        windowNanos += System.nanoTime() - tickStartNanos;
        windowTicks++;
    }

    private static void resetWindow() { windowNanos = 0L; windowTicks = 0; }

    private static double windowMs() {
        return windowTicks == 0 ? 0.0D : (windowNanos / (double) windowTicks) / 1.0e6D;
    }

    private enum Kind { ENTITY, BLOCK }
    private enum Phase { IDLE, BASELINE, SETTLE_A, MEASURE_A, SETTLE_B, MEASURE_B, NEXT }

    private static final class Job {
        final Kind kind; final String name; final int count; final String abKey;
        Job(Kind kind, String name, int count, String abKey) {
            this.kind = kind; this.name = name; this.count = count; this.abKey = abKey;
        }
    }

    private static final class Result {
        String label; int asked, took, alive;
        double empty, withIt, withItOff;
        boolean ab; String note = "";
        double cost() { return withIt - empty; }
        double per100() { return alive == 0 ? 0.0D : cost() * 100.0D / alive; }
        double abDelta() { return withItOff - withIt; }
    }

    private static final Deque<Job> queue = new ArrayDeque<Job>();
    private static final List<Result> results = new ArrayList<Result>();
    private static final List<Entity> spawned = new ArrayList<Entity>();
    /** O que estava ali antes, guardado pelo objeto Block e nao pelo id: menos um nome SRG pra errar. */
    private static final class Restore {
        final int x, y, z, meta; final Block was;
        Restore(int x, int y, int z, Block was, int meta) {
            this.x = x; this.y = y; this.z = z; this.was = was; this.meta = meta;
        }
    }
    private static final List<Restore> placed = new ArrayList<Restore>();

    private static Phase phase = Phase.IDLE;
    private static int ticksLeft;
    private static Job job;
    private static Result current;
    private static ICommandSender listener;
    private static Boolean abOriginal;
    private static int sampleSize = DEFAULT_SAMPLE;

    static boolean running() { return phase != Phase.IDLE; }

    // ---------------------------------------------------------------- entradas

    static void help(ICommandSender s) {
        say(s, "/spt bench <entity> [n]            um mob");
        say(s, "/spt bench block <bloco> [n]       um bloco, em grade");
        say(s, "/spt bench sweep <filtro> [n]      todos que casam, um por vez, ranqueado");
        say(s, "/spt bench ab <chave> <entity> [n] mede com o patch ligado e desligado");
        say(s, "/spt bench clear                  mata tudo que nao e jogador, antes de medir");
        say(s, "/spt bench sample <n>              quantas entidades distintas por sweep (25)");
        say(s, "/spt bench mods                    quantas entidades cada mod tem, e quanto demora");
        say(s, "/spt bench list [filtro]           nomes de entidade registrados");
        say(s, "/spt bench keys                    chaves do Cfg que o modo ab aceita");
        say(s, "/spt bench stop");
    }

    static void list(ICommandSender sender, String filter) {
        final List<String> names = matching(filter);
        say(sender, names.size() + " entity name(s)" + (filter == null ? "" : " matching \"" + filter + "\""));
        printWrapped(sender, names);
    }

    static void keys(ICommandSender sender) {
        final List<String> names = new ArrayList<String>();
        for (Field f : Cfg.class.getFields()) {
            if (f.getType() == boolean.class) names.add(f.getName());
        }
        Collections.sort(names);
        say(sender, names.size() + " switch(es) the ab mode can flip:");
        printWrapped(sender, names);
    }

    /**
     * Registered entities grouped by the prefix their mod gives them, with how long a sweep of each
     * would take. Asked before committing, because a sweep is fifteen seconds per entity and some
     * mods register two hundred of them — that is an hour of standing still, decided by accident.
     */
    static void mods(ICommandSender sender) {
        final java.util.Map<String, Integer> byPrefix = new java.util.TreeMap<String, Integer>();
        for (String name : matching(null)) {
            final int dot = name.indexOf('.');
            final String prefix = dot > 0 ? name.substring(0, dot) : "(sem prefixo)";
            final Integer had = byPrefix.get(prefix);
            byPrefix.put(prefix, Integer.valueOf(had == null ? 1 : had.intValue() + 1));
        }
        final List<java.util.Map.Entry<String, Integer>> rows =
                new ArrayList<java.util.Map.Entry<String, Integer>>(byPrefix.entrySet());
        Collections.sort(rows, new Comparator<java.util.Map.Entry<String, Integer>>() {
            public int compare(java.util.Map.Entry<String, Integer> a, java.util.Map.Entry<String, Integer> b) {
                return b.getValue().compareTo(a.getValue());
            }
        });
        final int secs = Math.max(1, (BASELINE_TICKS + SETTLE_TICKS + MEASURE_TICKS) / 20);
        say(sender, rows.size() + " prefixo(s). Um sweep custa " + secs + "s por entidade:");
        for (java.util.Map.Entry<String, Integer> e : rows) {
            final int n = e.getValue().intValue();
            say(sender, String.format(Locale.ROOT, "  %-22s %4d entidades   sweep = %d min",
                    e.getKey(), Integer.valueOf(n), Integer.valueOf(Math.max(1, n * secs / 60))));
        }
        say(sender, "depois: /spt bench sweep <prefixo> [n]   — aceita varios separados por virgula");
    }

    static void one(ICommandSender sender, String entity, int count) {
        if (!ready(sender, count)) return;
        if (!EntityList.field_75625_b.containsKey(entity)) {
            say(sender, "no entity registered as \"" + entity + "\" — try /spt bench list " + entity);
            return;
        }
        queue.add(new Job(Kind.ENTITY, entity, count, null));
        begin(sender);
    }

    static void block(ICommandSender sender, String blockName, int count) {
        if (!ready(sender, count)) return;
        if (Block.field_149771_c.func_82594_a(blockName) == null) {
            say(sender, "no block registered as \"" + blockName + "\"");
            return;
        }
        queue.add(new Job(Kind.BLOCK, blockName, count, null));
        begin(sender);
    }

    static void sweep(ICommandSender sender, String filter, int count) {
        if (!ready(sender, count)) return;
        // Virgula separa varios filtros, pra nao ter que rodar um sweep por mod e ficar de baba-ovo
        // do prompt: "sweep twilight,erebus,sus" enfileira os tres de uma vez.
        final List<String> names = new ArrayList<String>();
        for (String piece : filter.split(",")) {
            final String trimmed = piece.trim();
            if (trimmed.isEmpty()) continue;
            for (String n : matching(trimmed)) if (!names.contains(n)) names.add(n);
        }
        Collections.sort(names);
        if (names.isEmpty()) { say(sender, "nothing matches \"" + filter + "\""); return; }

        // Nao se mede setecentas entidades pra achar as cinco que pesam. Quando a lista passa do
        // limite, a amostra e tirada em passo constante ao longo dela inteira - nao os primeiros N,
        // que na ordem alfabetica seriam todos do mesmo canto do mod.
        final int total = names.size();
        if (total > sampleSize) {
            final List<String> picked = new ArrayList<String>(sampleSize);
            for (int i = 0; i < sampleSize; i++) picked.add(names.get((int) ((long) i * total / sampleSize)));
            names.clear();
            names.addAll(picked);
            say(sender, "amostra de " + sampleSize + " das " + total
                      + " — passo constante pela lista. /spt bench sample <n> muda isso.");
        }
        for (String name : names) queue.add(new Job(Kind.ENTITY, name, count, null));
        say(sender, "sweeping " + names.size() + " entities, about "
                  + (names.size() * (BASELINE_TICKS + SETTLE_TICKS + MEASURE_TICKS) / 20) + "s total");
        begin(sender);
    }

    static void ab(ICommandSender sender, String cfgKey, String entity, int count) {
        if (!ready(sender, count)) return;
        if (cfgField(cfgKey) == null) { say(sender, "no boolean switch named \"" + cfgKey + "\" — /spt bench keys"); return; }
        if (!EntityList.field_75625_b.containsKey(entity)) { say(sender, "no entity named \"" + entity + "\""); return; }
        queue.add(new Job(Kind.ENTITY, entity, count, cfgKey));
        begin(sender);
    }

    static void sample(ICommandSender sender, int n) {
        sampleSize = Math.max(1, Math.min(400, n));
        say(sender, "sweeps agora testam ate " + sampleSize + " entidades distintas");
    }

    /**
     * Kills every entity in the world that is not a player, and says how many.
     *
     * A measurement is only as clean as what is already standing there. A flat world made for
     * testing collects things fast — a couple of hundred cows from one bone meal accident, the
     * previous run's leftovers if it was aborted the hard way — and each of them is in the baseline
     * AND in the measurement, which makes small differences disappear into the noise.
     *
     * peaceful and back is the vanilla way to do this and it only clears hostiles. This clears
     * everything that is not a player, which is what a bench actually wants.
     */
    static void clear(ICommandSender sender) {
        if (!(sender instanceof EntityPlayer)) { say(sender, "run this as a player"); return; }
        if (!((EntityPlayer) sender).field_71075_bZ.field_75098_d) {
            say(sender, "creative only — this kills everything that is not a player");
            return;
        }
        final World world = ((EntityPlayer) sender).func_130014_f_();
        final List<Entity> doomed = new ArrayList<Entity>();
        for (Object o : world.field_147482_g) {
            if (o instanceof Entity && !(o instanceof EntityPlayer)) doomed.add((Entity) o);
        }
        for (Entity e : doomed) if (!e.field_70128_L) e.func_70106_y();
        say(sender, doomed.size() + " entidade(s) removida(s) — o mundo esta limpo pra medir");
    }

    static void stop(ICommandSender sender) {
        if (!running()) { say(sender, "nothing running"); return; }
        restoreAb();
        cleanup();
        queue.clear();
        phase = Phase.IDLE;
        say(sender, "aborted; everything spawned or placed has been undone");
    }

    // ---------------------------------------------------------------- maquina

    static void tick() {
        if (phase == Phase.IDLE) return;
        if (--ticksLeft > 0) return;

        switch (phase) {
            case BASELINE:
                current.empty = windowMs();
                warnIfCrowded();
                put();
                current.alive = countAlive();
                resetWindow();
                phase = Phase.SETTLE_A;
                ticksLeft = SETTLE_TICKS;
                break;

            case SETTLE_A:
                resetWindow();
                phase = Phase.MEASURE_A;
                ticksLeft = MEASURE_TICKS;
                break;

            case MEASURE_A:
                current.withIt = windowMs();
                current.alive = countAlive();
                if (job.abKey == null) { finish(); break; }
                current.ab = true;
                flipAb(false);                       // agora com o patch DESLIGADO
                resetWindow();
                phase = Phase.SETTLE_B;
                ticksLeft = SETTLE_TICKS;
                break;

            case SETTLE_B:
                resetWindow();
                phase = Phase.MEASURE_B;
                ticksLeft = MEASURE_TICKS;
                break;

            case MEASURE_B:
                current.withItOff = windowMs();
                restoreAb();
                finish();
                break;

            default:
                phase = Phase.IDLE;
        }
    }

    private static void finish() {
        cleanup();
        results.add(current);
        reportOne(current);
        nextJob();
    }

    private static void nextJob() {
        if (queue.isEmpty()) {
            if (results.size() > 1) reportTable();
            results.clear();
            phase = Phase.IDLE;
            say(listener, "done");
            return;
        }
        job = queue.poll();
        current = new Result();
        current.label = job.name + " x" + job.count + (job.abKey == null ? "" : "  [" + job.abKey + "]");
        current.asked = job.count;
        if (job.abKey != null) flipAb(true);          // primeira medida com o patch LIGADO
        resetWindow();
        phase = Phase.BASELINE;
        ticksLeft = BASELINE_TICKS;
        say(listener, "» " + current.label);
    }

    private static void begin(ICommandSender sender) {
        listener = sender;
        results.clear();
        nextJob();
    }

    // ---------------------------------------------------------------- medida

    /** Um mundo com bicho de sobra mede o bicho de sobra junto, e some com a diferenca no ruido. */
    private static void warnIfCrowded() {
        if (!(listener instanceof EntityPlayer)) return;
        int others = 0;
        for (Object o : ((EntityPlayer) listener).func_130014_f_().field_147482_g) {
            if (o instanceof Entity && !(o instanceof EntityPlayer)) others++;
        }
        if (others > 20) {
            say(listener, "  ⚠ " + others + " entidades ja estavam no mundo — /spt bench clear antes de medir");
        }
    }

    private static int countAlive() {
        if (job.kind == Kind.BLOCK) return placed.size();
        int n = 0;
        for (Entity e : spawned) if (e != null && !e.field_70128_L) n++;
        return n;
    }

    // ---------------------------------------------------------------- colocar e tirar

    private static void put() {
        if (!(listener instanceof EntityPlayer)) return;
        final EntityPlayer player = (EntityPlayer) listener;
        final World world = player.func_130014_f_();
        if (job.kind == Kind.ENTITY) putEntities(player, world); else putBlocks(player, world);
        current.took = job.kind == Kind.ENTITY ? spawned.size() : placed.size();
        if (current.took < current.asked) {
            current.note = "só " + current.took + " de " + current.asked + " entraram";
        }
    }

    private static void putEntities(EntityPlayer player, World world) {
        // Um anel, nao uma pilha: mobs empilhados medem colisao entre si em vez de medirem o mob.
        for (int i = 0; i < job.count; i++) {
            final Entity entity = EntityList.func_75620_a(job.name, world);
            if (entity == null) continue;
            final double angle = (Math.PI * 2.0D) * i / job.count;
            final double radius = 6.0D + (i % 7);
            entity.func_70012_b(player.field_70165_t + Math.cos(angle) * radius,
                                player.field_70163_u + 1.0D,
                                player.field_70161_v + Math.sin(angle) * radius,
                                0.0F, 0.0F);
            if (world.func_72838_d(entity)) spawned.add(entity);
        }
    }

    private static void putBlocks(EntityPlayer player, World world) {
        final Block block = (Block) Block.field_149771_c.func_82594_a(job.name);
        if (block == null) return;
        final int side = (int) Math.ceil(Math.sqrt(job.count));
        final int baseX = (int) Math.floor(player.field_70165_t) - side / 2;
        final int baseZ = (int) Math.floor(player.field_70161_v) - side / 2;
        final int y = (int) Math.floor(player.field_70163_u);
        int done = 0;
        for (int dx = 0; dx < side && done < job.count; dx++) {
            for (int dz = 0; dz < side && done < job.count; dz++) {
                final int x = baseX + dx, z = baseZ + dz;
                placed.add(new Restore(x, y, z, world.func_147439_a(x, y, z), world.func_72805_g(x, y, z)));
                world.func_147465_d(x, y, z, block, 0, 3);
                done++;
            }
        }
    }

    private static void cleanup() {
        for (Entity e : spawned) if (e != null && !e.field_70128_L) e.func_70106_y();
        spawned.clear();
        if (!placed.isEmpty() && listener instanceof EntityPlayer) {
            final World world = ((EntityPlayer) listener).func_130014_f_();
            for (Restore r : placed) {
                world.func_147465_d(r.x, r.y, r.z, r.was, r.meta, 3);
            }
        }
        placed.clear();
    }

    // ---------------------------------------------------------------- modo a/b

    private static Field cfgField(String name) {
        try {
            final Field f = Cfg.class.getField(name);
            return f.getType() == boolean.class ? f : null;
        } catch (Throwable t) { return null; }
    }

    private static void flipAb(boolean value) {
        final Field f = cfgField(job.abKey);
        if (f == null) return;
        try {
            if (abOriginal == null) abOriginal = Boolean.valueOf(f.getBoolean(null));
            f.setBoolean(null, value);
        } catch (Throwable t) {
            say(listener, "could not flip " + job.abKey + ": " + t);
        }
    }

    private static void restoreAb() {
        if (abOriginal == null || job == null || job.abKey == null) { abOriginal = null; return; }
        final Field f = cfgField(job.abKey);
        try { if (f != null) f.setBoolean(null, abOriginal.booleanValue()); } catch (Throwable t) { }
        abOriginal = null;
    }

    // ---------------------------------------------------------------- saida

    private static void reportOne(Result r) {
        say(listener, String.format(Locale.ROOT, "  vazio %6.2f  com %6.2f  →  custo %6.2f ms/tick  (%.2f por 100)",
                r.empty, r.withIt, r.cost(), r.per100()));
        if (r.ab) {
            say(listener, String.format(Locale.ROOT, "  com o patch DESLIGADO: %6.2f  →  o patch economiza %6.2f ms/tick",
                    r.withItOff, r.abDelta()));
        }
        if (!r.note.isEmpty()) say(listener, "  ⚠ " + r.note);
        if (r.alive < r.took * 0.8D) {
            say(listener, "  ⚠ " + (r.took - r.alive) + " morreram durante a medida — número pouco confiável");
        }
        if (!r.ab && r.cost() < 0.5D) say(listener, "  abaixo de meio milissegundo: esse não é o seu problema");
    }

    private static void reportTable() {
        final List<Result> sorted = new ArrayList<Result>(results);
        Collections.sort(sorted, new Comparator<Result>() {
            public int compare(Result a, Result b) { return Double.compare(b.cost(), a.cost()); }
        });
        say(listener, "=== ranking, o mais caro primeiro ===");
        for (Result r : sorted) {
            say(listener, String.format(Locale.ROOT, "  %8.2f ms/tick  %-34s  vivos %d/%d",
                    r.cost(), r.label, r.alive, r.asked));
        }
    }

    // ---------------------------------------------------------------- utilidades

    private static boolean ready(ICommandSender sender, int count) {
        if (running()) { say(sender, "a run is already going — /spt bench stop first"); return false; }
        if (!(sender instanceof EntityPlayer)) { say(sender, "run this as a player, not from the console"); return false; }
        if (!((EntityPlayer) sender).field_71075_bZ.field_75098_d) {
            say(sender, "creative only. This spawns things, and a survival world is not a test bench.");
            return false;
        }
        if (count < 1 || count > MAX_COUNT) { say(sender, "count must be between 1 and " + MAX_COUNT); return false; }
        return true;
    }

    private static List<String> matching(String filter) {
        final List<String> names = new ArrayList<String>();
        for (Object key : EntityList.field_75625_b.keySet()) {
            if (!(key instanceof String)) continue;
            final String name = (String) key;
            if (filter == null || name.toLowerCase(Locale.ROOT).contains(filter.toLowerCase(Locale.ROOT))) {
                names.add(name);
            }
        }
        Collections.sort(names);
        return names;
    }

    private static void printWrapped(ICommandSender sender, List<String> names) {
        StringBuilder line = new StringBuilder();
        for (String name : names) {
            if (line.length() > 0 && line.length() + name.length() + 2 > 90) {
                say(sender, "  " + line); line.setLength(0);
            }
            if (line.length() > 0) line.append(", ");
            line.append(name);
        }
        if (line.length() > 0) say(sender, "  " + line);
    }

    private static void say(ICommandSender sender, String message) {
        if (sender == null) return;
        sender.func_145747_a(new ChatComponentText("[SondPlayTweaks] " + message));
    }
}
