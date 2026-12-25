package com.wavesurvivor.horde.conquest.gen;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SkullBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 2.3.1 — STYLES DE JARDIN (35 × 31, entrée à l'ouest), déclinés dans la palette de chaque thème ({@link FortressGen.GP}) :
 * <ul>
 *   <li>{@code cloister} : cloître (galerie couverte à arcades autour d'une cour, fontaine au centre, quatre arbres) ;</li>
 *   <li>{@code valley} : vallon sauvage (sans enceinte, buttes, ruisseau, étang, pont, très vieil arbre) ;</li>
 *   <li>{@code graves} : enclos des tombes (grille, tombes irrégulières, arbres morts, mausolée, petite fontaine sur l'allée).</li>
 * </ul>
 * Règles communes, pour les événements du jardin (ConquestGarden) : la fontaine aux vœux est une colonne pleine en
 * ({@code gardenX, gardenZ}), de G − 1 à G + 1 au moins, entourée d'un bassin ; le coffre caché est enterré sous une case de terre.
 */
final class GardenStyles {

    /** Styles possibles ; « formal » = jardin à la française d'origine. */
    static final String[] ALL = {"formal", "cloister", "valley", "graves"};

    static final int HX = 17, HZ = 15;
    private static final int G = FortressGen.G;

    private final FortressGen g;
    private final FortressGen.GP P;
    private final Random r;
    private final int cx, cz, X0, X1, Z0, Z1;
    private final String th;

    private GardenStyles(FortressGen g, int cx, int cz, Random r) {
        this.g = g;
        this.P = g.gp();
        this.r = r;
        this.cx = cx;
        this.cz = cz;
        this.X0 = cx - HX;
        this.X1 = cx + HX;
        this.Z0 = cz - HZ;
        this.Z1 = cz + HZ;
        this.th = g.theme.id;
    }

    /** Construit le style sur un terrain déjà posé (dessus en G − 1) et dégagé. */
    static void build(FortressGen g, String style, int cx, int cz, Random r) {
        GardenStyles s = new GardenStyles(g, cx, cz, r);
        g.gardenBox = new int[]{s.X0, s.Z0, s.X1, s.Z1};
        switch (style) {
            case "cloister" -> s.cloister();
            case "valley" -> s.valley();
            default -> s.graves();
        }
    }

    // ─── Outils ───

    private static BlockState b(Block bl) { return bl.defaultBlockState(); }

    private void put(int x, int y, int z, BlockState s) { g.put(x, y, z, s); }

    private boolean free(int x, int y, int z) { return g.emptyAny(x, y, z); }

    private void link(int x, int y, int z, BlockState s) { put(x, y, z, s); g.connectables.add(new int[]{x, y, z}); }

    private boolean gone(int x, int y, int z, double p) { return P.broken() && FortressGen.gh(x, z * 5 + y * 3, 21) < p; }

    private BlockState wallPost() {
        BlockState w = g.variantOf(P.edge(), "_wall");
        if (w == null) w = g.variantOf(P.wall(), "_wall");
        return w == null ? P.edge() : w;
    }

    private BlockState slab(BlockState full) { return g.slab(full, false); }

    private BlockState hung() { return P.light().setValue(LanternBlock.HANGING, true); }

    private BlockState candles() { return b(Blocks.CANDLE).setValue(CandleBlock.CANDLES, 1 + r.nextInt(4)).setValue(CandleBlock.LIT, true); }

    private double oct(int dx, int dz) { return Math.max(Math.abs(dx), Math.abs(dz)) + Math.min(Math.abs(dx), Math.abs(dz)) * 0.42; }

    /** Fontaine octogonale : bassin de rayon {@code rad}, margelle, colonne et vasque. */
    private void fountain(int fx, int fz, double rad, boolean bowl) {
        g.gardenX = fx;
        g.gardenZ = fz;
        BlockState rock = FortressGen.soilOf(th)[2];
        int R = (int) rad + 2;
        for (int dx = -R; dx <= R; dx++) for (int dz = -R; dz <= R; dz++) {
            double d = oct(dx, dz);
            int x = fx + dx, z = fz + dz;
            if (d <= rad) {
                put(x, G - 2, z, rock);
                put(x, G - 1, z, d > rad - 1 && rad > 2.5 ? P.ring() : P.water());
                put(x, G, z, null);
            } else if (d <= rad + 1) {
                put(x, G - 1, z, P.rim());
                if (Math.floorMod(x + z, 2) == 0) put(x, G, z, slab(P.rim()));   // une dalle sur deux : on ressort du bassin d'un simple saut
            }
        }
        int top = P.broken() ? 1 : bowl ? 3 : 2;
        for (int y = G - 1; y <= G + top; y++) put(fx, y, fz, P.col());
        if (P.broken() || !bowl) { put(fx, G + top + 1, fz, P.broken() ? slab(P.col()) : P.light()); return; }
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) put(fx + dx, G + 4, fz + dz, dx == 0 && dz == 0 ? P.water() : P.rim());
    }

    /** Coffre caché, sous une case de terre retournée ({@code y} = dessus du sol). */
    private void chest(int x, int y, int z) {
        put(x, y + 1, z, null);
        put(x, y, z, b(Blocks.COARSE_DIRT));
        g.hiddenChest(x, y - 1, z);
    }

    /** Plante de la palette sur une terre de parterre ({@code y} = dessus du sol). */
    private void flower(int x, int y, int z, double pf) {
        put(x, y, z, P.soil());
        double t = r.nextDouble();
        if (t < pf) put(x, y + 1, z, t < pf * 0.45 ? P.bush() : t < pf * 0.8 ? P.f1() : P.f2());
    }

    // ─── 1. Cloître ───

    private void cloister() {
        BlockState post = wallPost(), wallSlab = slab(P.wall());
        // Galerie : mur, sol, arcade (anneau 4), toit en pente vers la cour
        for (int x = X0; x <= X1; x++) for (int z = Z0; z <= Z1; z++) {
            int d = Math.min(Math.min(x - X0, X1 - x), Math.min(z - Z0, Z1 - z));
            if (d > 5) continue;
            boolean sideX = Math.min(x - X0, X1 - x) == d, axis = sideX ? Math.abs(z - cz) <= 1 : Math.abs(x - cx) <= 1;
            int u = sideX ? z - cz : x - cx;
            boolean corner = Math.min(x - X0, X1 - x) == Math.min(z - Z0, Z1 - z), col = corner || Math.floorMod(u - 2, 4) == 0;
            if (d <= 4) put(x, G - 1, z, d == 0 || d == 4 ? P.edge() : (x + z) % 2 == 0 ? P.path() : P.path());
            if (d == 0) {
                boolean gate = x == X0 && Math.abs(z - cz) <= 1;
                boolean window = !corner && Math.floorMod(u, 4) == 0 && !(x == X0 && Math.abs(u) <= 2);
                for (int y = G; y <= G + 5; y++) {
                    if (gate && y <= G + 3) continue;
                    if (window && (y == G + 2 || y == G + 3)) { if (!P.broken()) link(x, y, z, b(Blocks.IRON_BARS)); continue; }
                    if (y >= G + 3 && gone(x, y, z, 0.3)) break;
                    put(x, y, z, col && y != G + 5 ? P.edge() : g.wallMat(x, y, z));
                }
            } else if (d == 4) {   // arcade : colonnes, muret, arcs
                if (col) for (int y = G; y <= G + 2; y++) put(x, y, z, P.col());
                else if (!axis) link(x, G, z, post);
                if (!gone(x, G + 3, z, 0.15) || col) put(x, G + 3, z, P.edge());
                if (!col && !axis && (Math.floorMod(u - 2, 4) == 1 || Math.floorMod(u - 2, 4) == 3)) put(x, G + 2, z, g.slab(P.edge(), true));   // épaule de l'arc
            }
            int ry = d <= 1 ? G + 6 : d <= 3 ? G + 5 : G + 4;
            if (d == 5) { if (!gone(x, ry, z, 0.4)) put(x, ry, z, slab(P.roof())); }
            else if (!gone(x, ry, z, 0.28)) put(x, ry, z, P.roof());
            if (d == 2 && col && !corner && !free(x, G + 5, z)) put(x, G + 4, z, hung());
        }
        for (int x = X0; x <= X1; x++) for (int z = Z0; z <= Z1; z++) {   // contreforts du mur extérieur
            boolean ex = x == X0 || x == X1, ez = z == Z0 || z == Z1;
            if (ex == ez || Math.floorMod((ex ? z - cz : x - cx) - 2, 4) != 0 || x == X0 && Math.abs(z - cz) <= 2) continue;
            int bx = ex ? x == X0 ? x - 1 : x + 1 : x, bz = ez ? z == Z0 ? z - 1 : z + 1 : z;
            put(bx, G - 1, bz, P.edge());
            for (int y = G; y <= G + 2; y++) put(bx, y, bz, P.edge());
            put(bx, G + 3, bz, slab(P.edge()));
        }
        for (int s : new int[]{-2, 2}) for (int y = G; y <= G + 4; y++) put(X0 - 1, y, cz + s, P.edge());   // porche
        for (int z = cz - 2; z <= cz + 2; z++) put(X0 - 1, G + 5, z, wallSlab);
        for (int s : new int[]{-2, 2}) put(X0 - 1, G + 6, cz + s, P.light());
        // Cour : allées en croix jusqu'aux ouvertures, quatre carrés plantés bordés, un arbre dans chacun
        for (int x = X0 + 5; x <= X1 - 5; x++) for (int dz = -1; dz <= 1; dz++) put(x, G - 1, cz + dz, P.path());
        for (int z = Z0 + 5; z <= Z1 - 5; z++) for (int dx = -1; dx <= 1; dx++) put(cx + dx, G - 1, z, P.path());
        for (int dx = -6; dx <= 6; dx++) for (int dz = -6; dz <= 6; dz++) if (Math.hypot(dx, dz) <= 5.8) put(cx + dx, G - 1, cz + dz, P.path());
        List<int[]> beds = new ArrayList<>();
        for (int sx : new int[]{-1, 1}) for (int sz : new int[]{-1, 1}) {
            for (int a = 3; a <= 11; a++) for (int c = 3; c <= 9; c++) {
                int x = cx + sx * a, z = cz + sz * c;
                if (Math.hypot(a, c) <= 6.6) continue;
                boolean edge = a == 3 || a == 11 || c == 3 || c == 9 || Math.hypot(a - 1, c - 1) <= 6.6 && Math.hypot(a, c) <= 7.4;
                if (edge) { if (!gone(x, G, z, 0.25)) put(x, G, z, slab(P.edge())); }
                else { flower(x, G - 1, z, 0.45); if (Math.hypot(a - 8, c - 6) > 1.9) beds.add(new int[]{x, z}); }
            }
            put(cx + sx * 8, G, cz + sz * 6, null);
            g.treeM(cx + sx * 8, G, cz + sz * 6, P, r);
        }
        fountain(cx, cz, 3.2, true);
        // Vie de la galerie : bancs contre le mur, pots, lutrin et statue au fond
        for (int z = Z0 + 6; z <= Z1 - 6; z += 4) if (Math.abs(z - cz) > 2) { put(X1 - 1, G, z, slab(P.plank())); put(X0 + 1, G, z, slab(P.plank())); }
        for (int x = X0 + 7; x <= X1 - 7; x += 4) if (Math.abs(x - cx) > 2) { put(x, G, Z0 + 1, slab(P.plank())); put(x, G, Z1 - 1, r.nextInt(3) == 0 ? b(Blocks.DECORATED_POT) : slab(P.plank())); }
        for (int[] c : new int[][]{{X0 + 1, Z0 + 1}, {X0 + 1, Z1 - 1}, {X1 - 1, Z0 + 1}, {X1 - 1, Z1 - 1}}) { put(c[0], G, c[1], P.edge()); put(c[0], G + 1, c[1], candles()); }
        put(X1 - 1, G, cz, P.edge());
        put(X1 - 1, G + 1, cz, P.col());
        if (!P.broken()) put(X1 - 1, G + 2, cz, b(Blocks.PLAYER_HEAD).setValue(SkullBlock.ROTATION, 12));
        int[] c = beds.get(r.nextInt(beds.size()));
        chest(c[0], G - 1, c[1]);
        if (P.drape() != null && P.drape().is(Blocks.VINE)) for (int k = 0; k < 26; k++) {   // lierre sur l'extérieur du mur
            boolean ns = r.nextBoolean();
            int x = ns ? X0 + r.nextInt(2 * HX + 1) : r.nextBoolean() ? X0 - 1 : X1 + 1, z = ns ? r.nextBoolean() ? Z0 - 1 : Z1 + 1 : Z0 + r.nextInt(2 * HZ + 1);
            ivy(x, G + 4 + r.nextInt(2), z, 2 + r.nextInt(4));
        }
    }

    private void ivy(int x, int y, int z, int len) {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockState n = g.getAny(x + d.getStepX(), y, z + d.getStepZ());
            if (n == null || !n.isSolid() || n.getBlock() instanceof LeavesBlock) continue;
            for (int k = 0; k < len && free(x, y - k, z); k++) put(x, y - k, z, b(Blocks.VINE).setValue(VineBlock.getPropertyForFace(d), true));
            return;
        }
    }

    // ─── 2. Vallon sauvage ───

    private final int[][] h = new int[2 * HX + 1][2 * HZ + 1];

    /** Hauteur du sol du vallon (0 à 3 blocs au-dessus du niveau de l'île). */
    private int hill(int x, int z) { return x < X0 || x > X1 || z < Z0 || z > Z1 ? 0 : h[x - X0][z - Z0]; }

    private double streamZ(int x) { return cz + 1 + 5.5 * Math.sin((x - cx) * 0.19 + 0.9); }

    private double pathZ(double x) { return cz + 2.6 * Math.sin((x - X0) * 0.28) * Math.min(1, (x - X0) / 6.0); }

    private void valley() {
        long s = r.nextLong();
        BlockState[] soil = FortressGen.soilOf(th);
        int px = cx - 6, pz = (int) Math.round(streamZ(px)) + 1, tx = cx + 9, tz = cz - 8;   // étang, vieil arbre
        double[][] pd = new double[2 * HX + 1][2 * HZ + 1];
        boolean[][] wet = new boolean[2 * HX + 1][2 * HZ + 1];
        // Relief : buttes douces, nulles près de l'eau, du sentier et du bord
        for (int x = X0; x <= X1; x++) for (int z = Z0; z <= Z1; z++) {
            double ds = x >= px && x <= X1 - 2 ? Math.abs(z - streamZ(x)) : 99, dp = Math.hypot((x - px) / 5.2, (z - pz) / 4.0);
            boolean w = dp <= 1 || ds <= 1.1;
            wet[x - X0][z - Z0] = w;
            double path = x <= tx - 3 ? Math.abs(z - pathZ(x)) : 99;
            for (double q = 0; q <= 1; q += 0.1) path = Math.min(path, Math.hypot(x - (tx - 4 + q * 2), z - (pathZ(tx - 4) + q * (tz + 3 - pathZ(tx - 4)))));
            pd[x - X0][z - Z0] = path;
            double edge = rounded(x, z) + (TerrainPass.fbm(x, z, 0.13, s + 7) - 0.5) * 9;   // contour en ovale irrégulier, jamais le rectangle de l'enclos
            double lim = Math.min(Math.min((ds - 1.6) * 0.6, (dp - 1.15) * 3), Math.min((path - 1.6) * 0.6, edge * 0.55));
            double hh = 0.6 + 4.6 * (TerrainPass.fbm(x, z, 0.1, s) - 0.2) + Math.max(0, 2.2 - Math.hypot(x - tx, z - tz) * 0.35);
            h[x - X0][z - Z0] = w ? 0 : (int) Math.max(0, Math.min(3, Math.floor(Math.min(hh, lim))));
        }
        BlockState water = P.water().is(Blocks.LAVA) ? b(Blocks.MAGMA_BLOCK) : P.water();
        for (int x = X0; x <= X1; x++) for (int z = Z0; z <= Z1; z++) {
            int hh = hill(x, z);
            if (wet[x - X0][z - Z0]) {   // lit : fond plein, bords de l'enclos jamais atteints par l'eau
                boolean border = x == X0 || x == X1 || z == Z0 || z == Z1;
                put(x, G - 2, z, soil[2]);
                put(x, G - 1, z, border ? P.edge() : water);
                continue;
            }
            for (int y = G - 1; y < G - 1 + hh; y++) put(x, y, z, soil[1]);
            boolean bank = false;
            for (int[] o : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) if (in(x + o[0], z + o[1]) && wet[x + o[0] - X0][z + o[1] - Z0]) bank = true;
            BlockState top = pd[x - X0][z - Z0] <= 1.2 + 0.5 * FortressGen.gh(x, z, 31) ? P.path()
                    : bank && FortressGen.gh(x, z, 32) < 0.35 ? P.edge() : IslandDecor.soil(th, x, z, s, P.ground());
            put(x, G - 1 + hh, z, top);
        }
        // Pont de bois là où le sentier coupe le ruisseau
        for (int x = X0 + 3; x <= tx - 3; x++) for (int z = Z0 + 1; z < Z1; z++) {
            if (!wet[x - X0][z - Z0] || pd[x - X0][z - Z0] > 1.6 || Math.hypot((x - px) / 5.2, (z - pz) / 4.0) <= 0.6) continue;
            put(x, G, z, slab(P.plank()));
            if (pd[x - X0][z - Z0] > 1.0) link(x, G + 1, z, fence());
        }
        // Pierre levée au milieu de l'étang : la fontaine aux vœux
        g.gardenX = px;
        g.gardenZ = pz;
        for (int y = G - 1; y <= G + 2; y++) put(px, y, pz, y == G + 1 ? P.edge() : P.col());
        put(px, G + 3, pz, P.light());
        for (int[] o : new int[][]{{1, 0}, {0, 1}}) put(px + o[0], G - 1, pz + o[1], P.edge());
        // Vieil arbre sur sa butte, coffre entre ses racines
        IslandDecor.Ground ground = (x, z) -> !in(x, z) || wet[x - X0][z - Z0] || pd[x - X0][z - Z0] < 2 ? Integer.MIN_VALUE : G + hill(x, z);
        IslandDecor d = new IslandDecor(g, r, ground, s);
        oldTree(d, tx, G + hill(tx, tz), tz);
        int ax = tx - 3, az = tz + 2;
        for (int y = G + hill(ax, az); y <= G + hill(ax, az) + 1; y++) put(ax, y, az, null);
        put(ax, G - 3 + hill(ax, az), az, soil[1]);
        chest(ax, G - 1 + hill(ax, az), az);
        // Rochers et roseaux du bord, nénuphars, arbres épars, herbes
        boolean liquid = water.is(Blocks.WATER);
        for (int x = X0 + 1; x < X1; x++) for (int z = Z0 + 1; z < Z1; z++) {
            if (wet[x - X0][z - Z0]) {
                if (liquid && !"frost".equals(th) && !"desert".equals(th) && free(x, G, z) && g.getAny(x, G - 1, z).is(Blocks.WATER) && r.nextInt(9) == 0) put(x, G, z, b(Blocks.LILY_PAD));
                continue;
            }
            boolean bank = false;
            for (int[] o : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) if (in(x + o[0], z + o[1]) && wet[x + o[0] - X0][z + o[1] - Z0]) bank = true;
            if (!bank || pd[x - X0][z - Z0] < 2 || hill(x, z) != 0 || !free(x, G, z)) continue;
            int q = r.nextInt(10);
            BlockState under = g.getAny(x, G - 1, z);
            if (q == 0) put(x, G, z, P.edge());
            else if (q < 4 && liquid && !"frost".equals(th) && (under.is(Blocks.GRASS_BLOCK) || under.is(Blocks.SAND) || under.is(Blocks.MOSS_BLOCK)))
                for (int k = 0, n = 1 + r.nextInt(3); k < n; k++) put(x, G + k, z, b(Blocks.SUGAR_CANE));
        }
        for (int t = 0, n = 0; t < 80 && n < 5; t++) {
            int x = X0 + 2 + r.nextInt(2 * HX - 3), z = Z0 + 2 + r.nextInt(2 * HZ - 3);
            if (ground.y(x, z) == Integer.MIN_VALUE || Math.hypot(x - tx, z - tz) < 8 || Math.hypot(x - px, z - pz) < 8 || !free(x, ground.y(x, z), z)) continue;
            g.treeM(x, ground.y(x, z), z, P, r);
            n++;
        }
        d.meadow(X0, Z0, X1, Z1);
        // Deux lanternes au départ du sentier, un banc face à l'étang
        for (int dz : new int[]{-2, 2}) { link(X0, G, cz + dz, fence()); link(X0, G + 1, cz + dz, fence()); put(X0, G + 2, cz + dz, P.light()); }
    }

    /** Distance approchée au bord d'un ovale inscrit dans l'enclos (≤ 0 dehors, donc dans les coins). */
    private double rounded(int x, int z) { return (1 - Math.pow(Math.pow(Math.abs(x - cx) / (HX + 0.5), 2.6) + Math.pow(Math.abs(z - cz) / (HZ + 0.5), 2.6), 1 / 2.6)) * HZ; }

    private boolean in(int x, int z) { return x >= X0 && x <= X1 && z >= Z0 && z <= Z1; }

    private BlockState fence() { return g.r("fence"); }

    /** Très vieil arbre du vallon (tronc de 2 × 2, grosses racines, large couronne basse). */
    private void oldTree(IslandDecor d, int x, int y, int z) {
        Block log = switch (th) {
            case "frost" -> Blocks.SPRUCE_LOG;
            case "nether" -> Blocks.CRIMSON_STEM;
            case "desert" -> Blocks.ACACIA_LOG;
            case "rift" -> Blocks.CRYING_OBSIDIAN;
            default -> Blocks.OAK_LOG;
        };
        BlockState leaf = switch (th) {
            case "frost" -> b(Blocks.SPRUCE_LEAVES).setValue(LeavesBlock.PERSISTENT, true);
            case "nether" -> b(Blocks.NETHER_WART_BLOCK);
            case "desert" -> b(Blocks.ACACIA_LEAVES).setValue(LeavesBlock.PERSISTENT, true);
            case "rift" -> b(Blocks.PURPLE_STAINED_GLASS);
            case "ruins" -> b(Blocks.FLOWERING_AZALEA_LEAVES).setValue(LeavesBlock.PERSISTENT, true);
            default -> b(Blocks.OAK_LEAVES).setValue(LeavesBlock.PERSISTENT, true);
        };
        d.elder(x, y, z, log, leaf, "stone".equals(th) || "ruins".equals(th));
    }

    // ─── 3. Enclos des tombes ───

    private void graves() {
        BlockState post = wallPost(), bars = b(Blocks.IRON_BARS);
        // Grille : barreaux entre des piliers à chapeau, portail à l'ouest
        for (int x = X0; x <= X1; x++) for (int z = Z0; z <= Z1; z++) {
            boolean ex = x == X0 || x == X1, ez = z == Z0 || z == Z1;
            if (!ex && !ez || x == X0 && Math.abs(z - cz) <= 1) continue;
            put(x, G - 1, z, P.edge());
            boolean pillar = ex && ez || (ez ? Math.floorMod(x - cx, 5) == 0 : Math.floorMod(z - cz, 5) == 2 || Math.floorMod(z - cz, 5) == 3 && false);
            if (x == X0 && Math.abs(z - cz) == 2) pillar = true;
            if (pillar) {
                for (int y = G; y <= G + 2; y++) put(x, y, z, P.edge());
                put(x, G + 3, z, ex && ez || Math.abs(z - cz) == 2 && x == X0 ? P.light() : slab(P.edge()));
            } else if (!gone(x, G, z, 0.2)) {
                put(x, G, z, slab(P.wall()));
                put(x, G, z, g.wallMat(x, G, z));
                link(x, G + 1, z, bars);
                if (!gone(x, G + 1, z, 0.35)) link(x, G + 2, z, bars);
            }
        }
        for (int z = cz - 2; z <= cz + 2; z++) put(X0, G + 4, z, z == cz ? P.edge() : slab(P.edge()));
        for (int s : new int[]{-2, 2}) put(X0, G + 3, cz + s, P.edge());
        put(X0, G + 3, cz, hung());
        // Allée usée jusqu'au mausolée, contournant la petite fontaine
        int fx = X0 + 11, mx = X1 - 9;
        for (int x = X0; x < mx; x++) for (int z = cz - 5; z <= cz + 5; z++) {
            boolean lane = Math.abs(z - cz) <= 1 || oct(x - fx, z - cz) <= 5.2;
            if (lane && FortressGen.gh(x, z, 41) > (Math.abs(z - cz) == 1 ? 0.22 : 0.06)) put(x, G - 1, z, P.path());
        }
        fountain(fx, cz, 2.2, false);
        mausoleum(mx, X1 - 2);
        // Tombes : rangs irréguliers, places vides, stèles toutes différentes
        List<int[]> plots = new ArrayList<>();
        for (int side : new int[]{-1, 1}) for (int row = 0; row < 3; row++)
            for (int x = X0 + 4; x <= X1 - 4; x += 4) {
                int gx = x + r.nextInt(2), gz = cz + side * (5 + row * 4) - (row == 0 ? 0 : r.nextInt(2)) * side;
                if (r.nextInt(5) == 0 || Math.abs(gz - cz) > HZ - 2 || gx >= mx - 2 && row == 0 || oct(gx - fx, gz - cz) < 5.5) continue;
                grave(gx, gz, side, post);
                plots.add(new int[]{gx, gz - side});
            }
        if (plots.isEmpty()) { grave(X0 + 4, cz + 9, 1, post); plots.add(new int[]{X0 + 4, cz + 8}); }
        int[] c = plots.get(r.nextInt(plots.size()));
        chest(c[0], G - 1, c[1]);
        // Arbres morts dans les angles et entre les rangs
        for (int[] t : new int[][]{{X0 + 3, Z0 + 3}, {X1 - 4, Z1 - 3}, {X0 + 4, Z1 - 3}, {cx + 5, Z0 + 3}}) deadTree(t[0], t[1]);
        // Mauvaises herbes, feuilles et bougies tombées
        IslandDecor.Ground ground = (x, z) -> !in(x, z) || Math.abs(z - cz) <= 2 || !free(x, G, z) ? Integer.MIN_VALUE : G;
        long s = r.nextLong();
        for (int x = X0 + 1; x < X1; x++) for (int z = Z0 + 1; z < Z1; z++)
            if (free(x, G, z) && P.ground().equals(g.getAny(x, G - 1, z))) put(x, G - 1, z, IslandDecor.soil(th, x, z, s, P.ground()));
        new IslandDecor(g, r, ground, s).meadow(X0 + 1, Z0 + 1, X1 - 1, Z1 - 1);
        for (int k = 0; k < 12; k++) {
            int x = X0 + 2 + r.nextInt(2 * HX - 3), z = Z0 + 2 + r.nextInt(2 * HZ - 3);
            if (Math.abs(z - cz) > 2 && free(x, G, z) && !free(x, G - 1, z) && g.getAny(x, G - 1, z).isSolid()) put(x, G, z, candles());
        }
    }

    /** Une tombe : stèle en (x, z), tertre de deux cases vers l'allée. */
    private void grave(int x, int z, int side, BlockState post) {
        for (int k = 1; k <= 2; k++) put(x, G - 1, z - side * k, b(k == 1 || r.nextBoolean() ? Blocks.COARSE_DIRT : Blocks.PODZOL));
        BlockState[] stones = {P.edge(), P.rim(), P.wall()};
        BlockState st = stones[r.nextInt(3)];
        switch (r.nextInt(5)) {
            case 0 -> { put(x, G, z, st); put(x, G + 1, z, slab(st)); }
            case 1 -> { link(x, G, z, post); link(x, G + 1, z, post); }
            case 2 -> { put(x, G, z, st); put(x, G + 1, z, candles()); }
            case 3 -> { put(x, G, z, st); if (r.nextBoolean()) put(x, G + 1, z, b(Blocks.SKELETON_SKULL).setValue(SkullBlock.ROTATION, side > 0 ? 0 : 8)); }
            default -> put(x, G, z, slab(st));   // stèle brisée
        }
        if (r.nextInt(3) == 0) put(x, G, z - side * 2, r.nextBoolean() ? candles() : "nether".equals(th) || "rift".equals(th) ? candles() : P.f1().is(Blocks.RED_MUSHROOM) ? candles() : P.f1());
        else if (r.nextInt(6) == 0) {   // tombe ouverte : trou d'un bloc
            put(x, G - 1, z - side * 2, null);
            put(x, G - 2, z - side * 2, b(Blocks.BONE_BLOCK));
        }
    }

    /** Arbre mort : tronc tordu, branches nues, une toile ou une lanterne. */
    private void deadTree(int x, int z) {
        BlockState log = "desert".equals(th) ? b(Blocks.ACACIA_LOG) : "rift".equals(th) ? b(Blocks.OBSIDIAN) : "nether".equals(th) ? b(Blocks.CRIMSON_STEM) : b(Blocks.DARK_OAK_LOG);
        int n = 5 + r.nextInt(3);
        for (int k = 0; k < n; k++) put(x, G + k, z, log);
        double a0 = r.nextDouble() * 6.28;
        for (int i = 0; i < 3; i++) {
            double a = a0 + i * 2.1;
            int by = G + n - 3 + i;
            Direction.Axis ax = Math.abs(Math.cos(a)) > Math.abs(Math.sin(a)) ? Direction.Axis.X : Direction.Axis.Z;
            int lx = x, lz = z, ly = by;
            for (int k = 1; k <= 2 + r.nextInt(2); k++) {
                lx = x + (int) Math.round(Math.cos(a) * k);
                lz = z + (int) Math.round(Math.sin(a) * k);
                ly = by + k / 2;
                if (free(lx, ly, lz)) put(lx, ly, lz, log.hasProperty(RotatedPillarBlock.AXIS) ? log.setValue(RotatedPillarBlock.AXIS, ax) : log);
            }
            if (i == 0 && free(lx, ly - 1, lz)) put(lx, ly - 1, lz, hung());
            else if (i == 1 && free(lx, ly - 1, lz)) put(lx, ly - 1, lz, b(Blocks.COBWEB));
        }
    }

    /** Mausolée au bout de l'allée (x0 à x1, 9 de large) : façade à colonnes, toit à deux pentes, sarcophage et bougies. */
    private void mausoleum(int x0, int x1) {
        BlockState step = slab(P.edge());
        for (int x = x0 - 1; x <= x1; x++) for (int z = cz - 4; z <= cz + 4; z++) {
            for (int y = G; y <= G + 9; y++) put(x, y, z, null);
            put(x, G - 1, z, P.edge());
            if (x == x0 - 1) { if (Math.abs(z - cz) <= 2) put(x, G, z, step); continue; }
            put(x, G, z, P.edge());
            boolean wall = x >= x0 + 1 && (x == x0 + 1 || x == x1 || Math.abs(z - cz) == 4), door = x == x0 + 1 && Math.abs(z - cz) <= 1;
            if (wall && !door) for (int y = G + 1; y <= G + 4; y++) if (!(y > G + 3 && gone(x, y, z, 0.35))) put(x, y, z, x == x1 && z == cz && y == G + 3 ? P.light() : g.wallMat(x, y, z));
            if (door) put(x, G + 4, z, P.edge());
            if (x == x0 && (Math.abs(z - cz) == 4 || Math.abs(z - cz) == 2)) for (int y = G + 1; y <= G + 4; y++) put(x, y, z, P.col());   // portique
        }
        for (int x = x0; x <= x1; x++) for (int k = 0; k <= 4; k++) for (int s : new int[]{-1, 1}) {   // toit : une marche par case, pignons pleins
            int z = cz + s * (4 - k), y = G + 5 + k;
            if (!gone(x, y, z, 0.3)) put(x, y, z, P.roof());
            if (x == x0 + 1 || x == x1 || x == x0) for (int w = G + 5; w < y; w++) put(x, w, z, g.wallMat(x, w, z));
        }
        put(x0 + 1, G + 7, cz, P.light());
        int tx = (x0 + x1) / 2 + 1;
        for (int x = tx; x <= tx + 2; x++) { put(x, G + 1, cz, P.rim()); put(x, G + 2, cz, x == tx + 1 ? b(Blocks.SKELETON_SKULL).setValue(SkullBlock.ROTATION, 12) : slab(P.edge())); }   // sarcophage
        for (int s : new int[]{-3, 3}) { put(x1 - 1, G + 1, cz + s, candles()); put(x0 + 2, G + 1, cz + s, candles()); put(tx + 1, G + 1, cz + s, b(Blocks.DECORATED_POT)); }
        put(x1 - 1, G + 4, cz - 3, b(Blocks.COBWEB));
        for (int s : new int[]{-3, 3}) put(x0, G + 1, cz + s, P.light());
    }
}
