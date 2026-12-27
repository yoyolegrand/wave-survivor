package com.wavesurvivor.horde.conquest.gen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * 2.4 — DÉCOR DE LA CRYPTE ({@link CryptPass}) : murs et dalles du thème, mausolée, niches des couloirs, six usages de salle (tombeaux,
 * ossuaire, chapelle, salle piégée, réserve, atelier de l'embaumeur) et la grande crypte du gardien (colonnes, trône, sarcophages,
 * braseros, fenêtres à barreaux). Les allées et le milieu de la grande salle restent libres pour le combat.
 */
final class CryptDecor {

    private static final int G = FortressGen.G, HA = CryptPass.HA;

    /** Matières : mur, mur fendu, mur vieilli, moulure, colonne, dalles, escalier, demi-bloc, lumière pleine, trouvaille du thème, tissu, vitre. */
    private record Pal(Block wall, Block crack, Block old, Block trim, Block pillar, Block floor, Block floor2, Block stair, Block slab, Block glow, Block accent, Block carpet, Block glass) { }

    private final CryptPass c;
    private final FortressGen g;
    private final VisitPass v;
    private final Random r;
    private final String th;
    private final Pal p;
    private final Set<Long> used = new HashSet<>();
    private final List<FortressGen.CryptRoom> rooms = new ArrayList<>();
    private final List<int[]> barrels = new ArrayList<>(), niches = new ArrayList<>();
    private int[] chest;

    CryptDecor(CryptPass c) {
        this.c = c;
        this.g = c.g;
        this.v = c.v;
        this.r = c.r;
        this.th = g.theme.id;
        this.p = switch (th) {
            case "nether" -> new Pal(Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS, Blocks.BLACKSTONE, Blocks.CHISELED_POLISHED_BLACKSTONE, Blocks.POLISHED_BASALT,
                    Blocks.NETHER_BRICKS, Blocks.RED_NETHER_BRICKS, Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Blocks.POLISHED_BLACKSTONE_BRICK_SLAB, Blocks.SHROOMLIGHT, Blocks.MAGMA_BLOCK, Blocks.RED_CARPET, Blocks.ORANGE_STAINED_GLASS);
            case "frost" -> new Pal(Blocks.DEEPSLATE_BRICKS, Blocks.CRACKED_DEEPSLATE_BRICKS, Blocks.COBBLED_DEEPSLATE, Blocks.CHISELED_DEEPSLATE, Blocks.QUARTZ_PILLAR,
                    Blocks.POLISHED_DIORITE, Blocks.CALCITE, Blocks.DEEPSLATE_BRICK_STAIRS, Blocks.DEEPSLATE_BRICK_SLAB, Blocks.SEA_LANTERN, Blocks.PACKED_ICE, Blocks.LIGHT_BLUE_CARPET, Blocks.LIGHT_BLUE_STAINED_GLASS);
            case "desert" -> new Pal(Blocks.CUT_SANDSTONE, Blocks.SANDSTONE, Blocks.MUD_BRICKS, Blocks.CHISELED_SANDSTONE, Blocks.CUT_RED_SANDSTONE,
                    Blocks.SMOOTH_SANDSTONE, Blocks.SMOOTH_RED_SANDSTONE, Blocks.SANDSTONE_STAIRS, Blocks.CUT_SANDSTONE_SLAB, Blocks.GLOWSTONE, Blocks.GOLD_BLOCK, Blocks.ORANGE_CARPET, Blocks.YELLOW_STAINED_GLASS);
            case "ruins" -> new Pal(Blocks.MOSSY_STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS, Blocks.MOSSY_COBBLESTONE, Blocks.CHISELED_STONE_BRICKS, Blocks.STRIPPED_DARK_OAK_LOG,
                    Blocks.STONE_BRICKS, Blocks.MOSS_BLOCK, Blocks.MOSSY_STONE_BRICK_STAIRS, Blocks.MOSSY_STONE_BRICK_SLAB, Blocks.OCHRE_FROGLIGHT, Blocks.MOSS_BLOCK, Blocks.GREEN_CARPET, Blocks.GREEN_STAINED_GLASS);
            case "rift" -> new Pal(Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.END_STONE_BRICKS, Blocks.CRYING_OBSIDIAN, Blocks.CHISELED_POLISHED_BLACKSTONE, Blocks.PURPUR_PILLAR,
                    Blocks.PURPUR_BLOCK, Blocks.OBSIDIAN, Blocks.PURPUR_STAIRS, Blocks.PURPUR_SLAB, Blocks.PEARLESCENT_FROGLIGHT, Blocks.AMETHYST_BLOCK, Blocks.PURPLE_CARPET, Blocks.PURPLE_STAINED_GLASS);
            default -> new Pal(Blocks.STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS, Blocks.COBBLESTONE, Blocks.CHISELED_STONE_BRICKS, Blocks.POLISHED_ANDESITE,
                    Blocks.POLISHED_DEEPSLATE, Blocks.DEEPSLATE_TILES, Blocks.STONE_BRICK_STAIRS, Blocks.STONE_BRICK_SLAB, Blocks.OCHRE_FROGLIGHT, Blocks.BONE_BLOCK, Blocks.RED_CARPET, Blocks.RED_STAINED_GLASS);
        };
    }

    private static BlockState b(Block k) { return k.defaultBlockState(); }

    private static long k3(int x, int y, int z) { return BlockPos.asLong(x, y, z); }

    // ─── Outils ───

    private BlockState wall(int x, int y, int z) {
        double n = IslandShaper.noise(x * 0.27 + y * 0.31, z * 0.27 - y * 0.17, 0xC4), h = IslandShaper.hash(x * 31L + y, z * 17L - y, 9);
        return b(n > 0.68 && h < 0.7 ? p.old : h < 0.16 ? p.crack : p.wall);
    }

    private BlockState floor(int x, int y, int z) {
        double n = IslandShaper.noise(x * 0.3, z * 0.3, 0xC5 + y);
        return b(n > 0.66 && IslandShaper.hash(x, z, 4) < 0.7 ? p.crack : ((x + z) & 1) == 0 && n < 0.5 ? p.floor2 : p.floor);
    }

    private BlockState stair(Direction up) { return b(p.stair).setValue(StairBlock.FACING, up); }

    private BlockState slab(boolean top) { return b(p.slab).setValue(SlabBlock.TYPE, top ? SlabType.TOP : SlabType.BOTTOM); }

    private BlockState pillar() { return b(p.pillar); }

    private boolean free(int x, int y, int z) { long k = k3(x, y, z); return c.in.contains(k) && !used.contains(k) && g.emptyAny(x, y, z); }

    /** Bloc posé dans une case vide de la crypte. */
    private boolean put(int a, int w, int y, BlockState s) {
        int x = c.X(a, w), z = c.Z(a, w);
        if (!free(x, y, z)) return false;
        g.put(x, y, z, s);
        used.add(k3(x, y, z));
        return true;
    }

    private boolean hang(int a, int w, int y, BlockState s) { return hangAt(c.X(a, w), y, c.Z(a, w), s); }

    private boolean hangAt(int x, int y, int z, BlockState s) {
        if (!free(x, y, z)) return false;
        v.hang(x, y, z, s);
        used.add(k3(x, y, z));
        return true;
    }

    /** Remplace un bloc de paroi ou de sol. */
    private void face(int a, int w, int y, BlockState s) { if (!c.in.contains(k3(c.X(a, w), y, c.Z(a, w)))) g.put(c.X(a, w), y, c.Z(a, w), s); }

    private void bars(int a, int w, int y) {
        int[] q = {c.X(a, w), y, c.Z(a, w)};
        g.put(q[0], y, q[2], b(Blocks.IRON_BARS));
        g.connectables.add(q);
        used.add(k3(q[0], y, q[2]));
    }

    private BlockState candle(int n) { return b(Blocks.CANDLE).setValue(CandleBlock.CANDLES, n).setValue(CandleBlock.LIT, true); }

    private BlockState skull() { return b("nether".equals(th) || "rift".equals(th) ? r.nextInt(3) == 0 ? Blocks.SKELETON_SKULL : Blocks.WITHER_SKELETON_SKULL : Blocks.SKELETON_SKULL).setValue(SkullBlock.ROTATION, r.nextInt(16)); }

    private BlockState bone(Direction.Axis a) { return b(Blocks.BONE_BLOCK).setValue(RotatedPillarBlock.AXIS, a); }

    /** Lanterne au bout d'une chaîne, à la hauteur voulue ou plus haut si la voûte est basse. */
    private void lamp(int a, int w, int y) {
        int x = c.X(a, w), z = c.Z(a, w), top = y;
        if (!c.in.contains(k3(x, y, z))) return;
        while (c.in.contains(k3(x, top + 1, z))) top++;
        for (int k = top; k > y; k--) hangAt(x, k, z, b(Blocks.CHAIN));
        hangAt(x, y, z, v.lantern(true));
    }

    // ─── Parois ───

    /** Niches d'abord (elles font partie du vide), puis murs autour de tout le vide, et dalles dessous. */
    void walls() {
        int f = c.f;
        niche(c.SX(1, 10), f - 6, c.SZ(1, 10), 0);
        niche(c.SX(0, 11), f - 9, c.SZ(0, 11), 0);
        niche(c.SX(-1, 10), f - 12, c.SZ(-1, 10), 0);
        for (int a = -c.len - 3, i = r.nextInt(4); a <= -8; a += 3, i++) for (int e : new int[]{2, -2}) niche(c.X(a, e), c.y1 + 1, c.Z(a, e), i + (e > 0 ? 0 : 2));
        for (CryptPass.Rm o : c.rooms) {
            int sg = Integer.signum(o.w), i = r.nextInt(4);
            for (int e : new int[]{2, -2}) if (o.a == 0) niche(c.X(e, 8 * sg), c.y1 + 1, c.Z(e, 8 * sg), i++); else niche(c.X(7 * Integer.signum(o.a), o.w + e), c.y1 + 1, c.Z(7 * Integer.signum(o.a), o.w + e), i++);
        }
        for (int pass = 0; pass < 2; pass++) for (long k : c.in) {
            int x = BlockPos.getX(k), y = BlockPos.getY(k), z = BlockPos.getZ(k);
            if (pass == 1) { if (skin(x, y - 1, z)) g.put(x, y - 1, z, floor(x, y - 1, z)); continue; }
            for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++)
                if (skin(x + dx, y + dy, z + dz)) {
                    int X = x + dx, Y = y + dy, Z = z + dz, top = v.surf(X, Z);
                    g.put(X, Y, Z, top != Integer.MIN_VALUE && Y > top ? g.getAny(X, top, Z) : wall(X, Y, Z));   // toit du puits au ras du terrain : même sol
                }
        }
    }

    private void niche(int x, int y, int z, int what) {
        c.in.add(k3(x, y, z));
        niches.add(new int[]{x, y, z, what & 3});
    }

    /** Case à murer : ni vide de la crypte, ni surface du terrain, ni volume du mausolée. */
    private boolean skin(int x, int y, int z) {
        long k = k3(x, y, z);
        if (c.in.contains(k) || c.open.contains(k) || y >= c.f) return false;
        BlockState s = g.getAny(x, y, z);
        int top = v.surf(x, z);
        if (s != null && y >= (top != Integer.MIN_VALUE ? top - 1 : G - 4)) return false;   // le terrain garde son aspect
        return true;
    }

    // ─── Ensemble ───

    void build() {
        stairs();
        mausoleum();
        for (int[] n : niches) switch (n[3]) {
            case 0 -> hangAt(n[0], n[1], n[2], v.lantern(false));
            case 1 -> hangAt(n[0], n[1], n[2], skull());
            case 2 -> hangAt(n[0], n[1], n[2], candle(2 + r.nextInt(3)));
            default -> { if (free(n[0], n[1], n[2])) { g.put(n[0], n[1], n[2], bone(Direction.Axis.X)); used.add(k3(n[0], n[1], n[2])); } }
        }
        for (int a = -c.len - 1; a <= -7; a += 7) hang(a, 0, c.y1 + 3, v.lantern(true));
        List<int[]> gate = new ArrayList<>(), sockets = new ArrayList<>();
        rotunda(gate, sockets);
        rooms();
        List<int[]> guards = new ArrayList<>(), shut = new ArrayList<>();
        great(guards);
        for (int w = 3; w <= 5; w++) for (int y = c.y2; y <= c.y2 + 3; y++) shut.add(new int[]{c.X(6, w * c.t), y, c.Z(6, w * c.t)});
        int[] m = {c.SX(0, -1), c.f, c.SZ(0, -1)};
        g.crypt = new FortressGen.Crypt(m, rooms, gate, sockets, new int[]{hx(0, 0), c.y2, hz(0, 0)}, c.hall, 12, shut, guards, new int[]{hx(10, 0), c.y2, hz(10, 0)}, chest, barrels, c.in, b(p.glow));
    }

    private void stairs() {
        for (int d = 2; d <= 6; d++) for (int u = -1; u <= 1; u++) g.put(c.SX(u, d), c.f - d, c.SZ(u, d), stair(c.dirD(-1)));
        for (int i = 0; i < c.flight.size(); i++) {
            int[] s = c.flight.get(i);
            g.put(c.SX(s[0], s[1]), s[2] - 1, c.SZ(s[0], s[1]), stair(i % 3 == 0 ? c.dirD(-1) : i % 3 == 1 ? c.dirU(1) : c.dirD(1)));
        }
        for (int u = -3; u <= -2; u++) {   // garde-corps du palier d'arrivée
            int[] q = {c.SX(u, 8), c.f - 5, c.SZ(u, 8)};
            g.put(q[0], q[1], q[2], b(Blocks.IRON_BARS));
            g.connectables.add(q);
            used.add(k3(q[0], q[1], q[2]));
        }
        for (int[] e : new int[][]{{3, 13, 7}, {-3, 13, 10}}) {   // lampes au-dessus des paliers
            int x = c.SX(e[0], e[1]), z = c.SZ(e[0], e[1]);
            for (int y = c.f - 2; y > c.f - e[2] + 2; y--) hangAt(x, y, z, b(Blocks.CHAIN));
            hangAt(x, c.f - e[2] + 2, z, v.lantern(true));
        }
        for (int k = 1; k <= 8; k++) for (int e = -1; e <= 1; e++) {
            g.put(c.X(8 + k, e), c.y1 - k - 1, c.Z(8 + k, e), stair(c.dirA(-1)));
            g.put(c.X(17 - k, (4 + e) * c.t), c.y1 - 9 - k, c.Z(17 - k, (4 + e) * c.t), stair(c.dirA(1)));
        }
        lamp(18, 2 * c.t, c.y1 - 5);
        lamp(12, 0, c.y1);
        lamp(12, 4 * c.t, c.y1 - 9);
        for (int e : new int[]{-1, 5}) hang(19, e * c.t, c.y1 - 8, e < 0 ? candle(3) : skull());
    }

    // ─── Mausolée ───

    private void at(int u, int d, int y, BlockState s) { g.put(c.SX(u, d), y, c.SZ(u, d), s); }

    private void mausoleum() {
        int f = c.f;
        Direction out = c.dirD(-1);
        for (int d = 0; d <= 6; d++) for (int u = -3; u <= 3; u++) {
            boolean edge = Math.abs(u) == 3 || d == 0 || d == 6;
            if (!c.in.contains(k3(c.SX(u, d), f - 1, c.SZ(u, d)))) at(u, d, f - 1, edge ? b(p.wall) : floor(c.SX(u, d), f - 1, c.SZ(u, d)));
            if (!edge) continue;
            boolean post = Math.abs(u) == 3 && (d == 0 || d == 6 || d == 3) || d == 0 && Math.abs(u) == 2;
            for (int y = f; y <= f + 3; y++) {
                if (d == 0 && Math.abs(u) <= 1 && y < f + (u == 0 ? 3 : 2)) continue;   // porte en ogive
                at(u, d, y, post ? pillar() : y == f ? b(p.old) : wall(c.SX(u, d), y, c.SZ(u, d)));
            }
        }
        if ("desert".equals(th)) {   // petit toit à degrés
            for (int k = 0; k < 3; k++) for (int d = k; d <= 6 - k; d++) for (int u = -3 + k; u <= 3 - k; u++) if (k == 2 || Math.max(Math.abs(u), Math.abs(d - 3)) >= 2 - k || k == 0 && Math.max(Math.abs(u), Math.abs(d - 3)) > 1)
                at(u, d, f + 4 + k, b(k == 1 ? p.trim : p.wall));
        } else for (int d = 0; d <= 6; d++) for (int u = -3; u <= 3; u++) {
            int y = f + 7 - Math.abs(u);
            at(u, d, y, u == 0 ? slab(false) : stair(c.dirU(-Integer.signum(u))));
            if (u == 0) at(0, d, y - 1, b(p.wall));
            if (d == 0 || d == 6) for (int k = f + 4; k < y; k++) at(u, d, k, u == 0 && k == f + 5 && d == 0 ? b(p.trim) : wall(c.SX(u, d), k, c.SZ(u, d)));
        }
        // Dedans : un gisant de chaque côté de l'escalier, bougies et crânes, lanterne sous le faîte
        for (int e : new int[]{-2, 2}) {
            for (int d = 2; d <= 5; d++) at(e, d, f, d == 5 ? pillar() : b(p.trim));
            for (int d = 3; d <= 4; d++) at(e, d, f + 1, slab(false));
            v.hang(c.SX(e, 2), f + 1, c.SZ(e, 2), skull());
            v.hang(c.SX(e, 5), f + 1, c.SZ(e, 5), candle(3));
            v.hang(c.SX(e, 1), f, c.SZ(e, 1), candle(1 + r.nextInt(3)));
        }
        int ly = "desert".equals(th) ? f + 4 : f + 5;
        v.hang(c.SX(0, 1), ly, c.SZ(0, 1), v.lantern(true));
        v.hang(c.SX(0, 4), ly, c.SZ(0, 4), v.lantern(true));
        // Dehors : deux torches et quelques dalles
        for (int e : new int[]{-2, 2}) v.hang(c.SX(e, -1), f + 2, c.SZ(e, -1), g.theme.wallTorch().setValue(WallTorchBlock.FACING, out));
        for (int d = -1; d >= -3; d--) for (int u = -1; u <= 1; u++) {
            int x = c.SX(u, d), z = c.SZ(u, d), y = v.surf(x, z);
            if (y != Integer.MIN_VALUE && (u == 0 || r.nextInt(3) > 0)) g.put(x, y, z, b(r.nextInt(3) == 0 ? p.old : p.wall));
        }
    }

    // ─── Rotonde ───

    private void rotunda(List<int[]> gate, List<int[]> sockets) {
        int y = c.y1;
        for (int a = -5; a <= 5; a++) for (int w = -5; w <= 5; w++) {   // rosace
            double d = Math.hypot(a, w);
            if (Math.abs(a) + Math.abs(w) > 7) continue;
            face(a, w, y - 1, b(d < 1.2 ? p.trim : d > 2.4 && d < 3.6 ? p.floor2 : d > 4.6 ? p.trim : p.floor));
        }
        put(0, 0, y, b(p.trim));
        v.hang(c.X(0, 0), y + 1, c.Z(0, 0), g.r("campfire"));
        used.add(k3(c.X(0, 0), y + 1, c.Z(0, 0)));
        for (int[] e : new int[][]{{4, 3}, {4, -3}, {-4, 3}, {-4, -3}, {3, 4}, {3, -4}, {-3, 4}, {-3, -4}}) for (int h = 0; h <= 5; h++) put(e[0], e[1], y + h, h == 0 || h == 4 ? b(p.trim) : pillar());
        for (int[] e : new int[][]{{2, 2}, {2, -2}, {-2, 2}, {-2, -2}}) lamp(e[0], e[1], y + 4);
        for (int w = -1; w <= 1; w++) for (int h = 0; h <= 3; h++) {
            bars(6, w, y + h);
            gate.add(new int[]{c.X(6, w), y + h, c.Z(6, w)});
        }
        for (int e : new int[]{-2, 2}) {   // les deux socles de part et d'autre de la grille
            for (int h = 0; h <= 4; h++) face(6, e, y + h, h == 1 ? b(p.trim) : pillar());
            sockets.add(new int[]{c.X(6, e), y + 1, c.Z(6, e)});
        }
        for (int w = -1; w <= 1; w++) face(6, w, y + 4, b(p.trim));
    }

    // ─── Salles ───

    private CryptPass.Rm o;
    private final Set<Long> lane = new HashSet<>();
    private final List<int[]> slits = new ArrayList<>();

    private boolean lane(int i, int j) { return lane.contains(FortressGen.xz(i, j)); }

    /** Meuble d'une salle, repère (i, j) depuis son milieu ; jamais dans l'allée. */
    private boolean set(int i, int j, int h, BlockState s) { return !lane(i, j) && put(o.a + i, o.w + j, c.y1 + h, s); }

    private boolean lay(int i, int j, int h, BlockState s) { return (!lane(i, j) || h > 2) && hang(o.a + i, o.w + j, c.y1 + h, s); }

    private void rooms() {
        List<String> kinds = new ArrayList<>(List.of("tombs", "ossuary", "chapel", "trap", "store", "study"));
        Collections.shuffle(kinds, r);
        for (int i = 0; i < c.rooms.size(); i++) if (c.rooms.get(i).seal && "store".equals(kinds.get(i)))   // pas de sceau au milieu des réserves
            for (int k = 0; k < kinds.size(); k++) if (k >= c.rooms.size() || !c.rooms.get(k).seal) { Collections.swap(kinds, i, k); break; }
        for (int n = 0; n < c.rooms.size(); n++) {
            o = c.rooms.get(n);
            o.kind = kinds.get(n);
            lane.clear();
            slits.clear();
            for (int[] d : o.doors) for (int k = 0; k <= 4; k++) for (int e = -1; e <= 1; e++) lane.add(FortressGen.xz(d[0] * k + d[1] * e, d[1] * k + d[0] * e));
            for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) lane.add(FortressGen.xz(i, j));
            int[] seal = null;
            if (o.seal) {
                int x = c.X(o.a, o.w), z = c.Z(o.a, o.w);
                g.put(x, c.y1, z, b(p.trim));
                g.put(x, c.y1 + 1, z, slab(false));
                used.add(k3(x, c.y1, z));
                used.add(k3(x, c.y1 + 1, z));
                seal = new int[]{x, c.y1 + 1, z};
                for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) face(o.a + i, o.w + j, c.y1 - 1, b(i == 0 || j == 0 ? p.floor2 : p.trim));
            }
            for (int[] e : new int[][]{{3, 3}, {-3, -3}, {3, -3}, {-3, 3}}) if (r.nextInt(4) > 0 || e[0] == e[1]) lay(e[0], e[1], 4, v.lantern(true));
            if (!o.seal && chest == null) chest = store(false);
            if ("store".equals(o.kind)) for (int k = 0; k < 2; k++) loot();
            else if (r.nextInt(3) == 0) loot();
            switch (o.kind) {
                case "tombs" -> tombs();
                case "ossuary" -> ossuary();
                case "chapel" -> chapel();
                case "trap" -> trap();
                case "store" -> stock();
                default -> study();
            }
            for (int k = 0; k < 3; k++) {   // toiles dans les coins hauts
                int i = r.nextBoolean() ? 4 : -4, j = r.nextInt(7) - 3;
                if (r.nextBoolean()) lay(i, j, 3, b(Blocks.COBWEB)); else lay(j, i, 3, b(Blocks.COBWEB));
            }
            List<int[]> spots = new ArrayList<>();
            for (int[] e : new int[][]{{2, 2}, {-2, -2}, {2, -2}, {-2, 2}, {2, 0}, {-2, 0}, {0, 2}, {0, -2}}) {
                int x = c.X(o.a + e[0], o.w + e[1]), z = c.Z(o.a + e[0], o.w + e[1]);
                if (free(x, c.y1, z) && free(x, c.y1 + 1, z) && free(x, c.y1 + 2, z)) spots.add(new int[]{x, c.y1, z});
            }
            rooms.add(new FortressGen.CryptRoom(o.kind, o.cells, spots, seal, new ArrayList<>(slits)));
        }
    }

    /** Coffre ou tonneau adossé à un mur, hors de l'allée. */
    private int[] store(boolean barrel) {
        List<int[]> at = new ArrayList<>();
        for (int k = -3; k <= 3; k++) for (int e : new int[]{4, -4}) { at.add(new int[]{k, e}); at.add(new int[]{e, k}); }
        Collections.shuffle(at, r);
        for (int[] e : at) {
            int fi = Math.abs(e[0]) == 4 ? -Integer.signum(e[0]) : 0, fj = fi == 0 ? -Integer.signum(e[1]) : 0;
            if (lane(e[0], e[1]) || !free(c.X(o.a + e[0] + fi, o.w + e[1] + fj), c.y1, c.Z(o.a + e[0] + fi, o.w + e[1] + fj))) continue;
            Direction face = fi != 0 ? c.dirA(fi) : c.dirW(fj);
            if (!put(o.a + e[0], o.w + e[1], c.y1, v.box(barrel, barrel ? Direction.UP : face))) continue;
            used.add(k3(c.X(o.a + e[0], o.w + e[1]), c.y1 + 1, c.Z(o.a + e[0], o.w + e[1])));             // le couvercle s'ouvre
            used.add(k3(c.X(o.a + e[0] + fi, o.w + e[1] + fj), c.y1, c.Z(o.a + e[0] + fi, o.w + e[1] + fj)));   // et l'on s'en approche
            return new int[]{c.X(o.a + e[0], o.w + e[1]), c.y1, c.Z(o.a + e[0], o.w + e[1])};
        }
        return null;
    }

    private void loot() {
        int[] b = store(true);
        if (b != null) barrels.add(b);
    }

    /** Sarcophage de trois blocs : cuve, couvercle, chevet ; parfois ouvert sur des ossements. */
    private void coffin(int i, int j, boolean alongI, boolean opened) {
        for (int k = -1; k <= 1; k++) if (lane(i + (alongI ? k : 0), j + (alongI ? 0 : k)) || !free(c.X(o.a + i + (alongI ? k : 0), o.w + j + (alongI ? 0 : k)), c.y1, c.Z(o.a + i + (alongI ? k : 0), o.w + j + (alongI ? 0 : k)))) return;
        for (int k = -1; k <= 1; k++) {
            int x = i + (alongI ? k : 0), y = j + (alongI ? 0 : k);
            set(x, y, 0, b(k == 0 ? p.wall : p.trim));
            if (k == -1) set(x, y, 1, stair(alongI ? c.dirA(-1) : c.dirW(-1)));
            else if (!opened) set(x, y, 1, slab(false));
            else if (k == 0) lay(x, y, 1, skull());
        }
    }

    private void tombs() {
        for (int e : new int[]{3, -3}) { coffin(e, 2, false, r.nextInt(3) == 0); coffin(e, -2, false, r.nextInt(3) == 0); }
        for (int e : new int[]{4, -4}) { coffin(0, e, true, r.nextInt(3) == 0); coffin(e, 0, false, r.nextInt(3) == 0); }
        for (int[] e : new int[][]{{4, 3}, {4, -3}, {-4, 3}, {-4, -3}, {2, 4}, {-2, 4}, {2, -4}, {-2, -4}}) if (r.nextInt(3) > 0) lay(e[0], e[1], 0, candle(1 + r.nextInt(4)));
    }

    private void ossuary() {
        for (int k = -3; k <= 3; k++) for (int e : new int[]{4, -4}) for (int side = 0; side < 2; side++) {
            int i = side == 0 ? k : e, j = side == 0 ? e : k;
            if (lane(i, j) || r.nextInt(6) == 0) continue;
            int h = 1 + r.nextInt(3);
            for (int y = 0; y < h; y++) set(i, j, y, bone(r.nextBoolean() ? Direction.Axis.Y : side == 0 ? c.dirW(1).getAxis() : c.dirA(1).getAxis()));
            if (r.nextInt(5) < 3) lay(i, j, h, r.nextInt(5) == 0 ? candle(2) : skull());
        }
        for (int[] e : new int[][]{{3, 3}, {3, -3}, {-3, 3}, {-3, -3}}) if (set(e[0], e[1], 0, bone(Direction.Axis.Y))) lay(e[0], e[1], 1, skull());
    }

    private void chapel() {
        int[] d = o.doors.get(0);   // l'autel fait face à la porte, ou se met de côté si une autre porte est là
        int[] n = null;
        for (int[] e : new int[][]{{-d[0], -d[1]}, {d[1], d[0]}, {-d[1], -d[0]}}) {
            boolean taken = false;
            for (int[] q : o.doors) taken |= q[0] == e[0] && q[1] == e[1];
            if (!taken && n == null) n = e;
        }
        if (n == null) return;
        Direction to = n[0] != 0 ? c.dirA(n[0]) : c.dirW(n[1]);
        for (int e = -1; e <= 1; e++) {
            int i = n[0] * 4 + n[1] * e, j = n[1] * 4 + n[0] * e;
            lane.remove(FortressGen.xz(i, j));
            set(i, j, 0, b(e == 0 ? p.trim : p.pillar));
            lay(i, j, 1, e == 0 ? skull() : candle(4));
            for (int h = 2; h <= 3; h++) {   // vitrail éclairé par derrière
                face(o.a + i + n[0], o.w + j + n[1], c.y1 + h, b(p.glass));
                face(o.a + i + 2 * n[0], o.w + j + 2 * n[1], c.y1 + h, b(p.glow));
            }
        }
        for (int k : new int[]{2, 0, -2}) for (int e : new int[]{-3, -2, 2, 3})   // bancs
            set(n[0] * k + n[1] * e, n[1] * k + n[0] * e, 0, stair(to.getOpposite()));
        for (int e : new int[]{-3, 3}) set(n[0] * 4 + n[1] * e, n[1] * 4 + n[0] * e, 0, b(p.accent));
    }

    private void trap() {
        for (int k : new int[]{-2, 0, 2}) for (int e : new int[]{5, -5}) for (int side = 0; side < 2; side++) {
            int i = side == 0 ? k : e, j = side == 0 ? e : k;
            boolean door = false;
            for (int[] q : o.doors) door |= side == 0 ? q[1] == Integer.signum(e) : q[0] == Integer.signum(e);
            if (door || r.nextInt(4) == 0) continue;
            int sg = -Integer.signum(e);
            Direction dir = side == 0 ? c.dirW(sg) : c.dirA(sg);
            face(o.a + i, o.w + j, c.y1 + 1, b(Blocks.DISPENSER).setValue(DispenserBlock.FACING, dir));
            slits.add(new int[]{c.X(o.a + i, o.w + j), c.y1 + 1, c.Z(o.a + i, o.w + j), dir.getStepX(), dir.getStepZ()});
        }
        for (int i = -4; i <= 4; i++) for (int j = -4; j <= 4; j++) {
            if (r.nextInt(4) == 0 && (i != 0 || j != 0)) face(o.a + i, o.w + j, c.y1 - 1, b(p.crack));
            if (r.nextInt(5) != 0 || Math.max(Math.abs(i), Math.abs(j)) < 2) continue;
            hang(o.a + i, o.w + j, c.y1, b(r.nextInt(6) == 0 && !lane(i, j) ? Blocks.SKELETON_SKULL : Blocks.POLISHED_BLACKSTONE_PRESSURE_PLATE));
        }
    }

    private void stock() {
        for (int k = -3; k <= 3; k++) for (int e : new int[]{4, -4}) for (int side = 0; side < 2; side++) {
            int i = side == 0 ? k : e, j = side == 0 ? e : k;
            switch (r.nextInt(6)) {
                case 0 -> { if (set(i, j, 0, v.p.floor())) lay(i, j, 1, candle(2)); }
                case 1 -> { if (set(i, j, 0, v.post(Direction.Axis.Y))) set(i, j, 1, v.post(Direction.Axis.Y)); }
                case 2, 3 -> lay(i, j, 0, b(Blocks.DECORATED_POT));
                case 4 -> set(i, j, 0, b(Blocks.HAY_BLOCK));
                default -> { }
            }
        }
        for (int[] e : new int[][]{{3, 3}, {-3, -3}}) lay(e[0], e[1], 0, b(Blocks.DECORATED_POT));
    }

    private void study() {
        int s = r.nextInt(6);
        for (int k = -3; k <= 3; k++) for (int e : new int[]{4, -4}) for (int side = 0; side < 2; side++) {
            int i = side == 0 ? k : e, j = side == 0 ? e : k;
            Direction in = side == 0 ? c.dirW(-Integer.signum(e)) : c.dirA(-Integer.signum(e));
            switch (s++ % 7) {
                case 0, 1 -> { for (int h = 0; h < 3; h++) if (!set(i, j, h, b(r.nextInt(4) == 0 ? Blocks.CHISELED_BOOKSHELF : Blocks.BOOKSHELF))) break; }
                case 2 -> set(i, j, 0, b(Blocks.WATER_CAULDRON).setValue(LayeredCauldronBlock.LEVEL, 3));
                case 3 -> { if (set(i, j, 0, v.p.floor())) lay(i, j, 1, candle(3)); }
                case 4 -> lay(i, j, 0, b(Blocks.LECTERN).setValue(LecternBlock.FACING, in));
                case 5 -> { if (set(i, j, 0, v.p.floor())) lay(i, j, 1, skull()); }
                default -> lay(i, j, 0, b(Blocks.DECORATED_POT));
            }
        }
        coffin(3, 2, false, true);   // la table de l'embaumeur
        coffin(-3, -2, false, true);
    }

    // ─── Grande crypte ───

    private int hx(int i, int j) { return c.X(HA + i, j + 4 * c.t); }

    private int hz(int i, int j) { return c.Z(HA + i, j + 4 * c.t); }

    private boolean h(int i, int j, int y, BlockState s) { return put(HA + i, j + 4 * c.t, c.y2 + y, s); }

    private boolean hh(int i, int j, int y, BlockState s) { return hang(HA + i, j + 4 * c.t, c.y2 + y, s); }

    private void great(List<int[]> guards) {
        int L = CryptPass.HL, W = CryptPass.HW;
        // Sol : dalles, bordure le long des murs, cercle du combat, cercle de retour
        for (int i = -L; i <= L; i++) for (int j = -W; j <= W; j++) {
            double e = CryptPass.hallIn(HA + i, j), d = Math.hypot(i, j), k = Math.hypot(i - 10, j);
            if (e > 1) continue;
            BlockState s = e > 0.74 ? b(p.old) : d > 4.5 && d < 5.6 ? b(p.trim) : d < 1.2 ? b(p.trim) : k < 0.5 ? b(p.glow) : k < 1.6 ? b(p.trim) : null;
            if (s != null) face(HA + i, j + 4 * c.t, c.y2 - 1, s);
        }
        // Estrade, trône et braseros
        for (int i = -L; i <= -9; i++) for (int j = -6; j <= 6; j++) {
            boolean up = i <= -11 && Math.abs(j) <= 5;
            if (i == -9) { h(i, j, 0, stair(c.dirA(-1))); continue; }
            h(i, j, 0, b(up ? p.floor : j == 0 || Math.abs(j) == 6 ? p.trim : p.floor));
            if (up) h(i, j, 1, i == -11 ? stair(c.dirA(-1)) : b(Math.abs(j) == 5 ? p.trim : p.floor2));
        }
        for (int j = -1; j <= 1; j++) for (int y = 2; y <= (j == 0 ? 7 : 5); y++) h(-15, j, y, b(y == 5 && j != 0 || y == 7 ? p.trim : j == 0 && y == 5 ? p.glow : p.pillar));
        h(-14, 0, 2, stair(c.dirA(-1)));
        for (int j : new int[]{-1, 1}) { h(-14, j, 2, b(p.trim)); hh(-14, j, 3, skull()); }
        for (int j : new int[]{-4, 4}) { h(-12, j, 2, b(p.trim)); hh(-12, j, 3, g.r("campfire")); }
        for (int j : new int[]{-3, 3}) hh(-13, j, 2, candle(4));
        // Six colonnes, socle et chapiteau
        for (int i : new int[]{-7, 1, 9}) for (int j : new int[]{-8, 8}) {
            int top = 0;
            while (c.in.contains(k3(hx(i, j), c.y2 + top + 1, hz(i, j)))) top++;
            for (int y = 0; y <= top; y++) h(i, j, y, y == 0 || y == top ? b(p.trim) : pillar());
            for (Direction d : Direction.Plane.HORIZONTAL) {
                int x = hx(i, j) + d.getStepX(), z = hz(i, j) + d.getStepZ();
                for (int y : new int[]{c.y2, c.y2 + top}) if (free(x, y, z)) {
                    g.put(x, y, z, y == c.y2 ? stair(d.getOpposite()) : stair(d.getOpposite()).setValue(StairBlock.HALF, net.minecraft.world.level.block.state.properties.Half.TOP));
                    used.add(k3(x, y, z));
                }
                if (free(x, c.y2 + 4, z) && c.hall.contains(FortressGen.xz(x, z)) && d.getAxis() == c.dirA(1).getAxis()) hangAt(x, c.y2 + 4, z, g.theme.wallTorch().setValue(WallTorchBlock.FACING, d));
            }
        }
        // Sarcophages des gardes entre les colonnes ; ils s'en relèvent pendant le combat
        for (int i : new int[]{-3, 5}) for (int j : new int[]{-9, 9}) {
            for (int k = -1; k <= 1; k++) {
                h(i + k, j, 0, b(k == 0 ? p.wall : p.trim));
                h(i + k, j, 1, k == -1 ? stair(c.dirA(-1)) : slab(false));
            }
            guards.add(new int[]{hx(i, j - 3 * Integer.signum(j)), c.y2, hz(i, j - 3 * Integer.signum(j))});
        }
        // Tapis de l'entrée au cercle
        for (int i = 6; i <= 17; i++) if (Math.abs(i - 10) > 1) hh(i, 0, 0, b(p.carpet));
        // Fenêtres à barreaux
        for (int[] q : c.windows) for (int e = -1; e <= 1; e++) for (int y = 0; y <= (e == 0 ? 3 : 2); y++) bars(q[0] + q[3] * e, q[1] + q[2] * e, q[4] + y);
        // Lustres
        for (int[] e : new int[][]{{-6, 0}, {6, 0}, {0, 5}, {0, -5}, {13, 4}, {13, -4}, {-11, 0}}) lamp(HA + e[0], e[1] + 4 * c.t, c.y2 + 6);
        // Trouvailles du thème, ossements et toiles au pied des murs
        for (int i = -L; i <= L; i++) for (int j = -W; j <= W; j++) {
            double e = CryptPass.hallIn(HA + i, j);
            if (e < 0.62 || e > 1 || i > 12 && Math.abs(j) < 4 || i < -9 && Math.abs(j) < 7 || r.nextInt(5) > 1) continue;
            int n = 1 + r.nextInt(e > 0.8 ? 3 : 1);
            switch (r.nextInt(7)) {
                case 0, 1, 2 -> { for (int y = 0; y < n; y++) if (!h(i, j, y, b(p.accent))) break; if ("rift".equals(th)) hh(i, j, n, b(Blocks.AMETHYST_CLUSTER)); }
                case 3 -> { if (h(i, j, 0, bone(Direction.Axis.Y))) hh(i, j, 1, skull()); }
                case 4 -> hh(i, j, 0, candle(1 + r.nextInt(4)));
                case 5 -> hh(i, j, 0, b(Blocks.DECORATED_POT));
                default -> hh(i, j, 0, b(Blocks.COBWEB));
            }
        }
    }
}
