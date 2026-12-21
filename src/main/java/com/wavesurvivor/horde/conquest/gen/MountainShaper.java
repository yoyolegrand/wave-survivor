package com.wavesurvivor.horde.conquest.gen;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Random;

/**
 * 2.3 — RELIEF DES FORTERESSES EN MONTAGNE (fiche docs/conquete/montagne/FICHE_MONTAGNE.md §2 ; la maquette
 * reference/maquette_gen.js › sceneMontagne fait foi). Carte de hauteur {@code TT} (au-dessus de la dalle du rez-de-chaussée)
 * et profondeur d'île {@code DEP}, en 2D : forme de base, entaille (plafonds), puis dans cet ordre : plancher requis, lissage
 * (aucune pente > 1,2), relief irrégulier, éboulis. Construite en coque (surface seulement).
 * <p>Repère : maquette y = 0 = dessus de l'île = {@code G − 1} dans le générateur ; un bloc de montagne en maquette y est posé en
 * {@code G − 1 + y}. Les étages occupent {@code 8f .. 8f + 7} (maquette) comme dans la fiche.
 */
public final class MountainShaper {

    /** Une zone plate, plafonnée au sol de l'île (cour, clairière annexe, allée) : jamais d'éboulis dessus. */
    public interface Flat { boolean test(int x, int z); }

    // ─── Paramètres ───
    final int X0, XE, Z0, ZE, F, W, D, XC, WC, zLimit;
    final boolean fall;
    /** Façade visible de chaque étage {x, z}. */
    final int[][] sk;
    /** Emprise réelle de chaque étage {xa, xb, za, zb}. */
    final int[][] rect;
    final double sumX, sumZ, sumR;
    final Flat flat;
    final long seed;
    /** Pyramide : étendue {x0, x1} de la façade visible de chaque étage (null = gradins / falaise). */
    final int[][] pyr;
    /** Entailles supplémentaires {x, z, rayon, plafond} (donjon du sommet). */
    final java.util.List<double[]> caps;

    // ─── Résultat ───
    final int xmin, xmax, zmin, zmax, nz;
    final short[] TT, DEP;
    final byte[] CV, FB;
    /** Cour, clairière annexe et allées (dégagées au sol, jamais d'éboulis dessus). */
    private byte[] OP;
    /** Contrôles (gencheck) : pentes > 2 hors zones plafonnées et bande, pente maximale. */
    public int steepCells;
    public double maxSlope;

    MountainShaper(int X0, int XE, int Z0, int ZE, int F, int W, int XC, boolean fall, int[][] sk, int[][] rect,
                   double sumX, double sumZ, double sumR, int zLimit, Flat flat, long seed) {
        this(X0, XE, Z0, ZE, F, W, XC, fall, sk, rect, sumX, sumZ, sumR, zLimit, flat, seed, null, java.util.List.of());
    }

    MountainShaper(int X0, int XE, int Z0, int ZE, int F, int W, int XC, boolean fall, int[][] sk, int[][] rect,
                   double sumX, double sumZ, double sumR, int zLimit, Flat flat, long seed, int[][] pyr, java.util.List<double[]> caps) {
        this.pyr = pyr;
        this.caps = caps;
        this.X0 = X0; this.XE = XE; this.Z0 = Z0; this.ZE = ZE; this.F = F; this.W = W; this.D = Math.max(1, (ZE - Z0 + 1) / 24);
        this.XC = XC; this.WC = Math.max(16, (int) Math.round((XE - X0) * 0.22));
        this.fall = fall; this.sk = sk; this.rect = rect; this.sumX = sumX; this.sumZ = sumZ; this.sumR = sumR;
        this.zLimit = zLimit; this.flat = flat; this.seed = seed;
        this.xmin = X0 - 90; this.xmax = XE + 90; this.zmin = Z0 - 96; this.zmax = Math.min(ZE + 96, zLimit);
        this.nz = zmax - zmin + 1;
        int n = (xmax - xmin + 1) * nz;
        TT = new short[n];
        DEP = new short[n];
        CV = new byte[n];
        FB = new byte[n];
        shape();
    }

    private int I(int x, int z) { return (x - xmin) * nz + (z - zmin); }

    private double n2(double x, double z, int s) { return IslandShaper.noise(x, z, seed + s * 7919L); }

    /** Hauteur (maquette) d'une colonne, 0 hors carte. */
    public int top(int x, int z) { return x < xmin || x > xmax || z < zmin || z > zmax ? 0 : TT[I(x, z)]; }

    public int depth(int x, int z) { return x < xmin || x > xmax || z < zmin || z > zmax ? 0 : DEP[I(x, z)]; }

    boolean capped(int x, int z) { return x >= xmin && x <= xmax && z >= zmin && z <= zmax && CV[I(x, z)] != 0; }

    /** Hauteur de la façade visible à la profondeur z (fiche §2.2). */
    private int Pz(int z) {
        if (fall) return 8 * F + 8;
        int p = 8;
        for (int f = 1; f < F; f++) if (z <= sk[f][1]) p = 8 * f + 8;
        return p;
    }

    // ─── Forme de base, entaille, passes ───

    private void shape() {
        double icx = (X0 + XE) / 2.0, icz = (Z0 + ZE) / 2.0 + 4, IR = Math.max(W, D) * 24 / 2.0 + 62;
        int[] skT = sk[F - 1];
        int[] top = rect[F - 1];
        int ZL = Math.max(Z0, skT[1] - 18);
        double[][] pk = {{XE - 4, Z0 - 26, 8 * F + 54 + W * 4, 62}, {X0 + 8, Z0 - 22, 8 * F + 36, 56}};
        double pkx = (X0 + XE) / 2.0 + 8, pkz = Z0 - 12, Hp = 8 * F + 46 + W * 4, Rm = (ZE - pkz) * Hp / (Hp - 16) * 1.05;
        int N = TT.length;
        short[] RQ = new short[N];
        // Cour, clairière annexe et allées : dégagées au sol. La remontée autour vient du lissage (1,2 par bloc) ; pas de plafond en
        // rampe ici (il trouait la coque des étages) ; seuls les éboulis sont interdits sur ces cases (ils bouchaient l'allée).
        byte[] open = OP = new byte[N];
        for (int x = xmin; x <= xmax; x++)
            for (int z = zmin; z <= zmax; z++) {
                boolean court = z > ZE && (fall ? Math.abs(x - XC) <= WC + (z - ZE - 1) * 0.9 : x >= X0 - 1 && x <= XE + 1);
                int id = I(x, z);
                open[id] = (byte) (court || flat.test(x, z) ? 1 : 0);
            }
        for (int x = xmin; x <= xmax; x++)
            for (int z = zmin; z <= zmax; z++) {
                double d = Math.hypot(x - icx, (z - icz) * 0.9);
                // l'île rentre avant le pont (la forteresse suivante s'accroche là) : coupe arrondie et irrégulière, jamais en ligne droite
                double zc = zLimit - 20 + (n2(x * 0.05, 0.5, 61) - 0.5) * 14;
                if (z > zc) d += (z - zc) * (z - zc) * 0.35;
                double rr = IR * (0.86 + n2(x * 0.03, z * 0.03, 41) * 0.28);
                if (d >= rr) continue;
                double t = 1 - d / rr;
                int id = I(x, z);
                // dessous en bol : bord fin qui s'épaissit en douceur, bosses lentes (plus de paroi verticale de 25 blocs au bord)
                DEP[id] = (short) Math.max(2, Math.round(2 + Math.pow(t, 1.35) * 30 + (n2(x * 0.12, z * 0.12, 42) - 0.5) * 8
                        + (n2(x * 0.04, z * 0.04, 43) - 0.5) * 10 * t));
                double edge = Math.min(1, Math.pow(Math.max(0, (rr - d) / 34), 0.8));
                int dxo = x < X0 ? X0 - x : x > XE ? x - XE : 0, dzo = z > ZE ? z - ZE : 0;
                double H = Math.max(0, Pz(Math.min(ZE, Math.max(z, Z0))) + 7 - Math.hypot(Math.max(0, dxo - 5), dzo) * 0.8);
                H = Math.max(H, Hp * (1 - Math.hypot((x - pkx) * 0.8, z - pkz) / Rm));   // grand cône
                for (double[] p : pk) H = Math.max(H, p[2] * Math.pow(Math.max(0, 1 - Math.hypot(x - p[0], (z - p[1]) * 1.1) / p[3]), 1.1));
                H += (n2(x * 0.045, z * 0.045, 45) - 0.5) * 16 + (n2(x * 0.14, z * 0.14, 46) - 0.5) * 5;
                H *= edge;
                if (x >= X0 - 2 && x <= XE + 2 && z >= Z0 - 2 && z <= ZE)   // plancher sur l'emprise
                    H = Math.max(H, fall ? 8 * F + 2 + (n2(x * 0.09, z * 0.09, 49) - 0.5) * 3 : Pz(Math.max(z, Z0)) + 3);
                // Entaille : plafonds
                int cy = 10000;
                if (fall) {
                    if (x >= top[0] && x <= top[1] && z >= ZE - 18 && z <= ZE) cy = Math.min(cy, 8 * F);
                } else {
                    for (int f = 1; f < F; f++) {
                        // pyramide : les coins coupés (hors de la façade visible de l'étage) restent en roche, jusqu'à l'étage du dessous + 3
                        boolean corner = pyr != null && (x < pyr[f][0] - 1 || x > pyr[f][1] + 1);
                        if (z > sk[f][1] && z <= ZE && x >= sk[f][0] - 1 && x <= XE + 1) cy = Math.min(cy, corner ? 8 * f + 4 : 8 * f);
                        if (x < sk[f][0] && x >= X0 - 1 && z >= ZL && z <= ZE) cy = Math.min(cy, pyr != null ? 8 * f + 4 : 8 * f);
                    }
                    if (x >= skT[0] && x <= XE && z >= Math.max(Z0, skT[1] - 18) && z <= skT[1]) cy = Math.min(cy, 8 * F);
                }
                if (Math.hypot(x - sumX, z - sumZ) <= sumR + 3) cy = Math.min(cy, 8 * F);   // arène du sommet, toujours à l'air libre
                for (double[] c : caps) if (Math.hypot(x - c[0], z - c[1]) <= c[2]) cy = Math.min(cy, (int) c[3]);   // entaille du donjon
                if (open[id] != 0) cy = 1;   // cour, clairière annexe et allées
                int rq = 0;
                for (int f = 0; f < F; f++) {
                    int[] l = rect[f];
                    if (x >= l[0] && x <= l[1] && z >= l[2] && z <= l[3]) rq = Math.max(rq, 8 * f + 7);
                }
                RQ[id] = (short) rq;
                int hv = (int) Math.round(H);
                if (fall && z >= ZE - 6 && z <= ZE && x >= X0 && x <= XE) {   // bande au-dessus de la façade (falaise)
                    FB[id] = 1;
                    hv = (int) Math.round(8 * F + 2 + (n2(x * 0.09, z * 0.09, 49) - 0.5) * 3);
                }
                // zone dégagée : toujours plafonnée (même si le relief y est nul), sinon le plancher requis la remplirait
                CV[id] = (byte) (cy - 1 < hv || open[id] != 0 ? 1 : 0);
                TT[id] = (short) Math.max(0, Math.min(hv, cy - 1));
            }
        passes(RQ);
        check();
    }

    private interface Visit { void at(int i, int n, double d); }

    /** Transformée de distance : 2 × (passe avant + passe arrière), 8 voisins (1 ou √2). */
    private void sweep(Visit f) {
        int N = TT.length, NX = xmax - xmin + 1;
        double s2 = Math.sqrt(2);
        for (int p = 0; p < 2; p++) {
            for (int i = 0; i < N; i++) {
                int xi = i / nz, zi = i % nz;
                if (xi > 0) {
                    f.at(i, i - nz, 1);
                    if (zi > 0) f.at(i, i - nz - 1, s2);
                    if (zi < nz - 1) f.at(i, i - nz + 1, s2);
                }
                if (zi > 0) f.at(i, i - 1, 1);
            }
            for (int i = N - 1; i >= 0; i--) {
                int xi = i / nz, zi = i % nz;
                if (xi < NX - 1) {
                    f.at(i, i + nz, 1);
                    if (zi < nz - 1) f.at(i, i + nz + 1, s2);
                    if (zi > 0) f.at(i, i + nz - 1, s2);
                }
                if (zi < nz - 1) f.at(i, i + 1, 1);
            }
        }
    }

    private int zOf(int i) { return i % nz + zmin; }

    private int xOf(int i) { return i / nz + xmin; }

    private void passes(short[] RQ) {
        int N = TT.length;
        final double k = 1.2;
        // 1. Plancher requis : plafond de chaque étage, bande de falaise, puis descente de 1,2 par bloc
        float[] RS = new float[N];
        for (int i = 0; i < N; i++) RS[i] = FB[i] != 0 ? Math.max(RQ[i], TT[i]) : RQ[i];
        sweep((i, n, d) -> {
            // en falaise, rien ne descend de la façade ou de la bande vers l'avant (la paroi reste verticale) ; depuis les flancs, si :
            // les éboulis recouvrent les côtés de la façade et il n'y a pas de marche de 15 blocs au bord de la grille
            if (fall && zOf(i) > ZE && (FB[n] != 0 || (zOf(n) <= ZE && xOf(n) >= X0 && xOf(n) <= XE))) return;
            if (CV[i] == 0 && RS[n] - k * d > RS[i]) RS[i] = (float) (RS[n] - k * d);
        });
        // 2.3.1 — Le plancher requis redescend aussi vers les zones dégagées (cour, clairière, allées) : sinon le lissage ne peut pas
        // descendre sous lui et les éboulis s'arrêtent en paroi verticale au bord de la zone plate (plaque de roche creuse devant la
        // façade, vue en falaise près de l'allée du jardin). Jamais sous les étages ni sur la bande de falaise.
        float[] DO = new float[N];
        for (int i = 0; i < N; i++) DO[i] = OP[i] != 0 ? 0 : 1e9f;
        sweep((i, n, d) -> { if (DO[n] + d < DO[i]) DO[i] = (float) (DO[n] + d); });
        for (int i = 0; i < N; i++)
            if (RQ[i] == 0 && FB[i] == 0 && OP[i] == 0) RS[i] = (float) Math.min(RS[i], k * DO[i]);
        // 2. Lissage : aucune pente plus raide que 1,2 (supprime les falaises brutales)
        float[] Lm = new float[N];
        // le plancher requis s'applique aussi aux cases trop basses (coque toujours au-dessus et autour des étages)
        for (int i = 0; i < N; i++) Lm[i] = DEP[i] != 0 && CV[i] == 0 ? Math.max(TT[i], RS[i]) : TT[i];
        sweep((i, n, d) -> {
            if (DEP[i] == 0 || CV[i] != 0) return;
            if (Lm[n] + k * d >= Lm[i]) return;
            if (FB[i] != 0 && zOf(n) > ZE) return;   // la bande de falaise ne s'efface pas depuis l'avant
            Lm[i] = (float) Math.max(RS[i], Lm[n] + k * d);
        });
        // 3. Relief irrégulier (±3 à 4,5), en fondu : nul au sol, sous le plancher requis et sur la bande ; jamais sous RS
        for (int i = 0; i < N; i++) {
            if (CV[i] != 0 || FB[i] != 0 || DEP[i] == 0) { TT[i] = (short) Math.max(0, Math.round(Lm[i])); continue; }
            int xi = i / nz, zi = i % nz;
            double j = (n2(xi * 0.13, zi * 0.13, 51) - 0.5) * 3 + (n2(xi * 0.05, zi * 0.05, 52) - 0.5) * 6;
            double fade = Math.min(1, Lm[i] / 6.0) * Math.max(0, Math.min(1, 1 - RS[i] / 6.0));
            Lm[i] = (float) Math.max(RS[i], Lm[i] + j * fade);
        }
        // lissage final : le bruit ne recrée pas de marche (> 1,2), toujours au-dessus du plancher requis
        sweep((i, n, d) -> {
            if (DEP[i] == 0 || CV[i] != 0) return;
            if (Lm[n] + k * d >= Lm[i]) return;
            if (FB[i] != 0 && zOf(n) > ZE) return;
            Lm[i] = (float) Math.max(RS[i], Lm[n] + k * d);
        });
        for (int i = 0; i < N; i++) if (CV[i] == 0 && FB[i] == 0 && DEP[i] != 0) TT[i] = (short) Math.max(0, Math.round(Lm[i]));
        // 4. Éboulis : la montagne retombe sur les cases plafonnées (pas sur l'allée d'entrée, le sommet, la cour de la falaise, les clairières)
        float[] U = new float[N];
        for (int i = 0; i < N; i++) U[i] = CV[i] != 0 ? -10000 : TT[i];
        final double k2 = 1.45;
        sweep((i, n, d) -> { if (CV[i] != 0 && U[n] - k2 * d > U[i]) U[i] = (float) (U[n] - k2 * d); });
        for (int i = 0; i < N; i++) {
            if (CV[i] == 0) continue;
            int x = xOf(i), z = zOf(i);
            if (fall && z > ZE) continue;
            if (z > ZE - 3 && Math.abs(x - XC) < 13) continue;
            if (OP[i] != 0) continue;   // cour entière, clairière, allées : rien ne retombe dessus
            if (Math.abs(z - sumZ) < sumR && Math.abs(x - sumX) < sumR) continue;
            boolean inCap = false;
            for (double[] c : caps) if (Math.hypot(x - c[0], z - c[1]) <= c[2]) inCap = true;
            if (inCap) continue;
            if (flat.test(x, z)) continue;
            int sp = (int) Math.round(U[i] + (n2(x * 0.2, z * 0.2, 48) - 0.5) * 5);
            if (sp > TT[i]) TT[i] = (short) sp;
        }
    }

    /** Contrôle des pentes (gencheck) : hors zones plafonnées et bande de falaise. */
    private void check() {
        steepCells = 0;
        maxSlope = 0;
        for (int x = xmin; x < xmax; x++)
            for (int z = zmin; z < zmax; z++) {
                int i = I(x, z);
                if (DEP[i] == 0 || CV[i] != 0 || FB[i] != 0) continue;
                for (int[] o : new int[][]{{1, 0}, {0, 1}}) {
                    int j = I(x + o[0], z + o[1]);
                    if (DEP[j] == 0 || CV[j] != 0 || FB[j] != 0) continue;
                    int s = Math.abs(TT[i] - TT[j]);
                    maxSlope = Math.max(maxSlope, s);
                    if (s > 2) steepCells++;
                }
            }
    }

    // ─── Matériaux et pose (coque) ───

    /** Palette de la montagne (rôles m_* du thème, fiche §6). */
    record Pal(BlockState top, BlockState rock, BlockState rock2, BlockState vein, BlockState itop, BlockState isub, BlockState istone,
               BlockState ideep, BlockState layer, double layerP, String themeId) {}

    /** Dessous de l'île à {@code k} blocs sous le dessus (épaisseur dp) : sous-sol, strates (andésite, tuf), cœur plus sombre au fond. */
    private BlockState under(Pal p, int x, int y, int z, int k, int dp) {
        if (k <= 2) return p.isub();
        if (dp > 8 && k > dp * 0.6) return p.ideep();
        if (p.istone().is(Blocks.STONE)) {
            int band = Math.floorMod(y + (int) Math.round((n2(x * 0.21, z * 0.21, 44) - 0.5) * 6), 7);
            if (band == 0) return Blocks.ANDESITE.defaultBlockState();
            if (band == 3) return Blocks.TUFF.defaultBlockState();
        }
        return p.istone();
    }

    private BlockState topAt(Pal p, int x, int y, int z) {
        if ("frost".equals(p.themeId()) && y <= 12) return rockAt(p, x, y, z);
        if ("nether".equals(p.themeId()) && IslandShaper.noise(x * 0.9, z * 0.9, seed + 5) >= 0.6) return Blocks.NETHERRACK.defaultBlockState();
        return p.top();
    }

    private static BlockState[] strata;

    static BlockState[] strata() {
        if (strata == null) strata = new BlockState[]{Blocks.ORANGE_TERRACOTTA.defaultBlockState(), Blocks.YELLOW_TERRACOTTA.defaultBlockState(),
                Blocks.WHITE_TERRACOTTA.defaultBlockState(), Blocks.RED_TERRACOTTA.defaultBlockState(), Blocks.TERRACOTTA.defaultBlockState(),
                Blocks.YELLOW_TERRACOTTA.defaultBlockState()};
        return strata;
    }

    private BlockState rockAt(Pal p, int x, int y, int z) {
        if ("desert".equals(p.themeId())) {   // strates horizontales décalées par un bruit lent
            int b = (int) Math.floor((y + n2(x * 0.04, z * 0.04, 3) * 4) / 3);
            return strata()[Math.floorMod(b, 6)];
        }
        double v = n2(x * 0.12 + y * 0.08, z * 0.12, 23);
        return v > 0.84 ? p.vein() : v > 0.62 ? p.rock2() : p.rock();
    }

    interface Sink { void set(int x, int y, int z, BlockState s); boolean empty(int x, int y, int z); }

    /** Pose la montagne et le corps de l'île (coque : seulement l'épaisseur visible). {@code base} = G − 1 (maquette y = 0). */
    void build(Sink out, int base, Pal p, Random rnd) {
        for (int x = xmin; x <= xmax; x++)
            for (int z = zmin; z <= zmax; z++) {
                int i = I(x, z);
                int dp = DEP[i];
                if (dp == 0) continue;
                // Île : bord plein (visible), dessus partout, coque du dessous
                boolean rim = depth(x + 1, z) == 0 || depth(x - 1, z) == 0 || depth(x, z + 1) == 0 || depth(x, z - 1) == 0;
                boolean grass = p.itop().is(Blocks.GRASS_BLOCK);
                if (rim) {
                    for (int y = -dp; y <= 0; y++) out.set(x, base + y, z, y == 0 ? p.itop() : under(p, x, base + y, z, -y, dp));
                } else {
                    out.set(x, base, z, p.itop());
                    out.set(x, base - 1, z, p.isub());
                    int mn = Math.min(Math.min(depth(x + 1, z), depth(x - 1, z)), Math.min(depth(x, z + 1), depth(x, z - 1)));
                    int hi = Math.max(-dp, -mn - 1);
                    for (int y = -dp; y <= Math.min(hi, -2); y++) out.set(x, base + y, z, under(p, x, base + y, z, -y, dp));
                }
                // dessous vivant : mousse et racines pendantes près du bord, grappes de stalactites au centre
                int bottom = base - dp;
                if (grass && dp <= 10 && rnd.nextDouble() < 0.33) out.set(x, bottom, z, Blocks.MOSS_BLOCK.defaultBlockState());
                if (grass && dp <= 5 && rnd.nextDouble() < 0.22 && out.empty(x, bottom - 1, z)) {
                    out.set(x, bottom, z, Blocks.ROOTED_DIRT.defaultBlockState());
                    out.set(x, bottom - 1, z, Blocks.HANGING_ROOTS.defaultBlockState());
                } else if (!rim && rnd.nextDouble() < 0.02 + 0.05 * Math.min(1, dp / 25.0)) {
                    int len = 1 + rnd.nextInt(2 + dp / 6);
                    for (int k2 = 1; k2 <= len; k2++) if (out.empty(x, bottom - k2, z)) out.set(x, bottom - k2, z, k2 == len ? p.istone() : p.ideep());
                    boolean drip = !"nether".equals(p.themeId()) && !"rift".equals(p.themeId());
                    if (drip && out.empty(x, bottom - len - 1, z))
                        out.set(x, bottom - len - 1, z, Blocks.POINTED_DRIPSTONE.defaultBlockState()
                                .setValue(net.minecraft.world.level.block.PointedDripstoneBlock.TIP_DIRECTION, net.minecraft.core.Direction.DOWN)
                                .setValue(net.minecraft.world.level.block.PointedDripstoneBlock.THICKNESS, net.minecraft.world.level.block.state.properties.DripstoneThickness.TIP));
                }
                // Montagne : de max(1, voisin le plus bas + 1) jusqu'au sommet de la colonne
                int t = TT[i];
                if (t <= 0) continue;
                int nm = Math.min(Math.min(top(x + 1, z), top(x - 1, z)), Math.min(top(x, z + 1), top(x, z - 1)));
                for (int y = Math.min(t, Math.max(1, nm + 1)); y <= t; y++)
                    out.set(x, base + y, z, y == t ? topAt(p, x, y, z) : rockAt(p, x, y, z));
                // Couche d'usure (neige, mousse…) sur le dessus exposé
                boolean flatTop = top(x + 1, z) >= t && top(x - 1, z) >= t && top(x, z + 1) >= t && top(x, z - 1) >= t;   // pas de plaque sur les arêtes
                if (p.layer() != null && flatTop && rnd.nextDouble() < p.layerP() && out.empty(x, base + t + 1, z)) {
                    BlockState l = p.layer();
                    if (l.hasProperty(SnowLayerBlock.LAYERS)) l = l.setValue(SnowLayerBlock.LAYERS, rnd.nextDouble() < 0.6 ? 1 : 2);
                    out.set(x, base + t + 1, z, l);
                }
            }
    }


    /** Cases plates de l'île (hors montagne), assez loin du bord : arbres et pics du décor. */
    boolean openGround(int x, int z) {
        if (depth(x, z) < 8) return false;
        for (int dx = -4; dx <= 4; dx += 2) for (int dz = -4; dz <= 4; dz += 2) if (top(x + dx, z + dz) > 0) return false;
        return true;
    }

    /** Liste des colonnes sous la montagne (pour le contrôle des trous, gencheck). */
    void forEachColumn(java.util.function.BiConsumer<Integer, Integer> c) {
        for (int x = xmin; x <= xmax; x++) for (int z = zmin; z <= zmax; z++) if (TT[I(x, z)] > 0) c.accept(x, z);
    }
}
