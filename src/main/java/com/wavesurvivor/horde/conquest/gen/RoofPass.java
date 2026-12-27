package com.wavesurvivor.horde.conquest.gen;

import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * 2.3.1 — Toits de la forteresse : les grandes dalles nues (dernière terrasse, tour de l'arène du sommet) deviennent un vrai paysage de toits.
 * Corps de bâtiment de hauteurs différentes (pignons, lucarnes, cheminées, souches), ruelles et chemins de ronde pavés entre eux, petites cours,
 * et un pavillon à balcon au-dessus de l'entrée, d'où le Boss provoque les joueurs ({@link #balcony}). Un style par thème.
 * Ne touche qu'aux colonnes vides au-dessus d'une dalle de terrasse : ni les salles, ni l'arène, ni la montagne. Tirages dérivés : le plan ne change pas.
 */
final class RoofPass {

    private static final int G = FortressGen.G, FH = FortressGen.FH;
    private static final int[][] N4 = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    private final FortressGen g;
    private final Random r;
    private final long seed;
    private final String th;
    /** Pente (blocs de haut par bloc de large), toits plats à dôme (désert), toits troués (ruines), toits brisés (Faille). */
    private final int slope;
    private final boolean flat, ruined, broken, frost;
    private final BlockState[] tiles, full, nobleTiles, nobleFull;
    private final BlockState ridge, trim, beam, glass, lamp;

    /** Balcon : {x, y du sol + 1, z où se tient le Boss, z de l'arche, z au fond du passage}, ou null. */
    int[] balcony;
    /** Un corps de bâtiment posé : emprise des murs, premier bloc d'air, longueur le long de x, sur le toit du haut. */
    record House(int x0, int z0, int x1, int z1, int yb, boolean along, boolean top) { }
    /** Bâtiments à rendre visitables ({@link RoofVisit}). */
    final List<House> houses = new ArrayList<>();
    /** Pavillon du Boss : {x de l'axe, premier bloc d'air, z du mur du fond, sol du toit}, ou null. */
    int[] den;
    /** Grandes tours : {x, z, rayon × 10, haut}. */
    final List<int[]> towers = new ArrayList<>();

    private boolean noble;
    private int x0, z0, nx, nz, yt;
    private boolean[] mask, rock, used;

    RoofPass(FortressGen g, long seed) {
        this.g = g;
        this.seed = seed ^ 0x700F5L;
        this.r = new Random(this.seed);
        this.th = g.theme.id;
        flat = "desert".equals(th);
        ruined = "ruins".equals(th);
        broken = "rift".equals(th);
        frost = "frost".equals(th);
        slope = frost || "nether".equals(th) || broken ? 2 : 1;
        boolean m = g.model != null;
        Block[] t = switch (th) {
            case "stone" -> m ? new Block[]{Blocks.MANGROVE_STAIRS, Blocks.MANGROVE_STAIRS, Blocks.BRICK_STAIRS} : new Block[]{Blocks.DEEPSLATE_TILE_STAIRS, Blocks.DEEPSLATE_TILE_STAIRS, Blocks.DEEPSLATE_BRICK_STAIRS};
            case "nether" -> new Block[]{Blocks.RED_NETHER_BRICK_STAIRS, Blocks.RED_NETHER_BRICK_STAIRS, Blocks.NETHER_BRICK_STAIRS};
            case "frost" -> new Block[]{Blocks.DEEPSLATE_TILE_STAIRS, Blocks.DEEPSLATE_BRICK_STAIRS, Blocks.SMOOTH_QUARTZ_STAIRS};
            case "ruins" -> new Block[]{Blocks.DEEPSLATE_TILE_STAIRS, Blocks.MOSSY_STONE_BRICK_STAIRS, Blocks.MOSSY_COBBLESTONE_STAIRS};
            case "rift" -> new Block[]{Blocks.DEEPSLATE_TILE_STAIRS, Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Blocks.DARK_PRISMARINE_STAIRS};
            case "desert" -> new Block[]{Blocks.CUT_SANDSTONE, Blocks.SMOOTH_SANDSTONE, Blocks.SANDSTONE};
            default -> null;
        };
        Block[] f = switch (th) {
            case "stone" -> m ? new Block[]{Blocks.MANGROVE_PLANKS, Blocks.MANGROVE_PLANKS, Blocks.BRICKS} : new Block[]{Blocks.DEEPSLATE_TILES, Blocks.DEEPSLATE_TILES, Blocks.DEEPSLATE_BRICKS};
            case "nether" -> new Block[]{Blocks.RED_NETHER_BRICKS, Blocks.RED_NETHER_BRICKS, Blocks.NETHER_BRICKS};
            case "frost" -> new Block[]{Blocks.DEEPSLATE_TILES, Blocks.DEEPSLATE_BRICKS, Blocks.SNOW_BLOCK};
            case "ruins" -> new Block[]{Blocks.DEEPSLATE_TILES, Blocks.MOSSY_STONE_BRICKS, Blocks.MOSS_BLOCK};
            case "rift" -> new Block[]{Blocks.DEEPSLATE_TILES, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.DARK_PRISMARINE};
            case "desert" -> new Block[]{Blocks.CUT_SANDSTONE, Blocks.SMOOTH_SANDSTONE, Blocks.SANDSTONE};
            default -> null;
        };
        if (t == null) {   // thème perso : le rôle « toit », en escalier s'il en existe un
            BlockState b = g.r("roof");
            BlockState s = stairsOf(b);
            tiles = new BlockState[]{s, s, s};
            full = new BlockState[]{b, b, b};
        } else {
            tiles = states(t);
            full = states(f);
        }
        Block[] n = switch (th) {   // couverture du pavillon : une autre matière, on le repère de loin
            case "stone", "ruins" -> new Block[]{Blocks.WAXED_OXIDIZED_CUT_COPPER_STAIRS, Blocks.WAXED_WEATHERED_CUT_COPPER_STAIRS, Blocks.WAXED_OXIDIZED_CUT_COPPER_STAIRS,
                    Blocks.WAXED_OXIDIZED_CUT_COPPER, Blocks.WAXED_WEATHERED_CUT_COPPER, Blocks.WAXED_OXIDIZED_CUT_COPPER};
            case "nether" -> new Block[]{Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Blocks.BLACKSTONE_STAIRS,
                    Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.GILDED_BLACKSTONE};
            case "frost" -> new Block[]{Blocks.DARK_PRISMARINE_STAIRS, Blocks.DARK_PRISMARINE_STAIRS, Blocks.SMOOTH_QUARTZ_STAIRS,
                    Blocks.DARK_PRISMARINE, Blocks.DARK_PRISMARINE, Blocks.SNOW_BLOCK};
            case "rift" -> new Block[]{Blocks.PURPUR_STAIRS, Blocks.PURPUR_STAIRS, Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS,
                    Blocks.PURPUR_BLOCK, Blocks.PURPUR_BLOCK, Blocks.CRYING_OBSIDIAN};
            case "desert" -> new Block[]{Blocks.CUT_SANDSTONE, Blocks.CUT_SANDSTONE, Blocks.SMOOTH_SANDSTONE, Blocks.CUT_SANDSTONE, Blocks.CUT_SANDSTONE, Blocks.SMOOTH_SANDSTONE};
            default -> null;
        };
        nobleTiles = n == null ? tiles : states(java.util.Arrays.copyOfRange(n, 0, 3));
        nobleFull = n == null ? full : states(java.util.Arrays.copyOfRange(n, 3, 6));
        ridge = switch (th) {
            case "stone" -> b(m ? Blocks.STRIPPED_DARK_OAK_LOG : Blocks.POLISHED_DEEPSLATE);
            case "nether" -> b(Blocks.POLISHED_BLACKSTONE);
            case "frost" -> b(Blocks.SNOW_BLOCK);
            case "ruins" -> b(Blocks.MOSSY_COBBLESTONE);
            case "rift" -> b(Blocks.PURPUR_BLOCK);
            default -> full[0];
        };
        beam = switch (th) {
            case "nether" -> b(Blocks.POLISHED_BASALT);
            case "frost" -> b(Blocks.SPRUCE_LOG);
            case "ruins" -> b(Blocks.STRIPPED_SPRUCE_LOG);
            case "rift" -> b(Blocks.OBSIDIAN);
            case "desert" -> b(Blocks.CHISELED_SANDSTONE);
            default -> b(Blocks.DARK_OAK_LOG);
        };
        trim = m ? g.fr("f_trim") : broken ? b(Blocks.PRISMARINE_BRICKS) : g.r("trim");
        glass = b(broken ? Blocks.PURPLE_STAINED_GLASS : Blocks.TINTED_GLASS);
        lamp = g.r("rune");
    }

    private static BlockState b(Block b) { return b.defaultBlockState(); }

    private static BlockState[] states(Block[] b) {
        BlockState[] o = new BlockState[b.length];
        for (int i = 0; i < o.length; i++) o[i] = b[i].defaultBlockState();
        return o;
    }

    private static BlockState stairsOf(BlockState s) {
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(s.getBlock());
        String p = id.getPath();
        for (String c : new String[]{p.replaceAll("_bricks$", "_brick").replaceAll("_tiles$", "_tile").replaceAll("_planks$", "").replaceAll("_block$", "") + "_stairs", p + "_stairs"}) {
            Block k = BuiltInRegistries.BLOCK.get(new ResourceLocation(id.getNamespace(), c));
            if (k instanceof StairBlock) return k.defaultBlockState();
        }
        return s;
    }

    private double noise(double x, double z, double scale, int k) { return TerrainPass.fbm(x, z, scale, seed + k); }

    /** Mur d'un corps de bâtiment : la matière des façades du thème. */
    private BlockState wall(int x, int y, int z) {
        if (g.model != null) return g.fw(x, y, z);
        double t = IslandShaper.hash(x * 31 + y * 7, z * 17 + y * 13, seed + 9);
        if (broken) return b(t < 0.09 ? Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS : Blocks.POLISHED_BLACKSTONE_BRICKS);
        BlockState o = ThemeFacades.outerWall(th, t);
        return o != null ? o : g.r(t < 0.12 ? "wall2" : "wall");
    }

    // ─── Déroulé ───

    void run() {
        for (int f = g.floorsCount - 1; f >= 0; f--) {
            scan(f);
            boolean top = f == g.floorsCount - 1;
            if (top) pavilion();
            int area = 0;
            for (int i = 0; i < mask.length; i++) if (mask[i] && !used[i]) area++;
            if (area > 60) {
                if (top && area > 3500) landmarks();
                pack(top);
            }
            courts(top);
            if (!top) ledges();
            pave();
        }
    }

    // ─── 1. Dalles libres d'un étage ───

    private void scan(int f) {
        int[] a = g.floorFootprint(0);
        x0 = a[0]; z0 = a[2];
        nx = a[1] - a[0] + 1; nz = a[3] - a[2] + 1;
        yt = G + (f + 1) * FH - 1;
        mask = new boolean[nx * nz];
        rock = new boolean[nx * nz];
        used = new boolean[nx * nz];
        int yMax = g.sizeY + 40;
        double keep = g.summitR + 6;
        for (int x = x0; x < x0 + nx; x++) for (int z = z0; z < z0 + nz; z++) {
            BlockState s = g.getAny(x, yt, z);
            if (s == null || !s.isSolid()) continue;
            boolean open = true;
            for (int y = yt + 1; y < yMax && open; y++) open = g.emptyAny(x, y, z);
            int i = I(x, z);
            if (!open) { rock[i] = g.natural(g.getAny(x, yt + 1, z)); continue; }
            if (g.outside(x, yt + 1, z) || f == g.floorsCount - 1) mask[i] = Math.hypot(x - g.summitX, z - g.summitZ) > keep || f < g.floorsCount - 1;
        }
        // Marge : 2 blocs de chemin de ronde le long du vide et des parapets, 1 contre la roche
        for (int x = x0; x < x0 + nx; x++) for (int z = z0; z < z0 + nz; z++) {
            int i = I(x, z);
            if (!mask[i]) { used[i] = true; continue; }
            for (int dx = -2; dx <= 2 && !used[i]; dx++) for (int dz = -2; dz <= 2; dz++) {
                boolean in = in(x + dx, z + dz);
                if (in && mask[I(x + dx, z + dz)]) continue;
                if (in && rock[I(x + dx, z + dz)] && Math.max(Math.abs(dx), Math.abs(dz)) > 1) continue;
                used[i] = true;
                break;
            }
        }
    }

    private int I(int x, int z) { return (x - x0) * nz + z - z0; }

    private boolean in(int x, int z) { return x >= x0 && z >= z0 && x < x0 + nx && z < z0 + nz; }

    private boolean free(int ax, int az, int bx, int bz) {
        if (!in(ax, az) || !in(bx, bz)) return false;
        for (int x = ax; x <= bx; x++) for (int z = az; z <= bz; z++) if (used[I(x, z)]) return false;
        return true;
    }

    private void take(int ax, int az, int bx, int bz, int gap) {
        for (int x = ax - gap; x <= bx + gap; x++) for (int z = az - gap; z <= bz + gap; z++) if (in(x, z)) used[I(x, z)] = true;
    }

    // ─── 2. Pavillon à balcon ───

    /** Pavillon à pignon au-dessus de l'entrée : grande arche ouverte, balcon en saillie sur corbeaux, face au pont. */
    private void pavilion() {
        FortressGen.Room ent = g.floors.get(0).room(FortressGen.Kind.ENTRANCE);
        if (ent == null) return;
        int lift = g.floorsCount == 1 ? 8 : g.floorsCount == 2 ? 4 : 0;
        int best = Integer.MAX_VALUE, bx = 0, bz = 0, bd = 0;
        for (int x = x0 + 8; x < x0 + nx - 8; x++) {
            int zf = -1;
            for (int z = z0 + nz - 1; z > z0 && zf < 0; z--) if (mask[I(x, z)]) zf = z;
            if (zf < 0) continue;
            boolean drop = true;   // vraie façade devant : le vide au pied du balcon, sur toute sa largeur
            for (int dx = -5; dx <= 5 && drop; dx += 5) for (int d = 5; d <= 7 && drop; d++) for (int y = yt + lift + 3; y >= yt - 4 && drop; y--) drop = g.emptyAny(x + dx, y, zf + d) || y < yt + lift - 1 && lift > 0;
            if (!drop) continue;
            int depth = 14;
            while (depth >= 9 && !clear(x - 7, zf - depth, x + 7, zf - 2)) depth--;
            if (depth < 9) continue;
            int cost = Math.abs(x - ent.cx) * 4 + (14 - depth) * 3;
            if (cost < best) { best = cost; bx = x; bz = zf; bd = depth; }
        }
        if (best == Integer.MAX_VALUE) return;
        int yb = yt + 1 + lift, zw = bz - 4, zb = bz - bd;   // zw : mur de l'arche
        // Socle (forteresse basse) : le balcon domine la façade
        for (int x = bx - 6; x <= bx + 6; x++) for (int z = zb; z <= bz - 1; z++) {
            boolean e = x == bx - 6 || x == bx + 6 || z == zb || z == bz - 1;
            for (int y = yt + 1; y < yb; y++) if (e) g.put(x, y, z, y == yb - 1 ? trim : wall(x, y, z));
            if (lift > 0) g.put(x, yb - 1, z, g.r("floor2"));
        }
        if (lift > 3) for (int s : new int[]{-3, 0, 3}) for (int y = yt + 3; y <= yb - 3; y++) g.put(bx + s, y, bz - 1, s == 0 ? glass : lamp);
        List<Comp> cs = new ArrayList<>();
        cs.add(new Comp(bx - 6, zb, bx + 6, zw, false, yb + 9, true));
        if (bd >= 13) cs.add(new Comp(bx - 9 < x0 ? bx - 6 : bx - 6, zb + 2, bx + 6, zw - 2, true, yb + 7, true));
        build(cs, yb, bx, true);
        // Arche de 5 × 8 et passage derrière (sombre : le Boss en sort et y retourne)
        int zi = zb + 1;
        for (int z = zw; z >= zi; z--) for (int x = bx - 2; x <= bx + 2; x++) for (int y = yb; y <= yb + 7; y++) if (y < yb + 7 || Math.abs(x - bx) < 2) g.put(x, y, z, null);
        for (int s : new int[]{-1, 1}) {
            for (int y = yb; y <= yb + 6; y++) g.put(bx + 3 * s, y, zw + 1, y % 3 == 2 ? trim : beam);
            g.put(bx + 2 * s, yb + 7, zw + 1, trim);
            g.put(bx + s, yb + 8, zw + 1, trim);
            banner(bx + 5 * s, yb + 5, zw + 1);
            for (int z = zw - 1; z >= zi; z--) for (int y = yb; y <= yb + 7; y++) g.put(bx + 3 * s, y, z, wall(bx + 3 * s, y, z));
        }
        g.put(bx, yb + 8, zw + 1, lamp);
        // Balcon : plancher arrondi, corbeaux dessous, garde-corps bas, braseros aux angles
        int ze = bz + 4;
        for (int x = bx - 5; x <= bx + 5; x++) for (int z = zw + 1; z <= ze; z++) {
            double d = Math.max(0, z - bz) / 4.0, e = Math.abs(x - bx) / 5.5;
            if (d * d + e * e > 1.05) continue;
            for (int y = yb; y <= yb + 4; y++) if (z > zw + 1 || Math.abs(x - bx) < 3) g.put(x, y, z, null);
            g.put(x, yb - 1, z, Math.abs(x - bx) <= 1 ? g.r("floor") : g.r("floor2"));
            int deep = (int) Math.round((1.05 - d * d - e * e) * 3.2);   // corbeaux : plus épais contre la façade
            if (z >= bz) for (int k = 1; k <= deep; k++) if (g.emptyAny(x, yb - 1 - k, z)) g.put(x, yb - 1 - k, z, k == deep ? trim : wall(x, yb - 1 - k, z));
            boolean rim = false;
            for (int[] o : N4) {
                double d2 = Math.max(0, z + o[1] - bz) / 4.0, e2 = Math.abs(x + o[0] - bx) / 5.5;
                if (d2 * d2 + e2 * e2 > 1.05 && z + o[1] > zw) rim = true;
            }
            if (rim) g.put(x, yb, z, Math.abs(x - bx) <= 2 ? g.slab(trim, false) : trim);
        }
        for (int s : new int[]{-1, 1}) g.put(bx + 4 * s, yb + 1, bz + 1, g.r("campfire"));
        for (int s : new int[]{-1, 1}) if (g.emptyAny(bx + 4 * s, yb, bz + 1)) g.put(bx + 4 * s, yb, bz + 1, trim);
        take(bx - 6, zb, bx + 6, z0 + nz - 1, 3);
        for (int x = bx - 2; x <= bx + 2; x++) for (int z = z0; z < zb; z++) if (in(x, z) && mask[I(x, z)] && lift == 0) lane.add(x * 100000L + z);
        balcony = new int[]{bx, yb, bz + 1, zw, zi + 1};
        den = new int[]{bx, yb, zb, yt};
    }

    /** Colonnes du masque libres (sans la marge du chemin de ronde). */
    private boolean clear(int ax, int az, int bx, int bz) {
        if (!in(ax, az) || !in(bx, bz)) return false;
        for (int x = ax; x <= bx; x++) for (int z = az; z <= bz; z++) if (!mask[I(x, z)]) return false;
        return true;
    }

    private final java.util.Set<Long> lane = new java.util.HashSet<>();

    // ─── 3. Tours et corps de bâtiment ───

    /** Très grand toit (forteresse Boss) : grandes tours par paires de part et d'autre du pavillon et derrière l'arène. */
    private void landmarks() {
        int cx = balcony != null ? balcony[0] : x0 + nx / 2, k = 0;
        int zFront = balcony != null ? balcony[3] - 4 : z0 + nz - 12;
        int[][] at = {{cx - 14, zFront}, {cx + 14, zFront}, {x0 + 20, g.summitZ}, {x0 + nx - 21, g.summitZ}, {g.summitX - 26, z0 + 14}, {g.summitX + 26, z0 + 14}};
        for (int[] c : at) {
            int R = k < 2 ? 4 : 5, h = k < 2 ? 21 : 15 + r.nextInt(8);
            k++;
            if (!free(c[0] - R - 1, c[1] - R - 1, c[0] + R + 1, c[1] + R + 1)) continue;
            g.roofTower(c[0], c[1], R - 0.4, yt + 1, yt + h, 40 + k);
            towers.add(new int[]{c[0], c[1], (int) Math.round((R - 0.4) * 10), yt + h});
            take(c[0] - R, c[1] - R, c[0] + R, c[1] + R, 2);
        }
    }

    /** Remplit la dalle de longs corps de bâtiment, du plus grand au plus petit, en miroir de l'axe quand c'est possible. */
    private void pack(boolean top) {
        int axis = balcony != null ? balcony[0] : x0 + nx / 2;
        int[][] sizes = top ? new int[][]{{13, 31}, {11, 27}, {15, 21}, {11, 19}, {9, 23}, {13, 15}, {9, 15}, {7, 13}, {7, 9}, {5, 11}, {5, 7}}
                : new int[][]{{9, 25}, {7, 19}, {9, 13}, {7, 11}, {5, 9}};
        for (int[] s : sizes)
            for (int n = 0; n < 40; n++) {
                boolean along = (n + s[1]) % 3 != 0;
                int[] p = find(s, along, axis);
                if (p == null) { along = !along; p = find(s, along, axis); }
                if (p == null) break;
                place(p, along, top);
                int mx = 2 * axis - p[2], mw = p[2] - p[0];
                int[] q = {mx, p[1], mx + mw, p[3]};
                if (free(q[0], q[1], q[2], q[3])) place(q, along, top);
                if (n >= 1 && s[1] > 15 && r.nextInt(3) == 0) break;   // variété : on passe à une autre taille avant d'avoir tout rempli
            }
    }

    private int[] find(int[] s, boolean along, int axis) {
        int w = along ? s[1] : s[0], d = along ? s[0] : s[1];
        for (int z = z0 + nz - d; z >= z0; z--)
            for (int k = 0; k <= nx; k++) {   // de l'axe vers les bords
                int x = axis - w / 2 + (k % 2 == 0 ? k / 2 : -(k / 2 + 1));
                if (x < x0 || x + w > x0 + nx) continue;
                if (used[I(x, z)] || used[I(x + w - 1, z)] || used[I(x, z + d - 1)] || used[I(x + w - 1, z + d - 1)]) continue;
                if (free(x, z, x + w - 1, z + d - 1)) return new int[]{x, z, x + w - 1, z + d - 1};
            }
        return null;
    }

    private void place(int[] p, boolean along, boolean top) {
        int w = Math.min(p[2] - p[0], p[3] - p[1]) + 1, l = Math.max(p[2] - p[0], p[3] - p[1]) + 1;
        take(p[0], p[1], p[2], p[3], w >= 9 ? 3 : 2);
        int yb = yt + 1, low = top ? 3 : 2;
        if (flat) { terraceHouse(p, along, yb + low + 1 + r.nextInt(3), top); return; }
        houses.add(new House(p[0], p[1], p[2], p[3], yb, along, top));
        List<Comp> cs = new ArrayList<>();
        // Sections de hauteurs différentes le long du faîte : le toit n'est jamais d'une seule ligne
        int parts = l >= 25 ? 3 : l >= 17 ? 2 : 1, a = along ? p[0] : p[1], prev = -1;
        for (int k = 0; k < parts; k++) {
            int b = k == parts - 1 ? (along ? p[2] : p[3]) : a + l / parts - 1 + r.nextInt(3) - 1;
            int h = low + r.nextInt(top ? 4 : 2);
            if (h == prev) h++;
            prev = h;
            int in = parts == 3 && k == 1 || w < 9 ? 0 : parts > 1 && r.nextBoolean() ? 1 : 0;   // une aile un peu plus étroite
            cs.add(along ? new Comp(a, p[1] + in, b, p[3] - in, true, yb + h, true) : new Comp(p[0] + in, a, p[2] - in, b, false, yb + h, true));
            a = b + 1;
        }
        // Transept : un pignon tourné vers l'avant au milieu d'un grand corps
        if (w >= 9 && l >= 19) {
            int c = (along ? p[0] + p[2] : p[1] + p[3]) / 2 + r.nextInt(5) - 2, hw = w >= 13 ? 4 : 3;
            int h = low + 3 + r.nextInt(2);
            cs.add(along ? new Comp(c - hw, p[1], c + hw, p[3], false, yb + h, true) : new Comp(p[0], c - hw, p[2], c + hw, true, yb + h, true));
        }
        // Lucarnes
        List<Comp> main = new ArrayList<>(cs);
        if (w >= 9 && !ruined) for (Comp m : main) {
            if (m.along != along) continue;
            int u0 = along ? m.x0 : m.z0, u1 = along ? m.x1 : m.z1;
            for (int u = u0 + 4; u <= u1 - 4; u += 6) for (int s : new int[]{0, 1}) {
                if (r.nextInt(4) == 0) continue;
                int e = m.eave + slope * 2 + 1;
                Comp c = along ? new Comp(u - 1, s == 0 ? m.z0 + 1 : m.z1 - 4, u + 1, s == 0 ? m.z0 + 4 : m.z1 - 1, false, e, false)
                        : new Comp(s == 0 ? m.x0 + 1 : m.x1 - 4, u - 1, s == 0 ? m.x0 + 4 : m.x1 - 1, u + 1, true, e, false);
                c.dormer = true;
                cs.add(c);
            }
        }
        build(cs, yb, Integer.MIN_VALUE, false);
        Comp m = main.get(r.nextInt(parts));
        if (!ruined && !broken || r.nextInt(3) == 0) {   // cheminée sur un versant, plus haute que le faîte
            int half = (w - 1) / 2, off = Math.max(1, half / 2), u = (along ? m.x0 : m.z0) + 2, c = along ? (m.z0 + m.z1) / 2 - off : (m.x0 + m.x1) / 2 - off;
            int cx = along ? u : c, cz = along ? c : u;
            g.chimney(cx, cz, m.eave, m.eave + slope * half + 2);
            if (w >= 11) g.chimney(cx + (along ? 1 : 0), cz + (along ? 0 : 1), m.eave, m.eave + slope * half + 1);
        }
    }

    // ─── 4. Volumes : plusieurs toits à deux pans fondus en un seul ───

    /** Un toit à deux pans : emprise des murs, faîte le long de x ou de z, hauteur de l'égout (premier rang de tuiles). */
    private static final class Comp {
        final int x0, z0, x1, z1, eave;
        final boolean along, over;
        boolean dormer;

        Comp(int x0, int z0, int x1, int z1, boolean along, int eave, boolean over) {
            this.x0 = x0; this.z0 = z0; this.x1 = x1; this.z1 = z1; this.along = along; this.eave = eave; this.over = over;
        }

        boolean in(int x, int z) { return x >= x0 && x <= x1 && z >= z0 && z <= z1; }
    }

    private static final class Cell { int top; boolean wall, ridge; Direction up; Comp c; }

    /** {@code front} : axe du pavillon (pas de fenêtre dans l'arche), sinon {@code Integer.MIN_VALUE}. */
    private void build(List<Comp> cs, int yb, int front, boolean pavilion) {
        noble = pavilion;
        int ax = Integer.MAX_VALUE, az = ax, bx = Integer.MIN_VALUE, bz = bx;
        for (Comp c : cs) { ax = Math.min(ax, c.x0 - 1); az = Math.min(az, c.z0 - 1); bx = Math.max(bx, c.x1 + 1); bz = Math.max(bz, c.z1 + 1); }
        Map<Long, Cell> map = new HashMap<>();
        for (int x = ax; x <= bx; x++) for (int z = az; z <= bz; z++) {
            boolean wall = false;
            for (Comp c : cs) if (!c.dormer && c.in(x, z)) wall = true;
            Cell best = null;
            for (Comp c : cs) {
                int o = c.over ? 1 : 0;
                if (x < c.x0 - o || x > c.x1 + o || z < c.z0 - o || z > c.z1 + o) continue;
                int e0 = c.along ? z - c.z0 : x - c.x0, e1 = c.along ? c.z1 - z : c.x1 - x, k = Math.min(e0, e1);
                int top = c.eave + slope * k;
                if (best != null && best.top >= top) continue;
                best = new Cell();
                best.top = top;
                best.c = c;
                best.ridge = e0 == e1;
                best.up = c.along ? e0 < e1 ? Direction.SOUTH : Direction.NORTH : e0 < e1 ? Direction.EAST : Direction.WEST;
            }
            if (best == null) continue;
            best.wall = wall;
            map.put(key(x, z), best);
        }
        boolean lifted = broken && !noble && bx - ax + bz - az > 22;
        int cut = (ax + bx) / 2 + (az + bz) / 2, off = r.nextInt(3) - 1;
        for (var en : map.entrySet()) {
            int x = (int) (en.getKey() >> 32), z = (int) (long) en.getKey();
            Cell c = en.getValue();
            int lo = c.top - slope;
            if (c.wall) for (int[] o : N4) {
                Cell n = map.get(key(x + o[0], z + o[1]));
                lo = Math.min(lo, n == null || !n.wall ? yb - 1 : n.top);
            }
            // Toit effondré (ruines) : des trous francs, la charpente dessous
            boolean inner = c.wall && lo >= yb;
            if (ruined && !noble) {
                double t = noise(x, z, 0.16, 21);
                if (t > 0.60) {
                    boolean raft = Math.floorMod(c.c.along ? x : z, 3) == 0;
                    if (inner) { if (raft) g.put(x, c.top - 1, z, axis(beam, !c.c.along)); else if (t > 0.70 && g.emptyAny(x, yb, z)) g.put(x, yb, z, r.nextInt(3) == 0 ? b(Blocks.MOSS_BLOCK) : g.slab(b(Blocks.MOSSY_COBBLESTONE), false)); continue; }
                    if (!c.wall) continue;
                    int cutY = Math.max(yb, c.top - 1 - (int) ((t - 0.60) * 26));   // mur rogné
                    for (int y = yb; y <= cutY; y++) g.put(x, y, z, wall(x, y, z));
                    continue;
                }
            }
            int lift = 0;
            if (lifted) {   // Faille : un morceau du toit s'est détaché et flotte
                double q = x - ax + z - az - (bx - ax + bz - az) / 2.0 + (noise(x, z, 0.3, 22) - 0.5) * 7 + off * 3;
                if (Math.abs(q) < 1.2) { if (!c.wall) continue; for (int y = yb; y < Math.min(c.top - 2, yb + 3); y++) if (lo < yb) g.put(x, y, z, wall(x, y, z)); continue; }
                if (q > 0) lift = 3 + (int) Math.min(3, q / 7);
            }
            if (lift > 0) {
                for (int y = yb; y < c.top - 1; y++) if (lo < yb && y < c.top - 1 - noise(x, z, 0.35, 23) * 3) g.put(x, y, z, wall(x, y, z));   // le mur reste au sol, arasé
                g.put(x, c.top + lift - 1, z, noise(x, z, 0.4, 24) > 0.58 ? b(Blocks.CRYING_OBSIDIAN) : full[0]);
                roof(x, c.top + lift, z, c);
                continue;
            }
            if (c.wall) for (int y = Math.max(yb, lo + 1); y < c.top; y++) {
                boolean dorm = c.c.dormer;
                BlockState s = y > c.top - slope && !dorm && lo >= yb ? tile(x, y, z, noble ? nobleFull : full) : wall(x, y, z);
                if (lo < yb && y == c.c.eave - 1 && !dorm) s = trim;
                g.put(x, y, z, s);
            } else if (slope > 1) g.put(x, c.top - 1, z, tile(x, c.top - 1, z, noble ? nobleFull : full));
            roof(x, c.top, z, c);
        }
        for (Comp c : cs) openings(c, yb, front, map);
    }

    private static long key(int x, int z) { return ((long) x << 32) | (z & 0xffffffffL); }

    private static BlockState axis(BlockState s, boolean x) {
        return s.hasProperty(RotatedPillarBlock.AXIS) ? s.setValue(RotatedPillarBlock.AXIS, x ? Direction.Axis.X : Direction.Axis.Z) : s;
    }

    /** Tuile à cet endroit : ton principal, second ton en plaques, usure plus rare. */
    private BlockState tile(int x, int y, int z, BlockState[] p) {
        double t = noise(x + y * 0.7, z - y * 0.4, 0.13, 31), h = IslandShaper.hash(x * 3 + y, z * 5 - y, seed + 32);
        if (frost) return t > 0.54 ? p[2] : h < 0.25 ? p[1] : p[0];
        return t > 0.64 || h < 0.05 ? p[2] : t < 0.40 || h > 0.9 ? p[1] : p[0];
    }

    private void roof(int x, int y, int z, Cell c) {
        if (c.ridge) { g.put(x, y, z, axis(ridge, c.c.along)); return; }
        BlockState s = tile(x, y, z, noble ? nobleTiles : tiles);
        if (s.hasProperty(StairBlock.FACING)) s = s.setValue(StairBlock.FACING, c.up);
        g.put(x, y, z, s);
        if (frost && !s.hasProperty(StairBlock.FACING) && g.emptyAny(x, y + 1, z)) g.put(x, y + 1, z, b(Blocks.SNOW));
    }

    /** Fenêtres des murs gouttereaux, baie et colombage des pignons, épis de faîtage. */
    private void openings(Comp c, int yb, int front, Map<Long, Cell> map) {
        int cx = (c.x0 + c.x1) / 2, cz = (c.z0 + c.z1) / 2, half = c.along ? (c.z1 - c.z0) / 2 : (c.x1 - c.x0) / 2;
        for (int s : new int[]{0, 1}) {
            int gx = c.along ? s == 0 ? c.x0 : c.x1 : cx, gz = c.along ? cz : s == 0 ? c.z0 : c.z1;
            int ox = c.along ? s == 0 ? -1 : 1 : 0, oz = c.along ? 0 : s == 0 ? -1 : 1;
            if (c.dormer) {   // face de la lucarne : une seule vitre, côté égout
                int y = c.eave;
                Cell n = map.get(key(gx + ox, gz + oz)), me = map.get(key(gx, gz));
                if (n != null && me != null && me.c == c && n.top < y) g.put(gx, y, gz, r.nextInt(3) == 0 ? lamp : glass);
                continue;
            }
            if (map.containsKey(key(gx + ox, gz + oz)) && map.get(key(gx + ox, gz + oz)).wall) continue;   // mur mitoyen
            boolean lit = r.nextInt(5) < 2;
            for (int k = -half; k <= half; k++) {   // poutre à la base du pignon, sablière
                int x = gx + (c.along ? 0 : k), z = gz + (c.along ? k : 0);
                if (!g.emptyAny(x, c.eave - 1, z)) g.put(x, c.eave - 1, z, half >= 3 ? axis(beam, !c.along) : trim);
            }
            int win = Math.min(1, half / 4), top = c.eave + slope * half - 3;
            for (int y = c.eave + 1; y <= Math.min(top, c.eave + 1 + half / 2); y++) for (int k = -win; k <= win; k++) {
                int x = gx + (c.along ? 0 : k), z = gz + (c.along ? k : 0);
                if (!g.emptyAny(x, y, z)) g.put(x, y, z, lit ? lamp : glass);
            }
            int ry = c.eave + slope * half + 1;   // épi
            Cell me = map.get(key(gx, gz));
            if (half >= 4 && me != null && me.c == c && g.emptyAny(gx, ry, gz) && !g.emptyAny(gx, ry - 1, gz)) {
                g.put(gx, ry, gz, g.r("fence"));
                g.put(gx, ry + 1, gz, b("nether".equals(th) || broken ? Blocks.END_ROD : Blocks.LIGHTNING_ROD));
            }
        }
        if (c.dormer || c.eave - yb < 3) return;
        for (int x = c.x0; x <= c.x1; x++) for (int z = c.z0; z <= c.z1; z++) {
            boolean ex = x == c.x0 || x == c.x1, ez = z == c.z0 || z == c.z1;
            if (!ex && !ez || g.emptyAny(x, yb, z)) continue;
            if (ex && ez) { for (int y = yb; y < c.eave - 1; y++) if (!g.emptyAny(x, y, z)) g.put(x, y, z, beam); continue; }
            int u = ex ? z - cz : x - cx;
            if (Math.floorMod(u, 4) != 2 || front != Integer.MIN_VALUE && Math.abs(x - front) <= 4) continue;
            BlockState w = IslandShaper.hash(x, z, seed + 41) < 0.35 ? lamp : glass;
            for (int y = yb + 1; y <= Math.min(yb + 2, c.eave - 2); y++) if (!g.emptyAny(x, y, z)) g.put(x, y, z, w);
        }
    }

    // ─── 5. Désert : maisons en terrasse, coupoles, toiles tendues ───

    private static final Block[][] CLOTH = {{Blocks.ORANGE_WOOL, Blocks.WHITE_WOOL}, {Blocks.CYAN_WOOL, Blocks.WHITE_WOOL}, {Blocks.RED_WOOL, Blocks.YELLOW_WOOL}};

    private void terraceHouse(int[] p, boolean along, int y1, boolean roofTop) {
        int l = along ? p[2] - p[0] + 1 : p[3] - p[1] + 1, w = along ? p[3] - p[1] + 1 : p[2] - p[0] + 1, parts = l >= 23 ? 3 : l >= 13 ? 2 : 1, a = along ? p[0] : p[1];
        int dome = r.nextInt(parts);
        for (int k = 0; k < parts; k++) {
            int b = k == parts - 1 ? along ? p[2] : p[3] : a + l / parts - 1;
            int ax = along ? a : p[0], az = along ? p[1] : a, bx = along ? b : p[2], bz = along ? p[3] : b;
            houses.add(new House(ax, az, bx, bz, yt + 1, bx - ax >= bz - az, roofTop));   // chaque corps a ses quatre murs
            int top = y1 + (k == dome ? 2 : r.nextInt(3)), cx = (ax + bx) / 2, cz = (az + bz) / 2;
            for (int x = ax; x <= bx; x++) for (int z = az; z <= bz; z++) {
                boolean ex = x == ax || x == bx, ez = z == az || z == bz;
                if (ex || ez) {
                    int u = ex ? z - cz : x - cx;
                    for (int y = yt + 1; y < top; y++) {
                        BlockState s = ex && ez ? beam : y == top - 1 ? b(Blocks.CHISELED_SANDSTONE) : wall(x, y, z);
                        if (!(ex && ez) && Math.floorMod(u, 4) == 0 && y >= yt + 2 && y <= yt + 3) s = IslandShaper.hash(x, z, seed + 41) < 0.4 ? lamp : b(Blocks.CYAN_STAINED_GLASS);
                        g.put(x, y, z, s);
                    }
                    g.put(x, top + 1, z, ex && ez ? wall(x, top + 1, z) : Math.floorMod(x + z, 2) == 0 ? g.slab(b(Blocks.CUT_SANDSTONE), false) : null);
                }
                g.put(x, top, z, ex || ez ? b(Blocks.CUT_SANDSTONE) : noise(x, z, 0.2, 51) > 0.6 ? b(Blocks.SMOOTH_SANDSTONE) : b(Blocks.SANDSTONE));
            }
            int m = Math.min(bx - ax, bz - az) / 2;
            if (k == dome && m >= 3) dome(cx, cz, top + 1, Math.min(m - 1, 6));
            else if (m >= 2) canopy(cx, cz, top + 1, Math.min((bx - ax) / 2 - 1, 4), Math.min((bz - az) / 2 - 1, 4), CLOTH[r.nextInt(CLOTH.length)]);
            a = b + 1;
        }
    }

    private void dome(int cx, int cz, int y, int R) {
        BlockState a = b(r.nextBoolean() ? Blocks.CYAN_TERRACOTTA : Blocks.ORANGE_TERRACOTTA), rib = b(Blocks.CUT_SANDSTONE);
        for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) {   // tambour
            double d = Math.hypot(x, z);
            if (d <= R + 0.3) g.put(cx + x, y, cz + z, d > R - 0.8 ? b(Blocks.CHISELED_SANDSTONE) : rib);
        }
        int h = (int) Math.round(R * 1.35) + 1;
        for (int k = 0; k < h; k++) {
            double t = k / (double) h, q = R * Math.sqrt(1 - t * t) * (1 + 0.12 * Math.sin(t * Math.PI));
            for (int x = -R - 1; x <= R + 1; x++) for (int z = -R - 1; z <= R + 1; z++) {
                double d = Math.hypot(x, z);
                if (d <= q + 0.2 && d > q - 1.6) g.put(cx + x, y + 1 + k, cz + z, x == 0 || z == 0 ? k == 0 ? b(Blocks.GOLD_BLOCK) : rib : a);
            }
        }
        g.put(cx, y + 1 + h, cz, b(Blocks.GOLD_BLOCK));
        g.put(cx, y + 2 + h, cz, b(Blocks.LIGHTNING_ROD));
    }

    /** Toile rayée tendue sur quatre mâts, un peu creusée au milieu. */
    private void canopy(int cx, int cz, int y, int hx, int hz, Block[] cloth) {
        if (hx < 1 || hz < 1) return;
        for (int x = -hx; x <= hx; x++) for (int z = -hz; z <= hz; z++) {
            boolean post = Math.abs(x) == hx && Math.abs(z) == hz;
            if (post) for (int k = 0; k < 3; k++) fence(cx + x, y + k, cz + z);
            boolean sag = hx > 1 && hz > 1 && Math.abs(x) < hx - 1 && Math.abs(z) < hz - 1 || Math.abs(x) + Math.abs(z) < 1;
            g.put(cx + x, y + (sag ? 2 : 3), cz + z, b(cloth[Math.floorMod(x, 2)]));
        }
    }

    // ─── 6. Petites cours et chemins de ronde ───

    private void courts(boolean top) {
        int[][] sizes = {{7, 7}, {5, 7}, {7, 5}, {5, 5}, {3, 5}, {5, 3}};
        int n = 0, axis = balcony != null ? balcony[0] : x0 + nx / 2;
        for (int[] s : sizes) for (int k = 0; k < 6 && n < 14; k++) {
            int[] p = find(new int[]{s[1], s[0]}, true, axis);
            if (p == null) break;
            take(p[0], p[1], p[2], p[3], 2);
            int cx = (p[0] + p[2]) / 2, cz = (p[1] + p[3]) / 2, hx = (p[2] - p[0]) / 2, hz = (p[3] - p[1]) / 2;
            switch ((n++ + (top ? 0 : 1)) % 4) {
                case 0 -> planter(cx, cz, hx, hz);
                case 1 -> { if (hx >= 2 && hz >= 2) ballista(cx, cz); else brazier(cx, cz); }
                case 2 -> brazier(cx, cz);
                default -> { if (hx >= 2 && hz >= 2) canopy(cx, cz, yt + 1, 2, 2, cloth()); else planter(cx, cz, hx, hz); }
            }
        }
    }

    /** Terrasses étroites entre deux façades : un meuble de rempart de loin en loin, au milieu de la terrasse (jamais contre une fenêtre). */
    private void ledges() {
        int n = r.nextInt(4);
        for (int x = x0 + 5 + r.nextInt(4); x < x0 + nx - 5; x += 9 + r.nextInt(5)) {
            int a = -1, b = -1;
            for (int z = z0 + nz - 1; z >= z0; z--) { if (!mask[I(x, z)]) { if (a >= 0) break; continue; } if (a < 0) a = z; b = z; }
            if (a < 0 || a - b < 4 || a - b > 12) continue;
            int z = (a + b + 1) / 2;
            if (!clear(x - 2, z - 2, x + 2, z + 1) || used[I(x, z)] && !g.emptyAny(x, yt + 1, z)) continue;
            switch (n++ % 4) {
                case 0 -> planter(x, z, 2, 1);
                case 1 -> brazier(x, z);
                case 2 -> { if (clear(x - 2, z - 2, x + 2, z + 2)) ballista(x, z); else brazier(x, z); }
                default -> canopy(x, z, yt + 1, 2, 1, flat ? CLOTH[r.nextInt(3)] : cloth());
            }
        }
    }

    private Block[] cloth() {
        return switch (th) {
            case "stone" -> new Block[]{Blocks.RED_WOOL, Blocks.YELLOW_WOOL};
            case "nether" -> new Block[]{Blocks.BLACK_WOOL, Blocks.RED_WOOL};
            case "frost" -> new Block[]{Blocks.LIGHT_BLUE_WOOL, Blocks.WHITE_WOOL};
            case "ruins" -> new Block[]{Blocks.GREEN_WOOL, Blocks.LIME_WOOL};
            case "rift" -> new Block[]{Blocks.PURPLE_WOOL, Blocks.BLACK_WOOL};
            default -> CLOTH[0];
        };
    }

    private void fence(int x, int y, int z) {
        g.put(x, y, z, g.r("fence"));
        if (g.in(x, y, z)) g.connectables.add(new int[]{x, y, z});
    }

    private void banner(int x, int y, int z) {
        if (g.emptyAny(x, y, z)) g.attach.add(new FortressGen.Attach(x, y, z, g.theme.wallBanner().setValue(WallBannerBlock.FACING, Direction.SOUTH), false));
    }

    /** Bac de plantation : bordure du thème, terre, buissons (rien de vivant au nether et à la Faille : gravats et cristaux). */
    private void planter(int cx, int cz, int hx, int hz) {
        boolean dead = broken || "nether".equals(th);
        BlockState soil = dead ? b(broken ? Blocks.END_STONE : Blocks.SOUL_SOIL) : frost ? b(Blocks.SNOW_BLOCK) : flat ? b(Blocks.SAND) : b(Blocks.MOSS_BLOCK);
        BlockState[] life = dead ? new BlockState[]{b(broken ? Blocks.AMETHYST_BLOCK : Blocks.NETHER_WART_BLOCK), b(broken ? Blocks.OBSIDIAN : Blocks.SHROOMLIGHT)}
                : new BlockState[]{leaf(frost ? Blocks.SPRUCE_LEAVES : flat ? Blocks.ACACIA_LEAVES : Blocks.OAK_LEAVES), leaf(frost ? Blocks.SPRUCE_LEAVES : Blocks.FLOWERING_AZALEA_LEAVES)};
        for (int x = -hx; x <= hx; x++) for (int z = -hz; z <= hz; z++) {
            boolean e = Math.abs(x) == hx || Math.abs(z) == hz;
            if (e) { g.put(cx + x, yt + 1, cz + z, Math.abs(x) == hx && Math.abs(z) == hz ? trim : g.slab(trim, false)); continue; }
            g.put(cx + x, yt + 1, cz + z, flat ? b(Blocks.SMOOTH_SANDSTONE) : soil);
            double t = noise(cx + x, cz + z, 0.45, 61);
            if (t > 0.45) g.put(cx + x, yt + 2, cz + z, life[t > 0.62 ? 1 : 0]);
        }
        if (hx < 2 || hz < 2 || dead) return;
        BlockState log = b(frost ? Blocks.SPRUCE_LOG : flat ? Blocks.ACACIA_LOG : Blocks.OAK_LOG);
        for (int y = 2; y <= 4; y++) g.put(cx, yt + y, cz, log);
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) for (int y = 4; y <= 6; y++)
            if (x * x + z * z + (y - 4.5) * (y - 4.5) * 1.6 <= 5 + r.nextInt(2) && g.emptyAny(cx + x, yt + y, cz + z)) g.put(cx + x, yt + y, cz + z, life[0]);
    }

    private static BlockState leaf(Block k) { return k.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true); }

    private void brazier(int cx, int cz) {
        for (int[] o : N4) g.put(cx + o[0], yt + 1, cz + o[1], g.slab(trim, false));
        g.put(cx, yt + 1, cz, trim);
        g.put(cx, yt + 2, cz, g.r("campfire"));
    }

    /** Baliste tournée vers le pont : affût, arc, trait. */
    private void ballista(int cx, int cz) {
        BlockState wood = b("nether".equals(th) ? Blocks.CRIMSON_PLANKS : broken ? Blocks.WARPED_PLANKS : Blocks.SPRUCE_PLANKS);
        for (int z = -2; z <= 1; z++) g.put(cx, yt + 1, cz + z, axis(beam, false));
        for (int s : new int[]{-1, 1}) { g.put(cx + s, yt + 1, cz - 1, g.slab(wood, false)); g.put(cx + s, yt + 1, cz + 1, g.slab(wood, false)); }
        for (int z = -1; z <= 2; z++) g.put(cx, yt + 2, cz + z, g.slab(wood, false));
        for (int s : new int[]{-1, 1}) { fence(cx + s, yt + 2, cz + 1); fence(cx + 2 * s, yt + 2, cz); }
        g.put(cx, yt + 3, cz + 1, b(Blocks.END_ROD).setValue(EndRodBlock.FACING, Direction.SOUTH));
    }

    /** La dalle nue devient un pavage : allée claire jusqu'à l'arène, plaques usées, bordure le long des murs. */
    private void pave() {
        BlockState main = g.r("floor2"), alt = g.r("floor"), worn = g.r("wall2");
        for (int x = x0; x < x0 + nx; x++) for (int z = z0; z < z0 + nz; z++) {
            if (!mask[I(x, z)] || !g.emptyAny(x, yt + 1, z) || g.empty(x, yt, z)) continue;
            boolean wall = false;
            for (int[] o : N4) wall |= !g.emptyAny(x + o[0], yt + 1, z + o[1]);
            double t = noise(x, z, 0.11, 71), h = IslandShaper.hash(x, z, seed + 72);
            BlockState s = lane.contains(x * 100000L + z) ? alt : wall ? h < 0.75 ? trim : main : t > 0.60 ? h < 0.7 ? alt : main : t < 0.40 ? h < 0.55 ? worn : main : h < 0.06 ? worn : main;
            g.put(x, yt, z, s);
            if (ruined && t < 0.38 && h > 0.5) g.put(x, yt + 1, z, b(Blocks.MOSS_CARPET));
            if (frost && h > 0.45 && t > 0.42) g.put(x, yt + 1, z, b(Blocks.SNOW));
        }
    }
}
