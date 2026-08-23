package com.sondplay.tweaks;

import net.minecraft.block.Block;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.IProjectile;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ChatComponentText;
import net.minecraft.world.World;

import java.io.File;
import java.io.FileWriter;
import java.io.Writer;
import java.lang.reflect.Field;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Puts a known number of one thing into an empty world and reports what it costs the server tick.
 *
 * WHY IT EXISTS. A spark profile of a live world tells you what was expensive where the player was
 * standing. The profile this pack was tuned from was taken at sea, so it named OreSpawn's Crab,
 * WaterDragon, SeaViper and AttackSquid and said nothing at all about Twilight Forest, Erebus or
 * Superheroes Unlimited — not because those are cheap, but because none of them were in the water.
 * Reading that as "only OreSpawn is expensive" is reading the location, not the mods.
 *
 * WHAT IT MEASURES. The tick, end to end, timed from the START and END of ServerTickEvent. The
 * server keeps its own tickTimeArray and reading that would be simpler, but it is a rolling window
 * of a hundred ticks: a measurement shorter than five seconds measures a window that has not turned
 * over yet, which made every phase five seconds long and a sweep of a large mod take hours.
 *
 * HOW MANY TIMES IT MEASURES, AND WHY IT DIFFERS BY MODE. Two identical runs of the same subject
 * came out at 9.01 and 10.76 ms, so the noise floor here is around 1.8 ms.
 *
 *   sweep   one window per subject. Triage is looking for the difference between 2 and 91 ms, which
 *           is far above that floor, and a second window per subject would double an already long
 *           run to buy precision nobody is going to use.
 *   one     three windows, reported as the median with the spread beside it, because a single
 *           number invites more confidence than one window earns.
 *   ab      the switch is flipped between every window and the two sides are alternated — on, off,
 *           on, off, on, off — then averaged. Measuring all of A and then all of B lets anything
 *           that drifts during the run land entirely on one side and be read as the patch working.
 *           Alternating cancels drift; averaging three of each cuts the floor.
 *
 * PROJECTILES ARE SKIPPED. Six of the first twenty-five sampled were arrows and thrown things, which
 * die on contact: they measured the explosion rather than the entity, and one came out negative.
 * Anything implementing IProjectile, or extending EntityThrowable or EntityFireball, is not queued.
 *
 * THE SAMPLE IS SHUFFLED, not taken at a constant stride. Stride over an alphabetical list is
 * systematic, not random, and mod authors name things in families — which is exactly why those six
 * projectiles arrived together. The shuffle uses a fixed seed so two runs of the same filter compare.
 *
 * RESULTS GO TO A FILE. A sweep of a large mod produces hundreds of lines and the chat buffer holds
 * about a hundred, so most of a long run would scroll away before it could be read. Every result is
 * appended to config/sondplaytweaks-bench.csv as it completes; the chat gets progress and the top of
 * the ranking.
 *
 * IT REFUSES OUTSIDE CREATIVE. Dropping hundreds of hostile mobs into a survival world is not a
 * measurement, it is an accident. Everything spawned or placed is undone, including on abort.
 */
public final class Bench {

    private Bench() {}

    private static final int BASELINE_TICKS = 40;   // 2 s parado
    private static final int SETTLE_TICKS   = 20;   // 1 s pro assunto assentar
    private static final int MEASURE_TICKS  = 60;   // 3 s medindo
    private static final int MAX_COUNT      = 800;
    private static final int DEFAULT_SAMPLE = 25;
    private static final int REPS_ONE       = 3;
    private static final int REPS_AB        = 3;    // tres de cada lado, alternados
    private static final int BASELINE_EVERY = 10;   // a cada quantos assuntos o vazio e remedido
    private static final long SHUFFLE_SEED  = 20260822L;
    private static final File CSV = new File("config/sondplaytweaks-bench.csv");
    private static final String NL = System.getProperty("line.separator");

    /**
     * Holds the name of the subject currently being spawned, so a crash names its own cause.
     *
     * Some entity types cannot be created from their name alone. Vanilla's own FallingSand is one:
     * built with no NBT its block stays null and the first tick throws inside World.updateEntities,
     * which is a server crash, not an exception this code could catch. /summon FallingSand does the
     * same thing in an unmodded 1.7.10, so it is not something a mod did.
     *
     * Guessing which of eleven hundred registered names behave like that is not something a list can
     * be trusted to do -- most of them belong to mods nobody here has read. So instead of predicting
     * it, the run records what it is about to touch. If the file is still there when the next run
     * starts, that subject took the game down: it is written into the csv as skipped, and from then
     * on the resume passes over it like any other finished row.
     */
    private static final File CRASH_MARK = new File("config/sondplaytweaks-bench.current");

    /**
     * Where the sample size lives between sessions.
     *
     * It used to be a static field and nothing else, which is fine until the game restarts -- and a
     * long sweep is exactly the thing that gets interrupted. On 22/08/26 a sweep of 261 was set to
     * 900, the game crashed on an unspawnable entity, and the run after it silently went back to the
     * factory 25 and measured a tenth of the list. Nothing was wrong with the output; there was just
     * far less of it than anybody had asked for, and only counting the rows showed it.
     */
    private static final File SAMPLE_FILE = new File("config/sondplaytweaks-bench.sample");

    /** Segundos por assunto numa varredura, contando que so um vazio em BASELINE_EVERY e remedido. */
    private static int secsPerSubject() {
        final int perBatch = BASELINE_TICKS + BASELINE_EVERY * (SETTLE_TICKS + MEASURE_TICKS);
        return Math.max(1, perBatch / BASELINE_EVERY / 20);
    }

    private enum Kind { ENTITY, BLOCK }
    private enum Phase { IDLE, BASELINE, SETTLE, MEASURE }

    private static final class Job {
        final Kind kind; final String name; final int count; final String abKey;
        Job(Kind kind, String name, int count, String abKey) {
            this.kind = kind; this.name = name; this.count = count; this.abKey = abKey;
        }
        int reps() { return abKey != null ? REPS_AB * 2 : (kind == Kind.BLOCK ? 1 : repsForPlain); }
    }

    private static int repsForPlain = 1;            // sweep usa 1, "one" sobe pra REPS_ONE

    private static final class Result {
        String label, note = "";
        int asked, took, alive;
        double empty;
        boolean ab;
        final List<Double> on = new ArrayList<Double>();
        final List<Double> off = new ArrayList<Double>();
        double cost()    { return median(on) - empty; }
        double costOff() { return median(off) - empty; }
        double spread()  { return on.size() < 2 ? 0.0D : max(on) - min(on); }
        double abDelta() { return median(off) - median(on); }
    }

    private static final Deque<Job> queue = new ArrayDeque<Job>();
    private static final List<Result> results = new ArrayList<Result>();
    private static final List<Entity> spawned = new ArrayList<Entity>();

    private static final class Restore {
        final int x, y, z, meta; final Block was;
        Restore(int x, int y, int z, Block was, int meta) { this.x=x; this.y=y; this.z=z; this.was=was; this.meta=meta; }
    }
    private static final List<Restore> placed = new ArrayList<Restore>();

    private static Phase phase = Phase.IDLE;
    private static int ticksLeft, repsLeft, doneJobs, totalJobs;
    private static boolean abStateOn;
    private static Job job;
    private static Result current;
    private static ICommandSender listener;
    private static Boolean abOriginal;
    private static int sampleSize = -1;
    private static Boolean spawningWas;
    private static double lastBaseline;
    private static int jobsSinceBaseline;
    private static boolean baselineWasReused;
    private static int leftovers;
    private static int worldEntities;
    private static double lastCost;

    // cronometro: cada tick da janela e guardado, e a janela vale pela MEDIANA, nao pela media.
    //
    // O servidor salva o mundo a cada 900 ticks. Uma janela de 40 ou 60 ticks tem alguns por cento de
    // chance de cair em cima de um autosave, e um unico tick de cem milissegundos diluido em quarenta
    // levanta a media em dois e meio. Foi o que apareceu na primeira varredura: seis baselines do
    // mesmo mundo plano vazio, medindo entre 1,27 e 5,47 ms. Com a media, esse fantasma entrava no
    // custo de quem estivesse sendo medido na hora, e todo assunto abaixo de uns quatro milissegundos
    // virava ruido - inclusive os seis que sairam negativos. A mediana ignora o pico inteiro.
    private static long tickStartNanos;
    private static final long[] tickSamples = new long[256];
    private static int windowTicks;

    static void tickStart() { tickStartNanos = System.nanoTime(); }

    static void tickEnd() {
        if (phase == Phase.IDLE || tickStartNanos == 0L) return;
        final long elapsed = System.nanoTime() - tickStartNanos;
        if (windowTicks < tickSamples.length) tickSamples[windowTicks++] = elapsed;
    }

    private static void resetWindow() { windowTicks = 0; }

    private static double windowMs() {
        if (windowTicks == 0) return 0.0D;
        final long[] copy = java.util.Arrays.copyOf(tickSamples, windowTicks);
        java.util.Arrays.sort(copy);
        return copy[copy.length / 2] / 1.0e6D;
    }

    static boolean running() { return phase != Phase.IDLE; }

    // ---------------------------------------------------------------- entradas

    static void help(ICommandSender s) {
        say(s, "/spt bench <entity> [n]             um mob, tres medidas, mediana e dispersao");
        say(s, "/spt bench block <bloco> [n]        um bloco, em grade");
        say(s, "/spt bench sweep <filtro> [n]       lote, uma medida cada, ranqueado");
        say(s, "   filtro \"noprefix\" = vanilla + OreSpawn, os que nao tem modid no nome");
        say(s, "/spt bench ab <chave> <entity> [n]  patch ligado e desligado, alternado 3x");
        say(s, "/spt bench clear                    mata tudo que nao e jogador");
        say(s, "/spt bench sample <n>               entidades distintas por sweep (agora " + sampleSize() + ")");
        say(s, "/spt bench mods                     entidades por mod, e quanto demora");
        say(s, "/spt bench fresh                    arquiva o csv e recomeca a varredura do zero");
        say(s, "/spt bench list [filtro] · keys · stop");
        say(s, "resultados vao para config/sondplaytweaks-bench.csv");
    }

    static void list(ICommandSender sender, String filter) {
        final List<String> names = matching(filter);
        say(sender, names.size() + " nome(s)" + (filter == null ? "" : " com \"" + filter + "\""));
        printWrapped(sender, names);
    }

    static void keys(ICommandSender sender) {
        final List<String> names = new ArrayList<String>();
        for (Field f : Cfg.class.getFields()) if (f.getType() == boolean.class) names.add(f.getName());
        Collections.sort(names);
        say(sender, names.size() + " chave(s) que o modo ab aceita:");
        printWrapped(sender, names);
    }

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
        final int secs = secsPerSubject();
        say(sender, rows.size() + " prefixo(s). Um sweep custa " + secs + "s por entidade:");
        for (java.util.Map.Entry<String, Integer> e : rows) {
            final int n = e.getValue().intValue();
            say(sender, String.format(Locale.ROOT, "  %-22s %4d entidades   sweep = %d min",
                    e.getKey(), Integer.valueOf(n), Integer.valueOf(Math.max(1, n * secs / 60))));
        }
    }

    static void clear(ICommandSender sender) {
        if (!creative(sender)) return;
        final World world = ((EntityPlayer) sender).func_130014_f_();
        final List<Entity> doomed = new ArrayList<Entity>();
        for (Object o : world.field_147482_g) if (o instanceof Entity && !(o instanceof EntityPlayer)) doomed.add((Entity) o);
        for (Entity e : doomed) if (!e.field_70128_L) e.func_70106_y();
        say(sender, doomed.size() + " entidade(s) removida(s) — mundo limpo pra medir");
    }

    static void sample(ICommandSender sender, int n) {
        sampleSize = Math.max(1, Math.min(2000, n));
        Writer w = null;
        try {
            if (SAMPLE_FILE.getParentFile() != null) SAMPLE_FILE.getParentFile().mkdirs();
            w = new FileWriter(SAMPLE_FILE, false);
            w.write(Integer.toString(sampleSize));
        } catch (Throwable t) {
        } finally {
            if (w != null) try { w.close(); } catch (Throwable t) { }
        }
        say(sender, "sweeps agora testam ate " + sampleSize + " entidades distintas,"
                  + " e isso sobrevive a fechar o jogo");
    }

    private static int sampleSize() {
        if (sampleSize > 0) return sampleSize;
        sampleSize = DEFAULT_SAMPLE;
        java.io.BufferedReader r = null;
        try {
            if (SAMPLE_FILE.isFile()) {
                r = new java.io.BufferedReader(new java.io.FileReader(SAMPLE_FILE));
                final String line = r.readLine();
                if (line != null) sampleSize = Math.max(1, Math.min(2000, Integer.parseInt(line.trim())));
            }
        } catch (Throwable t) {
        } finally {
            if (r != null) try { r.close(); } catch (Throwable t) { }
        }
        return sampleSize;
    }

    static void one(ICommandSender sender, String entity, int count) {
        if (!ready(sender, count)) return;
        if (!EntityList.field_75625_b.containsKey(entity)) {
            say(sender, "nao existe entidade \"" + entity + "\" — /spt bench list " + entity);
            return;
        }
        repsForPlain = REPS_ONE;
        queue.add(new Job(Kind.ENTITY, entity, count, null));
        begin(sender);
    }

    static void block(ICommandSender sender, String blockName, int count) {
        if (!ready(sender, count)) return;
        if (Block.field_149771_c.func_82594_a(blockName) == null) { say(sender, "nao existe bloco \"" + blockName + "\""); return; }
        queue.add(new Job(Kind.BLOCK, blockName, count, null));
        begin(sender);
    }

    static void sweep(ICommandSender sender, String filter, int count) {
        if (!ready(sender, count)) return;
        // Antes de montar a fila, e nao junto com o resto do arranque: e a leitura do csv logo
        // abaixo que decide quem fica de fora, e enterrar o assunto da rodada passada depois dela
        // deixava ele entrar na fila mais uma vez e derrubar o jogo de novo no mesmo dia.
        buryLastCrash(sender);

        final List<String> names = new ArrayList<String>();
        for (String piece : filter.split(",")) {
            final String trimmed = piece.trim();
            if (trimmed.isEmpty()) continue;
            for (String n : matching(trimmed)) if (!names.contains(n)) names.add(n);
        }
        if (names.isEmpty()) { say(sender, "nada casa com \"" + filter + "\""); return; }

        final int beforeFilter = names.size();
        dropProjectiles(names, sender);
        final int beforeDone = names.size();
        names.removeAll(alreadyMeasured());
        if (beforeDone != names.size()) {
            say(sender, (beforeDone - names.size()) + " ja medidos, fora da fila — /spt bench fresh pra recomecar do zero");
        }
        if (names.isEmpty()) { say(sender, "tudo desse filtro ja foi medido"); return; }
        if (names.isEmpty()) { say(sender, "so havia projetil nesse filtro, e projetil nao mede nada"); return; }

        // Embaralhado, nao em passo: passo sobre lista alfabetica e sistematico, e autor de mod nomeia
        // em familia - foi assim que seis projeteis vizinhos cairam na mesma amostra. Semente fixa
        // para que duas rodadas do mesmo filtro comparem entre si.
        final int total = names.size();
        final int cap = sampleSize();
        if (total > cap) {
            Collections.shuffle(names, new Random(SHUFFLE_SEED));
            while (names.size() > cap) names.remove(names.size() - 1);
            Collections.sort(names);
            say(sender, "=========================================================");
            say(sender, "  ATENCAO: " + total + " casam o filtro, mas so " + cap + " serao medidas.");
            say(sender, "  Para medir todas:  /spt bench sample " + total);
            say(sender, "=========================================================");
        } else {
            say(sender, "medindo as " + total + " que casam, sem corte");
        }
        if (beforeFilter != total) say(sender, (beforeFilter - total) + " que nao medem nada fora da fila (projetil, bloco caindo, quadro)");

        repsForPlain = 1;
        for (String name : names) queue.add(new Job(Kind.ENTITY, name, count, null));
        begin(sender);
    }

    static void ab(ICommandSender sender, String cfgKey, String entity, int count) {
        if (!ready(sender, count)) return;
        if (cfgField(cfgKey) == null) { say(sender, "nao existe chave booleana \"" + cfgKey + "\" — /spt bench keys"); return; }
        if (!EntityList.field_75625_b.containsKey(entity)) { say(sender, "nao existe entidade \"" + entity + "\""); return; }
        queue.add(new Job(Kind.ENTITY, entity, count, cfgKey));
        begin(sender);
    }

    static void stop(ICommandSender sender) {
        if (!running()) { say(sender, "nada rodando"); return; }
        restoreAb();
        clearPending();
        releaseMobSpawning();
        cleanup();
        queue.clear();
        phase = Phase.IDLE;
        say(sender, "abortado; tudo que foi spawnado ou colocado voltou ao normal");
    }

    // ---------------------------------------------------------------- maquina

    static void tick() {
        if (phase == Phase.IDLE) return;
        if (--ticksLeft > 0) return;

        switch (phase) {
            case BASELINE:
                current.empty = windowMs();
                lastBaseline = current.empty;
                jobsSinceBaseline = 0;
                put();
                if (job.kind == Kind.ENTITY && current.took == 0) { skipEmpty(); break; }
                goSettle();
                break;

            case SETTLE:
                resetWindow();
                phase = Phase.MEASURE;
                ticksLeft = MEASURE_TICKS;
                break;

            case MEASURE:
                (abStateOn || job.abKey == null ? current.on : current.off).add(Double.valueOf(windowMs()));
                current.alive = countAlive();
                worldEntities = countWorld();
                if (--repsLeft > 0) {
                    if (job.abKey != null) { abStateOn = !abStateOn; flipAb(abStateOn); }
                    goSettle();
                } else {
                    clearPending();
                    lastCost = current.cost();
                    restoreAb();
                    cleanup();
                    results.add(current);
                    writeCsv(current);
                    reportOne(current);
                    nextJob();
                }
                break;

            default:
                phase = Phase.IDLE;
        }
    }

    private static void clearPending() {
        if (CRASH_MARK.isFile()) CRASH_MARK.delete();
    }

    private static void markPending(String name) {
        Writer w = null;
        try {
            if (CRASH_MARK.getParentFile() != null) CRASH_MARK.getParentFile().mkdirs();
            w = new FileWriter(CRASH_MARK, false);
            w.write(name);
        } catch (Throwable t) {
        } finally {
            if (w != null) try { w.close(); } catch (Throwable t) { }
        }
    }

    /** Whatever the last run was holding when it died, written off so the resume steps over it. */
    private static void buryLastCrash(ICommandSender sender) {
        if (!CRASH_MARK.isFile()) return;
        String name = null;
        java.io.BufferedReader r = null;
        try {
            r = new java.io.BufferedReader(new java.io.FileReader(CRASH_MARK));
            name = r.readLine();
        } catch (Throwable t) {
        } finally {
            if (r != null) try { r.close(); } catch (Throwable t) { }
        }
        clearPending();
        if (name == null || name.trim().isEmpty()) return;

        final Result dead = new Result();
        dead.label = name.trim() + " x0";
        dead.note = "derrubou o jogo na rodada passada - pulado daqui pra frente";
        job = null;
        baselineWasReused = false;
        writeCsv(dead);
        say(sender, "\"" + name.trim() + "\" derrubou a rodada passada; anotado no csv e fora da fila");
    }

    private static void recordSkip() {
        clearPending();
        current.note = "nenhum nasceu - o mod recusou o spawn";
        results.add(current);
        writeCsv(current);
        say(listener, "  " + job.name + ": nenhum nasceu, pulando");
        cleanup();
    }

    private static void skipEmpty() {
        recordSkip();
        nextJob();
    }

    private static void goSettle() {
        resetWindow();
        phase = Phase.SETTLE;
        ticksLeft = SETTLE_TICKS;
    }

    /**
     * Advances to the next subject, looping rather than recursing past the ones that cannot be run.
     *
     * A subject where nothing spawned takes no time to reject, and a sweep of seven hundred can hit a
     * long run of them where a mod registers entities it will not let anyone create. Skipping by
     * calling this method again would nest one stack frame per rejection.
     */
    private static void nextJob() {
        while (true) {
            if (queue.isEmpty()) {
                if (results.size() > 1) reportTable();
                clearPending();
                releaseMobSpawning();
                say(listener, "pronto — " + results.size() + " resultado(s) em " + CSV.getPath());
                results.clear();
                phase = Phase.IDLE;
                return;
            }

            job = queue.poll();
            doneJobs++;
            current = new Result();
            current.label = job.name + " x" + job.count + (job.abKey == null ? "" : "  [" + job.abKey + "]");
            current.asked = job.count;
            current.ab = job.abKey != null;
            repsLeft = job.reps();
            if (job.abKey != null) { abStateOn = true; flipAb(true); }

            if (totalJobs > 4 && doneJobs % 10 == 1) {
                say(listener, doneJobs + "/" + totalJobs + " — faltam ~"
                            + ((totalJobs - doneJobs) * secsPerSubject() / 60) + " min");
            }

            sweepWorldClean();
            resetWindow();

            // O vazio e sempre o mesmo vazio, porque o mundo acaba de ser limpo. Remedi-lo por
            // assunto gastaria um terco de uma varredura de setecentos cronometrando a mesma coisa:
            // vinte e cinco dos setenta e seis minutos. Remede a cada BASELINE_EVERY, o que ainda
            // pega deriva dentro de dois minutos, e cada linha do csv diz qual dos dois foi.
            // Vazio novo tambem depois de um assunto caro, custe o que custar em tempo: e depois
            // deles que sobra sujeira, e herdar um vazio limpo enquanto se mede um mundo sujo poe a
            // sujeira inteira na conta do proximo -- foi o que aconteceu com o bloco do L em 22/08.
            baselineWasReused = job.abKey == null && totalJobs > 4
                             && lastBaseline > 0.0D && jobsSinceBaseline < BASELINE_EVERY
                             && leftovers == 0 && lastCost < 20.0D;

            if (!baselineWasReused) {
                phase = Phase.BASELINE;
                ticksLeft = BASELINE_TICKS;
                return;
            }

            jobsSinceBaseline++;
            current.empty = lastBaseline;
            put();
            if (job.kind == Kind.ENTITY && current.took == 0) { recordSkip(); continue; }
            goSettle();
            return;
        }
    }

    private static void begin(ICommandSender sender) {
        listener = sender;
        results.clear();
        buryLastCrash(sender);   // para os modos que nao passam pelo sweep
        holdMobSpawning(sender);
        doneJobs = 0;
        totalJobs = queue.size();
        lastBaseline = 0.0D;
        jobsSinceBaseline = 0;
        lastCost = 0.0D;
        if (totalJobs > 1) {
            say(sender, totalJobs + " assunto(s), ~" + (totalJobs * secsPerSubject() / 60 + 1)
                      + " min — da pra parar no meio, o csv guarda o que ja foi");
        }
        nextJob();
    }

    // ---------------------------------------------------------------- colocar e tirar

    private static void put() {
        if (!(listener instanceof EntityPlayer)) return;
        markPending(job.name);
        final EntityPlayer player = (EntityPlayer) listener;
        final World world = player.func_130014_f_();
        if (job.kind == Kind.ENTITY) putEntities(player, world); else putBlocks(player, world);
        current.took = job.kind == Kind.ENTITY ? spawned.size() : placed.size();
        current.alive = current.took;
        if (current.took < current.asked) current.note = "so " + current.took + " de " + current.asked + " entraram";
    }

    private static void putEntities(EntityPlayer player, World world) {
        for (int i = 0; i < job.count; i++) {
            final Entity entity = EntityList.func_75620_a(job.name, world);
            if (entity == null) continue;
            final double angle = (Math.PI * 2.0D) * i / job.count;
            final double radius = 6.0D + (i % 7);
            entity.func_70012_b(player.field_70165_t + Math.cos(angle) * radius,
                                player.field_70163_u + 1.0D,
                                player.field_70161_v + Math.sin(angle) * radius, 0.0F, 0.0F);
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
            for (Restore r : placed) world.func_147465_d(r.x, r.y, r.z, r.was, r.meta, 3);
        }
        placed.clear();
    }

    /**
     * Everything alive in the world at the end of the window, not only what was asked for.
     *
     * Some subjects arrive with company. An OreSpawn Big Worm spawns twenty Small and twenty Medium
     * worms on its first tick, so a run of 150 of them is 6150 entities, and the difference is the
     * whole explanation for a client that drops to one frame a second and appears never to finish
     * despawning. Without this column the run reports 150 and the number reads as the cost of one
     * worm rather than the cost of one worm and its forty relatives -- which, for deciding what to
     * do about it, is the number that matters.
     */
    private static int countWorld() {
        if (!(listener instanceof EntityPlayer)) return 0;
        int n = 0;
        for (Object o : ((EntityPlayer) listener).func_130014_f_().field_147482_g) {
            if (o instanceof Entity && !(o instanceof EntityPlayer)) n++;
        }
        return n;
    }

    private static int countAlive() {
        if (job.kind == Kind.BLOCK) return placed.size();
        int n = 0;
        for (Entity e : spawned) if (e != null && !e.field_70128_L) n++;
        return n;
    }

    /**
     * Empties the world of everything that is not a player, before every single baseline.
     *
     * Not politeness: several of these mobs summon. An Advent of Ascension boss leaves its minions
     * behind, the minions are still there when the next subject is measured, and their cost lands on
     * that subject instead. Over a sweep of hundreds this accumulates in one direction, which reads
     * as "the later entries are more expensive" — a conclusion about the running order, not the mods.
     * Items dropped on death do the same thing more quietly.
     */
    /**
     * Turns natural spawning off for the length of a run, and puts it back exactly as it was.
     *
     * Two reasons, and the second one is worse than the first. Anything that wanders in during the
     * six seconds of a subject is counted as part of that subject: the world is emptied before the
     * baseline, so whatever arrived after it is pure addition to the number. And on 22/08/26 a
     * Superheroes villain spawned into the middle of a run, walked into one of the boats being
     * measured, and cast it to EntityLivingBase -- the server went down mid-sweep and took the
     * remaining subjects with it. That crash has its own patch now, but the run should not have had
     * a stranger in it to begin with.
     *
     * The previous value is remembered and restored, including when the run is aborted, so a world
     * that had spawning on gets it back.
     */
    private static void holdMobSpawning(ICommandSender sender) {
        if (!(sender instanceof EntityPlayer)) return;
        try {
            final net.minecraft.world.GameRules rules =
                    ((EntityPlayer) sender).func_130014_f_().func_82736_K();
            spawningWas = Boolean.valueOf(rules.func_82766_b("doMobSpawning"));
            if (spawningWas.booleanValue()) {
                rules.func_82764_b("doMobSpawning", "false");
                say(sender, "doMobSpawning desligado enquanto mede; volta ao normal no fim");
            }
        } catch (Throwable t) {
            spawningWas = null;
            say(sender, "nao consegui desligar o doMobSpawning: " + t);
        }
    }

    private static void releaseMobSpawning() {
        if (spawningWas == null || !(listener instanceof EntityPlayer)) { spawningWas = null; return; }
        try {
            ((EntityPlayer) listener).func_130014_f_().func_82736_K()
                    .func_82764_b("doMobSpawning", spawningWas.toString());
        } catch (Throwable t) { }
        spawningWas = null;
    }

    private static void sweepWorldClean() {
        leftovers = 0;
        if (!(listener instanceof EntityPlayer)) return;
        final World world = ((EntityPlayer) listener).func_130014_f_();
        final List<Entity> doomed = new ArrayList<Entity>();
        for (Object o : world.field_147482_g) {
            if (o instanceof Entity && !(o instanceof EntityPlayer)) doomed.add((Entity) o);
        }
        for (Entity e : doomed) if (!e.field_70128_L) e.func_70106_y();
        // Quem sobrevive a setDead nao e teoria: e a coluna do csv. Uma entidade que se recria, um
        // dono que refaz o filhote, um pedaco de multipart -- qualquer uma delas fica dentro da
        // medicao seguinte sem aparecer em lugar nenhum, e um bloco inteiro de assuntos vizinhos sai
        // dez vezes mais caro sem que nada no arquivo diga por que.
        for (Entity e : doomed) if (!e.field_70128_L) leftovers++;
    }

    /**
     * Subjects already written to the csv, so a sweep continues instead of restarting.
     *
     * A full sweep of Advent of Ascension is seven hundred subjects and over an hour of standing
     * still, and an hour is long enough that something will interrupt it — a crash, a pause menu, a
     * person with something else to do. Restarting from zero each time means the sweep never
     * finishes. Reading back what is already on disk means it can be done in pieces.
     */
    private static java.util.Set<String> alreadyMeasured() {
        final java.util.Set<String> done = new java.util.HashSet<String>();
        if (!CSV.isFile()) return done;
        java.io.BufferedReader r = null;
        try {
            r = new java.io.BufferedReader(new java.io.FileReader(CSV));
            String line;
            while ((line = r.readLine()) != null) {
                final String[] col = line.split(",", -1);
                if (col.length < 9) continue;
                // Uma linha de a/b nao conta como medida: senao um /spt bench ab feito antes some
                // silenciosamente da varredura completa depois, e o buraco nao aparece em lugar nenhum.
                if (!col[8].trim().isEmpty()) continue;
                final int x = col[0].lastIndexOf(" x");
                done.add(x > 0 ? col[0].substring(0, x) : col[0]);
            }
        } catch (Throwable t) {
        } finally {
            if (r != null) try { r.close(); } catch (Throwable t) { }
        }
        done.remove("subject");
        return done;
    }

    static void fresh(ICommandSender sender) {
        if (running()) { say(sender, "para a rodada primeiro — /spt bench stop"); return; }
        if (!CSV.isFile()) { say(sender, "nao ha csv pra limpar"); return; }
        final File keep = new File(CSV.getParentFile(), "sondplaytweaks-bench.anterior.csv");
        keep.delete();
        final boolean moved = CSV.renameTo(keep);
        say(sender, moved ? "csv anterior guardado como " + keep.getName() + "; o proximo sweep comeca do zero"
                          : "nao consegui mover o csv");
    }

    /** Projetil morre no impacto: mediria a explosao, nao a entidade. Um deles chegou a dar negativo. */
    private static void dropProjectiles(List<String> names, ICommandSender sender) {
        if (!(sender instanceof EntityPlayer)) return;
        final World world = ((EntityPlayer) sender).func_130014_f_();
        final List<String> keep = new ArrayList<String>(names.size());
        for (String name : names) {
            Entity probe = null;
            try { probe = EntityList.func_75620_a(name, world); } catch (Throwable t) { }
            final boolean projectile = probe instanceof IProjectile
                    || probe instanceof net.minecraft.entity.projectile.EntityThrowable
                    || probe instanceof net.minecraft.entity.projectile.EntityFireball;
            // Estas duas nascem sem o campo que o proprio tick delas le: o bloco de um FallingSand e
            // a direcao de um quadro. Sao formas do vanilla, entao valem tambem para as versoes que
            // os mods fazem em cima delas -- e o crash acontece dentro do World.updateEntities, onde
            // nao ha nada que este codigo possa pegar.
            final boolean bornIncomplete = probe instanceof net.minecraft.entity.item.EntityFallingBlock
                    || probe instanceof net.minecraft.entity.EntityHanging;
            if (probe != null && !projectile && !bornIncomplete) keep.add(name);
            if (probe != null) probe.func_70106_y();
        }
        names.clear();
        names.addAll(keep);
    }

    // ---------------------------------------------------------------- a/b

    private static Field cfgField(String name) {
        try {
            final Field f = Cfg.class.getField(name);
            return f.getType() == boolean.class ? f : null;
        } catch (Throwable t) { return null; }
    }

    private static void flipAb(boolean value) {
        if (job == null || job.abKey == null) return;
        final Field f = cfgField(job.abKey);
        if (f == null) return;
        try {
            if (abOriginal == null) abOriginal = Boolean.valueOf(f.getBoolean(null));
            f.setBoolean(null, value);
        } catch (Throwable t) { say(listener, "nao consegui virar " + job.abKey + ": " + t); }
    }

    private static void restoreAb() {
        if (abOriginal == null || job == null || job.abKey == null) { abOriginal = null; return; }
        final Field f = cfgField(job.abKey);
        try { if (f != null) f.setBoolean(null, abOriginal.booleanValue()); } catch (Throwable t) { }
        abOriginal = null;
    }

    // ---------------------------------------------------------------- saida

    private static void reportOne(Result r) {
        if (r.ab) {
            say(listener, String.format(Locale.ROOT, "  ligado %6.2f   desligado %6.2f   →  o patch economiza %6.2f ms/tick",
                    r.cost(), r.costOff(), r.abDelta()));
            final double floor = Math.max(r.spread(), 0.3D);
            if (Math.abs(r.abDelta()) < floor) {
                say(listener, String.format(Locale.ROOT,
                        "  a diferenca (%.2f) e menor que a propria variacao (%.2f) — inconclusivo, nao \"nao ajuda\"",
                        Double.valueOf(Math.abs(r.abDelta())), Double.valueOf(floor)));
            }
        } else {
            say(listener, String.format(Locale.ROOT, "  vazio %6.2f  →  custo %6.2f ms/tick  (%.3f por bicho)%s",
                    r.empty, r.cost(), r.alive == 0 ? 0.0D : r.cost() / r.alive,
                    r.on.size() > 1 ? String.format(Locale.ROOT, "  ±%.2f", Double.valueOf(r.spread())) : ""));
        }
        if (worldEntities > r.alive * 3 / 2 && r.alive > 0) {
            say(listener, String.format(Locale.ROOT,
                    "  ATENCAO: %d vivos no mundo, nao %d — este assunto traz companhia (%.1fx)",
                    Integer.valueOf(worldEntities), Integer.valueOf(r.alive),
                    Double.valueOf(worldEntities / (double) r.alive)));
        }
        if (!r.note.isEmpty()) say(listener, "  " + r.note);
        if (r.alive < r.took * 0.8D) say(listener, "  " + (r.took - r.alive) + " morreram — numero pouco confiavel");
    }

    private static void reportTable() {
        final List<Result> sorted = new ArrayList<Result>(results);
        Collections.sort(sorted, new Comparator<Result>() {
            public int compare(Result a, Result b) { return Double.compare(b.cost(), a.cost()); }
        });
        say(listener, "=== os 20 mais caros (a lista inteira esta no csv) ===");
        for (int i = 0; i < sorted.size() && i < 20; i++) {
            final Result r = sorted.get(i);
            say(listener, String.format(Locale.ROOT, "  %8.2f ms/tick  %-34s  vivos %d/%d",
                    r.cost(), r.label, Integer.valueOf(r.alive), Integer.valueOf(r.asked)));
        }
    }

    /** Uma linha por resultado, na hora: uma varredura longa nao pode depender do buffer do chat. */
    private static void writeCsv(Result r) {
        Writer w = null;
        try {
            final boolean firstTime = !CSV.exists();
            if (CSV.getParentFile() != null) CSV.getParentFile().mkdirs();
            w = new FileWriter(CSV, true);
            if (firstTime) {
                w.write("subject,asked,spawned,alive,empty_ms,cost_ms,cost_per_entity,spread_ms,"
                      + "ab_key,ab_off_ms,ab_saves_ms,baseline,leftovers,world_entities,note" + NL);
            }
            w.write(String.format(Locale.ROOT, "%s,%d,%d,%d,%.3f,%.3f,%.5f,%.3f,%s,%.3f,%.3f,%s,%d,%d,%s",
                    r.label.replace(',', ' '), Integer.valueOf(r.asked), Integer.valueOf(r.took),
                    Integer.valueOf(r.alive), Double.valueOf(r.empty), Double.valueOf(r.cost()),
                    Double.valueOf(r.alive == 0 ? 0.0D : r.cost() / r.alive), Double.valueOf(r.spread()),
                    r.ab && job != null ? job.abKey : "", Double.valueOf(r.ab ? r.costOff() : 0.0D),
                    Double.valueOf(r.ab ? r.abDelta() : 0.0D),
                    baselineWasReused ? "herdado" : "medido", Integer.valueOf(leftovers),
                    Integer.valueOf(worldEntities), r.note.replace(',', ' ')) + NL);
        } catch (Throwable t) {
            say(listener, "nao consegui gravar o csv: " + t);
        } finally {
            if (w != null) try { w.close(); } catch (Throwable t) { }
        }
    }

    // ---------------------------------------------------------------- utilidades

    private static double median(List<Double> xs) {
        if (xs.isEmpty()) return 0.0D;
        final List<Double> copy = new ArrayList<Double>(xs);
        Collections.sort(copy);
        return copy.get(copy.size() / 2).doubleValue();
    }

    private static double max(List<Double> xs) {
        double m = Double.NEGATIVE_INFINITY;
        for (Double d : xs) m = Math.max(m, d.doubleValue());
        return m;
    }

    private static double min(List<Double> xs) {
        double m = Double.POSITIVE_INFINITY;
        for (Double d : xs) m = Math.min(m, d.doubleValue());
        return m;
    }

    private static boolean creative(ICommandSender sender) {
        if (!(sender instanceof EntityPlayer)) { say(sender, "roda como jogador, nao pelo console"); return false; }
        if (!((EntityPlayer) sender).field_71075_bZ.field_75098_d) {
            say(sender, "so no criativo. Isto spawna coisa, e mundo de survival nao e bancada de teste.");
            return false;
        }
        return true;
    }

    private static boolean ready(ICommandSender sender, int count) {
        if (running()) { say(sender, "ja tem uma rodada em andamento — /spt bench stop primeiro"); return false; }
        if (!creative(sender)) return false;
        if (count < 1 || count > MAX_COUNT) { say(sender, "a quantidade tem que estar entre 1 e " + MAX_COUNT); return false; }
        return true;
    }

    /**
     * Registered names matching a filter, where "noprefix" means every name without a modid in front.
     *
     * That set is not a curiosity. It is vanilla plus OreSpawn plus anything else that registered
     * without a prefix, all in one run — and vanilla in the same run is the only scale any of these
     * numbers have. A modded mob at 5 ms means nothing until a zombie measured the same way sits
     * beside it. There is no other way to ask for that group: a substring filter cannot express
     * "has no dot".
     */
    private static List<String> matching(String filter) {
        final List<String> names = new ArrayList<String>();
        final boolean noPrefix = filter != null && "noprefix".equalsIgnoreCase(filter.trim());
        for (Object key : EntityList.field_75625_b.keySet()) {
            if (!(key instanceof String)) continue;
            final String name = (String) key;
            final boolean hit = filter == null ? true
                              : noPrefix ? name.indexOf('.') < 0
                              : name.toLowerCase(Locale.ROOT).contains(filter.toLowerCase(Locale.ROOT));
            if (hit) names.add(name);
        }
        Collections.sort(names);
        return names;
    }

    private static void printWrapped(ICommandSender sender, List<String> names) {
        StringBuilder line = new StringBuilder();
        for (String name : names) {
            if (line.length() > 0 && line.length() + name.length() + 2 > 90) { say(sender, "  " + line); line.setLength(0); }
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
