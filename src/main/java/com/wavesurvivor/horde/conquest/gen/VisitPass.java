package com.wavesurvivor.horde.conquest.gen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * 2.4 — LIEUX VISITABLES de la montagne : les tours au pied de la façade et le donjon du sommet sont creusés (porte, étages, échelle,
 * meubles, coffre en haut), et un hameau abandonné se niche sur les pentes : une à trois maisons à grenier, une ruine, un puits.
 * Une tour n'est creusée que si elle est pleine de bout en bout : ses murs restent donc étanches et n'ouvrent jamais sur le château.
 * Les maisons sont posées sur un sol que l'on peut rejoindre à pied depuis la cour. Tirages dérivés : le plan ne change pas.
 * Règles en jeu (coffres, habitants, grille du donjon) : {@code ConquestHouses}.
 */
final class VisitPass {

    private static final int G = FortressGen.G, NONE = Integer.MIN_VALUE;

    /** Matières d'une maison : soubassement, mur, poteau, plancher, tuiles (escalier et bloc plein), voilage, meuble du thème. */
    record Pal(BlockState base, BlockState wall, BlockState post, BlockState floor, BlockState tile, BlockState full, BlockState cloth, BlockState accent) { }

    private final FortressGen g;
    private final MountainShaper m;
    private final long seed;
    private final Random r;
    private final String th;
    final Pal p;
    private final boolean flat, ruined;
    /** Cases vidées : rien ne doit y rester accroché. */
    private final Set<Long> carved = new HashSet<>();
    private final List<FortressGen.Attach> late = new ArrayList<>();

    VisitPass(FortressGen g, long seed) {
        this.g = g;
        this.m = g.mountainShaper;
        this.seed = seed;
        this.r = new Random(seed ^ 0x70B5L);
        this.th = g.theme.id;
        this.flat = "desert".equals(th);
        this.ruined = "ruins".equals(th);
        this.p = switch (th) {
            case "stone" -> pal(Blocks.COBBLESTONE, Blocks.WHITE_TERRACOTTA, Blocks.DARK_OAK_LOG, Blocks.SPRUCE_PLANKS, Blocks.MANGROVE_STAIRS, Blocks.MANGROVE_PLANKS, Blocks.RED_WOOL, Blocks.HAY_BLOCK);
            case "nether" -> pal(Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.NETHER_BRICKS, Blocks.POLISHED_BASALT, Blocks.CRIMSON_PLANKS, Blocks.RED_NETHER_BRICK_STAIRS, Blocks.RED_NETHER_BRICKS, Blocks.RED_WOOL, Blocks.GILDED_BLACKSTONE);
            case "frost" -> pal(Blocks.COBBLED_DEEPSLATE, Blocks.SPRUCE_PLANKS, Blocks.STRIPPED_SPRUCE_LOG, Blocks.SPRUCE_PLANKS, Blocks.DEEPSLATE_TILE_STAIRS, Blocks.DEEPSLATE_TILES, Blocks.LIGHT_BLUE_WOOL, Blocks.SNOW_BLOCK);
            case "desert" -> pal(Blocks.CUT_SANDSTONE, Blocks.MUD_BRICKS, Blocks.STRIPPED_ACACIA_LOG, Blocks.ACACIA_PLANKS, Blocks.SMOOTH_SANDSTONE_STAIRS, Blocks.SMOOTH_SANDSTONE, Blocks.ORANGE_WOOL, Blocks.HAY_BLOCK);
            case "ruins" -> pal(Blocks.MOSSY_COBBLESTONE, Blocks.MOSSY_STONE_BRICKS, Blocks.STRIPPED_DARK_OAK_LOG, Blocks.JUNGLE_PLANKS, Blocks.DEEPSLATE_TILE_STAIRS, Blocks.DEEPSLATE_TILES, Blocks.GREEN_WOOL, Blocks.MOSS_BLOCK);
            case "rift" -> pal(Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.END_STONE_BRICKS, Blocks.PURPUR_PILLAR, Blocks.WARPED_PLANKS, Blocks.PURPUR_STAIRS, Blocks.PURPUR_BLOCK, Blocks.PURPLE_WOOL, Blocks.AMETHYST_BLOCK);
            default -> new Pal(g.r("wall"), g.r("wall2"), b(Blocks.DARK_OAK_LOG), g.r("wood"), b(Blocks.DARK_OAK_STAIRS), g.r("roof"), b(Blocks.RED_WOOL), b(Blocks.HAY_BLOCK));
        };
    }

    private static Pal pal(Block base, Block wall, Block post, Block floor, Block tile, Block full, Block cloth, Block accent) {
        return new Pal(b(base), b(wall), b(post), b(floor), b(tile), b(full), b(cloth), b(accent));
    }

    private static BlockState b(Block k) { return k.defaultBlockState(); }

    private static long k3(int x, int y, int z) { return BlockPos.asLong(x, y, z); }

    void run() {
        survey();
        towers();
        keep();
        hamlet();
        new HermitPass(g, this, seed).run();   // l'ermite et son sentier : après le hameau, qu'ils contournent
        flush();
    }

    /** Retire ce qui pendait dans les ouvertures, puis accroche le reste. */
    void flush() {
        g.attach.removeIf(a -> carved.contains(k3(a.x(), a.y(), a.z())));   // liane ou bannière restée dans une ouverture
        g.attach.addAll(late);
    }

    /** Garde un seul objet par case (le premier posé), libre et tenu : rien ne flotte ni ne tombe en objet à la construction. */
    void tidy() {
        java.util.Map<Long, FortressGen.Attach> at = new java.util.LinkedHashMap<>();
        for (FortressGen.Attach a : late) if (g.emptyAny(a.x(), a.y(), a.z())) at.putIfAbsent(k3(a.x(), a.y(), a.z()), a);
        boolean again = true;
        while (again) again = at.values().removeIf(a -> {
            BlockState s = a.state();
            if (s.is(Blocks.LADDER) || s.is(Blocks.COBWEB) || s.getBlock() instanceof WallTorchBlock || s.getBlock() instanceof WallBannerBlock) return false;
            boolean hung = s.is(Blocks.CHAIN) || s.getBlock() instanceof LanternBlock && s.getValue(LanternBlock.HANGING);
            if (!hung) return !solid(a.x(), a.y() - 1, a.z());
            FortressGen.Attach up = at.get(k3(a.x(), a.y() + 1, a.z()));
            BlockState roof = g.getAny(a.x(), a.y() + 1, a.z());
            boolean held = roof != null && roof.isFaceSturdy(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO, Direction.DOWN, SupportType.CENTER);
            return !held && (up == null || !up.state().is(Blocks.CHAIN));
        });
        late.clear();
        late.addAll(at.values());
    }

    // ─── Outils ───

    void air(int x, int y, int z) {
        g.put(x, y, z, null);
        carved.add(k3(x, y, z));
    }

    void hang(int x, int y, int z, BlockState s) { late.add(new FortressGen.Attach(x, y, z, s, false)); }

    boolean solid(int x, int y, int z) {
        BlockState s = g.getAny(x, y, z);
        return s != null && s.isSolid();
    }

    /** Rien, ou une petite plante : on passe et on peut l'enlever. */
    boolean clear(int x, int y, int z) {
        BlockState s = g.getAny(x, y, z);
        return s == null || !(s.getBlock() instanceof LiquidBlock) && (g.pass(s) == 1 || s.getBlock() instanceof SnowLayerBlock || s.getBlock() instanceof CarpetBlock);
    }

    BlockState lantern(boolean hanging) {
        return b(g.theme.wallTorch().is(Blocks.SOUL_WALL_TORCH) ? Blocks.SOUL_LANTERN : Blocks.LANTERN).setValue(LanternBlock.HANGING, hanging);
    }

    BlockState box(boolean barrel, Direction face) {
        return barrel ? b(Blocks.BARREL).setValue(BarrelBlock.FACING, Direction.UP) : b(Blocks.CHEST).setValue(ChestBlock.FACING, face);
    }

    BlockState carpet() { return g.r("carpet"); }

    // ─── 1. Tours et donjon ───

    /** Tours du rez-de-chaussée : celles qui touchent la cour. La première ouverte garde le coffre, l'autre un tonneau de vivres. */
    private void towers() {
        boolean barrel = false;
        List<int[]> l = new ArrayList<>(g.groundTowers);
        Collections.shuffle(l, r);
        for (int[] t : l) {
            int side = Integer.signum(t[0] - m.XC);
            int[][] dirs = {{0, 1}, {side, 0}, {-side, 0}};
            double R = t[2] / 10.0;
            // Une salle mord parfois sur l'arrière d'une grande tour : on creuse alors plus petit, un bloc plus en avant
            if (hollow(t[0], t[1], R, 0, false, G - 1, t[3], dirs, false, "tower", barrel)
                    || R > 4 && (hollow(t[0], t[1] + 1, R - 1, 1, false, G - 1, t[3], dirs, false, "tower", barrel)
                    || hollow(t[0], t[1] + 1, R - 1.5, 1.5, false, G - 1, t[3], dirs, false, "tower", barrel))) barrel = true;
        }
    }

    private void keep() {
        int[] k = g.keepAt;
        if (k == null) return;
        boolean square = g.model == FortressGen.Model.PYRAMID;
        int yS = g.summitY, s = Integer.signum(g.summitX - k[0]);
        if (!hollow(k[0], k[1], 5.5, 0, square, yS, yS + (square ? 18 : 15), new int[][]{{s, 0}}, true, "keep", false)) return;
        // Allée entre le donjon et l'arène, passage dans le mur de l'arène fermé par une grille : elle se lève quand le Boss est vaincu
        double R = g.summitR;
        int gx = g.summitX - s * (int) Math.round(Math.sqrt((R + 1.2) * (R + 1.2) - 9));
        for (int x = k[0] + 7 * s; (g.summitX - x) * s > R - 3; x += s)
            for (int z = k[1] - 1; z <= k[1] + 1; z++) {
                double d = Math.hypot(x - g.summitX, z - g.summitZ);
                if (d <= R + 0.5) continue;   // le sol de l'arène reste tel quel
                for (int y = yS + 1; y <= yS + 3; y++) air(x, y, z);
                if (d > R + 2) for (int y = yS + 4; y <= yS + 5; y++) air(x, y, z);
                else g.put(x, yS + 4, z, g.fr("f_light"));   // linteau
                g.put(x, yS, z, g.r("floor2"));
                if (g.emptyAny(x, yS - 1, z)) g.put(x, yS - 1, z, g.r("wall"));
            }
        for (int z = k[1] - 1; z <= k[1] + 1; z++)
            for (int y = yS + 1; y <= yS + 3; y++) {
                g.put(gx, y, z, b(Blocks.IRON_BARS));
                g.connectables.add(new int[]{gx, y, z});
                g.keepGate.add(new int[]{gx, y, z});
            }
        for (int e : new int[]{-2, 2}) for (int y = yS + 1; y <= yS + 4; y++) if (!solid(gx, y, k[1] + e)) g.put(gx, y, k[1] + e, g.fr("f_light"));
    }

    private static boolean inside(int dx, int dz, double R, boolean square) {
        return square ? Math.abs(dx) <= 4 && Math.abs(dz) <= 4 : Math.hypot(dx, dz) <= R - 0.91;
    }

    /**
     * Creuse une tour : murs gardés, 2 à 4 niveaux reliés par une échelle en face de la porte, meubles le long des murs, coffre tout en haut.
     * @param y0 sol du bas (bloc plein) ; {@code yt} plafond ; {@code shift} : décalage vers l'avant par rapport au fût (rayon + décalage) ; {@code sure} : porte imposée, sans contrôle du terrain devant.
     */
    boolean hollow(int cx, int cz, double R, double shift, boolean square, int y0, int yt, int[][] dirs, boolean sure, String kind, boolean barrel) {
        int rr = (int) Math.ceil(R), ri = 0;
        while (inside(ri + 1, 0, R, square)) ri++;
        if (!square) for (int dx = -rr; dx <= rr; dx++) for (int dz = -rr; dz <= rr; dz++) {
            if (Math.hypot(dx, dz) > R) continue;
            for (int y = y0; y <= yt; y++) if (!solid(cx + dx, y, cz + dz) || y > y0 && inside(dx, dz, R, false) && !sure && !g.outside(cx + dx, y, cz + dz)) return false;   // une salle ou une galerie la traverse : on n'y touche pas
        }
        int out = 0;   // dernière case du talus, dans l'axe de la porte
        int[] d = null;
        for (int[] c : dirs) {
            out = square ? 6 : (int) Math.floor(R + shift + 1.3) - (shift > 0 ? c[1] : 0);
            boolean ok = c[0] != 0 || c[1] != 0;
            for (int k = 1; k <= 3 && ok && !sure; k++) {   // devant : plat, ou un éboulis bas dans lequel on taille trois marches
                int h = surf(cx + c[0] * (out + k), cz + c[1] * (out + k));
                ok = h >= y0 && h <= y0 + 2 + k && !dug.contains(FortressGen.xz(cx + c[0] * (out + k), cz + c[1] * (out + k)));
                if (k == 3) ok &= h <= y0 + 3 && walk[I(cx + c[0] * (out + k), cz + c[1] * (out + k))];   // on y vient à pied depuis la cour
            }
            if (ok) { d = c; break; }
        }
        if (d == null) return false;
        if (!sure) for (int k = 1; k <= 3; k++) for (int w = -1; w <= 1; w++) {
            int x = cx + d[0] * (out + k) - d[1] * w, z = cz + d[1] * (out + k) + d[0] * w, h = surf(x, z);
            g.visitCols.add(FortressGen.xz(x, z));
            if (w != 0 || h == NONE) continue;
            int step = Math.min(h, y0 + k - 1);
            for (int y = step + 1; y <= Math.max(h + 1, step + 3); y++) air(x, y, z);
            if (!solid(x, step, z)) g.put(x, step, z, p.base);
        }
        int px = -d[1], pz = d[0], n = Math.max(2, Math.min(4, (int) Math.round((yt - y0) / 6.5)));
        int[] fl = new int[n + 1];
        for (int i = 0; i <= n; i++) fl[i] = y0 + Math.round(i * (yt - y0) / (float) n);
        BlockState wood = g.r("wood");
        Set<Long> cells = new HashSet<>();
        for (int dx = -ri; dx <= ri; dx++) for (int dz = -ri; dz <= ri; dz++) {
            if (!inside(dx, dz, R, square)) continue;
            for (int y = y0; y <= yt; y++) {
                boolean floor = false;
                for (int f : fl) floor |= f == y;
                if (floor) g.put(cx + dx, y, cz + dz, y == y0 ? g.r("floor2") : wood);
                else { air(cx + dx, y, cz + dz); cells.add(k3(cx + dx, y, cz + dz)); }
            }
        }
        // Porte de 1 × 2 dans l'axe, encadrée, deux torches dehors
        for (int k = ri + 1; k <= out; k++) {
            int x = cx + d[0] * k, z = cz + d[1] * k;
            for (int y = y0 + 1; y <= y0 + 2; y++) air(x, y, z);
            if (!solid(x, y0, z)) g.put(x, y0, z, g.r("floor2"));
        }
        BlockState trim = g.fr("f_trim");
        for (int e : new int[]{-1, 1}) {
            int k = out + 1;
            while (k > ri + 1 && !solid(cx + d[0] * (k - 1) + px * e, y0 + 2, cz + d[1] * (k - 1) + pz * e)) k--;
            int x = cx + d[0] * k + px * e, z = cz + d[1] * k + pz * e;
            if (k <= ri + 1 || !clear(x, y0 + 2, z)) continue;
            g.put(x - d[0], y0 + 2, z - d[1], trim);
            air(x, y0 + 2, z);
            hang(x, y0 + 2, z, g.theme.wallTorch().setValue(WallTorchBlock.FACING, Direction.fromDelta(d[0], 0, d[1])));
        }
        // Échelle en face de la porte
        int lx = cx - d[0] * ri, lz = cz - d[1] * ri;
        for (int y = y0 + 1; y <= fl[n - 1] + 1; y++) {
            air(lx, y, lz);
            if (!solid(lx - d[0], y, lz - d[1])) g.put(lx - d[0], y, lz - d[1], trim);
            hang(lx, y, lz, b(Blocks.LADDER).setValue(LadderBlock.FACING, Direction.fromDelta(d[0], 0, d[1])));
        }
        List<int[]> spots = new ArrayList<>();
        int[] chest = null;
        for (int i = 0; i < n; i++) {
            int y = fl[i] + 1;
            hang(cx, fl[i + 1] - 1, cz, lantern(true));
            if (i > 0 || ri > 3) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++)
                if (ri > 2 && (cx + dx != lx || cz + dz != lz)) hang(cx + dx, y, cz + dz, carpet());
            boolean top = i == n - 1;
            if (ri > 3) for (int w : new int[]{-2, 2}) {   // grande salle : deux tables éclairées de part et d'autre du tapis
                int x = cx + px * w, z = cz + pz * w;
                g.put(x, y, z, wood);
                hang(x, y + 1, z, b(Blocks.CANDLE).setValue(CandleBlock.CANDLES, 3).setValue(CandleBlock.LIT, true));
                for (int o : new int[]{-1, 1}) g.put(x + d[0] * o, y, z + d[1] * o, p.tile.setValue(StairBlock.FACING, Direction.fromDelta(d[0] * o, 0, d[1] * o)));
            }
            int e = r.nextBoolean() ? 1 : -1;
            Set<Long> taken = new HashSet<>();
            if (top) {
                chest = new int[]{cx + px * ri * e, y, cz + pz * ri * e};
                g.put(chest[0], y, chest[2], box(barrel, Direction.fromDelta(-px * e, 0, -pz * e)));
                taken.add(k3(chest[0], 0, chest[2]));
            }
            furnish(cx, cz, R, square, ri, d, y, fl[i + 1] - 1, top ? 2 : i == 0 ? 0 : 1, taken);
            spots.add(new int[]{cx, y, cz});
            if (ri > 3) spots.add(new int[]{cx + d[0], y, cz + d[1]});
        }
        int[] door = {cx + d[0] * (out + 1), y0 + 1, cz + d[1] * (out + 1)};
        g.visits.add(new FortressGen.Visit(kind, door, chest, barrel, spots, cells));
        return true;
    }

    /** Meubles contre le mur, jamais dans l'axe porte - échelle. {@code role} : 0 corps de garde, 1 étude, 2 chambre du haut. */
    private void furnish(int cx, int cz, double R, boolean square, int ri, int[] d, int y, int yTop, int role, Set<Long> taken) {
        List<int[]> edge = new ArrayList<>();
        for (int dx = -ri; dx <= ri; dx++) for (int dz = -ri; dz <= ri; dz++) {
            if (!inside(dx, dz, R, square) || taken.contains(k3(cx + dx, 0, cz + dz))) continue;
            if (d[0] != 0 ? Math.abs(dz) < (ri > 2 ? 2 : 1) : Math.abs(dx) < (ri > 2 ? 2 : 1)) continue;
            if (inside(dx + 1, dz, R, square) && inside(dx - 1, dz, R, square) && inside(dx, dz + 1, R, square) && inside(dx, dz - 1, R, square)) continue;
            edge.add(new int[]{dx, dz});
        }
        Collections.shuffle(edge, r);
        int max = Math.max(2, edge.size() * 3 / 5);
        for (int i = 0; i < edge.size() && i < max; i++) {
            int dx = edge.get(i)[0], dz = edge.get(i)[1], x = cx + dx, z = cz + dz;
            Direction in = Math.abs(dx) >= Math.abs(dz) ? (dx > 0 ? Direction.WEST : Direction.EAST) : (dz > 0 ? Direction.NORTH : Direction.SOUTH);
            piece(x, y, z, in, role, i, yTop);
        }
    }

    private void piece(int x, int y, int z, Direction in, int role, int i, int yTop) {
        switch (role * 10 + i % 5) {
            case 0 -> g.put(x, y, z, b(Blocks.CRAFTING_TABLE));
            case 1 -> { g.put(x, y, z, p.accent); if (y + 1 < yTop && r.nextBoolean()) g.put(x, y + 1, z, p.accent); }
            case 2 -> hang(x, y, z, b(Blocks.GRINDSTONE).setValue(GrindstoneBlock.FACE, AttachFace.FLOOR).setValue(GrindstoneBlock.FACING, in));
            case 3 -> { g.put(x, y, z, g.r("wood")); hang(x, y + 1, z, b(Blocks.CANDLE).setValue(CandleBlock.CANDLES, 1 + r.nextInt(3)).setValue(CandleBlock.LIT, true)); }
            case 4 -> g.put(x, y, z, b(Blocks.CAULDRON));
            case 10, 13 -> { for (int k = 0; k < 2 + r.nextInt(2); k++) if (y + k < yTop) g.put(x, y + k, z, b(Blocks.BOOKSHELF)); }
            case 11 -> g.put(x, y, z, b(Blocks.CARTOGRAPHY_TABLE));
            case 12 -> hang(x, y, z, b(Blocks.LECTERN).setValue(LecternBlock.FACING, in));
            case 14, 20 -> { g.put(x, y, z, p.cloth); hang(x, y + 1, z, carpet()); }   // couchette
            case 21 -> { g.put(x, y, z, b(Blocks.BOOKSHELF)); hang(x, y + 1, z, b(Blocks.CANDLE).setValue(CandleBlock.CANDLES, 3).setValue(CandleBlock.LIT, true)); }
            case 22 -> g.put(x, y, z, p.accent);
            case 23 -> { g.put(x, y, z, g.r("wood")); hang(x, y + 1, z, b(Blocks.SKELETON_SKULL).setValue(SkullBlock.ROTATION, r.nextInt(16))); }
            default -> hang(x, y, z, b(Blocks.COBWEB));
        }
    }

    // ─── 2. Hameau ───

    int x0, z0, nx, nz;
    int[] surf;
    boolean[] walk;
    private Set<Long> dug;

    int I(int x, int z) { return x < x0 || z < z0 || x >= x0 + nx || z >= z0 + nz ? -1 : (x - x0) * nz + z - z0; }

    /** Dernier bloc plein du sol naturel, ou {@link #NONE} (vide, bâtiment, liquide). */
    int surf(int x, int z) { int i = I(x, z); return i < 0 ? NONE : surf[i]; }

    /** Une place de maison : milieu du mur de façade, direction de la porte, profondeur, premier niveau d'air, coût du terrain. */
    record Site(int x, int z, int dx, int dz, int f, double cost) {
        int X(int u, int v) { return x - dz * u - dx * v; }

        int Z(int u, int v) { return z + dx * u - dz * v; }

        int cx() { return x - dx * 3; }

        int cz() { return z - dz * 3; }
    }

    private static final int DEPTH = 7;

    /** Hauteur du sol et cases que l'on rejoint à pied depuis la cour (une marche d'un bloc au plus, dans les deux sens). */
    void survey() {
        x0 = m.xmin; z0 = m.zmin;
        nx = m.xmax - m.xmin + 1; nz = m.zmax - m.zmin + 1;
        surf = new int[nx * nz];
        walk = new boolean[nx * nz];
        for (int x = x0; x < x0 + nx; x++) for (int z = z0; z < z0 + nz; z++) {
            int y = G - 1 + Math.max(0, m.top(x, z)), i = I(x, z);
            surf[i] = NONE;
            if (m.depth(x, z) <= 0 || !solid(x, y, z) || !clear(x, y + 1, z) || !clear(x, y + 2, z)) continue;
            surf[i] = y;
        }
        java.util.ArrayDeque<int[]> q = new java.util.ArrayDeque<>();
        for (int x = m.XC - 3; x <= m.XC + 3; x++) for (int z = m.ZE + 7; z <= m.ZE + 9; z++) if (surf(x, z) != NONE) { walk[I(x, z)] = true; q.add(new int[]{x, z}); }
        while (!q.isEmpty()) {
            int[] c = q.poll();
            for (int[] o : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                int x = c[0] + o[0], z = c[1] + o[1], i = I(x, z);
                if (i < 0 || walk[i] || surf[i] == NONE || Math.abs(surf[i] - surf(c[0], c[1])) > 1) continue;
                walk[i] = true;
                q.add(new int[]{x, z});
            }
        }
        dug = new HashSet<>(g.lairCols);
        for (long c : g.caveCells) dug.add(FortressGen.xz(BlockPos.getX(c), BlockPos.getZ(c)));
    }

    private Set<Long> cave;

    /** Colonne de la grotte secrète (ses puits descendent sous le sol). */
    boolean caveAt(int x, int z) {
        if (cave == null) {
            cave = new HashSet<>();
            for (long c : g.caveCells) cave.add(FortressGen.xz(BlockPos.getX(c), BlockPos.getZ(c)));
        }
        for (int dx = -2; dx <= 2; dx += 2) for (int dz = -2; dz <= 2; dz += 2) if (cave.contains(FortressGen.xz(x + dx, z + dz))) return true;
        return false;
    }

    boolean banned(int x, int z) {
        if (x >= m.X0 - 9 && x <= m.XE + 9 && z >= m.Z0 - 9 && z <= m.ZE + 12 || g.flatAt(x, z)) return true;
        int[] b = g.gardenBox;
        if (b != null && x >= b[0] - 4 && x <= b[2] + 4 && z >= b[1] - 4 && z <= b[3] + 4) return true;
        if (g.lairMouth != null && Math.hypot(x - g.lairMouth[0], z - g.lairMouth[2]) < 9) return true;
        return dug.contains(FortressGen.xz(x, z)) || m.depth(x, z) < 3;
    }

    Site site(int x, int z, int dx, int dz) {
        int h = surf(x + dx, z + dz);
        if (h == NONE || !walk[I(x + dx, z + dz)]) return null;
        Site s = new Site(x, z, dx, dz, h + 1, 0);
        for (int v = -3; v < 0; v++) for (int u = -1; u <= 1; u++) {   // devant la porte : presque plat, et on y vient à pied
            int X = s.X(u, v), Z = s.Z(u, v), y = surf(X, Z);
            if (y == NONE || !walk[I(X, Z)] || Math.abs(y - h) > 1) return null;
        }
        double cost = 0;
        for (int v = -1; v <= DEPTH; v++) for (int u = -4; u <= 4; u++) {
            int X = s.X(u, v), Z = s.Z(u, v), y = surf(X, Z);
            boolean in = Math.abs(u) <= 3 && v >= 0 && v < DEPTH;
            if (banned(X, Z)) return null;
            if (y == NONE || y > h + (in ? 4 : 7) || y < h - (in ? 4 : 7)) return null;
            if (in) cost += y > h ? y - h : (h - y) * 1.3;
        }
        for (int v = -1; v <= DEPTH; v++) for (int u = -4; u <= 4; u++)
            for (int y = surf(s.X(u, v), s.Z(u, v)) + 1; y <= h + 11; y++) if (!clear(s.X(u, v), y, s.Z(u, v))) return null;
        return new Site(x, z, dx, dz, h + 1, cost);
    }

    private void hamlet() {
        List<Site> all = new ArrayList<>();
        for (int x = x0 + 5; x < x0 + nx - 5; x++) for (int z = z0 + 5; z < z0 + nz - 5; z++) {
            if (banned(x, z)) continue;
            for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                Site s = site(x, z, d[0], d[1]);
                if (s != null) all.add(new Site(s.x, s.z, s.dx, s.dz, s.f, s.cost + r.nextInt(14)));
            }
        }
        g.houseSites = all.size();
        if (all.isEmpty()) return;
        all.sort(java.util.Comparator.comparingDouble(Site::cost));
        // Le meilleur groupe : une première maison, puis jusqu'à trois voisines à portée de voix
        List<Site> best = List.of();
        double score = 1e9;
        for (int k = 0; k < Math.min(24, all.size()); k++) {
            List<Site> grp = new ArrayList<>(List.of(all.get(k * Math.max(1, Math.min(all.size(), 240) / 24))));
            Site a = grp.get(0);
            for (Site s : all) {
                if (grp.size() == 4) break;
                double da = Math.hypot(s.cx() - a.cx(), s.cz() - a.cz());
                if (da > 30 || Math.abs(s.f - a.f) > 12) continue;
                boolean ok = true;
                for (Site o : grp) ok &= Math.max(Math.abs(s.cx() - o.cx()), Math.abs(s.cz() - o.cz())) >= 13;
                if (ok) grp.add(s);
            }
            double c = -120 * grp.size();
            for (Site s : grp) c += s.cost;
            if (c < score) { score = c; best = grp; }
        }
        int ruin = best.size() >= 2 ? best.size() - 1 : -1, chest = 0;   // la place la plus accidentée porte la ruine
        for (int i = 0; i < best.size(); i++) {
            if (i == ruin) ruin(best.get(i));
            else house(best.get(i), i != chest);
            reserve(best.get(i));
        }
        if (best.size() >= 2) well(best);
    }

    void reserve(Site s) {
        for (int v = -3; v <= DEPTH + 1; v++) for (int u = -5; u <= 5; u++) if (v >= -1 || Math.abs(u) <= 2) g.visitCols.add(FortressGen.xz(s.X(u, v), s.Z(u, v)));
    }

    /** Sol plein, fondations jusqu'au terrain, volume vidé. */
    void ground(Site s, int high) {
        for (int v = 0; v < DEPTH; v++) for (int u = -3; u <= 3; u++) {
            int X = s.X(u, v), Z = s.Z(u, v);
            for (int y = s.f; y <= s.f + high; y++) air(X, y, Z);
            g.put(X, s.f - 1, Z, Math.abs(u) == 3 || v == 0 || v == DEPTH - 1 ? p.base : p.floor);
            for (int y = s.f - 2; y >= s.f - 7 && !solid(X, y, Z); y--) g.put(X, y, Z, p.base);
        }
        for (int v = -3; v < 0; v++) for (int u = -1; u <= 1; u++)   // devant la porte : ni herbe ni neige
            for (int y = surf(s.X(u, v), s.Z(u, v)) + 1; y <= s.f + 2; y++) air(s.X(u, v), y, s.Z(u, v));
    }

    private Direction toU(Site s, int sign) { return Direction.fromDelta(-s.dz * sign, 0, s.dx * sign); }

    BlockState post(Direction.Axis a) { return p.post.hasProperty(RotatedPillarBlock.AXIS) ? p.post.setValue(RotatedPillarBlock.AXIS, a) : p.post; }

    /** Maison à colombages : pièce du bas, échelle, grenier sous le toit (terrasse et auvent dans le désert). */
    private void house(Site s, boolean barrel) {
        int f = s.f, B = DEPTH - 1;
        Direction out = Direction.fromDelta(s.dx, 0, s.dz), in = out.getOpposite();
        ground(s, 9);
        Set<Long> cells = new HashSet<>();
        for (int v = 0; v <= B; v++) for (int u = -3; u <= 3; u++) {
            int X = s.X(u, v), Z = s.Z(u, v);
            boolean side = Math.abs(u) == 3, end = v == 0 || v == B, corner = side && end;
            if (side || end) {
                for (int y = f; y <= f + 3; y++) g.put(X, y, Z, corner ? post(Direction.Axis.Y) : y == f || r.nextInt(14) == 0 ? p.base : p.wall);
                g.put(X, f + 4, Z, corner ? post(Direction.Axis.Y) : post(side ? out.getAxis() : out.getClockWise().getAxis()));   // sablière
            } else {
                g.put(X, f + 4, Z, p.floor);
                for (int y = f; y <= f + 3; y++) cells.add(k3(X, y, Z));
            }
        }
        air(s.X(0, 0), f, s.Z(0, 0));
        air(s.X(0, 0), f + 1, s.Z(0, 0));
        for (int[] w : new int[][]{{-3, 3}, {3, 3}, {-2, 0}, {2, 0}, {-3, 1}, {3, 1}}) {   // fenêtres, seulement là où la pente ne les bouche pas
            int X = s.X(w[0], w[1]), Z = s.Z(w[0], w[1]);
            int ox = w[1] == 0 ? s.dx : -s.dz * Integer.signum(w[0]), oz = w[1] == 0 ? s.dz : s.dx * Integer.signum(w[0]);
            if (!clear(X + ox, f + 1, Z + oz) || w[1] == 1 && r.nextBoolean()) continue;
            boolean pane = r.nextInt(3) > 0;   // sinon la vitre est cassée
            g.put(X, f + 1, Z, pane ? b(Blocks.GLASS_PANE) : b(Blocks.IRON_BARS));
            g.connectables.add(new int[]{X, f + 1, Z});
        }
        if (flat) terrace(s, f, cells); else roof(s, f, cells);
        // Échelle au fond, dans l'axe de la porte
        for (int y = f; y <= f + 5; y++) {
            air(s.X(0, B - 1), y, s.Z(0, B - 1));
            if (y <= f + 4 || !flat) hang(s.X(0, B - 1), y, s.Z(0, B - 1), b(Blocks.LADDER).setValue(LadderBlock.FACING, out));
        }
        // Meubles : poêle et sa cheminée, table et chaise, couchette, étagère, caisses
        int e = r.nextBoolean() ? 1 : -1;
        g.put(s.X(-2 * e, B - 1), f, s.Z(-2 * e, B - 1), b(Blocks.SMOKER).setValue(AbstractFurnaceBlock.FACING, out));
        for (int y = f + 1; y <= f + (flat ? 6 : 8); y++) g.put(s.X(-2 * e, B - 1), y, s.Z(-2 * e, B - 1), p.base);
        g.put(s.X(2 * e, B - 1), f, s.Z(2 * e, B - 1), b(Blocks.WHITE_WOOL));   // oreiller
        g.put(s.X(2 * e, B - 2), f, s.Z(2 * e, B - 2), p.cloth);
        hang(s.X(2 * e, B - 2), f + 1, s.Z(2 * e, B - 2), carpet());
        g.put(s.X(-2 * e, 3), f, s.Z(-2 * e, 3), p.floor);
        hang(s.X(-2 * e, 3), f + 1, s.Z(-2 * e, 3), r.nextBoolean() ? b(Blocks.POTTED_DEAD_BUSH) : b(Blocks.CANDLE).setValue(CandleBlock.CANDLES, 2).setValue(CandleBlock.LIT, true));
        g.put(s.X(-2 * e, 2), f, s.Z(-2 * e, 2), p.tile.setValue(StairBlock.FACING, out));
        for (int k = 0; k < 2; k++) g.put(s.X(2 * e, 1), f + k, s.Z(2 * e, 1), b(Blocks.BOOKSHELF));
        g.put(s.X(-2 * e, 1), f, s.Z(-2 * e, 1), p.accent);
        hang(s.X(2 * e, 2), f + 3, s.Z(2 * e, 2), b(Blocks.COBWEB));
        hang(s.X(0, 2), f + 3, s.Z(0, 2), lantern(true));
        // Coffre à l'étage, face à l'échelle
        int[] chest = {s.X(0, 1), f + 5, s.Z(0, 1)};
        g.put(chest[0], chest[1], chest[2], box(barrel, in));
        List<int[]> spots = new ArrayList<>(List.of(new int[]{s.X(0, 3), f, s.Z(0, 3)}, new int[]{s.X(e, 3), f, s.Z(e, 3)}, new int[]{s.X(0, 3), f + 5, s.Z(0, 3)}));
        g.visits.add(new FortressGen.Visit("house", new int[]{s.X(0, -1), f, s.Z(0, -1)}, chest, barrel, spots, cells));
    }

    /** Toit à deux pans de tuiles, un peu troué, pignons en bois et lucarne. */
    private void roof(Site s, int f, Set<Long> cells) {
        for (int v = -1; v <= DEPTH; v++) {
            boolean over = v < 0 || v == DEPTH;
            for (int u = -4; u <= 4; u++) {
                int a = Math.abs(u), X = s.X(u, v), Z = s.Z(u, v), y = f + 8 - a;
                if (over || a == 4) { if (!g.emptyAny(X, y, Z)) continue; }
                else if (v == 0 || v == DEPTH - 1) for (int k = f + 5; k < y; k++) g.put(X, k, Z, p.wall);
                else for (int k = f + 5; k < y; k++) cells.add(k3(X, k, Z));
                if (a > 0 && a < 4 && !over && v > 0 && v < DEPTH - 1 && r.nextInt(ruined ? 7 : 16) == 0) continue;   // tuile tombée
                g.put(X, y, Z, a == 0 ? g.slab(p.full, false) : p.tile.setValue(StairBlock.FACING, toU(s, -Integer.signum(u))));
                if ("frost".equals(th) && a == 0) g.put(X, y, Z, b(Blocks.SNOW_BLOCK));
            }
        }
        g.put(s.X(0, 0), f + 6, s.Z(0, 0), b(Blocks.TINTED_GLASS));
        for (int v = 2; v < DEPTH - 2; v++) for (int u : new int[]{-2, 2}) if (r.nextInt(3) == 0) hang(s.X(u, v), f + 5, s.Z(u, v), r.nextBoolean() ? b(Blocks.COBWEB) : p.accent);
    }

    /** Désert : toit en terrasse, garde-corps, poutres qui dépassent et auvent de toile au-dessus du coffre. */
    private void terrace(Site s, int f, Set<Long> cells) {
        for (int v = 0; v < DEPTH; v++) for (int u = -3; u <= 3; u++) {
            int X = s.X(u, v), Z = s.Z(u, v);
            if (Math.abs(u) == 3 || v == 0 || v == DEPTH - 1) g.put(X, f + 5, Z, (u + v) % 2 == 0 || Math.abs(u) == 3 && (v == 0 || v == DEPTH - 1) ? p.base : g.slab(p.base, false));
            else cells.add(k3(X, f + 5, Z));
            if (v >= 1 && v <= 3 && Math.abs(u) <= 2) g.put(X, f + 8, Z, v % 2 == 1 ? p.cloth : b(Blocks.WHITE_WOOL));
        }
        for (int u : new int[]{-2, 2}) for (int v : new int[]{1, 3}) for (int y = f + 5; y <= f + 7; y++) {
            g.put(s.X(u, v), y, s.Z(u, v), g.r("fence"));
            g.connectables.add(new int[]{s.X(u, v), y, s.Z(u, v)});
        }
        for (int v = 1; v < DEPTH; v += 2) for (int u : new int[]{-4, 4}) if (g.emptyAny(s.X(u, v), f + 4, s.Z(u, v))) g.put(s.X(u, v), f + 4, s.Z(u, v), post(toU(s, 1).getAxis()));
    }

    /** Maison effondrée : pans de mur, poutres, plancher mangé par la terre, un tonneau oublié. */
    private void ruin(Site s) {
        int f = s.f, B = DEPTH - 1;
        ground(s, 9);
        BlockState earth = IslandDecor.soil(th, s.x, s.z, 7L, g.islandSoil()[0]);
        Set<Long> cells = new HashSet<>();
        int low = r.nextBoolean() ? 3 : -3;   // le coin tombé
        for (int v = 0; v <= B; v++) for (int u = -3; u <= 3; u++) {
            int X = s.X(u, v), Z = s.Z(u, v);
            boolean side = Math.abs(u) == 3, end = v == 0 || v == B;
            if (!side && !end) {
                if (r.nextInt(5) < 2) g.put(X, f - 1, Z, earth);
                for (int y = f; y <= f + 3; y++) cells.add(k3(X, y, Z));
                continue;
            }
            int back = Math.max(0, surf(X, Z) - f + 1);   // côté pente : le mur retient la terre
            double t = Math.hypot(u - low, v) / 6.5;
            int h = Math.max(back, side && end ? (u == low && v == 0 ? 1 : 3 + r.nextInt(3)) : (int) Math.round(t * 4 + r.nextInt(2) - 0.4));
            if (u == 0 && v == 0) h = 0;
            for (int y = f; y < f + h; y++) g.put(X, y, Z, side && end ? post(Direction.Axis.Y) : y == f || r.nextInt(5) == 0 ? p.base : p.wall);
        }
        Direction.Axis across = toU(s, 1).getAxis();
        for (int v : new int[]{2, 5}) {   // deux poutres, l'une brisée
            for (int u = -3; u <= 3; u++) {
                if (v == 2 && (u * Integer.signum(low) > 0)) continue;
                g.put(s.X(u, v), f + 4, s.Z(u, v), post(across));
            }
            for (int u : new int[]{-3, 3}) if (v == 5 || u != low) for (int y = f; y <= f + 3; y++) if (g.emptyAny(s.X(u, v), y, s.Z(u, v))) g.put(s.X(u, v), y, s.Z(u, v), post(Direction.Axis.Y));
        }
        int e = -Integer.signum(low);
        int[] chest = {s.X(2 * e, B - 1), f, s.Z(2 * e, B - 1)};
        g.put(chest[0], f, chest[2], box(true, Direction.UP));
        g.put(s.X(-2 * e, 1), f, s.Z(-2 * e, 1), p.base);
        g.put(s.X(-2 * e, 2), f, s.Z(-2 * e, 2), g.slab(p.base, false));
        g.put(s.X(-e, 1), f, s.Z(-e, 1), g.slab(p.base, false));
        g.put(s.X(-2 * e, B - 1), f, s.Z(-2 * e, B - 1), p.accent);
        hang(s.X(2 * e, 5), f + 3, s.Z(2 * e, 5), lantern(true));
        List<int[]> spots = new ArrayList<>(List.of(new int[]{s.X(0, 3), f, s.Z(0, 3)}, new int[]{s.X(0, 5), f, s.Z(0, 5)}));
        g.visits.add(new FortressGen.Visit("ruin", new int[]{s.X(0, -1), f, s.Z(0, -1)}, chest, true, spots, cells));
    }

    /** Puits couvert, lanterne allumée : le cœur du hameau, à la place la plus plate entre les maisons. */
    private void well(List<Site> l) {
        double mx = 0, mz = 0;
        for (Site s : l) { mx += (s.x + s.dx * 3.0) / l.size(); mz += (s.z + s.dz * 3.0) / l.size(); }
        int[] at = null;
        double best = 1e9;
        for (int x = (int) mx - 14; x <= mx + 14; x++) for (int z = (int) mz - 14; z <= mz + 14; z++) {
            int y = surf(x, z);
            if (y == NONE || !walk[I(x, z)]) continue;
            boolean ok = true;
            double c = Math.hypot(x - mx, z - mz);
            for (int dx = -2; dx <= 2 && ok; dx++) for (int dz = -2; dz <= 2 && ok; dz++) {
                int h = surf(x + dx, z + dz);
                ok = h != NONE && Math.abs(h - y) <= 1 && !banned(x + dx, z + dz) && !g.visitCols.contains(FortressGen.xz(x + dx, z + dz));
                if (ok) { c += h == y ? 0 : 1; for (int k = 1; k <= 5 && ok; k++) ok = clear(x + dx, h + k, z + dz); }
            }
            if (ok && c < best) { best = c; at = new int[]{x, y + 1, z}; }
        }
        if (at == null) return;
        int x = at[0], y = at[1], z = at[2];
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            for (int k = y - 1; k >= y - 3 && !solid(x + dx, k, z + dz); k--) g.put(x + dx, k, z + dz, p.base);
            boolean mid = dx == 0 && dz == 0;
            g.put(x + dx, y, z + dz, mid ? b(Blocks.WATER_CAULDRON).setValue(LayeredCauldronBlock.LEVEL, 3) : p.base);
            for (int k = y + 1; k <= y + 2; k++) {
                air(x + dx, k, z + dz);
                if (Math.abs(dx) == 1 && Math.abs(dz) == 1) { g.put(x + dx, k, z + dz, g.r("fence")); g.connectables.add(new int[]{x + dx, k, z + dz}); }
            }
            g.put(x + dx, y + 3, z + dz, mid ? p.full : g.slab(p.full, false));
        }
        hang(x, y + 2, z, lantern(true));
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) g.visitCols.add(FortressGen.xz(x + dx, z + dz));
        g.wellAt = at;
    }
}
