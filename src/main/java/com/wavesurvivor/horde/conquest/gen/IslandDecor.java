package com.wavesurvivor.horde.conquest.gen;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * 2.3.1 — ÎLES VIVANTES : tout ce qui habille le terrain d'une île (forteresse en montagne, classique, de Boss, camps).
 * <ul>
 *   <li>{@link #soil} : sol en grandes taches de matières proches (bruit lent), jamais bloc par bloc ;</li>
 *   <li>{@link #spike} : dessous en quelques grandes pointes effilées, au lieu de stalactites d'un bloc semées au hasard ;</li>
 *   <li>{@link #groves} : bosquets composés (grand arbre, petits, buissons, rocher ou tronc couché), séparés par des clairières ;</li>
 *   <li>{@link #meadow} : herbes et fleurs par nappes ;</li>
 *   <li>{@link #cascadeIslet} et {@link #islets} : une cascade qui tombe dans le bassin d'un îlot plus bas, un ou deux îlots satellites.</li>
 * </ul>
 * Fonctions de position (bruit) ou tirages dérivés seulement : le plan des salles ne change pas.
 */
public final class IslandDecor {

    /** Hauteur de la première case libre au-dessus du sol naturel, ou {@code Integer.MIN_VALUE} (pas de sol, zone réservée). */
    interface Ground { int y(int x, int z); }

    private final FortressGen g;
    private final Random r;
    private final Ground ground;
    private final String th;
    private final long seed;

    IslandDecor(FortressGen g, Random r, Ground ground, long seed) {
        this.g = g;
        this.r = r;
        this.ground = ground;
        this.th = g.theme.id;
        this.seed = seed;
    }

    private static BlockState b(Block bl) { return bl.defaultBlockState(); }

    // ─── Sol et dessous (fonctions de position) ───

    /** Dessus du sol : grandes taches de matières proches de {@code base} (dessus du thème). */
    public static BlockState soil(String theme, int x, int z, long seed, BlockState base) {
        double grain = (IslandShaper.hash(x, z, seed + 305) - 0.5) * 0.11;   // lisière en pointillé : jamais un bord net
        double a = TerrainPass.fbm(x, z, 0.075, seed + 301) + grain, c = TerrainPass.fbm(x + 400, z, 0.06, seed + 303) + grain;
        boolean A = a > 0.62, C = c > 0.68, core = c > 0.76;
        return switch (theme) {
            case "frost" -> core ? b(c > 0.83 ? Blocks.COARSE_DIRT : Blocks.PODZOL) : a > 0.76 ? b(Blocks.PACKED_ICE) : base;
            case "nether" -> C ? b(core ? Blocks.SOUL_SOIL : Blocks.NETHERRACK) : a > 0.72 ? b(Blocks.NETHER_WART_BLOCK) : base;
            case "desert" -> C ? b(c > 0.84 ? Blocks.COARSE_DIRT : Blocks.SMOOTH_SANDSTONE) : A ? b(Blocks.SANDSTONE) : base;
            case "rift" -> core ? b(c > 0.8 ? Blocks.AMETHYST_BLOCK : Blocks.CALCITE) : a > 0.76 ? b(Blocks.SCULK) : base;
            case "ruins" -> core ? b(c > 0.83 ? Blocks.ROOTED_DIRT : Blocks.PODZOL) : A ? b(Blocks.MOSS_BLOCK) : base;
            default -> core ? b(c > 0.83 ? Blocks.COARSE_DIRT : Blocks.PODZOL) : A ? b(Blocks.MOSS_BLOCK) : base;
        };
    }

    /** Matières que {@link #soil} peut poser en plus du dessus du thème. */
    static Block[] soilBlocks(String theme) {
        return switch (theme) {
            case "frost" -> new Block[]{Blocks.COARSE_DIRT, Blocks.PODZOL, Blocks.PACKED_ICE};
            case "nether" -> new Block[]{Blocks.SOUL_SOIL, Blocks.NETHERRACK, Blocks.NETHER_WART_BLOCK};
            case "desert" -> new Block[]{Blocks.COARSE_DIRT, Blocks.SMOOTH_SANDSTONE, Blocks.SANDSTONE};
            case "rift" -> new Block[]{Blocks.AMETHYST_BLOCK, Blocks.CALCITE, Blocks.SCULK};
            default -> new Block[]{Blocks.ROOTED_DIRT, Blocks.COARSE_DIRT, Blocks.PODZOL, Blocks.MOSS_BLOCK};
        };
    }

    /**
     * Grandes pointes du dessous : épaisseur ajoutée à la colonne (0 hors des pointes). Une pointe au plus par maille de {@code cell}
     * blocs, présente une fois sur deux, effilée et un peu tordue ; {@code len} = longueur maximale.
     */
    static double spike(double x, double z, long seed, double cell, double len) {
        x += (IslandShaper.noise(x * 0.15, z * 0.15, seed + 311) - 0.5) * 3;
        z += (IslandShaper.noise(x * 0.15 + 9, z * 0.15, seed + 312) - 0.5) * 3;
        long ci = (long) Math.floor(x / cell), cj = (long) Math.floor(z / cell);
        double best = 0;
        for (long i = ci - 1; i <= ci + 1; i++)
            for (long j = cj - 1; j <= cj + 1; j++) {
                if (IslandShaper.hash(i, j, seed + 313) < 0.45) continue;
                double px = (i + 0.25 + 0.5 * IslandShaper.hash(i, j, seed + 314)) * cell, pz = (j + 0.25 + 0.5 * IslandShaper.hash(i, j, seed + 315)) * cell;
                double size = 0.45 + 0.55 * IslandShaper.hash(i, j, seed + 316), rad = cell * 0.42 * (0.6 + 0.4 * size);
                double d = Math.hypot(x - px, z - pz) / rad;
                if (d < 1) best = Math.max(best, len * size * Math.pow(1 - d, 1.7));
            }
        return best;
    }

    // ─── Bosquets ───

    private final List<int[]> placed = new ArrayList<>();

    /** Pose jusqu'à {@code max} bosquets dans le rectangle donné, espacés d'au moins {@code gap} blocs. */
    void groves(int x0, int z0, int x1, int z1, int max, int gap) {
        int n = 0;
        for (int t = 0; t < max * 40 && n < max; t++) {
            int x = x0 + r.nextInt(x1 - x0 + 1), z = z0 + r.nextInt(z1 - z0 + 1);
            if (!fits(x, z, 3)) continue;
            boolean near = false;
            for (int[] p : placed) if (Math.hypot(p[0] - x, p[1] - z) < gap) { near = true; break; }
            if (near) continue;
            placed.add(new int[]{x, z});
            grove(x, z);
            n++;
        }
    }

    /** Sol naturel tout autour (rayon {@code rad}), sans marche de plus de 3 blocs. */
    private boolean fits(int x, int z, int rad) {
        int y = ground.y(x, z);
        if (y == Integer.MIN_VALUE || !g.emptyAny(x, y, z)) return false;
        for (int[] o : new int[][]{{rad, 0}, {-rad, 0}, {0, rad}, {0, -rad}}) {
            int yo = ground.y(x + o[0], z + o[1]);
            if (yo == Integer.MIN_VALUE || Math.abs(yo - y) > rad * 2) return false;
        }
        return true;
    }

    private void grove(int x, int z) {
        int kind = r.nextInt(10);
        if (kind < 5) tree(x, z, true);                   // un grand arbre et ses petits
        else if (kind < 7) boulder(x, z, 1.7 + r.nextDouble() * 1.1);
        else if (kind < 8) fallen(x, z);
        else tree(x, z, false);
        int small = kind < 5 ? 1 + r.nextInt(3) : 1 + r.nextInt(2);
        for (int k = 0, t = 0; k < small && t < 14; t++) {
            int[] p = around(x, z, 4, 7);
            if (!fits(p[0], p[1], 1)) continue;
            tree(p[0], p[1], false);
            k++;
        }
        for (int k = 0, t = 0, n = 2 + r.nextInt(3); k < n && t < 16; t++) {
            int[] p = around(x, z, 2.5, 6.5);
            if (!fits(p[0], p[1], 1)) continue;
            bush(p[0], p[1]);
            k++;
        }
        int flower = r.nextInt(8);
        for (int dx = -7; dx <= 7; dx++)
            for (int dz = -7; dz <= 7; dz++) {
                double d = Math.hypot(dx, dz) / 7.5;
                if (d < 1 && r.nextDouble() < 0.42 * (1 - d * d)) plant(x + dx, z + dz, flower, 0.3);
            }
    }

    private int[] around(int x, int z, double a, double b) {
        double an = r.nextDouble() * Math.PI * 2, d = a + r.nextDouble() * (b - a);
        return new int[]{(int) Math.round(x + Math.cos(an) * d), (int) Math.round(z + Math.sin(an) * d)};
    }

    /** Herbes par nappes : denses où le bruit est haut, rien dans les clairières. */
    void meadow(int x0, int z0, int x1, int z1) {
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++) {
                double m = IslandShaper.noise(x * 0.09, z * 0.09, seed + 321);
                if (m < 0.5 || r.nextDouble() > (m - 0.46) * 0.75) continue;
                plant(x, z, (int) (IslandShaper.noise(x * 0.05, z * 0.05, seed + 322) * 8), 0.14);
            }
    }

    /** Buissons isolés, sur un sol assez régulier. */
    void bushes(int x0, int z0, int x1, int z1, int max) {
        for (int t = 0, n = 0; t < max * 12 && n < max; t++) {
            int x = x0 + r.nextInt(x1 - x0 + 1), z = z0 + r.nextInt(z1 - z0 + 1);
            if (!fits(x, z, 2)) continue;
            bush(x, z);
            n++;
        }
    }

    // ─── Plantes ───

    private void P(int x, int y, int z, BlockState s) { if (g.emptyAny(x, y, z)) g.setAny(x, y, z, s); }

    /** Une plante qui tient sur ce sol (rien si aucune ne convient). {@code flower} = fleur de la nappe, {@code pf} = part de fleurs. */
    private void plant(int x, int z, int flower, double pf) {
        int y = ground.y(x, z);
        if (y == Integer.MIN_VALUE || !g.emptyAny(x, y, z)) return;
        BlockState s = g.getAny(x, y - 1, z);
        if (s == null) return;
        boolean f = r.nextDouble() < pf;
        double q = r.nextDouble();
        boolean earth = s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.MOSS_BLOCK) || s.is(Blocks.PODZOL) || s.is(Blocks.COARSE_DIRT) || s.is(Blocks.ROOTED_DIRT);
        switch (th) {
            case "frost" -> {
                if (earth) P(x, y, z, f ? b(Blocks.SWEET_BERRY_BUSH).setValue(SweetBerryBushBlock.AGE, 1 + r.nextInt(3)) : b(q < 0.7 ? Blocks.FERN : Blocks.DEAD_BUSH));
                else if (s.is(Blocks.SNOW_BLOCK)) P(x, y, z, b(Blocks.SNOW).setValue(SnowLayerBlock.LAYERS, 1 + r.nextInt(3)));
            }
            case "nether" -> {
                if (s.is(Blocks.CRIMSON_NYLIUM)) P(x, y, z, b(f ? Blocks.CRIMSON_FUNGUS : q < 0.8 ? Blocks.CRIMSON_ROOTS : Blocks.WARPED_ROOTS));
                else if (s.is(Blocks.SOUL_SOIL)) P(x, y, z, b(q < 0.7 ? Blocks.CRIMSON_ROOTS : Blocks.WARPED_ROOTS));
            }
            case "desert" -> {
                if (s.is(Blocks.SAND) && f && q < 0.35 && lonely(x, y, z)) {
                    for (int k = 0, h = 1 + r.nextInt(3); k < h; k++) P(x, y + k, z, b(Blocks.CACTUS));
                } else if (s.is(Blocks.SAND) || earth) P(x, y, z, b(Blocks.DEAD_BUSH));
            }
            case "rift" -> {
                if (s.is(Blocks.AMETHYST_BLOCK) || s.is(Blocks.CALCITE))
                    P(x, y, z, b(q < 0.4 ? Blocks.AMETHYST_CLUSTER : q < 0.7 ? Blocks.LARGE_AMETHYST_BUD : Blocks.SMALL_AMETHYST_BUD));
                else if (s.is(Blocks.END_STONE) && f && q < 0.4) chorus(x, y, z, 1 + r.nextInt(3));
            }
            case "ruins" -> {
                if (!earth) return;
                if (f) P(x, y, z, b(flower % 3 == 0 ? Blocks.LILY_OF_THE_VALLEY : flower % 3 == 1 ? Blocks.ALLIUM : Blocks.BLUE_ORCHID));
                else if (q < 0.12) tall(x, y, z, Blocks.LARGE_FERN);
                else P(x, y, z, b(q < 0.55 ? Blocks.FERN : q < 0.9 ? Blocks.GRASS : Blocks.MOSS_CARPET));
            }
            default -> {
                if (!earth) return;
                Block[] fl = {Blocks.POPPY, Blocks.DANDELION, Blocks.CORNFLOWER, Blocks.OXEYE_DAISY, Blocks.AZURE_BLUET, Blocks.ALLIUM, Blocks.OXEYE_DAISY, Blocks.DANDELION};
                if (f) P(x, y, z, b(fl[Math.floorMod(flower, 8)]));
                else if (q < 0.1) tall(x, y, z, Blocks.TALL_GRASS);
                else P(x, y, z, b(s.is(Blocks.PODZOL) || q > 0.88 ? Blocks.FERN : Blocks.GRASS));
            }
        }
    }

    private boolean lonely(int x, int y, int z) {
        for (int k = 0; k < 3; k++) for (Direction d : Direction.Plane.HORIZONTAL) if (!g.emptyAny(x + d.getStepX(), y + k, z + d.getStepZ())) return false;
        return true;
    }

    private void tall(int x, int y, int z, Block bl) {
        if (!g.emptyAny(x, y + 1, z)) return;
        P(x, y, z, b(bl).setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER));
        P(x, y + 1, z, b(bl).setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));
    }

    private void chorus(int x, int y, int z, int h) {
        for (int k = 0; k < h; k++) { P(x, y + k, z, b(Blocks.CHORUS_PLANT)); g.connectables.add(new int[]{x, y + k, z}); }
        P(x, y + h, z, b(Blocks.CHORUS_FLOWER));
    }

    // ─── Arbres, buissons, rochers ───

    private static BlockState leaf(Block bl) { return b(bl).setValue(LeavesBlock.PERSISTENT, true); }

    /** Boule de feuillage aplatie, au contour irrégulier. */
    private void crown(double cx, double cy, double cz, double rad, double flat, BlockState leaf) {
        int R = (int) Math.ceil(rad);
        for (int a = -R; a <= R; a++)
            for (int c = -R; c <= R; c++)
                for (int k = -R; k <= R; k++) {
                    double d = Math.sqrt(a * a + c * c + (k * flat) * (k * flat));
                    if (d > rad || (d > rad - 0.8 && r.nextInt(4) == 0)) continue;
                    P((int) Math.round(cx) + a, (int) Math.round(cy) + k, (int) Math.round(cz) + c, leaf);
                }
    }

    private void tree(int x, int z, boolean big) {
        int y = ground.y(x, z);
        if (y == Integer.MIN_VALUE || !g.emptyAny(x, y, z)) return;
        switch (th) {
            case "frost" -> spruce(x, y, z, big ? 12 + r.nextInt(5) : 5 + r.nextInt(3));
            case "nether" -> fungus(x, y, z, big ? 8 + r.nextInt(5) : 4 + r.nextInt(2), big);
            case "desert" -> { if (big || r.nextBoolean()) palm(x, y, z, big ? 8 + r.nextInt(3) : 5 + r.nextInt(2)); else bush(x, z); }
            case "rift" -> { if (big) crystals(x, y, z); else chorus(x, y, z, 2 + r.nextInt(4)); }
            case "ruins" -> { if (big) broad(x, y, z, Blocks.OAK_LOG, leaf(Blocks.OAK_LEAVES), true); else round(x, y, z, Blocks.OAK_LOG, leaf(Blocks.AZALEA_LEAVES), 3 + r.nextInt(2)); }
            default -> {
                if (big) broad(x, y, z, Blocks.OAK_LOG, leaf(Blocks.OAK_LEAVES), false);
                else if (r.nextInt(3) == 0) round(x, y, z, Blocks.BIRCH_LOG, leaf(Blocks.BIRCH_LEAVES), 5 + r.nextInt(2));
                else round(x, y, z, Blocks.OAK_LOG, leaf(Blocks.OAK_LEAVES), 3 + r.nextInt(3));
            }
        }
    }

    /** Petit arbre à couronne ronde. */
    private void round(int x, int y, int z, Block log, BlockState leaf, int h) {
        for (int k = 0; k < h; k++) P(x, y + k, z, b(log));
        crown(x, y + h, z, 2.3 + r.nextDouble() * 0.5, 1.25, leaf);
    }

    /** Grand feuillu : racines apparentes, tronc de 8 à 11, trois ou quatre branches portant chacune leur feuillage. */
    void broad(int x, int y, int z, Block log, BlockState leaf, boolean vines) {
        int h = 8 + r.nextInt(4);
        for (int k = 0; k < h; k++) P(x, y + k, z, b(log));
        for (Direction d : Direction.Plane.HORIZONTAL) {
            int rx = x + d.getStepX(), rz = z + d.getStepZ(), ry = ground.y(rx, rz);
            if (r.nextInt(3) != 0 && ry != Integer.MIN_VALUE && ry <= y + 1 && y - ry <= 1) P(rx, ry, rz, b(log).setValue(RotatedPillarBlock.AXIS, r.nextBoolean() ? Direction.Axis.Y : d.getAxis()));
        }
        int nb = 3 + r.nextInt(2);
        double a0 = r.nextDouble() * Math.PI * 2;
        for (int i = 0; i < nb; i++) {
            double an = a0 + i * Math.PI * 2 / nb + (r.nextDouble() - 0.5) * 0.6, len = 2.5 + r.nextDouble() * 1.5;
            int by = y + h - 4 + r.nextInt(3);
            double ex = x, ez = z, ey = by;
            for (double s = 1; s <= len; s += 0.5) {
                ex = x + Math.cos(an) * s;
                ez = z + Math.sin(an) * s;
                ey = by + s * 0.55;
                P((int) Math.round(ex), (int) Math.round(ey), (int) Math.round(ez),
                        b(log).setValue(RotatedPillarBlock.AXIS, Math.abs(Math.cos(an)) > Math.abs(Math.sin(an)) ? Direction.Axis.X : Direction.Axis.Z));
            }
            crown(ex, ey + 0.6, ez, 2.2 + r.nextDouble() * 0.6, 1.3, leaf);
        }
        crown(x, y + h, z, 2.9, 1.25, leaf);
        if (vines) for (int k = 0; k < 14; k++) {   // lianes sous le feuillage
            int vx = x - 5 + r.nextInt(11), vz = z - 5 + r.nextInt(11);
            hangVine(vx, y + h - 3 + r.nextInt(4), vz, 2 + r.nextInt(3));
        }
    }

    /** Très vieil arbre : tronc de 2 × 2, grosses racines, six branches basses, large couronne. */
    void elder(int x, int y, int z, Block log, BlockState leaf, boolean vines) {
        int h = 9 + r.nextInt(3);
        for (int a = 0; a <= 1; a++) for (int c = 0; c <= 1; c++) for (int k = -2; k < h; k++) P(x + a, y + k, z + c, b(log));
        for (int i = 0; i < 7; i++) {   // racines
            double an = i * 0.9 + r.nextDouble() * 0.4;
            for (int k = 1; k <= 3; k++) {
                int rx = (int) Math.round(x + 0.5 + Math.cos(an) * (k + 0.8)), rz = (int) Math.round(z + 0.5 + Math.sin(an) * (k + 0.8)), ry = ground.y(rx, rz);
                if (ry == Integer.MIN_VALUE || Math.abs(ry - y) > 2) break;
                P(rx, ry, rz, b(log));
                if (k == 1) P(rx, ry + 1, rz, b(log));
            }
        }
        double a0 = r.nextDouble() * 6.28;
        for (int i = 0; i < 6; i++) {
            double an = a0 + i * 1.047 + (r.nextDouble() - 0.5) * 0.4, len = 3.5 + r.nextDouble() * 2;
            int by = y + h - 5 + i % 3;
            double ex = x + 0.5, ey = by, ez = z + 0.5;
            for (double s = 1; s <= len; s += 0.5) {
                ex = x + 0.5 + Math.cos(an) * s;
                ez = z + 0.5 + Math.sin(an) * s;
                ey = by + s * 0.4;
                BlockState l = b(log);
                P((int) Math.round(ex), (int) Math.round(ey), (int) Math.round(ez), l.hasProperty(RotatedPillarBlock.AXIS)
                        ? l.setValue(RotatedPillarBlock.AXIS, Math.abs(Math.cos(an)) > Math.abs(Math.sin(an)) ? Direction.Axis.X : Direction.Axis.Z) : l);
            }
            crown(ex, ey + 0.8, ez, 2.7 + r.nextDouble() * 0.7, 1.45, leaf);
        }
        crown(x + 0.5, y + h, z + 0.5, 3.8, 1.35, leaf);
        if (vines) for (int k = 0; k < 40; k++) hangVine(x - 7 + r.nextInt(15), y + h - 5 + r.nextInt(5), z - 7 + r.nextInt(15), 2 + r.nextInt(4));
    }

    /** Liane contre un bloc plein voisin, qui pend de {@code len} blocs. */
    private void hangVine(int x, int y, int z, int len) {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockState n = g.getAny(x + d.getStepX(), y, z + d.getStepZ());
            if (n == null || !(n.getBlock() instanceof LeavesBlock || n.isSolid())) continue;
            BlockState v = b(Blocks.VINE).setValue(VineBlock.getPropertyForFace(d), true);
            for (int k = 0; k < len && g.emptyAny(x, y - k, z); k++) P(x, y - k, z, v);
            return;
        }
    }

    private void spruce(int x, int y, int z, int h) {
        BlockState leaf = leaf(Blocks.SPRUCE_LEAVES);
        for (int k = 0; k < h; k++) P(x, y + k, z, b(Blocks.SPRUCE_LOG));
        int base = h > 9 ? 3 : 1;
        double big = h > 9 ? 3.9 : 2.3;
        for (int k = base; k <= h + 1; k++) {
            double t = (k - base) / (double) (h + 1 - base), rad = k > h ? 0.3 : big * (1 - t) + 0.5 + ((k - base) % 3 == 0 ? 0.7 : (k - base) % 3 == 1 ? 0 : -0.7);
            int R = (int) Math.ceil(rad);
            for (int a = -R; a <= R; a++) for (int c = -R; c <= R; c++) {
                double d = Math.hypot(a, c);
                if (d <= rad && !(d > rad - 0.6 && d > 1.2 && r.nextInt(5) == 0)) P(x + a, y + k, z + c, leaf);
            }
        }
        P(x, y + h + 2, z, leaf);
        int R = (int) big + 1;   // neige sur les branches visibles du ciel
        for (int a = -R; a <= R; a++) for (int c = -R; c <= R; c++)
            for (int k = h + 3; k >= base; k--) {
                if (g.emptyAny(x + a, y + k, z + c)) continue;
                BlockState s = g.getAny(x + a, y + k, z + c);
                if (s.getBlock() instanceof LeavesBlock && r.nextInt(3) != 0) P(x + a, y + k + 1, z + c, b(Blocks.SNOW));
                break;
            }
    }

    private void fungus(int x, int y, int z, int h, boolean big) {
        for (int k = 0; k < h; k++) P(x, y + k, z, b(Blocks.CRIMSON_STEM));
        double rad = big ? 3.8 : 2.2;
        int R = (int) Math.ceil(rad);
        for (int a = -R; a <= R; a++) for (int c = -R; c <= R; c++) {
            double d = Math.hypot(a, c);
            if (d > rad) continue;
            int top = y + h - (d > rad - 1 ? 1 : 0);
            P(x + a, top, z + c, r.nextInt(14) == 0 ? b(Blocks.SHROOMLIGHT) : b(Blocks.NETHER_WART_BLOCK));
            if (d < rad - 1.6) P(x + a, top + 1, z + c, b(Blocks.NETHER_WART_BLOCK));
            if (d > rad - 1) {   // jupe et lianes pleureuses
                if (r.nextInt(2) == 0) P(x + a, top - 1, z + c, b(Blocks.NETHER_WART_BLOCK));
                else if (big && r.nextInt(3) == 0) weeping(x + a, top - 1, z + c, 1 + r.nextInt(4));
            }
        }
    }

    private void weeping(int x, int y, int z, int len) {
        int n = 0;
        while (n < len && g.emptyAny(x, y - n, z)) n++;
        for (int k = 0; k < n; k++) P(x, y - k, z, b(k == n - 1 ? Blocks.WEEPING_VINES : Blocks.WEEPING_VINES_PLANT));
    }

    private void palm(int x, int y, int z, int h) {
        double an = r.nextDouble() * Math.PI * 2, px = x, pz = z;
        for (int k = 0; k < h; k++) {
            P((int) Math.round(px), y + k, (int) Math.round(pz), b(Blocks.JUNGLE_LOG));
            double bend = 0.38 * k / h;
            int ox = (int) Math.round(px), oz = (int) Math.round(pz);
            px += Math.cos(an) * bend;
            pz += Math.sin(an) * bend;
            if ((int) Math.round(px) != ox && (int) Math.round(pz) != oz) pz = oz;   // jamais de saut en diagonale
        }
        int tx = (int) Math.round(px), tz = (int) Math.round(pz), ty = y + h;
        BlockState leaf = leaf(Blocks.JUNGLE_LEAVES);
        P(tx, ty, tz, leaf);
        int L = h > 6 ? 4 : 3;
        for (int i = 0; i < 8; i++) {   // 8 palmes qui retombent
            double fa = i * Math.PI / 4;
            int len = i % 2 == 0 ? L : L - 1;
            for (int k = 1; k <= len; k++)
                P(tx + (int) Math.round(Math.cos(fa) * k), ty + (k == 1 ? 1 : k == 2 ? 1 : k == 3 ? 0 : -1), tz + (int) Math.round(Math.sin(fa) * k), leaf);
        }
        P(tx, ty + 1, tz, leaf);
    }

    /** Gerbe de cristaux penchés (Faille). */
    private void crystals(int x, int y, int z) {
        Block[] mats = {Blocks.AMETHYST_BLOCK, Blocks.PURPLE_STAINED_GLASS, Blocks.CRYING_OBSIDIAN};
        int n = 3 + r.nextInt(3);
        double a0 = r.nextDouble() * 6.28;
        for (int i = 0; i < n; i++) {
            double an = a0 + i * 6.28 / n, tilt = i == 0 ? 0.08 : 0.3 + r.nextDouble() * 0.25;
            int len = i == 0 ? 9 + r.nextInt(4) : 4 + r.nextInt(4);
            Block m = i == 0 ? Blocks.AMETHYST_BLOCK : mats[r.nextInt(3)];
            int lx = x, ly = y, lz = z;
            for (int k = -1; k < len; k++) {
                double cx = x + Math.cos(an) * (0.6 + tilt * k), cz = z + Math.sin(an) * (0.6 + tilt * k);
                double w = i == 0 ? 1.5 * (1 - k / (double) len) + 0.2 : 0.95 * (1 - k / (double) len) + 0.2;
                for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++)
                    if (Math.hypot(Math.round(cx) + dx - cx, Math.round(cz) + dz - cz) <= w || dx == 0 && dz == 0) P((int) Math.round(cx) + dx, y + k, (int) Math.round(cz) + dz, b(m));
                lx = (int) Math.round(cx); ly = y + k; lz = (int) Math.round(cz);
            }
            P(lx, ly + 1, lz, b(Blocks.AMETHYST_CLUSTER).setValue(AmethystClusterBlock.FACING, Direction.UP));
        }
    }

    private void bush(int x, int z) {
        int y = ground.y(x, z);
        if (y == Integer.MIN_VALUE) return;
        BlockState leaf = switch (th) {
            case "frost" -> leaf(Blocks.SPRUCE_LEAVES);
            case "nether" -> b(Blocks.NETHER_WART_BLOCK);
            case "desert" -> leaf(Blocks.ACACIA_LEAVES);
            case "rift" -> b(Blocks.AMETHYST_BLOCK);
            case "ruins" -> leaf(r.nextBoolean() ? Blocks.FLOWERING_AZALEA_LEAVES : Blocks.AZALEA_LEAVES);
            default -> leaf(r.nextInt(4) == 0 ? Blocks.FLOWERING_AZALEA_LEAVES : Blocks.OAK_LEAVES);
        };
        double rad = "rift".equals(th) ? 0.9 : 1.1 + r.nextDouble() * 0.7;
        for (int a = -2; a <= 2; a++) for (int c = -2; c <= 2; c++) {
            int gy = ground.y(x + a, z + c);
            if (gy == Integer.MIN_VALUE || Math.abs(gy - y) > 1) continue;
            for (int k = 0; k <= 1; k++) if (Math.sqrt(a * a + c * c + k * k * 1.6) <= rad) P(x + a, gy + k, z + c, leaf);
        }
        if ("rift".equals(th)) P(x, y + 1, z, b(Blocks.AMETHYST_CLUSTER));
        if ("frost".equals(th) && g.emptyAny(x, y + 2, z) && !g.emptyAny(x, y + 1, z)) P(x, y + 2, z, b(Blocks.SNOW));
    }

    /** Rocher enfoncé d'un bloc, deux pierres proches mêlées par taches. */
    private void boulder(int x, int z, double rad) {
        int y = ground.y(x, z);
        if (y == Integer.MIN_VALUE) return;
        BlockState[] m = switch (th) {
            case "frost" -> new BlockState[]{b(Blocks.STONE), b(Blocks.PACKED_ICE)};
            case "nether" -> new BlockState[]{b(Blocks.BLACKSTONE), b(Blocks.BASALT)};
            case "desert" -> new BlockState[]{b(Blocks.SANDSTONE), b(Blocks.SMOOTH_SANDSTONE)};
            case "rift" -> new BlockState[]{b(Blocks.END_STONE), b(Blocks.OBSIDIAN)};
            default -> new BlockState[]{b(Blocks.STONE), b(Blocks.MOSSY_COBBLESTONE)};
        };
        double sx = 0.8 + r.nextDouble() * 0.5, sz = 0.8 + r.nextDouble() * 0.5;
        for (int a = -4; a <= 4; a++) for (int c = -4; c <= 4; c++) {
            int hi = -9;
            for (int k = -1; k <= 3; k++) {
                if (Math.sqrt(a * a * sx + c * c * sz + (k + 0.4) * (k + 0.4) * 1.5) > rad) continue;
                P(x + a, y + k, z + c, m[IslandShaper.noise((x + a) * 0.5, (z + c) * 0.5 + k, seed + 331) > 0.58 ? 1 : 0]);
                hi = k;
            }
            if (hi >= 0 && r.nextInt(3) == 0) {
                if ("frost".equals(th) && m[0].is(Blocks.STONE)) P(x + a, y + hi + 1, z + c, b(Blocks.SNOW));
                else if ("stone".equals(th) || "ruins".equals(th)) P(x + a, y + hi + 1, z + c, b(Blocks.MOSS_CARPET));
            }
        }
    }

    /** Tronc couché et sa souche (ossements au désert, gerbe de cristaux à la Faille). */
    private void fallen(int x, int z) {
        if ("rift".equals(th)) { crystals(x, ground.y(x, z), z); return; }
        BlockState log = b(switch (th) {
            case "frost" -> Blocks.SPRUCE_LOG;
            case "nether" -> Blocks.CRIMSON_STEM;
            case "desert" -> Blocks.BONE_BLOCK;
            default -> Blocks.OAK_LOG;
        });
        Direction d = Direction.from2DDataValue(r.nextInt(4));
        int len = 4 + r.nextInt(3), y = ground.y(x, z);
        P(x, y, z, log);
        for (int k = 2; k <= len + 1; k++) {
            int lx = x + d.getStepX() * k, lz = z + d.getStepZ() * k;
            if (ground.y(lx, lz) != y) break;
            P(lx, y, lz, log.setValue(RotatedPillarBlock.AXIS, d.getAxis()));
            if ("desert".equals(th)) {   // côtes
                if (k % 2 == 0) for (int s : new int[]{-1, 1}) {
                    int rx = lx + d.getStepZ() * s, rz = lz + d.getStepX() * s;
                    if (ground.y(rx, rz) == y) { P(rx, y, rz, log); P(rx, y + 1, rz, log); }
                }
            } else if (!"nether".equals(th) && r.nextInt(2) == 0) P(lx, y + 1, lz, b("frost".equals(th) ? Blocks.SNOW : Blocks.MOSS_CARPET));
        }
    }

    // ─── Bords, cascade, îlots ───

    /** Lianes sur la paroi du bord, par touffes ({@code x, z} = case du vide contre le bord, {@code y} = haut du bord). */
    void rimVine(int x, int y, int z) {
        if (!g.emptyAny(x, y, z) || IslandShaper.noise(x * 0.17, z * 0.17, seed + 341) < 0.6 || r.nextInt(3) == 0) return;
        int len = 2 + r.nextInt(6);
        if ("stone".equals(th) || "ruins".equals(th)) hangVine(x, y, z, len);
    }

    /** Cases de liquide qui coulent exprès (cascade) : ignorées par le contrôle des fuites. */
    private BlockState[] soils;

    /**
     * Cascade : petit bassin au bord de l'île, filet d'eau qui tombe dans le bassin d'un îlot plus bas (tout reste dans l'emprise de
     * la forteresse : rien ne coule dans le vide). Lave au Nether, glace au Givre, rien à la Faille. {@code dir} = −1 ouest, +1 est.
     */
    boolean cascadeIslet(int xFrom, int z0, int z1, int dir, BlockState[] soil) {
        if ("rift".equals(th)) return false;
        soils = soil;
        boolean ice = "frost".equals(th);
        BlockState src = b(ice ? Blocks.BLUE_ICE : "nether".equals(th) ? Blocks.LAVA : Blocks.WATER);
        int off = r.nextInt(1 << 16), span = Math.max(1, z1 - z0 + 1);
        for (int t = 0; t < span; t++) {   // chaque z une fois, dans un ordre mêlé
            int z = z0 + Math.floorMod(off + t * 37, span), x = xFrom;
            for (int k = 0; k < 120 && ground.y(x, z) == Integer.MIN_VALUE; k++) x -= dir;   // première case de sol depuis le large
            int L = ground.y(x, z) - 1;   // niveau de l'eau, le même partout (lit creusé si le sol monte)
            boolean ok = L > 0;
            for (int k = 0; k < 4 && ok; k++)
                for (int s = -2; s <= 2 && ok; s++) {
                    int y = ground.y(x - dir * (k + (s == 0 ? 0 : 1)), z + s);
                    if (y < 0 || y - 1 < L - 2 || y - 1 > L + 4) ok = false;
                }
            int fall = 9 + r.nextInt(5), fx = x + dir, base = L - fall;
            for (int y = L; y >= base - 2 && ok; y--) for (int a = 0; a <= 3; a++) for (int s = -2; s <= 2; s++) if (!g.emptyAny(fx + dir * a, y, z + s)) ok = false;
            if (!ok) continue;
            islet(fx + dir * 2, base + 1, z, 6 + r.nextInt(2), 9);
            // Lit du ruisseau : la case de sol devient liquide, ses côtés et son fond sont pleins, rien au-dessus
            for (int k = 0; k < 4; k++) {
                int cx = x - dir * k, w = k >= 2 ? 1 : 0;
                for (int s = -w; s <= w; s++) {
                    for (int u = 1; u <= 5; u++) if (!g.emptyAny(cx, L + u, z + s)) g.setAny(cx, L + u, z + s, null);
                    bed(cx, L, z + s, src);
                    for (Direction d : Direction.Plane.HORIZONTAL) {   // seule issue : la chute
                        int nx = cx + d.getStepX(), nz = z + s + d.getStepZ();
                        if (g.emptyAny(nx, L, nz) && !(nx == fx && nz == z)) g.setAny(nx, L, nz, soils[2]);
                    }
                }
            }
            // Bassin de l'îlot, puis la chute
            for (int a = -2; a <= 3; a++) for (int s = -2; s <= 2; s++) if (Math.hypot(a - 0.5, s) < 2.4) bed(fx + dir * a, base, z + s, src);
            for (int y = L; y > base; y--) {
                if (ice) {
                    g.setAny(fx, y, z, src);
                    if (y > base + 3) { P(fx, y, z + 1, b(Blocks.ICE)); if (y > base + 6) P(fx, y, z - 1, b(Blocks.PACKED_ICE)); }
                    continue;
                }
                g.setAny(fx, y, z, y == L ? src.setValue(LiquidBlock.LEVEL, "nether".equals(th) ? 2 : 1) : src.setValue(LiquidBlock.LEVEL, 8));
                g.falls.add(new int[]{fx, y, z});
            }
            return true;
        }
        return false;
    }

    /** Une case de bassin : liquide, fond et côtés pleins. */
    private void bed(int x, int y, int z, BlockState src) {
        g.setAny(x, y, z, src);
        if (g.emptyAny(x, y - 1, z) || g.getAny(x, y - 1, z).is(Blocks.SAND)) g.setAny(x, y - 1, z, soils[2]);
        for (Direction d : Direction.Plane.HORIZONTAL)
            if (g.emptyAny(x + d.getStepX(), y, z + d.getStepZ()) && (y < FortressGen.G - 6 || ground.y(x + d.getStepX(), z + d.getStepZ()) != Integer.MIN_VALUE))
                g.setAny(x + d.getStepX(), y, z + d.getStepZ(), soils[2]);
    }

    /** Petit îlot (dessus en {@code topY − 1}) avec un arbre et quelques plantes. */
    private void islet(int cx, int topY, int cz, int R, int depth) {
        IslandShaper.Out out = new IslandShaper.Out() {
            public void set(int x, int y, int z, BlockState s) { g.setAny(x, y, z, s); }

            public boolean empty(int x, int y, int z) { return g.emptyAny(x, y, z); }
        };
        long s = seed ^ (cx * 31L + cz);
        Map<Long, Integer> cols = new HashMap<>();
        for (int x = cx - R - 2; x <= cx + R + 2; x++)
            for (int z = cz - R - 2; z <= cz + R + 2; z++) {
                double e = Math.hypot(x - cx, z - cz) / R / IslandShaper.rim(Math.atan2(z - cz, x - cx), s);
                if (e > 1) continue;
                int dr = e < 0.7 ? 0 : (int) Math.round((e - 0.7) * 8 * TerrainPass.fbm(x, z, 0.2, s + 5));   // bord qui s'affaisse
                IslandShaper.column(out, x, z, topY - dr, 1 - e, depth, s, r, soil(th, x, z, seed, soils[0]), soils[1], soils[2], soils[3]);
                if (e < 0.92) cols.put(FortressGen.xz(x, z), topY - dr);
            }
        IslandDecor d = new IslandDecor(g, r, (x, z) -> cols.getOrDefault(FortressGen.xz(x, z), Integer.MIN_VALUE), seed);
        for (int k = 0, t = 0; k < 2 && t < 30; t++) {
            int[] p = d.around(cx, cz, R * 0.55, R * 0.8);
            if (!d.fits(p[0], p[1], 1)) continue;
            if (k == 0) d.tree(p[0], p[1], false); else d.bush(p[0], p[1]);
            k++;
        }
        for (int x = cx - R; x <= cx + R; x++) for (int z = cz - R; z <= cz + R; z++) if (r.nextInt(5) == 0) d.plant(x, z, R, 0.25);
    }

    /** Îlots satellites au large du flanc {@code dir} (jamais contre l'île, ni devant, ni derrière elle). */
    void islets(int xFrom, int z0, int z1, int dir, int n, BlockState[] soil) {
        soils = soil;
        for (int t = 0, k = 0; t < 40 && k < n; t++) {
            int R = 4 + r.nextInt(4), z = z0 + r.nextInt(Math.max(1, z1 - z0 + 1)), x = xFrom;
            for (int i = 0; i < 120 && ground.y(x, z) == Integer.MIN_VALUE; i++) x -= dir;
            int cx = x + dir * (R + 7 + r.nextInt(6)), top = FortressGen.G - 8 + r.nextInt(15);
            boolean ok = true;
            for (int a = -R - 4; a <= R + 4 && ok; a += 2) for (int c = -R - 4; c <= R + 4 && ok; c += 2) for (int y = top - 8; y <= top + 6 && ok; y += 2)
                if (!g.emptyAny(cx + a, y, z + c)) ok = false;
            if (!ok) continue;
            islet(cx, top, z, R, R + 3);
            k++;
        }
    }
}
