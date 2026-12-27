package com.wavesurvivor.horde.conquest.gen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.AnvilBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.SkullBlock;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.WallBannerBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * 2.2 — GÉNÉRATEUR DE FORTERESSES de la Conquête : port Java de docs/conquete/generateur/fgen.py (DESIGN_CONQUETE.md §3.1).
 * Repère local : x vers la droite, y vers le haut, z vers l'avant (côté pont). Tout est calculé dans un tableau (aucun bloc posé ici) ;
 * {@link FortressBuilder} pose ensuite les blocs sur plusieurs ticks.
 *
 * Grille de cellules de 24 (une salle par cellule) ; salles 9 / 13 / 17 et galeries 9 × 21 ; étages de 8 (dalle + 6 + plafond) ;
 * couloirs 3 × 4 ; chaque étage recule d'une colonne ou d'une rangée (terrasses) ; escalier, salle d'objectif, salle du coffre,
 * salle secrète derrière un mur fissuré ; extérieur (pilastres, meurtrières, créneaux, tours, porte, île, pont) ; sommet (arène du boss).
 * Les « props » du prototype deviennent de vrais blocs : torches et bannières murales, feux de camp (braseros), chaînes, toiles, lanceurs…
 */
public final class FortressGen {

    /** MARGIN : place autour du bâtiment dans la grille (26 : tout le contour irrégulier de l'île y tient, sans être tranché). */
    public static final int CELL = 24, FH = 8, INNER = 6, MARGIN = 26, G = 40;

    public enum Kind { ENTRANCE, STAIRS, COMBAT, GALLERY, CHEST, SECRET, ALTAR, PRISONER, ELITE, TRAP,
        /** 2.2 — Salles utilitaires (sans monstres) : chapelle bénie / corrompue (statuette du Séraphin), salle d'enchantement, Forge de guerre. */
        CHAPEL_GRACE, CHAPEL_TAINT, ENCHANT, WARFORGE }

    /** Blocs du mod posés par la partie après la construction (le générateur ne connaît que les blocs vanilla) : {x, y, z, type, sens}. */
    public static final int U_SHRINE_GRACE = 0, U_SHRINE_TAINT = 1, U_WARFORGE = 2, U_LAPIS = 3,
            /** Établis d'Iron's Spells (posés seulement si le mod est installé). */
            U_IRONS_INSCRIPTION = 4, U_IRONS_SCROLL_FORGE = 5, U_IRONS_ANVIL = 6, U_IRONS_CAULDRON = 7;

    /** Objectifs d'étage (§3.3) ; ceux qui demandent une salle dédiée de 17 × 17 : ALTAR, PRISONER, ELITE, TRAP. */
    public enum Objective {
        CLEAR, ALTAR, PRISONER, ELITE, TRAP, TIMED;

        Kind room() {
            return switch (this) {
                case ALTAR -> Kind.ALTAR;
                case PRISONER -> Kind.PRISONER;
                case ELITE -> Kind.ELITE;
                case TRAP -> Kind.TRAP;
                default -> null;
            };
        }
    }

    public static final class Room {
        public final int ci, cj, k, cx, cz, y0;
        public Kind kind;
        public int sx, sz, dist;
        /** Directions des couloirs : {dx, dz}. */
        public final List<int[]> doors = new ArrayList<>();
        /** Salle d'escalier : rotation (quarts de tour) et retrait depuis le mur, choisis pour ne boucher aucune porte. */
        public int stairRot, stairInset;
        /** 2.2 — Salle d'escalier : variant tiré AVANT de construire l'escalier (son orientation et son retrait en dépendent). */
        Placement stairVariant;

        /**
         * Case de l'escalier en repère local : u le long du mur (-6..6), w depuis le mur (-6 = rangée contre le mur), puis rotation.
         * Rotation 0 = mur nord (porte (0,-1)), 1 = est, 2 = sud, 3 = ouest.
         */
        public int[] stairXZ(int u, int w) {
            w += stairInset;
            return switch (stairRot & 3) {
                case 1 -> new int[]{cx - w, cz + u};
                case 2 -> new int[]{cx - u, cz - w};
                case 3 -> new int[]{cx + w, cz - u};
                default -> new int[]{cx + u, cz + w};
            };
        }

        Room(int ci, int cj, int k, Kind kind) {
            this.ci = ci;
            this.cj = cj;
            this.k = k;
            this.kind = kind;
            this.cx = MARGIN + ci * CELL + CELL / 2;
            this.cz = MARGIN + cj * CELL + CELL / 2;
            this.y0 = G + k * FH;
        }

        public int a0() { return cx - sx / 2; }
        public int a1() { return cx + sx / 2; }
        public int b0() { return cz - sz / 2; }
        public int b1() { return cz + sz / 2; }

        boolean hasDoor(int dx, int dz) {
            for (int[] d : doors) if (d[0] == dx && d[1] == dz) return true;
            return false;
        }
    }

    /** Grille de couloir entre les salles {@code a} et {@code b} : barreaux (coordonnées locales). */
    public static final class Gate {
        public final Room a, b;
        public final List<int[]> bars = new ArrayList<>();
        /** Couloir le long de x (grille dans le plan x = {@link #at}) ou le long de z (plan z = at). */
        public boolean alongX;
        public int at;

        Gate(Room a, Room b) { this.a = a; this.b = b; }

        /** Salle du côté de la grille où se trouve le point (coordonnées locales). */
        public Room sideOf(double x, double z) {
            double p = alongX ? x : z, ca = alongX ? a.cx : a.cz;
            return (p < at + 0.5) == (ca < at) ? a : b;
        }

        public boolean contains(int x, int y, int z) {
            for (int[] p : bars) if (p[0] == x && p[1] == y && p[2] == z) return true;
            return false;
        }
    }

    public static final class Floor {
        public final int k, ox, oz, w, h;
        public final List<Room> rooms = new ArrayList<>();
        public final List<long[]> edges = new ArrayList<>();
        public long[] secret;   // {cellule hôte, cellule secrète}
        public long entrance, stairs;
        public Objective objective;
        /** Grille qui ferme le bas de l'escalier (coordonnées locales) : retirée quand l'objectif de l'étage est rempli. */
        public final List<int[]> lock = new ArrayList<>();
        /** Grilles des couloirs entre deux salles (clic droit pour ouvrir, si la salle de son côté est nettoyée). */
        public final List<Gate> gates = new ArrayList<>();

        Floor(int k, int[] rect) {
            this.k = k;
            this.ox = rect[0];
            this.oz = rect[1];
            this.w = rect[2];
            this.h = rect[3];
        }

        public Room room(Kind kind) {
            for (Room r : rooms) if (r.kind == kind) return r;
            return null;
        }
    }

    // ─── Variants de salles (2.2) ───

    /** Variant tiré pour une salle : le variant et sa rotation (quarts de tour dans le sens horaire). */
    public record Placement(RoomVariant variant, int rot) {}

    /** Tire un variant pour une salle (ou null = décor généré). Ne consomme le hasard que s'il existe des variants pour ce type. */
    public interface VariantPicker { Placement pick(Kind kind, int sx, int sz, String theme, Random rng); }

    /**
     * Plan des étages (éditeur : Conquête › Salles › Plan) : chance (%) d'une salle du trésor, d'une salle secrète, d'une salle utilitaire,
     * nombre de salles utilitaires par étage, poids des 4 sortes (enchantement, chapelle bénie, chapelle corrompue, Forge de guerre).
     * Les valeurs d'origine ne consomment pas de hasard en plus (plans identiques à avant).
     */
    public record Layout(int treasure, int secret, int utility, int utilityCount, int[] utilWeights) {
        public static final Layout DEFAULT = new Layout(100, 100, 100, 1, new int[]{30, 20, 20, 30});
    }

    public static volatile Layout layout = Layout.DEFAULT;

    private boolean roll(int pct) { return pct >= 100 || (pct > 0 && rng.nextInt(100) < pct); }

    /** Sélecteur installé par la partie (ConquestRooms) ; null = jamais de variant (tests hors jeu). */
    public static volatile VariantPicker picker;

    /** Mode « une salle seule » (édition d'un variant) : pas de tirage, variant imposé éventuel. */
    private boolean single;
    private Placement preset;

    /** Bloc « posé après le reste » (torches, bannières, chaînes, coffres…) : coordonnées locales + état. */
    public record Attach(int x, int y, int z, BlockState state, boolean connect) {}

    // ─── Données ───

    public final int n, floorsCount, gw, gh, sizeX, sizeY, sizeZ;
    public final FortressTheme theme;
    private Random rng;
    private final short[] vox;
    private final List<BlockState> palette = new ArrayList<>();
    private final Map<BlockState, Short> palIdx = new HashMap<>();
    public final List<Attach> attach = new ArrayList<>();
    /** Blocs utilitaires du mod à poser après la construction : {x, y, z, type (U_…), sens (0 nord, 1 est, 2 sud, 3 ouest)}. */
    public final List<int[]> utilities = new ArrayList<>();
    /** Positions des blocs à raccorder à leurs voisins (barrières, barreaux) une fois tout posé. */
    public final List<int[]> connectables = new ArrayList<>();
    public final List<Floor> floors = new ArrayList<>();
    /** 2.2 — Salles utilitaires déjà posées dans cette forteresse (chacune une seule fois). */
    private final java.util.EnumSet<Kind> usedUtil = java.util.EnumSet.noneOf(Kind.class);
    public final List<Room> rooms = new ArrayList<>();
    public final List<int[]> chests = new ArrayList<>(), dispensers = new ArrayList<>(), crackedWalls = new ArrayList<>();
    /** Dalles fissurées de la salle piégée (au-dessus de la lave) : elles cèdent sous les pieds. */
    public final List<int[]> trapTiles = new ArrayList<>();
    /** Sommet : centre (x, z), niveau du sol et rayon de l'arène. Pont : bout extérieur (x, y, z), où arrivent les joueurs. */
    public int summitX, summitZ, summitY;
    /** Rayon de l'arène du sommet (forteresse Boss du Seigneur de guerre : bien plus grande). */
    public final double summitR;
    /** Forteresse Boss (un seul étage, grande arène). */
    public final boolean boss;
    public int bridgeX, bridgeY, bridgeZ;

    public FortressGen(int n, FortressTheme theme, long seed, List<Objective> objectives) {
        this(n, theme, seed, objectives, 0);
    }

    /** @param floors nombre d'étages imposé (forteresse Boss : 1), 0 = selon n. */
    public FortressGen(int n, FortressTheme theme, long seed, List<Objective> objectives, int floors) {
        this(n, theme, seed, objectives, floors, false);
    }

    /** @param boss forteresse Boss : arène du sommet agrandie et fortifiée. */
    public FortressGen(int n, FortressTheme theme, long seed, List<Objective> objectives, int floors, boolean boss) {
        this(n, theme, seed, objectives, floors, boss, false);
    }

    /**
     * @param mountain 2.3 — forteresse encastrée dans la montagne (modèle tiré avec une graine dérivée) ; jamais pour la forteresse Boss.
     *                 Le plan des salles est le même avec ou sans (même seed, même plan).
     */
    public FortressGen(int n, FortressTheme theme, long seed, List<Objective> objectives, int floors, boolean boss, boolean mountain) {
        this.n = Math.max(1, n);
        this.model = forceClassic || boss || !mountain ? null : pickModel(theme, seed);
        this.living = model != null || boss && !forceClassic;
        this.boss = boss;
        this.summitR = boss ? 16.5 : 13;
        this.theme = theme;
        // 2.2 — Faille : style de façade tiré avec une graine dérivée (sans décaler les autres tirages : même plan qu'avant)
        this.facadeTheme = ThemeFacades.THEMES.contains(theme.id) ? theme.id : null;   // 2.2 : façades propres aux 5 autres thèmes intégrés
        this.facadeSeed = seed;
        this.facadeStyle = !"rift".equals(theme.id) ? null : forceFacade != null ? forceFacade : new Random(seed ^ 0x5FACADEL).nextBoolean() ? "A1" : "A2";
        this.rng = new Random(seed);
        this.floorsCount = floors > 0 ? Math.min(6, floors) : floorsFor(this.n);
        this.gw = Math.min(5, 3 + (this.n - 1) / 4);
        this.gh = Math.min(5, 3 + (this.n - 1) / 5);
        this.sizeX = 2 * MARGIN + gw * CELL + GARDEN;   // + jardin à l'est
        this.sizeZ = 2 * MARGIN + gh * CELL + 30;   // +30 : pont à l'avant
        this.sizeY = G + floorsCount * FH + 34;
        this.vox = new short[sizeX * sizeY * sizeZ];
        palette.add(null);   // 0 = rien
        build(objectives);
    }

    /**
     * 2.2 — Une salle seule (édition d'un variant) : la salle {@code kind} de {@code sx} × {@code sz}, ses murs et une porte sur chaque côté,
     * décorée comme en partie ; avec {@code preset}, le variant est posé à la place du décor généré. Salle au centre de la cellule (0, 0).
     */
    public static FortressGen single(Kind kind, int sx, int sz, FortressTheme theme, long seed, RoomVariant preset) {
        return new FortressGen(kind, sx, sz, theme, seed, preset);
    }

    private FortressGen(Kind kind, int sx, int sz, FortressTheme theme, long seed, RoomVariant preset) {
        this.n = 1;
        this.model = null;
        this.living = false;
        this.boss = false;
        this.summitR = 13;
        this.theme = theme;
        this.facadeStyle = null;
        this.facadeTheme = null;
        this.facadeSeed = seed;
        this.rng = new Random(seed);
        this.floorsCount = 1;
        this.gw = 1;
        this.gh = 1;
        this.sizeX = 2 * MARGIN + CELL;
        this.sizeZ = 2 * MARGIN + CELL;
        this.sizeY = G + FH + 4;
        this.vox = new short[sizeX * sizeY * sizeZ];
        palette.add(null);
        this.single = true;
        this.preset = preset == null ? null : new Placement(preset, preset.sx == sx ? 0 : 1);
        Floor fl = new Floor(0, new int[]{0, 0, 1, 1});
        fl.objective = Objective.CLEAR;
        Room rm = new Room(0, 0, 0, kind);
        rm.sx = sx;
        rm.sz = sz;
        for (int[] d : new int[][]{{0, -1}, {1, 0}, {0, 1}, {-1, 0}}) rm.doors.add(d);
        rm.dist = 0;
        fl.rooms.add(rm);
        floors.add(fl);
        rooms.add(rm);
        massFloor(fl);
        carveFloor(fl);
        // Amorces de couloir sur les 4 côtés (on voit où sont les portes)
        int y0 = rm.y0, fp0 = cellX(0), fp1 = cellX(1) - 1;
        box(fp0, y0 + 1, rm.cz - 1, rm.a0() - 1, y0 + 4, rm.cz + 1, null);
        box(rm.a1() + 1, y0 + 1, rm.cz - 1, fp1, y0 + 4, rm.cz + 1, null);
        box(rm.cx - 1, y0 + 1, fp0, rm.cx + 1, y0 + 4, rm.b0() - 1, null);
        box(rm.cx - 1, y0 + 1, rm.b1() + 1, rm.cx + 1, y0 + 4, fp1, null);
        if (kind == Kind.STAIRS) stairs(fl);
        decorate(rm);
    }

    /** Étages selon le numéro : 2 aux forteresses 1 à 3, +1 toutes les 3, 6 au plus. */
    public static int floorsFor(int n) { return Math.min(6, 2 + (Math.max(1, n) - 1) / 3); }

    // ─── Tableau ───

    private int idx(int x, int y, int z) { return (x * sizeY + y) * sizeZ + z; }

    boolean in(int x, int y, int z) { return x >= 0 && y >= 0 && z >= 0 && x < sizeX && y < sizeY && z < sizeZ; }

    private short pal(BlockState s) {
        if (s == null) return 0;
        Short i = palIdx.get(s);
        if (i != null) return i;
        palette.add(s);
        short ni = (short) (palette.size() - 1);
        palIdx.put(s, ni);
        return ni;
    }

    /**
     * 2.3 — Brouillon : pendant une passe « à blanc » (ancienne île et jardin en mode montagne), les blocs vont ici et sont jetés ensuite.
     * Les tirages aléatoires restent les mêmes qu'en classique : le décor des salles ne change pas.
     */
    private java.util.HashMap<Integer, BlockState> scratch;

    void set(int x, int y, int z, BlockState s) {
        if (!in(x, y, z)) return;
        if (scratch != null) { if (s == null) scratch.remove(idx(x, y, z)); else scratch.put(idx(x, y, z), s); return; }
        vox[idx(x, y, z)] = pal(s);
    }

    /** État du bloc local (null = rien). */
    public BlockState get(int x, int y, int z) {
        if (!in(x, y, z)) return null;
        if (scratch != null) return scratch.get(idx(x, y, z));
        return palette.get(vox[idx(x, y, z)]);
    }

    boolean empty(int x, int y, int z) { return get(x, y, z) == null; }

    /** Pavé, bornes incluses (null = vider). */
    void box(int x0, int y0, int z0, int x1, int y1, int z1, BlockState s) {
        if (scratch != null) {
            for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) set(x, y, z, s);
            return;
        }
        short p = pal(s);
        for (int x = Math.max(0, x0); x <= Math.min(sizeX - 1, x1); x++)
            for (int y = Math.max(0, y0); y <= Math.min(sizeY - 1, y1); y++)
                for (int z = Math.max(0, z0); z <= Math.min(sizeZ - 1, z1); z++) vox[idx(x, y, z)] = p;
    }

    // ─── 2.3 — Couche creuse hors de la grille dense (la montagne déborde d'environ 90 blocs) ───
    // Coordonnées locales, négatives possibles. Rangée par hauteur, clé (x, z). La grille dense garde ses dimensions et ses
    // coordonnées : la minicarte, les salles, le pont et MARGIN ne bougent pas.

    private final java.util.TreeMap<Integer, it.unimi.dsi.fastutil.longs.Long2ShortOpenHashMap> extra = new java.util.TreeMap<>();
    private int exMinX = Integer.MAX_VALUE, exMinY = Integer.MAX_VALUE, exMinZ = Integer.MAX_VALUE,
            exMaxX = Integer.MIN_VALUE, exMaxY = Integer.MIN_VALUE, exMaxZ = Integer.MIN_VALUE;

    public static long xz(int x, int z) { return ((long) x << 32) | (z & 0xffffffffL); }

    /** Pose n'importe où : dans la grille dense si la case y est, sinon dans la couche creuse (null = vider). */
    void setAny(int x, int y, int z, BlockState s) {
        if (in(x, y, z)) { vox[idx(x, y, z)] = pal(s); return; }
        short p = pal(s);
        if (p == 0) {
            var m = extra.get(y);
            if (m != null) m.remove(xz(x, z));
            return;
        }
        extra.computeIfAbsent(y, k -> new it.unimi.dsi.fastutil.longs.Long2ShortOpenHashMap()).put(xz(x, z), p);
        exMinX = Math.min(exMinX, x); exMinY = Math.min(exMinY, y); exMinZ = Math.min(exMinZ, z);
        exMaxX = Math.max(exMaxX, x); exMaxY = Math.max(exMaxY, y); exMaxZ = Math.max(exMaxZ, z);
    }

    /** Bloc n'importe où (grille dense ou couche creuse), null = rien. */
    public BlockState getAny(int x, int y, int z) {
        if (in(x, y, z)) return palette.get(vox[idx(x, y, z)]);
        var m = extra.get(y);
        if (m == null) return null;
        short p = m.get(xz(x, z));
        return p == 0 ? null : palette.get(p);
    }

    boolean emptyAny(int x, int y, int z) { return getAny(x, y, z) == null; }

    /** Emprise réelle {minX, minY, minZ, maxX, maxY, maxZ} (coordonnées locales), couche creuse comprise. */
    public int[] bounds() {
        if (extra.isEmpty()) return new int[]{0, 0, 0, sizeX - 1, sizeY - 1, sizeZ - 1};
        return new int[]{Math.min(0, exMinX), Math.min(0, exMinY), Math.min(0, exMinZ),
                Math.max(sizeX - 1, exMaxX), Math.max(sizeY - 1, exMaxY), Math.max(sizeZ - 1, exMaxZ)};
    }

    /** Nombre de blocs non vides (grille dense + couche creuse). */
    public long blockCount() {
        long c = 0;
        for (short p : vox) if (p != 0) c++;
        for (var m : extra.values()) c += m.size();
        return c;
    }

    /** Parcourt tous les blocs non vides : (x, y, z, état), par couches de y croissant (les appuis d'abord). */
    public void forEach(BlockVisitor v) {
        int y0 = extra.isEmpty() ? 0 : Math.min(0, exMinY), y1 = extra.isEmpty() ? sizeY - 1 : Math.max(sizeY - 1, exMaxY);
        for (int y = y0; y <= y1; y++) {
            if (y >= 0 && y < sizeY)
                for (int x = 0; x < sizeX; x++)
                    for (int z = 0; z < sizeZ; z++) {
                        short p = vox[idx(x, y, z)];
                        if (p != 0) v.visit(x, y, z, palette.get(p));
                    }
            var m = extra.get(y);
            if (m != null) for (var e : m.long2ShortEntrySet())
                v.visit((int) (e.getLongKey() >> 32), y, (int) e.getLongKey(), palette.get(e.getShortValue()));
        }
    }

    // ─── 2.3 — Modèle de bâtiment (forteresse encastrée dans la montagne) ───

    /** Gradins resserrés, falaise à arcades, pyramide (« maquette 1 », givre et nether seulement). */
    public enum Model { TERRACES, CLIFF, PYRAMID }

    /** 2.3.1 — Intérieurs vivants (couloirs, salles à rôle) : montagne ET forteresse Boss. Le plan des salles ne change pas. */
    final boolean living;
    /** Modèle tiré (null = forteresse classique, sans montagne). */
    public final Model model;
    /** Test (/ws conquest fortress <thème> <modèle>) : impose le modèle des forteresses générées ensuite ; forceClassic = sans montagne. */
    public static Model forceModel;
    public static boolean forceClassic;

    /** La pyramide n'existe qu'au givre et au nether. */
    public static boolean pyramidAllowed(String themeId) { return "frost".equals(themeId) || "nether".equals(themeId); }

    /** Tirage pondéré (poids du thème, éditeur › Conquête › Thèmes), graine dérivée : le plan des salles ne change pas. */
    private static Model pickModel(FortressTheme th, long seed) {
        boolean pyr = pyramidAllowed(th.id);
        if (forceModel != null) return forceModel == Model.PYRAMID && !pyr ? Model.TERRACES : forceModel;
        int[] w = {th.modelWeight("terraces"), th.modelWeight("cliff"), pyr ? th.modelWeight("pyramid") : 0};
        int total = w[0] + w[1] + w[2];
        if (total <= 0) return Model.TERRACES;
        int r = new Random(seed ^ 0x3D0A7A1E5L).nextInt(total);
        for (int i = 0; i < 3; i++) { if (r < w[i]) return Model.values()[i]; r -= w[i]; }
        return Model.TERRACES;
    }

    /** Passe « à blanc » : les blocs posés et les listes remplies pendant {@code r} sont jetés. */
    private void dryRun(Runnable r) {
        int na = attach.size(), nc = connectables.size(), nu = utilities.size(), ng = gardenChests.size(), nch = chests.size();
        scratch = new java.util.HashMap<>();
        try { r.run(); } finally {
            scratch = null;
            attach.subList(na, attach.size()).clear();
            connectables.subList(nc, connectables.size()).clear();
            utilities.subList(nu, utilities.size()).clear();
            gardenChests.subList(ng, gardenChests.size()).clear();
            chests.subList(nch, chests.size()).clear();
        }
    }

    /** Relief de la montagne (gencheck : pentes, trous). */
    public MountainShaper mountainShaper;
    /** Route du thème en montagne (chemin de la porte). */
    private BlockState mountainRoad;
    /** Façade visible de chaque étage {x, z} (fiche §3.1 ; découplée de la grille, recul de 8 par étage). */
    public int[][] facadePos;
    /** Annexe tirée pour la clairière du flanc est (« garden », « none »…). */
    public String annex;

    // ─── 2.3 — Le Repaire : passage secret dans la montagne vers un mini-boss (1 forteresse de montagne sur 2) ───

    /** Repaire imposé pour les tests. */
    public static boolean forceLair;
    /** Salle du Repaire {cx, y du sol des pieds, cz, rayon} (null = pas de Repaire). */
    public int[] lair;
    /** Entrée du boyau, côté extérieur {x, y des pieds, z}. */
    public int[] lairMouth;
    /** Grille qui referme le boyau derrière les joueurs (posée pendant le combat). */
    public final List<int[]> lairGate = new ArrayList<>();
    /** Colonnes creusées (le contrôle des trous de la montagne les ignore : la faille de l'entrée est voulue). */
    final java.util.Set<Long> lairCols = new java.util.HashSet<>();
    // ─── 2.4 — Grotte secrète ({@link CavePass}, règles dans ConquestCave) ───

    /** Sorte de grotte imposée pour les tests (« mine », « forest », « forge », « lake »), sinon null. */
    public static String forceCave;
    /** Sorte de la grotte (null = pas de grotte). */
    public String cave;
    /** Centre {x, y des pieds, z} ; mur fissuré {x, y, z, sens vers la salle x, z} ; foyer ou source ; coffre ; tonneau de pioches ; nid d'abeilles. */
    public int[] caveAt, caveDoor, caveHeart, caveChest, caveBarrel, caveNest;
    /** Minerais de la mine (les seuls blocs que l'on peut miner). */
    public final List<int[]> caveOres = new ArrayList<>();
    /** Places d'apparition des monstres. */
    public final List<int[]> caveSpots = new ArrayList<>();
    /** Cases de la salle ({@code BlockPos.asLong}, repère du plan). */
    public final java.util.Set<Long> caveCells = new java.util.HashSet<>();

    // ─── 2.4 — Crypte sous l'île (gen/CryptPass, règles dans ConquestCrypt) ───

    /** Crypte imposée pour les tests. */
    public static boolean forceCrypt;

    /** Salle du premier niveau : usage, cases ({@code BlockPos.asLong}), places des monstres, socle du sceau (ou null), fentes à flèches {x, y, z, sens x, sens z}. */
    public record CryptRoom(String kind, java.util.Set<Long> cells, List<int[]> spots, int[] seal, List<int[]> slits) { }

    /**
     * La crypte : pas de porte du mausolée, salles, grille de la rotonde et ses deux socles, milieu de la grande salle (pieds), ses colonnes
     * ({@code xz}), sa hauteur, la grille qui la ferme pendant le combat, places des gardes, cercle de retour, coffre et tonneaux du premier niveau,
     * bloc d'un socle garni.
     */
    public record Crypt(int[] door, List<CryptRoom> rooms, List<int[]> gate, List<int[]> sockets, int[] heart, java.util.Set<Long> hall, int height,
                        List<int[]> hallGate, List<int[]> guards, int[] circle, int[] chest, List<int[]> barrels, java.util.Set<Long> cells, BlockState lit) { }

    public Crypt crypt;
    /** Banc d'essai : places de mausolée possibles. */
    int cryptSites;
    CryptPass cryptPass;

    // ─── 2.4 — Lieux visitables (gen/VisitPass) ───

    /** Un lieu à visiter : sorte (tower, keep, house, ruin, roof, den), pas de porte, coffre ou tonneau, places des habitants, cases intérieures ({@code BlockPos.asLong}). */
    public record Visit(String kind, int[] door, int[] chest, boolean barrel, List<int[]> spots, java.util.Set<Long> cells) { }

    public final List<Visit> visits = new ArrayList<>();
    /** Grille entre l'arène du sommet et le donjon : levée quand le Boss est vaincu. */
    public final List<int[]> keepGate = new ArrayList<>();
    /** Grille entre l'arène et les toits (gen/RoofVisit) : levée elle aussi quand le Boss est vaincu. */
    public final List<int[]> roofGate = new ArrayList<>();
    /** Tonneaux de vivres posés seuls dans un bâtiment des toits. */
    public final List<int[]> looseBarrels = new ArrayList<>();
    /** Puits du hameau, ou null. */
    public int[] wellAt;
    /** Banc d'essai : places de maison possibles. */
    int houseSites;
    /** Tours pleines posées au pied de la façade : {x, z, rayon × 10, haut}. */
    final List<int[]> groundTowers = new ArrayList<>();
    /** Colonnes des maisons et du puits : jamais remodelées ni plantées. */
    final java.util.Set<Long> visitCols = new java.util.HashSet<>();

    // ─── 2.4 — Ermite de la montagne (gen/HermitPass, règles dans ConquestHermit) ───

    /** Quête imposée pour les tests (« relics », « flawless », « timed », « mine »), sinon null. */
    public static String forceHermit;
    /** Quête proposée par l'ermite (null = pas d'ermite). */
    public String hermitQuest;
    /** Place de l'ermite {x, y des pieds, z, devant x, devant z} ; arrivée du sentier au camp ; première case du sentier hors de la cour. */
    public int[] hermit, hermitDoor, hermitStart;
    /** Cases du sentier {x, y des pieds, z}, de la cour au camp. */
    public final List<int[]> hermitTrail = new ArrayList<>();
    /** Banc d'essai : cairns posés. */
    int hermitMarks;

    /** Sentier de l'ermite : aucune branche d'arbre à hauteur de tête. */
    private void clearTrail() {
        for (int[] c : hermitTrail) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) for (int y = c[1]; y <= c[1] + 3; y++) {
            BlockState s = getAny(c[0] + dx, y, c[2] + dz);
            if (s != null && s.getBlock() instanceof net.minecraft.world.level.block.LeavesBlock) put(c[0] + dx, y, c[2] + dz, null);
        }
    }

    boolean flatAt(int x, int z) { return mountainFlat != null && mountainFlat.test(x, z); }

    /** Zones plates de la montagne (cour, clairière, allées) : jamais de Repaire dessous. */
    private MountainShaper.Flat mountainFlat;

    /**
     * Cherche une place dans la montagne (creuse : on construit nos propres parois) : une salle en dôme de rayon 9 (sinon 8, sinon 7) sous
     * assez de montagne, loin de la forteresse, puis un boyau de 2 × 3 en ligne droite jusqu'au pied d'une pente (l'entrée
     * finit en faille à ciel ouvert là où la montagne est basse). Tirage dérivé : le plan de la forteresse ne change pas.
     */
    private void lair() {
        MountainShaper m = mountainShaper;
        if (m == null || boss || n < 2 && !forceLair) return;
        Random r = new Random(facadeSeed ^ 0x1A12E5L);
        if (!r.nextBoolean() && !forceLair) return;
        for (int wide = 1; wide >= 0; wide--)   // d'abord une entrée bien dégagée, loin du vide et du château
            for (int R = 9; R >= 7; R--) if (lair(m, r, R, R == 9 ? 8 : 7, wide == 1)) return;
    }

    /** Repaire de rayon {@code R} et de hauteur {@code H} ; faux si aucune place. */
    private boolean lair(MountainShaper m, Random r, int R, int H, boolean wide) {
        Floor f0 = floors.get(0);
        int X0 = cellX(f0.ox), XE = cellX(f0.ox + f0.w) - 1, Z0 = cellZ(f0.oz), ZE = cellZ(f0.oz + f0.h) - 1;
        java.util.function.BiPredicate<Integer, Integer> banned = (x, z) -> (x >= X0 - 10 && x <= XE + 10 && z >= Z0 - 10 && z <= ZE + 12)
                || (mountainFlat != null && mountainFlat.test(x, z)) || (gardenBox != null && x >= gardenBox[0] - 3 && x <= gardenBox[2] + 3 && z >= gardenBox[1] - 3 && z <= gardenBox[3] + 3);
        List<int[]> cand = new ArrayList<>();
        double fcx = (X0 + XE) / 2.0, fcz = (Z0 + ZE) / 2.0;
        for (int x = m.xmin + 10; x <= m.xmax - 10; x += 2)
            for (int z = m.zmin + 10; z <= m.zmax - 10; z += 2)
                if (Math.hypot(x - fcx, z - fcz) <= 95) cand.add(new int[]{x, z});
        java.util.Collections.shuffle(cand, r);
        for (int[] c : cand) {
            int cx = c[0], cz = c[1];
            boolean ok = true;
            for (int dx = -R - 2; dx <= R + 2 && ok; dx++)
                for (int dz = -R - 2; dz <= R + 2 && ok; dz++) {
                    if (dx * dx + dz * dz > (R + 2) * (R + 2)) continue;
                    int x = cx + dx, z = cz + dz;
                    if (banned.test(x, z) || m.top(x, z) < H + 4 || m.depth(x, z) < 4) ok = false;
                }
            if (!ok) continue;
            // Boyau : 16 directions, la première qui sort au pied d'une pente sur un sol de l'île
            int a0 = r.nextInt(16);
            for (int k = 0; k < 16; k++) {
                double an = (a0 + k) * Math.PI / 8, ux = Math.cos(an), uz = Math.sin(an);
                double exit = -1;
                boolean bad = false;
                for (double s = R + 1; s <= R + 30; s += 0.5) {
                    int x = (int) Math.floor(cx + 0.5 + ux * s), z = (int) Math.floor(cz + 0.5 + uz * s);
                    if (banned.test(x, z) || m.depth(x, z) < 3) { bad = true; break; }
                    if (m.top(x, z) <= 1) { exit = s; break; }
                }
                if (bad || exit < R + 7) continue;
                boolean ground = true;   // 3 cases d'île praticables après la sortie
                for (double s = exit; s <= exit + 3; s += 0.5) {
                    int x = (int) Math.floor(cx + 0.5 + ux * s), z = (int) Math.floor(cz + 0.5 + uz * s);
                    if (m.depth(x, z) < 3 || m.top(x, z) > 1) ground = false;
                }
                if (wide) for (double s = exit; s <= exit + 8 && ground; s += 1)
                    for (int w = -4; w <= 4 && ground; w += 2) {
                        int x = (int) Math.floor(cx + 0.5 + ux * s - uz * w), z = (int) Math.floor(cz + 0.5 + uz * s + ux * w);
                        if (m.depth(x, z) < 2 || Math.abs(w) <= 2 && m.top(x, z) > 2 || banned.test(x, z)) ground = false;
                    }
                if (!ground) continue;
                carveLair(cx, cz, R, H, ux, uz, exit, r);
                return true;
            }
        }
        return false;
    }

    private void carveLair(int cx, int cz, int R, int H, double ux, double uz, double exit, Random r) {
        MountainShaper m = mountainShaper;
        BlockState[] soil = islandSoil();
        BlockState rock = mb("m_rock", soil[2]), rock2 = mb("m_rock2", soil[3]);
        java.util.Set<Long> inside = new java.util.HashSet<>();
        java.util.function.LongFunction<int[]> dec = kk -> new int[]{(int) ((kk >> 20) & 0xFFFFF) - 0x80000, (int) (kk >> 40), (int) (kk & 0xFFFFF) - 0x80000};   // {x, y, z}
        java.util.function.IntFunction<java.util.function.IntFunction<java.util.function.IntFunction<Long>>> key = x -> y -> z ->
                ((long) y << 40) | ((long) (x + 0x80000) << 20) | (z + 0x80000L);
        // Salle : dôme (ellipsoïde) de rayon R, hauteur H
        for (int dx = -R; dx <= R; dx++)
            for (int dz = -R; dz <= R; dz++)
                for (int y = G; y <= G + H; y++) {
                    double e = (dx * dx + dz * dz) / (double) (R * R) + Math.pow((y - G) / (double) H, 2);
                    if (e <= 1) inside.add(key.apply(cx + dx).apply(y).apply(cz + dz));
                }
        // Boyau : 2 de large, 3 de haut, de la salle jusqu'à la sortie
        for (double s = R - 1; s < exit; s += 0.5) {
            double px = cx + 0.5 + ux * s, pz = cz + 0.5 + uz * s;
            for (int x = (int) Math.floor(px) - 2; x <= (int) Math.floor(px) + 2; x++)
                for (int z = (int) Math.floor(pz) - 2; z <= (int) Math.floor(pz) + 2; z++)
                    if (Math.hypot(x + 0.5 - px, z + 0.5 - pz) <= 1.05)
                        for (int y = G; y <= G + 2; y++) inside.add(key.apply(x).apply(y).apply(z));
        }
        // Vider, puis parois de roche autour (dans la montagne creuse), sol de roche ; au-dessus du relief : faille à ciel ouvert
        for (long kk : inside) {
            int[] p = dec.apply(kk);
            put(p[0], p[1], p[2], null);
            lairCols.add(xz(p[0], p[2]));
        }
        for (long kk : inside) {
            int[] p = dec.apply(kk);
            for (int dx = -1; dx <= 1; dx++)
                for (int dy = -1; dy <= 1; dy++)
                    for (int dz = -1; dz <= 1; dz++) {
                        int x = p[0] + dx, y = p[1] + dy, z = p[2] + dz;
                        if (inside.contains(key.apply(x).apply(y).apply(z))) continue;
                        if (y == G - 1) { put(x, y, z, IslandShaper.noise(x * 0.4, z * 0.4, 5) < 0.5 ? rock : rock2); continue; }
                        if (y > G - 1 + m.top(x, z)) continue;   // au-dessus du relief : pas de mur (la faille reste ouverte)
                        if (emptyAny(x, y, z)) put(x, y, z, IslandShaper.noise(x * 0.3 + y * 0.2, z * 0.3, 6) < 0.6 ? rock : rock2);
                    }
            BlockState up = getAny(p[0], p[1] + 1, p[2]);   // couche de neige / tapis de mousse qui flotterait au-dessus de la faille
            if (up != null && !inside.contains(key.apply(p[0]).apply(p[1] + 1).apply(p[2])) && pass(up) != 0) put(p[0], p[1] + 1, p[2], null);
        }
        // Grille de fermeture : bande du boyau juste devant la salle
        for (long kk : inside) {
            int[] p = dec.apply(kk);
            double d = Math.hypot(p[0] - cx, p[2] - cz);
            if (d > R + 0.3 && d <= R + 1.8 && p[1] <= G + 2) lairGate.add(p);
        }
        // Décor du thème et entrée marquée
        java.util.Set<Long> cells = new java.util.HashSet<>();
        for (long kk : inside) { int[] p = dec.apply(kk); cells.add(net.minecraft.core.BlockPos.asLong(p[0], p[1], p[2])); }
        new LairPass(this, cx, cz, R, ux, uz, exit, cells, r).run();
        lair = new int[]{cx, G, cz, R};
        lairMouth = new int[]{(int) Math.floor(cx + 0.5 + ux * exit), G, (int) Math.floor(cz + 0.5 + uz * exit)};
    }

    /** Annexes de l'île : contenu de la clairière du flanc est, tiré dans une liste pondérée (éditeur : Conquête › Thèmes). */
    public interface Annex {
        String id();

        /** Pose l'annexe, clairière centrée en (cx, cz), sol à G. */
        void build(FortressGen gen, int cx, int cz);
    }

    /** Annexes connues (le jardin d'abord) ; d'autres viendront (événements, secrets rares). */
    public static final java.util.LinkedHashMap<String, Annex> ANNEXES = new java.util.LinkedHashMap<>();

    static {
        ANNEXES.put("garden", new Annex() {
            public String id() { return "garden"; }

            public void build(FortressGen g, int cx, int cz) { g.gardenAnnex(cx, cz); }
        });
    }

    /** Poids d'une annexe (réglage de la horde, sinon jardin 1 et rien 0). */
    public static int annexWeight(String id) {
        var o = com.wavesurvivor.horde.conquest.ConquestRules.cfg().annexes;
        if (o != null && o.has(id)) try { return Math.max(0, o.get(id).getAsInt()); } catch (Exception ignored) { }
        return "garden".equals(id) ? 1 : 0;
    }

    private static String pickAnnex(long seed) {
        java.util.List<String> ids = new ArrayList<>(ANNEXES.keySet());
        ids.add("none");
        int total = 0;
        for (String id : ids) total += annexWeight(id);
        if (total <= 0) return "none";
        int r = new Random(seed ^ 0xA22E7L).nextInt(total);
        for (String id : ids) { int w = annexWeight(id); if (r < w) return id; r -= w; }
        return "none";
    }

    /**
     * 2.3.1 — Chorus : le jeu casse un plant sans support valable (autre chose que de la pierre de l'End dessous, voisin mal placé) et sème des
     * fruits partout. Le sol passe en pierre de l'End sous un pied, et ce qui ne tiendrait toujours pas devient un pilier de purpur, avec un bâton de l'End en haut.
     */
    private void settleChorus() {
        List<int[]> all = new ArrayList<>();
        forEach((x, y, z, s) -> { if (s.is(Blocks.CHORUS_PLANT) || s.is(Blocks.CHORUS_FLOWER)) all.add(new int[]{x, y, z}); });
        for (boolean again = true; again; ) {
            again = false;
            for (int[] c : all) {
                int x = c[0], y = c[1], z = c[2];
                BlockState s = getAny(x, y, z);
                if (s == null || !s.is(Blocks.CHORUS_PLANT) && !s.is(Blocks.CHORUS_FLOWER) || chorusHolds(x, y, z, s)) continue;
                BlockState under = getAny(x, y - 1, z);
                if (under != null && under.isSolid() && !under.is(Blocks.PURPUR_PILLAR)) put(x, y - 1, z, Blocks.END_STONE.defaultBlockState());
                if (!chorusHolds(x, y, z, s)) put(x, y, z, s.is(Blocks.CHORUS_PLANT) ? Blocks.PURPUR_PILLAR.defaultBlockState()
                        : getAny(x, y - 1, z) != null ? Blocks.END_ROD.defaultBlockState() : null);
                again = true;
            }
        }
        // Fleurs adultes : sinon elles poussent pendant la partie et cassent les plants voisins
        BlockState grown = Blocks.CHORUS_FLOWER.defaultBlockState().setValue(net.minecraft.world.level.block.ChorusFlowerBlock.AGE, 5);
        for (int[] c : all) {
            BlockState s = getAny(c[0], c[1], c[2]);
            if (s != null && s.is(Blocks.CHORUS_FLOWER)) put(c[0], c[1], c[2], grown);
        }
    }

    private boolean chorusHolds(int x, int y, int z, BlockState s) {
        BlockState under = getAny(x, y - 1, z);
        boolean foot = under != null && (under.is(Blocks.CHORUS_PLANT) || under.is(Blocks.END_STONE)), plant = s.is(Blocks.CHORUS_PLANT);
        int near = 0;
        for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            BlockState n = getAny(x + d[0], y, z + d[1]);
            if (n == null || !n.is(Blocks.CHORUS_PLANT)) continue;
            near++;
            if (!plant) continue;
            if (under != null && getAny(x, y + 1, z) != null) return false;
            BlockState nu = getAny(x + d[0], y - 1, z + d[1]);
            if (nu != null && (nu.is(Blocks.CHORUS_PLANT) || nu.is(Blocks.END_STONE))) return true;
        }
        return foot || !plant && under == null && near == 1;
    }

    /** Positions des façades visibles : rez-de-chaussée à (X0, ZE), puis −8 en z (étage reculé d'une rangée) ou +8 en x (d'une colonne). */
    private int[][] facadePositions() {
        int[][] sk = new int[floorsCount][];
        Floor f0 = floors.get(0);
        int sx = cellX(f0.ox), sz = cellZ(f0.oz + f0.h) - 1;
        for (int k = 0; k < floorsCount; k++) {
            if (k > 0) {
                Floor a = floors.get(k - 1), b = floors.get(k);
                if (b.oz + b.h < a.oz + a.h) sz -= 8;
                if (b.ox > a.ox) sx += 8;
            }
            sk[k] = new int[]{sx, sz};
        }
        return sk;
    }

    /** 2.3 — Montagne : carte de hauteur (MountainShaper), coque, île, végétation, clairière annexe à l'est. */
    private void mountain() {
        Floor f0 = floors.get(0), last = floors.get(floorsCount - 1);
        int X0 = cellX(f0.ox), XE = cellX(f0.ox + f0.w) - 1, Z0 = cellZ(f0.oz), ZE = cellZ(f0.oz + f0.h) - 1;
        facadePos = facadePositions();
        int[][] rect = new int[floorsCount][];
        for (int k = 0; k < floorsCount; k++) { int[] fp = footprint(floors.get(k)); rect[k] = new int[]{fp[0], fp[1], fp[2], fp[3]}; }
        Room ent = f0.room(Kind.ENTRANCE);
        int XC = ent != null ? ent.cx : (X0 + XE) / 2;
        double sx = cellX(ki(last.stairs)) + CELL / 2.0, sz = cellZ(kj(last.stairs)) + CELL / 2.0;   // arène du sommet (summit())
        // Clairière annexe à l'avant du flanc est : la montagne y est basse (rez-de-chaussée), la clairière ne creuse pas de mur
        // dans le flanc. Le jardin s'y pose (gardenAt) ; allée depuis la cour.
        int gcx = XE + 36, gcz = ZE + 6;
        double grx = 23, grz = 19;
        gardenAt = new int[]{gcx, gcz, 16};
        int wx = XE + 9, wz = ZE + 8;
        MountainShaper.Flat flat = (x, z) -> {
            if (Math.hypot((x - gcx) / grx, (z - gcz) / grz) <= 1) return true;
            if (Math.abs(x - gcx) <= 23 && Math.abs(z - gcz) <= 17) return true;   // enclos du jardin du thème (43 × 31) et sa marge
            if (x >= XE - 6 && x <= gcx + 23 && z >= ZE + 2 && z <= gcz + 17) return true;   // avant-est entier : pas de butte le long de l'allée
            if (z >= ZE + 2 && z <= ZE + 10 && x >= XE - 6 && x <= gcx) return true;   // passage large de la cour au jardin
            if (model == Model.CLIFF && x >= XC && x <= gcx && z > ZE && z <= ZE + 14 + 3 * Math.sin(x * 0.21)) return true;   // falaise : cour d'un seul tenant (plus de butte isolée)
            if (Math.abs(z - wz) <= 3 && x >= XE - 6 && x <= wx + 3) return true;                       // allée devant la façade
            if (Math.abs(x - wx) <= 3 && z >= Math.min(gcz, wz) - 3 && z <= Math.max(gcz, wz) + 3) return true;   // le long du flanc est
            return Math.abs(z - gcz) <= 3 && x >= wx && x <= gcx;
        };
        mountainFlat = flat;
        long ms = facadeSeed ^ 0x40E7A1L;
        if (model == Model.PYRAMID) {   // façade de chaque étage centrée, demi-largeur − 5 par étage (jamais sous la largeur réelle)
            pyrRange = new int[floorsCount][];
            int cxp = (X0 + XE) / 2, hw0 = (XE - X0 + 1) / 2;
            for (int k = 0; k < floorsCount; k++) {
                int[] fp = footprint(floors.get(k));
                int hw = Math.max(hw0 - 5 * k, (XE - fp[0] + 1) / 2 + 1);
                pyrRange[k] = new int[]{Math.max(facadePos[k][0], cxp - hw), Math.min(XE, cxp + hw)};
            }
        }
        summitKeep();
        java.util.List<double[]> caps = new java.util.ArrayList<>();
        if (keepAt != null) caps.add(new double[]{keepAt[0], keepAt[1], model == Model.PYRAMID ? 11 : 9, 8 * floorsCount});   // entaille du donjon
        MountainShaper m = new MountainShaper(X0, XE, Z0, ZE, floorsCount, f0.w, XC, model == Model.CLIFF, facadePos, rect,
                sx, sz, summitR, Math.min(sizeZ - 16, ZE + 26), flat, ms, pyrRange, caps);   // l'île s'arrête avant le pont et le campement
        mountainShaper = m;
        BlockState[] soil = islandSoil();
        MountainShaper.Pal pal = new MountainShaper.Pal(mb("m_top", soil[0]), mb("m_rock", soil[2]), mb("m_rock2", soil[3]),
                mb("m_vein", mb("m_rock2", soil[3])), soil[0], soil[1], soil[2], soil[3], mLayer(), layerChance(), theme.id);
        mountainRoad = mb("m_road", Blocks.COBBLESTONE.defaultBlockState());
        for (BlockState b : new BlockState[]{pal.top(), pal.rock(), pal.rock2(), pal.vein(), pal.itop(), pal.isub(), pal.istone()}) rockBlocks.add(b.getBlock());
        for (BlockState b : MountainShaper.strata()) rockBlocks.add(b.getBlock());
        if (pal.layer() != null) rockBlocks.add(pal.layer().getBlock());
        rockBlocks.add(Blocks.NETHERRACK);
        for (var b : new net.minecraft.world.level.block.Block[]{Blocks.MOSS_BLOCK, Blocks.PODZOL, Blocks.COARSE_DIRT, Blocks.ROOTED_DIRT, Blocks.PACKED_ICE, Blocks.SOUL_SOIL,
                Blocks.NETHER_WART_BLOCK, Blocks.SMOOTH_SANDSTONE, Blocks.SANDSTONE, Blocks.AMETHYST_BLOCK, Blocks.CALCITE, Blocks.SCULK}) rockBlocks.add(b);   // 2.3.1 : taches du sol
        Random mr = new Random(ms);
        m.build(new MountainShaper.Sink() {
            public void set(int x, int y, int z, BlockState s) { setAny(x, y, z, s); }

            public boolean empty(int x, int y, int z) { return emptyAny(x, y, z); }
        }, G - 1, pal, mr);
        // Végétation et pics sur l'île à plat (hors allée d'entrée et clairière)
        Random keep = rng;
        rng = new Random(ms ^ 0x7EE5L);
        try {
            int spikes = 0;
            for (int k = 0; k < 200 && spikes < 4; k++) {   // quelques pics du thème, sur l'île à plat
                int x = m.xmin + rng.nextInt(m.xmax - m.xmin + 1), z = m.zmin + rng.nextInt(m.zmax - m.zmin + 1);
                if (!m.openGround(x, z) || z > ZE || flat.test(x, z)) continue;
                if (!emptyAny(x, G, z) || emptyAny(x, G - 1, z)) continue;
                spikes++;
                mountainSpike(x, z);
            }
        } finally { rng = keep; }
        // Annexe de la clairière (tirage dérivé)
        annex = pickAnnex(facadeSeed);
        rng = new Random(facadeSeed ^ 0x6A2DE11L);
        try {
            Annex a = ANNEXES.get(annex);
            if (a != null) a.build(this, gcx, gcz);
            else for (int t = 0; t < 6; t++) {   // clairière nue : herbe et quelques arbres du thème
                int x = gcx - 14 + rng.nextInt(29), z = gcz - 14 + rng.nextInt(29);
                if (get(x, G - 1, z) != null && empty(x, G, z)) gardenTree(gardenPal(), x, z);
            }
        } finally { rng = keep; }
    }

    /**
     * 2.3.1 — Habillage de l'île en montagne, une fois tout construit : relief naturel du terrain ({@link TerrainPass}), cascade, îlots,
     * bosquets et nappes d'herbes sur l'île et les pentes basses (jamais sur la forteresse, l'allée, le sommet, les clairières).
     */
    private void dressMountain() {
        MountainShaper m = mountainShaper;
        Floor f0 = floors.get(0);
        int X0 = m.X0, XE = m.XE, Z0 = m.Z0, ZE = m.ZE, XC = m.XC, gcz = ZE + 6;
        long ms = facadeSeed ^ 0x40E7A1L;
        BlockState[] soil = islandSoil();
        TerrainPass.Mask core = (x, z) -> x >= X0 - 5 && x <= XE + 5 && z >= Z0 - 3 && z <= ZE + 5 || z > ZE && Math.abs(x - XC) < 10 || m.capped(x, z) && z <= ZE
                || Math.hypot(x - m.sumX, z - m.sumZ) < summitR + 8 || lairCols.contains(xz(x, z)) || visitCols.contains(xz(x, z)) || lairMouth != null && Math.hypot(x - lairMouth[0], z - lairMouth[2]) < 7;
        TerrainPass land = new TerrainPass(this, m.xmin - 6, m.zmin - 1, m.xmax + 6, ZE + 38, ms, soil, (x, z) -> core.test(x, z) || gardenCore(x, z));
        land.run((x, z) -> z > ZE && Math.abs(x - XC) < 10 || gardenCore(x, z), roadBlocks());
        int hiTree = Math.max(14, (8 * floorsCount + 46) * 6 / 10);
        TerrainPass.Mask kept = (x, z) -> core.test(x, z) || mountainFlat.test(x, z);
        IslandDecor.Ground low = (x, z) -> m.top(x, z) > hiTree || kept.test(x, z) || kept.test(x + 3, z) || kept.test(x - 3, z) || kept.test(x, z + 3) || kept.test(x, z - 3)
                ? Integer.MIN_VALUE : land.ground(x, z);
        IslandDecor.Ground all = (x, z) -> kept.test(x, z) ? Integer.MIN_VALUE : land.ground(x, z);
        IslandDecor.Ground bare = (x, z) -> m.top(x, z) > 0 ? Integer.MIN_VALUE + 1 : land.ground(x, z);   // l'île à plat (montagne : interdite)
        Random r = new Random(ms ^ 0x7EE6L);
        IslandDecor water = new IslandDecor(this, r, bare, ms);
        if (!water.cascadeIslet(m.xmin - 5, Z0 - 20, ZE + 8, -1, soil)) water.cascadeIslet(m.xmax + 5, Z0 - 20, gcz - 32, 1, soil);
        water.islets(m.xmin - 5, Z0, ZE, -1, 1, soil);
        water.islets(m.xmax + 5, Z0, gcz - 40, 1, 1, soil);
        new IslandDecor(this, r, low, ms).groves(m.xmin + 4, m.zmin + 4, m.xmax - 4, m.zmax - 4, 26 + 4 * floorsCount, 14);
        IslandDecor life = new IslandDecor(this, r, all, ms);
        life.meadow(m.xmin - 5, m.zmin, m.xmax + 5, ZE + 38);
        gardenVerge(land, r, ms);
        land.rim(life::rimVine);
    }

    /** Blocs des allées extérieures (jardin et accès). */
    private net.minecraft.world.level.block.Block[] roadBlocks() {
        GP P = gp();
        return P == null ? new net.minecraft.world.level.block.Block[]{gardenPal().path().getBlock()}
                : new net.minecraft.world.level.block.Block[]{P.path().getBlock(), gardenPal().path().getBlock()};
    }

    /** Jardin aménagé : jamais remodelé. Le vallon n'a pas d'enceinte : seul son cœur est gardé, son pourtour se fond dans l'île. */
    private boolean gardenCore(int x, int z) {
        for (int[] c : gardenChests) if (Math.abs(x - c[0]) <= 1 && Math.abs(z - c[2]) <= 1) return true;
        int[] b = gardenBox;
        if (b == null) return Math.abs(x - gardenX) <= 15 && Math.abs(z - gardenZ) <= 19 && gardenX != 0;
        if (x < b[0] - 1 || x > b[2] + 1 || z < b[1] - 1 || z > b[3] + 1) return false;
        if (!"valley".equals(gardenStyle)) return true;
        double cx = (b[0] + b[2]) / 2.0, cz = (b[1] + b[3]) / 2.0;
        if (Math.abs(z - cz) <= 4 && x < b[0] + 10) return true;   // départ du sentier
        return Math.hypot((x - cx) / (b[2] - cx), (z - cz) / (b[3] - cz)) < 0.72;
    }

    /** Herbes et buissons sur le pourtour du jardin (jamais dans l'enclos ni sur une allée). */
    private void gardenVerge(TerrainPass land, Random r, long seed) {
        int[] b = gardenBox != null ? gardenBox : new int[]{gardenX - 15, gardenZ - 19, gardenX + 15, gardenZ + 19};
        if (gardenX == 0) return;
        IslandDecor d = new IslandDecor(this, r, (x, z) -> gardenCore(x, z) ? Integer.MIN_VALUE : land.ground(x, z), seed);
        d.meadow(b[0] - 24, b[1] - 24, b[2] + 24, b[3] + 24);
        d.bushes(b[0] - 14, b[1] - 12, b[2] + 14, b[3] + 12, 14);
    }

    // ─── 2.3 — Gradins resserrés (fiche §3.1 ; maquette sceneMontagne) ───

    /**
     * Façades visibles découplées de la grille : une par étage, qui recule de 8 (pas 24). Entre la façade et le bord réel de l'étage :
     * du massif, et une galerie de 3 × 4 le long de la façade, à meurtrières à barreaux, reliée à la salle la plus proche. Terrasses,
     * tours rondes aux deux bouts de chaque façade. Aucune ouverture praticable vers l'extérieur (seule entrée : la porte du bas).
     */
    private void terraces() {
        Floor f0 = floors.get(0);
        int X0 = cellX(f0.ox), XE = cellX(f0.ox + f0.w) - 1, Z0 = cellZ(f0.oz);
        int F = floorsCount;
        int[][] sk = facadePos;
        int ZL = Math.max(Z0, sk[F - 1][1] - 18);
        BlockState wall = filler(), pave = r("floor2");
        boolean pyr = model == Model.PYRAMID;
        for (int f = 0; f < F; f++) {
            Floor fl = floors.get(f);
            int[] fp = footprint(fl);
            int y0 = G + f * FH, yt = y0 + FH - 1;
            int sx = sk[f][0], sz = sk[f][1];
            int fx0 = pyr ? pyrRange[f][0] : sx, fx1 = pyr ? pyrRange[f][1] : XE;   // étendue de la façade visible
            // 1. Massif entre la façade visible et le bord réel de l'étage
            if (f > 0)
                for (int x = sx; x <= XE; x++)
                    for (int z = Z0; z <= sz; z++)
                        if (x < fp[0] || z > fp[3]) box(x, y0, z, x, yt, z, wall);
            // 1 bis. Galerie creusée avant la façade : les ogives de la Faille voient qu'elle est là et gardent leur vitre au ras du mur
            boolean front = f > 0 && sz - 4 > fp[3], left = f > 0 && !pyr && sx + 4 < fp[0];
            if (front) gallery(fx0 + 1, sz - 3, fx1 - 1, sz - 1, y0);
            if (left) gallery(sx + 1, ZL + 1, sx + 3, sz - 1, y0);
            // 2. Façades (avant, et à gauche si l'étage a reculé d'une colonne)
            face(fx0, fx1, sz, true, f == 0 ? G : y0, yt, f);
            if (!pyr && sx > X0) face(ZL, sz, sx, false, y0, yt, f);   // pyramide : les côtés restent dans la roche
            // 3. Terrasse : dalle partout où l'étage suivant ne recouvre pas
            for (int x = sx; x <= XE; x++)
                for (int z = Z0; z <= sz; z++)
                    if (f == F - 1 || x < sk[f + 1][0] || z > sk[f + 1][1]) set(x, yt, z, pave);
            // 4. Tours rondes aux deux bouts de la façade (pas à droite au dernier étage)
            if (pyr) for (int tx : new int[]{fx0, fx1}) foot(tx, sz, 3, f == 0 ? G - 1 : y0 - 2, y0 + 12);   // tours aux deux bouts de chaque étage
            else for (int tx : new int[]{sx, XE})
                if (f < F - 1 || tx == sx) foot(tx, sz, 3.5, f == 0 ? G - 1 : y0 - 2, y0 + 12);   // ancrée dans la terrasse du dessous
            // 5. Galerie de façade (étages ≥ 1) : 3 de large, 4 de haut, meurtrières à barreaux, reliée à la salle la plus proche
            if (f == 0) continue;
            if (front) for (int x = fx0 + 2; x <= fx1 - 2; x++) {
                int m = Math.floorMod(x - fx0, 6);
                if ((m == 2 || m == 4) && empty(x, y0 + 2, sz - 1)) slit(x, y0, sz);
            }
            if (left) for (int z = ZL + 2; z <= sz - 2; z++) {
                int m = Math.floorMod(z - ZL, 6);
                if ((m == 2 || m == 4) && empty(sx + 1, y0 + 2, z)) slit(sx, y0, z);
            }
            if (front || left) galleryLink(fl, y0, front, sz - 3, left, sx + 3, ZL + 1, sz - 1);
        }
    }

    /** Pyramide : étendue {x0, x1} de la façade visible de chaque étage. */
    private int[][] pyrRange;
    /** Blocs de la montagne (pour reconnaître la roche nue à habiller en mur). */
    /** 2.3.1 — Cases de la cascade d'une île (liquide qui coule exprès, contenu par le bassin du bas). */
    public final List<int[]> falls = new ArrayList<>();
    private final java.util.Set<net.minecraft.world.level.block.Block> rockBlocks = new java.util.HashSet<>();

    // ─── 2.3 — Falaise à arcades (fiche §3.2) ───

    /**
     * Une seule paroi au bord avant de la grille. Rez-de-chaussée comme une façade de gradin ; à chaque étage, là où la façade est
     * dégagée : balcon crénelé, corniche, arcades (fond fermé, fenêtre). La roche qui s'appuie sur la façade devient du mur (jamais de
     * roche nue verticale). Grandes tours au bord de la cour, parapet et terrasse du sommet.
     */
    private void cliff() {
        Floor f0 = floors.get(0), last = floors.get(floorsCount - 1);
        int X0 = cellX(f0.ox), XE = cellX(f0.ox + f0.w) - 1, Z0 = cellZ(f0.oz), ZE = cellZ(f0.oz + f0.h) - 1;
        int F = floorsCount;
        MountainShaper m = mountainShaper;
        BlockState wall = filler(), acc = faceTrim(), win = r("rune"), pave = r("floor2");
        BlockState bars = Blocks.IRON_BARS.defaultBlockState();
        // Massif : toute la grille, à chaque étage, hors salles (la paroi a quelque chose derrière elle)
        for (int f = 1; f < F; f++) {
            int[] fp = footprint(floors.get(f));
            int y0 = G + f * FH;
            for (int x = X0; x <= XE; x++)
                for (int z = Z0; z <= ZE; z++)
                    if (x < fp[0] || z > fp[3]) box(x, y0, z, x, y0 + FH - 1, z, wall);
        }
        face(X0, XE, ZE, true, G, G + FH - 1, 0);   // rez-de-chaussée
        for (int f = 1; f < F; f++) {
            Floor fl = floors.get(f);
            int[] fp = footprint(fl);
            int y = G + f * FH, mz = 8 * f;
            // Galerie (assez de place derrière les arcades) : 3 × 4, à 5 blocs de la paroi
            boolean gal = fp[3] <= ZE - 9;
            if (gal) {
                gallery(X0 + 1, ZE - 7, XE - 1, ZE - 5, y);
                galleryLink(fl, y, true, ZE - 7, false, 0, 0, 0);
            }
            java.util.function.IntPredicate okB = x -> m.top(x, ZE + 1) <= mz && m.top(x, ZE + 3) <= mz + 1;   // façade dégagée
            for (int x = X0 + 1; x <= XE - 1; x++) {
                if (!okB.test(x)) continue;
                set(x, y, ZE + 1, acc);
                set(x, y, ZE + 2, acc);
                set(x, y + 1, ZE + 2, fw(x, y + 1, ZE + 2));
                if (x % 2 == 0) set(x, y + 2, ZE + 2, fw(x, y + 2, ZE + 2));
                set(x, y + FH - 1, ZE, acc);
            }
            for (int x0 = X0 + 4; x0 + 3 <= XE - 4; x0 += 7) {
                if (!okB.test(x0 - 2) || !okB.test(x0 + 5)) continue;
                boolean blocked = false;   // une salle touche la paroi : 2 fenêtres à la place de l'arcade
                for (Room rm : fl.rooms) if (rm.b1() >= ZE - 4 && rm.a1() >= x0 - 1 && rm.a0() <= x0 + 4) blocked = true;
                for (int yy = y + 1; yy <= y + 6; yy++) set(x0 - 2, yy, ZE, acc);
                if (blocked) {
                    for (int xx : new int[]{x0 + 1, x0 + 2}) for (int yy = y + 2; yy <= y + 4; yy++) set(xx, yy, ZE, win);
                    continue;
                }
                for (int xx = x0; xx <= x0 + 3; xx++)
                    for (int yy = y + 1; yy <= y + 5; yy++) {
                        if (yy == y + 5 && (xx == x0 || xx == x0 + 3)) continue;
                        set(xx, yy, ZE, null);
                    }
                for (int zz = ZE - 3; zz <= ZE - 1; zz++) {
                    for (int xx = x0; xx <= x0 + 3; xx++) {
                        for (int yy = y + 1; yy <= y + 5; yy++) set(xx, yy, zz, null);
                        set(xx, y + 6, zz, fw(xx, y + 6, zz));
                        set(xx, y, zz, pave);
                    }
                    for (int yy = y + 1; yy <= y + 5; yy++) { set(x0 - 1, yy, zz, fw(x0 - 1, yy, zz)); set(x0 + 4, yy, zz, fw(x0 + 4, yy, zz)); }
                }
                // Fond fermé : fenêtre 2 × 3 (barreaux si la galerie est juste derrière : on voit, on ne passe pas)
                for (int xx = x0; xx <= x0 + 3; xx++)
                    for (int yy = y + 1; yy <= y + 5; yy++) {
                        boolean w = (xx == x0 + 1 || xx == x0 + 2) && yy >= y + 2 && yy <= y + 4;
                        set(xx, yy, ZE - 4, w ? (gal ? bars : win) : fw(xx, yy, ZE - 4));
                        if (w && gal) connectables.add(new int[]{xx, yy, ZE - 4});
                    }
            }
        }
        // Mur nu sous les éboulis : la roche à z = ZE au-dessus de la pente devant devient du mur (corniche en haut, pilastres tous les 6)
        for (int x = X0; x <= XE; x++) {
            int fh = m.top(x, ZE + 1), top8 = m.top(x, ZE);
            for (int yy = Math.max(1, fh); yy <= top8; yy++) {
                int ry = G - 1 + yy;
                BlockState b = getAny(x, ry, ZE);
                if (b != null && rockBlocks.contains(b.getBlock())) setAny(x, ry, ZE, yy == top8 ? acc : fw(x, ry, ZE));
            }
            if ((x - X0) % 6 == 0) for (int yy = Math.max(fh + 1, 8); yy < top8; yy++) if (emptyAny(x, G - 1 + yy, ZE + 1)) setAny(x, G - 1 + yy, ZE + 1, acc);
        }
        // Sommet : terrasse dallée et parapet crénelé
        int[] tp = footprint(last);
        int yS = G + F * FH;
        for (int x = tp[0]; x <= tp[1]; x++) for (int z = tp[2]; z <= tp[3]; z++) set(x, yS - 1, z, pave);
        for (int x = tp[0]; x <= tp[1]; x++) {
            if (m.top(x, ZE) < 8 * F - 1) continue;
            set(x, yS, ZE, fw(x, yS, ZE));
            if (x % 2 == 0) set(x, yS + 1, ZE, fw(x, yS + 1, ZE));
        }
        // Grandes tours au bord de la cour, là où la façade sort de la roche
        for (int tx : new int[]{m.XC - m.WC, m.XC + m.WC}) foot(tx, ZE, 4.5, G - 1, G + 8 * F + 4);
    }

    /** Bordure des façades en montagne : rôle d'habillage f_trim (fiche §10.1). */
    private BlockState faceTrim() { return fr("f_trim"); }

    private final java.util.Map<String, BlockState> fcache = new java.util.HashMap<>();

    /** Bloc d'un rôle d'habillage (f_*) : réglé, sinon défaut du thème, sinon le rôle classique de repli. */
    BlockState fr(String role) {
        return fcache.computeIfAbsent(role, k -> {
            BlockState s = FortressTheme.parse(theme.mrole(k));
            return s != null ? s : r(FortressTheme.fFallback(k));
        });
    }

    /** Bloc d'un rôle de mur intérieur (2.3.1). Le château de Boss givré a une façade claire : ses murs intérieurs aussi. */
    BlockState ir(String role) { return fcache.computeIfAbsent(role, k -> theme.inner(k, model == null && !single)); }

    private Boolean inlaid;

    private boolean inlaid() { return inlaid != null ? inlaid : (inlaid = theme.inlay()); }

    /** Remplissage du massif : ce qu'on voit au fond d'une niche ou d'une porte percée s'accorde aux murs intérieurs. */
    private BlockState filler() { return model != null && inlaid() ? ir("i_mid") : r("wall"); }

    /**
     * Matière d'un mur en dégradé (fiche §10.1) : socle sombre au pied, fissures et accents plus nombreux en bas, mur courant au-dessus.
     * Bruit lissé à la position (aucun tirage : même rendu à chaque génération).
     */
    BlockState wallMat(int x, int y, int z) {
        double t = IslandShaper.noise(x * 0.31 + y * 0.21, z * 0.30 + y * 0.27, theme.id.hashCode() * 31L + 7);
        int h = y - G;
        if (h <= 2) return t < 0.5 ? fr("f_base") : fr("f_low");
        if (h <= 6) return t < 0.25 ? fr("f_crack") : t < 0.40 ? fr("f_acc2") : fr("f_mid");
        return t < 0.12 ? fr("f_crack") : t < 0.20 ? fr("f_acc2") : fr("f_mid");
    }

    /** Mur visible : dégradé en montagne, bloc « wall » du thème sinon. */
    BlockState fw(int x, int y, int z) { return model != null ? wallMat(x, y, z) : r("wall"); }

    /** Bloc d'habillage (murs, cordons, clés, toits, dalles de corniche) : reçoit neige et pendants (fiche §10.4). */
    boolean facadeBlock(BlockState s) {
        if (s == null) return false;
        if (faceWall(s)) return true;
        if (s.equals(r("trim")) || s.equals(r("roof")) || s.equals(r("pillar"))) return true;
        if (model == null) return false;
        BlockState tr = fr("f_trim");
        for (BlockState c : new BlockState[]{tr, slab(tr, false), slab(tr, true), fr("f_light"), fr("f_roof"), fr("f_roof2"), slab(fr("f_roof2"), false)})
            if (s.equals(c)) return true;
        return false;
    }

    /** Bloc de mur de façade (dégradé ou classique) : pour l'usure et les veines. */
    boolean faceWall(BlockState s) {
        if (s == null) return false;
        if (s.equals(r("wall")) || s.equals(r("wall2"))) return true;
        if (inlaid()) for (String k : new String[]{"i_low", "i_mid", "i_crack", "i_acc"}) if (s.equals(ir(k))) return true;
        if (model == null) return false;
        for (String k : new String[]{"f_base", "f_low", "f_mid", "f_crack", "f_acc2"}) if (s.equals(fr(k))) return true;
        return false;
    }

    /** Façade : mur, pilastres (trim) tous les 6, fenêtres lumineuses de 4 de haut entre eux, corniche, parapet crénelé, bannières au bas. */
    private void face(int u0, int u1, int fixed, boolean front, int y0, int yt, int f) {
        BlockState wall = r("wall"), acc = faceTrim(), win = r("rune");
        if (facadeStyle != null) {   // Faille : le style A1 / A2 appliqué à la façade visible
            for (int u = u0; u <= u1; u++) for (int y = y0; y <= yt; y++) faceSet(front, fixed, u, y, 0, faceMat(front, fixed, u, y, 0));
            Side s = front ? new Side(0, new int[]{u0, u1, 0, fixed}) : new Side(3, new int[]{fixed, fixed, u0, u1});
            Room ent = floors.get(0).room(Kind.ENTRANCE);
            if (front && f == 0 && ent != null) { s.skip0 = ent.cx - u0 - 4; s.skip1 = ent.cx - u0 + 4; }
            int yb = G + f * FH;
            if ("A1".equals(facadeStyle)) facadeA1(s, yb, f == 0);
            else facadeA2(s, yb, f == 0, f == floorsCount - 1);
            return;
        }
        // 2.3 — Trois plans (fiche §10.2) : mur (0), saillies (+1 à +3) ; baies « en retrait » grâce à leur encadrement en saillie
        Room ent = floors.get(0).room(Kind.ENTRANCE);
        BlockState sB = slab(acc, false), sT = slab(acc, true), light = fr("f_light"), base = fr("f_base"), low = fr("f_low");
        BlockState shut = shutter(front ? Direction.SOUTH : Direction.WEST);
        BlockState bars = Blocks.IRON_BARS.defaultBlockState(), dark = Blocks.TINTED_GLASS.defaultBlockState();
        for (int u = u0; u <= u1; u++) {
            int m = Math.floorMod(u - u0, 6);
            for (int y = y0; y <= yt; y++) faceSet(front, fixed, u, y, 0, faceMat(front, fixed, u, y, 0));
            boolean nearGate = f == 0 && front && ent != null && Math.abs(u - ent.cx) <= 9;   // ni dans la porte ni dans ses tours de garde
            if (nearGate) {   // la porte a son propre habillage : corniche et parapet simples
                faceSet(front, fixed, u, yt, 1, acc);
                faceSet(front, fixed, u, yt + 1, 0, faceMat(front, fixed, u, yt + 1, 0));
                if (u % 2 == 0) faceSet(front, fixed, u, yt + 2, 0, faceMat(front, fixed, u, yt + 2, 0));
                continue;
            }
            // Socle (rez-de-chaussée) : 3 blocs en saillie de 1, dalle au-dessus, talus au pied ; cordon à chaque plancher au-dessus
            if (f == 0) {
                faceSet(front, fixed, u, y0, 1, base);
                faceSet(front, fixed, u, y0 + 1, 1, base);
                faceSet(front, fixed, u, y0 + 2, 1, low);
                faceSet(front, fixed, u, y0 + 3, 1, sB);
                faceSet(front, fixed, u, y0, 2, base);
            } else faceSet(front, fixed, u, y0, 1, acc);
            // Contrefort tous les 6 : +1 sur toute la hauteur, +2 sur les 4 premiers blocs, dalle au bout
            if (m == 0) {
                for (int y = y0; y < yt; y++) faceSet(front, fixed, u, y, 1, faceMat(front, fixed, u, y, 1));
                for (int y = y0; y <= y0 + 3; y++) faceSet(front, fixed, u, y, 2, faceMat(front, fixed, u, y, 2));
                faceSet(front, fixed, u, y0 + 4, 2, sB);
                faceSet(front, fixed, u, y0, 3, base);
            }
            // Baie de 3 entre deux contreforts
            int bay = Math.floorDiv(u - u0, 6), c = u0 + bay * 6 + 3;
            boolean okBay = c - 2 >= u0 && c + 2 <= u1;
            boolean lit = ((c * 73856093) ^ (y0 * 19349663)) % 2 == 0, shutters = shut != null && ((c * 83492791) ^ (y0 * 2654435)) % 3 != 0;
            if (okBay && f == 0) {   // rez-de-chaussée : meurtrière de 1 × 2 (une baie sur deux porte une bannière)
                boolean banner = Math.floorMod(bay, 2) == 1 && front;
                if (m == 3 && !banner) { faceSet(front, fixed, u, y0 + 4, 0, dark); faceSet(front, fixed, u, y0 + 5, 0, dark); }
                if (m == 3 && banner) attach.add(new Attach(u, yt - 2, fixed + 1, theme.wallBanner().setValue(WallBannerBlock.FACING, Direction.SOUTH), false));
            } else if (okBay && m >= 2 && m <= 4) {
                // derrière : galerie (on voit, on ne passe pas : barreaux) ou massif (bloc lumineux une fois sur deux, sinon verre sombre)
                for (int y = y0 + 1; y <= y0 + (m == 3 ? 4 : 3); y++) {
                    boolean gal = front ? empty(u, y, fixed - 1) : empty(fixed + 1, y, u);
                    BlockState w = gal ? bars : lit ? win : dark;
                    faceSet(front, fixed, u, y, 0, w);
                    if (gal) connectables.add(front ? new int[]{u, y, fixed} : new int[]{fixed, y, u});
                }
                faceSet(front, fixed, u, y0, 1, sB);                       // appui
                if (m != 3) faceSet(front, fixed, u, y0 + 4, 1, sT);      // linteau
                else faceSet(front, fixed, u, y0 + 5, 1, light);          // clé de voûte
            } else if (okBay && shutters && (m == 1 || m == 5))
                for (int y = y0 + 1; y <= y0 + 3; y++) faceSet(front, fixed, u, y, 1, shut);   // volets
            // Mâchicoulis (une dalle haute sur deux), corniche en saillie de 2, parapet crénelé au bord
            if (m != 0 && (u - u0) % 2 == 0) faceSet(front, fixed, u, yt - 1, 1, sT);
            faceSet(front, fixed, u, yt, 1, faceMat(front, fixed, u, yt, 1));
            faceSet(front, fixed, u, yt, 2, acc);
            faceSet(front, fixed, u, yt + 1, 2, Math.floorMod(u, 3) != 1 ? faceMat(front, fixed, u, yt + 1, 2) : sB);
        }
    }

    private final Map<BlockState, BlockState[]> slabCache = new HashMap<>();

    /** Dalle du même bloc (basse ou haute) ; bloc entier s'il n'en existe pas (or, obsidienne…). */
    BlockState slab(BlockState full, boolean top) {
        BlockState[] p = slabCache.computeIfAbsent(full, st -> {
            var id = net.minecraftforge.registries.ForgeRegistries.BLOCKS.getKey(st.getBlock());
            if (id != null) {
                String path = id.getPath();
                String[] cands = {path.replaceAll("_bricks$", "_brick").replaceAll("_tiles$", "_tile").replaceAll("_planks$", "")
                        .replaceAll("_block$", "") + "_slab", path + "_slab"};
                for (String cnd : cands) {
                    var b = net.minecraftforge.registries.ForgeRegistries.BLOCKS.getValue(new net.minecraft.resources.ResourceLocation(id.getNamespace(), cnd));
                    if (b instanceof net.minecraft.world.level.block.SlabBlock) {
                        BlockState lo = b.defaultBlockState();
                        return new BlockState[]{lo, lo.setValue(net.minecraft.world.level.block.SlabBlock.TYPE, net.minecraft.world.level.block.state.properties.SlabType.TOP)};
                    }
                }
            }
            return new BlockState[]{st, st};
        });
        return p[top ? 1 : 0];
    }

    /** Volet ouvert plaqué contre le mur (trappe en bois du thème) ; null au nether et au néant. */
    private BlockState shutter(Direction out) {
        net.minecraft.world.level.block.Block b = switch (theme.id) {
            case "nether", "rift" -> null;
            case "stone" -> Blocks.DARK_OAK_TRAPDOOR;
            case "desert" -> Blocks.ACACIA_TRAPDOOR;
            case "ruins" -> Blocks.OAK_TRAPDOOR;
            default -> Blocks.SPRUCE_TRAPDOOR;
        };
        if (b == null) return null;
        return b.defaultBlockState().setValue(net.minecraft.world.level.block.TrapDoorBlock.FACING, out)
                .setValue(net.minecraft.world.level.block.TrapDoorBlock.OPEN, true);
    }

    /** Matière de mur à la position d'un bloc de façade. */
    private BlockState faceMat(boolean front, int fixed, int u, int y, int o) { return front ? fw(u, y, fixed + o) : fw(fixed - o, y, u); }

    /** Bloc de façade : {@code o} = décalage vers l'extérieur (avant : +z ; gauche : −x). */
    private void faceSet(boolean front, int fixed, int u, int y, int o, BlockState s) {
        if (front) set(u, y, fixed + o, s);
        else set(fixed - o, y, u, s);
    }

    /** Galerie de façade : couloir creusé dans le massif (sol du thème, lanternes suspendues tous les 6). */
    private void gallery(int x0, int z0, int x1, int z1, int y0) {
        markInterior(x0, y0 + 1, z0, x1, y0 + 4, z1);
        int k = (y0 - G) / FH;
        if (x1 - x0 >= z1 - z0) segments.add(new int[]{k, 1, x0, x1, (z0 + z1) / 2, 1});
        else segments.add(new int[]{k, 0, z0, z1, (x0 + x1) / 2, 1});
        box(x0, y0 + 1, z0, x1, y0 + 4, z1, null);
        box(x0, y0, z0, x1, y0, z1, r("floor2"));
        BlockState lant = (theme.wallTorch().is(Blocks.SOUL_WALL_TORCH) ? Blocks.SOUL_LANTERN : Blocks.LANTERN).defaultBlockState().setValue(LanternBlock.HANGING, true);
        boolean alongX = x1 - x0 >= z1 - z0;
        int cx = (x0 + x1) / 2, cz = (z0 + z1) / 2;
        if (alongX) { for (int x = x0 + 3; x <= x1 - 3; x += 6) if (empty(x, y0 + 4, cz)) set(x, y0 + 4, cz, lant); }
        else for (int z = z0 + 3; z <= z1 - 3; z += 6) if (empty(cx, y0 + 4, z)) set(cx, y0 + 4, z, lant);
    }

    /** Meurtrière : fente de 1 × 2 fermée par des barreaux (on voit dehors, personne ne passe). */
    private void slit(int x, int y0, int z) {
        BlockState bars = Blocks.IRON_BARS.defaultBlockState();
        for (int y = y0 + 2; y <= y0 + 3; y++) { set(x, y, z, bars); connectables.add(new int[]{x, y, z}); }
        draftSources.add(new int[]{(y0 - G) / FH, x, z});   // la neige / le sable entre par la meurtrière
    }

    /**
     * Couloir (3 × 4) de la galerie à la salle la plus proche de l'étage : salle de la rangée avant (galerie avant) ou de la colonne
     * de gauche (galerie de gauche). Jamais la salle secrète ni la salle piégée.
     */
    private void galleryLink(Floor fl, int y0, boolean front, int galZ, boolean left, int galX, int lz0, int lz1) {
        Room best = null;
        int bd = Integer.MAX_VALUE;
        boolean viaFront = false;
        for (Room rm : fl.rooms) {
            if (rm.kind == Kind.SECRET || rm.kind == Kind.TRAP || rm.kind == Kind.STAIRS) continue;
            if (front && rm.cj == fl.oz + fl.h - 1) {
                int d = galZ - rm.b1();
                if (d > 0 && d < bd) { bd = d; best = rm; viaFront = true; }
            }
            if (left && rm.ci == fl.ox && rm.cz - 1 >= lz0 && rm.cz + 1 <= lz1) {
                int d = rm.a0() - galX;
                if (d > 0 && d < bd) { bd = d; best = rm; viaFront = false; }
            }
        }
        if (best == null) return;
        BlockState floor = r("floor2");
        // porte de la salle (le décor la laisse libre) ; 3e valeur = porte de galerie, hors empreinte du plan
        best.doors.add(viaFront ? new int[]{0, 1, 1} : new int[]{-1, 0, 1});
        int k = (y0 - G) / FH;
        if (viaFront) {
            markInterior(best.cx - 1, y0 + 1, best.b1() + 1, best.cx + 1, y0 + 4, galZ - 1);
            segments.add(new int[]{k, 0, best.b1() + 1, galZ - 1, best.cx, 1});
            box(best.cx - 1, y0 + 1, best.b1() + 1, best.cx + 1, y0 + 4, galZ - 1, null);
            box(best.cx - 1, y0, best.b1() + 1, best.cx + 1, y0, galZ - 1, floor);
        } else {
            markInterior(galX + 1, y0 + 1, best.cz - 1, best.a0() - 1, y0 + 4, best.cz + 1);
            segments.add(new int[]{k, 1, galX + 1, best.a0() - 1, best.cz, 1});
            box(galX + 1, y0 + 1, best.cz - 1, best.a0() - 1, y0 + 4, best.cz + 1, null);
            box(galX + 1, y0, best.cz - 1, best.a0() - 1, y0, best.cz + 1, floor);
        }
    }

    /** Donjon rond (rayon 5,5, 15 de haut, drapeau) à côté de l'arène du sommet, posé sur la dernière terrasse. */
    private void summitKeep() {
        Floor last = floors.get(floorsCount - 1), f0 = floors.get(0);
        int XE = cellX(f0.ox + f0.w) - 1, sxMin = facadePos[floorsCount - 1][0];
        int cx = cellX(ki(last.stairs)) + CELL / 2, cz = cellZ(kj(last.stairs)) + CELL / 2;
        int need = (int) Math.ceil(summitR + 2 + (model == Model.PYRAMID ? 8 : 5.5) + 2);
        int kx = cx + need <= XE - 6 ? cx + need : cx - need >= sxMin + 6 ? cx - need : Integer.MIN_VALUE;
        if (kx == Integer.MIN_VALUE) return;
        keepAt = new int[]{kx, cz - 3};
    }

    /** Position du donjon du sommet (posé après l'arène). */
    int[] keepAt;

    private void keep() {
        int yS = G + floorsCount * FH;
        if (keepAt != null) {
            if (model == Model.PYRAMID) squareKeep(keepAt[0], keepAt[1], yS);
            else tower(keepAt[0], keepAt[1], 5.5, yS, yS + 15, true);
        }
        if (model == Model.PYRAMID) { rockWindows(); cascade(); }
    }

    /** Donjon carré 11 × 11 dans l'entaille du sommet : 18 de haut, 2 bandeaux, fenêtres en façade, toit en escalier, 2 échauguettes, drapeau. */
    private void squareKeep(int cx, int cz, int yS) {
        BlockState acc = faceTrim(), win = r("rune"), roof = fr("f_roof");
        int h = 18;
        box(cx - 5, yS, cz - 5, cx + 5, yS, cz + 5, r("floor2"));
        for (int x = cx - 5; x <= cx + 5; x++)
            for (int z = cz - 5; z <= cz + 5; z++) {
                boolean e = Math.abs(x - cx) == 5 || Math.abs(z - cz) == 5;
                if (!e) continue;
                for (int y = yS + 1; y <= yS + h - 1; y++) set(x, y, z, y == yS + 9 || y == yS + h - 1 ? acc : fw(x, y, z));
                if ((x + z) % 2 == 0) set(x, yS + h, z, fw(x, yS + h, z));
            }
        for (int y : new int[]{yS + 4, yS + 5, yS + 12, yS + 13}) for (int dx : new int[]{-3, 0, 3}) set(cx + dx, y, cz + 5, win);
        BlockState roof2 = fr("f_roof2");
        for (int k = 0; ; k++) {   // toit pyramidal en escalier, 2 tons (1 rang sur 3), débord de 1, faîte en toit 2
            int a = 6 - k;
            if (a < 0) break;
            for (int dy = 0; dy <= 1; dy++) {
                int y = yS + h + 1 + k * 2 + dy;
                BlockState rf = a == 0 || (2 * k + dy) % 3 == 2 ? roof2 : roof;
                for (int x = cx - a; x <= cx + a; x++) for (int z : new int[]{cz - a, cz + a}) if (a <= 1 || !roofHole(x, y, z)) set(x, y, z, rf);
                for (int z = cz - a; z <= cz + a; z++) for (int x : new int[]{cx - a, cx + a}) if (a <= 1 || !roofHole(x, y, z)) set(x, y, z, rf);
            }
        }
        // Lucarne éclairée sur le pan avant, cheminée qui fume à l'arrière
        int yl = yS + h + 1 + 2 * 2;
        set(cx, yl, cz + 4, win);
        set(cx, yl + 1, cz + 4, win);
        set(cx, yl + 2, cz + 5, slab(roof2, false));
        chimney(cx + 2, cz - 2, yS + h, yS + h + 12);
        int ya = yS + h + 1 + 7 * 2;
        set(cx, ya, cz, r("fence"));
        set(cx, ya + 1, cz, r("fence"));
        attach.add(new Attach(cx, ya + 2, cz, theme.standingBanner(), false));
        for (int sx : new int[]{-5, 5}) for (int sz : new int[]{-5, 5}) tower(cx + sx, cz + sz, 1.8, yS + 10, yS + h, true);   // échauguettes aux 4 angles
        for (int side = 0; side < 4; side++) keepFace(cx, cz, yS, h, side, win);
    }

    /**
     * 2.4 — Relief d'une face du donjon carré (0 sud, 1 nord, 2 est, 3 ouest) : soubassement, pilastres, cordon à mi-hauteur,
     * trois fenêtres par niveau avec appui et linteau, mâchicoulis sous le toit. Seulement dans le vide : le terrain est gardé.
     */
    private void keepFace(int cx, int cz, int yS, int h, int side, BlockState win) {
        BlockState trim = faceTrim(), sB = slab(trim, false), sT = slab(trim, true), base = fr("f_base"), low = fr("f_low"), light = fr("f_light");
        for (int u = -6; u <= 6; u++) {
            int a = Math.abs(u);
            boolean pil = a == 5 || a == 1, bay = a == 3 || a == 0;
            for (int y = yS + 1; y < yS + h; y++) {
                int r = y - yS;
                BlockState s = null;
                if (r == 1) s = base;
                else if (r == 9) s = pil ? trim : sB;                                   // cordon
                else if (r == h - 1) s = pil ? trim : a % 2 == 0 ? sT : null;           // mâchicoulis
                else if (a == 6) continue;
                else if (pil) s = r == 2 ? base : r == 3 || r == 10 ? low : r == 8 || r == h - 2 || a == 5 && r % 2 == 0 && !"nether".equals(theme.id) ? light : fw(cx + u, y, cz + side);
                else if (r == 2) s = sB;
                else if (bay && (r == 3 || r == 11)) s = sT;                            // appuis
                else if (bay && (r == 6 || r == 14)) s = sB;                            // linteaux
                if (s == null) continue;
                int x = side == 0 || side == 1 ? cx + u : side == 2 ? cx + 6 : cx - 6, z = side == 0 ? cz + 6 : side == 1 ? cz - 6 : cz + u;
                if (emptyAny(x, y, z)) put(x, y, z, s);
            }
        }
        for (int y : new int[]{yS + 4, yS + 5, yS + 12, yS + 13})
            for (int u : new int[]{-3, 0, 3}) set(side == 0 || side == 1 ? cx + u : side == 2 ? cx + 5 : cx - 5, y, side == 0 ? cz + 5 : side == 1 ? cz - 5 : cz + u, win);
    }

    /** Pyramide : ~10 fenêtres de 1 × 2 creusées dans la roche (bloc lumineux, appui), sur la première roche vue de l'avant. */
    private void rockWindows() {
        MountainShaper m = mountainShaper;
        Floor f0 = floors.get(0);
        int X0 = cellX(f0.ox), XE = cellX(f0.ox + f0.w) - 1;
        Random wr = new Random(facadeSeed ^ 0xF3E5L);
        BlockState win = r("rune"), acc = faceTrim();
        for (int n = 0, tries = 0; n < 10 && tries < 200; tries++) {
            int x = m.xmin + 15 + wr.nextInt(Math.max(1, m.xmax - m.xmin - 30));
            if (x >= X0 - 8 && x <= XE + 8) continue;
            int y = 6 + wr.nextInt(45);
            int ry = G - 1 + y;
            Integer zf = null;
            for (int z = m.zmax; z >= m.zmin; z--) {
                BlockState b = getAny(x, ry, z);
                if (b != null) { if (rockBlocks.contains(b.getBlock())) zf = z; break; }
            }
            if (zf == null || !emptyAny(x, ry, zf + 1)) continue;
            setAny(x, ry, zf, win);
            setAny(x, ry + 1, zf, win);
            if (emptyAny(x, ry - 1, zf + 1)) setAny(x, ry - 1, zf + 1, acc);
            n++;
        }
    }

    /**
     * Pyramide : cascade de 3 de large du point le plus haut d'un flanc jusqu'au pied, puis un bassin de rayon 4,5. Givre : glace bleue ;
     * nether : coulée de magma (de la vraie lave s'écoulerait partout) et bassin de lave fermé, rien d'inflammable à 2 blocs.
     * Sur le flanc ouest : le flanc est accueille la clairière annexe.
     */
    private void cascade() {
        MountainShaper m = mountainShaper;
        Floor f0 = floors.get(0);
        int X0 = cellX(f0.ox);
        boolean nether = "nether".equals(theme.id);
        BlockState stream = nether ? Blocks.MAGMA_BLOCK.defaultBlockState() : mb("m_fall", Blocks.BLUE_ICE.defaultBlockState());
        if (!nether && !stream.getFluidState().isEmpty()) stream = Blocks.BLUE_ICE.defaultBlockState();   // jamais de liquide qui coule
        BlockState pool = nether ? Blocks.LAVA.defaultBlockState() : stream;
        int xf = Math.max(m.xmin + 6, X0 - 20);
        int zt = m.zmin, tm = -1;
        for (int z = m.zmin; z <= m.zmax; z++) { int t = m.top(xf, z); if (t > tm) { tm = t; zt = z; } }
        if (tm < 10) return;
        int ze = zt;
        for (int x = xf; x <= xf + 2; x++)
            for (int z = zt; z < m.zmax; z++) {
                int t0 = m.top(x, z), t1 = m.top(x, z + 1);
                if (t0 <= 0) { ze = Math.max(ze, z); break; }
                setAny(x, G - 1 + t0 + 1, z, stream);
                if (t1 < t0 - 1) for (int y = t1 + 1; y <= t0; y++) setAny(x, G - 1 + y, z + 1, stream);
            }
        java.util.List<int[]> cells = new ArrayList<>();
        for (int x = xf - 4; x <= xf + 6; x++)
            for (int z = ze - 2; z <= ze + 8; z++)
                if (Math.hypot(x - xf - 1, (z - ze - 3) * 0.9) < 4.6 && m.depth(x, z) > 0 && m.top(x, z) <= 0) cells.add(new int[]{x, z});
        java.util.Set<Long> in = new java.util.HashSet<>();
        for (int[] c : cells) in.add(xz(c[0], c[1]));
        for (int[] c : cells) {
            boolean closed = !emptyAny(c[0], G - 2, c[1]);   // bassin fermé : fond plein, et chaque voisin est du bassin ou du sol (la lave ne déborde pas)
            for (int[] o : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}})
                if (!in.contains(xz(c[0] + o[0], c[1] + o[1])) && emptyAny(c[0] + o[0], G - 1, c[1] + o[1])) closed = false;
            setAny(c[0], G - 1, c[1], closed ? pool : stream);
        }
        if (nether) for (int[] c : cells)   // rien d'inflammable à moins de 2 blocs de la lave
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) for (int dy = -1; dy <= 3; dy++) {
                BlockState b = getAny(c[0] + dx, G - 1 + dy, c[1] + dz);
                if (b != null && b.ignitedByLava()) setAny(c[0] + dx, G - 1 + dy, c[1] + dz, dy <= 0 ? Blocks.NETHERRACK.defaultBlockState() : null);
            }
    }

    /** 2.3 — Jardin en montagne : {centre x, centre z, demi-profondeur} (null = place d'origine). */
    private int[] gardenAt;

    /** Bloc d'un rôle de montagne (valeur du thème, sinon {@code fb}). */
    BlockState mb(String role, BlockState fb) {
        BlockState s = FortressTheme.parse(theme.mrole(role));
        return s != null ? s : fb;
    }

    private BlockState mLayer() { return FortressTheme.parse(theme.mrole("m_layer")); }

    private double layerChance() {
        BlockState l = mLayer();
        return l == null ? 0 : l.is(Blocks.SNOW) ? 0.82 : 0.3;
    }

    /** Arbre de la montagne (rôle m_tree) posé sur l'île en (x, z). */
    private void mountainTree(int x, int z) {
        String t = theme.mrole("m_tree");
        int h = 5 + rng.nextInt(4);
        switch (t) {
            case "cactus" -> {
                int ch = 2 + rng.nextInt(3);
                for (int y = 0; y < ch; y++) setAny(x, G + y, z, Blocks.CACTUS.defaultBlockState());
                if (rng.nextBoolean() && emptyAny(x + 2, G, z) && !emptyAny(x + 2, G - 1, z)) setAny(x + 2, G, z, Blocks.DEAD_BUSH.defaultBlockState());
            }
            case "chorus" -> {
                for (int y = 0; y < h - 1; y++) setAny(x, G + y, z, Blocks.CHORUS_PLANT.defaultBlockState());
                setAny(x, G + h - 1, z, Blocks.CHORUS_FLOWER.defaultBlockState());
            }
            case "spruce" -> {
                BlockState log = Blocks.SPRUCE_LOG.defaultBlockState(), leaf = leaf(Blocks.SPRUCE_LEAVES.defaultBlockState());
                for (int y = 0; y <= h; y++) setAny(x, G + y, z, log);
                for (int y = 2; y <= h + 1; y++) {
                    double rr = 2.7 * (1 - (y - 2) / (double) Math.max(1, h - 1)) + 0.4 + (y % 2 == 1 ? 0.5 : 0);
                    for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++)
                        if ((dx != 0 || dz != 0 || y > h) && Math.hypot(dx, dz) <= rr && emptyAny(x + dx, G + y, z + dz)) setAny(x + dx, G + y, z + dz, leaf);
                }
                setAny(x, G + h + 2, z, leaf);
            }
            default -> gardenTree(gardenPal(), x, z);   // chêne, champignon géant (crimson), chêne à lianes : arbres du thème
        }
    }

    /** Pic du décor (rôle m_spike) : aiguille effilée ou colonne, ou rocher pour les pierres. */
    private void mountainSpike(int x, int z) {
        BlockState s = mb("m_spike", Blocks.STONE.defaultBlockState());
        int h = 6 + rng.nextInt(7);
        boolean boulder = s.is(Blocks.STONE) || s.is(Blocks.MOSSY_COBBLESTONE) || s.is(Blocks.COBBLESTONE);
        if (boulder) {
            double r = 2 + rng.nextDouble();
            for (int dx = -3; dx <= 3; dx++) for (int dy = -1; dy <= 3; dy++) for (int dz = -3; dz <= 3; dz++)
                if (Math.hypot(dx, Math.hypot(dy * 1.2, dz)) <= r) setAny(x + dx, G + dy, z + dz, s);
            return;
        }
        for (int y = 0; y < h; y++) {
            double rr = 1.7 * (1 - y / (double) h) + 0.3;
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) if (Math.hypot(dx, dz) <= rr) setAny(x + dx, G + y, z + dz, s);
        }
    }

    /** Contrôle « coque sans trou » (gencheck) : colonnes de montagne hors grille dont le sommet n'a pas de bloc. */
    public int mountainHoles() {
        if (mountainShaper == null) return 0;
        int[] n = {0};
        Floor f0 = floors.get(0);
        int X0 = cellX(f0.ox), XE = cellX(f0.ox + f0.w) - 1, Z0 = cellZ(f0.oz), ZE = cellZ(f0.oz + f0.h) - 1;
        mountainShaper.forEachColumn((x, z) -> {
            if (x >= X0 - 6 && x <= XE + 6 && z >= Z0 - 6 && z <= ZE + 6) return;   // la forteresse et ses tours passent devant
            if (lairCols.contains(xz(x, z)) || visitCols.contains(xz(x, z))) return;   // maison encastrée dans la pente, faille d'entrée du Repaire (voulue)
            if (emptyAny(x, G - 1 + mountainShaper.top(x, z), z)) n[0]++;
        });
        return n[0];
    }

    // ─── 2.3 — Contrôle d'accès : une seule entrée (la porte du bas) ───

    private final Map<BlockState, Byte> passCache = new HashMap<>();

    /**
     * 0 = bloque, 1 = traversable (air, torche, eau…), 2 = bas (tapis, neige ≤ 4, dalle) : traversable et on tient dessus,
     * 3 = haut (barrière, muret : 1,5 bloc) : bloque, et on ne peut pas monter dessus en sautant.
     */
    byte pass(BlockState s) {
        if (s == null) return 1;
        return passCache.computeIfAbsent(s, st -> {
            var sh = st.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO);
            if (sh.isEmpty()) return (byte) 1;
            double h = sh.max(Direction.Axis.Y);
            return h <= 0.5 ? (byte) 2 : h > 1.0 ? (byte) 3 : (byte) 0;
        });
    }

    /**
     * Marcheur simulé depuis l'extérieur (bords de la grille et chute depuis le ciel) : il avance, monte d'un bloc, tombe. Porte du bas
     * fermée, barreaux et grilles fermés comme au début de l'étage. @return {fuites, x, y, z, étage} : cases de salle, de couloir ou de
     * galerie atteintes (hors cage d'escalier) ; {0} si aucune.
     */
    public int[] accessAudit() {
        java.util.BitSet blocked = new java.util.BitSet(sizeX * sizeY * sizeZ);
        Room ent = floors.get(0).room(Kind.ENTRANCE);
        if (ent != null) {   // la porte principale est fermée pour ce contrôle
            int z1 = footprint(floors.get(0))[3];
            for (int x = ent.cx - 2; x <= ent.cx + 2; x++) for (int y = G + 1; y <= G + 6; y++)
                for (int z = ent.b1() + 1; z <= z1 + 1; z++) if (in(x, y, z)) blocked.set(idx(x, y, z));
        }
        java.util.BitSet target = new java.util.BitSet(sizeX * sizeY * sizeZ);
        for (Room rm : rooms)
            for (int x = rm.a0(); x <= rm.a1(); x++) for (int z = rm.b0(); z <= rm.b1(); z++)
                for (int y = rm.y0 + 1; y <= rm.y0 + INNER; y++) if (in(x, y, z) && !stairZone(x, y, z)) target.set(idx(x, y, z));
        for (int i : interior) target.set(i);
        java.util.BitSet seen = new java.util.BitSet(sizeX * sizeY * sizeZ);
        it.unimi.dsi.fastutil.ints.IntArrayFIFOQueue q = new it.unimi.dsi.fastutil.ints.IntArrayFIFOQueue();
        java.util.function.IntConsumer visit = i -> { if (!seen.get(i)) { seen.set(i); q.enqueue(i); } };
        for (int x = 0; x < sizeX; x++)
            for (int z = 0; z < sizeZ; z++) {
                boolean edge = x == 0 || z == 0 || x == sizeX - 1 || z == sizeZ - 1;
                if (edge) { for (int y = 0; y < sizeY - 1; y++) if (stand(x, y, z, blocked)) visit.accept(idx(x, y, z)); }
                else if (free(x, sizeY - 1, z, blocked)) {   // chute depuis le ciel (la montagne dépasse la grille)
                    for (int y = sizeY - 2; y >= 0; y--) {
                        if (stand(x, y, z, blocked)) { visit.accept(idx(x, y, z)); break; }
                        if (!free(x, y, z, blocked)) break;
                    }
                }
            }
        int leaks = 0;
        int[] first = null;
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        while (!q.isEmpty()) {
            int i = q.dequeueInt();
            int z = i % sizeZ, xy = i / sizeZ, y = xy % sizeY, x = xy / sizeY;
            if (target.get(i)) { leaks++; if (first == null) first = new int[]{x, y, z, Math.floorDiv(y - 1 - G, FH)}; }
            for (int[] d : dirs) {
                int nx = x + d[0], nz = z + d[1];
                if (!in(nx, y, nz)) continue;
                if (stand(nx, y, nz, blocked)) { visit.accept(idx(nx, y, nz)); continue; }
                if (y + 2 < sizeY && free(x, y + 2, z, blocked) && stand(nx, y + 1, nz, blocked)) { visit.accept(idx(nx, y + 1, nz)); continue; }
                if (free(nx, y, nz, blocked) && free(nx, y + 1, nz, blocked))
                    for (int yy = y - 1; yy >= 0; yy--) {
                        if (stand(nx, yy, nz, blocked)) { visit.accept(idx(nx, yy, nz)); break; }
                        if (!free(nx, yy, nz, blocked)) break;
                    }
            }
        }
        return leaks == 0 ? new int[]{0} : new int[]{leaks, first[0], first[1], first[2], first[3]};
    }

    private boolean free(int x, int y, int z, java.util.BitSet blocked) {
        if (!in(x, y, z)) return y >= sizeY;
        if (blocked.get(idx(x, y, z))) return false;
        byte p = pass(get(x, y, z));
        if (p == 0 || p == 3) return false;
        return y == 0 || !in(x, y - 1, z) || pass(get(x, y - 1, z)) != 3;   // la case au-dessus d'une barrière est occupée par son demi-bloc
    }

    private boolean stand(int x, int y, int z, java.util.BitSet blocked) {
        if (!free(x, y, z, blocked) || !free(x, y + 1, z, blocked)) return false;
        if (pass(get(x, y, z)) == 2) return true;
        return y > 0 && in(x, y - 1, z) && (blocked.get(idx(x, y - 1, z)) || pass(get(x, y - 1, z)) == 0);
    }

    /** Empreinte du plan (étages, salles, couloirs, escaliers) : même seed ⇒ même empreinte, montagne ou pas. */
    public String planHash() {
        StringBuilder sb = new StringBuilder();
        for (Floor fl : floors) {
            sb.append('F').append(fl.k).append(',').append(fl.ox).append(',').append(fl.oz).append(',').append(fl.w).append(',').append(fl.h)
                    .append(',').append(fl.entrance).append(',').append(fl.stairs).append(',').append(fl.objective);
            for (long[] e : fl.edges) sb.append('e').append(e[0]).append(':').append(e[1]);
            if (fl.secret != null) sb.append('s').append(fl.secret[0]).append(':').append(fl.secret[1]);
        }
        for (Room rm : rooms) {
            sb.append('R').append(rm.kind).append(',').append(rm.cx).append(',').append(rm.cz).append(',').append(rm.y0).append(',')
                    .append(rm.sx).append(',').append(rm.sz);
            for (int[] d : rm.doors) if (d.length == 2) sb.append('d').append(d[0]).append(d[1]);   // hors portes de galerie (2.3)
        }
        long h = 1125899906842597L;
        for (int i = 0; i < sb.length(); i++) h = 31 * h + sb.charAt(i);
        return Long.toHexString(h);
    }

    public interface BlockVisitor { void visit(int x, int y, int z, BlockState s); }

    BlockState r(String role) { return theme.block(role); }

    private int cellX(int i) { return MARGIN + i * CELL; }

    private int cellZ(int j) { return MARGIN + j * CELL; }

    private static long key(int i, int j) { return ((long) i << 32) | (j & 0xffffffffL); }

    private static int ki(long c) { return (int) (c >> 32); }

    private static int kj(long c) { return (int) c; }

    // ─── Plan général ───

    /** 2.3.1 — Balcon du Boss : {x, y du sol + 1, z où il se tient, z de l'arche, z au fond du passage}, ou null (pas de façade dégagée). */
    public int[] balcony;
    /** Toits posés, avec leurs bâtiments à visiter ({@link RoofVisit}), ou null. */
    RoofPass roofPass;
    /** Toits habillés (coupé par le banc d'essai pour comparer). */
    static boolean roofs = true;
    /** Lieux visitables (coupé par le banc d'essai pour comparer). */
    static boolean visitable = true;

    /** Roche ou sol de la montagne (contre laquelle un toit peut venir s'appuyer). */
    boolean natural(BlockState s) { return s != null && rockBlocks.contains(s.getBlock()); }

    /** Tour du thème posée sur un toit. */
    void roofTower(int cx, int cz, double R, int yb, int yt, int idx) {
        if (facadeStyle != null) towerT2(cx, cz, R, yb, yt, idx);
        else if (model == null && facadeTheme != null) new ThemeFacades(this, facadeTheme, facadeSeed).tower(cx, cz, R, yb, yt, idx);
        else tower(cx, cz, R, yb, yt, true);
    }

    private void build(List<Objective> objectives) {
        List<int[]> rects = new ArrayList<>();
        int ox = 0, oz = 0, w = gw, h = gh;
        for (int k = 0; k < floorsCount; k++) {
            rects.add(new int[]{ox, oz, w, h});
            // l'étage suivant recule depuis la gauche ou depuis l'avant : terrasses visibles depuis le pont
            if ((k % 2 == 0 && w > 2) || h <= 2) {
                if (w > 2) { ox++; w--; }
            } else h--;
        }
        long entrance = key(rects.get(0)[0] + rects.get(0)[2] / 2, rects.get(0)[1] + rects.get(0)[3] - 1);
        Objective[] all = Objective.values();
        for (int k = 0; k < floorsCount; k++) {
            Objective obj = objectives != null && k < objectives.size() && objectives.get(k) != null ? objectives.get(k) : all[rng.nextInt(all.length)];
            Floor fl = planFloor(k, rects.get(k), entrance, k + 1 < floorsCount ? rects.get(k + 1) : null, obj, k == floorsCount - 1);
            floors.add(fl);
            rooms.addAll(fl.rooms);
            entrance = fl.stairs;
        }
        pickGarden();
        if (model != null) {
            dryRun(() -> { island(); garden(); });   // mêmes tirages qu'en classique, rien de posé
            mountain();                              // 2.3 : relief, île, clairière annexe (tirages dérivés)
        } else {
            island();
            garden();
            restyleClassicGarden();
        }
        for (Floor fl : floors) massFloor(fl);
        for (Floor fl : floors) carveFloor(fl);
        if (model == Model.TERRACES || model == Model.PYRAMID) terraces();   // 2.3 : gradins resserrés, pyramide (maquette 1)
        else if (model == Model.CLIFF) cliff();                               // 2.3 : falaise à arcades
        else exterior();
        summit();
        if (model != null) keep();
        for (Floor fl : floors) stairs(fl);
        for (Room rm : rooms) decorate(rm);
        if (living) new LivingPass(this, facadeSeed).corridors();   // 2.3 : couloir vivant
        nook();
        vault();
        gate();
        if (roofs) {   // 2.3.1 : toits, chemins de ronde et balcon du Boss
            RoofPass rp = new RoofPass(this, facadeSeed);
            rp.run();
            balcony = rp.balcony;
            roofPass = rp;
        }
        if (model != null) {   // 2.3 : usure des façades (neige, stalactites, lianes, veines)
            Floor f0 = floors.get(0);
            new LivingPass(this, facadeSeed).weather(cellX(f0.ox) - 8, cellX(f0.ox + f0.w) + 7, cellZ(f0.oz) - 8, cellZ(f0.oz + f0.h) + 7);
            lair();   // 2.3 : Repaire (passage secret et mini-boss), 1 fois sur 2
            if (!boss && (n >= 2 || forceCave != null)) new CavePass(this, facadeSeed).run();   // 2.4 : grotte secrète derrière un mur fissuré, 1 fois sur 3
            if (!boss && visitable) new VisitPass(this, facadeSeed).run();   // 2.4 : tours, donjon et hameau visitables
            if (!boss && visitable) (cryptPass = new CryptPass(this, facadeSeed)).run();   // 2.4 : crypte sous l'île, 1 fois sur 3
        }
        if (visitable && roofPass != null) new RoofVisit(this, facadeSeed).run();   // 2.4 : bâtiments des toits et repaire du Boss
        if (lift != null) box(lift[0] - 1, lift[3] + 1, lift[1] - 1, lift[0] + 1, lift[3] + 1, lift[1] + 1, null);   // ni neige ni tapis sur le plateau du haut
        sealLava();
        if (model == null) dressIsland(); else dressMountain();
        if (cryptPass != null) cryptPass.dig();   // après le modelé du terrain, qui retaille le dessous des bords
        clearTrail();
        settleChorus();
    }

    /** 2.3 — Couloirs et galeries (couloir vivant) : {étage, le long de x ? 1 : 0, u0, u1, centre, 0 couloir / 1 galerie}. */
    final List<int[]> segments = new ArrayList<>();
    /** Sources d'accumulation (meurtrières) : {étage, x, z}. */
    final List<int[]> draftSources = new ArrayList<>();
    /** Cases d'air intérieures des couloirs et galeries (clés de la grille). */
    final java.util.Set<Integer> interior = new java.util.HashSet<>();

    int key(int x, int y, int z) { return in(x, y, z) ? idx(x, y, z) : -1; }

    /** 2.3.1 — Niches de lave des murs (Nether) : si une salle ou un couloir voisin a ouvert un côté, la lave devient du magma (rien ne coule). */
    private void sealLava() {
        if (!"nether".equals(theme.id)) return;
        for (Room rm : rooms) {
            int y = rm.y0 + 2;
            for (int x = rm.a0() - 1; x <= rm.a1() + 1; x++)
                for (int z = rm.b0() - 1; z <= rm.b1() + 1; z++) {
                    BlockState s = get(x, y, z);
                    if (s == null || !s.is(Blocks.LAVA)) continue;
                    if (empty(x + 1, y, z) || empty(x - 1, y, z) || empty(x, y, z + 1) || empty(x, y, z - 1) || empty(x, y - 1, z))
                        set(x, y, z, Blocks.MAGMA_BLOCK.defaultBlockState());
                }
        }
    }

    private void markInterior(int x0, int y0, int z0, int x1, int y1, int z1) {
        if (!living) return;
        for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) if (in(x, y, z)) interior.add(idx(x, y, z));
    }

    /** Case d'air à l'extérieur (ni salle, ni couloir, ni galerie). */
    boolean outside(int x, int y, int z) {
        if (interior.contains(key(x, y, z))) return false;
        for (Room rm : rooms) if (x >= rm.a0() - 1 && x <= rm.a1() + 1 && z >= rm.b0() - 1 && z <= rm.b1() + 1 && y >= rm.y0 && y <= rm.y0 + FH - 1) return false;
        return true;
    }

    // ─── 2.2 — Recoin du Colporteur (marchand caché) ───

    /**
     * Recoin caché : {porte x, porte y (bas), porte z, place x, place y, place z, étage, sortie x, sortie z}, ou null.
     * Une alcôve de 3 × 3 creusée dans le massif derrière le mur d'une salle, fermée par un mur discret de 2 de haut
     * (bloc ciselé du thème) qui s'ouvre au clic droit.
     */
    public int[] nook;

    /** Bloc « légèrement différent » du mur qui cache le recoin. */
    public BlockState nookDoor() {
        return switch (theme.id) {
            case "stone", "ruins" -> Blocks.CHISELED_STONE_BRICKS.defaultBlockState();
            case "nether" -> Blocks.CHISELED_NETHER_BRICKS.defaultBlockState();
            case "frost" -> Blocks.CHISELED_QUARTZ_BLOCK.defaultBlockState();
            case "desert" -> Blocks.CHISELED_SANDSTONE.defaultBlockState();
            case "rift" -> Blocks.CHISELED_POLISHED_BLACKSTONE.defaultBlockState();
            default -> r("trim");
        };
    }

    private void nook() {
        Random nr = new Random(facadeSeed ^ 0x7E0C0FFEEL);   // graine dérivée : le plan ne change pas
        List<Room> cand = new ArrayList<>();
        for (Room rm : rooms) if (rm.k < floorsCount && (rm.kind == Kind.COMBAT || rm.kind == Kind.GALLERY || rm.kind == Kind.CHEST)) cand.add(rm);
        Collections.shuffle(cand, nr);
        int[][] sides = {{0, -1}, {0, 1}, {-1, 0}, {1, 0}};
        for (Room rm : cand) {
            List<int[]> sl = new ArrayList<>(java.util.Arrays.asList(sides));
            Collections.shuffle(sl, nr);
            for (int[] o : sl) {
                int ox = o[0], oz = o[1], px = Math.abs(oz), pz = Math.abs(ox);
                int wallX = ox < 0 ? rm.a0() - 1 : ox > 0 ? rm.a1() + 1 : 0, wallZ = oz < 0 ? rm.b0() - 1 : oz > 0 ? rm.b1() + 1 : 0;
                int t0 = ox == 0 ? rm.a0() + 2 : rm.b0() + 2, t1 = ox == 0 ? rm.a1() - 2 : rm.b1() - 2;
                List<Integer> ts = new ArrayList<>();
                for (int t = t0; t <= t1; t++) ts.add(t);
                Collections.shuffle(ts, nr);
                for (int t : ts) {
                    int dx = ox == 0 ? t : wallX, dz = ox == 0 ? wallZ : t, y0 = rm.y0;
                    if (!nookFits(dx, dz, ox, oz, px, pz, y0)) continue;
                    // Alcôve : 3 de large, 3 de profondeur, 3 de haut ; sol du thème, lanterne au plafond
                    for (int d = 1; d <= 3; d++)
                        for (int s = -1; s <= 1; s++) {
                            int x = dx + ox * d + px * s, z = dz + oz * d + pz * s;
                            for (int y = y0 + 1; y <= y0 + 3; y++) set(x, y, z, null);
                            set(x, y0, z, r("floor"));
                        }
                    int sx = dx + ox * 2, sz = dz + oz * 2;
                    set(sx, y0 + 3, sz, Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
                    set(dx, y0 + 1, dz, nookDoor());
                    set(dx, y0 + 2, dz, nookDoor());
                    nook = new int[]{dx, y0 + 1, dz, sx, y0 + 1, sz, rm.k, dx - ox, dz - oz};
                    return;
                }
            }
        }
    }

    // ─── 2.2 — Salle forte (crochetage) ───

    /**
     * Salle forte (environ 1 forteresse sur 3) : {porte x, porte y (bas), porte z, coffre x, coffre y, coffre z, étage, sortie x, sortie z,
     * sens x, sens z}, ou null. Une chambre de 3 × 3 derrière le mur d'une salle, fermée par une porte de fer (posée au début de la
     * forteresse, voir ConquestVault) ; le coffre-fort au fond, de l'or autour.
     */
    public int[] vault;

    private void vault() {
        Random vr = new Random(facadeSeed ^ 0x5AFEC0DEL);
        if (vr.nextInt(3) != 0) return;
        List<Room> cand = new ArrayList<>();
        for (Room rm : rooms) if (rm.k < floorsCount && (rm.kind == Kind.COMBAT || rm.kind == Kind.GALLERY || rm.kind == Kind.CHEST)) cand.add(rm);
        Collections.shuffle(cand, vr);
        int[][] sides = {{0, -1}, {0, 1}, {-1, 0}, {1, 0}};
        for (Room rm : cand) {
            List<int[]> sl = new ArrayList<>(java.util.Arrays.asList(sides));
            Collections.shuffle(sl, vr);
            for (int[] o : sl) {
                int ox = o[0], oz = o[1], px = Math.abs(oz), pz = Math.abs(ox);
                int wallX = ox < 0 ? rm.a0() - 1 : ox > 0 ? rm.a1() + 1 : 0, wallZ = oz < 0 ? rm.b0() - 1 : oz > 0 ? rm.b1() + 1 : 0;
                int t0 = ox == 0 ? rm.a0() + 2 : rm.b0() + 2, t1 = ox == 0 ? rm.a1() - 2 : rm.b1() - 2;
                List<Integer> ts = new ArrayList<>();
                for (int t = t0; t <= t1; t++) ts.add(t);
                Collections.shuffle(ts, vr);
                for (int t : ts) {
                    int dx = ox == 0 ? t : wallX, dz = ox == 0 ? wallZ : t, y0 = rm.y0;
                    if (!nookFits(dx, dz, ox, oz, px, pz, y0)) continue;
                    for (int d = 1; d <= 3; d++)
                        for (int s = -1; s <= 1; s++) {
                            int x = dx + ox * d + px * s, z = dz + oz * d + pz * s;
                            for (int y = y0 + 1; y <= y0 + 3; y++) set(x, y, z, null);
                            set(x, y0, z, Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState());
                        }
                    // Trésor : piles d'or de part et d'autre du coffre, lanterne au plafond
                    int cx = dx + ox * 3, cz = dz + oz * 3;
                    set(cx + px, y0 + 1, cz + pz, Blocks.GOLD_BLOCK.defaultBlockState());
                    set(cx - px, y0 + 1, cz - pz, Blocks.GOLD_BLOCK.defaultBlockState());
                    set(dx + ox * 2, y0 + 3, dz + oz * 2, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
                    set(dx, y0 + 1, dz, null);   // la porte de fer est posée en jeu (ConquestVault)
                    set(dx, y0 + 2, dz, null);
                    vault = new int[]{dx, y0 + 1, dz, cx, y0 + 1, cz, rm.k, dx - ox, dz - oz, ox, oz};
                    return;
                }
            }
        }
    }

    /** Case contenant un liquide (lave, eau, bloc noyé). */
    boolean fluid(int x, int y, int z) {
        BlockState s = get(x, y, z);
        return s != null && !s.getFluidState().isEmpty();
    }

    /** Le massif est plein autour (aucune salle, couloir, fenêtre ni façade touchée) et la case devant le mur est libre. */
    private boolean nookFits(int dx, int dz, int ox, int oz, int px, int pz, int y0) {
        for (int d = 0; d <= 6; d++)
            for (int s = -2; s <= 2; s++)
                for (int y = y0; y <= y0 + 4; y++) {
                    int x = dx + ox * d + px * s, z = dz + oz * d + pz * s;
                    if (!in(x, y, z) || empty(x, y, z) || fluid(x, y, z)) return false;
                }
        // Ni lave ni eau autour (niches de lave des salles du Nether, douves…) : ni côté salle devant le mur, ni à une case du massif
        for (int d = -3; d <= 7; d++)
            for (int s = -3; s <= 3; s++)
                for (int y = y0 - 1; y <= y0 + 5; y++)
                    if (fluid(dx + ox * d + px * s, y, dz + oz * d + pz * s)) return false;
        int fx = dx - ox, fz = dz - oz;   // devant le mur, côté salle : sol plein, 2 de haut libres, rien d'accroché
        if (empty(fx, y0, fz) || !empty(fx, y0 + 1, fz) || !empty(fx, y0 + 2, fz)) return false;
        for (Attach a : attach) if (Math.abs(a.x() - dx) + Math.abs(a.z() - dz) <= 1 && a.y() >= y0 + 1 && a.y() <= y0 + 3) return false;
        return true;
    }

    // ─── Plan d'un étage ───

    private Floor planFloor(int k, int[] rect, long entrance, int[] next, Objective objective, boolean top) {
        int ox = rect[0], oz = rect[1], w = rect[2], h = rect[3];
        Floor fl = new Floor(k, rect);
        fl.objective = objective;
        fl.entrance = entrance;
        int target = Math.max(4, (int) Math.round(w * h * (0.72 + rng.nextDouble() * 0.14)));
        target = Math.min(target, w * h);
        List<Long> chosen = new ArrayList<>();
        Set<Long> chosenSet = new HashSet<>();
        chosen.add(entrance);
        chosenSet.add(entrance);
        Set<Long> edges = new HashSet<>();
        int guard = 0;
        while (chosen.size() < target && guard++ < 10000) {
            long c = chosen.get(rng.nextInt(chosen.size()));
            List<Long> free = new ArrayList<>();
            for (long nb : neighbours(c, ox, oz, w, h)) if (!chosenSet.contains(nb)) free.add(nb);
            if (free.isEmpty()) continue;
            long nb = free.get(rng.nextInt(free.size()));
            chosen.add(nb);
            chosenSet.add(nb);
            edges.add(edgeKey(c, nb));
        }
        for (long c : chosen)   // quelques boucles
            for (long nb : neighbours(c, ox, oz, w, h))
                if (chosenSet.contains(nb) && rng.nextDouble() < 0.22) edges.add(edgeKey(c, nb));
        Map<Long, List<Long>> adj = new LinkedHashMap<>();
        for (long c : chosen) adj.put(c, new ArrayList<>());
        for (long e : edges) {
            long a = edgeA(e), b = edgeB(e);
            adj.get(a).add(b);
            adj.get(b).add(a);
            fl.edges.add(new long[]{a, b});
        }
        Map<Long, Integer> dist = new HashMap<>();
        dist.put(entrance, 0);
        List<Long> q = new ArrayList<>();
        q.add(entrance);
        for (int qi = 0; qi < q.size(); qi++) {
            long c = q.get(qi);
            for (long nb : adj.get(c)) if (!dist.containsKey(nb)) { dist.put(nb, dist.get(c) + 1); q.add(nb); }
        }
        // Escalier : le plus loin de l'entrée sous l'étage suivant ; au dernier étage, le plus près du centre (sous le sommet)
        long stairs;
        if (top) {
            double cxm = ox + (w - 1) / 2.0, czm = oz + (h - 1) / 2.0;
            List<Long> cand = new ArrayList<>();
            for (long c : chosen) if (c != entrance) cand.add(c);
            if (cand.isEmpty()) cand.addAll(chosen);
            stairs = cand.get(0);
            double best = Double.MAX_VALUE;
            for (long c : cand) {
                double s = Math.abs(ki(c) - cxm) + Math.abs(kj(c) - czm) - dist.getOrDefault(c, 0) * 1e-3;
                if (s < best) { best = s; stairs = c; }
            }
        } else {
            stairs = -1;
            int best = -1;
            for (long c : chosen) {
                if (c == entrance || ki(c) < next[0] || ki(c) >= next[0] + next[2] || kj(c) < next[1] || kj(c) >= next[1] + next[3]) continue;
                int d = dist.getOrDefault(c, 0);
                if (d > best) { best = d; stairs = c; }
            }
            if (stairs == -1) {   // sécurité : aucune cellule sous l'étage suivant (ne devrait pas arriver)
                for (long c : chosen) if (c != entrance) { stairs = c; break; }
                if (stairs == -1) stairs = entrance;
            }
        }
        fl.stairs = stairs;
        Map<Long, Kind> kinds = new LinkedHashMap<>();
        for (long c : chosen) kinds.put(c, Kind.COMBAT);
        kinds.put(entrance, Kind.ENTRANCE);
        kinds.put(stairs, Kind.STAIRS);
        List<Long> rest = new ArrayList<>();
        for (long c : chosen) if (kinds.get(c) == Kind.COMBAT) rest.add(c);
        rest.sort((a, b) -> Integer.compare(dist.getOrDefault(b, 0), dist.getOrDefault(a, 0)));
        Kind objRoom = objective.room();
        if (objRoom != null && !rest.isEmpty()) kinds.put(rest.remove(0), objRoom);
        List<Long> leaves = new ArrayList<>();
        for (long c : rest) if (adj.get(c).size() == 1) leaves.add(c);
        Layout L = layout;
        if (!rest.isEmpty() && roll(L.treasure())) {
            long chestCell = (leaves.isEmpty() ? rest : leaves).get(0);
            kinds.put(chestCell, Kind.CHEST);
            rest.remove(chestCell);
        }
        // 2.2 — salles utilitaires (une par étage d'origine), à la place de salles de combat ; chaque type une seule fois par forteresse
        //       (une Forge de guerre posée au 1er étage sort du tirage des étages suivants)
        Kind[] uk = {Kind.ENCHANT, Kind.CHAPEL_GRACE, Kind.CHAPEL_TAINT, Kind.WARFORGE};
        for (int u = 0; u < L.utilityCount() && !rest.isEmpty(); u++) {
            int utilTotal = 0;
            for (int i = 0; i < uk.length; i++) if (!usedUtil.contains(uk[i])) utilTotal += Math.max(0, L.utilWeights()[i]);
            if (utilTotal <= 0) break;
            if (!roll(L.utility())) continue;
            long cell = rest.get(rng.nextInt(rest.size()));
            int r = rng.nextInt(utilTotal);
            Kind pick = null;
            for (int i = 0; i < uk.length; i++) {
                if (usedUtil.contains(uk[i])) continue;
                r -= Math.max(0, L.utilWeights()[i]);
                if (r < 0) { pick = uk[i]; break; }
            }
            if (pick == null) break;
            usedUtil.add(pick);
            kinds.put(cell, pick);
            rest.remove(cell);
        }
        // Salle secrète : une cellule libre voisine d'une salle (pas l'entrée)
        List<Long> shuffled = new ArrayList<>(chosen);
        if (roll(L.secret())) Collections.shuffle(shuffled, rng);
        else shuffled.clear();
        for (long c : shuffled) {
            if (kinds.get(c) == Kind.ENTRANCE) continue;
            List<Long> free = new ArrayList<>();
            for (long nb : neighbours(c, ox, oz, w, h)) if (!chosenSet.contains(nb)) free.add(nb);
            if (!free.isEmpty()) { fl.secret = new long[]{c, free.get(rng.nextInt(free.size()))}; break; }
        }
        List<Long> cells = new ArrayList<>(chosen);
        if (fl.secret != null) cells.add(fl.secret[1]);
        for (long c : cells) {
            boolean isSecret = fl.secret != null && c == fl.secret[1];
            Kind kd = isSecret ? Kind.SECRET : kinds.get(c);
            Room rm = new Room(ki(c), kj(c), k, kd);
            switch (kd) {
                case ENTRANCE, STAIRS, CHAPEL_GRACE, CHAPEL_TAINT, ENCHANT, WARFORGE -> rm.sx = rm.sz = 13;
                case ALTAR, PRISONER, ELITE, TRAP -> rm.sx = rm.sz = 17;
                case CHEST, SECRET -> rm.sx = rm.sz = 9;
                default -> {
                    if (rng.nextDouble() < 0.28) {
                        rm.kind = Kind.GALLERY;
                        if (rng.nextBoolean()) { rm.sx = 21; rm.sz = 9; } else { rm.sx = 9; rm.sz = 21; }
                    } else {
                        int[] s = {9, 13, 13, 17, 17};
                        rm.sx = rm.sz = s[rng.nextInt(s.length)];
                    }
                }
            }
            if (isSecret) rm.doors.add(new int[]{ki(fl.secret[0]) - ki(c), kj(fl.secret[0]) - kj(c)});
            else for (long nb : adj.getOrDefault(c, List.of())) rm.doors.add(new int[]{ki(nb) - ki(c), kj(nb) - kj(c)});
            if (fl.secret != null && c == fl.secret[0]) rm.doors.add(new int[]{ki(fl.secret[1]) - ki(c), kj(fl.secret[1]) - kj(c)});
            rm.dist = dist.getOrDefault(c, 99);
            fl.rooms.add(rm);
        }
        return fl;
    }

    private static List<Long> neighbours(long c, int ox, int oz, int w, int h) {
        List<Long> out = new ArrayList<>(4);
        int[][] d = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int[] dd : d) {
            int i = ki(c) + dd[0], j = kj(c) + dd[1];
            if (i >= ox && i < ox + w && j >= oz && j < oz + h) out.add(key(i, j));
        }
        return out;
    }

    // Arête non orientée entre deux cellules (indices de grille < 16 : tient dans un long)
    private static long edgeKey(long a, long b) {
        long pa = (ki(a) << 8) | kj(a), pb = (ki(b) << 8) | kj(b);
        return pa < pb ? (pa << 16) | pb : (pb << 16) | pa;
    }

    private static long edgeA(long e) { long p = (e >> 16) & 0xffff; return key((int) (p >> 8), (int) (p & 0xff)); }

    private static long edgeB(long e) { long p = e & 0xffff; return key((int) (p >> 8), (int) (p & 0xff)); }

    private Room roomAt(Floor fl, long c) {
        for (Room rm : fl.rooms) if (rm.ci == ki(c) && rm.cj == kj(c)) return rm;
        return null;
    }

    // ─── Île ───

    private void island() {
        Floor f0 = floors.get(0);
        // 2.2 : île plus large (13 blocs autour, 15 à l'avant), contour irrégulier, dessous façonné (strates, mousse, stalactites, racines)
        int ax0 = cellX(f0.ox) - 13, ax1 = cellX(f0.ox + f0.w) + 12, az0 = cellZ(f0.oz) - 13, az1 = cellZ(f0.oz + f0.h) + 15;
        double cx = (ax0 + ax1) / 2.0, cz = (az0 + az1) / 2.0, rx = (ax1 - ax0) / 2.0, rz = (az1 - az0) / 2.0;
        // Sol de l'île selon le thème (neige au Givre, nylium et netherrack au Nether, sable au Désert, pierre de l'End à la Faille)
        BlockState[] soil = islandSoil();
        BlockState grass = soil[0], dirt = soil[1], stone = soil[2], deep = soil[3];
        long seed = rng.nextLong();
        IslandShaper.Out out = shaperOut();
        // Marge = débord maximal du contour irrégulier (rim ≤ 1,17) : sans elle, l'île était tranchée net (face verticale)
        int mx = (int) Math.ceil(rx * 0.2) + 3, mz = (int) Math.ceil(rz * 0.2) + 3;
        for (int x = Math.max(0, ax0 - mx); x < Math.min(sizeX, ax1 + mx + 1); x++) {
            for (int z = Math.max(0, az0 - mz); z < Math.min(sizeZ, az1 + mz + 1); z++) {
                double r = IslandShaper.rim(Math.atan2(z - cz, x - cx), seed);
                double ex = Math.max(Math.abs(x - cx) / rx, Math.abs(z - cz) / rz) * 0.6 + Math.hypot((x - cx) / rx, (z - cz) / rz) * 0.4;
                ex /= r;
                // Bord de la grille du générateur : le contour rentre en douceur avant (sinon l'île y était tranchée net)
                int db = Math.min(Math.min(x, z), Math.min(sizeX - 1 - x, sizeZ - 1 - z));
                if (db < 10) ex += (10 - db) / 10.0 * (0.3 + 0.06 * Math.sin(x * 0.41 + z * 0.29));   // sécurité : la grille laisse déjà la place
                if (ex > 1.0) continue;
                // 2.3.1 : le bord descend par petits paliers (pas devant le pont), le sol varie en grandes taches
                double w = IslandShaper.noise(x * 0.09, z * 0.09, seed + 64);
                int dr = z > cellZ(f0.oz + f0.h) && Math.abs(x - f0.room(Kind.ENTRANCE).cx) < 9 || w < 0.35 ? 0 : ex > 0.95 ? 2 : ex > 0.89 ? 1 : 0;
                IslandShaper.column(out, x, z, G - dr, 1 - ex, 26, seed, rng, IslandDecor.soil(theme.id, x, z, seed, grass), dirt, stone, deep);
            }
        }
        islandSeed = seed;
    }

    private long islandSeed;

    /** 2.3.1 — Habillage de l'île classique ou de Boss, une fois tout construit : bosquets, herbes, cascade, îlots (tirage dérivé). */
    private void dressIsland() {
        Floor f0 = floors.get(0);
        int X0 = cellX(f0.ox), XE = cellX(f0.ox + f0.w) - 1, Z0 = cellZ(f0.oz), ZE = cellZ(f0.oz + f0.h) - 1;
        BlockState[] soil = islandSoil();
        // Relief naturel du terrain (tout est construit : ce qui est posé ne bouge pas)
        TerrainPass land = new TerrainPass(this, -6, 0, sizeX + 5, sizeZ - 1, islandSeed, soil,
                (x, z) -> x >= X0 - 5 && x <= XE + 5 && z >= Z0 - 5 && z <= ZE + 5 || z > ZE && Math.abs(x - bridgeX) < 10 || gardenCore(x, z));
        land.run((x, z) -> z > ZE && Math.abs(x - bridgeX) < 10 || gardenCore(x, z), roadBlocks());
        IslandDecor.Ground bare = land::ground;
        java.util.function.BiPredicate<Integer, Integer> kept = (x, z) -> x >= X0 - 6 && x <= XE + 6 && z >= Z0 - 6 && z <= ZE + 6 || z > ZE && Math.abs(x - bridgeX) < 8
                || x > XE - 8 && z > ZE + 2 || x > XE + 5 && x < gardenX && z > gardenZ - 6 ||   // allée du jardin
                Math.abs(x - gardenX) <= 18 && Math.abs(z - gardenZ) <= 22;
        IslandDecor.Ground open = (x, z) -> kept.test(x, z) ? Integer.MIN_VALUE : bare.y(x, z);
        Random r = new Random(facadeSeed ^ 0x15A7DL);
        IslandDecor water = new IslandDecor(this, r, bare, islandSeed);
        water.cascadeIslet(-5, Z0, ZE - 6, -1, soil);
        water.islets(-5, Z0, ZE, -1, 2, soil);
        IslandDecor life = new IslandDecor(this, r, open, islandSeed);
        life.groves(0, 0, sizeX - 1, sizeZ - 1, 12, 12);
        life.meadow(0, 0, sizeX - 1, sizeZ - 1);
        gardenVerge(land, r, islandSeed);
        land.rim(life::rimVine);
    }

    // ─── Jardin annexe (2.2) ───

    /** Largeur ajoutée à l'est de la forteresse pour le jardin. */
    public static final int GARDEN = 40;
    /** 2.2 — Faille : style de façade (« A1 » Ogives élancées, « A2 » Rempart de guerre), null pour les autres thèmes. */
    public final String facadeStyle;
    /** 2.2 — Thème intégré (pierre, nether, givre, désert, ruines) aux façades / tours / porte retravaillées ; null = exterior() d'origine. */
    public final String facadeTheme;
    private final long facadeSeed;
    /** Test (/ws conquest fortress rift A1|A2) : impose le style des forteresses Faille générées ensuite (null = tirage). */
    public static String forceFacade;
    /** Coffres cachés du jardin (butin de salle secrète). */
    public final List<int[]> gardenChests = new ArrayList<>();
    /** Centre du jardin (coordonnées locales, sol à G). */
    public int gardenX, gardenZ;

    /** Blocs du jardin selon le thème : dessus, sous-sol, allée, haie, fleurs, tronc, feuillage, pierre, dalle, poteau, bassin (null = rien). */
    private record GardenPal(BlockState top, BlockState sub, BlockState path, BlockState hedge, BlockState[] flowers, BlockState log,
                             BlockState leaves, BlockState stone, BlockState slab, BlockState post, BlockState pool) {}

    private static BlockState leaf(BlockState s) {
        return s.hasProperty(net.minecraft.world.level.block.LeavesBlock.PERSISTENT) ? s.setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true) : s;
    }

    private GardenPal gardenPal() {
        BlockState water = Blocks.WATER.defaultBlockState();
        return switch (theme.id) {
            case "nether" -> new GardenPal(Blocks.CRIMSON_NYLIUM.defaultBlockState(), Blocks.NETHERRACK.defaultBlockState(), Blocks.BLACKSTONE.defaultBlockState(),
                    Blocks.NETHER_WART_BLOCK.defaultBlockState(), new BlockState[]{Blocks.CRIMSON_ROOTS.defaultBlockState(), Blocks.CRIMSON_FUNGUS.defaultBlockState(),
                    Blocks.WARPED_ROOTS.defaultBlockState(), Blocks.NETHER_SPROUTS.defaultBlockState()}, Blocks.CRIMSON_STEM.defaultBlockState(),
                    Blocks.NETHER_WART_BLOCK.defaultBlockState(), Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState(),
                    Blocks.POLISHED_BLACKSTONE_BRICK_SLAB.defaultBlockState(), Blocks.CRIMSON_FENCE.defaultBlockState(), null);
            case "frost" -> new GardenPal(Blocks.SNOW_BLOCK.defaultBlockState(), Blocks.DIRT.defaultBlockState(), Blocks.PACKED_ICE.defaultBlockState(),
                    leaf(Blocks.SPRUCE_LEAVES.defaultBlockState()), new BlockState[]{Blocks.SNOW.defaultBlockState()}, Blocks.SPRUCE_LOG.defaultBlockState(),
                    leaf(Blocks.SPRUCE_LEAVES.defaultBlockState()), Blocks.PACKED_ICE.defaultBlockState(), Blocks.SPRUCE_SLAB.defaultBlockState(),
                    Blocks.SPRUCE_FENCE.defaultBlockState(), Blocks.ICE.defaultBlockState());
            case "desert" -> new GardenPal(Blocks.SAND.defaultBlockState(), Blocks.SANDSTONE.defaultBlockState(), Blocks.SMOOTH_SANDSTONE.defaultBlockState(),
                    Blocks.SANDSTONE_WALL.defaultBlockState(), new BlockState[]{Blocks.DEAD_BUSH.defaultBlockState()}, Blocks.JUNGLE_LOG.defaultBlockState(),
                    leaf(Blocks.JUNGLE_LEAVES.defaultBlockState()), Blocks.CUT_SANDSTONE.defaultBlockState(), Blocks.SANDSTONE_SLAB.defaultBlockState(),
                    Blocks.BIRCH_FENCE.defaultBlockState(), water);
            case "rift" -> new GardenPal(Blocks.END_STONE.defaultBlockState(), Blocks.END_STONE.defaultBlockState(), Blocks.PURPUR_BLOCK.defaultBlockState(),
                    Blocks.PURPUR_PILLAR.defaultBlockState(), new BlockState[]{Blocks.SMALL_AMETHYST_BUD.defaultBlockState(), Blocks.AMETHYST_CLUSTER.defaultBlockState()},
                    Blocks.CRYING_OBSIDIAN.defaultBlockState(), Blocks.AMETHYST_BLOCK.defaultBlockState(), Blocks.END_STONE_BRICKS.defaultBlockState(),
                    Blocks.PURPUR_SLAB.defaultBlockState(), Blocks.END_ROD.defaultBlockState(), water);
            case "ruins" -> new GardenPal(Blocks.GRASS_BLOCK.defaultBlockState(), Blocks.DIRT.defaultBlockState(), Blocks.MOSSY_COBBLESTONE.defaultBlockState(),
                    leaf(Blocks.FLOWERING_AZALEA_LEAVES.defaultBlockState()), new BlockState[]{Blocks.FERN.defaultBlockState(), Blocks.MOSS_CARPET.defaultBlockState(),
                    Blocks.LILY_OF_THE_VALLEY.defaultBlockState(), Blocks.ALLIUM.defaultBlockState()}, Blocks.OAK_LOG.defaultBlockState(),
                    leaf(Blocks.AZALEA_LEAVES.defaultBlockState()), Blocks.MOSSY_STONE_BRICKS.defaultBlockState(), Blocks.MOSSY_STONE_BRICK_SLAB.defaultBlockState(),
                    Blocks.SPRUCE_FENCE.defaultBlockState(), water);
            default -> new GardenPal(Blocks.GRASS_BLOCK.defaultBlockState(), Blocks.DIRT.defaultBlockState(), Blocks.DIRT_PATH.defaultBlockState(),
                    leaf(Blocks.OAK_LEAVES.defaultBlockState()), new BlockState[]{Blocks.POPPY.defaultBlockState(), Blocks.DANDELION.defaultBlockState(),
                    Blocks.OXEYE_DAISY.defaultBlockState(), Blocks.CORNFLOWER.defaultBlockState(), Blocks.AZURE_BLUET.defaultBlockState()},
                    Blocks.OAK_LOG.defaultBlockState(), leaf(Blocks.OAK_LEAVES.defaultBlockState()), Blocks.STONE_BRICKS.defaultBlockState(),
                    Blocks.STONE_BRICK_SLAB.defaultBlockState(), Blocks.OAK_FENCE.defaultBlockState(), water);
        };
    }

    /**
     * Jardin « à la française » à l'est de l'île (facultatif pour le joueur) : enclos rectangulaire (mur de haie rythmé de piliers à
     * lanterne, portail face à la forteresse), allée de ceinture, allées en croix, place centrale avec fontaine (champignon géant au
     * Nether), quatre parterres bordés aux fleurs en rangs avec un buis taillé, un kiosque dans l'un d'eux, obélisque au fond, bosquets
     * autour de l'enclos ; 3 fois sur 4 un coffre caché (sous un parterre, sous l'estrade de l'obélisque ou sous le tapis du kiosque).
     */
    private void garden() {
        Floor f0 = floors.get(0);
        int ix1 = cellX(f0.ox + f0.w) + 9, iz0 = cellZ(f0.oz) - 10, iz1 = cellZ(f0.oz + f0.h) + 11;
        int cx = ix1 + 17, cz = (iz0 + iz1) / 2;
        double rx = 20, rz = Math.min(28, (iz1 - iz0) / 2.0 - 1);
        if (gardenAt != null) {   // 2.3 : en montagne, dans la clairière annexe de l'avant-est
            cx = gardenAt[0];
            cz = gardenAt[1];
            rz = gardenAt[2];
            iz0 = (int) (cz - rz) - 1;
            iz1 = (int) (cz + rz) + 1;
        }
        gardenX = cx;
        gardenZ = cz;
        GardenPal P = gardenPal();
        BlockState[] soil = islandSoil();   // dessous du jardin : les mêmes roches que l'île (plus de pierre grise sous une île de l'End)
        BlockState stone = soil[2], deep = soil[3];
        long gSeed = rng.nextLong();
        IslandShaper.Out gOut = shaperOut();
        // Jonction organique entre l'île et le jardin : sa largeur passe en douceur de celle de l'île à celle du jardin, avec un bord
        // qui ondule ; le dessous s'amincit vers les bords (pente comme sous les îles) au lieu d'une falaise droite
        // Jonction = « pont de terre » entre le bord de l'île et le jardin : elle reste DANS l'enveloppe des deux formes (jamais de
        // lobe qui dépasse), se resserre un peu au milieu, et son épaisseur tombe à zéro sur les bords (pente douce, pas de falaise)
        int jx0 = ix1 - 12;
        int za0 = Integer.MAX_VALUE, za1 = Integer.MIN_VALUE;
        for (int tries = 0; tries < 12 && za0 > za1; tries++, jx0--)   // bord de l'île à cette abscisse (mesuré sur la grille)
            for (int z = 0; z < sizeZ; z++) if (in(jx0, G - 1, z) && get(jx0, G - 1, z) != null) { za0 = Math.min(za0, z); za1 = Math.max(za1, z); }
        int xb = cx - (int) Math.round(rx * 0.55);
        double hb = rz * Math.sqrt(1 - 0.55 * 0.55) * 0.95;   // demi-largeur du jardin à cette abscisse
        double ph1 = rng.nextDouble() * 6.28;
        for (int x = jx0; x <= cx + (int) rx + 2; x++)
            for (int z = iz0 - 6; z <= iz1 + 6; z++) {
                if (!in(x, G - 1, z)) continue;
                double e = gE(x, z, cx, cz, rx, rz);
                double jt = 0;
                if (za0 <= za1 && x <= xb) {
                    double f = (x - jx0) / (double) Math.max(1, xb - jx0);
                    double lo = za0 + (cz - hb - za0) * f, hi = za1 + (cz + hb - za1) * f;
                    double mid = (lo + hi) / 2, half = (hi - lo) / 2 * (1 - 0.18 * Math.sin(Math.PI * f)) + 0.8 * Math.sin(x * 0.37 + ph1);
                    double dz = Math.abs(z - mid) / Math.max(1, half);
                    if (dz <= 1) jt = 0.55 * (1 - Math.pow(dz, 1.5));
                }
                if (e > 1.0 && jt <= 0) continue;
                double t = Math.max(e > 1.0 ? 0 : 1 - e, jt);
                IslandShaper.column(gOut, x, z, G, t, 18, gSeed, rng, P.top(), P.sub(), stone, deep);
            }
        int hx = 14, hz = (int) Math.min(18, rz - 4);
        int x0 = cx - hx, x1 = cx + hx, z0 = cz - hz, z1 = cz + hz;
        // Bosquets autour de l'enclos
        for (int t = 0, tries = 0; t < 10 && tries < 400; tries++) {
            int x = cx - (int) rx + rng.nextInt((int) (2 * rx) + 1), z = cz - (int) rz + rng.nextInt((int) (2 * rz) + 1);
            if (gE(x, z, cx, cz, rx, rz) > 0.92 || (x >= x0 - 2 && x <= x1 + 2 && z >= z0 - 2 && z <= z1 + 2) || x < ix1 + 1) continue;
            if (!empty(x, G, z) || !empty(x + 1, G, z) || !empty(x - 1, G, z) || !empty(x, G, z + 1) || !empty(x, G, z - 1)) continue;
            gardenTree(P, x, z);
            t++;
        }
        // Enclos : haie basse entre des piliers à lanterne, portail à l'ouest
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++) {
                boolean edgeX = x == x0 || x == x1, edgeZ = z == z0 || z == z1;
                if (!edgeX && !edgeZ) continue;
                if (x == x0 && Math.abs(z - cz) <= 2) continue;   // portail
                boolean pillar = (edgeX && edgeZ) || (edgeZ && (x - x0) % 4 == 0) || (edgeX && (z - z0) % 4 == 0);
                if (pillar) {
                    box(x, G, z, x, G + 1, z, P.stone());
                    set(x, G + 2, z, Blocks.LANTERN.defaultBlockState());
                } else {
                    set(x, G, z, P.hedge());
                    if (P.hedge().is(Blocks.SANDSTONE_WALL)) connectables.add(new int[]{x, G, z});
                }
            }
        for (int dz : new int[]{-3, 3}) box(x0, G, cz + dz, x0, G + 3, cz + dz, P.stone());   // piliers du portail
        box(x0, G + 4, cz - 3, x0, G + 4, cz + 3, P.slab());
        set(x0, G + 3, cz, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        for (int z = cz - 2; z <= cz + 2; z++) box(x0, G, z, x0, G + 3, z, null);
        // Allées : ceinture, axe ouest-est (jusqu'au portail et au-delà vers l'île), axe nord-sud
        for (int x = x0 + 1; x <= x1 - 1; x++) { set(x, G - 1, z0 + 1, P.path()); set(x, G - 1, z1 - 1, P.path()); }
        for (int z = z0 + 1; z <= z1 - 1; z++) { set(x0 + 1, G - 1, z, P.path()); set(x1 - 1, G - 1, z, P.path()); }
        for (int x = x0 - 6; x <= x1 - 1; x++) for (int dz = -1; dz <= 1; dz++) if (get(x, G - 1, cz + dz) != null) set(x, G - 1, cz + dz, P.path());
        // 2.2 — Allée d'accès qui contourne la tour d'angle sud-est (rayon 4,6) : devant le mur, puis le long du flanc est, jusqu'au portail.
        // Terrain garanti dessous (et 2 blocs de chaque côté), décor dégagé au-dessus : la tour ne bloque plus le passage.
        int[] fpG = footprint(f0);
        int wx = fpG[1] + 9, wz = fpG[3] + 8;
        java.util.List<int[]> walk = new java.util.ArrayList<>();
        for (int x = f0.room(Kind.ENTRANCE).cx; x <= wx; x++) walk.add(new int[]{x, wz});   // 2.3.1 : depuis la porte (le bord de l'île pouvait rentrer devant la tour et couper l'accès)
        for (int z = Math.min(cz, wz); z <= Math.max(cz, wz); z++) walk.add(new int[]{wx, z});
        for (int x = wx; x <= x0; x++) walk.add(new int[]{x, cz});
        for (int[] w : walk)
            for (int dx = -5; dx <= 5; dx++)
                for (int dz = -5; dz <= 5; dz++) {
                    int x = w[0] + dx, z = w[1] + dz;
                    if (!in(x, G - 1, z)) continue;
                    double dd = Math.hypot(dx, dz);
                    if (dd > 5.2) continue;
                    // remblai en pente douce : épais sous l'allée, nul au bord (comme le bord d'une île)
                    if (get(x, G - 1, z) == null) IslandShaper.column(gOut, x, z, G, Math.max(0, 0.38 * (1 - dd / 5.2)), 18, gSeed, rng, P.top(), P.sub(), stone, deep);
                    if (Math.abs(dx) > 1 || Math.abs(dz) > 1) continue;
                    boolean nearBuilding = x <= fpG[1] + 5 && z <= fpG[3] + 5;
                    if (!nearBuilding) for (int y = G; y <= G + 7; y++) if (get(x, y, z) != null && !(x >= x0 && x <= x1 && z >= z0 && z <= z1)) set(x, y, z, null);
                    if (get(x, G - 1, z) != null) set(x, G - 1, z, P.path());
                }
        for (int z = z0 + 1; z <= z1 - 1; z++) for (int dx = -1; dx <= 1; dx++) set(cx + dx, G - 1, z, P.path());
        // Place centrale
        for (int dx = -6; dx <= 6; dx++) for (int dz = -6; dz <= 6; dz++) if (Math.hypot(dx, dz) <= 5.5) set(cx + dx, G - 1, cz + dz, P.stone());
        if (P.pool() != null) {   // fontaine : bassin, margelle en dalles, colonne et lanterne
            for (int dx = -4; dx <= 4; dx++)
                for (int dz = -4; dz <= 4; dz++) {
                    double d = Math.hypot(dx, dz);
                    if (d <= 2.6) {
                        set(cx + dx, G - 1, cz + dz, P.pool());
                        set(cx + dx, G - 2, cz + dz, P.sub());
                    } else if (d <= 3.6) set(cx + dx, G, cz + dz, P.slab());
                }
            box(cx, G - 1, cz, cx, G + 1, cz, P.stone());
            set(cx, G + 2, cz, Blocks.LANTERN.defaultBlockState());
        } else {   // Nether : champignon géant
            box(cx, G, cz, cx, G + 4, cz, P.log());
            for (int dx = -2; dx <= 2; dx++)
                for (int dz = -2; dz <= 2; dz++)
                    if (Math.abs(dx) + Math.abs(dz) <= 3) set(cx + dx, G + 5, cz + dz, P.leaves());
            set(cx, G + 4, cz, Blocks.SHROOMLIGHT.defaultBlockState());
        }
        for (int[] d : new int[][]{{-4, -4}, {4, -4}, {-4, 4}, {4, 4}}) {   // réverbères aux coins de la place
            box(cx + d[0], G, cz + d[1], cx + d[0], G + 1, cz + d[1], P.post());
            for (int y = G; y <= G + 1; y++) connectables.add(new int[]{cx + d[0], y, cz + d[1]});
            if (!P.post().is(Blocks.END_ROD)) set(cx + d[0], G + 2, cz + d[1], Blocks.LANTERN.defaultBlockState());
        }
        // Parterres : bordure en dalles, fleurs en rangs, buis taillé au centre ; un des quatre porte le kiosque
        int kq = rng.nextInt(4);
        int[][] quads = {{-1, -1}, {1, -1}, {-1, 1}, {1, 1}};
        int[][] centers = new int[4][];
        BlockState fA = P.flowers()[rng.nextInt(P.flowers().length)], fB = P.flowers()[rng.nextInt(P.flowers().length)];
        for (int q = 0; q < 4; q++) {
            int qa0 = quads[q][0] < 0 ? x0 + 3 : cx + 3, qa1 = quads[q][0] < 0 ? cx - 3 : x1 - 3;
            int qb0 = quads[q][1] < 0 ? z0 + 3 : cz + 3, qb1 = quads[q][1] < 0 ? cz - 3 : z1 - 3;
            int qcx = (qa0 + qa1) / 2, qcz = (qb0 + qb1) / 2;
            centers[q] = new int[]{qcx, qcz};
            if (q == kq) { kiosk(P, qcx, qcz); continue; }
            for (int x = qa0; x <= qa1; x++)
                for (int z = qb0; z <= qb1; z++) {
                    if (Math.hypot(x - cx, z - cz) <= 6.5) continue;
                    boolean border = x == qa0 || x == qa1 || z == qb0 || z == qb1;
                    if (border) set(x, G, z, P.slab());
                    else if (empty(x, G, z) && get(x, G - 1, z) == P.top()) set(x, G, z, (x - qa0) % 2 == 0 ? fA : fB);
                }
            set(qcx, G, qcz, P.log());   // buis taillé
            set(qcx, G + 1, qcz, P.leaves());
            set(qcx, G + 2, qcz, P.leaves());
        }
        // Obélisque au fond, face au portail, et deux bancs
        int ox = x1 - 4;
        box(ox - 1, G, cz - 1, ox + 1, G, cz + 1, P.stone());
        box(ox, G + 1, cz, ox, G + 3, cz, P.stone());
        set(ox, G + 4, cz, P.post().is(Blocks.END_ROD) ? Blocks.END_ROD.defaultBlockState() : Blocks.LANTERN.defaultBlockState());
        set(ox - 3, G, cz - 3, P.slab());
        set(ox - 3, G, cz + 3, P.slab());
        // Coffre caché : toujours (2.3 ; le tirage reste consommé pour garder le même plan)
        if (rng.nextDouble() < 2) {
            int kind = rng.nextInt(3);
            if (kind == 0) {   // sous un parterre, à côté du buis (terre grossière, fleurs autour)
                int q = (kq + 1 + rng.nextInt(3)) % 4;
                int x = centers[q][0] + 2, z = centers[q][1];
                set(x, G, z, null);
                set(x, G - 1, z, P.sub().is(Blocks.DIRT) ? Blocks.COARSE_DIRT.defaultBlockState() : P.sub());
                hiddenChest(x, G - 2, z);
            } else if (kind == 1) {   // sous l'estrade de l'obélisque
                hiddenChest(ox + 1, G - 1, cz + 1);
            } else {   // sous le tapis du kiosque
                hiddenChest(centers[kq][0], G - 1, centers[kq][1]);
                set(centers[kq][0], G, centers[kq][1], Blocks.RED_CARPET.defaultBlockState());
            }
        }
    }

    // ─── 2.3 — Jardin par thème (fiche §11) : gabarit commun, palette et éléments propres au thème ───

    /** Emprise de l'enclos du jardin {x0, z0, x1, z1} (null = jardin classique). */
    public int[] gardenBox;

    /** Palette du jardin : sol, terre des parterres, allée, bordure, haie, buisson, fleurs A et B, eau, anneau intérieur du bassin,
     *  margelle, colonne, arbre, poteaux, planches, toit, mur d'enceinte, pendants de la tonnelle, lumière, ruiné. */
    record GP(BlockState ground, BlockState soil, BlockState path, BlockState edge, BlockState hedge, BlockState bush, BlockState f1, BlockState f2,
              BlockState water, BlockState ring, BlockState rim, BlockState col, String tree, BlockState wood, BlockState plank, BlockState roof,
              BlockState wall, BlockState drape, BlockState light, boolean broken) {}

    private static BlockState bs(net.minecraft.world.level.block.Block b) { return b.defaultBlockState(); }

    /** Palette du thème (null : thème sans jardin dédié, jardin classique). */
    GP gp() {
        return switch (theme.id) {
            case "frost" -> new GP(bs(Blocks.SNOW_BLOCK), bs(Blocks.PODZOL), bs(Blocks.GRAVEL), bs(Blocks.POLISHED_DEEPSLATE), leaf(bs(Blocks.SPRUCE_LEAVES)),
                    bs(Blocks.SWEET_BERRY_BUSH).setValue(net.minecraft.world.level.block.SweetBerryBushBlock.AGE, 3), bs(Blocks.LILY_OF_THE_VALLEY), bs(Blocks.CORNFLOWER),
                    bs(Blocks.WATER), bs(Blocks.PACKED_ICE), bs(Blocks.STONE_BRICKS), bs(Blocks.CALCITE), "spruce", bs(Blocks.SPRUCE_LOG), bs(Blocks.SPRUCE_PLANKS),
                    bs(Blocks.DEEPSLATE_TILES), bs(Blocks.COBBLED_DEEPSLATE), bs(Blocks.VINE).setValue(net.minecraft.world.level.block.VineBlock.UP, true),
                    bs(Blocks.LANTERN), false);
            case "stone" -> new GP(bs(Blocks.GRASS_BLOCK), bs(Blocks.GRASS_BLOCK), bs(Blocks.GRAVEL), bs(Blocks.COBBLESTONE), leaf(bs(Blocks.OAK_LEAVES)),
                    bs(Blocks.AZALEA), bs(Blocks.POPPY), bs(Blocks.DANDELION), bs(Blocks.WATER), bs(Blocks.WATER), bs(Blocks.STONE_BRICKS), bs(Blocks.CALCITE),
                    "oak", bs(Blocks.OAK_LOG), bs(Blocks.SPRUCE_PLANKS), bs(Blocks.RED_TERRACOTTA), bs(Blocks.COBBLESTONE),
                    bs(Blocks.VINE).setValue(net.minecraft.world.level.block.VineBlock.UP, true), bs(Blocks.LANTERN), false);
            case "nether" -> new GP(bs(Blocks.CRIMSON_NYLIUM), bs(Blocks.CRIMSON_NYLIUM), bs(Blocks.BLACKSTONE), bs(Blocks.POLISHED_BLACKSTONE_BRICKS),
                    bs(Blocks.NETHER_WART_BLOCK), bs(Blocks.CRIMSON_ROOTS), bs(Blocks.CRIMSON_FUNGUS), bs(Blocks.WARPED_FUNGUS), bs(Blocks.LAVA), bs(Blocks.MAGMA_BLOCK),
                    bs(Blocks.NETHER_BRICKS), bs(Blocks.POLISHED_BLACKSTONE_BRICKS), "fungus", bs(Blocks.CRIMSON_STEM), bs(Blocks.CRIMSON_PLANKS),
                    bs(Blocks.NETHER_WART_BLOCK), bs(Blocks.POLISHED_BLACKSTONE_BRICKS), bs(Blocks.CHAIN), bs(Blocks.SOUL_LANTERN), false);
            case "desert" -> new GP(bs(Blocks.SAND), bs(Blocks.COARSE_DIRT), bs(Blocks.CUT_SANDSTONE), bs(Blocks.SMOOTH_SANDSTONE), leaf(bs(Blocks.ACACIA_LEAVES)),
                    bs(Blocks.DEAD_BUSH), bs(Blocks.ORANGE_TULIP), bs(Blocks.RED_TULIP), bs(Blocks.WATER), bs(Blocks.WATER), bs(Blocks.CUT_SANDSTONE),
                    bs(Blocks.SMOOTH_SANDSTONE), "palm", bs(Blocks.ACACIA_LOG), bs(Blocks.ACACIA_PLANKS), bs(Blocks.TERRACOTTA), bs(Blocks.SANDSTONE), null,
                    bs(Blocks.LANTERN), false);
            case "ruins" -> new GP(bs(Blocks.GRASS_BLOCK), bs(Blocks.PODZOL), bs(Blocks.MOSSY_COBBLESTONE), bs(Blocks.MOSSY_STONE_BRICKS), leaf(bs(Blocks.OAK_LEAVES)),
                    bs(Blocks.BROWN_MUSHROOM), bs(Blocks.RED_MUSHROOM), bs(Blocks.GLOW_LICHEN).setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.DOWN, true),
                    bs(Blocks.WATER), bs(Blocks.WATER), bs(Blocks.MOSSY_STONE_BRICKS), bs(Blocks.MOSSY_STONE_BRICKS), "oakv", bs(Blocks.OAK_LOG),
                    bs(Blocks.SPRUCE_PLANKS), bs(Blocks.DEEPSLATE_TILES), bs(Blocks.MOSSY_STONE_BRICKS),
                    bs(Blocks.VINE).setValue(net.minecraft.world.level.block.VineBlock.UP, true), bs(Blocks.LANTERN), true);
            case "rift" -> new GP(bs(Blocks.END_STONE), bs(Blocks.END_STONE), bs(Blocks.PURPUR_BLOCK), bs(Blocks.OBSIDIAN), bs(Blocks.CHORUS_PLANT),
                    bs(Blocks.CHORUS_FLOWER), bs(Blocks.END_ROD), bs(Blocks.CHORUS_FLOWER), bs(Blocks.PEARLESCENT_FROGLIGHT), bs(Blocks.CRYING_OBSIDIAN),
                    bs(Blocks.POLISHED_BLACKSTONE_BRICKS), bs(Blocks.PURPUR_PILLAR), "chorus", bs(Blocks.OBSIDIAN), bs(Blocks.PURPUR_BLOCK),
                    bs(Blocks.PURPLE_TERRACOTTA), bs(Blocks.POLISHED_BLACKSTONE_BRICKS), bs(Blocks.CHAIN), bs(Blocks.SOUL_LANTERN), false);
            default -> null;
        };
    }

    /** 2.3.1 — Style du jardin (voir {@link GardenStyles#ALL}), jamais celui de la forteresse d'avant. */
    public String gardenStyle = "formal";
    /** Style à éviter (celui de la forteresse précédente), et style imposé (reprise d'une partie, test) ; posés juste avant la construction. */
    public static String avoidGarden, forceGarden;

    private void pickGarden() {
        if (gp() == null) return;
        java.util.List<String> l = new ArrayList<>(java.util.List.of(GardenStyles.ALL));
        if (forceGarden != null && l.contains(forceGarden)) { gardenStyle = forceGarden; return; }
        l.remove(avoidGarden);
        gardenStyle = l.get(new Random(facadeSeed ^ 0x6A2D57L).nextInt(l.size()));
    }

    /** Annexe « jardin » : jardin du thème en montagne (quatre styles), sinon le jardin classique. */
    void gardenAnnex(int cx, int cz) {
        if (model == null || gp() == null) garden();
        else if ("formal".equals(gardenStyle)) gardenM(cx, cz);
        else gardenStyled(cx, cz);
    }

    /** 2.3.1 — Terrain, accès et arbres du pourtour d'un jardin de {@link GardenStyles}, puis le jardin lui-même. */
    private void gardenStyled(int cx, int cz) {
        GP P = gp();
        Random r = rng;
        BlockState[] soil = islandSoil();
        long gSeed = r.nextLong();
        IslandShaper.Out out = new IslandShaper.Out() {
            public void set(int x, int y, int z, BlockState st) { put(x, y, z, st); }

            public boolean empty(int x, int y, int z) { return emptyAny(x, y, z); }
        };
        for (int x = cx - 27; x <= cx + 27; x++)
            for (int z = cz - 23; z <= cz + 23; z++) {
                double e = gE(x, z, cx, cz, 26, 21.5);
                if (e <= 1) IslandShaper.column(out, x, z, G, 1 - e, 18, gSeed, r, IslandDecor.soil(theme.id, x, z, gSeed, soil[0]), soil[1], soil[2], soil[3]);
            }
        clearGarden(cx, cz, P, soil[1]);
        int X0 = cx - GardenStyles.HX;
        java.util.Set<Long> nearWalk = gardenWalk(X0, cz, P, soil, out, gSeed, r);
        GardenStyles.build(this, gardenStyle, cx, cz, new Random(gSeed ^ 0x57A1L));
        for (int k = 0, tries = 0; k < 6 && tries < 300; tries++) {   // bosquets autour (jamais sur l'allée ni contre elle)
            int x = cx - 26 + r.nextInt(53), z = cz - 21 + r.nextInt(43);
            if (gE(x, z, cx, cz, 26, 21.5) > 0.9 || (Math.abs(x - cx) <= GardenStyles.HX + 2 && Math.abs(z - cz) <= GardenStyles.HZ + 2) || nearWalk.contains(xz(x, z))) continue;
            if (emptyAny(x, G - 1, z) || !emptyAny(x, G, z)) continue;
            treeM(x, G, z, P, r);
            k++;
        }
    }

    private void clearGarden(int cx, int cz, GP P, BlockState sub) {
        for (int x = cx - GardenStyles.HX - 1; x <= cx + GardenStyles.HX + 1; x++)
            for (int z = cz - GardenStyles.HZ - 1; z <= cz + GardenStyles.HZ + 1; z++) {
                for (int y = G; y <= G + 24; y++) if (!emptyAny(x, y, z)) put(x, y, z, null);
                put(x, G - 1, z, P.ground());
                put(x, G - 2, z, sub);
            }
    }

    /** 2.3.1 — Forteresse classique ou de Boss : le style tiré remplace l'aménagement du jardin classique (son terrain reste). */
    private void restyleClassicGarden() {
        if ("formal".equals(gardenStyle) || gp() == null) return;
        int cx = gardenX, cz = gardenZ, x0 = cx - 21, x1 = cx + 23, z0 = cz - 30, z1 = cz + 30;
        int west = cellX(floors.get(0).ox + floors.get(0).w) + 7;   // jamais la tour d'angle
        for (int x = Math.max(x0, west); x <= x1; x++) for (int z = z0; z <= z1; z++) for (int y = G; y <= G + 14; y++) if (!emptyAny(x, y, z)) put(x, y, z, null);
        attach.removeIf(a -> a.x() >= x0 && a.x() <= x1 && a.z() >= z0 && a.z() <= z1 && a.y() < G + 14 && a.y() > G - 6);
        connectables.removeIf(c -> c[0] >= x0 && c[0] <= x1 && c[2] >= z0 && c[2] <= z1);
        gardenChests.clear();
        clearGarden(cx, cz, gp(), islandSoil()[1]);
        // Allées de l'ancien enclos restées de part et d'autre du nouveau : elles ne menaient nulle part
        for (int x = cx - 17; x <= cx + 17; x++) for (int z = cz - 20; z <= cz + 20; z++) {
            BlockState s = getAny(x, G - 1, z);
            if (s == gardenPal().path() || s == gardenPal().stone()) put(x, G - 1, z, gp().ground());
        }
        Random r = new Random(facadeSeed ^ 0x6A2DE13L);
        GardenStyles.build(this, gardenStyle, cx, cz, r);
        for (int k = 0, tries = 0; k < 6 && tries < 300; tries++) {
            int x = cx - 19 + r.nextInt(39), z = cz - 27 + r.nextInt(55);
            if (Math.abs(z - cz) <= GardenStyles.HZ + 2 || x < west || emptyAny(x, G - 1, z) || !emptyAny(x, G, z) || emptyAny(x + 2, G - 1, z) || emptyAny(x - 2, G - 1, z)) continue;
            BlockState u = getAny(x, G - 1, z);
            if (u == gardenPal().path()) continue;
            treeM(x, G, z, gp(), r);
            k++;
        }
    }

    /** Variante d'un bloc (« _wall », « _slab »…) ; null s'il n'en existe pas. */
    BlockState variantOf(BlockState full, String suffix) {
        var id = net.minecraftforge.registries.ForgeRegistries.BLOCKS.getKey(full.getBlock());
        if (id == null) return null;
        String p = id.getPath();
        for (String c : new String[]{p.replaceAll("_bricks$", "_brick").replaceAll("_tiles$", "_tile").replaceAll("_planks$", "").replaceAll("_block$", "") + suffix, p + suffix}) {
            var b = net.minecraftforge.registries.ForgeRegistries.BLOCKS.getValue(new net.minecraft.resources.ResourceLocation(id.getNamespace(), c));
            if (b != null && b != Blocks.AIR) return b.defaultBlockState();
        }
        return null;
    }

    static double gh(int x, int z, int s) {
        long h = x * 73856093L ^ z * 19349663L ^ s * 83492791L;
        h ^= h >>> 13;
        h *= 0x5bd1e995L;
        h ^= h >>> 15;
        return (h & 0xffff) / 65536.0;
    }

    /**
     * Jardin du thème (43 × 31, posé dans la longueur, entrée à l'ouest côté allée) : 2 terrasses (la haute à +2 à l'est, mur de
     * soutènement et escalier central de 5), enceinte basse à piliers et lanternes, allées de 3 en croix bordées, 8 parterres à haies
     * taillées (plus hautes aux coins), fontaine octogonale à 2 vasques au croisement bas, tonnelle de 28 sur la terrasse haute,
     * gloriette octogonale à toit conique, petit bassin, statue au bout de l'allée, arbres du thème aux coins. Coffre caché 3 fois sur 4.
     */
    private void gardenM(int gcx, int gcz) {
        GP P = gp();
        int X0 = gcx - 21, X1 = gcx + 21, Z0 = gcz - 15, Z1 = gcz + 15, US = X0 + 20, fx = X0 + 10, fz = gcz;
        gardenX = fx;
        gardenZ = fz;
        gardenBox = new int[]{X0, Z0, X1, Z1};
        Random r = rng;
        BlockState[] soil = islandSoil();
        long gSeed = r.nextLong();
        IslandShaper.Out out = new IslandShaper.Out() {
            public void set(int x, int y, int z, BlockState st) { put(x, y, z, st); }

            public boolean empty(int x, int y, int z) { return emptyAny(x, y, z); }
        };
        // 1. Sol : l'île continue sous l'enclos (ellipse, bord qui s'amincit comme sous les îles)
        for (int x = gcx - 31; x <= gcx + 31; x++)
            for (int z = gcz - 23; z <= gcz + 23; z++) {
                double e = gE(x, z, gcx, gcz, 30, 21.5);
                if (e <= 1) IslandShaper.column(out, x, z, G, 1 - e, 18, gSeed, r, P.ground(), soil[1], soil[2], soil[3]);
            }
        // 2. Enclos dégagé, sol du jardin
        for (int x = X0 - 1; x <= X1 + 1; x++)
            for (int z = Z0 - 1; z <= Z1 + 1; z++) {
                for (int y = G; y <= G + 24; y++) if (!emptyAny(x, y, z)) put(x, y, z, null);
                put(x, G - 1, z, P.ground());
                if (emptyAny(x, G - 2, z)) put(x, G - 2, z, soil[1]);
            }
        // 3. Terrasse haute (+2) et mur de soutènement, escalier central de 5
        for (int x = US + 1; x <= X1; x++)
            for (int z = Z0; z <= Z1; z++) { put(x, G - 1, z, soil[1]); put(x, G, z, soil[2]); put(x, G + 1, z, P.ground()); }
        BlockState wallSlab = slab(P.wall(), false), post = variantOf(P.wall(), "_wall");
        if (post == null) post = P.wall();
        for (int z = Z0; z <= Z1; z++) {
            if (Math.abs(z - fz) <= 2) {
                put(US, G, z, P.edge());
                put(US - 1, G, z, slab(P.edge(), false));
                put(US + 1, G + 1, z, P.path());
                continue;
            }
            put(US, G, z, wallMat(US, G, z));
            put(US, G + 1, z, wallMat(US, G + 1, z));
            put(US, G + 2, z, wallSlab);
        }
        // 4. Enceinte basse : mur, piliers à lanterne tous les 4, entrée à l'ouest
        for (int x = X0; x <= X1; x++)
            for (int z = Z0; z <= Z1; z++) {
                if (x != X0 && x != X1 && z != Z0 && z != Z1) continue;
                if (x == X0 && Math.abs(z - fz) <= 2) continue;
                if (P.broken() && gh(x, z, 3) < 0.22) continue;
                int b = x > US ? G + 2 : G;
                put(x, b, z, P.wall());
                if (Math.floorMod(x + z, 4) == 0) {
                    put(x, b + 1, z, post);
                    connectables.add(new int[]{x, b + 1, z});
                    put(x, b + 2, z, P.light());
                } else put(x, b + 1, z, wallSlab);
            }
        for (int s : new int[]{-3, 3}) for (int y = G; y <= G + 3; y++) put(X0, y, fz + s, P.wall());   // piliers de l'entrée
        for (int z = fz - 3; z <= fz + 3; z++) put(X0, G + 4, z, wallSlab);
        put(X0, G + 3, fz, P.light().setValue(LanternBlock.HANGING, true));
        // 5. Allées de 3 en croix, bordées
        java.util.function.IntUnaryOperator top = x -> x > US ? G + 1 : G - 1;
        for (int x = X0 + 1; x <= X1 - 1; x++) {
            if (x == US || x == US - 1) continue;   // escalier
            for (int z = fz - 1; z <= fz + 1; z++) put(x, top.applyAsInt(x), z, P.path());
            for (int z : new int[]{fz - 2, fz + 2}) put(x, top.applyAsInt(x), z, P.edge());
        }
        for (int[] cr : new int[][]{{fx, 1}, {X0 + 31, 0}})   // allées transversales (basse : 3 de large ; haute : 2 de large)
            for (int z = Z0 + 1; z <= Z1 - 1; z++) {
                int a = cr[0] - 1, b = cr[0] + cr[1];
                for (int x = a; x <= b; x++) put(x, top.applyAsInt(x), z, P.path());
                if (Math.abs(z - fz) > 2) for (int x : new int[]{a - 1, b + 1}) put(x, top.applyAsInt(x), z, P.edge());
            }
        // 6. Fontaine octogonale à 2 vasques au croisement bas
        for (int dx = -6; dx <= 6; dx++)
            for (int dz = -6; dz <= 6; dz++) {
                double d = Math.max(Math.abs(dx), Math.abs(dz)) + Math.min(Math.abs(dx), Math.abs(dz)) * 0.42;
                int x = fx + dx, z = fz + dz;
                if (d <= 6.2 && d > 5.2) put(x, G - 1, z, P.edge());
                else if (d <= 5.2 && d > 4.2) {   // margelle basse : on ressort du bassin d'un saut (dalle une case sur deux)
                    put(x, G - 1, z, P.rim());
                    if (Math.floorMod(x + z, 2) == 0) put(x, G, z, slab(P.rim(), false));
                }
                else if (d <= 4.2) { put(x, G - 2, z, soil[2]); put(x, G - 1, z, d > 3.2 ? P.ring() : P.water()); put(x, G, z, null); }
            }
        for (int y = G - 1; y <= G + (P.broken() ? 1 : 3); y++) put(fx, y, fz, P.col());
        if (P.broken()) {   // ruines : la vasque haute est tombée dans le bassin
            put(fx + 2, G, fz + 1, P.col());
            put(fx + 1, G, fz + 2, slab(P.col(), false));
            put(fx - 2, G, fz - 1, slab(P.rim(), false));
        }
        if (!P.broken()) for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) { put(fx, G + 4, fz, P.water()); continue; }
                put(fx + dx, G + 4, fz + dz, P.rim());
                if ("frost".equals(theme.id))
                    put(fx + dx, G + 3, fz + dz, Blocks.POINTED_DRIPSTONE.defaultBlockState()
                            .setValue(net.minecraft.world.level.block.PointedDripstoneBlock.TIP_DIRECTION, Direction.DOWN)
                            .setValue(net.minecraft.world.level.block.PointedDripstoneBlock.THICKNESS, net.minecraft.world.level.block.state.properties.DripstoneThickness.TIP));
            }
        // Éléments de la terrasse haute (pour réserver leur place dans les parterres)
        int gx = X0 + 37, gz = Z0 + 23, bx = X0 + 37, bz = Z0 + 7, sx = X0 + 40;
        int[][] trees = {{X0 + 2, Z0 + 2}, {X0 + 2, Z1 - 2}, {X1 - 2, Z0 + 2}, {X1 - 2, Z1 - 2}};
        // 7. 8 parterres : haies taillées (plus hautes aux coins), remplissage tiré (18 % buissons, 10 % fleur A, 6 % fleur B)
        int[][] xs = {{X0 + 1, X0 + 7}, {X0 + 13, X0 + 19}, {X0 + 22, X0 + 29}, {X0 + 34, X0 + 41}}, zs = {{Z0 + 2, Z0 + 12}, {Z0 + 18, Z0 + 28}};
        for (int[] xr : xs)
            for (int[] zr : zs) {
                int base = xr[0] > US ? G + 1 : G - 1;
                for (int x = xr[0]; x <= xr[1]; x++)
                    for (int z = zr[0]; z <= zr[1]; z++) {
                        double fd = Math.max(Math.abs(x - fx), Math.abs(z - fz)) + Math.min(Math.abs(x - fx), Math.abs(z - fz)) * 0.42;
                        if (fd <= 6.2 || Math.hypot(x - gx, z - gz) <= 4.8 || Math.hypot((x - bx) / 4.5, (z - bz) / 3.0) <= 1) continue;
                        boolean nearTree = false;
                        for (int[] t : trees) if (Math.hypot(x - t[0], z - t[1]) <= 2.3) nearTree = true;
                        if (nearTree) continue;
                        boolean e = x == xr[0] || x == xr[1] || z == zr[0] || z == zr[1];
                        if (e) {
                            if (P.broken() && gh(x, z, 11) < 0.22) continue;
                            put(x, base + 1, z, P.hedge());
                            boolean corner = (x == xr[0] || x == xr[1]) && (z == zr[0] || z == zr[1]);
                            if (corner) put(x, base + 2, z, P.hedge());
                            if (P.hedge().is(Blocks.CHORUS_PLANT)) {   // chorus : se raccorde à ses voisins
                                connectables.add(new int[]{x, base + 1, z});
                                if (corner) connectables.add(new int[]{x, base + 2, z});
                            }
                        } else {
                            put(x, base, z, P.soil());
                            double t = gh(x, z, 7);
                            if (t < 0.18) put(x, base + 1, z, P.bush());
                            else if (t < 0.28) put(x, base + 1, z, P.f1());
                            else if (t < 0.34) put(x, base + 1, z, P.f2());
                        }
                    }
            }
        // 8. Tonnelle de 28 (terrasse haute) : poteaux tous les 4, poutres, plancher ajouré, feuillage dessus, pendants, bancs dessous
        int tx0 = X0 + 24, tx1 = X0 + 28;
        for (int z = Z0 + 1; z <= Z0 + 29; z++) {
            if (P.broken() && z > Z0 + 21) continue;   // ruines : un bout effondré
            boolean postZ = (z - Z0 - 1) % 4 == 0;
            for (int x : new int[]{tx0, tx1}) {
                if (postZ) for (int y = G + 2; y <= G + 5; y++) put(x, y, z, P.wood());
                put(x, G + 6, z, P.wood());
            }
            for (int x = tx0 + 1; x <= tx1 - 1; x++) {
                if ((z - Z0) % 2 == 0) {
                    put(x, G + 6, z, P.plank());
                    if (P.drape() != null && gh(x, z, 5) < 0.3 && emptyAny(x, G + 5, z) && emptyAny(x, G + 4, z)) put(x, G + 5, z, P.drape());
                }
                if ("palm".equals(P.tree())) put(x, G + 7, z, (x - tx0) % 2 == 0 ? Blocks.WHITE_WOOL.defaultBlockState() : Blocks.ORANGE_WOOL.defaultBlockState());   // voiles
                else if (gh(x, z, 3) < 0.55 && !P.hedge().is(Blocks.CHORUS_PLANT)) put(x, G + 7, z, P.hedge());
                else if (gh(x, z, 3) < 0.25 && P.hedge().is(Blocks.CHORUS_PLANT)) put(x, G + 7, z, Blocks.PURPLE_WOOL.defaultBlockState());
            }
            if (!postZ && (z - Z0 - 3) % 4 == 0 && Math.abs(z - fz) > 2) put(tx0 + 2, G + 2, z, slab(P.plank(), false));   // banc
        }
        // 9. Gloriette octogonale : 8 poteaux, toit conique, table et banc
        for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) put(gx + a, G + 1, gz + b, P.edge());
        for (int k = 0; k < 8; k++) {
            double an = k * Math.PI / 4;
            int x = (int) Math.round(gx + Math.cos(an) * 3), z = (int) Math.round(gz + Math.sin(an) * 3);
            for (int y = G + 2; y <= G + 5; y++) put(x, y, z, P.wood());
        }
        {
            double rr = 4.3;
            int y = G + 6;
            while (rr > 0.3) {
                for (int x = gx - 5; x <= gx + 5; x++)
                    for (int z = gz - 5; z <= gz + 5; z++) {
                        double d = Math.hypot(x - gx, z - gz);
                        if (d <= rr && d > rr - 1.5 && !(P.broken() && gh(x, z * 7 + y, 9) < 0.25)) put(x, y, z, P.roof());
                    }
                rr -= 0.8;
                y++;
            }
            put(gx, y, gz, P.light());
        }
        put(gx, G + 2, gz, slab(P.plank(), true));    // table
        put(gx - 1, G + 2, gz, slab(P.plank(), false));   // banc
        // 10. Petit bassin
        for (int x = bx - 5; x <= bx + 5; x++)
            for (int z = bz - 3; z <= bz + 3; z++) {
                double e = Math.hypot((x - bx) / 4.0, (z - bz) / 2.2);
                if (e <= 1) { put(x, G, z, soil[2]); put(x, G + 1, z, e > 0.7 ? P.ring() : P.water()); }
            }
        // 10 bis. Particularités : braseros des âmes autour de la fontaine (nether), oasis autour du petit bassin (désert)
        if ("fungus".equals(P.tree()))
            for (int[] d : new int[][]{{-6, -6}, {6, -6}, {-6, 6}, {6, 6}}) {
                put(fx + d[0], G, fz + d[1], P.col());
                put(fx + d[0], G + 1, fz + d[1], Blocks.SOUL_CAMPFIRE.defaultBlockState());
            }
        if ("palm".equals(P.tree())) {
            for (int x = bx - 6; x <= bx + 6; x++)
                for (int z = bz - 4; z <= bz + 4; z++) {
                    double e = Math.hypot((x - bx) / 4.0, (z - bz) / 2.2);
                    boolean wet = false;   // la canne à sucre veut de l'eau juste à côté
                    for (int[] o : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) { BlockState w = getAny(x + o[0], G + 1, z + o[1]); if (w != null && w.is(Blocks.WATER)) wet = true; }
                    if (wet && e > 1 && e <= 1.35 && emptyAny(x, G + 2, z) && gh(x, z, 13) < 0.5) {
                        put(x, G + 1, z, P.ground());
                        put(x, G + 2, z, Blocks.SUGAR_CANE.defaultBlockState());
                        if (gh(x, z, 14) < 0.5) put(x, G + 3, z, Blocks.SUGAR_CANE.defaultBlockState());
                    }
                }
            treeM(bx - 4, G + 2, bz - 3, P, r);
            treeM(bx + 4, G + 2, bz + 3, P, r);
        }
        // 11. Statue sur piédestal au bout de l'allée
        put(sx, G + 2, fz, P.col());
        put(sx, G + 3, fz, P.col());
        put(sx, G + 4, fz, P.edge());
        if (!P.broken()) put(sx, G + 5, fz, Blocks.PLAYER_HEAD.defaultBlockState().setValue(net.minecraft.world.level.block.SkullBlock.ROTATION, 12));
        java.util.Set<Long> nearWalk = gardenWalk(X0, fz, P, soil, out, gSeed, r);
        // 12. Arbres du thème aux coins, bosquets autour de l'enclos (jamais sur l'allée ni contre elle)
        for (int[] t : trees) treeM(t[0], t[0] > US ? G + 2 : G, t[1], P, r);
        for (int k = 0, tries = 0; k < 6 && tries < 300; tries++) {
            int x = gcx - 30 + r.nextInt(61), z = gcz - 21 + r.nextInt(43);
            double e = gE(x, z, gcx, gcz, 30, 21.5);
            if (e > 0.9 || e < 0.72 || (x >= X0 - 2 && x <= X1 + 2 && z >= Z0 - 2 && z <= Z1 + 2) || nearWalk.contains(xz(x, z))) continue;
            if (emptyAny(x, G - 1, z) || !emptyAny(x, G, z)) continue;
            treeM(x, G, z, P, r);
            k++;
        }
        // 14. Coffre caché, toujours : enterré au milieu d'un parterre tiré au sort, sous 1 bloc de terre grossière
        //     (particules qui en sortent, voir ConquestGarden)
        {
            int[][] spots = {{X0 + 4, Z0 + 7}, {X0 + 4, Z0 + 23}, {X0 + 16, Z0 + 7}, {X0 + 16, Z0 + 23}, {X0 + 39, Z0 + 12}, {X0 + 40, Z0 + 18}};
            int[] s = spots[r.nextInt(spots.length)];
            int base = s[0] > US ? G + 1 : G - 1;
            put(s[0], base + 1, s[1], null);
            put(s[0], base, s[1], Blocks.COARSE_DIRT.defaultBlockState());
            hiddenChest(s[0], base - 1, s[1]);
        }
    }

    /** Allée d'accès au jardin (entrée en X0, fz) ; rend les cases proches de l'allée (aucun arbre dessus). */
    private java.util.Set<Long> gardenWalk(int X0, int fz, GP P, BlockState[] soil, IslandShaper.Out out, long gSeed, Random r) {
        // 13. Allée d'accès depuis la cour (le long de la façade, puis du flanc est), terrain garanti dessous. Dégagée sur 2 de haut ;
        //     au-dessus, le feuillage des arbres voisins reste entier (avant : arbres coupés au ras de l'allée)
        Floor f0 = floors.get(0);
        int[] fpG = footprint(f0);
        int wx = fpG[1] + 9, wz = fpG[3] + 8;
        java.util.List<int[]> walk = new java.util.ArrayList<>();
        for (int x = fpG[1] - 4; x <= wx; x++) walk.add(new int[]{x, wz});
        for (int z = Math.min(fz, wz); z <= Math.max(fz, wz); z++) walk.add(new int[]{wx, z});
        for (int x = wx; x < X0; x++) walk.add(new int[]{x, fz});
        java.util.Set<Long> nearWalk = new java.util.HashSet<>();
        for (int[] w : walk)
            for (int dx = -1; dx <= 1; dx++)
                for (int dz = -1; dz <= 1; dz++) {
                    int x = w[0] + dx, z = w[1] + dz;
                    if (emptyAny(x, G - 1, z)) IslandShaper.column(out, x, z, G, 0.3, 18, gSeed, r, P.ground(), soil[1], soil[2], soil[3]);
                    boolean nearBuilding = x <= fpG[1] + 5 && z <= fpG[3] + 5;
                    if (!nearBuilding)
                        for (int y = G; y <= G + 7; y++) {
                            BlockState s = getAny(x, y, z);
                            if (s == null || (y >= G + 2 && s.getBlock() instanceof net.minecraft.world.level.block.LeavesBlock)) continue;
                            put(x, y, z, null);
                        }
                    put(x, G - 1, z, P.path());
                }
        for (int[] w : walk) for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) nearWalk.add(xz(w[0] + dx, w[1] + dz));
        return nearWalk;
    }

    /** Arbre du jardin (tronc posé en y0) : sapin conique ou chêne en boule. */
    void treeM(int x, int y0, int z, GP P, Random r) {
        switch (P.tree()) {
            case "palm" -> {   // tronc penché, couronne en croix retombante
                int h = 6 + r.nextInt(3);
                double px = x;
                for (int y = y0; y < y0 + h; y++) { put((int) Math.round(px), y, z, P.wood()); px += 0.18; }
                int tx = (int) Math.round(px), ty = y0 + h;
                put(tx, ty, z, P.hedge());
                for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}})
                    for (int k = 1; k <= 3; k++) put(tx + d[0] * k, ty - (k > 2 ? 1 : 0), z + d[1] * k, P.hedge());
                return;
            }
            case "fungus" -> {   // champignon géant : pied, chapeau de verrues, champilumes
                int h = 5 + r.nextInt(2);
                for (int y = y0; y < y0 + h; y++) put(x, y, z, P.wood());
                for (int a = -3; a <= 3; a++)
                    for (int b = -3; b <= 3; b++)
                        for (int c = 0; c <= 1; c++) {
                            double d = Math.hypot(a, b);
                            if (d <= 2.8 - c * 1.2 && emptyAny(x + a, y0 + h - 1 + c, z + b))
                                put(x + a, y0 + h - 1 + c, z + b, gh(x + a, z + b, 17 + c) < 0.12 ? Blocks.SHROOMLIGHT.defaultBlockState() : P.hedge());
                        }
                return;
            }
            case "chorus" -> {   // plante de chorus : tige, 3 branches, fleur
                int h = 3 + r.nextInt(2);   // les branches partent du haut de la tige, sans rien au-dessus d'elle : sinon le jeu casse la plante
                put(x, y0 - 1, z, Blocks.END_STONE.defaultBlockState());
                for (int y = y0; y < y0 + h; y++) { put(x, y, z, P.hedge()); connectables.add(new int[]{x, y, z}); }
                int skip = r.nextInt(5), i = 0;
                for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    if (i++ == skip) continue;
                    int top = y0 + h - 1 + 1 + r.nextInt(2);
                    for (int y = y0 + h - 1; y <= top; y++) { put(x + d[0], y, z + d[1], P.hedge()); connectables.add(new int[]{x + d[0], y, z + d[1]}); }
                    put(x + d[0], top + 1, z + d[1], Blocks.CHORUS_FLOWER.defaultBlockState());
                }
                return;
            }
            default -> { }
        }
        if ("spruce".equals(P.tree())) {
            int h = 7 + r.nextInt(3);
            for (int y = y0; y < y0 + h; y++) put(x, y, z, P.wood());
            for (int k = 2; k <= h; k++) {
                double rr = k == h ? 0.4 : Math.max(0.7, 2.7 - (k - 2) * 2.4 / Math.max(1, h - 2));
                for (int a = -3; a <= 3; a++)
                    for (int b = -3; b <= 3; b++)
                        if ((a != 0 || b != 0 || k == h) && Math.hypot(a, b) <= rr + 0.2 && emptyAny(x + a, y0 + k, z + b)) put(x + a, y0 + k, z + b, P.hedge());
            }
            put(x, y0 + h, z, P.hedge());
            return;
        }
        int h = 5 + r.nextInt(2);
        for (int y = y0; y < y0 + h; y++) put(x, y, z, P.wood());
        for (int a = -3; a <= 3; a++)
            for (int b = -3; b <= 3; b++)
                for (int c = -2; c <= 2; c++)
                    if (Math.hypot(Math.hypot(a, b), c * 1.3) <= 2.8 && emptyAny(x + a, y0 + h - 1 + c, z + b)) put(x + a, y0 + h - 1 + c, z + b, P.hedge());
        if ("oakv".equals(P.tree()))   // lianes sous le feuillage
            for (int a = -2; a <= 2; a++)
                for (int b = -2; b <= 2; b++) {
                    int yb = y0 + h - 3;
                    if ((a != 0 || b != 0) && !emptyAny(x + a, yb + 1, z + b) && emptyAny(x + a, yb, z + b) && gh(x + a, z + b, 19) < 0.45)
                        put(x + a, yb, z + b, Blocks.VINE.defaultBlockState().setValue(net.minecraft.world.level.block.VineBlock.UP, true));
                }
    }

    /** Sol de l'île selon le thème : {dessus, sous-sol, roche, cœur}. */
    BlockState[] islandSoil() { return soilOf(theme.id); }

    /** Sol d'une île d'un thème : {dessus, sous-sol, roche, cœur} (aussi pour les camps). */
    public static BlockState[] soilOf(String themeId) {
        return switch (themeId) {
            case "frost" -> new BlockState[]{Blocks.SNOW_BLOCK.defaultBlockState(), Blocks.DIRT.defaultBlockState(), Blocks.STONE.defaultBlockState(), Blocks.PACKED_ICE.defaultBlockState()};
            case "nether" -> new BlockState[]{Blocks.CRIMSON_NYLIUM.defaultBlockState(), Blocks.NETHERRACK.defaultBlockState(), Blocks.NETHERRACK.defaultBlockState(), Blocks.BLACKSTONE.defaultBlockState()};
            case "desert" -> new BlockState[]{Blocks.SAND.defaultBlockState(), Blocks.SANDSTONE.defaultBlockState(), Blocks.SANDSTONE.defaultBlockState(), Blocks.TERRACOTTA.defaultBlockState()};
            case "rift" -> new BlockState[]{Blocks.END_STONE.defaultBlockState(), Blocks.END_STONE.defaultBlockState(), Blocks.END_STONE.defaultBlockState(), Blocks.OBSIDIAN.defaultBlockState()};
            default -> new BlockState[]{Blocks.GRASS_BLOCK.defaultBlockState(), Blocks.DIRT.defaultBlockState(), Blocks.STONE.defaultBlockState(), Blocks.DEEPSLATE.defaultBlockState()};
        };
    }

    /** Sortie du façonneur d'îles vers la grille du générateur. */
    private IslandShaper.Out shaperOut() {
        return new IslandShaper.Out() {
            @Override
            public void set(int x, int y, int z, BlockState st) { FortressGen.this.set(x, y, z, st); }

            @Override
            public boolean empty(int x, int y, int z) { return FortressGen.this.in(x, y, z) && FortressGen.this.empty(x, y, z); }
        };
    }

    /** Distance « elliptique » au centre du jardin (1 = bord), un peu ondulée. */
    private static double gE(int x, int z, int cx, int cz, double rx, double rz) {
        return Math.hypot((x - cx) / rx, (z - cz) / rz) + 0.04 * Math.sin(x * 0.37 + z * 0.21);
    }

    void hiddenChest(int x, int y, int z) {
        attach.add(new Attach(x, y, z, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.WEST), false));
        gardenChests.add(new int[]{x, y, z});
    }

    /** Arbre du jardin selon le thème : feuillu, sapin, palmier, champignon géant, cristal. */
    private void gardenTree(GardenPal P, int x, int z) {
        if (get(x, G - 1, z) == null || !empty(x, G, z)) return;
        if (P.log().is(Blocks.CRYING_OBSIDIAN)) {   // Faille : cristal
            box(x, G, z, x, G + 2, z, P.log());
            set(x, G + 3, z, P.leaves());
            set(x, G + 4, z, Blocks.AMETHYST_CLUSTER.defaultBlockState());
            return;
        }
        int h = 4 + rng.nextInt(2);
        box(x, G, z, x, G + h - 1, z, P.log());
        if (P.log().is(Blocks.JUNGLE_LOG)) {   // palmier : couronne en croix
            for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}})
                for (int k = 1; k <= 3; k++) if (empty(x + d[0] * k, G + h - (k == 3 ? 1 : 0), z + d[1] * k)) set(x + d[0] * k, G + h - (k == 3 ? 1 : 0), z + d[1] * k, P.leaves());
            set(x, G + h, z, P.leaves());
            return;
        }
        for (int dy = -1; dy <= 1; dy++) {
            int r = dy == 1 ? 1 : 2;
            for (int a = -r; a <= r; a++)
                for (int b = -r; b <= r; b++)
                    if (Math.abs(a) + Math.abs(b) <= r + 1 && empty(x + a, G + h + dy, z + b)) set(x + a, G + h + dy, z + b, P.leaves());
        }
        if (P.log().is(Blocks.CRIMSON_STEM)) set(x, G + h, z, Blocks.SHROOMLIGHT.defaultBlockState());
    }

    /** Kiosque 5 × 5 : poteaux, toit en dalles, lanterne suspendue, banc et tonneaux. */
    private void kiosk(GardenPal P, int x, int z) {
        for (int a = -3; a <= 3; a++) for (int b = -3; b <= 3; b++) if (get(x + a, G - 1, z + b) != null) set(x + a, G - 1, z + b, P.stone());
        for (int[] c : new int[][]{{-2, -2}, {2, -2}, {-2, 2}, {2, 2}}) {
            box(x + c[0], G, z + c[1], x + c[0], G + 2, z + c[1], P.post());
            for (int y = G; y <= G + 2; y++) connectables.add(new int[]{x + c[0], y, z + c[1]});
        }
        box(x - 2, G + 3, z - 2, x + 2, G + 3, z + 2, P.slab());
        set(x, G + 2, z, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        set(x - 1, G, z + 1, P.slab());
        set(x + 1, G, z + 1, P.slab());
        set(x + 1, G, z - 1, Blocks.BARREL.defaultBlockState());
        if (rng.nextBoolean()) set(x - 1, G, z - 1, Blocks.BARREL.defaultBlockState());
    }

    // ─── Maçonnerie et salles ───

    /** 2.2 — Emprise du dernier étage {x0, x1, z0, z1} (coordonnées locales) : sous l'arène du sommet. */
    public int[] topFootprint() { return footprint(floors.get(floorsCount - 1)); }

    /** Emprise de l'étage k {x0, x1, z0, z1} (coordonnées locales). */
    public int[] floorFootprint(int k) { return footprint(floors.get(k)); }

    int[] footprint(Floor fl) {
        return new int[]{cellX(fl.ox), cellX(fl.ox + fl.w) - 1, cellZ(fl.oz), cellZ(fl.oz + fl.h) - 1};
    }

    private void massFloor(Floor fl) {
        int y0 = G + fl.k * FH;
        int[] fp = footprint(fl);
        BlockState wall = r("wall"), wall2 = facadeStyle != null ? F_CRACK : r("wall2");
        double worn = facadeStyle != null ? 0.07 : 0.13;
        Random rnd = new Random(rng.nextLong());
        for (int x = fp[0]; x <= fp[1]; x++)
            for (int y = y0; y <= y0 + FH - 1; y++)
                for (int z = fp[2]; z <= fp[3]; z++) {
                    double rv = rnd.nextDouble();   // un seul tirage par case (plan identique quel que soit le thème)
                    boolean outer = x - fp[0] < 3 || fp[1] - x < 3 || z - fp[2] < 3 || fp[3] - z < 3;
                    if (inlaid() && (!outer || model != null && facadeStyle == null)) {   // 2.3.1 : cœur du massif accordé aux murs intérieurs
                        set(x, y, z, ir(rv < 0.03 ? "i_acc" : rv < 0.12 ? "i_crack" : "i_mid"));
                        continue;
                    }
                    BlockState ow = outer && facadeTheme != null ? ThemeFacades.outerWall(facadeTheme, rv) : null;   // 2.2 : palette pondérée du thème en façade
                    set(x, y, z, ow != null ? ow : rv < worn ? wall2 : wall);   // blocs abîmés (Faille : 7 % fendus)
                }
    }

    private void carveFloor(Floor fl) {
        int y0 = G + fl.k * FH;
        for (Room rm : fl.rooms) {
            box(rm.a0(), y0 + 1, rm.b0(), rm.a1(), y0 + INNER, rm.b1(), null);
            box(rm.a0(), y0, rm.b0(), rm.a1(), y0, rm.b1(), r("floor2"));   // bordure
            box(rm.a0() + 1, y0, rm.b0() + 1, rm.a1() - 1, y0, rm.b1() - 1, r("floor"));
        }
        for (long[] e : fl.edges) corridor(fl, e[0], e[1], false);
        if (fl.secret != null) corridor(fl, fl.secret[0], fl.secret[1], true);
        if (inlaid()) for (Room rm : fl.rooms) panel(rm);
    }

    /**
     * 2.3.1 — Murs d'une salle : bas du mur, mur courant (quelques fissures, accents rares), bandeau en haut, piliers aux angles et au
     * milieu des grands pans, plafond. Seulement les blocs déjà pleins : passages et murs secrets gardés. Aucun tirage : bruit à la position.
     */
    private void panel(Room rm) {
        int y0 = rm.y0, a0 = rm.a0(), a1 = rm.a1(), b0 = rm.b0(), b1 = rm.b1();
        for (int x = a0; x <= a1; x++) for (int s : new int[]{b0 - 1, b1 + 1}) panelColumn(rm, x, s, Math.abs(x - rm.cx), rm.sx / 2);
        for (int z = b0; z <= b1; z++) for (int s : new int[]{a0 - 1, a1 + 1}) panelColumn(rm, s, z, Math.abs(z - rm.cz), rm.sz / 2);
        BlockState ceil = ir("i_ceil");
        for (int x = a0; x <= a1; x++) for (int z = b0; z <= b1; z++) if (!empty(x, y0 + INNER + 1, z)) set(x, y0 + INNER + 1, z, ceil);
    }

    /** Une colonne de mur, à {@code d} cases du milieu du pan ({@code half} = demi-longueur). */
    private void panelColumn(Room rm, int x, int z, int d, int half) {
        boolean pil = d == half || half >= 8 && d == (half + 2) / 2;
        for (int h = 1; h <= INNER; h++) {
            int y = rm.y0 + h;
            if (empty(x, y, z) || secretWall(x, y, z)) continue;
            double t = IslandShaper.hash(x * 31L + y, z * 17L - y, facadeSeed + 77);
            set(x, y, z, ir(h == INNER ? "i_top" : pil && h > 1 ? "i_pil" : h == 1 ? "i_low" : t < 0.025 ? "i_acc" : t < 0.11 ? "i_crack" : "i_mid"));
        }
    }

    /** Pan fissuré d'une salle secrète : l'indice doit rester lisible. */
    private boolean secretWall(int x, int y, int z) {
        for (int[] c : crackedWalls) if (Math.abs(x - c[0]) <= 1 && Math.abs(z - c[2]) <= 1 && y >= c[1] && y <= c[1] + 3) return true;
        return false;
    }

    /** Bas des deux murs d'une case de couloir. */
    private void skirting(int x, int y0, int z, boolean alongX) {
        if (!inlaid()) return;
        for (int w : new int[]{-2, 2}) {
            int px = alongX ? x : x + w, pz = alongX ? z + w : z;
            if (!empty(px, y0 + 1, pz) && !secretWall(px, y0 + 1, pz)) set(px, y0 + 1, pz, ir("i_low"));
        }
    }

    /** Grille de 3 × 4 en barreaux en travers du couloir ({@code alongX} : couloir le long de x). */
    private void gate(Floor fl, Room a, Room b, int x, int y0, int z, boolean alongX) {
        Gate g = new Gate(a, b);
        g.alongX = alongX;
        g.at = alongX ? x : z;
        BlockState bars = Blocks.IRON_BARS.defaultBlockState();
        for (int d = -1; d <= 1; d++)
            for (int y = y0 + 1; y <= y0 + 4; y++) {
                int gx = alongX ? x : x + d, gz = alongX ? z + d : z;
                set(gx, y, gz, bars);
                connectables.add(new int[]{gx, y, gz});
                g.bars.add(new int[]{gx, y, gz});
            }
        fl.gates.add(g);
    }

    private static boolean inside(Room rm, int x, int z) {
        return rm.a0() <= x && x <= rm.a1() && rm.b0() <= z && z <= rm.b1();
    }

    private void corridor(Floor fl, long a, long b, boolean secret) {
        Room ra = roomAt(fl, a), rb = roomAt(fl, b);
        if (ra == null || rb == null) return;
        int y0 = G + fl.k * FH;
        if (ra.cx != rb.cx) {   // le long de x
            int xa = Math.min(ra.cx, rb.cx), xb = Math.max(ra.cx, rb.cx), zc = ra.cz;
            int cu0 = Integer.MAX_VALUE, cu1 = Integer.MIN_VALUE;
            for (int x = xa; x <= xb; x++) {
                if (inside(ra, x, zc) || inside(rb, x, zc)) continue;
                cu0 = Math.min(cu0, x); cu1 = Math.max(cu1, x);
                markInterior(x, y0 + 1, zc - 1, x, y0 + 4, zc + 1);
                box(x, y0 + 1, zc - 1, x, y0 + 4, zc + 1, null);
                box(x, y0, zc - 1, x, y0, zc + 1, r("floor2"));
                skirting(x, y0, zc, true);
                if (!secret && Math.floorMod(x, 3) == 0) set(x, y0 + 5, zc, r("rune"));   // lumière au plafond
            }
            if (!secret && living && cu0 <= cu1) segments.add(new int[]{fl.k, 1, cu0, cu1, zc, 0});
            if (!secret) {   // grille au milieu du couloir
                Room left = ra.cx < rb.cx ? ra : rb, right = left == ra ? rb : ra;
                gate(fl, ra, rb, (left.a1() + right.a0()) / 2, y0, zc, true);
            }
            if (secret) {
                Room rs = ra.kind == Kind.SECRET ? ra : rb, host = rs == ra ? rb : ra;
                int wx = rs.cx > host.cx ? host.a1() + 1 : host.a0() - 1;
                box(wx, y0 + 1, zc - 1, wx, y0 + 4, zc + 1, inlaid() ? ir("i_crack") : r("cracked"));
                crackedWalls.add(new int[]{wx, y0 + 1, zc});
            }
        } else {
            int za = Math.min(ra.cz, rb.cz), zb = Math.max(ra.cz, rb.cz), xc = ra.cx;
            int cu0 = Integer.MAX_VALUE, cu1 = Integer.MIN_VALUE;
            for (int z = za; z <= zb; z++) {
                if (inside(ra, xc, z) || inside(rb, xc, z)) continue;
                cu0 = Math.min(cu0, z); cu1 = Math.max(cu1, z);
                markInterior(xc - 1, y0 + 1, z, xc + 1, y0 + 4, z);
                box(xc - 1, y0 + 1, z, xc + 1, y0 + 4, z, null);
                box(xc - 1, y0, z, xc + 1, y0, z, r("floor2"));
                skirting(xc, y0, z, false);
                if (!secret && Math.floorMod(z, 3) == 0) set(xc, y0 + 5, z, r("rune"));   // lumière au plafond
            }
            if (!secret && living && cu0 <= cu1) segments.add(new int[]{fl.k, 0, cu0, cu1, xc, 0});
            if (!secret) {
                Room top = ra.cz < rb.cz ? ra : rb, bot = top == ra ? rb : ra;
                gate(fl, ra, rb, xc, y0, (top.b1() + bot.b0()) / 2, false);
            }
            if (secret) {
                Room rs = ra.kind == Kind.SECRET ? ra : rb, host = rs == ra ? rb : ra;
                int wz = rs.cz > host.cz ? host.b1() + 1 : host.b0() - 1;
                box(xc - 1, y0 + 1, wz, xc + 1, y0 + 4, wz, inlaid() ? ir("i_crack") : r("cracked"));
                crackedWalls.add(new int[]{xc, y0 + 1, wz});
            }
        }
    }

    // ─── Extérieur : terrasses, créneaux, pilastres, meurtrières, tours ───

    private void exterior() {
        if (facadeStyle != null) { riftExterior(); return; }   // 2.2 : Faille, façades A1 / A2 et tours fracturées
        if (facadeTheme != null) { new ThemeFacades(this, facadeTheme, facadeSeed).exterior(); return; }   // 2.2 : 5 autres thèmes intégrés
        BlockState slit = Blocks.BLACKSTONE.defaultBlockState();
        for (Floor fl : floors) {
            int k = fl.k, y0 = G + k * FH;
            int[] fp = footprint(fl);
            int x0 = fp[0], x1 = fp[1], z0 = fp[2], z1 = fp[3], top = y0 + FH;
            for (int x = x0; x <= x1; x++)   // sol de terrasse
                for (int z = z0; z <= z1; z++) if (empty(x, top, z)) set(x, top - 1, z, r("floor2"));
            List<int[]> per = new ArrayList<>();
            for (int x = x0; x <= x1; x++) { per.add(new int[]{x, z0}); per.add(new int[]{x, z1}); }
            for (int z = z0; z <= z1; z++) { per.add(new int[]{x0, z}); per.add(new int[]{x1, z}); }
            for (int[] p : per) {   // créneaux
                if (empty(p[0], top, p[1])) {
                    set(p[0], top, p[1], r("wall"));
                    if ((p[0] + p[1]) % 2 == 0) set(p[0], top + 1, p[1], r("wall"));
                }
            }
            for (int x = x0; x <= x1; x++) {   // pilastres + meurtrières, faces avant / arrière
                for (int[] zd : new int[][]{{z1 + 1, 1}, {z0 - 1, -1}}) {
                    int z = zd[0], dz = zd[1];
                    if ((x - x0) % 6 == 0 && z >= 0 && z < sizeZ)
                        for (int y = y0 - (k == 0 ? 1 : 0); y <= top; y++) if (empty(x, y, z)) set(x, y, z, y < top ? r("pillar") : r("trim"));
                    if ((x - x0) % 6 == 3) box(x, y0 + 3, z - dz, x, y0 + 4, z - dz, slit);
                }
            }
            for (int z = z0; z <= z1; z++) {
                for (int[] xd : new int[][]{{x1 + 1, 1}, {x0 - 1, -1}}) {
                    int x = xd[0], dx = xd[1];
                    if ((z - z0) % 6 == 0)
                        for (int y = y0 - (k == 0 ? 1 : 0); y <= top; y++) if (empty(x, y, z)) set(x, y, z, y < top ? r("pillar") : r("trim"));
                    if ((z - z0) % 6 == 3) box(x - dx, y0 + 3, z, x - dx, y0 + 4, z, slit);
                }
            }
            box(x0, y0 + FH - 2, z0 - 1, x1, y0 + FH - 2, z0 - 1, r("trim"));   // bandeau
            box(x0, y0 + FH - 2, z1 + 1, x1, y0 + FH - 2, z1 + 1, r("trim"));
            box(x0 - 1, y0 + FH - 2, z0, x0 - 1, y0 + FH - 2, z1, r("trim"));
            box(x1 + 1, y0 + FH - 2, z0, x1 + 1, y0 + FH - 2, z1, r("trim"));
        }
        int[] fp = footprint(floors.get(0));   // tours d'angle (rez-de-chaussée) avec toit conique
        int yT = G + floorsCount * FH + 2;
        for (int[] c : new int[][]{{fp[0], fp[2]}, {fp[1], fp[2]}, {fp[0], fp[3]}, {fp[1], fp[3]}}) tower(c[0], c[1], 4.6, G - 2, yT, true);
        int[] tp = footprint(floors.get(floorsCount - 1));   // tourelles sur les coins du dernier étage
        int yb = G + (floorsCount - 1) * FH;
        for (int[] c : new int[][]{{tp[0], tp[2]}, {tp[1], tp[2]}, {tp[0], tp[3]}, {tp[1], tp[3]}}) tower(c[0], c[1], 2.6, yb, yb + FH + 6, true);
    }

    // ─── 2.2 — Forteresse de la Faille : façades A1 « Ogives élancées » / A2 « Rempart de guerre » et tours fracturées T2 ───
    // Transposition de docs/conquete/facades_faille/reference/fortress.py (source de vérité des positions).

    private static final BlockState F_WALL = Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState(), F_CRACK = Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS.defaultBlockState(),
            F_POL = Blocks.POLISHED_BLACKSTONE.defaultBlockState(), F_CHIS = Blocks.CHISELED_POLISHED_BLACKSTONE.defaultBlockState(),
            F_PDEEP = Blocks.POLISHED_DEEPSLATE.defaultBlockState(), F_CDEEP = Blocks.CHISELED_DEEPSLATE.defaultBlockState(), F_OBS = Blocks.OBSIDIAN.defaultBlockState(),
            F_TRIM = Blocks.PRISMARINE_BRICKS.defaultBlockState(), F_DPRIS = Blocks.DARK_PRISMARINE.defaultBlockState(),
            F_TINT = Blocks.TINTED_GLASS.defaultBlockState(), F_PGLASS = Blocks.PURPLE_STAINED_GLASS.defaultBlockState(),
            F_AMB = Blocks.AMETHYST_BLOCK.defaultBlockState(), F_FROG = Blocks.PEARLESCENT_FROGLIGHT.defaultBlockState(), F_CRY = Blocks.CRYING_OBSIDIAN.defaultBlockState(),
            F_ROD = Blocks.END_ROD.defaultBlockState(), F_CHAIN = Blocks.CHAIN.defaultBlockState(), F_BARS = Blocks.IRON_BARS.defaultBlockState(),
            F_TILE = Blocks.DEEPSLATE_TILES.defaultBlockState(), F_LANT = Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true);

    private static BlockState slabB(net.minecraft.world.level.block.Block b) {
        return b.defaultBlockState().setValue(net.minecraft.world.level.block.SlabBlock.TYPE, net.minecraft.world.level.block.state.properties.SlabType.BOTTOM);
    }

    private static BlockState slabT(net.minecraft.world.level.block.Block b) {
        return b.defaultBlockState().setValue(net.minecraft.world.level.block.SlabBlock.TYPE, net.minecraft.world.level.block.state.properties.SlabType.TOP);
    }

    /** Mur d'un étage vu de l'extérieur : u le long du mur (de gauche à droite), n vers l'extérieur (0 = surface, −1 = renfoncement). */
    final class Side {
        final int kind, x0, x1, z0, z1, L;
        /** Colonnes à laisser telles quelles (porte principale). */
        int skip0 = Integer.MAX_VALUE, skip1 = Integer.MIN_VALUE;

        Side(int kind, int[] fp) {
            this.kind = kind; x0 = fp[0]; x1 = fp[1]; z0 = fp[2]; z1 = fp[3];
            L = kind % 2 == 0 ? x1 - x0 + 1 : z1 - z0 + 1;
        }

        int px(int u, int n) { return switch (kind) { case 0 -> x0 + u; case 1 -> x1 + n; case 2 -> x1 - u; default -> x0 - n; }; }

        int pz(int u, int n) { return switch (kind) { case 0 -> z1 + n; case 1 -> z1 - u; case 2 -> z0 - n; default -> z0 + u; }; }

        /** Saillie (n ≥ 1) : posée telle quelle. Surface / renfoncement : seulement dans un mur plein (jamais dans une ouverture). */
        void put(int u, int y, int n, BlockState s) {
            if (u < 0 || u >= L || (u >= skip0 && u <= skip1)) return;
            int x = px(u, n), z = pz(u, n);
            if (!in(x, y, z)) return;
            if (n <= 0 && empty(x, y, z)) return;
            set(x, y, z, s);
        }

        /** Pose sans vérifier le mur (case qu'on vient de creuser soi-même). */
        void force(int u, int y, int n, BlockState s) {
            if (u < 0 || u >= L || (u >= skip0 && u <= skip1)) return;
            set(px(u, n), y, pz(u, n), s);
        }

        /** Renfoncement possible derrière cette case : n = −1 et n = −2 pleins (sinon une salle est derrière). */
        boolean deep(int u, int y) {
            return !empty(px(u, -1), y, pz(u, -1)) && !empty(px(u, -2), y, pz(u, -2));
        }
    }

    /** Ogive de 3 de large (y0 → y1) : renfoncée si le mur est assez épais, sinon le verre reste au ras du mur. */
    private void lancet(Side s, int u, int y0, int y1) {
        boolean deep = true;
        for (int y = y0; y <= y1 && deep; y++) for (int du = -1; du <= 1; du++) if (!s.deep(u + du, y)) { deep = false; break; }
        int n = deep ? -1 : 0;
        for (int y = y0; y <= y1; y++)
            for (int du = -1; du <= 1; du++) {
                if (deep) s.put(u + du, y, 0, null);
                s.put(u + du, y, n, F_WALL);
            }
        for (int y = y0 + 1; y < y1 - 1; y++) for (int du : new int[]{-1, 1}) s.put(u + du, y, n, F_TINT);
        for (int y = y0 + 1; y < y1; y++) s.put(u, y, n, F_PGLASS);
        s.put(u - 1, y1 - 1, n, F_POL);
        s.put(u + 1, y1 - 1, n, F_POL);
        if (deep) {   // haut de l'ogive et appui au ras du mur, sur la surface qu'on vient de creuser
            s.force(u - 1, y1, 0, F_WALL);
            s.force(u + 1, y1, 0, F_WALL);
            s.force(u, y1, 0, F_AMB);
            for (int du = -1; du <= 1; du++) s.force(u + du, y0, 0, slabB(Blocks.POLISHED_BLACKSTONE_SLAB));
        } else {
            s.put(u - 1, y1, 0, F_WALL);
            s.put(u + 1, y1, 0, F_WALL);
            s.put(u, y1, 0, F_AMB);
        }
    }

    private void crenels(Side s, int y, int n, net.minecraft.world.level.block.Block cap) {
        for (int u = 0; u < s.L; u++) {
            if (!empty(s.px(u, 0), y, s.pz(u, 0))) continue;   // l'étage du dessus est collé au mur : pas de créneau
            s.put(u, y, n, F_WALL);
            if (u % 2 == 0) { s.put(u, y + 1, n, F_WALL); s.put(u, y + 2, n, slabB(cap)); }
        }
    }

    private void lantern(Side s, int u, int y, int n) {
        s.put(u, y + 1, n, F_CHAIN);
        s.put(u, y, n, F_LANT);
    }

    private void facadeA1(Side s, int y0, boolean ground) {
        if (ground) for (int u = 0; u < s.L; u++) { s.put(u, y0, 1, F_OBS); s.put(u, y0 + 1, 1, u % 2 == 0 ? F_CHIS : F_POL); }
        for (int u = 0; u < s.L; u += 6) {   // contreforts fins qui s'affinent
            if (ground) {
                for (int du = -1; du <= 1; du++) { s.put(u + du, y0, 2, F_PDEEP); s.put(u + du, y0 + 1, 2, F_PDEEP); }
                s.put(u, y0 + 2, 2, slabB(Blocks.POLISHED_DEEPSLATE_SLAB));
            }
            for (int y = y0 + (ground ? 2 : 0); y < y0 + 4; y++) for (int du = -1; du <= 1; du++) s.put(u + du, y, 1, F_POL);
            for (int y = y0 + 4; y < y0 + FH - 2; y++) s.put(u, y, 1, y == y0 + 5 ? F_CHIS : F_POL);
            s.put(u, y0 + FH - 2, 2, slabB(Blocks.DARK_PRISMARINE_SLAB));
            lantern(s, u, y0 + 4, 2);
        }
        for (int u = 3; u + 2 <= s.L - 1; u += 6) {   // travées : ogive entre deux piédroits, la faille qui suinte
            for (int y = y0 + 2; y < y0 + FH - 2; y++) for (int du : new int[]{-2, 2}) s.put(u + du, y, 0, F_POL);
            lancet(s, u, y0 + 2, y0 + FH - 2);
            s.put(u - 2, y0 + 3, 0, F_CRY);
        }
        for (int u = 0; u < s.L; u++) s.put(u, y0 + FH - 1, 1, u % 3 != 0 ? F_TRIM : F_FROG);   // corniche
        for (int u = 1; u < s.L; u += 3) s.put(u, y0 + FH - 2, 2, F_ROD);
        crenels(s, y0 + FH, 1, Blocks.PURPUR_SLAB);
    }

    private void facadeA2(Side s, int y0, boolean ground, boolean top) {
        if (ground) for (int u = 0; u < s.L; u++) { s.put(u, y0, 1, F_OBS); s.put(u, y0 + 1, 1, F_PDEEP); }
        for (int u = 0; u < s.L; u += 6) {   // contreforts massifs cerclés
            for (int y = y0; y < y0 + FH; y++) for (int du = -1; du <= 1; du++) s.put(u + du, y, 1, ground && y < y0 + 2 ? F_PDEEP : F_POL);
            for (int y = y0 + 2; y < y0 + FH - 1; y += 3) for (int du = -1; du <= 1; du++) s.put(u + du, y, 2, slabB(Blocks.POLISHED_BLACKSTONE_SLAB));
            s.put(u, y0 + 4, 2, F_CDEEP);
        }
        for (int u = 3; u + 2 <= s.L - 1; u += 6) {
            if (ground) {   // meurtrière à barreaux, lueur violette derrière (au ras du mur si une salle est derrière)
                boolean deep = true;
                for (int y = y0 + 2; y < y0 + 6; y++) if (!s.deep(u, y)) { deep = false; break; }
                for (int y = y0 + 2; y < y0 + 6; y++) {
                    if (deep) { s.put(u, y, 0, F_BARS); s.put(u, y, -1, F_PGLASS); }
                    else s.put(u, y, 0, F_PGLASS);
                }
                s.put(u, y0 + 6, 0, F_CHIS);
                s.put(u - 1, y0 + 6, 0, F_POL);
                s.put(u + 1, y0 + 6, 0, F_POL);
                s.put(u, y0 + 1, 1, F_CRY);
            } else lancet(s, u, y0 + 1, y0 + FH - 2);
            lantern(s, u - 2, y0 + 5, 2);
        }
        if (top) {   // mâchicoulis en surplomb + créneaux
            for (int u = 0; u < s.L; u++) {
                if (u % 2 == 0) s.put(u, y0 + FH - 1, 2, slabT(Blocks.POLISHED_BLACKSTONE_SLAB));
                s.put(u, y0 + FH, 2, F_POL);
                s.put(u, y0 + FH, 1, F_WALL);
            }
            crenels(s, y0 + FH + 1, 2, Blocks.DARK_PRISMARINE_SLAB);
        } else {
            for (int u = 0; u < s.L; u++) s.put(u, y0 + FH - 1, 1, F_TRIM);
            crenels(s, y0 + FH, 1, Blocks.DARK_PRISMARINE_SLAB);
        }
    }

    /** Façades de la Faille (étage par étage, 4 faces), puis tours fracturées aux angles et tourelles du sommet. */
    private void riftExterior() {
        Room ent = floors.get(0).room(Kind.ENTRANCE);
        for (Floor fl : floors) {
            int k = fl.k, y0 = G + k * FH, top = y0 + FH;
            int[] fp = footprint(fl);
            for (int x = fp[0]; x <= fp[1]; x++)   // sol de terrasse
                for (int z = fp[2]; z <= fp[3]; z++) if (empty(x, top, z)) set(x, top - 1, z, r("floor2"));
            for (int kind = 0; kind < 4; kind++) {
                Side s = new Side(kind, fp);
                if (kind == 0 && k == 0 && ent != null) { s.skip0 = ent.cx - fp[0] - 4; s.skip1 = ent.cx - fp[0] + 4; }   // la porte s'habille dans gate()
                if ("A1".equals(facadeStyle)) facadeA1(s, y0, k == 0);
                else facadeA2(s, y0, k == 0, k == floorsCount - 1);
            }
        }
        int[] fp = footprint(floors.get(0));
        int yT = G + floorsCount * FH + 2, i = 0;
        for (int[] c : new int[][]{{fp[0], fp[2]}, {fp[1], fp[2]}, {fp[0], fp[3]}, {fp[1], fp[3]}}) towerT2(c[0], c[1], 4.6, G - 2, yT, i++);
        int[] tp = footprint(floors.get(floorsCount - 1));
        int yb = G + (floorsCount - 1) * FH;
        for (int[] c : new int[][]{{tp[0], tp[2]}, {tp[1], tp[2]}, {tp[0], tp[3]}, {tp[1], tp[3]}}) towerT2(c[0], c[1], 2.6, yb, yb + FH + 6, 10 + i++);
    }

    /**
     * Tour fracturée T2 : fût plein (anneaux de briques, rangée ciselée tous les 7, fenêtres violettes aux diagonales), cassure à 55 %
     * au bord déchiqueté avec cœur d'améthyste exposé, tronçon du haut qui flotte (bord du bas déchiqueté, flèche en tuiles de deepslate),
     * débris en orbite. Le tronçon flottant est plein : pas de cavité où se coincer.
     */
    private void towerT2(int cx, int cz, double R, int y0, int y1, int seed) {
        Random rnd = new Random(seed * 7919L + cx * 31L + cz);
        int rr = (int) R + 2;
        boolean big = R > 3.5;
        int yF = y0 + (int) ((y1 - y0) * 0.55), gap = big ? 5 : 3;
        // fût du bas (plein)
        for (int x = cx - rr; x <= cx + rr; x++)
            for (int z = cz - rr; z <= cz + rr; z++) {
                double d = Math.hypot(x - cx, z - cz);
                if (d > R) continue;
                double ang = (Math.toDegrees(Math.atan2(z - cz, x - cx)) % 360 + 360) % 360;
                boolean shell = d > R - 1.4;
                for (int y = y0; y < yF; y++) set(x, y, z, shell ? shaftBlock(rnd, y - y0, ang) : F_WALL);
                if (y0 <= G && d > R - 1.0) { set(x, G - 1, z, F_OBS); set(x, G, z, F_PDEEP); }   // socle
            }
        // cassure du bas : bord déchiqueté (anneau), arête en obsidienne pleureuse
        for (int x = cx - rr; x <= cx + rr; x++)
            for (int z = cz - rr; z <= cz + rr; z++) {
                double d = Math.hypot(x - cx, z - cz);
                if (d > R) continue;
                if (d <= R - 1.4) {   // intérieur plein jusque sous le cœur : pas de trou où tomber
                    for (int y = yF; y < yF + 3; y++) set(x, y, z, F_WALL);
                    continue;
                }
                double a = Math.toDegrees(Math.atan2(z - cz, x - cx));
                int top = yF + (int) ((big ? 2.5 : 1.5) * (1 + Math.sin(Math.toRadians(a * 2) + 1)));
                for (int y = yF; y < top; y++) set(x, y, z, rnd.nextDouble() < 0.5 ? F_CRACK : F_WALL);
                if (rnd.nextDouble() < 0.35) set(x, top, z, F_CRY);
            }
        double rc = big ? 2.2 : 1.2;   // cœur exposé
        for (int x = cx - rr; x <= cx + rr; x++)
            for (int z = cz - rr; z <= cz + rr; z++) if (Math.hypot(x - cx, z - cz) <= rc) set(x, yF + 3, z, F_AMB);
        set(cx, yF + 4, cz, F_FROG);
        int yb = yF + 3 + gap;
        for (int y = yF + 4; y < yb; y++) set(cx, y, cz + 1, F_PGLASS);   // filet qui relie
        // tronçon flottant (plein), bord du bas déchiqueté
        double r2 = R - 0.4;
        for (int x = cx - rr; x <= cx + rr; x++)
            for (int z = cz - rr; z <= cz + rr; z++) {
                double d = Math.hypot(x - cx, z - cz);
                if (d > r2) continue;
                double a = Math.toDegrees(Math.atan2(z - cz, x - cx));
                double ang = (a % 360 + 360) % 360;
                int bot = yb + (int) ((big ? 2 : 1) * (1 + Math.cos(Math.toRadians(a * 3))));
                boolean shell = d > r2 - 1.4;
                for (int y = bot; y < y1; y++) set(x, y, z, shell ? shaftBlock(rnd, y - yb, ang) : F_WALL);
                if (shell) set(x, bot, z, rnd.nextDouble() < 0.4 ? F_CRY : F_CRACK);
            }
        for (int x = cx - rr; x <= cx + rr; x++)   // anneau du haut
            for (int z = cz - rr; z <= cz + rr; z++) {
                double d = Math.hypot(x - cx, z - cz);
                if (d <= R + 0.6 && d > R - 0.4) set(x, y1, z, F_TRIM);
                else if (d <= R - 0.4) set(x, y1, z, F_WALL);
            }
        int h = (int) (R * 1.75);   // flèche en tuiles
        for (int kk = 0; kk < h; kk++) {
            double r = (R - 0.6) * (1 - kk / (double) h) + 0.3;
            for (int x = cx - rr; x <= cx + rr; x++)
                for (int z = cz - rr; z <= cz + rr; z++) if (Math.hypot(x - cx, z - cz) <= r) set(x, y1 + 1 + kk, z, F_TILE);
        }
        set(cx, y1 + 1 + h, cz, F_ROD);
        BlockState[] deb = {F_WALL, F_CRACK, F_CRY, F_AMB};   // débris en orbite
        int nd = big ? 6 : 3;
        for (int i2 = 0; i2 < nd; i2++) {
            double a = Math.toRadians(i2 * (big ? 60 : 120) + 25), r = R + 1.6;
            int x = cx + (int) Math.round(r * Math.cos(a)), z = cz + (int) Math.round(r * Math.sin(a)), y = yF + 2 + (i2 * 3) % (gap + 4);
            if (empty(x, y, z) && empty(x, y - 1, z) && empty(x, y - 2, z)) set(x, y, z, deb[i2 % 4]);   // vraiment en l'air (jamais posé sur un chemin)
        }
    }

    private BlockState shaftBlock(Random rnd, int dy, double ang) {
        BlockState b = rnd.nextDouble() > 0.07 ? F_WALL : F_CRACK;
        if (dy % 7 == 6) b = F_CHIS;
        if (dy % 7 >= 2 && dy % 7 <= 4 && Math.abs(((ang + 22) % 90) - 45) < 10) b = F_PGLASS;
        return b;
    }

    /** Porte principale de la Faille : encadrement, clé, lanternes (sur la porte existante). */
    private void riftGate(int cx, int z1) {
        BlockState frame = "A1".equals(facadeStyle) ? F_WALL : F_POL;
        for (int x = cx - 3; x <= cx + 3; x++)
            for (int y = G; y <= G + 8; y++) if (Math.abs(x - cx) == 3 || y >= G + 7) set(x, y, z1 + 1, frame);
        set(cx, G + 8, z1 + 2, "A1".equals(facadeStyle) ? F_AMB : F_CDEEP);
        set(cx - 1, G + 7, z1 + 2, F_POL);
        set(cx + 1, G + 7, z1 + 2, F_POL);
    }

    /** Tour de façade ; celles qui partent du sol seront visitables (VisitPass). */
    private void foot(int cx, int cz, double R, int yb, int yt) {
        tower(cx, cz, R, yb, yt, true);
        if (yb == G - 1) groundTowers.add(new int[]{cx, cz, (int) Math.round(R * 10), yt});
    }

    private void tower(int cx, int cz, double R, int yb, int yt, boolean cone) {
        if (model != null) { towerM(cx, cz, R, yb, yt, cone); return; }   // 2.3 : tour habillée (fiche §10.2)
        int rr = (int) R + 1;
        BlockState slit = Blocks.BLACKSTONE.defaultBlockState();
        for (int x = cx - rr; x <= cx + rr; x++) {
            for (int z = cz - rr; z <= cz + rr; z++) {
                double d = Math.hypot(x - cx, z - cz);
                if (d > R || x < 0 || z < 0 || x >= sizeX || z >= sizeZ) continue;
                for (int y = yb; y <= yt; y++) {
                    BlockState m = (y - yb) % 9 == 8 && d > R - 1.2 ? (model != null ? faceTrim() : r("trim")) : fw(x, y, z);
                    if (d > R - 1.2 && (y - yb) % 9 == 4 && Math.round(Math.toDegrees(Math.atan2(z - cz, x - cx))) % 90 == 0) m = slit;
                    set(x, y, z, m);
                }
            }
        }
        if (!cone) return;
        int h = (int) (R * 2.2);
        for (int i = 0; i <= h; i++) {
            double rad = (R + 0.8) * (1 - i / (double) (h + 1));
            for (int x = cx - rr - 1; x <= cx + rr + 1; x++)
                for (int z = cz - rr - 1; z <= cz + rr + 1; z++)
                    if (Math.hypot(x - cx, z - cz) <= rad && yt + 1 + i < sizeY) set(x, yt + 1 + i, z, model != null ? fr("f_roof") : r("roof"));
        }
        // Fanion : hampe (barrière) et bannière au sommet du toit
        int yf = yt + h + 2;
        if (yf + 2 < sizeY) {
            set(cx, yf, cz, r("fence"));
            set(cx, yf + 1, cz, r("fence"));
            attach.add(new Attach(cx, yf + 2, cz, theme.standingBanner(), false));
        }
    }

    /** Bloc posé dans la grille ou, au-dessus / à côté, dans la couche libre (flèches et toits qui dépassent). */
    void put(int x, int y, int z, BlockState s) { if (in(x, y, z)) set(x, y, z, s); else setAny(x, y, z, s); }

    /**
     * 2.3 — Tour de montagne (fiche §10.2) : fût en dégradé, talus de 3, cordons en anneau tous les 8, meurtrières, anneau de
     * mâchicoulis, chemin de ronde crénelé ; toit conique évasé en 2 tons (rayon + 2,4, 2 rangs doux puis raide) et flèche.
     * Petites tours (échauguettes, rayon &lt; 2,5) : sur un encorbellement, toit évasé plus court, sans talus.
     */
    private void towerM(int cx, int cz, double R, int yb, int yt, boolean cone) {
        boolean big = R >= 2.5;
        int rr = (int) Math.ceil(R + 2.6);
        BlockState trim = faceTrim(), sB = slab(trim, false), sT = slab(trim, true), base = fr("f_base"), low = fr("f_low");
        BlockState dark = Blocks.TINTED_GLASS.defaultBlockState(), roof = fr("f_roof"), roof2 = fr("f_roof2");
        for (int x = cx - rr; x <= cx + rr; x++)
            for (int z = cz - rr; z <= cz + rr; z++) {
                double d = Math.hypot(x - cx, z - cz);
                if (d <= R) {
                    for (int y = yb; y <= yt; y++) {
                        BlockState m = fw(x, y, z);
                        int k = Math.floorMod(y - yb, 8);
                        if (big && d > R - 1.2 && (k == 4 || k == 5) && (x == cx || z == cz)) m = dark;   // meurtrières
                        set(x, y, z, m);
                    }
                    if (!big && emptyAny(x, yb - 1, z)) put(x, yb - 1, z, sT);   // encorbellement
                } else if (big && d <= R + 1.3) {
                    for (int y = yb + 1; y <= yb + 3; y++) if (d <= R + 1.0 + (yb + 3 - y) * 0.25 && outside(x, y, z) && (empty(x, y, z) || y == yb + 1)) set(x, y, z, y <= yb + 2 ? base : low);   // talus (jamais dans une galerie)
                    for (int y = yb + 8; y < yt - 1; y += 8) if (empty(x, y, z) && outside(x, y, z)) set(x, y, z, trim);              // cordons
                    if ((x + z) % 2 == 0 && empty(x, yt - 1, z) && outside(x, yt - 1, z)) set(x, yt - 1, z, sT);                                                // mâchicoulis
                }
                if (d > R - 0.8 && d <= R + (big ? 1.4 : 0.6)) put(x, yt, z, d <= R ? fw(x, yt, z) : trim);                            // chemin de ronde
                if (d > R + (big ? 0.4 : -0.4) && d <= R + (big ? 1.4 : 0.6) && (x + z) % 2 == 0) put(x, yt + 1, z, fw(x, yt + 1, z));  // créneaux
            }
        if (!cone) return;
        double r2 = R + (big ? 2.4 : 1.4);
        int y = yt + 2;
        while (r2 > 0.3) {
            for (int x = (int) Math.floor(cx - r2 - 1); x <= cx + r2 + 1; x++)
                for (int z = (int) Math.floor(cz - r2 - 1); z <= cz + r2 + 1; z++) {
                    double d = Math.hypot(x - cx, z - cz);
                    if (d <= r2 && (d > r2 - 1.6 || r2 < 1.6) && (r2 < 1.6 || !roofHole(x, y, z))) put(x, y, z, Math.floorMod(y, 4) == 0 ? roof2 : roof);
                }
            r2 -= y < yt + 4 ? 0.9 : big ? 0.42 : 0.55;
            y++;
        }
        // Flèche : barrières, puis paratonnerre (chaîne au nether et au néant)
        boolean dim = "nether".equals(theme.id) || "rift".equals(theme.id);
        int n = big ? 3 : 1;
        for (int k = 0; k < n; k++) put(cx, y + k, cz, r("fence"));
        put(cx, y + n, cz, dim ? Blocks.CHAIN.defaultBlockState() : Blocks.LIGHTNING_ROD.defaultBlockState());
    }

    /**
     * 2.3 — Porte de la montagne (fiche §10.2) : avant-corps de 13 × 5, arc à claveaux clairs, herse levée, grande baie éclairée,
     * 2 bannières, 2 lanternes sur chaînes, mâchicoulis et crénelage, 2 échauguettes à toit conique aux angles avant.
     * Le passage reste de 5 de large ; la porte fermée (contrôle d'accès) est toujours au ras de la façade.
     */
    private void mountainGate(int cx, int z1) {
        int zf = z1 + 5, top = G + 12;
        BlockState trim = faceTrim(), sB = slab(trim, false), sT = slab(trim, true), light = fr("f_light"), base = fr("f_base"), win = r("rune");
        for (int x = cx - 6; x <= cx + 6; x++)
            for (int z = z1 + 1; z <= zf; z++)
                for (int y = G; y <= top; y++) set(x, y, z, fw(x, y, z));
        box(cx - 2, G + 1, z1 + 1, cx + 2, G + 5, zf, null);
        box(cx - 1, G + 6, z1 + 1, cx + 1, G + 6, zf, null);
        box(cx - 2, G, z1 + 1, cx + 2, G, zf, r("floor2"));
        for (int x = cx - 6; x <= cx + 6; x++) if (Math.abs(x - cx) > 2) set(x, G, zf + 1, base);   // talus
        // Arc à claveaux
        for (int s : new int[]{-1, 1}) {
            for (int y = G + 1; y <= G + 5; y += 2) set(cx + 3 * s, y, zf, light);
            set(cx + 2 * s, G + 6, zf, light);
        }
        for (int x = cx - 1; x <= cx + 1; x++) set(x, G + 7, zf, light);
        // Herse levée (on en voit le bas sous l'arc)
        BlockState bars = Blocks.IRON_BARS.defaultBlockState();
        for (int x = cx - 2; x <= cx + 2; x++) { set(x, G + 5, zf - 1, bars); connectables.add(new int[]{x, G + 5, zf - 1}); }
        for (int x = cx - 1; x <= cx + 1; x++) { set(x, G + 6, zf - 1, bars); connectables.add(new int[]{x, G + 6, zf - 1}); }
        // Grande baie éclairée au-dessus, appui, clé
        for (int x = cx - 1; x <= cx + 1; x++) {
            for (int y = G + 8; y <= G + 10; y++) set(x, y, zf, win);
            set(x, G + 7, zf + 1, sB);
        }
        set(cx, G + 11, zf, light);
        set(cx - 1, G + 11, zf + 1, sT);
        set(cx + 1, G + 11, zf + 1, sT);
        // Mâchicoulis, corniche, terrasse et créneaux
        for (int x = cx - 6; x <= cx + 6; x++) {
            if (Math.floorMod(x - cx, 2) == 0) set(x, top - 1, zf + 1, sT);
            for (int z = z1 + 1; z <= zf + 1; z++) set(x, top, z, z == zf + 1 ? trim : r("floor2"));
        }
        for (int x = cx - 7; x <= cx + 7; x++)
            for (int z = z1 + 1; z <= zf + 1; z++) {
                boolean edge = z == zf + 1 || Math.abs(x - cx) == 7;
                if (!edge) continue;
                if (Math.abs(x - cx) == 7 && z <= zf) set(x, top, z, trim);
                if (Math.floorMod(x + z, 2) == 0) set(x, top + 1, z, fw(x, top + 1, z));
            }
        // Bannières et lanternes sur chaînes (support en dalle haute)
        for (int s : new int[]{-1, 1}) {
            attach.add(new Attach(cx + 4 * s, G + 10, zf + 1, theme.wallBanner().setValue(WallBannerBlock.FACING, Direction.SOUTH), false));
            int lx = cx + 4 * s;
            set(lx, G + 6, zf + 1, sT);
            set(lx, G + 5, zf + 1, Blocks.CHAIN.defaultBlockState());
            set(lx, G + 4, zf + 1, (theme.wallTorch().is(Blocks.SOUL_WALL_TORCH) ? Blocks.SOUL_LANTERN : Blocks.LANTERN).defaultBlockState()
                    .setValue(LanternBlock.HANGING, true));
        }
        // Toit à 2 pans derrière le crénelage (2 tons, faîte en toit 2), pignons en mur, cheminée du corps de garde
        BlockState roof = fr("f_roof"), roof2 = fr("f_roof2");
        for (int k = 0; k <= 2; k++) {
            int y = top + 1 + k;
            for (int x = cx - 6; x <= cx + 6; x++) {
                boolean gable = Math.abs(x - cx) == 6;
                for (int z = z1 + 1 + k; z <= zf - k; z++) {
                    boolean pan = z == z1 + 1 + k || z == zf - k;
                    if (gable) set(x, y, z, fw(x, y, z));
                    else if (pan && (k == 0 || !roofHole(x, y, z))) set(x, y, z, k == 2 || (x + k) % 3 == 0 && k == 1 ? roof2 : roof);
                }
            }
        }
        chimney(cx + 4, z1 + 1, top + 1, top + 5);
        // Échauguettes aux angles avant
        for (int s : new int[]{-1, 1}) tower(cx + 6 * s, zf, 1.8, G + 8, top + 1, true);
    }

    /** Ruines : tuile manquante (environ 1 sur 8), position fixe. */
    private boolean roofHole(int x, int y, int z) {
        if (!"ruins".equals(theme.id)) return false;
        long h = x * 73856093L ^ y * 19349663L ^ z * 83492791L;
        return Math.floorMod(h, 8) == 0;
    }

    /** Cheminée de 1 × 1 (bas du mur du thème) de y0 à y1, coiffée d'un feu de camp : la fumée monte toute seule. */
    void chimney(int x, int z, int y0, int y1) {
        BlockState low = fr("f_low");
        for (int y = y0; y <= y1; y++) put(x, y, z, low);
        put(x, y1 + 1, z, r("campfire"));
    }

    // ─── Sommet : arène ronde du boss + emplacement du Monolithe ───

    private void summit() {
        int yS = G + floorsCount * FH;
        Floor last = floors.get(floorsCount - 1);
        int cx = cellX(ki(last.stairs)) + CELL / 2, cz = cellZ(kj(last.stairs)) + CELL / 2;   // centrée sur l'escalier
        double R = summitR;
        summitX = cx;
        summitZ = cz;
        summitY = yS;
        int wallH = boss ? 6 : 3;
        int[] fp = footprint(last);
        int rr = (int) R + 3;
        for (int x = cx - rr; x <= cx + rr; x++) {
            for (int z = cz - rr; z <= cz + rr; z++) {
                double d = Math.hypot(x - cx, z - cz);
                if (d > R + 2) continue;
                set(x, yS, z, d < R - 2 ? r("floor") : r("floor2"));
                if (Math.abs(d - 4.5) < 0.6) set(x, yS, z, r("trim"));
                if (boss && Math.abs(d - 10.5) < 0.6) set(x, yS, z, r("trim"));
                if (R + 0.5 < d && d <= R + 2) {
                    for (int y = yS + 1; y < yS + 1 + wallH; y++) set(x, y, z, fw(x, y, z));
                    double ang = Math.toDegrees(Math.atan2(z - cz, x - cx));
                    if (((int) ((ang + 180) / 9)) % 2 == 0) set(x, yS + 1 + wallH, z, fw(x, yS + 1 + wallH, z));
                }
                // Grande arène : dessous en entonnoir (le disque dépasse de la forteresse, il ne flotte pas)
                if (x < fp[0] || x > fp[1] || z < fp[2] || z > fp[3])   // seulement hors de l'emprise des étages (jamais dans les salles)
                    for (int y = yS - 1; y >= yS - 1 - (int) Math.max(0, (R + 2 - d) * 0.6) && y > G; y--) if (empty(x, y, z)) set(x, y, z, r("wall"));
            }
        }
        for (int x = cx - 1; x <= cx + 1; x++) for (int z = cz - 1; z <= cz + 1; z++) set(x, yS, z, r("rune"));
        int nb = boss ? 12 : 8;
        for (int i = 0; i < nb; i++) {   // braseros
            double a = Math.toRadians(i * 360.0 / nb);
            int bx = (int) Math.round(cx + (R - 1.5) * Math.cos(a)), bz = (int) Math.round(cz + (R - 1.5) * Math.sin(a));
            brazier(bx, yS + 1, bz);
        }
        if (boss) {
            // 4 piliers de couverture (3 × 3, rune au sommet) au-delà du 2e anneau, et des bannières de bannières
            for (int i = 0; i < 4; i++) {
                double a = Math.toRadians(45 + i * 90);
                int px = (int) Math.round(cx + 11.3 * Math.cos(a)), pz = (int) Math.round(cz + 11.3 * Math.sin(a));   // hors de la sortie d'escalier
                box(px - 1, yS + 1, pz - 1, px + 1, yS + 7, pz + 1, r("pillar"));
                box(px - 1, yS + 1, pz - 1, px + 1, yS + 1, pz + 1, r("trim"));
                box(px - 1, yS + 8, pz - 1, px + 1, yS + 8, pz + 1, r("trim"));
                set(px, yS + 9, pz, r("campfire"));
                for (int[] d : new int[][]{{-2, 0, -1, 0}, {2, 0, 1, 0}, {0, -2, 0, -1}, {0, 2, 0, 1}})
                    banner(px + d[0], yS + 6, pz + d[1], d[2], d[3]);
            }
        }
    }

    private void brazier(int x, int y, int z) {
        set(x, y, z, r("trim"));
        set(x, y + 1, z, r("campfire"));
    }

    // ─── Escaliers (après tout le reste) ───

    private void stairs(Floor fl) {
        int y0 = G + fl.k * FH;
        Room rm = fl.room(Kind.STAIRS);
        if (rm == null) return;
        // Mur sans porte, ni dans la salle d'escalier ni dans la salle d'arrivée de l'étage du dessus (même cellule) ;
        // à défaut, le moins encombré, avec l'escalier décollé de 2 du mur (on passe derrière pour rejoindre la porte)
        Room up = fl.k + 1 < floors.size() ? floors.get(fl.k + 1).room(Kind.ENTRANCE) : null;
        int[][] dirs = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
        List<Integer> ok = new ArrayList<>();
        int bestR = 0, bestN = 99;
        for (int r = 0; r < 4; r++) {
            int n = (rm.hasDoor(dirs[r][0], dirs[r][1]) ? 1 : 0) + (up != null && up.hasDoor(dirs[r][0], dirs[r][1]) ? 1 : 0);
            if (n == 0) ok.add(r);
            if (n < bestN) { bestN = n; bestR = r; }
        }
        rm.stairRot = ok.isEmpty() ? bestR : ok.get(rng.nextInt(ok.size()));
        rm.stairInset = ok.isEmpty() ? 2 : 0;
        if (lifted(fl.k)) { liftCage(fl, rm); return; }   // 2.4 : le sommet se rejoint par l'ascenseur runique
        // 2.2 — Salle d'escalier sur mesure : elle a été dessinée dans l'éditeur avec l'escalier en orientation 0, décollé de 2 du mur.
        // On tire le variant ici, on reprend ce retrait, et le variant sera tourné comme l'escalier (voir decorate) : ses marches
        // tombent pile sur celles du générateur, au lieu de faire un deuxième escalier mélangé au premier.
        if (!single && picker != null) {
            rm.stairVariant = picker.pick(Kind.STAIRS, rm.sx, rm.sz, theme.id, rng);
            if (rm.stairVariant != null) rm.stairInset = 2;
        }
        for (int s = 0; s < 8; s++) boxL(rm, -4 + s, y0 + 1, -6, -4 + s, y0 + 1 + s, -4, r("floor2"));
        // Trémie : plafond + plancher de l'étage suivant ouverts dès la 2e marche (on saute de marche en marche : il faut ~2,5 blocs
        // au-dessus de chaque marche, sinon la tête bute contre le plafond vers la 3e marche)
        boxL(rm, -3, y0 + INNER + 1, -6, 5, y0 + FH, -4, null);
        for (int s = 1; s < 8; s++) boxL(rm, -4 + s, y0 + 1, -6, -4 + s, y0 + 1 + s, -4, r("floor2"));
        boxL(rm, 4, y0 + FH, -6, 5, y0 + FH, -4, r("floor2"));   // palier de l'étage suivant
        // Garde-corps autour de la trémie, à l'étage suivant (le côté du palier reste ouvert)
        int yu = y0 + FH + 1;
        for (int u = -3; u <= 3; u++)
            for (int w : new int[]{-7, -3}) fenceL(rm, u, yu, w, true);
        for (int w = -6; w <= -4; w++) fenceL(rm, -4, yu, w, true);
        for (int s = 0; s < 8; s++) fenceL(rm, -4 + s, y0 + 2 + s, -3, false);   // rambarde
        // 2.3.1 : escalier décollé du mur (salle sur mesure) : même rambarde derrière, sinon on montait par ce côté sans ouvrir la grille
        if (rm.stairInset > 0) for (int s = 0; s < 8; s++) fenceL(rm, -4 + s, y0 + 2 + s, -7, false);
        // Grille en barreaux devant la première marche, du sol au plafond : l'escalier reste fermé tant que l'objectif n'est pas rempli
        BlockState bars = Blocks.IRON_BARS.defaultBlockState();
        for (int w = -6; w <= -4; w++)
            for (int y = y0 + 1; y <= y0 + INNER; y++) {
                int[] p = rm.stairXZ(-5, w);
                set(p[0], y, p[1], bars);
                connectables.add(new int[]{p[0], y, p[1]});
                fl.lock.add(new int[]{p[0], y, p[1]});
            }
    }

    /** 2.4 — Ascenseur runique vers le sommet : {x, z du centre du plateau, y du sol de la salle, y du sol de l'arène}, ou null (salle seule). */
    public int[] lift;

    /** Le dernier étage n'a pas d'escalier : sa salle d'escalier accueille l'ascenseur. */
    private boolean lifted(int k) { return !single && k == floors.size() - 1; }

    /** Case de la cage de l'ascenseur (plateau et poteaux) : aucun monstre ni coffre n'y apparaît. */
    public boolean inLift(int x, int y, int z) {
        return lift != null && y > lift[2] && y <= lift[3] && Math.abs(x - lift[0]) <= 2 && Math.abs(z - lift[1]) <= 2;
    }

    /**
     * 2.4 — Cage de l'ascenseur (repère d'escalier) : plateau de runes 3 × 3, quatre poteaux, barreaux sur les côtés, grille devant
     * (le verrou de l'étage) et puits de 3 × 3 dans le plafond. Le sol de l'arène ferme le puits ; {@code ConquestLift} l'ouvre au passage.
     */
    private void liftCage(Floor fl, Room rm) {
        int y0 = rm.y0, yS = y0 + FH;
        BlockState bars = Blocks.IRON_BARS.defaultBlockState(), post = inPillar(), trim = r("trim"), rune = r("rune");
        int[] c = rm.stairXZ(0, -5);
        lift = new int[]{c[0], c[1], y0, yS};
        boxL(rm, -2, y0, -7 + (rm.stairInset > 0 ? 0 : 1), 2, y0, -3, r("floor2"));
        for (int y : new int[]{y0, yS})   // même motif en bas et en haut : on reconnaît le plateau dans l'arène
            for (int u = -1; u <= 1; u++) for (int w = -6; w <= -4; w++) boxL(rm, u, y, w, u, y, w, u == 0 || w == -5 ? rune : trim);
        boxL(rm, -2, y0 + INNER + 1, -6, 2, y0 + INNER + 1, -3, trim);
        boxL(rm, -1, y0 + 1, -6, 1, y0 + INNER + 1, -4, null);
        for (int u : new int[]{-2, 2}) {
            for (int w : new int[]{-6, -3}) {
                boxL(rm, u, y0 + 1, w, u, y0 + INNER, w, post);
                boxL(rm, u, y0 + 1, w, u, y0 + 1, w, trim);
                boxL(rm, u, y0 + INNER, w, u, y0 + INNER, w, trim);
            }
            for (int w = -5; w <= -4; w++) for (int y = y0 + 1; y <= y0 + INNER; y++) barL(rm, u, y, w, bars, null);
        }
        for (int u = -1; u <= 1; u++) {
            boxL(rm, u, y0 + INNER, -3, u, y0 + INNER, -3, trim);   // linteau au-dessus de la grille
            for (int y = y0 + 1; y < y0 + INNER; y++) barL(rm, u, y, -3, bars, fl);
            for (int y = y0 + 1; y <= y0 + INNER; y++) {   // fond : colonne de runes dans le mur, ou barreaux s'il y a un passage derrière
                if (rm.stairInset > 0) barL(rm, u, y, -7, bars, null);
                else boxL(rm, u, y, -7, u, y, -7, u != 0 ? post : y == y0 + 2 || y == y0 + 4 ? rune : trim);
            }
        }
    }

    /** Barreau en repère d'escalier ; {@code lock} : il fait partie du verrou de l'étage. */
    private void barL(Room rm, int u, int y, int w, BlockState bars, Floor lock) {
        int[] p = rm.stairXZ(u, w);
        set(p[0], y, p[1], bars);
        connectables.add(new int[]{p[0], y, p[1]});
        if (lock != null) lock.lock.add(new int[]{p[0], y, p[1]});
    }

    /** Pavé en repère d'escalier (voir {@link Room#stairXZ}). */
    private void boxL(Room rm, int u0, int y0, int w0, int u1, int y1, int w1, BlockState s) {
        for (int u = u0; u <= u1; u++)
            for (int w = w0; w <= w1; w++) {
                int[] p = rm.stairXZ(u, w);
                box(p[0], y0, p[1], p[0], y1, p[1], s);
            }
    }

    /** Barrière en repère d'escalier ; {@code onlyOnFloor} : seulement sur une case vide posée sur du plein. */
    private void fenceL(Room rm, int u, int y, int w, boolean onlyOnFloor) {
        int[] p = rm.stairXZ(u, w);
        if (onlyOnFloor && !(empty(p[0], y, p[1]) && !empty(p[0], y - 1, p[1]))) return;
        set(p[0], y, p[1], r("fence"));
        connectables.add(new int[]{p[0], y, p[1]});
    }

    // ─── Porte d'entrée, chemin, pont ───

    private void gate() {
        Room rm = floors.get(0).room(Kind.ENTRANCE);
        if (rm == null) return;
        int[] fp = footprint(floors.get(0));
        int z1 = fp[3], cx = rm.cx, y0 = G;
        box(cx - 2, y0 + 1, rm.b1() + 1, cx + 2, y0 + 5, z1 + 1, null);   // passage voûté de 5
        box(cx - 1, y0 + 6, rm.b1() + 1, cx + 1, y0 + 6, z1 + 1, null);
        box(cx - 2, y0, rm.b1() + 1, cx + 2, y0, z1 + 1, r("floor2"));
        if (model != null && facadeStyle == null) mountainGate(cx, z1);   // 2.3 : avant-corps habillé (fiche §10.2)
        else if (facadeStyle != null) riftGate(cx, z1);
        else if (facadeTheme == null) {
            for (int x : new int[]{cx - 3, cx + 3}) box(x, G - 1, z1 + 1, x, y0 + 8, z1 + 2, r("pillar"));   // contreforts
            box(cx - 3, y0 + 7, z1 + 1, cx + 3, y0 + 8, z1 + 2, r("trim"));
        }
        BlockState bars = Blocks.IRON_BARS.defaultBlockState();   // herse à moitié levée
        for (int x = cx - 2; x <= cx + 2; x++) { set(x, y0 + 5, z1, bars); connectables.add(new int[]{x, y0 + 5, z1}); }
        for (int x = cx - 1; x <= cx + 1; x++) { set(x, y0 + 6, z1, bars); connectables.add(new int[]{x, y0 + 6, z1}); }
        if (model == null || facadeStyle != null) for (int x : new int[]{cx - 5, cx + 5}) {   // tours de garde crénelées
            tower(x, z1 + 3, 2.6, G - 1, G + 12, false);
            box(x - 2, G + 13, z1 + 1, x + 2, G + 13, z1 + 5, r("floor2"));
            for (int[] ab : new int[][]{{-2, 1}, {2, 1}, {-2, 5}, {2, 5}, {0, 5}}) set(x + ab[0], G + 14, z1 + ab[1], fw(x + ab[0], G + 14, z1 + ab[1]));
        }
        if (model != null && facadeStyle == null) { /* habillage posé par mountainGate */ }
        else if (facadeStyle != null) {   // Faille : une lanterne de chaque côté, suspendue sous le linteau (au-dessus du passage)
            for (int x : new int[]{cx - 2, cx + 2}) if (empty(x, y0 + 6, z1 + 1)) set(x, y0 + 6, z1 + 1, F_LANT);
        } else if (facadeTheme != null) {
            new ThemeFacades(this, facadeTheme, facadeSeed).gate(cx, z1);   // 2.2 : habillage du thème
        } else {
            // Torches sur les contreforts, bannières de part et d'autre de la porte
            attach.add(new Attach(cx - 4, y0 + 3, z1 + 2, theme.wallTorch().setValue(WallTorchBlock.FACING, Direction.WEST), false));
            attach.add(new Attach(cx + 4, y0 + 3, z1 + 2, theme.wallTorch().setValue(WallTorchBlock.FACING, Direction.EAST), false));
            attach.add(new Attach(cx - 2, y0 + 7, z1 + 3, theme.wallBanner().setValue(WallBannerBlock.FACING, Direction.SOUTH), false));
            attach.add(new Attach(cx + 2, y0 + 7, z1 + 3, theme.wallBanner().setValue(WallBannerBlock.FACING, Direction.SOUTH), false));
        }
        // Chemin pavé puis pont de planches au-dessus du vide (rambardes en barrières)
        BlockState path = model != null && mountainRoad != null ? mountainRoad : Blocks.COBBLESTONE.defaultBlockState(), plank = Blocks.SPRUCE_PLANKS.defaultBlockState(),
                log = Blocks.SPRUCE_LOG.defaultBlockState(), fence = Blocks.SPRUCE_FENCE.defaultBlockState();
        for (int zz = z1 + 2; zz < sizeZ - 1; zz++) {
            boolean ground = !empty(cx, G - 1, zz);
            if (ground) box(cx - 2, G - 1, zz, cx + 2, G - 1, zz, path);
            else {
                box(cx - 1, G - 1, zz, cx + 1, G - 1, zz, plank);
                for (int x : new int[]{cx - 2, cx + 2}) {
                    set(x, G - 1, zz, log);
                    set(x, G, zz, fence);
                    connectables.add(new int[]{x, G, zz});
                    if (zz % 4 == 0) { set(x, G + 1, zz, fence); connectables.add(new int[]{x, G + 1, zz}); }
                }
                // 2.3 — Décor discret : une lanterne sur un poteau tous les 8 (en quinconce), une bannière du thème
                // qui pend sous le bord du tablier tous les 16 (côté opposé à la lanterne voisine)
                if (zz % 8 == 0) {
                    int x = (zz / 8) % 2 == 0 ? cx - 2 : cx + 2;
                    set(x, G + 2, zz, Blocks.LANTERN.defaultBlockState());
                }
                if (Math.floorMod(zz, 16) == 4) {
                    boolean east = (zz / 16) % 2 == 0;
                    int x = east ? cx + 3 : cx - 3;
                    if (empty(x, G - 1, zz) && empty(x, G - 2, zz))
                        attach.add(new Attach(x, G - 1, zz, theme.wallBanner().setValue(WallBannerBlock.FACING, east ? Direction.EAST : Direction.WEST), false));
                }
            }
        }
        bridgeX = cx;
        bridgeY = G;
        bridgeZ = sizeZ - 2;
    }

    // ─── Décoration des salles ───

    /** Emplacements le long des murs, hors portes : {x, z, nx, nz} = case intérieure contre le mur + direction vers la salle. */
    private List<int[]> wallSpots(Room rm, int step) {
        List<int[]> out = new ArrayList<>();
        int a0 = rm.a0(), a1 = rm.a1(), b0 = rm.b0(), b1 = rm.b1();
        for (int x = a0 + 2; x < a1 - 1; x += step) {
            if (!(rm.hasDoor(0, -1) && Math.abs(x - rm.cx) <= 2)) out.add(new int[]{x, b0, 0, 1});
            if (!(rm.hasDoor(0, 1) && Math.abs(x - rm.cx) <= 2)) out.add(new int[]{x, b1, 0, -1});
        }
        for (int z = b0 + 2; z < b1 - 1; z += step) {
            if (!(rm.hasDoor(-1, 0) && Math.abs(z - rm.cz) <= 2)) out.add(new int[]{a0, z, 1, 0});
            if (!(rm.hasDoor(1, 0) && Math.abs(z - rm.cz) <= 2)) out.add(new int[]{a1, z, -1, 0});
        }
        return out;
    }

    private static Direction dir(int nx, int nz) {
        return nx > 0 ? Direction.EAST : nx < 0 ? Direction.WEST : nz > 0 ? Direction.SOUTH : Direction.NORTH;
    }

    private void torch(int x, int y, int z, int nx, int nz) {
        if (!empty(x, y, z)) return;   // jamais par-dessus une marche ou un meuble
        attach.add(new Attach(x, y, z, theme.wallTorch().setValue(WallTorchBlock.FACING, dir(nx, nz)), false));
    }

    private void banner(int x, int y, int z, int nx, int nz) {
        if (!empty(x, y, z)) return;   // jamais par-dessus une marche ou un meuble
        attach.add(new Attach(x, y, z, theme.wallBanner().setValue(WallBannerBlock.FACING, dir(nx, nz)), false));
    }

    private void chest(int x, int y, int z, Direction facing) {
        attach.add(new Attach(x, y, z, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, facing), false));
        chests.add(new int[]{x, y, z});
    }

    private void carpetLine(int x0, int z0, int x1, int z1, int y) {   // tapis posé SUR le sol
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) if (empty(x, y, z)) set(x, y, z, r("carpet"));
    }

    /** Pilier et bloc fissuré du décor des salles, accordés aux murs intérieurs. */
    BlockState inPillar() { return inlaid() ? ir("i_pil") : r("pillar"); }

    /** Bloc des murs fissurés posés dans cette forteresse (celui que les charges de brèche font sauter). */
    public BlockState crack() { return inCrack(); }

    BlockState inCrack() { return inlaid() ? ir("i_crack") : r("cracked"); }

    BlockState inWall() { return inlaid() ? ir("i_mid") : r("wall"); }

    private void decorate(Room rm) {
        int y0 = rm.y0, a0 = rm.a0(), a1 = rm.a1(), b0 = rm.b0(), b1 = rm.b1(), cx = rm.cx, cz = rm.cz;
        Kind kd = rm.kind;
        List<int[]> spots = wallSpots(rm, 6);
        Collections.shuffle(spots, rng);
        int half = Math.max(2, spots.size() - 2);   // 2.2 : plus de lumière (avant : la moitié)
        if (kd != Kind.SECRET) for (int i = 0; i < Math.min(half, spots.size()); i++) torch(spots.get(i)[0], y0 + 3, spots.get(i)[1], spots.get(i)[2], spots.get(i)[3]);
        if (kd == Kind.COMBAT || kd == Kind.GALLERY || kd == Kind.ENTRANCE || kd == Kind.ELITE || kd == Kind.ALTAR || kd == Kind.CHEST || kd == Kind.STAIRS)
            for (int i = half; i < Math.min(half + 2, spots.size()); i++) banner(spots.get(i)[0], y0 + 4, spots.get(i)[1], spots.get(i)[2], spots.get(i)[3]);
        if ((kd == Kind.COMBAT || kd == Kind.ENTRANCE) && rm.sx == 17) {   // piliers + tapis + mezzanine
            for (int dx : new int[]{-4, 4})
                for (int dz : new int[]{-4, 4}) {
                    int px = cx + dx - (dx < 0 ? 1 : 0), pz = cz + dz - (dz < 0 ? 1 : 0);
                    box(px, y0 + 1, pz, px + 1, y0 + INNER, pz + 1, inPillar());
                    box(px, y0 + 1, pz, px + 1, y0 + 1, pz + 1, r("trim"));
                }
            if (rng.nextDouble() < 0.6) carpetLine(cx - 1, b0 + 1, cx + 1, b1 - 1, y0 + 1);
            if (rng.nextDouble() < 0.5) {
                box(a0, y0 + 4, b0, a1, y0 + 4, b0 + 2, r("wood"));
                for (int x = a0; x <= a1; x += 2) { set(x, y0 + 5, b0 + 2, r("fence")); connectables.add(new int[]{x, y0 + 5, b0 + 2}); }
            }
        }
        if (kd == Kind.GALLERY) {
            if (rm.sx > rm.sz) {
                for (int dx = -8; dx <= 8; dx += 4) for (int dz : new int[]{-3, 3}) box(cx + dx, y0 + 1, cz + dz, cx + dx, y0 + INNER, cz + dz, inPillar());
                carpetLine(a0 + 1, cz - 1, a1 - 1, cz + 1, y0 + 1);
            } else {
                for (int dz = -8; dz <= 8; dz += 4) for (int dx : new int[]{-3, 3}) box(cx + dx, y0 + 1, cz + dz, cx + dx, y0 + INNER, cz + dz, inPillar());
                carpetLine(cx - 1, b0 + 1, cx + 1, b1 - 1, y0 + 1);
            }
        }
        if (kd == Kind.COMBAT || kd == Kind.GALLERY || kd == Kind.SECRET || kd == Kind.CHEST) {   // tonneaux, caisses, gravats
            List<int[]> corners = new ArrayList<>(List.of(new int[]{a0, b0}, new int[]{a1, b0}, new int[]{a0, b1}, new int[]{a1, b1}));
            Collections.shuffle(corners, rng);
            int nc = 1 + rng.nextInt(3);
            for (int i = 0; i < nc; i++) {
                int x = corners.get(i)[0], z = corners.get(i)[1];
                BlockState m = rng.nextBoolean() ? Blocks.BARREL.defaultBlockState() : Blocks.STRIPPED_SPRUCE_WOOD.defaultBlockState();
                set(x, y0 + 1, z, m);
                if (rng.nextDouble() < 0.5) set(x + (x == a0 ? 1 : -1), y0 + 1, z, m);
                if (rng.nextDouble() < 0.4) set(x, y0 + 2, z, m);
            }
            int nr = rng.nextInt(4);
            for (int i = 0; i < nr; i++) {
                int x = a0 + rng.nextInt(a1 - a0 + 1), z = rng.nextBoolean() ? b0 : b1;
                if (Math.abs(x - cx) > 2 && empty(x, y0 + 1, z)) set(x, y0 + 1, z, r("wall2"));   // jamais devant une porte
            }
        }
        if (kd == Kind.COMBAT || kd == Kind.GALLERY || kd == Kind.SECRET || kd == Kind.CHEST || kd == Kind.PRISONER) {   // toiles et chaînes
            for (int[] c : new int[][]{{a0, b0}, {a1, b0}, {a0, b1}, {a1, b1}})
                if (rng.nextDouble() < (kd == Kind.SECRET ? 0.9 : 0.4) && empty(c[0], y0 + INNER, c[1])) set(c[0], y0 + INNER, c[1], Blocks.COBWEB.defaultBlockState());
            if (rm.sx >= 13 && kd != Kind.SECRET) {
                for (int i = 0; i < 2; i++) {
                    int x = a0 + 2 + rng.nextInt(Math.max(1, a1 - a0 - 3)), z = b0 + 2 + rng.nextInt(Math.max(1, b1 - b0 - 3));
                    for (int y = y0 + 4; y <= y0 + INNER; y++) if (empty(x, y, z)) set(x, y, z, Blocks.CHAIN.defaultBlockState());
                }
            }
        }
        if (kd == Kind.ENTRANCE && rm.k == 0) { brazier(cx - 4, y0 + 1, cz - 4); brazier(cx + 4, y0 + 1, cz - 4); }
        if (kd == Kind.CHEST) {
            box(cx - 1, y0 + 1, cz - 1, cx + 1, y0 + 1, cz + 1, r("trim"));
            chest(cx, y0 + 2, cz, Direction.SOUTH);
            for (int[] g : new int[][]{{cx - 2, cz + 1}, {cx + 2, cz - 1}, {cx + 1, cz + 2}})
                if (empty(g[0], y0 + 1, g[1])) set(g[0], y0 + 1, g[1], Blocks.LIGHT_WEIGHTED_PRESSURE_PLATE.defaultBlockState());
        }
        if (kd == Kind.CHEST) {   // salle du trésor : bougies sur le socle, tapis autour, jarres, piles de lingots… factices
            for (int[] d : new int[][]{{-1, -1}, {1, -1}, {-1, 1}, {1, 1}}) if (empty(cx + d[0], y0 + 2, cz + d[1])) set(cx + d[0], y0 + 2, cz + d[1], candles());
            for (int x = cx - 2; x <= cx + 2; x++)
                for (int z = cz - 2; z <= cz + 2; z++)
                    if ((Math.abs(x - cx) == 2 || Math.abs(z - cz) == 2) && free2(x, y0 + 1, z)) set(x, y0 + 1, z, r("carpet"));
            for (int[] d : new int[][]{{-3, -3}, {3, -3}, {-3, 3}, {3, 3}}) {
                int x = cx + d[0], z = cz + d[1];
                if (!free2(x, y0 + 1, z)) continue;
                double roll = rng.nextDouble();
                if (roll < 0.45) set(x, y0 + 1, z, Blocks.DECORATED_POT.defaultBlockState());
                else if (roll < 0.75) { set(x, y0 + 1, z, inPillar()); set(x, y0 + 2, z, (r("torch").is(Blocks.SOUL_TORCH) ? Blocks.SOUL_LANTERN : Blocks.LANTERN).defaultBlockState()); }
                else { set(x, y0 + 1, z, Blocks.BARREL.defaultBlockState()); set(x, y0 + 2, z, candles()); }
            }
            for (int[] c : new int[][]{{a0, b0}, {a1, b0}, {a0, b1}, {a1, b1}})   // toiles en hauteur
                if (rng.nextDouble() < 0.5 && empty(c[0], y0 + INNER, c[1])) set(c[0], y0 + INNER, c[1], Blocks.COBWEB.defaultBlockState());
        }
        if (kd == Kind.ENTRANCE || kd == Kind.STAIRS) {   // salles de passage : rosace de tapis au centre, braseros contre un mur libre
            for (int dx = -2; dx <= 2; dx++)
                for (int dz = -2; dz <= 2; dz++)
                    if (Math.abs(dx) + Math.abs(dz) <= 2 && free2(cx + dx, y0 + 1, cz + dz)) set(cx + dx, y0 + 1, cz + dz, r("carpet"));
            if (!(kd == Kind.ENTRANCE && rm.k == 0))
                for (int[] p : new int[][]{{cx - 4, cz + 4}, {cx + 4, cz + 4}, {cx - 4, cz - 4}, {cx + 4, cz - 4}})
                    if (free2(p[0], y0 + 1, p[1]) && free2(p[0], y0 + 2, p[1]) && rng.nextDouble() < 0.6) brazier(p[0], y0 + 1, p[1]);
        }
        if (kd == Kind.SECRET) {
            chest(cx, y0 + 1, cz, Direction.SOUTH);
            set(cx - 2, y0 + 1, cz, Blocks.LIGHT_WEIGHTED_PRESSURE_PLATE.defaultBlockState());
        }
        if (kd == Kind.ALTAR) {   // Tenir l'autel : estrade à 2 niveaux, autel à rune, 4 braseros
            box(cx - 3, y0 + 1, cz - 3, cx + 3, y0 + 1, cz + 3, r("floor2"));
            box(cx - 2, y0 + 2, cz - 2, cx + 2, y0 + 2, cz + 2, r("floor"));
            set(cx, y0 + 3, cz, inPillar());
            set(cx, y0 + 4, cz, r("rune"));
            for (int[] d : new int[][]{{-3, -3}, {3, -3}, {-3, 3}, {3, 3}}) brazier(cx + d[0], y0 + 2, cz + d[1]);
        }
        if (kd == Kind.PRISONER) {   // cage en barreaux, chaînes (le captif apparaît avec l'objectif)
            box(cx - 2, y0, cz - 2, cx + 2, y0, cz + 2, r("floor2"));
            BlockState bars = Blocks.IRON_BARS.defaultBlockState();
            for (int i = -2; i <= 2; i++)
                for (int y = y0 + 1; y <= y0 + 3; y++)
                    for (int[] p : new int[][]{{cx + i, cz - 2}, {cx + i, cz + 2}, {cx - 2, cz + i}, {cx + 2, cz + i}}) {
                        set(p[0], y, p[1], bars);
                        connectables.add(new int[]{p[0], y, p[1]});
                    }
            box(cx - 2, y0 + 4, cz - 2, cx + 2, y0 + 4, cz + 2, r("trim"));
            for (int y = y0 + 5; y <= y0 + INNER; y++) set(cx, y, cz, Blocks.CHAIN.defaultBlockState());
        }
        if (kd == Kind.ELITE) {   // arène : cercle au sol, 4 piliers à braises, rune rouge au centre
            for (int x = a0; x <= a1; x++)
                for (int z = b0; z <= b1; z++) {
                    double d = Math.hypot(x - cx, z - cz);
                    if (Math.abs(d - 6) < 0.7) set(x, y0, z, r("trim"));
                    else if (d < 1.6) set(x, y0, z, Blocks.REDSTONE_BLOCK.defaultBlockState());
                }
            for (int[] d : new int[][]{{-6, 0}, {6, 0}, {0, -6}, {0, 6}}) {
                box(cx + d[0], y0 + 1, cz + d[1], cx + d[0], y0 + 3, cz + d[1], inPillar());
                set(cx + d[0], y0 + 4, cz + d[1], r("campfire"));
            }
        }
        if (kd == Kind.TRAP) {
            // 2.2 — Salle piégée : estrade au centre (l'objectif), entourée d'une douve de lave qu'on franchit en sautant sur 4 pierres de gué
            // qui cèdent sous les pieds (elles se reforment) ; lanceurs sur les murs latéraux (jamais dans un passage de porte), plaques, pilier effondré
            for (int dx = -4; dx <= 4; dx++)
                for (int dz = -4; dz <= 4; dz++) {
                    int d = Math.max(Math.abs(dx), Math.abs(dz));
                    if (d < 2) continue;
                    boolean stone = d == 3 && (dx == 0 || dz == 0);   // pierre de gué au milieu de la douve, sur les 4 axes
                    if (stone) {
                        set(cx + dx, y0, cz + dz, inCrack());
                        trapTiles.add(new int[]{cx + dx, y0, cz + dz});
                    } else {
                        set(cx + dx, y0, cz + dz, Blocks.LAVA.defaultBlockState());
                    }
                    set(cx + dx, y0 - 1, cz + dz, Blocks.MAGMA_BLOCK.defaultBlockState());   // fond plein : plafond de l'étage du dessous
                }
            box(cx - 1, y0, cz - 1, cx + 1, y0 + 1, cz + 1, r("floor2"));   // estrade surélevée (on y saute depuis une pierre de gué)
            set(cx, y0 + 1, cz, r("rune"));
            int[] sides = {-1, 1};
            for (int sdir : sides) {
                int wx = sdir < 0 ? a0 - 1 : a1 + 1;
                boolean door = rm.hasDoor(sdir, 0);
                for (int z = b0 + 1; z < b1; z += 3) {
                    if (door && Math.abs(z - cz) <= 2) continue;   // pas de lanceur dans le passage d'une porte
                    attach.add(new Attach(wx, y0 + 2, z, Blocks.DISPENSER.defaultBlockState().setValue(DispenserBlock.FACING, sdir < 0 ? Direction.EAST : Direction.WEST), false));
                    dispensers.add(new int[]{wx, y0 + 2, z});
                }
            }
            for (int i = 0; i < 6; i++) {   // plaques sur la couronne extérieure (jamais sur la douve ni l'estrade)
                int x = a0 + 1 + rng.nextInt(Math.max(1, a1 - a0 - 1)), z = b0 + 1 + rng.nextInt(Math.max(1, b1 - b0 - 1));
                if (Math.max(Math.abs(x - cx), Math.abs(z - cz)) <= 5) continue;
                if (empty(x, y0 + 1, z)) set(x, y0 + 1, z, Blocks.STONE_PRESSURE_PLATE.defaultBlockState());
            }
            box(a0 + 2, y0 + 1, b1 - 2, a0 + 7, y0 + 1, b1 - 2, inPillar());   // pilier effondré
            set(a0 + 8, y0 + 1, b1 - 3, r("wall2"));
        }
        utilityRoom(rm);
        lights(rm);
        furnish(rm);
        dryHearths(rm);
        Placement pl = single ? preset
                : kd == Kind.STAIRS ? (rm.stairVariant == null ? null : new Placement(rm.stairVariant.variant(), rm.stairRot))   // 2.2 : aligné sur l'escalier
                : picker != null ? picker.pick(kd, rm.sx, rm.sz, theme.id, rng) : null;
        if (rm.kind == Kind.CHAPEL_GRACE || rm.kind == Kind.CHAPEL_TAINT) new SanctumDecor(this, rm).build(pl == null);   // 2.4
        if (pl != null) applyVariant(rm, pl);
        else if (living) RoomKits.apply(this, rm, new Random(facadeSeed ^ 0x7001E5L ^ ((long) rm.cx * 73856093L) ^ ((long) rm.cz * 19349663L) ^ rm.y0));   // 2.3 : rôle de la salle
        if (pl == null) dryHearths(rm);
    }

    /** Case (x, z) de la salle pour la case (vx, vz) du variant tourné de {@code rot} quarts de tour (sens horaire). */
    private static int[] variantXZ(Room rm, int vx, int vz, int rot) {
        return switch (rot & 3) {
            case 1 -> new int[]{rm.a1() - vz, rm.b0() + vx};
            case 2 -> new int[]{rm.a1() - vx, rm.b1() - vz};
            case 3 -> new int[]{rm.a0() + vz, rm.b1() - vx};
            default -> new int[]{rm.a0() + vx, rm.b0() + vz};
        };
    }

    /**
     * Case gardée telle que le générateur l'a faite : passages des portes (5 de large, 3 de profondeur), escalier et sa trémie,
     * blocs du mod (statuettes, Forge, établis, tonneau de lapis), cage du prisonnier, colonne de l'autel, coffre du trésor,
     * sol de la salle piégée (lave et dalles qui cèdent).
     */
    private boolean keepCell(Room rm, int x, int y, int z) {
        int y0 = rm.y0;
        // Passages des portes : seulement sur la hauteur du passage (sol + 4 + linteau), pas le plafond (lumières retirables)
        if (y <= y0 + 5) for (int[] d : rm.doors) {
            if (d[0] == 0 && Math.abs(x - rm.cx) <= 2 && (d[1] < 0 ? z - rm.b0() : rm.b1() - z) <= 2) return true;
            if (d[1] == 0 && Math.abs(z - rm.cz) <= 2 && (d[0] < 0 ? x - rm.a0() : rm.a1() - x) <= 2) return true;
        }
        if (stairZone(x, y, z)) return true;
        for (int[] u : utilities) if (u[0] == x && u[2] == z && (u[1] == y || u[1] - 1 == y)) return true;
        for (int[] c : chests) if (c[0] == x && c[2] == z && (c[1] == y || c[1] - 1 == y)) return true;
        return switch (rm.kind) {
            case PRISONER -> Math.abs(x - rm.cx) <= 2 && Math.abs(z - rm.cz) <= 2;
            case ALTAR -> x == rm.cx && z == rm.cz;
            case TRAP -> y == y0 || (Math.abs(x - rm.cx) <= 1 && Math.abs(z - rm.cz) <= 1);
            default -> false;
        };
    }

    /** Remplace le décor généré de la salle par le variant (les cases gardées restent celles du générateur). */
    /** Un feu ne brûle jamais sur la neige ou la glace : foyer de pierre dessous. */
    private void dryHearths(Room rm) {
        for (int x = rm.a0(); x <= rm.a1(); x++)
            for (int z = rm.b0(); z <= rm.b1(); z++)
                for (int y = rm.y0 + 1; y <= rm.y0 + 3; y++) {
                    BlockState s = get(x, y, z), u = get(x, y - 1, z);
                    if (s != null && u != null && s.getBlock() instanceof net.minecraft.world.level.block.CampfireBlock && cold(u)) set(x, y - 1, z, ir("i_low"));
                }
    }

    static boolean cold(BlockState s) { return s.is(Blocks.ICE) || s.is(Blocks.PACKED_ICE) || s.is(Blocks.BLUE_ICE) || s.is(Blocks.SNOW_BLOCK) || s.is(Blocks.SNOW); }

    private void applyVariant(Room rm, Placement pl) {
        RoomVariant v = pl.variant();
        int rot = pl.rot() & 3;
        int y0 = rm.y0, a0 = rm.a0(), a1 = rm.a1(), b0 = rm.b0(), b1 = rm.b1();
        boolean swap = (rot & 1) == 1;
        if ((swap ? v.sz : v.sx) != rm.sx || (swap ? v.sx : v.sz) != rm.sz) return;   // taille différente : on garde le décor généré
        // Copie de la salle : si le variant coupe un passage, on remet tout comme avant
        // (salle + murs + plafond)
        int bx = rm.sx + 2, bh = RoomVariant.H + 1, bz = rm.sz + 2;
        BlockState[] before = new BlockState[bx * bh * bz];
        for (int x = a0 - 1; x <= a1 + 1; x++) for (int y = 0; y < bh; y++) for (int z = b0 - 1; z <= b1 + 1; z++)
            before[((x - a0 + 1) * bh + y) * bz + (z - b0 + 1)] = get(x, y0 + y, z);
        // Liquides d'origine (niches de lave du Nether, bassins) : leurs voisines restent telles quelles, sinon ils s'échapperaient
        Set<Long> fluid = new HashSet<>();
        for (int x = a0 - 2; x <= a1 + 2; x++) for (int y = y0 - 1; y <= y0 + bh; y++) for (int z = b0 - 2; z <= b1 + 2; z++) {
            BlockState f = get(x, y, z);
            if (f != null && (f.is(Blocks.LAVA) || f.is(Blocks.WATER) || !f.getFluidState().isEmpty())) fluid.add(BlockPos.asLong(x, y, z));
        }
        List<Attach> attachBefore = new ArrayList<>(attach);
        List<int[]> connBefore = new ArrayList<>(connectables);
        // 2.2 : salle d'enchantement avec un variant : seuls les blocs posés dans le variant comptent (plus d'établis d'Iron's
        // ni de tonneau de lapis ajoutés d'office ; la Forge de guerre et les statuettes restent, elles font le jeu)
        List<int[]> utilBefore = new ArrayList<>(utilities);
        if (rm.kind == Kind.ENCHANT)
            utilities.removeIf(u -> u[0] >= a0 && u[0] <= a1 && u[2] >= b0 && u[2] <= b1 && u[1] >= y0 && u[1] <= y0 + INNER
                    && (u[3] == U_LAPIS || u[3] >= U_IRONS_INSCRIPTION));
        int chestsBefore = chests.size();
        // Torches, bannières, chaînes… posées après coup dans la salle : retirées (hors coffres de mécanique et cases gardées)
        attach.removeIf(a -> a.x() >= a0 && a.x() <= a1 && a.z() >= b0 && a.z() <= b1 && a.y() >= y0 && a.y() <= y0 + INNER
                && !isChest(a) && !keepCell(rm, a.x(), a.y(), a.z()));
        connectables.removeIf(c -> c[0] >= a0 && c[0] <= a1 && c[2] >= b0 && c[2] <= b1 && c[1] >= y0 && c[1] <= y0 + INNER
                && !keepCell(rm, c[0], c[1], c[2]));
        net.minecraft.world.level.block.Rotation rotation = switch (rot) {
            case 1 -> net.minecraft.world.level.block.Rotation.CLOCKWISE_90;
            case 2 -> net.minecraft.world.level.block.Rotation.CLOCKWISE_180;
            case 3 -> net.minecraft.world.level.block.Rotation.COUNTERCLOCKWISE_90;
            default -> net.minecraft.world.level.block.Rotation.NONE;
        };
        List<int[]> lapisBarrels = new ArrayList<>();   // ajoutés après la copie (sinon la case au-dessus serait « gardée »)
        for (int vx = 0; vx < v.sx; vx++)
            for (int vz = 0; vz < v.sz; vz++) {
                int[] p = variantXZ(rm, vx, vz, rot);
                for (int vy = 0; vy < RoomVariant.H; vy++) {
                    int y = y0 + vy;
                    if (keepCell(rm, p[0], y, p[1]) || nearFluid(fluid, p[0], y, p[1])) continue;
                    BlockState s = v.get(vx, vy, vz);
                    if (s != null && rot != 0) s = s.rotate(rotation);
                    set(p[0], y, p[1], s);
                    if (s != null && (s.is(Blocks.CHEST) || s.is(Blocks.TRAPPED_CHEST))) chests.add(new int[]{p[0], y, p[1]});   // coffre du variant : butin
                    // 2.2 : tonneau posé dans un variant de salle d'enchantement = tonneau de lapis (lapis + parchemins d'Iron's)
                    if (s != null && s.is(Blocks.BARREL) && rm.kind == Kind.ENCHANT) lapisBarrels.add(new int[]{p[0], y, p[1], U_LAPIS, 0});
                }
            }
        utilities.addAll(lapisBarrels);
        // Murs et plafond retouchés par le joueur (lumières retirées, bougies, niches…) ; le reste garde les blocs du thème
        for (int i = 0; i < v.borderPos.size(); i++) {
            int[] q = v.borderPos.get(i);
            int[] p = variantXZ(rm, q[0], q[2], rot);
            int y = y0 + q[1];
            if (keepCell(rm, p[0], y, p[1]) || nearFluid(fluid, p[0], y, p[1]) || isDispenserAt(p[0], y, p[1])) continue;
            BlockState s = v.borderState.get(i);
            if (s != null && s.isAir()) s = null;
            if (s != null && rot != 0) s = s.rotate(rotation);
            set(p[0], y, p[1], s);
        }
        if (single || reachable(rm)) return;
        // Variant refusé (portes ou escalier plus reliés) : décor généré remis
        for (int x = a0 - 1; x <= a1 + 1; x++) for (int y = 0; y < bh; y++) for (int z = b0 - 1; z <= b1 + 1; z++)
            set(x, y0 + y, z, before[((x - a0 + 1) * bh + y) * bz + (z - b0 + 1)]);
        attach.clear();
        attach.addAll(attachBefore);
        connectables.clear();
        connectables.addAll(connBefore);
        utilities.clear();
        utilities.addAll(utilBefore);
        while (chests.size() > chestsBefore) chests.remove(chests.size() - 1);
        rejectedVariants++;
    }

    /** Lave ou eau à côté (une niche du Nether, un bassin) : la case du mur reste telle quelle, sinon le liquide s'échapperait. */
    private static boolean nearFluid(Set<Long> fluid, int x, int y, int z) {
        if (fluid.isEmpty()) return false;
        if (fluid.contains(BlockPos.asLong(x, y, z))) return true;
        for (int[] d : new int[][]{{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}})
            if (fluid.contains(BlockPos.asLong(x + d[0], y + d[1], z + d[2]))) return true;
        return false;
    }

    private boolean isDispenserAt(int x, int y, int z) {
        for (int[] d : dispensers) if (d[0] == x && d[1] == y && d[2] == z) return true;
        return false;
    }

    /** Variants refusés pendant la génération (ils bloquaient un passage). */
    public int rejectedVariants;

    /** Case où l'on peut marcher : sol présent (pas de lave ni d'eau), 2 cases libres au-dessus (tapis, plaques, neige, toiles tolérés). */
    private boolean walkable(int x, int y0, int z) {
        BlockState f = get(x, y0, z);
        if (f == null || !f.getFluidState().isEmpty()) return false;
        for (int y = y0 + 1; y <= y0 + 2; y++) {
            BlockState s = get(x, y, z);
            if (s == null) continue;
            String id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
            // Liste explicite des blocs qu'on traverse (le reste bloque : un variant douteux est refusé plutôt que de risquer un passage bouché)
            if (id.endsWith("carpet") || id.equals("snow") || id.endsWith("pressure_plate") || id.equals("cobweb") || id.equals("chain")
                    || id.contains("torch") || id.endsWith("_button") || id.contains("rail") || id.endsWith("_sign") || id.equals("lever")
                    || id.equals("light") || id.equals("structure_void") || id.endsWith("_banner")) continue;
            return false;
        }
        return true;
    }

    /** Toutes les portes de la salle (et le pied / le haut de l'escalier) restent reliées à pied ? */
    private boolean reachable(Room rm) {
        List<int[]> targets = new ArrayList<>();
        for (int[] d : rm.doors) targets.add(new int[]{d[0] > 0 ? rm.a1() : d[0] < 0 ? rm.a0() : rm.cx, d[1] > 0 ? rm.b1() : d[1] < 0 ? rm.b0() : rm.cz});
        if (rm.kind == Kind.STAIRS) targets.add(lifted(rm.k) ? rm.stairXZ(0, -2) : rm.stairXZ(-6, -5));
        if (rm.kind == Kind.ENTRANCE && rm.k > 0) {
            Room lo = floors.get(rm.k - 1).room(Kind.STAIRS);
            if (lo != null) targets.add(lo.stairXZ(5, -5));
        }
        if (targets.size() < 2) return targets.isEmpty() || walkable(targets.get(0)[0], rm.y0, targets.get(0)[1]);
        Set<Long> seen = new HashSet<>();
        java.util.ArrayDeque<int[]> q = new java.util.ArrayDeque<>();
        int[] s = targets.get(0);
        if (!walkable(s[0], rm.y0, s[1])) return false;
        q.add(s);
        seen.add(key(s[0], s[1]));
        while (!q.isEmpty()) {
            int[] c = q.poll();
            for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                int x = c[0] + d[0], z = c[1] + d[1];
                if (x < rm.a0() || x > rm.a1() || z < rm.b0() || z > rm.b1()) continue;
                if (seen.contains(key(x, z)) || !walkable(x, rm.y0, z)) continue;
                seen.add(key(x, z));
                q.add(new int[]{x, z});
            }
        }
        for (int[] t : targets) if (!seen.contains(key(t[0], t[1]))) return false;
        return true;
    }

    private static boolean isChest(Attach a) { return a.state().is(Blocks.CHEST) || a.state().is(Blocks.TRAPPED_CHEST); }

    // ─── Lumière (2.2) ───

    /**
     * Plafond : un bloc lumineux du thème (rôle « rune » : lanterne marine, champilumière, grenouillumière…) incrusté tous les 4 blocs.
     * Nether : feux sur netherrack dans les coins, niches de lave derrière des barreaux (seulement si la lave est enfermée de tous côtés).
     */
    private void lights(Room rm) {
        if (rm.kind == Kind.SECRET) {   // pénombre : quelques bougies dans les coins, faible lueur
            int[][] cs = {{rm.a0(), rm.b0()}, {rm.a1(), rm.b0()}, {rm.a0(), rm.b1()}, {rm.a1(), rm.b1()}, {rm.a0() + 1, rm.b0()}, {rm.a1(), rm.b1() - 1}};
            int lit = 0;
            for (int[] c : cs) {
                if (lit >= 3 || !free2(c[0], rm.y0 + 1, c[1]) || rng.nextInt(3) == 0) continue;
                set(c[0], rm.y0 + 1, c[1], Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 1 + rng.nextInt(2)).setValue(CandleBlock.LIT, true));
                lit++;
            }
            return;
        }
        int y0 = rm.y0, yc = y0 + INNER + 1;
        BlockState glow = r("rune");
        for (int x = rm.a0() + 2; x <= rm.a1() - 2; x += 4)
            for (int z = rm.b0() + 2; z <= rm.b1() - 2; z += 4)
                if (!empty(x, yc, z) && empty(x, yc - 1, z)) set(x, yc, z, glow);
        if (!theme.id.equals("nether")) return;
        // Feux éternels dans les coins (sur netherrack)
        for (int[] c : new int[][]{{rm.a0(), rm.b0()}, {rm.a1(), rm.b0()}, {rm.a0(), rm.b1()}, {rm.a1(), rm.b1()}}) {
            if (rng.nextDouble() > 0.6 || !free2(c[0], y0 + 1, c[1])) continue;
            set(c[0], y0, c[1], Blocks.NETHERRACK.defaultBlockState());
            set(c[0], y0 + 1, c[1], Blocks.FIRE.defaultBlockState());
        }
        // Niches de lave dans les murs, derrière des barreaux
        List<int[]> spots = wallSpots(rm, 5);
        Collections.shuffle(spots, rng);
        int n = 0;
        for (int[] s : spots) {
            if (n >= 2 || rm.kind == Kind.CHAPEL_GRACE || rm.kind == Kind.CHAPEL_TAINT) break;   // chapelles : murs gardés pour les reliefs
            int wx = s[0] - s[2], wz = s[1] - s[3], y = y0 + 2;   // case du mur derrière l'emplacement
            if (empty(wx, y, wz) || !empty(s[0], y, s[1]) || !empty(s[0], y - 1, s[1]) || stairZone(s[0], y0 + 1, s[1])) continue;   // jamais au pied d'un escalier
            int bx = wx - s[2], bz = wz - s[3];
            if (empty(bx, y, bz) || empty(wx, y + 1, wz) || empty(wx, y - 1, wz)
                    || empty(wx + s[3], y, wz + s[2]) || empty(wx - s[3], y, wz - s[2])) continue;   // lave enfermée de tous côtés
            set(wx, y, wz, Blocks.LAVA.defaultBlockState());
            set(s[0], y, s[1], Blocks.IRON_BARS.defaultBlockState());
            connectables.add(new int[]{s[0], y, s[1]});
            n++;
        }
    }

    // ─── Salles utilitaires (2.2) ───

    private void utilityRoom(Room rm) {
        int y0 = rm.y0, cx = rm.cx, cz = rm.cz, y = y0 + 1;
        BlockState soulOrNot = (r("torch").is(Blocks.SOUL_TORCH) ? Blocks.SOUL_LANTERN : Blocks.LANTERN).defaultBlockState();
        switch (rm.kind) {
            case CHAPEL_GRACE, CHAPEL_TAINT -> {
                boolean grace = rm.kind == Kind.CHAPEL_GRACE;
                // Estrade, statuette au centre, bougies, tapis de la couleur du camp, bancs le long des côtés
                box(cx - 2, y0, cz - 2, cx + 2, y0, cz + 2, r("floor2"));
                box(cx - 1, y0, cz - 1, cx + 1, y0, cz + 1, grace ? Blocks.CALCITE.defaultBlockState() : Blocks.CRYING_OBSIDIAN.defaultBlockState());
                utilities.add(new int[]{cx, y, cz, grace ? U_SHRINE_GRACE : U_SHRINE_TAINT, 2});
                BlockState carpet = (grace ? Blocks.YELLOW_CARPET : Blocks.PURPLE_CARPET).defaultBlockState();
                for (int z = cz + 2; z <= rm.b1() - 1; z++) if (free2(cx, y, z)) set(cx, y, z, carpet);
                for (int[] d : new int[][]{{-2, -2}, {2, -2}, {-2, 2}, {2, 2}}) if (free2(cx + d[0], y, cz + d[1])) {
                    set(cx + d[0], y, cz + d[1], inPillar());
                    set(cx + d[0], y + 1, cz + d[1], candles());
                }
                BlockState bench = r("wood");
                for (int z = cz + 1; z <= cz + 4; z += 3)
                    for (int x : new int[]{cx - 4, cx - 3, cx + 3, cx + 4}) if (free2(x, y, z)) set(x, y, z, bench);
                if (!grace) for (int[] d : new int[][]{{-4, -4}, {4, -4}}) if (free2(cx + d[0], y, cz + d[1])) set(cx + d[0], y, cz + d[1], Blocks.SOUL_CAMPFIRE.defaultBlockState());
                if (grace) for (int[] d : new int[][]{{-4, -4}, {4, -4}}) if (free2(cx + d[0], y, cz + d[1])) { set(cx + d[0], y, cz + d[1], inPillar()); set(cx + d[0], y + 1, cz + d[1], soulOrNot); }
            }
            case ENCHANT -> {
                // Table au centre, anneau de bibliothèques à 2 cases (ouvert au sud), lutrins, enclume, tonneau de lapis
                set(cx, y, cz, Blocks.ENCHANTING_TABLE.defaultBlockState());
                for (int dx = -2; dx <= 2; dx++)
                    for (int dz = -2; dz <= 2; dz++) {
                        if (Math.max(Math.abs(dx), Math.abs(dz)) != 2) continue;
                        if (dz == 2 && Math.abs(dx) <= 1) continue;   // entrée de l'anneau
                        set(cx + dx, y, cz + dz, Blocks.BOOKSHELF.defaultBlockState());
                        set(cx + dx, y + 1, cz + dz, Blocks.BOOKSHELF.defaultBlockState());
                    }
                for (int[] d : new int[][]{{-4, -4}, {4, -4}}) if (free2(cx + d[0], y, cz + d[1]))
                    set(cx + d[0], y, cz + d[1], Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING, Direction.SOUTH));
                if (free2(cx - 4, y, cz + 4)) set(cx - 4, y, cz + 4, Blocks.ANVIL.defaultBlockState());
                if (free2(cx + 4, y, cz + 4)) { set(cx + 4, y, cz + 4, Blocks.BARREL.defaultBlockState()); utilities.add(new int[]{cx + 4, y, cz + 4, U_LAPIS, 0}); }
                for (int[] d : new int[][]{{-3, 0}, {3, 0}}) if (free2(cx + d[0], y, cz + d[1])) { set(cx + d[0], y, cz + d[1], inPillar()); set(cx + d[0], y + 1, cz + d[1], candles()); }
                // Coin du mage (Iron's Spells, si installé) : table d'inscription, forge à parchemins, enclume arcanique (hors des allées)
                utilities.add(new int[]{cx - 5, y, cz + 2, U_IRONS_INSCRIPTION, 1});
                utilities.add(new int[]{cx + 5, y, cz - 2, U_IRONS_SCROLL_FORGE, 3});
                utilities.add(new int[]{cx + 5, y, cz + 2, U_IRONS_ANVIL, 3});
                utilities.add(new int[]{cx - 5, y, cz - 2, U_IRONS_CAULDRON, 1});   // 2.2 : chaudron d'alchimiste (encre, sorts)
            }
            case WARFORGE -> {
                // Forge au centre sur un socle, enclumes, meule, haut fourneau, chaudron de lave, braseros
                box(cx - 1, y0, cz - 1, cx + 1, y0, cz + 1, Blocks.POLISHED_BLACKSTONE.defaultBlockState());
                utilities.add(new int[]{cx, y, cz, U_WARFORGE, 2});
                for (int[] d : new int[][]{{-2, -2}, {2, -2}}) if (free2(cx + d[0], y, cz + d[1])) set(cx + d[0], y, cz + d[1], Blocks.ANVIL.defaultBlockState());
                if (free2(cx - 4, y, cz - 4)) set(cx - 4, y, cz - 4, Blocks.BLAST_FURNACE.defaultBlockState());
                if (free2(cx + 4, y, cz - 4)) set(cx + 4, y, cz - 4, Blocks.SMITHING_TABLE.defaultBlockState());
                if (free2(cx - 4, y, cz + 4)) set(cx - 4, y, cz + 4, Blocks.GRINDSTONE.defaultBlockState()
                        .setValue(net.minecraft.world.level.block.GrindstoneBlock.FACE, net.minecraft.world.level.block.state.properties.AttachFace.FLOOR));
                if (free2(cx + 4, y, cz + 4)) set(cx + 4, y, cz + 4, Blocks.LAVA_CAULDRON.defaultBlockState());
                for (int[] d : new int[][]{{-2, 2}, {2, 2}}) if (free2(cx + d[0], y, cz + d[1]) && free2(cx + d[0], y + 1, cz + d[1])) brazier(cx + d[0], y, cz + d[1]);
            }
            default -> { }
        }
    }

    // ─── Mobilier (salles moins vides) ───

    /** Case de bord utilisable pour du mobilier : contre un mur (2 rangées), jamais devant le milieu d'un mur (portes, couloirs). */
    private boolean edgeOk(Room rm, int x, int z) {
        boolean nearX = x <= rm.a0() + 1 || x >= rm.a1() - 1, nearZ = z <= rm.b0() + 1 || z >= rm.b1() - 1;
        if (!nearX && !nearZ) return false;
        if (nearZ && Math.abs(x - rm.cx) <= 3) return false;
        if (nearX && Math.abs(z - rm.cz) <= 3) return false;
        return x >= rm.a0() && x <= rm.a1() && z >= rm.b0() && z <= rm.b1();
    }

    /** Case libre sur 2 de haut (on ne bouche ni passage ni décor existant), hors arrivée de l'escalier de l'étage du dessous. */
    private boolean free2(int x, int y, int z) { return empty(x, y, z) && empty(x, y + 1, z) && !stairZone(x, y, z); }

    /** Trémie + marches + palier de l'escalier qui arrive à cet étage (garde 1 case de marge). */
    boolean stairZone(int x, int y, int z) {
        int own = Math.floorDiv(y - 1 - G, FH);
        for (int k : new int[]{own - 1, own}) {
            if (k < 0 || k >= floors.size()) continue;
            Room st = floors.get(k).room(Kind.STAIRS);
            if (st == null) continue;
            boolean lf = lifted(k);   // cage de l'ascenseur : plus étroite que l'escalier
            int u0 = lf ? -3 : k == own ? -6 : -5, u1 = lf ? 3 : 6, w1 = k == own ? -2 : -3;
            for (int u = u0; u <= u1; u++)
                for (int w = -7; w <= w1; w++) {
                    int[] p = st.stairXZ(u, w);
                    if (p[0] == x && p[1] == z) return true;
                }
        }
        return false;
    }

    /**
     * Habille la salle : usure du sol, lanternes suspendues, petits coins meublés le long des murs (armurerie, bibliothèque, réserve,
     * alchimie, ossements, gravats) selon le type de salle. Rien au milieu des murs ni au centre : les passages restent libres.
     */
    private void furnish(Room rm) {
        Kind kd = rm.kind;
        int y0 = rm.y0, a0 = rm.a0(), a1 = rm.a1(), b0 = rm.b0(), b1 = rm.b1(), cx = rm.cx, cz = rm.cz;
        // Usure du sol : quelques dalles du 2e sol + éparpillement selon le thème (neige, mousse)
        BlockState floor = r("floor"), floor2 = r("floor2");
        BlockState scatter = switch (theme.id) {
            case "frost" -> Blocks.SNOW.defaultBlockState();
            case "ruins" -> Blocks.MOSS_CARPET.defaultBlockState();
            default -> null;
        };
        for (int x = a0; x <= a1; x++)
            for (int z = b0; z <= b1; z++) {
                if (floor.equals(get(x, y0, z)) && rng.nextDouble() < 0.10) set(x, y0, z, floor2);
                if (scatter != null && kd != Kind.STAIRS && kd != Kind.TRAP && rng.nextDouble() < 0.06 && free2(x, y0 + 1, z) && !empty(x, y0, z))
                    set(x, y0 + 1, z, scatter);
            }
        // Lanternes suspendues (chaîne + lanterne) dans les salles moyennes et grandes
        boolean soul = r("torch").is(Blocks.SOUL_TORCH);
        BlockState lantern = (soul ? Blocks.SOUL_LANTERN : Blocks.LANTERN).defaultBlockState().setValue(LanternBlock.HANGING, true);
        if (Math.max(rm.sx, rm.sz) >= 13 && kd != Kind.SECRET) {
            List<int[]> spots = new ArrayList<>();
            for (int dx : new int[]{-3, 3}) for (int dz : new int[]{-3, 3}) spots.add(new int[]{cx + dx, cz + dz});
            if (rm.sx > rm.sz) { spots.add(new int[]{cx - 7, cz}); spots.add(new int[]{cx + 7, cz}); }
            if (rm.sz > rm.sx) { spots.add(new int[]{cx, cz - 7}); spots.add(new int[]{cx, cz + 7}); }
            Collections.shuffle(spots, rng);
            int n = Math.max(rm.sx, rm.sz) >= 17 ? 3 : 2;
            for (int[] s : spots) {
                if (n == 0) break;
                int yc = y0 + INNER, yl = yc - 1;
                if (empty(s[0], yc + 1, s[1]) || !empty(s[0], yc, s[1]) || !empty(s[0], yl, s[1]) || stairZone(s[0], y0 + 1, s[1])) continue;
                set(s[0], yc, s[1], Blocks.CHAIN.defaultBlockState());
                set(s[0], yl, s[1], lantern);
                n--;
            }
        }
        // Coins meublés contre les murs
        String[] pool = switch (kd) {
            case COMBAT, GALLERY -> new String[]{"armory", "library", "storage", "alchemy", "bones", "rubble", "storage"};
            case ENTRANCE -> new String[]{"armory", "storage", "storage", "library"};
            case ALTAR -> new String[]{"library", "alchemy", "bones", "candles"};
            case PRISONER -> new String[]{"bones", "storage", "rubble", "armory"};
            case ELITE -> new String[]{"armory", "bones", "rubble"};
            case CHEST, SECRET -> new String[]{"storage", "bones", "candles"};
            case TRAP -> new String[]{"rubble", "bones"};
            case STAIRS -> new String[]{"storage", "armory", "rubble", "library"};
            default -> new String[0];
        };
        if (pool.length == 0) return;
        List<int[]> cand = wallSpots(rm, 3);
        Collections.shuffle(cand, rng);
        int want = Math.max(1, rm.sx * rm.sz / 45);
        for (int[] c : cand) {
            if (want == 0) break;
            int x = c[0], z = c[1], ux = Math.abs(c[3]), uz = Math.abs(c[2]);   // direction le long du mur
            int x2 = x + ux, z2 = z + uz, y = y0 + 1;
            if (!edgeOk(rm, x, z) || !edgeOk(rm, x2, z2) || !free2(x, y, z) || !free2(x2, y, z2)) continue;
            if (empty(x, y0, z) || empty(x2, y0, z2)) continue;
            vignette(pool[rng.nextInt(pool.length)], x, y, z, x2, z2, dir(c[2], c[3]));
            want--;
        }
    }

    /** Un petit coin meublé sur 2 cases ({x, z} et {x2, z2}), tourné vers la salle. */
    private void vignette(String type, int x, int y, int z, int x2, int z2, Direction facing) {
        switch (type) {
            case "armory" -> {
                set(x, y, z, Blocks.ANVIL.defaultBlockState().setValue(AnvilBlock.FACING, facing.getClockWise()));
                set(x2, y, z2, rng.nextBoolean() ? Blocks.SMITHING_TABLE.defaultBlockState() : Blocks.BARREL.defaultBlockState());
                if (rng.nextBoolean()) set(x2, y + 1, z2, skull());
            }
            case "library" -> {
                set(x, y, z, Blocks.BOOKSHELF.defaultBlockState());
                set(x, y + 1, z, Blocks.BOOKSHELF.defaultBlockState());
                if (rng.nextBoolean()) set(x2, y, z2, Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING, facing));
                else { set(x2, y, z2, Blocks.BOOKSHELF.defaultBlockState()); set(x2, y + 1, z2, candles()); }
            }
            case "storage" -> {
                set(x, y, z, Blocks.BARREL.defaultBlockState());
                if (rng.nextBoolean()) set(x, y + 1, z, Blocks.BARREL.defaultBlockState());
                set(x2, y, z2, rng.nextBoolean() ? Blocks.HAY_BLOCK.defaultBlockState() : Blocks.STRIPPED_SPRUCE_WOOD.defaultBlockState());
                if (rng.nextDouble() < 0.4) set(x2, y + 1, z2, candles());
            }
            case "alchemy" -> {
                set(x, y, z, Blocks.BREWING_STAND.defaultBlockState());
                set(x2, y, z2, rng.nextBoolean() ? Blocks.CAULDRON.defaultBlockState() : Blocks.BARREL.defaultBlockState());
            }
            case "candles" -> {
                set(x, y, z, r("trim"));
                set(x, y + 1, z, candles());
                set(x2, y, z2, candles());
            }
            case "bones" -> {
                set(x, y, z, Blocks.BONE_BLOCK.defaultBlockState());
                if (rng.nextBoolean()) set(x, y + 1, z, skull());
                set(x2, y, z2, rng.nextBoolean() ? skull() : Blocks.COBWEB.defaultBlockState());
            }
            default -> {   // gravats
                set(x, y, z, inCrack());
                if (rng.nextBoolean()) set(x, y + 1, z, r("wall2"));
                set(x2, y, z2, rng.nextBoolean() ? r("wall2") : Blocks.COBBLESTONE.defaultBlockState());
            }
        }
    }

    private BlockState skull() { return Blocks.SKELETON_SKULL.defaultBlockState().setValue(SkullBlock.ROTATION, rng.nextInt(16)); }

    BlockState candles() {
        return Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 1 + rng.nextInt(4)).setValue(CandleBlock.LIT, true);
    }
}
