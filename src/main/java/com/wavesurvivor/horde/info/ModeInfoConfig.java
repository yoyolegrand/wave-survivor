package com.wavesurvivor.horde.info;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.wavesurvivor.WaveSurvivorMod;
import net.minecraftforge.fml.loading.FMLPaths;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/**
 * 2.3 — RÉGLAGES DE LA FICHE « LE MODE » : {@code config/wavesurvivor/mode_info.json} (estimations de durée, seuils d'équipement,
 * joueurs conseillés). Fichier du joueur créé vide (il suit les valeurs livrées), {@code mode_info.defaults.json} montre ces valeurs.
 * Lu côté client (la fiche est calculée par le client depuis la config synchronisée) : sur un serveur dédié, c'est le fichier du
 * client qui compte. Relu à chaque ouverture de fiche.
 */
public final class ModeInfoConfig {

    /** Horde classique : durée moyenne d'une vague (s), en plus de la pause entre deux vagues ; boss : temps en plus. */
    public int waveSeconds = 90;
    public int bossSeconds = 60;
    /** Kingdom (et Siège de la Faille) : durée moyenne d'un Assaut (s), en plus du Calme. */
    public int assaultSeconds = 180;
    /** Faille : Contre-offensive et Titan (s). */
    public int counterSeconds = 600;
    public int titanSeconds = 300;
    /** Conquête : estimation (min). */
    public int conquestMinutesMin = 30;
    public int conquestMinutesMax = 90;
    /** Invasion : durée moyenne d'une vague (s). */
    public int invasionWaveSeconds = 120;
    /** Équipement conseillé : coup le plus fort (dégâts, difficulté comprise) sous ce seuil → fer, puis diamant, sinon netherite. */
    public double ironBelow = 8;
    public double diamondBelow = 14;
    /** Armure conseillée pour fer / diamant / netherite. */
    public int[] armor = {10, 15, 20};
    /** Joueurs conseillés par mode (texte libre). */
    public Map<String, String> players = Map.of("waves", "1-3", "kingdom", "1-4", "rift", "2-4", "conquest", "1-4", "invasion", "1-3");

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static ModeInfoConfig get() {
        ModeInfoConfig def = new ModeInfoConfig();
        try {
            Path f = FMLPaths.CONFIGDIR.get().resolve("wavesurvivor").resolve("mode_info.json");
            Files.createDirectories(f.getParent());
            Path ref = f.resolveSibling("mode_info.defaults.json");
            if (!Files.exists(ref)) Files.writeString(ref, GSON.toJson(def), StandardCharsets.UTF_8);
            if (!Files.exists(f)) {
                Files.writeString(f, "{\n}\n", StandardCharsets.UTF_8);
                return def;
            }
            JsonObject base = GSON.toJsonTree(def).getAsJsonObject();
            for (Map.Entry<String, JsonElement> e : JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8)).getAsJsonObject().entrySet())
                base.add(e.getKey(), e.getValue());
            ModeInfoConfig c = GSON.fromJson(base, ModeInfoConfig.class);
            return c != null ? c : def;
        } catch (Exception e) {
            WaveSurvivorMod.LOGGER.warn("[Fiche du mode] mode_info.json illisible : {}", e.toString());
            return def;
        }
    }
}
