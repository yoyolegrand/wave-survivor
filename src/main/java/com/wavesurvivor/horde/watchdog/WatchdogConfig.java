package com.wavesurvivor.horde.watchdog;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.wavesurvivor.WaveSurvivorMod;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 2.3 — RÉGLAGES DU GARDE-FOU DE PHASE : {@code config/wavesurvivor/watchdog.json}.
 * Base livrée dans le jar ({@code defaults/wavesurvivor/watchdog.json}), relue à chaque {@code /ws reload} ; le fichier du joueur
 * (créé vide s'il manque) ne contient que ce qu'il veut changer : il est fusionné champ par champ par-dessus la base.
 * {@code watchdog.defaults.json} (réécrit à chaque lecture) montre les valeurs livrées.
 */
public final class WatchdogConfig {

    /** Interrupteur général. */
    public boolean enabled = true;
    /** Une phase est « trop longue » au-delà de sa durée attendue × ce multiplicateur. */
    public double durationMultiplier = 2.0;
    /** … et « figée » si rien n'a bougé (aucun kill, aucune unité qui avance) depuis ce temps (s). Les deux conditions sont requises. */
    public int frozenSeconds = 60;
    /** Unité bloquée : sans se rapprocher de sa cible de plus de {@link #stuckMinProgress} blocs pendant ce temps (s). */
    public int stuckSeconds = 20;
    public double stuckMinProgress = 1.5;
    /** Boss introuvable (chunk gardé chargé, ni mort ni présent) pendant ce temps (s) → réapparition au point prévu. */
    public int bossLostSeconds = 10;
    /** Règles par mode : kingdom (Siège de la Faille compris), rift, invasion, conquest (puis hearth). */
    public Map<String, ModeRules> modes = new LinkedHashMap<>();

    public static final class ModeRules {
        public boolean enabled = true;
        /** Durée attendue d'une phase (s) ; 0 = pas de contrôle de durée. */
        public int expectedPhaseSeconds = 0;
        /** 2.3 — Unité bloquée : délai propre à ce mode (s) ; 0 = valeur globale {@code stuckSeconds}. */
        public int stuckSeconds = 0;
        /** Phase trop longue ET figée : passer à la suite (sinon : simple ligne dans le log). */
        public boolean skipFrozenPhase = false;
        /** Unités bloquées : 1er avertissement téléportation sur le chemin, 2e remplacement, 3e retrait (comptée comme tuée). */
        public boolean unstuckUnits = true;
        public boolean replaceUnits = true;
        public boolean removeUnits = true;
        /** Boss perdu (ni mort ni présent) : réapparition au point prévu. */
        public boolean respawnLostBoss = true;
        /** Assaut / vague au-delà du nombre prévu : lancement bloqué, la phase se termine. */
        public boolean blockExtraLaunch = true;
    }

    private static final ModeRules DEFAULT_RULES = new ModeRules();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static WatchdogConfig current;

    public ModeRules mode(String id) {
        ModeRules r = modes.get(id);
        return r != null ? r : DEFAULT_RULES;
    }

    /** 2.3 — Délai (s) avant chaque avertissement d'unité bloquée pour ce mode (5 au minimum). */
    public int stuckSeconds(String mode) {
        int s = mode(mode).stuckSeconds;
        return Math.max(5, s > 0 ? s : stuckSeconds);
    }

    /** Durée max (s) d'une phase de ce mode ; 0 = pas de contrôle. */
    public int maxSeconds(String mode) {
        ModeRules r = mode(mode);
        return r.expectedPhaseSeconds <= 0 ? 0 : (int) Math.round(r.expectedPhaseSeconds * Math.max(1.0, durationMultiplier));
    }

    public static synchronized WatchdogConfig get() {
        if (current == null) reload();
        return current;
    }

    private static Path file() {
        return FMLPaths.CONFIGDIR.get().resolve("wavesurvivor").resolve("watchdog.json");
    }

    private static JsonObject builtin() {
        try (InputStream in = WatchdogConfig.class.getResourceAsStream("/defaults/wavesurvivor/watchdog.json")) {
            if (in != null) return JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (Exception e) {
            WaveSurvivorMod.LOGGER.warn("[WS-Watchdog] Base watchdog.json illisible : {}", e.toString());
        }
        return GSON.toJsonTree(new WatchdogConfig()).getAsJsonObject();
    }

    /** Fusion champ par champ (objets fusionnés, le reste remplacé). */
    private static void merge(JsonObject base, JsonObject over) {
        for (Map.Entry<String, JsonElement> e : over.entrySet()) {
            JsonElement b = base.get(e.getKey());
            if (b != null && b.isJsonObject() && e.getValue().isJsonObject()) merge(b.getAsJsonObject(), e.getValue().getAsJsonObject());
            else base.add(e.getKey(), e.getValue());
        }
    }

    public static synchronized void reload() {
        JsonObject base = builtin();
        Path f = file();
        try {
            Files.createDirectories(f.getParent());
            // Copie de référence (réécrite à chaque lecture) : les valeurs livrées, à recopier dans watchdog.json pour les changer
            Files.writeString(f.resolveSibling("watchdog.defaults.json"), GSON.toJson(builtin()), StandardCharsets.UTF_8);
            if (Files.exists(f)) {
                merge(base, JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8)).getAsJsonObject());
            } else {
                // Fichier du joueur vide : il suit les valeurs livrées tant qu'il n'y met rien (jamais figé sur une ancienne version)
                Files.writeString(f, "{\n}\n", StandardCharsets.UTF_8);
            }
        } catch (Exception e) {
            WaveSurvivorMod.LOGGER.warn("[WS-Watchdog] Lecture de {} impossible ({}) : réglages par défaut.", f, e.toString());
        }
        WatchdogConfig c;
        try {
            c = GSON.fromJson(base, WatchdogConfig.class);
        } catch (Exception e) {
            c = new WatchdogConfig();
        }
        if (c.modes == null) c.modes = new LinkedHashMap<>();
        current = c;
    }
}
