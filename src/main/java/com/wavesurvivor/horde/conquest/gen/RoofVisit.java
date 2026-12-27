package com.wavesurvivor.horde.conquest.gen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.PriorityQueue;
import java.util.Random;
import java.util.Set;

/**
 * 2.4 — TOITS VISITABLES : les bâtiments posés autour de l'arène du sommet ({@link RoofPass}) s'ouvrent. Une porte du côté où l'on arrive, des
 * pièces séparées par des cloisons ou des poutres, un usage par pièce (dortoir, armurerie, réserve, étude, cuisine, oratoire), un grenier à
 * échelle quand le toit est assez haut. Le pavillon où le Boss rentre après ses provocations a sa porte de derrière, et les grandes tours des
 * forteresses de Boss leur escalier. Coffre dans le plus grand bâtiment, tonneaux dans d'autres. On y vient par un passage dans le mur de
 * l'arène, fermé par une grille jusqu'à la mort du Boss ({@code ConquestHouses}). Tirages dérivés : le plan ne change pas.
 */
final class RoofVisit {

    private static final int[][] N4 = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    private static final int WALK = 1, THIN = 2, ROCK = 3, COVER = 4, INF = Integer.MAX_VALUE;
    /** Coût d'une case : dalle, muret à percer, roche à creuser, creux sous la montagne. */
    private static final int[] COST = {0, 1, 50, 6, 2};

    private final FortressGen g;
    private final RoofPass rp;
    private final VisitPass v;
    private final Random r;
    private final boolean wrecked;
    /** Dernier bloc de la dalle du toit, et premier bloc d'air. */
    private final int yt, F;
    private int x0, z0, nx, nz;
    private int[] kind, dist, from;
    /** Tonneaux isolés encore à placer. */
    private int loose;

    RoofVisit(FortressGen g, long seed) {
        this.g = g;
        this.rp = g.roofPass;
        this.v = new VisitPass(g, seed ^ 0x2005L);
        this.r = new Random(seed ^ 0x700FL);
        this.wrecked = "ruins".equals(g.theme.id) || "rift".equals(g.theme.id);
        this.yt = FortressGen.G + g.floorsCount * FortressGen.FH - 1;
        this.F = yt + 1;
    }

    private static BlockState b(Block k) { return k.defaultBlockState(); }

    void run() {
        List<RoofPass.House> hs = new ArrayList<>();
        for (RoofPass.House h : rp.houses) if (h.top()) hs.add(h);
        if (hs.isEmpty() && rp.den == null) return;
        grid(hs);
        if (!gate(hs)) return;
        List<Open> opened = new ArrayList<>();
        hs.sort((a, c) -> area(c) - area(a));
        for (RoofPass.House h : hs) {
            Open o = open(h);
            if (o != null) opened.add(o);
        }
        // Le plus grand bâtiment garde le coffre, les suivants un tonneau et des habitants ; les autres, parfois un tonneau oublié
        int visits = g.boss ? 5 : 3;
        loose = g.boss ? 5 : 3;
        for (int i = 0; i < opened.size(); i++) furnish(opened.get(i), i < visits, i > 0);
        den();
        for (int[] t : rp.towers) tower(t);
        tunnel();
        v.tidy();
        v.flush();
    }

    private static int area(RoofPass.House h) { return (h.x1() - h.x0() + 1) * (h.z1() - h.z0() + 1); }

    // ─── 1. Où l'on marche sur la dalle ───

    private int I(int x, int z) { return x < x0 || z < z0 || x >= x0 + nx || z >= z0 + nz ? -1 : (x - x0) * nz + z - z0; }

    private void grid(List<RoofPass.House> hs) {
        int[] a = g.floorFootprint(0);
        x0 = a[0] - 2; z0 = a[2] - 2;
        nx = a[1] - a[0] + 5; nz = a[3] - a[2] + 5;
        kind = new int[nx * nz];
        for (int x = x0; x < x0 + nx; x++) for (int z = z0; z < z0 + nz; z++) {
            if (!v.solid(x, yt, z)) continue;
            double d = Math.hypot(x - g.summitX, z - g.summitZ);
            // La montagne passe entre l'arène et les toits des hautes forteresses : on la traverse par un tunnel
            if (d > g.summitR + 2 && under(x, z)) { kind[I(x, z)] = v.clear(x, F, z) && v.clear(x, F + 1, z) ? COVER : ROCK; continue; }
            if (v.clear(x, F, z) && v.clear(x, F + 1, z)) { kind[I(x, z)] = WALK; continue; }
            // Parapet ou muret : on peut y ouvrir un passage. Ni l'arène, ni un bâtiment
            if (d <= g.summitR + 2.5) continue;
            boolean low = true;
            for (int y = F + 4; y <= F + 7 && low; y++) low = v.clear(x, y, z);
            if (low) kind[I(x, z)] = THIN;
        }
        for (RoofPass.House h : hs) block(h.x0(), h.z0(), h.x1(), h.z1());
        if (rp.den != null) block(rp.den[0] - 6, rp.den[2], rp.den[0] + 6, z0 + nz - 1);
        for (int[] t : rp.towers) block(t[0] - t[2] / 10 - 1, t[1] - t[2] / 10 - 1, t[0] + t[2] / 10 + 1, t[1] + t[2] / 10 + 1);
        if (g.keepAt != null) block(g.keepAt[0] - 7, g.keepAt[1] - 7, g.keepAt[0] + 7, g.keepAt[1] + 7);
    }

    /** De la roche au-dessus de la case (ou sur la case) : elle est dans la montagne. */
    private boolean under(int x, int z) {
        for (int y = F; y < F + 34; y++) if (!v.clear(x, y, z)) return g.natural(g.getAny(x, y, z));
        return false;
    }

    private void block(int ax, int az, int bx, int bz) {
        for (int x = ax; x <= bx; x++) for (int z = az; z <= bz; z++) if (I(x, z) >= 0 && kind[I(x, z)] != WALK) kind[I(x, z)] = 0;
    }

    /** Distance à pied depuis {@code starts} ; percer un muret coûte cher, on le contourne si possible. */
    private int[] paths(List<int[]> starts, int[] parent) {
        int[] d = new int[nx * nz];
        Arrays.fill(d, INF);
        Arrays.fill(parent, -1);
        PriorityQueue<long[]> q = new PriorityQueue<>((a, c) -> Long.compare(a[0], c[0]));
        for (int[] s : starts) {
            int i = I(s[0], s[1]);
            if (i < 0 || kind[i] == 0) continue;
            d[i] = COST[kind[i]];
            q.add(new long[]{d[i], i});
        }
        while (!q.isEmpty()) {
            long[] c = q.poll();
            int i = (int) c[1], x = x0 + i / nz, z = z0 + i % nz;
            if (c[0] > d[i]) continue;
            for (int[] o : N4) {
                int j = I(x + o[0], z + o[1]);
                if (j < 0 || kind[j] == 0) continue;
                int w = d[i] + COST[kind[j]];
                if (w >= d[j]) continue;
                d[j] = w;
                parent[j] = i;
                q.add(new long[]{w, j});
            }
        }
        return d;
    }

    /** Ouvre les murets sur le chemin qui mène à (x, z), sur trois blocs de large. */
    private void carve(int x, int z) {
        for (int i = I(x, z), next = -1; i >= 0; next = i, i = from[i]) {
            if (kind[i] == ROCK || kind[i] == COVER) mine.add(FortressGen.xz(x0 + i / nz, z0 + i % nz));
            if (kind[i] != THIN) continue;
            int cx = x0 + i / nz, cz = z0 + i % nz, o = next >= 0 ? next : from[i];
            boolean alongX = o >= 0 && o / nz != i / nz;
            for (int w = -1; w <= 1; w++) {
                int X = cx + (alongX ? 0 : w), Z = cz + (alongX ? w : 0), k = I(X, Z);
                if (k < 0 || kind[k] != THIN) continue;
                for (int y = F; y <= F + 2; y++) v.air(X, y, Z);
                if (g.emptyAny(X, F + 4, Z)) v.air(X, F + 3, Z);
                g.put(X, yt, Z, g.r("floor2"));
                kind[k] = WALK;
            }
        }
    }

    /** Cases d'axe du tunnel, dans l'ordre où les chemins les ont demandées. */
    private final Set<Long> mine = new java.util.LinkedHashSet<>();

    /** Case de l'échelle du repaire : le tunnel n'y pose pas de plafond. */
    private long shaft = Long.MIN_VALUE;

    /** Tunnel de trois blocs de large et de haut : la roche est creusée, les creux de la montagne sont murés, une lanterne tous les cinq blocs. */
    private void tunnel() {
        Set<Long> hall = new HashSet<>(), skin = new HashSet<>();
        for (long k : mine) for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            int x = xOf(k) + dx, z = zOf(k) + dz, i = I(x, z);
            if (i < 0 || kind[i] != ROCK && kind[i] != COVER) continue;
            (Math.max(Math.abs(dx), Math.abs(dz)) == 2 ? skin : hall).add(FortressGen.xz(x, z));
        }
        skin.removeAll(hall);
        Set<Long> roofed = new HashSet<>();   // vu avant de creuser
        for (Set<Long> l : List.of(hall, skin)) for (long k : l) if (under(xOf(k), zOf(k))) roofed.add(k);
        for (long k : hall) {
            int x = xOf(k), z = zOf(k);
            for (int y = F; y <= F + 2; y++) v.air(x, y, z);
            g.put(x, yt, z, g.r("floor2"));
            if (v.clear(x, F + 3, z) && roofed.contains(k) && k != shaft) g.put(x, F + 3, z, g.r("wall"));
        }
        for (long k : skin) for (int y = F; y <= F + 3; y++) if (v.clear(xOf(k), y, zOf(k)) && roofed.contains(k)) g.put(xOf(k), y, zOf(k), g.r("wall"));
        List<Long> lit = new ArrayList<>();
        for (long k : mine) {
            boolean far = v.solid(xOf(k), F + 3, zOf(k));
            for (long o : lit) far &= Math.abs(xOf(k) - xOf(o)) + Math.abs(zOf(k) - zOf(o)) >= 5;
            if (!far) continue;
            lit.add(k);
            v.hang(xOf(k), F + 2, zOf(k), v.lantern(true));
        }
    }

    // ─── 2. Passage dans le mur de l'arène ───

    private boolean gate(List<RoofPass.House> hs) {
        int s0 = (int) Math.round(Math.sqrt((g.summitR + 1.2) * (g.summitR + 1.2) - 9)), best = INF;
        int[] pick = null;
        for (int[] d : N4) for (int off : new int[]{3, -3}) {
            boolean ok = true;
            for (int[] k : g.keepGate) ok &= Math.abs(k[0] - X(d, s0, off)) + Math.abs(k[2] - Z(d, s0, off)) > 5;
            List<int[]> st = new ArrayList<>();
            for (int w = off - 1; w <= off + 1; w++) for (int s = s0; s < s0 + 5; s++) if (Math.hypot(s, w) > g.summitR + 2) { st.add(new int[]{X(d, s, w), Z(d, s, w)}); break; }
            for (int[] c : st) ok &= I(c[0], c[1]) >= 0 && kind[I(c[0], c[1])] != 0 && kind[I(c[0], c[1])] != THIN;
            if (!ok) continue;
            int[] par = new int[nx * nz], ds = paths(st, par);
            int cost = 0;
            boolean any = false;
            for (RoofPass.House h : hs) { int k = near(ds, h); any |= k != INF; cost += Math.min(900, k); }
            if (rp.den != null) { int k = at(ds, rp.den[0], rp.den[2] - 1); any |= k != INF; cost += Math.min(900, k); }
            if (any && cost < best) { best = cost; pick = new int[]{d[0], d[1], off}; dist = ds; from = par; }
        }
        if (pick == null) return false;
        double R = g.summitR;
        int[] d = {pick[0], pick[1]};
        for (int w = pick[2] - 1; w <= pick[2] + 1; w++) {
            for (int s = (int) R - 3; s < s0 + 5; s++) {
                double h = Math.hypot(s, w);
                int x = X(d, s, w), z = Z(d, s, w);
                if (h <= R + 0.5) continue;   // le sol de l'arène reste tel quel
                if (h > R + 2) { if (kind[I(x, z)] == WALK) for (int y = F; y <= F + 3; y++) v.air(x, y, z); break; }
                for (int y = F + 1; y <= F + 3; y++) v.air(x, y, z);
                g.put(x, F + 4, z, g.fr("f_light"));   // linteau
            }
            for (int y = F + 1; y <= F + 3; y++) {
                int[] c = {X(d, s0, w), y, Z(d, s0, w)};
                g.put(c[0], y, c[2], b(Blocks.IRON_BARS));
                g.connectables.add(c);
                g.roofGate.add(c);
            }
        }
        for (int w : new int[]{pick[2] - 2, pick[2] + 2}) for (int y = F + 1; y <= F + 4; y++)
            if (!v.solid(X(d, s0, w), y, Z(d, s0, w))) g.put(X(d, s0, w), y, Z(d, s0, w), g.fr("f_light"));
        return true;
    }

    private int X(int[] d, int s, int w) { return g.summitX + d[0] * s - d[1] * w; }

    private int Z(int[] d, int s, int w) { return g.summitZ + d[1] * s + d[0] * w; }

    private int at(int[] ds, int x, int z) { int i = I(x, z); return i < 0 ? INF : ds[i]; }

    private int near(int[] ds, RoofPass.House h) {
        int m = INF;
        for (int x = h.x0() - 1; x <= h.x1() + 1; x++) for (int z : new int[]{h.z0() - 1, h.z1() + 1}) m = Math.min(m, at(ds, x, z));
        for (int z = h.z0(); z <= h.z1(); z++) for (int x : new int[]{h.x0() - 1, h.x1() + 1}) m = Math.min(m, at(ds, x, z));
        return m;
    }

    // ─── 3. Une porte ───

    /** Un bâtiment ouvert : ses cases, le seuil dehors, la première case dedans. {@code a} suit la longueur, {@code c} s'écarte de l'axe. */
    private final class Open {
        final RoofPass.House h;
        final Set<Long> in;
        final int[] out, first;
        final int axis, a0, a1;

        Open(RoofPass.House h, Set<Long> in, int[] out, int[] first) {
            this.h = h; this.in = in; this.out = out; this.first = first;
            axis = h.along() ? (h.z0() + h.z1()) / 2 : (h.x0() + h.x1()) / 2;
            int lo = h.along() ? h.x0() + 1 : h.z0() + 1, hi = h.along() ? h.x1() - 1 : h.z1() - 1;
            while (lo < hi && !in(lo, 0)) lo++;
            while (hi > lo && !in(hi, 0)) hi--;
            a0 = lo; a1 = hi;
        }

        int x(int a, int c) { return h.along() ? a : axis + c; }

        int z(int a, int c) { return h.along() ? axis + c : a; }

        int a(int x, int z) { return h.along() ? x : z; }

        int c(int x, int z) { return h.along() ? z - axis : x - axis; }

        boolean in(int a, int c) { return in.contains(FortressGen.xz(x(a, c), z(a, c))); }

        /** Demi-largeur libre à cette abscisse (−1 : l'axe est bouché). */
        int half(int a) {
            int k = -1;
            while (k < 12 && in(a, k + 1) && in(a, -k - 1)) k++;
            return k;
        }

        /** Premier bloc au-dessus de la case ({@code F + 24} : à ciel ouvert). */
        int ceil(int a, int c) {
            int y = F;
            while (y < F + 24 && v.clear(x(a, c), y, z(a, c))) y++;
            return y;
        }
    }

    private Open open(RoofPass.House h) {
        int cx = (h.x0() + h.x1()) / 2, cz = (h.z0() + h.z1()) / 2;
        Set<Long> in = new HashSet<>();
        java.util.ArrayDeque<int[]> q = new java.util.ArrayDeque<>();
        for (int k = 0; k <= 3 && q.isEmpty(); k++) for (int s : new int[]{1, -1}) {   // le milieu, ou juste à côté s'il est encombré
            int x = cx + (h.along() ? k * s : 0), z = cz + (h.along() ? 0 : k * s);
            if (q.isEmpty() && inner(h, x, z)) { q.add(new int[]{x, z}); in.add(FortressGen.xz(x, z)); }
        }
        while (!q.isEmpty()) {
            int[] c = q.poll();
            for (int[] o : N4) {
                int x = c[0] + o[0], z = c[1] + o[1];
                if (inner(h, x, z) && in.add(FortressGen.xz(x, z))) q.add(new int[]{x, z});
            }
        }
        if (in.size() < 9) return null;
        int best = INF;
        int[] door = null;
        for (int x = h.x0(); x <= h.x1(); x++) for (int z = h.z0(); z <= h.z1(); z++) {
            if (!v.solid(x, F, z) || !v.solid(x, F + 1, z)) continue;
            for (int[] o : N4) {
                int d = at(dist, x + o[0], z + o[1]);
                if (d == INF || !in.contains(FortressGen.xz(x - o[0], z - o[1])) || !v.solid(x + o[1], F, z + o[0]) || !v.solid(x - o[1], F, z - o[0])) continue;
                int cost = d + 2 * (o[0] != 0 ? Math.abs(z - cz) : Math.abs(x - cx)) + r.nextInt(3);
                if (cost < best) { best = cost; door = new int[]{x, z, o[0], o[1]}; }
            }
        }
        if (door == null) return null;
        int x = door[0], z = door[1], dx = door[2], dz = door[3];
        carve(x + dx, z + dz);
        for (int y = F; y <= F + 1; y++) { v.air(x, y, z); v.air(x + dx, y, z + dz); v.air(x - dx, y, z - dz); }
        BlockState post = v.post(Direction.Axis.Y);
        for (int e : new int[]{-1, 1}) {
            int px = x + dz * e, pz = z + dx * e;
            for (int y = F; y <= F + 1; y++) g.put(px, y, pz, post);
            if (v.solid(px, F + 2, pz) && v.clear(px + dx, F + 2, pz + dz) && !g.emptyAny(px, F + 2, pz)) {
                v.air(px + dx, F + 2, pz + dz);
                v.hang(px + dx, F + 2, pz + dz, g.theme.wallTorch().setValue(WallTorchBlock.FACING, Direction.fromDelta(dx, 0, dz)));
            }
        }
        if (!g.emptyAny(x, F + 2, z)) g.put(x, F + 2, z, g.fr("f_trim"));
        return new Open(h, in, new int[]{x + dx, z + dz}, new int[]{x - dx, z - dz});
    }

    private boolean inner(RoofPass.House h, int x, int z) {
        return x > h.x0() && x < h.x1() && z > h.z0() && z < h.z1() && v.clear(x, F, z) && v.clear(x, F + 1, z) && v.solid(x, yt, z);
    }

    // ─── 4. Pièces ───

    private static final int DORM = 0, ARMS = 1, STORE = 2, STUDY = 3, KITCHEN = 4, SHRINE = 5;

    private void furnish(Open o, boolean visit, boolean barrel) {
        int da = o.a(o.first[0], o.first[1]), dc = o.c(o.first[0], o.first[1]), len = o.a1 - o.a0 + 1;
        // Allée : l'axe du bâtiment, et de la porte jusqu'à lui
        Set<Long> keep = new HashSet<>();
        for (int a = o.a0; a <= o.a1; a++) for (int c = o.half(a) >= 4 ? -1 : 0; c <= (o.half(a) >= 4 ? 1 : 0); c++) keep.add(FortressGen.xz(o.x(a, c), o.z(a, c)));
        for (int c = Math.min(dc, 0); c <= Math.max(dc, 0); c++) for (int k = -1; k <= 1; k++) keep.add(FortressGen.xz(o.x(da + k, c), o.z(da + k, c)));
        for (long k : keep) if (o.in.contains(k)) for (int y = F; y <= F + 1; y++) v.air(xOf(k), y, zOf(k));

        int n = Math.max(1, Math.round(len / 6.5f));
        int[] cut = new int[n + 1];
        for (int i = 0; i <= n; i++) {
            cut[i] = i == 0 ? o.a0 - 1 : i == n ? o.a1 + 1 : o.a0 + i * len / n;
            if (i > 0 && i < n && Math.abs(cut[i] - da) <= 1) cut[i] = cut[i] >= da ? da + 2 : da - 2;
        }
        for (long k : o.in) for (int y = F; y <= F + 1; y++) if (!g.emptyAny(xOf(k), y, zOf(k))) v.air(xOf(k), y, zOf(k));   // neige et mousse du pavage
        Set<Long> cells = new HashSet<>();
        for (long k : o.in) {
            int x = xOf(k), z = zOf(k), a = o.a(x, z), c = o.c(x, z), top = Math.min(F + 12, o.ceil(a, c));
            for (int y = F; y < top; y++) cells.add(BlockPos.asLong(x, y, z));
        }
        for (int i = 1; i < n; i++) divide(o, cut[i]);
        // Grenier dans la travée la plus loin de la porte, sinon le coffre attend au bout de l'allée
        boolean far1 = o.a1 - da >= da - o.a0;
        int[] chest = loft(o, far1 ? cut[n - 1] + 1 : o.a0, far1 ? o.a1 : cut[1] - 1, far1);
        boolean up = chest != null;
        int end = far1 ? o.a1 : o.a0;
        if (chest == null) chest = new int[]{o.x(end, 0), F, o.z(end, 0)};
        List<Integer> uses = new ArrayList<>(List.of(DORM, ARMS, STORE, STUDY, KITCHEN, SHRINE));
        Collections.shuffle(uses, r);
        List<int[]> spots = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            int s = cut[i] + 1, e = cut[i + 1] - 1, m = (s + e) / 2;
            boolean here = i == (far1 ? n - 1 : 0);
            room(o, s, e, uses.get(i % uses.size()), keep);
            if (!(here && up)) light(o, m);
            if (o.in(m, 0) && !(here && (m == end || up && n > 1))) spots.add(new int[]{o.x(m, 0), F, o.z(m, 0)});
        }
        if (visit && spots.size() > 0) {
            Direction face = o.h.along() ? far1 ? Direction.WEST : Direction.EAST : far1 ? Direction.NORTH : Direction.SOUTH;
            g.put(chest[0], chest[1], chest[2], v.box(barrel, face));
            g.visits.add(new FortressGen.Visit("roof", new int[]{o.out[0], F, o.out[1]}, chest, barrel, spots, cells));
        } else if (loose > 0 && r.nextInt(5) < 3) {
            loose--;
            g.put(chest[0], chest[1], chest[2], v.box(true, Direction.UP));
            g.looseBarrels.add(chest);
        }
    }

    private static int xOf(long xz) { return (int) (xz >> 32); }

    private static int zOf(long xz) { return (int) xz; }

    /** Entre deux pièces : une cloison percée au milieu, ou deux poteaux et une poutre. */
    private void divide(Open o, int a) {
        int hw = o.half(a);
        if (hw < 1) return;
        int low = INF;
        for (int c = -hw; c <= hw; c++) low = Math.min(low, o.ceil(a, c));
        Direction.Axis across = o.h.along() ? Direction.Axis.Z : Direction.Axis.X;
        boolean wall = hw >= 2 && r.nextInt(5) < 3;
        int gap = hw >= 4 ? 1 : 0;
        if (wall) for (int c = -hw; c <= hw; c++) {
            int top = o.ceil(a, c), x = o.x(a, c), z = o.z(a, c);
            if (top >= F + 20) top = F + 1 + r.nextInt(3);                       // toit crevé : la cloison est tombée avec lui
            else if (wrecked && r.nextInt(3) == 0) top = Math.min(top, F + 2 + r.nextInt(2));
            for (int y = F; y < top; y++) {
                if (Math.abs(c) <= gap && y < F + 3) continue;
                g.put(x, y, z, Math.abs(c) == gap + 1 || Math.abs(c) == hw ? v.post(Direction.Axis.Y) : y == F ? v.p.base() : y == F + 3 ? v.post(across) : v.p.wall());
            }
        }
        else if (low < F + 20 && low - 1 >= F + 2) {
            int y = Math.min(low - 1, F + 4);
            for (int c = -hw; c <= hw; c++) g.put(o.x(a, c), y, o.z(a, c), v.post(across));
            if (hw >= 2) for (int c : new int[]{-hw, hw}) for (int k = F; k < y; k++) g.put(o.x(a, c), k, o.z(a, c), v.post(Direction.Axis.Y));
        }
    }

    /** Lanterne au milieu de la pièce, au bout d'une chaîne sous le faîte ; à ciel ouvert, rien ne la tiendrait. */
    private void light(Open o, int a) {
        if (!o.in(a, 0)) return;
        int top = o.ceil(a, 0), x = o.x(a, 0), z = o.z(a, 0);
        if (top >= F + 20 || top < F + 3) return;
        int y = Math.min(top - 1, F + 3);
        for (int k = top - 1; k > y; k--) v.hang(x, k, z, b(Blocks.CHAIN));
        v.hang(x, y, z, v.lantern(true));
    }

    /** Grenier : plancher à trois blocs, échelle contre le pignon. Rend la place du coffre, ou null si le toit est trop bas ou crevé. */
    private int[] loft(Open o, int s, int e, boolean far1) {
        if (e - s < 3 || e - s > 9) return null;
        int end = far1 ? e : s, in = far1 ? -1 : 1, Y = F + 3, hw = 9;
        for (int a = s; a <= e; a++) hw = Math.min(hw, o.half(a));
        if (hw < 2) return null;
        for (int a = s; a <= e; a++) for (int c = -1; c <= 1; c++) { int y = o.ceil(a, c); if (y < F + 7 || y >= F + 20) return null; }
        int lx = o.x(end, 0), lz = o.z(end, 0), bx = o.x(end - in, 0), bz = o.z(end - in, 0);
        for (int y = F; y <= Y + 1; y++) if (g.emptyAny(bx, y, bz)) return null;
        Direction.Axis across = o.h.along() ? Direction.Axis.Z : Direction.Axis.X;
        int edge = far1 ? s : e;
        for (int a = s; a <= e; a++) for (int c = -hw; c <= hw; c++) {
            int x = o.x(a, c), z = o.z(a, c);
            if (a == end && c == 0 || !v.clear(x, Y, z)) continue;
            g.put(x, Y, z, a == edge ? v.post(across) : v.p.floor());
            if (a == edge && v.clear(x, Y + 1, z)) {   // garde-corps
                g.put(x, Y + 1, z, g.r("fence"));
                g.connectables.add(new int[]{x, Y + 1, z});
            }
        }
        for (int y = F; y <= Y + 1; y++) {
            v.air(lx, y, lz);
            if (!v.solid(bx, y, bz)) g.put(bx, y, bz, v.p.base());
            v.hang(lx, y, lz, b(Blocks.LADDER).setValue(LadderBlock.FACING, Direction.fromDelta(o.h.along() ? in : 0, 0, o.h.along() ? 0 : in)));
        }
        int m = (s + e) / 2;
        v.hang(o.x(m, 0), Y - 1, o.z(m, 0), v.lantern(true));
        int top = Y + 1;   // du plancher au faîte
        while (top < F + 24 && v.clear(o.x(m, 0), top, o.z(m, 0))) top++;
        if (top >= Y + 4) v.hang(o.x(m, 0), top - 1, o.z(m, 0), v.lantern(true));
        for (int c : new int[]{-2, 2}) if (Math.abs(c) <= hw) for (int a = s + 1; a < e; a++) {   // vieilleries sous la pente
            int x = o.x(a, c), z = o.z(a, c);
            if (!v.clear(x, Y + 1, z) || !v.solid(x, Y, z) || r.nextInt(5) < 2) continue;
            switch (r.nextInt(4)) {
                case 0 -> v.hang(x, Y + 1, z, b(Blocks.COBWEB));
                case 1 -> { g.put(x, Y + 1, z, v.p.cloth()); if (v.clear(x, Y + 2, z)) v.hang(x, Y + 2, z, v.carpet()); }
                case 2 -> g.put(x, Y + 1, z, b(Blocks.DECORATED_POT));
                default -> g.put(x, Y + 1, z, v.p.accent());
            }
        }
        return new int[]{o.x(edge + (far1 ? 1 : -1), 0), Y + 1, o.z(edge + (far1 ? 1 : -1), 0)};
    }

    /** Une pièce : sol, meubles le long des deux murs, tapis dans l'allée. */
    private void room(Open o, int s, int e, int use, Set<Long> keep) {
        boolean planks = use == DORM || use == STUDY || use == KITCHEN;
        for (int a = s; a <= e; a++) {
            int hw = o.half(a);
            for (int c = -hw; c <= hw; c++) {
                int x = o.x(a, c), z = o.z(a, c);
                if (wrecked && r.nextInt(6) == 0) continue;
                g.put(x, yt, z, planks ? v.p.floor() : g.r("floor2"));
            }
        }
        if (use == DORM || use == STUDY || use == SHRINE) for (int a = s + 1; a < e; a++) if (o.in(a, 0) && a != o.a0 && a != o.a1 && r.nextInt(wrecked ? 2 : 8) != 0) v.hang(o.x(a, 0), F, o.z(a, 0), v.carpet());
        for (int side : new int[]{-1, 1}) {
            int i = r.nextInt(3);
            for (int a = s; a <= e; a++, i++) {
                int hw = o.half(a), c = side * hw, x = o.x(a, c), z = o.z(a, c);
                if (hw < 1 || keep.contains(FortressGen.xz(x, z)) || !v.clear(x, F, z) || !v.clear(x, F + 1, z)) continue;
                if (r.nextInt(5) == 0) continue;
                if (wrecked && r.nextInt(3) == 0) { rubble(x, z); continue; }
                BlockState wall = g.getAny(o.x(a, c + side), F + 1, o.z(a, c + side));
                boolean low = wall == null || wall.is(Blocks.TINTED_GLASS) || wall.is(Blocks.PURPLE_STAINED_GLASS) || wall.is(Blocks.CYAN_STAINED_GLASS) || wall == g.r("rune") || o.ceil(a, c) < F + 3;
                Direction in = o.h.along() ? side > 0 ? Direction.NORTH : Direction.SOUTH : side > 0 ? Direction.WEST : Direction.EAST;
                piece(x, z, in, use, i, low);
            }
        }
        // Grande pièce : une table et ses bancs entre l'allée et le mur
        int m = (s + e) / 2;
        if (e - s >= 4 && o.half(m) >= 5) for (int c : new int[]{-3, 3}) {
            boolean ok = true;
            for (int k = -1; k <= 1; k++) ok &= !keep.contains(FortressGen.xz(o.x(m + k, c), o.z(m + k, c))) && v.clear(o.x(m + k, c), F, o.z(m + k, c));
            if (!ok) continue;
            g.put(o.x(m, c), F, o.z(m, c), g.r("wood"));
            v.hang(o.x(m, c), F + 1, o.z(m, c), candle(3));
            for (int k : new int[]{-1, 1}) g.put(o.x(m + k, c), F, o.z(m + k, c), v.p.tile().hasProperty(StairBlock.FACING)
                    ? v.p.tile().setValue(StairBlock.FACING, Direction.fromDelta(o.h.along() ? k : 0, 0, o.h.along() ? 0 : k)) : v.p.full());
        }
    }

    private BlockState candle(int n) { return b(Blocks.CANDLE).setValue(CandleBlock.CANDLES, n).setValue(CandleBlock.LIT, true); }

    private void rubble(int x, int z) {
        switch (r.nextInt(4)) {
            case 0 -> g.put(x, F, z, v.p.base());
            case 1 -> g.put(x, F, z, g.slab(v.p.base(), false));
            case 2 -> v.hang(x, F, z, b(Blocks.COBWEB));
            default -> g.put(x, F, z, v.p.accent());
        }
    }

    private void piece(int x, int z, Direction in, int use, int i, boolean low) {
        BlockState wood = g.r("wood");
        switch (use * 10 + i % 5) {
            case DORM * 10, DORM * 10 + 3 -> g.put(x, F, z, b(Blocks.WHITE_WOOL));                                  // oreiller
            case DORM * 10 + 1, DORM * 10 + 4 -> { g.put(x, F, z, v.p.cloth()); v.hang(x, F + 1, z, v.carpet()); }   // couchette
            case ARMS * 10 -> v.hang(x, F, z, b(Blocks.GRINDSTONE).setValue(GrindstoneBlock.FACE, net.minecraft.world.level.block.state.properties.AttachFace.FLOOR).setValue(GrindstoneBlock.FACING, in));
            case ARMS * 10 + 1 -> g.put(x, F, z, b(Blocks.SMITHING_TABLE));
            case ARMS * 10 + 2 -> { g.put(x, F, z, b(Blocks.TARGET)); if (!low) g.put(x, F + 1, z, b(Blocks.TARGET)); }
            case ARMS * 10 + 3 -> g.put(x, F, z, b(Blocks.BLAST_FURNACE).setValue(AbstractFurnaceBlock.FACING, in));
            case STORE * 10 -> { g.put(x, F, z, v.p.accent()); if (!low) g.put(x, F + 1, z, v.p.accent()); }
            case STORE * 10 + 1, STORE * 10 + 4 -> g.put(x, F, z, b(Blocks.DECORATED_POT));
            case STORE * 10 + 2 -> g.put(x, F, z, b(Blocks.COMPOSTER));
            case STORE * 10 + 3 -> g.put(x, F, z, v.post(in.getClockWise().getAxis()));
            case STUDY * 10, STUDY * 10 + 1 -> { g.put(x, F, z, b(Blocks.BOOKSHELF)); if (!low) g.put(x, F + 1, z, b(Blocks.BOOKSHELF)); }
            case STUDY * 10 + 2 -> v.hang(x, F, z, b(Blocks.LECTERN).setValue(LecternBlock.FACING, in));
            case STUDY * 10 + 3 -> g.put(x, F, z, b(Blocks.CARTOGRAPHY_TABLE));
            case KITCHEN * 10 -> g.put(x, F, z, b(Blocks.SMOKER).setValue(AbstractFurnaceBlock.FACING, in));
            case KITCHEN * 10 + 1 -> g.put(x, F, z, b(Blocks.CRAFTING_TABLE));
            case KITCHEN * 10 + 2 -> g.put(x, F, z, b(Blocks.WATER_CAULDRON).setValue(LayeredCauldronBlock.LEVEL, 1 + r.nextInt(3)));
            case KITCHEN * 10 + 3 -> { g.put(x, F, z, wood); v.hang(x, F + 1, z, b(Blocks.POTTED_DEAD_BUSH)); }
            case SHRINE * 10, SHRINE * 10 + 2 -> { g.put(x, F, z, g.fr("f_trim")); v.hang(x, F + 1, z, candle(1 + r.nextInt(4))); }
            case SHRINE * 10 + 1 -> { g.put(x, F, z, wood); v.hang(x, F + 1, z, b(Blocks.SKELETON_SKULL).setValue(SkullBlock.ROTATION, r.nextInt(16))); }
            case SHRINE * 10 + 3 -> v.hang(x, F, z, b(Blocks.COBWEB));
            default -> { g.put(x, F, z, wood); v.hang(x, F + 1, z, candle(1 + r.nextInt(3))); }
        }
    }

    // ─── 5. Repaire du Boss et tours ───

    /** Le pavillon d'où le Boss provoque les joueurs : une porte derrière, une échelle s'il est surélevé, un coffre dans son passage. */
    private void den() {
        int[] d = rp.den;
        if (d == null || at(dist, d[0], d[2] - 1) == INF) return;
        int x = d[0], yb = d[1], z = d[2], front = rp.balcony[3];
        for (int y = yb; y <= yb + 1; y++) if (!v.solid(x, y, z) || !v.solid(x - 1, y, z) || !v.solid(x + 1, y, z)) return;
        carve(x, z - 1);
        shaft = FortressGen.xz(x, z - 1);
        for (int y = F; y <= yb + 1; y++) v.air(x, y, z - 1);
        for (int zz = z + 1; zz <= front; zz++) for (int c = -2; c <= 2; c++) for (int y = yb; y <= yb + 1; y++)   // neige tombée dans le passage
            if (v.clear(x + c, y, zz) && !g.emptyAny(x + c, y, zz)) v.air(x + c, y, zz);
        for (int y = yb; y <= yb + 1; y++) v.air(x, y, z);
        g.put(x, yb + 2, z, g.fr("f_trim"));
        if (yb > F) for (int y = F; y <= yb; y++) {
            if (y < yb && !v.solid(x, y, z)) g.put(x, y, z, g.fr("f_trim"));
            if (y < yb) v.hang(x, y, z - 1, b(Blocks.LADDER).setValue(LadderBlock.FACING, Direction.NORTH));
        }
        for (int e : new int[]{-1, 1}) if (v.clear(x + e, yb + 1, z - 1)) v.hang(x + e, yb + 1, z - 1, g.theme.wallTorch().setValue(WallTorchBlock.FACING, Direction.NORTH));
        Set<Long> cells = new HashSet<>();
        for (int zz = z + 1; zz <= front; zz++) for (int c = -2; c <= 2; c++) for (int y = yb; y < yb + 6; y++) cells.add(BlockPos.asLong(x + c, y, zz));
        int side = r.nextBoolean() ? 2 : -2;
        int[] chest = {x + side, yb, z + 1};
        g.put(chest[0], yb, chest[2], v.box(false, side > 0 ? Direction.WEST : Direction.EAST));
        g.put(x - side, yb, z + 1, v.p.accent());
        v.hang(x - side, yb + 1, z + 1, b(Blocks.SKELETON_SKULL).setValue(SkullBlock.ROTATION, r.nextInt(16)));
        v.hang(x - side, yb, z + 2, candle(3));
        v.hang(x + side, yb, z + 2, candle(2));
        List<int[]> spots = new ArrayList<>();
        for (int zz = z + 3; zz <= front; zz += 2) if (v.clear(x, yb, zz) && v.clear(x, yb + 1, zz) && v.solid(x, yb - 1, zz)) spots.add(new int[]{x, yb, zz});
        g.visits.add(new FortressGen.Visit("den", new int[]{x, F, z - 1}, chest, false, spots, cells));
    }

    /** Grande tour d'un toit de Boss : creusée comme celles du pied de la montagne, jusqu'à la cassure dans la Faille. */
    private void tower(int[] t) {
        double R = t[2] / 10.0;
        int out = (int) Math.floor(R + 1.3);
        List<int[]> dirs = new ArrayList<>(List.of(N4));
        dirs.removeIf(d -> at(dist, t[0] + d[0] * (out + 1), t[1] + d[1] * (out + 1)) == INF);
        if (dirs.isEmpty()) return;
        dirs.sort((a, c) -> at(dist, t[0] + a[0] * (out + 1), t[1] + a[1] * (out + 1)) - at(dist, t[0] + c[0] * (out + 1), t[1] + c[1] * (out + 1)));
        int[] d = dirs.get(0);
        for (double f : new double[]{1, 0.5}) if (v.hollow(t[0], t[1], R, 0, false, yt, yt + (int) ((t[3] - yt) * f), new int[][]{d}, true, "tower", r.nextInt(3) > 0)) {
            carve(t[0] + d[0] * (out + 1), t[1] + d[1] * (out + 1));
            return;
        }
    }
}
