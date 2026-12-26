package com.wavesurvivor.horde.conquest.gen;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.wavesurvivor.WaveSurvivorMod;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.fml.loading.FMLPaths;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 2.2 — Thème (palette) d'une forteresse de la Conquête (DESIGN_CONQUETE.md §3.1.6) : rôles de blocs (mur, mur abîmé, mur fissuré, sol,
 * sol 2, pilier, bordure, bois, barrière, toit, tapis, couleur de bannière, torche, feu de camp, rune).
 * Réglable : config/wavesurvivor/conquest_themes.json (écrit avec les 6 thèmes de départ s'il manque ; un rôle absent ou inconnu = valeur par défaut).
 */
public final class FortressTheme {

    public final String id, nameKey;
    public final Map<String, String> roles = new LinkedHashMap<>();
    /** 2.3 — Poids des modèles de forteresse en montagne (terraces, cliff, pyramid) ; absent = valeur par défaut. */
    public final Map<String, Integer> models = new LinkedHashMap<>();

    /** 2.3 — Rôles de la montagne (fiche §6) : dessus, roche, roche 2, veine, route, couche d'usure, cascade, végétation, pics. */
    public static final String[] MROLES = {"m_top", "m_rock", "m_rock2", "m_vein", "m_road", "m_layer", "m_fall", "m_tree", "m_spike"};

    /**
     * 2.3 — Rôles de l'habillage des façades en montagne (fiche §10.1) : socle, bas, mur courant, fissuré, accent, clés et claveaux,
     * cordons, toit, toit 2. Vide = dérivé des rôles classiques du thème (thèmes perso).
     */
    public static final String[] FROLES = {"f_base", "f_low", "f_mid", "f_crack", "f_acc2", "f_light", "f_trim", "f_roof", "f_roof2"};

    /** Rôle classique de repli d'un rôle d'habillage (thèmes perso). */
    public static String fFallback(String role) {
        return switch (role) {
            case "f_mid" -> "wall";
            case "f_crack" -> "cracked";
            case "f_light" -> "pillar";
            case "f_trim" -> "trim";
            case "f_roof", "f_roof2" -> "roof";
            default -> "wall2";
        };
    }

    /** Valeur par défaut d'un rôle d'habillage pour un thème intégré (« » = repli sur le rôle classique). */
    public static String fDefault(String themeId, String role) {
        String[] v = switch (themeId) {
            case "frost" -> new String[]{"cobbled_deepslate", "deepslate_bricks", "stone_bricks", "cracked_stone_bricks", "tuff", "calcite",
                    "polished_deepslate", "deepslate_tiles", "cracked_deepslate_tiles"};
            case "stone" -> new String[]{"cobbled_deepslate", "andesite", "stone_bricks", "cracked_stone_bricks", "cobblestone", "calcite",
                    "polished_deepslate", "red_terracotta", "terracotta"};
            case "nether" -> new String[]{"blackstone", "polished_blackstone_bricks", "nether_bricks", "cracked_nether_bricks", "basalt", "gold_block",
                    "polished_blackstone_bricks", "nether_wart_block", "nether_bricks"};
            case "desert" -> new String[]{"terracotta", "cut_sandstone", "sandstone", "sandstone", "smooth_sandstone", "smooth_sandstone",
                    "cut_sandstone", "terracotta", "red_terracotta"};
            case "ruins" -> new String[]{"mossy_cobblestone", "mossy_stone_bricks", "stone_bricks", "cracked_stone_bricks", "moss_block", "andesite",
                    "mossy_cobblestone", "deepslate_tiles", "mossy_stone_bricks"};
            case "rift" -> new String[]{"obsidian", "polished_blackstone_bricks", "polished_blackstone_bricks", "crying_obsidian", "purpur_block",
                    "purpur_block", "obsidian", "purple_terracotta", "obsidian"};
            default -> null;
        };
        if (v == null) return "";
        for (int i = 0; i < FROLES.length; i++) if (FROLES[i].equals(role)) return "minecraft:" + v[i];
        return "";
    }

    /**
     * 2.3.1 — Murs intérieurs (salles et couloirs) : bas du mur, mur courant, fissuré, accent rare, bandeau du haut, piliers, plafond.
     * Accordés à l'extérieur du château. Vide = thème perso (murs unis comme avant).
     */
    public static final String[] IROLES = {"i_low", "i_mid", "i_crack", "i_acc", "i_top", "i_pil", "i_ceil"};

    /** Valeur par défaut d'un rôle de mur intérieur ; {@code light} : château de Boss givré, dont la façade est en quartz et diorite. */
    public static String iDefault(String themeId, String role, boolean light) {
        String[] v = switch (themeId) {
            case "frost" -> light
                    ? new String[]{"quartz_bricks", "polished_diorite", "diorite", "packed_ice", "quartz_bricks", "quartz_pillar", "polished_diorite"}
                    : new String[]{"deepslate_bricks", "stone_bricks", "cracked_stone_bricks", "packed_ice", "polished_deepslate", "calcite", "deepslate_tiles"};
            case "stone" -> new String[]{"andesite", "stone_bricks", "cracked_stone_bricks", "mossy_stone_bricks", "polished_deepslate", "smooth_stone", "dark_oak_planks"};
            case "nether" -> new String[]{"polished_blackstone_bricks", "nether_bricks", "cracked_nether_bricks", "red_nether_bricks", "polished_blackstone",
                    "polished_basalt", "polished_blackstone_bricks"};
            case "desert" -> new String[]{"terracotta", "cut_sandstone", "sandstone", "smooth_sandstone", "smooth_sandstone", "chiseled_sandstone", "acacia_planks"};
            case "ruins" -> new String[]{"mossy_cobblestone", "stone_bricks", "cracked_stone_bricks", "moss_block", "mossy_stone_bricks", "andesite", "mossy_stone_bricks"};
            case "rift" -> new String[]{"obsidian", "polished_blackstone_bricks", "cracked_polished_blackstone_bricks", "crying_obsidian", "polished_blackstone",
                    "purpur_pillar", "polished_blackstone_bricks"};
            default -> null;
        };
        if (v == null) return "";
        for (int i = 0; i < IROLES.length; i++) if (IROLES[i].equals(role)) return "minecraft:" + v[i];
        return "";
    }

    /** Rôle classique qui, s'il a été changé par le joueur, passe devant la valeur par défaut d'un rôle intérieur. */
    private static String iBase(String role) {
        return switch (role) {
            case "i_crack" -> "cracked";
            case "i_acc" -> "wall2";
            case "i_pil" -> "pillar";
            default -> "wall";
        };
    }

    /** Les murs intérieurs de ce thème sont habillés (thèmes intégrés, ou thème perso qui règle « i_mid »). */
    public boolean inlay() { return !iDefault(id, "i_mid", false).isEmpty() || roles.containsKey("i_mid"); }

    /** Bloc d'un rôle de mur intérieur : réglé, sinon le mur changé par le joueur, sinon la valeur par défaut du thème. */
    public BlockState inner(String role, boolean light) {
        BlockState s = parse(roles.get(role));
        if (s != null) return s;
        String base = iBase(role), now = roles.get(base), def = iDefault(id, role, light);
        for (FortressTheme t : defaults()) if (t.id.equals(id) && now != null && !now.equals(t.roles.get(base))) return block(base);
        s = parse(def);
        return s != null ? s : block(base);
    }

    /** Végétation possible (rôle m_tree). */
    public static final String[] TREES = {"spruce", "oak", "oak_vines", "crimson", "cactus", "chorus"};

    /** Valeur par défaut d'un rôle de montagne pour un thème intégré (« » = dérivée du sol de l'île du thème). */
    public static String mDefault(String themeId, String role) {
        String[] v = switch (themeId) {
            case "frost" -> new String[]{"minecraft:snow_block", "minecraft:stone", "minecraft:deepslate", "minecraft:packed_ice", "minecraft:packed_ice",
                    "minecraft:snow", "minecraft:blue_ice", "spruce", "minecraft:packed_ice"};
            case "stone" -> new String[]{"minecraft:grass_block", "minecraft:stone", "minecraft:andesite", "minecraft:cobblestone", "minecraft:cobblestone",
                    "", "minecraft:water", "oak", "minecraft:stone"};
            case "nether" -> new String[]{"minecraft:crimson_nylium", "minecraft:blackstone", "minecraft:basalt", "minecraft:magma_block", "minecraft:blackstone",
                    "", "minecraft:lava", "crimson", "minecraft:basalt"};
            case "desert" -> new String[]{"minecraft:sand", "minecraft:terracotta", "minecraft:terracotta", "minecraft:terracotta", "minecraft:cut_sandstone",
                    "", "", "cactus", "minecraft:terracotta"};
            case "ruins" -> new String[]{"minecraft:grass_block", "minecraft:stone", "minecraft:mossy_cobblestone", "minecraft:moss_block", "minecraft:mossy_cobblestone",
                    "minecraft:moss_carpet", "minecraft:water", "oak_vines", "minecraft:mossy_cobblestone"};
            case "rift" -> new String[]{"minecraft:end_stone", "minecraft:end_stone", "minecraft:obsidian", "minecraft:crying_obsidian", "minecraft:purpur_block",
                    "", "", "chorus", "minecraft:obsidian"};
            default -> new String[]{"", "", "", "", "minecraft:cobblestone", "", "", "oak", ""};
        };
        for (int i = 0; i < MROLES.length; i++) if (MROLES[i].equals(role)) return v[i];
        return "";
    }

    /** Rôle de montagne : réglé, sinon la valeur par défaut du thème. */
    public String mrole(String role) {
        String v = roles.get(role);
        return v != null && !v.isBlank() ? v.trim() : role.startsWith("f_") ? fDefault(id, role) : mDefault(id, role);
    }

    /** Modèles de bâtiment proposés (éditeur). */
    public static final String[] MODELS = {"terraces", "cliff", "pyramid"};

    /** Poids d'un modèle : réglé, sinon 1 (la pyramide : givre et nether seulement). */
    public int modelWeight(String m) {
        if ("pyramid".equals(m) && !FortressGen.pyramidAllowed(id)) return 0;
        return Math.max(0, models.getOrDefault(m, 1));
    }

    private static void readModels(JsonObject o, FortressTheme t) {
        if (o == null || !o.has("models") || !o.get("models").isJsonObject()) return;
        for (var e : o.getAsJsonObject("models").entrySet())
            try { t.models.put(e.getKey(), Math.max(0, e.getValue().getAsInt())); } catch (Exception ignored) { }
    }

    private FortressTheme(String id, String... kv) {
        this.id = id;
        this.nameKey = "conquest.theme." + id;
        for (int i = 0; i + 1 < kv.length; i += 2) roles.put(kv[i], kv[i + 1]);
    }

    public static final String[] ROLES = {"wall", "wall2", "cracked", "floor", "floor2", "pillar", "trim", "wood", "fence", "roof",
            "carpet", "banner", "torch", "campfire", "rune"};

    // ─── 6 thèmes de départ ───

    private static List<FortressTheme> defaults() {
        List<FortressTheme> l = new ArrayList<>();
        l.add(new FortressTheme("stone",
                "wall", "minecraft:stone_bricks", "wall2", "minecraft:mossy_stone_bricks", "cracked", "minecraft:cracked_stone_bricks",
                "floor", "minecraft:polished_andesite", "floor2", "minecraft:andesite", "pillar", "minecraft:smooth_stone",
                "trim", "minecraft:dark_oak_planks", "wood", "minecraft:oak_planks", "fence", "minecraft:dark_oak_fence",
                "roof", "minecraft:deepslate_tiles", "carpet", "minecraft:red_carpet", "banner", "red",
                "torch", "minecraft:torch", "campfire", "minecraft:campfire", "rune", "minecraft:sea_lantern"));
        l.add(new FortressTheme("nether",
                "wall", "minecraft:nether_bricks", "wall2", "minecraft:red_nether_bricks", "cracked", "minecraft:cracked_nether_bricks",
                "floor", "minecraft:polished_blackstone", "floor2", "minecraft:blackstone", "pillar", "minecraft:polished_basalt",
                "trim", "minecraft:gold_block", "wood", "minecraft:crimson_planks", "fence", "minecraft:nether_brick_fence",
                "roof", "minecraft:nether_wart_block", "carpet", "minecraft:black_carpet", "banner", "orange",
                "torch", "minecraft:torch", "campfire", "minecraft:campfire", "rune", "minecraft:shroomlight"));
        l.add(new FortressTheme("frost",
                "wall", "minecraft:polished_diorite", "wall2", "minecraft:packed_ice", "cracked", "minecraft:diorite",
                "floor", "minecraft:snow_block", "floor2", "minecraft:polished_andesite", "pillar", "minecraft:quartz_pillar",
                "trim", "minecraft:spruce_planks", "wood", "minecraft:spruce_planks", "fence", "minecraft:spruce_fence",
                "roof", "minecraft:blue_terracotta", "carpet", "minecraft:blue_carpet", "banner", "blue",
                "torch", "minecraft:soul_torch", "campfire", "minecraft:soul_campfire", "rune", "minecraft:sea_lantern"));
        l.add(new FortressTheme("desert",
                "wall", "minecraft:cut_sandstone", "wall2", "minecraft:smooth_sandstone", "cracked", "minecraft:sandstone",
                "floor", "minecraft:smooth_sandstone", "floor2", "minecraft:terracotta", "pillar", "minecraft:chiseled_sandstone",
                "trim", "minecraft:gold_block", "wood", "minecraft:acacia_planks", "fence", "minecraft:acacia_fence",
                "roof", "minecraft:red_terracotta", "carpet", "minecraft:cyan_carpet", "banner", "cyan",
                "torch", "minecraft:torch", "campfire", "minecraft:campfire", "rune", "minecraft:sea_lantern"));
        l.add(new FortressTheme("rift",
                "wall", "minecraft:polished_blackstone_bricks", "wall2", "minecraft:crying_obsidian", "cracked", "minecraft:cracked_polished_blackstone_bricks",
                "floor", "minecraft:obsidian", "floor2", "minecraft:purpur_block", "pillar", "minecraft:purpur_pillar",
                "trim", "minecraft:prismarine_bricks", "wood", "minecraft:dark_oak_planks", "fence", "minecraft:dark_oak_fence",
                "roof", "minecraft:purple_terracotta", "carpet", "minecraft:purple_carpet", "banner", "purple",
                "torch", "minecraft:soul_torch", "campfire", "minecraft:soul_campfire", "rune", "minecraft:pearlescent_froglight"));
        l.add(new FortressTheme("ruins",
                "wall", "minecraft:mossy_stone_bricks", "wall2", "minecraft:mossy_cobblestone", "cracked", "minecraft:cracked_stone_bricks",
                "floor", "minecraft:stone_bricks", "floor2", "minecraft:coarse_dirt", "pillar", "minecraft:andesite",
                "trim", "minecraft:jungle_planks", "wood", "minecraft:jungle_planks", "fence", "minecraft:jungle_fence",
                "roof", "minecraft:oak_leaves", "carpet", "minecraft:green_carpet", "banner", "yellow",
                "torch", "minecraft:torch", "campfire", "minecraft:campfire", "rune", "minecraft:verdant_froglight"));
        return l;
    }

    // ─── Chargement (fichier de config) ───

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private static Path file() { return FMLPaths.CONFIGDIR.get().resolve("wavesurvivor").resolve("conquest_themes.json"); }

    /** Les 6 thèmes de départ (écran de l'éditeur : valeurs par défaut des palettes). */
    public static List<FortressTheme> builtIn() { return defaults(); }

    /**
     * Thèmes de la partie : ceux du fichier, puis les réglages de la horde (onglet Conquête › Thèmes : activé, poids, blocs).
     * Relus à chaque forteresse : une modification compte dès la suivante.
     */
    public static List<FortressTheme> all() {
        List<FortressTheme> base = fromFile();
        JsonObject ov = com.wavesurvivor.horde.conquest.ConquestRules.cfg().themes;
        if (ov == null || ov.size() == 0) return base;
        Map<String, FortressTheme> uniq = new LinkedHashMap<>();
        Map<String, Integer> weight = new LinkedHashMap<>();
        for (FortressTheme t : base) {
            uniq.putIfAbsent(t.id, t);
            weight.merge(t.id, 1, Integer::sum);
        }
        for (FortressTheme t : defaults()) if (!uniq.containsKey(t.id) && ov.has(t.id)) { uniq.put(t.id, t); weight.put(t.id, 0); }
        List<FortressTheme> out = new ArrayList<>();
        for (var en : uniq.entrySet()) {
            JsonObject o = ov.has(en.getKey()) && ov.get(en.getKey()).isJsonObject() ? ov.getAsJsonObject(en.getKey()) : null;
            int w = weight.get(en.getKey());
            if (o != null && o.has("weight")) w = Math.max(0, o.get("weight").getAsInt());
            if (o != null && o.has("enabled") && !o.get("enabled").getAsBoolean()) w = 0;
            if (o != null && o.has("enabled") && o.get("enabled").getAsBoolean() && w == 0 && !o.has("weight")) w = 1;
            if (w <= 0) continue;
            FortressTheme t = new FortressTheme(en.getKey());
            t.roles.putAll(en.getValue().roles);
            t.models.putAll(en.getValue().models);
            if (o != null) for (String r : ROLES) if (o.has(r) && !o.get(r).getAsString().isBlank()) t.roles.put(r, o.get(r).getAsString().trim());
            if (o != null) for (String r : MROLES) if (o.has(r) && !o.get(r).getAsString().isBlank()) t.roles.put(r, o.get(r).getAsString().trim());
            if (o != null) for (String r : FROLES) if (o.has(r) && !o.get(r).getAsString().isBlank()) t.roles.put(r, o.get(r).getAsString().trim());
            if (o != null) for (String r : IROLES) if (o.has(r) && !o.get(r).getAsString().isBlank()) t.roles.put(r, o.get(r).getAsString().trim());
            readModels(o, t);
            for (int i = 0; i < w; i++) out.add(t);
        }
        return out.isEmpty() ? base : out;
    }

    private static List<FortressTheme> fromFile() {
        List<FortressTheme> def = defaults();
        Path f = file();
        try {
            if (!Files.exists(f)) {
                Files.createDirectories(f.getParent());
                JsonObject root = new JsonObject();
                JsonArray arr = new JsonArray();
                for (FortressTheme t : def) {
                    JsonObject o = new JsonObject();
                    o.addProperty("id", t.id);
                    o.addProperty("enabled", true);
                    o.addProperty("weight", 1);
                    for (var e : t.roles.entrySet()) o.addProperty(e.getKey(), e.getValue());
                    arr.add(o);
                }
                root.add("themes", arr);
                Files.writeString(f, GSON.toJson(root), StandardCharsets.UTF_8);
                return def;
            }
            JsonObject root = JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8)).getAsJsonObject();
            List<FortressTheme> out = new ArrayList<>();
            for (JsonElement el : root.getAsJsonArray("themes")) {
                JsonObject o = el.getAsJsonObject();
                if (o.has("enabled") && !o.get("enabled").getAsBoolean()) continue;
                String id = o.has("id") ? o.get("id").getAsString() : "custom";
                FortressTheme base = def.stream().filter(t -> t.id.equals(id)).findFirst().orElse(def.get(0));
                FortressTheme t = new FortressTheme(id);
                t.roles.putAll(base.roles);
                for (String r : ROLES) if (o.has(r)) t.roles.put(r, o.get(r).getAsString());
                for (String r : MROLES) if (o.has(r)) t.roles.put(r, o.get(r).getAsString());
                for (String r : FROLES) if (o.has(r)) t.roles.put(r, o.get(r).getAsString());
                for (String r : IROLES) if (o.has(r)) t.roles.put(r, o.get(r).getAsString());
                readModels(o, t);
                int w = o.has("weight") ? Math.max(0, o.get("weight").getAsInt()) : 1;
                for (int i = 0; i < w; i++) out.add(t);
            }
            return out.isEmpty() ? def : out;
        } catch (Exception e) {
            WaveSurvivorMod.LOGGER.warn("[Conquête] conquest_themes.json illisible ({}) : thèmes par défaut.", e.toString());
            return def;
        }
    }

    public static FortressTheme byId(String id) {
        for (FortressTheme t : all()) if (t.id.equalsIgnoreCase(id)) return t;
        return null;
    }

    // ─── Blocs ───

    private final Map<String, BlockState> cache = new LinkedHashMap<>();

    /** Bloc d'un rôle (bloc inconnu → bloc du thème de pierre). */
    public BlockState block(String role) {
        return cache.computeIfAbsent(role, r -> {
            BlockState s = parse(roles.get(r));
            if (s == null) s = parse(defaults().get(0).roles.get(r));
            return s == null ? Blocks.STONE_BRICKS.defaultBlockState() : s;
        });
    }

    public static BlockState parse(String id) {
        if (id == null) return null;
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl == null || !BuiltInRegistries.BLOCK.containsKey(rl)) return null;
        Block b = BuiltInRegistries.BLOCK.get(rl);
        BlockState s = b.defaultBlockState();
        if (s.hasProperty(LeavesBlock.PERSISTENT)) s = s.setValue(LeavesBlock.PERSISTENT, true);   // feuillage des toits : ne disparaît pas
        return s;
    }

    /** Couleur des bannières (nom d'un colorant). */
    public String bannerColor() {
        String c = roles.getOrDefault("banner", "red");
        return net.minecraft.world.item.DyeColor.byName(c, null) == null ? "red" : c;
    }

    public BlockState wallBanner() {
        BlockState s = parse("minecraft:" + bannerColor() + "_wall_banner");
        return s == null ? Blocks.RED_WALL_BANNER.defaultBlockState() : s;
    }

    public BlockState standingBanner() {
        BlockState s = parse("minecraft:" + bannerColor() + "_banner");
        return s == null ? Blocks.RED_BANNER.defaultBlockState() : s;
    }

    /** Torche murale assortie (torche → torche murale, torche des âmes → torche murale des âmes). */
    public BlockState wallTorch() {
        String t = roles.getOrDefault("torch", "minecraft:torch");
        BlockState s = parse(t.contains("soul") ? "minecraft:soul_wall_torch" : t.contains("redstone") ? "minecraft:redstone_wall_torch" : "minecraft:wall_torch");
        return s == null ? Blocks.WALL_TORCH.defaultBlockState() : s;
    }
}
