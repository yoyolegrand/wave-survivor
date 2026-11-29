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
    private final Random rng;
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
        this.n = Math.max(1, n);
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

    void set(int x, int y, int z, BlockState s) {
        if (in(x, y, z)) vox[idx(x, y, z)] = pal(s);
    }

    /** État du bloc local (null = rien). */
    public BlockState get(int x, int y, int z) {
        return in(x, y, z) ? palette.get(vox[idx(x, y, z)]) : null;
    }

    boolean empty(int x, int y, int z) { return !in(x, y, z) || vox[idx(x, y, z)] == 0; }

    /** Pavé, bornes incluses (null = vider). */
    void box(int x0, int y0, int z0, int x1, int y1, int z1, BlockState s) {
        short p = pal(s);
        for (int x = Math.max(0, x0); x <= Math.min(sizeX - 1, x1); x++)
            for (int y = Math.max(0, y0); y <= Math.min(sizeY - 1, y1); y++)
                for (int z = Math.max(0, z0); z <= Math.min(sizeZ - 1, z1); z++) vox[idx(x, y, z)] = p;
    }

    /** Parcourt tous les blocs non vides : (x, y, z, état), par couches de y croissant (les appuis d'abord). */
    public void forEach(BlockVisitor v) {
        for (int y = 0; y < sizeY; y++)
            for (int x = 0; x < sizeX; x++)
                for (int z = 0; z < sizeZ; z++) {
                    short p = vox[idx(x, y, z)];
                    if (p != 0) v.visit(x, y, z, palette.get(p));
                }
    }

    public interface BlockVisitor { void visit(int x, int y, int z, BlockState s); }

    BlockState r(String role) { return theme.block(role); }

    private int cellX(int i) { return MARGIN + i * CELL; }

    private int cellZ(int j) { return MARGIN + j * CELL; }

    private static long key(int i, int j) { return ((long) i << 32) | (j & 0xffffffffL); }

    private static int ki(long c) { return (int) (c >> 32); }

    private static int kj(long c) { return (int) c; }

    // ─── Plan général ───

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
        island();
        garden();
        for (Floor fl : floors) massFloor(fl);
        for (Floor fl : floors) carveFloor(fl);
        exterior();
        summit();
        for (Floor fl : floors) stairs(fl);
        for (Room rm : rooms) decorate(rm);
        nook();
        vault();
        gate();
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
    private boolean fluid(int x, int y, int z) {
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
                IslandShaper.column(out, x, z, G, 1 - ex, 26, seed, rng, grass, dirt, stone, deep);
            }
        }
        for (int t = 0; t < 10; t++) {   // arbres et rochers autour
            int x = ax0 + rng.nextInt(ax1 - ax0 + 1), z = az0 + rng.nextInt(az1 - az0 + 1);
            if (x >= cellX(f0.ox) - 3 && x <= cellX(f0.ox + f0.w) + 2 && z >= cellZ(f0.oz) - 3 && z <= cellZ(f0.oz + f0.h) + 8) continue;
            if (get(x, G - 1, z) != grass) continue;
            if (rng.nextDouble() < 0.6) gardenTree(gardenPal(), x, z);   // arbre du thème (sapin, palmier, champignon géant, cristal…)
            else box(x, G, z, x + 1, G, z + rng.nextInt(2), gardenPal().stone());
        }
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
        for (int x = fpG[1] - 4; x <= wx; x++) walk.add(new int[]{x, wz});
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
        // Coffre caché (3 fois sur 4)
        if (rng.nextDouble() < 0.75) {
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

    /** Sol de l'île selon le thème : {dessus, sous-sol, roche, cœur}. */
    private BlockState[] islandSoil() {
        return switch (theme.id) {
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

    private void hiddenChest(int x, int y, int z) {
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
            for (int x = xa; x <= xb; x++) {
                if (inside(ra, x, zc) || inside(rb, x, zc)) continue;
                box(x, y0 + 1, zc - 1, x, y0 + 4, zc + 1, null);
                box(x, y0, zc - 1, x, y0, zc + 1, r("floor2"));
                if (!secret && Math.floorMod(x, 3) == 0) set(x, y0 + 5, zc, r("rune"));   // lumière au plafond
            }
            if (!secret) {   // grille au milieu du couloir
                Room left = ra.cx < rb.cx ? ra : rb, right = left == ra ? rb : ra;
                gate(fl, ra, rb, (left.a1() + right.a0()) / 2, y0, zc, true);
            }
            if (secret) {
                Room rs = ra.kind == Kind.SECRET ? ra : rb, host = rs == ra ? rb : ra;
                int wx = rs.cx > host.cx ? host.a1() + 1 : host.a0() - 1;
                box(wx, y0 + 1, zc - 1, wx, y0 + 4, zc + 1, r("cracked"));
                crackedWalls.add(new int[]{wx, y0 + 1, zc});
            }
        } else {
            int za = Math.min(ra.cz, rb.cz), zb = Math.max(ra.cz, rb.cz), xc = ra.cx;
            for (int z = za; z <= zb; z++) {
                if (inside(ra, xc, z) || inside(rb, xc, z)) continue;
                box(xc - 1, y0 + 1, z, xc + 1, y0 + 4, z, null);
                box(xc - 1, y0, z, xc + 1, y0, z, r("floor2"));
                if (!secret && Math.floorMod(z, 3) == 0) set(xc, y0 + 5, z, r("rune"));   // lumière au plafond
            }
            if (!secret) {
                Room top = ra.cz < rb.cz ? ra : rb, bot = top == ra ? rb : ra;
                gate(fl, ra, rb, xc, y0, (top.b1() + bot.b0()) / 2, false);
            }
            if (secret) {
                Room rs = ra.kind == Kind.SECRET ? ra : rb, host = rs == ra ? rb : ra;
                int wz = rs.cz > host.cz ? host.b1() + 1 : host.b0() - 1;
                box(xc - 1, y0 + 1, wz, xc + 1, y0 + 4, wz, r("cracked"));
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

    private void tower(int cx, int cz, double R, int yb, int yt, boolean cone) {
        int rr = (int) R + 1;
        BlockState slit = Blocks.BLACKSTONE.defaultBlockState();
        for (int x = cx - rr; x <= cx + rr; x++) {
            for (int z = cz - rr; z <= cz + rr; z++) {
                double d = Math.hypot(x - cx, z - cz);
                if (d > R || x < 0 || z < 0 || x >= sizeX || z >= sizeZ) continue;
                for (int y = yb; y <= yt; y++) {
                    BlockState m = (y - yb) % 9 == 8 && d > R - 1.2 ? r("trim") : r("wall");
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
                    if (Math.hypot(x - cx, z - cz) <= rad && yt + 1 + i < sizeY) set(x, yt + 1 + i, z, r("roof"));
        }
        // Fanion : hampe (barrière) et bannière au sommet du toit
        int yf = yt + h + 2;
        if (yf + 2 < sizeY) {
            set(cx, yf, cz, r("fence"));
            set(cx, yf + 1, cz, r("fence"));
            attach.add(new Attach(cx, yf + 2, cz, theme.standingBanner(), false));
        }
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
                    for (int y = yS + 1; y < yS + 1 + wallH; y++) set(x, y, z, r("wall"));
                    double ang = Math.toDegrees(Math.atan2(z - cz, x - cx));
                    if (((int) ((ang + 180) / 9)) % 2 == 0) set(x, yS + 1 + wallH, z, r("wall"));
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
        if (facadeStyle != null) riftGate(cx, z1);
        else if (facadeTheme == null) {
            for (int x : new int[]{cx - 3, cx + 3}) box(x, G - 1, z1 + 1, x, y0 + 8, z1 + 2, r("pillar"));   // contreforts
            box(cx - 3, y0 + 7, z1 + 1, cx + 3, y0 + 8, z1 + 2, r("trim"));
        }
        BlockState bars = Blocks.IRON_BARS.defaultBlockState();   // herse à moitié levée
        for (int x = cx - 2; x <= cx + 2; x++) { set(x, y0 + 5, z1, bars); connectables.add(new int[]{x, y0 + 5, z1}); }
        for (int x = cx - 1; x <= cx + 1; x++) { set(x, y0 + 6, z1, bars); connectables.add(new int[]{x, y0 + 6, z1}); }
        for (int x : new int[]{cx - 5, cx + 5}) {   // tours de garde crénelées
            tower(x, z1 + 3, 2.6, G - 1, G + 12, false);
            box(x - 2, G + 13, z1 + 1, x + 2, G + 13, z1 + 5, r("floor2"));
            for (int[] ab : new int[][]{{-2, 1}, {2, 1}, {-2, 5}, {2, 5}, {0, 5}}) set(x + ab[0], G + 14, z1 + ab[1], r("wall"));
        }
        if (facadeStyle != null) {   // Faille : une lanterne de chaque côté, suspendue sous le linteau (au-dessus du passage)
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
        BlockState path = Blocks.COBBLESTONE.defaultBlockState(), plank = Blocks.SPRUCE_PLANKS.defaultBlockState(),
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
                    box(px, y0 + 1, pz, px + 1, y0 + INNER, pz + 1, r("pillar"));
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
                for (int dx = -8; dx <= 8; dx += 4) for (int dz : new int[]{-3, 3}) box(cx + dx, y0 + 1, cz + dz, cx + dx, y0 + INNER, cz + dz, r("pillar"));
                carpetLine(a0 + 1, cz - 1, a1 - 1, cz + 1, y0 + 1);
            } else {
                for (int dz = -8; dz <= 8; dz += 4) for (int dx : new int[]{-3, 3}) box(cx + dx, y0 + 1, cz + dz, cx + dx, y0 + INNER, cz + dz, r("pillar"));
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
                else if (roll < 0.75) { set(x, y0 + 1, z, r("pillar")); set(x, y0 + 2, z, (r("torch").is(Blocks.SOUL_TORCH) ? Blocks.SOUL_LANTERN : Blocks.LANTERN).defaultBlockState()); }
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
            set(cx, y0 + 3, cz, r("pillar"));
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
                box(cx + d[0], y0 + 1, cz + d[1], cx + d[0], y0 + 3, cz + d[1], r("pillar"));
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
                        set(cx + dx, y0, cz + dz, r("cracked"));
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
            box(a0 + 2, y0 + 1, b1 - 2, a0 + 7, y0 + 1, b1 - 2, r("pillar"));   // pilier effondré
            set(a0 + 8, y0 + 1, b1 - 3, r("wall2"));
        }
        utilityRoom(rm);
        lights(rm);
        furnish(rm);
        Placement pl = single ? preset
                : kd == Kind.STAIRS ? (rm.stairVariant == null ? null : new Placement(rm.stairVariant.variant(), rm.stairRot))   // 2.2 : aligné sur l'escalier
                : picker != null ? picker.pick(kd, rm.sx, rm.sz, theme.id, rng) : null;
        if (pl != null) applyVariant(rm, pl);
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
        if (rm.kind == Kind.STAIRS) targets.add(rm.stairXZ(-6, -5));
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
            if (n >= 2) break;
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
                    set(cx + d[0], y, cz + d[1], r("pillar"));
                    set(cx + d[0], y + 1, cz + d[1], candles());
                }
                BlockState bench = r("wood");
                for (int z = cz + 1; z <= cz + 4; z += 3)
                    for (int x : new int[]{cx - 4, cx - 3, cx + 3, cx + 4}) if (free2(x, y, z)) set(x, y, z, bench);
                if (!grace) for (int[] d : new int[][]{{-4, -4}, {4, -4}}) if (free2(cx + d[0], y, cz + d[1])) set(cx + d[0], y, cz + d[1], Blocks.SOUL_CAMPFIRE.defaultBlockState());
                if (grace) for (int[] d : new int[][]{{-4, -4}, {4, -4}}) if (free2(cx + d[0], y, cz + d[1])) { set(cx + d[0], y, cz + d[1], r("pillar")); set(cx + d[0], y + 1, cz + d[1], soulOrNot); }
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
                for (int[] d : new int[][]{{-3, 0}, {3, 0}}) if (free2(cx + d[0], y, cz + d[1])) { set(cx + d[0], y, cz + d[1], r("pillar")); set(cx + d[0], y + 1, cz + d[1], candles()); }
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
    private boolean stairZone(int x, int y, int z) {
        int own = Math.floorDiv(y - 1 - G, FH);
        for (int k : new int[]{own - 1, own}) {
            if (k < 0 || k >= floors.size()) continue;
            Room st = floors.get(k).room(Kind.STAIRS);
            if (st == null) continue;
            int u0 = k == own ? -6 : -5, w1 = k == own ? -2 : -3;
            for (int u = u0; u <= 6; u++)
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
                set(x, y, z, r("cracked"));
                if (rng.nextBoolean()) set(x, y + 1, z, r("wall2"));
                set(x2, y, z2, rng.nextBoolean() ? r("wall2") : Blocks.COBBLESTONE.defaultBlockState());
            }
        }
    }

    private BlockState skull() { return Blocks.SKELETON_SKULL.defaultBlockState().setValue(SkullBlock.ROTATION, rng.nextInt(16)); }

    private BlockState candles() {
        return Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 1 + rng.nextInt(4)).setValue(CandleBlock.LIT, true);
    }
}
