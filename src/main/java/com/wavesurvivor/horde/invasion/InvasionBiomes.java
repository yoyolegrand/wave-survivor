package com.wavesurvivor.horde.invasion;

import com.wavesurvivor.config.model.HordeConfigMultiData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 2.3 — CHOIX DE L'INVASION SELON LE BIOME. Chaque invasion déclare des biomes (tags « #… » ou identifiants) ; une liste vide
 * veut dire « partout » (l'invasion par défaut). Au tirage : d'abord les invasions dont un biome correspond au lieu ; sinon celles
 * sans liste ; sinon toutes. Les 3 invasions livrées sans champ {@code biomes} (mondes d'avant la 2.3) reçoivent leur valeur ici.
 */
public final class InvasionBiomes {

    private InvasionBiomes() {}

    private static final Random RNG = new Random();

    /** Biomes effectifs d'une invasion (valeur livrée si le champ est absent). */
    public static List<String> of(HordeConfigMultiData h) {
        var s = h.configData.invasion();
        if (s.biomes != null) return s.biomes;
        return defaults(h.hordeName);
    }

    /** Valeur livrée des 3 invasions d'origine (selon leur nom) ; vide pour les autres. */
    public static List<String> defaults(String hordeName) {
        String n = hordeName == null ? "" : hordeName;
        if (n.equals("Razzia des Sables")) return List.of("#forge:is_desert", "#minecraft:is_badlands");
        if (n.equals("Meute des Neiges")) return List.of("#forge:is_snowy");
        return List.of();
    }

    private static boolean matches(Holder<Biome> b, String spec) {
        String t = spec.trim();
        if (t.isEmpty()) return false;
        try {
            if (t.startsWith("#")) return b.is(TagKey.create(Registries.BIOME, new ResourceLocation(t.substring(1))));
            return b.is(new ResourceLocation(t));
        } catch (Exception e) {
            return false;
        }
    }

    /** Invasions du lot compatibles avec le biome de {@code pos} (règle décrite plus haut). */
    public static List<HordeConfigMultiData> filter(ServerLevel level, BlockPos pos, List<HordeConfigMultiData> pool) {
        if (pool.isEmpty() || !InvasionGlobal.get().biomeSelection) return pool;
        Holder<Biome> b = level.getBiome(pos);
        List<HordeConfigMultiData> hit = new ArrayList<>(), any = new ArrayList<>();
        for (HordeConfigMultiData h : pool) {
            List<String> bs = of(h);
            if (bs.isEmpty()) { any.add(h); continue; }
            for (String spec : bs) if (matches(b, spec)) { hit.add(h); break; }
        }
        return !hit.isEmpty() ? hit : !any.isEmpty() ? any : pool;
    }

    /** Tirage pondéré parmi les invasions tirables (poids > 0) compatibles avec le lieu ; null s'il n'y en a aucune. */
    public static HordeConfigMultiData pick(ServerLevel level, BlockPos pos) {
        List<HordeConfigMultiData> pool = InvasionManager.pool();
        pool.removeIf(h -> h.configData.invasion().weight <= 0);
        pool = filter(level, pos, pool);
        int total = 0;
        for (HordeConfigMultiData h : pool) total += h.configData.invasion().weight;
        if (total <= 0) return null;
        int r = RNG.nextInt(total);
        for (HordeConfigMultiData h : pool) {
            r -= h.configData.invasion().weight;
            if (r < 0) return h;
        }
        return pool.get(pool.size() - 1);
    }
}
