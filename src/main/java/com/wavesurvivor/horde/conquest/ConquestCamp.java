package com.wavesurvivor.horde.conquest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.Property;

import java.util.ArrayList;
import java.util.List;

/**
 * 2.2 — CAMPEMENT de la Conquête : établis utiles à toutes les classes (table de craft, four, enclume, table de forgeron, meule) et,
 * si Iron's Spells est installé, ses établis de mage (table d'inscription, forge à parchemins, enclume arcanique).
 * Posés sur la plateforme de départ et au Campement de repos.
 */
@net.minecraftforge.fml.common.Mod.EventBusSubscriber(modid = com.wavesurvivor.WaveSurvivorMod.MODID)
public final class ConquestCamp {

    /** 2.2 — Feux de camp des campements (départ et camps entre les forteresses) : Régénération I 10 s à quelques blocs. */
    private record Fire(net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dim, BlockPos pos) {}
    private static final java.util.Set<Fire> FIRES = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static final double FIRE_RANGE = 5.0;

    private static void addFire(ServerLevel l, BlockPos p) {
        FIRES.removeIf(f -> f.dim().equals(l.dimension()) && f.pos().distSqr(p) < 64 * 64);   // un camp reconstruit au même endroit
        FIRES.add(new Fire(l.dimension(), p.immutable()));
    }

    @net.minecraftforge.eventbus.api.SubscribeEvent
    public static void onTick(net.minecraftforge.event.TickEvent.ServerTickEvent e) {
        if (e.phase != net.minecraftforge.event.TickEvent.Phase.END) return;
        var server = net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null || server.getTickCount() % 40 != 0) return;
        fortressFires(server);
        for (Fire f : FIRES) {
            ServerLevel l = server.getLevel(f.dim());
            if (l == null || !l.isLoaded(f.pos())) continue;
            BlockState st = l.getBlockState(f.pos());
            if (!st.is(Blocks.CAMPFIRE) || !st.getValue(net.minecraft.world.level.block.CampfireBlock.LIT)) continue;
            for (net.minecraft.server.level.ServerPlayer p : l.players()) {
                if (p.isSpectator() || p.distanceToSqr(f.pos().getX() + 0.5, f.pos().getY() + 0.5, f.pos().getZ() + 0.5) > FIRE_RANGE * FIRE_RANGE) continue;
                warm(l, p);
            }
        }
    }

    /** Régénération I de 10 s, renouvelée tant qu'on reste près du feu. */
    private static void warm(ServerLevel l, net.minecraft.server.level.ServerPlayer p) {
        var cur = p.getEffect(net.minecraft.world.effect.MobEffects.REGENERATION);
        if (cur != null && (cur.getAmplifier() > 0 || cur.getDuration() > 80)) return;
        if (cur == null) l.sendParticles(net.minecraft.core.particles.ParticleTypes.HEART, p.getX(), p.getY() + 2, p.getZ(), 2, 0.3, 0.1, 0.3, 0);
        p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.REGENERATION, 200, 0, true, true));
    }

    /**
     * 2.4 — Feux de la forteresse et de son île (feux de camp et feux d'âme allumés, braseros compris) : même Régénération à 4 blocs,
     * si rien ne sépare le joueur du feu. Pas pendant le combat du Boss (l'arène est entourée de braseros).
     */
    private static void fortressFires(net.minecraft.server.MinecraftServer server) {
        ServerLevel l = server.getLevel(ConquestManager.DIM);
        if (l == null || l.players().isEmpty() || ConquestRun.bossFight()) return;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (net.minecraft.server.level.ServerPlayer p : l.players()) {
            if (p.isSpectator() || !p.isAlive()) continue;
            BlockPos o = p.blockPosition();
            search:
            for (int dy = -1; dy <= 2; dy++)
                for (int dx = -4; dx <= 4; dx++)
                    for (int dz = -4; dz <= 4; dz++) {
                        if (dx * dx + dz * dz > 16) continue;
                        m.set(o.getX() + dx, o.getY() + dy, o.getZ() + dz);
                        if (!l.isLoaded(m)) continue;
                        BlockState st = l.getBlockState(m);
                        if (!(st.getBlock() instanceof net.minecraft.world.level.block.CampfireBlock) || !st.getValue(net.minecraft.world.level.block.CampfireBlock.LIT)) continue;
                        var hit = l.clip(new net.minecraft.world.level.ClipContext(p.getEyePosition(), net.minecraft.world.phys.Vec3.atCenterOf(m),
                                net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, p));
                        if (hit.getType() != net.minecraft.world.phys.HitResult.Type.MISS && !hit.getBlockPos().equals(m)) continue;
                        warm(l, p);
                        break search;
                    }
        }
    }

    private ConquestCamp() {}

    /** Identifiants des établis, dans l'ordre de pose (ceux d'un mod absent sont ignorés). */
    private static final String[] STATIONS = {"minecraft:crafting_table", "minecraft:furnace", "minecraft:anvil", "minecraft:smithing_table",
            "minecraft:grindstone", "irons_spellbooks:inscription_table", "irons_spellbooks:scroll_forge", "irons_spellbooks:arcane_anvil",
            "irons_spellbooks:alchemist_cauldron"};

    /**
     * Pose les établis en ligne (un sur deux, le long de l'axe perpendiculaire à {@code facing}) de part et d'autre de {@code center},
     * en laissant libre le milieu (passage). Chaque établi regarde vers {@code facing}.
     */
    public static void placeStations(ServerLevel l, BlockPos center, Direction facing, boolean skipMiddle) {
        Direction along = facing.getClockWise();
        List<Block> blocks = new ArrayList<>();
        for (String id : STATIONS) {
            Block b = BuiltInRegistries.BLOCK.get(new ResourceLocation(id));
            if (b != Blocks.AIR) blocks.add(b);
        }
        int[] slots = {-2, 2, -4, 4, -6, 6, -8, 8, -10, 10};
        for (int i = 0; i < blocks.size() && i < slots.length; i++) {
            BlockPos p = center.relative(along, slots[i]);
            if (skipMiddle && Math.abs(slots[i]) < 2) continue;
            place(l, p, blocks.get(i), facing);
        }
    }

    /** Pose un établi par son identifiant (rien si le mod est absent). */
    public static void placeOne(ServerLevel l, BlockPos p, String id, Direction facing) {
        Block b = BuiltInRegistries.BLOCK.get(new ResourceLocation(id));
        if (b != Blocks.AIR) place(l, p, b, facing);
    }

    private static void place(ServerLevel l, BlockPos p, Block b, Direction facing) {
        BlockState st = face(b.defaultBlockState(), facing);
        if (st.hasProperty(BlockStateProperties.ATTACH_FACE)) st = st.setValue(BlockStateProperties.ATTACH_FACE, AttachFace.FLOOR);
        if (!l.getBlockState(p.below()).isSolid()) l.setBlock(p.below(), Blocks.SPRUCE_PLANKS.defaultBlockState(), 3);
        l.setBlock(p, st, 3);
        try {
            b.setPlacedBy(l, p, st, null, new ItemStack(b));   // établis sur 2 cases (table d'inscription) : leur seconde moitié
        } catch (Throwable ignored) {
            // établi d'un mod qui exige un poseur : il reste sur une seule case
        }
    }

    /**
     * CAMP DES SURVIVANTS : à l'arrivée de chaque forteresse (à partir de la 2e), une petite île volante accrochée au flanc ouest du pont
     * (garde-corps ouvert, passerelle) : atelier couvert aux établis regroupés en U (dont ceux d'Iron's), feu de camp et bancs, réserves
     * avec le coffre du camp, abri de toile, sapin, lanternes. Effacée avec la forteresse (dans sa boîte, jamais dans celle d'avant).
     */
    public static void buildOutpost(ServerLevel l, BlockPos arrival, String theme) {
        BlockPos c = arrival.offset(-14, -1, -5);   // centre, au niveau des planches du pont (z : −13 … +3 depuis l'arrivée)
        java.util.Random rng = new java.util.Random(arrival.asLong());
        Camp k = new Camp(l, c, theme);
        long seed = rng.nextLong();
        islandShape(k, 0, 0, 12, 7, -99, 10, seed, rng);   // z ≤ +3 depuis l'arrivée, même avec le contour irrégulier
        for (int x = 9; x <= 13; x++) for (int z = -1; z <= 1; z++) k.set(x, 0, z, Blocks.SPRUCE_PLANKS);   // passerelle vers le pont
        for (int x = 3; x <= 8; x++) for (int z = -1; z <= 1; z++) k.set(x, 0, z, k.path());
        // Feu de camp, pierres autour, bancs
        for (int x = 1; x <= 3; x++) for (int z = -1; z <= 1; z++) k.set(x, 0, z, Blocks.COBBLESTONE);
        k.set(2, 1, 0, Blocks.CAMPFIRE);
        addFire(l, c.offset(2, 1, 0));
        BlockPos hallFire = c.offset(2, 1, 0);
        k.log(2, 1, 2, Direction.Axis.X);
        k.log(2, 1, -2, Direction.Axis.X);
        // Atelier couvert à l'ouest : plancher, poteaux, toit de dalles, lanternes
        workshop(k, -9, -4, -3, 4);
        // Réserves (nord-est) : coffre du camp, tonneaux, foin
        k.set(5, 1, -4, Blocks.ENDER_CHEST.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));   // coffre du camp
        k.set(6, 1, -4, Blocks.BARREL); k.set(6, 2, -4, Blocks.BARREL); k.set(7, 1, -4, Blocks.BARREL);
        k.set(6, 1, -5, Blocks.HAY_BLOCK); k.set(7, 1, -5, Blocks.HAY_BLOCK);
        // Abri de toile (sud-est) : couchage sous une toile tendue
        for (int z = 3; z <= 5; z++) {
            k.fence(5, 1, z); k.fence(5, 2, z);
            k.set(5, 3, z, Blocks.BROWN_WOOL); k.set(6, 3, z, Blocks.BROWN_WOOL); k.set(7, 2, z, Blocks.BROWN_WOOL);
            k.set(6, 1, z, z == 4 ? Blocks.RED_CARPET : Blocks.HAY_BLOCK);
        }
        k.tree(9, -3, 5);
        k.lanternPost(-2, -3);
        k.lanternPost(-2, 3);
        k.lanternPost(8, 2);
        flora(k, rng, 12, 7);
        k.flush();
        // Garde-corps du pont ouvert face à la passerelle
        for (int z = -6; z <= -4; z++) for (int y = 2; y >= 0; y--) {   // du haut vers le bas : la lanterne du poteau d'abord, sinon elle tombe
            BlockPos q = arrival.offset(-2, y, z);
            if (l.getBlockState(q).is(Blocks.SPRUCE_FENCE) || l.getBlockState(q).is(Blocks.LANTERN)) l.setBlock(q, Blocks.AIR.defaultBlockState(), 3);
        }
        // Établis regroupés en U dans l'atelier, tournés vers le centre
        stationsU(l, c, new int[][]{{-7, -3, 0}, {-7, -1, 0}, {-7, 1, 0}, {-7, 3, 0}, {-6, -4, 1}, {-4, -4, 1}, {-6, 4, 2}, {-4, 4, 2}, {-5, 0, 0}});
        ConquestHall.at(l, hallFire);   // 2.3 : cercle des étendards autour du feu
    }

    /** Pose les établis aux places données {x, z, sens (0 est, 1 sud, 2 nord, 3 ouest)}, au-dessus du plancher. */
    private static void stationsU(ServerLevel l, BlockPos c, int[][] at) {
        Direction[] dirs = {Direction.EAST, Direction.SOUTH, Direction.NORTH, Direction.WEST};
        int i = 0;
        for (String id : STATIONS) {
            if (i >= at.length) break;
            Block b = BuiltInRegistries.BLOCK.get(new ResourceLocation(id));
            if (b == Blocks.AIR) continue;
            int[] o = at[i++];
            place(l, c.offset(o[0], 1, o[1]), b, dirs[o[2]]);
        }
    }

    /** Atelier couvert : plancher [x0, x1] × [z0, z1], poteaux aux coins, toit de dalles débordant, deux lanternes suspendues. */
    private static void workshop(Camp k, int x0, int z0, int x1, int z1) {
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) k.set(x, 0, z, Blocks.SPRUCE_PLANKS);
        for (int[] q : new int[][]{{x0, z0}, {x0, z1}, {x1, z0}, {x1, z1}}) for (int y = 1; y <= 3; y++) k.fence(q[0], y, q[1]);
        for (int x = x0 - 1; x <= x1 + 1; x++) for (int z = z0 - 1; z <= z1 + 1; z++) k.set(x, 4, z, Blocks.SPRUCE_SLAB);
        k.lanternHanging((x0 + x1) / 2, 3, z0 + 2);
        k.lanternHanging((x0 + x1) / 2, 3, z1 - 2);
    }

    /**
     * Île volante d'un camp : ellipse ({@code rx}, {@code rz}) au contour irrégulier autour de ({@code ox}, {@code oz}), coupée net au nord
     * de {@code zCut} (−99 = pas de coupe), épaisse de {@code depth} au centre, dessus d'herbe (terre grossière par endroits).
     */
    private static void islandShape(Camp k, int ox, int oz, double rx, double rz, int zCut, double depth, long seed, java.util.Random rng) {
        com.wavesurvivor.horde.conquest.gen.IslandShaper.Out out = k.out();
        BlockState[] soil = com.wavesurvivor.horde.conquest.gen.FortressGen.soilOf(k.theme);   // 2.3.1 : matières de la forteresse voisine
        for (int x = ox - (int) (rx * 1.2) - 1; x <= ox + (int) (rx * 1.2) + 1; x++)
            for (int z = oz - (int) (rz * 1.2) - 1; z <= oz + (int) (rz * 1.2) + 1; z++) {
                if (z < zCut) continue;
                double r = com.wavesurvivor.horde.conquest.gen.IslandShaper.rim(Math.atan2(z - oz, x - ox), seed);
                double e = Math.hypot((x - ox) / rx, (z - oz) / rz) / r;
                if (e > 1) continue;
                com.wavesurvivor.horde.conquest.gen.IslandShaper.column(out, x, z, 1, 1 - e, depth, seed, rng,
                        com.wavesurvivor.horde.conquest.gen.IslandDecor.soil(k.theme, x, z, seed, soil[0]), soil[1], soil[2], soil[3]);
                k.ground.add(BlockPos.asLong(x, 0, z));
            }
    }

    /** Plantes du thème sur le sol naturel libre, par nappes (une plante ne va que sur un sol qui la porte). */
    private static void flora(Camp k, java.util.Random rng, int rx, int rz) {
        long s = k.a.asLong();
        for (int x = -rx - 4; x <= rx + 4; x++)
            for (int z = -rz - 4; z <= rz + 4; z++) {
                if (!k.natural(x, z) || !k.free(x, 1, z)) continue;
                double m = com.wavesurvivor.horde.conquest.gen.IslandShaper.noise(x * 0.16, z * 0.16, s);
                if (rng.nextDouble() > (m - 0.3) * 0.6) continue;
                BlockState g = k.blocks.get(k.a.offset(x, 0, z).asLong());
                boolean earth = g.is(Blocks.GRASS_BLOCK) || g.is(Blocks.MOSS_BLOCK) || g.is(Blocks.PODZOL) || g.is(Blocks.COARSE_DIRT) || g.is(Blocks.ROOTED_DIRT);
                Block[] pool = switch (k.theme) {
                    case "frost" -> earth ? new Block[]{Blocks.FERN, Blocks.DEAD_BUSH} : g.is(Blocks.SNOW_BLOCK) ? new Block[]{Blocks.SNOW} : null;
                    case "nether" -> g.is(Blocks.CRIMSON_NYLIUM) ? new Block[]{Blocks.CRIMSON_ROOTS, Blocks.CRIMSON_ROOTS, Blocks.CRIMSON_FUNGUS} : null;
                    case "desert" -> g.is(Blocks.SAND) || earth ? new Block[]{Blocks.DEAD_BUSH} : null;
                    case "rift" -> g.is(Blocks.AMETHYST_BLOCK) || g.is(Blocks.CALCITE) ? new Block[]{Blocks.AMETHYST_CLUSTER, Blocks.SMALL_AMETHYST_BUD} : null;
                    case "ruins" -> earth ? new Block[]{Blocks.FERN, Blocks.FERN, Blocks.GRASS, Blocks.LILY_OF_THE_VALLEY, Blocks.MOSS_CARPET} : null;
                    default -> earth ? new Block[]{Blocks.GRASS, Blocks.GRASS, Blocks.GRASS, Blocks.FERN, Blocks.DANDELION, Blocks.POPPY, Blocks.CORNFLOWER} : null;
                };
                if (pool != null) k.set(x, 1, z, pool[rng.nextInt(pool.length)]);
            }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static BlockState face(BlockState st, Direction d) {
        for (Property<?> pr : st.getProperties()) {
            if (pr instanceof DirectionProperty dp && pr.getName().equals("facing") && dp.getPossibleValues().contains(d)) return st.setValue(dp, d);
        }
        return st;
    }

    /**
     * Plateforme de départ : un CAMPEMENT sur une île volante (bord nord coupé net : le pont de la forteresse 1 y arrive).
     * Sentier et point d'arrivée, place du feu de camp avec bancs, atelier couvert au sud (établis regroupés en U), réserves sous un
     * appentis à l'ouest (coffre du camp), deux tentes au nord, coin du bûcheron à l'est, lanternes, bannière, rochers, herbes et fleurs.
     */
    public static void buildArrival(ServerLevel l, BlockPos a, String theme) {
        java.util.Random rng = new java.util.Random(a.asLong());
        Camp c = new Camp(l, a, theme);
        islandShape(c, 0, 5, 17, 14, -7, 16, rng.nextLong(), rng);
        for (int z = -7; z <= 1; z++) for (int x = -1; x <= 1; x++) c.set(x, 0, z, c.path());   // sentier vers le pont
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) c.set(x, 0, z, Blocks.PACKED_MUD);   // point d'arrivée
        // Place du feu de camp
        for (int x = -2; x <= 2; x++) for (int z = 3; z <= 7; z++) if (Math.abs(x) + Math.abs(z - 5) <= 3) c.set(x, 0, z, Blocks.COBBLESTONE);
        c.set(0, 0, 5, Blocks.MOSSY_COBBLESTONE);
        c.set(0, 1, 5, Blocks.CAMPFIRE);
        addFire(l, a.offset(0, 1, 5));
        BlockPos hallFire = a.offset(0, 1, 5);
        c.log(-3, 1, 5, Direction.Axis.Z); c.log(-3, 1, 4, Direction.Axis.Z);
        c.log(3, 1, 5, Direction.Axis.Z); c.log(3, 1, 6, Direction.Axis.Z);
        c.log(0, 1, 8, Direction.Axis.X); c.log(-1, 1, 8, Direction.Axis.X);
        for (int z = 2; z <= 10; z++) for (int x = -1; x <= 1; x++) if (c.natural(x, z)) c.set(x, 0, z, c.path());
        // Atelier couvert au sud
        workshop(c, -7, 11, 7, 15);
        // Réserves sous un appentis (ouest) : coffre du camp, coffre, tonneaux, foin, composteur
        for (int z = 2; z <= 7; z++) {
            c.fence(-12, 1, z); c.fence(-12, 2, z);
            c.set(-12, 3, z, Blocks.BROWN_WOOL); c.set(-11, 3, z, Blocks.BROWN_WOOL); c.set(-10, 3, z, Blocks.BROWN_WOOL);
            c.set(-9, 2, z, Blocks.BROWN_WOOL);
            for (int x = -12; x <= -9; x++) c.set(x, 0, z, Blocks.SPRUCE_PLANKS);
        }
        c.set(-9, 1, 4, Blocks.ENDER_CHEST.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));   // coffre du camp (réserve de la partie)
        c.chest(-9, 1, 5, Direction.EAST);
        c.set(-11, 1, 3, Blocks.BARREL); c.set(-11, 2, 3, Blocks.BARREL); c.set(-11, 1, 4, Blocks.BARREL);
        c.set(-11, 1, 5, Blocks.COMPOSTER);
        c.set(-11, 1, 6, Blocks.HAY_BLOCK); c.set(-10, 1, 6, Blocks.HAY_BLOCK); c.set(-11, 2, 6, Blocks.HAY_BLOCK);
        // Deux tentes au nord, ouvertes vers le sud
        c.tent(-8, -4, Blocks.RED_WOOL, Blocks.WHITE_WOOL);
        c.tent(8, -4, Blocks.GREEN_WOOL, Blocks.WHITE_WOOL);
        // Coin du bûcheron (est) : sapins, souche, bûches empilées
        c.tree(12, 3, 6);
        c.tree(14, 9, 5);
        c.log(10, 1, 6, Direction.Axis.Y); c.set(10, 2, 6, Blocks.SPRUCE_SLAB);
        c.log(10, 1, 8, Direction.Axis.X); c.log(11, 1, 8, Direction.Axis.X); c.log(10, 2, 8, Direction.Axis.X);
        // Lanternes, bannière de la compagnie, rochers moussus
        c.lanternPost(-2, -5);
        c.lanternPost(2, -5);
        c.lanternPost(-4, 2);
        c.lanternPost(4, 2);
        c.lanternPost(-9, 10);
        c.lanternPost(9, 10);
        for (int y = 1; y <= 3; y++) c.fence(3, y, -2);
        c.set(3, 4, -2, Blocks.RED_BANNER);
        for (int[] r : new int[][]{{-14, 12}, {13, 15}, {-6, 17}}) {
            if (!c.natural(r[0], r[1])) continue;
            boolean green = "stone".equals(c.theme) || "ruins".equals(c.theme);
            BlockState rock = com.wavesurvivor.horde.conquest.gen.FortressGen.soilOf(c.theme)[2];
            c.set(r[0], 1, r[1], green ? Blocks.MOSSY_COBBLESTONE.defaultBlockState() : rock);
            c.set(r[0] + 1, 1, r[1], green ? Blocks.COBBLESTONE.defaultBlockState() : rock);
            c.set(r[0], 1, r[1] + 1, green ? Blocks.MOSSY_COBBLESTONE.defaultBlockState() : rock);
            if (green) c.set(r[0], 2, r[1], Blocks.MOSSY_COBBLESTONE_SLAB);
        }
        flora(c, rng, 17, 18);
        c.flush();
        // 2.2 — Établis de l'atelier : disposition de Yoann (fond = sud, côtés est et ouest), blocs d'un mod absent ignorés
        for (String[] e : ARRIVAL_STATIONS) {
            String[] xyz = e[0].split(",");
            placeState(l, a.offset(Integer.parseInt(xyz[0]), 1, Integer.parseInt(xyz[1])), e[1]);
        }
        ConquestHall.at(l, hallFire);   // 2.3 : cercle des étendards autour du feu
    }

    /** Atelier du campement de départ : {« x,z », état du bloc}. */
    private static final String[][] ARRIVAL_STATIONS = {
            {"7,12", "minecraft:smoker[facing=west]"}, {"7,13", "minecraft:smoker[facing=west]"}, {"7,14", "minecraft:smoker[facing=west]"},
            {"6,15", "minecraft:blast_furnace[facing=north]"}, {"5,15", "minecraft:blast_furnace[facing=north]"},
            {"3,15", "minecraft:crafting_table"}, {"2,15", "minecraft:furnace[facing=north]"}, {"1,15", "minecraft:furnace[facing=north]"},
            {"0,15", "minecraft:anvil[facing=west]"}, {"-1,15", "minecraft:smithing_table"}, {"-2,15", "minecraft:grindstone[face=floor,facing=south]"},
            {"-5,15", "irons_spellbooks:arcane_anvil[facing=west]"}, {"-6,15", "irons_spellbooks:alchemist_cauldron"},
            {"-7,14", "irons_spellbooks:inscription_table[facing=east,type=left]"}, {"-7,13", "irons_spellbooks:inscription_table[facing=east,type=right]"},
            {"-7,12", "irons_spellbooks:scroll_forge[facing=east]"}};

    /** Pose un bloc décrit par « id[prop=valeur,…] » (rien si le mod est absent ; propriétés inconnues ignorées). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void placeState(ServerLevel l, BlockPos p, String spec) {
        int br = spec.indexOf('[');
        ResourceLocation id = ResourceLocation.tryParse(br < 0 ? spec : spec.substring(0, br));
        if (id == null || !BuiltInRegistries.BLOCK.containsKey(id)) return;
        Block b = BuiltInRegistries.BLOCK.get(id);
        BlockState st = b.defaultBlockState();
        if (br >= 0) for (String kv : spec.substring(br + 1, spec.length() - 1).split(",")) {
            String[] q = kv.split("=");
            if (q.length != 2) continue;
            Property pr = b.getStateDefinition().getProperty(q[0]);
            if (pr == null) continue;
            java.util.Optional v = pr.getValue(q[1]);
            if (v.isPresent()) st = st.setValue(pr, (Comparable) v.get());
        }
        if (!l.getBlockState(p.below()).isSolid()) l.setBlock(p.below(), Blocks.SPRUCE_PLANKS.defaultBlockState(), 3);
        l.setBlock(p, st, 3);
    }

    /** Petit outil de pose du campement (blocs posés par couches de y croissant : le sol d'abord). */
    private static final class Camp {
        final ServerLevel l;
        final BlockPos a;
        final java.util.Map<Long, BlockState> blocks = new java.util.LinkedHashMap<>();

        /** Thème de la forteresse voisine (matières du sol, sentier, arbres, plantes). */
        final String theme;
        /** Cases de sol naturel posées par {@link #islandShape}. */
        final java.util.Set<Long> ground = new java.util.HashSet<>();

        Camp(ServerLevel l, BlockPos a, String theme) { this.l = l; this.a = a; this.theme = theme == null ? "stone" : theme; }

        /** Sol naturel encore visible (ni sentier, ni plancher, ni foyer). */
        boolean natural(int x, int z) {
            BlockState s = blocks.get(a.offset(x, 0, z).asLong());
            return s != null && ground.contains(BlockPos.asLong(x, 0, z)) && !s.equals(path()) && !s.is(Blocks.SPRUCE_PLANKS) && !s.is(Blocks.PACKED_MUD)
                    && !s.is(Blocks.COBBLESTONE) && !s.is(Blocks.MOSSY_COBBLESTONE);
        }

        BlockState path() {
            return (switch (theme) {
                case "frost" -> Blocks.GRAVEL;
                case "nether" -> Blocks.BLACKSTONE;
                case "desert" -> Blocks.CUT_SANDSTONE;
                case "rift" -> Blocks.PURPUR_BLOCK;
                default -> Blocks.DIRT_PATH;
            }).defaultBlockState();
        }

        /** Arbre du thème (tronc de {@code h}) : sapin, champignon géant, palmier, gerbe de cristaux, chêne moussu. */
        void tree(int x, int z, int h) {
            if (!natural(x, z)) return;
            switch (theme) {
                case "nether" -> {
                    for (int y = 1; y <= h; y++) set(x, y, z, Blocks.CRIMSON_STEM);
                    for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++)
                        if (Math.abs(dx) + Math.abs(dz) <= 3) leaf(x + dx, h + (Math.abs(dx) + Math.abs(dz) == 3 ? 0 : 1), z + dz, dx == 1 && dz == 1 ? Blocks.SHROOMLIGHT : Blocks.NETHER_WART_BLOCK);
                }
                case "desert" -> {
                    for (int y = 1; y <= h; y++) set(x, y, z, Blocks.JUNGLE_LOG);
                    leaf(x, h + 1, z, Blocks.JUNGLE_LEAVES);
                    for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) for (int n = 1; n <= 3; n++) leaf(x + d[0] * n, h + (n == 3 ? 0 : 1), z + d[1] * n, Blocks.JUNGLE_LEAVES);
                }
                case "rift" -> {
                    for (int y = 1; y < h; y++) set(x, y, z, Blocks.AMETHYST_BLOCK);
                    set(x, h, z, Blocks.AMETHYST_CLUSTER);
                    leaf(x + 1, 1, z, Blocks.AMETHYST_BLOCK); leaf(x + 1, 2, z, Blocks.AMETHYST_CLUSTER);
                    leaf(x, 1, z - 1, Blocks.CRYING_OBSIDIAN);
                }
                case "ruins" -> {
                    for (int y = 1; y <= h; y++) set(x, y, z, Blocks.OAK_LOG);
                    for (int dx = -2; dx <= 2; dx++) for (int dy = -1; dy <= 2; dy++) for (int dz = -2; dz <= 2; dz++)
                        if (dx * dx + dy * dy + dz * dz <= 6) leaf(x + dx, h + dy, z + dz, (dx + dz + dy) % 3 == 0 ? Blocks.FLOWERING_AZALEA_LEAVES : Blocks.AZALEA_LEAVES);
                }
                default -> spruce(x, z, h);
            }
        }

        private void leaf(int x, int y, int z, Block b) {
            if (!free(x, y, z)) return;
            BlockState s = b.defaultBlockState();
            set(x, y, z, s.hasProperty(BlockStateProperties.PERSISTENT) ? s.setValue(BlockStateProperties.PERSISTENT, true) : s);
        }

        void set(int x, int y, int z, Block b) { set(x, y, z, b.defaultBlockState()); }

        void set(int x, int y, int z, BlockState s) { blocks.put(a.offset(x, y, z).asLong(), s); }

        boolean free(int x, int y, int z) { return !blocks.containsKey(a.offset(x, y, z).asLong()); }

        /** Sortie du façonneur d'îles (relative au centre du camp). */
        com.wavesurvivor.horde.conquest.gen.IslandShaper.Out out() {
            return new com.wavesurvivor.horde.conquest.gen.IslandShaper.Out() {
                @Override
                public void set(int x, int y, int z, BlockState st) { Camp.this.set(x, y, z, st); }

                @Override
                public boolean empty(int x, int y, int z) { return free(x, y, z); }
            };
        }

        boolean is(int x, int y, int z, Block b) {
            BlockState s = blocks.get(a.offset(x, y, z).asLong());
            return s != null && s.is(b);
        }

        void fence(int x, int y, int z) { set(x, y, z, Blocks.SPRUCE_FENCE); }

        void log(int x, int y, int z, Direction.Axis axis) { set(x, y, z, Blocks.SPRUCE_LOG.defaultBlockState().setValue(BlockStateProperties.AXIS, axis)); }

        void chest(int x, int y, int z, Direction d) { set(x, y, z, Blocks.CHEST.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, d)); }

        void lanternPost(int x, int z) {
            fence(x, 1, z);
            fence(x, 2, z);
            set(x, 3, z, Blocks.LANTERN);
        }

        void lanternHanging(int x, int y, int z) { set(x, y, z, Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING, true)); }

        /** Grande tente en A (5 de large, 5 de long le long de z), fond fermé au nord, entrée au sud : plancher, couchages, piquets. */
        void tent(int cx, int z0, Block wool, Block trim) {
            for (int dz = 0; dz < 5; dz++) {
                int z = z0 + dz;
                set(cx - 2, 1, z, wool); set(cx + 2, 1, z, wool);
                set(cx - 1, 2, z, wool); set(cx + 1, 2, z, wool);
                set(cx, 3, z, trim);
            }
            for (int x = cx - 1; x <= cx + 1; x++) set(x, 1, z0, wool);
            set(cx, 2, z0, wool);
            for (int x = cx - 1; x <= cx + 1; x++) for (int dz = 1; dz < 5; dz++) set(x, 0, z0 + dz, Blocks.SPRUCE_PLANKS);
            set(cx - 1, 1, z0 + 1, Blocks.RED_CARPET); set(cx - 1, 1, z0 + 2, Blocks.RED_CARPET);
            set(cx + 1, 1, z0 + 1, Blocks.LIGHT_GRAY_CARPET); set(cx + 1, 1, z0 + 2, Blocks.LIGHT_GRAY_CARPET);
            set(cx, 1, z0 + 1, Blocks.BARREL);
            set(cx, 1, z0 + 3, Blocks.BROWN_CARPET);
            fence(cx - 3, 1, z0 + 5); fence(cx + 3, 1, z0 + 5);   // piquets
            fence(cx - 3, 1, z0 - 1); fence(cx + 3, 1, z0 - 1);
            lanternHanging(cx, 2, z0 + 3);
        }

        void spruce(int x, int z, int h) {
            for (int y = 1; y <= h; y++) log(x, y, z, Direction.Axis.Y);
            BlockState leaves = Blocks.SPRUCE_LEAVES.defaultBlockState().setValue(BlockStateProperties.PERSISTENT, true);
            for (int y = 2; y <= h + 1; y++) {
                int r = y <= h - 2 ? 2 : y <= h ? 1 : 0;
                for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++)
                    if ((dx != 0 || dz != 0 || y > h) && Math.abs(dx) + Math.abs(dz) <= r + 1 && free(x + dx, y, z + dz)) set(x + dx, y, z + dz, leaves);
            }
        }

        /** Pose : couches de y croissant (les appuis d'abord), voisins mis à jour (barrières raccordées). */
        void flush() {
            blocks.entrySet().stream().sorted((p, q) -> Integer.compare(BlockPos.of(p.getKey()).getY(), BlockPos.of(q.getKey()).getY()))
                    .forEach(e -> l.setBlock(BlockPos.of(e.getKey()), e.getValue(), 3));
        }
    }

    /** Zone à effacer avec le campement de départ (île comprise). */
    public static BlockPos min(BlockPos a) { return a.offset(-22, -46, -9); }

    public static BlockPos max(BlockPos a) { return a.offset(22, 10, 23); }
}
