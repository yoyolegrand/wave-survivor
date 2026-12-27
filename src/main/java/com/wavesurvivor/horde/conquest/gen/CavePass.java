package com.wavesurvivor.horde.conquest.gen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DripstoneThickness;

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

    static final int G = FortressGen.G, F = G + 1, H = 8;

    final FortressGen g;
    final Random r;
    final long seed;
    final String theme;
    private Kind kind;
    /** Mur fissuré, direction de la montagne et direction de côté. */
    int wx, wz, ox, oz, px, pz;
    /** Fin du massif de la forteresse et centre de la grotte, en u. */
    int edge, u0;
    /** Décalage de la grotte par rapport au passage. */
    int w0;
    double[][] lobes;
    /** Écart du passage en serpentin. */
    private int bendA;
    /** Décor de la grotte : zones réservées, creusement particulier, construction. */
    private CaveRoom deco;
    /** Cases {@code xz} qui restent plates et dégagées (allée, bassins, abords des grandes pièces du décor). */
    final Set<Long> flat = new HashSet<>();
    /** Cases de la salle seule (sans le passage). */
    final Set<Long> hall = new HashSet<>();
    /** Colonnes de la grotte : clé → {x, z, hauteur libre au-dessus de G, profondeur d'eau, relief du sol}. */
    final Map<Long, int[]> cols = new HashMap<>();
    final Set<Long> inside = new HashSet<>(), used = new HashSet<>();

    CavePass(FortressGen g, long seed) {
        this.g = g;
        this.seed = seed ^ 0xCA7E5EEDL;
        this.r = new Random(this.seed);
        this.theme = g.theme.id;
    }

    /** Dans l'axe de la grotte. */
    int X(int u, int w) { return wx + ox * u + px * (w + w0); }

    int Z(int u, int w) { return wz + oz * u + pz * (w + w0); }

    /** Dans l'axe du passage. */
    int TX(int u, int w) { w += bend(u); return wx + ox * u + px * w; }

    int TZ(int u, int w) { w += bend(u); return wz + oz * u + pz * w; }

    /** Le passage serpente entre la forteresse et la grotte ; droit dans le massif et dans la salle. */
    private int bend(int u) {
        double len = u0 - (lobes == null ? 0 : lobes[0][2]) - edge - 1;
        if (bendA == 0 || u <= edge + 1 || len < 4) return 0;
        return (int) Math.round(bendA * Math.sin(Math.PI * Math.min(1, (u - edge - 1) / len)));
    }

    static long k3(int x, int y, int z) { return BlockPos.asLong(x, y, z); }

    void run() {
        boolean draw = r.nextInt(3) == 0;
        Kind[] all = "nether".equals(theme) ? new Kind[]{Kind.MINE, Kind.FOREST, Kind.FORGE} : Kind.values();   // pas de lac d'eau au Nether
        kind = all[r.nextInt(all.length)];
        String force = FortressGen.forceCave;
        if (force != null) for (Kind k : Kind.values()) if (k.name().equalsIgnoreCase(force)) { kind = k; draw = true; }
        if (!draw || !place()) return;
        deco = switch (kind) {
            case MINE -> new CaveMine(this);
            case FOREST -> new CaveForest(this);
            case FORGE -> new CaveForge(this);
            case LAKE -> new CaveLake(this);
        };
        deco.plan();
        shell();
        deco.build();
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
        w0 = bendA = 0;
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
        int len = (int) (u0 - R) - edge - 1;
        bendA = (r.nextBoolean() ? 1 : -1) * Math.min(3, len / 3);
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
                cols.put(FortressGen.xz(x, z), new int[]{x, z, h, d, 0});
            }
        for (int u = edge + 1; u <= mouth(); u++)
            for (int w = -2; w <= 2; w++) if (m.top(TX(u, w), TZ(u, w)) < 7) return false;
        return cols.size() > 180 && high > 70;
    }

    /** Fin du passage : là où il débouche franchement dans la grotte. */
    int mouth() {
        for (int u = edge + 3; u < u0; u++) {
            boolean in = true;
            for (int w = -1; w <= 1; w++) if (!cols.containsKey(FortressGen.xz(TX(u, w), TZ(u, w)))) in = false;
            if (in) return u;
        }
        return u0;
    }

    /** &gt; 0 dans la grotte, 1 au centre d'une bosse ; contour irrégulier. */
    double shape(int u, int w, int x, int z) {
        double b = -1;
        for (double[] l : lobes) b = Math.max(b, 1 - Math.pow(Math.hypot(u - l[0], w - l[1]) / l[2], 2));
        return b + (IslandShaper.noise(x * 0.28, z * 0.28, seed + 1) - 0.5) * 0.35;
    }

    // ─── Creusement ───

    void dig(int x, int y, int z) { inside.add(k3(x, y, z)); }

    /** Vide les cases creusées, les entoure de roche et pose le mur fissuré. */
    private void line() {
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

    /** Roche des parois : couches ondulées, du plus sombre en bas au plus clair en haut, avec un léger mélange aux limites. */
    BlockState rock(int x, int y, int z) {
        BlockState[] p = switch (theme) {
            case "frost" -> new BlockState[]{b(Blocks.DEEPSLATE), b(Blocks.TUFF), b(Blocks.STONE), b(Blocks.ANDESITE), b(Blocks.STONE), b(Blocks.PACKED_ICE), b(Blocks.SNOW_BLOCK)};
            case "nether" -> new BlockState[]{b(Blocks.BLACKSTONE), b(Blocks.SMOOTH_BASALT), b(Blocks.BLACKSTONE), b(Blocks.SMOOTH_BASALT), b(Blocks.BLACKSTONE), b(Blocks.NETHERRACK), b(Blocks.NETHERRACK)};
            case "desert" -> new BlockState[]{b(Blocks.PACKED_MUD), b(Blocks.DRIPSTONE_BLOCK), b(Blocks.SMOOTH_SANDSTONE), b(Blocks.SANDSTONE), b(Blocks.SMOOTH_SANDSTONE), b(Blocks.SANDSTONE), b(Blocks.DRIPSTONE_BLOCK)};
            case "rift" -> new BlockState[]{b(Blocks.OBSIDIAN), b(Blocks.BLACKSTONE), b(Blocks.END_STONE), b(Blocks.END_STONE), b(Blocks.END_STONE), b(Blocks.PURPUR_BLOCK), b(Blocks.OBSIDIAN)};
            case "ruins" -> new BlockState[]{b(Blocks.DEEPSLATE), b(Blocks.TUFF), b(Blocks.MOSSY_COBBLESTONE), b(Blocks.STONE), b(Blocks.STONE), b(Blocks.ANDESITE), b(Blocks.MOSS_BLOCK)};
            default -> new BlockState[]{b(Blocks.DEEPSLATE), b(Blocks.COBBLED_DEEPSLATE), b(Blocks.TUFF), b(Blocks.STONE), b(Blocks.ANDESITE), b(Blocks.STONE), b(Blocks.TUFF)};
        };
        double wave = TerrainPass.fbm(x, z, 0.07, seed + 2) * 7 + noise3(x, y, z, 0.13, 21) * 3;
        double v = ((y - G) * 0.42 + wave - 3.2) / 8.0 + (hash(x, y, z) - 0.5) * 0.12;
        return p[(int) Math.max(0, Math.min(p.length - 1, v * p.length))];
    }

    /** Bruit en volume (deux coupes croisées). */
    double noise3(double x, double y, double z, double k, int s) {
        return (IslandShaper.noise(x * k + y * k * 0.63, z * k - y * k * 0.41, seed + s) + IslandShaper.noise(x * k * 0.8 - z * k * 0.5, y * k * 1.15 + z * k * 0.6, seed + s + 1)) / 2;
    }

    /** Tirage fixe d'une case, entre 0 et 1. */
    double hash(int x, int y, int z) {
        long h = (x * 73428767L ^ y * 912931L ^ z * 42317861L ^ seed) * 0x9E3779B97F4A7C15L;
        return ((h ^ h >>> 29) >>> 34) / (double) (1L << 30);
    }

    // ─── Coque : parois arrondies, voûte, talus, piliers, stalactites ───

    private final Map<Long, Integer> lim = new HashMap<>();

    /** Case que l'on peut creuser sous la montagne : trois blocs de roche au-dessus, rien de construit. */
    boolean room(int x, int y, int z) {
        int h = lim.computeIfAbsent(FortressGen.xz(x, z), k -> {
            MountainShaper m = g.mountainShaper;
            int t = m.depth(x, z) < 5 ? -1 : 99;
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) t = Math.min(t, m.top(x + dx, z + dz) - 3);
            return t;
        });
        return y <= G + h && g.emptyAny(x, y, z) && g.emptyAny(x, y + 1, z);
    }

    int u(int x, int z) { return (x - wx) * ox + (z - wz) * oz; }

    int w(int x, int z) { return (x - wx) * px + (z - wz) * pz - w0; }

    double e(int x, int z) { return shape(u(x, z), w(x, z), x, z); }

    int ft(int[] c) { return F + c[4]; }

    boolean isFlat(int x, int z) { return flat.contains(FortressGen.xz(x, z)); }

    double flatDist(double x, double z) {
        double d = 99;
        for (long k : flat) d = Math.min(d, Math.hypot((int) (k >> 32) - x, (int) k - z));
        return d;
    }

    private void shell() {
        int ht = 12 + r.nextInt(3);
        // 1. Volume : large à hauteur d'homme, fermé en voûte au-dessus ; le bruit creuse niches et surplombs
        for (int u = edge + 3; u <= u0 + 17; u++)
            for (int w = -18; w <= 18; w++) {
                int x = X(u, w), z = Z(u, w);
                double e = shape(u, w, x, z);
                if (e < -0.4) continue;
                boolean fl = isFlat(x, z);
                for (int k = 0; k <= ht; k++) {
                    double up = k == 0 ? 0.04 : k <= 3 ? -0.1 : Math.pow((k - 3) / (ht - 3.0), 1.7) - 0.1;
                    if ((fl && k <= 3 || e + (noise3(x, k, z, 0.23, 31) - 0.5) * 0.6 > up) && room(x, F + k, z)) hall.add(k3(x, F + k, z));
                }
            }
        // 2. Piliers : larges au pied et au plafond
        List<double[]> pil = new ArrayList<>();
        for (int i = 0; i < 160 && pil.size() < 3; i++) {
            int u = u0 - 6 + r.nextInt(16), w = r.nextInt(23) - 11, x = X(u, w), z = Z(u, w);
            double e = e(x, z), rad = 0.9 + r.nextDouble() * 0.6;
            boolean near = e < 0.3 || e > 0.7 || flatDist(x, z) < 3.4;
            for (double[] q : pil) if (Math.hypot(q[0] - x, q[1] - z) < 7) near = true;
            if (!near) pil.add(new double[]{x, z, rad});
        }
        for (double[] q : pil) {
            int top = 0;
            for (int k = 0; k <= ht; k++) if (hall.contains(k3((int) q[0], F + k, (int) q[1]))) top = k;
            for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) for (int k = 0; k <= ht; k++) {
                int x = (int) q[0] + dx, z = (int) q[1] + dz;
                double t = Math.abs(2.0 * k / Math.max(1, top) - 0.85), rad = q[2] + 1.5 * Math.pow(t, 2.2) + (noise3(x, k, z, 0.4, 33) - 0.5) * 1.1;
                if (Math.hypot(dx, dz) <= rad && !isFlat(x, z)) hall.remove(k3(x, F + k, z));
            }
        }
        // 3. Stalactites de roche
        for (int i = 0, n = 0; i < 80 && n < 6; i++) {
            int w = r.nextInt(19) - 9, u = u0 - 6 + r.nextInt(15), x = X(u, w), z = Z(u, w), top = -1;
            for (int k = 0; k <= ht; k++) if (hall.contains(k3(x, F + k, z))) top = k;
            if (top < 8 || deco.busy(x, z, 5.5)) continue;
            n++;
            int len = 2 + r.nextInt(Math.min(4, top - 6));
            double rad = 1.1 + r.nextDouble() * 0.9;
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) for (int k = top - len + 1; k <= ht; k++)
                if (Math.hypot(dx, dz) <= rad * Math.min(1, (k - top + len) / (double) len) + 0.2) hall.remove(k3(x + dx, F + k, z + dz));
        }
        // 4. Sol : talus au pied des parois, bosses douces, jamais plus d'un bloc de marche
        Map<Long, Integer> fl = new HashMap<>();
        for (long k : hall) {
            int x = BlockPos.getX(k), y = BlockPos.getY(k) - F, z = BlockPos.getZ(k);
            fl.merge(FortressGen.xz(x, z), y, Math::min);
        }
        Map<Long, Integer> low = new HashMap<>(fl);
        for (var en : fl.entrySet()) {
            int x = (int) (en.getKey() >> 32), z = (int) (long) en.getKey();
            if (isFlat(x, z)) continue;
            double t = (0.4 - e(x, z)) * 5 + (IslandShaper.noise(x * 0.3, z * 0.3, seed + 35) - 0.5) * 2.4 + (IslandShaper.noise(x * 0.12, z * 0.12, seed + 36) - 0.5) * 2;
            en.setValue(Math.max(en.getValue(), (int) Math.max(0, Math.min(3, Math.round(t)))));
        }
        for (int i = 0; i < 4; i++) for (var en : fl.entrySet()) {
            int x = (int) (en.getKey() >> 32), z = (int) (long) en.getKey(), m = 99;
            for (int[] d : N4) m = Math.min(m, fl.getOrDefault(FortressGen.xz(x + d[0], z + d[1]), 99));
            en.setValue(Math.max(low.get(en.getKey()), Math.min(en.getValue(), m + 1)));
        }
        hall.removeIf(k -> BlockPos.getY(k) - F < fl.get(FortressGen.xz(BlockPos.getX(k), BlockPos.getZ(k))));
        // 5. Une seule salle : on ne garde que ce qui touche la voie ; les blocs isolés en l'air disparaissent
        int[] st = deco.start();
        Set<Long> keep = new HashSet<>();
        java.util.ArrayDeque<Long> q = new java.util.ArrayDeque<>();
        long s0 = k3(st[0], F + 1, st[1]);
        if (hall.contains(s0)) { q.add(s0); keep.add(s0); }
        while (!q.isEmpty()) {
            long k = q.poll();
            for (Direction d : Direction.values()) { long o = BlockPos.offset(k, d); if (hall.contains(o) && keep.add(o)) q.add(o); }
        }
        hall.retainAll(keep);
        Set<Long> bits = new HashSet<>();
        for (long k : hall) for (Direction d : Direction.values()) {
            long o = BlockPos.offset(k, d);
            if (hall.contains(o) || bits.contains(o) || BlockPos.getY(o) < F || !room(BlockPos.getX(o), BlockPos.getY(o), BlockPos.getZ(o))) continue;
            int n = 0;
            for (Direction v : Direction.values()) if (hall.contains(BlockPos.offset(o, v))) n++;
            if (n >= 5) bits.add(o);
        }
        hall.addAll(bits);
        // 6. Colonnes : sol le plus bas où l'on tient debout
        cols.clear();
        Map<Long, Integer> base = new HashMap<>();
        for (long k : hall) if (hall.contains(BlockPos.offset(k, Direction.UP))) base.merge(FortressGen.xz(BlockPos.getX(k), BlockPos.getZ(k)), BlockPos.getY(k), Math::min);
        for (var en : base.entrySet()) {
            int x = (int) (en.getKey() >> 32), z = (int) (long) en.getKey(), y = en.getValue(), t = y;
            while (hall.contains(k3(x, t + 1, z))) t++;
            cols.put(en.getKey(), new int[]{x, z, t - G, 0, y - F});
        }
        deco.dig();
        inside.addAll(hall);
        // 7. Passage : trois de large au moins, élargi et plus haut par endroits
        for (int u = 1, end = mouth() + 1; u <= end; u++) {
            for (int w = -1; w <= 1; w++) for (int y = F; y <= F + (u <= 2 ? 3 : 2); y++) dig(TX(u, w), y, TZ(u, w));
            if (u <= edge + 1) continue;
            for (int w = -3; w <= 3; w++) for (int y = F; y <= F + 4; y++) {
                int x = TX(u, w), z = TZ(u, w);
                double d = Math.hypot(w / 2.6, (y - F - 1) / 2.7) + (noise3(x, y, z, 0.3, 41) - 0.5) * 0.9;
                if (d < 0.9 && room(x, y, z)) dig(x, y, z);
            }
        }
        for (int u : deco.frames()) for (int w = -2; w <= 2; w++) for (int y = F; y <= F + 3; y++) dig(TX(u, w), y, TZ(u, w));
        line();
        floor();
    }

    static final int[][] N4 = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    /** Sol : terre tassée et gravier sur la voie, éboulis de roche ailleurs, dalles pour adoucir les marches. */
    private void floor() {
        BlockState[] p = switch (theme) {
            case "frost" -> new BlockState[]{b(Blocks.COARSE_DIRT), b(Blocks.GRAVEL), b(Blocks.SNOW_BLOCK), b(Blocks.STONE)};
            case "nether" -> new BlockState[]{b(Blocks.SOUL_SOIL), b(Blocks.SOUL_SOIL), b(Blocks.BLACKSTONE), b(Blocks.SMOOTH_BASALT)};
            case "desert" -> new BlockState[]{b(Blocks.PACKED_MUD), b(Blocks.PACKED_MUD), b(Blocks.SMOOTH_SANDSTONE), b(Blocks.SANDSTONE)};
            case "rift" -> new BlockState[]{b(Blocks.BLACKSTONE), b(Blocks.GRAVEL), b(Blocks.END_STONE), b(Blocks.END_STONE)};
            case "ruins" -> new BlockState[]{b(Blocks.COARSE_DIRT), b(Blocks.GRAVEL), b(Blocks.MOSS_BLOCK), b(Blocks.MOSSY_COBBLESTONE)};
            default -> new BlockState[]{b(Blocks.COARSE_DIRT), b(Blocks.GRAVEL), b(Blocks.COBBLESTONE), b(Blocks.ANDESITE)};
        };
        for (int[] c : cols.values()) {
            int y = ft(c) - 1;
            if (inside.contains(k3(c[0], y, c[1]))) continue;   // ouverture du puits
            double n = TerrainPass.fbm(c[0], c[1], 0.1, seed + 51) + (hash(c[0], y, c[1]) - 0.5) * 0.05 + (isFlat(c[0], c[1]) ? -0.08 : 0.12);
            BlockState own = deco.ground(c, n), s = own != null ? own : n < 0.36 ? p[0] : n < 0.48 ? p[1] : n < 0.6 ? p[2] : n < 0.68 ? p[3] : rock(c[0], y, c[1]);
            if (s.getBlock() instanceof FallingBlock && g.emptyAny(c[0], y - 1, c[1])) g.put(c[0], y - 1, c[1], rock(c[0], y - 1, c[1]));
            g.put(c[0], y, c[1], s);
        }
        for (int[] c : cols.values()) {
            if (isFlat(c[0], c[1]) || hash(c[0], 7, c[1]) > 0.6 || c[2] - c[4] < 4) continue;
            boolean up = false;
            for (int[] d : N4) { int[] o = cols.get(FortressGen.xz(c[0] + d[0], c[1] + d[1])); if (o != null && o[4] == c[4] + 1) up = true; }
            if (up) full(c[0], ft(c), c[1], slab());
        }
    }

    BlockState slab() {
        return b(switch (theme) {
            case "frost" -> Blocks.STONE_SLAB;
            case "nether" -> Blocks.BLACKSTONE_SLAB;
            case "desert" -> Blocks.SMOOTH_SANDSTONE_SLAB;
            case "rift" -> Blocks.END_STONE_BRICK_SLAB;
            case "ruins" -> Blocks.MOSSY_COBBLESTONE_SLAB;
            default -> Blocks.ANDESITE_SLAB;
        });
    }

    /** Gravats posés au sol. */
    BlockState rubble() {
        return b(switch (theme) {
            case "nether" -> Blocks.BLACKSTONE;
            case "desert" -> Blocks.SANDSTONE;
            case "rift" -> Blocks.END_STONE;
            case "ruins" -> Blocks.MOSSY_COBBLESTONE;
            default -> Blocks.COBBLESTONE;
        });
    }

    static BlockState b(Block k) { return k.defaultBlockState(); }

    // ─── Outils de décor ───

    /** Case d'air de la grotte où rien n'est encore posé. */
    boolean free(int x, int y, int z) {
        long k = k3(x, y, z);
        return inside.contains(k) && !used.contains(k) && g.emptyAny(x, y, z);
    }

    /** Bloc plein (fait partie du décor). */
    boolean full(int x, int y, int z, BlockState s) {
        if (!free(x, y, z)) return false;
        g.put(x, y, z, s);
        used.add(k3(x, y, z));
        return true;
    }

    /** Objet accroché ou fragile : posé après les blocs pleins. */
    boolean hang(int x, int y, int z, BlockState s) {
        if (!free(x, y, z)) return false;
        g.attach.add(new FortressGen.Attach(x, y, z, s, false));
        used.add(k3(x, y, z));
        return true;
    }

    int[] col(int u, int w) { return cols.get(FortressGen.xz(X(u, w), Z(u, w))); }

    int u(int[] c) { return (c[0] - wx) * ox + (c[1] - wz) * oz; }

    int w(int[] c) { return (c[0] - wx) * px + (c[1] - wz) * pz - w0; }

    boolean solid(int x, int y, int z) {
        BlockState s = g.getAny(x, y, z);
        return s != null && s.isSolid() && !inside.contains(k3(x, y, z));
    }

    boolean nearWall(int[] c) {
        for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) if (!cols.containsKey(FortressGen.xz(c[0] + d[0], c[1] + d[1]))) return true;
        return false;
    }

    List<int[]> shuffled() {
        List<int[]> l = new ArrayList<>(cols.values());
        l.sort((a, c) -> a[0] != c[0] ? Integer.compare(a[0], c[0]) : Integer.compare(a[1], c[1]));   // ordre stable : même graine, même grotte
        Collections.shuffle(l, r);
        return l;
    }

    Direction back() { return Direction.fromDelta(-ox, 0, -oz); }

    Direction side(int s) { return Direction.fromDelta(px * s, 0, pz * s); }

    /** Coffre au sol, le plus au fond possible, tourné vers l'entrée. */
    void chest() {
        int[] best = null;
        for (int[] c : cols.values())
            if (c[3] == 0 && Math.abs(w(c)) <= 4 && free(c[0], ft(c), c[1]) && free(c[0], ft(c) + 1, c[1]) && free(c[0] - ox, ft(c), c[1] - oz) && c[4] <= 1 && !free(c[0] - ox, ft(c) - 1, c[1] - oz) && !deco.busy(c[0], c[1], 4.6)
                    && (best == null || u(c) * 4 - Math.abs(w(c)) > u(best) * 4 - Math.abs(w(best)) || u(c) * 4 - Math.abs(w(c)) == u(best) * 4 - Math.abs(w(best)) && w(c) > w(best))) best = c;
        if (best == null) return;
        hang(best[0], ft(best), best[1], b(Blocks.CHEST).setValue(ChestBlock.FACING, back()));
        used.add(k3(best[0] - ox, ft(best), best[1] - oz));   // on peut s'en approcher
        g.caveChest = new int[]{best[0], ft(best), best[1]};
    }

    /** Stalactites et petites colonnes au pied des parois. */
    void drips(int count) {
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
            if (solid(c[0], ft(c) - 1, c[1]) && hang(c[0], ft(c), c[1], drip(Direction.UP, DripstoneThickness.TIP))) n++;
        }
    }

    private static BlockState drip(Direction d, DripstoneThickness t) {
        return b(Blocks.POINTED_DRIPSTONE).setValue(PointedDripstoneBlock.TIP_DIRECTION, d).setValue(PointedDripstoneBlock.THICKNESS, t);
    }

    // ─── Bois du thème ───

    BlockState log() {
        return switch (theme) {
            case "frost" -> b(Blocks.SPRUCE_LOG);
            case "nether" -> b(Blocks.CRIMSON_STEM);
            case "desert" -> b(Blocks.ACACIA_LOG);
            case "rift" -> b(Blocks.WARPED_STEM);
            case "ruins" -> b(Blocks.DARK_OAK_LOG);
            default -> b(Blocks.OAK_LOG);
        };
    }

    BlockState plank() {
        return switch (theme) {
            case "frost" -> b(Blocks.SPRUCE_PLANKS);
            case "nether" -> b(Blocks.CRIMSON_PLANKS);
            case "desert" -> b(Blocks.ACACIA_PLANKS);
            case "rift" -> b(Blocks.WARPED_PLANKS);
            case "ruins" -> b(Blocks.DARK_OAK_PLANKS);
            default -> b(Blocks.OAK_PLANKS);
        };
    }

    BlockState beam() { return log().setValue(RotatedPillarBlock.AXIS, ox == 0 ? Direction.Axis.X : Direction.Axis.Z); }

    // ─── Fin ───

    private void finish() {
        if (kind != Kind.MINE) for (int u = 3; u <= mouth(); u += 3) {   // lueurs dans le passage
            int s = u % 2 == 0 ? 1 : -1, y = F + 1 + r.nextInt(2), w = 1;
            while (w < 4 && free(TX(u, (w + 1) * s), y, TZ(u, (w + 1) * s))) w++;
            if (solid(TX(u, (w + 1) * s), y, TZ(u, (w + 1) * s))) hang(TX(u, w * s), y, TZ(u, w * s), b(Blocks.GLOW_LICHEN).setValue(MultifaceBlock.getFaceProperty(side(s)), true));
        }
        g.cave = kind.name().toLowerCase(java.util.Locale.ROOT);
        g.caveAt = new int[]{X(u0, 0), F, Z(u0, 0)};
        g.caveDoor = new int[]{wx, F, wz, -ox, -oz};
        g.caveCells.addAll(hall);
        Set<Long> reach = walk();
        for (int far = 3; far <= 7 && g.caveSpots.size() < 10; far += 4)   // apparition des monstres : au sec, loin de l'entrée, la place d'un gros monstre
            for (int[] c : shuffled())
                if (g.caveSpots.size() < 24 && u(c) >= u0 - far && (far == 3 || u(c) < u0 - 3) && c[2] - c[4] >= 3 && free(c[0], ft(c), c[1]) && free(c[0], ft(c) + 1, c[1]) && !nearWall(c)
                        && reach.contains(k3(c[0], ft(c), c[1])) && !deco.busy(c[0], c[1], 5) && wide(c)) g.caveSpots.add(new int[]{c[0], ft(c), c[1]});
    }

    /** Trois cases de côté et trois de haut dégagées, au même niveau ou plus bas : la place d'un gros monstre. */
    private boolean wide(int[] c) {
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) for (int y = 0; y < 3; y++) if (!inside.contains(k3(c[0] + dx, ft(c) + y, c[1] + dz)) || !g.emptyAny(c[0] + dx, ft(c) + y, c[1] + dz)) return false;
        return true;
    }

    /** Cases du sol que l'on atteint à pied depuis le passage. */
    private Set<Long> walk() {
        Set<Long> seen = new HashSet<>();
        java.util.ArrayDeque<int[]> q = new java.util.ArrayDeque<>();
        int m = mouth();
        q.add(new int[]{TX(m, 0), F, TZ(m, 0)});
        while (!q.isEmpty()) {
            int[] p = q.poll();
            for (int[] d : N4) {
                int[] c = cols.get(FortressGen.xz(p[0] + d[0], p[2] + d[1]));
                if (c == null || Math.abs(ft(c) - p[1]) > 1 || inside.contains(k3(c[0], ft(c) - 1, c[1]))) continue;
                BlockState a = g.getAny(c[0], ft(c), c[1]), b = g.getAny(c[0], ft(c) + 1, c[1]);
                if (b != null || a != null && !(a.getBlock() instanceof SlabBlock) || !seen.add(k3(c[0], ft(c), c[1]))) continue;
                q.add(new int[]{c[0], ft(c), c[1]});
            }
        }
        return seen;
    }
}
