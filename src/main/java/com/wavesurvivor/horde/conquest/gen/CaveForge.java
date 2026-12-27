package com.wavesurvivor.horde.conquest.gen;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

import java.util.ArrayList;
import java.util.List;

/**
 * 2.4 — FORGE OUBLIÉE (coque dans {@link CavePass}). Un haut-fourneau est taillé dans la paroi du fond ; la lave en coule de chaque côté et
 * court dans des rigoles jusqu'à un bassin de coulée, sous un creuset suspendu. Une enclume géante trône sur une estrade, entre des piliers
 * sculptés ; soufflet, bac de trempe, râteliers et tas de minerai complètent l'atelier. Rien d'inflammable près de la lave.
 */
final class CaveForge extends CaveRoom {

    private final BlockState tile, tile2, brick, trim, stone, carved, slab;
    private final Block stairs;
    /** Façade du haut-fourneau, en u ; côté de l'estrade. */
    private int fu, s;
    /** Estrade et bassin de coulée {x, z}. */
    private int[] dais, basin;
    private final List<int[]> channel = new ArrayList<>(), pillars = new ArrayList<>();

    CaveForge(CavePass c) {
        super(c, 0xF0263EL);
        boolean dark = "nether".equals(c.theme) || "rift".equals(c.theme);
        tile = CavePass.b(dark ? Blocks.POLISHED_BLACKSTONE_BRICKS : Blocks.DEEPSLATE_TILES);
        tile2 = CavePass.b(dark ? Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS : Blocks.CRACKED_DEEPSLATE_TILES);
        brick = CavePass.b(dark ? Blocks.POLISHED_BLACKSTONE_BRICKS : Blocks.DEEPSLATE_BRICKS);
        trim = CavePass.b(dark ? Blocks.GILDED_BLACKSTONE : Blocks.POLISHED_DEEPSLATE);
        stone = CavePass.b(dark ? Blocks.POLISHED_BLACKSTONE : Blocks.POLISHED_DEEPSLATE);
        carved = CavePass.b(dark ? Blocks.CHISELED_POLISHED_BLACKSTONE : Blocks.CHISELED_DEEPSLATE);
        slab = CavePass.b(dark ? Blocks.POLISHED_BLACKSTONE_BRICK_SLAB : Blocks.DEEPSLATE_BRICK_SLAB);
        stairs = dark ? Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS : Blocks.DEEPSLATE_BRICK_STAIRS;
    }

    @Override
    boolean busy(double x, double z, double d) { return from(dais, x, z) < d || from(basin, x, z) < d - 2 || Math.hypot(c.X(fu, 0) - x, c.Z(fu, 0) - z) < d - 1; }

    @Override
    boolean clear(int x, int z, double more) {
        if (!super.clear(x, z, more) || trailDist(x, z) < 2.2 + more || from(dais, x, z) < 3.8 + more || Math.hypot(c.X(fu, 0) - x, c.Z(fu, 0) - z) < 4) return false;
        return safe(x, z);
    }

    // ─── Plan ───

    @Override
    void plan() {
        s = c.lobes[1][1] > 0 ? 1 : -1;
        int m = c.mouth();
        fu = c.u0 + 2;
        for (int u = c.u0 + 2; u <= c.u0 + 9; u++) {   // le plus au fond possible, avec assez de large et de haut
            boolean ok = true;
            for (int w = -3; w <= 3; w++) if (c.e(c.X(u, w), c.Z(u, w)) < (Math.abs(w) == 3 ? -0.2 : 0) || !c.room(c.X(u, w), F + 5, c.Z(u, w))) ok = false;
            if (ok) fu = u;
        }
        for (int u = 3; u <= m + 1; u++) lay(c.TX(u, 0), c.TZ(u, 0));
        curve(m + 1, -c.w0, fu - 1, 0, 0);
        dais = spot((int) Math.round(c.lobes[1][0]) - 1, 7 * s, 5.2, 99, 0.3);
        basin = spot((int) Math.round(c.lobes[2][0]) - 1, -7 * s, 4, 9, 0.15);
        flatten(trail);
        for (int u = fu - 4; u <= fu; u++) for (int w = -5; w <= 5; w++) if (c.e(c.X(u, w), c.Z(u, w)) > -0.25) c.flat.add(FortressGen.xz(c.X(u, w), c.Z(u, w)));
        disc(dais, 4);
        disc(basin, 3.2);
        if (basin != null) {
            curve(channel, fu - 1, -4 * s, c.u(basin), c.w(basin), 0);
            flatten(channel);
        }
        for (int[] q : new int[][]{{-6, 4}, {-6, -4}, {0, 4}, {0, -4}, {-3, 5}, {-3, -5}, {2, 5}, {2, -5}}) {   // piliers sculptés de part et d'autre de l'allée
            int x = c.X(c.u0 + q[0], q[1]), z = c.Z(c.u0 + q[0], q[1]);
            double ch = 99;
            for (int[] a : channel) ch = Math.min(ch, Math.hypot(a[0] - x, a[1] - z));
            for (int[] p : pillars) ch = Math.min(ch, Math.hypot(p[0] - x, p[1] - z) - 2);
            if (c.e(x, z) < 0.2 || trailDist(x, z) < 3 || from(dais, x, z) < 5 || from(basin, x, z) < 4 || ch < 2.9 || c.u0 + q[0] > fu - 4) continue;
            pillars.add(new int[]{x, z});
        }
        for (int[] p : pillars) disc(p, 1.6);
    }

    /** Case la plus proche de (u, w), assez loin de l'allée et du haut-fourneau. */
    private int[] spot(int u0, int w0, double far, double max, double e) {
        int[] b = null;
        double best = 99;
        for (int u = c.u0 - 6; u <= c.u0 + 8; u++) for (int w = -12; w <= 12; w++) {
            int x = c.X(u, w), z = c.Z(u, w);
            double v = Math.hypot(u - u0, w - w0), t = trailDist(x, z);
            if (v < best && c.e(x, z) >= e && t >= far && t <= max && Math.hypot(u - fu, Math.abs(w) - 4) > (max < 99 ? 3 : 5.5) && c.room(x, F + 6, z) && g.mountainShaper.depth(x, z) >= 6) { best = v; b = new int[]{x, z}; }
        }
        return b;
    }

    @Override
    BlockState ground(int[] a, double n) {
        int x = a[0], z = a[1];
        if (a[4] > 0) return n < 0.4 ? CavePass.b(Blocks.GRAVEL) : null;
        double t = trailDist(x, z), h = Math.hypot(c.X(fu, 0) - x, c.Z(fu, 0) - z), worn = IslandShaper.noise(x * 0.3, z * 0.3, c.seed + 81) + (c.hash(x, 2, z) - 0.5) * 0.12;
        for (int[] p : pillars) if (from(p, x, z) < 1.7) return trim;
        if (from(dais, x, z) < 4.6) return worn < 0.68 ? tile : tile2;
        if (h < 6.5) return Math.abs(h - 5) < 0.5 ? trim : worn < 0.7 ? tile : tile2;
        if (t < 2.4 && c.u(x, z) > c.edge + 4 && worn < 0.66) return t > 1.6 ? trim : worn < 0.5 ? tile : tile2;   // allée dallée, mangée par endroits
        return worn > 0.62 ? CavePass.b(Blocks.GRAVEL) : null;
    }

    // ─── Construction ───

    @Override
    void build() {
        lava();
        furnace();
        if (dais != null) anvil();
        for (int[] p : pillars) pillar(p);
        chestSpot();
        tools();
        racks();
        heaps();
        boulders(6);
        lanterns(12, 4, 3);
        embers();
        c.drips(8);
    }

    private BlockState stair(Direction d, boolean top) { return stairs.defaultBlockState().setValue(StairBlock.FACING, d).setValue(StairBlock.HALF, top ? Half.TOP : Half.BOTTOM); }

    /** Coulées de lave, rigoles et bassin, bordés de pierre taillée ; de quoi enjamber la rigole. */
    private void lava() {
        List<int[]> cells = new ArrayList<>();
        for (int q = -1; q <= 1; q += 2) for (int u = fu - 2; u <= fu; u++) cells.add(new int[]{c.X(u, 4 * q), c.Z(u, 4 * q)});
        for (int[] a : channel) cells.add(a);
        if (basin != null) for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) if (Math.hypot(dx, dz) < 2.1) cells.add(new int[]{basin[0] + dx, basin[1] + dz});
        for (int[] a : cells) if (trailDist(a[0], a[1]) > 2) pond(a[0], a[1], 1, Blocks.LAVA);
        seal();
        for (int[] a : c.cols.values()) if (!wet(a[0], a[1]) && a[4] == 0) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++)
            if (wet(a[0] + dx, a[1] + dz)) g.put(a[0], G, a[1], trim);
        for (int q = -1; q <= 1; q += 2) for (int k = 5; k >= 3; k--) if (fall(c.X(fu, 4 * q), c.Z(fu, 4 * q), F + k, Blocks.LAVA, brick)) break;
        // Passerelle : trois dalles au ras de la lave, là où la rigole est la plus loin du foyer
        if (channel.size() > 7) {
            int i = channel.size() / 2;
            int[] a = channel.get(i), p = channel.get(i - 2), n = channel.get(i + 2);
            boolean x = Math.abs(n[0] - p[0]) >= Math.abs(n[1] - p[1]);
            for (int d = -1; d <= 1; d++) for (int o = -2; o <= 2; o++) {
                int bx = a[0] + (x ? d : o), bz = a[1] + (x ? o : d);
                if (floorAt(bx, bz) == F || wet(bx, bz)) bridge(bx, bz);
            }
        }
        for (int q = -1; q <= 1; q += 2) bridge(c.X(fu - 2, 4 * q), c.Z(fu - 2, 4 * q));
    }

    private void bridge(int x, int z) {
        if (!c.inside.contains(CavePass.k3(x, F, z)) || !g.emptyAny(x, F, z)) return;
        g.put(x, F, z, slab);
        c.used.add(CavePass.k3(x, F, z));
    }

    /** Haut-fourneau pris dans la roche : arche rougeoyante, contreforts, cheminée qui se perd dans la voûte. */
    private void furnace() {
        Direction in = fwd();
        hung(fu, 0, 0, CavePass.b(Blocks.BLAST_FURNACE).setValue(BlastFurnaceBlock.FACING, c.back()).setValue(BlastFurnaceBlock.LIT, true));
        g.caveHeart = new int[]{c.X(fu, 0), F, c.Z(fu, 0)};
        for (int k = 0; k <= 13; k++) for (int u = fu; u <= fu + 3; u++) for (int w = -3; w <= 3; w++) {
            int a = Math.abs(w), d = u - fu;
            BlockState st = c.hash(u, k, w) < 0.18 ? tile2 : brick;
            if (k <= 5) {
                if (d == 0 && a == 3) st = k == 5 ? null : k == 4 ? stair(in, false) : k == 0 || k == 3 ? trim : st;
                else if (d == 0 && a == 2) st = k == 1 ? carved : k == 4 ? trim : st;
                else if (d == 0 && k == 0) st = a == 0 ? null : trim;
                else if (d == 0 && (k == 1 || k == 2)) { if (set(u, k, w, CavePass.b(Blocks.IRON_BARS))) g.connectables.add(new int[]{c.X(u, w), F + k, c.Z(u, w)}); continue; }
                else if (d == 0 && k == 3) st = a == 1 ? stair(c.side(Integer.signum(w)), true) : carved;
                else if (d == 0 && k == 5) st = a == 1 || a == 0 ? trim : stair(in, false);
                else if (d == 1 && a <= 1 && (k == 1 || k == 2)) st = CavePass.b(Blocks.LAVA);   // enfermée derrière la grille
            } else {   // cheminée, resserrée puis évasée à la voûte
                if (a > 1 || d == 3) continue;
                if (k == 6 && d == 0) st = stair(in, false);
                else if (d == 0 && k > 6) continue;
                else if (k == 8 || k == 11) st = trim;
                else if (k == 7 && a == 0) st = CavePass.b(Blocks.MAGMA_BLOCK);
            }
            if (st != null) set(u, k, w, st);
        }
        for (int q = -1; q <= 1; q += 2) {   // braseros
            set(fu - 1, 0, 2 * q, trim);
            hung(fu - 1, 1, 2 * q, lantern(false));
        }
    }

    /** Estrade ronde et enclume géante. */
    private void anvil() {
        for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) {
            double d = Math.hypot(dx, dz);
            int x = dais[0] + dx, z = dais[1] + dz;
            if (floorAt(x, z) != F) continue;
            if (d <= 2.6) c.full(x, F, z, d > 1.9 ? trim : tile);
            else if (d <= 3.6) c.full(x, F, z, slab);
        }
        BlockState metal = CavePass.b(trim.is(Blocks.GILDED_BLACKSTONE) ? Blocks.POLISHED_DEEPSLATE : Blocks.POLISHED_BLACKSTONE), half = CavePass.b(trim.is(Blocks.GILDED_BLACKSTONE) ? Blocks.POLISHED_DEEPSLATE_SLAB : Blocks.POLISHED_BLACKSTONE_SLAB);
        Block st = trim.is(Blocks.GILDED_BLACKSTONE) ? Blocks.POLISHED_DEEPSLATE_STAIRS : Blocks.POLISHED_BLACKSTONE_STAIRS;
        int u = c.u(dais), w = c.w(dais);
        for (int d = -1; d <= 1; d++) for (int o = -1; o <= 1; o++) if (d == 0 || o == 0) set(u + d, 1, w + o, d == 0 && o == 0 ? metal : half);
        set(u, 2, w, metal);
        for (int d = -1; d <= 1; d++) set(u + d, 3, w, metal);
        set(u - 2, 3, w, st.defaultBlockState().setValue(StairBlock.FACING, fwd()).setValue(StairBlock.HALF, Half.TOP));   // corne
        set(u + 2, 3, w, half.setValue(SlabBlock.TYPE, SlabType.TOP));
        hung(u, 4, w, CavePass.b(Blocks.LIGHTNING_ROD).setValue(LightningRodBlock.FACING, c.side(1)));   // marteau oublié
        for (int q = -1; q <= 1; q += 2) hung(u + 2 * q, 1, w + (q > 0 ? 1 : -1), CavePass.b(Blocks.ORANGE_CANDLE).setValue(CandleBlock.CANDLES, 3).setValue(CandleBlock.LIT, true));
    }

    /** Pilier sculpté du sol à la voûte ; une lanterne à mi-hauteur. */
    private void pillar(int[] p) {
        int[] a = c.cols.get(FortressGen.xz(p[0], p[1]));
        if (a == null || a[4] != 0 || a[2] < 6) return;
        boolean broken = r.nextInt(5) == 0;
        int top = a[2] - 1, h = broken ? 3 + r.nextInt(2) : top + 1;
        for (int k = 0; k < h; k++) c.full(p[0], F + k, p[1], k == 0 || k == top ? trim : k == 3 || k == top - 3 ? carved : c.hash(p[0], k, p[1]) < 0.15 ? tile2 : stone);
        for (Direction d : Direction.Plane.HORIZONTAL) {
            int x = p[0] + d.getStepX(), z = p[1] + d.getStepZ();
            c.full(x, F, z, stair(d.getOpposite(), false));
            if (!broken) c.full(x, F + top, z, stair(d.getOpposite(), true));
        }
        if (broken) { c.full(p[0], F + h, p[1], slab); return; }
        Direction d = Direction.getNearest(c.X(c.u0, 0) - p[0], 0, c.Z(c.u0, 0) - p[1]);
        int x = p[0] + d.getStepX(), z = p[1] + d.getStepZ();
        if (top > 6 && c.full(x, F + 4, z, CavePass.b(stone.is(Blocks.POLISHED_BLACKSTONE) ? Blocks.POLISHED_BLACKSTONE_BRICK_WALL : Blocks.DEEPSLATE_BRICK_WALL))) {
            g.connectables.add(new int[]{x, F + 4, z});
            c.hang(x, F + 3, z, lantern(true));
        }
    }

    /** Rien de tout cela à moins de quatre cases de la lave : elle y mettrait le feu. */
    private boolean safe(int x, int z) {
        for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) if (wet(x + dx, z + dz)) return false;
        return true;
    }

    /** Coffre au bord de l'allée, le plus près possible du foyer. */
    private void chestSpot() {
        int[] best = null;
        double top = -99;
        for (int[] a : c.cols.values()) {
            int x = a[0], z = a[1];
            double t = trailDist(x, z), v = c.u(a) - Math.abs(t - 2.5) * 1.5 + c.hash(x, 1, z) * 0.1;
            if (v <= top || a[4] != 0 || t < 1.9 || t > 5 || from(dais, x, z) < 4 || !safe(x, z) || !c.free(x, F, z) || !c.free(x, F + 1, z) || floorAt(x - c.ox, z - c.oz) != F || !c.free(x - c.ox, F, z - c.oz)) continue;
            top = v;
            best = a;
        }
        if (best == null) { c.chest(); return; }
        c.hang(best[0], F, best[1], CavePass.b(Blocks.CHEST).setValue(ChestBlock.FACING, c.back()));
        g.caveChest = new int[]{best[0], F, best[1]};
        c.used.add(CavePass.k3(best[0] - c.ox, F, best[1] - c.oz));
    }

    /** Établi du forgeron, bac de trempe, soufflet et creuset suspendu. */
    private void tools() {
        if (basin != null) {   // creuset au-dessus du bassin
            int[] a = c.cols.get(FortressGen.xz(basin[0], basin[1]));
            if (a != null && a[2] >= 7) {
                g.put(basin[0], F + 3, basin[1], CavePass.b(Blocks.LAVA_CAULDRON));
                c.used.add(CavePass.k3(basin[0], F + 3, basin[1]));
                for (int y = F + 4; y <= G + a[2]; y++) c.hang(basin[0], y, basin[1], CavePass.b(Blocks.CHAIN));
            }
        }
        int n = 0;
        for (int[] a : near(4.2, 3)) {   // établi : trois postes contre la paroi, ouverts vers l'allée
            Direction d = toward(a);
            Direction q = d.getClockWise();
            int f = c.ft(a), x = a[0], z = a[1];
            boolean ok = true;
            for (int i = -2; i <= 2; i++) {
                int bx = x + q.getStepX() * i, bz = z + q.getStepZ() * i;
                if (floorAt(bx, bz) != f || !clear(bx, bz, 0) || !c.free(bx, f, bz) || !c.free(bx, f + 1, bz) || floorAt(bx + d.getStepX(), bz + d.getStepZ()) != f || !c.free(bx + d.getStepX(), f, bz + d.getStepZ())) ok = false;
            }
            if (!ok) continue;
            if (n == 0) {
                BlockState[] l = {CavePass.b(Blocks.SMITHING_TABLE), CavePass.b(Blocks.CHIPPED_ANVIL).setValue(AnvilBlock.FACING, q), CavePass.b(Blocks.GRINDSTONE).setValue(GrindstoneBlock.FACE, AttachFace.FLOOR).setValue(GrindstoneBlock.FACING, d),
                        CavePass.b(Blocks.WATER_CAULDRON).setValue(LayeredCauldronBlock.LEVEL, 3), trim};
                for (int i = -2; i <= 2; i++) c.hang(x + q.getStepX() * i, f, z + q.getStepZ() * i, l[i + 2]);
                c.hang(x + q.getStepX() * 2, f + 1, z + q.getStepZ() * 2, lantern(false));
            } else {   // soufflet : caisse de cuir entre deux plateaux, tuyère de métal
                for (int i = -1; i <= 1; i++) {
                    int bx = x + q.getStepX() * i, bz = z + q.getStepZ() * i;
                    c.full(bx, f, bz, i == 1 ? slab : CavePass.b(Blocks.BROWN_TERRACOTTA));
                    if (i < 1) c.full(bx, f + 1, bz, i == 0 ? CavePass.b(Blocks.POLISHED_BLACKSTONE_SLAB) : CavePass.b(Blocks.BROWN_TERRACOTTA));
                    if (i == -1) c.full(bx, f + 2, bz, CavePass.b(Blocks.POLISHED_BLACKSTONE_SLAB));
                }
                c.hang(x + q.getStepX() * 2, f, z + q.getStepZ() * 2, CavePass.b(Blocks.LIGHTNING_ROD).setValue(LightningRodBlock.FACING, q));
            }
            for (int i = -2; i <= 2; i++) c.used.add(CavePass.k3(x + q.getStepX() * i + d.getStepX(), f, z + q.getStepZ() * i + d.getStepZ()));
            if (++n == 2) break;
        }
    }

    /** Cases dégagées à {@code d} de l'allée environ, les mieux placées d'abord. */
    private List<int[]> near(double d, double wide) {
        List<int[]> l = c.shuffled();
        l.removeIf(a -> a[4] > 1 || a[2] - a[4] < 4 || !clear(a[0], a[1], 0.4) || Math.abs(trailDist(a[0], a[1]) - d) > wide);
        l.sort((a, b) -> Double.compare(Math.abs(trailDist(a[0], a[1]) - d), Math.abs(trailDist(b[0], b[1]) - d)));
        return l;
    }

    /** Direction de l'allée depuis cette case. */
    private Direction toward(int[] a) {
        int[] b = trail.get(0);
        for (int[] q : trail) if (Math.hypot(q[0] - a[0], q[1] - a[1]) < Math.hypot(b[0] - a[0], b[1] - a[1])) b = q;
        return Direction.getNearest(b[0] - a[0], 0, b[1] - a[1]);
    }

    /** Râteliers : lances dressées entre deux montants. */
    private void racks() {
        List<int[]> done = new ArrayList<>();
        for (int[] a : c.shuffled()) {
            if (done.size() >= 3) break;
            if (a[4] > 1 || a[2] - a[4] < 4 || !clear(a[0], a[1], 1.2)) continue;
            boolean close = false;
            for (int[] q : done) if (Math.hypot(q[0] - a[0], q[1] - a[1]) < 5) close = true;
            Direction d = toward(a), q = d.getClockWise();
            int f = c.ft(a);
            for (int i = -2; i <= 2; i++) {
                int x = a[0] + q.getStepX() * i, z = a[1] + q.getStepZ() * i;
                if (floorAt(x, z) != f || !c.free(x, f, z) || !c.free(x, f + 1, z) || !clear(x, z, 0.3)) close = true;
            }
            if (close) continue;
            done.add(a);
            for (int i = -2; i <= 2; i++) {
                int x = a[0] + q.getStepX() * i, z = a[1] + q.getStepZ() * i;
                if (Math.abs(i) == 2) { c.full(x, f, z, trim); c.full(x, f + 1, z, carved); c.full(x, f + 2, z, slab); continue; }
                c.full(x, f, z, slab.setValue(SlabBlock.TYPE, SlabType.TOP));
                if (r.nextInt(5) > 0) c.hang(x, f + 1, z, CavePass.b(Blocks.LIGHTNING_ROD).setValue(LightningRodBlock.FACING, Direction.UP));
            }
        }
    }

    /** Fissures rougeoyantes dans la roche, de plus en plus rares loin du haut-fourneau. */
    private void embers() {
        for (int[] a : skin(F + 1)) {
            double d = Math.hypot(c.X(fu, 0) - a[0], c.Z(fu, 0) - a[2]), v = Math.abs(c.noise3(a[0], a[1], a[2], 0.2, 83) - 0.5);
            if (d < 13 && v < 0.035 * (1 - d / 16) && !c.used.contains(CavePass.k3(a[0], a[1], a[2]))) g.put(a[0], a[1], a[2], CavePass.b(Blocks.MAGMA_BLOCK));
        }
    }

    /** Tas de charbon, de minerai brut et de lingots au pied des parois. */
    private void heaps() {
        List<int[]> done = new ArrayList<>();
        for (int[] a : c.shuffled()) {
            if (done.size() >= 5) break;
            if (a[4] > 1 || a[2] - a[4] < 4 || !clear(a[0], a[1], 1) || c.e(a[0], a[1]) > 0.5) continue;
            boolean close = false;
            for (int[] q : done) if (Math.hypot(q[0] - a[0], q[1] - a[1]) < 5) close = true;
            if (close) continue;
            int kind = done.size() % 3;
            done.add(a);
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
                int x = a[0] + dx, z = a[1] + dz, f = floorAt(x, z);
                double h = 2.3 - Math.hypot(dx, dz) * 1.2 + (c.hash(x, 12, z) - 0.5) * 0.9;
                if (f < 0 || h < 0.5 || !clear(x, z, 0)) continue;
                if (kind == 0 && Math.round(h) < 2 && c.hash(x, 13, z) < 0.6) { c.full(x, f, z, CavePass.b(Blocks.BLACKSTONE_SLAB)); continue; }
                for (int k = 0; k < (int) Math.round(h); k++) c.full(x, f + k, z, CavePass.b(kind == 0 ? c.hash(x, k, z) < 0.3 ? Blocks.COAL_BLOCK : c.hash(x, k, z) < 0.65 ? Blocks.BLACKSTONE : Blocks.SMOOTH_BASALT : kind == 1 ? r.nextInt(3) == 0 ? Blocks.TUFF : Blocks.RAW_IRON_BLOCK : r.nextInt(3) == 0 ? Blocks.RAW_COPPER_BLOCK : Blocks.CUT_COPPER));
            }
        }
    }
}
