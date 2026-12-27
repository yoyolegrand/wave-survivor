package com.wavesurvivor.horde.conquest.gen;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 2.4 — GROTTE DE PÊCHE (coque dans {@link CavePass}). Un lac profond nourri par une cascade ; une cabane de pêcheur sur pilotis au bord de
 * l'eau, un ponton tordu, une barque échouée, des filets qui sèchent, un îlot. Le coffre est au fond, dans l'épave d'un petit bateau.
 */
final class CaveLake extends CaveRoom {

    private int s;
    /** Profondeur voulue de chaque case d'eau. */
    private final Map<Long, Integer> water = new HashMap<>();
    private int[] centre, hut, islet, deep;
    private final List<int[]> jetty = new ArrayList<>();

    CaveLake(CavePass c) { super(c, 0x1A4E5L); }

    @Override
    boolean busy(double x, double z, double d) { return from(hut, x, z) < d - 1; }

    @Override
    boolean clear(int x, int z, double more) { return super.clear(x, z, more) && !wet(x, z) && trailDist(x, z) > 1.5 + more && from(hut, x, z) > 4 + more; }

    // ─── Plan ───

    @Override
    void plan() {
        s = c.lobes[1][1] > 0 ? 1 : -1;
        int m = c.mouth(), hu = (int) Math.round(c.lobes[1][0]);
        double best = 99;
        for (int u = hu - 2; u <= hu + 4; u++) for (int w = 5; w <= 10; w++) {   // cabane : dans la bosse du côté le plus large
            int x = c.X(u, w * s), z = c.Z(u, w * s), low = 9;
            double e = 9;
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) { e = Math.min(e, c.e(x + dx, z + dz)); low = Math.min(low, head(x + dx, z + dz)); }
            double v = Math.abs(u - hu - 1) * 0.3 + Math.abs(w - 7) * 0.5 - Math.min(0.2, e) * 14 - low * 0.8;
            if (v < best && low >= 5) { best = v; hut = new int[]{x, z}; }
        }
        for (int u = 3; u <= m + 1; u++) lay(c.TX(u, 0), c.TZ(u, 0));
        if (hut != null) curve(m + 1, -c.w0, Math.max(m + 2, c.u(hut) - 4), c.w(hut), 0);
        else curve(m + 1, -c.w0, c.u0 - 5, 0, 0);
        flatten(trail);
        disc(hut, 3.6);
        // Lac : un grand bassin et une anse sous la cabane
        centre = new int[]{c.X(c.u0 + 2, -s), c.Z(c.u0 + 2, -s)};
        for (int u = c.u0 - 8; u <= c.u0 + 13; u++) for (int w = -13; w <= 13; w++) {
            int x = c.X(u, w), z = c.Z(u, w);
            double e = c.e(x, z), o = (IslandShaper.noise(x * 0.3, z * 0.3, c.seed + 91) - 0.5) * 0.5;
            double q = Math.max(1 - from(centre, x, z) / 6.8, hut == null ? -1 : 0.55 * (1 - Math.hypot(u - c.u(hut) - 1, w - c.w(hut) + 3 * s) / 3.6)) + o * 0.5;
            if (q <= 0 || e < 0.04 || trailDist(x, z) < 2.1) continue;
            int d = Math.min(Math.min(6, 1 + (int) (q * 8)), g.mountainShaper.depth(x, z) - 4);
            if (d >= 1) water.put(FortressGen.xz(x, z), d);
        }
        // Îlot, du côté opposé à la cabane
        best = -99;
        for (long k : water.keySet()) {
            int x = (int) (k >> 32), z = (int) k;
            double d = from(centre, x, z), v = -Math.abs(d - 4.2) * 2 - c.w(x, z) * s * 0.4 + (c.u(x, z) - c.u0) * 0.2 + c.hash(x, 1, z) * 0.1;
            if (v > best) { best = v; islet = new int[]{x, z}; }
        }
        water.keySet().removeIf(k -> from(islet, (int) (k >> 32), (int) (long) k) < 1.5);
        for (long k : water.keySet()) c.flat.add(k);
        for (long k : List.copyOf(water.keySet())) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            int x = (int) (k >> 32) + dx, z = (int) k + dz;
            if (c.e(x, z) > 0) c.flat.add(FortressGen.xz(x, z));
        }
        disc(islet, 1.6);
        // Ponton : de l'allée vers le milieu du lac
        int[] from = trail.get(0);
        for (int[] a : trail) if (c.u(a) > m && from(centre, a[0], a[1]) < from(centre, from[0], from[1])) from = a;
        double au = c.u(from), aw = c.w(from), bu = c.u0 + 1, bw = 0.6 * s, bend = (r.nextBoolean() ? 1 : -1) * 1.1;
        for (int i = 0; i <= 20; i++) {
            double t = i / 20.0, len = Math.max(1, Math.hypot(bu - au, bw - aw)), off = bend * Math.sin(t * Math.PI * 1.6);
            int uu = (int) Math.round(au + (bu - au) * t - (bw - aw) / len * off), ww = (int) Math.round(aw + (bw - aw) * t + (bu - au) / len * off);
            lay(jetty, c.X(uu, ww), c.Z(uu, ww));
        }
    }

    @Override
    BlockState ground(int[] a, double n) {
        double near = 99;
        for (long k : water.keySet()) near = Math.min(near, Math.hypot((int) (k >> 32) - a[0], (int) k - a[1]));
        boolean isle = from(islet, a[0], a[1]) < 2;
        if (isle) return CavePass.b("rift".equals(c.theme) ? Blocks.WARPED_NYLIUM : Blocks.MOSS_BLOCK);
        if (near + (IslandShaper.noise(a[0] * 0.4, a[1] * 0.4, c.seed + 94) - 0.5) * 2 < 2.8 && a[4] <= 1) {
            boolean clay = IslandShaper.noise(a[0] * 0.3, a[1] * 0.3, c.seed + 92) > 0.6;
            return CavePass.b(switch (c.theme) {
                case "frost" -> clay ? Blocks.SNOW_BLOCK : Blocks.GRAVEL;
                case "rift" -> clay ? Blocks.GRAVEL : Blocks.END_STONE;
                case "ruins" -> clay ? Blocks.MOSS_BLOCK : Blocks.MUD;
                case "desert" -> clay ? Blocks.SMOOTH_SANDSTONE : Blocks.SAND;
                default -> clay ? Blocks.GRAVEL : Blocks.SAND;
            });
        }
        return null;
    }

    // ─── Construction ───

    @Override
    void build() {
        basin();
        wreck();
        if (hut != null) hut();
        jetty();
        islet();
        boat();
        nets();
        fallWater();
        bottom();
        boulders(7);
        lanterns(5, 6.5, 4);
        lichen(34);
        c.drips(30);
        shore();
    }

    private void basin() {
        List<Map.Entry<Long, Integer>> l = new ArrayList<>(water.entrySet());
        l.sort((a, b) -> Long.compare(a.getKey(), b.getKey()));
        for (var en : l) {
            int x = (int) (en.getKey() >> 32), z = (int) (long) en.getKey();
            if (!pond(x, z, en.getValue(), Blocks.WATER)) continue;
            double q = en.getValue() * 10 - from(centre, x, z);
            if (deep == null || q > deep[3]) deep = new int[]{x, z, en.getValue(), (int) q};
        }
        seal();
        for (var en : l) {
            int x = (int) (en.getKey() >> 32), z = (int) (long) en.getKey();
            if (wet(x, z)) g.put(x, G - en.getValue(), z, CavePass.b(IslandShaper.noise(x * 0.35, z * 0.35, c.seed + 93) < 0.45 ? Blocks.CLAY : c.hash(x, 3, z) < 0.25 ? Blocks.PRISMARINE : "desert".equals(c.theme) ? Blocks.SMOOTH_SANDSTONE : "rift".equals(c.theme) ? Blocks.END_STONE : Blocks.STONE));
        }
    }

    private int depth(int x, int z) { return wet(x, z) ? water.getOrDefault(FortressGen.xz(x, z), 0) : 0; }

    /** Épave au plus profond : quille, membrures, mât brisé qui sort de l'eau ; le coffre est dedans. */
    private void wreck() {
        if (deep == null) { c.chest(); return; }
        int x0 = deep[0], z0 = deep[1], by = G - deep[2] + 1;
        g.caveChest = new int[]{x0, by, z0};
        water(x0, by, z0, CavePass.b(Blocks.CHEST).setValue(ChestBlock.FACING, c.back()).setValue(BlockStateProperties.WATERLOGGED, true));
        for (int i = -3; i <= 3; i++) {
            int x = x0 + c.px * i, z = z0 + c.pz * i;
            if (i != 0 && Math.abs(i) != 1) sunk(x, by, z, i == 3 || i == -3 ? stair(c.side(i > 0 ? 1 : -1), Half.BOTTOM) : slab(SlabType.BOTTOM));
            for (int q = -1; q <= 1; q += 2) {
                int rx = x + c.ox * 2 * q, rz = z + c.oz * 2 * q;
                if (Math.abs(i) > 2 || i == 0 && q < 0) continue;   // trou dans la coque, du côté de l'entrée
                sunk(rx, by, rz, i % 2 == 0 ? log(Direction.Axis.Y) : r.nextInt(3) == 0 ? slab(SlabType.BOTTOM) : c.plank());
                if (i % 2 == 0 && by + 1 < G) sunk(rx, by + 1, rz, fence());
            }
        }
        int mx = x0 + 2 * c.px * s, mz = z0 + 2 * c.pz * s;
        for (int y = by; y <= F + 1; y++) {
            if (y <= G) sunk(mx, y, mz, log(Direction.Axis.Y));
            else if (wet(mx, mz) && g.emptyAny(mx, y, mz)) { g.put(mx, y, mz, y == F ? log(Direction.Axis.Y) : fence()); c.used.add(CavePass.k3(mx, y, mz)); }
        }
    }

    /** Cabane sur pilotis : plancher surélevé, murs de planches disjointes, toit à deux pans, lanterne sous l'auvent. */
    private void hut() {
        int hu = c.u(hut), hw = c.w(hut);
        for (int du = -2; du <= 2; du++) for (int dw = -2; dw <= 2; dw++) {
            int x = c.X(hu + du, hw + dw), z = c.Z(hu + du, hw + dw);
            boolean corner = Math.abs(du) == 2 && Math.abs(dw) == 2;
            if (corner && wet(x, z)) for (int y = G; y > G - depth(x, z); y--) sunk(x, y, z, log(Direction.Axis.Y));
            put(x, F, z, corner ? log(Direction.Axis.Y) : c.hash(x, F, z) < 0.15 ? slab(SlabType.TOP) : c.plank());
        }
        for (int du = -2; du <= 2; du++) for (int dw = -2; dw <= 2; dw++) {
            boolean a = Math.abs(du) == 2, b = Math.abs(dw) == 2;
            if (!a && !b) continue;
            for (int k = 1; k <= 3; k++) {
                if (a && b) { set(hu + du, k, hw + dw, log(Direction.Axis.Y)); continue; }
                if (du == -2 && dw == 0 && k < 3) { c.used.add(CavePass.k3(c.X(hu + du, hw + dw), F + k, c.Z(hu + du, hw + dw))); continue; }   // porte
                if (k == 2 && (du == 0 || dw == 0)) {   // fenêtres
                    int x = c.X(hu + du, hw + dw), z = c.Z(hu + du, hw + dw);
                    if (c.full(x, F + k, z, fence())) g.connectables.add(new int[]{x, F + k, z});
                    continue;
                }
                set(hu + du, k, hw + dw, k == 3 ? bare(a ? aw() : au()) : c.hash(du + 9, k, dw + 9) < 0.2 ? bare(Direction.Axis.Y) : c.plank());
            }
        }
        // Toit à deux pans, faîtage dans l'axe de l'allée, une planche manquante
        Block roof = pick(Blocks.SPRUCE_STAIRS, Blocks.DARK_OAK_STAIRS, Blocks.CRIMSON_STAIRS, Blocks.DARK_OAK_STAIRS, Blocks.CRIMSON_STAIRS, Blocks.SPRUCE_STAIRS), ridge = pick(Blocks.SPRUCE_SLAB, Blocks.DARK_OAK_SLAB, Blocks.CRIMSON_SLAB, Blocks.DARK_OAK_SLAB, Blocks.CRIMSON_SLAB, Blocks.SPRUCE_SLAB);
        for (int du = -3; du <= 3; du++) for (int q = -1; q <= 1; q += 2) {
            for (int i = 0; i <= 2; i++) if (c.hash(du + 5, i, q + 5) > 0.08) set(hu + du, 3 + i, hw + (3 - i) * q, roof.defaultBlockState().setValue(StairBlock.FACING, c.side(-q)));
            if (Math.abs(du) == 2) set(hu + du, 4, hw + q, c.plank());
        }
        for (int du = -3; du <= 3; du++) { set(hu + du, 6, hw, CavePass.b(ridge)); if (Math.abs(du) == 2) { set(hu + du, 4, hw, c.plank()); set(hu + du, 5, hw, c.plank()); } }
        // Marches, lanterne, intérieur
        set(hu - 3, 0, hw, stair(fwd(), Half.BOTTOM));
        for (int k = 1; k <= 2; k++) c.used.add(CavePass.k3(c.X(hu - 3, hw), F + k, c.Z(hu - 3, hw)));
        for (int y = F + 5; y >= F + 4; y--) if (c.free(c.X(hu, hw), y, c.Z(hu, hw))) { hung(hu, y - F, hw, y == F + 5 ? CavePass.b(Blocks.CHAIN) : lantern(true)); }
        set(hu + 1, 1, hw - s, CavePass.b(Blocks.COMPOSTER));
        hung(hu + 1, 1, hw, CavePass.b(Blocks.CAULDRON));
        set(hu + 1, 1, hw + s, CavePass.b(Blocks.CRAFTING_TABLE));
        hung(hu + 1, 2, hw + s, CavePass.b(Blocks.CANDLE).setValue(CandleBlock.CANDLES, 2).setValue(CandleBlock.LIT, true));
        set(hu - 1, 1, hw + s, CavePass.b(Blocks.HAY_BLOCK));
        for (int d = -1; d <= 1; d++) hung(hu + d, 1, hw, CavePass.b(Blocks.CYAN_CARPET));
    }

    /** Pose par-dessus l'eau : la case au ras du lac est réservée, on la prend quand même. */
    private boolean put(int x, int y, int z, BlockState st) {
        if (!c.inside.contains(CavePass.k3(x, y, z)) || !g.emptyAny(x, y, z)) return false;
        g.put(x, y, z, st);
        c.used.add(CavePass.k3(x, y, z));
        return true;
    }

    /** Ponton tordu : planches irrégulières sur des pieux, lanterne au bout. */
    private void jetty() {
        int n = 0;
        int[] end = null;
        for (int i = 0; i < jetty.size(); i++) {
            int[] a = jetty.get(i), p = jetty.get(Math.max(0, i - 1)), q = jetty.get(Math.min(jetty.size() - 1, i + 1));
            boolean x = Math.abs(q[0] - p[0]) >= Math.abs(q[1] - p[1]);
            boolean over = wet(a[0], a[1]);
            if (!over && !wet(q[0], q[1])) continue;
            if (put(a[0], F, a[1], slab(SlabType.BOTTOM))) end = a;
            int bx = a[0] + (x ? 0 : 1), bz = a[1] + (x ? 1 : 0);
            if (c.hash(bx, 5, bz) > 0.14 && wet(bx, bz)) put(bx, F, bz, slab(SlabType.BOTTOM));
            if (n++ % 3 == 1) for (int o = -1; o <= 2; o += 3) {   // pieux de chaque côté
                int fx = a[0] + (x ? 0 : o), fz = a[1] + (x ? o : 0);
                if (!wet(fx, fz)) continue;
                for (int y = G; y > G - depth(fx, fz); y--) { sunk(fx, y, fz, fence()); g.connectables.add(new int[]{fx, y, fz}); }
                if (put(fx, F, fz, fence())) g.connectables.add(new int[]{fx, F, fz});
            }
        }
        if (end == null) return;
        for (int[] d : CavePass.N4) {
            int x = end[0] + d[0], z = end[1] + d[1];
            if (!wet(x, z) || !g.emptyAny(x, F, z)) continue;
            for (int y = G; y > G - depth(x, z); y--) if (g.getAny(x, y, z).is(Blocks.WATER)) { sunk(x, y, z, fence()); g.connectables.add(new int[]{x, y, z}); }
            put(x, F, z, fence());
            g.connectables.add(new int[]{x, F, z});
            c.hang(x, F + 1, z, lantern(false));
            break;
        }
    }

    /** Îlot : un petit arbre tordu et une bougie. */
    private void islet() {
        if (islet == null || floorAt(islet[0], islet[1]) != F) return;
        boolean rift = "rift".equals(c.theme);
        BlockState l = CavePass.b(pick(Blocks.AZALEA_LEAVES, Blocks.SPRUCE_LEAVES, Blocks.NETHER_WART_BLOCK, Blocks.ACACIA_LEAVES, Blocks.WARPED_WART_BLOCK, Blocks.FLOWERING_AZALEA_LEAVES));
        if (l.hasProperty(LeavesBlock.PERSISTENT)) l = l.setValue(LeavesBlock.PERSISTENT, true);
        for (int k = 0; k < 3; k++) c.full(islet[0], F + k, islet[1], log(Direction.Axis.Y));
        int tx = islet[0] + c.px * -s, tz = islet[1] + c.pz * -s;
        c.full(tx, F + 2, tz, log(aw())); c.full(tx, F + 3, tz, log(Direction.Axis.Y));
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) for (int k = 3; k <= 5; k++)
            if (Math.sqrt(dx * dx + dz * dz + (k - 4) * (k - 4) * 1.6) + c.hash(tx + dx, k, tz + dz) * 0.8 < 2.3) c.full(tx + dx, F + k, tz + dz, l);
        for (int[] d : CavePass.N4) {
            int x = islet[0] + d[0], z = islet[1] + d[1];
            if (floorAt(x, z) == F && !wet(x, z)) c.hang(x, F, z, CavePass.b(rift ? Blocks.WARPED_ROOTS : c.hash(x, 7, z) < 0.5 ? Blocks.FERN : Blocks.AZURE_BLUET));
        }
    }

    /** Barque échouée sur la rive, à demi pourrie. */
    private void boat() {
        for (int pass = 0; pass < 2; pass++) for (int[] a : c.shuffled()) {
            if (a[4] > 0 || !clear(a[0], a[1], 0.5) || busy(a[0], a[1], 6)) continue;
            boolean x = r.nextBoolean(), ok = true, shore = false;
            int half = pass == 0 ? 2 : 1;
            for (int i = -half; i <= half; i++) for (int o = -1; o <= 1; o++) {
                int bx = a[0] + (x ? i : o), bz = a[1] + (x ? o : i);
                if (floorAt(bx, bz) != F || !clear(bx, bz, 0) || !c.free(bx, F, bz)) ok = false;
                for (int[] d : CavePass.N4) if (wet(bx + d[0], bz + d[1])) shore = true;
            }
            if (!ok || !shore) continue;
            for (int i = -half; i <= half; i++) for (int o = -1; o <= 1; o++) {
                int bx = a[0] + (x ? i : o), bz = a[1] + (x ? o : i);
                Direction in = o != 0 ? Direction.fromDelta(x ? 0 : -o, 0, x ? -o : 0) : Direction.fromDelta(x ? -Integer.signum(i) : 0, 0, x ? 0 : -Integer.signum(i));
                if (o == 0 && Math.abs(i) < half) { c.full(bx, F, bz, slab(i == 0 ? SlabType.TOP : SlabType.BOTTOM)); continue; }
                if (o != 0 && Math.abs(i) == half) { if (i == half) c.full(bx, F, bz, slab(SlabType.BOTTOM)); continue; }   // proue pointue, poupe carrée
                if (o == 1 && i == 1 && half == 2) { c.full(bx, F, bz, slab(SlabType.BOTTOM)); continue; }   // bord enfoncé
                c.full(bx, F, bz, stair(in.getOpposite(), Half.TOP));
            }
            return;
        }
    }

    /** Filets qui sèchent entre deux poteaux. */
    private void nets() {
        List<int[]> done = new ArrayList<>();
        for (int[] a : c.shuffled()) {
            if (done.size() >= 3) break;
            if (a[4] > 1 || a[2] - a[4] < 5 || !clear(a[0], a[1], 0.5)) continue;
            boolean x = r.nextBoolean(), ok = true;
            for (int[] q : done) if (Math.hypot(q[0] - a[0], q[1] - a[1]) < 5) ok = false;
            int f = c.ft(a);
            for (int i = 0; i <= 3; i++) { int bx = a[0] + (x ? i : 0), bz = a[1] + (x ? 0 : i); if (floorAt(bx, bz) != f || !clear(bx, bz, 0) || !c.free(bx, f, bz) || !c.free(bx, f + 1, bz) || !c.free(bx, f + 2, bz)) ok = false; }
            if (!ok) continue;
            done.add(a);
            for (int i = 0; i <= 3; i++) {
                int bx = a[0] + (x ? i : 0), bz = a[1] + (x ? 0 : i);
                if (i == 0 || i == 3) for (int k = 0; k < 2; k++) post(bx, f + k, bz);
                post(bx, f + 2, bz);
                if (i == 1 || i == 2) { c.full(bx, f + 1, bz, CavePass.b(Blocks.COBWEB)); if (i == 1) c.used.add(CavePass.k3(bx, f, bz)); }
            }
        }
    }

    /** Cascade au fond du lac, contre la paroi. */
    private void fallWater() {
        List<int[]> l = c.shuffled();
        l.removeIf(a -> !wet(a[0], a[1]) || c.e(a[0], a[1]) > 0.4 || a[2] < 5 || from(hut, a[0], a[1]) < 5 || from(islet, a[0], a[1]) < 3 || from(deep, a[0], a[1]) < 2.5);
        l.sort((a, b) -> Double.compare(c.e(a[0], a[1]) * 10 - c.u(a) * 0.5 - a[2] * 0.4, c.e(b[0], b[1]) * 10 - c.u(b) * 0.5 - b[2] * 0.4));
        int n = 0;
        int[] first = null;
        for (int[] a : l) {
            if (n >= 5) break;
            if (first != null && Math.hypot(first[0] - a[0], first[1] - a[1]) > 2.3) continue;
            if (!g.emptyAny(a[0], F, a[1]) || !fall(a[0], a[1], G + a[2] + 1, Blocks.WATER, null)) continue;
            n++;
            if (first == null) first = a;
        }
    }

    /** Fond du lac : lueurs, herbes, algues et concombres de mer. */
    private void bottom() {
        int n = 0;
        for (int[] a : c.shuffled()) {
            int d = depth(a[0], a[1]), y = G - d + 1;
            if (d < 1 || deep == null || !g.getAny(a[0], y, a[1]).is(Blocks.WATER)) continue;
            double q = from(deep, a[0], a[1]);
            if (q < 1.2) continue;
            if (n < 13 && d >= 2 && r.nextInt(3) == 0) { g.put(a[0], G - d, a[1], CavePass.b(Blocks.SEA_LANTERN)); n++; continue; }
            int t = r.nextInt(100);
            if (t < 34) water(a[0], y, a[1], CavePass.b(Blocks.SEAGRASS));
            else if (t < 42) water(a[0], y, a[1], CavePass.b(Blocks.SEA_PICKLE).setValue(SeaPickleBlock.PICKLES, 1 + r.nextInt(3)));
            else if (t < 56 && d >= 3 && q > 3) for (int k = 0, h = 1 + r.nextInt(d - 1); k < h; k++) {
                if (!g.getAny(a[0], y + k, a[1]).is(Blocks.WATER)) break;
                water(a[0], y + k, a[1], k == h - 1 ? CavePass.b(Blocks.KELP).setValue(GrowingPlantHeadBlock.AGE, 25) : CavePass.b(Blocks.KELP_PLANT));
            }
            else if (t < 62 && !"rift".equals(c.theme) && g.getAny(a[0], G, a[1]).is(Blocks.WATER) && g.emptyAny(a[0], F, a[1])) water(a[0], F, a[1], CavePass.b(Blocks.LILY_PAD));
        }
    }

    /** Rive : bois flotté et pierres plates au ras de l'eau. */
    private void shore() {
        int n = 0;
        for (int[] a : c.shuffled()) {
            if (n >= 5) break;
            if (a[4] > 0 || !clear(a[0], a[1], 0.3) || c.nearWall(a) || !c.free(a[0], F, a[1])) continue;
            boolean by = false;
            for (int[] d : CavePass.N4) if (wet(a[0] + d[0], a[1] + d[1])) by = true;
            if (!by) continue;
            if (n % 2 == 0) c.full(a[0], F, a[1], slab(SlabType.BOTTOM)); else c.full(a[0], F, a[1], c.slab());
            n++;
        }
    }
}
