package com.wavesurvivor.horde.conquest.gen;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 2.4 — GROTTE FORESTIÈRE (coque dans {@link CavePass}). Un arbre géant porte la voûte : ses racines courent sur le sol, ses branches
 * suivent le plafond et redescendent le long des parois. Une cascade alimente un ruisseau qui rejoint la source, entourée de pierres
 * dressées. Tronc couché, bosquets, fleurs par massifs ; le nid d'abeilles est sur l'arbre. Aucun monstre ici.
 */
final class CaveForest extends CaveRoom {

    private final boolean nether, rift, odd;
    private final BlockState grass, moss, leaf, stone, stoneSlab;
    private int[] heart, tree, fall;
    private final List<int[]> stream = new ArrayList<>();
    /** Cases du tronc et de ses grosses racines. */
    private final Set<Long> wood = new HashSet<>();

    CaveForest(CavePass c) {
        super(c, 0xF03E57L);
        nether = "nether".equals(c.theme);
        rift = "rift".equals(c.theme);
        odd = nether || rift;
        grass = CavePass.b(nether ? Blocks.CRIMSON_NYLIUM : rift ? Blocks.WARPED_NYLIUM : Blocks.GRASS_BLOCK);
        moss = CavePass.b(nether ? Blocks.NETHER_WART_BLOCK : rift ? Blocks.WARPED_WART_BLOCK : Blocks.MOSS_BLOCK);
        BlockState l = CavePass.b(pick(Blocks.OAK_LEAVES, Blocks.SPRUCE_LEAVES, Blocks.NETHER_WART_BLOCK, Blocks.ACACIA_LEAVES, Blocks.WARPED_WART_BLOCK, Blocks.DARK_OAK_LEAVES));
        leaf = l.hasProperty(LeavesBlock.PERSISTENT) ? l.setValue(LeavesBlock.PERSISTENT, true) : l;
        stone = CavePass.b(odd ? Blocks.POLISHED_BLACKSTONE_BRICKS : Blocks.MOSSY_STONE_BRICKS);
        stoneSlab = CavePass.b(odd ? Blocks.POLISHED_BLACKSTONE_BRICK_SLAB : Blocks.MOSSY_STONE_BRICK_SLAB);
    }

    @Override
    boolean busy(double x, double z, double d) { return from(tree, x, z) < d - 0.5 || from(heart, x, z) < d - 0.5 || from(fall, x, z) < d - 2; }

    @Override
    boolean clear(int x, int z, double more) { return super.clear(x, z, more) && !wet(x, z) && trailDist(x, z) > 1.5 + more && from(heart, x, z) > 3.6; }

    // ─── Plan ───

    @Override
    void plan() {
        int m = c.mouth();
        for (int u = 3; u <= m + 1; u++) lay(c.TX(u, 0), c.TZ(u, 0));
        curve(m + 1, -c.w0, c.u0 - 3, 0, 0);
        heart = new int[]{c.X(c.u0, 0), c.Z(c.u0, 0)};
        // Arbre géant : là où la voûte est haute, à l'écart de la source et de l'allée
        double best = -99;
        for (int slack = 0; slack < 4 && tree == null; slack++)
            for (int u = c.u0 - 5; u <= c.u0 + 8; u++) for (int w = -10; w <= 10; w++) {
                int x = c.X(u, w), z = c.Z(u, w), h = head(x, z);
                double e = c.e(x, z), d = from(heart, x, z);
                if (e < 0.25 - slack * 0.06 || d < 6 - slack * 0.4 || trailDist(x, z) < 4 - slack * 0.4 || h < 7 - slack) continue;
                double v = h * 1.2 + e * 4 - d * 0.5 + (u - c.u0) * 0.3;
                if (v > best) { best = v; tree = new int[]{x, z}; }
            }
        // Cascade : au pied de la paroi du fond, loin de l'arbre
        best = -99;
        for (int u = c.u0 + 1; u <= c.u0 + 11; u++) for (int w = -11; w <= 11; w++) {
            int x = c.X(u, w), z = c.Z(u, w), h = head(x, z);
            double e = c.e(x, z), d = from(heart, x, z), t = from(tree, x, z);
            if (e < 0.08 || e > 0.4 || d < 5 || t < 4.5 || h < 6 || g.mountainShaper.depth(x, z) < 6) continue;
            double v = Math.min(t, 9) * 0.8 + h * 0.5 - Math.abs(e - 0.18) * 10 + (u - c.u0) * 0.3;
            if (v > best) { best = v; fall = new int[]{x, z}; }
        }
        flatten(trail);
        disc(heart, 4.4);
        disc(tree, 2.6);
        if (fall != null) {
            double fu = c.u(fall), fw = c.w(fall), len = Math.hypot(fu - c.u0, fw), k = (r.nextBoolean() ? 1 : -1) * Math.min(2.2, len * 0.25);
            for (int i = 0; i <= 24; i++) {   // ruisseau en S
                double t = i / 24.0, off = k * Math.sin(t * Math.PI * 2);
                int uu = (int) Math.round(c.u0 + (fu - c.u0) * t - fw / len * off), ww = (int) Math.round(fw * t + (fu - c.u0) / len * off);
                lay(stream, c.X(uu, ww), c.Z(uu, ww));
            }
            flatten(stream);
            disc(fall, 3);
        }
    }

    @Override
    BlockState ground(int[] a, double n) {
        double t = trailDist(a[0], a[1]) + (c.hash(a[0], 3, a[1]) - 0.5) * 1.1;
        if (t < 1.3) return CavePass.b(nether ? Blocks.SOUL_SOIL : rift ? Blocks.BLACKSTONE : c.hash(a[0], 4, a[1]) < 0.6 ? Blocks.COARSE_DIRT : Blocks.ROOTED_DIRT);
        if (tree != null && from(tree, a[0], a[1]) + (c.hash(a[0], 5, a[1]) - 0.5) * 1.5 < 4.2 && !odd) return n < 0.5 ? CavePass.b(Blocks.PODZOL) : moss;
        if (odd) return a[4] >= 2 && n > 0.45 ? null : n < 0.56 ? grass : n < 0.64 ? moss : CavePass.b(nether ? Blocks.SOUL_SOIL : Blocks.END_STONE);
        return a[4] >= 2 ? moss : n < 0.5 ? grass : moss;
    }

    // ─── Construction ───

    @Override
    void build() {
        water();
        if (tree != null) giant();
        circle();
        c.chest();
        shrine();
        nest();
        fallen();
        groves();
        boulders(6);
        ceiling();
        plants();
        lichen(22);
    }

    /** Source, ruisseau et cascade, lumière au fond de l'eau. */
    private void water() {
        List<int[]> cells = new ArrayList<>();
        for (int[] a : c.cols.values()) {
            double d = from(heart, a[0], a[1]), s = 99, f = from(fall, a[0], a[1]);
            for (int[] q : stream) s = Math.min(s, Math.hypot(q[0] - a[0], q[1] - a[1]));
            double o = (IslandShaper.noise(a[0] * 0.5, a[1] * 0.5, c.seed + 71) - 0.5) * 0.9;
            if (trailDist(a[0], a[1]) < 1.2 && d > 2.4) continue;
            if (d <= 2.6 + o * 0.5 || s <= 0.7 + o * 0.6 || f <= 2.2 + o) cells.add(a);
        }
        for (int[] a : cells) pond(a[0], a[1], from(fall, a[0], a[1]) < 1.6 ? 2 : 1, Blocks.WATER);
        if (!wet(heart[0], heart[1])) pond(heart[0], heart[1], 1, Blocks.WATER);
        seal();
        for (int[] a : cells) if (wet(a[0], a[1]) && from(fall, a[0], a[1]) >= 1.6)
            g.put(a[0], G - 1, a[1], from(heart, a[0], a[1]) < 1.2 ? CavePass.b(odd ? Blocks.SHROOMLIGHT : Blocks.SEA_LANTERN) : c.hash(a[0], 6, a[1]) < 0.35 ? CavePass.b(odd ? Blocks.BLACKSTONE : Blocks.CLAY) : moss);
        g.caveHeart = new int[]{heart[0], G, heart[1]};
        if (fall == null) return;
        List<int[]> near = new ArrayList<>(cells);   // plusieurs filets d'eau côte à côte, au plus près de la paroi
        near.removeIf(a -> from(fall, a[0], a[1]) > 2.2);
        near.sort((a, b) -> Double.compare(c.e(a[0], a[1]), c.e(b[0], b[1])));
        int n = 0;
        int[] first = null;
        for (int[] a : near) {
            if (n >= 4) break;
            if (first != null && Math.hypot(first[0] - a[0], first[1] - a[1]) > 1.9) continue;
            if (fall(a[0], a[1], G + a[2] + 1, Blocks.WATER, null)) { n++; if (first == null) first = a; }
        }
    }

    /** L'arbre géant : tronc large qui rejoint la voûte, racines, branches le long du plafond, feuillage. */
    private void giant() {
        int[] t = c.cols.get(FortressGen.xz(tree[0], tree[1]));
        if (t == null) { tree = null; return; }
        int top = t[2];
        double lx = (r.nextDouble() - 0.5) * 2, lz = (r.nextDouble() - 0.5) * 2;   // tronc légèrement penché
        for (int k = 0; k <= top + 1; k++) {
            double q = k / (double) Math.max(1, top), rad = 1.25 + 1.1 * Math.pow(Math.max(0, 1 - q * 2.6), 2) + 0.8 * Math.pow(Math.max(0, q * 2 - 1), 2);
            double cx = tree[0] + lx * Math.sin(q * Math.PI), cz = tree[1] + lz * Math.sin(q * Math.PI);
            for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) {
                int x = tree[0] + dx, z = tree[1] + dz;
                if (Math.hypot(x - cx, z - cz) > rad + (c.noise3(x, k * 0.4, z, 0.5, 72) - 0.5) * 0.9) continue;
                if (c.full(x, F + k, z, c.hash(x, k, z) < 0.12 && k > 0 ? moss.is(Blocks.MOSS_BLOCK) ? moss : bark() : bark())) wood.add(CavePass.k3(x, F + k, z));
            }
        }
        double turn = r.nextDouble() * Math.PI;
        // Racines au sol : hautes près du tronc, elles s'enfoncent en serpentant
        int n = 7;
        for (int i = 0; i < n; i++) {
            double an = turn + i * Math.PI * 2 / n + (r.nextDouble() - 0.5) * 0.5, x = tree[0], z = tree[1], len = 4.5 + r.nextDouble() * 4;
            for (double d = 0; d < len; d += 0.6) {
                an += (r.nextDouble() - 0.5) * 0.35;
                x += Math.cos(an) * 0.6; z += Math.sin(an) * 0.6;
                int ix = (int) Math.round(x), iz = (int) Math.round(z), f = floorAt(ix, iz);
                if (d < 1.4) continue;
                if (f < 0 || !clear(ix, iz, 0)) break;
                if (d < 2.6) c.full(ix, f + 1, iz, bark());
                if (d > len - 1.3) { g.put(ix, f - 1, iz, bark()); continue; }   // le bout disparaît dans le sol
                c.full(ix, f, iz, bark());
            }
        }
        // Branches : le long de la voûte, puis elles descendent sur la paroi
        List<int[]> tips = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            double an = turn + 0.4 + i * Math.PI / 3 + (r.nextDouble() - 0.5) * 0.5, x = tree[0], z = tree[1];
            int[] last = null;
            for (double d = 0; d < 12; d += 0.7) {
                an += (r.nextDouble() - 0.5) * 0.3;
                x += Math.cos(an) * 0.7; z += Math.sin(an) * 0.7;
                int ix = (int) Math.round(x), iz = (int) Math.round(z);
                int[] a = c.cols.get(FortressGen.xz(ix, iz));
                if (a == null || a[2] - a[4] < 5) break;
                int y = G + a[2];
                if (last != null) for (int k = Math.min(y, last[1]) + 1; k < Math.max(y, last[1]); k++) limb(last[0], k, last[2], Direction.Axis.Y, a[4]);
                limb(ix, y, iz, along(Math.cos(an), Math.sin(an)), a[4]);
                last = new int[]{ix, y, iz};
                if (d > 2.5 && r.nextInt(5) == 0) tips.add(last);
            }
            if (last == null) continue;
            tips.add(last);
            int f = floorAt(last[0], last[2]);
            if (f > 0 && !wet(last[0], last[2])) for (int k = 1, end = 2 + r.nextInt(5); k <= end && last[1] - k > f + 2; k++) limb(last[0], last[1] - k, last[2], Direction.Axis.Y, 0);
        }
        for (int[] p : tips) blob(p[0], p[1] - 1, p[2], 1.8 + r.nextDouble() * 1.1, 4);
        blob(tree[0] + (int) Math.round(lx), F + top - 2, tree[1] + (int) Math.round(lz), 3.4, 5);
    }

    private BlockState bark() {
        return CavePass.b(pick(Blocks.OAK_WOOD, Blocks.SPRUCE_WOOD, Blocks.CRIMSON_HYPHAE, Blocks.ACACIA_WOOD, Blocks.WARPED_HYPHAE, Blocks.DARK_OAK_WOOD));
    }

    private void limb(int x, int y, int z, Direction.Axis a, int relief) { if (y > F + relief + 2) c.full(x, y, z, log(a)); }

    /** Boule de feuillage, jamais plus bas que {@code min} cases au-dessus du sol. */
    private void blob(int x, int y, int z, double rad, int min) {
        int n = (int) Math.ceil(rad);
        for (int dx = -n; dx <= n; dx++) for (int dz = -n; dz <= n; dz++) for (int dy = -n; dy <= n; dy++) {
            double d = Math.sqrt(dx * dx + dz * dz + dy * dy * 1.7) + (c.hash(x + dx, y + dy, z + dz) - 0.5) * 1.1;
            int f = floorAt(x + dx, z + dz);
            if (d > rad || y + dy < (f < 0 ? F : f) + min) continue;
            c.full(x + dx, y + dy, z + dz, c.hash(x + dx, y + dy + 50, z + dz) < (odd ? 0.12 : 0.05) ? CavePass.b(Blocks.SHROOMLIGHT) : leaf);
        }
    }

    /** Pierres dressées autour de la source, couvertes de bougies. */
    private void circle() {
        double turn = r.nextDouble() * Math.PI;
        for (int i = 0; i < 7; i++) {
            double an = turn + i * Math.PI * 2 / 7;
            int x = heart[0] + (int) Math.round(Math.cos(an) * 4), z = heart[1] + (int) Math.round(Math.sin(an) * 4), f = floorAt(x, z);
            if (f < 0 || wet(x, z) || trailDist(x, z) < 2) continue;
            int h = r.nextInt(4);
            for (int k = 0; k < h; k++) c.full(x, f + k, z, k == h - 1 && r.nextBoolean() ? CavePass.b(odd ? Blocks.CHISELED_POLISHED_BLACKSTONE : Blocks.CHISELED_STONE_BRICKS) : stone);
            if (h == 0 || r.nextInt(3) == 0) c.full(x, f + h, z, stoneSlab);
            else onTop(x, f + h, z, candles());
        }
    }

    private BlockState candles() { return CavePass.b(odd ? Blocks.ORANGE_CANDLE : Blocks.WHITE_CANDLE).setValue(CandleBlock.CANDLES, 1 + r.nextInt(4)).setValue(CandleBlock.LIT, true); }

    /** Petit autel moussu autour du coffre. */
    private void shrine() {
        if (g.caveChest == null) return;
        int x = g.caveChest[0], z = g.caveChest[2];
        for (int s = -1; s <= 1; s += 2) {
            int ax = x + c.px * s, az = z + c.pz * s, f = floorAt(ax, az);
            if (f != g.caveChest[1]) continue;
            c.full(ax, f, az, stone);
            onTop(ax, f + 1, az, candles());
            int bx = ax + c.ox, bz = az + c.oz, h = floorAt(bx, bz);
            if (h > 0) for (int k = 0; k < 3; k++) c.full(bx, h + k, bz, k == 2 ? stoneSlab : stone);
        }
        int f = floorAt(x + c.ox, z + c.oz);
        if (f > 0) { c.full(x + c.ox, f, z + c.oz, stone); c.full(x + c.ox, f + 1, z + c.oz, CavePass.b(odd ? Blocks.CHISELED_POLISHED_BLACKSTONE : Blocks.CHISELED_STONE_BRICKS)); }
    }

    /** Nid d'abeilles contre le grand arbre, du côté où l'on peut venir. */
    private void nest() {
        List<long[]> spots = new ArrayList<>();
        for (long k : wood) for (int[] d : CavePass.N4) {
            int x = net.minecraft.core.BlockPos.getX(k) + d[0], y = net.minecraft.core.BlockPos.getY(k), z = net.minecraft.core.BlockPos.getZ(k) + d[1], f = floorAt(x + d[0], z + d[1]);
            if (f < 0 || y - f < 1 || y - f > 2 || !c.free(x, y, z) || !c.free(x + d[0], f, z + d[1]) || !c.free(x + d[0], f + 1, z + d[1])) continue;
            spots.add(new long[]{x, y, z, d[0], d[1], (long) (100 * (from(heart, x, z) - (y - f)))});
        }
        spots.sort((a, b) -> a[5] != b[5] ? Long.compare(a[5], b[5]) : a[0] != b[0] ? Long.compare(a[0], b[0]) : a[2] != b[2] ? Long.compare(a[2], b[2]) : Long.compare(a[1], b[1]));
        for (long[] q : spots) {
            int x = (int) q[0], y = (int) q[1], z = (int) q[2], dx = (int) q[3], dz = (int) q[4];
            if (!c.hang(x, y, z, CavePass.b(Blocks.BEE_NEST).setValue(BeehiveBlock.FACING, Direction.fromDelta(dx, 0, dz)).setValue(BeehiveBlock.HONEY_LEVEL, 5))) continue;
            g.caveNest = new int[]{x, y, z};
            int f = floorAt(x + dx, z + dz);
            for (int k = 0; k < 2; k++) c.used.add(CavePass.k3(x + dx, f + k, z + dz));
            return;
        }
        for (int[] a : c.shuffled()) {   // pas de grand arbre : une souche porte le nid
            int f = c.ft(a);
            if (!clear(a[0], a[1], 0.5) || a[4] > 1 || c.nearWall(a) || floorAt(a[0] - c.ox, a[1] - c.oz) != f || !c.free(a[0] - c.ox, f, a[1] - c.oz) || !c.free(a[0], f + 1, a[1]) || !c.full(a[0], f, a[1], log(Direction.Axis.Y))) continue;
            c.hang(a[0], f + 1, a[1], CavePass.b(Blocks.BEE_NEST).setValue(BeehiveBlock.FACING, c.back()).setValue(BeehiveBlock.HONEY_LEVEL, 5));
            g.caveNest = new int[]{a[0], f + 1, a[1]};
            return;
        }
    }

    /** Vieux tronc couché, couvert de mousse et de champignons. */
    private void fallen() {
        for (int[] a : c.shuffled()) {
            if (a[4] > 1 || !clear(a[0], a[1], 0.6) || busy(a[0], a[1], 3.4)) continue;
            boolean alongU = r.nextBoolean();
            int dx = alongU ? c.ox : c.px, dz = alongU ? c.oz : c.pz, len = 5 + r.nextInt(2), f = c.ft(a);
            boolean ok = true;
            for (int i = 0; i < len; i++) { int x = a[0] + dx * i, z = a[1] + dz * i, h = floorAt(x, z); if (h < 0 || Math.abs(h - f) > 1 || h > f || !clear(x, z, 0) || !c.free(x, f, z) || !c.free(x, f + 1, z)) ok = false; }
            if (!ok) continue;
            for (int i = 0; i < len; i++) {
                int x = a[0] + dx * i, z = a[1] + dz * i;
                c.full(x, f, z, log(along(dx, dz)));
                if (i == 0) { c.full(x, f + 1, z, bark()); continue; }   // souche arrachée
                int q = r.nextInt(5);
                if (!odd) { if (q < 2) c.hang(x, f + 1, z, CavePass.b(Blocks.MOSS_CARPET)); else if (q == 2) c.hang(x, f + 1, z, CavePass.b(Blocks.BROWN_MUSHROOM)); }
            }
            return;
        }
    }

    /** Buissons et jeunes arbres. */
    private void groves() {
        List<int[]> done = new ArrayList<>();
        for (int[] a : c.shuffled()) {
            if (done.size() >= 6) break;
            if (a[4] > 2 || a[2] - a[4] < 6 || !clear(a[0], a[1], 1.4) || busy(a[0], a[1], 3.6) || !c.free(a[0], c.ft(a), a[1])) continue;
            boolean close = false;
            for (int[] q : done) if (Math.hypot(q[0] - a[0], q[1] - a[1]) < 4.5) close = true;
            if (close) continue;
            int f = c.ft(a);
            if (done.size() % 2 == 0 && a[2] - a[4] >= 7) {
                int h = 4 + r.nextInt(2);
                for (int k = 0; k < h; k++) c.full(a[0], f + k, a[1], log(Direction.Axis.Y));
                blob(a[0], f + h, a[1], 1.9 + r.nextDouble() * 0.5, 3);
            } else {
                c.full(a[0], f, a[1], log(Direction.Axis.Y));
                for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) for (int k = 0; k < 2; k++) {
                    int x = a[0] + dx, z = a[1] + dz, h = floorAt(x, z);
                    if (h == f && clear(x, z, 0) && Math.hypot(dx, dz) + k * 0.9 + c.hash(x, f + k, z) * 0.6 < 1.7) c.full(x, f + k, z, leaf);
                }
            }
            done.add(a);
        }
    }

    /** Voûte : puits de lumière au-dessus de la source, lueurs, lianes à baies, fleurs à spores. */
    private void ceiling() {
        for (int[] a : c.shuffled()) {
            double d = from(heart, a[0], a[1]) + (c.hash(a[0], 8, a[1]) - 0.5);
            if (d < 1.9 && c.solid(a[0], G + a[2] + 1, a[1])) g.put(a[0], G + a[2] + 1, a[1], CavePass.b(nether ? Blocks.SHROOMLIGHT : rift ? Blocks.PEARLESCENT_FROGLIGHT : Blocks.OCHRE_FROGLIGHT));
        }
        int n = 0, more = odd ? 12 : 0;   // roche sombre : davantage de lueurs
        for (int[] a : c.shuffled()) {
            int top = G + a[2], room = a[2] - a[4];
            if (n >= 58 + more) break;
            if (room < 5 || !c.solid(a[0], top + 1, a[1]) || !c.free(a[0], top, a[1])) continue;
            BlockState up = g.getAny(a[0], top + 1, a[1]);
            if (!up.isCollisionShapeFullBlock(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO)) continue;
            if (n < 14 + more) { if (from(heart, a[0], a[1]) < 4) continue; g.put(a[0], top + 1, a[1], CavePass.b(Blocks.SHROOMLIGHT)); }
            else if (n < 18 + more && !odd) c.hang(a[0], top, a[1], CavePass.b(Blocks.SPORE_BLOSSOM));
            else {
                int len = 1 + r.nextInt(Math.max(1, Math.min(6, room - 4)));
                for (int k = 0; k < len; k++) {
                    boolean tip = k == len - 1 || !c.free(a[0], top - k - 1, a[1]);
                    BlockState s = odd ? tip ? CavePass.b(Blocks.WEEPING_VINES).setValue(GrowingPlantHeadBlock.AGE, 25) : CavePass.b(Blocks.WEEPING_VINES_PLANT)
                            : (tip ? CavePass.b(Blocks.CAVE_VINES).setValue(GrowingPlantHeadBlock.AGE, 25) : CavePass.b(Blocks.CAVE_VINES_PLANT)).setValue(BlockStateProperties.BERRIES, r.nextInt(2) == 0);
                    c.hang(a[0], top - k, a[1], s);
                    if (tip) break;
                }
            }
            n++;
        }
    }

    /** Herbes et fleurs : chaque espèce a ses massifs. Nénuphars sur l'eau. */
    private void plants() {
        BlockState[] herbs = nether ? new BlockState[]{CavePass.b(Blocks.CRIMSON_ROOTS), CavePass.b(Blocks.CRIMSON_ROOTS), CavePass.b(Blocks.CRIMSON_FUNGUS)}
                : rift ? new BlockState[]{CavePass.b(Blocks.WARPED_ROOTS), CavePass.b(Blocks.NETHER_SPROUTS), CavePass.b(Blocks.WARPED_FUNGUS)}
                : new BlockState[]{CavePass.b(Blocks.GRASS), CavePass.b(Blocks.FERN), CavePass.b(Blocks.GRASS)};
        BlockState[] flowers = "desert".equals(c.theme) ? new BlockState[]{CavePass.b(Blocks.DANDELION), CavePass.b(Blocks.ORANGE_TULIP), CavePass.b(Blocks.POPPY)}
                : "frost".equals(c.theme) ? new BlockState[]{CavePass.b(Blocks.WHITE_TULIP), CavePass.b(Blocks.CORNFLOWER), CavePass.b(Blocks.AZURE_BLUET)}
                : "ruins".equals(c.theme) ? new BlockState[]{CavePass.b(Blocks.ALLIUM), CavePass.b(Blocks.LILY_OF_THE_VALLEY), CavePass.b(Blocks.FERN)}
                : new BlockState[]{CavePass.b(Blocks.PINK_TULIP), CavePass.b(Blocks.LILY_OF_THE_VALLEY), CavePass.b(Blocks.POPPY)};
        for (int[] a : c.shuffled()) {
            if (wet(a[0], a[1])) {
                if (!odd && r.nextInt(6) == 0 && from(heart, a[0], a[1]) > 1.5 && from(fall, a[0], a[1]) > 1.6 && g.emptyAny(a[0], F, a[1])) water(a[0], F, a[1], CavePass.b(Blocks.LILY_PAD));
                continue;
            }
            int f = c.ft(a);
            BlockState under = g.getAny(a[0], f - 1, a[1]);
            if (under == null || !under.is(grass.getBlock()) && !under.is(Blocks.MOSS_BLOCK)) continue;
            double patch = IslandShaper.noise(a[0] * 0.22, a[1] * 0.22, c.seed + 75), q = r.nextDouble();
            if (patch > 0.6 && q < 0.7 && !odd) c.hang(a[0], f, a[1], flowers[(int) (IslandShaper.noise(a[0] * 0.13, a[1] * 0.13, c.seed + 76) * 2.99)]);
            else if (q < 0.42) c.hang(a[0], f, a[1], herbs[r.nextInt(herbs.length)]);
            else if (q < 0.5 && !odd) c.hang(a[0], f, a[1], CavePass.b(Blocks.MOSS_CARPET));
            else if (q < 0.54 && !odd && clear(a[0], a[1], 0.5)) c.hang(a[0], f, a[1], CavePass.b(r.nextBoolean() ? Blocks.AZALEA : Blocks.FLOWERING_AZALEA));
        }
    }
}
