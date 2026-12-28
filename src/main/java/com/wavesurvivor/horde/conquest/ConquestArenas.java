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
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.templatesystem.JigsawReplacementProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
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
 * foundation, playerSpawn : "auto" | [dx, dy, dz], bossSpawn : "center" | [dx, dy, dz] | { block | entity : id }, fallBelow : dy, strip : { containers, spawners, blocks, entities } }.
 * {@code bossSpawn} { block } ou { entity } = là où le bâtiment d'origine a son autel ou son boss (retiré, on ne garde que l'endroit).
 * {@code playerSpawn} « auto » = place dégagée au niveau du boss, d'où on le voit.
 * Les points et {@code fallBelow} se comptent depuis le coin bas de l'arène. Sous {@code fallBelow}, joueurs et boss sont ramenés à leur point.
 * <p>
 * Gabarits : {@code source.clip} = { center : [x, z], radius, y : [bas, haut] } ne garde qu'un cylindre (mêmes coordonnées que les
 * {@code offset}) et {@code source.seal} = bloc qui ferme les couloirs coupés. L'eau qui toucherait le vide devient ce bloc (sinon le socle).
 * La pose se fait en tâche de fond, quelques chunks par tick (chargement forcé), puis le nettoyage, le socle et les points d'apparition.
 */
@Mod.EventBusSubscriber(modid = WaveSurvivorMod.MODID)
public final class ConquestArenas {

    private ConquestArenas() {}

    /** Emplacement des arènes de partie, loin des forteresses (réutilisé et vidé avant chaque pose). */
    public static final int SLOT_X = 2_000_000, SLOT_Z = 0, SLOT_Y = 64;
    private static final int SLOT_RADIUS = 130;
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
        final BlockPos origin;
        /** Lecture du bâtiment en arrière-plan (null une fois l'arène prête à être posée). */
        java.util.concurrent.CompletableFuture<StructureStart> reading;
        final Set<Block> stripBlocks = new HashSet<>();
        boolean stripContainers, stripSpawners, stripEntities;
        BlockState foundation;
        /** Gabarits : découpe ronde (null = toute la boîte), bloc de fermeture, eau posée une fois tous les murs en place. */
        int[] clip;   // {x, z, rayon}
        BlockState seal;
        final java.util.Map<ChunkPos, List<StructureTemplate.StructureBlockInfo>> fluids = new java.util.LinkedHashMap<>();
        /** Sous cette hauteur, on est tombé de l'arène ; {@link #fallSet} = hauteur choisie dans les règles (vaut aussi pour le boss). */
        public int fallY;
        /** Repère du boss dans le bâtiment d'origine (bloc ou créature), relevé pendant la pose. */
        ResourceLocation markBlock, markEntity;
        BlockPos mark;
        public boolean fallSet;

        Job(ServerLevel level, JsonObject cfg, BlockPos origin, Consumer<Job> onDone) {
            this.origin = origin;
            this.level = level;
            this.cfg = cfg;
            this.id = cfg.get("id").getAsString();
            this.onDone = onDone;
        }

        public boolean ready() { return done && !failed; }

        /** La case fait-elle partie de l'arène, découpe comprise ? */
        boolean inside(int x, int y, int z) {
            if (box == null || x < box.minX() || x > box.maxX() || y < box.minY() || y > box.maxY() || z < box.minZ() || z > box.maxZ()) return false;
            if (clip == null) return true;
            long dx = x - clip[0], dz = z - clip[1];
            return dx * dx + dz * dz <= (long) clip[2] * clip[2];
        }

        /** Case dont un côté donne hors de l'arène. */
        boolean rim(int x, int y, int z) {
            return !inside(x + 1, y, z) || !inside(x - 1, y, z) || !inside(x, y, z + 1) || !inside(x, y, z - 1);
        }

        BlockState plug() { return seal != null ? seal : foundation; }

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
        BlockPos slot = new BlockPos(SLOT_X, SLOT_Y, SLOT_Z);
        // Première arène depuis le lancement du serveur : on ne sait pas laquelle est restée là, tout l'emplacement est vidé
        BoundingBox before = lastGameBox != null ? lastGameBox : new BoundingBox(SLOT_X - SLOT_RADIUS, conquestLevel.getMinBuildHeight(), SLOT_Z - SLOT_RADIUS,
                SLOT_X + SLOT_RADIUS, conquestLevel.getMaxBuildHeight() - 1, SLOT_Z + SLOT_RADIUS);
        game = start(conquestLevel, cfg, slot, before, j -> {
            if (j.failed) WaveSurvivorMod.LOGGER.warn("[Conquête] Arène « {} » impossible : {}", j.id, j.error);
        });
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
        Job j = new Job(level, cfg, origin, onDone);
        j.oldBox = oldBox;
        // Lire de gros bâtiments figeait le jeu une à trois secondes : fait à côté, comme la génération du monde
        j.reading = java.util.concurrent.CompletableFuture.supplyAsync(() -> read(j), net.minecraft.Util.backgroundExecutor());
        JOBS.add(j);
        return j;
    }

    private static JsonObject source(Job j) {
        return j.cfg.has("source") && j.cfg.get("source").isJsonObject() ? j.cfg.getAsJsonObject("source") : new JsonObject();
    }

    /** Arrière-plan : gabarits mis en mémoire, ou structure générée (null pour des gabarits). */
    private static StructureStart read(Job j) {
        JsonObject src = source(j);
        String type = src.has("type") ? src.get("type").getAsString() : "structure";
        if (type.equals("template") || type.equals("templates")) {
            for (JsonObject o : parts(src, type)) j.level.getStructureManager().get(new ResourceLocation(o.get("id").getAsString()));
            return null;
        }
        ResourceLocation rl = new ResourceLocation(src.get("id").getAsString());
        Structure s = j.level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(rl);
        if (s == null) throw new IllegalStateException("structure inconnue " + rl);
        ChunkGenerator gen = j.level.getChunkSource().getGenerator();
        StructureStart st = s.generate(j.level.registryAccess(), gen, gen.getBiomeSource(), j.level.getChunkSource().randomState(),
                j.level.getStructureManager(), j.level.getSeed(), new ChunkPos(j.origin), 0, j.level, b -> true);
        if (!st.isValid()) throw new IllegalStateException("la structure " + rl + " n'a pas pu être générée ici");
        // Bâtiment prévu pour être enterré : posé tel quel, ses étages du bas (souvent la salle du boss) passeraient sous le fond du monde
        int low = Integer.MAX_VALUE;
        for (var p : st.getPieces()) low = Math.min(low, p.getBoundingBox().minY());
        for (var p : st.getPieces()) p.move(0, j.origin.getY() - low, 0);
        return st;
    }

    private static List<JsonObject> parts(JsonObject src, String type) {
        if (type.equals("template")) return List.of(src);
        List<JsonObject> out = new ArrayList<>();
        if (src.has("parts")) for (JsonElement e : src.getAsJsonArray("parts")) out.add(e.getAsJsonObject());
        return out;
    }

    /** Bâtiment lu : boîte, réglages et liste des chunks à traiter. */
    private static void prepare(Job j, StructureStart read) {
        JsonObject cfg = j.cfg, src = source(j);
        BlockPos origin = j.origin;
        try {
            if (read != null) {
                j.start = read;
                j.box = read.getBoundingBox();
            } else for (JsonObject o : parts(src, src.get("type").getAsString())) addTemplate(j, o, origin);
            if (j.box == null) throw new IllegalStateException("source vide");
            j.seal = block(src, "seal");
            if (j.start == null && src.has("clip") && src.get("clip").isJsonObject()) clip(j, src.getAsJsonObject("clip"), origin);
            j.fallSet = cfg.has("fallBelow");
            j.fallY = j.box.minY() + (j.fallSet ? cfg.get("fallBelow").getAsInt() : -8);
            JsonObject strip = cfg.has("strip") && cfg.get("strip").isJsonObject() ? cfg.getAsJsonObject("strip") : new JsonObject();
            j.stripContainers = !strip.has("containers") || strip.get("containers").getAsBoolean();
            j.stripSpawners = !strip.has("spawners") || strip.get("spawners").getAsBoolean();
            j.stripEntities = !strip.has("entities") || strip.get("entities").getAsBoolean();
            if (strip.has("blocks")) for (JsonElement e : strip.getAsJsonArray("blocks")) {
                ResourceLocation rl = ResourceLocation.tryParse(e.getAsString());
                if (rl != null && net.minecraft.core.registries.BuiltInRegistries.BLOCK.containsKey(rl))
                    j.stripBlocks.add(net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(rl));
            }
            j.foundation = block(cfg, "foundation");
            if (cfg.has("bossSpawn") && cfg.get("bossSpawn").isJsonObject()) {
                JsonObject m = cfg.getAsJsonObject("bossSpawn");
                if (m.has("block")) j.markBlock = ResourceLocation.tryParse(m.get("block").getAsString());
                if (m.has("entity")) j.markEntity = ResourceLocation.tryParse(m.get("entity").getAsString());
            }
            // Boîte à vider : la nouvelle (agrandie du socle) et l'ancienne
            BoundingBox b = j.box;
            j.clearBox = new BoundingBox(b.minX() - 1, b.minY() - 4, b.minZ() - 1, b.maxX() + 1, b.maxY() + 1, b.maxZ() + 1);
            if (j == game) lastGameBox = j.clearBox;
            Set<ChunkPos> clearChunks = chunks(j.clearBox);
            if (j.oldBox != null) clearChunks.addAll(chunks(j.oldBox));
            j.clear.addAll(clearChunks);
            j.place.addAll(chunks(j.box));
            j.finish.addAll(chunks(j.box));
        } catch (Throwable t) {
            fail(j, t);
        }
    }

    private static void fail(Job j, Throwable t) {
        if (t instanceof java.util.concurrent.CompletionException && t.getCause() != null) t = t.getCause();
        j.failed = true;
        j.done = true;
        j.error = t.getMessage() == null ? t.toString() : t.getMessage();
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

    private static BlockState block(JsonObject o, String key) {
        if (!o.has(key) || !o.get(key).isJsonPrimitive() || o.get(key).getAsString().isBlank()) return null;
        ResourceLocation rl = ResourceLocation.tryParse(o.get(key).getAsString());
        return rl != null && net.minecraft.core.registries.BuiltInRegistries.BLOCK.containsKey(rl)
                ? net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(rl).defaultBlockState() : null;
    }

    /** Découpe ronde : la boîte de l'arène devient celle du cylindre. */
    private static void clip(Job j, JsonObject c, BlockPos origin) {
        BoundingBox b = j.box;
        int y0 = b.minY(), y1 = b.maxY();
        if (c.has("y") && c.get("y").isJsonArray() && c.getAsJsonArray("y").size() >= 2) {
            y0 = Math.max(y0, origin.getY() + c.getAsJsonArray("y").get(0).getAsInt());
            y1 = Math.min(y1, origin.getY() + c.getAsJsonArray("y").get(1).getAsInt());
        }
        int x0 = b.minX(), x1 = b.maxX(), z0 = b.minZ(), z1 = b.maxZ();
        if (c.has("center") && c.has("radius")) {
            JsonArray a = c.getAsJsonArray("center");
            int cx = origin.getX() + a.get(0).getAsInt(), cz = origin.getZ() + a.get(1).getAsInt(), rad = c.get("radius").getAsInt();
            j.clip = new int[]{cx, cz, rad};
            x0 = Math.max(x0, cx - rad);
            x1 = Math.min(x1, cx + rad);
            z0 = Math.max(z0, cz - rad);
            z1 = Math.min(z1, cz + rad);
        }
        if (x0 > x1 || y0 > y1 || z0 > z1) throw new IllegalStateException("découpe hors des gabarits");
        j.box = new BoundingBox(x0, y0, z0, x1, y1, z1);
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
            long t0 = System.nanoTime();
            String stage = j.reading != null ? "lecture" : !j.clear.isEmpty() ? "nettoyage" : !j.place.isEmpty() ? "pose" : !j.fluids.isEmpty() ? "eau" : "finition";
            try {
                step(j);
                long ms = (System.nanoTime() - t0) / 1_000_000;
                if (ms > 400) WaveSurvivorMod.LOGGER.info("[Conquête] Arène « {} » : étape « {} » longue ({} ms)", j.id, stage, ms);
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
        if (j.reading != null) {
            if (!j.reading.isDone()) return;
            var r = j.reading;
            j.reading = null;
            try {
                prepare(j, r.join());
            } catch (Throwable t) {
                fail(j, t);
            }
            return;
        }
        for (int n = 0; n < CHUNKS_PER_TICK; n++) {
            if (!j.clear.isEmpty()) {   // chunks chargés au fur et à mesure (tous d'un coup, le jeu se figeait)
                ChunkPos cp = j.clear.poll();
                force(j, cp);
                clearChunk(j, cp);
                continue;
            }
            if (!j.place.isEmpty()) {
                ChunkPos cp = j.place.poll();
                if (j.start != null) {
                    BoundingBox cb = new BoundingBox(cp.getMinBlockX(), j.level.getMinBuildHeight(), cp.getMinBlockZ(),
                            cp.getMaxBlockX(), j.level.getMaxBuildHeight(), cp.getMaxBlockZ());
                    j.start.placeInChunk(j.level, j.level.structureManager(), j.level.getChunkSource().getGenerator(), j.level.getRandom(), cb, cp);
                    // liquides laissés tels que bâtis : dans le vide, ils couleraient sans fin sous l'arène
                    j.level.getFluidTicks().clearArea(new BoundingBox(cb.minX() - 1, cb.minY(), cb.minZ() - 1, cb.maxX() + 1, cb.maxY(), cb.maxZ() + 1));
                } else placeTemplates(j, cp);
                continue;
            }
            if (!j.fluids.isEmpty()) {   // l'eau, une fois tous les murs debout
                var it = j.fluids.entrySet().iterator();
                for (StructureTemplate.StructureBlockInfo f : it.next().getValue())
                    if (j.level.getBlockState(f.pos()).isAir()) j.level.setBlock(f.pos(), f.state(), 2 | 16);
                j.level.getFluidTicks().clearArea(j.box);   // eau figée telle qu'elle a été bâtie : sinon les chutes tomberaient sans fin sous l'arène
                it.remove();
                continue;
            }
            if (!j.finish.isEmpty()) { finishChunk(j, j.finish.poll()); continue; }
            // Terminé : monstres de la structure retirés, points d'apparition
            if (j.stripEntities) {
                AABB box = AABB.of(j.box).inflate(4);
                for (Entity en : j.level.getEntitiesOfClass(Entity.class, box, x -> x instanceof Mob || x instanceof net.minecraft.world.entity.item.ItemEntity))
                    en.discard();
            }
            j.bossSpawn = j.mark != null ? settle(j, j.mark) : spawnPoint(j, "bossSpawn", false);
            boolean fixed = j.cfg.has("playerSpawn") && j.cfg.get("playerSpawn").isJsonArray();
            BlockPos seen = fixed ? null : facing(j, j.bossSpawn);
            j.playerSpawn = seen != null ? seen : spawnPoint(j, "playerSpawn", true);
            j.done = true;
            return;
        }
    }

    /** Partie des gabarits comprise dans ce chunk, telle qu'elle a été enregistrée (aucune mise à jour des voisins). */
    private static void placeTemplates(Job j, ChunkPos cp) {
        BoundingBox cb = new BoundingBox(cp.getMinBlockX(), j.box.minY(), cp.getMinBlockZ(), cp.getMaxBlockX(), j.box.maxY(), cp.getMaxBlockZ());
        for (Object[] t : j.templates) {
            StructureTemplate tpl = (StructureTemplate) t[0];
            StructurePlaceSettings set = ((StructurePlaceSettings) t[2]).copy();
            if (!tpl.getBoundingBox(set, (BlockPos) t[1]).intersects(cb)) continue;
            set.setBoundingBox(cb).setKnownShape(true).setKeepLiquids(false).clearProcessors().addProcessor(new Cutter(j, cb));
            tpl.placeInWorld(j.level, (BlockPos) t[1], (BlockPos) t[1], set, j.level.getRandom(), 2 | 16);
        }
    }

    /** Tri des blocs d'un gabarit : découpe, raccords remplacés par leur vrai bloc, coffres vides, eau mise de côté. */
    private static final class Cutter extends StructureProcessor {
        private final Job j;
        private final BoundingBox chunk;

        Cutter(Job j, BoundingBox chunk) { this.j = j; this.chunk = chunk; }

        @Override
        public StructureTemplate.StructureBlockInfo processBlock(net.minecraft.world.level.LevelReader level, BlockPos at, BlockPos pivot,
                StructureTemplate.StructureBlockInfo raw, StructureTemplate.StructureBlockInfo info, StructurePlaceSettings set) {
            BlockPos p = info.pos();
            if (info.state().isAir() || !chunk.isInside(p) || !j.inside(p.getX(), p.getY(), p.getZ())) return null;
            if (info.state().is(Blocks.JIGSAW)) {
                info = JigsawReplacementProcessor.INSTANCE.processBlock(level, at, pivot, raw, info, set);
                if (info == null || info.state().isAir()) return null;
            }
            BlockState s = info.state();
            if (s.is(Blocks.STRUCTURE_BLOCK) || s.is(Blocks.STRUCTURE_VOID)) return null;
            boolean edge = !s.getFluidState().isEmpty() && (j.rim(p.getX(), p.getY(), p.getZ()) || !j.inside(p.getX(), p.getY() - 1, p.getZ()));
            if (s.getBlock() instanceof LiquidBlock) {
                if (edge && j.plug() != null) return new StructureTemplate.StructureBlockInfo(p, j.plug(), null);
                j.fluids.computeIfAbsent(new ChunkPos(p), k -> new ArrayList<>()).add(new StructureTemplate.StructureBlockInfo(p, s, null));
                return null;
            }
            if (edge && s.hasProperty(BlockStateProperties.WATERLOGGED)) s = s.setValue(BlockStateProperties.WATERLOGGED, false);
            net.minecraft.nbt.CompoundTag nbt = info.nbt();
            if (j.stripContainers && nbt != null && (nbt.contains("LootTable") || nbt.contains("Items"))) {
                nbt = nbt.copy();
                for (String k : List.of("LootTable", "LootTableSeed", "Items")) nbt.remove(k);
            }
            return new StructureTemplate.StructureBlockInfo(p, s, nbt);
        }

        @Override
        protected StructureProcessorType<?> getType() { return StructureProcessorType.NOP; }   // jamais enregistré dans une sauvegarde
    }

    /** Case libérée : de l'eau si elle était dans l'eau (sinon une bulle d'air resterait au fond du bassin). */
    private static BlockState emptied(Job j, BlockPos p) {
        for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) {
            if (d == net.minecraft.core.Direction.DOWN) continue;
            BlockState n = j.level.getBlockState(p.relative(d));
            if (n.is(Blocks.WATER) && n.getFluidState().isSource()) return Blocks.WATER.defaultBlockState();
        }
        return Blocks.AIR.defaultBlockState();
    }

    /** Coffre vidé pour de bon : le contenu ET la table de butin (sinon il se remplit quand on l'ouvre). */
    private static void empty(Job j, BlockEntity be, Container c) {
        if (be instanceof RandomizableContainerBlockEntity r) r.setLootTable(null, 0L);
        c.clearContent();
        be.setChanged();
    }

    /** Coffre déjà remplacé par Lootr (butin propre à chaque joueur) : le coffre vanilla correspondant, même orientation ; null sinon. */
    private static BlockState unlootr(BlockState s) {
        var id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock());
        if (!id.getNamespace().equals("lootr")) return null;
        String n = id.getPath();
        return (n.contains("barrel") ? Blocks.BARREL : n.contains("shulker") ? Blocks.SHULKER_BOX
                : n.contains("trapped") ? Blocks.TRAPPED_CHEST : Blocks.CHEST).withPropertiesOf(s);
    }

    /** Pendant la pose : les créatures du bâtiment n'entrent jamais dans le monde ; l'endroit prévu pour son boss est retenu. */
    @SubscribeEvent
    public static void onJoin(net.minecraftforge.event.entity.EntityJoinLevelEvent e) {
        if (JOBS.isEmpty() || !(e.getEntity() instanceof Mob) && !(e.getEntity() instanceof net.minecraft.world.entity.item.ItemEntity)) return;
        for (Job j : JOBS) {
            if (e.getLevel() != j.level || j.box == null || !AABB.of(j.box).inflate(4).contains(e.getEntity().position())) continue;
            if (j.markEntity != null && j.mark == null && j.markEntity.equals(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getEntity().getType())))
                j.mark = e.getEntity().blockPosition();
            if (j.stripEntities) e.setCanceled(true);
        }
    }

    /** Vide (air) la partie de la boîte à vider (et de l'ancienne) dans ce chunk. */
    private static void clearChunk(Job j, ChunkPos cp) {
        for (BoundingBox b : j.oldBox != null ? List.of(j.clearBox, j.oldBox) : List.of(j.clearBox)) {
            int x0 = Math.max(b.minX(), cp.getMinBlockX()), x1 = Math.min(b.maxX(), cp.getMaxBlockX());
            int z0 = Math.max(b.minZ(), cp.getMinBlockZ()), z1 = Math.min(b.maxZ(), cp.getMaxBlockZ());
            if (x0 > x1 || z0 > z1) continue;
            BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
            LevelChunk ch = j.level.getChunk(cp.x, cp.z);
            for (int y = Math.max(b.minY(), j.level.getMinBuildHeight()); y <= Math.min(b.maxY(), j.level.getMaxBuildHeight() - 1); y++) {
                if (ch.getSection(ch.getSectionIndex(y)).hasOnlyAir()) { y |= 15; continue; }   // section vide : rien à faire
                for (int x = x0; x <= x1; x++)
                    for (int z = z0; z <= z1; z++) {
                        m.set(x, y, z);
                        if (j.level.getBlockState(m).isAir()) continue;
                        BlockEntity be = j.level.getBlockEntity(m);
                        if (be instanceof Container c) empty(j, be, c);   // rien ne tombe au sol
                        j.level.setBlock(m, Blocks.AIR.defaultBlockState(), 2 | 16 | 32);
                    }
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
            if (!j.stripContainers) continue;
            BlockState plain = unlootr(be.getBlockState());
            if (plain != null) j.level.setBlock(p, plain, 2 | 16 | 32);
            else if (be instanceof Container c) empty(j, be, c);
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
                    if (j.markBlock != null && j.mark == null && j.markBlock.equals(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()))) j.mark = m.immutable();
                    if ((!j.stripBlocks.isEmpty() && j.stripBlocks.contains(s.getBlock())) || (j.stripSpawners && s.is(Blocks.SPAWNER))) {
                        j.level.setBlock(m, emptied(j, m.immutable()), 2 | 16 | 32);
                        continue;
                    }
                    if (lowest == Integer.MAX_VALUE && s.getFluidState().isEmpty()) lowest = y;
                }
                if (j.clip != null && j.seal != null && lowest != Integer.MAX_VALUE && j.inside(x, b.minY(), z) && j.rim(x, b.minY(), z)) sealColumn(j, x, z, lowest);
                if (j.foundation != null && lowest != Integer.MAX_VALUE)
                    for (int y = lowest - 1; y >= b.minY() - 3; y--) {
                        m.set(x, y, z);
                        if (j.level.getBlockState(m).isAir()) j.level.setBlock(m, j.foundation, 2 | 16);
                    }
            }
    }

    /** Couloir coupé par la découpe : fermé entre son sol et son plafond. */
    private static void sealColumn(Job j, int x, int z, int lowest) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        int floor = lowest;
        for (int y = lowest + 1; y <= j.box.maxY(); y++) {
            if (!j.level.getBlockState(m.set(x, y, z)).isCollisionShapeFullBlock(j.level, m)) continue;
            for (int k = floor + 1; k < y; k++) j.level.setBlock(m.set(x, k, z), j.seal, 2 | 16 | 32);
            floor = y;
        }
    }

    // ─── Points d'apparition ───

    /** Arrivée « auto » : au niveau du boss, à une vingtaine de blocs, au large, avec le boss en vue. Null si aucune place ne convient. */
    private static BlockPos facing(Job j, BlockPos boss) {
        List<BlockPos> spots = new ArrayList<>();
        java.util.Map<BlockPos, Double> score = new java.util.HashMap<>();
        for (int dx = -30; dx <= 30; dx++)
            for (int dz = -30; dz <= 30; dz++) {
                double d = Math.hypot(dx, dz);
                if (d < 9 || d > 30) continue;
                for (int dy = -7; dy <= 4; dy++) {
                    BlockPos p = boss.offset(dx, dy, dz);
                    if (!j.inside(p.getX(), p.getY(), p.getZ()) || !free(j, p)) continue;
                    int room = 0;
                    for (int a = -2; a <= 2; a++)
                        for (int b = -2; b <= 2; b++) if (free(j, p.offset(a, 0, b))) room++;
                    if (room < 12) continue;
                    spots.add(p);
                    score.put(p, room * 0.5 - Math.abs(d - 20) - Math.abs(dy) * 0.8 + dz * 0.02);
                }
            }
        spots.sort(java.util.Comparator.comparingDouble((BlockPos p) -> score.get(p)).reversed());
        for (int pass = 0; pass < 2; pass++)   // d'abord vu de la tête aux pieds, sinon la tête seulement
            for (BlockPos p : spots) if (sees(j, p, boss, 1.6) && (pass == 1 || sees(j, p, boss, 0.7))) return p;
        return null;
    }

    /** Le boss de la structure est parfois prévu en l'air : on descend jusqu'au sol. */
    private static BlockPos settle(Job j, BlockPos p) {
        for (int k = 0; k < 8; k++)
            if (!j.level.getBlockState(p.below(k + 1)).getCollisionShape(j.level, p.below(k + 1)).isEmpty()) return p.below(k);
        return p;
    }

    private static boolean free(Job j, BlockPos p) {
        BlockState g = j.level.getBlockState(p.below()), a = j.level.getBlockState(p), h = j.level.getBlockState(p.above());
        String id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(g.getBlock()).getPath();
        return g.isCollisionShapeFullBlock(j.level, p.below()) && !g.is(Blocks.MAGMA_BLOCK) && !id.contains("trap") && !id.startsWith("melting") && a.getFluidState().isEmpty() && h.getFluidState().isEmpty()
                && a.getCollisionShape(j.level, p).isEmpty() && h.getCollisionShape(j.level, p.above()).isEmpty() && !a.is(net.minecraft.tags.BlockTags.FIRE);
    }

    private static boolean sees(Job j, BlockPos from, BlockPos to, double h) {
        var a = net.minecraft.world.phys.Vec3.atBottomCenterOf(from).add(0, h, 0);
        var b = net.minecraft.world.phys.Vec3.atBottomCenterOf(to).add(0, h, 0);
        return j.level.clip(new net.minecraft.world.level.ClipContext(a, b, net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE, null)).getType() == net.minecraft.world.phys.HitResult.Type.MISS;
    }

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
