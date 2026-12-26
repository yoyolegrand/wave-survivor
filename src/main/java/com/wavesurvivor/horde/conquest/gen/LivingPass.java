package com.wavesurvivor.horde.conquest.gen;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.SkullBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.WallBannerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DripstoneThickness;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 2.3 — COULOIR VIVANT ET USURE DES FAÇADES (fiche montagne §4 et §6 ; maquette sceneCouloir). Seulement pour les forteresses en
 * montagne, après la construction, avec des tirages dérivés : le plan des salles ne change pas. Couloirs de 3 de large, 4 de haut.
 * <ul>
 *   <li>arches plates aux deux bouts puis tous les 6 blocs, lanterne suspendue ;</li>
 *   <li>un point d'intérêt de chaque côté de la grille : alcôve à brasero, porte condamnée, brèche (grille de ciel), éboulement, ou dans
 *       les tronçons courts une niche, une tenture, des caisses ; tapis de passage usé ;</li>
 *   <li>accumulations (neige, sable, cendre, feuilles) autour des brèches et des meurtrières : 4 couches au plus au centre ;</li>
 *   <li>pendants au plafond, veines dans les murs, sols du thème ;</li>
 *   <li>façades : neige sur les faces exposées, stalactites ou lianes sous les corniches, veines dans les murs bas.</li>
 * </ul>
 * Jamais d'ouverture praticable vers l'extérieur : la brèche est fermée par des barreaux.
 */
final class LivingPass {

    /** Réglages par thème (fiche §4, table « Paramètres par thème »). */
    private record T(BlockState drift, boolean layers, double dH, double dR, BlockState hang, double hangP, double hangNear,
                     BlockState vein, double veinT, BlockState fire) {}

    private final FortressGen g;
    private final long seed;
    private final T t;
    private final String th;

    LivingPass(FortressGen g, long seed) {
        this.g = g;
        this.seed = seed;
        this.th = g.theme.id;
        this.t = params(th);
    }

    private static BlockState b(net.minecraft.world.level.block.Block bl) { return bl.defaultBlockState(); }

    private static T params(String id) {
        BlockState drip = b(Blocks.POINTED_DRIPSTONE).setValue(PointedDripstoneBlock.TIP_DIRECTION, Direction.DOWN).setValue(PointedDripstoneBlock.THICKNESS, DripstoneThickness.TIP);
        return switch (id) {
            case "frost" -> new T(b(Blocks.SNOW), true, 3.2, 9, drip, 0.05, 0.45, b(Blocks.PACKED_ICE), 0.68, b(Blocks.CAMPFIRE));
            case "nether" -> new T(b(Blocks.SOUL_SOIL), false, 1.7, 7, b(Blocks.CHAIN), 0.04, 0.08, b(Blocks.MAGMA_BLOCK), 0.82, b(Blocks.SOUL_CAMPFIRE));
            case "desert" -> new T(b(Blocks.SAND), false, 2.6, 10, b(Blocks.COBWEB), 0.025, 0, b(Blocks.SANDSTONE), 0.70, b(Blocks.CAMPFIRE));
            case "ruins" -> new T(b(Blocks.MOSS_CARPET), true, 1.3, 6, b(Blocks.VINE).setValue(VineBlock.UP, true), 0.07, 0.25, b(Blocks.MOSS_BLOCK), 0.75, b(Blocks.CAMPFIRE));
            case "rift" -> new T(b(Blocks.END_STONE), false, 1.4, 7, b(Blocks.CHAIN), 0.03, 0.10, b(Blocks.CRYING_OBSIDIAN), 0.72, b(Blocks.SOUL_CAMPFIRE));
            default -> new T(null, false, 0, 1, b(Blocks.CHAIN), 0.03, 0.05, b(Blocks.COBBLESTONE), 0.78, b(Blocks.CAMPFIRE));
        };
    }

    private double noise(double x, double z, int s) { return IslandShaper.noise(x, z, seed + s * 104729L); }

    // ─── Couloirs ───

    /** Cases de couloir d'un tronçon : u le long de l'axe, w = −1, 0, +1 en travers. */
    private int X(int[] s, int u, int w) { return s[1] == 1 ? u : s[4] + w; }

    private int Z(int[] s, int u, int w) { return s[1] == 1 ? s[4] + w : u; }

    /** Une case du couloir proche d'une grille (on n'y touche pas : elle s'ouvre et se ferme en partie). */
    private boolean nearGate(int k, int x, int z) {
        for (FortressGen.Gate gt : g.floors.get(k).gates)
            for (int[] p : gt.bars) if (Math.abs(p[0] - x) <= 2 && Math.abs(p[2] - z) <= 2) return true;
        return false;
    }

    void corridors() {
        if (g.segments.isEmpty()) return;
        List<int[]> sources = new ArrayList<>(g.draftSources);
        int si = 0;
        for (int[] s : g.segments) {
            Random r = new Random(seed ^ 0xC0441D0L ^ (si++ * 0x9E3779B97F4A7C15L));
            int k = s[0], y0 = FortressGen.G + k * FortressGen.FH, u0 = s[2], u1 = s[3], len = u1 - u0 + 1;
            BlockState pillar = g.inPillar(), beam = g.r("wood");
            // Tronçons libres : de part et d'autre de la grille (à 2 cases d'elle)
            List<int[]> runs = new ArrayList<>();
            for (int u = u0, st = -1; u <= u1 + 1; u++) {
                boolean ok = u <= u1 && !nearGate(k, X(s, u, 0), Z(s, u, 0));
                if (ok && st < 0) st = u;
                if (!ok && st >= 0) { runs.add(new int[]{st, u - 1}); st = -1; }
            }
            // 1. Arches plates : aux deux bouts du couloir, puis tous les 6 blocs environ ; lanterne suspendue sous une arche sur deux
            List<Integer> arches = new ArrayList<>();
            if (len >= 5 && s[5] == 0) { arches.add(u0); arches.add(u1); }
            int from = s[5] == 0 ? 6 : 3;
            if (len >= 10) for (int u = u0 + from; u <= u1 - (s[5] == 0 ? 4 : 3); u += s[5] == 0 ? 6 : 7) arches.add(u);
            int an = 0;
            for (int u : arches) {
                if (nearGate(k, X(s, u, 0), Z(s, u, 0))) continue;
                for (int w : new int[]{-2, 2})
                    for (int y = y0 + 1; y <= y0 + 4; y++) if (wall(X(s, u, w), y, Z(s, u, w))) g.set(X(s, u, w), y, Z(s, u, w), pillar);
                for (int w = -1; w <= 1; w++) if (!g.empty(X(s, u, w), y0 + 5, Z(s, u, w))) g.set(X(s, u, w), y0 + 5, Z(s, u, w), beam);
                boolean mouth = u == u0 || u == u1;
                if (!mouth && an++ % 2 == 0 && g.empty(X(s, u, 0), y0 + 4, Z(s, u, 0)))
                    g.set(X(s, u, 0), y0 + 4, Z(s, u, 0), lantern().setValue(LanternBlock.HANGING, true));
            }
            if (s[5] != 0) continue;   // galeries : pas de décor mural (elles longent les meurtrières)
            runner(s, y0, r);
            // 2. Points d'intérêt : un par tronçon (un grand si la place le permet, sinon une niche, une tenture ou des caisses)
            for (int[] run : runs) {
                int a = run[0], b = run[1], n = b - a + 1, side = r.nextBoolean() ? 1 : -1;
                if (n < 2) continue;
                boolean done = false;
                if (n >= 4) {
                    int u = a + 1 + r.nextInt(n - 3);
                    done = switch (r.nextInt(5)) {
                        case 0, 1 -> alcove(s, u, side, y0, r);
                        case 2 -> walledDoor(s, u, side, y0, r);
                        case 3 -> breach(s, u, y0, sources);
                        default -> false;
                    };
                    if (!done && r.nextInt(3) == 0) { rubble(s, u, side, y0, r); done = true; }
                }
                int m = a + (n > 2 ? 1 + r.nextInt(n - 2) : r.nextInt(n));
                if (!done && !niche(s, m, side, y0, r)) niche(s, m, -side, y0, r);
                if (r.nextInt(3) != 0) tapestry(s, m, done ? -side : side == 1 ? -1 : 1, y0);
                if (n >= 4 && r.nextInt(3) == 0) crates(s, b, r.nextBoolean() ? 1 : -1, y0, r);
            }
        }
        // 3. Accumulations, 4. pendants, 5. veines, 6. sols
        for (int[] s : g.segments) {
            Random r = new Random(seed ^ 0xD1F7L ^ (s[2] * 31L + s[4]));
            int k = s[0], y0 = FortressGen.G + k * FortressGen.FH;
            for (int u = s[2]; u <= s[3]; u++)
                for (int w = -1; w <= 1; w++) {
                    int x = X(s, u, w), z = Z(s, u, w);
                    if (nearGate(k, x, z) || !g.empty(x, y0 + 1, z)) continue;
                    double near = 0;
                    for (int[] src : sources) if (src[0] == k) near = Math.max(near, Math.max(0, 1 - Math.hypot(src[1] - x, src[2] - z) / t.dR()));
                    drift(x, y0, z, w, near, s[5] == 1 ? 0.55 : 1);
                    // pendants : longueur 1 au centre (3 blocs libres dessous), 2 sur les côtés (jamais plus bas que 2 au-dessus du sol)
                    if (g.empty(x, y0 + 4, z) && !g.empty(x, y0 + 5, z) && r.nextDouble() < t.hangP() + near * t.hangNear()) {
                        g.set(x, y0 + 4, z, t.hang());
                        if (w != 0 && t.hang().is(Blocks.CHAIN) && r.nextBoolean() && g.empty(x, y0 + 3, z)) g.set(x, y0 + 3, z, t.hang());
                    }
                    floorWear(x, y0, z, w, r, s[1] == 1);
                }
            // veines dans les murs et le plafond
            for (int u = s[2]; u <= s[3]; u++)
                for (int w = -2; w <= 2; w++)
                    for (int y = y0 + 1; y <= y0 + 5; y++) {
                        boolean wallCell = Math.abs(w) == 2 || y == y0 + 5;
                        if (!wallCell) continue;
                        int x = X(s, u, w), z = Z(s, u, w);
                        BlockState cur = g.get(x, y, z);
                        if (!g.faceWall(cur) || nearFire(k, x, z, 5)) continue;   // pas de glace au bord d'un feu
                        double near = 0;
                        for (int[] src : sources) if (src[0] == k) near = Math.max(near, Math.max(0, 1 - Math.hypot(src[1] - x, src[2] - z) / 9));
                        if (noise(x * 0.35 + y * 0.2, y * 0.4 + z, 9) > t.veinT() - near * 0.3) g.set(x, y, z, t.vein());
                    }
        }
    }

    /** Bloc de maçonnerie plein (mur du couloir) : ni barreau, ni bloc à entité, ni liquide. */
    private boolean wall(int x, int y, int z) { return g.faceWall(g.get(x, y, z)); }

    private BlockState lantern() { return b(g.r("torch").is(Blocks.SOUL_TORCH) ? Blocks.SOUL_LANTERN : Blocks.LANTERN); }

    /** Tapis de passage usé au milieu du couloir (des trous par plaques, jamais une bande neuve). Pas dans les ruines : la mousse suffit. */
    private void runner(int[] s, int y0, Random r) {
        if ("ruins".equals(th) || r.nextInt(3) == 0) return;
        for (int u = s[2]; u <= s[3]; u++) {
            int x = X(s, u, 0), z = Z(s, u, 0);
            if (nearGate(s[0], x, z) || !g.empty(x, y0 + 1, z) || noise(x * 0.33, z * 0.33, 12) > 0.66) continue;
            g.set(x, y0 + 1, z, g.r("carpet"));
        }
    }

    /** Niche murale (1 de large, 2 de haut, 1 de profond) : bougies, crâne, jarre, lanterne ou cristal ; il faut du massif plein autour. */
    private boolean niche(int[] s, int u, int side, int y0, Random r) {
        for (int du = -1; du <= 1; du++) for (int y = y0 + 1; y <= y0 + 4; y++) if (!wall(X(s, u + du, side * 2), y, Z(s, u + du, side * 2))) return false;
        for (int y = y0 + 1; y <= y0 + 4; y++) if (g.empty(X(s, u, side * 3), y, Z(s, u, side * 3))) return false;
        int x = X(s, u, side * 2), z = Z(s, u, side * 2);
        g.set(x, y0 + 1, z, g.r("trim"));
        g.set(x, y0 + 3, z, null);
        g.set(x, y0 + 4, z, g.r("trim"));
        g.set(x, y0 + 2, z, switch (r.nextInt(5)) {
            case 0 -> b(Blocks.SKELETON_SKULL).setValue(SkullBlock.ROTATION, r.nextInt(16));
            case 1 -> b(Blocks.DECORATED_POT);
            case 2 -> "rift".equals(th) ? b(Blocks.AMETHYST_CLUSTER) : lantern();
            default -> b(Blocks.CANDLE).setValue(CandleBlock.CANDLES, 1 + r.nextInt(4)).setValue(CandleBlock.LIT, true);
        });
        return true;
    }

    /** Tenture du thème contre le mur, tournée vers le passage (2 blocs libres dessous). */
    private void tapestry(int[] s, int u, int side, int y0) {
        int x = X(s, u, side), z = Z(s, u, side);
        for (int y = y0 + 3; y <= y0 + 4; y++) if (!g.empty(x, y, z) || !wall(X(s, u, side * 2), y, Z(s, u, side * 2))) return;
        Direction f = s[1] == 1 ? (side > 0 ? Direction.NORTH : Direction.SOUTH) : (side > 0 ? Direction.WEST : Direction.EAST);
        g.attach.add(new FortressGen.Attach(x, y0 + 4, z, g.theme.wallBanner().setValue(WallBannerBlock.FACING, f), false));
    }

    /** Deux ou trois caisses contre un mur (la voie du milieu reste libre). */
    private void crates(int[] s, int u, int side, int y0, Random r) {
        BlockState[] pool = {b(Blocks.BARREL), b(Blocks.STRIPPED_SPRUCE_WOOD), b(Blocks.HAY_BLOCK)};
        for (int d = 0; d <= 1; d++) {
            int x = X(s, u - d, side), z = Z(s, u - d, side);
            if (!g.empty(x, y0 + 1, z) || !g.empty(x, y0 + 2, z) || nearFire(s[0], x, z, 4)) return;   // jamais devant un feu
            for (FortressGen.Attach t : g.attach) if (t.x() == x && t.z() == z && t.y() > y0 && t.y() <= y0 + 4) return;   // tenture au-dessus
            g.set(x, y0 + 1, z, pool[r.nextInt(d == 0 ? 1 : 3)]);
            if (d == 0 && r.nextBoolean()) g.set(x, y0 + 2, z, g.candles());
        }
    }

    /** Feux déjà posés dans les couloirs {étage, x, z}. */
    private final List<int[]> hearths = new ArrayList<>();

    /** Un feu à moins de {@code d} cases, au même étage ? */
    private boolean nearFire(int k, int x, int z, double d) {
        for (int[] h : hearths) if (h[0] == k && Math.hypot(h[1] - x, h[2] - z) < d) return true;
        return false;
    }

    /**
     * Alcôve creusée de 2 dans le massif (3 de large, 3 de haut) ; il faut du massif plein autour. Au fond : un feu une fois sur
     * deux (jamais deux feux à moins de 28 cases), sinon un autel votif, une réserve, des livres ou des jarres.
     */
    private boolean alcove(int[] s, int u, int side, int y0, Random r) {
        for (int du = -1; du <= 3; du++) for (int d = 2; d <= 4; d++) for (int y = y0; y <= y0 + 4; y++)
            if (g.empty(X(s, u + du, side * d), y, Z(s, u + du, side * d))) return false;
        for (int du = 0; du <= 2; du++) for (int d = 2; d <= 3; d++) {
            int x = X(s, u + du, side * d), z = Z(s, u + du, side * d);
            for (int y = y0 + 1; y <= y0 + 3; y++) g.set(x, y, z, null);
            g.set(x, y0, z, g.r("floor2"));
        }
        int cx = X(s, u + 1, side * 3), cz = Z(s, u + 1, side * 3), ax = X(s, u, side * 3), az = Z(s, u, side * 3), bx = X(s, u + 2, side * 3), bz = Z(s, u + 2, side * 3);
        int kind = r.nextInt(8);
        if (kind < 4 && !nearFire(s[0], cx, cz, 28)) {
            g.set(cx, y0, cz, g.ir("i_low"));   // foyer de pierre
            g.set(cx, y0 + 1, cz, t.fire());
            for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) for (int y = y0 + 1; y <= y0 + 4; y++) {   // ni glace ni neige autour
                BlockState c = g.get(cx + dx, y, cz + dz);
                if (c != null && FortressGen.cold(c)) g.set(cx + dx, y, cz + dz, c.is(Blocks.SNOW) ? null : g.inWall());
            }
            hearths.add(new int[]{s[0], cx, cz});
            return true;
        }
        Direction out = s[1] == 1 ? (side > 0 ? Direction.NORTH : Direction.SOUTH) : (side > 0 ? Direction.WEST : Direction.EAST);
        switch (kind % 4) {
            case 0 -> {   // autel votif : socle, crâne entre deux bougies
                for (int[] p : new int[][]{{ax, az}, {cx, cz}, {bx, bz}}) g.set(p[0], y0 + 1, p[1], g.r("trim"));
                g.set(cx, y0 + 2, cz, b(Blocks.SKELETON_SKULL).setValue(SkullBlock.ROTATION, switch (out) { case NORTH -> 8; case EAST -> 12; case WEST -> 4; default -> 0; }));
                g.set(ax, y0 + 2, az, g.candles());
                g.set(bx, y0 + 2, bz, g.candles());
            }
            case 1 -> {   // réserve
                g.set(ax, y0 + 1, az, b(Blocks.BARREL));
                g.set(ax, y0 + 2, az, b(Blocks.BARREL));
                g.set(cx, y0 + 1, cz, b(Blocks.HAY_BLOCK));
                g.set(bx, y0 + 1, bz, b(Blocks.BARREL));
                g.set(bx, y0 + 2, bz, g.candles());
            }
            case 2 -> {   // coin lecture
                for (int[] p : new int[][]{{ax, az}, {bx, bz}}) { g.set(p[0], y0 + 1, p[1], b(Blocks.BOOKSHELF)); g.set(p[0], y0 + 2, p[1], b(Blocks.BOOKSHELF)); }
                g.set(cx, y0 + 1, cz, b(Blocks.LECTERN).setValue(net.minecraft.world.level.block.LecternBlock.FACING, out));
            }
            default -> {   // jarres
                g.set(ax, y0 + 1, az, b(Blocks.DECORATED_POT));
                g.set(bx, y0 + 1, bz, b(Blocks.DECORATED_POT));
                g.set(cx, y0 + 1, cz, g.r("trim"));
                g.set(cx, y0 + 2, cz, b(Blocks.DECORATED_POT));
            }
        }
        g.set(cx, y0 + 3, cz, lantern().setValue(LanternBlock.HANGING, true));
        return true;
    }

    /** Porte condamnée : ouverture de 2 × 3 dans le mur, fermée par des planches (ou des barreaux devant une niche sombre). */
    private boolean walledDoor(int[] s, int u, int side, int y0, Random r) {
        for (int du = 0; du <= 1; du++) for (int d = 2; d <= 4; d++) for (int y = y0 + 1; y <= y0 + 3; y++)
            if (g.empty(X(s, u + du, side * d), y, Z(s, u + du, side * d))) return false;
        boolean bars = r.nextBoolean();
        for (int du = 0; du <= 1; du++) for (int y = y0 + 1; y <= y0 + 3; y++) {
            int x = X(s, u + du, side * 2), z = Z(s, u + du, side * 2);
            if (bars) {
                g.set(x, y, z, b(Blocks.IRON_BARS));
                g.connectables.add(new int[]{x, y, z});
                g.set(X(s, u + du, side * 3), y, Z(s, u + du, side * 3), null);   // niche sombre derrière, fermée par le massif
            } else g.set(x, y, z, g.r("wood"));
        }
        return true;
    }

    /**
     * Brèche : seulement si le plafond est sous l'air libre (terrasse). Le plafond s'ouvre sur 2 à 4 blocs… fermés par des barreaux
     * (on voit le ciel, la neige entre, personne ne passe : la seule entrée reste la porte du bas).
     */
    private boolean breach(int[] s, int u, int y0, List<int[]> sources) {
        List<int[]> cells = new ArrayList<>();
        for (int du = 0; du <= 1; du++) for (int w = -1; w <= 0; w++) {
            int x = X(s, u + du, w), z = Z(s, u + du, w);
            if (g.empty(x, y0 + 5, z) || !g.empty(x, y0 + 6, z) || !g.empty(x, y0 + 7, z) || g.interior.contains(g.key(x, y0 + 6, z))) return false;
            cells.add(new int[]{x, z});
        }
        if (g.boss) return false;   // forteresse Boss : l'arène est juste au-dessus
        for (int[] c : cells) {
            g.set(c[0], y0 + 5, c[1], b(Blocks.IRON_BARS));
            g.connectables.add(new int[]{c[0], y0 + 5, c[1]});
        }
        sources.add(new int[]{s[0], X(s, u, 0), Z(s, u, 0)});
        return true;
    }

    /** Éboulement : tas de blocs du thème contre un mur (la voie du milieu reste libre). */
    private void rubble(int[] s, int u, int side, int y0, Random r) {
        BlockState[] pile = {g.inCrack(), g.r("wall2"), g.inWall()};
        for (int du = 0; du <= 3; du++) {
            int x = X(s, u + du, side), z = Z(s, u + du, side);
            if (!g.empty(x, y0 + 1, z)) continue;
            g.set(x, y0 + 1, z, pile[r.nextInt(pile.length)]);
            if (du >= 1 && du <= 2 && r.nextBoolean() && g.empty(x, y0 + 2, z)) g.set(x, y0 + 2, z, pile[r.nextInt(pile.length)]);
        }
    }

    /**
     * Accumulation près d'une source (brèche, meurtrière) : hauteur dH × (1 − d / dR) en couches. Au centre du passage 4 couches au plus
     * (0,5 bloc : on marche sans sauter), jusqu'à 7 contre les murs. Sans couches (sable, cendre, end stone) : petits tas contre les murs.
     */
    private void drift(int x, int y0, int z, int w, double near, double scale) {
        if (t.drift() == null || near <= 0) return;
        double h = t.dH() * near * scale + (noise(x * 0.4, z * 0.4, 3) - 0.5) * 0.6;
        int n = (int) Math.round(h * 8);
        if (n <= 0) return;
        if (t.layers()) {
            if (t.drift().is(Blocks.MOSS_CARPET)) { if (n >= 3) g.set(x, y0 + 1, z, t.drift()); return; }
            int max = w == 0 ? 4 : 7;
            g.set(x, y0 + 1, z, t.drift().setValue(SnowLayerBlock.LAYERS, Math.max(1, Math.min(max, n))));
        } else if (w != 0 && n >= 5) g.set(x, y0 + 1, z, t.drift());
    }

    /** Sol du thème : neige tassée, magma ponctuel, sable dans les coins et jarres, eau et mousse, end stone et barres de l'End. */
    private void floorWear(int x, int y0, int z, int w, Random r, boolean alongX) {
        double p = r.nextDouble();
        switch (th) {
            case "frost" -> { if (p < 0.10) g.set(x, y0, z, b(Blocks.SNOW_BLOCK)); }
            case "nether" -> { if (p < 0.05) g.set(x, y0, z, b(Blocks.MAGMA_BLOCK)); }
            case "desert" -> {
                if (w != 0 && p < 0.20) g.set(x, y0, z, b(Blocks.SAND));
                else if (w != 0 && p < 0.23 && g.empty(x, y0 + 1, z)) g.set(x, y0 + 1, z, b(Blocks.DECORATED_POT));
                else if (w != 0 && p < 0.25 && g.empty(x, y0 + 1, z)) { g.set(x, y0, z, b(Blocks.SAND)); g.set(x, y0 + 1, z, b(Blocks.DEAD_BUSH)); }
            }
            case "ruins" -> {
                if (p < 0.03 && w == 0) g.set(x, y0, z, b(Blocks.WATER));   // eau peu profonde (1 bloc dans le sol, contenue)
                else if (p < 0.18 && g.empty(x, y0 + 1, z)) g.set(x, y0 + 1, z, b(Blocks.MOSS_CARPET));
                else if (p < 0.20 && w != 0 && g.empty(x, y0 + 1, z)) g.set(x, y0 + 1, z, b(Blocks.BROWN_MUSHROOM));
                else if (p < 0.26 && w != 0) {   // lichen lumineux sur le mur
                    int wx = x + (alongX ? 0 : w), wz = z + (alongX ? w : 0);
                    Direction face = alongX ? (w > 0 ? Direction.SOUTH : Direction.NORTH) : (w > 0 ? Direction.EAST : Direction.WEST);
                    int y = y0 + 1 + r.nextInt(3);
                    if (!g.empty(wx, y, wz) && g.empty(x, y, z))
                        g.set(x, y, z, b(Blocks.GLOW_LICHEN).setValue(MultifaceBlock.getFaceProperty(face), true));
                }
            }
            case "rift" -> {
                if (w != 0 && p < 0.05 && g.empty(x, y0 + 1, z)) g.set(x, y0 + 1, z, b(Blocks.END_STONE));
                else if (w != 0 && p < 0.07 && g.empty(x, y0 + 1, z)) g.set(x, y0 + 1, z, b(Blocks.END_ROD));
            }
            default -> { }
        }
    }

    // ─── Usure des façades (fiche §6, §10.4) ───

    /**
     * Couche sur CHAQUE rebord exposé vers le haut (appuis, cordons, corniches, contreforts, toits), pas seulement le dessus des
     * colonnes : givre neige (88 %), nether cendre (20 %), ruines tapis de mousse (20 %) ; désert : sable au pied des murs (pas de
     * couche de sable en 1.20.1). Pendants sous les corniches et les toits : stalactites (givre 19 %), lianes (ruines 20 %), chaînes
     * (nether, néant 5 %). Veines dans les murs bas exposés. Seulement sur les blocs d'habillage (jamais la montagne, jamais les
     * terrasses praticables, jamais à l'intérieur).
     */
    void weather(int x0, int x1, int z0, int z1) {
        Random r = new Random(seed ^ 0x3EA7E5L);
        int G = FortressGen.G;
        BlockState drip = b(Blocks.POINTED_DRIPSTONE).setValue(PointedDripstoneBlock.TIP_DIRECTION, Direction.DOWN).setValue(PointedDripstoneBlock.THICKNESS, DripstoneThickness.TIP);
        boolean frost = "frost".equals(th), ruins = "ruins".equals(th), nether = "nether".equals(th), rift = "rift".equals(th), desert = "desert".equals(th);
        BlockState layer = frost ? null : nether ? b(Blocks.GRAY_CARPET) : ruins ? b(Blocks.MOSS_CARPET) : null;
        double layerP = frost ? 0.88 : nether || ruins ? 0.20 : 0;
        double hangP = frost ? 0.19 : ruins ? 0.20 : nether || rift ? 0.05 : 0;
        var eg = net.minecraft.world.level.EmptyBlockGetter.INSTANCE;
        var zero = net.minecraft.core.BlockPos.ZERO;
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++)
                for (int y = G - 1; y < g.sizeY - 2; y++) {
                    BlockState s = g.get(x, y, z);
                    if (s == null || !g.facadeBlock(s)) continue;
                    // rebord exposé vers le haut
                    if (layerP > 0 && g.empty(x, y + 1, z) && g.outside(x, y + 1, z) && s.isFaceSturdy(eg, zero, Direction.UP) && r.nextDouble() < layerP)
                        g.set(x, y + 1, z, frost ? b(Blocks.SNOW).setValue(SnowLayerBlock.LAYERS, r.nextDouble() < 0.6 ? 1 : 2) : layer);
                    // pendant sous un rebord (2 blocs libres dessous, à l'extérieur)
                    if (hangP > 0 && y > G + 2 && g.empty(x, y - 1, z) && g.empty(x, y - 2, z) && g.outside(x, y - 1, z)
                            && s.isFaceSturdy(eg, zero, Direction.DOWN) && r.nextDouble() < hangP) {
                        if (frost) g.set(x, y - 1, z, drip);
                        else if (ruins) {
                            g.set(x, y - 1, z, b(Blocks.VINE).setValue(VineBlock.UP, true));
                            if (r.nextBoolean() && g.empty(x, y - 3, z)) g.set(x, y - 2, z, b(Blocks.VINE).setValue(VineBlock.UP, true));
                        } else g.set(x, y - 1, z, b(Blocks.CHAIN));
                    }
                    // veines dans les murs bas exposés à l'air libre
                    if (y <= G + 4 && g.faceWall(s) && exposed(x, y, z) && noise(x * 0.3 + y * 0.4, z * 0.3, 4) > 0.74) g.set(x, y, z, t.vein());
                    // désert : sable au pied des murs
                    if (desert && y == G && g.faceWall(s))
                        for (int[] o : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                            int ax = x + o[0], az = z + o[1];
                            if (g.empty(ax, G, az) && g.outside(ax, G, az) && !g.empty(ax, G - 1, az) && r.nextDouble() < 0.35)
                                g.set(ax, G - 1, az, b(Blocks.SAND));
                        }
                }
    }

    private boolean exposed(int x, int y, int z) {
        for (int[] o : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}})
            if (g.empty(x + o[0], y, z + o[1]) && g.outside(x + o[0], y, z + o[1])) return true;
        return false;
    }
}
