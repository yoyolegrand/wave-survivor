package com.wavesurvivor.horde.conquest.gen;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.WallBannerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.SlabType;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 2.3 — SALLES AVEC UN RÔLE (fiche montagne §5 ; maquette sceneRole, ses positions font foi). Forteresses en montagne et de Boss (2.3.1),
 * seulement si aucun RoomVariant n'a été tiré. Un rôle par salle choisit un kit complet : armurerie, réserve (9 × 9), caserne,
 * cuisine (13 × 13), chapelle, salle du trône (17 × 17), bibliothèque, prison (9 × 21).
 * <p>Repère du kit : x de 1 à S le long du mur du fond (z = 0), z de 1 à D vers l'intérieur ; le mur du fond n'a jamais de porte.
 * Mobilier contre les murs, centre libre, jamais devant une porte (bande de 3) ni sur l'escalier. Le décor de la partie reste :
 * autel de l'objectif, cage du captif, socle du coffre au trésor (zones centrales non touchées).
 * <p>Pas d'entités dans le générateur : boucliers → bannières murales, épées → paratonnerres (lances), supports d'armure → présentoir
 * (barrière et crâne), coffres → tonneaux (aucun butin en plus).
 */
final class RoomKits {

    private final FortressGen g;
    private final FortressGen.Room rm;
    private final int side, S, D, y0, keepR;

    private RoomKits(FortressGen g, FortressGen.Room rm, int side, int keepR) {
        this.g = g;
        this.rm = rm;
        this.side = side;
        this.keepR = keepR;
        this.S = side < 2 ? rm.sx : rm.sz;
        this.D = side < 2 ? rm.sz : rm.sx;
        this.y0 = rm.y0;
    }

    // ─── Choix du rôle ───

    /** Pose le kit d'un rôle (s'il y en a un pour ce gabarit et ce type de salle). */
    static void apply(FortressGen g, FortressGen.Room rm, Random r) {
        String role = role(rm, r);
        if (role == null) return;
        int keep = rm.kind == FortressGen.Kind.ALTAR || rm.kind == FortressGen.Kind.PRISONER ? 3 : rm.kind == FortressGen.Kind.CHEST ? 2 : -1;
        // Mur du fond : sans porte, dans le bon sens pour les salles en long
        List<Integer> sides = new ArrayList<>();
        int[][] dir = {{0, -1}, {0, 1}, {-1, 0}, {1, 0}};
        for (int s = 0; s < 4; s++) {
            int sLen = s < 2 ? rm.sx : rm.sz, dLen = s < 2 ? rm.sz : rm.sx;
            if (sLen < dLen) continue;
            if (door(g, rm, dir[s][0], dir[s][1])) continue;
            sides.add(s);
        }
        if (sides.isEmpty()) return;
        RoomKits k = new RoomKits(g, rm, sides.get(r.nextInt(sides.size())), keep);
        if (!role.equals("trapworks")) k.clear();   // salle piégée : la douve, les lanceurs et les plaques restent, on n'ajoute que le pourtour
        switch (role) {
            case "armory" -> k.armory();
            case "storage" -> k.storage();
            case "barracks" -> k.barracks();
            case "kitchen" -> k.kitchen();
            case "chapel" -> k.chapel();
            case "throne" -> k.throne();
            case "library" -> k.library();
            case "prison" -> k.prison();
            case "jail" -> k.jail();
            case "trapworks" -> k.trapworks();
            default -> { }
        }
    }

    private static boolean door(FortressGen g, FortressGen.Room rm, int dx, int dz) {
        if (rm.kind == FortressGen.Kind.ENTRANCE && rm.k == 0 && dx == 0 && dz == 1) return true;   // passage de la porte principale
        for (int[] d : rm.doors) if (d[0] == dx && d[1] == dz) return true;
        return false;
    }

    /** Tirage pondéré du rôle selon le gabarit et le type de salle (null = décor habituel). */
    private static String role(FortressGen.Room rm, Random r) {
        FortressGen.Kind k = rm.kind;
        int a = Math.min(rm.sx, rm.sz), b = Math.max(rm.sx, rm.sz);
        if (a == 9 && b == 9) {
            if (k == FortressGen.Kind.CHEST) return "storage";
            if (k == FortressGen.Kind.COMBAT) return r.nextBoolean() ? "armory" : "storage";
        } else if (a == 13 && b == 13) {
            if (k == FortressGen.Kind.ENTRANCE) return "barracks";
            if (k == FortressGen.Kind.COMBAT) return r.nextBoolean() ? "barracks" : "kitchen";
        } else if (a == 17 && b == 17) {
            if (k == FortressGen.Kind.ALTAR) return "chapel";
            if (k == FortressGen.Kind.ELITE) return "throne";
            if (k == FortressGen.Kind.PRISONER) return "jail";
            if (k == FortressGen.Kind.TRAP) return "trapworks";
            if (k == FortressGen.Kind.COMBAT) return r.nextBoolean() ? "chapel" : "throne";
        } else if (a == 9 && b == 21) {
            if (k == FortressGen.Kind.GALLERY) return r.nextBoolean() ? "library" : "prison";
        }
        return null;
    }

    // ─── Repère du kit → grille ───

    private int X(int kx, int kz) {
        return switch (side) {
            case 0 -> rm.a0() - 1 + kx;
            case 1 -> rm.a1() + 1 - kx;
            case 2 -> rm.a0() - 1 + kz;
            default -> rm.a1() + 1 - kz;
        };
    }

    private int Z(int kx, int kz) {
        return switch (side) {
            case 0 -> rm.b0() - 1 + kz;
            case 1 -> rm.b1() + 1 - kz;
            case 2 -> rm.b1() + 1 - kx;
            default -> rm.b0() - 1 + kx;
        };
    }

    /** Direction de la grille qui correspond à +x (dx = 1) ou +z (dx = 0) du kit. */
    private Direction kdir(boolean alongX) {
        int x0 = X(1, 1), z0 = Z(1, 1), x1 = alongX ? X(2, 1) : X(1, 2), z1 = alongX ? Z(2, 1) : Z(1, 2);
        return Direction.fromDelta(x1 - x0, 0, z1 - z0);
    }

    /** Vers l'intérieur (du mur du fond vers la salle). */
    private Direction in() { return kdir(false); }

    private boolean doorBand(int x, int z) {
        for (int[] d : rm.doors) {
            if (d[0] == 0 && Math.abs(x - rm.cx) <= 2 && (d[1] < 0 ? z - rm.b0() : rm.b1() - z) <= 2) return true;
            if (d[1] == 0 && Math.abs(z - rm.cz) <= 2 && (d[0] < 0 ? x - rm.a0() : rm.a1() - x) <= 2) return true;
        }
        if (rm.kind == FortressGen.Kind.ENTRANCE && rm.k == 0 && Math.abs(x - rm.cx) <= 2 && rm.b1() - z <= 2) return true;
        return false;
    }

    private boolean inside(int x, int z) { return x >= rm.a0() && x <= rm.a1() && z >= rm.b0() && z <= rm.b1(); }

    private boolean keepZone(int x, int z) { return keepR >= 0 && Math.abs(x - rm.cx) <= keepR && Math.abs(z - rm.cz) <= keepR; }

    /** Pose dans la salle (case libre, hors portes, escalier et zone gardée) ; ky = 1..6 au-dessus du sol. */
    private void P(int kx, int ky, int kz, BlockState s) {
        if (ky < 1 || ky > FortressGen.INNER || kx < 1 || kx > S || kz < 1 || kz > D) return;
        int x = X(kx, kz), z = Z(kx, kz), y = y0 + ky;
        if (!inside(x, z) || doorBand(x, z) || keepZone(x, z) || g.stairZone(x, y, z)) return;
        if (s != null && !g.empty(x, y, z)) return;
        g.set(x, y, z, s);
    }

    /** Pose dans le sol (flaque d'eau, toujours contenue par le sol voisin). */
    private void floor(int kx, int kz, BlockState s) {
        int x = X(kx, kz), z = Z(kx, kz);
        if (!inside(x, z) || doorBand(x, z) || keepZone(x, z) || g.stairZone(x, y0 + 1, z)) return;
        g.set(x, y0, z, s);
    }

    /** Pose dans le mur du fond (kz ≤ 0) : vitrail. */
    private void back(int kx, int ky, int kz, BlockState s) {
        if (ky < 1 || ky > FortressGen.INNER || kx < 1 || kx > S || kz > 0) return;
        g.set(X(kx, kz), y0 + ky, Z(kx, kz), s);
    }

    private void fill(int x0, int ya, int z0, int x1, int yb, int z1, BlockState s) {
        for (int x = x0; x <= x1; x++) for (int y = ya; y <= yb; y++) for (int z = z0; z <= z1; z++) P(x, y, z, s);
    }

    /** Clear : vide une partie déjà posée du kit (s = null est permis). */
    private void hole(int x0, int ya, int z0, int x1, int yb, int z1) {
        for (int x = x0; x <= x1; x++) for (int y = ya; y <= yb; y++) for (int z = z0; z <= z1; z++) {
            if (y < 1 || y > FortressGen.INNER) continue;
            int gx = X(x, z), gz = Z(x, z);
            if (inside(gx, gz) && !keepZone(gx, gz)) g.set(gx, y0 + y, gz, null);
        }
    }

    /** Bannière murale (bouclier, bannière) contre le mur, tournée vers la salle. */
    private void banner(int kx, int ky, int kz, Direction facing) {
        if (kx < 1 || kx > S || kz < 1 || kz > D) return;
        int x = X(kx, kz), z = Z(kx, kz), y = y0 + ky;
        if (!inside(x, z) || doorBand(x, z) || keepZone(x, z) || !g.empty(x, y, z)) return;
        g.attach.add(new FortressGen.Attach(x, y, z, g.theme.wallBanner().setValue(WallBannerBlock.FACING, facing), false));
    }

    private void lamp(int kx, int kz, boolean beam) {
        boolean soul = g.r("torch").is(Blocks.SOUL_TORCH);
        if (!beam) P(kx, 6, kz, Blocks.CHAIN.defaultBlockState());
        P(kx, 5, kz, (soul ? Blocks.SOUL_LANTERN : Blocks.LANTERN).defaultBlockState().setValue(LanternBlock.HANGING, true));
    }

    private void fire(int kx, int ky, int kz) { P(kx, ky, kz, g.r("campfire")); }

    private void beams(int... zs) { for (int z : zs) for (int x = 1; x <= S; x++) P(x, 6, z, g.r("wood")); }

    /** Présentoir (support d'armure sans entité) : barrière et crâne. */
    private void stand(int kx, int ky, int kz) {
        P(kx, ky, kz, fence());
        P(kx, ky + 1, kz, Blocks.SKELETON_SKULL.defaultBlockState());
    }

    // ─── Matériaux du thème ───

    private BlockState fence() { return g.r("fence"); }

    private BlockState log() {
        return (switch (g.theme.id) {
            case "frost" -> Blocks.SPRUCE_LOG;
            case "nether" -> Blocks.CRIMSON_STEM;
            case "desert" -> Blocks.SMOOTH_SANDSTONE;
            case "ruins" -> Blocks.JUNGLE_LOG;
            case "rift" -> Blocks.DARK_OAK_LOG;
            default -> Blocks.OAK_LOG;
        }).defaultBlockState();
    }

    private BlockState bench() {
        Block b = switch (g.theme.id) {
            case "frost" -> Blocks.SPRUCE_SLAB;
            case "nether" -> Blocks.CRIMSON_SLAB;
            case "desert" -> Blocks.SMOOTH_SANDSTONE_SLAB;
            case "ruins" -> Blocks.JUNGLE_SLAB;
            case "rift" -> Blocks.DARK_OAK_SLAB;
            default -> Blocks.OAK_SLAB;
        };
        return b.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);
    }

    private BlockState table() { return g.r("wood"); }

    private static BlockState b(Block bl) { return bl.defaultBlockState(); }

    private BlockState lit(Block furnace) {
        return furnace.defaultBlockState().setValue(AbstractFurnaceBlock.LIT, true).setValue(HorizontalDirectionalBlock.FACING, in());
    }

    /** Lit le long de +x du kit : pied en (kx, kz), tête en (kx + 1, kz). */
    private void bed(int kx, int ky, int kz) {
        Direction f = kdir(true);
        int x = X(kx, kz), z = Z(kx, kz), hx = X(kx + 1, kz), hz = Z(kx + 1, kz), y = y0 + ky;
        if (!inside(x, z) || !inside(hx, hz) || doorBand(x, z) || doorBand(hx, hz) || !g.empty(x, y, z) || !g.empty(hx, y, hz)) return;
        BlockState bed = Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, f);
        g.set(x, y, z, bed.setValue(BedBlock.PART, BedPart.FOOT));
        g.set(hx, y, hz, bed.setValue(BedBlock.PART, BedPart.HEAD));
    }

    // ─── Vidage du décor habituel ───

    /** Retire le décor habituel (meubles, tapis, torches, bannières) : murs, sol, plafond, coffres, blocs du mod, escalier, lave restent. */
    private void clear() {
        int a0 = rm.a0(), a1 = rm.a1(), b0 = rm.b0(), b1 = rm.b1();
        for (int x = a0; x <= a1; x++)
            for (int z = b0; z <= b1; z++) {
                if (keepZone(x, z)) continue;
                boolean kept = false;
                for (int[] c : g.chests) if (c[0] == x && c[2] == z) kept = true;
                for (int[] u : g.utilities) if (u[0] == x && u[2] == z) kept = true;
                if (kept) continue;
                for (int y = y0 + 1; y <= y0 + FortressGen.INNER; y++) {
                    if (g.stairZone(x, y, z)) continue;
                    if (g.fluid(x + 1, y, z) || g.fluid(x - 1, y, z) || g.fluid(x, y, z + 1) || g.fluid(x, y, z - 1)) continue;   // barreaux devant la lave
                    g.set(x, y, z, null);
                }
                if (rm.kind == FortressGen.Kind.ELITE) {   // cercle de l'arène retiré du sol
                    BlockState f = g.get(x, y0, z);
                    if (f != null && (f.equals(g.r("trim")) || f.is(Blocks.REDSTONE_BLOCK))) g.set(x, y0, z, g.r("floor"));
                }
            }
        g.attach.removeIf(a -> a.x() >= a0 && a.x() <= a1 && a.z() >= b0 && a.z() <= b1 && a.y() > y0 && a.y() <= y0 + FortressGen.INNER
                && !keepZone(a.x(), a.z()) && !a.state().is(Blocks.CHEST));
        g.connectables.removeIf(c -> c[0] >= a0 && c[0] <= a1 && c[2] >= b0 && c[2] <= b1 && c[1] > y0 && c[1] <= y0 + FortressGen.INNER
                && !keepZone(c[0], c[2]) && g.empty(c[0], c[1], c[2]));
    }

    // ─── Les 8 kits (maquette sceneRole) ───

    private void armory() {
        P(1, 1, 1, lit(Blocks.BLAST_FURNACE)); P(2, 1, 1, lit(Blocks.BLAST_FURNACE)); P(1, 2, 1, lit(Blocks.BLAST_FURNACE));
        P(3, 1, 3, b(Blocks.ANVIL));
        for (int x = 4; x <= 9; x++) { BlockState k = x % 2 == 1 ? fence() : b(Blocks.LIGHTNING_ROD); P(x, 1, 1, k); P(x, 2, 1, k); }
        for (int x : new int[]{5, 7, 9}) banner(x, 3, 1, in());
        for (int x : new int[]{4, 8}) banner(x, 4, 1, in());
        for (int z : new int[]{3, 5, 7}) stand(9, 1, z);
        P(8, 1, 9, b(Blocks.BARREL)); P(7, 1, 9, b(Blocks.BARREL)); P(1, 1, 9, b(Blocks.BARREL));
        lamp(5, 5, false);
    }

    private void storage() {
        for (int x = 1; x <= 9; x++) {
            P(x, 1, 1, x % 2 == 0 ? b(Blocks.BARREL) : b(Blocks.CHISELED_BOOKSHELF));
            if (x == 2 || x == 3 || x == 6 || x == 7 || x == 8) P(x, 2, 1, x % 2 == 0 ? b(Blocks.CHISELED_BOOKSHELF) : b(Blocks.BARREL));
        }
        P(7, 3, 1, b(Blocks.BARREL));
        P(2, 3, 1, b(Blocks.CAKE));   // pain sur une caisse
        for (int z = 2; z <= 7; z++) { P(9, 1, z, b(Blocks.BARREL)); if (z == 3 || z == 4 || z == 6) P(9, 2, z, b(Blocks.BARREL)); }
        P(5, 1, 9, b(Blocks.BROWN_WOOL)); P(6, 1, 9, b(Blocks.HAY_BLOCK)); P(5, 2, 9, b(Blocks.BROWN_WOOL));
        P(4, 1, 8, b(Blocks.YELLOW_CARPET)); P(6, 1, 8, b(Blocks.YELLOW_CARPET));
        P(1, 1, 9, b(Blocks.BARREL));
        P(1, 6, 1, b(Blocks.COBWEB)); P(9, 6, 9, b(Blocks.COBWEB)); P(8, 6, 1, b(Blocks.COBWEB));
        lamp(5, 5, false);
    }

    private void barracks() {
        BlockState wall = g.inWall(), mantel = g.r("trim");
        fill(4, 1, 1, 10, 4, 2, wall);   // cheminée de 7 de large : âtre 3 × 2, manteau, hotte
        hole(6, 1, 1, 8, 2, 2);
        fire(7, 1, 1);
        P(6, 1, 1, log()); P(8, 1, 1, log());
        for (int x = 4; x <= 10; x++) P(x, 4, 3, mantel);
        fill(5, 5, 1, 9, 6, 2, wall);
        P(5, 5, 3, g.candles()); P(9, 5, 3, g.candles());
        banner(7, 6, 3, in()); banner(5, 6, 3, in()); banner(9, 6, 3, in());
        for (int z : new int[]{3, 6, 9, 12}) {   // lits superposés et un coffre au pied
            bed(12, 1, z);
            P(12, 2, z, fence()); P(13, 2, z, fence());
            bed(12, 3, z);
            P(11, 1, z, b(Blocks.BARREL));
        }
        P(1, 1, 10, fence()); P(1, 1, 12, fence()); P(1, 1, 11, b(Blocks.LIGHTNING_ROD));   // râtelier
        stand(2, 1, 13);
        P(1, 1, 1, b(Blocks.BARREL)); P(2, 1, 1, b(Blocks.BARREL)); P(1, 2, 1, b(Blocks.BARREL));
        P(11, 1, 1, log()); P(12, 1, 1, log()); P(11, 2, 1, log());   // bûches
        for (int x = 4; x <= 9; x++) for (int z = 5; z <= 10; z++) P(x, 1, z, x == 4 || x == 9 || z == 5 || z == 10 ? g.r("carpet") : b(Blocks.RED_CARPET));
        beams(4, 9);
        lamp(4, 9, true); lamp(9, 9, true); lamp(7, 4, true);
    }

    private void kitchen() {
        BlockState wall = g.inWall(), mantel = g.r("trim");
        fill(3, 1, 1, 11, 4, 2, wall);   // âtre large : feu, chaudron, chaîne
        hole(5, 1, 1, 9, 3, 2);
        fire(7, 1, 1);
        P(6, 1, 1, log()); P(8, 1, 1, log());
        P(7, 2, 1, b(Blocks.WATER_CAULDRON));
        P(7, 3, 1, b(Blocks.CHAIN));
        for (int x = 3; x <= 11; x++) P(x, 4, 3, mantel);
        P(4, 3, 3, b(Blocks.HANGING_ROOTS)); P(10, 3, 3, b(Blocks.HANGING_ROOTS));   // herbes suspendues sous le manteau
        fill(4, 5, 1, 10, 6, 2, wall);
        P(5, 5, 3, b(Blocks.FLOWER_POT)); P(9, 5, 3, b(Blocks.BREWING_STAND));
        for (int z = 3; z <= 11; z++) P(13, 1, z, table());   // comptoir de 9
        P(13, 2, 3, b(Blocks.CAKE)); P(13, 2, 5, b(Blocks.CAKE)); P(13, 2, 7, b(Blocks.BREWING_STAND)); P(13, 2, 8, b(Blocks.BREWING_STAND)); P(13, 2, 10, b(Blocks.FLOWER_POT));
        P(12, 1, 1, lit(Blocks.SMOKER)); P(13, 1, 1, lit(Blocks.SMOKER)); P(13, 2, 1, lit(Blocks.SMOKER));
        for (int z = 9; z <= 11; z++) P(1, 1, z, table());   // table de préparation
        P(1, 2, 10, b(Blocks.CAKE)); P(1, 2, 9, b(Blocks.WHITE_CARPET));
        P(1, 1, 13, b(Blocks.BARREL)); P(2, 1, 13, b(Blocks.BARREL)); P(1, 2, 13, b(Blocks.BARREL));
        P(3, 1, 13, b(Blocks.BROWN_WOOL)); P(1, 1, 12, b(Blocks.HAY_BLOCK));
        beams(4, 9);
        for (int[] h : new int[][]{{3, 9}, {6, 9}, {11, 4}, {4, 4}, {8, 9}, {12, 4}}) P(h[0], 5, h[1], b(Blocks.HANGING_ROOTS));   // jambons, herbes
        lamp(10, 9, true); lamp(6, 4, true);
    }

    private void chapel() {
        BlockState step = g.r("floor2");
        fill(4, 1, 1, 14, 1, 4, step);   // estrade de 2 marches
        fill(6, 2, 1, 12, 2, 2, step);
        for (int x = 8; x <= 10; x++) P(x, 3, 2, b(Blocks.QUARTZ_BLOCK));   // autel
        P(8, 4, 2, g.candles()); P(9, 4, 2, g.candles()); P(10, 4, 2, g.candles());
        Block[] glass = {Blocks.RED_STAINED_GLASS, Blocks.BLUE_STAINED_GLASS, Blocks.YELLOW_STAINED_GLASS, Blocks.GREEN_STAINED_GLASS};
        for (int x = 7; x <= 11; x++) for (int y = 3; y <= 6; y++) {   // vitrail 5 × 4, lumineux derrière
            back(x, y, 0, b(glass[(x + y) % 4]));
            back(x, y, -1, b(Blocks.PEARLESCENT_FROGLIGHT));
        }
        for (int x : new int[]{5, 13}) banner(x, 4, 1, in());
        for (int x : new int[]{3, 15}) for (int z : new int[]{6, 10, 14}) for (int y = 1; y <= 6; y++) P(x, y, z, g.inPillar());
        for (int z : new int[]{7, 9, 11, 13}) {   // bancs, allée centrale
            for (int x = 1; x <= 5; x++) if (x != 3) P(x, 1, z, bench());
            for (int x = 13; x <= 17; x++) if (x != 15) P(x, 1, z, bench());
        }
        for (int x = 8; x <= 10; x++) for (int z = 5; z <= 17; z++) P(x, 1, z, g.r("carpet"));
        fire(4, 2, 4); fire(14, 2, 4);
        lamp(6, 10, false); lamp(12, 10, false);
    }

    private void throne() {
        BlockState step = g.r("floor2");
        fill(3, 1, 1, 15, 1, 5, step);   // estrade de 3 niveaux
        fill(5, 2, 1, 13, 2, 3, step);
        fill(7, 3, 1, 11, 3, 2, step);
        P(9, 4, 2, b(Blocks.GOLD_BLOCK));   // trône : siège, dossier de 3, accoudoirs
        for (int y = 4; y <= 6; y++) P(9, y, 1, b(Blocks.GOLD_BLOCK));
        P(8, 4, 2, b(Blocks.SMOOTH_QUARTZ_SLAB)); P(10, 4, 2, b(Blocks.SMOOTH_QUARTZ_SLAB));
        for (int x : new int[]{5, 13}) banner(x, 5, 1, in());
        for (int x = 8; x <= 10; x++) for (int z = 6; z <= 17; z++) P(x, 1, z, g.r("carpet"));
        for (int x : new int[]{3, 15}) for (int z : new int[]{8, 12, 16}) for (int y = 1; y <= 6; y++) P(x, y, z, g.inPillar());
        fire(4, 2, 5); fire(14, 2, 5);
        stand(6, 2, 4); stand(12, 2, 4);   // gardes
        lamp(6, 11, false); lamp(12, 11, false); lamp(9, 15, false);
    }

    /** Plante en pot du thème. */
    private BlockState plant() {
        return b(switch (g.theme.id) {
            case "frost" -> Blocks.POTTED_SPRUCE_SAPLING;
            case "nether" -> Blocks.POTTED_CRIMSON_FUNGUS;
            case "desert" -> Blocks.POTTED_CACTUS;
            case "rift" -> Blocks.POTTED_WITHER_ROSE;
            default -> Blocks.POTTED_FERN;
        });
    }

    /** Orientation d'un crâne posé qui regarde vers {@code d}. */
    private static int skullTo(Direction d) { return switch (d) { case NORTH -> 8; case EAST -> 12; case WEST -> 4; default -> 0; }; }

    private void library() {
        for (int x = 1; x <= S; x++) {   // rayonnages pleine hauteur coupés par 3 colonnes, bougies dessus
            if (x == 6 || x == 11 || x == 16) { for (int y = 1; y <= 6; y++) P(x, y, 1, g.inPillar()); continue; }
            for (int y = 1; y <= 4; y++) P(x, y, 1, (x + y) % 3 == 0 ? b(Blocks.CHISELED_BOOKSHELF) : b(Blocks.BOOKSHELF));
            if (x % 5 == 3) P(x, 5, 1, g.candles());
        }
        // En face (côté porte) : rayonnages bas, meublés au-dessus. Travées du bord : deux meubles hauts qui encadrent une desserte et
        // une tenture ; travées près de la porte : desserte et tenture.
        Direction wall = in().getOpposite();
        for (int x = 1; x <= S; x++) {
            if (x == 6 || x == 11 || x == 16) { for (int y = 1; y <= 6; y++) P(x, y, D, g.inPillar()); continue; }
            int m = Math.min(x, S + 1 - x);   // même décor des deux côtés de la porte
            boolean tall = m == 2 || m == 5;
            for (int y = 1; y <= (tall ? 4 : 2); y++) P(x, y, D, (x * 2 + y) % 5 == 0 ? b(Blocks.CHISELED_BOOKSHELF) : b(Blocks.BOOKSHELF));
            switch (m) {
                case 1 -> P(x, 3, D, b(Blocks.DECORATED_POT));
                case 2 -> P(x, 5, D, g.candles());
                case 3 -> { P(x, 3, D, plant()); banner(x, 5, D, wall); }
                case 4 -> { P(x, 3, D, g.candles()); banner(x, 5, D, wall); }
                case 5 -> P(x, 5, D, b(Blocks.SKELETON_SKULL).setValue(net.minecraft.world.level.block.SkullBlock.ROTATION, skullTo(wall)));
                case 7 -> { P(x, 3, D, b(g.r("torch").is(Blocks.SOUL_TORCH) ? Blocks.SOUL_LANTERN : Blocks.LANTERN)); banner(x, 5, D, wall); }
                case 8 -> { P(x, 3, D, plant()); banner(x, 5, D, wall); }
                default -> { }
            }
        }
        for (int x = 2; x <= 18; x++) for (int z = 4; z <= 6; z++) P(x, 1, z, g.r("carpet"));
        BlockState lect = Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.HAS_BOOK, true).setValue(LecternBlock.FACING, in().getOpposite());
        P(6, 1, 3, lect); P(11, 1, 7, lect); P(16, 1, 3, lect);
        for (int z = 4; z <= 6; z++) { P(20, 1, z, table()); P(19, 1, z, bench()); }   // bureau
        P(20, 2, 4, b(Blocks.WHITE_CARPET)); P(20, 2, 6, g.candles()); P(20, 2, 5, b(Blocks.CHISELED_BOOKSHELF));
        for (int x : new int[]{6, 11, 16}) lamp(x, 5, false);
        P(1, 6, 1, b(Blocks.COBWEB)); P(S, 6, 1, b(Blocks.COBWEB));
    }

    private void prison() {
        BlockState wall = g.inWall(), bars = b(Blocks.IRON_BARS);
        for (int x : new int[]{5, 10, 15, 20}) fill(x, 1, 1, x, 6, 4, wall);   // 4 cellules de 4
        for (int x = 1; x <= S; x++) {
            if (x == 5 || x == 10 || x == 15 || x == 20) continue;
            for (int y = 1; y <= 6; y++) {
                if (x >= 7 && x <= 8 && y <= 3) continue;   // une porte ouverte
                int gx = X(x, 5), gz = Z(x, 5);
                if (!inside(gx, gz) || doorBand(gx, gz) || g.stairZone(gx, y0 + y, gz) || !g.empty(gx, y0 + y, gz)) continue;
                g.set(gx, y0 + y, gz, bars);
                g.connectables.add(new int[]{gx, y0 + y, gz});
            }
        }
        int[] cells = {1, 6, 11, 16};
        for (int i = 0; i < 4; i++) {
            int x0 = cells[i];
            P(x0, 1, 1, b(Blocks.BROWN_CARPET)); P(x0 + 1, 1, 1, b(Blocks.BROWN_CARPET));   // paille
            P(x0 + 3, 1, 1, b(Blocks.CAULDRON));   // seau
            P(x0 + 2, 6, 2, b(Blocks.CHAIN)); P(x0 + 2, 5, 2, b(Blocks.CHAIN));
            if (i == 2) { P(x0 + 1, 1, 3, b(Blocks.BONE_BLOCK)); P(x0 + 2, 1, 3, b(Blocks.SKELETON_SKULL)); P(x0, 1, 4, b(Blocks.BONE_BLOCK)); }
            if (i == 3) P(x0 + 3, 6, 1, b(Blocks.COBWEB));
        }
        P(3, 1, 8, table()); P(4, 1, 8, table()); P(3, 2, 8, g.candles()); P(4, 2, 8, b(Blocks.BREWING_STAND));   // poste de garde
        P(3, 1, 9, bench()); P(4, 1, 9, bench());
        P(21, 1, 9, b(Blocks.BARREL)); P(20, 1, 9, b(Blocks.BARREL));
        floor(13, 7, b(Blocks.WATER)); floor(14, 7, b(Blocks.WATER)); floor(13, 8, b(Blocks.WATER));   // flaque
        lamp(8, 7, false); lamp(17, 7, false);
    }

    /** Barreau du kit (raccordé ensuite). */
    private void bar(int kx, int ky, int kz) {
        int x = X(kx, kz), z = Z(kx, kz);
        if (!g.empty(x, y0 + ky, z)) return;
        P(kx, ky, kz, b(Blocks.IRON_BARS));
        if (!g.empty(x, y0 + ky, z)) g.connectables.add(new int[]{x, y0 + ky, z});
    }

    /** 2.3.1 — Geôle du captif (17 × 17) : cellules au fond, poste de garde, râtelier, cages suspendues ; la grande cage du centre reste. */
    private void jail() {
        BlockState wall = g.inWall();
        for (int x : new int[]{1, 5, 9, 13, 17}) fill(x, 1, 1, x, 6, 3, wall);   // 4 cellules de 3 × 3
        for (int i = 0; i < 4; i++) {
            int x0 = 2 + i * 4;
            boolean open = i == 1;   // une cellule ouverte, grille tordue
            for (int x = x0; x <= x0 + 2; x++) for (int y = 1; y <= 6; y++) if (!open || x != x0 + 1 || y > 3) bar(x, y, 3);
            P(x0, 1, 1, b(Blocks.HAY_BLOCK));
            P(x0 + 2, 1, 1, i % 2 == 0 ? b(Blocks.CAULDRON) : b(Blocks.SKELETON_SKULL));
            P(x0 + 1, 6, 1, b(Blocks.CHAIN)); P(x0 + 1, 5, 1, b(Blocks.CHAIN));
            if (i == 3) { P(x0 + 1, 1, 1, b(Blocks.BONE_BLOCK)); P(x0 + 2, 6, 2, b(Blocks.COBWEB)); }
        }
        for (int x : new int[]{1, 9, 17}) banner(x, 4, 4, in());
        // Poste de garde (un coin) : table, bancs, bougies ; caisses et tonneaux dans l'autre
        P(2, 1, 14, table()); P(3, 1, 14, table()); P(2, 2, 14, g.candles()); P(3, 2, 14, b(Blocks.WHITE_CARPET));
        P(2, 1, 15, bench()); P(3, 1, 15, bench()); P(2, 1, 13, bench());
        P(16, 1, 16, b(Blocks.BARREL)); P(15, 1, 16, b(Blocks.BARREL)); P(16, 2, 16, b(Blocks.BARREL)); P(16, 1, 15, b(Blocks.BARREL));
        // Râtelier de lances contre un mur latéral
        for (int z = 11; z <= 13; z++) { BlockState k = z == 12 ? fence() : b(Blocks.LIGHTNING_ROD); P(17, 1, z, k); P(17, 2, z, k); }
        // Colonnes et cages suspendues (au-dessus des têtes)
        for (int x : new int[]{4, 14}) for (int z : new int[]{6, 12}) for (int y = 1; y <= 6; y++) P(x, y, z, g.inPillar());
        for (int[] c : new int[][]{{5, 9}, {13, 9}}) { P(c[0], 6, c[1], b(Blocks.CHAIN)); P(c[0], 5, c[1], b(Blocks.SKELETON_SKULL)); }
        fire(4, 1, 5); fire(14, 1, 5);
        lamp(5, 15, false); lamp(13, 15, false); lamp(9, 5, false);
    }

    /** 2.3.1 — Salle piégée : colonnes d'angle à chaînes, restes d'imprudents, blocs tombés de la voûte (couronne extérieure seulement). */
    private void trapworks() {
        for (int x : new int[]{2, 16}) for (int z : new int[]{2, 16}) {
            for (int y = 1; y <= 6; y++) P(x, y, z, g.inPillar());
            int in = x == 2 ? 1 : -1, iz = z == 2 ? 1 : -1;
            P(x + in, 6, z, g.r("trim")); P(x, 6, z + iz, g.r("trim"));
            P(x + in, 5, z + iz, b(Blocks.CHAIN)); P(x + in, 6, z + iz, b(Blocks.CHAIN));
        }
        for (int x : new int[]{7, 11}) for (int z : new int[]{7, 11}) { P(x, 6, z, b(Blocks.CHAIN)); P(x, 5, z, b(Blocks.CHAIN)); }   // au-dessus de la douve
        P(3, 1, 3, b(Blocks.SKELETON_SKULL)); P(15, 1, 14, b(Blocks.BONE_BLOCK)); P(14, 1, 15, b(Blocks.SKELETON_SKULL));
        P(15, 1, 3, g.inCrack()); P(14, 1, 2, g.inCrack()); P(15, 1, 2, g.inCrack()); P(15, 2, 2, bench());
        P(1, 6, 1, b(Blocks.COBWEB)); P(17, 6, 1, b(Blocks.COBWEB)); P(1, 6, 17, b(Blocks.COBWEB));
        banner(6, 4, 1, in()); banner(12, 4, 1, in());
    }
}
