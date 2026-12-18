package com.wavesurvivor.horde.conquest.gen;

import com.wavesurvivor.WaveSurvivorMod;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * 2.2 — Pose et effacement des forteresses de la Conquête, étalés sur plusieurs ticks (pas de gel du serveur).
 * Pose : blocs de structure par couches de y croissant, puis les blocs accrochés (torches, bannières, coffres, lanceurs), puis
 * le raccord des barrières et barreaux à leurs voisins. Sans mise à jour des voisins (pas de lave qui coule, pas de sable qui tombe pendant la pose).
 * Effacement : la boîte de la forteresse est vidée tranche par tranche, et ses entités (sauf joueurs) retirées.
 */
public final class FortressBuilder {

    /** Blocs posés ou effacés par tick, toutes tâches confondues. */
    public static int blocksPerTick = 6000;

    /** 2.2 — Multiplicateur pendant l'écran de chargement de la Conquête (personne ne joue : on pose plus vite). */
    public static int boost = 1;

    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private interface Task {
        /** @return blocs traités (≤ budget) ; la tâche est finie quand {@link #done()}. */
        int step(int budget);
        boolean done();
        /** Travail restant (en blocs, approximatif) : barre de chargement. */
        long left();
    }

    /** Travail restant de toutes les tâches (barre de l'écran de chargement). */
    public static long remainingWork() {
        long n = 0;
        for (Task t : TASKS) n += Math.max(0, t.left());
        return n;
    }

    private static final Deque<Task> TASKS = new ArrayDeque<>();

    private FortressBuilder() {}

    public static boolean busy() { return !TASKS.isEmpty(); }

    public static void clear() { TASKS.clear(); }

    /** À appeler à chaque tick serveur. */
    public static void tick() {
        int budget = blocksPerTick * Math.max(1, boost);
        while (budget > 0 && !TASKS.isEmpty()) {
            Task t = TASKS.peekFirst();
            budget -= Math.max(1, t.step(budget));
            if (t.done()) TASKS.pollFirst();
        }
    }

    // ─── Pose ───

    /** Pose la forteresse {@code gen} avec son coin local (0, 0, 0) en {@code origin}. {@code onDone} est appelé à la fin (thread serveur). */
    public static void build(ServerLevel level, FortressGen gen, BlockPos origin, Runnable onDone) {
        List<long[]> blocks = new ArrayList<>();
        List<BlockState> states = new ArrayList<>();
        gen.forEach((x, y, z, s) -> { blocks.add(new long[]{BlockPos.asLong(origin.getX() + x, origin.getY() + y, origin.getZ() + z)}); states.add(s); });
        for (FortressGen.Attach a : gen.attach) {
            blocks.add(new long[]{BlockPos.asLong(origin.getX() + a.x(), origin.getY() + a.y(), origin.getZ() + a.z())});
            states.add(a.state());
        }
        List<BlockPos> connect = new ArrayList<>();
        for (int[] c : gen.connectables) connect.add(origin.offset(c[0], c[1], c[2]));
        TASKS.addLast(new Task() {
            int i = 0, j = 0;
            boolean finished;

            @Override
            public int step(int budget) {
                int n = 0;
                BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
                while (n < budget && i < blocks.size()) {
                    p.set(BlockPos.of(blocks.get(i)[0]));
                    level.setBlock(p, states.get(i), FLAGS);
                    i++;
                    n++;
                }
                while (n < budget && i >= blocks.size() && j < connect.size()) {   // barrières et barreaux raccordés à leurs voisins
                    BlockPos q = connect.get(j++);
                    BlockState st = level.getBlockState(q);
                    BlockState up = Block.updateFromNeighbourShapes(st, level, q);
                    if (up != st) level.setBlock(q, up, FLAGS);
                    n++;
                }
                if (i >= blocks.size() && j >= connect.size() && !finished) {
                    finished = true;
                    WaveSurvivorMod.LOGGER.info("[Conquête] Forteresse {} posée ({} blocs).", gen.n, blocks.size());
                    // 2.3 : sources de lumière revérifiées une fois tout posé (sinon des lanternes restaient sombres sous la montagne)
                    var light = level.getChunkSource().getLightEngine();
                    for (int k = 0; k < blocks.size(); k++)
                        if (states.get(k).getLightEmission() > 0) light.checkBlock(BlockPos.of(blocks.get(k)[0]));
                    if (onDone != null) onDone.run();
                }
                return n;
            }

            @Override
            public boolean done() { return finished; }

            @Override
            public long left() { return (blocks.size() - i) + (connect.size() - j); }
        });
    }

    /** 2.2 — Pose une liste de blocs (îles d'événement), étalée sur plusieurs ticks, puis raccorde {@code connect} ; {@code onDone} à la fin. */
    public static void place(ServerLevel level, List<BlockPos> blocks, List<BlockState> states, List<BlockPos> connect, Runnable onDone) {
        TASKS.addLast(new Task() {
            int i = 0, j = 0;
            boolean finished;

            @Override
            public int step(int budget) {
                int n = 0;
                while (n < budget && i < blocks.size()) {
                    level.setBlock(blocks.get(i), states.get(i), FLAGS);
                    i++;
                    n++;
                }
                while (n < budget && i >= blocks.size() && j < connect.size()) {
                    BlockPos q = connect.get(j++);
                    BlockState st = level.getBlockState(q);
                    BlockState up = Block.updateFromNeighbourShapes(st, level, q);
                    if (up != st) level.setBlock(q, up, FLAGS);
                    n++;
                }
                if (i >= blocks.size() && j >= connect.size() && !finished) {
                    finished = true;
                    if (onDone != null) onDone.run();
                }
                return n;
            }

            @Override
            public boolean done() { return finished; }

            @Override
            public long left() { return (blocks.size() - i) + (connect.size() - j); }
        });
    }

    // ─── Effacement ───

    /** Vide la boîte [min, max] (blocs et entités sauf joueurs), sauf ce qui est dans {@code keep} (pont de la forteresse suivante). */
    public static void erase(ServerLevel level, BlockPos min, BlockPos max, AABB keep, Runnable onDone) {
        erase(level, min, max, keep, null, onDone);
    }

    /** Idem, sans toucher aux blocs que {@code keepFn} veut garder (la forteresse suivante, montagne comprise, là où les deux se touchent). */
    public static void erase(ServerLevel level, BlockPos min, BlockPos max, AABB keep, java.util.function.Predicate<BlockPos> keepFn, Runnable onDone) {
        TASKS.addLast(new Task() {
            int x = min.getX(), y = max.getY(), z = min.getZ();   // du haut vers le bas (rien ne tombe)
            boolean finished, entitiesDone;

            @Override
            public int step(int budget) {
                if (!entitiesDone) {
                    entitiesDone = true;
                    AABB box = new AABB(min.getX(), min.getY(), min.getZ(), max.getX() + 1, max.getY() + 1, max.getZ() + 1);
                    for (Entity e : level.getEntitiesOfClass(Entity.class, box, en -> !(en instanceof Player))) e.discard();
                }
                int n = 0, scanned = 0;
                BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
                BlockState air = Blocks.AIR.defaultBlockState();
                // Un bloc déjà vide ne coûte presque rien : 16 cases vides comptent pour 1 dans le budget
                while (n < budget && y >= min.getY()) {
                    p.set(x, y, z);
                    boolean kept = (keep != null && keep.contains(x + 0.5, y + 0.5, z + 0.5)) || (keepFn != null && keepFn.test(p));
                    if (!kept && !level.getBlockState(p).isAir()) {
                        if (level.getBlockEntity(p) instanceof com.wavesurvivor.warforge.WarForgeBlockEntity wf) wf.returnToOwner(level);   // objet oublié sur la forge : rendu
                        if (level.getBlockEntity(p) instanceof net.minecraft.world.Container c) c.clearContent();   // un coffre ne lâche rien
                        level.setBlock(p, air, FLAGS);
                        n++;
                    } else if (++scanned % 16 == 0) n++;
                    if (++z > max.getZ()) { z = min.getZ(); if (++x > max.getX()) { x = min.getX(); y--; } }
                }
                if (y < min.getY() && !finished) {
                    finished = true;
                    // Objets lâchés pendant l'effacement (torches, bannières…) : retirés aussi
                    AABB box = new AABB(min.getX(), min.getY(), min.getZ(), max.getX() + 1, max.getY() + 1, max.getZ() + 1);
                    for (Entity e : level.getEntitiesOfClass(Entity.class, box, en -> !(en instanceof Player))) e.discard();
                    if (onDone != null) onDone.run();
                }
                return n;
            }

            @Override
            public boolean done() { return finished; }

            @Override
            public long left() {   // cases restantes / 8 (la plupart sont vides et coûtent peu)
                if (finished) return 0;
                long area = (long) (max.getX() - min.getX() + 1) * (max.getZ() - min.getZ() + 1);
                return Math.max(0, (long) (y - min.getY()) * area / 8);
            }
        });
    }
}
