package com.wavesurvivor.horde.conquest.gen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.block.state.properties.SlabType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * 2.4 — MINE ABANDONNÉE (grotte secrète, coque dans {@link CavePass}). Une voie en courbe traverse la salle jusqu'à une galerie effondrée ;
 * un chevalement surmonte un vrai puits, où l'on descend par une échelle ; une passerelle longe la paroi en hauteur ; le coin des mineurs
 * garde le tonneau de pioches. Les filons courent en biais dans la roche ; seuls les minerais se minent (14 au plus, comme avant).
 */
final class CaveMine extends CaveRoom {

    /** Côté de la galerie effondrée. */
    private int s;
    /** Puits {x, z, profondeur} et coin des mineurs {x, z}. */
    private int[] shaft, camp;
    /** Corniche du fond du puits : cases où l'on tient debout, au-dessus de l'eau. */
    private final List<int[]> bottom = new ArrayList<>();
    /** Début de la galerie {x, z}, sens {dx, dz}, longueur. */
    private int[] gal;
    private List<Integer> frames;
    /** Plancher de la passerelle (cases xz). */
    private final Set<Long> deck = new HashSet<>();

    CaveMine(CavePass c) { super(c, 0x3117EL); }

    @Override
    boolean busy(double x, double z, double d) { return nearShaft(x, z, d); }

    private boolean nearShaft(double x, double z, double d) { return shaft != null && Math.hypot(x - shaft[0], z - shaft[1]) < d; }

    @Override
    List<Integer> frames() {
        if (frames == null) {
            frames = new ArrayList<>();
            for (int u = 3 + r.nextInt(2), end = c.mouth(); u <= end; u += 3 + r.nextInt(3)) frames.add(u);
        }
        return frames;
    }

    // ─── Plan : voie, puits, coin des mineurs (avant de creuser) ───

    @Override
    void plan() {
        s = c.lobes[1][1] > 0 ? 1 : -1;
        int m = c.mouth(), lu = (int) c.lobes[1][0], lw = s * 11;
        for (int u = 3; u <= m + 1; u++) lay(c.TX(u, 0), c.TZ(u, 0));
        curve(m + 1, -c.w0, lu, lw, s);   // part droit devant, arrive droit dans la galerie
        // Puits : là où la roche est la plus épaisse, à l'écart de la voie
        double best = -99;
        for (int slack = 0; slack < 3 && shaft == null; slack++)   // place comptée : on se rapproche un peu de la voie ou des parois
        for (int u = c.u0 - 3 - slack; u <= c.u0 + 6 + slack; u++)
            for (int w = -7 - slack; w <= 7 + slack; w++) {
                int x = c.X(u, w), z = c.Z(u, w), D = 8;
                if (c.e(x, z) < 0.35 - slack * 0.1) continue;
                double far = 99;
                for (int[] a : trail) far = Math.min(far, Math.hypot(a[0] - x, a[1] - z));
                if (far < 4.4 - slack * 0.2) continue;
                boolean ok = true;
                int up = 10;
                for (int dx = -4; dx <= 4 && ok; dx++) for (int dz = -4; dz <= 4; dz++) {
                    if (Math.hypot(dx, dz) > 4.5) continue;
                    D = Math.min(D, g.mountainShaper.depth(x + dx, z + dz) - 3);
                    if (Math.hypot(dx, dz) <= 4.5 - slack * 0.5 && c.e(x + dx, z + dz) < 0 || !c.room(x + dx, F + 3, z + dz)) ok = false;
                    if (Math.abs(dx) <= 3 && Math.abs(dz) <= 3) while (up > 4 && !c.room(x + dx, F + up, z + dz)) up--;
                }
                double v = D * 1.5 + up * 0.8 - Math.abs(u - c.u0 - 1) * 0.35 - Math.abs(w + 2 * s) * 0.3;
                if (ok && D >= 4 && v > best) { best = v; shaft = new int[]{x, z, D}; }
            }
        flatten(trail);
        // Coin des mineurs : près de l'entrée, du côté opposé à la galerie
        best = -99;
        for (int u = m; u <= c.u0 + 5; u++)
            for (int w = -11; w <= 11; w++) {
                int x = c.X(u, w), z = c.Z(u, w);
                double e = c.e(x, z), d = c.flatDist(x, z);
                if (e < 0.22 || d < 3.2 || nearShaft(x, z, 7.4)) continue;
                double v = -Math.hypot(u - m, w + c.w0) - Math.abs(e - 0.32) * 12;
                if (v > best) { best = v; camp = new int[]{x, z}; }
            }
        disc(shaft, 4.6);
        disc(camp, 2.3);
    }

    // ─── Creusement : puits et galerie ───

    @Override
    void dig() {
        if (shaft != null) {
            int b = G - shaft[2] + 1;
            boolean wide = shaft[2] >= 6;
            for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) {
                double d = Math.hypot(dx, dz);
                int x = shaft[0] + dx, z = shaft[1] + dz, du = dx * c.ox + dz * c.oz, dw = dx * c.px + dz * c.pz;
                for (int y = b; y <= G; y++) {
                    boolean low = wide && y >= b + 2 && y <= b + 4;
                    double rad = low ? 3.5 + (c.noise3(x, y, z, 0.4, 61) - 0.5) : 2.3;
                    if (d > rad || low && du <= -3 && Math.abs(dw) <= 1) continue;   // l'échelle garde sa paroi
                    c.hall.add(CavePass.k3(x, y, z));
                    if (low && y == b + 2 && d > 2.3) bottom.add(new int[]{x, y, z});
                }
            }
        }
        // Galerie effondrée au bout de la voie
        int dx = c.px * s, dz = c.pz * s;
        int[] a = trail.get(trail.size() - 1);
        while (trail.size() > 8 && !c.hall.contains(CavePass.k3(a[0], F + 1, a[1]))) { trail.remove(trail.size() - 1); a = trail.get(trail.size() - 1); }
        int x = a[0], z = a[1], k = 0;
        while (k < 8 && c.hall.contains(CavePass.k3(x + dx, F + 1, z + dz))) { x += dx; z += dz; lay(x, z); k++; }
        gal = new int[]{x, z, dx, dz, 0};
        for (int i = 1; i <= 6; i++) {
            boolean ok = true;
            for (int w = -1; w <= 1; w++) for (int y = F; y <= F + 3; y++) if (!c.room(x + dx * i + Math.abs(dz) * w, y, z + dz * i + Math.abs(dx) * w)) ok = false;
            if (!ok) break;
            gal[4] = i;
            for (int w = -1; w <= 1; w++) for (int y = F; y <= F + 2; y++) c.hall.add(CavePass.k3(x + dx * i + Math.abs(dz) * w, y, z + dz * i + Math.abs(dx) * w));
            if (i <= 3) lay(x + dx * i, z + dz * i);
        }
    }

    // ─── Construction ───

    @Override
    void build() {
        supports();
        if (shaft != null) headframe();
        gallery();
        if (camp != null) corner();
        track();
        c.chest();
        walkway();
        veins();
        props();
        boulders(9);
        lights();
        c.drips(26);
        roots();
    }

    /** Étais du passage : poteaux dépareillés, poutre de travers, un cadre sur trois cassé. */
    private void supports() {
        int i = r.nextInt(3);
        for (int u : frames()) {
            boolean broken = i % 3 == 1;
            int bad = r.nextBoolean() ? 1 : -1;
            for (int d = -2; d <= 2; d += 4) {
                BlockState st = r.nextInt(3) == 0 ? bare(Direction.Axis.Y) : log(Direction.Axis.Y);
                int h = broken && d == 2 * bad ? 1 : 3;
                for (int y = 0; y < h; y++) c.full(c.TX(u, d), F + y, c.TZ(u, d), st);
                if (h == 1) c.full(c.TX(u, d), F + 1, c.TZ(u, d), slab(SlabType.BOTTOM));
            }
            for (int w = -2; w <= 2; w++) {
                if (broken && w * bad > 0) continue;
                c.full(c.TX(u, w), F + 3, c.TZ(u, w), r.nextInt(5) == 0 ? bare(aw()) : log(aw()));
            }
            if (!broken) for (int d = -1; d <= 1; d += 2) if (r.nextInt(3) > 0) c.full(c.TX(u, d), F + 2, c.TZ(u, d), stair(c.side(d), Half.TOP));   // jambes de force
            if (i % 2 == 0) lamp(c.TX(u, 0), F + 2, c.TZ(u, 0), 0);
            i++;
        }
    }

    private int sx(int du, int dw) { return shaft[0] + c.ox * du + c.px * dw; }

    private int sz(int du, int dw) { return shaft[1] + c.oz * du + c.pz * dw; }

    private boolean at(int du, int k, int dw, BlockState st) { return c.full(sx(du, dw), F + k, sz(du, dw), st); }

    /** Puits et chevalement : quatre jambes inclinées, moises, molette au sommet, benne au bout d'une chaîne. */
    private void headframe() {
        int D = shaft[2], b = G - D + 1;
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) if (Math.hypot(dx, dz) <= 2.3)
            for (int y = b; y <= b + 1; y++) { g.put(shaft[0] + dx, y, shaft[1] + dz, CavePass.b(Blocks.WATER)); c.used.add(CavePass.k3(shaft[0] + dx, y, shaft[1] + dz)); }
        for (int y = b + 2; y <= G; y++) c.hang(sx(-2, 0), y, sz(-2, 0), CavePass.b(Blocks.LADDER).setValue(LadderBlock.FACING, c.back().getOpposite()));
        // Cuvelage : cadres de bois dans le puits et margelle en planches
        for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) {
            double d = Math.hypot(dx, dz);
            int x = shaft[0] + dx, z = shaft[1] + dz;
            if (d > 2.3 && d <= 3.7 && c.cols.containsKey(FortressGen.xz(x, z))) g.put(x, G, z, d <= 3.3 && r.nextInt(6) > 0 ? c.plank() : c.rock(x, G, z));
        }
        // Barrière tout autour, ouverte du côté de l'échelle
        for (int du = -3; du <= 3; du++) for (int dw = -3; dw <= 3; dw++) {
            double d = Math.hypot(du, dw);
            if (d > 2.3 && d <= 3.4 && !(du == -3 && dw == 0)) post(sx(du, dw), F, sz(du, dw));
            if (du == -3 && dw == 0) c.used.add(CavePass.k3(sx(du, dw), F, sz(du, dw)));
        }
        // Jambes
        for (int du = -3; du <= 3; du += 6) for (int q = -1; q <= 1; q += 2) {
            for (int k = 0; k <= 3; k++) at(du, k, 3 * q, log(Direction.Axis.Y));
            for (int k = 3; k <= 6; k++) at(du, k, 2 * q, log(Direction.Axis.Y));
            for (int k = 6; k <= 9; k++) at(du, k, q, log(Direction.Axis.Y));
        }
        for (int q = -1; q <= 1; q += 2) for (int du = -2; du <= 2; du++) {
            at(du, 3, 3 * q, bare(au()));
            if (Math.abs(du) == 2) at(du, 2, 3 * q, stair(Direction.fromDelta(c.ox * Integer.signum(du), 0, c.oz * Integer.signum(du)), Half.TOP));
            at(du, 6, 2 * q, bare(au()));
        }
        for (int du = -3; du <= 3; du += 6) { at(du, 6, 0, bare(aw())); at(du, 6, -1, bare(aw())); at(du, 6, 1, bare(aw())); at(du, 9, 0, log(aw())); }
        boolean top = at(0, 9, 0, bare(au()));
        for (int du = -2; du <= 2; du++) if (du != 0) at(du, 9, 0, bare(au()));
        for (int q = -1; q <= 1; q += 2) for (int du = -2; du <= 2; du++) at(du, 9, q, slab(SlabType.BOTTOM));
        // Molette : une roue de bois dans l'axe de la poutre
        Direction fw = Direction.fromDelta(c.ox, 0, c.oz), bw = fw.getOpposite();
        if (top && c.free(sx(0, 0), F + 12, sz(0, 0)) && c.free(sx(1, 0), F + 12, sz(1, 0)) && c.free(sx(-1, 0), F + 12, sz(-1, 0))) {
            at(-1, 10, 0, stair(bw, Half.TOP)); at(0, 10, 0, slab(SlabType.DOUBLE)); at(1, 10, 0, stair(fw, Half.TOP));
            at(-1, 11, 0, c.plank()); at(0, 11, 0, CavePass.b(Blocks.IRON_BLOCK)); at(1, 11, 0, c.plank());
            at(-1, 12, 0, stair(fw, Half.BOTTOM)); at(0, 12, 0, slab(SlabType.DOUBLE)); at(1, 12, 0, stair(bw, Half.BOTTOM));
        }
        // Benne
        int down = D >= 6 ? 2 : 0;
        if (top) {
            for (int y = F + 8; y > G - down; y--) c.hang(sx(0, 0), y, sz(0, 0), CavePass.b(Blocks.CHAIN));
            c.full(sx(0, 0), G - down, sz(0, 0), CavePass.b(Blocks.CAULDRON));
        }
        for (int q = -1; q <= 1; q += 2) lamp(sx(q, 2 * q), F + 5, sz(q, 2 * q), 1);
        // Treuil à côté
        for (int q = -1; q <= 1; q += 2) {
            int[] a = {sx(q == 1 ? 2 : 0, 5 * -s), sz(q == 1 ? 2 : 0, 5 * -s)};
            if (floorAt(a[0], a[1]) == F) post(a[0], F, a[1]);
        }
        if (floorAt(sx(1, -5 * s), sz(1, -5 * s)) == F && c.full(sx(1, -5 * s), F, sz(1, -5 * s), bare(au())))
            c.hang(sx(1, -5 * s), F + 1, sz(1, -5 * s), CavePass.b(Blocks.GRINDSTONE).setValue(GrindstoneBlock.FACE, AttachFace.FLOOR).setValue(GrindstoneBlock.FACING, c.side(1)));
        // Fond du puits : une lanterne au sec
        for (int[] q : bottom) if (Math.hypot(q[0] - shaft[0], q[2] - shaft[1]) > 2.9 && c.solid(q[0], q[1] - 1, q[2]) && c.hang(q[0], q[1], q[2], lantern(false))) break;
    }

    /** Galerie bouchée par un éboulement : cadre d'entrée, poutres tombées, lumière qui passe entre les pierres. */
    private void gallery() {
        int dx = gal[2], dz = gal[3], px = Math.abs(dz), pz = Math.abs(dx), n = gal[4];
        Direction.Axis cross = px != 0 ? Direction.Axis.X : Direction.Axis.Z, along = px != 0 ? Direction.Axis.Z : Direction.Axis.X;
        for (int w = -2; w <= 2; w += 4) for (int y = 0; y < 3; y++) c.full(gal[0] + px * w, F + y, gal[1] + pz * w, log(Direction.Axis.Y));
        for (int w = -2; w <= 2; w++) c.full(gal[0] + px * w, F + 3, gal[1] + pz * w, log(cross));
        lamp(gal[0] + px, F + 2, gal[1] + pz, 0);
        for (int i = n; i >= 1; i--) for (int w = -1; w <= 1; w++) {
            double h = 3.4 - (n - i) * 1.05 + (c.hash(gal[0] + dx * i + px * w, 3, gal[1] + dz * i + pz * w) - 0.5) * 1.4;
            int x = gal[0] + dx * i + px * w, z = gal[1] + dz * i + pz * w;
            for (int y = 0; y < Math.min(3, (int) Math.floor(h)); y++) c.full(x, F + y, z, r.nextInt(7) == 0 ? log(r.nextBoolean() ? along : cross) : r.nextInt(3) == 0 ? c.rock(x, F + y, z) : c.rubble());
            if (h > 0.5 && h - Math.floor(h) > 0.5 && h < 3) c.full(x, F + (int) Math.floor(h), z, c.slab());
        }
        if (n >= 2) c.hang(gal[0] + dx * (n > 3 ? n - 2 : 1) + px, F + 2, gal[1] + dz * (n > 3 ? n - 2 : 1) + pz, CavePass.b(Blocks.COBWEB));
    }

    /** Coin des mineurs : table éclairée, tabourets, paillasse, établi et tonneau de pioches. */
    private void corner() {
        int x = camp[0], z = camp[1], ty = F;
        int cu = c.u(x, z), cw = c.w(x, z), t = cw > 0 ? 1 : -1;
        c.full(x, ty, z, slab(SlabType.TOP));
        c.full(c.X(cu + 1, cw), ty, c.Z(cu + 1, cw), slab(SlabType.TOP));
        c.hang(x, ty + 1, z, lantern(false));
        c.hang(c.X(cu + 1, cw), ty + 1, c.Z(cu + 1, cw), CavePass.b(Blocks.CANDLE).setValue(CandleBlock.CANDLES, 3).setValue(CandleBlock.LIT, true));
        c.full(c.X(cu, cw - t), ty, c.Z(cu, cw - t), stair(c.side(-t), Half.BOTTOM));
        c.full(c.X(cu + 2, cw), ty, c.Z(cu + 2, cw), stair(Direction.fromDelta(c.ox, 0, c.oz), Half.BOTTOM));
        // Contre la paroi : paillasse et caisses
        for (int k = 0; k <= 1; k++) {
            int bx = c.X(cu + k, cw + 2 * t), bz = c.Z(cu + k, cw + 2 * t), f = floorAt(bx, bz);
            if (f > 0 && c.full(bx, f, bz, k == 0 ? CavePass.b(Blocks.HAY_BLOCK) : slab(SlabType.BOTTOM)) && k == 0) c.hang(bx, f + 1, bz, CavePass.b(Blocks.GRAY_CARPET));
        }
        int[][] near = {{-1, 1}, {-1, 0}, {-2, 0}, {-2, 1}, {-1, 2}, {3, 1}, {2, 1}, {0, -2}, {-2, -1}};
        for (int[] o : near) {
            int bx = c.X(cu + o[0], cw + t * o[1]), bz = c.Z(cu + o[0], cw + t * o[1]), f = floorAt(bx, bz);
            if (f < 0 || onTrail(bx, bz)) continue;
            if (g.caveBarrel == null) { if (c.hang(bx, f, bz, CavePass.b(Blocks.BARREL).setValue(BarrelBlock.FACING, Direction.UP))) g.caveBarrel = new int[]{bx, f, bz}; }
            else { c.full(bx, f, bz, CavePass.b(Blocks.CRAFTING_TABLE)); break; }
        }
    }

    /** Rails usés le long de la courbe, wagonnet arrêté près de la galerie, charbon renversé. */
    private void track() {
        int cart = trail.size() - 4;
        for (int i = 0; i < trail.size(); i++) {
            int[] a = trail.get(i), p = i > 0 ? trail.get(i - 1) : null, n = i + 1 < trail.size() ? trail.get(i + 1) : null;
            BlockState under = g.getAny(a[0], G, a[1]);
            if (under == null || r.nextInt(100) >= 92 && i != cart) continue;
            if (i == cart && c.hang(a[0], F, a[1], CavePass.b(Blocks.CAULDRON))) {
                int k = 0;
                for (int[] d : CavePass.N4) {
                    int x = a[0] + d[0], z = a[1] + d[1];
                    if (!onTrail(x, z) && floorAt(x, z) == F && k++ < 2) c.full(x, F, z, k == 1 ? CavePass.b(Blocks.COAL_BLOCK) : CavePass.b(Blocks.COBBLED_DEEPSLATE_SLAB));
                }
                continue;
            }
            c.hang(a[0], F, a[1], CavePass.b(Blocks.RAIL).setValue(RailBlock.SHAPE, shape(a, p, n)));
        }
        if (g.caveBarrel == null)   // pas de coin des mineurs : le tonneau attend au bord de la voie
            for (int[] a : trail) for (int[] d : CavePass.N4) {
                int x = a[0] + 2 * d[0], z = a[1] + 2 * d[1];
                if (g.caveBarrel == null && !onTrail(x, z) && floorAt(x, z) == F && c.hang(x, F, z, CavePass.b(Blocks.BARREL).setValue(BarrelBlock.FACING, Direction.UP))) g.caveBarrel = new int[]{x, F, z};
            }
    }

    private static RailShape shape(int[] a, int[] p, int[] n) {
        boolean no = false, so = false, ea = false, we = false;
        for (int[] o : new int[][]{p, n}) {
            if (o == null) continue;
            if (o[1] < a[1]) no = true; else if (o[1] > a[1]) so = true; else if (o[0] > a[0]) ea = true; else we = true;
        }
        if (no && ea) return RailShape.NORTH_EAST;
        if (no && we) return RailShape.NORTH_WEST;
        if (so && ea) return RailShape.SOUTH_EAST;
        if (so && we) return RailShape.SOUTH_WEST;
        return no || so ? RailShape.NORTH_SOUTH : RailShape.EAST_WEST;
    }

    /** Passerelle de planches le long de la paroi, à trois blocs du sol ; on y monte par une échelle. */
    private void walkway() {
        final int py = F + 3;
        // Distance à la paroi, à hauteur de tête sur la passerelle
        Map<Long, Integer> dist = new HashMap<>();
        List<int[]> layer = new ArrayList<>();
        for (int[] a : c.cols.values()) if (c.hall.contains(CavePass.k3(a[0], py + 1, a[1])) && c.hall.contains(CavePass.k3(a[0], py + 2, a[1]))) layer.add(a);
        Set<Long> open = new HashSet<>();
        for (int[] a : layer) open.add(FortressGen.xz(a[0], a[1]));
        for (int d = 1; d <= 3; d++) for (int[] a : layer) {
            long k = FortressGen.xz(a[0], a[1]);
            if (dist.containsKey(k)) continue;
            for (int[] o : CavePass.N4) {
                long q = FortressGen.xz(a[0] + o[0], a[1] + o[1]);
                if (d == 1 ? !open.contains(q) : dist.getOrDefault(q, 99) == d - 1) { dist.put(k, d); break; }
            }
        }
        // Arc du fond, du côté opposé à la galerie
        int[] best = null;
        for (int from = 0; from < 24; from++) {
            Set<Long> cells = new HashSet<>();
            for (int[] a : layer) {
                long k = FortressGen.xz(a[0], a[1]);
                double an = Math.atan2(-s * c.w(a), c.u(a) - c.u0) / Math.PI * 12;   // 0 = au fond, positif = côté opposé à la galerie
                double q = ((an - (from - 12)) % 24 + 24) % 24;
                if (q <= 8 && dist.getOrDefault(k, 9) <= 2 && !nearShaft(a[0], a[1], 4.4) && c.free(a[0], py, a[1]) && c.free(a[0], py + 1, a[1]) && c.free(a[0], py + 2, a[1]) && !entry(a)) cells.add(k);
            }
            Set<Long> big = largest(cells);
            int v = Math.min(34, big.size()) * 4 - Math.abs(from - 12);
            if (best == null || v > best[0]) { best = new int[]{v}; deck.clear(); deck.addAll(big); }
        }
        if (deck.size() < 9) { deck.clear(); return; }
        List<int[]> d = new ArrayList<>();
        for (long k : deck) d.add(new int[]{(int) (k >> 32), (int) k});
        d.sort((a, b) -> a[0] != b[0] ? Integer.compare(a[0], b[0]) : Integer.compare(a[1], b[1]));
        // Échelle : au bord, contre un poteau, posée sur un sol dégagé
        int[] lad = null;
        double lv = -99;
        for (int[] a : d) for (int[] o : CavePass.N4) {
            int x = a[0] + o[0], z = a[1] + o[1];
            if (deck.contains(FortressGen.xz(x, z)) || onTrail(x, z)) continue;
            int f = floorAt(x, z), fa = floorAt(a[0], a[1]);
            if (f < 0 || f > F + 1 || fa < 0 || fa > py) continue;
            boolean ok = !nearShaft(x, z, 4);
            for (int y = f; y <= py + 2; y++) if (!c.free(x, y, z)) ok = false;
            for (int y = fa; y < py; y++) if (!c.free(a[0], y, a[1])) ok = false;
            int fx = floorAt(x + o[0], z + o[1]);
            if (!ok || fx < 0 || Math.abs(fx - f) > 1 || !c.free(x + o[0], fx, z + o[1]) || !c.free(x + o[0], fx + 1, z + o[1])) continue;
            double v = -Math.abs(c.u(x, z) - c.u0) + (f == F ? 2 : 0);
            if (v > lv) { lv = v; lad = new int[]{x, z, f, a[0], a[1], fa, o[0], o[1]}; }
        }
        if (lad == null) { deck.clear(); return; }
        for (int y = lad[5]; y <= py; y++) c.full(lad[3], y, lad[4], y == py ? c.plank() : log(Direction.Axis.Y));
        for (int y = lad[2]; y <= py; y++) c.hang(lad[0], y, lad[1], CavePass.b(Blocks.LADDER).setValue(LadderBlock.FACING, Direction.fromDelta(lad[6], 0, lad[7])));
        for (int y = 1; y <= 2; y++) c.used.add(CavePass.k3(lad[0], py + y, lad[1]));
        c.used.add(CavePass.k3(lad[0] + lad[6], floorAt(lad[0] + lad[6], lad[1] + lad[7]), lad[1] + lad[7]));
        // Planches, poteaux, garde-corps
        int n = 0;
        for (int[] a : d) {
            long k = FortressGen.xz(a[0], a[1]);
            int far = dist.get(k);
            boolean hole = far == 2 && r.nextInt(12) == 0 && Math.abs(a[0] - lad[3]) + Math.abs(a[1] - lad[4]) > 2;
            if (!hole) c.full(a[0], py, a[1], r.nextInt(4) == 0 ? c.plank() : slab(SlabType.TOP));
            if (far != 2 || hole) continue;
            boolean edge = false;
            for (int[] o : CavePass.N4) { long q = FortressGen.xz(a[0] + o[0], a[1] + o[1]); if (open.contains(q) && !deck.contains(q)) edge = true; }
            boolean ladder = a[0] == lad[3] && a[1] == lad[4];
            if (edge && !ladder && r.nextInt(7) > 0 && Math.abs(a[0] - lad[3]) + Math.abs(a[1] - lad[4]) > 1) post(a[0], py + 1, a[1]);
            if (edge && !ladder && n++ % 4 == 0) {
                int f = floorAt(a[0], a[1]);
                if (f > 0) for (int y = f; y < py; y++) post(a[0], y, a[1]);
            }
        }
        // Lanterne pendue sous la voûte et caisse au bout
        int[] end = null;
        for (int[] a : d) if (dist.get(FortressGen.xz(a[0], a[1])) == 1 && (end == null || Math.hypot(a[0] - lad[0], a[1] - lad[1]) > Math.hypot(end[0] - lad[0], end[1] - lad[1]))) end = a;
        if (end != null) c.hang(end[0], py + 1, end[1], lantern(false));
        high = end;
        ladder = lad;
    }

    private int[] high, ladder;

    /** Devant l'entrée du passage : rien ne doit gêner. */
    private boolean entry(int[] a) { return c.u(a) <= c.mouth() + 2 && Math.abs(c.w(a) + c.w0) <= 3; }

    // ─── Filons ───

    /** Six filons de 2 ou 3 minerais, sur des traînées claires qui montent en biais dans la paroi : un au fond du puits, un le long de la passerelle, le reste au sol. */
    private void veins() {
        boolean deep = "nether".equals(c.theme) || "rift".equals(c.theme) || "frost".equals(c.theme);
        BlockState iron = CavePass.b(deep ? Blocks.DEEPSLATE_IRON_ORE : Blocks.IRON_ORE), gold = CavePass.b("nether".equals(c.theme) ? Blocks.NETHER_GOLD_ORE : deep ? Blocks.DEEPSLATE_GOLD_ORE : Blocks.GOLD_ORE),
                emerald = CavePass.b(deep ? Blocks.DEEPSLATE_EMERALD_ORE : Blocks.EMERALD_ORE), diamond = CavePass.b(deep ? Blocks.DEEPSLATE_DIAMOND_ORE : Blocks.DIAMOND_ORE);
        List<int[]> ground = new ArrayList<>(), up = new ArrayList<>(), low = new ArrayList<>();   // places où l'on se tient {x, pieds, z}
        for (int[] a : c.shuffled()) if (c.nearWall(a) && a[4] <= 2 && c.free(a[0], c.ft(a), a[1]) && c.free(a[0], c.ft(a) + 1, a[1]) && !nearShaft(a[0], a[1], 3)) ground.add(new int[]{a[0], c.ft(a), a[1]});
        for (int[] a : c.shuffled()) if (deck.contains(FortressGen.xz(a[0], a[1])) && c.free(a[0], F + 4, a[1]) && ladder != null && Math.hypot(a[0] - ladder[0], a[1] - ladder[1]) > 4) up.add(new int[]{a[0], F + 4, a[1]});
        for (int[] q : bottom) if (c.free(q[0], q[1], q[2])) low.add(q);
        List<int[]> starts = new ArrayList<>();
        if (!vein(low, diamond, 2, starts)) vein(ground, diamond, 2, starts);
        if (!vein(up, emerald, 3, starts)) vein(ground, emerald, 3, starts);
        for (BlockState o : new BlockState[]{iron, gold, iron, gold}) vein(ground, o, 3, starts);
        BlockState[] more = {iron, gold};
        for (int i = 0; i < 4 && g.caveOres.size() < 12; i++) vein(ground, more[i % 2], 3, starts);
    }

    private boolean vein(List<int[]> from, BlockState ore, int size, List<int[]> starts) {
        for (double gap : new double[]{6.5, 4}) for (int[] p : from) {
            boolean close = false;
            for (int[] q : starts) if (Math.abs(q[1] - p[1]) < 4 && Math.hypot(q[0] - p[0], q[2] - p[2]) < gap) close = true;
            if (close) continue;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                Direction t = r.nextBoolean() ? d.getClockWise() : d.getCounterClockWise();
                List<int[]> seen = new ArrayList<>();
                // cases de paroi visibles autour de cette place, dans l'ordre d'une diagonale
                for (int i = -5; i <= 5; i++) for (int y = -2; y <= 5; y++) for (int n = -1; n <= 3; n++) {
                    int x = p[0] + d.getStepX() * n + t.getStepX() * i, yy = p[1] + 1 + y, z = p[2] + d.getStepZ() * n + t.getStepZ() * i;
                    if (Math.abs(y - i * 0.7) > 0.55 || !c.solid(x, yy, z) || !c.free(x - d.getStepX(), yy, z - d.getStepZ()) || !stone(x, yy, z)) continue;
                    seen.add(new int[]{x, yy, z, i, y});
                }
                List<int[]> ores = new ArrayList<>();
                for (int[] q : seen) if (ores.size() < size && Math.abs(q[3]) <= 2 && q[1] >= p[1] && q[1] <= p[1] + 3 && Math.abs(q[0] - p[0]) + Math.abs(q[2] - p[2]) <= 3 && !near(q)) ores.add(q);
                if (ores.size() < Math.min(size, 2)) continue;
                BlockState band = CavePass.b(switch (c.theme) {
                    case "nether" -> Blocks.MAGMA_BLOCK;
                    case "desert" -> Blocks.GRANITE;
                    case "rift" -> Blocks.PURPUR_BLOCK;
                    default -> Blocks.DIORITE;
                });
                for (int[] q : seen) if (c.hash(q[0], q[1], q[2]) < 0.7 && !c.inside.contains(CavePass.k3(q[0], q[1] + 1, q[2]))) g.put(q[0], q[1], q[2], band);
                for (int[] q : ores) if (g.caveOres.size() < 14) { g.put(q[0], q[1], q[2], ore); g.caveOres.add(new int[]{q[0], q[1], q[2]}); }
                starts.add(p);
                return true;
            }
        }
        return false;
    }

    /** Roche naturelle de la grotte (ni bois, ni mur du château, ni minerai). */
    private boolean stone(int x, int y, int z) {
        for (int[] o : g.caveOres) if (o[0] == x && o[1] == y && o[2] == z) return false;
        return y < G || y > G && c.u(x, z) > c.edge + 1;
    }

    private boolean near(int[] q) { for (int[] o : g.caveOres) if (Math.abs(o[0] - q[0]) + Math.abs(o[1] - q[1]) + Math.abs(o[2] - q[2]) == 0) return true; return false; }

    // ─── Détails ───

    /** Boisages contre les parois : deux poteaux, une traverse, des planches derrière. */
    private void props() {
        int n = 0;
        List<int[]> done = new ArrayList<>();
        for (int[] a : c.shuffled()) {
            if (n >= 5) break;
            int f = c.ft(a);
            if (!c.nearWall(a) || a[4] > 1 || a[2] - a[4] < 4 || a[2] - a[4] > 7 || deck.contains(FortressGen.xz(a[0], a[1])) || c.isFlat(a[0], a[1]) || !c.free(a[0], f, a[1]) || entry(a)) continue;
            boolean close = false;
            for (int[] q : done) if (Math.hypot(q[0] - a[0], q[1] - a[1]) < 5) close = true;
            for (int[] q : g.caveOres) if (Math.hypot(q[0] - a[0], q[2] - a[1]) < 2.6) close = true;
            if (close) continue;
            int top = G + a[2];
            for (int y = f; y <= top; y++) c.full(a[0], y, a[1], n % 2 == 0 ? bare(Direction.Axis.Y) : log(Direction.Axis.Y));
            for (Direction d : Direction.Plane.HORIZONTAL) if (r.nextBoolean()) c.full(a[0] + d.getStepX(), top, a[1] + d.getStepZ(), stair(d.getOpposite(), Half.TOP));
            done.add(a);
            n++;
        }
    }

    /** Pas devant un minerai, le coffre, le tonneau ou l'échelle. */
    @Override
    boolean clear(int x, int z, double more) {
        for (int[] q : g.caveOres) if (Math.hypot(q[0] - x, q[2] - z) < 2.3 + more) return false;
        for (int[] q : new int[][]{g.caveChest, g.caveBarrel}) if (q != null && Math.hypot(q[0] - x, q[2] - z) < 2 + more) return false;
        return ladder == null || Math.hypot(ladder[0] - x, ladder[1] - z) >= 2 + more;
    }

    /** Lanternes au bout de longues chaînes, au-dessus de la voie et du coffre. */
    private void lights() {
        List<int[]> done = new ArrayList<>();
        List<int[]> all = c.shuffled();
        all.sort((a, b) -> Boolean.compare(!c.isFlat(a[0], a[1]), !c.isFlat(b[0], b[1])));
        for (int[] a : all) {
            if (done.size() >= 9) break;
            int top = G + a[2], room = a[2] - a[4];
            if (room < 6 || nearShaft(a[0], a[1], 4.5)) continue;
            boolean close = false;
            for (int[] q : done) if (Math.hypot(q[0] - a[0], q[1] - a[1]) < 5.5) close = true;
            if (close || !c.solid(a[0], top + 1, a[1])) continue;
            if (lamp(a[0], top, a[1], Math.max(1, room - 4 - r.nextInt(2)))) done.add(a);
        }
        if ("nether".equals(c.theme) || "rift".equals(c.theme)) {   // roche sombre : lueurs dans la voûte
            int n = 0;
            for (int[] a : c.shuffled()) {
                int top = G + a[2] + 1;
                if (n >= 16) break;
                if (a[2] - a[4] < 5 || !c.solid(a[0], top, a[1]) || !c.free(a[0], top - 1, a[1])) continue;
                g.put(a[0], top, a[1], CavePass.b("nether".equals(c.theme) ? n % 2 == 0 ? Blocks.SHROOMLIGHT : Blocks.MAGMA_BLOCK : n % 2 == 0 ? Blocks.CRYING_OBSIDIAN : Blocks.SEA_LANTERN));
                n++;
            }
        }
        if (g.caveChest != null) for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            int x = g.caveChest[0] + d[0], z = g.caveChest[2] + d[1], f = floorAt(x, z);
            if (f == g.caveChest[1] && c.solid(x, f - 1, z) && c.hang(x, f, z, lantern(false))) break;
        }
    }

    /** Racines, toiles et champignons : la mine est abandonnée depuis longtemps. */
    private void roots() {
        boolean hot = "nether".equals(c.theme) || "rift".equals(c.theme);
        int n = 0;
        for (int[] a : c.shuffled()) {
            if (n >= 26) break;
            int top = G + a[2];
            if (!c.solid(a[0], top + 1, a[1]) || !c.free(a[0], top, a[1])) continue;
            if (n < 10) { if (a[2] - a[4] < 7 && c.nearWall(a)) { c.hang(a[0], top, a[1], CavePass.b(Blocks.COBWEB)); n++; } else if (r.nextInt(6) == 0) n++; }
            else { if (!hot) c.hang(a[0], top, a[1], CavePass.b(Blocks.HANGING_ROOTS)); n++; }
        }
        n = 0;
        for (int[] a : c.shuffled()) {
            if (n >= 9) break;
            BlockState u = g.getAny(a[0], c.ft(a) - 1, a[1]);
            if (c.isFlat(a[0], a[1]) || u == null || !u.isSolidRender(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) continue;
            if ("ruins".equals(c.theme)) c.hang(a[0], c.ft(a), a[1], CavePass.b(Blocks.MOSS_CARPET));
            else if ("nether".equals(c.theme)) { if (!u.is(Blocks.SOUL_SOIL)) continue; c.hang(a[0], c.ft(a), a[1], CavePass.b(Blocks.CRIMSON_ROOTS)); }
            else if ("frost".equals(c.theme)) c.hang(a[0], c.ft(a), a[1], CavePass.b(Blocks.SNOW));
            else if (n % 2 == 0) c.hang(a[0], c.ft(a), a[1], CavePass.b(Blocks.STONE_BUTTON).setValue(ButtonBlock.FACE, AttachFace.FLOOR));
            n++;
        }
    }
}
