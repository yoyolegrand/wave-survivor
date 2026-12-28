package com.wavesurvivor.diag;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.annotations.SerializedName;
import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.i18n.WSLang;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.registries.ForgeRegistries;

import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * 2.3 — {@code /ws doctor} : DIAGNOSTIC du mod et de sa configuration (op niveau 2). Rapport coloré dans le chat et fichier
 * {@code logs/wavesurvivor-doctor-<date>.txt}. Vérifie : mods requis (déduits des identifiants utilisés par chaque horde, + ceux
 * de la Conquête), lecture des JSON de {@code config/wavesurvivor/}, champs inconnus ou hors bornes des hordes, identifiants
 * d'entités / d'objets inconnus, contenus livrés masqués par une ancienne copie de config, parties sauvegardées ou en cours sans
 * joueurs, et les interventions du garde-fou de phase.
 */
public final class WsDoctor {

    private WsDoctor() {}

    enum Lv { OK, INFO, WARN, ERR }

    private record Line(Lv lv, String text) {}

    private static final Pattern RL = Pattern.compile("^[a-z0-9_.-]+:[a-z0-9_/.-]+$");
    private static final Set<String> ENTITY_KEYS = Set.of("entityType", "baseEntityType", "minionType", "entityId", "mobType", "summonType");
    private static final Set<String> ITEM_KEYS = Set.of("item", "itemId", "itemName");
    private static final int CHAT_MAX = 45;

    private final List<Line> lines = new ArrayList<>();

    private void add(Lv lv, String key, Object... args) { lines.add(new Line(lv, WSLang.t(key, args))); }

    private void section(String key) { lines.add(new Line(null, WSLang.t(key))); }

    public static int run(CommandSourceStack src) {
        WsDoctor d = new WsDoctor();
        MinecraftServer srv = src.getServer();
        try {
            d.mods();
            d.configs();
            d.ids();
            d.shipped();
            d.sessions(srv);
            d.watchdog();
        } catch (Exception e) {
            d.add(Lv.ERR, "doctor.crash", e.toString());
            WaveSurvivorMod.LOGGER.error("[Doctor] Erreur pendant le diagnostic", e);
        }
        int err = 0, warn = 0;
        for (Line l : d.lines) {
            if (l.lv == Lv.ERR) err++;
            else if (l.lv == Lv.WARN) warn++;
        }
        String summary = WSLang.t("doctor.summary", err, warn);
        Path file = d.writeFile(summary);
        // Chat : titre, lignes (tronquées au-delà de CHAT_MAX), résumé, chemin du fichier
        src.sendSuccess(() -> Component.literal("§6§l" + WSLang.t("doctor.title")), false);
        int shown = 0;
        for (Line l : d.lines) {
            if (shown++ >= CHAT_MAX) {
                int rest = d.lines.size() - CHAT_MAX;
                src.sendSuccess(() -> Component.literal("§8" + WSLang.t("doctor.more", rest)), false);
                break;
            }
            String t = l.lv == null ? "§6" + l.text : color(l.lv) + l.text;
            src.sendSuccess(() -> Component.literal(t), false);
        }
        String sumCol = (err > 0 ? "§c" : warn > 0 ? "§e" : "§a") + "§l" + summary;
        src.sendSuccess(() -> Component.literal(sumCol), false);
        if (file != null) src.sendSuccess(() -> Component.literal("§7" + WSLang.t("doctor.file", file.toString())), false);
        return err == 0 ? 1 : 0;
    }

    private static String color(Lv lv) {
        return switch (lv) {
            case OK -> "§a✓ §7";
            case INFO -> "§b• §7";
            case WARN -> "§e⚠ §f";
            case ERR -> "§c✗ §f";
        };
    }

    private Path writeFile(String summary) {
        try {
            Path dir = FMLPaths.GAMEDIR.get().resolve("logs");
            Files.createDirectories(dir);
            Path f = dir.resolve("wavesurvivor-doctor-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss")) + ".txt");
            StringBuilder sb = new StringBuilder(strip(WSLang.t("doctor.title"))).append("\n\n");
            for (Line l : lines) {
                if (l.lv == null) sb.append("\n== ").append(strip(l.text)).append(" ==\n");
                else sb.append(switch (l.lv) { case OK -> "[OK]   "; case INFO -> "[INFO] "; case WARN -> "[WARN] "; case ERR -> "[ERR]  "; })
                        .append(strip(l.text)).append('\n');
            }
            sb.append("\n").append(strip(summary)).append('\n');
            Files.writeString(f, sb.toString(), StandardCharsets.UTF_8);
            return FMLPaths.GAMEDIR.get().relativize(f);
        } catch (Exception e) {
            WaveSurvivorMod.LOGGER.warn("[Doctor] Écriture du rapport impossible : {}", e.toString());
            return null;
        }
    }

    private static String strip(String s) { return s == null ? "" : s.replaceAll("§.", ""); }

    // ─── 1. Mods requis ───

    /** Espaces de noms utilisés par chaque horde (identifiants d'entités et d'objets) → hordes concernées. */
    private final Map<String, Set<String>> missingNs = new TreeMap<>();
    private final Map<String, Set<String>> unknownEntities = new TreeMap<>();
    private final Map<String, Set<String>> unknownItems = new TreeMap<>();

    private void mods() {
        section("doctor.sec.mods");
        scanIds();
        if (missingNs.isEmpty()) add(Lv.OK, "doctor.mods_ok");
        for (var e : missingNs.entrySet()) add(Lv.ERR, "doctor.mod_missing", e.getKey(), String.join(", ", e.getValue()));
        try {
            List<String> cm = com.wavesurvivor.horde.conquest.ConquestManager.missingMods();
            if (!cm.isEmpty()) add(Lv.WARN, "doctor.conquest_missing", String.join(", ", cm));
            else add(Lv.OK, "doctor.conquest_ok");
        } catch (Exception ignored) { }
    }

    /** Parcourt toute la configuration chargée (hordes, entités…) à la recherche d'identifiants d'entités / d'objets. */
    private void scanIds() {
        var cfg = WaveSurvivorMod.getConfig();
        if (cfg == null) return;
        JsonElement root = new Gson().toJsonTree(cfg);
        if (!root.isJsonObject()) return;
        for (var top : root.getAsJsonObject().entrySet()) {
            if (!top.getValue().isJsonArray()) continue;
            for (JsonElement item : top.getValue().getAsJsonArray()) {
                String where = top.getKey();
                if (item.isJsonObject()) {
                    JsonObject o = item.getAsJsonObject();
                    for (String k : new String[]{"hordeName", "name", "id"})
                        if (o.has(k) && o.get(k).isJsonPrimitive()) { where = top.getKey().replace("Config", "").replace("Multi", "") + " « " + o.get(k).getAsString() + " »"; break; }
                }
                walk(item, null, where);
            }
        }
    }

    private void walk(JsonElement e, String key, String where) {
        if (e == null || e.isJsonNull()) return;
        if (e.isJsonObject()) {
            for (var en : e.getAsJsonObject().entrySet()) walk(en.getValue(), en.getKey(), where);
        } else if (e.isJsonArray()) {
            for (JsonElement x : e.getAsJsonArray()) walk(x, key, where);
        } else if (key != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isString()) {
            boolean ent = ENTITY_KEYS.contains(key), itm = ITEM_KEYS.contains(key);
            if (!ent && !itm) return;
            String v = e.getAsString().trim();
            if (!RL.matcher(v).matches()) return;
            if (itm && com.wavesurvivor.horde.conquest.ConquestRules.isSpecialItemToken(v)) return;   // 2.3 : jetons de la Conquête
            if (v.startsWith("roulettechest:key_")) {   // clé de nos coffres mystère : pseudo-objet du mod, pas un mod manquant
                if (com.wavesurvivor.horde.loot.LootItems.findChestConfig(v.substring("roulettechest:key_".length())) == null)
                    unknownItems.computeIfAbsent(v, k -> new TreeSet<>()).add(where);
                return;
            }
            String ns = v.substring(0, v.indexOf(':'));
            if (!ns.equals("minecraft") && !ModList.get().isLoaded(ns)) {
                missingNs.computeIfAbsent(ns, k -> new TreeSet<>()).add(where);
                return;
            }
            ResourceLocation rl = ResourceLocation.tryParse(v);
            if (rl == null) return;
            if (ent && !ForgeRegistries.ENTITY_TYPES.containsKey(rl)) unknownEntities.computeIfAbsent(v, k -> new TreeSet<>()).add(where);
            if (itm && !ForgeRegistries.ITEMS.containsKey(rl)) unknownItems.computeIfAbsent(v, k -> new TreeSet<>()).add(where);
        }
    }

    // ─── 2. Configs ───

    private void configs() {
        section("doctor.sec.configs");
        Path dir = FMLPaths.CONFIGDIR.get().resolve("wavesurvivor");
        int ok = 0, bad = 0;
        if (Files.isDirectory(dir)) {
            try (Stream<Path> s = Files.walk(dir, 3)) {
                for (Path p : (Iterable<Path>) s.filter(f -> f.toString().endsWith(".json"))::iterator) {
                    try {
                        JsonParser.parseString(Files.readString(p, StandardCharsets.UTF_8));
                        ok++;
                    } catch (Exception ex) {
                        bad++;
                        add(Lv.ERR, "doctor.json_error", dir.relativize(p).toString(), firstLine(ex));
                    }
                }
            } catch (Exception ex) {
                add(Lv.WARN, "doctor.json_error", dir.toString(), firstLine(ex));
            }
        }
        if (bad == 0) add(Lv.OK, "doctor.json_ok", ok);
        checkHordeFields(dir.resolve("custom_hordes.json"));
    }

    private static String firstLine(Exception e) {
        String m = e.getMessage() == null ? e.toString() : e.getMessage();
        int i = m.indexOf('\n');
        return i < 0 ? m : m.substring(0, i);
    }

    /** Noms JSON des champs d'une classe (@SerializedName ou nom du champ). */
    private static Set<String> fieldsOf(Class<?> c) {
        Set<String> out = new HashSet<>();
        for (Class<?> k = c; k != null && k != Object.class; k = k.getSuperclass())
            for (Field f : k.getDeclaredFields()) {
                SerializedName sn = f.getAnnotation(SerializedName.class);
                out.add(sn != null ? sn.value() : f.getName());
                if (sn != null) for (String alt : sn.alternate()) out.add(alt);
            }
        return out;
    }

    /** Champs inconnus (faute de frappe, ancienne version) et valeurs hors bornes des hordes du joueur. */
    private void checkHordeFields(Path f) {
        if (!Files.exists(f)) return;
        int before = lines.size();
        try {
            JsonObject root = JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8)).getAsJsonObject();
            Set<String> cdKeys = fieldsOf(com.wavesurvivor.config.model.HordeConfigMultiData.ConfigDataInner.class);
            Set<String> heKeys = fieldsOf(com.wavesurvivor.horde.model.HordeEntity.class);
            List<Map.Entry<String, JsonObject>> hordes = new ArrayList<>();
            if (root.has("hordes") && root.get("hordes").isJsonArray())
                for (JsonElement h : root.getAsJsonArray("hordes"))
                    if (h.isJsonObject()) hordes.add(Map.entry(name(h.getAsJsonObject()), h.getAsJsonObject()));
            if (root.has("patches") && root.get("patches").isJsonObject())
                for (var p : root.getAsJsonObject("patches").entrySet())
                    if (p.getValue().isJsonObject()) hordes.add(Map.entry(p.getKey() + " (patch)", p.getValue().getAsJsonObject()));
            for (var h : hordes) {
                JsonObject cd = h.getValue().has("configData") && h.getValue().get("configData").isJsonObject() ? h.getValue().getAsJsonObject("configData") : null;
                if (cd == null) continue;
                for (String k : cd.keySet()) if (!cdKeys.contains(k)) add(Lv.WARN, "doctor.unknown_field", h.getKey(), k);
                if (cd.has("hordeEntities") && cd.get("hordeEntities").isJsonArray())
                    for (JsonElement he : cd.getAsJsonArray("hordeEntities"))
                        if (he.isJsonObject()) for (String k : he.getAsJsonObject().keySet())
                            if (!heKeys.contains(k)) add(Lv.WARN, "doctor.unknown_field", h.getKey() + " › hordeEntities", k);
                bound(h.getKey(), cd, "totalWaves", 1, 10_000);
                bound(h.getKey(), cd, "spawnRadius", 0, 512);
                for (String k : cd.keySet()) if (k.endsWith("Chance") || k.endsWith("Percent")) bound(h.getKey(), cd, k, 0, 100);
            }
        } catch (Exception ex) {
            add(Lv.ERR, "doctor.json_error", "custom_hordes.json", firstLine(ex));
        }
        if (lines.size() == before) add(Lv.OK, "doctor.fields_ok");
    }

    private static String name(JsonObject h) { return h.has("hordeName") ? h.get("hordeName").getAsString() : "?"; }

    private void bound(String horde, JsonObject o, String k, double min, double max) {
        if (!o.has(k) || !o.get(k).isJsonPrimitive() || !o.get(k).getAsJsonPrimitive().isNumber()) return;
        double v = o.get(k).getAsDouble();
        if (v < min || v > max) add(Lv.WARN, "doctor.out_of_bounds", horde, k, o.get(k).getAsString(), (long) min + "–" + (long) max);
    }

    // ─── 3. Identifiants ───

    private void ids() {
        section("doctor.sec.ids");
        if (unknownEntities.isEmpty() && unknownItems.isEmpty()) add(Lv.OK, "doctor.ids_ok");
        for (var e : unknownEntities.entrySet()) add(Lv.ERR, "doctor.unknown_entity", e.getKey(), String.join(", ", e.getValue()));
        for (var e : unknownItems.entrySet()) add(Lv.ERR, "doctor.unknown_item", e.getKey(), String.join(", ", e.getValue()));
    }

    // ─── 4. Contenus livrés ───

    /** Salles de Conquête livrées : une copie de config du même nom mais différente masque la version du mod. */
    private void shipped() {
        section("doctor.sec.content");
        int checked = 0, masked = 0;
        Path dir = com.wavesurvivor.horde.conquest.ConquestRooms.dir();
        try (InputStream idx = WsDoctor.class.getResourceAsStream("/defaults/wavesurvivor/conquest_rooms/index.txt")) {
            if (idx != null)
                for (String line : new String(idx.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                    line = line.trim();
                    if (line.isEmpty() || line.startsWith("#") || !line.contains("/")) continue;
                    checked++;
                    Path mine = dir.resolve(line + ".nbt");
                    if (!Files.exists(mine)) continue;
                    try (InputStream jar = WsDoctor.class.getResourceAsStream("/defaults/wavesurvivor/conquest_rooms/" + line + ".nbt")) {
                        if (jar == null) continue;
                        var a = NbtIo.readCompressed(jar);
                        net.minecraft.nbt.CompoundTag b;
                        try (InputStream in = Files.newInputStream(mine)) { b = NbtIo.readCompressed(in); }
                        if (!a.equals(b)) {
                            masked++;
                            add(Lv.WARN, "doctor.room_masked", "conquest_rooms/" + line + ".nbt");
                        }
                    }
                }
        } catch (Exception ex) {
            add(Lv.WARN, "doctor.json_error", "conquest_rooms", firstLine(ex));
        }
        if (masked == 0) add(Lv.OK, "doctor.content_ok", checked);
    }

    // ─── 5. Parties ───

    private void sessions(MinecraftServer srv) {
        section("doctor.sec.sessions");
        int before = lines.size();
        boolean players = srv.getPlayerList().getPlayerCount() > 0;
        Map<String, Boolean> running = new LinkedHashMap<>();
        running.put("horde", com.wavesurvivor.horde.HordeManager.get().isRunning());
        running.put("kingdom", com.wavesurvivor.horde.kingdom.KingdomManager.isActive());
        running.put("rift", com.wavesurvivor.horde.rift.RiftManager.isActive());
        running.put("conquest", com.wavesurvivor.horde.conquest.ConquestManager.active());
        running.put("invasion", com.wavesurvivor.horde.invasion.InvasionManager.active());
        for (var e : running.entrySet()) {
            if (!e.getValue()) continue;
            add(players ? Lv.INFO : Lv.WARN, players ? "doctor.mode_running" : "doctor.mode_no_players", e.getKey());
        }
        try {
            if (com.wavesurvivor.horde.HordeSession.get(srv).present() && !running.get("horde") && !running.get("kingdom"))
                add(Lv.INFO, "doctor.session_saved", "horde / kingdom", "/ws resume");
            if (com.wavesurvivor.horde.rift.RiftSession.get(srv).present() && !running.get("rift"))
                add(Lv.INFO, "doctor.session_saved", "rift", "/ws riftresume");
            if (com.wavesurvivor.horde.conquest.ConquestSession.get(srv).present() && !running.get("conquest"))
                add(Lv.INFO, "doctor.session_saved", "conquest", "/ws conquestresume");
        } catch (Exception ignored) { }
        if (lines.size() == before) add(Lv.OK, "doctor.sessions_ok");
    }

    // ─── 6. Garde-fou ───

    private void watchdog() {
        section("doctor.sec.watchdog");
        var c = com.wavesurvivor.horde.watchdog.WatchdogConfig.get();
        if (!c.enabled) add(Lv.WARN, "doctor.watchdog_off");
        var counts = com.wavesurvivor.horde.watchdog.PhaseWatchdog.counts();
        if (counts.isEmpty()) add(Lv.OK, "doctor.watchdog_none");
        else {
            List<String> parts = new ArrayList<>();
            counts.forEach((m, n) -> parts.add(m + " " + n));
            add(Lv.INFO, "doctor.watchdog_counts", String.join(", ", parts));
            for (String h : com.wavesurvivor.horde.watchdog.PhaseWatchdog.history()) lines.add(new Line(Lv.INFO, h));
        }
    }

    /** {@code /ws watchdog} : interventions depuis le démarrage et les 10 dernières. */
    public static int watchdogStatus(CommandSourceStack src) {
        var counts = com.wavesurvivor.horde.watchdog.PhaseWatchdog.counts();
        src.sendSuccess(() -> Component.literal("§6§l" + WSLang.t("watchdog.cmd_title")), false);
        if (counts.isEmpty()) {
            src.sendSuccess(() -> Component.literal("§a" + WSLang.t("doctor.watchdog_none")), false);
            return 1;
        }
        List<String> parts = new ArrayList<>();
        counts.forEach((m, n) -> parts.add(m + " " + n));
        src.sendSuccess(() -> Component.literal("§7" + WSLang.t("doctor.watchdog_counts", String.join(", ", parts))), false);
        for (String h : com.wavesurvivor.horde.watchdog.PhaseWatchdog.history())
            src.sendSuccess(() -> Component.literal("§8" + h).withStyle(ChatFormatting.GRAY), false);
        return 1;
    }
}
