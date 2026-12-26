package com.wavesurvivor.horde.conquest.gen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DripstoneThickness;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * 2.4 — DÉCOR DES REPAIRES : chaque thème a son antre (ogre, glace, braise, tombeau pillé, toiles, sculk). Sol de tanière, taches
 * dans les parois, nid au fond, carcasse géante ou aiguilles sur les côtés, trophées, plafond qui pend, lumières, et une entrée
 * marquée dehors (poteaux à crâne, lanternes, ossements).
 * Repère local : a = vers l'entrée, b = de côté ; pieds à G. Le centre (rayon 4,6), l'allée et la grille restent libres : le gardien
 * se bat là et son coffre apparaît au centre. Règles en jeu : {@code ConquestLair}.
 */
final class LairPass {

    private static final int G = FortressGen.G;

    /** Un antre : sols, tache des parois, nid (bord, fond), os ou aiguilles, poteau, lumière posée, têtes, carcasse ou aiguilles. */
    private record Den(Block[] floor, Block patch, Block nest, Block bed, Block bone, Block post, Block lamp, Block[] heads, boolean ribs) { }

    private final FortressGen g;
    private final Random r;
    private final int cx, cz, R;
    private final double ux, uz, exit;
    private final Set<Long> inside;
    private final Set<Long> used = new java.util.HashSet<>();
    private final String theme;
    private final Den den;

    /** @param inside cases creusées ({@code BlockPos.asLong}) */
    LairPass(FortressGen g, int cx, int cz, int R, double ux, double uz, double exit, Set<Long> inside, Random r) {
        this.g = g;
        this.r = r;
        this.cx = cx;
        this.cz = cz;
        this.R = R;
        this.ux = ux;
        this.uz = uz;
        this.exit = exit;
        this.inside = inside;
        this.theme = g.theme.id;
        this.den = den(theme);
        for (int[] c : g.lairGate) used.add(k3(c[0], c[1], c[2]));   // la grille se pose dans des cases vides
    }

    private static Den den(String theme) {
        return switch (theme) {
            case "frost" -> new Den(new Block[]{Blocks.SNOW_BLOCK, Blocks.CALCITE, Blocks.DIORITE}, Blocks.PACKED_ICE, Blocks.SNOW_BLOCK, Blocks.WHITE_WOOL,
                    Blocks.BONE_BLOCK, Blocks.SPRUCE_FENCE, Blocks.SOUL_LANTERN, new Block[]{Blocks.SKELETON_SKULL}, true);
            case "nether" -> new Den(new Block[]{Blocks.SOUL_SOIL, Blocks.NETHERRACK, Blocks.BLACKSTONE}, Blocks.MAGMA_BLOCK, Blocks.NETHER_WART_BLOCK, Blocks.SHROOMLIGHT,
                    Blocks.BASALT, Blocks.NETHER_BRICK_FENCE, Blocks.LANTERN, new Block[]{Blocks.WITHER_SKELETON_SKULL, Blocks.PIGLIN_HEAD, Blocks.SKELETON_SKULL}, false);
            case "desert" -> new Den(new Block[]{Blocks.SMOOTH_SANDSTONE, Blocks.PACKED_MUD, Blocks.CUT_SANDSTONE}, Blocks.CHISELED_SANDSTONE, Blocks.PACKED_MUD, Blocks.GOLD_BLOCK,
                    Blocks.BONE_BLOCK, Blocks.ACACIA_FENCE, Blocks.LANTERN, new Block[]{Blocks.SKELETON_SKULL, Blocks.ZOMBIE_HEAD}, true);
            case "ruins" -> new Den(new Block[]{Blocks.MOSS_BLOCK, Blocks.MOSSY_COBBLESTONE, Blocks.ROOTED_DIRT}, Blocks.MOSS_BLOCK, Blocks.MUDDY_MANGROVE_ROOTS, Blocks.WHITE_WOOL,
                    Blocks.STRIPPED_DARK_OAK_LOG, Blocks.DARK_OAK_FENCE, Blocks.LANTERN, new Block[]{Blocks.SKELETON_SKULL, Blocks.ZOMBIE_HEAD, Blocks.CREEPER_HEAD}, false);
            case "rift" -> new Den(new Block[]{Blocks.SCULK, Blocks.END_STONE, Blocks.OBSIDIAN}, Blocks.CRYING_OBSIDIAN, Blocks.SCULK, Blocks.AMETHYST_BLOCK,
                    Blocks.AMETHYST_BLOCK, Blocks.WARPED_FENCE, Blocks.SOUL_LANTERN, new Block[]{Blocks.WITHER_SKELETON_SKULL, Blocks.SKELETON_SKULL}, false);
            default -> new Den(new Block[]{Blocks.COARSE_DIRT, Blocks.PACKED_MUD, Blocks.ROOTED_DIRT}, Blocks.COBBLED_DEEPSLATE, Blocks.HAY_BLOCK, Blocks.BROWN_WOOL,
                    Blocks.BONE_BLOCK, Blocks.OAK_FENCE, Blocks.LANTERN, new Block[]{Blocks.SKELETON_SKULL, Blocks.ZOMBIE_HEAD, Blocks.CREEPER_HEAD}, true);
        };
    }

    private static long k3(int x, int y, int z) { return BlockPos.asLong(x, y, z); }

    private static BlockState b(Block k) { return k.defaultBlockState(); }

    private int X(double a, double b) { return (int) Math.floor(cx + 0.5 + ux * a - uz * b); }

    private int Z(double a, double b) { return (int) Math.floor(cz + 0.5 + uz * a + ux * b); }

    private double a(int x, int z) { return (x - cx) * ux + (z - cz) * uz; }

    private double side(int x, int z) { return (z - cz) * ux - (x - cx) * uz; }

    void run() {
        floor();
        walls();
        for (int[] d : new int[][]{{2, 1}, {2, -1}}) {   // deux feux à l'avant de la salle, hors de l'allée
            int x = X(R * 0.45, d[1] * R * 0.62), z = Z(R * 0.45, d[1] * R * 0.62);
            full(x, G, z, g.r("campfire"));
        }
        nest();
        if (den.ribs) ribs(); else spikes();
        trophies();
        ceiling();
        litter();
        entrance();
    }

    // ─── Outils ───

    /** Zone de combat, allée d'entrée : rien au sol. */
    private boolean kept(int x, int z) {
        double a = a(x, z), s = side(x, z);
        return Math.hypot(a, s) < 4.6 || a > 0 && Math.abs(s) < 2.2;
    }

    private boolean free(int x, int y, int z) {
        return inside.contains(k3(x, y, z)) && !used.contains(k3(x, y, z)) && g.emptyAny(x, y, z);
    }

    private boolean full(int x, int y, int z, BlockState s) {
        if (!free(x, y, z) || y < G + 4 && kept(x, z)) return false;
        g.put(x, y, z, s);
        used.add(k3(x, y, z));
        return true;
    }

    private boolean hang(int x, int y, int z, BlockState s) {
        if (!free(x, y, z) || y < G + 4 && Math.hypot(x - cx, z - cz) < 4.6) return false;
        g.attach.add(new FortressGen.Attach(x, y, z, s, false));
        used.add(k3(x, y, z));
        return true;
    }

    private boolean solid(int x, int y, int z) {
        BlockState s = g.getAny(x, y, z);
        return s != null && s.isSolid() && !inside.contains(k3(x, y, z));
    }

    /** Colonnes de la salle, dans un ordre tiré (stable pour une même graine). */
    private List<int[]> columns() {
        List<int[]> l = new ArrayList<>();
        for (int dx = -R; dx <= R; dx++) for (int dz = -R; dz <= R; dz++) if (inside.contains(k3(cx + dx, G, cz + dz)) && Math.hypot(dx, dz) <= R) l.add(new int[]{cx + dx, cz + dz});
        Collections.shuffle(l, r);
        return l;
    }

    /** Case d'air la plus haute de la colonne. */
    private int top(int x, int z) {
        int y = G;
        while (inside.contains(k3(x, y + 1, z))) y++;
        return y;
    }

    private BlockState skull(int x, int z, double tx, double tz) {
        int rot = (int) Math.round(Math.toDegrees(Math.atan2(-(tx - x), tz - z)) / 22.5 + 8) & 15;   // tourné vers (tx, tz)
        return b(den.heads[r.nextInt(den.heads.length)]).setValue(SkullBlock.ROTATION, rot);
    }

    // ─── Décor ───

    /** Sol de tanière par taches, jusque dans le boyau. */
    private void floor() {
        for (long k : inside) {
            if (BlockPos.getY(k) != G) continue;
            int x = BlockPos.getX(k), z = BlockPos.getZ(k);
            double v = IslandShaper.noise(x * 0.33, z * 0.33, 0x51A1) + (r.nextDouble() - 0.5) * 0.3;
            g.put(x, G - 1, z, b(den.floor[v < 0.47 ? 0 : v < 0.7 ? 1 : 2]));
        }
    }

    /** Taches du thème dans les parois de la salle et du boyau (pas au ras de la sortie : la pente garde son aspect). */
    private void walls() {
        for (long k : inside) {
            if (a(BlockPos.getX(k), BlockPos.getZ(k)) > exit - 5) continue;
            for (Direction d : Direction.values()) {
                int x = BlockPos.getX(k) + d.getStepX(), y = BlockPos.getY(k) + d.getStepY(), z = BlockPos.getZ(k) + d.getStepZ();
                if (y >= G && solid(x, y, z) && IslandShaper.noise(x * 0.31 + y * 0.19, z * 0.31 - y * 0.23, 0x51A2) >= 0.66) g.put(x, y, z, b(den.patch));
            }
        }
    }

    /** Nid au fond : bourrelet ouvert vers la salle, litière et trouvailles. */
    private void nest() {
        double na = -(R - 2.6);
        boolean head = false;
        for (int[] c : columns()) {
            double da = a(c[0], c[1]) - na, db = side(c[0], c[1]), d = Math.hypot(da, db);
            if (d > 3.1) continue;
            if (d > 1.9) { if (da < 1.4 || Math.abs(db) > 1.6) full(c[0], G, c[1], b(den.nest)); }
            else {
                g.put(c[0], G - 1, c[1], b(den.bed));
                if (d < 0.75 && !head) head = hang(c[0], G, c[1], "rift".equals(theme) ? b(Blocks.DRAGON_HEAD).setValue(SkullBlock.ROTATION, skull(c[0], c[1], cx, cz).getValue(SkullBlock.ROTATION)) : skull(c[0], c[1], cx, cz));
                else if (r.nextInt(3) == 0) find(c[0], c[1]);
            }
        }
        // Dossier : le bourrelet monte contre la paroi du fond
        for (int[] c : columns()) if (a(c[0], c[1]) < na - 1 && Math.abs(side(c[0], c[1])) < 3 && !g.emptyAny(c[0], G, c[1]) && r.nextInt(3) > 0) full(c[0], G + 1, c[1], b(den.nest));
    }

    private int pots;

    /** Petite trouvaille posée au sol. */
    private void find(int x, int z) {
        switch (theme) {
            case "desert" -> { if (pots++ < 3) hang(x, G, z, b(Blocks.DECORATED_POT)); }   // les jarres se cassent et donnent du butin
            case "ruins" -> hang(x, G, z, b(Blocks.COBWEB));
            case "rift" -> hang(x, G, z, b(Blocks.AMETHYST_CLUSTER));
            case "nether" -> hang(x, G, z, b(Blocks.GILDED_BLACKSTONE));
            default -> hang(x, G, z, b(Blocks.CANDLE).setValue(CandleBlock.CANDLES, 1 + r.nextInt(3)).setValue(CandleBlock.LIT, true));
        }
    }

    /** Carcasse géante : trois paires de côtes qui se courbent au-dessus de la salle. */
    private void ribs() {
        for (int i = 0; i < 3; i++) {
            double a = -R * 0.42 + i * R * 0.36;
            int broken = r.nextInt(4) == 0 ? 2 : 6;
            for (int s = -1; s <= 1; s += 2) {
                double w = Math.sqrt(R * R - a * a) - 1.2;
                for (int y = 0; y < broken; y++) {
                    double b = w - (y < 2 ? 0 : (y - 1) * 0.75);
                    if (!full(X(a, s * b), G + y, Z(a, s * b), b(den.bone)) && y > 0) break;
                }
            }
        }
    }

    /** Aiguilles du thème au pied des parois : basalte, troncs morts couverts de toiles ou cristaux. */
    private void spikes() {
        int n = 0;
        List<int[]> at = new ArrayList<>();
        for (int[] c : columns()) {
            if (n >= 6) break;
            double d = Math.hypot(c[0] - cx, c[1] - cz);
            boolean close = false;
            for (int[] o : at) if (Math.hypot(o[0] - c[0], o[1] - c[1]) < 4) close = true;
            if (close || d < R - 2.6 || !free(c[0], G, c[1]) || kept(c[0], c[1])) continue;
            int h = Math.min(top(c[0], c[1]) - G + 1, 2 + r.nextInt(4));
            if (!full(c[0], G, c[1], b(den.bone))) continue;
            at.add(c);
            n++;
            for (int y = 1; y < h; y++) full(c[0], G + y, c[1], b(den.bone));
            for (Direction o : Direction.Plane.HORIZONTAL) {
                int x = c[0] + o.getStepX(), z = c[1] + o.getStepZ();
                if (kept(x, z)) continue;
                if ("rift".equals(theme)) { if (r.nextInt(2) == 0) hang(x, G + r.nextInt(Math.max(1, h)), z, b(Blocks.AMETHYST_CLUSTER).setValue(AmethystClusterBlock.FACING, o)); }
                else if ("ruins".equals(theme)) { if (r.nextInt(2) == 0) hang(x, G + h - 1, z, b(Blocks.COBWEB)); }
                else if (r.nextInt(2) == 0) full(x, G, z, b(den.bone));
            }
        }
    }

    /** Trophées : têtes au bout de poteaux, tournées vers le centre. */
    private void trophies() {
        int n = 0;
        List<int[]> at = new ArrayList<>();
        for (int[] c : columns()) {
            if (n >= 5) break;
            double d = Math.hypot(c[0] - cx, c[1] - cz);
            boolean close = false;
            for (int[] o : at) if (Math.hypot(o[0] - c[0], o[1] - c[1]) < 4.5) close = true;
            if (close || d < R - 2.8 || top(c[0], c[1]) < G + 2 || !free(c[0], G + 1, c[1]) || !free(c[0], G + 2, c[1]) || !full(c[0], G, c[1], b(den.post))) continue;
            at.add(c);
            n++;
            full(c[0], G + 1, c[1], b(den.post));
            hang(c[0], G + 2, c[1], n == 2 || n == 4 ? b(den.lamp) : skull(c[0], c[1], cx, cz));
        }
    }

    /** Plafond : lumières au bout de chaînes et ce qui pend dans ce thème. */
    private void ceiling() {
        int n = 0;
        for (int[] c : columns()) {
            if (n >= 26) break;
            int t = top(c[0], c[1]);
            if (t < G + 4 || !solid(c[0], t + 1, c[1]) || !free(c[0], t, c[1])) continue;
            n++;
            if (n <= 4 && t >= G + 5 && free(c[0], t - 1, c[1])) {
                hang(c[0], t, c[1], b(Blocks.CHAIN));
                hang(c[0], t - 1, c[1], b(den.lamp).setValue(LanternBlock.HANGING, true));
                continue;
            }
            boolean two = t >= G + 5 && r.nextBoolean() && free(c[0], t - 1, c[1]);
            switch (theme) {
                case "frost" -> { full(c[0], t, c[1], b(r.nextInt(4) == 0 ? Blocks.BLUE_ICE : Blocks.PACKED_ICE)); if (two) full(c[0], t - 1, c[1], b(Blocks.PACKED_ICE)); }
                case "nether" -> {
                    if (two) hang(c[0], t, c[1], b(Blocks.WEEPING_VINES_PLANT));
                    hang(c[0], two ? t - 1 : t, c[1], b(Blocks.WEEPING_VINES).setValue(GrowingPlantHeadBlock.AGE, 25));
                }
                case "ruins" -> hang(c[0], t, c[1], b(n % 3 == 0 ? Blocks.HANGING_ROOTS : Blocks.COBWEB));
                case "rift" -> { full(c[0], t, c[1], b(Blocks.AMETHYST_BLOCK)); if (two) hang(c[0], t - 1, c[1], b(Blocks.AMETHYST_CLUSTER).setValue(AmethystClusterBlock.FACING, Direction.DOWN)); }
                default -> {
                    hang(c[0], t, c[1], drip(two ? DripstoneThickness.FRUSTUM : DripstoneThickness.TIP));
                    if (two) hang(c[0], t - 1, c[1], drip(DripstoneThickness.TIP));
                }
            }
        }
    }

    private static BlockState drip(DripstoneThickness t) {
        return b(Blocks.POINTED_DRIPSTONE).setValue(PointedDripstoneBlock.TIP_DIRECTION, Direction.DOWN).setValue(PointedDripstoneBlock.THICKNESS, t);
    }

    /** Restes de repas au pied des parois, toiles et lueurs dans le boyau. */
    private void litter() {
        int n = 0;
        for (int[] c : columns()) {
            if (n >= 7) break;
            if (Math.hypot(c[0] - cx, c[1] - cz) < R - 2.5 || kept(c[0], c[1]) || !free(c[0], G, c[1])) continue;
            n++;
            if (n <= 2) hang(c[0], G, c[1], skull(c[0], c[1], cx, cz));
            else if (n <= 4) find(c[0], c[1]);
            else full(c[0], G, c[1], b(den.bone));
        }
        for (double s = R + 3; s < exit - 1; s += 2.5) {
            for (int k : r.nextBoolean() ? new int[]{1, -1} : new int[]{-1, 1}) {
                int x = X(s, k * 0.8), z = Z(s, k * 0.8), y = G + 1 + r.nextInt(2);
                boolean done = false;
                for (Direction d : Direction.Plane.HORIZONTAL)
                    if (!done && solid(x + d.getStepX(), y, z + d.getStepZ())) done = hang(x, y, z, b(Blocks.GLOW_LICHEN).setValue(MultifaceBlock.getFaceProperty(d), true));
                if (done) break;
            }
        }
        for (double s = R + 5; s < exit - 2; s += 6) {   // lanternes au plafond du boyau
            int x = X(s, 0), z = Z(s, 0);
            if (solid(x, G + 3, z)) hang(x, G + 2, z, b(den.lamp).setValue(LanternBlock.HANGING, true));
        }
        for (int i = 0; i < 3; i++) {
            double s = R + 3 + r.nextDouble() * Math.max(1, exit - R - 6);
            int x = X(s, 0), z = Z(s, 0);
            if (solid(x, G + 3, z)) hang(x, G + 2, z, b(Blocks.COBWEB));
        }
    }

    /** Entrée marquée : deux poteaux (crâne, lanterne) de chaque côté de la faille, ossements et sol foulé. */
    private void entrance() {
        for (double s = exit - 1; s <= exit + 4; s += 0.5) for (double k = -2.5; k <= 2.5; k += 0.5) {
            int x = X(s, k), z = Z(s, k), y = ground(x, z);
            if (y == G - 1 && r.nextInt(3) == 0 && g.emptyAny(x, y + 1, z)) g.put(x, y, z, b(den.floor[r.nextInt(2)]));
        }
        for (int k = -1; k <= 1; k += 2)
            for (double q : new double[]{2.6, 3.4, 4.2}) {
                int x = X(exit + 0.5, k * q), z = Z(exit + 0.5, k * q), y = ground(x, z);
                if (y < G - 1 || y > G + 2 || !clear(x, y + 1, z, 3)) continue;
                g.put(x, y + 1, z, b(den.post));
                g.put(x, y + 2, z, b(den.post));
                g.attach.add(new FortressGen.Attach(x, y + 3, z, k > 0 ? b(den.lamp) : skull(x, z, X(exit + 8, 0), Z(exit + 8, 0)), false));
                break;
            }
        int n = 0;
        for (int i = 0; i < 24 && n < 4; i++) {
            double s = exit + 1 + r.nextDouble() * 4, k = (r.nextBoolean() ? 1 : -1) * (1.8 + r.nextDouble() * 2.5);
            int x = X(s, k), z = Z(s, k), y = ground(x, z);
            if (y < G - 1 || y > G + 1 || !clear(x, y + 1, z, 1)) continue;
            n++;
            if (n % 2 == 0) g.attach.add(new FortressGen.Attach(x, y + 1, z, skull(x, z, X(exit + 8, 0), Z(exit + 8, 0)), false));
            else g.put(x, y + 1, z, b(den.bone));
            marks.add(FortressGen.xz(x, z));
        }
    }

    private final Set<Long> marks = new java.util.HashSet<>();

    private boolean clear(int x, int y, int z, int h) {
        if (marks.contains(FortressGen.xz(x, z))) return false;
        for (int i = 0; i < h; i++) if (!g.emptyAny(x, y + i, z)) return false;
        for (FortressGen.Attach t : g.attach) if (t.x() == x && t.z() == z && t.y() >= y - 1 && t.y() < y + h) return false;
        return true;
    }

    /** Bloc plein du dessus dehors, près du niveau du sol (−1 = aucun). */
    private int ground(int x, int z) {
        for (int y = G + 3; y >= G - 2; y--) {
            BlockState s = g.getAny(x, y, z);
            if (s != null) return s.isSolid() && !(s.getBlock() instanceof LeavesBlock) ? y : -1;
        }
        return -1;
    }
}
