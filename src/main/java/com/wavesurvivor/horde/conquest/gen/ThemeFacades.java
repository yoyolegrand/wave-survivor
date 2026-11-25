package com.wavesurvivor.horde.conquest.gen;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;

import java.util.Random;
import java.util.Set;

/**
 * 2.2 — Façades, tours et porte des 5 thèmes intégrés (pierre, nether, givre, désert, ruines moussues).
 * Transposition de docs/conquete/facades_themes/reference/themes_fortress.py (source de vérité des positions).
 * Repère des façades : celui de la Faille ({@link FortressGen.Side}) : u le long du mur, n vers l'extérieur (−1 = renfoncement).
 * Les blocs hors rôles sont en dur ici : les rôles de {@link FortressTheme} ne changent pas. Les thèmes perso gardent l'exterior() d'origine.
 */
final class ThemeFacades {

    static final Set<String> THEMES = Set.of("stone", "nether", "frost", "desert", "ruins");

    private static final int FH = FortressGen.FH, G = FortressGen.G;

    private final FortressGen g;
    private final String id;
    private final long seed;

    ThemeFacades(FortressGen g, String id, long seed) {
        this.g = g;
        this.id = id;
        this.seed = seed;
    }

    // ─── Blocs ───

    private static BlockState b(Block b) { return b.defaultBlockState(); }

    private static BlockState slabB(Block b) { return b.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM); }

    private static BlockState slabT(Block b) { return b.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP); }

    private static final BlockState AIR = null, CHAIN = b(Blocks.CHAIN), BARS = b(Blocks.IRON_BARS),
            SNOWL = Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, 4), SNOWB = b(Blocks.SNOW_BLOCK);

    private static BlockState leaves(Block b) { return b.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true); }

    /** Palette pondérée {bloc, poids, bloc, poids…}. */
    private record Pal(BlockState[] b, int[] w, int total) {
        static Pal of(Object... kv) {
            BlockState[] bs = new BlockState[kv.length / 2];
            int[] ws = new int[kv.length / 2];
            int t = 0;
            for (int i = 0; i < bs.length; i++) { bs[i] = ((Block) kv[2 * i]).defaultBlockState(); ws[i] = (Integer) kv[2 * i + 1]; t += ws[i]; }
            return new Pal(bs, ws, t);
        }

        BlockState pick(double r) {
            double x = r * total;
            for (int i = 0; i < b.length; i++) { x -= w[i]; if (x <= 0) return b[i]; }
            return b[b.length - 1];
        }

        BlockState pick(Random rnd) { return pick(rnd.nextDouble()); }
    }

    private static final Pal P_STONE = Pal.of(Blocks.STONE_BRICKS, 86, Blocks.MOSSY_STONE_BRICKS, 8, Blocks.CRACKED_STONE_BRICKS, 6),
            P_NETHER = Pal.of(Blocks.NETHER_BRICKS, 88, Blocks.CRACKED_NETHER_BRICKS, 12),
            P_FROST = Pal.of(Blocks.POLISHED_DIORITE, 80, Blocks.CALCITE, 20),
            P_DESERT = Pal.of(Blocks.CUT_SANDSTONE, 90, Blocks.SANDSTONE, 10),
            P_RUINS = Pal.of(Blocks.MOSSY_STONE_BRICKS, 45, Blocks.STONE_BRICKS, 25, Blocks.CRACKED_STONE_BRICKS, 15, Blocks.MOSSY_COBBLESTONE, 15);

    /** Bloc des 3 rangées extérieures du massif (un seul tirage {@code r}, comme le massif d'origine), null = thème non concerné. */
    static BlockState outerWall(String id, double r) {
        Pal p = switch (id) {
            case "stone" -> P_STONE;
            case "nether" -> P_NETHER;
            case "frost" -> P_FROST;
            case "desert" -> P_DESERT;
            case "ruins" -> P_RUINS;
            default -> null;
        };
        return p == null ? null : p.pick(r);
    }

    // ─── Outils ───

    /** Face du mur vue depuis l'extérieur (pour le lierre et le lichen). */
    private static Direction toWall(int kind) {
        return switch (kind) { case 0 -> Direction.NORTH; case 1 -> Direction.WEST; case 2 -> Direction.SOUTH; default -> Direction.EAST; };
    }

    private static BlockState vine(Direction face) { return Blocks.VINE.defaultBlockState().setValue(VineBlock.getPropertyForFace(face), true); }

    private static BlockState lichen(Direction face) { return Blocks.GLOW_LICHEN.defaultBlockState().setValue(MultifaceBlock.getFaceProperty(face), true); }

    /** Lanterne suspendue sous une chaîne. */
    private void lantern(FortressGen.Side s, int u, int y, int n, Block lant) {
        s.put(u, y + 1, n, CHAIN);
        s.put(u, y, n, lant.defaultBlockState().setValue(LanternBlock.HANGING, true));
    }

    /** La terrasse existe au-dessus du mur (l'étage du dessus n'y est pas collé). */
    private boolean open(FortressGen.Side s, int u, int y) { return g.empty(s.px(u, 0), y, s.pz(u, 0)); }

    private void crenels(FortressGen.Side s, int y, int n, BlockState merlon, BlockState cap) {
        for (int u = 0; u < s.L; u++) {
            if (!open(s, u, y)) continue;
            s.put(u, y, n, merlon);
            if (u % 2 == 0) { s.put(u, y + 1, n, merlon); if (cap != null) s.put(u, y + 2, n, cap); }
        }
    }

    /** Renfoncement possible sur toute la fenêtre (n = −1 et n = −2 pleins). */
    private static boolean deep(FortressGen.Side s, int u, int y0, int y1, int h) {
        for (int y = y0; y <= y1; y++) for (int du = -h; du <= h; du++) if (!s.deep(u + du, y)) return false;
        return true;
    }

    /**
     * Fenêtre en arc, de 3 (ou 1) de large, de y0 (appui) à y1 (clé). Renfoncée d'un bloc si le mur est assez épais,
     * sinon au ras du mur (jamais de trou vers une salle). Rend la profondeur utilisée (−1 ou 0).
     */
    private int window(FortressGen.Side s, int u, int y0, int y1, BlockState frame, BlockState glass, BlockState mid, BlockState key,
                       BlockState back, int w, BlockState sill) {
        int h = w / 2;
        boolean dp = deep(s, u, y0, y1, h);
        int n = dp ? -1 : 0;
        if (dp)
            for (int y = y0; y <= y1; y++)
                for (int du = -h; du <= h; du++) { s.put(u + du, y, 0, AIR); s.put(u + du, y, -1, back); }
        for (int y = y0 + 1; y < y1 - (w > 1 ? 1 : 0); y++)
            for (int du = -h; du <= h; du++) {
                BlockState v = mid != null && du == 0 ? mid : glass;
                if (v == null && (u + du <= 2 || u + du >= s.L - 3)) v = back;   // baie ouverte près d'un angle : fond gardé (sinon elle rejoint la baie de l'autre face)
                if (v == null && !dp) continue;   // baie ouverte : seulement si un mur plein reste derrière
                wput(s, dp, u + du, y, n, v);
            }
        if (w > 1) {
            wput(s, dp, u - 1, y1 - 1, n, frame);
            wput(s, dp, u + 1, y1 - 1, n, frame);
            BlockState c = mid != null ? mid : glass;
            if (c != null || dp) wput(s, dp, u, y1 - 1, n, c);
        }
        for (int du = -h; du <= h; du++) wput(s, dp, u + du, y1, 0, frame);
        if (key != null) wput(s, dp, u, y1, 0, key);
        if (sill != null) for (int du = -h; du <= h; du++) wput(s, dp, u + du, y0, 0, sill);
        return n;
    }

    /** Renfoncement : on pose dans ce qu'on vient de creuser. Au ras du mur : seulement dans le mur plein (jamais dans une ouverture). */
    private static void wput(FortressGen.Side s, boolean dp, int u, int y, int n, BlockState v) {
        if (dp) s.force(u, y, n, v);
        else s.put(u, y, n, v);
    }

    @FunctionalInterface
    private interface Cell { void at(int x, int z, double a); }

    /** Anneau d'une tour ronde (R − w &lt; d ≤ R), angle en degrés 0..360. */
    private static void cyl(int cx, int cz, double R, double w, Cell c) {
        int rr = (int) R + 2;
        for (int x = cx - rr; x <= cx + rr; x++)
            for (int z = cz - rr; z <= cz + rr; z++) {
                double d = Math.hypot(x - cx, z - cz);
                if (R - w < d && d <= R) c.at(x, z, (Math.toDegrees(Math.atan2(z - cz, x - cx)) % 360 + 360) % 360);
            }
    }

    private void disc(int cx, int cz, int y, double r, BlockState s) {
        int rr = (int) r + 1;
        for (int x = cx - rr; x <= cx + rr; x++)
            for (int z = cz - rr; z <= cz + rr; z++) if (Math.hypot(x - cx, z - cz) <= r) g.set(x, y, z, s);
    }

    private void cone(int cx, int cz, int y0, double R, int h, BlockState s, BlockState tip) {
        for (int k = 0; k < h; k++) {
            double r = R * (1 - k / (double) h);
            int yy = y0 + k;
            cyl(cx, cz, r + 0.3, 1.25, (x, z, a) -> g.set(x, yy, z, s));
        }
        if (tip != null) g.set(cx, y0 + h, cz, tip);
    }

    private void dome(int cx, int cz, int y0, double R, BlockState s, BlockState tip) {
        int h = (int) (R * 1.5) + 1;
        for (int k = 0; k < h; k++) {
            double t = k / (double) h, r = R * Math.sqrt(Math.max(0, 1 - t * t)) * (1 + 0.15 * Math.sin(t * Math.PI));   // bulbe un peu renflé
            disc(cx, cz, y0 + k, r + 0.2, s);
        }
        if (tip != null) { g.set(cx, y0 + h, cz, tip); g.set(cx, y0 + h + 1, cz, tip); }
    }

    /** Cœur plein d'une tour (pas de cavité où se glisser) : disque d ≤ r de y0 à y1 exclu. */
    private void core(int cx, int cz, double r, int y0, int y1, BlockState s) {
        for (int y = y0; y < y1; y++) disc(cx, cz, y, r, s);
    }

    private void attach(int x, int y, int z, BlockState s) {
        if (g.in(x, y, z)) g.attach.add(new FortressGen.Attach(x, y, z, s, false));
    }

    // ─── Entrée ───

    void exterior() {
        FortressGen.Room ent = g.floors.get(0).room(FortressGen.Kind.ENTRANCE);
        for (FortressGen.Floor fl : g.floors) {
            int k = fl.k, y0 = G + k * FH, top = y0 + FH;
            int[] fp = g.footprint(fl);
            for (int x = fp[0]; x <= fp[1]; x++)   // sol de terrasse (rôle floor2)
                for (int z = fp[2]; z <= fp[3]; z++) if (g.empty(x, top, z)) g.set(x, top - 1, z, g.r("floor2"));
            for (int kind = 0; kind < 4; kind++) {
                FortressGen.Side s = g.new Side(kind, fp);
                if (kind == 0 && k == 0 && ent != null) { s.skip0 = ent.cx - fp[0] - 4; s.skip1 = ent.cx - fp[0] + 4; }   // porte : habillée dans gate()
                boolean ground = k == 0, last = k == g.floorsCount - 1;
                switch (id) {
                    case "stone" -> facadeStone(s, y0, ground, last);
                    case "nether" -> facadeNether(s, y0, ground);
                    case "frost" -> facadeFrost(s, y0, ground);
                    case "desert" -> facadeDesert(s, y0, ground);
                    default -> facadeRuins(s, y0, ground, kind);
                }
            }
        }
        int[] fp = g.footprint(g.floors.get(0));
        int yT = G + g.floorsCount * FH + 2, i = 0;
        for (int[] c : new int[][]{{fp[0], fp[3]}, {fp[1], fp[3]}, {fp[1], fp[2]}, {fp[0], fp[2]}}) tower(c[0], c[1], 4.6, G - 2, yT, i++);
        int[] tp = g.footprint(g.floors.get(g.floorsCount - 1));
        int yb = G + (g.floorsCount - 1) * FH;
        i = 10;
        for (int[] c : new int[][]{{tp[0], tp[3]}, {tp[1], tp[3]}, {tp[1], tp[2]}, {tp[0], tp[2]}}) tower(c[0], c[1], 2.6, yb, yb + FH + 6, i++);
    }

    private void tower(int cx, int cz, double R, int y0, int y1, int idx) {
        switch (id) {
            case "stone" -> towerStone(cx, cz, R, y0, y1, idx);
            case "nether" -> towerNether(cx, cz, R, y0, y1, idx);
            case "frost" -> towerFrost(cx, cz, R, y0, y1, idx);
            case "desert" -> towerDesert(cx, cz, R, y0, y1, idx);
            default -> towerRuins(cx, cz, R, y0, y1, idx);
        }
    }

    private Random rnd(long salt) { return new Random(seed * 0x9E3779B97F4A7C15L + salt); }

    /** Fenêtre de tour aux 4 diagonales. */
    private static boolean diag(double a, double tol) { return Math.abs(((a + 22) % 90) - 45) < tol; }

    // ═══════════════════════════════ PIERRE · Château royal ═══════════════════════════════

    private static final BlockState S_SB = b(Blocks.STONE_BRICKS), S_CH = b(Blocks.CHISELED_STONE_BRICKS), S_SM = b(Blocks.SMOOTH_STONE),
            S_PA = b(Blocks.POLISHED_ANDESITE), S_COB = b(Blocks.COBBLESTONE), S_DO = b(Blocks.DARK_OAK_PLANKS), S_LOG = b(Blocks.DARK_OAK_LOG),
            S_GL = b(Blocks.GLASS), S_RED = b(Blocks.RED_WOOL), S_YEL = b(Blocks.YELLOW_WOOL), S_ROOF = b(Blocks.DEEPSLATE_TILES);

    private void facadeStone(FortressGen.Side s, int y0, boolean ground, boolean top) {
        if (ground) for (int u = 0; u < s.L; u++) { s.put(u, y0, 1, S_COB); s.put(u, y0 + 1, 1, S_PA); }
        for (int u = 0; u < s.L; u += 6) {   // contreforts talutés
            for (int y = y0 + (ground ? 2 : 0); y < y0 + FH - 1; y++) for (int du = -1; du <= 1; du++) s.put(u + du, y, 1, S_SB);
            if (ground) for (int du = -1; du <= 1; du++) { s.put(u + du, y0, 2, S_COB); s.put(u + du, y0 + 1, 2, slabB(Blocks.COBBLESTONE_SLAB)); }
            s.put(u, y0 + 4, 1, S_CH);
            if (ground) lantern(s, u, y0 + 3, 2, Blocks.LANTERN);
            else for (int y = y0 + 2; y < y0 + 6; y++) s.put(u, y, 2, y > y0 + 2 ? S_RED : S_YEL);   // étendard rouge et or
        }
        for (int u = 3; u + 2 <= s.L - 1; u += 6) {
            if (ground) {   // meurtrière en croix : creusée d'un bloc si le mur est épais, sinon vitrée au ras du mur
                int[][] cells = {{0, 2}, {0, 3}, {0, 4}, {0, 5}, {-1, 4}, {1, 4}};
                boolean dp = true;
                for (int[] c : cells) if (!s.deep(u + c[0], y0 + c[1])) { dp = false; break; }
                for (int[] c : cells) s.put(u + c[0], y0 + c[1], 0, dp ? AIR : S_GL);
            } else {   // fenêtre géminée à meneau de chêne noir, volets
                window(s, u, y0 + 1, y0 + 5, S_SB, S_GL, S_LOG, S_CH, S_SB, 3, slabB(Blocks.SMOOTH_STONE_SLAB));
                for (int du : new int[]{-2, 2}) { s.put(u + du, y0 + 2, 0, S_DO); s.put(u + du, y0 + 3, 0, S_DO); }
            }
        }
        if (top) {   // mâchicoulis sur corbeaux de chêne noir
            for (int u = 0; u < s.L; u++) {
                if (!open(s, u, y0 + FH + 1)) continue;
                if (u % 2 == 0) s.put(u, y0 + FH - 1, 1, slabT(Blocks.DARK_OAK_SLAB));
                s.put(u, y0 + FH, 1, S_SB);
            }
            crenels(s, y0 + FH + 1, 1, S_SB, slabB(Blocks.SMOOTH_STONE_SLAB));
        } else {
            for (int u = 0; u < s.L; u++) s.put(u, y0 + FH - 1, 1, S_SM);
            crenels(s, y0 + FH, 1, S_SB, slabB(Blocks.SMOOTH_STONE_SLAB));
        }
    }

    private void towerStone(int cx, int cz, double R, int y0, int y1, int idx) {
        Random rnd = rnd(idx);
        boolean big = R > 3.5;
        core(cx, cz, R - 1.3, y0, y1, S_SB);
        for (int y = y0; y < y1; y++) {
            int yy = y;
            cyl(cx, cz, R, 1.4, (x, z, a) -> {
                BlockState bl = P_STONE.pick(rnd);
                int m = (yy - y0) % 8;
                if (m >= 3 && m <= 5 && diag(a, 7)) bl = AIR;   // fenêtre (cœur plein derrière)
                if (yy < G + 2 && y0 <= G) bl = S_COB;
                g.set(x, yy, z, bl);
            });
        }
        cyl(cx, cz, R + 1, 1.0, (x, z, a) -> {   // couronne en encorbellement
            g.set(x, y1 - 1, z, ((int) (a / 20)) % 2 == 1 ? slabT(Blocks.DARK_OAK_SLAB) : S_SB);
            g.set(x, y1, z, S_SB);
            if (((int) (a / 15)) % 2 == 0) g.set(x, y1 + 1, z, S_SB);
        });
        disc(cx, cz, y1, R, S_SB);
        int h = (int) (R * 2.1);
        cone(cx, cz, y1 + 1, R - 0.2, h, S_ROOF, S_LOG);
        int top = y1 + 1 + h;
        for (int k = 0; k < 3; k++) g.set(cx + 1, top + 1 + k, cz, big ? S_RED : S_YEL);   // fanion
    }

    // ═══════════════════════════════ NETHER · Citadelle infernale ═══════════════════════════════

    private static final BlockState N_NB = b(Blocks.NETHER_BRICKS), N_RNB = b(Blocks.RED_NETHER_BRICKS), N_CNB = b(Blocks.CHISELED_NETHER_BRICKS),
            N_POL = b(Blocks.POLISHED_BLACKSTONE), N_BLK = b(Blocks.BLACKSTONE), N_GILD = b(Blocks.GILDED_BLACKSTONE), N_GOLD = b(Blocks.GOLD_BLOCK),
            N_BAS = b(Blocks.POLISHED_BASALT), N_LAVA = b(Blocks.LAVA), N_MAG = b(Blocks.MAGMA_BLOCK), N_OGL = b(Blocks.ORANGE_STAINED_GLASS),
            N_FIRE = b(Blocks.FIRE);

    private void facadeNether(FortressGen.Side s, int y0, boolean ground) {
        for (int y = y0; y < y0 + FH; y++) if ((y - y0) % 4 == 3) for (int u = 0; u < s.L; u++) s.put(u, y, 0, N_RNB);   // assises rouges
        if (ground) for (int u = 0; u < s.L; u++) { s.put(u, y0, 1, N_BLK); s.put(u, y0 + 1, 1, u % 4 == 0 ? N_GILD : N_POL); }
        for (int u = 0; u < s.L; u += 6) {   // contreforts de blackstone à chapeau d'or
            for (int y = y0 + (ground ? 2 : 0); y < y0 + FH - 1; y++) for (int du = -1; du <= 1; du++) s.put(u + du, y, 1, N_POL);
            s.put(u, y0 + FH - 2, 2, N_GOLD);
            s.put(u - 1, y0 + FH - 2, 2, slabB(Blocks.POLISHED_BLACKSTONE_SLAB));
            s.put(u + 1, y0 + FH - 2, 2, slabB(Blocks.POLISHED_BLACKSTONE_SLAB));
        }
        for (int u = 3; u + 2 <= s.L - 1; u += 6) {
            if (ground) {
                lavaFall(s, u, y0);
                s.put(u, y0, 1, N_MAG);
                s.put(u - 1, y0 + FH - 1, 0, N_CNB);
                s.put(u + 1, y0 + FH - 1, 0, N_CNB);
            } else window(s, u, y0 + 1, y0 + 5, N_RNB, N_OGL, null, N_GOLD, N_NB, 3, slabB(Blocks.NETHER_BRICK_SLAB));
        }
        for (int u = 0; u < s.L; u++) s.put(u, y0 + FH - 1, 1, u % 3 != 0 ? N_BLK : N_GILD);
        crenels(s, y0 + FH, 1, N_NB, null);
        for (int u = 0; u < s.L; u += 4)   // pointes de basalte sur les merlons
            if (!g.empty(s.px(u, 1), y0 + FH + 1, s.pz(u, 1))) { s.put(u, y0 + FH + 2, 1, N_BAS); s.put(u, y0 + FH + 3, 1, slabB(Blocks.POLISHED_BLACKSTONE_SLAB)); }
    }

    /**
     * Cascade de lave derrière des barreaux : sources empilées à n = −1, barreaux à n = 0. Seulement si la colonne est
     * entièrement enfermée (côtés, dessus, dessous et fond pleins) : sinon du magma au ras du mur. La lave est posée en dernier
     * (liste attach), quand tous ses voisins sont déjà là : elle ne coule jamais.
     */
    private void lavaFall(FortressGen.Side s, int u, int y0) {
        int ya = y0 + 1, yb = y0 + FH - 2;
        boolean ok = true;
        for (int y = ya; y <= yb && ok; y++) {
            if (!s.deep(u, y)) ok = false;
            for (int du : new int[]{-1, 1}) if (g.empty(s.px(u + du, -1), y, s.pz(u + du, -1))) ok = false;
        }
        if (g.empty(s.px(u, -1), ya - 1, s.pz(u, -1)) || g.empty(s.px(u, -1), yb + 1, s.pz(u, -1))) ok = false;
        if (u < 1 || u + 1 >= s.L || (u + 1 >= s.skip0 && u - 1 <= s.skip1)) ok = false;
        for (int y = ya; y <= yb; y++) {
            if (!ok) { s.put(u, y, 0, N_MAG); continue; }
            s.force(u, y, 0, BARS);
            g.connectables.add(new int[]{s.px(u, 0), y, s.pz(u, 0)});
            s.force(u, y, -1, AIR);
            attach(s.px(u, -1), y, s.pz(u, -1), N_LAVA);
        }
    }

    private void towerNether(int cx, int cz, double R, int y0, int y1, int idx) {
        Random rnd = rnd(100 + idx);
        core(cx, cz, R - 1.3, y0, y1, N_NB);
        for (int y = y0; y < y1; y++) {
            int yy = y;
            cyl(cx, cz, R, 1.4, (x, z, a) -> {
                BlockState bl = ((int) (a / 30)) % 2 == 0 ? N_BAS : N_NB;
                int m = (yy - y0) % 9;
                if (m == 8) bl = N_RNB;
                if (m >= 3 && m <= 5 && diag(a, 7)) bl = N_OGL;
                g.set(x, yy, z, bl);
            });
        }
        for (int y = y1; y <= y1 + 2; y++) disc(cx, cz, y, R + 0.8, N_POL);   // fond du brasier
        double[] rs = {R + 0.8, R + 1.5, R + 1.8};
        BlockState[] bs = {N_POL, N_POL, N_BLK};
        for (int k = 0; k < 3; k++) { int yy = y1 + k; BlockState s = bs[k]; cyl(cx, cz, rs[k], 1.0, (x, z, a) -> g.set(x, yy, z, s)); }   // couronne évasée
        cyl(cx, cz, R + 1.8, 1.0, (x, z, a) -> {
            if (((int) (a / 24)) % 2 == 0) { g.set(x, y1 + 3, z, N_BAS); g.set(x, y1 + 4, z, slabB(Blocks.POLISHED_BLACKSTONE_SLAB)); }
        });
        disc(cx, cz, y1 + 3, R - 1.5, N_MAG);   // brasier : le feu brûle pour toujours sur le magma
        for (int[] f : new int[][]{{0, 0}, {-1, 0}, {0, 1}}) attach(cx + f[0], y1 + 4, cz + f[1], N_FIRE);
        if (y0 <= G) cyl(cx, cz, R + 1, 1.0, (x, z, a) -> { g.set(x, G, z, N_BLK); g.set(x, G + 1, z, rnd.nextDouble() < 0.3 ? N_GILD : N_POL); });
    }

    // ═══════════════════════════════ GIVRE · Bastion de givre ═══════════════════════════════

    private static final BlockState F_DIO = b(Blocks.POLISHED_DIORITE), F_CAL = b(Blocks.CALCITE), F_QP = b(Blocks.QUARTZ_PILLAR),
            F_QB = b(Blocks.QUARTZ_BRICKS), F_CQ = b(Blocks.CHISELED_QUARTZ_BLOCK), F_PICE = b(Blocks.PACKED_ICE), F_BICE = b(Blocks.BLUE_ICE),
            F_SLOG = b(Blocks.SPRUCE_LOG), F_LBG = b(Blocks.LIGHT_BLUE_STAINED_GLASS), F_SEA = b(Blocks.SEA_LANTERN);

    private void facadeFrost(FortressGen.Side s, int y0, boolean ground) {
        if (ground) for (int u = 0; u < s.L; u++) { s.put(u, y0, 1, F_QB); s.put(u, y0 + 1, 1, u % 6 == 3 ? F_CQ : F_QB); s.put(u, y0 + 2, 1, SNOWL); }
        for (int u = 0; u < s.L; u += 6) {   // piliers de quartz à cœur de glace
            for (int y = y0 + (ground ? 2 : 0); y < y0 + FH - 1; y++) { s.put(u - 1, y, 1, F_QP); s.put(u + 1, y, 1, F_QP); s.put(u, y, 1, F_PICE); }
            s.put(u, y0 + FH - 2, 2, F_SEA);
            s.put(u - 1, y0 + FH - 2, 2, SNOWB);   // bloc de neige : une couche fondrait contre la lanterne marine
            s.put(u + 1, y0 + FH - 2, 2, SNOWB);
            lantern(s, u, y0 + 3, 2, Blocks.SOUL_LANTERN);
        }
        for (int u = 3; u + 2 <= s.L - 1; u += 6) {
            window(s, u, y0 + (ground ? 2 : 1), y0 + 6, F_QB, F_LBG, F_SLOG, F_BICE, F_CAL, 3, SNOWL);
            for (int du : new int[]{-2, 2}) s.put(u + du, y0 + 4, 0, F_BICE);   // losanges de glace bleue
        }
        for (int u = 0; u < s.L; u++) {   // corniche de quartz, neige dessus, glaçons dessous (glace compacte : ne fond pas)
            s.put(u, y0 + FH - 1, 1, F_QB);
            if (u % 6 != 0) s.put(u, y0 + FH - 1, 2, u % 6 == 3 ? SNOWL : SNOWB);
            if (u % 2 == 1) s.put(u, y0 + FH - 2, 1, F_PICE);
        }
        crenels(s, y0 + FH, 1, F_DIO, SNOWL);
    }

    private void towerFrost(int cx, int cz, double R, int y0, int y1, int idx) {
        Random rnd = rnd(200 + idx);
        core(cx, cz, R - 1.3, y0, y1 + 1, F_DIO);
        for (int y = y0; y < y1; y++) {
            int yy = y;
            cyl(cx, cz, R, 1.4, (x, z, a) -> {
                BlockState bl = P_FROST.pick(rnd);
                int m = (yy - y0) % 7;
                if (m == 6) bl = F_PICE;
                if (m >= 2 && m <= 4 && diag(a, 8)) bl = F_LBG;
                g.set(x, yy, z, bl);
            });
        }
        cyl(cx, cz, R + 0.8, 1.0, (x, z, a) -> { g.set(x, y1, z, F_QB); g.set(x, y1 + 1, z, SNOWL); });
        int h = (int) (R * 3.0);
        cone(cx, cz, y1 + 1, R - 0.2, h, F_PICE, null);   // flèche de glace élancée
        BlockState[] cr = {F_PICE, F_BICE, F_BICE, F_PICE};
        for (int k = 0; k < 4; k++) g.set(cx, y1 + 1 + h + k, cz, cr[k]);   // cristal de glace
        int ys = y1 + 1 + (int) (h * 0.45);
        cyl(cx, cz, R * 0.55 + 1, 1.0, (x, z, a) -> {
            if (((int) (a / 45)) % 2 == 0 && g.empty(x, ys, z) && !g.empty(x, ys - 1, z)) g.set(x, ys, z, SNOWL);
        });
    }

    // ═══════════════════════════════ DÉSERT · Temple-forteresse des sables ═══════════════════════════════

    private static final BlockState D_CUT = b(Blocks.CUT_SANDSTONE), D_SMO = b(Blocks.SMOOTH_SANDSTONE), D_CHS = b(Blocks.CHISELED_SANDSTONE),
            D_GOLD = b(Blocks.GOLD_BLOCK), D_OGT = b(Blocks.ORANGE_GLAZED_TERRACOTTA), D_CGT = b(Blocks.CYAN_GLAZED_TERRACOTTA),
            D_OTER = b(Blocks.ORANGE_TERRACOTTA), D_CTER = b(Blocks.CYAN_TERRACOTTA), D_CGL = b(Blocks.CYAN_STAINED_GLASS);

    private void facadeDesert(FortressGen.Side s, int y0, boolean ground) {
        if (ground) for (int u = 0; u < s.L; u++) {   // talus en gradins
            s.put(u, y0, 2, D_SMO); s.put(u, y0 + 1, 2, slabB(Blocks.SMOOTH_SANDSTONE_SLAB));
            s.put(u, y0, 1, D_SMO); s.put(u, y0 + 1, 1, D_SMO); s.put(u, y0 + 2, 1, D_CUT);
        }
        for (int u = 0; u < s.L; u += 6) {   // colonnes à chapiteau de terre cuite
            for (int y = y0 + (ground ? 3 : 0); y < y0 + FH - 2; y++) s.put(u, y, 1, D_SMO);
            s.put(u, y0 + FH - 2, 1, D_CHS);
            s.put(u, y0 + FH - 2, 2, slabB(Blocks.CUT_RED_SANDSTONE_SLAB));   // (pas de dalle de terre cuite en vanilla)
            s.put(u - 1, y0 + FH - 2, 1, D_OTER);
            s.put(u + 1, y0 + FH - 2, 1, D_OTER);
        }
        for (int u = 3; u + 2 <= s.L - 1; u += 6) {   // fenêtre-fente sous une clé d'or
            window(s, u, y0 + (ground ? 3 : 1), y0 + 5, D_CHS, D_CGL, D_CTER, D_GOLD, D_CUT, 1, slabB(Blocks.SMOOTH_SANDSTONE_SLAB));
            for (int du : new int[]{-1, 1}) s.put(u + du, y0 + 5, 0, D_CHS);
            lantern(s, u - 2, y0 + 3, 1, Blocks.LANTERN);
        }
        for (int u = 0; u < s.L; u++) {   // frise émaillée orange / cyan (2 + 2) sous une gorge en dalles, merlons à degrés
            s.put(u, y0 + FH - 1, 0, (u / 2) % 2 == 0 ? D_OGT : D_CGT);
            s.put(u, y0 + FH - 1, 1, slabT(Blocks.CUT_SANDSTONE_SLAB));
            if (!open(s, u, y0 + FH)) continue;
            s.put(u, y0 + FH, 1, u % 6 == 0 ? D_GOLD : D_CUT);
            if (u % 3 != 2) s.put(u, y0 + FH + 1, 1, D_CUT);
            if (u % 3 == 0) s.put(u, y0 + FH + 2, 1, slabB(Blocks.CUT_SANDSTONE_SLAB));
        }
    }

    private void towerDesert(int cx, int cz, double R, int y0, int y1, int idx) {
        Random rnd = rnd(300 + idx);
        for (int y = y0; y < y1; y++) {
            double r = R - 0.6 * (y - y0) / Math.max(1, y1 - y0);   // fruit : la tour s'affine
            int yy = y;
            disc(cx, cz, y, r - 1.3, D_CUT);
            cyl(cx, cz, r, 1.4, (x, z, a) -> {
                BlockState bl = P_DESERT.pick(rnd);
                int m = (yy - y0) % 8;
                if (m == 7) bl = ((int) (a / 30)) % 2 == 1 ? D_OTER : D_CTER;
                if ((m == 3 || m == 4) && diag(a, 6)) bl = D_CGL;
                g.set(x, yy, z, bl);
            });
        }
        disc(cx, cz, y1, R, D_CUT);
        cyl(cx, cz, R + 0.4, 1.0, (x, z, a) -> {
            g.set(x, y1, z, D_CHS);
            if (((int) (a / 30)) % 2 == 0) g.set(x, y1 + 1, z, slabB(Blocks.CUT_SANDSTONE_SLAB));
        });
        dome(cx, cz, y1 + 1, R - 0.6, D_OTER, D_GOLD);   // coupole bulbe et flèche d'or
    }

    // ═══════════════════════════════ RUINES MOUSSUES · Citadelle oubliée ═══════════════════════════════

    private static final BlockState R_MSB = b(Blocks.MOSSY_STONE_BRICKS), R_CRK = b(Blocks.CRACKED_STONE_BRICKS), R_MCOB = b(Blocks.MOSSY_COBBLESTONE),
            R_AND = b(Blocks.ANDESITE), R_MOSS = b(Blocks.MOSS_BLOCK), R_AZA = leaves(Blocks.AZALEA_LEAVES), R_FAZ = leaves(Blocks.FLOWERING_AZALEA_LEAVES),
            R_LEAF = leaves(Blocks.OAK_LEAVES), R_JLOG = b(Blocks.JUNGLE_LOG), R_VFROG = b(Blocks.VERDANT_FROGLIGHT), R_JPL = b(Blocks.JUNGLE_PLANKS);

    private void facadeRuins(FortressGen.Side s, int y0, boolean ground, int kind) {
        Random rnd = rnd(1000L + y0 * 31L + s.L * 131L + kind * 7919L);   // graine de la forteresse : même rendu au rechargement
        Direction face = toWall(kind);
        if (ground) for (int u = 0; u < s.L; u++) s.put(u, y0, 1, rnd.nextDouble() < 0.6 ? R_MCOB : R_AND);
        for (int u = 0; u < s.L; u += 6) {   // contreforts rongés, en partie effondrés
            int hcut = y0 + FH - 1 - rnd.nextInt(5);
            for (int y = y0 + (ground ? 1 : 0); y < hcut; y++) for (int du = -1; du <= 1; du++) s.put(u + du, y, 1, P_RUINS.pick(rnd));
            s.put(u, hcut, 1, R_MOSS);
            s.put(u, hcut + 1, 1, rnd.nextDouble() < 0.5 ? R_AZA : R_FAZ);
        }
        for (int u = 3; u + 2 <= s.L - 1; u += 6) {
            int n = window(s, u, y0 + 1, y0 + 5, R_MSB, null, null, null, R_MSB, 3, null);   // baie éventrée…
            wput(s, n < 0, u, y0 + 2, n, R_VFROG);   // …où brille une froglight verdoyante
            for (int[] c : new int[][]{{-1, 5}, {1, 4}, {0, 5}})   // arc à moitié tombé (seulement devant un mur plein)
                if (rnd.nextDouble() < 0.6 && n < 0) s.force(u + c[0], y0 + c[1], 0, AIR);
            s.put(u + 2, y0 + 3, 1, lichen(face));
        }
        BlockState vn = vine(face);
        for (int u = 0; u < s.L; u++) {   // lierre qui pend
            if (rnd.nextDouble() >= 0.28) continue;
            int len = 2 + rnd.nextInt(5);
            for (int y = y0 + FH - 1; y > y0 + FH - 1 - len; y--) {
                if (u >= s.skip0 && u <= s.skip1) break;
                int n = g.empty(s.px(u, 1), y, s.pz(u, 1)) ? 1 : 2;
                if (g.empty(s.px(u, n), y, s.pz(u, n))) s.put(u, y, n, vn);
            }
        }
        for (int u = 0; u < s.L; u++) {   // créneaux éboulés
            boolean op = open(s, u, y0 + FH);
            double r1 = rnd.nextDouble(), r2 = rnd.nextDouble(), r3 = rnd.nextDouble();
            BlockState a = P_RUINS.pick(rnd), c = P_RUINS.pick(rnd);
            if (!op) continue;
            if (r1 < 0.8) s.put(u, y0 + FH, 1, a);
            if (u % 2 == 0 && r2 < 0.55) s.put(u, y0 + FH + 1, 1, c);
            if (r3 < 0.18) s.put(u, y0 + FH + 1, 1, R_AZA);
        }
    }

    private void towerRuins(int cx, int cz, double R, int y0, int y1, int idx) {
        Random rnd = rnd(400 + idx);
        boolean big = R > 3.5;
        int rr = (int) R + 2;
        for (int x = cx - rr; x <= cx + rr; x++)
            for (int z = cz - rr; z <= cz + rr; z++) {
                double d = Math.hypot(x - cx, z - cz);
                if (d > R) continue;
                double a = (Math.toDegrees(Math.atan2(z - cz, x - cx)) % 360 + 360) % 360;
                // sommet effondré en biais, sans jamais descendre au niveau d'une terrasse ou de l'arène du sommet (pas de brèche dans l'enceinte)
                int top = y1 - (int) ((big ? 6 : 3) * (1 + Math.sin(Math.toRadians(a * 1.5) + idx)) / 2);
                boolean ring = d > R - 1.4;
                for (int y = y0; y < top; y++) {
                    BlockState bl = ring ? P_RUINS.pick(rnd) : R_MSB;
                    int m = (y - y0) % 8;
                    if (ring && m >= 3 && m <= 5 && diag(a, 7)) bl = AIR;   // trou (cœur plein derrière)
                    g.set(x, y, z, bl);
                }
                if (!ring || rnd.nextDouble() < 0.5) g.set(x, top, z, R_MOSS);
                if (ring && rnd.nextDouble() < 0.3) {   // lierre qui descend du sommet
                    int vx = x + (x > cx ? 1 : -1), len = 2 + rnd.nextInt(6);
                    BlockState vn = vine(x > cx ? Direction.WEST : Direction.EAST);
                    for (int y = top - 1; y > top - len; y--) if (g.empty(vx, y, z) && !g.empty(x, y, z)) g.set(vx, y, z, vn);
                }
            }
        int th = y1 + (big ? 3 : 1);   // un arbre a poussé dans la tour (au-dessus de tout chemin : jamais à hauteur de marche)
        for (int y = y0 + 2; y < th; y++) g.set(cx, y, cz, R_JLOG);
        double cr = big ? 3.6 : 2.2;
        for (int dy = -1; dy <= 2; dy++) {
            double r = cr * (1 - Math.abs(dy - 0.5) / 3.5);
            for (int x = cx - (int) r - 1; x <= cx + (int) r + 1; x++)
                for (int z = cz - (int) r - 1; z <= cz + (int) r + 1; z++)
                    if (Math.hypot(x - cx, z - cz) <= r && rnd.nextDouble() < 0.9) {
                        BlockState lf = rnd.nextDouble() < 0.7 ? R_LEAF : R_FAZ;
                        if (g.empty(x, th + dy, z)) g.set(x, th + dy, z, lf);
                    }
        }
    }

    // ═══════════════════════════════ Porte (sur la porte existante : passage, herse et tours de garde inchangés) ═══════════════════════════════

    /** Habillage de la porte principale, posé après les tours de garde. cx = axe de la porte, z1 = rangée de façade. */
    void gate(int cx, int z1) {
        switch (id) {
            case "stone" -> {
                frame(cx, z1, (x, y) -> y == G + 7 && x == cx ? S_CH : S_SB);
                for (int x : new int[]{cx - 5, cx + 5}) for (int y = G + 2; y < G + 7; y++) g.set(x, y, z1 + 6, y > G + 2 ? S_RED : S_YEL);   // étendards devant les tours de garde
                hang(cx, z1, Blocks.LANTERN);
            }
            case "nether" -> {
                frame(cx, z1, (x, y) -> N_POL);
                g.set(cx, G + 8, z1 + 2, N_GOLD);
                g.set(cx - 1, G + 7, z1 + 2, N_GILD);
                g.set(cx + 1, G + 7, z1 + 2, N_GILD);
                for (int x : new int[]{cx - 5, cx + 5})   // braseros devant les tours de garde
                    if (!g.empty(x, G - 1, z1 + 6) && g.empty(x, G, z1 + 6)) { g.set(x, G - 1, z1 + 6, N_MAG); attach(x, G, z1 + 6, N_FIRE); }
            }
            case "frost" -> {
                frame(cx, z1, (x, y) -> Math.abs(x - cx) == 3 ? F_QP : F_QB);
                g.set(cx, G + 8, z1 + 2, F_BICE);
                g.set(cx - 3, G + 9, z1 + 1, SNOWL);
                g.set(cx + 3, G + 9, z1 + 1, SNOWL);
                hang(cx, z1, Blocks.SOUL_LANTERN);
            }
            case "desert" -> {
                for (int x = cx - 4; x <= cx + 4; x++)   // pylône à frise émaillée
                    for (int y = G; y <= G + 10; y++)
                        if (Math.abs(x - cx) >= 3 || y >= G + 7) g.set(x, y, z1 + 2, y < G + 9 ? D_CUT : ((x + y) % 2 != 0 ? D_OGT : D_CGT));
                g.set(cx, G + 8, z1 + 3, D_GOLD);
                for (int x : new int[]{cx - 8, cx + 8}) {   // obélisques à pointe d'or (décalés : les tours de garde occupent cx ± 5)
                    if (g.empty(x, G - 1, z1 + 3)) continue;
                    for (int y = G; y < G + 7; y++) g.set(x, y, z1 + 3, D_SMO);
                    g.set(x, G + 7, z1 + 3, D_GOLD);
                }
            }
            default -> {
                frame(cx, z1, (x, y) -> y == G + 8 && x > cx ? AIR : ((x + y) % 3 != 0 ? R_MSB : R_CRK));
                g.set(cx, G, z1 - 1, R_JPL);   // restes de porte
                g.set(cx + 1, G, z1 - 1, R_JPL);
                BlockState vn = vine(Direction.NORTH);
                for (int y = G + 1; y < G + 8; y++) g.set(cx - 3, y, z1 + 2, vn);
                g.set(cx, G + 7, z1 + 2, R_VFROG);
            }
        }
    }

    @FunctionalInterface
    private interface XY { BlockState at(int x, int y); }

    /** Encadrement à n = 1 : montants à cx ± 3, linteau de G + 7 à G + 8. */
    private void frame(int cx, int z1, XY f) {
        for (int x = cx - 3; x <= cx + 3; x++)
            for (int y = G; y <= G + 8; y++) if (Math.abs(x - cx) == 3 || y >= G + 7) g.set(x, y, z1 + 1, f.at(x, y));
    }

    /** Une lanterne de chaque côté, suspendue sous le linteau (au-dessus du passage, qui monte jusqu'à G + 5). */
    private void hang(int cx, int z1, Block lant) {
        for (int x : new int[]{cx - 2, cx + 2})
            if (g.empty(x, G + 6, z1 + 1)) g.set(x, G + 6, z1 + 1, lant.defaultBlockState().setValue(LanternBlock.HANGING, true));
    }
}
