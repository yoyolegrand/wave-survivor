package com.wavesurvivor.horde.hearth;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.horde.build.BuildingCatalog;
import com.wavesurvivor.horde.kingdom.KingdomTreasury.Res;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 2.3 — RÉGLAGES DES FOYERS : {@code config/wavesurvivor/hearths.json}. Base livrée dans le jar
 * ({@code defaults/wavesurvivor/hearths.json}), fichier du joueur créé vide et fusionné par-dessus (les listes
 * {@code levels} et {@code deposit} sont remplacées en entier si le joueur les donne), copie de référence
 * {@code hearths.defaults.json}. Relu par {@code /ws reload}.
 */
public final class HearthConfig {

    public boolean enabled = true;
    /** Foyer léger (le lit d'un joueur) : menace et, plus tard, petits assauts. */
    public boolean lightHearths = true;
    /** Foyers établis par propriétaire. */
    public int maxPerTeam = 3;
    public int coreBaseHp = 500, coreHpPerLevel = 100;
    /** Cœur à moins de ce rayon d'une cloche : village protégé ; part des échanges avec ses villageois (% des émeraudes). */
    public int protectedVillageRadius = 32;
    public double villageTradeSharePct = 10;
    /** Plafond de la réserve, par ressource. */
    public int reserveCap = 600;   // (avant la 6c ; remplacé par reserveBase / reservePerLevel / warehousePerLevel)
    /** 6c — Plafond de la réserve : base + par niveau du foyer + par niveau d'Entrepôt. */
    public int reserveBase = 300, reservePerLevel = 200, warehousePerLevel = 400;
    /** 6c — Production par jour (niveaux 1 / 2 / 3) : Scierie (Bois), Carrière (Pierre), Mine (Fer), Marché d'un village protégé (Monnaie). */
    public List<Integer> sawmill = new ArrayList<>(List.of(40, 60, 90)), quarry = new ArrayList<>(List.of(60, 80, 120)),
            mine = new ArrayList<>(List.of(8, 12, 18)), market = new ArrayList<>(List.of(12, 18, 25));
    /** Mine « Filon » : Essence par jour. Bâtiment d'économie : menace en plus par jour (%). Jours rattrapés au plus. */
    public int veinEssence = 1, maxCatchUpDays = 30;
    public double economyThreatPerDay = 0.5;
    /** Maximum par foyer de chaque bâtiment d'économie (Marché : 1). */
    public int economyMax = 2;
    /** Pierre de rappel : coût en Essence et recharge (s). Autel de bénédiction : coût d'un changement (Essence). */
    public int recallEssence = 2, recallCooldownSeconds = 600, altarChangeEssence = 2;

    public int prod(List<Integer> l, int lvl) {
        if (l == null || l.isEmpty()) return 0;
        return Math.max(0, l.get(Math.max(0, Math.min(l.size() - 1, lvl - 1))));
    }
    /** Retrait de la réserve en objets : perte (%). Démontage d'une défense : part remboursée (%). */
    public double withdrawLossPct = 20;
    public double dismantleRefundPct = 50;
    /** Les défenses d'un foyer tirent sur les monstres hostiles de la zone, même sans assaut. */
    public boolean defensesOutsideAssault = true;
    /** Foyer léger : gains de menace ×. Foyer établi à moins de ce rayon du lit : il remplace le foyer léger. */
    public double lightThreatMult = 0.5;
    public int lightReplaceRadius = 64;
    /** Défenses actives : −x % de menace par défense et par jour, plafonné. */
    public double defenseThreatPerDay = 1.0, defenseThreatMaxPerDay = 3.0;
    /** Trêve : aucune menace pendant N jours, puis recharge. */
    public int truceDays = 3, truceCooldownDays = 7;
    /** Tours du Glaneur (économie) : maximum par foyer, hors emplacements de défense. */
    public int gleanersMax = 2;
    // ─── 5b : assauts ───
    /** Vagues d'un assaut, par niveau du foyer (1 à 5). */
    public List<Integer> assaultWaves = new ArrayList<>(List.of(3, 3, 4, 5, 6));
    /** Difficulté du foyer (Facile, Normal, Difficile) : nombre de monstres et PR ×. */
    public List<Double> difficultyMult = new ArrayList<>(List.of(0.75, 1.0, 1.5));
    /** Victoire : PR par vague × (1 + prLevelBonus × niveau), XP du foyer et Monnaie (réserve) par vague. */
    public double prPerWave = 8, prLevelBonus = 0.1;
    public int xpPerWave = 100, moneyPerWave = 10;
    /** Défaite (pillage) : % de chaque ressource perdu, PV des défenses ramenés à ce %, PV du Cœur après. */
    public double pillagePct = 25, pillageDefensePct = 50, coreAfterDefeatPct = 50;
    /** Coups : portée sur le Cœur (blocs), part des dégâts d'un monstre infligée à une défense qu'il frôle. */
    public double coreReach = 2.5, defenseHitMult = 0.5;
    /** Foyer léger : taille de la vague, PR par monstre tué (plafond par joueur), délai de grâce après la connexion (s). */
    public int lightMin = 5, lightMax = 12, lightPrPerKill = 2, lightPrMax = 20, lightGraceSeconds = 300;

    public int wavesFor(int lvl) {
        if (assaultWaves == null || assaultWaves.isEmpty()) return 3;
        return Math.max(1, assaultWaves.get(Math.max(0, Math.min(assaultWaves.size() - 1, lvl - 1))));
    }

    public double diffMult(int d) {
        if (difficultyMult == null || difficultyMult.isEmpty()) return 1.0;
        return Math.max(0.1, difficultyMult.get(Math.max(0, Math.min(difficultyMult.size() - 1, d))));
    }

    // ─── 5c : siège, dégâts, restauration ───
    /** restore : les blocs posés cassés pendant un assaut sont restaurés ensuite ; none : rien n'est cassé ; real : dégâts définitifs. */
    public String damageMode = "restore";
    /** Blocs restaurés par tick (et par foyer). */
    public int restorePerTick = 4;
    /** Unités de siège dans les assauts à partir de ce niveau du foyer (une de plus par niveau au-delà). */
    public int siegeFromLevel = 3;

    public List<Level> levels = new ArrayList<>();
    public List<Deposit> deposit = new ArrayList<>();
    /** Objet rendu au retrait, par ressource (clé money / stone / logs / iron / essence). */
    public Map<String, String> withdraw = new LinkedHashMap<>();

    public static final class Level {
        public int xp;
        public Map<String, Integer> cost = new LinkedHashMap<>();
        public int radius = 24, defenses = 2, garrison = 0;
    }

    public static final class Deposit {
        /** Objet (« minecraft:emerald ») ou tag (« #minecraft:logs »). */
        public String item;
        public String res;
        public int amount = 1;
        /** Nombre d'objets pour {@code amount} ressources (planches : 4). */
        public int per = 1;
    }

    // ─── Accès ───

    public int maxLevel() { return Math.max(1, levels.size()); }

    /** Réglages du niveau {@code lvl} (1 à maxLevel). */
    public Level level(int lvl) {
        if (levels.isEmpty()) return new Level();
        return levels.get(Math.max(0, Math.min(levels.size() - 1, lvl - 1)));
    }

    /** Coût d'un niveau, en lignes de ressources. */
    public static List<com.wavesurvivor.horde.kingdom.KingdomCosts.Cost> costOf(Level l) {
        List<com.wavesurvivor.horde.kingdom.KingdomCosts.Cost> out = new ArrayList<>();
        if (l == null || l.cost == null) return out;
        l.cost.forEach((k, v) -> {
            Res r = BuildingCatalog.res(k);
            if (r != null && v != null && v > 0) out.add(new com.wavesurvivor.horde.kingdom.KingdomCosts.Cost(r, v));
        });
        return out;
    }

    // ─── Chargement ───

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static HearthConfig current;

    public static synchronized HearthConfig get() {
        if (current == null) reload();
        return current;
    }

    private static JsonObject builtin() {
        try (InputStream in = HearthConfig.class.getResourceAsStream("/defaults/wavesurvivor/hearths.json")) {
            if (in != null) return JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (Exception e) {
            WaveSurvivorMod.LOGGER.warn("[Foyers] Base hearths.json illisible : {}", e.toString());
        }
        return GSON.toJsonTree(new HearthConfig()).getAsJsonObject();
    }

    private static void merge(JsonObject base, JsonObject over) {
        for (Map.Entry<String, JsonElement> e : over.entrySet()) {
            JsonElement b = base.get(e.getKey());
            if (b != null && b.isJsonObject() && e.getValue().isJsonObject()) merge(b.getAsJsonObject(), e.getValue().getAsJsonObject());
            else base.add(e.getKey(), e.getValue());
        }
    }

    public static synchronized void reload() {
        JsonObject base = builtin();
        Path f = FMLPaths.CONFIGDIR.get().resolve("wavesurvivor").resolve("hearths.json");
        try {
            Files.createDirectories(f.getParent());
            Files.writeString(f.resolveSibling("hearths.defaults.json"), GSON.toJson(builtin()), StandardCharsets.UTF_8);
            if (Files.exists(f)) merge(base, JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8)).getAsJsonObject());
            else Files.writeString(f, "{\n}\n", StandardCharsets.UTF_8);
        } catch (Exception e) {
            WaveSurvivorMod.LOGGER.warn("[Foyers] Lecture de {} impossible ({}) : réglages livrés.", f, e.toString());
            base = builtin();
        }
        HearthConfig c;
        try {
            c = GSON.fromJson(base, HearthConfig.class);
        } catch (Exception e) {
            WaveSurvivorMod.LOGGER.warn("[Foyers] hearths.json invalide ({}) : réglages livrés.", e.toString());
            c = GSON.fromJson(builtin(), HearthConfig.class);
        }
        if (c.levels == null || c.levels.isEmpty()) c.levels = GSON.fromJson(builtin(), HearthConfig.class).levels;
        if (c.deposit == null) c.deposit = new ArrayList<>();
        if (c.withdraw == null) c.withdraw = new LinkedHashMap<>();
        current = c;
    }
}
