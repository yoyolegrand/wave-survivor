package com.wavesurvivor.horde.conquest;

import com.google.gson.JsonObject;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.horde.conquest.gen.FortressGen;
import com.wavesurvivor.horde.conquest.gen.FortressTheme;
import com.wavesurvivor.horde.conquest.gen.RoomVariant;
import com.wavesurvivor.i18n.WSLang;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * 2.2 — VARIANTS DE SALLES de la Conquête.
 * <ul>
 *   <li>/ws conquest room edit &lt;type&gt; [taille] [thème] : pose devant le joueur une salle telle que le générateur la fait (murs, portes,
 *   décor) ; on la modifie à la main ;</li>
 *   <li>/ws conquest room save &lt;nom&gt; : enregistre l'intérieur dans {@code config/wavesurvivor/conquest_rooms/<type>/<nom>.nbt} ;</li>
 *   <li>/ws conquest room load &lt;type&gt; &lt;nom&gt; : repose un variant pour le retoucher ; list ; delete.</li>
 * </ul>
 * En partie, chaque salle tire entre le décor généré et les variants de son type et de sa taille, selon les poids de la horde
 * (éditeur : Conquête › Salles). Un variant qui couperait un passage est refusé par le générateur.
 */
public final class ConquestRooms {

    private ConquestRooms() {}

    private static final Map<FortressGen.Kind, List<RoomVariant>> CACHE = new EnumMap<>(FortressGen.Kind.class);
    private static boolean loaded;

    /** Session d'édition d'un joueur : salle posée, coin intérieur (dalle de sol, côté nord-ouest). */
    /**
     * Salle en cours d'édition. {@code backup} : ce qu'il y avait avant de la poser (blocs + contenu des blocs-entités),
     * remis en place à l'enregistrement ou à l'annulation pour ne pas laisser de structures partout.
     */
    private record Session(FortressGen.Kind kind, int sx, int sz, BlockPos min, String name, long seed, String theme,
                           net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dim,
                           java.util.LinkedHashMap<BlockPos, BlockState> backup, Map<BlockPos, CompoundTag> backupBE) {}

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();

    // ─── Fichiers ───

    public static Path dir() { return FMLPaths.CONFIGDIR.get().resolve("wavesurvivor").resolve("conquest_rooms"); }

    private static String kindId(FortressGen.Kind k) { return k.name().toLowerCase(Locale.ROOT); }

    private static FortressGen.Kind kindOf(String id) {
        for (FortressGen.Kind k : FortressGen.Kind.values()) if (kindId(k).equalsIgnoreCase(id)) return k;
        return null;
    }

    /** Variants lus sur le disque (relus après chaque enregistrement ou suppression). */
    public static synchronized Map<FortressGen.Kind, List<RoomVariant>> variants() {
        if (loaded) return CACHE;
        loaded = true;
        CACHE.clear();
        for (FortressGen.Kind k : FortressGen.Kind.values()) {
            Path d = dir().resolve(kindId(k));
            if (!Files.isDirectory(d)) continue;
            try (Stream<Path> files = Files.list(d)) {
                for (Path f : files.filter(p -> p.toString().endsWith(".nbt")).sorted().toList()) {
                    String name = f.getFileName().toString();
                    name = name.substring(0, name.length() - 4);
                    try {
                        RoomVariant v = RoomVariant.load(NbtIo.readCompressed(f.toFile()), name);
                        if (v != null && v.kind == k) CACHE.computeIfAbsent(k, x -> new ArrayList<>()).add(v);
                        else WaveSurvivorMod.LOGGER.warn("[Conquête] Variant de salle illisible : {}", f);
                    } catch (IOException e) {
                        WaveSurvivorMod.LOGGER.warn("[Conquête] Variant de salle illisible : {} ({})", f, e.toString());
                    }
                }
            } catch (IOException ignored) { }
        }
        // 2.2 — Variants livrés avec le mod (lus dans le jar, comme la base de la config) : ceux du joueur du même nom passent avant
        try (java.io.InputStream idx = ConquestRooms.class.getResourceAsStream("/defaults/wavesurvivor/conquest_rooms/index.txt")) {
            if (idx != null)
                for (String line : new String(idx.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).split("\\R")) {
                    line = line.trim();
                    if (line.isEmpty() || line.startsWith("#") || !line.contains("/")) continue;
                    String kid = line.substring(0, line.indexOf('/')), name = line.substring(line.indexOf('/') + 1);
                    FortressGen.Kind k = null;
                    for (FortressGen.Kind x : FortressGen.Kind.values()) if (kindId(x).equals(kid)) k = x;
                    if (k == null) continue;
                    boolean mine = false;
                    for (RoomVariant v : CACHE.getOrDefault(k, List.of())) if (v.name.equalsIgnoreCase(name)) { mine = true; break; }
                    if (mine) continue;
                    try (java.io.InputStream in = ConquestRooms.class.getResourceAsStream("/defaults/wavesurvivor/conquest_rooms/" + kid + "/" + name + ".nbt")) {
                        if (in == null) continue;
                        RoomVariant v = RoomVariant.load(NbtIo.readCompressed(in), name);
                        if (v != null && v.kind == k) CACHE.computeIfAbsent(k, x -> new ArrayList<>()).add(v);
                    }
                }
        } catch (IOException e) {
            WaveSurvivorMod.LOGGER.warn("[Conquête] Variants livrés illisibles : {}", e.toString());
        }
        return CACHE;
    }

    /**
     * 2.2 — Poids du décor généré par défaut : 0 pour les salles dont le mod livre ses propres variants (enchantement ; entrée, escalier
     * et forge de guerre « newdefault », déclinées dans les 6 thèmes) : ils remplacent le décor généré.
     */
    public static int defaultBuiltin(FortressGen.Kind kind) {
        return switch (kind) {
            case ENCHANT, ENTRANCE, STAIRS, WARFORGE -> 0;
            default -> 100;
        };
    }

    public static synchronized void reload() { loaded = false; }

    // ─── Tirage (appelé par le générateur) ───

    /** Branche le tirage des variants dans le générateur (avant chaque forteresse). */
    public static void install() {
        FortressGen.picker = ConquestRooms::pick;
        FortressGen.layout = layout();
    }

    /** Plan des étages réglé dans la horde (sinon celui d'origine). */
    private static FortressGen.Layout layout() {
        JsonObject o = ConquestRules.cfg().layout;
        if (o == null) return FortressGen.Layout.DEFAULT;
        FortressGen.Layout d = FortressGen.Layout.DEFAULT;
        JsonObject u = sub(o, "utility");
        String[] keys = {"enchant", "chapel_grace", "chapel_taint", "warforge"};
        int[] w = d.utilWeights().clone();
        for (int i = 0; i < keys.length; i++) if (u != null && u.has(keys[i])) w[i] = Math.max(0, u.get(keys[i]).getAsInt());
        return new FortressGen.Layout(num(o, "treasureChance", d.treasure()), num(o, "secretChance", d.secret()),
                num(o, "utilityChance", d.utility()), Math.max(0, Math.min(4, num(o, "utilityCount", d.utilityCount()))), w);
    }

    private static int num(JsonObject o, String k, int def) { return o != null && o.has(k) ? o.get(k).getAsInt() : def; }

    /** Part de monstres d'un type de salle (multiplie sa surface dans le tirage) : combat, galerie, escalier 1 ; les autres 0 par défaut. */
    public static double monsterShare(FortressGen.Kind k) {
        JsonObject m = sub(ConquestRules.cfg().layout, "monsters");
        String id = kindId(k);
        if (m != null && m.has(id)) return Math.max(0, m.get(id).getAsDouble());
        return k == FortressGen.Kind.COMBAT || k == FortressGen.Kind.GALLERY || k == FortressGen.Kind.STAIRS ? 1 : 0;
    }

    /** Types de salle où des monstres peuvent être répartis (les salles d'objectif ont leur propre réglage). */
    public static final FortressGen.Kind[] MONSTER_KINDS = {FortressGen.Kind.COMBAT, FortressGen.Kind.GALLERY, FortressGen.Kind.STAIRS,
            FortressGen.Kind.ENTRANCE, FortressGen.Kind.CHEST, FortressGen.Kind.SECRET, FortressGen.Kind.ENCHANT, FortressGen.Kind.WARFORGE,
            FortressGen.Kind.CHAPEL_GRACE, FortressGen.Kind.CHAPEL_TAINT};

    private static JsonObject sub(JsonObject o, String k) {
        return o != null && o.has(k) && o.get(k).isJsonObject() ? o.getAsJsonObject(k) : null;
    }

    /** Réglages de la horde pour un type : { builtin : poids du décor généré, variants : { nom : { weight, themes, rotate } } }. */
    public static JsonObject kindCfg(FortressGen.Kind k) { return sub(ConquestRules.cfg().rooms, kindId(k)); }

    /** Nom de base d'un variant (« test12.nether » → « test12 »). */
    public static String baseOf(String name) { int i = name.indexOf('.'); return i < 0 ? name : name.substring(0, i); }

    /** Thème d'une version (« test12.nether » → « nether »), null pour la version de base. */
    public static String themeOf(String name) { int i = name.indexOf('.'); return i < 0 ? null : name.substring(i + 1); }

    private static FortressGen.Placement pick(FortressGen.Kind kind, int sx, int sz, String theme, Random rng) {
        List<RoomVariant> all = variants().get(kind);
        if (all == null || all.isEmpty()) return null;
        JsonObject kc = kindCfg(kind), vs = sub(kc, "variants");
        int builtin = kc != null && kc.has("builtin") ? Math.max(0, kc.get("builtin").getAsInt()) : defaultBuiltin(kind);
        // Familles : une version de base (« test12 ») et des versions par thème (« test12.nether ») ; la version du thème passe avant
        java.util.Map<String, RoomVariant> base = new java.util.LinkedHashMap<>(), themed = new java.util.HashMap<>();
        for (RoomVariant v : all) {
            String t = themeOf(v.name);
            if (t == null) base.put(v.name, v);
            else if (t.equals(theme)) themed.put(baseOf(v.name), v);
            else base.putIfAbsent(baseOf(v.name), null);
        }
        List<RoomVariant> cand = new ArrayList<>();
        List<Integer> weights = new ArrayList<>();
        List<Boolean> rotate = new ArrayList<>();
        int total = builtin;
        for (String fam : base.keySet()) {
            JsonObject vo = sub(vs, fam);
            int w = vo != null && vo.has("weight") ? vo.get("weight").getAsInt() : 100;
            if (w <= 0) continue;
            RoomVariant v = themed.get(fam);
            if (v == null) {   // pas de version pour ce thème : la version de base, si elle sert partout (ou dans ses thèmes, ancien réglage)
                v = base.get(fam);
                boolean everywhere = vo == null || !vo.has("baseEverywhere") || vo.get("baseEverywhere").getAsBoolean();
                boolean legacyOk = vo == null || !vo.has("themes") || !vo.get("themes").isJsonArray() || vo.getAsJsonArray("themes").isEmpty()
                        || theme == null || vo.getAsJsonArray("themes").contains(new com.google.gson.JsonPrimitive(theme));
                if (v == null || !everywhere || !legacyOk) continue;
            }
            if (!((v.sx == sx && v.sz == sz) || (v.sx == sz && v.sz == sx))) continue;
            cand.add(v);
            weights.add(w);
            rotate.add(vo == null || !vo.has("rotate") || vo.get("rotate").getAsBoolean());
            total += w;
        }
        if (cand.isEmpty() || total <= 0) return null;
        int r = rng.nextInt(total);
        if (r < builtin) return null;
        r -= builtin;
        for (int i = 0; i < cand.size(); i++) {
            r -= weights.get(i);
            if (r >= 0) continue;
            RoomVariant v = cand.get(i);
            boolean rot = rotate.get(i);
            int q;
            if (v.sx == v.sz) q = rot ? rng.nextInt(4) : 0;
            else if (v.sx == sx) q = rot && rng.nextBoolean() ? 2 : 0;
            else q = rot && rng.nextBoolean() ? 3 : 1;
            return new FortressGen.Placement(v, q);
        }
        return null;
    }

    // ─── Édition ───

    /** Taille d'une salle de ce type ({@code size} : combat 9 / 13 / 17). {x, z}. */
    public static int[] sizeOf(FortressGen.Kind k, int size) {
        return switch (k) {
            case ENTRANCE, STAIRS, CHAPEL_GRACE, CHAPEL_TAINT, ENCHANT, WARFORGE -> new int[]{13, 13};
            case ALTAR, PRISONER, ELITE, TRAP -> new int[]{17, 17};
            case CHEST, SECRET -> new int[]{9, 9};
            case GALLERY -> new int[]{21, 9};
            default -> {
                int s = size == 9 || size == 17 ? size : 13;
                yield new int[]{s, s};
            }
        };
    }

    private static int edit(ServerPlayer p, FortressGen.Kind kind, int size, String themeId, RoomVariant preset) {
        return edit(p, kind, preset != null ? new int[]{preset.sx, preset.sz} : sizeOf(kind, size), themeId, preset,
                preset != null ? preset.name : null);
    }

    private static int edit(ServerPlayer p, FortressGen.Kind kind, int[] s, String themeId, RoomVariant preset, String sessionName) {
        FortressTheme theme = themeId != null ? FortressTheme.byId(themeId) : null;
        if (theme == null) theme = FortressTheme.all().get(0);
        long seed = p.getRandom().nextLong();
        FortressGen g = FortressGen.single(kind, s[0], s[1], theme, seed, preset);
        FortressGen.Room rm = g.rooms.get(0);
        Session old = SESSIONS.remove(p.getUUID());
        if (old != null) restore(p, old);   // une seule salle à la fois : l'ancienne disparaît
        ServerLevel level = p.serverLevel();
        java.util.LinkedHashMap<BlockPos, BlockState> backup = new java.util.LinkedHashMap<>();
        Map<BlockPos, CompoundTag> backupBE = new HashMap<>();
        // Salle devant le joueur, sol au niveau de ses pieds
        Direction dir = p.getDirection();
        BlockPos center = p.blockPosition().relative(dir, FortressGen.CELL / 2 + 4);
        BlockPos origin = new BlockPos(center.getX() - rm.cx, p.blockPosition().getY() - 1 - FortressGen.G, center.getZ() - rm.cz);
        int fp0 = FortressGen.MARGIN, fp1 = FortressGen.MARGIN + FortressGen.CELL - 1, y0 = FortressGen.G;
        int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        BlockState air = Blocks.AIR.defaultBlockState();
        for (int x = fp0; x <= fp1; x++)
            for (int z = fp0; z <= fp1; z++)
                for (int y = y0; y <= y0 + FortressGen.FH + 1; y++) {
                    BlockState st = g.get(x, y, z);
                    if (st == null && y >= y0 + FortressGen.FH) continue;   // au-dessus du toit : on ne creuse pas le terrain
                    BlockPos q = origin.offset(x, y, z);
                    remember(level, q, backup, backupBE);
                    level.setBlock(q, st == null ? air : st, flags);
                }
        for (FortressGen.Attach a : g.attach) {
            BlockPos q = origin.offset(a.x(), a.y(), a.z());
            remember(level, q, backup, backupBE);
            level.setBlock(q, a.state(), flags);
        }
        for (int[] c : g.connectables) {
            BlockPos q = origin.offset(c[0], c[1], c[2]);
            BlockState st = level.getBlockState(q), up = Block.updateFromNeighbourShapes(st, level, q);
            if (up != st) level.setBlock(q, up, flags);
        }
        BlockPos min = origin.offset(rm.a0(), rm.y0, rm.b0());
        SESSIONS.put(p.getUUID(), new Session(kind, s[0], s[1], min, sessionName, seed, theme.id, level.dimension(), backup, backupBE));
        p.sendSystemMessage(WSLang.c("conquest.room.placed", WSLang.t("conquest.room.kind." + kindId(kind)), s[0], s[1],
                min.getX(), min.getY(), min.getZ()));
        p.sendSystemMessage(WSLang.c("conquest.room.howto", sessionName != null ? sessionName : "<nom>"));
        p.sendSystemMessage(saveButton(sessionName, theme.id));
        return 1;
    }

    /** Bouton cliquable du chat : enregistrer sous le nom prévu (ou préparer la commande s'il n'y en a pas). */
    private static net.minecraft.network.chat.Component saveButton(String name, String themeId) {
        net.minecraft.network.chat.MutableComponent b = net.minecraft.network.chat.Component.literal(name != null
                ? WSLang.t("conquest.room.save_btn", name) : WSLang.t("conquest.room.save_btn_new"));
        String cmd = "/ws conquest room save " + (name != null ? name : "");
        b.withStyle(st -> st.withColor(net.minecraft.ChatFormatting.GREEN).withUnderlined(true)
                .withClickEvent(new net.minecraft.network.chat.ClickEvent(name != null ? net.minecraft.network.chat.ClickEvent.Action.RUN_COMMAND
                        : net.minecraft.network.chat.ClickEvent.Action.SUGGEST_COMMAND, cmd))
                .withHoverEvent(new net.minecraft.network.chat.HoverEvent(net.minecraft.network.chat.HoverEvent.Action.SHOW_TEXT,
                        net.minecraft.network.chat.Component.literal(cmd))));
        String ccmd = "/ws conquest room cancel";
        net.minecraft.network.chat.MutableComponent c = net.minecraft.network.chat.Component.literal(WSLang.t("conquest.room.cancel_btn"));
        c.withStyle(st -> st.withColor(net.minecraft.ChatFormatting.RED).withUnderlined(true)
                .withClickEvent(new net.minecraft.network.chat.ClickEvent(net.minecraft.network.chat.ClickEvent.Action.RUN_COMMAND, ccmd))
                .withHoverEvent(new net.minecraft.network.chat.HoverEvent(net.minecraft.network.chat.HoverEvent.Action.SHOW_TEXT,
                        net.minecraft.network.chat.Component.literal(WSLang.t("conquest.room.cancel_tip")))));
        return net.minecraft.network.chat.Component.literal("§6⚑ ").append(b).append(net.minecraft.network.chat.Component.literal("   ")).append(c);
    }

    /** Mémorise un bloc (et le contenu de son bloc-entité) avant de l'écraser ; un coffre est vidé pour ne rien faire tomber. */
    private static void remember(ServerLevel level, BlockPos q, java.util.LinkedHashMap<BlockPos, BlockState> backup, Map<BlockPos, CompoundTag> backupBE) {
        q = q.immutable();
        if (backup.containsKey(q)) return;
        backup.put(q, level.getBlockState(q));
        net.minecraft.world.level.block.entity.BlockEntity be = level.getBlockEntity(q);
        if (be != null) {
            backupBE.put(q, be.saveWithoutMetadata());
            if (be instanceof net.minecraft.world.Clearable cl) cl.clearContent();
        }
    }

    /** Retire la salle posée : remet le terrain d'origine (de bas en haut) et ramasse les objets tombés. */
    private static void restore(ServerPlayer p, Session s) {
        if (p.getServer() == null) return;
        ServerLevel level = p.getServer().getLevel(s.dim());
        if (level == null) return;
        int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        int x0 = Integer.MAX_VALUE, y0 = Integer.MAX_VALUE, z0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, y1 = Integer.MIN_VALUE, z1 = Integer.MIN_VALUE;
        for (BlockPos q : s.backup().keySet()) {   // coffres de la salle vidés : rien ne tombe
            net.minecraft.world.level.block.entity.BlockEntity be = level.getBlockEntity(q);
            if (be instanceof net.minecraft.world.Clearable cl) cl.clearContent();
            x0 = Math.min(x0, q.getX()); y0 = Math.min(y0, q.getY()); z0 = Math.min(z0, q.getZ());
            x1 = Math.max(x1, q.getX()); y1 = Math.max(y1, q.getY()); z1 = Math.max(z1, q.getZ());
        }
        List<Map.Entry<BlockPos, BlockState>> order = new ArrayList<>(s.backup().entrySet());
        order.sort(java.util.Comparator.comparingInt(e -> e.getKey().getY()));
        for (var e : order) level.setBlock(e.getKey(), e.getValue(), flags);
        for (var e : s.backupBE().entrySet()) {
            net.minecraft.world.level.block.entity.BlockEntity be = level.getBlockEntity(e.getKey());
            if (be != null) { be.load(e.getValue()); be.setChanged(); }
        }
        if (x0 <= x1) {
            net.minecraft.world.phys.AABB box = new net.minecraft.world.phys.AABB(x0 - 1, y0 - 1, z0 - 1, x1 + 2, y1 + 3, z1 + 2);
            for (net.minecraft.world.entity.Entity it : level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, box)) it.discard();
        }
    }

    /** Abandonne l'édition en cours sans enregistrer : la salle disparaît. */
    private static int cancel(ServerPlayer p) {
        Session s = SESSIONS.remove(p.getUUID());
        if (s == null) {
            p.sendSystemMessage(WSLang.c("conquest.room.no_session"));
            return 0;
        }
        restore(p, s);
        p.sendSystemMessage(WSLang.c("conquest.room.cancelled"));
        return 1;
    }

    /**
     * Version d'un thème d'un variant : la recharge si elle existe (« base.theme »), sinon pose la salle D'ORIGINE de ce thème
     * (même type, même taille que la version de base) ; l'enregistrement se fera sous « base.theme ».
     */
    private static int editTheme(ServerPlayer p, FortressGen.Kind kind, String baseName, String themeId) {
        String vname = baseName + "." + themeId;
        RoomVariant v = find(kind, vname);
        if (v != null) return edit(p, kind, new int[]{v.sx, v.sz}, themeId, v, vname);
        RoomVariant base = find(kind, baseName);
        int[] s = base != null ? new int[]{base.sx, base.sz} : sizeOf(kind, 13);
        return edit(p, kind, s, themeId, null, vname);
    }

    private static int save(ServerPlayer p, String rawName) {
        Session s = SESSIONS.get(p.getUUID());
        if (s == null) {
            p.sendSystemMessage(WSLang.c("conquest.room.no_session"));
            return 0;
        }
        String name = rawName.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_.-]", "_");
        if (name.isBlank()) return 0;
        ServerLevel level = p.serverLevel();
        RoomVariant v = new RoomVariant(s.kind(), name, s.sx(), s.sz());
        for (int x = 0; x < s.sx(); x++)
            for (int y = 0; y < RoomVariant.H; y++)
                for (int z = 0; z < s.sz(); z++) v.set(x, y, z, level.getBlockState(s.min().offset(x, y, z)));
        // Murs (anneau autour) et plafond : seuls les blocs différents de la salle générée d'origine sont gardés
        FortressTheme th = FortressTheme.byId(s.theme());
        FortressGen base = FortressGen.single(s.kind(), s.sx(), s.sz(), th != null ? th : FortressTheme.all().get(0), s.seed(), null);
        FortressGen.Room br = base.rooms.get(0);
        int changed = 0;
        for (int x = -1; x <= s.sx(); x++)
            for (int z = -1; z <= s.sz(); z++)
                for (int y = 0; y <= RoomVariant.H; y++) {
                    boolean ring = x < 0 || z < 0 || x >= s.sx() || z >= s.sz();
                    if (!ring && y < RoomVariant.H) continue;   // intérieur : déjà enregistré
                    BlockState now = level.getBlockState(s.min().offset(x, y, z));
                    BlockState was = base.get(br.a0() + x, br.y0 + y, br.b0() + z);
                    boolean same = was == null ? now.isAir() : now.is(was.getBlock());
                    if (same) continue;
                    v.borderPos.add(new int[]{x, y, z});
                    v.borderState.add(now);
                    changed++;
                }
        final int ch = changed;
        Path f = dir().resolve(kindId(s.kind())).resolve(name + ".nbt");
        try {
            Files.createDirectories(f.getParent());
            NbtIo.writeCompressed(v.save(), f.toFile());
        } catch (IOException e) {
            p.sendSystemMessage(WSLang.c("conquest.room.save_fail", e.toString()));
            return 0;
        }
        reload();
        SESSIONS.remove(p.getUUID());
        restore(p, s);   // la salle disparaît : le terrain revient comme avant
        p.sendSystemMessage(WSLang.c("conquest.room.saved", WSLang.t("conquest.room.kind." + kindId(s.kind())), name));
        if (ch > 0) p.sendSystemMessage(WSLang.c("conquest.room.saved_walls", ch));
        p.sendSystemMessage(WSLang.c("conquest.room.removed"));
        return 1;
    }

    private static int list(CommandSourceStack src) {
        int n = 0;
        for (var e : variants().entrySet())
            for (RoomVariant v : e.getValue()) {
                final RoomVariant fv = v;
                src.sendSuccess(() -> WSLang.c("conquest.room.list_line", WSLang.t("conquest.room.kind." + kindId(fv.kind)), fv.name, fv.sx, fv.sz), false);
                n++;
            }
        if (n == 0) src.sendSuccess(() -> WSLang.c("conquest.room.list_none"), false);
        return n;
    }

    private static int delete(CommandSourceStack src, FortressGen.Kind kind, String name) {
        Path f = dir().resolve(kindId(kind)).resolve(name + ".nbt");
        try {
            if (!Files.deleteIfExists(f)) {
                src.sendFailure(WSLang.c("conquest.room.unknown", name));
                return 0;
            }
        } catch (IOException e) {
            src.sendFailure(WSLang.c("conquest.room.save_fail", e.toString()));
            return 0;
        }
        reload();
        src.sendSuccess(() -> WSLang.c("conquest.room.deleted", name), true);
        return 1;
    }

    private static RoomVariant find(FortressGen.Kind k, String name) {
        for (RoomVariant v : variants().getOrDefault(k, List.of())) if (v.name.equalsIgnoreCase(name)) return v;
        return null;
    }

    /** Variants connus (écran de l'éditeur) : {type, nom, sx, sz}. */
    public static List<String[]> listing() {
        List<String[]> out = new ArrayList<>();
        for (var e : variants().entrySet())
            for (RoomVariant v : e.getValue()) out.add(new String[]{kindId(v.kind), v.name, String.valueOf(v.sx), String.valueOf(v.sz)});
        return out;
    }

    // ─── Commande /ws conquest room ───

    private static FortressGen.Kind kindArg(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        FortressGen.Kind k = kindOf(StringArgumentType.getString(c, "kind"));
        if (k == null) throw new com.mojang.brigadier.exceptions.SimpleCommandExceptionType(WSLang.c("conquest.room.bad_kind")).create();
        return k;
    }

    public static LiteralArgumentBuilder<CommandSourceStack> command() {
        var kinds = (com.mojang.brigadier.suggestion.SuggestionProvider<CommandSourceStack>) (c, sb) ->
                SharedSuggestionProvider.suggest(java.util.Arrays.stream(FortressGen.Kind.values()).map(ConquestRooms::kindId), sb);
        var themes = (com.mojang.brigadier.suggestion.SuggestionProvider<CommandSourceStack>) (c, sb) ->
                SharedSuggestionProvider.suggest(FortressTheme.all().stream().map(t -> t.id).distinct(), sb);
        var names = (com.mojang.brigadier.suggestion.SuggestionProvider<CommandSourceStack>) (c, sb) -> {
            FortressGen.Kind k = kindOf(StringArgumentType.getString(c, "kind"));
            return SharedSuggestionProvider.suggest(k == null ? Stream.<String>empty() : variants().getOrDefault(k, List.of()).stream().map(v -> v.name), sb);
        };
        return Commands.literal("room")
                .then(Commands.literal("edit")
                        .then(Commands.argument("kind", StringArgumentType.word()).suggests(kinds)
                                .executes(c -> edit(c.getSource().getPlayerOrException(), kindArg(c), 0, null, null))
                                .then(Commands.argument("size", IntegerArgumentType.integer(9, 21))
                                        .executes(c -> edit(c.getSource().getPlayerOrException(), kindArg(c), IntegerArgumentType.getInteger(c, "size"), null, null))
                                        .then(Commands.argument("theme", StringArgumentType.word()).suggests(themes)
                                                .executes(c -> edit(c.getSource().getPlayerOrException(), kindArg(c), IntegerArgumentType.getInteger(c, "size"),
                                                        StringArgumentType.getString(c, "theme"), null))))))
                .then(Commands.literal("load")
                        .then(Commands.argument("kind", StringArgumentType.word()).suggests(kinds)
                                .then(Commands.argument("name", StringArgumentType.word()).suggests(names)
                                        .executes(c -> {
                                            FortressGen.Kind k = kindArg(c);
                                            RoomVariant v = find(k, StringArgumentType.getString(c, "name"));
                                            if (v == null) {
                                                c.getSource().sendFailure(WSLang.c("conquest.room.unknown", StringArgumentType.getString(c, "name")));
                                                return 0;
                                            }
                                            return edit(c.getSource().getPlayerOrException(), k, new int[]{v.sx, v.sz}, themeOf(v.name), v, v.name);
                                        }))))
                .then(Commands.literal("theme")
                        .then(Commands.argument("kind", StringArgumentType.word()).suggests(kinds)
                                .then(Commands.argument("name", StringArgumentType.word()).suggests(names)
                                        .then(Commands.argument("theme", StringArgumentType.word()).suggests(themes)
                                                .executes(c -> editTheme(c.getSource().getPlayerOrException(), kindArg(c),
                                                        baseOf(StringArgumentType.getString(c, "name")), StringArgumentType.getString(c, "theme")))))))
                .then(Commands.literal("save")
                        .then(Commands.argument("name", StringArgumentType.word())
                                .executes(c -> save(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "name")))))
                .then(Commands.literal("cancel").executes(c -> cancel(c.getSource().getPlayerOrException())))
                .then(Commands.literal("list").executes(c -> list(c.getSource())))
                .then(Commands.literal("delete")
                        .then(Commands.argument("kind", StringArgumentType.word()).suggests(kinds)
                                .then(Commands.argument("name", StringArgumentType.word()).suggests(names)
                                        .executes(c -> delete(c.getSource(), kindArg(c), StringArgumentType.getString(c, "name"))))));
    }
}
