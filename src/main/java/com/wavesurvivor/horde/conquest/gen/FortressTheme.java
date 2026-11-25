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
            if (o != null) for (String r : ROLES) if (o.has(r) && !o.get(r).getAsString().isBlank()) t.roles.put(r, o.get(r).getAsString().trim());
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
