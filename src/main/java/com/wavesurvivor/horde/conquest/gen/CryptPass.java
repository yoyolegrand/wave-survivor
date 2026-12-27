package com.wavesurvivor.horde.conquest.gen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * 2.4 — LA CRYPTE : donjon facultatif sous l'île, environ 1 forteresse de montagne sur 3 (jamais la première ni un château de Boss).
 * Un mausolée sur les pentes ouvre sur un escalier, puis un puits où les marches tournent autour d'un pilier. En bas : une rotonde et deux
 * ailes de une à trois salles. Un sceau dans chaque aile ; les deux lèvent la grille de la rotonde, un grand escalier descend à la crypte du
 * gardien, dont les fenêtres donnent sur le vide. L'île est creuse : la crypte bâtit ses propres murs et la roche est renflée dessous pour
 * l'envelopper. Repère : a = vers la grille depuis le milieu de la rotonde, w = de côté. Décor : {@link CryptDecor} ; règles en jeu :
 * {@code ConquestCrypt}. Tirages dérivés : le plan de la forteresse ne change pas.
 */
final class CryptPass {

    static final int G = FortressGen.G;
    /** Profondeur du premier niveau sous le sol du mausolée, et du second sous le premier. */
    private static final int D1 = 14, D2 = 16;
    /** Milieu de la grande crypte (a), demi-longueur, demi-largeur. */
    static final int HA = -12, HL = 17, HW = 13;

    private static final int[] LENS = {4, 7, 11, 16, 22, 28, 35};

    final FortressGen g;
    VisitPass v;
    final Random r;
    final long seed;
    private final MountainShaper m;

    // ─── Place retenue ───
    VisitPass.Site s;
    /** Côté du puits, sortie de côté ou de face, longueur du couloir, côté du second escalier. */
    int q, mode, len, t;
    /** Pieds : mausolée, premier niveau, grande crypte. */
    int f, y1, y2;
    /** Une salle : milieu, usage, allées vers ses portes {da, dw}. */
    static final class Rm {
        final int a, w;
        final List<int[]> doors = new ArrayList<>();
        String kind = "";
        boolean seal;
        final Set<Long> cells = new HashSet<>();

        Rm(int a, int w) { this.a = a; this.w = w; }
    }
    List<Rm> rooms = new ArrayList<>();
    /** Cases vides de la crypte ; embouchures des fenêtres (laissées ouvertes) ; cases de la grande salle. */
    final Set<Long> in = new HashSet<>(), open = new HashSet<>(), hall = new HashSet<>();
    /** Fenêtres : {a, w} de la première case et sens. */
    final List<int[]> windows = new ArrayList<>();

    CryptPass(FortressGen g, long seed) {
        this.g = g;
        this.m = g.mountainShaper;
        this.seed = seed ^ 0xC27B7L;
        this.r = new Random((seed ^ 0xC27B7L) * 0x9E3779B97F4A7C15L);
        this.v = new VisitPass(g, this.seed);
    }

    static long k3(int x, int y, int z) { return BlockPos.asLong(x, y, z); }

    /** Premier temps, avant le modelé du terrain : choisit la place et la réserve. */
    void run() {
        boolean draw = r.nextInt(5) < 2;   // une place manque environ une fois sur sept : au bout du compte, une forteresse sur trois
        if (!FortressGen.forceCrypt && (!draw || g.n < 2)) return;
        v.survey();
        if (!place()) return;
        ready = true;
        v.reserve(s);
        for (int w = 6; w <= 14; w++) for (int u = -5; u <= 5; u++) g.visitCols.add(FortressGen.xz(s.X(u, w), s.Z(u, w)));   // terrain au-dessus du puits
    }

    private boolean ready;

    /** Second temps, une fois le terrain modelé (il retaille le dessous des bords) : creuse, mure et décore. */
    void dig() {
        if (!ready) return;
        v = new VisitPass(g, seed);
        v.survey();
        cells();
        bulge();
        windows();
        Set<Long> lost = new HashSet<>(filled);
        lost.addAll(in);
        lost.addAll(open);
        g.attach.removeIf(o -> lost.contains(k3(o.x(), o.y(), o.z())));   // lianes et racines du bord noyées dans la roche
        for (long k : in) v.air(BlockPos.getX(k), BlockPos.getY(k), BlockPos.getZ(k));
        for (long k : open) v.air(BlockPos.getX(k), BlockPos.getY(k), BlockPos.getZ(k));
        CryptDecor d = new CryptDecor(this);
        d.walls();
        v.ground(s, 8);
        for (long k : in) v.air(BlockPos.getX(k), BlockPos.getY(k), BlockPos.getZ(k));   // le sol du mausolée ne rebouche pas l'escalier
        d.build();
        v.tidy();
        v.flush();
    }

    private final Set<Long> filled = new HashSet<>();

    /** Profondeur réelle d'une colonne de l'île (0 = pas d'île ici). */
    private int real(int x, int z) {
        if (m.depth(x, z) <= 0) return 0;
        int y = G - 60;
        while (y < G && g.emptyAny(x, y, z)) y++;
        return Math.max(0, G - 1 - y);
    }

    // ─── Repères ───

    /** Repère du mausolée : u de côté (le puits part du côté q), d vers l'intérieur. */
    int SX(int u, int d) { return s.X(q * u, d); }

    int SZ(int u, int d) { return s.Z(q * u, d); }

    private int C() { return len + 5; }

    int X(int a, int w) { int U = a + C(); return mode == 0 ? SX(-4 - U, 8 + w) : SX(-2 + w, 6 - U); }

    int Z(int a, int w) { int U = a + C(); return mode == 0 ? SZ(-4 - U, 8 + w) : SZ(-2 + w, 6 - U); }

    Direction dirA(int sign) { return Direction.fromDelta((X(1, 0) - X(0, 0)) * sign, 0, (Z(1, 0) - Z(0, 0)) * sign); }

    Direction dirW(int sign) { return Direction.fromDelta((X(0, 1) - X(0, 0)) * sign, 0, (Z(0, 1) - Z(0, 0)) * sign); }

    Direction dirU(int sign) { return Direction.fromDelta((SX(1, 0) - SX(0, 0)) * sign, 0, (SZ(1, 0) - SZ(0, 0)) * sign); }

    /** Vers l'intérieur du mausolée (1) ou vers sa porte (−1). */
    Direction dirD(int sign) { return Direction.fromDelta(-s.dx() * sign, 0, -s.dz() * sign); }

    // ─── Place ───

    private boolean place() {
        List<VisitPass.Site> all = new ArrayList<>();
        for (int x = v.x0 + 8; x < v.x0 + v.nx - 8; x++) for (int z = v.z0 + 8; z < v.z0 + v.nz - 8; z++) {
            if (v.banned(x, z)) continue;
            for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                VisitPass.Site c = v.site(x, z, d[0], d[1]);
                if (c == null || c.f() > G + 6 || !roofed(c)) continue;   // au pied des pentes, le puits sous la terre
                all.add(new VisitPass.Site(c.x(), c.z(), c.dx(), c.dz(), c.f(), c.cost() + (c.f() - G) * 3 + r.nextInt(16)));
            }
        }
        g.cryptSites = all.size();
        all.sort(Comparator.comparingDouble(VisitPass.Site::cost));
        int tries = 0;
        for (VisitPass.Site c : all) {
            if (++tries > 160) return false;
            s = c;
            f = c.f();
            y1 = f - D1;
            y2 = y1 - D2;
            List<int[]> forms = new ArrayList<>();
            for (int a = -1; a <= 1; a += 2) for (int b = 0; b <= 1; b++) for (int l : LENS) forms.add(new int[]{a, b, l});
            Collections.shuffle(forms, r);
            for (int[] o : forms) {
                q = o[0]; mode = o[1]; len = o[2];
                for (int k = 0; k < 2; k++) {
                    t = k == 0 ? 1 : -1;
                    if (fits()) return true;
                }
            }
        }
        return false;
    }

    /** Le terrain couvre le puits, et rien n'est bâti dessus. */
    private boolean roofed(VisitPass.Site c) {
        for (int w = -2; w <= 14; w++) for (int u = -5; u <= 5; u++) if (g.visitCols.contains(FortressGen.xz(c.X(u, w), c.Z(u, w)))) return false;
        for (int w = 7; w <= 14; w++) for (int u = -4; u <= 4; u++) {
            int x = c.X(u, w), z = c.Z(u, w), y = v.surf(x, z);
            if (y == Integer.MIN_VALUE || y < c.f() - 2 || v.banned(x, z)) return false;
        }
        return true;
    }

    /** Colonne utilisable : dans l'île, hors de la grotte secrète. */
    private boolean col(int a, int w, int need) {
        int x = X(a, w), z = Z(a, w);
        return m.depth(x, z) >= need && !v.caveAt(x, z);
    }

    private boolean fits() {
        for (int a = -C(); a <= 20; a++) for (int w = -2; w <= 6; w++) if (!col(a, w * t, 3)) return false;
        for (int a = HA - HL - 2; a <= HA + HL + 2; a++) for (int w = -HW - 2; w <= HW + 2; w++) if (hallIn(a, w) > 1.3) continue; else if (!col(a, w + 4 * t, 6)) return false;
        rooms.clear();
        for (int side : new int[]{1, -1}) {
            List<Rm> wing = new ArrayList<>();
            Rm first = room(0, 15 * side);
            if (first == null) return false;
            first.doors.add(new int[]{0, -side});
            wing.add(first);
            List<Integer> ds = new ArrayList<>(List.of(1, -1));
            Collections.shuffle(ds, r);
            int more = r.nextInt(5) == 0 ? 0 : r.nextInt(3) == 0 ? 2 : 1;
            for (int d : ds) {
                if (more == 0) break;
                Rm o = room(14 * d, 15 * side);
                if (o == null) continue;
                more--;
                o.doors.add(new int[]{-d, 0});
                first.doors.add(new int[]{d, 0});
                wing.add(o);
            }
            wing.get(wing.size() - 1).seal = true;   // le sceau attend au bout de l'aile
            rooms.addAll(wing);
        }
        return rooms.size() >= 3;
    }

    private Rm room(int a, int w) {
        for (int da = -6; da <= 6; da++) for (int dw = -6; dw <= 6; dw++) if (!col(a + da, w + dw, 4)) return null;
        return new Rm(a, w);
    }

    /** Place dans la grande salle : sous 1, à l'intérieur ({@code w} compté depuis son axe). */
    static double hallIn(int a, int w) { return Math.pow(Math.abs(a - HA) / (HL + 0.3), 2.6) + Math.pow(Math.abs(w) / (HW + 0.3), 2.6); }

    // ─── Volumes ───

    private void dig(int x, int y, int z) { in.add(k3(x, y, z)); }

    void box(int a0, int a1, int w0, int w1, int lo, int hi) {
        for (int a = Math.min(a0, a1); a <= Math.max(a0, a1); a++) for (int w = Math.min(w0, w1); w <= Math.max(w0, w1); w++) for (int y = lo; y <= hi; y++) dig(X(a, w), y, Z(a, w));
    }

    /** Couloir de trois de large, voûté. */
    private void hallway(int a0, int a1, int w0, int w1, int y) {
        boolean alongA = Math.abs(a1 - a0) > Math.abs(w1 - w0);
        for (int e = -1; e <= 1; e++) box(alongA ? a0 : a0 + e, alongA ? a1 : a1 + e, alongA ? w0 + e : w0, alongA ? w1 + e : w1, y, y + (e == 0 ? 3 : 2));
    }

    /** Les marches du puits, dans l'ordre : {u, d, pieds} ; les paliers n'y sont pas. */
    final List<int[]> flight = new ArrayList<>();

    private void cells() {
        // Escalier du mausolée : trois de large, cinq marches
        for (int d = 2; d <= 6; d++) for (int u = -1; u <= 1; u++) for (int y = f - d + 1; y <= (d == 6 ? f - 2 : f + 2); y++) dig(SX(u, d), y, SZ(u, d));
        // Puits de 7 × 7 autour d'un pilier : palier d'arrivée, puis trois volées de trois marches
        for (int u = -3; u <= 3; u++) for (int d = 7; d <= 8; d++) for (int y = f - 5; y <= f - 2; y++) dig(SX(u, d), y, SZ(u, d));
        for (int k = 0; k < 3; k++) for (int e = 0; e <= 1; e++) {
            step(2 + e, 9 + k, f - 6 - k);
            step(1 - k, 12 + e, f - 9 - k);
            step(-2 - e, 11 - k, f - 12 - k);
        }
        for (int e = 0; e <= 1; e++) for (int o = 0; o <= 1; o++) {
            for (int y = f - 8; y <= f - 2; y++) dig(SX(2 + e, 12 + o), y, SZ(2 + e, 12 + o));
            for (int y = f - 11; y <= f - 2; y++) dig(SX(-2 - e, 12 + o), y, SZ(-2 - e, 12 + o));
        }
        for (int u = -3; u <= -1; u++) for (int d = 7; d <= 8; d++) for (int y = y1; y <= y1 + 3; y++) dig(SX(u, d), y, SZ(u, d));   // sortie, sous le palier d'arrivée
        // Couloir, rotonde, ailes
        hallway(-C(), -6, 0, 0, y1);
        for (int a = -5; a <= 5; a++) for (int w = -5; w <= 5; w++) {
            int e = Math.abs(a) + Math.abs(w);
            if (e > 7) continue;
            for (int y = y1; y <= y1 + (e <= 3 ? 6 : e <= 5 ? 5 : 4); y++) dig(X(a, w), y, Z(a, w));
        }
        for (Rm o : rooms) {
            for (int a = -4; a <= 4; a++) for (int w = -4; w <= 4; w++) {
                int e = Math.max(Math.abs(a), Math.abs(w));
                if (Math.abs(a) == 4 && Math.abs(w) == 4) continue;   // piliers d'angle
                for (int y = y1; y <= y1 + (e == 4 ? 3 : 4); y++) {
                    dig(X(o.a + a, o.w + w), y, Z(o.a + a, o.w + w));
                    o.cells.add(k3(X(o.a + a, o.w + w), y, Z(o.a + a, o.w + w)));
                }
            }
            int sg = Integer.signum(o.w);
            if (o.a == 0) hallway(0, 0, 6 * sg, 10 * sg, y1);
            else hallway(5 * Integer.signum(o.a), 9 * Integer.signum(o.a), o.w, o.w, y1);
        }
        // Grand escalier : une volée, un palier, demi-tour, une seconde volée
        box(6, 8, -1, 1, y1, y1 + 3);
        for (int k = 1; k <= 8; k++) box(8 + k, 8 + k, -1, 1, y1 - k, y1 - k + 4);
        box(17, 19, -1, 1, y1 - 8, y1 - 4);
        box(17, 19, 2 * t, 5 * t, y1 - 8, y1 - 4);
        for (int k = 1; k <= 8; k++) box(17 - k, 17 - k, 3 * t, 5 * t, y1 - 8 - k, y1 - 8 - k + 4);
        box(5, 8, 3 * t, 5 * t, y2, y2 + 3);
        // Grande crypte, voûtée
        for (int a = HA - HL; a <= HA + HL; a++) for (int w = -HW; w <= HW; w++) {
            double e = hallIn(a, w);
            if (e > 1) continue;
            int h = 4 + (int) Math.round(7.4 * Math.sqrt(Math.max(0, 1 - Math.pow(w / (HW + 0.8), 2))) * Math.min(1, Math.sqrt(Math.max(0, 1 - Math.pow((a - HA) / (HL + 0.8), 2))) + 0.35));
            for (int y = y2; y < y2 + Math.min(12, h); y++) dig(X(a, w + 4 * t), y, Z(a, w + 4 * t));
            hall.add(FortressGen.xz(X(a, w + 4 * t), Z(a, w + 4 * t)));
        }
    }

    private void step(int u, int d, int feet) {
        for (int y = feet; y <= f - 2; y++) dig(SX(u, d), y, SZ(u, d));
        flight.add(new int[]{u, d, feet});
    }

    // ─── Roche ───

    /** Renfle le dessous de l'île autour des salles (la coque seule : l'île est creuse). */
    private void bulge() {
        List<double[]> blobs = new ArrayList<>();   // a, w, demi-longueurs, profondeur, étendue du raccord
        int d1 = G - y1 + 4, d2 = G - y2 + 4;
        blobs.add(new double[]{HA, 4 * t, HL + 3, HW + 3, d2, 15});
        blobs.add(new double[]{13, 2 * t, 9, 7, d2 - 4, 13});
        blobs.add(new double[]{0, 0, 8, 8, d1, 10});
        blobs.add(new double[]{-(C() + 5) / 2.0, 0, (C() - 5) / 2.0 + 2, 4, d1 - 1, 8});   // couloir
        blobs.add(new double[]{-C() - 1, mode == 0 ? 2 : 1, 7, 7, d1 - 1, 8});             // puits
        for (Rm o : rooms) blobs.add(new double[]{o.a, o.w, 7, 7, d1, 10});
        int R = Math.max(48, C() + 26);
        int cx = X(0, 0), cz = Z(0, 0);
        int[][] now = new int[2 * R + 3][2 * R + 3], was = new int[2 * R + 3][2 * R + 3];
        boolean ns = dirA(1).getAxis() == Direction.Axis.Z;
        for (int i = 0; i < now.length; i++) for (int j = 0; j < now.length; j++) {
            int x = cx - R - 1 + i, z = cz - R - 1 + j, old = real(x, z);
            now[i][j] = was[i][j] = old;
            if (old <= 0) continue;
            double best = 0;
            for (double[] o : blobs) {
                double ox = Math.abs(x - X((int) Math.round(o[0]), (int) o[1])), oz = Math.abs(z - Z((int) Math.round(o[0]), (int) o[1]));
                double ra = ns ? oz / o[2] : ox / o[2], rw = ns ? ox / o[3] : oz / o[3], rho = Math.pow(Math.pow(ra, 2.6) + Math.pow(rw, 2.6), 1 / 2.6);
                double e = Math.min(1, Math.max(0, (rho - 1) * Math.min(o[2], o[3]) / o[5] + (IslandShaper.noise(x * 0.13, z * 0.13, seed) - 0.5) * 0.35));
                if (rho <= 1) e = 0;
                best = Math.max(best, o[4] * (1 - e * e * (3 - 2 * e)));
            }
            if (best < 4) continue;
            double tip = IslandDecor.spike(x, z, seed, 13, 16) * Math.min(1, best / d2);
            now[i][j] = Math.max(old, (int) Math.round(best + (IslandShaper.noise(x * 0.21, z * 0.21, seed + 5) - 0.5) * 3 + tip));
        }
        for (int i = 1; i < now.length - 1; i++) for (int j = 1; j < now.length - 1; j++) {
            int x = cx - R - 1 + i, z = cz - R - 1 + j, dp = now[i][j];
            if (dp <= 0) continue;
            int mn = Math.min(Math.min(now[i + 1][j], now[i - 1][j]), Math.min(now[i][j + 1], now[i][j - 1]));
            boolean grew = dp > was[i][j] || now[i + 1][j] != was[i + 1][j] || now[i - 1][j] != was[i - 1][j] || now[i][j + 1] != was[i][j + 1] || now[i][j - 1] != was[i][j - 1];
            if (!grew) continue;
            for (int y = G - 1 - dp; y <= G - 1 - Math.min(dp, mn + 1); y++) {
                if (!v.solid(x, y, z)) g.put(x, y, z, rock(x, y, z));
                filled.add(k3(x, y, z));
            }
        }
        for (int i = 1; i < now.length - 1; i++) for (int j = 1; j < now.length - 1; j++) m.deepen(cx - R - 1 + i, cz - R - 1 + j, now[i][j]);
    }

    BlockState rock(int x, int y, int z) {
        BlockState[] soil = g.islandSoil();
        return IslandShaper.noise(x * 0.3 + y * 0.2, z * 0.3 - y * 0.11, 6) < 0.6 ? g.mb("m_rock", soil[2]) : g.mb("m_rock2", soil[3]);
    }

    /** Fenêtres de la grande crypte : un conduit jusqu'au vide, là où la roche n'est pas trop épaisse. */
    private void windows() {
        for (int[] o : new int[][]{{HA + 4, 1}, {HA - 4, 1}, {HA + 4, -1}, {HA - 4, -1}, {HA + 11, -t}}) {
            int w = o[1];
            while (hallIn(o[0], w) <= 1 && hallIn(o[0] + 1, w) <= 1 && hallIn(o[0] - 1, w) <= 1) w += o[1];
            tunnel(o[0], w + 4 * t, 0, o[1], y2 + 3);
        }
        int a = HA;
        while (hallIn(a, 1) <= 1) a--;
        tunnel(a, 4 * t, -1, 0, y2 + 5);
    }

    private void tunnel(int a, int w, int da, int dw, int y) {
        int n = 0;
        while (n < 15) {
            boolean out = true;
            for (int e = -1; e <= 1; e++) {
                int x = X(a + da * n + dw * e, w + dw * n + da * e), z = Z(a + da * n + dw * e, w + dw * n + da * e);
                out &= y + 3 < G - 1 - real(x, z);
            }
            if (out) break;
            n++;
        }
        if (n == 15 || n < 2) return;
        for (int k = 0; k <= n + 1; k++) for (int e = -1; e <= 1; e++) for (int h = 0; h <= (e == 0 ? 3 : 2); h++) {
            long c = k3(X(a + da * k + dw * e, w + dw * k + da * e), y + h, Z(a + da * k + dw * e, w + dw * k + da * e));
            if (k < n) in.add(c); else open.add(c);
        }
        windows.add(new int[]{a, w, da, dw, y});
    }
}
