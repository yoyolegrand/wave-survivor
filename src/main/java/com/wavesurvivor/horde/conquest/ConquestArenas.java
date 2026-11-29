package com.wavesurvivor.horde.conquest;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.i18n.WSLang;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * 2.2 — ARÈNES DE BOSS : un boss de Conquête peut se battre dans une arène construite à partir d'une structure (la nôtre ou celle d'un
 * autre mod, chargée depuis le mod installé comme {@code /place structure} : rien n'est copié), posée dans une zone à part de la dimension
 * et reliée par un portail. Règles de la Conquête : liste {@code arenas} ; boss : champ {@code arena}.
 * <p>
 * Une arène = { id, requiresMod, source : { type : structure | template | templates, id, rotation, offset, parts : [{ id, offset, rotation }] },
 * foundation, playerSpawn : "auto" | [dx, dy, dz], bossSpawn : "center" | [dx, dy, dz], strip : { containers, spawners, blocks, entities } }.
 * La pose se fait en tâche de fond, quelques chunks par tick (chargement forcé), puis le nettoyage, le socle et les points d'apparition.
 */
@Mod.EventBusSubscriber(modid = WaveSurvivorMod.MODID)
public final class ConquestArenas {

    private ConquestArenas() {}

    /** Emplacement des arènes de partie, loin des forteresses (réutilisé et vidé avant chaque pose). */
    public static final int SLOT_X = 2_000_000, SLOT_Z = 0, SLOT_Y = 64;
    private static final int CHUNKS_PER_TICK = 2;

    // ─── Réglages ───

    /** Arènes des règles de la Conquête (liste vide si aucune). */
    public static List<JsonObject> all() {
        List<JsonObject> out = new ArrayList<>();
        JsonArray a = ConquestRules.cfg().arenas;
        if (a != null) for (JsonElement e : a) if (e.isJsonObject() && e.getAsJsonObject().has("id")) out.add(e.getAsJsonObject());
        return out;
    }

    public static JsonObject find(String id) {
        if (id == null || id.isBlank()) return null;
        for (JsonObject o : all()) if (o.get("id").getAsString().equalsIgnoreCase(id.trim())) return o;
        return null;
    }

    /** L'arène existe et son mod est installé. */
    public static boolean usable(JsonObject a) {
        if (a == null) return false;
        String mod = a.has("requiresMod") ? a.get("requiresMod").getAsString().trim() : "";
        return mod.isEmpty() || ModList.get().isLoaded(mod);
    }

    // ─── Pose ───

    /** Une pose en cours (ou terminée) : boîte, chunks à traiter, points d'apparition. */
    public static final class Job {
        final ServerLevel level;
        final JsonObject cfg;
        final String id;
        StructureStart start;
        final List<Object[]> templates = new ArrayList<>();   // {StructureTemplate, BlockPos, StructurePlaceSettings}
        public BoundingBox box;
        BoundingBox clearBox, oldBox;
        final ArrayDeque<ChunkPos> clear = new ArrayDeque<>(), place = new ArrayDeque<>(), finish = new ArrayDeque<>();
        final Set<ChunkPos> forced = new LinkedHashSet<>();
        public BlockPos playerSpawn, bossSpawn;
        public boolean done, failed;
        public String error;
        final Consumer<Job> onDone;
        final Set<Block> stripBlocks = new HashSet<>();
        boolean stripContainers, stripSpawners, stripEntities;
        BlockState foundation;
        int templatesPlaced;

        Job(ServerLevel level, JsonObject cfg, Consumer<Job> onDone) {
            this.level = level;
            this.cfg = cfg;
            this.id = cfg.get("id").getAsString();
            this.onDone = onDone;
        }

        public boolean ready() { return done && !failed; }

        /** Le point est-il dans l'arène (boîte agrandie de {@code margin}) ? */
        public boolean contains(double x, double y, double z, int margin) {
            return box != null && x >= box.minX() - margin && x <= box.maxX() + 1 + margin && y >= box.minY() - margin && y <= box.maxY() + 1 + margin
                    && z >= box.minZ() - margin && z <= box.maxZ() + 1 + margin;
        }
    }

    private static final List<Job> JOBS = new ArrayList<>();
    /** Arène de la partie en cours (null = aucune) et boîte de la précédente (vidée avant la pose suivante). */
    private static Job game;
    private static BoundingBox lastGameBox;

    public static Job game() { return game; }

    /** Pose l'arène de la partie (zone à part de la dimension de la Conquête). */
    public static Job prepareGame(ServerLevel conquestLevel, JsonObject cfg) {
        releaseGame();
        game = start(conquestLevel, cfg, new BlockPos(SLOT_X, SLOT_Y, SLOT_Z), lastGameBox, j -> {
            if (j.failed) WaveSurvivorMod.LOGGER.warn("[Conquête] Arène « {} » impossible : {}", j.id, j.error);
        });
        if (game != null && game.box != null) lastGameBox = game.box;
        return game;
    }

    /** Fin du combat / de la forteresse / de la partie : chunks libérés (l'arène sera reposée à neuf la prochaine fois). */
    public static void releaseGame() {
        if (game != null) {
            JOBS.remove(game);
            unforce(game);
        }
        game = null;
    }

    /** Commence une pose. @param oldBox boîte à vider aussi (arène précédente au même emplacement), peut être null. */
    public static Job start(ServerLevel level, JsonObject cfg, BlockPos origin, BoundingBox oldBox, Consumer<Job> onDone) {
        Job j = new Job(level, cfg, onDone);
        try {
            JsonObject src = cfg.has("source") && cfg.get("source").isJsonObject() ? cfg.getAsJsonObject("source") : new JsonObject();
            String type = src.has("type") ? src.get("type").getAsString() : "structure";
            switch (type) {
                case "template" -> addTemplate(j, src, origin);
                case "templates" -> {
                    if (src.has("parts")) for (JsonElement e : src.getAsJsonArray("parts")) addTemplate(j, e.getAsJsonObject(), origin);
                }
                default -> {
                    ResourceLocation rl = new ResourceLocation(src.get("id").getAsString());
                    Structure s = level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(rl);
                    if (s == null) throw new IllegalStateException("structure inconnue " + rl);
                    ChunkGenerator gen = level.getChunkSource().getGenerator();
                    StructureStart st = s.generate(level.registryAccess(), gen, gen.getBiomeSource(), level.getChunkSource().randomState(),
                            level.getStructureManager(), level.getSeed(), new ChunkPos(origin), 0, level, b -> true);
                    if (!st.isValid()) throw new IllegalStateException("la structure " + rl + " n'a pas pu être générée ici");
                    j.start = st;
                    j.box = st.getBoundingBox();
                }
            }
            if (j.box == null) throw new IllegalStateException("source vide");
            JsonObject strip = cfg.has("strip") && cfg.get("strip").isJsonObject() ? cfg.getAsJsonObject("strip") : new JsonObject();
            j.stripContainers = !strip.has("containers") || strip.get("containers").getAsBoolean();
            j.stripSpawners = !strip.has("spawners") || strip.get("spawners").getAsBoolean();
            j.stripEntities = !strip.has("entities") || strip.get("entities").getAsBoolean();
            if (strip.has("blocks")) for (JsonElement e : strip.getAsJsonArray("blocks")) {
                ResourceLocation rl = ResourceLocation.tryParse(e.getAsString());
                if (rl != null && net.minecraft.core.registries.BuiltInRegistries.BLOCK.containsKey(rl))
                    j.stripBlocks.add(net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(rl));
            }
            if (cfg.has("foundation") && !cfg.get("foundation").getAsString().isBlank()) {
                ResourceLocation rl = ResourceLocation.tryParse(cfg.get("foundation").getAsString());
                if (rl != null && net.minecraft.core.registries.BuiltInRegistries.BLOCK.containsKey(rl))
                    j.foundation = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(rl).defaultBlockState();
            }
            // Boîte à vider : la nouvelle (agrandie du socle) et l'ancienne
            BoundingBox b = j.box;
            j.clearBox = new BoundingBox(b.minX() - 1, b.minY() - 4, b.minZ() - 1, b.maxX() + 1, b.maxY() + 1, b.maxZ() + 1);
            Set<ChunkPos> clearChunks = chunks(j.clearBox);
            if (oldBox != null) clearChunks.addAll(chunks(oldBox));
            j.clear.addAll(clearChunks);
            j.place.addAll(chunks(j.box));
            j.finish.addAll(chunks(j.box));
            for (ChunkPos cp : clearChunks) force(j, cp);
            for (ChunkPos cp : chunks(j.box)) force(j, cp);
            // l'ancienne boîte est vidée elle aussi (même chunk par chunk)
            j.oldBox = oldBox;
        } catch (Throwable t) {
            j.failed = true;
            j.done = true;
            j.error = t.getMessage() == null ? t.toString() : t.getMessage();
            unforce(j);
            if (onDone != null) onDone.accept(j);
            return j;
        }
        JOBS.add(j);
        return j;
    }

    private static void addTemplate(Job j, JsonObject o, BlockPos origin) {
        ResourceLocation rl = new ResourceLocation(o.get("id").getAsString());
        StructureTemplate t = j.level.getStructureManager().get(rl).orElseThrow(() -> new IllegalStateException("gabarit inconnu " + rl));
        Rotation rot = Rotation.NONE;
        if (o.has("rotation")) try { rot = Rotation.valueOf(o.get("rotation").getAsString().toUpperCase(java.util.Locale.ROOT)); } catch (Exception ignored) { }
        int[] off = vec(o, "offset");
        BlockPos at = origin.offset(off[0], off[1], off[2]);
        StructurePlaceSettings set = new StructurePlaceSettings().setRotation(rot).setIgnoreEntities(true);
        BoundingBox bb = t.getBoundingBox(set, at);
        j.templates.add(new Object[]{t, at, set});
        j.box = j.box == null ? bb : BoundingBox.encapsulatingBoxes(List.of(j.box, bb)).orElse(bb);
    }

    private static int[] vec(JsonObject o, String k) {
        if (o == null || !o.has(k) || !o.get(k).isJsonArray() || o.getAsJsonArray(k).size() < 3) return new int[]{0, 0, 0};
        JsonArray a = o.getAsJsonArray(k);
        return new int[]{a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt()};
    }

    private static Set<ChunkPos> chunks(BoundingBox b) {
        Set<ChunkPos> out = new LinkedHashSet<>();
        for (int cx = b.minX() >> 4; cx <= b.maxX() >> 4; cx++)
            for (int cz = b.minZ() >> 4; cz <= b.maxZ() >> 4; cz++) out.add(new ChunkPos(cx, cz));
        return out;
    }

    private static void force(Job j, ChunkPos cp) {
        if (j.forced.add(cp)) j.level.setChunkForced(cp.x, cp.z, true);
    }

    private static void unforce(Job j) {
        for (ChunkPos cp : j.forced) j.level.setChunkForced(cp.x, cp.z, false);
        j.forced.clear();
    }

    // ─── Tâche de fond ───

    @SubscribeEvent
    public static void onTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || JOBS.isEmpty()) return;
        for (Job j : new ArrayList<>(JOBS)) {
            try {
                step(j);
            } catch (Throwable t) {
                j.failed = true;
                j.done = true;
                j.error = t.toString();
                WaveSurvivorMod.LOGGER.error("[Conquête] Pose de l'arène « {} » interrompue", j.id, t);
            }
            if (j.done) {
                JOBS.remove(j);
                if (j != game) unforce(j);   // arène de test : chunks libérés ; arène de partie : gardés pendant le combat
                if (j.onDone != null) j.onDone.accept(j);
            }
        }
    }

    private static void step(Job j) {
        for (int n = 0; n < CHUNKS_PER_TICK; n++) {
            if (!j.clear.isEmpty()) { clearChunk(j, j.clear.poll()); continue; }
            if (!j.place.isEmpty()) {
                ChunkPos cp = j.place.poll();
                if (j.start != null) {
                    BoundingBox cb = new BoundingBox(cp.getMinBlockX(), j.level.getMinBuildHeight(), cp.getMinBlockZ(),
                            cp.getMaxBlockX(), j.level.getMaxBuildHeight(), cp.getMaxBlockZ());
                    j.start.placeInChunk(j.level, j.level.structureManager(), j.level.getChunkSource().getGenerator(), j.level.getRandom(), cb, cp);
                } else if (j.templatesPlaced == 0) {   // gabarits : posés d'un coup (tailles modestes)
                    for (Object[] t : j.templates)
                        ((StructureTemplate) t[0]).placeInWorld(j.level, (BlockPos) t[1], (BlockPos) t[1], (StructurePlaceSettings) t[2], j.level.getRandom(), 2);
                    j.templatesPlaced = j.templates.size();
                }
                continue;
            }
            if (!j.finish.isEmpty()) { finishChunk(j, j.finish.poll()); continue; }
            // Terminé : monstres de la structure retirés, points d'apparition
            if (j.stripEntities) {
                AABB box = AABB.of(j.box).inflate(4);
                for (Entity en : j.level.getEntitiesOfClass(Entity.class, box, x -> x instanceof Mob || x instanceof net.minecraft.world.entity.item.ItemEntity))
                    en.discard();
            }
            j.playerSpawn = spawnPoint(j, "playerSpawn", true);
            j.bossSpawn = spawnPoint(j, "bossSpawn", false);
            j.done = true;
            return;
        }
    }

    /** Vide (air) la partie de la boîte à vider (et de l'ancienne) dans ce chunk. */
    private static void clearChunk(Job j, ChunkPos cp) {
        for (BoundingBox b : j.oldBox != null ? List.of(j.clearBox, j.oldBox) : List.of(j.clearBox)) {
            int x0 = Math.max(b.minX(), cp.getMinBlockX()), x1 = Math.min(b.maxX(), cp.getMaxBlockX());
            int z0 = Math.max(b.minZ(), cp.getMinBlockZ()), z1 = Math.min(b.maxZ(), cp.getMaxBlockZ());
            if (x0 > x1 || z0 > z1) continue;
            BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
            for (int x = x0; x <= x1; x++)
                for (int z = z0; z <= z1; z++)
                    for (int y = Math.max(b.minY(), j.level.getMinBuildHeight()); y <= Math.min(b.maxY(), j.level.getMaxBuildHeight() - 1); y++) {
                        m.set(x, y, z);
                        if (j.level.getBlockState(m).isAir()) continue;
                        BlockEntity be = j.level.getBlockEntity(m);
                        if (be instanceof Container c) c.clearContent();   // rien ne tombe au sol
                        j.level.setBlock(m, Blocks.AIR.defaultBlockState(), 2 | 16 | 32);
                    }
        }
    }

    /** Nettoyage (coffres, générateurs, blocs listés) et socle sous l'arène, dans ce chunk. */
    private static void finishChunk(Job j, ChunkPos cp) {
        BoundingBox b = j.box;
        LevelChunk ch = j.level.getChunk(cp.x, cp.z);
        for (BlockEntity be : new ArrayList<>(ch.getBlockEntities().values())) {
            BlockPos p = be.getBlockPos();
            if (!b.isInside(p)) continue;
            if (j.stripSpawners && (be instanceof SpawnerBlockEntity)) { j.level.setBlock(p, Blocks.AIR.defaultBlockState(), 2 | 16 | 32); continue; }
            if (j.stripContainers && be instanceof Container c) { c.clearContent(); be.setChanged(); }
        }
        int x0 = Math.max(b.minX(), cp.getMinBlockX()), x1 = Math.min(b.maxX(), cp.getMaxBlockX());
        int z0 = Math.max(b.minZ(), cp.getMinBlockZ()), z1 = Math.min(b.maxZ(), cp.getMaxBlockZ());
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++) {
                int lowest = Integer.MAX_VALUE;
                for (int y = b.minY(); y <= b.maxY(); y++) {
                    m.set(x, y, z);
                    BlockState s = j.level.getBlockState(m);
                    if (s.isAir()) continue;
                    if ((!j.stripBlocks.isEmpty() && j.stripBlocks.contains(s.getBlock())) || (j.stripSpawners && s.is(Blocks.SPAWNER))) {
                        j.level.setBlock(m, Blocks.AIR.defaultBlockState(), 2 | 16 | 32);
                        continue;
                    }
                    if (lowest == Integer.MAX_VALUE && s.getFluidState().isEmpty()) lowest = y;
                }
                if (j.foundation != null && lowest != Integer.MAX_VALUE)
                    for (int y = lowest - 1; y >= b.minY() - 3; y--) {
                        m.set(x, y, z);
                        if (j.level.getBlockState(m).isAir()) j.level.setBlock(m, j.foundation, 2 | 16);
                    }
            }
    }

    // ─── Points d'apparition ───

    /** Joueur : « auto » = bord sud de l'arène face au centre ; boss : « center » = centre de la boîte, premier sol. Ou [dx, dy, dz]. */
    private static BlockPos spawnPoint(Job j, String key, boolean player) {
        BoundingBox b = j.box;
        if (j.cfg.has(key) && j.cfg.get(key).isJsonArray()) {
            int[] v = vec(j.cfg, key);
            return new BlockPos(b.minX() + v[0], b.minY() + v[1], b.minZ() + v[2]);
        }
        int cx = (b.minX() + b.maxX()) / 2, cz = (b.minZ() + b.maxZ()) / 2;
        if (player) {   // en partant du bord, vers le centre
            for (int z = b.maxZ() - 2; z >= cz; z--) {
                BlockPos p = stand(j, cx, z);
                if (p != null) return p;
            }
        }
        for (int r = 0; r <= 10; r++)   // centre, puis en spirale
            for (int dx = -r; dx <= r; dx++)
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                    BlockPos p = stand(j, cx + dx, cz + dz);
                    if (p != null) return p;
                }
        return new BlockPos(cx, b.maxY() + 1, cz);
    }

    /** Premier sol solide de la colonne (du bas vers le haut) avec 2 blocs libres au-dessus. */
    private static BlockPos stand(Job j, int x, int z) {
        BoundingBox b = j.box;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int y = b.minY(); y < b.maxY(); y++) {
            BlockState ground = j.level.getBlockState(m.set(x, y, z));
            if (ground.isAir() || !ground.getFluidState().isEmpty() || !ground.isCollisionShapeFullBlock(j.level, m)) continue;
            BlockState a1 = j.level.getBlockState(m.set(x, y + 1, z)), a2 = j.level.getBlockState(m.set(x, y + 2, z));
            if (a1.getCollisionShape(j.level, m.set(x, y + 1, z)).isEmpty() && a2.getCollisionShape(j.level, m.set(x, y + 2, z)).isEmpty())
                return new BlockPos(x, y + 1, z);
        }
        return null;
    }

    /** Arrêt du serveur : les chunks forcés sont libérés (sinon ils resteraient forcés dans la sauvegarde). */
    @SubscribeEvent
    public static void onStopping(net.minecraftforge.event.server.ServerStoppingEvent e) {
        releaseGame();
        for (Job j : new ArrayList<>(JOBS)) unforce(j);
        JOBS.clear();
    }

    // ─── Commande de test ───

    /** /ws conquest arena test <id> : pose l'arène à côté du joueur (dimension actuelle), avec le nettoyage, et donne sa taille. */
    public static int test(ServerPlayer p, String id) {
        JsonObject a = find(id);
        if (a == null) { p.sendSystemMessage(WSLang.c("conquest.arena.unknown", id)); return 0; }
        if (!usable(a)) { p.sendSystemMessage(WSLang.c("conquest.arena.missing_mod", a.get("requiresMod").getAsString())); return 0; }
        var look = p.getLookAngle();
        BlockPos at = p.blockPosition().offset((int) Math.round(look.x * 24), 0, (int) Math.round(look.z * 24));
        p.sendSystemMessage(WSLang.c("conquest.arena.test_start", id));
        Job j = start(p.serverLevel(), a, at, null, job -> {
            if (job.failed) { p.sendSystemMessage(WSLang.c("conquest.arena.test_fail", id, job.error)); return; }
            BoundingBox b = job.box;
            p.sendSystemMessage(WSLang.c("conquest.arena.test_done", id, b.getXSpan(), b.getYSpan(), b.getZSpan(),
                    b.minX() + " " + b.minY() + " " + b.minZ(), str(job.playerSpawn), str(job.bossSpawn)));
        });
        return j.failed ? 0 : 1;
    }

    private static String str(BlockPos p) { return p == null ? "?" : p.getX() + " " + p.getY() + " " + p.getZ(); }

    public static List<String> ids() {
        List<String> out = new ArrayList<>();
        for (JsonObject o : all()) out.add(o.get("id").getAsString());
        return out;
    }
}
