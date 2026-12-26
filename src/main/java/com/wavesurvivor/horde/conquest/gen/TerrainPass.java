package com.wavesurvivor.horde.conquest.gen;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.CarpetBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 2.3.1 — RELIEF NATUREL DES ÎLES. Dernière passe sur le terrain, une fois la forteresse et son jardin construits et avant les bosquets :
 * les zones plates deviennent un vrai sol (buttes douces, creux, bords qui s'affaissent, affleurements de roche, contour rongé ou qui
 * avance en corniche) et les allées droites serpentent.
 * <p>Chaque colonne est rangée dans une classe : {@link #LOCKED} (bâtiment, allée, arbre, eau, zone réservée : jamais touchée),
 * {@link #SLOPE} (montagne, butte du jardin : hauteur gardée, le terrain s'y raccorde), {@link #FREE} (sol naturel, remodelé),
 * {@link #VOID}. Le sol reste plat contre une case LOCKED et deux cases FREE voisines n'ont jamais plus d'un bloc d'écart
 * (sauf la roche) : tout se parcourt à pied. Fonctions de position seulement : aucun tirage de la forteresse ne change.
 */
final class TerrainPass {

    interface Mask { boolean test(int x, int z); }

    private static final byte VOID = 0, FREE = 1, SLOPE = 2, LOCKED = 3;
    private static final int G = FortressGen.G, NONE = Integer.MIN_VALUE;

    private final FortressGen g;
    private final int x0, z0, nx, nz;
    private final long seed;
    private final BlockState[] soil;
    /** Zones jamais touchées (forteresse, entrée, enclos du jardin, Repaire). */
    private final Mask reserved;
    private final Set<Block> natural = new HashSet<>();
    private final byte[] cls;
    /** Hauteur du bloc de surface (y), {@link #NONE} dans le vide. */
    private final int[] top;
    private final boolean[] rock;

    TerrainPass(FortressGen g, int x0, int z0, int x1, int z1, long seed, BlockState[] soil, Mask reserved) {
        this.g = g;
        this.x0 = x0;
        this.z0 = z0;
        this.nx = x1 - x0 + 1;
        this.nz = z1 - z0 + 1;
        this.seed = seed;
        this.soil = soil;
        this.reserved = reserved;
        cls = new byte[nx * nz];
        top = new int[nx * nz];
        rock = new boolean[nx * nz];
        for (BlockState s : soil) natural.add(s.getBlock());
        natural.addAll(Arrays.asList(IslandDecor.soilBlocks(g.theme.id)));
    }

    private int I(int x, int z) { return (x - x0) * nz + z - z0; }

    private boolean in(int x, int z) { return x >= x0 && z >= z0 && x < x0 + nx && z < z0 + nz; }

    /** Première case libre au-dessus du sol naturel, ou {@code Integer.MIN_VALUE} (vide, bâtiment, allée). */
    int ground(int x, int z) {
        if (!in(x, z)) return NONE;
        int i = I(x, z);
        return cls[i] == FREE || cls[i] == SLOPE ? top[i] + 1 : NONE;
    }

    interface Rim { void at(int x, int y, int z); }

    /** Visite les cases du vide contre l'île, avec la hauteur du bord voisin (lianes). */
    void rim(Rim r) {
        for (int i = 0; i < cls.length; i++) {
            if (cls[i] != VOID) continue;
            int x = i / nz + x0, z = i % nz + z0;
            for (int[] o : N4) if (ground(x + o[0], z + o[1]) != NONE) { r.at(x, Math.min(G - 1, top[I(x + o[0], z + o[1])]), z); break; }
        }
    }

    // ─── Bruit : deux octaves tournées et déformées, sans alignement sur la grille ───

    static double fbm(double x, double z, double scale, long s) {
        double wx = x + (IslandShaper.noise(x * scale * 1.3, z * scale * 1.3, s + 11) - 0.5) * 0.9 / scale;
        double wz = z + (IslandShaper.noise(x * scale * 1.3 + 31, z * scale * 1.3, s + 12) - 0.5) * 0.9 / scale;
        double u = (wx * 0.83 - wz * 0.56) * scale, v = (wx * 0.56 + wz * 0.83) * scale;
        double p = (wx * 0.31 + wz * 0.95) * scale * 2.3, q = (wx * 0.95 - wz * 0.31) * scale * 2.3;
        return IslandShaper.noise(u, v, s) * 0.7 + IslandShaper.noise(p, q, s + 1) * 0.3;
    }

    // ─── Déroulé ───

    /** {@code gates} : points de passage fixes (porte, entrée du jardin), où une allée reprend sa place exacte. */
    void run(Mask gates, Block... roads) {
        paths(gates, new HashSet<>(Arrays.asList(roads)));
        classify();
        contour();
        heights();
        apply();
    }

    // ─── 1. Allées ───

    /** Les allées droites serpentent (décalées par un bruit lent, nul près des portes), leurs bords s'effilochent. */
    private void paths(Mask gates, Set<Block> roads) {
        boolean[] road = new boolean[nx * nz], flat = new boolean[nx * nz], fixed = new boolean[nx * nz];
        for (int x = x0; x < x0 + nx; x++) for (int z = z0; z < z0 + nz; z++) {
            int i = I(x, z);
            BlockState s = g.getAny(x, G - 1, z), up = g.getAny(x, G, z);
            fixed[i] = gates.test(x, z);
            if (reserved.test(x, z) || s == null || !(up == null || plant(up))) continue;
            road[i] = roads.contains(s.getBlock());
            flat[i] = !road[i] && natural.contains(s.getBlock());
        }
        float[] far = distance(fixed);
        for (int x = x0; x < x0 + nx; x++) for (int z = z0; z < z0 + nz; z++) {
            int i = I(x, z);
            if (!road[i] && !flat[i]) continue;
            double fade = Math.max(0, Math.min(1, (far[i] - 2) / 6));
            int sx = x + (int) Math.round((IslandShaper.noise(x * 0.065, z * 0.065, seed + 401) - 0.5) * 5.5 * fade);
            int sz = z + (int) Math.round((IslandShaper.noise(x * 0.065 + 50, z * 0.065, seed + 402) - 0.5) * 5.5 * fade);
            boolean now = in(sx, sz) && road[I(sx, sz)];
            if (now && fade > 0) {   // bord effiloché : jamais le cœur de l'allée
                int n = 0;
                for (int[] o : N4) if (in(sx + o[0], sz + o[1]) && road[I(sx + o[0], sz + o[1])]) n++;
                if (n < 4 && IslandShaper.hash(x, z, seed + 403) < 0.14) now = false;
            }
            if (now == road[i]) continue;
            BlockState s = now ? nearRoad(sx, sz, roads) : IslandDecor.soil(g.theme.id, x, z, seed, soil[0]);
            if (s == null) continue;
            if (now && g.getAny(x, G, z) != null) g.put(x, G, z, null);
            swap.add(new int[]{x, z});
            swapTo.add(s);
        }
        for (int k = 0; k < swap.size(); k++) g.put(swap.get(k)[0], G - 1, swap.get(k)[1], swapTo.get(k));
    }

    private final java.util.List<int[]> swap = new java.util.ArrayList<>();
    private final java.util.List<BlockState> swapTo = new java.util.ArrayList<>();

    private BlockState nearRoad(int x, int z, Set<Block> roads) {
        BlockState s = g.getAny(x, G - 1, z);
        return s != null && roads.contains(s.getBlock()) ? s : null;
    }

    // ─── 2. Classes ───

    private static final int[][] N4 = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    /** Petite plante, posée sur le sol : elle suit la colonne quand le sol bouge. */
    private static boolean plant(BlockState s) {
        Block b = s.getBlock();
        return b instanceof BushBlock || b instanceof CarpetBlock || b instanceof SnowLayerBlock;
    }

    private void classify() {
        MountainShaper m = g.mountainShaper;
        for (int x = x0; x < x0 + nx; x++) for (int z = z0; z < z0 + nz; z++) {
            int i = I(x, z);
            top[i] = NONE;
            if (reserved.test(x, z)) {
                boolean any = false;
                for (int y = G + 2; y >= G - 3 && !any; y--) any = !g.emptyAny(x, y, z);
                cls[i] = any ? LOCKED : VOID;
                top[i] = any ? G - 1 : NONE;
                continue;
            }
            if (m != null && m.top(x, z) > 0) {
                int y = G - 1 + m.top(x, z);
                BlockState s = g.getAny(x, y, z);
                cls[i] = s != null && s.isSolid() ? SLOPE : LOCKED;
                top[i] = y;
                continue;
            }
            int y = G + 5;
            while (y >= G - 6 && passable(g.getAny(x, y, z))) y--;
            if (y < G - 6) { cls[i] = VOID; continue; }
            top[i] = y;
            BlockState s = g.getAny(x, y, z);
            boolean ok = natural.contains(s.getBlock()) && y <= G + 2;
            for (int k = 1; k <= 2 && ok; k++) { BlockState a = g.getAny(x, y + k, z); ok = a == null || plant(a); }
            cls[i] = ok ? y > G - 1 ? SLOPE : FREE : LOCKED;
        }
        // Une bosse isolée posée par le relief d'origine n'est pas une pente à garder : elle est remodelée comme le reste
        if (m != null) for (int x = x0; x < x0 + nx; x++) for (int z = z0; z < z0 + nz; z++)
            if (cls[I(x, z)] == SLOPE && m.top(x, z) <= 0 && m.depth(x, z) > 0 && m.bump(x, z)) cls[I(x, z)] = FREE;
    }

    private static boolean passable(BlockState s) { return s == null || plant(s) || s.getBlock() instanceof LeavesBlock || s.getBlock() instanceof VineBlock; }

    /** Distance (1 ou √2 par pas) à la case marquée la plus proche. */
    private float[] distance(boolean[] src) {
        float[] d = new float[nx * nz];
        for (int i = 0; i < d.length; i++) d[i] = src[i] ? 0 : 1e6f;
        final float w = 1.4142f;
        for (int x = 0; x < nx; x++) for (int z = 0; z < nz; z++) {
            int i = x * nz + z;
            if (x > 0) { d[i] = Math.min(d[i], d[i - nz] + 1); if (z > 0) d[i] = Math.min(d[i], d[i - nz - 1] + w); if (z < nz - 1) d[i] = Math.min(d[i], d[i - nz + 1] + w); }
            if (z > 0) d[i] = Math.min(d[i], d[i - 1] + 1);
        }
        for (int x = nx - 1; x >= 0; x--) for (int z = nz - 1; z >= 0; z--) {
            int i = x * nz + z;
            if (x < nx - 1) { d[i] = Math.min(d[i], d[i + nz] + 1); if (z > 0) d[i] = Math.min(d[i], d[i + nz - 1] + w); if (z < nz - 1) d[i] = Math.min(d[i], d[i + nz + 1] + w); }
            if (z < nz - 1) d[i] = Math.min(d[i], d[i + 1] + 1);
        }
        return d;
    }

    private float[] to(byte c) {
        boolean[] m = new boolean[cls.length];
        for (int i = 0; i < m.length; i++) m[i] = cls[i] == c;
        return distance(m);
    }

    // ─── 3. Contour ───

    /** Le bord est rongé par endroits (criques) et avance ailleurs (caps, corniches plus basses). Jamais près d'une case LOCKED. */
    private void contour() {
        float[] E = to(VOID), L = to(LOCKED);
        int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;   // l'île ne s'allonge pas vers les îles voisines (z)
        for (int i = 0; i < cls.length; i++) if (cls[i] != VOID) { lo = Math.min(lo, i % nz); hi = Math.max(hi, i % nz); }
        for (int i = 0; i < cls.length; i++) {
            if (cls[i] != FREE || E[i] > 5 || L[i] < 5) continue;
            int x = i / nz + x0, z = i % nz + z0;
            if (E[i] <= (fbm(x, z, 0.13, seed + 410) - 0.52) * 17 + (IslandShaper.hash(x, z, seed + 411) - 0.5) * 0.8) clear(i);
        }
        crumbs();
        // Caps : la terre avance de 1 à 4 cases, d'une marche ou deux plus bas
        boolean[] land = new boolean[cls.length];
        for (int i = 0; i < land.length; i++) land[i] = cls[i] == FREE || cls[i] == SLOPE && top[i] <= G + 1;
        float[] O = distance(land);
        for (int i = 0; i < cls.length; i++) {
            if (cls[i] != VOID || O[i] > 4.5 || L[i] < 4) continue;
            int x = i / nz + x0, z = i % nz + z0;
            if (x < x0 + 3 || x > x0 + nx - 4 || i % nz < lo || i % nz > hi || reserved.test(x, z)) continue;
            if (O[i] > (fbm(x, z, 0.14, seed + 412) - 0.4) * 11) continue;
            boolean free = true;
            for (int y = G + 4; y >= G - 14 && free; y--) free = g.emptyAny(x, y, z);
            if (!free) continue;
            cls[i] = FREE;
            top[i] = G - 1 - (int) Math.ceil(O[i] * 0.8);
            fresh.add(i);
        }
        crumbs();   // un cap ne tient parfois que par un coin : il flotterait
    }

    private final Set<Integer> fresh = new HashSet<>();

    private void clear(int i) {
        int x = i / nz + x0, z = i % nz + z0;
        for (int y = top[i] + 2; y >= G - 60; y--) if (!g.emptyAny(x, y, z)) g.put(x, y, z, null);
        if (g.mountainShaper != null) g.mountainShaper.erase(x, z);
        cls[i] = VOID;
        top[i] = NONE;
    }

    /**
     * Miettes détachées : retirées (un morceau d'île tient toujours au reste par un côté, pas seulement par un coin). Un morceau qui
     * porte une case LOCKED (bâtiment, arbre) est gardé.
     */
    private void crumbs() {
        boolean[] seen = new boolean[cls.length];
        List<List<Integer>> loose = new ArrayList<>();
        int main = 0;
        for (int s = 0; s < cls.length; s++) {
            if (seen[s] || cls[s] == VOID) continue;
            List<Integer> part = new ArrayList<>();
            boolean locked = false;
            seen[s] = true;
            part.add(s);
            for (int k = 0; k < part.size(); k++) {
                int i = part.get(k), x = i / nz + x0, z = i % nz + z0;
                locked |= cls[i] == LOCKED;
                for (int[] o : N4) {
                    if (!in(x + o[0], z + o[1])) continue;
                    int j = I(x + o[0], z + o[1]);
                    if (!seen[j] && cls[j] != VOID) { seen[j] = true; part.add(j); }
                }
            }
            main = Math.max(main, part.size());
            if (!locked) loose.add(part);
        }
        for (List<Integer> part : loose) if (part.size() < main) for (int i : part) clear(i);
    }

    // ─── 4. Hauteurs ───

    private int[] want;
    private float[] edge;

    private void heights() {
        float[] E = edge = to(VOID), L = to(LOCKED);
        want = top.clone();
        for (int i = 0; i < cls.length; i++) {
            if (cls[i] != FREE) continue;
            int x = i / nz + x0, z = i % nz + z0;
            double room = Math.max(0, (L[i] - 1.6) * 0.5), hill = fbm(x, z, 0.062, seed + 420), shore = fbm(x, z, 0.085, seed + 421);
            double up = Math.min(Math.min((hill - 0.4) * 12, 4.4), (E[i] - 1) * 0.55), down = Math.min(5, (1.5 + shore * 8 - E[i]) * 0.7);
            double h = down > 0 ? Math.min(0, up) - down : up < 0 ? Math.max(-1, up * 0.8) : up;
            if (fresh.contains(i)) h = Math.min(h, top[i] - (G - 1));
            // Affleurement de roche : une dent au bord ou sur une butte
            double crag = fbm(x, z, 0.19, seed + 422);
            if (crag > 0.7 && L[i] > 4 && !fresh.contains(i)) { rock[i] = true; h += Math.min(3, (crag - 0.66) * 22); }
            want[i] = G - 1 + (int) Math.round(Math.max(-Math.max(0, L[i] - 1) * 0.8, Math.min(room, h)));
        }
        // Jamais plus d'un bloc entre deux cases (la roche et les corniches neuves peuvent en faire deux) : on abaisse, puis on remonte
        for (int pass = 0; pass < 12; pass++) {
            boolean moved = false;
            for (int i = 0; i < cls.length; i++) {
                if (cls[i] != FREE) continue;
                int x = i / nz + x0, z = i % nz + z0, low = Integer.MAX_VALUE, high = NONE, tol = rock[i] ? 2 : 1;
                for (int[] o : N4) {
                    if (!in(x + o[0], z + o[1])) continue;
                    int j = I(x + o[0], z + o[1]);
                    if (cls[j] == VOID) continue;
                    int h = cls[j] == LOCKED ? G - 1 : want[j];
                    low = Math.min(low, h);
                    high = Math.max(high, cls[j] == SLOPE ? G - 1 : h - (rock[j] ? 1 : 0));   // le pied d'une pente est creux sous G − 2
                }
                if (low == Integer.MAX_VALUE) continue;
                int h = Math.min(want[i], low + tol);
                if (high != NONE) h = Math.max(h, high - tol - (fresh.contains(i) ? 1 : 0));
                if (h != want[i]) { want[i] = h; moved = true; }
            }
            if (!moved) break;
        }
    }

    // ─── 5. Pose ───

    private void apply() {
        String th = g.theme.id;
        for (int i = 0; i < cls.length; i++) {
            if (cls[i] != FREE) continue;
            int x = i / nz + x0, z = i % nz + z0, h = want[i], old = top[i];
            boolean neu = fresh.contains(i);
            BlockState was = neu ? null : g.getAny(x, old, z);
            BlockState[] cap = {g.getAny(x, old + 1, z), g.getAny(x, old + 2, z)};
            if (!neu) {
                int clear = Math.max(old, h) + 2;
                for (int k = 1; k <= 2; k++) if (cap[k - 1] != null) g.put(x, old + k, z, null);
                for (int y = old + 1; y <= clear; y++) if (y <= h + 2 && !g.emptyAny(x, y, z)) h = Math.min(h, old);   // un feuillage bas : le sol ne monte pas dedans
                for (int y = old; y > h; y--) g.put(x, y, z, null);
            }
            BlockState surf = rock[i] ? stone(x, h, z) : was != null && !natural.contains(was.getBlock()) ? was : IslandDecor.soil(th, x, z, seed, soil[0]);
            for (int y = Math.min(old, h - 3); y < h; y++) if (y >= h - 3) g.put(x, y, z, rock[i] ? stone(x, y, z) : y >= h - 2 ? soil[1] : g.emptyAny(x, y, z) ? soil[2] : g.getAny(x, y, z));
            for (int y = old + 1; y < h - 3; y++) g.put(x, y, z, soil[2]);
            g.put(x, h, z, surf);
            top[i] = h;
            if (rock[i] || cap[0] == null || !holds(surf, cap[0])) continue;
            for (int k = 0; k < 2 && cap[k] != null && g.emptyAny(x, h + 1 + k, z); k++) g.put(x, h + 1 + k, z, cap[k]);   // la plante suit le sol
        }
        // Pied de montagne mis à nu par l'érosion : la colonne devient pleine (la montagne est une coque)
        for (int i = 0; i < cls.length; i++) {
            if (cls[i] != SLOPE) continue;
            int x = i / nz + x0, z = i % nz + z0, bottom = G;
            boolean bare = false;
            for (int[] o : N4) if (in(x + o[0], z + o[1]) && cls[I(x + o[0], z + o[1])] == VOID) bare = true;
            if (!bare) continue;
            for (int y = G - 1; y >= G - 60; y--) if (!g.emptyAny(x, y, z)) bottom = y;
            for (int y = G - 2; y > bottom; y--) if (g.emptyAny(x, y, z)) g.put(x, y, z, soil[2]);
        }
        // Dessous du bord : une lèvre mince qui s'épaissit vers l'intérieur, avec des creux et de petites pointes (jamais une tranche droite)
        underside();
        // Deux colonnes voisines du bord se touchent toujours : la plus haute descend jusqu'au dessus de la plus basse
        for (int i = 0; i < cls.length; i++) {
            if (cls[i] != FREE && cls[i] != SLOPE || edge[i] > 4) continue;
            int x = i / nz + x0, z = i % nz + z0, low = top[i], bottom = top[i];
            for (int[] o : N4) if (in(x + o[0], z + o[1]) && cls[I(x + o[0], z + o[1])] == FREE) low = Math.min(low, top[I(x + o[0], z + o[1])]);
            while (!g.emptyAny(x, bottom - 1, z)) bottom--;
            for (int y = bottom - 1; y >= low; y--) g.put(x, y, z, soil[2]);
        }
        boolean[] land = new boolean[cls.length];
        for (int i = 0; i < land.length; i++) land[i] = cls[i] != VOID;
        float[] off = distance(land);
        for (int i = 0; i < cls.length; i++) if (off[i] <= 6 && edge[i] <= 12) scraps(i);
    }

    /** Cases déjà reconnues comme tenant à l'île (évite de les reparcourir). */
    private final LongOpenHashSet held = new LongOpenHashSet();

    /** Bouts de roche restés sous un creux de la colonne (ou débordant sous le vide) et qui ne tiennent plus à rien : retirés. */
    private void scraps(int i) {
        int x = i / nz + x0, z = i % nz + z0, y = cls[i] == VOID ? G - 1 : Math.min(top[i], G - 1);
        if (cls[i] != VOID) while (y > G - 60 && !g.emptyAny(x, y, z)) y--;
        for (; y > G - 60; y--) {
            if (g.emptyAny(x, y, z)) continue;
            LongOpenHashSet seen = new LongOpenHashSet();
            LongArrayList part = new LongArrayList();
            long s = BlockPos.asLong(x, y, z);
            seen.add(s);
            part.add(s);
            boolean loose = true;
            for (int k = 0; k < part.size() && loose; k++) {
                long p = part.getLong(k);
                loose = part.size() <= 80 && !held.contains(p) && carvable(g.getAny(BlockPos.getX(p), BlockPos.getY(p), BlockPos.getZ(p)));
                for (Direction d : DIRS) {
                    long q = BlockPos.offset(p, d);
                    if (!g.emptyAny(BlockPos.getX(q), BlockPos.getY(q), BlockPos.getZ(q)) && seen.add(q)) part.add(q);
                }
            }
            if (loose) for (long p : part) g.put(BlockPos.getX(p), BlockPos.getY(p), BlockPos.getZ(p), null);
            else held.addAll(part);
            while (y > G - 60 && !g.emptyAny(x, y, z)) y--;
        }
    }

    private static final Direction[] DIRS = Direction.values();

    /** Épaisseur voulue sous le bord, à la distance {@code e} du vide (1 = dernière case). */
    private double lip(int x, int z, double e) {
        double lobe = fbm(x, z, 0.11, seed + 430), tooth = IslandDecor.spike(x, z, seed + 432, 8, 8);
        return 1 + e * (0.4 + 1.5 * lobe) + e * e * 0.06 + tooth * Math.min(1, Math.max(0, e - 1) / 2) + (IslandShaper.hash(x, z, seed + 431) - 0.5) * 0.8;
    }

    /**
     * Taille le dessous du bord (y compris sous l'enclos du jardin). L'île est une coque creuse : chaque colonne est ensuite rebouchée
     * jusqu'au-dessus du dessous de ses voisines, sinon on verrait l'intérieur par la tranche.
     */
    private void underside() {
        int[] bot = new int[cls.length];
        for (int i = 0; i < cls.length; i++) {
            if (cls[i] == VOID || edge[i] > 15) continue;
            int x = i / nz + x0, z = i % nz + z0, h = roof(i), b = G - 60;
            while (b < h && g.emptyAny(x, b, z)) b++;
            if (edge[i] <= 10) {
                int low = h - Math.max(cls[i] == FREE ? 2 : 4, (int) Math.round(lip(x, z, edge[i]))) + 1;
                while (b < low && (g.emptyAny(x, b, z) || carvable(g.getAny(x, b, z)))) g.put(x, b++, z, null);
                if (cls[i] == FREE && edge[i] <= 7) b = Math.min(b, low);   // bord trop mince : il s'épaissit
            }
            bot[i] = b;
        }
        for (int i = 0; i < cls.length; i++) {
            if (cls[i] == VOID || edge[i] > 14) continue;
            int x = i / nz + x0, z = i % nz + z0, h = roof(i), up = bot[i] + 1;
            for (int[] o : N4) {
                if (!in(x + o[0], z + o[1])) continue;
                int j = I(x + o[0], z + o[1]);
                up = Math.max(up, cls[j] == VOID ? h : bot[j]);
            }
            for (int y = Math.min(up, h - 1); y >= bot[i]; y--) if (g.emptyAny(x, y, z)) g.put(x, y, z, h - y > 9 ? soil[3] : soil[2]);
            if (cls[i] != FREE || edge[i] > 3 || rock[i]) continue;
            // Couche de terre d'épaisseur variable : pas de bande brune régulière tout autour de l'île
            int dirt = (int) Math.round(fbm(x, z, 0.21, seed + 433) * 4 - 0.6);
            for (int y = h - 1; y >= h - 4; y--) {
                BlockState s = g.getAny(x, y, z);
                if (s != null && (s.equals(soil[1]) || s.equals(soil[2]))) g.put(x, y, z, h - y <= dirt ? soil[1] : soil[2]);
            }
        }
    }

    /** Dessus de la partie « île » d'une colonne (la montagne posée dessus ne compte pas). */
    private int roof(int i) { return cls[i] == FREE ? top[i] : Math.min(top[i], G - 1); }

    /** Roche et terre d'île, avec ce qui pend dessous : le reste (fondation, bassin) n'est jamais entamé. */
    private boolean carvable(BlockState s) {
        Block b = s.getBlock();
        return natural.contains(b) || b == Blocks.ANDESITE || b == Blocks.TUFF || b == Blocks.MOSS_BLOCK || b == Blocks.COBBLESTONE
                || b == Blocks.POINTED_DRIPSTONE || b == Blocks.ROOTED_DIRT || b == Blocks.HANGING_ROOTS;
    }

    /** Sol sur lequel une petite plante tient dans tous les thèmes (sinon elle est retirée avec l'ancien sol). */
    private static boolean holds(BlockState s, BlockState plant) {
        return s.is(Blocks.SAND) && plant.is(Blocks.DEAD_BUSH) || s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.MOSS_BLOCK) || s.is(Blocks.PODZOL) || s.is(Blocks.COARSE_DIRT) || s.is(Blocks.ROOTED_DIRT)
                || s.is(Blocks.CRIMSON_NYLIUM) || s.is(Blocks.SOUL_SOIL) || s.is(Blocks.SNOW_BLOCK);
    }

    /** Roche affleurante : deux pierres proches du thème, par taches. */
    private BlockState stone(int x, int y, int z) {
        Block[] b = switch (g.theme.id) {
            case "frost" -> new Block[]{Blocks.STONE, Blocks.PACKED_ICE};
            case "nether" -> new Block[]{Blocks.BLACKSTONE, Blocks.BASALT};
            case "desert" -> new Block[]{Blocks.SANDSTONE, Blocks.SMOOTH_SANDSTONE};
            case "rift" -> new Block[]{Blocks.END_STONE, Blocks.OBSIDIAN};
            default -> new Block[]{Blocks.STONE, Blocks.MOSSY_COBBLESTONE};
        };
        return b[IslandShaper.noise(x * 0.4 + y * 0.3, z * 0.4, seed + 440) > 0.62 ? 1 : 0].defaultBlockState();
    }
}
