package com.wavesurvivor.horde.conquest;

import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.i18n.WSLang;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * 2.2 — ÎLES D'ÉVÉNEMENT de la Conquête : les étapes sans combat (Campement, Autel du pacte, événements aléatoires) se jouent sur une
 * petite île construite pour l'occasion, à côté de la forteresse en cours : disque d'herbe sur un éperon de pierre, Monolithe au centre
 * (carte, récompenses, combats d'événement), décor propre à l'événement, et un poteau à panneau par choix (clic droit = voter).
 * L'île s'efface quand l'équipe repart vers une forteresse (ou à la fin de la partie).
 */
public final class EventIsle {

    private EventIsle() {}

    public static final int R = 13;
    private static final Random RNG = new Random();

    /** Centre (sol) de l'île en cours, ou null. */
    private static BlockPos center;
    /** Poteaux de choix : position (bloc du poteau et du panneau) → index d'option. */
    private static final Map<BlockPos, Integer> CHOICES = new HashMap<>();
    /** Boîtes des îles posées (effacées en repartant). */
    private static final List<BlockPos[]> BOXES = new ArrayList<>();
    private static int count;

    public static BlockPos center() { return center; }

    /** Point d'arrivée de l'équipe (bord sud, face au Monolithe). */
    public static BlockPos arrival() { return center == null ? null : center.offset(0, 1, R - 3); }

    /** Monolithe (bloc) de l'île en cours. */
    public static BlockPos monolith() { return center == null ? null : center.above(); }

    public static Integer choiceAt(BlockPos p) { return CHOICES.get(p); }

    /** 2.2 — Pierre des serments de l'île Camp (pactes), ou null. */
    private static BlockPos oath;

    public static BlockPos oathStone() { return oath; }

    // ─── Pose ───

    /** Construit l'île de l'étape {@code id} (« camp », « pact » ou un événement) à côté de la forteresse {@code f}, puis {@code onDone}. */
    public static void build(ServerLevel l, ConquestFortress f, String id, int options, Runnable onDone) {
        eraseAll(l);
        // 2.3 : à l'ouest de l'emprise réelle (montagne comprise)
        BlockPos c = new BlockPos(f.min().getX() - 80 - 70 * (count++ % 3), f.arrivalPoint().getY() - 1, f.origin.getZ() + f.gen.sizeZ / 2);
        center = c;
        CHOICES.clear();
        Map<Long, BlockState> b = new LinkedHashMap<>();
        Plan p = new Plan(c, b);
        p.island(id.equals("bridge"));
        p.props(id);
        p.set(0, 1, 0, com.wavesurvivor.registry.ModBlocks.ALTAR_CRYSTAL.get().defaultBlockState());   // Monolithe
        BOXES.add(new BlockPos[]{c.offset(-R - 3, -R - 4, -R - 3), c.offset(R + 3, 8, R + 3)});
        List<BlockPos> pos = new ArrayList<>();
        List<BlockState> st = new ArrayList<>();
        b.entrySet().stream().sorted((x, y) -> Integer.compare(BlockPos.of(x.getKey()).getY(), BlockPos.of(y.getKey()).getY()))
                .forEach(e -> { pos.add(BlockPos.of(e.getKey())); st.add(e.getValue()); });
        com.wavesurvivor.horde.conquest.gen.FortressBuilder.place(l, pos, st, p.connect, () -> {
            p.after(l, id, options);
            if (onDone != null) onDone.run();
        });
        WaveSurvivorMod.LOGGER.info("[Conquête] Île d'événement « {} » en {}.", id, c.toShortString());
    }

    /** Efface les îles posées (en tâche de fond). */
    public static void eraseAll(ServerLevel l) {
        for (BlockPos[] bx : BOXES) com.wavesurvivor.horde.conquest.gen.FortressBuilder.erase(l, bx[0], bx[1], null, null);
        BOXES.clear();
        CHOICES.clear();
        center = null;
        oath = null;
    }

    /** L'équipe quitte l'île (forteresse suivante) : on oublie le centre (l'effacement suit). */
    public static void leave(ServerLevel l) {
        if (center != null) eraseAll(l);
    }

    // ─── Plan de l'île ───

    private static final class Plan {
        final BlockPos c;
        final Map<Long, BlockState> b;
        final List<BlockPos> connect = new ArrayList<>();
        final List<BlockPos> signs = new ArrayList<>();

        Plan(BlockPos c, Map<Long, BlockState> b) { this.c = c; this.b = b; }

        void set(int x, int y, int z, BlockState s) { b.put(c.offset(x, y, z).asLong(), s); }

        boolean free(int x, int y, int z) { return !b.containsKey(c.offset(x, y, z).asLong()); }

        void fence(int x, int y, int z, BlockState s) { set(x, y, z, s); connect.add(c.offset(x, y, z)); }

        /** Disque d'herbe (sentier vers le Monolithe), terre, éperon de pierre ; {@code split} : fossé au milieu (le pont). */
        void island(boolean split) {
            for (int x = -R - 1; x <= R + 1; x++)
                for (int z = -R - 1; z <= R + 1; z++) {
                    double d = Math.hypot(x, z) + RNG.nextDouble() * 0.8;
                    if (d > R + 0.5) continue;
                    if (split && z >= -9 && z <= -5) continue;   // gouffre au nord, entre l'île et le cap des choix
                    set(x, 0, z, d > R - 1.5 ? Blocks.COARSE_DIRT.defaultBlockState() : Blocks.GRASS_BLOCK.defaultBlockState());
                    set(x, -1, z, Blocks.DIRT.defaultBlockState());
                    int depth = 2 + (int) ((R + 1 - d) * 0.7) + RNG.nextInt(2);
                    for (int y = -2; y >= -depth; y--) set(x, y, z, (RNG.nextInt(5) == 0 ? Blocks.ANDESITE : Blocks.STONE).defaultBlockState());
                    if (!split && d < R - 2 && RNG.nextInt(9) == 0 && (Math.abs(x) > 2 || Math.abs(z) > 2)) set(x, 1, z, Blocks.GRASS.defaultBlockState());
                }
            for (int z = 2; z <= R - 1; z++) for (int x = -1; x <= 1; x++) set(x, 0, z, Blocks.DIRT_PATH.defaultBlockState());   // sentier
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) set(x, 0, z, Blocks.POLISHED_ANDESITE.defaultBlockState());   // dalle du Monolithe
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) if (x != 0 || z != 0) b.remove(c.offset(x, 1, z).asLong());
        }

        /** Poteaux de choix au nord de l'île (en arc), panneau dessus. Pont : de l'autre côté du gouffre pour l'option « traverser ». */
        void posts(int n, boolean bridge) {
            for (int i = 0; i < n; i++) {
                double a = Math.toRadians(-90 + (n == 1 ? 0 : (i - (n - 1) / 2.0) * 38));
                int x = (int) Math.round(Math.cos(a) * 7), z = (int) Math.round(Math.sin(a) * 7);
                if (bridge) { x = (int) Math.round((i - (n - 1) / 2.0) * 4); z = -11; }   // de l'autre côté du gouffre
                set(x, 1, z, Blocks.POLISHED_BLACKSTONE_WALL.defaultBlockState());
                connect.add(c.offset(x, 1, z));
                int rot = Math.floorMod((int) Math.round(Math.toDegrees(Math.atan2(x, -z)) / 22.5), 16);   // panneau tourné vers le Monolithe
                set(x, 2, z, Blocks.DARK_OAK_SIGN.defaultBlockState().setValue(StandingSignBlock.ROTATION, rot));
                signs.add(c.offset(x, 2, z));
                CHOICES.put(c.offset(x, 1, z), i);
                CHOICES.put(c.offset(x, 2, z), i);
                set(x + 1, 1, z, Blocks.LANTERN.defaultBlockState());
            }
        }

        /** Après la pose : textes des panneaux, figurants (porte-armures, marchand). */
        void after(ServerLevel l, String id, int n) {
            List<String> keys = ConquestEvents.options(id);
            for (int i = 0; i < signs.size() && i < keys.size(); i++) {
                if (!(l.getBlockEntity(signs.get(i)) instanceof SignBlockEntity sb)) continue;
                List<String> lines = wrap(WSLang.t(keys.get(i)), 15);
                net.minecraft.world.level.block.entity.SignText t = sb.getFrontText();
                for (int k = 0; k < 4; k++) t = t.setMessage(k, Component.literal(k < lines.size() ? lines.get(k) : ""));
                sb.setText(t, true);
                sb.setText(t, false);
                sb.setWaxed(true);
                sb.setChanged();
                l.sendBlockUpdated(signs.get(i), sb.getBlockState(), sb.getBlockState(), Block.UPDATE_ALL);
            }
            switch (id) {
                case "soldier" -> stand(l, -4, -2, Items.CHAINMAIL_CHESTPLATE, Items.IRON_HELMET, Items.IRON_SWORD);
                case "mercenary" -> {
                    stand(l, -5, 3, Items.IRON_CHESTPLATE, Items.IRON_HELMET, Items.IRON_AXE);
                    stand(l, 5, 3, Items.IRON_CHESTPLATE, Items.CHAINMAIL_HELMET, Items.CROSSBOW);
                    stand(l, -6, -1, Items.DIAMOND_CHESTPLATE, Items.IRON_HELMET, Items.IRON_SWORD);
                }
                case "peddler" -> {
                    var t = EntityType.WANDERING_TRADER.create(l);
                    if (t != null) {
                        BlockPos q = c.offset(-5, 1, -3);
                        t.moveTo(q.getX() + 0.5, q.getY(), q.getZ() + 0.5, 90, 0);
                        t.setNoAi(true);
                        t.setInvulnerable(true);
                        t.setDespawnDelay(0);
                        t.getOffers().clear();
                        t.getPersistentData().putBoolean("ws_horde_unit", true);
                        com.wavesurvivor.horde.merchant.WsVillagers.summon(l, t);   // 2.2 : type « invoqué »
                    }
                }
                case "camp" -> {
                    ConquestCamp.placeStations(l, c.offset(0, 1, -6), Direction.SOUTH, true);
                    oath = c.offset(4, 1, 2);   // 2.2 : Pierre des serments (pactes), à côté du sentier
                    l.setBlock(oath, net.minecraft.world.level.block.Blocks.LODESTONE.defaultBlockState(), 3);
                    l.setBlock(oath.below(), net.minecraft.world.level.block.Blocks.POLISHED_DEEPSLATE.defaultBlockState(), 3);
                }
                default -> { }
            }
        }

        private void stand(ServerLevel l, int x, int z, net.minecraft.world.item.Item chest, net.minecraft.world.item.Item head, net.minecraft.world.item.Item hand) {
            ArmorStand a = EntityType.ARMOR_STAND.create(l);
            if (a == null) return;
            BlockPos q = c.offset(x, 1, z);
            a.moveTo(q.getX() + 0.5, q.getY(), q.getZ() + 0.5, (float) Math.toDegrees(Math.atan2(x, -z)), 0);
            a.setItemSlot(EquipmentSlot.CHEST, new ItemStack(chest));
            a.setItemSlot(EquipmentSlot.HEAD, new ItemStack(head));
            a.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(hand));
            a.setInvulnerable(true);
            a.getPersistentData().putBoolean("ws_horde_unit", true);
            l.addFreshEntity(a);
        }

        // ─── Décors ───


        // ─── Grandes constructions des événements (2.2) ───

        BlockState s(Block b) { return b.defaultBlockState(); }

        void box(int x0, int y0, int z0, int x1, int y1, int z1, BlockState st) {
            for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++)
                for (int y = Math.min(y0, y1); y <= Math.max(y0, y1); y++)
                    for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++) set(x, y, z, st);
        }

        void clear(int x0, int y0, int z0, int x1, int y1, int z1) {
            for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++)
                for (int y = Math.min(y0, y1); y <= Math.max(y0, y1); y++)
                    for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++) b.remove(c.offset(x, y, z).asLong());
        }

        BlockState stairs(Block b0, Direction f) { return b0.defaultBlockState().setValue(net.minecraft.world.level.block.StairBlock.FACING, f); }

        BlockState candle(int n) {
            return Blocks.CANDLE.defaultBlockState().setValue(net.minecraft.world.level.block.CandleBlock.CANDLES, n).setValue(net.minecraft.world.level.block.CandleBlock.LIT, true);
        }

        /** Construction principale de l'événement, au nord du Monolithe (z de −3 à −12). @return vrai si elle remplace le petit décor. */
        boolean landmark(String id) {
            switch (id) {
                case "oracle" -> {   // grotte d'améthyste : dôme de calcite et d'améthyste, ouverture au sud, lutrin et cristaux dedans
                    for (int x = -5; x <= 5; x++) for (int z = -12; z <= -3; z++) for (int y = 0; y <= 6; y++) {
                        double d = Math.sqrt(x * x / 25.0 + (z + 7.5) * (z + 7.5) / 20.25 + y * y / 36.0);
                        if (d > 1.0) continue;
                        boolean shell = d > 0.78;
                        if (y == 0) set(x, 0, z, s(Blocks.CALCITE));
                        else if (shell) set(x, y, z, RNG.nextInt(4) == 0 ? s(Blocks.TINTED_GLASS) : RNG.nextBoolean() ? s(Blocks.AMETHYST_BLOCK) : s(Blocks.CALCITE));
                    }
                    clear(-1, 1, -4, 1, 3, -2);   // entrée
                    set(0, 1, -9, s(Blocks.LECTERN));
                    for (int[] p : new int[][]{{-3, -7}, {3, -7}, {-2, -10}, {2, -10}, {0, -11}}) set(p[0], 1, p[1], s(Blocks.AMETHYST_CLUSTER));
                    for (int[] p : new int[][]{{-2, -6}, {2, -6}}) set(p[0], 1, p[1], candle(3));
                    set(0, 4, -8, s(Blocks.SEA_LANTERN));
                    for (int[] p : new int[][]{{-4, -2}, {4, -2}}) { set(p[0], 1, p[1], s(Blocks.BUDDING_AMETHYST)); set(p[0], 2, p[1], s(Blocks.LARGE_AMETHYST_BUD)); }
                    return true;
                }
                case "altar" -> {   // autel corrompu : pyramide de pierre noire à 3 gradins, piliers de chaînes, feux d'âme
                    for (int k = 0; k < 3; k++) box(-5 + k, k + 1, -12 + k, 5 - k, k + 1, -4 - k, s(k == 2 ? Blocks.POLISHED_BLACKSTONE : Blocks.BLACKSTONE));
                    for (int k = 0; k < 3; k++) set(0, k + 1, -3 - k, stairs(Blocks.POLISHED_BLACKSTONE_STAIRS, Direction.NORTH));   // marches
                    set(0, 4, -8, s(Blocks.CHISELED_POLISHED_BLACKSTONE));
                    set(0, 5, -8, s(Blocks.CRYING_OBSIDIAN));
                    set(0, 6, -8, candle(4));
                    for (int[] p : new int[][]{{-4, -11}, {4, -11}, {-4, -5}, {4, -5}}) {
                        for (int y = 2; y <= 6; y++) set(p[0], y, p[1], s(Blocks.CRYING_OBSIDIAN));
                        set(p[0], 7, p[1], s(Blocks.SOUL_CAMPFIRE));
                    }
                    for (int y = 4; y <= 7; y++) { set(-2, y + 1, -8, s(Blocks.CHAIN)); set(2, y + 1, -8, s(Blocks.CHAIN)); }
                    for (int[] p : new int[][]{{-2, -10}, {2, -10}, {-2, -6}, {2, -6}}) set(p[0], 4, p[1], s(Blocks.SOUL_LANTERN));
                    return true;
                }
                case "pact" -> {   // cercle rituel : anneau de pierre, 6 obélisques à feu d'âme, autel au centre nord
                    for (int x = -7; x <= 7; x++) for (int z = -14; z <= 0; z++) {
                        double d = Math.hypot(x, z + 7);
                        if (Math.abs(d - 6) < 0.6) set(x, 0, z, s(Blocks.POLISHED_BLACKSTONE_BRICKS));
                        else if (d < 1.5) set(x, 0, z, s(Blocks.CRYING_OBSIDIAN));
                    }
                    for (int i = 0; i < 6; i++) {
                        double a = Math.toRadians(i * 60 + 30);
                        int x = (int) Math.round(Math.cos(a) * 6), z = (int) Math.round(Math.sin(a) * 6) - 7;
                        if (z > -2) continue;
                        for (int y = 1; y <= 4; y++) set(x, y, z, s(y == 4 ? Blocks.CHISELED_POLISHED_BLACKSTONE : Blocks.OBSIDIAN));
                        set(x, 5, z, s(Blocks.SOUL_CAMPFIRE));
                    }
                    box(-1, 1, -8, 1, 1, -6, s(Blocks.POLISHED_BLACKSTONE));
                    set(0, 2, -7, s(Blocks.RESPAWN_ANCHOR));
                    for (int[] p : new int[][]{{-1, -6}, {1, -6}, {-1, -8}, {1, -8}}) set(p[0], 2, p[1], candle(2));
                    return true;
                }
                case "peddler" -> {   // caravane : roulotte à toit de laine rayée, roues, étal, caisses
                    box(-8, 1, -9, -3, 1, -6, s(Blocks.SPRUCE_PLANKS));
                    for (int x : new int[]{-8, -3}) for (int z : new int[]{-9, -6}) for (int y = 2; y <= 4; y++) set(x, y, z, s(Blocks.SPRUCE_FENCE));
                    for (int x = -8; x <= -3; x++) for (int z = -9; z <= -6; z++) set(x, 5, z, s((x + z) % 2 == 0 ? Blocks.RED_WOOL : Blocks.WHITE_WOOL));
                    for (int x = -8; x <= -3; x++) { set(x, 2, -9, s(Blocks.SPRUCE_PLANKS)); set(x, 3, -9, s(Blocks.SPRUCE_PLANKS)); }
                    for (int x : new int[]{-7, -4}) { set(x, 0, -10, s(Blocks.STRIPPED_SPRUCE_LOG)); set(x, 0, -5, s(Blocks.STRIPPED_SPRUCE_LOG)); }
                    box(-2, 1, -8, -1, 1, -7, s(Blocks.BARREL));
                    set(-2, 2, -8, s(Blocks.BARREL));
                    for (int x = 1; x <= 4; x++) set(x, 1, -7, s(Blocks.SPRUCE_SLAB));   // étal
                    for (int x : new int[]{1, 4}) for (int y = 1; y <= 3; y++) set(x, y, -8, s(Blocks.SPRUCE_FENCE));
                    for (int x = 1; x <= 4; x++) set(x, 4, -8, s(x % 2 == 0 ? Blocks.ORANGE_WOOL : Blocks.YELLOW_WOOL));
                    set(2, 2, -7, s(Blocks.DECORATED_POT));
                    set(3, 2, -7, s(Blocks.LANTERN));
                    return true;
                }
                case "soldier" -> {   // barricade écroulée : murets de pierre, pieux, tente effondrée, armes plantées
                    for (int x = -7; x <= 7; x++) if (RNG.nextInt(4) != 0) {
                        set(x, 1, -8, s(Blocks.COBBLESTONE_WALL));
                        if (RNG.nextBoolean()) set(x, 2, -8, s(Blocks.COBBLESTONE_WALL));
                    }
                    for (int x = -6; x <= 6; x += 3) { set(x, 1, -9, s(Blocks.SPRUCE_FENCE)); set(x, 2, -9, s(Blocks.SPRUCE_FENCE)); set(x, 3, -10, s(Blocks.SPRUCE_FENCE)); }
                    tent(-5, -6, Blocks.BLUE_WOOL, true);
                    set(3, 1, -5, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, false));
                    for (int[] p : new int[][]{{2, -4}, {4, -6}, {1, -6}}) set(p[0], 1, p[1], s(Blocks.RED_CARPET));
                    set(5, 1, -4, s(Blocks.SKELETON_SKULL));
                    return true;
                }
                case "dice" -> {   // tripot : pavillon couvert, table de jeu, tabourets, bannières, coffre aux mises
                    for (int x : new int[]{-4, 4}) for (int z : new int[]{-10, -4}) for (int y = 1; y <= 4; y++) set(x, y, z, s(Blocks.DARK_OAK_LOG));
                    for (int x = -5; x <= 5; x++) for (int z = -11; z <= -3; z++) set(x, 5, z, s(Blocks.DARK_OAK_SLAB));
                    for (int x = -3; x <= 3; x++) set(x, 6, -7, s(Blocks.DARK_OAK_PLANKS));
                    box(-4, 0, -10, 4, 0, -4, s(Blocks.DARK_OAK_PLANKS));
                    box(-1, 1, -8, 1, 1, -6, s(Blocks.DARK_OAK_PLANKS));
                    set(-1, 2, -8, candle(3)); set(1, 2, -6, s(Blocks.BONE_BLOCK)); set(0, 2, -7, s(Blocks.LIGHT_WEIGHTED_PRESSURE_PLATE));
                    set(0, 1, -9, stairs(Blocks.SPRUCE_STAIRS, Direction.SOUTH));
                    set(0, 1, -5, stairs(Blocks.SPRUCE_STAIRS, Direction.NORTH));
                    set(-2, 1, -7, stairs(Blocks.SPRUCE_STAIRS, Direction.EAST));
                    set(2, 1, -7, stairs(Blocks.SPRUCE_STAIRS, Direction.WEST));
                    for (int x : new int[]{-4, 4}) set(x, 4, -3, s(Blocks.RED_WALL_BANNER).setValue(net.minecraft.world.level.block.WallBannerBlock.FACING, Direction.SOUTH));
                    set(3, 1, -10, s(Blocks.CHEST));
                    for (int[] p : new int[][]{{-3, -9}, {3, -5}}) set(p[0], 4, p[1], Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
                    return true;
                }
                case "spring" -> {   // source : bassin rocheux en terrasses, cascade intérieure, fougères, nénuphars
                    for (int x = -6; x <= 6; x++) for (int z = -12; z <= -3; z++) {
                        double d = Math.hypot(x / 1.2, z + 7.5);
                        if (d > 5.2) continue;
                        if (d > 4) { set(x, 1, z, s(RNG.nextBoolean() ? Blocks.MOSSY_COBBLESTONE : Blocks.STONE)); if (z < -8 && RNG.nextBoolean()) set(x, 2, z, s(Blocks.MOSSY_STONE_BRICKS)); }
                        else { set(x, 0, z, s(Blocks.WATER)); set(x, -1, z, s(Blocks.CLAY)); set(x, -2, z, s(Blocks.STONE)); if (RNG.nextInt(7) == 0) set(x, 1, z, s(Blocks.LILY_PAD)); }
                    }
                    for (int y = 1; y <= 4; y++) set(0, y, -12, s(Blocks.MOSSY_STONE_BRICKS));
                    for (int[] p : new int[][]{{-6, -4}, {6, -5}, {-5, -11}, {5, -10}}) { set(p[0], 1, p[1], s(Blocks.FERN)); }
                    set(-7, 1, -7, s(Blocks.AZALEA));
                    set(7, 1, -8, s(Blocks.FLOWERING_AZALEA));
                    return true;
                }
                case "fountain" -> {   // fontaine à étages en quartz, bassin, lanternes, bancs
                    for (int x = -4; x <= 4; x++) for (int z = -11; z <= -3; z++) {
                        boolean rim = Math.abs(x) == 4 || z == -11 || z == -3;
                        set(x, 1, z, rim ? s(Blocks.QUARTZ_BRICKS) : s(Blocks.WATER));
                        set(x, 0, z, s(Blocks.SMOOTH_QUARTZ));
                    }
                    box(-1, 1, -8, 1, 2, -6, s(Blocks.QUARTZ_PILLAR));
                    for (int x = -2; x <= 2; x++) for (int z = -9; z <= -5; z++) if (Math.abs(x) == 2 || Math.abs(z + 7) == 2) set(x, 3, z, s(Blocks.QUARTZ_SLAB));
                    set(0, 3, -7, s(Blocks.QUARTZ_PILLAR)); set(0, 4, -7, s(Blocks.SEA_LANTERN)); set(0, 5, -7, s(Blocks.QUARTZ_SLAB));
                    for (int[] p : new int[][]{{-5, -3}, {5, -3}, {-5, -11}, {5, -11}}) { set(p[0], 1, p[1], s(Blocks.QUARTZ_PILLAR)); set(p[0], 2, p[1], s(Blocks.LANTERN)); }
                    for (int z = -9; z <= -5; z++) { set(-6, 1, z, stairs(Blocks.QUARTZ_STAIRS, Direction.WEST)); set(6, 1, z, stairs(Blocks.QUARTZ_STAIRS, Direction.EAST)); }
                    return true;
                }
                case "forge" -> {   // forge abandonnée : atelier de pierre à moitié écroulé, grande cheminée, enclumes, lave
                    for (int x = -5; x <= 5; x++) for (int z = -11; z <= -4; z++) {
                        boolean wall = Math.abs(x) == 5 || z == -11;
                        set(x, 0, z, s(Blocks.COBBLESTONE));
                        if (wall) { int hgt = 2 + RNG.nextInt(3) - (x > 2 ? 2 : 0); for (int y = 1; y <= hgt; y++) set(x, y, z, s(RNG.nextInt(4) == 0 ? Blocks.CRACKED_STONE_BRICKS : Blocks.STONE_BRICKS)); }
                    }
                    for (int y = 1; y <= 8; y++) box(-4, y, -11, -3, y, -10, s(Blocks.BRICKS));   // cheminée
                    set(-4, 9, -11, s(Blocks.CAMPFIRE));
                    set(-3, 1, -9, s(Blocks.BLAST_FURNACE)); set(-4, 1, -9, s(Blocks.LAVA_CAULDRON));
                    set(0, 1, -7, s(Blocks.ANVIL)); set(2, 1, -9, s(Blocks.CHIPPED_ANVIL)); set(3, 1, -6, s(Blocks.GRINDSTONE).setValue(net.minecraft.world.level.block.GrindstoneBlock.FACE, net.minecraft.world.level.block.state.properties.AttachFace.FLOOR));
                    for (int x = -4; x <= 1; x++) set(x, 4, -10, s(Blocks.SPRUCE_SLAB));   // reste de toit
                    set(4, 1, -10, s(Blocks.COBWEB)); set(-4, 3, -5, s(Blocks.COBWEB));
                    return true;
                }
                case "reliquary" -> {   // mausolée : façade à colonnes, fronton, mur fissuré (le reliquaire derrière), crânes
                    box(-5, 1, -12, 5, 6, -10, s(Blocks.STONE_BRICKS));
                    for (int x : new int[]{-5, -3, 3, 5}) for (int y = 1; y <= 5; y++) set(x, y, -9, s(Blocks.CHISELED_STONE_BRICKS));
                    for (int x = -6; x <= 6; x++) set(x, 7, -10 + (Math.abs(x) > 4 ? 0 : 0), s(Blocks.STONE_BRICK_SLAB));
                    for (int x = -4; x <= 4; x++) set(x, 7 + (4 - Math.abs(x)) / 2, -10, s(Blocks.STONE_BRICKS));
                    box(-1, 1, -10, 1, 3, -10, s(Blocks.CRACKED_STONE_BRICKS));
                    set(0, 1, -11, s(Blocks.CHEST));
                    for (int x : new int[]{-4, 4}) set(x, 6, -9, s(Blocks.SKELETON_SKULL));
                    for (int x = -2; x <= 2; x++) set(x, 1, -9, s(Blocks.STONE_BRICK_SLAB));
                    for (int[] p : new int[][]{{-2, -8}, {2, -8}}) set(p[0], 1, p[1], s(Blocks.SOUL_LANTERN));
                    return true;
                }
                case "camp_deserted" -> {   // camp déserté : tentes trouées, feu froid, chariot renversé, os, toiles
                    tent(-7, -4, Blocks.GRAY_WOOL, true);
                    tent(6, -5, Blocks.BROWN_WOOL, true);
                    set(0, 1, -6, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, false));
                    box(-2, 1, -10, 2, 1, -9, s(Blocks.SPRUCE_PLANKS)); set(-2, 2, -10, s(Blocks.SPRUCE_PLANKS)); set(1, 0, -11, s(Blocks.STRIPPED_SPRUCE_LOG));
                    for (int[] p : new int[][]{{-3, -7}, {3, -8}, {-1, -4}}) set(p[0], 1, p[1], s(Blocks.BONE_BLOCK));
                    for (int[] p : new int[][]{{-4, -9}, {4, -4}}) set(p[0], 1, p[1], s(Blocks.SKELETON_SKULL));
                    for (int[] p : new int[][]{{-6, -8}, {5, -9}, {2, -4}}) set(p[0], 1, p[1], s(Blocks.COBWEB));
                    set(3, 1, -6, s(Blocks.BARREL)); set(4, 1, -6, s(Blocks.BARREL));
                    return true;
                }
                case "mercenary" -> {   // camp de guerre : palissade de rondins, tente du chef, mannequins d'entraînement, bannières noires
                    for (int x = -8; x <= 8; x++) if (Math.abs(x) > 1) for (int y = 1; y <= 3; y++) set(x, y, -12 + Math.abs(x) / 3, s(Blocks.SPRUCE_LOG));
                    tent(-5, -10, Blocks.BLACK_WOOL, false);
                    for (int[] p : new int[][]{{3, -8}, {5, -6}}) {   // mannequins
                        set(p[0], 1, p[1], s(Blocks.SPRUCE_FENCE)); set(p[0], 2, p[1], s(Blocks.HAY_BLOCK)); set(p[0], 3, p[1], s(Blocks.CARVED_PUMPKIN));
                    }
                    for (int x : new int[]{-2, 2}) { for (int y = 1; y <= 3; y++) set(x, y, -11, s(Blocks.SPRUCE_FENCE)); set(x, 4, -11, s(Blocks.BLACK_BANNER)); }
                    set(1, 1, -5, s(Blocks.CAMPFIRE));
                    box(6, 1, -10, 7, 1, -10, s(Blocks.BARREL));
                    return true;
                }
                default -> { return false; }
            }
        }

        void props(String id) {
            if (landmark(id)) return;
            BlockState campfire = Blocks.CAMPFIRE.defaultBlockState(), log = Blocks.SPRUCE_LOG.defaultBlockState().setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS, Direction.Axis.X);
            switch (id) {
                case "camp", "camp_deserted" -> {
                    boolean ruined = id.equals("camp_deserted");
                    tent(-7, -2, ruined ? Blocks.GRAY_WOOL : Blocks.RED_WOOL, ruined);
                    tent(6, -3, ruined ? Blocks.BROWN_WOOL : Blocks.WHITE_WOOL, ruined);
                    tent(-6, 5, ruined ? Blocks.GRAY_WOOL : Blocks.GREEN_WOOL, ruined);
                    set(4, 1, 4, ruined ? Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, false) : campfire);
                    set(4, 1, 6, log);
                    set(2, 1, 4, log.setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS, Direction.Axis.Z));
                    set(7, 1, 2, Blocks.BARREL.defaultBlockState());
                    set(7, 2, 2, Blocks.BARREL.defaultBlockState());
                    set(8, 1, 3, Blocks.HAY_BLOCK.defaultBlockState());
                    if (!ruined) {   // les établis (craft, four, enclume, Iron's) sont posés après coup : ConquestCamp
                        lanternPost(-4, 3);
                        set(6, 1, 4, Blocks.ENDER_CHEST.defaultBlockState());   // coffre du camp (réserve de la partie)
                        lanternPost(5, -1);
                    } else {
                        set(-2, 1, 3, Blocks.COBWEB.defaultBlockState());
                        set(8, 1, -6, Blocks.COBWEB.defaultBlockState());
                        set(-8, 1, 1, Blocks.SKELETON_SKULL.defaultBlockState());
                    }
                }
                case "pact" -> {
                    for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) if (Math.abs(x) + Math.abs(z) <= 4 && (Math.abs(x) > 1 || Math.abs(z) > 1)) set(x, 0, z, Blocks.BLACKSTONE.defaultBlockState());
                    for (int[] d : new int[][]{{-5, -5}, {5, -5}, {-5, 5}, {5, 5}}) {
                        for (int y = 1; y <= 4; y++) set(d[0], y, d[1], Blocks.CRYING_OBSIDIAN.defaultBlockState());
                        set(d[0], 5, d[1], Blocks.SOUL_CAMPFIRE.defaultBlockState());
                    }
                    for (int[] d : new int[][]{{-3, 0}, {3, 0}, {0, -3}}) set(d[0], 1, d[1], Blocks.SOUL_LANTERN.defaultBlockState());
                }
                case "altar" -> {
                    for (int x = -2; x <= 2; x++) for (int z = -6; z <= -4; z++) set(x, 1, z, Blocks.POLISHED_DEEPSLATE.defaultBlockState());
                    set(0, 2, -5, Blocks.CHISELED_DEEPSLATE.defaultBlockState());
                    set(0, 3, -5, Blocks.CANDLE.defaultBlockState().setValue(net.minecraft.world.level.block.CandleBlock.CANDLES, 4).setValue(net.minecraft.world.level.block.CandleBlock.LIT, true));
                    for (int x : new int[]{-3, 3}) for (int y = 1; y <= 3; y++) set(x, y, -5, Blocks.DEEPSLATE_BRICK_WALL.defaultBlockState());
                }
                case "peddler" -> {   // carriole
                    for (int x = -7; x <= -4; x++) for (int z = -4; z <= -2; z++) set(x, 1, z, Blocks.SPRUCE_PLANKS.defaultBlockState());
                    for (int x : new int[]{-7, -4}) { fence(x, 2, -4, Blocks.SPRUCE_FENCE.defaultBlockState()); fence(x, 2, -2, Blocks.SPRUCE_FENCE.defaultBlockState()); }
                    for (int x = -7; x <= -4; x++) for (int z = -4; z <= -2; z++) set(x, 3, z, Blocks.ORANGE_WOOL.defaultBlockState());
                    set(-3, 1, -1, Blocks.BARREL.defaultBlockState());
                    set(-3, 1, -5, Blocks.CHEST.defaultBlockState());
                }
                case "soldier" -> {
                    tent(-7, -3, Blocks.BLUE_WOOL, true);
                    set(-3, 1, -1, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, false));
                    set(-5, 1, 0, Blocks.RED_CARPET.defaultBlockState());
                    set(-5, 1, 1, Blocks.RED_CARPET.defaultBlockState());
                }
                case "dice" -> {   // table de jeu
                    for (int x = 3; x <= 5; x++) for (int z = -5; z <= -4; z++) set(x, 1, z, Blocks.DARK_OAK_PLANKS.defaultBlockState());
                    set(4, 2, -5, Blocks.CANDLE.defaultBlockState().setValue(net.minecraft.world.level.block.CandleBlock.LIT, true));
                    set(3, 2, -4, Blocks.BONE_BLOCK.defaultBlockState());
                    for (int x : new int[]{2, 6}) set(x, 1, -5, Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(net.minecraft.world.level.block.StairBlock.FACING, x == 2 ? Direction.EAST : Direction.WEST));
                    lanternPost(1, -7);
                }
                case "spring", "fountain" -> {
                    for (int x = -3; x <= 3; x++) for (int z = -8; z <= -4; z++) {
                        boolean rim = Math.abs(x) == 3 || z == -8 || z == -4;
                        set(x, 0, z, rim ? Blocks.MOSSY_STONE_BRICKS.defaultBlockState() : Blocks.WATER.defaultBlockState());
                        set(x, -1, z, Blocks.STONE_BRICKS.defaultBlockState());
                        if (rim && id.equals("fountain")) set(x, 1, z, Blocks.STONE_BRICK_WALL.defaultBlockState());
                    }
                    if (id.equals("fountain")) {
                        for (int y = 1; y <= 3; y++) set(0, y, -6, Blocks.QUARTZ_PILLAR.defaultBlockState());
                        set(0, 4, -6, Blocks.SEA_LANTERN.defaultBlockState());
                    } else for (int[] d : new int[][]{{-4, -4}, {4, -7}, {-4, -8}}) set(d[0], 1, d[1], Blocks.FERN.defaultBlockState());
                }
                case "forge" -> {   // forge abandonnée
                    for (int x = 3; x <= 7; x++) for (int z = -6; z <= -3; z++) set(x, 0, z, Blocks.COBBLESTONE.defaultBlockState());
                    set(4, 1, -5, Blocks.ANVIL.defaultBlockState());
                    set(6, 1, -5, Blocks.BLAST_FURNACE.defaultBlockState());
                    set(6, 1, -3, Blocks.LAVA_CAULDRON.defaultBlockState());
                    for (int y = 1; y <= 4; y++) set(7, y, -6, Blocks.BRICKS.defaultBlockState());
                    set(7, 5, -6, Blocks.CAMPFIRE.defaultBlockState());
                }
                case "reliquary" -> {   // caveau : mur fissuré, coffre derrière
                    for (int x = -3; x <= 3; x++) for (int y = 1; y <= 4; y++) set(x, y, -9, Blocks.STONE_BRICKS.defaultBlockState());
                    for (int x = -1; x <= 1; x++) for (int y = 1; y <= 3; y++) set(x, y, -9, Blocks.CRACKED_STONE_BRICKS.defaultBlockState());
                    for (int x = -3; x <= 3; x++) set(x, 5, -9, Blocks.STONE_BRICK_SLAB.defaultBlockState());
                    set(0, 1, -10, Blocks.CHEST.defaultBlockState());
                }
                case "oracle" -> {
                    for (int y = 1; y <= 2; y++) for (int[] d : new int[][]{{-4, -6}, {4, -6}}) set(d[0], y, d[1], Blocks.AMETHYST_BLOCK.defaultBlockState());
                    for (int[] d : new int[][]{{-4, -6}, {4, -6}}) set(d[0], 3, d[1], Blocks.AMETHYST_CLUSTER.defaultBlockState());
                    set(0, 1, -6, Blocks.LECTERN.defaultBlockState());
                    set(-2, 1, -7, Blocks.CANDLE.defaultBlockState().setValue(net.minecraft.world.level.block.CandleBlock.LIT, true));
                    set(2, 1, -7, Blocks.CANDLE.defaultBlockState().setValue(net.minecraft.world.level.block.CandleBlock.LIT, true));
                }
                case "mercenary" -> {
                    tent(-8, 2, Blocks.BLACK_WOOL, false);
                    for (int[] d : new int[][]{{-3, 6}, {3, 6}}) {
                        fence(d[0], 1, d[1], Blocks.SPRUCE_FENCE.defaultBlockState());
                        fence(d[0], 2, d[1], Blocks.SPRUCE_FENCE.defaultBlockState());
                        set(d[0], 3, d[1], Blocks.BLACK_BANNER.defaultBlockState());
                    }
                    set(6, 1, 0, Blocks.CAMPFIRE.defaultBlockState());
                }
                case "bridge" -> {   // le pont qui grince au-dessus du gouffre
                    BlockState plank = Blocks.SPRUCE_PLANKS.defaultBlockState(), rope = Blocks.SPRUCE_FENCE.defaultBlockState();
                    for (int z = -9; z <= -5; z++) {
                        for (int x = -1; x <= 1; x++) if (RNG.nextInt(6) != 0 || x == 0) set(x, 0, z, z % 2 == 0 ? plank : Blocks.SPRUCE_SLAB.defaultBlockState());
                        fence(-2, 1, z, rope);
                        fence(2, 1, z, rope);
                    }
                    for (int x : new int[]{-2, 2}) for (int z : new int[]{-10, -4}) { set(x, 1, z, Blocks.SPRUCE_LOG.defaultBlockState()); set(x, 2, z, Blocks.SPRUCE_LOG.defaultBlockState()); }
                }
                default -> lanternPost(-4, -4);
            }
        }

        void lanternPost(int x, int z) {
            fence(x, 1, z, Blocks.SPRUCE_FENCE.defaultBlockState());
            fence(x, 2, z, Blocks.SPRUCE_FENCE.defaultBlockState());
            set(x, 3, z, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false));
        }

        /** Tente en A (3 de large, 4 de long, le long de z) ; {@code torn} : toile trouée. */
        void tent(int x, int z, Block wool, boolean torn) {
            BlockState w = wool.defaultBlockState();
            for (int dz = 0; dz < 4; dz++) {
                for (int dx : new int[]{-1, 1}) if (!torn || RNG.nextInt(4) != 0) set(x + dx, 1, z + dz, w);
                if (!torn || RNG.nextInt(4) != 0) set(x, 2, z + dz, w);
            }
            set(x, 1, z + 1, Blocks.WHITE_CARPET.defaultBlockState());
            set(x, 1, z + 2, Blocks.WHITE_CARPET.defaultBlockState());
        }
    }

    /** Découpe un texte en lignes de {@code w} caractères au plus (panneaux). */
    static List<String> wrap(String s, int w) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String word : s.replaceAll("§.", "").split(" ")) {
            if (cur.length() > 0 && cur.length() + 1 + word.length() > w) { out.add(cur.toString()); cur.setLength(0); }
            if (cur.length() > 0) cur.append(' ');
            cur.append(word.length() > w ? word.substring(0, w) : word);
        }
        if (cur.length() > 0) out.add(cur.toString());
        return out;
    }

    /** Joueur sur l'île (pour les messages). */
    static boolean on(ServerPlayer p) {
        return center != null && p.blockPosition().distSqr(center) < (R + 6) * (R + 6);
    }
}
