package com.wavesurvivor.horde.conquest.gen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * 2.4 — Décor d'une grotte secrète. Le terrain (voûte, talus, passage) vient de {@link CavePass} ; chaque sorte de grotte réserve ses zones
 * plates ({@link #plan}), creuse sous le sol si besoin ({@link #dig}) puis pose son décor ({@link #build}).
 */
abstract class CaveRoom {

    static final int G = FortressGen.G, F = G + 1;

    final CavePass c;
    final FortressGen g;
    final Random r;
    /** Allée, case par case {x, z} : du passage jusqu'au cœur de la salle, toujours dégagée. */
    final List<int[]> trail = new ArrayList<>();

    CaveRoom(CavePass c, long salt) {
        this.c = c;
        this.g = c.g;
        this.r = new Random(c.seed ^ salt);
    }

    /** Zones plates et places réservées, avant de creuser. */
    abstract void plan();

    /** Ce qui se creuse sous le sol ou au-delà de la salle. */
    void dig() { }

    abstract void build();

    /** Cadres de bois du passage, en u. */
    List<Integer> frames() { return List.of(); }

    /** Trop près d'une pièce importante du décor : ni stalactite, ni coffre au hasard, ni monstre. */
    boolean busy(double x, double z, double d) { return false; }

    /** Rien ne doit s'entasser là (devant un coffre, un minerai, une échelle…). */
    boolean clear(int x, int z, double more) {
        for (int[] q : new int[][]{g.caveChest, g.caveBarrel, g.caveHeart, g.caveNest}) if (q != null && Math.hypot(q[0] - x, q[2] - z) < 2 + more) return false;
        return true;
    }

    /** Sol propre à cette grotte (null = sol commun). {@code n} : tirage doux entre 0 et 1. */
    BlockState ground(int[] a, double n) { return null; }

    // ─── Allée ───

    /** Case de la voie la plus au cœur de la salle. */
    int[] start() {
        int[] b = trail.get(0);
        for (int[] a : trail) if (c.e(a[0], a[1]) > c.e(b[0], b[1])) b = a;
        return b;
    }

    void lay(int x, int z) { lay(trail, x, z); }

    static void lay(List<int[]> trail, int x, int z) {
        if (!trail.isEmpty()) {
            int[] a = trail.get(trail.size() - 1);
            if (a[0] == x && a[1] == z) return;
            while (Math.abs(a[0] - x) + Math.abs(a[1] - z) > 1) {   // toujours une case voisine par un côté
                a = Math.abs(a[0] - x) >= Math.abs(a[1] - z) ? new int[]{a[0] + Integer.signum(x - a[0]), a[1]} : new int[]{a[0], a[1] + Integer.signum(z - a[1])};
                if (a[0] == x && a[1] == z) break;
                trail.add(a);
            }
        }
        trail.add(new int[]{x, z});
    }

    /** Courbe douce entre deux points (repère de la grotte) : part vers le fond, arrive de côté ({@code s} ≠ 0) ou tout droit. */
    void curve(double au, double aw, double bu, double bw, int s) { curve(trail, au, aw, bu, bw, s); }

    void curve(List<int[]> to, double au, double aw, double bu, double bw, int s) {
        double len = Math.hypot(bu - au, bw - aw);
        for (int i = 1; i <= 24; i++) {
            double t = i / 24.0, q = 1 - t, cu = au + len * 0.3, du = s == 0 ? bu - len * 0.3 : bu, dw = s == 0 ? bw : bw - s * len * 0.4;
            double uu = q * q * q * au + 3 * q * q * t * cu + 3 * q * t * t * du + t * t * t * bu, ww = q * q * q * aw + 3 * q * q * t * aw + 3 * q * t * t * dw + t * t * t * bw;
            lay(to, c.X((int) Math.round(uu), (int) Math.round(ww)), c.Z((int) Math.round(uu), (int) Math.round(ww)));
        }
    }

    double trailDist(double x, double z) {
        double d = 99;
        for (int[] a : trail) d = Math.min(d, Math.hypot(a[0] - x, a[1] - z));
        return d;
    }

    /** Trois cases de large bien plates le long de ce tracé. */
    void flatten(List<int[]> l) {
        for (int[] a : l) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) if (c.e(a[0] + dx, a[1] + dz) > -0.35) c.flat.add(FortressGen.xz(a[0] + dx, a[1] + dz));
    }

    boolean onTrail(int x, int z) { for (int[] a : trail) if (a[0] == x && a[1] == z) return true; return false; }

    void disc(int[] a, double d) {
        if (a == null) return;
        int n = (int) Math.ceil(d);
        for (int dx = -n; dx <= n; dx++) for (int dz = -n; dz <= n; dz++) if (Math.hypot(dx, dz) <= d && c.e(a[0] + dx, a[1] + dz) > -0.1) c.flat.add(FortressGen.xz(a[0] + dx, a[1] + dz));
    }

    // ─── Bois ───

    BlockState log(Direction.Axis a) { return c.log().setValue(RotatedPillarBlock.AXIS, a); }

    BlockState bare(Direction.Axis a) {
        return CavePass.b(switch (c.theme) {
            case "frost" -> Blocks.STRIPPED_SPRUCE_LOG;
            case "nether" -> Blocks.STRIPPED_CRIMSON_STEM;
            case "desert" -> Blocks.STRIPPED_ACACIA_LOG;
            case "rift" -> Blocks.STRIPPED_WARPED_STEM;
            case "ruins" -> Blocks.STRIPPED_DARK_OAK_LOG;
            default -> Blocks.STRIPPED_OAK_LOG;
        }).setValue(RotatedPillarBlock.AXIS, a);
    }

    Block pick(Block oak, Block spruce, Block crimson, Block acacia, Block warped, Block dark) {
        return switch (c.theme) { case "frost" -> spruce; case "nether" -> crimson; case "desert" -> acacia; case "rift" -> warped; case "ruins" -> dark; default -> oak; };
    }

    BlockState fence() { return CavePass.b(pick(Blocks.OAK_FENCE, Blocks.SPRUCE_FENCE, Blocks.CRIMSON_FENCE, Blocks.ACACIA_FENCE, Blocks.WARPED_FENCE, Blocks.DARK_OAK_FENCE)); }

    BlockState slab(SlabType t) { return CavePass.b(pick(Blocks.OAK_SLAB, Blocks.SPRUCE_SLAB, Blocks.CRIMSON_SLAB, Blocks.ACACIA_SLAB, Blocks.WARPED_SLAB, Blocks.DARK_OAK_SLAB)).setValue(SlabBlock.TYPE, t); }

    BlockState stair(Direction d, Half h) {
        return CavePass.b(pick(Blocks.OAK_STAIRS, Blocks.SPRUCE_STAIRS, Blocks.CRIMSON_STAIRS, Blocks.ACACIA_STAIRS, Blocks.WARPED_STAIRS, Blocks.DARK_OAK_STAIRS)).setValue(StairBlock.FACING, d).setValue(StairBlock.HALF, h);
    }

    BlockState lantern(boolean hanging) { return CavePass.b("rift".equals(c.theme) ? Blocks.SOUL_LANTERN : Blocks.LANTERN).setValue(LanternBlock.HANGING, hanging); }

    Direction.Axis au() { return c.ox == 0 ? Direction.Axis.Z : Direction.Axis.X; }

    Direction.Axis aw() { return c.ox == 0 ? Direction.Axis.X : Direction.Axis.Z; }

    void post(int x, int y, int z) {
        if (c.full(x, y, z, fence())) g.connectables.add(new int[]{x, y, z});
    }

    /** Lanterne sous un bloc plein, au bout d'une chaîne de {@code len} maillons. */
    boolean lamp(int x, int y, int z, int len) {
        for (int k = 0; k <= len; k++) if (!c.free(x, y - k, z)) return false;
        if (g.emptyAny(x, y + 1, z)) return false;
        for (int k = 0; k < len; k++) c.hang(x, y - k, z, CavePass.b(Blocks.CHAIN));
        return c.hang(x, y - len, z, lantern(true));
    }

    /** Niveau des pieds sur cette colonne, ou -1. */
    int floorAt(int x, int z) { int[] a = c.cols.get(FortressGen.xz(x, z)); return a == null || c.inside.contains(CavePass.k3(x, c.ft(a) - 1, z)) ? -1 : c.ft(a); }

    static Set<Long> largest(Set<Long> cells) {
        Set<Long> left = new HashSet<>(cells), best = new HashSet<>();
        while (!left.isEmpty()) {
            long s0 = left.iterator().next();
            Set<Long> one = new HashSet<>();
            java.util.ArrayDeque<Long> q = new java.util.ArrayDeque<>();
            q.add(s0); one.add(s0); left.remove(s0);
            while (!q.isEmpty()) {
                long k = q.poll();
                for (int[] d : CavePass.N4) { long o = FortressGen.xz((int) (k >> 32) + d[0], (int) k + d[1]); if (left.remove(o)) { one.add(o); q.add(o); } }
            }
            if (one.size() > best.size()) best = one;
        }
        return best;
    }

    // ─── Liquides ───

    private final Set<Long> wet = new HashSet<>();

    /** Une case de bassin au ras du sol, {@code depth} de profondeur ; {@link #seal} referme les bords ensuite. */
    boolean pond(int x, int z, int depth, Block fluid) {
        int[] a = c.cols.get(FortressGen.xz(x, z));
        if (a == null || a[4] != 0 || g.emptyAny(x, G, z) && !c.hall.contains(CavePass.k3(x, G, z)) || !g.emptyAny(x, F, z)) return false;
        for (int y = G; y > G - depth; y--) {
            long k = CavePass.k3(x, y, z);
            g.put(x, y, z, fluid.defaultBlockState());
            c.hall.add(k); c.inside.add(k); c.used.add(k); wet.add(k);
        }
        c.used.add(CavePass.k3(x, F, z));
        return true;
    }

    boolean wet(int x, int z) { return wet.contains(CavePass.k3(x, G, z)); }

    void seal() {
        for (long k : wet) {
            int x = BlockPos.getX(k), y = BlockPos.getY(k), z = BlockPos.getZ(k);
            for (int[] d : new int[][]{{1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}, {0, -1, 0}})
                if (g.emptyAny(x + d[0], y + d[1], z + d[2])) g.put(x + d[0], y + d[1], z + d[2], c.rock(x + d[0], y + d[1], z + d[2]));
        }
    }

    /** Chute au-dessus d'une case de bassin : source prise à {@code y} dans la paroi, colonne qui tombe sans déborder. {@code lip} : blocs autour de la source. */
    boolean fall(int x, int z, int y, Block fluid, BlockState lip) {
        if (!wet(x, z)) return false;
        for (int k = F; k < y; k++) if (!c.hall.contains(CavePass.k3(x, k, z)) || !g.emptyAny(x, k, z)) return false;
        int open = 0;
        for (int[] d : CavePass.N4) if (g.emptyAny(x + d[0], y, z + d[1]) && c.inside.contains(CavePass.k3(x + d[0], y, z + d[1]))) open++;
        if (open > 2 && lip == null || !g.emptyAny(x, y, z) && !c.solid(x, y, z)) return false;
        for (int[] d : new int[][]{{1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}, {0, 1, 0}}) {
            int a = x + d[0], b = y + d[1], e = z + d[2];
            if (!g.emptyAny(a, b, e)) continue;
            g.put(a, b, e, lip != null ? lip : c.rock(a, b, e));
            c.used.add(CavePass.k3(a, b, e));
        }
        g.put(x, y, z, fluid.defaultBlockState());
        c.used.add(CavePass.k3(x, y, z));
        for (int k = F; k < y; k++) {
            g.put(x, k, z, fluid.defaultBlockState().setValue(LiquidBlock.LEVEL, 8));
            c.used.add(CavePass.k3(x, k, z));
            g.falls.add(new int[]{x, k, z});
        }
        return true;
    }

    /** Même décor posé dans l'eau : le bloc remplace l'eau (et reste mouillé quand il le peut). */
    void sunk(int x, int y, int z, BlockState st) {
        if (!wet.contains(CavePass.k3(x, y, z))) return;
        var w = net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED;
        g.put(x, y, z, st.hasProperty(w) ? st.setValue(w, true) : st);
    }

    /** Plante posée sur l'eau ou au fond : {@code y} = case de la plante. */
    void water(int x, int y, int z, BlockState st) {
        if (c.used.add(-CavePass.k3(x, y, z))) g.attach.add(new FortressGen.Attach(x, y, z, st, false));
    }

    // ─── Repère de la grotte ───

    Direction fwd() { return c.back().getOpposite(); }

    boolean set(int u, int k, int w, BlockState st) { return c.full(c.X(u, w), F + k, c.Z(u, w), st); }

    boolean hung(int u, int k, int w, BlockState st) { return c.hang(c.X(u, w), F + k, c.Z(u, w), st); }

    double from(int[] p, double x, double z) { return p == null ? 99 : Math.hypot(p[0] - x, p[1] - z); }

    /** Hauteur que l'on pourra creuser au-dessus de cette case (12 au plus). */
    int head(int x, int z) { int k = 0; while (k < 12 && c.room(x, F + k, z)) k++; return k; }

    static Direction.Axis along(double dx, double dz) { return Math.abs(dx) >= Math.abs(dz) ? Direction.Axis.X : Direction.Axis.Z; }

    // ─── Détails communs ───

    /** Petit objet (bougie, lanterne) posé sur un bloc plein seulement. */
    boolean onTop(int x, int y, int z, BlockState st) {
        BlockState u = g.getAny(x, y - 1, z);
        return u != null && u.isCollisionShapeFullBlock(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO) && c.hang(x, y, z, st);
    }

    /** Lichen lumineux sur les parois, à hauteur d'homme et au-dessus. */
    void lichen(int count) {
        int n = 0;
        for (int[] a : c.shuffled()) {
            if (n >= count) break;
            int y = c.ft(a) + 1 + r.nextInt(4);
            for (Direction d : Direction.Plane.HORIZONTAL)
                if (c.solid(a[0] + d.getStepX(), y, a[1] + d.getStepZ()) && g.getAny(a[0] + d.getStepX(), y, a[1] + d.getStepZ()).isCollisionShapeFullBlock(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO)
                        && c.hang(a[0], y, a[1], CavePass.b(Blocks.GLOW_LICHEN).setValue(MultifaceBlock.getFaceProperty(d), true))) { n++; break; }
        }
    }

    /** Blocs tombés de la voûte, en petits tas arrondis au pied des parois. */
    void boulders(int max) {
        int n = 0;
        for (int[] a : c.shuffled()) {
            if (n >= max) break;
            if (c.isFlat(a[0], a[1]) || a[4] > 1 || a[2] - a[4] < 5 || c.e(a[0], a[1]) > 0.6 || !clear(a[0], a[1], 1.5)) continue;
            n++;
            double rad = 0.7 + r.nextDouble() * 0.9;
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
                double h = rad * 1.5 - Math.hypot(dx, dz) * 1.25 + (c.hash(a[0] + dx, 9, a[1] + dz) - 0.5) * 0.8;
                int x = a[0] + dx, z = a[1] + dz, f = floorAt(x, z);
                if (h < 0.4 || f < 0 || c.isFlat(x, z) || !clear(x, z, 0)) continue;
                int k = 0;
                for (; k < (int) Math.floor(h); k++) c.full(x, f + k, z, r.nextInt(3) == 0 ? c.rock(x, f + k, z) : c.rubble());
                if (h - k > 0.4) c.full(x, f + k, z, c.slab());
            }
        }
    }

    /** Lanternes au bout de longues chaînes, à bonne distance les unes des autres. */
    void lanterns(int max, double gap, int hang) {
        List<int[]> done = new ArrayList<>();
        for (int[] a : c.shuffled()) {
            if (done.size() >= max) break;
            int top = G + a[2], room = a[2] - a[4];
            if (room < 6 || busy(a[0], a[1], 3)) continue;
            boolean close = false;
            for (int[] q : done) if (Math.hypot(q[0] - a[0], q[1] - a[1]) < gap) close = true;
            if (close || !c.solid(a[0], top + 1, a[1])) continue;
            if (lamp(a[0], top, a[1], Math.max(1, Math.min(hang, room - 4)))) done.add(a);
        }
    }

    /** Bloc de paroi ou de voûte visible depuis la salle : {x, y, z}, dans un ordre tiré au sort. */
    List<int[]> skin(int yMin) {
        List<int[]> l = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        for (long k : c.hall) for (Direction d : Direction.values()) {
            if (d == Direction.DOWN) continue;
            long o = BlockPos.offset(k, d);
            int x = BlockPos.getX(o), y = BlockPos.getY(o), z = BlockPos.getZ(o);
            if (y < yMin || c.inside.contains(o) || c.u(x, z) <= c.edge + 1 || !seen.add(o) || !c.solid(x, y, z)) continue;
            l.add(new int[]{x, y, z});
        }
        l.sort((a, b) -> a[1] != b[1] ? a[1] - b[1] : a[0] != b[0] ? a[0] - b[0] : a[2] - b[2]);
        java.util.Collections.shuffle(l, r);
        return l;
    }
}
