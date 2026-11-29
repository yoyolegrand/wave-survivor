package com.wavesurvivor.fusion;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.wavesurvivor.WaveSurvivorMod;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.loading.FMLPaths;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 2.2 — Réglages de l'Astrolabe de fusion ({@code config/wavesurvivor/fusion.json}, créé au premier usage) :
 * coûts en PR, catalyseur exigé, liste noire (identifiants d'objets ou tags « #mod:tag »). Relu quand le fichier change.
 */
public final class FusionConfig {

    private FusionConfig() {}

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static JsonObject cfg;
    private static long stamp = -1;

    private static Path file() { return FMLPaths.CONFIGDIR.get().resolve("wavesurvivor").resolve("fusion.json"); }

    private static JsonObject cfg() {
        Path f = file();
        try {
            if (!Files.exists(f)) {
                JsonObject d = new JsonObject();
                d.addProperty("cost_fuse_pr", 40);
                d.addProperty("cost_separate_pr", 20);
                d.addProperty("catalyst_required", true);
                d.add("blacklist", new JsonArray());
                d.addProperty("_comment", "blacklist : identifiants d'objets (\"mod:objet\") ou tags (\"#mod:tag\") qui ne peuvent pas être fusionnés.");
                Files.createDirectories(f.getParent());
                Files.writeString(f, GSON.toJson(d), StandardCharsets.UTF_8);
            }
            long m = Files.getLastModifiedTime(f).toMillis();
            if (cfg == null || m != stamp) {
                cfg = GSON.fromJson(Files.readString(f, StandardCharsets.UTF_8), JsonObject.class);
                stamp = m;
            }
        } catch (Exception e) {
            WaveSurvivorMod.LOGGER.warn("[Fusion] config/wavesurvivor/fusion.json illisible : {}", e.toString());
            if (cfg == null) cfg = new JsonObject();
        }
        return cfg;
    }

    public static int costFuse() { return cfg().has("cost_fuse_pr") ? Math.max(0, cfg().get("cost_fuse_pr").getAsInt()) : 40; }

    public static int costSeparate() { return cfg().has("cost_separate_pr") ? Math.max(0, cfg().get("cost_separate_pr").getAsInt()) : 20; }

    public static boolean catalystRequired() { return !cfg().has("catalyst_required") || cfg().get("catalyst_required").getAsBoolean(); }

    /** Relique de la liste noire (ou du mod Wave Survivor) ? */
    public static boolean blocked(ItemStack st) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(st.getItem());
        if (WaveSurvivorMod.MODID.equals(id.getNamespace())) return true;
        JsonObject c = cfg();
        if (!c.has("blacklist") || !c.get("blacklist").isJsonArray()) return false;
        for (var el : c.getAsJsonArray("blacklist")) {
            String s = el.getAsString().trim();
            if (s.startsWith("#")) {
                ResourceLocation t = ResourceLocation.tryParse(s.substring(1));
                if (t != null && st.is(TagKey.create(net.minecraft.core.registries.Registries.ITEM, t))) return true;
            } else if (s.equals(id.toString())) return true;
        }
        return false;
    }
}
