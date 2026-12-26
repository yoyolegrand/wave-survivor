package com.wavesurvivor.horde.conquest.gen;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.PriorityQueue;
import java.util.Random;

/**
 * 2.4 — L'ERMITE de la montagne : 1 forteresse de montagne sur 2 (jamais la première ni un château de Boss). Son camp (cabane ouverte, feu
 * dont la fumée se voit de loin, longue-vue) est posé sur un replat en hauteur ; un sentier avec des marches y monte depuis la cour,
 * balisé par des cairns et des lanternes. Le sentier ne passe que par des cases que l'on rejoint déjà à pied : il est donc toujours
 * praticable. Tirages dérivés : le plan ne change pas. Quête et récompense : {@code ConquestHermit}.
 */
final class HermitPass {

    private static final int G = FortressGen.G, NONE = Integer.MIN_VALUE;
    /** Demi-largeur et profondeur du camp. */
    private static final int W = 3, D = 7;

    private final FortressGen g;
    private final VisitPass v;
    private final MountainShaper m;
    private final Random r;
    private final String th;
    private double[] dist;
    private int[] from;
    /** Colonnes du camp retenu (le sentier n'y passe pas) ; colonnes du sentier. */
    private final java.util.Set<Long> foot = new java.util.HashSet<>(), lane = new java.util.HashSet<>();

    HermitPass(FortressGen g, VisitPass v, long seed) {
        this.g = g;
        this.v = v;
        this.m = g.mountainShaper;
        this.r = new Random((seed ^ 0x4E2317EL) * 0x9E3779B97F4A7C15L);
        this.th = g.theme.id;
    }

    void run() {
        boolean draw = r.nextInt(2) == 0;
        String quest = pick();
        if (FortressGen.forceHermit != null) quest = FortressGen.forceHermit;
        else if (!draw || g.n < 2) return;
        spread();
        Site s = null;
        for (Site c : choose()) {   // le sentier contourne le camp et arrive par le devant
            foot.clear();
            for (int w = 0; w <= D; w++) for (int u = -W - 1; u <= W + 1; u++) foot.add(FortressGen.xz(c.X(u, w), c.Z(u, w)));
            spread();
            if (dist[v.I(c.x + c.dx, c.z + c.dz)] < 1e8) { s = c; break; }
        }
        if (s == null) return;
        List<int[]> path = path(s);
        for (int[] c : path) lane.add(FortressGen.xz(c[0], c[1]));
        g.hermitQuest = quest;
        camp(s);
        trail(path);
    }

    /** Quête : celle de la mine une fois sur deux quand la forteresse en a une, sinon une des trois autres. */
    private String pick() {
        boolean mine = "mine".equals(g.cave) && r.nextBoolean();
        String other = List.of("relics", "flawless", "timed").get(r.nextInt(3));
        return mine ? "mine" : other;
    }

    // ─── Chemin et place ───

    /** Distance à pied depuis la cour (les marches coûtent un peu plus : le sentier serpente au lieu de monter tout droit). */
    private void spread() {
        int n = v.walk.length;
        dist = new double[n];
        from = new int[n];
        Arrays.fill(dist, 1e9);
        Arrays.fill(from, -1);
        PriorityQueue<double[]> q = new PriorityQueue<>((a, b) -> Double.compare(a[0], b[0]));
        for (int x = m.XC - 2; x <= m.XC + 2; x++) {
            int i = v.I(x, m.ZE + 8);
            if (i >= 0 && v.walk[i]) { dist[i] = 0; q.add(new double[]{0, i}); }
        }
        while (!q.isEmpty()) {
            double[] c = q.poll();
            int i = (int) c[1];
            if (c[0] > dist[i]) continue;
            int x = i / v.nz + v.x0, z = i % v.nz + v.z0;
            for (int[] o : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                int a = x + o[0], b = z + o[1], j = v.I(a, b);
                if (j < 0 || !v.walk[j] || Math.abs(v.surf[j] - v.surf[i]) > 1 || blocked(a, b)) continue;
                double d = c[0] + 1 + (v.surf[j] != v.surf[i] ? 1.6 : 0) + ledge(a, b) + (garden(a, b, 4) ? 8 : 0) + IslandShaper.hash(a / 5, b / 5, 31L) * 0.8;
                if (d < dist[j]) { dist[j] = d; from[j] = i; q.add(new double[]{d, j}); }
            }
        }
    }

    private boolean garden(int x, int z, int e) {
        int[] q = g.gardenBox;
        return q != null && x >= q[0] - e && x <= q[2] + e && z >= q[1] - e && z <= q[3] + e;
    }

    private boolean blocked(int x, int z) {
        return g.visitCols.contains(FortressGen.xz(x, z)) || foot.contains(FortressGen.xz(x, z)) || g.lairMouth != null && Math.hypot(x - g.lairMouth[0], z - g.lairMouth[2]) < 8
                || Math.hypot(x - g.summitX, z - g.summitZ) < g.summitR + 4;
    }

    /** Bord d'un à-pic : le sentier s'en écarte. */
    private double ledge(int x, int z) {
        double k = 0;
        for (int[] o : new int[][]{{2, 0}, {-2, 0}, {0, 2}, {0, -2}}) {
            int s = v.surf(x + o[0], z + o[1]);
            if (s == NONE || Math.abs(s - v.surf(x, z)) > 3) k += 0.5;
        }
        return k;
    }

    /** Milieu du bord avant du camp, direction du devant, premier niveau d'air. */
    private record Site(int x, int z, int dx, int dz, int f) {
        int X(int u, int w) { return x - dz * u - dx * w; }

        int Z(int u, int w) { return z + dx * u - dz * w; }
    }

    /** Les meilleures places, assez espacées pour que la suivante serve de recours. */
    private List<Site> choose() {
        int peak = 0;
        for (int i = 0; i < v.surf.length; i++) if (v.walk[i]) peak = Math.max(peak, v.surf[i] - G);
        for (double part : new double[]{0.6, 0.45, 0.3}) {
            record Rated(Site s, double c) { }
            List<Rated> all = new ArrayList<>();
            for (int x = v.x0 + 9; x < v.x0 + v.nx - 9; x++) for (int z = v.z0 + 9; z < v.z0 + v.nz - 9; z++)
                for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    int h = v.surf(x + d[0], z + d[1]);
                    if (h == NONE || h - G < peak * part) continue;
                    int i = v.I(x + d[0], z + d[1]);
                    if (!v.walk[i] || dist[i] > 1e8) continue;
                    double c = cost(new Site(x, z, d[0], d[1], h + 1));
                    if (c < 0) continue;
                    c = c * 1.5 + dist[i] * 0.35 - (h - G) * 0.8 + (d[1] > 0 ? 0 : 6) + r.nextInt(8);   // tourné vers la cour de préférence
                    all.add(new Rated(new Site(x, z, d[0], d[1], h + 1), c));
                }
            if (all.isEmpty()) continue;
            all.sort(java.util.Comparator.comparingDouble(Rated::c));
            List<Site> l = new ArrayList<>();
            for (Rated q : all) {
                if (l.size() == 8) break;
                boolean near = false;
                for (Site o : l) near |= o.dx == q.s.dx && o.dz == q.s.dz && Math.hypot(o.x - q.s.x, o.z - q.s.z) < 5;
                if (!near) l.add(q.s);
            }
            return l;
        }
        return List.of();
    }

    /** Terrassement nécessaire, ou −1 si la place ne convient pas. */
    private double cost(Site s) {
        int h = s.f - 1;
        for (int w = -2; w < 0; w++) for (int u = -1; u <= 1; u++) {
            int y = v.surf(s.X(u, w), s.Z(u, w));
            if (y == NONE || Math.abs(y - h) > 1) return -1;
        }
        double c = 0;
        for (int w = -1; w <= D; w++) for (int u = -W - 1; u <= W + 1; u++) {
            int x = s.X(u, w), z = s.Z(u, w), y = v.surf(x, z);
            boolean in = Math.abs(u) <= W && w >= 0 && w < D;
            if (y == NONE || y > h + (in ? 4 : 6) || y < h - (in ? 4 : 6)) return -1;
            if (v.banned(x, z) || g.visitCols.contains(FortressGen.xz(x, z)) || Math.hypot(x - g.summitX, z - g.summitZ) < g.summitR + 9) return -1;
            if (in) c += y > h ? y - h : (h - y) * 1.3;
        }
        for (int w = -1; w <= D; w++) for (int u = -W - 1; u <= W + 1; u++)
            for (int y = v.surf(s.X(u, w), s.Z(u, w)) + 1; y <= h + 9; y++) if (!v.clear(s.X(u, w), y, s.Z(u, w))) return -1;
        return c;
    }

    /** Cases du sentier, de la cour au camp. */
    private List<int[]> path(Site s) {
        List<int[]> l = new ArrayList<>();
        for (int i = v.I(s.x + s.dx, s.z + s.dz); i >= 0; i = from[i]) l.add(0, new int[]{i / v.nz + v.x0, i % v.nz + v.z0});
        return l;
    }

    // ─── Sentier ───

    private static BlockState b(Block k) { return k.defaultBlockState(); }

    /** Sol du sentier : trois matières du thème, aucune ne tombe (la montagne est creuse). */
    private BlockState soil() {
        Block[] l = switch (th) {
            case "nether" -> new Block[]{Blocks.BLACKSTONE, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.SOUL_SOIL};
            case "frost" -> new Block[]{Blocks.COBBLED_DEEPSLATE, Blocks.DIRT_PATH, Blocks.PACKED_MUD};
            case "desert" -> new Block[]{Blocks.PACKED_MUD, Blocks.MUD_BRICKS, Blocks.CUT_SANDSTONE};
            case "ruins" -> new Block[]{Blocks.DIRT_PATH, Blocks.MOSSY_COBBLESTONE, Blocks.COARSE_DIRT};
            case "rift" -> new Block[]{Blocks.POLISHED_BLACKSTONE, Blocks.PURPUR_BLOCK, Blocks.END_STONE_BRICKS};
            default -> new Block[]{Blocks.DIRT_PATH, Blocks.COBBLESTONE, Blocks.COARSE_DIRT};
        };
        int k = r.nextInt(10);
        return b(l[k < 6 ? 0 : k < 9 ? 1 : 2]);
    }

    private BlockState stair() {
        return b(switch (th) {
            case "nether" -> Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS;
            case "frost" -> Blocks.COBBLED_DEEPSLATE_STAIRS;
            case "desert" -> Blocks.MUD_BRICK_STAIRS;
            case "ruins" -> Blocks.MOSSY_COBBLESTONE_STAIRS;
            case "rift" -> Blocks.POLISHED_BLACKSTONE_STAIRS;
            default -> Blocks.COBBLESTONE_STAIRS;
        });
    }

    private BlockState cairn() {
        return b(switch (th) {
            case "nether" -> Blocks.BLACKSTONE_WALL;
            case "frost" -> Blocks.COBBLED_DEEPSLATE_WALL;
            case "desert" -> Blocks.SANDSTONE_WALL;
            case "ruins" -> Blocks.MOSSY_COBBLESTONE_WALL;
            case "rift" -> Blocks.END_STONE_BRICK_WALL;
            default -> Blocks.COBBLESTONE_WALL;
        });
    }

    /** Ni une allée, ni le jardin, ni un bâtiment : du terrain naturel (dans la cour, seulement l'herbe et la terre). */
    private boolean wild(int x, int z) {
        int y = v.surf(x, z);
        if (y == NONE || g.flatAt(x, z) && !g.natural(g.getAny(x, y, z)) || x >= m.X0 - 3 && x <= m.XE + 3 && z <= m.ZE + 4 && z >= m.Z0 - 3) return false;
        if (garden(x, z, 1)) return false;
        return v.clear(x, y + 1, z) && v.clear(x, y + 2, z);
    }

    private void trail(List<int[]> path) {
        java.util.Set<Long> done = new java.util.HashSet<>();
        int last = 0, side = 1;
        for (int i = 0; i < path.size(); i++) {
            int[] c = path.get(i), nx = path.get(Math.min(i + 1, path.size() - 1)), pv = path.get(Math.max(i - 1, 0));
            g.hermitTrail.add(new int[]{c[0], v.surf(c[0], c[1]) + 1, c[1]});
            if (!wild(c[0], c[1]) || g.visitCols.contains(FortressGen.xz(c[0], c[1]))) continue;
            int dx = Integer.signum(nx[0] - pv[0]), dz = Integer.signum(nx[1] - pv[1]);
            if (dx != 0 && dz != 0) dz = 0;
            int px = -dz, pz = dx, y = v.surf(c[0], c[1]);
            if (g.hermitStart == null) g.hermitStart = new int[]{c[0], y + 1, c[1]};
            lay(c[0], c[1], done);
            int wx = c[0] + px, wz = c[1] + pz;   // deuxième largeur, là où le terrain le permet
            if (wild(wx, wz) && !g.visitCols.contains(FortressGen.xz(wx, wz)) && Math.abs(v.surf(wx, wz) - y) <= 1) lay(wx, wz, done);
            step(c, nx, y, px, pz, done);
            if (i - last >= 11 || last == 0) if (mark(c, px, pz, y, side, done) || mark(c, px, pz, y, -side, done)) { last = i; side = -side; }
        }
        g.visitCols.addAll(done);
        g.visitCols.addAll(lane);   // le terrain n'est plus remodelé dessous : aucune marche de deux blocs
    }

    private void lay(int x, int z, java.util.Set<Long> done) {
        if (!done.add(FortressGen.xz(x, z))) return;
        int y = v.surf(x, z);
        g.put(x, y, z, soil());
        for (int k = 1; k <= 3; k++) if (v.clear(x, y + k, z)) v.air(x, y + k, z);
    }

    /** Marche en escalier au pied de chaque ressaut, dans un sens comme dans l'autre, sur toute la largeur. */
    private void step(int[] a, int[] c, int y, int px, int pz, java.util.Set<Long> done) {
        int h = v.surf(c[0], c[1]);
        if (h == NONE || h == y || a == c) return;
        boolean up = h > y;
        int dx = c[0] - a[0], dz = c[1] - a[1], low = Math.min(h, y);
        Direction to = Direction.fromDelta(up ? dx : -dx, 0, up ? dz : -dz);
        for (int w = 0; w <= 1; w++) {
            int x = (up ? a : c)[0] + px * w, z = (up ? a : c)[1] + pz * w, ux = x + to.getStepX(), uz = z + to.getStepZ();
            if (v.surf(x, z) != low || v.surf(ux, uz) != low + 1 || !wild(x, z) || g.visitCols.contains(FortressGen.xz(x, z))) continue;
            if (w == 1 && !done.contains(FortressGen.xz(x, z))) continue;
            lay(x, z, done);
            if (g.getAny(x, low + 1, z) == null) g.put(x, low + 1, z, stair().setValue(StairBlock.FACING, to));
        }
    }

    /** Cairn : une pierre, un muret, une lanterne ; un petit bloc couché à côté. */
    private boolean mark(int[] c, int px, int pz, int y, int side, java.util.Set<Long> done) {
        int o = side > 0 ? 2 : 1, x = c[0] + px * o * side, z = c[1] + pz * o * side, h = v.surf(x, z);
        long k = FortressGen.xz(x, z);
        if (h == NONE || Math.abs(h - y) > 1 || !wild(x, z) || done.contains(k) || g.visitCols.contains(k) || g.lairCols.contains(k)) return false;
        if (lane.contains(k)) return false;
        g.put(x, h, z, v.p.base());
        g.put(x, h + 1, z, v.p.base());
        g.put(x, h + 2, z, cairn());
        g.connectables.add(new int[]{x, h + 2, z});
        v.hang(x, h + 3, z, v.lantern(false));
        done.add(k);
        g.hermitMarks++;
        return true;
    }

    // ─── Camp ───

    private void camp(Site s) {
        int f = s.f;
        Direction out = Direction.fromDelta(s.dx, 0, s.dz);
        var p = v.p;
        for (int w = 0; w < D; w++) for (int u = -W; u <= W; u++) {
            int x = s.X(u, w), z = s.Z(u, w), y0 = v.surf(x, z);
            boolean edge = Math.abs(u) == W || w == 0 && u != 0 && Math.abs(u) != 1;
            if (w < 3 && edge && y0 >= f) {   // la pente reste en place autour de la cour du camp
                for (int y = f - 1; y <= y0; y++) if (!v.solid(x, y, z)) g.put(x, y, z, p.base());
                continue;
            }
            for (int y = f; y <= f + 8; y++) v.air(x, y, z);
            g.put(x, f - 1, z, w >= 3 ? p.floor() : soil());
            for (int y = f - 2; y >= f - 7 && !v.solid(x, y, z); y--) g.put(x, y, z, p.base());
        }
        for (int w = -2; w < 0; w++) for (int u = -1; u <= 1; u++)
            for (int y = v.surf(s.X(u, w), s.Z(u, w)) + 1; y <= f + 2; y++) v.air(s.X(u, w), y, s.Z(u, w));

        // Cabane ouverte sur le devant : deux poteaux, trois murs, toit à deux pans (toile tendue dans le désert)
        boolean flat = "desert".equals(th);
        for (int w = 3; w < D; w++) for (int u = -W; u <= W; u++) {
            boolean side = Math.abs(u) == W, back = w == D - 1;
            int x = s.X(u, w), z = s.Z(u, w);
            if (side || back) for (int y = f; y <= f + 2; y++)
                g.put(x, y, z, side && (back || w == 3) ? v.post(Direction.Axis.Y) : y == f ? p.base() : p.wall());
            if (w == 3 && !side) g.put(x, f + 3, z, v.post(out.getClockWise().getAxis()));   // poutre d'entrée
        }
        for (int w = 2; w <= D; w++) for (int u = -W - 1; u <= W + 1; u++) {
            int a = Math.abs(u), x = s.X(u, w), z = s.Z(u, w);
            boolean over = w == 2 || w == D || a == W + 1;
            if (flat) {
                if (a <= W && (!over || g.emptyAny(x, f + 3, z)) && (w != 3 || a == W)) g.put(x, f + 3, z, w % 2 == 0 ? p.cloth() : b(Blocks.WHITE_WOOL));
                continue;
            }
            int y = f + 6 - a;
            if (over && !g.emptyAny(x, y, z)) continue;
            if (w == D - 1) for (int k = f + 3; k < y; k++) g.put(x, k, z, p.wall());
            Direction in = Direction.fromDelta(s.dz * Integer.signum(u), 0, -s.dx * Integer.signum(u));   // vers le faîte
            g.put(x, y, z, a == 0 ? g.slab(p.full(), false) : p.tile().setValue(StairBlock.FACING, in));
        }
        for (int u : new int[]{-2, 2}) v.hang(s.X(u, 3), f + 2, s.Z(u, 3), v.lantern(true));   // sous la poutre : la pièce est éclairée et l'ermite reste bien visible
        if (!flat) v.hang(s.X(0, 4), f + 5, s.Z(0, 4), v.lantern(true));

        // Dedans : couchette, livres, carte, pupitre
        g.put(s.X(-2, 5), f, s.Z(-2, 5), b(Blocks.WHITE_WOOL));
        g.put(s.X(-2, 4), f, s.Z(-2, 4), p.cloth());
        v.hang(s.X(-2, 4), f + 1, s.Z(-2, 4), v.carpet());
        g.put(s.X(-1, 5), f, s.Z(-1, 5), g.r("wood"));
        v.hang(s.X(-1, 5), f + 1, s.Z(-1, 5), b(Blocks.CANDLE).setValue(CandleBlock.CANDLES, 3).setValue(CandleBlock.LIT, true));
        for (int k = 0; k < 2; k++) g.put(s.X(2, 5), f + k, s.Z(2, 5), b(Blocks.BOOKSHELF));
        g.put(s.X(1, 5), f, s.Z(1, 5), b(Blocks.CARTOGRAPHY_TABLE));
        v.hang(s.X(2, 4), f, s.Z(2, 4), b(Blocks.LECTERN).setValue(LecternBlock.FACING, Direction.fromDelta(s.dz, 0, -s.dx)));
        for (int u = -1; u <= 1; u++) for (int w = 3; w <= 4; w++) if (u != 0 || w != 4) v.hang(s.X(u, w), f, s.Z(u, w), v.carpet());

        // Dehors : feu de signal (sa fumée monte haut), siège, réserve de bois, longue-vue
        int fx = s.X(-2, 1), fz = s.Z(-2, 1);
        g.put(fx, f - 1, fz, b(Blocks.HAY_BLOCK));
        g.put(fx, f, fz, b(Blocks.CAMPFIRE).setValue(CampfireBlock.SIGNAL_FIRE, true).setValue(CampfireBlock.FACING, out));
        g.put(s.X(2, 2), f, s.Z(2, 2), v.post(out.getAxis()));
        int tx = s.X(2, 1), tz = s.Z(2, 1);
        g.put(tx, f, tz, g.r("fence"));
        g.connectables.add(new int[]{tx, f, tz});
        g.put(tx, f + 1, tz, b(Blocks.LIGHTNING_ROD).setValue(LightningRodBlock.FACING, out));

        g.hermit = new int[]{s.X(0, 4), f, s.Z(0, 4), s.dx, s.dz};
        g.hermitDoor = new int[]{s.X(0, -1), v.surf(s.X(0, -1), s.Z(0, -1)) + 1, s.Z(0, -1)};
        for (int w = -2; w <= D + 1; w++) for (int u = -W - 2; u <= W + 2; u++)
            if (w >= -1 || Math.abs(u) <= 1) g.visitCols.add(FortressGen.xz(s.X(u, w), s.Z(u, w)));
    }
}
