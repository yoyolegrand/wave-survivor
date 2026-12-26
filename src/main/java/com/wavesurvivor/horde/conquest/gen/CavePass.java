package com.wavesurvivor.horde.conquest.gen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DripstoneThickness;
import net.minecraft.world.level.block.state.properties.RailShape;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * 2.4 — GROTTES SECRÈTES : environ 1 forteresse de montagne sur 3 (jamais la première ni un château de Boss). Un mur fissuré du
 * rez-de-chaussée cache un passage vers une grande grotte dans le creux de la montagne. Quatre sortes : mine abandonnée (minerais à
 * miner), grotte forestière (source qui soigne, miel), forge oubliée (équipement remis à neuf) et lac souterrain (coffre au fond).
 * Repère local : u = distance depuis le mur vers la montagne, w = décalage de côté ; sol à G, pieds à G + 1. Tirages dérivés : le plan
 * de la forteresse ne change pas. Règles en jeu : {@code ConquestCave}.
 */
final class CavePass {

    enum Kind { MINE, FOREST, FORGE, LAKE }

    private static final int G = FortressGen.G, F = G + 1, H = 8;

    private final FortressGen g;
    private final Random r;
    private final long seed;
    private final String theme;
    private Kind kind;
    /** Mur fissuré, direction de la montagne et direction de côté. */
    private int wx, wz, ox, oz, px, pz;
    /** Fin du massif de la forteresse et centre de la grotte, en u. */
    private int edge, u0;
    /** Décalage de la grotte par rapport au passage. */
    private int w0;
    private double[][] lobes;
    /** Colonnes de la grotte : clé → {x, z, hauteur libre, profondeur d'eau}. */
    private final Map<Long, int[]> cols = new HashMap<>();
    private final Set<Long> inside = new HashSet<>(), used = new HashSet<>();

    CavePass(FortressGen g, long seed) {
        this.g = g;
        this.seed = seed ^ 0xCA7E5EEDL;
        this.r = new Random(this.seed);
        this.theme = g.theme.id;
    }

    /** Dans l'axe de la grotte. */
    private int X(int u, int w) { return TX(u, w + w0); }

    private int Z(int u, int w) { return TZ(u, w + w0); }

    /** Dans l'axe du passage. */
    private int TX(int u, int w) { return wx + ox * u + px * w; }

    private int TZ(int u, int w) { return wz + oz * u + pz * w; }

    private static long k3(int x, int y, int z) { return BlockPos.asLong(x, y, z); }

    void run() {
        boolean draw = r.nextInt(3) == 0;
        Kind[] all = "nether".equals(theme) ? new Kind[]{Kind.MINE, Kind.FOREST, Kind.FORGE} : Kind.values();   // pas de lac d'eau au Nether
        kind = all[r.nextInt(all.length)];
        String force = FortressGen.forceCave;
        if (force != null) for (Kind k : Kind.values()) if (k.name().equalsIgnoreCase(force)) { kind = k; draw = true; }
        if (!draw || !place()) return;
        carve();
        switch (kind) {
            case MINE -> mine();
            case FOREST -> forest();
            case FORGE -> forge();
            case LAKE -> lake();
        }
        finish();
    }

    // ─── Place ───

    private boolean place() { return place(false, false) || place(true, false) || place(true, true); }

    /** {@code clear} : aucun pan de mur libre, on dégage un peu de décor devant ; {@code any} : toutes les salles sauf celles qui ont un rôle au mur. */
    private boolean place(boolean clear, boolean any) {
        List<FortressGen.Room> cand = new ArrayList<>();
        for (FortressGen.Room rm : g.rooms)
            if (rm.k == 0 && (rm.kind == FortressGen.Kind.COMBAT || rm.kind == FortressGen.Kind.GALLERY || rm.kind == FortressGen.Kind.CHEST || any && extra(rm.kind))) cand.add(rm);
        Collections.shuffle(cand, r);
        for (FortressGen.Room rm : cand) {
            List<int[]> sides = new ArrayList<>(List.of(new int[]{0, -1}, new int[]{-1, 0}, new int[]{1, 0}));   // la façade est au sud
            Collections.shuffle(sides, r);
            for (int[] o : sides) {
                ox = o[0]; oz = o[1]; px = Math.abs(oz); pz = Math.abs(ox);
                List<Integer> ts = new ArrayList<>();
                for (int t = (ox == 0 ? rm.a0() : rm.b0()) + 2; t <= (ox == 0 ? rm.a1() : rm.b1()) - 2; t++) ts.add(t);
                Collections.shuffle(ts, r);
                for (int t : ts) {
                    wx = ox == 0 ? t : ox < 0 ? rm.a0() - 1 : rm.a1() + 1;
                    wz = ox == 0 ? rm.b0() - 1 : t;
                    if (!wallFits(clear)) continue;
                    for (int k = 0; k < 14; k++) if (caveFits()) {
                        if (clear) clearFront();
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Salles de réserve pour les petites forteresses. */
    private static boolean extra(FortressGen.Kind k) {
        return switch (k.name()) {
            case "ENTRANCE", "ELITE", "PRISONER", "ALTAR" -> true;   // pas l'escalier : on casserait des marches
            default -> false;
        };
    }

    /** Massif plein du mur jusqu'au bord de la forteresse, devant libre côté salle. */
    private boolean wallFits(boolean clear) {
        w0 = 0;
        int[] fp = g.floorFootprint(0);
        edge = ox > 0 ? fp[1] - wx : ox < 0 ? wx - fp[0] : wz - fp[2];
        if (edge < 0 || edge > 26) return false;
        for (int u = 0; u <= edge; u++)
            for (int w = -3; w <= 3; w++)
                for (int y = G; y <= G + 5; y++) {
                    int x = X(u, w), z = Z(u, w);
                    if (!g.in(x, y, z) || g.fluid(x, y, z)) return false;
                    if (Math.abs(w) <= 2 && g.empty(x, y, z)) return false;
                }
        for (int u = -2; u <= -1; u++)
            for (int w = -1; w <= 1; w++) {
                int x = X(u, w), z = Z(u, w);
                if (g.empty(x, G, z)) return false;
                for (int y = F; y <= F + 2; y++) if (!g.empty(x, y, z) && !(clear && light(g.getAny(x, y, z)))) return false;
            }
        for (FortressGen.Attach a : g.attach) {
            int du = (a.x() - wx) * ox + (a.z() - wz) * oz, dw = (a.x() - wx) * px + (a.z() - wz) * pz;
            if (du >= -2 && du <= edge && Math.abs(dw) <= 2 && a.y() >= G && a.y() <= G + 4 && !(clear && du < 0 && light(a.state()))) return false;
        }
        return true;
    }

    /** Décor sans importance : ni coffre, ni feu, ni liquide, ni mécanisme. */
    private static boolean light(BlockState s) {
        return s.getFluidState().isEmpty() && !(s.getBlock() instanceof EntityBlock) && !s.is(Blocks.IRON_BARS) && !(s.getBlock() instanceof BasePressurePlateBlock) && !s.is(Blocks.LADDER);
    }

    private boolean front(int x, int y, int z) {
        int du = (x - wx) * ox + (z - wz) * oz, dw = (x - wx) * px + (z - wz) * pz;
        return du >= -2 && du <= -1 && Math.abs(dw) <= 1 && y >= F && y <= F + 2;
    }

    private void clearFront() {
        for (int u = -2; u <= -1; u++) for (int w = -1; w <= 1; w++) for (int y = F; y <= F + 2; y++) g.put(TX(u, w), y, TZ(u, w), null);
        g.attach.removeIf(a -> front(a.x(), a.y(), a.z()) || front(a.x(), a.y() - 1, a.z()) && a.y() == F + 3);
        g.connectables.removeIf(c -> front(c[0], c[1], c[2]));
    }

    /** Tire une forme (2 ou 3 bosses) et vérifie qu'elle tient sous la montagne, dans du vide. */
    private boolean caveFits() {
        double R = 8.5 + r.nextDouble() * 1.5;
        u0 = edge + 4 + (int) Math.ceil(R) + 3 * r.nextInt(5);   // passage plus ou moins long, grotte plus ou moins décalée
        w0 = r.nextInt(11) - 5;
        int s = r.nextBoolean() ? 1 : -1;
        lobes = new double[][]{{u0, 0, R}, {u0 + r.nextInt(5) - 1, 7 * s, 5.5 + r.nextDouble()}, {u0 + 1 + r.nextInt(4), -6 * s, 4.5 + r.nextDouble() * 1.5}};
        cols.clear();
        MountainShaper m = g.mountainShaper;
        int high = 0;
        for (int u = edge + 3; u <= u0 + 13; u++)
            for (int w = -14; w <= 14; w++) {
                int x = X(u, w), z = Z(u, w);
                double e = shape(u, w, x, z);
                if (e <= 0) continue;
                int h = Math.min(H, 3 + (int) Math.round((H - 3) * Math.sqrt(e) + (IslandShaper.noise(x * 0.35, z * 0.35, seed + 3) - 0.5) * 2)), d = 0;
                if (kind == Kind.LAKE && u > u0 - R + 3.5) {
                    double q = 1 - Math.hypot(u - u0 - 1, w) / (R - 2) + (IslandShaper.noise(x * 0.3, z * 0.3, seed + 4) - 0.5) * 0.25;
                    if (q > 0) d = Math.min(5, 1 + (int) (q * 7));
                }
                if (m.depth(x, z) < d + 5) return false;
                for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) h = Math.min(h, m.top(x + dx, z + dz) - 3);
                if (h < 3) return false;
                if (h >= 6) high++;
                for (int y = F; y <= G + h + 1; y++) if (!g.emptyAny(x, y, z)) return false;
                cols.put(FortressGen.xz(x, z), new int[]{x, z, h, d});
            }
        for (int u = edge + 1; u <= mouth(); u++)
            for (int w = -2; w <= 2; w++) if (m.top(TX(u, w), TZ(u, w)) < 7) return false;
        return cols.size() > 180 && high > 70;
    }

    /** Fin du passage : là où il débouche franchement dans la grotte. */
    private int mouth() {
        for (int u = edge + 3; u < u0; u++) {
            boolean in = true;
            for (int w = -1; w <= 1; w++) if (!cols.containsKey(FortressGen.xz(TX(u, w), TZ(u, w)))) in = false;
            if (in) return u;
        }
        return u0;
    }

    /** &gt; 0 dans la grotte, 1 au centre d'une bosse ; contour irrégulier. */
    private double shape(int u, int w, int x, int z) {
        double b = -1;
        for (double[] l : lobes) b = Math.max(b, 1 - Math.pow(Math.hypot(u - l[0], w - l[1]) / l[2], 2));
        return b + (IslandShaper.noise(x * 0.28, z * 0.28, seed + 1) - 0.5) * 0.35;
    }

    // ─── Creusement ───

    private void dig(int x, int y, int z) { inside.add(k3(x, y, z)); }

    private void carve() {
        for (int[] c : cols.values()) {
            for (int y = G - c[3] + 1; y <= G + c[2]; y++) dig(c[0], y, c[1]);   // l'eau du lac descend sous le sol
        }
        for (int u = 1, end = mouth(); u <= end; u++)
            for (int w = -1; w <= 1; w++)
                for (int y = F; y <= F + (u <= 2 ? 3 : 2); y++) dig(TX(u, w), y, TZ(u, w));
        if (kind == Kind.MINE) for (int u : frames())
            for (int w = -2; w <= 2; w++) for (int y = F; y <= F + 3; y++) dig(TX(u, w), y, TZ(u, w));
        for (long k : inside) g.put(BlockPos.getX(k), BlockPos.getY(k), BlockPos.getZ(k), null);
        for (long k : inside) {
            int cx = BlockPos.getX(k), cy = BlockPos.getY(k), cz = BlockPos.getZ(k);
            for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
                int x = cx + dx, y = cy + dy, z = cz + dz;
                if (inside.contains(k3(x, y, z))) continue;
                BlockState s = g.getAny(x, y, z);
                if (s == null || y == G && dy == -1 || s.getBlock() instanceof FallingBlock) g.put(x, y, z, rock(x, y, z));
            }
        }
        // Mur fissuré, comme celui des salles secrètes
        for (int w = -1; w <= 1; w++) for (int y = F; y <= F + 3; y++) g.put(TX(0, w), y, TZ(0, w), g.inCrack());
        g.crackedWalls.add(new int[]{wx, F, wz});
    }

    private BlockState rock(int x, int y, int z) {
        double v = IslandShaper.noise(x * 0.22 + y * 0.17, z * 0.22 - y * 0.11, seed + 2);
        BlockState[] p = switch (theme) {
            case "frost" -> new BlockState[]{b(Blocks.STONE), b(Blocks.DEEPSLATE), b(Blocks.PACKED_ICE)};
            case "nether" -> new BlockState[]{b(Blocks.BLACKSTONE), b(Blocks.BASALT), b(Blocks.NETHERRACK)};
            case "desert" -> new BlockState[]{b(Blocks.SANDSTONE), b(Blocks.TERRACOTTA), b(Blocks.SMOOTH_SANDSTONE)};
            case "rift" -> new BlockState[]{b(Blocks.END_STONE), b(Blocks.OBSIDIAN), b(Blocks.CRYING_OBSIDIAN)};
            case "ruins" -> new BlockState[]{b(Blocks.STONE), b(Blocks.MOSSY_COBBLESTONE), b(Blocks.TUFF)};
            default -> new BlockState[]{b(Blocks.STONE), b(Blocks.ANDESITE), b(Blocks.TUFF)};
        };
        return v < 0.55 ? p[0] : v < 0.78 ? p[1] : p[2];
    }

    private static BlockState b(Block k) { return k.defaultBlockState(); }

    // ─── Outils de décor ───

    /** Case d'air de la grotte où rien n'est encore posé. */
    private boolean free(int x, int y, int z) {
        long k = k3(x, y, z);
        return inside.contains(k) && !used.contains(k) && g.emptyAny(x, y, z);
    }

    /** Bloc plein (fait partie du décor). */
    private void full(int x, int y, int z, BlockState s) {
        if (!free(x, y, z)) return;
        g.put(x, y, z, s);
        used.add(k3(x, y, z));
    }

    /** Objet accroché ou fragile : posé après les blocs pleins. */
    private boolean hang(int x, int y, int z, BlockState s) {
        if (!free(x, y, z)) return false;
        g.attach.add(new FortressGen.Attach(x, y, z, s, false));
        used.add(k3(x, y, z));
        return true;
    }

    private int[] col(int u, int w) { return cols.get(FortressGen.xz(X(u, w), Z(u, w))); }

    private int u(int[] c) { return (c[0] - wx) * ox + (c[1] - wz) * oz; }

    private int w(int[] c) { return (c[0] - wx) * px + (c[1] - wz) * pz - w0; }

    /** Allée du passage au centre : jamais encombrée. */
    private boolean path(int[] c) { return u(c) <= u0 && (Math.abs(w(c) + w0) <= 1 || u(c) >= u0 - 3 && w(c) * Math.signum(-w0) >= 0 && Math.abs(w(c)) <= Math.abs(w0)); }

    private boolean solid(int x, int y, int z) {
        BlockState s = g.getAny(x, y, z);
        return s != null && s.isSolid() && !inside.contains(k3(x, y, z));
    }

    private boolean nearWall(int[] c) {
        for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) if (!cols.containsKey(FortressGen.xz(c[0] + d[0], c[1] + d[1]))) return true;
        return false;
    }

    private List<int[]> shuffled() {
        List<int[]> l = new ArrayList<>(cols.values());
        l.sort((a, c) -> a[0] != c[0] ? Integer.compare(a[0], c[0]) : Integer.compare(a[1], c[1]));   // ordre stable : même graine, même grotte
        Collections.shuffle(l, r);
        return l;
    }

    private Direction back() { return Direction.fromDelta(-ox, 0, -oz); }

    private Direction side(int s) { return Direction.fromDelta(px * s, 0, pz * s); }

    /** Coffre au sol, le plus au fond possible, tourné vers l'entrée. */
    private void chest() {
        int[] best = null;
        for (int[] c : cols.values())
            if (c[3] == 0 && Math.abs(w(c)) <= 4 && free(c[0], F, c[1]) && free(c[0], F + 1, c[1]) && free(c[0] - ox, F, c[1] - oz)
                    && (best == null || u(c) * 4 - Math.abs(w(c)) > u(best) * 4 - Math.abs(w(best)) || u(c) * 4 - Math.abs(w(c)) == u(best) * 4 - Math.abs(w(best)) && w(c) > w(best))) best = c;
        if (best == null) return;
        hang(best[0], F, best[1], b(Blocks.CHEST).setValue(ChestBlock.FACING, back()));
        used.add(k3(best[0] - ox, F, best[1] - oz));   // on peut s'en approcher
        g.caveChest = new int[]{best[0], F, best[1]};
    }

    /** Stalactites et petites colonnes au pied des parois. */
    private void drips(int count) {
        boolean basalt = "nether".equals(theme) || "rift".equals(theme);
        int n = 0;
        for (int[] c : shuffled()) {
            if (n >= count) break;
            int top = G + c[2];
            if (c[2] < 5 || !solid(c[0], top + 1, c[1]) || !free(c[0], top, c[1])) continue;
            n++;
            if (basalt) { full(c[0], top, c[1], rock(c[0], top + 1, c[1])); continue; }
            boolean two = c[2] >= 6 && r.nextBoolean();
            hang(c[0], top, c[1], drip(Direction.DOWN, two ? DripstoneThickness.FRUSTUM : DripstoneThickness.TIP));
            if (two) hang(c[0], top - 1, c[1], drip(Direction.DOWN, DripstoneThickness.TIP));
        }
        if (basalt) return;
        n = 0;
        for (int[] c : shuffled()) {
            if (n >= count / 3) break;
            if (c[3] > 0 || !nearWall(c) || Math.abs(w(c)) < 4) continue;
            if (hang(c[0], F, c[1], drip(Direction.UP, DripstoneThickness.TIP))) n++;
        }
    }

    private static BlockState drip(Direction d, DripstoneThickness t) {
        return b(Blocks.POINTED_DRIPSTONE).setValue(PointedDripstoneBlock.TIP_DIRECTION, d).setValue(PointedDripstoneBlock.THICKNESS, t);
    }

    /** Lichen lumineux sur les parois. */
    private void lichen(int count) {
        int n = 0;
        for (int[] c : shuffled()) {
            if (n >= count) break;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                int y = F + 1 + r.nextInt(3);
                if (solid(c[0] + d.getStepX(), y, c[1] + d.getStepZ()) && free(c[0], y, c[1])) {
                    hang(c[0], y, c[1], b(Blocks.GLOW_LICHEN).setValue(MultifaceBlock.getFaceProperty(d), true));
                    n++;
                    break;
                }
            }
        }
    }

    // ─── Mine abandonnée ───

    private List<Integer> frames() {
        List<Integer> l = new ArrayList<>();
        for (int u = 4; u <= u0 - (int) lobes[0][2]; u += 4) l.add(u);
        return l;
    }

    private BlockState log() {
        return switch (theme) {
            case "frost" -> b(Blocks.SPRUCE_LOG);
            case "nether" -> b(Blocks.CRIMSON_STEM);
            case "desert" -> b(Blocks.ACACIA_LOG);
            case "rift" -> b(Blocks.WARPED_STEM);
            case "ruins" -> b(Blocks.DARK_OAK_LOG);
            default -> b(Blocks.OAK_LOG);
        };
    }

    private BlockState plank() {
        return switch (theme) {
            case "frost" -> b(Blocks.SPRUCE_PLANKS);
            case "nether" -> b(Blocks.CRIMSON_PLANKS);
            case "desert" -> b(Blocks.ACACIA_PLANKS);
            case "rift" -> b(Blocks.WARPED_PLANKS);
            case "ruins" -> b(Blocks.DARK_OAK_PLANKS);
            default -> b(Blocks.OAK_PLANKS);
        };
    }

    private BlockState beam() { return log().setValue(RotatedPillarBlock.AXIS, ox == 0 ? Direction.Axis.X : Direction.Axis.Z); }

    private void mine() {
        BlockState lantern = b(Blocks.LANTERN).setValue(LanternBlock.HANGING, true);
        int i = 0;
        for (int u : frames()) {
            for (int s = -2; s <= 2; s += 4) for (int y = F; y <= F + 2; y++) full(TX(u, s), y, TZ(u, s), log());
            for (int w = -2; w <= 2; w++) full(TX(u, w), F + 3, TZ(u, w), beam());
            if (i++ % 2 == 0) hang(TX(u, 1), F + 2, TZ(u, 1), lantern);
        }
        // Portiques dans la salle : poteaux jusqu'au plafond, poutre et lanternes
        for (int u : new int[]{u0 - 4, u0 + 1, u0 + 6}) {
            int[] a = col(u, -4), c = col(u, 4);
            if (a == null || c == null || a[2] < 4 || c[2] < 4 || path(a) || path(c)) continue;
            for (int s = -4; s <= 4; s += 8) for (int y = F; y <= G + col(u, s)[2]; y++) full(X(u, s), y, Z(u, s), log());
            for (int w = -3; w <= 3; w++) full(X(u, w), F + 3, Z(u, w), beam());
            hang(X(u, -2), F + 2, Z(u, -2), lantern);
            hang(X(u, 2), F + 2, Z(u, 2), lantern);
        }
        // Rails usés au milieu
        RailShape rs = ox == 0 ? RailShape.NORTH_SOUTH : RailShape.EAST_WEST;
        for (int u = 3; u <= u0 + (int) lobes[0][2] - 4; u++)
            if (r.nextInt(100) < 85) hang(TX(u, 0), F, TZ(u, 0), b(Blocks.RAIL).setValue(RailBlock.SHAPE, rs));
        // Tonneau de pioches à l'entrée de la salle
        for (int u = u0 - (int) lobes[0][2] + 2; u <= u0 && g.caveBarrel == null; u++)
            for (int w : new int[]{2, -2, 3, -3})
                if (g.caveBarrel == null && col(u, w) != null && hang(X(u, w), F, Z(u, w), b(Blocks.BARREL).setValue(BarrelBlock.FACING, Direction.UP)))
                    g.caveBarrel = new int[]{X(u, w), F, Z(u, w)};
        chest();
        ores();
        // Tas de déblais, planches et toiles
        int n = 0;
        for (int[] c : shuffled()) {
            if (n >= 16) break;
            if (path(c) || Math.abs(w(c)) < 3 || c[2] < 3) continue;
            n++;
            if (n <= 9) {
                full(c[0], F, c[1], n % 3 == 0 ? plank() : b("nether".equals(theme) ? Blocks.BLACKSTONE : Blocks.COBBLESTONE));
                if (n % 4 == 0) full(c[0], F + 1, c[1], b(Blocks.COBBLESTONE_SLAB));
            } else if (solid(c[0], G + c[2] + 1, c[1])) hang(c[0], G + c[2], c[1], b(Blocks.COBWEB));
        }
        drips(8);
    }

    /** Veines visibles dans les parois : 5 ou 6 veines de 2 ou 3 blocs, 14 au plus. */
    private void ores() {
        boolean deep = "nether".equals(theme) || "rift".equals(theme) || "frost".equals(theme);
        BlockState iron = b(deep ? Blocks.DEEPSLATE_IRON_ORE : Blocks.IRON_ORE), gold = b("nether".equals(theme) ? Blocks.NETHER_GOLD_ORE : deep ? Blocks.DEEPSLATE_GOLD_ORE : Blocks.GOLD_ORE),
                emerald = b(deep ? Blocks.DEEPSLATE_EMERALD_ORE : Blocks.EMERALD_ORE), diamond = b(deep ? Blocks.DEEPSLATE_DIAMOND_ORE : Blocks.DIAMOND_ORE);
        BlockState[] veins = {iron, gold, emerald, diamond, iron, gold};
        int v = 0;
        List<int[]> starts = new ArrayList<>();
        for (int[] c : shuffled()) {
            if (v >= veins.length || g.caveOres.size() >= 14) break;
            if (!nearWall(c)) continue;
            boolean close = false;
            for (int[] s : starts) if (Math.abs(s[0] - c[0]) + Math.abs(s[1] - c[1]) < 6) close = true;
            if (close) continue;
            int size = veins[v] == diamond ? 2 : 3, put = 0;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                if (put > 0) break;
                int x = c[0] + d.getStepX(), z = c[1] + d.getStepZ(), sx = d.getStepZ(), sz = d.getStepX();
                for (int[] q : new int[][]{{0, F + 1}, {0, F}, {1, F + 1}, {-1, F + 1}, {0, F + 2}}) {
                    int vx = x + sx * q[0], vz = z + sz * q[0];
                    if (put >= size || g.caveOres.size() >= 14 || !solid(vx, q[1], vz)
                            || !free(vx - d.getStepX(), q[1], vz - d.getStepZ())) continue;   // jamais caché derrière autre chose
                    g.put(vx, q[1], vz, veins[v]);
                    g.caveOres.add(new int[]{vx, q[1], vz});
                    put++;
                }
            }
            if (put > 0) { v++; starts.add(c); }
        }
    }

    // ─── Grotte forestière ───

    private void forest() {
        boolean nether = "nether".equals(theme), rift = "rift".equals(theme), odd = nether || rift;
        BlockState grass = b(nether ? Blocks.CRIMSON_NYLIUM : rift ? Blocks.WARPED_NYLIUM : Blocks.GRASS_BLOCK), moss = b(nether ? Blocks.NETHER_WART_BLOCK : rift ? Blocks.WARPED_WART_BLOCK : Blocks.MOSS_BLOCK);
        BlockState trunk = b(nether ? Blocks.CRIMSON_STEM : rift ? Blocks.WARPED_STEM : "frost".equals(theme) ? Blocks.SPRUCE_LOG : "desert".equals(theme) ? Blocks.ACACIA_LOG : Blocks.OAK_LOG);
        BlockState leaf = b(nether ? Blocks.NETHER_WART_BLOCK : rift ? Blocks.WARPED_WART_BLOCK : "frost".equals(theme) ? Blocks.SPRUCE_LEAVES : "desert".equals(theme) ? Blocks.ACACIA_LEAVES : Blocks.OAK_LEAVES);
        if (leaf.hasProperty(LeavesBlock.PERSISTENT)) leaf = leaf.setValue(LeavesBlock.PERSISTENT, true);
        for (int[] c : cols.values()) g.put(c[0], G, c[1], IslandShaper.noise(c[0] * 0.25, c[1] * 0.25, seed + 6) < 0.45 ? moss : grass);
        // Source au centre : un bloc d'eau, lumière au fond
        for (int[] c : cols.values()) {
            double d = Math.hypot(u(c) - u0, w(c));
            if (d <= 2.4) {
                g.put(c[0], G - 1, c[1], d < 1.2 ? b(odd ? Blocks.SHROOMLIGHT : Blocks.SEA_LANTERN) : moss);
                g.put(c[0], G, c[1], b(Blocks.WATER));
                used.add(k3(c[0], F, c[1]));
            } else if (d <= 3.3 && r.nextInt(3) == 0 && !path(c)) full(c[0], F, c[1], b(odd ? Blocks.BLACKSTONE_SLAB : Blocks.MOSSY_COBBLESTONE_SLAB));
        }
        g.caveHeart = new int[]{X(u0, 0), G, Z(u0, 0)};
        chest();
        // Arbres
        List<int[]> trees = new ArrayList<>();
        for (int[] c : shuffled()) {
            if (trees.size() >= 4) break;
            if (c[2] < 6 || Math.hypot(u(c) - u0, w(c)) < 4.5 || u(c) < u0 + 2 && Math.abs(w(c) + w0) < 4 || !free(c[0], F, c[1])) continue;
            boolean close = false;
            for (int[] t : trees) if (Math.hypot(t[0] - c[0], t[1] - c[1]) < 4.5) close = true;
            if (close) continue;
            trees.add(c);
            int th = Math.min(6, c[2] - 1);
            for (int y = 0; y < th; y++) full(c[0], F + y, c[1], trunk);
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) for (int y = th - 2; y <= th + 1; y++) {
                double q = dx * dx + dz * dz + (y - th + 1) * (y - th + 1) * 1.6;
                if (q <= 4.6 && (q < 3 || r.nextInt(3) > 0) && y >= 3) full(c[0] + dx, F + y, c[1] + dz, odd && r.nextInt(12) == 0 ? b(Blocks.SHROOMLIGHT) : leaf);
            }
        }
        // Nid d'abeilles contre un tronc (miel à récolter)
        for (int[] t : trees) {
            if (g.caveNest != null) break;
            for (Direction d : Direction.Plane.HORIZONTAL)
                if (g.caveNest == null && free(t[0] + d.getStepX(), F + 1, t[1] + d.getStepZ()) && free(t[0] + 2 * d.getStepX(), F + 1, t[1] + 2 * d.getStepZ())
                        && hang(t[0] + d.getStepX(), F + 1, t[1] + d.getStepZ(), b(Blocks.BEE_NEST).setValue(BeehiveBlock.FACING, d).setValue(BeehiveBlock.HONEY_LEVEL, 5)))
                    g.caveNest = new int[]{t[0] + d.getStepX(), F + 1, t[1] + d.getStepZ()};
        }
        // Plafond : lumières, lianes à baies, fleurs à spores
        int n = 0;
        for (int[] c : shuffled()) {
            int top = G + c[2];
            if (n >= 38) break;
            if (c[2] < 4 || !solid(c[0], top + 1, c[1]) || !free(c[0], top, c[1])) continue;
            if (n < 14) g.put(c[0], top + 1, c[1], b(Blocks.SHROOMLIGHT));
            else if (n < 17 && !odd) hang(c[0], top, c[1], b(Blocks.SPORE_BLOSSOM));
            else {
                int len = 1 + r.nextInt(Math.max(1, Math.min(3, c[2] - 3)));
                for (int k = 0; k < len; k++) {
                    boolean tip = k == len - 1 || !free(c[0], top - k - 1, c[1]);
                    BlockState s = odd ? tip ? b(Blocks.WEEPING_VINES).setValue(GrowingPlantHeadBlock.AGE, 25) : b(Blocks.WEEPING_VINES_PLANT)
                            : (tip ? b(Blocks.CAVE_VINES).setValue(GrowingPlantHeadBlock.AGE, 25) : b(Blocks.CAVE_VINES_PLANT)).setValue(BlockStateProperties.BERRIES, r.nextInt(2) == 0);
                    hang(c[0], top - k, c[1], s);
                    if (tip) break;
                }
            }
            n++;
        }
        // Tapis de fleurs
        BlockState[] plants = nether ? new BlockState[]{b(Blocks.CRIMSON_ROOTS), b(Blocks.CRIMSON_ROOTS), b(Blocks.CRIMSON_FUNGUS)}
                : rift ? new BlockState[]{b(Blocks.WARPED_ROOTS), b(Blocks.NETHER_SPROUTS), b(Blocks.WARPED_FUNGUS)}
                : new BlockState[]{b(Blocks.GRASS), b(Blocks.GRASS), b(Blocks.FERN), b(Blocks.AZURE_BLUET), b(Blocks.POPPY), b(Blocks.DANDELION), b(Blocks.LILY_OF_THE_VALLEY), b(Blocks.PINK_TULIP),
                b(Blocks.AZALEA), b(Blocks.FLOWERING_AZALEA), b(Blocks.MOSS_CARPET)};
        for (int[] c : shuffled()) {
            if (r.nextInt(100) >= 48) continue;
            BlockState s = plants[r.nextInt(plants.length)], under = g.getAny(c[0], G, c[1]);
            if (path(c) && s.getBlock() instanceof AzaleaBlock || under == null || !under.is(grass.getBlock()) && !under.is(Blocks.MOSS_BLOCK)) continue;
            hang(c[0], F, c[1], s);
        }
    }

    // ─── Forge oubliée ───

    private void forge() {
        boolean dark = "nether".equals(theme) || "rift".equals(theme);
        BlockState tile = b(dark ? Blocks.POLISHED_BLACKSTONE_BRICKS : Blocks.DEEPSLATE_TILES), tile2 = b(dark ? Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS : Blocks.CRACKED_DEEPSLATE_TILES),
                brick = b(dark ? Blocks.POLISHED_BLACKSTONE_BRICKS : Blocks.DEEPSLATE_BRICKS), trim = b(dark ? Blocks.GILDED_BLACKSTONE : Blocks.POLISHED_DEEPSLATE);
        for (int[] c : cols.values()) {
            double d = Math.hypot(u(c) - u0, w(c));
            if (d <= 6.3 + r.nextDouble()) g.put(c[0], G, c[1], Math.abs(d - 4) < 0.5 ? trim : r.nextInt(5) == 0 ? tile2 : tile);
        }
        // Grand foyer au fond, cheminée jusqu'au plafond
        int fu = u0 + 4;
        for (int u = fu; u <= fu + 2; u++)
            for (int w = -2; w <= 2; w++) {
                int[] c = col(u, w);
                if (c == null) continue;
                for (int y = 0; y < c[2]; y++) {
                    if (y >= 3 && Math.abs(w) == 2) continue;
                    if (u == fu && w == 0 && y == 0) continue;
                    BlockState s = u == fu && y == 1 && Math.abs(w) <= 1 ? b(Blocks.MAGMA_BLOCK) : y == 2 && u == fu || y == 0 && Math.abs(w) == 2 ? trim : r.nextInt(6) == 0 ? tile2 : brick;
                    full(X(u, w), F + y, Z(u, w), s);
                }
            }
        hang(X(fu, 0), F, Z(fu, 0), b(Blocks.BLAST_FURNACE).setValue(BlastFurnaceBlock.FACING, back()).setValue(BlastFurnaceBlock.LIT, true));
        g.caveHeart = new int[]{X(fu, 0), F, Z(fu, 0)};
        // Deux bassins de lave de chaque côté du foyer, au ras du sol
        for (int s = -1; s <= 1; s += 2)
            for (int u = fu - 2; u <= fu + 1; u++)
                for (int w = 4; w <= 5; w++) {
                    boolean ok = true;
                    for (int du = -1; du <= 1; du++) for (int dw = -1; dw <= 1; dw++) if (col(u + du, (w + dw) * s) == null) ok = false;
                    if (!ok) continue;
                    int x = X(u, w * s), z = Z(u, w * s);
                    g.put(x, G - 1, z, brick);
                    g.put(x, G, z, b(Blocks.LAVA));
                    used.add(k3(x, F, z));
                }
        for (int s = -1; s <= 1; s += 2)   // rebord des bassins
            for (int u = fu - 3; u <= fu + 2; u++)
                for (int w = 3; w <= 6; w++) {
                    BlockState f = g.getAny(X(u, w * s), G, Z(u, w * s));
                    if (f != null && !f.is(Blocks.LAVA) && (w == 3 || w == 6 || u == fu - 3 || u == fu + 2)) g.put(X(u, w * s), G, Z(u, w * s), trim);
                }
        // Outils du forgeron
        hang(X(u0 - 1, -3), F, Z(u0 - 1, -3), b(Blocks.CHIPPED_ANVIL).setValue(AnvilBlock.FACING, back()));
        hang(X(u0 - 3, -4), F, Z(u0 - 3, -4), b(Blocks.GRINDSTONE).setValue(GrindstoneBlock.FACE, AttachFace.FLOOR).setValue(GrindstoneBlock.FACING, back()));
        full(X(u0 - 1, 3), F, Z(u0 - 1, 3), b(Blocks.SMITHING_TABLE));
        hang(X(u0 - 3, 4), F, Z(u0 - 3, 4), b(Blocks.WATER_CAULDRON).setValue(LayeredCauldronBlock.LEVEL, 3));
        used.add(k3(X(u0 + 3, 2), F, Z(u0 + 3, 2)));
        if (hang(X(u0 + 3, 3), F, Z(u0 + 3, 3), b(Blocks.CHEST).setValue(ChestBlock.FACING, back()))) g.caveChest = new int[]{X(u0 + 3, 3), F, Z(u0 + 3, 3)};
        else chest();
        // Lanternes au bout de chaînes, charbon et ferraille
        int n = 0;
        for (int[] c : shuffled()) {
            int top = G + c[2];
            if (n >= 8) break;
            if (c[2] < 5 || !solid(c[0], top + 1, c[1]) || !free(c[0], top, c[1]) || !free(c[0], top - 1, c[1])) continue;
            hang(c[0], top, c[1], b(Blocks.CHAIN));
            hang(c[0], top - 1, c[1], b(Blocks.LANTERN).setValue(LanternBlock.HANGING, true));
            n++;
        }
        n = 0;
        for (int[] c : shuffled()) {
            if (n >= 9) break;
            if (!nearWall(c) || Math.abs(w(c)) < 3) continue;
            BlockState f = g.getAny(c[0], G, c[1]);
            if (f == null || f.is(Blocks.LAVA)) continue;
            full(c[0], F, c[1], b(n % 3 == 0 ? Blocks.COAL_BLOCK : n % 3 == 1 ? Blocks.RAW_IRON_BLOCK : Blocks.IRON_BLOCK));
            n++;
        }
        drips(6);
    }

    // ─── Lac souterrain ───

    private void lake() {
        int[] deep = null;
        for (int[] c : cols.values()) {
            if (c[3] == 0) continue;
            for (int y = G; y > G - c[3]; y--) { g.put(c[0], y, c[1], b(Blocks.WATER)); used.add(k3(c[0], y, c[1])); }
            g.put(c[0], G - c[3], c[1], b(IslandShaper.noise(c[0] * 0.4, c[1] * 0.4, seed + 7) < 0.5 ? Blocks.CLAY : Blocks.PRISMARINE));
            used.add(k3(c[0], F, c[1]));
            double q = c[3] * 10 - Math.hypot(u(c) - u0 - 1, w(c)), best = deep == null ? -1 : deep[3] * 10 - Math.hypot(u(deep) - u0 - 1, w(deep));
            if (q > best) deep = c;
        }
        if (deep == null) { chest(); return; }
        int by = G - deep[3] + 1;
        g.attach.add(new FortressGen.Attach(deep[0], by, deep[1], b(Blocks.CHEST).setValue(ChestBlock.FACING, back()).setValue(BlockStateProperties.WATERLOGGED, true), false));
        g.caveChest = new int[]{deep[0], by, deep[1]};
        // Fond : lumières autour du coffre, herbes et concombres de mer
        int n = 0;
        for (int[] c : shuffled()) {
            if (c[3] < 2 || c == deep) continue;
            int y = G - c[3] + 1;
            double d = Math.hypot(c[0] - deep[0], c[1] - deep[1]);
            if (n < 7 && d >= 1 && d < 7) { g.put(c[0], G - c[3], c[1], b(Blocks.SEA_LANTERN)); n++; }
            else if (d > 1.5 && r.nextInt(100) < 45)
                g.attach.add(new FortressGen.Attach(c[0], y, c[1], r.nextInt(5) == 0 ? b(Blocks.SEA_PICKLE).setValue(SeaPickleBlock.PICKLES, 1 + r.nextInt(3)) : b(Blocks.SEAGRASS), false));
        }
        // Petit ponton
        int end = 0;
        for (int u = edge + 3; u <= u0 - 1; u++)
            for (int w = -1; w <= 1; w++) {
                int[] c = cols.get(FortressGen.xz(TX(u, w), TZ(u, w)));
                if (c == null || c[3] == 0 || u > u0 - 2) continue;
                g.put(c[0], G, c[1], plank());
                used.remove(k3(c[0], F, c[1]));
                end = Math.max(end, u);
            }
        if (end > 0) for (int s = -1; s <= 1; s += 2) {
            full(TX(end, s), F, TZ(end, s), b(Blocks.OAK_FENCE));
            hang(TX(end, s), F + 1, TZ(end, s), b(Blocks.LANTERN));
        }
        lichen(26);
        drips(22);
    }

    // ─── Fin ───

    private void finish() {
        if (kind != Kind.MINE) for (int u = 3; u <= u0 - (int) lobes[0][2]; u += 3) {   // lueurs dans le passage
            int s = u % 2 == 0 ? 1 : -1, y = F + 1 + r.nextInt(2);
            if (solid(TX(u, 2 * s), y, TZ(u, 2 * s))) hang(TX(u, s), y, TZ(u, s), b(Blocks.GLOW_LICHEN).setValue(MultifaceBlock.getFaceProperty(side(s)), true));
        }
        g.cave = kind.name().toLowerCase(java.util.Locale.ROOT);
        g.caveAt = new int[]{X(u0, 0), F, Z(u0, 0)};
        g.caveDoor = new int[]{wx, F, wz, -ox, -oz};
        for (int[] c : cols.values()) for (int y = G - c[3] + 1; y <= G + c[2]; y++) g.caveCells.add(k3(c[0], y, c[1]));
        for (int[] c : shuffled())   // apparition des monstres : au sec, loin de l'entrée, deux cases libres
            if (g.caveSpots.size() < 24 && c[3] == 0 && u(c) >= u0 - 3 && c[2] >= 3 && free(c[0], F, c[1]) && free(c[0], F + 1, c[1]) && !nearWall(c)) g.caveSpots.add(new int[]{c[0], F, c[1]});
    }
}
