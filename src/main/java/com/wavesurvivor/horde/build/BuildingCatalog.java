package com.wavesurvivor.horde.build;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.wavesurvivor.horde.kingdom.KingdomTreasury.Res;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 2.3 — CATALOGUE DES BÂTIMENTS : tous les prix de construction, d'amélioration et de spécialisation, dans
 * {@code config/wavesurvivor/buildings.json} (relu par {@code /ws reload}).
 *  - Base livrée dans le jar ({@code defaults/wavesurvivor/buildings.json}) = les prix historiques du Kingdom, à l'identique ;
 *  - le fichier du joueur (créé vide) ne contient que ce qu'il change ; {@code buildings.defaults.json} montre la base ;
 *  - une valeur absente, négative ou illisible reprend la valeur livrée (jamais « gratuit » par erreur) ;
 *  - {@code kingdomCostMultiplier} / {@code hearthCostMultiplier} : multiplicateurs de tous les prix du mode (1,0 = inchangé).
 * Le serveur envoie le catalogue résolu aux clients (connexion, puis après chaque rechargement) : la boutique affiche les vrais prix.
 */
public final class BuildingCatalog {

    private BuildingCatalog() {}

    /** Journal propre (pas WaveSurvivorMod : le catalogue reste testable hors de Minecraft). */
    private static final org.apache.logging.log4j.Logger LOG = org.apache.logging.log4j.LogManager.getLogger("WS-Catalogue");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String RES_PATH = "/defaults/wavesurvivor/buildings.json";

    /** Catalogue en vigueur (remplacé d'un bloc : lu sans verrou par le client et le serveur intégré). */
    private static volatile Snapshot current;

    private record Snapshot(Map<String, BuildingDef> defs, double kingdomMult, double hearthMult) {}

    // ─── Lecture ───

    public static BuildingDef get(String id) {
        return snap().defs.get(id);
    }

    public static Map<String, BuildingDef> all() {
        return snap().defs;
    }

    public static double kingdomMultiplier() { return snap().kingdomMult; }

    public static double hearthMultiplier() { return snap().hearthMult; }

    /** Applique un multiplicateur à un montant (arrondi, jamais 0 si le prix de base ne l'est pas). */
    public static int scale(int n, double mult) {
        if (n <= 0) return 0;
        if (mult == 1.0) return n;
        return Math.max(1, (int) Math.round(n * mult));
    }

    private static Snapshot snap() {
        Snapshot s = current;
        if (s == null) {
            synchronized (BuildingCatalog.class) {
                if (current == null) reload();
                s = current;
            }
        }
        return s;
    }

    // ─── Chargement (serveur) ───

    private static Path file() {
        return FMLPaths.CONFIGDIR.get().resolve("wavesurvivor").resolve("buildings.json");
    }

    /** Base livrée (jar). */
    static JsonObject builtin() {
        try (InputStream in = BuildingCatalog.class.getResourceAsStream(RES_PATH)) {
            if (in != null) return JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (Exception e) {
            LOG.error("[Catalogue] Base buildings.json illisible : {}", e.toString());
        }
        return new JsonObject();
    }

    /** Relit la base et le fichier du joueur (démarrage du serveur, /ws reload). */
    public static synchronized void reload() {
        JsonObject base = builtin();
        JsonObject over = new JsonObject();
        try {
            Path f = file();
            Files.createDirectories(f.getParent());
            Files.writeString(f.resolveSibling("buildings.defaults.json"), GSON.toJson(base), StandardCharsets.UTF_8);
            if (Files.exists(f)) {
                JsonElement e = JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8));
                if (e != null && e.isJsonObject()) over = e.getAsJsonObject();
            } else {
                Files.writeString(f, "{\n}\n", StandardCharsets.UTF_8);
            }
        } catch (Exception e) {
            LOG.warn("[Catalogue] Lecture de buildings.json impossible ({}) : prix livrés.", e.toString());
        }
        current = resolve(base, over);
        LOG.info("[Catalogue] {} bâtiments chargés (×{} Kingdom, ×{} Foyers).",
                current.defs.size(), current.kingdomMult, current.hearthMult);
    }

    /** Pour les tests : catalogue résolu depuis la base livrée seule. */
    public static synchronized void loadBuiltinOnly() {
        current = resolve(builtin(), new JsonObject());
    }

    /** Pour les tests : base livrée + surcouche donnée. */
    static synchronized void loadWith(JsonObject over) {
        current = resolve(builtin(), over);
    }

    /** Base + surcouche du joueur, validée valeur par valeur contre la base. */
    static Snapshot resolve(JsonObject base, JsonObject over) {
        double km = mult(over, base, "kingdomCostMultiplier");
        double hm = mult(over, base, "hearthCostMultiplier");
        JsonObject bb = obj(base, "buildings"), ob = obj(over, "buildings");
        Map<String, BuildingDef> out = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> e : bb.entrySet()) {
            if (!e.getValue().isJsonObject()) continue;
            JsonObject b = e.getValue().getAsJsonObject();
            JsonObject o = ob.has(e.getKey()) && ob.get(e.getKey()).isJsonObject() ? ob.getAsJsonObject(e.getKey()) : new JsonObject();
            out.put(e.getKey(), def(e.getKey(), b, o));
        }
        // Bâtiments ajoutés par le joueur (non livrés) : lus tels quels, lignes invalides ignorées
        for (Map.Entry<String, JsonElement> e : ob.entrySet()) {
            if (out.containsKey(e.getKey()) || !e.getValue().isJsonObject()) continue;
            out.put(e.getKey(), def(e.getKey(), new JsonObject(), e.getValue().getAsJsonObject()));
        }
        return new Snapshot(Collections.unmodifiableMap(out), km, hm);
    }

    private static double mult(JsonObject over, JsonObject base, String k) {
        double d = 1.0;
        try { if (base.has(k)) d = base.get(k).getAsDouble(); } catch (Exception ignored) { }
        if (over.has(k)) {
            try {
                double v = over.get(k).getAsDouble();
                if (v > 0 && v < 100) return v;
            } catch (Exception ignored) { }
            LOG.warn("[Catalogue] {} invalide : valeur livrée ({}).", k, d);
        }
        return d > 0 ? d : 1.0;
    }

    private static JsonObject obj(JsonObject o, String k) {
        return o.has(k) && o.get(k).isJsonObject() ? o.getAsJsonObject(k) : new JsonObject();
    }

    private static BuildingDef def(String id, JsonObject b, JsonObject o) {
        String cat = str(o, "category", str(b, "category", ""));
        Map<Res, Integer> cost = cost(id + ".cost", b.get("cost"), o.get("cost"));
        List<Map<Res, Integer>> ups = new ArrayList<>();
        JsonArray bu = b.has("upgrades") && b.get("upgrades").isJsonArray() ? b.getAsJsonArray("upgrades") : new JsonArray();
        JsonArray ou = o.has("upgrades") && o.get("upgrades").isJsonArray() ? o.getAsJsonArray("upgrades") : null;
        if (o.has("upgrades") && ou == null) LOG.warn("[Catalogue] {}.upgrades n'est pas une liste : valeurs livrées.", id);
        // Liste du joueur plus courte : les niveaux suivants gardent leur prix livré (jamais un niveau gratuit par oubli)
        int n = Math.max(bu.size(), ou != null ? ou.size() : 0);
        for (int i = 0; i < n; i++) {
            ups.add(cost(id + ".upgrades[" + i + "]", i < bu.size() ? bu.get(i) : null, ou != null && i < ou.size() ? ou.get(i) : null));
        }
        Map<String, Map<Res, Integer>> vc = new LinkedHashMap<>();
        JsonObject bv = obj(b, "variantCosts"), ov = obj(o, "variantCosts");
        for (Map.Entry<String, JsonElement> e : bv.entrySet()) vc.put(e.getKey(), cost(id + ".variantCosts." + e.getKey(), e.getValue(), ov.get(e.getKey())));
        for (Map.Entry<String, JsonElement> e : ov.entrySet()) {
            if (vc.containsKey(e.getKey())) continue;
            // Prix propre à une spécialisation ajouté par le joueur : complété par le dernier niveau livré
            JsonElement fallback = bu.size() > 0 ? bu.get(bu.size() - 1) : null;
            vc.put(e.getKey(), cost(id + ".variantCosts." + e.getKey(), fallback, e.getValue()));
        }
        int count = 1;
        try { if (b.has("count")) count = b.get("count").getAsInt(); } catch (Exception ignored) { }
        if (o.has("count")) {
            try {
                int c = o.get("count").getAsInt();
                if (c >= 1) count = c;
                else LOG.warn("[Catalogue] {}.count invalide : valeur livrée.", id);
            } catch (Exception ex) {
                LOG.warn("[Catalogue] {}.count illisible : valeur livrée.", id);
            }
        }
        JsonObject stats = obj(b, "stats").deepCopy();
        for (Map.Entry<String, JsonElement> e : obj(o, "stats").entrySet()) stats.add(e.getKey(), e.getValue());
        return new BuildingDef(id, cat, cost, ups, vc, count, stats);
    }

    private static String str(JsonObject o, String k, String def) {
        try { return o.has(k) ? o.get(k).getAsString() : def; } catch (Exception e) { return def; }
    }

    /** Ressource d'une clé du fichier : « money », « stone », « logs » (ou « wood »), « iron », « essence ». */
    public static Res res(String k) {
        String s = k.toLowerCase(Locale.ROOT).trim();
        if (s.equals("wood")) return Res.WOOD;
        for (Res r : Res.values()) if (r.key.equals(s) || r.name().toLowerCase(Locale.ROOT).equals(s)) return r;
        return null;
    }

    /** Un prix : base livrée, puis chaque valeur valide du joueur (entier ≥ 0) ; le reste garde la valeur livrée. */
    private static Map<Res, Integer> cost(String where, JsonElement base, JsonElement over) {
        Map<Res, Integer> m = new LinkedHashMap<>();
        if (base != null && base.isJsonObject()) {
            for (Map.Entry<String, JsonElement> e : base.getAsJsonObject().entrySet()) {
                Res r = res(e.getKey());
                if (r == null) continue;
                try { m.put(r, Math.max(0, e.getValue().getAsInt())); } catch (Exception ignored) { }
            }
        }
        if (over == null || over.isJsonNull()) return m;
        if (!over.isJsonObject()) {
            LOG.warn("[Catalogue] {} n'est pas un objet {\"money\": …} : valeur livrée.", where);
            return m;
        }
        for (Map.Entry<String, JsonElement> e : over.getAsJsonObject().entrySet()) {
            Res r = res(e.getKey());
            if (r == null) {
                LOG.warn("[Catalogue] {} : ressource inconnue « {} » (money, stone, logs, iron, essence).", where, e.getKey());
                continue;
            }
            int v = -1;
            try {
                if (e.getValue().isJsonPrimitive() && e.getValue().getAsJsonPrimitive().isNumber()) {
                    double d = e.getValue().getAsDouble();
                    if (d == Math.floor(d) && d >= 0 && d <= 1_000_000) v = (int) d;
                }
            } catch (Exception ignored) { }
            if (v < 0) {
                LOG.warn("[Catalogue] {}.{} invalide ({}) : valeur livrée.", where, e.getKey(), e.getValue());
                continue;
            }
            m.put(r, v);
        }
        return m;
    }

    // ─── Synchronisation (catalogue résolu → clients) ───

    /** Catalogue résolu en JSON (envoyé aux clients). */
    public static String toJson() {
        Snapshot s = snap();
        JsonObject root = new JsonObject();
        root.addProperty("kingdomCostMultiplier", s.kingdomMult);
        root.addProperty("hearthCostMultiplier", s.hearthMult);
        JsonObject bs = new JsonObject();
        for (BuildingDef d : s.defs.values()) {
            JsonObject b = new JsonObject();
            b.addProperty("category", d.category);
            b.add("cost", costJson(d.cost));
            JsonArray ups = new JsonArray();
            for (Map<Res, Integer> u : d.upgrades) ups.add(costJson(u));
            b.add("upgrades", ups);
            JsonObject vc = new JsonObject();
            d.variantCosts.forEach((k, v) -> vc.add(k, costJson(v)));
            b.add("variantCosts", vc);
            b.addProperty("count", d.count);
            b.add("stats", d.stats);
            bs.add(d.id, b);
        }
        root.add("buildings", bs);
        return root.toString();
    }

    private static JsonObject costJson(Map<Res, Integer> m) {
        JsonObject o = new JsonObject();
        m.forEach((r, n) -> o.addProperty(r.key, n));
        return o;
    }

    /** Client : catalogue reçu du serveur (déjà résolu). */
    public static void applyFromServer(String json) {
        try {
            JsonObject o = JsonParser.parseString(json).getAsJsonObject();
            current = resolve(o, new JsonObject());
        } catch (Exception e) {
            LOG.warn("[Catalogue] Catalogue reçu illisible : {}", e.toString());
        }
    }

    public static void sendTo(ServerPlayer p) {
        if (com.wavesurvivor.network.NetworkHandler.CHANNEL == null) return;
        com.wavesurvivor.network.NetworkHandler.CHANNEL.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> p),
                new com.wavesurvivor.network.BuildingCatalogPacket(toJson()));
    }

    public static void sendToAll() {
        if (com.wavesurvivor.network.NetworkHandler.CHANNEL == null) return;
        com.wavesurvivor.network.NetworkHandler.CHANNEL.send(net.minecraftforge.network.PacketDistributor.ALL.noArg(),
                new com.wavesurvivor.network.BuildingCatalogPacket(toJson()));
    }

    @Mod.EventBusSubscriber(modid = com.wavesurvivor.WaveSurvivorMod.MODID)
    public static final class BuildingCatalogEvents {
        private BuildingCatalogEvents() {}

        /** Démarrage d'un monde : relit la config locale (efface un catalogue reçu d'un autre serveur). */
        @SubscribeEvent
        public static void catalogServerStarting(ServerStartingEvent e) {
            reload();
        }

        @SubscribeEvent
        public static void catalogLogin(PlayerEvent.PlayerLoggedInEvent e) {
            if (e.getEntity() instanceof ServerPlayer sp) sendTo(sp);
        }
    }
}
